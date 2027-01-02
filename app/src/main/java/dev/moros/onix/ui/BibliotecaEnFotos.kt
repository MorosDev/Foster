package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.theme.Onix

/*
 * La Biblioteca en fotos: lo mismo que enseña cada sección en renglones, de tres en tres. Va dentro de la misma lista, así que lo de arriba (filtros, orden, tramos) no cambia.
 */

internal const val FOTOS_POR_FILA = 3

/** [lista] de tres en tres. [clave] es la de cada una en la lista. */
internal fun <T> LazyListScope.enFotos(lista: List<T>, clave: (T) -> Any, celda: @Composable (Int, T, Modifier) -> Unit) =
    itemsIndexed(lista.chunked(FOTOS_POR_FILA), key = { _, fila -> "fotos-${clave(fila.first())}" }) { j, fila ->
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            fila.forEachIndexed { k, x -> celda(j * FOTOS_POR_FILA + k, x, Modifier.weight(1f)) }
            repeat(FOTOS_POR_FILA - fila.size) { Spacer(Modifier.weight(1f)) }
        }
    }

/** Cambia entre renglones y fotos: el dibujo es de lo que va a salir. */
@Composable
internal fun BotonVista(enFotos: Boolean, onClick: () -> Unit, lado: Dp = 40.dp, tinta: Color = Onix.current.palette.textSecondary) {
    Box(Modifier.size(lado).clickableSinOnda(onClick), contentAlignment = Alignment.Center) {
        Icon(if (enFotos) IconosBib.orden else Icons.Outlined.GridView, if (enFotos) "Ver en lista" else "Ver en fotos", tint = tinta, modifier = Modifier.size(20.dp))
    }
}

private val FORMA_FOTO = RoundedCornerShape(6.dp)

/** Una canción como foto: la que suena lleva la onda encima y, al seleccionar, la marca va en la esquina. */
@Composable
internal fun CeldaCancionBib(
    song: Song, isCurrent: Boolean, isPlaying: Boolean, seleccionando: Boolean, elegida: Boolean, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit,
) {
    val p = Onix.current.palette
    Column(modifier.toqueHundido(onClick, onLongClick, 0.96f).semantics { if (seleccionando) selected = elegida }) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(FORMA_FOTO)) {
            PortadaPlana(song, 160.dp, Modifier.fillMaxSize())
            if (isCurrent) SuenaEncima(isPlaying)
            if (seleccionando) {
                if (elegida) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { Marca(elegida) }
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(song.title, size = 13.sp, color = p.textPrimary, weight = FontWeight.SemiBold, maxLines = 1, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        OnixText(song.artist, size = 12.sp, color = p.textSecondary, maxLines = 1, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/** La onda de lo que suena, sobre su foto. */
@Composable
internal fun SuenaEncima(moviendose: Boolean) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).semantics { contentDescription = "Sonando" }, contentAlignment = Alignment.Center) {
        Onda(animada = moviendose, color = Color.White)
    }
}
