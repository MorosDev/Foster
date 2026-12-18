package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.Page
import java.util.concurrent.ConcurrentHashMap

/** Un comentario de YouTube (solo para leer). */
data class Comentario(
    val id: String,
    val autor: String,
    val foto: String?,
    val texto: String,
    /** "hace 2 años", como lo dice YouTube. */
    val cuando: String,
    /** -1 = YouTube no lo dice. */
    val likes: Int,
    val likesTexto: String,
    val respuestas: Int,
    /** Para pedir sus respuestas ([Comentarios.respuestas]). */
    val paginaRespuestas: Page?,
    val fijado: Boolean,
    /** El canal del video le dio corazón. */
    val corazon: Boolean,
    /** Lo escribió el dueño del canal. */
    val delCanal: Boolean,
    val verificado: Boolean,
)

/** Los comentarios de un video: los que van leídos y la página para traer más. */
data class HiloComentarios(
    val videoId: String,
    /** Cuántos dice YouTube que tiene (0 o -1 = no lo dice). */
    val total: Int,
    val desactivados: Boolean,
    val comentarios: List<Comentario>,
    val siguiente: Page?,
)

/**
 * Comentarios de YouTube de lo que suena. De qué video salen: si es la versión "de audio" (casi nunca tiene comentarios),
 * su videoclip ligado en YouTube Music; si no, ella misma; y si ninguna tiene, el video más visto con ese título y artista.
 * Tus archivos se buscan primero en YouTube Music (lo encontrado se recuerda, igual que al compartir).
 * Todo con NewPipe/InnerTube; nada lanza.
 */
object Comentarios {
    sealed interface Resultado {
        data class Listo(val hilo: HiloComentarios) : Resultado
        /** Encontré el video pero no tiene comentarios (o están desactivados). */
        data object SinComentarios : Resultado
        /** No es algo de YouTube (radio, SoundCloud) o no encontré la canción. */
        data object SinVideo : Resultado
        /** YouTube no respondió. */
        data object Fallo : Resultado
    }

    /** Lo ya leído en esta sesión, por canción: abrir otra vez es instantáneo. */
    private val memoria = ConcurrentHashMap<String, Resultado>()

    fun clave(song: Song): String = Remotas.recomendacion(song)?.ytId ?: "f:${song.id}"

    /** Lo que ya se sabe de esta canción, sin pedir nada. */
    fun enMemoria(song: Song): Resultado? = memoria[clave(song)]

    /** ¿Ya se sabe su video sin buscar? (de internet, o un archivo tuyo ya encontrado). Para pedir de antemano sin gastar. */
    fun conIdConocido(context: Context, song: Song): Boolean =
        Remotas.recomendacion(song)?.ytId != null ||
            context.getSharedPreferences("ytids", Context.MODE_PRIVATE).contains(song.id.toString())

    /** Guarda lo que va leído (al bajar se agregan comentarios), para que al volver a abrir siga ahí. */
    fun recordar(song: Song, hilo: HiloComentarios) {
        memoria[clave(song)] = Resultado.Listo(hilo)
    }

    suspend fun abrir(context: Context, song: Song): Resultado = withContext(Dispatchers.IO) {
        memoria[clave(song)]?.let { return@withContext it }
        val r = buscar(context, song)
        // Un fallo de red no se recuerda: la próxima vez se vuelve a intentar.
        if (r != Resultado.Fallo) memoria[clave(song)] = r
        r
    }

    private suspend fun buscar(context: Context, song: Song): Resultado {
        if (Radios.esRadio(song)) return Resultado.SinVideo
        val propio = Remotas.recomendacion(song)?.ytId
        if (propio != null && Remotas.esSoundCloud(propio)) return Resultado.SinVideo
        val ytids = context.getSharedPreferences("ytids", Context.MODE_PRIVATE)
        val id = propio
            ?: ytids.getString(song.id.toString(), null)
            ?: withTimeoutOrNull(12_000) {
                runCatching { YouTubeMusica.buscarId(context, "${song.title} ${artistaPrincipal(song.artist)}") }.getOrNull()
            }?.also { ytids.edit().putString(song.id.toString(), it).apply() }
        val probados = LinkedHashSet<String>()
        if (id != null) {
            InnerTube.videoclipDe(id)?.takeIf { it.isNotEmpty() }?.let { probados += it }
            probados += id
        }
        var respondio = false
        for (v in probados) {
            val h = NewPipeYt.comentarios(v) ?: continue
            respondio = true
            if (h.comentarios.isNotEmpty()) return Resultado.Listo(h)
        }
        // Último intento: el video más visto con ese título y artista.
        val otro = InnerTube.buscarYoutube("${song.title} ${artistaPrincipal(song.artist)}", 3)
            ?.firstOrNull { it.ytId != null && it.ytId !in probados }?.ytId
        if (otro != null) {
            val h = NewPipeYt.comentarios(otro)
            if (h != null) {
                respondio = true
                if (h.comentarios.isNotEmpty()) return Resultado.Listo(h)
            }
        }
        return when {
            id == null && otro == null -> Resultado.SinVideo
            respondio -> Resultado.SinComentarios
            else -> Resultado.Fallo
        }
    }

    /** La siguiente tanda de comentarios. null = falló. */
    suspend fun mas(hilo: HiloComentarios): HiloComentarios? = withContext(Dispatchers.IO) {
        val pagina = hilo.siguiente ?: return@withContext hilo
        val (nuevos, siguiente) = NewPipeYt.masComentarios(hilo.videoId, pagina) ?: return@withContext null
        val ya = hilo.comentarios.map { it.id }.toSet()
        hilo.copy(comentarios = hilo.comentarios + nuevos.filter { it.id !in ya }, siguiente = siguiente)
    }

    /** Las respuestas de un comentario (una tanda), y la página para traer más. null = falló. */
    suspend fun respuestas(videoId: String, pagina: Page): Pair<List<Comentario>, Page?>? = withContext(Dispatchers.IO) {
        NewPipeYt.masComentarios(videoId, pagina)
    }
}
