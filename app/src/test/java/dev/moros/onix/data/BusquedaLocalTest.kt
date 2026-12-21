package dev.moros.onix.data

import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BusquedaLocalTest {
    private val tema = Recomendacion("yt:a", "Hola", "Miranda!")
    private val artista = InnerTube.ArtistaYt("Hola", "UCuno", null)
    private val resultados = ResultadosBusqueda(canciones = listOf(tema), artistas = listOf(artista))

    @Test fun laMemoriaReutilizaSoloResultadosCompletosYRecientes() {
        var ahora = 0L
        val memoria = MemoriaBusqueda { ahora }
        memoria.guardar("Hola", resultados)
        memoria.guardar("parcial", resultados.copy(fallo = true))
        memoria.guardar("nada", ResultadosBusqueda())
        assertSame(resultados, memoria.leer(" HOLA "))
        assertNull(memoria.leer("parcial"))
        assertNull(memoria.leer("nada"))
        ahora = 120_000L
        assertNull(memoria.leer("hola"))
        repeat(7) { memoria.guardar("consulta$it", resultados) }
        assertNull(memoria.leer("consulta0"))
        assertSame(resultados, memoria.leer("consulta1"))
    }

    @Test fun sugerenciasAcotadasYUnicas() {
        assertEquals(emptyList<String>(), sugerenciasLocales("h", sequenceOf("Hola")))
        val s = sugerenciasLocales("ho", sequenceOf("ho", "Hola", "hola", "Hoy") + (1..12).asSequence().map { "Hora $it" })
        assertEquals(listOf("Hola", "Hoy", "Hora 1", "Hora 2", "Hora 3", "Hora 4"), s)
    }

    @Test fun losFiltrosYElOrdenSoloUsanLosDatosRecibidos() {
        val grupos = listOf(GrupoBusqueda.ARTISTAS, GrupoBusqueda.CANCIONES)
        assertEquals(GrupoBusqueda.ARTISTAS, resultados.destacado("hola", grupos)?.grupo)
        assertEquals(GrupoBusqueda.CANCIONES, resultados.destacado("Hola Miranda!", grupos)?.grupo)
        assertNull(resultados.destacado("Miranda! Hola", listOf(GrupoBusqueda.ALBUMES)))
        assertEquals(0, resultados.cantidad(GrupoBusqueda.VIDEOS))
    }

    @Test fun conservaOtrosArtistasYVersionesSinRepetirLaMismaPista() = runBlocking {
        val otro = tema.copy(clave = "yt:b", artista = "Otro")
        val vivo = tema.copy(clave = "yt:c", titulo = "Hola (En vivo)")
        val final = reunirSecciones(
            { resultados },
            { ResultadosBusqueda(otros = listOf(tema, tema.copy(clave = "yt:d"), otro, vivo)) },
        ).last()
        assertEquals(listOf(otro, vivo), final.otros)
    }

    @Test fun etiquetasSoloConIndiciosEnElTitulo() {
        assertEquals("Remix", versionBusqueda("Hola (Remix)"))
        assertEquals("En vivo", versionBusqueda("Hola [Live]"))
        assertEquals("Cover", versionBusqueda("Hola - cover"))
        assertNull(versionBusqueda("Live Forever"))
    }
}
