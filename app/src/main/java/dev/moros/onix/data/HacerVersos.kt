package dev.moros.onix.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** El pedazo de canción que lleva un video: de [desde] a [hasta], en milisegundos del audio. */
class PedazoDeCancion(val uri: Uri, val desde: Long, val hasta: Long)

/** No se pudo leer el audio de la canción: el video se puede hacer sin él. */
class SinSonido(causa: Throwable) : Exception(causa)

/** Hace los archivos que se comparten con unos versos. Todo pasa en el celular. */
@UnstableApi
object HacerVersos {
    const val ANCHO = 720
    const val ALTO = 1280
    private const val CUADROS = 30
    private const val UN_RATO = 3_600_000L

    /** Donde quedan listos para mandarse. Los de hace rato se borran; los recientes no, porque la otra app todavía puede estar leyéndolos. */
    fun lugar(context: Context, nombre: String): File {
        val carpeta = File(context.cacheDir, "compartir").apply { mkdirs() }
        carpeta.listFiles()?.forEach { if (it.name.startsWith(PREFIJO) && System.currentTimeMillis() - it.lastModified() > UN_RATO) it.delete() }
        return File(carpeta, PREFIJO + nombre)
    }

    /**
     * Para empezar en el momento exacto de una canción. En un mp3 de calidad variable el salto normal es a ojo y cae hasta medio segundo lejos: las
     * palabras se prenderían a destiempo. Aquí se lee el archivo hasta encontrarlo.
     */
    fun medios(fuentes: DataSource.Factory) =
        DefaultMediaSourceFactory(fuentes, DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true).setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING))

    suspend fun imagen(archivo: File, mapa: Bitmap) = withContext(Dispatchers.IO) {
        archivo.outputStream().use { if (!mapa.compress(Bitmap.CompressFormat.PNG, 100, it)) error("sin imagen") }
    }

    /**
     * Un video de [duraMs] donde cada cuadro lo pinta [cuadro] (con los milisegundos que lleva) y, si hay [sonido], ese pedazo de la canción. Se hace
     * en un archivo aparte: a [archivo] solo llega si quedó completo.
     */
    suspend fun video(
        context: Context, archivo: File, duraMs: Long, sonido: PedazoDeCancion?, fuentes: DataSource.Factory, avance: (Float) -> Unit, cuadro: (Canvas, Long) -> Unit,
    ) {
        val app = context.applicationContext
        val base = File(archivo.parentFile, "$PREFIJO${archivo.nameWithoutExtension.hashCode()}-base.png")
        val hacia = File(archivo.parentFile, archivo.name + ".parte")
        try {
            withContext(Dispatchers.IO) {
                // Una imagen lisa que dure lo que el video: encima de ella se va pintando cada cuadro.
                val lisa = Bitmap.createBitmap(ANCHO, ALTO, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
                base.outputStream().use { lisa.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            val imagen = EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(base)).setMimeType(MimeTypes.IMAGE_PNG).build())
                .setDurationUs(duraMs * 1000).setFrameRate(CUADROS)
                .setEffects(Effects(emptyList(), listOf<Effect>(OverlayEffect(listOf(Encima(cuadro)))))).build()
            val partes = arrayListOf(EditedMediaItemSequence.Builder(imagen).build())
            if (sonido != null) {
                val tramo = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(sonido.desde).setEndPositionMs(sonido.hasta).build()
                partes += EditedMediaItemSequence.Builder(
                    EditedMediaItem.Builder(MediaItem.Builder().setUri(sonido.uri).setClippingConfiguration(tramo).build()).setRemoveVideo(true)
                        .setEffects(Effects(listOf<AudioProcessor>(OrillasSuaves((sonido.hasta - sonido.desde) * 1000)), emptyList())).build(),
                ).build()
            }
            try { hacer(app, Composition.Builder(partes).build(), hacia, fuentes, avance) }
            catch (e: ExportException) { throw if (sonido != null && alLeer(e)) SinSonido(e) else e }
            withContext(Dispatchers.IO) { archivo.delete(); if (hacia.length() == 0L || !hacia.renameTo(archivo)) error("sin video") }
        } finally {
            hacia.delete()
            base.delete()
        }
    }

    private suspend fun hacer(app: Context, todo: Composition, archivo: File, fuentes: DataSource.Factory, avance: (Float) -> Unit) = withContext(Dispatchers.Main.immediate) {
        coroutineScope {
            val cargador = DefaultAssetLoaderFactory(app, DefaultDecoderFactory.Builder(app).build(), Clock.DEFAULT, medios(fuentes), DataSourceBitmapLoader(app))
            val codificador = DefaultEncoderFactory.Builder(app)
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(5_000_000).build()).build()
            var motor: Transformer? = null
            val reloj = launch {
                val p = ProgressHolder()
                while (true) {
                    delay(150)
                    if (motor?.getProgress(p) == Transformer.PROGRESS_STATE_AVAILABLE) avance(p.progress / 100f)
                }
            }
            try {
                suspendCancellableCoroutine<Unit> { espera ->
                    motor = Transformer.Builder(app).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setAssetLoaderFactory(cargador).setEncoderFactory(codificador)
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

    /**
     * Falló al leer y no al pintar, codificar ni guardar: lo único que se lee de fuera es la canción. Un audio dañado llega como «sin especificar», por
     * eso se pregunta al revés.
     */
    private fun alLeer(e: ExportException) = e.errorCode < ExportException.ERROR_CODE_ENCODER_INIT_FAILED || e.errorCode in 6000..6999

    /** Lo guarda en la galería, en la carpeta Foster. false = este Android no deja sin pedir permiso. */
    suspend fun aLaGaleria(context: Context, archivo: File, nombre: String, esVideo: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return withContext(Dispatchers.IO) {
            val lugar = if (esVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val datos = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, nombre + if (esVideo) ".mp4" else ".png")
                put(MediaStore.MediaColumns.MIME_TYPE, tipo(esVideo))
                put(MediaStore.MediaColumns.RELATIVE_PATH, if (esVideo) "Movies/Foster" else "Pictures/Foster")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val r = context.contentResolver
            val uri = r.insert(lugar, datos) ?: error("sin lugar")
            try {
                (r.openOutputStream(uri) ?: error("sin lugar")).use { sale -> archivo.inputStream().use { it.copyTo(sale) } }
                r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (t: Throwable) {
                r.delete(uri, null, null)
                throw t
            }
            true
        }
    }

    fun tipo(esVideo: Boolean) = if (esVideo) MimeTypes.VIDEO_MP4 else "image/png"

    private const val PREFIJO = "versos-"

    /** Pinta cada cuadro completo encima de la imagen lisa. */
    private class Encima(private val cuadro: (Canvas, Long) -> Unit) : BitmapOverlay() {
        private val mapa = Bitmap.createBitmap(ANCHO, ALTO, Bitmap.Config.ARGB_8888)
        private val lienzo = Canvas(mapa)
        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            lienzo.save()
            cuadro(lienzo, presentationTimeUs / 1000)
            lienzo.restore()
            return mapa
        }
    }
}

/** El pedazo de canción entra y sale poquito a poco: cortado de golpe truena. */
@UnstableApi
internal class OrillasSuaves(private val duraUs: Long) : BaseAudioProcessor() {
    private var van = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val canales = inputAudioFormat.channelCount
        val entra = inputBuffer.order(ByteOrder.nativeOrder())
        val sale = replaceOutputBuffer(entra.remaining())
        while (entra.remaining() >= canales * 2) {
            val k = fuerza(van * 1_000_000 / inputAudioFormat.sampleRate, duraUs)
            repeat(canales) { sale.putShort((entra.short * k).toInt().toShort()) }
            van++
        }
        entra.position(entra.limit())
        sale.flip()
    }

    override fun onFlush() { van = 0 }
    override fun onReset() { van = 0 }

    companion object {
        private const val ENTRA = 250_000f
        private const val SALE = 700_000f
        /** Qué tan fuerte suena a los [us] de un pedazo que dura [dura]. */
        fun fuerza(us: Long, dura: Long): Float = minOf(us / ENTRA, (dura - us) / SALE, 1f).coerceAtLeast(0f)
    }
}
