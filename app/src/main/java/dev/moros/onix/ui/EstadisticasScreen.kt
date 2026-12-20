package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.DeCancion
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Estadisticas
import dev.moros.onix.data.Periodo
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Resumen
import dev.moros.onix.data.Song
import dev.moros.onix.data.conInternet
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tus estadísticas (desde el perfil o el ⋮): tiempo, escuchas, canciones y artistas del periodo, racha, top 5 de
 * canciones y de artistas, a qué hora escuchas y cuántas canciones nuevas. Sobrio: texto neutro, sin rojo.
 */
@Composable
fun EstadisticasScreen(
    porId: Map<Long, Song>,
    onPlay: (List<Song>, Int) -> Unit,
    onArtista: (String) -> Unit,
    onBack: () -> Unit,
    /** Dentro del Grimorio se queda con su tema y su fondo; fuera, con el diseño de Ajustes. */
    grimorio: Boolean = false,
) {
    if (!grimorio) { EstadisticasNuevas(porId, onPlay, onArtista, onBack); return }
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    var periodo by rememberSaveable { mutableStateOf(Periodo.MES) }
    val registro by produceState<List<Escucha>?>(null) { value = PlayLog(context).all() }
    val resumen by produceState<Resumen?>(null, registro, periodo) {
        val r = registro ?: return@produceState
        value = withContext(Dispatchers.Default) { Estadisticas.resumen(r, periodo) }
    }
    // Las canciones del top como Song (las de internet también, para poder tocarlas).
    val canciones = remember(registro, porId) { registro?.let { conInternet(it, porId) } ?: porId }

    Box(Modifier.fillMaxSize().background(p.background).clickableSinOnda {}) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = o.space(1), vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ControlSlot(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = p.textPrimary) }
                Spacer(Modifier.width(8.dp))
                OnixText("Estadísticas", size = o.text(20), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start)
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(top = 16.dp, bottom = 32.dp),
            ) {
                Opciones(Periodo.entries.map { it to it.corto }, periodo) { periodo = it }
                Spacer(Modifier.height(24.dp))
                val r = resumen
                when {
                    r == null -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        repeat(3) { Silueta(Modifier.fillMaxWidth().height(72.dp)) }
                    }
                    r.ms == 0L -> OnixText(
                        if (periodo == Periodo.SIEMPRE) "Aún no hay escuchas." else "Aún no hay escuchas en este periodo.",
                        size = o.text(14), color = p.textSecondary, modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    )
                    else -> Contenido(r, canciones, onPlay, onArtista)
                }
            }
        }
    }
}

@Composable
private fun Contenido(r: Resumen, canciones: Map<Long, Song>, onPlay: (List<Song>, Int) -> Unit, onArtista: (String) -> Unit) {
    val o = Onix.current
    val p = o.palette
    // Los cuatro números grandes (2×2).
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Numero(Estadisticas.duracion(r.ms), "escuchado", Modifier.weight(1f))
        Numero("${r.escuchas}", if (r.escuchas == 1) "escucha" else "escuchas", Modifier.weight(1f))
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Numero("${r.canciones}", if (r.canciones == 1) "canción distinta" else "canciones distintas", Modifier.weight(1f))
        Numero("${r.artistas}", if (r.artistas == 1) "artista" else "artistas", Modifier.weight(1f))
    }
    Spacer(Modifier.height(16.dp))
    OnixText(
        when {
            r.racha == 0 -> "Sin racha ahora · tu mejor: ${dias(r.mejorRacha)}"
            r.racha >= r.mejorRacha -> "Racha: ${dias(r.racha)} seguidos · tu mejor racha"
            else -> "Racha: ${dias(r.racha)} seguidos · tu mejor: ${dias(r.mejorRacha)}"
        },
        size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
    )

    if (r.topCanciones.isNotEmpty()) {
        Spacer(Modifier.height(32.dp))
        Seccion("CANCIONES MÁS ESCUCHADAS")
        val lista = r.topCanciones.mapNotNull { canciones[it.id] }
        r.topCanciones.forEachIndexed { i, t ->
            val song = canciones[t.id]
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (song != null) Modifier.clickableSinOnda { onPlay(lista, lista.indexOf(song).coerceAtLeast(0)) } else Modifier)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnixText("${i + 1}", size = o.text(14), color = p.textSecondary, weight = FontWeight.Medium, modifier = Modifier.width(24.dp))
                Spacer(Modifier.width(8.dp))
                if (song != null) ArtThumb(song, 48.dp) else Box(Modifier.padding(0.dp).width(48.dp).height(48.dp).background(p.surface, RoundedCornerShape(o.coverRadius)))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    OnixText(song?.title ?: t.titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(2.dp))
                    OnixText(
                        listOf(song?.artist ?: t.artista, veces(t.veces)).filter { it.isNotBlank() }.joinToString(" · "),
                        size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    if (r.topArtistas.isNotEmpty()) {
        Spacer(Modifier.height(32.dp))
        Seccion("ARTISTAS MÁS ESCUCHADOS")
        r.topArtistas.forEachIndexed { i, a ->
            Row(
                Modifier.fillMaxWidth().clickableSinOnda { onArtista(a.nombre) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnixText("${i + 1}", size = o.text(14), color = p.textSecondary, weight = FontWeight.Medium, modifier = Modifier.width(24.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.width(48.dp).height(48.dp).background(p.surface, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                    OnixText(dev.moros.onix.data.inicial(a.nombre), size = o.text(18), color = p.textSecondary, weight = FontWeight.Medium)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    OnixText(a.nombre, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(2.dp))
                    OnixText("${veces(a.veces)} · ${Estadisticas.duracion(a.ms)}", size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }

    Spacer(Modifier.height(32.dp))
    Seccion("TUS HORAS")
    Horas(r.porHora)

    Spacer(Modifier.height(32.dp))
    Seccion("DESCUBRIMIENTOS")
    OnixText(
        when (r.nuevas) {
            0 -> "Ninguna canción nueva en este periodo."
            1 -> "1 canción que escuchaste por primera vez" + if (r.nuevasDeInternet == 1) " (de internet)." else "."
            else -> "${r.nuevas} canciones que escuchaste por primera vez" +
                if (r.nuevasDeInternet > 0) ", ${r.nuevasDeInternet} de internet." else "."
        },
        size = o.text(14), color = p.textPrimary, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth(),
    )
}

/** Un número grande con su etiqueta, en un recuadro fino. */
@Composable
private fun Numero(valor: String, etiqueta: String, modifier: Modifier) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.cardRadius)
    Column(modifier.border(1.dp, p.border, forma).background(p.surface, forma).padding(16.dp)) {
        OnixText(valor, size = o.text(22), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        OnixText(etiqueta, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}

/** 24 barritas tenues (una por hora); la hora en que más escuchas, en claro. */
@Composable
private fun Horas(porHora: LongArray) {
    val o = Onix.current
    val p = o.palette
    val max = porHora.maxOrNull()?.takeIf { it > 0 } ?: 1L
    val pico = porHora.indices.maxByOrNull { porHora[it] } ?: 0
    Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        porHora.forEachIndexed { h, min ->
            val alto = (min.toFloat() / max).coerceIn(0.03f, 1f)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(alto)
                    .background(if (h == pico) p.textPrimary else p.textSecondary.copy(alpha = 0.35f), RoundedCornerShape(2.dp)),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth()) {
        listOf("0", "6", "12", "18").forEach { OnixText(it, size = o.text(11), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f)) }
    }
    Spacer(Modifier.height(8.dp))
    OnixText("Escuchas más alrededor de las $pico:00.", size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
}

/** Las estadísticas de una canción (desde su menú). */
@Composable
fun EstadisticasCancionSheet(song: Song, onDismiss: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val datos by produceState<DeCancion?>(null, song.id) {
        val r = PlayLog(context).all()
        value = withContext(Dispatchers.Default) { Estadisticas.deCancion(r, song.id) }
    }
    val fecha = remember { SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es", "MX")) }
    OnixSheet(onDismiss = onDismiss) {
        TituloSeccion("ESTADÍSTICAS")
        OnixText(song.title, size = o.text(16), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        Spacer(Modifier.height(16.dp))
        val d = datos
        if (d == null) {
            Silueta(Modifier.fillMaxWidth().height(120.dp))
        } else if (d.veces == 0 && d.ms == 0L) {
            OnixText("Todavía no la has escuchado.", size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp))
        } else {
            Dato("Veces que sonó", veces(d.veces))
            Dato("Completas", "${d.completas}")
            Dato("Tiempo escuchado", Estadisticas.duracion(d.ms))
            d.primera?.let { Dato("Primera vez", fecha.format(Date(it))) }
            d.ultima?.let { Dato("Última vez", fecha.format(Date(it))) }
        }
    }
}

@Composable
private fun Dato(nombre: String, valor: String) {
    val o = Onix.current
    val p = o.palette
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        OnixText(nombre, size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
        OnixText(valor, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.End)
    }
}

private fun veces(n: Int) = if (n == 1) "1 vez" else "$n veces"
private fun dias(n: Int) = if (n == 1) "1 día" else "$n días"
