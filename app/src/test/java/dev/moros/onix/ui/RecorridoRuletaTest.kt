package dev.moros.onix.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RecorridoRuletaTest {
    @Test fun seleccionarCancionNoRotaLaLista() {
        assertEquals(listOf(4L, 3L, 1L, 2L), recorridoVisibleRuleta(listOf(4, 3, 1, 2), listOf(3, 1, 2, 4)))
    }
    @Test fun reflejaHistorialYOmiteColaManual() {
        assertEquals(listOf(3L, 1L, 4L, 2L), recorridoVisibleRuleta(listOf(3, 2, 4, 1), listOf(1, 4, 99, 2, 3)))
    }
    @Test fun conservaCancionesNoDisponibles() {
        assertEquals(listOf(3L, 1L, 2L, 4L), recorridoVisibleRuleta(listOf(3, 2, 1, 4), listOf(1L, 3L)))
    }
    @Test fun centroPorCaminoCorto() {
        assertEquals(5f, faseCercana(4f, 0, 5), 0f)
        assertEquals(-1f, faseCercana(0f, 4, 5), 0f)
    }
}
