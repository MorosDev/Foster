package dev.moros.onix.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class OrdenRuletaTest {
    @Test fun activaConservaActualHistorialYHuecosDeLaColaManual() {
        val cola = listOf("ya", "actual", "a", "manual", "b", "c")
        assertArrayEquals(intArrayOf(0, 1, 5, 3, 4, 2),
            ordenRuletaDeCola(cola, cola.indices.toList(), 1, listOf("c", "b", "a", "actual"), false))
    }

    @Test fun unaListaNuevaArrancaDondeTocoYNoPierdeLasAnteriores() {
        val cola = listOf("a", "b", "c", "d")
        // Se ve d, c, a, b y tocas c: suena c, luego a y b (lo de abajo) y al final d.
        assertArrayEquals(intArrayOf(2, 0, 1, 3),
            ordenRuletaDeCola(cola, cola.indices.toList(), 2, listOf("d", "c", "a", "b"), true))
    }

    @Test fun conservaHistorialDeUnAleatorioYaActivo() {
        val cola = listOf("a", "b", "c", "d")
        assertArrayEquals(intArrayOf(3, 1, 2, 0),
            ordenRuletaDeCola(cola, listOf(3, 1, 0, 2), 1, listOf("c", "a"), false))
    }
}
