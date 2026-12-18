package dev.moros.onix.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

/** Síntesis opcional con una voz española instalada. Sin ella, se conserva el texto. */
object VozRolo {
    private const val AGACHADA = 0.28f
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val principal = Handler(Looper.getMainLooper())
    private val pedidas = ConcurrentHashMap<String, Deferred<File?>>()
    private val listas = ConcurrentHashMap<String, File>()
    private var reproductor: MediaPlayer? = null

    /** 1 = música normal; [AGACHADA] mientras habla Rolo. */
    @Volatile var agache = 1f
        private set
    /** El servicio lo pone para volver a aplicar el volumen cuando cambia [agache]. */
    @Volatile internal var alCambiar: (() -> Unit)? = null
    @Volatile private var app: Context? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("rolo_ia", Context.MODE_PRIVATE)
    /** Conserva la preferencia de voz de versiones anteriores. */
    fun activa(c: Context): Boolean = prefs(c).getBoolean("voz", false)
    fun activar(c: Context, si: Boolean) {
        prefs(c).edit().putBoolean("voz", si).apply()
        if (!si) {
            parar()
            liberar()
        }
    }

    fun preparar(c: Context, texto: String) {
        val a = c.applicationContext
        app = a
        if (texto.isBlank() || !activa(a)) return
        if (pedidas.size > 24) pedidas.keys.filter { pedidas[it]?.isCompleted == true }
            .take(pedidas.size - 12).forEach { pedidas.remove(it); listas.remove(it)?.delete() }
        pedidas.getOrPut(texto) {
            scope.async(Dispatchers.IO) {
                if (!activa(a)) return@async null
                runCatching { delCelular(a, texto) }.getOrNull()?.also { listas[texto] = it }
            }
        }
    }

    // ── La voz del celular (TextToSpeech) ──
    private var tts: kotlinx.coroutines.Deferred<android.speech.tts.TextToSpeech?>? = null
    private val pendientesTts = ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<Boolean>>()

    private suspend fun motor(c: Context): android.speech.tts.TextToSpeech? {
        val d = synchronized(this) {
            tts ?: scope.async {
                val listo = kotlinx.coroutines.CompletableDeferred<Boolean>()
                val t = android.speech.tts.TextToSpeech(c) { estado -> listo.complete(estado == android.speech.tts.TextToSpeech.SUCCESS) }
                if (withTimeoutOrNull(5_000L) { listo.await() } != true) {
                    runCatching { t.shutdown() }
                    return@async null
                }
                // setLanguage puede escoger una voz de red. Seleccionar explícitamente una instalada.
                val instalada = runCatching {
                    val voz = t.voices.orEmpty().filter {
                        it.locale.language == "es" && !it.isNetworkConnectionRequired &&
                            android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
                    }.sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.country == "MX" }
                        .thenByDescending { it.quality }).firstOrNull()
                    voz != null && t.setVoice(voz) == android.speech.tts.TextToSpeech.SUCCESS &&
                        t.voice?.name == voz.name && t.voice?.isNetworkConnectionRequired == false
                }.getOrDefault(false)
                if (!instalada) {
                    runCatching { t.shutdown() }
                    return@async null
                }
                t.setSpeechRate(1.05f)
                t.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { id?.let { pendientesTts.remove(it)?.complete(true) } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) { id?.let { pendientesTts.remove(it)?.complete(false) } }
                    override fun onError(id: String?, code: Int) { id?.let { pendientesTts.remove(it)?.complete(false) } }
                })
                t
            }.also { tts = it }
        }
        val t = d.await()
        if (t == null) synchronized(this) { if (tts === d) tts = null }
        return t
    }

    /** Los ficheros de voces remotas de versiones anteriores nunca se reutilizan. */
    private suspend fun delCelular(c: Context, texto: String): File? {
        val t = motor(c) ?: return null
        if (!activa(c) || t.voice?.isNetworkConnectionRequired != false) return null
        val dir = File(c.cacheDir, "rolo-local").apply { mkdirs() }
        val archivo = File.createTempFile("voz-", ".wav", dir)
        val id = archivo.name
        val hecho = kotlinx.coroutines.CompletableDeferred<Boolean>()
        pendientesTts[id] = hecho
        var listo = false
        try {
            if (t.synthesizeToFile(texto, android.os.Bundle(), archivo, id) != android.speech.tts.TextToSpeech.SUCCESS) return null
            listo = withTimeoutOrNull(6_000L) { hecho.await() } == true && archivo.length() > 44 && activa(c)
            return archivo.takeIf { listo }
        } finally {
            pendientesTts.remove(id)
            if (!listo) archivo.delete()
        }
    }

    fun liberar() {
        pedidas.clear()
        listas.values.forEach { it.delete() }
        listas.clear()
        pendientesTts.values.forEach { it.complete(false) }
        pendientesTts.clear()
        val previo = synchronized(this) { tts.also { tts = null } }
        scope.launch {
            val motor = runCatching { previo?.await() }.getOrNull()
            runCatching { motor?.stop() }
            runCatching { motor?.shutdown() }
        }
    }

    fun lista(texto: String): Boolean {
        return pedida(texto) && listas[texto]?.isFile == true
    }

    /**
     * Baja la música YA (antes de que empiece), porque Rolo va a hablar encima: así no entra la canción a todo volumen y
     * luego se agacha. Si en 4 s no empezó a hablar (callado, falló), se sube sola.
     */
    fun agacharYa() {
        principal.post {
            animacion?.let { principal.removeCallbacks(it) }
            animacion = null
            agache = AGACHADA
            alCambiar?.invoke()
            principal.postDelayed({ if (reproductor == null && agache < 1f) subir() }, 4_000L)
        }
    }

    /** ¿Se pidió la voz de [texto]? (si no, ni esperarla). */
    fun pedida(texto: String): Boolean = app?.let { activa(it) } == true && pedidas.containsKey(texto)

    /** La voz de [texto] si llega en [ms] (null = no se pidió, no salió o tardó). */
    suspend fun esperar(texto: String, ms: Long): File? {
        val d = pedidas[texto] ?: return null
        return withTimeoutOrNull(ms) { d.await() }?.takeIf { it.exists() }
    }

    /** Duración del audio (ms): por el encabezado del WAV y, si no se entiende, preguntándole a Android. */
    fun duracion(f: File): Long = duracionWav(f).takeIf { it > 0 } ?: runCatching {
        val m = android.media.MediaMetadataRetriever()
        try {
            m.setDataSource(f.absolutePath)
            m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally { runCatching { m.release() } }
    }.getOrDefault(0L)

    private fun duracionWav(f: File): Long = runCatching {
        RandomAccessFile(f, "r").use { r ->
            val b = ByteArray(44)
            r.readFully(b)
            fun u32(o: Int) = (b[o].toLong() and 0xFF) or ((b[o + 1].toLong() and 0xFF) shl 8) or
                ((b[o + 2].toLong() and 0xFF) shl 16) or ((b[o + 3].toLong() and 0xFF) shl 24)
            val porSegundo = u32(28)
            // Solo si es un WAV de verdad con el "data" donde debe (si no, que lo mida Android).
            if (porSegundo <= 0 || String(b, 0, 4) != "RIFF" || String(b, 36, 4) != "data") 0L else (f.length() - 44) * 1000 / porSegundo
        }
    }.getOrDefault(0L)

    private var alAcabar: (() -> Unit)? = null

    /**
     * Dice [f]. La música la quita quien llama (CabinaDj.pausarParaHablar) y [acabo] la regresa: se llama UNA vez al
     * terminar, al fallar o al callarlo. Si ya estaba hablando, corta lo de antes (y lo de antes sigue su [acabo]).
     */
    fun tocar(f: File, alEmpezar: (() -> Unit)? = null, acabo: (() -> Unit)? = null) {
        val c = app
        if (c == null || !activa(c)) { alEmpezar?.let { principal.post(it) }; acabo?.let { principal.post(it) }; return }
        principal.post {
            // Lo de antes se corta SIN regresar la música: la nueva voz la regresa al acabar.
            alAcabar = null
            soltar()
            alAcabar = acabo
            val mp = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                    )
                    setDataSource(f.absolutePath)
                    setOnCompletionListener { if (reproductor === it) { soltar(); subir() } }
                    setOnErrorListener { p, _, _ -> if (reproductor === p) { soltar(); subir() }; true }
                    prepare()
                }
            }.getOrNull() ?: run { alEmpezar?.invoke(); soltar(); return@post }
            reproductor = mp
            // Un respiro después de que se quita la música; el texto arranca junto con la voz.
            principal.postDelayed({
                if (reproductor !== mp) return@postDelayed
                alEmpezar?.invoke()
                runCatching { mp.start() }.onFailure { soltar(); subir() }
            }, 200L)
        }
    }

    /** Calla la voz (callar, brincar, apagar) y sube la música. */
    fun parar() {
        principal.post {
            if (reproductor == null && agache == 1f) return@post
            soltar()
            subir()
        }
    }

    private fun soltar() {
        reproductor?.let { runCatching { it.stop() }; runCatching { it.release() } }
        reproductor = null
        alAcabar?.let { a -> alAcabar = null; a() }
    }

    private fun subir() = mover(1f, 700L)

    private var animacion: Runnable? = null

    /** Lleva [agache] a [a] en [ms] (pasos de 40 ms), avisándole al servicio en cada paso. */
    private fun mover(a: Float, ms: Long) {
        animacion?.let { principal.removeCallbacks(it) }
        val desde = agache
        val inicio = System.currentTimeMillis()
        val paso = object : Runnable {
            override fun run() {
                val x = ((System.currentTimeMillis() - inicio).toFloat() / ms).coerceIn(0f, 1f)
                val suave = x * x * (3 - 2 * x)
                agache = desde + (a - desde) * suave
                alCambiar?.invoke()
                if (x < 1f) principal.postDelayed(this, 40L) else animacion = null
            }
        }
        animacion = paso
        principal.post(paso)
    }
}
