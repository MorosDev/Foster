package dev.moros.onix.data

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

// ───────── Imágenes de internet (portadas de YouTube, fotos de artistas) ─────────
object ImagenRemota {
    /** Lado corto de la versión chica (filas, cuadros, tarjetas) y de la grande (reproductor, tarjetas grandes). */
    const val CHICA = 400
    const val GRANDE = 1080

    /**
     * En memoria, medido en KB (antes eran 120 imágenes a tamaño completo: hasta ~440 MB en un celular).
     * Un octavo de la memoria que Android le da a la app: en un celular económico ~16-24 MB.
     */
    private val listas = object : LruCache<String, ImageBitmap>(Rendimiento.kbParaImagenes()) {
        override fun sizeOf(key: String, value: ImageBitmap) = (value.width * value.height * 4 / 1024).coerceAtLeast(1)
    }

    /** Suelta lo menos usado y deja [parte] de lo que cabe. Lo que está en pantalla no se pierde: lo sostiene ella. */
    fun aflojar(parte: Float) = listas.trimToSize((listas.maxSize() * parte).toInt())

    /** No más de 4 a la vez: al deslizar rápido no se ahoga el celular decodificando. */
    private val turnos = kotlinx.coroutines.sync.Semaphore(4)

    private fun clave(url: String, grande: Boolean) = url + if (grande) "|g" else "|c"

    /** Lo que ya está en memoria, al instante (para no parpadear al volver a una pantalla). La grande sirve de chica. */
    fun enMemoria(url: String, grande: Boolean = false): ImageBitmap? {
        val chica = url.replace("/maxresdefault.", "/mqdefault.")
        return listas.get(clave(url, true)) ?: listas.get(clave(chica, true))
            ?: if (grande) null else (listas.get(clave(url, false)) ?: listas.get(clave(chica, false)))
    }

    suspend fun cargarLista(url: String, grande: Boolean = false): ImageBitmap? = enMemoria(url, grande) ?: traer(url, grande)

    /** Para el reproductor (Artwork): la grande. */
    suspend fun cargar(url: String): Bitmap? = cargarLista(url, grande = true)?.asAndroidBitmap()

    /** Las portadas de YouTube en grande ("maxresdefault") no siempre existen: entonces se usa la chica. */
    private suspend fun traer(url: String, grande: Boolean): ImageBitmap? =
        bajar(url, grande) ?: (if (url.contains("/maxresdefault.")) bajar(url.replace("/maxresdefault.", "/mqdefault."), grande) else null)
            ?: delColchon(url, grande)

    // ── Portadas del colchón: las de las canciones que se bajaron de reserva por si se va el internet ──
    @Volatile private var carpeta: java.io.File? = null

    fun iniciar(context: android.content.Context) {
        if (carpeta == null) carpeta = java.io.File(context.applicationContext.cacheDir, "colchon-portadas")
        if (disco == null) disco = java.io.File(context.applicationContext.cacheDir, "imagenes")
    }

    // ── En el celular: cada foto ya reducida se guarda aquí, así al volver a verla no se baja otra vez ──
    /** Lo que puede ocupar en el celular; lo que hace más tiempo no ves se borra solo. */
    const val LIMITE_DISCO = 60L * 1024 * 1024
    @Volatile private var disco: java.io.File? = null
    private val escrituras = java.util.concurrent.atomic.AtomicInteger()

    private fun enDisco(clave: String): java.io.File? =
        disco?.let { java.io.File(it, Integer.toHexString(clave.hashCode()) + "-" + clave.length + ".jpg") }

    /** Bloqueante. La foto guardada, ya del tamaño en que se dibuja. */
    private fun leerDisco(clave: String): ImageBitmap? {
        val f = enDisco(clave)?.takeIf { it.exists() } ?: return null
        return runCatching {
            val bmp = android.graphics.BitmapFactory.decodeFile(f.path) ?: return null
            bmp.prepareToDraw()
            // Que cuente como "vista hace poco" para que no sea la primera en borrarse.
            f.setLastModified(System.currentTimeMillis())
            bmp.asImageBitmap()
        }.getOrNull()
    }

    private fun guardarDisco(clave: String, bmp: Bitmap) {
        val f = enDisco(clave) ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = java.io.File(f.path + ".tmp")
            tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            tmp.renameTo(f)
        }
        if (escrituras.incrementAndGet() % 25 == 0) recortarDisco()
    }

    /** Si pasa del límite, se borran las que hace más tiempo no se ven hasta quedar en 80 %. */
    private fun recortarDisco() = runCatching {
        val archivos = disco?.listFiles()?.filter { it.isFile } ?: return@runCatching
        var total = archivos.sumOf { it.length() }
        if (total <= LIMITE_DISCO) return@runCatching
        for (f in archivos.sortedBy { it.lastModified() }) {
            if (total <= LIMITE_DISCO * 8 / 10) break
            total -= f.length()
            f.delete()
        }
    }

    /** Bytes que ocupan las fotos guardadas (bloqueante, para Ajustes). */
    fun ocupadoDisco(): Long = runCatching { disco?.listFiles()?.sumOf { it.length() } ?: 0L }.getOrDefault(0L)

    fun borrarDisco() {
        runCatching { disco?.deleteRecursively() }
    }

    private fun archivo(url: String): java.io.File? = carpeta?.let { java.io.File(it, Integer.toHexString(url.hashCode()) + "-" + url.length) }

    private fun leerBytes(url: String): ByteArray? = runCatching {
        if (FuentesRetiradas.contiene(url)) return@runCatching null
        if (!Servicio.YOUTUBE.activo && esDeYoutube(url)) return@runCatching null
        // Algunas miniaturas de YouTube llegan sin "https:" ("//i.ytimg.com/…"): así no se podían abrir.
        val c = URL(if (url.startsWith("//")) "https:$url" else url).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000
        c.readTimeout = 8_000
        try { c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
    }.getOrNull()

    /** Guarda la portada en el celular (bloqueante) para que se vea aunque se vaya el internet. */
    fun guardarParaColchon(url: String) {
        val f = archivo(url) ?: return
        if (f.exists()) return
        val bytes = leerBytes(url) ?: if (url.contains("/maxresdefault.")) leerBytes(url.replace("/maxresdefault.", "/mqdefault.")) else null
        bytes ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = java.io.File(f.path + ".tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(f)
        }
    }

    /** Al volver el internet: se borran las portadas de reserva. */
    fun borrarColchon() {
        runCatching { carpeta?.deleteRecursively() }
    }

    private suspend fun delColchon(url: String, grande: Boolean): ImageBitmap? = withContext(Dispatchers.IO) {
        val f = archivo(url)?.takeIf { it.exists() } ?: return@withContext null
        runCatching { Rendimiento.decodificar(f.readBytes(), if (grande) GRANDE else CHICA) }.getOrNull()
            ?.asImageBitmap()?.also { listas.put(clave(url, grande), it) }
    }

    private suspend fun bajar(url: String, grande: Boolean): ImageBitmap? {
        val k = clave(url, grande)
        // Primero del celular (milisegundos, sin esperar turno detrás de las que se están bajando).
        withContext(Dispatchers.IO) { leerDisco(k) }?.let { listas.put(k, it); return it }
        return turnos.withPermit {
            withContext(Dispatchers.IO) {
                listas.get(k) ?: runCatching {
                    val bytes = leerBytes(url) ?: return@runCatching null
                    Rendimiento.decodificar(bytes, if (grande) GRANDE else CHICA)?.also { guardarDisco(k, it) }
                }.getOrNull()?.asImageBitmap()?.also { listas.put(k, it) }
            }
        }
    }
}

/**
 * Como [rememberImagenRemota], pero también dice si la imagen NO se pudo traer (para poner otra cosa en su lugar,
 * p. ej. el collage de una lista). Mientras carga: (null, false).
 */
@Composable
fun rememberImagenRemotaOFallo(url: String?, grande: Boolean = false): Pair<ImageBitmap?, Boolean> {
    val inicial = androidx.compose.runtime.remember(url, grande) { url?.let { ImagenRemota.enMemoria(it, grande) } }
    val r by produceState(inicial to (url == null), url, grande) {
        value = inicial to (url == null)
        if (inicial == null && url != null) {
            val img = ImagenRemota.cargarLista(url, grande)
            value = img to (img == null)
        }
    }
    return r
}

@Composable
fun rememberImagenRemota(url: String?, grande: Boolean = false): ImageBitmap? {
    val inicial = androidx.compose.runtime.remember(url, grande) { url?.let { ImagenRemota.enMemoria(it, grande) } }
    val img by produceState(inicial, url, grande) {
        value = inicial
        if (inicial == null) value = url?.let { ImagenRemota.cargarLista(it, grande) }
    }
    return img
}

/** Fotos que sirve YouTube (miniaturas, portadas de YouTube Music, fotos de canales). */
internal fun esDeYoutube(url: String): Boolean {
    val host = runCatching { java.net.URI(if (url.startsWith("//")) "https:$url" else url).host }.getOrNull()?.lowercase() ?: return false
    return host.endsWith("ytimg.com") || host.endsWith("ggpht.com") || host.endsWith("googleusercontent.com") ||
        host.endsWith("youtube.com") || host.endsWith("googlevideo.com")
}
