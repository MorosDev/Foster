package dev.moros.onix.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.async

/**
 * Links de Foster para compartir canciones (página en https://onixmusic.pages.dev, repo MorosDev.github.io).
 *  - Normal: `onixmusic.pages.dev/c/<id de YouTube>`. La página (y la tarjeta de WhatsApp) saca título y artista de YouTube.
 *  - Oculta: `onixmusic.pages.dev/o/<código>` = el id revuelto (`ocultar`). No dice cuál es hasta que la escuchas.
 *  - Viejos (siguen funcionando): `morosdev.github.io/c/?v=…&t=…&a=…`. SoundCloud usa ese formato (su id no sirve solo).
 * Revolver el id NO es seguridad: es un juego para que no se vea a simple vista.
 */
object Compartir {
    const val DOMINIO = "onixmusic.pages.dev"
    const val DOMINIO_VIEJO = "morosdev.github.io"
    val DOMINIOS = setOf(DOMINIO, DOMINIO_VIEJO)

    private const val ALFABETO = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private val ID = Regex("^[A-Za-z0-9_-]{6,}$")

    /** Lo que trae un link de Foster. [titulo]/[artista] solo vienen en los links viejos. */
    data class Enlace(val id: String, val oculta: Boolean, val titulo: String = "", val artista: String = "", val codigo: String = "") {
        /** Con qué se recuerda que ya se destapó: cada link oculto por su cuenta (no por canción). */
        val claveRevelada: String get() = if (oculta) "o:$codigo" else id
    }

    fun ocultar(id: String): String = id.reversed().mapIndexed { i, c ->
        ALFABETO[(ALFABETO.indexOf(c) + 23 + i * 7) % 64]
    }.joinToString("")

    fun desocultar(codigo: String): String? {
        val s = StringBuilder()
        codigo.forEachIndexed { i, c ->
            val k = ALFABETO.indexOf(c)
            if (k < 0) return null
            s.append(ALFABETO[((k - 23 - i * 7) % 64 + 64) % 64])
        }
        return s.reverse().toString()
    }

    /** null = no es un link de canción de Foster. */
    fun leer(u: Uri): Enlace? {
        if (u.host !in DOMINIOS) return null
        val partes = u.pathSegments.filter { it.isNotBlank() }
        val enlace = when {
            partes.size == 2 && partes[0] == "c" -> Enlace(partes[1], oculta = false)
            partes.size == 2 && partes[0] == "o" -> desocultar(partes[1])?.let { Enlace(it, oculta = true, codigo = partes[1]) }
            else -> u.getQueryParameter("v")?.let {
                Enlace(it, oculta = false, titulo = u.getQueryParameter("t").orEmpty(), artista = u.getQueryParameter("a").orEmpty())
            }
        }
        return enlace?.takeIf { ID.matches(it.id) }
    }

    /** Título y artista desde YouTube (oEmbed), para cuando YouTube Music no responde. */
    suspend fun datosOembed(id: String): Pair<String, String>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (Remotas.esSoundCloud(id) || !Servicio.YOUTUBE.activo) return@withContext null
        runCatching {
            val url = "https://www.youtube.com/oembed?format=json&url=" + java.net.URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8")
            val c = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 10_000 }
            if (c.responseCode != 200) return@runCatching null
            val j = org.json.JSONObject(c.inputStream.bufferedReader().readText())
            val titulo = j.optString("title").trim()
            val artista = j.optString("author_name").replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "").replace(Regex("VEVO$"), "").trim()
            titulo.takeIf { it.isNotBlank() }?.let { it to artista }
        }.getOrNull()
    }

    /** Se puede mandar oculta (las de SoundCloud no: su página no sabría qué canción es). */
    fun admiteOculta(id: String) = !Remotas.esSoundCloud(id)

    fun link(id: String, titulo: String, artista: String, oculta: Boolean): String = when {
        oculta -> "https://$DOMINIO/o/${ocultar(id)}"
        Remotas.esSoundCloud(id) -> {
            fun c(t: String) = java.net.URLEncoder.encode(t, "UTF-8")
            "https://$DOMINIO/c/?v=${c(id)}&t=${c(titulo)}&a=${c(artista)}"
        }
        else -> "https://$DOMINIO/c/$id"
    }

    /** El mensaje que se manda (♫, solo el artista principal, "── Escucha en Foster ──"). */
    fun mensaje(id: String, titulo: String, artista: String, oculta: Boolean): String {
        val principal = artistaPrincipal(artista)
        val enlace = link(id, titulo, principal, oculta)
        return if (oculta) "♫ Canción oculta\n── Escúchala en Foster ──\n$enlace"
        else buildString {
            append("♫ ").append(titulo).append('\n')
            if (principal.isNotBlank()) append(principal).append('\n')
            append("── Escucha en Foster ──\n").append(enlace)
        }
    }

    // ── Ocultas ya reveladas (al volver a abrir el link ya no se esconden) ──
    private fun prefs(context: Context) = context.getSharedPreferences("compartidas", Context.MODE_PRIVATE)

    fun revelada(context: Context, id: String): Boolean = prefs(context).getStringSet("reveladas", emptySet())!!.contains(id)

    fun revelar(context: Context, id: String) {
        val p = prefs(context)
        val ya = p.getStringSet("reveladas", emptySet())!!
        if (id !in ya) p.edit().putStringSet("reveladas", (ya + id).toList().takeLast(500).toSet()).apply()
    }

    // ── Playlists (link corto: la lista se guarda en Cloudflare KV y el link es /p/<código>) ──

    /** Lo que trae un link de playlist. [canciones] en orden; las que tengas suenan de tu archivo. */
    data class PlaylistCompartida(val codigo: String, val nombre: String, val oculta: Boolean, val canciones: List<CancionGuardada>)

    private val CODIGO = Regex("^[A-Za-z0-9]{6,12}$")

    /** El código si es un link de playlist de Foster (`onixmusic.pages.dev/p/<código>`). */
    fun codigoPlaylist(u: Uri): String? {
        if (u.host != DOMINIO) return null
        val partes = u.pathSegments.filter { it.isNotBlank() }
        return partes.getOrNull(1)?.takeIf { partes.size == 2 && partes[0] == "p" && CODIGO.matches(it) }
    }

    /**
     * Sube la playlist y devuelve (link, cuántas quedaron fuera). Las tuyas se buscan en YouTube Music (de 4 en 4);
     * las que no se encuentran se omiten. null = no se pudo subir.
     */
    /** El motivo del último fallo de [subirPlaylist] (para el aviso). */
    @Volatile var ultimoError: String = ""

    suspend fun subirPlaylist(
        context: Context,
        nombre: String,
        canciones: List<dev.moros.onix.data.Song>,
        oculta: Boolean,
        /** Cuántas van (de [canciones].size), para la barra de avance. */
        onAvance: (Int) -> Unit = {},
    ): Pair<String, Int>? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (!Servicio.COMPARTIR.activo) {
                ultimoError = "los links están apagados en Ajustes"
                return@withContext null
            }
            // Lo ya encontrado se recuerda (archivo → código de YouTube): la segunda vez es casi instantáneo.
            val memoria = context.getSharedPreferences("ytids", Context.MODE_PRIVATE)
            val hechas = java.util.concurrent.atomic.AtomicInteger(0)
            val turno = kotlinx.coroutines.sync.Semaphore(6)
            val con = kotlinx.coroutines.coroutineScope {
                canciones.map { s ->
                    async {
                        turno.acquire()
                        try {
                            val id = Remotas.recomendacion(s)?.ytId
                                ?: memoria.getString(s.id.toString(), null)
                                // Máximo 12 s por canción: si una búsqueda se atora, esa se omite y las demás siguen.
                                ?: kotlinx.coroutines.withTimeoutOrNull(12_000) {
                                    runCatching { YouTubeMusica.buscarId(context, "${s.title} ${artistaPrincipal(s.artist)}") }.getOrNull()
                                }
                                    ?.also { memoria.edit().putString(s.id.toString(), it).apply() }
                            id?.takeUnless { Remotas.esSoundCloud(it) }?.let { s to it }
                        } finally {
                            turno.release()
                            onAvance(hechas.incrementAndGet())
                        }
                    }
                }.map { it.await() }
            }.filterNotNull()
            if (con.isEmpty()) { ultimoError = "no encontré sus canciones en YouTube Music"; return@withContext null }
            val cuerpo = org.json.JSONObject().apply {
                put("n", nombre)
                put("o", oculta)
                put("c", org.json.JSONArray().apply {
                    con.forEach { (s, id) ->
                        put(org.json.JSONObject().apply {
                            put("v", id); put("t", s.title); put("a", artistaPrincipal(s.artist)); put("d", (s.durationMs / 1000).toInt())
                        })
                    }
                })
            }.toString()
            runCatching {
                val c = (java.net.URL("https://$DOMINIO/api/playlist").openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("User-Agent", "Foster")
                }
                c.outputStream.use { it.write(cuerpo.toByteArray()) }
                if (c.responseCode != 200) {
                    val detalle = runCatching { c.errorStream?.bufferedReader()?.readText()?.take(120) }.getOrNull().orEmpty()
                    ultimoError = "la página respondió ${c.responseCode}" + if (detalle.startsWith("{")) " · " + detalle.substringAfter("\"error\":\"").substringBefore("\"") else ""
                    return@runCatching null
                }
                val codigo = org.json.JSONObject(c.inputStream.bufferedReader().readText()).optString("codigo").takeIf { CODIGO.matches(it) }
                if (codigo == null) ultimoError = "la página no regresó un código"
                codigo?.let { "https://$DOMINIO/p/$it" to (canciones.size - con.size) }
            }.onFailure { ultimoError = "${it.javaClass.simpleName}: ${it.message ?: ""}".take(120) }.getOrNull()
        }

    /** Lee una playlist compartida. null = no existe o no hay internet. */
    suspend fun leerPlaylist(codigo: String): PlaylistCompartida? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val c = (java.net.URL("https://$DOMINIO/api/p/$codigo").openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "Foster")
            }
            if (c.responseCode != 200) return@runCatching null
            val j = org.json.JSONObject(c.inputStream.bufferedReader().readText())
            val lista = j.getJSONArray("c")
            PlaylistCompartida(
                codigo = codigo,
                nombre = j.optString("n", "Playlist"),
                oculta = j.optBoolean("o", false),
                canciones = (0 until lista.length()).map { i ->
                    val x = lista.getJSONObject(i)
                    val v = x.getString("v")
                    CancionGuardada(
                        ytId = v,
                        titulo = x.optString("t"),
                        artista = x.optString("a"),
                        duracion = x.optInt("d"),
                        portada = if (Remotas.esSoundCloud(v)) null else InnerTube.portada(null, v),
                    )
                },
            )
        }.getOrNull()
    }

    /** Sin link (no se pudo armar): solo el nombre, para que siempre se pueda mandar. */
    fun soloNombre(titulo: String, artista: String): String {
        val principal = artistaPrincipal(artista)
        return "♫ $titulo" + if (principal.isNotBlank()) " — $principal" else ""
    }

    /** Lo mismo para una playlist: su nombre y sus canciones (las primeras 40). */
    fun soloNombres(nombre: String, canciones: List<Song>): String = buildString {
        append("♫ ").append(nombre).append('\n')
        canciones.take(40).forEach { s -> append("· ").append(s.title).append(" — ").append(artistaPrincipal(s.artist)).append('\n') }
        if (canciones.size > 40) append("… y ${canciones.size - 40} más")
    }.trimEnd()

    /** Por qué no se subió la playlist, en palabras de todos (el detalle técnico es [ultimoError]). */
    fun porQueNoSubio(): String = when {
        ultimoError.startsWith("no encontré") -> "No encontré sus canciones en YouTube Music y sin ellas no hay nada que mandar."
        ultimoError.startsWith("la página") -> "La página de Foster que guarda los links no respondió bien. Suele ser cosa de un rato."
        else -> "Se cortó la conexión mientras se subía."
    }

    fun mensajePlaylist(nombre: String, cuantas: Int, link: String, oculta: Boolean): String =
        if (oculta) "♫ Playlist oculta\n$cuantas canciones\n── Escúchala en Foster ──\n$link"
        else "♫ $nombre\n$cuantas canciones\n── Escúchala en Foster ──\n$link"
}
