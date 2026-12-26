package dev.moros.onix.grimorio

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Letras
import dev.moros.onix.ui.marcada
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.LocalPosicion
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Gotica
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.IconosRepro
import dev.moros.onix.ui.cicloInfinito
import dev.moros.onix.ui.MedirCuadros
import dev.moros.onix.ui.rememberGiro
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.PlayerActions
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.colorDominante
import dev.moros.onix.ui.tocableHundido
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val C = ColoresGrimorio

/**
 * EL SELLO: el reproductor grande del Grimorio. Fondo dinámico con la portada (como el predeterminado) pero con traje de Grimorio: velo vino en las
 * orillas, grano de papel y una luz de vela que respira. La portada es un sello redondo; alrededor, un anillo grabado
 * (página, verso, artista, fecha) que gira MUY lento y se para en pausa. Al cambiar de canción el sello se estampa.
 * Una canción por descubrir suena con lacre encima y el título en tinta corrida: cuando el servicio la cuenta como
 * escuchada (30 s) el lacre se agrieta y salta. Tocar el sello = la letra de tinta. Abajo, la línea "Sigue" se jala
 * (o se toca) y abre la página. Sin aleatorio: la página suena en su orden.
 */
@Composable
fun ReproductorSello(
    state: PlayerState,
    pagina: PaginaGrimorio,
    porId: Map<Long, Song>,
    liked: Boolean,
    remota: Boolean,
    descargada: Boolean,
    actions: PlayerActions,
    onClose: () -> Unit,
    onMenu: () -> Unit,
    onAgregarAPlaylist: (() -> Unit)?,
    onCompartir: (() -> Unit)?,
    onDescargar: () -> Unit,
    onCancion: (Song) -> Unit,
) {
    dev.moros.onix.theme.IconosDelSistemaClaros()
    MedirCuadros("Grimorio")
    var verLetra by remember { mutableStateOf(false) }
    var verCola by remember { mutableStateOf(false) }
    BackHandler {
        when {
            verCola -> verCola = false
            verLetra -> verLetra = false
            else -> onClose()
        }
    }
    val song = state.song
    val pares = remember(pagina, porId) { Grimorio.resolver(pagina, porId) }
    val i = song?.let { s -> pares.indexOfFirst { it.second.id == s.id } } ?: -1
    val n = pares.size
    // Si la canción no se encontró en la lista (p. ej. aún se resuelve), se busca por su clave: nunca se destapa por error.
    val clave = pares.getOrNull(i)?.first?.clave ?: song?.let { Grimorio.claveDeCancion(pagina, it) }
    val velada = clave != null && clave !in pagina.escuchadas
    val sigue = if (i >= 0) pares.getOrNull(i + 1) else null
    val sigueVelada = sigue != null && sigue.first.clave !in pagina.escuchadas
    val t by animateFloatAsState(if (verLetra) 1f else 0f, tween(500, easing = FastOutSlowInEasing), label = "letra")
    val artista = Grimorio.sinRepetidos(pagina.artista?.takeUnless { dev.moros.onix.data.esCifra(it) } ?: song?.artist.orEmpty()).substringBefore(",")
    val anillo = "· PÁGINA ${romano(pagina.numero)} · VERSO ${if (i >= 0) romano(i + 1) else "—"} DE ${romano(n)} · " +
        "${artista.uppercase()} · ${pagina.dia.format(java.time.format.DateTimeFormatter.ofPattern("d 'DE' MMMM", java.util.Locale("es", "MX"))).uppercase()} "

    Box(Modifier.fillMaxSize().background(C.baseSello).clickableSinOnda {}) {
        FondoSello(song)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonSello(IconosRepro.minimizar, "Bajar el reproductor", onClose)
                OnixText("PÁGINA ${pagina.numero}", size = 11.sp, color = C.tintaTenue, letterSpacing = 3.sp, modifier = Modifier.weight(1f))
                BotonSello(IconosRepro.menu, "Más opciones", onMenu)
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    // El sello va ARRIBA y los datos justo debajo; el aire que sobre queda abajo, antes de "Sigue"
                    // (si no, los botones quedan muy pegados abajo). ~360 dp = lo que miden los datos.
                    val lado = minOf(maxWidth * 0.74f, maxHeight - 8.dp - 360.dp, 304.dp).coerceAtLeast(120.dp)
                    // En la letra el sello se encoge a 88 dp y sube hasta arriba.
                    val chico = MINI_SELLO / lado
                    val subir = lado / 2 - MINI_SELLO / 2
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        SelloSonando(
                            song = song,
                            sonando = state.isPlaying,
                            velada = velada,
                            anillo = anillo,
                            modifier = Modifier
                                .size(lado)
                                .graphicsLayer {
                                    val e = 1f + (chico - 1f) * t
                                    scaleX = e; scaleY = e
                                    translationY = -subir.toPx() * t
                                }
                                .clickableSinOnda { verLetra = !verLetra },
                        )
                        Spacer(Modifier.height(8.dp))
                        DatosSello(
                            song = song, i = i, n = n, velada = velada, durationMs = state.durationMs, sonando = state.isPlaying,
                            liked = liked, remota = remota, descargada = descargada, actions = actions,
                            onAgregarAPlaylist = onAgregarAPlaylist, onCompartir = onCompartir, onDescargar = onDescargar,
                            modifier = Modifier.graphicsLayer { alpha = 1f - t; translationY = 48.dp.toPx() * t },
                        )
                    }
                }
                if (verLetra || t > 0f) {
                    Column(Modifier.fillMaxSize().graphicsLayer { alpha = t }.clickableSinOnda {}) {
                        // Arriba queda el sello chico: tocarlo regresa.
                        Box(Modifier.fillMaxWidth().height(MINI_SELLO + 16.dp).clickableSinOnda { verLetra = false })
                        if (i >= 0) OnixText("${romano(i + 1)} · ${romano(n)}", size = 13.sp, color = C.rojoVivo, letterSpacing = 3.sp, fontOverride = ImFellEnglish, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        if (velada) Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                            LineaDeTinta(160.dp, 0.5f)
                        } else OnixText(
                            song?.title.orEmpty(), size = 20.sp, color = C.tinta, fontOverride = ImFellEnglish, numerosFijos = false,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        LetraTinta(
                            song = song,
                            velada = velada,
                            cargar = verLetra,
                            onIrA = { ms -> if (state.durationMs > 0) actions.onSeek((ms.toFloat() / state.durationMs).coerceIn(0f, 1f)) },
                            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp),
                        )
                    }
                }
            }
            PieSello(sigue?.second, if (i >= 0) i + 2 else 0, sigueVelada) { verCola = true }
        }

        // La página (la cola): sube desde abajo con el tono de la portada.
        AnimatedVisibility(verCola, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(C.negro.copy(alpha = 0.45f)).clickableSinOnda { verCola = false })
        }
        AnimatedVisibility(
            verCola,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it },
            exit = slideOutVertically(tween(320, easing = FastOutSlowInEasing)) { it },
        ) {
            ColaSello(state, pagina, pares, i, artista, onCancion = onCancion, onCerrar = { verCola = false })
        }
    }
}

private val MINI_SELLO = 88.dp

// ───────────────────────── Fondo ─────────────────────────

/** La portada desenfocada (se funde al cambiar) + velo vino en las orillas, luz de vela detrás del sello y grano. */
@Composable
private fun FondoSello(song: Song?) {
    val chica = rememberArtwork(song?.uri, 48.dp)
    val luz by cicloInfinito(0.7f, 1f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), "luz", quieto = 0.85f)
    val grano = remember { granoDePapel() }
    val pincel = remember(grano) { ShaderBrush(ImageShader(grano, TileMode.Repeated, TileMode.Repeated)) }
    Box(Modifier.fillMaxSize()) {
        Crossfade(targetState = chica, animationSpec = tween(1200), label = "fondo") { img ->
            if (img != null) {
                Image(
                    img, null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }
                        .blur(56.dp, BlurredEdgeTreatment.Rectangle),
                )
            }
        }
        // La vela es lo único que se mueve: va en su propia capa y solo cambia su fuerza. Los velos y el grano, quietos en la
        // suya, no se vuelven a pintar a pantalla completa con cada parpadeo.
        Box(Modifier.fillMaxSize().background(C.negro.copy(alpha = 0.4f)))
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = luz }.drawBehind {
                val cv = Offset(size.width / 2, size.height * 0.32f)
                val rv = size.width * 0.62f
                drawCircle(Brush.radialGradient(listOf(C.vela.copy(alpha = 0.16f), Color.Transparent), center = cv, radius = rv), rv, cv)
            },
        )
        Box(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0f to Color.Transparent, 0.4f to Color.Transparent, 0.8f to C.veloVino.copy(alpha = 0.8f), 1f to C.baseSello,
                        center = Offset(size.width / 2, size.height * 0.35f), radius = size.height * 0.75f,
                    ),
                )
                drawRect(Brush.verticalGradient(0.45f to Color.Transparent, 0.8f to C.baseSello.copy(alpha = 0.85f), 1f to C.baseSello))
                drawRect(pincel, alpha = 0.07f)
            },
        )
    }
}

/** Grano de papel: 128×128 puntitos grises al azar (siempre los mismos), repetido como mosaico. */
internal fun granoDePapel(): ImageBitmap = GRANO

/**
 * Se hace una sola vez: son miles de números al azar, y cada pantalla que lo usa lo volvía a hacer justo al abrirse. La
 * app lo pide de fondo al arrancar para que ya esté.
 */
private val GRANO: ImageBitmap by lazy {
    val lado = 128
    val azar = java.util.Random(7)
    val px = IntArray(lado * lado) {
        val v = azar.nextInt(256)
        val a = azar.nextInt(110)
        (a shl 24) or (v shl 16) or (v shl 8) or v
    }
    Bitmap.createBitmap(px, lado, lado, Bitmap.Config.ARGB_8888).asImageBitmap()
}

// ───────────────────────── El sello ─────────────────────────

@Composable
private fun SelloSonando(song: Song?, sonando: Boolean, velada: Boolean, anillo: String, modifier: Modifier) {
    // El anillo gira (48 s por vuelta) y se queda donde iba al pausar (o al prenderse el modo ligero).
    val giro = rememberGiro(sonando, 48_000)
    // Estampa al cambiar de canción: baja, rebota y suelta una onda roja.
    val estampa = remember { Animatable(1f) }
    val onda = remember { Animatable(1f) }
    val primera = remember { booleanArrayOf(true) }
    LaunchedEffect(song?.id) {
        if (primera[0]) { primera[0] = false; return@LaunchedEffect }
        launch {
            onda.snapTo(0f)
            delay(220)
            onda.animateTo(1f, tween(800, easing = LinearOutSlowInEasing))
        }
        estampa.snapTo(1.14f)
        estampa.animateTo(0.95f, tween(280, easing = FastOutSlowInEasing))
        estampa.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
    }
    val medidor = rememberTextMeasurer()
    val letras = remember(anillo, medidor) {
        val estilo = TextStyle(
            fontFamily = ImFellEnglish, fontSize = 13.sp, color = C.tinta.copy(alpha = 0.9f),
            shadow = androidx.compose.ui.graphics.Shadow(C.negro.copy(alpha = 0.6f), Offset(0f, 1f), 6f),
        )
        anillo.map { medidor.measure(it.toString(), estilo) }
    }

    BoxWithConstraints(modifier) {
        val margen = maxWidth * (34f / 300f)
        Canvas(Modifier.fillMaxSize().girando(giro)) {
            val c = center
            val r = size.minDimension / 2f * (138f / 150f)
            val circ = (2 * PI * r).toFloat()
            val anchos = letras.map { it.size.width.toFloat() }
            val total = anchos.sum()
            // Si el texto no llena la vuelta se reparte el aire; si se pasa, se encoge.
            val escala = if (total > circ) circ / total else 1f
            val hueco = if (total >= circ) 0f else (circ - total) / letras.size.coerceAtLeast(1)
            var recorrido = 0f
            letras.forEachIndexed { k, l ->
                val w = anchos[k] * escala
                val angulo = (recorrido + w / 2f) / circ * 360f
                rotate(angulo, c) {
                    scale(escala, Offset(c.x, c.y - r)) {
                        drawText(l, topLeft = Offset(c.x - anchos[k] / 2f, c.y - r - l.size.height / 2f))
                    }
                }
                recorrido += w + hueco
            }
        }
        Box(Modifier.fillMaxSize().padding(margen).graphicsLayer { scaleX = estampa.value; scaleY = estampa.value }) {
            Box(Modifier.fillMaxSize().shadow(24.dp, CircleShape).clip(CircleShape).background(C.vinoOscuro)) {
                val arte = rememberArtwork(song?.uri, 320.dp)
                Crossfade(targetState = arte, animationSpec = tween(250), label = "sello") { a ->
                    if (a != null) Image(a, song?.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(C.baseSello.copy(alpha = 0.8f), r + 2.5.dp.toPx(), style = Stroke(5.dp.toPx()))
                drawCircle(C.lacre.copy(alpha = 0.6f), r + 5.5.dp.toPx(), style = Stroke(1.dp.toPx()))
            }
            LacreSobre(song?.id, velada, Modifier.fillMaxSize())
        }
        Canvas(Modifier.fillMaxSize().padding(margen)) {
            val f = onda.value
            if (f < 1f) drawCircle(C.rojoVivo.copy(alpha = 0.8f * (1f - f)), size.minDimension / 2f * (0.98f + 0.34f * f), style = Stroke(2.dp.toPx()))
        }
    }
}

/** Grietas del lacre (en un círculo de 232): un tajo de arriba abajo y tres ramas. */
private val GRIETAS = listOf(
    listOf(116f to 30f, 108f to 70f, 124f to 96f, 104f to 130f, 118f to 168f, 110f to 204f),
    listOf(124f to 96f, 168f to 84f, 200f to 104f),
    listOf(104f to 130f, 62f to 140f, 34f to 122f),
    listOf(118f to 168f, 156f to 176f, 186f to 160f),
)

/**
 * El lacre encima de una canción por descubrir. Cuando deja de estar velada (el servicio ya la contó), se agrieta,
 * se abre y salta en pedacitos. Si la canción ya estaba revelada al llegar, no aparece.
 */
@Composable
private fun LacreSobre(clave: Any?, velada: Boolean, modifier: Modifier) {
    var visible by remember(clave) { mutableStateOf(velada) }
    val grieta = remember(clave) { Animatable(0f) }
    val fuera = remember(clave) { Animatable(0f) }
    val haptico = LocalHapticFeedback.current
    LaunchedEffect(clave, velada) {
        if (velada) {
            visible = true
            grieta.snapTo(0f)
            fuera.snapTo(0f)
        } else if (visible) {
            grieta.animateTo(1f, tween(450, easing = FastOutLinearInEasing))
            haptico.performHapticFeedback(HapticFeedbackType.LongPress)
            fuera.animateTo(1f, tween(600, easing = LinearOutSlowInEasing))
            visible = false
        }
    }
    if (!visible) return
    val letra = letraDelLacre(108.dp)
    val chispas = remember(clave) { List(10) { k -> (k / 10f) * 2f * PI.toFloat() + (Math.random() * 0.4).toFloat() to (0.55f + Math.random().toFloat() * 0.3f) } }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { val f = fuera.value; alpha = 1f - f; scaleX = 1f + 0.18f * f; scaleY = 1f + 0.18f * f }) {
            val r = size.minDimension / 2f
            val c = center
            drawCircle(Brush.radialGradient(listOf(C.lacreClaro, C.lacre, C.lacreOscuro), center = Offset(c.x - r * 0.24f, c.y - r * 0.4f), radius = r * 1.5f), r, c)
            drawCircle(C.lacreHundido.copy(alpha = 0.8f), r * 0.62f, c, style = Stroke(2.dp.toPx()))
            drawCircle(C.tinta.copy(alpha = 0.13f), r * 0.62f, Offset(c.x, c.y + 1.5.dp.toPx()), style = Stroke(1.dp.toPx()))
            val k = size.minDimension / 232.dp.toPx()
            scale(k, c) { drawText(letra, topLeft = Offset(c.x - letra.size.width / 2f, c.y - letra.size.height / 2f)) }
            val g = grieta.value
            if (g > 0f) {
                val u = size.minDimension / 232f
                GRIETAS.forEach { puntos ->
                    val p = Path().apply {
                        puntos.forEachIndexed { j, (x, y) -> if (j == 0) moveTo(x * u, y * u) else lineTo(x * u, y * u) }
                    }
                    val medida = PathMeasure().apply { setPath(p, false) }
                    val tramo = Path()
                    medida.getSegment(0f, medida.length * g, tramo, true)
                    drawPath(tramo, C.grieta, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
        // Los pedacitos que saltan (fuera del círculo, sin el desvanecido del lacre).
        Canvas(Modifier.fillMaxSize()) {
            val f = fuera.value
            if (f <= 0f || f >= 1f) return@Canvas
            val r = size.minDimension / 2f
            chispas.forEach { (a, lejos) ->
                val d = r * lejos * (0.3f + 1.2f * f)
                val p = Offset(center.x + cos(a) * d, center.y + sin(a) * d + r * 0.25f * f * f)
                drawOval(C.lacre.copy(alpha = 1f - f), topLeft = p - Offset(7.dp.toPx(), 5.dp.toPx()), size = Size(14.dp.toPx(), 10.dp.toPx()))
            }
        }
    }
}

/** La F de Foster grabada en el lacre. En dp y no en sp: con la letra del celular muy grande se saldría de su aro. */
@Composable
private fun letraDelLacre(tam: Dp): TextLayoutResult {
    val medidor = rememberTextMeasurer(1)
    val sp = with(LocalDensity.current) { tam.toSp() }
    return remember(medidor, sp) { medidor.measure("F", TextStyle(fontFamily = Gotica, fontSize = sp, color = C.lacreHundido)) }
}

/** El sellito de lacre: marca una canción que aún no se revela (en la página y en su cola). */
@Composable
fun SellitoLacre(modifier: Modifier) {
    val letra = letraDelLacre(13.dp)
    Canvas(modifier) {
        val u = size.minDimension / 32f
        val c = center
        val borde = Path().apply {
            for (k in 0..72) {
                val a = k / 72.0 * 2 * PI
                val rr = 13.5 + 0.9 * sin(a * 7) + 0.45 * sin(a * 10 + 1)
                val x = c.x + (rr * cos(a)).toFloat() * u
                val y = c.y + (rr * sin(a)).toFloat() * u
                if (k == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(borde, Brush.radialGradient(listOf(C.lacreClaro, C.lacre, C.lacreOscuro), center = Offset(c.x - 2f * u, c.y - 3.5f * u), radius = 16f * u))
        drawCircle(C.lacreHundido.copy(alpha = 0.8f), 8.6f * u, c, style = Stroke(1.2f * u))
        drawCircle(C.tinta.copy(alpha = 0.13f), 8.6f * u, Offset(c.x, c.y + 0.6f * u), style = Stroke(0.8f * u))
        val k = size.minDimension / 32.dp.toPx()
        scale(k, c) { drawText(letra, topLeft = Offset(c.x - letra.size.width / 2f, c.y - letra.size.height / 2f)) }
    }
}

/** Una línea de tinta ondulada: va donde iría el título de una canción que aún no se revela. */
@Composable
fun LineaDeTinta(ancho: Dp, fuerza: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.size(ancho, 10.dp)) {
        val y = size.height / 2f
        val paso = 6.dp.toPx()
        val ola = 2.2.dp.toPx()
        val p = Path()
        var x = 2.dp.toPx()
        p.moveTo(x, y)
        while (x < size.width - 2.dp.toPx()) {
            p.quadraticTo(x + paso / 2f, y + sin(x / density * 0.7f) * ola, x + paso, y)
            x += paso
        }
        drawPath(p, C.tinta.copy(alpha = fuerza), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ───────────────────────── Datos y controles ─────────────────────────

@Composable
private fun DatosSello(
    song: Song?,
    i: Int,
    n: Int,
    velada: Boolean,
    durationMs: Long,
    sonando: Boolean,
    liked: Boolean,
    remota: Boolean,
    descargada: Boolean,
    actions: PlayerActions,
    onAgregarAPlaylist: (() -> Unit)?,
    onCompartir: (() -> Unit)?,
    onDescargar: () -> Unit,
    modifier: Modifier,
) {
    // Velada = líneas de tinta, SIN el texto real (con desenfoque se alcanzaba a leer). Al cambiar de canción el velo
    // es inmediato; solo al revelarse (sonó 30 s) el título aparece despacio sobre la tinta.
    val revelado = remember(song?.id) { Animatable(if (velada) 0f else 1f) }
    LaunchedEffect(song?.id, velada) { if (velada) revelado.snapTo(0f) else revelado.animateTo(1f, tween(900)) }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (i >= 0) OnixText("${romano(i + 1)} · ${romano(n)}", size = 15.sp, color = C.rojoVivo, letterSpacing = 3.sp, fontOverride = ImFellEnglish)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (!velada) Column(
                Modifier.fillMaxWidth().graphicsLayer { alpha = revelado.value },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OnixText(song?.title.orEmpty(), size = 32.sp, color = C.tinta, fontOverride = ImFellEnglish, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                OnixText(Grimorio.sinRepetidos(song?.artist.orEmpty()), size = 15.sp, color = C.tintaTenue, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
            if (revelado.value < 1f) Column(
                Modifier.graphicsLayer { alpha = 1f - revelado.value }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LineaDeTinta(200.dp, 0.55f)
                LineaDeTinta(112.dp, 0.25f)
            }
        }
        Spacer(Modifier.height(16.dp))
        BarraSello(durationMs, marca = velada, onSeek = actions.onSeek)
        Tiempos(durationMs)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            BotonSello(IconosRepro.anterior, "Anterior", actions.onPrevious, tam = 36.dp, caja = 56.dp)
            PlaySello(sonando, actions.onTogglePlay)
            BotonSello(IconosRepro.siguiente, "Siguiente", actions.onNext, tam = 36.dp, caja = 56.dp)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            onAgregarAPlaylist?.let { BotonSello(IconosRepro.aPlaylist, "Agregar a una playlist", it, tinte = C.tintaTenue) }
            when {
                !remota -> CorazonSello(liked, actions.onToggleFavorite)
                descargada -> BotonSello(IconosRepro.descargada, "Ya la tienes", {}, tinte = C.tintaTenue)
                else -> BotonSello(IconosRepro.descargar, "Descargar", onDescargar, tinte = C.tintaTenue)
            }
            onCompartir?.let { BotonSello(IconosRepro.compartir, "Compartir", it, tinte = C.tintaTenue) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** La barra: blanca sobre riel tenue; mientras la canción no se revela, una rayita roja en los 30 s (ahí cuenta). */
@Composable
private fun BarraSello(durationMs: Long, marca: Boolean, onSeek: (Float) -> Unit) {
    val pos by LocalPosicion.current.collectAsState()
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val real = if (durationMs > 0) (pos.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(durationMs) {
                detectTapGestures { p -> if (durationMs > 0) onSeek((p.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { p -> if (durationMs > 0) arrastre = (p.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { arrastre?.let(onSeek); arrastre = null },
                    onDragCancel = { arrastre = null },
                ) { cambio, _ ->
                    if (arrastre != null) {
                        cambio.consume()
                        arrastre = (cambio.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
            }
            .drawBehind {
                val f = arrastre ?: real
                val y = size.height / 2f
                val h = (if (arrastre != null) 8 else 4).dp.toPx()
                drawRoundRect(C.tinta.copy(alpha = 0.15f), Offset(0f, y - h / 2f), Size(size.width, h), CornerRadius(h / 2f))
                drawRoundRect(C.tinta, Offset(0f, y - h / 2f), Size(size.width * f, h), CornerRadius(h / 2f))
                if (marca && durationMs > 30_000L) {
                    val x = size.width * 30_000f / durationMs
                    drawRoundRect(C.rojoVivo, Offset(x - 1.dp.toPx(), y - 5.dp.toPx()), Size(2.dp.toPx(), 10.dp.toPx()), CornerRadius(1.dp.toPx()))
                }
            },
    )
}

@Composable
private fun Tiempos(durationMs: Long) {
    val pos by LocalPosicion.current.collectAsState()
    fun f(ms: Long): String { val s = ms / 1000; return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        OnixText(f(pos), size = 12.sp, color = C.tintaTenue)
        OnixText(if (durationMs > 0) f(durationMs) else "", size = 12.sp, color = C.tintaTenue)
    }
}

/** Play/pausa blanco y sin círculo, como el predeterminado (el rojo fijo no combina con el fondo de la portada). */
@Composable
private fun PlaySello(sonando: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(72.dp).tocableHundido(onClick, 0.88f), contentAlignment = Alignment.Center) {
        Icon(if (sonando) IconosRepro.pausa else IconosRepro.play, if (sonando) "Pausa" else "Reproducir", tint = C.tinta, modifier = Modifier.size(52.dp))
    }
}

@Composable
private fun CorazonSello(liked: Boolean, onClick: () -> Unit) {
    val escala = remember { Animatable(1f) }
    val primera = remember { booleanArrayOf(true) }
    LaunchedEffect(liked) {
        if (primera[0]) { primera[0] = false; return@LaunchedEffect }
        if (liked) {
            escala.animateTo(1.35f, tween(120))
            escala.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
        }
    }
    Box(Modifier.size(48.dp).tocableHundido(onClick, 0.85f), contentAlignment = Alignment.Center) {
        Icon(
            if (liked) IconosRepro.corazon else IconosRepro.corazonLinea, if (liked) "Quitar de favoritas" else "Favorita",
            tint = if (liked) C.corazon else C.tintaTenue,
            modifier = Modifier.size(24.dp).graphicsLayer { scaleX = escala.value; scaleY = escala.value },
        )
    }
}

@Composable
private fun BotonSello(icono: ImageVector, etiqueta: String, onClick: () -> Unit, tam: Dp = 24.dp, caja: Dp = 48.dp, tinte: Color = C.tinta) {
    Box(Modifier.size(caja).tocableHundido(onClick, 0.85f), contentAlignment = Alignment.Center) {
        Icon(icono, etiqueta, tint = tinte, modifier = Modifier.size(tam))
    }
}

// ───────────────────────── Pie: "Sigue" (abre la página) ─────────────────────────

@Composable
private fun PieSello(sigue: Song?, numero: Int, velada: Boolean, onAbrir: () -> Unit) {
    var jalon by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clickableSinOnda(onAbrir)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { jalon = 0f },
                    onDragEnd = { if (jalon < -24.dp.toPx()) onAbrir() },
                ) { cambio, d -> cambio.consume(); jalon += d }
            },
    ) {
        Spacer(Modifier.height(8.dp))
        Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(C.tinta.copy(alpha = 0.25f)))
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, C.tinta.copy(alpha = 0.16f), C.tinta.copy(alpha = 0.16f), Color.Transparent))),
        )
        Row(Modifier.fillMaxWidth().weight(1f).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (sigue != null && velada) {
                SellitoLacre(Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
            }
            OnixText(if (sigue != null) "SIGUE" else "LA PÁGINA", size = 10.sp, color = C.tintaTenue, letterSpacing = 3.sp)
            Spacer(Modifier.width(12.dp))
            OnixText(
                when {
                    sigue == null -> "Esta es la última"
                    velada -> "Verso ${romano(numero)} · se revela al sonar"
                    else -> sigue.title + Grimorio.sinRepetidos(sigue.artist).let { a -> if (a.isNotBlank()) " · $a" else "" }
                },
                size = 13.sp, color = if (sigue != null && !velada) C.tinta else C.tintaTenue, align = TextAlign.Start, numerosFijos = false,
                modifier = Modifier.weight(1f),
            )
            Icon(IconosRepro.subir, "Ver la página", tint = C.tintaTenue, modifier = Modifier.padding(horizontal = 12.dp).size(24.dp))
        }
    }
}

// ───────────────────────── La página (su cola) ─────────────────────────

@Composable
private fun ColaSello(
    state: PlayerState,
    pagina: PaginaGrimorio,
    pares: List<Pair<EntradaGrimorio, Song>>,
    actual: Int,
    artista: String,
    onCancion: (Song) -> Unit,
    onCerrar: () -> Unit,
) {
    val chica = rememberArtwork(state.song?.uri, 48.dp)
    val dominante by produceState<Color?>(null, chica) {
        val img = chica
        value = if (img == null) null else withContext(Dispatchers.Default) { colorDominante(img) }
    }
    val tono by animateColorAsState(dominante?.let { lerp(C.baseSello, it, 0.3f) } ?: C.superficie5, tween(700), label = "tono")
    val reveladas = pares.count { it.first.clave in pagina.escuchadas }
    var jalon by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.8f)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Brush.verticalGradient(listOf(tono, C.baseSello)))
            .clickableSinOnda {}
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(
            Modifier.fillMaxWidth().pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { jalon = 0f },
                    onDragEnd = { if (jalon > 40.dp.toPx()) onCerrar() },
                ) { cambio, d -> cambio.consume(); jalon += d }
            },
        ) {
            Box(Modifier.fillMaxWidth().height(24.dp).clickableSinOnda(onCerrar), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(C.tinta.copy(alpha = 0.25f)))
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
                OnixText("La página", size = 28.sp, color = C.tinta, fontOverride = ImFellEnglish, align = TextAlign.Start)
                Spacer(Modifier.height(4.dp))
                OnixText(
                    listOf(artista, "$reveladas de ${pares.size} reveladas").filter { it.isNotBlank() }.joinToString(" · "),
                    size = 13.sp, color = C.tintaTenue, align = TextAlign.Start, numerosFijos = false,
                )
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(pares, key = { k, _ -> k }) { k, (e, s) ->
                FilaSello(
                    i = k, e = e, s = s,
                    revelada = e.clave in pagina.escuchadas,
                    sonando = k == actual,
                    reproduciendo = state.isPlaying,
                ) { onCancion(s) }
            }
        }
    }
}

@Composable
private fun FilaSello(i: Int, e: EntradaGrimorio, s: Song, revelada: Boolean, sonando: Boolean, reproduciendo: Boolean, onClick: () -> Unit) {
    val segundos = if (e.duracion > 0) e.duracion.toLong() else s.durationMs / 1000
    val duracion = if (segundos > 0) "${segundos / 60}:${(segundos % 60).toString().padStart(2, '0')}" else ""
    Row(
        Modifier.fillMaxWidth().height(64.dp)
            .background(if (sonando) C.rojoVivo.copy(alpha = 0.08f) else Color.Transparent)
            .clickableSinOnda(onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnixText(romano(i + 1), size = 18.sp, color = if (sonando) C.rojoVivo else C.tintaTenue, fontOverride = ImFellEnglish, modifier = Modifier.width(32.dp))
        Spacer(Modifier.width(16.dp))
        if (revelada) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OnixText(s.title, size = 15.sp, color = C.tinta, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f, fill = false))
                    if (sonando) { Spacer(Modifier.width(8.dp)); Barritas(reproduciendo) }
                }
                OnixText(Grimorio.sinRepetidos(s.artist), size = 13.sp, color = C.tintaTenue, align = TextAlign.Start, numerosFijos = false)
            }
        } else {
            SellitoLacre(Modifier.size(32.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                LineaDeTinta((110 + (i * 23) % 50).dp, if (sonando) 0.5f else 0.28f)
                Spacer(Modifier.height(8.dp))
                LineaDeTinta(70.dp, 0.16f)
            }
        }
        Spacer(Modifier.width(8.dp))
        OnixText(if (sonando && !revelada) "sonando" else duracion, size = 13.sp, color = if (sonando) C.rojoVivo else C.tintaApagada, numerosFijos = false)
    }
}

@Composable
private fun Barritas(sonando: Boolean) {
    val f by cicloInfinito(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse), "f", quieto = 0.6f)
    Canvas(Modifier.size(12.dp)) {
        val w = 2.dp.toPx()
        for (k in 0 until 3) {
            val fase = if (sonando) ((f + k * 0.33f) % 1f) else 0.25f
            val h = size.height * (0.25f + 0.75f * fase)
            drawRect(C.rojoVivo, Offset(k * 4.dp.toPx(), size.height - h), Size(w, h))
        }
    }
}

// ───────────────────────── Letra de tinta ─────────────────────────

/**
 * La letra del Sello: centrada en IM Fell. El verso que suena se extiende como tinta desde el centro; los ya
 * cantados quedan en sepia (tinta seca) y los que vienen casi no se ven; los lejanos se desvanecen más. Mientras la
 * canción no se revela, tampoco su letra.
 */
@Composable
private fun LetraTinta(song: Song?, velada: Boolean, cargar: Boolean, onIrA: (Long) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val intento by Letras.intento.collectAsState()
    val red by dev.moros.onix.data.EstadoRed.hay.collectAsState()
    val letra by produceState(song?.let { Letras.enMemoria(it) }, song?.id, cargar, intento, red) {
        value = song?.let { Letras.enMemoria(it) }
        if (value == null && cargar && song != null) value = Letras.de(context, song)
    }
    Box(modifier) {
        if (velada) {
            AvisoLetra("La letra se revela junto con la canción")
            return@Box
        }
        dev.moros.onix.ui.LetraConTraduccion(song, letra, C.tinta) { l ->
            when (l) {
                null -> AvisoLetra("Buscando la letra…")
                is Letras.Letra.Sincronizada -> VersosTinta(l.lineas, onIrA)
                is Letras.Letra.Simple -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 24.dp)) {
                    OnixText(l.texto, size = 20.sp, color = C.tinta.copy(alpha = 0.85f), fontOverride = ImFellEnglish, maxLines = Int.MAX_VALUE, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                }
                Letras.Letra.Instrumental -> AvisoLetra("Instrumental: aquí no se canta")
                Letras.Letra.NoHay -> AvisoLetra("Esta canción no trae letra")
                Letras.Letra.NoSePudo -> AvisoLetra(if (red) "No se pudo buscar la letra" else "Sin conexión: la letra llegará cuando vuelva")
            }
        }
    }
}

@Composable
private fun AvisoLetra(texto: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        OnixText(texto, size = 18.sp, color = C.tintaTenue, fontOverride = ImFellEnglish, maxLines = 2, numerosFijos = false)
    }
}

@Composable
private fun VersosTinta(lineas: List<Letras.Linea>, onIrA: (Long) -> Unit) {
    // La posición llega cada medio segundo: solo se recompone cuando CAMBIA el verso, no en cada tic.
    val posicion = LocalPosicion.current.collectAsState()
    val actualEstado = remember(lineas) { androidx.compose.runtime.derivedStateOf { lineas.indexOfLast { it.ms <= posicion.value } } }
    val actual by actualEstado
    // Centro (y) de cada verso dentro de la columna; los versos no cambian de tamaño (resaltar es escala), así que
    // se miden una vez y el recorrido no "forcejea".
    val centros = remember(lineas) { FloatArray(lineas.size) }
    var medidos by remember(lineas) { mutableIntStateOf(0) }
    val desplazar = remember(lineas) { Animatable(0f) }
    val primera = remember(lineas) { booleanArrayOf(true) }
    // Si la mueves con el dedo, deja de seguir la canción; 4 s después de soltarla vuelve sola.
    var siguiendo by remember(lineas) { mutableStateOf(true) }
    var soltada by remember(lineas) { mutableIntStateOf(0) }
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(soltada) {
        if (soltada == 0) return@LaunchedEffect
        delay(4000)
        siguiendo = true
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, 0.16f to C.negro, 0.72f to C.negro, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        val ancla = constraints.maxHeight * 0.4f
        fun limite(v: Float): Float {
            if (lineas.isEmpty()) return v
            return v.coerceIn(ancla - centros[lineas.lastIndex], ancla - centros[0])
        }
        LaunchedEffect(actual, medidos, siguiendo) {
            if (lineas.isEmpty() || medidos == 0 || !siguiendo) return@LaunchedEffect
            val meta = ancla - centros[actual.coerceIn(0, lineas.lastIndex)]
            if (primera[0]) {
                primera[0] = false
                desplazar.snapTo(meta)
            } else {
                // Curva fija y corta (como Apple Music): arranca decidida y frena suave. El resorte lento de antes
                // iba "arrastrándose" detrás del verso y se sentía forzado.
                desplazar.animateTo(meta, tween(620, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)))
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                // La columna mide TODA la letra (no el alto de la caja): si no, los versos se cortan y los demás no salen.
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset { IntOffset(0, desplazar.value.roundToInt()) }
                .pointerInput(lineas) {
                    detectVerticalDragGestures(
                        onDragStart = { siguiendo = false },
                        onDragEnd = { soltada++ },
                        onDragCancel = { soltada++ },
                    ) { cambio, d ->
                        cambio.consume()
                        alcance.launch { desplazar.snapTo(limite(desplazar.value + d)) }
                    }
                },
        ) {
            lineas.forEachIndexed { k, linea ->
                VersoTinta(
                    linea.marcada(if (actual == k && siguiendo) posicion.value else null, C.tinta),
                    d = if (actual < 0) k + 1 else k - actual,
                    libre = !siguiendo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { c ->
                            val y = c.positionInParent().y + c.size.height / 2f
                            if (centros[k] != y) { centros[k] = y; medidos++ }
                        }
                        .clickableSinOnda { siguiendo = true; onIrA(linea.ms) },
                )
            }
        }
    }
}

@Composable
private fun VersoTinta(texto: androidx.compose.ui.text.AnnotatedString, d: Int, libre: Boolean, modifier: Modifier) {
    val ahora = d == 0
    val lejos = abs(d)
    // Sin desenfoque por verso (cada uno era una capa borrosa redibujada en cada cuadro y trababa el recorrido):
    // los lejanos solo se desvanecen más.
    val alfaMeta = when {
        ahora -> 1f
        libre -> 0.7f
        d < 0 -> (0.5f - 0.12f * (lejos - 1)).coerceAtLeast(0.14f)
        else -> (0.32f - 0.07f * (lejos - 1)).coerceAtLeast(0.1f)
    }
    val alfa by animateFloatAsState(alfaMeta, tween(500), label = "alfa")
    val color by animateColorAsState(if (d < 0) C.sepia else C.tinta, tween(500), label = "color")
    val escala by animateFloatAsState(if (ahora) 1.06f else 1f, tween(500, easing = FastOutSlowInEasing), label = "escala")
    // La tinta que se extiende desde el centro (solo el verso que entra): 0 = recién entra, 1 = ya completo.
    val tinta = remember { Animatable(1f) }
    LaunchedEffect(ahora) {
        if (ahora) {
            tinta.snapTo(0f)
            tinta.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        }
    }
    val extendiendo = ahora && tinta.value < 1f
    OnixText(
        texto, size = 24.sp, color = color, fontOverride = ImFellEnglish, maxLines = 6, align = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .graphicsLayer {
                scaleX = escala; scaleY = escala; alpha = alfa
                // Capa aparte solo mientras la tinta se extiende (para la máscara); después, nada extra.
                compositingStrategy = if (extendiendo) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent {
                drawContent()
                if (extendiendo) {
                    val r = size.maxDimension * (0.08f + 0.9f * tinta.value)
                    drawRect(
                        Brush.radialGradient(0f to C.negro, 0.65f to C.negro, 1f to Color.Transparent, center = center, radius = r),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    )
}
