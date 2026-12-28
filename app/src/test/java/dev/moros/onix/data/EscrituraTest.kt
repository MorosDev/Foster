package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Una portada que se escribe sola: la luz y lo que va apareciendo salen de las mismas cuentas, y si no coinciden se ve la pluma por un lado y las letras por otro. */
class EscrituraTest {
    private val n = 100
    // Una raya acostada arriba y otra parada que la cruza.
    private val e = Escritura(listOf(listOf(.1f, .3f, .9f, .3f), listOf(.5f, .1f, .5f, .9f)), 6f)
    private val mapa = e.mapa(n)
    private fun hora(x: Float, y: Float) = (mapa[(y * n).toInt() * n + (x * n).toInt()] ushr 8) * Escritura.TOPE / 65535f

    @Test fun `tarda lo que se le dice`() = assertEquals(Escritura.ESPERA + 6f, e.fin, .01f)

    @Test fun `aparece en el orden en que se escribe`() {
        assertTrue(hora(.2f, .3f) < hora(.8f, .3f))
        assertTrue("el segundo trazo va después", hora(.8f, .3f) < hora(.5f, .6f))
        assertTrue(hora(.5f, .6f) < hora(.5f, .85f))
        assertTrue("donde se cruzan manda el primero", hora(.5f, .3f) < hora(.8f, .3f))
    }

    @Test fun `la pluma va donde esta apareciendo`() {
        val p = FloatArray(3)
        for ((x, y) in listOf(.3f to .3f, .7f to .3f, .5f to .7f)) {
            e.pluma(hora(x, y), p)
            assertEquals(x, p[0], .03f)
            assertEquals(y, p[1], .03f)
            assertTrue(p[2] > .9f)
        }
        e.pluma(0f, p)
        assertEquals("todavía no baja", 0f, p[2], .001f)
        e.pluma(e.fin + 1f, p)
        assertEquals("ya se fue", 0f, p[2], .001f)
    }

    @Test fun `ya que acabo todo esta escrito`() {
        // Lo que tarda la bruma más lejana: de ahí en adelante la portada se pinta completa, y no debe notarse el cambio.
        assertTrue(mapa.all { (it ushr 8) * Escritura.TOPE / 65535f + (it and 0xFF) * Escritura.TARDA / 255f <= e.fin + Escritura.ACABA })
        assertTrue("sobre el trazo aparece de golpe y lejos no", (mapa[30 * n + 30] and 0xFF) < (mapa[70 * n + 90] and 0xFF) / 4)
    }

    @Test fun `el polvito sale igual para la misma hora`() {
        val a = FloatArray(Escritura.CHISPAS * 3)
        val b = FloatArray(Escritura.CHISPAS * 3)
        e.chispas(3f, a); e.chispas(5f, b); e.chispas(3f, b)
        assertTrue(a.filterIndexed { i, _ -> i % 3 == 2 }.any { it > 0f })
        assertEquals(a.filterIndexed { i, _ -> i % 3 == 2 }, b.filterIndexed { i, _ -> i % 3 == 2 })
        e.chispas(e.fin + 3f, a)
        assertTrue("se acaba", a.filterIndexed { i, _ -> i % 3 == 2 }.all { it == 0f })
    }

    @Test fun `un trazo de un solo punto no la descompone`() {
        val p = FloatArray(3)
        Escritura(listOf(listOf(.5f, .5f, .5f, .5f)), 3f).pluma(1f, p)
        assertTrue(p.all { it.isFinite() })
    }
}
