package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatenciaAutomixTest {
    private val latencia = LatenciaAutomix()
    private val local = PerfilAutomix(false, SalidaAutomix(1, 2, "Altavoz"))
    private val bluetooth = local.copy(salida = SalidaAutomix(2, 8, "Bluetooth"))

    @Test
    fun sinMedidasSuponeLoTipicoYLuegoAprende() {
        assertEquals(0L, latencia.anticipo(null))
        assertEquals(LatenciaAutomix.TIPICA_MS, latencia.anticipo(local))
        repeat(3) { latencia.registrar(local, 140) }
        assertEquals(140L, latencia.anticipo(local))
        // La otra fuente por la misma salida se parece más que un número general; otra salida no.
        assertEquals(140L, latencia.anticipo(local.copy(remota = true)))
        assertEquals(LatenciaAutomix.TIPICA_MS, latencia.anticipo(bluetooth))
        repeat(3) { latencia.registrar(bluetooth, 340) }
        assertEquals(250L, latencia.anticipo(bluetooth))
    }

    @Test
    fun unaMedidaRaraNoMueveElAdelanto() {
        repeat(4) { latencia.registrar(local, 120) }
        latencia.registrar(local, 20)
        latencia.registrar(local, 900)
        assertEquals(120L, latencia.anticipo(local))
        repeat(3) { latencia.registrar(local, 60) }
        assertEquals(60L, latencia.anticipo(local))
    }

    @Test
    fun adelantaSoloConReservaYConservaLaOportunidadNormal() {
        assertFalse(puedeOrdenarEntrada(5000, 4860, 139, true))
        assertTrue(puedeOrdenarEntrada(5000, 4861, 139, true))
        assertFalse(puedeOrdenarEntrada(5000, 4861, 139, false))
        assertFalse(puedeOrdenarEntrada(5000, 4861, 0, true))
        assertTrue(puedeOrdenarEntrada(5000, 5000, 139, false))
    }

    @Test
    fun historialConservaLasDosEscuchasYSeparaRutas() {
        val historial = HistorialAutomix()
        val con = InformeAutomix(ParejaAutomix("a", "b"), "A → B", true, "Cruce", perfil = local)
        val sin = con.copy(compensar = false)
        val otra = con.copy(perfil = bluetooth)
        listOf(con, sin, otra).forEach(historial::registrar)
        assertEquals(listOf(otra, sin, con), historial.informes.value)
    }
}
