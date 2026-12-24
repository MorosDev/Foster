package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.collectAsState

/** Carga la portada incrustada en cada archivo, con caché en memoria. */
object Artwork {
    /**
     * Medida en KB, no por cantidad: antes eran 240 imágenes sin importar su tamaño (en un celular de 2-3 GB podía
     * hacer que Android cerrara la app). Guarda las ya convertidas para Compose; el Bitmap sale de ahí.
     */
    private val listas = object : LruCache<String, ImageBitmap>(Rendimiento.kbParaImagenes()) {
        override fun sizeOf(key: String, value: ImageBitmap) = (value.width * value.height * 4 / 1024).coerceAtLeast(1)
    }

    /** Suelta lo menos usado y deja [parte] de lo que cabe. Lo que está en pantalla no se pierde: lo sostiene ella. */
    fun aflojar(parte: Float) = listas.trimToSize((listas.maxSize() * parte).toInt())
    private val sinPortada = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Las de internet: la grande solo si se dibuja grande (reproductor). */
    private fun grande(sizePx: Int) = sizePx > ImagenRemota.CHICA * 5 / 4

    /**
     * Lo que ya está en memoria, al instante (sin hilo aparte). Sirve de valor inicial: así al cambiar de pestaña
     * las portadas que ya se vieron aparecen de una, sin parpadear.
     */
    fun enMemoria(uri: Uri, sizePx: Int): ImageBitmap? {
        deInternet(uri)?.let { url -> return ImagenRemota.enMemoria(url, grande(sizePx)) }
        return listas.get(clave(uri, sizePx))
    }

    /** Su portada de internet, si no le pusiste una tú. */
    private fun deInternet(uri: Uri): String? = if (Metadatos.conPortada(uri)) null else Remotas.portadaDe(uri)

    /** Algo que mostrar mientras llega la de verdad (la chica de una canción de internet). */
    fun provisional(uri: Uri): ImageBitmap? = deInternet(uri)?.let { ImagenRemota.enMemoria(it) }

    /** ¿Ya se sabe que no tiene portada? (para no mostrar un hueco mientras "carga" algo que no existe). */
    fun sinPortadaSabido(uri: Uri, sizePx: Int): Boolean = clave(uri, sizePx) in sinPortada

    suspend fun cargarLista(context: Context, uri: Uri, sizePx: Int): ImageBitmap? {
        enMemoria(uri, sizePx)?.let { return it }
        if (Metadatos.conPortada(uri)) cargarLocal(context, uri, sizePx)?.let { return it }
        Remotas.portadaDe(uri)?.let { url -> return ImagenRemota.cargarLista(url, grande(sizePx)) }
        // Radio en vivo: su logo (nunca se intenta leer el stream como si fuera un archivo).
        if (uri.scheme == "http" || uri.scheme == "https") return Radios.logoDeUri(uri)?.let { ImagenRemota.cargarLista(it, grande(sizePx)) }
        return cargarLocal(context, uri, sizePx)
    }

    /** La versión de lo editado va en la clave: al cambiar una portada propia, se vuelve a cargar. */
    private fun clave(uri: Uri, sizePx: Int) = "$uri@$sizePx#${Metadatos.version.value}"

    suspend fun load(context: Context, uri: Uri, sizePx: Int): Bitmap? {
        if (Metadatos.conPortada(uri)) cargarLista(context, uri, sizePx)?.let { return it.asAndroidBitmap() }
        Remotas.portadaDe(uri)?.let { url -> return ImagenRemota.cargarLista(url, grande(sizePx))?.asAndroidBitmap() }
        if (uri.scheme == "http" || uri.scheme == "https") return Radios.logoDeUri(uri)?.let { ImagenRemota.cargarLista(it, grande(sizePx)) }?.asAndroidBitmap()
        return (enMemoria(uri, sizePx) ?: cargarLocal(context, uri, sizePx))?.asAndroidBitmap()
    }

    private suspend fun cargarLocal(context: Context, uri: Uri, sizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = clave(uri, sizePx)
        listas.get(key)?.let { return@withContext it }
        if (key in sinPortada) return@withContext null
        // Portada que le pusiste tú en Foster.
        runCatching { Metadatos.portadaPropia(context, uri, sizePx) }.getOrNull()?.let { bmp ->
            return@withContext Rendimiento.ajustar(bmp, sizePx).asImageBitmap().also { listas.put(key, it) }
        }
        // Una de internet no tiene archivo donde buscar otra.
        if (uri.scheme == Remotas.ESQUEMA) return@withContext null
        val bmp = delArchivo(context, uri, sizePx)
        if (bmp == null) {
            sinPortada += key
            null
        } else {
            // Nunca más grande de lo que se dibuja, y ya lista para la GPU (sin tirón al aparecer).
            Rendimiento.ajustar(bmp, sizePx).asImageBitmap().also { listas.put(key, it) }
        }
    }

    /** La suya de siempre, aunque le hayas puesto otra (para enseñarla en el editor). No se guarda en memoria. */
    suspend fun original(context: Context, uri: Uri, sizePx: Int): ImageBitmap? =
        Remotas.portadaDe(uri)?.let { ImagenRemota.cargarLista(it, grande(sizePx)) }
            ?: if (uri.scheme != "content") null
            else withContext(Dispatchers.IO) { delArchivo(context, uri, sizePx)?.let { Rendimiento.ajustar(it, sizePx).asImageBitmap() } }

    private fun delArchivo(context: Context, uri: Uri, sizePx: Int): Bitmap? =
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) runCatching { context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null) }.getOrNull() else null)
            ?: fromFile(context, uri, sizePx)

    private fun fromFile(context: Context, uri: Uri, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bytes = retriever.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= sizePx && bounds.outHeight / (sample * 2) >= sizePx) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}

@Composable
fun rememberArtwork(uri: Uri?, size: Dp): ImageBitmap? {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    // Valor inicial desde la memoria: lo ya visto sale al instante (sin parpadeo al cambiar de pestaña).
    val version by Metadatos.version.collectAsState()
    val inicial = androidx.compose.runtime.remember(uri, px, version) { uri?.let { Artwork.enMemoria(it, px) ?: Artwork.provisional(it) } }
    val exacta = androidx.compose.runtime.remember(uri, px, version) { uri?.let { Artwork.enMemoria(it, px) } != null }
    // OJO: produceState no reinicia su valor al cambiar la canción; sin esto se quedaba la portada anterior.
    val bitmap by produceState(initialValue = inicial, uri, px, version) {
        value = inicial
        if (!exacta) value = uri?.let { Artwork.cargarLista(context, it, px) } ?: inicial
    }
    return bitmap
}
