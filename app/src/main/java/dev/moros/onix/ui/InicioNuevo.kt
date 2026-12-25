package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import dev.moros.onix.theme.SeccionInicio
import dev.moros.onix.theme.InicioElegido
import dev.moros.onix.theme.CaraInicio
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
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
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.haceUnAnio
import dev.moros.onix.data.masEscuchadas
import dev.moros.onix.data.olvidadas
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.data.topArtistas
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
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
    /** Cuánto pesa hoy cada canción: ver [pesoDeUso]. */
    val peso: Map<Long, Double> = emptyMap(),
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
    /** Favoritas de internet sin descargar: también cuentan para el acceso rápido de Favoritas. */
    favoritasRemotas: List<Song>,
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
    /** Pausa o sigue lo que suena. */
    onAlternar: () -> Unit = {},
    /** Sigue una lista a medias desde la canción de ese índice. */
    onSeguirLista: (Continuar, Int) -> Unit = { _, _ -> },
    onBuscar: () -> Unit = {},
    /** Si lo que hay en el reproductor salió de ese mix. */
    mixPuesto: (Mix) -> Boolean = { false },
    /** Pone un mix sin abrirlo, desde esa canción o desde el principio. */
    onTocarMix: (Mix, Song?) -> Unit = { _, _ -> },
) {
    MedirCuadros("Inicio")
    val o = Onix.current
    val e = Onix.inicio
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val enLinea = dev.moros.onix.data.rememberHayInternet()
    val soloLocal = Conexion.soloLocal
    val enDisco = DisenoElegido.diseno == Diseno.DISCO
    // Quién dibuja lo de arriba y en qué orden va lo demás. Disco trae lo suyo.
    val cara = if (enDisco) CaraInicio.TOCADISCOS else InicioElegido.cara
    // Volver a tocar la que suena la pausa: mandarla otra vez a la cola la empezaba desde el principio.
    val tocar: (List<Song>, Int) -> Unit = { l, i -> if (player.song != null && player.song.id == l.getOrNull(i)?.id) onAlternar() else onPlay(l, i) }

    var registro by remember { mutableStateOf(PlayLog.enMemoria) }
    LaunchedEffect(Unit) { if (registro == null) registro = PlayLog(context).all() }
    val tuyo = rememberEnFondo("inicio-nuevo", listOf(registro, porId, biblioteca), TuyoNuevo()) {
        val r = registro.orEmpty()
        val todas = conInternet(r, porId)
        val ultima = r.groupBy { it.id }.mapValues { (_, l) -> l.maxOf { it.inicio } }
        val veces = r.groupingBy { it.id }.eachCount()
        val peso = pesoDeUso(r)
        val artistas = topArtistas(r, biblioteca, 8).map { n ->
            n to todas.values.filter { artistaPrincipal(it.artist) == n }.sortedByDescending { veces[it.id] ?: 0 }
        }.filter { it.second.isNotEmpty() }
        // Álbumes con 2 o más canciones tuyas, los que más usas primero (un sencillo bajado trae su propio "álbum" de 1).
        val albumes = biblioteca.filter { it.album.isNotBlank() && !it.album.equals("Download", true) }.groupBy { it.album }
            .filterValues { it.size >= 2 }.entries.sortedByDescending { (_, l) -> usoDe(l.map { it.id }, peso) }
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
            peso = peso,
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
    val hoy = rememberEnFondo<List<Descubrimiento>>("inicio-hoy", listOf(filas, Recomendaciones.cuandoLlegaron, dev.moros.onix.data.DelDia.hoy()), emptyList()) {
        dev.moros.onix.data.paraTiHoy(context, filas.orEmpty()).filter { it.rec.ytId != null }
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
    // De fondo: con muchas playlists, ordenarlas por uso era lo más pesado de abrir el Inicio.
    val ultimaFavorita = dev.moros.onix.data.RecientesBib.ultimaFavorita
    val descargadas = dev.moros.onix.data.DescargasOnix.ids
    val fijadas = FijadasPl.ids
    val cancionesDe = { pl: Playlist ->
        (pl.canciones.mapNotNull { porId[it] } + if (pl.carpeta != null) biblioteca.filter { it.carpeta == pl.carpeta } else emptyList()).distinctBy { it.id }
    }
    val accesos = rememberEnFondo("inicio-accesos", listOf(tuyo, top, mixes, playlists, favoritos, favoritasRemotas, porId, ultimaFavorita, descargadas, fijadas), emptyList<Acceso>()) {
        val favs = biblioteca.filter { it.id in favoritos } + favoritasRemotas
        val pls = playlists.filter { it.canciones.isNotEmpty() || it.carpeta != null }
            .map { pl -> pl to cancionesDe(pl) }
            .filter { it.second.isNotEmpty() }
            .map { it to usoDe(it.second.map { s -> s.id }, tuyo.peso) }
            .sortedWith(compareByDescending<Pair<Pair<Playlist, List<Song>>, Double>> { it.first.first.id in fijadas }.thenByDescending { it.second })
            .map { it.first }
        armarAccesos(
            favoritas = favs,
            ultimaFavorita = ultimaFavorita?.let { porId[it] }?.takeIf { it.id in favoritos },
            descargas = descargadas.mapNotNull { porId[it] },
            mixes = mixes, playlists = pls, artistas = tuyo.artistas, albumes = tuyo.albumes,
            canciones = top.filterNot { it.esRemota }.sortedByDescending { tuyo.peso[it.id] ?: 0.0 },
        )
    }
    val aMedias = rememberEnFondo("inicio-a-medias", listOf(enDisco, registro, playlists, porId, biblioteca), emptyList<Continuar>()) {
        val r = registro
        if (!enDisco || r == null) emptyList()
        else aMediasDe(sigueDondeTeQuedaste(playlists, cancionesDe, agrupar(biblioteca, false).filter { it.canciones.size >= 2 }, emptySet(), r, maximo = 40), r)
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
    val alfaGrano = e.caracter.grano
    // Secciones ya vistas: la primera vez que llegan a la pantalla entran subiendo; después ya no.
    val vistas = remember { HashSet<String>() }
    LaunchedEffect(hoy, accesos, mixes, perfil) { LoDelInicio.guardar(hoy, accesos, mixes, perfil) }
    // Los colores con que se dibujan el circulito de refrescar y lo que se abra encima: los del tema tal cual.
    val deSiempre = Onix.current
    val arriba = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BoxWithConstraints(Modifier.fillMaxSize().background(e.fondo).drawWithContent { drawContent(); if (alfaGrano > 0f) drawRect(pincelGrano, alpha = alfaGrano) }) {
        val pantalla = remember(maxWidth, maxHeight, arriba, espacioAbajo) { PantallaInicio(maxWidth, maxHeight, arriba, espacioAbajo) }
        ConCara(cara) {
            val las = rememberLasDeHoy(hoy)
            val deHoy = if (cara == CaraInicio.TOCADISCOS) null else rememberDeHoy(
                las, player, pantalla, esperando = hoy.isEmpty() && enLinea && !soloLocal && !esperaVencida, tocar, onRecomendacionMenu, onAbrirGrimorio,
            )
            val densidad = LocalDensity.current
            // Se dibuja aparte de la lista: al bajar se queda quieto.
            if (deHoy != null) FondoDeInicio(cara, deHoy) { if (lista.firstVisibleItemIndex > 0) pantalla.alto else with(densidad) { lista.firstVisibleItemScrollOffset.toDp() } }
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
                        )
                        refrescando = false
                    }
                },
                modifier = Modifier.fillMaxSize(),
                tema = deSiempre,
            ) {
                LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(bottom = 16.dp + espacioAbajo)) {
                    // 1 · Saludo y "Para ti, hoy" en el tocadiscos. Sale desde el primer instante con el disco del Grimorio, que
                    // siempre es el primero; los de hoy se suman al llegar. Poner otra cosa mientras tanto hacía que el Inicio
                    // cambiara de cara cada vez que se abría la app.
                    item(key = "hoy") {
                        if (enDisco) FundasParaTi(hoy, player, perfil, tocar, onRecomendacionMenu, onBuscar, onAbrirGrimorio)
                        else if (deHoy != null) CabezaDeInicio(cara, deHoy, perfil)
                        else TocadiscosInicio(hoy, player, perfil, tocar, onRecomendacionMenu, onOpenPerfil, onAbrirGrimorio)
                    }

                    if (enDisco) {
                        if (listo && mixes.isNotEmpty()) itemSuave(key = "mixes-45") { EntraAlVer("mixes", vistas) {
                            TituloInicio("Tus mixes en 45")
                            MixesEn45(mixes, player, onOpenMix)
                        } }
                        if (aMedias.isNotEmpty()) itemSuave(key = "a-medias") { EntraAlVer("a-medias", vistas) {
                            TituloInicio("A medias")
                            aMedias.forEach { c ->
                                FilaAMedias(c, player, onSeguir = { i -> onSeguirLista(c, i) }, onMantener = { c.playlist?.let { onOpenPlaylist(it.id) } })
                            }
                        } }
                    }

                    cara.orden.forEach { seccion -> when (seccion) {
                        // Accesos rápidos: a lo tuyo que más abres.
                        SeccionInicio.ACCESOS -> {
                            if (accesos.size >= 4) itemSuave(key = "accesos") {
                                AccesosDe(cara, accesos, abrirAcceso)
                            }
                        }
                        // Rolo, el DJ (beta).
                        SeccionInicio.ROLO -> {
                            if (listo) itemSuave(key = "rolo") {
                                TituloInicio("Rolo, tu DJ")
                                CartaRoloNueva(tuyo.artistas.take(3).map { (n, l) -> n to l.firstOrNull() }, Modifier.padding(horizontal = if (cara == CaraInicio.MURO) 0.dp else orillaInicio()), esquinaInicio(20.dp))
                            }
                        }
                        // Tus mixes.
                        SeccionInicio.MIXES -> {
                            if (!enDisco && listo && mixes.isNotEmpty()) itemSuave(key = "mixes") { EntraAlVer("mixes", vistas) {
                                MixesDe(cara, MixesAfuera(mixes, player, mixPuesto, onOpenMix, onTocarMix, onSongMenu))
                            } }
                        }
                        // Para esta mañana / tarde / noche: lo que sueles poner a esta hora.
                        SeccionInicio.FRANJA -> {
                            if (tuyo.franja.size >= 3) itemSuave(key = "franja") { EntraAlVer("franja", vistas) {
                                TituloInicio(Franja.ahora().titulo, "Lo que sueles poner a esta hora")
                                tuyo.franja.forEachIndexed { i, s ->
                                    FilaInicio(s, s.artist, sonando = player.song?.id == s.id, onClick = { onPlay(tuyo.franja, i) }, onMantener = { onSongMenu(s) })
                                }
                            } }
                        }
                        // Volver a escuchar: rejilla de 3 filas que se desliza.
                        SeccionInicio.VOLVER -> {
                            if (top.size >= 3) itemSuave(key = "volver") { EntraAlVer("volver", vistas) {
                                TituloInicio("Volver a escuchar", accion = "Ver todo") {
                                    onOpenMix(Mix("volver", "Volver a escuchar", "Lo que más pones en Foster", top))
                                }
                                VolverAEscuchar(top.take(18), player, onPlay, onSongMenu)
                            } }
                        }
                        // Porque escuchas X.
                        SeccionInicio.PORQUE -> {
                            porque?.let { (artista, canciones) ->
                                itemSuave(key = "porque") { EntraAlVer("porque", vistas) {
                                    CabezaPorqueEscuchas(artista, tuyo.artistas.firstOrNull { it.first == artista }?.second?.firstOrNull())
                                    LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        itemsIndexed(canciones, key = { _, s -> "pq-" + s.id }) { i, s -> TarjetaCancion(s, player, onClick = { tocar(canciones, i) }, onMantener = { onSongMenu(s) }) }
                                    }
                                } }
                            }
                        }
                        // Tu semana en Foster.
                        SeccionInicio.SEMANA -> {
                            tuyo.semana?.let { s ->
                                itemSuave(key = "semana") { EntraAlVer("semana", vistas) {
                                    TituloInicio("Tu semana en Foster", "Los últimos 7 días")
                                    TuSemana(s)
                                } }
                            }
                        }
                        // Lo nuevo que te gustó.
                        SeccionInicio.NUEVO -> {
                            if (tuyo.nuevo.size >= 2) itemSuave(key = "nuevo") { EntraAlVer("nuevo", vistas) {
                                TituloInicio("Lo nuevo que te gustó", "Lo descubriste hace poco y lo repites")
                                val canciones = tuyo.nuevo.map { it.first }
                                LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    itemsIndexed(tuyo.nuevo, key = { _, n -> "nv-" + n.first.id }) { i, (s, v) ->
                                        TarjetaCancion(s, player, v, onClick = { tocar(canciones, i) }, onMantener = { onSongMenu(s) })
                                    }
                                }
                            } }
                        }
                        // Estrenos de tus artistas.
                        SeccionInicio.ESTRENOS -> {
                            if (estrenos.isNotEmpty()) itemSuave(key = "estrenos") { EntraAlVer("estrenos", vistas) {
                                TituloInicio("Estrenos de tus artistas")
                                LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(estrenos, key = { "es-" + (it.lista.album ?: it.lista.id) }) { es -> TarjetaEstreno(es) { onAbrirEstreno(es.lista) } }
                                }
                            } }
                        }
                        // Tus épocas.
                        SeccionInicio.EPOCAS -> {
                            if (tuyo.epocas.isNotEmpty()) itemSuave(key = "epocas") { EntraAlVer("epocas", vistas) {
                                TituloInicio("Tus épocas", "Lo que más sonaba en cada temporada")
                                LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(tuyo.epocas, key = { "ep-" + it.nombre }) { ep -> TarjetaEpoca(ep) { onPlay(ep.canciones, 0) } }
                                }
                            } }
                        }
                        // Hace un año.
                        SeccionInicio.ANIO -> {
                            if (tuyo.haceUnAnio.isNotEmpty()) itemSuave(key = "anio") { EntraAlVer("anio", vistas) {
                                HaceUnAnioDe(cara, tuyo.haceUnAnio) { onPlay(tuyo.haceUnAnio, 0) }
                            } }
                        }
                        // Tu mes.
                        SeccionInicio.MES -> {
                            tuyo.mes?.let { m ->
                                itemSuave(key = "mes") { EntraAlVer("mes", vistas) {
                                    TituloInicio("Tu ${m.nombre}", "Va del 1 al ${m.dia}")
                                    val canciones = m.top.mapNotNull { (n, _) -> tuyo.artistas.firstOrNull { it.first == n }?.second?.take(5) }.flatten()
                                    TarjetaTuMes(m) { if (canciones.isNotEmpty()) onPlay(canciones, 0) }
                                } }
                            }
                        }
                        // Hace mucho no suenan (las olvidadas).
                        SeccionInicio.OLVIDADAS -> {
                            if (tuyo.olvidadas.size >= 3) itemSuave(key = "olvidadas") { EntraAlVer("olvidadas", vistas) {
                                val canciones = tuyo.olvidadas.map { it.first }
                                TituloInicio("Hace mucho no suenan", "Canciones tuyas que dejaste de poner", "Ver todo") {
                                    onOpenMix(Mix("olvidadas", "Hace mucho no suenan", "Canciones tuyas que no pones hace mucho", canciones))
                                }
                                tuyo.olvidadas.take(4).forEachIndexed { i, (s, cuando) ->
                                    FilaOlvidada(s, haceCuanto(cuando), sonando = player.song?.id == s.id, onClick = { onPlay(canciones, i) }, onMantener = { onSongMenu(s) })
                                }
                            } }
                        }
                        // Artistas que sigues.
                        SeccionInicio.SEGUIDOS -> {
                            if (seguidos.isNotEmpty()) itemSuave(key = "seguidos") { EntraAlVer("seguidos", vistas) {
                                SeguidosDe(cara, seguidos.map { ArtistaRecomendado(it.nombre, it.canal, emptyList()) }, onOpenArtista)
                            } }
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

/** La luz de ambiente a partir del color de una portada: su tono, poca saturación; tenue en oscuro, aún más en claro. */
internal fun luzDe(c: Color, oscuro: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), hsv)
    return if (oscuro) Color.hsl(hsv[0], 0.3f, 0.3f, alpha = 0.28f) else Color.hsl(hsv[0], 0.35f, 0.72f, alpha = 0.22f)
}

/** Volver a escuchar: 3 filas que se deslizan a los lados; cada columna mide casi el ancho (se asoma la siguiente). */
@Composable
private fun VolverAEscuchar(canciones: List<Song>, player: PlayerState, onPlay: (List<Song>, Int) -> Unit, onMenu: (Song) -> Unit) {
    val ancho = LocalConfiguration.current.screenWidthDp.dp - orillaInicio() * 2 - 32.dp
    LazyHorizontalGrid(
        rows = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().height(64.dp * 3),
        contentPadding = PaddingValues(horizontal = orillaInicio()),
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
        Modifier.fillMaxWidth().height(64.dp).toqueSinOnda(onClick, onMantener).then(if (conMargen) Modifier.padding(horizontal = orillaInicio()) else Modifier),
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
    Column(Modifier.padding(horizontal = orillaInicio()).fillMaxWidth().tarjeta(esquinaInicio(16.dp)).padding(16.dp)) {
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
                            .background(if (hoy) e.acento else e.linea))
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
    val forma = esquinaInicio(16.dp)
    val portada = rememberImagenRemota(es.lista.portada, grande = true)
    if (DisenoElegido.diseno == Diseno.DISCO) {
        FundaChica(portada, es.lista.titulo, listOfNotNull(es.artista, es.lista.anio?.toString()).joinToString(" · "), "NUEVO" to null,
            sonando = false, puesta = false, onClick = onClick, onMantener = {})
        return
    }
    Box(Modifier.size(280.dp, 160.dp).clip(forma).background(e.tarjeta).tocableHundido(onClick, 0.97f)) {
        // El desenfoque solo existe en Android 12+; antes queda la portada oscurecida, que también funciona de fondo.
        ImagenSuave(portada, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }.blur(20.dp))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        Box(Modifier.align(Alignment.TopEnd).padding(16.dp).size(128.dp).clip(esquinaInicio(8.dp)).background(e.linea)) {
            ImagenSuave(portada, Modifier.fillMaxSize())
        }
        Column(Modifier.padding(16.dp).width(116.dp).fillMaxHeight()) {
            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(e.sobreFoto).padding(horizontal = 6.dp, vertical = 2.dp)) {
                OnixText("NUEVO", size = 10.sp, color = e.sobreBotonFoto, weight = FontWeight.ExtraBold, letterSpacing = 1.sp)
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
