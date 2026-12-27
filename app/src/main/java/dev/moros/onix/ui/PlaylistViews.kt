package dev.moros.onix.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.outlined.Image
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import dev.moros.onix.data.tomar

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import kotlin.math.roundToInt
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import dev.moros.onix.theme.inicio
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.moros.onix.data.Artwork
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.nombreDeCarpeta
import androidx.compose.runtime.produceState
import dev.moros.onix.data.PortadasDePlaylist
import dev.moros.onix.data.Song
import dev.moros.onix.data.tonosDePlaylist
import dev.moros.onix.data.PortadaElegida
import dev.moros.onix.data.PortadasVivas
import dev.moros.onix.data.EstiloPortada
import dev.moros.onix.data.portadaElegida
import dev.moros.onix.data.imagenPropia
import dev.moros.onix.data.imagenesPropias
import dev.moros.onix.data.DentroPlaylist
import dev.moros.onix.data.ArribaPlaylist
import dev.moros.onix.data.QueSeVe
import dev.moros.onix.data.ListaPlaylist
import dev.moros.onix.data.FondoPlaylist
import dev.moros.onix.data.FundeSangre
import dev.moros.onix.data.fundeE
import dev.moros.onix.data.dentroE
import dev.moros.onix.data.fondoE
import dev.moros.onix.data.arribaE
import dev.moros.onix.data.queE
import dev.moros.onix.data.listaE
import dev.moros.onix.data.cadaSegundos
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberPortadaDePlaylist
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.LuzClara
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.biblioteca
import dev.moros.onix.theme.toColor
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

// ───────────────────────── Portada ─────────────────────────

/**
 * Una playlist con su marco (esquinas y orilla). Lo de adentro es [PortadaDePlaylistAdentro], la MISMA en todos lados.
 * [mosaico]: si no elegiste nada, cuatro portadas en vez de la primera (lo usan los mixes, que cambian cada día).
 */
@Composable
fun PlaylistCover(playlist: Playlist, canciones: List<Song>, size: Dp?, modifier: Modifier = Modifier, plana: Boolean = false, mosaico: Boolean = false) {
    val o = Onix.current
    val p = o.palette
    val shape = if (plana) RectangleShape else RoundedCornerShape(o.coverRadius + 2.dp)
    val base = if (size != null) modifier.size(size) else modifier.fillMaxWidth().aspectRatio(1f)
    Box(base.clip(shape).then(if (plana) Modifier else Modifier.border(1.dp, p.border, shape))) {
        PortadaDePlaylistAdentro(playlist, canciones, size ?: 240.dp, Modifier.fillMaxSize(), mosaicoSiNada = mosaico)
    }
}

/**
 * La portada de una playlist, sin marco: la usan la Biblioteca, el Inicio, "Sigue donde te quedaste", el Pasillo y
 * el editor, para que la que elijas se vea igual en todos lados. Imagen propia > canción elegida > mosaico > primera
 * canción. Sin ninguna portada: el tono de la playlist con su inicial.
 */
@Composable
internal fun PortadaDePlaylistAdentro(
    playlist: Playlist,
    canciones: List<Song>,
    lado: Dp,
    modifier: Modifier = Modifier,
    mosaicoSiNada: Boolean = false,
    /** Para el editor: la imagen que se acaba de elegir, antes de guardarla. */
    elegida: PortadaElegida = playlist.portadaElegida,
) {
    val fondo = playlist.color?.toColor() ?: Onix.inicio.linea
    val propia = rememberPortadaDePlaylist((elegida as? PortadaElegida.Imagen)?.nombre)
    // Los mixes cambian cada día: sin portada elegida van en mosaico (su "mix:" viene de Mix.comoPlaylist).
    val mosaicoPorDefecto = mosaicoSiNada || playlist.id.startsWith("mix:")
    val usarMosaico = propia == null && (elegida == PortadaElegida.Mosaico || (mosaicoPorDefecto && elegida == PortadaElegida.Primera))
    val cuadro = lado / 2
    val collage = rememberCollage(if (usarMosaico) canciones else emptyList(), cuadro)
    // La canción de la portada: la elegida si sigue en la playlist; si no (o si la imagen propia ya no está), la primera.
    val cancion = remember(elegida, canciones) {
        (elegida as? PortadaElegida.DeCancion)?.let { e -> canciones.firstOrNull { it.id == e.id } } ?: canciones.firstOrNull()
    }
    val estilo = (elegida as? PortadaElegida.Estilo)?.estilo
    if (estilo != null) {
        PortadaConEstilo(estilo, playlist, canciones, lado, modifier)
        return
    }
    Box(modifier.background(fondo), contentAlignment = Alignment.Center) {
        when {
            propia != null -> {
                Image(propia, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (LocalAlFrente.current) MovimientoDePortada(rememberVivaDeFoto((elegida as? PortadaElegida.Imagen)?.nombre), propia, anda = true)
            }
            usarMosaico && collage.size >= 4 -> Column(Modifier.fillMaxSize()) {
                listOf(0, 2).forEach { fila ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        listOf(fila, fila + 1).forEach { i ->
                            Box(Modifier.weight(1f).fillMaxHeight()) { ImagenSuave(rememberArtwork(collage[i].uri, cuadro), Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
            cancion != null -> {
                val arte = rememberArtwork(cancion.uri, lado)
                ImagenSuave(arte, Modifier.fillMaxSize())
                if (LocalAlFrente.current) MovimientoDePortada(rememberViva(cancion), arte, anda = true, origen = dev.moros.onix.data.Recortes.origen(cancion))
            }
            else -> OnixText(
                dev.moros.onix.data.inicial(playlist.nombre),
                size = (lado.value * .4f).coerceIn(12f, 96f).sp,
                color = Color.White.copy(alpha = .9f),
                weight = FontWeight.Bold,
            )
        }
    }
}

/** Una portada sin marco, para el mosaico. */
@Composable
private fun PortadaSimple(song: Song?, fondo: Color, lado: Dp) {
    val o = Onix.current
    val art = rememberArtwork(song?.uri, lado)
    Box(Modifier.fillMaxSize().background(fondo), contentAlignment = Alignment.Center) {
        if (art != null) {
            Image(art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Outlined.MusicNote, null, tint = o.palette.textSecondary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun PortadaDeAbanico(song: Song, lado: Dp) {
    PortadaSimple(song, Onix.current.palette.surface, lado)
    if (LocalAlFrente.current) MovimientoDePortada(rememberViva(song), rememberArtwork(song.uri, lado), anda = true, origen = dev.moros.onix.data.Recortes.origen(song))
}

/**
 * Las primeras 4 canciones de la lista (en su orden) que sí traen portada.
 * Revisa como máximo 24 para no leer toda la playlist.
 */
@Composable
private fun rememberCollage(canciones: List<Song>, lado: Dp): List<Song> {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { lado.roundToPx() }
    val ids = canciones.map { it.id }
    val clave = "${ids.take(24).joinToString(",")}@$px"
    // El mosaico ya armado se recuerda: al volver a la pantalla sale completo de una, sin rearmarse.
    val inicial = remember(clave) { collagesListos[clave] ?: emptyList() }
    val resultado by produceState(initialValue = inicial, clave) {
        // produceState no reinicia su valor al cambiar la clave: sin esto el mosaico viejo se quedaba al reordenar.
        if (inicial.isNotEmpty()) { value = inicial; return@produceState }
        val elegidas = mutableListOf<Song>()
        for (song in canciones.take(24)) {
            if (Artwork.load(context, song.uri, px) != null) elegidas += song
            if (elegidas.size == 4) break
        }
        collagesListos[clave] = elegidas
        value = elegidas
    }
    return resultado
}

private val collagesListos = java.util.concurrent.ConcurrentHashMap<String, List<Song>>()

fun cuantas(n: Int) = if (n == 1) "1 canción" else "$n canciones"

/** Duración completa: "2 horas y 59 minutos", "1 hora", "45 minutos". */
/** "1 h 41 min": para el renglón de datos de la playlist nueva (que no se parta en dos). */
fun duracionCorta(canciones: List<Song>): String {
    val totalMin = ((canciones.sumOf { it.durationMs } + 30_000) / 60_000).toInt()
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}

fun duracionTotal(canciones: List<Song>): String {
    val totalMin = ((canciones.sumOf { it.durationMs } + 30_000) / 60_000).toInt()
    val h = totalMin / 60
    val m = totalMin % 60
    fun horas(n: Int) = if (n == 1) "1 hora" else "$n horas"
    fun minutos(n: Int) = if (n == 1) "1 minuto" else "$n minutos"
    return when {
        h == 0 -> minutos(m)
        m == 0 -> horas(h)
        else -> "${horas(h)} y ${minutos(m)}"
    }
}

// ───────────────────────── En la biblioteca ─────────────────────────

/** Cómo va la playlist que está sonando: para que su fila se vaya llenando. */
data class ProgresoPl(val ids: List<Long>, val actualId: Long?, val durMs: Long)

/** Playlists fijadas arriba (por id; se recuerdan en el celular). */
object FijadasPl {
    var ids by androidx.compose.runtime.mutableStateOf<Set<String>>(emptySet())
        private set
    private var cargado = false

    fun cargar(c: android.content.Context) {
        if (cargado) return
        cargado = true
        ids = c.getSharedPreferences("playlists_fijadas", 0).getStringSet("ids", emptySet()).orEmpty().toSet()
    }

    fun alternar(c: android.content.Context, id: String) {
        cargar(c)
        ids = if (id in ids) ids - id else ids + id
        c.getSharedPreferences("playlists_fijadas", 0).edit().putStringSet("ids", ids).apply()
    }
}

@Composable
fun PlaylistRow(
    playlist: Playlist,
    canciones: List<Song>,
    showDivider: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    fijada: Boolean = false,
    progreso: ProgresoPl? = null,
    sonando: Boolean = false,
    onPlay: (() -> Unit)? = null,
) {
    // Las páginas del Grimorio guardadas llevan su propio diseño.
    if (playlist.grimorio != null) return dev.moros.onix.grimorio.FilaGrimorioGuardada(playlist, canciones.size, onClick, onLongClick)
    val o = Onix.current
    val p = o.palette
    // Solo la fila que suena lee la posición: el resto de la lista no se redibuja.
    val pos = if (progreso != null) dev.moros.onix.playback.LocalPosicion.current.collectAsState().value else 0L
    val fraccion = if (progreso == null || progreso.ids.isEmpty()) 0f else {
        // Avanza con cada canción: se llena con lo que llevas de la que suena y se reinicia al cambiar.
        if (progreso.durMs > 0) (pos.toFloat() / progreso.durMs).coerceIn(0f, 1f) else 0f
    }
    val e = o.biblioteca
    val forma = RoundedCornerShape(16.dp)
    val cancionActual = if (progreso != null) canciones.firstOrNull { it.id == progreso.actualId } else null
    val lugar = if (progreso != null && cancionActual != null) progreso.ids.indexOf(cancionActual.id) + 1 else 0
    // Color propio de la playlist para el relleno (el que eligió, o uno apagado fijo por su nombre).
    val tono = remember(playlist.id, playlist.color) { colorDeRelleno(playlist) }
    // Prototipo: .row = 72 de alto, 8 entre filas, 12 a los lados, tarjeta con tinte vino y línea suave.
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().height(72.dp)
                .toqueHundido(onClick, onLongClick, 0.98f)
                .clip(forma)
                .background(e.tarjeta)
                .drawBehind {
                    if (fraccion > 0f) {
                        drawRect(tono.copy(alpha = 0.3f), size = androidx.compose.ui.geometry.Size(size.width * fraccion, size.height))
                        drawRect(tono, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 3.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width * fraccion, 3.dp.toPx()))
                    }
                }
                .border(1.dp, e.lineaSuave, forma)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlaylistCover(playlist, canciones, 48.dp, mosaico = playlist.mixId != null)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                OnixText(playlist.nombre, size = o.text(16), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(2.dp))
                OnixText(
                    if (cancionActual != null && lugar > 0) "${cancionActual.title} · $lugar de ${progreso!!.ids.size}" else cuantas(canciones.size),
                    size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                )
            }
            if (playlist.carpeta != null) {
                Spacer(Modifier.width(8.dp))
                Icon(IconosBib.carpeta, "Carpeta", tint = p.textSecondary, modifier = Modifier.size(16.dp))
            }
            if (fijada) {
                Spacer(Modifier.width(8.dp))
                Icon(IconosBib.pin, "Fijada", tint = p.textSecondary, modifier = Modifier.size(16.dp))
            }
            if (onPlay != null && canciones.isNotEmpty()) {
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier.size(40.dp).tocableHundido(onPlay, hundir = 0.9f).background(e.principal, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (sonando) IconosBib.pausa else IconosBib.play, if (sonando) "Pausar" else "Reproducir", tint = e.sobrePrincipal,
                        modifier = Modifier.size(16.dp).then(if (sonando) Modifier else Modifier.padding(start = 1.dp)))
                }
            }
        }
    }
}

/** Color del relleno de una playlist que suena: el que le pusiste, o uno apagado elegido por su nombre (nunca el rojo). */
private fun colorDeRelleno(pl: Playlist): Color {
    pl.color?.let { hex -> runCatching { return Color(android.graphics.Color.parseColor(hex)) } }
    val tonos = listOf(0xFF5B8DEF, 0xFFE8A317, 0xFF3FB8AF, 0xFFC77DDB, 0xFF7BC47F, 0xFFF2784B, 0xFF4FB0D9)
    return Color(tonos[(pl.id.hashCode() and 0x7fffffff) % tonos.size])
}

@Composable
fun PlaylistTile(
    playlist: Playlist, canciones: List<Song>, onClick: () -> Unit, onLongClick: () -> Unit,
    fijada: Boolean = false, sonando: Boolean = false, onPlay: (() -> Unit)? = null,
) {
    if (playlist.grimorio != null) return dev.moros.onix.grimorio.CuadroGrimorioGuardado(playlist, canciones.size, onClick, onLongClick)
    val o = Onix.current
    val p = o.palette
    Column(Modifier.toqueSinOnda(onClick, onLongClick)) {
        Box {
            PlaylistCover(playlist, canciones, size = null, mosaico = playlist.mixId != null)
            if (fijada) Icon(Icons.Outlined.PushPin, "Fijada", tint = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(16.dp))
            if (onPlay != null && canciones.isNotEmpty()) {
                Box(Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                    ControlSlot(size = 40, onClick = onPlay) {
                        Box(Modifier.size(36.dp).background(Onix.inicio.botonFoto, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(if (sonando) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (sonando) "Pausar" else "Reproducir", tint = Onix.inicio.sobreBotonFoto, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        OnixText(playlist.nombre, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(2.dp))
        OnixText(cuantas(canciones.size), size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}

/** "Nueva playlist": primera fila (o primer cuadro) de la sección de playlists. */
@Composable
fun NuevaPlaylist(cuadro: Boolean, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val shape = RoundedCornerShape(o.coverRadius + 2.dp)
    if (cuadro) {
        Column(Modifier.clickableSinOnda(onClick)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).border(1.dp, p.borderStrong, shape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Add, null, tint = p.textSecondary, modifier = Modifier.size(32.dp)) }
            Spacer(Modifier.height(6.dp))
            OnixText("Nueva playlist", size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
    } else {
        FilaPunteada(
            icono = IconosBib.masFino, titulo = "Nueva playlist", sub = "Crea una con tus canciones", onClick = onClick,
        )
    }
}

/** Fila de orilla punteada (72 de alto, cuadro de 48 con el ícono, título 15 y subtítulo 13). */
@Composable
internal fun FilaPunteada(
    icono: androidx.compose.ui.graphics.vector.ImageVector, titulo: String, sub: String, onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null, derecha: (@Composable () -> Unit)? = null,
) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).height(72.dp)
            .then(
                when {
                    onLongClick != null -> Modifier.toqueHundido(onClick ?: {}, onLongClick, 0.98f)
                    onClick != null -> Modifier.tocableHundido(onClick, hundir = 0.98f)
                    else -> Modifier
                },
            )
            .bordePunteado(e.linea, 16.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).background(p.textPrimary.copy(alpha = 0.04f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Icon(icono, null, tint = p.textSecondary, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            OnixText(sub, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        if (derecha != null) {
            Spacer(Modifier.width(8.dp))
            derecha()
        }
    }
}

/**
 * Solo el ícono de la carpeta a la que está vinculada la playlist; tocarlo enseña su nombre un momento
 * (con el nombre siempre a la vista, la cabeza quedaba muy larga).
 */
@Composable
private fun IconoCarpetaVinculada(nombre: String, color: Color) {
    var ver by remember { mutableStateOf(false) }
    LaunchedEffect(ver) { if (ver) { delay(2500); ver = false } }
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).clickableSinOnda { ver = !ver }.padding(horizontal = 8.dp)
            .semantics { contentDescription = "Vinculada a la carpeta $nombre" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.animation.AnimatedVisibility(
            ver,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandHorizontally(expandFrom = Alignment.End),
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkHorizontally(shrinkTowards = Alignment.End),
        ) {
            OnixText(nombre, size = Onix.current.text(13), color = color, maxLines = 1, modifier = Modifier.padding(end = 8.dp))
        }
        Icon(Icons.Outlined.Folder, null, tint = color, modifier = Modifier.size(20.dp))
    }
}

/** Carpeta detectada que puede volverse playlist (fila punteada + "Crear"). Mantener presionada = ya no sugerirla. */
@Composable
internal fun CarpetaDetectada(carpeta: String, cantidad: Int, onCrear: () -> Unit, onIgnorar: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    val ruta = carpeta.trimEnd('/')
    FilaPunteada(
        icono = IconosBib.carpeta, titulo = nombreDeCarpeta(carpeta), sub = "$ruta · ${cuantas(cantidad)}",
        onClick = null, onLongClick = onIgnorar,
        derecha = {
            Box(
                Modifier.height(32.dp).tocableHundido(onCrear, hundir = 0.95f)
                    .background(e.velo, RoundedCornerShape(16.dp)).border(1.dp, e.linea, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { OnixText("Crear", size = o.text(13), color = p.textPrimary, weight = FontWeight.Bold) }
        },
    )
}

// ───────────────────────── Vista de playlist ─────────────────────────

/**
 * Vista de una playlist: portada a todo lo ancho que se desvanece hacia el fondo, título encima,
 * acciones (editar, a continuación, a la cola · aleatorio, play) y la lista.
 * Tocar una canción la reproduce; ⋮ abre su menú; mantener presionada y arrastrar la mueve.
 */
@Composable
fun PlaylistScreen(
    playlist: Playlist,
    canciones: List<Song>,
    player: PlayerState,
    perfil: Perfil,
    guardada: Boolean,
    onBack: () -> Unit,
    onPlay: (lista: List<Song>, inicio: Int, aleatorio: Boolean?) -> Unit,
    onSongMenu: (Song) -> Unit,
    onReorder: (List<Long>) -> Unit,
    /** Lo que suena salió de esta playlist/mix: el play de la cabecera es pausa/play (no la vuelve a empezar). */
    sonandoAqui: Boolean = false,
    onOpenMenu: () -> Unit,
    onEdit: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddSongs: () -> Unit,
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    /** Mixes y Favoritas: sin editar, agregar, reordenar ni menú de playlist. */
    soloLectura: Boolean = false,
    // ── Descargar lo que falta (canciones de internet) ──
    /** Cómo van "las que faltan" de esta playlist (null = no se están bajando). */
    avanceFaltantes: dev.moros.onix.data.Avance? = null,
    /** Cómo va cada canción de internet que se está bajando, por su ID de canción. */
    avancePorCancion: Map<Long, dev.moros.onix.data.Avance> = emptyMap(),
    onDescargar: (List<Song>) -> Unit = {},
    onDetenerFaltantes: () -> Unit = {},
    onDetenerCancion: (Song) -> Unit = {},
    /** Abrir directo en "elige cuáles descargar" (desde el ⋮ de la playlist). */
    empezarEligiendo: Boolean = false,
    onEligiendoUsado: () -> Unit = {},
    /** Solo en mixes: guardarlo como playlist (copia de hoy o que se siga actualizando). */
    onGuardar: (() -> Unit)? = null,
    /** Deslizar hacia abajo: volver a leer la música (por si algo no apareció). */
    onRefrescar: () -> Unit = {},
    /** Playlist que sigue un mix: es de solo lectura pero sí tiene ⋮ (para quitarla). */
    menuEnSoloLectura: Boolean = false,
    /** Compartir la playlist/álbum con un link de Foster (botón entre aleatorio y play). */
    onCompartir: (() -> Unit)? = null,
    /** Sugerencias al final (solo playlists propias): escuchar una sin agregarla y agregarla. */
    onProbarSugerencia: ((dev.moros.onix.data.Recomendacion) -> Unit)? = null,
    onAgregarSugerencia: ((dev.moros.onix.data.Recomendacion) -> Unit)? = null,
    onColaSugerencia: ((dev.moros.onix.data.Recomendacion) -> Unit)? = null,
    // ── Seleccionar varias (desde "Seleccionar varias" del ⋮ de una canción de esta playlist) ──
    /** ID de la canción con la que empieza la selección (null = no empezar). */
    seleccionarDesde: Long? = null,
    onSeleccionUsada: () -> Unit = {},
    onAgregarSeleccion: ((List<Song>) -> Unit)? = null,
    /** Quitarlas de la playlist (no del celular). Null en las de solo lectura. */
    onQuitarSeleccion: ((List<Song>) -> Unit)? = null,
    /** Borrarlas del celular (solo las que son archivos; las de internet no cuentan). */
    onBorrarSeleccion: ((List<Song>) -> Unit)? = null,
    /** Deslizar una canción: derecha = quitarla de la playlist; izquierda = a otra playlist. */
    onDeslizarQuitar: ((Song) -> Unit)? = null,
    onDeslizarAPlaylist: ((Song) -> Unit)? = null,
    onPlayDesdeRuleta: ((List<Song>, Int, List<Song>) -> Unit)? = null,
    onCambiarRuleta: ((List<Song>?) -> Unit)? = null,
    /** Modo DJ con esta playlist sonando: acomodar la cola así, desde la que suena. */
    onOrdenDj: ((List<Song>) -> Unit)? = null,
    /** Salta a una canción que ya está en la cola (índice real del reproductor), sin rehacerla. */
    onSaltarEnCola: ((Int) -> Unit)? = null,
    redisenada: Boolean = !soloLectura && onPlayDesdeRuleta != null,
) {
    MedirCuadros("Playlist")
    val o = Onix.current
    val p = o.palette
    // Seleccionar varias: null = no se está seleccionando.
    var marcadas by remember(playlist.id) { mutableStateOf<Set<Long>?>(null) }
    LaunchedEffect(seleccionarDesde) {
        if (seleccionarDesde != null) { marcadas = setOf(seleccionarDesde); onSeleccionUsada() }
    }
    val marcando = marcadas != null
    // Elegir cuáles descargar: casillas en las de internet y una barra arriba.
    var eligiendo by remember(playlist.id) { mutableStateOf(false) }
    var elegidas by remember(playlist.id) { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(empezarEligiendo) {
        if (empezarEligiendo) { eligiendo = true; onEligiendoUsado() }
    }
    BackHandler(onBack = onBack)
    BackHandler(enabled = eligiendo) { eligiendo = false; elegidas = emptySet() }
    BackHandler(enabled = marcando) { marcadas = null }
    // Faltan = de internet Y que de verdad no tienes (si ya la bajaste, aunque aquí siga como "de internet", no cuenta).
    // Si no falta ninguna, el ⬇ no aparece.
    val yaLaTengo = LocalYaLaTengo.current
    val faltantes = remember(canciones, yaLaTengo) {
        canciones.filter { s -> s.id < 0 && dev.moros.onix.data.Remotas.recomendacion(s)?.let { !yaLaTengo(it) } != false }
    }
    val actualId = player.song?.id
    // Sin internet, las canciones de internet se ven apagadas (al reproducir se brincan).
    val enLinea = dev.moros.onix.data.rememberHayInternet()
    val haptico = LocalHapticFeedback.current
    val densidad = LocalDensity.current

    var orden by remember(playlist.id) { mutableStateOf(canciones) }
    val listState = rememberLazyListState()
    // La mezcla vive fuera de la pantalla (por playlist): si sales y vuelves mientras suena revuelta, se sigue viendo igual.
    val mezclaIds = MezclasPlaylist.de(playlist.id)
    val mezclaActiva = mezclaIds != null
    // El Modo DJ usa la misma puerta que la ruleta, pero aquí la lista se sigue viendo como es: solo cambia la cola.
    val djActivo = MezclasPlaylist.esDj(playlist.id)
    val automixDelDj = LocalAutomixDelDj.current
    val ordenMezclado = remember(orden, mezclaIds) {
        val ids = mezclaIds
        if (ids == null) orden else {
            val porId = orden.associateBy { it.id }
            val usados = ids.toSet()
            ids.asList().mapNotNull { porId[it] } + orden.filterNot { it.id in usados }
        }
    }
    // La lista y el abanico comparten el recorrido real, anclado a la primera portada
    // de la mezcla para que seleccionar una canción no rote toda la lista.
    val ordenVisto = remember(ordenMezclado, mezclaActiva, sonandoAqui, player.shuffle, player.recorridoCola) {
        if (mezclaActiva && sonandoAqui && player.shuffle)
            cancionesEnRecorrido(ordenMezclado, player.recorridoCola.map { it.song.id })
        else ordenMezclado
    }
    val ordenEnLista = if (djActivo) orden else ordenVisto
    val playerActual by androidx.compose.runtime.rememberUpdatedState(player)
    val sigueSonandoAqui by androidx.compose.runtime.rememberUpdatedState(sonandoAqui)
    // Si esta playlist es la que suena y apagaste el aleatorio desde el reproductor, la mezcla se apaga también aquí.
    LaunchedEffect(sonandoAqui, player.shuffle) {
        if (!sonandoAqui || player.shuffle) return@LaunchedEffect
        delay(1000) // al empezar a sonar, el aleatorio tarda un momento en llegar del servicio
        if (MezclasPlaylist.de(playlist.id) != null) MezclasPlaylist.poner(playlist.id, null)
    }
    // ── Modo DJ ──
    val encima = LocalEncima.current
    var djAbierto by remember(playlist.id) { mutableStateOf(false) }
    var lugarDj by remember(playlist.id) { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val contextoDj = androidx.compose.ui.platform.LocalContext.current
    if (djAbierto && encima != null && onOrdenDj != null) {
        // Lo que había al abrir: si cambia de canción a media vista previa, la lista no debe brincar.
        val sonandoAlAbrir = remember { player.song?.takeIf { sonandoAqui && orden.any { s -> s.id == it.id } } }
        val enCola = remember { if (djActivo) ordenVisto else null }
        val listaAlAbrir = remember { orden }
        val escena by androidx.compose.runtime.rememberUpdatedState<@Composable () -> Unit> {
            EscenaModoDj(
                playlist.id, lugarDj, listaAlAbrir, enCola, sonandoAlAbrir,
                onEscuchar = { nueva ->
                    MezclasPlaylist.poner(playlist.id, nueva.map { it.id }.toLongArray(), dj = true)
                    if (sigueSonandoAqui && playerActual.song != null) onOrdenDj(nueva)
                    else onPlayDesdeRuleta?.invoke(orden, orden.indexOfFirst { it.id == nueva.first().id }.coerceAtLeast(0), nueva)
                    automixDelDj(true)
                    if (!soloLectura) dev.moros.onix.playback.AnalistaDj.aprender(contextoDj, playlist.id)
                },
                onQuitar = {
                    MezclasPlaylist.poner(playlist.id, null)
                    onCambiarRuleta?.invoke(null)
                    if (sigueSonandoAqui) automixDelDj(false)
                },
                onCerrar = { djAbierto = false },
            )
        }
        androidx.compose.runtime.DisposableEffect(Unit) {
            encima.value = { escena() }
            onDispose { encima.value = null }
        }
    }
    val foco = remember(playlist.id) { Animatable(0f) }
    val giro = remember(playlist.id) { Animatable(0f) }
    var girando by remember(playlist.id) { mutableStateOf(false) }
    var portadasProvisionales by remember(playlist.id) { mutableStateOf<List<Song>?>(null) }
    // Mientras gira la ruleta, el Pasillo recorre esta tira (de lo que se veía a lo que quedará) en vez de la lista.
    var cinta by remember(playlist.id) { mutableStateOf<CintaPasillo?>(null) }
    val alcanceRuleta = rememberCoroutineScope()
    fun iniciarDesdeVista(song: Song) {
        val indice = orden.indexOfFirst { it.id == song.id }
        if (indice < 0) return
        if (mezclaActiva && onPlayDesdeRuleta != null) {
            onPlayDesdeRuleta(orden, indice, ordenVisto)
            if (djActivo) automixDelDj(true)
        }
        else onPlay(orden, indice, if (redisenada) false else null)
    }
    // Si esta playlist ya suena: tocar la que suena = pausa/sigue; tocar una que viene en la cola salta a ella sin rehacer
    // la cola (así se respeta el aleatorio y lo que ves sigue siendo lo que va a sonar).
    fun tocarCancion(song: Song) {
        if (girando) return
        if (sonandoAqui && song.id == player.song?.id) { onTogglePlay(); return }
        val enCola = if (sonandoAqui) (if (mezclaActiva) player.recorridoCola else player.upNext)
            .firstOrNull { it.song.id == song.id } else null
        if (enCola != null && onSaltarEnCola != null) onSaltarEnCola(enCola.index) else iniciarDesdeVista(song)
    }

    // "Ibas en la N": la última canción de esta playlist que sonó, si quedó a medias (no si ya suena aquí).
    val ibasEn = remember(orden, sonandoAqui, redisenada) {
        if (!redisenada || sonandoAqui || orden.size < 3) null else {
            val ultimas = dev.moros.onix.data.UltimasEscuchas(dev.moros.onix.data.PlayLog.enMemoria.orEmpty())
            val esta = dev.moros.onix.data.claveDePlaylist(playlist.id)
            var mejor = 0L
            var indice = -1
            orden.forEachIndexed { i, s -> val t = ultimas.en(esta, s.id); if (t > mejor) { mejor = t; indice = i } }
            if (indice in 1 until orden.lastIndex) indice to orden[indice] else null
        }
    }

    // El abanico usa exactamente la misma lista; el foco, no el orden, sigue a la canción.
    val actualAbanico = player.song?.takeIf { redisenada && sonandoAqui && ordenVisto.any { s -> s.id == it.id } }
    val baseAbanico = ordenVisto
    var abanicoVisto by remember(playlist.id) { mutableStateOf(baseAbanico) }
    val ultimaSonando = remember(playlist.id) { longArrayOf(actualAbanico?.id ?: Long.MIN_VALUE) }
    val volverAlActual = remember(playlist.id) { booleanArrayOf(actualAbanico != null) }
    LaunchedEffect(baseAbanico, girando, actualAbanico?.id) {
        if (girando) return@LaunchedEffect
        val antes = abanicoVisto
        val nueva = baseAbanico
        val cambioCancion = actualAbanico != null && actualAbanico.id != ultimaSonando[0]
        ultimaSonando[0] = actualAbanico?.id ?: Long.MIN_VALUE
        if (cambioCancion) volverAlActual[0] = true
        if (antes.map { it.id } != nueva.map { it.id }) {
            val enfrente = antes.getOrNull(Math.floorMod(foco.value.roundToInt(), antes.size.coerceAtLeast(1)))?.id
            val j = nueva.indexOfFirst { it.id == enfrente }.coerceAtLeast(0)
            foco.snapTo(j.toFloat())
        }
        abanicoVisto = nueva
        if (actualAbanico != null && volverAlActual[0] && nueva.isNotEmpty()) {
            val destino = faseCercana(foco.value, nueva.indexOfFirst { it.id == actualAbanico.id }, nueva.size)
            if (foco.value != destino) foco.animateTo(destino, tween(520, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
        volverAlActual[0] = false
    }
    // La portada que está enfrente pone la luz de fondo (como el Inicio).
    val enfrenteAbanico by remember(playlist.id) {
        derivedStateOf {
            // En un giro, el fondo va directo a la que quedará enfrente: seguir cada portada que pasa
            // apilaba fundidos de imágenes borrosas y trababa el giro.
            cinta?.let { c -> return@derivedStateOf c.canciones.getOrNull(c.hasta) }
            val l = portadasProvisionales ?: abanicoVisto
            l.getOrNull(Math.floorMod(foco.value.roundToInt(), l.size.coerceAtLeast(1)))
        }
    }
    val reorden = rememberReorderState(
        lista = listState,
        sePuedeMover = { it is Long },
        onMove = { desde, hacia ->
            val i = orden.indexOfFirst { it.id == desde }
            val j = orden.indexOfFirst { it.id == hacia }
            if (i >= 0 && j >= 0) orden = orden.toMutableList().apply { add(j, removeAt(i)) }
        },
        onEnd = { if (orden.map { it.id } != canciones.map { it.id }) onReorder(orden.map { it.id }) },
    )
    LaunchedEffect(canciones) {
        if (reorden.arrastrando == null) orden = canciones
    }

    // Fondo de la playlist: carbón con grano y, detrás del abanico, la portada de enfrente desenfocada.
    val estiloInicio = Onix.inicio
    val fondoCarbon = if (redisenada) estiloInicio.fondo else p.background
    // Mientras no suena ni está revuelta, la primera carta del Pasillo es la portada de la playlist (la que elegiste).
    val portadaEnId = orden.firstOrNull()?.id?.takeIf { redisenada && !sonandoAqui && !mezclaActiva && portadasProvisionales == null }
    val imagenPropia = rememberPortadaDePlaylist(playlist.imagenPropia?.takeIf { redisenada })
    val cancionDePortada = (playlist.portadaElegida as? PortadaElegida.DeCancion)?.let { e -> orden.firstOrNull { it.id == e.id } }
    val enfrenteEsPortada = cinta?.let { it.hasta in it.portadas } ?: (enfrenteAbanico?.id != null && enfrenteAbanico?.id == portadaEnId)
    val artEnfrente = rememberArtwork(
        (if (enfrenteEsPortada && cancionDePortada != null) cancionDePortada else enfrenteAbanico)?.takeIf { redisenada }?.uri, 48.dp,
    )
    val portadaEnfrente = if (enfrenteEsPortada && imagenPropia != null) imagenPropia else artEnfrente
    // El tono elegido pinta la luz, la ruleta y la barra; en automático la luz es la portada de enfrente desenfocada.
    val tonoElegido = playlist.color?.toColor()?.takeIf { redisenada }

    // Cómo se ve por dentro (lo elegido en el editor).
    val dentroPl = playlist.dentroE
    val arribaDentro = dentroPl.arribaE
    val queDentro = dentroPl.queE
    val fotosDentro = dentroPl.fotos
    val focoFotos = remember(playlist.id) { Animatable(0f) }
    var fotoSangre by remember(playlist.id) { mutableIntStateOf(0) }
    LaunchedEffect(arribaDentro, queDentro, fotosDentro.size, dentroPl.cadaSegundos) {
        if (arribaDentro != ArribaPlaylist.SANGRE || queDentro != QueSeVe.FOTOS || fotosDentro.size < 2) return@LaunchedEffect
        while (true) {
            delay(dentroPl.cadaSegundos * 1000L)
            fotoSangre += 1
        }
    }
    // Lo que suena aquí, o la portada si no suena nada de esta playlist.
    val imagenSuena: ImagenArriba = actualAbanico?.let { ImagenArriba.DeCancion(it) } ?: ImagenArriba.Portada
    // En el abanico: la de enfrente sigue al foco (que sigue a la que suena), con la portada en su lugar si no suena.
    val cancionEnfrente = abanicoVisto.takeIf { it.isNotEmpty() }?.let { l -> l[Math.floorMod(foco.value.roundToInt(), l.size)] }
    // La rueda del abanico: todas, en el orden de la cola (o tus fotos); el foco dice cuál va enfrente.
    val fotosEnRueda = queDentro == QueSeVe.FOTOS && fotosDentro.isNotEmpty()
    val imagenesRueda: List<ImagenArriba> = if (fotosEnRueda) {
        fotosDentro.map { ImagenArriba.Foto(it) }
    } else {
        abanicoVisto.map { song -> if (song.id == portadaEnId) ImagenArriba.Portada else ImagenArriba.DeCancion(song) }
            .ifEmpty { listOf(ImagenArriba.Portada) }
    }
    val focoRueda = if (fotosEnRueda) focoFotos else foco
    val imagenArriba: ImagenArriba = when {
        queDentro == QueSeVe.FOTOS && fotosDentro.isNotEmpty() -> when (arribaDentro) {
            ArribaPlaylist.SANGRE -> ImagenArriba.Foto(fotosDentro[Math.floorMod(fotoSangre, fotosDentro.size)])
            else -> ImagenArriba.Foto(fotosDentro[Math.floorMod(focoFotos.value.roundToInt(), fotosDentro.size)])
        }
        arribaDentro == ArribaPlaylist.ABANICO -> imagenesRueda[Math.floorMod(focoRueda.value.roundToInt(), imagenesRueda.size)]
        queDentro == QueSeVe.SUENA || queDentro == QueSeVe.CON_CADA -> imagenSuena
        else -> ImagenArriba.Portada
    }
    // La luz de fondo: en el Pasillo de canciones, la portada de enfrente (como siempre); en los demás, lo de arriba.
    val pasilloDeCanciones = arribaDentro == ArribaPlaylist.PASILLO && queDentro != QueSeVe.FOTOS
    val luzOtra = rememberBitmapArriba(if (redisenada && !pasilloDeCanciones) imagenArriba else null, playlist, orden, 48.dp)
    val tonoAuto = rememberTonoDePlaylist(playlist, orden)
    // "A sangre · Con sus colores": toda la página toma el tono de la foto, para que su orilla no tenga dónde cortarse.
    val fundeSangre = dentroPl.fundeE
    val conTonoDeSangre = redisenada && arribaDentro == ArribaPlaylist.SANGRE && fundeSangre == FundeSangre.COLORES
    val tonoFoto by produceState<Color?>(null, luzOtra, conTonoDeSangre) {
        val b = luzOtra?.takeIf { conTonoDeSangre } ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { colorDominante(b) }
            ?.let { tonoDeSangre(it, estiloInicio.oscuro) }
    }
    val fondoPl by androidx.compose.animation.animateColorAsState(
        if (conTonoDeSangre) tonoFoto ?: fondoCarbon else fondoCarbon, tween(1600), label = "fondoPlaylist",
    )
    fun tocarArriba() {
        if (sonandoAqui) onTogglePlay() else ordenVisto.firstOrNull()?.let { iniciarDesdeVista(it) }
    }
    val granoPl = remember { dev.moros.onix.grimorio.granoDePapel() }
    val pincelGranoPl = remember(granoPl) {
        androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(granoPl, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(fondoPl)
            .then(
                if (!redisenada) Modifier else Modifier
                    .drawWithContent { drawContent(); if (estiloInicio.caracter.grano > 0f) drawRect(pincelGranoPl, alpha = estiloInicio.caracter.grano) },
            )
            .clickableSinOnda {}, // no deja pasar toques a la biblioteca
    ) {
        // "A sangre" no lleva luz detrás: la foto misma es el fondo (con la luz, la foto se veía pegada encima).
        if (redisenada && playlist.fondoE != FondoPlaylist.LISO && arribaDentro != ArribaPlaylist.SANGRE) {
            val conTono = playlist.fondoE == FondoPlaylist.TONO
            FondoDeAbanico(
                if (pasilloDeCanciones) portadaEnfrente else luzOtra, fondoPl,
                if (conTono) tonoElegido ?: tonoAuto else null,
            ) {
                if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE
            }
        }
        Column(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val ladoPortada = if (redisenada) 256.dp else maxWidth
                val ladoPortadaPx = with(densidad) { ladoPortada.toPx() }
                // La barra de arriba se vuelve sólida cuando la portada ya se fue.
                val barraSolida by remember {
                    derivedStateOf {
                        listState.firstVisibleItemIndex > 0 ||
                            listState.firstVisibleItemScrollOffset > with(densidad) { (ladoPortada * 0.6f).toPx() }
                    }
                }

                // Deslizar hacia abajo: vuelve a leer la música del celular y la playlist.
                var refrescandoPl by remember { mutableStateOf(false) }
                val alcancePl = androidx.compose.runtime.rememberCoroutineScope()
                DeslizarParaRefrescar(
                    refrescando = refrescandoPl,
                    onRefrescar = {
                        refrescandoPl = true
                        onRefrescar()
                        alcancePl.launch { kotlinx.coroutines.delay(800); refrescandoPl = false }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = o.space(1) + LocalEspacioMini.current),
                ) {
                    item(key = "cabecera") {
                        Cabecera(
                            playlist = playlist,
                            canciones = canciones,
                            perfil = perfil,
                            guardada = guardada,
                            soloLectura = soloLectura,
                            faltan = faltantes.size,
                            avanceFaltantes = avanceFaltantes,
                            onDescargarFaltantes = { onDescargar(faltantes) },
                            onDetenerFaltantes = onDetenerFaltantes,
                            onElegir = { eligiendo = true },
                            onGuardar = onGuardar,
                            onEdit = onEdit,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onShuffle = { if (orden.isNotEmpty()) onPlay(orden, orden.indices.random(), true) },
                            onPlay = {
                                if (girando) Unit
                                else if (sonandoAqui) onTogglePlay()
                                else if (redisenada) ordenVisto.firstOrNull()?.let { iniciarDesdeVista(it) }
                                else if (orden.isNotEmpty()) onPlay(orden, 0, false)
                            },
                            reproduciendo = sonandoAqui && player.isPlaying,
                            onCompartir = onCompartir,
                            ibasEn = ibasEn,
                            onIbasEn = { ibasEn?.let { tocarCancion(it.second) } },
                            desplazado = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 100_000f },
                            abanico = if (redisenada) ({ textos ->
                                // "A sangre" empieza hasta arriba, detrás de la barra; los demás, debajo de ella.
                                if (arribaDentro != ArribaPlaylist.SANGRE) Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(48.dp))
                                when {
                                    arribaDentro == ArribaPlaylist.SANGRE -> ArribaSangre(
                                        imagenArriba,
                                        // Se mueve mientras suena (tus fotos pasan solas, suene o no).
                                        mueve = queDentro != QueSeVe.QUIETA && (queDentro == QueSeVe.FOTOS || (sonandoAqui && player.isPlaying)),
                                        fundeSangre, fondoPl, playlist, orden,
                                        puntos = if (queDentro == QueSeVe.FOTOS) Math.floorMod(fotoSangre, fotosDentro.size) to fotosDentro.size else null,
                                    ) { Box(Modifier.align(Alignment.BottomStart)) { textos() } }
                                    arribaDentro == ArribaPlaylist.MINIMA -> ArribaMinima(actualAbanico, abanicoVisto, playlist, orden) { textos() }
                                    arribaDentro == ArribaPlaylist.PORTADA -> ArribaPortadaSola(imagenArriba, sonando = sonandoAqui && player.isPlaying, playlist, orden, ::tocarArriba)
                                    arribaDentro == ArribaPlaylist.DISCO -> ArribaDisco(imagenArriba, girando = sonandoAqui && player.isPlaying, abanicoVisto, playlist, orden, ::tocarArriba)
                                    arribaDentro == ArribaPlaylist.ABANICO -> ArribaAbanico(imagenesRueda, { focoRueda.value }, playlist, orden) { i, alFrente ->
                                        // La de enfrente hace lo de siempre; una de los lados se pone (si es canción).
                                        if (alFrente) cancionEnfrente?.let { tocarCancion(it) } ?: tocarArriba()
                                        else (imagenesRueda.getOrNull(i) as? ImagenArriba.DeCancion)?.let { tocarCancion(it.song) }
                                    }
                                    queDentro == QueSeVe.FOTOS -> PasilloDeCartas(
                                        fotosDentro, focoFotos, girando = false,
                                        descripcion = { "Tu foto" },
                                        carta = { _, nombre, lado -> PintarImagenArriba(ImagenArriba.Foto(nombre), playlist, orden, lado, Modifier.fillMaxSize()) },
                                    ) { paso ->
                                        if (!focoFotos.isRunning) alcanceRuleta.launch {
                                            focoFotos.animateTo(focoFotos.value.roundToInt() + paso.toFloat(), tween(280))
                                        }
                                    }
                                    else -> {
                                        if (ordenVisto.isEmpty()) {
                                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                PlaylistCover(playlist, emptyList(), 192.dp, mosaico = false)
                                            }
                                        } else {
                                          val c = cinta
                                          val lista = portadasProvisionales ?: abanicoVisto
                                          PasilloPlaylist(
                                            c?.canciones ?: lista, foco, girando,
                                            esPortada = if (c != null) ({ it in c.portadas }) else ({ lista.getOrNull(it)?.id == portadaEnId }),
                                            portada = { PortadaDePlaylistAdentro(playlist, orden, 216.dp, Modifier.fillMaxSize()) },
                                            lados = c?.lados ?: lista.size,
                                            precargarCerca = c?.hasta,
                                            onTocar = { song -> if (!girando && !marcando && !eligiendo) tocarCancion(song) },
                                        ) { paso ->
                                            if (!foco.isRunning && !girando) alcanceRuleta.launch {
                                                foco.animateTo(foco.value.roundToInt() + paso.toFloat(), tween(280))
                                            }
                                          }
                                        }
                                    }
                                }
                            }) else null,
                            ruleta = if (redisenada && ordenVisto.isNotEmpty()) ({
                                val alGirar: () -> Unit = {
                                    if (!girando && !foco.isRunning) {
                                        girando = true
                                        alcanceRuleta.launch {
                                            var final: Pair<List<Song>, Int>? = null
                                            try {
                                                val antes = abanicoVisto
                                                val enfrente = Math.floorMod(foco.value.roundToInt(), antes.size.coerceAtLeast(1))
                                                if (mezclaActiva && !djActivo) {
                                                    // Quitar la ruleta: las portadas se rebobinan hacia el orden de la playlist
                                                    // y frenan en la que suena (o en la primera, con su portada).
                                                    val destino = orden.indexOfFirst { sigueSonandoAqui && it.id == playerActual.song?.id }.coerceAtLeast(0)
                                                    val portadaAlFinal = orden.firstOrNull()?.id?.takeIf { !sigueSonandoAqui }
                                                    val t = armarCinta(antes, enfrente, orden, destino, recorrido = 9, haciaAtras = true,
                                                        portadaAntes = portadaEnId, portadaDespues = portadaAlFinal)
                                                    final = orden to destino
                                                    cinta = t
                                                    foco.snapTo(t.desde.toFloat())
                                                    portadasProvisionales = orden
                                                    MezclasPlaylist.poner(playlist.id, null)
                                                    onCambiarRuleta?.invoke(null)
                                                    val suave = CubicBezierEasing(.4f, 0f, .2f, 1f)
                                                    launch { giro.animateTo(kotlin.math.round(giro.value / 360f) * 360f - 360f, tween(1300, easing = suave)) }
                                                    foco.animateTo(t.hasta.toFloat(), tween(1300, easing = suave))
                                                } else {
                                                    val nueva = orden.shuffled().let { lista ->
                                                        if (lista.map { it.id } == orden.map { it.id }) lista.drop(1) + lista.take(1) else lista
                                                    }
                                                    // El recorrido se resuelve antes de girar, con las mismas reglas que el servicio
                                                    // (historial y huecos manuales no se pierden), para frenar justo en la que suena.
                                                    val estado = playerActual
                                                    val real = if (sigueSonandoAqui) predecirRecorridoRuleta(nueva, estado) else nueva
                                                    val destino = real.indexOfFirst { sigueSonandoAqui && it.id == estado.song?.id }.coerceAtLeast(0)
                                                    val t = armarCinta(antes, enfrente, real, destino, recorrido = 10, haciaAtras = false,
                                                        portadaAntes = portadaEnId)
                                                    final = real to destino
                                                    cinta = t
                                                    foco.snapTo(t.desde.toFloat())
                                                    portadasProvisionales = real
                                                    if (djActivo && sigueSonandoAqui) automixDelDj(false)
                                                    MezclasPlaylist.poner(playlist.id, nueva.map { it.id }.toLongArray())
                                                    onCambiarRuleta?.invoke(nueva)
                                                    // Arranca suave, toma vuelo y frena largo: como una ruleta que se va quedando.
                                                    val ruleta = CubicBezierEasing(.5f, 0f, .15f, 1f)
                                                    val angulo = giro.value
                                                    launch { giro.animateTo(angulo + 1320f, tween(1800, easing = ruleta)) }
                                                    foco.animateTo(t.hasta.toFloat(), tween(1800, easing = ruleta))
                                                }
                                            } finally {
                                                // Las cartas a la vista al final de la tira son las mismas que en la lista nueva:
                                                // el cambio de una a otra no se ve.
                                                final?.let { (lista, d) ->
                                                    abanicoVisto = lista
                                                    runCatching { withContext(NonCancellable) { foco.snapTo(d.toFloat()) } }
                                                }
                                                cinta = null
                                                // El giro ya aterrizó en la actual: no iniciar otro desplazamiento.
                                                volverAlActual[0] = false
                                                portadasProvisionales = null
                                                girando = false
                                            }
                                        }
                                    }
                                }
                                val puede = !girando && !foco.isRunning && !marcando && !eligiendo && orden.size > 1
                                BotonRuletaPlaylist(giro, mezclaActiva && !djActivo, puede, alGirar, lado = 48.dp, tono = tonoElegido)
                            }) else null,
                        )
                    }
                    if (!soloLectura && redisenada && !eligiendo && !marcando) item(key = "agregar-fila") {
                        // "Agregar canción" es una fila más de la lista, sin caja.
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(64.dp).clip(RoundedCornerShape(16.dp))
                                .clickableSinOnda(onAddSongs).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(p.textPrimary.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Add, null, tint = p.textPrimary, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(16.dp))
                            OnixText("Agregar canción", size = o.text(16), color = p.textSecondary, weight = FontWeight.SemiBold,
                                align = TextAlign.Start, modifier = Modifier.weight(1f))
                        }
                    }
                    if (!soloLectura && !redisenada && !eligiendo && !marcando) item(key = "agregar") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.surface)
                                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                                .clickableSinOnda(onAddSongs)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(40.dp).background(p.textPrimary.copy(alpha = .12f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Filled.Add, null, tint = p.textPrimary) }
                            Spacer(Modifier.width(o.space(2)))
                            OnixText("Agregar una canción", size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        }
                    }
                    if (redisenada && canciones.isNotEmpty()) item(key = "titulo-canciones") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp).height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OnixText("CANCIONES", size = o.text(13), color = p.textSecondary, weight = FontWeight.Bold,
                                align = TextAlign.Start, modifier = Modifier.weight(1f))
                            playlist.carpeta?.let { carpeta -> IconoCarpetaVinculada(nombreDeCarpeta(carpeta), p.textSecondary) }
                            if (onOrdenDj != null && encima != null && orden.size > 2 && !eligiendo && !marcando) {
                                BotonModoDj(djActivo, djAbierto, onLugar = { lugarDj = it }) {
                                    if (!girando) {
                                        haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        djAbierto = true
                                    }
                                }
                            }
                        }
                    }
                    if (canciones.isEmpty()) {
                        item(key = "vacia") {
                            Column(Modifier.fillMaxWidth().padding(vertical = o.space(4)), horizontalAlignment = Alignment.CenterHorizontally) {
                                OnixText(if (soloLectura) "Aquí no hay nada todavía" else "Esta playlist está vacía", size = o.text(16), color = p.textPrimary, weight = FontWeight.Medium)
                                if (!soloLectura) {
                                    Spacer(Modifier.height(6.dp))
                                    OnixText("Agrega canciones desde aquí o desde tu biblioteca", size = o.text(13), color = p.textSecondary)
                                }
                            }
                        }
                    }
                    itemsIndexed(portadasProvisionales ?: ordenEnLista, key = { _, s -> s.id }) { i, song ->
                        val arrastrada = reorden.arrastrando == song.id
                        Box(
                            Modifier
                                .padding(horizontal = 8.dp)
                                .alpha(if ((song.id < 0 && !enLinea) || (eligiendo && song.id >= 0)) 0.4f else 1f)
                                .then(
                                    if (arrastrada) {
                                        Modifier
                                            .zIndex(1f)
                                            .graphicsLayer { translationY = reorden.desplazamiento }
                                            .background(p.surface, RoundedCornerShape(10.dp))
                                            .border(1.dp, p.borderStrong, RoundedCornerShape(10.dp))
                                    } else {
                                        Modifier.animateItem()
                                    },
                                ),
                        ) {
                            val sinDeslizar = eligiendo || marcando || arrastrada || girando
                            Deslizable(
                                clave = song.id,
                                derecha = if (sinDeslizar || soloLectura) null else onDeslizarQuitar?.let { f ->
                                    AccionDeslizar("Quitar", Icons.Outlined.RemoveCircleOutline, peligro = true, seVa = true) { f(song) }
                                },
                                izquierda = if (sinDeslizar) null else onDeslizarAPlaylist?.let { f ->
                                    AccionDeslizar("A otra playlist", Icons.AutoMirrored.Outlined.PlaylistAdd, peligro = false, seVa = false) { f(song) }
                                },
                            ) {
                            SongRow(
                                song,
                                isCurrent = song.id == actualId,
                                isPlaying = player.isPlaying,
                                showDivider = false,
                                selecting = (eligiendo && song.id < 0) || marcando,
                                selected = song.id in elegidas || song.id in marcadas.orEmpty(),
                                nueva = redisenada,
                                numero = if (redisenada && dentroPl.listaE != ListaPlaylist.PORTADAS) i + 1 else null,
                                conPortada = !redisenada || dentroPl.listaE != ListaPlaylist.NUMEROS,
                                onClick = {
                                    if (marcando) {
                                        val m = marcadas.orEmpty()
                                        marcadas = if (song.id in m) m - song.id else m + song.id
                                    } else if (!eligiendo) {
                                        if (redisenada) tocarCancion(song) else onPlay(orden, i, null)
                                    } else if (song.id < 0) {
                                        elegidas = if (song.id in elegidas) elegidas - song.id else elegidas + song.id
                                    }
                                },
                                onLongClick = null,
                                subtitle = listOf(song.artist, if (song.id < 0) "de internet" else "", tiempo(song.durationMs))
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                modifier = if (soloLectura || eligiendo || marcando || mezclaActiva || girando) Modifier else Modifier.arrastrarAlMantener(reorden, song.id) {
                                    haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                trailing = {
                                    // Solo las que no tienes llevan el ⬇ (gris); se vuelve progreso con cuadrito para detener.
                                    if (song.id < 0 && !eligiendo && !marcando) {
                                        BotonDescargaO(
                                            rec = dev.moros.onix.data.Remotas.recomendacion(song),
                                            avance = avancePorCancion[song.id],
                                            onDescargar = { onDescargar(listOf(song)) },
                                            onDetener = { onDetenerCancion(song) },
                                            tam = 40,
                                            conFondo = false,
                                        )
                                    }
                                    if (!eligiendo && !marcando) {
                                        ControlSlot(size = 40, onClick = { onSongMenu(song) }) {
                                            Icon(Icons.Filled.MoreVert, "Opciones de ${song.title}", tint = p.textSecondary, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                },
                            )
                            }
                        }
                    }
                    if (!soloLectura && !eligiendo && !marcando && onAgregarSugerencia != null) {
                        item(key = "sugerencias") {
                            SugerenciasPlaylist(playlist.id, playlist.nombre, orden, onProbarSugerencia, onAgregarSugerencia, onColaSugerencia,
                                pausar = { if (player.isPlaying) onTogglePlay() })
                        }
                    }
                }
                }

                // Barra flotante: atrás y menú. Sobre la portada lleva círculos oscuros para leerse
                // con cualquier imagen; al bajar, se vuelve sólida con el nombre.
                if (marcando) {
                    val m = marcadas.orEmpty()
                    val elegidasAhora = orden.filter { it.id in m }
                    val todas = orden.isNotEmpty() && orden.all { it.id in m }
                    // Del celular solo se borran archivos (las de internet no están en tu celular).
                    val borrables = elegidasAhora.filter { it.id >= 0 }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(fondoPl)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = o.space(1), vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ControlSlot(onClick = { marcadas = null }) {
                            Icon(Icons.Filled.Close, "Salir de selección", tint = p.textPrimary)
                        }
                        OnixText(
                            if (m.size == 1) "1 seleccionada" else "${m.size} seleccionadas",
                            size = o.text(15),
                            color = p.textPrimary,
                            weight = FontWeight.SemiBold,
                            align = TextAlign.Start,
                            numerosFijos = false,
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                        OnixText(
                            if (todas) "Ninguna" else "Todas",
                            size = o.text(14),
                            color = p.textSecondary,
                            weight = FontWeight.Medium,
                            modifier = Modifier
                                .clickableSinOnda { marcadas = if (todas) emptySet() else orden.map { it.id }.toSet() }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                        )
                        val activo = p.textPrimary
                        val apagado = p.textSecondary.copy(alpha = 0.5f)
                        if (onAgregarSeleccion != null) {
                            ControlSlot(onClick = { if (elegidasAhora.isNotEmpty()) { onAgregarSeleccion(elegidasAhora); marcadas = null } }) {
                                Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, "Agregar a otra playlist", tint = if (elegidasAhora.isNotEmpty()) activo else apagado)
                            }
                        }
                        if (onQuitarSeleccion != null && !soloLectura) {
                            ControlSlot(onClick = { if (elegidasAhora.isNotEmpty()) { onQuitarSeleccion(elegidasAhora); marcadas = null } }) {
                                Icon(Icons.Outlined.RemoveCircleOutline, "Quitar de la playlist", tint = if (elegidasAhora.isNotEmpty()) activo else apagado)
                            }
                        }
                        if (onBorrarSeleccion != null) {
                            ControlSlot(onClick = { if (borrables.isNotEmpty()) { onBorrarSeleccion(borrables); marcadas = null } }) {
                                Icon(Icons.Outlined.DeleteOutline, "Borrar del celular", tint = if (borrables.isNotEmpty()) activo else apagado)
                            }
                        }
                    }
                } else if (eligiendo) {
                    // Barra para elegir cuáles descargar.
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(fondoPl)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = o.space(1), vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ControlSlot(onClick = { eligiendo = false; elegidas = emptySet() }) {
                            Icon(Icons.Filled.Close, "Cancelar", tint = p.textPrimary)
                        }
                        OnixText(
                            if (elegidas.isEmpty()) "Elige cuáles descargar" else "${elegidas.size} elegidas",
                            size = o.text(16),
                            color = p.textPrimary,
                            weight = FontWeight.SemiBold,
                            align = TextAlign.Start,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                        OnixText(
                            if (elegidas.size == faltantes.size && faltantes.isNotEmpty()) "Ninguna" else "Todas",
                            size = o.text(14),
                            color = p.textSecondary,
                            weight = FontWeight.Medium,
                            modifier = Modifier
                                .clickableSinOnda {
                                    elegidas = if (elegidas.size == faltantes.size) emptySet() else faltantes.map { it.id }.toSet()
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                        OnixText(
                            "Descargar",
                            size = o.text(14),
                            color = if (elegidas.isEmpty()) p.textSecondary else p.textPrimary,
                            weight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickableSinOnda {
                                    if (elegidas.isNotEmpty()) {
                                        onDescargar(faltantes.filter { it.id in elegidas })
                                        eligiendo = false
                                        elegidas = emptySet()
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                } else Row(
                    Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            // Se va volviendo sólida conforme bajas (antes cambiaba de golpe).
                            val d = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE
                            val f = ((d - ladoPortadaPx * 0.35f) / (ladoPortadaPx * 0.3f)).coerceIn(0f, 1f)
                            // Con tono elegido, la barra sólida lleva un poco de él (se reconoce la playlist al bajar).
                            drawRect((tonoElegido?.let { androidx.compose.ui.graphics.lerp(fondoPl, it, .35f) } ?: fondoPl).copy(alpha = f))
                        }
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = o.space(1), vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BotonFlotante(Icons.AutoMirrored.Filled.ArrowBack, "Volver", solido = barraSolida, onClick = onBack)
                    OnixText(
                        playlist.nombre,
                        size = o.text(16),
                        color = p.textPrimary,
                        weight = FontWeight.SemiBold,
                        align = TextAlign.Start,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).graphicsLayer {
                            val d = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE
                            val f = ((d - ladoPortadaPx * 0.45f) / (ladoPortadaPx * 0.25f)).coerceIn(0f, 1f)
                            alpha = f
                            translationY = (1f - f) * 12.dp.toPx()
                        },
                    )
                    if (soloLectura && !menuEnSoloLectura) {
                        Spacer(Modifier.size(48.dp))
                    } else {
                        BotonFlotante(Icons.Filled.MoreVert, "Menú de la playlist", solido = barraSolida, onClick = onOpenMenu)
                    }
                }
            }

            if (LocalEnPestanas.current) {
                // Dentro de las pestañas, el mini reproductor y la barra de abajo los pone el contenedor.
            } else if (player.song != null) {
                Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                    MiniPlayer(player, onOpen = onOpenPlayer, onTogglePlay = onTogglePlay)
                }
            } else {
                Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            }
        }
    }
}

@Composable
private fun Cabecera(
    playlist: Playlist,
    canciones: List<Song>,
    perfil: Perfil,
    guardada: Boolean,
    soloLectura: Boolean,
    faltan: Int,
    avanceFaltantes: dev.moros.onix.data.Avance?,
    onDescargarFaltantes: () -> Unit,
    onDetenerFaltantes: () -> Unit,
    onElegir: () -> Unit,
    onGuardar: (() -> Unit)?,
    onEdit: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onShuffle: () -> Unit,
    onPlay: () -> Unit,
    reproduciendo: Boolean = false,
    onCompartir: (() -> Unit)? = null,
    /** Cuánto se está jalando hacia abajo (0..1+): la portada crece desde arriba. Se lee solo al dibujar. */
    /** Cuánto se ha bajado la lista (px; enorme si la cabecera ya se fue). Se lee SOLO al dibujar. */
    desplazado: () -> Float = { 0f },
    abanico: (@Composable (textos: @Composable () -> Unit) -> Unit)? = null,
    ruleta: (@Composable () -> Unit)? = null,
    /** "Ibas en la N": la canción en la que te quedaste y su número (solo en la nueva, si quedó a medias). */
    ibasEn: Pair<Int, Song>? = null,
    onIbasEn: () -> Unit = {},
) {
    val o = Onix.current
    val p = o.palette
    if (abanico != null) {
        CabeceraSimetrica(playlist, canciones, perfil, guardada, faltan, avanceFaltantes, onDescargarFaltantes, onDetenerFaltantes,
            onElegir, onEdit, onAddToQueue, onPlay, reproduciendo, onCompartir, abanico, ruleta, ibasEn, onIbasEn,
            onGuardar = onGuardar.takeIf { soloLectura })
        return
    }
    Column(Modifier.fillMaxWidth()) {
        // Portada a todo lo ancho, cuadrada, que se funde con el fondo abajo; el título va encima.
        // clipToBounds: al bajar, la portada se desliza y crece; sin recorte se asomaba debajo del título.
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clipToBounds()) {
            // Al bajar: la portada se queda atrás (va a la mitad de velocidad), crece apenas y se oscurece.
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val d = desplazado().coerceIn(0f, size.height)
                    val f = d / size.height
                    translationY = d * 0.5f
                    val e = 1f + 0.08f * f
                    scaleX = e; scaleY = e
                    alpha = (1f - f * 1.1f).coerceIn(0f, 1f)
                },
            ) { PlaylistCover(playlist, canciones, size = null, plana = true, mosaico = true) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.5f)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, p.background))),
            )
            // Sombra arriba para que la barra de estado y los botones se lean.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))),
            )
            // El título se encoge, sube un poco y se desvanece (aparece en la barra de arriba).
            OnixText(
                playlist.nombre,
                size = o.text(32),
                color = p.textPrimary,
                weight = FontWeight.SemiBold,
                maxLines = 2,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp).graphicsLayer {
                    val d = desplazado().coerceAtLeast(0f)
                    val f = (d / (size.height * 4f)).coerceIn(0f, 1f)
                    val e = 1f - 0.2f * f
                    scaleX = e; scaleY = e
                    translationY = -d * 0.15f
                    alpha = (1f - f * 1.6f).coerceIn(0f, 1f)
                },
            )
        }
        Spacer(Modifier.height(o.space(1)))
        // Quién la hizo · Guardada · reproducciones · canciones · duración
        val autor = if (soloLectura) "Foster" else playlist.creador ?: perfil.nombre.takeIf { it.isNotBlank() }
        val meta = listOfNotNull(
            autor,
            "Guardada".takeIf { guardada && !soloLectura },
            when (playlist.reproducciones) {
                0 -> null
                1 -> "1 reproducción"
                else -> "${playlist.reproducciones} reproducciones"
            },
            if (canciones.isEmpty()) "Vacía" else cuantas(canciones.size),
            duracionTotal(canciones).takeIf { canciones.isNotEmpty() },
        ).joinToString(" · ")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!soloLectura && playlist.creador == null && perfil.nombre.isNotBlank()) {
                Avatar(perfil, 24.dp)
                Spacer(Modifier.width(8.dp))
            }
            OnixText(meta, size = o.text(13), color = p.textSecondary, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
        }
        playlist.carpeta?.let { carpeta ->
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Folder, null, tint = p.textSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                OnixText(
                    "Vinculada a la carpeta ${nombreDeCarpeta(carpeta)}",
                    size = o.text(12), color = p.textSecondary, modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        if (playlist.descripcion.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            OnixText(
                playlist.descripcion,
                size = o.text(14),
                color = p.textSecondary,
                maxLines = 3,
                align = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        Spacer(Modifier.height(o.space(3)))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(o.space(1)),
        ) {
            if (!soloLectura) BotonRedondo(Icons.Outlined.Edit, "Editar", onEdit)
            onGuardar?.let { BotonRedondo(Icons.Outlined.LibraryAdd, "Guardar como playlist", it) }
            BotonRedondo(Icons.AutoMirrored.Outlined.PlaylistPlay, "Reproducir a continuación", onPlayNext, activo = canciones.isNotEmpty())
            BotonRedondo(Icons.AutoMirrored.Outlined.QueueMusic, "Agregar a la cola", onAddToQueue, activo = canciones.isNotEmpty())
            // ⬇ solo si faltan canciones (de internet). Mantener presionado = elegir cuáles.
            if (faltan > 0 || avanceFaltantes != null) {
                BotonDescarga(avanceFaltantes, onDescargarFaltantes, onDetenerFaltantes, onMantener = onElegir)
            }
            Spacer(Modifier.weight(1f))
            if (ruleta == null) ControlSlot(onClick = onShuffle) {
                Icon(Icons.Filled.Shuffle, "Aleatorio", tint = if (canciones.isNotEmpty()) p.textPrimary else p.textSecondary.copy(alpha = 0.5f))
            }
            // Compartir (entre aleatorio y play): link de Foster de toda la playlist/álbum.
            if (onCompartir != null && canciones.isNotEmpty()) ControlSlot(onClick = onCompartir) {
                Icon(Icons.Outlined.Share, "Compartir", tint = p.textPrimary)
            }
            PlayButton(playing = reproduciendo, size = 56, onClick = onPlay)
        }
        Spacer(Modifier.height(o.space(2)))
    }
}

/**
 * Lo de abajo de la playlist nueva, "Simétrica": todo en el eje. Nombre y datos centrados, y una sola fila con el play
 * grande en medio (descargar o cola · ruleta · PLAY · compartir · editar). "Ibas en la N" es una píldora chica debajo.
 */
@Composable
private fun CabeceraSimetrica(
    playlist: Playlist,
    canciones: List<Song>,
    perfil: Perfil,
    guardada: Boolean,
    faltan: Int,
    avanceFaltantes: dev.moros.onix.data.Avance?,
    onDescargarFaltantes: () -> Unit,
    onDetenerFaltantes: () -> Unit,
    onElegir: () -> Unit,
    onEdit: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlay: () -> Unit,
    reproduciendo: Boolean,
    onCompartir: (() -> Unit)?,
    pasillo: @Composable (textos: @Composable () -> Unit) -> Unit,
    ruleta: (@Composable () -> Unit)?,
    ibasEn: Pair<Int, Song>?,
    onIbasEn: () -> Unit,
    /** Listas de internet (solo lectura): en lugar de Editar va Guardar, que abre la hoja de copia o "al día". */
    onGuardar: (() -> Unit)? = null,
) {
    val o = Onix.current
    val e = Onix.inicio
    val arriba = playlist.dentroE.arribaE
    // "A sangre" lleva el nombre encima de la foto y "Mínima" grande a la izquierda; los demás, centrado.
    val aLaIzquierda = arriba == ArribaPlaylist.SANGRE || arriba == ArribaPlaylist.MINIMA
    val alineado = if (aLaIzquierda) TextAlign.Start else TextAlign.Center
    val margen = if (aLaIzquierda) 16.dp else 24.dp
    val datos: @Composable () -> Unit = {
        Row(
            Modifier.then(if (aLaIzquierda) Modifier.fillMaxWidth() else Modifier).padding(horizontal = margen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (playlist.creador == null) {
                Avatar(perfil, 20.dp)
                Spacer(Modifier.width(8.dp))
            }
            val texto = listOfNotNull(
                playlist.creador ?: "Tú",
                "Guardada".takeIf { guardada },
                if (canciones.isEmpty()) "Vacía" else cuantas(canciones.size),
                duracionCorta(canciones).takeIf { canciones.isNotEmpty() },
            ).joinToString(" · ")
            OnixText(texto, size = o.text(13), color = if (arriba == ArribaPlaylist.SANGRE || !e.oscuro) e.texto.copy(alpha = .8f) else e.tenue,
                weight = FontWeight.Medium, maxLines = 1, numerosFijos = false, align = alineado)
        }
    }
    val nombre: @Composable (tam: Int) -> Unit = { tam ->
        OnixText(playlist.nombre, size = o.text(tam), color = e.texto, weight = FontWeight.ExtraBold, maxLines = 2,
            numerosFijos = false, letterSpacing = (-0.4).sp, align = alineado,
            modifier = Modifier.fillMaxWidth().padding(horizontal = margen))
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        when (arriba) {
            ArribaPlaylist.SANGRE -> pasillo {
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    nombre(34)
                    Spacer(Modifier.height(8.dp))
                    datos()
                }
            }
            // La raya y el renglón de lo que suena los pone lo de arriba (saben qué suena); aquí, el nombre y los datos.
            ArribaPlaylist.MINIMA -> pasillo {
                Column(Modifier.fillMaxWidth()) {
                    nombre(40)
                    Spacer(Modifier.height(8.dp))
                    datos()
                }
            }
            else -> {
                pasillo {}
                Spacer(Modifier.height(8.dp))
                nombre(28)
                Spacer(Modifier.height(8.dp))
                datos()
            }
        }
        // La carpeta vinculada ya no va aquí: es un ícono junto a "CANCIONES", para que la cabeza quede más junta.
        if (playlist.descripcion.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            OnixText(playlist.descripcion, size = o.text(14), color = e.tenue, maxLines = 3, align = alineado,
                modifier = Modifier.fillMaxWidth().padding(horizontal = margen))
        }
        Spacer(Modifier.height(20.dp))
        val hay = canciones.isNotEmpty()
        val bajando = faltan > 0 || avanceFaltantes != null
        val play: @Composable () -> Unit = {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(e.texto).clickableSinOnda { if (hay) onPlay() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (reproduciendo) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (reproduciendo) "Pausar" else "Reproducir",
                    tint = e.fondo, modifier = Modifier.size(32.dp))
            }
        }
        val izquierda: @Composable () -> Unit = {
            // Descargar lo que falta; si no falta nada, mandar todo a la cola.
            if (bajando) BotonDescarga(avanceFaltantes, onDescargarFaltantes, onDetenerFaltantes, tam = 40, conFondo = false, onMantener = onElegir)
            else BotonSimple(Icons.AutoMirrored.Outlined.QueueMusic, "Agregar a la cola", onAddToQueue, activo = hay)
        }
        val compartir: @Composable () -> Unit = {
            // Si se descarga a la izquierda, la cola pasa al lugar de compartir cuando no se puede compartir.
            when {
                onCompartir != null -> BotonGris(Icons.Outlined.Share, "Compartir", onCompartir)
                bajando -> BotonGris(Icons.AutoMirrored.Outlined.QueueMusic, "Agregar a la cola", onAddToQueue, activo = hay)
                else -> Spacer(Modifier.size(48.dp))
            }
        }
        val editarOGuardar: @Composable () -> Unit = {
            if (onGuardar != null) BotonSimple(if (guardada) Icons.Filled.Check else Icons.Outlined.LibraryAdd,
                if (guardada) "Ya está en tu biblioteca" else "Guardar en tu biblioteca", onGuardar)
            else BotonSimple(Icons.Outlined.Edit, "Editar", onEdit)
        }
        if (aLaIzquierda) {
            // Todo hacia la orilla, como el nombre: play y ruleta a la izquierda, lo demás a la derecha.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                play()
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { ruleta?.invoke() }
                Spacer(Modifier.weight(1f))
                izquierda()
                if (onCompartir != null) compartir()
                editarOGuardar()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                izquierda()
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { ruleta?.invoke() }
                play()
                compartir()
                editarOGuardar()
            }
        }
        if (ibasEn != null) {
            val (n, song) = ibasEn
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.then(if (aLaIzquierda) Modifier.fillMaxWidth().padding(horizontal = 16.dp) else Modifier),
                horizontalArrangement = if (aLaIzquierda) Arrangement.Start else Arrangement.Center,
            ) {
                Row(
                    Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(e.texto.copy(alpha = .08f))
                        .clickableSinOnda(onIbasEn).padding(start = 4.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(e.linea)) { ImagenSuave(rememberArtwork(song.uri, 24.dp), Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(8.dp))
                    OnixText("Ibas en la ${n + 1} · ${song.title}", size = o.text(13), color = e.texto, weight = FontWeight.Medium,
                        maxLines = 1, numerosFijos = false, modifier = Modifier.widthIn(max = 240.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Botón de 40 sin fondo (las orillas de la fila simétrica). */
@Composable
private fun BotonSimple(icono: ImageVector, descripcion: String, onClick: () -> Unit, activo: Boolean = true) {
    val e = Onix.inicio
    Box(Modifier.size(40.dp).clip(CircleShape).clickableSinOnda { if (activo) onClick() }, contentAlignment = Alignment.Center) {
        Icon(icono, descripcion, tint = if (activo) e.texto else e.tenue.copy(alpha = .5f), modifier = Modifier.size(22.dp))
    }
}

/**
 * Detrás del abanico: la portada de enfrente desenfocada (como el fondo del reproductor) que se funde con el carbón.
 * Sube con la lista y se apaga al bajar. `desplazado` se lee solo al dibujar.
 * Velo ligero arriba y color un poco más vivo (si no, apenas se nota salvo con portadas de colores fuertes);
 * con portadas claras el velo sube, como en el reproductor, para que el título se siga leyendo. En una pantalla clara el color se le
 * saca de otra manera ([LuzDeArriba]).
 */
@Composable
internal fun FondoDeAbanico(portada: androidx.compose.ui.graphics.ImageBitmap?, fondo: Color, tono: Color?, desplazado: () -> Float) {
    val sube = Modifier.fillMaxWidth().height(560.dp).graphicsLayer {
        val d = desplazado().coerceAtMost(size.height)
        translationY = -d
        alpha = (1f - d / size.height).coerceIn(0f, 1f)
    }.clipToBounds()
    if (tono == null && fondo.luminance() > 0.4f) return LuzDeArriba(portada, LuzClara.ABANICO, fondo, 0.34f, sube)
    val claridad by produceState(0f, portada) {
        val img = portada
        if (img != null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { luminanciaMedia(img) }
    }
    val extra by androidx.compose.animation.core.animateFloatAsState(
        // Más velo si la portada pelea con las letras: una clara en un tema oscuro o una oscura en uno claro.
        ((if (fondo.luminance() > 0.4f) 0.65f - claridad else claridad - 0.35f) / 0.4f).coerceIn(0f, 1f) * 0.25f, tween(700), label = "veloAbanico",
    )
    val masVivo = remember {
        androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(1.4f) })
    }
    Box(sube) {
        // Con un tono elegido, la luz es ese tono (de arriba hacia el carbón); si no, la portada de enfrente desenfocada.
        androidx.compose.animation.Crossfade(targetState = tono ?: portada, animationSpec = tween(700), label = "fondoAbanico") { cosa ->
            when (cosa) {
                is Color -> Box(Modifier.fillMaxSize().drawBehind {
                    drawRect(Brush.radialGradient(
                        0f to cosa, .55f to cosa.copy(alpha = .45f), 1f to Color.Transparent,
                        center = Offset(size.width / 2, size.height * .2f), radius = size.width * 1.1f,
                    ))
                })
                is androidx.compose.ui.graphics.ImageBitmap -> Image(
                    cosa, null,
                    contentScale = ContentScale.Crop,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                    colorFilter = masVivo,
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }
                        .blur(48.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle),
                )
            }
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                // El tono ya viene apagado: con él, el velo de arriba es más ligero.
                val extra = if (tono != null) -.12f else extra
                fun velo(a: Float) = fondo.copy(alpha = (a + extra).coerceIn(0f, 1f))
                drawRect(Brush.verticalGradient(0f to velo(.12f), 0.45f to velo(.36f), 0.75f to velo(.72f), 1f to fondo))
            },
        )
    }
}

/** Botón redondo gris de 48 (playlist). */
@Composable
private fun BotonGris(icono: ImageVector, descripcion: String, onClick: () -> Unit, activo: Boolean = true) {
    val p = Onix.current.palette
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(p.textPrimary.copy(alpha = .08f)).clickableSinOnda { if (activo) onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, descripcion, tint = if (activo) p.textPrimary else p.textSecondary.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
    }
}

/** Botón circular relleno con un ícono (acciones de la playlist). */
@Composable
internal fun BotonRedondo(icono: ImageVector, descripcion: String, onClick: () -> Unit, activo: Boolean = true) {
    val p = Onix.current.palette
    Box(
        Modifier
            .size(48.dp)
            .background(p.border, CircleShape)
            .clickableSinOnda { if (activo) onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, descripcion, tint = if (activo) p.textPrimary else p.textSecondary.copy(alpha = 0.5f), modifier = Modifier.size(22.dp))
    }
}

/** Atrás / menú sobre la portada: círculo oscuro translúcido; sin círculo cuando la barra es sólida. */
@Composable
internal fun BotonFlotante(icono: ImageVector, descripcion: String, solido: Boolean, onClick: () -> Unit) {
    val p = Onix.current.palette
    ControlSlot(onClick = onClick) {
        Box(
            Modifier
                .size(40.dp)
                .background(if (solido) Color.Transparent else Color.Black.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icono, descripcion, tint = if (solido) p.textPrimary else Color(0xFFDEDEDE))
        }
    }
}

// ───────────────────────── Menús y ventanas ─────────────────────────

/** Tres puntos de una playlist (o mantener presionada en la biblioteca). */
@Composable
fun PlaylistMenuSheet(
    playlist: Playlist,
    canciones: List<Song>,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddSongs: () -> Unit,
    onEdit: () -> Unit,
    quitadas: Int,
    onQuitadas: () -> Unit,
    onUnlink: (() -> Unit)?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    /** Si tiene canciones de internet sin descargar: elegir cuáles bajar. */
    onElegirDescargas: (() -> Unit)? = null,
    /** Sigue un mix: no se le agregan canciones ni se edita. */
    esMix: Boolean = false,
    /** Página del Grimorio: ni se agregan canciones ni se edita; "Quitar de tu biblioteca". */
    deGrimorio: Boolean = false,
    /** Compartir la playlist con un link de Foster. */
    onCompartir: (() -> Unit)? = null,
    /** Fijar arriba en Biblioteca → Playlists. */
    fijada: Boolean = false,
    onFijar: (() -> Unit)? = null,
) {
    val o = Onix.hoja
    val p = o.palette
    OnixSheet(onDismiss) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PlaylistCover(playlist, canciones, 48.dp, mosaico = playlist.mixId != null)
            Spacer(Modifier.width(o.space(2)))
            Column(Modifier.weight(1f)) {
                OnixText(playlist.nombre, size = o.text(15), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(3.dp))
                OnixText(cuantas(canciones.size), size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
        }
        Box(Modifier.fillMaxWidth().padding(8.dp).height(1.dp).background(p.border))
        onFijar?.let { OpcionMenu(Icons.Outlined.PushPin, if (fijada) "Quitar de fijadas" else "Fijar arriba", it) }
        if (canciones.isNotEmpty()) {
            OpcionMenu(Icons.AutoMirrored.Outlined.PlaylistPlay, "Reproducir a continuación", onPlayNext)
            OpcionMenu(Icons.AutoMirrored.Outlined.QueueMusic, "Agregar a la cola", onAddToQueue)
            onCompartir?.let { OpcionMenu(androidx.compose.material.icons.Icons.Outlined.Share, "Compartir playlist", it) }
        }
        if (!esMix && !deGrimorio) OpcionMenu(Icons.AutoMirrored.Outlined.PlaylistAdd, "Agregar canciones", onAddSongs)
        onElegirDescargas?.let { OpcionMenu(Icons.Outlined.Download, "Elegir cuáles descargar", it) }
        if (!deGrimorio) OpcionMenu(Icons.Outlined.Edit, "Editar", onEdit)
        if (quitadas > 0) OpcionMenu(Icons.Outlined.RemoveCircleOutline, "Quitadas ($quitadas)", onQuitadas)
        onUnlink?.let { OpcionMenu(Icons.Outlined.LinkOff, "Desvincular de la carpeta", it) }
        OpcionMenu(Icons.Outlined.DeleteOutline, if (deGrimorio) "Quitar de tu biblioteca" else "Eliminar playlist", onDelete)
    }
}

/** Elegir a qué playlist van una o varias canciones. */
@Composable
fun AddToPlaylistSheet(
    songs: List<Song>,
    playlists: List<Playlist>,
    portadas: (Playlist) -> List<Song>,
    onPick: (Playlist) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.hoja
    val p = o.palette
    val ids = songs.map { it.id }
    OnixSheet(onDismiss) {
        TituloSeccion(if (songs.size == 1) "AGREGAR A PLAYLIST" else "AGREGAR ${songs.size} A PLAYLIST")
        NuevaPlaylist(cuadro = false, onClick = onNew)
        LazyColumn(Modifier.fillMaxWidth().height(if (playlists.size > 6) 420.dp else (playlists.size * 68).dp)) {
            items(playlists, key = { it.id }) { pl ->
                val yaEstan = ids.all { it in pl.canciones }
                Row(
                    Modifier.fillMaxWidth().clickableSinOnda { onPick(pl) }.padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlaylistCover(pl, portadas(pl), 48.dp, mosaico = pl.mixId != null)
                    Spacer(Modifier.width(o.space(2)))
                    Column(Modifier.weight(1f)) {
                        OnixText(pl.nombre, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(3.dp))
                        OnixText(
                            if (yaEstan) "Ya está aquí" else cuantas(portadas(pl).size),
                            size = o.text(13),
                            color = p.textSecondary,
                            align = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (yaEstan) Icon(Icons.Filled.Check, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * Crear o editar, en una hoja con vista previa en vivo arriba (cómo se va a ver la playlist): nombre, portada (primera
 * canción, una de sus canciones, de tu galería o mosaico), tono, descripción y fijarla en la Biblioteca.
 */
@Composable
fun PlaylistEditor(
    original: Playlist?,
    nuevaId: String,
    canciones: List<Song>,
    perfil: Perfil,
    fijadaAntes: Boolean,
    onSave: (nombre: String, descripcion: String, color: String?, portada: String?, dentro: DentroPlaylist?, fijada: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.hoja
    val p = o.palette
    val e = Onix.inicio
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = original?.id ?: nuevaId
    var nombre by remember { mutableStateOf(original?.nombre.orEmpty()) }
    var descripcion by remember { mutableStateOf(original?.descripcion.orEmpty()) }
    var color by remember { mutableStateOf(original?.color) }
    var elegida by remember { mutableStateOf(original?.portadaElegida ?: PortadaElegida.Primera) }
    var fijada by remember { mutableStateOf(fijadaAntes) }
    var dentro by remember { mutableStateOf(original?.dentro ?: DentroPlaylist()) }
    // Imágenes elegidas en esta ventana: si cancelas, se borran.
    var temporales by remember { mutableStateOf(listOf<String>()) }
    // Lo escogido para la portada, mientras se acomoda (foto, GIF o video), o por qué no se pudo abrir.
    var porAcomodar by remember { mutableStateOf<dev.moros.onix.data.Material?>(null) }
    var recadoPortada by remember { mutableStateOf<String?>(null) }
    // La última imagen de galería que elegiste aquí (o la que ya tenía): para volver a ella sin abrir la galería otra vez.
    fun escenaDe(imagen: String?) = Escena.de(PortadasVivas.de(context, imagen)?.dibujo?.cual)
    var imagenGaleria by remember { mutableStateOf(original?.imagenPropia?.takeIf { escenaDe(it) == null }) }
    // Las escenas de Foster ya hechas en esta ventana, para no volver a hacer una al regresar a ella.
    var escenas by remember { mutableStateOf(original?.imagenPropia?.let { n -> escenaDe(n)?.let { mapOf(it to n) } }.orEmpty()) }
    fun ponerEscena(escena: Escena) {
        escenas[escena]?.let { elegida = PortadaElegida.Imagen(it); return }
        scope.launch {
            val nueva = runCatching { if (puedeDibujarse) portadaDeEscena(context, escena, id) else null }.getOrNull()
            if (nueva == null) { recadoPortada = "Tu celular no pudo dibujar esa escena."; return@launch }
            temporales = temporales + nueva
            escenas = escenas + (escena to nueva)
            elegida = PortadaElegida.Imagen(nueva)
            recadoPortada = null
        }
    }


    val elegirImagen = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            recadoPortada = "Abriendo…"
            scope.launch {
                recadoPortada = when (val l = dev.moros.onix.data.PrepararPortada.leer(context, uri)) {
                    is dev.moros.onix.data.Lectura.Lista -> { porAcomodar = l.material; null }
                    is dev.moros.onix.data.Lectura.No -> l.porQue
                }
            }
        }
    }
    porAcomodar?.let { m ->
        AcomodarPortada(m, id, onLista = { nombreArchivo ->
            temporales = temporales + nombreArchivo
            imagenGaleria = nombreArchivo
            elegida = PortadaElegida.Imagen(nombreArchivo)
            porAcomodar = null
        }, onCerrar = { porAcomodar = null })
    }

    // Varias de una vez (hasta las que falten para el tope).
    val elegirFotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(DentroPlaylist.MAX_FOTOS)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                for (uri in uris) {
                    if (dentro.fotos.size >= DentroPlaylist.MAX_FOTOS) break
                    PortadasDePlaylist.guardar(context, uri, id)?.let { nombreArchivo ->
                        temporales = temporales + nombreArchivo
                        dentro = dentro.copy(fotos = dentro.fotos + nombreArchivo)
                    }
                }
            }
        }
    }

    fun cancelar() {
        temporales.forEach { PortadasDePlaylist.borrar(context, it) }
        onDismiss()
    }

    // Lo que se ve en la vista previa: la playlist como quedaría al guardar.
    val vista = (original ?: Playlist(id = id, nombre = "")).copy(nombre = nombre, color = color, portada = elegida.guardada)
    val tono = rememberTonoDePlaylist(vista, canciones)

    OnixSheet(::cancelar) {
        Column(Modifier.fillMaxHeight(0.92f).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            OnixText(if (original == null) "Nueva playlist" else "Editar playlist", size = o.text(20), color = p.textPrimary,
                weight = FontWeight.ExtraBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            // Vista previa: su luz con el tono, portada, nombre y los dos botones como se van a ver.
            val tonoAnimado by androidx.compose.animation.animateColorAsState(tono, tween(400), label = "tonoVista")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .drawBehind {
                        drawRect(e.fondo)
                        drawRect(Brush.radialGradient(listOf(tonoAnimado, e.fondo), center = Offset.Zero, radius = size.width * 1.1f))
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalAlFrente provides true) {
                  PortadaDePlaylistAdentro(vista, canciones, 88.dp, Modifier.size(88.dp).shadow(12.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)), elegida = elegida)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    OnixText(nombre.ifBlank { "Sin nombre" }, size = o.text(20), color = e.texto, weight = FontWeight.ExtraBold,
                        maxLines = 2, numerosFijos = false, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    val autor = original?.creador ?: perfil.nombre.ifBlank { "Tú" }
                    OnixText("$autor · ${cuantas(canciones.size)}", size = o.text(12), color = e.tenue, maxLines = 1,
                        numerosFijos = false, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(e.texto), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PlayArrow, null, tint = e.fondo, modifier = Modifier.size(18.dp))
                        }
                        Box(Modifier.size(32.dp).clip(CircleShape).background(tonoAnimado), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Shuffle, null, tint = e.texto, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            EtiquetaEditor("Nombre")
            OnixField(nombre, { nombre = it.tomar(60) }, "Nombre")

            EtiquetaEditor("Portada")
            val opciones = listOf(
                "Primera canción" to PortadaElegida.Primera,
                "Una de sus canciones" to ((elegida as? PortadaElegida.DeCancion) ?: PortadaElegida.DeCancion(canciones.getOrNull(1)?.id ?: canciones.firstOrNull()?.id ?: 0L)),
                "De tu galería" to (imagenGaleria?.let { PortadaElegida.Imagen(it) }),
                "Mosaico" to PortadaElegida.Mosaico,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                opciones.forEach { (texto, opcion) ->
                    val si = when (opcion) {
                        null -> false
                        is PortadaElegida.DeCancion -> elegida is PortadaElegida.DeCancion
                        else -> elegida == opcion
                    }
                    Column(
                        Modifier.weight(1f).clickableSinOnda {
                            if (opcion == null || (opcion is PortadaElegida.Imagen && si)) {
                                elegirImagen.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            } else elegida = opcion
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val forma = RoundedCornerShape(10.dp)
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(forma)
                                .border(if (si) 2.dp else 1.dp, if (si) e.texto else e.linea, forma),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (opcion == null) {
                                Box(Modifier.fillMaxSize().background(e.tarjeta), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Image, null, tint = e.tenue, modifier = Modifier.size(24.dp))
                                }
                            } else PortadaDePlaylistAdentro(vista, canciones, 72.dp, Modifier.fillMaxSize().padding(if (si) 2.dp else 1.dp).clip(RoundedCornerShape(8.dp)), elegida = opcion)
                        }
                        Spacer(Modifier.height(6.dp))
                        OnixText(texto, size = o.text(11), color = if (si) e.texto else e.tenue, weight = if (si) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 2, numerosFijos = false)
                    }
                }
            }
            OnixText(recadoPortada ?: "De tu galería puede ser una foto, un GIF o un video corto.", size = o.text(12), color = if (recadoPortada != null) e.texto else e.tenue,
                align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Spacer(Modifier.height(16.dp))
            OnixText("Hechas por Foster", size = o.text(12), color = e.tenue, weight = FontWeight.SemiBold,
                align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EstiloPortada.entries.forEach { estilo ->
                    val opcion = PortadaElegida.Estilo(estilo)
                    val si = elegida == opcion
                    Column(Modifier.weight(1f).clickableSinOnda { elegida = opcion }, horizontalAlignment = Alignment.CenterHorizontally) {
                        val forma = RoundedCornerShape(10.dp)
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(forma)
                                .border(if (si) 2.dp else 1.dp, if (si) e.texto else e.linea, forma),
                        ) {
                            PortadaDePlaylistAdentro(vista, canciones, 72.dp, Modifier.fillMaxSize().padding(if (si) 2.dp else 1.dp).clip(RoundedCornerShape(8.dp)), elegida = opcion)
                        }
                        Spacer(Modifier.height(6.dp))
                        OnixText(estilo.nombre, size = o.text(11), color = if (si) e.texto else e.tenue, weight = if (si) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 2, numerosFijos = false)
                    }
                }
            }
            val explicacion = when ((elegida as? PortadaElegida.Estilo)?.estilo) {
                EstiloPortada.RECORTE -> "El nombre en grande; la portada de la primera canción se ve a través de las letras."
                EstiloPortada.VINILO -> "La primera canción de funda y la segunda en la etiqueta del disco."
                EstiloPortada.HUELLA -> "Una barra por canción, más alta mientras más la pones. Cambia sola con el tiempo."
                EstiloPortada.SELLO -> "La portada de la primera canción como estampilla, con el nombre debajo."
                null -> null
            }
            if (explicacion != null) {
                Spacer(Modifier.height(8.dp))
                OnixText(explicacion, size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3,
                    modifier = Modifier.fillMaxWidth())
            }
            if (imagenGaleria != null && elegida == PortadaElegida.Imagen(imagenGaleria.orEmpty())) {
                Spacer(Modifier.height(8.dp))
                OnixText("Toca otra vez \"De tu galería\" para elegir otra imagen.", size = o.text(12), color = e.tenue,
                    align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
            if (puedeDibujarse) {
                Spacer(Modifier.height(16.dp))
                OnixText("Escenas que se mueven", size = o.text(12), color = e.tenue, weight = FontWeight.SemiBold,
                    align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Escenas((elegida as? PortadaElegida.Imagen)?.let { n -> escenas.entries.firstOrNull { it.value == n.nombre }?.key }, null, ::ponerEscena)
            }
            val cancionElegida = elegida as? PortadaElegida.DeCancion
            if (cancionElegida != null && canciones.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(canciones.size, key = { canciones[it].id }) { i ->
                        val s = canciones[i]
                        val si = s.id == cancionElegida.id
                        Box(
                            Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                                .border(if (si) 2.dp else 0.dp, if (si) e.texto else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickableSinOnda { elegida = PortadaElegida.DeCancion(s.id) }
                                .padding(if (si) 3.dp else 0.dp).clip(RoundedCornerShape(6.dp)).background(e.linea),
                        ) { ImagenSuave(rememberArtwork(s.uri, 56.dp), Modifier.fillMaxSize(), s.title) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OnixText("Elige cuál de sus canciones hace de portada.", size = o.text(12), color = e.tenue,
                    align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }

            EtiquetaEditor("Tono")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                val auto = color == null
                Box(
                    Modifier.height(32.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (auto) e.texto else e.tarjeta).clickableSinOnda { color = null }.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { OnixText("Auto", size = o.text(13), color = if (auto) e.fondo else e.tenue, weight = FontWeight.SemiBold) }
                // Un tono viejo (de antes de esta lista) también se ve elegido como uno más.
                val lista = tonosDePlaylist.map { it.first }.let { l -> color?.takeIf { it !in l }?.let { listOf(it) + l.dropLast(1) } ?: l }
                lista.forEach { hex ->
                    val si = color == hex
                    Box(
                        Modifier.size(28.dp).border(if (si) 2.dp else 0.dp, if (si) e.texto else Color.Transparent, CircleShape)
                            .padding(if (si) 3.dp else 0.dp).clip(CircleShape).background(hex.toColor() ?: e.linea)
                            .clickableSinOnda { color = hex }
                            .semantics { contentDescription = tonosDePlaylist.firstOrNull { it.first == hex }?.second ?: "Tono" },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OnixText("Pinta la luz de la playlist, la ruleta y la barra de arriba al bajar. Automático lo saca de la portada.",
                size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())

            SeccionPorDentro(
                dentro,
                fondo = (original ?: Playlist(id = id, nombre = "")).copy(color = color, dentro = dentro).fondoE,
                onCambiar = { dentro = it },
                onAgregarFoto = { elegirFotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onQuitarFoto = { n -> dentro = dentro.copy(fotos = dentro.fotos - n) },
            )

            EtiquetaEditor("Descripción")
            OnixField(descripcion, { descripcion = it.tomar(200) }, "Opcional", unaLinea = false)

            Spacer(Modifier.height(24.dp))
            Interruptor("Fijar en la Biblioteca", "Siempre arriba, junto a Favoritas", fijada) { fijada = it }

            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonDialogo("Cancelar", principal = false, modifier = Modifier.weight(1f), onClick = ::cancelar)
                BotonDialogo("Guardar", principal = true, modifier = Modifier.weight(1f)) {
                    val limpio = nombre.trim()
                    if (limpio.isEmpty()) return@BotonDialogo
                    val guardada = elegida.guardada
                    // Se borran las imágenes que ya no se usan (las viejas y las que se probaron).
                    val enUso = setOfNotNull(guardada) + dentro.fotos
                    (temporales + original?.imagenesPropias.orEmpty()).filter { it !in enUso }
                        .forEach { PortadasDePlaylist.borrar(context, it) }
                    // Sin tocar "Por dentro" en una que nunca lo tuvo, se queda sin guardar (= lo de siempre).
                    val dentroGuardado = dentro.takeUnless { it == DentroPlaylist() && original?.dentro == null }
                    onSave(limpio, descripcion.trim(), color, guardada, dentroGuardado, fijada)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun EtiquetaEditor(texto: String) {
    Spacer(Modifier.height(24.dp))
    OnixText(texto.uppercase(), size = Onix.current.text(11), color = Onix.inicio.tenue, weight = FontWeight.SemiBold,
        align = TextAlign.Start, letterSpacing = 0.9.sp, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
}

/**
 * El tono de una playlist: el que elegiste o, en automático, el color de su portada apagado (sin gritar sobre el
 * carbón, como la luz del Inicio). Mientras se lee la portada, la línea de siempre.
 */
@Composable
internal fun rememberTonoDePlaylist(playlist: Playlist, canciones: List<Song>): Color {
    val elegida = playlist.portadaElegida
    val propia = rememberPortadaDePlaylist((elegida as? PortadaElegida.Imagen)?.nombre)
    val cancion = remember(elegida, canciones) {
        (elegida as? PortadaElegida.DeCancion)?.let { e -> canciones.firstOrNull { it.id == e.id } } ?: canciones.firstOrNull()
    }
    val art = rememberArtwork(if (propia == null) cancion?.uri else null, 48.dp)
    val img = propia ?: art
    val auto by produceState<Color?>(null, img) {
        value = img?.let { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { colorDominante(it) } }?.let(::tonoApagado)
    }
    return playlist.color?.toColor() ?: auto ?: Onix.inicio.linea
}

/** Un color de portada vuelto tono: su matiz, saturación tope 55 % y claridad fija (como el tono que eliges). */
internal fun tonoApagado(c: Color): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.RGBToHSL((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(), hsl)
    return Color.hsl(hsl[0], (hsl[1] * 1.2f).coerceAtMost(0.55f), 0.34f)
}

@Composable
fun BorrarPlaylistDialog(playlist: Playlist, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    OnixDialog(onDismiss) {
        OnixText("¿Eliminar la playlist?", size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        OnixText(playlist.nombre, size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(o.space(2)))
        OnixText("Las canciones no se borran, solo la lista.", size = o.text(14), color = p.textPrimary, align = TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(o.space(3)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
            BotonDialogo("Cancelar", principal = false, modifier = Modifier.weight(1f), onClick = onDismiss)
            BotonDialogo("Eliminar", principal = true, modifier = Modifier.weight(1f), onClick = onConfirm)
        }
    }
}

/** Elegir canciones de la biblioteca para una playlist, con búsqueda. */
@Composable
fun SongPickerSheet(
    playlist: Playlist,
    biblioteca: List<Song>,
    onAdd: (List<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.hoja
    val p = o.palette
    var consulta by remember { mutableStateOf("") }
    var elegidas by remember { mutableStateOf(listOf<Long>()) }
    val yaEstan = remember(playlist.canciones) { playlist.canciones.toSet() }
    val termino = normalizar(consulta.trim())
    val visibles = if (termino.isEmpty()) {
        biblioteca
    } else {
        biblioteca.filter { normalizar(it.title).contains(termino) || normalizar(it.artist).contains(termino) }
    }
    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxHeight(0.9f)) {
            TituloSeccion("AGREGAR A ${playlist.nombre.uppercase()}")
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                OnixField(consulta, { consulta = it }, "Buscar", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(visibles, key = { _, s -> s.id }) { i, song ->
                    val esta = song.id in yaEstan
                    Box(Modifier.graphicsLayer { alpha = if (esta) 0.45f else 1f }) {
                        SongRow(
                            song,
                            isCurrent = false,
                            isPlaying = false,
                            showDivider = i < visibles.lastIndex,
                            selecting = !esta,
                            selected = song.id in elegidas,
                            onClick = {
                                if (!esta) elegidas = if (song.id in elegidas) elegidas - song.id else elegidas + song.id
                            },
                            onLongClick = {},
                            trailing = { Icon(Icons.Filled.Check, "Ya está", tint = p.textSecondary, modifier = Modifier.size(20.dp)) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            BotonDialogo(
                if (elegidas.isEmpty()) "Elige canciones" else "Agregar ${cuantas(elegidas.size)}",
                principal = elegidas.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { if (elegidas.isNotEmpty()) onAdd(elegidas) }
        }
    }
}

/** Elegir UNA canción de la biblioteca, con búsqueda; la que suena va primero, que casi siempre es la que buscas. */
@Composable
fun ElegirUnaSheet(titulo: String, biblioteca: List<Song>, sonando: Song?, onElegir: (Song) -> Unit, onDismiss: () -> Unit) {
    val p = Onix.hoja.palette
    var consulta by remember { mutableStateOf("") }
    val termino = normalizar(consulta.trim())
    val visibles = remember(termino, biblioteca, sonando?.id) {
        if (termino.isEmpty()) listOfNotNull(sonando) + biblioteca.filter { it.id != sonando?.id }
        else biblioteca.filter { normalizar(it.title).contains(termino) || normalizar(it.artist).contains(termino) }
    }
    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxHeight(0.9f)) {
            TituloSeccion(titulo)
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                OnixField(consulta, { consulta = it }, "Buscar", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(visibles, key = { _, s -> s.id }) { i, song ->
                    SongRow(
                        song, isCurrent = song.id == sonando?.id, isPlaying = false, showDivider = i < visibles.lastIndex, selecting = false, selected = false,
                        onClick = { onElegir(song) }, onLongClick = null,
                    )
                }
            }
        }
    }
}

/** Elegir el orden de la biblioteca. */
@Composable
fun OrdenSheet(actual: dev.moros.onix.data.Orden, onPick: (dev.moros.onix.data.Orden) -> Unit, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    OnixSheet(onDismiss) {
        TituloSeccion("ORDENAR POR")
        dev.moros.onix.data.Orden.entries.forEach { orden ->
            Row(
                Modifier.fillMaxWidth().clickableSinOnda { onPick(orden) }.padding(horizontal = 8.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnixText(
                    orden.nombre,
                    size = o.text(15),
                    color = if (orden == actual) p.textPrimary else p.textSecondary,
                    weight = if (orden == actual) FontWeight.SemiBold else FontWeight.Medium,
                    align = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
                if (orden == actual) Icon(Icons.Filled.Check, null, tint = p.textPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Foto de perfil en círculo; sin foto, la inicial del nombre. */
@Composable
fun Avatar(perfil: Perfil, lado: Dp) {
    val o = Onix.current
    val p = o.palette
    val foto = rememberPortadaDePlaylist(perfil.foto)
    Box(
        Modifier.size(lado).clip(CircleShape).background(p.border).border(1.dp, p.borderStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (foto != null) {
            Image(foto, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            OnixText(
                dev.moros.onix.data.inicial(perfil.nombre),
                size = o.text(if (lado < 40.dp) 11 else 28),
                color = p.textPrimary,
                weight = FontWeight.SemiBold,
            )
        }
    }
}

/** Canciones de la carpeta que quitaste de una playlist vinculada; se pueden regresar. */
@Composable
fun QuitadasSheet(playlist: Playlist, canciones: List<Song>, onRegresar: (Song) -> Unit, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    OnixSheet(onDismiss) {
        TituloSeccion("QUITADAS DE ${playlist.nombre.uppercase()}")
        OnixText(
            "Siguen en la carpeta; solo no se muestran en la playlist.",
            size = o.text(12),
            color = p.textSecondary,
            align = TextAlign.Start,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp),
        )
        if (canciones.isEmpty()) {
            OnixText("No hay ninguna", size = o.text(14), color = p.textSecondary, modifier = Modifier.fillMaxWidth().padding(vertical = o.space(3)))
        }
        LazyColumn(Modifier.fillMaxWidth().height(if (canciones.size > 6) 440.dp else (canciones.size * 68).dp)) {
            itemsIndexed(canciones, key = { _, s -> s.id }) { i, song ->
                SongRow(
                    song,
                    isCurrent = false,
                    isPlaying = false,
                    showDivider = i < canciones.lastIndex,
                    selecting = false,
                    selected = false,
                    onClick = { onRegresar(song) },
                    onLongClick = null,
                    trailing = {
                        OnixText("Regresar", size = o.text(13), color = p.textPrimary, weight = FontWeight.SemiBold,
                            modifier = Modifier.clickableSinOnda { onRegresar(song) }.padding(8.dp))
                    },
                )
            }
        }
    }
}

/** Guardar un mix: una copia de cómo está hoy, o seguirlo (se actualiza solo cada día). */
@Composable
fun GuardarMixSheet(
    nombre: String,
    onCopia: () -> Unit,
    onSeguir: (() -> Unit)?,
    onDismiss: () -> Unit,
    /** Es una playlist o álbum de YouTube (cambian los textos). */
    deYoutube: Boolean = false,
) {
    val o = Onix.hoja
    val p = o.palette
    OnixSheet(onDismiss) {
        TituloSeccion("GUARDAR «${nombre.uppercase()}»")
        OpcionMenu(Icons.Outlined.LibraryAdd, if (deYoutube) "Guardar una copia" else "Guardar la de hoy", onCopia)
        OnixText(
            if (deYoutube) "Una playlist tuya con estas canciones (suenan sin descargar). La puedes editar; no cambia aunque cambie la original."
            else "Una playlist normal con lo que trae hoy. Mañana el mix cambia, pero tu playlist se queda igual y la puedes editar.",
            size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 3,
            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
        )
        if (onSeguir != null) OpcionMenu(Icons.Outlined.Autorenew, if (deYoutube) "Que se mantenga al día" else "Que se actualice cada día", onSeguir)
        if (onSeguir != null) OnixText(
            if (deYoutube) "Sigue a la playlist original: una vez al día se vuelve a leer y trae lo que le agreguen. No se puede editar."
            else "Aparece en tu biblioteca y cambia sola como el mix. No se puede editar.",
            size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 3,
            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
        )
    }
}


