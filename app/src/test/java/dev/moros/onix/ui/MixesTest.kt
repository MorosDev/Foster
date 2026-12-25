package dev.moros.onix.ui

import androidx.compose.ui.geometry.Rect
import dev.moros.onix.data.EstiloMix
import dev.moros.onix.data.EstiloMixFuera
import dev.moros.onix.data.Mix
import dev.moros.onix.data.PorQueMix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixesTest {
    @Test fun `lo guardado que ya no existe cae al de fabrica`() {
        for (c in listOf(null, "", "uno que se quito")) {
            assertEquals(EstiloMix.CARTA, EstiloMix.de(c))
            assertEquals(EstiloMixFuera.INICIO, EstiloMixFuera.de(c))
        }
        for (e in EstiloMix.entries) assertEquals(e, EstiloMix.de(e.clave))
        for (e in EstiloMixFuera.entries) assertEquals(e, EstiloMixFuera.de(e.clave))
    }

    @Test fun `no hay dos diseños con el mismo nombre ni la misma clave`() {
        assertEquals(EstiloMix.entries.size, EstiloMix.entries.distinctBy { it.clave }.size)
        assertEquals(EstiloMix.entries.size, EstiloMix.entries.distinctBy { it.nombre }.size)
        assertEquals(EstiloMixFuera.entries.size, EstiloMixFuera.entries.distinctBy { it.clave }.size)
        assertEquals(EstiloMixFuera.entries.size, EstiloMixFuera.entries.distinctBy { it.nombre }.size)
    }

    @Test fun `el muro no deja huecos ni encima piezas con ningun tamano de mix`() {
        for (n in 1..60) {
            val l = lugaresDeMix(n)
            assertEquals("piezas de $n", n, l.las.size)
            val todas = l.las + l.nombre
            for (r in todas) assertTrue("$n: $r se sale", r.left >= -0.001f && r.right <= 3.001f && r.top >= 0f && r.bottom <= l.renglones + 0.001f)
            for (i in todas.indices) for (j in i + 1 until todas.size) assertTrue("$n: ${todas[i]} y ${todas[j]} se enciman", !encimadas(todas[i], todas[j]))
            assertEquals("hueco con $n", 3f * l.renglones, todas.map { it.width * it.height }.sum(), 0.01f)
        }
    }

    @Test fun `los cuadros de la pared no se enciman y caben a lo alto`() {
        val las = cuadrosDeLaPared(40)
        for (r in las) assertTrue(r.top >= 0f && r.bottom <= ALTO_DE_PARED)
        for (i in las.indices) for (j in i + 1 until las.size) assertTrue("$i y $j", !encimadas(las[i], las[j]))
    }

    @Test fun `quien sale se dice con comas y sin repetir al del mix`() {
        val m = Mix("lotuyo", "Lo tuyo", "de qué va", emptyList())
        assertEquals("de qué va", quienesSon(m, emptyList()))
        assertEquals("Zoé", quienesSon(m, listOf("Zoé")))
        assertEquals("Zoé y Feid", quienesSon(m, listOf("Zoé", "Feid")))
        assertEquals("Zoé, Feid y KAROL G", quienesSon(m, listOf("Zoé", "Feid", "KAROL G")))
        assertEquals("Zoé, Feid, KAROL G y 2 más", quienesSon(m, listOf("Zoé", "Feid", "KAROL G", "TKN", "V")))
        val suyo = Mix("artista:Zoé", "Mix de Zoé", "Zoé y parecidos", emptyList())
        assertEquals("Con Feid y V", quienesSon(suyo, listOf("Zoé", "Feid", "V")))
        assertEquals("Zoé y parecidos", quienesSon(suyo, listOf("Zoé")))
    }

    @Test fun `cuantas conoces se dice bien en singular y en plural`() {
        fun p(tuyas: Int, nuevas: Int) = cuantasConoces(PorQueMix("", emptyList(), tuyas, nuevas, 0, ""))
        assertEquals("Todas las conoces.", p(9, 0))
        assertEquals("Todas son nuevas para ti.", p(0, 9))
        assertEquals("3 ya las conoces y 1 es nueva para ti.", p(3, 1))
        assertEquals("1 ya la conoces y 3 son nuevas para ti.", p(1, 3))
        assertEquals("8 ya las conoces y 4 son nuevas para ti.", p(8, 4))
    }

    private fun encimadas(a: Rect, b: Rect) = a.left < b.right - 0.001f && b.left < a.right - 0.001f && a.top < b.bottom - 0.001f && b.top < a.bottom - 0.001f
}
