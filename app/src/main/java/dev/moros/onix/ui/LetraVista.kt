package dev.moros.onix.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.graphics.graphicsLayer
import dev.moros.onix.data.LibraryPrefs
import dev.moros.onix.data.EstiloLetra
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Letras
import dev.moros.onix.data.Song
import dev.moros.onix.theme.Onix

/**
 * La letra de la canción, en el lugar de la portada (tocar la portada la muestra; tocar otra vez regresa).
 * Sincronizada: la línea que suena va en claro y al centro, las demás en gris; tocar una línea salta a ese momento.
 * Sin sincronizar: el texto completo para leer. Sin letra: lo dice, sin huecos raros.
 */
@Composable
fun LetraVista(song: Song?, onIrA: (Long) -> Unit, modifier: Modifier = Modifier) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    if (song == null) return
    val intento by Letras.intento.collectAsState()
    val red by dev.moros.onix.data.EstadoRed.hay.collectAsState()
    val letra by produceState(Letras.enMemoria(song), song.id, intento, red) {
        value = Letras.enMemoria(song)
        if (value == null) value = Letras.de(context, song)
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LetraConTraduccion(song, letra, p.textPrimary) { l ->
            when (l) {
                null -> Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(5) { i -> Silueta(Modifier.fillMaxWidth(if (i % 2 == 0) 0.8f else 0.6f).height(16.dp)) }
                }
                is Letras.Letra.Sincronizada -> Sincronizada(l.lineas, onIrA)
                is Letras.Letra.Simple -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    OnixText(l.texto, size = o.text(16), color = p.textPrimary, maxLines = Int.MAX_VALUE, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(16.dp))
                    OnixText("Letra sin sincronizar", size = o.text(11), color = p.textSecondary)
                }
                Letras.Letra.Instrumental -> OnixText("Instrumental", size = o.text(16), color = p.textSecondary)
                Letras.Letra.NoHay, Letras.Letra.NoSePudo -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OnixText(
                        if (l == Letras.Letra.NoHay) "No hay letra para esta canción" else "No se pudo buscar la letra",
                        size = o.text(16), color = p.textPrimary, weight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(6.dp))
                    OnixText("Toca para volver a la portada", size = o.text(12), color = p.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun Sincronizada(lineas: List<Letras.Linea>, onIrA: (Long) -> Unit) {
    val o = Onix.current
    val p = o.palette
    // Solo esto lee la posición (cada medio segundo); el resto del reproductor no se redibuja.
    val posicion by dev.moros.onix.playback.LocalPosicion.current.collectAsState()
    // Un poquito adelantada: la línea se enciende justo cuando empieza a cantarse.
    val actual by remember(lineas) { derivedStateOf { lineas.indexOfLast { it.ms <= posicion + 300 }.coerceAtLeast(0) } }
    val context = LocalContext.current
    val prefs = remember(context) { LibraryPrefs(context) }
    val estilo by prefs.estiloLetra.collectAsState(initial = EstiloLetra.PULSO)
    val lista = rememberLazyListState()
    val arrastrando by lista.interactionSource.collectIsDraggedAsState()
    var seguir by remember(lineas) { androidx.compose.runtime.mutableStateOf(true) }
    LaunchedEffect(arrastrando) { if (arrastrando) seguir = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Con este relleno arriba, una línea "al principio" de la lista queda justo a media altura: la que suena se
        // lleva ahí (antes se le restaba otra media altura y quedaba fuera de la vista, abajo).
        val relleno = (maxHeight / 2 - 28.dp).coerceAtLeast(0.dp)
        var centrar by remember(lineas) { androidx.compose.runtime.mutableStateOf(true) }
        LaunchedEffect(actual, seguir, estilo, lineas) {
            if (!seguir || lineas.isEmpty()) return@LaunchedEffect
            // La línea que suena siempre al centro. "Sin animación" brinca; los demás se deslizan.
            if (centrar || estilo == EstiloLetra.FIJO) lista.scrollToItem(actual) else lista.animateScrollToItem(actual)
            centrar = false
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = lista,
            contentPadding = PaddingValues(top = relleno, bottom = maxHeight / 2),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(lineas, key = { i, l -> "${l.ms}-$i" }) { i, l ->
                val esta = i == actual
                val destino = if (esta) p.textPrimary else p.textSecondary.copy(alpha = if (i < actual) 0.45f else 0.7f)
                val color by animateColorAsState(destino, tween(if (estilo == EstiloLetra.FIJO) 0 else 250), label = "linea")
                val escala by animateFloatAsState(if (esta && estilo == EstiloLetra.PULSO) 1.07f else 1f, tween(240), label = "pulso")
                // "Resaltar": una franja tenue detrás de la línea que suena (neutra, se ve sobre cualquier fondo).
                val franja by animateColorAsState(
                    if (esta && estilo == EstiloLetra.RESALTAR) p.textPrimary.copy(alpha = 0.14f) else p.textPrimary.copy(alpha = 0f),
                    tween(250), label = "franja",
                )
                OnixText(
                    l.marcada(if (esta && seguir) posicion else null, color),
                    align = androidx.compose.ui.text.style.TextAlign.Center,
                    size = o.text(20),
                    color = color,
                    weight = if (esta) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = Int.MAX_VALUE,
                    // El texto va centrado: "Pulso" crece desde el centro y queda dentro del margen.
                    modifier = Modifier.fillMaxWidth().clickableSinOnda { onIrA(l.ms) }.graphicsLayer {
                        scaleX = escala
                        scaleY = escala
                    }.padding(horizontal = 8.dp)
                        .background(franja, androidx.compose.foundation.shape.RoundedCornerShape(o.cardRadius))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
        if (!seguir) {
            OnixText(
                "Volver a la línea actual", size = o.text(14), color = p.textPrimary,
                modifier = Modifier.align(Alignment.BottomCenter).clickableSinOnda { centrar = true; seguir = true }.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}
