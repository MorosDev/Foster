package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class CuentasDeCarasTest {
    private val n = 128

    private fun piel(vararg caras: Triple<Float, Float, Float>) = FloatArray(n * n) { i ->
        val x = (i % n + 0.5f) / n; val y = (i / n + 0.5f) / n
        if (caras.any { (a, b, r) -> hypot(x - a, (y - b) * 0.8f) < r }) 0.9f else 0f
    }

    @Test fun `las caras van de la mas grande a la mas chica y las de muy lejos no`() {
        val c = CuentasDeCaras.donde(piel(Triple(0.7f, 0.3f, 0.06f), Triple(0.3f, 0.5f, 0.15f), Triple(0.9f, 0.9f, 0.012f)), n)
        assertEquals(2, c.size)
        assertEquals(0.3f, c[0].x, 0.01f); assertEquals(0.5f, c[0].y, 0.01f)
        assertTrue("con aire alrededor", c[0].lado > 0.15f * 2 / 0.8f * 1.3f)
        assertEquals(0.7f, c[1].x, 0.01f)
    }

    @Test fun `nunca se ven mas de las que caben`() =
        assertEquals(CuentasDeCaras.CARAS, CuentasDeCaras.donde(piel(*Array(9) { Triple(0.15f + it % 3 * 0.35f, 0.15f + it / 3 * 0.35f, 0.07f) }), n).size)

    @Test fun `un cuadro chueco va y regresa al mismo lugar`() {
        val c = Cerca(0.4f, 0.6f, 0.3f, 0.5f)
        for ((u, v) in listOf(0f to 0f, 1f to 0.2f, 0.5f to 0.5f, 0.3f to 0.9f)) {
            val x = c.enPortadaX(u, v); val y = c.enPortadaY(u, v)
            assertEquals(u, c.deX(x, y), 1e-4f); assertEquals(v, c.deY(x, y), 1e-4f)
        }
    }

    @Test fun `los ojos dicen que tan chueca va la cara y si se alcanza a ver`() {
        fun marcas(entre: Float, baja: Float) = Marcas(FloatArray(936) { 0.5f }.also { p ->
            for ((i, k) in listOf(33 to -1.2f, 133 to -0.8f, 362 to 0.8f, 263 to 1.2f)) { p[i * 2] = 0.5f + entre / 2 * k; p[i * 2 + 1] = 0.5f + baja / 2 * k }
        })
        val m = marcas(0.2f, 0.2f)
        assertEquals(Math.PI.toFloat() / 4, m.giro, 1e-3f)
        assertEquals(0.283f, m.entreOjos, 1e-3f)
        assertTrue(m.seVe); assertFalse(marcas(0.02f, 0f).seVe)
    }
}
