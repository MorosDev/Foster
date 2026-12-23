package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CuadrosTest {
    private fun ms(n: Int) = n * 1_000_000L

    @Test fun loQueTardaEnEntrarNoCuentaComoTrabado() {
        val c = Cuadros.Cuenta()
        c.anotar(ms(900), limite = ms(11), alEntrar = true)
        c.anotar(ms(8), limite = ms(11), alEntrar = false)
        c.anotar(ms(20), limite = ms(11), alEntrar = false)
        assertEquals(2L, c.total)
        assertEquals(1L, c.trabados)
        assertEquals(20L, c.peorMs)
        assertEquals(900L, c.peorAlEntrarMs)
    }

    @Test fun laCopiaNoSeMueveConLaOriginal() {
        val c = Cuadros.Cuenta()
        c.anotar(ms(20), ms(11), false)
        val copia = c.copia()
        c.anotar(ms(40), ms(11), false)
        assertEquals(1L, copia.total)
        assertEquals(20L, copia.peorMs)
    }
}
