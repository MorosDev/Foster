package dev.moros.onix.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class BusquedaProgresivaTest {
    @Test fun cancionesDisponiblesMientrasOtraFuenteSiguePendiente() = runBlocking {
        withTimeout(5000) {
            val primera = CompletableDeferred<ResultadosBusqueda>()
            val lenta = CompletableDeferred<Unit>()
            val pista = Recomendacion("yt:a", "Tema", "Artista")
            var ultima = ResultadosBusqueda()
            val trabajo = launch {
                reunirSecciones(
                    { ResultadosBusqueda(canciones = listOf(pista)) },
                    { lenta.await(); ResultadosBusqueda(otros = listOf(pista)) },
                ).collect { ultima = it; primera.complete(it) }
            }
            assertEquals(listOf(pista), primera.await().canciones)
            assertFalse(trabajo.isCompleted)
            lenta.complete(Unit)
            trabajo.join()
            assertTrue(ultima.otros.isEmpty())
        }
    }

    @Test fun unArtistaSigueVisibleAunqueFalleOtraFuente() = runBlocking {
        val artista = InnerTube.ArtistaYt("Artista", "canal", null)
        var final = ResultadosBusqueda()
        reunirSecciones({ error("sin respuesta") }, { ResultadosBusqueda(artistas = listOf(artista)) }).collect { final = it }
        assertTrue(final.fallo)
        assertTrue(final.tieneResultados)
        assertEquals(listOf(artista), final.artistas)
    }
}
