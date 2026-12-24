package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Lo que se escogió de la galería para una portada o un fondo, ya leído y todavía sin guardar. */
class Material(
    val tipo: Tipo,
    /** Tal como se ve (ya derecho). */
    val ancho: Int,
    val alto: Int,
    /** La foto o, si se mueve, su primer cuadro. */
    val foto: Bitmap,
    /** De dónde se lee lo que se mueve: una copia del GIF en caché, o el video en la galería. */
    val uri: Uri,
    val duracionMs: Long = 0,
) {
    enum class Tipo { FOTO, ANIMADA, VIDEO }
}

/** Lo que salió al leerlo: o el material, o por qué no se pudo (dicho para la persona). */
sealed interface Lectura {
    class Lista(val material: Material) : Lectura
    class No(val porQue: String) : Lectura
}

/**
 * De un archivo de la galería a una portada: una foto cuadrada y, si se mueve, su animación. Todo pasa en el celular. Un video se
 * corta a unos segundos, a cuadro y sin sonido, para que pese poco y no le cueste al celular tenerlo dando vueltas.
 */
@androidx.annotation.OptIn(UnstableApi::class)
object PrepararPortada {
    /** Lo que dura la vuelta de un video. */
    const val VUELTA_MS = 8_000L
    /** Lado de la foto y del video ya guardados. */
    private const val LADO_FOTO = 1000
    private const val LADO_VIDEO = 720
    /** Lado corto con que se lee una foto: da para acercarla sin llenar la memoria. */
    private const val LADO_LECTURA = 1600
    private const val LARGO_CUADRO = 1920
    private const val TOPE_ANIMADA = 15L * 1024 * 1024

    // ───────── Leer ─────────

    suspend fun leer(context: Context, uri: Uri): Lectura = withContext(Dispatchers.IO) {
        try {
            if (context.contentResolver.getType(uri)?.startsWith("video/") == true) leerVideo(context, uri) else leerImagen(context, uri)
        } catch (e: Exception) {
            Lectura.No("No se pudo abrir ese archivo")
        } catch (e: OutOfMemoryError) {
            Lectura.No("Ese archivo es demasiado grande para tu celular")
        }
    }

    private fun leerImagen(context: Context, uri: Uri): Lectura {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            fun lee(o: BitmapFactory.Options) = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            val medida = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also(::lee)
            val veces = (minOf(medida.outWidth, medida.outHeight) / LADO_LECTURA).coerceAtLeast(1)
            val bmp = lee(BitmapFactory.Options().apply { inSampleSize = veces }) ?: return Lectura.No("No se pudo abrir esa imagen")
            return Lectura.Lista(Material(Material.Tipo.FOTO, bmp.width, bmp.height, bmp, uri))
        }
        var animada = false
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            animada = info.isAnimated
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val f = LADO_LECTURA.toFloat() / minOf(info.size.width, info.size.height)
            if (f < 1f) d.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
        }
        if (!animada) return Lectura.Lista(Material(Material.Tipo.FOTO, bmp.width, bmp.height, bmp, uri))
        val copia = File(context.cacheDir, "portada-nueva").apply { mkdirs() }.let { c ->
            // Las de otro día. Las de hoy no: puede haber una para la portada y otra para el fondo, las dos sin guardar.
            c.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000) it.delete() }
            File(c, "animada-${System.currentTimeMillis()}")
        }
        var van = 0L
        context.contentResolver.openInputStream(uri)?.use { entra ->
            copia.outputStream().use { sale ->
                val trozo = ByteArray(64 * 1024)
                while (true) {
                    val n = entra.read(trozo)
                    if (n < 0) break
                    van += n
                    if (van > TOPE_ANIMADA) break
                    sale.write(trozo, 0, n)
                }
            }
        }
        if (van > TOPE_ANIMADA) {
            copia.delete()
            return Lectura.No("Ese GIF pesa más de 15 MB. Prueba con uno más corto o con un video.")
        }
        return Lectura.Lista(Material(Material.Tipo.ANIMADA, bmp.width, bmp.height, bmp, Uri.fromFile(copia)))
    }

    private fun leerVideo(context: Context, uri: Uri): Lectura {
        val lector = MediaMetadataRetriever()
        try {
            lector.setDataSource(context, uri)
            fun dato(k: Int) = lector.extractMetadata(k)?.toLongOrNull() ?: 0L
            val dura = dato(MediaMetadataRetriever.METADATA_KEY_DURATION)
            // Ya sale derecho (con su giro aplicado): de él se toman las medidas, que solo se usan en proporción. De uno en 4K se pide
            // más chico: entero son 33 MB de memoria para algo que se ve en un cuadrito.
            val largo = maxOf(dato(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), dato(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
            val cuadro = if (largo > LARGO_CUADRO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)
                lector.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, LARGO_CUADRO, LARGO_CUADRO)
            else lector.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (cuadro == null || dura <= 0) return Lectura.No("Ese video no se puede leer")
            return Lectura.Lista(Material(Material.Tipo.VIDEO, cuadro.width, cuadro.height, cuadro, uri, dura))
        } finally {
            runCatching { lector.release() }
        }
    }

    // ───────── Guardar ─────────

    /** Lo que ya quedó listo para ponerse: la foto en un archivo temporal y, si se mueve, su animación ya en su carpeta. */
    class Hecha(val foto: File, val viva: Viva?)

    /**
     * Prepara [m] como se encuadró. [desdeMs] = dónde empieza la vuelta del video; [avance] va de 0 a 1 mientras se corta. Lanza si
     * no se pudo (p. ej. el celular no sabe leer ese video).
     */
    suspend fun hacer(context: Context, m: Material, e: Encuadre, desdeMs: Long, avance: (Float) -> Unit = {}): Hecha =
        preparar(context, m, e, desdeMs, PortadasVivas.carpeta(context), 1f, LADO_VIDEO, LADO_VIDEO, avance)

    /** Lo mismo para el fondo del reproductor: más alto que ancho, y todo queda ya en su carpeta. */
    suspend fun hacerFondo(context: Context, m: Material, e: Encuadre, desdeMs: Long, avance: (Float) -> Unit = {}): FondoPropio {
        val carpeta = FondosPropios.carpeta(context)
        val hecha = preparar(context, m, e, desdeMs, carpeta, FondoPropio.FORMA, FondoPropio.ANCHO, FondoPropio.ALTO, avance)
        return withContext(Dispatchers.IO) {
            val nombre = hecha.foto.name
            hecha.foto.copyTo(File(carpeta, nombre), overwrite = true)
            hecha.foto.delete()
            FondoPropio(foto = nombre, archivo = hecha.viva?.archivo.orEmpty(), encuadre = hecha.viva?.encuadre ?: Encuadre())
        }
    }

    private suspend fun preparar(
        context: Context, m: Material, e: Encuadre, desdeMs: Long, carpeta: File, forma: Float, ancho: Int, alto: Int, avance: (Float) -> Unit,
    ): Hecha {
        val ahora = System.currentTimeMillis()
        val foto = File(File(context.cacheDir, "portada-nueva").apply { mkdirs() }, "foto-$ahora.jpg")
        val c = e.cuadro(m.ancho, m.alto, forma)
        return when (m.tipo) {
            Material.Tipo.FOTO -> withContext(Dispatchers.IO) { guardarFoto(cortar(m.foto, c), foto); Hecha(foto, null) }
            Material.Tipo.ANIMADA -> withContext(Dispatchers.IO) {
                guardarFoto(cortar(m.foto, c), foto)
                val viva = Viva("viva-$ahora.anim", e)
                File(requireNotNull(m.uri.path)).copyTo(File(carpeta, viva.archivo), overwrite = true)
                Hecha(foto, viva)
            }
            Material.Tipo.VIDEO -> {
                val viva = Viva("viva-$ahora.mp4")
                val archivo = File(carpeta, viva.archivo)
                try {
                    cortarVideo(context, m, c, desdeMs, ancho, alto, archivo, avance)
                    withContext(Dispatchers.IO) { guardarFoto(fotoDe(archivo) ?: error("sin imagen"), foto) }
                } catch (t: Throwable) {
                    archivo.delete()
                    throw t
                }
                Hecha(foto, viva)
            }
        }
    }

    /** La foto de [m] como se encuadró, para verla moverse antes de guardarla. */
    suspend fun recorte(m: Material, e: Encuadre, lado: Int): Bitmap = withContext(Dispatchers.Default) {
        cortar(m.foto, e.cuadro(m.ancho, m.alto)).let { if (it.width > lado) Bitmap.createScaledBitmap(it, lado, lado, true) else it }
    }

    /** Una imagen que hizo la propia app, en un archivo temporal como los de [hacer]. */
    suspend fun guardada(context: Context, bmp: Bitmap): File = withContext(Dispatchers.IO) {
        File(File(context.cacheDir, "portada-nueva").apply { mkdirs() }, "foto-${System.currentTimeMillis()}.jpg").also { guardarFoto(bmp, it) }
    }

    private fun cortar(bmp: Bitmap, c: Cuadro): Bitmap {
        val w = c.lado.toInt().coerceIn(1, bmp.width)
        val h = c.alto.toInt().coerceIn(1, bmp.height)
        return Bitmap.createBitmap(bmp, c.izq.toInt().coerceIn(0, bmp.width - w), c.arriba.toInt().coerceIn(0, bmp.height - h), w, h)
    }

    private fun guardarFoto(bmp: Bitmap, a: File) {
        // Un fondo es más alto que ancho: con el lado de una portada pesaría el doble en memoria.
        val tope = if (bmp.height > bmp.width) 720 else LADO_FOTO
        val f = if (bmp.width > tope) Bitmap.createScaledBitmap(bmp, tope, (bmp.height.toLong() * tope / bmp.width).toInt(), true) else bmp
        a.outputStream().use { f.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    /** El cuadro que se queda de foto: el primero o, si empieza en negro (muchos videos abren así), el de en medio. */
    private fun fotoDe(video: File): Bitmap? {
        val lector = MediaMetadataRetriever()
        return try {
            lector.setDataSource(video.path)
            val dura = lector.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val primero = lector.getFrameAtTime(0)
            if (primero != null && !casiNegra(primero)) primero
            else lector.getFrameAtTime(dura * 500, MediaMetadataRetriever.OPTION_CLOSEST) ?: primero
        } finally {
            runCatching { lector.release() }
        }
    }

    private fun casiNegra(bmp: Bitmap): Boolean {
        val px = IntArray(64)
        Bitmap.createScaledBitmap(bmp, 8, 8, true).getPixels(px, 0, 8, 0, 0, 8, 8)
        return px.sumOf { ((it shr 16) and 0xFF) + ((it shr 8) and 0xFF) + (it and 0xFF) } < 64 * 3 * 16
    }

    /** Un cuadro de la imagen en las coordenadas del recorte de video: de −1 a 1, con el cero al centro y hacia arriba. */
    internal fun recorteDeVideo(c: Cuadro, ancho: Int, alto: Int): FloatArray = floatArrayOf(
        c.izq / ancho * 2 - 1, (c.izq + c.lado) / ancho * 2 - 1,
        1 - (c.arriba + c.alto) / alto * 2, 1 - c.arriba / alto * 2,
    )

    private suspend fun cortarVideo(
        context: Context, m: Material, c: Cuadro, desdeMs: Long, ancho: Int, alto: Int, archivo: File, avance: (Float) -> Unit,
    ) {
        val (izq, der, abajo, arriba) = recorteDeVideo(c, m.ancho, m.alto).toList()
        val desde = desdeMs.coerceIn(0, (m.duracionMs - 1).coerceAtLeast(0))
        val tramo = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(desde)
            .setEndPositionMs(minOf(desde + VUELTA_MS, m.duracionMs)).build()
        val efectos = listOf<Effect>(
            FrameDropEffect.createDefaultFrameDropEffect(30f),
            Crop(izq, der, abajo, arriba),
            Presentation.createForWidthAndHeight(ancho, alto, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP),
        )
        val video = EditedMediaItem.Builder(MediaItem.Builder().setUri(m.uri).setClippingConfiguration(tramo).build())
            .setRemoveAudio(true).setEffects(Effects(emptyList(), efectos)).build()
        // Los videos HDR se bajan a color normal: si no, en la portada salen lavados.
        val todo = Composition.Builder(EditedMediaItemSequence.Builder(video).build())
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
        withContext(Dispatchers.Main.immediate) {
            coroutineScope {
                val fabrica = DefaultEncoderFactory.Builder(context.applicationContext)
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(1_800_000).build()).build()
                var motor: Transformer? = null
                val reloj = launch {
                    val p = ProgressHolder()
                    while (true) {
                        delay(200)
                        if (motor?.getProgress(p) == Transformer.PROGRESS_STATE_AVAILABLE) avance(p.progress / 100f)
                    }
                }
                try {
                    suspendCancellableCoroutine<Unit> { espera ->
                        motor = Transformer.Builder(context.applicationContext).setVideoMimeType(MimeTypes.VIDEO_H264).setEncoderFactory(fabrica)
                            .addListener(object : Transformer.Listener {
                                override fun onCompleted(composition: Composition, exportResult: ExportResult) = espera.resume(Unit)
                                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) =
                                    espera.resumeWithException(exportException)
                            }).build().also { it.start(todo, archivo.absolutePath) }
                    }
                } finally {
                    reloj.cancel()
                    // Si se canceló a medias; ya terminado no hace nada.
                    motor?.cancel()
                }
            }
        }
    }

    /** Un GIF o WebP entero, con su lado corto de [lado] puntos a lo más: para acomodarlo antes de guardarlo. */
    fun animacionCompleta(archivo: File, lado: Int): android.graphics.drawable.Drawable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(archivo)) { d, info, _ ->
                val f = lado.toFloat() / minOf(info.size.width, info.size.height)
                if (f < 1f) d.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
            }
        }.getOrNull()
    }

    /** Un GIF o WebP listo para dibujarse a [lado] puntos de ancho, ya recortado a su [forma]. null si no se pudo o el Android es muy viejo. */
    fun animacion(archivo: File, e: Encuadre, lado: Int, forma: Float = 1f): android.graphics.drawable.Drawable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(archivo)) { d, info, _ ->
                val c = e.cuadro(info.size.width, info.size.height, forma)
                // Nunca más grande de lo que viene: agrandarlo lo hace la GPU sin gastar memoria.
                val f = (lado / c.lado).coerceAtMost(1f)
                val ancho = (info.size.width * f).toInt().coerceAtLeast(1)
                val alto = (info.size.height * f).toInt().coerceAtLeast(1)
                d.setTargetSize(ancho, alto)
                val w = (c.lado * f).toInt().coerceIn(1, ancho)
                val h = (c.alto * f).toInt().coerceIn(1, alto)
                val x = (c.izq * f).toInt().coerceIn(0, ancho - w)
                val y = (c.arriba * f).toInt().coerceIn(0, alto - h)
                d.crop = Rect(x, y, x + w, y + h)
            }
        }.getOrNull()
    }
}
