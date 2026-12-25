package dev.moros.onix.ui

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import dev.moros.onix.R

/** Solo la primera vez que se abre la app (arranque en frío), no al volver a ella. */
object Arranque {
    var visto = false

    /**
     * Dónde está el logo de la firma del Inicio (px de la ventana) mientras se ve en pantalla. Si está al terminar,
     * el logo del arranque se sube y se encoge justo ahí; si no (bienvenida, otra pantalla), solo se desvanece.
     */
    var destino by mutableStateOf<Rect?>(null)

    /** Mientras corre, la firma del Inicio se esconde: el logo que sube ocupa su lugar y no se ven dos. */
    var enCurso by mutableStateOf(false)

    /** El color con que la firma se pinta en el tema actual (null = el logo tal cual, hueso). El logo llega ya así. */
    var colorDestino by mutableStateOf<Color?>(null)
}

/** Cuánto tarda en desvanecerse todo si se toca la pantalla a media animación. */
private const val SALTAR_DURA = 0.25f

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

private val HUESO = Color(0xFFF2F2F2)
private val CARBON = Color(0xFF0A0A0A)

private val SALE = Easing { 1f - (1f - it) * (1f - it) * (1f - it) }
private val IDA_VUELTA = Easing { if (it < 0.5f) 4f * it * it * it else 1f - (-2f * it + 2f).let { v -> v * v * v } / 2f }
private val SUAVE = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/** Rebota un poco al llegar (sobrepasa y regresa), para que las estrellas "brinquen". */
private fun rebote(x: Float): Float {
    val c = 1.70158f
    val y = x - 1f
    return 1f + (c + 1f) * y * y * y + c * y * y
}

// Medidas de firma_foster (su viewport): el logo completo, la F dentro de él y las 7 estrellas (centro x, y, tamaño).
private const val LOGO_W = 2490f
private const val LOGO_H = 1118f
private const val F_W = 808f
private const val F_H = 1026f
private val F_CENTRO = Offset(F_W / 2f, 50f + F_H / 2f)
private val ESTRELLAS = listOf(
    Triple(1489f, 98f, 182f), Triple(1973f, 147f, 134f), Triple(876f, 238f, 72f), Triple(158f, 464f, 140f),
    Triple(2421f, 485f, 70f), Triple(778f, 542f, 70f), Triple(2234f, 587f, 90f),
)

/** Cuándo empieza a subir al Inicio y cuánto dura cada salida. */
private const val SUBE_EN = 2.25f
private const val FIN_SUBIENDO = 3.3f
private const val FIN_SOLO = 2.75f

/**
 * La animación de arranque (~3.3 s), "desde el ícono":
 * 1. Empieza con el ícono hueso de 88 dp, idéntico al que Android 12+ enseña al abrir (ic_arranque), así no se nota
 *    el paso del sistema a la app.
 * 2. El cuadro crece hasta llenar la pantalla y se oscurece al carbón; la F se vuelve hueso.
 * 3. La F viaja a su lugar en el logo mientras el resto de "Foster" se descubre de izquierda a derecha y brincan
 *    las estrellas.
 * 4. Si el Inicio está debajo, el logo se sube y se encoge hasta su firma ([Arranque.destino]) y el fondo se
 *    desvanece dejando ver el Inicio; si no, todo se desvanece.
 */
@Composable
fun ArranqueOnix(onTerminar: () -> Unit) {
    dev.moros.onix.theme.IconosDelSistemaClaros()
    val reloj = rememberRelojParejo()
    // Los vectores se pasan a imagen UNA vez (al tamaño más grande en que salen) y luego solo se mueven y escalan:
    // trazar sus curvas en cada cuadro, y más con tamaños que cambian, era lo que trababa la animación.
    val context = LocalContext.current
    val densidad = LocalDensity.current.density
    val imagenes = remember {
        val s = 292f * densidad / LOGO_W
        fun imagen(id: Int, w: Float, h: Float) =
            requireNotNull(ContextCompat.getDrawable(context, id)).toBitmap(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)).asImageBitmap()
        Triple(
            imagen(R.drawable.foster_f, F_W * s, F_H * s),
            imagen(R.drawable.firma_foster, LOGO_W * s, LOGO_H * s),
            imagen(R.drawable.foster_estrella, 200f * s * 1.3f, 198f * s * 1.3f),
        )
    }
    val (f, logo, estrella) = imagenes
    // Se decide UNA vez, al empezar a subir: si en ese momento la firma del Inicio está en pantalla.
    var subir by remember { mutableStateOf<Boolean?>(null) }
    // Tocar a media animación la salta (se desvanece rápido). Antes el toque pasaba a la app de abajo: podías
    // abrir Ajustes y la animación seguía encima como si nada.
    var saltarEn by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        Arranque.enCurso = true
        while (true) {
            withFrameNanos { }
            val t = reloj.value
            if (subir == null && t >= SUBE_EN) subir = Arranque.destino != null
            val fin = saltarEn?.let { it + SALTAR_DURA } ?: when (subir) { true -> FIN_SUBIENDO; false -> FIN_SOLO; null -> Float.MAX_VALUE }
            if (t >= fin) break
        }
        Arranque.visto = true
        Arranque.enCurso = false
        onTerminar()
    }

    Canvas(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        ev.changes.forEach { it.consume() }
                        if (saltarEn == null && ev.changes.any { it.pressed }) saltarEn = reloj.value
                    }
                }
            }
            .graphicsLayer { alpha = saltarEn?.let { 1f - tramo(reloj.value, it, SALTAR_DURA) } ?: 1f },
    ) {
        val t = reloj.value
        val destino = if (subir == true) Arranque.destino else null
        // Antes de Android 12 no hay ícono del sistema: el cuadro aparece rápido en vez de estar desde el inicio.
        val entrada = if (Build.VERSION.SDK_INT >= 31) 1f else tramo(t, 0f, 0.2f)
        val salidaSola = if (subir == false) tramo(t, SUBE_EN, FIN_SOLO - SUBE_EN, SUAVE) else 0f

        // Fondo carbón: con el Inicio debajo se desvanece mientras el logo sube.
        val fondo = if (destino != null) 1f - tramo(t, 2.55f, 0.55f, SUAVE) else 1f - salidaSola
        drawRect(CARBON, alpha = fondo)

        // 1–2. El cuadro hueso que crece y se oscurece.
        val crece = tramo(t, 0.15f, 0.55f, SALE)
        val oscurece = tramo(t, 0.6f, 0.35f, IDA_VUELTA)
        val inicial = 88.dp.toPx()
        val lado = inicial + (maxOf(size.width, size.height) * 1.6f - inicial) * crece
        val esquina = 24.dp.toPx() * (1f - crece)
        val alfaCuadro = (1f - tramo(t, 0.95f, 0.05f)) * entrada
        if (alfaCuadro > 0f) drawRoundRect(
            lerp(HUESO, CARBON, oscurece),
            topLeft = Offset(center.x - lado / 2f, center.y - lado / 2f),
            size = Size(lado, lado),
            cornerRadius = CornerRadius(esquina),
            alpha = alfaCuadro,
        )

        // El logo a 292 dp de ancho, centrado (8 dp abajo del centro); luego sube a la firma del Inicio.
        val s = 292.dp.toPx() / LOGO_W
        val origen = Offset(center.x, center.y + 8.dp.toPx())
        val u = if (destino != null) tramo(t, SUBE_EN, 0.65f, SUAVE) else 0f
        val k = if (destino != null) 1f + (destino.height / (LOGO_H * s) - 1f) * u else 1f
        val haciaArriba = if (destino != null) (destino.center - origen) * u else Offset.Zero
        val alfaLogo = (1f - salidaSola) * entrada
        // En tema claro la firma es oscura: el logo se va tiñendo mientras sube para llegar ya de su color.
        val tinta = Arranque.colorDestino?.let { lerp(HUESO, it, u) } ?: HUESO
        val esquinaLogo = Offset(origen.x - LOGO_W * s / 2f, origen.y - LOGO_H * s / 2f)

        translate(haciaArriba.x, haciaArriba.y) {
            scale(k, k, pivot = origen) {
                // 3. El resto del logo, descubierto de izquierda a derecha con orilla suave.
                val descubre = tramo(t, 1.15f, 0.7f, IDA_VUELTA)
                if (descubre > 0f) {
                    val ini = esquinaLogo.x + 662f * s
                    val fin = esquinaLogo.x + (LOGO_W + 40f) * s
                    val borde = ini + (fin - ini) * descubre
                    val suave = 30.dp.toPx()
                    // La capa mide lo que el logo (una del tamaño de la pantalla o más cuesta mucho en cada cuadro).
                    val zona = Rect(esquinaLogo, Size(LOGO_W * s, LOGO_H * s))
                    drawIntoCanvas { it.saveLayer(zona, Paint()) }
                    pintar(logo, esquinaLogo, zona.size, tinta, alfaLogo)
                    drawRect(
                        Brush.horizontalGradient(0f to Color.White, 1f to Color.Transparent, startX = borde - suave, endX = borde),
                        topLeft = zona.topLeft, size = zona.size, blendMode = BlendMode.DstIn,
                    )
                    drawIntoCanvas { it.restore() }
                }

                // La F: del centro del cuadro (46 dp de alto) a su lugar en el logo, de carbón a hueso.
                val viaja = tramo(t, 1.0f, 0.55f, IDA_VUELTA)
                val enLogo = esquinaLogo + F_CENTRO * s
                val centroF = center + (enLogo - center) * viaja
                val k0 = 46.dp.toPx() / F_H
                val escalaF = k0 + (s - k0) * viaja
                pintar(
                    f, centroF - Offset(F_W * escalaF / 2f, F_H * escalaF / 2f), Size(F_W * escalaF, F_H * escalaF),
                    lerp(CARBON, tinta, oscurece), alfaLogo,
                )

                // Las estrellas brincan una tras otra.
                ESTRELLAS.forEachIndexed { i, (x, y, z) ->
                    val e = tramo(t, 1.7f + i * 0.05f, 0.32f)
                    if (e > 0f) {
                        val c = esquinaLogo + Offset(x, y) * s
                        val lado2 = z * s * rebote(e)
                        rotate((1f - e) * -60f, pivot = c) {
                            pintar(estrella, c - Offset(lado2 / 2f, lado2 / 2f), Size(lado2, lado2), tinta, alfaLogo)
                        }
                    }
                }
            }
        }
    }
}

/** Dibuja una imagen ya hecha, teñida de un color y escalada al rectángulo dado (sin volver a trazar nada). */
private fun DrawScope.pintar(img: ImageBitmap, esquina: Offset, medida: Size, color: Color, alfa: Float) {
    if (alfa <= 0f || medida.width <= 0f) return
    translate(esquina.x, esquina.y) {
        scale(medida.width / img.width, medida.height / img.height, pivot = Offset.Zero) {
            drawImage(img, alpha = alfa, colorFilter = ColorFilter.tint(color))
        }
    }
}

/**
 * Reloj del arranque. No empieza hasta que salen 3 cuadros parejos (el primero es igual a la pantalla de Android, así
 * que esperar no se nota) y nunca avanza más de 1/30 s por cuadro: si la app se atora al cargar debajo, la animación
 * se frena un instante en vez de brincar.
 */
@Composable
private fun rememberRelojParejo(): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var antes = withFrameNanos { it }
        val inicio = antes
        var parejos = 0
        while (parejos < 3 && antes - inicio < 700_000_000L) withFrameNanos { ahora ->
            parejos = if (ahora - antes < 24_000_000L) parejos + 1 else 0
            antes = ahora
        }
        while (true) withFrameNanos { ahora ->
            t.floatValue += min((ahora - antes) / 1e9f, 1f / 30f)
            antes = ahora
        }
    }
    return t
}
