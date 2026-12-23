package dev.moros.onix.ui

import androidx.compose.ui.geometry.Offset
import dev.moros.onix.theme.DiscoSuelto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Que el disco flotante se quede donde lo dejan, siempre a la vista y sin tapar las pestañas. */
class LugarDelDiscoTest {
    private class Pantalla(val ancho: Float, val alto: Float, val dp: Float, val arriba: Float, val abajo: Float) {
        val l = LugarDelDisco(ancho, alto, arriba, abajo, dp)
        /** Donde empieza la píldora de las pestañas. */
        val pildora = alto - abajo - 72f * dp
        override fun toString() = "${ancho}x$alto"
    }

    private val pantallas = listOf(
        Pantalla(720f, 1600f, 1.75f, 42f, 84f), Pantalla(1080f, 2400f, 2.625f, 63f, 126f), Pantalla(720f, 1280f, 2f, 48f, 0f), Pantalla(1600f, 720f, 1.75f, 42f, 0f),
    )

    @Test fun cercaDeSuLugarRegresa() = pantallas.forEach { p ->
        assertNull("$p", p.l.alSoltar(p.l.casa + Offset(-40f, -40f) * p.dp))
        assertEquals("$p", p.l.casa, p.l.de(null))
    }

    @Test fun sueltoQuedaEnLaOrillaMasCercana() = pantallas.forEach { p ->
        val medio = p.alto * 0.4f
        assertTrue("$p", p.l.alSoltar(Offset(p.ancho * 0.2f, medio))!!.izquierda)
        assertFalse("$p", p.l.alSoltar(Offset(p.ancho * 0.7f, medio))!!.izquierda)
        val q = p.l.de(p.l.alSoltar(Offset(p.ancho * 0.2f, medio)))
        assertEquals("$p: a la altura donde lo dejó", medio, q.y, 1f)
    }

    @Test fun nuncaTapaLasPestanasNiSeSale() = pantallas.forEach { p ->
        for (izquierda in listOf(true, false)) for (altura in listOf(-1f, 0f, 0.5f, 1f, 3f)) {
            val c = p.l.caja(DiscoSuelto(izquierda, altura))
            assertTrue("$p $c", c.left >= 0f && c.right <= p.ancho && c.top >= p.arriba && c.bottom <= p.pildora)
        }
        // El dedo lo puede llevar a donde sea de la pantalla, pero no fuera de ella.
        val lejos = p.l.dentro(Offset(9_999f, 9_999f))
        assertTrue("$p", lejos.x + p.l.lado <= p.ancho && lejos.y + p.l.lado <= p.alto - p.abajo)
    }
}
