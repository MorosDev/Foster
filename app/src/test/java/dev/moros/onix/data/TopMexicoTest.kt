package dev.moros.onix.data

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class TopMexicoTest {
    private val ahora = Instant.parse("2026-12-16T14:00:00Z").toEpochMilli()
    private fun fuente(ids: List<Int> = (1..100).toList()): String {
        val filas = ids.joinToString(",") {
            """{"kind":"songs","id":"$it","name":"Tema $it","artistName":"Artista"}"""
        }
        return """{"feed":{"country":"mx","updated":"Wed, 16 Dec 2026 13:51:00 +0000","results":[$filas]}}"""
    }

    @Test fun validaPaisFechaYListaCompleta() {
        val original = fuente()
        assertNull(TopMexico.interpretar(original.replace("mx", "us"), ahora))
        assertNull(TopMexico.interpretar(original.replace("songs", "videos"), ahora))
        assertNull(TopMexico.interpretar(original.replace("Wed,", "x"), ahora))
        assertNull(TopMexico.interpretar(original, ahora + 48 * 3_600_000L))
        assertNull(TopMexico.interpretar(original, ahora - 3_600_000L))
        assertNull(TopMexico.interpretar(fuente((1..99).toList()), ahora))
        assertNull(TopMexico.interpretar(fuente((1..99).toList() + 99), ahora))
    }

    @Test fun verTodoConservaTodosLosPuestosAunqueFalteAudio() {
        val g = requireNotNull(TopMexico.interpretar(fuente(), ahora))
        val top = TopMexico.armar(g, mapOf("tema2|artista" to "video"))
        assertEquals(100, top.cien.canciones.size)
        assertEquals(50, top.lista.canciones.size)
        assertEquals(top.cien.canciones.take(50), top.lista.canciones)
        assertNull(top.cien.canciones.first().ytId)
        assertEquals(2, top.puestos["yt:video"]?.numero)
        assertEquals("Tema 100", top.cien.canciones.last().titulo)
    }

    @Test fun repetirUnCorteNoBorraLosCambios() {
        val anterior = requireNotNull(TopMexico.interpretar(fuente(), ahora))
        val nuevas = fuente(listOf(100) + (1..99)).replace("13:51", "13:55")
        val g = requireNotNull(TopMexico.interpretar(nuevas, ahora, anterior))
        assertNull(TopMexico.interpretar(fuente(), ahora, g))
        val repetido = requireNotNull(TopMexico.interpretar(nuevas, ahora, g))
        assertEquals(99, TopMexico.armar(repetido, emptyMap()).puestos["top:100"]?.cambio)
    }

    private fun csv(n: Int = 200) = "\uFEFF\n\"Saturday, 19 December 2026 [performance over the past 7 days]\"\nRank,Artist,Title\n" +
        (1..n).joinToString("\n") { "$it,\"Artista $it, Otro\",\"Tema \"\"$it\"\"\"" }

    @Test fun shazamTomaLosPrimeros100ConComillas() {
        val g = requireNotNull(TopMexico.interpretarShazam(csv(), ahora))
        assertEquals(TopMexico.SHAZAM, g.fuente)
        assertEquals(100, g.entradas.size)
        assertEquals("Tema \"1\"", g.entradas.first().titulo)
        assertEquals("Artista 1, Otro", g.entradas.first().artista)
        assertTrue(TopMexico.armar(g, emptyMap()).lista.autor.startsWith("Shazam · "))
        assertNull(TopMexico.interpretarShazam(csv(99), ahora))
        assertNull(TopMexico.interpretarShazam("<html></html>", ahora))
    }

    @Test fun appleDespuesDeShazamNoSeAtora() {
        val shazam = requireNotNull(TopMexico.interpretarShazam(csv(), ahora + 3_600_000L))
        val apple = requireNotNull(TopMexico.interpretar(fuente(), ahora, shazam))
        assertEquals(TopMexico.APPLE, apple.fuente)
        assertTrue(TopMexico.armar(apple, emptyMap()).lista.autor.startsWith("Apple Music · "))
    }

    @Test fun comparaSueltoTituloYArtistas() {
        // Lo de entre paréntesis no cuenta y basta un artista de la colaboración.
        assertTrue(TopMexico.coincide("Si No Es Contigo (Remix)", "Rey Quinto, Peso Pluma", "Si No Es Contigo", "Peso Pluma"))
        // Un título dentro del otro.
        assertTrue(TopMexico.coincide("Tu Sancho", "Fuerza Regida", "Tu Sancho - En Vivo", "Fuerza Regida"))
        assertTrue(TopMexico.coincide("La Plena", "W Sound & Beéle", "La Plena (W Sound 05)", "W Sound, Beéle, Ovy On The Drums"))
        // Otro artista o un título distinto: no.
        assertFalse(TopMexico.coincide("Tu Sancho", "Fuerza Regida", "Tu Sancho", "Otro Grupo"))
        assertFalse(TopMexico.coincide("Amor", "Artista", "Amor Prohibido", "Artista"))
    }

    @Test fun lasQueNoSalieronNoTraenId() {
        val apple = requireNotNull(TopMexico.interpretar(fuente(), ahora))
        val ids = mapOf("tema1|artista" to "!123", "tema2|artista" to "abc\thttps://x/p.jpg")
        val top = TopMexico.armar(apple, ids)
        assertNull(top.cien.canciones[0].ytId)
        assertEquals("abc", top.cien.canciones[1].ytId)
    }
}
