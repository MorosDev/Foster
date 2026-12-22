package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusquedaNuevaTest {
    private fun c(titulo: String, artista: String, id: String = titulo + artista) = Recomendacion("yt:$id", titulo, artista)

    @Test fun fantasmaSoloDelHistorialYDesdeElPrincipio() {
        val recientes = listOf("junior h", "ella baila sola", "peso pluma")
        assertEquals("nior h", restoFantasma("ju", recientes))
        assertEquals("a baila sola", restoFantasma("ELL", recientes))
        assertNull(restoFantasma("baila", recientes))
        assertNull(restoFantasma("peso pluma", recientes))
        assertNull(restoFantasma("", recientes))
    }

    @Test fun fantasmaTomaLaMasNueva() {
        assertEquals("o pluma", restoFantasma("pes", listOf("peso pluma", "pesado")))
    }

    @Test fun versionesSeJuntan() {
        val g = agruparVersiones(listOf(
            c("Ella Baila Sola", "Eslabon Armado, Peso Pluma"),
            c("Rosa", "Artista Uno"),
            c("Ella Baila Sola (En Vivo)", "Eslabon Armado"),
            c("Rosa", "Otra Persona"),
            c("Ella Baila Sola - Remix", "DJ Alguien"),
        ))
        assertEquals(3, g.size)
        assertEquals(2, g[0].versiones.size)
        assertTrue(g.drop(1).all { it.versiones.isEmpty() })
    }

    @Test fun artistaGuionCancionNoSonVersiones() {
        val g = agruparVersiones(listOf(
            c("Peso Pluma - LADY GAGA (Video Oficial)", "Peso Pluma"),
            c("Peso Pluma - Rosa Pastel", "Peso Pluma"),
            c("Peso Pluma - PRC en vivo", "Otro Canal"),
            c("Peso Pluma - LADY GAGA Remix", "Otro Canal"),
            c("LADY GAGA - En Vivo", "Peso Pluma"),
            c("LADY GAGA - 2024 Remaster", "Peso Pluma"),
        ))
        assertEquals(listOf(2, 0, 0, 0), g.map { it.versiones.size })
    }

    @Test fun artistaSoloSiCasiCompleto() {
        val r = ResultadosBusqueda(
            canciones = listOf(c("Lady Gaga", "Peso Pluma")),
            artistas = listOf(InnerTube.ArtistaYt("Peso Pluma", "UC1", null)),
        )
        assertTrue(r.mejorResultado("peso plu") is MejorResultado.Artista)
        assertTrue(r.mejorResultado("pe") is MejorResultado.Cancion)
        assertNull(ResultadosBusqueda().mejorResultado("x"))
    }

    @Test fun quisisteDecirCasiIgual() {
        assertEquals("Peso Pluma", quisisteDecir("peso pluna", sequenceOf("Junior H", "Peso Pluma")))
        assertNull(quisisteDecir("peso pluma", sequenceOf("Peso Pluma")))
        assertNull(quisisteDecir("abc", sequenceOf("abd")))
    }

    @Test fun coincideSinAcentos() {
        assertTrue(coincideBusqueda("Él Último Adiós", "ultimo adios"))
        assertTrue(!coincideBusqueda("Rosa", "rosas"))
    }
}
