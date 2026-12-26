package dev.moros.onix.ui

import dev.moros.onix.theme.AccesosRapidos
import dev.moros.onix.theme.EstiloRepro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccesosRapidosTest {
    /** Se guardan por su clave: si a un diseño se le cambia, deja de salir en el ⋮ de quien lo tenía. */
    @Test fun `los de fabrica existen`() {
        assertEquals(6, EstiloRepro.entries.count { AccesosRapidos.reproductores.tiene(it.clave) })
        assertEquals(4, EstiloLetraRepro.deEscena.count { AccesosRapidos.letras.tiene(it.name) })
    }

    @Test fun `jalar cuesta mas mientras mas se jala y nunca pasa del tope`() {
        val pasos = listOf(0f, 40f, 112f, 400f, 5_000f).map { ligaDeMas(it, 112f) }
        assertEquals(0f, pasos[0], 0f)
        assertEquals("un jalón del tope corre la mitad", 56f, pasos[2], 0.01f)
        assertEquals(pasos.sorted(), pasos)
        assertTrue(pasos.last() < 112f)
    }
}
