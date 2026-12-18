package dev.moros.onix.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
import dev.moros.onix.data.Song
import dev.moros.onix.data.recortarAudio
import dev.moros.onix.theme.Onix
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@UnstableApi
@Composable
internal fun GuardarFragmento(song: Song, desde: Long, hasta: Long, alExportar: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var temporal by remember { mutableStateOf<File?>(null) }
    DisposableEffect(Unit) { onDispose { temporal?.delete() } }

    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { uri ->
        val archivo = temporal ?: return@rememberLauncherForActivityResult
        temporal = null
        if (uri == null || uri == song.uri) {
            archivo.delete()
            ocupado = false
            if (uri == song.uri) error = "Elige un archivo nuevo para el fragmento."
        } else {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val salida = context.contentResolver.openOutputStream(uri, "wt")
                            ?: throw IOException("No se pudo abrir el destino")
                        salida.use { out -> archivo.inputStream().use { it.copyTo(out) } }
                    }
                    Toast.makeText(context, "Fragmento guardado", Toast.LENGTH_LONG).show()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = "No se pudo guardar el fragmento. Revisa el espacio y la carpeta."
                } finally {
                    archivo.delete()
                    ocupado = false
                }
            }
        }
    }

    error?.let { OnixText(it, size = Onix.current.text(14), color = Onix.current.palette.textPrimary, maxLines = 3) }
    BotonDialogo(if (ocupado) "Guardando…" else "Guardar fragmento", principal = true, modifier = Modifier.fillMaxWidth()) {
        if (ocupado) return@BotonDialogo
        alExportar()
        ocupado = true
        error = null
        scope.launch {
            var archivo: File? = null
            try {
                val salida = File.createTempFile("recorte-", ".m4a", context.cacheDir)
                archivo = salida
                recortarAudio(context, song, desde, hasta, salida)
                if (salida.length() == 0L) throw IOException("Archivo vacío")
                temporal = salida
                val titulo = song.title.replace('/', '-').take(90).ifBlank { "Audio" }
                guardar.launch("$titulo (${desde / 1000}-${hasta / 1000} s).m4a")
            } catch (e: CancellationException) {
                archivo?.delete()
                throw e
            } catch (e: Exception) {
                archivo?.delete()
                temporal = null
                ocupado = false
                error = "No se pudo preparar el fragmento. Comprueba que el archivo se pueda reproducir."
            }
        }
    }
}
