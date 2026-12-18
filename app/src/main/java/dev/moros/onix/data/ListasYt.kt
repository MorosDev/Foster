package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.io.File
import java.net.URLEncoder

/** Una playlist de YouTube (de YouTube Music o de la comunidad) con sus canciones. */
@Serializable
data class ListaYt(
    /** ID de la lista de YouTube (sin el "VL" del principio). */
    val id: String,
    val titulo: String,
    val autor: String = "",
    val portada: String? = null,
    val canciones: List<Recomendacion> = emptyList(),
    /** Vistas y número de canciones, si YouTube los da en la búsqueda (si no, no se muestran). */
    val vistas: Long? = null,
    val total: Int? = null,
    /** Si es un álbum de YouTube Music: su "MPREb…" (para abrirlo con [InnerTube.album]) y su año. */
    val album: String? = null,
    val anio: String? = null,
) {
    /** Link para descargarla completa (se crea su carpeta y su playlist vinculada). */
    val url: String get() = "https://www.youtube.com/playlist?list=$id"
}

/** Una sección de Explorar que se arma buscando playlists por nombre. */
data class Categoria(
    val clave: String,
    val titulo: String,
    val detalle: String,
    val consultas: List<String>,
    /** Buscar primero las playlists de la comunidad de YouTube Music (las que arman otras personas). */
    val comunidadPrimero: Boolean = false,
    /** Página de YouTube Music que se lee tal cual con [InnerTube] ("animo" = la de su estado de ánimo o género). */
    val pagina: String? = null,
)

object Categorias {
    val RANKINGS = Categoria(
        "rankings", "Rankings", "Lo más escuchado ahora",
        listOf("Top 100 México", "Top canciones México", "Top 100 Global", "Éxitos de hoy México"),
        pagina = InnerTube.RANKINGS,
    )
    val LANZAMIENTOS = Categoria(
        "lanzamientos", "Nuevos lanzamientos", "Lo que acaba de salir",
        listOf("Lanzamientos nuevos de la semana", "Novedades música latina", "Nuevos lanzamientos regional mexicano"),
        pagina = InnerTube.LANZAMIENTOS,
    )
    val TENDENCIAS = Categoria(
        "tendencias", "Nuevos éxitos y tendencias", "Playlists de YouTube Music",
        listOf("Éxitos del momento México", "Tendencias México"),
    )

    /** Estados de ánimo y momentos: nombre que se ve → lo que se busca en YouTube. */
    val MOMENTOS = listOf(
        "Concentración" to "música para concentrarse", "Dormir" to "música para dormir",
        "Ejercicio" to "música para entrenar", "Energía" to "música con energía",
        "Fiesta" to "música para fiesta", "Gaming" to "música para jugar videojuegos",
        "Para el camino" to "música para viajar en carretera", "Para sentirse bien" to "música para sentirse bien",
        "Relajarse" to "música relajante", "Romance" to "música romántica en español",
        "Tristeza" to "música triste en español", "Fin de semana" to "música para el fin de semana",
    )

    /** Géneros. */
    val GENEROS = listOf(
        "Regional mexicano" to "regional mexicano éxitos", "Corridos tumbados" to "corridos tumbados",
        "Rap en español" to "rap en español", "Hip hop" to "hip hop", "Reggaetón" to "reggaetón éxitos",
        "Trap latino" to "trap latino", "Rock en español" to "rock en español", "Pop latino" to "pop latino",
        "Cumbia" to "cumbia", "Banda" to "banda sinaloense", "R&B" to "r&b", "Metal" to "metal",
    )

    private val TODOS = (MOMENTOS + GENEROS).toMap()

    /**
     * Playlists de la comunidad (las arman otras personas), buscadas con tus artistas más escuchados para que sean
     * de lo tuyo. Sin artistas todavía: unas generales.
     */
    fun comunidad(artistas: List<String>) = Categoria(
        "comunidad", "De la comunidad", "Playlists que arman otras personas",
        // Tus artistas y, para variar, "<artista> mix" de los dos primeros (salen otras listas).
        (artistas.take(6) + artistas.take(2).map { "$it mix" })
            .ifEmpty { listOf("Éxitos en español", "Corridos tumbados", "Rap mexicano", "Reggaetón", "Rock en español") },
        comunidadPrimero = true,
    )

    /** Lo que se busca en YouTube para un ánimo o género ("Fiesta" → "música para fiesta"). */
    fun termino(nombre: String): String = TODOS[nombre] ?: nombre

    /**
     * El mismo ánimo pero en TUS géneros (los de la bienvenida): "música para fiesta corridos". Sirve para saber qué
     * de lo tuyo encaja en ese momento sin etiquetas de nadie. Sin géneros elegidos: null.
     */
    fun deAnimoTuyo(nombre: String, generos: List<String>): Categoria? {
        val g = generos.take(2).ifEmpty { return null }
        return Categoria("animo-tuyo:$nombre:" + g.joinToString("+"), nombre, "Playlists de YouTube", g.map { termino(nombre) + " " + it.lowercase() })
    }

    fun deAnimo(nombre: String) = Categoria("animo:$nombre", nombre, "Playlists de YouTube", listOf(TODOS[nombre] ?: nombre), pagina = "animo")

    /** Los que más abres (para "Para ti"), guardados en SharedPreferences. */
    fun masUsados(context: android.content.Context): List<String> {
        val sp = context.getSharedPreferences("animos", android.content.Context.MODE_PRIVATE)
        return TODOS.keys.map { it to sp.getInt(it, 0) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(4)
    }

    fun usar(context: android.content.Context, nombre: String) {
        val sp = context.getSharedPreferences("animos", android.content.Context.MODE_PRIVATE)
        sp.edit().putInt(nombre, sp.getInt(nombre, 0) + 1).apply()
    }
}

/**
 * Busca playlists en YouTube con el yt-dlp de la app (sin APIs): primero las de YouTube Music ("featured playlists"),
 * si no hay, las de la comunidad. Cada playlist se lee con sus primeras 50 canciones. Todo se guarda 24 h en
 * `filesDir/listas-yt.json` porque cada lectura tarda unos segundos en el celular.
 * Nada de esto está probado contra YouTube: si una búsqueda no da nada, su sección simplemente no sale.
 */
object ListasYt {
    private const val UN_DIA = 24 * 60 * 60 * 1000L
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val candado = Mutex()

    @Serializable
    private data class Guardada(val cuando: Long, val listas: List<ListaYt>)

    @Volatile private var cache: MutableMap<String, Guardada>? = null

    /** Lee la caché del archivo fuera de la pantalla (al abrir la app), para que [pedir] ya no toque el disco. */
    suspend fun precargar(context: Context) {
        withContext(Dispatchers.IO) { runCatching { leerCache(context.applicationContext) } }
    }

    private fun archivo(context: Context) = File(context.filesDir, "listas-yt-3.json")  // "-3": desde que todo sale de YouTube Music (portadas de álbum)

    private fun leerCache(context: Context): MutableMap<String, Guardada> =
        cache ?: (runCatching { json.decodeFromString<Map<String, Guardada>>(archivo(context).readText()) }.getOrNull()
            .orEmpty().toMutableMap()).also { cache = it }

    /** Lo guardado de una categoría, al instante (aunque sea viejo). */
    fun guardadas(context: Context, cat: Categoria): List<ListaYt>? = runCatching { leerCache(context)[cat.clave]?.listas }.getOrNull()

    private fun JsonObject.texto(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun entradas(o: JsonObject?): List<JsonObject> = (o?.get("entries") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    /** [fondo] = lo pide Foster solo (espera su turno); false = lo pediste tú (abrir una playlist): de inmediato. */
    private suspend fun leer(context: Context, url: String, items: String, fondo: Boolean = true): JsonObject? {
        val trabajo: suspend () -> JsonObject? = {
            withContext(Dispatchers.IO) {
                runCatching { YtDlp.leerJson(context, url, "--flat-playlist" to null, "-I" to items) }
                    .onFailure { android.util.Log.e("Foster", "Listas: no se pudo leer $url", it) }
                    .getOrNull()
            }
        }
        return if (fondo) YtDlp.deFondo(trabajo) else trabajo()
    }

    /** El ID de lista de una entrada de búsqueda (sirve para "VL…", "playlist?list=…" o "watch?…&list=…"). */
    private fun idDeLista(e: JsonObject): String? {
        val url = e.texto("url") ?: e.texto("webpage_url") ?: ""
        Regex("[?&]list=([A-Za-z0-9_-]+)").find(url)?.let { return it.groupValues[1] }
        Regex("/browse/VL([A-Za-z0-9_-]+)").find(url)?.let { return it.groupValues[1] }
        val id = e.texto("id") ?: return null
        return when {
            id.startsWith("VL") -> id.removePrefix("VL")
            id.startsWith("PL") || id.startsWith("RD") || id.startsWith("OLAK") -> id
            else -> null
        }
    }

    /** La playlist tal como sale en una búsqueda: nombre, autor y portada (sin canciones todavía). */
    private fun deBusqueda(e: JsonObject): ListaYt? {
        val id = idDeLista(e) ?: return null
        val portada = (e["thumbnails"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.texto("url") }?.lastOrNull()
        return ListaYt(
            id = id,
            titulo = e.texto("title") ?: return null,
            autor = YouTubeMusica.limpiarArtista(e.texto("channel") ?: e.texto("uploader") ?: ""),
            portada = portada,
            vistas = (e["view_count"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull(),
            total = (e["playlist_count"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull(),
        )
    }

    /**
     * Playlists para una búsqueda. Primero YouTube con el filtro "solo playlists" (es la que sí da resultados con
     * nombre y portada en una sola llamada); si no da nada, YouTube Music (comunidad y destacadas).
     */
    private suspend fun buscar(context: Context, consulta: String, cuantas: Int, comunidadPrimero: Boolean = false): List<ListaYt> {
        val q = URLEncoder.encode(consulta, "UTF-8")
        val youtube = "https://www.youtube.com/results?search_query=$q&sp=EgIQAw%3D%3D"
        val comunidad = "https://music.youtube.com/search?q=$q#community+playlists"
        val destacadas = "https://music.youtube.com/search?q=$q#featured+playlists"
        // Primero NewPipe (rápido): playlists de YouTube Music y de YouTube, en el mismo orden de preferencia.
        // Comunidad: primero la búsqueda de playlists de YouTube Music tal cual (InnerTube).
        if (comunidadPrimero) {
            val r = YtDlp.deFondo { withContext(Dispatchers.IO) { InnerTube.buscarListas(consulta, cuantas) } }.orEmpty()
            if (r.isNotEmpty()) return r
        }
        val filtros = if (comunidadPrimero) listOf(NewPipeYt.PLAYLISTS_MUSICA, NewPipeYt.PLAYLISTS) else listOf(NewPipeYt.PLAYLISTS, NewPipeYt.PLAYLISTS_MUSICA)
        for (filtro in filtros) {
            val r = YtDlp.deFondo { withContext(Dispatchers.IO) { NewPipeYt.buscarListas(consulta, filtro, cuantas) } }
                .orEmpty().filter { (it.total ?: MIN_MIX) >= MIN_MIX }
            if (r.isNotEmpty()) return r
        }
        for (url in if (comunidadPrimero) listOf(comunidad, youtube) else listOf(youtube, comunidad, destacadas)) {
            val r = entradas(leer(context, url, "1:$cuantas")).mapNotNull(::deBusqueda)
            // Las que YouTube ya dice que tienen menos de 20 ni se leen.
            val r2 = r.filter { (it.total ?: MIN_MIX) >= MIN_MIX }
            if (r2.isNotEmpty()) return r2
        }
        return emptyList()
    }

    // ── Estado que ve la pantalla (se llena poco a poco y no se pierde al salir de la sección) ──

    /** Lo que hay de cada categoría (por su clave). Es estado de Compose: la pantalla se actualiza sola. */
    val estado = androidx.compose.runtime.mutableStateMapOf<String, List<ListaYt>>()
    /** La playlist que se está terminando de leer para abrirla (para mostrar el círculo en su tarjeta). */
    var abriendo by androidx.compose.runtime.mutableStateOf<String?>(null)
    private val alcance = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    // El límite se comparte entre categorías, incluso si cambias de momento rápidamente.
    private val turnosListas = kotlinx.coroutines.sync.Semaphore(3)
    private val corriendo = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** ¿Se está pidiendo esa categoría ahora? */
    fun cargando(clave: String): Boolean = clave in corriendo
    private val cambios = Mutex()

    /**
     * Pide una categoría. Trabaja aparte de la pantalla (si sales y vuelves, sigue donde iba). Primero salen las
     * playlists con su nombre y portada (una búsqueda, unos segundos); luego se van leyendo sus canciones de 2 en 2.
     */
    fun pedir(context: Context, cat: Categoria, forzar: Boolean = false) {
        val ctx = context.applicationContext
        val guardada = runCatching { leerCache(ctx)[cat.clave] }.getOrNull()
        // Lo guardado por versiones viejas podía traer listas de menos de 20: esas ya no salen.
        if (guardada != null && estado[cat.clave] == null) estado[cat.clave] = guardada.listas.filter { it.canciones.isEmpty() || it.canciones.size >= MIN_MIX }
        // La comunidad guardada con 1 o 2 listas (se cayeron las demás al leerlas) se vuelve a pedir.
        val pocas = cat.comunidadPrimero && (guardada?.listas?.size ?: 0) < 3
        if (!forzar && !pocas && guardada != null && System.currentTimeMillis() - guardada.cuando < UN_DIA) return
        if (!corriendo.add(cat.clave)) return
        alcance.launch {
            try {
                llenar(ctx, cat)
            } finally {
                corriendo.remove(cat.clave)
            }
        }
    }

    private suspend fun llenar(context: Context, cat: Categoria) {
        if (!hayInternet(context)) { if (estado[cat.clave] == null) estado[cat.clave] = emptyList(); return }
        // Rankings, lanzamientos y ánimos: primero la página de YouTube Music tal cual (InnerTube); si falla o trae
        // muy poco, la búsqueda por nombre de siempre.
        val deYtMusic = when (val pg = cat.pagina) {
            null -> null
            "animo" -> YtDlp.deFondo { withContext(Dispatchers.IO) { InnerTube.listasDeAnimo(cat.titulo) } }
            else -> YtDlp.deFondo { withContext(Dispatchers.IO) { InnerTube.listas(pg) } }
        }?.takeIf { it.size >= 2 }?.take(10)
        val encontradas = deYtMusic ?: coroutineScope { cat.consultas.map { c -> async { buscar(context, c, if (cat.comunidadPrimero) 5 else 4, cat.comunidadPrimero) } }.awaitAll() }
            .flatten().distinctBy { it.id }.take(if (cat.comunidadPrimero) 16 else 8)
        if (encontradas.isEmpty()) {
            if (estado[cat.clave] == null) estado[cat.clave] = emptyList()
            return
        }
        val previas = estado[cat.clave].orEmpty().associateBy { it.id }
        // La primera vez (sin nada guardado) salen de una los nombres y portadas; si ya había algo, no se toca lo que
        // ves hasta el final: nada aparece y desaparece mientras miras.
        if (previas.isEmpty()) cambios.withLock { estado[cat.clave] = encontradas }
        // Las canciones de cada una, en su turno (de fondo); las que no se pueden leer se quitan, todo junto al final.
        // De 3 en 3 (antes todas a la vez: con 16 de la comunidad el freno de YouTube tumbaba casi todas y quedaba 1).
        val leidas = coroutineScope {
            encontradas.filter { previas[it.id]?.canciones.isNullOrEmpty() }.map { l ->
                async { turnosListas.withPermit { l.id to leerLista(context, l.id) } }
            }.awaitAll().toMap()
        }
        val finales = encontradas.mapNotNull { l ->
            previas[l.id]?.takeIf { it.canciones.isNotEmpty() }
                ?: leidas[l.id]?.let { llena -> llena.copy(portada = l.portada ?: llena.portada, vistas = l.vistas, total = l.total ?: llena.total) }
        }
        cambios.withLock { estado[cat.clave] = finales }
        val listas = estado[cat.clave].orEmpty().filter { it.canciones.isNotEmpty() }
        if (listas.isNotEmpty()) {
            candado.withLock {
                val m = leerCache(context)
                m[cat.clave] = Guardada(System.currentTimeMillis(), listas)
                runCatching { archivo(context).writeText(json.encodeToString(m.toMap())) }
            }
        }
    }

    /** Termina de leer una playlist que salió en la búsqueda sin canciones (al abrirla). */
    suspend fun completar(context: Context, l: ListaYt): ListaYt? {
        if (l.canciones.isNotEmpty()) return l
        abriendo = l.id
        try {
            // Un álbum de YouTube Music se abre por su página (canciones en orden, portada y año).
            l.album?.let { alb -> withContext(Dispatchers.IO) { InnerTube.album(alb) } }?.let { llena ->
                cambios.withLock { estado.keys.toList().forEach { k -> estado[k] = estado[k].orEmpty().map { if (it.id == l.id) llena else it } } }
                return llena
            }
            return leerLista(context, l.id, fondo = false)?.let { it.copy(portada = l.portada ?: it.portada, vistas = l.vistas, total = l.total ?: it.total) }?.also { llena ->
                cambios.withLock {
                    estado.keys.toList().forEach { k -> estado[k] = estado[k].orEmpty().map { if (it.id == l.id) llena else it } }
                }
            }
        } finally {
            if (abriendo == l.id) abriendo = null
        }
    }

    /** Lee una playlist con sus primeras [cuantas] canciones. */
    suspend fun leerLista(context: Context, id: String, cuantas: Int = 50, fondo: Boolean = true): ListaYt? {
        // Primero NewPipe (rápido, sin Python); si no da nada, yt-dlp como siempre.
        // Orden: YouTube Music (InnerTube: artista correcto, portadas de álbum) → NewPipe → yt-dlp.
        val rapida: suspend () -> ListaYt? = {
            withContext(Dispatchers.IO) {
                InnerTube.lista(id, cuantas + 10)?.takeIf { it.canciones.size >= MIN_MIX } ?: NewPipeYt.lista(id, cuantas + 10)
            }
        }
        (if (fondo) YtDlp.deFondo(rapida) else rapida())?.let { l ->
            val buenas = l.canciones.filterNot { it.titulo.equals("[Deleted video]", true) || it.titulo.equals("[Private video]", true) }
            if (buenas.size >= MIN_MIX && l.titulo.isNotBlank()) {
                val canciones = buenas.take(cuantas)
                return l.copy(canciones = canciones, portada = l.portada ?: canciones.first().portada)
            }
        }
        val info = leer(context, "https://www.youtube.com/playlist?list=$id", "1:${cuantas + 10}", fondo) ?: return null
        val leidas = entradas(info).mapNotNull { e ->
            val vid = e.texto("id") ?: return@mapNotNull null
            val artista = YouTubeMusica.limpiarArtista(e.texto("channel") ?: e.texto("uploader") ?: "")
            val titulo = YouTubeMusica.limpiarTitulo(e.texto("title") ?: return@mapNotNull null, artista)
            if (titulo.equals("[Deleted video]", true) || titulo.equals("[Private video]", true)) return@mapNotNull null
            Recomendacion(
                "yt:$vid", titulo, artista, (e["duration"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0,
                "https://i.ytimg.com/vi/$vid/maxresdefault.jpg", null, vid, e.texto("channel_id"),
            )
        }
        // Menos de 20 no es una playlist: se descarta. Máximo 50 (se leen 10 de más por las borradas).
        if (leidas.size < MIN_MIX) return null
        val canciones = leidas.take(cuantas)
        val portada = (info["thumbnails"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.texto("url") }?.lastOrNull()
            ?: canciones.first().portada
        return ListaYt(
            id = id,
            titulo = info.texto("title") ?: return null,
            autor = YouTubeMusica.limpiarArtista(info.texto("uploader") ?: info.texto("channel") ?: ""),
            portada = portada,
            canciones = canciones,
            total = (info["playlist_count"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull(),
        )
    }

}

/** Una playlist de YouTube como mix (se abre con la pantalla de playlist; suena sin descargar). */
fun ListaYt.comoMix(): Mix =
    Mix("ytpl:$id", titulo, autor.ifBlank { "Playlist" },
        canciones.mapNotNull { if (it.ytId != null) Remotas.registrar(it) else CancionesLocalesMix.de(it) })
