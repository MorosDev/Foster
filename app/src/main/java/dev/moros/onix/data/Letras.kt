package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.os.SystemClock
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Letras (v2). Primero LRCLIB (lrclib.net: gratis, sin clave, letras SINCRONIZADAS línea por línea); si no la tiene,
 * la letra de YouTube Music (InnerTube, casi siempre sin sincronizar). Solo se manda título, artista, álbum y duración.
 * Si se habilita el guardado, lo encontrado se guarda en `filesDir/letras/` (no se vuelve a pedir); lo que no se encontró se recuerda en memoria
 * mientras la app esté abierta.
 */
object Letras {
    @Serializable data class Marca(val ms: Long, val fin: Int)
    @Serializable data class Linea(val ms: Long, val texto: String, val marcas: List<Marca> = emptyList())

    sealed interface Letra {
        data class Sincronizada(val lineas: List<Linea>) : Letra
        data class Simple(val texto: String) : Letra
        data object Instrumental : Letra
        /** Se buscó y no está en ningún lado. */
        data object NoHay : Letra
        /** No se pudo buscar (sin red o falló LRCLIB): no se recuerda, se vuelve a buscar con [reintentar] o al volver la red. */
        data object NoSePudo : Letra
    }

    private val _intento = MutableStateFlow(0)
    /** Sube con [reintentar]: las pantallas de la letra lo usan como clave para volver a buscar. */
    val intento: StateFlow<Int> = _intento.asStateFlow()
    fun reintentar() { _intento.value++ }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val memoria = ConcurrentHashMap<String, Letra>()
    private val solicitudes = Mutex()
    private val disco = Any()
    @Volatile private var generacion = 0L
    private var proxima = 0L
    private var bloqueadaHasta = 0L
    private fun prefs(c: Context) = c.getSharedPreferences("letras", Context.MODE_PRIVATE)
    fun guardarLocal(c: Context) = prefs(c).getBoolean("guardar", true)
    fun permitirGuardado(c: Context, si: Boolean) {
        prefs(c).edit().putBoolean("guardar", si).apply()
    }
    private fun carpeta(c: Context) = File(c.filesDir, "letras")
    suspend fun espacio(c: Context) = withContext(Dispatchers.IO) {
        synchronized(disco) { carpeta(c).listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L }
    }
    suspend fun borrar(c: Context) = withContext(Dispatchers.IO) {
        synchronized(disco) {
            generacion++
            memoria.clear()
            val dir = carpeta(c)
            if (!dir.exists()) true else dir.listFiles()?.map { it.delete() }?.all { it } == true
        }
    }

    private fun claveDe(song: Song) = normalTexto(song.title) + "|" + normalTexto(artistaPrincipal(song.artist))
    private fun archivo(context: Context, clave: String) = File(carpeta(context), "${clave.hashCode()}.txt")

    /** Lo que ya se sabe, al instante (para no mostrar "cargando" si ya se pidió). */
    fun enMemoria(song: Song): Letra? = memoria[claveDe(song)]

    /**
     * Solo si hay letra CON tiempos (la guardada o la de LRCLIB): Automix la usa para saber cuándo cantan. No busca en
     * YouTube Music, que solo da texto, para no gastar pedidos.
     */
    suspend fun conTiempos(context: Context, song: Song): List<Linea>? = withContext(Dispatchers.IO) {
        val clave = claveDe(song)
        val turno = generacion
        val destino = archivo(context, clave)
        fun lineas(l: Letra) = (l as? Letra.Sincronizada)?.lineas
        (memoria[clave] ?: synchronized(disco) { runCatching { leerGuardada(destino.readText()) }.getOrNull() })
            ?.takeUnless { it == Letra.NoSePudo }?.let { return@withContext lineas(it) }
        if (!hayInternet(context)) return@withContext null
        solicitudes.withLock {
            memoria[clave]?.let { return@withLock lineas(it) }
            val l = try {
                deLrclib(song) { turno == generacion }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } as? Letra.Sincronizada ?: return@withLock null
            synchronized(disco) {
                if (turno == generacion) {
                    memoria[clave] = l
                    if (guardarLocal(context)) runCatching { escribir(destino, l) }
                }
            }
            l.lineas
        }
    }

    /** La que ya está en el celular, si trae tiempos. No sale a internet. Lee disco: llamarla fuera del hilo de la pantalla. */
    fun guardada(context: Context, song: Song): List<Linea>? {
        val clave = claveDe(song)
        return ((memoria[clave] ?: synchronized(disco) { runCatching { leerGuardada(archivo(context, clave).readText()) }.getOrNull() }) as? Letra.Sincronizada)?.lineas
    }

    suspend fun de(context: Context, song: Song, actualizar: Boolean = false): Letra = withContext(Dispatchers.IO) {
        val clave = claveDe(song)
        val turno = generacion
        val destino = archivo(context, clave)
        if (!actualizar) {
            memoria[clave]?.let { return@withContext it }
            val guardada = synchronized(disco) {
                runCatching { leerGuardada(destino.readText()) }.getOrNull()?.takeUnless { it == Letra.NoHay }
                    ?.also { if (turno == generacion) memoria[clave] = it }
            }
            if (guardada != null) return@withContext guardada
        }
        if (!hayInternet(context)) return@withContext Letra.NoSePudo
        solicitudes.withLock {
            if (!actualizar) memoria[clave]?.let { return@withLock it }
            fun permitido() = turno == generacion
            if (!permitido()) return@withLock Letra.NoSePudo
            var fallo = false
            val lr = try {
                deLrclib(song, ::permitido)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                fallo = true
                null
            }
            currentCoroutineContext().ensureActive()
            if (!permitido()) return@withLock Letra.NoSePudo
            val encontrada = lr ?: Remotas.recomendacion(song)?.ytId?.takeUnless { Remotas.esSoundCloud(it) }
                ?.let { id -> InnerTube.letra(id)?.let { Letra.Simple(it) } }
                ?: if (permitido()) InnerTube.buscar(artistaPrincipal(song.artist) + " " + song.title, InnerTube.SOLO_CANCIONES, 1)
                    ?.firstOrNull()?.ytId?.takeIf { permitido() }?.let { id -> InnerTube.letra(id)?.let { Letra.Simple(it) } } else null
            currentCoroutineContext().ensureActive()
            if (encontrada == null) {
                if (!actualizar && !fallo && permitido()) memoria[clave] = Letra.NoHay
                return@withLock if (fallo) Letra.NoSePudo else Letra.NoHay
            }
            // Un borrado o un cambio de preferencias invalida las respuestas anteriores.
            synchronized(disco) {
                if (!permitido()) return@withLock Letra.NoSePudo
                memoria[clave] = encontrada
                if (guardarLocal(context)) {
                    runCatching { escribir(destino, encontrada) }
                }
            }
            if (actualizar) reintentar()
            encontrada
        }
    }

    internal fun escribir(destino: File, letra: Letra) {
        val dir = requireNotNull(destino.parentFile)
        dir.mkdirs()
        val nuevo = File.createTempFile("letra", ".tmp", dir)
        try {
            nuevo.writeText(guardar(letra))
            Files.move(nuevo.toPath(), destino.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            nuevo.delete()
        }
    }

    // ── LRCLIB ──

    private suspend fun pedir(url: String, permitido: () -> Boolean): JsonElement? {
        delay((proxima - SystemClock.elapsedRealtime()).coerceAtLeast(0))
        check(permitido() && SystemClock.elapsedRealtime() >= bloqueadaHasta)
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", agenteOnix)
        return try {
            when (val code = c.responseCode) {
                200 -> c.inputStream.use { json.parseToJsonElement(it.readBytes().toString(Charsets.UTF_8)) }
                404 -> null // "No la tengo": es una respuesta, no una falla.
                429, 503 -> {
                    val espera = esperaServicio(c.getHeaderField("Retry-After"), System.currentTimeMillis(),
                        if (code == 429) 60_000L else 5_000L)
                    bloqueadaHasta = SystemClock.elapsedRealtime() + espera
                    throw java.io.IOException("LRCLIB ocupado")
                }
                else -> throw java.io.IOException("LRCLIB respondió $code")
            }
        } finally {
            proxima = SystemClock.elapsedRealtime() + 350L
            c.disconnect()
        }
    }

    private fun q(t: String) = URLEncoder.encode(t, "UTF-8")
    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private suspend fun deLrclib(song: Song, permitido: () -> Boolean): Letra? {
        val titulo = song.title
        val artista = artistaPrincipal(song.artist)
        val segundos = song.durationMs / 1000
        // 1) Exacta (con duración ±2 s, como pide LRCLIB).
        val exacta = pedir(
            "https://lrclib.net/api/get?track_name=${q(titulo)}&artist_name=${q(artista)}" +
                (if (song.album.isNotBlank() && !song.esRemota) "&album_name=${q(song.album)}" else "") +
                (if (segundos in 1L..3600L) "&duration=$segundos" else ""),
            permitido,
        ) as? JsonObject
        aLetra(exacta)?.let { return it }
        // 2) Búsqueda: la de duración más parecida, prefiriendo las sincronizadas.
        val lista = (pedir("https://lrclib.net/api/search?track_name=${q(titulo)}&artist_name=${q(artista)}", permitido) as? JsonArray)
            ?.mapNotNull { it as? JsonObject }.orEmpty()
        val mejor = lista.sortedWith(
            compareBy<JsonObject> { if (it.str("syncedLyrics") != null) 0 else 1 }
                .thenBy { o -> ((o["duration"] as? JsonPrimitive)?.doubleOrNull ?: 0.0).let { kotlin.math.abs(it - segundos) } },
        ).firstOrNull { o ->
            segundos == 0L || ((o["duration"] as? JsonPrimitive)?.doubleOrNull ?: segundos.toDouble()).let { kotlin.math.abs(it - segundos) <= 5 }
        }
        return aLetra(mejor)
    }

    private fun aLetra(o: JsonObject?): Letra? {
        o ?: return null
        if ((o["instrumental"] as? JsonPrimitive)?.booleanOrNull == true) return Letra.Instrumental
        o.str("syncedLyrics")?.let { lrc -> lineasDe(lrc).takeIf { it.isNotEmpty() }?.let { return Letra.Sincronizada(MarcasLetra.agregar(it, o.str("lyricsfile"))) } }
        return o.str("plainLyrics")?.let { Letra.Simple(it.trim()) }
    }

    private val MARCA = Regex("\\[(\\d+):(\\d+(?:\\.\\d+)?)]")

    /** "[01:23.45] texto" → líneas con su momento (una línea puede traer varias marcas). */
    private fun lineasDe(lrc: String): List<Linea> =
        lrc.lines().flatMap { l ->
            val marcas = MARCA.findAll(l).toList()
            val texto = l.replace(MARCA, "").trim()
            marcas.map { m -> Linea((m.groupValues[1].toLong() * 60_000 + (m.groupValues[2].toDouble() * 1000).toLong()), texto) }
        }.sortedBy { it.ms }

    // ── Guardar en el celular ──

    private fun guardar(l: Letra): String = when (l) {
        is Letra.Sincronizada -> "SYNC2\n" + json.encodeToString(l.lineas)
        is Letra.Simple -> "TXT\n" + l.texto
        Letra.Instrumental -> "INS\n"
        Letra.NoHay, Letra.NoSePudo -> error("Sin letra para guardar")
    }

    internal fun leerGuardada(t: String): Letra = when (t.substringBefore("\n")) {
        "SYNC2" -> Letra.Sincronizada(json.decodeFromString<List<Linea>>(t.substringAfter("\n")))
        "LRC" -> Letra.Sincronizada(lineasDe(t.substringAfter("\n")))
        "TXT" -> Letra.Simple(t.substringAfter("\n"))
        "INS" -> Letra.Instrumental
        else -> Letra.NoHay
    }
}
