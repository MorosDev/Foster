package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.filled.Album
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CoverFrame
import dev.moros.onix.theme.Onix

/** Acciones del reproductor que la pantalla puede pedir. */
class PlayerActions(
    val onTogglePlay: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeek: (Float) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onToggleFavorite: () -> Unit,
    /** Adelantar/atrasar (ms) con dobles toques en la portada. */
    val onSaltar: (Long) -> Unit = {},
    /** Deslizar la portada a la derecha: la canción anterior (sin "regresar al inicio"). */
    val onAnteriorCancion: () -> Unit = onPrevious,
    /** Mantener presionada la portada: 2× (DOBLE_NO / DOBLE_MANTENIDO / DOBLE_FIJO). */
    val onDobleVelocidad: (Int) -> Unit = {},
)

/**
 * Pantalla del reproductor. Ocupa la pantalla exacta, sin desplazamiento. Gestos:
 * - tocar la portada alterna portada / letra; doble toque a un lado = ±10 s (cada toque más suma 10)
 * - mantener presionada la portada = 2× mientras sigas presionando; deslizar hacia abajo sin soltar lo deja fijo
 *   (un toque lo quita)
 * - deslizar la portada a los lados cambia de canción (el marco se cambia en Ajustes o en el ⋮)
 * - la flecha o el gesto de atrás vuelven a la biblioteca
 */
@Composable
fun PlayerScreen(
    state: PlayerState,
    liked: Boolean,
    actions: PlayerActions,
    onClose: () -> Unit,
    onOpenMenu: () -> Unit,
    onCoverFrameChange: (CoverFrame) -> Unit,
    /** De dónde se puso a sonar ("Rap · 24 nov", "Explorar"…); null = solo "SONANDO". */
    sonandoDesde: String? = null,
    /** Mandar lo que suena con un link de Foster (null = no se puede, p. ej. una radio). */
    onCompartir: (() -> Unit)? = null,
    /** Agregar lo que suena a una playlist (null = no se puede, p. ej. una radio). */
    onAgregarAPlaylist: (() -> Unit)? = null,
    /** Los comentarios de YouTube de lo que suena (null = no hay, p. ej. una radio). */
    onComentarios: (() -> Unit)? = null,
    /** El 2× de la portada (DOBLE_NO / DOBLE_MANTENIDO / DOBLE_FIJO), para mostrarlo. */
    dobleVelocidad: Int = dev.moros.onix.playback.DOBLE_NO,
    onOpenQueue: () -> Unit,
    /** La canción es de internet (sin descargar): en vez del corazón va el botón de descargar. */
    remota: Boolean = false,
    onDescargar: () -> Unit = {},
    avanceDescarga: dev.moros.onix.data.Avance? = null,
    /** La de internet que suena ya está en el celular: se muestra ✓ (no se puede bajar otra vez). */
    descargada: Boolean = false,
    onDetenerDescarga: () -> Unit = {},
    /** Tocar el nombre del artista: abre su página. */
    onArtista: (() -> Unit)? = null,
    /** Es una radio en vivo: sin barra de tiempo, sin corazón ni descarga, sin letra. */
    enVivo: Boolean = false,
    /** El videoclip de lo que suena (null = no tiene, o sin internet): sale el selector "Canción | Video". */
    videoclip: String? = null,
    /** Se está viendo el video en lugar de la portada. */
    enVideo: Boolean = false,
    onVideo: (Boolean) -> Unit = {},
    /** Donde se dibuja el video (lo da OnixApp con el reproductor). */
    vistaVideo: @Composable (Modifier) -> Unit = {},
) {
    val o = Onix.current
    val p = o.palette
    val song = state.song

    BackHandler(onBack = onClose)

    var showLyrics by remember { mutableStateOf(false) }
    val enVivoAhora by rememberUpdatedState(enVivo)
    androidx.compose.runtime.LaunchedEffect(enVivo) { if (enVivo) showLyrics = false }
    // El marco vive en el tema (se guarda); deslizar la portada lo cambia igual que el menú.
    val frame = o.source.shape.coverFrame
    val accionesAhora by rememberUpdatedState(actions)
    val dobleAhora by rememberUpdatedState(dobleVelocidad)
    val vibrar = androidx.compose.ui.platform.LocalHapticFeedback.current
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    // Dobles toques: cuántos segundos se van a saltar (negativo = atrás) y los pendientes (letra / aplicar el salto).
    var salto by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val pendientes = remember { arrayOfNulls<kotlinx.coroutines.Job>(2) }
    val ultimoToque = remember { longArrayOf(0L) }
    val alTocar: (Float, Float) -> Unit = remember {
        { x, ancho ->
            val ahora = android.os.SystemClock.uptimeMillis()
            val signo = if (x < ancho / 2) -1 else 1
            val enRacha = pendientes[1]?.isActive == true
            when {
                // Con el 2× fijo, un toque lo quita (y no abre la letra).
                dobleAhora == dev.moros.onix.playback.DOBLE_FIJO -> accionesAhora.onDobleVelocidad(dev.moros.onix.playback.DOBLE_NO)
                !enVivoAhora && (enRacha || ahora - ultimoToque[0] < 280) -> {
                    pendientes[0]?.cancel()
                    // Cambió de lado a media racha: se aplica lo que llevaba y empieza otra.
                    if (enRacha && salto != 0 && (salto > 0) != (signo > 0)) {
                        pendientes[1]?.cancel()
                        accionesAhora.onSaltar(salto * 1000L)
                        salto = 0
                    }
                    salto = if (pendientes[1]?.isActive == true) salto + 10 * signo else 10 * signo
                    pendientes[1]?.cancel()
                    pendientes[1] = alcance.launch {
                        kotlinx.coroutines.delay(650)
                        accionesAhora.onSaltar(salto * 1000L)
                        kotlinx.coroutines.delay(250)
                        salto = 0
                    }
                }
                else -> pendientes[0] = alcance.launch {
                    kotlinx.coroutines.delay(280)
                    if (!enVivoAhora) showLyrics = !showLyrics
                }
            }
            ultimoToque[0] = ahora
        }
    }

    val inmersivo = o.source.reproductor.diseno == dev.moros.onix.theme.DisenoReproductor.INMERSIVO
    // Al abrir el reproductor la portada "crece" a su lugar (viene del mini).
    val entrada = remember { androidx.compose.animation.core.Animatable(0.88f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        entrada.animateTo(1f, androidx.compose.animation.core.tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }

    // Portada (con su cambio animado al pasar de canción): se usa en los dos diseños.
    // Carrusel: al deslizar, la portada sigue al dedo y la vecina (siguiente o anterior) entra desde el otro lado.
    var dedo by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var conDedo by remember { mutableStateOf(false) }
    val suelta = remember { androidx.compose.animation.core.Animatable(0f) }
    /** La canción que se jaló al centro: en cuanto suena, la portada ya está en su lugar (sin desvanecido). */
    var destino by remember { mutableStateOf<Long?>(null) }
    androidx.compose.runtime.LaunchedEffect(song?.id) {
        if (destino != null && song?.id == destino) {
            suelta.snapTo(0f)
            destino = null
        }
    }
    // Se lee solo al dibujar (graphicsLayer): mover el dedo no redibuja todo el reproductor.
    val songIdAhora by rememberUpdatedState(song?.id)
    val desplazamiento: () -> Float = {
        if (destino != null && songIdAhora == destino) 0f else if (conDedo) dedo else suelta.value
    }
    val siguienteCancion = state.upNext.firstOrNull()?.song
    val anteriorCancion = state.anterior
    val siguienteAhora by rememberUpdatedState(siguienteCancion)
    val anteriorAhora by rememberUpdatedState(anteriorCancion)

    val portadaConGestos: @Composable (lado: androidx.compose.ui.unit.Dp, conMarco: Boolean) -> Unit = { lado, conMarco ->
        val gestos = Modifier
            .size(lado)
            .graphicsLayer { scaleX = entrada.value; scaleY = entrada.value; alpha = ((entrada.value - 0.88f) / 0.12f).coerceIn(0f, 1f) }
            .pointerInput(Unit) {
                // Un solo detector para todo (toque, doble toque, mantener, deslizar): así no se pelean entre ellos.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val inicio = down.position
                    var delta = androidx.compose.ui.geometry.Offset.Zero
                    // 1 = se soltó (toque), 2 = se movió (deslizar), null = siguió presionado (mantener).
                    val fase = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var r = 0
                        while (r == 0) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (c == null || !c.pressed) {
                                r = 1
                            } else {
                                delta = c.position - inicio
                                if (delta.getDistance() > viewConfiguration.touchSlop) r = 2
                            }
                        }
                        r
                    }
                    when (fase) {
                        1 -> alTocar(inicio.x, size.width.toFloat())
                        2 -> if (kotlin.math.abs(delta.x) > kotlin.math.abs(delta.y)) {
                            val ancho = size.width.toFloat()
                            val paso = ancho + 24.dp.toPx()
                            val rastreo = androidx.compose.ui.input.pointer.util.VelocityTracker()
                            // Sin vecina de ese lado: se resiste (va a un tercio) y regresa.
                            fun seguir(dx: Float): Float {
                                val hay = if (dx < 0) siguienteAhora != null else anteriorAhora != null
                                return if (hay) dx.coerceIn(-paso, paso) else dx / 3f
                            }
                            alcance.launch { suelta.stop() }
                            destino = null
                            conDedo = true
                            dedo = seguir(delta.x)
                            var dx = delta.x
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                rastreo.addPosition(c.uptimeMillis, c.position)
                                if (!c.pressed) break
                                dx = c.position.x - inicio.x
                                dedo = seguir(dx)
                                c.consume()
                            }
                            val v = rastreo.calculateVelocity().x
                            val haciaSiguiente = dx < 0 && siguienteAhora != null && (dx < -ancho * 0.3f || v < -1200f)
                            val haciaAnterior = dx > 0 && anteriorAhora != null && (dx > ancho * 0.3f || v > 1200f)
                            val desde = dedo
                            alcance.launch {
                                suelta.snapTo(desde)
                                conDedo = false
                                val curva = androidx.compose.animation.core.tween<Float>(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                when {
                                    haciaSiguiente || haciaAnterior -> {
                                        val vecina = if (haciaSiguiente) siguienteAhora else anteriorAhora
                                        suelta.animateTo(if (haciaSiguiente) -paso else paso, curva)
                                        destino = vecina?.id
                                        if (haciaSiguiente) accionesAhora.onNext() else accionesAhora.onAnteriorCancion()
                                        // Si por algo no cambió (falló), la portada regresa a su lugar.
                                        kotlinx.coroutines.delay(1_500)
                                        if (destino != null) {
                                            destino = null
                                            suelta.animateTo(0f, curva)
                                        }
                                    }
                                    // Sin rebote: si cruzara el centro asomaría un instante la orilla de la del otro lado.
                                    else -> suelta.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 500f))
                                }
                            }
                        }
                        else -> if (!enVivoAhora) {
                            // Mantener: 2× mientras sigas presionando; hacia abajo sin soltar = se queda fijo.
                            vibrar.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            accionesAhora.onDobleVelocidad(dev.moros.onix.playback.DOBLE_MANTENIDO)
                            var fijo = false
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                if (!fijo && c.position.y - inicio.y > 48.dp.toPx()) {
                                    fijo = true
                                    vibrar.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    accionesAhora.onDobleVelocidad(dev.moros.onix.playback.DOBLE_FIJO)
                                }
                                c.consume()
                            }
                            if (!fijo) accionesAhora.onDobleVelocidad(dev.moros.onix.playback.DOBLE_NO)
                        }
                    }
                }
            }
        val contenido: @Composable () -> Unit = { Box(Modifier.fillMaxSize()) {
            // Primero se va una vista y luego entra la otra: nunca se enciman. Al cambiar de canción,
            // la portada nueva entra con un desvanecido y un leve acercamiento.
            AnimatedContent(
                targetState = Pair(showLyrics, song),
                contentKey = { (letra, s) -> if (letra) "letra" else "p-${s?.id}" },
                transitionSpec = {
                    // Si llegó deslizando, la portada ya está en su lugar: sin desvanecido.
                    if (destino != null && !initialState.first && !targetState.first) {
                        androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                    } else (fadeIn(tween(260, delayMillis = 90)) + androidx.compose.animation.scaleIn(tween(320, delayMillis = 90), initialScale = 0.94f)) togetherWith
                        fadeOut(tween(150))
                },
                label = "portada-letra",
            ) { (lyrics, s) ->
                val portada = rememberArtwork(s?.uri, lado)
                when {
                    // Letra (v2): sincronizada de LRCLIB o de YouTube Music. Tocar una línea salta a ese momento.
                    lyrics -> LetraVista(
                        s,
                        onIrA = { ms -> if (state.durationMs > 0) actions.onSeek((ms.toFloat() / state.durationMs).coerceIn(0f, 1f)) },
                    )

                    portada != null -> Image(
                        bitmap = portada,
                        contentDescription = "Portada",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(if (conMarco) o.coverRadius else 8.dp)),
                    )

                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.DarkMode, null, tint = p.textSecondary, modifier = Modifier.size(28.dp))
                    }
                }
            }
            // El video, encima de la portada (la portada sigue debajo: al volver a "Canción" ya está ahí).
            androidx.compose.animation.AnimatedVisibility(
                visible = enVideo && !showLyrics,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(200)),
            ) {
                vistaVideo(Modifier.fillMaxSize().clip(RoundedCornerShape(if (conMarco) o.coverRadius else 8.dp)))
            }
            // Cuánto se va a saltar (en el lado que tocaste) y el 2× (arriba, al centro).
            AvisoPortada(
                visible = salto != 0,
                texto = if (salto >= 0) "+$salto s" else "−${-salto} s",
                modifier = Modifier.align(if (salto < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 16.dp),
            )
            AvisoPortada(
                visible = dobleVelocidad != dev.moros.onix.playback.DOBLE_NO,
                texto = if (dobleVelocidad == dev.moros.onix.playback.DOBLE_FIJO) "2× · toca para quitar" else "2×",
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
            )
        } }
        // Las dos vecinas se dibujan siempre a los lados, y cuál se ve se decide AL DIBUJAR con el desplazamiento
        // (antes se elegía en la composición, un cuadro tarde, y asomaba la del otro lado como un destello).
        // Se cargan desde antes, para que al jalar ya estén listas.
        val artSiguiente = rememberArtwork(siguienteCancion?.uri, lado)
        val artAnterior = rememberArtwork(anteriorCancion?.uri, lado)
        val separacion = with(androidx.compose.ui.platform.LocalDensity.current) { (lado + 24.dp).toPx() }
        val marcoDe: @Composable (Modifier, @Composable () -> Unit) -> Unit = { m, c ->
            if (conMarco) CoverFrameBox(frame = frame, modifier = m) { c() } else Box(m) { c() }
        }
        val vecinaEn: @Composable (androidx.compose.ui.graphics.ImageBitmap?, Boolean) -> Unit = { arte, esSiguiente ->
            marcoDe(
                Modifier.fillMaxSize().graphicsLayer {
                    val d = desplazamiento()
                    val visible = if (esSiguiente) d < -0.5f else d > 0.5f
                    alpha = if (visible) 1f else 0f
                    translationX = d + if (esSiguiente) separacion else -separacion
                },
            ) {
                if (arte != null) {
                    Image(
                        bitmap = arte,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(if (conMarco) o.coverRadius else 8.dp)),
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.DarkMode, null, tint = p.textSecondary, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
        Box(gestos) {
            if (siguienteCancion != null) vecinaEn(artSiguiente, true)
            if (anteriorCancion != null) vecinaEn(artAnterior, false)
            marcoDe(Modifier.fillMaxSize().graphicsLayer { translationX = desplazamiento() }) { contenido() }
        }
    }

    // Corazón (tuya) · ⬇/progreso (de internet) · ✓ (ya bajada): se cambian con desvanecido, no de golpe.
    val modoBoton = when {
        !remota -> 0
        descargada && avanceDescarga == null -> 2
        else -> 1
    }
    val corazonODescarga: @Composable () -> Unit = {
        AnimatedContent(
            targetState = modoBoton,
            transitionSpec = {
                (fadeIn(tween(220)) + androidx.compose.animation.scaleIn(tween(240), initialScale = 0.7f)) togetherWith fadeOut(tween(120))
            },
            label = "corazon-descarga",
        ) { modo ->
            when {
                enVivo -> Box(Modifier.size(48.dp))
                modo == 2 -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.DownloadDone, "Ya está descargada", tint = p.textSecondary, modifier = Modifier.size(22.dp))
                }
                modo == 1 -> BotonDescarga(avanceDescarga, onDescargar, onDetenerDescarga, tam = 48, conFondo = false)
                else -> Corazon(liked, actions.onToggleFavorite)
            }
        }
    }

    val textoArtista = when {
        song == null -> "Elige una canción en tu biblioteca"
        state.esperaRed && state.reintentoPendiente -> listOf(song.artist, "Esperando conexión").filter { it.isNotBlank() }.joinToString(" · ")
        state.esperaRed -> listOf(song.artist, "En pausa · Toca reproducir para reintentar").filter { it.isNotBlank() }.joinToString(" · ")
        remota && !descargada -> listOf(song.artist, "sin descargar").filter { it.isNotBlank() }.joinToString(" · ")
        else -> song.artist
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(p.background)
            .pointerInput(Unit) { detectTapGestures { } }, // no deja pasar toques a la biblioteca
    ) {
        if (o.source.reproductor.fondo) FondoDePortada(song)
        val conFondo = o.source.reproductor.fondo
        LineasSegunFondo(conFondo) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = o.space(3)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Barra superior: minimizar, etiqueta centrada, menú
            Row(
                Modifier.fillMaxWidth().padding(top = o.space(1)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlSlot(onClick = onClose) {
                    Icon(Icons.Filled.KeyboardArrowDown, "Minimizar", tint = p.textSecondary)
                }
                // "SONANDO DESDE" + de dónde (playlist, mix, artista, Explorar…). Alto fijo: la portada no brinca
                // cuando cambia de una línea a dos.
                Column(
                    Modifier.weight(1f).height(40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    OnixText(
                        if (sonandoDesde != null) "SONANDO DESDE" else "SONANDO",
                        size = o.text(11),
                        color = p.textSecondary,
                        modifier = Modifier.fillMaxWidth(),
                        letterSpacing = 3.sp,
                        title = true,
                    )
                    if (sonandoDesde != null) {
                        Spacer(Modifier.height(2.dp))
                        OnixText(
                            sonandoDesde,
                            size = o.text(13),
                            color = p.textPrimary,
                            weight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        )
                    }
                }
                ControlSlot(onClick = onOpenMenu) {
                    Icon(Icons.Filled.MoreVert, "Menú", tint = p.textSecondary)
                }
            }
            // "Canción | Video", fijo debajo de SONANDO (no brinca nada cuando aparece el video). Sin videoclip,
            // "Video" queda tenue y no se puede tocar. En radios no va.
            if (!enVivo) {
                Spacer(Modifier.height(o.space(1)))
                PildoraVideo(
                    enVideo = enVideo,
                    disponible = videoclip != null,
                    onElegir = { ver ->
                        if (ver) showLyrics = false
                        if (ver != enVideo) onVideo(ver)
                    },
                )
            }

            if (inmersivo) {
                // ── Inmersivo: portada grande sin marco, datos a la izquierda ──
                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = o.space(2)),
                    contentAlignment = Alignment.Center,
                ) {
                    // Mismo marco y tamaño que eligas (Grande = a todo lo ancho), igual que en el clásico.
                    // Con la letra abierta, la letra usa TODO este espacio (sin marco ni tamaño de portada).
                    if (showLyrics) LetraEnGrande(song, state.isPlaying, state.durationMs, actions.onSeek) { showLyrics = false }
                    else portadaConGestos(minOf(maxWidth * o.source.shape.coverSize.ancho, maxHeight), true)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        OnixText(song?.title ?: "Nada sonando", size = o.text(22), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        OnixText(textoArtista, size = o.text(15), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().alArtista(song, onArtista))
                    }
                    // Playlist, compartir y corazón: mismo tamaño y mismo gris, como un solo grupo.
                    onAgregarAPlaylist?.let { agregar ->
                        ControlSlot(onClick = agregar) {
                            Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, "Agregar a playlist", tint = p.textSecondary)
                        }
                    }
                    onCompartir?.let { compartir ->
                        ControlSlot(onClick = compartir) {
                            Icon(Icons.Outlined.Share, "Compartir", tint = p.textSecondary, modifier = Modifier.size(22.dp))
                        }
                    }
                    corazonODescarga()
                }
                Spacer(Modifier.height(o.space(2)))
            } else {
                // ── Clásico ──
                // La portada toma el espacio que sobre, siempre cuadrada: su lado es el menor
                // entre la parte del ancho que pide el tamaño elegido, el alto libre y su máximo.
                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = o.space(2)),
                    contentAlignment = Alignment.Center,
                ) {
                    val tamano = o.source.shape.coverSize
                    if (showLyrics) LetraEnGrande(song, state.isPlaying, state.durationMs, actions.onSeek) { showLyrics = false }
                    else portadaConGestos(minOf(maxWidth * tamano.ancho, maxHeight, tamano.maximoDp.dp), true)
                }

                Ornament(Modifier.fillMaxWidth())
                Spacer(Modifier.height(o.space(2)))

                // Título y artista al centro; a la derecha los comentarios, con un hueco igual a la izquierda.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(48.dp))
                    Column(Modifier.weight(1f)) {
                        OnixText(
                            song?.title ?: "Nada sonando",
                            size = o.text(21),
                            color = p.textPrimary,
                            letterSpacing = 1.sp,
                            title = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        OnixText(textoArtista, size = o.text(15), color = p.textSecondary, modifier = Modifier.fillMaxWidth().alArtista(song, onArtista))
                    }
                    BotonComentarios(onComentarios)
                }
                Spacer(Modifier.height(o.space(3)))
            }

            if (enVivo) EnVivo() else BarraDeTiempo(state.durationMs, actions.onSeek)

            Spacer(Modifier.height(o.space(2)))

            // Controles: el rojo solo en pausa/play y en el corazón
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlSlot(onClick = actions.onToggleShuffle) {
                    Icon(
                        Icons.Filled.Shuffle,
                        "Aleatorio",
                        tint = if (state.shuffle) p.textPrimary else p.textSecondary.copy(alpha = 0.6f),
                    )
                }
                ControlSlot(onClick = actions.onPrevious) {
                    Icon(Icons.Filled.SkipPrevious, "Anterior", tint = p.textPrimary)
                }
                PlayButton(playing = state.isPlaying || state.reintentoPendiente, size = 62, onClick = actions.onTogglePlay)
                ControlSlot(onClick = actions.onNext) {
                    Icon(Icons.Filled.SkipNext, "Siguiente", tint = p.textPrimary)
                }
                if (inmersivo) {
                    ControlSlot(onClick = onOpenQueue) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, "Cola", tint = p.textSecondary)
                    }
                } else {
                    corazonODescarga()
                }
            }

            // A continuación: la siguiente canción; al tocar abre la cola completa. En el clásico, a su izquierda va
            // "agregar a playlist" y a la derecha "compartir" (en el inmersivo los dos van junto al corazón y aquí
            // quedan huecos iguales, para que el texto siga centrado).
            val siguiente = state.upNext.firstOrNull()?.song
            Row(Modifier.fillMaxWidth().padding(top = o.space(2)), verticalAlignment = Alignment.CenterVertically) {
                val agregar = onAgregarAPlaylist.takeIf { !inmersivo }
                if (agregar != null) {
                    ControlSlot(size = 48, onClick = agregar) {
                        Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, "Agregar a playlist", tint = p.textSecondary)
                    }
                } else if (inmersivo) {
                    // En el inmersivo, aquí van los comentarios (debajo del aleatorio).
                    BotonComentarios(onComentarios)
                } else {
                    Spacer(Modifier.width(48.dp))
                }
                Row(
                    Modifier
                        .weight(1f)
                        .clickableSinOnda(onOpenQueue)
                        .padding(vertical = o.space(1)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = p.textSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    OnixText(
                        if (siguiente != null) "A continuación · ${siguiente.title}" else "A continuación",
                        size = o.text(13),
                        color = p.textSecondary,
                        weight = FontWeight.Medium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                // En el inmersivo, compartir va arriba junto al título.
                if (onCompartir != null && !inmersivo) {
                    ControlSlot(size = 48, onClick = onCompartir) {
                        Icon(Icons.Outlined.Share, "Compartir", tint = p.textSecondary)
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
            }
            Spacer(Modifier.height(o.space(2)))
        }
        }
    }
}

@Composable
private fun LineasSegunFondo(conFondo: Boolean, content: @Composable () -> Unit) {
    if (conFondo) dev.moros.onix.theme.ConLineasMarcadas(content) else content()
}

/**
 * Fondo con la portada desenfocada y oscurecida (sobrio: solo un tinte de su color). Al cambiar de canción
 * el fondo pasa de uno a otro despacio. Se dibuja la portada en miniatura y estirada: eso ya la desenfoca
 * en cualquier Android; en Android 12+ además se le aplica desenfoque real.
 */
@Composable
private fun FondoDePortada(song: dev.moros.onix.data.Song?) {
    val o = Onix.current
    val p = o.palette
    val chica = rememberArtwork(song?.uri, 40.dp)
    androidx.compose.animation.Crossfade(targetState = chica, animationSpec = tween(700), label = "fondo") { img ->
        if (img != null) {
            Box(Modifier.fillMaxSize()) {
                Image(
                    img, null,
                    contentScale = ContentScale.Crop,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                    modifier = Modifier.fillMaxSize().blur(48.dp),
                )
                // Velo del color del tema para que el texto se lea y no pierda lo sobrio.
                Box(Modifier.fillMaxSize().background(p.background.copy(alpha = if (o.source.dark) 0.72f else 0.78f)))
            }
        }
    }
}

/** En una radio, en lugar de la barra de tiempo: una línea quieta y "EN VIVO" (sin rojo). */
@Composable
internal fun EnVivo() {
    val o = Onix.current
    val p = o.palette
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(2.dp).background(p.border))
        OnixText("EN VIVO", size = o.text(12), color = p.textSecondary, letterSpacing = 2.sp, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Barra de progreso y tiempos. Es lo único del reproductor que lee la posición (cada medio segundo):
 * así no se redibuja la portada, el fondo y los botones en cada tic.
 */
@Composable
internal fun BarraDeTiempo(durationMs: Long, onSeek: (Float) -> Unit) {
    val o = Onix.current
    val p = o.palette
    val posicion by dev.moros.onix.playback.LocalPosicion.current.collectAsState()
    // Mientras arrastras la barra, se muestra tu posición y no la del audio.
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val progreso = arrastre ?: if (durationMs > 0) (posicion.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        OnixProgress(
            value = progreso,
            onChange = { arrastre = it },
            onChangeFinished = {
                arrastre?.let(onSeek)
                arrastre = null
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val actualMs = arrastre?.let { (it * durationMs).toLong() } ?: posicion
            OnixText(tiempo(actualMs), size = o.text(12), color = p.textSecondary, align = TextAlign.Start)
            OnixText(tiempo(durationMs), size = o.text(12), color = p.textSecondary, align = TextAlign.End)
        }
    }
}

/**
 * La letra a todo el espacio del centro del reproductor. Arriba y abajo se desvanece (no hay "cortes" duros). Tocar
 * fuera de una línea regresa a la portada; tocar una línea salta a ese momento.
 */
@Composable
private fun LetraEnGrande(song: dev.moros.onix.data.Song?, sonando: Boolean, duracionMs: Long, onSeek: (Float) -> Unit, onCerrar: () -> Unit) {
    val mini = Onix.current.source.mini
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.End).clearAndSetSemantics {
                contentDescription = "Volver a la portada"
                role = androidx.compose.ui.semantics.Role.Button
                onClick { onCerrar(); true }
            },
        ) {
            ControlSlot(onClick = onCerrar) {
                if (song != null) Disco(song, girando = sonando && mini.girar, vueltaMs = mini.vuelta.ms, size = 36.dp)
                else Icon(Icons.Filled.Album, contentDescription = null, tint = Onix.current.palette.textPrimary)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(Unit) { detectTapGestures { onCerrar() } }
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.88f to Color.Black, 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                },
        ) {
            LetraVista(song, onIrA = { ms -> if (duracionMs > 0) onSeek((ms.toFloat() / duracionMs).coerceIn(0f, 1f)) })
        }
    }
}

/** El nombre del artista se puede tocar (abre su página) si la canción tiene artista. */
@Composable
private fun Modifier.alArtista(song: dev.moros.onix.data.Song?, onArtista: (() -> Unit)?): Modifier =
    if (song != null && song.artist.isNotBlank() && onArtista != null) this.clickableSinOnda(onArtista) else this

/** Corazón de favorito: late una vez al marcarlo. */
@Composable
internal fun Corazon(liked: Boolean, onClick: () -> Unit) {
    val p = Onix.current.palette
    val escala = remember { androidx.compose.animation.core.Animatable(1f) }
    var primera by remember { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(liked) {
        if (primera) { primera = false; return@LaunchedEffect }
        if (liked) {
            escala.animateTo(1.3f, tween(120))
            escala.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 400f))
        }
    }
    ControlSlot(onClick = onClick) {
        Icon(
            if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            "Favorito",
            tint = p.accent,
            modifier = Modifier.graphicsLayer { scaleX = escala.value; scaleY = escala.value },
        )
    }
}

/** Botón rojo de play/pausa con su contorno. */
@Composable
fun PlayButton(playing: Boolean, size: Int, onClick: () -> Unit) {
    val p = Onix.current.palette
    val interior = (size * 0.84f).dp
    Box(
        Modifier.size(size.dp).border(1.dp, p.accent, CircleShape).tocableHundido(onClick, hundir = 0.9f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(interior)
                .background(p.accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Play y pausa se transforman uno en otro (giro corto + escala), no cambian de golpe.
            AnimatedContent(
                targetState = playing,
                transitionSpec = {
                    (fadeIn(tween(160)) + androidx.compose.animation.scaleIn(tween(200), initialScale = 0.6f)) togetherWith
                        (fadeOut(tween(120)) + androidx.compose.animation.scaleOut(tween(120), targetScale = 0.6f))
                },
                label = "play",
            ) { sonando ->
                Icon(
                    if (sonando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (sonando) "Pausar" else "Reproducir",
                    tint = p.onAccent,
                    modifier = Modifier.size((size * 0.4f).dp),
                )
            }
        }
    }
}

/**
 * Texto de Foster con alto de línea fijo y sin relleno extra de la fuente,
 * para que no se encime ni salte al cambiar de tamaño o de tema.
 */
@Composable
fun OnixText(
    text: String,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    title: Boolean = false,
    align: TextAlign = TextAlign.Center,
    weight: FontWeight? = null,
    maxLines: Int = 1,
    fontOverride: FontFamily? = null,
    /** Números de ancho fijo (tiempos). En títulos y cantidades se ve mejor con números normales. */
    numerosFijos: Boolean = true,
    /** Sombra del texto (p. ej. sobre fotos claras). */
    sombra: androidx.compose.ui.graphics.Shadow? = null,
) {
    val o = Onix.current
    val peso = weight ?: if (title) FontWeight.Medium else FontWeight.Normal
    // Lo grande y grueso es un título aunque no lo diga: así la letra de títulos que eligió la persona llega a los
    // encabezados de todas las pantallas sin marcar uno por uno.
    val deTitulo = fontOverride == null && (title || (size.isSp && size.value >= TITULO_DESDE_SP && peso >= FontWeight.SemiBold))
    val familia = fontOverride ?: if (deTitulo) o.titleFont else o.bodyFont
    val tam = if (deTitulo && size.isSp) (size.value * dev.moros.onix.theme.LetraFoster.escalaDe(familia)).sp else size
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = familia,
            fontWeight = peso,
            // Números de ancho fijo: los tiempos no "bailan" al avanzar.
            fontFeatureSettings = if (numerosFijos) "tnum" else null,
            fontSize = tam,
            color = color,
            letterSpacing = letterSpacing,
            textAlign = align,
            lineHeight = 1.3.em,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
            shadow = sombra,
        ),
    )
}

/** Desde este tamaño (con SemiBold o más) un texto se dibuja con la letra de títulos. */
private const val TITULO_DESDE_SP = 20f

/** [OnixText] con partes en negritas u otro color (p. ej. las guías de los avisos de fallos). */
@Composable
fun OnixText(
    text: androidx.compose.ui.text.AnnotatedString,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    weight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    fontOverride: FontFamily? = null,
    alto: TextUnit = 1.45.em,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    val o = Onix.current
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = fontOverride ?: o.bodyFont,
            fontWeight = weight ?: FontWeight.Normal,
            fontSize = size,
            color = color,
            textAlign = align,
            lineHeight = alto,
            letterSpacing = letterSpacing,
        ),
    )
}

/** Toque sin la onda gris de Material, que se ve fuera de lugar en Foster. */
@Composable
fun Modifier.clickableSinOnda(onClick: () -> Unit): Modifier = tocableHundido(onClick, 1f)

/**
 * Toque sin la onda gris de Material, que se ve fuera de lugar en Foster. Con [hundir] < 1 el elemento
 * se encoge un poquito mientras lo presionas (botones y tarjetas) y regresa con un resorte suave.
 */
@Composable
fun Modifier.tocableHundido(onClick: () -> Unit, hundir: Float): Modifier {
    val fuente = remember { MutableInteractionSource() }
    val base = if (hundir < 1f) {
        val apretado by fuente.collectIsPressedAsState()
        val escala by androidx.compose.animation.core.animateFloatAsState(
            if (apretado) hundir else 1f,
            androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 700f),
            label = "hundir",
        )
        this.graphicsLayer { scaleX = escala; scaleY = escala }
    } else {
        this
    }
    return base.clickable(interactionSource = fuente, indication = null, onClick = onClick)
}

fun tiempo(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}


/** Burbujita tenue sobre la portada ("+20 s", "2×"): neutra, sin rojo. */
@Composable
internal fun AvisoPortada(visible: Boolean, texto: String, modifier: Modifier) {
    val o = Onix.current
    val p = o.palette
    // Recuerda el último texto para que no cambie mientras se desvanece.
    var ultimo by remember { mutableStateOf(texto) }
    if (visible) ultimo = texto
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(tween(120)) + androidx.compose.animation.scaleIn(tween(160), initialScale = 0.9f),
        exit = androidx.compose.animation.fadeOut(tween(220)),
        modifier = modifier,
    ) {
        Box(
            Modifier
                .background(p.background.copy(alpha = 0.72f), RoundedCornerShape(o.cardRadius))
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            OnixText(ultimo, size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold)
        }
    }
}

/**
 * Botón de comentarios del reproductor: un globo de diálogo con tres puntos, en el gris de los demás. Al tocarlo los
 * puntos "escriben" (se encienden uno tras otro) y abre la hojita. Sin comentarios posibles, queda el hueco.
 */
@Composable
private fun BotonComentarios(onClick: (() -> Unit)?) {
    if (onClick == null) { Spacer(Modifier.width(48.dp)); return }
    val p = Onix.current.palette
    val escribe = remember { androidx.compose.animation.core.Animatable(0f) }
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    ControlSlot(onClick = {
        alcance.launch {
            escribe.snapTo(0f)
            escribe.animateTo(1f, androidx.compose.animation.core.tween(420))
            escribe.snapTo(0f)
        }
        onClick()
    }) {
        androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
            val trazo = 1.6.dp.toPx()
            val color = p.textSecondary
            // Globo redondeado con su colita abajo a la izquierda.
            val globo = androidx.compose.ui.graphics.Path().apply {
                val izq = 2.5.dp.toPx(); val der = size.width - 2.5.dp.toPx()
                val arriba = 3.5.dp.toPx(); val abajo = size.height - 7.dp.toPx()
                val r = 5.dp.toPx()
                moveTo(izq + r, arriba)
                lineTo(der - r, arriba)
                quadraticBezierTo(der, arriba, der, arriba + r)
                lineTo(der, abajo - r)
                quadraticBezierTo(der, abajo, der - r, abajo)
                lineTo(izq + 9.dp.toPx(), abajo)
                lineTo(izq + 4.dp.toPx(), size.height - 2.5.dp.toPx())
                lineTo(izq + 4.5.dp.toPx(), abajo)
                lineTo(izq + r, abajo)
                quadraticBezierTo(izq, abajo, izq, abajo - r)
                lineTo(izq, arriba + r)
                quadraticBezierTo(izq, arriba, izq + r, arriba)
                close()
            }
            drawPath(globo, color, style = androidx.compose.ui.graphics.drawscope.Stroke(trazo, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            // Tres puntos; al tocar se encienden uno tras otro (como alguien escribiendo).
            val cy = (3.5.dp.toPx() + size.height - 7.dp.toPx()) / 2f
            for (i in 0..2) {
                val f = ((escribe.value * 3f) - i).coerceIn(0f, 1f)
                val brillo = if (escribe.value == 0f) 0f else kotlin.math.sin(f * Math.PI).toFloat()
                drawCircle(
                    color = androidx.compose.ui.graphics.lerp(color, p.textPrimary, brillo),
                    radius = 1.4.dp.toPx() + 0.6.dp.toPx() * brillo,
                    center = androidx.compose.ui.geometry.Offset(size.width / 2f + (i - 1) * 4.5.dp.toPx(), cy),
                )
            }
        }
    }
}
