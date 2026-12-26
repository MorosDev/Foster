package dev.moros.onix.ui

import dev.moros.onix.data.Letras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersosVivosTest {
    private fun l(ms: Long, t: String) = Letras.Linea(ms, t)

    private val letra = listOf(l(8_000, "Dejé la luz prendida"), l(11_000, "por si volvías tarde"), l(14_000, ""), l(24_000, "Y sin hablar — la lluvia"), l(27_000, "se quedó\nit stayed"))

    @Test fun `las palabras van en orden y caben en su verso`() {
        val v = versosVivos(letra, 40_000)
        v.filterNot { it.esMusica }.forEachIndexed { i, x ->
            assertEquals(x.ms, x.palabras.first().ms)
            x.palabras.zipWithNext { a, b -> assertTrue("${a.texto} y ${b.texto}", b.ms >= a.ms) }
            assertTrue(x.palabras.all { it.dura >= 60 && it.fuerza in 0f..1f })
            val sigue = v.filterNot { it.esMusica }.getOrNull(i + 1)?.ms ?: 40_000
            assertTrue("«${x.texto}» acaba en ${x.fin}", x.fin <= sigue + 100)
        }
    }

    @Test fun `lo que no se canta es musica`() {
        val v = versosVivos(letra, 40_000)
        assertTrue("la entrada", v.first().esMusica && v.first().ms == 0L)
        val medio = v.drop(1).first { it.esMusica }
        assertEquals(24_000L, medio.fin)
        assertTrue("después de la música empieza otra parte", v[v.indexOf(medio) + 1].abre)
        assertFalse(v.first { it.texto.startsWith("por si") }.abre)
        assertTrue("el final", v.last().esMusica && v.last().fin == 40_000L)
    }

    @Test fun `la traduccion va aparte y los signos sueltos no son palabras`() {
        val v = versosVivos(letra, 40_000)
        val ultimo = v.last { !it.esMusica }
        assertEquals("it stayed", ultimo.debajo)
        assertEquals("se quedó", ultimo.texto)
        assertEquals(listOf("Y", "sin", "hablar —", "la", "lluvia"), v.first { it.ms == 24_000L }.palabras.map { it.texto })
    }

    @Test fun `una palabra larga tarda mas que una corta`() {
        val p = versosVivos(listOf(l(0, "interminablemente ya no")), 5_000).last { !it.esMusica }.palabras
        assertTrue(p[0].dura > p[1].dura * 2)
    }

    @Test fun `con versos pegados tampoco se atora`() {
        val v = versosVivos(listOf(l(1_000, "uno dos tres"), l(1_000, "cuatro"), l(1_050, "cinco")), 0).filterNot { it.esMusica }
        assertEquals(3, v.size)
        assertTrue(v.all { x -> x.palabras.all { it.dura >= 60 } })
        assertEquals(emptyList<VersoVivo>(), versosVivos(emptyList(), 1_000))
    }

    @Test fun `al leer se brincan los ratos de musica`() {
        val v = versosVivos(letra, 40_000)
        val medio = v.indices.first { it > 0 && v[it].esMusica }
        assertEquals("para abajo", medio + 1, v.paraLeer(medio, desde = medio - 1))
        assertEquals("para arriba", medio - 1, v.paraLeer(medio, desde = medio + 1))
        assertEquals("antes del principio", 1, v.paraLeer(-4, desde = 2))
        assertEquals("después del final", v.indexOfLast { !it.esMusica }, v.paraLeer(99, desde = 2))
        assertEquals(null, versosVivos(emptyList(), 1_000).paraLeer(0, desde = 0))
    }

    @Test fun `el verso se pone poquito antes`() {
        val v = versosVivos(letra, 40_000)
        val i = v.indexOfFirst { it.ms == 11_000L }
        assertEquals(i, v.cual(11_000 - ADELANTO_VERSO))
        assertEquals(i - 1, v.cual(11_000 - ADELANTO_VERSO - 1))
        assertEquals(-1, versosVivos(listOf(l(2_000, "hola")), 5_000).cual(0))
    }

    @Test fun `los renglones llevan todas las palabras una vez`() {
        for (n in listOf(1, 2, 5, 9, 10, 16, 24)) {
            val c = cortes(List(n) { 10f + (it * 7) % 13 })
            assertTrue(c.isNotEmpty() && c.size <= 256)
            c.forEach { r -> assertEquals((0 until n).toList(), r.flatMap { it.toList() }) }
        }
    }
}
