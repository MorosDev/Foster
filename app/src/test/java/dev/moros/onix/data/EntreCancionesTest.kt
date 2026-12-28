package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Test

class EntreCancionesTest {
    @Test fun prenderEnLaColaEsElMismoAjuste() {
        for (hoy in EntreCanciones.entries) assertEquals(EntreCanciones.AUTOMIX, hoy.conAutomix(true, null))
    }

    @Test fun alApagarloRegresaLoQueHabia() {
        assertEquals(EntreCanciones.FUNDIDO, EntreCanciones.AUTOMIX.conAutomix(false, EntreCanciones.FUNDIDO))
        assertEquals(EntreCanciones.CORTE, EntreCanciones.AUTOMIX.conAutomix(false, EntreCanciones.CORTE))
        // Quien lo escogió en Ajustes antes de que se anotara lo de antes.
        assertEquals(EntreCanciones.CORTE, EntreCanciones.AUTOMIX.conAutomix(false, null))
        assertEquals(EntreCanciones.CORTE, EntreCanciones.AUTOMIX.conAutomix(false, EntreCanciones.AUTOMIX))
    }

    @Test fun apagarElDelModoDjNoTocaElAjuste() {
        // El Modo DJ prende Automix sin guardarlo: apagarlo desde la cola no debe quitar el fundido.
        assertEquals(EntreCanciones.FUNDIDO, EntreCanciones.FUNDIDO.conAutomix(false, EntreCanciones.CORTE))
    }
}
