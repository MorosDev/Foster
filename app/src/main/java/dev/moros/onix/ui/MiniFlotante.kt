package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.EstiloBarra
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/*
 * El mini reproductor se puede mover (es solo de gusto, no cambia cómo suena nada):
 * 1. Acomodado (abajo): dentro de una caja invisible se mueve un poco y al soltarlo regresa solo, como liga.
 * 2. Si lo sacas de la caja (hacia arriba o muy a un lado) se vuelve una píldora chiquita (disco + play)
 *    que flota y dejas donde quieras.
 * 3. Si la sueltas pegada a un costado, se esconde: solo se asoma el disco girando. Tocarlo la vuelve a sacar.
 * 4. Si la regresas abajo (a la zona marcada) se vuelve a acomodar.
 */

/** De qué lado está escondida la píldora (o ninguno). */
enum class LadoOculto { IZQUIERDA, DERECHA }

private val ALTO_PILDORA = MedidasMini.capsulaAlto
private val ANCHO_PILDORA = MedidasMini.capsulaAncho
private val DISCO_OCULTO = 56.dp

/** El mini reproductor de siempre, con su caja invisible elástica. */
@Composable
fun MiniArrastrable(
    state: PlayerState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    /** Se sacó de la caja: [donde] = esquina de arriba a la izquierda (en pantalla) donde quedó. */
    onSacar: (donde: Offset) -> Unit,
    /** Viene de la píldora (la acomodaste abajo): entra chiquita y crece hasta su tamaño. */
    entrarCreciendo: Boolean = false,
    onEntro: () -> Unit = {},
    /** Suena una página del Grimorio (y ya saliste de él): el mini se transforma en la cápsula del Grimorio. */
    grimorio: Boolean = false,
    /** "Grimorio · 331" (de dónde suena). */
    grimorioTitulo: String = "",
    /** Página, verso y si va velada (para el anillo grabado y el lacre). */
    grimorioInfo: dev.moros.onix.grimorio.InfoMiniGrimorio? = null,
    barra: EstiloBarra = EstiloBarra.FUNDIDA,
) {
    val densidad = LocalDensity.current
    val haptico = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()
    val limX = with(densidad) { 40.dp.toPx() }
    val limArriba = with(densidad) { 64.dp.toPx() }
    val limAbajo = with(densidad) { 8.dp.toPx() }
    val salirArriba = with(densidad) { 160.dp.toPx() }
    val salirLado = with(densidad) { 200.dp.toPx() }
    val margen = with(densidad) { Offset(MedidasMini.margen.toPx(), (MedidasMini.margen + (MedidasMini.alto - MedidasMini.capsulaAlto) / 2).toPx()) }
    val anchoP = with(densidad) { ANCHO_PILDORA.toPx() }

    val desplazado = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    // 0 = mini normal, 1 = forma de píldora. Va siguiendo qué tan lejos lo jalas.
    val encogido = remember { Animatable(if (entrarCreciendo) 1f else 0f) }
    var crudo by remember { mutableStateOf(Offset.Zero) }
    var origen by remember { mutableStateOf(Offset.Zero) }
    var anchoCaja by remember { mutableStateOf(0f) }
    var avisado by remember { mutableStateOf(false) }
    val resorte = spring<Float>(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)

    LaunchedEffect(Unit) {
        if (entrarCreciendo) {
            encogido.animateTo(0f, resorte)
            onEntro()
        }
    }

    fun fuera(c: Offset) = c.y < -salirArriba || abs(c.x) > salirLado

    /** Qué tanto se ha alejado (0 dentro de la caja, 1 justo donde ya se sale). */
    fun avance(c: Offset): Float {
        val m = maxOf(-c.y / salirArriba, abs(c.x) / salirLado)
        return ((m - 0.25f) / 0.75f).coerceIn(0f, 1f)
    }

    // Dentro de la caja se mueve normal; pasando el borde cuesta más (como liga).
    fun liga(v: Float, lim: Float) = if (abs(v) <= lim) v else sign(v) * (lim + (abs(v) - lim) * 0.3f)

    Box(
        Modifier
            .onGloballyPositioned { origen = it.boundsInRoot().topLeft; anchoCaja = it.size.width.toFloat() }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { crudo = Offset.Zero; avisado = false },
                    onDrag = { cambio, d ->
                        cambio.consume()
                        crudo += d
                        // Vibra una vez al cruzar el borde: si sueltas ahí, se sale.
                        if (fuera(crudo) != avisado) {
                            avisado = fuera(crudo)
                            if (avisado) haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        val e = avance(crudo)
                        // Mientras más se encoge, más sigue a tu dedo (al principio, como liga).
                        val y = if (crudo.y < 0) liga(crudo.y, limArriba) else liga(crudo.y, limAbajo)
                        val ligado = Offset(liga(crudo.x, limX), y)
                        val mostrado = ligado + (crudo - ligado) * e
                        alcance.launch { desplazado.snapTo(mostrado) }
                        alcance.launch { encogido.snapTo(e) }
                    },
                    onDragEnd = {
                        if (fuera(crudo)) {
                            // Ya tiene forma de píldora: la píldora aparece exactamente donde está.
                            val centroX = origen.x + anchoCaja / 2 + crudo.x
                            val donde = Offset(centroX - anchoP / 2, origen.y + margen.y + crudo.y)
                            alcance.launch { desplazado.snapTo(Offset.Zero); encogido.snapTo(0f) }
                            onSacar(donde)
                        } else {
                            alcance.launch { desplazado.animateTo(Offset.Zero, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
                            alcance.launch { encogido.animateTo(0f, resorte) }
                        }
                    },
                    onDragCancel = {
                        alcance.launch { desplazado.animateTo(Offset.Zero, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
                        alcance.launch { encogido.animateTo(0f, resorte) }
                    },
                )
            },
    ) {
        // Transformación normal ↔ Grimorio: el mini se desvanece y se encoge un poco mientras la cápsula se abre
        // desde el centro. Al arrastrarlo para sacarlo SIGUE siendo la cápsula del Grimorio (antes volvía al mini normal
        // y destapaba el título de las veladas): se angosta a la píldora igual que el mini normal.
        val modo by androidx.compose.animation.core.animateFloatAsState(
            if (grimorio) 1f else 0f,
            androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            label = "modoGrimorio",
        )
        val g = modo
        val o = Onix.current
        // Sin fondo detrás: solo flota la barra; lo de atrás se ve.
        Box {
            Box(Modifier.graphicsLayer { alpha = 1f - g; val e = 1f - 0.05f * g; scaleX = e; scaleY = e }) {
                MiniBarraOnix(
                    state, onOpen = onOpen, onTogglePlay = onTogglePlay, onNext = onNext,
                    desplazamiento = { IntOffset(desplazado.value.x.roundToInt(), desplazado.value.y.roundToInt()) },
                    encogido = encogido.value,
                    barra = barra,
                )
            }
            if (g > 0.001f) {
                val song = state.song
                val dia = remember(grimorioTitulo) {
                    dev.moros.onix.playback.ModoGrimorio.fecha.value?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
                        ?: java.time.LocalDate.now()
                }
                val k = encogido.value.coerceIn(0f, 1f)
                val anchoCapsula = with(densidad) { MedidasMini.capsulaAncho.roundToPx() }
                Box(
                    Modifier.matchParentSize()
                        .padding(horizontal = MedidasMini.margen, vertical = MedidasMini.margen),
                    contentAlignment = Alignment.Center,
                ) {
                Box(
                    Modifier
                        .offset { IntOffset(desplazado.value.x.roundToInt(), desplazado.value.y.roundToInt()) }
                        // Mientras lo jalas se angosta hasta el ancho de la píldora (como MiniBarraOnix).
                        .layout { medible, restr ->
                            val w = (restr.maxWidth + (anchoCapsula - restr.maxWidth) * k).toInt()
                                .coerceIn(minOf(anchoCapsula, restr.maxWidth), restr.maxWidth)
                            val colocable = medible.measure(restr.copy(minWidth = w, maxWidth = w))
                            layout(restr.maxWidth, colocable.height) { colocable.place((restr.maxWidth - w) / 2, 0) }
                        }
                        .graphicsLayer {
                            alpha = g
                            // Se abre desde el centro RECORTANDO (no estirando: escalar la deformaba): la cápsula ya
                            // mide su ancho completo y solo se va destapando de en medio hacia las orillas.
                            clip = true
                            shape = DestaparDelCentro(0.55f + 0.45f * g)
                        },
                ) {
                    dev.moros.onix.grimorio.CapsulaGrimorio(
                        dia = dia,
                        song = song,
                        titulo = song?.title.orEmpty(),
                        subtitulo = song?.artist?.takeIf { it.isNotBlank() } ?: grimorioTitulo,
                        sonando = state.isPlaying,
                        durationMs = state.durationMs,
                        conProgreso = true,
                        onPlay = onTogglePlay,
                        onCentro = onOpen,
                        alto = (64f - 8f * k).dp,
                        info = grimorioInfo,
                        onSiguiente = onNext,
                        compacta = k > 0.6f,
                    )
                }
                }
            }
        }
    }
}

/**
 * La cápsula flotante (o el disco escondido en un costado). Ocupa toda la pantalla pero solo
 * toma los toques que caen sobre ella; lo demás pasa a la app de abajo.
 * Un dedo la mueve; dos dedos sobre ella la pellizcan: crece con los dedos y pasando [UMBRAL_PELLIZCO] abre el grande.
 */
@Composable
fun MiniFlotante(
    state: PlayerState,
    x: Float,
    y: Float,
    oculto: LadoOculto?,
    onMover: (x: Float, y: Float, oculto: LadoOculto?) -> Unit,
    onAcomodar: () -> Unit,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    /** El pellizco terminó de abrir la "pantalla": mostrar el grande sin deslizarlo desde abajo. */
    onAbrirPorPellizco: () -> Unit = onOpen,
    /** Suena una página del Grimorio: la píldora se viste de Grimorio. */
    grimorio: Boolean = false,
    grimorioInfo: dev.moros.onix.grimorio.InfoMiniGrimorio? = null,
) {
    val o = Onix.current
    val p = o.palette
    val song = state.song ?: return
    val densidad = LocalDensity.current
    val haptico = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancho = constraints.maxWidth.toFloat()
        val alto = constraints.maxHeight.toFloat()
        val anchoP = with(densidad) { ANCHO_PILDORA.toPx() }
        val altoP = with(densidad) { ALTO_PILDORA.toPx() }
        val disco = with(densidad) { DISCO_OCULTO.toPx() }
        val borde = with(densidad) { 16.dp.toPx() }
        val abajo = WindowInsets.navigationBars.getBottom(densidad).toFloat()
        // La zona para acomodarla: donde va la mini barra, arriba de las pestañas.
        val zonaArriba = alto - abajo - with(densidad) { (ALTO_BARRA_PESTANAS + MedidasMini.espacio + 24.dp).toPx() }
        val arribaMin = with(densidad) { 48.dp.toPx() }

        val pos = remember { Animatable(Offset(x, y), Offset.VectorConverter) }
        // Avance del pellizco: 0 = cápsula; 1 = la "pantalla" del reproductor grande ya cubre todo.
        val avance = remember { Animatable(0f) }
        var arrastrando by remember { mutableStateOf(false) }
        var enZona by remember { mutableStateOf(false) }
        var listo by remember { mutableStateOf(false) }
        LaunchedEffect(x, y) { if (!arrastrando) pos.animateTo(Offset(x, y), spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) }

        // Zona para acomodarla (solo se ve mientras arrastras).
        if (arrastrando) {
            val forma = RoundedCornerShape(16.dp)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = with(densidad) { abajo.toDp() } + ALTO_BARRA_PESTANAS + MedidasMini.margen)
                    .padding(horizontal = MedidasMini.margen)
                    .fillMaxWidth()
                    .height(MedidasMini.alto)
                    .alpha(if (enZona) 1f else 0.6f)
                    .border(1.dp, if (enZona) p.textSecondary else p.border, forma),
                contentAlignment = Alignment.Center,
            ) {
                OnixText(if (enZona) "Suelta para acomodarla" else "Tráela aquí para acomodarla", size = o.text(13), color = p.textSecondary)
            }
        }

        val escondida = oculto != null && !arrastrando

        fun soltar() {
            arrastrando = false
            val c = pos.value
            val yy = c.y.coerceIn(arribaMin, zonaArriba - altoP)
            if (enZona) {
                enZona = false
                onAcomodar()
            } else {
                // Pegada a un costado: se esconde y solo se asoma el disco.
                val (tx, lado) = when {
                    c.x < borde -> -disco / 2 to LadoOculto.IZQUIERDA
                    c.x + anchoP > ancho - borde -> ancho - disco / 2 to LadoOculto.DERECHA
                    else -> c.x.coerceIn(borde, ancho - anchoP - borde) to null
                }
                onMover(tx, yy, lado)
                alcance.launch { pos.animateTo(Offset(tx, yy), spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) }
            }
        }

        fun tocar() {
            if (oculto != null) {
                // Tocar el disco escondido saca la cápsula otra vez, junto al mismo costado.
                val sx = if (oculto == LadoOculto.IZQUIERDA) borde else ancho - anchoP - borde
                onMover(sx, pos.value.y, null)
            } else {
                onOpen()
            }
        }

        // Un solo elemento (escondida o cápsula) para que el arrastre no se corte al cambiar de forma.
        Box(
            Modifier
                .offset { IntOffset(pos.value.x.roundToInt(), pos.value.y.roundToInt()) }
                .then(if (escondida) Modifier.size(DISCO_OCULTO) else Modifier.size(ANCHO_PILDORA, ALTO_PILDORA))
                .pointerInput(ancho, alto, oculto) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var arrastre = false
                        var pellizco = false
                        var d0 = 1f
                        var zoom = 1f
                        var recorrido = Offset.Zero
                        var tocadoPorHijo = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            val activos = ev.changes.filter { it.pressed }
                            if (activos.isEmpty()) {
                                tocadoPorHijo = ev.changes.any { it.isConsumed }
                                break
                            }
                            if (activos.size >= 2) {
                                // Las posiciones son de esta caja, que NO se escala (la escala va adentro), así que la
                                // distancia entre los dedos es real.
                                val d = (activos[0].position - activos[1].position).getDistance()
                                if (!pellizco) {
                                    pellizco = true
                                    d0 = d.coerceAtLeast(1f)
                                }
                                zoom = (d / d0).coerceIn(0.85f, 2.4f)
                                val ahora = zoom > UMBRAL_PELLIZCO
                                if (ahora && !listo) haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                                listo = ahora
                                alcance.launch { avance.snapTo(((zoom - 1f) / (UMBRAL_PELLIZCO - 1f)).coerceIn(0f, 1f)) }
                                ev.changes.forEach { it.consume() }
                            } else if (!pellizco) {
                                val c = activos[0]
                                val delta = c.positionChange()
                                recorrido += delta
                                if (!arrastre && recorrido.getDistance() > viewConfiguration.touchSlop) {
                                    arrastre = true
                                    arrastrando = true
                                }
                                if (arrastre) {
                                    c.consume()
                                    val nueva = pos.value + delta
                                    val ahoraEnZona = nueva.y + altoP / 2 > zonaArriba
                                    if (ahoraEnZona && !enZona) haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                                    enZona = ahoraEnZona
                                    alcance.launch { pos.snapTo(nueva) }
                                }
                            }
                        }
                        when {
                            pellizco -> {
                                val abrir = zoom > UMBRAL_PELLIZCO
                                listo = false
                                if (arrastre) { enZona = false; soltar() }
                                if (abrir) {
                                    // Termina de abrirse la pantalla y "pum": el reproductor grande encima.
                                    alcance.launch {
                                        avance.animateTo(1f, androidx.compose.animation.core.tween(200))
                                        onAbrirPorPellizco()
                                        kotlinx.coroutines.delay(500)
                                        avance.snapTo(0f)
                                    }
                                } else {
                                    alcance.launch { avance.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) }
                                }
                            }
                            arrastre -> soltar()
                            !tocadoPorHijo -> tocar()
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // La cápsula se desvanece mientras se abre la pantalla del grande.
            Box(Modifier.graphicsLayer { alpha = (1f - avance.value * 1.6f).coerceIn(0f, 1f) }) {
                if (escondida) {
                    Disco(song, girando = state.isPlaying, vueltaMs = 9000, size = DISCO_OCULTO)
                } else {
                    if (grimorio) {
                        dev.moros.onix.grimorio.CapsulaGrimorio(
                            dia = java.time.LocalDate.now(),
                            song = song,
                            titulo = song.title,
                            subtitulo = song.artist,
                            sonando = state.isPlaying || state.reintentoPendiente,
                            durationMs = state.durationMs,
                            conProgreso = true,
                            onPlay = onTogglePlay,
                            onCentro = null,
                            modifier = Modifier.width(ANCHO_PILDORA),
                            alto = ALTO_PILDORA,
                            info = grimorioInfo,
                            compacta = true,
                            listo = listo,
                        )
                    } else {
                        CapsulaOnix(state, onTogglePlay = onTogglePlay, onNext = onNext, listo = listo)
                    }
                }
            }
        }

        // La "pantalla" del reproductor grande que se va abriendo desde la cápsula con el pellizco:
        // nace del tamaño de la cápsula y crece a toda la pantalla, con el fondo del grande (portada desenfocada + tono).
        if (avance.value > 0f) {
            PantallaAbriendose(song, avance.value, desde = pos.value, anchoCapsula = anchoP, altoCapsula = altoP, ancho = ancho, alto = alto)
        }
    }
}

@Composable
internal fun PantallaAbriendose(
    song: dev.moros.onix.data.Song,
    avance: Float,
    desde: Offset,
    anchoCapsula: Float,
    altoCapsula: Float,
    ancho: Float,
    alto: Float,
) {
    val densidad = LocalDensity.current
    val tono = tonoMini(song)
    val arte = dev.moros.onix.data.rememberArtwork(song.uri, 120.dp)
    // Curva suave: arranca lento con los dedos y se acelera al final.
    val k = avance * avance * (3f - 2f * avance)
    val x = desde.x * (1f - k)
    val y = desde.y * (1f - k)
    val w = anchoCapsula + (ancho - anchoCapsula) * k
    val h = altoCapsula + (alto - altoCapsula) * k
    // El disco de abajo es un círculo; la mini y la cápsula tienen las esquinas de siempre.
    val esquina = if (anchoCapsula == altoCapsula) anchoCapsula / 2f else with(densidad) { 28.dp.toPx() }
    val radio = with(densidad) { (esquina * (1f - k)).toDp() }
    val forma = RoundedCornerShape(radio)
    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(densidad) { w.toDp() }, with(densidad) { h.toDp() })
            .graphicsLayer { alpha = (avance * 2.5f).coerceAtMost(1f); shape = forma; clip = true }
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(tono.luz, tono.fondo, Onix.reproductor.base))),
    ) {
        // La portada desenfocada, como el fondo del grande (el desenfoque solo se ve en Android 12+).
        if (arte != null) {
            androidx.compose.foundation.Image(
                arte, null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(40.dp).graphicsLayer { alpha = 0.45f * k },
            )
        }
        // Velo gris que se aclara hacia el final: "una pantalla expandiéndose".
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f * (1f - k))))
    }
}

/** Qué tanto hay que abrir los dedos (veces el tamaño) para que la cápsula abra el reproductor grande. */
private const val UMBRAL_PELLIZCO = 1.6f

/** Un rectángulo redondo de [fraccion] del ancho, centrado: para destapar la cápsula del Grimorio desde en medio. */
private class DestaparDelCentro(private val fraccion: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val w = size.width * fraccion
        val izq = (size.width - w) / 2f
        val r = size.height / 2f
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(izq, 0f, izq + w, size.height, androidx.compose.ui.geometry.CornerRadius(r)),
        )
    }
}
