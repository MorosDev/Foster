package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.Dj
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.DJ
import dev.moros.onix.theme.colorDe
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.EstiloBarra
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import dev.moros.onix.theme.TonoMini
import dev.moros.onix.theme.miniDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Reproductores chicos:
 * - Mini barra: flota sin franja detrás, 8 dp a los lados, tono de la portada con luz suave, portada cuadrada con
 *   barritas mientras suena, play sin círculo, ⏭ y barra delgada abajo.
 * - Cápsula (la flotante): 232 × 56, disco que gira con el progreso como anillo, título que corre, play y ⏭.
 */

/** Medidas de los reproductores chicos (dp). */
internal object MedidasMini {
    val alto = 64.dp
    val margen = 8.dp
    /** Lo que ocupa la mini barra sobre el contenido (alto + margen arriba y abajo). */
    val espacio = 80.dp
    val capsulaAncho = 232.dp
    val capsulaAlto = 56.dp
}

/** El fondo de la mini barra y la cápsula, con el color de la portada (cambia suave con la canción). */
@Composable
internal fun tonoMini(song: Song?): TonoMini {
    val chica = rememberArtwork(song?.uri, 48.dp)
    val color by produceState<Color?>(null, chica) {
        val img = chica
        value = if (img == null) null else withContext(Dispatchers.Default) { colorDominante(img) }
    }
    val meta = Onix.reproductor.miniDe(color)
    val fondo by animateColorAsState(meta.fondo, tween(600), label = "fondoMini")
    val luz by animateColorAsState(meta.luz, tween(600), label = "luzMini")
    return TonoMini(fondo, luz)
}

/** Fondo con luz suave: el tono, y desde la esquina de arriba a la izquierda un brillo del mismo color. */
internal fun Modifier.fondoConLuz(t: TonoMini): Modifier = drawBehind {
    drawRect(t.fondo)
    drawRect(
        Brush.radialGradient(
            listOf(t.luz, t.luz.copy(alpha = 0f)),
            center = Offset(size.width * 0.08f, 0f),
            radius = size.width * 0.62f,
        ),
    )
}

/** Tres barritas de ecualizador (de mentiras: no escuchan el audio) que bailan mientras suena. En pausa se quedan bajitas. */
@Composable
internal fun BarritasSonando(sonando: Boolean, modifier: Modifier = Modifier, alto: Dp = 12.dp, color: Color = Color.White) {
    val ritmos = listOf(900, 600, 750)
    // En modo ligero se quedan quietas a distintas alturas: siguen diciendo "suena" sin pedir un cuadro tras otro.
    val quietas = listOf(0.55f, 0.9f, 0.7f)
    val alturas = ritmos.mapIndexed { i, ms ->
        cicloInfinito(
            0.25f, 1f,
            infiniteRepeatable(tween(ms, delayMillis = i * 90, easing = LinearEasing), RepeatMode.Reverse),
            label = "barra$i",
            quieto = quietas[i],
            cuadros = 20,
        )
    }
    val fuerza by animateFloatAsState(if (sonando) 1f else 0f, tween(300), label = "fuerza")
    Canvas(modifier.size(width = 15.dp, height = alto)) {
        val ancho = 3.dp.toPx()
        val hueco = 3.dp.toPx()
        alturas.forEachIndexed { i, a ->
            val h = size.height * (0.3f + (a.value - 0.3f) * fuerza).coerceIn(0.2f, 1f)
            val x = i * (ancho + hueco)
            drawRoundRect(
                color,
                topLeft = Offset(x, size.height - h),
                size = androidx.compose.ui.geometry.Size(ancho, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(ancho / 2),
            )
        }
    }
}

/** El avance de la canción (0..1), con el relevo de la barra mientras dos se mezclan. */
@Composable
internal fun progresoAnimado(durationMs: Long, momento: MomentoCruce? = null): () -> Float {
    val p = rememberAvance(durationMs)
    return {
        val k = momento?.takeIf { it.cruce.duracionMs > 0 }?.relevoBarra ?: 0f
        if (k <= 0f || momento == null) p.floatValue
        else p.floatValue + ((momento.posicionNueva / momento.cruce.duracionMs).toFloat().coerceIn(0f, 1f) - p.floatValue) * k
    }
}

/** Portada cuadrada (radio 8) con las barritas abajo mientras suena; al cambiar de canción entra deslizándose. */
@Composable
private fun PortadaMini(song: Song, sonando: Boolean, lado: Dp, radio: Dp, momento: MomentoCruce? = null) {
    val cruce = vistaCrucePara(song)
    val art = rememberArtwork(song.uri, 120.dp)
    val entrada = remember { Animatable(1f) }
    LaunchedEffect(song.id) {
        entrada.snapTo(0f)
        entrada.animateTo(1f, tween(450, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val forma = RoundedCornerShape(radio)
    val carrusel = !cruceQuieto
    // Las dos encimadas mientras se mezclan: la nueva se asoma por detrás y en el golpe pasa enfrente.
    Box(Modifier.size(lado)) {
    if (momento != null) {
        Box(
            Modifier.fillMaxSize().zIndex(if (momento.cambiada || !carrusel) 2f else 0f).graphicsLayer {
                val x = momento.escena(carrusel, chica = true).entra
                translationX = x.x * size.width
                scaleX = x.escala; scaleY = x.escala
                rotationZ = x.giro; rotationY = x.vuelta
                alpha = x.alfa
            }.clip(forma).background(Onix.reproductor.hueco),
            contentAlignment = Alignment.BottomCenter,
        ) {
            ArteEntranteAutomix(momento.cruce, 120.dp, alfa = { 1f })
            PieDeBarritas(sonando, lado)
        }
    }
    Box(
        Modifier
            .size(lado)
            .zIndex(1f)
            .graphicsLayer {
                val x = momento?.escena(carrusel, chica = true)?.sale
                if (x != null) {
                    translationX = x.x * size.width
                    scaleX = x.escala; scaleY = x.escala
                    rotationZ = x.giro; rotationY = x.vuelta
                    alpha = x.alfa
                    return@graphicsLayer
                }
                val fase = if (cruce != null) 1f else entrada.value
                alpha = fase
                translationX = (1f - fase) * 16.dp.toPx()
                val s = 0.9f + 0.1f * fase
                scaleX = s; scaleY = s
            }
            .clip(forma)
            .background(Onix.reproductor.hueco),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (art != null) {
            androidx.compose.foundation.Image(art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            OnixText(dev.moros.onix.data.inicial(song.title), size = Onix.current.text(16), color = Onix.reproductor.tenue, modifier = Modifier.align(Alignment.Center))
        }
        if (momento == null) ArteEntranteAutomix(cruce?.takeIf { it.plan == null || it.mezcla == 1f }, 120.dp)
        PieDeBarritas(sonando, lado)
    }
    }
}

/** Sombra abajo para que las barritas se vean en cualquier portada. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.PieDeBarritas(sonando: Boolean, lado: Dp) {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(lado / 2).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA000000)))))
    BarritasSonando(sonando, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
}

/** Play/pausa sin círculo (como el reproductor grande). */
@Composable
private fun PlayMini(sonando: Boolean, caja: Dp, icono: Dp, onClick: () -> Unit) {
    Box(Modifier.size(caja).tocableHundido(onClick, 0.85f), contentAlignment = Alignment.Center) {
        Icon(
            if (sonando) IconosRepro.pausa else IconosRepro.play,
            if (sonando) "Pausar" else "Reproducir",
            tint = Onix.reproductor.tinta,
            modifier = Modifier.size(icono),
        )
    }
}

@Composable
private fun SiguienteMini(caja: Dp, icono: Dp, onClick: () -> Unit) {
    Box(Modifier.size(caja).tocableHundido(onClick, 0.85f), contentAlignment = Alignment.Center) {
        Icon(IconosRepro.siguiente, "Siguiente", tint = Onix.reproductor.tinta, modifier = Modifier.size(icono))
    }
}

/**
 * La mini barra. [encogido] (0..1) la va volviendo cápsula mientras la jalas para sacarla: se angosta a 232, baja a
 * 56 de alto, se redondea y el artista y la barra se desvanecen (sin brincos al soltarla).
 */
@Composable
internal fun MiniBarraOnix(
    state: PlayerState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    desplazamiento: (androidx.compose.ui.unit.Density.() -> androidx.compose.ui.unit.IntOffset)? = null,
    encogido: Float = 0f,
    /** Con qué barra va: dentro de un bloque que ya tiene su color, su propio fondo solo aparece al jalarla para sacarla. */
    barra: EstiloBarra = EstiloBarra.FUNDIDA,
) = ConLetraElegida {
    val e = Onix.reproductor
    val o = Onix.current
    val song = state.song ?: return@ConLetraElegida
    val tono = tonoMini(song)
    val k = encogido.coerceIn(0f, 1f)
    val enCapsula = barra == EstiloBarra.CAPSULA
    val suelta = if (enCapsula || barra == EstiloBarra.UNA_PIEZA) (k * 4f).coerceAtMost(1f) else 1f
    fun entre(a: Float, b: Float) = a + (b - a) * k
    // En la cápsula la portada sigue la curva del bloque, que le queda a 8 dp.
    val radioPortada = entre(if (enCapsula) 20f else 8f, 20f).dp
    val forma = RoundedCornerShape(entre(16f, 28f).dp)
    val anchoCapsula = with(androidx.compose.ui.platform.LocalDensity.current) { MedidasMini.capsulaAncho.roundToPx() }
    val sonando = state.isPlaying || state.reintentoPendiente
    val momento = rememberMomentoCruce(song)
    val colorSalto = rememberColorDeSalto(momento)
    val progreso = progresoAnimado(state.durationMs, momento)
    val nueva = momento?.takeIf { it.cambiada && it.cruce.saliente == state.mediaId }?.cruce
    val porEntrar = momento?.takeIf { it.avisa && !it.cambiada }?.cruce?.titulo?.takeIf { it.isNotBlank() }
    // Rolo (el DJ) hablando: su cuadro en vez de la portada, "Rolo / está hablando" y la raya se llena con lo que dice.
    val hablaRolo = Dj.habla?.takeIf { Dj.suena(state.mediaId) }
    var ultimaRolo by remember { androidx.compose.runtime.mutableStateOf(hablaRolo) }
    if (hablaRolo != null) ultimaRolo = hablaRolo
    val kRolo by animateFloatAsState(if (hablaRolo != null) 1f else 0f, tween(600), label = "miniRolo")
    val avanceRolo = avanceHabla(hablaRolo)
    // La tinta de Rolo es clara (vive en lo oscuro): en un mini claro se usa el color lleno del bloque, más hondo.
    val tintaRolo = DJ.colorDe(ultimaRolo?.tema).let { if (e.claro) androidx.compose.ui.graphics.lerp(it.color, e.tinta, 0.4f) else it.tinta }

    Box(Modifier.fillMaxWidth().height(MedidasMini.espacio).padding(MedidasMini.margen), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .then(if (desplazamiento != null) Modifier.offset(desplazamiento) else Modifier)
                .layout { medible, restr ->
                    val w = (restr.maxWidth + (anchoCapsula - restr.maxWidth) * k).toInt().coerceIn(minOf(anchoCapsula, restr.maxWidth), restr.maxWidth)
                    val colocable = medible.measure(restr.copy(minWidth = w, maxWidth = w))
                    layout(restr.maxWidth, colocable.height) { colocable.place((restr.maxWidth - w) / 2, 0) }
                }
                .height(entre(64f, 56f).dp)
                .graphicsLayer { shadowElevation = 8.dp.toPx() * suelta; shape = forma; clip = true }
                .then(if (suelta > 0f) Modifier.fondoConLuz(TonoMini(tono.fondo.copy(alpha = suelta), tono.luz.copy(alpha = suelta))) else Modifier)
                .estelaDeSalto(momento, e.tinta, e.claro, onda = false, color = colorSalto)
                .border(1.dp, e.tinta.copy(alpha = 0.10f * suelta), forma)
                .clickableSinOnda(onOpen),
        ) {
            Row(
                Modifier.fillMaxSize().padding(start = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.graphicsLayer { alpha = 1f - kRolo }) {
                        PortadaMini(song, sonando, lado = entre(48f, 40f).dp, radio = radioPortada, momento = momento)
                    }
                    if (kRolo > 0.01f) {
                        CuadroRolo(
                            ultimaRolo?.tema, lado = entre(48f, 40f).dp, radio = radioPortada, activo = hablaRolo != null,
                            modifier = Modifier.graphicsLayer { alpha = kRolo },
                        )
                    }
                }
                Spacer(Modifier.width(entre(12f, 8f).dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = 1f - kRolo }) {
                        OnixText(nueva?.titulo ?: song.title, size = o.text(14), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                        if (song.artist.isNotBlank() && k < 0.6f) {
                            OnixText(
                                nueva?.artista ?: porEntrar?.let { momento.aviso(it) } ?: song.artist, size = o.text(12), color = e.tenue, align = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = (1f - k * 2f).coerceIn(0f, 1f) },
                            )
                        }
                    }
                    if (kRolo > 0.01f) {
                        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = kRolo }) {
                            OnixText(Dj.NOMBRE, size = o.text(14), color = e.tinta, weight = FontWeight.ExtraBold, align = TextAlign.Start,
                                numerosFijos = false, modifier = Modifier.fillMaxWidth())
                            if (k < 0.6f) {
                                OnixText(
                                    "está hablando" + (ultimaRolo?.bloque?.let { " · $it" } ?: ""), size = o.text(12), color = tintaRolo,
                                    weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false,
                                    modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = (1f - k * 2f).coerceIn(0f, 1f) },
                                )
                            }
                        }
                    }
                }
                PlayMini(sonando, caja = 40.dp, icono = 28.dp, onClick = onTogglePlay)
                SiguienteMini(caja = 40.dp, icono = 24.dp, onClick = onNext)
            }
            // Barra de avance: la tinta sobre riel translúcido, 2 dp, abajo. En la cápsula va debajo del nombre: de orilla a
            // orilla la partiría en dos y, encogida, se saldría por la curva.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = if (enCapsula) 68.dp else 16.dp, end = if (enCapsula) 24.dp else 16.dp, bottom = 4.dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .graphicsLayer { alpha = 1f - k }
                    .drawBehind {
                        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                        drawRoundRect(e.tinta.copy(alpha = 0.2f), cornerRadius = r)
                        // Mientras Rolo habla, la raya es lo que lleva dicho (del color del bloque).
                        val p = if (kRolo > 0.5f) avanceRolo() else progreso()
                        drawRoundRect(
                            androidx.compose.ui.graphics.lerp(e.tinta, tintaRolo, kRolo),
                            size = size.copy(width = size.width * p), cornerRadius = r,
                        )
                    },
            )
        }
    }
}

/** El contenido de la cápsula flotante: disco con anillo de avance, título que corre, play y ⏭. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CapsulaOnix(
    state: PlayerState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    /** El pellizco ya pasó el umbral: si sueltas, se abre (se marca la orilla). */
    listo: Boolean = false,
) = ConLetraElegida {
    val e = Onix.reproductor
    val o = Onix.current
    val song = state.song ?: return@ConLetraElegida
    val tono = tonoMini(song)
    val forma = RoundedCornerShape(28.dp)
    val sonando = state.isPlaying || state.reintentoPendiente
    val momento = rememberMomentoCruce(song)
    val nueva = momento?.takeIf { it.cambiada && it.cruce.saliente == state.mediaId }?.cruce
    val colorSalto = rememberColorDeSalto(momento)
    val progreso = progresoAnimado(state.durationMs, momento)
    Box(
        Modifier
            .size(MedidasMini.capsulaAncho, MedidasMini.capsulaAlto)
            .graphicsLayer { shadowElevation = 8.dp.toPx(); shape = forma; clip = true }
            .fondoConLuz(tono)
            .estelaDeSalto(momento, e.tinta, e.claro, onda = false, color = colorSalto)
            .border(if (listo) 2.dp else 1.dp, e.tinta.copy(alpha = if (listo) 0.8f else 0.14f), forma),
    ) {
        Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // Disco de 40 que gira, con el avance como anillo alrededor (radio 22, trazo 2).
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp).graphicsLayer { rotationZ = if (cruceQuieto) 0f else momento?.escena(carrusel = false)?.giroDisco ?: 0f }) {
                    Disco(song, girando = sonando, vueltaMs = 9000, size = 36.dp)
                    if (momento != null) ArteEntranteAutomix(
                        momento.cruce, 36.dp, Modifier.fillMaxSize().graphicsLayer { alpha = momento.escena(carrusel = false).entra.alfa }.clip(androidx.compose.foundation.shape.CircleShape),
                        alfa = { 1f },
                    )
                }
                Canvas(Modifier.fillMaxSize()) {
                    val trazo = 2.dp.toPx()
                    val inset = trazo / 2
                    val caja = androidx.compose.ui.geometry.Size(size.width - trazo, size.height - trazo)
                    drawArc(e.tinta.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), caja, style = Stroke(trazo))
                    drawArc(e.tinta, -90f, 360f * progreso(), false, Offset(inset, inset), caja, style = Stroke(trazo, cap = StrokeCap.Round))
                }
            }
            Spacer(Modifier.width(8.dp))
            OnixText(
                nueva?.titulo ?: song.title, size = o.text(14), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start,
                modifier = Modifier.weight(1f).then(
                    if (LocalTapado.current) Modifier
                    else Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 2000),
                ),
                maxLines = 1,
                numerosFijos = false,
            )
            PlayMini(sonando, caja = 36.dp, icono = 24.dp, onClick = onTogglePlay)
            SiguienteMini(caja = 32.dp, icono = 20.dp, onClick = onNext)
        }
    }
}

/**
 * Pellizcar hacia adentro con dos dedos en el reproductor grande lo cierra haciendo el camino INVERSO de abrirlo
 * desde la cápsula: el grande se desvanece mientras la
 * "pantalla" (fondo del grande con velo gris) se achica con los dedos hacia [destino] (la cápsula o la mini barra).
 * Si lo sueltas pasada la mitad, termina de meterse despacio (~500 ms) y se cierra; si no, regresa.
 * Escucha antes que la pantalla (pase Initial) pero solo se queda con los toques cuando hay dos dedos.
 */
@Composable
internal fun CerrarConPellizco(
    song: Song?,
    /** Dónde termina, en px dentro de esta caja (que ocupa toda la pantalla), según su tamaño. */
    destino: (ancho: Float, alto: Float) -> androidx.compose.ui.geometry.Rect,
    onCerrar: () -> Unit,
    /** true mientras el pellizco va encogiendo el reproductor: ya se asoma lo de abajo y debe dibujarse. */
    onDestapando: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val avance = remember { Animatable(0f) }
    val destapando by androidx.compose.runtime.rememberUpdatedState(onDestapando)
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { avance.value > 0f }.collect { destapando(it) }
    }
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    val haptico = androidx.compose.ui.platform.LocalHapticFeedback.current
    val cerrar by androidx.compose.runtime.rememberUpdatedState(onCerrar)
    var tam by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { tam = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var pellizco = false
                    var d0 = 1f
                    var aviso = false
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val activos = ev.changes.filter { it.pressed }
                        if (activos.isEmpty()) break
                        if (activos.size >= 2) {
                            val d = (activos[0].position - activos[1].position).getDistance()
                            if (!pellizco) { pellizco = true; d0 = d.coerceAtLeast(1f) }
                            // Cerrar los dedos a la mitad (0.5×) = todo el camino hasta la mini.
                            val a = ((1f - d / d0) / 0.5f).coerceIn(0f, 1f)
                            val ahora = a > 0.5f
                            if (ahora && !aviso) haptico.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            aviso = ahora
                            alcance.launch { avance.snapTo(a) }
                            ev.changes.forEach { it.consume() }
                        } else if (pellizco) {
                            // Quedó un dedo: que no lo tome la pantalla como deslizar.
                            ev.changes.forEach { it.consume() }
                        }
                    }
                    if (pellizco) {
                        if (avance.value > 0.5f) {
                            alcance.launch {
                                val falta = 1f - avance.value
                                avance.animateTo(1f, tween((200 + 600 * falta).toInt(), easing = androidx.compose.animation.core.FastOutSlowInEasing))
                                cerrar()
                                kotlinx.coroutines.delay(400)
                                avance.snapTo(0f)
                            }
                        } else {
                            alcance.launch { avance.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 400f)) }
                        }
                    }
                }
            },
    ) {
        val a = avance.value
        Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = (1f - a * 1.8f).coerceIn(0f, 1f)
            val s = 1f - 0.06f * a
            scaleX = s; scaleY = s
        }) { content() }
        if (a > 0f && song != null && tam.width > 0) {
            val w = tam.width.toFloat()
            val h = tam.height.toFloat()
            val r = destino(w, h)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = (a * 3f).coerceAtMost(1f) }) {
                PantallaAbriendose(song, 1f - a, desde = r.topLeft, anchoCapsula = r.width, altoCapsula = r.height, ancho = w, alto = h)
            }
        }
    }
}
