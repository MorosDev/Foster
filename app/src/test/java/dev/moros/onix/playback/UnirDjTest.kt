package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnirDjTest {
    private fun lado(bpm: Double, tonica: Int? = null, db: Double = -10.0) = LadoDj(60_000 / bpm, 0.9, tonica, true, db)
    private val bpm = listOf(87, 123, 79, 105, 92, 128, 89, 110, 81, 95, 103, 80).map { it.toDouble() }
    /** Los pares de la decena de los 100 no se conocen. */
    private fun dj(i: Int) = if (i >= 100) CancionDj("x$i", null) else CancionDj("a${i % 5}", FichaDj(lado(bpm[i]), lado(bpm[i])))
    private val lista = (0 until 6).toList() + listOf(100, 101, 102) + (6 until 12)

    @Test fun laQueSuenaVaPrimeroYLoDesconocidoAlFinal() {
        val u = UnirDj.unir(lista, sonando = 3, plazoMs = 300, dj = ::dj)
        assertEquals(lista.sorted(), u.canciones.sorted())
        assertEquals(3, u.canciones.first())
        assertEquals(12, u.corte)
        assertEquals(setOf(100, 101, 102), u.canciones.drop(u.corte).toSet())
        assertEquals(12, u.conocidas)
        assertEquals(11, u.cambios)
        assertTrue("${u.alCompas}", u.alCompas >= 8)
    }

    @Test fun siSuenaUnaQueNoConoceTambienVaPrimero() {
        val u = UnirDj.unir(lista, sonando = lista.indexOf(101), plazoMs = 300, dj = ::dj)
        assertEquals(101, u.canciones.first())
        assertEquals(13, u.corte)
    }

    @Test fun otroOrdenEsOtroYConservaLaPrimera() {
        val u = UnirDj.unir(lista, 0, plazoMs = 300, dj = ::dj)
        val v = UnirDj.unir(lista, 0, anterior = u.canciones, semilla = 5, plazoMs = 300, dj = ::dj)
        assertEquals(u.canciones.first(), v.canciones.first())
        assertNotEquals(u.canciones, v.canciones)
        assertEquals(u.canciones.sorted(), v.canciones.sorted())
    }

    @Test fun sinConocerNingunaNoSeInventaNada() {
        val u = UnirDj.unir((100 until 110).toList(), null, plazoMs = 200, dj = ::dj)
        assertEquals(10, u.canciones.toSet().size)
        assertEquals(0, u.alCompas)
        assertEquals(0, u.cambios)
        assertEquals(0, UnirDj.unir(emptyList<Int>(), null, dj = ::dj).canciones.size)
    }

    @Test fun laUnionDiceLaVerdad() {
        fun c(b: Double, t: Int?, db: Double) = CancionDj("a", FichaDj(lado(b, t, db), lado(b, t, db)))
        assertEquals("Mismo ritmo · mismo tono", UnirDj.union(c(90.0, 2, -10.0), c(91.0, 2, -10.0)).texto)
        assertEquals("Mismo ritmo · sube la energía", UnirDj.union(c(90.0, null, -14.0), c(91.0, null, -8.0)).texto)
        assertEquals("Mismo ritmo", UnirDj.union(c(90.0, null, -10.0), c(91.0, null, -9.0)).texto)
        assertFalse(UnirDj.union(c(90.0, 2, -10.0), c(120.0, 2, -10.0)).juntas)
        assertFalse(UnirDj.union(dj(100), c(120.0, 2, -10.0)).juntas)
    }

    @Test fun laOidaRapidaNuncaSeSaleDeLaCancion() {
        for (dura in listOf(40_000L, 61_000L, 95_000L, 180_000L, 600_000L)) {
            val (a, b) = AprendizDj.pedazos(dura)
            for (r in listOf(a, b)) assertTrue("$dura $r", r.first >= 0 && r.last <= dura && r.last - r.first == 18_000L)
            assertTrue(a.first <= b.first)
        }
        // En una canción normal: pasada la intro y antes del final.
        assertEquals(8_000L..26_000L, AprendizDj.pedazos(200_000).first)
        assertEquals(160_000L..178_000L, AprendizDj.pedazos(200_000).second)
    }

    @Test fun loMedidoConCalmaManda() {
        val calma = lado(90.0)
        val rapida = lado(91.0).copy(rapida = true)
        assertEquals(calma, FichasDj.mejor(calma, rapida))
        assertEquals(calma, FichasDj.mejor(rapida, calma))
        assertEquals(rapida, FichasDj.mejor(null, rapida))
        assertEquals(calma, FichasDj.mejor(calma, null))
        val oida = calma.copy(timbre = List(36) { 0 })
        assertTrue(FichaDj(oida, oida).aFondo && !FichaDj(oida, rapida).aFondo && FichaDj(calma, rapida).completa)
        // Las de antes de medir el timbre se vuelven a oír cuando se pueda.
        assertFalse(FichaDj(calma, calma).aFondo)
    }

    @Test fun loQueNoSeConoceNoDiceNada() {
        assertTrue(UnirDj.union(dj(100), dj(1)).porConocer)
        assertFalse(UnirDj.union(dj(0), dj(1)).porConocer)
    }
}
