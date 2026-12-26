package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.VINO_DE_FOSTER
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tintasDeInicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Explorar con el color de la portada de enfrente, como el Inicio: arriba manda ella y al bajar queda el vino. En Disco no hace nada: ahí el color ya lo pone el tema. */
@Composable
internal fun ConHojaDeExplorar(contenido: @Composable () -> Unit) {
    if (DisenoElegido.diseno == Diseno.DISCO) return contenido()
    ConVelo {
        val oscuro = Onix.inicio.oscuro
        val hoja = remember(oscuro) { HojaDeInicio(oscuro) }
        CompositionLocalProvider(LocalHojaDeInicio provides hoja, content = contenido)
    }
}

/** Detrás de toda la pantalla: lo que se ve arriba de la hoja o, sin las cartas ([conCartas]), la hoja, que ya lo tapa todo. */
internal fun Modifier.colorDeExplorar(hoja: HojaDeInicio, conCartas: Boolean): Modifier = drawBehind {
    drawRect(hoja.tintas().let { if (conCartas) it.cabeza else it.hoja })
}

/** Anota de qué color es la carta de enfrente del mix. [sinPortada] = un género (se abre desde abajo, donde ya no queda nada de ella) o sin internet. */
@Composable
internal fun TintasDeExplorar(hoja: HojaDeInicio, carta: Recomendacion?, lista: LazyListState, sinPortada: Boolean) {
    val portada: ImageBitmap? = carta?.let { rememberPortadaMix(it) }
    val de by produceState<Color?>(null, portada) {
        // Mientras llega la portada de la que sigue se queda el color de antes.
        if (portada != null) value = withContext(Dispatchers.Default) { colorDominante(portada) }
    }
    val color = animateColorAsState(de ?: VINO_DE_FOSTER, tween(500), label = "tinta de Explorar")
    val oscuro = Onix.inicio.oscuro
    val tintas = remember(oscuro) { derivedStateOf { tintasDeInicio(color.value, oscuro) } }
    SideEffect { hoja.arriba = tintas; hoja.lista = lista; hoja.sinPortada = sinPortada }
}

/** La hoja, detrás de la lista y debajo de las cartas. */
@Composable
internal fun FondoDeExplorar(hoja: HojaDeInicio, lista: LazyListState) {
    Box(Modifier.fillMaxSize().drawBehind {
        val t = hoja.tintas()
        val abajo = hoja.tintas(mas = 1f).hojaAbajo
        val y = if (lista.firstVisibleItemIndex > 0) -1f else hoja.alto - lista.firstVisibleItemScrollOffset
        dibujaHoja(y, t.hoja, abajo)
    })
}
