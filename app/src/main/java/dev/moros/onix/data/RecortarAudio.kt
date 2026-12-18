package dev.moros.onix.data

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

@UnstableApi
internal suspend fun recortarAudio(context: Context, song: Song, desde: Long, hasta: Long, archivo: File) {
    require(desde >= 0 && hasta > desde && hasta <= song.durationMs)
    val tramo = MediaItem.ClippingConfiguration.Builder()
        .setStartPositionMs(desde).setEndPositionMs(hasta).build()
    val medio = MediaItem.Builder().setUri(song.uri).setClippingConfiguration(tramo).build()
    val audio = EditedMediaItem.Builder(medio).setRemoveVideo(true).build()
    withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine<Unit> { espera ->
            val motor = Transformer.Builder(context.applicationContext)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        espera.resume(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        espera.resumeWithException(exportException)
                    }
                }).build()
            val hilo = android.os.Handler(android.os.Looper.getMainLooper())
            espera.invokeOnCancellation {
                if (android.os.Looper.myLooper() == hilo.looper) motor.cancel() else hilo.post { motor.cancel() }
            }
            if (espera.isActive) motor.start(audio, archivo.absolutePath)
        }
    }
}
