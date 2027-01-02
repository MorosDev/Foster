package dev.moros.onix.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasDeInicio
import dev.moros.onix.theme.VINO_DE_FOSTER
import dev.moros.onix.theme.colorVivo
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.lerp
import dev.moros.onix.theme.tarjeta
import dev.moros.onix.theme.tintasDeInicio
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Los Inicios con hoja: arriba lo de hoy sobre su color y, encima, una hoja con todo lo demás. El tono sale de la portada de enfrente y se va cambiando con el dedo,
 * así que se lee al dibujar: al pasar de una a otra no se vuelve a armar ninguna sección. [viva] = el color de arriba va encendido, [esquina] = qué tan redonda es la
 * hoja y [entera] = no hay color arriba: la hoja es toda la pantalla.
 */
@Stable
internal class HojaDeInicio(private val oscuro: Boolean, val viva: Boolean = false, val esquina: Dp = ESQUINA_DE_HOJA, val entera: Boolean = false) {
    /** Las tintas de cada portada ya vista, por su clave. */
    val de = mutableStateMapOf<Any, State<TintasDeInicio>>()
    private val sin = tintasDeInicio(null, oscuro, viva)
    /** El papel sobre el que se ve la luz de las portadas en un tema claro. No cambia con ellas: si no, cada una se volvería a hacer mientras se desliza. */
    val papel = tintasDeInicio(null, oscuro).cabeza
    /** Lo que mide la cabeza, en puntos: donde empieza la hoja con la lista hasta arriba. */
    var alto by mutableFloatStateOf(0f)
    var cual by mutableStateOf<DeHoy?>(null)
    var lista by mutableStateOf<LazyListState?>(null)

    /** Cuántas secciones se han bajado. Va por pasos y con tope: si no, lo pintado se volvería a dibujar con cada punto que se mueve la lista. */
    private val bajadas by derivedStateOf {
        val primera = lista?.layoutInfo?.visibleItemsInfo?.firstOrNull() ?: return@derivedStateOf 0f
        val van = primera.index - primera.offset / primera.size.coerceAtLeast(1).toFloat()
        (van.coerceIn(0f, SIN_COLOR_DE_PORTADA) * PASOS).roundToInt() / PASOS
    }

    /** Lo que ya se bajó, en puntos, mientras todavía se vea la cabeza. */
    fun baja(): Float = lista?.let { if (it.firstVisibleItemIndex > 0) alto else it.firstVisibleItemScrollOffset.toFloat() } ?: 0f

    /** Las de donde va la lista; con [mas], las de esas secciones más abajo. */
    fun tintas(mas: Float = 0f): TintasDeInicio = lerp(deLosDiscos(), sin, sePierde(bajadas + mas))

    private fun deLosDiscos(): TintasDeInicio {
        val h = cual ?: return sin
        val en = h.estado.currentPage
        val f = h.estado.currentPageOffsetFraction
        val a = de[h.clave(en)]?.value ?: sin
        if (f == 0f) return a
        val vecina = if (f < 0f) en - 1 else en + 1
        return lerp(a, if (vecina in 0 until h.total) de[h.clave(vecina)]?.value ?: a else a, abs(f))
    }
}

/** Qué tanto se perdió el color de la portada tras bajar [secciones] (0 a 1): arriba manda ella y, poco a poco, queda el vino de Foster. */
internal fun sePierde(secciones: Float): Float {
    val x = (secciones / SIN_COLOR_DE_PORTADA).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private const val SIN_COLOR_DE_PORTADA = 6.5f
private const val PASOS = 24f

/** La hoja que se está viendo en las pestañas (null = ninguna): detrás de la barra de abajo la lista se apaga con su color. */
internal object HojaALaVista {
    var hoja by mutableStateOf<HojaDeInicio?>(null)
        private set

    @Composable
    fun Es(esta: HojaDeInicio) = DisposableEffect(esta) {
        hoja = esta
        // Al cambiar de pestaña la que entra se anota antes de que salga esta.
        onDispose { if (hoja === esta) hoja = null }
    }
}

/** null = esta cara del Inicio no lleva hoja: sus piezas usan los colores del tema. */
internal val LocalHojaDeInicio = staticCompositionLocalOf<HojaDeInicio?> { null }

/** Una tinta de la hoja o, donde no hay hoja, [sin]. Es para leerla al dibujar. */
@Composable
internal fun tintaDe(sin: Color, cual: (TintasDeInicio) -> Color): () -> Color {
    val hoja = LocalHojaDeInicio.current ?: return { sin }
    return { cual(hoja.tintas()) }
}

internal fun Modifier.pintada(forma: Shape, color: () -> Color): Modifier = clip(forma).drawBehind { drawRect(color()) }

/** Una tarjeta del Inicio: con el tono de la hoja o, donde no la hay, la del tema. */
@Composable
internal fun Modifier.tarjetaDeInicio(forma: Shape): Modifier =
    if (LocalHojaDeInicio.current == null) tarjeta(forma) else pintada(forma, tintaDe(Color.Unspecified) { it.tarjeta })

internal val ESQUINA_DE_HOJA = 24.dp

/** Detrás de la lista: el color de la portada y la hoja, que sube con ella. [baja] = cuánto se ha bajado. */
@Composable
internal fun FondoConHoja(h: DeHoy, hoja: HojaDeInicio, baja: () -> Dp) {
    Cerca(h, 1) { i -> TintasDeUna(h, hoja, i) }
    Box(Modifier.fillMaxSize()) {
        // Los de escenario las llevan en su cabeza.
        if (!hoja.entera && !hoja.viva) PortadasDetras(h, hoja, Modifier.fillMaxWidth().layout { medible, limites ->
            // Un poco más abajo que la orilla de la hoja: se ve en sus esquinas.
            val alto = (hoja.alto + hoja.esquina.toPx()).roundToInt()
            val p = medible.measure(limites.copy(minHeight = alto, maxHeight = alto))
            layout(p.width, 0) { p.placeWithLayer(0, 0) { val va = baja().toPx(); translationY = -va; alpha = if (va >= hoja.alto) 0f else 1f } }
        })
        Box(Modifier.fillMaxSize().drawBehind {
            val t = hoja.tintas()
            if (hoja.viva) drawRect(t.cabeza)
            dibujaHoja(if (hoja.entera) 0f else hoja.alto - baja().toPx(), t.hoja, hoja.tintas(mas = 1f).hojaAbajo, hoja.esquina)
        })
    }
}

/** Detrás de lo de hoy: la portada de enfrente desenfocada, como en Explorar. Mientras llega, el color de la hoja. */
@Composable
internal fun PortadasDetras(h: DeHoy, hoja: HojaDeInicio, modifier: Modifier) {
    Box(modifier.drawBehind { drawRect(hoja.tintas().cabeza) }) { Cerca(h, 1) { i -> PortadaDetras(h, hoja, i, Modifier.matchParentSize()) } }
}

/** La de una de las de hoy. Al pasar de una a otra la que entra se pinta encima de la que se va, que sigue entera: nunca se ve lo de abajo. La del Grimorio es la foto de su artista. */
@Composable
private fun PortadaDetras(h: DeHoy, hoja: HojaDeInicio, i: Int, modifier: Modifier) {
    val portada = if (h.esGrimorio(i)) h.grimorio?.foto?.let { rememberImagenRemota(it) } else rememberArtwork(h.cancion(i)?.uri, 160.dp)
    val fondo = rememberFondoDeCartas(portada, Onix.inicio.oscuro, hoja.papel)
    val llega by animateFloatAsState(if (fondo != null) 1f else 0f, tween(400), label = "detrás")
    Box(modifier.drawBehind {
        val d = h.lugar(i)
        if (fondo != null && abs(d) < 1f) cubre(fondo, 0f, (if (d <= 0f) 1f else 1f - d) * llega)
    })
}

/** La hoja desde [y] hasta el final. Al llegar arriba se queda ahí: de lo que se baje después solo depende su color. */
internal fun DrawScope.dibujaHoja(y: Float, color: Color, abajo: Color, esquina: Dp = ESQUINA_DE_HOJA) {
    val desde = y.coerceAtLeast(0f)
    val radio = esquina.toPx().coerceAtMost(desde)
    drawRoundRect(
        Brush.verticalGradient(0f to color, 1f to abajo, startY = desde, endY = desde + size.height), topLeft = Offset(0f, desde),
        size = Size(size.width, size.height - desde + radio), cornerRadius = CornerRadius(radio),
    )
}

/** Anota las tintas de una de las de hoy. */
@Composable
private fun TintasDeUna(h: DeHoy, hoja: HojaDeInicio, i: Int) {
    val oscuro = Onix.inicio.oscuro
    // El mismo de la portada desenfocada de atrás: con el que más ocupa, una portada verde con una ráfaga roja dejaba la hoja café.
    val color = rememberTono(h, i, vivo = true)
    val tintas = remember(oscuro, hoja, color) { derivedStateOf { tintasDeInicio(color.value, oscuro, hoja.viva) } }
    SideEffect { hoja.de[h.clave(i)] = tintas }
}

/** Los tonos ya sacados: al regresar al Inicio salen de una, sin volver a pasar por el vino. */
private val TONOS_VISTOS = LruCache<String, Color>(64)

/** De qué color es una de las de hoy ([vivo] = el más encendido de su portada; si no, el que más hay). El Grimorio va en el vino de Foster, y las demás mientras llega el suyo. */
@Composable
internal fun rememberTono(h: DeHoy, i: Int, vivo: Boolean): State<Color> {
    val uri = h.cancion(i)?.uri
    val grimorio = h.esGrimorio(i)
    val chica = rememberArtwork(uri, 48.dp)
    val clave = "$uri$vivo"
    val de by produceState(TONOS_VISTOS.get(clave), chica, clave) {
        val img = chica
        if (!grimorio && img != null) value = withContext(Dispatchers.Default) { if (vivo) colorVivo(img) else colorDominante(img) }?.also { TONOS_VISTOS.put(clave, it) }
    }
    // El Grimorio desde el primer cuadro: es lo que se ve al abrir la app.
    return animateColorAsState(if (grimorio) VINO_DE_FOSTER else de ?: VINO_DE_FOSTER, tween(500), label = "tinta")
}

/** [colorVivo] de una imagen. */
internal fun colorVivo(img: ImageBitmap): Color? = runCatching {
    val suave = img.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
    val px = IntArray(48 * 48)
    Bitmap.createScaledBitmap(suave, 48, 48, true).getPixels(px, 0, 48, 0, 0, 48, 48)
    colorVivo(px)
}.getOrNull()
