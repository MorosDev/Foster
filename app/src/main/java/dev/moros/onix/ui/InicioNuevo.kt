package dev.moros.onix.ui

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.ArtistaRecomendado
import dev.moros.onix.data.ArtistasSeguidos
import dev.moros.onix.data.Descubrimiento
import dev.moros.onix.data.Ediciones
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Estrenos
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.Recomendaciones
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.conInternet
import dev.moros.onix.data.descubrimientosDiarios
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.haceUnAnio
import dev.moros.onix.data.masEscuchadas
import dev.moros.onix.data.olvidadas
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.data.topArtistas
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Lo tuyo del Inicio nuevo, armado en segundo plano con lo escuchado al entrar. */
private class TuyoNuevo(
    val top: List<Song> = emptyList(),
    val semana: Semana? = null,
    val haceUnAnio: List<Song> = emptyList(),
    val olvidadas: List<Pair<Song, Long>> = emptyList(),
    val franja: List<Song> = emptyList(),
    val nuevo: List<Pair<Song, Int>> = emptyList(),
    val epocas: List<Epoca> = emptyList(),
    val mes: TuMes? = null,
    /** Para los accesos rápidos: tus artistas y álbumes con sus canciones, y la última vez que sonó cada canción. */
    val artistas: List<Pair<String, List<Song>>> = emptyList(),
    val albumes: List<Pair<String, List<Song>>> = emptyList(),
    val ultima: Map<Long, Long> = emptyMap(),
)

/**
 * "Tu semana en Foster": horas, canciones (las que sonaron de verdad) y nuevas (oídas por primera vez) en 7 días, las
 * barritas por día y el artista que más sonó con su tiempo.
 */
private class Semana(
    val horas: Float, val canciones: Int, val nuevas: Int, val artista: String?, val artistaMs: Long, val artistaCancion: Song?,
    val dias: List<Pair<String, Long>> = emptyList(),
)

private const val DIA_MS = 24 * 60 * 60 * 1000L

private fun semanaDe(r: List<Escucha>, porId: Map<Long, Song>, ahora: Long = System.currentTimeMillis()): Semana? {
    val recientes = r.filter { ahora - it.inicio < 7 * DIA_MS }
    if (recientes.isEmpty()) return null
    val ms = recientes.sumOf { it.escuchadoMs }
    val delArtista = recientes.filter { it.artista.isNotBlank() }.groupBy { artistaPrincipal(it.artista) }
        .maxByOrNull { (_, l) -> l.sumOf { it.escuchadoMs } }
    val antes = r.filter { ahora - it.inicio >= 7 * DIA_MS }.map { it.id }.toHashSet()
    val canciones = recientes.count { it.completa || it.escuchadoMs >= 30_000 }
    val nuevas = recientes.map { it.id }.distinct().count { it !in antes }
    // Los 7 días (el último es hoy) con su inicial y lo escuchado, para las barritas.
    val porDia = recientes.groupBy { diaDe(it.inicio) }.mapValues { (_, l) -> l.sumOf { it.escuchadoMs } }
    val iniciales = arrayOf("D", "L", "M", "M", "J", "V", "S")
    val siete = (6 downTo 0).map { atras ->
        val c = Calendar.getInstance().apply { timeInMillis = ahora - atras * DIA_MS }
        iniciales[c.get(Calendar.DAY_OF_WEEK) - 1] to (porDia[diaDe(c.timeInMillis)] ?: 0L)
    }
    return Semana(
        ms / 3_600_000f, canciones, nuevas, delArtista?.key, delArtista?.value?.sumOf { it.escuchadoMs } ?: 0L,
        delArtista?.value?.groupingBy { it.id }?.eachCount()?.maxByOrNull { it.value }?.key?.let { porId[it] }, siete,
    )
}

private fun diaDe(ms: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    return c.get(Calendar.YEAR) * 400L + c.get(Calendar.DAY_OF_YEAR)
}

/**
 * El Inicio: arriba la firma y "Para ti, hoy" (las 10 de hoy en cartas, con la tira de las 10 abajo); luego el
 * Grimorio, tus mixes, volver a escuchar (rejilla de 3 filas), tu semana, estrenos de tus artistas, hace un año,
 * olvidadas y artistas que sigues. Como el de antes, no se mueve mientras lo ves: lo nuevo se ve al volver a entrar
 * o al deslizar para refrescar.
 */
@Composable
internal fun InicioOnix(
    biblioteca: List<Song>,
    porId: Map<Long, Song>,
    favoritos: Set<Long>,
    playlists: List<Playlist>,
    perfil: Perfil,
    player: PlayerState,
    onPlay: (List<Song>, Int) -> Unit,
    onOpenMix: (Mix) -> Unit,
    onSongMenu: (Song) -> Unit,
    onOpenArtista: (ArtistaRecomendado) -> Unit,
    onOpenLista: (dev.moros.onix.data.ListaYt) -> Unit,
    /** Un estreno: si es un sencillo de una canción, suena; si no, se abre. */
    onAbrirEstreno: (dev.moros.onix.data.ListaYt) -> Unit,
    onRecomendacionMenu: (dev.moros.onix.data.Recomendacion) -> Unit,
    onIrAExplorar: () -> Unit,
    onAbrirGrimorio: (() -> Unit)?,
    onOpenPerfil: () -> Unit,
    /** Abre una playlist tuya (desde los accesos rápidos). */
    onOpenPlaylist: (String) -> Unit = {},
    cargando: Boolean = false,
    /** Abre Favoritas o Descargas en su pantalla de la Biblioteca. */
    onAbrirBiblioteca: (Filtro) -> Unit = {},
    /** La página del artista (la de internet o, sin conexión, la tuya), como desde la Biblioteca. */
    onAbrirArtista: (String) -> Unit = {},
) {
    val o = Onix.current
    val e = Onix.inicio
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val enLinea = dev.moros.onix.data.rememberHayInternet()
    val soloLocal = Conexion.soloLocal

    var registro by remember { mutableStateOf(PlayLog.enMemoria) }
    LaunchedEffect(Unit) { if (registro == null) registro = PlayLog(context).all() }
    val tuyo = rememberEnFondo("inicio-nuevo", listOf(registro, porId, biblioteca), TuyoNuevo()) {
        val r = registro.orEmpty()
        val todas = conInternet(r, porId)
        val ultima = r.groupBy { it.id }.mapValues { (_, l) -> l.maxOf { it.inicio } }
        val veces = r.groupingBy { it.id }.eachCount()
        val artistas = topArtistas(r, biblioteca, 8).map { n ->
            n to todas.values.filter { artistaPrincipal(it.artist) == n }.sortedByDescending { veces[it.id] ?: 0 }
        }.filter { it.second.isNotEmpty() }
        // Álbumes con 2 o más canciones tuyas, el más reciente primero (un sencillo bajado trae su propio "álbum" de 1).
        val albumes = biblioteca.filter { it.album.isNotBlank() && !it.album.equals("Download", true) }.groupBy { it.album }
            .filterValues { it.size >= 2 }.entries.sortedByDescending { (_, l) -> l.maxOf { ultima[it.id] ?: 0L } }
            .take(8).map { (n, l) -> n to l.sortedByDescending { veces[it.id] ?: 0 } }
        TuyoNuevo(
            top = masEscuchadas(r, todas),
            semana = semanaDe(r, todas),
            haceUnAnio = haceUnAnio(r, porId),
            olvidadas = olvidadas(r, biblioteca).map { s -> s to (ultima[s.id] ?: (s.dateAdded * 1000)) },
            franja = deLaFranja(r, todas, Franja.ahora()),
            nuevo = nuevoQueTeGusto(r, todas),
            epocas = epocasDe(r, todas),
            mes = tuMesDe(r, todas),
            artistas = artistas,
            albumes = albumes,
            ultima = ultima,
        )
    }
    val top = if (soloLocal) tuyo.top.filterNot { it.esRemota } else tuyo.top

    // La edición del día (mixes), como el Inicio de antes.
    val baseEntrada = remember { Ediciones.baseAhora() }
    var edicion by remember { mutableStateOf(Ediciones.actual) }
    val viva = Ediciones.actual
    LaunchedEffect(viva) {
        val ed = edicion
        if (viva != null && (ed == null || (ed.base != baseEntrada && viva.base == baseEntrada))) edicion = viva
    }
    var esperaVencida by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(5_000); esperaVencida = true }
    val listo = !cargando && (edicion?.base == baseEntrada || esperaVencida)
    val remotasEd = remember(edicion) { edicion?.let { Ediciones.remotasDe(it) }.orEmpty() }
    val mixes = remember(edicion, porId, remotasEd, soloLocal) {
        edicion?.let { Ediciones.mixesDe(it, porId, remotasEd) }.orEmpty().let { todos ->
            if (soloLocal) todos.filter { m -> m.canciones.any { !it.esRemota } } else todos
        }
    }

    // "Para ti, hoy": las 10 de hoy (los descubrimientos diarios).
    val filas = rememberAlEntrar(Recomendaciones.enMemoria) { it != null }
    val hoy = rememberEnFondo<List<Descubrimiento>>("inicio-hoy", listOf(filas), emptyList()) {
        descubrimientosDiarios(filas.orEmpty(), 10).filter { it.rec.ytId != null }
    }.takeUnless { soloLocal }.orEmpty()
    // "¿Le atina?": las 10 de hoy cuentan como recomendadas (lo que hagas con ellas los próximos días dice si le atinó).
    LaunchedEffect(hoy) { dev.moros.onix.data.Aciertos.anotar(context, dev.moros.onix.data.Aciertos.INICIO, hoy.map { it.rec.titulo to it.rec.artista }, deRadio = true) }

    // Estrenos de tus artistas (una vez al día, de fondo).
    LaunchedEffect(Unit) {
        val artistas = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { topArtistas(PlayLog.enMemoria.orEmpty(), biblioteca, 6) }
        if (artistas.isNotEmpty()) Estrenos.pedir(context, artistas)
    }
    val estrenos = rememberAlEntrar(Estrenos.enMemoria) { it != null }.orEmpty().takeUnless { soloLocal }.orEmpty()
    LaunchedEffect(Unit) { if (ArtistasSeguidos.lista.isEmpty()) ArtistasSeguidos.cargar(context) }
    val seguidos = ArtistasSeguidos.lista

    // Accesos rápidos: Favoritas (con la portada de la última favorita), Descargas (la última bajada) y lo tuyo.
    LaunchedEffect(Unit) { dev.moros.onix.data.RecientesBib.cargar(context); FijadasPl.cargar(context) }
    val accesos = remember(tuyo, mixes, playlists, favoritos, porId, dev.moros.onix.data.RecientesBib.ultimaFavorita, dev.moros.onix.data.DescargasOnix.ids, FijadasPl.ids) {
        val favs = biblioteca.filter { it.id in favoritos }
        val pls = playlists.filter { it.canciones.isNotEmpty() || it.carpeta != null }
            .map { pl -> pl to (pl.canciones.mapNotNull { porId[it] } + if (pl.carpeta != null) biblioteca.filter { it.carpeta == pl.carpeta } else emptyList()).distinctBy { it.id } }
            .filter { it.second.isNotEmpty() }
            .sortedWith(compareByDescending<Pair<Playlist, List<Song>>> { it.first.id in FijadasPl.ids }.thenByDescending { (_, l) -> l.maxOf { tuyo.ultima[it.id] ?: 0L } })
        armarAccesos(
            favoritas = favs,
            ultimaFavorita = dev.moros.onix.data.RecientesBib.ultimaFavorita?.let { porId[it] }?.takeIf { it.id in favoritos },
            descargas = dev.moros.onix.data.DescargasOnix.ids.mapNotNull { porId[it] },
            mixes = mixes, playlists = pls, artistas = tuyo.artistas, albumes = tuyo.albumes,
            canciones = top.filterNot { it.esRemota },
        )
    }
    val abrirAcceso: (Acceso) -> Unit = { a ->
        when (a) {
            // Cada acceso abre su página de verdad (antes Favoritas, Descargas y artistas se armaban como un mix).
            is Acceso.Favoritas -> onAbrirBiblioteca(Filtro.FAVORITAS)
            is Acceso.Descargas -> onAbrirBiblioteca(Filtro.DESCARGADAS)
            is Acceso.DePlaylist -> onOpenPlaylist(a.playlist.id)
            is Acceso.DeMix -> onOpenMix(a.mix)
            is Acceso.DeArtista -> onAbrirArtista(a.nombre)
            // Aún no hay página de álbum: suena, igual que al tocarlo en la Biblioteca.
            is Acceso.DeAlbum -> onPlay(a.canciones, 0)
            is Acceso.DeCancion -> onPlay(listOf(a.cancion), 0)
        }
    }

    // "Porque escuchas X": la primera fila de recomendaciones que sale de un artista tuyo (no "Más de X").
    val porque = remember(filas) {
        filas.orEmpty().firstOrNull { f -> !f.delMismo && f.artistaSemilla != null && f.canciones.count { it.ytId != null } >= 4 }
            ?.let { f -> f.artistaSemilla!! to f.canciones.filter { it.ytId != null }.take(10).map { Remotas.registrar(it) } }
    }.takeUnless { soloLocal }

    var refrescando by remember { mutableStateOf(false) }
    val lista = rememberLazyListState()
    SubirAlTocarPestana { lista.animateScrollToItem(0) }
    val espacioAbajo = LocalEspacioMini.current

    // Grano muy fino encima de todo el Inicio (como el Grimorio, mucho más tenue). No toma toques.
    val grano = remember { dev.moros.onix.grimorio.granoDePapel() }
    val pincelGrano = remember(grano) {
        androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(grano, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
    }
    val alfaGrano = if (e.oscuro) 0.06f else 0.035f
    // Secciones ya vistas: la primera vez que llegan a la pantalla entran subiendo; después ya no.
    val vistas = remember { HashSet<String>() }
    Box(Modifier.fillMaxSize().background(e.fondo).drawWithContent { drawContent(); drawRect(pincelGrano, alpha = alfaGrano) }) {
        DeslizarParaRefrescar(
            refrescando = refrescando,
            onRefrescar = {
                refrescando = true
                alcance.launch {
                    registro = PlayLog(context).all()
                    edicion = Ediciones.asegurar(
                        context,
                        dev.moros.onix.data.InsumosEdicion(
                            registro = registro.orEmpty(), biblioteca = biblioteca, porId = porId, favoritos = favoritos, playlists = playlists,
                            filas = Recomendaciones.enMemoria, comunidad = dev.moros.onix.data.ListasYt.estado["comunidad"],
                            comunidadCargando = dev.moros.onix.data.ListasYt.cargando("comunidad"), enLinea = enLinea,
                        ),
                        refrescar = true,
                    )
                    refrescando = false
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(bottom = 16.dp + espacioAbajo)) {
                // 1 · Para ti, hoy (cartas enmarcadas). Sin las de hoy (sin internet, o aún no llegan): solo la firma.
                if (hoy.isNotEmpty()) item(key = "hoy") {
                    ParaTiHoy(hoy, player, perfil, onPlay, onRecomendacionMenu, onOpenPerfil, onAbrirGrimorio)
                } else item(key = "firma") {
                    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                        FirmaInicio(perfil, onOpenPerfil)
                        AvisoConexion()
                        if (!soloLocal && enLinea && filas == null) {
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(280.dp).clip(RoundedCornerShape(24.dp)).background(e.tarjeta))
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }

                // El Grimorio de hoy: con las cartas de hoy va como su PRIMERA carta; sin ellas, su tarjeta.
                if (hoy.isEmpty()) onAbrirGrimorio?.let { abrir ->
                    item(key = "grimorio") {
                        Column {
                            Spacer(Modifier.height(24.dp))
                            dev.moros.onix.grimorio.TarjetaGrimorio(abrir, Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }

                // Accesos rápidos: píldoras en páginas que se deslizan.
                if (accesos.size >= 4) itemSuave(key = "accesos") {
                    TituloInicio("Accesos rápidos")
                    AccesosRapidos(accesos, abrirAcceso)
                }

                // Rolo, el DJ (beta).
                if (listo) itemSuave(key = "rolo") {
                    TituloInicio("Rolo, tu DJ")
                    CartaRoloNueva(tuyo.artistas.take(3).map { (n, l) -> n to l.firstOrNull() }, Modifier.padding(horizontal = 16.dp))
                }

                // Tus mixes, en carta.
                if (listo && mixes.isNotEmpty()) itemSuave(key = "mixes") { EntraAlVer("mixes", vistas) {
                    TituloInicio("Tus mixes", "Los arma Foster con lo que escuchas")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(mixes, key = { it.id }) { m -> TarjetaMixCarta(m, onClick = { onOpenMix(m) }) }
                    }
                } }

                // Para esta mañana / tarde / noche: lo que sueles poner a esta hora.
                if (tuyo.franja.size >= 3) itemSuave(key = "franja") { EntraAlVer("franja", vistas) {
                    TituloInicio(Franja.ahora().titulo, "Lo que sueles poner a esta hora")
                    tuyo.franja.forEachIndexed { i, s ->
                        FilaInicio(s, s.artist, sonando = player.song?.id == s.id, onClick = { onPlay(tuyo.franja, i) }, onMantener = { onSongMenu(s) })
                    }
                } }

                // Volver a escuchar: rejilla de 3 filas que se desliza.
                if (top.size >= 3) itemSuave(key = "volver") { EntraAlVer("volver", vistas) {
                    TituloInicio("Volver a escuchar", accion = "Ver todo") {
                        onOpenMix(Mix("volver", "Volver a escuchar", "Lo que más pones en Foster", top))
                    }
                    VolverAEscuchar(top.take(18), player, onPlay, onSongMenu)
                } }

                // Porque escuchas X.
                porque?.let { (artista, canciones) ->
                    itemSuave(key = "porque") { EntraAlVer("porque", vistas) {
                        CabezaPorqueEscuchas(artista, tuyo.artistas.firstOrNull { it.first == artista }?.second?.firstOrNull())
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(canciones, key = { _, s -> "pq-" + s.id }) { i, s -> TarjetaCancion(s, onClick = { onPlay(canciones, i) }, onMantener = { onSongMenu(s) }) }
                        }
                    } }
                }

                // Tu semana en Foster.
                tuyo.semana?.let { s ->
                    itemSuave(key = "semana") { EntraAlVer("semana", vistas) {
                        TituloInicio("Tu semana en Foster", "Los últimos 7 días")
                        TuSemana(s)
                    } }
                }

                // Lo nuevo que te gustó.
                if (tuyo.nuevo.size >= 2) itemSuave(key = "nuevo") { EntraAlVer("nuevo", vistas) {
                    TituloInicio("Lo nuevo que te gustó", "Lo descubriste hace poco y lo repites")
                    val canciones = tuyo.nuevo.map { it.first }
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(tuyo.nuevo, key = { _, n -> "nv-" + n.first.id }) { i, (s, v) ->
                            TarjetaCancion(s, "$v veces", onClick = { onPlay(canciones, i) }, onMantener = { onSongMenu(s) })
                        }
                    }
                } }

                // Estrenos de tus artistas.
                if (estrenos.isNotEmpty()) itemSuave(key = "estrenos") { EntraAlVer("estrenos", vistas) {
                    TituloInicio("Estrenos de tus artistas")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(estrenos, key = { "es-" + (it.lista.album ?: it.lista.id) }) { es -> TarjetaEstreno(es) { onAbrirEstreno(es.lista) } }
                    }
                } }

                // Tus épocas.
                if (tuyo.epocas.isNotEmpty()) itemSuave(key = "epocas") { EntraAlVer("epocas", vistas) {
                    TituloInicio("Tus épocas", "Lo que más sonaba en cada temporada")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(tuyo.epocas, key = { "ep-" + it.nombre }) { ep -> TarjetaEpoca(ep) { onPlay(ep.canciones, 0) } }
                    }
                } }

                // Hace un año.
                if (tuyo.haceUnAnio.isNotEmpty()) itemSuave(key = "anio") { EntraAlVer("anio", vistas) {
                    TituloInicio("Hace un año")
                    HaceUnAnioFoto(tuyo.haceUnAnio) { onPlay(tuyo.haceUnAnio, 0) }
                } }

                // Tu mes.
                tuyo.mes?.let { m ->
                    itemSuave(key = "mes") { EntraAlVer("mes", vistas) {
                        TituloInicio("Tu ${m.nombre}", "Va del 1 al ${m.dia}")
                        val canciones = m.top.mapNotNull { (n, _) -> tuyo.artistas.firstOrNull { it.first == n }?.second?.take(5) }.flatten()
                        TarjetaTuMes(m) { if (canciones.isNotEmpty()) onPlay(canciones, 0) }
                    } }
                }

                // Hace mucho no suenan (las olvidadas).
                if (tuyo.olvidadas.size >= 3) itemSuave(key = "olvidadas") { EntraAlVer("olvidadas", vistas) {
                    val canciones = tuyo.olvidadas.map { it.first }
                    TituloInicio("Hace mucho no suenan", "Canciones tuyas que dejaste de poner", "Ver todo") {
                        onOpenMix(Mix("olvidadas", "Hace mucho no suenan", "Canciones tuyas que no pones hace mucho", canciones))
                    }
                    tuyo.olvidadas.take(4).forEachIndexed { i, (s, cuando) ->
                        FilaOlvidada(s, haceCuanto(cuando), sonando = player.song?.id == s.id, onClick = { onPlay(canciones, i) }, onMantener = { onSongMenu(s) })
                    }
                } }

                // Artistas que sigues.
                if (seguidos.isNotEmpty()) itemSuave(key = "seguidos") { EntraAlVer("seguidos", vistas) {
                    TituloInicio("Artistas que sigues")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(seguidos, key = { "s-" + it.nombre }) { a ->
                            val ar = ArtistaRecomendado(a.nombre, a.canal, emptyList())
                            CirculoArtista(ar) { onOpenArtista(ar) }
                        }
                    }
                } }

                if (listo && biblioteca.isNotEmpty()) item(key = "fin") {
                    OnixText("Eso es todo por hoy.", size = o.text(13), color = e.tenue, modifier = Modifier.fillMaxWidth().padding(top = 48.dp))
                }

                if (listo && biblioteca.isEmpty() && !cargando) itemSuave(key = "sin-musica") {
                    Spacer(Modifier.height(24.dp))
                    TarjetaGuia(
                        titulo = "Aún no tienes música",
                        texto = "Busca canciones en Explorar: escúchalas sin descargar o bájalas a tu celular. Lo que bajes aparece aquí.",
                        boton = "Ir a Explorar",
                        onClick = onIrAExplorar,
                    )
                }
            }
        }
    }
}

/**
 * Arriba de Inicio, sobre el carbón: la firma de Foster centrada, la fecha
 * debajo y el perfil a la derecha. Sin ⋮: los ajustes viven en el perfil.
 */
@Composable
private fun FirmaInicio(perfil: Perfil, onOpenPerfil: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val fecha = remember {
        SimpleDateFormat("EEEE, d 'de' MMMM", Locale("es", "MX")).format(Date()).replaceFirstChar { it.uppercase() }
    }
    Box(Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 8.dp)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            // El logo: 48 de alto; el ancho sale de su propia proporción.
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(dev.moros.onix.R.drawable.firma_foster),
                contentDescription = "Foster",
                colorFilter = if (e.oscuro) null else androidx.compose.ui.graphics.ColorFilter.tint(e.texto),
                // El arranque sube su logo justo aquí: se le dice dónde quedó (y que ya no está al salir).
                modifier = Modifier.height(48.dp).onGloballyPositioned {
                    Arranque.destino = it.boundsInWindow()
                    Arranque.colorDestino = if (e.oscuro) null else e.texto
                }
                    .graphicsLayer { alpha = if (Arranque.enCurso) 0f else 1f },
            )
            DisposableEffect(Unit) { onDispose { Arranque.destino = null } }
            Spacer(Modifier.height(4.dp))
            OnixText(fecha, size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold, numerosFijos = false)
        }
        FotoConMenu(perfil, 36.dp, Modifier.align(Alignment.CenterEnd))
    }
}

/**
 * Una sección del Inicio que entra subiendo y apareciendo la PRIMERA vez que llega a la pantalla (así, al bajar, van
 * entrando escalonadas). Lo que ya se vio no vuelve a animarse.
 */
@Composable
private fun EntraAlVer(clave: String, vistas: HashSet<String>, contenido: @Composable () -> Unit) {
    val yaVista = remember { clave in vistas }
    val avance = remember { androidx.compose.animation.core.Animatable(if (yaVista) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!yaVista) {
            vistas += clave
            avance.animateTo(1f, androidx.compose.animation.core.tween(560, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)))
        }
    }
    Column(Modifier.graphicsLayer { alpha = avance.value; translationY = (1f - avance.value) * 24.dp.toPx() }) { contenido() }
}

/**
 * Las 10 de hoy en cartas enmarcadas (sin llegar hasta arriba): arriba la firma sobre el carbón; cada carta con su razón, título en letra antigua, artista y play, y la
 * siguiente asomándose. Detrás, una luz muy suave del color de la carta que tienes enfrente. Abajo, la tira de las 10.
 */
@Composable
private fun ParaTiHoy(
    hoy: List<Descubrimiento>,
    player: PlayerState,
    perfil: Perfil,
    onPlay: (List<Song>, Int) -> Unit,
    onMenu: (dev.moros.onix.data.Recomendacion) -> Unit,
    onOpenPerfil: () -> Unit,
    /** Con Grimorio, su carta va PRIMERO y en la tira es un lacre. */
    onAbrirGrimorio: (() -> Unit)? = null,
) {
    val o = Onix.current
    val e = Onix.inicio
    val pantalla = LocalConfiguration.current.screenWidthDp
    val ancho = (pantalla - 96).coerceIn(232, 312).dp
    val alto = ancho * 1.06f
    val forma = RoundedCornerShape(24.dp)
    // Página 0 = el Grimorio (si hay); las de hoy van después. `p` = página del pager, `i` = índice en `hoy`.
    val extra = if (onAbrirGrimorio != null) 1 else 0
    val estado = rememberPagerState(pageCount = { hoy.size + extra })
    val alcance = rememberCoroutineScope()
    val canciones = remember(hoy) { hoy.map { Remotas.registrar(it.rec) } }

    // La luz de ambiente: el color de cada portada (se calcula al llegar su imagen), muy bajo de saturación.
    val colores = remember(hoy, extra) { androidx.compose.runtime.mutableStateMapOf<Int, Color>().also { if (extra == 1) it[0] = dev.moros.onix.grimorio.ColoresGrimorio.vino } }
    // Qué tan clara es la parte de abajo de cada portada (donde va el texto): con portadas claras el velo se oscurece.
    val claridades = remember(hoy, extra) { androidx.compose.runtime.mutableStateMapOf<Int, Float>() }
    val base = colores[estado.currentPage] ?: colores.values.firstOrNull()
    val luz by androidx.compose.animation.animateColorAsState(
        base?.let { luzDe(it, e.oscuro) } ?: Color.Transparent,
        androidx.compose.animation.core.tween(800), label = "luz",
    )

    Column(
        Modifier.drawBehind {
            // Resplandor bajo las cartas (no pinta la pantalla): centrado en la carta, se apaga hacia afuera y hacia abajo.
            val centro = androidx.compose.ui.geometry.Offset(size.width / 2f, 80.dp.toPx() + alto.toPx() * 0.55f)
            drawRect(Brush.radialGradient(listOf(luz, luz.copy(alpha = 0f)), center = centro, radius = size.width * 0.95f))
        },
    ) {
        Box(Modifier.windowInsetsPadding(WindowInsets.statusBars)) { FirmaInicio(perfil, onOpenPerfil) }
        AvisoConexion()
        HorizontalPager(
            estado,
            Modifier.fillMaxWidth().height(alto),
            contentPadding = PaddingValues(start = 16.dp, end = (pantalla.dp - 16.dp - ancho)),
            pageSpacing = 12.dp,
            key = { if (it < extra) "grimorio" else hoy[it - extra].rec.clave },
        ) { p ->
            if (p < extra) {
                Box(
                    Modifier.fillMaxSize().clip(forma).border(1.dp, dev.moros.onix.grimorio.ColoresGrimorio.vinoBorde, forma)
                        .tocableHundido({ onAbrirGrimorio?.invoke() }, 0.98f),
                ) { dev.moros.onix.grimorio.CartaGrimorioInicio(Modifier.fillMaxSize()) }
            } else {
            val i = p - extra
            val d = hoy[i]
            val portada = rememberImagenRemota(d.rec.portada, grande = true)
            LaunchedEffect(portada) {
                if (portada != null && p !in colores) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { colorDominante(portada) }?.let { colores[p] = it }
                }
                if (portada != null && p !in claridades) {
                    claridades[p] = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { claridadAbajo(portada) }
                }
            }
            val esta = player.song?.id == canciones[i].id
            // Como las tarjetas de antes de Explorar: al quedar enfrente, la foto se acerca despacio desde 1.14 y el
            // texto llega desvanecido un instante después. Al salir se prepara para la próxima vez.
            val acercamiento = remember { androidx.compose.animation.core.Animatable(1.14f) }
            val textoAlfa = remember { androidx.compose.animation.core.Animatable(0f) }
            val enfrente = estado.settledPage == p
            LaunchedEffect(enfrente, portada != null) {
                if (!enfrente) {
                    if (estado.currentPage != p) { acercamiento.snapTo(1.14f); textoAlfa.snapTo(0f) }
                    return@LaunchedEffect
                }
                if (portada == null) return@LaunchedEffect
                launch { acercamiento.animateTo(1f, androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
                launch { kotlinx.coroutines.delay(300); textoAlfa.animateTo(1f, androidx.compose.animation.core.tween(700)) }
            }
            Box(
                Modifier.fillMaxSize().clip(forma).background(e.tarjeta).border(1.dp, Color.White.copy(alpha = 0.08f), forma)
                    .toqueSinOnda({ onPlay(canciones, i) }, { onMenu(d.rec) }),
            ) {
                // La foto va un poco más lenta que el dedo (paralaje) y se acerca al llegar; todo dentro del marco.
                ImagenSuave(portada, Modifier.fillMaxSize().graphicsLayer {
                    val desfase = (estado.currentPage - p) + estado.currentPageOffsetFraction
                    translationX = desfase * size.width * 0.25f
                    scaleX = acercamiento.value
                    scaleY = acercamiento.value
                })
                // Velo abajo para que se lea el texto (siempre oscuro: el texto va encima de la foto). Con portadas
                // claras ("Para ti, hoy" no se leía) empieza más arriba y es más oscuro.
                val clara = (((claridades[p] ?: 0f) - 0.35f) / 0.35f).coerceIn(0f, 1f)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    (0.45f - 0.15f * clara) to Color.Transparent,
                    0.72f to Color.Black.copy(alpha = 0.38f + 0.30f * clara),
                    1f to Color.Black.copy(alpha = 0.78f + 0.14f * clara),
                )))
                val sombra = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.35f + 0.35f * clara), androidx.compose.ui.geometry.Offset(0f, 1f), 8f)
                val tenue = e.sobreFotoTenue.copy(alpha = e.sobreFotoTenue.alpha + (1f - e.sobreFotoTenue.alpha) * clara * 0.6f)
                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp).graphicsLayer { alpha = textoAlfa.value },
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(Modifier.weight(1f)) {
                        OnixText("Para ti, hoy · ${d.razon}".uppercase(), size = 11.sp, color = tenue, weight = FontWeight.Bold, letterSpacing = 1.6.sp,
                            align = TextAlign.Start, numerosFijos = false, sombra = sombra, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        OnixText(d.rec.titulo, size = 22.sp, color = e.sobreFoto, weight = FontWeight.Bold, letterSpacing = (-0.6).sp,
                            align = TextAlign.Start, maxLines = 2, numerosFijos = false, sombra = sombra, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        OnixText(d.rec.artista, size = 15.sp, color = tenue, weight = FontWeight.Medium, align = TextAlign.Start,
                            numerosFijos = false, sombra = sombra, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(48.dp).clip(CircleShape).background(e.sobreFoto).tocableHundido({ onPlay(canciones, i) }, 0.9f), contentAlignment = Alignment.Center) {
                        Icon(if (esta && player.isPlaying) IconosRepro.pausa else IconosRepro.play, if (esta && player.isPlaying) "Pausar" else "Escuchar",
                            tint = Color(0xFF151417), modifier = Modifier.size(24.dp))
                    }
                }
            }
            }
        }
        // La tira de las 10: dónde vas, y tocar una lleva a ella.
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (extra == 1) {
                val elegida = estado.currentPage == 0
                Box(
                    Modifier.weight(1f).aspectRatio(1f).graphicsLayer { alpha = if (elegida) 1f else 0.55f }
                        .clip(RoundedCornerShape(6.dp))
                        .then(if (elegida) Modifier.border(2.dp, e.texto, RoundedCornerShape(6.dp)) else Modifier)
                        .clickableSinOnda { alcance.launch { estado.animateScrollToPage(0) } },
                ) { dev.moros.onix.grimorio.MiniaturaGrimorio(Modifier.fillMaxSize()) }
            }
            hoy.forEachIndexed { i, d ->
                val elegida = estado.currentPage == i + extra
                val mini = rememberImagenRemota(d.rec.portada)
                Box(
                    Modifier.weight(1f).aspectRatio(1f).graphicsLayer { alpha = if (elegida) 1f else 0.45f }
                        .clip(RoundedCornerShape(6.dp)).background(e.tarjeta)
                        .then(if (elegida) Modifier.border(2.dp, e.texto, RoundedCornerShape(6.dp)) else Modifier)
                        .clickableSinOnda { alcance.launch { estado.animateScrollToPage(i + extra) } },
                ) { ImagenSuave(mini, Modifier.fillMaxSize()) }
            }
        }
    }
}

/** Qué tan clara es la franja de abajo de una portada (el 45 % de abajo, donde va el texto): 0 = negra, 1 = blanca. */
private fun claridadAbajo(img: androidx.compose.ui.graphics.ImageBitmap): Float = runCatching {
    val original = img.asAndroidBitmap()
    val suave = if (original.config == android.graphics.Bitmap.Config.HARDWARE) original.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else original
    val chico = android.graphics.Bitmap.createScaledBitmap(suave, 16, 16, true)
    val px = IntArray(16 * 7)
    chico.getPixels(px, 0, 16, 0, 9, 16, 7)
    px.map { c ->
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
    }.average().toFloat()
}.getOrDefault(0f)

/** La luz de ambiente a partir del color de una portada: su tono, poca saturación; tenue en oscuro, aún más en claro. */
internal fun luzDe(c: Color, oscuro: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), hsv)
    return if (oscuro) Color.hsl(hsv[0], 0.3f, 0.3f, alpha = 0.28f) else Color.hsl(hsv[0], 0.35f, 0.72f, alpha = 0.22f)
}

/** Volver a escuchar: 3 filas que se deslizan a los lados; cada columna mide casi el ancho (se asoma la siguiente). */
@Composable
private fun VolverAEscuchar(canciones: List<Song>, player: PlayerState, onPlay: (List<Song>, Int) -> Unit, onMenu: (Song) -> Unit) {
    val ancho = (LocalConfiguration.current.screenWidthDp - 64).dp
    LazyHorizontalGrid(
        rows = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().height(64.dp * 3),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(canciones, key = { _, s -> "v-" + s.id }) { i, s ->
            Box(Modifier.width(ancho)) {
                FilaInicio(s, s.artist, sonando = player.song?.id == s.id, conMargen = false, onClick = { onPlay(canciones, i) }, onMantener = { onMenu(s) })
            }
        }
    }
}

/** Una canción en fila de 64: portada de 48, título y una línea tenue. La que suena, en negritas. */
@Composable
private fun FilaInicio(s: Song, linea: String, sonando: Boolean, conMargen: Boolean = true, onClick: () -> Unit, onMantener: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(
        Modifier.fillMaxWidth().height(64.dp).toqueSinOnda(onClick, onMantener).then(if (conMargen) Modifier.padding(horizontal = 16.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtThumb(s, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(s.title, size = o.text(15), color = e.texto, weight = if (sonando) FontWeight.ExtraBold else FontWeight.SemiBold,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            OnixText(linea, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Tu semana: horas, canciones y nuevas; las 7 barritas (hoy resaltada) y abajo tu artista de la semana. */
@Composable
private fun TuSemana(s: Semana) {
    val o = Onix.current
    val e = Onix.inicio
    val horas = if (s.horas < 1f) "${(s.horas * 60).toInt()} min" else String.format(Locale("es", "MX"), "%.1f h", s.horas)
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(e.tarjeta).padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(horas to "escuchando", "${s.canciones}" to "canciones", "${s.nuevas}" to "nuevas").forEach { (valor, que) ->
                Column(Modifier.weight(1f)) {
                    OnixText(valor, size = 24.sp, color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, align = TextAlign.Start)
                    OnixText(que, size = o.text(13), color = e.tenue, align = TextAlign.Start)
                }
            }
        }
        if (s.dias.isNotEmpty()) {
            val max = s.dias.maxOf { it.second }.coerceAtLeast(1L)
            Row(Modifier.padding(top = 16.dp).fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.dias.forEachIndexed { i, (inicial, ms) ->
                    val hoy = i == s.dias.lastIndex
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Box(Modifier.fillMaxWidth().height((50f * ms / max).coerceAtLeast(6f).dp).clip(RoundedCornerShape(4.dp))
                            .background(if (hoy) e.texto else e.linea))
                        Spacer(Modifier.height(6.dp))
                        OnixText(inicial, size = o.text(11), color = e.tenue, weight = FontWeight.SemiBold)
                    }
                }
            }
        }
        s.artista?.let { a ->
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(e.linea))
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CaraArtista(a, s.artistaCancion, Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    OnixText("Tu artista de la semana", size = o.text(12), color = e.tenue, weight = FontWeight.SemiBold, align = TextAlign.Start)
                    OnixText("$a · ${duracionHumana(s.artistaMs)}", size = o.text(15), color = e.texto, weight = FontWeight.Bold,
                        align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

private fun duracionHumana(ms: Long): String {
    val min = ms / 60_000
    return if (min < 60) "$min min" else if (min % 60 == 0L) "${min / 60} h" else "${min / 60} h ${min % 60} min"
}

/** Un estreno en tarjeta ancha (280 × 160): de fondo su portada borrosa y oscura, la portada nítida a la derecha y, a la
 * izquierda, "NUEVO", el título y abajo el artista y el año. */
@Composable
private fun TarjetaEstreno(es: Estrenos.Estreno, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val forma = RoundedCornerShape(16.dp)
    val portada = rememberImagenRemota(es.lista.portada, grande = true)
    Box(Modifier.size(280.dp, 160.dp).clip(forma).background(e.tarjeta).tocableHundido(onClick, 0.97f)) {
        // El desenfoque solo existe en Android 12+; antes queda la portada oscurecida, que también funciona de fondo.
        ImagenSuave(portada, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }.blur(20.dp))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        Box(Modifier.align(Alignment.TopEnd).padding(16.dp).size(128.dp).clip(RoundedCornerShape(8.dp)).background(e.linea)) {
            ImagenSuave(portada, Modifier.fillMaxSize())
        }
        Column(Modifier.padding(16.dp).width(116.dp).fillMaxHeight()) {
            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(e.sobreFoto).padding(horizontal = 6.dp, vertical = 2.dp)) {
                OnixText("NUEVO", size = 10.sp, color = Color(0xFF151417), weight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(8.dp))
            OnixText(es.lista.titulo, size = 17.sp, color = e.sobreFoto, weight = FontWeight.Bold, maxLines = 3,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.weight(1f))
            es.artista?.let {
                OnixText(it, size = o.text(13), color = Color.White.copy(alpha = 0.75f), align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
            es.lista.anio?.let {
                OnixText(it.toString(), size = o.text(13), color = Color.White.copy(alpha = 0.75f), align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private fun haceCuanto(ms: Long, ahora: Long = System.currentTimeMillis()): String {
    val dias = ((ahora - ms) / DIA_MS).coerceAtLeast(0)
    return when {
        ms <= 0 -> "hace mucho"
        dias < 60 -> "hace $dias días"
        dias < 365 -> "hace ${dias / 30} meses"
        dias < 730 -> "hace un año"
        else -> "hace ${dias / 365} años"
    }
}
