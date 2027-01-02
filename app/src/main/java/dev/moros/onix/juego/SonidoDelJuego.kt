package dev.moros.onix.juego

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import dev.moros.onix.data.HacerVersos
import dev.moros.onix.data.Song
import dev.moros.onix.playback.Fuentes
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Deja pasar un pedazo exacto: tira el silencio de antes de la música y a los [duraMs] se calla. Se cuenta aquí adentro y no con la hora del reproductor: con pedazos de
 * un segundo, lo que tarda en arrancar o en pausarse se notaría. De paso anota qué tan fuerte va, para mover las barras con lo que de verdad suena.
 */
@UnstableApi
internal class PedazoExacto : BaseAudioProcessor() {
    /** Cuánto deja pasar la próxima vez que se empiece. */
    @Volatile var duraMs = TRAMOS.first()
    @Volatile private var hastaMs = duraMs
    private var empezo = false
    private var tirados = 0L
    private var van = 0L
    private val fuerzas = FloatArray(MAXIMO_MS / CADA_MS)
    @Volatile private var medidas = 0
    private var suma = 0.0
    private var cuantos = 0

    /** Qué tan fuerte suena (0 a 1) a los [ms] de haber empezado. */
    fun fuerza(ms: Long): Float = (ms / CADA_MS).toInt().let { if (it in 0 until medidas) fuerzas[it] else 0f }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val canales = inputAudioFormat.channelCount
        val hz = inputAudioFormat.sampleRate
        val entra = inputBuffer.order(ByteOrder.nativeOrder())
        if (!empezo) {
            val inicio = entra.position()
            val suena = (0 until entra.remaining() / 2).firstOrNull { abs(entra.getShort(inicio + it * 2).toInt()) >= SE_OYE }
            val silencio = (suena ?: (entra.remaining() / 2)) / canales
            tirados += silencio
            entra.position(inicio + silencio * canales * 2)
            // Una que empieza de la nada y sube muy despacio suena como venga: esperarla más sería brincarse la entrada.
            if (suena == null && tirados < ESPERA_S * hz) { entra.position(entra.limit()); return }
            empezo = true
        }
        val sale = replaceOutputBuffer(entra.remaining())
        val porMedida = hz * CADA_MS / 1000
        while (entra.remaining() >= canales * 2) {
            val ms = van * 1000f / hz
            val k = minOf(ms / ENTRA_MS, (hastaMs - ms) / SALE_MS, 1f).coerceAtLeast(0f)
            repeat(canales) {
                val v = entra.short * k
                suma += v * v
                sale.putShort(v.toInt().toShort())
            }
            cuantos++
            van++
            if (cuantos >= porMedida) {
                if (medidas < fuerzas.size) { fuerzas[medidas] = (sqrt(suma / (cuantos * canales)) / FUERTE).toFloat().coerceAtMost(1f); medidas++ }
                suma = 0.0
                cuantos = 0
            }
        }
        entra.position(entra.limit())
        sale.flip()
    }

    override fun onFlush() {
        empezo = false; tirados = 0; van = 0; medidas = 0; suma = 0.0; cuantos = 0
        hastaMs = duraMs
    }

    override fun onReset() = onFlush()

    companion object {
        /** −36 dB: por debajo, en el celular no se oye que ya empezó. */
        private const val SE_OYE = 520
        private const val ESPERA_S = 20L
        private const val ENTRA_MS = 12f
        private const val SALE_MS = 90f
        private const val CADA_MS = 33
        private const val MAXIMO_MS = 40_000
        /** Lo que promedia la música de ahora en sus partes fuertes. */
        private const val FUERTE = 9_000.0
    }
}

/**
 * Lo que suena en el juego. Es un reproductor aparte: la cola, la canción de la app y las escuchas no se enteran. La música de la app se pausa antes de usarlo.
 */
@OptIn(UnstableApi::class)
internal class SonidoDelJuego(private val context: Context) {
    private val pedazo = PedazoExacto()
    private var motor: ExoPlayer? = null
    private var puesta: Song? = null
    private var desde = 0L

    /** No se pudo leer la canción. */
    var fallo by mutableStateOf(false)
        private set
    /** Se pidió y todavía no suena (viene de internet). */
    var cargando by mutableStateOf(false)
        private set
    var sonando by mutableStateOf(false)
        private set

    private fun motor(): ExoPlayer = motor ?: ExoPlayer.Builder(context, object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context).setEnableFloatOutput(false).setAudioProcessors(arrayOf(pedazo)).build()
    }).setMediaSourceFactory(HacerVersos.medios(Fuentes.fabrica(context))).build().also { m ->
        motor = m
        m.setAudioAttributes(AudioAttributes.DEFAULT, true)
        m.setHandleAudioBecomingNoisy(true)
        m.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { fallo = true }
            override fun onEvents(player: Player, events: Player.Events) {
                sonando = player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE
                cargando = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING
            }
        })
    }

    /** Deja lista [song] para oírla desde [ms]. Todavía no suena. */
    fun pon(song: Song, ms: Long) {
        fallo = false
        puesta = song
        desde = ms
        motor().run {
            playWhenReady = false
            setMediaItem(MediaItem.fromUri(song.uri), ms)
            prepare()
        }
    }

    /** Suena desde el principio de su pedazo, [dura] milisegundos. */
    fun suena(dura: Long) {
        val m = motor ?: return
        if (puesta == null) return
        pedazo.duraMs = dura
        // El salto vacía lo que ya estaba cargado: así el pedazo siempre se cuenta desde cero. Saltar a donde ya está no hace nada, por eso el milisegundo de más.
        m.seekTo(if (m.currentPosition == desde) desde + 1 else desde)
        if (m.playbackState == Player.STATE_IDLE) m.prepare()
        m.play()
    }

    fun calla() { motor?.pause() }

    /** Cuánto lleva sonando el pedazo. */
    fun va(): Long = motor?.let { (it.currentPosition - desde).coerceAtLeast(0) } ?: 0
    fun fuerza(ms: Long): Float = pedazo.fuerza(ms)

    /** Se acabó la canción antes que el pedazo. */
    fun seAcabo(): Boolean = motor?.playbackState == Player.STATE_ENDED

    fun quita() {
        motor?.release()
        motor = null
        puesta = null
        fallo = false; cargando = false; sonando = false
    }
}
