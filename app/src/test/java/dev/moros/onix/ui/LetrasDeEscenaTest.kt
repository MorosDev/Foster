package dev.moros.onix.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LetrasDeEscenaTest {
    @Test fun `cada letra esta en un solo grupo`() {
        assertEquals(EstiloLetraRepro.entries.toSet(), (EstiloLetraRepro.deEscena + EstiloLetraRepro.deSiempre).toSet())
        assertTrue(EstiloLetraRepro.deEscena.none { it in EstiloLetraRepro.deSiempre })
        assertTrue(EstiloLetraRepro.deEscena.all { it.enEscena } && EstiloLetraRepro.deSiempre.none { it.enEscena })
    }

    /** Se guardan por su nombre en el código: cambiarlo le quita la suya a quien ya la escogió. */
    @Test fun `los nombres guardados no cambian`() =
        assertEquals(setOf("PORTADA", "ANCHA", "ENFOQUE", "DETRAS", "VAHO", "RETRATO", "ACORDEON"), EstiloLetraRepro.entries.map { it.name }.toSet())

    @Test fun `borrar no cambia lo parejo ni la luz de la foto`() {
        val pareja = IntArray(72 * 160) { 0xFF204060.toInt() }
        borra(pareja, 72, 160, 7)
        assertTrue(pareja.all { it == 0xFF204060.toInt() })
        val mitad = IntArray(40 * 40) { if (it % 40 < 20) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        borra(mitad, 40, 40, 4)
        val fila = (0 until 40).map { mitad[20 * 40 + it] and 0xFF }
        assertTrue("va subiendo", fila.zipWithNext { a, b -> b >= a }.all { it })
        assertEquals(0, fila.first())
        assertEquals(255, fila.last())
    }

    @Test fun `las curvas de la entrada empiezan y acaban donde deben`() {
        for ((nombre, curva) in listOf("vaiven" to ::vaiven, "frena" to ::frena, "parejo" to ::parejo)) {
            assertEquals(nombre, 0f, curva(-1f), 1e-4f)
            assertEquals(nombre, 0f, curva(0f), 1e-4f)
            assertEquals(nombre, 1f, curva(1f), 1e-4f)
            assertEquals(nombre, 1f, curva(3f), 1e-4f)
            assertTrue("$nombre nunca regresa", (0..100).map { curva(it / 100f) }.zipWithNext { a, b -> b >= a }.all { it })
        }
        assertEquals("los controles no salen antes de tiempo", 0f, lleganControles(LLEGAN_CONTROLES), 0f)
        assertEquals("y ya están cuando termina", 1f, lleganControles(1f), 0f)
    }
}
