package dev.moros.onix.ui

import dev.moros.onix.data.Escucha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OidoDeArtistasTest {
    private fun e(artista: String, ms: Long, id: Long = 1) = Escucha(id, "x", artista, 0L, ms, ms, true)

    @Test fun elPrincipalPesaMasQueElInvitado() {
        val o = oidoDeArtistas(listOf(e("Solitario, Santiago Vega", 600_000), e("Solitario", 300_000)))
        assertEquals(900_000L, o.de("Solitario"))
        assertEquals(120_000L, o.de("Santiago Vega"))
        assertEquals(0L, o.comoPrincipal["santiagovega"] ?: 0L)
        assertTrue(o.de("Solitario") > o.de("Santiago Vega"))
    }

    @Test fun cadaLetraSaleUnaVez() {
        val orden = listOf("Zoé", "¿Téo?", "21 Savage", "Ángela Aguilar", "¡!", "Alemán", "Tainy", "…", "ı", "Iza").sortedWith(ORDEN_AZ)
        val letras = orden.map { letraAZ(it) }
        val tramos = letras.filterIndexed { i, l -> i == 0 || letras[i - 1] != l }
        assertEquals(tramos.distinct(), tramos)
        assertEquals("#", tramos.first())
        assertEquals("T", letraAZ("¿Téo?"))
    }

    @Test fun cuentaLoDeInternet() {
        // Ids negativos = canciones de internet: antes no contaban.
        val o = oidoDeArtistas(listOf(e("Peso Pluma", 700_000, id = -5)))
        assertEquals(700_000L, o.de("peso pluma"))
        assertEquals("Peso Pluma", o.nombres["pesopluma"])
    }
}
