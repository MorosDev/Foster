package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Duplicados
import dev.moros.onix.data.Song
import dev.moros.onix.data.nombreDeCarpeta
import dev.moros.onix.theme.Onix

/**
 * Canciones repetidas: cada grupo con sus copias; la que se queda va marcada con ✓ (tocar otra la elige a ella).
 * "Borrar" quita las demás (Android pide confirmar una sola vez). Si una copia que se borra estaba en playlists o en
 * favoritos, ahí se cambia por la que se queda (de eso se encarga OnixApp con [onBorrar]).
 */
@Composable
fun DuplicadosSheet(
    grupos: List<Duplicados.Grupo>,
    onBorrar: (quedan: Map<Long, Song>, borrar: List<Song>) -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    // Cuál se queda en cada grupo (por el ID de su primera canción sugerida).
    var elegidas by remember(grupos) { mutableStateOf(grupos.associate { it.queda.id to it.queda }) }
    val aBorrar = grupos.flatMap { g -> val q = elegidas[g.queda.id] ?: g.queda; g.todas.filter { it.id != q.id } }

    OnixSheet(onDismiss) {
        OnixText("Canciones duplicadas", size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        Spacer(Modifier.height(4.dp))
        OnixText(
            if (grupos.isEmpty()) "No hay canciones repetidas." else "Se queda la marcada con ✓ (toca otra para elegirla). Las playlists y favoritas pasan a esa.",
            size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(o.space(2)))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
            items(grupos, key = { it.queda.id }) { g ->
                val queda = elegidas[g.queda.id] ?: g.queda
                Column(Modifier.fillMaxWidth().padding(bottom = o.space(2))) {
                    OnixText(g.queda.title, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                    OnixText("${g.queda.artist} · ${g.todas.size} copias", size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                    g.todas.forEach { s ->
                        val esta = s.id == queda.id
                        Row(
                            Modifier.fillMaxWidth().clickableSinOnda { elegidas = elegidas + (g.queda.id to s) }.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(24.dp).border(1.dp, if (esta) p.textPrimary else p.border, RoundedCornerShape(12.dp))
                                    .background(if (esta) p.border else p.surface, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) { if (esta) Icon(Icons.Filled.Check, null, tint = p.textPrimary, modifier = Modifier.size(16.dp)) }
                            Spacer(Modifier.width(o.space(2)))
                            Column(Modifier.weight(1f)) {
                                OnixText(
                                    // Dónde está y cuándo llegó al celular (MediaStore da segundos).
                                    nombreDeCarpeta(s.carpeta).ifBlank { "Sin carpeta" } +
                                        (if (s.dateAdded > 0) " · " + java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale("es", "MX")).format(java.util.Date(s.dateAdded * 1000)) else ""),
                                    size = o.text(13), color = if (esta) p.textPrimary else p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
                                )
                                OnixText(if (esta) "Se queda" else "Se borra", size = o.text(11), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
        if (aBorrar.isNotEmpty()) {
            Spacer(Modifier.height(o.space(1)))
            Accion("Borrar ${aBorrar.size} ${if (aBorrar.size == 1) "copia" else "copias"}") {
                val quedan = grupos.flatMap { g -> val q = elegidas[g.queda.id] ?: g.queda; g.todas.filter { it.id != q.id }.map { it.id to q } }.toMap()
                onBorrar(quedan, aBorrar)
            }
        }
    }
}
