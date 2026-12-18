package dev.moros.onix.playback

import androidx.media3.common.PlaybackException

internal enum class AccionTrasError { PAUSAR, ARCHIVO_AUSENTE, RECUPERAR_RED }

/** Un fallo del motor afecta a toda la cola, incluso si la pista actual es de internet. */
internal fun accionTrasError(remota: Boolean, codigo: Int): AccionTrasError = when {
    !remota && codigo == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> AccionTrasError.ARCHIVO_AUSENTE
    !remota -> AccionTrasError.PAUSAR
    codigo == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK ||
        codigo == PlaybackException.ERROR_CODE_UNSPECIFIED ||
        codigo in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED until PlaybackException.ERROR_CODE_DRM_UNSPECIFIED ->
        AccionTrasError.PAUSAR
    else -> AccionTrasError.RECUPERAR_RED
}

/** Tres intentos por corte de red. Una reconexión permite volver a probar inmediatamente. */
internal class ReintentosRed {
    private var intentos = 0
    private var siguiente = 0L

    fun reiniciar() {
        intentos = 0
        siguiente = 0L
    }

    fun toca(enLinea: Boolean, ahora: Long): Boolean {
        if (!enLinea) {
            reiniciar()
            return false
        }
        if (intentos >= 3 || ahora < siguiente) return false
        intentos++
        siguiente = ahora + 5_000L * intentos
        return true
    }

    /** Con internet ya se intentó tres veces y pasó la última espera: la canción no sirve, hay que brincarla. */
    fun agotados(enLinea: Boolean, ahora: Long): Boolean = enLinea && intentos >= 3 && ahora >= siguiente
}
