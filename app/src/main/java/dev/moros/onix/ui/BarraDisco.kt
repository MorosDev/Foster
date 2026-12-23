package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.moros.onix.grimorio.ColoresGrimorio
import dev.moros.onix.grimorio.SellitoLacre
import dev.moros.onix.playback.Dj
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.DJ
import dev.moros.onix.theme.DiscoSuelto
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasDisco
import dev.moros.onix.theme.colorDe
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * Lo de abajo en Disco: una píldora con las tres pestañas y, a su lado, el disco de lo que suena. El disco hace de mini
 * reproductor: tocarlo abre el grande y se puede sacar y pegar en cualquier orilla; la píldora se ensancha a ocupar su lugar.
 */

/** Lo que ocupan la píldora y su aire (sin la barra de Android). No cambia al sacar el disco: las listas no deben brincar. */
internal val ALTO_BARRA_DISCO = 88.dp

private val PASO = CubicBezierEasing(0.3f, 0.7f, 0.2f, 1f)

/** Dónde puede estar el disco, en px. [arriba] y [abajo] = lo que ocupan las barras de Android. */
internal class LugarDelDisco(private val ancho: Float, private val alto: Float, arriba: Float, private val abajo: Float, private val dp: Float) {
    val lado = 64f * dp
    /** Su lugar, junto a la píldora. */
    val casa = Offset(ancho - 80f * dp, alto - abajo - 72f * dp)
    private val techo = arriba + 8f * dp
    /** Suelto nunca queda encima de la píldora, que ya ocupa todo el ancho. */
    private val piso = (casa.y - 80f * dp).coerceAtLeast(techo)

    fun de(s: DiscoSuelto?): Offset =
        if (s == null) casa else Offset(if (s.izquierda) 8f * dp else ancho - 72f * dp, techo + (piso - techo) * s.altura.coerceIn(0f, 1f))

    fun enCasa(p: Offset) = (p - casa).getDistance() < 72f * dp

    /** Hasta dónde lo puede llevar el dedo. */
    fun dentro(p: Offset) = Offset(p.x.coerceIn(8f * dp, ancho - 72f * dp), p.y.coerceIn(techo, casa.y))

    /** Dónde se queda si lo sueltas en [p]: null = regresa a su lugar; si no, en la orilla que le quede más cerca. */
    fun alSoltar(p: Offset): DiscoSuelto? =
        if (enCasa(p)) null
        else DiscoSuelto(izquierda = p.x + lado / 2f < ancho / 2f, altura = if (piso > techo) ((p.y - techo) / (piso - techo)).coerceIn(0f, 1f) else 0f)

    fun caja(s: DiscoSuelto?) = Rect(de(s), Size(lado, lado))
}

/** Las tres pestañas. [conDisco] = el disco está en su lugar (o ya casi) y hay que dejarle su hueco. */
@Composable
internal fun PildoraDisco(actual: Pestana, onSelect: (Pestana) -> Unit, conDisco: () -> Boolean, modifier: Modifier = Modifier) {
    val e = Onix.inicio
    val abajo = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hueco by animateDpAsState(if (conDisco()) 80.dp else 0.dp, tween(350, easing = PASO), label = "huecoDelDisco")
    val lugar by animateFloatAsState(actual.ordinal.toFloat(), spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow), label = "lugarPildora")
    Box(
        modifier.fillMaxWidth().height(ALTO_BARRA_DISCO + abajo)
            .drawBehind {
                // La lista se apaga detrás de la píldora en vez de cortarse.
                val arriba = -48.dp.toPx()
                drawRect(
                    Brush.verticalGradient(listOf(e.fondo.copy(alpha = 0f), e.fondo), startY = arriba, endY = size.height - abajo.toPx() - 24.dp.toPx()),
                    topLeft = Offset(0f, arriba), size = Size(size.width, size.height - arriba),
                )
            }
            // El aire de alrededor también es de la barra: tocarlo no debe abrir la canción de atrás.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp + hueco, bottom = 8.dp + abajo).fillMaxWidth().height(64.dp)
                .graphicsLayer { shadowElevation = 8.dp.toPx(); shape = CircleShape; clip = true }
                .drawBehind {
                    drawRect(e.alzada)
                    val g = 1.dp.toPx()
                    drawRoundRect(e.texto.copy(alpha = 0.10f), Offset(g / 2, g / 2), Size(size.width - g, size.height - g), CornerRadius(size.height / 2), Stroke(g))
                    val aire = 8.dp.toPx()
                    val tercio = (size.width - 2 * aire) / Pestana.entries.size
                    val alto = size.height - 2 * aire
                    drawRoundRect(e.principal, Offset(aire + lugar * tercio, aire), Size(tercio, alto), CornerRadius(alto / 2))
                }
                .padding(8.dp),
        ) {
            Pestana.entries.forEach { t ->
                val elegida = t == actual
                val tinta by animateColorAsState(if (elegida) e.sobrePrincipal else e.tenue, tween(250), label = "tintaPildora")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickableSinOnda { onSelect(t) }
                        .semantics(mergeDescendants = true) { contentDescription = t.nombre; selected = elegida; role = Role.Tab },
                    contentAlignment = Alignment.Center,
                ) { Icon(t.icono(elegida), null, tint = tinta, modifier = Modifier.size(26.dp)) }
            }
        }
    }
}

/**
 * El disco de lo que suena. Va en una capa de toda la pantalla, encima de las listas, y solo toma los toques que caen en él.
 * Tocarlo abre el reproductor; dejarlo presionado pausa o sigue (al soltar, porque también se deja presionado para moverlo).
 */
@Composable
internal fun DiscoDeAbajo(
    state: PlayerState,
    /** Suena una canción del Grimorio que todavía no se revela: lleva su lacre y no su portada. */
    velada: Boolean,
    /** true mientras lo traen de regreso y, si lo sueltan ahí, se acomoda: la píldora se va haciendo a un lado. */
    onRegresando: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    val song = state.song ?: return
    val context = LocalContext.current
    val densidad = LocalDensity.current
    val haptico = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()
    val abrir by rememberUpdatedState(onOpen)
    val pausar by rememberUpdatedState(onTogglePlay)
    val regresando by rememberUpdatedState(onRegresando)
    val sonando = state.isPlaying || state.reintentoPendiente

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val lugares = lugarDelDisco(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), densidad)
        val suelto = DisenoElegido.discoSuelto
        val pos = remember { Animatable(lugares.de(suelto), Offset.VectorConverter) }
        var arrastrando by remember { mutableStateOf(false) }
        var presionado by remember { mutableStateOf(false) }
        var enCasa by remember { mutableStateOf(false) }
        // También al girar el celular o al cambiar el alto de la barra de Android.
        LaunchedEffect(suelto, lugares, arrastrando) { if (!arrastrando) pos.animateTo(lugares.de(suelto), tween(350, easing = PASO)) }
        val llega = remember { Animatable(0f) }
        LaunchedEffect(Unit) { llega.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) }
        val escala by animateFloatAsState(if (arrastrando) 1.08f else if (presionado) 0.94f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "discoPresionado")
        val e = Onix.inicio

        val marca by animateFloatAsState(if (!arrastrando) 0f else if (enCasa) 1f else 0.6f, tween(200), label = "marcaDeSuLugar")
        if (marca > 0f) {
            // Su lugar, para regresarlo.
            Spacer(
                Modifier.offset { IntOffset(lugares.casa.x.roundToInt(), lugares.casa.y.roundToInt()) }.size(64.dp).drawBehind {
                    val g = 2.dp.toPx()
                    drawCircle(e.texto.copy(alpha = marca * 0.6f), size.minDimension / 2 - g, style = Stroke(g, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
                },
            )
        }

        Box(
            Modifier.offset { IntOffset(pos.value.x.roundToInt(), pos.value.y.roundToInt()) }.size(64.dp)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = if (velada) "Suena una canción sellada del Grimorio" else "Suena ${song.title}, de ${song.artist}"
                    onClick("Abrir el reproductor") { abrir(); true }
                    customActions = listOfNotNull(
                        CustomAccessibilityAction(if (sonando) "Pausar" else "Reproducir") { onTogglePlay(); true },
                        CustomAccessibilityAction("Siguiente") { onNext(); true },
                        if (suelto != null) CustomAccessibilityAction("Regresar el disco a su lugar") { DisenoElegido.soltarDisco(context, null); true } else null,
                    )
                }
                .pointerInput(lugares) {
                    awaitEachGesture {
                        val abajo = awaitFirstDown()
                        abajo.consume()
                        presionado = true
                        var donde = pos.value
                        var recorrido = Offset.Zero
                        var movido = false
                        var largo = false
                        var soltado = false
                        try {
                            while (true) {
                                val falta = viewConfiguration.longPressTimeoutMillis
                                val ev = if (movido || largo) awaitPointerEvent() else try {
                                    withTimeout((falta - (currentEvent.changes.first().uptimeMillis - abajo.uptimeMillis)).coerceAtLeast(1L)) { awaitPointerEvent() }
                                } catch (_: PointerEventTimeoutCancellationException) {
                                    largo = true
                                    haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                                    continue
                                }
                                val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                                if (!c.pressed) { soltado = !c.isConsumed; c.consume(); break }
                                val delta = c.positionChange()
                                recorrido += delta
                                if (!movido && recorrido.getDistance() > viewConfiguration.touchSlop) {
                                    movido = true
                                    arrastrando = true
                                    // Si iba de regreso a su orilla, se sigue desde donde va y no desde donde lo tocaste.
                                    donde = pos.value
                                }
                                if (movido) {
                                    c.consume()
                                    donde = lugares.dentro(donde + delta)
                                    val cerca = lugares.enCasa(donde)
                                    if (cerca && !enCasa && recorrido.getDistance() > 72.dp.toPx()) haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (cerca != enCasa) { enCasa = cerca; regresando(cerca) }
                                    val ahora = donde
                                    alcance.launch { pos.snapTo(ahora) }
                                }
                            }
                        } finally {
                            presionado = false
                            if (movido) DisenoElegido.soltarDisco(context, lugares.alSoltar(donde))
                            arrastrando = false
                            enCasa = false
                            regresando(false)
                        }
                        if (soltado && !movido) { if (largo) pausar() else abrir() }
                    }
                }
                .graphicsLayer {
                    val s = escala * llega.value
                    scaleX = s; scaleY = s
                    alpha = llega.value.coerceIn(0f, 1f)
                },
        ) { DiscoConAvance(state, velada, sonando) }
    }
}

/** El de esta pantalla, con lo que ocupan las barras de Android. */
@Composable
internal fun lugarDelDisco(ancho: Float, alto: Float, densidad: Density): LugarDelDisco {
    val arriba = WindowInsets.statusBars.getTop(densidad).toFloat()
    val abajo = WindowInsets.navigationBars.getBottom(densidad).toFloat()
    return remember(ancho, alto, arriba, abajo, densidad.density) { LugarDelDisco(ancho, alto, arriba, abajo, densidad.density) }
}

/** El vinilo chiquito con su anillo de avance. Cuando Rolo habla, el anillo es lo que lleva dicho y la etiqueta su voz. */
@Composable
private fun DiscoConAvance(state: PlayerState, velada: Boolean, sonando: Boolean) {
    val e = Onix.inicio
    val song = state.song ?: return
    val momento = rememberMomentoCruce(song)
    val progreso = progresoAnimado(state.durationMs, momento)
    val habla = Dj.habla?.takeIf { Dj.suena(state.mediaId) }
    val dicho = avanceHabla(habla)
    val kRolo by animateFloatAsState(if (habla != null) 1f else 0f, tween(600), label = "discoRolo")
    val tintaRolo by animateColorAsState(DJ.colorDe(habla?.tema).tinta, tween(500), label = "tintaDiscoRolo")
    Box(
        Modifier.fillMaxSize().graphicsLayer { shadowElevation = 8.dp.toPx(); shape = CircleShape; clip = true }.drawBehind {
            drawRect(e.alzada)
            val g = 3.dp.toPx()
            val caja = Size(size.width - g, size.height - g)
            drawCircle(e.texto.copy(alpha = 0.18f), (size.minDimension - g) / 2, style = Stroke(g))
            val va = if (kRolo > 0.5f) dicho() else progreso()
            if (va > 0f) drawArc(if (kRolo > 0.5f) tintaRolo else e.principal, -90f, 360f * va, false, Offset(g / 2, g / 2), caja, style = Stroke(g, cap = StrokeCap.Butt))
        },
        contentAlignment = Alignment.Center,
    ) {
        val giro = rememberGiro(sonando, 7_200)
        // Las barritas de su voz van justo donde está el hoyo.
        ViniloChico(58.dp, giro = { giro.floatValue }, hoyo = { 1f - kRolo }) { lado ->
            if (velada) Box(Modifier.fillMaxSize().background(ColoresGrimorio.veloVino), contentAlignment = Alignment.Center) { SellitoLacre(Modifier.size(lado * 0.8f)) }
            else PortadaDeEtiqueta(song, momento, lado)
            if (kRolo > 0.01f) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = kRolo; rotationZ = -giro.floatValue }.background(DJ.colorDe(habla?.tema).color), contentAlignment = Alignment.Center) {
                    BarrasVoz(listOf(6.dp, 12.dp, 16.dp, 10.dp, 6.dp), 2.dp, 2.dp, DJ.tinta, habla != null)
                }
            }
        }
    }
}

/** Un vinilo de cualquier tamaño chico: el acetato no se mueve y solo gira su [etiqueta] (recibe cuánto mide). */
@Composable
internal fun ViniloChico(lado: Dp, giro: () -> Float, modifier: Modifier = Modifier, hoyo: () -> Float = { 1f }, etiqueta: @Composable (Dp) -> Unit) {
    Box(
        modifier.size(lado).drawWithCache {
            val r = size.minDimension / 2
            val surcos = Brush.radialGradient(
                0f to TintasDisco.surco, 0.5f to TintasDisco.surco, 0.8f to TintasDisco.cresta, 1f to TintasDisco.surco,
                center = center(), radius = (r * 0.07f).coerceAtLeast(2.dp.toPx()), tileMode = TileMode.Repeated,
            )
            fun b(alfa: Float) = TintasDisco.brillo.copy(alpha = alfa)
            val luz = Brush.sweepGradient(
                0f to b(0f), 0.337f to b(0f), 0.427f to b(0.17f), 0.507f to b(0f), 0.867f to b(0f), 0.927f to b(0.22f), 0.997f to b(0f), 1f to b(0f), center = center(),
            )
            onDrawBehind {
                drawCircle(surcos, r)
                drawCircle(luz, r)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val centro = lado * 0.56f
        Box(Modifier.size(centro).graphicsLayer { rotationZ = giro(); shape = CircleShape; clip = true }, contentAlignment = Alignment.Center) { etiqueta(centro) }
        Box(Modifier.size((lado * 0.07f).coerceAtLeast(4.dp)).graphicsLayer { alpha = hoyo() }.clip(CircleShape).background(TintasDisco.surco))
    }
}

private fun androidx.compose.ui.draw.CacheDrawScope.center() = Offset(size.width / 2, size.height / 2)
