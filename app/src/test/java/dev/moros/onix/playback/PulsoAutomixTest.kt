package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

class PulsoAutomixTest {
    @Test
    fun conservaUnAtaqueAisladoAunqueNoHayaRejilla() {
        val detector = DetectorPulsoAutomix(0, 2_000)
        for (ms in 5L..1_995L step 10L) {
            val ataque = if (ms in 655L..685L) 0.2 else 0.0
            detector.medir(ms * 1_000, 0.0, ataque, ataque)
        }
        val lectura = detector.detectar()
        assertNull(lectura.pulso)
        assertTrue(lectura.acentos.any { it.ms in 635L..685L && it.fuerza >= 0.8f })
    }

    @Test
    fun alineaUnAcentoCercanoSinExigirTemposIguales() {
        val entrada = listOf(AcentoAutomix(55, 3f), AcentoAutomix(665, 2f))
        val final = listOf(AcentoAutomix(14_335, 3f), AcentoAutomix(14_735, 0.55f))
        assertEquals(14_070L, entradaPorAcentos(14_054, 0, final, entrada)?.inicioMs)
        assertNull(entradaPorAcentos(13_000, 0, final, entrada))
        assertNull(entradaPorAcentos(14_054, 0, final, emptyList()))
    }

    @Test
    fun recuperaElPulsoLocalCuandoCambiaElRitmoDentroDelTramo() {
        val detector = DetectorPulsoAutomix(0, 18_000)
        repeat(15) { detector.medir((155L + it * 415L) * 1_000, 0.4, 0.4) }
        repeat(15) { detector.medir((9_155L + it * 515L) * 1_000, 0.4, 0.4) }
        assertNull(detector.detectar().pulso)
        val entrada = checkNotNull(detector.detectar(0L..6_000L).pulso)
        val final = checkNotNull(detector.detectar(9_000L..17_000L).pulso)
        assertEquals(415.0, entrada.periodoMs, 5.0)
        assertEquals(515.0, final.periodoMs, 5.0)
        assertNull(detector.detectar(6_500L..8_000L).pulso)
    }

    @Test
    fun encuentraElPulsoEstableConGolpesDeDistintaIntensidad() {
        val detector = DetectorPulsoAutomix(9_000L, 19_000L)
        repeat(18) { i ->
            val ms = 9_175L + i * 515L
            val amplitud = if (i % 2 == 0) 0.4 else 0.19
            detector.medir(ms * 1_000L, amplitud, amplitud)
        }
        val pulso = detector.detectar().pulso
        assertNotNull(pulso)
        checkNotNull(pulso)
        assertEquals(515.0, pulso.periodoMs, 5.0)
        assertEquals(9_175L, pulso.primerGolpeMs)
        assertEquals(17_930.0, pulso.ultimoGolpeMs.toDouble(), 5.0)
    }

    @Test
    fun evitaInventarUnPulsoConGolpesIrregulares() {
        val detector = DetectorPulsoAutomix(0L, 10_000L)
        for (ms in listOf(125L, 325L, 710L, 1_340L, 2_450L, 2_755L, 4_230L, 6_810L, 7_320L, 9_080L)) {
            detector.medir(ms * 1_000L, 0.4, 0.4)
        }
        val lectura = detector.detectar()
        assertNull(lectura.pulso)
        assertTrue(lectura.motivoDescarte.orEmpty().contains("sin un pulso regular"))
    }

    @Test
    fun recuperaUnBomboA120BpmEntreAcentosFuertesAContratiempo() {
        val separado = DetectorPulsoAutomix(0L, 10_000L)
        val soloMezcla = DetectorPulsoAutomix(0L, 10_000L)
        for (ms in 5L until 10_000L step 10L) {
            val bombo = if (ms < 155) 0.0 else 0.16 * exp(-((ms - 155) % 500) / 40.0)
            val contratiempo = if (ms < 405) 0.0 else 0.85 * exp(-((ms - 405) % 500) / 30.0)
            val graves = 0.008 + bombo
            val total = 0.04 + bombo + contratiempo
            separado.medir(ms * 1000, graves, total)
            soloMezcla.medir(ms * 1000, 0.0, total + 4 * graves)
        }
        assertNull(soloMezcla.detectar().pulso)
        val pulso = checkNotNull(separado.detectar().pulso)
        assertEquals(500.0, pulso.periodoMs, 5.0)
        assertEquals(155L, pulso.primerGolpeMs)
    }

    @Test
    fun distingueUnaEntradaLisaDeUnaConPocosGolpes() {
        val detector = DetectorPulsoAutomix(0, 10_000)
        assertNull(detector.detectar().pulso)
        repeat(4) { detector.medir((125L + it * 500) * 1000, 0.2, 0.2) }
        val lectura = detector.detectar()
        assertNull(lectura.pulso)
        assertTrue(lectura.motivoDescarte.orEmpty().contains("4 de 6"))
    }

    @Test
    fun desplazaElCruceParaQueCoincidaElPrimerGolpeEntrante() {
        val saliente = PulsoAutomix(500.0, 10_100.0, 10_100L, 17_100L)
        val entrante = PulsoAutomix(505.0, 250.0, 250L, 8_330L)
        assertEquals(12_850L, entradaAlPulso(13_000L, saliente, entrante).inicioMs)
    }

    @Test
    fun alineaConElSiguientePulsoCuandoLaEntradaEmpiezaDespuesDelPrimero() {
        val saliente = PulsoAutomix(500.0, 10_100.0, 10_100L, 17_100L)
        val entrante = PulsoAutomix(500.0, 250.0, 250L, 8_250L)
        assertEquals(12_950L, entradaAlPulso(13_000L, saliente, entrante, 600L).inicioMs)
        assertNull(entradaAlPulso(13_000L, saliente, entrante, 8_400L).inicioMs)
    }

    @Test
    fun conservaElCruceSiElTempoNoEsCompatible() {
        val saliente = PulsoAutomix(500.0, 10_100.0, 10_100L, 17_100L)
        val entrante = PulsoAutomix(550.0, 250.0, 250L, 8_500L)
        val ajuste = entradaAlPulso(13_000L, saliente, entrante)
        assertNull(ajuste.inicioMs)
        assertTrue(ajuste.motivo.contains("tempos"))
    }

    @Test
    fun evitaAlinearUnGolpeQueQuedaLejosDelUltimoPulsoDetectado() {
        val saliente = PulsoAutomix(500.0, 10_100.0, 10_100L, 11_100L)
        val entrante = PulsoAutomix(500.0, 250.0, 250L, 8_250L)
        val ajuste = entradaAlPulso(13_000L, saliente, entrante)
        assertNull(ajuste.inicioMs)
        assertTrue(ajuste.motivo.contains("punto de cruce"))
    }
}
