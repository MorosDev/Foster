package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletaDePortadaTest {
    private fun portada(vararg partes: Pair<Int, Int>) = partes.flatMap { (color, n) -> List(n) { color or (0xFF shl 24) } }.toIntArray()
    private fun tono(c: Int) = PaletaDePortada.hsv(c).first
    private fun viveza(c: Int) = PaletaDePortada.hsv(c).second
    private fun brillo(c: Int) = PaletaDePortada.hsv(c).third
    private fun cerca(a: Float, b: Float) = kotlin.math.abs(a - b).let { minOf(it, 360 - it) } <= 16f

    @Test fun `toma el color que mas se ve y de luz el segundo`() {
        val (oscuro, color, luz) = PaletaDePortada.de(portada(0x1B2FA8 to 600, 0xF2A33C to 200, 0x080808 to 224))
        assertTrue(cerca(tono(color), 231f))
        assertTrue(cerca(tono(oscuro), 231f))
        assertTrue(cerca(tono(luz), 34f))
    }

    @Test fun `siempre salen un oscuro un color y una luz`() {
        val portadas = listOf(
            portada(0xE8581F to 1024), portada(0x2A0508 to 1024), portada(0xFFE9A0 to 1024), portada(0x00FF40 to 1024), portada(0x102008 to 500, 0xFF00C0 to 40),
        )
        for (p in portadas) {
            val (oscuro, color, luz) = PaletaDePortada.de(p)
            assertTrue(brillo(oscuro) < 0.2f)
            assertTrue(brillo(color) in 0.48f..0.8f)
            assertTrue(brillo(luz) > 0.9f)
            assertTrue(viveza(color) >= 0.44f)
        }
    }

    @Test fun `una portada en blanco y negro no inventa colores`() {
        for (p in listOf(portada(0x000000 to 1024), portada(0xFFFFFF to 1024), portada(0x202020 to 500, 0xC0C0C0 to 524), IntArray(0))) {
            val paleta = PaletaDePortada.de(p)
            assertEquals(3, paleta.size)
            assertTrue(paleta.all { viveza(it) < 0.15f })
        }
    }
}
