package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Top México de canciones: un solo corte para Top 50 y Tendencias. Los nombres y el orden son de Apple Music (feed
 * público, sin llave); si no responde, del Top 200 México de Shazam. Solo se usan nombres y orden: la portada y el
 * audio salen de YouTube. El puesto no depende de encontrar audio en YouTube.
 */
object TopMexico {
    const val APPLE = "Apple Music"
    const val SHAZAM = "Shazam"
    private const val CUANTAS = 100
    private const val HORA = 3_600_000L
    private val json = Json { ignoreUnknownKeys = true }
    private val candado = Mutex()
    private var intento: Long? = null

    @Serializable
    internal data class Entrada(val id: String, val titulo: String, val artista: String, val genero: String?)

    @Serializable
    internal data class Guardado(
        val cuando: Long,
        val actualizado: Long,
        val entradas: List<Entrada>,
        val anteriores: Map<String, Int> = emptyMap(),
        val fuente: String = APPLE,
    ) {
        fun vigente(ahora: Long) = entradas.size == CUANTAS && ahora - actualizado in -900_000L..48 * HORA
    }

    data class Puesto(val numero: Int, val cambio: Int?, val genero: String?)
    data class Clasificacion(val lista: ListaYt, val cien: ListaYt, val puestos: Map<String, Puesto>)

    var clasificacion by mutableStateOf<Clasificacion?>(null)
        private set

    private fun archivo(c: Context) = File(c.filesDir, "top-mx.json")
    private fun archivoIds(c: Context) = File(c.filesDir, "top-ids.json")
    private fun ids(c: Context) = runCatching {
        json.decodeFromString<Map<String, String>>(archivoIds(c).readText())
    }.getOrDefault(emptyMap())

    suspend fun pedir(context: Context) = withContext(Dispatchers.IO) {
        val c = context.applicationContext
        candado.withLock {
            val ahora = System.currentTimeMillis()
            val anterior = runCatching { json.decodeFromString<Guardado>(archivo(c).readText()) }
                .getOrNull()?.takeIf { it.vigente(ahora) }
            val enlaces = ids(c)
            clasificacion = anterior?.let { armar(it, enlaces) }
            val fresco = anterior != null && ahora - anterior.cuando in 0L until 6 * HORA
            if (!fresco && intento?.let { ahora - it in 0L until HORA } != true && hayInternet(c)) {
                intento = ahora
                (leerApple(ahora, anterior) ?: leerShazam(ahora, anterior))?.let { nuevo ->
                    runCatching { archivo(c).writeText(json.encodeToString(nuevo)) }
                    clasificacion = armar(nuevo, enlaces)
                }
            }
        }
        resolverTodas(c)
    }

    /**
     * Las portadas de las 100, de a poco y de fondo (en orden, de la 1 a la 100): una cada [PAUSA_MS] y con el freno
     * de lo de fondo. Lo encontrado se guarda para siempre; lo que no salió se vuelve a intentar a los 3 días.
     */
    private suspend fun resolverTodas(c: Context) {
        if (!resolviendo.compareAndSet(false, true)) return
        try {
            val faltan = clasificacion?.cien?.canciones.orEmpty().filter { it.ytId == null }
            for (cancion in faltan) {
                if (!hayInternet(c) || BloqueoYt.activo(c)) break
                val marca = ids(c)[clave(cancion.titulo, cancion.artista)]
                if (marca != null && sinEncontrarReciente(marca)) continue
                YtDlp.deFondo { resolver(c, cancion, deFondo = true) }
                kotlinx.coroutines.delay(PAUSA_MS)
            }
        } finally {
            resolviendo.set(false)
        }
    }

    // A 1.5 s la primera pasada sola daba ~40 búsquedas por minuto y empujaba el pico de pedidos hacia el freno;
    // las portadas no corren prisa.
    private const val PAUSA_MS = 3_000L
    private const val REINTENTO_MS = 3 * 24 * HORA
    private val resolviendo = java.util.concurrent.atomic.AtomicBoolean(false)

    /** "!<ms>" = se buscó y no salió (cuándo). */
    private fun sinEncontrarReciente(v: String) =
        v.startsWith("!") && System.currentTimeMillis() - (v.drop(1).toLongOrNull() ?: 0L) in 0L until REINTENTO_MS

    /**
     * ¿Este resultado de YouTube es la canción del top? Sin lo de entre paréntesis, un título dentro del otro
     * ("Si No Es Contigo" y "Si No Es Contigo - En Vivo"), y basta con uno de los artistas de la colaboración.
     */
    internal fun coincide(tituloTop: String, artistaTop: String, tituloYt: String, artistaYt: String): Boolean {
        val a = normalTexto(tituloTop)
        val b = normalTexto(tituloYt)
        if (a.isEmpty() || b.isEmpty()) return false
        // Contenido sí, pero no un título corto dentro de uno largo ("Amor" no es "Amor Prohibido").
        val corto = minOf(a.length, b.length)
        val titulo = a == b || (corto >= 6 && corto * 2 >= maxOf(a.length, b.length) && (a.contains(b) || b.contains(a)))
        if (!titulo) return false
        val deYt = artistasDe(artistaYt).map(::normalTexto).filter { it.isNotEmpty() } + normalTexto(artistaYt)
        return artistasDe(artistaTop).map(::normalTexto).filter { it.length >= 2 }.any { n ->
            deYt.any { it.contains(n) || (it.length >= 4 && n.contains(it)) }
        }
    }

    private fun clave(titulo: String, artista: String) = normalTexto(titulo) + "|" + normalTexto(artista)

    internal fun armar(g: Guardado, ids: Map<String, String>): Clasificacion {
        val puestos = mutableMapOf<String, Puesto>()
        val canciones = g.entradas.mapIndexed { i, e ->
            val partes = ids[clave(e.titulo, e.artista)]?.takeUnless { it.startsWith("!") }?.split('\t')
            val id = partes?.firstOrNull()?.takeIf { it.isNotBlank() }
            val k = if (id == null) "top:${e.id}" else "yt:$id"
            puestos[k] = Puesto(i + 1, g.anteriores[e.id]?.minus(i + 1), e.genero)
            Recomendacion(clave = k, titulo = e.titulo, artista = e.artista, portada = partes?.getOrNull(1), ytId = id)
        }
        val fecha = Instant.ofEpochMilli(g.actualizado).atZone(ZoneId.of("America/Mexico_City"))
            .format(DateTimeFormatter.ofPattern("d MMM", Locale("es", "MX")))
        fun lista(n: Int) = ListaYt(id = "onix-top-mx-$n", titulo = "Top $n México", autor = "${g.fuente} · $fecha",
            portada = canciones.first().portada, canciones = canciones.take(n), total = n)
        return Clasificacion(lista(50), lista(100), puestos)
    }

    suspend fun resolver(context: Context, c: Recomendacion, deFondo: Boolean = false): Recomendacion? =
        withContext(Dispatchers.IO) {
            if (c.ytId != null) return@withContext c
            candado.withLock {
                val enlaces = ids(context).toMutableMap()
                val k = clave(c.titulo, c.artista)
                val ya = enlaces[k]
                // De fondo se respeta el "no salió" reciente; si lo tocas tú, se vuelve a buscar.
                if (ya == null || (ya.startsWith("!") && !(deFondo && sinEncontrarReciente(ya)))) {
                    if (!hayInternet(context)) return@withLock null
                    val resultados = ContadorYt.comoFondo(deFondo) {
                        InnerTube.buscar("${c.artista} ${c.titulo}", InnerTube.SOLO_CANCIONES, 5)
                    } ?: return@withLock null
                    val r = resultados.firstOrNull {
                        !it.ytId.isNullOrBlank() && coincide(c.titulo, c.artista, it.titulo, it.artista)
                    }
                    enlaces[k] = r?.let { it.ytId + (it.portada?.let { p -> "\t$p" } ?: "") } ?: "!${System.currentTimeMillis()}"
                    runCatching { archivoIds(context).writeText(json.encodeToString(enlaces.toMap())) }
                    if (r == null) return@withLock null
                } else if (ya.startsWith("!")) {
                    return@withLock null
                }
                val partes = enlaces.getValue(k).split('\t')
                val resuelta = c.copy(clave = "yt:${partes[0]}", ytId = partes[0], portada = partes.getOrNull(1))
                clasificacion?.let { top ->
                    val puesto = top.puestos[c.clave] ?: return@let
                    fun actualizar(l: ListaYt) = l.copy(canciones = l.canciones.map { if (it.clave == c.clave) resuelta else it })
                    clasificacion = Clasificacion(actualizar(top.lista), actualizar(top.cien),
                        top.puestos - c.clave + (resuelta.clave to puesto))
                }
                resuelta
            }
        }

    internal fun interpretar(texto: String, ahora: Long, anterior: Guardado? = null): Guardado? = runCatching {
        val feed = (json.parseToJsonElement(texto) as JsonObject)["feed"] as JsonObject
        fun JsonObject.campo(k: String) = (get(k) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        require(feed.campo("country") == "mx")
        val fecha = requireNotNull(feed.campo("updated"))
        val actualizado = runCatching { ZonedDateTime.parse(fecha, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }
            .getOrElse { Instant.parse(fecha) }.toEpochMilli()
        require(anterior == null || anterior.fuente != APPLE || actualizado >= anterior.actualizado)
        val entradas = (feed["results"] as JsonArray).map { r ->
            val o = r as JsonObject
            require(o.campo("kind") == "songs")
            val genero = (o["genres"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.campo("name") }
                ?.firstOrNull { it != "Música" && it != "Music" }
            Entrada(requireNotNull(o.campo("id")), requireNotNull(o.campo("name")), requireNotNull(o.campo("artistName")), genero)
        }
        require(entradas.map { it.id }.distinct().size == CUANTAS)
        Guardado(ahora, actualizado, entradas, previos(anterior?.takeIf { it.fuente == APPLE }, entradas), APPLE)
            .takeIf { it.vigente(ahora) }
    }.getOrNull()

    /** Los puestos de antes, si la lista cambió; si es la misma, se conservan los cambios que ya tenía. */
    private fun previos(anterior: Guardado?, entradas: List<Entrada>) = when {
        anterior == null -> emptyMap()
        anterior.entradas.map { it.id } == entradas.map { it.id } -> anterior.anteriores
        else -> anterior.entradas.mapIndexed { i, e -> e.id to i + 1 }.toMap()
    }

    /**
     * El Top 200 México de Shazam viene en CSV: un renglón con la fecha, luego `Rank,Artist,Title`. Se toman los
     * primeros 100. Su fecha no es confiable de leer, así que cuenta desde que se bajó.
     */
    internal fun interpretarShazam(texto: String, ahora: Long, anterior: Guardado? = null): Guardado? = runCatching {
        val renglones = texto.removePrefix("\uFEFF").lineSequence().map(::camposCsv).toList()
        val inicio = renglones.indexOfFirst { r -> r.map { it.trim().lowercase() } == listOf("rank", "artist", "title") }
        require(inicio >= 0)
        val entradas = renglones.drop(inicio + 1).mapNotNull { r ->
            val puesto = r.getOrNull(0)?.trim()?.toIntOrNull() ?: return@mapNotNull null
            val artista = r.getOrNull(1)?.trim().orEmpty()
            val titulo = r.getOrNull(2)?.trim().orEmpty()
            if (artista.isEmpty() || titulo.isEmpty()) null else puesto to Entrada("sz-" + clave(titulo, artista), titulo, artista, null)
        }.sortedBy { it.first }.map { it.second }.distinctBy { it.id }.take(CUANTAS)
        require(entradas.size == CUANTAS)
        Guardado(ahora, ahora, entradas, previos(anterior?.takeIf { it.fuente == SHAZAM }, entradas), SHAZAM)
    }.getOrNull()

    /** Un renglón de CSV con comillas (`"a, b"` y `""` dentro). */
    internal fun camposCsv(linea: String): List<String> {
        val campos = mutableListOf<String>()
        val actual = StringBuilder()
        var comillas = false
        var i = 0
        while (i < linea.length) {
            val ch = linea[i]
            when {
                comillas && ch == '"' && linea.getOrNull(i + 1) == '"' -> { actual.append('"'); i++ }
                ch == '"' -> comillas = !comillas
                ch == ',' && !comillas -> { campos.add(actual.toString()); actual.clear() }
                ch != '\r' -> actual.append(ch)
            }
            i++
        }
        campos.add(actual.toString())
        return campos
    }

    private fun pedirTexto(url: String, shazam: Boolean = false): String? = runCatching {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        // Sin estos encabezados Shazam contesta con su página web en vez de los datos.
        if (shazam) {
            c.setRequestProperty("X-Shazam-Platform", "IPHONE")
            c.setRequestProperty("X-Shazam-AppVersion", "14.1.0")
            c.setRequestProperty("Accept", "*/*")
            c.setRequestProperty("Accept-Language", "es-MX")
            c.setRequestProperty("User-Agent", "Shazam/3685 CFNetwork/1485 Darwin/23.1.0")
        }
        try {
            if (c.responseCode !in 200..299) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }.getOrNull()

    private fun leerShazam(ahora: Long, anterior: Guardado?): Guardado? {
        val base = "https://www.shazam.com/services/charts"
        pedirTexto("$base/csv/top-200/mexico/", shazam = true)?.let { interpretarShazam(it, ahora, anterior) }?.let { return it }
        // Si cambiaron el nombre del país en la dirección, se busca en su lista de lugares.
        val lugares = pedirTexto("$base/locations", shazam = true) ?: return null
        val nombre = runCatching {
            ((json.parseToJsonElement(lugares) as JsonObject)["countries"] as JsonArray).map { it as JsonObject }
                .first { (it["id"] as? JsonPrimitive)?.contentOrNull == "MX" }["urlName"].let { (it as JsonPrimitive).content }
        }.getOrNull()?.takeIf { it != "mexico" } ?: return null
        return pedirTexto("$base/csv/top-200/$nombre/", shazam = true)?.let { interpretarShazam(it, ahora, anterior) }
    }

    private fun leerApple(ahora: Long, anterior: Guardado?): Guardado? {
        for (host in listOf("rss.applemarketingtools.com", "rss.marketingtools.apple.com")) {
            val texto = pedirTexto("https://$host/api/v2/mx/music/most-played/$CUANTAS/songs.json") ?: continue
            return interpretar(texto, ahora, anterior)
        }
        return null
    }
}
