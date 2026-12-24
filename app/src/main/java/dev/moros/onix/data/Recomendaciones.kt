package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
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
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.URLEncoder

// ───────── Modelo común (sirve para YouTube Music y para Deezer) ─────────

/** Una canción recomendada que todavía no tienes. */
@Serializable
data class Recomendacion(
    /** Única entre proveedores: "yt:<id>" o "dz:<id>". */
    val clave: String,
    val titulo: String,
    val artista: String,
    /** Segundos (0 si no se sabe). */
    val duracion: Int = 0,
    val portada: String? = null,
    /** Vista previa de 30 s (solo Deezer la tiene). */
    val preview: String? = null,
    /** ID de YouTube: si existe, se descarga exactamente esa canción, sin buscar. */
    val ytId: String? = null,
    /** ID del canal de YouTube del artista (para su foto en "Artistas que te recomendamos"). */
    val canal: String? = null,
    /**
     * Los canales de TODOS sus artistas, en el mismo orden que los nombres de [artista] separados por ", "
     * (así lo arma InnerTube). Vacío si no se sabe (Deezer, cachés viejas, búsquedas de YouTube normal).
     */
    val canales: List<String> = emptyList(),
)

/** Lo que encontró una búsqueda en internet: arriba las canciones oficiales, abajo lo demás. */
data class ResultadosBusqueda(
    val canciones: List<Recomendacion> = emptyList(),
    val otros: List<Recomendacion> = emptyList(),
    /** Videos de YouTube Music (ahí están las canciones que no tienen versión de "canción", solo video). */
    val videos: List<Recomendacion> = emptyList(),
    /** Alguna de las búsquedas falló (no es lo mismo que "no hay resultados"): se avisa con Reintentar. */
    val fallo: Boolean = false,
    /** De YouTube Music (InnerTube): artistas, álbumes y playlists que coinciden. */
    val artistas: List<InnerTube.ArtistaYt> = emptyList(),
    val albumes: List<ListaYt> = emptyList(),
    val listas: List<ListaYt> = emptyList(),
    val paginas: Map<GrupoBusqueda, PasoBusqueda> = emptyMap(),
)

/** Una fila de recomendaciones: "Porque escuchas Clairo", "Más de Clairo"… */
@Serializable
data class FilaDescubrir(
    val titulo: String,
    val subtitulo: String,
    val canciones: List<Recomendacion>,
    /** La canción tuya de donde salió la radio (null en las de Deezer). */
    val semilla: String? = null,
    /** El artista de esa canción. */
    val artistaSemilla: String? = null,
    /** true = "Más de X" (el mismo artista de la semilla). */
    val delMismo: Boolean = false,
)

@Serializable
private data class CacheDescubrir(val cuando: Long, val semillas: List<String>, val filas: List<FilaDescubrir>)

// Respaldo para separar artistas cuando YouTube Music no los dio por separado.
private val SEPARA_ARTISTAS = Regex("\\s*(?:,|&|\\bfeat\\.?|\\bft\\.|\\bfeaturing\\b|\\s[xX]\\s|\\sy\\s|\\swith\\s)\\s*", RegexOption.IGNORE_CASE)

/**
 * Cada artista de una canción con su canal (si se sabe), para "Ir al artista" cuando son varios.
 * 1) Si YouTube Music dio los canales de todos: nombres separados por ", " emparejados con [canales] (respeta nombres
 *    como "Wisin & Yandel"). 2) Si no: se separa por comas, "&", "feat.", "ft.", " x ", " y ", "with"; el canal
 *    conocido ([canal]) va con el primero.
 */
fun artistasDe(artista: String, canal: String?, canales: List<String>): List<Pair<String, String?>> {
    val porComa = artista.split(", ").map { it.trim() }.filter { it.isNotBlank() }
    if (canales.isNotEmpty() && canales.size == porComa.size) return porComa.zip(canales).distinctBy { normalTexto(it.first) }
    val nombres = artista.split(SEPARA_ARTISTAS).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { normalTexto(it) }
    if (nombres.isEmpty()) return emptyList()
    return nombres.mapIndexed { i, n -> n to (if (i == 0) canal?.takeIf { it.isNotBlank() } else null) }
}

/** El artista principal: "Grupo Frontera, Grupo Firme" → "Grupo Frontera". */
fun artistaPrincipal(a: String): String = a.split(",", "&", " feat", " ft.", " x ")[0].trim()

/**
 * Cada artista de una canción por separado: "Rey Quinto, Peso Pluma" son dos. Se parte en comas, "&", " x " y
 * feat/ft, pero NO en " y ": hay grupos que lo llevan en el nombre ("Cornelio Vega y Su Dinastía").
 */
fun artistasDe(a: String): List<String> =
    a.split(SEPARA_COLABORACIONES).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { normalTexto(it) }

private val SEPARA_COLABORACIONES = Regex("\\s*(?:,|&|\\s[xX×]\\s|\\s(?:feat\\.?|ft\\.?|featuring)\\s)\\s*", RegexOption.IGNORE_CASE)

// Compiladas una sola vez: normalTexto se llama miles de veces (cada canción, cada recomendación).
private val normalizados = java.util.concurrent.ConcurrentHashMap<String, String>()
private val SIN_ACENTOS = Regex("\\p{Mn}+")
private val SIN_PARENTESIS = Regex("\\(.*?\\)|\\[.*?]")
private val SOLO_LETRAS = Regex("[^\\p{L}\\p{N}]")
private val EN_VIVO = Regex("en vivo|\\blive\\b|en directo", RegexOption.IGNORE_CASE)
private val QUITAR_VIVO = Regex("[(\\[].*?[)\\]]|-\\s*(en vivo|live).*", RegexOption.IGNORE_CASE)
private val TOPIC = Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE)
private val VEVO = Regex("VEVO$")
private val OFICIAL = Regex("\\s+(Official|Oficial)$", RegexOption.IGNORE_CASE)

/** Para comparar títulos/artistas sin acentos, mayúsculas ni lo que va entre paréntesis. */
fun normalTexto(t: String): String {
    // Los mismos títulos se comparan una y otra vez (cada fila, cada ✓): se recuerdan.
    normalizados[t]?.let { return it }
    if (normalizados.size > 20_000) normalizados.clear()
    return calcularNormal(t).also { normalizados[t] = it }
}

private fun calcularNormal(t: String): String {
    // NFKD: las letras "de adorno" de Unicode (𝓜𝓸𝓻𝓸𝓼, ＭＯＲＯＳ, ᴍᴏʀᴏꜱ…) cuentan como las normales y se quitan acentos.
    // Se quedan letras y números de cualquier idioma (japonés, ruso, árabe…), no solo a-z.
    val limpio = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFKD).replace(SIN_ACENTOS, "").lowercase()
        .replace(SIN_PARENTESIS, "").replace(SOLO_LETRAS, "")
    // Solo emojis o símbolos: se compara tal cual (si no, todos quedarían vacíos y "iguales").
    return limpio.ifEmpty { t.trim().lowercase() }
}

/**
 * Las canciones semilla para la radio: de cada uno de tus artistas más escuchados,
 * la canción suya que más escuchas (o cualquiera de la biblioteca si no hay registro).
 */
fun cancionesSemilla(registro: List<Escucha>, biblioteca: List<Song>, vuelta: Int = 0): List<Song> =
    semillasSinFuera(registro, biblioteca, vuelta).filterNot { Gusto.fuera(it.title, it.artist) }

private fun semillasSinFuera(registro: List<Escucha>, biblioteca: List<Song>, vuelta: Int): List<Song> {
    val perfil = Gusto.enMemoria
    // Con el algoritmo: la canción que más te gusta de cada artista (no la que más sonó); sin él, la más escuchada.
    val conteo: Map<Long, Double> = if (perfil != null) {
        (biblioteca.map { it.id to it.title to it.artist } + registro.map { it.id to it.titulo to it.artista })
            .associate { (ia, ar) -> ia.first to (perfil.de(ia.second, ar)?.puntos ?: 0.0) }
    } else registro.filter { it.completa || it.escuchadoMs >= 30_000 }.groupingBy { it.id }.eachCount().mapValues { it.value.toDouble() }
    // También lo escuchado por internet cuenta como semilla.
    val candidatas = biblioteca + registro.asReversed().mapNotNull { it.comoGuardada() }.distinctBy { it.ytId }.map { Remotas.registrar(it) }
    if (vuelta == 0) {
        // Tus 3 artistas de siempre + uno más del top 10 que cambia cada día (para que no sea siempre lo mismo).
        // Con el algoritmo: 3 de siempre (permanente) + 1 de lo que traes ahorita (reciente).
        val fijos = perfil?.topArtistas(3)?.takeIf { it.size >= 3 } ?: artistasSemilla(registro, biblioteca)
        val delDia = (perfil?.topArtistas(6, reciente = true)?.takeIf { it.isNotEmpty() } ?: topArtistas(registro, biblioteca, 10)).filterNot { a -> fijos.any { it.equals(a, true) } }
            .shuffled(java.util.Random(System.currentTimeMillis() / 86_400_000L)).take(1)
        return (fijos + delDia).mapNotNull { a ->
            candidatas.filter { artistaPrincipal(it.artist).equals(a, ignoreCase = true) && !Gusto.fuera(it.title, it.artist) }.maxByOrNull { conteo[it.id] ?: 0.0 }
        }
    }
    // Al refrescar: 3 artistas al azar de tus 10 más escuchados, y una canción al azar entre sus 5 más escuchadas.
    val azar = java.util.Random(System.currentTimeMillis())
    return topArtistas(registro, biblioteca, 10).shuffled(azar).mapNotNull { a ->
        candidatas.filter { artistaPrincipal(it.artist).equals(a, ignoreCase = true) }
            .filterNot { Gusto.fuera(it.title, it.artist) }.sortedByDescending { conteo[it.id] ?: 0.0 }.take(5).randomOrNull(kotlin.random.Random(azar.nextLong()))
    }.take(4)
}

// ───────── YouTube Music con yt-dlp ─────────

/**
 * Lee YouTube Music con el yt-dlp de la app (sin descargar nada): buscar una canción y sacar su radio.
 * Se rompe cuando YouTube cambia algo; el yt-dlp se actualiza solo una vez al día.
 */
object YouTubeMusica {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun q(t: String) = URLEncoder.encode(t, "UTF-8")

    /** Búsqueda en la sección "Canciones" de YouTube Music (no videos). */
    fun urlBusqueda(texto: String) = "https://music.youtube.com/search?q=${q(texto)}#songs"

    fun urlCancion(id: String) = "https://music.youtube.com/watch?v=$id"

    private fun JsonObject.texto(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    /** Corre yt-dlp en modo "solo leer" y devuelve el JSON de la lista. */
    private suspend fun leer(context: Context, url: String, items: String): JsonObject? = withContext(Dispatchers.IO) {
        runCatching { YtDlp.leerJson(context, url, "--flat-playlist" to null, "-I" to items) }
            .onFailure { android.util.Log.e("Foster", "YouTube Music: no se pudo leer $url", it) }
            .getOrNull()
    }

    private fun entradas(o: JsonObject?): List<JsonObject> =
        (o?.get("entries") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    /** El ID de YouTube Music de la primera canción que salga al buscar. */
    suspend fun buscarId(context: Context, texto: String): String? =
        withContext(Dispatchers.IO) {
            InnerTube.buscar(texto, InnerTube.SOLO_CANCIONES, 1)?.firstOrNull()?.ytId
                ?: NewPipeYt.buscar(texto, NewPipeYt.CANCIONES, 1, limpiar = false)?.firstOrNull()?.ytId
        }
            ?: entradas(leer(context, urlBusqueda(texto), "1")).firstOrNull()?.texto("id")

    /** La radio de una canción (la misma que te pone YouTube Music al darle "Iniciar radio"). */
    /** ¿Es una versión en vivo? */
    fun esEnVivo(titulo: String) = EN_VIVO.containsMatchIn(titulo)

    /**
     * La radio de una canción (la misma que te pone YouTube Music al darle "Iniciar radio").
     * Prefiere la versión de estudio: si una canción sale en vivo y también de estudio, se queda la de estudio;
     * las que solo salen en vivo van al final (con su "(En Vivo)" visible).
     */
    suspend fun radio(context: Context, id: String, cuantas: Int = 40): List<Recomendacion> {
        val todas = radioCruda(context, id, cuantas)
        val base = { r: Recomendacion -> normalTexto(r.titulo.replace(QUITAR_VIVO, "")) }
        val deEstudio = todas.filterNot { esEnVivo(it.titulo) }
        val estudioBase = deEstudio.map(base).toSet()
        val enVivo = todas.filter { esEnVivo(it.titulo) && base(it) !in estudioBase }
        return deEstudio + enVivo
    }

    private suspend fun radioCruda(context: Context, id: String, cuantas: Int): List<Recomendacion> =
        // Primero NewPipe (rápido); si falla o no trae nada, yt-dlp.
        // Orden: YouTube Music (InnerTube, con portadas de álbum) → NewPipe → yt-dlp.
        withContext(Dispatchers.IO) { InnerTube.radio(id, cuantas) ?: NewPipeYt.radio(id, cuantas)?.takeIf { it.isNotEmpty() } } ?: entradas(leer(context, "https://music.youtube.com/watch?v=$id&list=RDAMVM$id", "1:$cuantas")).mapNotNull { e ->
            val vid = e.texto("id") ?: return@mapNotNull null
            val artista = limpiarArtista(e.texto("channel") ?: e.texto("uploader") ?: "")
            Recomendacion(
                clave = "yt:$vid",
                titulo = limpiarTitulo(e.texto("title") ?: return@mapNotNull null, artista),
                artista = artista,
                duracion = (e["duration"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0,
                // La de 16:9 recortada al centro es la portada del álbum; si no existe, se usa la chica.
                portada = "https://i.ytimg.com/vi/$vid/maxresdefault.jpg",
                ytId = vid,
                canal = e.texto("channel_id"),
            )
        }

    /**
     * Buscar en internet. Cuatro consultas en paralelo:
     * - [ResultadosBusqueda.canciones]: sección "Canciones" de YouTube Music (las versiones oficiales).
     * - [ResultadosBusqueda.videos]: sección "Videos" de YouTube Music (canciones que solo existen como video).
     *   Se aprovechan los datos de cada respuesta para no consultar de nuevo al mostrar la fila.
     * - Una consulta conjunta de artistas, álbumes y playlists.
     * - [ResultadosBusqueda.otros]: YouTube normal, que ya trae canal y duración; puede traer resubidos, por eso va
     *   abajo. Se quitan las repetidas y lo que dura más de 30 min (mixes, compilaciones).
     * Si una búsqueda falla se reintenta una vez; si vuelve a fallar se marca [ResultadosBusqueda.fallo]
     * (antes se escondía y parecía que YouTube no tenía nada).
     */
    suspend fun buscar(context: Context, texto: String): ResultadosBusqueda =
        buscarPorSecciones(context, texto).last()

    fun buscarPorSecciones(context: Context, texto: String): Flow<ResultadosBusqueda> =
        buscarConPaginas(context, texto).map { it.visibles(emptyMap()).copy(paginas = emptyMap()) }

    internal fun buscarConPaginas(context: Context, texto: String): Flow<ResultadosBusqueda> {
        if (ContadorYt.pausaBusqueda()) return kotlinx.coroutines.flow.flowOf(ResultadosBusqueda(fallo = true))
        suspend fun respaldo(url: String, items: String): List<JsonObject>? {
            if (ContadorYt.pausaBusqueda()) return null
            leer(context, url, items)?.let { return entradas(it) }
            kotlinx.coroutines.delay(800)
            if (ContadorYt.pausaBusqueda()) return null
            return leer(context, url, items)?.let { entradas(it) }
        }

        suspend fun musica(grupo: GrupoBusqueda, filtroNewPipe: String, url: String): ResultadosBusqueda {
            val limite = grupo.porPagina
            val pagina = InnerTube.paginaBusqueda(texto, grupo)
            val primeras = pagina?.let { it.canciones + it.videos }.orEmpty()
            val rapidas = primeras.takeIf { it.isNotEmpty() }
                ?: (if (ContadorYt.pausaBusqueda()) null else NewPipeYt.buscar(texto, filtroNewPipe, limite, limpiar = false)?.takeIf { it.isNotEmpty() })
            fun seccion(pistas: List<Recomendacion>?) = if (grupo == GrupoBusqueda.CANCIONES)
                ResultadosBusqueda(canciones = pistas.orEmpty(), fallo = pistas == null)
            else ResultadosBusqueda(videos = pistas.orEmpty(), fallo = pistas == null)
            if (rapidas != null) {
                rapidas.forEach { r -> r.ytId?.takeIf { r.artista.isNotBlank() }?.let { detallesListos[it] = r.artista to r.duracion } }
                return if (primeras.isNotEmpty()) requireNotNull(pagina) else seccion(rapidas)
            }
            return seccion(respaldo(url, "1:$limite")?.mapNotNull { e ->
                val id = e.texto("id") ?: return@mapNotNull null
                val titulo = e.texto("title") ?: return@mapNotNull null
                val d = detallesListos[id]
                val artista = d?.first ?: limpiarArtista(e.texto("channel") ?: e.texto("uploader") ?: "")
                val duracion = d?.second ?: (e["duration"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0
                Recomendacion("yt:$id", titulo, artista, duracion, "https://i.ytimg.com/vi/$id/maxresdefault.jpg", null, id)
            })
        }

        return reunirSecciones(
            { musica(GrupoBusqueda.CANCIONES, NewPipeYt.CANCIONES, urlBusqueda(texto)) },
            { musica(GrupoBusqueda.VIDEOS, NewPipeYt.VIDEOS_MUSICA, "https://music.youtube.com/search?q=${q(texto)}#videos") },
            otros@{
                val pagina = InnerTube.paginaBusqueda(texto, GrupoBusqueda.OTROS)
                if (pagina != null && pagina.otros.isNotEmpty()) return@otros pagina
                val otros = (if (ContadorYt.pausaBusqueda()) null else NewPipeYt.buscar(texto, NewPipeYt.VIDEOS, 15)?.takeIf { it.isNotEmpty() })
                    ?: respaldo("ytsearch15:$texto", "1:15")?.mapNotNull { e ->
                        val id = e.texto("id") ?: return@mapNotNull null
                        val artista = limpiarArtista(e.texto("channel") ?: e.texto("uploader") ?: "")
                        val titulo = limpiarTitulo(e.texto("title") ?: return@mapNotNull null, artista)
                        val dur = (e["duration"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0
                        Recomendacion("yt:$id", titulo, artista, dur, "https://i.ytimg.com/vi/$id/maxresdefault.jpg", null, id)
                    }
                ResultadosBusqueda(otros = otros.orEmpty().filter { it.duracion <= 30 * 60 }, fallo = otros == null)
            },
            {
                val v = InnerTube.gruposBusqueda(texto)
                v?.artistas?.forEach { FotosDeArtista.anotar(it.canal, it.foto) }
                v ?: ResultadosBusqueda(fallo = true)
            },
        )
    }

    /**
     * Las canciones de un artista (para abrir un artista recomendado): búsqueda de YouTube normal con su nombre,
     * quedándose solo con lo de SUS canales (el "Artista - Topic" de YouTube Music primero, luego el oficial),
     * sin covers ni resubidos. Una llamada a yt-dlp; se guarda en `filesDir/artistas-canciones.json`.
     */
    suspend fun cancionesDeArtista(context: Context, artista: String): List<Recomendacion> = withContext(Dispatchers.IO) {
        val clave = normalTexto(artista)
        // Lo guardado de versiones viejas (máx. 20, a veces 6): si no llega a 20, se vuelve a pedir.
        CancionesDeArtista.leer(context)[clave]?.takeIf { it.size >= MIN_MIX }?.let { return@withContext it }
        // (Recomendación con título sin limpiar, nombre del canal tal cual): primero NewPipe, si no yt-dlp.
        val crudas: List<Pair<Recomendacion, String>> = NewPipeYt.buscarConCanal(artista, NewPipeYt.VIDEOS, 60)?.takeIf { it.isNotEmpty() }
            ?: entradas(leer(context, "ytsearch60:$artista", "1:60")).mapNotNull { x ->
                val vid = x.texto("id") ?: return@mapNotNull null
                val canal = x.texto("channel") ?: x.texto("uploader") ?: return@mapNotNull null
                val dur = (x["duration"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0
                Recomendacion("yt:$vid", x.texto("title") ?: return@mapNotNull null, canal, dur,
                    "https://i.ytimg.com/vi/$vid/maxresdefault.jpg", null, vid, x.texto("channel_id")) to canal
            }
        val suyas = crudas.mapNotNull { (r, canal) ->
            if (!normalTexto(limpiarArtista(canal)).contains(clave)) return@mapNotNull null
            if (r.duracion > 15 * 60 || r.duracion in 1..59) return@mapNotNull null
            val nombre = limpiarArtista(canal)
            r.copy(titulo = limpiarTitulo(r.titulo, nombre), artista = nombre) to canal.endsWith("- Topic", ignoreCase = true)
        }.sortedByDescending { it.second }.map { it.first }.distinctBy { normalTexto(it.titulo) }.take(MAX_MIX)
        // Menos de 20 suyas: se completa con la radio de su canción principal (parecidas).
        val completas = if (suyas.size >= MIN_MIX || suyas.isEmpty()) suyas else {
            val vistas = suyas.map { normalTexto(it.titulo) }.toMutableSet()
            suyas + runCatching { radio(context, suyas.first().ytId!!) }.getOrDefault(emptyList())
                .filter { vistas.add(normalTexto(it.titulo)) }.take(MIN_MIX - suyas.size)
        }
        if (completas.isNotEmpty()) CancionesDeArtista.guardar(context, clave, completas)
        completas
    }

    /** Artista y duración (s) ya pedidos, por ID de YouTube. */
    private val detallesListos = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Int>>()

    /** Artista y duración de una canción de YouTube Music (para completar los resultados de la búsqueda). */
    suspend fun detalles(context: Context, ytId: String): Pair<String, Int>? = withContext(Dispatchers.IO) {
        detallesListos[ytId]?.let { return@withContext it }
        runCatching {
            val info = YtDlp.leerJson(context, urlCancion(ytId), "--no-playlist" to null)
            val artista = limpiarArtista(info.texto("artist") ?: info.texto("channel") ?: info.texto("uploader") ?: "")
            val dur = (info["duration"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0
            (artista to dur).also { detallesListos[ytId] = it }
        }.getOrNull()
    }

    /** Quita " - Topic", "VEVO" y "Official" del nombre del canal: "Grupo Frontera - Topic" → "Grupo Frontera". */
    fun limpiarArtista(a: String): String =
        a.replace(TOPIC, "")
            .replace(VEVO, "")
            .replace(OFICIAL, "")
            .trim()

    private val basura = Regex(
        // "En vivo"/"Live" NO se quita: es información (antes se escondía y bajabas la versión en vivo sin saberlo).
        // Lo que diga "vivo"/"live" se deja completo, aunque diga "Official" ("(Official Live Video)").
        "\\s*[(\\[](?![^)\\]]*(vivo|live|directo))[^)\\]]*(official|oficial|video|audio|lyric|letra|visualizer|visualiser)[^)\\]]*[)\\]]",
        RegexOption.IGNORE_CASE,
    )

    /** Quita "(Official Video)", "[Letra]"… y el "Artista - " del principio en los videos. */
    fun limpiarTitulo(t: String, artista: String): String {
        var s = t.replace(basura, "").trim()
        val guion = s.indexOf(" - ")
        if (guion > 0 && artista.isNotBlank() && normalTexto(s.substring(0, guion)).contains(normalTexto(artistaPrincipal(artista)))) {
            s = s.substring(guion + 3).trim()
        }
        return s.ifBlank { t }
    }
}

// ───────── Lo que usa Descubrir ─────────

/**
 * Arma las filas de internet. Principal: la radio de YouTube Music de tus canciones semilla
 * ("Porque escuchas X" = otros artistas, "Más de X" = el mismo).
 * Se guarda 6 horas en un archivo, porque yt-dlp en el celular tarda.
 */
object Recomendaciones {
    /** Cada cuánto se piden recomendaciones nuevas por su cuenta (deslizar para refrescar no espera). */
    private const val VIGENCIA = 12 * 60 * 60 * 1000L

    /**
     * Las últimas filas que se armaron (para mostrarlas al instante al volver a Explorar). Es estado de Compose:
     * Inicio y Explorar se actualizan solos cuando llegan filas nuevas (las pida quien las pida).
     */
    var enMemoria by androidx.compose.runtime.mutableStateOf<List<FilaDescubrir>?>(null)
        private set

    /** De cuándo son las filas de [enMemoria]. Estado de Compose: al llegar otras, lo que espera filas frescas se entera. */
    var cuandoLlegaron by androidx.compose.runtime.mutableStateOf(0L)
        private set

    fun vigentes(ahora: Long = System.currentTimeMillis()) = ahora - cuandoLlegaron < VIGENCIA

    /** De qué semillas y cuándo son las filas de [enMemoria] (para no releer el archivo si siguen vigentes). */
    @Volatile private var memClaves: List<String>? = null
    @Volatile private var memCuando = 0L

    /** Inicio y Explorar pueden pedir a la vez: el segundo espera y lee la caché en vez de correr yt-dlp otra vez. */
    private val candado = kotlinx.coroutines.sync.Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    // "-3": desde v3.29.3 la semilla se verifica (antes "Solitario" podía ser OTRO Solitario y todo salía de él).
    private fun archivo(context: Context) = File(context.filesDir, "descubrir-3.json")

    /** Lo que ya se te mostró (para que al refrescar salga música distinta). */
    private val yaMostradas = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * Pone en pantalla lo último que se guardó, aunque sea viejo o de otras semillas (al abrir la app).
     * Así Inicio y Explorar nunca arrancan vacíos; [filas] lo cambia en silencio cuando llega lo nuevo.
     */
    suspend fun cargarGuardadas(context: Context) = withContext(Dispatchers.IO) {
        if (enMemoria != null) return@withContext
        val c = runCatching { json.decodeFromString<CacheDescubrir>(archivo(context).readText()) }.getOrNull() ?: return@withContext
        sinDeezer(c.filas).takeIf { it.isNotEmpty() }?.let {
            cuandoLlegaron = c.cuando
            enMemoria = it
        }
    }

    /**
     * [vuelta] > 0 = deslizaste para refrescar: otras semillas al azar y sin repetir lo que ya viste.
     */
    /** Lo guardado de versiones viejas puede traer filas de Deezer: ya no sirven. */
    private fun sinDeezer(filas: List<FilaDescubrir>) =
        filas.map { f -> f.copy(canciones = f.canciones.filter { it.ytId != null }) }.filter { it.canciones.isNotEmpty() }

    suspend fun filas(
        context: Context,
        registro: List<Escucha>,
        biblioteca: List<Song>,
        forzar: Boolean = false,
        vuelta: Int = 0,
    ): List<FilaDescubrir> =
        withContext(Dispatchers.IO) { candado.withLock {
            // Lo que elegiste en la bienvenida pesa mientras tengas poco historial (ver GustosArranque).
            val deArranque = GustosArranque.semillas(context, GustosArranque.cuantasSemillas(registro), vuelta)
            val semillas = (deArranque + cancionesSemilla(registro, biblioteca, vuelta))
                .distinctBy { normalTexto(artistaPrincipal(it.artist)) }.take(4)
            val claves = semillas.map { "${it.title}|${it.artist}" }
            if (!forzar && vuelta == 0) {
                // Ya en memoria y vigente: ni se abre el archivo (antes se leía y decodificaba al entrar a Explorar).
                val actuales = enMemoria
                // Aunque tus artistas top cambien, no se vuelve a pedir hasta que pasen 12 h (antes, cada cambio = todo de nuevo).
                if (actuales != null && memClaves != null && System.currentTimeMillis() - memCuando < VIGENCIA) {
                    return@withContext actuales
                }
                runCatching { json.decodeFromString<CacheDescubrir>(archivo(context).readText()) }.getOrNull()?.let { c ->
                    val guardadas = sinDeezer(c.filas)
                    if (System.currentTimeMillis() - c.cuando < VIGENCIA && guardadas.isNotEmpty()) {
                        cuandoLlegaron = c.cuando
                        enMemoria = guardadas
                        memClaves = c.semillas
                        memCuando = c.cuando
                        return@withContext guardadas
                    }
                }
            }
            val tengo = biblioteca.map { normalTexto(it.title) }.toSet() +
                (if (vuelta > 0) synchronized(yaMostradas) { yaMostradas.toSet() } else emptySet())

            // Antes corrían todas las radios juntas (un Python por semilla). Ahora: si lo pidió Foster solo, de fondo (en su
            // turno, con pausas); si deslizaste para refrescar, ya, pero 2 a la vez (1 en un celular económico).
            val turnos = kotlinx.coroutines.sync.Semaphore(Rendimiento.consultasALaVez())
            val loPediste = forzar || vuelta > 0
            val deYouTube = coroutineScope {
                semillas.map { s ->
                    async { if (loPediste) turnos.withPermit { filasDeRadio(context, s, tengo) } else YtDlp.deFondo { filasDeRadio(context, s, tengo) } }
                }.awaitAll().flatten()
            }.let { filas ->
                // Una canción sale en una sola fila (las radios de artistas parecidos se repiten mucho).
                val vistas = HashSet<String>()
                filas.map { f -> f.copy(canciones = f.canciones.filter { vistas.add(normalTexto(it.titulo)) }) }
                    .filter { it.canciones.size >= 3 }
            }
            // Todo sale de YouTube.
            val resultado = deYouTube
            resultado.forEach { f -> f.canciones.forEach { yaMostradas += normalTexto(it.titulo) } }
            if (resultado.isNotEmpty()) {
                cuandoLlegaron = System.currentTimeMillis()
                enMemoria = resultado
                memClaves = claves
                memCuando = System.currentTimeMillis()
                runCatching {
                    archivo(context).writeText(json.encodeToString(CacheDescubrir(System.currentTimeMillis(), claves, resultado)))
                }
            }
            resultado
        } }

    /**
     * La canción semilla EN YouTube, verificada: antes se tomaba el primer resultado de buscar "título artista" y con
     * artistas de nombre común salía otro ("Más de Solitario" era un Solitario de italo disco). Ahora el
     * resultado debe traer el mismo título, el mismo artista y, si se sabe, durar lo mismo (±15 s). Si ninguno
     * cuadra, esa semilla no se usa: mejor sin fila que una fila de otra persona.
     */
    internal fun semillaEnYoutube(semilla: Song): Recomendacion? {
        Remotas.recomendacion(semilla)?.takeIf { it.ytId != null }?.let { return it }
        return semillaExacta(semilla, InnerTube.buscar(consultaDeSemilla(semilla), InnerTube.SOLO_CANCIONES, 5).orEmpty())
    }

    internal fun consultaDeSemilla(semilla: Song) = "${semilla.title} ${artistaPrincipal(semilla.artist)}"

    /** De lo que contestó una búsqueda, la que es ESA canción: mismo título, mismo artista y ±15 s. */
    internal fun semillaExacta(semilla: Song, resultados: List<Recomendacion>): Recomendacion? {
        val titulo = normalTexto(semilla.title.substringBefore(" (").substringBefore(" - ").substringBefore(" ["))
        val nArtista = normalTexto(artistaPrincipal(semilla.artist))
        if (titulo.isBlank() || nArtista.isBlank()) return null
        val seg = (semilla.durationMs / 1000).toInt()
        return resultados.firstOrNull { r ->
            val t = normalTexto(r.titulo)
            r.ytId != null && (titulo in t || t in titulo) && t.isNotBlank() &&
                nArtista in normalTexto(r.artista) &&
                (seg <= 0 || r.duracion <= 0 || kotlin.math.abs(seg - r.duracion) <= 15)
        }
    }

    private suspend fun filasDeRadio(context: Context, semilla: Song, tengo: Set<String>): List<FilaDescubrir> {
        val artista = artistaPrincipal(semilla.artist)
        val base = withContext(Dispatchers.IO) { semillaEnYoutube(semilla) } ?: return emptyList()
        val id = base.ytId ?: return emptyList()
        // El canal del artista de verdad (si se sabe): "Más de X" = solo SU canal, no cualquiera que se llame igual.
        val canal = base.canales.firstOrNull() ?: base.canal
        val radio = YouTubeMusica.radio(context, id)
        // El nombre de la canción semilla como lo tiene YouTube (bien escrito), no como está en tu archivo.
        val nombreSemilla = radio.firstOrNull { it.ytId == id }?.titulo ?: semilla.title
        val nuevas = radio
            .filter { normalTexto(it.titulo) !in tengo && it.ytId != id }
            .distinctBy { normalTexto(it.titulo) }
        val delMismo: (Recomendacion) -> Boolean = { r ->
            val suCanal = r.canales.firstOrNull() ?: r.canal
            if (canal != null && suCanal != null) suCanal == canal || canal in r.canales
            else normalTexto(r.artista).contains(normalTexto(artista))
        }
        return listOfNotNull(
            FilaDescubrir("Porque escuchas $artista", "Radio de $nombreSemilla", nuevas.filterNot(delMismo).take(15), nombreSemilla, artista)
                .takeIf { it.canciones.size >= 3 },
            FilaDescubrir("Más de $artista", "Lo que todavía no tienes", nuevas.filter(delMismo).take(10), nombreSemilla, artista, delMismo = true)
                .takeIf { it.canciones.size >= 2 },
        )
    }
}

/** Canciones ya pedidas de cada artista recomendado (para que la segunda vez salgan completas al instante). */
private object CancionesDeArtista {
    private val json = Json { ignoreUnknownKeys = true }
    private var memoria: MutableMap<String, List<Recomendacion>>? = null
    private fun archivo(context: Context) = File(context.filesDir, "artistas-canciones.json")

    @Synchronized
    fun leer(context: Context): Map<String, List<Recomendacion>> =
        memoria ?: (runCatching { json.decodeFromString<Map<String, List<Recomendacion>>>(archivo(context).readText()) }.getOrNull()
            .orEmpty().toMutableMap()).also { memoria = it }

    @Synchronized
    fun guardar(context: Context, clave: String, canciones: List<Recomendacion>) {
        val m = (leer(context) as MutableMap)
        m[clave] = canciones
        runCatching { archivo(context).writeText(json.encodeToString(m.toMap())) }
    }
}
