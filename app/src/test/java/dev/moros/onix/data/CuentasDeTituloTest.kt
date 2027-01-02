package dev.moros.onix.data

import dev.moros.onix.data.CuentasDeTitulo.Que
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Un cuerpo de un color sobre un fondo, con un título de palitos. Lo que los modelos dirían de ellos se pone a mano. */
class CuentasDeTituloTest {
    private val n = CuentasDeTitulo.LADO
    private val t = 240
    private val m = 64

    private class Caja(val x0: Float, val y0: Float, val x1: Float, val y1: Float) { fun tiene(x: Float, y: Float) = x >= x0 && x < x1 && y >= y0 && y < y1 }

    private val cuerpo = Caja(0.3f, 0.2f, 0.7f, 1f)
    private val cabeza = Caja(0.4f, 0.2f, 0.6f, 0.45f)
    private val rojo = floatArrayOf(0.7f, 0.1f, 0.1f)
    private val azul = floatArrayOf(0.1f, 0.2f, 0.7f)
    private val blanco = floatArrayOf(0.95f, 0.95f, 0.95f)

    private fun palitos(c: Caja, x: Float, y: Float) = c.tiene(x, y) && ((x - c.x0) / 0.04f) % 1f < 0.35f

    /** [recorte] = lo que el recorte se llevó además del cuerpo. */
    private fun ver(titulo: Caja, recorte: (Float, Float) -> Boolean = { _, _ -> false }, porDetras: Boolean = false): Pair<CuentasDeTitulo.Visto, Array<FloatArray>> {
        fun x(i: Int, lado: Int) = (i % lado + 0.5f) / lado
        fun y(i: Int, lado: Int) = (i / lado + 0.5f) / lado
        val foto = Array(3) { c -> FloatArray(n * n) { i ->
            val x = x(i, n); val y = y(i, n)
            val suyo = cuerpo.tiene(x, y)
            (if (palitos(titulo, x, y) && !(porDetras && suyo)) blanco else if (suyo) rojo else azul)[c]
        } }
        // El modelo marca nada más el corazón del renglón.
        val alto = (titulo.y1 - titulo.y0) * 0.25f
        val corazon = Caja(titulo.x0 + alto, titulo.y0 + alto, titulo.x1 - alto, titulo.y1 - alto)
        val visto = FloatArray(t * t) { if (corazon.tiene(x(it, t), y(it, t))) 0.98f else 0f }
        val clases = FloatArray(m * m * 6)
        for (i in 0 until m * m) clases[i * 6 + if (!cuerpo.tiene(x(i, m), y(i, m))) 0 else if (cabeza.tiene(x(i, m), y(i, m))) 3 else 4] = 1f
        val silueta = FloatArray(n * n) { if (cuerpo.tiene(x(it, n), y(it, n)) || recorte(x(it, n), y(it, n))) 1f else 0f }
        val v = CuentasDeTitulo.ver(foto, listOf(CuentasDeBrillos.Vista(t, visto, 0.9f)), clases, m, silueta)
        val lado = 256
        val chica = Array(3) { c -> FloatArray(lado * lado) { foto[c][(it / lado * n / lado) * n + it % lado * n / lado] } }
        return v to CuentasDeTitulo.rellenar(chica, v, silueta, lado)
    }

    @Test fun `un titulo a la mitad se quita y queda el color de la ropa`() {
        val titulo = Caja(0.1f, 0.7f, 0.9f, 0.76f)
        val (v, relleno) = ver(titulo)
        assertEquals(v.medidas.toString(), Que.LIMPIO, v.que)
        // Donde había letra encima del cuerpo, ahora hay ropa; la silueta no se muerde.
        for (x in 40..60) {
            val i = (0.73f * n).toInt() * n + x * n / 100
            if (!palitos(titulo, x / 100f, 0.73f)) continue
            assertTrue("$x", v.hueco[i] > 0.9f)
            assertTrue("$x", v.queda[i] > 0.9f)
            val j = (0.73f * 256).toInt() * 256 + x * 256 / 100
            for (c in 0..2) assertEquals("$x", rojo[c], relleno[c][j], 0.06f)
        }
    }

    @Test fun `lo que cabe entero en la ropa se queda`() {
        assertEquals(Que.NADA, ver(Caja(0.36f, 0.7f, 0.64f, 0.76f)).first.que)
    }

    @Test fun `un titulo que pasa por detras no estorba`() {
        assertEquals(Que.NADA, ver(Caja(0.05f, 0.6f, 0.95f, 0.68f), porDetras = true).first.que)
    }

    @Test fun `un titulo encima de la cara no se toca`() {
        assertEquals(Que.SUCIO, ver(Caja(0.1f, 0.3f, 0.9f, 0.38f)).first.que)
    }

    @Test fun `una letra pegada al cuerpo se va con todo y silueta`() {
        val titulo = Caja(0.1f, 0.7f, 0.9f, 0.76f)
        // El recorte se llevó también las letras de junto.
        val (v, _) = ver(titulo, recorte = { x, y -> x > 0.55f && palitos(titulo, x, y) })
        assertEquals(v.medidas.toString(), Que.LIMPIO, v.que)
        val y = (0.73f * n).toInt()
        val fuera = (0 until n).filter { x -> palitos(titulo, (x + 0.5f) / n, 0.73f) && (x + 0.5f) / n > 0.74f }
        assertTrue(fuera.isNotEmpty() && fuera.all { v.queda[y * n + it] < 0.2f })
    }

    @Test fun `solo se quita lo que queda limpio`() {
        val bien = CuentasDeTitulo.Medidas(mochas = 0.05f, separadas = 0.1f, sobra = 0f, sobreGente = 0.9f, hondo = 10f)
        assertEquals(Que.LIMPIO, CuentasDeTitulo.decidir(bien))
        assertEquals("casi nada a la mitad", Que.NADA, CuentasDeTitulo.decidir(bien.copy(mochas = 0.002f)))
        assertEquals("quedarían letras", Que.SUCIO, CuentasDeTitulo.decidir(bien.copy(sobra = 0.02f)))
        assertEquals("quedaría la franja vacía", Que.SUCIO, CuentasDeTitulo.decidir(bien.copy(sobreGente = 0.2f)))
        assertEquals("quedaría una mancha", Que.SUCIO, CuentasDeTitulo.decidir(bien.copy(hondo = 30f)))
        assertEquals("tapa media figura", Que.SUCIO, CuentasDeTitulo.decidir(bien.copy(separadas = 0.4f)))
        assertEquals("le pintaría la cara", Que.SUCIO, CuentasDeTitulo.decidir(bien.copy(enCara = 0.02f)))
    }
}
