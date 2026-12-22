package dev.moros.onix.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.Avance
import dev.moros.onix.data.EstiloMix
import dev.moros.onix.data.Mix
import dev.moros.onix.data.PorQueMix
import dev.moros.onix.data.Song
import dev.moros.onix.data.fechaCorta
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** El rojo de "al aire" y de la aguja del dial: el mismo del corazón. */
private val ROJO_AIRE = Color(0xFFF0213F)

/**
 * Un mix por dentro: pantalla propia (no la de playlist), porque un mix no se edita ni se ordena a mano; lo arma
 * Foster y cambia. Arriba va el estilo que elegiste en Ajustes → Apariencia; debajo, lo mismo en todos: acciones,
 * "¿Por qué este mix?" (cerrado: no todos lo leen y ocupa), la lista con las nuevas marcadas y otros mixes.
 */
@Composable
internal fun MixPorDentro(
    mix: Mix,
    canciones: List<Song>,
    estilo: EstiloMix,
    player: PlayerState,
    sonandoAqui: Boolean,
    porQue: PorQueMix,
    nuevas: Set<Long>,
    otros: List<Mix>,
    guardado: Boolean,
    faltan: Int,
    avanceDescarga: Avance?,
    onBack: () -> Unit,
    onPlay: (lista: List<Song>, indice: Int, aleatorio: Boolean) -> Unit,
    onQuitarAleatorio: () -> Unit,
    onTogglePlay: () -> Unit,
    onSiguiente: () -> Unit,
    onSongMenu: (Song) -> Unit,
    onGuardar: () -> Unit,
    onDescargar: () -> Unit,
    onDetenerDescarga: () -> Unit,
    onCompartir: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAbrirMix: (Mix) -> Unit,
) {
    MedirCuadros("Mix")
    // Sin esto, atrás lo atendía la app entera, que seguía creyéndose en el Inicio, y se salía.
    androidx.activity.compose.BackHandler(onBack = onBack)
    val e = Onix.inicio
    val o = Onix.current
    val tono = remember(mix.id) { tonoDeMix(mix.id) }
    val ids = remember(canciones) { canciones.map { it.id }.toSet() }
    val actual = if (sonandoAqui) player.song else null
    // Lo que viene, en el orden en que va a sonar (con la ruleta puesta, el revuelto); sin sonar aquí, el del mix.
    val enOrden = remember(actual?.id, player.upNext, canciones, sonandoAqui) {
        if (actual != null) (listOf(actual) + player.upNext.map { it.song }.filter { it.id in ids }).distinctBy { it.id }
        else canciones
    }
    val tocando = sonandoAqui && player.isPlaying
    val play = {
        when {
            sonandoAqui -> onTogglePlay()
            canciones.isNotEmpty() -> onPlay(canciones, 0, false)
        }
    }
    // Puesta, la ruleta se quita sin cortar la canción; quitada, revuelve el mix y empieza.
    val aleatorio = {
        if (sonandoAqui && player.shuffle) onQuitarAleatorio()
        else if (canciones.isNotEmpty()) onPlay(canciones, 0, true)
    }
    val tocarCancion = { i: Int, s: Song -> if (actual?.id == s.id) onTogglePlay() else onPlay(canciones, i, false) }
    var porQueAbierto by remember(mix.id) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val lista = rememberLazyListState()
    val densidad = LocalDensity.current
    val umbral = with(densidad) { 240.dp.toPx() }

    val acciones = AccionesMix(
        tocando = tocando, hay = canciones.isNotEmpty(), guardado = guardado, faltan = faltan, avance = avanceDescarga,
        ruletaPuesta = sonandoAqui && player.shuffle,
        play = play, aleatorio = aleatorio, siguiente = { if (sonandoAqui) onSiguiente() else if (canciones.size > 1) onPlay(canciones, 1, false) },
        guardar = onGuardar, descargar = onDescargar, detener = onDetenerDescarga, compartir = onCompartir, cola = onAddToQueue,
    )

    Box(Modifier.fillMaxSize().background(e.fondo)) {
        LazyColumn(state = lista, modifier = Modifier.fillMaxSize()) {
            item(key = "arriba") {
                Box(Modifier.fillMaxWidth()) {
                    // La luz de su color, detrás de todo lo de arriba (en el Mosaico no: ahí las portadas llegan a la orilla).
                    if (estilo != EstiloMix.MOSAICO) LuzDelMix(tono, Modifier.matchParentSize())
                    Column(Modifier.fillMaxWidth()) {
                        when (estilo) {
                            EstiloMix.CARTA -> ArribaCarta(mix, tono, enOrden, play)
                            EstiloMix.MOSAICO -> ArribaMosaico(mix, canciones, actual)
                            EstiloMix.AIRE -> ArribaAlAire(mix, enOrden, actual, tocando, canciones.indexOfFirst { it.id == actual?.id })
                            EstiloMix.DESFILE -> ArribaDesfile(mix, canciones, actual, tocando) { i -> tocarCancion(i, canciones[i]) }
                            EstiloMix.CARTEL -> ArribaCartel(mix, tono, enOrden, actual, porQue.minutos, canciones.size)
                        }
                        Spacer(Modifier.height(if (estilo == EstiloMix.MOSAICO) 16.dp else 24.dp))
                        when (estilo) {
                            EstiloMix.MOSAICO -> FilaAccionesIzquierda(acciones)
                            EstiloMix.AIRE -> FilaAccionesRadio(acciones)
                            else -> FilaAccionesCentro(acciones)
                        }
                    }
                }
            }
            item(key = "porque") {
                PorQueDelMix(porQue, tono, porQueAbierto) { porQueAbierto = !porQueAbierto }
            }
            item(key = "titulo") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OnixText("HOY · ${canciones.size} CANCIONES", size = o.text(11), color = e.tenue, weight = FontWeight.Bold, letterSpacing = 1.sp,
                        align = TextAlign.Start, modifier = Modifier.weight(1f))
                    OnixText("El orden lo pone Foster", size = o.text(13), color = e.tenue)
                }
            }
            itemsIndexed(canciones, key = { _, s -> "c" + s.id }) { i, s ->
                SongRow(
                    s,
                    isCurrent = s.id == actual?.id,
                    isPlaying = player.isPlaying,
                    showDivider = false,
                    selecting = false,
                    selected = false,
                    nueva = true,
                    etiqueta = if (s.id in nuevas) "NUEVA" else null,
                    onClick = { tocarCancion(i, s) },
                    onLongClick = { onSongMenu(s) },
                    subtitle = listOf(s.artist, tiempo(s.durationMs)).filter { it.isNotBlank() }.joinToString(" · "),
                    trailing = {
                        Box(Modifier.size(40.dp).clickableSinOnda { onSongMenu(s) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MoreVert, "Opciones de ${s.title}", tint = e.tenue, modifier = Modifier.size(20.dp))
                        }
                    },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (otros.isNotEmpty()) item(key = "otros") {
                Column(Modifier.fillMaxWidth().padding(top = 32.dp)) {
                    OnixText("OTROS MIXES", size = o.text(11), color = e.tenue, weight = FontWeight.Bold, letterSpacing = 1.sp,
                        align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                    Spacer(Modifier.height(12.dp))
                    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(otros, key = { it.id }) { m -> TarjetaMixCarta(m, onClick = { onAbrirMix(m) }) }
                    }
                }
            }
            item(key = "fin") { Spacer(Modifier.height(LocalEspacioMini.current + 32.dp)) }
        }

        // Barra de arriba: transparente sobre lo de arriba, se vuelve sólida (con un poco del tono) al bajar.
        val avance = {
            if (lista.firstVisibleItemIndex > 0) 1f
            else ((lista.firstVisibleItemScrollOffset - umbral * 0.6f) / (umbral * 0.4f)).coerceIn(0f, 1f)
        }
        Row(
            Modifier.fillMaxWidth()
                .drawBehind { drawRect(lerp(e.fondo, tono, .18f).copy(alpha = avance())) }
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotonFlotante(Icons.AutoMirrored.Filled.ArrowBack, "Volver", solido = false, onClick = onBack)
            OnixText(
                mix.nombre, size = o.text(16), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).graphicsLayer {
                    val f = avance()
                    alpha = f
                    translationY = (1f - f) * 12.dp.toPx()
                },
            )
            BotonFlotante(Icons.Filled.MoreVert, "Más del mix", solido = false, onClick = { menu = true })
        }
    }

    if (menu) OnixSheet(onDismiss = { menu = false }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            OnixText(mix.nombre, size = o.text(18), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp))
            OpcionMenu(Icons.Filled.SkipNext, "Que suene después de la que va") { menu = false; onPlayNext() }
            OpcionMenu(Icons.AutoMirrored.Outlined.QueueMusic, "Agregar a la cola") { menu = false; onAddToQueue() }
            OpcionMenu(Icons.Filled.Add, if (guardado) "Ya está en tu biblioteca" else "Guardar como playlist") { menu = false; onGuardar() }
            OpcionMenu(Icons.Outlined.Share, "Compartir") { menu = false; onCompartir() }
        }
    }
}

// ───────────────────────── Lo común ─────────────────────────

/** La luz de su color desde arriba, que se apaga hacia el fondo. */
@Composable
private fun LuzDelMix(tono: Color, modifier: Modifier) {
    Box(modifier.drawBehind {
        drawRect(Brush.radialGradient(
            0f to tono.copy(alpha = .55f), .5f to tono.copy(alpha = .2f), 1f to Color.Transparent,
            center = Offset(size.width / 2, 0f), radius = size.width * 1.1f,
        ))
    })
}

private class AccionesMix(
    val tocando: Boolean,
    val hay: Boolean,
    val guardado: Boolean,
    val faltan: Int,
    val avance: Avance?,
    val ruletaPuesta: Boolean,
    val play: () -> Unit,
    val aleatorio: () -> Unit,
    val siguiente: () -> Unit,
    val guardar: () -> Unit,
    val descargar: () -> Unit,
    val detener: () -> Unit,
    val compartir: () -> Unit,
    val cola: () -> Unit,
)

/** El play blanco de 64; al cambiar entre play y pausa el ícono gira un poco y crece (se siente el toque). */
@Composable
private fun PlayMix(a: AccionesMix) {
    val e = Onix.inicio
    val giro = remember { Animatable(0f) }
    // Solo al cambiar: al abrir la pantalla no debe brincar.
    var antes by remember { mutableStateOf(a.tocando) }
    LaunchedEffect(a.tocando) {
        if (antes == a.tocando) return@LaunchedEffect
        antes = a.tocando
        giro.snapTo(1f); giro.animateTo(0f, spring(dampingRatio = .5f, stiffness = 400f))
    }
    Box(
        Modifier.size(64.dp).graphicsLayer { scaleX = 1f + giro.value * .08f; scaleY = scaleX }
            .clip(CircleShape).background(e.texto).clickableSinOnda { if (a.hay) a.play() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (a.tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (a.tocando) "Pausar" else "Reproducir el mix",
            tint = e.fondo, modifier = Modifier.size(32.dp).graphicsLayer { rotationZ = giro.value * -30f })
    }
}

@Composable
private fun RedondoMix(icono: ImageVector, descripcion: String, borde: Boolean = false, activo: Boolean = true, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .then(if (borde) Modifier.border(1.5.dp, e.texto.copy(alpha = .3f), CircleShape) else Modifier.background(e.texto.copy(alpha = .08f)))
            .clickableSinOnda { if (activo) onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icono, descripcion, tint = if (activo) e.texto else e.tenue.copy(alpha = .5f), modifier = Modifier.size(22.dp)) }
}

/** Guardar como círculo: "+" con orilla; guardado = palomita sobre gris (y un brinquito al cambiar). */
@Composable
private fun GuardarRedondo(a: AccionesMix) {
    val e = Onix.inicio
    val brinco = remember { Animatable(1f) }
    LaunchedEffect(a.guardado) { if (a.guardado) { brinco.snapTo(.7f); brinco.animateTo(1f, spring(dampingRatio = .4f, stiffness = 500f)) } }
    Box(
        Modifier.size(48.dp).graphicsLayer { scaleX = brinco.value; scaleY = brinco.value }.clip(CircleShape)
            .then(if (a.guardado) Modifier.background(e.texto.copy(alpha = .14f)) else Modifier.border(1.5.dp, e.texto.copy(alpha = .3f), CircleShape))
            .clickableSinOnda(a.guardar),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (a.guardado) Icons.Filled.Check else Icons.Filled.Add, if (a.guardado) "Guardado en tu biblioteca" else "Guardar como playlist",
            tint = e.texto, modifier = Modifier.size(22.dp))
    }
}

/** Guardar como píldora (donde cabe la palabra). */
@Composable
private fun GuardarPildora(a: AccionesMix) {
    val e = Onix.inicio
    val o = Onix.current
    val fondo by animateColorAsState(if (a.guardado) e.texto.copy(alpha = .14f) else Color.Transparent, tween(300), label = "guardar")
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(fondo)
            .then(if (a.guardado) Modifier else Modifier.border(1.5.dp, e.texto.copy(alpha = .3f), RoundedCornerShape(20.dp)))
            .clickableSinOnda(a.guardar).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (a.guardado) Icons.Filled.Check else Icons.Filled.Add, null, tint = e.texto, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        OnixText(if (a.guardado) "Guardado" else "Guardar", size = o.text(13), color = e.texto, weight = FontWeight.Bold)
    }
}

@Composable
private fun Ruleta(a: AccionesMix) {
    val fase = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    BotonRuletaPlaylist(
        fase = fase, activa = a.ruletaPuesta, habilitada = a.hay, lado = 48.dp,
        onClick = {
            scope.launch { fase.animateTo(fase.value + if (a.ruletaPuesta) -360f else 720f, tween(900, easing = FastOutSlowInEasing)) }
            a.aleatorio()
        },
    )
}

/** Bajar lo que falta (con su avance); si ya está todo en el celular, a la cola. */
@Composable
private fun DescargaOCola(a: AccionesMix) {
    if (a.faltan > 0 || a.avance != null) BotonDescarga(a.avance, a.descargar, a.detener, tam = 48)
    else RedondoMix(Icons.AutoMirrored.Outlined.QueueMusic, "Agregar a la cola", activo = a.hay, onClick = a.cola)
}

@Composable
private fun FilaAccionesCentro(a: AccionesMix) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        GuardarRedondo(a)
        Ruleta(a)
        PlayMix(a)
        DescargaOCola(a)
        RedondoMix(Icons.Outlined.Share, "Compartir", onClick = a.compartir)
    }
}

@Composable
private fun FilaAccionesIzquierda(a: AccionesMix) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayMix(a)
        Ruleta(a)
        Spacer(Modifier.weight(1f))
        GuardarPildora(a)
        DescargaOCola(a)
    }
}

/** La radio no se revuelve: guardar, play y la siguiente. */
@Composable
private fun FilaAccionesRadio(a: AccionesMix) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        GuardarPildora(a)
        PlayMix(a)
        RedondoMix(Icons.Filled.SkipNext, "Siguiente", activo = a.hay, onClick = a.siguiente)
    }
}

/** "¿Por qué este mix?": un renglón cerrado con lo más corto (tuyas · nuevas); al tocarlo se abre. */
@Composable
private fun PorQueDelMix(p: PorQueMix, tono: Color, abierto: Boolean, onTocar: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val flecha by animateFloatAsState(if (abierto) 180f else 0f, tween(250), label = "flecha")
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp).clip(RoundedCornerShape(16.dp))
            .background(e.texto.copy(alpha = .05f)).clickableSinOnda(onTocar).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            OnixText("¿Por qué este mix?", size = o.text(15), color = e.texto, weight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(!abierto, enter = fadeIn(), exit = fadeOut()) {
                OnixText(resumenCorto(p), size = o.text(13), color = e.tenue, modifier = Modifier.padding(end = 8.dp))
            }
            Icon(Icons.Filled.KeyboardArrowDown, if (abierto) "Cerrar" else "Abrir", tint = e.texto,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = flecha })
        }
        AnimatedVisibility(abierto, enter = expandVertically(tween(280)) + fadeIn(tween(280)), exit = shrinkVertically(tween(220)) + fadeOut(tween(160))) {
            Column {
                Spacer(Modifier.height(8.dp))
                OnixText(p.razon, size = o.text(14), color = e.tenue, align = TextAlign.Start, maxLines = 4, modifier = Modifier.fillMaxWidth())
                if (p.artistas.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width((28 + (p.artistas.size - 1) * 20).dp).height(28.dp)) {
                            p.artistas.forEachIndexed { i, (nombre, cancion) ->
                                CaraArtista(nombre, cancion, Modifier.offset(x = (i * 20).dp).size(28.dp).zIndex((3 - i).toFloat())
                                    .border(2.dp, e.tarjeta, CircleShape))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        OnixText(p.artistas.joinToString(", ") { it.first } + " y más", size = o.text(13), color = e.tenue,
                            align = TextAlign.Start, maxLines = 2, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Cifra("${p.tuyas} tuyas", e.texto)
                    if (p.nuevas > 0) Cifra("${p.nuevas} nuevas", tono)
                    Cifra("${p.minutos} min", null)
                }
                Spacer(Modifier.height(12.dp))
                OnixText(p.cambia, size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private fun resumenCorto(p: PorQueMix) = if (p.nuevas > 0) "${p.tuyas} tuyas · ${p.nuevas} nuevas" else "${p.tuyas} tuyas"

@Composable
private fun Cifra(texto: String, punto: Color?) {
    val e = Onix.inicio
    Row(
        Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(e.texto.copy(alpha = .07f)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (punto != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(punto))
            Spacer(Modifier.width(6.dp))
        }
        OnixText(texto, size = Onix.current.text(12), color = e.texto, weight = FontWeight.SemiBold)
    }
}

/**
 * Cartas que se acomodan por lugar: cada portada tiene su lugar (0 = enfrente) y, al cambiar de canción, la de
 * enfrente se va hacia un lado desvaneciéndose, las demás se recorren y la nueva entra por el otro. Sirve para la
 * pila de la Carta y para la tira del Cartel.
 */
@Composable
private fun CartasPorLugar(
    visibles: List<Song>,
    lado: Dp,
    paso: Dp,
    modifier: Modifier,
    /** Carta: inclinadas y la de en medio un poco más abajo. */
    encimadas: Boolean,
    actualId: Long? = null,
    forma: RoundedCornerShape,
    borde: Color,
) {
    val n = visibles.size
    val iniciales = remember { visibles.map { it.id }.toSet() }
    val enPantalla = remember { mutableStateListOf<Song>().apply { addAll(visibles) } }
    val claves = visibles.map { it.id }
    LaunchedEffect(claves) {
        visibles.forEach { s -> if (enPantalla.none { it.id == s.id }) enPantalla.add(s) }
        // Las que se fueron se quitan cuando ya terminaron de salir.
        delay(900)
        enPantalla.removeAll { s -> visibles.none { it.id == s.id } }
    }
    Box(modifier) {
        enPantalla.forEach { s ->
            key(s.id) {
                val i = visibles.indexOfFirst { it.id == s.id }
                val destino = if (i < 0) -1f else i.toFloat()
                // Al abrir, todas salen de detrás de la de enfrente y se abren a su lugar; después, las nuevas entran por la orilla.
                val lugar = remember { Animatable(if (s.id in iniciales) 0f else n.toFloat()) }
                LaunchedEffect(destino) { lugar.animateTo(destino, spring(dampingRatio = .82f, stiffness = 180f)) }
                val v = lugar.value
                val medio = (n - 1) / 2f
                PortadaPlana(
                    s, lado * 1.2f,
                    // El orden de encima va por el lugar al que va (no por donde va): la que se va queda arriba de todas.
                    Modifier.zIndex(if (destino < 0f) n + 1f else n - destino)
                        .graphicsLayer {
                            translationX = v * paso.toPx()
                            if (encimadas) {
                                rotationZ = (v - medio) * 4f
                                translationY = (1f - abs(v - medio)).coerceAtLeast(0f) * 8.dp.toPx()
                            }
                            // Sale hacia un lado creciendo un poco y entra desde el otro, desvaneciéndose.
                            alpha = when {
                                v < 0f -> (1f + v).coerceIn(0f, 1f)
                                v > n - 1 -> (n - v).coerceIn(0f, 1f)
                                else -> 1f
                            }
                            val crece = if (v < 0f) 1f + (-v) * .12f else 1f
                            scaleX = crece; scaleY = crece
                            shadowElevation = if (encimadas) 16.dp.toPx() else 0f
                            shape = forma
                            clip = true
                        }
                        .size(lado)
                        .border(if (s.id == actualId) 2.dp else if (encimadas) 3.dp else 0.dp,
                            if (s.id == actualId) Color.White else borde, forma),
                )
            }
        }
    }
}

// ───────────────────────── A · Carta ─────────────────────────

@Composable
private fun ArribaCarta(mix: Mix, tono: Color, enOrden: List<Song>, onTocar: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Column(Modifier.fillMaxWidth().padding(top = 88.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val tres = enOrden.take(3)
        CartasPorLugar(
            tres, lado = 136.dp, paso = 56.dp, encimadas = true, forma = RoundedCornerShape(12.dp), borde = e.fondo,
            modifier = Modifier.size(248.dp, 152.dp).clickableSinOnda(onTocar),
        )
        Spacer(Modifier.height(16.dp))
        Box(Modifier.size(48.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(tono))
        Spacer(Modifier.height(12.dp))
        OnixText(mix.nombre, size = o.text(30), color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, maxLines = 2,
            numerosFijos = false)
        Spacer(Modifier.height(6.dp))
        OnixText("Mix de Foster · ${mix.descripcion}", size = o.text(13), color = e.tenue, maxLines = 2, numerosFijos = false)
    }
}

// ───────────────────────── B · Mosaico vivo ─────────────────────────

/**
 * Nueve portadas de orilla a orilla. Cada 3 s se cambian tres (no todas a la vez: el mosaico "respira"), con un
 * fundido largo. Si el mix suena, la de en medio es la que suena.
 */
@Composable
private fun ArribaMosaico(mix: Mix, canciones: List<Song>, actual: Song?) {
    val e = Onix.inicio
    val o = Onix.current
    val pool = remember(canciones) { canciones.distinctBy { it.album.ifBlank { it.title } }.ifEmpty { canciones } }
    var vuelta by remember { mutableIntStateOf(0) }
    val parado = quieto()
    LaunchedEffect(pool, parado) { if (!parado) while (true) { delay(3000); vuelta++ } }
    // Lo que muestra cada celda: se recorre de 9 en 9 por el mix; solo cambian las que les toca en esta vuelta.
    val celdas = remember(pool) { mutableStateListOf<Song?>().apply { repeat(9) { add(pool.getOrNull(it % pool.size.coerceAtLeast(1))) } } }
    LaunchedEffect(vuelta) {
        if (vuelta == 0 || pool.isEmpty()) return@LaunchedEffect
        for (k in 0 until 9) if ((k * 5 + vuelta) % 3 == 0) celdas[k] = pool[(k + vuelta * 4) % pool.size]
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val alto = (maxWidth * 1.04f).coerceAtMost(440.dp)
        Box(Modifier.fillMaxWidth().height(alto).clipToBounds()) {
            Column(Modifier.fillMaxSize()) {
                for (fila in 0 until 3) Row(Modifier.weight(1f)) {
                    for (col in 0 until 3) {
                        val k = fila * 3 + col
                        val cancion = if (k == 4 && actual != null) actual else celdas[k]
                        Crossfade(cancion, animationSpec = tween(1200), label = "celda$k", modifier = Modifier.weight(1f).fillMaxSize()) { s ->
                            if (s != null) PortadaPlana(s, 160.dp, Modifier.fillMaxSize()) else Box(Modifier.fillMaxSize().background(e.tarjeta))
                        }
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Black.copy(alpha = .5f), .25f to Color.Transparent, .45f to Color.Transparent,
                .72f to e.fondo.copy(alpha = .88f), 1f to e.fondo,
            )))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                // El texto cae donde las portadas ya se fundieron con el fondo: va con los colores del fondo, no los de sobre foto.
                OnixText("MIX DE FOSTER · HOY", size = o.text(11), color = e.tenue, weight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                OnixText(mix.nombre, size = o.text(36), color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp,
                    align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                OnixText(mix.descripcion, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 2,
                    numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

// ───────────────────────── C · Al aire ─────────────────────────

/**
 * Una estación de radio hecha para ti: un dial que avanza una marca grande por canción, la aguja roja, "Al aire"
 * que parpadea mientras suena y la portada en círculo con ondas que salen de ella.
 */
@Composable
private fun ArribaAlAire(mix: Mix, enOrden: List<Song>, actual: Song?, tocando: Boolean, indice: Int) {
    val e = Onix.inicio
    val o = Onix.current
    val ahora = actual ?: enOrden.firstOrNull()
    Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Dial(indice.coerceAtLeast(0))
        Spacer(Modifier.height(16.dp))
        EnElAire(tocando)
        Spacer(Modifier.height(16.dp))
        Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
            Ondas(tocando, Modifier.fillMaxSize())
            Crossfade(ahora, animationSpec = tween(700), label = "alAire") { s ->
                Box(Modifier.size(208.dp).shadow(24.dp, CircleShape).clip(CircleShape).background(e.tarjeta)) {
                    if (s != null) PortadaPlana(s, 240.dp, Modifier.fillMaxSize())
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Crossfade(ahora, animationSpec = tween(500), label = "alAireTexto") { s ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                OnixText(s?.title.orEmpty(), size = o.text(16), color = e.texto, weight = FontWeight.Bold, numerosFijos = false)
                OnixText(s?.artist.orEmpty(), size = o.text(13), color = e.tenue, numerosFijos = false)
            }
        }
        Spacer(Modifier.height(20.dp))
        OnixText(mix.nombre, size = o.text(22), color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, maxLines = 2, numerosFijos = false)
        OnixText("Tu estación de hoy · ${mix.descripcion}", size = o.text(13), color = e.tenue, maxLines = 2, numerosFijos = false,
            modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** La regla del dial: marcas cada 8 dp, una grande cada 10; avanza 4 marcas por canción con una curva que frena. */
@Composable
private fun Dial(indice: Int) {
    val e = Onix.inicio
    val corrido = remember { Animatable(indice.toFloat()) }
    LaunchedEffect(indice) { corrido.animateTo(indice.toFloat(), tween(1000, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        val paso = 8.dp.toPx()
        val centro = size.width / 2
        val desplazado = corrido.value * 4 * paso + 120.dp.toPx()
        val primera = ((desplazado - centro) / paso).toInt() - 1
        val cuantas = (size.width / paso).toInt() + 3
        for (k in primera until primera + cuantas) {
            val x = centro + k * paso - desplazado
            // Se desvanece hacia las orillas.
            val orilla = (1f - abs(x - centro) / centro).coerceIn(0f, 1f)
            val alto = when { k % 10 == 0 -> 32.dp; k % 5 == 0 -> 20.dp; else -> 12.dp }.toPx()
            drawLine(e.texto.copy(alpha = .35f * (orilla * 1.6f).coerceAtMost(1f)), Offset(x, size.height - 8.dp.toPx() - alto), Offset(x, size.height - 8.dp.toPx()), 1.dp.toPx())
        }
        drawLine(ROJO_AIRE, Offset(centro, 4.dp.toPx()), Offset(centro, size.height - 4.dp.toPx()), 2.dp.toPx())
    }
}

@Composable
private fun EnElAire(tocando: Boolean) {
    val o = Onix.current
    val parpadeo by cicloInfinito(1f, .25f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), "luz")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).graphicsLayer { alpha = if (tocando) parpadeo else .5f }.clip(CircleShape).background(ROJO_AIRE))
        Spacer(Modifier.width(6.dp))
        OnixText(if (tocando) "AL AIRE" else "LISTA PARA SONAR", size = o.text(11), color = ROJO_AIRE, weight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
    }
}

/** Tres anillos que salen de la portada y se apagan, como señal que se transmite; quietos en pausa no se dibujan. */
@Composable
private fun Ondas(activas: Boolean, modifier: Modifier) {
    val e = Onix.inicio
    val fase by cicloInfinito(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), "fase")
    // En modo ligero solo queda el aro quieto: tres ondas fijas se verían como un tiro al blanco.
    val fuerza by animateFloatAsState(if (activas && !quieto()) 1f else 0f, tween(600), label = "fuerzaOndas")
    Canvas(modifier) {
        val base = 104.dp.toPx()
        val hasta = size.minDimension / 2
        // Siempre un aro fino quieto; las ondas solo al sonar.
        drawCircle(e.texto.copy(alpha = .14f), base + 8.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        if (fuerza > 0f) for (k in 0 until 3) {
            val f = (fase + k / 3f) % 1f
            drawCircle(e.texto.copy(alpha = (1f - f) * .28f * fuerza), base + (hasta - base) * f + 8.dp.toPx(),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
    }
}

// ───────────────────────── D · Desfile ─────────────────────────

/**
 * Dos filas de portadas que pasan despacio, una hacia cada lado; solo mientras suena (en pausa se quedan donde
 * iban). La que suena lleva orilla blanca. Tocar una la pone.
 */
@Composable
private fun ArribaDesfile(mix: Mix, canciones: List<Song>, actual: Song?, tocando: Boolean, onTocar: (Int) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val mitad = (canciones.size + 1) / 2
    val ida = remember(canciones) { canciones.take(mitad).withIndex().toList() }
    val vuelta = remember(canciones) { canciones.drop(mitad).withIndex().map { IndexedValue(it.index + mitad, it.value) }.ifEmpty { ida } }
    var corrido by remember { mutableFloatStateOf(0f) }
    val mueve = tocando && !quieto()
    LaunchedEffect(mueve) {
        if (!mueve) return@LaunchedEffect
        var antes = 0L
        // 20 dp por segundo: se alcanza a ver cada portada pasar sin que maree.
        val porSegundo = 20f
        while (true) {
            withFrameNanos { t ->
                if (antes != 0L) corrido += (t - antes) / 1e9f * porSegundo
                antes = t
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 80.dp)) {
        FilaDesfile(ida, actual?.id, { corrido }, haciaLaIzquierda = true, onTocar)
        Spacer(Modifier.height(8.dp))
        FilaDesfile(vuelta, actual?.id, { corrido }, haciaLaIzquierda = false, onTocar)
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            OnixText("MIX DE FOSTER · HOY", size = o.text(11), color = e.tenue, weight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(6.dp))
            OnixText(mix.nombre, size = o.text(30), color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, maxLines = 2, numerosFijos = false)
            Spacer(Modifier.height(4.dp))
            OnixText(mix.descripcion, size = o.text(13), color = e.tenue, maxLines = 2, numerosFijos = false)
        }
    }
}

@Composable
private fun FilaDesfile(canciones: List<IndexedValue<Song>>, actualId: Long?, corrido: () -> Float, haciaLaIzquierda: Boolean, onTocar: (Int) -> Unit) {
    if (canciones.isEmpty()) return
    val lado = 112.dp
    val hueco = 8.dp
    // Con pocas, se repiten hasta llenar más que el ancho; la fila va dos veces para dar la vuelta sin corte.
    val base = remember(canciones) { generateSequence { canciones }.flatten().take(maxOf(canciones.size, 6)).toList() }
    val forma = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().height(lado).clipToBounds()) {
        Row(
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer {
                val vueltaPx = base.size * (lado + hueco).toPx()
                val d = (corrido().dp.toPx()) % vueltaPx
                translationX = if (haciaLaIzquierda) -d else d - vueltaPx
            },
            horizontalArrangement = Arrangement.spacedBy(hueco),
        ) {
            (base + base).forEach { (i, s) ->
                Box(
                    Modifier.size(lado).clip(forma).clickableSinOnda { onTocar(i) }
                        .then(if (s.id == actualId) Modifier.border(2.dp, Color.White, forma) else Modifier),
                ) { PortadaPlana(s, lado, Modifier.fillMaxSize()) }
            }
        }
    }
}

// ───────────────────────── E · Cartel ─────────────────────────

/**
 * Un cartel del color del mix con su nombre en letras enormes que entran palabra por palabra, la fecha arriba y
 * una tira con lo que viene (se recorre al cambiar de canción).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArribaCartel(mix: Mix, tono: Color, enOrden: List<Song>, actual: Song?, minutos: Int, cuantas: Int) {
    val e = Onix.inicio
    val o = Onix.current
    val forma = RoundedCornerShape(20.dp)
    val oscuro = lerp(tono, e.fondo, .55f)
    Column(Modifier.fillMaxWidth().padding(top = 80.dp, start = 16.dp, end = 16.dp)) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 336.dp).shadow(20.dp, forma).clip(forma)
                .background(Brush.linearGradient(listOf(tono, oscuro)))
                .drawBehind {
                    drawRect(Brush.radialGradient(0f to Color.White.copy(alpha = .13f), 1f to Color.Transparent,
                        center = Offset(size.width, 0f), radius = size.width * .9f))
                }
                .padding(20.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                OnixText("MIX DE FOSTER", size = o.text(11), color = Color.White.copy(alpha = .7f), weight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                Spacer(Modifier.weight(1f))
                OnixText(fechaCorta().uppercase(), size = o.text(11), color = Color.White.copy(alpha = .7f), weight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
            }
            Spacer(Modifier.weight(1f).heightIn(min = 32.dp))
            val tam = when {
                mix.nombre.length <= 10 -> 56
                mix.nombre.length <= 16 -> 48
                else -> 40
            }
            // Cada palabra entra subiendo, una tras otra.
            FlowRow(horizontalArrangement = Arrangement.spacedBy((tam * .25f).dp)) {
                mix.nombre.split(" ").filter { it.isNotBlank() }.forEachIndexed { i, palabra ->
                    val entra = remember(mix.id) { Animatable(0f) }
                    LaunchedEffect(mix.id) { delay(120L + i * 110L); entra.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
                    OnixText(
                        palabra, size = tam.sp, color = Color.White, weight = FontWeight.Black, letterSpacing = (-tam * .04f).sp,
                        numerosFijos = false,
                        modifier = Modifier.graphicsLayer {
                            alpha = entra.value
                            translationY = (1f - entra.value) * 24.dp.toPx()
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                CartasPorLugar(
                    enOrden.take(5), lado = 40.dp, paso = 46.dp, encimadas = false, actualId = actual?.id,
                    forma = RoundedCornerShape(6.dp), borde = Color.Transparent,
                    modifier = Modifier.weight(1f).height(40.dp),
                )
                OnixText("$cuantas canciones\n$minutos min", size = o.text(12), color = Color.White.copy(alpha = .7f),
                    weight = FontWeight.Bold, align = TextAlign.End)
            }
        }
        Spacer(Modifier.height(12.dp))
        OnixText(mix.descripcion, size = o.text(13), color = e.tenue, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/** Para la vista previa de Ajustes: un dibujito chiquito de cada estilo. */
@Composable
internal fun MiniEstiloMix(estilo: EstiloMix, modifier: Modifier) {
    val e = Onix.inicio
    val tono = Color(0xFF8A5A2B)
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(e.fondo)) {
        val w = size.width
        val h = size.height
        val gris = e.texto.copy(alpha = .22f)
        val claro = e.texto.copy(alpha = .5f)
        fun cuadro(x: Float, y: Float, l: Float, c: Color = gris, r: Float = l * .12f) =
            drawRoundRect(c, Offset(x, y), androidx.compose.ui.geometry.Size(l, l), androidx.compose.ui.geometry.CornerRadius(r, r))
        when (estilo) {
            EstiloMix.CARTA -> {
                drawRect(Brush.radialGradient(0f to tono.copy(alpha = .5f), 1f to Color.Transparent, center = Offset(w / 2, 0f), radius = w))
                val l = w * .3f
                for (k in 2 downTo 0) cuadro(w / 2 - l * .95f + k * l * .45f, h * .14f, l, if (k == 0) claro else gris)
                drawRoundRect(tono, Offset(w / 2 - w * .08f, h * .58f), androidx.compose.ui.geometry.Size(w * .16f, h * .03f))
                drawRoundRect(claro, Offset(w * .25f, h * .68f), androidx.compose.ui.geometry.Size(w * .5f, h * .06f))
            }
            EstiloMix.MOSAICO -> {
                val l = w / 3f
                for (k in 0 until 9) drawRect(if (k % 4 == 0) claro else gris, Offset((k % 3) * l, (k / 3) * l * .8f), androidx.compose.ui.geometry.Size(l - 1f, l * .8f - 1f))
                drawRect(Brush.verticalGradient(.3f to Color.Transparent, .75f to e.fondo), size = size)
                drawRoundRect(e.texto, Offset(w * .08f, h * .74f), androidx.compose.ui.geometry.Size(w * .55f, h * .07f))
            }
            EstiloMix.AIRE -> {
                for (k in 0 until 16) {
                    val x = w * .1f + k * w * .052f
                    drawLine(gris, Offset(x, h * .1f), Offset(x, h * (if (k % 5 == 0) .2f else .15f)), 1f)
                }
                drawLine(ROJO_AIRE, Offset(w / 2, h * .06f), Offset(w / 2, h * .22f), 2f)
                drawCircle(claro, w * .2f, Offset(w / 2, h * .5f))
                drawCircle(gris, w * .26f, Offset(w / 2, h * .5f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
                drawRoundRect(e.texto, Offset(w * .3f, h * .82f), androidx.compose.ui.geometry.Size(w * .4f, h * .06f))
            }
            EstiloMix.DESFILE -> {
                val l = w * .3f
                for (k in 0 until 4) cuadro(-l * .4f + k * (l + 3f), h * .12f, l, if (k == 1) claro else gris)
                for (k in 0 until 4) cuadro(-l * .9f + k * (l + 3f), h * .12f + l + 3f, l)
                drawRoundRect(e.texto, Offset(w * .25f, h * .8f), androidx.compose.ui.geometry.Size(w * .5f, h * .06f))
            }
            EstiloMix.CARTEL -> {
                drawRoundRect(Brush.linearGradient(listOf(tono, lerp(tono, e.fondo, .55f))), Offset(w * .08f, h * .08f),
                    androidx.compose.ui.geometry.Size(w * .84f, h * .7f), androidx.compose.ui.geometry.CornerRadius(w * .06f, w * .06f))
                drawRoundRect(Color.White, Offset(w * .15f, h * .35f), androidx.compose.ui.geometry.Size(w * .55f, h * .1f))
                drawRoundRect(Color.White, Offset(w * .15f, h * .48f), androidx.compose.ui.geometry.Size(w * .38f, h * .1f))
                for (k in 0 until 4) cuadro(w * .15f + k * w * .1f, h * .64f, w * .08f, Color.White.copy(alpha = .4f))
            }
        }
    }
}
