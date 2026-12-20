package dev.moros.onix.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DentroPlaylistTest {
    @Test fun sinElegirEsElPasilloConLoQueSuena() {
        val d = DentroPlaylist()
        assertEquals(ArribaPlaylist.PASILLO, d.arribaE)
        assertEquals(QueSeVe.SUENA, d.queE)
        assertEquals(ListaPlaylist.PORTADAS, d.listaE)
        assertEquals(FundeSangre.COLORES, d.fundeE)
        assertEquals(FundeSangre.COLORES, DentroPlaylist(funde = "otra").fundeE)
        assertEquals(FundeSangre.NIEBLA, DentroPlaylist(funde = "niebla").fundeE)
    }

    @Test fun aSangreSinElegirCambiaConCadaCancion() {
        assertEquals(QueSeVe.CON_CADA, DentroPlaylist(arriba = "sangre").queE)
    }

    @Test fun unaOpcionQueNoEsDeEseEstiloCaeALoPredeterminado() {
        assertEquals(QueSeVe.SUENA, DentroPlaylist(arriba = "pasillo", que = "quieta").queE)
        assertNull(DentroPlaylist(arriba = "minima", que = "fotos").queE)
    }

    @Test fun tusFotosSinFotosEsLoDeSiempre() {
        assertEquals(QueSeVe.SUENA, DentroPlaylist(arriba = "pasillo", que = "fotos").queE)
        assertEquals(QueSeVe.FOTOS, DentroPlaylist(arriba = "pasillo", que = "fotos", fotos = listOf("a.jpg")).queE)
    }

    @Test fun clavesDesconocidasSeLeenComoLasDeSiempre() {
        val d = DentroPlaylist(arriba = "otra-cosa", lista = "x")
        assertEquals(ArribaPlaylist.PASILLO, d.arribaE)
        assertEquals(ListaPlaylist.PORTADAS, d.listaE)
    }

    @Test fun elFondoSinElegirRespetaElTonoDeAntes() {
        assertEquals(FondoPlaylist.LUZ, Playlist(nombre = "a").fondoE)
        assertEquals(FondoPlaylist.TONO, Playlist(nombre = "a", color = "#7A2E3A").fondoE)
        assertEquals(FondoPlaylist.LISO, Playlist(nombre = "a", color = "#7A2E3A", dentro = DentroPlaylist(fondo = "liso")).fondoE)
    }

    @Test fun unArchivoViejoSinDentroSeLeeIgual() {
        val json = Json { ignoreUnknownKeys = true }
        val pl = json.decodeFromString(Playlist.serializer(), """{"id":"x","nombre":"Vieja"}""")
        assertNull(pl.dentro)
        assertEquals(ArribaPlaylist.PASILLO, pl.dentroE.arribaE)
    }

    @Test fun lasFotosSeCuentanComoImagenesDeLaPlaylist() {
        val pl = Playlist(nombre = "a", portada = "p.jpg", dentro = DentroPlaylist(fotos = listOf("f1.jpg", "f2.jpg")))
        assertEquals(listOf("p.jpg", "f1.jpg", "f2.jpg"), pl.imagenesPropias)
    }
}
