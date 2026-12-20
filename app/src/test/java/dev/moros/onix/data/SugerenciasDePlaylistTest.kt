package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SugerenciasDePlaylistTest {
    private fun r(titulo: String, artista: String) = Recomendacion("yt:$titulo", titulo, artista, ytId = titulo)

    @Test fun loQueCompartenVariasSemillasYEncajaVaPrimero() {
        val etiquetas = mapOf("rapero" to listOf("hip hop", "rap"), "corridero" to listOf("corridos", "regional mexicano"),
            "otro rapero" to listOf("hip hop"))
        val radios = listOf(
            listOf(r("Corrido", "Corridero"), r("Barras", "Otro Rapero"), r("Rima", "Rapero")),
            listOf(r("Barras", "Otro Rapero"), r("Corrido", "Corridero")),
        )
        val res = puntuarSugerencias(radios, listOf("Vieja" to "Rapero"), emptySet(), { etiquetas[normalTexto(it)].orEmpty() })
        // Las dos de rap (una en dos radios, otra de un artista que ya está) van antes que el corrido.
        assertEquals(setOf("Barras", "Rima"), res.take(2).map { it.titulo }.toSet())
        // El corrido sale en dos radios, pero sus géneros no tienen nada que ver con la playlist: va al final.
        assertEquals("Corrido", res.last().titulo)
    }

    @Test fun sinLoQueYaEstaNiBloqueadasYMaximoDosPorArtista() {
        val radios = listOf(listOf(r("Vieja", "Rapero"), r("A", "X"), r("B", "X"), r("C", "X"), r("D", "Y")))
        val res = puntuarSugerencias(radios, listOf("Vieja" to "Rapero"), setOf("d|y"), { emptyList() })
        assertFalse(res.any { it.titulo == "Vieja" || it.titulo == "D" })
        assertEquals(2, res.count { it.artista == "X" })
        assertTrue(res.isNotEmpty())
    }
}
