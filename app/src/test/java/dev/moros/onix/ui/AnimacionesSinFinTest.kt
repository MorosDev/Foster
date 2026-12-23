package dev.moros.onix.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Lo que se mueve sin fin va con `cicloInfinito`, `rememberGiro` o `aPasos` (30 por segundo, y quieto si algo lo tapa). Una
 * animación normal que nunca termina pide todos los cuadros de la pantalla mientras esté puesta, y eso traba y gasta pila
 * sin que se note en el código: por eso se busca aquí.
 */
class AnimacionesSinFinTest {
    private val transicion = Regex("""\brememberInfiniteTransition\(""")
    private val vuelta = Regex("""\bwhile\s*\([^)]*\)\s*\{""")

    private fun fallas(texto: String): List<String> {
        fun linea(i: Int) = texto.take(i).count { it == '\n' } + 1
        val sueltas = transicion.findAll(texto).map { "línea ${linea(it.range.first)}: rememberInfiniteTransition" }
        val vueltas = vuelta.findAll(texto).mapNotNull { m ->
            var i = m.range.last + 1
            var nivel = 1
            while (nivel > 0 && i < texto.length) { if (texto[i] == '{') nivel++ else if (texto[i] == '}') nivel--; i++ }
            if ("animateTo(" in texto.substring(m.range.last + 1, i)) "línea ${linea(m.range.first)}: animateTo dentro de while" else null
        }
        return (sueltas + vueltas).toList()
    }

    /** Se ven una vez y duran poco; ahí sí se vale ir a toda la velocidad de la pantalla. */
    private val unaVez = setOf("Bienvenida.kt", "Arranque.kt", "GalaxiaListo.kt", "TuAnioScreen.kt")

    @Test fun nadaSeMueveSinFinATodaVelocidad() {
        val raiz = listOf("src/main/java", "app/src/main/java").map { File(it, "dev/moros/onix") }.first { it.isDirectory }
        val archivos = raiz.walk().filter { it.extension == "kt" && it.name !in unaVez }.toList()
        assertTrue(archivos.size > 100)
        assertEquals(emptyList<String>(), archivos.flatMap { f -> fallas(f.readText()).map { "${f.name} $it" } })
    }

    @Test fun laPruebaSiLoDetecta() {
        assertEquals(1, fallas("val t = rememberInfiniteTransition(label = \"x\")").size)
        assertEquals(1, fallas("while (gira) {\n    giro.animateTo(360f)\n}").size)
        assertEquals(0, fallas("while (r < 3) { r++ }\ngiro.animateTo(1f)").size)
    }

    @Test fun losLentosCaenEnLosMismosMomentosQueLosDemas() {
        assertEquals(33L, pasoDe(30))
        assertEquals(66L, pasoDe(15))
        assertEquals(99L, pasoDe(10))
        assertEquals(16L, pasoDe(60))
        for (c in 1..30) assertEquals(0L, pasoDe(c) % pasoDe(30))
    }
}
