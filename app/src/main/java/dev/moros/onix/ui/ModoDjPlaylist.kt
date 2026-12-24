package dev.moros.onix.ui

import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.EtiquetasMb
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.AprendizDj
import dev.moros.onix.playback.FichasDj
import dev.moros.onix.playback.ListaUnida
import dev.moros.onix.playback.UnirDj
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.modoDj
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Un lugar encima de TODO (mini barra y pestañas incluidas) para lo que nace dentro de una pantalla. Vive en la raíz de la
 * app: en otra ventana, las medidas de las barras del sistema cambian de un celular a otro.
 */
internal val LocalEncima = staticCompositionLocalOf<MutableState<(@Composable () -> Unit)?>?> { null }

/** Prende o suelta Automix para el Modo DJ (al soltarlo vuelve a lo que elegiste en Ajustes). Lo pone OnixApp. */
internal val LocalAutomixDelDj = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

/** Dos círculos que se encuentran: separados cuando está apagado, encimados al abrirlo o tenerlo prendido. */
@Composable
internal fun DosCirculos(unidos: Boolean, color: Color, lado: Dp, modifier: Modifier = Modifier) {
    val junta by animateFloatAsState(if (unidos) 1f else 0f, spring(dampingRatio = .5f, stiffness = 260f), label = "circulos")
    Canvas(modifier.size(lado)) {
        val r = size.width * .25f
        val dx = lerp(size.width * .22f, size.width * .1f, junta)
        val trazo = Stroke(size.width * .075f)
        drawCircle(color, r, center.copy(x = center.x - dx), style = trazo)
        drawCircle(color, r, center.copy(x = center.x + dx), style = trazo)
    }
}

/** El botón, junto a "CANCIONES". [onLugar] dice dónde quedó en la pantalla: de ahí sale la burbuja. */
@Composable
internal fun BotonModoDj(activo: Boolean, abierto: Boolean, onLugar: (Rect) -> Unit, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val e = Onix.modoDj
    val fondo by animateColorAsState(if (activo) e.principal else if (abierto) e.burbuja else e.boton, tween(250), label = "dj")
    Box(
        modifier.size(48.dp).clickableSinOnda(onClick).semantics { contentDescription = "Modo DJ"; selected = activo },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).onGloballyPositioned { onLugar(it.boundsInRoot()) }.clip(CircleShape).background(fondo), contentAlignment = Alignment.Center) {
            DosCirculos(activo || abierto, if (activo) e.sobrePrincipal else e.texto, 26.dp)
        }
    }
}

// ─────────────────────────── Uniones ───────────────────────────

/** Por canción; 0 = su portada no tiene color (el gris lo pone el tema). */
private val coloresDePortada = LruCache<Long, Int>(600)
private fun colorGuardado(id: Long, sinColor: Color): Color? = coloresDePortada.get(id)?.let { if (it == 0) sinColor else Color(it) }

/** El color de la portada, lo bastante vivo para leerse en una raya delgada. Las de blanco y negro se quedan grises. */
private fun colorDeUnion(c: Color): Color? {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    return if (hsv[1] < .14f) null else Color.hsv(hsv[0], hsv[1].coerceIn(.35f, .78f), hsv[2].coerceAtLeast(.8f))
}

@Composable
private fun rememberColorDePortada(song: Song, sinColor: Color): Color {
    val img = rememberArtwork(song.uri, 64.dp)
    val color by produceState(colorGuardado(song.id, sinColor), song.id, img, sinColor) {
        value = colorGuardado(song.id, sinColor)
        if (value != null) return@produceState
        val b = img ?: return@produceState
        val c = withContext(Dispatchers.Default) { colorDominante(b)?.let(::colorDeUnion) }
        coloresDePortada.put(song.id, c?.toArgb() ?: 0)
        value = c ?: sinColor
    }
    return color ?: sinColor
}

/**
 * Lo que va entre dos canciones de 64 dp: el color de una portada se vuelve el de la otra, como en la mezcla. Punteada = no
 * se mezclan, solo se funden; punteada y apagada = Foster todavía no las conoce. [retraso] = para que se dibujen una tras otra al unir la lista.
 */
@Composable
internal fun UnionDj(a: Song, b: Song, margen: Dp = 16.dp, retraso: Int = 0, estimar: Boolean = false) {
    val e = Onix.modoDj
    val o = Onix.current
    val version by FichasDj.version.collectAsState()
    val union = remember(a.id, b.id, version) { UnirDj.union(UnirDj.cancion(a), UnirDj.cancion(b), estimar) }
    val arriba = rememberColorDePortada(a, e.sinColor)
    val abajo = rememberColorDePortada(b, e.sinColor)
    val sale = remember { Animatable(if (retraso > 0) 0f else 1f) }
    LaunchedEffect(Unit) { if (retraso > 0) { delay(retraso.toLong()); sale.animateTo(1f, tween(260)) } }
    // Encima de las filas: la raya entra en el aire de las dos hasta tocar sus portadas.
    Row(Modifier.zIndex(1f).fillMaxWidth().height(32.dp).padding(start = margen, end = margen), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp, 32.dp).drawBehind {
                val aire = 8.dp.toPx()
                val alto = (size.height + aire * 2) * sale.value
                if (union.juntas) {
                    val ancho = 16.dp.toPx()
                    drawRect(Brush.verticalGradient(listOf(arriba, abajo), -aire, size.height + aire),
                        Offset((size.width - ancho) / 2, -aire), Size(ancho, alto))
                } else {
                    // La que no se conoce va más apagada: todavía puede volverse de color.
                    drawLine(e.tenue.copy(alpha = if (union.porConocer) .45f else 1f), Offset(size.width / 2, -aire), Offset(size.width / 2, -aire + alto),
                        2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())))
                }
            },
        )
        Spacer(Modifier.width(16.dp))
        OnixText(union.texto, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 1, numerosFijos = false,
            modifier = Modifier.weight(1f).graphicsLayer { alpha = sale.value })
    }
}

@Composable
internal fun PildoraDj(texto: String, modifier: Modifier = Modifier, icono: ImageVector? = null, fuerte: Boolean = false, activa: Boolean = true, onClick: () -> Unit) {
    val e = Onix.modoDj
    val color = if (fuerte) e.sobrePrincipal else e.texto
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (fuerte) e.principal else e.boton)
            .graphicsLayer { alpha = if (activa) 1f else .5f }.clickableSinOnda { if (activa) onClick() }.padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) {
            Icon(icono, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        OnixText(texto, size = Onix.current.text(14), color = color, weight = FontWeight.SemiBold, numerosFijos = false)
    }
}

internal fun <T> fraseDeUnion(l: ListaUnida<T>): String = when {
    l.cambios < 2 -> "Foster todavía conoce pocas canciones de aquí"
    else -> "${l.alCompas} de ${l.cambios} cambios van al mismo ritmo"
}

// ─────────────────────────── La burbuja y la lista ───────────────────────────

/** El recorte que empieza en la burbuja y termina llenando la pantalla: así se ve que una se vuelve la otra. */
private class Recorte(val desde: Rect, val t: Float, val radio: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(
        // Abajo se pasa de la orilla para que ahí no queden esquinas redondas.
        RoundRect(lerp(desde.left, 0f, t), lerp(desde.top, 0f, t), lerp(desde.right, size.width, t),
            lerp(desde.bottom, size.height + radio, t), CornerRadius(radio)),
    )
}

private val CURVA = CubicBezierEasing(.3f, .9f, .3f, 1f)

/**
 * Lo que pasa al tocar el botón: sale una burbuja que explica y, si aceptas, crece hasta ser la lista con las canciones
 * unidas. Nada cambia en la cola hasta "Escuchar así", y la playlist no cambia nunca.
 *
 * [enCola] = el orden DJ que ya está puesto, si lo hay. [sonando] = la que suena de esta playlist: el orden parte de ella.
 */
@Composable
internal fun EscenaModoDj(
    /** El id de la playlist: para saber si lo que se está aprendiendo es de aquí. */
    lista: String,
    boton: Rect,
    canciones: List<Song>,
    enCola: List<Song>?,
    sonando: Song?,
    onEscuchar: (List<Song>) -> Unit,
    onQuitar: () -> Unit,
    onCerrar: () -> Unit,
) = ConLetraElegida {
    val e = Onix.modoDj
    val context = LocalContext.current
    val densidad = LocalDensity.current
    val alcance = rememberCoroutineScope()
    val activo = enCola != null
    var unida by remember { mutableStateOf<ListaUnida<Song>?>(null) }
    var enLista by remember { mutableStateOf(false) }
    var unidas by remember { mutableStateOf(activo) }
    var cambio by remember { mutableStateOf(false) }
    var pensando by remember { mutableStateOf(false) }
    var semilla by remember { mutableIntStateOf(0) }
    var cerrando by remember { mutableStateOf(false) }
    val velo = remember { Animatable(0f) }
    val burbuja = remember { Animatable(0f) }
    val crece = remember { Animatable(0f) }
    val baja = remember { Animatable(0f) }
    val scroll = rememberLazyListState()

    suspend fun acomodar(anterior: List<Song>?) = withContext(Dispatchers.Default) {
        UnirDj.unir(canciones, canciones.indexOfFirst { it.id == sonando?.id }.takeIf { it >= 0 }, anterior, semilla, dj = UnirDj::cancion)
    }
    LaunchedEffect(Unit) {
        launch { velo.animateTo(1f, tween(280)) }
        launch { burbuja.animateTo(1f, spring(dampingRatio = .62f, stiffness = 380f)) }
        withContext(Dispatchers.IO) { FichasDj.iniciar(context); EtiquetasMb.cargar(context) }
        unida = if (enCola != null) UnirDj.leer(enCola, UnirDj::cancion) else acomodar(null)
    }
    LaunchedEffect(enLista) {
        if (!enLista) return@LaunchedEffect
        crece.animateTo(1f, tween(420, easing = CURVA))
        // Un respiro con tu orden de siempre: si no, no se ve que algo se acomodó.
        delay(80)
        while (unida == null) delay(40)
        if (!unidas) { scroll.requestScrollToItem(0); unidas = true }
    }
    // Lo que va aprendiendo se ve al momento en las uniones; el orden se acomoda hasta que acaba, para que la lista no brinque.
    val version by FichasDj.version.collectAsState()
    val avance by AprendizDj.avance.collectAsState()
    val aprendiendo = avance?.takeIf { it.lista == lista }
    var falta by remember { mutableStateOf<AprendizDj.Falta?>(null) }
    LaunchedEffect(version, aprendiendo == null) {
        val u = unida ?: return@LaunchedEffect
        val alDia = withContext(Dispatchers.Default) { UnirDj.leer(u.canciones, UnirDj::cancion) }
        // Si mientras tanto ya se acomodó otro orden, ese manda.
        if (unida === u) unida = alDia
        if (aprendiendo == null) falta = withContext(Dispatchers.IO) { AprendizDj.falta(context, canciones) }
    }
    LaunchedEffect(unida == null) { if (unida != null) falta = withContext(Dispatchers.IO) { AprendizDj.falta(context, canciones) } }
    var aprendia by remember { mutableStateOf(false) }
    LaunchedEffect(aprendiendo == null) {
        if (aprendiendo != null) { aprendia = true; return@LaunchedEffect }
        if (!aprendia) return@LaunchedEffect
        aprendia = false
        val nueva = acomodar(null)
        scroll.requestScrollToItem(0)
        unida = nueva
        cambio = true
    }
    fun cerrar(luego: () -> Unit = {}) {
        if (cerrando) return
        cerrando = true
        alcance.launch {
            launch { velo.animateTo(0f, tween(220)) }
            if (enLista) baja.animateTo(1f, tween(280, easing = FastOutLinearInEasing)) else burbuja.animateTo(0f, tween(160))
            onCerrar()
            luego()
        }
    }
    BackHandler { cerrar() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancho = constraints.maxWidth.toFloat()
        val alto = constraints.maxHeight.toFloat()
        val barraArriba = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val barraAbajo = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = velo.value }.background(e.velo).clickableSinOnda { cerrar() })

        with(densidad) {
            var altoBurbuja by remember { mutableFloatStateOf(0f) }
            val anchoBurbuja = minOf(ancho - 32.dp.toPx(), 376.dp.toPx())
            val x = (ancho - anchoBurbuja) / 2
            val separa = 14.dp.toPx()
            // Si abajo no cabe (el botón quedó casi hasta el fondo), sale hacia arriba.
            val arriba = boton.bottom + separa + altoBurbuja > alto - barraAbajo.toPx() - 16.dp.toPx()
            val y = if (arriba) (boton.top - separa - altoBurbuja).coerceAtLeast(barraArriba.toPx() + 8.dp.toPx()) else boton.bottom + separa
            val pico = (boton.center.x - x).coerceIn(32.dp.toPx(), anchoBurbuja - 32.dp.toPx())

            // El botón se queda encendido, en su mismo lugar, encima de lo apagado.
            Box(
                Modifier.offset { IntOffset(boton.left.roundToInt(), boton.top.roundToInt()) }.size(boton.width.toDp(), boton.height.toDp())
                    .graphicsLayer { alpha = velo.value }.clip(CircleShape).background(if (activo) e.principal else e.burbuja).clickableSinOnda { cerrar() },
                contentAlignment = Alignment.Center,
            ) { DosCirculos(true, if (activo) e.sobrePrincipal else e.texto, 26.dp) }

            val llena by remember { derivedStateOf { crece.value >= 1f } }
            if (!llena) Box(
                Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(anchoBurbuja.toDp())
                    .onSizeChanged { altoBurbuja = it.height.toFloat() }
                    .graphicsLayer {
                        val v = burbuja.value
                        // El primer cuadro todavía no sabe cuánto mide ni para qué lado sale.
                        alpha = if (altoBurbuja == 0f) 0f else (v * 2).coerceIn(0f, 1f) * (1f - crece.value * 4).coerceIn(0f, 1f)
                        scaleX = v; scaleY = v
                        transformOrigin = TransformOrigin(pico / size.width, if (arriba) 1f + separa / size.height else -separa / size.height)
                    }
                    .drawBehind {
                        val r = CornerRadius(24.dp.toPx())
                        val p = 9.dp.toPx()
                        val orilla = if (arriba) size.height else 0f
                        val punta = if (arriba) size.height + p else -p
                        drawPath(Path().apply {
                            moveTo(pico - p * 1.3f, orilla)
                            quadraticTo(pico - p * .3f, lerp(orilla, punta, .7f), pico, punta)
                            quadraticTo(pico + p * .3f, lerp(orilla, punta, .7f), pico + p * 1.3f, orilla)
                            close()
                        }, e.burbuja)
                        drawRoundRect(e.burbuja, cornerRadius = r)
                    }
                    .clickableSinOnda {},
            ) {
                ContenidoBurbuja(canciones, unida, activo, onUnir = { enLista = true }, onQuitar = { cerrar(onQuitar) })
            }

            if (enLista) {
                val techo = barraArriba.toPx() + 8.dp.toPx()
                val desde = Rect(x, y - techo, x + anchoBurbuja, y - techo + altoBurbuja)
                Column(
                    Modifier.fillMaxSize().padding(top = barraArriba + 8.dp)
                        .graphicsLayer {
                            translationY = baja.value * size.height
                            shape = Recorte(desde, crece.value, 24.dp.toPx())
                            clip = true
                        }
                        .drawBehind { drawRect(lerp(e.burbuja, e.lista, crece.value)) }
                        .clickableSinOnda {},
                ) {
                    ListaDj(
                        canciones = if (unidas) unida?.canciones ?: canciones else canciones,
                        unida = unida.takeIf { unidas }, sonando = sonando, scroll = scroll, yaSuena = activo && !cambio, pensando = pensando,
                        abajo = barraAbajo, onCerrar = { cerrar() },
                        falta = falta, aprendiendo = aprendiendo,
                        onAprender = { falta?.let { AprendizDj.empezar(context, lista, it.ya) } },
                        onOtro = {
                            if (pensando) return@ListaDj
                            if (!unidas) { scroll.requestScrollToItem(0); unidas = true; return@ListaDj }
                            pensando = true
                            alcance.launch {
                                semilla++
                                val nueva = acomodar(unida?.canciones)
                                scroll.requestScrollToItem(0)
                                unida = nueva
                                cambio = true
                                pensando = false
                            }
                        },
                        onOriginal = { scroll.requestScrollToItem(0); unidas = false },
                        onListo = {
                            val l = unida?.canciones
                            cerrar { if (!unidas) { if (activo) onQuitar() } else if (l != null && (!activo || cambio)) onEscuchar(l) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContenidoBurbuja(canciones: List<Song>, unida: ListaUnida<Song>?, activo: Boolean, onUnir: () -> Unit, onQuitar: () -> Unit) {
    val e = Onix.modoDj
    val o = Onix.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 24.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText(if (activo) "Está puesta como DJ" else "¿Que suene como DJ?", size = o.text(20), color = e.texto, weight = FontWeight.ExtraBold,
            letterSpacing = (-0.3).sp, maxLines = 2, numerosFijos = false)
        Spacer(Modifier.height(8.dp))
        OnixText(
            if (activo) (unida?.let { fraseDeUnion(it) + ". " } ?: "") + "Tu playlist sigue igual."
            else "Foster busca qué canción se une mejor con cuál y acomoda la cola. Tu playlist no cambia.",
            size = o.text(15), color = e.suave, maxLines = 4, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
        )
        if (!activo) {
            Spacer(Modifier.height(16.dp))
            CarasQueSeUnen(canciones)
            // Con pocas conocidas el orden sale regular: mejor decirlo antes que dejar que decepcione.
            if (unida != null && unida.conocidas < unida.canciones.size) {
                Spacer(Modifier.height(12.dp))
                OnixText(
                    if (unida.conocidas == 0) "Todavía no conoce estas canciones. Únelas y ahí mismo puedes pedirle que se las aprenda."
                    else "Ya conoce ${unida.conocidas} de ${unida.canciones.size}. Únelas y ahí mismo puedes pedirle que se aprenda las demás.",
                    size = o.text(13), color = e.tenue, maxLines = 3, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activo) PildoraDj("Quitar", Modifier.weight(1f), onClick = onQuitar)
            PildoraDj(if (activo) "Ver cómo quedó" else "Unir canciones", Modifier.weight(1f), fuerte = true, onClick = onUnir)
        }
    }
}

/** Cinco portadas sueltas que se van encimando: lo que hace el modo, sin explicarlo. */
@Composable
private fun CarasQueSeUnen(canciones: List<Song>) {
    val e = Onix.modoDj
    val caras = remember { canciones.distinctBy { it.album.ifBlank { it.title } }.take(5) }
    val junta = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(420); junta.animateTo(1f, spring(dampingRatio = .6f, stiffness = 160f)) }
    Row(horizontalArrangement = Arrangement.Center) {
        caras.forEachIndexed { i, s ->
            val lejos = i - (caras.size - 1) / 2f
            Box(
                Modifier.graphicsLayer { translationX = lejos * lerp(8.dp.toPx(), (-10).dp.toPx(), junta.value) }
                    .size(44.dp).background(e.burbuja, RoundedCornerShape(14.dp)).padding(2.dp).clip(RoundedCornerShape(12.dp)),
            ) { ArtThumb(s, 40.dp) }
        }
    }
}

/** Arriba de la lista mientras haya canciones guardadas que no conoce: aprendérselas ya, y cómo va. */
@Composable
private fun Aprender(unida: ListaUnida<Song>, falta: AprendizDj.Falta?, avance: AprendizDj.Avance?, onAprender: () -> Unit, modifier: Modifier) {
    val e = Onix.modoDj
    val o = Onix.current
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp)).background(e.boton).padding(16.dp)) {
        OnixText(if (avance != null) "Oyendo ${minOf(avance.hechas + 1, avance.total)} de ${avance.total}" else "Conoce ${unida.conocidas} de ${unida.canciones.size}",
            size = o.text(16), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false)
        Spacer(Modifier.height(4.dp))
        val guardadas = falta?.ya?.size ?: 0
        OnixText(
            when {
                avance != null -> "Las líneas van tomando color. Al terminar se acomoda el orden; puedes cerrar y sigue."
                else -> "Puede oír ${if (guardadas == 1) "la que falta" else "$guardadas ahora mismo"}, en pedazos. Tarda unos minutos y gasta algo de batería." +
                    when (val n = falta?.alSonar ?: 0) {
                        0 -> ""
                        1 -> " Otra es de internet: se la aprende cuando suena."
                        else -> " Otras $n son de internet: se las aprende cuando suenan."
                    }
            },
            size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 4, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        if (avance != null) {
            val parte by animateFloatAsState(avance.hechas.toFloat() / avance.total.coerceAtLeast(1), tween(400), label = "aprende")
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(e.linea)) {
                Box(Modifier.fillMaxSize().graphicsLayer { scaleX = parte; transformOrigin = TransformOrigin(0f, .5f) }.background(e.principal))
            }
            Spacer(Modifier.height(12.dp))
            PildoraDj("Parar", Modifier.fillMaxWidth(), onClick = AprendizDj::parar)
        } else PildoraDj("Aprenderlas ahora", Modifier.fillMaxWidth(), onClick = onAprender)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ListaDj(
    canciones: List<Song>,
    /** null = se ve el orden de la playlist, sin unir. */
    unida: ListaUnida<Song>?,
    sonando: Song?,
    scroll: androidx.compose.foundation.lazy.LazyListState,
    yaSuena: Boolean,
    pensando: Boolean,
    abajo: Dp,
    onCerrar: () -> Unit,
    falta: AprendizDj.Falta?,
    aprendiendo: AprendizDj.Avance?,
    onAprender: () -> Unit,
    onOtro: () -> Unit,
    onOriginal: () -> Unit,
    onListo: () -> Unit,
) {
    val e = Onix.modoDj
    val o = Onix.current
    val haptico = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            OnixText(if (unida == null) "Orden de tu playlist" else if (yaSuena) "Así va tu cola" else "Así sonaría", size = o.text(20), color = e.texto,
                weight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(unida?.let { fraseDeUnion(it) } ?: "Tal como la tienes, sin unir", size = o.text(13), color = e.tenue, align = TextAlign.Start,
                numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        Box(Modifier.size(48.dp).clickableSinOnda(onCerrar), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Close, "Cerrar", tint = e.texto, modifier = Modifier.size(24.dp))
        }
    }
    // Las uniones se dibujan una tras otra solo al acomodarse; al deslizar la lista ya están puestas.
    var recien by remember(unida?.canciones) { mutableStateOf(true) }
    LaunchedEffect(unida?.canciones) { delay(1_300); recien = false }
    LazyColumn(Modifier.fillMaxWidth().weight(1f), state = scroll, contentPadding = PaddingValues(bottom = 16.dp)) {
        if (unida != null && (aprendiendo != null || !falta?.ya.isNullOrEmpty())) item(key = "aprender") {
            Aprender(unida, falta, aprendiendo, onAprender, Modifier.animateItem())
        }
        itemsIndexed(canciones, key = { _, s -> s.id }) { i, s ->
            Column(Modifier.animateItem(placementSpec = tween(620, easing = CURVA))) {
                if (unida != null && i > 0 && i != unida.corte) {
                    // La unión es de esta pareja: con otra arriba, se dibuja de nuevo.
                    androidx.compose.runtime.key(canciones[i - 1].id) { UnionDj(canciones[i - 1], s, retraso = if (recien) 420 + minOf(i, 9) * 70 else 0) }
                }
                if (unida != null && i == unida.corte) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)) {
                    OnixText("Todavía no las conoce", size = o.text(14), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false)
                    OnixText(
                        "Van al final. Las que tienes guardadas se las aprende mientras cargas el celular; las de internet, cuando suenan con Automix.", size = o.text(13), color = e.tenue,
                        align = TextAlign.Start, maxLines = 3, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                }
                Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))) { ArtThumb(s, 48.dp) }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        OnixText(s.title, size = o.text(16), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false,
                            modifier = Modifier.fillMaxWidth())
                        OnixText(if (s.id == sonando?.id) "Sonando · ${s.artist}" else s.artist, size = o.text(13), color = e.tenue, align = TextAlign.Start,
                            numerosFijos = false, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(e.linea))
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = abajo + 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PildoraDj(if (unida == null) "Unir canciones" else if (pensando) "Buscando…" else "Otro orden", Modifier.weight(1f),
                icono = if (unida == null) null else IconosRepro.otroOrden, activa = !pensando) {
                haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOtro()
            }
            if (unida != null) PildoraDj("Orden original", Modifier.weight(1f), icono = IconosRepro.ordenOriginal, activa = !pensando, onClick = onOriginal)
        }
        PildoraDj(if (unida == null) "Dejarla así" else if (yaSuena) "Listo" else "Escuchar así", Modifier.fillMaxWidth(), fuerte = true, activa = !pensando, onClick = onListo)
    }
}
