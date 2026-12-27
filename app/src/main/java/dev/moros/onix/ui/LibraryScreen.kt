package dev.moros.onix.ui

import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.roundToInt

import androidx.compose.ui.layout.layout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.LibraryView
import dev.moros.onix.data.Orden
import dev.moros.onix.data.Playlist
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import dev.moros.onix.data.Song
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.FontChoice
import dev.moros.onix.theme.RellenoMini
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.biblioteca
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius

/**
 * Lo que otra pantalla pide abrir en la Biblioteca (los accesos rápidos del Inicio abren Favoritas y Descargas aquí,
 * en su pantalla de verdad). Con [volverAlInicio], atrás regresa al Inicio en vez de quedarse en la Biblioteca.
 */
internal object PedidoBiblioteca {
    var filtro by mutableStateOf<Filtro?>(null)
    var volverAlInicio = false
}

internal enum class Filtro(val nombre: String) {
    TODO("Todo"), FAVORITAS("Favoritos"), PLAYLISTS("Playlists"), ALBUMES("Álbumes"), ARTISTAS("Artistas"), DESCARGADAS("Descargadas"), HISTORIAL("Historial")
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun LibraryScreen(
    songs: List<Song>?,
    favorites: Set<Long>,
    /** Favoritas de internet sin descargar (salen después de las tuyas). */
    favoritasRemotas: List<Song> = emptyList(),
    view: LibraryView,
    player: PlayerState,
    onViewChange: (LibraryView) -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onAbrirArtista: (String, String) -> Unit = { _, _ -> },
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onOpenMenu: () -> Unit,
    onLongPress: (Song) -> Unit,
    selection: Set<Long>?,
    onToggleSelect: (Long) -> Unit,
    onSelectAll: (List<Song>) -> Unit,
    onExitSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onAddSelectedToPlaylist: () -> Unit,
    playlists: List<Playlist>,
    cancionesDe: (Playlist) -> List<Song>,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlaylistLongPress: (Playlist) -> Unit,
    onNewPlaylist: () -> Unit,
    orden: Orden,
    onOpenOrden: () -> Unit,
    /** Carpetas que podrían ser playlist (ruta, cantidad). */
    sugerencias: List<Pair<String, Int>>,
    onCrearDeCarpeta: (String) -> Unit,
    onIgnorarCarpeta: (String) -> Unit,
    onRestaurar: () -> Unit,
    perfil: dev.moros.onix.data.Perfil,
    onOpenPerfil: () -> Unit,
    /** Al buscar: última fila "Buscar «x» en internet" (lleva a Explorar con la búsqueda hecha). */
    onBuscarEnInternet: ((String) -> Unit)? = null,
    /** Biblioteca vacía: botón para ir a Explorar. */
    onIrAExplorar: (() -> Unit)? = null,
    /** Deslizar hacia abajo: volver a leer la música del celular. */
    onRefrescar: () -> Unit = {},
    /** Abrir el Grimorio. La pantalla principal ya no lo enseña (vive en Inicio); se queda para quien lo pase. */
    onAbrirGrimorio: (() -> Unit)? = null,
    /** Deslizar una canción: derecha = borrar del celular (pregunta) o, en Favoritos, quitarla de favoritos. */
    onDeslizarBorrar: ((Song) -> Unit)? = null,
    onDeslizarQuitarFavorita: ((Song) -> Unit)? = null,
    /** Deslizar a la izquierda: agregarla a una playlist. */
    onDeslizarAPlaylist: ((Song) -> Unit)? = null,
    /** Sin permiso de la música: la tarjeta que explica y lo pide (null si ya lo hay). */
    onDarPermiso: (() -> Unit)? = null,
    /** Id de la playlist que suena (para que su fila se llene) y cómo darle play/pausa desde la fila. */
    sonandoPlaylistId: String? = null,
    onTogglePlaylist: (Playlist) -> Unit = {},
    /** Sigue una lista a medias desde donde ibas. */
    onSeguirLista: (Continuar) -> Unit = {},
    /** Atrás desde lo que se abrió con [PedidoBiblioteca] (viniendo del Inicio). */
    onVolverAlInicio: () -> Unit = {},
) {
    MedirCuadros("Biblioteca")
    val seleccionando = selection != null
    val o = Onix.current
    val p = o.palette
    val actualId = player.song?.id
    var filtro by remember { mutableStateOf(PedidoBiblioteca.filtro ?: Filtro.TODO) }
    LaunchedEffect(PedidoBiblioteca.filtro) {
        PedidoBiblioteca.filtro?.let { filtro = it; PedidoBiblioteca.filtro = null }
    }
    var vistaTodo by remember { mutableStateOf(VistaTodo.CANCIONES) }
    // "Todo junto": filtro de arriba (null = todo), orden de las colecciones y lista o cuadrícula (se recuerdan).
    var filtroElegido by remember { mutableStateOf<FiltroTodo?>(null) }
    // En Disco siempre hay un separador puesto; el primero trae la caja y todas las canciones.
    val enDisco = dev.moros.onix.theme.DisenoElegido.diseno == dev.moros.onix.theme.Diseno.DISCO
    val filtroTodo = if (enDisco && Separador.entries.none { it.filtro == filtroElegido }) Separador.DISCOS.filtro else filtroElegido
    val listaTodo = androidx.compose.foundation.lazy.rememberLazyListState()
    // Lo que abres se ve desde su principio, no a la altura en la que ibas en lo otro; los filtros se quedan donde estén.
    val elegirFiltro: (FiltroTodo?) -> Unit = { f ->
        if (f != filtroElegido && listaTodo.firstVisibleItemIndex > 0) listaTodo.requestScrollToItem(1)
        filtroElegido = f
    }
    var buscando by remember { mutableStateOf(false) }
    var consulta by remember { mutableStateOf("") }
    var reconociendo by remember { mutableStateOf(false) }
    val contexto = androidx.compose.ui.platform.LocalContext.current
    var recientes by remember { mutableStateOf(BusquedasRecientes.leer(contexto)) }
    val guardarReciente = { if (consulta.isNotBlank()) recientes = BusquedasRecientes.agregar(contexto, consulta.trim()) }
    if (reconociendo) ReconocerSheet(onBuscar = { q -> reconociendo = false; consulta = q }, onDismiss = { reconociendo = false })
    // Vista (lista o bloques) POR PANTALLA: cada sección recuerda la suya.
    val vistasPrefs = remember { contexto.getSharedPreferences("vistas_biblioteca", 0) }
    var ordenTodo by remember { mutableStateOf(runCatching { OrdenTodo.valueOf(vistasPrefs.getString("todo_orden", null) ?: "") }.getOrDefault(OrdenTodo.RECIENTES)) }
    var rejillaTodo by remember { mutableStateOf(vistasPrefs.getBoolean("todo_rejilla", false)) }
    var vistasCambio by remember { mutableStateOf(0) }

    val enHistorial = filtro == Filtro.HISTORIAL && !seleccionando
    val dias = if (enHistorial) rememberHistorial() else emptyList()
    val porIdPropio = remember(songs) { songs.orEmpty().associateBy { it.id } }
    val enPlaylists = (filtro == Filtro.PLAYLISTS || (filtro == Filtro.TODO && vistaTodo == VistaTodo.PLAYLISTS)) && !seleccionando
    val termino = remember(consulta) { normalizar(consulta.trim()) }
    // Todo recordado: antes se filtraba y normalizaba la biblioteca entera en cada redibujado.
    val descargadasIds = dev.moros.onix.data.DescargasOnix.ids
    // Favoritas = Diario: de la más reciente a la más vieja, en tramos (esta semana, por mes y "Antes" sin fecha).
    val fechasFav = rememberFechasFavoritas(favorites, favoritasRemotas)
    val tramosFav = remember(songs, favorites, favoritasRemotas, fechasFav) {
        songs?.let { l -> diarioDeFavoritas(l.filter { it.id in favorites } + favoritasRemotas, fechasFav) }.orEmpty()
    }
    val porFiltro = remember(songs, filtro, filtroTodo, favorites, descargadasIds, favoritasRemotas, tramosFav) {
        when (filtro) {
            Filtro.TODO -> if (filtroTodo == FiltroTodo.DESCARGAS) songs?.let { dev.moros.onix.data.DescargasOnix.de(it) } else songs
            Filtro.FAVORITAS -> songs?.let { tramosFav.flatMap { it.canciones } }
            Filtro.DESCARGADAS -> songs?.let { dev.moros.onix.data.DescargasOnix.de(it) }
            else -> songs
        }
    }
    remember { dev.moros.onix.data.ArtistasSeguidos.cargar(contexto); dev.moros.onix.data.DescargasOnix.cargar(contexto) }
    LaunchedEffect(songs) { songs?.let { dev.moros.onix.data.DescargasOnix.sembrarSiHaceFalta(contexto, it) } }
    val esGrupo = filtro == Filtro.ALBUMES || filtro == Filtro.ARTISTAS
    var ordenSeguidos by remember { mutableStateOf(contexto.getSharedPreferences("vistas_biblioteca", 0).getString("orden_seguidos", "top") ?: "top") }
    var hojaSeguidos by remember { mutableStateOf(false) }
    if (hojaSeguidos) OrdenSeguidosSheet(ordenSeguidos, onPick = {
        ordenSeguidos = it; contexto.getSharedPreferences("vistas_biblioteca", 0).edit().putString("orden_seguidos", it).apply(); hojaSeguidos = false
    }, onDismiss = { hojaSeguidos = false })
    val filasYt = dev.moros.onix.data.Recomendaciones.enMemoria
    // Quien sigues desde "Para ti" se queda ahí (con su aro) mientras no salgas; la próxima vez ya no sale.
    val seguidosAqui = remember(filtro, filtroTodo) { androidx.compose.runtime.mutableStateListOf<String>() }
    val recomendados = remember(filasYt, songs, dev.moros.onix.data.ArtistasSeguidos.lista, seguidosAqui.toList()) {
        if (filasYt == null) emptyList()
        else dev.moros.onix.data.artistasRecomendados(filasYt, songs.orEmpty(), 12)
            .filter { !dev.moros.onix.data.ArtistasSeguidos.sigue(it.nombre) || it.nombre in seguidosAqui }
    }
    val seguirDesdeParaTi: (dev.moros.onix.data.ArtistaRecomendado) -> Unit = { a ->
        if (a.nombre !in seguidosAqui) seguidosAqui += a.nombre
        dev.moros.onix.data.ArtistasSeguidos.alternar(contexto, a.nombre, a.canal.orEmpty())
    }
    var ordenAlb by remember { mutableStateOf(OrdenAlbumes.RECIENTES) }
    var ordenArt by remember { mutableStateOf(OrdenArtistas.MAS) }
    // Cuánto tiempo has oído cada canción (para "el que más pones" y "Más escuchados"). Por título y artista, no
    // por id: lo que oíste por internet antes de bajarla también cuenta para el archivo.
    val oidoPorCancion = remember(songs, dev.moros.onix.data.PlayLog.enMemoria) {
        val porClave = HashMap<String, Long>()
        dev.moros.onix.data.PlayLog.enMemoria.orEmpty().forEach { e ->
            val k = dev.moros.onix.data.claveDeEscucha(e)
            porClave[k] = (porClave[k] ?: 0L) + e.escuchadoMs
        }
        val m = HashMap<Long, Long>()
        songs.orEmpty().forEach { s ->
            val k = dev.moros.onix.data.normalTexto(s.title) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(s.artist))
            porClave[k]?.let { m[s.id] = it }
        }
        m
    }
    val grupos = remember(songs, filtro, ordenAlb, ordenArt, oidoPorCancion) {
        if (!esGrupo) emptyList()
        else if (filtro == Filtro.ALBUMES) {
            // Última escucha: el que oíste más recientemente primero (si nunca sonó, por cuándo llegó al celular).
            val ultimas = dev.moros.onix.data.UltimasEscuchas(dev.moros.onix.data.PlayLog.enMemoria.orEmpty())
            // Solo discos con 2 o más canciones tuyas: cada sencillo bajado trae su propio "álbum" de 1 canción.
            val albs = agrupar(songs.orEmpty(), false).filter { it.canciones.size >= 2 }
            when (ordenAlb) {
                OrdenAlbumes.RECIENTES -> albs.sortedWith(
                    compareByDescending<Grupo> { g -> g.canciones.maxOf { ultimas.de(it.id) } }
                        .thenByDescending { g -> g.canciones.maxOf { it.dateAdded } },
                )
                OrdenAlbumes.MAS -> albs.sortedByDescending { g -> g.canciones.sumOf { oidoPorCancion[it.id] ?: 0L } }
                OrdenAlbumes.AZ -> albs
            }
        } else agrupar(songs.orEmpty(), true).let { arts ->
            if (ordenArt == OrdenArtistas.MAS) arts.sortedByDescending { it.canciones.size } else arts
        }
    }
    // El álbum que más pones (por tiempo oído); sin escuchas, el primero de la lista.
    val albumTop = remember(grupos, filtro, oidoPorCancion) {
        if (filtro != Filtro.ALBUMES) null
        else grupos.maxByOrNull { g -> g.canciones.sumOf { oidoPorCancion[it.id] ?: 0L } }
            ?.takeIf { g -> g.canciones.any { (oidoPorCancion[it.id] ?: 0L) > 0L } } ?: grupos.firstOrNull()
    }
    val gruposVisibles = remember(grupos, buscando, termino) {
        if (buscando && termino.isNotEmpty()) grupos.filter { normalizar(it.nombre).contains(termino) } else grupos
    }
    remember { dev.moros.onix.data.RecientesBib.cargar(contexto) }
    val ultimaFavorita = dev.moros.onix.data.RecientesBib.ultimaFavorita
    val ultimaEnPlaylist = dev.moros.onix.data.RecientesBib.ultimaEnPlaylist
    val escuchas = dev.moros.onix.data.PlayLog.enMemoria
    val ultimas = remember(escuchas) { dev.moros.onix.data.UltimasEscuchas(escuchas.orEmpty()) }
    // Foto de cada tarjeta: la última favorita, la última canción agregada a cualquier playlist, el
    // álbum que llegó más reciente, tu artista MÁS escuchado (de tus escuchas) y la última descargada.
    val portadas = remember(songs, favorites, playlists, descargadasIds, ultimaFavorita, ultimaEnPlaylist, escuchas) {
        val l = songs.orEmpty()
        val porIdLocal = l.associateBy { it.id }
        val favorita = ultimaFavorita?.takeIf { it in favorites }?.let { porIdLocal[it] } ?: l.firstOrNull { it.id in favorites }
        val dePlaylist = ultimaEnPlaylist?.let { (pl, cancion) ->
            playlists.firstOrNull { it.id == pl }?.let { p -> cancionesDe(p).firstOrNull { it.id == cancion } }
        } ?: playlists.maxByOrNull { it.creada }?.let { cancionesDe(it).lastOrNull() }
        // Más escuchado = más tiempo sonado (por artista principal); su foto es su canción que más has oído.
        val artista = escuchas.orEmpty()
            .filter { it.id in porIdLocal }
            .groupBy { dev.moros.onix.data.artistaPrincipal(it.artista).lowercase() }
            .maxByOrNull { (_, e) -> e.sumOf { it.escuchadoMs } }
            ?.value?.groupingBy { it.id }?.eachCount()?.maxByOrNull { it.value }?.key?.let { porIdLocal[it] }
        mapOf<Filtro, Song?>(
            Filtro.FAVORITAS to favorita,
            Filtro.PLAYLISTS to dePlaylist,
            Filtro.ALBUMES to l.maxByOrNull { it.dateAdded },
            Filtro.ARTISTAS to (artista ?: l.filter { it.artist.isNotBlank() }.groupBy { it.artist }.maxByOrNull { it.value.size }?.value?.firstOrNull()),
            Filtro.DESCARGADAS to dev.moros.onix.data.DescargasOnix.de(l).firstOrNull(),
        )
    }
    val descargadasTodas = remember(songs, dev.moros.onix.data.DescargasOnix.ids) {
        val set = dev.moros.onix.data.DescargasOnix.ids.toSet()
        songs.orEmpty().filter { it.id in set }
    }
    // Solo la pantalla principal cambia entre lista y bloques; las secciones van en lista.
    // La pantalla principal va siempre en lista (la barra pegada de "Tus canciones" manda sobre ella).
    val puedeCambiarVista = false
    val vistaEf = if (buscando || !puedeCambiarVista) LibraryView.LISTA else {
        vistasCambio.let {
            vistasPrefs.getString(filtro.name, null)?.let { v -> runCatching { LibraryView.valueOf(v) }.getOrNull() }
                ?: (if (filtro == Filtro.TODO) view else LibraryView.LISTA)
        }
    }
    // Título, artista y álbum ya normalizados, una vez por biblioteca (y solo si buscas).
    val indice = remember(songs, buscando) {
        if (!buscando) emptyMap() else songs.orEmpty().associate { s -> s.id to (normalizar(s.title) + "\n" + normalizar(s.artist) + "\n" + normalizar(s.album)) }
    }
    FijadasPl.cargar(contexto)
    val fijadas = FijadasPl.ids
    val playlistsVisibles = remember(playlists, buscando, termino, fijadas) {
        val base = if (buscando && termino.isNotEmpty()) playlists.filter { normalizar(it.nombre).contains(termino) } else playlists
        base.sortedByDescending { it.id in fijadas }
    }
    val visibles = remember(porFiltro, buscando, termino, indice) {
        if (buscando && termino.isNotEmpty()) {
            porFiltro?.filter { s -> (indice[s.id] ?: (normalizar(s.title) + "\n" + normalizar(s.artist) + "\n" + normalizar(s.album))).contains(termino) }
        } else {
            porFiltro
        }
    }

    // Accesos de la pantalla principal: portadas en chiquito de lo que hay adentro.
    val albumesTodos = remember(songs, escuchas) {
        agrupar(songs.orEmpty(), false).filter { it.canciones.size >= 2 }.sortedWith(
            compareByDescending<Grupo> { g -> g.canciones.maxOf { ultimas.de(it.id) } }
                .thenByDescending { g -> g.canciones.maxOf { it.dateAdded } },
        )
    }
    val artistasTodos = remember(songs) { agrupar(songs.orEmpty(), true).sortedByDescending { it.canciones.size } }
    val playlistsAcceso = remember(playlists, fijadas) {
        playlists.filter { it.grimorio == null }.sortedByDescending { it.id in fijadas }.take(3).map { it to cancionesDe(it) }
    }
    val totalFavoritas = remember(songs, favorites, favoritasRemotas) { songs.orEmpty().count { it.id in favorites } + favoritasRemotas.size }
    val seguidosNombres = dev.moros.onix.data.ArtistasSeguidos.lista
    val elementos = remember(filtroTodo, ordenTodo, totalFavoritas, descargadasTodas, playlists, fijadas, albumesTodos, artistasTodos, escuchas, seguidosNombres) {
        armarTodoJunto(
            filtroTodo, ordenTodo, totalFavoritas, descargadasTodas.size, playlists, cancionesDe, fijadas,
            albumesTodos, artistasTodos, ultimas, seguidosNombres.map { normalizar(it.nombre) }.toSet(),
        )
    }
    val continuar = remember(playlists, albumesTodos, fijadas, escuchas) {
        sigueDondeTeQuedaste(playlists, cancionesDe, albumesTodos, fijadas, ultimas)
    }
    var ordenPlTodo by remember { mutableStateOf(OrdenPlTodo.RECIENTES) }
    var ordenAlTodo by remember { mutableStateOf(OrdenAlbumes.RECIENTES) }
    var ordenArtTodo by remember { mutableStateOf(OrdenArtTodo.MAS) }
    val oidoDe: (Grupo) -> Long = { g -> g.canciones.sumOf { oidoPorCancion[it.id] ?: 0L } }
    val oidoArtistas = remember(escuchas) { oidoDeArtistas(escuchas.orEmpty()) }
    val artistasConOido = remember(artistasTodos, oidoArtistas, seguidosNombres) {
        artistasDelFiltro(artistasTodos, oidoArtistas, seguidosNombres.map { dev.moros.onix.data.normalTexto(it.nombre) }.toSet())
    }
    val albumesFiltro = remember(albumesTodos, ordenAlTodo, oidoPorCancion) {
        when (ordenAlTodo) {
            OrdenAlbumes.RECIENTES -> albumesTodos
            OrdenAlbumes.MAS -> albumesTodos.sortedByDescending(oidoDe)
            OrdenAlbumes.AZ -> albumesTodos.sortedBy { normalizar(it.nombre) }
        }
    }
    val artistasFiltro = remember(artistasConOido, ordenArtTodo, oidoArtistas) {
        when (ordenArtTodo) {
            OrdenArtTodo.MAS -> artistasConOido.sortedWith(
                compareByDescending<Grupo> { oidoArtistas.de(it.nombre) }.thenByDescending { comoPrincipal(it) }.thenByDescending { it.canciones.size },
            )
            OrdenArtTodo.AZ -> artistasConOido.sortedWith(compareBy(ORDEN_AZ) { it.nombre })
        }
    }
    val artistasTop = remember(artistasConOido, oidoArtistas) {
        artistasConOido.map { it to oidoArtistas.de(it.nombre) }.filter { it.second >= 60_000L }.sortedByDescending { it.second }.take(8)
    }
    // Al tocar un artista se abre su página (con internet la de YouTube Music; sin internet, la tuya).
    val abrirArtista: (String) -> Unit = { n ->
        onAbrirArtista(n, dev.moros.onix.data.ArtistasSeguidos.lista.firstOrNull { normalizar(it.nombre) == normalizar(n) }?.canal.orEmpty())
    }
    // La caja no se reacomoda con lo que vas oyendo mientras la hojeas: solo si cambia tu música.
    val caja = remember(enDisco, songs, escuchas != null) {
        if (!enDisco) return@remember emptyList<DiscoDeCaja>()
        armarCaja(albumesTodos, songs.orEmpty(), ultimas::de)
    }
    val estadoCaja = remember { EstadoCaja() }
    val enCaja = enDisco && filtro == Filtro.TODO && filtroTodo == Separador.DISCOS.filtro
    // En "Todo" se ven canciones con los filtros Canciones o Descargas (y al seleccionar); si no, colecciones.
    val cancionesEnTodo = filtroTodo?.deCanciones == true || seleccionando
    val abrirElemento: (ElementoBib) -> Unit = { el ->
        when (el) {
            is ElementoBib.Favoritas -> filtro = Filtro.FAVORITAS
            is ElementoBib.Descargas -> filtro = Filtro.DESCARGADAS
            is ElementoBib.DePlaylist -> onOpenPlaylist(el.pl)
            is ElementoBib.DeAlbum -> onPlay(el.g.canciones, 0)
            is ElementoBib.DeArtista -> abrirArtista(el.g.nombre)
        }
    }

    // Encabezado: va dentro de la lista para que se desplace con ella.
    val encabezado: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            if (filtro == Filtro.TODO) {
                if (enDisco) CabezaCaja(onHistorial = { filtro = Filtro.HISTORIAL }) { buscando = true }
                else CabezaTodoJunto(perfil, onOpenPerfil, onAjustes = onOpenMenu, onBuscar = { buscando = true }, conRolo = !songs.isNullOrEmpty())
                if (filtroTodo == null && continuar.isNotEmpty()) {
                    TarjetasSigue(
                        continuar,
                        onAbrir = { c -> if (c.playlist != null) onOpenPlaylist(c.playlist) else onPlay(c.canciones, if (c.aMedias) c.desde else 0) },
                        onPlay = onSeguirLista,
                    )
                }
                if (!enDisco) Spacer(Modifier.height(8.dp))
            } else {
                val sigues = dev.moros.onix.data.ArtistasSeguidos.lista.size
                when (filtro) {
                    Filtro.FAVORITAS -> {
                        val fav = visibles.orEmpty()
                        CabezaInterior("Favoritas", null, derecha = if (fav.isEmpty()) null else "${fav.size} · ${tiempoTotal(fav)}")
                        // La más reciente con fecha; si ninguna tiene, la última a la que le diste corazón (si sigue siendo favorita).
                        val ultima = fav.firstOrNull { fechasFav[it.id] != null } ?: fav.firstOrNull { it.id == ultimaFavorita }
                        ultima?.let { u -> UltimaFavorita(u, fechasFav[u.id]) { onPlay(fav, fav.indexOf(u).coerceAtLeast(0)) } }
                    }
                    Filtro.PLAYLISTS -> CabezaInterior(
                        "Playlists",
                        (if (playlists.size == 1) "1 playlist" else "${playlists.size} playlists") + " · mantén presionada una para fijarla",
                    )
                    Filtro.ALBUMES -> {
                        CabezaInterior("Álbumes", if (grupos.isEmpty()) "Aquí salen los discos de los que tengas 2 o más canciones." else "${grupos.size} con 2 o más canciones tuyas")
                        albumTop?.let { g -> AlbumQueMasPones(g) { onPlay(g.canciones, 0) } }
                    }
                    Filtro.ARTISTAS -> CabezaInterior("Artistas", "${grupos.size} en tu biblioteca" + if (sigues > 0) " · sigues a $sigues" else "")
                    Filtro.DESCARGADAS -> CabezaInterior("Descargas", "${cuantas(descargadasTodas.size)} · suenan sin conexión")
                    Filtro.HISTORIAL -> CabezaInterior("Historial", "Todo lo que ha sonado, día por día")
                    Filtro.TODO -> {}
                }
                Spacer(Modifier.height(8.dp))
            }
            if (filtro == Filtro.TODO && onDarPermiso != null) {
                TarjetaSinPermiso(onDarPermiso)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    val estiloBib = Onix.biblioteca
    val arteSonando = if (filtro == Filtro.TODO && !enDisco) rememberArtwork(player.song?.uri, 64.dp) else null
    val luzSonando = remember(arteSonando, estiloBib.oscuro) { arteSonando?.let { colorDominante(it) }?.let { luzDe(it, estiloBib.oscuro).copy(alpha = if (estiloBib.oscuro) 0.16f else 0.30f) } }
    val luzBib = remember(luzSonando) { luzSonando?.let { LuzBiblioteca(it, 420.dp) } }

    androidx.compose.runtime.CompositionLocalProvider(LocalLuzBiblioteca provides luzBib) {
    Column(
        Modifier
            .fillMaxSize()
            .background(p.background)
            .then(if (luzBib != null) Modifier.onGloballyPositioned { luzBib.caja = it.boundsInRoot() } else Modifier)
            .drawBehind {
                // La principal: carbón liso como Explorar, con apenas una luz del color de lo que suena.
                if (filtro == Filtro.TODO) {
                    if (luzSonando != null) drawRect(
                        Brush.radialGradient(
                            listOf(luzSonando, Color.Transparent),
                            center = androidx.compose.ui.geometry.Offset(size.width / 2f, 0f),
                            radius = 420.dp.toPx(),
                        ),
                    )
                }
                // Las de adentro van en el carbón liso, como Explorar.
            }
            .margenSistema(),
    ) {
        // La flecha de la barra y el atrás del celular hacen lo mismo.
        val salirDeSeccion = {
            filtro = Filtro.TODO
            onExitSelection()
            if (PedidoBiblioteca.volverAlInicio) { PedidoBiblioteca.volverAlInicio = false; onVolverAlInicio() }
        }
        if (filtro != Filtro.TODO && !seleccionando && !buscando) BackHandler(onBack = salirDeSeccion)
        // Con un filtro de "Todo" puesto, atrás lo quita (antes te sacaba de la Biblioteca).
        if (filtro == Filtro.TODO && filtroTodo != null && !enCaja && !seleccionando && !buscando) BackHandler { elegirFiltro(null) }
        if (seleccionando) {
            BackHandler(onBack = onExitSelection)
            BarraSeleccion(
                cantidad = selection.orEmpty().size,
                todas = visibles.orEmpty().isNotEmpty() && visibles.orEmpty().all { it.id in selection.orEmpty() },
                onClose = onExitSelection,
                onSelectAll = { onSelectAll(visibles.orEmpty()) },
                onDelete = onDeleteSelected,
                onAddToPlaylist = onAddSelectedToPlaylist,
            )
        } else if (buscando) {
            BackHandler { buscando = false; consulta = "" }
            BarraBusqueda(
                consulta = consulta,
                onChange = { consulta = it },
                onClose = { buscando = false; consulta = "" },
                onBuscada = { guardarReciente() },
                onReconocer = { reconociendo = true },
            )
        }

        // Cada sección con su propio scroll: "Todo" recuerda dónde ibas; las demás empiezan arriba cada vez que entras
        // (antes compartían una sola lista: bajar en Artistas también bajaba "Todo").
        val listaLib = if (filtro == Filtro.TODO) listaTodo else remember(filtro) { androidx.compose.foundation.lazy.LazyListState() }
        val cuadricula = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        if (filtro != Filtro.TODO && !seleccionando && !buscando) {
            val densidad = androidx.compose.ui.platform.LocalDensity.current
            // El título grande mide ~48 dp: en cuanto se va, la barra se vuelve sólida y lo enseña en chico.
            val encogida by remember(listaLib) {
                androidx.compose.runtime.derivedStateOf { listaLib.firstVisibleItemIndex > 0 || listaLib.firstVisibleItemScrollOffset > with(densidad) { 48.dp.toPx() } }
            }
            BarraInterior(
                titulo = when (filtro) {
                    Filtro.FAVORITAS -> "Favoritas"
                    Filtro.DESCARGADAS -> "Descargas"
                    else -> filtro.nombre
                },
                encogida = encogida,
                onBack = salirDeSeccion,
                onBuscar = { buscando = true },
            )
        }
        SubirAlTocarPestana {
            if (vistaEf == LibraryView.LISTA) listaLib.animateScrollToItem(0) else cuadricula.animateScrollToItem(0)
        }
        // Deslizar hacia abajo: vuelve a leer la música del celular (por si algo no apareció).
        var refrescando by remember { mutableStateOf(false) }
        val alcanceLib = androidx.compose.runtime.rememberCoroutineScope()
        DeslizarParaRefrescar(
            refrescando = refrescando,
            onRefrescar = {
                refrescando = true
                onRefrescar()
                alcanceLib.launch { kotlinx.coroutines.delay(800); refrescando = false }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
        Box(Modifier.fillMaxSize()) {
            val lista = visibles.orEmpty()
            if (buscando) {
                PanelBusqueda(
                    consulta = consulta,
                    termino = termino,
                    songs = songs.orEmpty(),
                    indice = indice,
                    playlists = playlists,
                    recientes = recientes,
                    actualId = actualId,
                    isPlaying = player.isPlaying,
                    onElegirReciente = { consulta = it },
                    onQuitarReciente = { recientes = BusquedasRecientes.quitar(contexto, it) },
                    onBorrarRecientes = { recientes = BusquedasRecientes.borrar(contexto) },
                    onUsada = { guardarReciente() },
                    onPlay = onPlay,
                    onLongPress = onLongPress,
                    onOpenPlaylist = onOpenPlaylist,
                    cancionesDe = cancionesDe,
                    onBuscarEnInternet = onBuscarEnInternet,
                )
            } else if (vistaEf == LibraryView.LISTA) {
                // 8dp de la lista + 8dp de cada fila = todo arranca a 16dp del borde.
                LazyColumn(state = listaLib, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = o.space(1), bottom = o.space(1) + LocalEspacioMini.current)) {
                    if (!buscando) item(key = "encabezado") { encabezado() }
                    if (!buscando && !seleccionando && filtro == Filtro.TODO) stickyHeader(key = "filtros-todo") {
                        if (enDisco) SeparadoresCaja(filtroTodo) { elegirFiltro(it.filtro) }
                        else FiltrosTodoJunto(
                            onHistorial = { filtro = Filtro.HISTORIAL },
                            filtro = filtroTodo,
                            onFiltro = elegirFiltro,
                            orden = ordenTodo,
                            onOrden = {
                                ordenTodo = OrdenTodo.entries[(ordenTodo.ordinal + 1) % OrdenTodo.entries.size]
                                vistasPrefs.edit().putString("todo_orden", ordenTodo.name).apply()
                            },
                            rejilla = rejillaTodo,
                            onRejilla = { rejillaTodo = !rejillaTodo; vistasPrefs.edit().putBoolean("todo_rejilla", rejillaTodo).apply() },
                            ordenCanciones = orden.nombre,
                            cuantas = lista.size,
                            onOrdenCanciones = onOpenOrden,
                            onAleatorio = if (lista.isEmpty()) null else ({ onPlay(lista.shuffled(), 0) }),
                            onPlay = if (lista.isEmpty()) null else ({ onPlay(lista, 0) }),
                        )
                    }
                    if (!buscando && enCaja) {
                        if (caja.isNotEmpty()) item(key = "caja") {
                            Column {
                                Box(Modifier.aSangre(8.dp)) { CajaDeDiscos(caja, estadoCaja, player, onPlay, onTogglePlay) }
                                PieDeCaja(caja, estadoCaja, onVerAlbumes = if (albumesTodos.size < 2) null else ({ filtro = Filtro.ALBUMES }))
                            }
                        }
                        if (lista.isNotEmpty()) item(key = "cabeza-canciones") {
                            CabezaCanciones("Todas tus canciones", orden.nombre, lista.size, onOpenOrden, { onPlay(lista.shuffled(), 0) }, { onPlay(lista, 0) })
                        }
                    }
                    if (!buscando && filtro == Filtro.TODO && !cancionesEnTodo) {
                        val largoPl: (ElementoBib) -> (() -> Unit)? = { el -> (el as? ElementoBib.DePlaylist)?.let { { onPlaylistLongPress(it.pl) } } }
                        val filaDe: @Composable (ElementoBib) -> Unit = { el ->
                            FilaElementoBib(
                                el,
                                sonando = el is ElementoBib.DePlaylist && sonandoPlaylistId == el.pl.id,
                                girando = el is ElementoBib.DePlaylist && sonandoPlaylistId == el.pl.id && player.isPlaying,
                                onClick = { abrirElemento(el) },
                                onLongClick = largoPl(el),
                            )
                        }
                        when (filtroTodo) {
                            FiltroTodo.PLAYLISTS -> {
                                item(key = "nueva") {
                                    Column {
                                        if (enDisco) Spacer(Modifier.height(16.dp))
                                        NuevaPlaylist(cuadro = false, onClick = onNewPlaylist)
                                    }
                                }
                                sugerencias.forEach { (carpeta, n) ->
                                    item(key = "sug-$carpeta") {
                                        CarpetaDetectada(carpeta, n, onCrear = { onCrearDeCarpeta(carpeta) }, onIgnorar = { onIgnorarCarpeta(carpeta) })
                                    }
                                }
                                val arriba = elementos.filter { it is ElementoBib.Favoritas || (it as? ElementoBib.DePlaylist)?.fijada == true }
                                val resto = elementos.filterIsInstance<ElementoBib.DePlaylist>().filter { !it.fijada }.let { l ->
                                    when (ordenPlTodo) {
                                        OrdenPlTodo.RECIENTES -> l.sortedWith(compareByDescending<ElementoBib.DePlaylist> { it.ultima }.thenByDescending { it.pl.creada })
                                        OrdenPlTodo.AZ -> l.sortedBy { normalizar(it.nombre) }
                                        OrdenPlTodo.MAS -> l.sortedByDescending { it.canciones.size }
                                    }
                                }
                                item(key = "t-fijadas") { TramoTodo("Fijadas · ${arriba.size}") }
                                itemsIndexed(arriba, key = { _, el -> el.clave }) { _, el -> filaDe(el) }
                                if (resto.isNotEmpty()) {
                                    item(key = "t-tus-pl") {
                                        Column {
                                            TramoTodo("Tus playlists · ${resto.size}")
                                            PildorasOrden(OrdenPlTodo.entries, ordenPlTodo, { it.nombre }, { ordenPlTodo = it })
                                        }
                                    }
                                    itemsIndexed(resto, key = { _, el -> el.clave }) { _, el -> filaDe(el) }
                                }
                            }
                            FiltroTodo.ALBUMES -> {
                                if (albumesFiltro.isNotEmpty()) item(key = "orden-al") { PildorasOrden(OrdenAlbumes.entries, ordenAlTodo, { it.nombre }, { ordenAlTodo = it }) }
                                itemsIndexed(albumesFiltro.chunked(2), key = { _, par -> "alt-" + par.first().nombre + "\u0000" + par.first().sub }) { _, par ->
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        par.forEach { g -> CeldaAlbum(g, Modifier.weight(1f)) { onPlay(g.canciones, 0) } }
                                        if (par.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                            FiltroTodo.ARTISTAS -> {
                                val seguidos = dev.moros.onix.data.ArtistasSeguidos.lista
                                if (seguidos.isNotEmpty()) item(key = "t-siguiendo") {
                                    Column {
                                        TramoTodo("Siguiendo · ${seguidos.size}")
                                        FilaSiguiendo(seguidos, songs.orEmpty()) { a -> onAbrirArtista(a.nombre, a.canal) }
                                    }
                                }
                                if (recomendados.isNotEmpty()) item(key = "t-para-ti") {
                                    Column {
                                        TramoTodo(if (seguidos.isEmpty()) "Para seguir" else "Para ti")
                                        FilaParaTi(
                                            recomendados,
                                            onAbrir = { a -> onAbrirArtista(a.nombre, a.canal.orEmpty()) },
                                            onSeguir = seguirDesdeParaTi,
                                        )
                                    }
                                }
                                if (artistasTop.size >= 3) item(key = "t-top") {
                                    Column {
                                        TramoTodo("Los que más pones")
                                        CirculosTop(artistasTop) { g -> abrirArtista(g.nombre) }
                                    }
                                }
                                if (artistasFiltro.isNotEmpty()) item(key = "t-todos") {
                                    Column {
                                        TramoTodo("Todos · ${artistasFiltro.size}")
                                        PildorasOrden(OrdenArtTodo.entries, ordenArtTodo, { it.nombre }, { ordenArtTodo = it })
                                    }
                                }
                                var letraAntes = ""
                                artistasFiltro.forEach { g ->
                                    if (ordenArtTodo == OrdenArtTodo.AZ) {
                                        val letra = letraAZ(g.nombre)
                                        if (letra != letraAntes) {
                                            letraAntes = letra
                                            item(key = "letra-$letra") { LetraTodo(letra) }
                                        }
                                    }
                                    item(key = "art-" + g.nombre) { FilaArtistaTodo(g, oidoArtistas.de(g.nombre)) { abrirArtista(g.nombre) } }
                                }
                            }
                            else -> if (rejillaTodo) {
                                itemsIndexed(elementos.chunked(3), key = { _, t -> "rej-" + t.first().clave }) { _, trio ->
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        trio.forEach { el -> CeldaElementoBib(el, Modifier.weight(1f), { abrirElemento(el) }, largoPl(el)) }
                                        repeat(3 - trio.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            } else {
                                itemsIndexed(elementos, key = { _, el -> el.clave }) { _, el -> filaDe(el) }
                            }
                        }
                        if (songs != null && songs.isEmpty() && playlists.isEmpty()) item(key = "vacio-todo") { Vacio(filtro, false, onIrAExplorar) }
                    }
                    if (enPlaylists) {
                        // Prototipo: Nueva playlist · Carpetas detectadas · Tus playlists.
                        if (!buscando) item(key = "nueva") { NuevaPlaylist(cuadro = false, onClick = onNewPlaylist) }
                        if (!buscando && sugerencias.isNotEmpty()) {
                            item(key = "sug-titulo") { SeccionBib("Carpetas detectadas") }
                            sugerencias.forEach { (carpeta, n) ->
                                item(key = "sug-$carpeta") {
                                    CarpetaDetectada(carpeta, n, onCrear = { onCrearDeCarpeta(carpeta) }, onIgnorar = { onIgnorarCarpeta(carpeta) })
                                }
                            }
                        }
                        if (!buscando && playlists.isNotEmpty()) item(key = "sug-fin") { SeccionBib("Tus playlists") }
                        itemsIndexed(playlistsVisibles, key = { _, pl -> pl.id }) { i, pl ->
                            val suena = sonandoPlaylistId == pl.id
                            val cancs = cancionesDe(pl)
                            PlaylistRow(
                                pl,
                                cancs,
                                showDivider = i < playlistsVisibles.lastIndex,
                                onClick = { onOpenPlaylist(pl) },
                                onLongClick = { onPlaylistLongPress(pl) },
                                fijada = pl.id in fijadas,
                                progreso = if (suena) ProgresoPl(cancs.map { it.id }, actualId, player.song?.durationMs ?: 0L) else null,
                                sonando = suena && player.isPlaying,
                                onPlay = { onTogglePlaylist(pl) },
                            )
                        }
                        if (playlists.isEmpty()) item(key = "sin-playlists") { SinPlaylists(onRestaurar) }
                    } else if (esGrupo) {
                        if (filtro == Filtro.ARTISTAS) {
                            // Los que sigues (el más nuevo primero), en círculos; luego "Para ti" con su botón de Seguir.
                            val seguidos = dev.moros.onix.data.ArtistasSeguidos.lista
                            if (seguidos.isEmpty()) item(key = "sin-seguidos") { Column { Spacer(Modifier.height(16.dp)); SinSeguidos() } }
                            else item(key = "siguiendo") {
                                Column {
                                    EtiquetaInterior("Siguiendo · ${seguidos.size}")
                                    FilaSiguiendo(seguidos, songs.orEmpty()) { a -> onAbrirArtista(a.nombre, a.canal) }
                                }
                            }
                            if (recomendados.isNotEmpty()) item(key = "para-ti") {
                                Column {
                                    EtiquetaInterior("Para ti")
                                    FilaParaTi(
                                        recomendados,
                                        onAbrir = { a -> onAbrirArtista(a.nombre, a.canal.orEmpty()) },
                                        onSeguir = seguirDesdeParaTi,
                                    )
                                }
                            }
                            item(key = "aire-tus") { Spacer(Modifier.height(16.dp)) }
                            stickyHeader(key = "orden-artistas") {
                                PildorasOrden(OrdenArtistas.entries, ordenArt, { it.nombre }, { ordenArt = it }, titulo = "Tus artistas")
                            }
                            itemsIndexed(gruposVisibles.chunked(3), key = { _, t -> "art-" + t.first().nombre }) { _, trio ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    trio.forEach { g -> CeldaArtista(g, Modifier.weight(1f)) { abrirArtista(g.nombre) } }
                                    repeat(3 - trio.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        } else {
                            if (grupos.isNotEmpty()) stickyHeader(key = "orden-albumes") {
                                PildorasOrden(OrdenAlbumes.entries, ordenAlb, { it.nombre }, { ordenAlb = it })
                            }
                            itemsIndexed(gruposVisibles.chunked(2), key = { _, par -> "alb-" + par.first().nombre }) { _, par ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    par.forEach { g -> CeldaAlbum(g, Modifier.weight(1f)) { onPlay(g.canciones, 0) } }
                                    if (par.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else if (enHistorial) {
                        historial(dias, porIdPropio, player, java.time.LocalDate.now(), onPlay, onTogglePlay, onLongPress, onDeslizarAPlaylist, onBuscarEnInternet)
                        if (dias.isEmpty() && player.song == null) item(key = "h-vacio") { SinHistorial() }
                    } else if (visibles != null && lista.isEmpty() && (filtro != Filtro.TODO || cancionesEnTodo || buscando)) {
                        item(key = "vacio") { Vacio(filtro, buscando && termino.isNotEmpty(), onIrAExplorar, sinBajadas = !songs.isNullOrEmpty() && (filtro == Filtro.DESCARGADAS || (filtro == Filtro.TODO && filtroTodo == FiltroTodo.DESCARGAS))) }
                    }
                    // El filtro Descargas enseña lo mismo que la pantalla de Descargas: espacio, lo que baja y las palomitas.
                    val enDescargas = filtro == Filtro.DESCARGADAS || (filtro == Filtro.TODO && filtroTodo == FiltroTodo.DESCARGAS && !seleccionando)
                    if (!buscando && enDescargas) {
                        item(key = "tarjeta-descargadas") {
                            val completas = playlists.count { pl -> pl.canciones.isNotEmpty() && pl.canciones.none { it < 0 } }
                            Column {
                                if (enDisco) Spacer(Modifier.height(16.dp))
                                TarjetaDescargadas(descargadasTodas.map { it.id }, descargadasTodas.size, completas)
                            }
                        }
                        item(key = "descargando") { DescargandoAhora() }
                        if (lista.isNotEmpty()) item(key = "t-recientes") { SeccionBib("Suenan sin conexión") }
                    }
                    val filaCancion: @Composable (Int, Song) -> Unit = { i, song ->
                        val enFavoritas = filtro == Filtro.FAVORITAS
                        Deslizable(
                            clave = song.id,
                            derecha = when {
                                seleccionando -> null
                                enFavoritas -> onDeslizarQuitarFavorita?.let { f ->
                                    AccionDeslizar("Quitar de favoritos", Icons.Outlined.FavoriteBorder, peligro = true, seVa = true) { f(song) }
                                }
                                song.esRemota -> null
                                else -> onDeslizarBorrar?.let { f ->
                                    AccionDeslizar("Borrar", Icons.Outlined.DeleteOutline, peligro = true, seVa = false) { f(song) }
                                }
                            },
                            izquierda = if (seleccionando) null else onDeslizarAPlaylist?.let { f ->
                                AccionDeslizar("A una playlist", Icons.AutoMirrored.Outlined.PlaylistAdd, peligro = false, seVa = false) { f(song) }
                            },
                        ) {
                        FilaCancionBib(
                            song,
                            isCurrent = song.id == actualId,
                            isPlaying = player.isPlaying,
                            tarjeta = false,
                            onClick = { if (seleccionando) onToggleSelect(song.id) else onPlay(lista, i) },
                            onLongClick = { if (seleccionando) onToggleSelect(song.id) else onLongPress(song) },
                            derecha = if (enDescargas) ({ Icon(IconosBib.listo, "Sin conexión", tint = estiloBib.verde, modifier = Modifier.size(20.dp)) }) else null,
                            seleccionando = seleccionando,
                            elegida = selection?.contains(song.id) == true,
                            conMenu = true,
                            // En lo que buscas no: el lado es el lugar de la canción en tu lista.
                            lado = if (enDisco && !buscando) ladoDe(i) else null,
                        )
                        }
                    }
                    if (!enPlaylists && !esGrupo && !enHistorial && (filtro != Filtro.TODO || cancionesEnTodo || buscando)) {
                        if (filtro == Filtro.FAVORITAS && lista.isNotEmpty()) {
                            if (!seleccionando) stickyHeader(key = "acciones-fav") {
                                AccionesPegadas(onPlay = { onPlay(lista, 0) }, onRuleta = { onPlay(lista.shuffled(), 0) })
                            }
                            var base = 0
                            tramosFav.forEach { t ->
                                val desde = base
                                item(key = "tramo-" + t.nombre) { TituloTramo(t.nombre, t.canciones.size) }
                                itemsIndexed(t.canciones, key = { _, s -> s.id }) { j, song -> filaCancion(desde + j, song) }
                                base += t.canciones.size
                            }
                        } else itemsIndexed(lista, key = { _, s -> s.id }) { i, song -> filaCancion(i, song) }
                    }
                    if (buscando && consulta.isNotBlank() && onBuscarEnInternet != null) {
                        item(key = "internet") { BuscarEnInternet(consulta.trim()) { onBuscarEnInternet(consulta.trim()) } }
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = cuadricula,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = o.space(1), bottom = o.space(1) + LocalEspacioMini.current),
                    horizontalArrangement = Arrangement.spacedBy(o.space(2)),
                    verticalArrangement = Arrangement.spacedBy(o.space(2)),
                ) {
                    if (!buscando) item(key = "encabezado", span = { GridItemSpan(maxLineSpan) }) { encabezado() }
                    if (enPlaylists) {
                        if (!buscando && sugerencias.isNotEmpty()) {
                            item(key = "sug-titulo", span = { GridItemSpan(maxLineSpan) }) { TituloSeccion("CARPETAS ENCONTRADAS") }
                            sugerencias.forEach { (carpeta, n) ->
                                item(key = "sug-$carpeta", span = { GridItemSpan(maxLineSpan) }) {
                                    CarpetaSugerida(carpeta, n, onCrear = { onCrearDeCarpeta(carpeta) }, onIgnorar = { onIgnorarCarpeta(carpeta) })
                                }
                            }
                            item(key = "sug-fin", span = { GridItemSpan(maxLineSpan) }) { TituloSeccion("TUS PLAYLISTS") }
                        }
                        if (!buscando) item(key = "nueva") { NuevaPlaylist(cuadro = true, onClick = onNewPlaylist) }
                        itemsIndexed(playlistsVisibles, key = { _, pl -> pl.id }) { _, pl ->
                            PlaylistTile(
                                pl, cancionesDe(pl), onClick = { onOpenPlaylist(pl) }, onLongClick = { onPlaylistLongPress(pl) },
                                fijada = pl.id in fijadas, sonando = sonandoPlaylistId == pl.id && player.isPlaying, onPlay = { onTogglePlaylist(pl) },
                            )
                        }
                        if (playlists.isEmpty()) item(key = "sin-playlists", span = { GridItemSpan(maxLineSpan) }) { SinPlaylists(onRestaurar) }
                    } else if (visibles != null && lista.isEmpty()) {
                        item(key = "vacio", span = { GridItemSpan(maxLineSpan) }) { Vacio(filtro, buscando && termino.isNotEmpty(), onIrAExplorar) }
                    }
                    if (!enPlaylists && !esGrupo) itemsIndexed(lista, key = { _, s -> s.id }) { i, song ->
                        SongTile(
                            song,
                            isCurrent = song.id == actualId,
                            selecting = seleccionando,
                            selected = selection?.contains(song.id) == true,
                            onClick = { if (seleccionando) onToggleSelect(song.id) else onPlay(lista, i) },
                            onLongClick = { if (seleccionando) onToggleSelect(song.id) else onLongPress(song) },
                        )
                    }
                    if (buscando && consulta.isNotBlank() && onBuscarEnInternet != null) {
                        item(key = "internet", span = { GridItemSpan(maxLineSpan) }) {
                            BuscarEnInternet(consulta.trim()) { onBuscarEnInternet(consulta.trim()) }
                        }
                    }
                }
            }
        }
        }

        if (!LocalEnPestanas.current && player.song != null) {
            MiniPlayer(player, onOpen = onOpenPlayer, onTogglePlay = onTogglePlay)
        }
    }
    }
}

@Composable
internal fun Chip(texto: String, selected: Boolean, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val shape = RoundedCornerShape(8.dp)
    // El cambio de filtro se desvanece en vez de saltar.
    val borde by androidx.compose.animation.animateColorAsState(if (selected) p.borderStrong else p.border, androidx.compose.animation.core.tween(220), label = "borde")
    val fondo by androidx.compose.animation.animateColorAsState(if (selected) p.surface else p.background, androidx.compose.animation.core.tween(220), label = "fondo")
    val letra by androidx.compose.animation.animateColorAsState(if (selected) p.textPrimary else p.textSecondary, androidx.compose.animation.core.tween(220), label = "letra")
    Box(
        Modifier
            .tocableHundido(onClick, hundir = 0.95f)
            .border(1.dp, borde, shape)
            .background(fondo, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        OnixText(
            texto,
            size = o.text(13),
            color = letra,
            weight = FontWeight.Medium,
        )
    }
}

@Composable
private fun SinPlaylists(onRestaurar: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Column(Modifier.fillMaxWidth().padding(vertical = o.space(4)), horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText("Aún no tienes playlists", size = o.text(16), color = p.textPrimary, weight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        OnixText("Crea una, o mantén presionada una canción", size = o.text(13), color = p.textSecondary)
        Spacer(Modifier.height(o.space(3)))
        OnixText("¿Reinstalaste Foster? Restaurar respaldo", size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium,
            modifier = Modifier.clickableSinOnda(onRestaurar).padding(8.dp))
    }
}

@Composable
private fun Vacio(filtro: Filtro, buscando: Boolean, onIrAExplorar: (() -> Unit)? = null, sinBajadas: Boolean = false) {
    val o = Onix.current
    val p = o.palette
    if (buscando) {
        Column(Modifier.fillMaxWidth().padding(vertical = o.space(6)), horizontalAlignment = Alignment.CenterHorizontally) {
            OnixText("Sin resultados", size = o.text(16), color = p.textPrimary, weight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            OnixText("Busca por título, artista o álbum", size = o.text(13), color = p.textSecondary)
        }
        return
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = o.space(6)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OnixText(
            if (filtro == Filtro.FAVORITAS) "Aún no tienes favoritas" else if (sinBajadas) "Aún no has bajado nada" else "No encontré música",
            size = o.text(16),
            color = p.textPrimary,
            weight = FontWeight.Medium,
        )
        Spacer(Modifier.height(6.dp))
        OnixText(
            if (filtro == Filtro.FAVORITAS) "Toca el corazón en el reproductor" else if (sinBajadas) "Lo que bajes con Foster aparece aquí" else "Foster lee la música del almacenamiento compartido",
            size = o.text(13),
            color = p.textSecondary,
        )
        if (filtro != Filtro.FAVORITAS && onIrAExplorar != null) {
            Spacer(Modifier.height(o.space(3)))
            Box(
                Modifier
                    .border(1.dp, p.borderStrong, RoundedCornerShape(o.cardRadius))
                    .clickableSinOnda(onIrAExplorar)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                OnixText("Buscar música en internet", size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun SongRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    showDivider: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** Texto de la segunda línea; por defecto, el artista. */
    subtitle: String? = null,
    /** Lo que va a la derecha en lugar de la duración (por ejemplo, el asa de arrastre). */
    trailing: (@Composable () -> Unit)? = null,
    /** Fila como las de la Biblioteca nueva: 64 dp, sin bordes; la que suena lleva un velo claro que se desvanece. */
    nueva: Boolean = false,
    /** Su número en la lista (las playlists que se ven "con números"); null = sin número. */
    numero: Int? = null,
    /** Sin portada (solo número): la que suena lleva la onda donde va el número. */
    conPortada: Boolean = true,
    /** Pastilla chica junto al título ("NUEVA" en los mixes). */
    etiqueta: String? = null,
) {
    val o = Onix.current
    val p = o.palette
    val shape = RoundedCornerShape(if (nueva) 16.dp else 10.dp)
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    when {
                        !isCurrent -> Modifier
                        nueva -> Modifier.clip(shape).background(
                            Brush.horizontalGradient(listOf(p.textPrimary.copy(alpha = .12f), p.textPrimary.copy(alpha = 0f))),
                        )
                        else -> Modifier.border(1.dp, p.borderStrong, shape).background(p.surface, shape)
                    },
                )
                .then(if (onLongClick != null) Modifier.toqueSinOnda(onClick, onLongClick) else Modifier.clickableSinOnda(onClick))
                .then(if (nueva) Modifier.height(64.dp).padding(horizontal = 8.dp) else Modifier.padding(horizontal = 8.dp, vertical = 10.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (numero != null) {
                Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterEnd) {
                    if (isCurrent && !conPortada) Onda(animada = isPlaying, color = p.textPrimary)
                    else OnixText("$numero", size = o.text(14), color = if (isCurrent) p.textPrimary else p.textSecondary,
                        weight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium)
                }
                Spacer(Modifier.width(if (conPortada) 12.dp else 0.dp))
            }
            // La canción que suena lleva la onda encima de su portada: no ocupa espacio propio.
            if (conPortada || numero == null) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                ArtThumb(song, 48.dp)
                if (isCurrent) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(o.coverRadius + 2.dp))
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) { Onda(animada = isPlaying, color = Color(0xFFDEDEDE)) }
                }
            }
            Spacer(Modifier.width(o.space(2)))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OnixText(
                        song.title,
                        size = o.text(if (nueva) 16 else 15),
                        color = p.textPrimary,
                        weight = if (nueva || isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                        align = TextAlign.Start,
                        modifier = if (etiqueta == null) Modifier.fillMaxWidth() else Modifier.weight(1f, fill = false),
                    )
                    if (etiqueta != null) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(p.textPrimary.copy(alpha = .1f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            OnixText(etiqueta, size = o.text(10), color = p.textPrimary, weight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
                        }
                    }
                }
                val segunda = subtitle ?: song.artist
                if (segunda.isNotBlank()) {
                    Spacer(Modifier.height(if (nueva) 2.dp else 3.dp))
                    OnixText(segunda, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.width(o.space(2)))
            when {
                selecting -> Marca(selected)
                trailing != null -> trailing()
                else -> OnixText(tiempo(song.durationMs), size = o.text(12), color = p.textSecondary)
            }
        }
        if (showDivider && !isCurrent) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(p.border))
        }
    }
}

/** Tres barritas que suben y bajan mientras suena la canción. */
@Composable
internal fun Onda(animada: Boolean, color: Color) {
    val reposo = listOf(0.5f, 0.9f, 0.6f)
    // Quieta (sin pedir cuadros) si no suena, en modo ligero o tapada: una lista larga puede traer varias.
    val alturas = if (!animada || quieto()) null else List(3) { i ->
        cicloInfinito(0.35f, 1f, infiniteRepeatable(tween(420 + i * 130), RepeatMode.Reverse), "barra$i")
    }
    // Se leen al dibujar: con cajas de alto cambiante, cada paso volvía a acomodar la fila entera.
    Canvas(Modifier.size(width = 15.dp, height = 16.dp)) {
        for (i in 0 until 3) {
            val alto = size.height * (alturas?.get(i)?.value ?: reposo[i])
            drawRoundRect(color, Offset(i * 6.dp.toPx(), (size.height - alto) / 2f), Size(3.dp.toPx(), alto), CornerRadius(1.5.dp.toPx()))
        }
    }
}

@Composable
private fun SongTile(
    song: Song,
    isCurrent: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    Column(Modifier.toqueSinOnda(onClick, onLongClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .border(1.dp, if (isCurrent) p.textPrimary else p.border, RoundedCornerShape(o.coverRadius + 4.dp))
                .padding(4.dp),
        ) {
            ArtFill(song, initialSize = 28)
            if (selecting) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { Marca(selected) }
            }
        }
        Spacer(Modifier.height(6.dp))
        OnixText(song.title, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        if (song.artist.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            OnixText(song.artist, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Portada pequeña; la inicial del título si el archivo no trae portada. */
@Composable
fun ArtThumb(song: Song, size: Dp, round: Boolean = false) {
    // Se carga al tamaño en que se dibuja (antes todas a 160 dp: ~10 veces más memoria en las filas).
    // Pocos tamaños fijos, para que la misma portada se reuse entre pantallas.
    val lado = when {
        size <= 64.dp -> 64.dp
        size <= 104.dp -> 104.dp
        else -> 160.dp
    }
    Box(Modifier.size(size)) { ArtFill(song, round = round, lado = lado) }
}

@Composable
internal fun ArtFill(song: Song, initialSize: Int = 16, round: Boolean = false, lado: Dp = 160.dp) {
    val o = Onix.current
    val p = o.palette
    val shape = if (round) CircleShape else RoundedCornerShape(o.coverRadius + 2.dp)
    val art = rememberArtwork(song.uri, lado)
    Box(
        Modifier.fillMaxSize().clip(shape).background(p.surface).border(1.dp, p.border, shape),
        contentAlignment = Alignment.Center,
    ) {
        ImagenSuave(art, Modifier.fillMaxSize())
        if (art == null) {
            OnixText(
                dev.moros.onix.data.inicial(song.title),
                size = o.text(initialSize),
                color = p.textSecondary,
                weight = FontWeight.Medium,
            )
        }
    }
}

/**
 * Tarjeta flotante con lo que suena; al tocarla abre el reproductor.
 * Se va llenando de vino oscuro con el avance de la canción.
 */
@Composable
internal fun MiniPlayer(
    state: PlayerState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    /** Al arrastrarlo: solo se mueve la tarjeta; el espacio que ocupa se queda en su lugar. */
    desplazamiento: (androidx.compose.ui.unit.Density.() -> androidx.compose.ui.unit.IntOffset)? = null,
    /**
     * 0 = el mini de siempre; 1 = ya tiene la forma de la píldora flotante (disco + play). Mientras lo alejas va
     * de uno a otro poco a poco: se angosta, se redondea y el título se desvanece (sin brincos al soltarlo).
     */
    encogido: Float = 0f,
) {
    val o = Onix.current
    val p = o.palette
    val song = state.song ?: return
    val e = encogido.coerceIn(0f, 1f)
    fun entre(a: Float, b: Float) = a + (b - a) * e
    val shape = RoundedCornerShape(entre(14f, 32f).dp)
    val anchoPildora = with(androidx.compose.ui.platform.LocalDensity.current) { 112.dp.roundToPx() }

    Box(Modifier.fillMaxWidth().background(p.background).padding(horizontal = o.space(2), vertical = o.space(1))) {
        Box(
            Modifier
                .then(if (desplazamiento != null) Modifier.offset(desplazamiento) else Modifier)
                // Su ancho va del de siempre al de la píldora, centrado donde está.
                .layout { medible, restr ->
                    val w = (restr.maxWidth + (anchoPildora - restr.maxWidth) * e).roundToInt().coerceIn(anchoPildora, restr.maxWidth)
                    val colocable = medible.measure(restr.copy(minWidth = w, maxWidth = w))
                    layout(restr.maxWidth, colocable.height) { colocable.place((restr.maxWidth - w) / 2, 0) }
                }
                .height(64.dp)
                .clip(shape)
                .background(p.surface)
                .border(1.dp, p.borderStrong, shape)
                .clickableSinOnda(onOpen),
        ) {
            // Relleno que avanza (vino, gris o nada, según el ajuste)
            val relleno = when (o.source.mini.relleno) {
                RellenoMini.VINO -> androidx.compose.ui.graphics.lerp(p.surface, p.accent, 0.2f)
                RellenoMini.GRIS -> p.borderStrong.copy(alpha = 0.6f)
                RellenoMini.NINGUNO -> null
            }
            if (relleno != null) RellenoDelMini(relleno, state.durationMs)
            Row(
                Modifier.fillMaxSize().padding(horizontal = entre(12f, 8f).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Medidas que terminan exactamente como las de la píldora (disco 48, separación 8).
                Disco(song, girando = state.isPlaying && o.source.mini.girar, vueltaMs = o.source.mini.vuelta.ms, size = entre(42f, 48f).dp)
                Spacer(Modifier.width(entre(12f, 8f).dp))
                Column(Modifier.weight(1f).graphicsLayer { alpha = (1f - e * 2.5f).coerceIn(0f, 1f) }) {
                    OnixText(song.title, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    if (song.artist.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        OnixText(song.artist, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.width(entre(8f, 0f).dp))
                PlayButton(playing = state.isPlaying, size = 40, onClick = onTogglePlay)
            }
        }
    }
}

/** El relleno que avanza en el mini. El ancho se aplica al dibujar, sin recomponer. */
@Composable
private fun RellenoDelMini(color: androidx.compose.ui.graphics.Color, durationMs: Long) {
    val avance = rememberAvance(durationMs)
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(color, size = size.copy(width = size.width * avance.floatValue))
        },
    )
}

/**
 * Portada redonda que gira como vinilo mientras suena (una vuelta cada 9 s).
 * Al pausar se queda en su ángulo y sigue desde ahí. Sin portada, gira solo un
 * anillo fino y la inicial se queda quieta.
 */
@Composable
internal fun Disco(song: Song, girando: Boolean, vueltaMs: Int, size: Dp) {
    val o = Onix.current
    val p = o.palette
    val angulo = rememberGiro(girando, vueltaMs)
    val art = rememberArtwork(song.uri, 120.dp)
    Box(
        Modifier.size(size).clip(CircleShape).background(p.background).border(1.dp, p.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(
                art,
                null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = angulo.floatValue },
            )
            // Centro del disco
            Box(Modifier.size(6.dp).background(p.background, CircleShape).border(1.dp, p.border, CircleShape))
        } else {
            Canvas(Modifier.fillMaxSize().padding(3.dp).graphicsLayer { rotationZ = angulo.floatValue }) {
                val trazo = 1.dp.toPx()
                drawCircle(p.border, style = Stroke(trazo))
                drawArc(
                    color = p.textSecondary,
                    startAngle = -90f,
                    sweepAngle = 70f,
                    useCenter = false,
                    style = Stroke(trazo, cap = StrokeCap.Round),
                )
            }
            OnixText(
                dev.moros.onix.data.inicial(song.title),
                size = o.text(15),
                color = p.textSecondary,
                weight = FontWeight.Medium,
            )
        }
    }
}

/** Círculo de selección: vacío o con palomita. */
@Composable
internal fun Marca(selected: Boolean) {
    val p = Onix.current.palette
    Box(
        Modifier
            .size(24.dp)
            .background(if (selected) p.textPrimary else p.background.copy(alpha = 0.6f), CircleShape)
            .border(1.5.dp, if (selected) p.textPrimary else p.textSecondary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Filled.Check, null, tint = p.background, modifier = Modifier.size(16.dp))
    }
}

/** Barra superior mientras eliges canciones. */
@Composable
private fun BarraSeleccion(
    cantidad: Int,
    todas: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onDelete: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    Row(
        Modifier.fillMaxWidth().padding(horizontal = o.space(1), vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlSlot(onClick = onClose) { Icon(Icons.Filled.Close, "Salir de selección", tint = p.textPrimary) }
        OnixText(
            if (cantidad == 1) "1 seleccionada" else "$cantidad seleccionadas",
            size = o.text(15),
            color = p.textPrimary,
            weight = FontWeight.SemiBold,
            align = TextAlign.Start,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        Box(Modifier.clickableSinOnda(onSelectAll).padding(horizontal = 12.dp, vertical = 12.dp)) {
            OnixText(if (todas) "Ninguna" else "Todas", size = o.text(14), color = p.textSecondary, weight = FontWeight.Medium)
        }
        ControlSlot(onClick = { if (cantidad > 0) onAddToPlaylist() }) {
            Icon(
                Icons.AutoMirrored.Outlined.PlaylistAdd,
                "Agregar seleccionadas a playlist",
                tint = if (cantidad > 0) p.textPrimary else p.textSecondary.copy(alpha = 0.5f),
            )
        }
        ControlSlot(onClick = { if (cantidad > 0) onDelete() }) {
            Icon(
                Icons.Outlined.DeleteOutline,
                "Eliminar seleccionadas",
                tint = if (cantidad > 0) p.textPrimary else p.textSecondary.copy(alpha = 0.5f),
            )
        }
    }
}

/** Quita acentos y mayúsculas para que "cancion" encuentre "Canción". */
internal fun normalizar(texto: String): String =
    // NFKD: buscar "moros" encuentra también "𝓜𝓸𝓻𝓸𝓼" o "ＭＯＲＯＳ".
    java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFKD)
        .replace(MARCAS_DIACRITICAS, "")
        .lowercase()

/** Acentos sueltos que deja NFKD (compilada una sola vez). */
internal val MARCAS_DIACRITICAS = Regex("\\p{Mn}+")

@Composable
private fun BarraBusqueda(consulta: String, onChange: (String) -> Unit, onClose: () -> Unit, onBuscada: () -> Unit, onReconocer: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val foco = remember { FocusRequester() }
    val manejador = androidx.compose.ui.platform.LocalFocusManager.current
    val teclado = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { foco.requestFocus() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = o.space(1), vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlSlot(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cerrar búsqueda", tint = p.textPrimary) }
        Box(Modifier.weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
            if (consulta.isEmpty()) {
                OnixText("Buscar en tu música", size = o.text(16), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
            BasicTextField(
                value = consulta,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = o.bodyFont, fontSize = o.text(16), color = p.textPrimary),
                cursorBrush = SolidColor(p.textPrimary),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onBuscada(); teclado?.hide() }),
                modifier = Modifier.fillMaxWidth().focusRequester(foco),
            )
        }
        if (consulta.isNotEmpty()) {
            // La X solo sale cuando hay texto: borra todo y quita el teclado.
            ControlSlot(onClick = { onChange(""); manejador.clearFocus(); teclado?.hide() }) { Icon(Icons.Filled.Close, "Borrar", tint = p.textSecondary) }
        } else {
            // Dictar con la voz (el reconocimiento del propio celular).
            val context = androidx.compose.ui.platform.LocalContext.current
            val dictar = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
                r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onChange)
            }
            ControlSlot(onClick = {
                val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                runCatching { dictar.launch(intent) }.onFailure {
                    android.widget.Toast.makeText(context, "Este celular no tiene dictado por voz", android.widget.Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.Outlined.Mic, "Buscar con la voz", tint = p.textSecondary) }
            ControlSlot(onClick = onReconocer) { Icon(Icons.Outlined.GraphicEq, "¿Qué canción suena?", tint = p.textSecondary) }
        }
    }
}

/** Al final de la búsqueda en tu música: buscar lo mismo en internet. */
@Composable
internal fun BuscarEnInternet(consulta: String, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(
        Modifier.fillMaxWidth().clickableSinOnda(onClick).padding(horizontal = 8.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).border(1.dp, p.border, RoundedCornerShape(o.coverRadius)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Search, null, tint = p.textPrimary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(o.space(2)))
        Column(Modifier.weight(1f)) {
            OnixText("Buscar «$consulta» en internet", size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            OnixText("En internet, para escucharla o bajarla", size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
    }
}
