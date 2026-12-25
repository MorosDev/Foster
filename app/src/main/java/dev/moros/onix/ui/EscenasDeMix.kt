package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.EstiloMix
import dev.moros.onix.data.Mix
import dev.moros.onix.data.PorQueMix
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CaraInicio
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.aLaLuz
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.paredDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/*
 * Un mix por dentro en los estilos hermanos de los Inicios (ver EstiloMix.enEscena): la portada llena la pantalla y da el color. MixPorDentro
 * sigue siendo el dueño de qué suena y de las acciones; aquí se dibuja. Lo de «¿Por qué este mix?» va en el ⋮ (HojaDeMix).
 */

/** Todo lo que un mix necesita para dibujarse. */
internal class DatosMix(
    val mix: Mix,
    /** En el orden en que van a sonar: con el aleatorio puesto, el revuelto. */
    val canciones: List<Song>,
    val player: PlayerState,
    /** La que suena, si salió de aquí. */
    val actual: Song?,
    val porQue: PorQueMix,
    val nuevas: Set<Long>,
    /** Todos los de hoy, con este en su lugar: para pasar de uno a otro. */
    val todos: List<Mix>,
    val acciones: AccionesMix,
    /** La pone desde ahí; si es la que suena, la pausa. */
    val tocar: (Song) -> Unit,
    val menu: (Song) -> Unit,
    val abrir: (Mix) -> Unit,
) {
    val otros: List<Mix> get() = todos.filter { it.id != mix.id }
    fun suena(s: Song?) = s != null && actual?.id == s.id && player.isPlaying
}

@Composable
internal fun EscenaDeMix(estilo: EstiloMix, d: DatosMix, onBack: () -> Unit, onMenu: () -> Unit) {
    val cara = when (estilo) {
        EstiloMix.FOTO -> CaraInicio.FOTO
        EstiloMix.PASILLO -> CaraInicio.PASILLO
        EstiloMix.GALERIA -> CaraInicio.GALERIA
        EstiloMix.LISTA -> CaraInicio.LISTA
        EstiloMix.MURO -> CaraInicio.MURO
        else -> CaraInicio.SANGRE
    }
    val arriba = if (LocalEnMuestra.current) 24.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val abajo = LocalEspacioMini.current
    ConCara(cara) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Onix.inicio.fondo)) {
            val pantalla = remember(maxWidth, maxHeight, arriba, abajo) { PantallaInicio(maxWidth, maxHeight, arriba, abajo) }
            val lista = rememberLazyListState()
            // Al pasar a otro mix sin salir de aquí, se empieza desde arriba.
            var visto by remember { mutableStateOf(d.mix.id) }
            LaunchedEffect(d.mix.id) { if (visto != d.mix.id) { visto = d.mix.id; lista.scrollToItem(0) } }
            val x = LoDeEscena(d, cara, pantalla, lista, onBack, onMenu)
            if (d.canciones.isEmpty()) MixSinConexion(x) else when (estilo) {
                EstiloMix.FOTO -> MixFotoCompleta(x)
                EstiloMix.PASILLO -> MixPasillo(x)
                EstiloMix.GALERIA -> MixGaleria(x)
                EstiloMix.LISTA -> MixConLaLista(x)
                EstiloMix.MURO -> MixMuro(x)
                else -> MixASangre(x)
            }
        }
    }
}

private class LoDeEscena(val d: DatosMix, val cara: CaraInicio, val p: PantallaInicio, val lista: LazyListState, val onBack: () -> Unit, val onMenu: () -> Unit)

// ── Lo que comparten ──

/** Lo que mide la barra de arriba sin la hora. */
private val BARRA = 56.dp

/**
 * El fondo, la lista y la barra de arriba, que se vuelve sólida cuando el nombre ya subió ([hasta] = lo que hay que bajar para eso). [fondo]
 * recibe cuánto se ha bajado y [barra] es ese mismo fondo para la barra: así no se nota dónde empieza.
 */
@Composable
private fun MarcoDeMix(x: LoDeEscena, hasta: Dp, fondo: @Composable (baja: () -> Dp) -> Unit, barra: @Composable () -> Unit = { fondo { x.p.alto } }, conCirculos: Boolean = true, contenido: LazyListScope.() -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val p = x.p
    val densidad = LocalDensity.current
    val baja = { if (x.lista.firstVisibleItemIndex > 0) p.alto else with(densidad) { x.lista.firstVisibleItemScrollOffset.toDp() } }
    val sale = { ((baja() - hasta) / 24.dp).coerceIn(0f, 1f) }
    Box(Modifier.fillMaxSize()) {
        fondo(baja)
        LazyColumn(Modifier.fillMaxSize(), state = x.lista, contentPadding = PaddingValues(bottom = p.abajo + 32.dp), content = contenido)
        Box(Modifier.fillMaxWidth().height(p.arriba + BARRA)) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = sale() }.clipToBounds()) {
                Box(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(p.alto)) { barra() }
            }
            Row(Modifier.padding(top = p.arriba).fillMaxWidth().height(BARRA).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonDeArriba(Icons.AutoMirrored.Filled.ArrowBack, "Volver", conCirculos, x.onBack)
                OnixText(x.d.mix.nombre, size = o.text(18), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).graphicsLayer { alpha = sale(); translationY = (1f - sale()) * 8.dp.toPx() })
                BotonDeArriba(Icons.Filled.MoreVert, "¿Por qué este mix? y más", conCirculos, x.onMenu)
            }
        }
    }
}

/** Sobre una foto lleva su círculo, claro u oscuro según el tema: el gris de siempre no se leía encima de una portada blanca. */
@Composable
private fun BotonDeArriba(icono: ImageVector, que: String, conCirculo: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    val fondo = velo().copy(alpha = if (e.oscuro) 0.4f else 0.6f)
    Box(Modifier.size(48.dp).clickableSinOnda(onClick), contentAlignment = Alignment.Center) {
        if (conCirculo) Box(Modifier.size(40.dp).background(fondo, CircleShape))
        Icon(icono, que, tint = e.texto, modifier = Modifier.size(24.dp))
    }
}

/** El nombre del mix tan grande como quepa y, debajo, de qué va. */
@Composable
private fun Nombre(texto: String, linea: String, medidas: MedidasTitulo, ancho: Dp, tenue: Color, modifier: Modifier = Modifier, alto: Float = 1.04f) {
    val o = Onix.current
    val donde = if (medidas.centrado) TextAlign.Center else TextAlign.Start
    val px = with(LocalDensity.current) { ancho.roundToPx() }
    Column(modifier.width(ancho)) {
        OnixText(texto, size = o.text(rememberTamanoDeTitulo(texto, medidas, px, FontWeight.Bold)), color = Onix.inicio.texto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp,
            maxLines = medidas.renglones, align = donde, numerosFijos = false, alto = alto.em, modifier = Modifier.fillMaxWidth())
        if (linea.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            OnixText(linea, size = o.text(medidas.artista), color = tenue, maxLines = 2, align = donde, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Con cuál empieza si le das play, o cuál suena. */
@Composable
private fun CualSuena(d: DatosMix, s: Song?, modifier: Modifier = Modifier) {
    val o = Onix.current
    val e = Onix.inicio
    val dice = when {
        s == null -> return
        d.actual?.id == s.id -> if (d.player.isPlaying) "Suena" else "En pausa:"
        d.canciones.firstOrNull()?.id == s.id -> "Empieza con"
        else -> "Desde"
    }
    OnixText(
        buildAnnotatedString { append("$dice "); withStyle(SpanStyle(color = e.texto, fontWeight = FontWeight.SemiBold)) { append(s.title) } },
        size = o.text(14), color = e.tenue, maxLines = 1, alto = 1.3.em, modifier = modifier.fillMaxWidth(),
    )
}

/** Un botón sin fondo. Prendido lleva una caja redonda, para que no dependa solo del color. */
@Composable
private fun BotonDeMix(icono: ImageVector, que: String, prendido: Boolean? = null, lado: Dp = 48.dp, onClick: () -> Unit) {
    val e = Onix.inicio
    val si by animateFloatAsState(if (prendido == true) 1f else 0f, tween(200), label = "prendido")
    Box(
        Modifier.size(lado).semantics { if (prendido != null) toggleableState = ToggleableState(prendido) }.tocableHundido(onClick, 0.9f)
            .drawBehind { if (si > 0f) drawCircle(e.texto.copy(alpha = 0.16f * si)) }
            .then(if (prendido == true) Modifier.border(1.dp, e.linea, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, que, tint = e.texto, modifier = Modifier.size(24.dp)) }
}

@Composable
private fun Aleatorio(a: AccionesMix, lado: Dp = 48.dp) =
    BotonDeMix(IconosRepro.aleatorio, if (a.ruletaPuesta) "Quitar el aleatorio" else "Aleatorio", a.ruletaPuesta, lado) { if (a.hay) a.aleatorio() }

@Composable
private fun Guardar(a: AccionesMix, lado: Dp = 48.dp) =
    BotonDeMix(if (a.guardado) Icons.Filled.Check else Icons.Filled.Add, if (a.guardado) "Guardado en tu biblioteca" else "Guardar como playlist", a.guardado, lado, a.guardar)

/** Bajar lo que falta; si ya está todo en el celular, a la cola. */
@Composable
private fun Bajar(a: AccionesMix, lado: Dp = 48.dp) = when {
    a.avance != null -> BotonDescarga(a.avance, a.descargar, a.detener, tam = lado.value.roundToInt(), conFondo = false)
    a.faltan > 0 -> BotonDeMix(IconosRepro.descargar, "Descargar lo que falta", lado = lado, onClick = a.descargar)
    else -> BotonDeMix(IconosRepro.cola, "Agregar a la cola", lado = lado) { if (a.hay) a.cola() }
}

@Composable
private fun PlayDe(d: DatosMix, s: Song?, lado: Dp = 56.dp) {
    val e = Onix.inicio
    val suena = d.suena(s)
    Box(Modifier.size(lado).clip(CircleShape).background(e.principal).tocableHundido({ s?.let(d.tocar) }, 0.9f), contentAlignment = Alignment.Center) {
        Icon(if (suena) IconosRepro.pausa else IconosRepro.play, if (suena) "Pausar" else "Reproducir", tint = e.sobrePrincipal, modifier = Modifier.size(lado * 0.46f))
    }
}

/** Aleatorio, guardar y bajar a la izquierda; el play a la derecha. */
@Composable
private fun FilaDeAcciones(d: DatosMix, s: Song?, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
    // El ícono, y no la orilla de su botón, es el que se alinea con lo escrito.
    Row(Modifier.offset(x = (-12).dp)) { Aleatorio(d.acciones); Guardar(d.acciones); Bajar(d.acciones) }
    Spacer(Modifier.weight(1f))
    PlayDe(d, s)
}

private fun LazyListScope.tituloDeCanciones(d: DatosMix) = item(key = "titulo") {
    val nuevas = d.canciones.count { it.id in d.nuevas }
    TituloInicio(if (d.canciones.size == 1) "1 canción" else "${d.canciones.size} canciones",
        duracionCorta(d.canciones) + if (nuevas == 0) "" else if (nuevas == 1) ", 1 nueva para ti" else ", $nuevas nuevas para ti")
}

/** Los renglones. Al revolver, cada uno se va a su nuevo lugar. [marcada] = la que tienes enfrente aunque no suene. */
private fun LazyListScope.canciones(d: DatosMix, alto: Dp = 64.dp, conPortada: Boolean = true, marcada: Long? = null) =
    items(d.canciones, key = { "c" + it.id }) { s -> Fila(d, s, alto, conPortada, marcada == s.id, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = tween(480, easing = ASENTAR))) }

@Composable
private fun Fila(d: DatosMix, s: Song, alto: Dp, conPortada: Boolean, marcada: Boolean, modifier: Modifier) {
    val o = Onix.current
    val e = Onix.inicio
    val puesta = d.actual?.id == s.id
    val si by animateFloatAsState(if (puesta || marcada) 1f else 0f, tween(250), label = "fila")
    Row(
        modifier.fillMaxWidth().height(alto).drawBehind { if (si > 0f) drawRect(Brush.horizontalGradient(listOf(e.texto.copy(alpha = 0.14f * si), e.texto.copy(alpha = 0.04f * si)))) }
            .toqueSinOnda({ d.tocar(s) }, { d.menu(s) }).padding(start = orillaInicio(), end = (orillaInicio() - 8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conPortada) {
            val lado = alto - if (alto > 56.dp) 16.dp else 12.dp
            PortadaPlana(s, 64.dp, Modifier.size(lado).clip(esquinaInicio(8.dp)))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            OnixText(s.title, size = o.text(if (conPortada) 15 else 16), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(s.artist, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        if (puesta) { Spacer(Modifier.width(12.dp)); BarritasSonando(d.player.isPlaying, color = e.texto) }
        else if (s.id in d.nuevas) { Spacer(Modifier.width(12.dp)); OnixText("Nueva", size = o.text(12), color = e.tenue, weight = FontWeight.SemiBold, numerosFijos = false) }
        Box(Modifier.size(40.dp, alto).clickableSinOnda { d.menu(s) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MoreVert, "Opciones de ${s.title}", tint = e.tenue, modifier = Modifier.size(20.dp))
        }
    }
}

private fun LazyListScope.otrosMixes(x: LoDeEscena) {
    val otros = x.d.otros
    if (otros.isNotEmpty()) item(key = "otros") {
        TituloInicio("Otros mixes")
        LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(aireEntreMixes(x.cara))) {
            items(otros, key = { it.id }) { m -> TarjetaDeMix(x.cara, m) { x.d.abrir(m) } }
        }
    }
}

/** La canción de enfrente en los que no se deslizan: la que suena o, si no suena nada de aquí, la primera. Se queda en ella aunque se revuelva. */
@Composable
private fun rememberEnfrente(d: DatosMix): Song? {
    var id by remember(d.mix.id) { mutableStateOf(d.actual?.id) }
    LaunchedEffect(d.actual?.id) { d.actual?.let { id = it.id } }
    return d.canciones.firstOrNull { it.id == id } ?: d.canciones.firstOrNull()
}

/** [una] tras otra [veces] veces, sin copiarla. */
private class Repetida<T>(private val una: List<T>, private val veces: Int) : AbstractList<T>() {
    override val size get() = una.size * veces
    override fun get(index: Int): T = una[index % una.size]
}

/** Desde cuántas canciones la fila da la vuelta: con menos, la misma se vería de los dos lados a la vez. */
private const val PARA_DAR_VUELTA = 9
private const val VUELTAS = 60

/** Las canciones del mix para deslizarlas. La que suena llega sola enfrente. */
@Composable
private fun rememberFila(d: DatosMix, p: PantallaInicio, daVuelta: Boolean = false): DeHoy {
    val n = d.canciones.size
    val vueltas = daVuelta && n >= PARA_DAR_VUELTA
    val una = remember(d.canciones) { d.canciones.map { UnaDeHoy(it, "", null) } }
    val las = remember(una, vueltas) { if (vueltas) Repetida(una, VUELTAS) else una }
    val cuantas by rememberUpdatedState(las.size)
    val suya = d.canciones.indexOfFirst { it.id == d.actual?.id }
    val estado = rememberPagerState(suya.coerceAtLeast(0) + if (vueltas) n * (VUELTAS / 2) else 0) { cuantas }
    var orden by remember { mutableStateOf(d.canciones) }
    LaunchedEffect(d.actual?.id, d.canciones) {
        val revuelta = orden !== d.canciones
        orden = d.canciones
        if (n == 0) return@LaunchedEffect
        // Revuelta sin que suene nada de aquí, se queda en el lugar que llevaba.
        if (suya < 0) return@LaunchedEffect
        val va = if (!vueltas) suya else estado.currentPage + (suya - estado.currentPage % n).let { if (it > n / 2) it - n else if (it < -n / 2) it + n else it }
        if (va == estado.currentPage) return@LaunchedEffect
        if (revuelta || va !in 0 until cuantas) estado.scrollToPage(va.coerceIn(0, cuantas - 1)) else estado.animateScrollToPage(va)
    }
    val puesta = remember { mutableIntStateOf(0) }
    val colores = remember { mutableStateMapOf<Any, androidx.compose.runtime.State<Color>>() }
    val tocar by rememberUpdatedState(d.tocar)
    val menu by rememberUpdatedState(d.menu)
    return remember(las, d.actual?.id, d.player.isPlaying, p) {
        DeHoy(las, null, null, estado, puesta, if (d.actual != null) d.player else PlayerState(), { l, i -> tocar(l[i]) }, { menu(it.cancion) }, {}, p, false, colores, vueltas)
    }
}

/** Todo lo de este mix es de internet y no hay señal: en cualquier estilo se dice y se ofrecen los demás, en vez de botones que no hacen nada. */
@Composable
private fun MixSinConexion(x: LoDeEscena) {
    val e = Onix.inicio
    val una = fotoDe(x.d.mix)
    MarcoDeMix(x, hasta = 24.dp, conCirculos = false, fondo = { FondoDe(una) }) {
        item(key = "arriba") {
            Column(Modifier.fillMaxWidth().padding(top = x.p.arriba + BARRA).padding(horizontal = orillaInicio())) {
                Nombre(x.d.mix.nombre, "", MedidasTitulo(40, 24, 2), x.p.ancho - orillaInicio() * 2, e.texto)
                Spacer(Modifier.height(8.dp))
                OnixText("Sin conexión no hay nada que tocar aquí: todo lo de este mix es de internet. Vuelve cuando haya señal.", size = Onix.current.text(16), color = e.texto,
                    align = TextAlign.Start, maxLines = 5, numerosFijos = false, alto = 1.4.em, modifier = Modifier.fillMaxWidth())
            }
        }
        otrosMixes(x)
    }
}

// ── A sangre ──

@Composable
private fun MixASangre(x: LoDeEscena) {
    val d = x.d
    val e = Onix.inicio
    val p = x.p
    val v = velo()
    val h = rememberFila(d, p)
    val foto = min(p.ancho * 1.12f, p.alto * 0.53f)
    val alto = foto + 112.dp
    val enfrente = h.cancion(h.enfrente())
    MarcoDeMix(x, hasta = alto - 160.dp - p.arriba - BARRA, fondo = { FondoDeInicio(CaraInicio.SANGRE, h) { 0.dp } }) {
        item(key = "arriba") {
            Box(Modifier.fillMaxWidth().height(alto)) {
                FotoASangre(h, foto)
                VeloDeArriba(p)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(320.dp).background(Brush.verticalGradient(0f to v.copy(alpha = 0f), 0.5f to v.copy(alpha = 0.36f), 1f to v.copy(alpha = 0f))))
                Gestos(h, p.ancho, Modifier.fillMaxSize())
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                    Nombre(d.mix.nombre, d.mix.descripcion, MedidasTitulo(46, 28, 2, artista = 15), p.ancho - 32.dp, e.texto)
                    Spacer(Modifier.height(8.dp))
                    CualSuena(d, enfrente)
                    Spacer(Modifier.height(8.dp))
                    FilaDeAcciones(d, enfrente)
                }
            }
        }
        tituloDeCanciones(d)
        canciones(d)
        otrosMixes(x)
    }
}

// ── Foto completa ──

/** Lo que miden el nombre y de qué va, cada uno en dos renglones. */
private const val ALTO_NOMBRE_FOTO = 184

@Composable
private fun MixFotoCompleta(x: LoDeEscena) {
    val d = x.d
    val p = x.p
    val todos = d.todos
    val alto = (p.alto - p.abajo - 8.dp).coerceIn(440.dp, 760.dp)
    val escrito = renglones(ALTO_NOMBRE_FOTO)
    val las = todos.map { m -> key(m.id) { fotoDe(m) } }.let { fotos -> remember(todos, fotos) { todos.zip(fotos).mapNotNull { (m, s) -> s?.let { m to UnaDeHoy(it, "", null, m.nombre, m.descripcion) } } } }
    val cuantos by rememberUpdatedState(las.size)
    val aqui = las.indexOfFirst { it.first.id == d.mix.id }.coerceAtLeast(0)
    val estado = rememberPagerState(aqui) { cuantos }
    val mixes by rememberUpdatedState(las)
    val abrir by rememberUpdatedState(d.abrir)
    // De la foto al mix: al quedarse en otra, ese es el que se abre. Y del mix a la foto, si se abrió desde su tarjeta.
    LaunchedEffect(estado) { snapshotFlow { estado.settledPage }.drop(1).collect { i -> mixes.getOrNull(i)?.first?.let(abrir) } }
    LaunchedEffect(d.mix.id) { if (estado.settledPage != aqui && !estado.isScrollInProgress) estado.scrollToPage(aqui) }
    val puesta = remember { mutableIntStateOf(0) }
    val colores = remember { mutableStateMapOf<Any, androidx.compose.runtime.State<Color>>() }
    val play by rememberUpdatedState(d.acciones.play)
    val h = remember(las, p) { DeHoy(las.map { it.second }, null, null, estado, puesta, PlayerState(), { _, _ -> play() }, {}, {}, p, false, colores, daVuelta = true) }
    val suena = d.actual ?: d.canciones.firstOrNull()
    // Nombre, con cuál empieza, botones y rayitas.
    val texto = escrito + 12.dp + renglones(20) + 12.dp + 56.dp + 40.dp + 8.dp
    val nombre by remember(h) { derivedStateOf { estado.currentPage } }
    MarcoDeMix(x, hasta = alto - texto + escrito / 2 - p.arriba - BARRA, fondo = { baja -> FondoFotoCompleta(h, alto - texto - 40.dp, baja) }, barra = { ManchasDeEnfrente(h) }) {
        item(key = "arriba") {
            Box(Modifier.fillMaxWidth().height(alto)) {
                Gestos(h, p.ancho, Modifier.fillMaxSize())
                Column(Modifier.align(Alignment.BottomStart).padding(bottom = 8.dp)) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        TextoDeHoy(h, Escrito(MedidasTitulo(58, 30, 2, artista = 16), p.ancho - 32.dp, escrito, renglon = 1.02f, renglonesDeLinea = 2))
                        Spacer(Modifier.height(12.dp))
                        CualSuena(d, suena)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlayAncho(d, suena)
                            Spacer(Modifier.width(8.dp))
                            Aleatorio(d.acciones); Guardar(d.acciones); Bajar(d.acciones)
                        }
                    }
                    if (las.size > 1) RayitasDe(las.size, nombre, Modifier.padding(horizontal = 16.dp)) else Spacer(Modifier.height(40.dp))
                }
            }
        }
        tituloDeCanciones(d)
        canciones(d)
        otrosMixes(x)
    }
}

@Composable
private fun ManchasDeEnfrente(h: DeHoy) = Box(Modifier.fillMaxSize().background(Onix.inicio.fondo)) {
    Cerca(h, 1) { i -> Manchas(h, i, Modifier.fillMaxSize().zIndex(-i.toFloat()).graphicsLayer { alpha = fundido(h.lugar(i)) }) }
}

@Composable
private fun RowScope.PlayAncho(d: DatosMix, s: Song?) {
    val e = Onix.inicio
    val suena = d.suena(s)
    Row(
        Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(28.dp)).background(e.principal).tocableHundido({ if (d.acciones.hay) d.acciones.play() }, 0.97f),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (suena) IconosRepro.pausa else IconosRepro.play, null, tint = e.sobrePrincipal, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        OnixText(if (suena) "Pausar" else "Reproducir", size = Onix.current.text(16), color = e.sobrePrincipal, weight = FontWeight.Bold, numerosFijos = false)
    }
}

// ── Pasillo ──

@Composable
private fun MixPasillo(x: LoDeEscena) {
    val d = x.d
    val e = Onix.inicio
    val p = x.p
    val h = rememberFila(d, p, daVuelta = true)
    val enfrente = h.cancion(h.enfrente())
    val escrito = renglones(60)
    MarcoDeMix(x, hasta = 24.dp, conCirculos = false, fondo = { FondoDeInicio(CaraInicio.PASILLO, h) { 0.dp } }) {
        item(key = "arriba") {
            Column(Modifier.fillMaxWidth().padding(top = p.arriba + BARRA), horizontalAlignment = Alignment.CenterHorizontally) {
                Nombre(d.mix.nombre, d.mix.descripcion, MedidasTitulo(30, 18, 1, artista = 14, centrado = true), p.ancho - 48.dp, e.tenue, alto = 1.15f)
                Spacer(Modifier.height(32.dp))
                FilaEnPasillo(h, min(200.dp * p.k, p.alto * 0.34f), escrito) {
                    TextoDeHoy(h, Escrito(MedidasTitulo(22, 17, 1, artista = 15, centrado = true), p.ancho - 48.dp, escrito), donde = Alignment.Center)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) { Aleatorio(d.acciones); PlayDe(d, enfrente); Guardar(d.acciones) }
                }
            }
        }
        tituloDeCanciones(d)
        // La lista marca la que tienes enfrente.
        canciones(d, marcada = enfrente?.id)
        otrosMixes(x)
    }
}

// ── Galería ──

/** Dónde va cada cuadro en la pared: distancia, altura y lado. Se repite cada nueve para que no se vea copiado. */
private val CUADROS = listOf(
    intArrayOf(0, 0, 240), intArrayOf(260, 16, 104), intArrayOf(260, 136, 88), intArrayOf(384, 40, 160), intArrayOf(564, 0, 128),
    intArrayOf(564, 144, 96), intArrayOf(712, 24, 184), intArrayOf(916, 0, 96), intArrayOf(916, 112, 128),
)
private const val TRAMO = 1068
internal const val ALTO_DE_PARED = 240

/** Los cuadros de [cuantas] canciones, en dp desde el primero. */
internal fun cuadrosDeLaPared(cuantas: Int): List<Rect> = List(cuantas) { i ->
    val (x, y, lado) = CUADROS[i % CUADROS.size]
    val desde = (i / CUADROS.size * TRAMO + x).toFloat()
    Rect(desde, y.toFloat(), desde + lado, (y + lado).toFloat())
}

@Composable
private fun MixGaleria(x: LoDeEscena) {
    val d = x.d
    val o = Onix.current
    val e = Onix.inicio
    val p = x.p
    val enfrente = rememberEnfrente(d)
    val color by rememberColorDe(enfrente)
    val oscuro = e.oscuro
    val pared by animateColorAsState(paredDe(color, oscuro), tween(500), label = "pared")
    MarcoDeMix(x, hasta = 24.dp, conCirculos = false, fondo = { Box(Modifier.fillMaxSize().drawBehind { drawRect(pared) }) }) {
        item(key = "arriba") {
            Column(Modifier.fillMaxWidth().padding(top = p.arriba + BARRA)) {
                Nombre(d.mix.nombre, d.mix.descripcion, MedidasTitulo(40, 20, 1, artista = 15), p.ancho - MARGEN_DE_PARED * 2, e.tenue, Modifier.padding(start = MARGEN_DE_PARED))
                Spacer(Modifier.height(32.dp))
                Pared(d, enfrente, p)
                Row(Modifier.fillMaxWidth().padding(horizontal = MARGEN_DE_PARED), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        OnixText(enfrente?.title.orEmpty(), size = o.text(18), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                        OnixText(enfrente?.artist.orEmpty(), size = o.text(14), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.height(8.dp))
                FilaDeAcciones(d, enfrente, Modifier.padding(horizontal = MARGEN_DE_PARED))
            }
        }
        tituloDeCanciones(d)
        // Sin portadas: ya están en la pared.
        canciones(d, alto = 56.dp, conPortada = false)
        otrosMixes(x)
    }
}

/** Todas las portadas colgadas. Se recorre con el dedo y se acomoda sola en la que suena. */
@Composable
private fun Pared(d: DatosMix, enfrente: Song?, p: PantallaInicio) {
    val e = Onix.inicio
    val u = p.k
    val rollo = rememberScrollState()
    val densidad = LocalDensity.current
    val cuadros = remember(d.canciones.size) { cuadrosDeLaPared(d.canciones.size) }
    val cual = d.canciones.indexOfFirst { it.id == enfrente?.id }
    LaunchedEffect(cual, cuadros) {
        val c = cuadros.getOrNull(cual) ?: return@LaunchedEffect
        val va = with(densidad) { (MARGEN_DE_PARED + (c.center.x * u).dp - p.ancho / 2).roundToPx() }.coerceAtLeast(0)
        if (rollo.value == 0 && va == 0) return@LaunchedEffect
        // Un momento, a que la pared sepa cuánto mide.
        androidx.compose.runtime.withFrameNanos { }
        rollo.animateScrollTo(va.coerceAtMost(rollo.maxValue), tween(520, easing = ASENTAR))
    }
    // Solo se cuelgan las que están cerca: con cuarenta, todas a la vez pesaban al abrir.
    val desde by remember { derivedStateOf { with(densidad) { rollo.value.toDp().value.toInt() } / 240 } }
    val cerca = (desde * 240f - p.ancho.value)..(desde * 240f + p.ancho.value * 2 + 240f)
    Box(Modifier.fillMaxWidth().height((ALTO_DE_PARED * u).dp + 40.dp).horizontalScroll(rollo)) {
        Box(Modifier.width(MARGEN_DE_PARED * 2 + ((cuadros.maxOfOrNull { it.right } ?: 0f) * u).dp).fillMaxHeight()) {
            d.canciones.forEachIndexed { i, s ->
                val c = cuadros[i]
                if (c.right * u + MARGEN_DE_PARED.value < cerca.start || c.left * u > cerca.endInclusive) return@forEachIndexed
                key(s.id) {
                    val donde = animateRectAsState(Rect(c.left * u, c.top * u, c.right * u, c.bottom * u), tween(500, easing = ASENTAR), label = "cuadro")
                    val forma = RoundedCornerShape(3.dp)
                    Box(
                        Modifier.offset(x = MARGEN_DE_PARED).enRect { donde.value }.semantics { contentDescription = "${s.title}, ${s.artist}" }.toqueHundido({ d.tocar(s) }, { d.menu(s) }, 0.97f)
                            .shadow(10.dp, forma, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.6f)).clip(forma).background(e.tarjeta),
                    ) { PortadaPlana(s, if (c.width > 140f) 240.dp else 160.dp, Modifier.fillMaxSize()) }
                }
            }
        }
    }
}

/** El color que más tiene la portada; null mientras llega. */
@Composable
private fun rememberColorDe(s: Song?): androidx.compose.runtime.State<Color?> {
    val chica = rememberArtwork(s?.uri, 48.dp)
    return produceState<Color?>(null, chica) { chica?.let { value = withContext(Dispatchers.Default) { colorDominante(it) } } }
}

// ── Con la lista ──

@Composable
private fun MixConLaLista(x: LoDeEscena) {
    val d = x.d
    val e = Onix.inicio
    val p = x.p
    val v = velo()
    val enfrente = rememberEnfrente(d)
    val alto = p.arriba + 216.dp
    MarcoDeMix(x, hasta = 88.dp, fondo = { FondoDe(enfrente) }) {
        item(key = "arriba") {
            Box(Modifier.fillMaxWidth().height(alto)) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(p.ancho * 0.69f, alto - 24.dp)
                        .deshecha(Brush.horizontalGradient(0f to Color.Transparent, 0.6f to Color.Black)).deshecha(Brush.verticalGradient(0.45f to Color.Black, 0.98f to Color.Transparent)),
                ) { CambioEncima(enfrente, 400, Modifier.fillMaxSize()) { s -> FotoEnCara(s, 280.dp, Modifier.fillMaxSize(), mas = 1f) } }
                VeloDeArriba(p)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(192.dp).background(Brush.verticalGradient(0f to v.copy(alpha = 0f), 0.5f to v.copy(alpha = 0.32f), 1f to v.copy(alpha = 0f))))
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                    Nombre(d.mix.nombre, "${if (d.canciones.size == 1) "1 canción" else "${d.canciones.size} canciones"}, ${duracionCorta(d.canciones)}", MedidasTitulo(34, 24, 2, artista = 14), p.ancho - 104.dp, e.texto)
                    Spacer(Modifier.height(8.dp))
                    FilaDeAcciones(d, enfrente)
                }
            }
        }
        canciones(d, alto = 56.dp)
        otrosMixes(x)
    }
}

/** Las manchas de una portada; al cambiar, la nueva sale encima. */
@Composable
private fun FondoDe(s: Song?, fuerza: Float = 1f) = Box(Modifier.fillMaxSize().background(Onix.inicio.fondo)) {
    CambioEncima(s, 500, Modifier.fillMaxSize().graphicsLayer { alpha = fuerza }) { una -> ImagenSuave(rememberManchas(una), Modifier.fillMaxSize()) }
}

// ── Muro ──

/** Dónde va cada pieza del mix en el muro, en cuadros de un tercio del ancho. La primera de [las] es la grande y [nombre] va encima de ella. */
internal class LugaresDeMix(val nombre: Rect, val las: List<Rect>, val renglones: Float)

/** Tres arriba, el nombre y la grande con tres a un lado, y las demás de tres en tres. La última fila se estira hasta llenarse. */
internal fun lugaresDeMix(cuantas: Int): LugaresDeMix {
    val n = cuantas.coerceAtLeast(1)
    val arriba = (n - 1).coerceAtMost(3)
    val lado = (n - 1 - arriba).coerceAtMost(3)
    val resto = n - 1 - arriba - lado
    val ancho = if (lado > 0) 2f else 3f
    // Aunque no haya nada arriba se deja su lugar: ahí van la hora y el botón de regresar.
    val y = 1f
    val filas = (resto + 2) / 3
    val las = listOf(Rect(0f, y + 1f, ancho, y + 3f)) +
        List(arriba) { Rect(3f * it / arriba, 0f, 3f * (it + 1) / arriba, 1f) } +
        List(lado) { Rect(2f, y + 3f * it / lado, 3f, y + 3f * (it + 1) / lado) } +
        List(resto) { i ->
            val f = i / 3
            val en = if (f == filas - 1) resto - f * 3 else 3
            Rect(3f * (i % 3) / en, y + 3f + f, 3f * (i % 3 + 1) / en, y + 4f + f)
        }
    return LugaresDeMix(Rect(0f, if (arriba > 0) y else 0f, ancho, y + 1f), las, y + 3f + filas)
}

private const val JUNTA_DE_MIX = 2f

@Composable
private fun MixMuro(x: LoDeEscena) {
    val d = x.d
    val p = x.p
    val enfrente = rememberEnfrente(d)
    var nombres by rememberSaveable { mutableStateOf(false) }
    val paso = (p.ancho.value - JUNTA_DE_MIX * 2) / 3 + JUNTA_DE_MIX
    val lugares = remember(d.canciones.size) { lugaresDeMix(d.canciones.size) }
    fun Rect.enDp() = Rect(left * paso, top * paso, right * paso - JUNTA_DE_MIX, bottom * paso - JUNTA_DE_MIX)
    // Quién va en cada lugar. Al cambiar de canción, la nueva y la grande se cambian de lugar; las demás no se mueven.
    val ids = remember(d.canciones) { d.canciones.map { it.id } }
    var orden by remember(ids) { mutableStateOf(enfrente?.let { listOf(it.id) + ids.filter { i -> i != it.id } } ?: ids) }
    LaunchedEffect(enfrente?.id) { enfrente?.let { if (orden.firstOrNull() != it.id && it.id in orden) orden = cambiadas(orden, orden[0], it.id) } }
    val deId = remember(d.canciones) { d.canciones.associateBy { it.id } }
    val densidad = LocalDensity.current
    // Solo se dibujan los renglones que están cerca de la pantalla.
    val fila by remember(paso) { derivedStateOf { with(densidad) { (x.lista.firstVisibleItemScrollOffset.toDp().value / paso).toInt() } } }
    val caben = (p.alto.value / paso).toInt() + 2
    MarcoDeMix(x, hasta = (paso * 1.4f).dp - p.arriba - BARRA + 24.dp, fondo = { FondoDe(enfrente, 0.6f) }) {
        item(key = "arriba") {
            Box(Modifier.fillMaxWidth().height((paso * lugares.renglones - JUNTA_DE_MIX).dp)) {
                orden.forEachIndexed { i, id ->
                    val s = deId[id] ?: return@forEachIndexed
                    val lugar = lugares.las[i]
                    if (i > 0 && (lugar.bottom < fila - 1 || lugar.top > fila + caben)) return@forEachIndexed
                    key(id) { PiezaDelMuro(d, s, lugar.enDp(), grande = i == 0, nombres) }
                }
                PanelDelMuro(d, enfrente, nombres, { nombres = !nombres }, Modifier.enRect { lugares.nombre.enDp() })
                VeloDeArriba(p, 0.6f)
            }
        }
        otrosMixes(x)
    }
}

@Composable
private fun PiezaDelMuro(d: DatosMix, s: Song, lugar: Rect, grande: Boolean, nombres: Boolean) {
    val o = Onix.current
    val e = Onix.inicio
    val donde = animateRectAsState(lugar, tween(480, easing = ASENTAR), label = "muro")
    Box(
        Modifier.zIndex(if (grande) 1f else 0f).enRect { donde.value }.clipToBounds().semantics { contentDescription = "${s.title}, ${s.artist}" }
            .toqueSinOnda({ d.tocar(s) }, { d.menu(s) }),
    ) {
        FotoEnCara(s, if (grande) 280.dp else 160.dp, Modifier.fillMaxSize(), mas = 1f)
        val si by animateFloatAsState(if (grande) 1f else 0f, tween(320), label = "grande")
        val con by animateFloatAsState(if (nombres && !grande) 1f else 0f, tween(250), label = "nombre")
        if (si > 0f) Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().graphicsLayer { alpha = si }
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0f), 0.6f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black.copy(alpha = 0.8f))).padding(start = 12.dp, end = 12.dp, top = 56.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                OnixText(s.title, size = o.text(18), color = e.sobreFoto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                OnixText(s.artist, size = o.text(13), color = e.sobreFoto.copy(alpha = 0.86f), align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
            val suena = d.suena(s)
            Box(Modifier.size(48.dp).clip(CircleShape).background(e.botonFoto).tocableHundido({ d.tocar(s) }, 0.9f), contentAlignment = Alignment.Center) {
                Icon(if (suena) IconosRepro.pausa else IconosRepro.play, if (suena) "Pausar" else "Reproducir", tint = e.sobreBotonFoto, modifier = Modifier.size(24.dp))
            }
        }
        if (con > 0f) OnixText(
            s.title, size = o.text(13), color = e.sobreFoto, weight = FontWeight.SemiBold, maxLines = 2, align = TextAlign.Start, numerosFijos = false, alto = 1.2.em,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().graphicsLayer { alpha = con }
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0f), 0.7f to Color.Black.copy(alpha = 0.8f))).padding(start = 8.dp, end = 8.dp, top = 32.dp, bottom = 8.dp),
        )
    }
}

/** El nombre del mix y sus botones, del color de la que suena. */
@Composable
private fun PanelDelMuro(d: DatosMix, enfrente: Song?, nombres: Boolean, onNombres: () -> Unit, modifier: Modifier) {
    val e = Onix.inicio
    val color by rememberColorDe(enfrente)
    val oscuro = e.oscuro
    val fondo by animateColorAsState(color?.let { aLaLuz(it, oscuro) } ?: e.fondo, tween(500), label = "panel")
    val letra = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.drawBehind { drawRect(Brush.linearGradient(listOf(fondo, lerp(fondo, e.fondo, 0.6f)))) }) {
        val ancho = maxWidth - 24.dp
        Column(Modifier.align(Alignment.BottomStart)) {
            // Con la letra del celular en grande, el nombre baja para que quepan los botones.
            Nombre(d.mix.nombre, "", MedidasTitulo((28 / letra).roundToInt().coerceIn(18, 28), 16, 2), ancho, e.texto, Modifier.padding(start = 12.dp))
            Spacer(Modifier.height(4.dp))
            Row(Modifier.padding(start = 2.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Aleatorio(d.acciones, 44.dp); Guardar(d.acciones, 44.dp); Bajar(d.acciones, 44.dp)
                BotonDeMix(IconosRepro.nombres, if (nombres) "Quitar los nombres" else "Ver los nombres", nombres, 44.dp, onNombres)
            }
        }
    }
}

// ── El ⋮ ──

/** De dónde salió el mix, quiénes salen y cuándo cambia; debajo, lo que se puede hacer con él. */
@Composable
internal fun HojaDeMix(mix: Mix, porQue: PorQueMix, acciones: AccionesMix, onPlayNext: () -> Unit, onCerrar: () -> Unit) = OnixSheet(onDismiss = onCerrar) {
    val o = Onix.current
    val e = Onix.inicio
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            OnixText(mix.nombre, size = o.text(24), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OnixText(porQue.razon, size = o.text(14), color = e.tenue, align = TextAlign.Start, maxLines = 5, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            if (porQue.artistas.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    porQue.artistas.forEach { (nombre, cancion) ->
                        Column(Modifier.weight(1f)) {
                            CaraArtista(nombre, cancion, Modifier.size(64.dp))
                            Spacer(Modifier.height(8.dp))
                            OnixText(nombre, size = o.text(13), color = e.texto, weight = FontWeight.SemiBold, maxLines = 2, align = TextAlign.Start, numerosFijos = false, alto = 1.25.em, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    repeat(3 - porQue.artistas.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(16.dp))
            OnixText("${cuantasConoces(porQue)} ${porQue.cambia}", size = o.text(14), color = e.tenue, align = TextAlign.Start, maxLines = 5, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        val hace: (() -> Unit) -> () -> Unit = { que -> { onCerrar(); que() } }
        OpcionMenu(Icons.Filled.SkipNext, "Que suene después de la que va", hace(onPlayNext))
        OpcionMenu(Icons.AutoMirrored.Outlined.QueueMusic, "Agregar a la cola", hace(acciones.cola))
        if (acciones.faltan > 0 && acciones.avance == null) OpcionMenu(IconosRepro.descargar, if (acciones.faltan == 1) "Descargar la que falta" else "Descargar las ${acciones.faltan} que faltan", hace(acciones.descargar))
        OpcionMenu(if (acciones.guardado) Icons.Filled.Check else Icons.Filled.Add, if (acciones.guardado) "Ya está en tu biblioteca" else "Guardar como playlist", hace(acciones.guardar))
        OpcionMenu(Icons.Outlined.Share, "Compartir", hace(acciones.compartir))
    }
}

internal fun cuantasConoces(p: PorQueMix): String = when {
    p.nuevas == 0 -> "Todas las conoces."
    p.tuyas == 0 -> "Todas son nuevas para ti."
    p.tuyas == 1 && p.nuevas == 1 -> "Una la conoces y la otra es nueva para ti."
    p.nuevas == 1 -> "${p.tuyas} ya las conoces y 1 es nueva para ti."
    p.tuyas == 1 -> "1 ya la conoces y ${p.nuevas} son nuevas para ti."
    else -> "${p.tuyas} ya las conoces y ${p.nuevas} son nuevas para ti."
}
