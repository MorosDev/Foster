package dev.moros.onix.playback

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReintentosRedTest {
    @Test fun unFalloDelMotorPausaSinSaltarNiReintentarLaRed() {
        for (remota in listOf(false, true)) {
            for (codigo in listOf(PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK,
                PlaybackException.ERROR_CODE_UNSPECIFIED, PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED)) {
                assertEquals(AccionTrasError.PAUSAR, accionTrasError(remota, codigo))
            }
        }
    }

    @Test fun distingueArchivoAusentePermisosYRed() {
        val ausente = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
        assertEquals(AccionTrasError.ARCHIVO_AUSENTE, accionTrasError(false, ausente))
        assertEquals(AccionTrasError.PAUSAR, accionTrasError(false, PlaybackException.ERROR_CODE_IO_NO_PERMISSION))
        assertEquals(AccionTrasError.RECUPERAR_RED, accionTrasError(true, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertEquals(AccionTrasError.RECUPERAR_RED, accionTrasError(true, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
    }

    @Test fun esperaLaRedYLimitaLosReintentos() {
        val r = ReintentosRed()
        assertFalse(r.toca(false, 0))
        assertTrue(r.toca(true, 1000))
        assertFalse(r.toca(true, 2000))
        assertTrue(r.toca(true, 6000))
        assertTrue(r.toca(true, 16000))
        assertFalse(r.toca(true, 96000))
        assertFalse(r.toca(false, 97000))
        assertTrue(r.toca(true, 98000))
    }

    @Test fun conInternetSeRindeTrasTresIntentos() {
        val r = ReintentosRed()
        assertTrue(r.toca(true, 0))
        assertTrue(r.toca(true, 5000))
        assertTrue(r.toca(true, 15000))
        assertFalse(r.agotados(true, 20000))
        assertTrue(r.agotados(true, 30000))
        assertFalse(r.agotados(false, 30000))
    }
}
