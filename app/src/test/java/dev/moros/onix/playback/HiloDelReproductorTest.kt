package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Al reproductor solo se le puede preguntar desde el hilo principal: hacerlo desde otro cierra la app. El compilador no lo
 * avisa y solo pasa en el celular, así que se busca en el código.
 */
class HiloDelReproductorTest {
    private val abre = Regex("""(?:withContext|launch|async)\((?:kotlinx\.coroutines\.)?Dispatchers\.(?:IO|Default)\)\s*\{""")
    private val toca = Regex("""\b(?:player|exo|motor\(\)|c\.entrante|c\.saliente)\??\.\w+""")

    private fun fallas(texto: String): List<String> = abre.findAll(texto).mapNotNull { m ->
        var i = m.range.last + 1
        var nivel = 1
        while (nivel > 0 && i < texto.length) { if (texto[i] == '{') nivel++ else if (texto[i] == '}') nivel--; i++ }
        toca.find(texto.substring(m.range.last + 1, i))?.let { "línea ${texto.take(m.range.first).count { c -> c == '\n' } + 1}: ${it.value}" }
    }.toList()

    @Test fun nadieLePreguntaAlReproductorDesdeOtroHilo() {
        val carpeta = listOf("src/main/java", "app/src/main/java").map { File(it, "dev/moros/onix/playback") }.first { it.isDirectory }
        val archivos = carpeta.listFiles { f -> f.extension == "kt" }!!
        assertTrue(archivos.size > 20)
        assertEquals(emptyList<String>(), archivos.flatMap { f -> fallas(f.readText()).map { "${f.name} $it" } })
    }

    @Test fun laPruebaSiLoDetecta() {
        assertEquals(1, fallas("withContext(Dispatchers.IO) { medir(voz?.takeIf { it > player.currentPosition }) }").size)
        assertEquals(0, fallas("val p = player.currentPosition\nwithContext(Dispatchers.IO) { medir(p) }\nplayer.play()").size)
    }
}
