package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutocorrelacionAutomixTest {
    @Test
    fun reconoceBajosA120ConContratiemposYVariacion() {
        val detector = DetectorPulsoAutomix(0, 10_000)
        repeat(20) { i ->
            val ms = 155L + i * 500L + if (i % 4 == 1) 10 else 0
            detector.medir(ms * 1000, 0.32, 0.32)
            detector.medir((ms + 210) * 1000, 0.08, 0.08)
        }
        val lectura = detector.detectar()
        val pulso = checkNotNull(lectura.pulso)
        assertEquals(500.0, pulso.periodoMs, 5.0)
        assertTrue(pulso.primerGolpeMs in 145L..165L)
        assertTrue(pulso.confianza in 0.5..1.0)
        assertTrue(lectura.diagnostico.orEmpty().contains("autocorrelación · graves"))
    }

    @Test
    fun detectaPercusionAunqueNoHayaGraves() {
        val detector = DetectorPulsoAutomix(0, 10_000)
        repeat(16) { i -> detector.medir((105L + i * 600L) * 1000, 0.0, 0.0, 0.12) }
        val lectura = detector.detectar()
        assertEquals(600.0, checkNotNull(lectura.pulso).periodoMs, 5.0)
        assertTrue(lectura.diagnostico.orEmpty().contains("percusión"))
    }

    @Test
    fun usaUnTramoAnteriorSinProyectarSobreUnaColaSinRitmo() {
        val detector = DetectorPulsoAutomix(0, 18_000)
        repeat(18) { i -> detector.medir((3125L + 500 * i) * 1000, 0.0, 0.0, 0.4) }
        val aleatorio = kotlin.random.Random(1311)
        var ms = 12_000L
        while (ms < 17_900) {
            detector.medir(ms * 1000, 0.0, 0.0, 0.4)
            ms += aleatorio.nextLong(90, 235)
        }
        val lectura = detector.detectar(10_000L..18_000L, final = true)
        assertTrue(lectura.diagnostico.orEmpty(), lectura.diagnostico.orEmpty().contains("antes del final"))
        val pulso = checkNotNull(lectura.pulso)
        assertEquals(500.0, pulso.periodoMs, 5.0)
        val entrada = PulsoAutomix(500.0, 125.0, 125L, 8_125L)
        assertNull(entradaAlPulso(15_000, pulso, entrada).inicioMs)
        // La rejilla trabaja en ventanas de 10 ms y corrige la fase con la media de los golpes.
        val plan = checkNotNull(entradaAlPulso(10_500, pulso, entrada).inicioMs)
        assertEquals(10_500.0, plan.toDouble(), 5.0)
    }

    @Test
    fun alineaOchentaYCientoSesentaSinModificarLaVelocidad() {
        for ((a,b) in listOf(750.0 to 375.0, 375.0 to 750.0)) {
            val salida = PulsoAutomix(a, 10_100.0, 10_100, 18_000)
            val entrada = PulsoAutomix(b, 150.0, 150, 8_500)
            val plan = entradaAlPulso(13_000, salida, entrada)
            assertEquals(12_950L, plan.inicioMs)
            assertTrue(plan.motivo.contains("doble tiempo"))
            assertNull(entradaAlPulso(13_000, salida, entrada.copy(periodoMs = b * 1.06)).inicioMs)
        }
    }

    @Test
    fun noInventaRitmoEnRuidoDePercusion() {
        val aleatorio = kotlin.random.Random(310)
        repeat(50) {
            val detector = DetectorPulsoAutomix(0, 18_000)
            var ms = 100L
            while (ms < 18_000) {
                detector.medir(ms * 1000, 0.0, 0.0, aleatorio.nextDouble())
                ms += aleatorio.nextLong(100, 520)
            }
            assertNull(detector.detectar(10_000L..18_000L, final = true).pulso)
        }
    }

    @Test
    fun alargaLaPresenciaConUnFinalSuaveYConservaLosExtremos() {
        val plan = FundidoAutomix.elegir(3000, 1250)
        assertEquals(8000L, plan.duracionMs)
        assertEquals(0f, plan.gananciaEntrada(0f), 0f)
        assertEquals(1f, plan.gananciaEntrada(1f), 0f)
        val ganancias = (0..100).map { plan.gananciaEntrada(it / 100f) }
        assertTrue(ganancias.zipWithNext().all { (a, b) -> a <= b })
        assertTrue(ganancias[10] > 0.08f)
        assertEquals(4250L, plan.extremosSuavesMs)
        val fuerte = FundidoAutomix.elegir(0L, 0L)
        assertEquals(2500L, fuerte.duracionMs)
        assertEquals(fuerte.gananciaEntrada(0.25f), fuerte.copy(duracionMs = 5500L).gananciaEntrada(0.25f), 0f)
    }
}
