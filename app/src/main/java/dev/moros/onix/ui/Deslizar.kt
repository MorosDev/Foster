package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Lo que pasa al deslizar una canción hacia un lado. */
internal class AccionDeslizar(
    val texto: String,
    val icono: ImageVector,
    /** Rojo (borrar/quitar) o claro (agregar). */
    val peligro: Boolean,
    /** La fila se va de la pantalla antes de hacerlo (quitar); si no, regresa a su lugar (agregar, borrar con aviso). */
    val seVa: Boolean,
    val hacer: () -> Unit,
)

private val ROJO_DESLIZAR = Color(0xFFC8102E)

/**
 * Envuelve una fila de canción para deslizarla (como la cola del reproductor): a la derecha hace [derecha], a la
 * izquierda [izquierda]. Detrás se asoma lo que va a pasar y al pasar el 30 % del ancho vibra y se enciende.
 * Solo toma el gesto si es horizontal, así que el scroll de la lista sigue igual.
 */
@Composable
internal fun Deslizable(
    clave: Any,
    derecha: AccionDeslizar?,
    izquierda: AccionDeslizar?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (derecha == null && izquierda == null) {
        Box(modifier) { content() }
        return
    }
    val o = Onix.current
    val p = o.palette
    val haptico = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()
    val dx = remember(clave) { Animatable(0f) }
    val der by rememberUpdatedState(derecha)
    val izq by rememberUpdatedState(izquierda)
    val densidad = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val ancho = constraints.maxWidth.toFloat()
        val umbral = ancho * 0.3f
        val x = dx.value
        val accion = if (x > 0f) derecha else if (x < 0f) izquierda else null
        if (accion != null) {
            val pasa = abs(x) >= umbral
            val color = if (accion.peligro) ROJO_DESLIZAR.copy(alpha = if (pasa) 0.9f else 0.5f)
            else p.textPrimary.copy(alpha = if (pasa) 0.24f else 0.12f)
            // Solo el hueco que deja la fila (la fila no tiene fondo propio).
            Box(Modifier.matchParentSize().padding(vertical = 4.dp)) {
                Row(
                    Modifier
                        .align(if (x > 0f) Alignment.CenterStart else Alignment.CenterEnd)
                        .width(with(densidad) { abs(x).toDp() })
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(color)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = if (x > 0f) Arrangement.Start else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        accion.icono, null, tint = p.textPrimary,
                        modifier = Modifier.size(24.dp).graphicsLayer { val s = if (pasa) 1.15f else 0.9f; scaleX = s; scaleY = s },
                    )
                    Spacer(Modifier.width(12.dp))
                    OnixText(accion.texto, size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold, numerosFijos = false, maxLines = 1)
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(dx.value.roundToInt(), 0) }
                .pointerInput(clave) {
                    var cruzo = false
                    detectHorizontalDragGestures(
                        onDragStart = { cruzo = false },
                        onDragEnd = {
                            val v = dx.value
                            val a = if (v >= umbral) der else if (v <= -umbral) izq else null
                            alcance.launch {
                                if (a == null) {
                                    dx.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                                } else if (a.seVa) {
                                    dx.animateTo(if (v > 0f) ancho else -ancho, tween(180))
                                    a.hacer()
                                    // Si la fila sigue en la lista (p. ej. al deshacer), que vuelva a su lugar.
                                    delay(400)
                                    dx.snapTo(0f)
                                } else {
                                    a.hacer()
                                    dx.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                                }
                            }
                        },
                        onDragCancel = { alcance.launch { dx.animateTo(0f) } },
                    ) { cambio, cantidad ->
                        val nuevo = dx.value + cantidad
                        // Hacia un lado sin acción no se mueve.
                        if ((nuevo > 0f && der == null) || (nuevo < 0f && izq == null)) return@detectHorizontalDragGestures
                        cambio.consume()
                        alcance.launch { dx.snapTo(nuevo.coerceIn(-ancho * 0.6f, ancho * 0.6f)) }
                        val ahora = abs(nuevo) >= umbral
                        if (ahora != cruzo) {
                            cruzo = ahora
                            haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                },
        ) { content() }
    }
}

/** Un aviso abajo con "Deshacer" (por si deslizaste sin querer). Desaparece solo a los 4 s. */
internal class AvisoDeshacer(val texto: String, val boton: String = "Deshacer", val dura: Long = 4000, val deshacer: () -> Unit)

@Composable
internal fun BarraDeshacer(aviso: AvisoDeshacer?, onCerrar: () -> Unit, modifier: Modifier = Modifier) {
    val e = Onix.inicio
    val o = Onix.current
    val p = o.palette
    LaunchedEffect(aviso) {
        if (aviso != null) { delay(aviso.dura); onCerrar() }
    }
    AnimatedVisibility(
        visible = aviso != null,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        val a = aviso ?: return@AnimatedVisibility
        val forma = RoundedCornerShape(16.dp)
        Row(
            Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(48.dp)
                .shadow(8.dp, forma)
                .clip(forma)
                .background(e.alzada)
                .border(1.dp, e.linea, forma)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OnixText(
                a.texto, size = o.text(14), color = e.texto, align = androidx.compose.ui.text.style.TextAlign.Start,
                numerosFijos = false, modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).clickableSinOnda { a.deshacer(); onCerrar() }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                // El rojo se pierde sobre el color de algunas portadas.
                OnixText(a.boton, size = o.text(14), color = if (e.caracter.deLaPortada) e.texto else e.corazon, weight = FontWeight.Bold, numerosFijos = false)
            }
        }
    }
}

