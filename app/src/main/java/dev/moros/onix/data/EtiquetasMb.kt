package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Etiquetas de estilo por ARTISTA desde MusicBrainz (base abierta, sin llave): "rock", "regional mexicano", "synth-pop"…
 * Son la materia prima de los núcleos ([Nucleos]). Reglas de MusicBrainz: máximo 1 pedido por segundo y un User-Agent
 * que diga qué app es (solo la app; nada del usuario). Se piden de fondo, pocas a la vez, y se guardan para siempre
 * (las que no traen nada se reintentan a los 30 días). Lo que MusicBrainz no sabe se queda sin etiquetas: no se inventa.
 */
object EtiquetasMb {
    private const val PAUSA_MS = 2_000L
    private const val REINTENTO_VACIAS = 30L * 24 * 60 * 60 * 1000
    private const val MAX_POR_VUELTA = 40

    @Serializable
    data class Entrada(val nombre: String, val mbid: String? = null, val etiquetas: List<String> = emptyList(), val cuando: Long = 0)

    private val json = Json { ignoreUnknownKeys = true }
    private val candado = Mutex()
    private fun archivo(c: Context) = File(c.applicationContext.filesDir, "etiquetas-mb-2.json")

    /** Artista normalizado → lo que se sabe. */
    @Volatile var enMemoria: Map<String, Entrada> = emptyMap()
        private set
    @Volatile private var leido = false

    /** Para el diagnóstico: qué hizo la última vuelta. */
    @Volatile var ultimaVuelta: String? = null
        private set

    suspend fun cargar(c: Context): Map<String, Entrada> = withContext(Dispatchers.IO) {
        if (!leido) {
            val f = archivo(c)
            enMemoria = if (f.exists()) runCatching { json.decodeFromString<Map<String, Entrada>>(f.readText()) }.getOrDefault(emptyMap()) else emptyMap()
            leido = true
        }
        enMemoria
    }

    fun de(nombre: String): List<String> = enMemoria[normalTexto(artistaPrincipal(nombre))]?.etiquetas.orEmpty()

    private fun guardar(c: Context) {
        runCatching {
            val f = archivo(c)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(enMemoria))
            tmp.renameTo(f)
        }
    }

    /**
     * Pide las etiquetas de los artistas que falten (en ese orden: los que más te gustan primero). [generos] = los de la
     * bienvenida, para escoger entre homónimos.
     */
    suspend fun llenar(c: Context, artistas: List<String>, generos: List<String> = emptyList(), maximo: Int = MAX_POR_VUELTA) = candado.withLock {
        cargar(c)
        val ahora = System.currentTimeMillis()
        val faltan = artistas.map { artistaPrincipal(it) }.filter { it.isNotBlank() }.distinctBy { normalTexto(it) }
            .filter { a ->
                val e = enMemoria[normalTexto(a)]
                e == null || (e.etiquetas.isEmpty() && ahora - e.cuando > REINTENTO_VACIAS)
            }
            .take(maximo)
        if (faltan.isEmpty()) { ultimaVuelta = "Nada que pedir"; return@withLock }
        val gen = generos.map { normalEtiqueta(it) }.toSet()
        var bien = 0; var vacias = 0; var fallos = 0; var seguidas = 0
        var motivo: String? = null
        for (a in faltan) {
            var r = withContext(Dispatchers.IO) { runCatching { buscar(c, a, gen) } }
            // Ocupado (503): MusicBrainz pide bajar el ritmo; se espera cada vez más (5, 10, 20 s) antes de reintentar.
            var espera = 5_000L
            while (r.exceptionOrNull()?.message?.contains("503") == true && espera <= 20_000L) {
                delay(espera); espera *= 2
                r = withContext(Dispatchers.IO) { runCatching { buscar(c, a, gen) } }
            }
            r.onSuccess { e ->
                enMemoria = enMemoria + (normalTexto(a) to e)
                if (e.etiquetas.isEmpty()) vacias++ else bien++
                seguidas = 0
            }.onFailure { ex ->
                fallos++; seguidas++
                motivo = "${ex.javaClass.simpleName}: ${ex.message}".take(120)
            }
            // Si MusicBrainz falla varias veces SEGUIDAS (sin red, servidor caído), se deja para otra vez.
            if (seguidas >= 3) break
            delay(PAUSA_MS)
        }
        withContext(Dispatchers.IO) { guardar(c) }
        ultimaVuelta = "$bien con etiquetas, $vacias sin, $fallos fallas · ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}" +
            (motivo?.let { "\nÚltima falla: $it" } ?: "")
    }

    private fun buscar(context: Context, nombre: String, generos: Set<String>): Entrada {
        val q = URLEncoder.encode("artist:\"${nombre.replace("\"", "")}\"", "UTF-8")
        val c = conexion("https://musicbrainz.org/ws/2/artist/?query=$q&fmt=json&limit=5")
        try {
            val raiz = leer(c)
            val candidatos = (raiz["artists"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            val buscado = normalTexto(nombre)
            // Solo si el nombre (o un alias) es EXACTAMENTE el mismo: mejor sin etiquetas que con las de otro artista.
            val iguales = candidatos.filter { a ->
                val nombres = listOfNotNull(a.texto("name"), a.texto("sort-name")) +
                    (a["aliases"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.texto("name") }
                nombres.any { normalTexto(it) == buscado }
            }
            // Entre homónimos: el que comparte géneros contigo, luego el que más etiquetas tiene, luego el de MusicBrainz.
            val elegido = iguales.maxByOrNull { a ->
                val et = etiquetas(a)
                (et.count { it in generos } * 100) + et.size * 2 + (a["score"]?.jsonPrimitive?.intOrNull ?: 0) / 10
            } ?: return Entrada(nombre, cuando = System.currentTimeMillis())
            val mbid = elegido.texto("id")
            var et = etiquetas(elegido)
            // La búsqueda no siempre trae las etiquetas: se piden a la ficha del artista (con los géneros curados).
            if (et.isEmpty() && mbid != null) {
                Thread.sleep(PAUSA_MS)
                et = ficha(mbid) // Un fallo temporal no es una ficha sin etiquetas.
            }
            return Entrada(nombre, mbid, et, System.currentTimeMillis())
        } finally {
            c.disconnect()
        }
    }

    private fun conexion(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000; readTimeout = 15_000
        setRequestProperty("User-Agent", agenteOnix)
        setRequestProperty("Accept", "application/json")
    }

    private fun leer(c: HttpURLConnection): JsonObject {
        val codigo = c.responseCode
        if (codigo !in 200..299) {
            val cuerpo = runCatching { c.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty().take(80)
            error("HTTP $codigo $cuerpo")
        }
        return json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
    }

    /** Géneros (curados por MusicBrainz) primero y luego las etiquetas de la gente. */
    private fun ficha(mbid: String): List<String> {
        val c = conexion("https://musicbrainz.org/ws/2/artist/$mbid?inc=genres+tags&fmt=json")
        try {
            val o = leer(c)
            val generos = (o["genres"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.texto("name") }
                .map { normalEtiqueta(it) }.filter { !basura(it) }
            return (generos + etiquetas(o)).distinct().take(8)
        } finally {
            c.disconnect()
        }
    }

    private fun JsonObject.texto(k: String): String? = runCatching { this[k]?.jsonPrimitive?.content }.getOrNull()

    /** Las etiquetas del artista, de más votada a menos, ya limpias (máximo 8). */
    private fun etiquetas(a: JsonObject): List<String> =
        (a["tags"] as? JsonArray).orEmpty().mapNotNull { t ->
            val o = t as? JsonObject ?: return@mapNotNull null
            val n = o.texto("name") ?: return@mapNotNull null
            val votos = runCatching { o["count"]?.jsonPrimitive?.int }.getOrNull() ?: 0
            if (votos < 1) null else normalEtiqueta(n) to votos
        }
            .filter { (n, _) -> n.isNotBlank() && !basura(n) }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
            .entries.sortedByDescending { it.value }.take(8).map { it.key }

    private val SINONIMOS = mapOf(
        "hip hop" to "hip-hop", "hiphop" to "hip-hop", "rap" to "hip-hop",
        "r&b" to "rnb", "rhythm and blues" to "rnb", "contemporary r&b" to "rnb",
        "regional mexican" to "regional mexicano", "música mexicana" to "regional mexicano", "mexican regional" to "regional mexicano",
        "electronica" to "electronic", "electrónica" to "electronic",
        "alternative" to "alternative rock", "alt rock" to "alternative rock",
        "reggaeton" to "reggaetón", "latin trap" to "trap latino",
        "pop latino" to "latin pop", "rock en español" to "rock en español",
    )

    fun normalEtiqueta(t: String): String {
        val l = t.trim().lowercase().replace(Regex("\\s+"), " ")
        return SINONIMOS[l] ?: l
    }

    // Etiquetas que no dicen nada del estilo: países, décadas sueltas, "visto en vivo", nombres de sellos…
    private val BASURA = setOf(
        "seen live", "favorites", "favourite", "my favorite", "under 2000 listeners", "american", "british", "english",
        "uk", "usa", "spanish", "mexican", "mexico", "méxico", "argentina", "argentinian", "colombian", "puerto rico",
        "puerto rican", "chilean", "spain", "canadian", "australian", "german", "french", "japanese", "korean",
        "male vocalists", "female vocalists", "singer", "producer", "composer", "guitarist", "band", "artist",
        "latin", "latino", "latin music", "hispanic", "spanish language", "español", "world",
        "death by misadventure", "awesome", "beautiful", "love", "cool", "check out", "fixme", "unknown",
    )

    internal fun basura(t: String): Boolean =
        t in BASURA || t.length > 32 || Regex("^\\d{2,4}s?$").matches(t) || t.endsWith(" vocalists") || t.contains("discogs")
}
