package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrigenColaTest {
    private val cola = OrigenCola.Origen("pl:corridos", "Corridos", setOf(1L, 2L, 3L))

    @Test fun `puesta suelta no suena desde la lista aunque sea de ella`() {
        OrigenCola.ponerParaPruebas(cola)
        assertTrue(OrigenCola.suena("pl:corridos", 2L))
        assertEquals("Corridos", OrigenCola.de(2L)?.nombre)
        ContextoEscucha.poner("playlist", cola.ids, 1L)
        ContextoEscucha.probar(2L)
        OrigenCola.alEmpezar(2L)
        assertFalse(OrigenCola.suena("pl:corridos", 2L))
        assertNull(OrigenCola.de(2L))
        assertEquals("busqueda", ContextoEscucha.origenDe(2L))
        // Al pasar a la que sigue, la cola vuelve a ser de su lista.
        OrigenCola.alEmpezar(3L)
        assertTrue(OrigenCola.suena("pl:corridos", 3L))
        assertTrue(OrigenCola.suena("pl:corridos", 2L))
        assertEquals("playlist", ContextoEscucha.origenDe(3L))
    }

    @Test fun `lo que no es de la lista no suena desde ella`() {
        OrigenCola.ponerParaPruebas(cola)
        assertFalse(OrigenCola.suena("pl:corridos", 9L))
        assertFalse(OrigenCola.suena("pl:otra", 1L))
        assertFalse(OrigenCola.suena("pl:corridos", null))
    }
}
