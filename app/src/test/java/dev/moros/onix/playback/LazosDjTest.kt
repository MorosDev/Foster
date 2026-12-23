package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class LazosDjTest {
    private val fs = 44_100

    /** Batería pareja y encima una "voz" (medios sostenidos) donde diga [canta], en segundos. */
    private inner class Cancion(val bpm: Double, val segundos: Double, tarola: Boolean = true, colchon: Double = 0.0, canta: (Double) -> Boolean) {
        val pcm = ShortArray((segundos * fs).toInt() * 2)
        val periodoMs = 60_000 / bpm
        val energia = EnergiaAutomix(0, (segundos * 1000).toLong())
        val rejilla: RejillaAutomix.Resultado?
        init {
            val n = pcm.size / 2
            val x = DoubleArray(n)
            val azar = Random(3)
            var k = 0
            while (k * periodoMs / 1000 * fs < n) {
                val desde = (k * periodoMs / 1000 * fs).toInt()
                for (i in 0 until minOf(fs / 5, n - desde)) {
                    val s = i.toDouble() / fs
                    x[desde + i] += 0.5 * sin(2 * PI * 60 * s) * exp(-s * 16) + 0.4 * azar.nextDouble(-1.0, 1.0) * exp(-s * 150) +
                        if (tarola && k % 2 == 1) 0.25 * azar.nextDouble(-1.0, 1.0) * exp(-s * 30) else 0.0
                }
                k++
            }
            // Un shaker de fondo: entre golpe y golpe la música de verdad no se queda muda.
            for (i in 0 until n) x[i] += 0.04 * azar.nextDouble(-1.0, 1.0) + colchon * sin(2 * PI * 1_100 * i / fs)
            for (i in 0 until n) if (canta(i.toDouble() / fs)) x[i] += 0.2 * sin(2 * PI * 620 * i / fs) + 0.15 * sin(2 * PI * 930 * i / fs)
            for (i in 0 until n) { val v = (x[i] * 26_000).roundToInt().coerceIn(-32768, 32767).toShort(); pcm[i * 2] = v; pcm[i * 2 + 1] = v }
            val d = DetectorPulsoAutomix(0, (segundos * 1000).toLong())
            val f = 1 - exp(-2 * PI * 180 / fs)
            val fp = 1 - exp(-2 * PI * 3_400 / fs)
            var grave = 0.0; var pres = 0.0; var previo = 0.0
            for (v in 0 until n / 441) {
                var t = 0.0; var g = 0.0; var a = 0.0; var m = 0.0
                for (i in v * 441 until (v + 1) * 441) {
                    val y = pcm[i * 2] / 32768.0
                    t += y * y; a += (y - previo) * (y - previo); previo = y
                    grave += f * (y - grave); g += grave * grave
                    pres += fp * (y - pres); m += (pres - grave) * (pres - grave)
                }
                energia.medir(v * 10_000L, (v + 1) * 10_000L, t / 441, g / 441, 0.9f, m / 441)
                d.medir(v * 10_000L + 5_000, sqrt(g / 441), sqrt(t / 441), sqrt(a / 441))
            }
            rejilla = d.rejilla(0L..(segundos * 1000).toLong())
        }

        fun trozo(l: LazoDj): PcmDj {
            val a = ((l.desdeMs - TejedorDj.MARGEN_MS) * fs / 1000).roundToInt() * 2
            val b = ((l.desdeMs + l.duraMs + TejedorDj.MARGEN_MS) * fs / 1000).roundToInt() * 2
            return PcmDj(ShortArray(b - a) { pcm.getOrElse(a + it) { 0 } }, fs)
        }
    }

    /** En qué instantes pega algo, en ms. */
    private fun golpes(x: DoubleArray, desdeMs: Double = 0.0): List<Double> {
        val salida = ArrayList<Double>()
        val ataque = DoubleArray(x.size) { if (it < 2) 0.0 else abs(x[it] - 2 * x[it - 1] + x[it - 2]) }
        val tope = ataque.maxOf { it }
        var i = 0
        while (i < x.size) {
            if (ataque[i] > tope * 0.4) { salida += desdeMs + i * 1000.0 / fs; i += fs / 4 } else i++
        }
        return salida
    }

    @Test fun escogeUnCompasSinVoz() {
        val c = Cancion(100.0, 40.0) { it < 20 || it > 26 }
        val l = LazosDj.deSalida(c.energia, c.rejilla!!.pulso, 39_800, 39_800)
        assertNotNull(l)
        assertTrue("${l!!.desdeMs}", l.desdeMs in 19_800.0..23_700.0)
        assertEquals(2_400.0, l.duraMs, 5.0)
        // Cae en un golpe.
        val fase = l.desdeMs / c.periodoMs
        assertEquals(0.0, abs(fase - Math.round(fase)) * c.periodoMs, 15.0)
    }

    @Test fun siNuncaSeCallanNoRepiteNada() {
        val c = Cancion(100.0, 40.0) { true }
        assertNull(LazosDj.deSalida(c.energia, c.rejilla!!.pulso, 39_800, 39_800))
        assertNull(LazosDj.deSalida(null, c.rejilla.pulso, 39_800, 39_800))
    }

    @Test fun elCompasDaVueltasSinCosturaYAlTempo() {
        val c = Cancion(100.0, 12.0) { false }
        for (nuevo in listOf(600.0, 620.0, 570.0)) {
            val l = LazoDj(4 * 600.0, 2_400.0)
            val t = TejedorDj.tejer(c.trozo(l), l, nuevo * 4, fs)!!
            assertEquals((nuevo * 4 * fs / 1000).roundToInt(), t.cuadros)
            val vueltas = DoubleArray(t.cuadros * 3) { t.muestras[(it % t.cuadros) * 2].toDouble() }
            // El de la vuelta siguiente puede asomarse un milisegundo antes de que acabe la última.
            val g = golpes(vueltas).filter { it < 12 * nuevo - 5 }
            assertEquals("$nuevo: $g", 12, g.size)
            g.forEachIndexed { k, ms -> assertEquals("golpe $k de $nuevo", g[0] + k * nuevo, ms, 6.0) }
            // En la unión no hay un salto más grande que los que ya trae el sonido.
            val brinco = abs(vueltas[t.cuadros] - vueltas[t.cuadros - 1])
            val normal = (1 until t.cuadros).maxOf { abs(vueltas[it] - vueltas[it - 1]) }
            assertTrue("$brinco de $normal", brinco < normal * 0.5)
        }
        // Sin audio completo no se inventa.
        assertNull(TejedorDj.tejer(PcmDj(ShortArray(20_000), fs), LazoDj(0.0, 2_400.0), 2_400.0, fs))
    }

    private fun pasar(c: Cancion, desdeMs: Double, g: GuionDj): DoubleArray {
        val m = MezcladorDj(fs)
        m.usar(g)
        val d = (desdeMs * fs / 1000).roundToInt()
        return DoubleArray(c.pcm.size / 2 - d) { i ->
            m.procesar(c.pcm[(d + i) * 2].toFloat(), c.pcm[(d + i) * 2 + 1].toFloat(), (d + i) * 1000.0 / fs)
            (m.izquierda * m.ganancia).toDouble()
        }
    }

    private val corta = Cancion(100.0, 40.0) { it < 20 || it > 26 }
    /** Canta desde el quinto tiempo: no alcanza a presentarse. */
    private val canton = Cancion(98.0, 40.0, colchon = 0.12) { it > 5 * 60 / 98.0 }

    private fun plan(alargar: Boolean) = planearDj(corta.rejilla, canton.rejilla, corta.energia, canton.energia, 39_800, 0, 0,
        salidaMs = 39_800, entradaMs = (5 * canton.periodoMs).toLong(), alargar = alargar)!!

    @Test fun haceEspacioDeLosDosLados() {
        val antes = plan(false)
        assertEquals(0L, antes.retrasoMs)
        assertNull(antes.lazoA)
        assertEquals(antes.finMs, antes.entregaMs)
        val p = plan(true)
        assertEquals(PaseDj.MEZCLA, p.pase)
        assertTrue(p.motivo, p.retrasoMs > 0 && p.lazoA != null)
        // El golpe cae donde empieza a cantar la nueva, y la mezcla dura los 16 tiempos completos.
        assertEquals(5 * canton.periodoMs, p.cambioB.toDouble(), canton.periodoMs * 0.5)
        assertEquals(16 * corta.periodoMs, p.duracionMs.toDouble(), 30.0)
        // Arranca donde de verdad hay canción, y a la que sale se le suelta antes de que se acabe el archivo.
        assertTrue("${p.arranqueB}", p.arranqueB >= 0)
        assertTrue(p.entregaMs <= 39_800 && p.finMs > p.entregaMs && p.relevaMs in p.cambioMs..p.entregaMs)
        // Todo en múltiplos de un tiempo.
        assertEquals(0.0, (p.retrasoMs / p.periodoMs).let { abs(it - Math.round(it)) }, 0.02)
        assertEquals(0.0, ((p.relevaMs - p.cambioMs) / p.periodoMs).let { abs(it - Math.round(it)) }, 0.02)
    }

    @Test fun losCompasesCaenEnElGolpeDeLaOtra() {
        val p = plan(true)
        val nueva = TejedorDj.tejer(canton.trozo(p.lazoB!!), p.lazoB!!, p.periodoMs * 4, fs)
        val sigue = TejedorDj.tejer(corta.trozo(p.lazoA!!), p.lazoA!!, p.periodoMs * 4 * p.velocidadB, fs)
        val muda = Cancion(100.0, 60.0, false) { false }.also { it.pcm.fill(0) }
        // El detector pone el tiempo un poco después del ataque, igual en las dos: se compara contra los golpes de la que sale.
        fun corrido(ms: Double) = ((ms - p.cambioMs) / p.periodoMs).let { it - Math.round(it) } * p.periodoMs
        val suyo = golpes(DoubleArray(corta.pcm.size / 2) { corta.pcm[it * 2].toDouble() }).map(::corrido).average()
        // Sobre silencio, para oír solo el compás prestado.
        val a = pasar(muda, 0.0, GuionDj(p, false, p.capas(false, SonidosDj(nueva = nueva), 1f)))
        val ga = golpes(a)
        val faltan = Math.round(p.retrasoMs / p.periodoMs).toInt()
        assertTrue("$ga", ga.size in faltan - 1..faltan)
        // Ningún tiempo se queda mudo (el primero apenas va subiendo, como en cualquier entrada).
        for (k in 1 until faltan) {
            val i = ((p.inicioMs + k * p.periodoMs) * fs / 1000).toInt()
            assertTrue("tiempo $k", (i until i + fs / 20).maxOf { abs(a[it]) } > 300)
        }
        ga.forEach { ms -> assertEquals("nueva en $ms", suyo, corrido(ms), 5.0) }
        assertTrue(ga.all { it in p.inicioMs - 15.0..p.arranqueMs + 50.0 })
        val b = pasar(muda, 0.0, GuionDj(p, true, p.capas(true, SonidosDj(sigue = sigue), 1f)))
        val gb = golpes(b).map { p.inicioMs + (it - p.posicionB) / p.velocidadB }
        assertTrue("$gb", gb.isNotEmpty())
        gb.forEach { ms ->
            assertTrue(ms in p.relevaMs - 15.0..p.finMs + 50.0)
            assertEquals("sigue en $ms", suyo, corrido(ms), 5.0)
        }
    }

    @Test fun niHuecosNiTronidos() {
        val p = plan(true)
        val nueva = TejedorDj.tejer(canton.trozo(p.lazoB!!), p.lazoB!!, p.periodoMs * 4, fs)
        val sigue = TejedorDj.tejer(corta.trozo(p.lazoA!!), p.lazoA!!, p.periodoMs * 4 * p.velocidadB, fs)
        val a = pasar(corta, 0.0, GuionDj(p, false, p.capas(false, SonidosDj(nueva = nueva), 1f)))
        val b = pasar(canton, p.arranqueB.toDouble(), GuionDj(p, true, p.capas(true, SonidosDj(sigue = sigue), 1f)))
        assertTrue(max(a.maxOf { abs(it) }, b.maxOf { abs(it) }) <= 32_768)
        fun nivel(x: DoubleArray, desde: Double, hasta: Double): Double {
            val i = (desde * fs / 1000).toInt().coerceIn(0, x.size); val j = (hasta * fs / 1000).toInt().coerceIn(i, x.size)
            var s = 0.0
            for (k in i until j) s += x[k] * x[k]
            return s / max(1, j - i)
        }
        // Tiempo por tiempo, la suma de las dos nunca se desploma.
        val total = (0 until 24).map { k ->
            val t = p.inicioMs + (k - 4) * p.periodoMs
            val tb = p.enB(t) - p.arranqueB
            nivel(a, t, t + p.periodoMs).let { if (t < p.relevaMs) it else 0.0 } + if (t >= p.arranqueMs - 1) nivel(b, tb, tb + p.periodoMs * p.velocidadB) else 0.0
        }
        assertTrue(total.joinToString { "%.0f".format(10 * kotlin.math.log10(it / 32768 / 32768)) }, total.min() > total.max() / 12)
    }

    @Test fun siSeAtrasaElCompasSigueDandoVueltas() {
        val p = plan(true)
        val q = p.corrida(1)
        assertEquals(p.inicioMs, q.inicioMs)
        assertEquals(p.cambioMs + Math.round(p.periodoMs), q.cambioMs)
        assertEquals(p.arranqueB.toDouble(), q.arranqueB.toDouble(), 2.0)
        assertEquals(q.cambioB.toDouble(), q.enB(q.cambioMs.toDouble()), 3.0)
        val n = plan(false)
        val m = n.corrida(2)
        assertEquals(m.finMs, m.entregaMs)
        assertEquals(m.finMs, m.relevaMs)
        assertTrue(n.cabe(n.finMs) && !m.cabe(n.finMs))
    }
}
