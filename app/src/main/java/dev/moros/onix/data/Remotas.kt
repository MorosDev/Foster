package dev.moros.onix.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Una canción de internet guardada en una playlist: solo la referencia (no hay archivo).
 * Con internet suena; sin internet se brinca.
 */
@Serializable
data class CancionGuardada(
    val ytId: String,
    val titulo: String,
    @Serializable(with = NombreDeArtista::class) val artista: String,
    /** Segundos. */
    val duracion: Int = 0,
    val portada: String? = null,
) {
    val id: Long get() = Remotas.idDe(ytId)
    fun comoRecomendacion() = Recomendacion("yt:$ytId", titulo, ArtistasPerdidos.completar(ytId, artista), duracion, portada, null, ytId)
}

/**
 * Canciones de internet que se escuchan sin descargar, en el reproductor normal.
 *
 * Una canción remota es un [Song] con ID NEGATIVO (no existe en MediaStore) y uri "onixyt://<id de YouTube>".
 * El link real del audio se pide a yt-dlp justo cuando el reproductor va a cargarla
 * ([enlace], desde el servicio), así que en una cola o playlist la siguiente se prepara sola mientras suena
 * la actual. En la cola va con mediaId "yt:<id>": como no es número, no entra al registro de escuchas
 * ni a la cola guardada.
 */
object Remotas {
    const val PREFIJO = "yt:"
    const val ESQUEMA = "onixyt"

    /** Los links de YouTube caducan en ~6 h: se reutilizan 4 h. */
    private const val VIGENCIA = 4 * 60 * 60 * 1000L

    class Enlace(
        val url: String, val cabeceras: Map<String, String>, val duracionMs: Long, val cuando: Long, val vence: Long = 0L,
        /** De qué fuente salió (solo en memoria; para culparla si YouTube lo rechaza al sonar). */
        var fuente: EstadoFuentes.Fuente? = null,
        /** En qué red se sacó (los links de YouTube van amarrados a la IP: en otra red dan 403). */
        var red: Long? = null,
    ) {
        /** El link de YouTube dice cuándo caduca (`expire`); sin ese dato, [VIGENCIA] desde que se sacó. */
        fun vigente(): Boolean = if (vence > 0) System.currentTimeMillis() < vence else System.currentTimeMillis() - cuando < VIGENCIA
    }

    private fun redActual(context: Context): Long? = runCatching {
        context.getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork?.networkHandle
    }.getOrNull()

    /** Sirve aquí y ahora: no ha caducado y se sacó en esta misma red (tras cambiar de red da 403). */
    private fun Enlace.sirve(context: Context): Boolean = vigente() && (red == null || red == redActual(context))

    /** Hasta cuándo sirve un link de YouTube: su `expire` menos 20 min de margen, sin pasar de 6 h (0 = no se sabe). */
    private fun venceDe(url: String): Long = runCatching {
        val exp = android.net.Uri.parse(url).getQueryParameter("expire")?.toLong() ?: return 0L
        (exp * 1000L - 20 * 60_000L).coerceAtMost(System.currentTimeMillis() + 6 * 60 * 60_000L)
    }.getOrDefault(0L)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val enlaces = ConcurrentHashMap<String, Enlace>()

    /**
     * Los links vigentes también se guardan en disco: si Android cierra Foster, al volver no se le piden otra vez a
     * YouTube (menos pedidos = menos riesgo de que bloquee la conexión). Solo los que dicen cuándo vencen.
     */
    @Serializable
    private class EnlaceGuardado(val u: String, val c: Map<String, String> = emptyMap(), val d: Long = 0, val t: Long = 0, val v: Long = 0, val r: Long? = null)

    @Volatile private var cargados = false

    private fun archivo(context: Context) = java.io.File(context.applicationContext.cacheDir, "enlaces-yt.json")

    private fun cargar(context: Context) {
        if (cargados) return
        synchronized(this) {
            if (cargados) return
            cargados = true
            runCatching {
                json.decodeFromString<Map<String, EnlaceGuardado>>(archivo(context).readText()).forEach { (id, g) ->
                    val e = Enlace(g.u, g.c, g.d, g.t, g.v, red = g.r)
                    if (!esSoundCloud(id) && !FuentesRetiradas.contiene(g.u) && e.sirve(context)) enlaces.putIfAbsent(id, e)
                }
            }
        }
    }

    private fun guardar(context: Context) {
        runCatching {
            val vigentes = enlaces.filter { (_, e) -> e.vence > 0 && e.vigente() }
                .mapValues { (_, e) -> EnlaceGuardado(e.url, e.cabeceras, e.duracionMs, e.cuando, e.vence, e.red) }
            synchronized(this) { archivo(context).writeText(json.encodeToString(vigentes)) }
        }
    }
    /** ID negativo → la recomendación de donde salió (con su ytId ya resuelto). */
    private val porId = ConcurrentHashMap<Long, Recomendacion>()
    /** Un candado por canción, para no pedir el mismo link dos veces a la vez. */
    private val candados = ConcurrentHashMap<String, Any>()
    /** Cuándo falló por última vez cada canción. */
    private val fallos = ConcurrentHashMap<String, Long>()
    /** Por qué falló cada una la última vez (para "Últimas pausas"). */
    private val motivos = ConcurrentHashMap<String, String>()
    /** Qué tipo de fallo fue y lo técnico de cada fuente (para el aviso con su guía). */
    private val causas = ConcurrentHashMap<String, CausaFallo>()
    private val detalles = ConcurrentHashMap<String, String>()
    fun causa(ytId: String): CausaFallo? = causas[ytId]
    fun detalle(ytId: String): String? = detalles[ytId] ?: motivos[ytId]

    // Reconocer referencias antiguas sin borrar la pista de sus listas.
    fun esSoundCloud(id: String?): Boolean = id?.startsWith("sc_") == true

    fun idDe(ytId: String): Long = -((ytId.hashCode().toLong() and 0x7fffffffL) + 1)

    fun recomendacion(song: Song): Recomendacion? = if (song.id < 0) porId[song.id] else null

    fun mediaIdDe(song: Song): String = recomendacion(song)?.ytId?.let { PREFIJO + it } ?: Radios.mediaIdDe(song) ?: song.id.toString()

    fun uriDe(ytId: String): Uri = Uri.parse("$ESQUEMA://$ytId")

    /** La canción (sin preparar) de una recomendación que ya trae ID de YouTube. */
    fun registrar(suya: Recomendacion): Song {
        val ytId = requireNotNull(suya.ytId)
        val rec = if (suya.artista.isBlank()) suya.copy(artista = ArtistasPerdidos.completar(ytId, "")) else suya
        porId[idDe(ytId)] = if (esSoundCloud(ytId)) rec.copy(portada = null) else rec
        return Song(
            id = idDe(ytId),
            uri = uriDe(ytId),
            title = rec.titulo,
            artist = rec.artista,
            album = "",
            durationMs = enlaces[ytId]?.duracionMs?.takeIf { it > 0 } ?: (rec.duracion * 1000L),
        )
    }

    fun registrar(g: CancionGuardada): Song = registrar(g.comoRecomendacion())

    /** Para guardar en una playlist. */
    fun guardada(song: Song): CancionGuardada? = recomendacion(song)?.let { r ->
        r.ytId?.let { CancionGuardada(it, r.titulo, r.artista, (song.durationMs / 1000).toInt(), r.portada) }
    }

    /** La canción de un mediaId "yt:…" (para reconstruirla desde la cola). */
    fun cancion(mediaId: String): Song? {
        if (!mediaId.startsWith(PREFIJO)) return null
        val rec = porId[idDe(mediaId.removePrefix(PREFIJO))] ?: return null
        return registrar(rec)
    }

    /** Portada de una canción remota (por su uri "onixyt://…"), para [Artwork]. */
    fun portadaDe(uri: Uri): String? =
        if (uri.scheme == ESQUEMA) uri.host?.let { porId[idDe(it)]?.portada } else null


    /**
     * El link directo del audio (bloquea unos segundos la primera vez; luego sale de memoria 4 h).
     * Lo llama el reproductor en su propio hilo al cargar la canción. Sin internet lanza [IOException]
     * y el reproductor la brinca.
     */
    /** Fuentes cuyo link YouTube rechazó al SONAR esta canción: el reintento empieza por otra. */
    private val rechazadas = ConcurrentHashMap<String, MutableSet<EstadoFuentes.Fuente>>()

    /**
     * El reproductor recibió un error HTTP (403…) al bajar el audio: el link "respondió" al probarlo pero no sirve
     * para sonar. En el siguiente intento se prioriza otra fuente.
     */
    fun rechazadoAlSonar(context: Context, ytId: String) {
        // El link se tira SIEMPRE (también el guardado en disco): antes, si no se sabía su fuente (link cargado del
        // archivo), se quedaba y el reintento volvía a usarlo.
        val e = enlaces.remove(ytId) ?: return
        guardar(context)
        val f = e.fuente ?: return
        // Si se sacó en otra red, el 403 es por la IP, no culpa de la fuente.
        if (e.red != null && e.red != redActual(context)) return
        rechazadas.getOrPut(ytId) { ConcurrentHashMap.newKeySet() }.add(f)
        EstadoFuentes.mal(f, EstadoFuentes.Tarea.ESCUCHAR, "YouTube rechazó el link al sonar")
    }

    fun permitirReintento(ytId: String) {
        fallos.remove(ytId)
        enlaces.remove(ytId)
        causas.remove(ytId)
    }

    fun enlace(context: Context, ytId: String, anotarFallo: Boolean = true): Enlace {
        if (esSoundCloud(ytId)) {
            causas[ytId] = CausaFallo.FUENTE_RETIRADA
            throw IOException("Esta pista de SoundCloud ya no está disponible en Foster.")
        }
        if (!Servicio.YOUTUBE.activo) {
            causas[ytId] = CausaFallo.SERVICIO_APAGADO
            throw ServicioApagado(Servicio.YOUTUBE)
        }
        cargar(context)
        enlaces[ytId]?.takeIf { it.sirve(context) }?.let { return it }
        // Sin internet, o si acaba de fallar: se rinde al instante para que el reproductor la brinque rápido.
        if (!hayInternet(context)) { causas[ytId] = CausaFallo.SIN_RED; throw IOException("Sin internet") }
        fallos[ytId]?.let { if (System.currentTimeMillis() - it < 30_000) throw IOException(motivos[ytId] ?: "Falló hace poco") }
        // Lo de fondo (colchón, adelantar la siguiente) no insiste mientras YouTube bloquea esta conexión.
        if (!anotarFallo && BloqueoYt.activo(context)) throw IOException("YouTube bloqueó la conexión")
        // Al pasar canciones rápido, la que toca ahora puede ir a medio sacar de fondo y detenida por el freno: hay que esperarla, pero sin freno.
        if (anotarFallo) esperadas += ytId
        try {
            return ContadorYt.mientrasNoUrja({ ytId in esperadas }) { sacarEnlace(context, ytId, anotarFallo) }
        } finally {
            if (anotarFallo) esperadas -= ytId
        }
    }

    /** Las que está esperando el reproductor en este momento. */
    private val esperadas: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private fun sacarEnlace(context: Context, ytId: String, anotarFallo: Boolean): Enlace {
        synchronized(candados.getOrPut(ytId) { Any() }) {
            enlaces[ytId]?.takeIf { it.sirve(context) }?.let { return it }
            causas.remove(ytId)
            // La cadena de respaldos (cliente propio → NewPipe → yt-dlp), empezando por la que funcionó la última vez.
            val ahora = System.currentTimeMillis()
            val duracionConocida = porId[idDe(ytId)]?.duracion?.times(1000L) ?: 0L
            val evitar = rechazadas[ytId].orEmpty().toSet()
            val e = Enlaces.conseguir(context, ytId, EstadoFuentes.Tarea.ESCUCHAR, deFondo = !anotarFallo, evitar = evitar) { f ->
                f.audios.take(2).firstOrNull { Enlaces.responde(it, f.cabeceras) }?.let { url ->
                    Enlace(url, f.cabeceras, f.duracionMs.takeIf { it > 0 } ?: duracionConocida, ahora, venceDe(url))
                }
            }
            if (e != null) {
                e.fuente = Enlaces.ultima?.first
                e.red = redActual(context)
                enlaces[ytId] = e
                guardar(context)
                return e
            }
            if (anotarFallo) fallos[ytId] = System.currentTimeMillis()
            android.util.Log.e("Foster", "No se pudo sacar el audio de $ytId")
            val m = "Ninguna fuente dio el audio" + (if (BloqueoYt.activo(context)) " (YouTube bloqueó la conexión)" else "")
            motivos[ytId] = m
            val porQue = Enlaces.porQue[ytId]
            causas[ytId] = when {
                porQue?.bloqueo == true || BloqueoYt.activo(context) -> CausaFallo.BLOQUEO
                porQue?.delVideo == true -> CausaFallo.NO_DISPONIBLE
                else -> CausaFallo.SIN_FUENTE
            }
            porQue?.detalle?.takeIf { it.isNotBlank() }?.let { detalles[ytId] = it } ?: detalles.remove(ytId)
            throw IOException(m)
        }
    }

    /**
     * Deja lista una recomendación para sonar ya: si no trae ID (Deezer) la busca en YouTube Music,
     * y saca el link de una vez (así el círculo de carga cubre la espera y al darle play suena al instante).
     */
    suspend fun preparar(context: Context, recomendacion: Recomendacion): Result<Song> = withContext(Dispatchers.IO) {
        runCatching {
            val song = sinPreparar(context, recomendacion).getOrThrow()
            enlace(context, recomendacion(song)!!.ytId!!)
            registrar(recomendacion(song)!!)
        }.onFailure { android.util.Log.e("Foster", "No se pudo preparar el streaming", it) }
    }

    /** Como [preparar] pero sin sacar el link (para guardar en una playlist: es más rápido). */
    suspend fun sinPreparar(context: Context, recomendacion: Recomendacion): Result<Song> = withContext(Dispatchers.IO) {
        runCatching {
            val ytId = recomendacion.ytId
                ?: YouTubeMusica.buscarId(context, "${recomendacion.artista} ${recomendacion.titulo}")
                ?: error("No la encontré en internet")
            registrar(recomendacion.copy(ytId = ytId))
        }
    }
}

/** ¿Es una canción de internet (sin descargar)? */
val Song.esRemota: Boolean get() = id < 0
