package dev.moros.onix.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.moros.onix.data.FileInfo
import dev.moros.onix.data.FileOps
import dev.moros.onix.data.Song
import dev.moros.onix.theme.Onix

/** Toque y toque largo, sin la onda gris de Material. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.toqueSinOnda(onClick: () -> Unit, onLongClick: () -> Unit): Modifier = toqueHundido(onClick, onLongClick, 1f)

/** Como [toqueSinOnda], pero se encoge un poquito mientras lo presionas. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.toqueHundido(onClick: () -> Unit, onLongClick: () -> Unit, hundir: Float): Modifier {
    val fuente = remember { MutableInteractionSource() }
    val base = if (hundir < 1f) {
        val apretado by fuente.collectIsPressedAsState()
        val escala by androidx.compose.animation.core.animateFloatAsState(
            if (apretado) hundir else 1f,
            androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 700f),
            label = "hundir",
        )
        this.graphicsLayer { scaleX = escala; scaleY = escala }
    } else {
        this
    }
    return base.combinedClickable(interactionSource = fuente, indication = null, onClick = onClick, onLongClick = onLongClick)
}

/** Menú al mantener presionada una canción. Crecerá con playlists, cola, etc. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuSheet(
    song: Song,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onCapsula: () -> Unit,
    /** Solo cuando el menú se abre dentro de una playlist. */
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onInfo: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    /** Solo para canciones de internet (sin archivo). */
    onDescargar: (() -> Unit)? = null,
    /** Editar título, artista, álbum y portada (solo tus archivos). */
    onEditar: (() -> Unit)? = null,
    /** Volumen propio de la canción. */
    onVolumen: (() -> Unit)? = null,
    /** Abrir la página del artista (YouTube Music). */
    onIrAlArtista: (() -> Unit)? = null,
    /** La radio de esta canción: ella y sus parecidas (como "Comenzar mix" de YouTube Music). */
    onRadio: (() -> Unit)? = null,
    /** Recortarla y guardarla como tono de llamada, notificación o alarma (solo tus archivos). */
    onTono: (() -> Unit)? = null,
    /** Mandarla con un link de Foster. */
    onCompartir: (() -> Unit)? = null,
    /** Cuántas veces sonó, primera y última vez… */
    onEstadisticas: (() -> Unit)? = null,
    /** "No me interesa": que Foster no la recomiende (o, si ya estaba, que la pueda volver a recomendar). */
    onNoMeInteresa: (() -> Unit)? = null,
    noMeInteresa: Boolean = false,
    onRecortar: (() -> Unit)? = null,
) {
    val o = Onix.current
    val p = o.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.surface,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = o.cardRadius * 2, topEnd = o.cardRadius * 2),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = o.space(1))
                    .size(width = 36.dp, height = 3.dp)
                    .background(p.borderStrong, RoundedCornerShape(2.dp)),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = o.space(2))
                .padding(bottom = o.space(2)),
        ) {
            // Encabezado: la canción
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtThumb(song, 48.dp)
                Spacer(Modifier.width(o.space(2)))
                Column(Modifier.weight(1f)) {
                    OnixText(song.title, size = o.text(15), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    if (song.artist.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        OnixText(song.artist, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).height(1.dp).background(p.border))
            OpcionMenu(Icons.AutoMirrored.Outlined.PlaylistPlay, "Reproducir a continuación", onPlayNext)
            OpcionMenu(Icons.AutoMirrored.Outlined.QueueMusic, "Agregar a la cola", onAddToQueue)
            OpcionMenu(Icons.AutoMirrored.Outlined.PlaylistAdd, "Agregar a playlist", onAddToPlaylist)
            onRadio?.let { OpcionMenu(Icons.Outlined.Sensors, "Comenzar radio", it) }
            onCompartir?.let { OpcionMenu(Icons.Outlined.Share, "Compartir", it) }
            onRemoveFromPlaylist?.let { OpcionMenu(Icons.Outlined.RemoveCircleOutline, "Quitar de esta playlist", it) }
            if (song.artist.isNotBlank()) onIrAlArtista?.let { OpcionMenu(Icons.Outlined.Person, "Ir al artista", it) }
            onEstadisticas?.let { OpcionMenu(Icons.Outlined.BarChart, "Estadísticas", it) }
            onNoMeInteresa?.let { OpcionMenu(Icons.Outlined.Block, if (noMeInteresa) "Volver a recomendarla" else "No me interesa", it) }
            if (song.id < 0) {
                // De internet: no hay archivo que ver, seleccionar o borrar; se puede bajar.
                onDescargar?.let { OpcionMenu(Icons.Outlined.Download, "Descargar", it) }
            } else {
                onEditar?.let { OpcionMenu(Icons.Outlined.Edit, "Editar información", it) }
                onVolumen?.let { OpcionMenu(Icons.AutoMirrored.Outlined.VolumeUp, "Volumen de esta canción", it) }
                onRecortar?.let { OpcionMenu(Icons.Outlined.Edit, "Recortar audio", it) }
                onTono?.let { OpcionMenu(Icons.Outlined.NotificationsActive, "Usar como tono", it) }
                OpcionMenu(Icons.Outlined.HourglassEmpty, "Cápsula del tiempo", onCapsula)
                OpcionMenu(Icons.Outlined.Info, "Información del archivo", onInfo)
                OpcionMenu(Icons.Outlined.CheckCircle, "Seleccionar varias", onSelect)
                OpcionMenu(Icons.Outlined.DeleteOutline, "Eliminar", onDelete)
            }
        }
    }
}

@Composable
internal fun OpcionMenu(icono: ImageVector, texto: String, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(
        Modifier.fillMaxWidth().clickableSinOnda(onClick).padding(horizontal = 8.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, tint = p.textSecondary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(o.space(2)))
        OnixText(texto, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.weight(1f))
    }
}

/** Marco común de las ventanas de Foster. */
@Composable
internal fun OnixDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val shape = RoundedCornerShape(o.cardRadius + 4.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(p.surface, shape)
                .border(1.dp, p.borderStrong, shape)
                .padding(o.space(3)),
        ) { content() }
    }
}

/**
 * Ventana propia antes de borrar: explica la diferencia entre papelera y eliminar.
 * Después de elegir, Android muestra su propia confirmación.
 */
@Composable
fun DeleteDialog(
    songs: List<Song>,
    onTrash: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val varias = songs.size > 1
    OnixDialog(onDismiss) {
        OnixText(
            if (varias) "¿Eliminar ${songs.size} canciones?" else "¿Eliminar esta canción?",
            size = o.text(18),
            color = p.textPrimary,
            weight = FontWeight.SemiBold,
            align = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!varias) {
            Spacer(Modifier.height(6.dp))
            OnixText(songs.first().title, size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(o.space(2)))
        OnixText(
            if (varias) "Eliminar borra los archivos definitivamente del dispositivo." else "Eliminar borra el archivo definitivamente del dispositivo.",
            size = o.text(14),
            color = p.textPrimary,
            align = TextAlign.Start,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        if (FileOps.trashAvailable) {
            Spacer(Modifier.height(o.space(1)))
            OnixText(
                if (varias) {
                    "Si las mandas a la papelera, Android las guarda 30 días y puedes recuperarlas; después se borran solas."
                } else {
                    "Si lo mandas a la papelera, Android lo guarda 30 días y puedes recuperarlo; después se borra solo."
                },
                size = o.text(14),
                color = p.textSecondary,
                align = TextAlign.Start,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(o.space(3)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
            BotonDialogo("Cancelar", principal = false, modifier = Modifier.weight(1f), onClick = onDismiss)
            if (FileOps.trashAvailable) {
                BotonDialogo("Papelera", principal = false, modifier = Modifier.weight(1f), onClick = onTrash)
            }
            BotonDialogo("Eliminar", principal = true, modifier = Modifier.weight(1f), onClick = onDelete)
        }
    }
}

@Composable
internal fun BotonDialogo(texto: String, principal: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val shape = RoundedCornerShape(o.cardRadius)
    Box(
        modifier
            .height(44.dp)
            .border(1.dp, if (principal) p.textPrimary else p.borderStrong, shape)
            .clickableSinOnda(onClick),
        contentAlignment = Alignment.Center,
    ) {
        OnixText(
            texto,
            size = o.text(14),
            color = if (principal) p.textPrimary else p.textSecondary,
            weight = if (principal) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

/** Datos del archivo: nombre real, carpeta, tamaño, formato y calidad. */
@Composable
fun InfoDialog(song: Song, onDismiss: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val info by produceState<FileInfo?>(null, song.id) { value = FileOps.info(context, song) }
    OnixDialog(onDismiss) {
        OnixText("Información", size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(o.space(2)))
        val i = info
        if (i == null) {
            OnixText("Leyendo…", size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        } else {
            Dato("Archivo", i.name)
            Dato("Carpeta", i.folder.trimEnd('/').ifBlank { "—" })
            if (i.album.isNotBlank()) Dato("Álbum", i.album)
            Dato("Duración", tiempo(i.durationMs))
            Dato("Tamaño", "%.1f MB".format(i.sizeBytes / 1_048_576.0))
            Dato("Formato", i.mime.substringAfter('/').uppercase().ifBlank { "—" })
            i.bitrateKbps?.let { Dato("Calidad", "$it kbps") }
        }
        Spacer(Modifier.height(o.space(2)))
        BotonDialogo("Cerrar", principal = true, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

@Composable
private fun Dato(nombre: String, valor: String) {
    val o = Onix.current
    val p = o.palette
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        OnixText(nombre, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(2.dp))
        OnixText(valor, size = o.text(14), color = p.textPrimary, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
    }
}
