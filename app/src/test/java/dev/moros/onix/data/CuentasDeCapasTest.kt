package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class CuentasDeCapasTest {
    private val n = 64

    /** Un disco en medio, de 12 puntos de radio. */
    private val disco = FloatArray(n * n) { if (hypot(it % n - 32f, it / n - 32f) <= 12f) 1f else 0f }

    @Test fun `la distancia es la de verdad y no por pasos`() {
        val d = CuentasDeCapas.distancia(disco, n)
        for ((x, y) in listOf(32 to 5, 5 to 32, 55 to 55, 10 to 14, 60 to 40)) {
            assertEquals("$x,$y", hypot(x - 32f, y - 32f) - 12f, d[y * n + x], 1f)
        }
        assertTrue("por dentro es menos", d[32 * n + 32] < -10f)
    }

    @Test fun `la distancia se guarda en dos colores y se lee igual`() {
        val d = floatArrayOf(-60.25f, -3.5f, 0f, 0.4f, 1.7f, 88.3f)
        CuentasDeCapas.empacar(d).forEachIndexed { i, c ->
            val leida = ((((c shr 16) and 0xFF) * 256 + ((c shr 8) and 0xFF)) / 65535f - 0.5f) * CuentasDeCapas.LADO
            assertEquals(d[i], leida, 0.01f)
            assertEquals("sin transparencia: si no, Android le cambia los colores", 0xFF, c ushr 24)
        }
    }

    @Test fun `lo de atras se rellena con el color de al lado`() {
        // Izquierda clara y derecha oscura, con la persona blanca en medio.
        fun atras(x: Int) = if (x < 32) 0.7f else 0.2f
        val foto = Array(3) { FloatArray(n * n) { i -> if (disco[i] > 0f) 1f else atras(i % n) } }
        val r = CuentasDeCapas.rellenar(foto, disco, n)
        assertEquals("lejos de la persona no se toca", 0f, r[3][2 * n + 2], 0f)
        assertEquals(1f, r[3][32 * n + 32], 0.01f)
        assertEquals("junto a la orilla manda el de al lado", 0.7f, r[0][32 * n + 22], 0.08f)
        assertEquals(0.2f, r[0][32 * n + 42], 0.08f)
        assertTrue("nada del blanco de la persona", r[0].max() < 0.72f)
        // Del claro al oscuro se llega de a poco.
        for (x in 21..42) assertTrue("$x", abs(r[0][32 * n + x] - r[0][32 * n + x + 1]) < 0.12f)
    }

    @Test fun `a la orilla se le quita el color del fondo`() {
        // Rojo sobre verde, con tres columnas de orilla a la mitad.
        fun a(x: Int) = when { x < 30 -> 1f; x < 33 -> 0.5f; else -> 0f }
        val alfa = FloatArray(n * n) { a(it % n) }
        val foto = arrayOf(FloatArray(n * n) { a(it % n) }, FloatArray(n * n) { 1 - a(it % n) }, FloatArray(n * n))
        val px = IntArray(n * n) { val v = a(it % n); (0xFF shl 24) or ((v * 255).toInt() shl 16) or (((1 - v) * 255).toInt() shl 8) }
        val capa = IntArray(n * n) { (alfa[it] * 255).toInt() shl 24 }
        val persona = IntArray(n * n)
        val fondo = IntArray(n * n)
        CuentasDeCapas.separar(px, capa, n, CuentasDeCapas.orillas(foto, alfa, n), n, CuentasDeCapas.rellenar(foto, alfa, n), n, persona, fondo)
        val orilla = persona[32 * n + 31]
        assertEquals(127, orilla ushr 24)
        assertTrue("roja ${orilla.toUInt().toString(16)}", ((orilla shr 16) and 0xFF) > 220 && ((orilla shr 8) and 0xFF) < 40)
        val detras = fondo[32 * n + 10]
        assertTrue("verde ${detras.toUInt().toString(16)}", ((detras shr 8) and 0xFF) > 220 && ((detras shr 16) and 0xFF) < 40)
    }
}
