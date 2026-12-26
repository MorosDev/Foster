package dev.moros.onix.ui

import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.layout.boundsInRoot
import dev.moros.onix.theme.fondoDe
import dev.moros.onix.theme.inicio
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.zIndex
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.moros.onix.data.RecorteEnLetra
import dev.moros.onix.data.AlTerminar
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.DOBLE_FIJO
import dev.moros.onix.playback.DOBLE_MANTENIDO
import dev.moros.onix.playback.DOBLE_NO
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ConEstiloDeReproductor
import dev.moros.onix.theme.EstiloRepro
import dev.moros.onix.theme.ReproductorElegido
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import dev.moros.onix.theme.sobreFondo
import dev.moros.onix.theme.tonoDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Letras
import kotlin.math.roundToInt

/**
 * Dónde van las herramientas de la canción (Añadir a playlist, Compartir, Comentarios…): abajo de la portada en
 * píldoras (lo normal) o en una columna a su derecha. Se cambia jalando la portada o en el ⋮, y se recuerda.
 */
object HerramientasReproductor {
    private var cargado = false
    val abajo = mutableStateOf(true)

    private fun prefs(c: Context) = c.getSharedPreferences("reproductor", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        abajo.value = prefs(c).getBoolean("herramientas_abajo", true)
    }

    fun poner(c: Context, enAbajo: Boolean) {
        abajo.value = enAbajo
        prefs(c).edit().putBoolean("herramientas_abajo", enAbajo).apply()
    }
}

internal class Herramienta(
    val nombre: String,
    val icono: ImageVector,
    val accion: () -> Unit,
    /** Ícono animado (Descargar: flecha → círculo de avance → ✓); si es null, [icono] fijo. */
    val vivo: (@Composable (Dp) -> Unit)? = null,
    /** Está cambiando algo ahora mismo (la velocidad). */
    val puesta: Boolean = false,
)

/** Curva de los jalones (portada y cola): sale rápido y llega suave. */
internal val ASENTAR = CubicBezierEasing(0.2f, 0.72f, 0.24f, 1f)
private val SALIDA_CUBICA = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

/** 0..1 suavizado (smoothstep), como la demo. */
private fun suave(x: Float): Float {
    val u = x.coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}
/** Cómo se ve la letra al abrirla (se elige en el ⋮). */
enum class EstiloLetraRepro(val nombre: String, val corto: String = "") {
    PORTADA("En portada"),
    ANCHA("Ancha"),
    ENFOQUE("Enfoque"),
    DETRAS("Detrás", "El verso sale de atrás de quien canta"),
    VAHO("Vaho", "Escrita con el dedo en un vidrio empañado"),
    RETRATO("Retrato", "Toda la letra forma la portada"),
    ACORDEON("Acordeón", "La línea que se canta se abre");

    /** Llena la pantalla con lo suyo, igual con cualquier diseño del reproductor; las otras van dentro del Clásico. */
    val enEscena: Boolean get() = this >= DETRAS

    companion object {
        val deEscena = entries.filter { it.enEscena }
        val deSiempre = entries.filterNot { it.enEscena }
    }
}

/** Estilo y tamaño de la letra del reproductor, guardados con lo demás del reproductor. */
object LetraReproductor {
    private var cargado = false
    val estilo = mutableStateOf(EstiloLetraRepro.ANCHA)
    /** La última que no llena la pantalla: es la que se ve cuando una canción no trae tiempos, y a la que se regresa con «La de siempre». */
    val deSiempre = mutableStateOf(EstiloLetraRepro.ANCHA)
    /** 0 = Normal, 1 = Grande, 2 = Muy grande. */
    val tamano = mutableIntStateOf(0)
    val TAMANOS = listOf("Normal", "Grande", "Muy grande")
    /** Ajuste a mano de la sincronía por canción (ms; + = la letra va después). Solo dura la sesión. */
    val ajustes = androidx.compose.runtime.mutableStateMapOf<Long, Long>()
    private val ESCALAS = listOf(1f, 1.12f, 1.23f)
    fun escala(): Float = ESCALAS.getOrElse(tamano.intValue) { 1f }

    private fun prefs(c: Context) = c.getSharedPreferences("reproductor", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        val p = prefs(c)
        estilo.value = EstiloLetraRepro.entries.firstOrNull { it.name == p.getString("estilo_letra", null) } ?: EstiloLetraRepro.ANCHA
        deSiempre.value = EstiloLetraRepro.deSiempre.firstOrNull { it.name == p.getString("letra_de_siempre", null) } ?: estilo.value.takeUnless { it.enEscena } ?: EstiloLetraRepro.ANCHA
        tamano.intValue = p.getInt("tamano_letra", 0).coerceIn(0, 2)
    }

    /** Cómo se dice en Ajustes. */
    val nombre: String get() = estilo.value.let { if (it.enEscena) it.nombre else "La de siempre" }

    fun ponerEstilo(c: Context, e: EstiloLetraRepro) {
        estilo.value = e
        if (!e.enEscena) deSiempre.value = e
        prefs(c).edit().putString("estilo_letra", e.name).putString("letra_de_siempre", deSiempre.value.name).apply()
    }

    fun ponerTamano(c: Context, t: Int) {
        tamano.intValue = t
        prefs(c).edit().putInt("tamano_letra", t).apply()
    }
}

private fun mezcla(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * El reproductor predeterminado. De arriba a abajo: "Sonando desde"
 * y ⋮, la portada (con "Ver video" si hay), título/artista/corazón, las herramientas (Abajo: píldoras que se deslizan
 * de lado; Lateral: columna a la derecha de la portada y la letra debajo), la barra, los controles y "A continuación",
 * que se jala para abrir la cola. Gestos de la portada: tocar = letra; doble toque a un lado = ±10 s (cada toque
 * suma); mantener = 2×; deslizar a los lados = cambiar de canción; jalar arriba/abajo = Lateral/Abajo.
 */
@Composable
fun ReproductorOnix(
    state: PlayerState,
    liked: Boolean,
    actions: PlayerActions,
    onClose: () -> Unit,
    onOpenMenu: () -> Unit,
    /** Tocar el título = opciones de la canción; mantenerlo = la rueda (OnixApp decide por el dedo). */
    onMenuCancion: (() -> Unit)? = null,
    sonandoDesde: String? = null,
    onCompartir: (() -> Unit)? = null,
    onAgregarAPlaylist: (() -> Unit)? = null,
    onComentarios: (() -> Unit)? = null,
    dobleVelocidad: Int = DOBLE_NO,
    remota: Boolean = false,
    onDescargar: () -> Unit = {},
    avanceDescarga: dev.moros.onix.data.Avance? = null,
    descargada: Boolean = false,
    onDetenerDescarga: () -> Unit = {},
    onArtista: (() -> Unit)? = null,
    enVivo: Boolean = false,
    videoclip: String? = null,
    enVideo: Boolean = false,
    onVideo: (Boolean) -> Unit = {},
    vistaVideo: @Composable (Modifier) -> Unit = {},
    alTerminar: AlTerminar,
    onAlTerminar: (AlTerminar) -> Unit,
    velocidad: Float,
    onVelocidad: () -> Unit,
    /** Ponerla directo, sin abrir su hoja (el 33 / 45 / 78 de Disco). */
    onElegirVelocidad: (Float) -> Unit = {},
    onTemporizador: () -> Unit,
    onEcualizador: () -> Unit,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onReorderShuffled: (List<Int>) -> Unit,
    /** Deslizar una canción de la cola a la izquierda: agregarla a una playlist. */
    onAgregarCancion: (dev.moros.onix.data.Song) -> Unit = {},
    /** Aviso de fallo de la que suena: tarjeta sobre la portada. */
    aviso: dev.moros.onix.data.AvisoFallo? = null,
    /** Lo corto del fallo junto al artista ("Bloqueo de YouTube") mientras la que suena no puede sonar. */
    avisoCorto: String? = null,
    onAvisoGuia: () -> Unit = {},
    onAvisoCerrar: () -> Unit = {},
    onAvisoReintentar: (() -> Unit)? = null,
    /** El corazón de la que está entrando en una mezcla: después del golpe es el que se ve. */
    esFavorita: (dev.moros.onix.data.Song) -> Boolean = { false },
    onAlternarFavorita: (dev.moros.onix.data.Song) -> Unit = {},
) {
    val estilo = estiloDelReproductor(enVideo)
    val fondoPropio = rememberFondoPara(estilo, state.song)
    val propia = if (estilo == EstiloRepro.GALERIA && fondoPropio == null) rememberBaseDeGaleria(state.song) else null
    ConEstiloDeReproductor(propia = propia) { ConTonoDeLaPortada(state.song, desfaseLetra(state, enVideo), papel = propia != null, conFondoPropio = fondoPropio != null) {
    MedirCuadros("Reproductor")
    val e = Onix.reproductor
    val song = state.song
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val densidad = LocalDensity.current

    remember {
        HerramientasReproductor.cargar(context)
        LetraReproductor.cargar(context)
        VistaSalida.cargar(context)
        VistaMezcla.cargar(context)
    }
    // Disco cambia lo de en medio; con el videoclip puesto se ve como siempre, porque ahí lo que importa es el cuadro.
    val enDisco = Onix.current.source.reproductor.diseno == dev.moros.onix.theme.DisenoReproductor.VINILO && !enVideo
    val fondoDisco = if (enDisco) rememberFondoDisco() else null
    // Fuera de Galería la pantalla es oscura aunque la app sea clara. Disco pone los suyos con el color de la canción.
    if (propia != null) dev.moros.onix.theme.IconosDelSistema(clara = true)
    else if (fondoDisco == null || fondoPropio != null) dev.moros.onix.theme.IconosDelSistemaClaros()
    HojasOscuras(propia == null)
    // Donde no hay un lugar propio para la salida de audio, va en el asa de la cola. Los otros diseños la dicen arriba cuando no es el
    // celular; para cambiarla, el ⋮.
    var cabeSalida by remember(enDisco, estilo) { mutableStateOf(!enDisco) }
    /** A sangre, Foto completa y Galería la cola se abre con su botón; Con la cola ya la trae puesta. */
    val conAsa = estilo == null || estilo == EstiloRepro.PASILLO
    var mostrarSalida by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (mostrarSalida) HojaSalida(state.isPlaying) { mostrarSalida = false }
    val abajo by HerramientasReproductor.abajo
    val letraElegida by LetraReproductor.estilo
    val estiloLetra = if (letraElegida.enEscena) LetraReproductor.deSiempre.value else letraElegida
    val escalaLetra = LetraReproductor.escala()

    // 0 = Lateral, 1 = Abajo. Lo mueve el dedo al jalar la portada; al soltar se asienta.
    val disposicion = remember { Animatable(if (abajo) 1f else 0f) }
    var jalandoPortada by remember { mutableStateOf(false) }
    LaunchedEffect(abajo) {
        val meta = if (abajo) 1f else 0f
        if (!jalandoPortada && disposicion.value != meta) {
            disposicion.animateTo(meta, tween((230 + kotlin.math.abs(meta - disposicion.value) * 90).toInt(), easing = ASENTAR))
        }
    }

    // ── La cola: 0 = cerrada, 0.5 = a la mitad, 1 = completa. Se mueve con el dedo y se asienta en la más cercana. ──
    var colaP by remember { mutableFloatStateOf(0f) }
    val trabajoCola = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val recorridoCola = remember { floatArrayOf(1f) }
    fun ponerCola(p: Float) {
        trabajoCola[0]?.cancel()
        colaP = p.coerceIn(0f, 1f)
    }
    /** [velArriba] en px/s (positivo = hacia arriba, abriendo). */
    fun soltarCola(velArriba: Float, meta: Float? = null) {
        val p = colaP
        val destino = meta ?: if (kotlin.math.abs(velArriba) > 1100f) {
            // Jalón rápido de verdad: a la siguiente posición en esa dirección.
            if (velArriba > 0f) ANCLAS_COLA.firstOrNull { it > p + 0.02f } ?: 1f else ANCLAS_COLA.lastOrNull { it < p - 0.02f } ?: 0f
        } else {
            ANCLAS_COLA.minBy { kotlin.math.abs(it - p) }
        }
        trabajoCola[0]?.cancel()
        trabajoCola[0] = alcance.launch {
            androidx.compose.animation.core.animate(
                p, destino, initialVelocity = velArriba / recorridoCola[0],
                animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
            ) { x, _ -> colaP = x.coerceIn(0f, 1f) }
        }
    }
    val colaMontada by remember { derivedStateOf { colaP > 0f } }

    // ── La letra ──
    var letraAbierta by remember { mutableStateOf(false) }
    LaunchedEffect(enVivo) { if (enVivo) letraAbierta = false }
    val letra = rememberLetra(song, cargar = letraAbierta || !enVivo && (letraElegida.enEscena || !abajo && !enDisco && estilo == null))
    val traduccion = recordarTraduccion(song, letra)
    // Las que llenan la pantalla necesitan los tiempos; sin ellos la letra sale donde siempre. Mientras se busca, ya se ve su escena.
    val enEscena = letraAbierta && letraElegida.enEscena && !enVideo && (letra == null || letra is Letras.Letra.Sincronizada)
    // La letra sale de la portada y regresa a ella: hasta que llena la pantalla se ven las dos cosas.
    val entraLetra = remember { Animatable(0f) }
    val escenaTapa by remember { derivedStateOf { entraLetra.value >= 1f } }
    val marco = remember { MarcoDePortada() }
    val showLyrics = letraAbierta && !enEscena
    // El aviso de que algo falló va sobre la portada: tapado no serviría.
    LaunchedEffect(aviso) { if (aviso != null && letraElegida.enEscena) letraAbierta = false }
    // Recortar a quien sale tarda: se hace desde que empieza la canción (y la que sigue), no hasta que se abre la letra.
    if (letraElegida == EstiloLetraRepro.DETRAS && !enVivo) {
        val sigue = state.upNext.firstOrNull()?.song
        LaunchedEffect(song?.id, sigue?.id, RecorteEnLetra.de(song?.id), RecorteEnLetra.de(sigue?.id)) {
            for (s in listOfNotNull(song, sigue)) if (RecorteEnLetra.de(s.id)) dev.moros.onix.data.Artwork.load(context, s.uri, 800)?.let { dev.moros.onix.data.Recortes.de(context, it, dev.moros.onix.data.Recortes.origen(s)) }
        }
    }
    if (!enVivo) AdelantarBrillos(state.upNext.firstOrNull()?.song)
    // Ancha y Enfoque: la portada se transforma en la caja de la letra (0 → 1).
    val apertura = remember { Animatable(0f) }
    LaunchedEffect(showLyrics, estiloLetra) {
        apertura.animateTo(if (showLyrics && estiloLetra != EstiloLetraRepro.PORTADA) 1f else 0f, tween(360, easing = ASENTAR))
    }
    // Ancha: 0 = normal, 1 = ampliada (tapa el título y baja hasta los controles), 2 = pantalla completa.
    var amplia by remember { mutableFloatStateOf(0f) }
    val trabajoLetra = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    // Cuántos px crece la caja en cada tramo (0→1 y 1→2): así la orilla de abajo sigue al dedo 1 a 1.
    val pasoLetra = remember { floatArrayOf(400f, 600f) }
    fun pxDe(n: Float) = if (n <= 1f) n * pasoLetra[0] else pasoLetra[0] + (n - 1f) * pasoLetra[1]
    fun nivelDe(px: Float) = if (px <= pasoLetra[0]) px / pasoLetra[0] else 1f + (px - pasoLetra[0]) / pasoLetra[1]
    fun asentarLetra(meta: Float, velocidadNiveles: Float = 0f) {
        trabajoLetra[0]?.cancel()
        trabajoLetra[0] = alcance.launch {
            androidx.compose.animation.core.animate(
                amplia, meta, initialVelocity = velocidadNiveles,
                animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
            ) { x, _ -> amplia = x.coerceIn(0f, 2f) }
        }
    }
    LaunchedEffect(showLyrics) { if (!showLyrics && amplia > 1f) asentarLetra(1f) }
    val cajaLetra = remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    // ── Lo de los diseños que no son el Clásico ──
    var sola by remember(estilo) { mutableStateOf(false) }
    val gestos = if (estilo == null) null else rememberGestosPortada(
        state, actions, enVivo, dobleVelocidad,
        onTocar = { if (estilo == EstiloRepro.FOTO && !letraAbierta) sola = !sola else letraAbierta = !letraAbierta },
        vertical = if (estilo == EstiloRepro.COLA) null else JalonVertical(
            base = { -colaP }, tramo = { recorridoCola[0] }, soloArriba = true,
            alMover = { ponerCola(-it) }, alSoltar = { v, _ -> soltarCola(-v * 1000f) },
        ),
        lado = { x, ancho -> if (estilo != EstiloRepro.PASILLO) 0 else if (x < ancho * 0.18f) -1 else if (x > ancho * 0.82f) 1 else 0 },
        paso = { ancho -> pasoDe(estilo, ancho, density) },
    )
    val tira = gestos?.let { rememberTira(state, it, lejos = if (estilo == EstiloRepro.PASILLO) 2 else 1) }
    val abreLetra = animateFloatAsState(if (showLyrics) 1f else 0f, tween(320, easing = ASENTAR), label = "abreLetra")
    val datos = if (gestos == null || tira == null) null else DatosRepro(
        state = state, liked = liked, actions = actions, onClose = onClose, onOpenMenu = onOpenMenu, onMenuCancion = onMenuCancion,
        sonandoDesde = sonandoDesde, dobleVelocidad = dobleVelocidad,
        remota = remota, descargada = descargada, avanceDescarga = avanceDescarga, onDescargar = onDescargar,
        onDetenerDescarga = onDetenerDescarga, onArtista = onArtista, enVivo = enVivo, videoclip = videoclip, onVideo = onVideo,
        alTerminar = alTerminar, onAlTerminar = onAlTerminar,
        herramientas = herramientas(onAgregarAPlaylist, onCompartir, onComentarios, enVivo, velocidad, onVelocidad, onTemporizador, onEcualizador, remota, descargada, avanceDescarga, onDescargar, onDetenerDescarga),
        onSalida = { mostrarSalida = true }, aviso = aviso, avisoCorto = avisoCorto, onAvisoGuia = onAvisoGuia, onAvisoCerrar = onAvisoCerrar,
        onAvisoReintentar = onAvisoReintentar, esFavorita = esFavorita, onAlternarFavorita = onAlternarFavorita, traduccion = traduccion,
        conLetra = showLyrics, onLetra = { letraAbierta = it }, onCola = { soltarCola(0f, 1f) }, gestos = gestos, tira = tira, sola = sola,
        abreLetra = abreLetra,
    )

    BackHandler {
        when {
            colaP > 0.01f -> soltarCola(0f, 0f)
            sola -> sola = false
            !enDisco && estilo == null && showLyrics && estiloLetra == EstiloLetraRepro.ANCHA && amplia > 1.01f -> asentarLetra(1f)
            letraAbierta -> letraAbierta = false
            else -> onClose()
        }
    }

    val asaLetra: @Composable () -> Unit = {
        AsaLetra(
            nivel = { amplia },
            onJalar = { dy, base ->
                trabajoLetra[0]?.cancel()
                amplia = nivelDe((pxDe(base) + dy).coerceIn(0f, pxDe(2f)))
            },
            onSoltar = { excursion, velPxMs, base ->
                if (excursion < 7f) {
                    asentarLetra(if (base >= 1.5f) 1f else kotlin.math.round(base) + 1f)
                } else {
                    // A dónde llegaría con el impulso del dedo; se queda en el nivel más cercano a eso.
                    val proyectado = (pxDe(amplia) + velPxMs * 160f).coerceIn(0f, pxDe(2f))
                    val meta = listOf(0f, 1f, 2f).minBy { kotlin.math.abs(pxDe(it) - proyectado) }
                    val tramo = if (amplia < 1f) pasoLetra[0] else pasoLetra[1]
                    asentarLetra(meta, (velPxMs * 1000f / tramo).coerceIn(-12f, 12f))
                }
            },
        )
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } }, // no deja pasar toques a la biblioteca
    ) {
        // Con la cola abierta por completo no se alcanza a ver: ahí no se mueve.
        val colaTapa by remember { derivedStateOf { colaP > 0.95f } }
        val alto = maxHeight
        val arribaInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val abajoInset = with(densidad) { WindowInsets.navigationBars.getBottom(this).toDp() }
        CompositionLocalProvider(LocalMarcoPortada provides marco) { Tapable(escenaTapa) {
        if (fondoDisco != null) FondoDelReproductor(song, fondoPropio, anda = state.isPlaying && !colaTapa, quietoPorVideo = enVideo) {
            Box(Modifier.fillMaxSize().drawBehind { drawRect(fondoDisco.value) })
        } else FondoDeEscena(estilo, datos, song, fondoPropio, propia != null, anda = state.isPlaying && !colaTapa, enVideo = enVideo, abajo = abajoInset)
        EstelaDeSalto()

        // ── El reproductor (detrás de la cola) ──
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val c = colaP
                scaleX = 1f - 0.035f * c
                scaleY = 1f - 0.035f * c
                alpha = 1f - 0.62f * c
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.25f)
            },
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                if (fondoDisco != null) {
                    EscenaDisco(
                        state = state, liked = liked, actions = actions, ancho = maxWidth, alto = maxHeight, fondo = { fondoDisco.value }, sobreFoto = fondoPropio != null,
                        onClose = onClose, onOpenMenu = onOpenMenu, onMenuCancion = onMenuCancion, sonandoDesde = sonandoDesde,
                        remota = remota, descargada = descargada, avanceDescarga = avanceDescarga, onDescargar = onDescargar,
                        onDetenerDescarga = onDetenerDescarga, onArtista = onArtista, enVivo = enVivo, videoclip = videoclip, onVideo = onVideo,
                        alTerminar = alTerminar, onAlTerminar = onAlTerminar, velocidad = velocidad, onVelocidad = onElegirVelocidad,
                        showLyrics = showLyrics, onLyrics = { letraAbierta = it }, traduccion = traduccion, escalaLetra = escalaLetra,
                        aviso = aviso, avisoCorto = avisoCorto, onAvisoGuia = onAvisoGuia, onAvisoCerrar = onAvisoCerrar,
                        onAvisoReintentar = onAvisoReintentar, esFavorita = esFavorita, onAlternarFavorita = onAlternarFavorita,
                    )
                    return@BoxWithConstraints
                }
                if (estilo != null && datos != null) {
                    EscenaFoster(estilo, datos, arribaInset) {
                        Column(Modifier.fillMaxSize()) {
                            ColaRepro(
                                state = state, onJump = onJump, onRemove = onRemove, onMove = onMove, onReorderShuffled = onReorderShuffled,
                                alTerminar = alTerminar, onAlTerminar = onAlTerminar, onAgregarAPlaylist = onAgregarCancion,
                                fondo = LocalTonoRepro.current.cola, onAleatorio = actions.onToggleShuffle, aLaVista = true,
                            )
                        }
                    }
                    return@BoxWithConstraints
                }
                val ancho = maxWidth - (e.margen * 2).dp
                // Lo que no es portada, en dp (cabeza, título, herramientas, barra, controles, "A continuación" y
                // sus separaciones). La portada toma el resto, sin pasarse del ancho.
                val fijoLateral = (e.cabeza + 8 + 16 + 64 + 16 + 40 + 8 + e.play + 16 + e.colaAlto).dp
                val fijoAbajo = fijoLateral + (16 + e.pildoraAlto).dp
                val ladoAbajo = minOf(ancho, maxHeight - fijoAbajo).coerceAtLeast(160.dp)
                val ladoLateral = minOf(ancho - (e.columna + e.separacion).dp, maxHeight - fijoLateral).coerceAtLeast(144.dp)
                Contenido(
                    state = state, liked = liked, actions = actions, onClose = onClose, onOpenMenu = onOpenMenu, onMenuCancion = onMenuCancion,
                    sonandoDesde = sonandoDesde, dobleVelocidad = dobleVelocidad, remota = remota, onDescargar = onDescargar,
                    avanceDescarga = avanceDescarga, descargada = descargada, onDetenerDescarga = onDetenerDescarga,
                    onArtista = onArtista, enVivo = enVivo, videoclip = videoclip, enVideo = enVideo, onVideo = onVideo,
                    vistaVideo = vistaVideo, alTerminar = alTerminar, onAlTerminar = onAlTerminar,
                    herramientas = herramientas(onAgregarAPlaylist, onCompartir, onComentarios, enVivo, velocidad, onVelocidad, onTemporizador, onEcualizador, remota, descargada, avanceDescarga, onDescargar, onDetenerDescarga),
                    ancho = ancho, ladoAbajo = ladoAbajo, ladoLateral = ladoLateral,
                    altoParaPortadaYLetra = (maxHeight - fijoLateral).coerceAtLeast(0.dp),
                    disposicion = { disposicion.value },
                    showLyrics = showLyrics, onLyrics = { letraAbierta = it },
                    onCabeSalida = { cabeSalida = it }, onAbrirSalida = { mostrarSalida = true },
                    onJalarPortada = { valor -> jalandoPortada = true; alcance.launch { disposicion.snapTo(valor.coerceIn(0f, 1f)) } },
                    onSoltarPortada = { velocidadPxMs, tramo ->
                        val proyectado = disposicion.value + (velocidadPxMs * 70f / tramo).coerceIn(-0.38f, 0.38f)
                        val nuevo = proyectado >= 0.5f
                        HerramientasReproductor.poner(context, nuevo)
                        alcance.launch {
                            val meta = if (nuevo) 1f else 0f
                            disposicion.animateTo(meta, tween((230 + kotlin.math.abs(meta - disposicion.value) * 90).toInt(), easing = ASENTAR))
                            jalandoPortada = false
                        }
                    },
                    desdeDisposicion = { disposicion.value },
                    letra = letra, traduccion = traduccion, estiloLetra = estiloLetra, escalaLetra = escalaLetra,
                    apertura = { apertura.value }, amplia = { amplia },
                    asaLetra = asaLetra, pasoLetra = pasoLetra,
                    onCaja = { cajaLetra.value = it },
                    ocultarCaja = { amplia > 1.01f },
                    aviso = aviso, avisoCorto = avisoCorto, onAvisoGuia = onAvisoGuia, onAvisoCerrar = onAvisoCerrar,
                    onAvisoReintentar = onAvisoReintentar, esFavorita = esFavorita, onAlternarFavorita = onAlternarFavorita,
                )
            }
        }

        // ── "A continuación" / la cola ──
        // Sin asa, cerrada queda escondida completa.
        val recorrido = (if (conAsa) alto - arribaInset - abajoInset - e.colaAlto.dp else alto - arribaInset).coerceAtLeast(1.dp)
        val recorridoPx = with(densidad) { recorrido.toPx() }
        recorridoCola[0] = recorridoPx.coerceAtLeast(1f)
        // La lista también jala la cola: si está hasta arriba y jalas hacia abajo, baja la cola; si la cola no está
        // completa y subes, primero sube la cola.
        val conexion = remember {
            object : NestedScrollConnection {
                var movida = false
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && available.y < 0f && colaP < 1f) {
                        movida = true
                        ponerCola(colaP - available.y / recorridoCola[0])
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 0f) {
                        movida = true
                        ponerCola(colaP - available.y / recorridoCola[0])
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (!movida) return Velocity.Zero
                    movida = false
                    soltarCola(-available.y)
                    return available
                }
            }
        }
        if (conAsa || colaMontada) Column(
            Modifier
                .fillMaxWidth()
                .height(alto - arribaInset)
                .offset { IntOffset(0, (arribaInset.toPx() + (1f - colaP) * recorridoPx).toInt()) }
                .clip(RoundedCornerShape(topStart = e.radioCola.dp, topEnd = e.radioCola.dp))
                .background(LocalTonoRepro.current.cola)
                .border(1.dp, e.colaBorde, RoundedCornerShape(topStart = e.radioCola.dp, topEnd = e.radioCola.dp)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Con poco alto, el botón queda fuera del gesto que abre la cola.
                if (!cabeSalida) {
                    Spacer(Modifier.width(e.margen.dp))
                    CapsulaSalida(LocalTonoRepro.current, soloIcono = true) { mostrarSalida = true }
                }
                AsaCola(
                    state = state,
                    alTerminar = alTerminar,
                    sonandoDesde = sonandoDesde,
                    giro = { colaP },
                    onJalar = { dyPx, desde -> ponerCola(desde - dyPx / recorridoPx) },
                    onSoltar = { distanciaPx, velocidadPxMs, base ->
                        // Un toque: cerrada → completa; abierta (mitad o completa) → cerrada.
                        if (kotlin.math.abs(distanciaPx) < 7f) soltarCola(0f, if (base < 0.25f) 1f else 0f)
                        else soltarCola(velocidadPxMs * 1000f)
                    },
                    desde = { colaP },
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .nestedScroll(conexion)
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { d -> ponerCola(colaP - d / recorridoPx) },
                        onDragStopped = { v -> soltarCola(-v) },
                    )
                    .graphicsLayer { alpha = ((colaP - 0.02f) / 0.25f).coerceIn(0f, 1f) }
                    .padding(horizontal = 8.dp)
                    .padding(bottom = abajoInset),
            ) {
                // Mientras está cerrada no se arma la lista (nadie la ve).
                if (colaMontada) {
                    ColaRepro(
                        state = state, onJump = onJump, onRemove = onRemove, onMove = onMove,
                        onReorderShuffled = onReorderShuffled, alTerminar = alTerminar, onAlTerminar = onAlTerminar,
                        onAgregarAPlaylist = onAgregarCancion, fondo = LocalTonoRepro.current.cola,
                        onAleatorio = actions.onToggleShuffle,
                    )
                }
            }
        }

        // ── Letra a pantalla completa (Ancha, nivel 2): la caja crece desde su lugar hasta llenar la pantalla ──
        val rect = cajaLetra.value
        if (rect != null && amplia <= 1.01f) pasoLetra[1] = (constraints.maxHeight - rect.bottom).coerceAtLeast(160f)
        if (!enDisco && estilo == null && showLyrics && estiloLetra == EstiloLetraRepro.ANCHA && amplia > 1.01f && rect != null) {
            val f = (amplia - 1f).coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxSize().layout { medible, limites ->
                    val w = mezcla(rect.width, limites.maxWidth.toFloat(), f).roundToInt()
                    val h = mezcla(rect.height, limites.maxHeight.toFloat(), f).roundToInt()
                    val p = medible.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                    layout(limites.maxWidth, limites.maxHeight) {
                        p.place(mezcla(rect.left, 0f, f).roundToInt(), mezcla(rect.top, 0f, f).roundToInt())
                    }
                },
            ) {
                LetraCaja(
                    state = state, traduccion = traduccion, tamano = 26f * escalaLetra, radio = e.radioPortada.dp * (1f - f),
                    actions = actions, onPortada = { letraAbierta = false },
                    arriba = arribaInset * f, abajo = abajoInset * f, completa = f >= 0.55f,
                    asa = asaLetra,
                )
            }
        }
        } }
        LetraEnEscena(enEscena, letraElegida, state, traduccion, LocalDesfaseLetra.current, velocidad, actions, entraLetra, marco) { letraAbierta = false }
    }
} } }

/** Lo de hasta atrás de cada diseño: detrás también de la hora y de los botones del celular. */
@Composable
private fun FondoDeEscena(estilo: EstiloRepro?, datos: DatosRepro?, song: dev.moros.onix.data.Song?, propio: dev.moros.onix.data.FondoPropio?, papel: Boolean, anda: Boolean, enVideo: Boolean, abajo: Dp) {
    if (estilo == EstiloRepro.FOTO && datos != null) return FondoFoto(datos, abajo)
    val e = Onix.reproductor
    FondoDelReproductor(song, propio, anda = anda, quietoPorVideo = enVideo) {
        when {
            estilo == EstiloRepro.SANGRE && datos != null -> FondoSangre(datos)
            papel -> {
                val color by animateColorAsState(e.base, tween(700), label = "papel")
                Box(Modifier.fillMaxSize().drawBehind { drawRect(color) })
            }
            else -> FondoDeLaPortada(song)
        }
    }
    if (estilo == EstiloRepro.SANGRE && datos != null) VeloSangre(datos)
}

/** El fondo propio que se ve en [estilo]: donde la portada llega a las orillas no hay ninguno, serían dos fotos encimadas. */
@Composable
private fun rememberFondoPara(estilo: EstiloRepro?, song: dev.moros.onix.data.Song?): dev.moros.onix.data.FondoPropio? =
    if (estilo?.sobreFoto == true) null else rememberFondoPropio(song)

private val SIN_ACCIONES = PlayerActions({}, {}, {}, {}, {}, {})

/** Un diseño con [state] y nada que se pueda tocar, para escogerlo en Ajustes. Sin barras del sistema: lo de arriba va en su lugar con 24 dp. */
@Composable
internal fun ReproductorDeMuestra(cual: EstiloRepro, state: PlayerState) {
    val estilo = cual.takeIf { it != EstiloRepro.CLASICO }
    val song = state.song
    val fondoPropio = rememberFondoPara(estilo, song)
    val propia = if (estilo == EstiloRepro.GALERIA && fondoPropio == null) rememberBaseDeGaleria(song) else null
    ConEstiloDeReproductor(propia = propia) {
        ConTonoDeLaPortada(song, 0L, papel = propia != null, conFondoPropio = fondoPropio != null) {
            val e = Onix.reproductor
            val traduccion = recordarTraduccion(song, null)
            val gestos = remember { GestosPortada() }
            val tira = rememberTira(state, gestos, lejos = if (estilo == EstiloRepro.PASILLO) 2 else 1)
            val cerrada = remember { mutableStateOf(0f) }
            val nada = {}
            val deMuestra = herramientas(nada, nada, nada, false, 1f, nada, nada, nada, false, false, null, nada, nada)
            val datos = DatosRepro(
                state = state, liked = false, actions = SIN_ACCIONES, onClose = nada, onOpenMenu = nada, onMenuCancion = null, sonandoDesde = "Tu biblioteca",
                dobleVelocidad = DOBLE_NO, remota = false, descargada = false, avanceDescarga = null,
                onDescargar = nada, onDetenerDescarga = nada, onArtista = null, enVivo = false, videoclip = null, onVideo = {}, alTerminar = AlTerminar.SEGUIR,
                onAlTerminar = {}, herramientas = deMuestra, onSalida = nada, aviso = null, avisoCorto = null, onAvisoGuia = nada, onAvisoCerrar = nada,
                onAvisoReintentar = null, esFavorita = { false }, onAlternarFavorita = {}, traduccion = traduccion, conLetra = false, onLetra = {}, onCola = nada,
                gestos = gestos, tira = tira, sola = false, abreLetra = cerrada,
            )
            val arriba = 24.dp
            FondoDeEscena(estilo, datos, song, fondoPropio, propia != null, anda = false, enVideo = false, abajo = 0.dp)
            BoxWithConstraints(Modifier.fillMaxSize().padding(top = arriba)) {
                if (estilo != null) EscenaFoster(estilo, datos, arriba) {
                    Column(Modifier.fillMaxSize()) {
                        ColaRepro(
                            state = state, onJump = {}, onRemove = {}, onMove = { _, _ -> }, onReorderShuffled = {}, alTerminar = AlTerminar.SEGUIR,
                            onAlTerminar = {}, onAgregarAPlaylist = {}, fondo = LocalTonoRepro.current.cola, aLaVista = true,
                        )
                    }
                } else {
                    val ancho = maxWidth - (e.margen * 2).dp
                    val fijo = (e.cabeza + 8 + 16 + 64 + 16 + 40 + 8 + e.play + 16 + e.colaAlto).dp
                    val lado = minOf(ancho, maxHeight - fijo - (16 + e.pildoraAlto).dp).coerceAtLeast(160.dp)
                    Contenido(
                        state = state, liked = false, actions = SIN_ACCIONES, onClose = nada, onOpenMenu = nada, onMenuCancion = null, sonandoDesde = "Tu biblioteca",
                        dobleVelocidad = DOBLE_NO, remota = false, onDescargar = nada, avanceDescarga = null, descargada = false, onDetenerDescarga = nada,
                        onArtista = null, enVivo = false, videoclip = null, enVideo = false, onVideo = {}, vistaVideo = {}, alTerminar = AlTerminar.SEGUIR,
                        onAlTerminar = {}, herramientas = deMuestra,
                        ancho = ancho, ladoAbajo = lado, ladoLateral = lado, altoParaPortadaYLetra = maxHeight - fijo, disposicion = { 1f }, showLyrics = false,
                        onLyrics = {}, onCabeSalida = {}, onAbrirSalida = nada, onJalarPortada = {}, onSoltarPortada = { _, _ -> }, desdeDisposicion = { 1f },
                        letra = null, traduccion = traduccion, estiloLetra = EstiloLetraRepro.PORTADA, escalaLetra = 1f, apertura = { 0f }, amplia = { 0f },
                        asaLetra = {}, pasoLetra = remember { floatArrayOf(400f, 600f) }, onCaja = {}, ocultarCaja = { false },
                        esFavorita = { false }, onAlternarFavorita = {},
                    )
                }
                if (estilo == null || estilo == EstiloRepro.PASILLO) {
                    val forma = RoundedCornerShape(topStart = e.radioCola.dp, topEnd = e.radioCola.dp)
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(forma).background(LocalTonoRepro.current.cola).border(1.dp, e.colaBorde, forma)) {
                        AsaCola(state, AlTerminar.SEGUIR, null, giro = { 0f }, onJalar = { _, _ -> }, onSoltar = { _, _, _ -> }, desde = { 0f })
                    }
                }
            }
        }
    }
}

/** El diseño que dibuja el reproductor; null = el Clásico, que también es el de Disco y el de los videos (ahí lo que importa es el cuadro). */
@Composable
internal fun estiloDelReproductor(enVideo: Boolean): EstiloRepro? = ReproductorElegido.estilo
    .takeIf { it != EstiloRepro.CLASICO && !enVideo && Onix.current.source.reproductor.diseno != dev.moros.onix.theme.DisenoReproductor.VINILO }

/** Los colores de Galería para la que suena. Mientras llega la portada se quedan los de antes, para que el papel no parpadee. */
@Composable
private fun rememberBaseDeGaleria(song: dev.moros.onix.data.Song?): dev.moros.onix.theme.BaseDeTema {
    val chica = rememberArtwork(song?.uri, 48.dp)
    var color by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(chica) { chica?.let { img -> color = withContext(Dispatchers.Default) { colorDominante(img) } } }
    return remember(color) { dev.moros.onix.theme.baseDeGaleria(color) }
}

/** El tono de la portada para las píldoras y la cola (cambia suave con la canción). */
internal val LocalTonoRepro = androidx.compose.runtime.compositionLocalOf<dev.moros.onix.theme.TonoReproductor> { error("Falta ConTonoDeLaPortada") }

/** Cuánto se corre la letra (ms): el desfase del video más el ajuste a mano. */
private val LocalDesfaseLetra = androidx.compose.runtime.compositionLocalOf { 0L }

/**
 * En video suena el audio del videoclip, que suele traer intro: la letra (medida con la canción) se corre lo que el
 * video dura de más. Más el ajuste a mano de esta canción.
 */
@Composable
private fun desfaseLetra(state: PlayerState, enVideo: Boolean): Long {
    val song = state.song ?: return 0L
    val video = if (enVideo && song.durationMs > 0 && state.durationMs > song.durationMs + 1500) {
        (state.durationMs - song.durationMs).coerceAtMost(120_000L)
    } else 0L
    return video + (LetraReproductor.ajustes[song.id] ?: 0L)
}

@Composable
private fun ConTonoDeLaPortada(
    song: dev.moros.onix.data.Song?, desfase: Long,
    /** En Galería la cola y las píldoras son del mismo papel: con el color vivo de la portada rompían la pared. */
    papel: Boolean = false,
    /** Detrás no va la portada, sino lo que se le puso: sus topes de luz no aplican. */
    conFondoPropio: Boolean = false,
    content: @Composable () -> Unit,
) {
    val e = Onix.reproductor
    val chica = rememberArtwork(song?.uri, 48.dp)
    val color by produceState<Color?>(null, chica) {
        val img = chica
        value = if (img == null) null else withContext(Dispatchers.Default) { colorDominante(img) }
    }
    val fondo = if (papel || conFondoPropio || e.deLaPortada) null else rememberFondoDePortada(song?.uri)?.de
    val meta = e.tonoDe(if (papel) null else color, fondo)
    val pildora by animateColorAsState(meta.pildora, tween(700), label = "pildora")
    val borde by animateColorAsState(meta.pildoraBorde, tween(700), label = "borde")
    val cola by animateColorAsState(meta.cola, tween(700), label = "cola")
    androidx.compose.runtime.CompositionLocalProvider(
        LocalTonoRepro provides dev.moros.onix.theme.TonoReproductor(pildora, borde, cola),
        LocalDesfaseLetra provides desfase,
        LocalMomentoCruce provides rememberMomentoCruce(song),
        LocalFondoRepro provides fondo,
        content = content,
    )
}

/** El color que más hay en la portada: 48×48, sin casi negros, casi blancos ni transparentes; cubetas de 16 tonos. */
internal fun colorDominante(img: ImageBitmap): Color? = runCatching {
    val original = img.asAndroidBitmap()
    val suave = if (original.config == Bitmap.Config.HARDWARE) original.copy(Bitmap.Config.ARGB_8888, false) else original
    val chico = Bitmap.createScaledBitmap(suave, 48, 48, true)
    val px = IntArray(48 * 48)
    chico.getPixels(px, 0, 48, 0, 0, 48, 48)
    val cubetas = HashMap<Int, IntArray>()
    for (c in px) {
        val a = c ushr 24
        if (a < 230) continue
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val l = (r + g + b) / 3
        if (l < 48 || l > 244) continue
        val clave = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
        val celda = cubetas.getOrPut(clave) { IntArray(4) }
        celda[0]++; celda[1] += r; celda[2] += g; celda[3] += b
    }
    val mejor = cubetas.values.maxByOrNull { it[0] } ?: return@runCatching null
    Color(mejor[1] / mejor[0], mejor[2] / mejor[0], mejor[3] / mejor[0])
}.getOrNull()

private val ANCLAS_COLA = listOf(0f, 0.5f, 1f)

private fun herramientas(
    onAgregarAPlaylist: (() -> Unit)?,
    onCompartir: (() -> Unit)?,
    onComentarios: (() -> Unit)?,
    enVivo: Boolean,
    velocidad: Float,
    onVelocidad: () -> Unit,
    onTemporizador: () -> Unit,
    onEcualizador: () -> Unit,
    remota: Boolean,
    descargada: Boolean,
    avanceDescarga: dev.moros.onix.data.Avance?,
    onDescargar: () -> Unit,
    onDetenerDescarga: () -> Unit,
): List<Herramienta> = buildList {
    onAgregarAPlaylist?.let { add(Herramienta("Añadir a playlist", IconosRepro.aPlaylist, it)) }
    onComentarios?.let { add(Herramienta("Comentarios", IconosRepro.comentarios, it)) }
    // Descargar (solo canciones de internet): tocar mientras baja la detiene.
    if (remota && !enVivo) {
        // Mientras baja solo cambia el ícono (el texto sigue en "Descargar"); al terminar, "Descargada".
        val estado = when {
            avanceDescarga != null -> 1
            descargada -> 2
            else -> 0
        }
        add(
            Herramienta(
                if (estado == 2) "Descargada" else "Descargar",
                IconosRepro.descargar,
                when (estado) { 1 -> onDetenerDescarga; 2 -> ({}); else -> onDescargar },
                vivo = { tam -> IconoDescarga(estado, avanceDescarga?.progreso ?: 0f, tam) },
            ),
        )
    }
    onCompartir?.let { add(Herramienta("Compartir", IconosRepro.compartir, it)) }
    if (!enVivo) add(Herramienta(if (velocidad == 1f) "Velocidad" else "Velocidad · ${velocidad}×", IconosRepro.velocidad, onVelocidad, puesta = velocidad != 1f))
    add(Herramienta("Temporizador", IconosRepro.temporizador, onTemporizador))
    add(Herramienta("Ecualizador", IconosRepro.ecualizador, onEcualizador))
}

/** La letra de lo que suena; solo se busca cuando hace falta ([cargar]). */
@Composable
private fun rememberLetra(song: dev.moros.onix.data.Song?, cargar: Boolean): Letras.Letra? {
    val context = LocalContext.current
    val inicial = remember(song?.id) { song?.let { Letras.enMemoria(it) } }
    // "Buscar otra vez" o que vuelva la red: se busca de nuevo (lo ya encontrado sale al instante de la memoria).
    val intento by Letras.intento.collectAsState()
    val red by dev.moros.onix.data.EstadoRed.hay.collectAsState()
    val letra by produceState(inicial, song?.id, cargar, intento, red) {
        val ya = song?.let { Letras.enMemoria(it) }
        value = ya
        if (ya == null && cargar && song != null) value = Letras.de(context, song)
    }
    return letra
}

internal fun crecimientoPortadaLateral(anchoLibre: Dp, altoLibre: Dp, progreso: Float): Dp =
    minOf(24.dp, anchoLibre, altoLibre).coerceAtLeast(0.dp) * progreso.coerceIn(0f, 1f)

@Composable
private fun Contenido(
    state: PlayerState,
    liked: Boolean,
    actions: PlayerActions,
    onClose: () -> Unit,
    onOpenMenu: () -> Unit,
    onMenuCancion: (() -> Unit)?,
    sonandoDesde: String?,
    dobleVelocidad: Int,
    remota: Boolean,
    onDescargar: () -> Unit,
    avanceDescarga: dev.moros.onix.data.Avance?,
    descargada: Boolean,
    onDetenerDescarga: () -> Unit,
    onArtista: (() -> Unit)?,
    enVivo: Boolean,
    videoclip: String?,
    enVideo: Boolean,
    onVideo: (Boolean) -> Unit,
    vistaVideo: @Composable (Modifier) -> Unit,
    alTerminar: AlTerminar,
    onAlTerminar: (AlTerminar) -> Unit,
    herramientas: List<Herramienta>,
    ancho: Dp,
    ladoAbajo: Dp,
    ladoLateral: Dp,
    altoParaPortadaYLetra: Dp,
    disposicion: () -> Float,
    showLyrics: Boolean,
    onLyrics: (Boolean) -> Unit,
    onCabeSalida: (Boolean) -> Unit,
    onAbrirSalida: () -> Unit,
    onJalarPortada: (Float) -> Unit,
    onSoltarPortada: (velocidadPxMs: Float, tramoPx: Float) -> Unit,
    desdeDisposicion: () -> Float,
    letra: Letras.Letra?,
    traduccion: Traduccion,
    estiloLetra: EstiloLetraRepro,
    escalaLetra: Float,
    apertura: () -> Float,
    amplia: () -> Float,
    asaLetra: @Composable () -> Unit,
    pasoLetra: FloatArray,
    onCaja: (androidx.compose.ui.geometry.Rect) -> Unit,
    ocultarCaja: () -> Boolean,
    aviso: dev.moros.onix.data.AvisoFallo? = null,
    avisoCorto: String? = null,
    onAvisoGuia: () -> Unit = {},
    onAvisoCerrar: () -> Unit = {},
    onAvisoReintentar: (() -> Unit)? = null,
    esFavorita: (dev.moros.onix.data.Song) -> Boolean,
    onAlternarFavorita: (dev.moros.onix.data.Song) -> Unit,
) = ConLetraElegida(reproductor = true) {
    // La cola y los bloques de Rolo conservan la tipografía del tema.
    val e = Onix.reproductor
    val song = state.song
    val densidad = LocalDensity.current
    val d = disposicion()
    val ap = apertura()
    // Cuánto se amplió la letra dentro del reproductor (0..1): tapa el título y baja hasta los controles.
    val a = when (estiloLetra) {
        EstiloLetraRepro.ENFOQUE -> ap
        EstiloLetraRepro.ANCHA -> amplia().coerceIn(0f, 1f) * ap
        else -> 0f
    }
    val ladoOriginal = lerp(ladoLateral, ladoAbajo, d)
    // Las herramientas se desvanecen y aparecen en su otro lugar (sin cruzar la pantalla), como la demo. Con la letra
    // ancha abierta se esconden.
    val alfaLateral = (if (d < 0.48f) suave((0.43f - d) / 0.43f) else 0f) * (1f - ap)
    val alfaAbajo = (if (d >= 0.48f) suave((d - 0.52f) / 0.48f) else 0f) * (1f - ap)
    // El hueco de las píldoras abre rápido al principio (1 − (1 − d)³).
    val huecoPildoras = (16 + e.pildoraAlto).dp * (1f - (1f - d) * (1f - d) * (1f - d))
    // Lateral: la letra debajo de la portada. Portada + letra + píldoras miden siempre lo mismo (los controles no se
    // mueven); sin letra sincronizada ese hueco se cierra suave.
    val lineas = (letra as? Letras.Letra.Sincronizada)?.lineas?.takeIf { it.isNotEmpty() && !enVivo }
    val conLinea by animateFloatAsState(if (lineas != null) 1f else 0f, tween(320, easing = ASENTAR), label = "linea")
    val huecoLetra = (ladoAbajo + (16 + e.pildoraAlto).dp - ladoOriginal - huecoPildoras)
        .coerceAtLeast(0.dp) * conLinea
    // Medidas que se toman con todo en reposo, para saber cuánto crece la letra al ampliarse.
    var tituloAlto by remember { mutableStateOf(56.dp) }
    var sobra by remember { mutableStateOf(0.dp) }
    // Darle a la portada parte del sobrante, sin agregar separadores ni encoger los blancos táctiles.
    val lateralSinLetra = (1f - 2f * d).coerceIn(0f, 1f) * (1f - conLinea)
    val margenNormal = e.margen.dp
    val margenMinimo = minOf(margenNormal, 6.dp)
    val extraAncho = (margenNormal - margenMinimo) * 2f
    val aumento = crecimientoPortadaLateral(
        anchoLibre = ancho + extraAncho - ladoOriginal - (e.columna + e.separacion).dp,
        altoLibre = altoParaPortadaYLetra - ladoOriginal - huecoPildoras - huecoLetra -
            (tituloAlto - 64.dp).coerceAtLeast(0.dp),
        progreso = if (enVivo || enVideo) 0f else lateralSinLetra,
    )
    val margenPortada = (margenNormal - aumento / 2f).coerceAtLeast(margenMinimo)
    val anchoPortadaYBarra = ancho + (margenNormal - margenPortada) * 2f
    val lado = ladoOriginal + aumento
    val region = lado + huecoLetra
    val cajaFinal = region + huecoPildoras + (16.dp + tituloAlto + sobra) * a
    pasoLetra[0] = with(densidad) { (huecoPildoras + 16.dp + tituloAlto + sobra).toPx() }.coerceAtLeast(120f)

    Column(Modifier.fillMaxSize()) {
        Cabeza(sonandoDesde, onClose, onOpenMenu)
        Spacer(Modifier.height(8.dp))
        if (ap <= 0f) {
            // Lateral: la columna de herramientas mide lo mismo que la portada (repartida a lo alto); la letra va abajo.
            // Hasta atrás: la luz de la portada se sale de su cuadro y no debe caer sobre las letras.
            Column(Modifier.zIndex(-1f).fillMaxWidth().padding(horizontal = margenPortada).height(region)) {
                Row(Modifier.fillMaxWidth().height(lado)) {
                    Box(Modifier.width(lado)) {
                        Box(Modifier.size(lado)) {
                            if (showLyrics && estiloLetra == EstiloLetraRepro.PORTADA) {
                                LetraCaja(
                                    state = state, traduccion = traduccion, tamano = 20f * escalaLetra, radio = e.radioPortada.dp,
                                    actions = actions, onPortada = { onLyrics(false) },
                                )
                            } else {
                                PortadaConGestos(
                                    state = state, actions = actions, lado = lado, ladoArte = ladoAbajo, enVivo = enVivo, dobleVelocidad = dobleVelocidad,
                                    enVideo = enVideo, vistaVideo = vistaVideo,
                                    onTocar = { onLyrics(!showLyrics) },
                                    onJalar = onJalarPortada, onSoltar = onSoltarPortada, desde = desdeDisposicion,
                                )
                                if (!enVivo && videoclip != null && LocalMomentoCruce.current == null) {
                                    PildoraVerVideo(
                                        enVideo = enVideo,
                                        clave = song?.id,
                                        onClick = {
                                            val ver = !enVideo
                                            onVideo(ver)
                                            if (ver && !state.isPlaying) actions.onTogglePlay()
                                        },
                                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                                    )
                                }
                                if (aviso != null) {
                                    TarjetaAvisoPortada(aviso, e.radioPortada.dp, onAvisoReintentar, onAvisoGuia, onAvisoCerrar)
                                }
                            }
                        }
                    }
                    val resto = (anchoPortadaYBarra - lado).coerceAtLeast(0.dp)
                    if (resto > 0.dp && alfaLateral > 0f) {
                        Row(Modifier.width(resto).height(lado).graphicsLayer { alpha = alfaLateral }) {
                            Box(Modifier.width(e.separacion.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                Box(Modifier.width(1.dp).fillMaxHeight().background(e.raya))
                            }
                            BoxWithConstraints(Modifier.width(e.columna.dp).fillMaxHeight()) {
                                // Si caben, repartidas a lo alto; si no, se deslizan.
                                val caben = maxHeight >= (e.columna * herramientas.size).dp
                                Column(
                                    Modifier.fillMaxSize().then(if (caben) Modifier else Modifier.verticalScroll(rememberScrollState())),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = if (caben) Arrangement.SpaceBetween else Arrangement.Top,
                                ) {
                                    herramientas.forEach { h ->
                                        ControlSlot(size = e.columna, onClick = h.accion) {
                                            h.vivo?.invoke(26.dp) ?: Icon(h.icono, h.nombre, tint = e.tinta, modifier = Modifier.size(26.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (huecoLetra > 0.dp) {
                    // El renglón puede ocupar también el ancho bajo los iconos, sin bajar el título.
                    Box(Modifier.fillMaxWidth().height(huecoLetra).graphicsLayer { alpha = alfaLateral * conLinea }) {
                        if (lineas != null && d < 0.5f && !showLyrics) LineaBajoPortada(lineas, onTocar = { onLyrics(true) })
                    }
                }
            }
        } else {
            // Ancha / Enfoque: la portada se transforma en la caja de la letra, de orilla a orilla.
            Box(
                Modifier
                    .padding(horizontal = e.margen.dp)
                    .width(lerp(lado, ancho, ap))
                    .height(lerp(region, cajaFinal, ap))
                    .onGloballyPositioned { onCaja(it.boundsInRoot()) }
                    .graphicsLayer { alpha = if (ocultarCaja()) 0f else 1f },
            ) {
                LetraCaja(
                    state = state, traduccion = traduccion,
                    tamano = (if (estiloLetra == EstiloLetraRepro.ENFOQUE) 26f else 22f) * escalaLetra,
                    radio = e.radioPortada.dp, actions = actions, onPortada = { onLyrics(false) },
                    aparecer = apertura,
                    asa = if (estiloLetra == EstiloLetraRepro.ANCHA) asaLetra else null,
                )
            }
        }
        Spacer(Modifier.height(16.dp * (1f - a)))
        Box(
            Modifier
                .then(if (a > 0f) Modifier.height(tituloAlto * (1f - a)).clipToBounds() else Modifier)
                .graphicsLayer { alpha = (1f - a * 2.4f).coerceIn(0f, 1f) }
                .onSizeChanged { if (a == 0f) tituloAlto = with(densidad) { it.height.toDp() } },
        ) {
            TituloYCorazon(state, liked, actions, remota, descargada, avanceDescarga, onDescargar, onDetenerDescarga, onArtista, enVivo, avisoCorto, onMenuCancion, esFavorita, onAlternarFavorita)
        }
        // Abajo: píldoras que se deslizan de lado, de orilla a orilla.
        Box(Modifier.fillMaxWidth().height(huecoPildoras * (1f - ap)), contentAlignment = Alignment.BottomStart) {
            if (alfaAbajo > 0f) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(e.pildoraAlto.dp)
                        .graphicsLayer { alpha = alfaAbajo }
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = e.margen.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    herramientas.forEach { h -> Pildora(h) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.padding(horizontal = e.margen.dp)) {
            if (enVivo) EnVivo() else BarraRepro(state.durationMs, actions.onSeek)
        }
        Spacer(Modifier.height(8.dp))
        Controles(state, actions, alTerminar, onAlTerminar)
        // La salida usa solo lo que sobra. Al ampliar la letra se le devuelve todo el espacio.
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f).onSizeChanged {
                val alto = with(densidad) { it.height.toDp() }
                if (a == 0f && ap == 0f) sobra = alto
                onCabeSalida(alto >= 48.dp)
            }.padding(horizontal = e.margen.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (maxHeight >= 48.dp) {
                CapsulaSalida(LocalTonoRepro.current, conLetra = showLyrics || (lineas != null && d < 0.5f), abrir = onAbrirSalida)
            }
        }
        Spacer(Modifier.height(e.colaAlto.dp))
    }
}


@Composable
internal fun Cabeza(
    sonandoDesde: String?, onClose: () -> Unit, onOpenMenu: () -> Unit,
    /** Lo de en medio, en vez de "Sonando desde". */
    enMedio: (@Composable () -> Unit)? = null,
) {
    val e = Onix.reproductor
    val o = Onix.current
    // Los botones de 48 con 4 dp de orilla: el dibujo de 24 queda alineado al margen de 16.
    Row(
        Modifier.fillMaxWidth().height(e.cabeza.dp).padding(horizontal = (e.margen - 12).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlSlot(onClick = onClose) { Icon(IconosRepro.minimizar, "Minimizar", tint = e.tinta) }
        if (enMedio != null) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { enMedio() }
        else Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            OnixText(if (sonandoDesde != null) "Sonando desde" else "Sonando", size = o.text(12), color = e.tenue.sobreFondo(LocalFondoRepro.current))
            if (sonandoDesde != null) {
                Spacer(Modifier.height(2.dp))
                OnixText(
                    sonandoDesde, size = o.text(15), color = e.tinta, weight = FontWeight.SemiBold, numerosFijos = false,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
        }
        ControlSlot(onClick = onOpenMenu) { Icon(IconosRepro.menu, "Menú", tint = e.tinta) }
    }
}

/** Con la letra extendida de Disco, a lo grande caben unas 11 letras por renglón; el título baja de tamaño para no pasar de dos. */
internal fun tamanoDeTitulo(e: dev.moros.onix.theme.EstiloReproductor, titulo: String): Int = when {
    e.tituloLargo == e.titulo || titulo.length <= 11 -> e.titulo
    titulo.length <= 30 -> e.tituloLargo
    else -> e.tituloLargo - 6
}

/**
 * Cómo va el título en un diseño: del tamaño más grande (de [grande] a [chico]) con el que cabe en [renglones]; si con ninguno
 * cabe, en dos renglones del más chico.
 */
internal class MedidasTitulo(
    val grande: Int, val chico: Int, val renglones: Int, val artista: Int = 16, val margen: Int = 16,
    /** Al centro, con el corazón a un lado (el hueco del otro lado mide lo mismo). */
    val centrado: Boolean = false,
    /** El corazón a la altura del artista y no a media altura. */
    val corazonAbajo: Boolean = false,
)

/** El tamaño más grande con el que [titulo] cabe en los renglones que pide [m], con [ancho] px. */
@Composable
internal fun rememberTamanoDeTitulo(titulo: String, m: MedidasTitulo, ancho: Int, peso: FontWeight): Int {
    val o = Onix.current
    val medidor = androidx.compose.ui.text.rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(titulo, m, ancho, peso, o.titleFont, o.text(100), densidad) {
        val escala = dev.moros.onix.theme.LetraFoster.escalaDe(o.titleFont)
        (m.grande downTo m.chico).firstOrNull { t ->
            val r = medidor.measure(
                titulo, androidx.compose.ui.text.TextStyle(fontFamily = o.titleFont, fontWeight = peso, fontSize = (o.text(t).value * escala).sp, letterSpacing = (-0.5).sp),
                constraints = Constraints(maxWidth = ancho.coerceAtLeast(1)),
            )
            // Una palabra partida a la mitad también cuenta como que no cabe.
            r.lineCount <= m.renglones && (0 until r.lineCount - 1).none { i -> titulo.getOrNull(r.getLineEnd(i) - 1)?.isLetterOrDigit() == true && titulo.getOrNull(r.getLineEnd(i))?.isLetterOrDigit() == true }
        } ?: m.chico
    }
}

/** Lo que dice debajo de la portada. [mezclando] toma el lugar del artista mientras entra la otra. */
private data class TextosRepro(val titulo: String, val artista: String, val mezclando: String?, val esLaActual: Boolean)

@Composable
internal fun TituloYCorazon(
    state: PlayerState,
    liked: Boolean,
    actions: PlayerActions,
    remota: Boolean,
    descargada: Boolean,
    avanceDescarga: dev.moros.onix.data.Avance?,
    onDescargar: () -> Unit,
    onDetenerDescarga: () -> Unit,
    onArtista: (() -> Unit)?,
    enVivo: Boolean,
    avisoCorto: String? = null,
    onMenuCancion: (() -> Unit)? = null,
    esFavorita: (dev.moros.onix.data.Song) -> Boolean = { false },
    onAlternarFavorita: (dev.moros.onix.data.Song) -> Unit = {},
    /** Algo más a la derecha del corazón. */
    alFinal: @Composable () -> Unit = {},
    /** Las medidas de un diseño; null = las del estilo del reproductor. */
    m: MedidasTitulo? = null,
) {
    val e = Onix.reproductor
    val o = Onix.current
    val song = state.song
    val momento = LocalMomentoCruce.current
    val vista = vistaCrucePara(song)?.takeIf { it.saliente == state.mediaId }
    val entrante = if (momento != null) vista?.takeIf { momento.cambiada } else vista?.takeIf { it.mezcla >= 0.5f }
    val porEntrar = momento?.cruce?.titulo?.takeIf { it.isNotBlank() && vista != null && momento.avisa && !momento.cambiada }
    // La que sigue en la cola es la misma que está entrando: con ella su corazón ya funciona desde el golpe.
    val nueva = state.upNext.firstOrNull()?.song?.takeIf { entrante != null && dev.moros.onix.data.Remotas.mediaIdDe(it) == entrante.entrante }
    val textoArtista = when {
        entrante != null -> entrante.artista
        song == null -> "Elige una canción en tu biblioteca"
        avisoCorto != null -> listOf(song.artist, avisoCorto).filter { it.isNotBlank() }.joinToString(" · ")
        state.esperaRed && state.reintentoPendiente -> listOf(song.artist, "Esperando conexión").filter { it.isNotBlank() }.joinToString(" · ")
        state.esperaRed -> listOf(song.artist, "En pausa · Toca reproducir para reintentar").filter { it.isNotBlank() }.joinToString(" · ")
        else -> song.artist
    }
    // Corazón (tuya) · ⬇/progreso (de internet) · ✓ (ya bajada).
    val modo = when {
        enVivo -> 3
        !remota -> 0
        descargada && avanceDescarga == null -> 2
        else -> 1
    }
    Row(
        // El corazón mide 48 y su dibujo 28: con esa orilla queda alineado al margen.
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = (m?.margen ?: e.margen).dp, end = if (m == null) (e.margen - 4).dp else (m.margen - 8).coerceAtLeast(0).dp),
        verticalAlignment = if (m?.corazonAbajo == true) Alignment.Bottom else Alignment.CenterVertically,
    ) {
        if (m?.centrado == true) Spacer(Modifier.width(48.dp))
        val linea = if (m?.centrado == true) TextAlign.Center else TextAlign.Start
        val textos = TextosRepro(
            entrante?.titulo ?: song?.title ?: "Nada sonando", textoArtista, porEntrar?.let { momento.aviso(it) }, entrante == null,
        )
        // Solo en una mezcla sube el nuevo título; al cambiar tú de canción, cambia al instante como siempre.
        val animar = momento != null && !cruceQuieto
        AnimatedContent(
            targetState = textos,
            contentKey = { it.titulo },
            transitionSpec = {
                (if (animar) (fadeIn(tween(200, delayMillis = 120)) + slideInVertically(tween(280, delayMillis = 120, easing = ASENTAR)) { it / 5 }) togetherWith
                    (fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 6 })
                else EnterTransition.None togetherWith ExitTransition.None) using
                    androidx.compose.animation.SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.snap() }
            },
            label = "titulo",
            modifier = Modifier.weight(1f),
        ) { t ->
            BoxWithConstraints(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth()) {
                val tamano = if (m == null) tamanoDeTitulo(e, t.titulo) else rememberTamanoDeTitulo(t.titulo, m, this@BoxWithConstraints.constraints.maxWidth, e.pesoTitulo)
                val tocarTitulo = onMenuCancion?.takeIf { t.esLaActual && song != null && !enVivo }
                OnixText(
                    t.titulo, size = o.text(tamano), color = e.tinta, weight = e.pesoTitulo,
                    letterSpacing = (-0.5).sp, maxLines = 2,
                    align = linea, numerosFijos = false,
                    modifier = Modifier.fillMaxWidth().then(
                        if (tocarTitulo != null) {
                            // El toque abre la hoja; al mantenerlo el dedo sigue abajo y sale la rueda (ver MenuCancion.kt).
                            Modifier.pointerInput(tocarTitulo) { detectTapGestures(onTap = { tocarTitulo() }, onLongPress = { tocarTitulo() }) }
                        } else Modifier,
                    ),
                )
                Spacer(Modifier.height(2.dp))
                androidx.compose.animation.Crossfade(t.mezclando, animationSpec = tween(if (animar) 400 else 0), label = "mezclando") { mezclando ->
                    OnixText(
                        mezclando ?: t.artista, size = o.text(m?.artista ?: e.artista), color = e.tinta.copy(alpha = 0.74f + 0.14f * (LocalFondoRepro.current?.claro ?: 0f)), weight = FontWeight.Medium,
                        align = linea, numerosFijos = false,
                        modifier = Modifier.fillMaxWidth().then(
                            if (mezclando == null && t.esLaActual && song != null && song.artist.isNotBlank() && onArtista != null) Modifier.clickableSinOnda(onArtista) else Modifier,
                        ),
                    )
                }
            } }
        }
        if (m?.centrado != true) Spacer(Modifier.width(8.dp))
        when {
            nueva != null -> CorazonRepro(esFavorita(nueva)) { onAlternarFavorita(nueva) }
            enVivo || entrante != null -> Box(Modifier.size(48.dp))
            else -> CorazonRepro(liked, actions.onToggleFavorite)
        }
        alFinal()
    }
}

/**
 * El corazón, siempre en su lugar (también en canciones de internet: darle corazón la baja y la deja en Favoritos).
 * Sin relleno: contorno grueso y claro (se ve en cualquier portada); lleno de rojo al ser favorita.
 */
@Composable
private fun CorazonRepro(liked: Boolean, onClick: () -> Unit) {
    val e = Onix.reproductor
    val escala = remember { Animatable(1f) }
    val onda = remember { Animatable(1f) }
    var primera by remember { mutableStateOf(true) }
    LaunchedEffect(liked) {
        if (primera) { primera = false; return@LaunchedEffect }
        if (liked) {
            launch {
                onda.snapTo(0f)
                onda.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            }
            escala.snapTo(0.6f)
            escala.animateTo(1.5f, tween(160, easing = FastOutSlowInEasing))
            escala.animateTo(1f, spring(dampingRatio = 0.32f, stiffness = 320f))
        } else {
            escala.animateTo(0.85f, tween(90))
            escala.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f))
        }
    }
    Box(
        Modifier.size(48.dp).tocableHundido(onClick, 0.9f).drawBehind {
            // Anillo rojo que se abre y se desvanece al dar corazón.
            val t = onda.value
            if (t < 1f) {
                drawCircle(
                    color = e.corazon.copy(alpha = (1f - t) * 0.9f),
                    radius = size.minDimension * (0.28f + 0.42f * t),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = (1f - t) * 4.dp.toPx() + 1f),
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (liked) IconosRepro.corazon else IconosRepro.corazonGrueso,
            if (liked) "Quitar de favoritas" else "Agregar a favoritas",
            tint = if (liked) e.corazon else e.tinta,
            // El lleno se dibuja un poco más grande: con el mismo tamaño se veía más chico que el contorno grueso.
            modifier = Modifier.size(if (liked) 31.dp else 28.dp).graphicsLayer { scaleX = escala.value; scaleY = escala.value },
        )
    }
}

@Composable
private fun Pildora(h: Herramienta) {
    val e = Onix.reproductor
    val o = Onix.current
    Row(
        Modifier
            .height(e.pildoraAlto.dp)
            .clip(CircleShape)
            .background(LocalTonoRepro.current.pildora)
            .border(1.dp, LocalTonoRepro.current.pildoraBorde, CircleShape)
            .tocableHundido(h.accion, 0.95f)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        h.vivo?.invoke(18.dp) ?: Icon(h.icono, null, tint = e.tinta, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        OnixText(h.nombre, size = o.text(14), color = e.tinta, weight = FontWeight.SemiBold, numerosFijos = false)
    }
}

/**
 * El ícono de Descargar: la flecha; mientras baja, un círculo que se va llenando con un cuadrito (tocar detiene);
 * al terminar, la ✓. Cada cambio entra creciendo y el anterior se desvanece.
 */
@Composable
private fun IconoDescarga(estado: Int, progreso: Float, tam: Dp) {
    val e = Onix.reproductor
    AnimatedContent(
        targetState = estado,
        transitionSpec = {
            (fadeIn(tween(200)) + scaleIn(tween(240), initialScale = 0.6f)) togetherWith
                (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.6f))
        },
        label = "descarga",
    ) { s ->
        Box(Modifier.size(tam), contentAlignment = Alignment.Center) {
            when (s) {
                1 -> {
                    val prog by animateFloatAsState(progreso.coerceAtLeast(0.03f), tween(300), label = "avance")
                    androidx.compose.material3.CircularProgressIndicator(
                        progress = { prog },
                        color = e.tinta,
                        trackColor = e.tinta.copy(alpha = 0.25f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(tam * 0.92f),
                    )
                    Box(Modifier.size(tam * 0.28f).background(e.tinta, RoundedCornerShape(1.dp)))
                }
                2 -> Icon(IconosRepro.descargada, "Descargada", tint = e.tinta, modifier = Modifier.size(tam))
                else -> Icon(IconosRepro.descargar, "Descargar", tint = e.tinta, modifier = Modifier.size(tam))
            }
        }
    }
}

@Composable
internal fun PildoraVerVideo(enVideo: Boolean, clave: Any?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val e = Onix.reproductor
    val o = Onix.current
    // Al llegar (canción nueva, abrir el reproductor, cambiar a video) sale fuerte y con texto; a los 3 s se
    // encoge al puro ícono y baja un poco, pero sigue a la vista.
    var fuerte by remember { mutableStateOf(true) }
    LaunchedEffect(clave, enVideo) { fuerte = true; delay(3000); fuerte = false }
    val alfa by animateFloatAsState(if (fuerte) 1f else e.vidrioTenue, tween(700), label = "video")
    val forma = RoundedCornerShape(20.dp)
    Row(
        modifier
            .graphicsLayer { alpha = alfa }
            .height(40.dp)
            .clip(forma)
            .background(e.vidrio)
            .border(1.dp, e.vidrioBorde, forma)
            .tocableHundido(onClick, 0.92f)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (enVideo) IconosRepro.cancion else IconosRepro.video,
            if (enVideo) "Volver a canción" else "Ver video",
            tint = e.tinta, modifier = Modifier.size(20.dp),
        )
        AnimatedVisibility(
            fuerte,
            enter = fadeIn(tween(250)) + expandHorizontally(tween(350)),
            exit = fadeOut(tween(250)) + shrinkHorizontally(tween(450)),
        ) {
            OnixText(
                if (enVideo) "Canción" else "Video",
                size = o.text(14), color = e.tinta, weight = FontWeight.SemiBold, numerosFijos = false,
                modifier = Modifier.padding(start = 8.dp, end = 2.dp),
            )
        }
    }
}

internal fun siguienteRepeticion(actual: AlTerminar) = when (actual) {
    AlTerminar.REPETIR -> AlTerminar.REPETIR_UNA
    AlTerminar.REPETIR_UNA -> AlTerminar.SEGUIR
    else -> AlTerminar.REPETIR
}

/** Los tamaños de los controles en un diseño: el dibujo del play, y el de anterior y siguiente. */
internal class MedidasControles(val play: Int = 52, val lados: Int = 36, val margen: Int = 4)

private val CONTROLES_DE_SIEMPRE = MedidasControles()

@Composable
internal fun Controles(state: PlayerState, actions: PlayerActions, alTerminar: AlTerminar, onAlTerminar: (AlTerminar) -> Unit, m: MedidasControles = CONTROLES_DE_SIEMPRE) {
    val e = Onix.reproductor
    val apagado = e.apagado.sobreFondo(LocalFondoRepro.current)
    Row(
        Modifier.fillMaxWidth().height(e.play.dp).padding(horizontal = m.margen.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlSlot(onClick = actions.onToggleShuffle) {
            Icon(IconosRepro.aleatorio, "Aleatorio", tint = if (state.shuffle) e.tinta else apagado, modifier = Modifier.size(24.dp))
        }
        ControlSlot(size = 56, onClick = actions.onPrevious) {
            Icon(IconosRepro.anterior, "Anterior", tint = e.tinta, modifier = Modifier.size(m.lados.dp))
        }
        BotonPlay(playing = state.isPlaying || state.reintentoPendiente, dibujo = m.play, onClick = actions.onTogglePlay)
        ControlSlot(size = 56, onClick = actions.onNext) {
            Icon(IconosRepro.siguiente, "Siguiente", tint = e.tinta, modifier = Modifier.size(m.lados.dp))
        }
        // Repetir: apagado (sigue con parecidas o se detiene) → la cola → una canción → apagado.
        ControlSlot(onClick = { onAlTerminar(siguienteRepeticion(alTerminar)) }) {
            Icon(
                if (alTerminar == AlTerminar.REPETIR_UNA) IconosRepro.repetirUna else IconosRepro.repetir,
                when (alTerminar) {
                    AlTerminar.REPETIR -> "Repetir la cola"
                    AlTerminar.REPETIR_UNA -> "Repetir la canción"
                    else -> "Repetir apagado"
                },
                tint = if (alTerminar == AlTerminar.REPETIR || alTerminar == AlTerminar.REPETIR_UNA) e.tinta else apagado,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * La barra de tiempo del reproductor: gruesa y redondeada, sin bolita; crece un poco mientras la arrastras. Tocar o
 * arrastrar en cualquier punto la mueve; los tiempos van pegados abajo.
 */
@Composable
internal fun BarraRepro(
    durationMs: Long, onSeek: (Float) -> Unit, normal: Int = Onix.reproductor.barra, arrastrando: Int = Onix.reproductor.barraArrastre,
    /** false: los tiempos solo salen mientras la arrastras. */
    tiempos: Boolean = true,
    tinta: Color = Onix.reproductor.tinta,
) {
    val e = Onix.reproductor
    val o = Onix.current
    val posicion by dev.moros.onix.playback.LocalPosicion.current.collectAsState()
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val momento = LocalMomentoCruce.current?.takeIf { it.cruce.duracionMs > 0 }
    val enLaNueva = momento != null && momento.cambiada && !momento.adelantada
    val progreso = arrastre ?: if (durationMs > 0) (posicion.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val grosor by animateFloatAsState(if (arrastre != null) arrastrando.toFloat() else normal.toFloat(), tween(160), label = "grosor")
    val onSeekAhora by rememberUpdatedState(onSeek)
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val ancho = size.width.toFloat().coerceAtLeast(1f)
                        arrastre = (down.position.x / ancho).coerceIn(0f, 1f)
                        down.consume()
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            arrastre = (c.position.x / ancho).coerceIn(0f, 1f)
                            c.consume()
                        }
                        arrastre?.let { onSeekAhora(it) }
                        arrastre = null
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.fillMaxWidth().height(grosor.dp).clip(CircleShape).background(tinta.copy(alpha = 0.2f)).drawBehind {
                    val redondo = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                    val k = if (arrastre != null) 0f else momento?.relevoBarra ?: 0f
                    if (k < 1f) drawRoundRect(tinta.copy(alpha = 1f - k), size = size.copy(width = size.width * progreso), cornerRadius = redondo)
                    if (momento != null && k > 0f) {
                        val va = (momento.posicionNueva / momento.cruce.duracionMs).toFloat().coerceIn(0f, 1f)
                        drawRoundRect(tinta.copy(alpha = k), size = size.copy(width = size.width * va), cornerRadius = redondo)
                    }
                },
            )
        }
        // Con un alto fijo, la letra grande del celular salía cortada por abajo.
        val seLeen by animateFloatAsState(if (tiempos || arrastre != null) 1f else 0f, tween(160), label = "tiempos")
        Row(
            Modifier.fillMaxWidth().heightIn(min = 16.dp).graphicsLayer { alpha = seLeen },
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            val dura = if (enLaNueva && momento != null) momento.cruce.duracionMs else durationMs
            // Por segundo entero: el momento cambia en cada cuadro y el texto no.
            val nuevaMs by remember(momento) { derivedStateOf { ((momento?.posicionNueva ?: 0.0) / 1000).toLong() * 1000 } }
            val actualMs = arrastre?.let { (it * dura).toLong() } ?: if (enLaNueva) nuevaMs else posicion
            val tenue = if (tinta == e.tinta) e.tenue.sobreFondo(LocalFondoRepro.current) else tinta
            OnixText(tiempo(actualMs), size = o.text(12), color = if (arrastre != null) tinta else tenue, align = TextAlign.Start)
            OnixText(tiempo(dura), size = o.text(12), color = tenue, align = TextAlign.End)
        }
    }
}

/** Play/pausa: el ícono blanco, grande y sin círculo; cambia con un desvanecido corto (no de golpe). */
@Composable
private fun BotonPlay(playing: Boolean, dibujo: Int = 52, onClick: () -> Unit) {
    val e = Onix.reproductor
    Box(
        // Sin círculo (como Apple Music): el color lo pone la portada; el play manda por tamaño.
        Modifier.size(e.play.dp).tocableHundido(onClick, 0.88f).then(if (e.playRedondo) Modifier.background(e.tinta, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = playing,
            transitionSpec = {
                (fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.6f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.6f))
            },
            label = "play",
        ) { sonando ->
            Icon(
                if (sonando) IconosRepro.pausa else IconosRepro.play,
                if (sonando) "Pausar" else "Reproducir",
                tint = if (e.playRedondo) e.base else e.tinta,
                modifier = Modifier.size(if (e.playRedondo) 40.dp else dibujo.dp),
            )
        }
    }
}


/**
 * La portada del Clásico con sus gestos ([GestosPortada]): al deslizar, la vecina entra desde el otro lado, y al jalarla arriba o
 * abajo cambian de lugar las herramientas (Lateral/Abajo).
 */
@Composable
private fun PortadaConGestos(
    state: PlayerState,
    actions: PlayerActions,
    lado: Dp,
    /** Tamaño fijo para cargar las portadas (el cuadro cambia de tamaño al jalarlo; la imagen no se recarga). */
    ladoArte: Dp,
    enVivo: Boolean,
    dobleVelocidad: Int,
    enVideo: Boolean,
    vistaVideo: @Composable (Modifier) -> Unit,
    onTocar: () -> Unit,
    onJalar: (Float) -> Unit,
    onSoltar: (Float, Float) -> Unit,
    desde: () -> Float,
) {
    val e = Onix.reproductor
    val song = state.song
    val forma = RoundedCornerShape(e.radioPortada.dp)
    val desdeAhora by rememberUpdatedState(desde)
    val gestos = rememberGestosPortada(
        state, actions, enVivo, dobleVelocidad, onTocar,
        // Arriba/abajo: la portada se achica (Lateral) o crece (Abajo).
        vertical = JalonVertical(desde, { ancho -> (ancho * 0.28f).coerceIn(64.dp.toPx(), 122.dp.toPx()) }, alMover = onJalar, alSoltar = onSoltar),
        paso = { ancho -> ancho + 24.dp.toPx() },
    )
    val siguienteCancion = state.upNext.firstOrNull()?.song
    val anteriorCancion = state.anterior

    // Al abrir el reproductor la portada "crece" a su lugar (viene del mini).
    val entrada = remember { Animatable(0.88f) }
    LaunchedEffect(Unit) { entrada.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }

    val artSiguiente = rememberArtwork(siguienteCancion?.uri, ladoArte)
    val artAnterior = rememberArtwork(anteriorCancion?.uri, ladoArte)
    val separacion = with(LocalDensity.current) { (lado + 24.dp).toPx() }
    val momento = LocalMomentoCruce.current
    // En Lateral, a un lado de la portada están las herramientas: ahí la nueva aparece sobre la otra.
    val enCarrusel by remember { derivedStateOf { desdeAhora() >= 0.5f && !cruceQuieto } }
    val vacia: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(e.tinta.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.DarkMode, null, tint = e.tenue, modifier = Modifier.size(32.dp))
        }
    }
    val halo = rememberHalo()
    val orilla = rememberOrilla()
    val marco = remember { MarcoSuelto() }
    Box(
        Modifier.fillMaxSize()
            // La luz es de la que suena: se apaga mientras el dedo se la lleva.
            .haloDePortada { halo.value.let { it.copy(alpha = it.alpha * ((entrada.value - 0.88f) / 0.12f).coerceIn(0f, 1f) * (1f - kotlin.math.abs(gestos.corrida) / separacion).coerceIn(0f, 1f)) } }
            .graphicsLayer { scaleX = entrada.value; scaleY = entrada.value; alpha = ((entrada.value - 0.88f) / 0.12f).coerceIn(0f, 1f) }
            .marcoDePortada(e.radioPortada.dp)
            .then(gestos.modifier),
    ) {
        listOf(siguienteCancion to artSiguiente, anteriorCancion to artAnterior).forEachIndexed { i, (cancion, arte) ->
            if (cancion == null) return@forEachIndexed
            val esSiguiente = i == 0
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val d = gestos.corrida
                    // Al saltar, la que entra ya se dibuja aparte: dos veces la misma portada se vería doble.
                    val yaEntra = esSiguiente && momento?.plan?.alSaltar == true && momento.escena(enCarrusel).entra.alfa >= 1f
                    alpha = if (!yaEntra && if (esSiguiente) d < -0.5f else d > 0.5f) 1f else 0f
                    translationX = d + if (esSiguiente) separacion else -separacion
                }.clip(forma),
            ) {
                if (arte != null) Image(arte, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) else vacia()
            }
        }
        Box(
            Modifier.fillMaxSize().zIndex(1f).graphicsLayer {
                translationX = gestos.corrida
                if (momento != null) {
                    val x = momento.escena(enCarrusel)
                    translationX += x.sale.x * size.width
                    scaleX = x.sale.escala
                    scaleY = x.sale.escala
                    rotationZ = x.sale.giro
                    alpha = x.sale.alfa
                    shadowElevation = 12.dp.toPx() * x.sombra
                    shape = forma
                }
            }.clip(forma).orillaDePortada(e.radioPortada.dp) { orilla.value * (1f - marco.fuera) }.then(if (momento != null) Modifier.brillo { momento.escena(enCarrusel).brilloSale } else Modifier),
        ) {
            AnimatedContent(
                targetState = song,
                contentKey = { it?.id },
                transitionSpec = {
                    if (gestos.destino != null) EnterTransition.None togetherWith ExitTransition.None
                    else (fadeIn(tween(260, delayMillis = 90)) + scaleIn(tween(320, delayMillis = 90), initialScale = 0.94f)) togetherWith fadeOut(tween(150))
                },
                label = "portada",
            ) { s ->
                val portada = rememberArtwork(s?.uri, ladoArte)
                val suyo = marco.takeIf { s?.id == song?.id }
                Box(Modifier.fillMaxSize()) {
                    if (portada != null) Image(portada, "Portada", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().bajoElMarco(suyo)) else vacia()
                    // En una mezcla se queda en el cuadro que iba: ahí la portada ya se mueve con la música.
                    if (!enVideo) MovimientoDeLaCancion(s, portada, anda = state.isPlaying && momento == null && s?.id == song?.id, marco = suyo)
                }
            }
            if (!enVideo && momento == null) ArteEntranteAutomix(vistaCrucePara(song)?.takeIf { it.plan == null || it.mezcla == 1f }, ladoArte)
            AnimatedVisibility(visible = enVideo, enter = fadeIn(tween(260)), exit = fadeOut(tween(200))) {
                vistaVideo(Modifier.fillMaxSize())
            }
            AvisoPortada(
                visible = gestos.salto != 0,
                texto = textoDeSalto(gestos.salto),
                modifier = Modifier.align(if (gestos.salto < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 16.dp),
            )
            AvisoPortada(
                visible = dobleVelocidad != DOBLE_NO,
                texto = textoDeDoble(dobleVelocidad),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
            )
        }
        if (momento != null && !enVideo) {
            // Hasta el golpe va detrás de la que suena; desde ahí, enfrente.
            ArteEntranteAutomix(
                momento.cruce, ladoArte,
                Modifier.fillMaxSize().zIndex(if (momento.cambiada || !enCarrusel) 2f else 0.5f).graphicsLayer {
                    val x = momento.escena(enCarrusel)
                    translationX = gestos.corrida + x.entra.x * size.width
                    scaleX = x.entra.escala
                    scaleY = x.entra.escala
                    rotationZ = x.entra.giro
                    alpha = x.entra.alfa
                    shadowElevation = 12.dp.toPx() * x.sombra
                    shape = forma
                }.clip(forma).brillo { momento.escena(enCarrusel).brilloEntra },
                alfa = { 1f },
            )
        }
    }
}

/**
 * "A continuación": miniatura de la siguiente, su nombre y la flechita. Se jala hacia arriba para abrir la cola (un
 * jalón corto y rápido basta) o se toca. La flechita gira con la cola.
 */
@Composable
private fun AsaCola(
    state: PlayerState,
    alTerminar: AlTerminar,
    sonandoDesde: String?,
    giro: () -> Float,
    onJalar: (dyPx: Float, desde: Float) -> Unit,
    onSoltar: (distanciaPx: Float, velocidadPxMs: Float, base: Float) -> Unit,
    desde: () -> Float,
) {
    val e = Onix.reproductor
    val o = Onix.current
    val siguiente = state.upNext.firstOrNull()?.song
    val onJalarAhora by rememberUpdatedState(onJalar)
    val onSoltarAhora by rememberUpdatedState(onSoltar)
    val asaArriba = remember { floatArrayOf(0f) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(e.colaAlto.dp)
            .onGloballyPositioned { asaArriba[0] = it.positionInWindow().y }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val base = desde()
                    val rastreo = VelocityTracker()
                    // El asa se mueve con la cola: se mide en la pantalla (dónde está el asa + dónde está el dedo
                    // dentro de ella), no solo dentro del asa.
                    val y0 = asaArriba[0] + down.position.y
                    var total = 0f
                    rastreo.addPosition(down.uptimeMillis, Offset(0f, 0f))
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (c.pressed) total = asaArriba[0] + c.position.y - y0
                        rastreo.addPosition(c.uptimeMillis, Offset(0f, total))
                        if (!c.pressed) break
                        onJalarAhora(total, base)
                        c.consume()
                    }
                    onSoltarAhora(-total, -rastreo.calculateVelocity().y / 1000f, base)
                }
            }
            .padding(horizontal = e.margen.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Cerrada: "A continuación" y la que sigue. Abierta: la que suena y de dónde (se funden a la mitad del jalón).
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            Row(
                Modifier.fillMaxWidth().graphicsLayer { alpha = (1f - giro() / 0.5f).coerceIn(0f, 1f) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (siguiente != null) {
                    ArtThumb(siguiente, 36.dp)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    OnixText("A continuación", size = o.text(11), color = e.tenue, align = TextAlign.Start, numerosFijos = false)
                    Spacer(Modifier.height(2.dp))
                    OnixText(
                        siguiente?.title ?: when (alTerminar) {
                            AlTerminar.SEGUIR -> "Seguirán canciones parecidas"
                            AlTerminar.REPETIR -> "Vuelve a empezar la cola"
                            AlTerminar.REPETIR_UNA -> "Se repite esta canción"
                            AlTerminar.DETENER -> "Nada más en la cola"
                        },
                        size = o.text(14), color = e.tinta, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val actual = state.song
            if (actual != null) {
                Row(
                    Modifier.fillMaxWidth().graphicsLayer { alpha = ((giro() - 0.5f) / 0.5f).coerceIn(0f, 1f) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        ArtThumb(actual, 40.dp)
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                            Onda(animada = state.isPlaying, color = Onix.inicio.sobreFoto)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        OnixText(
                            "Sonando" + (sonandoDesde?.let { " · desde $it" } ?: ""),
                            size = o.text(11), color = e.tenue, align = TextAlign.Start, numerosFijos = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(2.dp))
                        OnixText(
                            actual.title, size = o.text(14), color = e.tinta, weight = FontWeight.SemiBold,
                            align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            IconosRepro.subir, "Abrir la cola", tint = e.tinta,
            modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = giro() * 180f },
        )
    }
}


/**
 * El fondo: la portada estirada a toda la pantalla y muy borrosa, hundida bajo un velo que va de ligero arriba a más tupido abajo. Todo eso ya
 * viene hecho en sus puntos ([fondoDe][dev.moros.onix.theme.fondoDe]), con un tope de oscuro y otro de claro. Al cambiar de canción, una se funde
 * en la otra.
 */
@Composable
private fun FondoDeLaPortada(song: dev.moros.onix.data.Song?) {
    val e = Onix.reproductor
    val fondo = rememberFondoDePortada(song?.uri)
    val momento = LocalMomentoCruce.current
    val vista = vistaCrucePara(song)
    val entra = (momento?.cruce ?: vista)?.let { rememberFondoDePortada(it.uri) }
    val arteNueva = rememberArtwork(momento?.cruce?.uri, 48.dp)
    val luz by produceState<Color?>(null, arteNueva) {
        val img = arteNueva
        value = if (img == null) null else withContext(Dispatchers.Default) { colorDominante(img) }
    }
    Box(Modifier.fillMaxSize().background(e.base).luzDeCruce(momento) { luz }) {
        androidx.compose.animation.Crossfade(targetState = fondo, animationSpec = tween(700), label = "fondo") { f -> if (f != null) FondoBorroso(f) }
        if (entra != null) FondoBorroso(entra, Modifier.graphicsLayer { alpha = momento?.escena(carrusel = true)?.fondo ?: vista?.mezcla ?: 0f })
    }
}

@Composable
internal fun FondoBorroso(f: FondoListo, modifier: Modifier = Modifier) {
    Image(
        f.imagen, null, contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
        modifier = modifier.fillMaxSize()
            .graphicsLayer { scaleX = dev.moros.onix.theme.HOLGURA_DEL_FONDO; scaleY = dev.moros.onix.theme.HOLGURA_DEL_FONDO }
            .blur(Onix.reproductor.desenfoque.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle),
    )
}

/** Qué tan clara es la imagen en promedio (0 = negra, 1 = blanca). */
internal fun luminanciaMedia(img: ImageBitmap): Float = runCatching {
    val original = img.asAndroidBitmap()
    val suave = if (original.config == Bitmap.Config.HARDWARE) original.copy(Bitmap.Config.ARGB_8888, false) else original
    val chico = Bitmap.createScaledBitmap(suave, 16, 16, true)
    val px = IntArray(16 * 16)
    chico.getPixels(px, 0, 16, 0, 0, 16, 16)
    px.map { c ->
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
    }.average().toFloat()
}.getOrDefault(0f)

/**
 * Lateral: debajo de la portada, la línea de la letra que suena (grande) y la siguiente (tenue). Cambian con un
 * desvanecido. Tocar abre la letra completa.
 */
@Composable
private fun LineaBajoPortada(lineas: List<Letras.Linea>, onTocar: () -> Unit) {
    val e = Onix.reproductor
    val o = Onix.current
    val posicion by dev.moros.onix.playback.LocalPosicion.current.collectAsState()
    // Un poquito adelantada, como la letra completa: se enciende justo cuando empieza a cantarse.
    val desfase = LocalDesfaseLetra.current
    val actual by remember(lineas, desfase) { derivedStateOf { lineas.indexOfLast { it.ms + desfase <= posicion + 300 } } }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clickableSinOnda(onTocar)) {
        AnimatedContent(
            targetState = actual,
            transitionSpec = {
                (fadeIn(tween(260, delayMillis = 60)) + androidx.compose.animation.slideInVertically(tween(320)) { it / 3 }) togetherWith
                    (fadeOut(tween(160)) + androidx.compose.animation.slideOutVertically(tween(220)) { -it / 3 })
            },
            label = "linea",
        ) { i ->
            val siguiente = lineas.getOrNull(i + 1)?.texto?.takeIf { it.isNotBlank() }
            SubcomposeLayout(Modifier.fillMaxWidth()) { limite ->
                // El verso activo tiene todo el alto disponible. Si aun así no cabe (texto enorme),
                // se puede deslizar dentro de la vista previa o tocar para abrir la letra completa.
                val activo = subcompose("activo") {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        OnixText(
                            lineas.getOrNull(i)?.texto?.ifBlank { "♪" } ?: "♪",
                            size = o.text(18), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start,
                            maxLines = Int.MAX_VALUE, fontOverride = dev.moros.onix.theme.letraDeCanciones, numerosFijos = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }.single().measure(limite.copy(minHeight = 0))
                val separacion = 4.dp.roundToPx()
                val restante = limite.maxHeight - activo.height - separacion
                val proximo = if (siguiente != null && restante > 0) {
                    subcompose("siguiente") {
                        OnixText(
                            siguiente, size = o.text(15), color = e.tenue.copy(alpha = 0.7f + 0.3f * (LocalFondoRepro.current?.claro ?: 0f)).sobreFondo(LocalFondoRepro.current), align = TextAlign.Start,
                            maxLines = Int.MAX_VALUE, fontOverride = dev.moros.onix.theme.letraDeCanciones, numerosFijos = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }.single().measure(limite.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                        .takeIf { it.height <= restante }
                } else null
                val alto = activo.height + (proximo?.let { separacion + it.height } ?: 0)
                layout(limite.maxWidth, alto.coerceIn(limite.minHeight, limite.maxHeight)) {
                    activo.placeRelative(0, 0)
                    proximo?.placeRelative(0, activo.height + separacion)
                }
            }
        }
    }
}

/**
 * La caja de la letra (los tres estilos y la pantalla completa la usan): la portada borrosa y oscura detrás; arriba
 * "LETRA" y el botón "Portada" (en pantalla completa, la barrita con miniatura, título y ⏮ ⏯ ⏭); en medio los
 * versos; abajo la pista ("Desliza o toca un verso"), "Seguir letra" si la moviste con el dedo, y en Ancha el asa.
 */
@Composable
internal fun LetraCaja(
    state: PlayerState,
    traduccion: Traduccion,
    /** Tamaño del verso (sp) ya con la escala elegida. */
    tamano: Float,
    radio: Dp,
    actions: PlayerActions,
    onPortada: () -> Unit,
    aparecer: () -> Float = { 1f },
    arriba: Dp = 0.dp,
    abajo: Dp = 0.dp,
    completa: Boolean = false,
    asa: (@Composable () -> Unit)? = null,
    /** Los puros versos: lo de atrás lo pone quien la usa. */
    sinFondo: Boolean = false,
    /** El botón que la quita, con el nombre de a lo que regresa. */
    volver: String = "Portada",
    /** Casi solo los versos: lo que se le mueve va junto en el renglón de abajo. Para donde ya hay otro botón que la quita. */
    limpia: Boolean = false,
    margen: Dp = 16.dp,
) {
    val e = Onix.reproductor
    val o = Onix.current
    val letra = traduccion.letra
    val song = state.song
    val portada = rememberArtwork(song?.uri, 120.dp)
    var siguiendo by remember(song?.id) { mutableStateOf(true) }
    var ajustando by remember(song?.id) { mutableStateOf(false) }
    Box(if (sinFondo) Modifier.fillMaxSize() else Modifier.fillMaxSize().clip(RoundedCornerShape(radio)).background(e.base)) {
        if (portada != null && !sinFondo) {
            Image(
                portada, null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.08f; scaleY = 1.08f }.blur(8.dp),
            )
        }
        if (!sinFondo) Box(Modifier.fillMaxSize().background(e.veloLetra))
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = arriba, bottom = abajo)
                .padding(horizontal = margen)
                .graphicsLayer { alpha = ((aparecer() - 0.3f) / 0.7f).coerceIn(0f, 1f) },
        ) {
            if (!limpia) Row(Modifier.fillMaxWidth().height(if (completa) 64.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (completa) {
                    BarraLetraCompleta(state, actions, onPortada)
                } else {
                    if (ajustando && song != null) {
                        AjusteDeSincronia(song) { ajustando = false }
                    } else {
                        OnixText(
                            "LETRA", size = o.text(11), color = e.tenue, weight = FontWeight.SemiBold, letterSpacing = 2.sp,
                            align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f),
                        )
                        if (letra is Letras.Letra.Sincronizada) {
                            BotonLetra("Sincronía") { ajustando = true }
                            Spacer(Modifier.width(8.dp))
                        }
                        BotonLetra(volver, onPortada)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                LetraLista(
                    letra = letra, original = traduccion.original, tamano = tamano, siguiendo = siguiendo, onSiguiendo = { siguiendo = it },
                    onIrA = { ms -> if (state.durationMs > 0) actions.onSeek((ms.toFloat() / state.durationMs).coerceIn(0f, 1f)) },
                )
            }
            if (limpia) Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                val conTiempos = letra is Letras.Letra.Sincronizada
                if (ajustando && song != null) AjusteDeSincronia(song) { ajustando = false } else {
                    if (conTiempos) BotonLetra("Sincronía") { ajustando = true }
                    traduccion.boton?.let {
                        if (conTiempos) Spacer(Modifier.width(8.dp))
                        BotonLetra(it, traduccion.alternar)
                    }
                    Spacer(Modifier.weight(1f))
                    if (!siguiendo && conTiempos) BotonLetra("Seguir") { siguiendo = true }
                }
            } else Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (asa != null) {
                        asa()
                    } else if (letra is Letras.Letra.Sincronizada) {
                        OnixText(
                            if (siguiendo) "Desliza o toca un verso" else "Lectura libre", size = o.text(12), color = e.tenue,
                            align = TextAlign.Start, numerosFijos = false,
                        )
                    }
                }
                traduccion.boton?.let { BotonLetra(it, traduccion.alternar) }
                if (!siguiendo && letra is Letras.Letra.Sincronizada) {
                    Spacer(Modifier.width(8.dp))
                    BotonLetra("Seguir letra") { siguiendo = true }
                }
            }
        }
    }
}

/** Adelantar o atrasar la letra de esta canción de medio en medio segundo; tocar el número la deja como venía. */
@Composable
internal fun RowScope.AjusteDeSincronia(song: dev.moros.onix.data.Song, onListo: () -> Unit) {
    val ajuste = LetraReproductor.ajustes[song.id] ?: 0L
    fun mover(ms: Long) { LetraReproductor.ajustes[song.id] = (ajuste + ms).coerceIn(-10_000L, 10_000L) }
    BotonLetra("−") { mover(-500) }
    Spacer(Modifier.width(8.dp))
    OnixText(
        (if (ajuste > 0) "+" else if (ajuste < 0) "−" else "") + "%.1f s".format(kotlin.math.abs(ajuste) / 1000f),
        size = Onix.current.text(13), color = Onix.reproductor.tinta, align = TextAlign.Center,
        modifier = Modifier.width(56.dp).clickableSinOnda { LetraReproductor.ajustes.remove(song.id) },
    )
    Spacer(Modifier.width(8.dp))
    BotonLetra("+") { mover(500) }
    Spacer(Modifier.weight(1f))
    BotonLetra("Listo", onListo)
}

/** Cuando no hay letra que mostrar: qué pasó, una línea tenue y, si sirve de algo, un botón. Nada de rojo: no es urgente. */
@Composable
private fun MensajeLetra(titulo: String, linea: String, boton: String? = null, onBoton: () -> Unit = {}) {
    val e = Onix.reproductor
    val o = Onix.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText(titulo, size = o.text(15), color = e.tinta, weight = FontWeight.SemiBold, numerosFijos = false)
        Spacer(Modifier.height(4.dp))
        OnixText(linea, size = o.text(13), color = e.tenue, numerosFijos = false)
        if (boton != null) {
            Spacer(Modifier.height(16.dp))
            BotonLetra(boton, onBoton)
        }
    }
}

/** Botoncito de la caja de la letra ("Portada", "Seguir letra"). */
@Composable
private fun BotonLetra(texto: String, onClick: () -> Unit) {
    val e = Onix.reproductor
    val o = Onix.current
    Box(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(e.tinta.copy(alpha = 0.14f))
            .tocableHundido(onClick, 0.95f)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        OnixText(texto, size = o.text(13), color = e.tinta, weight = FontWeight.SemiBold, numerosFijos = false)
    }
}

/** Pantalla completa: miniatura (vuelve al reproductor), título y artista, y ⏮ ⏯ ⏭. */
@Composable
private fun BarraLetraCompleta(state: PlayerState, actions: PlayerActions, onPortada: () -> Unit) {
    val e = Onix.reproductor
    val o = Onix.current
    val song = state.song
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (song != null) {
            Box(Modifier.clip(RoundedCornerShape(8.dp)).clickableSinOnda(onPortada)) { ArtThumb(song, 44.dp) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            OnixText(song?.title.orEmpty(), size = o.text(15), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            OnixText(song?.artist.orEmpty(), size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        ControlSlot(size = 44, onClick = actions.onPrevious) { Icon(IconosRepro.anterior, "Anterior", tint = e.tinta, modifier = Modifier.size(24.dp)) }
        Box(
            Modifier.size(44.dp).tocableHundido(actions.onTogglePlay, 0.88f),
            contentAlignment = Alignment.Center,
        ) {
            val sonando = state.isPlaying || state.reintentoPendiente
            Icon(if (sonando) IconosRepro.pausa else IconosRepro.play, if (sonando) "Pausar" else "Reproducir", tint = e.tinta, modifier = Modifier.size(28.dp))
        }
        ControlSlot(size = 44, onClick = actions.onNext) { Icon(IconosRepro.siguiente, "Siguiente", tint = e.tinta, modifier = Modifier.size(24.dp)) }
    }
}

/**
 * Los versos. Sincronizada: alineados a la izquierda, el que suena grande y blanco, los demás un poco más chicos y
 * tenues; se centra solo mientras [siguiendo]. Mover la lista con el dedo deja de seguirla; tocar un verso brinca ahí.
 */
@Composable
private fun LetraLista(
    letra: Letras.Letra?,
    /** La de la canción, sin la traducción intercalada. */
    original: Letras.Letra?,
    tamano: Float,
    siguiendo: Boolean,
    onSiguiendo: (Boolean) -> Unit,
    onIrA: (Long) -> Unit,
) {
    val e = Onix.reproductor
    val o = Onix.current
    when (letra) {
        null -> Column(Modifier.fillMaxWidth().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) { i -> Silueta(Modifier.fillMaxWidth(if (i % 2 == 0) 0.8f else 0.6f).height(20.dp)) }
        }
        is Letras.Letra.Sincronizada -> VersosSincronizados(letra.lineas, tamano, siguiendo, onSiguiendo, onIrA)
        is Letras.Letra.Simple -> Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        ) {
            val alDejar = LocalAlDejarVerso.current
            val vibrar = androidx.compose.ui.platform.LocalHapticFeedback.current
            // Un renglón a la vez, para saber cuál se deja presionado.
            val suyos = remember(letra, original) { renglonesDelOriginal(letra.texto.lines(), (original as? Letras.Letra.Simple)?.texto?.lines()) }
            letra.texto.lines().forEachIndexed { i, l ->
                val presionado = if (alDejar == null || l.isBlank()) Modifier else Modifier.toqueSinOnda({}, { vibrar.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); alDejar(suyos[i].toLong()) })
                OnixText(
                    l.ifBlank { " " }, size = (tamano * 0.8f).sp, color = e.tinta, align = TextAlign.Start,
                    maxLines = Int.MAX_VALUE, fontOverride = dev.moros.onix.theme.letraDeCanciones, numerosFijos = false, modifier = Modifier.fillMaxWidth().then(presionado),
                )
            }
            Spacer(Modifier.height(16.dp))
            OnixText("Letra sin sincronizar", size = o.text(12), color = e.tenue, align = TextAlign.Start, numerosFijos = false)
        }
        Letras.Letra.Instrumental -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            OnixText("Instrumental", size = o.text(16), color = e.tenue, numerosFijos = false)
        }
        Letras.Letra.NoHay -> MensajeLetra("No hay letra para esta canción", "No la encontré en internet")
        Letras.Letra.NoSePudo -> {
            val red by dev.moros.onix.data.EstadoRed.hay.collectAsState()
            if (red) MensajeLetra("No se pudo buscar la letra", "Algo falló al buscarla", "Buscar otra vez") { Letras.reintentar() }
            else MensajeLetra("No se pudo buscar la letra", "Sin conexión: la busco sola cuando vuelva")
        }
    }
}

@Composable
private fun VersosSincronizados(
    lineas: List<Letras.Linea>,
    tamano: Float,
    siguiendo: Boolean,
    onSiguiendo: (Boolean) -> Unit,
    onIrA: (Long) -> Unit,
) {
    val e = Onix.reproductor
    val posicion by dev.moros.onix.playback.LocalPosicion.current.collectAsState()
    val desfase = LocalDesfaseLetra.current
    val actual by remember(lineas, desfase) { derivedStateOf { lineas.indexOfLast { it.ms + desfase <= posicion + 300 }.coerceAtLeast(0) } }
    val lista = rememberLazyListState()
    val arrastrando by lista.interactionSource.collectIsDraggedAsState()
    val onSiguiendoAhora by rememberUpdatedState(onSiguiendo)
    val alDejar = LocalAlDejarVerso.current
    val vibrar = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(arrastrando) { if (arrastrando) onSiguiendoAhora(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Con este relleno, el verso que va "al principio" de la lista queda un poco arriba de la mitad.
        val rellenoArriba = maxHeight * 0.40f
        val rellenoAbajo = maxHeight * 0.58f
        var primera by remember(lineas) { mutableStateOf(true) }
        LaunchedEffect(actual, siguiendo, lineas) {
            if (!siguiendo || lineas.isEmpty()) return@LaunchedEffect
            if (primera) lista.scrollToItem(actual) else lista.animateScrollToItem(actual)
            primera = false
        }
        LazyColumn(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0f to Color.Transparent, 0.11f to Color.Black, 0.89f to Color.Black, 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                },
            state = lista,
            contentPadding = PaddingValues(top = rellenoArriba, bottom = rellenoAbajo),
        ) {
            itemsIndexed(lineas, key = { i, l -> "${l.ms}-$i" }) { i, l ->
                val esta = i == actual
                val lejos = kotlin.math.abs(i - actual).coerceAtMost(3)
                // El desenfoque por verso es una capa más por cuadro; en modo ligero se cambia por transparencia.
                val ligero = ModoLigero.activo
                val apagado = if (ligero && siguiendo) 1f - 0.2f * (lejos - 1).coerceAtLeast(0) else 1f
                val alfa by animateFloatAsState(if (esta) 1f else (if (i < actual) 0.45f else 0.62f) * apagado, tween(250), label = "alfa")
                val escala by animateFloatAsState(if (esta) 1f else 0.94f, tween(260, easing = ASENTAR), label = "escala")
                // Los que no suenan, borrosos según qué tan lejos están (si lees por tu cuenta, nítidos).
                val borroso by animateFloatAsState(if (siguiendo && !ligero) lejos * 1.5f else 0f, tween(300), label = "borroso")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toqueSinOnda({ onIrA(l.ms + desfase); onSiguiendoAhora(true) }, { if (alDejar != null) { vibrar.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); alDejar(l.ms) } })
                        .blur(borroso.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)
                        .graphicsLayer {
                            alpha = alfa
                            scaleX = escala
                            scaleY = escala
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        }
                        .padding(vertical = 6.dp),
                ) {
                    OnixText(
                        l.marcada(if (esta && siguiendo) posicion - desfase else null, e.tinta, l.texto.substringBefore('\n')), size = tamano.sp, color = e.tinta,
                        weight = if (esta) FontWeight.ExtraBold else FontWeight.Bold,
                        align = TextAlign.Start, maxLines = Int.MAX_VALUE,
                        fontOverride = dev.moros.onix.theme.letraDeCanciones,
                    )
                    val debajo = l.texto.substringAfter('\n', "")
                    if (debajo.isNotBlank()) {
                        OnixText(
                            debajo, size = (tamano * 0.8f).sp, color = e.tinta.copy(alpha = 0.85f),
                            align = TextAlign.Start, maxLines = Int.MAX_VALUE,
                            fontOverride = dev.moros.onix.theme.letraDeCanciones, numerosFijos = false,
                        )
                    }
                }
            }
        }
    }
}

/**
 * El asa de la letra Ancha: jalarla hacia abajo la amplía (tapa el título y baja hasta los controles) y luego la lleva
 * a pantalla completa; hacia arriba regresa. Un toque pasa al siguiente nivel. La flechita gira en el último tramo.
 */
@Composable
private fun AsaLetra(
    nivel: () -> Float,
    onJalar: (dyPx: Float, base: Float) -> Unit,
    onSoltar: (excursionPx: Float, velocidadPxMs: Float, base: Float) -> Unit,
) {
    val e = Onix.reproductor
    val o = Onix.current
    val onJalarAhora by rememberUpdatedState(onJalar)
    val onSoltarAhora by rememberUpdatedState(onSoltar)
    val asaArriba = remember { floatArrayOf(0f) }
    val etiqueta = when (kotlin.math.round(nivel()).toInt()) {
        0 -> "Jala para ampliar"
        1 -> "Jala más para pantalla completa"
        else -> "Jala hacia arriba para salir"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .onGloballyPositioned { asaArriba[0] = it.positionInWindow().y }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val base = nivel()
                    val rastreo = VelocityTracker()
                    // La caja crece con el dedo: se mide en la pantalla, no dentro del asa (que se mueve).
                    val y0 = asaArriba[0] + down.position.y
                    var total = 0f
                    var excursion = 0f
                    rastreo.addPosition(down.uptimeMillis, Offset(0f, 0f))
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (c.pressed) total = asaArriba[0] + c.position.y - y0
                        rastreo.addPosition(c.uptimeMillis, Offset(0f, total))
                        if (!c.pressed) break
                        excursion = maxOf(excursion, kotlin.math.abs(total))
                        if (excursion >= 7f) onJalarAhora(total, base)
                        c.consume()
                    }
                    onSoltarAhora(excursion, rastreo.calculateVelocity().y / 1000f, base)
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            IconosRepro.minimizar, null, tint = e.tinta,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = 180f * (nivel() - 1f).coerceIn(0f, 1f) },
        )
        Spacer(Modifier.width(8.dp))
        OnixText(etiqueta, size = o.text(12), color = e.tinta.copy(alpha = 0.85f), align = TextAlign.Start, numerosFijos = false)
    }
}
