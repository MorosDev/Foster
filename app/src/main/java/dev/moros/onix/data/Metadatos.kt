package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dev.moros.onix.playback.VolumenParejo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Lo que editaste de una canción en Foster: título, artista, álbum, portada propia y volumen (dB). Las de internet solo llevan
 * portada: su ID sale del de YouTube ([Remotas.idDe]), así que es el mismo cada vez que la canción aparece.
 * Se guarda en Foster (`filesDir/metadatos.json` y `filesDir/portadas/cancion-<id>.jpg`), NO en el archivo:
 * así no hace falta permiso para tocar tus archivos y no se rompe nada. Las demás apps siguen viendo lo original.
 */
@Serializable
data class AjusteCancion(
    val titulo: String? = null,
    val artista: String? = null,
    val album: String? = null,
    /** Volumen propio de la canción en dB (-12 a +12). 0 = sin cambio. */
    val ganancia: Float = 0f,
    val portada: Boolean = false,
) {
    val vacio: Boolean get() = titulo == null && artista == null && album == null && ganancia == 0f && !portada
}

object Metadatos {
    private val json = Json { ignoreUnknownKeys = true }
    private var mapa: MutableMap<String, AjusteCancion>? = null
    /** Las que llevan portada propia, aparte: se pregunta por cada miniatura al dibujar y ahí no se puede esperar a [mapa]. */
    @Volatile private var conFoto: Set<String> = emptySet()

    /** Cambia cada vez que se edita algo (para recargar portadas y la biblioteca). */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private fun archivo(context: Context) = File(context.filesDir, "metadatos.json")
    fun nombreDePortada(id: Long) = "cancion-$id.jpg"
    fun archivoPortada(context: Context, id: Long) = File(PortadasVivas.carpeta(context), nombreDePortada(id))

    @Synchronized
    fun cargar(context: Context): Map<String, AjusteCancion> =
        mapa ?: (runCatching { json.decodeFromString<Map<String, AjusteCancion>>(archivo(context).readText()) }.getOrNull()
            .orEmpty().toMutableMap()).also { mapa = it; contarFotos(it) }

    private fun contarFotos(m: Map<String, AjusteCancion>) { conFoto = m.filterValues { it.portada }.keys.toSet() }

    fun de(context: Context, id: Long): AjusteCancion = cargar(context)[id.toString()] ?: AjusteCancion()

    fun guardar(context: Context, id: Long, ajuste: AjusteCancion) = guardarVarias(context, mapOf(id to ajuste))

    @Synchronized
    private fun guardarVarias(context: Context, ajustes: Map<Long, AjusteCancion>) {
        val m = cargar(context) as MutableMap
        ajustes.forEach { (id, ajuste) -> if (ajuste.vacio) m.remove(id.toString()) else m[id.toString()] = ajuste }
        val tmp = File(context.filesDir, "metadatos.json.tmp")
        tmp.writeText(json.encodeToString(m.toMap()))
        tmp.renameTo(archivo(context))
        contarFotos(m)
        _version.value++
    }

    /** Pone la misma portada a [ids]: [foto] ya cortada a cuadro y, si se mueve, [viva]. */
    fun ponerPortada(context: Context, ids: List<Long>, foto: File, viva: Viva?) {
        // La suya no se copia sobre sí misma: `copyTo` borra primero el destino.
        ids.map { archivoPortada(context, it) }.filter { it != foto }.forEach { foto.copyTo(it, overwrite = true) }
        PortadasVivas.poner(context, ids.map(::nombreDePortada), viva)
        guardarVarias(context, ids.associateWith { de(context, it).copy(portada = true) })
    }

    fun quitarPortada(context: Context, ids: List<Long>) = dejarOriginal(context, ids, null)

    /** Regresa a [ids] su portada original; [viva] = lo que se mueve sobre ella (null = quieta). */
    fun dejarOriginal(context: Context, ids: List<Long>, viva: Viva?) {
        PortadasVivas.poner(context, ids.map(::nombreDePortada), viva)
        val con = ids.filter { de(context, it).portada }
        if (con.isEmpty()) return
        con.forEach { archivoPortada(context, it).delete() }
        guardarVarias(context, con.associateWith { de(context, it).copy(portada = false) })
    }

    /**
     * Le quita lo que se le puso para moverse (o quedarse quieta), sin tocar su foto: vuelve a hacer lo que las demás. También a su otra copia, si la descargaste de internet: guardan
     * cada quien lo suyo, y quitándoselo a una sola parecía que el cambio se deshacía según de dónde la tocaras.
     */
    fun comoLasDemas(context: Context, id: Long) = PortadasVivas.poner(context, (listOf(id) + VolumenParejo.otrasCopias(context, id)).map(::nombreDePortada), null)

    /** Al descargar una de internet a la que ya le habías puesto portada, el archivo se queda con ella. */
    fun heredarPortada(context: Context, internet: Long, archivo: Long) {
        if (de(context, archivo).portada) return
        val foto = archivoPortada(context, internet)
        val viva = vivaDe(context, internet)
        runCatching {
            if (de(context, internet).portada && foto.exists()) ponerPortada(context, listOf(archivo), foto, viva)
            else if (viva != null) dejarOriginal(context, listOf(archivo), viva)
        }
    }

    /** Lo que se mueve en la portada de una canción, si le pusiste algo. */
    fun vivaDe(context: Context, id: Long): Viva? = PortadasVivas.de(context, nombreDePortada(id))

    /** La canción con lo que editaste encima. */
    fun aplicar(context: Context, song: Song): Song {
        val a = cargar(context)[song.id.toString()] ?: return song
        return song.copy(
            title = a.titulo ?: song.title,
            artist = a.artista ?: song.artist,
            album = a.album ?: song.album,
        )
    }

    /** ID de una canción por su uri: la de MediaStore (…/media/<id>) o la de una de internet. */
    fun idDeUri(uri: Uri): Long? = when (uri.scheme) {
        "content" -> uri.lastPathSegment?.toLongOrNull()
        Remotas.ESQUEMA -> uri.host?.let(Remotas::idDe)
        else -> null
    }

    /** Lo mismo por como viaja en la cola ([Remotas.mediaIdDe]). */
    fun idDeMedia(mediaId: String): Long? = if (mediaId.startsWith(Remotas.PREFIJO)) Remotas.idDe(mediaId.removePrefix(Remotas.PREFIJO)) else mediaId.toLongOrNull()

    /** ¿Le pusiste portada? Solo mira la memoria (se llena al abrir la app), para poder preguntarlo al dibujar. */
    fun conPortada(uri: Uri): Boolean = conFoto.isNotEmpty() && idDeUri(uri)?.toString() in conFoto

    /** Portada propia de una canción, si le pusiste una. */
    fun portadaPropia(context: Context, uri: Uri, sizePx: Int): Bitmap? {
        val id = idDeUri(uri) ?: return null
        if (!(cargar(context)[id.toString()]?.portada ?: false)) return null
        val f = archivoPortada(context, id)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= sizePx) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Ganancia (dB) de una canción por su mediaId, para el servicio. */
    fun gananciaDe(context: Context, mediaId: String): Float = mediaId.toLongOrNull()?.let { de(context, it).ganancia } ?: 0f
}
