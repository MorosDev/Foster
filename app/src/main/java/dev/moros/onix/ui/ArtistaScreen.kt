package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.ArtistaRecomendado
import dev.moros.onix.data.Avance
import dev.moros.onix.data.FotosDeArtista
import dev.moros.onix.data.InnerTube
import dev.moros.onix.data.ListaYt
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Páginas de artista ya leídas en esta sesión (volver a uno es instantáneo). */
private val paginasLeidas = ConcurrentHashMap<String, InnerTube.PaginaArtista>()
/** Todas las canciones de cada artista ya leídas en esta sesión. */
private val todasLeidas = ConcurrentHashMap<String, List<Recomendacion>>()

/** Lo que se ve de un artista: su página de YouTube Music o, si falla, solo sus canciones (búsqueda de siempre). */
private class VistaArtista(val pagina: InnerTube.PaginaArtista?, val canciones: List<Recomendacion>)

/**
 * La página de un artista con su música de internet: foto a sangre con el nombre, Seguir, radio, aleatorio y play;
 * sus populares, TODAS sus canciones (sin tope), álbumes, sencillos y "Si te gusta…". Sale de InnerTube; si falla, se
 * muestran solo sus canciones (NewPipe / yt-dlp) para no dejarte con la pantalla vacía.
 */
@Composable
fun ArtistaScreen(
    artista: InnerTube.ArtistaYt,
    player: PlayerState,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onMenu: (Recomendacion) -> Unit,
    onDescargar: (Recomendacion) -> Unit,
    onDetenerDescarga: (Recomendacion) -> Unit,
    avancePorClave: Map<String, Avance>,
    onAbrirLista: (ListaYt) -> Unit,
    onAbrirArtista: (InnerTube.ArtistaYt) -> Unit,
    /** Tus canciones de este artista (para "En tu biblioteca"). */
    suyas: List<Song> = emptyList(),
    onAbrirTuyas: (() -> Unit)? = null,
) {
    MedirCuadros("Artista")
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    val clave = artista.canal + ":" + artista.nombre.trim().lowercase()
    val inicial = remember(clave) { paginasLeidas[clave]?.let { VistaArtista(it, it.canciones) } }
    val vista by produceState(inicial, clave) {
        value = inicial
        if (inicial != null) return@produceState
        val pagina = withContext(Dispatchers.IO) {
            InnerTube.resolverPerfil(artista)
        }
        value = if (pagina != null) {
            if (pagina.canciones.isNotEmpty()) paginasLeidas[clave] = pagina
            pagina.parecidos.forEach { FotosDeArtista.anotar(it.canal, it.foto) }
            VistaArtista(pagina, pagina.canciones)
        } else {
            val alternativas = if (artista.canal.isBlank()) {
                YouTubeMusica.cancionesDeArtista(context, artista.nombre)
                    .filter { it.artista.trim().equals(artista.nombre.trim(), ignoreCase = true) }
            } else emptyList()
            VistaArtista(null, alternativas)
        }
    }
    val pagina = vista?.pagina
    val base = vista?.canciones.orEmpty()
    // TODAS sus canciones: la lista de "Ver todo" se lee página por página después de abrir (sin tope de 50).
    var todas by remember(clave) { androidx.compose.runtime.mutableStateOf(todasLeidas[clave]) }
    var cargandoTodas by remember(clave) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(clave, pagina?.listaCanciones) {
        val id = pagina?.listaCanciones ?: return@LaunchedEffect
        if (todasLeidas[clave] != null) return@LaunchedEffect
        cargandoTodas = true
        val r = withContext(Dispatchers.IO) { InnerTube.cancionesTodas(id) { parcial -> if (parcial.size > (todas?.size ?: 0)) todas = parcial } }
        if (r != null && r.isNotEmpty()) { todas = r; todasLeidas[clave] = r }
        cargandoTodas = false
    }
    val canciones = todas?.takeIf { it.size >= base.size } ?: base
    val nombre = pagina?.nombre ?: artista.nombre
    val foto = rememberImagenRemota(pagina?.foto ?: artista.foto, grande = true)
    val songs = remember(canciones) { canciones.map { Remotas.registrar(it) } }
    val sonando = player.song?.let { Remotas.recomendacion(it) }?.clave
    var radioCargando by remember { androidx.compose.runtime.mutableStateOf(false) }
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    val listaEstado = androidx.compose.foundation.lazy.rememberLazyListState()
    remember { dev.moros.onix.data.ArtistasSeguidos.cargar(context) }
    val sigue = dev.moros.onix.data.ArtistasSeguidos.sigue(nombre)
    val radio = pagina?.radio
    var verTodas by androidx.compose.runtime.saveable.rememberSaveable(clave) { androidx.compose.runtime.mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(p.background).clickableSinOnda {}) {
        LazyColumn(state = listaEstado, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalEspacioMini.current)) {
            item(key = "cabecera") {
                Column {
                    FotoArtistaGrande(nombre, foto, suyas.firstOrNull())
                    OnixText(
                        listOfNotNull(
                            "Artista",
                            canciones.takeIf { it.isNotEmpty() }?.let { cuantas(it.size) + if (cargandoTodas) "…" else "" },
                            suyas.size.takeIf { it > 0 }?.let { "$it tuyas" },
                        ).joinToString(" · "),
                        size = o.text(14), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    AccionesArtista(
                        sigue,
                        onSeguir = { dev.moros.onix.data.ArtistasSeguidos.alternar(context, nombre, pagina?.canal ?: artista.canal) },
                        // Radio del artista (su "mix" de YouTube Music): sus canciones y parecidas.
                        onRadio = if (radio != null && canciones.isNotEmpty() && !radioCargando) ({
                            radioCargando = true
                            alcance.launch {
                                val lista = withContext(Dispatchers.IO) { InnerTube.radioDeLista(canciones.first().ytId!!, radio) }
                                radioCargando = false
                                if (!lista.isNullOrEmpty()) onPlay(lista.map { Remotas.registrar(it) }, 0)
                            }
                        }) else null,
                        onAleatorio = if (songs.isEmpty()) null else ({ onPlay(songs.shuffled(), 0) }),
                        onPlay = if (songs.isEmpty()) null else ({ onPlay(songs, 0) }),
                    )
                    if (suyas.isNotEmpty() && onAbrirTuyas != null) {
                        Spacer(Modifier.height(8.dp))
                        RenglonIr("En tu biblioteca", cuantas(suyas.size) + " en tu celular", izquierda = {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))) { ArtThumb(suyas.first(), 48.dp) }
                        }, onClick = onAbrirTuyas)
                    }
                }
            }

            if (vista == null) {
                item(key = "cargando") { Column { repeat(5) { SiluetaResultado() } } }
            } else if (canciones.isEmpty()) {
                item(key = "vacio") {
                    OnixText(if (pagina == null) "No se pudo confirmar el perfil de este artista" else "No encontré su música", size = o.text(15), color = p.textSecondary, modifier = Modifier.fillMaxWidth().padding(vertical = o.space(4)))
                }
            } else {
                item(key = "t-canciones") { TituloArtista("Populares") }
                items(canciones.take(5), key = { "c-" + it.clave }) { c ->
                    val i = canciones.indexOf(c)
                    FilaResultado(
                        c, sonando == c.clave, player.isPlaying, false,
                        onEscuchar = { onPlay(songs, i) },
                        onMantener = { onMenu(c) },
                        onDescargar = { onDescargar(c) },
                        avance = avancePorClave[c.clave],
                        onDetener = { onDetenerDescarga(c) },
                    )
                }
                if (canciones.size > 5 || cargandoTodas) item(key = "ver-todas") {
                    BotonAncho(
                        if (cargandoTodas) "Ver todas sus canciones · ${canciones.size}…" else "Ver todas sus canciones · ${canciones.size}",
                    ) { verTodas = true }
                }
            }

            pagina?.albumes?.takeIf { it.isNotEmpty() }?.let { albumes ->
                item(key = "albumes") { CarruselListas("Álbumes", albumes, onAbrirLista) }
            }
            pagina?.sencillos?.takeIf { it.isNotEmpty() }?.let { sencillos ->
                item(key = "sencillos") { CarruselListas("Sencillos y EP", sencillos, onAbrirLista) }
            }
            pagina?.parecidos?.takeIf { it.isNotEmpty() }?.let { parecidos ->
                item(key = "parecidos") {
                    Column {
                        TituloArtista("Si te gusta $nombre")
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(parecidos, key = { it.canal }) { a ->
                                CirculoArtista(ArtistaRecomendado(a.nombre, a.canal, emptyList())) { onAbrirArtista(a) }
                            }
                        }
                    }
                }
            }
        }
        BarraArtista(nombre, listaEstado, onBack)
        // Encima de la página del artista: al regresar, la página sigue donde estaba.
        if (verTodas) TodasSusCanciones(
            nombre = nombre, canciones = canciones, songs = songs, cargando = cargandoTodas, player = player,
            sonando = sonando, avancePorClave = avancePorClave, onBack = { verTodas = false },
            onPlay = onPlay, onMenu = onMenu, onDescargar = onDescargar, onDetenerDescarga = onDetenerDescarga,
        )
    }
}

/** Álbumes o sencillos en fila: portada, nombre y año. */
@Composable
private fun CarruselListas(titulo: String, listas: List<ListaYt>, onAbrir: (ListaYt) -> Unit) {
    Column {
        TituloArtista(titulo)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(listas, key = { it.album ?: it.id }) { l ->
                TarjetaLista(l.copy(autor = l.anio ?: ""), Modifier.width(152.dp)) { onAbrir(l) }
            }
        }
    }
}
