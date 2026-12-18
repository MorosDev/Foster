package dev.moros.onix.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.AjusteCancion
import dev.moros.onix.data.Metadatos
import dev.moros.onix.data.Song
import dev.moros.onix.playback.Temporizador
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.delay

/** Texto del temporizador para el menú: "Apagar en 24 min", "Al terminar esta canción" o null. */
@Composable
fun textoTemporizador(): String? {
    val fin by Temporizador.fin.collectAsState()
    val alTerminar by Temporizador.alTerminarCancion.collectAsState()
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(fin) { while (fin != null) { ahora = System.currentTimeMillis(); delay(1_000) } }
    return when {
        alTerminar -> "Al terminar esta canción"
        fin != null -> {
            val s = ((fin!! - ahora) / 1000).coerceAtLeast(0)
            if (s >= 60) "Se apaga en ${(s + 59) / 60} min" else "Se apaga en $s s"
        }
        else -> null
    }
}

/** Temporizador para apagar la música. */
@Composable
fun TemporizadorSheet(onDismiss: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val estado = textoTemporizador()
    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            TituloSeccion("TEMPORIZADOR")
            if (estado != null) {
                OnixText(estado, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
            listOf(15, 30, 45, 60, 90).chunked(3).forEach { fila ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fila.forEach { m -> BotonOpcion("$m min", Modifier.weight(1f)) { Temporizador.enMinutos(m); onDismiss() } }
                    repeat(3 - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(4.dp))
            BotonOpcion("Al terminar esta canción", Modifier.fillMaxWidth()) { Temporizador.alTerminarEsta(); onDismiss() }
            if (estado != null) {
                Spacer(Modifier.height(8.dp))
                BotonOpcion("Quitar temporizador", Modifier.fillMaxWidth()) { Temporizador.quitar(); onDismiss() }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Velocidad de reproducción (sin cambiar el tono). */
@Composable
fun VelocidadSheet(actual: Float, onElegir: (Float) -> Unit, onDismiss: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    var v by remember { mutableFloatStateOf(actual) }
    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            TituloSeccion("VELOCIDAD")
            OnixText("%.2f×".format(v).replace(".00", ".0"), size = o.text(28), color = p.textPrimary, weight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Slider(
                value = v,
                onValueChange = { v = (Math.round(it * 20) / 20f) },
                onValueChangeFinished = { onElegir(v) },
                valueRange = 0.5f..2f,
                colors = SliderDefaults.colors(thumbColor = p.textPrimary, activeTrackColor = p.textPrimary, inactiveTrackColor = p.border),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { x ->
                    BotonOpcion(if (x == 1f) "Normal" else "${x}×", Modifier.weight(1f), elegido = v == x) { v = x; onElegir(x) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Volumen propio de una canción (dB), para las que suenan más fuerte o más bajito que las demás. */
@Composable
fun GananciaSheet(song: Song, onDismiss: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val inicial = remember(song.id) { Metadatos.de(context, song.id) }
    var db by remember { mutableFloatStateOf(inicial.ganancia) }
    fun guardar(nuevo: Float) = Metadatos.guardar(context, song.id, Metadatos.de(context, song.id).copy(ganancia = nuevo))
    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            TituloSeccion("VOLUMEN DE ESTA CANCIÓN")
            OnixText(song.title, size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            OnixText(
                if (db == 0f) "Normal" else (if (db > 0) "+" else "") + "${db.toInt()} dB",
                size = o.text(28), color = p.textPrimary, weight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            Slider(
                value = db,
                onValueChange = { db = Math.round(it).toFloat() },
                onValueChangeFinished = { guardar(db) },
                valueRange = -12f..12f,
                steps = 23,
                colors = SliderDefaults.colors(thumbColor = p.textPrimary, activeTrackColor = p.textPrimary, inactiveTrackColor = p.border),
            )
            OnixText("Se guarda solo para esta canción y suena así siempre", size = o.text(12), color = p.textSecondary, maxLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            BotonOpcion("Restablecer", Modifier.fillMaxWidth()) { db = 0f; guardar(0f) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Editar título, artista, álbum y portada de una canción. Se guarda en Foster (no en el archivo):
 * las demás apps siguen viendo lo original.
 */
@Composable
fun EditarCancionSheet(song: Song, onGuardado: () -> Unit, onDismiss: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val ajuste = remember(song.id) { Metadatos.de(context, song.id) }
    var titulo by remember { mutableStateOf(song.title) }
    var artista by remember { mutableStateOf(song.artist) }
    var album by remember { mutableStateOf(song.album) }
    var nuevaPortada by remember { mutableStateOf<Uri?>(null) }
    var quitarPortada by remember { mutableStateOf(false) }
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) { nuevaPortada = uri; quitarPortada = false } }
    val vista = remember(nuevaPortada) {
        nuevaPortada?.let { u -> runCatching { context.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull() }
    }
    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            TituloSeccion("EDITAR INFORMACIÓN")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(80.dp).clip(RoundedCornerShape(o.coverRadius)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(o.coverRadius))) {
                    if (vista != null) Image(vista, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else if (!quitarPortada) ArtThumb(song, 80.dp)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonOpcion("Cambiar portada", Modifier.fillMaxWidth()) { elegir.launch("image/*") }
                    if (ajuste.portada || nuevaPortada != null) {
                        BotonOpcion("Usar la original", Modifier.fillMaxWidth()) { nuevaPortada = null; quitarPortada = true }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OnixField(titulo, { titulo = it }, "Título")
            Spacer(Modifier.height(8.dp))
            OnixField(artista, { artista = it }, "Artista")
            Spacer(Modifier.height(8.dp))
            OnixField(album, { album = it }, "Álbum")
            Spacer(Modifier.height(8.dp))
            OnixText("Se guarda en Foster; el archivo no se toca", size = o.text(12), color = p.textSecondary, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!ajuste.vacio) {
                    BotonDialogo("Restablecer", principal = false, modifier = Modifier.weight(1f)) {
                        Metadatos.guardar(context, song.id, AjusteCancion(ganancia = ajuste.ganancia))
                        Metadatos.archivoPortada(context, song.id).delete()
                        onGuardado()
                    }
                }
                BotonDialogo("Guardar", principal = true, modifier = Modifier.weight(1f)) {
                    val conPortada = when {
                        nuevaPortada != null -> Metadatos.guardarPortada(context, song.id, nuevaPortada!!)
                        quitarPortada -> { Metadatos.archivoPortada(context, song.id).delete(); false }
                        else -> ajuste.portada
                    }
                    Metadatos.guardar(
                        context, song.id,
                        ajuste.copy(
                            // Solo cambia lo que tocaste; lo demás se queda como estaba (editado o del archivo).
                            titulo = if (titulo.trim() != song.title) titulo.trim().ifEmpty { null } else ajuste.titulo,
                            artista = if (artista.trim() != song.artist) artista.trim() else ajuste.artista,
                            album = if (album.trim() != song.album) album.trim() else ajuste.album,
                            portada = conPortada,
                        ),
                    )
                    onGuardado()
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Botón de contorno para opciones dentro de hojas. */
@Composable
internal fun BotonOpcion(texto: String, modifier: Modifier, elegido: Boolean = false, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.cardRadius)
    Box(
        modifier.height(48.dp).tocableHundido(onClick, hundir = 0.96f).clip(forma)
            .background(if (elegido) p.surface else p.background)
            .border(if (elegido) 2.dp else 1.dp, if (elegido) p.textPrimary else p.border, forma),
        contentAlignment = Alignment.Center,
    ) { OnixText(texto, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium) }
}
