package dev.moros.onix.grimorio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.Song
import dev.moros.onix.data.esRemota
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.ArtThumb
import dev.moros.onix.ui.ImagenSuave
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.tocableHundido
import dev.moros.onix.ui.toqueSinOnda
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM yyyy", Locale("es", "MX"))

private fun diaDe(pl: Playlist): LocalDate? = pl.grimorio?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/**
 * Una página del Grimorio guardada, en la lista de la Biblioteca, con su propio diseño: tarjeta con el arte del
 * mes y velo, la foto del artista del día en un círculo vino, "GRIMORIO", el número en gótica, la fecha y cuántas.
 */
@Composable
fun FilaGrimorioGuardada(pl: Playlist, cuantas: Int, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val dia = diaDe(pl) ?: LocalDate.now()
    val pagina = Grimorio.paginas.value.firstOrNull { it.fecha == pl.grimorio }
    val artista = remember(pagina) { pagina?.let { artistaDelDia(it) } }
    val foto = dev.moros.onix.data.rememberImagenRemota(rememberFotoDelArtista(artista))
    val fondo = remember(pl.grimorio) { ArteGrimorio.paginas(context, dia) }
    val forma = RoundedCornerShape(20.dp)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).height(88.dp).clip(forma)
            .border(1.dp, ColoresGrimorio.vinoBorde, forma).toqueSinOnda(onClick, onLongClick),
    ) {
        PinturaGrimorio(fondo, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(ColoresGrimorio.fondo.copy(alpha = 0.94f), ColoresGrimorio.fondo.copy(alpha = 0.8f), ColoresGrimorio.fondo.copy(alpha = 0.4f)))))
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).border(1.5.dp, ColoresGrimorio.vino, CircleShape).background(ColoresGrimorio.superficie)) {
                ImagenSuave(foto, Modifier.fillMaxSize(), artista)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                OnixText("GRIMORIO", size = 10.sp, color = ColoresGrimorio.tenue, letterSpacing = 4.sp, align = TextAlign.Start)
                Row(verticalAlignment = Alignment.Bottom) {
                    OnixText("${dia.dayOfYear}", size = 28.sp, color = ColoresGrimorio.texto, fontOverride = ImFellEnglish, align = TextAlign.Start)
                    Spacer(Modifier.width(8.dp))
                    OnixText(dia.format(FECHA), size = 13.sp, color = ColoresGrimorio.texto, align = TextAlign.Start, modifier = Modifier.padding(bottom = 4.dp))
                }
                OnixText("$cuantas canciones" + (artista?.let { " · $it" } ?: ""), size = 12.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = ColoresGrimorio.tenue)
        }
    }
}

/** En la cuadrícula de la Biblioteca: cuadro con el arte del mes, el número en gótica y la fecha. */
@Composable
fun CuadroGrimorioGuardado(pl: Playlist, cuantas: Int, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val dia = diaDe(pl) ?: LocalDate.now()
    val fondo = remember(pl.grimorio) { ArteGrimorio.paginas(context, dia) }
    val forma = RoundedCornerShape(12.dp)
    Column(Modifier.toqueSinOnda(onClick, onLongClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(forma).border(1.dp, ColoresGrimorio.vinoBorde, forma), contentAlignment = Alignment.Center) {
            PinturaGrimorio(fondo, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(ColoresGrimorio.fondo.copy(alpha = 0.6f)))
            DecoracionDeCarta(dia, Modifier.fillMaxSize())
            OnixText("${dia.dayOfYear}", size = 44.sp, color = ColoresGrimorio.texto, fontOverride = ImFellEnglish)
        }
        Spacer(Modifier.height(6.dp))
        OnixText("Grimorio · ${dia.dayOfYear}", size = 14.sp, color = ColoresGrimorio.texto, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        OnixText("$cuantas canciones", size = 12.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Una página del Grimorio guardada, abierta desde la Biblioteca: fondo del mes, la foto del artista
 * del día con su marco, el número en gótica, sus canciones con números romanos y botones vino. Suena como página del
 * Grimorio (con su reproductor). No se edita: ⋮ solo para quitarla de tu biblioteca.
 */
@Composable
fun PlaylistGrimorioScreen(
    pl: Playlist,
    canciones: List<Song>,
    player: PlayerState,
    /** Lo que suena es esta página (el play de la cabecera pausa/sigue). */
    sonandoAqui: Boolean,
    faltan: Int,
    onBack: () -> Unit,
    onMenu: () -> Unit,
    onPlay: (lista: List<Song>, inicio: Int, aleatorio: Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onCompartir: () -> Unit,
    onDescargar: () -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    dev.moros.onix.theme.IconosDelSistemaClaros()
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val dia = diaDe(pl) ?: LocalDate.now()
    val pagina = Grimorio.paginas.value.firstOrNull { it.fecha == pl.grimorio }
    val artista = remember(pagina) { pagina?.let { artistaDelDia(it) } }
    val foto = dev.moros.onix.data.rememberImagenRemota(rememberFotoDelArtista(artista), grande = true)
    val fondo = remember(pl.grimorio) { ArteGrimorio.paginas(context, dia) }
    val minutos = (canciones.sumOf { it.durationMs } / 60_000).toInt()
    val lista = rememberLazyListState()
    val desplazado = { if (lista.firstVisibleItemIndex == 0) lista.firstVisibleItemScrollOffset.toFloat() else 100_000f }

    Box(Modifier.fillMaxSize().background(ColoresGrimorio.fondo).clickableSinOnda {}) {
        PinturaGrimorio(fondo, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ColoresGrimorio.velo.copy(alpha = 0.6f), ColoresGrimorio.velo.copy(alpha = 0.7f), ColoresGrimorio.velo.copy(alpha = 0.8f)))))
        LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = dev.moros.onix.ui.LocalEspacioMini.current)) {
            item(key = "cabecera") {
                Box(Modifier.fillMaxWidth().height(400.dp).clipToBounds()) {
                    // La foto del artista del día se queda atrás al bajar y se oscurece (como las playlists).
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val d = desplazado().coerceIn(0f, size.height)
                            translationY = d * 0.5f
                            alpha = (1f - d / size.height * 1.1f).coerceIn(0f, 1f)
                        },
                    ) {
                        PinturaGrimorio(ArteGrimorio.mes(dia), Modifier.fillMaxSize())
                        ImagenSuave(foto, Modifier.fillMaxSize(), artista)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ColoresGrimorio.negro.copy(alpha = 0.7f), 0.3f to ColoresGrimorio.negro.copy(alpha = 0.08f), 0.62f to ColoresGrimorio.negro.copy(alpha = 0.2f), 1f to ColoresGrimorio.velo.copy(alpha = 0.95f))))
                        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to ColoresGrimorio.negro.copy(alpha = 0.6f), 0.2f to Color.Transparent, 0.8f to Color.Transparent, 1f to ColoresGrimorio.negro.copy(alpha = 0.6f))))
                    }
                    Column(
                        Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = 24.dp, bottom = 24.dp).graphicsLayer {
                            val d = desplazado().coerceAtLeast(0f)
                            alpha = (1f - d / 500f).coerceIn(0f, 1f)
                            translationY = -d * 0.15f
                        },
                    ) {
                        OnixText("GRIMORIO · PÁGINA GUARDADA", size = 11.sp, color = ColoresGrimorio.tenue, letterSpacing = 3.sp, align = TextAlign.Start)
                        OnixText("${dia.dayOfYear}", size = 88.sp, color = ColoresGrimorio.texto, fontOverride = ImFellEnglish, align = TextAlign.Start)
                        OnixText(dia.format(FECHA), size = 15.sp, color = ColoresGrimorio.texto, align = TextAlign.Start)
                        OnixText(
                            "${canciones.size} canciones · " + (if (minutos >= 60) "${minutos / 60} h ${minutos % 60} min" else "$minutos min") + (artista?.let { " · $it" } ?: ""),
                            size = 13.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start,
                        )
                    }
                }
            }
            item(key = "botones") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (faltan > 0) BotonSello(Icons.Outlined.Download, "Descargar las que faltan", onDescargar)
                    Spacer(Modifier.weight(1f))
                    BotonSello(Icons.Outlined.Shuffle, "Aleatorio") { if (canciones.isNotEmpty()) onPlay(canciones, canciones.indices.random(), true) }
                    Spacer(Modifier.width(16.dp))
                    BotonSello(Icons.Outlined.Share, "Compartir", onCompartir)
                    Spacer(Modifier.width(16.dp))
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(ColoresGrimorio.vinoProfundo).border(1.5.dp, ColoresGrimorio.vinoMedio, CircleShape)
                            .tocableHundido({ if (sonandoAqui) onTogglePlay() else if (canciones.isNotEmpty()) onPlay(canciones, 0, false) }, 0.9f),
                        contentAlignment = Alignment.Center,
                    ) {
                        val pausa = sonandoAqui && player.isPlaying
                        Icon(if (pausa) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (pausa) "Pausa" else "Reproducir", tint = ColoresGrimorio.texto, modifier = Modifier.size(30.dp))
                    }
                }
            }
            itemsIndexed(canciones, key = { i, s -> "${s.id}-$i" }) { i, s ->
                val suena = sonandoAqui && player.song?.id == s.id
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(64.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (suena) ColoresGrimorio.vino.copy(alpha = 0.22f) else Color.Transparent)
                        .toqueSinOnda({ onPlay(canciones, i, false) }, { onSongMenu(s) }).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OnixText(romano(i + 1).lowercase(), size = 18.sp, color = if (suena) ColoresGrimorio.progreso else ColoresGrimorio.romano, fontOverride = ImFellEnglish, modifier = Modifier.width(40.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).border(1.dp, ColoresGrimorio.linea, RoundedCornerShape(6.dp))) { ArtThumb(s, 44.dp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f).graphicsLayer { alpha = if (s.esRemota && !dev.moros.onix.data.EstadoRed.hay.value) 0.4f else 1f }) {
                        OnixText(s.title, size = 14.sp, color = ColoresGrimorio.texto, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                        OnixText(s.artist.split(", ").distinctBy { it.lowercase() }.joinToString(", "), size = 12.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item(key = "fin") { Spacer(Modifier.height(24.dp)) }
        }
        // Barra de arriba: aparece poco a poco al bajar, con el nombre.
        Row(
            Modifier.fillMaxWidth().drawBehind {
                val f = ((desplazado() - 200f) / 300f).coerceIn(0f, 1f)
                drawRect(ColoresGrimorio.fondo.copy(alpha = f))
            }.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).tocableHundido(onBack, 0.85f), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = ColoresGrimorio.texto)
            }
            OnixText(
                "Grimorio · ${dia.dayOfYear}", size = 16.sp, color = ColoresGrimorio.texto, weight = FontWeight.SemiBold, align = TextAlign.Start,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).graphicsLayer { alpha = ((desplazado() - 260f) / 200f).coerceIn(0f, 1f) },
            )
            Box(Modifier.size(48.dp).tocableHundido(onMenu, 0.85f), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MoreVert, "Menú", tint = ColoresGrimorio.texto)
            }
        }
    }
}

@Composable
private fun BotonSello(icono: ImageVector, etiqueta: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(ColoresGrimorio.fondo.copy(alpha = 0.5f)).border(1.dp, ColoresGrimorio.vinoBorde, CircleShape).tocableHundido(onClick, 0.88f),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, etiqueta, tint = ColoresGrimorio.icono, modifier = Modifier.size(20.dp)) }
}
