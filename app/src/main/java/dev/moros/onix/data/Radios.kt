package dev.moros.onix.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Radios en vivo de todo el mundo (Radio Browser: directorio público y gratis, sin clave ni cuenta). Una estación
 * suena como una "canción" sin fin: mediaId "radio:<uuid>", su link directo como uri; no se descarga, no tiene
 * duración ni letra, y no entra al registro de escuchas.
 */
object Radios {
    @kotlinx.serialization.Serializable
    data class Estacion(
        val uuid: String,
        val nombre: String,
        val url: String,
        val logo: String?,
        val pais: String,
        val etiquetas: List<String>,
        /** Transmite en HLS (por partes): hay que decírselo al reproductor aunque el link no termine en .m3u8. */
        val hls: Boolean = false,
    )

    const val PREFIJO = "radio:"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val respaldo = listOf("de1", "nl1", "at1", "fi1").map { "https://$it.api.radio-browser.info" }
    @Volatile private var espejos: Pair<Long, List<String>>? = null

    private fun servidores(): List<String> {
        val ahora = android.os.SystemClock.elapsedRealtime()
        espejos?.takeIf { ahora < it.first }?.let { return it.second }
        val activos = runCatching {
            servidoresRadio(java.net.InetAddress.getAllByName("all.api.radio-browser.info").map { it.canonicalHostName })
        }.getOrDefault(emptyList())
        val lista = (activos + respaldo.shuffled()).distinct()
        espejos = (ahora + if (activos.isEmpty()) 300_000L else 3_600_000L) to lista
        return lista
    }
    private val conocidas = ConcurrentHashMap<String, Estacion>()
    private val pedidas = ConcurrentHashMap<String, Pair<Long, List<Estacion>>>()

    /** Géneros para elegir (nombre que se ve → etiqueta de Radio Browser). */
    val GENEROS = listOf(
        "Pop" to "pop", "Regional mexicano" to "regional mexicano", "Rock" to "rock", "Noticias" to "news",
        "Cumbia" to "cumbia", "Romántica" to "romantica", "Electrónica" to "electronic", "Jazz" to "jazz",
        "Clásica" to "classical", "Hip hop" to "hip hop", "Reggaetón" to "reggaeton", "Lo-fi" to "lofi",
    )

    /** ID de canción (negativo y lejos de los de YouTube) para una estación. */
    fun idDe(uuid: String): Long = -(1L shl 40) - (uuid.hashCode().toLong() and 0x7fffffffL)

    fun esRadio(song: Song) = song.id <= -(1L shl 40)
    fun esRadio(mediaId: String) = mediaId.startsWith(PREFIJO)

    // El directorio puede resolver el enlace estable a un nodo HTTP temporal.
    private val nodoStreamTheWorld = Regex(
        """http://[a-z0-9-]+\.live\.streamtheworld\.com/([a-z0-9_]+)""",
        RegexOption.IGNORE_CASE,
    )

    private fun urlDeReproduccion(original: String?, resuelta: String?): String? {
        val enlaces = listOfNotNull(resuelta, original)
        enlaces.firstOrNull { it.startsWith("https://", ignoreCase = true) }?.let { return it }
        val http = enlaces.firstOrNull { it.startsWith("http://", ignoreCase = true) } ?: return null
        val canal = nodoStreamTheWorld.matchEntire(http)?.groupValues?.get(1) ?: return http
        return "https://playerservices.streamtheworld.com/api/livestream-redirect/$canal"
    }

    fun registrar(estacion: Estacion): Song {
        val url = urlDeReproduccion(estacion.url, null) ?: estacion.url
        val e = if (url == estacion.url) estacion else estacion.copy(url = url)
        conocidas[e.uuid] = e
        return Song(
            id = idDe(e.uuid),
            uri = Uri.parse(e.url),
            title = e.nombre,
            artist = listOf("Radio en vivo", e.pais).filter { it.isNotBlank() }.joinToString(" · "),
            album = "",
            durationMs = 0,
        )
    }

    fun mediaIdDe(song: Song): String? = conocidas.values.firstOrNull { idDe(it.uuid) == song.id }?.let { PREFIJO + it.uuid }

    /** ¿La estación de este mediaId transmite en HLS? */
    fun estacion(mediaId: String): Estacion? = conocidas[mediaId.removePrefix(PREFIJO)]

    fun esHls(mediaId: String): Boolean = conocidas[mediaId.removePrefix(PREFIJO)]?.hls == true

    /** La estación de un mediaId "radio:…" (para reconstruir la canción desde la cola). */
    fun cancion(mediaId: String): Song? = conocidas[mediaId.removePrefix(PREFIJO)]?.let { registrar(it) }

    fun logoDe(song: Song): String? = conocidas.values.firstOrNull { idDe(it.uuid) == song.id }?.logo

    /** Logo por el link de la estación (para [Artwork], que solo recibe el uri). */
    fun logoDeUri(uri: Uri): String? = conocidas.values.firstOrNull { it.url == uri.toString() }?.logo

    private fun pedir(ruta: String): JsonArray? {
        if (!Servicio.RADIOS.activo) return null
        for (base in servidores()) {
            val r = runCatching {
                val c = URL(base + ruta).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 4_000
                c.readTimeout = 8_000
                c.setRequestProperty("User-Agent", agenteOnix)
                try {
                    if (c.responseCode != 200) null else c.inputStream.use { json.parseToJsonElement(it.readBytes().toString(Charsets.UTF_8)) as? JsonArray }
                } finally {
                    c.disconnect()
                }
            }.getOrNull()
            if (r != null) return r
        }
        espejos = null
        return null
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun estaciones(ruta: String): List<Estacion>? {
        pedidas[ruta]?.takeIf { System.currentTimeMillis() - it.first < 60 * 60 * 1000L }?.let { return it.second }
        val lista = pedir(ruta)?.mapNotNull { it as? JsonObject }?.mapNotNull { o ->
            val url = urlDeReproduccion(o.str("url"), o.str("url_resolved")) ?: return@mapNotNull null
            // Android no deja sonar links "http://" sin candado (Foster no tiene permiso de tráfico sin cifrar):
            // esas nunca iban a sonar, así que ni se muestran.
            if (!url.startsWith("https://", ignoreCase = true)) return@mapNotNull null
            Estacion(
                uuid = o.str("stationuuid") ?: return@mapNotNull null,
                nombre = o.str("name")?.trim() ?: return@mapNotNull null,
                url = url,
                logo = o.str("favicon")?.takeIf { it.startsWith("http") },
                pais = o.str("country").orEmpty(),
                etiquetas = o.str("tags")?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty(),
                hls = o.str("hls") == "1" || url.contains(".m3u8", ignoreCase = true),
            )
        }?.distinctBy { normalTexto(it.nombre) } ?: return null
        lista.forEach { conocidas[it.uuid] = it }
        pedidas[ruta] = System.currentTimeMillis() to lista
        return lista
    }

    private fun q(t: String) = URLEncoder.encode(t, "UTF-8")
    private const val COMUN = "order=clickcount&reverse=true&hidebroken=true"

    /** Las más escuchadas de un país ("MX"). null = falló. */
    suspend fun delPais(pais: String = "MX", cuantas: Int = 40) = withContext(Dispatchers.IO) {
        estaciones("/json/stations/bycountrycodeexact/$pais?$COMUN&limit=$cuantas")
    }

    /** Por género (de México primero; si hay pocas, de todo el mundo). */
    suspend fun deGenero(etiqueta: String, cuantas: Int = 40) = withContext(Dispatchers.IO) {
        val mx = estaciones("/json/stations/search?tag=${q(etiqueta)}&countrycode=MX&$COMUN&limit=$cuantas")
        if (mx != null && mx.size >= 10) return@withContext mx
        val mundo = estaciones("/json/stations/search?tag=${q(etiqueta)}&$COMUN&limit=$cuantas")
        val lista = (mx.orEmpty() + mundo.orEmpty()).distinctBy { it.uuid }
        if (lista.isEmpty() && (mx == null || mundo == null)) null else lista
    }

    /** Por nombre ("la mejor", "exa"…). */
    suspend fun buscar(texto: String, cuantas: Int = 30) = withContext(Dispatchers.IO) {
        estaciones("/json/stations/search?name=${q(texto)}&$COMUN&limit=$cuantas")
    }
}
