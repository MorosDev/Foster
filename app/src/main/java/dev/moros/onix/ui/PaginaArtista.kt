package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistasDe
import dev.moros.onix.data.normalTexto
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.biblioteca

/*
 * Lo que comparten las dos páginas de un artista (la de YouTube Music y la tuya, sin internet): foto a sangre de 320
 * con el nombre en grande, Seguir + aleatorio + play, títulos de sección y una barra arriba que se vuelve sólida.
 */

internal val ALTO_FOTO_ARTISTA = 320.dp

/** Foto a sangre que se funde con el fondo y el nombre encima. Sin foto: la portada de una canción suya o su inicial. */
@Composable
internal fun FotoArtistaGrande(nombre: String, foto: ImageBitmap?, respaldo: Song?) {
    val o = Onix.current
    val p = o.palette
    val local = rememberArtwork(if (foto == null) respaldo?.uri else null, ALTO_FOTO_ARTISTA)
    val imagen = foto ?: local
    Box(Modifier.fillMaxWidth().height(ALTO_FOTO_ARTISTA).background(p.surface)) {
        if (imagen == null) {
            OnixText(dev.moros.onix.data.inicial(nombre), size = 72.sp, color = p.textSecondary, weight = FontWeight.Medium, modifier = Modifier.align(Alignment.Center))
        }
        ImagenSuave(imagen, Modifier.fillMaxSize(), nombre)
        Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))))
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.6f).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, p.background))))
        OnixText(
            nombre, size = 40.sp, color = p.textPrimary, weight = FontWeight.ExtraBold, maxLines = 2, align = TextAlign.Start,
            letterSpacing = (-1).sp, numerosFijos = false,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
    }
}

/** Seguir a la izquierda; radio (si hay), aleatorio y play a la derecha. */
@Composable
internal fun AccionesArtista(
    sigue: Boolean,
    onSeguir: () -> Unit,
    onRadio: (() -> Unit)?,
    onAleatorio: (() -> Unit)?,
    onPlay: (() -> Unit)?,
) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PildoraSeguir(sigue, onSeguir)
        Spacer(Modifier.weight(1f))
        if (onRadio != null) {
            BotonGrisArtista(Icons.Outlined.Radio, "Radio", onRadio)
            Spacer(Modifier.width(8.dp))
        }
        BotonGrisArtista(IconosBib.aleatorio, "Aleatorio", onAleatorio)
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(if (onPlay != null) Color.White else e.lineaSuave)
                .then(if (onPlay != null) Modifier.tocableHundido(onPlay, 0.9f) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Icon(IconosBib.play, "Reproducir", tint = Color(0xFF151417), modifier = Modifier.size(24.dp)) }
    }
}

@Composable
internal fun BotonGrisArtista(icono: ImageVector, descripcion: String, onClick: (() -> Unit)?) {
    val o = Onix.current
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(o.biblioteca.lineaSuave)
            .then(if (onClick != null) Modifier.tocableHundido(onClick, 0.9f) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, descripcion, tint = if (onClick != null) o.palette.textPrimary else o.palette.textSecondary, modifier = Modifier.size(20.dp))
    }
}

/** Título de una sección de la página (20, negritas). */
@Composable
internal fun TituloArtista(texto: String) {
    OnixText(
        texto, size = 20.sp, color = Onix.current.palette.textPrimary, weight = FontWeight.Bold, align = TextAlign.Start,
        numerosFijos = false, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** Un renglón que lleva a otro lado (la otra página del artista): ícono, dos textos y flecha. */
@Composable
internal fun RenglonIr(titulo: String, sub: String, izquierda: @Composable () -> Unit, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(64.dp).clip(RoundedCornerShape(8.dp))
            .tocableHundido(onClick, hundir = 0.98f).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        izquierda()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = 15.sp, color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(sub, size = 13.sp, color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        Icon(IconosBib.adelante, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
    }
}

/** Botón ancho con borde ("Ver todas sus canciones · 312"). */
@Composable
internal fun BotonAncho(texto: String, onClick: () -> Unit) {
    val o = Onix.current
    val forma = RoundedCornerShape(24.dp)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp).clip(forma)
            .border(1.dp, o.biblioteca.linea, forma).tocableHundido(onClick, 0.97f),
        contentAlignment = Alignment.Center,
    ) { OnixText(texto, size = 14.sp, color = o.palette.textPrimary, weight = FontWeight.SemiBold, numerosFijos = false) }
}

/** La barra de arriba: transparente sobre la foto; sólida y con el nombre cuando la foto ya se fue. */
@Composable
internal fun BarraArtista(nombre: String, lista: LazyListState, onBack: () -> Unit) {
    val limite = with(LocalDensity.current) { (ALTO_FOTO_ARTISTA - 72.dp).roundToPx() }
    val encogida by remember(lista) { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > limite } }
    Box(Modifier.background(if (encogida) Onix.current.palette.background else Color.Transparent).windowInsetsPadding(WindowInsets.statusBars)) {
        BarraInterior(nombre, encogida, onBack, onBuscar = null)
    }
}

// ---------- La tuya: sin internet, con tus canciones ----------

private enum class OrdenSuyas(val nombre: String) { MAS("Más escuchadas"), RECIENTES("Recientes"), AZ("A–Z") }

/** Las canciones de tu celular en las que sale [nombre] (también en colaboraciones). */
internal fun cancionesDelArtista(biblioteca: List<Song>, nombre: String): List<Song> {
    val clave = normalTexto(nombre)
    return biblioteca.filter { s -> artistasDe(s.artist).any { normalTexto(it) == clave } }
}

/**
 * La página de un artista con TU música: funciona sin internet. Foto (la guardada de internet o la portada de una
 * canción suya), lo que más le pones, sus álbumes que tienes y todas tus canciones suyas con su orden.
 */
@Composable
internal fun ArtistaLocalScreen(
    nombre: String,
    biblioteca: List<Song>,
    player: PlayerState,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onSongMenu: (Song) -> Unit,
    onVerEnInternet: (() -> Unit)?,
) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    val suyas = remember(biblioteca, nombre) { cancionesDelArtista(biblioteca, nombre) }
    val escuchas = dev.moros.onix.data.PlayLog.enMemoria
    // Veces que sonó cada una (escuchas de verdad: 30 s o completa) y tiempo total oído.
    val (veces, oidoMs) = remember(suyas, escuchas) {
        val ids = suyas.map { it.id }.toHashSet()
        val v = HashMap<Long, Int>()
        var ms = 0L
        escuchas.orEmpty().forEach { e ->
            if (e.id in ids) {
                ms += e.escuchadoMs
                if (e.completa || e.escuchadoMs >= 30_000) v[e.id] = (v[e.id] ?: 0) + 1
            }
        }
        v to ms
    }
    var orden by remember { mutableStateOf(OrdenSuyas.MAS) }
    val ordenadas = remember(suyas, veces, orden) {
        when (orden) {
            OrdenSuyas.MAS -> suyas.sortedWith(compareByDescending<Song> { veces[it.id] ?: 0 }.thenBy { normalizar(it.title) })
            OrdenSuyas.RECIENTES -> suyas.sortedByDescending { it.dateAdded }
            OrdenSuyas.AZ -> suyas.sortedBy { normalizar(it.title) }
        }
    }
    val top = remember(suyas, veces) { suyas.filter { (veces[it.id] ?: 0) > 0 }.sortedByDescending { veces[it.id] ?: 0 }.take(5) }
    val albumes = remember(suyas) { agrupar(suyas, false).filter { it.canciones.size >= 2 } }
    val foto = rememberImagenRemota(dev.moros.onix.grimorio.rememberFotoDelArtista(nombre), grande = true)
    remember { dev.moros.onix.data.ArtistasSeguidos.cargar(context) }
    val sigue = dev.moros.onix.data.ArtistasSeguidos.sigue(nombre)
    val canal = dev.moros.onix.data.ArtistasSeguidos.lista.firstOrNull { normalTexto(it.nombre) == normalTexto(nombre) }?.canal.orEmpty()
    val lista = rememberLazyListState()
    val actual = player.song

    Box(Modifier.fillMaxSize().background(p.background).clickableSinOnda {}) {
        LazyColumn(state = lista, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalEspacioMini.current)) {
            item(key = "foto") { FotoArtistaGrande(nombre, foto, suyas.firstOrNull()) }
            item(key = "datos") {
                Column {
                    OnixText(
                        listOf(cuantas(suyas.size) + " tuyas", horasOidas(oidoMs).let { if (it.isEmpty()) "" else "$it escuchadas" })
                            .filter { it.isNotEmpty() }.joinToString(" · "),
                        size = 14.sp, color = p.textSecondary, align = TextAlign.Start, numerosFijos = false,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    AccionesArtista(
                        sigue,
                        onSeguir = { dev.moros.onix.data.ArtistasSeguidos.alternar(context, nombre, canal) },
                        onRadio = null,
                        onAleatorio = if (suyas.isEmpty()) null else ({ onPlay(suyas.shuffled(), 0) }),
                        onPlay = if (ordenadas.isEmpty()) null else ({ onPlay(ordenadas, 0) }),
                    )
                    if (onVerEnInternet != null) {
                        Spacer(Modifier.height(8.dp))
                        RenglonIr("Toda su música", "Sus canciones, álbumes y sencillos en internet", izquierda = {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(o.biblioteca.lineaSuave), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Language, null, tint = p.textPrimary, modifier = Modifier.size(22.dp))
                            }
                        }, onClick = onVerEnInternet)
                    }
                }
            }
            if (top.size >= 2) {
                item(key = "t-top") { TituloArtista("Lo que más le pones") }
                itemsIndexed(top, key = { _, s -> "top-" + s.id }) { _, s ->
                    Box(Modifier.padding(horizontal = 8.dp)) {
                        FilaCancionBib(
                            s, isCurrent = actual?.id == s.id, isPlaying = player.isPlaying, tarjeta = false,
                            onClick = { onPlay(top, top.indexOf(s)) }, onLongClick = { onSongMenu(s) },
                            derecha = {
                                val n = veces[s.id] ?: 0
                                OnixText(if (n == 1) "1 vez" else "$n veces", size = 13.sp, color = p.textSecondary, numerosFijos = false)
                            },
                        )
                    }
                }
            }
            if (albumes.isNotEmpty()) item(key = "albumes") {
                Column {
                    TituloArtista("Sus álbumes que tienes")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(albumes, key = { "al-" + it.nombre }) { g -> CeldaAlbum(g, Modifier.width(144.dp)) { onPlay(g.canciones, 0) } }
                    }
                }
            }
            item(key = "t-todas") {
                Column {
                    TituloArtista("Tus canciones · ${suyas.size}")
                    Box(Modifier.padding(horizontal = 8.dp)) { PildorasOrden(OrdenSuyas.entries, orden, { it.nombre }, { orden = it }) }
                }
            }
            itemsIndexed(ordenadas, key = { _, s -> "s-" + s.id }) { i, s ->
                Box(Modifier.padding(horizontal = 8.dp)) {
                    FilaCancionBib(
                        s, isCurrent = actual?.id == s.id, isPlaying = player.isPlaying, tarjeta = false,
                        onClick = { onPlay(ordenadas, i) }, onLongClick = { onSongMenu(s) }, conMenu = true,
                    )
                }
            }
        }
        BarraArtista(nombre, lista, onBack)
    }
}
