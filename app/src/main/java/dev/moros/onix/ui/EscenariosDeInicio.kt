package dev.moros.onix.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.FiguraDeHoy
import dev.moros.onix.data.FigurasDeHoy
import dev.moros.onix.data.LoDeFigura
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.grimorio.Grabado
import dev.moros.onix.theme.LetraFoster
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasDeInicio
import dev.moros.onix.theme.TintasDeNicho
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tintasDeInicio
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Los Inicios con escenario: Rendijas, Al frente, El grupo, Se asoma y Mazo. Arriba manda la portada de enfrente, con su color encendido, y lo demás va en la hoja
 * (HojaDeInicio.kt). Todos leen de DeHoy en qué lugar va cada una; las cuentas están en CuentasDeEscenarios.kt.
 */

internal val ESQUINA_GRANDE = 28.dp

/** Lo que miden el logo y la hora en la pantalla de 360 con que se hicieron las cuentas: lo demás se cuenta desde ahí. */
private const val CABECERA = 80f

/** Cuánto se estira todo. En una pantalla acostada manda lo alto: si no, la cabeza no cabría. */
private fun medida(p: PantallaInicio): Float = minOf(p.k, (p.alto.value / 640f).coerceIn(0.8f, 1.25f))

/** Un título crece con la pantalla, pero menos que las fotos. */
private fun Float.deTitulo(sp: Int): Int = (sp * coerceIn(1f, 1.15f)).roundToInt()

private val ENTRA = CubicBezierEasing(0.2f, 0.75f, 0.2f, 1f)
private val RESORTE = spring<Float>(dampingRatio = 0.92f, stiffness = 170f)

/** Al soltar: hasta [varias] de un jalón, con un resorte que se asienta sin rebotar. */
@Composable
private fun frena(h: DeHoy, varias: Int = 1): TargetedFlingBehavior =
    PagerDefaults.flingBehavior(h.estado, PagerSnapDistance.atMost(varias), snapAnimationSpec = RESORTE, snapPositionalThreshold = if (varias > 1) 0.5f else 0.3f)

/** Lo que recorre el dedo para pasar a la siguiente cuando van de una en una: con menos, un jalón de lado a lado de la pantalla se saltaría una. */
private fun deUnaEnUna(p: PantallaInicio) = min(p.ancho.value, 400f).dp

/** Recorre hasta [va] pasando por todas las de en medio: el recorrido de siempre se salta las lejanas y aquí se ven todas. */
internal suspend fun PagerState.recorreHasta(va: Int) {
    val paso = layoutInfo.pageSize + layoutInfo.pageSpacing
    animateScrollBy((va - currentPage - currentPageOffsetFraction) * paso, RESORTE)
    scrollToPage(va)
}

// ── Lo que comparten ──

/**
 * La cabeza completa: su fondo ([pinta], y las portadas borrosas con la fuerza [borrosa]), el logo y, debajo, lo de cada una en un lugar de [alto]. Pasa [tapa] por
 * detrás de la hoja y ahí mismo dibuja su orilla: lo de arriba se ve en las esquinas redondas.
 */
@Composable
private fun Escenario(
    h: DeHoy, perfil: Perfil, alto: Dp, borrosa: Float = 0f, tapa: Dp = ESQUINA_GRANDE, pinta: DrawScope.(TintasDeInicio) -> Unit = {}, contenido: @Composable BoxScope.() -> Unit,
) {
    val hoja = LocalHojaDeInicio.current ?: return
    val p = h.pantalla
    Box(
        Modifier.fillMaxWidth().onSizeChanged { hoja.alto = it.height.toFloat() }.layout { m, c ->
            val pieza = m.measure(c)
            layout(pieza.width, pieza.height - tapa.roundToPx()) { pieza.place(0, 0) }
        }.clipToBounds(),
    ) {
        Box(Modifier.matchParentSize().drawBehind { pinta(hoja.tintas()) }) { if (borrosa > 0f) Cerca(h, 1) { i -> Borrosa(h, i, borrosa) } }
        Column {
            Arriba(perfil, p)
            Box(Modifier.fillMaxWidth().height(alto), content = contenido)
        }
        if (!hoja.entera) Box(Modifier.matchParentSize().drawBehind {
            val desde = size.height - tapa.toPx()
            val y = (desde - hoja.baja()).coerceAtLeast(0f)
            val radio = tapa.toPx().coerceAtMost(y)
            // El mismo degradado que la hoja de atrás, para que no se note dónde empieza cada una.
            drawRoundRect(
                Brush.verticalGradient(0f to hoja.tintas().hoja, 1f to hoja.tintas(mas = 1f).hojaAbajo, startY = desde, endY = desde + p.alto.toPx()),
                topLeft = Offset(0f, desde), size = Size(size.width, tapa.toPx() + radio), cornerRadius = CornerRadius(radio),
            )
        })
    }
}

/** La portada vuelta manchas detrás de todo. Al pasar de una a otra la suma de las dos tapa siempre lo mismo: el fondo no parpadea. */
@Composable
private fun BoxScope.Borrosa(h: DeHoy, i: Int, fuerza: Float) {
    if (h.esGrimorio(i)) return
    val img = rememberDifusa(h.cancion(i)?.uri, 3)
    val llega by animateFloatAsState(if (img != null) 1f else 0f, tween(400), label = "borrosa")
    val oscuro = Onix.inicio.oscuro
    val cuanta = remember(img, oscuro, fuerza) { if (img != null) fuerza * fuerzaDeBorrosa(luminanciaMedia(img), oscuro) else fuerza }
    Box(Modifier.matchParentSize().drawBehind {
        val d = h.lugar(i)
        if (img == null || abs(d) >= 1f) return@drawBehind
        val alfa = if (d <= 0f) cuanta * (1f + d) / (1f + cuanta * d) else cuanta * (1f - d)
        cubre(img, 24.dp.toPx(), alfa * llega)
    })
}

/** Una imagen que tapa todo y se sale [holgura] por cada lado. */
private fun DrawScope.cubre(img: ImageBitmap, holgura: Float, alfa: Float) {
    val k = maxOf((size.width + 2 * holgura) / img.width, (size.height + 2 * holgura) / img.height)
    val w = (img.width * k).roundToInt()
    val a = (img.height * k).roundToInt()
    drawImage(img, dstOffset = IntOffset(((size.width - w) / 2).roundToInt(), ((size.height - a) / 2).roundToInt()), dstSize = IntSize(w, a), alpha = alfa, filterQuality = FilterQuality.High)
}

/** Lo escrito de la de enfrente: al cambiar entra el nuevo desde un poco más abajo. Al llegar a la pantalla ya está ahí. */
@Composable
private fun DeEnfrente(h: DeHoy, modifier: Modifier = Modifier, donde: Alignment = Alignment.CenterStart, contenido: @Composable (Int) -> Unit) {
    val en = h.enfrente()
    val clave = h.clave(en)
    val primera = remember { arrayOf<Any?>(clave) }
    Box(modifier, contentAlignment = donde) {
        if (h.total > 0) key(clave) {
            val entra = remember { Animatable(if (primera[0] == clave) 1f else 0f) }
            LaunchedEffect(Unit) { primera[0] = null; entra.animateTo(1f, tween(400, easing = ENTRA)) }
            Box(Modifier.graphicsLayer { alpha = entra.value; translationY = (1f - entra.value) * 8.dp.toPx() }) { contenido(en) }
        }
    }
}

/** Cómo mide una letra: lo ancho de un renglón por cada dp de alto y cuántos dp son, en este celular, los tamaños de la app. */
private class Regla(val letra: (Int) -> Float, val mide: (String) -> Float)

@Composable
private fun rememberRegla(familia: FontFamily, peso: FontWeight, junta: Float): Regla {
    val o = Onix.current
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(familia, peso, o.text(100), densidad) {
        val estilo = with(densidad) { TextStyle(fontFamily = familia, fontWeight = peso, fontSize = 100.dp.toSp(), letterSpacing = junta.em) }
        val escala = if (familia === o.titleFont) LetraFoster.escalaDe(familia) else 1f
        Regla({ sp -> with(densidad) { (o.text(sp).value * escala).sp.toDp().value } }) { t -> with(densidad) { medidor.measure(t, estilo, softWrap = false, maxLines = 1).size.width.toDp().value } / 100f }
    }
}

private const val JUNTA_DE_TITULO = -0.025f

/** El título repartido parejo en los renglones que haga falta; el que ni así cabe se corta. */
@Composable
private fun rememberTitulo(texto: String, ancho: Dp, pasos: List<PasoDeTitulo>): Cartel? {
    val regla = rememberRegla(Onix.current.titleFont, FontWeight.Bold, JUNTA_DE_TITULO)
    return remember(texto, ancho, pasos, regla) { tituloEn(texto, ancho.value, pasos, regla.letra, regla.mide) }
}

@Composable
private fun TituloDeEscenario(texto: String, cartel: Cartel?, pasos: List<PasoDeTitulo>, color: Color, alto: Float = 1.05f) {
    OnixText(
        cartel?.renglones?.joinToString("\n") ?: texto, size = Onix.current.text(cartel?.tamano?.toInt() ?: pasos.last().chico), color = color, weight = FontWeight.Bold,
        letterSpacing = JUNTA_DE_TITULO.em, maxLines = pasos.last().renglones, align = TextAlign.Start, numerosFijos = false, alto = alto.em, title = true,
    )
}

/** Lo alto de un renglón de título: cada letra que se puede escoger va a su propia escala. */
@Composable
private fun deTitulo(sp: Int): Dp = renglones(sp) * LetraFoster.escalaDe(Onix.current.titleFont) * 1.05f

/** Lo que va debajo de un título. Ocupa su renglón completo: un texto solo se mediría sin su aire de arriba y abajo. */
@Composable
private fun Debajo(texto: String, sp: Int, color: Color, maxLines: Int = 1, peso: FontWeight = FontWeight.Normal) {
    if (texto.isNotBlank()) Box(Modifier.heightIn(min = renglones(sp) * RENGLON), contentAlignment = Alignment.CenterStart) {
        OnixText(texto, size = Onix.current.text(sp), color = color, weight = peso, maxLines = maxLines, align = TextAlign.Start, numerosFijos = false, alto = RENGLON.em)
    }
}

private const val RENGLON = 1.35f

/** El play de una de las de hoy. El ícono toma el color de la hoja ([icono]) y se lee al dibujar. */
@Composable
private fun PlayDeHoy(h: DeHoy, i: Int, lado: Dp, modifier: Modifier = Modifier, fondo: Color = Onix.inicio.texto, icono: () -> Color) {
    if (h.total == 0) return
    val abre = !h.suenaAlTocar(i)
    val pintor = rememberVectorPainter(if (abre) IconosAjustes.grimorio else if (h.suena(i)) IconosRepro.pausa else IconosRepro.play)
    val dice = if (abre) "Abrir el Grimorio" else if (h.suena(i)) "Pausar" else "Escuchar"
    Box(modifier.size(lado).clip(CircleShape).background(fondo).tocableHundido({ h.sonar(i) }, 0.9f).semantics { contentDescription = dice; role = Role.Button }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(lado * 0.43f).drawBehind { with(pintor) { draw(size, colorFilter = ColorFilter.tint(icono())) } })
    }
}

/** El del ícono del play: la hoja un poco más oscura o, en un tema claro, blanco. */
@Composable
private fun rememberIcono(): () -> Color {
    val hoja = LocalHojaDeInicio.current
    val oscuro = Onix.inicio.oscuro
    return remember(hoja, oscuro) { { if (oscuro && hoja != null) lerp(hoja.tintas().hoja, Color.Black, 0.2f) else Color.White } }
}

/** El Grimorio entre las fotos: el grabado de su artista en un nicho. [sombra] = qué tan a oscuras está. */
@Composable
private fun Nicho(h: DeHoy, radio: Dp, modifier: Modifier, sombra: () -> Float = { 0f }) {
    val forma = RoundedCornerShape(topStart = radio, topEnd = radio)
    Box(modifier.clip(forma).drawWithContent { drawContent(); drawRect(Color.Black, alpha = sombra()) }.background(TintasDeNicho.fondo).border(1.dp, Color.White.copy(alpha = 0.19f), forma)) {
        Grabado(h.grabado, TintasDeNicho.linea, null, Modifier.fillMaxSize(), alto = -1f)
    }
}

/** La portada completa, para la que no trae a nadie o su recorte no quedó limpio. */
@Composable
private fun Cuadro(song: Song?, lado: Dp, esquina: Dp, modifier: Modifier, filtro: (DrawScope.() -> ColorFilter?)? = null) {
    val forma = RoundedCornerShape(esquina)
    val img = rememberArtwork(song?.uri, 240.dp)
    val llega by animateFloatAsState(if (img != null) 1f else 0f, tween(220), label = "cuadro")
    // Sin portada tapa igual: por algo transparente se vería su propia sombra.
    val sin = tintaDe(Onix.inicio.fondo) { it.tarjeta }
    Box(
        modifier.size(lado).shadow(16.dp, forma, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.7f)).clip(forma)
            .drawBehind { drawRect(sin()); if (img != null) llena(img, llega, filtro?.invoke(this)) },
    )
}

/** Una imagen recortada para llenar su lugar. */
private fun DrawScope.llena(img: ImageBitmap, alfa: Float = 1f, filtro: ColorFilter? = null) {
    val forma = size.width / size.height
    val w = minOf(img.width, (img.height * forma).roundToInt())
    val a = minOf(img.height, (img.width / forma).roundToInt())
    drawImage(img, IntOffset((img.width - w) / 2, (img.height - a) / 2), IntSize(w, a), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alfa, colorFilter = filtro)
}

/** Lo de la figura de una de hoy; null = todavía no se busca. [suelta] = sin la orilla que cortó la foto. Mientras se hace una nueva va su portada. */
@Composable
private fun rememberFigura(song: Song?, suelta: Boolean): LoDeFigura? {
    if (song == null) return LoDeFigura(null)
    val context = LocalContext.current
    val vez = FigurasDeHoy.version
    val ya = remember(song.uri, suelta, vez) { FigurasDeHoy.enMemoria(song.uri, suelta) }
    val hallada by produceState(ya, song.uri, suelta, vez) { value = ya ?: FigurasDeHoy.buscar(context, song, suelta) ?: LoDeFigura(null) }
    return ya ?: hallada
}

/** Va pidiendo las figuras que falten, primero la de enfrente y las que siguen. Espera a que el Inicio ya esté quieto: lo primero es que abra. */
@Composable
private fun PreparaFiguras(h: DeHoy, suelta: Boolean) {
    val context = LocalContext.current
    val muestra = LocalEnMuestra.current
    LaunchedEffect(h.las, suelta) {
        if (h.las.isEmpty()) return@LaunchedEffect
        if (muestra) {
            // Una muestra se queda en la primera que ya tenga su figura: con una portada completa no se entendería de qué va.
            val i = h.las.indexOfFirst { FigurasDeHoy.buscar(context, it.cancion, suelta)?.figura != null }
            if (i >= 0) h.estado.scrollToPage(i + h.extra)
            return@LaunchedEffect
        }
        delay(1_500)
        val en = (h.estado.currentPage - h.extra).coerceIn(0, h.las.lastIndex)
        FigurasDeHoy.preparar(context, h.las.drop(en).map { it.cancion } + h.las.take(en).map { it.cancion }, suelta)
    }
}

/** Una figura en su lugar, con la portada completa mientras no la haya. Al llegar entra encima, sin brincar. */
@Composable
private fun FiguraOPortada(song: Song?, suelta: Boolean, figura: @Composable (FiguraDeHoy) -> Unit, portada: @Composable () -> Unit) {
    val lo = rememberFigura(song, suelta) ?: return
    Crossfade(lo.figura, animationSpec = tween(420), label = "figura") { f -> if (f != null) figura(f) else portada() }
}

/** Las tintas de una de hoy, sin importar cuál está enfrente. */
private class TintasDeCarta(val noche: TintasDeInicio, val dia: TintasDeInicio)

@Composable
private fun rememberTintasDeCarta(h: DeHoy, i: Int): () -> TintasDeCarta {
    val color = rememberTono(h, i, vivo = true)
    val las = remember(color) { derivedStateOf { TintasDeCarta(tintasDeInicio(color.value, true, viva = true), tintasDeInicio(color.value, false, viva = true)) } }
    return remember(las) { { las.value } }
}

private fun DeHoy.nombre(i: Int) = if (esGrimorio(i)) titulo(i) else tituloDeCartel(titulo(i))

// ── Rendijas ──

private val HUECO_DE_TIRAS = 4.dp

/** Las de hoy como una persiana. Todas se ven desde el principio: la que se toca se abre y las demás se cierran al mismo tiempo. */
@Composable
internal fun CabezaRendijas(h: DeHoy, perfil: Perfil) {
    val o = Onix.current
    val e = Onix.inicio
    val p = h.pantalla
    val k = medida(p)
    val alto = 232.dp * k
    val pasos = remember(k) { listOf(PasoDeTitulo(1, k.deTitulo(25), 19), PasoDeTitulo(2, 19, 17)) }
    val escrito = max(max(deTitulo(k.deTitulo(25)) + (renglones(15) + renglones(13)) * RENGLON, deTitulo(19) * 2 + renglones(15) * RENGLON) + 2.dp, 56.dp)
    val oscuro = e.oscuro
    val cuantas = if (h.esperando) LUGARES.coerceAtLeast(h.total) else h.total
    val densidad = LocalDensity.current
    val persiana = remember(cuantas, p, densidad) { with(densidad) { Persiana(cuantas.coerceAtLeast(1), (p.ancho - 32.dp).toPx(), HUECO_DE_TIRAS.toPx()) } }
    // Con pocas, la abierta es más ancha que alta.
    val lado = with(densidad) { max(alto, persiana.en(0f).w[0].toDp()) }
    val icono = rememberIcono()
    Escenario(h, perfil, 8.dp * k + alto + 16.dp + escrito + 16.dp + ESQUINA_GRANDE, pinta = { t ->
        if (oscuro) drawRect(Brush.verticalGradient(0f to t.cabeza, 1f to lerp(Color.Black, t.cabeza, 0.72f))) else drawRect(t.cabeza)
    }) {
        Gestos(h, 150.dp * k, Modifier.fillMaxSize(), frena(h, LUGARES)) { x, y ->
            if (y > 8.dp * k + alto) 0 else with(densidad) { persiana.en(h.enPersiana()).cual((x - 16.dp).toPx()) }.coerceAtMost(h.total - 1) - h.estado.currentPage
        }
        Box(Modifier.padding(start = 16.dp, top = 8.dp * k).height(alto).fillMaxWidth()) {
            for (i in 0 until cuantas) key(if (i < h.total) h.clave(i) else -i) { Rendija(h, i, persiana, lado, alto) }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp * k + alto + 16.dp).heightIn(min = escrito),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            DeEnfrente(h, Modifier.weight(1f)) { i ->
                val cartel = rememberTitulo(h.nombre(i), p.ancho - 104.dp, pasos)
                Column {
                    TituloDeEscenario(h.nombre(i), cartel, pasos, e.texto)
                    Spacer(Modifier.height(2.dp))
                    Debajo(h.linea(i), 15, e.texto)
                    // Un título de dos renglones ya ocupa el lugar del porqué: así la hoja no brinca.
                    if (cartel?.renglones?.size == 1) Debajo(h.porque(i), 13, e.tenue)
                }
            }
            PlayDeHoy(h, h.enfrente(), 56.dp, icono = icono)
        }
    }
}

/** Qué lugar va enfrente, con decimales mientras se mueve. */
private fun DeHoy.enPersiana(): Float = estado.currentPage + estado.currentPageOffsetFraction

/** Una tira: la portada siempre mide lo mismo y lo que cambia es cuánto se deja ver. */
@Composable
private fun Rendija(h: DeHoy, i: Int, persiana: Persiana, lado: Dp, alto: Dp) {
    val e = Onix.inicio
    val vacia = i >= h.total
    val song = if (vacia) null else h.cancion(i)
    val abierta = rememberCentro(song?.uri)
    val asomo = if (h.esGrimorio(i)) rememberAsomo("grimorio${h.titulo(i)}", h.grabado, grabado = true) else rememberAsomo(song?.uri.toString(), rememberArtwork(song?.uri, 160.dp))
    val tintas = if (vacia) null else rememberTintasDeCarta(h, i)
    val fondo = if (vacia) e.tarjeta else if (h.esGrimorio(i)) TintasDeNicho.fondo else e.linea
    Box(
        Modifier.size(lado, alto).graphicsLayer {
            val f = persiana.en(h.enPersiana())
            val w = f.w[i]
            val abre = (1f - abs(i - h.enPersiana())).coerceIn(0f, 1f)
            val medio = asomo().centro + (abierta() - asomo().centro) * abre
            val x = (medio * size.width - w / 2f).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
            translationX = f.x[i] - x
            shape = Tira(x, w, min(16.dp.toPx(), w / 2f))
            clip = true
        }.background(fondo).drawWithContent {
            drawContent()
            val d = abs(i - h.enPersiana())
            // Una portada casi negra se vería como un hueco entre las demás: cerrada, se le da luz de su propio color.
            val falta = asomo().oscura * d.coerceAtMost(1f)
            if (falta > 0f && tintas != null) drawRect(tintas().noche.cabeza, alpha = falta, blendMode = BlendMode.Screen)
            val sombra = 1f - (1f - 0.16f * d).coerceAtLeast(0.62f)
            if (sombra > 0f) drawRect(Color.Black, alpha = sombra)
        },
    ) {
        if (vacia) return@Box
        if (h.esGrimorio(i)) Grabado(h.grabado, TintasDeNicho.linea, null, Modifier.fillMaxSize(), alto = -1f)
        else ImagenSuave(rememberArtwork(song?.uri, 280.dp), Modifier.fillMaxSize())
    }
}

/** Lo que se ve de una portada: de [x] a lo que mida, con sus esquinas. */
private data class Tira(val x: Float, val w: Float, val radio: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(RoundRect(x, 0f, x + w, size.height, CornerRadius(radio)))
}

private val EN_MEDIO = Asomo(0.5f, 0f)
private val ASOMOS = LruCache<String, Asomo>(64)

/** Qué columna de su portada enseña cerrada: la cara o, si no hay, la que tiene más color. De un [grabado], la que tiene más líneas. */
@Composable
private fun rememberAsomo(clave: String, img: ImageBitmap?, grabado: Boolean = false): () -> Asomo {
    val hallado by produceState(ASOMOS.get(clave) ?: EN_MEDIO, clave, img) {
        value = ASOMOS.get(clave) ?: EN_MEDIO
        if (img != null && ASOMOS.get(clave) == null) withContext(Dispatchers.Default) { asomoDe(img.asAndroidBitmap(), grabado) }?.let { ASOMOS.put(clave, it); value = it }
    }
    // Poco a poco: las tiras ya se están viendo cuando se halla.
    val centro = animateFloatAsState(hallado.centro, tween(420, easing = ASENTAR), label = "asomo")
    val oscura = animateFloatAsState(hallado.oscura, tween(420), label = "oscura")
    return remember(centro, oscura) { { Asomo(centro.value, oscura.value) } }
}

private fun asomoDe(img: Bitmap, grabado: Boolean): Asomo? = runCatching {
    val suave = if (img.config == Bitmap.Config.HARDWARE) img.copy(Bitmap.Config.ARGB_8888, false) else img
    val n = 48
    val px = IntArray(n * n)
    Bitmap.createScaledBitmap(suave, n, n, true).getPixels(px, 0, n, 0, 0, n, n)
    if (!grabado) return@runCatching asomoDe(px, n, caraEn(suave))
    // Un grabado es puro trazo sobre nada: lo que cuenta es qué tan lleno está. Ya va claro sobre su nicho: no necesita luz.
    for (i in px.indices) px[i] = (px[i] ushr 24) * 0x010101
    Asomo(asomoDe(px, n, null).centro, 0f)
}.getOrNull()

// ── Al frente ──

/** Quien canta, parado delante de un título que llena la pantalla. */
@Composable
internal fun CabezaFrente(h: DeHoy, perfil: Perfil) {
    val o = Onix.current
    val e = Onix.inicio
    val p = h.pantalla
    val k = medida(p)
    val escrito = max((renglones(18) + renglones(13)) * RENGLON, 56.dp)
    val alto = (472.dp - CABECERA.dp) * k + (escrito - 56.dp)
    val icono = rememberIcono()
    val hoja = LocalHojaDeInicio.current
    PreparaFiguras(h, suelta = p.ancho > MUY_ANCHA)
    Escenario(h, perfil, alto, borrosa = 0.285f, pinta = { drawRect(it.cabeza) }) {
        Cerca(h, 1) { i -> UnoAlFrente(h, i, k) }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(176.dp * k + (escrito - 56.dp)).drawBehind {
            val v = hoja?.tintas()?.cabeza ?: return@drawBehind
            drawRect(Brush.verticalGradient(0f to v.copy(alpha = 0f), 0.44f to v.copy(alpha = 0.82f), 1f to v))
        })
        Gestos(h, deUnaEnUna(p), Modifier.fillMaxSize(), frena(h))
        Row(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp).padding(bottom = 64.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom,
        ) {
            DeEnfrente(h, Modifier.weight(1f)) { i ->
                Column {
                    Debajo(h.linea(i), 18, e.texto, peso = FontWeight.SemiBold)
                    Debajo(h.porque(i), 13, e.tenue)
                }
            }
            PlayDeHoy(h, h.enfrente(), 56.dp, icono = icono)
        }
        if (h.total > 1) PuntosDeEscenario(h, Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp))
    }
}

/** De aquí en adelante la orilla cortada de una foto ya no queda en la de la pantalla: va desvanecida y en medio. */
private val MUY_ANCHA = 560.dp

/** Dónde empieza el título, desde debajo del logo. */
private const val TITULO_AL_FRENTE = 84f - CABECERA
private const val RENGLON_DE_CARTEL = 0.88f

@Composable
private fun UnoAlFrente(h: DeHoy, i: Int, k: Float) {
    val tinta = Onix.inicio.texto
    val ancho = h.pantalla.ancho
    val anchoPuntos = ancho.value / k
    val titulo = rememberCartel(h.nombre(i), min(ancho.value - 30f, 480f).dp, 92.dp * k)
    val renglon = titulo.tamano / k * RENGLON_DE_CARTEL
    val bajo = TITULO_AL_FRENTE + renglon * titulo.renglones.size
    val dos = titulo.renglones.size > 1
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val d = h.lugar(i)
            translationX = d * 250.dp.toPx() * k
            alpha = (1f - abs(d) * 1.5f).coerceIn(0f, 1f)
        }.drawBehind {
            titulo.renglones.forEachIndexed { n, r ->
                val y = (TITULO_AL_FRENTE * k).dp.toPx() + ((n + 0.5f) * titulo.tamano * RENGLON_DE_CARTEL).dp.toPx() - r.size.height / 2f
                drawText(r, tinta, Offset((size.width - r.size.width) / 2f, y))
            }
        })
        Box(Modifier.fillMaxSize().graphicsLayer {
            val d = h.lugar(i)
            if (abs(d) >= 1f) alpha = 0f
            translationX = d * maxOf(380.dp.toPx() * k, size.width)
            translationY = abs(d) * 32.dp.toPx() * k
        }) {
            if (h.esGrimorio(i)) Nicho(h, 96.dp * k, Modifier.offset((ancho - 248.dp * k) / 2, ((bajo - renglon * 0.36f) * k).dp).size(248.dp * k, 300.dp * k))
            else FiguraOPortada(h.cancion(i), suelta = ancho > MUY_ANCHA, figura = { f ->
                val cabeza = bajo - renglon * (if (dos) 0.34f else 0.46f)
                val r = if (ancho > MUY_ANCHA) alFrente(f.caja, cabeza, anchoPuntos, 420f - CABECERA, suelta = true) else alFrente(f.caja, cabeza, anchoPuntos, 420f - CABECERA)
                Box(Modifier.fillMaxSize().drawBehind { figura(f, r.x * k, r.y * k, r.lado * k) })
            }) {
                val y = bajo - renglon * (if (dos) 0.12f else 0.26f)
                val lado = (348f - CABECERA - y).coerceIn(150f, 232f)
                Cuadro(h.cancion(i), (lado * k).dp, 12.dp, Modifier.offset((ancho - (lado * k).dp) / 2, (y * k).dp))
            }
        }
    }
}

/** Una figura donde iría en su portada, si esta midiera [lado] y empezara en [x], [y] (en dp). */
private fun DrawScope.figura(f: FiguraDeHoy, x: Float, y: Float, lado: Float, filtro: ColorFilter? = null) = drawImage(
    f.imagen, dstOffset = IntOffset((x + f.caja.izquierda * lado).dp.roundToPx(), (y + f.caja.arriba * lado).dp.roundToPx()),
    dstSize = IntSize((f.caja.ancho * lado).dp.roundToPx(), (f.caja.alto * lado).dp.roundToPx()), colorFilter = filtro, filterQuality = FilterQuality.Medium,
)

/** Un título ya medido: sus renglones y de qué tamaño quedó, en dp. */
private class CartelMedido(val renglones: List<TextLayoutResult>, val tamano: Float)

/** Llena el ancho sea cual sea la letra escogida. No crece con la letra del celular: ya va lo más grande que cabe. */
@Composable
private fun rememberCartel(titulo: String, ancho: Dp, tope: Dp): CartelMedido {
    val o = Onix.current
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(titulo, ancho, tope, o.titleFont, densidad) {
        val letra = LetraFoster.deCartel(o.titleFont)
        fun estilo(dp: Float) = with(densidad) { TextStyle(fontFamily = letra, fontWeight = FontWeight.ExtraBold, fontSize = dp.dp.toSp(), letterSpacing = (-0.03).em) }
        val c = cartelDe(titulo, ancho.value, tope.value) { r -> with(densidad) { medidor.measure(r, estilo(50f), softWrap = false).size.width.toDp().value } / 50f }
        CartelMedido(c.renglones.map { medidor.measure(it, estilo(c.tamano), softWrap = false) }, c.tamano)
    }
}

/** Cuántas son y en cuál vas. */
@Composable
private fun PuntosDeEscenario(h: DeHoy, modifier: Modifier) {
    val tinta = Onix.inicio.texto
    val en = h.enfrente()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until h.total) key(i) {
            val si by animateFloatAsState(if (i == en) 1f else 0f, tween(300, easing = ENTRA), label = "punto")
            Box(Modifier.layout { m, c -> val w = (5.dp + 11.dp * si).roundToPx(); val a = 5.dp.roundToPx(); val pieza = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, a)); layout(w, a) { pieza.place(0, 0) } }
                .drawBehind { drawRoundRect(tinta, alpha = 0.35f + 0.65f * si, cornerRadius = CornerRadius(size.height / 2)) })
        }
    }
}

// ── El grupo ──

/** Los de hoy parados juntos detrás de la hoja. El que sigue da un paso al frente y los demás se quedan atrás, con menos luz. */
@Composable
internal fun CabezaGrupo(h: DeHoy, perfil: Perfil) {
    val o = Onix.current
    val e = Onix.inicio
    val p = h.pantalla
    val k = medida(p)
    val pasos = remember(k) { listOf(PasoDeTitulo(1, k.deTitulo(27), 20), PasoDeTitulo(2, 20, 17)) }
    val escrito = max(max(deTitulo(k.deTitulo(27)), deTitulo(20) * 2 - 6.dp) + renglones(15) * RENGLON, 56.dp)
    val alto = (440.dp - CABECERA.dp) * k + (escrito - 56.dp)
    val oscuro = e.oscuro
    val icono = rememberIcono()
    PreparaFiguras(h, suelta = true)
    Escenario(h, perfil, alto, borrosa = 0.42f, pinta = { t ->
        if (oscuro) drawRect(Brush.verticalGradient(0f to lerp(Color.Black, t.cabeza, 0.78f), 0.7f to t.cabeza)) else drawRect(t.cabeza)
    }) {
        Gestos(h, 120.dp * k, Modifier.fillMaxSize(), frena(h, 3)) { x, _ ->
            // En una orilla no hay a quién más pasar: ese toque es para el último.
            val en = h.estado.currentPage
            (en + cualDelGrupo((x - p.ancho / 2) / (1.dp * k))).coerceIn(0, (h.total - 1).coerceAtLeast(0)) - en
        }
        Cerca(h, 3) { i -> UnoDelGrupo(h, i, k) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = escrito), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            DeEnfrente(h, Modifier.weight(1f)) { i ->
                Column {
                    TituloDeEscenario(h.nombre(i), rememberTitulo(h.nombre(i), p.ancho - 104.dp, pasos), pasos, e.texto)
                    Debajo(h.linea(i), 15, e.tenue)
                }
            }
            PlayDeHoy(h, h.enfrente(), 56.dp, icono = icono)
        }
    }
}

@Composable
private fun BoxScope.UnoDelGrupo(h: DeHoy, i: Int, k: Float) {
    val atras by remember(h.estado, i) { derivedStateOf { abs(i - h.estado.currentPage) } }
    // Todos se achican hacia sus pies, que van en la orilla de la hoja.
    val enSuLugar = Modifier.graphicsLayer {
        val d = h.lugar(i)
        transformOrigin = TransformOrigin(0.5f, 1f)
        translationX = lugarEnGrupo(d).dp.toPx() * k
        scaleX = tamanoEnGrupo(d); scaleY = scaleX
        alpha = (3.4f - abs(d)).coerceIn(0f, 1f)
    }
    val filtro: DrawScope.() -> ColorFilter? = { sombraDeGrupo(h.lugar(i)) }
    Box(Modifier.align(Alignment.BottomCenter).zIndex(-atras.toFloat()).padding(bottom = ESQUINA_GRANDE), contentAlignment = Alignment.BottomCenter) {
        if (h.esGrimorio(i)) {
            Nicho(h, 96.dp * k, enSuLugar.size(208.dp * k, 272.dp * k)) { 1f - luzEnGrupo(h.lugar(i)) }
        } else FiguraOPortada(h.cancion(i), suelta = true, figura = { f ->
            val alto = altoDeFigura(f.caja, 288f, 190f, 336f) * k
            Box(enSuLugar.size((alto * f.caja.forma).dp, alto.dp).drawBehind { drawImage(f.imagen, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), colorFilter = filtro(), filterQuality = FilterQuality.Medium) })
        }) { Cuadro(h.cancion(i), 184.dp * k, 12.dp, enSuLugar, filtro) }
    }
}

private fun luzEnGrupo(d: Float) = (1f - 0.5f * abs(d)).coerceIn(0.32f, 1f)

/** Mientras más atrás, con menos luz y menos color. */
private fun sombraDeGrupo(d: Float): ColorFilter? {
    if (abs(d) < 0.005f) return null
    val b = luzEnGrupo(d)
    val m = ColorMatrix().apply { setToSaturation((1f - 0.3f * abs(d)).coerceIn(0.5f, 1f)) }
    for (f in 0..2) for (c in 0..2) m[f, c] *= b
    return ColorFilter.colorMatrix(m)
}

// ── Se asoma ──

/** Una tarjeta baja del color de su portada, de la que sale quien canta. Aquí no hay color detrás: la hoja es toda la pantalla. */
@Composable
internal fun CabezaAsoma(h: DeHoy, perfil: Perfil) {
    val p = h.pantalla
    val k = medida(p)
    // Con la letra del celular en grande, la tarjeta crece para arriba.
    val crece = ((renglones(13) + renglones(14)) * 1.1f + deTitulo(27) * 2 - 90.dp).coerceAtLeast(0.dp)
    PreparaFiguras(h, suelta = true)
    val paso = 324.dp * k
    Escenario(h, perfil, (248.dp * k) + crece, tapa = 24.dp) {
        Gestos(h, paso, Modifier.fillMaxSize(), frena(h)) { x, _ -> ((x - 16.dp) / paso).toInt() }
        Cerca(h, (p.ancho / paso).toInt().coerceAtLeast(1)) { i -> UnaTarjeta(h, i, k, 192.dp * k + crece, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp * k)) }
    }
}

@Composable
private fun UnaTarjeta(h: DeHoy, i: Int, k: Float, alto: Dp, modifier: Modifier) {
    val o = Onix.current
    val e = Onix.inicio
    val oscuro = e.oscuro
    val tintas = rememberTintasDeCarta(h, i)
    val ancho = 312.dp * k
    val esquina = RoundedCornerShape(ESQUINA_GRANDE)
    val song = h.cancion(i)
    val lo = if (h.esGrimorio(i)) null else rememberFigura(song, suelta = true)
    val titulo = h.nombre(i)
    val cartel = rememberTitulo(titulo, 128.dp * k, TITULO_AL_ASOMARSE)
    val regla = rememberRegla(o.bodyFont, FontWeight.Normal, 0f)
    val reglaDeTitulo = rememberRegla(o.titleFont, FontWeight.Bold, JUNTA_DE_TITULO)
    // Lo escrito, en las medidas de la tarjeta de siempre: la figura se acomoda para no taparlo.
    val escritos = remember(cartel, titulo, k, regla, reglaDeTitulo) {
        val arriba = 20f + (regla.letra(13) * RENGLON + 4f) / k
        val abajo = arriba + (cartel?.renglones?.size ?: 3) * reglaDeTitulo.letra(cartel?.tamano?.toInt() ?: TITULO_AL_ASOMARSE.last().chico) * 1.02f / k
        listOf(AlLado(arriba, abajo, 20f + (cartel?.ancho ?: 128f) / k), AlLado(abajo, abajo + regla.letra(14) * RENGLON / k, 20f + minOf(regla.mide(h.linea(i)) * regla.letra(14) / k, 128f)))
    }
    // Pasa por encima del logo si hace falta: no se le quita la punta del pelo a nadie.
    Box(modifier.wrapContentHeight(Alignment.Bottom, unbounded = true).size(ancho, 264.dp * k + (alto - 192.dp * k)).graphicsLayer {
        translationX = h.lugar(i) * 324.dp.toPx() * k
        alpha = if (translationX > h.pantalla.ancho.toPx() || translationX < -size.width - 16.dp.toPx()) 0f else 1f
    }) {
        Box(Modifier.align(Alignment.BottomStart).size(ancho, alto).clip(esquina).drawBehind {
            val t = tintas()
            val v = if (oscuro) t.noche.cabeza else t.dia.cabeza
            // Hacia abajo a la derecha, casi acostado.
            val largo = (size.width * 0.94f + size.height * 0.342f) / 2f
            drawRect(Brush.linearGradient(
                0.3f to v, 1f to if (oscuro) lerp(Color.White, v, 0.7f) else lerp(t.noche.cabeza, v, 0.82f),
                start = Offset(center.x - 0.94f * largo, center.y - 0.342f * largo), end = Offset(center.x + 0.94f * largo, center.y + 0.342f * largo),
            ))
        })
        // Quien canta se sale por arriba, pero no por abajo ni por los lados.
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(bottomStart = ESQUINA_GRANDE, bottomEnd = ESQUINA_GRANDE))) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = h.lugar(i) * 40.dp.toPx() * k }) {
                if (h.esGrimorio(i)) Nicho(h, 72.dp * k, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp * k).size(144.dp * k, 240.dp * k))
                else if (lo != null) Crossfade(lo.figura, Modifier.fillMaxSize(), tween(420), label = "asoma") { f ->
                    Box(Modifier.fillMaxSize()) {
                        if (f == null) Cuadro(song, 148.dp * k, 14.dp, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp * k, bottom = 56.dp * k))
                        else {
                            val a = remember(f, escritos) { alAsomarse(f.caja, f.cabeza, f.orilla, escritos, 312f, alto / 1.dp / k) }
                            Box(Modifier.align(Alignment.BottomStart).offset((a.x * k).dp).requiredSize((a.alto * f.caja.forma * k).dp, (a.alto * k).dp).drawBehind {
                                drawImage(f.imagen, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                            })
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomStart).size(ancho, alto).padding(20.dp)) {
            Column(Modifier.width(128.dp * k)) {
                Debajo(if (h.esGrimorio(i)) "Grimorio de hoy" else "Para ti, hoy", 13, e.tenue)
                Spacer(Modifier.height(4.dp))
                TituloDeEscenario(titulo, cartel, TITULO_AL_ASOMARSE, e.texto, alto = 1.02f)
                // Con tres renglones de título no queda lugar para dos de artista encima del play.
                Debajo(h.linea(i), 14, e.tenue, maxLines = if ((cartel?.renglones?.size ?: 3) > 1) 1 else 2)
            }
            PlayDeHoy(h, i, 48.dp, Modifier.align(Alignment.BottomStart)) { if (oscuro) lerp(tintas().noche.hoja, Color.Black, 0.2f) else Color.White }
        }
    }
}

private val TITULO_AL_ASOMARSE = listOf(PasoDeTitulo(1, 27, 25), PasoDeTitulo(2, 27, 19), PasoDeTitulo(1, 25, 16), PasoDeTitulo(3, 19, 16))

// ── Mazo ──

/** Las portadas apiladas: la de encima se avienta y sube la que sigue. Se regresa jalando al otro lado. */
@Composable
internal fun CabezaMazo(h: DeHoy, perfil: Perfil) {
    val p = h.pantalla
    val k = medida(p)
    val crece = (deTitulo(26) + renglones(15) + renglones(13) - 56.dp).coerceAtLeast(0.dp)
    Escenario(h, perfil, (512.dp - CABECERA.dp) * k + crece, borrosa = 0.17f, pinta = { drawRect(it.cabeza) }) {
        Gestos(h, deUnaEnUna(p), Modifier.fillMaxSize(), frena(h))
        Cerca(h, 3) { i -> UnaCarta(h, i, k, Modifier.align(Alignment.TopCenter).padding(top = 48.dp * k).size(296.dp * k, 336.dp * k + crece)) }
    }
}

@Composable
private fun UnaCarta(h: DeHoy, i: Int, k: Float, modifier: Modifier) {
    val e = Onix.inicio
    val tintas = rememberTintasDeCarta(h, i)
    val esquina = RoundedCornerShape(24.dp)
    val pasos = remember(k) { listOf(PasoDeTitulo(1, k.deTitulo(26), k.deTitulo(26)), PasoDeTitulo(2, k.deTitulo(26), 18), PasoDeTitulo(1, k.deTitulo(26), 16), PasoDeTitulo(3, 20, 16)) }
    val claro = e.sobreFoto
    val foto = 296.dp * k
    Box(Modifier.zIndex(-i.toFloat()).then(modifier).graphicsLayer {
        val d = h.lugar(i)
        transformOrigin = TransformOrigin(0.5f, 0f)
        if (d < 0f) {
            translationX = d * 400.dp.toPx() * k; translationY = -d * 24.dp.toPx() * k; rotationZ = d * 16f
            alpha = (1.6f + 1.6f * d).coerceIn(0f, 1f)
        } else {
            translationY = -d * 18.dp.toPx() * k; scaleX = 1f - 0.07f * d; scaleY = scaleX
            alpha = (3.4f - d).coerceIn(0f, 1f)
        }
        // Con la carta a medias su sombra se vería por dentro.
        shadowElevation = if (alpha >= 1f) 12.dp.toPx() else 0f
        shape = esquina; clip = true
    }.drawBehind { drawRect(tintas().noche.cabeza) }.drawWithContent {
        drawContent()
        val d = h.lugar(i)
        if (d > 0f) drawRect(Color.Black, alpha = 0.2f * d.coerceAtMost(2f))
    }.border(1.dp, Color.White.copy(alpha = 0.08f), esquina)) {
        Box(Modifier.size(foto).drawWithContent {
            drawContent()
            val v = tintas().noche.cabeza
            drawRect(Brush.verticalGradient(0.52f to v.copy(alpha = 0f), 1f to v))
        }) {
            if (h.esGrimorio(i)) Grabado(h.grabado, TintasDeNicho.linea.copy(alpha = 0.92f), null, Modifier.fillMaxSize(), alto = -1f)
            else ImagenSuave(rememberArtwork(h.cancion(i)?.uri, 320.dp), Modifier.fillMaxSize())
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().drawBehind {
            val v = lerp(Color.Black, tintas().noche.cabeza, 0.88f)
            drawRect(Brush.verticalGradient(0f to v.copy(alpha = 0f), 0.56f to v))
        }.padding(start = 20.dp, top = 88.dp, end = 88.dp, bottom = 18.dp)) {
            Column {
                TituloDeEscenario(h.nombre(i), rememberTitulo(h.nombre(i), foto - 108.dp, pasos), pasos, claro)
                Spacer(Modifier.height(4.dp))
                Debajo(h.linea(i), 15, claro)
                Debajo(h.porque(i), 13, e.sobreFotoTenue, maxLines = 2)
            }
        }
        PlayDeHoy(h, i, 56.dp, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp), fondo = claro) { tintas().noche.hoja }
    }
}
