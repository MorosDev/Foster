package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FundidoAutomixTest {
    private fun perfil(desdeMs: Long = 0, potencia: (Long) -> Double): EnergiaAutomix {
        val energia = EnergiaAutomix(desdeMs, desdeMs + 10_000)
        repeat(1000) { i ->
            val ms = desdeMs + i * 10
            energia.medir(ms * 1000, (ms + 10) * 1000, potencia(i * 10L))
        }
        return energia
    }

    @Test
    fun adelantaLaEntradaCuandoCoincidenUnFinalDebilYUnaIntroSuave() {
        val final = perfil(170_000) { if (it >= 6000) 0.0002 else 0.02 }
        val entrada = perfil { if (it < 2000) 0.0002 else 0.02 }
        val plan = FundidoAutomix.elegir(final.tramoSuaveMs(180_000, false), entrada.tramoSuaveMs(0, true))
        assertEquals(8000L, plan.duracionMs)
        assertTrue(plan.adaptado)
        // Cuatro segundos antes del relevo la entrante ya tiene presencia; el plan anterior apenas arrancaba.
        assertTrue(plan.gananciaEntrada(0.5f) > 0.5f)
    }

    @Test
    fun conservaElNivelDeLaSalienteMientrasSubeUnaIntroduccionSuave() {
        val plan = FundidoAutomix.elegir(0, 4000)
        assertEquals(6500L, plan.duracionMs)
        assertTrue(plan.gananciaEntrada(0.5f) < 0.5f)
        assertEquals(0f, plan.gananciaEntrada(0f), 0f)
        assertEquals(1f, plan.gananciaEntrada(1f), 0f)
        assertEquals(0.5f, plan.gananciaEntrada(plan.centro), 0.00001f)
    }

    @Test
    fun evaluaLasPosicionesQueSuenanSinContarDosVecesElSilencioOmitido() {
        val final = perfil { if (it >= 8000) 0.0 else 0.02 }
        val entrada = perfil { if (it < 3000) 0.0 else 0.02 }
        val plan = FundidoAutomix.elegir(final.tramoSuaveMs(8000, false), entrada.tramoSuaveMs(2850, true))
        assertEquals(2500L, plan.duracionMs)
        assertEquals(0.5f, plan.centro, 0f)
    }

    @Test
    fun usaElFundidoBaseSiHaySilencioSinReferenciaOHuecosEnLasMuestras() {
        val vacio = perfil { 0.0 }
        val incompleto = EnergiaAutomix(0, 10_000)
        incompleto.medir(1_000_000, 10_000_000, 0.02)
        assertNull(vacio.tramoSuaveMs(0, true))
        assertNull(incompleto.tramoSuaveMs(0, true))
        val plan = FundidoAutomix.elegir(3000, incompleto.tramoSuaveMs(0, true))
        assertFalse(plan.adaptado)
        assertEquals(4000L, plan.duracionMs)
    }
}
