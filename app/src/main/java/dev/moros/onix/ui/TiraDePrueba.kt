package dev.moros.onix.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.IconosSobreLaTira
import dev.moros.onix.theme.LetraFoster
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.conLetras
import dev.moros.onix.theme.inicio

private val ALTO_TIRA = 56.dp

/** Cuánto baja la app para dejarle lugar a la tira (con todo y la hora); 0 cuando no hay. */
private val LocalLugarDeLaTira = compositionLocalOf { 0.dp }

/**
 * Lo que ocupan la hora y la batería. Con la tira puesta son de ella. `WindowInsets.statusBars` leído a mano no se entera (solo lo
 * hace `windowInsetsPadding`), así que quien haga cuentas con esa altura la pide aquí.
 */
@Composable
internal fun altoDeLaHora(): Dp =
    if (LocalLugarDeLaTira.current > 0.dp) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

/** De coordenadas de la ventana a las de la app, que con la tira puesta empieza más abajo. */
@Composable
internal fun rememberLugarEnLaApp(): (LayoutCoordinates) -> Rect {
    val baja = with(LocalDensity.current) { LocalLugarDeLaTira.current.toPx() }
    return remember(baja) { { it.boundsInRoot().translate(0f, -baja) } }
}

/**
 * La app, y arriba la tira de "Probando Disco" mientras se prueba un tema. La app se dibuja en el lugar que queda, no debajo:
 * así nada se tapa y todo se puede tocar.
 */
@Composable
internal fun ConTiraDePrueba(onRegresar: () -> Unit, onQuedarse: () -> Unit, contenido: @Composable () -> Unit) {
    val prueba = DisenoElegido.prueba
    val lugar = if (prueba == null) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + ALTO_TIRA
    Box(Modifier.fillMaxSize()) {
        // Siempre la misma caja, haya tira o no: con otra se perdería todo lo que esté abierto al quitarla.
        Box(Modifier.fillMaxSize().padding(top = lugar).then(if (prueba != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
            CompositionLocalProvider(LocalLugarDeLaTira provides lugar, content = contenido)
        }
        // Mientras se va, sigue diciendo el nombre del que se estaba probando.
        var ultima by remember { mutableStateOf(prueba) }
        if (prueba != null) ultima = prueba
        AnimatedVisibility(
            prueba != null,
            enter = slideInVertically(tween(320, easing = FastOutSlowInEasing)) { -it },
            exit = slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { -it },
        ) { ultima?.let { Tira(it, onRegresar, onQuedarse) } }
    }
}

/** Con los colores al revés que la app y la letra de la persona, para que se vea que no es parte del tema. */
@Composable
private fun Tira(d: Diseno, onRegresar: () -> Unit, onQuedarse: () -> Unit) {
    val actual = Onix.current
    val letras = LetraFoster.propias
    val e = Onix.inicio
    IconosSobreLaTira(clara = e.oscuro)
    ConTema(remember(actual, letras) { conLetras(actual, letras) }) {
        val o = Onix.current
        Row(
            Modifier.fillMaxWidth().background(e.texto).clickableSinOnda {}
                .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()).height(ALTO_TIRA).padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Con letra grande no cabe en un renglón: el nombre pasa al de abajo en vez de perderse.
            OnixText("Probando ${d.nombre}", size = o.text(15), color = e.fondo, weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 2,
                modifier = Modifier.weight(1f))
            Spacer(Modifier.width(4.dp))
            BotonTira("Regresar", lleno = false, onRegresar)
            Spacer(Modifier.width(4.dp))
            BotonTira("Quedármelo", lleno = true, onQuedarse)
        }
    }
}

@Composable
private fun BotonTira(texto: String, lleno: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(Modifier.height(48.dp).tocableHundido(onClick, 0.96f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).then(if (lleno) Modifier.background(e.fondo) else Modifier)
                .padding(horizontal = if (lleno) 16.dp else 8.dp),
            contentAlignment = Alignment.Center,
        ) { OnixText(texto, size = Onix.current.text(14), color = if (lleno) e.texto else e.fondo, weight = FontWeight.Bold, maxLines = 1) }
    }
}
