package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Descarga
import dev.moros.onix.data.Descargador
import dev.moros.onix.data.EstadoDescarga
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.nombreDeCarpeta
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.launch

private val linkValido = Regex("""https?://\S+""")

/** Saca el primer link de un texto compartido ("Mira esto: https://…"). */
fun extraerLink(texto: String?): String? = texto?.let { linkValido.find(it)?.value }

/**
 * Descargador: pegas un link (canción, playlist o álbum), eliges a qué playlist va y Foster lo baja.
 * Si la playlist está vinculada a una carpeta, el archivo se guarda en esa carpeta; si no, en Download/Foster.
 */
@Composable
fun DescargarSheet(
    linkInicial: String?,
    playlists: List<Playlist>,
    descargas: List<Descarga>,
    onDescargar: (url: String, playlist: Playlist?) -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val portapapeles = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf(linkInicial.orEmpty()) }
    var playlistId by remember { mutableStateOf<String?>(null) }
    var eligiendo by remember { mutableStateOf(false) }
    var version by remember { mutableStateOf<String?>(null) }
    var actualizando by remember { mutableStateOf(false) }
    val elegida = playlists.firstOrNull { it.id == playlistId }
    val destino = elegida?.carpeta ?: Descargador.CARPETA_GENERAL
    val enlace = extraerLink(link)
    val retirada = dev.moros.onix.data.FuentesRetiradas.contiene(enlace)
    val valido = enlace != null && !retirada

    // Se vuelve a leer cuando termina algo (la actualización automática corre antes de descargar).
    val terminadas = descargas.count { !it.activa }
    LaunchedEffect(terminadas) { version = Descargador.version(context) }

    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxHeight(0.9f)) {
            TituloSeccion("DESCARGAR")
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OnixField(link, { link = it }, "Link de YouTube o YouTube Music", modifier = Modifier.weight(1f))
                ControlSlot(onClick = { portapapeles.getText()?.text?.let { link = extraerLink(it) ?: it } }) {
                    Icon(Icons.Outlined.ContentPaste, "Pegar", tint = p.textSecondary)
                }
            }

            if (retirada) {
                OnixText("Esta fuente ya no está disponible en Foster. Prueba con un enlace de YouTube o YouTube Music.",
                    size = o.text(13), color = p.textSecondary, modifier = Modifier.padding(horizontal = 12.dp))
            }

            // Destino: playlist y carpeta
            Spacer(Modifier.height(o.space(1)))
            Row(
                Modifier.fillMaxWidth().clickableSinOnda { eligiendo = !eligiendo }.padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    OnixText("Playlist", size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(3.dp))
                    OnixText(elegida?.nombre ?: "Sin playlist", size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                }
                OnixText(if (eligiendo) "Cerrar" else "Cambiar", size = o.text(13), color = p.textSecondary, weight = FontWeight.Medium)
            }
            if (eligiendo) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    (listOf<Playlist?>(null) + playlists).forEach { pl ->
                        val marcada = pl?.id == playlistId
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickableSinOnda { playlistId = pl?.id; eligiendo = false }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OnixText(
                                pl?.nombre ?: "Sin playlist",
                                size = o.text(14),
                                color = if (marcada) p.textPrimary else p.textSecondary,
                                weight = if (marcada) FontWeight.SemiBold else FontWeight.Normal,
                                align = TextAlign.Start,
                                modifier = Modifier.weight(1f),
                            )
                            if (pl?.carpeta != null) Icon(Icons.Outlined.Folder, "Vinculada", tint = p.textSecondary, modifier = Modifier.size(16.dp))
                            if (marcada) {
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Filled.Check, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Folder, null, tint = p.textSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                OnixText("Se guarda en ${destino.trimEnd('/')}", size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
            }

            Spacer(Modifier.height(o.space(2)))
            Box(Modifier.padding(horizontal = 8.dp)) {
                BotonDialogo(
                    "Descargar",
                    principal = valido,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val url = enlace?.takeUnless { retirada } ?: return@BotonDialogo
                    onDescargar(url, elegida)
                    link = ""
                }
            }

            Spacer(Modifier.height(o.space(2)))
            if (descargas.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TituloSeccion("DESCARGAS") }
                    if (descargas.any { !it.activa }) {
                        OnixText(
                            "Limpiar",
                            size = o.text(13),
                            color = p.textSecondary,
                            weight = FontWeight.Medium,
                            modifier = Modifier.clickableSinOnda { Descargador.limpiarTerminadas() }.padding(8.dp),
                        )
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(descargas.asReversed(), key = { it.id }) { d -> FilaDescarga(d) }
            }

            // yt-dlp: versión y actualizar
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(p.border))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                OnixText(
                    "yt-dlp " + (version ?: "…"),
                    size = o.text(12),
                    color = p.textSecondary,
                    align = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
                OnixText(
                    if (actualizando) "Actualizando…" else "Actualizar",
                    size = o.text(13),
                    color = p.textPrimary,
                    weight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickableSinOnda {
                            if (actualizando) return@clickableSinOnda
                            actualizando = true
                            scope.launch {
                                val r = Descargador.actualizar(context)
                                version = Descargador.version(context)
                                actualizando = false
                                android.widget.Toast.makeText(context, r, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun FilaDescarga(d: Descarga) {
    val context = LocalContext.current
    val o = Onix.current
    val p = o.palette
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            OnixText(d.titulo, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(3.dp))
            OnixText(d.detalle, size = o.text(12), color = if (d.estado == EstadoDescarga.ERROR) p.textPrimary else p.textSecondary, align = TextAlign.Start, maxLines = if (d.estado == EstadoDescarga.ERROR) 5 else 2, modifier = Modifier.fillMaxWidth())
            if (d.estado == EstadoDescarga.DESCARGANDO || d.estado == EstadoDescarga.GUARDANDO) {
                Spacer(Modifier.height(6.dp))
                // Barra fina: la parte avanzada en rojo (es progreso), el resto en línea tenue.
                Box(Modifier.fillMaxWidth().height(2.dp).background(p.border, RoundedCornerShape(1.dp))) {
                    Box(Modifier.fillMaxWidth(d.progreso).height(2.dp).background(p.accent, RoundedCornerShape(1.dp)))
                }
            }
        }
        Spacer(Modifier.width(o.space(1)))
        when (d.estado) {
            EstadoDescarga.LISTA -> Icon(Icons.Filled.Check, "Lista", tint = p.textSecondary, modifier = Modifier.size(20.dp))
            EstadoDescarga.ERROR -> OnixText(
                "Reintentar", size = o.text(12), color = p.textPrimary,
                modifier = Modifier.clickableSinOnda {
                    Descargador.quitar(d.id)
                    Descargador.agregar(context, d.url, d.playlistId, d.destinoPedido, d.titulo, d.respaldo, d.grupo, d.origen)
                },
            )
            EstadoDescarga.CANCELADA -> {}
            else -> ControlSlot(size = 40, onClick = { Descargador.cancelar(d.id) }) {
                Icon(Icons.Filled.Close, "Cancelar", tint = p.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

