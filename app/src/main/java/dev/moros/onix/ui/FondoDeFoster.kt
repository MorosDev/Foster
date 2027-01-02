package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tintasDeInicio

/*
 * El color de Foster en las pantallas sin portada detrás (Biblioteca, Ajustes, Perfil, estadísticas): solo hasta arriba, y de ahí se deshace en el fondo del tema.
 */

/** null en Disco: ahí el color ya lo pone la portada que suena. */
@Composable
internal fun rememberTintaDeArriba(): Color? {
    val oscuro = Onix.inicio.oscuro
    return if (DisenoElegido.diseno == Diseno.DISCO) null else remember(oscuro) { tintasDeInicio(null, oscuro).cabeza }
}

/** La tinta de una pantalla que empieza en [desde] y mide [alto]. Una barra pegada arriba pinta con ella el mismo pedazo que tiene detrás. */
private fun seDeshace(tinta: Color, desde: Float, alto: Float): Brush = Brush.verticalGradient(
    0f to tinta, 0.16f to tinta.copy(alpha = 0.78f), 0.34f to tinta.copy(alpha = 0.32f), 0.55f to tinta.copy(alpha = 0f), startY = desde, endY = desde + alto,
)

/** El fondo completo de una de esas pantallas, sobre [base]. */
@Composable
internal fun Modifier.fondoDeFoster(base: Color): Modifier {
    val tinta = rememberTintaDeArriba()
    return drawBehind {
        drawRect(base)
        if (tinta != null) drawRect(seDeshace(tinta, 0f, size.height))
    }
}

/** Lo que una pantalla pinta detrás de todo ([tinta] arriba y una luz redonda de [color]) y dónde queda: lo usan las barras que se pegan arriba de su lista. */
internal class LuzDeArriba(val tinta: Color?, val color: Color = Color.Transparent, val radio: Dp = 420.dp) {
    var caja by mutableStateOf(Rect.Zero)

    fun Modifier.seMide(): Modifier = onGloballyPositioned { caja = it.boundsInRoot() }
}

internal val LocalLuzDeArriba = staticCompositionLocalOf<LuzDeArriba?> { null }

/**
 * Fondo de una barra que se pega arriba. Tiene que tapar la lista que pasa por debajo, pero un color liso dejaba un rectángulo cortando la luz: aquí pinta encima el mismo
 * pedazo que hay detrás, y no se nota la orilla.
 */
@Composable
internal fun Modifier.fondoBib(color: Color): Modifier {
    val luz = LocalLuzDeArriba.current ?: return background(color)
    var donde by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { donde = it.positionInRoot() }
        .drawBehind {
            drawRect(color)
            val c = luz.caja
            if (c.height > 0f) luz.tinta?.let { drawRect(seDeshace(it, c.top - donde.y, c.height)) }
            if (luz.color != Color.Transparent) drawRect(
                Brush.radialGradient(listOf(luz.color, Color.Transparent), center = Offset(c.center.x - donde.x, c.top - donde.y), radius = luz.radio.toPx()),
            )
        }
}
