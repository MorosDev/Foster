package dev.moros.onix.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class MezclaDeDjTest {
    private val fs = 44_100

    /** Bombo en cada tiempo, tarola en 2 y 4, y platillo a contratiempo más fuerte que el bombo en agudos. */
    private fun bateria(bpm: Double, segundos: Int, desfaseMs: Double = 0.0): Pair<RejillaAutomix.Resultado?, EnergiaAutomix> {
        val n = segundos * fs
        val x = FloatArray(n)
        val azar = Random(4)
        val periodo = 60.0 / bpm
        var k = 0
        while (true) {
            val t = desfaseMs / 1000 + k * periodo / 2
            val desde = (t * fs).toInt()
            if (desde >= n) break
            val tiempo = k / 2
            for (i in 0 until minOf(fs / 6, n - desde)) {
                val s = i.toDouble() / fs
                val ruido = azar.nextDouble(-1.0, 1.0)
                x[desde + i] += when {
                    k % 2 == 1 -> 0.25 * ruido * exp(-s * 90)
                    else -> 0.7 * sin(2 * PI * 55 * s) * exp(-s * 18) + 0.15 * ruido * exp(-s * 200) +
                        (if (tiempo % 2 == 1) 0.3 * ruido * exp(-s * 35) else 0.0)
                }.toFloat()
            }
            k++
        }
        val d = DetectorPulsoAutomix(0, segundos * 1000L)
        val e = EnergiaAutomix(0, segundos * 1000L)
        val paso = fs / 100
        val filtro = 1 - exp(-2 * PI * 180 / fs)
        var grave = 0.0
        var previo = 0.0
        for (v in 0 until n / paso) {
            var total = 0.0; var bajo = 0.0; var agudo = 0.0; var pico = 0f
            for (i in v * paso until (v + 1) * paso) {
                val m = x[i].toDouble()
                total += m * m
                grave += filtro * (m - grave)
                bajo += grave * grave
                agudo += (m - previo) * (m - previo)
                previo = m
                pico = maxOf(pico, abs(x[i]))
            }
            e.medir(v * 10_000L, (v + 1) * 10_000L, total / paso, bajo / paso, pico, 0.0)
            d.medir(v * 10_000L + 5_000, sqrt(bajo / paso), sqrt(total / paso), sqrt(agudo / paso))
        }
        return d.rejilla(0L..segundos * 1000L) to e
    }

    private fun plan(a: Double, b: Double, desdeMs: Long = 0, afinidad: AfinidadAutomix = AfinidadAutomix.INCIERTA): PlanDj? {
        val (ra, ea) = bateria(a, 30)
        val (rb, eb) = bateria(b, 30)
        return planearDj(ra, rb, ea, eb, 29_800, 0, desdeMs, afinidad)
    }

    @Test fun mideElTempoSinRedondear() {
        for (bpm in listOf(86.99, 103.0, 124.0, 128.05)) {
            val p = bateria(bpm, 16).first!!.pulso
            assertEquals(bpm, 60_000 / p.periodoMs, bpm * 0.002)
            assertTrue(p.confianza >= CONFIANZA_DJ)
        }
    }

    @Test fun elTiempoEsElBomboYNoElPlatillo() {
        for (desfase in listOf(0.0, 170.0, 333.0)) {
            val p = bateria(124.0, 16, desfase).first!!.pulso
            val corrido = ((p.referenciaMs - desfase) / p.periodoMs).let { it - Math.round(it) } * p.periodoMs
            assertEquals(0.0, corrido, 25.0)
        }
    }

    @Test fun sinRitmoNoInventaTempo() {
        val d = DetectorPulsoAutomix(0, 16_000)
        repeat(1_600) { d.medir(it * 10_000L + 5_000, 0.1, 0.2, 0.05) }
        assertNull(d.rejilla(0L..16_000L)?.takeIf { it.pulso.confianza >= CONFIANZA_DJ })
    }

    @Test fun losGolpesCaenJuntosTodaLaMezcla() {
        for ((a, b) in listOf(124.0 to 128.0, 100.0 to 95.0, 126.0 to 126.0)) {
            val p = plan(a, b)!!
            assertEquals(PaseDj.MEZCLA, p.pase)
            val pa = 60_000 / a
            val pb = 60_000 / b
            for (t in p.inicioMs..p.finMs step 1_000) {
                val fa = t / pa
                val fb = (p.posicionB + (t - p.inicioMs) * p.velocidadB) / pb
                val dif = (fa - fb).let { it - Math.round(it) } * pa
                assertEquals("$a/$b en $t", 0.0, dif, 25.0)
            }
            assertEquals(p.cambioB.toDouble(), p.posicionB + (p.cambioMs - p.inicioMs) * p.velocidadB, 3.0)
        }
    }

    @Test fun tempoLejanoNoSeEstira() {
        val p = plan(90.0, 124.0)!!
        assertEquals(PaseDj.RELEVO, p.pase)
        assertEquals(1.0, p.velocidadB, 0.0)
        // Llega hasta el final de la que sale y nunca queda un hueco ni un salto de volumen.
        assertEquals(29_800L, p.finMs)
        var previo = p.volumenes(p.inicioMs)
        assertEquals(0f, previo.second, 0.01f)
        for (t in p.inicioMs..p.finMs step 40) {
            val v = p.volumenes(t)
            assertEquals(1f, v.first * v.first + v.second * v.second, 0.01f)
            assertTrue(abs(v.first - previo.first) < 0.03f && abs(v.second - previo.second) < 0.03f)
            previo = v
        }
    }

    @Test fun respetaElMargenYLaTonalidad() {
        assertNull(plan(124.0, 124.0, desdeMs = 29_000))
        val lejana = plan(124.0, 124.0, afinidad = AfinidadAutomix.DISTANTE)!!
        assertTrue(lejana.duracionMs < plan(124.0, 124.0)!!.duracionMs)
    }

    @Test fun losVolumenesNoDejanHuecoNiSaturan() {
        val p = plan(124.0, 126.0)!!
        assertEquals(1f, p.volumenes(p.inicioMs).first, 0.01f)
        assertEquals(0f, p.volumenes(p.inicioMs).second, 0.01f)
        assertEquals(0f, p.volumenes(p.finMs).first, 0.01f)
        assertEquals(1f, p.volumenes(p.finMs).second, 0.01f)
        for (t in p.inicioMs..p.finMs step 50) {
            val (a, b) = p.volumenes(t)
            assertTrue(a * a + b * b in 0.75f..1.45f)
        }
    }

    private fun tono(hz: Double, segundos: Double) =
        ShortArray((segundos * fs).toInt() * 2) { (sin(2 * PI * hz * (it / 2) / fs) * 9000).toInt().toShort() }

    private fun Balance.pasar(datos: ShortArray, desdeMs: Double): ShortArray {
        val out = ArrayList<Short>(datos.size)
        var i = 0
        while (i < datos.size) {
            val n = minOf(2048, datos.size - i)
            marcar(desdeMs + i / 2 * 1000.0 / fs)
            val b = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder())
            repeat(n) { b.putShort(datos[i + it]) }
            b.flip()
            queueInput(b)
            val s = output.order(ByteOrder.nativeOrder())
            while (s.remaining() >= 2) out += s.short
            i += n
        }
        return out.toShortArray()
    }

    private fun nivel(s: ShortArray, desdeS: Double, hastaS: Double): Double {
        val r = (desdeS * fs).toInt() * 2 until minOf((hastaS * fs).toInt() * 2, s.size)
        return sqrt(r.sumOf { s[it].toDouble() * s[it] } / r.count())
    }

    private fun balance() = Balance().apply {
        configure(AudioProcessor.AudioFormat(fs, 2, C.ENCODING_PCM_16BIT))
        flush()
    }

    private val mezcla = PlanDj(PaseDj.MEZCLA, 100_000, 104_000, 108_000, 0, 4_000, 500.0)

    @Test fun losGravesPasanDeUnaAOtraEnElGolpe() {
        val sale = balance().apply { guion = GuionDj(mezcla, false) }.pasar(tono(60.0, 4.0), 102_000.0)
        val entra = balance().apply { guion = GuionDj(mezcla, true) }.pasar(tono(60.0, 4.0), 2_000.0)
        // Antes del golpe solo se oye el bajo de la que sale; después, solo el de la nueva.
        assertTrue(nivel(entra, 0.5, 1.6) < nivel(sale, 0.5, 1.6) * 0.2)
        assertTrue(nivel(sale, 2.2, 3.8) < nivel(entra, 2.2, 3.8) * 0.2)
        // El resto de la canción pasa igual, solo con su volumen de presentación.
        val voz = balance().apply { guion = GuionDj(mezcla, true) }.pasar(tono(2_000.0, 1.0), 2_500.0)
        assertEquals(nivel(tono(2_000.0, 1.0), 0.2, 0.8) * mezcla.volumenEntra(103_000.0), nivel(voz, 0.2, 0.8), 400.0)
    }

    @Test fun enElRelevoLaQueSaleSeAdelgaza() {
        val p = PlanDj(PaseDj.RELEVO, 100_000, 103_000, 106_000, 0, 3_000, 500.0)
        val bajo = balance().apply { guion = GuionDj(p, false) }.pasar(tono(120.0, 6.0), 100_000.0)
        val voz = balance().apply { guion = GuionDj(p, false) }.pasar(tono(2_000.0, 6.0), 100_000.0)
        // Los dos bajan de volumen; lo que se adelgaza es el bajo frente a la voz.
        assertEquals(1.0, nivel(bajo, 0.1, 0.6) / nivel(voz, 0.1, 0.6), 0.1)
        assertTrue(nivel(bajo, 4.4, 5.2) < nivel(voz, 4.4, 5.2) * 0.2)
    }

    @Test fun moverLaVelocidadNoTruena() {
        val b = balance().apply { guion = GuionDj(mezcla, true) }
        val t = tono(60.0, 2.0)
        val mitad = t.size / 2
        val x = b.pasar(t.copyOfRange(0, mitad), 1_000.0)
        // Media3 vacía los procesadores al cambiar la velocidad, aunque el audio siga de corrido.
        b.flush()
        val y = b.pasar(t.copyOfRange(mitad, t.size), 1_000.0 + mitad / 2 * 1000.0 / fs)
        val s = x + y
        val normal = (mitad - 4_000 until mitad - 200 step 2).maxOf { abs(s[it + 2] - s[it]) }
        assertTrue(abs(s[mitad] - s[mitad - 2]) <= normal * 1.2)
    }

    @Test fun sinGuionElAudioPasaIgual() {
        val t = tono(300.0, 0.5)
        assertTrue(t.contentEquals(balance().pasar(t, 0.0)))
    }

    @Test fun elCorrectorQuitaElDesfase() {
        for (desfase in listOf(70.0, -45.0)) {
            val c = CorrectorDj(mezcla)
            var velocidad = 1.0
            var b = desfase
            var a = 100_000.0
            for (reloj in 0L..9_000L step 40) {
                c.revisar(reloj, a.toLong(), b.toLong())?.let { velocidad = it }
                a += 40
                b += 40 * velocidad
            }
            assertEquals(0.0, b - (a - 100_000), 12.0)
            assertEquals(1.0, velocidad, 0.0)
            assertNotNull(c.errorMs)
        }
    }

    @Test fun unDesfaseGrandeSeQuitaAntesDelGolpe() {
        // El reproductor cambia de velocidad medio segundo después de pedírselo: lo que ya estaba procesado suena igual.
        for (desfase in listOf(-131.0, 110.0)) {
            val c = CorrectorDj(mezcla)
            val pedidas = ArrayDeque(List(12) { 1.0 })
            var pedida = 1.0
            var b = desfase
            for (reloj in 0L..4_000L step 40) {
                c.revisar(reloj, 100_000 + reloj, b.toLong())?.let { pedida = it }
                pedidas += pedida
                b += 40 * pedidas.removeFirst()
            }
            assertEquals(0.0, b - 4_040, 12.0)
            assertEquals(desfase, c.primeroMs!!, 2.0)
        }
    }

    @Test fun contadaAlDobleDuraLoMismoEnSegundos() {
        val (lenta, el) = bateria(75.0, 60)
        val (rapida, er) = bateria(150.0, 60)
        val (nueva, en) = bateria(76.0, 60)
        fun plan(r: RejillaAutomix.Resultado?, e: EnergiaAutomix?) =
            planearDj(r, nueva, e, en, 59_800, 0, 0, salidaMs = 45_000, entradaMs = 20_000)!!
        val a = plan(lenta, el)
        val b = plan(rapida, er)
        assertEquals(PaseDj.MEZCLA, b.pase)
        assertTrue("$a\n$b", b.duracionMs >= a.duracionMs * 0.8 && b.duracionMs >= 10_000)
        // El golpe cae en un tiempo de verdad de la nueva, no en medio de dos.
        val p = nueva!!.pulso
        val tiempos = (b.cambioB - p.referenciaMs) / p.periodoMs
        assertEquals(Math.round(tiempos).toDouble(), tiempos, 0.05)
    }

    @Test fun yaAlineadasNoSeTocan() {
        val c = CorrectorDj(mezcla)
        for (reloj in 0L..8_000L step 40) assertNull(c.revisar(reloj, 100_000 + reloj, reloj + 4))
    }

    @Test fun vuelveASuVelocidadSinEscalones() {
        for (v in listOf(1.08, 0.93, 1.002)) {
            val pasos = regresoDeTempo(v)
            assertEquals(1f, pasos.last(), 0f)
            var previo = v
            for (p in pasos) { assertTrue(abs(p - previo) < 0.0065); previo = p.toDouble() }
        }
    }

    /** El ritmo pega siempre igual; la voz solo está donde dice [canta], con huecos entre frases. */
    private fun cancion(segundos: Int, canta: (Double) -> Boolean) = EnergiaAutomix(0, segundos * 1000L).also { e ->
        for (v in 0 until segundos * 4) {
            val t = v / 4.0
            val voz = if (canta(t) && v % 12 < 10) 0.012 else 0.0
            e.medir(v * 250_000L, (v + 1) * 250_000L, 0.03 + voz, 0.02, 0.5f, 0.003 + voz)
        }
    }

    @Test fun saleCuandoSeAcabaLaVozAunqueElRitmoSiga() {
        val e = cancion(200) { it < 172 }
        assertEquals(172_000.0, PuntosDj.salida(e, 200_000, 200_000)!!.toDouble(), 1_500.0)
    }

    @Test fun elPerfilEnsenaDondeSeVaLaVoz() {
        val v = PuntosDj.perfil(cancion(200) { it < 172 }, 160_000, 184_000).split(" ").map { it.toInt() }
        assertEquals(12, v.size)
        assertTrue(v.take(6).max() <= 3 && v.takeLast(6).min() >= 5)
    }

    @Test fun unPuenteNoEsElFinal() {
        // Se calla, y regresa al último coro.
        val e = cancion(200) { it < 140 || it in 158.0..186.0 }
        assertEquals(186_000.0, PuntosDj.salida(e, 200_000, 200_000)!!.toDouble(), 1_500.0)
    }

    @Test fun siCantaHastaElFinalNoSeCorta() {
        assertNull(PuntosDj.salida(cancion(200) { true }, 200_000, 200_000))
        assertNull(PuntosDj.entrada(cancion(60) { true }, 0, 56_000))
    }

    @Test fun nuncaSeCortaDeMas() {
        assertEquals(160_000L, PuntosDj.salida(cancion(200) { it < 145 }, 200_000, 200_000))
        assertEquals(PuntosDj.CORTE_FINAL_MS, PuntosDj.corteFinal(300_000))
        assertEquals(24_000L, PuntosDj.corteFinal(120_000))
    }

    @Test fun laVozDeLaNuevaLlegaEnElGolpe() {
        assertEquals(22_000.0, PuntosDj.entrada(cancion(60) { it > 22 }, 0, 56_000)!!.toDouble(), 1_500.0)
        val (ra, ea) = bateria(124.0, 60)
        val (rb, eb) = bateria(126.0, 60)
        for ((b, eB) in listOf(rb to eb, bateria(90.0, 60))) {
            val p = planearDj(ra, b, ea, eB, 59_800, 0, 0, salidaMs = 35_000, entradaMs = 24_000)!!
            assertTrue(p.cambioMs in 32_500L..36_000L)
            assertTrue(p.finMs < 47_000)
            assertEquals(24_000.0, p.cambioB.toDouble(), 700.0)
            assertTrue(p.posicionB in 10_000L..PuntosDj.CORTE_INICIO_MS)
        }
        // Una intro larguísima no se brinca completa.
        assertTrue(planearDj(ra, rb, ea, eb, 59_800, 0, 0, salidaMs = 35_000, entradaMs = 50_000)!!.posicionB <= PuntosDj.CORTE_INICIO_MS + 600)
    }

    @Test fun siYaPasoElPuntoSeMezclaAlFinal() {
        val (ra, ea) = bateria(124.0, 60)
        val (rb, eb) = bateria(126.0, 60)
        val p = planearDj(ra, rb, ea, eb, 59_800, 0, 36_000, salidaMs = 35_000, entradaMs = 24_000)!!
        assertTrue(p.inicioMs >= 36_000 && p.finMs > 55_000)
    }

    /** Lo que midió un celular: dB por debajo de lo más alto, cada dos segundos. */
    private fun medida(db: List<Int>) = EnergiaAutomix(0, db.size * 2_000L).also { e ->
        db.forEachIndexed { i, v ->
            for (k in 0 until 8) {
                val t = (i * 8 + k) * 250_000L
                val medio = 0.05 * Math.pow(10.0, -v / 10.0)
                e.medir(t, t + 250_000L, 0.06 + medio, 0.03, 0.5f, medio)
            }
        }
    }

    @Test fun elDesvanecidoDelFinalNoTapaElCambioDeParte() {
        // La voz se va 36 s antes y al final hay eco.
        val con = listOf(1,1,1,2,1,2,2,1,2,2,1,1,1,1,2,2,0,2,4,2,5,7,6,7,5,3,4,4,4,5,4,4,4,4,4,21)
        val fin = con.size * 2_000L
        val salida = PuntosDj.salida(medida(con), fin, 226_000)!!
        assertTrue("$salida de $fin", fin - salida in 28_000L..40_000L)
        // Llegan cantando hasta el final: no hay nada que recortar.
        for (llena in listOf(
            listOf(3,2,3,2,1,0,1,1,3,0,1,1,1,3,1,1,0,2,1,4,5,6,3,4,3,2,1,1,1,1,1,1,1,1,1,0,16),
            listOf(4,2,2,3,3,2,4,2,4,2,1,2,2,3,3,2,3,3,3,3,5,2,0,1,2,2,2,2,2,5,3,3,7,9,11,15,21),
        )) {
            val s = PuntosDj.salida(medida(llena), llena.size * 2_000L, 200_000)
            assertTrue("$s", s == null || llena.size * 2_000L - s < 14_000)
        }
    }

    private fun verso(ms: Long, t: String) = dev.moros.onix.data.Letras.Linea(ms, t)

    @Test fun laLetraDiceCuandoCantan() {
        val l = listOf(verso(0, ""), verso(14_000, "uno"), verso(20_000, "dos"), verso(40_000, "tres"), verso(170_000, "cuatro y ya"), verso(174_000, "♪"))
        assertEquals(PuntosDj.Voz(14_000, 174_000), PuntosDj.vozDe(l, 200_000))
        // Sin renglón de cierre, se calcula por lo largo del verso.
        assertTrue(PuntosDj.vozDe(l.dropLast(1), 200_000)!!.hastaMs in 172_000L..175_500L)
        // De otra versión más larga, o casi vacía: no sirve.
        assertNull(PuntosDj.vozDe(l, 160_000))
        assertNull(PuntosDj.vozDe(l.take(3), 200_000))
    }

    /** Batería que arranca en [entra]; antes, casi nada. */
    private fun conIntroCallada(bpm: Double, segundos: Int, entra: Int): Pair<RejillaAutomix.Resultado?, EnergiaAutomix> {
        val (r, llena) = bateria(bpm, segundos)
        val e = EnergiaAutomix(0, segundos * 1000L)
        for (v in 0 until segundos * 4) {
            val w = llena.ventanaDj(v * 250L + 125) ?: continue
            val k = if (v < entra * 4) 0.005 else 1.0
            e.medir(v * 250_000L, (v + 1) * 250_000L, w.potencia * k, w.potenciaGrave * k, 0.5f, w.potenciaMedia * k)
        }
        return r to e
    }

    @Test fun laNuevaSePresentaDondeYaSeOye() {
        val (ra, ea) = bateria(87.0, 70)
        for (bpm in listOf(89.0, 124.0)) {
            // Diez segundos casi mudos y ahí mismo empieza a cantar; la otra dejó de cantar 23 s antes del final.
            val (rb, eb) = conIntroCallada(bpm, 60, 10)
            assertEquals(10_000.0, PuntosDj.audible(eb, 0).toDouble(), 600.0)
            val p = planearDj(ra, rb, ea, eb, 69_800, 0, 0, salidaMs = 46_000, entradaMs = 10_000)!!
            assertTrue("$p", p.posicionB in 9_200L..10_800L)
            // Tiene varios segundos para subir antes de que la otra suelte los graves…
            assertTrue("$p", p.cambioMs - p.inicioMs >= 3_000)
            // …y empieza con la que sale todavía cantando: el golpe es donde ella acaba.
            assertTrue("$p", p.inicioMs < 43_500 && p.cambioMs in 43_000L..47_000L)
            assertTrue(p.finMs <= 69_800)
        }
    }

    @Test fun siLaIntroSeOyeSuVozCaeEnElGolpe() {
        val (ra, ea) = bateria(100.0, 70)
        val (rb, eb) = bateria(100.0, 60)
        val p = planearDj(ra, rb, ea, eb, 69_800, 0, 0, salidaMs = 46_000, entradaMs = 20_000)!!
        assertEquals(20_000.0, p.cambioB.toDouble(), 700.0)
        assertEquals(46_000.0, p.cambioMs.toDouble(), 2_600.0)
    }

    @Test fun elVolumenVaDentroDelAudioYSinEscalones() {
        val sale = balance().apply { guion = GuionDj(mezcla, false) }.pasar(tono(2_000.0, 9.5), 99_500.0)
        val entra = balance().apply { guion = GuionDj(mezcla, true) }.pasar(tono(2_000.0, 8.0), 0.0)
        val lleno = nivel(tono(2_000.0, 1.0), 0.1, 0.9)
        assertEquals(lleno, nivel(sale, 0.0, 0.4), lleno * 0.03)
        assertTrue(nivel(sale, 8.4, 9.4) < lleno * 0.02)
        assertTrue(nivel(entra, 0.0, 0.2) < lleno * 0.05)
        assertEquals(lleno, nivel(entra, 7.7, 7.99), lleno * 0.03)
        // Cada 50 ms cambia poquito: nada aparece ni desaparece de golpe.
        for (s in listOf(sale, entra)) (0 until (s.size / 2 / 2_205) - 1).map { nivel(s, it * 0.05, (it + 1) * 0.05) }.zipWithNext { a, b ->
            assertTrue(abs(a - b) < lleno * 0.06)
        }
    }

    @Test fun laSiguienteDeLaColaNoSeCuelaPorElOtroReproductor() {
        val g = GuionDj(mezcla, false)
        assertEquals(1.0, g.volumen(99_000.0), 0.001)
        g.volumen(107_900.0)
        assertEquals(0.0, g.volumen(200.0), 0.0)
    }

    @Test fun siLaAppSeTrabaSeRecorreATiemposEnteros() {
        val p = mezcla.corrida(2)
        assertEquals(1_000L, p.inicioMs - mezcla.inicioMs)
        assertEquals(mezcla.duracionMs, p.duracionMs)
        assertEquals(mezcla.cambioB, p.cambioB)
    }
}
