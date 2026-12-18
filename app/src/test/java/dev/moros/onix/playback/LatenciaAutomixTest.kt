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
    fun exigeTresEscuchasEstablesPorFuenteYDispositivo() {
        latencia.registrar(local, 139)
        latencia.registrar(local, 142)
        assertEquals(0L, latencia.anticipo(local))
        latencia.registrar(local, 134)
        assertEquals(139L, latencia.anticipo(local))
        assertEquals(0L, latencia.anticipo(local.copy(remota = true)))
        assertEquals(0L, latencia.anticipo(null))
        assertEquals(0L, latencia.anticipo(bluetooth))
        repeat(3) { latencia.registrar(bluetooth, 210) }
        assertEquals(150L, latencia.anticipo(bluetooth))
        assertEquals(0L, latencia.anticipo(bluetooth.copy(salida = bluetooth.salida.copy(id = 3))))
    }

    @Test
    fun suspendeSiCambiaLaDemoraYSeRecuperaSinArrastrarMedidasAntiguas() {
        repeat(3) { latencia.registrar(local, 140) }
        latencia.registrar(local, 20)
        assertEquals(0L, latencia.anticipo(local))
        latencia.registrar(local, 18)
        latencia.registrar(local, 19)
        assertEquals(19L, latencia.anticipo(local))
        latencia.registrar(local, 400)
        assertEquals(0L, latencia.anticipo(local))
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
