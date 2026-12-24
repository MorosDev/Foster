package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import java.util.Calendar

// ---------------------------------------------------------------------------------------------------------------------
// Datos: todo sale del registro de escuchas, calculado de fondo al entrar al Inicio.
// ---------------------------------------------------------------------------------------------------------------------

private const val DIA = 24 * 60 * 60 * 1000L

private fun cuenta(e: Escucha) = e.completa || e.escuchadoMs >= 30_000

/** La franja del día: madrugada (0–5), mañana (6–11), tarde (12–18) y noche (19–23). */
internal enum class Franja(val titulo: String, val desde: Int, val hasta: Int) {
    MADRUGADA("Para esta madrugada", 0, 5), MANANA("Para esta mañana", 6, 11), TARDE("Para esta tarde", 12, 18), NOCHE("Para esta noche", 19, 23);

    companion object {
        fun de(hora: Int) = entries.first { hora in it.desde..it.hasta }
        fun ahora() = de(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
    }
}

/** Lo que sueles poner a esta hora: lo más escuchado en esta franja en los últimos 60 días (cada canción, sus veces). */
internal fun deLaFranja(r: List<Escucha>, porId: Map<Long, Song>, franja: Franja, ahora: Long = System.currentTimeMillis()): List<Song> {
    val c = Calendar.getInstance()
    return r.asSequence().filter { ahora - it.inicio < 60 * DIA && cuenta(it) }
        .filter { c.timeInMillis = it.inicio; c.get(Calendar.HOUR_OF_DAY) in franja.desde..franja.hasta }
        .groupingBy { it.id }.eachCount().entries.filter { it.value >= 2 }
        .sortedByDescending { it.value }.mapNotNull { porId[it.key] }.take(5).toList()
}

/** Lo nuevo que te gustó: canciones que oíste por primera vez hace menos de 30 días y ya repetiste 3 veces o más. */
internal fun nuevoQueTeGusto(r: List<Escucha>, porId: Map<Long, Song>, ahora: Long = System.currentTimeMillis()): List<Pair<Song, Int>> {
    val primera = HashMap<Long, Long>()
    r.forEach { e -> if (e.inicio < (primera[e.id] ?: Long.MAX_VALUE)) primera[e.id] = e.inicio }
    return r.filter(::cuenta).groupingBy { it.id }.eachCount().entries
        .filter { (id, veces) -> veces >= 3 && ahora - (primera[id] ?: 0L) < 30 * DIA }
        .sortedByDescending { it.value }.mapNotNull { (id, veces) -> porId[id]?.let { it to veces } }.take(10)
}

/** Una temporada pasada: "Tu verano 2025", de junio a agosto, con lo que más sonó. */
internal class Epoca(val nombre: String, val meses: String, val resumen: String, val canciones: List<Song>)

/**
 * Tus épocas: las 4 temporadas más recientes que YA terminaron y en las que escuchaste algo de verdad (20 o más).
 * El resumen dice si un artista se adueñó de la temporada ("Puro X") o quiénes la compartieron.
 */
internal fun epocasDe(r: List<Escucha>, porId: Map<Long, Song>, ahora: Long = System.currentTimeMillis()): List<Epoca> {
    val c = Calendar.getInstance()
    // Temporada = (año en que empieza, 0 invierno · 1 primavera · 2 verano · 3 otoño). Diciembre cuenta para el invierno que empieza.
    fun temporada(ms: Long): Pair<Int, Int> {
        c.timeInMillis = ms
        val mes = c.get(Calendar.MONTH)
        val anio = c.get(Calendar.YEAR)
        return when (mes) {
            11 -> anio to 0
            0, 1 -> (anio - 1) to 0
            in 2..4 -> anio to 1
            in 5..7 -> anio to 2
            else -> anio to 3
        }
    }
    val actual = temporada(ahora)
    val nombres = listOf("invierno", "primavera", "verano", "otoño")
    val rangos = listOf("Diciembre – febrero", "Marzo – mayo", "Junio – agosto", "Septiembre – noviembre")
    return r.filter(::cuenta).groupBy { temporada(it.inicio) }.filterKeys { it != actual }
        .filterValues { it.size >= 20 }.entries
        .sortedWith(compareByDescending<Map.Entry<Pair<Int, Int>, List<Escucha>>> { it.key.first }.thenByDescending { it.key.second })
        .take(4).mapNotNull { (clave, l) ->
            val canciones = l.groupingBy { it.id }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { porId[it.key] }.take(20)
            if (canciones.size < 4) return@mapNotNull null
            val porArtista = l.filter { it.artista.isNotBlank() }.groupingBy { artistaPrincipal(it.artista) }.eachCount()
                .entries.sortedByDescending { it.value }
            val resumen = when {
                porArtista.isEmpty() -> "${canciones.size} canciones"
                porArtista[0].value >= l.size * 0.4 -> "Puro ${porArtista[0].key}"
                porArtista.size >= 2 -> "${porArtista[0].key} y ${porArtista[1].key}"
                else -> porArtista[0].key
            }
            Epoca("Tu ${nombres[clave.second]} ${if (clave.second == 0) clave.first + 1 else clave.first}", rangos[clave.second], resumen, canciones)
        }
}

/** Tu mes hasta hoy: horas, cómo va contra los mismos días del mes pasado y tus 3 artistas (con una canción de cada uno). */
internal class TuMes(val nombre: String, val dia: Int, val horas: Float, val contraAnterior: Int?, val anterior: String, val top: List<Pair<String, Song?>>)

internal fun tuMesDe(r: List<Escucha>, porId: Map<Long, Song>, ahora: Long = System.currentTimeMillis()): TuMes? {
    val c = Calendar.getInstance().apply { timeInMillis = ahora }
    val dia = c.get(Calendar.DAY_OF_MONTH)
    val ms = c.clone() as Calendar
    ms.set(Calendar.DAY_OF_MONTH, 1); ms.set(Calendar.HOUR_OF_DAY, 0); ms.set(Calendar.MINUTE, 0); ms.set(Calendar.SECOND, 0); ms.set(Calendar.MILLISECOND, 0)
    val inicioMes = ms.timeInMillis
    val ant = (ms.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
    val inicioAnt = ant.timeInMillis
    val finAnt = inicioAnt + (ahora - inicioMes)
    val deEste = r.filter { it.inicio >= inicioMes }
    if (deEste.count(::cuenta) < 10) return null
    val horas = deEste.sumOf { it.escuchadoMs } / 3_600_000f
    val horasAnt = r.filter { it.inicio in inicioAnt until finAnt }.sumOf { it.escuchadoMs } / 3_600_000f
    val contra = if (horasAnt >= 1f) (((horas - horasAnt) / horasAnt) * 100).toInt() else null
    val top = deEste.filter { it.artista.isNotBlank() }.groupBy { artistaPrincipal(it.artista) }
        .entries.sortedByDescending { (_, l) -> l.sumOf { it.escuchadoMs } }.take(3)
        .map { (nombre, l) -> nombre to l.groupingBy { it.id }.eachCount().maxByOrNull { it.value }?.key?.let { porId[it] } }
    val nombreMes = java.text.SimpleDateFormat("MMMM", java.util.Locale("es", "MX"))
    return TuMes(nombreMes.format(java.util.Date(ahora)), dia, horas, contra, nombreMes.format(java.util.Date(inicioAnt)), top)
}

// ---------------------------------------------------------------------------------------------------------------------
// Accesos rápidos: píldoras de 2 × 5 en hasta 3 páginas. Primero Favoritas y Descargas; luego se turnan mixes,
// playlists, artistas, álbumes y canciones (lo tuyo más reciente o más puesto de cada uno).
// ---------------------------------------------------------------------------------------------------------------------

internal sealed class Acceso(val nombre: String) {
    class Favoritas(val portada: Song?, val canciones: List<Song>) : Acceso("Favoritas")
    class Descargas(val portada: Song?, val canciones: List<Song>) : Acceso("Descargas")
    class DePlaylist(val playlist: Playlist, val canciones: List<Song>) : Acceso(playlist.nombre)
    class DeMix(val mix: Mix) : Acceso(mix.nombre)
    class DeArtista(nombre: String, val canciones: List<Song>) : Acceso(nombre)
    class DeAlbum(nombre: String, val canciones: List<Song>) : Acceso(nombre)
    class DeCancion(val cancion: Song) : Acceso(cancion.title)
}

private const val POR_PAGINA = 10
private const val PAGINAS = 3

/**
 * Cuánto usas cada canción en estos días. Lo de hace dos semanas vale la mitad, y repetirla muchas veces el mismo día suma
 * cada vez menos: haber puesto algo hace un rato no basta para que se cuele en los accesos.
 */
internal fun pesoDeUso(registro: List<dev.moros.onix.data.Escucha>, ahora: Long = System.currentTimeMillis()): Map<Long, Double> {
    val dia = 24 * 60 * 60 * 1000L
    return registro.asSequence().filter { (it.completa || it.escuchadoMs >= 30_000) && ahora - it.inicio < 120 * dia }
        .groupBy { it.id }.mapValues { (_, l) ->
            l.groupBy { (ahora - it.inicio) / dia }.entries.sumOf { (hace, veces) ->
                Math.pow(0.5, hace / 14.0) * (1 + Math.log(veces.size.toDouble()) * 0.5)
            }
        }
}

/** Cuánto usas una lista: lo suyo que más pones. Cuentan sus 10 mejores, para que una enorme no gane solo por tamaño. */
internal fun usoDe(ids: List<Long>, peso: Map<Long, Double>): Double =
    ids.map { peso[it] ?: 0.0 }.sortedDescending().take(10).sum()

/** Arma los accesos turnándose entre tipos, sin repetir nombres, hasta llenar las 3 páginas. */
internal fun armarAccesos(
    favoritas: List<Song>, ultimaFavorita: Song?, descargas: List<Song>,
    mixes: List<Mix>, playlists: List<Pair<Playlist, List<Song>>>,
    artistas: List<Pair<String, List<Song>>>, albumes: List<Pair<String, List<Song>>>, canciones: List<Song>,
): List<Acceso> {
    val fijos = buildList {
        if (favoritas.isNotEmpty()) add(Acceso.Favoritas(ultimaFavorita ?: favoritas.first(), favoritas))
        if (descargas.isNotEmpty()) add(Acceso.Descargas(descargas.first(), descargas))
    }
    val filas = listOf(
        mixes.map { Acceso.DeMix(it) },
        playlists.map { (p, l) -> Acceso.DePlaylist(p, l) },
        artistas.map { (n, l) -> Acceso.DeArtista(n, l) },
        albumes.map { (n, l) -> Acceso.DeAlbum(n, l) },
        canciones.map { Acceso.DeCancion(it) },
    )
    val vistos = HashSet<String>()
    val salida = ArrayList<Acceso>(fijos)
    var i = 0
    while (salida.size < POR_PAGINA * PAGINAS && filas.any { i < it.size }) {
        filas.forEach { f -> f.getOrNull(i)?.let { a -> if (salida.size < POR_PAGINA * PAGINAS && vistos.add(a.nombre.lowercase())) salida += a } }
        i++
    }
    return salida
}

@Composable
internal fun AccesosRapidos(
    accesos: List<Acceso>,
    onAbrir: (Acceso) -> Unit,
    /** Cómo se dibuja cada uno, en 56 de alto. */
    pieza: @Composable (Acceso, Modifier, () -> Unit) -> Unit = { a, m, abrir -> PildoraAcceso(a, m, abrir) },
) {
    val e = Onix.inicio
    val paginas = remember(accesos) { accesos.chunked(POR_PAGINA) }
    val estado = rememberPagerState(pageCount = { paginas.size })
    // Alto fijo: 5 renglones de 56 con 8 entre ellos (la última página, aunque traiga menos, no brinca).
    HorizontalPager(estado, Modifier.fillMaxWidth().height(56.dp * 5 + 8.dp * 4), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { p ->
        Column(Modifier.padding(horizontal = orillaInicio()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            paginas[p].chunked(2).forEach { par ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    par.forEach { a -> pieza(a, Modifier.weight(1f)) { onAbrir(a) } }
                    if (par.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    if (paginas.size > 1) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.Center) {
            repeat(paginas.size) { i ->
                val ancho by androidx.compose.animation.core.animateDpAsState(if (i == estado.currentPage) 16.dp else 6.dp, label = "punto")
                Box(Modifier.padding(horizontal = 3.dp).size(ancho, 6.dp).clip(CircleShape)
                    .background(if (i == estado.currentPage) e.texto else e.linea))
            }
        }
    }
}

@Composable
private fun PildoraAcceso(a: Acceso, modifier: Modifier, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(
        modifier.height(56.dp).tarjeta(RoundedCornerShape(28.dp)).tocableHundido(onClick, 0.96f)
            .padding(start = 8.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(e.linea)) {
            when (a) {
                is Acceso.Favoritas -> a.portada?.let { ArtFill(it, round = true, lado = 64.dp) }
                is Acceso.Descargas -> a.portada?.let { ArtFill(it, round = true, lado = 64.dp) }
                is Acceso.DePlaylist -> PlaylistCover(a.playlist, a.canciones, size = 40.dp, plana = true)
                is Acceso.DeMix -> PlaylistCover(a.mix.comoPlaylist(), a.mix.canciones, size = 40.dp, plana = true, mosaico = true)
                is Acceso.DeArtista -> CaraArtista(a.nombre, a.canciones.firstOrNull(), Modifier.fillMaxSize())
                is Acceso.DeAlbum -> a.canciones.firstOrNull()?.let { ArtFill(it, round = true, lado = 64.dp) }
                is Acceso.DeCancion -> ArtFill(a.cancion, round = true, lado = 64.dp)
            }
        }
        Spacer(Modifier.width(12.dp))
        OnixText(a.nombre, size = o.text(14), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start,
            numerosFijos = false, modifier = Modifier.weight(1f))
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Piezas de las secciones.
// ---------------------------------------------------------------------------------------------------------------------

/** Título de sección con una línea tenue debajo (opcional) y "Ver todo" a la derecha. 40 de aire arriba. */
@Composable
internal fun TituloInicio(texto: String, sub: String? = null, accion: String? = null, onAccion: (() -> Unit)? = null) {
    val o = Onix.current
    val e = Onix.inicio
    val m = LocalMoldeInicio.current
    Row(Modifier.fillMaxWidth().padding(start = m.margen, end = m.margen, top = m.aireArriba, bottom = m.aireAbajo), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            OnixText(texto, size = o.text(20), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.4).sp,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            if (sub != null) {
                Spacer(Modifier.height(4.dp))
                OnixText(sub, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
        if (accion != null && onAccion != null) {
            OnixText(accion, size = o.text(14), color = e.tenue, modifier = Modifier.clickableSinOnda(onAccion).padding(vertical = 8.dp))
        }
    }
}

/** El color de la raya de un mix: su propio tono, sacado del nombre (siempre el mismo para el mismo mix). */
internal fun tonoDeMix(id: String) = Color.hsl((((id.hashCode() % 360) + 360) % 360).toFloat(), 0.45f, 0.45f)

/** Un mix en "Carta": fondo casi negro, tres portadas encimadas, una raya de su color y el nombre; debajo, de qué va. */
@Composable
internal fun TarjetaMixCarta(m: Mix, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val forma = RoundedCornerShape(12.dp)
    Column(Modifier.width(160.dp).tocableHundido(onClick, 0.96f)) {
        Column(Modifier.size(160.dp).tarjeta(forma).padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.height(56.dp).fillMaxWidth()) {
                m.canciones.distinctBy { it.album.ifBlank { it.title } }.take(3).forEachIndexed { i, s ->
                    PortadaPlana(s, 64.dp, Modifier.offset(x = (32 * i).dp).size(56.dp).clip(RoundedCornerShape(8.dp)).border(2.dp, e.tarjeta, RoundedCornerShape(8.dp)))
                }
            }
            Column {
                Box(Modifier.size(40.dp, 3.dp).clip(RoundedCornerShape(2.dp)).background(tonoDeMix(m.id)))
                Spacer(Modifier.height(8.dp))
                OnixText(m.nombre, size = 17.sp, color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp,
                    align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(m.descripcion, size = o.text(14), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start,
            numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/** Tarjeta cuadrada de 144 con título y artista; las [veces] que la pusiste van en una pastilla arriba a la izquierda. */
@Composable
internal fun TarjetaCancion(s: Song, player: PlayerState, veces: Int? = null, onClick: () -> Unit, onMantener: () -> Unit) {
    if (DisenoElegido.diseno == Diseno.DISCO) {
        val esta = player.song?.id == s.id
        FundaChica(dev.moros.onix.data.rememberArtwork(s.uri, 160.dp), s.title, s.artist, veces?.let { "$it" to "veces" },
            sonando = esta && player.isPlaying, puesta = esta, onClick = onClick, onMantener = onMantener)
        return
    }
    val o = Onix.current
    val e = Onix.inicio
    Column(Modifier.width(144.dp).toqueSinOnda(onClick, onMantener)) {
        Box(Modifier.size(144.dp).clip(esquinaInicio(8.dp)).background(e.tarjeta)) {
            PortadaPlana(s, 160.dp, Modifier.fillMaxSize())
            if (veces != null) {
                Box(Modifier.padding(8.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    OnixText("$veces veces", size = o.text(11), color = Color.White, weight = FontWeight.Bold, numerosFijos = false)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(s.title, size = o.text(14), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        OnixText(s.artist, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/** El encabezado de "Porque escuchas X": la cara del artista en círculo y su nombre grande. */
@Composable
internal fun CabezaPorqueEscuchas(artista: String, cancion: Song?) {
    val o = Onix.current
    val e = Onix.inicio
    val m = LocalMoldeInicio.current
    Row(Modifier.fillMaxWidth().padding(start = m.margen, end = m.margen, top = m.aireArriba, bottom = m.aireAbajo), verticalAlignment = Alignment.CenterVertically) {
        CaraArtista(artista, cancion, Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText("Porque escuchas", size = o.text(12), color = e.tenue, weight = FontWeight.SemiBold, align = TextAlign.Start)
            OnixText(artista, size = o.text(20), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.4).sp,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Una temporada en tarjeta de 240: tira de 4 portadas, nombre, meses · resumen, cuántas y play. */
@Composable
internal fun TarjetaEpoca(ep: Epoca, onPlay: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Column(Modifier.width(240.dp).tarjeta(esquinaInicio(16.dp)).tocableHundido(onPlay, 0.97f)) {
        Row(Modifier.fillMaxWidth().height(60.dp)) {
            ep.canciones.take(4).forEach { s -> PortadaPlana(s, 64.dp, Modifier.weight(1f).fillMaxHeight()) }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)) {
            OnixText(ep.nombre, size = o.text(17), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.3).sp,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText("${ep.meses} · ${ep.resumen}", size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OnixText("${ep.canciones.size} canciones", size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).background(e.texto), contentAlignment = Alignment.Center) {
                    Icon(IconosRepro.play, "Escuchar ${ep.nombre}", tint = e.fondo, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Lo que dice «Hace un año»: de cuándo es, qué y de quiénes. */
internal class TextoDeHaceUnAnio(val fecha: String, val titulo: String, val artistas: String)

@Composable
internal fun rememberTextoDeHaceUnAnio(canciones: List<Song>): TextoDeHaceUnAnio = remember(canciones) {
    val dia = java.util.Date(System.currentTimeMillis() - 365 * DIA)
    fun con(forma: String) = java.text.SimpleDateFormat(forma, java.util.Locale("es", "MX")).format(dia)
    val artistas = canciones.map { artistaPrincipal(it.artist) }.filter { it.isNotBlank() }.distinct()
    TextoDeHaceUnAnio(
        con("d MMM yyyy").replace(".", ""), "Esto sonaba en tu ${con("MMMM")} pasado",
        if (artistas.size > 2) "${artistas[0]}, ${artistas[1]} y ${artistas.size - 2} más" else artistas.joinToString(" y "),
    )
}

/** Hace un año: la portada desenfocada de fondo, la misma como foto instantánea a la derecha y qué sonaba. */
@Composable
internal fun HaceUnAnioFoto(canciones: List<Song>, onClick: () -> Unit) {
    val o = Onix.current
    val primera = canciones.first()
    val t = rememberTextoDeHaceUnAnio(canciones)
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(168.dp).tarjeta(RoundedCornerShape(16.dp)).tocableHundido(onClick, 0.98f)) {
        PortadaPlana(primera, 64.dp, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }.blur(18.dp).enGrises(0.6f))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
        Column(Modifier.align(Alignment.TopEnd).padding(20.dp).width(112.dp).graphicsLayer { rotationZ = 4f }
            .clip(RoundedCornerShape(4.dp)).background(Color(0xFFEFE9DF)).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 20.dp)) {
            PortadaPlana(primera, 104.dp, Modifier.fillMaxWidth().aspectRatio(1f))
        }
        Column(Modifier.align(Alignment.TopStart).padding(20.dp).width(168.dp).fillMaxHeight()) {
            OnixText(t.fecha, size = o.text(12), color = Color.White.copy(alpha = 0.7f), weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
            Spacer(Modifier.height(8.dp))
            OnixText(t.titulo, size = o.text(22), color = Color.White, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 3, alto = 1.15.em,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.weight(1f))
            OnixText(t.artistas, size = o.text(13), color = Color.White.copy(alpha = 0.75f), align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Tu mes: horas en grande, cómo va contra el mes pasado y tus 3 artistas con portada. Tocar = suenan sus canciones. */
@Composable
internal fun TarjetaTuMes(m: TuMes, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val horas = if (m.horas < 1f) "${(m.horas * 60).toInt()} min" else "${m.horas.toInt()} h"
    val contra = m.contraAnterior?.let { if (it >= 0) " · $it % más que ${m.anterior}" else " · ${-it} % menos que ${m.anterior}" }.orEmpty()
    Column(Modifier.padding(horizontal = orillaInicio()).fillMaxWidth().tarjeta(esquinaInicio(16.dp)).tocableHundido(onClick, 0.98f).padding(16.dp)) {
        OnixText(horas, size = 40.sp, color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-1.2).sp, align = TextAlign.Start)
        Spacer(Modifier.height(4.dp))
        OnixText("escuchando$contra", size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        if (m.top.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                (0 until 3).forEach { i ->
                    val t = m.top.getOrNull(i)
                    Column(Modifier.weight(1f)) {
                        if (t != null) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(e.linea)) {
                                CaraArtista(t.first, t.second, Modifier.fillMaxSize(), RoundedCornerShape(8.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            OnixText("${i + 1}. ${t.first}", size = o.text(12), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start,
                                numerosFijos = false, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

/** Una portada sin esquinas ni borde (la forma la pone quien la usa): para tiras, fondos y tarjetas con su propio recorte. */
@Composable
internal fun PortadaPlana(s: Song, lado: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val art = dev.moros.onix.data.rememberArtwork(s.uri, lado)
    Box(modifier.background(Onix.inicio.linea)) { ImagenSuave(art, Modifier.fillMaxSize()) }
}

/** Dibuja lo de adentro casi sin color ([saturacion] 0 = gris). Para las que hace mucho no suenan. */
internal fun Modifier.enGrises(saturacion: Float = 0.15f): Modifier = drawWithContent {
    val pintura = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturacion) }) }
    drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), pintura) }
    drawContent()
    drawIntoCanvas { it.restore() }
}

/** Una canción olvidada: fila de 64 con la portada en gris (vuelve a su color si está sonando) y hace cuánto. */
@Composable
internal fun FilaOlvidada(s: Song, cuando: String, sonando: Boolean, onClick: () -> Unit, onMantener: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().height(64.dp).toqueSinOnda(onClick, onMantener).padding(horizontal = orillaInicio()), verticalAlignment = Alignment.CenterVertically) {
        PortadaPlana(s, 64.dp, Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).then(if (sonando) Modifier else Modifier.enGrises().graphicsLayer { alpha = 0.85f }))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(s.title, size = o.text(15), color = e.texto, weight = if (sonando) FontWeight.ExtraBold else FontWeight.SemiBold,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(s.artist, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(12.dp))
        OnixText(cuando, size = o.text(13), color = e.tenue, numerosFijos = false)
    }
}
