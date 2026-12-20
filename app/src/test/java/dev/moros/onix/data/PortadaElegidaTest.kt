package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PortadaElegidaTest {
    @Test
    fun cadaOpcionSeGuardaYSeLeeIgual() {
        val opciones = listOf(
            PortadaElegida.Primera,
            PortadaElegida.Mosaico,
            PortadaElegida.DeCancion(42),
            PortadaElegida.DeCancion(-7),
            PortadaElegida.Imagen("abc-123.jpg"),
        )
        opciones.forEach { assertEquals(it, PortadaElegida.de(it.guardada)) }
    }

    @Test
    fun lasPlaylistsViejasSiguenIgual() {
        // Antes [Playlist.portada] solo guardaba el nombre de una imagen propia, o nada.
        assertEquals(PortadaElegida.Primera, PortadaElegida.de(null))
        assertEquals(PortadaElegida.Imagen("pl-1700000000000.jpg"), PortadaElegida.de("pl-1700000000000.jpg"))
        assertEquals(null, Playlist(nombre = "x", portada = "mosaico").imagenPropia)
        assertEquals("a.jpg", Playlist(nombre = "x", portada = "a.jpg").imagenPropia)
    }

    @Test
    fun unaCancionMalEscritaCaeEnLaPrimera() {
        assertEquals(PortadaElegida.Primera, PortadaElegida.de("cancion:nada"))
    }
}
