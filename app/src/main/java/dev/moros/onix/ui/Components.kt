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
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Download
import dev.moros.onix.theme.CoverFrame
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.ThumbStyle

/** Línea fina con un rombo al centro: el separador ornamental de Foster. */
@Composable
fun Ornament(modifier: Modifier = Modifier) {
    val o = Onix.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(o.palette.border))
        Text("✦", color = o.palette.textSecondary, fontSize = 9.sp)
        Box(Modifier.weight(1f).height(1.dp).background(o.palette.border))
    }
}

/**
 * Marco de la portada. El estilo (doble línea, simple, ninguno) sale del tema,
 * pero se puede forzar con [frame] (lo usa el gesto de deslizar sobre la portada).
 */
@Composable
fun CoverFrameBox(
    frame: CoverFrame,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val o = Onix.current
    val inner = RoundedCornerShape(o.coverRadius)
    val outer = RoundedCornerShape(o.coverRadius + 4.dp)
    when (frame) {
        CoverFrame.DOBLE_LINEA -> Box(
            modifier.border(1.dp, o.palette.borderStrong, outer).padding(6.dp),
        ) {
            Box(
                Modifier.matchParentSize()
                    .border(1.dp, o.palette.border, inner)
                    .background(o.palette.surface, inner),
                contentAlignment = Alignment.Center,
            ) { content() }
        }

        CoverFrame.SIMPLE -> Box(
            modifier.border(1.dp, o.palette.borderStrong, inner).background(o.palette.surface, inner),
            contentAlignment = Alignment.Center,
        ) { content() }

        CoverFrame.NINGUNO -> Box(
            modifier.background(o.palette.surface, inner),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/**
 * Barra de progreso de Foster: la parte avanzada en rojo, el resto en línea tenue
 * y un círculo como indicador. Se toca o se arrastra para moverse en la canción.
 */
@Composable
fun OnixProgress(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onChangeFinished: () -> Unit = {},
) {
    val o = Onix.current
    val latestOnChange by rememberUpdatedState(onChange)
    val latestFinished by rememberUpdatedState(onChangeFinished)
    val thumbStyle = o.source.shape.progressThumb
    Canvas(
        modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    latestOnChange((pos.x / size.width).coerceIn(0f, 1f))
                    latestFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { latestFinished() },
                    onDragCancel = { latestFinished() },
                ) { change, _ ->
                    latestOnChange((change.position.x / size.width).coerceIn(0f, 1f))
                }
            },
    ) {
        val y = size.height / 2
        val x = size.width * value
        val stroke = 2.dp.toPx()
        drawLine(o.palette.border, Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
        drawLine(o.palette.accent, Offset(0f, y), Offset(x, y), stroke, StrokeCap.Round)
        if (thumbStyle == ThumbStyle.CIRCULO) {
            drawCircle(o.palette.progressThumb, radius = 5.dp.toPx(), center = Offset(x, y))
        }
    }
}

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
    dev.moros.onix.theme.ConTema(temaDeHoja()) { HojaOnix(onDismiss, content) }
}

/**
 * Las hojas toman los colores y la letra de las pantallas nuevas (carbón de Explorar e Inter): casi todas salen de
 * aquí, así que se ven parejas con lo rediseñado sin rehacer cada una. Las del Grimorio conservan sus colores.
 */
@Composable
internal fun temaDeHoja(): dev.moros.onix.theme.ResolvedTheme = temaNuevo(Onix.current)

/** El tema de las hojas: lo de [temaDeHoja] leído al momento (para colores que se toman antes de abrirla). */
internal val Onix.hoja: dev.moros.onix.theme.ResolvedTheme
    @Composable get() = temaDeHoja()

@Composable
private fun temaNuevo(actual: dev.moros.onix.theme.ResolvedTheme): dev.moros.onix.theme.ResolvedTheme {
    val ini = Onix.inicio
    return remember(actual, ini) {
        val p = actual.palette
        when {
            // El Grimorio pinta sus hojas con fondo transparente y tinta vino: no se toca.
            p.background == androidx.compose.ui.graphics.Color.Transparent -> actual
            ini.oscuro -> actual.copy(
                headingFont = dev.moros.onix.theme.Inter, titleFont = dev.moros.onix.theme.Inter, bodyFont = dev.moros.onix.theme.Inter,
                palette = p.copy(
                    background = ini.fondo,
                    surface = ini.tarjeta,
                    border = ini.linea,
                    borderStrong = androidx.compose.ui.graphics.Color(0xFF3A393F),
                    textPrimary = ini.texto,
                    textSecondary = ini.tenue,
                ),
            )
            else -> actual.copy(headingFont = dev.moros.onix.theme.Inter, titleFont = dev.moros.onix.theme.Inter, bodyFont = dev.moros.onix.theme.Inter)
        }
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
        containerColor = p.surface,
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
    val latido = androidx.compose.animation.core.rememberInfiniteTransition(label = "silueta")
    val alfa by latido.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(900),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "alfa",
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
