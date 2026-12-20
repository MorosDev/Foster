package dev.moros.onix.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CintaPasilloTest {
    /** Lo que se ve con el centro en [f]: las mismas cartas que en la lista, sin cambios a la vista. */
    private fun ventana(c: PosicionesCinta, f: Int, n: Int): List<Pair<Boolean, Int>> {
        val (izq, der) = ladosPasillo(n)
        return (f - izq..f + der).map { c.cartas[it] }
    }

    private fun esperada(deAntes: Boolean, centro: Int, n: Int): List<Pair<Boolean, Int>> {
        val (izq, der) = ladosPasillo(n)
        return (centro - izq..centro + der).map { deAntes to Math.floorMod(it, n) }
    }

    @Test fun empiezaConLoQueSeVeYTerminaConElOrdenNuevo() {
        for (n in listOf(2, 3, 5, 8, 9, 30)) for (atras in listOf(false, true)) for (rec in listOf(6, 9, 10)) {
            val c = posicionesCinta(n, 1 % n, n, (n - 1), rec, atras)
            assertEquals("inicio n=$n atras=$atras", esperada(true, 1 % n, n), ventana(c, c.desde, n))
            assertEquals("final n=$n atras=$atras", esperada(false, n - 1, n), ventana(c, c.hasta, n))
            val (izq, der) = ladosPasillo(n)
            // Nunca se sale de la tira (si se saliera, el Pasillo daría la vuelta y se verían cartas ajenas).
            assertTrue(c.desde - izq >= 0 && c.hasta - izq >= 0)
            assertTrue(c.desde + der < c.cartas.size && c.hasta + der < c.cartas.size)
            assertEquals(atras, c.hasta < c.desde)
            assertTrue("recorre al menos $rec", kotlin.math.abs(c.hasta - c.desde) >= minOf(rec, izq + der + 1))
        }
    }
}

class PasoPasilloTest {
    @org.junit.Test fun unJalonRapidoCortoPasa() = org.junit.Assert.assertEquals(1, pasoPasillo(.1f, -3f))
    @org.junit.Test fun unJalonLentoCortoSeRegresa() = org.junit.Assert.assertEquals(0, pasoPasillo(.2f, -.5f))
    @org.junit.Test fun haciaAtras() = org.junit.Assert.assertEquals(-1, pasoPasillo(-.5f, 0f))
}
