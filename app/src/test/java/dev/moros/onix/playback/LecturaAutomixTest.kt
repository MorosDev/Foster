package dev.moros.onix.playback

import android.media.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LecturaAutomixTest {
    @Test
    fun mideSoloAudioUtilSinContarPrerrollHuecosOSolapamientos() {
        val cobertura = CoberturaPcm(100_000, 200_000)
        cobertura.registrar(60_000, 110_000)
        cobertura.registrar(105_000, 140_000)
        cobertura.registrar(160_000, 210_000)
        assertEquals(80_000L, cobertura.leidosUs)
    }

    @Test
    fun admiteElPrerrollAlAbrirPeroAcotaLaBusquedaAlFinal() {
        assertTrue(AnalisisColaAutomix.inicioLecturaValido(0, -21_333))
        assertTrue(AnalisisColaAutomix.inicioLecturaValido(500_000, -21_333))
        assertTrue(AnalisisColaAutomix.inicioLecturaValido(180_000_000, 179_500_000))
        assertFalse(AnalisisColaAutomix.inicioLecturaValido(180_000_000, 0))
    }

    @Test
    fun leePcmEmpaquetadoConSignoYAvanzaUnaMuestraPorCanal() {
        val pcm = ByteBuffer.wrap(byteArrayOf(0, 0, -128, -1, -1, -1, 0, 0, 64))
        val formato = AudioFormat.ENCODING_PCM_24BIT_PACKED
        assertEquals(-1f, AnalisisColaAutomix.amplitudPcm(pcm, formato), 0f)
        assertEquals(-1f / 8388608, AnalisisColaAutomix.amplitudPcm(pcm, formato), 0f)
        assertEquals(0.5f, AnalisisColaAutomix.amplitudPcm(pcm, formato), 0f)
        assertEquals(0, pcm.remaining())
    }

    @Test
    fun normalizaCeroEnOchoBitsYDistinguePcmEnteroDeFlotante() {
        val pcm8 = ByteBuffer.wrap(byteArrayOf(-128))
        assertEquals(0f, AnalisisColaAutomix.amplitudPcm(pcm8, AudioFormat.ENCODING_PCM_8BIT), 0f)
        val pcm = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        pcm.putInt(Int.MIN_VALUE).putFloat(0.25f)
        pcm.flip()
        assertEquals(-1f, AnalisisColaAutomix.amplitudPcm(pcm, AudioFormat.ENCODING_PCM_32BIT), 0f)
        assertEquals(0.25f, AnalisisColaAutomix.amplitudPcm(pcm, AudioFormat.ENCODING_PCM_FLOAT), 0f)
    }
}
