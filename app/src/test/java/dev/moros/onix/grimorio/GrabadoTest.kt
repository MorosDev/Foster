package dev.moros.onix.grimorio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class GrabadoTest {
    @Test fun `sin caras se graba el cuadro mas grande`() {
        assertEquals(Cuadro(0, 0, 600), encuadre(600, 600, emptyList()))
        assertEquals(Cuadro(200, 0, 600), encuadre(1000, 600, emptyList()))
        // De una vertical, casi desde arriba: ahí suele estar la cabeza.
        assertEquals(Cuadro(0, 60, 600), encuadre(600, 1000, emptyList()))
    }

    @Test fun `con una cara se acerca y la deja al centro`() {
        val c = encuadre(1000, 1000, listOf(Cara(700f, 400f, 80f)))
        assertEquals(560, c.lado)
        assertTrue(abs(c.x + c.lado / 2 - 700) <= 1)
        assertTrue("los ojos van arriba del centro", 400 - c.y in (c.lado * 0.35f).toInt()..(c.lado / 2))
    }

    @Test fun `nunca se sale de la foto ni se acerca de mas`() {
        for (x in listOf(5f, 300f, 595f)) for (y in listOf(5f, 400f, 795f)) for (ojos in listOf(4f, 60f, 300f)) {
            val c = encuadre(600, 800, listOf(Cara(x, y, ojos)))
            assertTrue("$c", c.x >= 0 && c.y >= 0 && c.x + c.lado <= 600 && c.y + c.lado <= 800)
            assertTrue("$c", c.lado in 300..600)
        }
    }

    @Test fun `caben los del grupo y el publico no cuenta`() {
        val dos = encuadre(1600, 900, listOf(Cara(600f, 300f, 60f), Cara(900f, 320f, 60f)))
        assertTrue(dos.x < 600 && dos.x + dos.lado > 900)
        assertEquals(encuadre(1600, 900, listOf(Cara(600f, 300f, 80f))), encuadre(1600, 900, listOf(Cara(600f, 300f, 80f), Cara(1500f, 800f, 12f))))
    }

    /** Una bola clara sobre fondo oscuro. */
    private fun bola(lado: Int) = ByteArray(lado * lado) { i ->
        val r = hypot((i % lado - lado / 2).toFloat(), (i / lado - lado / 2).toFloat()) / lado
        (if (r < 0.35f) 235 - 300 * r else 12f).toInt().toByte()
    }

    private fun media(t: ByteArray, lado: Int, cx: Int, cy: Int, r: Int): Double {
        var suma = 0
        for (y in cy - r until cy + r) for (x in cx - r until cx + r) suma += t[y * lado + x].toInt() and 255
        return suma / (4.0 * r * r)
    }

    @Test fun `mas luz es mas tinta y lo oscuro queda limpio`() {
        val lado = 400
        val t = Buril.grabar(bola(lado), lado)
        val centro = media(t, lado, 200, 200, 24)
        val orilla = media(t, lado, 200 + 110, 200, 12)
        val fuera = media(t, lado, 24, 24, 16)
        assertTrue("$centro > $orilla > $fuera", centro > orilla + 20 && orilla > fuera + 20 && fuera < 25)
    }

    @Test fun `son rayas y no una foto gris`() {
        val lado = 400
        val t = Buril.grabar(bola(lado), lado)
        val columna = (150 until 250).map { t[it * lado + 200].toInt() and 255 }
        assertTrue("alterna tinta y papel", columna.max() - columna.min() > 60)
        // En 16 tonos: así se guarda en poquito.
        assertTrue(t.all { (it.toInt() and 255) % 17 == 0 })
    }

    @Test fun `una foto de un solo color no truena`() {
        for (g in listOf(0, 128, 255)) assertEquals(100 * 100, Buril.grabar(ByteArray(10_000) { g.toByte() }, 100).size)
    }

    @Test fun `el desenfoque no inventa luz`() {
        val plano = Buril.suave(FloatArray(2_500) { 0.4f }, 50, 7)
        assertTrue(plano.all { abs(it - 0.4f) < 0.001f })
        val punto = FloatArray(2_500).also { it[25 * 50 + 25] = 1f }
        assertEquals(1f, Buril.suave(punto, 50, 3).sum(), 0.01f)
    }
}
