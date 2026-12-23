package dev.moros.onix.grimorio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.CapsulaStore
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Song
import dev.moros.onix.data.haceUnAnio
import dev.moros.onix.data.olvidadas
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.LocalPosicion
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.ArtThumb
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.tocableHundido
import dev.moros.onix.ui.toqueSinOnda
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Los capítulos del Índice. Los "pronto" aún no abren. Su arte: drawable/grimorio_capitulo_<id>. */
enum class Capitulo(val id: String, val romano: String, val nombre: String, val pronto: Boolean = false) {
    PAGINAS("paginas", "I", "PÁGINAS"),
    ESTADISTICAS("estadisticas", "II", "ESTADÍSTICAS"),
    CAPSULAS("capsulas", "III", "CÁPSULAS"),
    RECUERDOS("recuerdos", "IV", "RECUERDOS"),
    SELLOS("sellos", "V", "SELLOS"),
    NOTAS("notas", "VI", "NOTAS", pronto = true),
    MOMENTOS("momentos", "VII", "MOMENTOS", pronto = true),
}

private val FECHA_LARGA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale("es", "MX"))
private val FECHA_CORTA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale("es", "MX"))

/** Lo que ve cada pantalla del Grimorio ("" = Índice). */
private sealed class Vista {
    data object Indice : Vista()
    data object Paginas : Vista()
    data class Pagina(val fecha: String) : Vista()
    data object Sellos : Vista()
    data object Capsulas : Vista()
    data object Recuerdos : Vista()
}

/** Para recordar en qué parte del Grimorio ibas al girar la pantalla o volver a Foster. */
private val GuardarVista = androidx.compose.runtime.saveable.Saver<androidx.compose.runtime.MutableState<Vista>, String>(
    save = { st ->
        when (val v = st.value) {
            Vista.Indice -> "indice"; Vista.Paginas -> "paginas"; is Vista.Pagina -> "pagina:" + v.fecha
            Vista.Sellos -> "sellos"; Vista.Capsulas -> "capsulas"; Vista.Recuerdos -> "recuerdos"
        }
    },
    restore = { t ->
        mutableStateOf(
            when {
                t == "indice" -> Vista.Indice
                t.startsWith("pagina:") -> Vista.Pagina(t.removePrefix("pagina:"))
                t == "sellos" -> Vista.Sellos
                t == "capsulas" -> Vista.Capsulas
                t == "recuerdos" -> Vista.Recuerdos
                else -> Vista.Paginas
            },
        )
    },
)

/**
 * El Grimorio: pantalla completa con su fondo propio, su navegación (Índice → capítulos) y su reproductor abajo.
 * Se abre desde la tarjeta de Inicio, la Biblioteca o el Perfil. No usa el tema de Foster: sus colores son fijos.
 */
@Composable
fun GrimorioScreen(
    porId: Map<Long, Song>,
    biblioteca: List<Song>,
    player: PlayerState,
    /** Fecha de la página que está sonando (null = no suena el Grimorio). */
    fechaSonando: String?,
    onReproducir: (pagina: PaginaGrimorio, canciones: List<Song>, desde: Int, aleatorio: Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onAbrirCola: () -> Unit,
    guardado: GuardadoDePaginas,
    onEstadisticas: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onSongMenu: (Song) -> Unit,
    onBack: () -> Unit,
    /** El truco escondido del Índice (vista previa de "Tu año en Foster"). */
    onSecreto: () -> Unit = {},
    /** Tocar su reproductor mientras suena: el reproductor GRANDE del Grimorio. */
    onAbrirReproductor: () -> Unit = onAbrirCola,
) {
    dev.moros.onix.theme.IconosDelSistemaClaros()
    val context = LocalContext.current
    LaunchedEffect(Unit) { Grimorio.asegurar(context) }
    val meta by Grimorio.meta.collectAsState()
    val paginas by Grimorio.paginas.collectAsState()
    var vista by rememberSaveable(saver = GuardarVista) { mutableStateOf<Vista>(Vista.Paginas) }
    var menu by remember { mutableStateOf(false) }
    /** La carta que tienes enfrente en Páginas. */
    var cartaFecha by remember { mutableStateOf<String?>(null) }
    BackHandler { if (menu) menu = false else if (vista == Vista.Paginas || vista == Vista.Indice) onBack() else vista = Vista.Paginas }
    val hoy = Grimorio.hoy()

    Box(Modifier.fillMaxSize().background(ColoresGrimorio.fondo).clickableSinOnda {}) {
        // Fondo propio con un velo para que se lea todo. Páginas: el arte del mes (se ve más, velo más ligero);
        // lo demás: su fondo fijo. Al cambiar de capítulo los fondos se funden.
        val pantalla = when {
            meta.inicio == null -> "cerrado"
            vista is Vista.Paginas -> null
            vista is Vista.Pagina -> "pagina"
            vista is Vista.Sellos -> "sellos"
            vista is Vista.Capsulas -> "capsulas"
            vista is Vista.Recuerdos -> "recuerdos"
            else -> "indice"
        }
        val fondo = remember(pantalla, hoy) { if (pantalla == null) ArteGrimorio.paginas(context, hoy) else ArteGrimorio.fondo(hoy, pantalla) }
        androidx.compose.animation.Crossfade(fondo, animationSpec = tween(500), label = "fondo") { nombres ->
            Box(Modifier.fillMaxSize()) {
                PinturaGrimorio(nombres, Modifier.fillMaxSize())
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            if (nombres.first().startsWith("grimorio_paginas")) listOf(ColoresGrimorio.velo.copy(alpha = 0.55f), ColoresGrimorio.velo.copy(alpha = 0.65f), ColoresGrimorio.velo.copy(alpha = 0.76f), ColoresGrimorio.velo.copy(alpha = 0.88f))
                            else listOf(ColoresGrimorio.velo.copy(alpha = 0.6f), ColoresGrimorio.velo.copy(alpha = 0.75f), ColoresGrimorio.velo.copy(alpha = 0.85f)),
                        ),
                    ),
                )
            }
        }

        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (meta.inicio == null) {
                    Cerrado(onBack)
                } else when (val v = vista) {
                    Vista.Indice -> Indice(paginas, onBack, onSecreto) { c ->
                        vista = when (c) {
                            Capitulo.PAGINAS -> Vista.Paginas
                            Capitulo.SELLOS -> Vista.Sellos
                            Capitulo.CAPSULAS -> Vista.Capsulas
                            Capitulo.RECUERDOS -> Vista.Recuerdos
                            Capitulo.ESTADISTICAS -> { onEstadisticas(); Vista.Indice }
                            else -> Vista.Indice
                        }
                    }
                    Vista.Paginas -> Paginas(
                        paginas, meta, onBack = onBack, onMas = { menu = true },
                        fechaSonando = fechaSonando,
                        sonando = player.isPlaying,
                        onReproducir = { p ->
                            if (p.fecha == fechaSonando) onTogglePlay()
                            else Grimorio.cancionesDe(p, porId).takeIf { it.isNotEmpty() }?.let { onReproducir(p, it, 0, false) }
                        },
                        onVer = { cartaFecha = it?.fecha },
                    ) { vista = Vista.Pagina(it.fecha) }
                    is Vista.Pagina -> paginas.firstOrNull { it.fecha == v.fecha }?.let { p ->
                        PaginaDelDia(
                            p, meta, porId, onBack = { vista = Vista.Paginas }, guardado = guardado,
                            estaSonando = fechaSonando == p.fecha,
                            reproduciendo = player.isPlaying,
                            onPlay = {
                                if (fechaSonando == p.fecha) onTogglePlay()
                                else Grimorio.cancionesDe(p, porId).takeIf { it.isNotEmpty() }?.let { onReproducir(p, it, 0, false) }
                            },
                            onSecreto = onSecreto,
                        )
                    }
                    Vista.Sellos -> Sellos(meta, onBack = { vista = Vista.Paginas })
                    Vista.Capsulas -> Capsulas(porId, onPlaySongs, onBack = { vista = Vista.Paginas })
                    Vista.Recuerdos -> Recuerdos(porId, biblioteca, onPlaySongs, onSongMenu, onBack = { vista = Vista.Paginas })
                }
            }
            // Su reproductor: la página que estás viendo (o la de hoy) lista para empezar, o lo que suena de ella.
            if (meta.inicio != null) {
                // Lo que suena; si no suena nada, la página abierta o la carta que tienes enfrente.
                val vistaFecha = (vista as? Vista.Pagina)?.fecha ?: cartaFecha.takeIf { vista is Vista.Paginas }
                val pagina = paginas.firstOrNull { it.fecha == (fechaSonando ?: vistaFecha) } ?: paginas.lastOrNull()
                if (pagina != null) {
                    ReproductorGrimorio(
                        pagina = pagina,
                        porId = porId,
                        sonando = fechaSonando == pagina.fecha,
                        player = player,
                        onEmpezar = { aleatorio ->
                            val canciones = Grimorio.cancionesDe(pagina, porId)
                            if (canciones.isNotEmpty()) onReproducir(pagina, canciones, 0, aleatorio)
                        },
                        onTogglePlay = onTogglePlay,
                        onAbrirCola = onAbrirReproductor,
                    )
                }
            }
        }
        if (menu) MenuDelGrimorio(
            onElegir = { c ->
                menu = false
                when (c) {
                    Capitulo.SELLOS -> vista = Vista.Sellos
                    Capitulo.RECUERDOS -> vista = Vista.Recuerdos
                    Capitulo.CAPSULAS -> vista = Vista.Capsulas
                    Capitulo.ESTADISTICAS -> onEstadisticas()
                    else -> {}
                }
            },
            onCerrar = { menu = false },
        )
    }
}

/** Los otros espacios del Grimorio, en un menú sencillo mientras no tienen su sitio definitivo. */
@Composable
private fun MenuDelGrimorio(onElegir: (Capitulo) -> Unit, onCerrar: () -> Unit) {
    Box(Modifier.fillMaxSize().background(ColoresGrimorio.negro.copy(alpha = 0.4f)).clickableSinOnda(onCerrar)) {
        Column(
            Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 56.dp, end = 8.dp)
                .width(216.dp).clip(RoundedCornerShape(16.dp)).background(ColoresGrimorio.superficie3.copy(alpha = 0.95f))
                .border(1.dp, ColoresGrimorio.vinoBorde, RoundedCornerShape(16.dp)).padding(vertical = 8.dp).clickableSinOnda {},
        ) {
            listOf(
                Capitulo.SELLOS to "Sellos", Capitulo.RECUERDOS to "Recuerdos",
                Capitulo.CAPSULAS to "Cápsulas del tiempo", Capitulo.ESTADISTICAS to "Estadísticas",
            ).forEach { (c, texto) ->
                Box(Modifier.fillMaxWidth().height(48.dp).tocableHundido({ onElegir(c) }, 0.97f).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    OnixText(texto, size = 15.sp, color = ColoresGrimorio.texto, align = TextAlign.Start)
                }
            }
        }
    }
}

/** El truco escondido: mantener presionado 3 s = vista previa de "Tu año en Foster". */
@Composable
private fun Modifier.secreto(onSecreto: () -> Unit): Modifier {
    val haptico = androidx.compose.ui.platform.LocalHapticFeedback.current
    return this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            // Solo cuenta si el dedo SIGUE puesto 3 s: si lo sueltas o empiezas a deslizar la página (se cancela), no.
            var sigueApretado = true
            withTimeoutOrNull(3000L) { waitForUpOrCancellation(); sigueApretado = false }
            if (sigueApretado) {
                haptico.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                onSecreto()
            }
        }
    }
}

// ───────────────────────── Encabezado de cada capítulo ─────────────────────────

@Composable
private fun Encabezado(titulo: String, onBack: () -> Unit, derecha: @Composable () -> Unit = { Spacer(Modifier.size(48.dp)) }) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).tocableHundido(onBack, 0.85f), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = ColoresGrimorio.texto)
        }
        OnixText(titulo, size = 12.sp, color = ColoresGrimorio.icono, letterSpacing = 6.sp, modifier = Modifier.weight(1f))
        derecha()
    }
}

// ───────────────────────── Índice ─────────────────────────

@Composable
private fun Indice(paginas: List<PaginaGrimorio>, onBack: () -> Unit, onSecreto: () -> Unit = {}, onEntrar: (Capitulo) -> Unit) {
    var elegido by rememberSaveable { mutableStateOf(0) }
    val hoy = paginas.lastOrNull()
    Column(Modifier.fillMaxSize()) {
        Encabezado("GRIMORIO", onBack)
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Truco ESCONDIDO: mantener presionado el número 3 s = vista previa de "Tu año en Foster".
            val haptico = androidx.compose.ui.platform.LocalHapticFeedback.current
            OnixText(
                "${hoy?.numero ?: ""}", size = 48.sp, color = ColoresGrimorio.texto, fontOverride = ImFellEnglish,
                modifier = Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        val solto = withTimeoutOrNull(3000L) { waitForUpOrCancellation() }
                        if (solto == null) {
                            haptico.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            onSecreto()
                        }
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            OnixText(
                hoy?.let { "${it.dia.format(FECHA_CORTA)} · página ${paginas.size}" }.orEmpty(),
                size = 13.sp, color = ColoresGrimorio.tenue,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Capitulo.entries.forEachIndexed { i, c ->
                if (i == elegido) {
                    // El elegido: en una cápsula vino con su círculo de arte. Tocarlo = entrar.
                    Row(
                        Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(40.dp))
                            .border(1.dp, ColoresGrimorio.vino, RoundedCornerShape(40.dp))
                            .background(ColoresGrimorio.vinoSombra.copy(alpha = 0.35f))
                            .tocableHundido({ onEntrar(c) }, 0.97f)
                            .padding(start = 32.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OnixText(c.romano, size = 11.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start, modifier = Modifier.width(32.dp))
                        OnixText(c.nombre, size = 20.sp, color = ColoresGrimorio.texto, letterSpacing = 5.sp, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        Box(Modifier.size(56.dp).clip(CircleShape).border(1.dp, ColoresGrimorio.vinoBorde, CircleShape)) {
                            PinturaGrimorio(ArteGrimorio.capitulo(c), Modifier.fillMaxSize())
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().height(40.dp).clickableSinOnda { if (!c.pronto) elegido = i }.padding(start = 33.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OnixText(c.romano, size = 11.sp, color = ColoresGrimorio.apagado, align = TextAlign.Start, modifier = Modifier.width(32.dp))
                        OnixText(c.nombre, size = 13.sp, color = if (c.pronto) ColoresGrimorio.apagado else ColoresGrimorio.icono, letterSpacing = 5.sp, align = TextAlign.Start)
                        if (c.pronto) OnixText("  pronto", size = 11.sp, color = ColoresGrimorio.apagado)
                    }
                }
            }
        }
        OnixText("Toca un capítulo para elegirlo; toca el elegido para entrar", size = 12.sp, color = ColoresGrimorio.apagado, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
    }
}

// ───────────────────────── Páginas (cartas) ─────────────────────────

@Composable
private fun Paginas(
    paginas: List<PaginaGrimorio>,
    meta: MetaGrimorio,
    onBack: () -> Unit,
    /** Los otros espacios (sellos, recuerdos, cápsulas, estadísticas), mientras no tengan su sitio definitivo. */
    onMas: () -> Unit = {},
    /** La página que está sonando y si suena (el sello de en medio gira mientras suena la que ves). */
    fechaSonando: String? = null,
    sonando: Boolean = false,
    /** El sello de en medio: reproduce la página que ves (o pausa/sigue si ya es la que suena). */
    onReproducir: (PaginaGrimorio) -> Unit = {},
    /** La carta que tienes enfrente (para que el reproductor de abajo sea esa página). */
    onVer: (PaginaGrimorio?) -> Unit = {},
    onAbrir: (PaginaGrimorio) -> Unit,
) {
    // Las cartas: todas las páginas + (si la de hoy aún no está) la de hoy preparándose + la de mañana, bloqueada.
    val hoy = Grimorio.hoy()
    val ultima = paginas.lastOrNull()?.dia
    val manana = hoy.plusDays(1)
    val extras = listOfNotNull(hoy.takeIf { ultima == null || ultima.isBefore(hoy) }, manana)
    val total = paginas.size + extras.size
    val indiceHoy = paginas.indexOfFirst { it.dia == hoy }.takeIf { it >= 0 } ?: paginas.size
    val estado = rememberPagerState(initialPage = indiceHoy.coerceIn(0, total - 1)) { total }
    // Si las páginas llegan después de dibujar las cartas, se acomoda una vez en la de hoy (antes se quedaba en la primera).
    var colocado by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(paginas.isNotEmpty()) }
    LaunchedEffect(paginas.isNotEmpty()) {
        if (!colocado && paginas.isNotEmpty()) { estado.scrollToPage(indiceHoy.coerceIn(0, total - 1)); colocado = true }
    }
    LaunchedEffect(estado.currentPage, paginas) { onVer(paginas.getOrNull(estado.currentPage)) }
    val alcance = rememberCoroutineScope()
    val inicio = meta.inicio?.let { LocalDate.parse(it) }
    // Las cartas se ajustan al alto que hay (antes medían 320 fijos y en pantallas chicas o con letra grande se cortaba
    // lo de abajo); si aun así no cabe, todo se desliza hacia arriba.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val cartaAlto = (maxHeight * 0.5f).coerceIn(240.dp, 320.dp)
    val cartaAncho = cartaAlto * (210f / 320f)
    val anchoPantalla = maxWidth
    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
        Encabezado("GRIMORIO", onBack, derecha = {
            Box(Modifier.size(48.dp).tocableHundido(onMas, 0.85f), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MoreVert, "Más", tint = ColoresGrimorio.texto)
            }
        })
        Spacer(Modifier.height(24.dp))
        HorizontalPager(
            state = estado,
            pageSize = PageSize.Fixed(cartaAncho),
            contentPadding = PaddingValues(horizontal = ((anchoPantalla - cartaAncho) / 2).coerceAtLeast(0.dp)),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth().height(cartaAlto + 20.dp),
        ) { i ->
            val actual = i == estado.currentPage
            val escala by animateFloatAsState(if (actual) 1f else 0.72f, tween(220), label = "carta")
            val p = paginas.getOrNull(i)
            val extra = extras.getOrNull(i - paginas.size)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Carta(
                    numero = p?.numero?.toString() ?: (if (extra == hoy) hoy.dayOfYear.toString() else "???"),
                    pagina = p,
                    pie = p?.let { pieDe(it) } ?: (if (extra == hoy) "Preparándose" else "Bloqueada"),
                    marcada = actual,
                    modifier = Modifier.width(cartaAncho).height(cartaAlto).scale(escala),
                    onClick = { if (p != null) { if (actual) onAbrir(p) else alcance.launch { estado.animateScrollToPage(i) } } },
                )
            }
        }
        val p = paginas.getOrNull(estado.currentPage)
        val extraVista = extras.getOrNull(estado.currentPage - paginas.size)
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            OnixText(
                p?.let { if (it.dia == hoy) "Hoy · ${it.dia.format(FECHA_CORTA)}" else it.dia.format(FECHA_CORTA) }
                    ?: ((if (extraVista == hoy) "Hoy · " else "") + (extraVista ?: manana).format(FECHA_CORTA)),
                size = 17.sp, color = ColoresGrimorio.texto, weight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            OnixText(
                when {
                    p == null && extraVista == hoy -> "Tu página de hoy se está armando"
                    p == null -> "Esta página se abre mañana a las 5:00"
                    p.estado == EstadoPagina.ESCUCHADA -> "${p.entradas.size} canciones · escuchada"
                    p.estado == EstadoPagina.A_MEDIAS -> "${p.entradas.size} canciones · ${p.hechas} de ${p.entradas.size}"
                    p.dia == hoy -> "${p.entradas.size} canciones · aún sin escuchar"
                    else -> "${p.entradas.size} canciones · ese día no la escuchaste"
                },
                size = 13.sp, color = ColoresGrimorio.tenue,
            )
            if (inicio != null && p?.dia == inicio) {
                Spacer(Modifier.height(4.dp))
                OnixText("Tu primera página", size = 12.sp, color = ColoresGrimorio.apagado)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                BotonRedondo(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Página anterior") {
                    alcance.launch { estado.animateScrollToPage((estado.currentPage - 1).coerceAtLeast(0)) }
                }
                // En medio: el sello del Grimorio = reproducir la página que ves. Gira mientras esa página suena.
                val vista = paginas.getOrNull(estado.currentPage)
                val suenaEsta = vista != null && vista.fecha == fechaSonando && sonando
                val giro = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(suenaEsta) {
                    while (suenaEsta) {
                        giro.animateTo(giro.value + 360f, tween(12000, easing = androidx.compose.animation.core.LinearEasing))
                        giro.snapTo(giro.value % 360f)
                    }
                }
                Box(
                    Modifier.size(56.dp).clip(CircleShape)
                        .border(1.dp, if (suenaEsta) ColoresGrimorio.vino else Color.Transparent, CircleShape)
                        .then(if (vista != null) Modifier.tocableHundido({ onReproducir(vista) }, 0.85f) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    SelloDelGrimorio(Modifier.size(44.dp).graphicsLayer { rotationZ = giro.value; alpha = if (vista != null) 1f else 0.4f })
                }
                BotonRedondo(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Página siguiente") {
                    alcance.launch { estado.animateScrollToPage((estado.currentPage + 1).coerceAtMost(total - 1)) }
                }
            }
            if (p != null) {
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(24.dp)).border(1.dp, ColoresGrimorio.vino, RoundedCornerShape(24.dp))
                        .tocableHundido({ onAbrir(p) }, 0.95f).padding(horizontal = 32.dp, vertical = 12.dp),
                ) { OnixText("Abrir esta página", size = 14.sp, color = ColoresGrimorio.texto, weight = FontWeight.Medium) }
            }
        }
    }
    }
}

/** Lo que dice abajo cada carta: "Hoy", "Escuchada", "16 de 18" o "Sin escuchar". */
private fun pieDe(p: PaginaGrimorio): String = when {
    p.dia == Grimorio.hoy() -> "Hoy"
    p.estado == EstadoPagina.A_MEDIAS -> "${p.hechas} de ${p.entradas.size}"
    else -> p.estado.nombre
}

@Composable
private fun Carta(numero: String, pagina: PaginaGrimorio?, pie: String, marcada: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val forma = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(forma)
            .border(if (marcada) 2.dp else 1.dp, if (marcada) ColoresGrimorio.vino else ColoresGrimorio.linea, forma)
            .background(ColoresGrimorio.superficie)
            .clickableSinOnda(onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OnixText(numero, size = 40.sp, color = ColoresGrimorio.texto, fontOverride = ImFellEnglish)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).fillMaxWidth().then(if (pagina == null) Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, ColoresGrimorio.linea, RoundedCornerShape(8.dp)) else Modifier), contentAlignment = Alignment.Center) {
            if (pagina != null) FotoDeLaCarta(pagina)
            else {
                Box(Modifier.fillMaxSize().background(ColoresGrimorio.fondo3))
                Icon(Icons.Outlined.Lock, null, tint = ColoresGrimorio.apagado, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        OnixText(pie, size = 11.sp, color = ColoresGrimorio.tenue)
    }
}

/** La foto del artista principal de la página con su decoración; sin foto (aún o nunca), el arte del mes. */
@Composable
private fun FotoDeLaCarta(p: PaginaGrimorio) {
    val nombre = remember(p.fecha) { artistaDelDia(p) }
    val foto = dev.moros.onix.data.rememberImagenRemota(rememberFotoDelArtista(nombre), grande = true)
    Box(Modifier.fillMaxSize()) {
        // El marco va primero y la foto adentro, con aire: el marco nunca queda encima de la cara.
        DecoracionDeCarta(p.dia, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().padding(14.dp).clip(RoundedCornerShape(2.dp))) {
            PinturaGrimorio(ArteGrimorio.mes(p.dia), Modifier.fillMaxSize())
            dev.moros.onix.ui.ImagenSuave(foto, Modifier.fillMaxSize(), nombre)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to ColoresGrimorio.velo.copy(alpha = 0.85f))))
            if (nombre != null) {
                OnixText(
                    nombre, size = 11.sp, color = ColoresGrimorio.textoCalido, letterSpacing = 1.sp, maxLines = 1,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun BotonRedondo(icono: androidx.compose.ui.graphics.vector.ImageVector, descripcion: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).border(1.dp, ColoresGrimorio.vinoOscuro, CircleShape).tocableHundido(onClick, 0.85f),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, descripcion, tint = ColoresGrimorio.texto) }
}

// ───────────────────────── La página de un día ─────────────────────────

@Composable
private fun PaginaDelDia(
    p: PaginaGrimorio,
    meta: MetaGrimorio,
    porId: Map<Long, Song>,
    onBack: () -> Unit,
    guardado: GuardadoDePaginas,
    /** Esta página es la que suena (el play pausa/reanuda) y si está sonando ahorita. */
    estaSonando: Boolean,
    reproduciendo: Boolean,
    onPlay: () -> Unit,
    onSecreto: () -> Unit = {},
) {
    val paginas by Grimorio.paginas.collectAsState()
    val n = paginas.indexOfFirst { it.fecha == p.fecha } + 1
    val artista = remember(p.fecha) { artistaDelDia(p) }
    val foto = dev.moros.onix.data.rememberImagenRemota(rememberFotoDelArtista(artista), grande = true)
    val pares = remember(p, porId) { Grimorio.resolver(p, porId) }
    val minutos = p.duracionS / 60
    val hechas = pares.count { it.first.clave in p.escuchadas }
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
            item(key = "cabecera") {
                // "Portada y lista": la foto del artista arriba se funde con el fondo; debajo, solo lo
                // necesario (número, fecha, artista, un play y el avance) y de inmediato la lista.
                Box(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier.fillMaxWidth().height(340.dp)
                            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    Brush.verticalGradient(0f to ColoresGrimorio.negro, 0.55f to ColoresGrimorio.negro, 1f to Color.Transparent),
                                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                                )
                            },
                    ) {
                        PinturaGrimorio(ArteGrimorio.mes(p.dia), Modifier.fillMaxSize())
                        dev.moros.onix.ui.ImagenSuave(foto, Modifier.fillMaxSize(), artista)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ColoresGrimorio.negro.copy(alpha = 0.6f), 0.3f to Color.Transparent)))
                    }
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 252.dp)) {
                        OnixText("${p.numero}", size = 64.sp, color = ColoresGrimorio.tinta, fontOverride = ImFellEnglish, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.secreto(onSecreto))
                        Spacer(Modifier.height(4.dp))
                        OnixText("${p.dia.format(FECHA_CORTA)} · página $n", size = 15.sp, color = ColoresGrimorio.tintaTenue, align = TextAlign.Start, numerosFijos = false)
                        Spacer(Modifier.height(24.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                if (artista != null) {
                                    OnixText("ARTISTA DEL DÍA", size = 11.sp, color = ColoresGrimorio.tintaTenue, letterSpacing = 3.sp, align = TextAlign.Start)
                                    Spacer(Modifier.height(4.dp))
                                    OnixText(artista, size = 30.sp, color = ColoresGrimorio.tinta, fontOverride = ImFellEnglish, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(4.dp))
                                }
                                OnixText(
                                    "${p.entradas.size} canciones · ${if (minutos >= 60) "${minutos / 60} h ${minutos % 60} min" else "$minutos min"}" +
                                        if (p.estado == EstadoPagina.ESCUCHADA) " · escuchada" else "",
                                    size = 13.sp, color = ColoresGrimorio.tintaTenue, align = TextAlign.Start, numerosFijos = false,
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Box(
                                Modifier.size(56.dp).clip(CircleShape).background(ColoresGrimorio.rojoVivo).tocableHundido(onPlay, 0.9f),
                                contentAlignment = Alignment.Center,
                            ) {
                                val pausa = estaSonando && reproduciendo
                                Icon(if (pausa) dev.moros.onix.ui.IconosRepro.pausa else dev.moros.onix.ui.IconosRepro.play, if (pausa) "Pausa" else "Escuchar la página", tint = ColoresGrimorio.tinta, modifier = Modifier.size(24.dp))
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        // El avance: una línea fina con "N de M" (en vez de un rombo por canción).
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(2.dp).clip(RoundedCornerShape(1.dp)).background(ColoresGrimorio.tinta.copy(alpha = 0.12f))) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(if (pares.isEmpty()) 0f else hechas / pares.size.toFloat()).background(ColoresGrimorio.rojoVivo))
                            }
                            Spacer(Modifier.width(12.dp))
                            OnixText("$hechas de ${pares.size}", size = 12.sp, color = ColoresGrimorio.tintaTenue, numerosFijos = false)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Encabezado("GRIMORIO", onBack) {
                        Box(Modifier.size(48.dp).tocableHundido({ menu = true }, 0.85f), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MoreVert, "Más de la página", tint = ColoresGrimorio.texto)
                        }
                    }
                }
            }
            // La lista: las que ya sonaron se ven; las demás llevan su sellito de lacre hasta que las escuches.
            pares.forEachIndexed { i, (e, s) ->
                item(key = "c$i") { FilaVelada(i, e, s, revelada = e.clave in p.escuchadas) }
            }
            item(key = "fin") { Spacer(Modifier.height(24.dp)) }
        }
        if (menu) MenuDeLaPagina(p, guardado, onCerrar = { menu = false })
    }
}

/** El ⋮ de la página: guardar en la biblioteca, descargar el día y de dónde salieron sus canciones. */
@Composable
private fun MenuDeLaPagina(p: PaginaGrimorio, g: GuardadoDePaginas, onCerrar: () -> Unit) {
    val enBiblioteca = g.enBiblioteca(p.fecha)
    val avance = g.avanceDia(p.fecha)
    val guardado = g.diaGuardado(p)
    Box(Modifier.fillMaxSize().background(ColoresGrimorio.negro.copy(alpha = 0.4f)).clickableSinOnda(onCerrar)) {
        Column(
            Modifier.align(Alignment.TopEnd).padding(top = 56.dp, end = 8.dp)
                .width(248.dp).clip(RoundedCornerShape(16.dp)).background(ColoresGrimorio.superficie3.copy(alpha = 0.97f))
                .border(1.dp, ColoresGrimorio.vinoBorde, RoundedCornerShape(16.dp)).padding(vertical = 8.dp).clickableSinOnda {},
        ) {
            OpcionMenu(if (enBiblioteca) "✓ En tu biblioteca" else "Agregar a tu biblioteca") { g.alternarBiblioteca(p) }
            OpcionMenu(
                when {
                    avance != null -> "Guardando · ${(avance * 100).toInt()} % (tocar detiene)"
                    guardado && enBiblioteca -> "✓ Día descargado"
                    else -> "Descargar día"
                },
            ) { if (avance != null) g.detenerDia(p.fecha) else g.guardarDia(p) }
            val gu = p.entradas.count { it.tipo == "gusto" }
            val d = p.entradas.count { it.tipo == "descarga" }
            val nu = p.entradas.count { it.tipo == "nueva" }
            val desglose = listOfNotNull(
                "$gu de lo que te gusta".takeIf { gu > 0 }, "$d tuyas".takeIf { d > 0 }, "$nu por descubrir".takeIf { nu > 0 },
            )
            if (desglose.isNotEmpty()) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(ColoresGrimorio.linea))
                OnixText(
                    desglose.joinToString("\n"), size = 13.sp, color = ColoresGrimorio.tintaTenue, align = TextAlign.Start, maxLines = 3,
                    numerosFijos = false, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun OpcionMenu(texto: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp).tocableHundido(onClick, 0.97f).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        OnixText(texto, size = 15.sp, color = ColoresGrimorio.texto, align = TextAlign.Start, numerosFijos = false)
    }
}

@Composable
private fun FilaVelada(i: Int, e: EntradaGrimorio, s: Song, revelada: Boolean) {
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText("${i + 1}", size = 18.sp, color = if (revelada) ColoresGrimorio.rojoVivo else ColoresGrimorio.tintaApagada, fontOverride = ImFellEnglish, numerosFijos = false, modifier = Modifier.width(24.dp))
        Spacer(Modifier.width(16.dp))
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            if (revelada) ArtThumb(s, 48.dp) else SellitoLacre(Modifier.size(36.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            if (revelada) {
                val segundos = if (e.duracion > 0) e.duracion.toLong() else s.durationMs / 1000
                OnixText(s.title, size = 15.sp, color = ColoresGrimorio.tinta, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                OnixText(
                    Grimorio.sinRepetidos(s.artist) + if (segundos > 0) " · ${segundos / 60}:${(segundos % 60).toString().padStart(2, '0')}" else "",
                    size = 13.sp, color = ColoresGrimorio.tintaTenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LineaDeTinta((130 + (i * 29) % 50).dp, 0.28f)
                Spacer(Modifier.height(8.dp))
                LineaDeTinta(80.dp, 0.16f)
            }
        }
    }
}

/**
 * Guardar una página: "Agregar a tu biblioteca" = playlist que NO se edita (solo se agrega o se quita);
 * "Guardar día" = lo mismo y además baja sus canciones de internet, para escucharla sin conexión aquí o en tu biblioteca.
 */
class GuardadoDePaginas(
    val enBiblioteca: (fecha: String) -> Boolean,
    /** Ya no le falta ninguna canción por bajar. */
    val diaGuardado: (PaginaGrimorio) -> Boolean,
    /** Avance de la bajada del día (null = no se está bajando). */
    val avanceDia: (fecha: String) -> Float?,
    val alternarBiblioteca: (PaginaGrimorio) -> Unit,
    val guardarDia: (PaginaGrimorio) -> Unit,
    val detenerDia: (fecha: String) -> Unit,
)

// ───────────────────────── Su reproductor ─────────────────────────

/** El reproductor del Grimorio (como el del cuervo): play a la izquierda, título y progreso, disco a la derecha. */
@Composable
private fun ReproductorGrimorio(
    pagina: PaginaGrimorio,
    porId: Map<Long, Song>,
    sonando: Boolean,
    player: PlayerState,
    onEmpezar: (aleatorio: Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onAbrirCola: () -> Unit,
) {
    val song = if (sonando) player.song else null
    CapsulaGrimorio(
        dia = pagina.dia,
        song = song,
        titulo = song?.title ?: "Empezar la página ${pagina.numero}",
        subtitulo = song?.artist ?: "${pagina.entradas.size} canciones",
        sonando = sonando && player.isPlaying,
        durationMs = player.durationMs,
        conProgreso = sonando,
        onPlay = { if (sonando) onTogglePlay() else onEmpezar(false) },
        onCentro = { if (sonando) onAbrirCola() else onEmpezar(false) },
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        // Con lo que suena, la misma info que el mini de la app: si va velada, lacre y tinta en vez del título.
        info = if (sonando) remember(pagina, porId, song?.id) { infoMiniGrimorio(pagina, porId, song) }
        else InfoMiniGrimorio(pagina.numero, 0, pagina.entradas.size, false),
        extra = if (sonando) null else ({
            Box(Modifier.size(40.dp).tocableHundido({ onEmpezar(true) }, 0.85f), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Shuffle, "Aleatorio", tint = ColoresGrimorio.icono, modifier = Modifier.size(20.dp))
            }
        }),
    )
}

// ───────────────────────── Sellos ─────────────────────────

@Composable
private fun Sellos(meta: MetaGrimorio, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Encabezado("V · SELLOS", onBack)
        OnixText("${meta.sellos.size} de ${Sello.entries.size} sellos · se ganan escuchando", size = 13.sp, color = ColoresGrimorio.tenue, modifier = Modifier.fillMaxWidth())
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(Sello.entries.toList(), key = { it.id }) { s ->
                val ganado = meta.sellos[s.id]
                val forma = RoundedCornerShape(14.dp)
                Column(
                    Modifier.clip(forma).border(1.dp, if (ganado != null) ColoresGrimorio.vino else ColoresGrimorio.grisOscuro, forma)
                        .background(ColoresGrimorio.sombra.copy(alpha = 0.8f)).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, ColoresGrimorio.linea, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        if (ganado != null) PinturaGrimorio(ArteGrimorio.sello(s), Modifier.fillMaxSize())
                        else Icon(Icons.Outlined.Lock, null, tint = ColoresGrimorio.apagado, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    OnixText(s.nombre.uppercase(), size = 12.sp, color = if (ganado != null) ColoresGrimorio.texto else ColoresGrimorio.apagado, letterSpacing = 3.sp, weight = FontWeight.SemiBold, maxLines = 2)
                    Spacer(Modifier.height(4.dp))
                    OnixText(s.condicion, size = 11.sp, color = ColoresGrimorio.tenue, maxLines = 2)
                    Spacer(Modifier.height(6.dp))
                    val avance = Grimorio.avance(s)
                    OnixText(
                        when {
                            ganado != null -> "Ganado · " + java.time.Instant.ofEpochMilli(ganado).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(FECHA_CORTA)
                            avance != null -> "${avance.first} de ${avance.second}"
                            else -> "Aún no"
                        },
                        size = 11.sp, color = if (ganado != null) ColoresGrimorio.icono else ColoresGrimorio.apagado,
                    )
                }
            }
        }
    }
}

// ───────────────────────── Cápsulas y Recuerdos ─────────────────────────

@Composable
private fun Capsulas(porId: Map<Long, Song>, onPlay: (List<Song>, Int) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { CapsulaStore.get(context) }
    val capsulas by store.capsulas.collectAsState()
    val ahora = System.currentTimeMillis()
    val abiertas = capsulas.filter { it.abre <= ahora }.sortedByDescending { it.abre }
    val selladas = capsulas.filter { it.abre > ahora }.sortedBy { it.abre }
    Column(Modifier.fillMaxSize()) {
        Encabezado("III · CÁPSULAS", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (capsulas.isEmpty()) item {
                OnixText(
                    "Aún no tienes cápsulas. Mantén presionada una canción → «Cápsula del tiempo» para guardarla con una nota que se abre en el futuro.",
                    size = 14.sp, color = ColoresGrimorio.tenue, maxLines = 4, modifier = Modifier.fillMaxWidth(),
                )
            }
            items(abiertas, key = { it.id }) { c ->
                val forma = RoundedCornerShape(16.dp)
                Column(
                    Modifier.fillMaxWidth().clip(forma).border(1.dp, ColoresGrimorio.vinoOscuro, forma).background(ColoresGrimorio.sombra.copy(alpha = 0.8f))
                        .clickableSinOnda { porId[c.cancionId]?.let { onPlay(listOf(it), 0) } }.padding(16.dp),
                ) {
                    OnixText("Abierta", size = 12.sp, color = ColoresGrimorio.icono, align = TextAlign.Start)
                    Spacer(Modifier.height(8.dp))
                    OnixText(c.titulo, size = 15.sp, color = ColoresGrimorio.texto, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    if (c.nota.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        OnixText("“${c.nota}”", size = 13.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start, maxLines = 4, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            items(selladas, key = { it.id }) { c ->
                val dias = ((c.abre - ahora) / 86_400_000L).coerceAtLeast(0) + 1
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, ColoresGrimorio.gris, RoundedCornerShape(16.dp)).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Lock, null, tint = ColoresGrimorio.apagado, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    OnixText("Sellada · se abre en $dias ${if (dias == 1L) "día" else "días"}", size = 14.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start)
                }
            }
        }
    }
}

@Composable
private fun Recuerdos(porId: Map<Long, Song>, biblioteca: List<Song>, onPlay: (List<Song>, Int) -> Unit, onSongMenu: (Song) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val datos by produceState<Pair<List<Song>, List<Song>>?>(null, biblioteca) {
        val registro = PlayLog(context).all()
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            haceUnAnio(registro, porId) to olvidadas(registro, biblioteca).take(30)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Encabezado("IV · RECUERDOS", onBack)
        val (hace, olvido) = datos ?: (emptyList<Song>() to emptyList())
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            item { Titulo("HACE UN AÑO", if (hace.isEmpty()) "Aquí saldrá lo que escuchabas por estas fechas el año pasado." else "Esto sonaba por estas fechas") }
            items(hace, key = { "h${it.id}" }) { s -> FilaRecuerdo(s, { onPlay(hace, hace.indexOf(s)) }, { onSongMenu(s) }) }
            item { Spacer(Modifier.height(24.dp)); Titulo("OLVIDADAS", "Las tienes, pero no suenan desde hace mucho") }
            items(olvido, key = { "o${it.id}" }) { s -> FilaRecuerdo(s, { onPlay(olvido, olvido.indexOf(s)) }, { onSongMenu(s) }) }
        }
    }
}

@Composable
private fun Titulo(t: String, sub: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        OnixText(t, size = 11.sp, color = ColoresGrimorio.tenue, letterSpacing = 4.sp, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        OnixText(sub, size = 13.sp, color = ColoresGrimorio.apagado, align = TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun FilaRecuerdo(s: Song, onClick: () -> Unit, onLong: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().toqueSinOnda(onClick, onLong).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtThumb(s, 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(s.title, size = 15.sp, color = ColoresGrimorio.texto, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            OnixText(s.artist, size = 13.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ───────────────────────── Cerrado ─────────────────────────

@Composable
private fun Cerrado(onBack: () -> Unit) {
    val minutos by Grimorio.minutos.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Encabezado("GRIMORIO", onBack)
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
                PinturaGrimorio(listOf("grimorio_cerrado"), Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)))
                if (ArteGrimorio.drawable(LocalContext.current, listOf("grimorio_cerrado")) == 0) {
                    Icon(Icons.Outlined.Lock, null, tint = ColoresGrimorio.tenue, modifier = Modifier.size(48.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            OnixText("Tu Grimorio aún está cerrado", size = 18.sp, color = ColoresGrimorio.texto, weight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            OnixText(
                "Escucha ${Grimorio.MINUTOS_PARA_ABRIR} minutos de música y se abrirá con tu primera página.",
                size = 14.sp, color = ColoresGrimorio.tenue, maxLines = 3,
            )
            Spacer(Modifier.height(24.dp))
            val avance = (minutos.toFloat() / Grimorio.MINUTOS_PARA_ABRIR).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(ColoresGrimorio.grisOscuro)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(avance).background(ColoresGrimorio.tenue))
            }
            Spacer(Modifier.height(8.dp))
            OnixText("${minutos.coerceAtMost(Grimorio.MINUTOS_PARA_ABRIR)} de ${Grimorio.MINUTOS_PARA_ABRIR} min", size = 12.sp, color = ColoresGrimorio.tenue)
        }
    }
}
