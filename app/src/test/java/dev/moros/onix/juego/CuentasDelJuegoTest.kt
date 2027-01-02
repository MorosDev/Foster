package dev.moros.onix.juego

import dev.moros.onix.data.Letras
import dev.moros.onix.data.Recomendacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CuentasDelJuegoTest {
    private fun c(titulo: String, artista: String, dura: Int = 200) = Recomendacion("yt:$titulo$artista", titulo, artista, dura, ytId = titulo + artista)
    private val muchas = (0 until 60).map { c("Tema $it", "Artista ${it / 4}") }

    @Test fun adivinarProntoValeMas() {
        assertEquals(4, Ronda().contesta(2, 2).puntos)
        assertEquals(3, Ronda().pideMas().contesta(2, 2).puntos)
        assertEquals(1, Ronda().pideMas().pideMas().pideMas().contesta(2, 2).puntos)
    }

    @Test fun fallarCuestaIgualQuePedirMas() {
        val r = Ronda().contesta(0, 2)
        assertEquals(setOf(0), r.tachadas)
        assertFalse(r.fin)
        assertEquals(3, r.vale)
        assertEquals(3, r.contesta(2, 2).puntos)
        assertEquals("tocar otra vez la tachada no cuesta", r, r.contesta(0, 2))
    }

    @Test fun conTresTachadasNoSeRegalaElPunto() {
        val r = Ronda().contesta(0, 3).contesta(1, 3).contesta(2, 3)
        assertTrue(r.fin)
        assertEquals(0, r.puntos)
    }

    @Test fun rendirseCierraLaCancion() {
        val r = Ronda().pideMas().pideMas().pideMas().pideMas()
        assertTrue(r.fin)
        assertEquals(0, r.puntos)
        assertEquals("ya cerrada no cambia", r, r.contesta(1, 1))
    }

    @Test fun laPartidaVaUnaPorUna() {
        var p = CuentasDelJuego.partida("tuya", "", muchas.take(8), muchas, Random(1))!!
        assertEquals(5, p.preguntas.size)
        assertEquals(3, p.reserva.size)
        assertEquals("sin contestar no se avanza", p, p.siguiente())
        repeat(5) { i ->
            assertEquals(i, p.va)
            p = p.con(p.ronda.contesta(p.actual.buena, p.actual.buena)).siguiente()
        }
        assertTrue(p.acabo)
        assertEquals(20, p.puntos)
        assertEquals(20, p.total)
        assertEquals(5, p.rondas.size)
    }

    @Test fun laQueNoSePuedeOirSeCambia() {
        val p = CuentasDelJuego.partida("tuya", "", muchas.take(6), muchas, Random(1))!!
        val otra = p.con(p.ronda.pideMas()).cambiada()!!
        assertEquals(p.reserva.first(), otra.actual)
        assertEquals("empieza de cero", Ronda(), otra.ronda)
        assertNull(otra.cambiada())
    }

    @Test fun lasOpcionesNoDelatanPorElArtista() {
        repeat(200) { s ->
            val q = CuentasDelJuego.pregunta(muchas[s % 60], muchas, Random(s))!!
            assertEquals(4, q.opciones.size)
            assertEquals(4, q.opciones.map { it.titulo }.toSet().size)
            assertEquals(muchas[s % 60].titulo, q.opciones[q.buena].titulo)
            assertTrue("o todas del mismo o ninguna", q.opciones.map { it.artista }.toSet().size in setOf(1, 4))
        }
    }

    @Test fun laMismaEnVivoNoEsOtraOpcion() {
        val otras = listOf(c("Yellow (Live)", "Coldplay"), c("Yellow - Remastered 2011", "Coldplay"), c("YELLOW", "Otro"), c("A", "X"), c("B", "Y"), c("C", "Z"))
        val q = CuentasDelJuego.pregunta(c("Yellow", "Coldplay"), otras, Random(3))!!
        assertEquals(1, q.opciones.count { it.titulo.startsWith("Yell", true) })
        assertNull(CuentasDelJuego.pregunta(c("Yellow", "Coldplay"), otras.take(5), Random(3)))
    }

    @Test fun prefiereArtistasParecidos() {
        val otras = ('A'..'Z').map { c("Tema $it", "Grupo $it") }
        val cerca = setOf("Grupo C", "Grupo K", "Grupo W")
        val q = CuentasDelJuego.pregunta(c("Una", "Suyo"), otras, Random(5)) { if (it in cerca) 1.0 else 0.0 }!!
        assertEquals(cerca, q.opciones.map { it.artista }.toSet() - "Suyo")
    }

    @Test fun escogeSinRepetirArtistaYDeFacilADificil() {
        repeat(50) { s ->
            val cinco = CuentasDelJuego.escoge(muchas, 5, emptySet(), Random(s))
            assertEquals(5, cinco.size)
            assertEquals(5, cinco.map { it.artista }.toSet().size)
            assertEquals(cinco, cinco.sortedBy { muchas.indexOf(it) })
        }
    }

    @Test fun noRepiteLasVistasMientrasHayaOtras() {
        val vistas = muchas.take(50).map(CuentasDelJuego::clave).toSet()
        assertTrue(CuentasDelJuego.escoge(muchas, 3, vistas, Random(1)).none { CuentasDelJuego.clave(it) in vistas })
        assertEquals("ya no quedan: se vale repetir", 5, CuentasDelJuego.escoge(muchas.take(8), 5, vistas, Random(1)).size)
    }

    @Test fun deUnSoloArtistaTambienSePuede() {
        val suyas = (1..10).map { c("Rola $it", "La Una") }
        assertNotNull(CuentasDelJuego.partida("artista:La Una", "La Una", CuentasDelJuego.escoge(suyas, 5, emptySet(), Random(1)), suyas, Random(1)))
    }

    @Test fun loQueNoSePuedePreguntar() {
        assertFalse(CuentasDelJuego.sirve(c("Audio", "<unknown>")))
        assertFalse(CuentasDelJuego.sirve(c("Audio", "")))
        assertFalse(CuentasDelJuego.sirve(c("Mix de una hora", "DJ", 3600)))
        assertTrue(CuentasDelJuego.sirve(c("Sin duración", "Alguien", 0)))
    }

    @Test fun siLaLetraDiceElTituloEmpiezaDespues() {
        fun l(s: Int, t: String) = Letras.Linea(s * 1000L, t)
        val hey = listOf(l(1, "Hey Jude, don't make it bad"), l(8, "Take a sad song"), l(20, "Remember to let her"), l(40, "Hey Jude"))
        assertEquals(8_000, CuentasDelJuego.desde(hey, "Hey Jude (Remastered 2015)", 400_000))
        assertEquals("sin letra, del principio", 0, CuentasDelJuego.desde(null, "Hey Jude", 400_000))
        assertEquals("el título sale más adelante", 0, CuentasDelJuego.desde(listOf(l(30, "Hey Jude")), "Hey Jude", 400_000))
        assertEquals("«yo» no está en «suyo»", 0, CuentasDelJuego.desde(listOf(l(2, "El suyo es mejor")), "Yo", 200_000))
        assertEquals("con acento o sin él", 30_000, CuentasDelJuego.desde(listOf(l(2, "AMÁNDOTE así"), l(30, "sigue")), "Amandote", 200_000))
        assertEquals("lo dice siempre", 0, CuentasDelJuego.desde((0..20).map { l(it * 5, "Ya te olvidé") }, "Ya te olvidé", 100_000))
    }

    @Test fun laRacha() {
        assertEquals(1, CuentasDelJuego.rachaAlAcabar(0, null, "2030-03-01"))
        assertEquals(6, CuentasDelJuego.rachaAlAcabar(5, "2030-02-28", "2030-03-01"))
        assertEquals("dos veces el mismo día no suma", 5, CuentasDelJuego.rachaAlAcabar(5, "2030-03-01", "2030-03-01"))
        assertEquals(1, CuentasDelJuego.rachaAlAcabar(5, "2030-02-27", "2030-03-01"))
        assertEquals("hoy todavía no juegas", 5, CuentasDelJuego.rachaViva(5, "2030-02-28", "2030-03-01"))
        assertEquals(0, CuentasDelJuego.rachaViva(5, "2030-02-27", "2030-03-01"))
    }

    @Test fun laQueSeResiste() {
        val a = Marca(c("A", "X"), fallas = 2, cuando = 10)
        val b = Marca(c("B", "X"), fallas = 2, cuando = 20)
        assertNull(CuentasDelJuego.laQueSeResiste(listOf(a.copy(fallas = 1))))
        assertEquals(b, CuentasDelJuego.laQueSeResiste(listOf(a, b)))
    }

    @Test fun compartirNoDiceCualesEran() {
        var p = CuentasDelJuego.partida(Juego.HOY, "La de hoy", muchas.take(5), muchas, Random(1))!!
        repeat(5) { p = p.con(if (it == 1) Ronda(3, fin = true) else Ronda(it % 4, fin = true, puntos = 4 - it % 4)).siguiente() }
        val t = CuentasDelJuego.paraCompartir(p, 3)
        assertTrue(t, "3 días seguidos" in t && "🟥🟥🟥🟥" in t && "⬛⬛⬛⬛" in t)
        p.preguntas.forEach { assertFalse(it.cancion.titulo in t) }
    }
}
