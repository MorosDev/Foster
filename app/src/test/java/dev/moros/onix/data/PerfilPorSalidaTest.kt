package dev.moros.onix.data

import dev.moros.onix.playback.BandaPro
import dev.moros.onix.playback.CurvaPro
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
}
