package dev.moros.onix.playback

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.moros.onix.data.AjustesEq
import dev.moros.onix.data.BandasEq
import dev.moros.onix.data.Ecualizador
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.nio.ByteBuffer

/**
 * Aplica el ecualizador (bandas + refuerzo de graves, con los efectos de Android sobre la sesión de audio del
 * reproductor) y el balance izquierda/derecha (dentro de ExoPlayer, con [Balance]). Vive en el servicio.
 */
@UnstableApi
internal class Efectos(context: Context, private val player: ExoPlayer, private val balance: Balance, scope: CoroutineScope) {
    private val app = context.applicationContext
    private var eq: Equalizer? = null
    private var graves: BassBoost? = null

    init {
        Ecualizador.cargar(app)
        scope.launch { Ecualizador.ajustes.collect { aplicar(it) } }
    }

    /** La sesión de audio cambió: los efectos se vuelven a crear sobre la nueva. */
    fun nuevaSesion() {
        liberar()
        aplicar(Ecualizador.ajustes.value)
    }

    private fun crear() {
        val sesion = player.audioSessionId
        if (sesion == C.AUDIO_SESSION_ID_UNSET) return
        if (eq == null) {
            eq = runCatching { Equalizer(0, sesion) }.getOrNull()?.also { e ->
                runCatching {
                    val rango = e.bandLevelRange
                    Ecualizador.publicarBandas(
                        BandasEq(
                            frecuenciasHz = (0 until e.numberOfBands).map { b -> e.getCenterFreq(b.toShort()) / 1000 },
                            minDb = rango[0] / 100f,
                            maxDb = rango[1] / 100f,
                        ),
                    )
                }
            }
        }
        if (graves == null) graves = runCatching { BassBoost(0, sesion) }.getOrNull()
    }

    private fun aplicar(a: AjustesEq) {
        balance.valor = if (a.activo) a.balance.coerceIn(-1f, 1f) else 0f
        if (!a.activo) {
            runCatching { eq?.enabled = false }
            runCatching { graves?.enabled = false }
            return
        }
        crear()
        eq?.let { e ->
            runCatching {
                val niveles = Ecualizador.nivelesActuales(a)
                niveles.forEachIndexed { i, db ->
                    if (i < e.numberOfBands) e.setBandLevel(i.toShort(), (db * 100).toInt().toShort())
                }
                e.enabled = true
            }
        }
        graves?.let { g ->
            runCatching {
                if (g.strengthSupported) g.setStrength((a.graves.coerceIn(0f, 1f) * 1000).toInt().toShort())
                g.enabled = a.graves > 0f
            }
        }
    }

    fun recortarGraves(cantidad: Float) { balance.recorte = cantidad }

    fun liberar() {
        runCatching { eq?.release() }
        runCatching { graves?.release() }
        eq = null
        graves = null
    }
}

/**
 * Balance izquierda/derecha dentro de ExoPlayer (el ecualizador de Android no lo tiene). Solo audio estéreo de
 * 16 bits (lo normal); con otra cosa se queda quieto y deja pasar el sonido tal cual.
 */
@UnstableApi
internal class Balance : BaseAudioProcessor() {
    /** -1 = todo a la izquierda, 0 = centro, 1 = todo a la derecha. */
    @Volatile var valor = 0f
    @Volatile var recorte = 0f
    private var filtro: GravesAutomix? = null

    override fun onFlush() {
        filtro = if (inputAudioFormat.sampleRate > 0) GravesAutomix(inputAudioFormat.sampleRate) else null
    }

    override fun onReset() { filtro = null }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // Media3 consulta la salida antes de entregar el primer bloque. Si no hay muestras,
        // replaceOutputBuffer(0) puede devolver el propio EMPTY_BUFFER de entrada.
        if (!inputBuffer.hasRemaining()) return
        val b = valor
        val izq = if (b > 0f) 1f - b else 1f
        val der = if (b < 0f) 1f + b else 1f
        val salida = replaceOutputBuffer(inputBuffer.remaining())
        val objetivo = recorte
        val graves = filtro?.takeIf { objetivo > 0f || it.activo }
        if (graves == null && b == 0f) {
            salida.put(inputBuffer)
            salida.flip()
            return
        }
        while (inputBuffer.remaining() >= 4) {
            graves?.avanzar(objetivo)
            val l = inputBuffer.short
            val r = inputBuffer.short
            salida.putShort(((graves?.procesar(l, 0) ?: l) * izq).toInt().toShort())
            salida.putShort(((graves?.procesar(r, 1) ?: r) * der).toInt().toShort())
        }
        // Un byte suelto (no debería pasar): se pasa tal cual.
        while (inputBuffer.hasRemaining()) salida.put(inputBuffer.get())
        salida.flip()
    }
}
