package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Estadisticas
import dev.moros.onix.data.Periodo
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Resumen
import dev.moros.onix.data.Song
import dev.moros.onix.data.TopCancion
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.conInternet
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.normalTexto
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Tus estadísticas con el diseño de Ajustes: periodo arriba, cuatro cifras, la racha, lo que más pones (con portadas
 * y fotos de artista), tus horas y lo nuevo. Los datos se calculan de fondo para que la página entre sin trabarse.
 */
@Composable
internal fun EstadisticasNuevas(
    porId: Map<Long, Song>,
    onPlay: (List<Song>, Int) -> Unit,
    onArtista: (String) -> Unit,
    onBack: () -> Unit,
) {
    val e = Onix.inicio
    val context = LocalContext.current
    var periodo by rememberSaveable { mutableStateOf(Periodo.MES) }
    val registro by produceState<List<Escucha>?>(null) { value = PlayLog(context).all() }
    val resumen by produceState<Resumen?>(null, registro, periodo) {
        value = null
        val r = registro ?: return@produceState
        value = withContext(Dispatchers.Default) { Estadisticas.resumen(r, periodo) }
    }
    val canciones = remember(registro, porId) { registro?.let { conInternet(it, porId) } ?: porId }
    // Tus archivos por canción y por artista: para encontrar la portada aunque el top la tenga con otro id.
    val tuyasPorClave = remember(porId) {
        porId.values.filter { !it.esRemota }.associateBy { normalTexto(it.title) + "|" + normalTexto(artistaPrincipal(it.artist)) }
    }
    val tuyasPorArtista = remember(porId) {
        porId.values.filter { !it.esRemota }.groupBy { normalTexto(artistaPrincipal(it.artist)) }.mapValues { it.value.first() }
    }

    val entrada = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entrada.animateTo(1f, tween(250, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
    BackHandler(onBack = onBack)
    ConLetraElegida {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = entrada.value
                translationX = (1f - entrada.value) * 32.dp.toPx()
            }.background(e.fondo).clickableSinOnda {},
        ) {
            PaginaAjuste("Tus estadísticas", onAtras = onBack) {
                Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                    Seg(Periodo.entries.map { it to it.corto }, periodo) { periodo = it }
                }
                val r = resumen
                when {
                    r == null -> Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(2) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                repeat(2) { Silueta(Modifier.weight(1f).height(88.dp), RoundedCornerShape(16.dp)) }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Silueta(Modifier.fillMaxWidth().height(320.dp), RoundedCornerShape(16.dp))
                    }
                    r.ms == 0L -> Caja {
                        OnixText(
                            if (periodo == Periodo.SIEMPRE) "Aún no hay escuchas." else "Aún no hay escuchas en este periodo.",
                            size = Onix.current.text(14), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> Contenido(
                        r = r,
                        cancionDe = { t -> resolverTop(t, canciones, tuyasPorClave) },
                        cancionDeArtista = { nombre -> tuyasPorArtista[normalTexto(nombre)] },
                        onPlay = onPlay,
                        onArtista = onArtista,
                    )
                }
            }
        }
    }
}

/**
 * La canción de un lugar del top: por su id, si no por título y artista entre tus archivos (la oíste de internet y
 * luego la bajaste) y, al final, la de internet tal como sonó.
 */
private fun resolverTop(t: TopCancion, canciones: Map<Long, Song>, tuyas: Map<String, Song>): Song? =
    canciones[t.id]
        ?: tuyas[normalTexto(t.titulo) + "|" + normalTexto(artistaPrincipal(t.artista))]
        ?: t.escucha.comoGuardada()?.let { Remotas.registrar(it) }

@Composable
private fun Contenido(
    r: Resumen,
    cancionDe: (TopCancion) -> Song?,
    cancionDeArtista: (String) -> Song?,
    onPlay: (List<Song>, Int) -> Unit,
    onArtista: (String) -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cifra(Estadisticas.duracion(r.ms), "escuchado", Modifier.weight(1f))
            Cifra("${r.escuchas}", if (r.escuchas == 1) "escucha" else "escuchas", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cifra("${r.canciones}", if (r.canciones == 1) "canción distinta" else "canciones distintas", Modifier.weight(1f))
            Cifra("${r.artistas}", if (r.artistas == 1) "artista" else "artistas", Modifier.weight(1f))
        }
    }
    OnixText(
        when {
            r.racha == 0 -> "Sin racha ahora · tu mejor: ${dias(r.mejorRacha)}"
            r.racha >= r.mejorRacha -> "Racha de ${dias(r.racha)} seguidos · tu mejor racha"
            else -> "Racha de ${dias(r.racha)} seguidos · tu mejor: ${dias(r.mejorRacha)}"
        },
        size = o.text(13), color = e.tenue, align = TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    )

    if (r.topCanciones.isNotEmpty()) {
        Sec("Canciones que más pones")
        val filas = r.topCanciones.map { it to cancionDe(it) }
        val lista = filas.mapNotNull { it.second }
        Grupo {
            filas.forEachIndexed { i, (t, song) ->
                if (i > 0) Separador(conIcono = false)
                FilaTop(
                    lugar = i + 1,
                    titulo = song?.title ?: t.titulo,
                    sub = listOf(song?.artist ?: t.artista, veces(t.veces)).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = song?.let { s -> { onPlay(lista, lista.indexOf(s).coerceAtLeast(0)) } },
                ) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(e.linea), contentAlignment = Alignment.Center) {
                        if (song != null) ArtThumb(song, 48.dp) else PortadaDeEscucha(t)
                    }
                }
            }
        }
    }

    if (r.topArtistas.isNotEmpty()) {
        Sec("Artistas que más pones")
        Grupo {
            r.topArtistas.forEachIndexed { i, a ->
                if (i > 0) Separador(conIcono = false)
                FilaTop(
                    lugar = i + 1,
                    titulo = a.nombre,
                    sub = "${veces(a.veces)} · ${Estadisticas.duracion(a.ms)}",
                    onClick = { onArtista(a.nombre) },
                ) { CaraDeArtista(a.nombre, cancionDeArtista(a.nombre)) }
            }
        }
    }

    Sec("A qué hora escuchas")
    Caja { Horas(r.porHora) }

    Sec("Descubrimientos")
    Caja {
        OnixText(
            when (r.nuevas) {
                0 -> "Ninguna canción nueva en este periodo."
                1 -> "1 canción que escuchaste por primera vez" + if (r.nuevasDeInternet == 1) " (de internet)." else "."
                else -> "${r.nuevas} canciones que escuchaste por primera vez" +
                    if (r.nuevasDeInternet > 0) ", ${r.nuevasDeInternet} de internet." else "."
            },
            size = o.text(14), color = e.texto, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Cifra(valor: String, etiqueta: String, modifier: Modifier) {
    val e = Onix.inicio
    Column(modifier.tarjeta(RoundedCornerShape(16.dp)).padding(16.dp)) {
        OnixText(valor, size = Onix.current.text(24), color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp,
            align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        OnixText(etiqueta, size = Onix.current.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
    }
}

/** Un renglón del top: lugar, imagen de 48, nombre y detalle (64 de alto, como las filas de la Biblioteca). */
@Composable
private fun FilaTop(lugar: Int, titulo: String, sub: String, onClick: (() -> Unit)?, imagen: @Composable () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Row(
        Modifier.fillMaxWidth().height(64.dp).then(if (onClick != null) Modifier.clickableSinOnda(onClick) else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnixText("$lugar", size = o.text(14), color = e.tenue, weight = FontWeight.SemiBold, modifier = Modifier.width(16.dp))
        Spacer(Modifier.width(8.dp))
        imagen()
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
            OnixText(sub, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Sin la canción a la mano: la portada con la que sonó (las de internet la guardan) o su inicial. */
@Composable
private fun PortadaDeEscucha(t: TopCancion) {
    val foto = rememberImagenRemota(t.escucha.portada)
    if (foto == null) OnixText(dev.moros.onix.data.inicial(t.titulo), size = Onix.current.text(18), color = Onix.inicio.tenue, weight = FontWeight.Medium)
    ImagenSuave(foto, Modifier.fillMaxSize())
}

/** La foto del artista; mientras llega (o si no hay), la portada de una canción suya y, al final, su inicial. */
@Composable
private fun CaraDeArtista(nombre: String, suya: Song?) {
    val e = Onix.inicio
    val foto = rememberImagenRemota(dev.moros.onix.grimorio.rememberFotoDelArtista(nombre))
    Box(Modifier.size(48.dp).clip(CircleShape).background(e.linea), contentAlignment = Alignment.Center) {
        when {
            foto != null -> ImagenSuave(foto, Modifier.fillMaxSize(), nombre)
            suya != null -> ArtThumb(suya, 48.dp, round = true)
            else -> OnixText(dev.moros.onix.data.inicial(nombre), size = Onix.current.text(18), color = e.tenue, weight = FontWeight.Medium)
        }
    }
}

/** 24 barritas (una por hora); la hora en que más escuchas, en blanco. */
@Composable
private fun Horas(porHora: LongArray) {
    val e = Onix.inicio
    val o = Onix.current
    val max = porHora.maxOrNull()?.takeIf { it > 0 } ?: 1L
    val pico = porHora.indices.maxByOrNull { porHora[it] } ?: 0
    Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        porHora.forEachIndexed { h, min ->
            val alto = (min.toFloat() / max).coerceIn(0.03f, 1f)
            Box(Modifier.weight(1f).fillMaxHeight(alto).background(if (h == pico) e.texto else e.tenue.copy(alpha = 0.35f), RoundedCornerShape(2.dp)))
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth()) {
        listOf("0", "6", "12", "18").forEach { OnixText(it, size = o.text(11), color = e.tenue, align = TextAlign.Start, modifier = Modifier.weight(1f)) }
    }
    NotaA("Escuchas más alrededor de las $pico:00.")
}

private fun veces(n: Int) = if (n == 1) "1 vez" else "$n veces"
private fun dias(n: Int) = if (n == 1) "1 día" else "$n días"
