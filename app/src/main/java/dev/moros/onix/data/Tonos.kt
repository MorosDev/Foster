package dev.moros.onix.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * "Usar como tono": recorta un pedazo de una canción tuya y lo guarda en la carpeta de tonos del celular
 * (Ringtones/Foster, Notifications/Foster o Alarms/Foster). Así aparece en la lista de sonidos de Android y de las apps
 * que la usan. Se recorta SIN volver a codificar (rápido y sin perder calidad): m4a/aac con MediaMuxer y mp3
 * copiando sus cuadros. Otros formatos (opus, flac…) no se pueden.
 */
object Tonos {
    enum class Tipo(val nombre: String, val carpeta: String, val columna: String, val ringtone: Int) {
        LLAMADA("Llamada", "Ringtones/Foster/", MediaStore.Audio.Media.IS_RINGTONE, RingtoneManager.TYPE_RINGTONE),
        NOTIFICACION("Notificación", "Notifications/Foster/", MediaStore.Audio.Media.IS_NOTIFICATION, RingtoneManager.TYPE_NOTIFICATION),
        ALARMA("Alarma", "Alarms/Foster/", MediaStore.Audio.Media.IS_ALARM, RingtoneManager.TYPE_ALARM),
    }

    const val MAXIMO_MS = 40_000L

    /** El tono guardado (su uri) o por qué no se pudo. */
    data class Resultado(val uri: Uri?, val error: String?)

    suspend fun crear(context: Context, song: Song, desdeMs: Long, hastaMs: Long, tipo: Tipo): Resultado = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext Resultado(null, "Necesita Android 10 o más nuevo")
        val tmpDir = File(context.cacheDir, "tonos").apply { mkdirs() }
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, song.uri, null)
            val pista = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: return@withContext Resultado(null, "No encontré el audio del archivo")
            val formato = ex.getTrackFormat(pista)
            val mime = formato.getString(MediaFormat.KEY_MIME).orEmpty()
            ex.selectTrack(pista)
            ex.seekTo(desdeMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val hastaUs = hastaMs * 1000
            val buffer = ByteBuffer.allocate(formato.takeIf { it.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) }?.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)?.coerceAtLeast(64 * 1024) ?: (512 * 1024))
            val (archivo, mimeSalida) = when (mime) {
                MediaFormat.MIMETYPE_AUDIO_AAC -> {
                    val f = File(tmpDir, "tono.m4a").apply { delete() }
                    val muxer = MediaMuxer(f.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    val salida = muxer.addTrack(formato)
                    muxer.start()
                    val info = MediaCodec.BufferInfo()
                    var inicio = -1L
                    while (true) {
                        buffer.clear()
                        val n = ex.readSampleData(buffer, 0)
                        if (n < 0 || ex.sampleTime > hastaUs) break
                        buffer.position(0)
                        buffer.limit(n)
                        if (inicio < 0) inicio = ex.sampleTime
                        info.set(0, n, ex.sampleTime - inicio, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                        muxer.writeSampleData(salida, buffer, info)
                        ex.advance()
                    }
                    muxer.stop()
                    muxer.release()
                    f to "audio/mp4"
                }
                MediaFormat.MIMETYPE_AUDIO_MPEG -> {
                    // Un mp3 es una fila de cuadros: copiar los del pedazo da un mp3 válido.
                    val f = File(tmpDir, "tono.mp3").apply { delete() }
                    f.outputStream().buffered().use { out ->
                        val bytes = ByteArray(buffer.capacity())
                        while (true) {
                            buffer.clear()
                            val n = ex.readSampleData(buffer, 0)
                            if (n < 0 || ex.sampleTime > hastaUs) break
                            buffer.position(0)
                            buffer.limit(n)
                            buffer.get(bytes, 0, n)
                            out.write(bytes, 0, n)
                            ex.advance()
                        }
                    }
                    f to "audio/mpeg"
                }
                else -> return@withContext Resultado(null, "Este formato (${mime.removePrefix("audio/")}) no se puede recortar")
            }
            if (archivo.length() < 1024) return@withContext Resultado(null, "El pedazo quedó vacío")
            guardar(context, archivo, mimeSalida, "${song.title} (tono)", tipo)
        } catch (e: Exception) {
            android.util.Log.e("Foster", "tono", e)
            Resultado(null, "No se pudo recortar: ${e.javaClass.simpleName}")
        } finally {
            runCatching { ex.release() }
        }
    }

    private fun guardar(context: Context, archivo: File, mime: String, titulo: String, tipo: Tipo): Resultado {
        val resolver = context.contentResolver
        val nombre = titulo.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().take(100).ifBlank { "Tono" } + "." + archivo.extension
        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, nombre)
            put(MediaStore.MediaColumns.TITLE, titulo)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, tipo.carpeta)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.Audio.Media.IS_MUSIC, 0)
            put(tipo.columna, 1)
        }
        val uri = runCatching { resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), valores) }.getOrNull()
            ?: return Resultado(null, "Android no dejó guardar el tono")
        return try {
            resolver.openOutputStream(uri)?.use { s -> archivo.inputStream().use { it.copyTo(s) } } ?: error("sin salida")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            archivo.delete()
            Resultado(uri, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            Resultado(null, "No se pudo guardar el tono")
        }
    }

    /** ¿Foster puede cambiar el tono del celular? (permiso "Modificar ajustes del sistema"). */
    fun puedePonerlo(context: Context) = Settings.System.canWrite(context)

    /** Lo pone como tono de llamada / notificación / alarma del celular. false = falta el permiso. */
    fun ponerDeUna(context: Context, uri: Uri, tipo: Tipo): Boolean {
        if (!puedePonerlo(context)) return false
        return runCatching { RingtoneManager.setActualDefaultRingtoneUri(context, tipo.ringtone, uri); true }.getOrDefault(false)
    }

    /** Abre la pantalla de Android para dar el permiso a Foster. */
    fun pedirPermiso(context: Context) {
        val i = android.content.Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }
    }

    /** Ajustes de sonido del celular (para elegirlo a mano, p. ej. en Samsung). */
    fun abrirAjustesDeSonido(context: Context) {
        runCatching { context.startActivity(android.content.Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
