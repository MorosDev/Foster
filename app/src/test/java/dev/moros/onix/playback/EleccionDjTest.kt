package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class EleccionDjTest {
    private val fs = 44_100
    /** Dos orillas cuyo timbre difiere justo [d]. */
    private fun orillas(d: Double) = LadoDj(timbre = List(36) { 0 }) to LadoDj(timbre = List(36) { (d * 100).roundToInt() })
    private fun parecido(d: Double, a: String, b: String): Double {
        fun estilos(x: String) = x.split(",").filter { it.isNotBlank() }.toSet()
        val (x, y) = orillas(d)
        return EleccionDj.parecido(x, y, estilos(a), estilos(b))
    }
    private fun elegir(p: Double, sube: Double = 0.0, tempo: Double = 0.02, conf: Double = 0.95, af: AfinidadAutomix = AfinidadAutomix.INCIERTA, antes: List<TrucoDj> = emptyList()) =
        EleccionDj.elegir(p, af, tempo, conf, sube, antes).trucos

    @Test fun entreEstilosDistintosNoSeLuce() {
        // Reguetón con bachata, y dos "pop" que no tienen nada que ver: las que sonaron raras.
        assertEquals(listOf(TrucoDj.CORTA), elegir(parecido(1.48, "reggaeton,latin pop", "bachata,latin"), sube = 1.4))
        assertEquals(listOf(TrucoDj.CORTA), elegir(parecido(1.62, "pop,dance pop", "pop,electropop"), sube = 1.0))
        // Compartir una etiqueta en la que cabe todo no las hace primas.
        assertTrue(parecido(1.1, "rock,metal", "rock,indie") < EleccionDj.PARA_SUBIDA)
    }

    @Test fun lasPrimasSiSeLucen() {
        val p = parecido(0.70, "reggaeton,latin pop", "reggaeton,latin pop")
        assertTrue("$p", p > 0.9)
        assertEquals(TrucoDj.SUBIDA, elegir(p, sube = 1.5).first())
        assertEquals(TrucoDj.LARGA, elegir(p, sube = 0.0).first())
        // Sin saber de qué estilo son, hace falta que suenen casi igual.
        assertTrue(parecido(0.70, "", "") > parecido(1.0, "", ""))
        assertEquals(listOf(TrucoDj.CORTA), elegir(parecido(1.0, "", ""), sube = 3.0))
    }

    @Test fun siAlgoNoCuadraMejorDiscreta() {
        assertEquals(listOf(TrucoDj.CORTA), elegir(1.0, 3.0, tempo = 0.07))
        assertEquals(listOf(TrucoDj.CORTA), elegir(1.0, 3.0, conf = 0.6))
        assertEquals(listOf(TrucoDj.CORTA), elegir(1.0, 3.0, af = AfinidadAutomix.DISTANTE))
        // Tanta tensión para que la nueva entre más bajita: no.
        assertTrue(TrucoDj.SUBIDA !in elegir(1.0, sube = -5.0))
    }

    @Test fun noRepiteElMismoTruco() {
        assertTrue(TrucoDj.SUBIDA !in elegir(1.0, 3.0, antes = listOf(TrucoDj.SUBIDA, TrucoDj.CORTA)))
        assertTrue(TrucoDj.LARGA !in elegir(1.0, 0.0, antes = listOf(TrucoDj.SUBIDA, TrucoDj.LARGA, TrucoDj.LARGA)))
        assertEquals(TrucoDj.SUBIDA, elegir(1.0, 3.0, antes = listOf(TrucoDj.SUBIDA, TrucoDj.CORTA, TrucoDj.LARGA, TrucoDj.CORTA)).first())
        assertEquals(TrucoDj.CORTA, elegir(1.0, 3.0, antes = listOf(TrucoDj.LARGA)).last())
    }

    private fun timbreDe(muestra: (Int) -> Double): FloatArray? {
        val t = TimbreAutomix()
        t.iniciarBloque(0, fs)
        for (i in 0 until fs * 12) t.agregar(muestra(i))
        return t.resumen(0, 12_000)
    }

    @Test fun elTimbreReconoceElMismoSonido() {
        val azar = Random(1)
        fun cuerda(hz: Double) = { i: Int -> (1..8).sumOf { sin(2 * PI * hz * it * i / fs) / it } * 0.1 * (0.6 + 0.4 * sin(2 * PI * 2.0 * i / fs)) }
        val a = timbreDe(cuerda(220.0))!!
        val otraNota = timbreDe(cuerda(247.0))!!
        val platillos = timbreDe { azar.nextDouble(-0.2, 0.2) * (if (it % (fs / 2) < fs / 10) 1.0 else 0.1) }!!
        assertEquals(0.0, TimbreAutomix.distancia(a, a), 1e-6)
        val nota = TimbreAutomix.distancia(a, otraNota)
        val otro = TimbreAutomix.distancia(a, platillos)
        assertTrue("$nota $otro", nota < otro * 0.75)
        assertNull(timbreDe { 0.0 })
    }

    // ── Los planes ──

    private val pulsoA = PulsoAutomix(600.0, 0.0, 0, 199_800, 0.95)
    private val pulsoB = PulsoAutomix(612.0, 0.0, 0, 59_000, 0.95)
    private val compas = CompasAutomix(FloatArray(16) { if (it % 8 == 0) 1f else 0f }, FloatArray(16) { if (it % 8 == 4) 1f else 0.1f })
    /** Suena parejo de principio a fin; en [voz] además cantan. */
    private fun energia(desde: Long, hasta: Long, voz: LongRange) = EnergiaAutomix(desde, hasta).also { e ->
        for (ms in desde until hasta step 250) {
            val canta = ms in voz
            e.medir(ms * 1000, (ms + 250) * 1000, if (canta) 0.05 else 0.035, 0.012, 0.6f, if (canta) 0.028 else 0.008)
        }
    }
    private val a = RejillaAutomix.Resultado(pulsoA, compas)
    private val b = RejillaAutomix.Resultado(pulsoB, compas)
    private val ea = energia(124_000, 200_000, 124_000L..180_000L)
    private val eb = energia(0, 56_000, 9_792L..56_000L)

    private fun plan(truco: TrucoDj, voz: Long = 180_000, entra: Long = 9_792, fin: Long = 199_800) =
        planearDj(a, b, ea, eb, fin, 0, 0, salidaMs = voz, entradaMs = entra, alargar = true, truco = truco)

    @Test fun laLargaSeAsomaAntesYNoTapaLaVoz() {
        val p = plan(TrucoDj.LARGA)!!
        assertEquals(24 * 600L, p.cambioMs - p.inicioMs)
        assertEquals(16 * 600L, p.finMs - p.cambioMs)
        // El golpe, donde acaba de cantar una y empieza la otra.
        assertTrue(abs(p.cambioMs - 180_000) <= 3 * 600 + 300)
        assertEquals(9_792.0, p.cambioB.toDouble(), 306.0)
        assertTrue(p.arranqueB >= 0 && p.retrasoMs == 8 * 600L)
        assertEquals(p.cambioB.toDouble(), p.enB(p.cambioMs.toDouble()), 3.0)
    }

    @Test fun laSubidaEsperaAQueTermineDeCantar() {
        val p = plan(TrucoDj.SUBIDA)!!
        assertTrue("${p.subeMs}", p.subeMs >= 180_000 - 200)
        assertTrue(p.lazoA != null && !p.sigueEnB && p.finMs <= 199_800 && p.entregaMs == p.finMs)
        assertEquals(1.0, p.volumenEntra(p.cambioMs + 1.0), 1e-6)
        // El respiro: justo antes del golpe no suena nadie.
        assertEquals(0.0, p.volumenEntra(p.cambioMs - 0.1 * p.periodoMs), 1e-6)
        // Tarde: entra en el golpe, no a destiempo.
        assertEquals(p.cambioB.toDouble(), p.alGolpe().arranqueB.toDouble(), 3.0)
        assertEquals(p.cambioMs, p.alGolpe().arranqueMs)
        // Canta hasta el final: no hay dónde poner la tensión sin cortarle la voz.
        assertNull(planearDj(a, b, energia(124_000, 200_000, 124_000L..200_000L), eb, 199_800, 0, 0, salidaMs = 199_000, entradaMs = 9_792, alargar = true, truco = TrucoDj.SUBIDA))
        // La nueva canta desde el primer segundo: tampoco.
        assertNull(plan(TrucoDj.SUBIDA, entra = 1_000))
    }

    @Test fun nuncaArrancaAntesDeQueEmpieceElArchivo() {
        // Su primer golpe cae un poquito antes del cero.
        for (corrido in listOf(-90.0, -40.0, 0.0, 70.0)) for (truco in TrucoDj.entries) {
            val rb = RejillaAutomix.Resultado(pulsoB.copy(referenciaMs = corrido), compas)
            val p = planearDj(a, rb, ea, eb, 199_800, 0, 0, salidaMs = 180_000, entradaMs = (3_060 + corrido).toLong(), alargar = true, truco = truco) ?: continue
            assertTrue("$truco $corrido ${p.arranqueB}", p.arranqueB >= 0)
            assertEquals(p.cambioB.toDouble(), p.enB(p.cambioMs.toDouble()), 3.0)
        }
        assertNotNull(plan(TrucoDj.LARGA))
    }

    @Test fun laSubidaVaDeMasAMenosYDejaElRespiro() {
        val azar = Random(5)
        val n = (4 * 600 * fs / 1000)
        val ruido = PcmDj(ShortArray(n * 2) { (azar.nextInt(-9_000, 9_000)).toShort() }, fs)
        val s = TejedorDj.subir(ruido)
        assertEquals(TejedorDj.SUBIDA * 600.0 * fs / 1000, s.cuadros.toDouble(), 2.0)
        fun nivel(desde: Double, hasta: Double) = ((desde * 0.6 * fs).toInt() until (hasta * 0.6 * fs).toInt()).sumOf { s.muestras[it * 2].toDouble().let { v -> v * v } } / ((hasta - desde) * 0.6 * fs)
        assertTrue(nivel(0.0, 1.0) > 1e6)
        assertTrue(nivel(7.0, 7.6) > nivel(0.0, 1.0) * 0.4)
        assertEquals(0.0, nivel(7.85, 8.0), 2.0)
        // Las vueltas se repiten de verdad: el segundo par de tiempos es el primero, ya filtrado.
        val i = (0.3 * fs).toInt(); val j = i + (2 * 0.6 * fs).toInt()
        assertTrue((0 until 2_000).sumOf { (s.muestras[(i + it) * 2] * s.muestras[(j + it) * 2]).toDouble() } > 0)
    }

    @Test fun laNuevaSeVaAbriendo() {
        val n = 4 * 600 * fs / 1000
        // Un tono grave: al principio no debe pasar, al final sí.
        val grave = PcmDj(ShortArray(n * 2) { (8_000 * sin(2 * PI * 500 * (it / 2) / fs)).toInt().toShort() }, fs)
        val s = TejedorDj.abrir(grave, 16)
        assertEquals(n * 4, s.cuadros)
        fun nivel(desde: Int) = (desde until desde + fs / 4).sumOf { abs(s.muestras[it * 2].toInt()) } / (fs / 4)
        assertTrue("${nivel(fs / 10)} ${nivel(s.cuadros - fs / 2)}", nivel(fs / 10) * 10 < nivel(s.cuadros - fs / 2))
    }

    @Test fun conSubidaNoHayHuecosFueraDelRespiro() {
        val p = plan(TrucoDj.SUBIDA)!!
        val azar = Random(2)
        fun ruido(ms: Double) = PcmDj(ShortArray((ms * fs / 1000).toInt() * 2) { azar.nextInt(-8_000, 8_000).toShort() }, fs)
        val s = SonidosDj(nueva = TejedorDj.abrir(ruido(2_400.0), 8), abierta = true, sigue = ruido(2_400.0), subida = TejedorDj.subir(ruido(2_400.0)))
        val g = GuionDj(p, false, p.capas(false, s, 1f))
        assertEquals(3, g.capas.size)
        val m = MezcladorDj(fs)
        m.usar(g)
        val desde = p.inicioMs - 1_000
        val niveles = DoubleArray(((p.finMs + 500 - desde) / 100).toInt())
        for (i in 0 until ((p.finMs + 500 - desde) * fs / 1000).toInt()) {
            val ms = desde + i * 1000.0 / fs
            m.procesar(6_000f * sin(i * 0.3).toFloat(), 0f, ms)
            val v = (m.izquierda * m.ganancia).toDouble()
            assertTrue(abs(v) <= 32_768)
            val k = ((ms - desde) / 100).toInt()
            if (k in niveles.indices) niveles[k] += v * v / (fs / 10)
        }
        fun en(ms: Double) = niveles[((ms - desde) / 100).toInt()]
        for (q in listOf(-20.0, -12.0, -7.5, -4.0, -1.5, -0.6, 0.5, 3.0)) assertTrue("tiempo $q: ${en(p.cambioMs + q * 600)}", en(p.cambioMs + q * 600) > 1e5)
        // Al final ya se fue: la nueva queda sola.
        assertTrue(en(p.finMs - 100.0) < en(p.cambioMs + 300.0) / 5)
    }
}
