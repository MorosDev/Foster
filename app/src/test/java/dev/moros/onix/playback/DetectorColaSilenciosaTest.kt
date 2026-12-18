package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetectorColaSilenciosaTest {
    @Test
    fun adelantaElCruceCuandoElSilencioLlegaHastaElFinal() {
        val d = DetectorColaSilenciosa(120_000_000L)
        d.medir(115_000_000L, 0.14f, 0.003)
        d.medir(120_000_000L, 0.0001f, 0.0)
        assertEquals(115_150L, d.finAudibleMs())
    }

    @Test
    fun conservaElFinalSiVuelveASonarDespuesDeUnaPausa() {
        val d = DetectorColaSilenciosa(120_000_000L)
        d.medir(115_000_000L, 0.14f, 0.003)
        d.medir(119_500_000L, 0f, 0.0)
        d.medir(120_000_000L, 0.03f, 0.000001)
        assertNull(d.finAudibleMs())
    }

    @Test
    fun conservaElFinalSiNoSeDecodificoCompleto() {
        val d = DetectorColaSilenciosa(120_000_000L)
        d.medir(115_000_000L, 0.14f, 0.003)
        d.medir(118_000_000L, 0f, 0.0)
        assertNull(d.finAudibleMs())
    }

    @Test
    fun conservaElFinalSiTodaLaMuestraEstaEnSilencio() {
        val d = DetectorColaSilenciosa(120_000_000L)
        d.medir(110_000_000L, 0f, 0.0)
        d.medir(120_000_000L, 0f, 0.0)
        assertNull(d.finAudibleMs())
    }
}
