package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.TopMexico
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio

/** La cabecera permanece fija al recorrer una lista larga. */
@Composable
internal fun HojaExplorar(titulo: String, cerrar: () -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
    val e = Onix.inicio
    val alto = LocalConfiguration.current.screenHeightDp
    OnixSheet(onDismiss = cerrar) {
        Column(Modifier.fillMaxWidth().heightIn(max = (alto * .82f).dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OnixText(titulo, Onix.current.text(22), e.texto, Modifier.weight(1f), weight = FontWeight.Bold,
                    align = TextAlign.Start, letterSpacing = (-.75).sp, maxLines = 2, numerosFijos = false)
                Box(Modifier.size(36.dp).clip(CircleShape).background(e.texto.copy(alpha = .07f))
                    .clickableSinOnda(cerrar), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, "Cerrar", Modifier.size(21.dp), tint = e.texto)
                }
            }
            contenido()
        }
    }
}

@Composable
internal fun AccionExplorar(nombre: String, icono: ImageVector, principal: Boolean = false, pulsar: () -> Unit) {
    val e = Onix.inicio
    val color = if (principal) e.sobrePrincipal else e.texto
    Row(Modifier.clip(CircleShape).background(if (principal) e.principal else e.texto.copy(alpha = .09f))
        .clickableSinOnda(pulsar).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icono, null, Modifier.size(17.dp), tint = color)
        OnixText(nombre, Onix.current.text(13), color, weight = FontWeight.Bold)
    }
}

@Composable
internal fun FilaHoja(c: Recomendacion, tocar: () -> Unit, menu: () -> Unit,
    nota: String? = null, icono: ImageVector = Icons.Outlined.MoreHoriz, accion: String = "Opciones de ") {
    val e = Onix.inicio
    val o = Onix.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).toqueSinOnda(tocar, menu).padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(Modifier.size(46.dp).clip(formaPortada(8.dp)).background(e.linea)) {
                ImagenSuave(rememberPortadaMix(c), Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f)) {
                OnixText(c.titulo, o.text(15), e.texto, weight = FontWeight.Medium, align = TextAlign.Start, numerosFijos = false)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OnixText(c.artista, o.text(13), e.tenue, Modifier.weight(1f, fill = false), align = TextAlign.Start, numerosFijos = false)
                    if (nota != null) OnixText(" · $nota", o.text(13), e.acento,
                        Modifier.widthIn(max = 128.dp), numerosFijos = false)
                }
            }
        }
        ControlSlot(size = 40, onClick = menu) { Icon(icono, accion + c.titulo, Modifier.size(21.dp), tint = e.tenue) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListaExplorar(
    titulo: String, detalle: String, canciones: List<Recomendacion>, cerrar: () -> Unit,
    tocar: (Int) -> Unit, menu: (Recomendacion) -> Unit,
    renovar: (() -> Unit)? = null, puestos: Map<String, TopMexico.Puesto>? = null, agregar: Boolean = false,
) {
    HojaExplorar(titulo, cerrar) {
        val estado = rememberLazyListState()
        LaunchedEffect(canciones.firstOrNull()?.clave) { estado.scrollToItem(0) }
        LazyColumn(state = estado, contentPadding = PaddingValues(bottom = 12.dp)) {
            item {
                OnixText(detalle, Onix.current.text(14), Onix.inicio.tenue, align = TextAlign.Start, maxLines = 2, numerosFijos = false)
                FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (canciones.isNotEmpty()) AccionExplorar("Reproducir", Icons.Filled.PlayArrow, true) { tocar(0) }
                    if (renovar != null) AccionExplorar("Renovar mix", Icons.Outlined.Shuffle, pulsar = renovar)
                }
            }
            items(canciones.size) { i ->
                val c = canciones[i]
                if (puestos != null) PuestoExplorar(c, i + 1, puestos[c.clave]?.cambio, { tocar(i) }, { menu(c) })
                else if (agregar) FilaHoja(c, { tocar(i) }, { menu(c) }, icono = Icons.Outlined.PlaylistAdd, accion = "Añadir a la cola ")
                else FilaHoja(c, { tocar(i) }, { menu(c) })
            }
        }
    }
}

@Composable
internal fun OpcionesDelMix(
    pista: Recomendacion, momento: String, favorita: Boolean, restaurar: (() -> Unit)?,
    cerrar: () -> Unit, favorito: () -> Unit, ocultar: () -> Unit, cola: () -> Unit, mas: () -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    HojaExplorar("Opciones", cerrar) {
        LazyColumn {
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Box(Modifier.size(46.dp).clip(formaPortada(9.dp)).background(e.tarjeta)) {
                        ImagenSuave(rememberPortadaMix(pista), Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f)) {
                        OnixText(pista.titulo, o.text(15), e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false)
                        OnixText(pista.artista, o.text(13), e.tenue, align = TextAlign.Start, numerosFijos = false)
                    }
                }
            }
            val opciones = listOfNotNull(
                Triple(Icons.Outlined.FavoriteBorder, if (favorita) "Quitar de favoritas" else "Añadir a favoritas", favorito),
                Triple(Icons.Outlined.RemoveCircleOutline, "No encaja aquí · $momento", ocultar),
                Triple(Icons.Outlined.PlaylistAdd, "Añadir a la cola", cola),
                restaurar?.let { Triple(Icons.Outlined.Replay, "Restaurar canciones del momento", it) },
                Triple(Icons.Outlined.MoreHoriz, "Más opciones", mas),
            )
            items(opciones.size) { i ->
                val (icono, nombre, accion) = opciones[i]
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickableSinOnda(accion),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(icono, null, Modifier.size(21.dp), tint = e.texto)
                    OnixText(nombre, o.text(15), e.texto, align = TextAlign.Start, maxLines = 2)
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(e.linea))
            }
        }
    }
}
