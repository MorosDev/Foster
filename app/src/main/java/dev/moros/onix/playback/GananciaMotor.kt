package dev.moros.onix.playback

import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.roundToInt

internal fun admitirGanancia(manual: Boolean, posicionMs: Long) = manual || posicionMs <= 8_000

internal fun pasoGanancia(inicio: Float, fin: Float, paso: Int) =
    if (paso >= 12) fin else inicio + (fin - inicio) * paso / 12f

/** Una envolvente por reproductor. El cruce de Automix multiplica la atenuación por su propio factor. */
internal class TransicionGanancia(
    private val scope: CoroutineScope,
    private val aplicar: (Float) -> Unit,
) {
    private var cambio: Job? = null
    private var actual = 0f
    var objetivo = 0f
        private set

    fun iniciar(db: Float) {
        cambio?.cancel()
        objetivo = db
        actual = db
        aplicar(db)
    }

    fun ajustar(db: Float) {
        if (objetivo == db) return
        cambio?.cancel()
        objetivo = db
        val inicio = actual
        cambio = scope.launch {
            for (paso in 1..12) {
                delay(40)
                actual = pasoGanancia(inicio, db, paso)
                aplicar(actual)
            }
        }
    }

    fun cancelar() = cambio?.cancel()
}

internal class GananciaMotor(
    private val motor: ExoPlayer,
    scope: CoroutineScope,
    private val balance: Balance,
    private val aplicar: (Float) -> Unit,
) {
    private var realce: LoudnessEnhancer? = null
    private val transicion = TransicionGanancia(scope, ::fijar)
    var volumen = 1f
        private set

    fun iniciar(db: Float) = transicion.iniciar(db)
    fun ajustar(db: Float) = transicion.ajustar(db)

    private var proteger = false
    private var decibelios = 0f

    fun protegerPicos(activo: Boolean) {
        if (proteger == activo) return
        proteger = activo
        fijar(decibelios)
    }

    private fun fijar(db: Float) {
        decibelios = db
        volumen = if (db < 0) 10.0.pow(db / 20.0).toFloat() else 1f
        // Ningún realce de sesión debe volver a elevar el PCM ya protegido.
        if (proteger) {
            runCatching { realce?.release() }
            realce = null
            balance.realcePcm = if (db > 0f) 10.0.pow(db / 20.0).toFloat() else 1f
        } else {
            balance.realcePcm = 0f
        }
        if (!proteger) runCatching {
            if (db > 0 && realce == null && motor.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                realce = LoudnessEnhancer(motor.audioSessionId)
            }
            realce?.let {
                if (db > 0) it.setTargetGain((db * 100).roundToInt())
                if (it.enabled != (db > 0)) it.enabled = db > 0
            }
        }
        aplicar(volumen)
    }

    fun nuevaSesion() {
        liberar()
        iniciar(transicion.objetivo)
    }

    fun liberar() {
        transicion.cancelar()
        runCatching { realce?.release() }
        realce = null
    }
}
