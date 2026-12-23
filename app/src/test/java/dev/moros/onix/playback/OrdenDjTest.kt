package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OrdenDjTest {
    private fun lado(bpm: Double, tonica: Int = 0, db: Double = -12.0, conf: Double = 0.9) = LadoDj(60_000 / bpm, conf, tonica, true, db)
    private fun cancion(bpm: Double, artista: String, tonica: Int = 0, db: Double = -12.0) =
        CancionDj(artista, FichaDj(lado(bpm, tonica, db), lado(bpm, tonica, db)))
    private fun lista(n: Int, artistas: Int = 9, semilla: Int = 1) = Random(semilla).let { r ->
        List(n) { cancion(r.nextDouble(78.0, 170.0), "a${r.nextInt(artistas)}", r.nextInt(12), r.nextDouble(-20.0, -8.0)) }
    }
    private fun suma(l: List<CancionDj>, o: List<Int>) = o.zipWithNext().sumOf { (a, b) -> OrdenDj.costo(l[a], l[b]) }
    private fun alCompas(l: List<CancionDj>, o: List<Int>) = o.zipWithNext().count { (a, b) -> OrdenDj.alCompas(l[a], l[b]) }

    @Test fun noPierdeNiRepiteCanciones() {
        for (n in listOf(0, 1, 2, 3, 7, 60)) for (primera in listOf(null, n - 1)) {
            if (primera != null && primera < 0) continue
            val o = OrdenDj.ordenar(lista(n), primera, plazoMs = 200)
            assertEquals((0 until n).toList(), o.sorted())
            if (primera != null) assertEquals(primera, o.first())
        }
    }

    @Test fun casiTodosLosCambiosPuedenMezclarse() {
        val l = lista(60)
        val antes = alCompas(l, l.indices.toList())
        val o = OrdenDj.ordenar(l)
        assertTrue("antes $antes, ahora ${alCompas(l, o)} de 59", alCompas(l, o) >= 55 && antes < 30)
        assertTrue(suma(l, o) < suma(l, l.indices.toList()) / 2)
        // Ni dos seguidas del mismo artista.
        assertEquals(0, o.zipWithNext().count { (a, b) -> l[a].artista == l[b].artista })
    }

    @Test fun elDobleDelTempoEsElMismo() {
        assertTrue(OrdenDj.alCompas(cancion(75.0, "a"), cancion(150.0, "b")))
        assertTrue(!OrdenDj.alCompas(cancion(75.0, "a"), cancion(100.0, "b")))
    }

    @Test fun loQueNoConoceVaAlFinal() {
        val l = lista(20) + List(6) { CancionDj("x$it", null) }
        val o = OrdenDj.ordenar(l, primera = 3)
        assertTrue(o.joinToString(), o.takeLast(6).all { it >= 20 })
    }

    @Test fun sinConocerNadaSoloSeparaArtistas() {
        val l = List(30) { CancionDj("a${it / 10}", null) }
        val o = OrdenDj.ordenar(l)
        assertEquals(0, o.zipWithNext().count { (a, b) -> l[a].artista == l[b].artista })
    }

    @Test fun otroOrdenDeVerdadEsOtro() {
        val l = lista(40)
        val uno = OrdenDj.ordenar(l, primera = 0)
        val dos = OrdenDj.ordenar(l, primera = 0, semilla = 7, anterior = uno)
        val iguales = uno.zipWithNext().toSet().intersect(dos.zipWithNext().toSet()).size
        assertTrue("$iguales parejas repetidas", iguales <= 12)
        assertTrue(alCompas(l, dos) >= 30)
        assertNotEquals(uno, dos)
    }

    @Test fun unaListaEnormeNoTraba() {
        val t = System.nanoTime()
        val o = OrdenDj.ordenar(lista(1_500, artistas = 80))
        assertEquals(1_500, o.toSet().size)
        assertTrue("${(System.nanoTime() - t) / 1_000_000} ms", System.nanoTime() - t < 6_000_000_000L)
    }
}
