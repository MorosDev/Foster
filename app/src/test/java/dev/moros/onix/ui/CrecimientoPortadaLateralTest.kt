package dev.moros.onix.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class CrecimientoPortadaLateralTest {
    @Test fun noCreceEnAbajoNiConLetra() {
        assertEquals(0.dp, crecimientoPortadaLateral(60.dp, 100.dp, 0f))
    }

    @Test fun respetaLaColumnaDeIconosYElAltoDisponible() {
        assertEquals(20.dp, crecimientoPortadaLateral(20.dp, 100.dp, 1f))
        assertEquals(12.dp, crecimientoPortadaLateral(20.dp, 12.dp, 1f))
        assertEquals(0.dp, crecimientoPortadaLateral(20.dp, (-4).dp, 1f))
    }

    @Test fun elCrecimientoEsModeradoYProgresivo() {
        assertEquals(24.dp, crecimientoPortadaLateral(60.dp, 100.dp, 1f))
        assertEquals(12.dp, crecimientoPortadaLateral(60.dp, 100.dp, 0.5f))
    }
}
