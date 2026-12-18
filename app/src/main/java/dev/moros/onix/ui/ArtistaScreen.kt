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

/** Lo que se ve de un artista: su página de YouTube Music o, si falla, solo sus canciones (búsqueda de siempre). */
private class VistaArtista(val pagina: InnerTube.PaginaArtista?, val canciones: List<Recomendacion>)

/**
 * La página de un artista, como en YouTube Music: foto grande que se funde con el fondo, radio, aleatorio y play;
 * sus canciones principales, álbumes, sencillos y "Los fans también escuchan". Sale de InnerTube; si falla, se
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
    onVerTodas: (Mix) -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    // Sin canal (p. ej. desde una canción tuya) se busca por nombre. Si el canal no es la página de artista de
    // YouTube Music (un canal de videos), también se intenta por nombre.
    val clave = artista.canal.ifEmpty { "n:" + dev.moros.onix.data.normalTexto(artista.nombre) }
    val inicial = remember(clave) { paginasLeidas[clave]?.let { VistaArtista(it, it.canciones) } }
    val vista by produceState(inicial, clave) {
        value = inicial
        if (inicial != null) return@produceState
        val pagina = withContext(Dispatchers.IO) {
            artista.canal.takeIf { it.isNotEmpty() }?.let { InnerTube.artista(it) }?.takeIf { it.canciones.isNotEmpty() }
                ?: InnerTube.buscarArtista(artista.nombre)?.let { InnerTube.artista(it.canal) }
        }
        value = if (pagina != null) {
            paginasLeidas[clave] = pagina
            pagina.parecidos.forEach { FotosDeArtista.anotar(it.canal, it.foto) }
            VistaArtista(pagina, pagina.canciones)
        } else {
            VistaArtista(null, YouTubeMusica.cancionesDeArtista(context, artista.nombre))
        }
    }
    val pagina = vista?.pagina
    val canciones = vista?.canciones.orEmpty()
    val nombre = pagina?.nombre ?: artista.nombre
    val foto = rememberImagenRemota(pagina?.foto ?: artista.foto, grande = true)
    val songs = remember(canciones) { canciones.map { Remotas.registrar(it) } }
    val sonando = player.song?.let { Remotas.recomendacion(it) }?.clave
    var radioCargando by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val alcance = androidx.compose.runtime.rememberCoroutineScope()

    Box(Modifier.fillMaxSize().background(p.background).clickableSinOnda {}) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = o.space(2) + LocalEspacioMini.current)) {
            item(key = "cabecera") {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(p.surface)) {
                    if (foto == null) {
                        OnixText(dev.moros.onix.data.inicial(nombre), size = o.text(64), color = p.textSecondary, weight = FontWeight.Medium, modifier = Modifier.align(Alignment.Center))
                    }
                    ImagenSuave(foto, Modifier.fillMaxSize(), nombre)
                    Box(Modifier.fillMaxWidth().fillMaxHeight(0.5f).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, p.background))))
                    Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))))
                    OnixText(
                        nombre, size = o.text(32), color = p.textPrimary, weight = FontWeight.SemiBold, maxLines = 2,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp),
                    )
                }
                Spacer(Modifier.height(o.space(1)))
                OnixText("Artista", size = o.text(13), color = p.textSecondary, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(o.space(3)))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(o.space(1)),
                ) {
                    // Radio del artista (su "mix" de YouTube Music): sus canciones y parecidas.
                    val radio = pagina?.radio
                    if (radio != null && canciones.isNotEmpty()) {
                        BotonRedondo(Icons.Outlined.Radio, "Radio de $nombre", {
                            if (!radioCargando) {
                                radioCargando = true
                                alcance.launch {
                                    val lista = withContext(Dispatchers.IO) { InnerTube.radioDeLista(canciones.first().ytId!!, radio) }
                                    radioCargando = false
                                    if (!lista.isNullOrEmpty()) onPlay(lista.map { Remotas.registrar(it) }, 0)
                                }
                            }
                        }, activo = !radioCargando)
                    }
                    remember { dev.moros.onix.data.ArtistasSeguidos.cargar(context) }
                    val sigue = dev.moros.onix.data.ArtistasSeguidos.sigue(nombre)
                    Box(
                        Modifier.height(48.dp)
                            .background(if (sigue) p.border else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(24.dp))
                            .border(1.dp, if (sigue) p.border else p.borderStrong, RoundedCornerShape(24.dp))
                            .clickableSinOnda { dev.moros.onix.data.ArtistasSeguidos.alternar(context, nombre, pagina?.canal ?: artista.canal) }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        OnixText(if (sigue) "Siguiendo" else "Seguir", size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    ControlSlot(onClick = { if (songs.isNotEmpty()) onPlay(songs.shuffled(), 0) }) {
                        Icon(Icons.Filled.Shuffle, "Aleatorio", tint = if (songs.isNotEmpty()) p.textPrimary else p.textSecondary.copy(alpha = 0.5f))
                    }
                    PlayButton(playing = false, size = 56, onClick = { if (songs.isNotEmpty()) onPlay(songs, 0) })
                }
                Spacer(Modifier.height(o.space(2)))
            }

            if (vista == null) {
                item(key = "cargando") { Column { repeat(5) { SiluetaResultado() } } }
            } else if (canciones.isEmpty()) {
                item(key = "vacio") {
                    OnixText("No encontré su música", size = o.text(15), color = p.textSecondary, modifier = Modifier.fillMaxWidth().padding(vertical = o.space(4)))
                }
            } else {
                item(key = "t-canciones") { Seccion("Canciones", null) }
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
                if (canciones.size > 5) item(key = "ver-todas") {
                    OnixText(
                        "Ver todas (${canciones.size})", size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).clickableSinOnda {
                            onVerTodas(Mix("rec:$nombre", nombre, "Sus canciones", songs))
                        },
                    )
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
                        Seccion("Los fans también escuchan", null)
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(parecidos, key = { it.canal }) { a ->
                                CirculoArtista(ArtistaRecomendado(a.nombre, a.canal, emptyList())) { onAbrirArtista(a) }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 8.dp, top = 4.dp)) {
            BotonFlotante(Icons.AutoMirrored.Filled.ArrowBack, "Volver", solido = false, onClick = onBack)
        }
    }
}

/** Álbumes o sencillos en fila: portada, nombre y año. */
@Composable
private fun CarruselListas(titulo: String, listas: List<ListaYt>, onAbrir: (ListaYt) -> Unit) {
    Column {
        Seccion(titulo, null)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(listas, key = { it.album ?: it.id }) { l ->
                TarjetaLista(l.copy(autor = l.anio ?: ""), Modifier.width(152.dp)) { onAbrir(l) }
            }
        }
    }
}
