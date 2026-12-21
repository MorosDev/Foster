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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Cada reproductor aplica el motor elegido. [Balance] comparte el paso PCM de Foster y Automix.
 * El ecualizador y el refuerzo de sesión de Android se desactivan al elegir el motor propio.
 */
@UnstableApi
internal class Efectos(context: Context, private val player: ExoPlayer, private val balance: Balance, scope: CoroutineScope) {
    private val app = context.applicationContext
    private var eq: Equalizer? = null
    private var graves: BassBoost? = null

    init {
        Ecualizador.cargar(app)
        scope.launch {
            combine(Ecualizador.ajustes, EstadoSalida.actual, EstadoSalida.bajito) { a, _, _ -> a }.collect { aplicar(it) }
        }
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
        balance.foster = a.activo && a.foster
        balance.valor = if (a.activo) a.balance.coerceIn(-1f, 1f) else 0f
        if (!a.activo || a.foster) {
            runCatching { eq?.enabled = false }
            runCatching { graves?.enabled = false }
            balance.curva = if (a.activo) CurvaFoster(
                Ecualizador.nivelesActuales(a), a.previoDb, a.graves, a.amplitud, a.avanzada, a.compensar,
                bajito = if (a.bajito) EstadoSalida.bajito.value else 0f,
                cruce = if (a.cruce && EstadoSalida.actual.value?.audifonos == true) 1f else 0f,
            ) else CurvaFoster.neutra
            return
        }
        balance.curva = CurvaFoster.neutra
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

/** PCM de 16 bits. Convertir mono antes de aplicar el balance mantiene fija la salida de Media3. */
@UnstableApi
internal class Balance(private val canal: Int = 0, private val reloj: RelojEspectro? = null) : BaseAudioProcessor() {
    /** -1 = todo a la izquierda, 0 = centro, 1 = todo a la derecha. */
    @Volatile var valor = 0f
    @Volatile var recorte = 0f
    @Volatile var curva = CurvaFoster.neutra
    @Volatile var foster = false
    private var origen = Any()
    private var escritos = 0L
    private var comparador: ComparadorFoster? = null
    private var motor: MotorFoster? = null
    private var filtro: GravesAutomix? = null
    // Medida de volumen de la canción que suena, para el volumen parejo. Se toma la entrada tal cual,
    // antes del ecualizador y del balance: así no depende de tus ajustes.
    @Volatile private var medir = false
    @Volatile private var medidor: MedidorSonoridad? = null

    /** Entrega lo medido hasta ahora y empieza de cero ([seguir] = medir lo que viene). */
    fun tomarMedida(seguir: Boolean): MedidorSonoridad? {
        medir = false
        val m = medidor
        medidor = null
        medir = seguir
        return m
    }

    override fun onFlush() {
        // Saltar o cambiar de pista nunca arrastra las muestras de la pista anterior.
        origen = Any()
        escritos = 0L
        comparador = if (inputAudioFormat.sampleRate > 0) ComparadorFoster(inputAudioFormat.sampleRate) else null
        motor = if (inputAudioFormat.sampleRate > 0) MotorFoster(inputAudioFormat.sampleRate) else null
        filtro = if (inputAudioFormat.sampleRate > 0) GravesAutomix(inputAudioFormat.sampleRate) else null
    }

    override fun onReset() {
        comparador = null
        filtro = null
        motor = null
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return if (inputAudioFormat.channelCount == 1)
            AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, inputAudioFormat.encoding)
        else inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // Media3 consulta la salida antes de entregar el primer bloque. Si no hay muestras,
        // replaceOutputBuffer(0) puede devolver el propio EMPTY_BUFFER de entrada.
        if (!inputBuffer.hasRemaining()) return
        if (medir) {
            val m = medidor?.takeIf { it.fs == inputAudioFormat.sampleRate }
                ?: MedidorSonoridad(inputAudioFormat.sampleRate).also { medidor = it }
            val paso = if (inputAudioFormat.channelCount == 1) 2 else 4
            var k = inputBuffer.position()
            while (k + paso <= inputBuffer.limit()) {
                val l = inputBuffer.getShort(k) / 32768f
                m.agregar(l, if (paso == 2) l else inputBuffer.getShort(k + 2) / 32768f)
                k += paso
            }
        }
        val b = valor
        val izq = if (b > 0f) 1f - b else 1f
        val der = if (b < 0f) 1f + b else 1f
        val mono = inputAudioFormat.channelCount == 1
        val salida = replaceOutputBuffer(inputBuffer.remaining() * if (mono) 2 else 1)
        val objetivo = recorte
        val graves = filtro?.takeIf { objetivo > 0f || it.activo }
        val ajuste = curva
        val dsp = motor?.also { it.ajustar(ajuste) }?.takeIf { it.activo }
        val modo = if (foster) EscuchaEstudio.actual else EscuchaEstudio.NORMAL
        val ab = comparador?.takeIf { it.configurar(modo, ajuste.previo, ajuste) }
        if (!mono && graves == null && b == 0f && dsp == null && ab == null) {
            salida.put(inputBuffer)
        } else {
            val bytes = if (mono) 2 else 4
            while (inputBuffer.remaining() >= bytes) {
                graves?.avanzar(objetivo)
                val l = inputBuffer.short
                val r = if (mono) l else inputBuffer.short
                val li = (graves?.procesar(l, 0) ?: l).toFloat()
                val rd = (graves?.procesar(r, 1) ?: r).toFloat()
                if (dsp == null && ab == null) {
                    salida.putShort((li * izq).toInt().toShort())
                    salida.putShort((rd * der).toInt().toShort())
                } else {
                    dsp?.procesar(li, rd)
                    val fi = (dsp?.izquierda ?: li) * izq
                    val fd = (dsp?.derecha ?: rd) * der
                    ab?.procesar(li, rd, fi, fd)
                    salida.putShort((ab?.izquierda ?: fi).roundToInt().coerceIn(-32768, 32767).toShort())
                    salida.putShort((ab?.derecha ?: fd).roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
            while (inputBuffer.hasRemaining()) salida.put(inputBuffer.get())
        }
        salida.flip()
        escritos += salida.remaining() / 4
        EspectroFoster.captura?.recibir(origen, salida, inputAudioFormat.sampleRate, canal, reloj, escritos)
    }
}
