package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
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
        renglones: List<Caja>, fondo: Triple<Float, Float, Float>, letra: Triple<Float, Float, Float>, lentes: FloatArray = nada, cara: FloatArray = nada, gente: FloatArray = nada, caras: List<Cara> = emptyList(),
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
        return CuentasDeBrillos.buscar(canal { it.first }, canal { it.second }, canal { it.third }, listOf(CuentasDeBrillos.Vista(t, visto, 0.9f)), lentes, cara, gente, 32, caras)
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

    @Test fun `de lejos se notan unos lentes oscuros y no un sombrero`() {
        fun de(c: Caja) = FloatArray(32 * 32) { if (c.tiene((it % 32 + 0.5f) / 32, (it / 32 + 0.5f) / 32)) 1f else 0f }
        val cara = de(Caja(0.3f, 0.3f, 0.7f, 0.8f))
        val puestos = de(Caja(0.38f, 0.42f, 0.62f, 0.52f))
        val sombrero = de(Caja(0.25f, 0.15f, 0.75f, 0.3f))
        fun FloatArray.menos(o: FloatArray) = FloatArray(size) { if (o[it] > 0f) 0f else this[it] }
        val q = busca(emptyList(), negro, negro, lentes = puestos, cara = cara.menos(puestos))
        assertTrue(q.lentes.any { it > 0.9f })
        assertEquals("un cristal para cada ojo", 2, q.cristales.size)
        assertTrue("lo claro que toca una cara casi siempre es una flor o una mano", busca(emptyList(), blanco, blanco, lentes = puestos, cara = cara.menos(puestos)).cristales.isEmpty())
        assertEquals(0, busca(emptyList(), negro, negro, lentes = sombrero, cara = cara).lentes.count { it > 0f })
    }

    /** Una cara derecha en medio de la portada, con los ojos en x = .4 y .6. [puesto] dice si ahí trae algo, con la distancia entre los ojos como medida desde el centro. */
    private fun cara(puesto: (Float, Float) -> Boolean): Cara {
        val p = FloatArray(468 * 2) { if (it % 2 == 0) 0.5f else 0.45f }
        fun pon(i: Int, x: Float, y: Float) { p[i * 2] = x; p[i * 2 + 1] = y }
        pon(33, 0.36f, 0.4f); pon(133, 0.44f, 0.4f); pon(362, 0.56f, 0.4f); pon(263, 0.64f, 0.4f); pon(10, 0.5f, 0.2f); pon(152, 0.5f, 0.7f)
        val m = Marcas(p); val c = m.paraLentes()
        return Cara(m, c, FloatArray(64 * 64) { i ->
            val u = (i % 64 + 0.5f) / 64; val v = (i / 64 + 0.5f) / 64
            if (puesto((c.enPortadaX(u, v) - 0.5f) / m.entreOjos, (c.enPortadaY(u, v) - 0.4f) / m.entreOjos)) 1f else 0f
        }, 64)
    }

    @Test fun `en una cara vista de cerca hasta los de armazon delgado se notan`() {
        fun de(titulos: List<Caja> = emptyList(), puesto: (Float, Float) -> Boolean) = busca(titulos, blanco, negro, caras = listOf(cara(puesto)))
        val oscuros = de { x, y -> hypot((abs(x) - 0.5f) / 0.45f, y / 0.35f) < 1f || abs(x) < 0.2f && abs(y) < 0.06f }
        assertEquals(2, oscuros.cristales.size)
        assertTrue(oscuros.cristales.any { abs(it.x - 0.4f) < 0.02f && abs(it.y - 0.4f) < 0.03f } && oscuros.cristales.any { abs(it.x - 0.6f) < 0.02f })
        val armazon = de { x, y -> hypot((abs(x) - 0.5f) / 0.42f, y / 0.32f) in 0.8f..1.1f || abs(x) < 0.2f && abs(y) < 0.08f }
        assertEquals(2, armazon.cristales.size)
        assertTrue("el cristal se imagina adentro del armazón", armazon.lentes[(0.41f * n).toInt() * n + (0.4f * n).toInt()] > 0.9f)
        assertTrue("sin nada", de { _, _ -> false }.cristales.isEmpty())
        assertTrue("una diadema", de { _, y -> y in -1.1f..-0.7f }.cristales.isEmpty())
        assertTrue("un parche", de { x, y -> x > 0.2f && abs(y) < 0.3f }.cristales.isEmpty())
        assertTrue("un título encima de los ojos", de(listOf(Caja(0.3f, 0.35f, 0.7f, 0.47f))) { _, y -> abs(y) < 0.3f }.cristales.isEmpty())
    }

    /** Un foco como sale en una foto: claro en medio y apagándose hacia afuera. */
    private fun foco(x: Float, y: Float, a: Float, b: Float): Float { val d = hypot(x - a, y - b); return if (d < 0.012f) 1f else exp(-(d - 0.012f) / 0.018f) }

    @Test fun `las luces alumbran alrededor y un punto blanco no`() {
        fun focos(x: Float, y: Float) = maxOf(foco(x, y, 0.2f, 0.3f), foco(x, y, 0.7f, 0.6f), 0.06f)
        val q = busca(emptyList(), negro, negro) { x, y -> if (hypot(x - 0.5f, y - 0.15f) < 0.012f || Caja(0.1f, 0.8f, 0.9f, 0.95f).tiene(x, y)) 1f else focos(x, y) }
        assertEquals(2, q.luces.size)
        assertTrue(q.luces.any { abs(it.x - 0.2f) < 0.01f && abs(it.y - 0.3f) < 0.01f })
        val conGente = busca(emptyList(), negro, negro, gente = FloatArray(32 * 32) { 1f }) { x, y -> focos(x, y) }
        assertTrue("un diente no es un foco", conGente.luces.isEmpty())
        assertEquals(0, conGente.reflejos.count { it > 0f })
    }

    @Test fun `refleja lo fino y claro y no una mancha`() {
        val q = busca(emptyList(), negro, negro) { x, y -> if (abs(y - 0.3f) < 0.004f && x in 0.2f..0.8f || Caja(0.2f, 0.6f, 0.8f, 0.8f).tiene(x, y)) 1f else null }
        fun en(x: Float, y: Float) = q.reflejos[(y * n).toInt() * n + (x * n).toInt()]
        assertTrue("una cuerda", en(0.5f, 0.3f) > 0.5f)
        assertEquals("una hoja blanca", 0f, en(0.5f, 0.7f), 0.01f)
    }

    @Test fun `una portada lisa no tiene nada`() {
        val q = busca(emptyList(), blanco, blanco)
        assertTrue(q.luces.isEmpty() && q.cristales.isEmpty() && q.letras.all { it == 0f } && q.lentes.all { it == 0f } && q.reflejos.all { it == 0f })
    }
}
