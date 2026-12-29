package dev.moros.onix.ui

import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.RecorteEnLetra
import dev.moros.onix.data.Artwork
import dev.moros.onix.data.Letras
import dev.moros.onix.data.Metadatos
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.Recorte
import dev.moros.onix.data.Recortes
import dev.moros.onix.data.Song
import dev.moros.onix.playback.LocalPosicion
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ColoresDeLetra
import dev.moros.onix.theme.ConEstiloDeReproductor
import dev.moros.onix.theme.IconosDelSistema
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.coloresDeLetra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Por dónde va la letra, en cada cuadro. El reproductor dice su posición cada medio segundo; entre una y otra se calcula, porque a brincos de medio
 * segundo no se puede prender palabra por palabra.
 */
internal class RelojDeLetra(var ms: Long) {
    /** Cambia en cada cuadro: leerlo al dibujar es lo que hace que se vuelva a dibujar. */
    val cuadro = mutableLongStateOf(0L)
    private var leida = ms
    private var cuando = 0L

    fun arranca(ahora: Long) { cuando = ahora; leida = ms }
    fun lee(posicion: Long) { leida = posicion; cuando = cuadro.longValue }
    fun brinca(a: Long) { lee(a); ms = a }

    fun avanza(ahora: Long, sonando: Boolean, velocidad: Float) {
        val toca = if (sonando) leida + ((ahora - cuando).coerceIn(0, 900_000_000L) / 1e6 * velocidad).toLong() else leida
        // Una lectura que llega un poco tarde no regresa la letra.
        if (toca >= ms || ms - toca > 250) ms = toca
        cuadro.longValue = ahora
    }
}

/** Lo que cada escena necesita de la portada. [esperando] = todavía se está recortando a quien sale. */
internal class PortadaDeEscena(val de: Long?, val foto: android.graphics.Bitmap?, val encuadre: MiraDeFoto, val colores: ColoresDeLetra, val figura: Recorte?, val esperando: Boolean = false)

private const val LADO_FOTO = 800

/** [recortando] false = la figura solo si ya estaba hecha. */
internal suspend fun portadaDeEscena(context: Context, song: Song?, conFigura: Boolean, recortando: Boolean = true, alTener: (PortadaDeEscena) -> Unit) {
    val img = song?.uri?.let { Artwork.cargarLista(context, it, LADO_FOTO) }?.asAndroidBitmap()
    val foto = img?.let { withContext(Dispatchers.Default) { Recortes.cuadrada(it, LADO_FOTO) } }
    val base = withContext(Dispatchers.Default) { PortadaDeEscena(song?.id, foto, foto?.let(::encuadreDe) ?: MiraDeFoto(), coloresDe(foto, null), null) }
    if (!conFigura || foto == null) { alTener(base); return }
    kotlinx.coroutines.coroutineScope {
        val pide = async { if (recortando) Recortes.de(context, foto, Recortes.origen(song)) else Recortes.guardado(context, foto) }
        // Casi siempre ya está hecho desde que empezó la canción. Si tarda, sale primero el verso solo sobre su color.
        if (withTimeoutOrNull(700) { pide.await(); true } == null) alTener(PortadaDeEscena(base.de, foto, base.encuadre, base.colores, null, esperando = true))
        val figura = pide.await()
        alTener(if (figura == null) base else PortadaDeEscena(base.de, foto, base.encuadre, withContext(Dispatchers.Default) { coloresDe(foto, figura) }, figura))
    }
}

internal fun coloresDe(foto: android.graphics.Bitmap?, figura: Recorte?): ColoresDeLetra {
    if (foto == null) return coloresDeLetra(IntArray(0))
    val n = 32
    val px = IntArray(n * n).also { android.graphics.Bitmap.createScaledBitmap(foto, n, n, true).getPixels(it, 0, n, 0, 0, n, n) }
    val tapa = figura?.let { f ->
        val alto = (n * f.lugar.pie).toInt().coerceIn(1, n)
        val suyos = IntArray(n * alto).also { android.graphics.Bitmap.createScaledBitmap(f.mapa, n, alto, true).getPixels(it, 0, n, 0, 0, n, alto) }
        FloatArray(n * n) { i -> if (i < suyos.size) (suyos[i] ushr 24) / 255f else 1f }
    }
    return coloresDeLetra(px, tapa)
}

/**
 * La letra llenando la pantalla, encima de cualquier reproductor. Sale de su portada ([marco]) y al cerrarse regresa ahí; [entra] dice cuánto lleva
 * (0..1). Los controles se esconden solos y un toque los regresa; arrastrar es de cada escena.
 */
@Composable
internal fun LetraEnEscena(
    abierta: Boolean, estilo: EstiloLetraRepro, state: PlayerState, traduccion: Traduccion, desfase: Long, velocidad: Float, actions: PlayerActions,
    entra: Animatable<Float, AnimationVector1D>, marco: MarcoDePortada, onCerrar: () -> Unit,
) {
    if (!estilo.enEscena) return
    val context = LocalContext.current
    val song = state.song
    val posicion = LocalPosicion.current
    val abiertaAhora by rememberUpdatedState(abierta)
    val tipos by produceState<TiposDeEscena?>(null) { value = withContext(Dispatchers.Default) { TiposDeEscena(context) } }
    val version by Metadatos.version.collectAsState()
    var portada by remember { mutableStateOf<PortadaDeEscena?>(null) }
    // Desde antes de abrirla: esperar a que carguen la foto y las letras se sentía como un toque que no hizo nada.
    val recortada = estilo == EstiloLetraRepro.DETRAS && RecorteEnLetra.de(song?.id)
    LaunchedEffect(song?.id, song?.uri, version, recortada) {
        withTimeoutOrNull(800) { snapshotFlow { abiertaAhora }.first { it } }
        portadaDeEscena(context, song, recortada) { portada = it }
        // Una canción que se acaba de tocar puede empezar con el recorte del celular: el bueno toma su lugar en cuanto llega, sin esperar a otro día.
        val foto = portada?.takeIf { recortada && it.de == song?.id }?.foto ?: return@LaunchedEffect
        val origen = Recortes.origen(song) ?: return@LaunchedEffect
        if (Recortes.esProvisional(context, foto) && Recortes.mejora(context, foto, origen)) {
            portadaDeEscena(context, song, conFigura = true, recortando = false) { if (!it.esperando) portada = it }
        }
    }

    var escena by remember { mutableStateOf<EscenaDeLetra?>(null) }
    /** De qué canción es: la misma, armada otra vez, sigue en el verso que se estaba leyendo. */
    var deCual by remember { mutableStateOf<Long?>(null) }
    var raiz by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val dp = LocalDensity.current.density
    val lista = escena != null
    LaunchedEffect(abierta, lista) {
        if (abierta && !lista) return@LaunchedEffect
        marco.visto(raiz, dp)?.let { escena?.marco = it }
        marco.prestada = !cruceQuieto
        if (abierta) entra.entraLetra() else {
            if (lista) entra.saleLetra() else entra.snapTo(0f)
            marco.prestada = false
            escena = null
        }
    }
    DisposableEffect(marco) { onDispose { marco.prestada = false } }
    val seVe by remember { derivedStateOf { entra.value > 0f } }
    if (!abierta && !seVe) return

    val reloj = remember { RelojDeLetra(posicion.value) }
    val pide = remember { Channel<Unit>(Channel.CONFLATED) }
    val sonando = state.isPlaying
    val tapado = LocalTapado.current
    val ligero = ModoLigero.activo
    val escenaAhora by rememberUpdatedState(escena)
    LaunchedEffect(posicion) { posicion.collect { reloj.lee(it); pide.trySend(Unit) } }
    LaunchedEffect(sonando, tapado, velocidad, ligero) {
        if (tapado) return@LaunchedEffect
        withFrameNanos { reloj.arranca(it) }
        val paso = pasoDe(if (ligero) 10 else 30)
        while (true) {
            val corre = escenaAhora?.seMueve == true && !ligero
            // En pausa y sin nada que se mueva no se dibuja: se espera un toque o un brinco.
            if (!sonando && !corre) pide.receive()
            // Solo lo que va de un lado a otro necesita toda la velocidad de la pantalla.
            else if (!corre) delay(paso - SystemClock.uptimeMillis() % paso)
            withFrameNanos { reloj.avanza(it, sonando, velocidad) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { raiz = it }.graphicsLayer { alpha = if (cruceQuieto) entra.value else 1f }) {
        val densidad = LocalDensity.current
        val ancho = constraints.maxWidth
        val alto = constraints.maxHeight
        val arriba = WindowInsets.statusBars.getTop(densidad)
        val abajo = WindowInsets.navigationBars.getBottom(densidad)
        val letra = traduccion.letra
        LaunchedEffect(estilo, portada, letra, tipos, ancho, alto, arriba, abajo, song?.id) {
            // Al irse, la que estaba se queda hasta que termine de salir.
            if (!abierta) return@LaunchedEffect
            val p = portada ?: return@LaunchedEffect
            val t = tipos ?: return@LaunchedEffect
            // La portada todavía es de la de antes: se queda la escena que hay.
            if (p.de != song?.id) return@LaunchedEffect
            // Si la letra ya casi llega, que no salga primero vacía.
            if (letra == null) delay(500)
            val nueva = withContext(Dispatchers.Default) {
                val versos = versosVivos((letra as? Letras.Letra.Sincronizada)?.lineas.orEmpty(), state.durationMs)
                estilo.escena(DatosDeEscena(ancho, alto, densidad.density, arriba.toFloat(), abajo.toFloat(), versos, song?.title.orEmpty(), p.foto, p.figura, p.encuadre, p.colores, t, p.esperando))
                    ?.also { it.hereda(escena, deCual == song?.id); it.prepara(reloj.ms - desfase) }
            }
            deCual = song?.id
            escena = nueva
            pide.trySend(Unit)
        }
        val e = escena ?: return@BoxWithConstraints
        // La portada ya va a medio camino: arriba manda la escena.
        val aMedias by remember { derivedStateOf { entra.value > 0.5f } }
        if (aMedias) IconosDelSistema(clara = e.claraArriba)
        val conControles by remember { derivedStateOf { entra.value > LLEGAN_CONTROLES } }
        fun k() = if (cruceQuieto) 1f else entra.value
        val desfaseAhora by rememberUpdatedState(desfase)
        LaunchedEffect(e) {
            snapshotFlow { reloj.cuadro.longValue / 300_000_000L to e.mira }.distinctUntilChanged().collect { withContext(Dispatchers.Default) { e.prepara(reloj.ms - desfaseAhora) } }
        }

        var toques by remember { mutableIntStateOf(0) }
        var controles by remember { mutableStateOf(true) }
        var ajustando by remember(song?.id) { mutableStateOf(false) }
        var opciones by remember { mutableStateOf(false) }
        val conLector = remember { (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true }
        val siguen = e.controlesFijos || ajustando || opciones || !sonando || conLector
        LaunchedEffect(toques, controles, siguen) { if (controles && !siguen) { delay(3_500); controles = false } }
        val enseña = controles || siguen
        val duraAhora by rememberUpdatedState(state.durationMs)
        val seekAhora by rememberUpdatedState(actions.onSeek)
        fun brinca(a: Long) {
            val dura = duraAhora
            if (dura <= 0) return
            e.sigue()
            reloj.brinca(a.coerceIn(0, dura))
            seekAhora((a.toFloat() / dura).coerceIn(0f, 1f))
            pide.trySend(Unit)
        }

        val alDejar by rememberUpdatedState(LocalAlDejarVerso.current)
        val vibrar = LocalHapticFeedback.current
        /** Se dejó el dedo quieto en ([x], [y]). true = había un verso que compartir. */
        fun deja(x: Float, y: Float): Boolean {
            val abre = alDejar ?: return false
            val v = e.losVersos.getOrNull(e.versoAhi(x, y) ?: e.enCual(reloj.ms - desfaseAhora))?.takeUnless { it.esMusica } ?: return false
            vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
            abre(v.ms)
            return true
        }

        val actual by remember(e) { derivedStateOf { reloj.cuadro.longValue; e.versoEn(reloj.ms - desfaseAhora) } }
        Box(
            Modifier.fillMaxSize().semantics { actual?.takeUnless { it.esMusica }?.let { contentDescription = it.texto } }.pointerInput(e) {
                awaitEachGesture {
                    val dedo = awaitFirstDown()
                    // De camino no se toca: lo de abajo todavía no es de nadie.
                    val quieta = entra.value >= 1f && abiertaAhora
                    if (quieta) e.apoya(dedo.position.x, dedo.position.y)
                    val vuelo = VelocityTracker().apply { addPosition(dedo.uptimeMillis, dedo.position) }
                    var movio = false
                    var ultimo = dedo.uptimeMillis
                    var dejado = !quieta
                    while (true) {
                        // Mientras no se mueva puede ser que lo deje presionado; después ya es arrastrar.
                        val falta = dedo.uptimeMillis + viewConfiguration.longPressTimeoutMillis - ultimo
                        val ev = if (movio || dejado) awaitPointerEvent() else if (falta <= 0) null else withTimeoutOrNull(falta) { awaitPointerEvent() }
                        if (ev == null) {
                            dejado = true
                            if (!deja(dedo.position.x, dedo.position.y)) continue
                            e.cancela()
                            pide.trySend(Unit)
                            // Lo que siga de este dedo ya no es para la letra: soltarlo no debe brincar la canción.
                            do { val m = awaitPointerEvent(); m.changes.forEach { it.consume() } } while (m.changes.any { it.pressed })
                            break
                        }
                        ultimo = ev.changes.firstOrNull()?.uptimeMillis ?: ultimo
                        val c = ev.changes.firstOrNull { it.id == dedo.id }
                        if (!quieta) { ev.changes.forEach { it.consume() }; if (c == null || !c.pressed) break; continue }
                        // Con dos dedos es el pellizco que cierra el reproductor.
                        if (c == null || c.isConsumed || ev.changes.size > 1) { e.cancela(); pide.trySend(Unit); break }
                        val d = c.position - dedo.position
                        vuelo.addPosition(c.uptimeMillis, c.position)
                        if (!movio && d.getDistance() > viewConfiguration.touchSlop) movio = true
                        if (!c.pressed) {
                            if (movio) e.suelta(d.y, vuelo.calculateVelocity().y)
                            else e.toca(c.position.x, c.position.y, reloj.ms - desfaseAhora).let { a -> if (a != null) brinca(a + desfaseAhora) else { controles = !controles; toques++ } }
                            pide.trySend(Unit)
                            break
                        }
                        if (movio) { e.arrastra(c.position.x, c.position.y, d.y); c.consume(); pide.trySend(Unit) }
                    }
                }
            },
        ) {
            Crossfade(e, animationSpec = tween(if (ligero) 0 else 320), label = "deEscena") { cual ->
                val antes = remember(cual) { longArrayOf(0L) }
                Box(Modifier.fillMaxSize().drawBehind {
                    val ahora = reloj.cuadro.longValue
                    val dt = if (ligero) 1f else if (antes[0] == 0L) 0f else ((ahora - antes[0]) / 1e9f).coerceIn(0f, 0.1f)
                    antes[0] = ahora
                    drawIntoCanvas { cual.pinta(it.nativeCanvas, reloj.ms - desfaseAhora, dt, k()) }
                })
            }
        }

        val ve by animateFloatAsState(if (enseña) 1f else 0f, tween(320, easing = ASENTAR), label = "controles")
        if (conControles) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = lleganControles(k()) }) {
                AlPieDeLaLetra(
                    with(densidad) { abajo.toDp() } + if (!enseña) 24.dp else if (e.conRayitas) 176.dp else 136.dp, traduce = actual?.debajo.orEmpty().takeUnless { e.traeTexto }.orEmpty(),
                    leyendo = e.mira != null, onSeguir = { e.sigue(); pide.trySend(Unit) },
                )
                if (ve > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = ve }) {
                    ArribaDeEscena(
                        song, ajustando, onListo = { ajustando = false; toques++ }, onOpciones = { opciones = true }, onCerrar,
                        Modifier.align(Alignment.TopCenter).padding(top = with(densidad) { arriba.toDp() }),
                    )
                    AbajoDeEscena(
                        song?.title.orEmpty(), song?.artist.orEmpty(), sonando || state.reintentoPendiente, state.durationMs, actions, Color(e.tinta), Color(e.pie),
                        onSeek = { f -> toques++; brinca((f * state.durationMs).toLong()) }, onToque = { toques++ },
                        abajo = with(densidad) { abajo.toDp() }, modifier = Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = (1f - ve) * 16.dp.toPx() },
                        rayitas = if (!e.conRayitas) null else { { Rayitas(e.losVersos.size, { reloj.cuadro.longValue; e.enCual(reloj.ms - desfaseAhora) }, Color(e.tinta), { e.lee(it); toques++; pide.trySend(Unit) }) } },
                    )
                }
            }
        }
        if (opciones) OpcionesDeLetra(song, letra is Letras.Letra.Sincronizada, traduccion, onSincronia = { opciones = false; ajustando = true }) { opciones = false; toques++ }
    }
}

/** El verso que se está viendo: el que se lee por su cuenta o el que suena. */
private fun EscenaDeLetra.enCual(ms: Long): Int = mira ?: losVersos.cual(ms)
private fun EscenaDeLetra.versoEn(ms: Long): VersoVivo? = losVersos.getOrNull(enCual(ms))

/** Lo que va justo arriba de los controles: regresar a la canción, y la traducción del verso como subtítulo (las escenas son de puras letras grandes y no le dejan lugar). */
@Composable
private fun BoxScope.AlPieDeLaLetra(abajo: Dp, traduce: String, leyendo: Boolean, onSeguir: () -> Unit) {
    val sube by animateDpAsState(abajo, tween(320, easing = ASENTAR), label = "alPie")
    Column(
        Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, -sube.roundToPx()) }.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnimatedVisibility(leyendo, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) { BotonSeguir(onSeguir) }
        if (traduce.isNotBlank()) Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.56f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            OnixText(traduce, size = Onix.current.text(16), color = Color.White, weight = FontWeight.SemiBold, maxLines = 3, numerosFijos = false)
        }
    }
}

/** Arriba van sobre cualquier color: cada botón trae su propio velo oscuro y no la tinta de la escena. */
@Composable
private fun ArribaDeEscena(song: Song?, ajustando: Boolean, onListo: () -> Unit, onOpciones: () -> Unit, onCerrar: () -> Unit, modifier: Modifier) {
    ConEstiloDeReproductor(siempreOscuro = true) {
        Row(modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ajustando && song != null) {
                Row(Modifier.weight(1f).height(48.dp).clip(CircleShape).background(VELO).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AjusteDeSincronia(song, onListo)
                }
            } else {
                Spacer(Modifier.weight(1f))
                CirculoDeEscena(IconosRepro.menu, "Opciones de la letra", onOpciones)
            }
            Spacer(Modifier.width(8.dp))
            CirculoDeEscena(IconosRepro.quitar, "Cerrar la letra", onCerrar)
        }
    }
}

@Composable
private fun CirculoDeEscena(icono: ImageVector, que: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(VELO).tocableHundido(onClick, 0.92f), contentAlignment = Alignment.Center) {
        Icon(icono, que, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

/** Cambiar de letra viéndola, y acomodar los tiempos si van corridos. */
@Composable
private fun OpcionesDeLetra(song: Song?, conTiempos: Boolean, traduccion: Traduccion, onSincronia: () -> Unit, onCerrar: () -> Unit) {
    OnixSheet(onCerrar) {
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Sec("Letra")
            ElegirLetra(song, deDentro = false)
            Spacer(Modifier.height(16.dp))
            if (song != null) RecortadaOCompleta(song)
            if (conTiempos && song != null) {
                val va = LetraReproductor.ajustes[song.id] ?: 0L
                Renglon(IconosRepro.velocidad, "Sincronía", "Si la letra va adelantada o atrasada", valor = if (va == 0L) "" else "%+.1f s".format(va / 1000f), onClick = onSincronia)
            }
            if (traduccion.boton != null) {
                Separador()
                Renglon(IconosRepro.comentarios, "Traducir o actualizar", "La traducción sale debajo de cada verso", onClick = { onCerrar(); traduccion.alternar() })
            }
        }
    }
}

private val VELO = Color.Black.copy(alpha = 0.42f)

/** Qué suena, los tres botones y la barra, sobre el color del pie de la escena. */
@Composable
internal fun AbajoDeEscena(
    titulo: String, artista: String, sonando: Boolean, duraMs: Long, actions: PlayerActions, tinta: Color, pie: Color, onSeek: (Float) -> Unit, onToque: () -> Unit,
    abajo: Dp, modifier: Modifier = Modifier, rayitas: (@Composable () -> Unit)? = null,
) {
    val o = Onix.current
    Column(
        modifier.fillMaxWidth().background(Brush.verticalGradient(0f to pie.copy(alpha = 0f), 0.64f to pie, 1f to pie))
            .padding(top = 48.dp, bottom = abajo + 8.dp).padding(horizontal = 16.dp),
    ) {
        rayitas?.invoke()
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                OnixText(titulo, size = o.text(16), color = tinta, weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 1, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                OnixText(artista, size = o.text(14), color = tinta.copy(alpha = 0.78f), align = TextAlign.Start, maxLines = 1, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            BotonDeEscena(IconosRepro.anterior, "Anterior", 24, tinta) { onToque(); actions.onPrevious() }
            BotonDeEscena(if (sonando) IconosRepro.pausa else IconosRepro.play, if (sonando) "Pausar" else "Reproducir", 32, tinta) { onToque(); actions.onTogglePlay() }
            BotonDeEscena(IconosRepro.siguiente, "Siguiente", 24, tinta) { onToque(); actions.onNext() }
        }
        BarraRepro(duraMs, onSeek, normal = 4, arrastrando = 8, tiempos = false, tinta = tinta)
    }
}

@Composable
private fun BotonDeEscena(icono: ImageVector, que: String, dibujo: Int, tinta: Color, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).tocableHundido(onClick, 0.88f), contentAlignment = Alignment.Center) { Icon(icono, que, tint = tinta, modifier = Modifier.size(dibujo.dp)) }
}
