package dev.moros.onix.ui

import androidx.compose.ui.geometry.Rect
import dev.moros.onix.theme.CaraInicio
import dev.moros.onix.theme.SeccionInicio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IniciosFosterTest {
    @Test fun cadaCaraTieneSuClaveYSuNombre() {
        assertEquals(CaraInicio.entries.size, CaraInicio.entries.map { it.clave }.distinct().size)
        assertEquals(CaraInicio.entries.size, CaraInicio.entries.map { it.nombre }.distinct().size)
        CaraInicio.deFoster.forEach { assertEquals(it, CaraInicio.de(it.clave)) }
    }

    @Test fun quienNoHaEscogidoVeElDeFabrica() {
        assertEquals(CaraInicio.RENDIJAS, CaraInicio.de(null))
        assertEquals(CaraInicio.RENDIJAS, CaraInicio.de("no-existe"))
        assertEquals("el de Disco no se escoge", CaraInicio.RENDIJAS, CaraInicio.de(CaraInicio.DISCO.clave))
        assertEquals("quien ya escogió se queda con el suyo", CaraInicio.TOCADISCOS, CaraInicio.de("tocadiscos"))
    }

    @Test fun lasClavesGuardadasNoCambian() =
        assertEquals(
            listOf("rendijas", "frente", "grupo", "asoma", "mazo", "tocadiscos", "sangre", "foto", "pasillo", "galeria", "lista", "muro"),
            CaraInicio.deFoster.map { it.clave },
        )

    /** Cambiar de cara acomoda las secciones de otro modo, pero no quita ninguna ni la repite. */
    @Test fun ningunaCaraPierdeSecciones() = CaraInicio.entries.forEach { c ->
        assertEquals("$c", SeccionInicio.entries.toSet(), c.orden.toSet())
        assertEquals("$c repite", SeccionInicio.entries.size, c.orden.size)
    }

    /** Juntas se sentirían como una sola sección muy larga. */
    @Test fun lasDePorqueEscuchasVanSeparadasYEnOrden() = CaraInicio.entries.forEach { c ->
        val lugares = c.orden.indices.filter { c.orden[it].cualPorque != null }
        assertEquals("$c", listOf(0, 1, 2, 3), lugares.map { c.orden[it].cualPorque })
        assertTrue("$c: $lugares", lugares.zipWithNext().all { (a, b) -> b - a >= 3 })
    }

    @Test fun laSorpresaEsTuyaYNoDeLoUltimo() {
        val dia = 24 * 60 * 60 * 1000L
        // La 1 sonó ayer, la 40 hace cuarenta días; una de cada cinco te gustaba.
        fun sorpresa(las: List<Int>, n: Int = 0) = sorpresaDe(las, { (1_000 - it) * dia }, { "artista ${it % 6}" }, { if (it % 5 == 0) 2.0 else 0.0 }, kotlin.random.Random(n), ahora = 1_000 * dia)
        repeat(20) { n ->
            val s = sorpresa((1..40).toList(), n)
            assertEquals(15, s.distinct().size)
            assertTrue("sonó hace poco", s.all { it > 21 })
            assertTrue("empieza con una que te gustaba", s.first() % 5 == 0)
            // Al final puede que ya solo queden de uno; en las primeras siempre hay de dónde escoger.
            assertTrue("dos seguidas del mismo", s.take(10).zipWithNext().all { (a, b) -> a % 6 != b % 6 })
        }
        assertEquals("sin nada olvidado, las que menos recientes sean", setOf(3, 4), sorpresa((1..4).toList()).toSet())
        assertEquals("con una sola, esa", listOf(7), sorpresa(listOf(7)))
    }

    /** Arriba el color es el de la portada; al bajar se va perdiendo sin brincos y ya no regresa. */
    @Test fun elColorSePierdePocoAPoco() {
        assertEquals(0f, sePierde(0f), 0f)
        assertEquals(1f, sePierde(20f), 0f)
        val pasos = (0..200).map { sePierde(it / 20f) }
        pasos.zipWithNext().forEach { (a, b) -> assertTrue("brinca de $a a $b", b >= a && b - a < 0.03f) }
        assertTrue("con el disco apenas fuera todavía manda la portada", sePierde(1f) < 0.25f)
    }

    private fun Rect.area() = width * height

    /** Sean cuantas sean las de hoy, el muro queda lleno: ni huecos ni una encima de otra. */
    @Test fun elMuroNoDejaHuecos() = (1..MAXIMO_DEL_MURO).forEach { n ->
        val l = lugaresDelMuro(n)
        val todas = l.las + l.grimorio
        assertEquals("con $n", n, l.las.size)
        assertEquals("con $n", 3f * l.renglones, todas.map { it.area() }.sum(), 0.01f)
        todas.forEachIndexed { i, a ->
            assertTrue("$n: $a se sale", a.left >= 0f && a.top >= 0f && a.right <= 3.001f && a.bottom <= l.renglones + 0.001f)
            todas.drop(i + 1).forEach { b -> assertTrue("$n: $a y $b se enciman", a.deflate(0.001f).intersect(b.deflate(0.001f)).let { it.width <= 0f || it.height <= 0f }) }
        }
        assertTrue("con $n la grande sigue siendo la mayor", l.las.drop(1).all { it.area() < l.las[0].area() })
    }

    @Test fun alTocarUnaSoloSeMuevenDos() {
        val antes = List(10) { it }
        val ya = cambiadas(antes, 0, 6)
        assertEquals(6, ya[0]); assertEquals(0, ya[6])
        assertEquals(8, antes.indices.count { antes[it] == ya[it] })
        assertEquals("tocar otra vez la de antes la regresa", antes, cambiadas(ya, 6, 0))
    }
}
