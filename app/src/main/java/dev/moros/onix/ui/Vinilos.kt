package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasDisco
import dev.moros.onix.theme.inicio

/**
 * El dibujo de un acetato, listo para pintarse: los surcos y la luz, que no se mueven con la vuelta. Los surcos son un
 * solo degradado que se repite: dibujar cada uno por separado costaba decenas de círculos por cuadro. En uno [grande]
 * van más juntos y se ven las rayas lisas entre canción y canción; en uno chico eso sería una mancha gris.
 */
internal fun acetato(centro: Offset, radio: Float, grande: Boolean, pasoMinimo: Float = 1f): DrawScope.() -> Unit {
    val surcos = Brush.radialGradient(
        0f to TintasDisco.surco, 0.5f to TintasDisco.surco,
        *(if (grande) arrayOf(0.72f to TintasDisco.cresta, 0.92f to TintasDisco.cresta) else arrayOf(0.8f to TintasDisco.cresta)),
        1f to TintasDisco.surco,
        center = centro, radius = (radio * if (grande) 0.022f else 0.07f).coerceAtLeast(pasoMinimo), tileMode = TileMode.Repeated,
    )
    fun b(alfa: Float) = TintasDisco.brillo.copy(alpha = alfa)
    val luz = Brush.sweepGradient(
        0f to b(0f), 0.337f to b(0f), 0.427f to b(0.17f), 0.507f to b(0f), 0.867f to b(0f), 0.927f to b(0.22f), 0.997f to b(0f), 1f to b(0f), center = centro,
    )
    return {
        drawCircle(surcos, radio, centro)
        if (grande) for (raya in RAYAS) drawCircle(TintasDisco.separador, radio * raya, centro, style = Stroke(radio * 0.008f))
        drawCircle(luz, radio, centro)
    }
}

private val RAYAS = floatArrayOf(0.467f, 0.617f, 0.777f)

/**
 * Un disco chico: la etiqueta (que recibe su medida) es lo único que gira. Se quita [hoyo] cuando algo de la etiqueta va
 * justo en el centro.
 */
@Composable
internal fun ViniloChico(lado: Dp, giro: () -> Float, modifier: Modifier = Modifier, hoyo: () -> Float = { 1f }, etiqueta: @Composable (Dp) -> Unit) {
    Box(
        modifier.size(lado).drawWithCache {
            val dibujo = acetato(Offset(size.width / 2, size.height / 2), size.minDimension / 2, grande = false, pasoMinimo = 2.dp.toPx())
            onDrawBehind { dibujo() }
        },
        contentAlignment = Alignment.Center,
    ) {
        val centro = lado * 0.56f
        Box(Modifier.size(centro).graphicsLayer { rotationZ = giro(); shape = CircleShape; clip = true }, contentAlignment = Alignment.Center) { etiqueta(centro) }
        Box(Modifier.size((lado * 0.07f).coerceAtLeast(4.dp)).graphicsLayer { alpha = hoyo() }.clip(CircleShape).background(TintasDisco.surco))
    }
}

/** Solo el plástico, para donde la etiqueta queda tapada. */
@Composable
internal fun Acetato(lado: Dp, modifier: Modifier = Modifier) {
    Spacer(
        modifier.size(lado).drawWithCache {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2
            val dibujo = acetato(c, r, grande = true, pasoMinimo = 2.dp.toPx())
            onDrawBehind {
                dibujo()
                drawCircle(TintasDisco.orilla, r - 0.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
            }
        },
    )
}

/** Un LP como el del reproductor: la etiqueta en su medida de verdad y el hoyo por el que se ve la pantalla. */
@Composable
private fun ViniloGrande(lado: Dp, giro: () -> Float, modifier: Modifier, etiqueta: @Composable (Dp) -> Unit) {
    val e = Onix.inicio
    Box(
        modifier.size(lado).drawWithCache {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2
            val dibujo = acetato(c, r, grande = true, pasoMinimo = 2.dp.toPx())
            onDrawBehind {
                dibujo()
                drawCircle(TintasDisco.orilla, r - 0.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val centro = lado * 0.35f
        Box(
            Modifier.size(centro).graphicsLayer { rotationZ = giro(); shape = CircleShape; clip = true }.background(e.linea)
                .drawWithContent { drawContent(); drawCircle(TintasDisco.aroEtiqueta, size.minDimension / 2, style = Stroke(2.dp.toPx())) },
            contentAlignment = Alignment.Center,
        ) { etiqueta(centro) }
        Box(Modifier.size((lado * 0.036f).coerceAtLeast(4.dp)).clip(CircleShape).background(e.fondo))
    }
}

/** El cartón de una funda casi no tiene esquinas. */
internal val FORMA_FUNDA = RoundedCornerShape(3.dp)

/** La esquina de una portada en las pantallas que comparten los dos diseños: la de siempre o, en Disco, la de una funda. */
@Composable
internal fun formaPortada(radio: Dp): Shape = if (DisenoElegido.diseno == Diseno.DISCO) FORMA_FUNDA else RoundedCornerShape(radio)

/**
 * Una funda de [lado] con su disco asomado a la derecha. [salida] (0..1) lo saca de [asoma] a [fuera]: se lee al dibujar,
 * para que jalarlo con el dedo no recomponga nada. El disco rueda mientras sale, además de lo que diga [giro].
 */
@Composable
internal fun FundaConDisco(
    lado: Dp,
    asoma: Dp,
    fuera: Dp,
    salida: () -> Float,
    giro: () -> Float,
    etiqueta: @Composable (Dp) -> Unit,
    modifier: Modifier = Modifier,
    portada: @Composable BoxScope.() -> Unit,
) {
    val disco = lado * 0.966f
    Box(modifier.size(lado + fuera, lado), contentAlignment = Alignment.CenterStart) {
        val base = lado - disco
        ViniloGrande(
            disco, { giro() + salida() * 140f },
            Modifier.graphicsLayer { translationX = (base + asoma + (fuera - asoma) * salida()).toPx() }.shadow(8.dp, CircleShape), etiqueta,
        )
        Box(
            Modifier.size(lado).shadow(12.dp, FORMA_FUNDA).background(Onix.inicio.tarjeta)
                .drawWithContent { drawContent(); drawRect(TintasDisco.orilla, style = Stroke(2.dp.toPx())) },
            content = portada,
        )
    }
}
