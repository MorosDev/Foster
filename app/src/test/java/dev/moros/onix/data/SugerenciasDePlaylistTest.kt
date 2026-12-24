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

    @Test fun hallaLaRolaAunqueSeaOtraVersionOLaSubieraOtroCanal() {
        val res = listOf(r("Funk Universo", "Otro"), r("NO BATIDAO (Super Slowed)", "Quien la hizo"))
        assertEquals("Quien la hizo", semillaSuelta("NO BATIDÃO (Slowed)", "Phonk Myst", res)?.artista)
        assertEquals("Quien la hizo", semillaSuelta("NO BATIDÃO Slowed", "Phonk Myst", res)?.artista)
    }

    @Test fun conUnaSolaPalabraSiPideElArtista() {
        val res = listOf(r("Suzuki", "Otro"), r("Suzuki", "El Bueno"))
        assertEquals("El Bueno", semillaSuelta("Suzuki", "El Bueno", res)?.artista)
        assertEquals(null, semillaSuelta("Suzuki", "Nadie", res))
    }

    @Test fun sacaElEstiloDelNombreYDeLosTitulos() {
        val canciones = listOf("QUIERA VOLVER" to "Phonk Myst", "SALESMAN FUNK (Extended)" to "Phonk Myst", "NO FEAR FUNK" to "Phonk Myst")
        assertEquals(setOf("Phonk", "Funk"), estilosDePlaylist("TOP 100 MOST VIRAL PHONKFUNK", canciones) { emptyList() }.toSet())
        // Sin estilo a la vista: los géneros de sus artistas.
        assertEquals(listOf("bachata"), estilosDePlaylist("Carretera", listOf("Una" to "A", "Dos" to "B")) { listOf("bachata") })
        // "trap" no es "rap".
        assertEquals(listOf("Trap"), estilosDePlaylist("Puro trap", listOf("Una" to "A")) { emptyList() })
    }
}
