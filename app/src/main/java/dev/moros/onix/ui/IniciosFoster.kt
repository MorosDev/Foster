package dev.moros.onix.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.Descubrimiento
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.grimorio.Grabado
import dev.moros.onix.grimorio.Grimorio
import dev.moros.onix.grimorio.GrimorioDeHoy
import dev.moros.onix.grimorio.MiniaturaGrimorio
import dev.moros.onix.grimorio.TintasGrimorio
import dev.moros.onix.grimorio.rememberGrabado
import dev.moros.onix.grimorio.rememberGrimorioDeHoy
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CaraInicio
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.LuzClara
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.ResolvedTheme
import dev.moros.onix.theme.aLaLuz
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.paredDe
import dev.moros.onix.theme.sobreLaLuz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Lo de hasta arriba del Inicio en cada cara (ver CaraInicio): «Para ti, hoy» y lo que va detrás de toda la lista. InicioOnix sigue
 * siendo la dueña de los datos y del orden de las secciones; aquí solo se dibuja. Las que llevan hoja viven en InicioTocadiscos.kt, EscenariosDeInicio.kt y
 * HojaDeInicio.kt.
 */

/** Una de las de hoy. En un mix por dentro es una de sus canciones o, si se pasan mixes, un mix con la foto de su primera canción. */
internal class UnaDeHoy(val cancion: Song, val porque: String, val rec: Recomendacion?, val titulo: String = cancion.title, val linea: String = cancion.artist)

/** Lo que mide la pantalla donde se dibuja: en las muestras de Ajustes no es la del celular. */
internal class PantallaInicio(val ancho: Dp, val alto: Dp, val arriba: Dp, val abajo: Dp) {
    /** Las medidas se pensaron para 360 de ancho; más allá de una mano, ya no crecen. */
    val k = (ancho.value / 360f).coerceIn(0.8f, 1.25f)
}

/** «Para ti, hoy» para la cabeza y para el fondo a la vez. El Grimorio, si hay, es la primera. Los mixes por dentro lo usan con sus canciones. */
@Stable
internal class DeHoy(
    val las: List<UnaDeHoy>,
    val grimorio: GrimorioDeHoy?,
    val grabado: ImageBitmap?,
    val estado: PagerState,
    private val puesta: androidx.compose.runtime.MutableIntState,
    val player: PlayerState,
    private val onTocar: (List<Song>, Int) -> Unit,
    private val onMenu: (UnaDeHoy) -> Unit,
    private val onAbrirGrimorio: () -> Unit,
    val pantalla: PantallaInicio,
    /** Todavía pueden llegar: se les guarda su lugar para que lo de abajo no brinque. */
    val esperando: Boolean,
    /** El color de cada portada ya vista, para la pared de Galería. */
    val colores: SnapshotStateMap<Any, State<Color>>,
    /** La misma fila repetida para dar la vuelta: una canción sale varias veces y ya no sirve de clave. */
    private val daVuelta: Boolean = false,
    /** Pone o pausa la página de hoy; null = tocarla solo la abre. */
    private val onSonarGrimorio: (() -> Unit)? = null,
    /** El verso de la página de hoy que está puesto en el reproductor. */
    private val versoPuesto: Int? = null,
) {
    val extra = if (grimorio != null) 1 else 0
    val total = las.size + extra
    private val canciones by lazy { las.map { it.cancion } }
    /** La escogida en las caras que no se deslizan (Con la lista y Muro). */
    var elegida: Int
        get() = puesta.intValue.coerceIn(0, (total - 1).coerceAtLeast(0))
        set(v) { puesta.intValue = v }

    /** A cuántos lugares está de la de enfrente, con decimales mientras se mueve. Se lee al dibujar. */
    fun lugar(i: Int): Float = i - estado.currentPage - estado.currentPageOffsetFraction

    fun esGrimorio(i: Int) = i < extra
    fun cancion(i: Int): Song? = las.getOrNull(i - extra)?.cancion
    fun clave(i: Int): Any = if (daVuelta) i else if (esGrimorio(i)) "grimorio" else las.getOrNull(i - extra)?.cancion?.id ?: i
    fun titulo(i: Int) = if (esGrimorio(i)) grimorio?.artista ?: "Artista del día" else las[i - extra].titulo
    fun linea(i: Int) = if (esGrimorio(i)) versoPuesto?.let { "Verso $it de ${grimorio?.total}" } ?: grimorio?.estado.orEmpty() else las[i - extra].linea
    fun porque(i: Int) = if (esGrimorio(i)) "Grimorio · ${grimorio?.pagina}" else las[i - extra].porque
    fun puesta(i: Int) = if (esGrimorio(i)) versoPuesto != null else player.song != null && player.song.id == cancion(i)?.id
    fun suena(i: Int) = puesta(i) && player.isPlaying

    fun tocar(i: Int) { if (esGrimorio(i)) onAbrirGrimorio() else if (i < total) onTocar(canciones, i - extra) }
    /** El botón de la del Grimorio: antes de que haya página no hay qué poner, solo se abre. */
    fun suenaAlTocar(i: Int) = !esGrimorio(i) || (onSonarGrimorio != null && (grimorio?.total ?: 0) > 0)
    fun sonar(i: Int) { if (esGrimorio(i) && suenaAlTocar(i)) onSonarGrimorio?.invoke() else tocar(i) }
    fun menu(i: Int) { las.getOrNull(i - extra)?.let(onMenu) }
}

@Composable
internal fun rememberLasDeHoy(hoy: List<Descubrimiento>): List<UnaDeHoy> = remember(hoy) { hoy.map { UnaDeHoy(Remotas.registrar(it.rec), it.razon, it.rec) } }

@Composable
internal fun rememberDeHoy(
    las: List<UnaDeHoy>,
    player: PlayerState,
    pantalla: PantallaInicio,
    esperando: Boolean = false,
    onTocar: (List<Song>, Int) -> Unit = { _, _ -> },
    onMenu: (Recomendacion) -> Unit = {},
    onAbrirGrimorio: (() -> Unit)? = {},
    onSonarGrimorio: (() -> Unit)? = {},
    versoPuesto: Int? = null,
): DeHoy {
    val extra = if (onAbrirGrimorio != null) 1 else 0
    val grimorio = if (onAbrirGrimorio != null) rememberGrimorioDeHoy() else null
    val grabado = if (grimorio != null) rememberGrabado(grimorio.artista, Grimorio.hoy()) else null
    val cuantas by rememberUpdatedState(las.size + extra)
    // En una muestra, una canción: con el Grimorio enfrente todas se verían del mismo color.
    val estado = rememberPagerState(if (LocalEnMuestra.current) extra else 0) { cuantas }
    val puesta = rememberSaveable { mutableIntStateOf(extra) }
    val colores = remember { mutableStateMapOf<Any, State<Color>>() }
    // Lo que se hace al tocar cambia con cada canción; el fondo no tiene por qué volverse a dibujar por eso.
    val tocar by rememberUpdatedState(onTocar)
    val menu by rememberUpdatedState(onMenu)
    val abrir by rememberUpdatedState(onAbrirGrimorio)
    val sonar by rememberUpdatedState(onSonarGrimorio)
    return remember(las, grimorio?.artista, grimorio?.pagina, grimorio?.estado, grabado, player.song?.id, player.isPlaying, pantalla, esperando, onSonarGrimorio != null, versoPuesto) {
        DeHoy(las, grimorio, grabado, estado, puesta, player, { l, i -> tocar(l, i) }, { una -> una.rec?.let { menu(it) } }, { abrir?.invoke() }, pantalla, esperando, colores,
            onSonarGrimorio = if (onSonarGrimorio != null) ({ sonar?.invoke() }) else null, versoPuesto = versoPuesto)
    }
}

/** El tema tal cual, para lo que va encima de una foto y necesita su propio fondo; null = no se ha cambiado. */
internal val LocalTemaSinVelo = staticCompositionLocalOf<ResolvedTheme?> { null }

/** Los colores y el molde de una cara. Donde el fondo lo pone la portada, las tarjetas son un velo ([sobreLaLuz]). */
@Composable
internal fun ConCara(cara: CaraInicio, contenido: @Composable () -> Unit) {
    if (cara == CaraInicio.DISCO) return contenido()
    val o = Onix.current
    val tema = remember(o, cara) {
        val base = o.base.sobreLaLuz()
        o.copy(base = base, palette = base.colores, coverRadius = if (moldeDe(cara).esquina < 1f) 0.dp else o.coverRadius)
    }
    CompositionLocalProvider(LocalMoldeInicio provides remember(cara) { moldeDe(cara) }, LocalTemaSinVelo provides o) { ConTema(tema, contenido) }
}

/** Los colores de una pantalla que lleva detrás el color de una portada. Lo que se abra encima (hojas, ventanas) sigue con los del tema. */
@Composable
internal fun ConVelo(contenido: @Composable () -> Unit) {
    val o = Onix.current
    val tema = remember(o) { o.base.sobreLaLuz().let { o.copy(base = it, palette = it.colores) } }
    CompositionLocalProvider(LocalTemaSinVelo provides o) { ConTema(tema, contenido) }
}

/** Le da a la lista su hoja, con el tono de lo que haya enfrente. En las caras que no la llevan no hace nada. */
@Composable
internal fun ConHoja(cara: CaraInicio, h: DeHoy?, lista: LazyListState? = null, contenido: @Composable () -> Unit) {
    if (!cara.conHoja || h == null) return contenido()
    val oscuro = Onix.inicio.oscuro
    val hoja = remember(oscuro, cara) {
        val nueva = if (cara == CaraInicio.TOCADISCOS) HojaDeInicio(oscuro) else HojaDeInicio(oscuro, viva = true, esquina = ESQUINA_GRANDE, entera = cara == CaraInicio.ASOMA)
        nueva.also { it.cual = h; it.lista = lista }
    }
    SideEffect { hoja.cual = h; hoja.lista = lista }
    // Las muestras de Ajustes no traen lista.
    if (lista != null) HojaALaVista.Es(hoja)
    CompositionLocalProvider(LocalHojaDeInicio provides hoja, content = contenido)
}

/** Lo último que enseñó el Inicio: con eso se pintan sus muestras en Ajustes, sin volver a armarlo. */
internal object LoDelInicio {
    var hoy: List<Descubrimiento> = emptyList()
        private set
    var accesos: List<Acceso> = emptyList()
        private set
    var mixes: List<Mix> = emptyList()
        private set
    var perfil: Perfil = Perfil()
        private set

    fun guardar(hoy: List<Descubrimiento>, accesos: List<Acceso>, mixes: List<Mix>, perfil: Perfil) {
        this.hoy = hoy; this.accesos = accesos; this.mixes = mixes; this.perfil = perfil
    }
}

// ── Lo que comparten ──

/** Compone la de enfrente y [lejos] a cada lado; las demás no existen. La de la izquierda va encima, como pide [fundido]. */
@Composable
internal fun Cerca(h: DeHoy, lejos: Int, contenido: @Composable (Int) -> Unit) {
    val en by remember(h.estado) { derivedStateOf { h.estado.currentPage } }
    for (i in (en - lejos).coerceAtLeast(0)..(en + lejos).coerceAtMost(h.total - 1)) key(h.clave(i)) { contenido(i) }
}

/** La foto de una de las de hoy; la del Grimorio es el grabado de su artista sobre vino. */
@Composable
private fun FotoDeHoy(h: DeHoy, i: Int, lado: Dp, modifier: Modifier) {
    if (h.esGrimorio(i)) {
        Box(modifier.background(TintasGrimorio.vino)) { Grabado(h.grabado, TintasGrimorio.hueso.copy(alpha = 0.86f), null, Modifier.fillMaxSize()) }
    } else {
        Box(modifier.background(Onix.inicio.linea)) { ImagenSuave(rememberArtwork(h.cancion(i)?.uri, lado), Modifier.fillMaxSize()) }
    }
}

/** La foto encuadrada en la cara, para un lugar que no es cuadrado. */
@Composable
internal fun FotoEncuadrada(h: DeHoy, i: Int, lado: Dp, holgura: Dp, modifier: Modifier) {
    if (h.esGrimorio(i)) {
        FotoDeHoy(h, i, lado, Modifier.background(TintasGrimorio.vino).cubriendo(1f, holgura).then(modifier))
    } else {
        val uri = h.cancion(i)?.uri
        val arte = rememberArtwork(uri, lado)
        val centro = rememberCentro(uri)
        ImagenSuave(arte, Modifier.cubriendo(arte?.let { it.width.toFloat() / it.height } ?: 1f, holgura, centro).then(modifier))
    }
}

/** Las manchas ya hechas: al regresar al Inicio salen de una, sin volver a sacar la cuenta. */
private val MANCHAS = android.util.LruCache<String, ImageBitmap>(16)

/** La portada vuelta manchas de su color y con un tope de luz ([aLaLuz], [luzClaraDe]), para poder escribir encima sea cual sea. */
@Composable
internal fun rememberManchas(song: Song?): ImageBitmap? {
    val e = Onix.inicio
    val oscuro = e.oscuro
    val chica = rememberArtwork(song?.uri, 48.dp)
    val clave = "${song?.uri}${e.fondo}"
    val hechas by produceState(MANCHAS.get(clave), chica, clave) {
        val ya = MANCHAS.get(clave)
        value = ya
        val img = chica
        if (ya == null && img != null) value = withContext(Dispatchers.Default) {
            runCatching { if (oscuro) difumina(img.asAndroidBitmap(), 9) { aLaLuz(it, true) }.asImageBitmap() else luzClaraDe(img, LuzClara.PANTALLA, e.fondo) }.getOrNull()
        }?.also { MANCHAS.put(clave, it) }
    }
    return hechas
}

@Composable
internal fun Manchas(h: DeHoy, i: Int, modifier: Modifier) {
    val oscuro = Onix.inicio.oscuro
    if (h.esGrimorio(i)) {
        val vino = aLaLuz(TintasGrimorio.vino, oscuro)
        Box(modifier.background(Brush.verticalGradient(0f to vino, 1f to lerp(vino, Onix.inicio.fondo, 0.6f))))
    } else {
        ImagenSuave(rememberManchas(h.cancion(i)), modifier)
    }
}

/**
 * De una a otra con la nueva encima y la de antes entera debajo. Con un Crossfade las dos van a medias y a mitad del cambio se
 * transparentaba el fondo.
 */
@Composable
internal fun <T> CambioEncima(cual: T, ms: Int, modifier: Modifier, contenido: @Composable (T) -> Unit) {
    var debajo by remember { mutableStateOf(cual) }
    val entra = remember(cual) { Animatable(if (cual == debajo) 1f else 0f) }
    LaunchedEffect(cual) { entra.animateTo(1f, tween(ms)); debajo = cual }
    Box(modifier) {
        if (debajo != cual) key(debajo) { contenido(debajo) }
        key(cual) { Box(Modifier.fillMaxSize().graphicsLayer { alpha = entra.value }) { contenido(cual) } }
    }
}

/** De lo que se tiñe lo que va sobre una foto: negro en los temas oscuros y blanco en los claros, para que las letras sean las del tema. */
@Composable
internal fun velo(): Color = if (Onix.inicio.oscuro) Color.Black else Color.White

/** Detrás de la hora, el logo y tu foto, que van encima de la portada. */
@Composable
internal fun VeloDeArriba(pantalla: PantallaInicio, fuerza: Float = 0.55f) {
    val v = velo()
    Box(Modifier.fillMaxWidth().height(pantalla.arriba + 96.dp).background(Brush.verticalGradient(0f to v.copy(alpha = fuerza), 0.45f to v.copy(alpha = fuerza * 0.7f), 1f to v.copy(alpha = 0f))))
}

/** El logo y tu foto. El aviso de que no hay internet va con los colores de siempre: es una tarjeta, no parte del fondo. */
@Composable
internal fun Arriba(perfil: Perfil, pantalla: PantallaInicio, margen: Dp = 16.dp) {
    Column(Modifier.padding(top = pantalla.arriba)) {
        FirmaInicio(perfil, onBuscar = null, margen = margen)
        if (!LocalEnMuestra.current) ConTema(LocalTemaSinVelo.current ?: Onix.current) { AvisoConexion() }
    }
}

/** El alto de unos renglones, que crece con el tamaño de letra del celular. */
@Composable
internal fun renglones(sp: Int): Dp = with(LocalDensity.current) { sp.sp.toDp() }

@Composable
internal fun BotonPlay(h: DeHoy, i: Int, modifier: Modifier = Modifier, lado: Dp = 56.dp) {
    if (h.total == 0) return
    val e = Onix.inicio
    Box(modifier.size(lado).clip(CircleShape).background(e.principal).tocableHundido({ h.sonar(i) }, 0.9f), contentAlignment = Alignment.Center) {
        val abre = !h.suenaAlTocar(i)
        Icon(
            if (abre) IconosAjustes.grimorio else if (h.suena(i)) IconosRepro.pausa else IconosRepro.play,
            if (abre) "Abrir el Grimorio" else if (h.suena(i)) "Pausar" else "Escuchar",
            tint = e.sobrePrincipal, modifier = Modifier.size(lado * 0.46f),
        )
    }
}

/** Lo que dice cada diseño de la de enfrente: el tamaño de su título y cómo va acomodado. */
internal class Escrito(val titulo: MedidasTitulo, val ancho: Dp, val alto: Dp, val antes: String? = null, val renglon: Float = 1.12f, val renglonesDeLinea: Int = 1)

/** El título, de quién es y por qué sale. Al deslizar se va uno y entra el otro; el alto no cambia aunque un título ocupe dos renglones. */
@Composable
internal fun TextoDeHoy(h: DeHoy, t: Escrito, modifier: Modifier = Modifier, donde: Alignment = Alignment.BottomStart) {
    val o = Onix.current
    val e = Onix.inicio
    val linea = if (t.titulo.centrado) TextAlign.Center else TextAlign.Start
    val anchoPx = with(LocalDensity.current) { t.ancho.roundToPx() }
    Box(modifier.width(t.ancho).height(t.alto)) {
        Cerca(h, 1) { i ->
            Column(Modifier.align(donde).graphicsLayer {
                val d = h.lugar(i)
                alpha = (1f - 2f * abs(d)).coerceIn(0f, 1f)
                translationX = d * 56.dp.toPx()
            }) {
                t.antes?.let {
                    OnixText(it, size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, align = linea, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                }
                val titulo = h.titulo(i)
                OnixText(
                    titulo, size = o.text(rememberTamanoDeTitulo(titulo, t.titulo, anchoPx, FontWeight.Bold)), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                    maxLines = 2, align = linea, numerosFijos = false, alto = t.renglon.em, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                OnixText(h.linea(i), size = o.text(t.titulo.artista), color = e.texto, weight = FontWeight.Medium, maxLines = t.renglonesDeLinea, align = linea, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(2.dp))
                if (h.porque(i).isNotBlank()) OnixText(h.porque(i), size = o.text(13), color = e.tenue, align = linea, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * Donde se desliza y se toca, por detrás de los botones. No dibuja nada: las fotos leen su lugar de [DeHoy.lugar]. [paso] = cuánto camina
 * el dedo para llegar a la de al lado, y [alTocar] dice a cuál se le tocó según dónde (−1 la de antes, 0 la de enfrente, 1 la que sigue). [frena] = cómo se
 * acomoda al soltar; null = como siempre, de una en una.
 */
@Composable
internal fun Gestos(h: DeHoy, paso: Dp, modifier: Modifier, frena: TargetedFlingBehavior? = null, alTocar: (x: Dp, y: Dp) -> Int = { _, _ -> 0 }) {
    val alcance = rememberCoroutineScope()
    val ahora by rememberUpdatedState(h)
    val cual by rememberUpdatedState(alTocar)
    val en by remember(h.estado) { derivedStateOf { h.estado.currentPage } }
    if (h.total == 0) return
    HorizontalPager(
        h.estado,
        modifier.semantics {
            contentDescription = "${h.titulo(en.coerceAtMost(h.total - 1))}, ${h.linea(en.coerceAtMost(h.total - 1))}. ${en + 1} de ${h.total}"
            onClick { h.tocar(en); true }
        }.pointerInput(Unit) {
            detectTapGestures(
                onTap = { p ->
                    val va = ahora.estado.currentPage + cual(p.x.toDp(), p.y.toDp())
                    if (va == ahora.estado.currentPage) ahora.tocar(va)
                    else if (va in 0 until ahora.total) alcance.launch { if (frena == null) ahora.estado.animateScrollToPage(va) else ahora.estado.recorreHasta(va) }
                },
                onLongPress = { p -> if (cual(p.x.toDp(), p.y.toDp()) == 0) ahora.menu(ahora.estado.currentPage) },
            )
        },
        pageSize = PageSize.Fixed(paso),
        flingBehavior = frena ?: PagerDefaults.flingBehavior(h.estado),
        // Sin este aire la última nunca llegaría a quedar enfrente.
        contentPadding = PaddingValues(end = (h.pantalla.ancho - paso).coerceAtLeast(0.dp)),
        key = { h.clave(it) },
    ) { Box(Modifier.fillMaxSize()) }
}

// ── Lo de hasta atrás ──

/** Lo que va detrás de toda la lista y se queda quieto al bajar. [baja] = cuánto se ha bajado (se lee al dibujar). */
@Composable
internal fun FondoDeInicio(cara: CaraInicio, h: DeHoy, baja: () -> Dp) {
    val e = Onix.inicio
    when (cara) {
        CaraInicio.DISCO -> Unit
        CaraInicio.TOCADISCOS, CaraInicio.RENDIJAS, CaraInicio.FRENTE, CaraInicio.GRUPO, CaraInicio.ASOMA, CaraInicio.MAZO -> LocalHojaDeInicio.current?.let { FondoConHoja(h, it, baja) }
        CaraInicio.SANGRE, CaraInicio.PASILLO -> Box(Modifier.fillMaxSize().background(e.fondo)) {
            Cerca(h, 1) { i -> Manchas(h, i, Modifier.fillMaxSize().zIndex(-i.toFloat()).graphicsLayer { alpha = fundido(h.lugar(i)) }) }
        }
        CaraInicio.LISTA, CaraInicio.MURO -> Box(Modifier.fillMaxSize().background(e.fondo)) {
            // El Muro ya trae mucho color arriba: aquí va a medias.
            if (h.total > 0) CambioEncima(h.elegida, 500, Modifier.fillMaxSize().graphicsLayer { alpha = if (cara == CaraInicio.MURO) 0.6f else 1f }) { i ->
                if (i < h.total) Manchas(h, i, Modifier.fillMaxSize())
            }
        }
        CaraInicio.GALERIA -> {
            Cerca(h, 1) { i -> ColorDeUna(h, i) }
            val oscuro = e.oscuro
            val sin = remember(oscuro) { paredDe(null, oscuro) }
            Box(Modifier.fillMaxSize().drawBehind {
                val en = h.estado.currentPage
                val f = h.estado.currentPageOffsetFraction
                val a = h.colores[h.clave(en)]?.value ?: sin
                val b = h.colores[h.clave(if (f < 0f) en - 1 else en + 1)]?.value ?: a
                drawRect(lerp(a, b, abs(f).coerceIn(0f, 1f)))
            })
        }
        CaraInicio.FOTO -> FondoFotoCompleta(h, zonaDeFoto(h.pantalla) - 40.dp - renglones(ALTO_FOTO) - 24.dp, baja)
    }
}

/** Anota de qué color queda la pared con esta portada. */
@Composable
private fun ColorDeUna(h: DeHoy, i: Int) {
    val oscuro = Onix.inicio.oscuro
    val chica = rememberArtwork(h.cancion(i)?.uri, 48.dp)
    val de by produceState<Color?>(null, chica, h.esGrimorio(i)) {
        value = if (h.esGrimorio(i)) TintasGrimorio.cera else chica?.let { withContext(Dispatchers.Default) { colorDominante(it) } }
    }
    val pared = animateColorAsState(paredDe(de, oscuro), tween(500), label = "pared")
    SideEffect { h.colores[h.clave(i)] = pared }
}

/** La portada llena la pantalla; [desde] donde hay algo escrito se vuelve manchas, y al bajar la lista se vuelve toda. */
@Composable
internal fun FondoFotoCompleta(h: DeHoy, desde: Dp, baja: () -> Dp) {
    val e = Onix.inicio
    val v = velo()
    fun ida() = ((baja().value - 24f) / 320f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().background(e.fondo).clipToBounds()) {
        Cerca(h, 1) { i ->
            Box(Modifier.fillMaxSize().zIndex(-i.toFloat()).graphicsLayer {
                // Con las manchas encima de todo ya no se ve.
                alpha = if (ida() >= 1f) 0f else fundido(h.lugar(i))
            }) {
                FotoEncuadrada(h, i, 480.dp, HOLGURA_FOTO, Modifier.graphicsLayer { translationX = h.lugar(i).coerceIn(-1f, 1f) * HOLGURA_FOTO.toPx() })
            }
        }
        // En su propia capa para poder deshacerles la orilla de arriba.
        Box(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                val y = desde.toPx() + (-120.dp.toPx() - desde.toPx()) * ida()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.6f to Color.Black.copy(alpha = 0.8f), 1f to Color.Black, startY = y, endY = y + 120.dp.toPx()), blendMode = BlendMode.DstIn)
            },
        ) { Cerca(h, 1) { i -> Manchas(h, i, Modifier.fillMaxSize().zIndex(-i.toFloat()).graphicsLayer { alpha = fundido(h.lugar(i)) }) } }
        Box(Modifier.fillMaxWidth().height(h.pantalla.arriba + 96.dp).graphicsLayer { alpha = 1f - ida() }) { VeloDeArriba(h.pantalla) }
        Box(Modifier.fillMaxSize().drawBehind {
            val y = desde.toPx()
            drawRect(Brush.verticalGradient(0f to v.copy(alpha = 0f), 1f to v.copy(alpha = 0.16f), startY = y, endY = size.height))
        })
    }
}

// ── La cabeza de cada una ──

/** «Para ti, hoy» con el saludo. Es la primera pieza de la lista, así que se va al bajar. */
@Composable
internal fun CabezaDeInicio(cara: CaraInicio, h: DeHoy, perfil: Perfil) {
    when (cara) {
        CaraInicio.DISCO -> Unit
        CaraInicio.TOCADISCOS -> CabezaTocadiscos(h, perfil)
        CaraInicio.RENDIJAS -> CabezaRendijas(h, perfil)
        CaraInicio.FRENTE -> CabezaFrente(h, perfil)
        CaraInicio.GRUPO -> CabezaGrupo(h, perfil)
        CaraInicio.ASOMA -> CabezaAsoma(h, perfil)
        CaraInicio.MAZO -> CabezaMazo(h, perfil)
        CaraInicio.SANGRE -> CabezaSangre(h, perfil)
        CaraInicio.FOTO -> CabezaFoto(h, perfil)
        CaraInicio.PASILLO -> CabezaPasillo(h, perfil)
        CaraInicio.GALERIA -> CabezaGaleria(h, perfil)
        CaraInicio.LISTA -> CabezaLista(h, perfil)
        CaraInicio.MURO -> CabezaMuro(h, perfil)
    }
}

// A sangre

private const val ALTO_SANGRE = 144

@Composable
private fun CabezaSangre(h: DeHoy, perfil: Perfil) {
    val p = h.pantalla
    val foto = min(p.ancho * 1.2f, p.alto * 0.58f)
    val alto = renglones(ALTO_SANGRE)
    val v = velo()
    // El título empieza sobre la foto: ahí ya va deshaciéndose en su color.
    val texto = foto + 32.dp
    Box(Modifier.fillMaxWidth()) {
        FotoASangre(h, foto)
        VeloDeArriba(p)
        Box(Modifier.fillMaxWidth().padding(top = foto - alto).height(alto + 32.dp).background(Brush.verticalGradient(0f to v.copy(alpha = 0f), 0.5f to v.copy(alpha = 0.3f), 1f to v.copy(alpha = 0f))))
        Gestos(h, p.ancho, Modifier.fillMaxWidth().height(texto))
        Arriba(perfil, p)
        Column(Modifier.padding(top = texto - alto)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
                TextoDeHoy(h, Escrito(MedidasTitulo(32, 22, 2), p.ancho - 104.dp, alto, antes = rememberSaludo(perfil).completo))
                Spacer(Modifier.weight(1f))
                BotonPlay(h, h.enfrente())
            }
            // Sin internet queda solo el Grimorio: no hay nada que escoger.
            if (h.total > 1 || h.esperando) {
                Spacer(Modifier.height(16.dp))
                TiraDeHoy(h)
            }
        }
    }
}

/** La foto de orilla a orilla que se deshace abajo. Se desliza con [Gestos], que va encima. */
@Composable
internal fun FotoASangre(h: DeHoy, alto: Dp) {
    Box(
        Modifier.fillMaxWidth().height(alto).clipToBounds().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0.52f to Color.Black, 0.78f to Color.Black.copy(alpha = 0.45f), 0.98f to Color.Transparent), blendMode = BlendMode.DstIn)
        },
    ) {
        Cerca(h, 1) { i ->
            Box(Modifier.fillMaxSize().graphicsLayer {
                val d = h.lugar(i)
                if (abs(d) >= 1f) alpha = 0f
                translationX = d * size.width
                clip = true
            }) {
                // La imagen camina más despacio que su marco.
                FotoEncuadrada(h, i, 400.dp, 0.dp, Modifier.graphicsLayer { translationX = -h.lugar(i).coerceIn(-1f, 1f) * 0.3f * size.width })
            }
        }
    }
}

/** La página de enfrente como estado: solo recompone al cambiar, no con cada pixel. */
@Composable
internal fun DeHoy.enfrente(): Int {
    val en by remember(estado) { derivedStateOf { estado.currentPage } }
    return en.coerceIn(0, (total - 1).coerceAtLeast(0))
}

/** El Grimorio y las diez: el lugar que se guarda mientras llegan. */
internal const val LUGARES = 11
/** Con menos, cada una sería más alta que su tira. */
private const val POCAS = 7

/** Todas las de hoy en chiquito; la de enfrente sobresale. */
@Composable
private fun TiraDeHoy(h: DeHoy) {
    val alcance = rememberCoroutineScope()
    val en = h.enfrente()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until if (h.esperando) LUGARES else maxOf(h.total, POCAS)) {
            if (i >= h.total) { Spacer(Modifier.weight(1f)); continue }
            val si by animateFloatAsState(if (i == en) 1f else 0f, tween(250), label = "enTira")
            Box(
                Modifier.weight(1f).zIndex(if (i == en) 1f else 0f).height(48.dp).semantics { contentDescription = h.titulo(i) }
                    .clickableSinOnda { alcance.launch { h.estado.animateScrollToPage(i) } },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().layout { m, c ->
                    val pieza = m.measure(Constraints.fixed(c.maxWidth, c.maxWidth))
                    layout(pieza.width, pieza.height) { pieza.place(0, 0) }
                }.graphicsLayer {
                    alpha = 0.62f + 0.38f * si
                    scaleX = 1f + 0.18f * si; scaleY = scaleX
                    translationY = -6.dp.toPx() * si
                    shape = RoundedCornerShape(4.dp); clip = true
                }) {
                    if (h.esGrimorio(i)) MiniaturaGrimorio(Modifier.fillMaxSize()) else ImagenSuave(rememberArtwork(h.cancion(i)?.uri, 64.dp), Modifier.fillMaxSize())
                }
            }
        }
    }
}

// Foto completa

private const val ALTO_FOTO = 168

/** Lo que mide la cabeza: hasta donde quepan debajo los accesos y la barra. */
private fun zonaDeFoto(p: PantallaInicio): Dp = (p.alto - p.abajo - 64.dp).coerceIn(400.dp, 720.dp)

@Composable
private fun CabezaFoto(h: DeHoy, perfil: Perfil) {
    val p = h.pantalla
    Box(Modifier.fillMaxWidth().height(zonaDeFoto(p))) {
        Gestos(h, p.ancho, Modifier.fillMaxSize())
        Arriba(perfil, p)
        Column(Modifier.align(Alignment.BottomStart)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
                TextoDeHoy(h, Escrito(MedidasTitulo(42, 26, 2, artista = 18), p.ancho - 104.dp, renglones(ALTO_FOTO), antes = rememberSaludo(perfil).completo, renglon = 1.04f))
                Spacer(Modifier.weight(1f))
                BotonPlay(h, h.enfrente())
            }
            if (h.total > 1 || h.esperando) Rayitas(h) else Spacer(Modifier.height(24.dp))
        }
    }
}

/** Cuántas son y en cuál vas. */
@Composable
private fun Rayitas(h: DeHoy) {
    val e = Onix.inicio
    val en = h.enfrente()
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until if (h.esperando) LUGARES else h.total) {
            val si by animateFloatAsState(if (i == en) 1f else 0.34f, tween(250), label = "raya")
            Box(Modifier.weight(1f).height(3.dp).graphicsLayer { alpha = if (i < h.total) si else 0f }.background(e.texto, RoundedCornerShape(2.dp)))
        }
    }
}

// Pasillo

private const val ALTO_PASILLO = 104

@Composable
private fun CabezaPasillo(h: DeHoy, perfil: Perfil) {
    val o = Onix.current
    val e = Onix.inicio
    val p = h.pantalla
    val s = rememberSaludo(perfil)
    val alto = renglones(ALTO_PASILLO)
    Column(Modifier.fillMaxWidth()) {
        Arriba(perfil, p)
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) {
            OnixText(s.completo, size = o.text(24), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(s.fecha, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(24.dp))
        FilaEnPasillo(h, min(216.dp * p.k, p.alto * 0.36f), alto) {
            TextoDeHoy(h, Escrito(MedidasTitulo(27, 18, 1, centrado = true), p.ancho - 48.dp, alto), donde = Alignment.Center)
            Spacer(Modifier.height(16.dp))
            BotonPlay(h, h.enfrente())
        }
    }
}

/** Las portadas paradas en fila con su reflejo y, debajo, lo de la de enfrente ([escrito] = lo que mide lo que también se desliza). */
@Composable
internal fun FilaEnPasillo(h: DeHoy, lado: Dp, escrito: Dp, debajo: @Composable () -> Unit) {
    val p = h.pantalla
    val altoCartas = lado * 1.25f + 8.dp
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        Box(Modifier.fillMaxWidth().height(altoCartas)) {
            Cerca(h, 2) { i ->
                val en = h.estado
                val cerca by remember(i, en) { derivedStateOf { abs(i - en.currentPage) } }
                Column(Modifier.align(Alignment.TopCenter).zIndex(-cerca.toFloat()).size(lado, altoCartas).graphicsLayer {
                    val d = h.lugar(i)
                    enPasillo(d, lado.value / LADO_PASILLO, (lado / altoCartas) / 2f)
                    alpha = ((2.5f - abs(d)) * 2f).coerceIn(0f, 1f)
                }) {
                    FotoDeHoy(h, i, 240.dp, Modifier.size(lado).clip(RoundedCornerShape(10.dp)))
                    Spacer(Modifier.height(8.dp))
                    Reflejo(lado) { FotoDeHoy(h, i, 240.dp, Modifier.fillMaxSize()) }
                }
            }
        }
        Gestos(h, lado * 0.78f, Modifier.fillMaxWidth().height(lado + 24.dp + escrito)) { x, _ ->
            if (x < (p.ancho - lado) / 2) -1 else if (x > (p.ancho + lado) / 2) 1 else 0
        }
        // Lo escrito se sube al reflejo, que ahí ya casi no se ve.
        Column(Modifier.fillMaxWidth().padding(top = lado + 24.dp), horizontalAlignment = Alignment.CenterHorizontally) { debajo() }
    }
}

// Galería

internal val MARGEN_DE_PARED = 32.dp
private const val ALTO_GALERIA = 108

@Composable
private fun CabezaGaleria(h: DeHoy, perfil: Perfil) {
    val o = Onix.current
    val e = Onix.inicio
    val p = h.pantalla
    val lado = min(264.dp * p.k, p.alto * 0.42f)
    val u = lado / 264f
    val alto = renglones(ALTO_GALERIA)
    Column(Modifier.fillMaxWidth()) {
        Arriba(perfil, p, margen = MARGEN_DE_PARED)
        OnixText(rememberSaludo(perfil).completo, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false,
            modifier = Modifier.fillMaxWidth().padding(horizontal = MARGEN_DE_PARED).padding(top = 8.dp, bottom = 16.dp))
        Box(Modifier.fillMaxWidth()) {
            Cerca(h, 1) { i ->
                val forma = RoundedCornerShape(3.dp)
                Box(Modifier.zIndex(-i.toFloat()).padding(start = MARGEN_DE_PARED).size(lado).graphicsLayer {
                    val d = h.lugar(i)
                    val c = d.coerceIn(-1f, 1f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = ((if (c > 0f) c * 280f else c * 216f) + (d - c) * 170f) * u.toPx()
                    translationY = abs(c) * (if (c > 0f) 40f else 92f) * u.toPx()
                    scaleX = 1f - 0.5f * abs(c); scaleY = scaleX
                    alpha = (2f - abs(d)).coerceIn(0f, 1f)
                }.shadow(16.dp, forma, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.6f)).clip(forma)) {
                    FotoDeHoy(h, i, 280.dp, Modifier.fillMaxSize())
                }
            }
            Gestos(h, 280.dp * u.value, Modifier.fillMaxWidth().height(lado + 24.dp + alto)) { x, _ -> if (x > MARGEN_DE_PARED + lado) 1 else 0 }
            Row(Modifier.fillMaxWidth().padding(top = lado + 24.dp).padding(horizontal = MARGEN_DE_PARED), verticalAlignment = Alignment.Top) {
                TextoDeHoy(h, Escrito(MedidasTitulo(26, 20, 2), p.ancho - MARGEN_DE_PARED * 2 - 72.dp, alto), donde = Alignment.TopStart)
                Spacer(Modifier.weight(1f))
                BotonPlay(h, h.enfrente())
            }
        }
    }
}

// Con la lista

/** Cuántas se ven sin pedir las demás. */
private const val A_LA_VISTA = 5

@Composable
private fun CabezaLista(h: DeHoy, perfil: Perfil) {
    val o = Onix.current
    val e = Onix.inicio
    val p = h.pantalla
    val foto = 304.dp * p.k
    var todas by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(foto).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0.4f to Color.Black, 0.94f to Color.Transparent), blendMode = BlendMode.DstIn)
        }) {
            // Es más ancha que alta: de una portada cuadrada se queda la parte de arriba, donde suelen ir las caras.
            if (h.total > 0) CambioEncima(h.elegida, 400, Modifier.fillMaxSize()) { i ->
                if (i < h.total) FotoDeHoy(h, i, 400.dp, Modifier.fillMaxWidth().layout { m, c ->
                    val pieza = m.measure(Constraints.fixed(c.maxWidth, c.maxWidth))
                    layout(c.maxWidth, c.maxHeight) { pieza.place(0, ((c.maxHeight - pieza.height) * 0.24f).roundToInt()) }
                })
            }
        }
        VeloDeArriba(p)
        val v = velo()
        // En claro la tinta es negra: detrás del saludo, una portada oscura necesita más velo que una clara en oscuro.
        val (medio, bajo) = if (e.oscuro) 0.5f to 0.34f else 0.8f to 0.6f
        Box(Modifier.fillMaxWidth().padding(top = foto * 0.3f).height(foto * 0.7f).background(Brush.verticalGradient(0f to v.copy(alpha = 0f), 0.4f to v.copy(alpha = medio), 0.7f to v.copy(alpha = bajo), 1f to v.copy(alpha = 0f))))
        Column {
            Arriba(perfil, p)
            Spacer(Modifier.height((foto * 0.58f - p.arriba - 56.dp).coerceAtLeast(16.dp)))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    OnixText(rememberSaludo(perfil).completo, size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                    OnixText("Lo de hoy", size = o.text(30), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                }
                // Con el Grimorio en la foto también pone música: él ya tiene su renglón.
                val i = h.elegida.coerceAtLeast(h.extra)
                if (i < h.total) BotonPlay(h, i)
            }
            Spacer(Modifier.height(16.dp))
            val cuantas = if (h.las.isEmpty() && h.esperando) A_LA_VISTA else h.total.coerceAtMost(A_LA_VISTA)
            for (i in 0 until cuantas) if (i < h.total) key(h.clave(i)) { FilaDeHoy(h, i) } else FilaVacia()
            val otras = h.total - A_LA_VISTA
            AnimatedVisibility(todas && otras > 0, enter = expandVertically(tween(320, easing = ASENTAR)) + fadeIn(tween(320)), exit = shrinkVertically(tween(260)) + fadeOut(tween(160))) {
                Column { for (i in A_LA_VISTA until h.total) key(h.clave(i)) { FilaDeHoy(h, i) } }
            }
            if (otras > 0 || h.esperando) Box(Modifier.height(48.dp).clickableSinOnda { todas = !todas }.padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (otras > 0) OnixText(if (todas) "Ver menos" else if (otras == 1) "Ver la otra" else "Ver las otras $otras", size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
            }
        }
    }
}

/** Una de hoy en renglón: tocarla la pone a sonar y sube su foto. */
@Composable
private fun FilaDeHoy(h: DeHoy, i: Int) {
    val o = Onix.current
    val e = Onix.inicio
    val grimorio = h.esGrimorio(i)
    val si by animateFloatAsState(if (i == h.elegida) 1f else 0f, tween(250), label = "elegida")
    Row(
        Modifier.fillMaxWidth().height(56.dp).drawBehind { drawRect(e.texto.copy(alpha = 0.1f * si)) }
            .toqueSinOnda({ if (!grimorio) h.elegida = i; h.tocar(i) }, { h.menu(i) }).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FotoDeHoy(h, i, 64.dp, Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(if (grimorio) "Grimorio: ${h.titulo(i)}" else h.titulo(i), size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(if (grimorio) "${h.grimorio?.pagina} · ${h.linea(i)}" else h.linea(i), size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        if (h.puesta(i)) {
            Spacer(Modifier.width(12.dp))
            BarritasSonando(h.player.isPlaying, color = Onix.inicio.texto)
        }
    }
}

@Composable
private fun FilaVacia() = Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    val e = Onix.inicio
    Box(Modifier.size(44.dp).background(e.tarjeta, RoundedCornerShape(6.dp)))
    Spacer(Modifier.width(12.dp))
    Box(Modifier.size(144.dp, 12.dp).background(e.tarjeta, RoundedCornerShape(6.dp)))
}

// Muro

/** Dónde va cada pieza del muro, en cuadros de un tercio del ancho. La primera de [las] es la grande. */
internal class LugaresDelMuro(val las: List<Rect>, val grimorio: Rect, val renglones: Float)

/** Con las diez quedan cinco renglones llenos. Si hoy son menos, las de cada orilla se estiran: un muro no lleva huecos. */
internal fun lugaresDelMuro(cuantas: Int): LugaresDelMuro {
    val n = cuantas.coerceIn(1, MAXIMO_DEL_MURO)
    val arriba = (n - 1).coerceAtMost(3)
    val lado = (n - 1 - arriba).coerceAtMost(3)
    val abajo = n - 1 - arriba - lado
    val y = if (arriba > 0) 1f else 0f
    val ancho = if (lado > 0) 2f else 3f
    return LugaresDelMuro(
        listOf(Rect(0f, y, ancho, y + 2f)) +
            List(arriba) { Rect(3f * it / arriba, 0f, 3f * (it + 1) / arriba, 1f) } +
            List(lado) { Rect(2f, y + 3f * it / lado, 3f, y + 3f * (it + 1) / lado) } +
            List(abajo) { Rect(3f * it / abajo, y + 3f, 3f * (it + 1) / abajo, y + 4f) },
        grimorio = Rect(0f, y + 2f, ancho, y + 3f), renglones = y + 3f + if (abajo > 0) 1f else 0f,
    )
}

internal const val MAXIMO_DEL_MURO = 10
private const val JUNTA = 2f

/** [orden] con [a] y [b] cambiadas de lugar. */
internal fun <T> cambiadas(orden: List<T>, a: T, b: T): List<T> = orden.map { if (it == a) b else if (it == b) a else it }

@Composable
private fun CabezaMuro(h: DeHoy, perfil: Perfil) {
    val o = Onix.current
    val e = Onix.inicio
    val p = h.pantalla
    // Sin canciones (no hay internet) no hay muro: queda el Grimorio debajo del saludo.
    if (h.las.isEmpty() && !h.esperando) {
        Column(Modifier.fillMaxWidth()) {
            Arriba(perfil, p)
            val s = rememberSaludo(perfil)
            OnixText(s.completo, size = o.text(24), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp))
            if (h.grimorio != null) GrimorioEnElMuro(h, Modifier.fillMaxWidth().height(136.dp))
        }
        return
    }
    val cuadro = (p.ancho.value - JUNTA * 2) / 3
    val paso = cuadro + JUNTA
    val cuantas = h.las.size.coerceAtMost(MAXIMO_DEL_MURO)
    val lugares = remember(cuantas) { lugaresDelMuro(if (cuantas == 0) MAXIMO_DEL_MURO else cuantas) }
    // Quién va en cada lugar. Al tocar una chica se cambia con la grande; las demás no se mueven.
    var orden by remember(h.las) { mutableStateOf(List(cuantas) { it }.let { l -> val g = h.elegida - h.extra; if (g in 1 until cuantas) cambiadas(l, 0, g) else l }) }
    LaunchedEffect(h.las) { if (h.elegida < h.extra) h.elegida = h.extra }
    fun Rect.enDp() = Rect(left * paso, top * paso, right * paso - JUNTA, bottom * paso - JUNTA)
    Box(Modifier.fillMaxWidth().height((paso * lugares.renglones - JUNTA).dp)) {
        if (cuantas == 0) lugares.las.forEach { l -> Box(Modifier.enRect { l.enDp() }.background(e.tarjeta)) }
        orden.forEachIndexed { n, j ->
            key(h.las[j].cancion.id) {
                val i = j + h.extra
                val donde = animateRectAsState(lugares.las[n].enDp(), tween(480, easing = ASENTAR), label = "muro")
                Box(
                    Modifier.zIndex(if (n == 0) 1f else 0f).enRect { donde.value }.semantics { contentDescription = "${h.titulo(i)}, ${h.linea(i)}" }
                        .toqueSinOnda({ if (n == 0) h.tocar(i) else { orden = cambiadas(orden, orden[0], j); h.elegida = i } }, { h.menu(i) }),
                ) { FotoDeHoy(h, i, 280.dp, Modifier.fillMaxSize()) }
            }
        }
        if (h.grimorio != null) GrimorioEnElMuro(h, Modifier.enRect { lugares.grimorio.enDp() })
        // Lo escrito de la grande no viaja con ella: se cambia por el de la nueva.
        orden.firstOrNull()?.let { j ->
            val grande = lugares.las[0].enDp()
            Crossfade(j, Modifier.zIndex(2f).enRect { Rect(grande.left, grande.bottom - 128f * p.k, grande.right, grande.bottom) }, tween(320), label = "escrito") { k ->
                val i = k + h.extra
                Row(
                    Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.78f))).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom,
                ) {
                    if (i < h.total) {
                        Column(Modifier.weight(1f)) {
                            OnixText(h.titulo(i), size = o.text(20), color = e.sobreFoto, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, maxLines = 2, align = TextAlign.Start, numerosFijos = false, alto = 1.15.em, modifier = Modifier.fillMaxWidth())
                            OnixText(h.linea(i), size = o.text(14), color = e.sobreFoto, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                        }
                        Box(Modifier.size(48.dp).clip(CircleShape).background(e.sobreFoto).tocableHundido({ h.tocar(i) }, 0.9f), contentAlignment = Alignment.Center) {
                            Icon(if (h.suena(i)) IconosRepro.pausa else IconosRepro.play, if (h.suena(i)) "Pausar" else "Escuchar", tint = e.sobreBotonFoto, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
        Box(Modifier.zIndex(3f)) {
            VeloDeArriba(p, 0.7f)
            Arriba(perfil, p)
        }
    }
}

/** El Grimorio acostado: el artista del día grabado a la derecha y la página a la izquierda. */
@Composable
private fun GrimorioEnElMuro(h: DeHoy, modifier: Modifier) {
    val o = Onix.current
    val vino = TintasGrimorio.vino
    Box(modifier.clipToBounds().background(vino).semantics(mergeDescendants = true) { }.tocableHundido({ h.tocar(0) }, 1f)) {
        Grabado(h.grabado, TintasGrimorio.hueso.copy(alpha = 0.86f), null, Modifier.fillMaxSize().padding(start = 40.dp), alto = -0.2f)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0.17f to vino, 0.34f to vino.copy(alpha = 0.86f), 0.85f to vino.copy(alpha = 0f))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp).width(144.dp)) {
            OnixText("Grimorio", size = o.text(18), color = TintasGrimorio.hueso, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(h.grimorio?.pagina.orEmpty(), size = o.text(12), color = TintasGrimorio.hueso, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Mide y pone la pieza en [r] (dp dentro de su caja). Se lee al acomodar: moverla no recompone nada. */
internal fun Modifier.enRect(r: () -> Rect): Modifier = layout { m, _ ->
    val v = r()
    // De orilla a orilla en pixeles enteros: midiendo el ancho por su lado, a veces quedaba una junta de más.
    val x = v.left.dp.roundToPx(); val y = v.top.dp.roundToPx()
    val p = m.measure(Constraints.fixed((v.right.dp.roundToPx() - x).coerceAtLeast(0), (v.bottom.dp.roundToPx() - y).coerceAtLeast(0)))
    layout(p.width, p.height) { p.place(x, y) }
}
