package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuienRecortadaTest {
    @Test fun `lo de una cancion le gana a lo de todas`() {
        val q = QuienRecortada().enUna(1, false)
        assertFalse(q.de(1)); assertTrue(q.de(2)); assertTrue(q.de(null))
        assertFalse("aunque cambien las demás", q.enTodas(false).enTodas(true).de(1))
    }

    @Test fun `lo mismo que las demas no se anota`() {
        val q = QuienRecortada().enUna(1, false).enUna(1, true)
        assertTrue(q.canciones.isEmpty())
        assertFalse("sigue cambiando con ellas", q.enTodas(false).de(1))
    }

    @Test fun `al descargarse el archivo se queda con lo suyo`() {
        val q = QuienRecortada().enUna(1, false)
        assertFalse(q.hereda(internet = 1, archivo = 9).de(9))
        assertEquals(q, q.hereda(internet = 2, archivo = 9))
        assertTrue("si el archivo ya tenía lo suyo no se toca", QuienRecortada(false, mapOf(1L to false, 9L to true)).hereda(1, 9).de(9))
    }
}
