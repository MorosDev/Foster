package dev.moros.onix.ui

import dev.moros.onix.theme.BuiltInThemes
import dev.moros.onix.theme.Diseno
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VestidorTest {
    private val carbon = Atuendo(Diseno.FOSTER, BuiltInThemes.Carbon)

    @Test fun elColorSoloCuentaEnFoster() {
        assertFalse(carbon.seVeComo(Atuendo(Diseno.FOSTER, BuiltInThemes.Hueso)))
        assertTrue(Atuendo(Diseno.DISCO, BuiltInThemes.Carbon).seVeComo(Atuendo(Diseno.DISCO, BuiltInThemes.Hueso)))
        assertFalse(carbon.seVeComo(Atuendo(Diseno.DISCO, BuiltInThemes.Carbon)))
    }

    @Test fun seLlamaPorLoQueSeEscoge() {
        assertEquals("Carbón", carbon.nombre)
        assertEquals("Disco", Atuendo(Diseno.DISCO, BuiltInThemes.Carbon).nombre)
    }

    /** El teléfono que crece termina en el Inicio, que es la segunda pantalla de todos. */
    @Test fun todosEnsenanLasMismasPrimeras() {
        Diseno.entries.forEach { d ->
            BuiltInThemes.all.forEach { c -> assertEquals(listOf("Reproductor", "Inicio", "Biblioteca"), pantallasDe(d, c).map { it.nombre }.take(3)) }
        }
        assertEquals(4, BuiltInThemes.all.map { pantallasDe(Diseno.FOSTER, it)[0].foto }.distinct().size)
    }

    @Test fun unTemaQueNoSeConoceEsElDeSiempre() {
        assertEquals(Diseno.FOSTER, Diseno.de("otro"))
        assertEquals(Diseno.FOSTER, Diseno.de(null))
        Diseno.disponibles.forEach { assertEquals(it, Diseno.de(it.clave)) }
    }
}
