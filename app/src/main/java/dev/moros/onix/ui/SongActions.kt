package dev.moros.onix.ui

import dev.moros.onix.theme.ConTema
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.inicio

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

/**
 * La hoja de una canción (el ⋮, o soltar la rueda sin elegir): arriba la canción con su corazón, 4 cuadros con lo
 * de diario, luego ir a otro lado, "Más opciones" plegado con lo del archivo y, hasta abajo y en rojo, lo que no
 * tiene regreso.
 */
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
    /** Editar título, artista y álbum (solo tus archivos). */
    onEditar: (() -> Unit)? = null,
    /** Ponerle otra portada: foto, GIF o video. También a las de internet. */
    onPortada: (() -> Unit)? = null,
    /** Volumen propio de la canción. */
    onVolumen: (() -> Unit)? = null,
    /** Abrir la página del artista. */
    onIrAlArtista: (() -> Unit)? = null,
    /** La radio de esta canción: ella y sus parecidas. */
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
    favorita: Boolean = false,
    onFavorita: (() -> Unit)? = null,
    /** Veces que la has puesto (va junto a "Tus números"). */
    veces: Int = 0,
) = ConTema(Onix.hoja) {
    val e = Onix.inicio
    val grupo = e.grupoHoja
    var masAbierto by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = e.hoja,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(Modifier.padding(vertical = 8.dp).size(width = 40.dp, height = 4.dp).background(e.linea, RoundedCornerShape(2.dp)))
        },
    ) {
      ConLetraElegida {
        val o = Onix.current
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            // La canción, con su corazón.
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))) { ArtThumb(song, 56.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    OnixText(song.title, size = o.text(17), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    val datos = listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.durationMs.takeIf { it > 0 }?.let { tiempo(it) }).joinToString(" · ")
                    if (datos.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        OnixText(datos, size = o.text(13), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    }
                }
                onFavorita?.let { alternar ->
                    Box(Modifier.size(48.dp).clickableSinOnda(alternar), contentAlignment = Alignment.Center) {
                        Icon(
                            if (favorita) IconosRepro.corazon else IconosRepro.corazonLinea,
                            if (favorita) "Quitar de favoritas" else "Agregar a favoritas",
                            tint = if (favorita) e.corazon else e.texto,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
            // Lo de diario.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CuadroMenu(IconosMenu.siguiente, "A continuación", grupo, onPlayNext)
                CuadroMenu(IconosMenu.cola, "A la cola", grupo, onAddToQueue)
                CuadroMenu(IconosMenu.playlist, "A una playlist", grupo, onAddToPlaylist)
                onCompartir?.let { CuadroMenu(IconosMenu.compartir, "Compartir", grupo, it) }
            }
            Spacer(Modifier.height(8.dp))
            // Ir a otro lado.
            GrupoMenu(grupo, listOfNotNull(
                onRadio?.let { FilaMenu(IconosMenu.radio, "Comenzar radio", it) },
                onIrAlArtista?.takeIf { song.artist.isNotBlank() }?.let { FilaMenu(IconosMenu.artista, "Ir al artista", it) },
                onDescargar?.takeIf { song.id < 0 }?.let { FilaMenu(IconosMenu.descargar, "Descargar", it) },
                onPortada?.let { FilaMenu(IconosMenu.portada, "Cambiar portada", it) },
                onEstadisticas?.let { FilaMenu(IconosMenu.numeros, "Tus números", it, valor = if (veces > 0) veces(veces) else null) },
            ))
            // Lo del archivo, plegado.
            val mas = if (song.id < 0) emptyList() else listOfNotNull(
                onEditar?.let { FilaMenu(IconosMenu.editar, "Editar información", it) },
                onVolumen?.let { FilaMenu(IconosMenu.volumen, "Volumen de esta canción", it) },
                onRecortar?.let { FilaMenu(IconosMenu.recortar, "Recortar audio", it) },
                onTono?.let { FilaMenu(IconosMenu.tono, "Usar como tono", it) },
                FilaMenu(IconosMenu.capsula, "Cápsula del tiempo", onCapsula),
                FilaMenu(IconosMenu.info, "Información del archivo", onInfo),
                FilaMenu(IconosMenu.seleccionar, "Seleccionar varias", onSelect),
            )
            if (mas.isNotEmpty()) {
                val giro by androidx.compose.animation.core.animateFloatAsState(if (masAbierto) 180f else 0f, label = "mas")
                Row(
                    Modifier.fillMaxWidth().height(40.dp).clickableSinOnda { masAbierto = !masAbierto },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OnixText("Más opciones", size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Icon(IconosMenu.bajar, null, tint = e.tenue, modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = giro })
                }
                androidx.compose.animation.AnimatedVisibility(masAbierto) { GrupoMenu(grupo, mas, arriba = 0.dp) }
            } else {
                Spacer(Modifier.height(8.dp))
            }
            // Lo que no tiene regreso, hasta abajo.
            GrupoMenu(grupo, listOfNotNull(
                onRemoveFromPlaylist?.let { FilaMenu(IconosMenu.quitar, "Quitar de esta playlist", it) },
                onNoMeInteresa?.let { FilaMenu(IconosMenu.noMeInteresa, if (noMeInteresa) "Volver a recomendarla" else "No me interesa", it, peligro = !noMeInteresa) },
                if (song.id < 0) null else FilaMenu(IconosMenu.eliminar, "Eliminar del celular", onDelete, peligro = true),
            ))
        }
      }
    }
}

private class FilaMenu(val icono: ImageVector, val texto: String, val accion: () -> Unit, val valor: String? = null, val peligro: Boolean = false)

private fun veces(n: Int) = if (n == 1) "1 vez" else "$n veces"

@Composable
private fun androidx.compose.foundation.layout.RowScope.CuadroMenu(icono: ImageVector, texto: String, fondo: Color, onClick: () -> Unit) {
    val e = Onix.inicio
    Column(
        Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(16.dp)).background(fondo).tocableHundido(onClick, 0.95f).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icono, null, tint = e.texto, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        OnixText(texto, size = Onix.current.text(11), color = e.texto, weight = FontWeight.SemiBold, maxLines = 2, numerosFijos = false)
    }
}

@Composable
private fun GrupoMenu(fondo: Color, filas: List<FilaMenu>, arriba: androidx.compose.ui.unit.Dp = 8.dp) {
    if (filas.isEmpty()) return
    val e = Onix.inicio
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = arriba).clip(RoundedCornerShape(16.dp)).background(fondo)) {
        filas.forEachIndexed { i, f ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(e.linea))
            val color = if (f.peligro) e.peligro else e.texto
            Row(
                Modifier.fillMaxWidth().height(48.dp).clickableSinOnda(f.accion).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(f.icono, null, tint = color, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                OnixText(f.texto, size = Onix.current.text(15), color = color, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.weight(1f))
                f.valor?.let { OnixText(it, size = Onix.current.text(13), color = e.tenue) }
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
    ConTema(Onix.hoja) { DialogoOnix(onDismiss, content) }
}

@Composable
private fun DialogoOnix(onDismiss: () -> Unit, content: @Composable () -> Unit) {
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
    val o = Onix.hoja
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
    val o = Onix.hoja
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
