package dev.moros.onix.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import dev.moros.onix.data.Ecualizador
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.normalTexto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * Volumen parejo: cada canción se acerca a [OBJETIVO] LUFS para que no haya brincos de volumen entre
 * una y otra. Es la misma referencia que usa YouTube, así que una canción de internet suena igual
 * que su copia descargada.
 *
 * De dónde sale la medida de cada canción:
 * - Tus archivos: se decodifican completos en segundo plano (la que suena y las 2 siguientes).
 * - Internet: YouTube manda la sonoridad junto con el link; si la fuente no la trae, se mide mientras
 *   suena y se aplica la próxima vez.
 * Se guarda por id y por título + artista principal, para que la copia bajada use la medida de la de internet.
 */
internal object VolumenParejo {
    const val OBJETIVO = -14f
    /** Subir más de esto en canciones muy bajitas pasaría el limitador de Android y se oiría apretado. */
    private const val MAX_SUBIR = 3f
    private const val MAX_BAJAR = 12f

    private val json = Json { ignoreUnknownKeys = true }
    private val medidas = ConcurrentHashMap<String, Float>()
    private val claveDeId = ConcurrentHashMap<String, String>()
    private val _version = MutableStateFlow(0)
    /** Sube cada vez que llega una medida nueva. */
    val version: StateFlow<Int> = _version
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    // Un hilo propio con prioridad baja: medir nunca debe quitarle tiempo a lo que suena.
    private val hilo = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }, "Foster-sonoridad")
    }.asCoroutineDispatcher()
    private var archivo: File? = null
    private var guardado: Job? = null
    private val pendientes = ArrayDeque<Pair<String, Uri>>()
    private val midiendo = mutableSetOf<String>()
    private var trabajo: Job? = null

    val activo: Boolean get() = Ecualizador.ajustes.value.volumenParejo

    fun iniciar(context: Context) {
        if (archivo != null) return
        val f = File(context.applicationContext.filesDir, "sonoridad.json")
        archivo = f
        scope.launch {
            runCatching {
                if (f.exists()) medidas.putAll(json.decodeFromString(MapSerializer(String.serializer(), Float.serializer()), f.readText()))
            }
            _version.value++
        }
    }

    fun clave(titulo: String?, artista: String?): String? {
        if (titulo.isNullOrBlank()) return null
        return "t:" + normalTexto(titulo) + "|" + normalTexto(artistaPrincipal(artista.orEmpty()))
    }

    /** El servicio avisa qué título tiene cada id para poder buscar por los dos lados. */
    fun recordar(mediaId: String, clave: String?) {
        if (clave != null) claveDeId[mediaId] = clave
    }

    fun lufs(mediaId: String, clave: String? = claveDeId[mediaId]): Float? =
        medidas[mediaId] ?: clave?.let { medidas[it] }

    fun conocida(mediaId: String) = lufs(mediaId) != null

    /** dB a sumar a la canción; 0 si está apagado o aún no se sabe. */
    fun gananciaDb(mediaId: String, clave: String? = claveDeId[mediaId]): Float {
        if (!activo) return 0f
        val l = lufs(mediaId, clave) ?: return 0f
        return (OBJETIVO - l).coerceIn(-MAX_BAJAR, MAX_SUBIR)
    }

    fun anotar(mediaId: String, lufs: Double) {
        if (!lufs.isFinite() || lufs < -60 || lufs > 6) return
        val v = (lufs * 10).toInt() / 10f
        medidas[mediaId] = v
        claveDeId[mediaId]?.let { medidas[it] = v }
        _version.value++
        guardarLuego()
    }

    /**
     * YouTube da `perceptualLoudnessDb` (sonoridad absoluta, ~LUFS) o `loudnessDb` (cuánto se pasa de su
     * referencia de −14). Si ya medimos la canción de verdad no se toca: la medida propia es más exacta.
     */
    fun anotarYoutube(ytId: String, perceptual: Double?, relativa: Double?) {
        val id = "yt:$ytId"
        if (medidas.containsKey(id)) return
        val l = perceptual ?: relativa?.let { it + OBJETIVO } ?: return
        anotar(id, l)
    }

    private fun guardarLuego() {
        guardado?.cancel()
        guardado = scope.launch {
            delay(3_000)
            val f = archivo ?: return@launch
            runCatching {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(json.encodeToString(MapSerializer(String.serializer(), Float.serializer()), HashMap(medidas)))
                tmp.renameTo(f)
            }
        }
    }

    /** Pide medir tus archivos que aún no tienen medida. Uno a la vez y sin prisa. */
    fun medirArchivos(context: Context, lista: List<Pair<String, Uri>>) {
        if (!activo) return
        val app = context.applicationContext
        synchronized(pendientes) {
            for ((id, uri) in lista) {
                if (conocida(id) || id in midiendo || pendientes.any { it.first == id }) continue
                pendientes.addLast(id to uri)
            }
            if (trabajo?.isActive == true || pendientes.isEmpty()) return
            trabajo = scope.launch(hilo) {
                while (true) {
                    val (id, uri) = synchronized(pendientes) {
                        pendientes.removeFirstOrNull()?.also { midiendo += it.first }
                    } ?: break
                    try {
                        if (!conocida(id)) medirArchivo(app, uri)?.let { anotar(id, it) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                    } finally {
                        synchronized(pendientes) { midiendo -= id }
                    }
                }
            }
        }
    }

    /** Decodifica el archivo completo. Con el celular ocupado tarda unos segundos por canción. */
    internal suspend fun medirArchivo(context: Context, uri: Uri): Double? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val vence = SystemClock.elapsedRealtime() + 90_000
        try {
            extractor.setDataSource(context, uri, null)
            val pista = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val formato = extractor.getTrackFormat(pista)
            val mime = formato.getString(MediaFormat.KEY_MIME) ?: return null
            extractor.selectTrack(pista)
            val c = MediaCodec.createDecoderByType(mime).also { codec = it }
            c.configure(formato, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var salidaPcm: MediaFormat? = null
            var medidor: MedidorSonoridad? = null
            var entradaLista = false
            while (SystemClock.elapsedRealtime() < vence) {
                coroutineContext.ensureActive()
                if (!entradaLista) {
                    val i = c.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val buffer = c.getInputBuffer(i) ?: return null
                        val n = extractor.readSampleData(buffer, 0)
                        if (n < 0) {
                            c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            entradaLista = true
                        } else {
                            c.queueInputBuffer(i, 0, n, extractor.sampleTime.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) salidaPcm = c.outputFormat
                if (o < 0) continue
                if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    val f = salidaPcm ?: c.outputFormat
                    val fs = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    val canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    val cod = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        else AudioFormat.ENCODING_PCM_16BIT
                    val bytes = when (cod) {
                        AudioFormat.ENCODING_PCM_8BIT -> 1
                        AudioFormat.ENCODING_PCM_16BIT -> 2
                        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
                        AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
                        else -> return null
                    }
                    if (fs <= 0 || canales <= 0) return null
                    val m = medidor ?: MedidorSonoridad(fs).also { medidor = it }
                    val pcm = c.getOutputBuffer(o) ?: return null
                    pcm.position(info.offset)
                    pcm.limit(info.offset + info.size)
                    pcm.order(ByteOrder.nativeOrder())
                    val marcos = info.size / (canales * bytes)
                    repeat(marcos) {
                        val l = AnalisisColaAutomix.amplitudPcm(pcm, cod)
                        val r = if (canales > 1) AnalisisColaAutomix.amplitudPcm(pcm, cod) else l
                        // Canales de más (5.1) no se suman: Android los mezcla a estéreo al sonar.
                        repeat(canales - 2) { AnalisisColaAutomix.amplitudPcm(pcm, cod) }
                        m.agregar(l, r)
                    }
                }
                c.releaseOutputBuffer(o, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return medidor?.lufs()
            }
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
