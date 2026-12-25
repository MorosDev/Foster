package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColoresDeLetraTest {
    private val n = 32

    private fun portada(f: (Int, Int) -> Long) = IntArray(n * n) { f(it % n, it / n).toInt() }

    /** Portadas a propósito difíciles: de un solo color, grises, casi negras, casi blancas, a media luz y pura piel. */
    private val portadas = buildMap {
        for ((q, c) in mapOf("roja" to 0xFFC8202AL, "azul" to 0xFF1B3FA8L, "verde" to 0xFF2E7D4FL, "amarilla" to 0xFFF2C230L, "rosa" to 0xFFF08CB4L, "media luz" to 0xFF80906AL,
            "blanca" to 0xFFFAFAFAL, "negra" to 0xFF050505L, "gris" to 0xFF808080L, "piel" to 0xFFC98F6BL)) {
            put(q, portada { _, _ -> c })
            put("$q con piel", portada { x, y -> if (x in 8..23 && y > 8) 0xFFC98F6BL else c })
            put("$q con letrero", portada { x, y -> if (y in 4..8 && x in 4..27) 0xFFFFE14DL else c })
        }
    }

    @Test fun `el verso siempre se lee`() = portadas.forEach { (q, p) ->
        val c = coloresDeLetra(p)
        assertTrue("$q, pared: ${contraste(c.letra, c.pared)}", contraste(c.letra, c.pared) >= 4.5f)
        assertTrue("$q, hondo: ${contraste(c.fuerte, c.hondo)}", contraste(c.fuerte, c.hondo) >= 7f)
        assertTrue("$q, noche: ${contraste(Color.White, c.noche)}", contraste(Color.White, c.noche) >= 14f)
        assertTrue("$q: lo que falta se distingue de lo cantado", contraste(c.letra, c.falta) >= 1.8f)
    }

    @Test fun `la pared es del color de la portada`() {
        val roja = coloresDeLetra(portadas.getValue("roja con piel")).pared
        assertTrue(roja.red > roja.green * 2 && roja.red > roja.blue * 2)
        val azul = coloresDeLetra(portadas.getValue("azul con piel")).pared
        assertTrue(azul.blue > azul.red * 1.5f)
    }

    @Test fun `una portada gris no se inventa un color`() {
        val c = coloresDeLetra(portadas.getValue("gris con piel")).pared
        assertTrue("$c", maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue) < 0.06f)
    }

    /** La figura tapa casi toda la portada: el color sale de lo poquito que se ve atrás. */
    @Test fun `cuenta lo de atras y no a la persona`() {
        val p = portada { x, y -> if (x in 4..27 && y > 4) 0xFF1E8F6AL else 0xFFC8202AL }
        val c = coloresDeLetra(p, FloatArray(n * n) { if (it % n in 4..27 && it / n > 4) 1f else 0f }).pared
        assertTrue("$c", c.red > c.green * 2)
    }

    @Test fun `cambiar la luz no cambia un color que ya era asi`() {
        for (c in listOf(Color.Red, Color.Blue, Color(0xFF336699), Color.White, Color.Black)) {
            val v = Tinte.de(c.toArgb()).color()
            assertEquals(c.red, v.red, 0.02f)
            assertEquals(c.green, v.green, 0.02f)
            assertEquals(c.blue, v.blue, 0.02f)
        }
    }
}
