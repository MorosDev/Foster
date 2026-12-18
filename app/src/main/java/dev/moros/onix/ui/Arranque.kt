package dev.moros.onix.ui

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import dev.moros.onix.R
import dev.moros.onix.theme.BIENVENIDA
import dev.moros.onix.theme.ManropeConLigera

/** Solo la primera vez que se abre la app (arranque en frío), no al volver a ella. */
object Arranque {
    var visto = false
}

/** Segundos desde que apareció (se lee en las fases de dibujo para no recomponer cada cuadro). */
@Composable
internal fun rememberReloj(): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { t.floatValue = (it - t0) / 1_000_000_000f }
    }
    return t
}

/** Avance 0..1 de un tramo de la animación que empieza en [inicio] y dura [dur] segundos. */
internal fun tramo(t: Float, inicio: Float, dur: Float, curva: Easing = LinearEasing): Float =
    curva.transform(((t - inicio) / dur).coerceIn(0f, 1f))

private val SUBE = CubicBezierEasing(0.3f, 0f, 0.3f, 1.4f)
private val VAIVEN = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val DESLIZA = CubicBezierEasing(0.6f, 0f, 0.2f, 1f)
private val ESCRIBE = CubicBezierEasing(0.5f, 0f, 0.3f, 1f)
private val OLA = CubicBezierEasing(0.45f, 0f, 0.35f, 1f)
private val ABRE = CubicBezierEasing(0.7f, 0f, 0.25f, 1f)
private val SALE = CubicBezierEasing(0.42f, 0f, 1f, 1f)

/** Gris al 34 % de brillo con un poco de contraste (escala de grises, brillo .34, contraste 1.1). */
private val FILTRO_FONDO: ColorFilter = run {
    val k = 0.34f * 1.1f
    val off = (0.5f - 0.5f * 1.1f) * 255f
    val r = 0.2126f * k; val g = 0.7152f * k; val b = 0.0722f * k
    ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(r, g, b, 0f, off, r, g, b, 0f, off, r, g, b, 0f, off, 0f, 0f, 0f, 1f, 0f)))
}

/** Las 4 barras del ecualizador (viewport 64): x, alto; todas terminan abajo en y = 52. */
private val BARRAS = listOf(10f to 38f, 22f to 46f, 34f to 32f, 46f to 40f)

/**
 * La animación de arranque (~4 s):
 * 1. Los audífonos en gris aparecen con un zoom lentísimo.
 * 2. Ecualizador rojo: suben las barras una por una con rebote y siguen moviéndose.
 * 3. El ecualizador se recorre a la izquierda y "Foster music" se escribe, con una ola coral → ámbar → crema.
 * 4. El nombre se desvanece y un círculo se abre desde el centro; luego se desvanece hacia la app.
 */
@Composable
fun ArranqueOnix(onTerminar: () -> Unit) {
    val e = BIENVENIDA
    val reloj = rememberReloj()
    val t by reloj
    LaunchedEffect(Unit) {
        while (reloj.value < 4.1f) withFrameNanos { }
        Arranque.visto = true
        onTerminar()
    }
    val densidad = LocalDensity.current
    var anchoFila = remember { mutableIntStateOf(0) }
    var anchoNombre = remember { mutableIntStateOf(0) }
    val eqPx = with(densidad) { 64.dp.toPx() }

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - tramo(reloj.value, 3.85f, 0.25f) }
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        ImagenOpcional(
            "arranque_fondo",
            contentScale = ContentScale.Crop,
            colorFilter = FILTRO_FONDO,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val v = reloj.value
                alpha = tramo(v, 0f, 1f)
                val z = 1.08f * (1.1f - 0.1f * tramo(v, 0f, 14f))
                scaleX = z; scaleY = z
            },
        )
        // Viñeta: oscuro en el centro (donde va el nombre) y en las orillas de arriba y abajo.
        Box(Modifier.fillMaxSize().drawBehind {
            scale(1f, (size.height * 0.22f) / (size.width * 0.7f), pivot = center) {
                drawRect(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.73f), 0.6f to Color.Black.copy(alpha = 0.27f), 1f to Color.Transparent, center = center, radius = size.width * 0.7f), topLeft = Offset(0f, -size.height * 4), size = Size(size.width, size.height * 9))
            }
            drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.8f), 0.22f to Color.Transparent, 0.78f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.87f)))
        })

        // Ecualizador + nombre. Empieza con el ecualizador al centro y se recorre cuando sale el nombre.
        Row(
            Modifier
                .onSizeChanged { anchoFila.intValue = it.width }
                .offset { IntOffset(((anchoFila.intValue / 2f - eqPx / 2f) * (1f - tramo(reloj.value, 1.05f, 0.55f, DESLIZA))).toInt(), 0) }
                .graphicsLayer {
                    val s = tramo(reloj.value, 3.25f, 0.4f, SALE)
                    alpha = 1f - s
                    val z = 1f - 0.04f * s
                    scaleX = z; scaleY = z
                    if (Build.VERSION.SDK_INT >= 31 && s > 0f) {
                        val r = 6.dp.toPx() * s
                        renderEffect = BlurEffect(r, r, TileMode.Decal)
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(64.dp)) {
                val u = size.width / 64f
                val v = reloj.value
                BARRAS.forEachIndexed { i, (x, alto) ->
                    val sube = tramo(v, 0.25f + i * 0.1f, 0.5f, SUBE)
                    val inicioVaiven = 1.6f + i * 0.15f
                    val vaiven = if (v < inicioVaiven) 1f else {
                        // Va y viene entre 1 y 0.45 cada 0.9 s.
                        val ciclo = ((v - inicioVaiven) / 0.9f)
                        val ida = (ciclo.toInt() % 2 == 0)
                        val f = VAIVEN.transform(ciclo - ciclo.toInt())
                        1f - 0.55f * (if (ida) f else 1f - f)
                    }
                    val h = alto * sube * vaiven * u
                    if (h > 0f) drawRoundRect(e.rojo, topLeft = Offset(x * u, 52f * u - h), size = Size(8f * u, h), cornerRadius = CornerRadius(4f * u))
                }
            }
            Spacer(Modifier.width(14.dp))
            val nombre = remember(e) {
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)) { append("Foster") }
                    withStyle(SpanStyle(fontWeight = FontWeight.Light, letterSpacing = 0.sp)) { append(" music") }
                }
            }
            val ancho = anchoNombre.intValue.toFloat().coerceAtLeast(1f)
            // La ola: un degradado 4 veces más ancho que el nombre que se recorre de derecha a izquierda.
            val ola = tramo(t, 1.15f, 1.35f, OLA)
            val inicio = -3f * ancho * (1f - ola)
            val brillo = tramo(t, 1.25f, 1.4f).let { if (it < 0.4f) it / 0.4f else 1f - (it - 0.4f) / 0.6f }
            Text(
                nombre,
                style = TextStyle(
                    fontFamily = ManropeConLigera,
                    fontSize = 40.sp,
                    lineHeight = 40.sp,
                    brush = Brush.horizontalGradient(
                        0f to e.tinta, 0.30f to e.tinta, 0.40f to e.coral, 0.46f to e.ambar, 0.50f to e.crema, 0.58f to e.tinta, 1f to e.tinta,
                        startX = inicio, endX = inicio + 4f * ancho,
                    ),
                    shadow = Shadow(e.brillo.copy(alpha = 0.53f * brillo), blurRadius = with(densidad) { 14.dp.toPx() }),
                ),
                softWrap = false,
                modifier = Modifier
                    .onSizeChanged { anchoNombre.intValue = it.width }
                    .drawWithContent {
                        val f = tramo(reloj.value, 1.25f, 1f, ESCRIBE)
                        clipRect(left = -40f, top = -40f, right = size.width * f, bottom = size.height + 40f) { this@drawWithContent.drawContent() }
                    },
            )
        }

        // Salida: un círculo del color del fondo que se abre desde el centro.
        Box(
            Modifier.size(60.dp).graphicsLayer {
                val z = 30f * tramo(reloj.value, 3.35f, 0.6f, ABRE)
                scaleX = z; scaleY = z
            }.background(e.fondoSalida, CircleShape),
        )
    }
}
