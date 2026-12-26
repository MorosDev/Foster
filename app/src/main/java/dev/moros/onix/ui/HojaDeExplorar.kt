package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TonoDePortada
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.luzDeCartas
import dev.moros.onix.theme.tonoDePortada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

/** Detrás de la lista: la luz de la [carta] de enfrente y, debajo de las cartas, la hoja. */
@Composable
internal fun FondoDeExplorar(hoja: HojaDeInicio, lista: LazyListState, carta: Recomendacion?) {
    val portada = carta?.let { rememberPortadaMix(it) }
    val tono by produceState<TonoDePortada?>(null, portada) {
        // Mientras llega la portada de la que sigue se queda el color de antes.
        if (portada != null) value = withContext(Dispatchers.Default) { runCatching { tonoDePortada(puntosDe(portada, 16)) }.getOrNull() } ?: value
    }
    val oscuro = Onix.inicio.oscuro
    val luz = remember(tono, oscuro) { luzDeCartas(tono, oscuro) }
    val arriba = animateColorAsState(luz.arriba, tween(500), label = "arriba de las cartas")
    val centro = animateColorAsState(luz.centro, tween(500), label = "detrás de las cartas")
    val abajo = animateColorAsState(luz.abajo, tween(500), label = "debajo de las cartas")
    Box(Modifier.fillMaxSize().drawBehind {
        val van = if (lista.firstVisibleItemIndex > 0) hoja.alto else lista.firstVisibleItemScrollOffset.toFloat()
        val y = hoja.alto - van
        // Un poco más abajo que la orilla de la hoja: se ve en sus esquinas.
        val alto = hoja.alto + ESQUINA_DE_HOJA.toPx()
        if (y > 0f) drawRect(
            Brush.verticalGradient(0f to arriba.value, 0.42f to centro.value, 0.85f to abajo.value, startY = -van, endY = alto - van),
            Offset(0f, -van), Size(size.width, alto),
        )
        val t = hoja.tintas()
        dibujaHoja(y, t.hoja, t.hojaAbajo)
    })
}
