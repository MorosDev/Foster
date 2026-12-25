package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MascaraDeRecorteTest {
    private val n = 100

    private fun cuadro(f: (Int, Int) -> Boolean) = FloatArray(n * n) { if (f(it % n, it / n)) 1f else 0f }

    /** Una cabeza y unos hombros que llegan hasta abajo. */
    private fun busto(desde: Int = 20, hasta: Int = n) = cuadro { x, y -> y in desde until hasta && (if (y < desde + 25) x in 40..60 else x in 20..80) }

    @Test fun `una persona de busto si se puede poner delante`() {
        val l = MascaraDeRecorte.lugar(busto(), n)
        assertNotNull(l)
        assertEquals(0.20f, l!!.alto, 0.02f)
        assertEquals(0.50f, l.centro, 0.02f)
        assertEquals(1f, l.pie, 0.02f)
    }

    @Test fun `lo que no sirve se queda sin recorte`() {
        assertNull("vacía", MascaraDeRecorte.lugar(cuadro { _, _ -> false }, n))
        assertNull("toda la portada", MascaraDeRecorte.lugar(cuadro { _, _ -> true }, n))
        assertNull("con la cabeza cortada", MascaraDeRecorte.lugar(busto(desde = 0), n))
        assertNull("flotando", MascaraDeRecorte.lugar(busto(hasta = 70), n))
        assertNull("hueca", MascaraDeRecorte.lugar(busto().also { m -> for (y in 45..90) for (x in 40..60) m[y * n + x] = 0f }, n))
    }

    @Test fun `las migajas se quitan y lo grande se queda`() {
        val m = busto().also { it[3 * n + 90] = 1f; it[4 * n + 90] = 1f }
        val p = MascaraDeRecorte.pedazos(m, n)
        assertFalse(p[3 * n + 90])
        assertTrue(p[60 * n + 50])
    }

    @Test fun `dos personas igual de grandes se quedan las dos`() {
        val p = MascaraDeRecorte.pedazos(cuadro { x, y -> y > 30 && (x in 10..35 || x in 60..85) }, n)
        assertTrue(p[60 * n + 20])
        assertTrue(p[60 * n + 70])
    }

    @Test fun `el promedio no cambia lo parejo ni inventa luz`() {
        MascaraDeRecorte.promedio(FloatArray(n * n) { 0.4f }, n, 8).forEach { assertEquals(0.4f, it, 1e-3f) }
        MascaraDeRecorte.promedio(busto(), n, 8).forEach { assertTrue(it in -1e-3f..1.001f) }
    }

    @Test fun `estirar conserva los valores`() {
        val m = MascaraDeRecorte.estirar(floatArrayOf(0f, 1f, 0f, 1f), 2, 40)
        assertEquals(1600, m.size)
        assertEquals(0f, m[0], 1e-3f)
        assertEquals(1f, m[39], 1e-3f)
        assertEquals(0.5f, (m[20 * 40 + 19] + m[20 * 40 + 20]) / 2, 0.02f)
    }

    /** El modelo ve la orilla cuatro puntos más allá de donde está en la foto: tiene que regresar a su lugar. */
    @Test fun `la orilla se pega a la de la foto`() {
        val claro = FloatArray(n * n) { if (it % n < 50) 0.9f else 0.1f }
        val torcida = FloatArray(n * n) { if (it % n < 54) 1f else 0f }
        val a = MascaraDeRecorte.seguirBordes(claro, claro, claro, torcida, n)
        fun en(x: Int) = MascaraDeRecorte.limpia(a, 50 * n + x, claro[x], claro[x], claro[x])
        assertTrue("adentro ${en(47)}", en(47) > 0.9f)
        assertTrue("afuera ${en(52)}", en(52) < 0.5f)
    }
}
