package dev.moros.onix.data

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.YoutubeDLResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.io.IOException

/**
 * El ÚNICO lugar de Foster que habla con yt-dlp (librería youtubedl-android). El descargador, la radio de
 * YouTube Music, el streaming y "seguir con parecidas" pasan por aquí. Si algún día yt-dlp deja de servir y
 * hay que cambiarlo por otra cosa, se cambia este archivo y lo demás casi no se toca.
 */
object YtDlp {
    private const val UN_DIA = 24 * 60 * 60 * 1000L
    private val candado = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile private var iniciado = false
    /** Por qué falló la preparación, para mostrarlo en vez de un error genérico. */
    @Volatile var errorAlIniciar: String? = null
        private set

    /** Prepara yt-dlp y ffmpeg (la primera vez tarda unos segundos: descomprime Python). */
    suspend fun iniciar(context: Context): Boolean = candado.withLock {
        if (iniciado) return@withLock true
        withContext(Dispatchers.IO) {
            runCatching {
                YoutubeDL.getInstance().init(context.applicationContext)
                FFmpeg.getInstance().init(context.applicationContext)
                iniciado = true
                errorAlIniciar = null
            }.onFailure { e ->
                android.util.Log.e("Foster", "No se pudo preparar yt-dlp", e)
                // La causa más profunda suele ser la que dice qué pasó de verdad.
                var causa: Throwable = e
                while (causa.cause != null && causa.cause !== causa) causa = causa.cause!!
                errorAlIniciar = "${causa.javaClass.simpleName}: ${causa.message.orEmpty()}".take(160)
            }.isSuccess
        }
    }

    /** Lo mismo, para hilos que no son corrutina (como el de carga del reproductor). */
    fun iniciarYa(context: Context): Boolean = iniciado || runBlocking { iniciar(context) }

    // ── Actualizar sin riesgo ──
    // 1) UNA sola actualización a la vez: si fallan 5 descargas juntas, la primera actualiza y las demás esperan y
    //    usan esa versión (cada quien recuerda la [generacion] que tenía cuando falló).
    // 2) Antes de actualizar se guarda una COPIA de la versión que funciona. Si la nueva no arranca, o falla 2 veces
    //    seguidas en lo que la vieja sí podía, se regresa sola a la copia y no se vuelve a actualizar en 24 h.

    private val turnoActualizar = Any()
    /** Sube cada vez que se instala una versión nueva (o se regresa a la copia). */
    @Volatile var generacion = 0L
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("ytdlp", Context.MODE_PRIVATE)

    /** Dónde deja la librería a yt-dlp (youtubedl-android: noBackupFilesDir/youtubedl-android/yt-dlp). */
    private fun carpeta(c: Context) = File(File(c.noBackupFilesDir, "youtubedl-android"), "yt-dlp")
    private fun copia(c: Context) = File(c.noBackupFilesDir, "ytdlp-respaldo")

    /** yt-dlp se rompe cada que YouTube cambia algo: se actualiza solo, como mucho una vez al día. */
    fun actualizarSiHaceFalta(context: Context) {
        val vieja = context.getSharedPreferences("descargador", Context.MODE_PRIVATE).getLong("ytdlp_actualizado", 0L)
        if (System.currentTimeMillis() - maxOf(prefs(context).getLong("actualizado", 0L), vieja) < UN_DIA) return
        actualizarCon(context, generacion, porFallo = false)
    }

    /**
     * Se actualiza YA porque algo falló. [vista] = la [generacion] que tenía quien falló: si otro ya actualizó desde
     * entonces, no se vuelve a bajar nada (true: reintenta con la nueva). Como mucho una vez cada 2 h.
     * true = hay una versión distinta a la que falló (vale la pena reintentar).
     */
    fun actualizarPorFallo(context: Context, vista: Long = generacion): Boolean = actualizarCon(context, vista, porFallo = true)

    private fun actualizarCon(context: Context, vista: Long, porFallo: Boolean): Boolean = synchronized(turnoActualizar) {
        if (generacion != vista) return true
        val pr = prefs(context)
        val ahora = System.currentTimeMillis()
        if (ahora < pr.getLong("bloqueado_hasta", 0L)) return false
        if (porFallo && ahora - pr.getLong("forzado", 0L) < 2 * 60 * 60 * 1000L) return false
        if (porFallo) pr.edit().putLong("forzado", ahora).apply()
        return actualizarSinTurno(context)
    }

    /** Copia → actualiza → prueba (dentro de [turnoActualizar]). true = quedó una versión nueva que arranca. */
    private fun actualizarSinTurno(context: Context): Boolean {
        if (!Servicio.YOUTUBE.activo) return false
        val pr = prefs(context)
        val ahora = System.currentTimeMillis()
        val antes = runCatching { YoutubeDL.getInstance().version(context.applicationContext) }.getOrNull()
        guardarCopia(context)
        val r = runCatching { YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext) }
            .onFailure { android.util.Log.e("Foster", "No se pudo actualizar yt-dlp", it) }.getOrNull()
        pr.edit().putLong("actualizado", ahora).apply()
        if (r?.toString()?.contains("DONE", ignoreCase = true) != true) return false
        // ¿La nueva arranca? Si no, de vuelta a la copia.
        if (!responde()) {
            regresar(context, "La versión nueva no arrancó")
            return false
        }
        android.util.Log.i("Foster", "yt-dlp: $antes → nueva versión")
        pr.edit().putBoolean("probando", true).putInt("fallos_nueva", 0).apply()
        generacion++
        return true
    }

    private fun responde(): Boolean = runCatching {
        val req = YoutubeDLRequest(emptyList<String>()).apply { addOption("--version") }
        YoutubeDL.getInstance().execute(req).out.isNotBlank()
    }.getOrDefault(false)

    private fun guardarCopia(c: Context) {
        val origen = carpeta(c)
        if (!origen.isDirectory) return
        runCatching {
            val destino = copia(c)
            destino.deleteRecursively()
            origen.copyRecursively(destino, overwrite = true)
            val lib = c.getSharedPreferences("youtubedl-android", Context.MODE_PRIVATE)
            prefs(c).edit()
                .putString("copia_version", lib.getString("dlpVersion", null))
                .putString("copia_nombre", lib.getString("dlpVersionName", null))
                .apply()
        }.onFailure { android.util.Log.w("Foster", "No se pudo respaldar yt-dlp", it) }
    }

    /** Regresa a la copia guardada (la última que funcionó) y no actualiza en 24 h. */
    private fun regresar(c: Context, porque: String) {
        val respaldo = copia(c)
        if (!respaldo.isDirectory) return
        runCatching {
            val destino = carpeta(c)
            destino.deleteRecursively()
            respaldo.copyRecursively(destino, overwrite = true)
            val pr = prefs(c)
            c.getSharedPreferences("youtubedl-android", Context.MODE_PRIVATE).edit()
                .putString("dlpVersion", pr.getString("copia_version", null))
                .putString("dlpVersionName", pr.getString("copia_nombre", null))
                .apply()
            pr.edit().putBoolean("probando", false).putLong("bloqueado_hasta", System.currentTimeMillis() + UN_DIA)
                .putString("regreso", porque).putLong("regreso_cuando", System.currentTimeMillis()).apply()
            generacion++
            android.util.Log.w("Foster", "yt-dlp regresó a la versión anterior: $porque")
        }.onFailure { android.util.Log.e("Foster", "No se pudo regresar yt-dlp", it) }
    }

    /** Lo que se muestra en "Estado de las fuentes" si yt-dlp tuvo que regresar a la versión anterior. */
    fun ultimoRegreso(c: Context): Pair<String, Long>? {
        val pr = prefs(c)
        val cuando = pr.getLong("regreso_cuando", 0L).takeIf { it > 0 } ?: return null
        return pr.getString("regreso", "").orEmpty() to cuando
    }

    /**
     * Anota cómo le fue a yt-dlp. Mientras se prueba una versión recién instalada, 2 fallos seguidos que NO son
     * culpa del video (privado, no existe, sin internet) = se regresa a la anterior.
     */
    private fun anotar(c: Context, bien: Boolean, error: String = "") {
        val pr = prefs(c)
        if (!pr.getBoolean("probando", false)) return
        if (bien) {
            pr.edit().putBoolean("probando", false).apply()
            return
        }
        if (culpaDelVideo(error) || BloqueoYt.esBloqueo(error)) return
        val n = pr.getInt("fallos_nueva", 0) + 1
        pr.edit().putInt("fallos_nueva", n).apply()
        if (n >= 2) synchronized(turnoActualizar) { regresar(c, "La versión nueva falló: ${explicar(error)}") }
    }

    private fun culpaDelVideo(m: String) = listOf(
        "Private video", "Video unavailable", "not live", "does not exist", "Unable to resolve host",
        "Failed to resolve", "Network is unreachable", "subscriber", "This video is",
    ).any { m.contains(it, ignoreCase = true) }

    /**
     * Corre [bloque] con yt-dlp: si falla, se actualiza (una sola vez entre todos los que fallan a la vez) y se
     * reintenta. [alActualizar] avisa a la pantalla ("Actualizando yt-dlp…"). Anota cómo le fue a la versión nueva y a
     * la fuente yt-dlp en la [tarea]. Lanza la excepción si al final no se pudo.
     */
    fun <T> conReintento(
        context: Context,
        tarea: EstadoFuentes.Tarea,
        /** false = quien llama anota a la fuente (p. ej. [Enlaces], que además prueba el link). */
        marcar: Boolean = true,
        /** false = lo cancelaron: no se actualiza ni se reintenta. */
        seguir: () -> Boolean = { true },
        alActualizar: () -> Unit = {},
        bloque: () -> T,
    ): T {
        val vista = generacion
        fun fallo(e: Exception) {
            ultimoError = explicar(e.message)
            anotar(context, false, e.message.orEmpty())
            if (marcar && !culpaDelVideo(e.message.orEmpty())) EstadoFuentes.mal(EstadoFuentes.Fuente.YTDLP, tarea, ultimoError)
        }
        fun listo() {
            anotar(context, true)
            if (marcar) EstadoFuentes.bien(EstadoFuentes.Fuente.YTDLP, tarea)
        }
        return try {
            bloque().also { listo() }
        } catch (e: Exception) {
            if (!seguir()) throw e
            // "Confirma que no eres un bot" es un bloqueo de YouTube a la conexión: actualizar no sirve (y es una petición más).
            val delVideo = culpaDelVideo(e.message.orEmpty()) || BloqueoYt.esBloqueo(e.message)
            if (!delVideo) alActualizar()
            if (delVideo || !actualizarPorFallo(context, vista) || !seguir()) {
                fallo(e)
                throw e
            }
            // Con la versión nueva (o la que otro acaba de instalar), una vez más.
            anotar(context, false, e.message.orEmpty())
            try {
                bloque().also { listo() }
            } catch (e2: Exception) {
                fallo(e2)
                throw e2
            }
        }
    }

    /** Actualiza ya (botón del descargador), también con copia y regreso. Devuelve un texto para mostrar. */
    suspend fun actualizar(context: Context): String {
        if (!iniciar(context)) return "No se pudo preparar yt-dlp"
        return withContext(Dispatchers.IO) {
            val antes = runCatching { YoutubeDL.getInstance().version(context.applicationContext) }.getOrNull()
            val cambio = synchronized(turnoActualizar) {
                prefs(context).edit().remove("bloqueado_hasta").apply()
                actualizarSinTurno(context)
            }
            val despues = runCatching { YoutubeDL.getInstance().version(context.applicationContext) }.getOrNull()
            when {
                cambio && antes != despues -> "yt-dlp actualizado"
                cambio || antes == despues -> "Ya tienes la última versión"
                else -> "No se pudo actualizar: revisa tu conexión"
            }
        }
    }

    suspend fun version(context: Context): String? {
        if (!iniciar(context)) return null
        return withContext(Dispatchers.IO) {
            // La librería solo sabe la versión después de actualizar; si no, se le pregunta a yt-dlp.
            runCatching { YoutubeDL.getInstance().version(context.applicationContext) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: runCatching {
                    val req = YoutubeDLRequest(emptyList<String>()).apply { addOption("--version") }
                    YoutubeDL.getInstance().execute(req).out.trim().lineSequence().firstOrNull()
                }.getOrNull()
        }
    }

    // ── Prioridades ──
    // Lo que TOCASTE (escuchar, buscar, abrir una playlist) corre de inmediato. Lo de FONDO (recomendaciones, playlists
    // de Explorar, fotos de artistas) va por [deFondo]: de uno en uno (dos en un celular fuerte), espera a que no haya
    // nada tuyo corriendo y deja una pausa entre consulta y consulta. Así internet no compite con lo que estás haciendo.
    private val primerPlano = java.util.concurrent.atomic.AtomicInteger(0)
    private val fondo by lazy { Semaphore(Rendimiento.consultasALaVez()) }

    suspend fun <T> deFondo(trabajo: suspend () -> T): T = fondo.withPermit {
        while (primerPlano.get() > 0) delay(400)
        try {
            withContext(ContadorYt.marcaFondo.asContextElement(true)) { trabajo() }
        } finally {
            delay(if (Rendimiento.ligero) 2_000 else 700)
        }
    }

    /**
     * Pide información sin descargar nada (`-J`) y devuelve el JSON. Bloquea: llamar fuera del hilo principal.
     * [opciones]: pares opción → valor (valor null = opción sola). Si falla lanza [IOException].
     */
    fun leerJson(context: Context, url: String, vararg opciones: Pair<String, String?>): JsonObject {
        Servicio.YOUTUBE.exigir()
        if (!iniciarYa(context)) throw IOException("No se pudo preparar yt-dlp")
        actualizarSiHaceFalta(context)
        val req = YoutubeDLRequest(url).apply {
            addOption("-J")
            addOption("--no-warnings")
            opciones.forEach { (k, v) -> if (v == null) addOption(k) else addOption(k, v) }
        }
        // Fuera de [deFondo] = algo que pediste tú: lo de fondo espera a que termine.
        val esDeFondo = ContadorYt.esDeFondo()
        if (!esDeFondo) primerPlano.incrementAndGet()
        ContadorYt.anotar(ContadorYt.Tipo.YTDLP, "yt-dlp")
        val out = try {
            conReintento(context, EstadoFuentes.Tarea.DATOS) { YoutubeDL.getInstance().execute(req).out }
        } catch (e: Exception) {
            throw IOException("yt-dlp falló con $url", e)
        } finally {
            if (!esDeFondo) primerPlano.decrementAndGet()
        }
        val inicio = out.indexOf('{')
        if (inicio < 0) throw IOException("yt-dlp no devolvió nada")
        return json.parseToJsonElement(out.substring(inicio)).jsonObject
    }

    @Volatile var ultimoError: String = ""
        private set

    /**
     * Los links de una canción o video sin bajarlo (`-J`): el último respaldo de la cadena de [Enlaces]. Tarda unos
     * segundos (arranca Python). Si falla, se actualiza yt-dlp en ese momento y se intenta otra vez. null = no se pudo.
     */
    fun fuentes(context: Context, id: String, tarea: EstadoFuentes.Tarea): FuentesYt? {
        if (!Servicio.YOUTUBE.activo) return null
        if (!iniciarYa(context)) return null
        actualizarSiHaceFalta(context)
        fun intento(): FuentesYt? {
            val req = YoutubeDLRequest("https://www.youtube.com/watch?v=$id").apply {
                addOption("-J")
                addOption("--no-playlist")
                addOption("--no-warnings")
            }
            ContadorYt.anotar(ContadorYt.Tipo.YTDLP, "yt-dlp")
            val out = YoutubeDL.getInstance().execute(req).out
            val inicio = out.indexOf('{')
            if (inicio < 0) return null
            return leerFormatos(json.parseToJsonElement(out.substring(inicio)) as? JsonObject ?: return null)
        }
        return runCatching { conReintento(context, tarea, marcar = false) { intento() ?: throw IOException("yt-dlp no dio formatos") } }.getOrNull()
    }

    private fun leerFormatos(j: JsonObject): FuentesYt? {
        fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
        fun JsonObject.n(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
        val formatos = (j["formats"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.filter { it.s("url") != null }
        val directos = formatos.filter { it.s("protocol")?.startsWith("http") == true }
        val sinAudio = { f: JsonObject -> f.s("acodec") == "none" }
        val sinVideo = { f: JsonObject -> f.s("vcodec") == "none" }
        val videos = directos.filter { sinAudio(it) && !sinVideo(it) && it.n("height") != null }
            .filterNot { it.s("vcodec").orEmpty().startsWith("av01") }
            .map { OpcionVideo(it.n("height")!!.toInt(), it.n("fps")?.toInt() ?: 30, it.s("url")!!, it.s("ext") == "mp4" && it.s("vcodec").orEmpty().startsWith("avc1")) }
        val audios = directos.filter { sinVideo(it) && !sinAudio(it) }
            .sortedWith(compareByDescending<JsonObject> { it.s("ext") == "m4a" }.thenByDescending { it.n("abr") ?: 0.0 })
            .mapNotNull { it.s("url") }
        val cab = ((formatos.firstOrNull()?.get("http_headers")) as? JsonObject)
            ?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }?.toMap().orEmpty()
        if (videos.isEmpty() && audios.isEmpty()) return null
        return FuentesYt(videos, audios, ((j.n("duration") ?: 0.0) * 1000).toLong(), cab)
    }

    /** Traduce los errores comunes de yt-dlp a algo entendible. */
    fun explicar(mensaje: String?): String {
        val m = mensaje.orEmpty()
        return when {
            m.contains("Unable to resolve host", true) || m.contains("Failed to resolve", true) ||
                m.contains("Network is unreachable", true) -> "Sin conexión a internet"
            m.contains("Private video", true) -> "El video es privado"
            m.contains("Video unavailable", true) -> "El video no está disponible"
            m.contains("Sign in to confirm", true) -> "YouTube pidió iniciar sesión"
            m.contains("HTTP Error 403", true) || m.contains("nsig", true) || m.contains("Signature", true) ->
                "YouTube cambió algo: se reintentará con yt-dlp actualizado"
            else -> m.lineSequence().lastOrNull { it.contains("ERROR", true) }?.substringAfter("ERROR:")?.trim()?.take(120)
                ?: m.lineSequence().lastOrNull { it.isNotBlank() }?.take(120) ?: "No respondió"
        }
    }

    /** Descarga de verdad (la usa el descargador), con progreso. [id] sirve para cancelarla. */
    fun ejecutar(request: YoutubeDLRequest, id: String, progreso: (Float, Long, String) -> Unit): YoutubeDLResponse {
        Servicio.YOUTUBE.exigir()
        ContadorYt.anotar(ContadorYt.Tipo.DESCARGA, "descarga")
        return YoutubeDL.getInstance().execute(request, id) { p, eta, linea -> progreso(p, eta, linea) }
    }

    fun cancelar(id: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
    }
}
