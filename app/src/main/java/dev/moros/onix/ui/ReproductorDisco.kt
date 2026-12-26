package dev.moros.onix.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.AlTerminar
import dev.moros.onix.data.AvisoFallo
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.grimorio.ColoresGrimorio
import dev.moros.onix.playback.EstadoAutomix
import dev.moros.onix.playback.LocalPosicion
import dev.moros.onix.playback.ModoGrimorio
import dev.moros.onix.playback.OnixPlayer
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.OnixTheme
import dev.moros.onix.theme.TintasDisco
import dev.moros.onix.theme.reproductor
import dev.moros.onix.theme.temaDisco
import dev.moros.onix.theme.toColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/** El color de la portada de [uri]; mientras carga (o si no trae) se queda el que había, para que la app no parpadee. */
@Composable
private fun rememberColorDePortada(uri: android.net.Uri?, inicial: Color?, alSaber: (Color?) -> Unit = {}): Color? {
    val chica = rememberArtwork(uri, 48.dp)
    val color by produceState(inicial, chica) {
        val img = chica ?: return@produceState
        value = withContext(Dispatchers.Default) { colorDominante(img) }
        alSaber(value)
    }
    return color
}

/** El tema Disco con los colores de lo que suena. */
@Composable
internal fun rememberTemaDisco(player: OnixPlayer): OnixTheme {
    val context = LocalContext.current
    // Solo cuando cambia la canción: el estado del reproductor cambia mucho más seguido y el tema arrastra a toda la app.
    val song by remember(player) { player.state.map { it.song }.distinctUntilChanged { a, b -> a?.uri == b?.uri } }.collectAsState(player.state.value.song)
    // Con una página del Grimorio, todo va de vino: el color de una canción sellada la adelantaría.
    val grimorio by ModoGrimorio.fecha.collectAsState()
    val propio = rememberTemaDisco(song) { if (ModoGrimorio.fecha.value == null) DisenoElegido.recordarColor(context, it) }
    val vino = remember { temaDisco(ColoresGrimorio.lacre) }
    return if (grimorio != null) vino else propio
}

@Composable
internal fun rememberTemaDisco(song: Song?, alSaber: (Color?) -> Unit = {}): OnixTheme {
    // En una mezcla manda la que entra desde su golpe, como en la pantalla: si no, los botones se quedarían con el color de la otra.
    val vista = vistaCrucePara(song)?.takeIf { it.plan != null }
    val vistaAhora by rememberUpdatedState(vista)
    var yaEntro by remember(vista?.entrante) { mutableStateOf(false) }
    LaunchedEffect(vista?.entrante) {
        while (!yaEntro) {
            val v = vistaAhora ?: return@LaunchedEffect
            if (v.mezcla == 1f || EstadoAutomix.enLaNueva(v.saliente) != null) yaEntro = true else delay(100)
        }
    }
    val color = rememberColorDePortada(if (yaEntro) vista?.uri ?: song?.uri else song?.uri, DisenoElegido.ultimoColor, alSaber)
    return remember(color) { temaDisco(color) }
}

/**
 * El color liso de detrás del disco. Cambia suave con la canción y, en una mezcla de Automix, camina hacia el de la que entra al
 * mismo paso que la música.
 */
@Composable
internal fun rememberFondoDisco(): State<Color> {
    val base = Onix.reproductor.base
    val momento = LocalMomentoCruce.current
    val arteNueva = rememberArtwork(momento?.cruce?.uri, 48.dp)
    val nueva by produceState<Color?>(null, arteNueva) {
        val img = arteNueva
        value = if (img == null) null else withContext(Dispatchers.Default) { temaDisco(colorDominante(img)).colors.background.toColor() }
    }
    val propio = remember { androidx.compose.animation.Animatable(base) }
    val momentoAhora by rememberUpdatedState(momento)
    val visto = remember {
        derivedStateOf {
            val m = momentoAhora
            val n = nueva
            if (m == null || n == null) propio.value else lerp(propio.value, n, m.escena(carrusel = false).fondo.coerceIn(0f, 1f))
        }
    }
    val ultimo = remember { arrayOf(base) }
    LaunchedEffect(momento, base) {
        if (momento == null) {
            // Al acabar una mezcla se sigue desde donde quedó: el tema ya trae el color nuevo y volver al viejo daría un parpadeo.
            propio.snapTo(ultimo[0])
            propio.animateTo(base, tween(600))
            ultimo[0] = base
        } else {
            androidx.compose.runtime.snapshotFlow { visto.value }.collect { ultimo[0] = it }
        }
    }
    return visto
}

/** Las tres velocidades de un tocadiscos, puestas en lo que la app aguanta (hasta 2×). El tono de la voz no cambia. */
private val VELOCIDADES = listOf("33" to 1f, "45" to 1.35f, "78" to 2f)

/** Lo que miden, de abajo hacia arriba, "A continuación", los controles, el renglón del tiempo y el título de un renglón. */
private val ALTO_DE_ABAJO = 64 + 8 + 80 + 12 + 40 + 12 + 68

/**
 * El reproductor de Disco: el vinilo con la portada de etiqueta y su brazo en lugar de la barra de tiempo. Girar el disco afina
 * (una vuelta = [MS_POR_VUELTA]) y mover la aguja brinca a cualquier parte; tocarlo saca la letra y dos toques saltan 10 s.
 * La cola, los avisos y lo demás son los de siempre: esto solo es lo que va en medio de [ReproductorOnix].
 */
@Composable
internal fun EscenaDisco(
    state: PlayerState,
    liked: Boolean,
    actions: PlayerActions,
    ancho: Dp,
    alto: Dp,
    fondo: () -> Color,
    /** Hay un fondo propio detrás: lo de abajo lo deja ver. */
    sobreFoto: Boolean,
    onClose: () -> Unit,
    onOpenMenu: () -> Unit,
    onMenuCancion: (() -> Unit)?,
    sonandoDesde: String?,
    remota: Boolean,
    descargada: Boolean,
    avanceDescarga: dev.moros.onix.data.Avance?,
    onDescargar: () -> Unit,
    onDetenerDescarga: () -> Unit,
    onArtista: (() -> Unit)?,
    enVivo: Boolean,
    videoclip: String?,
    onVideo: (Boolean) -> Unit,
    alTerminar: AlTerminar,
    onAlTerminar: (AlTerminar) -> Unit,
    velocidad: Float,
    onVelocidad: (Float) -> Unit,
    showLyrics: Boolean,
    onLyrics: (Boolean) -> Unit,
    traduccion: Traduccion,
    escalaLetra: Float,
    aviso: AvisoFallo?,
    avisoCorto: String?,
    onAvisoGuia: () -> Unit,
    onAvisoCerrar: () -> Unit,
    onAvisoReintentar: (() -> Unit)?,
    esFavorita: (Song) -> Boolean,
    onAlternarFavorita: (Song) -> Unit,
) = ConLetraElegida(reproductor = true) {
    val e = Onix.reproductor
    val o = Onix.current
    val song = state.song
    val tope = alto - ALTO_DE_ABAJO.dp
    val m = remember(ancho, tope) { MedidasDisco(ancho.value, tope.value, e.cabeza.toFloat()) }
    // El disco no se mueve de una canción a otra, pero un título de dos renglones o una letra grande suben más que [tope]: lo que va
    // encima del disco acaba donde de verdad empieza el título.
    var altoDeAbajo by remember { mutableStateOf(ALTO_DE_ABAJO.dp) }
    val libre = minOf(tope, alto - altoDeAbajo)
    val densidad = LocalDensity.current
    val momento = LocalMomentoCruce.current

    // Por dónde va la canción (0..1): el dedo manda; si no, el reproductor, y en una mezcla la que entra desde su golpe.
    val avance = rememberAvance(state.durationMs)
    var arrastre by remember(song?.id) { mutableStateOf<Float?>(null) }
    val momentoAhora by rememberUpdatedState(momento)
    val va = remember(song?.id) {
        derivedStateOf {
            val c = momentoAhora
            arrastre ?: if (c == null || c.cruce.duracionMs <= 0) avance.floatValue else {
                val nueva = (c.posicionNueva / c.cruce.duracionMs).toFloat().coerceIn(0f, 1f)
                avance.floatValue + (nueva - avance.floatValue) * c.relevoBarra
            }
        }
    }
    val letra by animateFloatAsState(if (showLyrics) 1f else 0f, tween(360, easing = FastOutSlowInEasing), label = "letraDisco")
    // Sin nada que oír, o con la letra encima, el brazo se va a descansar.
    val guardado by animateFloatAsState(if (song == null || showLyrics) 1f else 0f, tween(420, easing = FastOutSlowInEasing), label = "brazo")
    val radioAguja = remember(m, enVivo, va) {
        derivedStateOf {
            val r = if (enVivo) m.radioDe(0.3f) else m.radioDe(va.value)
            r + (m.descanso - r) * guardado
        }
    }

    var girandoADedo by remember { mutableStateOf(false) }
    var moviendoAguja by remember { mutableStateOf(false) }
    val dedo = remember { mutableFloatStateOf(0f) }
    val giro = rememberGiro(state.isPlaying && !girandoADedo, (7_200 / velocidad.coerceAtLeast(0.25f)).toInt())
    var salto by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        Acetato(m)
        // Lo que la aguja ya recorrió, un poco más claro.
        if (!enVivo) {
            // De medio en medio dp: la aguja avanza mucho menos que eso entre un cuadro y otro.
            val oido by remember(radioAguja) { derivedStateOf { (radioAguja.value * 2f).roundToInt() / 2f } }
            Spacer(
                Modifier.fillMaxSize().drawBehind {
                    val r = oido
                    val desde = 228f * m.escala
                    if (r < desde && guardado < 1f) {
                        drawCircle(TintasDisco.oido.copy(alpha = TintasDisco.oido.alpha * (1f - guardado)), radius = ((desde + r) / 2f).dp.toPx(),
                            center = m.centro.px(this), style = Stroke((desde - r).dp.toPx()))
                    }
                },
            )
        }
        Etiqueta(state, m, fondo, viva = state.isPlaying && !showLyrics) { giro.floatValue + dedo.floatValue + jalonDelDisco(momentoAhora) }
        Brazo(m, levantado = moviendoAguja) { m.angulo(radioAguja.value) }
        ToquesDelDisco(
            m = m, state = state, actions = actions, enVivo = enVivo, activo = !showLyrics && song != null, altoTope = tope,
            radio = { radioAguja.value }, va = { va.value },
            onGirar = { grados -> dedo.floatValue = (dedo.floatValue + grados) % 360f },
            onArrastre = { arrastre = it }, onGirando = { girandoADedo = it }, onAguja = { moviendoAguja = it },
            onSalto = { salto = it }, onTocar = { onLyrics(true) },
        )
        Box(Modifier.offset((m.centro.x - m.etiqueta).dp, (m.centro.y - m.etiqueta).dp).size((m.etiqueta * 2f).dp), contentAlignment = Alignment.Center) {
            AvisoPortada(visible = salto != 0, texto = if (salto >= 0) "+$salto s" else "−${-salto} s", modifier = Modifier)
        }

        // El disco se hunde en el color de la canción, y ahí empieza lo de abajo.
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val f = fondo()
                val t = tope.toPx()
                val desde = t - 96.dp.toPx()
                // Hasta la orilla del celular, también debajo de la barra de Android.
                drawRect(Brush.verticalGradient(listOf(f.copy(alpha = 0f), if (sobreFoto) f.copy(alpha = 0.5f) else f), startY = desde, endY = t), topLeft = Offset(0f, desde), size = Size(size.width, size.height * 1.5f - desde))
                if (letra > 0f) drawRect(f.copy(alpha = 0.88f * letra), topLeft = Offset(0f, -size.height * 0.2f), size = Size(size.width, t + size.height * 0.2f))
            },
        )

        if (letra > 0f) {
            Box(Modifier.fillMaxWidth().padding(top = e.cabeza.dp).height(libre - (e.cabeza + 8).dp).graphicsLayer { alpha = letra }) {
                LetraCaja(
                    state = state, traduccion = traduccion, tamano = 26f * escalaLetra, radio = 0.dp, actions = actions,
                    onPortada = { onLyrics(false) }, sinFondo = true, volver = "Disco",
                )
            }
        }
        if (aviso != null) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = e.cabeza.dp).height(libre - (e.cabeza + 16).dp)) {
                TarjetaAvisoPortada(aviso, 16.dp, onAvisoReintentar, onAvisoGuia, onAvisoCerrar)
            }
        }

        // ── Arriba: cerrar y de dónde viene. A la derecha está el pivote del brazo. ──
        Row(
            Modifier.height(e.cabeza.dp).padding(start = 4.dp).widthIn(max = (m.pivote.x - 32f * m.escala).coerceAtLeast(120f).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlSlot(onClick = onClose) { Icon(IconosRepro.minimizar, "Minimizar", tint = TintasDisco.sobreDisco) }
            Spacer(Modifier.width(4.dp))
            Column {
                OnixText(if (sonandoDesde != null) "Sonando desde" else "Sonando", size = o.text(13), color = TintasDisco.sobreDiscoTenue, align = TextAlign.Start, numerosFijos = false)
                if (sonandoDesde != null) OnixText(sonandoDesde, size = o.text(14), color = TintasDisco.sobreDisco, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false)
            }
        }

        if (!enVivo && videoclip != null && momento == null && !showLyrics && aviso == null) {
            PildoraVerVideo(
                enVideo = false, clave = song?.id,
                onClick = { onVideo(true); if (!state.isPlaying) actions.onTogglePlay() },
                modifier = Modifier.offset(16.dp, libre - 56.dp),
            )
        }

        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().onSizeChanged { altoDeAbajo = with(densidad) { it.height.toDp() } }) {
            TituloYCorazon(
                state, liked, actions, remota, descargada, avanceDescarga, onDescargar, onDetenerDescarga, onArtista, enVivo, avisoCorto,
                onMenuCancion, esFavorita, onAlternarFavorita,
                alFinal = { ControlSlot(onClick = onOpenMenu) { Icon(IconosRepro.menu, "Menú", tint = e.tinta) } },
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = e.margen.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { TiempoDisco(state.durationMs, enVivo, velocidad) { arrastre } }
                if (!enVivo) SelectorVelocidad(velocidad, onVelocidad)
            }
            Spacer(Modifier.height(12.dp))
            Controles(state, actions, alTerminar, onAlTerminar)
            Spacer(Modifier.height((8 + e.colaAlto).dp))
        }
    }
}

private fun Offset.px(d: DrawScope): Offset = with(d) { Offset(x.dp.toPx(), y.dp.toPx()) }

/** El disco quieto: surcos, las rayas entre canciones y la luz, que no se mueve con él. También la base del brazo. */
@Composable
private fun Acetato(m: MedidasDisco) {
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val c = Offset(m.centro.x.dp.toPx(), m.centro.y.dp.toPx())
            val r = m.radio.dp.toPx()
            val dibujo = acetato(c, r, grande = true)
            val sombra = Brush.radialGradient(0.92f to TintasDisco.sombra.copy(alpha = 0.5f), 1f to Color.Transparent, center = c + Offset(0f, 8.dp.toPx()), radius = r + 24.dp.toPx())
            val base = Offset(m.pivote.x.dp.toPx(), m.pivote.y.dp.toPx())
            onDrawBehind {
                drawCircle(sombra, r + 24.dp.toPx(), c + Offset(0f, 8.dp.toPx()))
                dibujo()
                drawCircle(TintasDisco.orilla, r - 0.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                drawCircle(TintasDisco.sombra.copy(alpha = 0.4f), 34.dp.toPx() * m.escala, base + Offset(0f, 4.dp.toPx()))
                drawCircle(TintasDisco.baseBrazo, 32.dp.toPx() * m.escala, base)
                drawCircle(TintasDisco.orillaBase, 31.dp.toPx() * m.escala, base, style = Stroke(1.dp.toPx()))
            }
        },
    )
}

/** Al saltar de canción, lo que la mano jala el disco antes de soltarlo. */
internal fun jalonDelDisco(momento: MomentoCruce?): Float = if (momento == null || cruceQuieto) 0f else momento.escena(carrusel = false).giroDisco

/** La portada recortada en círculo: lo único que gira (en los surcos la vuelta no se nota). */
@Composable
private fun Etiqueta(state: PlayerState, m: MedidasDisco, fondo: () -> Color, viva: Boolean, giro: () -> Float) {
    val e = Onix.reproductor
    val song = state.song
    val lado = (m.etiqueta * 2f).dp
    val momento = LocalMomentoCruce.current
    Box(Modifier.offset((m.centro.x - m.etiqueta).dp, (m.centro.y - m.etiqueta).dp).size(lado).marcoDePortada(lado / 2, funde = true), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = giro(); clip = true; shape = CircleShape }.background(e.hueco)) {
            PortadaDeEtiqueta(song, momento, lado) { s, arte -> MovimientoDeLaCancion(s, arte, anda = viva && momento == null && s?.id == song?.id) }
        }
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                drawCircle(TintasDisco.aroEtiqueta, size.minDimension / 2f, style = Stroke(2.dp.toPx()))
                drawCircle(fondo(), 11.dp.toPx() * m.escala)
                drawCircle(TintasDisco.sombra.copy(alpha = 0.5f), 11.dp.toPx() * m.escala, style = Stroke(1.dp.toPx()))
            },
        )
    }
}

/**
 * La portada de la etiqueta (de [lado]): cambia con un fundido y, en una mezcla, deja pasar a la que entra al ritmo de la música.
 * [encima] = lo que se mueve sobre ella; solo en el reproductor (el disco de abajo la lleva quieta).
 */
@Composable
internal fun PortadaDeEtiqueta(song: Song?, momento: MomentoCruce?, lado: Dp, encima: @Composable (Song?, ImageBitmap?) -> Unit = { _, _ -> }) {
    val e = Onix.reproductor
    AnimatedContent(
        targetState = song, contentKey = { it?.id },
        transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(320)) }, label = "etiqueta",
    ) { s ->
        val arte = rememberArtwork(s?.uri, lado)
        if (arte != null) Image(arte, "Portada", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(e.hueco), contentAlignment = Alignment.TopCenter) {
            // Arriba y no al centro: ahí va el hoyo del disco.
            Icon(IconosRepro.cancion, null, tint = e.tenue, modifier = Modifier.padding(top = lado * 0.16f).size((lado * 0.2f).coerceIn(8.dp, 32.dp)))
        }
        encima(s, arte)
    }
    if (momento != null) ArteEntranteAutomix(momento.cruce, lado, alfa = { momento.escena(carrusel = false).entra.alfa })
    else ArteEntranteAutomix(vistaCrucePara(song)?.takeIf { it.plan == null || it.mezcla == 1f }, lado)
}

/** El brazo, dibujado acostado con su pivote en (0, 0) y la aguja en (282, 10); para moverlo solo gira su capa. */
@Composable
private fun Brazo(m: MedidasDisco, levantado: Boolean, angulo: () -> Float) {
    val alza by animateFloatAsState(if (levantado) 1f else 0f, tween(180), label = "alza")
    val esc = m.brazo / hypot(PUNTA.x, PUNTA.y)
    // La aguja no está en el eje del brazo sino un poco abajo: ese ángulo se descuenta.
    val desvio = atan2(PUNTA.y, PUNTA.x)
    val antes = 48f * esc
    val medio = 32f * esc
    val largo = 344f * esc
    Canvas(
        Modifier.offset((m.pivote.x - antes).dp, (m.pivote.y - medio).dp).size(largo.dp, (medio * 2f).dp).graphicsLayer {
            transformOrigin = TransformOrigin(antes / largo, 0.5f)
            rotationZ = (angulo() - desvio) * 180f / PI.toFloat()
        },
    ) {
        val u = esc * 1.dp.toPx()
        translate(antes.dp.toPx(), size.height / 2f) {
            scale(u, u, Offset.Zero) {
                val metal = Brush.verticalGradient(0f to TintasDisco.metalClaro, 0.45f to TintasDisco.metal, 1f to TintasDisco.metalOscuro, startY = -13f, endY = 13f)
                // Levantado se despega de su sombra.
                translate(5f + 6f * alza, -9f - 9f * alza) { drawPath(TUBO, TintasDisco.sombra.copy(alpha = 0.35f - 0.12f * alza), style = Stroke(10f, cap = StrokeCap.Round)) }
                drawRoundRect(metal, Offset(-44f, -13f), Size(30f, 26f), androidx.compose.ui.geometry.CornerRadius(4f))
                drawPath(TUBO, metal, style = Stroke(9f, cap = StrokeCap.Round))
                translate(0f, -1.5f) { drawPath(TUBO, TintasDisco.metalClaro.copy(alpha = 0.8f), style = Stroke(1.6f)) }
                drawPath(CAPSULA_AGUJA, TintasDisco.capsula)
                drawLine(TintasDisco.aguja, Offset(276f, 5f), PUNTA, 4f)
                drawCircle(metal, 15f, Offset.Zero)
                drawCircle(TintasDisco.tornillo, 6f, Offset.Zero)
            }
        }
    }
}

private val PUNTA = Offset(282f, 10f)
private val TUBO = Path().apply { moveTo(-20f, 0f); lineTo(170f, 0f); cubicTo(215f, 0f, 225f, 12f, 258f, 4f) }
private val CAPSULA_AGUJA = Path().apply { moveTo(250f, -8f); lineTo(284f, -12f); lineTo(288f, 4f); lineTo(254f, 12f); close() }

/** Todos los toques del disco en un solo lugar, para que girar, mover la aguja y tocar no se peleen. */
@Composable
private fun ToquesDelDisco(
    m: MedidasDisco,
    state: PlayerState,
    actions: PlayerActions,
    enVivo: Boolean,
    activo: Boolean,
    altoTope: Dp,
    radio: () -> Float,
    va: () -> Float,
    onGirar: (Float) -> Unit,
    onArrastre: (Float?) -> Unit,
    onGirando: (Boolean) -> Unit,
    onAguja: (Boolean) -> Unit,
    onSalto: (Int) -> Unit,
    onTocar: () -> Unit,
) {
    val estado by rememberUpdatedState(state)
    val acciones by rememberUpdatedState(actions)
    val radioAhora by rememberUpdatedState(radio)
    val vaAhora by rememberUpdatedState(va)
    val girar by rememberUpdatedState(onGirar)
    val arrastrar by rememberUpdatedState(onArrastre)
    val tocar by rememberUpdatedState(onTocar)
    val sinTiempo by rememberUpdatedState(enVivo)
    val duracion by rememberUpdatedState(LocalMomentoCruce.current?.takeIf { it.cambiada && !it.adelantada }?.cruce?.duracionMs?.takeIf { it > 0 } ?: state.durationMs)
    val vibrar = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()
    val soltando = remember { arrayOfNulls<Job>(1) }
    val toques = remember { ToquesSeguidos() }
    val porciento by remember { derivedStateOf { (vaAhora() * 100f).roundToInt() / 100f } }
    if (!activo) return

    fun alTocar(x: Float) {
        val signo = if (x < m.centro.x) -1 else 1
        if (!sinTiempo && toques.enRacha()) {
            toques.pendiente?.cancel()
            toques.salto = if (toques.salto != 0 && (toques.salto > 0) == (signo > 0)) toques.salto + 10 * signo else 10 * signo
            onSalto(toques.salto)
            toques.pendiente = alcance.launch {
                delay(650)
                acciones.onSaltar(toques.salto * 1_000L)
                delay(250)
                toques.salto = 0
                onSalto(0)
            }
        } else if (!sinTiempo) {
            toques.pendiente = alcance.launch { delay(280); tocar() }
        }
        toques.ultimo = android.os.SystemClock.uptimeMillis()
    }

    Box(
        Modifier.fillMaxWidth().height(altoTope)
            .semantics {
                contentDescription = "Disco. Gíralo para adelantar o mueve la aguja"
                if (!enVivo) {
                    progressBarRangeInfo = ProgressBarRangeInfo(porciento, 0f..1f)
                    setProgress { p -> acciones.onSeek(p.coerceIn(0f, 1f)); true }
                }
            }
            .pointerInput(m) {
                awaitEachGesture {
                    val abajo = awaitFirstDown()
                    fun dp(p: Offset) = Offset(p.x.toDp().value, p.y.toDp().value)
                    val inicio = dp(abajo.position)
                    val radioAlTomar = radioAhora()
                    val conAguja = !sinTiempo && m.tomaElBrazo(inicio, radioAlTomar)
                    if (!conAguja && !m.enElDisco(inicio)) return@awaitEachGesture
                    val cancion = estado.song?.id
                    var antes = inicio
                    var movido = false
                    var ms = 0f
                    var meta: Float? = null
                    var segundo = 0
                    var cancelado = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        // Dos dedos son el pellizco que cierra el reproductor.
                        if (ev.changes.count { it.pressed } > 1) { cancelado = true; break }
                        val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                        val ahora = dp(c.position)
                        if (!c.pressed) break
                        if (!movido) {
                            if ((c.position - abajo.position).getDistance() <= viewConfiguration.touchSlop) continue
                            movido = true
                            soltando[0]?.cancel()
                            ms = vaAhora() * duracion
                            segundo = (ms / 1_000f).toInt()
                            if (conAguja) onAguja(true) else onGirando(true)
                            vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        if (conAguja) {
                            meta = m.avanceDe(radioAlTomar + (ahora - m.centro).getDistance() - (inicio - m.centro).getDistance())
                        } else {
                            val grados = giroEntre(m.centro, antes, ahora)
                            girar(grados)
                            if (!sinTiempo && duracion > 0) {
                                ms = (ms + grados / 360f * MS_POR_VUELTA).coerceIn(0f, duracion.toFloat())
                                meta = ms / duracion
                                // Un golpecito por segundo: se cuenta sin ver.
                                if ((ms / 1_000f).toInt() != segundo) { segundo = (ms / 1_000f).toInt(); vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            }
                        }
                        meta?.let { arrastrar(it) }
                        antes = ahora
                        c.consume()
                    }
                    onAguja(false)
                    onGirando(false)
                    val destino = meta
                    when {
                        cancelado || cancion != estado.song?.id -> arrastrar(null)
                        !movido -> alTocar(inicio.x)
                        destino != null -> {
                            acciones.onSeek(destino)
                            // La aguja se queda donde la soltaste hasta que el reproductor llegue ahí; si no, regresa y vuelve a brincar.
                            soltando[0] = alcance.launch { delay(650); arrastrar(null) }
                        }
                    }
                }
            },
    )
}

private class ToquesSeguidos {
    var ultimo = -1_000L
    var salto = 0
    var pendiente: Job? = null
    fun enRacha() = salto != 0 || android.os.SystemClock.uptimeMillis() - ultimo < 280
}

/** "1:12 de 2:52". Aparte para que el segundero no redibuje el disco. */
@Composable
private fun TiempoDisco(durationMs: Long, enVivo: Boolean, velocidad: Float, arrastre: () -> Float?) {
    val e = Onix.reproductor
    val o = Onix.current
    if (enVivo) {
        OnixText("En vivo", size = o.text(15), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false)
        return
    }
    val posicion by LocalPosicion.current.collectAsState()
    val momento = LocalMomentoCruce.current?.takeIf { it.cruce.duracionMs > 0 }
    val enLaNueva = momento != null && momento.cambiada && !momento.adelantada
    val dura = if (enLaNueva && momento != null) momento.cruce.duracionMs else durationMs
    val nuevaMs by remember(momento) { derivedStateOf { ((momento?.posicionNueva ?: 0.0) / 1000).toLong() * 1000 } }
    val a = arrastre()
    val van = if (a != null) (a * dura).toLong() else if (enLaNueva) nuevaMs else posicion
    Row(verticalAlignment = Alignment.CenterVertically) {
        OnixText(tiempo(van), size = o.text(15), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start)
        // Una velocidad puesta en el menú que no es ninguna de las tres: aquí se dice, porque ninguna se ve prendida.
        val otra = velocidad.takeIf { v -> VELOCIDADES.none { abs(it.second - v) < 0.01f } }?.let { " · ${if (it % 1f == 0f) it.toInt() else it}×" }.orEmpty()
        OnixText(" de ${tiempo(dura)}$otra", size = o.text(13), color = e.tenue, weight = FontWeight.Medium, align = TextAlign.Start)
    }
}

@Composable
private fun SelectorVelocidad(velocidad: Float, onVelocidad: (Float) -> Unit) {
    val e = Onix.reproductor
    val o = Onix.current
    // Se prende al tocarla: el reproductor avisa el cambio un momento después.
    var puesta by remember(velocidad) { mutableFloatStateOf(velocidad) }
    Row(Modifier.clip(CircleShape).background(e.cola).padding(4.dp), horizontalArrangement = Arrangement.Start) {
        VELOCIDADES.forEach { (nombre, v) ->
            val si = abs(puesta - v) < 0.01f
            val relleno by animateColorAsState(if (si) e.tinta else e.tinta.copy(alpha = 0f), tween(180), label = "vel")
            Box(
                Modifier.size(width = 44.dp, height = 32.dp).clip(CircleShape).background(relleno).clickableSinOnda { puesta = v; onVelocidad(v) }
                    .semantics { selected = si; role = Role.RadioButton; contentDescription = "Velocidad $nombre" },
                contentAlignment = Alignment.Center,
            ) { OnixText(nombre, size = o.text(14), color = if (si) e.base else e.tenue, weight = FontWeight.ExtraBold) }
        }
    }
}
