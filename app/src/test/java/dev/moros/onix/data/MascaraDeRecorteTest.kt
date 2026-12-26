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
        assertNull("un marco", MascaraDeRecorte.lugar(cuadro { x, y -> y >= 10 && (x in 5..20 || x in 80..95 || y in 10..20) }, n))
        assertNull("una miguita", MascaraDeRecorte.lugar(cuadro { x, y -> x in 40..60 && y in 40..60 }, n))
    }

    /** Encima de su propia portada sí: a los lados sigue estando lo demás de la foto. */
    @Test fun `lo que se veria mal solo sirve nada mas sobre su portada`() {
        fun no(porque: String, m: FloatArray, todas: Boolean = false) = assertFalse(porque, MascaraDeRecorte.lugar(m, n, todas = todas)!!.delante)
        no("chiquita y arriba", busto(hasta = 50))
        no("la foto le corta media cara", cuadro { x, _ -> x in 10..80 })
        no("a una le falta su cuerpo", dos(pieIzq = 75), todas = true)
        assertTrue(MascaraDeRecorte.lugar(busto(), n)!!.delante)
    }

    @Test fun `si la foto apenas le corta el pelo se desvanece en vez de perderse`() {
        assertTrue(MascaraDeRecorte.lugar(busto(desde = 0), n)!!.cortada)
        assertFalse(MascaraDeRecorte.lugar(busto(), n)!!.cortada)
        assertFalse("una cosa cortada no tiene por qué estar delante", MascaraDeRecorte.lugar(cuadro { x, y -> x in 20..70 && y < 80 }, n, acuerdo = 0f, gente = false)!!.delante)
    }

    @Test fun `quien no llega hasta abajo se acomoda con la pantalla cortandole el cuerpo`() {
        assertEquals(0.7f, MascaraDeRecorte.lugar(busto(hasta = 70), n)!!.pie, 0.02f)
    }

    @Test fun `una cabeza que flota sale con todo y barbilla`() {
        assertEquals(0.9f, MascaraDeRecorte.lugar(cuadro { x, y -> y in 20..89 && (if (y < 80) x in 30..70 else x in 42..58) }, n)!!.pie, 0.02f)
        assertEquals("unas piernas largas no: se verían colgando", 0.7f, MascaraDeRecorte.lugar(cuadro { x, y -> y in 20..95 && (if (y < 70) x in 30..70 else x in 42..58) }, n)!!.pie, 0.02f)
    }

    /** Con la orilla manchada solo se acepta si los dos modelos vieron a la misma persona. */
    @Test fun `mientras menos seguros estan los modelos mas limpia tiene que salir`() {
        val manchada = FloatArray(n * n) { i -> val x = i % n; val y = i / n; if (y < 20) 0f else (if (x in 30..70) 1f else if (x in 22..78) 0.4f else 0f) }
        assertNotNull(MascaraDeRecorte.lugar(manchada, n, acuerdo = 0.95f))
        assertNull(MascaraDeRecorte.lugar(manchada, n, acuerdo = 0.3f))
        assertNotNull("limpia y con poco acuerdo sí entra: un dibujo, o alguien de sombrero", MascaraDeRecorte.lugar(busto(), n, acuerdo = 0.3f))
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

    /** La de la derecha es más alta. */
    private fun dos(pieIzq: Int = n) = cuadro { x, y -> (if (y < 60) x in 16..34 && y >= 40 else x in 4..46 && y < pieIzq) || (if (y < 45) x in 66..84 && y >= 25 else x in 54..96) }

    @Test fun `dos personas se pueden poner delante si las dos sirven`() {
        val l = MascaraDeRecorte.lugar(dos(), n)!!
        assertEquals(0.25f, l.alto, 0.02f)
        assertEquals("en medio de las dos", 0.50f, l.centro, 0.02f)
        assertTrue("caben las dos cabezas ${l.ancho}", l.ancho in 0.68f..0.8f)
        assertEquals("sola, le basta con que quepa casi todo el cuerpo", 0.46f, MascaraDeRecorte.lugar(busto(), n, todas = true)!!.ancho, 0.02f)
    }

    @Test fun `el titulo pegado a la cabeza se quita`() {
        val gente = busto()
        val conTitulo = FloatArray(n * n) { if (it / n in 4..19 && it % n in 10..90) 1f else gente[it] }
        val solo = MascaraDeRecorte.soloPersonas(conTitulo, gente, n)
        assertEquals(0f, solo[8 * n + 20], 0f)
        assertEquals(1f, solo[60 * n + 50], 0f)
        assertTrue(MascaraDeRecorte.acuerdo(conTitulo, gente) < 0.85f)
        assertEquals(1f, MascaraDeRecorte.acuerdo(gente, gente), 0f)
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
