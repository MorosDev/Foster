package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Lo que editaste de una canción en Foster: título, artista, álbum, portada propia y volumen (dB).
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

    /** Cambia cada vez que se edita algo (para recargar portadas y la biblioteca). */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private fun archivo(context: Context) = File(context.filesDir, "metadatos.json")
    fun archivoPortada(context: Context, id: Long) = File(File(context.filesDir, "portadas").apply { mkdirs() }, "cancion-$id.jpg")

    @Synchronized
    fun cargar(context: Context): Map<String, AjusteCancion> =
        mapa ?: (runCatching { json.decodeFromString<Map<String, AjusteCancion>>(archivo(context).readText()) }.getOrNull()
            .orEmpty().toMutableMap()).also { mapa = it }

    fun de(context: Context, id: Long): AjusteCancion = cargar(context)[id.toString()] ?: AjusteCancion()

    @Synchronized
    fun guardar(context: Context, id: Long, ajuste: AjusteCancion) {
        val m = cargar(context) as MutableMap
        if (ajuste.vacio) m.remove(id.toString()) else m[id.toString()] = ajuste
        val tmp = File(context.filesDir, "metadatos.json.tmp")
        tmp.writeText(json.encodeToString(m.toMap()))
        tmp.renameTo(archivo(context))
        _version.value++
    }

    /** Guarda una portada propia (reducida a 800 px). */
    fun guardarPortada(context: Context, id: Long, uri: Uri): Boolean = runCatching {
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return false
        val lado = minOf(bmp.width, bmp.height)
        val cuadrada = Bitmap.createBitmap(bmp, (bmp.width - lado) / 2, (bmp.height - lado) / 2, lado, lado)
        val final = if (lado > 800) Bitmap.createScaledBitmap(cuadrada, 800, 800, true) else cuadrada
        archivoPortada(context, id).outputStream().use { final.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        true
    }.getOrDefault(false)

    /** La canción con lo que editaste encima. */
    fun aplicar(context: Context, song: Song): Song {
        val a = cargar(context)[song.id.toString()] ?: return song
        return song.copy(
            title = a.titulo ?: song.title,
            artist = a.artista ?: song.artist,
            album = a.album ?: song.album,
        )
    }

    /** ID de una canción por su uri de MediaStore (…/media/<id>). */
    fun idDeUri(uri: Uri): Long? = if (uri.scheme == "content") uri.lastPathSegment?.toLongOrNull() else null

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
