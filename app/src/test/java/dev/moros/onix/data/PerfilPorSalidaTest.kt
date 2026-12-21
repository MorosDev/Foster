package dev.moros.onix.data

import dev.moros.onix.playback.BandaPro
import dev.moros.onix.playback.CurvaPro
import dev.moros.onix.playback.PerfilPorSalida as Salidas
import dev.moros.onix.playback.SalidaAudio
import dev.moros.onix.playback.TipoSalida
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PerfilPorSalidaTest {
    @Test fun alRegresarDeUnaSalidaConPerfilVuelveLoDeAntes() {
        val antes = AjustesEq(activo = false, preset = "Graves", balance = 0.2f)
        val perfil = PerfilFoster("Audífonos", CurvaPro(0, listOf(BandaPro(80, 4f, 1f))), -2f, 1.2f, 0.5f, 0f, true)
        val con = antes.aplicar(perfil).copy(respaldoSalida = antes.respaldo())
        assertTrue(con.activo && con.foster)
        assertEquals(-2f, con.previoDb)
        val despues = con.restaurar(con.respaldoSalida!!)
        assertFalse(despues.activo)
        assertFalse(despues.foster)
        assertEquals("Graves", despues.preset)
        assertEquals(0.2f, despues.balance)
        assertNull(despues.avanzada)
    }

    private val original = AjustesEq(
        preset = "Graves", tuyo = listOf(3f, 1f, 0f), tuyoFoster = listOf(-3f, 1f, 2f, 3f, 4f),
        perfiles = listOf(
            AjustesEq(previoDb = -8f, bajito = false, cruce = true).perfil("Cascos"),
            AjustesEq(previoDb = -2f).perfil("Cable"),
        ),
    )

    @Test fun conservaLaCurvaManualAunqueSueneUnPresetYSeReinicieEnOtraSalida() {
        val a = Salidas.asignar(original, "bt:A", "Cascos")
        assertTrue(a.cruce)
        assertFalse(a.bajito)
        val b = Salidas.asignar(a, "cable", "Cable")
        assertEquals(-2f, b.previoDb)
        assertEquals(a.respaldoSalida, b.respaldoSalida)
        val guardado = Json.encodeToString(AjustesEq.serializer(), b)
        val leido = Json.decodeFromString(AjustesEq.serializer(), guardado)
        assertEquals(original.copy(porSalida = b.porSalida), Salidas.cambiarSalida(leido, "altavoz"))
    }

    @Test fun borrarPerfilActivoLimpiaAmbasSalidasYRespetaLosOtrosPerfiles() {
        val a = Salidas.asignar(original, "bt:A", "Cascos")
        val b = Salidas.asignar(a, "bt:B", "cascos")
        val nuevo = Salidas.guardar(b, "CASCOS")
        assertEquals(listOf("CASCOS", "CASCOS"), nuevo.porSalida.values.toList())
        val limpio = Salidas.eliminar(nuevo, "Cascos", "bt:B")
        assertEquals(original.copy(perfiles = original.perfiles.drop(1)), limpio)
        assertEquals(limpio, Salidas.cambiarSalida(limpio, "altavoz"))
    }

    @Test fun restaurarCurvaParametricaYConservarInterruptorGlobal() {
        val base = original.copy(avanzada = CurvaPro(0, listOf(BandaPro(90, 2f))))
        val a = Salidas.asignar(base, "A", "Cascos").copy(volumenParejo = false)
        assertEquals(base.copy(volumenParejo = false), Salidas.asignar(a, "A", null))
    }

    @Test fun perfilAntiguoHeredaLosValoresDeBase() {
        val antiguo = original.perfiles.last().copy(bajito = null, cruce = null)
        val leido = Json.decodeFromString(PerfilFoster.serializer(), Json.encodeToString(PerfilFoster.serializer(), antiguo))
        val a = Salidas.asignar(original.copy(perfiles = listOf(original.perfiles.first(), leido)), "A", "Cascos")
        val b = Salidas.asignar(a, "B", "Cable")
        assertTrue(b.bajito)
        assertFalse(b.cruce)
        assertEquals(-2f, b.previoDb)
    }

    @Test fun recuperaRespaldoAunqueSeHayaPerdidoLaAsociacion() {
        val a = Salidas.asignar(original, "A", "Cascos").copy(perfiles = emptyList())
        assertEquals(original.copy(perfiles = emptyList()), Salidas.cambiarSalida(a, "A", misma = true))
    }

    @Test fun bluetoothGenericoNoActivaLaMezclaHastaIdentificarAudifonos() {
        val bt = SalidaAudio("bt:A", "A")
        val base = original.copy(cruce = true)
        assertNull(bt.tipo(base))
        val a = bt.elegir(base, TipoSalida.AUDIFONOS)
        assertEquals(TipoSalida.AUDIFONOS, bt.tipo(a))
        assertNull(SalidaAudio("bt:B", "B").tipo(a))
        assertEquals(base, bt.elegir(a, null))
    }

    @Test fun corregirYVolverAAutomaticoConservaElTipoDetectado() {
        val cable = SalidaAudio("cable", "Cable", TipoSalida.AUDIFONOS)
        val coche = cable.elegir(original, TipoSalida.AUTOMOVIL)
        val leido = Json.decodeFromString(AjustesEq.serializer(), Json.encodeToString(AjustesEq.serializer(), coche))
        assertEquals(TipoSalida.AUTOMOVIL, cable.tipo(leido))
        assertEquals(TipoSalida.AUDIFONOS, cable.tipo(cable.elegir(leido, null)))
        assertEquals(TipoSalida.AUDIFONOS, cable.tipo(original.copy(tipoPorSalida = mapOf("cable" to "desconocido"))))
        val celular = SalidaAudio("altavoz", "Celular", TipoSalida.BOCINA)
        assertEquals(original, celular.elegir(original, TipoSalida.AUDIFONOS))
    }

    @Test fun olvidarUnaSalidaRestauraElSonidoYRespetaLasDemas() {
        val bt = SalidaAudio("bt:A", "A")
        val base = original.copy(porSalida = mapOf("cable" to "Cable"), tipoPorSalida = mapOf("bt:B" to "BOCINA"))
        val elegido = bt.elegir(Salidas.asignar(base, bt.clave, "Cascos"), TipoSalida.AUDIFONOS)
        val temporal = elegido.copy(salidaTemporal = bt.clave)
        assertEquals(-8f, temporal.previoDb)
        assertEquals(temporal, Salidas.cambiarSalida(temporal, bt.clave, misma = true))
        assertEquals(base, temporal.sinSalidaTemporal())
        assertEquals(base, Salidas.cambiarSalida(temporal, "altavoz"))
        assertEquals(Salidas.cambiarSalida(base, "cable"), Salidas.cambiarSalida(temporal, "cable"))
        assertEquals(elegido, temporal.copy(salidaTemporal = null).sinSalidaTemporal())
    }

    @Test fun unPerfilElegidoDespuesDeDesactivarRecordarTampocoSeGuarda() {
        val temporal = original.copy(salidaTemporal = "bt:A")
        val elegido = Salidas.asignar(temporal, "bt:A", "Cascos")
        val guardado = Json.encodeToString(AjustesEq.serializer(), elegido.sinSalidaTemporal())
        assertEquals(original, Json.decodeFromString(AjustesEq.serializer(), guardado))
        assertEquals(temporal, Salidas.asignar(elegido, "bt:A", null))
    }
}
