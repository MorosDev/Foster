package dev.moros.onix.grimorio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Song
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ConColoresDelGrimorio
import dev.moros.onix.ui.ElegirUnaSheet
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.tocableHundido
import java.time.LocalDate

/** Lo que se ve: una sección o, encima de Hoy, la página de un día. */
private data class Lugar(val seccion: Seccion, val pagina: String?)

/**
 * El Grimorio: pantalla completa con su propio fondo, sus secciones como palabras y su reproductor abajo. Todo gira
 * alrededor de un aro: los días del mes, las canciones de una página, los sellos, lo que falta para cada cápsula y las
 * horas en que escuchas. No usa el tema de Foster: sus colores son fijos.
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
    guardado: GuardadoDePaginas,
    onEstadisticas: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onSongMenu: (Song) -> Unit,
    /** Ya con la canción escogida: su nota y su fecha. */
    onSellar: (Song) -> Unit,
    onBack: () -> Unit,
    /** El truco escondido (vista previa de "Tu año en Foster"). */
    onSecreto: () -> Unit,
    /** Tocar su reproductor mientras suena: el reproductor GRANDE del Grimorio. */
    onAbrirReproductor: () -> Unit,
) {
    dev.moros.onix.theme.IconosDelSistemaClaros()
    val context = LocalContext.current
    LaunchedEffect(Unit) { Grimorio.asegurar(context) }
    val meta by Grimorio.meta.collectAsState()
    val paginas by Grimorio.paginas.collectAsState()
    val hoy = Grimorio.hoy()
    var seccion by rememberSaveable { mutableStateOf(Seccion.HOY) }
    var abierta by rememberSaveable { mutableStateOf<String?>(null) }
    var opciones by remember { mutableStateOf<String?>(null) }
    var eligiendo by remember { mutableStateOf(false) }
    // El día de arriba se recuerda al girar la pantalla o volver a Foster, pero no de un día para otro: abre en hoy.
    var diaVisto by rememberSaveable(hoy.toString()) { mutableIntStateOf(hoy.toEpochDay().toInt()) }
    val inicio by rememberUpdatedState(meta.inicio?.let { LocalDate.parse(it) } ?: hoy)
    val rueda = rememberRueda(diaVisto) { diasDeLaRueda(inicio, Grimorio.hoy()) }
    LaunchedEffect(rueda.lugar) { diaVisto = rueda.lugar }
    BackHandler {
        when {
            abierta != null -> abierta = null
            seccion != Seccion.HOY -> seccion = Seccion.HOY
            else -> onBack()
        }
    }
    fun tocar(p: PaginaGrimorio, aleatorio: Boolean = false) {
        if (p.fecha == fechaSonando) onTogglePlay()
        else Grimorio.cancionesDe(p, porId).takeIf { it.isNotEmpty() }?.let { onReproducir(p, it, 0, aleatorio) }
    }

    Box(Modifier.fillMaxSize().background(TintasGrimorio.noche).clickableSinOnda {}) {
        FondoDelGrimorio(hoy)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
            if (meta.inicio == null) {
                Cerrado(onBack)
                return@Column
            }
            AnimatedContent(
                Lugar(seccion, abierta),
                transitionSpec = {
                    // Abrir una página es acercarse al aro; volver, alejarse. Entre secciones solo se funde.
                    val dentro = targetState.pagina != null
                    val fuera = initialState.pagina != null
                    if (dentro == fuera) fadeIn(tween(220, 60)) togetherWith fadeOut(tween(120))
                    else (fadeIn(tween(260, 60)) + scaleIn(tween(320), if (dentro) 0.88f else 1.08f)) togetherWith
                        (fadeOut(tween(160)) + scaleOut(tween(220), if (dentro) 1.08f else 0.92f))
                },
                label = "seccion",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { l ->
                val p = l.pagina?.let { f -> paginas.firstOrNull { it.fecha == f } }
                if (p != null) {
                    PaginaDelDia(
                        p, porId, onBack = { abierta = null }, onOpciones = { opciones = p.fecha }, sonando = player.song, estaSonando = fechaSonando == p.fecha,
                        reproduciendo = player.isPlaying, onPlay = { tocar(p) }, onSecreto = onSecreto,
                    )
                } else when (l.seccion) {
                    Seccion.HOY -> HoyEnLaRueda(rueda, paginas, inicio, onAbrir = { abierta = it.fecha }, onBack = onBack) {
                        val vista = paginas.firstOrNull { it.dia.toEpochDay().toInt() == rueda.lugar }
                        if (vista != null) BotonDeOpciones { opciones = vista.fecha } else Spacer(Modifier.size(48.dp))
                    }
                    Seccion.SELLOS -> Sellos(meta, onBack)
                    Seccion.CAPSULAS -> Capsulas(porId, onPlaySongs, onSellar = { eligiendo = true }, onBack = onBack)
                    Seccion.RECUERDOS -> Recuerdos(porId, biblioteca, onPlaySongs, onSongMenu, onBack)
                    Seccion.NUMEROS -> Numeros(paginas, onEstadisticas, onBack)
                }
            }
            // Tocar "Hoy" estando ahí regresa la rueda a hoy, por lejos que hayas girado.
            if (abierta == null) Palabras(seccion, { if (it == seccion && it == Seccion.HOY) rueda.irA(hoy.toEpochDay().toInt()) else seccion = it })
            // Su reproductor: lo que suena; si no suena nada, la página abierta o el día que tienes arriba (o la de hoy).
            val frente = fechaSonando ?: abierta ?: LocalDate.ofEpochDay(rueda.lugar.toLong()).toString().takeIf { seccion == Seccion.HOY }
            val pagina = paginas.firstOrNull { it.fecha == frente } ?: paginas.lastOrNull()
            if (pagina != null) {
                ReproductorGrimorio(
                    pagina, porId, sonando = fechaSonando == pagina.fecha, player = player,
                    onEmpezar = { aleatorio -> tocar(pagina, aleatorio) }, onTogglePlay = onTogglePlay, onAbrir = onAbrirReproductor,
                )
            }
        }
        opciones?.let { f -> paginas.firstOrNull { it.fecha == f } }?.let { MenuDeLaPagina(it, guardado) { opciones = null } }
        if (eligiendo) ConColoresDelGrimorio {
            ElegirUnaSheet("¿Cuál guardas?", biblioteca, player.song, onElegir = { eligiendo = false; onSellar(it) }, onDismiss = { eligiendo = false })
        }
    }
}

/** Su reproductor de abajo: la cápsula con el disco grabado. Sin nada sonando, es la puerta a la página. */
@Composable
private fun ReproductorGrimorio(
    pagina: PaginaGrimorio,
    porId: Map<Long, Song>,
    sonando: Boolean,
    player: PlayerState,
    onEmpezar: (aleatorio: Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onAbrir: () -> Unit,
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
        onCentro = { if (sonando) onAbrir() else onEmpezar(false) },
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
