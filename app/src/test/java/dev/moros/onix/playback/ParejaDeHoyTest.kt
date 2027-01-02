package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParejaDeHoyTest {
    private fun c(artista: String, bpm: Double?, tonica: Int? = 0, menor: Boolean = false) =
        LadoDj(bpm?.let { 60_000 / it }, if (bpm == null) 0.0 else 0.9, tonica, menor, -12.0).let { CancionDj(artista, FichaDj(it, it), setOf("rock")) }

    @Test fun soloLasQueDeVerdadPegan() {
        val las = listOf(c("a", 120.0), c("b", 121.0), c("c", 97.0), c("d", 120.0, tonica = 6), c("a", 120.0), c("e", null), CancionDj("f", null))
        val dos = CuentasDePareja.parejas(las)
        assertTrue(dos.isNotEmpty())
        dos.forEach { d ->
            val (x, y) = las[d.a] to las[d.b]
            assertTrue("del mismo artista", x.artista != y.artista)
            assertTrue("${x.artista} y ${y.artista}", setOf(x.artista, y.artista) == setOf("a", "b"))
        }
        assertEquals(dos.map { it.costo }.sorted(), dos.map { it.costo })
    }

    @Test fun diceLaVerdadDelRitmoYDelTono() {
        assertEquals("Van al mismo ritmo y en el mismo tono", CuentasDePareja.porque(c("a", 120.0), c("b", 120.5)))
        assertEquals("Van casi al mismo ritmo y en el mismo tono", CuentasDePareja.porque(c("a", 120.0), c("b", 126.0)))
        assertEquals("Van al mismo ritmo", CuentasDePareja.porque(c("a", 120.0), c("b", 120.0, tonica = null)))
    }

    /** Tiene que caer antes de donde Automix puede decidir salir; si no, la mezcla llegaría tarde. */
    @Test fun empiezaConTiempoDePrepararLaMezcla() {
        assertEquals(120_000L, CuentasDePareja.desde(200_000))
        assertEquals(0L, CuentasDePareja.desde(60_000))
        listOf(95_000L, 200_000L, 400_000L).forEach { d -> assertTrue("$d", d - PuntosDj.corteFinal(d) - CuentasDePareja.desde(d) >= 30_000) }
    }
}
