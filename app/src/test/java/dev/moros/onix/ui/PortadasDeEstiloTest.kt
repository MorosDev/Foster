package dev.moros.onix.ui

import dev.moros.onix.data.EstiloPortada
import dev.moros.onix.data.PortadaElegida
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortadasDeEstiloTest {
    @Test fun elEstiloSeGuardaYSeLee() {
        EstiloPortada.entries.forEach { e ->
            assertEquals(PortadaElegida.Estilo(e), PortadaElegida.de(PortadaElegida.Estilo(e).guardada))
        }
    }

    @Test fun unEstiloDesconocidoEsLaPrimera() {
        assertEquals(PortadaElegida.Primera, PortadaElegida.de("estilo:nada"))
    }

    @Test fun huellaSiempreDentroDeRango() {
        val ids = (1L..60L).toList()
        val a = alturasHuella(ids, "Rap", mapOf(3L to 40, 7L to 1))
        assertEquals(28, a.size)
        assertTrue(a.all { it in 0.18f..1f })
        assertEquals(12, alturasHuella(listOf(1L, 2L), "x", emptyMap()).size)
        assertEquals(20, alturasHuella(emptyList(), "x", emptyMap()).size)
    }

    @Test fun laMasPuestaEsLaMasAlta() {
        val ids = (1L..20L).toList()
        val a = alturasHuella(ids, "x", mapOf(5L to 50))
        assertEquals(a.indices.maxByOrNull { a[it] }, a.indices.first { ids[it * ids.size / a.size] == 5L })
    }
}
