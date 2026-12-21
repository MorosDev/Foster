package dev.moros.onix.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

/**
 * NUESTRO cliente de YouTube para los links de audio y video: una sola petición al reproductor de InnerTube haciéndose pasar
 * por apps de Apple que dan los links DIRECTOS (sin firma cifrada, sin JavaScript, sin PO Token). Es lo más rápido.
 *
 * Qué clientes sirven cambia con el tiempo (dic 2026, según yt-dlp: Android VR ya da 403 en todo; iOS pide PO Token;
 * visionOS e iOS Producer no piden nada). Si uno muere, la cadena ([Enlaces]) pasa a NewPipe y luego a yt-dlp, que
 * se actualiza solo; para revivirlo aquí basta cambiar su versión en [Cliente].
 *
 * Bloquea (red): llamar desde Dispatchers.IO. Nunca lanza: null = no sirvió, con el motivo en [ultimoMotivo].
 */
object ClienteYt {
    enum class Cliente(
        val nombre: String,
        val numero: Int,
        val version: String,
        val marca: String,
        val modelo: String,
        val so: String,
        val versionSo: String,
    ) {
        VISION("VISIONOS", 101, "1.04", "Apple", "RealityDevice17,1", "visionOS", "26.6.0.23O770"),
        PRODUCER("IOS_PRODUCER", 92, "0.147.945", "Apple", "iPhone16,2", "iPhone", "18.3.2.22D82"),
        ;

        val agente: String get() = when (this) {
            VISION -> YoutubeParsingHelper.getVisionOsUserAgent(null)
            PRODUCER -> "com.google.ios.youtubeproducer/$version (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        }
    }

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }
    @Volatile var ultimoMotivo: String = ""
        private set

    /** El último "no" fue por el VIDEO (privado, borrado, no disponible aquí), no porque el cliente ya no sirva. */
    @Volatile var culpaDelVideo: Boolean = false
        private set

    /**
     * visitorData: YouTube no da links buenos sin él. Se pide uno por cliente y se REUSA 24 h, guardado en disco: una app
     * real no pide visitante nuevo a cada rato, y así hay un pedido menos cada vez que Android cierra Foster.
     */
    private val visitantes = HashMap<Cliente, Pair<String, Long>>()
    private const val VIDA_VISITANTE = 24 * 60 * 60_000L
    @Volatile private var archivoVisitantes: java.io.File? = null

    /** Lo llama [Enlaces] antes de pedir: dónde guardar los visitantes (y los lee la primera vez). */
    @Synchronized
    fun recordarEn(context: android.content.Context) {
        if (archivoVisitantes != null) return
        val f = java.io.File(context.applicationContext.filesDir, "visitantes-yt.txt")
        archivoVisitantes = f
        runCatching {
            f.readLines().forEach { linea ->
                val (nombre, cuando, v) = linea.split('|', limit = 3).takeIf { it.size == 3 } ?: return@forEach
                val c = Cliente.entries.firstOrNull { it.name == nombre } ?: return@forEach
                val t = cuando.toLongOrNull() ?: return@forEach
                if (System.currentTimeMillis() - t < VIDA_VISITANTE) visitantes[c] = v to t
            }
        }
    }

    /** Tras un bloqueo se empieza con visitante nuevo (por si el viejo quedó marcado). */
    @Synchronized
    fun olvidarVisitantes() {
        visitantes.clear()
        archivoVisitantes?.let { runCatching { it.delete() } }
    }

    private fun guardarVisitantes() {
        val f = archivoVisitantes ?: return
        runCatching { f.writeText(visitantes.entries.joinToString("\n") { (c, p) -> "${c.name}|${p.second}|${p.first}" }) }
    }

    private fun cabeceras(c: Cliente, visitante: String?): Map<String, List<String>> = buildMap {
        put("User-Agent", listOf(c.agente))
        put("X-Goog-Api-Format-Version", listOf("2"))
        put("X-YouTube-Client-Name", listOf(c.numero.toString()))
        put("X-YouTube-Client-Version", listOf(c.version))
        visitante?.let { put("X-Goog-Visitor-Id", listOf(it)) }
    }

    private fun contexto(c: Cliente, visitante: String?) = buildJsonObject {
        putJsonObject("client") {
            put("clientName", c.nombre)
            put("clientVersion", c.version)
            put("deviceMake", c.marca)
            put("deviceModel", c.modelo)
            put("osName", c.so)
            put("osVersion", c.versionSo)
            put("hl", "es-419")
            put("gl", "MX")
            visitante?.let { put("visitorData", it) }
        }
    }

    /**
     * Hasta cuándo se pide por www.youtube.com en vez de youtubei.googleapis.com. En algunas redes ese
     * nombre dejó de resolverse ("Unable to resolve host") y visionOS/iOS cayeron, mientras NewPipe (que usa
     * www.youtube.com) seguía bien. Es la misma API en los dos nombres.
     */
    @Volatile private var sinGoogleapisHasta = 0L

    private fun pedir(url: String, c: Cliente, visitante: String?, cuerpo: JsonObject): JsonObject? {
        NewPipeYt.asegurarInicio()
        val googleapis = "https://youtubei.googleapis.com"
        val directo = url.startsWith(googleapis) && System.currentTimeMillis() < sinGoogleapisHasta
        val destino = if (directo) "https://www.youtube.com" + url.removePrefix(googleapis) else url
        val r = try {
            NewPipe.getDownloader().postWithContentTypeJson(destino, cabeceras(c, visitante), cuerpo.toString().toByteArray())
        } catch (e: Exception) {
            val sinNombre = generateSequence<Throwable>(e) { it.cause }.any { it is java.net.UnknownHostException }
            if (!sinNombre || !destino.startsWith(googleapis) || !EstadoRed.hay.value) throw e
            sinGoogleapisHasta = System.currentTimeMillis() + 60 * 60_000L
            NewPipe.getDownloader().postWithContentTypeJson(
                "https://www.youtube.com" + url.removePrefix(googleapis), cabeceras(c, visitante), cuerpo.toString().toByteArray(),
            )
        }
        if (r.responseCode() !in 200..299) {
            ultimoMotivo = "HTTP ${r.responseCode()}"
            return null
        }
        return json.parseToJsonElement(r.responseBody()) as? JsonObject
    }

    @Synchronized
    private fun visitante(c: Cliente): String? {
        visitantes[c]?.let { (v, cuando) -> if (System.currentTimeMillis() - cuando < VIDA_VISITANTE) return v }
        val r = pedir(
            "https://youtubei.googleapis.com/youtubei/v1/visitor_id?prettyPrint=false", c, null,
            buildJsonObject { put("context", contexto(c, null)) },
        )
        val v = (r?.get("responseContext") as? JsonObject)?.str("visitorData") ?: return null
        visitantes[c] = v to System.currentTimeMillis()
        guardarVisitantes()
        return v
    }

    /** Un "nonce" de reproducción como el de las apps (16 letras al azar). */
    private fun cpn(): String {
        val letras = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        return (1..16).map { letras.random() }.joinToString("")
    }

    fun fuentes(id: String, c: Cliente): FuentesYt? = try {
        ultimoMotivo = ""
        culpaDelVideo = false
        val v = visitante(c)
        val nonce = cpn()
        val r = pedir(
            "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&id=$id", c, v,
            buildJsonObject {
                put("context", contexto(c, v))
                put("videoId", id)
                put("cpn", nonce)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            },
        )
        val estado = (r?.get("playabilityStatus") as? JsonObject)?.str("status")
        if (r == null) {
            null
        } else if (estado != "OK") {
            ultimoMotivo = "YouTube dijo $estado: " + ((r["playabilityStatus"] as? JsonObject)?.str("reason") ?: "")
            culpaDelVideo = estado == "ERROR" || estado == "UNPLAYABLE"
            null
        } else {
            anotarSonoridad(id, r)
            leer(r, c).also { if (it == null && ultimoMotivo.isBlank()) ultimoMotivo = "Sin links directos" }
        }
    } catch (e: Throwable) {
        ultimoMotivo = e.javaClass.simpleName + ": " + e.message.orEmpty().take(80)
        android.util.Log.w("Foster", "ClienteYt ${c.nombre}: $id falló", e)
        null
    }

    /** Para el volumen parejo: YouTube dice qué tan fuerte suena la canción y así no hay que medirla. */
    private fun anotarSonoridad(id: String, r: JsonObject) = runCatching {
        fun JsonObject.dbl(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
        val audio = (r["playerConfig"] as? JsonObject)?.get("audioConfig") as? JsonObject
        val formato = ((r["streamingData"] as? JsonObject)?.get("adaptiveFormats") as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it.str("mimeType")?.startsWith("audio/") == true && it.dbl("loudnessDb") != null }
        dev.moros.onix.playback.VolumenParejo.anotarYoutube(id,
            audio?.dbl("perceptualLoudnessDb"), audio?.dbl("loudnessDb") ?: formato?.dbl("loudnessDb"))
    }

    private fun leer(r: JsonObject, c: Cliente): FuentesYt? {
        val datos = r["streamingData"] as? JsonObject ?: run {
            ultimoMotivo = "Sin streamingData"
            return null
        }
        val crudos = (datos["adaptiveFormats"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val mezclados = (datos["formats"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val adaptables = crudos.filter { it.str("url") != null }
        val videos = adaptables.filter { it.str("mimeType")?.startsWith("video/") == true }
            .filterNot { it.str("mimeType").orEmpty().contains("av01") }
            .mapNotNull { f ->
                val alto = f.num("height") ?: return@mapNotNull null
                val mime = f.str("mimeType").orEmpty()
                OpcionVideo(alto, f.num("fps") ?: 30, f.str("url")!!, mime.startsWith("video/mp4") && mime.contains("avc1"))
            }
        // m4a primero (lo que Foster guarda en caché y reproduce mejor), luego por calidad.
        val audios = adaptables.filter { it.str("mimeType")?.startsWith("audio/") == true }
            .sortedWith(compareByDescending<JsonObject> { it.str("mimeType")!!.startsWith("audio/mp4") }.thenByDescending { it.num("bitrate") ?: 0 })
            .mapNotNull { it.str("url") }
        // Reserva: los formatos mezclados (audio + video juntos) también suenan.
        val audiosFinal = audios.ifEmpty { mezclados.mapNotNull { it.str("url") } }
        if (audiosFinal.isEmpty() && videos.isEmpty()) {
            if (ultimoMotivo.isBlank()) {
                val conLink = crudos.count { it.str("url") != null }
                val cifrados = crudos.count { it.str("signatureCipher") != null }
                val sabr = if (datos.containsKey("serverAbrStreamingUrl")) "sí" else "no"
                ultimoMotivo = "Sin links: ${crudos.size} formatos ($conLink con link, $cifrados cifrados), ${mezclados.size} mezclados, SABR $sabr"
            }
            return null
        }
        val segundos = (r["videoDetails"] as? JsonObject)?.str("lengthSeconds")?.toLongOrNull() ?: 0L
        return FuentesYt(videos, audiosFinal, segundos * 1000, mapOf("User-Agent" to c.agente))
    }

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.num(k: String): Int? = (this[k] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
}
