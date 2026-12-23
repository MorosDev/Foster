package dev.moros.onix.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EncogeBarraTest {
    private val barra = EncogeBarra(umbral = 32f)

    /** Negativo = la lista avanza (el dedo sube). [sobra] = lo que ya no pudo moverse. */
    private fun mover(y: Float, sobra: Float = 0f, x: Float = 0f) =
        barra.onPostScroll(Offset(x, y), Offset(0f, sobra), NestedScrollSource.UserInput)

    @Test fun alBajarSeEncogeYAlSubirSeAbre() {
        repeat(5) { mover(-10f) }
        assertTrue(barra.encogida)
        repeat(5) { mover(10f) }
        assertFalse(barra.encogida)
    }

    @Test fun unTemblorDelDedoNoLaMueve() {
        repeat(20) { mover(-20f); mover(20f) }
        assertFalse(barra.encogida)
        repeat(3) { mover(-20f) }
        repeat(20) { mover(20f); mover(-20f) }
        assertTrue(barra.encogida)
    }

    @Test fun alLlegarAlFinalSeAbre() {
        repeat(5) { mover(-20f) }
        mover(-4f, sobra = -16f)
        assertFalse(barra.encogida)
    }

    @Test fun unaFilaQueCorreDeLadoNoLaEncoge() {
        repeat(10) { mover(0f, x = -60f) }
        assertFalse(barra.encogida)
    }

    @Test fun nuncaLeQuitaMovimientoALaLista() {
        assertEquals(Offset.Zero, mover(-50f))
        assertEquals(Offset.Zero, mover(-4f, sobra = -30f))
    }
}
