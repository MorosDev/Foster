package dev.moros.onix.grimorio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.LocalPosicion
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.PlayerActions
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.tocableHundido
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** I, II, … (las canciones de la página). */
fun romano(n: Int): String {
    if (n <= 0) return ""
    val valores = intArrayOf(100, 90, 50, 40, 10, 9, 5, 4, 1)
    val letras = arrayOf("C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
    var r = n
    return buildString { valores.forEachIndexed { i, v -> while (r >= v) { append(letras[i]); r -= v } } }
}

private val ROJO = ColoresGrimorio.rojo

/**
 * El reproductor GRANDE del Grimorio (el de antes del Sello): fondo = arte del mes; la portada CUELGA desde
 * arriba (redonda abajo) con ondas sonoras encima y adentro "VI · XVIII", título y artista; alrededor de su parte de
 * abajo, la marca de reproducción (línea roja) con el ojo de Foster como punta (se arrastra para adelantar); abajo los
 * tiempos, los tres sellos de la canción (playlist, compartir, corazón o ⬇), anterior · play · siguiente y "Sigue en
 * la página" (abre su cola). Sin aleatorio ni repetir: la página suena tal cual.
 */
@Composable
fun ReproductorGrandeGrimorio(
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
    onAbrirCola: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val song = state.song
    val pares = remember(pagina, porId) { Grimorio.resolver(pagina, porId) }
    val ids = remember(pares) { pares.map { it.second.id } }
    val n = pares.size
    val i = song?.let { ids.indexOf(it.id) } ?: -1
    val siguiente = state.upNext.firstOrNull()?.song?.takeIf { s -> s.id in ids }
    val fondo = remember(pagina.fecha) { ArteGrimorio.paginas(context, pagina.dia) }
    var verLetra by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(ColoresGrimorio.fondo).clickableSinOnda {}) {
        PinturaGrimorio(fondo, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ColoresGrimorio.velo.copy(alpha = 0.6f), ColoresGrimorio.velo.copy(alpha = 0.7f), ColoresGrimorio.velo.copy(alpha = 0.82f), ColoresGrimorio.velo.copy(alpha = 0.9f)))))

        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
            val ancho = (maxWidth * 0.72f).coerceAtMost(340.dp)
            // Lo de abajo (tiempos, sellos, controles, "sigue") ocupa ~330 dp: la portada se estira con lo que sobra.
            val alto = (maxHeight - 360.dp).coerceIn(ancho * 1.1f, ancho * 2.1f)
            val margenArco = 18.dp
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(alto + margenArco + 14.dp)) {
                    // Tocar la portada = la letra (como en el reproductor normal); en la letra, "Portada" regresa.
                    androidx.compose.animation.AnimatedContent(verLetra, label = "letra") { letra ->
                        if (!letra) Box(Modifier.fillMaxSize()) {
                            // El arco va DEBAJO: su zona táctil cubre todo y si va encima se come el toque de la portada.
                            ArcoDeAvance(
                                duracionMs = state.durationMs,
                                centroY = alto - ancho / 2,
                                radio = ancho / 2 + margenArco,
                                onSeek = actions.onSeek,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Portada(song, state.isPlaying, ancho, alto, i, n, Modifier.align(Alignment.TopCenter).clickableSinOnda { verLetra = true })
                        } else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = 56.dp)) {
                            dev.moros.onix.theme.ConColoresDelGrimorio {
                                dev.moros.onix.ui.LetraVista(
                                    song,
                                    onIrA = { ms -> if (state.durationMs > 0) actions.onSeek((ms.toFloat() / state.durationMs).coerceIn(0f, 1f)) },
                                    modifier = Modifier.weight(1f).padding(horizontal = 24.dp),
                                )
                            }
                            Box(
                                Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).clip(RoundedCornerShape(20.dp))
                                    .border(1.dp, ColoresGrimorio.vinoBorde, RoundedCornerShape(20.dp)).tocableHundido({ verLetra = false }, 0.94f)
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                            ) { OnixText("Portada", size = 12.sp, color = ColoresGrimorio.texto) }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        BotonIcono(Icons.Filled.KeyboardArrowDown, "Bajar el reproductor", onClose)
                        BotonIcono(Icons.Filled.MoreVert, "Más opciones", onMenu)
                    }
                }
                Tiempos(state.durationMs, ancho + 24.dp)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Sello(Icons.AutoMirrored.Outlined.PlaylistAdd, "Agregar a una playlist", false, onAgregarAPlaylist)
                    Sello(Icons.Outlined.Share, "Compartir", false, onCompartir)
                    when {
                        !remota -> Sello(if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, "Favorita", liked, actions.onToggleFavorite, latir = true)
                        descargada -> Sello(Icons.Outlined.DownloadDone, "Ya la tienes", false, null)
                        else -> Sello(Icons.Outlined.Download, "Descargar", false, onDescargar)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    BotonIcono(Icons.Filled.SkipPrevious, "Anterior", actions.onPrevious, tam = 30.dp)
                    PlayGrande(state.isPlaying, actions.onTogglePlay)
                    BotonIcono(Icons.Filled.SkipNext, "Siguiente", actions.onNext, tam = 30.dp)
                }
                Spacer(Modifier.weight(1f))
                // La siguiente se ve solo si ya la escuchaste; si no, va velada (no se destapa antes de sonar).
                val siguienteVelada = siguiente?.let { s -> pares.firstOrNull { it.second.id == s.id }?.first?.clave !in pagina.escuchadas } ?: false
                SigueEnLaPagina(siguiente, siguiente?.let { ids.indexOf(it.id) + 1 } ?: 0, n, siguienteVelada, onAbrirCola)
            }
        }
    }
}

/** La portada colgada: pegada arriba, redonda abajo, con las ondas y el título adentro. */
@Composable
private fun Portada(song: Song?, sonando: Boolean, ancho: Dp, alto: Dp, i: Int, n: Int, modifier: Modifier) {
    val forma = RoundedCornerShape(bottomStart = ancho / 2, bottomEnd = ancho / 2)
    Box(modifier.width(ancho).height(alto).clip(forma).background(Brush.radialGradient(listOf(ColoresGrimorio.vinoBorde, ColoresGrimorio.fondo2)))) {
        val arte = rememberArtwork(song?.uri, ancho)
        if (arte != null) Image(arte, song?.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Ondas(sonando, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to ColoresGrimorio.fondo.copy(alpha = 0.9f))))
        Column(
            Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = ancho * 0.16f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (i >= 0) OnixText("${romano(i + 1)} · ${romano(n)}", size = 10.sp, color = ColoresGrimorio.textoSuave, letterSpacing = 4.sp)
            Spacer(Modifier.height(6.dp))
            OnixText(song?.title.orEmpty(), size = 20.sp, color = ColoresGrimorio.texto, weight = FontWeight.SemiBold, maxLines = 2)
            if (!song?.artist.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                OnixText(song?.artist.orEmpty(), size = 13.sp, color = ColoresGrimorio.textoCalido)
            }
        }
    }
}

/** Ondas sonoras sobre la portada: tres líneas que se deslizan y anillos que se abren desde el centro. Pausa = quietas. */
@Composable
private fun Ondas(sonando: Boolean, modifier: Modifier) {
    val fase = remember { Animatable(0f) }
    LaunchedEffect(sonando) {
        while (sonando) {
            fase.animateTo(fase.value + 1f, tween(3600, easing = LinearEasing))
            fase.snapTo(fase.value % 1f)
        }
    }
    val claro = ColoresGrimorio.texto
    Canvas(modifier) {
        val f = fase.value
        val c = Offset(size.width / 2, size.height * 0.5f)
        // Anillos (3, desfasados) que crecen y se desvanecen.
        for (k in 0 until 3) {
            val t = (f + k / 3f) % 1f
            val r = size.width * (0.15f + 0.7f * t)
            val a = (if (t < 0.25f) t / 0.25f else (1f - t) / 0.75f) * 0.35f
            drawCircle(claro.copy(alpha = a), r, c, style = Stroke(1.dp.toPx()))
        }
        // Tres ondas que avanzan a distinto paso.
        val largo = 140.dp.toPx()
        listOf(Triple(14.dp.toPx(), 0.35f to claro, 1f), Triple(11.dp.toPx(), 0.22f to claro, -0.7f), Triple(9.dp.toPx(), 0.18f to ColoresGrimorio.progreso, 0.55f))
            .forEachIndexed { k, (amp, color, vel) ->
                val y0 = size.height * 0.6f + (k - 1) * 6.dp.toPx()
                val desfase = f * vel * largo
                val p = Path()
                var x = 0f
                p.moveTo(0f, y0 + amp * sin(((x + desfase) / largo) * 2 * PI).toFloat())
                while (x <= size.width) {
                    x += 4f
                    p.lineTo(x, y0 + amp * sin(((x + desfase) / largo) * 2 * PI).toFloat())
                }
                drawPath(p, color.second.copy(alpha = color.first), style = Stroke(1.2.dp.toPx()))
            }
    }
}

/**
 * La marca de reproducción alrededor de la parte de abajo de la portada: gris de fondo, roja lo que ya sonó y el ojo
 * de Foster en la punta. Se toca o se arrastra sobre el arco para ir a otra parte de la canción.
 */
@Composable
private fun ArcoDeAvance(duracionMs: Long, centroY: Dp, radio: Dp, onSeek: (Float) -> Unit, modifier: Modifier) {
    val pos by LocalPosicion.current.collectAsState()
    val real = if (duracionMs > 0) (pos.toFloat() / duracionMs).coerceIn(0f, 1f) else 0f
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val suave by animateFloatAsState(real, tween(500, easing = LinearEasing), label = "arco")
    val t = arrastre ?: suave

    fun fraccion(p: Offset, cx: Float, cy: Float): Float {
        val ang = Math.toDegrees(atan2((p.y - cy).toDouble(), (p.x - cx).toDouble())).toFloat()
        // Arriba del centro: se queda en el extremo más cercano.
        val a = when {
            p.y < cy -> if (p.x < cx) 180f else 0f
            else -> ang.coerceIn(0f, 180f)
        }
        return ((180f - a) / 180f).coerceIn(0f, 1f)
    }

    Canvas(
        modifier
            .pointerInput(duracionMs) {
                detectTapGestures { p ->
                    val cy = centroY.toPx()
                    val r = radio.toPx()
                    val d = (p - Offset(size.width / 2f, cy)).getDistance()
                    if (p.y >= cy && kotlin.math.abs(d - r) < 28.dp.toPx() && duracionMs > 0) onSeek(fraccion(p, size.width / 2f, cy))
                }
            }
            .pointerInput(duracionMs) {
                var activo = false
                detectDragGestures(
                    onDragStart = { p ->
                        val cy = centroY.toPx()
                        val d = (p - Offset(size.width / 2f, cy)).getDistance()
                        activo = p.y >= cy - 20.dp.toPx() && kotlin.math.abs(d - radio.toPx()) < 32.dp.toPx() && duracionMs > 0
                        if (activo) arrastre = fraccion(p, size.width / 2f, cy)
                    },
                    onDrag = { cambio, _ ->
                        if (activo) {
                            cambio.consume()
                            arrastre = fraccion(cambio.position, size.width / 2f, centroY.toPx())
                        }
                    },
                    onDragEnd = { arrastre?.let(onSeek); arrastre = null; activo = false },
                    onDragCancel = { arrastre = null; activo = false },
                )
            },
    ) {
        val cx = size.width / 2
        val cy = centroY.toPx()
        val r = radio.toPx()
        val caja = Size(r * 2, r * 2)
        val esquina = Offset(cx - r, cy - r)
        drawArc(ColoresGrimorio.lineaGris, 180f, -180f, false, esquina, caja, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        if (t > 0f) drawArc(ROJO, 180f, -180f * t, false, esquina, caja, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        // El ojo en la punta.
        val ang = Math.toRadians((180f - 180f * t).toDouble())
        val p = Offset(cx + r * cos(ang).toFloat(), cy + r * sin(ang).toFloat())
        val u = 1.dp.toPx()
        drawCircle(ColoresGrimorio.fondo, 13 * u, p)
        drawCircle(ColoresGrimorio.lineaGris, 13 * u, p, style = Stroke(u))
        val ojo = Path().apply {
            moveTo(p.x - 9.5f * u, p.y)
            quadraticBezierTo(p.x, p.y - 8.5f * u, p.x + 9.5f * u, p.y)
            quadraticBezierTo(p.x, p.y + 8.5f * u, p.x - 9.5f * u, p.y)
            close()
        }
        drawPath(ojo, ColoresGrimorio.blanco)
        drawCircle(ROJO, 3.6f * u, p)
        drawCircle(ColoresGrimorio.fondo, 1.5f * u, p)
    }
}

@Composable
private fun Tiempos(duracionMs: Long, ancho: Dp) {
    val pos by LocalPosicion.current.collectAsState()
    fun f(ms: Long): String { val s = ms / 1000; return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }
    Row(Modifier.width(ancho), horizontalArrangement = Arrangement.SpaceBetween) {
        OnixText(f(pos), size = 11.sp, color = ColoresGrimorio.tenue)
        OnixText(if (duracionMs > 0) f(duracionMs) else "", size = 11.sp, color = ColoresGrimorio.tenue)
    }
}

/** Botón redondo de la canción, como un sello. [latir] = el corazón late al marcarlo. */
@Composable
private fun Sello(icono: ImageVector, etiqueta: String, activo: Boolean, onClick: (() -> Unit)?, latir: Boolean = false) {
    val escala = remember { Animatable(1f) }
    LaunchedEffect(activo) {
        if (latir && activo) {
            escala.animateTo(1.25f, tween(120))
            escala.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
        }
    }
    val borde = if (activo) ColoresGrimorio.vino else ColoresGrimorio.vinoBorde
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(ColoresGrimorio.fondo.copy(alpha = 0.5f)).border(1.dp, borde, CircleShape)
            .then(if (onClick != null) Modifier.tocableHundido(onClick, 0.88f) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icono, etiqueta,
            tint = if (activo) ROJO else if (onClick != null) ColoresGrimorio.icono else ColoresGrimorio.apagado,
            modifier = Modifier.size(20.dp).graphicsLayer { scaleX = escala.value; scaleY = escala.value },
        )
    }
}

@Composable
private fun BotonIcono(icono: ImageVector, etiqueta: String, onClick: () -> Unit, tam: Dp = 26.dp) {
    Box(Modifier.size(48.dp).tocableHundido(onClick, 0.85f), contentAlignment = Alignment.Center) {
        Icon(icono, etiqueta, tint = ColoresGrimorio.texto, modifier = Modifier.size(tam))
    }
}

/** Play/pausa del Grimorio: vino oscuro (no rojo) con un aro punteado que gira mientras suena. */
@Composable
private fun PlayGrande(sonando: Boolean, onClick: () -> Unit) {
    val giro = remember { Animatable(0f) }
    LaunchedEffect(sonando) {
        while (sonando) {
            giro.animateTo(giro.value + 360f, tween(40000, easing = LinearEasing))
            giro.snapTo(giro.value % 360f)
        }
    }
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            rotate(giro.value) {
                drawCircle(ColoresGrimorio.vinoBorde, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            }
        }
        Box(
            Modifier.size(80.dp).clip(CircleShape).background(ColoresGrimorio.vinoProfundo).border(1.5.dp, ColoresGrimorio.vinoMedio, CircleShape)
                .tocableHundido(onClick, 0.9f),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedContent(
                sonando,
                transitionSpec = {
                    (androidx.compose.animation.scaleIn(tween(220), 0.6f) + androidx.compose.animation.fadeIn(tween(220))) togetherWith
                        (androidx.compose.animation.scaleOut(tween(160), 0.6f) + androidx.compose.animation.fadeOut(tween(160)))
                },
                label = "play",
            ) { s -> Icon(if (s) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (s) "Pausa" else "Reproducir", tint = ColoresGrimorio.texto, modifier = Modifier.size(32.dp)) }
        }
    }
}

@Composable
private fun SigueEnLaPagina(siguiente: Song?, numero: Int, total: Int, velada: Boolean, onClick: () -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp).height(64.dp).clip(forma)
            .border(1.dp, ColoresGrimorio.linea, forma).background(ColoresGrimorio.fondo.copy(alpha = 0.7f)).clickableSinOnda(onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnixText(
            if (siguiente != null) romano(numero).lowercase() else "fin",
            size = 22.sp, color = ColoresGrimorio.vino, fontOverride = ImFellEnglish, modifier = Modifier.width(40.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            OnixText(if (siguiente != null) "SIGUE EN LA PÁGINA" else "LA PÁGINA", size = 10.sp, color = ColoresGrimorio.tenue, letterSpacing = 3.sp, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            if (siguiente != null && velada) {
                OnixText("Se revela cuando suene", size = 14.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            } else OnixText(
                siguiente?.let { s -> s.title + Grimorio.sinRepetidos(s.artist).let { a -> if (a.isNotBlank()) " · $a" else "" } } ?: "Esta es la última · $total canciones",
                size = 14.sp, color = ColoresGrimorio.texto, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
            )
        }
        Icon(Icons.Filled.KeyboardArrowUp, "Ver la página", tint = ColoresGrimorio.icono)
    }
}

// ───────────────────────── Su cola ─────────────────────────

/**
 * La cola del Grimorio ("La página"): número en gótica, fecha y duración, un rombo por canción (lleno = ya sonó,
 * el que late = la que suena), "Toda la página" / "Lo que falta" y la lista con su número romano. Detrás, el sello
 * del Grimorio. No se reordena ni se quita nada: la página es como es. Tocar una canción = suena.
 */
@Composable
fun ColaGrimorio(
    state: PlayerState,
    pagina: PaginaGrimorio,
    porId: Map<Long, Song>,
    onCancion: (Song) -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val pares = remember(pagina, porId) { Grimorio.resolver(pagina, porId) }
    val actual = state.song?.let { s -> pares.firstOrNull { it.second.id == s.id }?.first?.clave }
    val fondo = remember(pagina.fecha) { ArteGrimorio.paginas(context, pagina.dia) }
    var soloFaltan by remember { mutableStateOf(false) }
    val filas = pares.mapIndexedNotNull { i, (e, s) ->
        val escuchada = e.clave in pagina.escuchadas
        if (soloFaltan && escuchada && e.clave != actual) null else Triple(i, s, e)
    }
    val minutos = pagina.duracionS / 60

    Box(Modifier.fillMaxSize().background(ColoresGrimorio.fondo).clickableSinOnda {}) {
        PinturaGrimorio(fondo, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ColoresGrimorio.velo.copy(alpha = 0.6f), ColoresGrimorio.velo.copy(alpha = 0.7f), ColoresGrimorio.velo.copy(alpha = 0.8f)))))
        SelloDelGrimorio(Modifier.align(Alignment.Center).offset(y = 40.dp).size(320.dp).graphicsLayer { alpha = 0.16f })

        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono(Icons.Filled.KeyboardArrowDown, "Volver al reproductor", onClose)
                OnixText("LA PÁGINA", size = 11.sp, color = ColoresGrimorio.icono, letterSpacing = 6.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(48.dp))
            }
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.Bottom) {
                OnixText("${pagina.numero}", size = 64.sp, color = ColoresGrimorio.texto, fontOverride = ImFellEnglish)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.padding(bottom = 8.dp)) {
                    OnixText(pagina.dia.format(java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM", java.util.Locale("es", "MX"))), size = 14.sp, color = ColoresGrimorio.texto, align = TextAlign.Start)
                    OnixText(
                        "${pares.size} canciones · ${if (minutos >= 60) "${minutos / 60} h ${minutos % 60} min" else "$minutos min"}",
                        size = 12.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start,
                    )
                }
            }
            Rombos(pares.map { it.first.clave }, pagina.escuchadas, actual, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filtro("Toda la página", !soloFaltan) { soloFaltan = false }
                Filtro("Lo que falta", soloFaltan) { soloFaltan = true }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                itemsIndexed(filas, key = { _, f -> f.first }) { _, (i, s, e) ->
                    val clave = e.clave
                    // Las que aún no suenan van VELADAS, como en la página: sin título ni artista hasta escucharlas.
                    FilaDeLaPagina(
                        i, s, e, escuchada = clave in pagina.escuchadas && clave != actual, sonando = clave == actual,
                        velada = clave !in pagina.escuchadas && clave != actual,
                    ) { onCancion(s) }
                }
            }
            CapsulaGrimorio(
                dia = pagina.dia,
                song = state.song,
                titulo = state.song?.title.orEmpty(),
                subtitulo = state.song?.artist.orEmpty(),
                sonando = state.isPlaying,
                durationMs = state.durationMs,
                conProgreso = true,
                onPlay = onTogglePlay,
                onCentro = onClose,
                alto = 64.dp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            )
        }
    }
}

/** Un rombo por canción: lleno = ya sonó, el que late = la que suena. Se encogen si la página es larga. */
@Composable
internal fun Rombos(claves: List<String>, escuchadas: Set<String>, actual: String?, modifier: Modifier) {
    val latido = rememberInfiniteTransition(label = "rombo")
    val pulso by latido.animateFloat(0.4f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "pulso")
    val hechas = claves.count { it in escuchadas }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).height(12.dp)) {
            val paso = (maxWidth.value / claves.size.coerceAtLeast(1)).coerceAtMost(14f)
            val lado = (paso * 0.58f).coerceIn(4f, 8f)
            Canvas(Modifier.fillMaxSize()) {
                claves.forEachIndexed { i, c ->
                    val cx = (i * paso + lado / 2 + 1).dp.toPx()
                    val cy = size.height / 2
                    val m = (lado / 2).dp.toPx()
                    val rombo = Path().apply { moveTo(cx, cy - m); lineTo(cx + m, cy); lineTo(cx, cy + m); lineTo(cx - m, cy); close() }
                    when {
                        c == actual -> drawPath(rombo, ColoresGrimorio.progreso.copy(alpha = pulso), style = Stroke(1.dp.toPx()))
                        c in escuchadas -> drawPath(rombo, ColoresGrimorio.hecho)
                        else -> drawPath(rombo, ColoresGrimorio.pendiente, style = Stroke(1.dp.toPx()))
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        OnixText("$hechas de ${claves.size}", size = 11.sp, color = ColoresGrimorio.tenue)
    }
}

@Composable
private fun Filtro(texto: String, elegido: Boolean, onClick: () -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    Box(
        Modifier.clip(forma).border(1.dp, if (elegido) ColoresGrimorio.vino else ColoresGrimorio.linea, forma)
            .tocableHundido(onClick, 0.94f).padding(horizontal = 12.dp, vertical = 6.dp),
    ) { OnixText(texto, size = 12.sp, color = ColoresGrimorio.texto) }
}

@Composable
private fun FilaDeLaPagina(i: Int, s: Song, e: EntradaGrimorio?, escuchada: Boolean, sonando: Boolean, velada: Boolean = false, onClick: () -> Unit) {
    val latido = rememberInfiniteTransition(label = "sonando")
    val pulso by latido.animateFloat(0.4f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "pulso")
    val tipo = when (e?.tipo) { "gusto" -> "te gusta"; "descarga" -> "tuya"; "nueva" -> "por descubrir"; else -> null }
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))
            .background(if (sonando) ColoresGrimorio.vino.copy(alpha = 0.22f) else Color.Transparent)
            .clickableSinOnda(onClick).padding(horizontal = 8.dp)
            .graphicsLayer { alpha = if (escuchada) 0.55f else 1f },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnixText(romano(i + 1).lowercase(), size = 18.sp, color = if (sonando) ColoresGrimorio.progreso else ColoresGrimorio.romano, fontOverride = ImFellEnglish, modifier = Modifier.width(40.dp))
        Spacer(Modifier.width(8.dp))
        if (velada) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { SellitoLacre(Modifier.size(32.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                LineaDeTinta((110 + (i * 23) % 50).dp, 0.28f)
                Spacer(Modifier.height(8.dp))
                LineaDeTinta(70.dp, 0.16f)
            }
        } else Column(Modifier.weight(1f)) {
            OnixText(s.title, size = 14.sp, color = ColoresGrimorio.texto, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            OnixText(listOfNotNull(Grimorio.sinRepetidos(s.artist).takeIf { it.isNotBlank() }, tipo).joinToString(" · "), size = 12.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(8.dp))
        when {
            sonando -> OnixText("SONANDO", size = 10.sp, color = ColoresGrimorio.progreso.copy(alpha = pulso), letterSpacing = 2.sp)
            escuchada -> Canvas(Modifier.size(20.dp)) {
                drawCircle(ColoresGrimorio.vinoBorde, size.minDimension / 2 - 1, style = Stroke(1.2.dp.toPx()))
                val p = Path().apply { moveTo(size.width * 0.32f, size.height * 0.52f); lineTo(size.width * 0.45f, size.height * 0.64f); lineTo(size.width * 0.68f, size.height * 0.38f) }
                drawPath(p, ColoresGrimorio.hecho, style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
            }
            e?.tipo == "nueva" && !velada -> Canvas(Modifier.size(14.dp)) {
                val c = size.width / 2
                val p = Path().apply {
                    moveTo(c, 0f); lineTo(c * 1.23f, c * 0.77f); lineTo(size.width, c); lineTo(c * 1.23f, c * 1.23f)
                    lineTo(c, size.height); lineTo(c * 0.77f, c * 1.23f); lineTo(0f, c); lineTo(c * 0.77f, c * 0.77f); close()
                }
                drawPath(p, ColoresGrimorio.tenue, style = Stroke(1.dp.toPx()))
            }
        }
    }
}

/**
 * El sello del Grimorio (fondo de su cola): aro con 72 marcas que gira muy lento (cada 4 una larga), círculo punteado
 * con 8 puntos, estrella de 8 picos, dos triángulos cruzados y en medio el ojo de Foster con la pupila vino.
 */
@Composable
fun SelloDelGrimorio(modifier: Modifier) {
    val giro = rememberInfiniteTransition(label = "sello")
    val angulo by giro.animateFloat(0f, 360f, infiniteRepeatable(tween(120000, easing = LinearEasing)), label = "angulo")
    val claro = ColoresGrimorio.texto
    val vino = ColoresGrimorio.progreso
    Canvas(modifier) {
        val u = size.minDimension / 320f
        val c = Offset(size.width / 2, size.height / 2)
        fun punto(r: Float, grados: Float) = Offset(c.x + r * u * cos(Math.toRadians(grados.toDouble())).toFloat(), c.y + r * u * sin(Math.toRadians(grados.toDouble())).toFloat())
        rotate(angulo, c) {
            drawCircle(claro, 156 * u, c, style = Stroke(u))
            drawCircle(claro, 140 * u, c, style = Stroke(0.8f * u))
            for (k in 0 until 72) {
                val a = k * 5f
                drawLine(claro, punto(140f, a), punto(if (k % 4 == 0) 152f else 146f, a), strokeWidth = u)
            }
        }
        drawCircle(vino, 124 * u, c, style = Stroke(0.8f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * u, 6 * u))))
        for (k in 0 until 8) drawCircle(vino, 3 * u, punto(124f, -67.5f + 45f * k), style = Stroke(u))
        drawCircle(claro, 104 * u, c, style = Stroke(u))
        val estrella = Path().apply {
            for (k in 0..8) {
                val p = punto(104f, -90f + 45f * ((k * 3) % 8))
                if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(estrella, claro, style = Stroke(u))
        drawCircle(vino, 58 * u, c, style = Stroke(u))
        for (inicio in listOf(-90f, 90f)) {
            val tri = Path().apply {
                val a = punto(58f, inicio); val b = punto(58f, inicio + 120f); val d = punto(58f, inicio + 240f)
                moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(d.x, d.y); close()
            }
            drawPath(tri, claro, style = Stroke(0.8f * u))
        }
        val ojo = Path().apply {
            moveTo(c.x - 32 * u, c.y)
            quadraticBezierTo(c.x, c.y - 26 * u, c.x + 32 * u, c.y)
            quadraticBezierTo(c.x, c.y + 26 * u, c.x - 32 * u, c.y)
            close()
        }
        drawPath(ojo, ColoresGrimorio.fondo)
        drawPath(ojo, claro, style = Stroke(1.2f * u))
        drawCircle(vino, 9 * u, c, style = Stroke(1.2f * u))
        drawCircle(vino, 3.5f * u, c)
    }
}
