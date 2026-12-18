package dev.moros.onix.ui

import dev.moros.onix.data.FilaDescubrir
import dev.moros.onix.data.Nucleos
import dev.moros.onix.data.Gusto
import dev.moros.onix.data.Recomendacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarajaExplorarTest {
    private fun tema(i: Int, artista: String = "Grupo $i", portada: String? = "p$i") =
        Recomendacion("yt:$i", "Tema $i", artista, portada = portada, ytId = i.toString())

    @Test fun noInventaCartasNiRepitePortadas() {
        val cs = listOf(tema(0), tema(1, "Grupo 0"), tema(2, portada = "p0"), tema(3), tema(4), tema(5), tema(6))
        assertEquals(listOf(0, 3, 4, 5, 6), indicesBaraja(cs))
        assertEquals(listOf(0), indicesBaraja(cs.take(1)))
        assertTrue(indicesBaraja(emptyList()).isEmpty())
        assertEquals(listOf(0, 1), indicesBaraja(cs.take(2)))
    }

    @Test fun conservaLocalesYOrdenAlRotar() {
        val cs = listOf(tema(0), Recomendacion("local:17", "Local", "Álbum"), tema(2), tema(3))
        val indices = indicesBaraja(cs)
        assertTrue(1 in indices)
        for (i in indices) {
            val cola = desdePortada(cs, i)
            assertEquals(cs[i], cola.first())
            assertEquals(cs.size, cola.size)
            assertEquals(cs.toSet(), cola.toSet())
            assertEquals(cs[(i + 1) % cs.size], cola[1])
        }
        assertEquals(cs, desdePortada(cs, 48))
    }

    @Test fun soloCreaMomentosConRadiosDisponibles() {
        val grupo = Nucleos.Nucleo("Indie", listOf("indie"), listOf("Café"), 2.0, 1.0, .75)
        val radios = listOf(FilaDescubrir("A", "", listOf(tema(1)), artistaSemilla = "Cafe"),
            FilaDescubrir("B", "", listOf(tema(2)), artistaSemilla = "Otro"))
        assertTrue(momentosPropios(listOf(grupo), emptyList()).isEmpty())
        val generado = momentosPropios(listOf(grupo), radios).single()
        assertEquals("Indie", generado.titulo)
        assertEquals(listOf(tema(1)), candidatasPropias(generado.semillas, radios))
    }

    @Test fun conHistorialLimitaLoAjenoYSinHistorialNoQuedaVacio() {
        assertEquals(0, limiteSinAfinidad(40, 0, 1.0, false))
        assertEquals(40, limiteSinAfinidad(40, 0, 1.0, true))
        assertEquals(4, limiteSinAfinidad(40, 8, 1.0, false))
        assertEquals(13, limiteSinAfinidad(40, 40, 1.4, false))
    }

    @Test fun matchesSeparaLosPasesDeLoGuardadoYLimitaLaRonda() {
        val cs = (1..15).map { tema(it) } + tema(1)
        val ronda = rondaMatches(cs, setOf("yt:1"), setOf("yt:2"))
        assertEquals(10, ronda.size)
        assertEquals(10, ronda.distinct().size)
        assertEquals(tema(3), ronda.first())
        assertTrue(tema(2) !in ronda)
        assertTrue(rondaMatches(listOf(tema(1)), emptySet(), setOf("yt:1")).isEmpty())
    }

    @Test fun historialGuardaUnSoloDestinoPorCancionYElMasRecientePrimero() {
        val a = Hallazgo(tema(1), MIS_MATCHES, "Mis matches")
        val b = Hallazgo(tema(2), MATCH_FAVORITAS, "Favoritos")
        val c = Hallazgo(tema(1), "otra-lista", "En carretera")
        assertEquals(listOf(c, b), conHallazgo(listOf(b, a), c))
        assertEquals(listOf(c, b), conHallazgo(listOf(c, b), c))
    }

    @Test fun historialAcotadoSinPerderLaUltimaCancion() {
        val lista = (500 downTo 1).map { Hallazgo(tema(it), MATCH_DESCARGAS, "Descargas") }
        val reciente = Hallazgo(tema(501), MIS_MATCHES, "Mis matches")
        val nueva = conHallazgo(lista, reciente)
        assertEquals(500, nueva.size)
        assertEquals(reciente, nueva.first())
        assertEquals(tema(2), nueva.last().pista)
    }

    @Test fun noEncajaAquiSoloAfectaAlMomentoElegido() {
        val base = listOf(tema(1), tema(2))
        val oculta = Gusto.clave(tema(1).titulo, tema(1).artista)
        assertEquals(listOf(tema(2)), cancionesDelMomento(base, setOf(oculta)))
        assertEquals(base, cancionesDelMomento(base, emptySet()))
        assertEquals(listOf(tema(1)), cancionesDelMomento(base.take(1), setOf(oculta)))
    }
}
