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
