package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.filled.Album
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CoverFrame
import dev.moros.onix.theme.Onix

/** Acciones del reproductor que la pantalla puede pedir. */
class PlayerActions(
    val onTogglePlay: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeek: (Float) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onToggleFavorite: () -> Unit,
    /** Adelantar/atrasar (ms) con dobles toques en la portada. */
    val onSaltar: (Long) -> Unit = {},
    /** Deslizar la portada a la derecha: la canción anterior (sin "regresar al inicio"). */
    val onAnteriorCancion: () -> Unit = onPrevious,
    /** Mantener presionada la portada: 2× (DOBLE_NO / DOBLE_MANTENIDO / DOBLE_FIJO). */
    val onDobleVelocidad: (Int) -> Unit = {},
)

/** En una radio, en lugar de la barra de tiempo: una línea quieta y "EN VIVO" (sin rojo). */
@Composable
internal fun EnVivo() {
    val o = Onix.current
    val p = o.palette
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(2.dp).background(p.border))
        OnixText("EN VIVO", size = o.text(12), color = p.textSecondary, letterSpacing = 2.sp, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}

/** Botón rojo de play/pausa con su contorno. */
@Composable
fun PlayButton(playing: Boolean, size: Int, onClick: () -> Unit) {
    val p = Onix.current.palette
    val interior = (size * 0.84f).dp
    Box(
        Modifier.size(size.dp).border(1.dp, p.principal, CircleShape).tocableHundido(onClick, hundir = 0.9f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(interior)
                .background(p.principal, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Play y pausa se transforman uno en otro (giro corto + escala), no cambian de golpe.
            AnimatedContent(
                targetState = playing,
                transitionSpec = {
                    (fadeIn(tween(160)) + androidx.compose.animation.scaleIn(tween(200), initialScale = 0.6f)) togetherWith
                        (fadeOut(tween(120)) + androidx.compose.animation.scaleOut(tween(120), targetScale = 0.6f))
                },
                label = "play",
            ) { sonando ->
                Icon(
                    if (sonando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (sonando) "Pausar" else "Reproducir",
                    tint = p.onPrincipal,
                    modifier = Modifier.size((size * 0.4f).dp),
                )
            }
        }
    }
}

/**
 * Texto de Foster con alto de línea fijo y sin relleno extra de la fuente,
 * para que no se encime ni salte al cambiar de tamaño o de tema.
 */
@Composable
fun OnixText(
    text: String,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    title: Boolean = false,
    align: TextAlign = TextAlign.Center,
    weight: FontWeight? = null,
    maxLines: Int = 1,
    fontOverride: FontFamily? = null,
    /** Números de ancho fijo (tiempos). En títulos y cantidades se ve mejor con números normales. */
    numerosFijos: Boolean = true,
    /** Sombra del texto (p. ej. sobre fotos claras). */
    sombra: androidx.compose.ui.graphics.Shadow? = null,
    /** Alto de renglón. Un título muy grande en dos renglones se ve partido con el de siempre. */
    alto: TextUnit = 1.3.em,
) {
    val o = Onix.current
    val peso = weight ?: if (title) FontWeight.Medium else FontWeight.Normal
    // Lo grande y grueso es un título aunque no lo diga: así la letra de títulos que eligió la persona llega a los
    // encabezados de todas las pantallas sin marcar uno por uno.
    val deTitulo = fontOverride == null && (title || (size.isSp && size.value >= TITULO_DESDE_SP && peso >= FontWeight.SemiBold))
    val familia = fontOverride ?: if (deTitulo) o.titleFont else o.bodyFont
    val tam = if (deTitulo && size.isSp) (size.value * dev.moros.onix.theme.LetraFoster.escalaDe(familia)).sp else size
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = familia,
            fontWeight = peso,
            // Números de ancho fijo: los tiempos no "bailan" al avanzar.
            fontFeatureSettings = if (numerosFijos) "tnum" else null,
            fontSize = tam,
            color = color,
            letterSpacing = letterSpacing,
            textAlign = align,
            lineHeight = alto,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
            shadow = sombra,
        ),
    )
}

/** Desde este tamaño (con SemiBold o más) un texto se dibuja con la letra de títulos. */
private const val TITULO_DESDE_SP = 20f

/** [OnixText] con partes en negritas u otro color (p. ej. las guías de los avisos de fallos). */
@Composable
fun OnixText(
    text: androidx.compose.ui.text.AnnotatedString,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    weight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    fontOverride: FontFamily? = null,
    alto: TextUnit = 1.45.em,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    val o = Onix.current
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = fontOverride ?: o.bodyFont,
            fontWeight = weight ?: FontWeight.Normal,
            fontSize = size,
            color = color,
            textAlign = align,
            lineHeight = alto,
            letterSpacing = letterSpacing,
        ),
    )
}

/** Toque sin la onda gris de Material, que se ve fuera de lugar en Foster. */
@Composable
fun Modifier.clickableSinOnda(onClick: () -> Unit): Modifier = tocableHundido(onClick, 1f)

/**
 * Toque sin la onda gris de Material, que se ve fuera de lugar en Foster. Con [hundir] < 1 el elemento
 * se encoge un poquito mientras lo presionas (botones y tarjetas) y regresa con un resorte suave.
 */
@Composable
fun Modifier.tocableHundido(onClick: () -> Unit, hundir: Float): Modifier {
    val fuente = remember { MutableInteractionSource() }
    val base = if (hundir < 1f) {
        val apretado by fuente.collectIsPressedAsState()
        val escala by androidx.compose.animation.core.animateFloatAsState(
            if (apretado) hundir else 1f,
            androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 700f),
            label = "hundir",
        )
        this.graphicsLayer { scaleX = escala; scaleY = escala }
    } else {
        this
    }
    return base.clickable(interactionSource = fuente, indication = null, onClick = onClick)
}

fun tiempo(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}


/** Burbujita tenue sobre la portada ("+20 s", "2×"): neutra, sin rojo. */
@Composable
internal fun AvisoPortada(visible: Boolean, texto: String, modifier: Modifier) {
    val o = Onix.current
    val p = o.palette
    // Recuerda el último texto para que no cambie mientras se desvanece.
    var ultimo by remember { mutableStateOf(texto) }
    if (visible) ultimo = texto
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(tween(120)) + androidx.compose.animation.scaleIn(tween(160), initialScale = 0.9f),
        exit = androidx.compose.animation.fadeOut(tween(220)),
        modifier = modifier,
    ) {
        Box(
            Modifier
                .background(p.background.copy(alpha = 0.72f), RoundedCornerShape(o.cardRadius))
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            OnixText(ultimo, size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold)
        }
    }
}
