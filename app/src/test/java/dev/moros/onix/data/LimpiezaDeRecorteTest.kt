package dev.moros.onix.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LimpiezaDeRecorteTest {
    private val n = 320
    private fun cuadro(f: (Int, Int) -> Float) = FloatArray(n * n) { f(it % n, it / n) }
    private fun FloatArray.en(x: Int, y: Int) = this[y * n + x]

    private val cabeza = { x: Int, y: Int -> x in 100..220 && y in 40..200 }
    private val playera = { x: Int, y: Int -> x in 40..280 && y in 201..319 }

    /** Una foto gris: la cabeza oscura sobre un fondo de luz [fondo], y lo que se le quiera poner encima. */
    private fun foto(fondo: Float, otra: (Int, Int) -> Float? = { _, _ -> null }) = cuadro { x, y -> otra(x, y) ?: if (cabeza(x, y)) 0.35f else fondo }

    private fun gente(foto: FloatArray, figura: FloatArray, persona: FloatArray) = LimpiezaDeRecorte.sinInventos(foto, foto, foto, figura, persona, n)

    @Test fun `una cabeza que flota no se queda con una playera de puro fondo ni con su sombra`() {
        val sombra = { x: Int, y: Int -> x in 90..230 && y in 270..290 }
        val foto = foto(0.8f) { x, y -> if (sombra(x, y)) 0.5f else null }
        val figura = cuadro { x, y -> if (cabeza(x, y)) 1f else 0f }
        val queda = gente(foto, figura, cuadro { x, y -> if (cabeza(x, y) || playera(x, y)) 1f else 0f })
        assertEquals("la cara", 1f, queda.en(160, 120), 0.02f)
        assertEquals("la playera", 0f, queda.en(60, 300), 0.02f)
        assertEquals("la sombra", 0f, queda.en(160, 280), 0.02f)
    }

    @Test fun `una playera blanca en una pared blanca se queda si une la cabeza con los brazos`() {
        val brazos = { x: Int, y: Int -> (x in 40..80 || x in 240..280) && y in 260..319 }
        val foto = foto(0.9f) { x, y -> if (brazos(x, y)) 0.4f else null }
        val figura = cuadro { x, y -> if (cabeza(x, y) || brazos(x, y)) 1f else 0f }
        val persona = cuadro { x, y -> if (cabeza(x, y) || playera(x, y)) 1f else 0f }
        assertArrayEquals(persona, gente(foto, figura, persona), 0f)
    }

    @Test fun `en lo oscuro la ropa negra no se toca`() {
        val foto = cuadro { x, y -> if (cabeza(x, y)) 0.6f else 0.03f }
        val persona = cuadro { x, y -> if (cabeza(x, y) || playera(x, y)) 1f else 0f }
        assertEquals(1f, gente(foto, cuadro { x, y -> if (cabeza(x, y)) 1f else 0f }, persona).en(60, 300), 0.02f)
    }

    @Test fun `si el otro modelo se fue con el logo no se le hace caso`() {
        val persona = cuadro { x, y -> if (cabeza(x, y) || playera(x, y)) 1f else 0f }
        assertArrayEquals(persona, gente(foto(0.8f), cuadro { x, y -> if (x in 240..310 && y in 10..60) 1f else 0f }, persona), 0f)
    }

    @Test fun `la mancha entre la persona y unas letras se quita y las letras quedan sueltas`() {
        val letras = { x: Int, y: Int -> x in 250..262 && y in 60..190 && y % 30 < 20 }
        val foto = foto(0.8f) { x, y -> if (letras(x, y)) 0.1f else null }
        val figura = cuadro { x, y -> if (cabeza(x, y) || letras(x, y)) 1f else 0f }
        val persona = cuadro { x, y -> if (cabeza(x, y)) 1f else if (x in 221..262 && y in 60..190) 0.6f else 0f }
        val (sinLetras, queda) = LimpiezaDeRecorte.limpiar(foto, foto, foto, figura, persona, n)
        assertTrue("la mancha ${queda.en(238, 120)}", queda.en(238, 120) < 0.1f)
        assertEquals("la cara", 1f, sinLetras.en(160, 120), 0.02f)
    }

    @Test fun `un titulo que apenas roza a la persona se va y una gorra o una guitarra se quedan`() {
        val persona = cuadro { x, y -> if (cabeza(x, y)) 1f else 0f }
        val titulo = { x: Int, y: Int -> y in 40..70 && x in 225..319 }
        val gorra = { x: Int, y: Int -> y in 5..39 && x in 100..220 }
        val sale = LimpiezaDeRecorte.soloPegado(cuadro { x, y -> if (cabeza(x, y) || titulo(x, y) || gorra(x, y)) 1f else 0f }, persona, n)
        assertEquals("la gorra", 1f, sale.en(160, 15), 0.02f)
        assertEquals("la cara", 1f, sale.en(160, 120), 0.02f)
        assertEquals("el título", 0f, sale.en(290, 55), 0.02f)
    }
}
