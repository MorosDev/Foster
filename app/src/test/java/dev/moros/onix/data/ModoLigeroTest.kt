package dev.moros.onix.data

import dev.moros.onix.data.ModoLigero.Motivo
import dev.moros.onix.data.ModoLigero.Preferencia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModoLigeroTest {
    @Test
    fun nuncaGanaATodo() {
        assertNull(ModoLigero.decidir(Preferencia.NUNCA, ahorro = true, sinAnimaciones = true, modesto = true))
    }

    @Test
    fun siempreEsElegido() {
        assertEquals(Motivo.ELEGIDO, ModoLigero.decidir(Preferencia.SIEMPRE, ahorro = false, sinAnimaciones = false, modesto = false))
    }

    @Test
    fun automaticoPorOrden() {
        assertNull(ModoLigero.decidir(Preferencia.AUTO, ahorro = false, sinAnimaciones = false, modesto = false))
        assertEquals(Motivo.MODESTO, ModoLigero.decidir(Preferencia.AUTO, ahorro = false, sinAnimaciones = false, modesto = true))
        assertEquals(Motivo.SIN_ANIMACIONES, ModoLigero.decidir(Preferencia.AUTO, ahorro = false, sinAnimaciones = true, modesto = true))
        assertEquals(Motivo.AHORRO, ModoLigero.decidir(Preferencia.AUTO, ahorro = true, sinAnimaciones = true, modesto = true))
    }
}
