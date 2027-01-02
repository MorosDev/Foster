package dev.moros.onix.ui

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.EstiloReproductor
import dev.moros.onix.theme.FondoDePortada
import dev.moros.onix.theme.LuzClara
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.fondoDe
import dev.moros.onix.theme.luzClara
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** En cuántos puntos por lado se hace el fondo del reproductor y la luz de una pantalla clara: lo demás se lo come el desenfoque. */
private const val PUNTOS_FONDO_REPRO = 32
private const val PUNTOS_LUZ_CLARA = 16

/** Antes de Android 12 no hay desenfoque: los puntos ya van revueltos. */
private val SIN_DESENFOQUE = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S

/** El centro cuadrado de una portada en [n] × [n] puntos opacos. */
internal fun puntosDe(img: ImageBitmap, n: Int): IntArray {
    val original = img.asAndroidBitmap()
    var b = if (original.config == Bitmap.Config.HARDWARE) original.copy(Bitmap.Config.ARGB_8888, false) else original
    val lado = minOf(b.width, b.height)
    if (b.width != b.height) b = Bitmap.createBitmap(b, (b.width - lado) / 2, (b.height - lado) / 2, lado, lado)
    // De a mitades: achicarla de un jalón se salta puntos.
    while (b.width >= n * 4) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
    val px = IntArray(n * n)
    Bitmap.createScaledBitmap(b, n, n, true).getPixels(px, 0, n, 0, 0, n, n)
    for (i in px.indices) px[i] = px[i] or (0xFF shl 24)
    return px
}

private fun imagenDe(px: IntArray): ImageBitmap = kotlin.math.sqrt(px.size.toFloat()).toInt().let { n -> Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap() }

/** Un fondo del reproductor ya hecho imagen. */
internal class FondoListo(val de: FondoDePortada, val imagen: ImageBitmap)

/** Los últimos: la que suena, sus vecinas y lo que se ve en Ajustes piden los mismos. */
private val FONDOS = LruCache<String, FondoListo>(12)
private val LUCES = LruCache<String, ImageBitmap>(12)

private fun hazFondo(clave: String, img: ImageBitmap?, e: EstiloReproductor, velo: VeloPropio?): FondoListo = FONDOS.get(clave) ?: run {
    val n = PUNTOS_FONDO_REPRO
    // Sin portada, el mismo gris del hueco donde iría.
    val px = img?.let { puntosDe(it, n) } ?: IntArray(n * n) { SIN_PORTADA }
    if (velo != null || SIN_DESENFOQUE) difumina(px, n, n, 2)
    e.fondoDe(px, conVelo = velo == null, velo = velo?.en).let { FondoListo(it, imagenDe(it.puntos)) }.also { FONDOS.put(clave, it) }
}

private const val SIN_PORTADA = 0xFF262626.toInt()

/** El velo de un diseño que lo pinta aparte: el fondo se calcula contando con él, pero no lo trae. [en] = cuánto negro a cada altura. */
internal class VeloPropio(val nombre: String, val en: (Float) -> Float)

/** El fondo que le toca a una portada. Mientras llega el de otra canción se queda el que estaba, para que no parpadee. */
@Composable
internal fun rememberFondoDePortada(uri: Uri?, velo: VeloPropio? = null): FondoListo? = rememberFondoDePortada(rememberArtwork(uri, 48.dp), uri, velo)

@Composable
internal fun rememberFondoDePortada(chica: ImageBitmap?, uri: Uri?, velo: VeloPropio? = null): FondoListo? {
    val e = Onix.reproductor
    val clave = "$uri ${chica?.asAndroidBitmap()?.generationId} ${e.luzMinima} ${e.veloAbajo} ${velo?.nombre}"
    var fondo by remember { mutableStateOf(FONDOS.get(clave)) }
    LaunchedEffect(clave) {
        // Todavía no llega o no tiene: se espera tantito antes de darla por vacía.
        if (chica == null) delay(600)
        fondo = withContext(Dispatchers.Default) { runCatching { hazFondo(clave, chica, e, velo) }.getOrNull() } ?: fondo
    }
    return FONDOS.get(clave) ?: fondo
}

/** La portada como luz para una pantalla clara de este [papel], ya difuminada: estirarla no cuesta nada y queda lisa en cualquier Android. */
internal fun luzClaraDe(portada: ImageBitmap, nivel: LuzClara, papel: Color): ImageBitmap {
    val n = PUNTOS_LUZ_CLARA
    val chica = Bitmap.createBitmap(luzClara(puntosDe(portada, n), nivel, papel), n, n, Bitmap.Config.ARGB_8888)
    val lado = n * 4
    val px = IntArray(lado * lado)
    Bitmap.createScaledBitmap(chica, lado, lado, true).getPixels(px, 0, lado, 0, 0, lado, lado)
    difumina(px, lado, lado, 3)
    return imagenDe(px)
}

/** La portada borrosa del reproductor, con su velo y ya desenfocada: detrás de una lista que se mueve, un desenfoque en vivo costaría en cada cuadro. */
internal fun hondaDe(portada: ImageBitmap, e: EstiloReproductor): ImageBitmap {
    val n = PUNTOS_FONDO_REPRO
    val chica = Bitmap.createBitmap(e.fondoDe(puntosDe(portada, n), escogido = colorVivo(portada)).puntos, n, n, Bitmap.Config.ARGB_8888)
    val lado = n * 4
    val px = IntArray(lado * lado)
    Bitmap.createScaledBitmap(chica, lado, lado, true).getPixels(px, 0, lado, 0, 0, lado, lado)
    difumina(px, lado, lado, 7)
    return imagenDe(px)
}

/** Mientras llega la de otra canción se queda la que estaba. */
@Composable
private fun rememberLuzClara(portada: ImageBitmap?, nivel: LuzClara, papel: Color): ImageBitmap? =
    rememberBorrosa(portada, "$nivel $papel") { luzClaraDe(it, nivel, papel) }

/** La portada borrosa detrás de las cartas de Explorar: oscura como la del reproductor o, en un tema claro, como luz sobre [papel]. */
@Composable
internal fun rememberFondoDeCartas(portada: ImageBitmap?, oscuro: Boolean, papel: Color): ImageBitmap? {
    if (!oscuro) return rememberLuzClara(portada, LuzClara.PANTALLA, papel)
    val e = Onix.reproductor
    return rememberBorrosa(portada, "honda ${e.luzMinima} ${e.veloAbajo}") { hondaDe(it, e) }
}

@Composable
private fun rememberBorrosa(portada: ImageBitmap?, como: String, haz: (ImageBitmap) -> ImageBitmap): ImageBitmap? {
    val clave = portada?.let { "${it.asAndroidBitmap().generationId} $como" }
    var luz by remember { mutableStateOf(clave?.let(LUCES::get)) }
    LaunchedEffect(clave) {
        if (portada == null || clave == null) return@LaunchedEffect
        luz = LUCES.get(clave) ?: withContext(Dispatchers.Default) { runCatching { haz(portada) }.getOrNull()?.also { LUCES.put(clave, it) } } ?: luz
    }
    return clave?.let(LUCES::get) ?: luz
}

/**
 * El color de una portada detrás de lo de arriba de una pantalla clara: completo hasta [llena] (0..1 de su alto) y de ahí se deshace en el [papel].
 * [mas] = cuánto se sigue por debajo de lo que tiene encima.
 */
@Composable
internal fun LuzDeArriba(portada: ImageBitmap?, nivel: LuzClara, papel: Color, llena: Float, modifier: Modifier, mas: Dp = 0.dp) {
    val luz = rememberLuzClara(portada, nivel, papel)
    Box(modifier.layout { medible, limites ->
        val p = medible.measure(limites.copy(minHeight = limites.maxHeight + mas.roundToPx(), maxHeight = limites.maxHeight + mas.roundToPx()))
        layout(limites.maxWidth, limites.maxHeight) { p.place(0, 0) }
    }) {
        Crossfade(luz, animationSpec = tween(700), label = "luzClara") { img ->
            if (img != null) Image(img, null, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(llena to papel.copy(alpha = 0f), 1f to papel)) })
    }
}

/** El fondo que se está viendo detrás de la que suena; null fuera del reproductor o donde el fondo no sale de la portada. */
internal val LocalFondoRepro = compositionLocalOf<FondoDePortada?> { null }

/** La luz de atrás y la orilla de la portada que suena, que cambian suave con la canción. */
@Composable
internal fun rememberHalo(): State<Color> = animateColorAsState(LocalFondoRepro.current?.halo ?: Color.Transparent, tween(700), label = "halo")

@Composable
internal fun rememberOrilla(): State<Float> = animateFloatAsState(LocalFondoRepro.current?.orilla ?: 0f, tween(700), label = "orilla")

/**
 * Una luz suave detrás de una portada casi negra, para que se despegue del fondo. Se sale de su cuadro: va en una capa opaca (una con transparencia la
 * recortaría).
 */
internal fun Modifier.haloDePortada(color: () -> Color): Modifier = drawBehind {
    val luz = color()
    if (luz.alpha <= 0.01f) return@drawBehind
    val radio = size.minDimension * 0.92f
    drawCircle(Brush.radialGradient(0f to luz, 0.5f to luz.copy(alpha = luz.alpha * 0.82f), 0.74f to luz.copy(alpha = luz.alpha * 0.3f), 1f to luz.copy(alpha = 0f), center = center, radius = radio), radius = radio)
}

/** Y su orilla, apenas marcada. */
internal fun Modifier.orillaDePortada(radio: Dp, cuanto: () -> Float): Modifier = drawWithContent {
    drawContent()
    val k = cuanto()
    if (k <= 0.01f) return@drawWithContent
    val g = 1.dp.toPx()
    drawRoundRect(Color.White.copy(alpha = k), Offset(g / 2, g / 2), Size(size.width - g, size.height - g), CornerRadius(radio.toPx() - g / 2), style = Stroke(g))
}
