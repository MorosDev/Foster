package dev.moros.onix.ui

import dev.moros.onix.data.Escucha
import dev.moros.onix.data.UltimasEscuchas
import dev.moros.onix.data.claveDePlaylist
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class HistorialTest {
    private val zona = ZoneId.of("America/Mexico_City")
    private fun el(dia: Int, hora: Int, minuto: Int = 0) = LocalDateTime.of(2026, 12, dia, hora, minuto).atZone(zona).toInstant().toEpochMilli()
    private fun oida(id: Long, cuando: Long, lista: String? = null, origen: String? = null) =
        Escucha(id, "c$id", "a", cuando, 190_000, 200_000, true, lista = lista, origen = origen)

    @Test fun `va de lo ultimo a lo primero, partido por dia`() {
        val dias = historialPorDia(listOf(oida(1, el(26, 23, 50)), oida(2, el(27, 0, 10)), oida(3, el(27, 9))), zona)
        assertEquals(listOf(LocalDate.of(2026, 12, 27), LocalDate.of(2026, 12, 26)), dias.map { it.dia })
        assertEquals(listOf(listOf(3L, 2L), listOf(1L)), dias.map { d -> d.oidas.map { it.escucha.id } })
    }

    @Test fun `la misma varias veces seguidas va en un renglon con la hora de la ultima`() {
        val dia = historialPorDia(listOf(oida(1, el(27, 9)), oida(1, el(27, 9, 4)), oida(1, el(27, 9, 8)), oida(2, el(27, 9, 12)), oida(1, el(27, 9, 16))), zona).single()
        assertEquals(listOf(1L to 1, 2L to 1, 1L to 3), dia.oidas.map { it.escucha.id to it.veces })
        assertEquals(el(27, 9, 8), dia.oidas.last().escucha.inicio)
    }

    @Test fun `seguirla despues de que se cerro la app no es otra vez`() {
        val dejada = oida(1, el(27, 9)).copy(completa = false, fin = "salida")
        assertEquals(1, historialPorDia(listOf(dejada, oida(1, el(27, 11))), zona).single().oidas.single().veces)
        assertEquals(2, historialPorDia(listOf(dejada, oida(1, el(27, 11)), oida(1, el(27, 12))), zona).single().oidas.single().veces)
    }

    @Test fun `ningun renglon repite su clave`() {
        val claves = historialPorDia((1..500).map { oida(it % 7L, el(20, 1) + it / 3 * 1000L) }, zona).flatMap { d -> d.oidas.map { it.clave } }
        assertEquals(claves.size, claves.toSet().size)
    }

    @Test fun `los dias se llaman como los dices`() {
        val hoy = LocalDate.of(2026, 12, 27)
        assertEquals("Hoy", nombreDelDia(hoy, hoy))
        assertEquals("Ayer", nombreDelDia(hoy.minusDays(1), hoy))
        assertEquals("Jueves 24 de diciembre", nombreDelDia(LocalDate.of(2026, 12, 24), hoy))
        assertEquals("31 de diciembre de 2025", nombreDelDia(LocalDate.of(2025, 12, 31), hoy))
    }

    @Test fun `puesta suelta no cuenta como oida desde la playlist`() {
        val suya = claveDePlaylist("corridos")
        val u = UltimasEscuchas(listOf(oida(1, 100, suya, "playlist"), oida(2, 200, null, "biblioteca"), oida(1, 300, null, "busqueda"), oida(2, 400, claveDePlaylist("otra"), "playlist")))
        assertEquals(100L, u.en(suya, 1))
        assertEquals(0L, u.en(suya, 2))
        assertEquals(300L, u.de(1))
        assertEquals(400L, u.de(2))
    }

    /** De las de antes solo se sabe que sonaron desde una playlist, no cuál. */
    @Test fun `las que no dicen de cual cuentan para todas`() {
        val u = UltimasEscuchas(listOf(oida(1, 100, null, "playlist"), oida(2, 200), oida(3, 300, null, "cola")))
        assertEquals(100L, u.en(claveDePlaylist("corridos"), 1))
        assertEquals(0L, u.en(claveDePlaylist("corridos"), 2))
        assertEquals(0L, u.en(claveDePlaylist("corridos"), 3))
    }

    @Test fun `una cancion suelta no mueve la playlist que dejaste a medias`() {
        class Lista(val clave: String, val desde: Int)
        val ayer = 100 * RATO_MS
        val suya = claveDePlaylist("norte")
        val oidas = listOf(oida(1, ayer, suya), oida(2, ayer + 1, suya), oida(3, ayer + 2, suya), oida(3, ayer + 9 * RATO_MS, null, "biblioteca"), oida(4, ayer + 9 * RATO_MS + 1, null, "biblioteca"))
        fun a(l: Lista) = dejadasAMedias(listOf(l), UltimasEscuchas(oidas), 3, { (1L..9L).toList() }, { it.desde }, { it.clave }).size
        assertEquals("la suya sigue a medias en la 3", 1, a(Lista(suya, 2)))
        assertEquals("otra con las mismas canciones no", 0, a(Lista(claveDePlaylist("copia"), 3)))
    }
}
