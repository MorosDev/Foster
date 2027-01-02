package dev.moros.onix.juego

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.hayInternet
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.SOBRE_VINO
import dev.moros.onix.theme.TintasDeInicio
import dev.moros.onix.theme.VINO_DE_FOSTER
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.lerp
import dev.moros.onix.theme.tintasDeInicio
import dev.moros.onix.ui.ConVelo
import dev.moros.onix.ui.IconosRepro
import dev.moros.onix.ui.ImagenSuave
import dev.moros.onix.ui.MusicaDeLaApp
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.aPasos
import dev.moros.onix.ui.colorVivo
import dev.moros.onix.ui.formaPortada
import dev.moros.onix.ui.tituloDeCartel
import dev.moros.onix.ui.tocableHundido
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SUAVE = CubicBezierEasing(0.2f, 0f, 0f, 1f)
/** Ya que se sabe cuál era, suena un buen rato mientras se ve. */
private const val AL_SABERLA = 30_000L

/** Los colores del juego: el vino de Foster hasta que se destapa una portada, y de ahí los de ella. En Disco, los del tema. */
@Composable
private fun rememberTintas(portada: ImageBitmap?): TintasDeInicio {
    val e = Onix.inicio
    if (DisenoElegido.diseno == Diseno.DISCO) return remember(e) { TintasDeInicio(e.fondo, e.fondo, e.fondo, e.tarjeta, e.linea, e.tenue) }
    val color by produceState<Color?>(null, portada) { value = portada?.let { withContext(Dispatchers.Default) { colorVivo(it) } } }
    val meta = remember(color, e.oscuro) { tintasDeInicio(color, e.oscuro, viva = color != null) }
    var de by remember { mutableStateOf(meta) }
    val va = remember { Animatable(1f) }
    var a by remember { mutableStateOf(meta) }
    LaunchedEffect(meta) {
        if (meta == a) return@LaunchedEffect
        de = lerp(de, a, va.value)
        a = meta
        va.snapTo(0f)
        va.animateTo(1f, tween(600, easing = SUAVE))
    }
    return lerp(de, a, va.value)
}

/**
 * «Adivina la canción» a pantalla completa. [modo] dice de dónde salen las canciones ([Juego.HOY], [Juego.TUYA]…) y con [onModo] se cambia sin salir. Mientras está abierta,
 * la música de la app se queda en pausa y al salir sigue donde iba.
 */
@Composable
internal fun JuegoScreen(modo: String, porId: Map<Long, Song>, musica: MusicaDeLaApp, onModo: (String) -> Unit, onOir: (List<Song>, Int) -> Unit, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val sonido = remember { SonidoDelJuego(context.applicationContext) }
    // Se lleva las canciones a la app: la que estaba en pausa ya no tiene por qué regresar.
    val seLleva = remember { booleanArrayOf(false) }
    DisposableEffect(Unit) {
        val sonaba = musica.pausar()
        onDispose { sonido.quita(); if (sonaba && !seLleva[0]) musica.seguir() }
    }
    val vida = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(vida) {
        val mira = LifecycleEventObserver { _, que -> if (que == Lifecycle.Event.ON_STOP) sonido.calla() }
        vida.addObserver(mira)
        onDispose { vida.removeObserver(mira) }
    }
    var partida by remember(modo) { mutableStateOf(if (modo == Juego.HOY) Juego.deHoy else Juego.abierta?.takeIf { it.modo == modo }) }
    var intento by remember { mutableIntStateOf(0) }
    var noSePudo by remember(modo) { mutableStateOf(false) }
    var alFinal by rememberSaveable(modo) { mutableStateOf(partida?.acabo == true) }
    LaunchedEffect(modo, intento) {
        if (partida != null) return@LaunchedEffect
        noSePudo = false
        partida = if (modo == Juego.HOY) { Juego.pedirHoy(context, porId); Juego.deHoy } else Juego.arma(context, modo, porId)
        if (modo != Juego.HOY) Juego.abierta = partida
        alFinal = partida?.acabo == true
        noSePudo = partida == null
    }
    fun pon(p: Partida) {
        val antes = partida ?: return
        partida = p
        if (modo != Juego.HOY) Juego.abierta = p
        Juego.anotar(context, antes, p)
    }
    fun otras() {
        sonido.calla()
        Juego.abierta = null
        if (modo == Juego.HOY) onModo(Juego.TUYA) else { partida = null; alFinal = false; intento++ }
    }
    fun cierra() { if (partida?.acabo == true) Juego.abierta = null; onCerrar() }
    BackHandler { cierra() }

    val entra = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entra.animateTo(1f, tween(280, easing = SUAVE)) }
    // En Disco no hay hoja de color debajo: las tarjetas son las del tema, no un velo.
    val envuelve: @Composable (@Composable () -> Unit) -> Unit = { if (DisenoElegido.diseno == Diseno.DISCO) it() else ConVelo(it) }
    envuelve {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = entra.value; translationY = (1f - entra.value) * 32.dp.toPx() }) {
            val p = partida
            when {
                p == null -> Preparando(noSePudo, modo, onOtraVez = { intento++ }, onCerrar = { cierra() })
                alFinal -> Final(p, porId, onOtras = { otras() }, onOir = { l, i -> seLleva[0] = true; onOir(l, i); cierra() }, onCerrar = { cierra() })
                else -> Jugando(p, porId, sonido, { pon(it) }, onFinal = { sonido.calla(); alFinal = true }, onCerrar = { cierra() })
            }
        }
    }
}

@Composable
private fun Cerrar(fondo: Color, onCerrar: () -> Unit) {
    Box(Modifier.size(48.dp).tocableHundido(onCerrar, 0.9f).background(fondo, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Close, "Salir del juego", tint = Onix.inicio.texto, modifier = Modifier.size(24.dp))
    }
}

private fun Modifier.fondoDelJuego(t: TintasDeInicio) = drawBehind { drawRect(Brush.verticalGradient(listOf(t.cabeza, t.hoja, t.hojaAbajo))) }

// ── Mientras se arma ──

@Composable
private fun Preparando(noSePudo: Boolean, modo: String, onOtraVez: () -> Unit, onCerrar: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val t = rememberTintas(null)
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().fondoDelJuego(t).systemBarsPadding().padding(16.dp)) {
        Cerrar(t.boton, onCerrar)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            val barras = remember { Barras() }
            LaunchedEffect(noSePudo) {
                if (noSePudo) { aPasos(sigue = { barras.baja() }) {}; return@LaunchedEffect }
                var ms = 0L
                aPasos { ns -> ms += ns / 1_000_000; barras.suena(ms) { 0.35f + 0.3f * kotlin.math.sin(it / 260f) } }
            }
            FundaTapada(formaPortada(24.dp), Modifier.size(168.dp), barras)
            Spacer(Modifier.height(32.dp))
            val (titulo, texto) = when {
                !noSePudo -> "Escogiendo canciones" to "Cinco, y no te digo cuáles."
                modo == Juego.TUYA && !hayInternet(context) -> "No hay internet" to "En el celular no hay suficientes canciones para jugar. Con doce ya se puede."
                modo == Juego.HOY || modo == Juego.TUYA -> "Te falta música" to "Con doce canciones o más en tu biblioteca ya se puede jugar."
                !hayInternet(context) -> "No hay internet" to "Para estas hace falta. Con tu música sí se puede jugar sin conexión."
                modo.startsWith(Juego.ARTISTA) -> "No alcanzan" to "No encontré suficientes canciones para hacer las opciones. Prueba con otro artista."
                else -> "No se pudieron traer" to "No llegaron las canciones. Inténtalo otra vez en un momento."
            }
            OnixText(titulo, size = o.text(24), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, maxLines = 2, numerosFijos = false)
            Spacer(Modifier.height(8.dp))
            OnixText(texto, size = o.text(15), color = e.tenue, maxLines = 4, numerosFijos = false, modifier = Modifier.widthIn(max = 320.dp))
            if (noSePudo) {
                Spacer(Modifier.height(24.dp))
                BotonDelJuego("Intentar otra vez", t.boton, e.texto, Modifier.widthIn(max = 320.dp), onOtraVez)
            }
        }
    }
}

// ── La partida ──

@Composable
private fun Jugando(p: Partida, porId: Map<Long, Song>, sonido: SonidoDelJuego, onPartida: (Partida) -> Unit, onFinal: () -> Unit, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val vibra = LocalHapticFeedback.current
    val pregunta = p.actual
    val ronda = p.ronda
    val song = remember(pregunta.cancion.clave) { Juego.cancion(pregunta.cancion, porId) }
    val ahora by rememberUpdatedState(p)
    var lista by remember(pregunta.cancion.clave) { mutableStateOf(false) }
    /** Ni esta ni las de reserva se pueden oír. */
    var sinOir by remember(pregunta.cancion.clave) { mutableStateOf(false) }
    var otraVez by remember { mutableIntStateOf(0) }
    /** La primera espera a que se toque; las demás suenan solas, que para eso se pidió la que sigue. */
    var suenaSola by remember { mutableStateOf(false) }
    var dura by remember { mutableLongStateOf(0L) }
    val reloj = remember(pregunta.cancion.clave) { mutableLongStateOf(0L) }
    val barras = remember { Barras() }

    fun suena(ms: Long) { dura = ms; reloj.longValue = 0; sonido.suena(ms) }
    fun cambia() {
        val conRed = hayInternet(context)
        val otra = ahora.cambiada { conRed || it.cancion.ytId == null }
        if (ahora.ronda.fin) return
        if (otra == null) sinOir = true else { suenaSola = suenaSola || sonido.sonando; onPartida(otra) }
    }
    LaunchedEffect(pregunta.cancion.clave, otraVez) {
        sonido.calla()
        sinOir = false
        val desde = Juego.prepara(context, pregunta.cancion, porId)
        if (desde == null || song == null) { cambia(); return@LaunchedEffect }
        sonido.pon(song, desde)
        lista = true
        if (suenaSola && !ahora.ronda.fin) suena(TRAMOS[ahora.ronda.nivel])
    }
    LaunchedEffect(sonido.fallo) { if (sonido.fallo) { lista = false; cambia() } }
    LaunchedEffect(p.va) { p.preguntas.getOrNull(p.va + 1)?.let { Juego.prepara(context, it.cancion, porId) } }
    LaunchedEffect(sonido.sonando, dura) {
        if (!sonido.sonando) { aPasos(sigue = { barras.baja() }) {}; return@LaunchedEffect }
        aPasos {
            val va = sonido.va()
            reloj.longValue = va.coerceAtMost(dura)
            barras.suena(va, sonido::fuerza)
            if (va >= dura || sonido.seAcabo()) sonido.calla()
        }
    }
    fun sigue(r: Ronda) {
        if (r == ronda) return
        onPartida(p.con(r))
        if (r.fin) {
            if (r.puntos > 0) vibra.performHapticFeedback(HapticFeedbackType.LongPress)
            suena(AL_SABERLA)
        } else {
            vibra.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            suena(TRAMOS[r.nivel])
        }
    }

    val portada = rememberArtwork(song?.uri, 336.dp)
    val t = rememberTintas(portada.takeIf { ronda.fin })
    val e = Onix.inicio
    BoxWithConstraints(Modifier.fillMaxSize().fondoDelJuego(t).systemBarsPadding()) {
        val acostado = maxWidth > maxHeight
        val letra = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val ancho = maxWidth
        val alto = maxHeight
        val abajo: @Composable (Modifier) -> Unit = { m ->
            // Las dos miden lo mismo: al saber cuál era, la portada no brinca.
            Box(m, contentAlignment = Alignment.Center) {
                Column(Modifier.fillMaxWidth().alpha(if (ronda.fin || sinOir) 0f else 1f).then(if (ronda.fin || sinOir) Modifier.clearAndSetSemantics {} else Modifier), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val quieta = ronda.fin || sinOir
                    Oir(ronda, sonido, lista, { reloj.longValue }, t) { if (!quieta) { if (sonido.sonando) sonido.calla() else if (lista) suena(TRAMOS[ronda.nivel]) } }
                    Opciones(pregunta, ronda, t) { if (!quieta && lista) sigue(ronda.contesta(it, pregunta.buena)) }
                    val mas = TRAMOS.getOrNull(ronda.nivel + 1)?.let { (it - TRAMOS[ronda.nivel]) / 1000 }
                    BotonDelJuego(if (mas != null) "Otros $mas segundos" else "No me sale", t.boton, e.texto) { if (!quieta && lista) sigue(ronda.pideMas()) }
                }
                if (ronda.fin) EsEsta(pregunta.cancion, ronda, ultima = p.rondas.size == p.preguntas.size) {
                    suenaSola = true
                    if (p.acabo) onFinal() else { sonido.calla(); onPartida(p.siguiente()) }
                } else if (sinOir) NoSeOye { otraVez++ }
            }
        }
        if (acostado) Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(0.8f).fillMaxHeight()) {
                Arriba(p, t, onCerrar)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) { Funda(portada, ronda.fin, barras, minOf(maxWidth, maxHeight)) }
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) { abajo(Modifier.fillMaxWidth()) }
        } else Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = alto).padding(16.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Arriba(p, t, onCerrar)
            val lado = minOf(ancho - 64.dp, alto - (ALTO_DE_ABAJO + CRECE * (letra - 1f) + 144.dp), 336.dp).coerceAtLeast(136.dp)
            Box(Modifier.padding(vertical = 16.dp)) { Funda(portada, ronda.fin, barras, lado) }
            abajo(Modifier.widthIn(max = 480.dp).fillMaxWidth())
        }
    }
}

/** Lo que mide lo de abajo de la portada, y lo que crece si la letra del celular va al doble. */
private val ALTO_DE_ABAJO = 336.dp
private val CRECE = 96.dp

/** Cerrar, una raya por canción (llena hasta donde dio puntos) y los que llevas. */
@Composable
private fun Arriba(p: Partida, t: TintasDeInicio, onCerrar: () -> Unit) {
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Cerrar(t.boton, onCerrar)
        Row(Modifier.weight(1f).semantics { contentDescription = "Canción ${p.va + 1} de ${p.preguntas.size}" }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            p.preguntas.indices.forEach { i ->
                val lleno by animateFloatAsState((p.rondas.getOrNull(i)?.puntos ?: 0) / TRAMOS.size.toFloat(), tween(500, easing = SUAVE), label = "raya")
                Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).drawBehind {
                    drawRect(e.texto.copy(alpha = if (i == p.va) 0.44f else 0.18f))
                    drawRoundRect(e.texto, size = Size(size.width * lleno, size.height), cornerRadius = CornerRadius(size.height / 2))
                })
            }
        }
        OnixText("${p.puntos}", size = Onix.current.text(20), color = e.texto, weight = FontWeight.Bold, align = TextAlign.End, modifier = Modifier.widthIn(min = 32.dp).semantics { contentDescription = "${p.puntos} puntos" })
    }
}

/** La portada tapada. Al saber cuál era, se voltea. */
@Composable
private fun Funda(portada: ImageBitmap?, destapada: Boolean, barras: Barras, lado: Dp) {
    // Sin portada no hay qué voltear: se queda la funda.
    val voltea by animateFloatAsState(if (destapada && portada != null) 180f else 0f, tween(620, easing = SUAVE), label = "voltea")
    // Al voltearse de regreso se ve la que ya pasó: la que sigue sería la respuesta.
    var vista by remember { mutableStateOf(portada.takeIf { destapada }) }
    SideEffect { if (destapada && portada != null) vista = portada }
    val forma = formaPortada(24.dp)
    Box(
        Modifier.size(lado).graphicsLayer { rotationY = if (voltea > 90f) voltea - 180f else voltea; cameraDistance = 16f * density }
            .semantics { contentDescription = if (destapada) "Portada" else "Portada tapada" },
    ) {
        if (voltea > 90f) Box(Modifier.fillMaxSize().clip(forma).background(Onix.inicio.linea)) { ImagenSuave(vista, Modifier.fillMaxSize()) }
        else FundaTapada(forma, Modifier.fillMaxSize(), barras)
    }
}

/** El botón de oír y cuánto se alcanza a oír. */
@Composable
private fun Oir(r: Ronda, sonido: SonidoDelJuego, lista: Boolean, va: () -> Long, t: TintasDeInicio, onOir: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(72.dp).tocableHundido(onOir, 0.92f).background(e.texto, CircleShape), contentAlignment = Alignment.Center) {
            val suena = sonido.sonando
            Icon(if (suena) IconosRepro.pausa else IconosRepro.play, if (suena) "Parar" else "Oír el pedazo", tint = t.hoja, modifier = Modifier.size(32.dp).alpha(if (lista && !sonido.cargando) 1f else 0.4f))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                // Más largos los que duran más, pero no a escala: el de un segundo no se vería.
                val hueco = 4.dp.toPx()
                val unidad = (size.width - hueco * (TRAMOS.size - 1)) / ANCHOS.sum()
                var x = 0f
                TRAMOS.forEachIndexed { i, hasta ->
                    val desde = if (i == 0) 0L else TRAMOS[i - 1]
                    val ancho = ANCHOS[i] * unidad
                    val redondo = CornerRadius(size.height / 2)
                    drawRoundRect(e.texto.copy(alpha = if (i <= r.nivel) 0.36f else 0.14f), Offset(x, 0f), Size(ancho, size.height), redondo)
                    val lleno = ((va() - desde) / (hasta - desde).toFloat()).coerceIn(0f, 1f)
                    if (lleno > 0f) drawRoundRect(e.texto, Offset(x, 0f), Size((ancho * lleno).coerceAtLeast(size.height), size.height), redondo)
                    x += ancho + hueco
                }
            }
            Spacer(Modifier.height(8.dp))
            val s = TRAMOS[r.nivel] / 1000
            OnixText(
                if (!lista || sonido.cargando) "Cargando" else "$s ${if (s == 1L) "segundo" else "segundos"}, vale ${r.vale} ${if (r.vale == 1) "punto" else "puntos"}",
                size = o.text(14), color = e.tenue, align = TextAlign.Start, numerosFijos = false,
            )
        }
    }
}
private val ANCHOS = floatArrayOf(2f, 2.4f, 3f, 5f)

@Composable
private fun Opciones(q: Pregunta, r: Ronda, t: TintasDeInicio, onEscoge: (Int) -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        q.opciones.indices.chunked(2).forEach { dos ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dos.forEach { i ->
                    val op = q.opciones[i]
                    val no = i in r.tachadas
                    Column(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 72.dp).alpha(if (no) 0.36f else 1f)
                            .then(if (no) Modifier.semantics { stateDescription = "No es" } else Modifier.tocableHundido({ onEscoge(i) }, 0.96f))
                            .background(t.boton, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        OnixText(AnnotatedString(op.titulo, SpanStyle(textDecoration = if (no) TextDecoration.LineThrough else null)), size = o.text(15), color = e.texto, weight = FontWeight.Bold,
                            maxLines = 2, alto = 1.2.em, modifier = Modifier.fillMaxWidth())
                        OnixText(op.artista, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/** Cuál era. */
@Composable
private fun EsEsta(c: Recomendacion, r: Ronda, ultima: Boolean, onSigue: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val entra = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entra.animateTo(1f, tween(420, delayMillis = 200, easing = SUAVE)) }
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = entra.value; translationY = (1f - entra.value) * 24.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText(tituloDeCartel(c.titulo), size = o.text(28), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 3, alto = 1.14.em, numerosFijos = false, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        OnixText(artistaPrincipal(c.artista), size = o.text(16), color = e.tenue, numerosFijos = false)
        Spacer(Modifier.height(24.dp))
        Rayitas(r.puntos, e.texto)
        Spacer(Modifier.height(8.dp))
        OnixText(
            when (r.puntos) { TRAMOS.size -> "Al primer segundo"; 0 -> "Esta no salió"; 1 -> "1 punto, de panzazo"; else -> "${r.puntos} puntos" },
            size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, numerosFijos = false,
        )
        Spacer(Modifier.height(24.dp))
        BotonDelJuego(if (ultima) "Ver cómo te fue" else "La que sigue", e.texto, e.fondo, onClick = onSigue)
    }
}

@Composable
private fun NoSeOye(onOtraVez: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText("No se pudo cargar", size = o.text(24), color = e.texto, weight = FontWeight.Bold, numerosFijos = false)
        Spacer(Modifier.height(8.dp))
        OnixText("Ni esta ni otra en su lugar. Revisa tu conexión: tu partida se queda donde va.", size = o.text(15), color = e.tenue, maxLines = 3, numerosFijos = false, modifier = Modifier.widthIn(max = 320.dp))
        Spacer(Modifier.height(24.dp))
        BotonDelJuego("Intentar otra vez", e.texto, e.fondo, onClick = onOtraVez)
    }
}

// ── Cómo te fue ──

@Composable
private fun Final(p: Partida, porId: Map<Long, Song>, onOtras: () -> Unit, onOir: (List<Song>, Int) -> Unit, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val o = Onix.current
    val e = Onix.inicio
    val t = rememberTintas(null)
    val deHoy = p.modo == Juego.HOY
    val canciones = remember(p) { p.preguntas.map { Juego.cancion(it.cancion, porId) } }
    val sube = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sube.animateTo(1f, tween(900, easing = SUAVE)) }
    Column(Modifier.fillMaxSize().fondoDelJuego(t).verticalScroll(rememberScrollState()).systemBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) { Cerrar(t.boton, onCerrar) }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            Spacer(Modifier.height(24.dp))
            OnixText(if (deHoy) "La de hoy" else p.nombre, size = o.text(15), color = e.tenue, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
            Row(Modifier.semantics(mergeDescendants = true) { heading() }, verticalAlignment = Alignment.Bottom) {
                OnixText("${(p.puntos * sube.value).let { kotlin.math.round(it).toInt() }}", size = 104.sp, color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-4).sp, alto = 1.1.em, numerosFijos = false)
                Spacer(Modifier.width(12.dp))
                OnixText("de ${p.total}", size = o.text(24), color = e.tenue, weight = FontWeight.Bold, numerosFijos = false, modifier = Modifier.padding(bottom = 20.dp))
            }
            OnixText(CuentasDelJuego.comoTeFue(p.puntos, p.total), size = o.text(20), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 2, numerosFijos = false)
            Spacer(Modifier.height(4.dp))
            val racha = Juego.racha
            val mejor = Juego.mejor(p.modo)
            OnixText(
                when {
                    deHoy && racha > 1 -> "$racha días seguidos. Mañana hay otras cinco."
                    deHoy -> "Mañana hay otras cinco."
                    mejor == null || mejor <= p.puntos -> "Es tu mejor partida de estas."
                    else -> "Tu mejor partida de estas: $mejor."
                },
                size = o.text(15), color = e.tenue, align = TextAlign.Start, maxLines = 2, numerosFijos = false,
            )
            Spacer(Modifier.height(24.dp))
            p.preguntas.forEachIndexed { i, q ->
                val s = canciones[i]
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (s != null) Modifier.tocableHundido({ onOir(canciones.filterNotNull(), canciones.take(i).count { it != null }) }, 0.98f) else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(48.dp).clip(formaPortada(8.dp)).background(t.tarjeta)) { ImagenSuave(rememberArtwork(s?.uri, 48.dp), Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        OnixText(tituloDeCartel(q.cancion.titulo), size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                        OnixText(artistaPrincipal(q.cancion.artista), size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.width(12.dp))
                    Rayitas(p.rondas[i].puntos, e.texto)
                }
            }
            Spacer(Modifier.height(24.dp))
            val (fondo, letra) = if (DisenoElegido.diseno == Diseno.DISCO) e.texto to e.fondo else VINO_DE_FOSTER to SOBRE_VINO
            BotonDelJuego(if (deHoy) "Seguir jugando" else "Otras cinco", fondo, letra, onClick = onOtras)
            Spacer(Modifier.height(8.dp))
            BotonDelJuego("Compartir cómo me fue", t.boton, e.texto) { comparte(context, CuentasDelJuego.paraCompartir(p, racha)) }
            if (canciones.any { it != null }) {
                Spacer(Modifier.height(8.dp))
                BotonDelJuego("Oír las cinco", t.boton, e.texto) { onOir(canciones.filterNotNull(), 0) }
            }
        }
    }
}

private fun comparte(context: Context, texto: String) {
    val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
    runCatching { context.startActivity(Intent.createChooser(envio, "Compartir cómo te fue")) }
}
