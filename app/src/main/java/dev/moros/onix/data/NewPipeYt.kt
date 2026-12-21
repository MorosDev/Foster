package dev.moros.onix.data

import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * NewPipe Extractor: consultas a YouTube y YouTube Music en Java, dentro de la app (sin Python). Una búsqueda o una
 * playlist tarda décimas de segundo en vez de 3-5 s. Es el camino PRINCIPAL para leer; si falla o no trae nada,
 * cada función de Foster cae sola a yt-dlp ([YtDlp]), que además sigue siendo el que descarga.
 *
 * Todo aquí BLOQUEA (red): llamar desde Dispatchers.IO. Ninguna función lanza: si algo falla devuelve null o vacío
 * (y se anota en el log con la etiqueta "Foster"), para que el respaldo entre sin más.
 *
 * Seguridad: solo habla con YouTube, sin sesión ni cuenta. No manda nada tuyo más allá de lo que buscas.
 */
object NewPipeYt {
    private val yt get() = ServiceList.YouTube
    @Volatile private var listo = false

    private fun iniciar() {
        if (listo) return
        synchronized(this) {
            if (listo) return
            NewPipe.init(Red, Localization("es", "MX"), ContentCountry("MX"))
            listo = true
        }
    }

    /** Para quien use la conexión de NewPipe por su cuenta ([InnerTube]). */
    fun asegurarInicio() = iniciar()

    /** [marcar] = false: quien llama anota a la fuente ([Enlaces], que además prueba los links). */
    private inline fun <T> intentar(que: String, marcar: Boolean = true, bloque: () -> T): T? = try {
        iniciar()
        bloque().also { if (marcar) EstadoFuentes.bien(EstadoFuentes.Fuente.NEWPIPE) }
    } catch (e: Throwable) {
        android.util.Log.w("Foster", "NewPipe: $que falló", e)
        if (marcar && !ContadorYt.fueElFreno(e)) EstadoFuentes.mal(EstadoFuentes.Fuente.NEWPIPE, "$que: ${e.javaClass.simpleName}")
        null
    }

    // ── Conversión a lo de Foster ──

    private fun idDeVideo(url: String): String? = runCatching { yt.streamLHFactory.getId(url) }.getOrNull()
    private fun idDeLista(url: String): String? = runCatching { yt.playlistLHFactory.getId(url) }.getOrNull()
    private fun idDeCanal(url: String?): String? = url?.let { Regex("/channel/(UC[\\w-]+)").find(it)?.groupValues?.get(1) }

    private fun portadaDe(vid: String) = "https://i.ytimg.com/vi/$vid/maxresdefault.jpg"

    private fun aRecomendacion(i: StreamInfoItem, limpiar: Boolean = true): Recomendacion? {
        val vid = idDeVideo(i.url) ?: return null
        val artista = YouTubeMusica.limpiarArtista(i.uploaderName.orEmpty())
        val titulo = i.name?.takeIf { it.isNotBlank() } ?: return null
        return Recomendacion(
            clave = "yt:$vid",
            titulo = if (limpiar) YouTubeMusica.limpiarTitulo(titulo, artista) else titulo,
            artista = artista,
            duracion = i.duration.coerceAtLeast(0).toInt(),
            portada = portadaDe(vid),
            ytId = vid,
            canal = idDeCanal(i.uploaderUrl),
        )
    }

    private fun mejorImagen(imagenes: List<org.schabi.newpipe.extractor.Image>?): String? =
        imagenes.orEmpty().maxByOrNull { it.height.coerceAtLeast(0) }?.url

    // ── Búsquedas ──

    /** Filtros de búsqueda: canciones y videos de YouTube Music, videos y playlists de YouTube. */
    const val CANCIONES = YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
    const val VIDEOS_MUSICA = YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS
    const val VIDEOS = YoutubeSearchQueryHandlerFactory.VIDEOS
    const val PLAYLISTS = YoutubeSearchQueryHandlerFactory.PLAYLISTS
    const val PLAYLISTS_MUSICA = YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS

    private fun buscarItems(texto: String, filtro: String, cuantos: Int): List<InfoItem> {
        val qh = yt.searchQHFactory.fromQuery(texto, listOf(filtro), "")
        val info = SearchInfo.getInfo(yt, qh)
        val items = info.relatedItems.toMutableList()
        var pagina = info.nextPage
        var vueltas = 0
        while (items.size < cuantos && pagina != null && vueltas < 4) {
            val mas = SearchInfo.getMoreItems(yt, qh, pagina)
            items += mas.items
            pagina = mas.nextPage
            vueltas++
        }
        return items.take(cuantos)
    }

    /** Canciones (o videos) que encuentra una búsqueda. null = falló (no es lo mismo que "no hay nada"). */
    fun buscar(texto: String, filtro: String, cuantos: Int, limpiar: Boolean = true): List<Recomendacion>? =
        intentar("buscar «$texto» ($filtro)") {
            buscarItems(texto, filtro, cuantos).filterIsInstance<StreamInfoItem>().mapNotNull { aRecomendacion(it, limpiar) }
        }

    /** Como [buscar], pero con el nombre del canal tal cual (para saber si es el "Artista - Topic"). Títulos sin limpiar. */
    fun buscarConCanal(texto: String, filtro: String, cuantos: Int): List<Pair<Recomendacion, String>>? =
        intentar("buscar con canal «$texto»") {
            buscarItems(texto, filtro, cuantos).filterIsInstance<StreamInfoItem>().mapNotNull { i ->
                aRecomendacion(i, limpiar = false)?.let { it to i.uploaderName.orEmpty() }
            }
        }

    /** Playlists que encuentra una búsqueda (sin sus canciones todavía). */
    fun buscarListas(texto: String, filtro: String, cuantas: Int): List<ListaYt>? = intentar("buscar listas «$texto»") {
        buscarItems(texto, filtro, cuantas).filterIsInstance<PlaylistInfoItem>().mapNotNull { p ->
            val id = idDeLista(p.url) ?: return@mapNotNull null
            ListaYt(
                id = id,
                titulo = p.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                autor = YouTubeMusica.limpiarArtista(p.uploaderName.orEmpty()),
                portada = mejorImagen(p.thumbnails),
                total = p.streamCount.takeIf { it > 0 }?.toInt(),
            )
        }
    }

    // ── Listas: playlists y radios ──

    private fun leerLista(url: String, cuantas: Int): Pair<PlaylistInfo, List<StreamInfoItem>> {
        val info = PlaylistInfo.getInfo(yt, url)
        val items = info.relatedItems.toMutableList()
        var pagina = info.nextPage
        var vueltas = 0
        while (items.size < cuantas && pagina != null && vueltas < 6) {
            val mas = PlaylistInfo.getMoreItems(yt, url, pagina)
            items += mas.items
            pagina = mas.nextPage
            vueltas++
        }
        return info to items.take(cuantas)
    }

    /** La radio de YouTube Music de una canción (la misma de "Iniciar radio"). */
    fun radio(id: String, cuantas: Int): List<Recomendacion>? = intentar("radio de $id") {
        leerLista("https://www.youtube.com/watch?v=$id&list=RDAMVM$id", cuantas).second.mapNotNull { aRecomendacion(it) }
    }

    /** Una playlist de YouTube con sus canciones (las primeras [cuantas]). */
    fun lista(id: String, cuantas: Int): ListaYt? = intentar("playlist $id") {
        val (info, items) = leerLista("https://www.youtube.com/playlist?list=$id", cuantas)
        ListaYt(
            id = id,
            titulo = info.name.orEmpty(),
            autor = YouTubeMusica.limpiarArtista(info.uploaderName.orEmpty()),
            portada = mejorImagen(info.thumbnails),
            canciones = items.mapNotNull { aRecomendacion(it) },
            total = info.streamCount.takeIf { it > 0 }?.toInt(),
        )
    }

    // ── Canales ──

    /** La foto de un canal (el artista). "" = no tiene. null = falló. */
    fun fotoDeCanal(canal: String): String? = intentar("foto de $canal") {
        mejorImagen(ChannelInfo.getInfo(yt, "https://www.youtube.com/channel/$canal").avatars).orEmpty()
    }

    // ── Audio para escuchar sin descargar ──

    /**
     * Los links de una canción o video (sin probar) para la cadena de [Enlaces]: el sonido (m4a de preferencia) y la
     * imagen en mp4. null = NewPipe no pudo.
     */
    fun fuentes(id: String): FuentesYt? = intentar("links de $id", marcar = false) {
        val info = StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$id")
        val audios = info.audioStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .sortedWith(compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> { it.format == MediaFormat.M4A }.thenByDescending { it.averageBitrate })
            .map { it.content }
        val videos = info.videoOnlyStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.height > 0 }
            .map { OpcionVideo(it.height, it.fps, it.content, it.format == MediaFormat.MPEG_4) }
        if (audios.isEmpty() && videos.isEmpty()) return@intentar null
        // Los links de visionOS piden su User-Agent.
        val cabeceras = if ((audios + videos.map { it.url }).any { it.contains("c=VISIONOS", ignoreCase = true) }) {
            mapOf("User-Agent" to YoutubeParsingHelper.getVisionOsUserAgent(null))
        } else {
            emptyMap()
        }
        FuentesYt(videos, audios, info.duration * 1000, cabeceras)
    }

    /** ¿El link de audio sí entrega? (pide 1 byte) */
    private fun responde(url: String, cabeceras: Map<String, String>): Boolean = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 6_000
        c.readTimeout = 6_000
        cabeceras.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.setRequestProperty("Range", "bytes=0-0")
        try {
            c.responseCode in 200..299
        } finally {
            c.disconnect()
        }
    }.getOrDefault(false)

    // ── Comentarios de YouTube (solo leer: sin cuenta no se puede escribir ni dar like) ──

    private fun urlDeVideo(vid: String) = "https://www.youtube.com/watch?v=$vid"

    /** El texto del comentario viene en HTML (links, saltos de línea): se deja en texto plano. */
    private fun textoPlano(html: String): String =
        android.text.Html.fromHtml(html.replace("\n", "<br>"), android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()

    private fun aComentario(c: CommentsInfoItem): Comentario? {
        val texto = textoPlano(c.commentText.content())
        if (texto.isBlank()) return null
        return Comentario(
            id = c.commentId ?: (c.uploaderName + texto).hashCode().toString(),
            autor = c.uploaderName.orEmpty(),
            foto = c.uploaderAvatars.maxByOrNull { it.height }?.url,
            texto = texto,
            cuando = c.textualUploadDate.orEmpty(),
            likes = c.likeCount,
            likesTexto = c.textualLikeCount.orEmpty(),
            respuestas = c.replyCount.coerceAtLeast(0),
            paginaRespuestas = c.replies,
            fijado = c.isPinned,
            corazon = c.isHeartedByUploader,
            delCanal = c.isChannelOwner,
            verificado = c.isUploaderVerified,
        )
    }

    /** Los primeros comentarios de un video (los más relevantes). null = falló. */
    fun comentarios(vid: String): HiloComentarios? = intentar("comentarios de $vid") {
        val info = CommentsInfo.getInfo(yt, urlDeVideo(vid))
        HiloComentarios(
            videoId = vid,
            total = info.commentsCount,
            desactivados = info.isCommentsDisabled,
            comentarios = info.relatedItems.mapNotNull(::aComentario),
            siguiente = info.nextPage?.takeIf { Page.isValid(it) },
        )
    }

    /** La siguiente tanda (más comentarios, o las respuestas de uno con su página). null = falló. */
    fun masComentarios(vid: String, pagina: Page): Pair<List<Comentario>, Page?>? = intentar("más comentarios de $vid") {
        val r = CommentsInfo.getMoreItems(yt, urlDeVideo(vid), pagina)
        r.items.mapNotNull(::aComentario) to r.nextPage?.takeIf { Page.isValid(it) }
    }

    // ── La conexión que usa NewPipe (HttpURLConnection, sin bibliotecas extra) ──

    private object Red : Downloader() {
        private const val NAVEGADOR = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

        override fun execute(request: Request): Response {
            // Todo lo que sale a YouTube pasa por aquí: si está apagado en Ajustes, no sale nada.
            Servicio.YOUTUBE.exigir()
            // Todo lo que sale a YouTube se cuenta aquí (y lo de fondo se frena si va en ráfaga).
            ContadorYt.antesDePedir(request.url())
            val c = URL(request.url()).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.instanceFollowRedirects = true
            c.requestMethod = request.httpMethod()
            var conAgente = false
            request.headers().forEach { (nombre, valores) ->
                if (nombre.equals("User-Agent", ignoreCase = true)) conAgente = true
                valores.forEach { c.addRequestProperty(nombre, it) }
            }
            if (!conAgente) c.setRequestProperty("User-Agent", NAVEGADOR)
            request.dataToSend()?.let { datos ->
                c.doOutput = true
                c.outputStream.use { it.write(datos) }
            }
            try {
                val codigo = c.responseCode
                if (codigo == 429) {
                    ContadorYt.pausarBusqueda(c.getHeaderField("Retry-After")?.toLongOrNull())
                    throw ReCaptchaException("YouTube pidió verificación", request.url())
                }
                val cuerpo = (if (codigo >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().toString(Charsets.UTF_8) }
                val cabeceras: Map<String, List<String>> = c.headerFields.entries.mapNotNull { (k, v) -> k?.let { it to v } }.toMap()
                return Response(codigo, c.responseMessage, cabeceras, cuerpo, c.url.toString())
            } catch (e: ReCaptchaException) {
                throw e
            } catch (e: IOException) {
                throw e
            } finally {
                c.disconnect()
            }
        }
    }
}
