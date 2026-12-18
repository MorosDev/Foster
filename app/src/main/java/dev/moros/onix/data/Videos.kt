package dev.moros.onix.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * "Canción | Video": el videoclip oficial de lo que suena (el que YouTube Music tiene ligado a la canción).
 * En modo video el servicio cambia la canción actual de la cola por "onixvid://<videoId>" (imagen + el sonido del
 * propio video, juntos) sin tocar el resto de la cola; al regresar a "Canción" vuelve el audio de siempre.
 * Sin caché ni descargas: el video solo se ve con internet.
 */
object Videos {
    const val ESQUEMA = "onixvid"
    /** En los extras de MediaMetadata de la canción que suena como video: el id del video. */
    const val EXTRA = "onix_video"

    /** Canción → su videoclip ("" = no tiene). Solo en esta sesión. */
    private val videoclips = ConcurrentHashMap<String, String>()
    /** Video → sus links (imagen, sonido), 3 h. */
    private val enlaces = ConcurrentHashMap<String, Pair<Remotas.Enlace, Remotas.Enlace>>()
    private const val VIGENCIA = 3 * 60 * 60 * 1000L

    fun uriDe(videoId: String): Uri = Uri.parse("$ESQUEMA://$videoId")

    /** Lo ya sabido, sin pedir nada (null = aún no se sabe). */
    fun enMemoria(song: Song): String? = videoclips[Comentarios.clave(song)]

    /**
     * El videoclip de una canción, si tiene. Tus archivos se buscan una vez en YouTube Music (y se recuerda).
     */
    suspend fun videoclip(context: Context, song: Song): String? = withContext(Dispatchers.IO) {
        if (Radios.esRadio(song)) return@withContext null
        val clave = Comentarios.clave(song)
        videoclips[clave]?.let { return@withContext it.ifEmpty { null } }
        val ytids = context.getSharedPreferences("ytids", Context.MODE_PRIVATE)
        val id = Remotas.recomendacion(song)?.ytId
            ?: ytids.getString(song.id.toString(), null)
            // Tus archivos: una búsqueda rápida en YouTube Music (solo InnerTube, nada pesado). Se recuerda.
            ?: InnerTube.buscar("${song.title} ${artistaPrincipal(song.artist)}", InnerTube.SOLO_CANCIONES, 1)
                ?.firstOrNull()?.ytId?.also { ytids.edit().putString(song.id.toString(), it).apply() }
        if (id == null) {
            anotar("«${song.title}»: no la encontré en YouTube Music")
            return@withContext null
        }
        if (Remotas.esSoundCloud(id)) return@withContext null
        // 1) El videoclip ligado en YouTube Music ("Canción | Video"). "" = solo tiene la de audio; null = falló.
        val ligado = InnerTube.videoclipDe(id)
        // 2) Si no, el video oficial buscándolo: mismo título y mismo artista principal, entre los videos de YouTube Music.
        val buscado = if (!ligado.isNullOrEmpty()) null else {
            val titulo = normalTexto(song.title)
            val artista = normalTexto(artistaPrincipal(song.artist))
            InnerTube.buscar("${song.title} ${artistaPrincipal(song.artist)}", InnerTube.SOLO_VIDEOS, 5)?.firstOrNull { r ->
                val t = normalTexto(r.titulo)
                val a = normalTexto(artistaPrincipal(r.artista))
                r.ytId != null && titulo.isNotEmpty() && t.isNotEmpty() && (t == titulo || t.startsWith(titulo) || titulo.startsWith(t)) &&
                    artista.isNotEmpty() && (a == artista || a.contains(artista) || artista.contains(a))
            }?.ytId
        }
        val v = ligado?.takeIf { it.isNotEmpty() } ?: buscado
        anotar(
            "«${song.title}»: " + when {
                !ligado.isNullOrEmpty() -> "videoclip ligado"
                buscado != null -> "video encontrado buscando" + if (ligado == null) " (lo ligado falló)" else ""
                ligado == null -> "no se pudo preguntar a YouTube Music"
                else -> "sin video oficial"
            },
        )
        // Se recuerda lo seguro (encontrado, o YouTube Music dijo que no hay); un fallo se vuelve a intentar.
        if (v != null || ligado != null) videoclips[clave] = v.orEmpty()
        v
    }

    /** Qué pasó con el último videoclip que se buscó (Ajustes avanzados → ESTADO DE LAS FUENTES). */
    var diagnostico by androidx.compose.runtime.mutableStateOf("Sin buscar todavía")
        private set
    private val principal = android.os.Handler(android.os.Looper.getMainLooper())
    private fun anotar(texto: String) = principal.post { diagnostico = texto }

    /**
     * El link de la imagen ("/v") o del sonido ("/a") del video. Lo llama el reproductor al cargar (bloquea).
     * Con Wi-Fi hasta 720p; con datos, hasta 480p.
     */
    fun enlace(context: Context, videoId: String, parte: String): Remotas.Enlace {
        val ahora = System.currentTimeMillis()
        val par = enlaces[videoId]?.takeIf { ahora - it.first.cuando < VIGENCIA }
            ?: videoYSonido(context, videoId, if (Rendimiento.conWifi(context)) 720 else 480)?.also { enlaces[videoId] = it }
            ?: throw IOException("No pude sacar el video $videoId")
        return if (parte == "v") par.first else par.second
    }

    /**
     * La imagen (mp4/H.264 sin sonido, la más alta hasta [maxAlto]) y el sonido de ESE video (un videoclip no siempre
     * dura ni suena igual que la versión de audio), por la cadena de [Enlaces]. Los dos links ya probados.
     */
    private fun videoYSonido(context: Context, id: String, maxAlto: Int): Pair<Remotas.Enlace, Remotas.Enlace>? =
        Enlaces.conseguir(context, id, EstadoFuentes.Tarea.VIDEO) { f ->
            val imagen = f.videos
                .filter { it.mp4 && it.altura in 1..maxAlto }
                .sortedWith(compareByDescending<OpcionVideo> { it.altura }.thenBy { it.fps > 30 })
                .take(3)
                .firstOrNull { Enlaces.responde(it.url, f.cabeceras) } ?: return@conseguir null
            val sonido = f.audios.take(2).firstOrNull { Enlaces.responde(it, f.cabeceras) } ?: return@conseguir null
            val ahora = System.currentTimeMillis()
            Remotas.Enlace(imagen.url, f.cabeceras, f.duracionMs, ahora) to Remotas.Enlace(sonido, f.cabeceras, f.duracionMs, ahora)
        }
}
