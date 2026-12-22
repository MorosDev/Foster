package dev.moros.onix.playback

import org.junit.Assert.*
import org.junit.Test

class EstiloAutomixTest {
    @Test fun sinTocarNadaAutomixUsaTodo() {
        // El Foster normal no lee ni enseña ajustes: estos valores son los que mezclan.
        val e = EstadoAutomix
        for (a in listOf(e.alinear, e.mezclaDj, e.intenso, e.armonia, e.frases, e.compensar)) assertTrue(a.value)
        assertEquals(EstiloAutomix.DJ, EstiloAutomix.de(e.mezclaDj.value))
        assertEquals(EstiloAutomix.SUAVE, EstiloAutomix.de(false))
    }
}
