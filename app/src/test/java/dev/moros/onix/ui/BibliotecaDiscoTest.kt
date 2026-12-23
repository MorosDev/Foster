package dev.moros.onix.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.moros.onix.theme.base
import dev.moros.onix.theme.colorDelDisco
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.temaDisco
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BibliotecaDiscoTest {
    @Test fun cincoCancionesPorLado() {
        assertEquals(listOf("A1", "A5", "B1", "C3"), listOf(0, 4, 5, 12).map(::ladoDe))
        assertEquals(listOf("Z5", "AA1", "AZ5", "BA1"), listOf(129, 130, 259, 260).map(::ladoDe))
    }

    @Test fun ningunLadoSeRepite() = assertEquals(5_000, (0 until 5_000).map(::ladoDe).toSet().size)

    @Test fun alSoltarQuedaEnElMasCercano() {
        assertEquals(3, dondeCae(3.4f, 0f))
        assertEquals(4, dondeCae(3.6f, 0.5f))
        assertEquals(-1, dondeCae(-0.8f, -0.9f))
    }

    @Test fun unJalonRapidoPasaUnoAunqueSeaCorto() {
        assertEquals(4, dondeCae(3.1f, -2f))
        assertEquals(2, dondeCae(2.9f, 2f))
        assertEquals(-1, dondeCae(-0.1f, 2f))
    }

    /** La reja se pinta con el color de la portada, que se saca de la tarjeta: tiene que ser el mismo que entró. */
    @Test fun deLaTarjetaSaleElColorDeLaPortada() {
        for (c in listOf(0xFFB8402A, 0xFF2446C8, 0xFF1D7A45, 0xFF101010, 0xFF6E665C, 0xFF7B2D8E)) {
            val portada = Color(c)
            val sale = colorDelDisco(temaDisco(portada).base().inicio().tarjeta).toArgb()
            for (corre in listOf(16, 8, 0)) {
                val esperado = portada.toArgb() shr corre and 0xFF
                val hay = sale shr corre and 0xFF
                assertTrue("$portada: $esperado contra $hay", abs(esperado - hay) <= 12)
            }
        }
    }
}
