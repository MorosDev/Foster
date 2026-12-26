package dev.moros.onix.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlin.math.roundToInt

/**
 * Explorar con la hoja del Inicio, siempre en el vino de Foster: aquí la portada solo pinta detrás de sus cartas. En Disco no hace nada, porque ahí el color ya lo pone
 * el tema.
 */
@Composable
internal fun ConHojaDeExplorar(contenido: @Composable () -> Unit) {
    if (DisenoElegido.diseno == Diseno.DISCO) return contenido()
    ConVelo {
        val oscuro = Onix.inicio.oscuro
        val hoja = remember(oscuro) { HojaDeInicio(oscuro) }
        HojaALaVista.Es(hoja)
        CompositionLocalProvider(LocalHojaDeInicio provides hoja, content = contenido)
    }
}

/** Detrás de la lista: la portada borrosa de la [carta] de enfrente, como en el reproductor, y debajo de las cartas la hoja. */
@Composable
internal fun FondoDeExplorar(hoja: HojaDeInicio, lista: LazyListState, carta: Recomendacion?) {
    val fondo = rememberFondoDeCartas(carta?.let { rememberPortadaMix(it) }, Onix.inicio.oscuro, hoja.tintas().cabeza)
    fun van() = if (lista.firstVisibleItemIndex > 0) hoja.alto else lista.firstVisibleItemScrollOffset.toFloat()
    Box(Modifier.fillMaxSize()) {
        Crossfade(
            fondo, animationSpec = tween(700), label = "detrás de las cartas",
            // Un poco más abajo que la orilla de la hoja: se ve en sus esquinas.
            modifier = Modifier.fillMaxWidth().layout { medible, limites ->
                val alto = (hoja.alto + ESQUINA_DE_HOJA.toPx()).roundToInt()
                val p = medible.measure(limites.copy(minHeight = alto, maxHeight = alto))
                layout(p.width, 0) { p.placeWithLayer(0, 0) { translationY = -van(); alpha = if (van() >= hoja.alto) 0f else 1f } }
            },
        ) { img ->
            // Mientras llega la primera, el color de la hoja.
            if (img == null) Box(Modifier.fillMaxSize().drawBehind { drawRect(hoja.tintas().cabeza) })
            else Image(img, null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().drawBehind { hoja.tintas().let { dibujaHoja(hoja.alto - van(), it.hoja, it.hojaAbajo) } })
    }
}
