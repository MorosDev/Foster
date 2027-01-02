package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.moros.onix.R
import dev.moros.onix.data.ArtistaRecomendado
import dev.moros.onix.data.ArtistasSeguidos
import dev.moros.onix.data.CuentasDeDisco
import dev.moros.onix.data.Descubrimiento
import dev.moros.onix.data.DiscoDeLaSemana
import dev.moros.onix.data.Ediciones
import dev.moros.onix.data.Estrenos
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.Recomendaciones
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.VersoDeHoy
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.conInternet
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.haceUnAnio
import dev.moros.onix.data.Estadisticas
import dev.moros.onix.data.masEscuchadas
import dev.moros.onix.data.recientes
import dev.moros.onix.data.olvidadas
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.data.topArtistas
import dev.moros.onix.juego.AdivinaLaDeHoy
import dev.moros.onix.juego.Juego
import dev.moros.onix.playback.CuentasDePareja
import dev.moros.onix.playback.ParejaDeHoy
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CaraInicio
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.InicioElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.SeccionInicio
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tintasDeInicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo tuyo del Inicio nuevo, armado en segundo plano con lo escuchado al entrar. */
private class TuyoNuevo(
    val top: List<Song> = emptyList(),
    /** Lo último que oíste y, detrás, lo que más pones. */
    val volver: List<Song> = emptyList(),
    val semana: Tramo? = null,
    val haceUnAnio: List<Song> = emptyList(),
    val olvidadas: List<Pair<Song, Long>> = emptyList(),
    val franja: List<Song> = emptyList(),
    val nuevo: List<Pair<Song, Int>> = emptyList(),
    val epocas: List<Epoca> = emptyList(),
    /** Para los accesos rápidos: tus artistas y álbumes con sus canciones, y la última vez que sonó cada canción. */
    val artistas: List<Pair<String, List<Song>>> = emptyList(),
    val albumes: List<Pair<String, List<Song>>> = emptyList(),
    val ultima: Map<Long, Long> = emptyMap(),
    /** Cuánto pesa hoy cada canción: ver [pesoDeUso]. */
    val peso: Map<Long, Double> = emptyMap(),
    /** Las tuyas y las de internet que has oído, por su ID. */
    val todas: Map<Long, Song> = emptyMap(),
    /** [todas], la que más pones primero. */
    val porUso: List<Song> = emptyList(),
)

/** Lo de arriba ya no se ve: en una pantalla acostada mide más que ella, así que su alto no alcanza para decirlo. */
private val MUY_ABAJO = 4000.dp

/** Tres columnas de tres: lo último que oíste es lo primero que se ve en «Volver a escuchar». */
private const val ULTIMAS_EN_VOLVER = 9

private const val DIA_MS = 24 * 60 * 60 * 1000L

/**
 * El Inicio: arriba lo de hoy y debajo las secciones, en el orden de cada cara ([CaraInicio]). No se mueve mientras lo ves: lo nuevo sale al volver a entrar o al
 * deslizar para refrescar.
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
    onVerEstadisticas: () -> Unit = {},
    /** Pone la página de hoy del Grimorio desde donde vas, o la pausa si ya es la que suena. */
    onSonarGrimorio: (() -> Unit)? = null,
    /** Qué verso de la página de hoy está puesto en el reproductor. */
    versoPuesto: Int? = null,
    /** Pone esa canción desde ese momento, o la pausa si ya va por ahí. */
    onOirVerso: (Song, Long) -> Unit = { _, _ -> },
    onCompartirVerso: (Song, Long) -> Unit = { _, _ -> },
    /** Pone esas dos, la primera desde ese momento. */
    onMezclar: (List<Song>, Long) -> Unit = { _, _ -> },
    /** Pone un disco en su orden, desde la canción de ese índice. */
    onOirDisco: (dev.moros.onix.data.ListaYt, Int) -> Unit = { _, _ -> },
    /** Abre «Adivina la canción» con una de sus maneras de jugar. */
    onJugar: (String) -> Unit = {},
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
    val cara = if (enDisco) CaraInicio.DISCO else InicioElegido.cara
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
            volver = (recientes(r.filter(Estadisticas::cuenta), todas, ULTIMAS_EN_VOLVER) + masEscuchadas(r, todas)).distinctBy { it.id },
            semana = tramoDe(r, todas, mes = false).takeIf { it.ms > 0 || it.hayAntes },
            haceUnAnio = haceUnAnio(r, porId),
            olvidadas = olvidadas(r, biblioteca).map { s -> s to (ultima[s.id] ?: (s.dateAdded * 1000)) },
            franja = deLaFranja(r, todas, Franja.ahora()),
            nuevo = nuevoQueTeGusto(r, todas),
            epocas = epocasDe(r, todas),
            artistas = artistas,
            albumes = albumes,
            ultima = ultima,
            peso = peso,
            todas = todas,
            porUso = todas.values.sortedByDescending { peso[it.id] ?: 0.0 },
        )
    }
    val top = if (soloLocal) tuyo.top.filterNot { it.esRemota } else tuyo.top
    val volver = if (soloLocal) tuyo.volver.filterNot { it.esRemota } else tuyo.volver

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

    // Lo que cambia solo: el verso y la pareja de hoy, y el disco de la semana. Ya escogidos, pedirlos otra vez no hace nada.
    LaunchedEffect(tuyo.porUso) {
        if (tuyo.porUso.isEmpty()) return@LaunchedEffect
        VersoDeHoy.pedir(context, tuyo.porUso)
        ParejaDeHoy.pedir(context, tuyo.porUso)
    }
    LaunchedEffect(porId, cargando, dev.moros.onix.data.DelDia.hoy()) { if (!cargando) Juego.pedirHoy(context, porId) }
    val hayJuego = rememberAlEntrar(Juego.deHoy != null) { it }
    // Con enLinea: si se abrió sin internet, se busca en cuanto regresa.
    LaunchedEffect(registro != null, soloLocal, enLinea) {
        val r = registro?.takeUnless { soloLocal } ?: return@LaunchedEffect
        val artistas = withContext(Dispatchers.Default) { topArtistas(r, biblioteca, 8) }
        DiscoDeLaSemana.pedir(context, artistas, r, biblioteca.map { it.album })
    }
    val diaDeHoy = dev.moros.onix.data.DelDia.hoy()
    fun tuya(id: Long): Song? = tuyo.todas[id]?.takeUnless { soloLocal && it.esRemota }
    val verso = rememberAlEntrar(VersoDeHoy.enMemoria?.takeIf { it.dia == diaDeHoy }) { it != null }
    val pareja = rememberAlEntrar(ParejaDeHoy.enMemoria?.takeIf { it.dia == diaDeHoy }) { it != null }
    val disco = rememberAlEntrar(DiscoDeLaSemana.enMemoria) { it != null }?.takeUnless { soloLocal }
    val discoOidas = rememberEnFondo("inicio-disco", listOf(disco, registro), emptyList<Boolean>()) { disco?.let { CuentasDeDisco.oidas(it.lista, registro.orEmpty()) }.orEmpty() }
    val automixDelDj = LocalAutomixDelDj.current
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
        else {
            val ultimas = dev.moros.onix.data.UltimasEscuchas(r)
            aMediasDe(sigueDondeTeQuedaste(playlists, cancionesDe, agrupar(biblioteca, false).filter { it.canciones.size >= 2 }, emptySet(), ultimas, maximo = 40), ultimas)
        }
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

    // "Porque escuchas X": las filas de recomendaciones que salen de un artista tuyo (no "Más de X"), una por artista.
    val porque = remember(filas) {
        filas.orEmpty().filter { f -> !f.delMismo && f.artistaSemilla != null && f.canciones.count { it.ytId != null } >= 4 }.distinctBy { it.artistaSemilla }
            .map { f -> f.artistaSemilla!! to f.canciones.filter { it.ytId != null }.take(10).map { Remotas.registrar(it) } }
    }.takeUnless { soloLocal }.orEmpty()
    val masDe = remember(filas) {
        filas.orEmpty().firstOrNull { f -> f.delMismo && f.artistaSemilla != null && f.canciones.count { it.ytId != null } >= 4 }
            ?.let { f -> f.artistaSemilla!! to f.canciones.filter { it.ytId != null }.map { Remotas.registrar(it) } }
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
            val deHoy = if (enDisco) null else rememberDeHoy(
                las, player, pantalla, esperando = hoy.isEmpty() && enLinea && !soloLocal && !esperaVencida, tocar, onRecomendacionMenu, onAbrirGrimorio, onSonarGrimorio, versoPuesto,
            )
            val densidad = LocalDensity.current
            ConHoja(cara, deHoy, lista) {
                // Se dibuja aparte de la lista: al bajar se queda quieto.
                if (deHoy != null) FondoDeInicio(cara, deHoy) { if (lista.firstVisibleItemIndex > 0) MUY_ABAJO else with(densidad) { lista.firstVisibleItemScrollOffset.toDp() } }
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
                        // Sale desde el primer instante con el Grimorio, que siempre es el primero; los de hoy se suman al llegar. Poner otra
                        // cosa mientras tanto hacía que el Inicio cambiara de cara cada vez que se abría la app.
                        item(key = "hoy") {
                            if (enDisco) FundasParaTi(hoy, player, perfil, tocar, onRecomendacionMenu, onBuscar, onAbrirGrimorio)
                            else if (deHoy != null) CabezaDeInicio(cara, deHoy, perfil)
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
                                    val tres = tuyo.artistas.take(3).map { (n, l) -> n to l.firstOrNull() }
                                    if (cara.conHoja) return@itemSuave RoloSuelto(tres)
                                    TituloInicio("Rolo, tu DJ")
                                    CartaRoloNueva(tres, Modifier.padding(horizontal = if (cara == CaraInicio.MURO) 0.dp else orillaInicio()), esquinaInicio(20.dp))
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
                                    FilasEnColumnas(tuyo.franja, minOf(4, tuyo.franja.size), player, tocar, onSongMenu)
                                } }
                            }
                            // Volver a escuchar: rejilla de 3 filas que se desliza.
                            SeccionInicio.VOLVER -> {
                                if (volver.size >= 3) itemSuave(key = "volver") { EntraAlVer("volver", vistas) {
                                    TituloInicio("Volver a escuchar", accion = "Historial") { onAbrirBiblioteca(Filtro.HISTORIAL) }
                                    FilasEnColumnas(volver.take(18), 3, player, tocar, onSongMenu)
                                } }
                            }
                            // Porque escuchas X.
                            SeccionInicio.PORQUE, SeccionInicio.PORQUE_2, SeccionInicio.PORQUE_3, SeccionInicio.PORQUE_4 -> {
                                seccion.cualPorque?.let { porque.getOrNull(it) }?.let { (artista, canciones) ->
                                    itemSuave(key = seccion.name) { EntraAlVer(seccion.name, vistas) {
                                        CabezaPorqueEscuchas(artista, tuyo.artistas.firstOrNull { it.first == artista }?.second?.firstOrNull())
                                        LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            itemsIndexed(canciones, key = { _, s -> "pq-" + s.id }) { i, s -> TarjetaCancion(s, player, onClick = { tocar(canciones, i) }, onMantener = { onSongMenu(s) }) }
                                        }
                                    } }
                                }
                            }
                            // El verso de hoy.
                            SeccionInicio.VERSO -> {
                                val s = verso?.let { tuya(it.id) }
                                if (s != null) itemSuave(key = "verso") { EntraAlVer("verso", vistas) {
                                    VersoDelDia(verso.lineas, s, sonando = player.isPlaying && player.song?.id == s.id, onOir = { onOirVerso(s, verso.ms) }, onCompartir = { onCompartirVerso(s, verso.ms) })
                                } }
                            }
                            // Dos que se llevan.
                            SeccionInicio.PAREJA -> {
                                val a = pareja?.let { tuya(it.a) }
                                val b = pareja?.let { tuya(it.b) }
                                if (a != null && b != null) itemSuave(key = "pareja") { EntraAlVer("pareja", vistas) {
                                    // Cualquiera de las dos puede estar sonando desde otra lista: eso no es la mezcla.
                                    val sonando = player.isPlaying && player.song?.let { dev.moros.onix.data.OrigenCola.de(it.id)?.nombre } == dev.moros.onix.data.ContextoEscucha.PAREJA
                                    DosQueSeLlevan(a, b, pareja.porque, sonando) {
                                        if (sonando) return@DosQueSeLlevan onAlternar()
                                        onMezclar(listOf(a, b), CuentasDePareja.desde(a.durationMs))
                                        // Solo para estas: lo que la persona tenga puesto en Ajustes no se toca.
                                        automixDelDj(true)
                                    }
                                } }
                            }
                            // Adivina la canción: la de hoy, y al acabarla, otras.
                            SeccionInicio.JUEGO -> {
                                Juego.deHoy?.takeIf { hayJuego }?.let { p ->
                                    itemSuave(key = "juego") { EntraAlVer("juego", vistas) {
                                        AdivinaLaDeHoy(p, Juego.racha, porId) { onJugar(if (p.acabo) Juego.TUYA else Juego.HOY) }
                                    } }
                                }
                            }
                            // Un disco completo.
                            SeccionInicio.DISCO_COMPLETO -> {
                                if (disco != null && discoOidas.size == disco.lista.canciones.size) itemSuave(key = "disco-completo") { EntraAlVer("disco-completo", vistas) {
                                    val suyas = remember(disco) { disco.lista.canciones.mapNotNull { r -> r.ytId?.let(Remotas::idDe) } }
                                    val sonando = player.isPlaying && player.song?.id in suyas
                                    UnDiscoCompleto(disco, discoOidas, sonando, onAbrir = { onOpenLista(disco.lista) }, onOir = {
                                        if (player.song?.id in suyas) onAlternar() else onOirDisco(disco.lista, discoOidas.indexOf(false).coerceAtLeast(0))
                                    })
                                } }
                            }
                            // Tu semana en Foster.
                            SeccionInicio.SEMANA -> {
                                tuyo.semana?.let { s ->
                                    itemSuave(key = "semana") { EntraAlVer("semana", vistas) {
                                        TuSemana(registro.orEmpty(), tuyo.todas, s, onAbrirArtista, onVerEstadisticas)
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
                            // Más de X: las que no tienes de alguien que ya escuchas.
                            SeccionInicio.MAS_DE -> {
                                masDe?.let { (artista, canciones) ->
                                    itemSuave(key = "mas-de") { EntraAlVer("mas-de", vistas) {
                                        TituloInicio("Más de $artista", "Las que todavía no tienes")
                                        LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            itemsIndexed(canciones, key = { _, s -> "md-" + s.id }) { i, s ->
                                                TarjetaCancion(s, player, conArtista = false, onClick = { tocar(canciones, i) }, onMantener = { onSongMenu(s) })
                                            }
                                        }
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
                            fun sePuede(s: Song) = (enLinea && !soloLocal || !s.esRemota) && !dev.moros.onix.data.Radios.esRadio(s)
                            val hay = remember(tuyo.porUso, enLinea, soloLocal) { tuyo.porUso.asSequence().filter(::sePuede).take(3).count() == 3 }
                            FinalDelInicio(
                                onSorpresa = if (!hay) null else {
                                    {
                                        alcance.launch {
                                            val lista = withContext(Dispatchers.Default) {
                                                val gusto = dev.moros.onix.data.Gusto.enMemoria
                                                val sirven = tuyo.porUso.filter { sePuede(it) && !dev.moros.onix.data.Gusto.fuera(it.title, it.artist) }
                                                sorpresaDe(sirven, { tuyo.ultima[it.id] ?: 0L }, { artistaPrincipal(it.artist) }, { gusto?.de(it.title, it.artist)?.puntos ?: 0.0 })
                                            }
                                            if (lista.isNotEmpty()) onPlay(lista, 0)
                                        }
                                    }
                                },
                                onExplorar = onIrAExplorar,
                            )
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

/** Canciones en columnas de [filas] que se deslizan a los lados; cada una mide casi el ancho y deja ver que hay otra. */
@Composable
private fun FilasEnColumnas(canciones: List<Song>, filas: Int, player: PlayerState, tocar: (List<Song>, Int) -> Unit, onMenu: (Song) -> Unit) {
    val orilla = orillaInicio()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val ancho = minOf(maxWidth - orilla * 2 - if (canciones.size > filas) 32.dp else 0.dp, 480.dp)
        LazyHorizontalGrid(
            rows = GridCells.Fixed(filas),
            modifier = Modifier.fillMaxWidth().height(64.dp * filas),
            contentPadding = PaddingValues(horizontal = orilla),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(canciones, key = { _, s -> "v-" + s.id }) { i, s ->
                Box(Modifier.width(ancho)) {
                    FilaInicio(s, s.artist, sonando = player.song?.id == s.id, onClick = { tocar(canciones, i) }, onMantener = { onMenu(s) })
                }
            }
        }
    }
}

/** Una canción en fila de 64: portada de 48, título y una línea tenue. La que suena, en negritas. */
@Composable
private fun FilaInicio(s: Song, linea: String, sonando: Boolean, onClick: () -> Unit, onMantener: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(
        Modifier.fillMaxWidth().height(64.dp).toqueSinOnda(onClick, onMantener),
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

/** Un estreno con el color de su portada: el nombre como en un cartel, de quién es y de cuándo, y la portada a la derecha. */
@Composable
private fun TarjetaEstreno(es: Estrenos.Estreno, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val portada = rememberImagenRemota(es.lista.portada, grande = true)
    if (DisenoElegido.diseno == Diseno.DISCO) {
        FundaChica(portada, es.lista.titulo, listOfNotNull(es.artista, es.lista.anio?.toString()).joinToString(" · "), "NUEVO" to null,
            sonando = false, puesta = false, onClick = onClick, onMantener = {})
        return
    }
    val color by produceState<Color?>(null, portada) { value = portada?.let { withContext(Dispatchers.Default) { colorDominante(it) } } }
    val t = remember(color) { tintasDeInicio(color, true) }
    val claro by animateColorAsState(lerp(t.boton, t.barra, 0.5f), tween(400), label = "estreno")
    val oscuro by animateColorAsState(t.cabeza, tween(400), label = "estreno2")
    Row(Modifier.size(296.dp, 168.dp).clip(esquinaInicio(16.dp)).drawBehind { drawRect(Brush.linearGradient(listOf(claro, oscuro), Offset(size.width, 0f), Offset(0f, size.height))) }
        .tocableHundido(onClick, 0.97f).padding(16.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            ConTema(remember(o) { o.copy(titleFont = ANGOSTA, bodyFont = ANGOSTA) }) {
                val titulo = remember(es.lista.titulo) { es.lista.titulo.uppercase() }
                val ancho = with(LocalDensity.current) { ANCHO_DE_ESTRENO.roundToPx() }
                OnixText(titulo, size = Onix.current.text(rememberTamanoDeTitulo(titulo, TITULO_DE_ESTRENO, ancho, FontWeight.Bold)), color = e.sobreFoto, weight = FontWeight.Bold, maxLines = 3,
                    align = TextAlign.Start, numerosFijos = false, alto = 1.04.em, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.weight(1f))
            listOfNotNull(es.artista, es.lista.anio?.toString()).forEach {
                OnixText(it, size = o.text(13), color = e.sobreFoto.copy(alpha = 0.86f), weight = FontWeight.Medium, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.width(16.dp))
        Box(Modifier.size(136.dp).clip(esquinaInicio(8.dp)).background(t.boton)) { ImagenSuave(portada, Modifier.fillMaxSize()) }
    }
}

private val ANCHO_DE_ESTRENO = 112.dp
private val TITULO_DE_ESTRENO = MedidasTitulo(32, 20, 3)
private val ANGOSTA = FontFamily(Font(R.font.letra_archivo_angosta, FontWeight.Bold))

private fun haceCuanto(ms: Long, ahora: Long = System.currentTimeMillis()): String {
    val dias = ((ahora - ms) / DIA_MS).coerceAtLeast(0)
    return when {
        ms <= 0 -> "hace mucho"
        dias < 60 -> "hace $dias días"
        dias < 345 -> "hace ${dias / 30} meses"
        dias < 730 -> "hace un año"
        else -> "hace ${dias / 365} años"
    }
}
