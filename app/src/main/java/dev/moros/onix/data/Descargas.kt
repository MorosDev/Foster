package dev.moros.onix.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class EstadoDescarga { EN_COLA, DESCARGANDO, GUARDANDO, LISTA, ERROR, CANCELADA }

/** Un link pedido: puede ser una canción o una playlist/álbum completo. */
data class Descarga(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val titulo: String,
    val playlistId: String?,
    /** Carpeta donde se guarda, como "Download/REAL ☁️/". */
    val destino: String,
    val estado: EstadoDescarga = EstadoDescarga.EN_COLA,
    /** Avance de la canción que se está bajando, de 0 a 1. */
    val progreso: Float = 0f,
    val detalle: String = "En espera",
    val guardadas: Int = 0,
    /** Otro link por si el primero no deja audio (p. ej. búsqueda en YouTube normal si falla la de YouTube Music). */
    val respaldo: String? = null,
    /** Varias descargas pedidas juntas ("las que faltan" de una playlist o mix): se siguen y detienen juntas. */
    val grupo: String? = null,
    /** De dónde salió (clave de la recomendación), para mostrar su progreso en Explorar. */
    val origen: String? = null,
    val destinoPedido: String = destino,
) {
    /** El ID de YouTube si el link es de una sola canción. */
    val ytId: String? get() = Regex("[?&]v=([A-Za-z0-9_-]{6,})").find(url)?.groupValues?.get(1)
    val activa: Boolean get() = estado == EstadoDescarga.EN_COLA || estado == EstadoDescarga.DESCARGANDO || estado == EstadoDescarga.GUARDANDO
}

/** Cómo va un conjunto de descargas (una canción, o "las que faltan" de una playlist): solo mientras hay activas. */
data class Avance(val progreso: Float)

/** El avance de las descargas que cumplen [filtro], o null si ninguna está en curso. */
fun avanceDe(lista: List<Descarga>, filtro: (Descarga) -> Boolean): Avance? {
    val mias = lista.filter(filtro).filter { it.estado != EstadoDescarga.CANCELADA }
    if (mias.none { it.activa }) return null
    val listas = mias.count { it.estado == EstadoDescarga.LISTA || it.estado == EstadoDescarga.ERROR }
    val enCurso = mias.filter { it.estado == EstadoDescarga.DESCARGANDO }.sumOf { it.progreso.toDouble() }.toFloat()
    return Avance(((listas + enCurso) / mias.size).coerceIn(0f, 1f))
}

/** Canciones recién guardadas por una descarga (para meterlas a su playlist). */
data class Guardadas(val playlistId: String?, val ids: List<Long>)

/**
 * Descargador de Foster: yt-dlp + ffmpeg dentro de la app. Baja el audio en m4a con título,
 * artista y portada cuadrada, y lo guarda con MediaStore en la carpeta elegida (sin pedir permisos).
 * Las descargas van una por una, en orden.
 */
object Descargador {
    /** Carpeta cuando no hay playlist vinculada. */
    const val CARPETA_GENERAL = "Download/Foster/"
    /** Donde guardaba antes del cambio de nombre: lo que ya está ahí se queda y tampoco es una playlist. */
    const val CARPETA_GENERAL_VIEJA = "Download/Ónix/"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cola = Channel<String>(Channel.UNLIMITED)
    @Volatile private var trabajando = false

    private val _descargas = MutableStateFlow<List<Descarga>>(emptyList())
    val descargas: StateFlow<List<Descarga>> = _descargas

    private val _guardadas = MutableSharedFlow<Guardadas>(extraBufferCapacity = 32)
    val guardadas: SharedFlow<Guardadas> = _guardadas

    private val extensionesDeAudio = setOf("m4a", "mp3", "opus", "ogg", "webm", "flac", "aac", "wav")
    private val itemDeLista = Regex("""Downloading item (\d+) of (\d+)""")
    private val nombreDeLista = Regex("""Downloading playlist: (.+)""")

    /** Prepara yt-dlp y ffmpeg (ver [YtDlp]). */
    suspend fun iniciar(context: Context): Boolean = YtDlp.iniciar(context)

    private fun cambiar(id: String, f: (Descarga) -> Descarga) {
        var antes: Descarga? = null
        var despues: Descarga? = null
        _descargas.update { lista -> lista.map { if (it.id == id) f(it).also { n -> antes = it; despues = n } else it } }
        // Falló del todo (no "18 de 20"): aviso con su guía.
        val n = despues ?: return
        if (n.estado == EstadoDescarga.ERROR && antes?.estado != EstadoDescarga.ERROR && n.guardadas == 0) {
            Avisos.deDescarga(n.titulo.takeUnless { it.startsWith("http") }.orEmpty(), n.detalle)
        }
    }

    @Synchronized
    fun agregar(
        context: Context,
        url: String,
        playlistId: String?,
        destino: String,
        titulo: String? = null,
        respaldo: String? = null,
        grupo: String? = null,
        origen: String? = null,
    ) {
        if (FuentesRetiradas.contiene(url) || FuentesRetiradas.contiene(respaldo)) return
        val d = Descarga(
            url = url.trim(), titulo = titulo ?: url.trim(), playlistId = playlistId, destino = destino,
            respaldo = respaldo, grupo = grupo, origen = origen,
        )
        // Si ya se está bajando esa misma canción, no se pide dos veces.
        if (d.ytId != null && _descargas.value.any { it.activa && it.ytId == d.ytId }) return
        _descargas.update { it + d }
        cola.trySend(d.id)
        // La notificación mantiene viva la descarga aunque cierres Foster.
        DescargaService.iniciar(context.applicationContext)
        if (!trabajando) {
            trabajando = true
            val app = context.applicationContext
            scope.launch {
                for (id in cola) {
                    val actual = _descargas.value.firstOrNull { it.id == id } ?: continue
                    if (actual.estado == EstadoDescarga.CANCELADA) continue
                    try {
                        procesar(app, actual)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        cambiar(id) { it.copy(estado = EstadoDescarga.ERROR, detalle = explicarError(e.message)) }
                    }
                }
            }
        }
    }

    fun cancelar(id: String) {
        val d = _descargas.value.firstOrNull { it.id == id } ?: return
        if (!d.activa) return
        YtDlp.cancelar(id)
        cambiar(id) { it.copy(estado = EstadoDescarga.CANCELADA, detalle = "Cancelada") }
    }

    /** Detiene todas las de un grupo (las que faltan de una playlist o mix). */
    fun cancelarGrupo(grupo: String) {
        _descargas.value.filter { it.grupo == grupo && it.activa }.forEach { cancelar(it.id) }
    }

    /** Quita de la lista una descarga que ya terminó (al reintentarla, para que no quede la fila vieja con el error). */
    fun quitar(id: String) = _descargas.update { lista -> lista.filterNot { it.id == id && !it.activa } }

    fun limpiarTerminadas() = _descargas.update { lista -> lista.filter { it.activa } }

    suspend fun version(context: Context): String? = YtDlp.version(context)

    internal fun actualizarSiHaceFalta(context: Context) = YtDlp.actualizarSiHaceFalta(context)

    /** La última línea útil de lo que dijo yt-dlp (ERROR primero, si no WARNING). */
    private fun ultimaQueja(texto: String?): String? {
        val lineas = texto.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
        return (lineas.lastOrNull { it.startsWith("ERROR", true) } ?: lineas.lastOrNull { it.startsWith("WARNING", true) })
            ?.substringAfter(":")?.trim()?.take(180)
    }

    /** Actualiza yt-dlp a la última versión estable. Devuelve un texto para mostrar. */
    suspend fun actualizar(context: Context): String = YtDlp.actualizar(context)

    /** ¿El link es de una lista o álbum (y no de una sola canción)? */
    private fun esLista(url: String): Boolean =
        url.contains("playlist?list=") || url.contains("/browse/") || (url.contains("list=") && !url.contains("v="))

    private suspend fun procesar(context: Context, d: Descarga) {
        cambiar(d.id) { it.copy(estado = EstadoDescarga.DESCARGANDO, detalle = "Preparando…") }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            cambiar(d.id) { it.copy(estado = EstadoDescarga.ERROR, detalle = "El descargador necesita Android 10 o más nuevo") }
            return
        }
        if (!iniciar(context)) {
            cambiar(d.id) {
                it.copy(estado = EstadoDescarga.ERROR, detalle = "No se pudo preparar yt-dlp · " + (YtDlp.errorAlIniciar ?: "sin detalle"))
            }
            return
        }
        cambiar(d.id) { it.copy(detalle = "Revisando yt-dlp…") }
        actualizarSiHaceFalta(context)
        cambiar(d.id) { it.copy(detalle = "Buscando…") }
        val dir = File(context.cacheDir, "descargas/${d.id}").apply { deleteRecursively(); mkdirs() }
        val lista = esLista(d.url)
        // El archivo que modifica yt-dlp es temporal. Solo las copias publicadas y legibles
        // pueden sembrar el archivo de exclusiones del siguiente intento.
        val claveLista = UUID.nameUUIDFromBytes(listOf(d.url, d.playlistId.orEmpty(), d.destino).joinToString("\u0000").toByteArray())
        val confirmadas = context.getSharedPreferences("playlist-$claveLista", Context.MODE_PRIVATE)
        val archivoLista = File(dir, "confirmadas.txt")
        val previas = if (lista) confirmadas.all.filter { (_, valor) ->
            valor is String && runCatching {
                context.contentResolver.openInputStream(android.net.Uri.parse(valor))?.use { it.read() != -1 } == true
            }.getOrDefault(false)
        }.keys else emptySet()
        if (lista) archivoLista.writeText(previas.joinToString("\n", postfix = if (previas.isEmpty()) "" else "\n"))
        fun pedido(url: String) = YoutubeDLRequest(url).apply {
            addOption("-f", "bestaudio[ext=m4a]/bestaudio")
            addOption("-x")
            addOption("--audio-format", "m4a")
            addOption("--embed-metadata")
            // Acentos y emojis tal cual (sin esto, algunos títulos salían con "??").
            addOption("--encoding", "utf-8")
            // Título limpio: el nombre de la canción ("track") si YouTube Music lo da, si no el del video.
            addOption("--parse-metadata", "%(track,title)s:%(meta_title)s")
            // Artista limpio: sin el " - Topic" de los canales automáticos de YouTube.
            addOption("--parse-metadata", "%(artist,uploader)s:^(?P<meta_artist>.+?)(?: - Topic)?$")
            // Portada cuadrada: la miniatura de YouTube es rectangular, se recorta al centro.
            addOption("--embed-thumbnail")
            addOption("--convert-thumbnails", "jpg")
            addOption("--ppa", "ThumbnailsConvertor+FFmpeg_o:-c:v mjpeg -vf crop=\"'if(gt(ih,iw),iw,ih)':'if(gt(iw,ih),ih,iw)'\"")
            addOption(if (lista) "--yes-playlist" else "--no-playlist")
            // Una búsqueda trae muchos resultados: solo se baja el primero.
            if (url.startsWith("ytsearch") || url.contains("music.youtube.com/search")) addOption("-I", "1")
            // En listas: si una canción falla (privada, bloqueada…), sigue con las demás.
            if (lista) addOption("--ignore-errors")
            // Playlists por link: yt-dlp anota lo que ya bajó y no lo vuelve a bajar (adiós duplicados).
            if (lista) addOption("--download-archive", archivoLista.absolutePath)
            addOption("--no-mtime")
            addOption("-o", dir.absolutePath + "/%(playlist_index|0)s-%(id)s.%(ext)s")
        }
        var errorYtdlp: String? = null
        // "Canción 3 de 12" se recuerda aparte para que el porcentaje no lo borre.
        var omitidasConfirmadas = 0
        var errorDePista: String? = null
        var totalEsperado: Int? = null
        var itemTexto: String? = null
        var tituloDeLista: String? = null
        fun correr(url: String): String? {
            val respuesta = YtDlp.ejecutar(pedido(url), d.id) { progreso, _, linea ->
                if (linea.contains("has already been recorded in the archive")) omitidasConfirmadas++
                if (linea.trimStart().startsWith("ERROR:", ignoreCase = true)) errorDePista = explicarError(linea)
                itemDeLista.find(linea)?.let {
                    itemTexto = "Canción ${it.groupValues[1]} de ${it.groupValues[2]}"
                    totalEsperado = it.groupValues[2].toIntOrNull()
                }
                nombreDeLista.find(linea)?.let { if (lista) tituloDeLista = it.groupValues[1].trim() }
                cambiar(d.id) { actual ->
                    if (actual.estado == EstadoDescarga.CANCELADA) return@cambiar actual
                    val pct = if (progreso > 0f) "${progreso.toInt()}%" else null
                    actual.copy(
                        titulo = tituloDeLista ?: actual.titulo,
                        progreso = (progreso / 100f).coerceIn(0f, 1f),
                        detalle = listOfNotNull(itemTexto, pct?.let { if (itemTexto == null) "Descargando $it" else it })
                            .joinToString(" · ").ifBlank { actual.detalle },
                    )
                }
            }
            // Sin excepción pero quizá sin bajar nada (en listas se saltan las que fallan): se guarda la queja.
            respuesta.err.orEmpty().lineSequence().lastOrNull { it.trimStart().startsWith("ERROR:", ignoreCase = true) }
                ?.let { errorDePista = explicarError(it) }
            return ultimaQueja(respuesta.err)?.let { explicarError(it) }
        }
        fun cancelada() = _descargas.value.firstOrNull { it.id == d.id }?.estado == EstadoDescarga.CANCELADA
        fun sinAudio() = dir.listFiles()?.none { it.extension.lowercase() in extensionesDeAudio } != false
        // Si yt-dlp falla porque YouTube cambió algo, se actualiza (con copia de la versión que servía) y se reintenta.
        fun conReintento(url: String): String? = YtDlp.conReintento(
            context, EstadoFuentes.Tarea.DESCARGAR,
            seguir = { !cancelada() },
            alActualizar = { cambiar(d.id) { it.copy(detalle = "Actualizando yt-dlp…") } },
        ) { correr(url) }
        try {
            errorYtdlp = try {
                conReintento(d.url)
            } catch (e: Exception) {
                if (d.respaldo == null || cancelada()) throw e
                android.util.Log.w("Foster", "Falló ${d.url}, se prueba el respaldo", e)
                ultimaQueja(e.message)
            }
            if (d.respaldo != null && sinAudio() && !cancelada()) {
                cambiar(d.id) { it.copy(detalle = "Buscando en YouTube…") }
                errorYtdlp = conReintento(d.respaldo)
            }
        } catch (e: Exception) {
            errorYtdlp = ultimaQueja(e.message)?.let { explicarError(it) } ?: explicarError(e.message)
            errorDePista = errorYtdlp
            android.util.Log.e("Foster", "yt-dlp falló", e)
            if (cancelada()) {
                dir.deleteRecursively()
                return
            }
            // En listas, yt-dlp puede fallar en una canción y bajar las demás: se guarda lo que haya.
            if (sinAudio()) {
                val motivo = errorYtdlp ?: "No se pudo descargar"
                cambiar(d.id) { it.copy(estado = EstadoDescarga.ERROR, detalle = motivo) }
                dir.deleteRecursively()
                return
            }
        }

        if (cancelada()) { dir.deleteRecursively(); return }
        cambiar(d.id) { it.copy(estado = EstadoDescarga.GUARDANDO, detalle = "Guardando…", progreso = 1f) }
        val todos = dir.listFiles()?.toList().orEmpty()
        val archivos = todos.filter { it.extension.lowercase() in extensionesDeAudio }.sortedBy { it.name }
        // Playlist o álbum de YouTube sin playlist elegida: va a su propia carpeta con su nombre
        // ("Download/REAL ☁️/") y se crea la playlist vinculada a esa carpeta.
        val nombreLista = tituloDeLista?.replace(Regex("[\\/:*?\"<>|]"), "")?.trim()?.take(80)?.takeIf { it.isNotBlank() }
        val destino = if (lista && d.playlistId == null && nombreLista != null) "Download/$nombreLista/" else d.destino
        val fallos = mutableListOf<String>()
        val entradasPorId = if (archivoLista.exists()) archivoLista.readLines().associateBy { it.substringAfter(' ') } else emptyMap()
        var titulo: String? = null
        val ids = archivos.mapNotNull { archivo ->
            val (uri, fallo) = guardarEnMediaStore(context, archivo, destino)
            if (uri == null) {
                fallos += fallo ?: "No se pudo guardar"
                return@mapNotNull null
            }
            if (titulo == null) titulo = leerTitulo(archivo)
            val entrada = entradasPorId[archivo.nameWithoutExtension.substringAfter('-')]
            if (lista && entrada != null) confirmadas.edit().putString(entrada, uri.toString()).apply()
            ContentUris.parseId(uri).also { id ->
                DescargasOnix.anotar(context, id)
                // El nombre viene de %(id)s de yt-dlp. La URL de respaldo puede ser otra grabación.
                val yt = d.ytId
                if (!lista && yt != null && archivo.nameWithoutExtension.substringAfter('-') == yt) {
                    dev.moros.onix.playback.VolumenParejo.vincular(context, id, yt)
                    Metadatos.heredarPortada(context, internet = Remotas.idDe(yt), archivo = id)
                    runCatching { FondosPropios.heredar(context, internet = Remotas.idDe(yt), archivo = id) }
                    RecorteEnLetra.heredar(context, internet = Remotas.idDe(yt), archivo = id)
                }
            }
        }
        dir.deleteRecursively()
        val yaListas = omitidasConfirmadas + ids.size
        if (yaListas == 0) {
            // Que el error diga qué pasó, para poder arreglarlo.
            val detalle = when {
                archivos.isEmpty() -> "yt-dlp no dejó audio" +
                    (if (todos.isEmpty()) " (carpeta vacía)" else " (dejó: ${todos.joinToString { it.name.substringAfterLast('.') }})") +
                    (errorYtdlp?.let { " · $it" } ?: "")
                else -> "No se pudo guardar: " + (fallos.firstOrNull() ?: "sin detalle")
            }
            cambiar(d.id) { it.copy(estado = EstadoDescarga.ERROR, detalle = detalle.take(220)) }
            return
        }
        // El título que se ve: el de la primera canción (o cuántas fueron, si era lista).
        if (ids.size != 1) titulo = null
        // Si el archivo quedó con "??" (acentos/emojis perdidos al incrustar) y sabemos el nombre bien escrito
        // (las de Explorar/búsqueda llegan como "Título · Artista"), se arregla en Foster con el editor de metadatos.
        if (ids.size == 1 && titulo?.contains("??") == true && " · " in d.titulo && !d.titulo.startsWith("http")) {
            val bueno = d.titulo.substringBeforeLast(" · ").trim()
            val artista = d.titulo.substringAfterLast(" · ").trim()
            if (bueno.isNotEmpty() && "??" !in bueno) {
                Metadatos.guardar(context, ids.first(), Metadatos.de(context, ids.first()).copy(titulo = bueno, artista = artista.ifEmpty { null }))
                titulo = bueno
            }
        }
        val parcial = fallos.isNotEmpty() || (lista && errorDePista != null) || (totalEsperado?.let { yaListas < it } == true)
        cambiar(d.id) {
            it.copy(
                estado = if (parcial) EstadoDescarga.ERROR else EstadoDescarga.LISTA,
                titulo = titulo ?: it.titulo,
                destino = destino,
                guardadas = yaListas,
                detalle = if (lista) {
                    val cuenta = totalEsperado?.takeIf { it >= yaListas }?.let { "$yaListas de $it" } ?: "$yaListas"
                    "$cuenta disponibles" + if (parcial) " · ${fallos.firstOrNull() ?: errorDePista ?: "Faltan canciones"}" else ""
                } else if (ids.size == 1) "Lista · ${nombreDeCarpeta(destino)}" else "${ids.size} canciones · ${nombreDeCarpeta(destino)}",
            )
        }
        if (destino != d.destino && nombreLista != null) {
            val store = PlaylistStore.get(context)
            if (store.playlists.value.none { it.carpeta == destino }) {
                store.crear(Playlist(nombre = nombreLista, carpeta = destino))
            }
        }
        // A su playlist (una vinculada ya las muestra solas por estar en su carpeta).
        d.playlistId?.let { pid ->
            val store = PlaylistStore.get(context)
            val pl = store.playlists.value.firstOrNull { it.id == pid }
            if (pl != null && pl.carpeta != d.destino) store.agregar(pid, ids)
        }
        // Si era una canción de internet que estaba en playlists, ahí se cambia por el archivo nuevo.
        val yt = d.ytId
        if (!lista && yt != null && ids.size == 1) PlaylistStore.get(context).reemplazar(Remotas.idDe(yt), ids.first())
        // Si se bajó la versión de audio de un videoclip, también se cambia el videoclip que estaba en tus playlists.
        val delVideo = d.origen?.takeIf { it.startsWith("yt:") }?.removePrefix("yt:")
        if (!lista && delVideo != null && delVideo != yt && ids.size == 1) PlaylistStore.get(context).reemplazar(Remotas.idDe(delVideo), ids.first())
        // Le diste corazón antes de bajarla: ya en el celular, queda en Favoritos.
        val origen = d.origen
        if (!lista && ids.size == 1 && origen != null && FavoritasAlBajar.quitar(context, origen)) {
            LibraryPrefs(context).setFavorite(ids.first(), true)
        }
        // Era favorita de internet: ahora la favorita es el archivo.
        if (!lista && ids.size == 1 && yt != null && FavoritasRemotas.quitar(context, yt)) {
            LibraryPrefs(context).setFavorite(ids.first(), true)
        }
        _guardadas.tryEmit(Guardadas(d.playlistId, ids))
    }

    private fun leerTitulo(archivo: File): String? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(archivo.absolutePath)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    /**
     * Copia el archivo a la carpeta pública con MediaStore. Se llama por su título
     * ("Bubble Gum.m4a"); si ya existe uno igual, Android le agrega "(1)".
     * Devuelve su ID, o el motivo si no se pudo. Si Download no lo acepta, prueba en Music/Foster.
     */
    private fun guardarEnMediaStore(context: Context, archivo: File, destino: String): Pair<android.net.Uri?, String?> {
        val primero = guardarEn(context, archivo, destino)
        if (primero.first != null || destino == "Music/Foster/") return primero
        val segundo = guardarEn(context, archivo, "Music/Foster/")
        return if (segundo.first != null) segundo else Pair(null, primero.second ?: segundo.second)
    }

    private fun guardarEn(context: Context, archivo: File, destino: String): Pair<android.net.Uri?, String?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Pair(null, "necesita Android 10")
        val titulo = leerTitulo(archivo) ?: archivo.nameWithoutExtension
        val nombre = titulo.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().take(120).ifBlank { "Canción" } + "." + archivo.extension
        val coleccion = if (destino.startsWith(android.os.Environment.DIRECTORY_DOWNLOADS)) {
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val mime = when (archivo.extension.lowercase()) {
            "mp3" -> "audio/mpeg"
            "opus", "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            else -> "audio/mp4"
        }
        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, nombre)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, destino)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = try {
            resolver.insert(coleccion, valores) ?: return Pair(null, "Android no creó el archivo en $destino")
        } catch (e: Exception) {
            android.util.Log.e("Foster", "insert falló en $destino", e)
            return Pair(null, "${e.javaClass.simpleName}: ${e.message}".take(160))
        }
        return try {
            val salida = resolver.openOutputStream(uri) ?: throw java.io.IOException("no se pudo abrir para escribir")
            salida.use { s -> archivo.inputStream().use { it.copyTo(s) } }
            val publicadas = resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            check(publicadas == 1 && resolver.openInputStream(uri)?.use { it.read() != -1 } == true) {
                "Android no confirmó el archivo guardado"
            }
            Pair(uri, null)
        } catch (e: Exception) {
            android.util.Log.e("Foster", "copiar falló en $destino", e)
            runCatching { resolver.delete(uri, null, null) }
            Pair(null, "${e.javaClass.simpleName}: ${e.message}".take(160))
        }
    }

    /** Traduce los errores comunes de yt-dlp a algo entendible. */
    private fun explicarError(mensaje: String?): String {
        val m = mensaje.orEmpty()
        return when {
            m.contains("Unable to resolve host", true) || m.contains("Failed to resolve", true) ||
                m.contains("Network is unreachable", true) -> "Sin conexión a internet"
            m.contains("Unsupported URL", true) || m.contains("is not a valid URL", true) -> "Ese link no se puede descargar"
            m.contains("Private video", true) -> "El video es privado"
            m.contains("Video unavailable", true) -> "El video no está disponible"
            m.contains("Sign in to confirm", true) -> "YouTube pide iniciar sesión: prueba actualizar yt-dlp"
            m.contains("HTTP Error 403", true) || m.contains("nsig", true) || m.contains("Signature", true) ->
                "YouTube cambió algo: actualiza yt-dlp"
            else -> m.lineSequence().lastOrNull { it.contains("ERROR", true) }?.substringAfter("ERROR:")?.trim()?.take(120)
                ?: "No se pudo descargar"
        }
    }
}
