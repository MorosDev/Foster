package dev.moros.onix.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.moros.onix.theme.inicio
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Download
import dev.moros.onix.theme.CoverFrame
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.paraLaCancion
import dev.moros.onix.theme.sobreLuzClara
import dev.moros.onix.theme.ThumbStyle

/** Ícono de control: todo el cuadro de 48dp responde al toque, no solo el dibujo. */
@Composable
fun ControlSlot(size: Int = 48, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val base = Modifier.size(size.dp)
    Box(
        if (onClick != null) base.tocableHundido(onClick, hundir = 0.85f) else base,
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Hoja inferior con el estilo de Foster (fondo del tema, asa fina, esquinas del tema). */
@Composable
fun OnixSheet(
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    dev.moros.onix.theme.ConTema(Onix.hoja) { HojaOnix(onDismiss, content) }
}

/**
 * Las hojas toman los colores del tema (aunque se abran desde el reproductor) y la letra elegida: casi todas salen de
 * aquí, así que se ven parejas con lo rediseñado sin rehacer cada una. Las del Grimorio conservan sus colores.
 */
@Composable
internal fun temaDeHoja(): dev.moros.onix.theme.ResolvedTheme = temaNuevo(Onix.current)

/** El de una página que lleva detrás la luz de una portada. */
@Composable
internal fun temaSobreLuz(): dev.moros.onix.theme.ResolvedTheme = temaDeHoja().let { t -> remember(t) { t.sobreLuzClara() } }

/** El reproductor oscuro está abierto: lo que se abre encima (sus opciones, «Añadir a playlist») va oscuro también con la app clara. */
internal object SobreElReproductor { var oscuro by mutableStateOf(false) }

@Composable
internal fun HojasOscuras(si: Boolean) = androidx.compose.runtime.DisposableEffect(si) { SobreElReproductor.oscuro = si; onDispose { SobreElReproductor.oscuro = false } }

/** El tema de las hojas y las ventanas, leído al momento (para colores que se toman antes de abrirlas). */
internal val Onix.hoja: dev.moros.onix.theme.ResolvedTheme
    @Composable get() = temaNuevo((LocalTemaSinVelo.current ?: Onix.current).let { if (SobreElReproductor.oscuro) it.paraLaCancion() else it })

@Composable
private fun temaNuevo(actual: dev.moros.onix.theme.ResolvedTheme): dev.moros.onix.theme.ResolvedTheme {
    val letras = dev.moros.onix.theme.LetraFoster.elegidas
    return remember(actual, letras) {
        // El Grimorio pinta sus hojas con fondo transparente y tinta vino: no se toca.
        if (actual.palette.background == androidx.compose.ui.graphics.Color.Transparent) actual
        else dev.moros.onix.theme.conLetras(actual, letras).copy(palette = actual.base.colores)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun HojaOnix(
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Onix.inicio.hoja,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = o.cardRadius * 2, topEnd = o.cardRadius * 2),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = o.space(1))
                    .size(width = 36.dp, height = 3.dp)
                    .background(p.borderStrong, RoundedCornerShape(2.dp)),
            )
        },
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars)
                .padding(horizontal = o.space(2))
                .padding(bottom = o.space(2)),
            content = content,
        )
    }
}

/** Título pequeño en mayúsculas para secciones de hojas (como los de Ajustes). */
@Composable
fun TituloSeccion(texto: String) {
    val o = Onix.current
    OnixText(
        texto.uppercase(),
        size = o.text(11),
        color = o.palette.textSecondary,
        letterSpacing = 0.9.sp,
        weight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        align = androidx.compose.ui.text.style.TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

/** Campo de texto de Foster: recuadro fino, sin decoración de Material. */
@Composable
fun OnixField(
    valor: String,
    onChange: (String) -> Unit,
    pista: String,
    modifier: Modifier = Modifier,
    unaLinea: Boolean = true,
) {
    val o = Onix.current
    val p = o.palette
    val shape = RoundedCornerShape(o.cardRadius)
    Box(
        modifier
            .fillMaxWidth()
            .border(1.dp, p.borderStrong, shape)
            .padding(horizontal = o.space(2), vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (valor.isEmpty()) {
            OnixText(pista, size = o.text(15), color = p.textSecondary, align = androidx.compose.ui.text.style.TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        androidx.compose.foundation.text.BasicTextField(
            value = valor,
            onValueChange = onChange,
            singleLine = unaLinea,
            maxLines = if (unaLinea) 1 else 3,
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = o.bodyFont, fontSize = o.text(15), color = p.textPrimary),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(p.textPrimary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * El botón ⬇ de Foster. Sin descarga en curso: la flecha. Descargando: un círculo que se va llenando con un
 * cuadrito en medio (como la Play Store); tocarlo DETIENE la descarga. [onMantener]: mantener presionado (opcional).
 */
@Composable
fun BotonDescarga(
    avance: dev.moros.onix.data.Avance?,
    onDescargar: () -> Unit,
    onDetener: () -> Unit,
    tam: Int = 48,
    conFondo: Boolean = true,
    onMantener: (() -> Unit)? = null,
) {
    val o = Onix.current
    val p = o.palette
    val toque = { if (avance == null) onDescargar() else onDetener() }
    Box(
        Modifier
            .size(tam.dp)
            .then(if (conFondo) Modifier.background(p.border, androidx.compose.foundation.shape.CircleShape) else Modifier)
            .then(if (onMantener != null) Modifier.toqueSinOnda(toque, onMantener) else Modifier.clickableSinOnda(toque)),
        contentAlignment = Alignment.Center,
    ) {
        // ⬇ ↔ círculo de progreso: uno se desvanece y el otro entra creciendo.
        androidx.compose.animation.AnimatedContent(
            targetState = avance != null,
            transitionSpec = {
                (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) +
                    androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(220), initialScale = 0.7f)) togetherWith
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
            },
            label = "descarga",
        ) { bajando ->
            Box(contentAlignment = Alignment.Center) {
                if (!bajando || avance == null) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Outlined.Download,
                        "Descargar",
                        tint = if (conFondo) p.textPrimary else p.textSecondary,
                        modifier = Modifier.size((tam * 0.45f).dp),
                    )
                } else {
                    val prog by androidx.compose.animation.core.animateFloatAsState(avance.progreso.coerceAtLeast(0.03f), label = "prog")
                    androidx.compose.material3.CircularProgressIndicator(
                        progress = { prog },
                        color = p.textPrimary,
                        trackColor = p.borderStrong,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size((tam * 0.7f).dp),
                    )
                    Box(Modifier.size((tam * 0.2f).dp).background(p.textPrimary, RoundedCornerShape(1.dp)))
                }
            }
        }
    }
}

/**
 * Silueta de algo que todavía está cargando: un bloque del color de las tarjetas que late suave (sin brillos).
 * Ocupa exactamente el lugar de lo que va a llegar, así nada brinca cuando aparece.
 */
@Composable
fun Silueta(modifier: Modifier, forma: androidx.compose.ui.graphics.Shape = RoundedCornerShape(4.dp)) {
    val p = Onix.current.palette
    val alfa by cicloInfinito(
        0.45f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(900),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        "alfa",
        quieto = 0.7f,
    )
    Box(modifier.graphicsLayer { alpha = alfa }.background(p.surface, forma).border(1.dp, p.border, forma))
}

/**
 * Imagen que aparece con un desvanecido corto cuando llega (no de golpe). Si ya estaba en memoria
 * al dibujarse, sale de una, sin animación.
 */
@Composable
fun ImagenSuave(imagen: androidx.compose.ui.graphics.ImageBitmap?, modifier: Modifier = Modifier, descripcion: String? = null) {
    val alfa by androidx.compose.animation.core.animateFloatAsState(
        if (imagen != null) 1f else 0f,
        androidx.compose.animation.core.tween(220),
        label = "imagen",
    )
    if (imagen != null) {
        androidx.compose.foundation.Image(
            imagen,
            descripcion,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier.graphicsLayer { alpha = alfa },
        )
    }
}


/** ¿Ya tienes en el celular esta canción de internet? (lo pone OnixApp; sirve para mostrar ✓ en vez de ⬇). */
val LocalYaLaTengo = androidx.compose.runtime.compositionLocalOf<(dev.moros.onix.data.Recomendacion) -> Boolean> { { false } }

/**
 * ⬇ de una canción de internet que, si ya la tienes, se vuelve ✓ gris (no se puede bajar otra vez).
 * El cambio ⬇ → progreso → ✓ es con desvanecido, sin saltos.
 */
@Composable
fun BotonDescargaO(
    rec: dev.moros.onix.data.Recomendacion?,
    avance: dev.moros.onix.data.Avance?,
    onDescargar: () -> Unit,
    onDetener: () -> Unit,
    tam: Int = 40,
    conFondo: Boolean = false,
) {
    val tengo = rec != null && avance == null && LocalYaLaTengo.current(rec)
    androidx.compose.animation.AnimatedContent(
        targetState = tengo,
        transitionSpec = {
            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(240), initialScale = 0.7f)) togetherWith
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
        },
        label = "tengo",
    ) { ya ->
        if (ya) {
            Box(Modifier.size(tam.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Filled.DownloadDone,
                    "Ya la tienes",
                    tint = Onix.current.palette.textSecondary,
                    modifier = Modifier.size((tam * 0.45f).dp),
                )
            }
        } else {
            BotonDescarga(avance, onDescargar, onDetener, tam = tam, conFondo = conFondo)
        }
    }
}
