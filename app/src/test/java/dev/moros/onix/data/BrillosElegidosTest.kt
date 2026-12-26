package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrillosElegidosTest {
    private val todas = Dibujo(BrillosElegidos.CLAVE)
    private val colores = listOf(1, 2, 3)

    @Test fun `con el interruptor apagado se guarda lo que se escogio`() {
        assertNull(BrillosElegidos.paraGuardar(null, false, todas))
        assertEquals(todas, BrillosElegidos.paraGuardar(todas, false, todas))
    }

    @Test fun `prendido solo se guarda lo que es distinto a las demas`() {
        assertNull("lo que ya le toca no se anota: así cambia junto con las demás", BrillosElegidos.paraGuardar(todas.copy(colores = colores), true, todas))
        assertEquals("quieta hay que decirlo", BrillosElegidos.QUIETA, BrillosElegidos.paraGuardar(null, true, todas)?.cual)
        val suya = Dibujo("lluvia", colores)
        assertEquals(suya, BrillosElegidos.paraGuardar(suya, true, todas))
        val mece = todas.copy(mece = true)
        assertEquals(mece, BrillosElegidos.paraGuardar(mece, true, todas))
    }

    @Test fun `las claves guardadas no cambian`() {
        assertEquals(listOf("letras", "lentes", "luces", "reflejos"), Brillo.entries.map { it.clave })
    }
}
