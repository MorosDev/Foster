package dev.moros.onix.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import dev.moros.onix.data.Ecualizador
import dev.moros.onix.data.Remotas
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
 * Volumen parejo: cada canción se acerca al objetivo elegido sin cambiar la medida guardada.
 *
 * De dónde sale la medida de cada canción:
 * - Tus archivos: se decodifican completos en segundo plano (la que suena y las 2 siguientes).
 * - Internet: YouTube manda la sonoridad junto con el link; si la fuente no la trae, se mide mientras
 *   suena y se aplica la próxima vez.
 * Solo una descarga verificada puede reutilizar la medida de otra pista.
 */
internal object VolumenParejo {
    private const val REFERENCIA_YOUTUBE = -14f
    /** Subir más de esto en canciones muy bajitas pasaría el limitador de Android y se oiría apretado. */
    private const val MAX_SUBIR = 3f
    private const val MAX_BAJAR = 12f

    private val json = Json { ignoreUnknownKeys = true }
    private val medidas = ConcurrentHashMap<String, Float>()
    private val origenes = ConcurrentHashMap<String, String>()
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
    private var lectura: Job? = null
    private val trabajos = mutableMapOf<String, Job>()
    /**
     * Archivos que no se pudieron medir (muy largos o dañados). Cada pausa y cada cambio de cola vuelve a pedir la
     * medida: sin recordarlos, un set de dos horas se decodificaba desde cero una y otra vez. Se olvidan al cerrar la app;
     * mientras, se miden al sonar.
     */
    private val sinMedida: MutableSet<String> = ConcurrentHashMap.newKeySet()

    val activo: Boolean get() = Ecualizador.ajustes.value.volumenParejo

    @Synchronized
    fun iniciar(context: Context) {
        if (archivo != null) return
        val f = File(context.applicationContext.filesDir, "sonoridad.json")
        archivo = f
        lectura = scope.launch {
            runCatching {
                if (f.exists()) {
                    val previas = json.decodeFromString(MapSerializer(String.serializer(), Float.serializer()), f.readText())
                    previas.forEach { (id, valor) -> medidas.putIfAbsent(id, valor) }
                }
                val vinculos = File(f.parentFile, "origenesSonoridad.json")
                if (vinculos.exists()) {
                    json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), vinculos.readText())
                        .forEach { (id, origen) -> origenes.putIfAbsent(id, origen) }
                }
            }
            _version.value++
        }
    }

    fun vincular(context: Context, local: Long, yt: String) {
        iniciar(context)
        origenes[local.toString()] = "yt:$yt"
        _version.value++
        guardarLuego()
    }

    /** La misma canción en su otra forma: el archivo de una de internet, o la de internet de la que salió un archivo. */
    fun otrasCopias(context: Context, id: Long): List<Long> { iniciar(context); return otrasCopias(id, origenes) }

    // Las claves antiguas "t:" se conservan en disco, pero no identifican una grabación.
    fun lufs(mediaId: String): Float? = buscarMedida(mediaId, medidas, origenes)

    fun conocida(mediaId: String) = lufs(mediaId) != null

    fun gananciaDb(mediaId: String): Float {
        if (!activo) return 0f
        val l = lufs(mediaId) ?: return 0f
        return correccion(l, Ecualizador.ajustes.value.objetivoLufs)
    }

    fun correccion(lufs: Float, objetivo: Int) =
        (objetivo.coerceIn(-20, -12) - lufs).coerceIn(-MAX_BAJAR, MAX_SUBIR)

    fun anotar(mediaId: String, lufs: Double) {
        if (!lufs.isFinite() || lufs < -60 || lufs > 6) return
        val v = (lufs * 10).toInt() / 10f
        medidas[mediaId] = v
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
        val l = perceptual ?: relativa?.let { it + REFERENCIA_YOUTUBE } ?: return
        anotar(id, l)
    }

    @Synchronized
    private fun guardarLuego() {
        guardado?.cancel()
        guardado = scope.launch {
            delay(3_000)
            lectura?.join()
            val f = archivo ?: return@launch
            runCatching {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(json.encodeToString(MapSerializer(String.serializer(), Float.serializer()), HashMap(medidas)))
                tmp.renameTo(f)
                val vinculos = File(f.parentFile, "origenesSonoridad.json")
                val copia = File(f.parentFile, vinculos.name + ".tmp")
                copia.writeText(json.encodeToString(MapSerializer(String.serializer(), String.serializer()), HashMap(origenes)))
                copia.renameTo(vinculos)
            }
        }
    }

    /** Solo se conserva el trabajo que aún corresponde a la cola actual. */
    fun medirArchivos(context: Context, lista: List<Pair<String, Uri>>) {
        val app = context.applicationContext
        val actuales = if (activo) lista.filterNot { conocida(it.first) || it.first in sinMedida }.toMap() else emptyMap()
        synchronized(trabajos) {
            for (id in trabajos.keys - actuales.keys) trabajos.remove(id)?.cancel()
            for ((id, uri) in actuales) {
                if (id in trabajos) continue
                val tarea = scope.launch(hilo, start = kotlinx.coroutines.CoroutineStart.LAZY) {
                    try {
                        lectura?.join()
                        if (!conocida(id)) {
                            val medida = medirArchivo(app, uri)
                            coroutineContext.ensureActive()
                            if (medida == null) sinMedida += id else if (activo) anotar(id, medida)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Un archivo inaccesible no debe bloquear los siguientes.
                        sinMedida += id
                    }
                }
                trabajos[id] = tarea
                tarea.invokeOnCompletion { synchronized(trabajos) { trabajos.remove(id, tarea) } }
                tarea.start()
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
            var frecuencia = 0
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
                    // No guardar una lectura parcial con ponderación de otra frecuencia.
                    if (frecuencia != 0 && frecuencia != fs) return null
                    frecuencia = fs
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

internal fun otrasCopias(id: Long, origenes: Map<String, String>): List<Long> {
    fun deInternet(origen: String) = origen.takeIf { it.startsWith("yt:") }?.let { Remotas.idDe(it.removePrefix("yt:")) }
    val internet = if (id < 0) id else origenes[id.toString()]?.let(::deInternet) ?: return emptyList()
    return (origenes.filterValues { deInternet(it) == internet }.keys.mapNotNull { it.toLongOrNull() } + internet) - id
}

internal fun buscarMedida(id: String, medidas: Map<String, Float>, origenes: Map<String, String>): Float? =
    medidas[id] ?: origenes[id]?.let { medidas[it] }
