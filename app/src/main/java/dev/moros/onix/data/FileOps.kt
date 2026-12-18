package dev.moros.onix.data

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FileInfo(
    val name: String,
    val folder: String,
    val sizeBytes: Long,
    val mime: String,
    val bitrateKbps: Int?,
    val durationMs: Long,
    val album: String,
)

/** Resultado de pedir borrar: o ya quedó, o Android tiene que confirmar con su ventana. */
sealed interface DeleteStep {
    data object Done : DeleteStep
    data class NeedsConfirmation(val sender: IntentSender) : DeleteStep
    data class Unsupported(val reason: String) : DeleteStep
}

/** Operaciones sobre los archivos de música (papelera, borrar, información). */
object FileOps {

    /** La papelera de Android existe desde Android 11. */
    val trashAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun trash(context: Context, songs: List<Song>): DeleteStep {
        if (!trashAvailable) return DeleteStep.Unsupported("Tu versión de Android no tiene papelera")
        val req = MediaStore.createTrashRequest(context.contentResolver, songs.map { it.uri }, true)
        return DeleteStep.NeedsConfirmation(req.intentSender)
    }

    fun delete(context: Context, songs: List<Song>): DeleteStep {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val req = MediaStore.createDeleteRequest(context.contentResolver, songs.map { it.uri })
                DeleteStep.NeedsConfirmation(req.intentSender)
            }

            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
                // Android 10: se intenta y, si hace falta, Android pide permiso para ese archivo.
                val song = songs.firstOrNull() ?: return DeleteStep.Done
                try {
                    context.contentResolver.delete(song.uri, null, null)
                    DeleteStep.Done
                } catch (e: RecoverableSecurityException) {
                    DeleteStep.NeedsConfirmation(e.userAction.actionIntent.intentSender)
                }
            }

            else -> DeleteStep.Unsupported("Borrar desde Foster necesita Android 10 o más nuevo")
        }
    }

    /** En Android 10, después de que el usuario acepta, hay que borrar de nuevo. */
    fun finishLegacyDelete(context: Context, songs: List<Song>) {
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            songs.forEach { runCatching { context.contentResolver.delete(it.uri, null, null) } }
        }
    }

    suspend fun info(context: Context, song: Song): FileInfo? = withContext(Dispatchers.IO) {
        val folderCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.RELATIVE_PATH
        } else {
            @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA
        }
        val cols = buildList {
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(folderCol)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.ALBUM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add(MediaStore.Audio.Media.BITRATE)
        }.toTypedArray()
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
        context.contentResolver.query(uri, cols, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            fun str(col: String) = c.getColumnIndex(col).takeIf { it >= 0 }?.let { c.getString(it) }
            fun long(col: String) = c.getColumnIndex(col).takeIf { it >= 0 }?.let { c.getLong(it) }
            val bitrate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                long(MediaStore.Audio.Media.BITRATE)?.takeIf { it > 0 }?.let { (it / 1000).toInt() }
            } else {
                null
            }
            FileInfo(
                name = str(MediaStore.Audio.Media.DISPLAY_NAME) ?: "",
                folder = str(folderCol) ?: "",
                sizeBytes = long(MediaStore.Audio.Media.SIZE) ?: 0,
                mime = str(MediaStore.Audio.Media.MIME_TYPE) ?: "",
                bitrateKbps = bitrate,
                durationMs = long(MediaStore.Audio.Media.DURATION) ?: song.durationMs,
                album = str(MediaStore.Audio.Media.ALBUM)?.let(::repararTexto) ?: "",
            )
        }
    }
}
