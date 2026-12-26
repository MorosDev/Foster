package dev.moros.onix.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.util.concurrent.ConcurrentHashMap

/**
 * InnerTube: le habla directo a YouTube Music (su propia API interna, la misma que usa su app web). Es la fuente
 * PRINCIPAL de lo que es de YouTube Music: canciones con su portada cuadrada de álbum (no el cuadro del video),
 * playlists, radios, rankings, lanzamientos, ánimos, relacionadas, sugerencias, artistas y álbumes.
 *
 * No es oficial y se puede romper si YouTube cambia algo: por eso NADA aquí lanza. Si falla devuelve null y cada
 * función de Foster sigue con NewPipe ([NewPipeYt]) y luego yt-dlp ([YtDlp]). Bloquea (red): llamar desde
 * Dispatchers.IO. Sin sesión ni cuenta; usa la conexión de NewPipe.
 *
 * La lectura es "genérica": se buscan las piezas (filas de canción, tarjetas, encabezados) en todo el JSON, sin
 * depender de en qué rincón de la página las puso YouTube. Así un cambio de acomodo no la rompe.
 */
object InnerTube {
    private const val BASE = "https://music.youtube.com/youtubei/v1/"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    const val RANKINGS = "FEmusic_charts"
    const val LANZAMIENTOS = "FEmusic_new_releases"
    private const val ANIMOS = "FEmusic_moods_and_genres"
    private const val ANIMO = "FEmusic_moods_and_genres_category"

    /** Filtros de búsqueda de YouTube Music (los mismos que usa NewPipe). */
    const val SOLO_CANCIONES = "Eg-KAQwIARAAGAAgACgAMABqChAEEAUQAxAKEAk="
    const val SOLO_VIDEOS = "Eg-KAQwIABABGAAgACgAMABqChAEEAUQAxAKEAk="
    const val SOLO_PLAYLISTS = "Eg-KAQwIABAAGAAgACgBMABqChAEEAUQAxAKEAk="
    const val SOLO_ARTISTAS = "Eg-KAQwIABAAGAAgASgAMABqChAEEAUQAxAKEAk="

    private fun llamar(endpoint: String, que: String, pais: String = "MX", extra: String = "", cuerpo: JsonObjectBuilder.() -> Unit): JsonObject? = try {
        NewPipeYt.asegurarInicio()
        val version = YoutubeParsingHelper.getYoutubeMusicClientVersion()
        val datos = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", version)
                    put("hl", "es-419")
                    put("gl", pais)
                    put("platform", "DESKTOP")
                }
                putJsonObject("user") { put("lockedSafetyMode", false) }
            }
            cuerpo()
        }
        val r = NewPipe.getDownloader().postWithContentTypeJson(
            "$BASE$endpoint?prettyPrint=false$extra", YoutubeParsingHelper.getYoutubeMusicHeaders(), datos.toString().toByteArray(),
        )
        if (r.responseCode() !in 200..299) {
            EstadoFuentes.mal(EstadoFuentes.Fuente.INNERTUBE, "$que: HTTP ${r.responseCode()}")
            null
        } else {
            (json.parseToJsonElement(r.responseBody()) as? JsonObject)?.also { EstadoFuentes.bien(EstadoFuentes.Fuente.INNERTUBE) }
        }
    } catch (e: Throwable) {
        android.util.Log.w("Foster", "InnerTube: $que falló", e)
        if (!ContadorYt.fueElFreno(e)) EstadoFuentes.mal(EstadoFuentes.Fuente.INNERTUBE, "$que: ${e.javaClass.simpleName}")
        null
    }

    private fun pedir(browseId: String, params: String? = null, pais: String = "MX"): JsonObject? =
        llamar("browse", browseId, pais) {
            put("browseId", browseId)
            if (params != null) put("params", params)
            // Rankings: el país se elige así (si no, salen los globales).
            if (browseId == RANKINGS) putJsonObject("formData") { putJsonArray("selectedValues") { add(JsonPrimitive(pais)) } }
        }

    // ── Herramientas para leer el JSON ──

    private fun JsonElement?.obj(k: String): JsonObject? = (this as? JsonObject)?.get(k) as? JsonObject
    private fun JsonElement?.arr(k: String): JsonArray? = (this as? JsonObject)?.get(k) as? JsonArray
    private fun JsonElement?.str(k: String): String? = ((this as? JsonObject)?.get(k) as? JsonPrimitive)?.contentOrNull
    private fun runs(e: JsonElement?): List<JsonObject> = e.arr("runs")?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun texto(e: JsonElement?): String? =
        runs(e).mapNotNull { it.str("text") }.joinToString("").takeIf { it.isNotBlank() } ?: e.str("simpleText")

    /** Todas las apariciones de [clave] en el árbol, en orden. */
    private fun buscarTodas(e: JsonElement, clave: String, salida: MutableList<JsonObject> = mutableListOf()): MutableList<JsonObject> {
        when (e) {
            is JsonObject -> e.forEach { (k, v) ->
                if (k == clave && v is JsonObject) salida += v
                buscarTodas(v, clave, salida)
            }
            is JsonArray -> e.forEach { buscarTodas(it, clave, salida) }
            else -> Unit
        }
        return salida
    }

    private fun primerTexto(e: JsonElement, clave: String): String? = when (e) {
        is JsonObject -> (e[clave] as? JsonPrimitive)?.contentOrNull ?: e.values.firstNotNullOfOrNull { primerTexto(it, clave) }
        is JsonArray -> e.firstNotNullOfOrNull { primerTexto(it, clave) }
        else -> null
    }

    private fun browseDe(run: JsonObject): String? = run.obj("navigationEndpoint").obj("browseEndpoint").str("browseId")

    /** La imagen más grande que traiga una pieza. */
    private fun imagen(e: JsonElement): String? =
        buscarTodas(e, "thumbnail").flatMap { it.arr("thumbnails").orEmpty() }
            .maxByOrNull { (it.str("width")?.toIntOrNull() ?: 0) }?.str("url")

    private val TAMANO = Regex("=w\\d+-h\\d+")
    // Los parámetros de tamaño al final de la dirección ("=s120", "=w60-h60-l90-rj"…). Pegarle otro "=w800" a una que
    // ya traía "=s120" la rompe (sale cuadro negro en las playlists).
    private val PARAMETROS = Regex("=(?:w\\d+-h\\d+|s\\d+)[^/=]*$")

    /**
     * Portada lista para Foster: las de YouTube Music (lh3.googleusercontent.com) son la portada CUADRADA del álbum y
     * se piden a 800 px (ImagenRemota la reduce a lo que se dibuja). Las de video (i.ytimg) se quedan como antes.
     */
    fun portada(urlCruda: String?, vid: String?): String? = portadaNormal(urlCruda?.let { if (it.startsWith("//")) "https:$it" else it }, vid)

    private fun portadaNormal(url: String?, vid: String?): String? = when {
        url == null -> vid?.let { "https://i.ytimg.com/vi/$it/maxresdefault.jpg" }
        url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
            when {
                PARAMETROS.containsMatchIn(url) -> url.replace(PARAMETROS, "=w800-h800-l90-rj")
                TAMANO.containsMatchIn(url) -> url.replace(TAMANO, "=w800-h800")
                else -> "$url=w800-h800-l90-rj"
            }
        else -> vid?.let { "https://i.ytimg.com/vi/$it/maxresdefault.jpg" } ?: url
    }

    private val DURACION = Regex("^\\d{1,2}(:\\d{2}){1,2}$")
    private val ANIO = Regex("\\b(19|20)\\d{2}\\b")
    private val PALABRAS_TIPO = setOf("canción", "cancion", "song", "video", "episodio", "álbum", "album", "sencillo", "single", "ep")

    private fun segundos(t: String?): Int =
        t?.trim()?.takeIf { DURACION.matches(it) }?.split(":")?.fold(0) { acc, p -> acc * 60 + (p.toIntOrNull() ?: 0) } ?: 0

    /** ¿Es "canción" de YouTube Music (audio con portada de álbum) y no un video? */
    private fun esVideo(pieza: JsonElement): Boolean =
        primerTexto(pieza, "musicVideoType")?.let { it != "MUSIC_VIDEO_TYPE_ATV" } ?: false

    // ── Canciones ──

    /** Una fila de canción de YouTube Music (búsqueda, playlist, álbum, artista, relacionadas). */
    private fun deFila(r: JsonObject, portadaComun: String? = null): Recomendacion? {
        val vid = r.obj("playlistItemData").str("videoId") ?: primerTexto(r, "videoId") ?: return null
        val columnas = r.arr("flexColumns").orEmpty().map { runs(it.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text")) }
        val titulo = columnas.getOrNull(0)?.mapNotNull { it.str("text") }?.joinToString("")?.takeIf { it.isNotBlank() } ?: return null
        val resto = columnas.drop(1).flatten()
        val artistasRuns = resto.filter { browseDe(it)?.startsWith("UC") == true }
        val pares = pares(artistasRuns)
        val artista = pares.joinToString(", ") { it.first }.ifBlank {
            resto.mapNotNull { it.str("text")?.trim() }
                // En un álbum no viene el artista (es el de arriba) sino cuántas veces se ha oído.
                .firstOrNull { it.isNotBlank() && it != "•" && it != "&" && it != "," && !DURACION.matches(it) && it.lowercase() !in PALABRAS_TIPO && !esCifra(it) }
                .orEmpty()
        }
        val fija = r.arr("fixedColumns")?.firstOrNull()?.let { texto(it.obj("musicResponsiveListItemFixedColumnRenderer")?.get("text")) }
        val dur = segundos(fija).takeIf { it > 0 } ?: resto.mapNotNull { it.str("text") }.firstNotNullOfOrNull { segundos(it).takeIf { s -> s > 0 } } ?: 0
        val img = imagen(r.obj("thumbnail") ?: JsonObject(emptyMap()))
        return Recomendacion(
            clave = "yt:$vid",
            titulo = titulo,
            artista = YouTubeMusica.limpiarArtista(artista),
            duracion = dur,
            portada = if (img == null && portadaComun != null) portadaComun else portada(img, vid),
            ytId = vid,
            canal = artistasRuns.firstNotNullOfOrNull { browseDe(it) },
            // Solo si cada nombre limpio sigue siendo uno (si no, artistasDe separa por símbolos).
            canales = pares.map { it.second }.takeIf { YouTubeMusica.limpiarArtista(artista).split(", ").size == it.size }.orEmpty(),
        )
    }

    /** Una canción de una cola de reproducción (radio, "a continuación"). */
    private fun dePanel(p: JsonObject): Recomendacion? {
        val vid = p.str("videoId") ?: return null
        val titulo = texto(p["title"]) ?: return null
        val linea = runs(p["longBylineText"]).ifEmpty { runs(p["shortBylineText"]) }
        val artistasRuns = linea.filter { browseDe(it)?.startsWith("UC") == true }
        val pares = pares(artistasRuns)
        val artista = pares.joinToString(", ") { it.first }
            .ifBlank { linea.firstOrNull()?.str("text").orEmpty().takeUnless(::esCifra).orEmpty() }
        return Recomendacion(
            clave = "yt:$vid",
            titulo = titulo,
            artista = YouTubeMusica.limpiarArtista(artista),
            duracion = segundos(texto(p["lengthText"])),
            portada = portada(imagen(p), vid),
            ytId = vid,
            canal = artistasRuns.firstNotNullOfOrNull { browseDe(it) },
            // Solo si cada nombre limpio sigue siendo uno (si no, artistasDe separa por símbolos).
            canales = pares.map { it.second }.takeIf { YouTubeMusica.limpiarArtista(artista).split(", ").size == it.size }.orEmpty(),
        )
    }

    /** Nombre y canal de cada artista (sin repetir nombre). */
    private fun pares(artistasRuns: List<JsonObject>): List<Pair<String, String>> =
        artistasRuns.mapNotNull { r -> val n = r.str("text")?.trim(); val c = browseDe(r); if (n.isNullOrBlank() || c == null) null else n to c }
            .distinctBy { it.first }

    internal fun cancionesDe(pagina: JsonObject, portadaComun: String? = null): List<Recomendacion> =
        buscarTodas(pagina, "musicResponsiveListItemRenderer").mapNotNull { deFila(it, portadaComun) }.distinctBy { it.ytId }

    // ── Búsqueda ──

    /** Canciones (o videos, con [SOLO_VIDEOS]) de una búsqueda de YouTube Music. null = falló. */
    private fun buscarCrudo(texto: String, filtro: String = SOLO_CANCIONES, cuantas: Int = 10): List<Recomendacion>? =
        llamar("search", "buscar «$texto»") {
            put("query", texto)
            put("params", filtro)
        }?.let { cancionesDe(it).take(cuantas) }

    // Cada llamada lee solo una respuesta. La vista decide cuándo mostrar el resto o pedir otra.
    internal fun paginaBusqueda(texto: String, grupo: GrupoBusqueda, paso: PasoBusqueda = PasoBusqueda()): ResultadosBusqueda? =
        seguro("página de búsqueda") {
            if (grupo == GrupoBusqueda.OTROS) {
                val pag = buscarYoutubeCrudo(texto, paso.token) ?: return@seguro null
                return@seguro pag.copy(otros = pag.otros.filter { it.duracion <= 30 * 60 })
            }
            val token = paso.token
            val r = when {
                token == null -> llamar("search", "buscar en ${grupo.titulo}") {
                    put("query", texto)
                    put("params", when (grupo) {
                        GrupoBusqueda.CANCIONES -> SOLO_CANCIONES
                        GrupoBusqueda.VIDEOS -> SOLO_VIDEOS
                        GrupoBusqueda.ARTISTAS -> SOLO_ARTISTAS
                        GrupoBusqueda.ALBUMES -> "Eg-KAQwIABAAGAEgACgAMABqChAEEAUQAxAKEAk="
                        GrupoBusqueda.LISTAS -> SOLO_PLAYLISTS
                        GrupoBusqueda.OTROS -> error("Fuente distinta")
                    })
                }
                paso.enUrl -> {
                    val t = java.net.URLEncoder.encode(token, "UTF-8")
                    llamar("search", "continuación", extra = "&ctoken=$t&continuation=$t&type=next") {}
                }
                else -> llamar("search", "continuación") { put("continuation", token) }
            } ?: return@seguro null
            leerPaginaBusqueda(r, grupo)
        }

    internal fun leerPaginaBusqueda(r: JsonObject, grupo: GrupoBusqueda): ResultadosBusqueda {
        val paginas = siguientePagina(r)?.let { (token, enUrl) ->
            mapOf(grupo to PasoBusqueda(token, enUrl))
        }.orEmpty()
        return when (grupo) {
            GrupoBusqueda.CANCIONES -> ResultadosBusqueda(canciones = cancionesDe(r), paginas = paginas)
            GrupoBusqueda.VIDEOS -> ResultadosBusqueda(videos = cancionesDe(r), paginas = paginas)
            GrupoBusqueda.ARTISTAS -> ResultadosBusqueda(artistas = variosDe(r, true).artistas, paginas = paginas)
            GrupoBusqueda.ALBUMES -> ResultadosBusqueda(albumes = variosDe(r, true).albumes, paginas = paginas)
            GrupoBusqueda.LISTAS -> ResultadosBusqueda(listas = variosDe(r, true).listas, paginas = paginas)
            GrupoBusqueda.OTROS -> error("Fuente distinta")
        }
    }

    internal fun gruposBusqueda(texto: String): ResultadosBusqueda? = seguro("grupos de búsqueda") {
        val v = buscarVariosCrudo(texto, completo = true) ?: return@seguro null
        // La respuesta mixta no tiene un cursor común. Al pulsar se consulta solo la categoría elegida.
        val grupos = listOf(GrupoBusqueda.ARTISTAS, GrupoBusqueda.ALBUMES, GrupoBusqueda.LISTAS)
        ResultadosBusqueda(artistas = v.artistas, albumes = v.albumes, listas = v.listas,
            paginas = grupos.associateWith { PasoBusqueda() })
    }

    /** Sugerencias mientras escribes ("peso plu" → "peso pluma", …). null = falló. */
    private fun sugerenciasCrudo(texto: String): List<String>? =
        llamar("music/get_search_suggestions", "sugerencias") { put("input", texto) }?.let { r ->
            buscarTodas(r, "searchSuggestionRenderer").mapNotNull { texto(it["suggestion"]) }.distinct().take(8)
        }

    // ── Radios y relacionadas ──

    /**
     * "Qué sigue" de una canción. Lo usan la radio, las parecidas y la LETRA de la misma canción: antes eran tres
     * pedidos iguales seguidos. Se guarda 3 h en memoria (las últimas [MAX_SIGUIENTE]); YouTube contesta lo mismo.
     */
    private const val VIDA_SIGUIENTE = 3 * 60 * 60_000L
    private const val MAX_SIGUIENTE = 60
    private val guardadoSiguiente = object : LinkedHashMap<String, Pair<Long, JsonObject>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, JsonObject>>?) = size > MAX_SIGUIENTE
    }

    private fun siguiente(vid: String, lista: String? = null): JsonObject? {
        val clave = "$vid|${lista.orEmpty()}"
        synchronized(guardadoSiguiente) {
            guardadoSiguiente[clave]?.let { (cuando, r) -> if (System.currentTimeMillis() - cuando < VIDA_SIGUIENTE) return r }
        }
        val r = llamar("next", "radio de $vid") {
            put("videoId", vid)
            put("playlistId", lista ?: "RDAMVM$vid")
            put("isAudioOnly", true)
            put("enablePersistentPlaylistPanel", true)
            put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
        } ?: return null
        synchronized(guardadoSiguiente) { guardadoSiguiente[clave] = System.currentTimeMillis() to r }
        return r
    }

    /** La radio de una canción (la de "Iniciar radio"), con portadas de álbum. null = falló. */
    private fun radioCrudo(vid: String, cuantas: Int = 40): List<Recomendacion>? = siguiente(vid)?.let { r ->
        buscarTodas(r, "playlistPanelVideoRenderer").mapNotNull(::dePanel).distinctBy { it.ytId }.take(cuantas)
    }?.takeIf { it.isNotEmpty() }

    private fun artistaDeCrudo(vid: String): String? = siguiente(vid)?.let { r ->
        buscarTodas(r, "playlistPanelVideoRenderer").firstOrNull { it.str("videoId") == vid }?.let(::dePanel)?.artista
    }

    /** La radio de un artista (su "mix"), por el playlistId "RDEM…" de su página. */
    private fun radioDeListaCrudo(primera: String, lista: String, cuantas: Int = 50): List<Recomendacion>? = siguiente(primera, lista)?.let { r ->
        buscarTodas(r, "playlistPanelVideoRenderer").mapNotNull(::dePanel).distinctBy { it.ytId }.take(cuantas)
    }?.takeIf { it.isNotEmpty() }

    /**
     * La pestaña "Relacionado" de una canción: otras canciones parecidas que no siempre salen en la radio.
     * null = falló o no tiene.
     */
    private fun relacionadasCrudo(vid: String): List<Recomendacion>? {
        val r = siguiente(vid) ?: return null
        val pestana = buscarTodas(r, "browseEndpoint").mapNotNull { it.str("browseId") }.firstOrNull { it.startsWith("MPTRt") } ?: return null
        return pedir(pestana)?.let { cancionesDe(it) }?.filter { it.ytId != vid }?.takeIf { it.isNotEmpty() }
    }

    // ── Playlists y álbumes ──

    /** El encabezado de una página de playlist, álbum o artista. */
    private fun encabezado(pagina: JsonObject): JsonObject? =
        listOf("musicResponsiveHeaderRenderer", "musicDetailHeaderRenderer", "musicImmersiveHeaderRenderer", "musicVisualHeaderRenderer")
            .firstNotNullOfOrNull { buscarTodas(pagina, it).firstOrNull() }

    /** Una playlist de YouTube Music con sus canciones (las primeras [cuantas]). null = falló. */
    private fun listaCrudo(id: String, cuantas: Int = 50): ListaYt? {
        val p = pedir("VL$id") ?: return null
        val h = encabezado(p) ?: return null
        val canciones = cancionesDe(p).take(cuantas)
        if (canciones.isEmpty()) return null
        return ListaYt(
            id = id,
            titulo = texto(h["title"]) ?: return null,
            autor = (texto(h["straplineTextOne"]) ?: runs(h["subtitle"]).firstOrNull { r -> browseDe(r) != null }?.str("text")).orEmpty(),
            portada = imagen(h)?.let { portada(it, null) } ?: canciones.first().portada,
            canciones = canciones,
        )
    }

    /**
     * El token para pedir la siguiente página de la repisa de canciones. Se busca DENTRO de la repisa: la página
     * trae otra continuación (la de "Sugerencias", debajo) que no son canciones de la lista.
     * [conUrl] = token viejo (nextContinuationData), que va en la dirección y no en el cuerpo.
     */
    private fun siguientePagina(r: JsonObject): Pair<String, Boolean>? {
        val repisa: JsonElement = buscarTodas(r, "musicPlaylistShelfRenderer").firstOrNull()
            ?: buscarTodas(r, "musicShelfRenderer").firstOrNull()
            ?: buscarTodas(r, "musicPlaylistShelfContinuation").firstOrNull()
            ?: buscarTodas(r, "musicShelfContinuation").firstOrNull()
            ?: (r["onResponseReceivedActions"] ?: return null)
        buscarTodas(repisa, "continuationCommand").firstNotNullOfOrNull { it.str("token") }?.let { return it to false }
        buscarTodas(repisa, "nextContinuationData").firstNotNullOfOrNull { it.str("continuation") }?.let { return it to true }
        return null
    }

    /**
     * TODAS las canciones de una playlist, página por página (YouTube Music da unas 100 por vuelta). [alPaso] recibe
     * lo que va juntando para enseñarlo mientras llega lo demás. null = ni la primera página salió.
     */
    private fun cancionesTodasCrudo(id: String, tope: Int, alPaso: (List<Recomendacion>) -> Unit): List<Recomendacion>? {
        var r = pedir("VL$id") ?: return null
        val todas = LinkedHashMap<String, Recomendacion>()
        var vueltas = 0
        while (true) {
            val antes = todas.size
            cancionesDe(r).forEach { c -> todas.putIfAbsent(c.ytId ?: c.clave, c) }
            if (todas.size > antes) alPaso(todas.values.toList())
            // Una página sin nada nuevo = YouTube ya repite: se corta (y nunca más de 40 vueltas).
            if (todas.size >= tope || todas.size == antes && vueltas > 0 || ++vueltas >= 40) break
            val (token, conUrl) = siguientePagina(r) ?: break
            r = (if (conUrl) llamar("browse", "lista $id (página ${vueltas + 1})", extra = "&ctoken=$token&continuation=$token&type=next") {}
            else llamar("browse", "lista $id (página ${vueltas + 1})") { put("continuation", token) }) ?: break
        }
        return todas.values.take(tope)
    }

    /** Un álbum (por su "MPREb…"): sus canciones en orden, con la portada del álbum, y su año. null = falló. */
    private fun albumCrudo(browseId: String): ListaYt? {
        val p = pedir(browseId) ?: return null
        val h = encabezado(p) ?: return null
        val portadaAlbum = imagen(h)?.let { portada(it, null) }
        val artista = texto(h["straplineTextOne"]) ?: runs(h["subtitle"]).firstOrNull { browseDe(it)?.startsWith("UC") == true }?.str("text") ?: ""
        val canciones = conElArtistaDe(h, artista, cancionesDe(p, portadaAlbum))
        if (canciones.isEmpty()) return null
        val subtitulo = texto(h["subtitle"]).orEmpty()
        return ListaYt(
            id = primerTexto(p, "playlistId") ?: browseId,
            titulo = texto(h["title"]) ?: return null,
            autor = YouTubeMusica.limpiarArtista(artista),
            portada = portadaAlbum ?: canciones.first().portada,
            canciones = canciones,
            total = canciones.size,
            album = browseId,
            anio = ANIO.find(subtitulo)?.value,
        )
    }

    /** En un álbum, las canciones que no dicen de quién son son del artista del álbum: con su nombre van sus canales, para que «Ir al artista» llegue al suyo. */
    internal fun conElArtistaDe(encabezado: JsonObject, artista: String, canciones: List<Recomendacion>): List<Recomendacion> {
        val pares = pares((runs(encabezado["straplineTextOne"]) + runs(encabezado["subtitle"])).filter { browseDe(it)?.startsWith("UC") == true })
        val nombre = YouTubeMusica.limpiarArtista(pares.joinToString(", ") { it.first }.ifBlank { artista })
        val canales = pares.map { it.second }.takeIf { nombre.split(", ").size == it.size }.orEmpty()
        return canciones.map { if (it.artista.isBlank()) it.copy(artista = nombre, canal = it.canal ?: pares.firstOrNull()?.second, canales = canales) else it }
    }

    /** Las playlists (y álbumes, por su playlist) de una página de YouTube Music. */
    private fun listasDePagina(pagina: JsonObject): List<ListaYt> =
        buscarTodas(pagina, "musicTwoRowItemRenderer").mapNotNull { t ->
            val titulo = texto(t["title"]) ?: return@mapNotNull null
            val browse = t.obj("navigationEndpoint").obj("browseEndpoint").str("browseId")
            // Artistas (y su radio) no son playlists: fuera.
            if (browse != null && (browse.startsWith("UC") || browse.startsWith("MPLA"))) return@mapNotNull null
            // Playlist: "VL<id>". Álbum ("MPREb…"): su playlist viene en el botón de play.
            val id = browse?.takeIf { it.startsWith("VL") }?.removePrefix("VL") ?: primerTexto(t, "playlistId") ?: return@mapNotNull null
            // Mixes automáticos ("RD…") tampoco; las listas armadas por YouTube Music ("RDCLAK…") sí.
            if (id.startsWith("RD") && !id.startsWith("RDCLAK")) return@mapNotNull null
            ListaYt(
                id = id, titulo = titulo, autor = texto(t["subtitle"]).orEmpty(), portada = portada(imagen(t), null),
                album = browse?.takeIf { it.startsWith("MPREb") },
            )
        }.distinctBy { it.id }

    /** Playlists de una página (Rankings o Nuevos lanzamientos). null = falló. */
    private fun listasCrudo(browseId: String, params: String? = null): List<ListaYt>? = pedir(browseId, params)?.let(::listasDePagina)

    /** Playlists que encuentra una búsqueda (comunidad y destacadas de YouTube Music). null = falló. */
    private fun buscarListasCrudo(texto: String, cuantas: Int): List<ListaYt>? =
        llamar("search", "buscar listas «$texto»") {
            put("query", texto)
            put("params", SOLO_PLAYLISTS)
        }?.let { r ->
            buscarTodas(r, "musicResponsiveListItemRenderer").mapNotNull { f ->
                val browse = primerTexto(f, "browseId")?.takeIf { it.startsWith("VL") } ?: return@mapNotNull null
                val columnas = f.arr("flexColumns").orEmpty().map { runs(it.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text")) }
                val titulo = columnas.getOrNull(0)?.mapNotNull { it.str("text") }?.joinToString("")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val detalle = columnas.getOrNull(1).orEmpty().mapNotNull { it.str("text") }.filter { it.trim() != "•" && it.isNotBlank() }
                ListaYt(
                    id = browse.removePrefix("VL"),
                    titulo = titulo,
                    autor = detalle.firstOrNull { it.lowercase() !in setOf("playlist", "lista") }.orEmpty().trim(),
                    portada = portada(imagen(f), null),
                )
            }.distinctBy { it.id }.take(cuantas)
        }

    // ── Artistas ──

    /** Un artista de YouTube Music: nombre, su canal ("UC…") y su foto. */
    data class ArtistaYt(val nombre: String, val canal: String, val foto: String?)

    /** La página de un artista, como en YouTube Music. */
    data class PaginaArtista(
        val nombre: String,
        val canal: String,
        val foto: String?,
        /** Sus canciones principales (la primera página; las demás se leen con [cancionesTodas]). */
        val canciones: List<Recomendacion>,
        /** La lista con TODAS sus canciones ("Ver todo" de su repisa), si la tiene. */
        val listaCanciones: String? = null,
        val albumes: List<ListaYt>,
        val sencillos: List<ListaYt>,
        /** "Los fans también escuchan". */
        val parecidos: List<ArtistaYt>,
        /** Su radio ("RDEM…") y la canción con que empieza. */
        val radio: String?,
    )

    // El enlace de reproducción y el canal del subtítulo pertenecen a una canción, no a su título.
    internal fun aArtista(fila: JsonObject): ArtistaYt? {
        val enlace = fila.obj("navigationEndpoint")
        if (enlace.obj("watchEndpoint") != null || enlace.obj("watchPlaylistEndpoint") != null ||
            fila.obj("playlistItemData").str("videoId") != null) return null
        val titulo = fila["title"] ?: fila.arr("flexColumns")?.firstOrNull()
            .obj("musicResponsiveListItemFlexColumnRenderer")?.get("text")
        val nombre = texto(titulo)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val propio = enlace.obj("browseEndpoint")
        if (runs(titulo).any { it.obj("navigationEndpoint").obj("watchEndpoint") != null }) return null
        val enlaces = runs(titulo).filter { browseDe(it) != null }
        val delTitulo = enlaces.singleOrNull()?.takeIf { it.str("text")?.trim() == nombre }
            .obj("navigationEndpoint").obj("browseEndpoint")
        if (enlaces.isNotEmpty() && delTitulo == null) return null
        if (propio != null && delTitulo != null && propio.str("browseId") != delTitulo.str("browseId")) return null
        val destino = propio ?: delTitulo ?: return null
        val canal = destino.str("browseId")?.takeIf { it.startsWith("UC") && it.length > 2 } ?: return null
        val tipo = destino.obj("browseEndpointContextSupportedConfigs").obj("browseEndpointContextMusicConfig").str("pageType")
        if (tipo != "MUSIC_PAGE_TYPE_ARTIST") return null
        return ArtistaYt(nombre, canal, portada(fila.obj("thumbnail")?.let(::imagen), null))
    }

    private fun aAlbum(t: JsonObject): ListaYt? {
        val browse = t.obj("navigationEndpoint").obj("browseEndpoint").str("browseId")?.takeIf { it.startsWith("MPREb") } ?: return null
        val subtitulo = texto(t["subtitle"]).orEmpty()
        return ListaYt(
            id = primerTexto(t, "playlistId") ?: browse,
            titulo = texto(t["title"]) ?: return null,
            autor = subtitulo,
            portada = portada(imagen(t), null),
            album = browse,
            anio = ANIO.find(subtitulo)?.value,
        )
    }

    /** La página de un artista por su canal. null = falló. */
    private fun artistaCrudo(canal: String): PaginaArtista? {
        val p = pedir(canal) ?: return null
        val h = encabezado(p) ?: return null
        val nombre = texto(h["title"]) ?: return null
        // Canciones principales: las de su primera repisa. Si tiene "Ver todo", aquí solo se lee la primera página
        // de esa lista (para abrir rápido); el resto lo pide la pantalla con cancionesTodas.
        val repisa = buscarTodas(p, "musicShelfRenderer").firstOrNull()
        val principales = repisa?.let { cancionesDe(it) }.orEmpty()
        val listaCanciones = repisa?.let { primerTexto(it, "browseId") }?.takeIf { it.startsWith("VL") }?.removePrefix("VL")
        val todas = listaCanciones?.let { lista(it, 200)?.canciones }
        val albumes = mutableListOf<ListaYt>()
        val sencillos = mutableListOf<ListaYt>()
        val parecidos = mutableListOf<ArtistaYt>()
        buscarTodas(p, "musicCarouselShelfRenderer").forEach { c ->
            val titulo = normalTexto(buscarTodas(c, "musicCarouselShelfBasicHeaderRenderer").firstOrNull()?.let { texto(it["title"]) }.orEmpty())
            val tarjetas = buscarTodas(c, "musicTwoRowItemRenderer")
            when {
                titulo.contains("sencillo") || titulo.contains("single") ->
                    tarjetas.mapNotNullTo(sencillos, ::aAlbum)
                titulo.contains("album") -> tarjetas.mapNotNullTo(albumes, ::aAlbum)
                // Solo repisas de artistas de verdad (cada tarjeta abre un canal): fuera videos, playlists y presentaciones.
                titulo.contains("video") || titulo.contains("playlist") || titulo.contains("presentad") -> Unit
                tarjetas.isNotEmpty() && tarjetas.all { aArtista(it) != null } ->
                    tarjetas.mapNotNullTo(parecidos) { aArtista(it) }
            }
        }
        val radio = buscarTodas(h, "watchPlaylistEndpoint").mapNotNull { it.str("playlistId") }.firstOrNull { it.startsWith("RD") }
        return PaginaArtista(
            nombre = nombre,
            canal = canal,
            foto = imagen(h)?.let { portada(it, null) },
            canciones = (todas ?: principales).ifEmpty { principales },
            listaCanciones = listaCanciones,
            albumes = albumes.distinctBy { it.album },
            sencillos = sencillos.distinctBy { it.album },
            parecidos = parecidos.filter { it.canal != canal }.distinctBy { it.canal },
            radio = radio,
        )
    }

    /** El artista que mejor corresponde a un nombre (para abrir su página cuando solo sabemos cómo se llama). */
    private fun buscarArtistaCrudo(nombre: String): ArtistaYt? =
        llamar("search", "buscar artista «$nombre»") {
            put("query", nombre)
            put("params", SOLO_ARTISTAS)
        }?.let { r -> artistaPorNombre(r, nombre) }

    internal fun artistaPorNombre(r: JsonObject, nombre: String): ArtistaYt? =
        buscarTodas(r, "musicResponsiveListItemRenderer").mapNotNull(::aArtista)
            .filter { mismoNombre(it.nombre, nombre) }.distinctBy { it.canal }
            // Dos que solo cambian en acentos: gana el que está escrito igual. Si siguen siendo dos, no se adivina.
            .let { l -> l.singleOrNull() ?: l.singleOrNull { it.nombre.trim().equals(nombre.trim(), ignoreCase = true) } }

    // Sin acentos ni mayúsculas (los archivos suelen decir "Jose Jose"), pero con sus signos: "HOLA!" no es "hola".
    internal fun mismoNombre(a: String, b: String) = sinAcentos(a) == sinAcentos(b)

    private fun sinAcentos(t: String) = java.text.Normalizer.normalize(t.trim(), java.text.Normalizer.Form.NFD)
        .replace(ACENTOS, "").lowercase()
    private val ACENTOS = Regex("\\p{Mn}+")

    /** Lo que alguien teclea a mano ("peso plu"): el nombre completo o, si no, el primero que tenga todas sus palabras. */
    internal fun artistaEscrito(r: JsonObject, texto: String): ArtistaYt? {
        val todos = buscarTodas(r, "musicResponsiveListItemRenderer").mapNotNull(::aArtista)
        return todos.firstOrNull { mismoNombre(it.nombre, texto) } ?: todos.firstOrNull { coincideBusqueda(it.nombre, texto) }
    }

    // Un fallo de red o un perfil sin canciones no justifican cambiar de canal.
    internal fun resolverPerfil(
        seleccionado: ArtistaYt,
        buscar: (String) -> ArtistaYt? = ::buscarArtista,
        cargar: (String) -> PaginaArtista? = ::artista,
    ): PaginaArtista? {
        val canal = seleccionado.canal.ifBlank { buscar(seleccionado.nombre)?.canal.orEmpty() }
        if (canal.isBlank()) return null
        return cargar(canal)?.takeIf {
            it.canal == canal && mismoNombre(it.nombre, seleccionado.nombre)
        }
    }

    /** Lo demás que encuentra una búsqueda: artistas, álbumes y playlists (las canciones van aparte, con filtro). */
    data class Varios(val artistas: List<ArtistaYt>, val albumes: List<ListaYt>, val listas: List<ListaYt>)

    private fun buscarVariosCrudo(texto: String, completo: Boolean = false): Varios? =
        llamar("search", "buscar «$texto» (todo)") { put("query", texto) }?.let { variosDe(it, completo) }

    private fun variosDe(r: JsonObject, completo: Boolean): Varios {
            // El "resultado principal" (la tarjeta grande de arriba) va PRIMERO: si buscas a un artista, YouTube Music lo
            // pone ahí y no lo repite en la lista; al final se cortaba con el límite de 6 (Vicente Fernández no salía).
            val filas = buscarTodas(r, "musicCardShelfRenderer") + buscarTodas(r, "musicResponsiveListItemRenderer")
            val artistas = mutableListOf<ArtistaYt>()
            val albumes = mutableListOf<ListaYt>()
            val listas = mutableListOf<ListaYt>()
            filas.forEach { f ->
                aArtista(f)?.let {
                    artistas += it
                    return@forEach
                }
                val nombre = texto(f["title"]) ?: f.arr("flexColumns")?.firstOrNull()?.let { texto(it.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text")) } ?: return@forEach
                val propio = f.obj("navigationEndpoint").obj("browseEndpoint")
                val delTitulo = ((f["title"] as? JsonObject)?.let { runs(it) }
                    ?: f.arr("flexColumns")?.firstOrNull()?.let { col -> runs(col.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text")) })
                    .orEmpty()
                    .firstOrNull { r -> browseDe(r) != null && r.str("text")?.trim() == nombre.trim() }
                    ?.obj("navigationEndpoint").obj("browseEndpoint")
                val destino = propio ?: delTitulo ?: return@forEach
                val browse = destino.str("browseId") ?: return@forEach
                val detalle = f.arr("flexColumns")?.getOrNull(1)?.let { texto(it.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text")) }
                    ?: texto(f["subtitle"]).orEmpty()
                // La foto de la fila misma (la tarjeta trae dentro canciones con sus portadas: no tomar esas).
                val img = portada(imagen(f.obj("thumbnail") ?: f), null)
                when {
                    browse.startsWith("MPREb") -> albumes += ListaYt(
                        id = primerTexto(f, "playlistId") ?: browse, titulo = nombre, autor = detalle, portada = img,
                        album = browse, anio = ANIO.find(detalle)?.value,
                    )
                    browse.startsWith("VL") -> listas += ListaYt(id = browse.removePrefix("VL"), titulo = nombre, autor = detalle, portada = img)
                }
            }
            val v = Varios(artistas.distinctBy { it.canal }, albumes.distinctBy { it.album }, listas.distinctBy { it.id })
            return if (completo) v else Varios(v.artistas.take(6), v.albumes.take(8), v.listas.take(8))
        }

    // ── Estados de ánimo y géneros ──

    /** Nombre (como lo muestra YouTube Music, en español) → params de su página. Se pide una vez por sesión. */
    private val animos = ConcurrentHashMap<String, String>()

    private fun cargarAnimos() {
        if (animos.isNotEmpty()) return
        val pagina = pedir(ANIMOS) ?: return
        buscarTodas(pagina, "musicNavigationButtonRenderer").forEach { b ->
            val nombre = texto(b["buttonText"]) ?: return@forEach
            val params = b.obj("clickCommand").obj("browseEndpoint").str("params") ?: return@forEach
            animos[normalTexto(nombre)] = params
        }
    }

    /**
     * Las playlists de un estado de ánimo o género por su nombre en Foster ("Fiesta", "Corridos tumbados"…). Si YouTube
     * Music no tiene uno con ese nombre (o parecido), null: entra la búsqueda de siempre.
     */
    private fun listasDeAnimoCrudo(nombre: String): List<ListaYt>? {
        cargarAnimos()
        val n = normalTexto(nombre)
        val params = animos[n] ?: animos.entries.firstOrNull { (k, _) -> k.contains(n) || n.contains(k) }?.value ?: return null
        return listas(ANIMO, params)
    }
    // ── YouTube normal (no Music): para "Más de YouTube" en la búsqueda ──

    private fun buscarYoutubeCrudo(texto: String, token: String? = null): ResultadosBusqueda? = try {
        NewPipeYt.asegurarInicio()
        val datos = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", YoutubeParsingHelper.getClientVersion())
                    put("hl", "es-419")
                    put("gl", "MX")
                }
            }
            if (token == null) {
                put("query", texto)
                put("params", "EgIQAQ==")  // solo videos
            } else put("continuation", token)
        }
        val r = NewPipe.getDownloader().postWithContentTypeJson(
            "https://www.youtube.com/youtubei/v1/search?prettyPrint=false", YoutubeParsingHelper.getYouTubeHeaders(), datos.toString().toByteArray(),
        )
        if (r.responseCode() !in 200..299) {
            EstadoFuentes.mal(EstadoFuentes.Fuente.INNERTUBE, "YouTube: HTTP ${r.responseCode()}")
            null
        } else {
            val j = json.parseToJsonElement(r.responseBody())
            EstadoFuentes.bien(EstadoFuentes.Fuente.INNERTUBE)
            val otros = buscarTodas(j, "videoRenderer").mapNotNull { v ->
                val vid = v.str("videoId") ?: return@mapNotNull null
                val canalRuns = runs(v["ownerText"]).ifEmpty { runs(v["longBylineText"]) }
                val artista = YouTubeMusica.limpiarArtista(canalRuns.mapNotNull { it.str("text") }.joinToString(""))
                val titulo = texto(v["title"]) ?: return@mapNotNull null
                Recomendacion(
                    clave = "yt:$vid",
                    titulo = YouTubeMusica.limpiarTitulo(titulo, artista),
                    artista = artista,
                    duracion = segundos(texto(v["lengthText"])),
                    portada = "https://i.ytimg.com/vi/$vid/maxresdefault.jpg",
                    ytId = vid,
                    canal = canalRuns.firstNotNullOfOrNull { browseDe(it) }?.takeIf { it.startsWith("UC") },
                )
            }.distinctBy { it.ytId }
            val siguiente = buscarTodas(j, "continuationItemRenderer")
                .firstNotNullOfOrNull { it.obj("continuationEndpoint").obj("continuationCommand").str("token") }
            ResultadosBusqueda(otros = otros, paginas = siguiente?.let {
                mapOf(GrupoBusqueda.OTROS to PasoBusqueda(it))
            }.orEmpty())
        }
    } catch (e: Throwable) {
        android.util.Log.w("Foster", "InnerTube: buscar en YouTube falló", e)
        EstadoFuentes.mal(EstadoFuentes.Fuente.INNERTUBE, "YouTube: ${e.javaClass.simpleName}")
        null
    }

    /** La letra de YouTube Music de una canción (pestaña "Letra"; casi siempre sin sincronizar). null = no tiene. */
    fun letra(vid: String): String? = seguro("letra") {
        val r = siguiente(vid) ?: return@seguro null
        val pestana = buscarTodas(r, "browseEndpoint").mapNotNull { it.str("browseId") }.firstOrNull { it.startsWith("MPLYt") } ?: return@seguro null
        pedir(pestana)?.let { p -> buscarTodas(p, "musicDescriptionShelfRenderer").firstOrNull()?.let { texto(it["description"]) } }
            ?.trim()?.takeIf { it.isNotBlank() }
    }

    /**
     * El video con más vida de una canción, para sus comentarios: si es la versión "de audio" (las de "- Topic", casi
     * siempre sin comentarios), su videoclip ligado (el "Canción | Video" de YouTube Music). Si ya es un video, ella misma.
     * "" = solo existe la de audio; null = falló. Se pide una vez por canción: lo necesitan a la vez el botón de video y los
     * comentarios, y cada quien por su lado eran dos pedidos iguales con cada canción.
     */
    fun videoclipDe(vid: String): String? = videoclips.traer(vid) { pedirVideoclip(vid) }

    private val videoclips = UnaSolaVez<String>()

    private fun pedirVideoclip(vid: String): String? = seguro("videoclip") {
        val r = llamar("next", "videoclip de $vid") {
            put("videoId", vid)
            // Con su radio: así YouTube Music manda la cola, y ahí viene la canción con su contraparte (como ytmusicapi).
            put("playlistId", "RDAMVM$vid")
            put("isAudioOnly", false)
            put("enablePersistentPlaylistPanel", true)
        } ?: return@seguro null
        val tipo = { p: JsonObject -> primerTexto(p, "musicVideoType") }
        // La que suena va primero; si tiene las dos versiones, vienen juntas en una "envoltura" (principal + contraparte).
        val envoltura = buscarTodas(r, "playlistPanelVideoWrapperRenderer").firstOrNull { e ->
            e.obj("primaryRenderer").obj("playlistPanelVideoRenderer").str("videoId") == vid ||
                (e.arr("counterpart")?.firstOrNull()).obj("counterpartRenderer").obj("playlistPanelVideoRenderer").str("videoId") == vid
        }
        val opciones = if (envoltura != null) listOfNotNull(
            envoltura.obj("primaryRenderer").obj("playlistPanelVideoRenderer"),
            (envoltura.arr("counterpart")?.firstOrNull()).obj("counterpartRenderer").obj("playlistPanelVideoRenderer"),
        ) else listOfNotNull(buscarTodas(r, "playlistPanelVideoRenderer").firstOrNull { it.str("videoId") == vid })
        opciones.firstOrNull { it.str("videoId") != null && tipo(it) != "MUSIC_VIDEO_TYPE_ATV" }?.str("videoId").orEmpty()
    }

    fun buscarYoutube(texto: String, cuantos: Int = 15): List<Recomendacion>? = seguro("buscarYoutube") { buscarYoutubeCrudo(texto)?.otros?.take(cuantos) }

    /** La foto de un artista: la de su página de YouTube Music. "" = no tiene; null = falló. */
    fun fotoDeArtista(canal: String): String? = seguro("fotoDeArtista") {
        pedir(canal)?.let { p -> encabezado(p)?.let { h -> imagen(h)?.let { portada(it, null) } }.orEmpty() }
    }

    // ── Lo que usa Foster: nunca lanza (si YouTube responde algo raro, null y entra el respaldo) ──
    fun buscar(texto: String, filtro: String = SOLO_CANCIONES, cuantas: Int = 10): List<Recomendacion>? = seguro("buscar") { buscarCrudo(texto, filtro, cuantas) }
    fun sugerencias(texto: String): List<String>? = seguro("sugerencias") { sugerenciasCrudo(texto) }
    fun radio(vid: String, cuantas: Int = 40): List<Recomendacion>? = seguro("radio") { radioCrudo(vid, cuantas) }
    fun radioDeLista(primera: String, lista: String, cuantas: Int = 50): List<Recomendacion>? = seguro("radioDeLista") { radioDeListaCrudo(primera, lista, cuantas) }
    /** De quién es una canción. null = falló o no lo dice. */
    fun artistaDe(vid: String): String? = seguro("artistaDe") { artistaDeCrudo(vid) }
    fun relacionadas(vid: String): List<Recomendacion>? = seguro("relacionadas") { relacionadasCrudo(vid) }
    fun lista(id: String, cuantas: Int = 50): ListaYt? = seguro("lista") { listaCrudo(id, cuantas) }
    fun album(browseId: String): ListaYt? = seguro("album") { albumCrudo(browseId) }
    fun listas(browseId: String, params: String? = null): List<ListaYt>? = seguro("listas") { listasCrudo(browseId, params) }
    fun buscarListas(texto: String, cuantas: Int): List<ListaYt>? = seguro("buscarListas") { buscarListasCrudo(texto, cuantas) }
    fun artista(canal: String): PaginaArtista? = seguro("artista") { artistaCrudo(canal) }
    fun cancionesTodas(id: String, tope: Int = 2000, alPaso: (List<Recomendacion>) -> Unit = {}): List<Recomendacion>? =
        seguro("cancionesTodas") { cancionesTodasCrudo(id, tope, alPaso) }
    fun buscarArtista(nombre: String): ArtistaYt? = seguro("buscarArtista") { buscarArtistaCrudo(nombre) }

    /** Para una barra de búsqueda: ver [artistaEscrito]. */
    fun buscarArtistaEscrito(texto: String): ArtistaYt? = seguro("buscarArtistaEscrito") {
        llamar("search", "buscar artista «$texto»") {
            put("query", texto)
            put("params", SOLO_ARTISTAS)
        }?.let { artistaEscrito(it, texto) }
    }

    /**
     * Como [buscarArtista], pero dice si YouTube contestó: (true, null) = contestó y no hay tal artista; (false, null) =
     * no se pudo preguntar. Sirve para recordar "no tiene" sin confundirlo con una falla de red.
     */
    fun buscarArtistaRespondio(nombre: String): Pair<Boolean, ArtistaYt?> = seguro("buscarArtista") {
        val r = llamar("search", "buscar artista «$nombre»") {
            put("query", nombre)
            put("params", SOLO_ARTISTAS)
        } ?: return@seguro false to null
        true to artistaPorNombre(r, nombre)
    } ?: (false to null)
    fun buscarVarios(texto: String): Varios? = seguro("buscarVarios") { buscarVariosCrudo(texto) }
    fun listasDeAnimo(nombre: String): List<ListaYt>? = seguro("listasDeAnimo") { listasDeAnimoCrudo(nombre) }

    private inline fun <T> seguro(que: String, bloque: () -> T?): T? = try {
        bloque()
    } catch (e: Throwable) {
        android.util.Log.w("Foster", "InnerTube: $que no se pudo leer", e)
        EstadoFuentes.mal(EstadoFuentes.Fuente.INNERTUBE, "$que: ${e.javaClass.simpleName}")
        null
    }

}
