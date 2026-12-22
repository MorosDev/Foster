package dev.moros.onix.playback

import org.junit.Assert.*
import org.junit.Test

class EstiloAutomixTest {
    @Test fun elEstiloSigueAlAjusteYSinDjSiempreEsSuave() {
        try {
            EstadoAutomix.cambiarMezclaDj(false)
            assertEquals(EstiloAutomix.SUAVE, EstiloAutomix.de(EstadoAutomix.mezclaDj.value))
            EstadoAutomix.cambiarMezclaDj(true)
            assertEquals(if (EstadoAutomix.conDj) EstiloAutomix.DJ else EstiloAutomix.SUAVE,
                EstiloAutomix.de(EstadoAutomix.mezclaDj.value))
        } finally {
            EstadoAutomix.cambiarMezclaDj(true)
        }
    }
}
