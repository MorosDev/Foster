package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test fun `los Brillos de antes le dejan su lugar a la hecha a mano, y los escogidos en su lugar no`() {
        val suya = Dibujo("a-mano:disco")
        assertTrue("guardados cuando la portada no traía la suya", Viva(dibujo = todas.copy(colores = colores)).cede && Viva(dibujo = todas.copy(mece = true)).cede)
        assertFalse("con la fuerza cambiada ya es algo tuyo", Viva(dibujo = todas.copy(fuerza = 1.4f)).cede)
        assertFalse(Viva(dibujo = Dibujo("lluvia")).cede || Viva(dibujo = Dibujo(BrillosElegidos.QUIETA)).cede || Viva("portada.gif").cede)
        for (prendidos in listOf(true, false)) {
            val escogidos = BrillosElegidos.paraGuardar(todas.copy(colores = colores), prendidos, todas, suya)
            assertEquals(BrillosElegidos.CLAVE, escogidos?.cual)
            assertFalse("los escogiste sabiendo que traía la suya", Viva(dibujo = escogidos).cede)
            assertNull("la suya no se anota", BrillosElegidos.paraGuardar(suya.copy(colores = colores), prendidos, todas, suya))
            assertEquals(BrillosElegidos.QUIETA, BrillosElegidos.paraGuardar(null, prendidos, todas, suya)?.cual)
        }
    }

    @Test fun `las claves guardadas no cambian`() {
        assertEquals(listOf("letras", "lentes", "luces", "reflejos"), Brillo.entries.map { it.clave })
    }
}
