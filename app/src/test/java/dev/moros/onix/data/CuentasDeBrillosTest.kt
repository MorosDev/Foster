package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** Portadas inventadas de cuadros y rayas: lo que el modelo de letras diría de ellas se pone a mano. */
class CuentasDeBrillosTest {
    private val n = CuentasDeBrillos.LADO
    private val t = 240
    private val nada = FloatArray(32 * 32)

    /** Un lugar de la portada, en partes de ella. */
    private class Caja(val x0: Float, val y0: Float, val x1: Float, val y1: Float) { fun tiene(x: Float, y: Float) = x in x0..x1 && y in y0..y1 }

    /** [letra] = las rayas de esa caja: palitos con su hueco, como una «I» tras otra. */
    private fun palitos(c: Caja, x: Float, y: Float) = c.tiene(x, y) && ((x - c.x0) / 0.04f) % 1f < 0.35f

    private fun busca(
        renglones: List<Caja>, fondo: Triple<Float, Float, Float>, letra: Triple<Float, Float, Float>, lentes: FloatArray = nada, cara: FloatArray = nada, gente: FloatArray = nada,
        ademas: (Float, Float) -> Float? = { _, _ -> null },
    ): QueBrilla {
        fun canal(de: (Triple<Float, Float, Float>) -> Float) = FloatArray(n * n) { i ->
            val x = (i % n + 0.5f) / n; val y = (i / n + 0.5f) / n
            ademas(x, y) ?: de(if (renglones.any { palitos(it, x, y) }) letra else fondo)
        }
        val visto = FloatArray(t * t) { i ->
            val x = (i % t + 0.5f) / t; val y = (i / t + 0.5f) / t
            // El modelo marca nada más el corazón del renglón.
            if (renglones.any { val m = (it.y1 - it.y0) * 0.25f; Caja(it.x0 + m, it.y0 + m, it.x1 - m, it.y1 - m).tiene(x, y) }) 0.98f else 0f
        }
        return CuentasDeBrillos.buscar(canal { it.first }, canal { it.second }, canal { it.third }, listOf(CuentasDeBrillos.Vista(t, visto, 0.9f)), lentes, cara, gente, 32)
    }

    private val negro = Triple(0.05f, 0.05f, 0.08f)
    private val blanco = Triple(0.95f, 0.95f, 0.95f)
    private val titulo = Caja(0.2f, 0.2f, 0.8f, 0.32f)
    private val abajo = Caja(0.2f, 0.6f, 0.8f, 0.72f)

    @Test fun `separa la letra de su fondo, clara u oscura`() {
        for ((fondo, letra) in listOf(negro to blanco, blanco to negro, Triple(0.1f, 0.2f, 0.7f) to Triple(0.9f, 0.7f, 0.1f))) {
            val q = busca(listOf(titulo), fondo, letra)
            var bien = 0; var debe = 0; var sobra = 0
            for (i in 0 until n * n) {
                val es = palitos(titulo, (i % n + 0.5f) / n, (i / n + 0.5f) / n)
                if (es) debe++
                if (q.letras[i] > 0.5f) if (es) bien++ else sobra++
            }
            assertTrue("$letra: $bien de $debe", bien > debe * 0.8f)
            assertTrue("$letra: sobran $sobra", sobra < debe * 0.1f)
        }
    }

    @Test fun `la luz va en el orden en que se lee`() {
        val q = busca(listOf(abajo, titulo), negro, blanco)
        fun orden(c: Caja, x: Float) = q.orden[((c.y0 + c.y1) / 2 * n).toInt() * n + (x * n).toInt()]
        val van = listOf(orden(titulo, 0.25f), orden(titulo, 0.5f), orden(titulo, 0.75f), orden(abajo, 0.25f), orden(abajo, 0.5f), orden(abajo, 0.75f))
        assertEquals(van.sorted(), van)
        assertTrue(van.first() < 0.1f && van.last() > 0.9f)
    }

    @Test fun `un cuadro sin dos colores no es letra`() {
        val q = busca(listOf(titulo), negro, Triple(0.07f, 0.07f, 0.1f))
        assertEquals(0, q.letras.count { it > 0.1f })
    }

    @Test fun `una mancha mas ancha que un trazo no brilla`() {
        // Todo el renglón encima de un vestido blanco: lo que se vería es el vestido, no la letra.
        val q = busca(listOf(titulo), negro, negro) { x, y -> if (hypot(x - 0.5f, y - 0.26f) < 0.05f) 1f else null }
        assertEquals(0, q.letras.count { it > 0.5f })
    }

    @Test fun `el aviso de contenido explicito se queda quieto`() {
        val aviso = Caja(0.04f, 0.88f, 0.2f, 0.96f)
        assertEquals(0, busca(listOf(aviso), blanco, negro).letras.count { it > 0.1f })
        assertTrue("un nombre en la esquina, pero de color, sí", busca(listOf(aviso), blanco, Triple(0.8f, 0.1f, 0.1f)).letras.any { it > 0.5f })
    }

    @Test fun `unos lentes si y un sombrero no`() {
        fun de(c: Caja) = FloatArray(32 * 32) { if (c.tiene((it % 32 + 0.5f) / 32, (it / 32 + 0.5f) / 32)) 1f else 0f }
        val cara = de(Caja(0.3f, 0.3f, 0.7f, 0.8f))
        val puestos = de(Caja(0.38f, 0.42f, 0.62f, 0.52f))
        val sombrero = de(Caja(0.25f, 0.15f, 0.75f, 0.3f))
        fun FloatArray.menos(o: FloatArray) = FloatArray(size) { if (o[it] > 0f) 0f else this[it] }
        assertTrue(busca(emptyList(), negro, negro, lentes = puestos, cara = cara.menos(puestos)).lentes.any { it > 0.9f })
        assertEquals(0, busca(emptyList(), negro, negro, lentes = sombrero, cara = cara).lentes.count { it > 0f })
    }

    @Test fun `las luces son puntos y no manchas ni gente`() {
        fun foco(x: Float, y: Float, a: Float, b: Float) = hypot(x - a, y - b) < 0.012f
        val q = busca(emptyList(), negro, negro) { x, y -> if (foco(x, y, 0.2f, 0.3f) || foco(x, y, 0.7f, 0.6f) || Caja(0.3f, 0.75f, 0.9f, 0.95f).tiene(x, y)) 1f else null }
        assertEquals(2, q.luces.size)
        assertTrue(q.luces.any { abs(it.x - 0.2f) < 0.01f && abs(it.y - 0.3f) < 0.01f })
        val conGente = busca(emptyList(), negro, negro, gente = FloatArray(32 * 32) { 1f }) { x, y -> if (foco(x, y, 0.2f, 0.3f)) 1f else null }
        assertTrue("un diente no es un foco", conGente.luces.isEmpty())
        assertEquals(0, conGente.reflejos.count { it > 0f })
    }

    @Test fun `una portada lisa no tiene nada`() {
        val q = busca(emptyList(), blanco, blanco)
        assertTrue(q.luces.isEmpty() && q.letras.all { it == 0f } && q.lentes.all { it == 0f } && q.reflejos.all { it == 0f })
    }
}
