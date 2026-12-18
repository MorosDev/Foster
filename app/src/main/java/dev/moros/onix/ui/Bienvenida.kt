package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.R
import dev.moros.onix.data.FilaDescubrir
import dev.moros.onix.data.GENEROS_BIENVENIDA
import dev.moros.onix.data.GustosArranque
import dev.moros.onix.data.ImagenRemota
import dev.moros.onix.data.InnerTube
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.PortadasDePlaylist
import dev.moros.onix.data.Recomendaciones
import dev.moros.onix.data.ReservaArtistas
import dev.moros.onix.data.Song
import dev.moros.onix.data.hayInternet
import dev.moros.onix.data.inicial
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.data.rememberPortadaDePlaylist
import dev.moros.onix.grimorio.FotosDelGrimorio
import dev.moros.onix.grimorio.rememberFotoDelArtista
import dev.moros.onix.theme.BIENVENIDA
import dev.moros.onix.theme.CormorantGaramond
import dev.moros.onix.theme.DidotGriego
import dev.moros.onix.theme.EstiloBienvenida
import dev.moros.onix.theme.ManropeConLigera
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Medidas en dp pensadas para un teléfono de 360 dp de ancho.

private val ENTRA = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val SALE_RULETA = CubicBezierEasing(0.45f, 0f, 0.75f, 0.4f)
private val SALE_FOTO = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)
private val VIAJE = CubicBezierEasing(0.65f, 0f, 0.25f, 1f)
private val CORTE = CubicBezierEasing(0.65f, 0f, 0.2f, 1f)
private val CORTE_FIN = CubicBezierEasing(0.6f, 0f, 0.3f, 1f)

private class PaginaIntro(val imagen: String, val titulo: String, val texto: String)

private val INTRO = listOf(
    PaginaIntro("bienvenida_1", "Bienvenido a Foster", "Tu música en un espacio pensado para escuchar, explorar y volver."),
    PaginaIntro("bienvenida_2", "Hecho para descubrir", "Encuentra canciones, artistas y mezclas que se sienten tuyas."),
    PaginaIntro("bienvenida_3", "Tu ritmo, tu lugar", "Guarda, reproduce y sumérgete en una experiencia más personal."),
)

private enum class Pregunta(val titulo: String, val texto: String) {
    GENEROS("Elige tus géneros", "Selecciona los que escuchas con más frecuencia."),
    ARTISTAS("Elige tus artistas", "Con esta información se arman tus recomendaciones."),
    PERFIL("Crea tu perfil", "Solo nombre y foto. No se solicita correo ni datos personales."),
    CARGA("Estamos creando tus recomendaciones", "Para conocerte mejor y dejar listas recomendaciones hechas para ti."),
    LISTO("Todo está listo", "Tu inicio ya está preparado."),
}

private const val MAX_GENEROS = 5
private const val MAX_ARTISTAS = 20

/**
 * La bienvenida de la primera vez: presentación de 3 páginas (franja con imagen + ruleta de texto), la cortina en
 * diagonal y las preguntas (géneros, artistas, perfil), la carga REAL de recomendaciones y "Todo está listo".
 * Lo elegido se guarda en [GustosArranque] (solo punto de partida). El permiso de la música NO se pide aquí.
 */
@Composable
fun BienvenidaOnix(
    perfil: Perfil,
    biblioteca: List<Song>,
    onNombre: (String) -> Unit,
    onFoto: (String?) -> Unit,
    onEntrar: () -> Unit,
) {
    val e = BIENVENIDA
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var enPreguntas by remember { mutableStateOf(false) }
    var cortina by remember { mutableStateOf(false) }
    var pagina by remember { mutableIntStateOf(0) }
    var dir by remember { mutableIntStateOf(1) }
    var pregunta by remember { mutableStateOf(Pregunta.GENEROS) }
    val generos = remember { mutableStateListOf<String>() }
    val artistas = remember { mutableStateListOf<String>() }
    val buscados = remember { mutableStateListOf<String>() }
    var ocupadoHasta by remember { mutableStateOf(0L) }
    fun libre(ms: Long): Boolean {
        val ahora = System.currentTimeMillis()
        if (ahora < ocupadoHasta) return false
        ocupadoHasta = ahora + ms
        return true
    }

    // Las fotos de la reserva se van bajando desde ya (mientras ves la presentación).
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            ReservaArtistas.para(emptyList(), 24).forEach { runCatching { FotosDelGrimorio.foto(context, it.nombre) } }
        }
    }

    fun aPreguntas() {
        if (cortina || !libre(1500)) return
        cortina = true
    }

    fun siguienteIntro() {
        if (!libre(650)) return
        if (pagina < INTRO.lastIndex) { dir = 1; pagina++ } else { ocupadoHasta = 0; aPreguntas() }
    }

    fun anteriorIntro() {
        if (pagina == 0 || !libre(650)) return
        dir = -1; pagina--
    }

    fun siguientePregunta() {
        if (pregunta == Pregunta.CARGA || !libre(650)) return
        if (pregunta == Pregunta.LISTO) { onEntrar(); return }
        dir = 1
        pregunta = Pregunta.entries[pregunta.ordinal + 1]
    }

    fun anteriorPregunta() {
        if (pregunta == Pregunta.CARGA || !libre(650)) return
        when (pregunta) {
            Pregunta.GENEROS -> { dir = -1; pagina = INTRO.lastIndex; enPreguntas = false }
            Pregunta.LISTO -> { dir = -1; pregunta = Pregunta.PERFIL }
            else -> { dir = -1; pregunta = Pregunta.entries[pregunta.ordinal - 1] }
        }
    }

    BackHandler {
        if (enPreguntas) anteriorPregunta() else if (pagina > 0) anteriorIntro()
    }

    Box(Modifier.fillMaxSize().background(e.fondo)) {
        if (enPreguntas) {
            Preguntas(
                e, pregunta, dir, generos, artistas, buscados, perfil, biblioteca,
                onNombre = onNombre, onFoto = onFoto,
                onSiguiente = ::siguientePregunta, onRegresar = ::anteriorPregunta,
                onCargaLista = { dir = 1; pregunta = Pregunta.LISTO },
            )
        } else {
            Presentacion(e, pagina, dir, onSiguiente = ::siguienteIntro, onRegresar = ::anteriorIntro, onOmitir = { ocupadoHasta = 0; aPreguntas() })
        }
        if (cortina) {
            Cortina(
                onMitad = { dir = 1; pregunta = Pregunta.GENEROS; enPreguntas = true },
                onFin = { cortina = false },
            )
        }
    }
}

// ───────── Presentación ─────────

@Composable
private fun Presentacion(e: EstiloBienvenida, pagina: Int, dir: Int, onSiguiente: () -> Unit, onRegresar: () -> Unit, onOmitir: () -> Unit) {
    val ultima = pagina == INTRO.lastIndex
    Box(Modifier.fillMaxSize().deslizable(onSiguiente, onRegresar)) {
        // Franja izquierda de 118 × 540 con la esquina de abajo a la derecha redondeada.
        val forma = RoundedCornerShape(bottomEnd = 110.dp)
        Box(
            Modifier.width(118.dp).height(540.dp)
                .shadow(24.dp, forma, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(forma)
                .background(Color(0xFF050505)),
        ) {
            AnimatedContent(
                targetState = pagina,
                transitionSpec = {
                    val d = if (targetState >= initialState) 1 else -1
                    (fadeIn(tween(1000, easing = ENTRA)) + slideInVertically(tween(1000, easing = ENTRA)) { it * 12 / 100 * d } + scaleIn(tween(1000, easing = ENTRA), initialScale = 1.06f)) togetherWith
                        (fadeOut(tween(800, easing = SALE_FOTO)) + slideOutVertically(tween(800, easing = SALE_FOTO)) { -it * 8 / 100 * d } + scaleOut(tween(800, easing = SALE_FOTO), targetScale = 1.02f)) using
                        SizeTransform(clip = false)
                },
                label = "franja",
            ) { i ->
                ImagenOpcional(INTRO[i].imagen, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            // Sombra hacia la orilla derecha y arriba (el texto de la barra de estado se lee).
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.53f))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.4f), 0.25f to Color.Transparent)))
            // Orilla lisa: 1 px blanco al 12 % por la derecha y por abajo.
            Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.12f), forma))
        }
        PuntoViajero(e, pagina)

        // Omitir, arriba a la derecha.
        Box(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp, end = 12.dp)) {
            BotonTexto("Omitir", e, onOmitir)
        }

        // Columna de texto.
        Column(Modifier.padding(start = 138.dp, end = 18.dp, top = 110.dp)) {
            TextoB("Foster", 38.sp, e.tinta, FontWeight.SemiBold, familia = CormorantGaramond, interlineado = 38.sp, espaciado = 0.5.sp)
            Box(Modifier.padding(top = 18.dp, bottom = 46.dp).width(24.dp).height(1.5.dp).background(e.raya))
            Ruleta(pagina, dir, retraso = 160) { i -> TextoB(INTRO[i].titulo, 30.sp, e.tinta, FontWeight.ExtraBold, interlineado = 32.sp, espaciado = (-0.6).sp, lineas = 3) }
            Spacer(Modifier.height(14.dp))
            Ruleta(pagina, dir, retraso = 260, retrasoSalida = 50) { i -> TextoB(INTRO[i].texto, 15.5.sp, e.tenue, interlineado = 23.sp, lineas = 5) }
        }

        // Puntos de página.
        Row(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            INTRO.indices.forEach { i ->
                val activo = i == pagina
                val ancho by animateDpAsState(if (activo) 24.dp else 7.dp, tween(500, easing = CORTE), label = "punto")
                val color by androidx.compose.animation.animateColorAsState(if (activo) e.rojoVivo else e.puntoApagado, tween(400), label = "puntoColor")
                Box(Modifier.width(ancho).height(7.dp).background(color, RoundedCornerShape(4.dp)))
            }
        }

        Pie(
            e,
            mostrarRegresar = pagina > 0,
            texto = if (ultima) "Comenzar" else "Siguiente",
            listo = ultima,
            cuenta = 0,
            onRegresar = onRegresar,
            onSiguiente = onSiguiente,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** El punto blanco que recorre la orilla de la franja con cada página (30 / 60 / 86 % del camino) y le late un halo. */
@Composable
private fun PuntoViajero(e: EstiloBienvenida, pagina: Int) {
    val avance by animateFloatAsState(listOf(0.30f, 0.60f, 0.86f)[pagina], tween(1000, easing = VIAJE), label = "punto")
    val latido = rememberInfiniteTransition(label = "halo")
    val halo by latido.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = CubicBezierEasing(0f, 0f, 0.58f, 1f))), label = "halo")
    val densidad = LocalDensity.current
    val camino = remember(densidad) {
        with(densidad) {
            Path().apply {
                moveTo(117.5.dp.toPx(), 110.dp.toPx())
                lineTo(117.5.dp.toPx(), 430.dp.toPx())
                // Cuarto de círculo con centro en (8, 430) hasta (8, 539.5).
                arcTo(
                    androidx.compose.ui.geometry.Rect(Offset(8.dp.toPx(), 430.dp.toPx()), 109.5.dp.toPx()),
                    0f, 90f, false,
                )
            }
        }
    }
    val medida = remember(camino) { PathMeasure().apply { setPath(camino, false) } }
    Canvas(Modifier.fillMaxSize()) {
        val pos = medida.getPosition(medida.length * avance)
        val r = 6.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.33f * (1f - halo)), radius = 15.dp.toPx() * (0.6f + halo), center = pos, style = Stroke(1.dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.33f), radius = r * 2.2f, center = pos)
        drawCircle(Color.White.copy(alpha = 0.08f), radius = r + 4.dp.toPx(), center = pos)
        drawCircle(e.tinta, radius = r, center = pos)
    }
}

// ───────── Cortina en diagonal hacia las preguntas ─────────

/**
 * La imagen de la transición cubre la pantalla desde la franja, se corta en diagonal (con una orilla negra detrás) y
 * sube. A la mitad ya están las preguntas debajo.
 */
@Composable
private fun Cortina(onMitad: () -> Unit, onFin: () -> Unit) {
    val reloj = rememberReloj()
    LaunchedEffect(Unit) {
        while (reloj.value < 0.65f) androidx.compose.runtime.withFrameNanos { }
        onMitad()
        while (reloj.value < 1.85f) androidx.compose.runtime.withFrameNanos { }
        onFin()
    }
    val densidad = LocalDensity.current
    val tiraW = with(densidad) { 118.dp.toPx() }
    val tiraH = with(densidad) { 540.dp.toPx() }
    val orilla = with(densidad) { 10.dp.toPx() }

    fun forma(t: Float, w: Float, h: Float, extra: Float, retraso: Float): Path {
        // 4 esquinas: arriba-izq, arriba-der, abajo-der, abajo-izq.
        val k0 = floatArrayOf(tiraW, 0f, tiraW, tiraH, 0f, tiraH)
        val k1 = floatArrayOf(w, 0f, w, h, 0f, h)
        val k2 = floatArrayOf(w, 0f, w, h * 0.2f + extra, 0f, h * 0.32f + extra)
        val k3 = floatArrayOf(w, 0f, w, 0f, 0f, 0f)
        val a = tramo(t, 0.03f, 0.6f, CORTE)
        val b = tramo(t, 0.65f, 0.55f, CORTE)
        val c = tramo(t, 1.25f + retraso, 0.5f, CORTE_FIN)
        fun mezcla(x: FloatArray, y: FloatArray, f: Float) = FloatArray(6) { x[it] + (y[it] - x[it]) * f }
        val p = when {
            t < 0.65f -> mezcla(k0, k1, a)
            t < 1.25f + retraso -> mezcla(k1, k2, b)
            else -> mezcla(k2, k3, c)
        }
        return Path().apply { moveTo(0f, 0f); lineTo(p[0], p[1]); lineTo(p[2], p[3]); lineTo(p[4], p[5]); close() }
    }

    Box(Modifier.fillMaxSize()) {
        // Orilla negra (sale un poco después que la imagen y queda 10 dp más abajo).
        Box(Modifier.fillMaxSize().drawWithContent {
            clipPath(forma(reloj.value, size.width, size.height, orilla, 0.06f)) { this@drawWithContent.drawContent() }
        }.background(Color.Black))
        Box(Modifier.fillMaxSize().drawWithContent {
            clipPath(forma(reloj.value, size.width, size.height, 0f, 0f)) { this@drawWithContent.drawContent() }
        }) {
            ImagenOpcional(
                "bienvenida_transicion",
                contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.3f),
                modifier = Modifier.fillMaxSize().background(Color(0xFF050505)),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.67f)))))
        }
    }
}

// ───────── Preguntas ─────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Preguntas(
    e: EstiloBienvenida,
    pregunta: Pregunta,
    dir: Int,
    generos: MutableList<String>,
    artistas: MutableList<String>,
    buscados: MutableList<String>,
    perfil: Perfil,
    biblioteca: List<Song>,
    onNombre: (String) -> Unit,
    onFoto: (String?) -> Unit,
    onSiguiente: () -> Unit,
    onRegresar: () -> Unit,
    onCargaLista: () -> Unit,
) {
    val enCarga = pregunta == Pregunta.CARGA
    val fin = pregunta == Pregunta.LISTO
    var nombre by remember { mutableStateOf(perfil.nombre) }
    Box(Modifier.fillMaxSize().deslizable(onSiguiente, onRegresar)) {
        FondoFinal(fin)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp)) {
            // Barras de avance + Omitir.
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i ->
                        val lleno by animateFloatAsState(if (i <= pregunta.ordinal) 1f else 0f, tween(600, easing = CORTE), label = "barra")
                        Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.11f))) {
                            Box(Modifier.fillMaxSize().graphicsLayer { scaleX = lleno; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }.background(e.tinta))
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.graphicsLayer { alpha = if (enCarga || fin) 0f else 1f }) {
                    BotonTexto("Omitir", e) { if (!enCarga && !fin) onSiguiente() }
                }
            }
            // Título y texto (ruleta).
            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 16.dp)) {
                Ruleta(pregunta, dir, retraso = 160) { q ->
                    val t = if (q == Pregunta.LISTO && nombre.isNotBlank()) "${q.titulo}, ${nombre.trim()}" else q.titulo
                    TextoB(t, 27.sp, e.tinta, FontWeight.ExtraBold, interlineado = 29.sp, espaciado = (-0.6).sp, lineas = 3)
                }
                Spacer(Modifier.height(6.dp))
                Ruleta(pregunta, dir, retraso = 260, retrasoSalida = 50) { q -> TextoB(q.texto, 14.sp, e.tenue, interlineado = 21.sp, lineas = 3) }
            }
            // El panel de cada pregunta.
            val densidad = LocalDensity.current
            val entraPanel = with(densidad) { 48.dp.roundToPx() }
            val salePanel = with(densidad) { 40.dp.roundToPx() }
            AnimatedContent(
                targetState = pregunta,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val d = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (fadeIn(tween(900, 140, ENTRA)) + slideInVertically(tween(900, 140, ENTRA)) { entraPanel * d }) togetherWith
                        (fadeOut(tween(500, easing = SALE_RULETA)) + slideOutVertically(tween(500, easing = SALE_RULETA)) { -salePanel * d }) using
                        SizeTransform(clip = false)
                },
                contentAlignment = Alignment.TopStart,
                label = "panel",
            ) { q ->
                when (q) {
                    Pregunta.GENEROS -> PanelGeneros(e, generos)
                    Pregunta.ARTISTAS -> PanelArtistas(e, generos, artistas, buscados)
                    Pregunta.PERFIL -> PanelPerfil(e, perfil, nombre, onNombre = { nombre = it; onNombre(it) }, onFoto = onFoto)
                    Pregunta.CARGA -> PanelCarga(e, generos, artistas, biblioteca, onCargaLista)
                    Pregunta.LISTO -> PanelListo()
                }
            }
        }
        // Se desvanece hacia abajo para que el pie no tape de golpe lo que se desplaza.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(130.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to (if (fin) e.fondo.copy(alpha = 0.8f) else e.fondo))),
        )
        if (!enCarga) {
            Pie(
                e,
                mostrarRegresar = true,
                texto = if (fin) "Entrar" else "Continuar",
                listo = fin,
                cuenta = when (pregunta) {
                    Pregunta.GENEROS -> generos.size
                    Pregunta.ARTISTAS -> artistas.size
                    else -> 0
                },
                onRegresar = onRegresar,
                onSiguiente = onSiguiente,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanelGeneros(e: EstiloBienvenida, generos: MutableList<String>) {
    val lleno = generos.size >= MAX_GENEROS
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 140.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GENEROS_BIENVENIDA.forEachIndexed { i, g ->
                val elegido = g in generos
                Box(
                    Modifier
                        .aparecer(200 + i * 12)
                        .graphicsLayer { alpha = if (lleno && !elegido) 0.4f else 1f }
                        .heightIn(min = 40.dp)
                        .clip(CircleShape)
                        .background(if (elegido) e.rojo.copy(alpha = 0.15f) else e.tarjeta)
                        .border(1.dp, if (elegido) e.rojoVivo else e.linea, CircleShape)
                        .tocableHundido({
                            if (elegido) generos.remove(g) else if (!lleno) generos.add(g)
                        }, 0.94f)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TextoB(g, 13.5.sp, if (elegido) Color.White else e.tinta, FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun PanelArtistas(e: EstiloBienvenida, generos: List<String>, artistas: MutableList<String>, buscados: MutableList<String>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val foco = LocalFocusManager.current
    var consulta by remember { mutableStateOf("") }
    var buscando by remember { mutableStateOf(false) }
    var sinResultado by remember { mutableStateOf(false) }
    val reserva = remember(generos.toList()) { ReservaArtistas.para(generos, 24).map { it.nombre } }
    val lista = (buscados + reserva).distinctBy { dev.moros.onix.data.normalTexto(it) }

    fun buscar() {
        val q = consulta.trim()
        if (q.isEmpty() || buscando) return
        foco.clearFocus()
        buscando = true
        sinResultado = false
        scope.launch {
            val a = withContext(Dispatchers.IO) { InnerTube.buscarArtista(q) }
            buscando = false
            if (a == null) { sinResultado = true; return@launch }
            withContext(Dispatchers.IO) { runCatching { FotosDelGrimorio.foto(context, a.nombre) } }
            buscados.removeAll { dev.moros.onix.data.normalTexto(it) == dev.moros.onix.data.normalTexto(a.nombre) }
            buscados.add(0, a.nombre)
            if (artistas.none { dev.moros.onix.data.normalTexto(it) == dev.moros.onix.data.normalTexto(a.nombre) } && artistas.size < MAX_ARTISTAS) artistas.add(a.nombre)
            consulta = ""
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 140.dp)) {
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(e.tarjeta).border(1.dp, e.linea, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (consulta.isEmpty()) TextoB(if (buscando) "Buscando…" else "Buscar un artista", 16.sp, e.tenue)
            BasicTextField(
                consulta, { consulta = it.take(40) },
                singleLine = true,
                textStyle = TextStyle(color = e.tinta, fontSize = 16.sp, fontFamily = ManropeConLigera),
                cursorBrush = SolidColor(e.tinta),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { buscar() }, onDone = { buscar() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (sinResultado) {
            Spacer(Modifier.height(8.dp))
            TextoB("No encontré a ese artista. Revisa cómo se escribe o tu conexión.", 13.sp, e.tenue, lineas = 2)
        }
        Spacer(Modifier.height(16.dp))
        lista.chunked(2).forEachIndexed { fila, par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                par.forEachIndexed { j, nombre ->
                    val elegido = artistas.any { dev.moros.onix.data.normalTexto(it) == dev.moros.onix.data.normalTexto(nombre) }
                    TarjetaArtista(
                        e, nombre, elegido, retraso = 200 + (fila * 2 + j) * 40,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (elegido) artistas.removeAll { dev.moros.onix.data.normalTexto(it) == dev.moros.onix.data.normalTexto(nombre) }
                        else if (artistas.size < MAX_ARTISTAS) artistas.add(nombre)
                    }
                }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TarjetaArtista(e: EstiloBienvenida, nombre: String, elegido: Boolean, retraso: Int, modifier: Modifier, onClick: () -> Unit) {
    val foto = rememberImagenRemota(rememberFotoDelArtista(nombre))
    val forma = RoundedCornerShape(16.dp)
    val tono = remember(nombre) { nombre.fold(7) { a, c -> (a * 31 + c.code) % 360 }.toFloat() }
    Box(
        modifier.aparecer(retraso).height(152.dp).clip(forma)
            .background(Brush.linearGradient(listOf(Color.hsl(tono, 0.45f, 0.32f), Color.hsl((tono + 40f) % 360f, 0.5f, 0.14f))))
            .border(1.5.dp, if (elegido) e.rojoVivo else e.linea, forma)
            .tocableHundido(onClick, 0.96f),
    ) {
        if (foto == null) {
            TextoB(inicial(nombre), 46.sp, Color.White.copy(alpha = 0.33f), FontWeight.ExtraBold, modifier = Modifier.align(Alignment.Center))
        }
        ImagenSuave(foto, Modifier.fillMaxSize(), nombre)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
        TextoB(
            nombre, 14.sp, Color.White, FontWeight.Bold, lineas = 2,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        )
        // Circulito de selección arriba a la izquierda.
        Box(
            Modifier.padding(10.dp).size(20.dp).clip(CircleShape)
                .background(if (elegido) e.rojoVivo else Color.Black.copy(alpha = 0.4f))
                .border(2.dp, if (elegido) e.rojoVivo else Color.White.copy(alpha = 0.67f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (elegido) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
    }
}

@Composable
private fun PanelPerfil(e: EstiloBienvenida, perfil: Perfil, nombre: String, onNombre: (String) -> Unit, onFoto: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val foto = rememberPortadaDePlaylist(perfil.foto)
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            PortadasDePlaylist.guardar(context, uri, "perfil")?.let { nuevo ->
                PortadasDePlaylist.borrar(context, perfil.foto)
                onFoto(nuevo)
            }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 140.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(112.dp).clip(CircleShape).background(e.tarjeta)
                .drawBehind {
                    if (foto == null) drawCircle(
                        Color(0xFF555555), radius = size.minDimension / 2 - 1.dp.toPx(),
                        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                    )
                }
                .then(if (foto != null) Modifier.border(2.dp, e.rojoVivo, CircleShape) else Modifier)
                .clickableSinOnda { elegir.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            contentAlignment = Alignment.Center,
        ) {
            if (foto != null) Image(foto, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else TextoB("Agregar foto", 13.sp, e.tenue)
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(e.tarjeta).border(1.dp, e.linea, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (nombre.isEmpty()) TextoB("Nombre o apodo", 16.sp, e.tenue)
            BasicTextField(
                nombre, { onNombre(it.take(24)) },
                singleLine = true,
                textStyle = TextStyle(color = e.tinta, fontSize = 16.sp, fontFamily = ManropeConLigera),
                cursorBrush = SolidColor(e.tinta),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * La carga es REAL: guarda tus gustos, pide recomendaciones a YouTube Music con tus artistas como semillas y baja
 * las portadas. Dura lo que dure el trabajo (mínimo 2.6 s para que no parpadee, máximo ~15 s: lo que falte se
 * completa solo después). Sin internet no se queda esperando.
 */
@Composable
private fun PanelCarga(e: EstiloBienvenida, generos: List<String>, artistas: List<String>, biblioteca: List<Song>, onLista: () -> Unit) {
    val context = LocalContext.current
    val g = generos.size
    val a = artistas.size
    val filas = remember {
        mutableStateListOf(
            if (g > 0 || a > 0) "Leyendo tus preferencias · $g género${if (g == 1) "" else "s"}, $a artista${if (a == 1) "" else "s"}"
            else "Sin preferencias: usamos recomendaciones generales",
            "Buscando música para ti",
            "Guardando portadas",
            "Armando tu Inicio",
        )
    }
    // -1 = esperando, 0..n-1 = trabajando en esa fila, n = terminado.
    var actual by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) {
        val inicio = System.currentTimeMillis()
        delay(500)
        actual = 0
        withContext(Dispatchers.IO) { GustosArranque.guardar(context, generos.toList(), artistas.toList()) }
        delay(500)
        actual = 1
        val red = hayInternet(context)
        var resultado: List<FilaDescubrir> = emptyList()
        if (red) {
            resultado = withTimeoutOrNull(11_000) {
                withContext(Dispatchers.IO) {
                    runCatching { Recomendaciones.filas(context, PlayLog(context).all(), biblioteca, forzar = true) }.getOrDefault(emptyList())
                }
            }.orEmpty()
        } else {
            filas[1] = "Sin internet: seguimos con lo tuyo"
            delay(450)
        }
        actual = 2
        if (resultado.isNotEmpty()) {
            withTimeoutOrNull(4_000) {
                withContext(Dispatchers.IO) {
                    coroutineScope {
                        resultado.flatMap { it.canciones.take(6) }.mapNotNull { it.portada }.distinct().take(24)
                            .map { url -> async { runCatching { ImagenRemota.cargarLista(url) } } }.awaitAll()
                    }
                }
            }
        } else delay(400)
        actual = 3
        delay(500)
        actual = 4
        val falta = 2600 - (System.currentTimeMillis() - inicio)
        if (falta > 0) delay(falta)
        delay(350)
        onLista()
    }
    val avance by animateFloatAsState((actual.coerceIn(0, 4)) / 4f, tween(600, easing = CORTE), label = "carga")
    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 34.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        filas.forEachIndexed { i, texto ->
            val estado = when {
                actual > i -> 2
                actual == i -> 1
                else -> 0
            }
            val alfa by animateFloatAsState(if (estado == 0) 0.32f else 1f, tween(450), label = "fila")
            Row(Modifier.graphicsLayer { alpha = alfa }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    when (estado) {
                        0 -> Box(Modifier.size(7.dp).background(e.raya, CircleShape))
                        1 -> Girando(e)
                        else -> Icon(Icons.Filled.Check, null, tint = e.ambar, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                TextoB(texto, 15.sp, e.tinta, FontWeight.SemiBold, interlineado = 20.sp, lineas = 2)
            }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.11f))) {
            Box(Modifier.fillMaxWidth(avance).height(3.dp).background(e.rojoVivo))
        }
    }
}

@Composable
private fun Girando(e: EstiloBienvenida) {
    val giro = rememberInfiniteTransition(label = "giro")
    val angulo by giro.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "angulo")
    Canvas(Modifier.size(22.dp)) {
        val s = 2.4.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.2f), radius = size.minDimension / 2 - s / 2, style = Stroke(s))
        drawArc(e.ambar, angulo - 90f, 90f, false, topLeft = Offset(s / 2, s / 2), size = Size(size.width - s, size.height - s), style = Stroke(s, cap = StrokeCap.Round))
    }
}

/** "Todo listo": el fondo de la foto (oscurecido, con zoom lento) que aparece detrás de las preguntas. */
@Composable
private fun FondoFinal(visible: Boolean) {
    val e = BIENVENIDA
    val alfa by animateFloatAsState(if (visible) 1f else 0f, tween(1400), label = "fondoFinal")
    val zoom by animateFloatAsState(if (visible) 1f else 1.06f, tween(6000, easing = CubicBezierEasing(0.2f, 0f, 0.2f, 1f)), label = "zoomFinal")
    if (alfa <= 0f) return
    val filtro = remember {
        // saturate(.8) → brightness(.24) → contrast(1.05)
        val m = ColorMatrix().apply { setToSaturation(0.8f) }
        val k = 0.24f * 1.05f
        val off = (0.5f - 0.5f * 1.05f) * 255f
        val v = m.values
        ColorMatrix(FloatArray(20) { i -> if (i % 5 == 4) (if (i < 15) off else 0f) else if (i < 15) v[i] * k else v[i] })
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = alfa }) {
        ImagenOpcional(
            "bienvenida_final",
            contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.4f),
            colorFilter = ColorFilter.colorMatrix(filtro),
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom },
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to e.fondo, 0.3f to e.fondo.copy(alpha = 0f), 0.7f to e.fondo.copy(alpha = 0f), 1f to e.fondo)))
    }
}

/**
 * El símbolo griego: anillo doble con marcas, ΜΟΥΣΙΚΗ · ΡΥΘΜΟΣ · ΑΡΜΟΝΙΑ · ΜΕΛΩΔΙΑ separadas por rombos, estrella
 * de 8 puntas de un trazo, cuentas y un núcleo que late. Se dibuja al aparecer y cada capa gira lento.
 */
@Composable
private fun PanelListo() {
    val reloj = rememberReloj()
    val context = LocalContext.current
    val letra = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.gfs_didot_griego)
            textAlign = android.graphics.Paint.Align.CENTER
            color = Color(0xFFA3A2A7).toArgb()
        }
    }
    Box(Modifier.fillMaxWidth().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.size(270.dp)) {
            val u = size.width / 260f
            scale(u, u, pivot = Offset.Zero) { dibujarSimbolo(reloj.value, letra, u) }
        }
    }
}

private const val C = 130f

private fun punto(r: Float, a: Float) = Offset(C + r * sin(a), C - r * cos(a))

private fun DrawScope.dibujarSimbolo(t: Float, letra: android.graphics.Paint, u: Float) {
    val dibujo = tramo(t, 0.35f, 1.8f, VIAJE)
    val dibujoC = tramo(t, 0.7f, 1.8f, VIAJE)
    val aparece = tramo(t, 1.1f, 1.4f, CubicBezierEasing(0f, 0f, 0.58f, 1f))
    val centro = Offset(C, C)

    // Fondo oscuro detrás del símbolo.
    drawCircle(
        Brush.radialGradient(0f to Color(0xD90B0B0C), 0.85f to Color(0x8C0B0B0C), 1f to Color(0x000B0B0C), center = centro, radius = 132f),
        radius = 132f, center = centro, alpha = tramo(t, 0.2f, 1.4f),
    )
    // Capa A: anillos exteriores y marcas (gira a la derecha, 80 s por vuelta).
    rotate(360f * t / 80f, centro) {
        arcoDibujado(124f, Color(0xFF5C5B60), 1f, dibujo)
        arcoDibujado(112f, Color(0xFF5C5B60), 0.8f, dibujo)
        for (i in 0 until 72) {
            val a = i * PI.toFloat() / 36f
            val mayor = i % 6 == 0
            drawLine(Color(0xFF5C5B60).copy(alpha = aparece), punto(123f, a), punto(if (mayor) 113f else 118.5f, a), if (mayor) 1.1f else 0.7f)
        }
    }
    // Capa B: anillo medio, palabras y rombos (gira a la izquierda, 55 s).
    rotate(-360f * t / 55f, centro) {
        arcoDibujado(86f, Color(0xFF4A494E), 0.8f, dibujo)
        val palabras = listOf("ΜΟΥΣΙΚΗ", "ΡΥΘΜΟΣ", "ΑΡΜΟΝΙΑ", "ΜΕΛΩΔΙΑ")
        letra.textSize = 11.5f * u
        letra.letterSpacing = 3.2f / 11.5f
        letra.alpha = (255 * aparece).toInt()
        drawIntoCanvas { lienzo ->
            palabras.forEachIndexed { i, w ->
                val a0 = i * PI.toFloat() / 2f + PI.toFloat() / 4f + 0.2f
                val barrido = PI.toFloat() / 2f - 0.4f
                val r = 95f * u
                val camino = android.graphics.Path().apply {
                    addArc(android.graphics.RectF(C * u - r, C * u - r, C * u + r, C * u + r), Math.toDegrees(a0.toDouble()).toFloat() - 90f, Math.toDegrees(barrido.toDouble()).toFloat())
                }
                // El lienzo ya está escalado por u: se dibuja en píxeles reales y se deshace la escala.
                lienzo.nativeCanvas.save()
                lienzo.nativeCanvas.scale(1f / u, 1f / u)
                lienzo.nativeCanvas.drawTextOnPath(w, camino, r * barrido / 2f, 0f, letra)
                lienzo.nativeCanvas.restore()
            }
        }
        for (i in 0 until 4) {
            val p = punto(99f, i * PI.toFloat() / 2f + PI.toFloat() / 4f)
            rotate(45f, p) { drawRect(Color(0xFF8A898E).copy(alpha = aparece), Offset(p.x - 2.6f, p.y - 2.6f), Size(5.2f, 5.2f)) }
        }
    }
    // Capa C: cuentas, estrella, círculos y rayos (gira a la derecha, 120 s).
    rotate(360f * t / 120f, centro) {
        for (i in 0 until 24) drawCircle(Color(0xFF6A696E).copy(alpha = aparece), if (i % 3 == 0) 1.8f else 0.9f, punto(80f, i * PI.toFloat() / 12f))
        val estrella = Path().apply {
            for (k in 0 until 8) {
                val p = punto(64f, k * 3 * PI.toFloat() / 4f)
                if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        val medida = PathMeasure().apply { setPath(estrella, false) }
        val trozo = Path()
        medida.getSegment(0f, medida.length * dibujoC, trozo, true)
        drawPath(trozo, Color(0xFF7D7C81), style = Stroke(1f))
        arcoDibujado(30f, Color(0xFF7D7C81), 1f, dibujoC)
        for (i in 0 until 8) {
            val a = i * PI.toFloat() / 4f + PI.toFloat() / 8f
            drawLine(Color(0xFF9A999D).copy(alpha = aparece), punto(22f, a), punto(30f, a), 1f)
        }
        arcoDibujado(17f, Color(0xFF9A999D), 1f, dibujoC)
    }
    // Núcleo que late (3.6 s).
    val latido = (1f - cos(2f * PI.toFloat() * t / 3.6f)) / 2f
    scale(1f + 0.12f * latido, centro) {
        drawCircle(Color(0xFFC9C8CB).copy(alpha = 1f - 0.3f * latido), 7.5f, centro, style = Stroke(1.2f))
        drawCircle(Color(0xFFD8D7DA).copy(alpha = 1f - 0.3f * latido), 2.6f, centro)
    }
}

private fun DrawScope.arcoDibujado(r: Float, color: Color, grosor: Float, avance: Float) {
    if (avance <= 0f) return
    drawArc(color, 0f, 360f * avance, false, topLeft = Offset(C - r, C - r), size = Size(2 * r, 2 * r), style = Stroke(grosor))
}

// ───────── Piezas comunes ─────────

/** Pie: "← Regresar" a la izquierda y la píldora roja a la derecha. */
@Composable
private fun Pie(
    e: EstiloBienvenida,
    mostrarRegresar: Boolean,
    texto: String,
    listo: Boolean,
    cuenta: Int,
    onRegresar: () -> Unit,
    onSiguiente: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(start = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.graphicsLayer { alpha = if (mostrarRegresar) 1f else 0f }) {
            Row(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).clickableSinOnda { if (mostrarRegresar) onRegresar() }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = e.tenue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                TextoB("Regresar", 15.sp, e.tenue, FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.weight(1f))
        Pildora(e, texto, listo, cuenta, onSiguiente)
    }
}

/** La píldora roja con su círculo blanco; el número de elegidos aparece a un lado y gira al cambiar. */
@Composable
private fun Pildora(e: EstiloBienvenida, texto: String, listo: Boolean, cuenta: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .shadow(16.dp, CircleShape, ambientColor = e.rojo, spotColor = e.rojo)
            .clip(CircleShape)
            .background(e.rojo)
            .tocableHundido(onClick, 0.96f)
            .heightIn(min = 56.dp)
            .padding(start = 24.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = texto,
            transitionSpec = {
                (fadeIn(tween(450, easing = ENTRA)) + slideInVertically(tween(450, easing = ENTRA)) { it / 2 }) togetherWith
                    (fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 2 })
            },
            label = "pildora",
        ) { t -> TextoB(t, 16.sp, Color.White, FontWeight.Bold) }
        AnimatedVisibility(cuenta > 0, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
            Row {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.heightIn(min = 22.dp).widthIn(min = 22.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        targetState = cuenta.coerceAtLeast(1),
                        transitionSpec = {
                            (fadeIn(tween(350, easing = ENTRA)) + slideInVertically(tween(350, easing = ENTRA)) { it }) togetherWith
                                (fadeOut(tween(250)) + slideOutVertically(tween(250)) { -it })
                        },
                        label = "cuenta",
                    ) { n -> TextoB("$n", 13.sp, Color.White, FontWeight.Bold) }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(42.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
            AnimatedContent(targetState = listo, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "flecha") { ok ->
                Icon(if (ok) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color(0xFF111111), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun BotonTexto(texto: String, e: EstiloBienvenida, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickableSinOnda(onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        TextoB(texto, 15.sp, e.tenue, FontWeight.SemiBold)
    }
}

/**
 * Ruleta vertical: el texto viejo sale hacia arriba y el nuevo entra desde abajo (al regresar, al revés), con un poco
 * de desenfoque. [retraso] escalona título y texto.
 */
@OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
@Composable
private fun <T> Ruleta(valor: T, dir: Int, retraso: Int, retrasoSalida: Int = 0, contenido: @Composable (T) -> Unit) {
    val densidad = LocalDensity.current
    val entra = with(densidad) { 36.dp.roundToPx() }
    val sale = with(densidad) { 30.dp.roundToPx() }
    AnimatedContent(
        targetState = valor,
        transitionSpec = {
            val d = if (dir >= 0) 1 else -1
            (fadeIn(tween(850, retraso, ENTRA)) + slideInVertically(tween(850, retraso, ENTRA)) { entra * d }) togetherWith
                (fadeOut(tween(500, retrasoSalida, SALE_RULETA)) + slideOutVertically(tween(500, retrasoSalida, SALE_RULETA)) { -sale * d }) using
                SizeTransform(clip = false)
        },
        contentAlignment = Alignment.TopStart,
        label = "ruleta",
    ) { v ->
        val borroso by transition.animateFloat(
            transitionSpec = { tween(if (targetState == EnterExitState.Visible) 850 else 500, if (targetState == EnterExitState.Visible) retraso else retrasoSalida) },
            label = "desenfoque",
        ) { if (it == EnterExitState.Visible) 0f else 3f }
        Box(Modifier.blur(borroso.dp)) { contenido(v) }
    }
}

/** Aparece subiendo un poco (para chips y tarjetas, escalonado). */
@Composable
private fun Modifier.aparecer(retraso: Int): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(retraso.toLong())
        a.animateTo(1f, tween(500, easing = ENTRA))
    }
    return graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 18.dp.toPx()
    }
}

/** Deslizar a los lados: a la izquierda avanza, a la derecha regresa. */
private fun Modifier.deslizable(onSiguiente: () -> Unit, onRegresar: () -> Unit): Modifier = pointerInput(Unit) {
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = {
            if (total < -50.dp.toPx()) onSiguiente() else if (total > 50.dp.toPx()) onRegresar()
        },
    ) { _, d -> total += d }
}

/** Texto de la bienvenida (con interlineado propio; OnixText no lo tiene). */
@Composable
private fun TextoB(
    texto: String,
    tam: TextUnit,
    color: Color,
    peso: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    familia: FontFamily = ManropeConLigera,
    interlineado: TextUnit = TextUnit.Unspecified,
    espaciado: TextUnit = TextUnit.Unspecified,
    lineas: Int = 1,
) {
    Text(
        texto,
        modifier = modifier,
        maxLines = lineas,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontFamily = familia, fontWeight = peso, fontSize = tam, lineHeight = interlineado, letterSpacing = espaciado, color = color),
    )
}
