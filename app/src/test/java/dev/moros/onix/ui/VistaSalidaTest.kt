package dev.moros.onix.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VistaSalidaTest {
    @Test fun elAvisoMuestraElNombreEnTodosLosModos() {
        VistaSalida.entries.forEach {
            assertTrue(it.mostrarNombre(conLetra = true, aviso = true))
            assertTrue(it.mostrarNombre(conLetra = false, aviso = true))
        }
    }

    @Test fun soloElModoAutomaticoSeAdaptaALaLetra() {
        assertTrue(VistaSalida.AUTO.mostrarNombre(conLetra = false, aviso = false))
        assertFalse(VistaSalida.AUTO.mostrarNombre(conLetra = true, aviso = false))
        assertTrue(VistaSalida.NOMBRE.mostrarNombre(conLetra = true, aviso = false))
        assertFalse(VistaSalida.ICONO.mostrarNombre(conLetra = false, aviso = false))
    }
}
