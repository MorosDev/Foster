package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasDeInicio
import dev.moros.onix.theme.VINO_DE_FOSTER
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.lerp
import dev.moros.onix.theme.tarjeta
import dev.moros.onix.theme.tintasDeInicio
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * El Inicio del Tocadiscos: arriba el disco sobre su color y, encima, una hoja con todo lo demás. El tono sale de la portada de enfrente y se va cambiando con el dedo,
 * así que se lee al dibujar: al pasar de un disco a otro no se vuelve a armar ninguna sección.
 */
@Stable
internal class HojaDeInicio(private val oscuro: Boolean) {
    /** Las tintas de cada disco ya visto, por su clave. */
    val de = mutableStateMapOf<Any, State<TintasDeInicio>>()
    private val sin = tintasDeInicio(null, oscuro)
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

/** Detrás de la lista: el color del disco y la hoja, que sube con ella. [baja] = cuánto se ha bajado. */
@Composable
internal fun FondoDelTocadiscos(h: DeHoy, hoja: HojaDeInicio, baja: () -> Dp) {
    Cerca(h, 1) { i -> TintasDeUno(h, hoja, i) }
    Box(Modifier.fillMaxSize().drawBehind {
        val t = hoja.tintas()
        val abajo = hoja.tintas(mas = 1f).hojaAbajo
        drawRect(t.cabeza)
        dibujaHoja(hoja.alto - baja().toPx(), t.hoja, abajo)
    })
}

/** La hoja desde [y] hasta el final. Al llegar arriba se queda ahí: de lo que se baje después solo depende su color. */
internal fun DrawScope.dibujaHoja(y: Float, color: Color, abajo: Color) {
    val desde = y.coerceAtLeast(0f)
    val radio = ESQUINA_DE_HOJA.toPx().coerceAtMost(desde)
    drawRoundRect(
        Brush.verticalGradient(0f to color, 1f to abajo, startY = desde, endY = desde + size.height), topLeft = Offset(0f, desde),
        size = Size(size.width, size.height - desde + radio), cornerRadius = CornerRadius(radio),
    )
}

/** Anota las tintas de un disco. El Grimorio va en el vino de Foster. */
@Composable
private fun TintasDeUno(h: DeHoy, hoja: HojaDeInicio, i: Int) {
    val oscuro = Onix.inicio.oscuro
    val chica = rememberArtwork(h.cancion(i)?.uri, 48.dp)
    val de by produceState<Color?>(null, chica, h.esGrimorio(i)) {
        value = if (h.esGrimorio(i)) VINO_DE_FOSTER else chica?.let { withContext(Dispatchers.Default) { colorDominante(it) } }
    }
    // El Grimorio desde el primer cuadro: es lo que se ve al abrir la app.
    val color = animateColorAsState(if (h.esGrimorio(i)) VINO_DE_FOSTER else de ?: VINO_DE_FOSTER, tween(500), label = "tinta")
    val tintas = remember(oscuro) { derivedStateOf { tintasDeInicio(color.value, oscuro) } }
    SideEffect { hoja.de[h.clave(i)] = tintas }
}
