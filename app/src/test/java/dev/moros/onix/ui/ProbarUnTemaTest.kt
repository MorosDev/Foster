package dev.moros.onix.ui

import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProbarUnTemaTest {
    @After fun dejar() = DisenoElegido.dejarPrueba()

    @Test fun probarSeVePeroNoSeQueda() {
        DisenoElegido.probar(Diseno.DISCO)
        assertEquals(Diseno.DISCO, DisenoElegido.diseno)
        assertEquals(Diseno.FOSTER, DisenoElegido.puesto)
        DisenoElegido.dejarPrueba()
        assertNull(DisenoElegido.prueba)
        assertEquals(Diseno.FOSTER, DisenoElegido.diseno)
    }

    @Test fun regresarPasaPorLasPaginasDeSiempre() {
        assertEquals(listOf("APARIENCIA", "temas", "tema:disco"), paginasHasta(Diseno.DISCO).split('\n'))
    }

    @Test fun unTemaQueNoSeConoceEsElDeSiempre() {
        assertEquals(Diseno.FOSTER, Diseno.de("otro"))
        assertEquals(Diseno.FOSTER, Diseno.de(null))
        Diseno.disponibles.forEach { assertEquals(it, Diseno.de(it.clave)) }
    }

    /**
     * Con la tira de "Probando", la app empieza más abajo y la hora ya no es suya. `windowInsetsPadding` lo sabe; la altura leída a mano
     * no, y deja un hueco arriba que solo se ve mientras se prueba un tema: se busca en el código.
     */
    private val aMano = Regex("""(?:statusBars|systemBars)\s*\.\s*(?:getTop|asPaddingValues)""")

    @Test fun laAlturaDeLaHoraSePideEnUnSoloLugar() {
        val carpeta = listOf("src/main/java", "app/src/main/java").map { File(it, "dev/moros/onix") }.first { it.isDirectory }
        val archivos = carpeta.walk().filter { it.extension == "kt" }.toList()
        assertTrue(archivos.size > 100)
        assertEquals(listOf("TiraDePrueba.kt"), archivos.filter { aMano.containsMatchIn(it.readText()) }.map { it.name })
    }
}
