package dev.moros.onix.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Que la aguja caiga donde dice la canción en cualquier celular, y que el disco no se encime con lo de arriba ni lo de abajo. */
class MedidasDiscoTest {
    /** ancho × lo que queda arriba del título: de un celular chico a una tableta. */
    private val pantallas = listOf(320f to 250f, 360f to 308f, 360f to 430f, 411f to 558f, 411f to 502f, 430f to 640f, 800f to 850f)
    private fun medidas(p: Pair<Float, Float>) = MedidasDisco(p.first, p.second, 56f)

    @Test fun laAgujaQuedaALaDistanciaQueToca() = pantallas.forEach { p ->
        val m = medidas(p)
        for (i in 0..20) {
            val r = m.radioDe(i / 20f)
            assertEquals("$p en $i", r, (m.aguja(r) - m.centro).getDistance(), 0.5f)
            assertEquals("$p en $i", i / 20f, m.avanceDe(r), 0.001f)
        }
    }

    @Test fun laAgujaVaPorLaDerechaYNoTapaLaEtiqueta() = pantallas.forEach { p ->
        val m = medidas(p)
        for (t in listOf(0f, 0.5f, 1f)) {
            val a = m.aguja(m.radioDe(t))
            assertTrue("$p: a la derecha del centro", a.x > m.centro.x)
            assertTrue("$p: dentro de la pantalla", a.x < p.first && a.y > 0f)
        }
        assertTrue("$p: acaba antes de la etiqueta", m.adentro > m.etiqueta + 8f)
    }

    @Test fun laEtiquetaCabeEntreLaCabezaYElTitulo() = pantallas.forEach { p ->
        val m = medidas(p)
        assertTrue("$p arriba", m.centro.y - m.etiqueta >= 40f)
        assertTrue("$p abajo", m.centro.y + m.etiqueta <= p.second - 32f)
    }

    @Test fun elBrazoSeTomaPorLaPuntaYElDiscoPorLoDemas() {
        val m = medidas(411f to 558f)
        val r = m.radioDe(0.4f)
        assertTrue(m.tomaElBrazo(m.aguja(r) + Offset(12f, 12f), r))
        assertFalse(m.tomaElBrazo(m.centro, r))
        assertFalse(m.tomaElBrazo(m.centro - Offset(120f, 0f), r))
        assertTrue(m.enElDisco(m.centro - Offset(120f, 0f)))
        assertFalse(m.enElDisco(Offset(m.centro.x, m.centro.y + m.radio + 1f)))
    }

    @Test fun unaVueltaCompletaSonTrescientosSesentaGrados() {
        val c = Offset(100f, 100f)
        fun en(g: Int) = c + Offset(kotlin.math.cos(g * Math.PI / 180).toFloat(), kotlin.math.sin(g * Math.PI / 180).toFloat()) * 80f
        var suma = 0f
        for (g in 0 until 360 step 5) suma += giroEntre(c, en(g), en(g + 5))
        assertEquals(360f, suma, 0.5f)
        var regreso = 0f
        for (g in 90 downTo -85 step 5) regreso += giroEntre(c, en(g), en(g - 5))
        assertEquals(-180f, regreso, 0.5f)
        // Encima del centro el dedo no dice hacia dónde gira.
        assertTrue(abs(giroEntre(c, c + Offset(4f, 0f), c + Offset(-4f, 2f))) == 0f)
    }
}
