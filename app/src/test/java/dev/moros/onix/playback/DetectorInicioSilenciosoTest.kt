package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class DetectorInicioSilenciosoTest {
    @Test
    fun dejaUnMargenAntesDelPrimerSonido() {
        val detector = DetectorInicioSilencioso()
        repeat(400) { i -> detector.medir(i * 10_000L, (i + 1) * 10_000L, 0f, 0.0) }
        detector.medir(4_000_000L, 4_010_000L, 0.2f, 0.004)
        assertEquals(3_850L, detector.posicionEntradaMs())
    }

    @Test
    fun conservaUnaIntroduccionSuave() {
        val detector = DetectorInicioSilencioso()
        detector.medir(0L, 10_000L, 0.004f, 0.00000005)
        detector.medir(10_000L, 20_000L, 0.2f, 0.004)
        assertEquals(0L, detector.posicionEntradaMs())
    }

    @Test
    fun conservaElInicioSiLaLecturaTieneUnHueco() {
        val detector = DetectorInicioSilencioso()
        detector.medir(0L, 10_000L, 0f, 0.0)
        detector.medir(2_000_000L, 2_010_000L, 0.2f, 0.004)
        assertEquals(0L, detector.posicionEntradaMs())
    }

    @Test
    fun conservaElInicioSiNoSeEncontroSonido() {
        val detector = DetectorInicioSilencioso()
        repeat(1_000) { i -> detector.medir(i * 10_000L, (i + 1) * 10_000L, 0f, 0.0) }
        assertEquals(0L, detector.posicionEntradaMs())
    }

    @Test
    fun alineaElPrimerGolpeDesdeLaPosicionQueSiVaASonar() {
        val saliente = PulsoAutomix(500.0, 10_100.0, 10_100L, 17_100L)
        val entrante = PulsoAutomix(500.0, 4_250.0, 4_250L, 8_750L)
        assertEquals(13_200L, entradaAlPulso(13_000L, saliente, entrante, posicionEntradaMs = 3_850L).inicioMs)
    }
}
