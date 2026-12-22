package dev.moros.onix.ui

import androidx.compose.animation.core.CubicBezierEasing
import org.junit.Assert.assertEquals
import org.junit.Test

class SalidaBienvenidaTest {
    @Test fun terminaSinFallarEnElFotogramaDelReporte() {
        assertEquals(1f, SALE_RULETA.transform(0.99999994f), 0f)
        assertEquals(1f, SALE_RULETA.transform(1f), 0f)
    }

    @Test fun conservaLaCurvaHastaElMargenFinal() {
        val original = CubicBezierEasing(0.45f, 0f, 0.75f, 0.4f)
        for (paso in 0 until 10000) {
            val avance = paso / 10000f
            assertEquals(original.transform(avance), SALE_RULETA.transform(avance), 0f)
        }
    }
}
