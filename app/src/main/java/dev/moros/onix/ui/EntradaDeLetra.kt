package dev.moros.onix.ui

import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Onix
import kotlin.math.abs
import kotlin.math.min

/*
 * De la portada a la letra y de regreso. La letra de escena no se abre encima: sale de la portada que está en el reproductor, esté donde esté, y al
 * cerrarse regresa ahí. Mientras, la de abajo se esconde para que no se vean dos.
 */

/** Dónde está ahorita la portada de lo que suena, sea cual sea el diseño del reproductor. */
internal class MarcoDePortada {
    var donde: LayoutCoordinates? = null
    var radio: Dp = 0.dp
    var funde = false
    /** La tiene la letra: la del reproductor no se dibuja. */
    var prestada by mutableStateOf(false)

    /** Su lugar visto desde [desde]; null = no se ve ninguna portada. */
    fun visto(desde: LayoutCoordinates?, dp: Float): Marco? {
        val suyo = donde?.takeIf { it.isAttached } ?: return null
        if (desde == null || !desde.isAttached) return null
        val r = desde.localBoundingBoxOf(suyo, clipBounds = false)
        return if (r.width < 1f || r.height < 1f) null else Marco(RectF(r.left, r.top, r.right, r.bottom), radio.value * dp, funde)
    }
}

/** Null donde no se puede abrir la letra (las muestras de Ajustes). */
internal val LocalMarcoPortada = staticCompositionLocalOf<MarcoDePortada?> { null }

/** Esta es la portada de lo que suena, con esquinas de [radio]. [funde] = de orilla a orilla o siempre girando: no se esconde, la letra se deshace en ella. */
internal fun Modifier.marcoDePortada(radio: Dp, funde: Boolean = false): Modifier = composed {
    val marco = LocalMarcoPortada.current ?: return@composed Modifier
    Modifier.onGloballyPositioned { marco.donde = it; marco.radio = radio; marco.funde = funde }.drawWithContent { if (funde || !marco.prestada) drawContent() }
}

/** Con las animaciones de Android quitadas, solo se funde. */
internal suspend fun Animatable<Float, AnimationVector1D>.entraLetra() = animateTo(1f, tween(((1f - value) * if (cruceQuieto) FUNDIDO else ENTRA).toInt(), easing = LinearEasing))
internal suspend fun Animatable<Float, AnimationVector1D>.saleLetra() = animateTo(0f, tween((value * if (cruceQuieto) FUNDIDO else SALE).toInt(), easing = LinearEasing))

// Lineales: cada escena reparte el tiempo entre sus partes y a cada una le pone su propia curva.
private const val ENTRA = 680
private const val SALE = 540
private const val FUNDIDO = 280

/** Los controles llegan cuando la portada ya casi está en su lugar. */
internal const val LLEGAN_CONTROLES = 0.55f
internal fun lleganControles(k: Float) = parejo((k - LLEGAN_CONTROLES) / 0.35f)

/** Regresa la letra a donde va la canción, después de moverla. */
@Composable
internal fun BotonSeguir(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.height(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.56f)).tocableHundido(onClick, 0.94f).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        OnixText("Seguir letra", size = Onix.current.text(14), color = Color.White, weight = FontWeight.Bold, numerosFijos = false)
    }
}

/** Una rayita por verso, para recorrer la letra donde arrastrar ya hace otra cosa: la que se lee es la alta. [onLee] recibe el verso bajo el dedo. */
@Composable
internal fun Rayitas(cuantas: Int, va: () -> Int, tinta: Color, onLee: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (cuantas < 2) return
    val leeAhora by rememberUpdatedState(onLee)
    Box(
        modifier.fillMaxWidth().height(40.dp).pointerInput(cuantas) {
            awaitEachGesture {
                val dedo = awaitFirstDown()
                var antes = -1
                fun en(x: Float) { val i = (x / size.width * cuantas).toInt().coerceIn(0, cuantas - 1); if (i != antes) { antes = i; leeAhora(i) } }
                dedo.consume()
                en(dedo.position.x)
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == dedo.id } ?: break
                    if (!c.pressed) break
                    en(c.position.x)
                    c.consume()
                }
            }
        }.drawBehind {
            val i = va()
            val paso = size.width / cuantas
            val ancho = min(paso * 0.6f, 3.dp.toPx())
            for (q in 0 until cuantas) {
                // Las de junto se levantan un poco: así se siente por dónde va el dedo.
                val alto = when (abs(q - i)) { 0 -> 20.dp; 1 -> 10.dp; 2 -> 6.dp; else -> 4.dp }.toPx()
                drawRoundRect(
                    tinta.copy(alpha = if (q == i) 1f else 0.42f), Offset(paso * (q + 0.5f) - ancho / 2, size.height / 2 - alto / 2), Size(ancho, alto), CornerRadius(ancho / 2),
                )
            }
        },
    )
}
