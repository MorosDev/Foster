package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.Song
import dev.moros.onix.theme.Onix
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun AbanicoPlaylist(
    canciones: List<Song>,
    fase: Animatable<Float, *>,
    girando: Boolean,
    /** Tocar la portada de enfrente (las de los lados solo se acercan). */
    onTocar: (Song) -> Unit = {},
    onDeslizar: (Int) -> Unit,
) {
    if (canciones.isEmpty()) return
    val p = Onix.current.palette
    val n = canciones.size
    val forma = RoundedCornerShape(16.dp)
    val desplazar by rememberUpdatedState(onDeslizar)
    val tocar by rememberUpdatedState(onTocar)
    val centro by remember(fase) { derivedStateOf { fase.value.roundToInt() } }
    val borrosa by remember(fase, girando) {
        derivedStateOf { fase.value.let { girando && abs(fase.velocity) > 8f } }
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(256.dp).clipToBounds()
            .semantics {
                if (n > 1 && !girando) customActions = listOf(
                    CustomAccessibilityAction("Portada anterior") { desplazar(-1); true },
                    CustomAccessibilityAction("Portada siguiente") { desplazar(1); true },
                )
            }
            .pointerInput(n, girando) {
            if (girando || n < 2) return@pointerInput
            var cambio = 0f
            detectHorizontalDragGestures(
                onDragStart = { cambio = 0f },
                onDragEnd = {
                    if (abs(cambio) >= 32.dp.toPx()) desplazar(if (cambio < 0) 1 else -1)
                },
            ) { change, delta ->
                change.consume()
                cambio += delta
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val lado = (maxWidth * .53f).coerceAtMost(216.dp)
        val ladoPx = with(LocalDensity.current) { lado.toPx() }
        // Solo cinco cuadros activos; no lee todas las portadas de una playlist larga.
        for (i in (centro - 2)..(centro + 2)) {
            val real = Math.floorMod(i, n)
            if (n < 5 && (i - centro !in -(n / 2)..((n - 1) / 2))) continue
            val song = canciones[real]
            key(song.id) {
                Box(
                    Modifier.size(lado).zIndex((3 - abs(i - centro)).toFloat())
                        .graphicsLayer {
                            val d = (i - fase.value).coerceIn(-2f, 2f)
                            val distancia = abs(d)
                            val m = distancia.coerceAtMost(1f)
                            translationX = d * ladoPx * .58f
                            translationY = m * ladoPx * .13f
                            rotationZ = d.coerceIn(-1f, 1f) * 12f
                            scaleX = 1f - m * .22f
                            scaleY = scaleX
                            alpha = ((1.85f - distancia) / .61f).coerceIn(0f, 1f) * (1f - .14f * m)
                        }
                        .clickableSinOnda { if (!girando) { if (i == centro) tocar(song) else desplazar(i - centro) } }
                        .then(if (borrosa) Modifier.blur(5.dp) else Modifier)
                        .clip(forma).border(1.dp, p.borderStrong, forma)
                        .semantics { contentDescription = "Portada: ${song.title}, ${song.artist}" },
                ) { PortadaDeAbanico(song, lado) }
            }
        }
    }
}

@Composable
internal fun BotonRuletaPlaylist(
    fase: Animatable<Float, *>,
    activa: Boolean,
    habilitada: Boolean,
    onClick: () -> Unit,
) {
    val p = Onix.current.palette
    Box(
        Modifier.size(56.dp).clip(CircleShape)
            .background(p.textPrimary.copy(alpha = if (activa) .24f else .08f))
            .then(if (activa) Modifier.border(1.dp, p.textPrimary.copy(alpha = .6f), CircleShape) else Modifier)
            .toggleable(value = activa, enabled = habilitada, role = Role.Switch, onValueChange = { onClick() })
            .semantics { contentDescription = "Orden aleatorio de la playlist" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(32.dp).graphicsLayer { rotationZ = fase.value }) {
            val radio = size.minDimension / 2
            drawCircle(p.textPrimary.copy(alpha = .35f), radio)
            repeat(3) { i ->
                drawArc(p.textPrimary, startAngle = i * 120f, sweepAngle = 59f, useCenter = true)
            }
            drawCircle(p.background, radio * .25f)
        }
        Canvas(Modifier.align(Alignment.TopCenter).size(12.dp)) {
            val punta = Path().apply {
                moveTo(size.width * .12f, size.height * .33f)
                lineTo(size.width * .88f, size.height * .33f)
                lineTo(size.width * .50f, size.height)
                close()
            }
            drawPath(punta, p.textPrimary)
        }
    }
}

/**
 * La mezcla de la ruleta por playlist (en memoria, mientras Foster siga abierto): la pantalla la lee al volver a entrar,
 * así lo que ves coincide con lo que suena.
 */
internal object MezclasPlaylist {
    private val mezclas = androidx.compose.runtime.mutableStateMapOf<String, LongArray>()
    fun de(id: String): LongArray? = mezclas[id]
    fun poner(id: String, ids: LongArray?) { if (ids == null) mezclas.remove(id) else mezclas[id] = ids }
}
