package dev.moros.onix.ui

import dev.moros.onix.data.ListaYt
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.TopMexico
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeccionesExplorarTest {
    private fun tema(i: Int) = Recomendacion("yt:$i", "Tema $i", "Artista $i", portada = "p$i", ytId = "$i")

    @Test fun rankingYColaConservanElMismoOrdenSinDuplicados() {
        val cs = listOf(tema(3), tema(1).copy(ytId = null), tema(3), tema(2)) + (4..70).map(::tema)
        val lista = ListaYt("mx", "Top", canciones = cs)
        val resultado = requireNotNull(listaReproducible(lista))
        assertEquals(50, resultado.canciones.size)
        assertEquals(listOf(tema(3), tema(2), tema(4)), resultado.canciones.take(3))
        assertNull(listaReproducible(lista.copy(canciones = emptyList())))
    }

    @Test fun noSeReutilizaUnaCaratulaParaDosGeneros() {
        val canciones = listOf(tema(1), tema(2).copy(portada = "p1"), tema(3))
        val estilos = mapOf(
            "yt:1" to TopMexico.Puesto(1, null, "Metal"),
            "yt:2" to TopMexico.Puesto(2, null, "Cumbia"),
            "yt:3" to TopMexico.Puesto(3, null, "Cumbia"),
        )
        val arte = portadasDeGenero(listOf("Metal", "Cumbia", "R&B"), canciones, estilos)
        assertEquals(mapOf("Metal" to "p1", "Cumbia" to "p3"), arte)
    }
}
