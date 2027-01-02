package dev.moros.onix.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import dev.moros.onix.theme.tarjeta
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.LaunchedEffect
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.biblioteca

/*
 * Las pantallas de adentro de la Biblioteca (Favoritas, Playlists, Álbumes, Artistas, Descargas): título grande que
 * se va con la lista y una barra de 56 que se vuelve sólida, con el título en chico, cuando el grande ya no se ve.
 */

/** Barra de arriba de una pantalla de adentro: regresar, título chico (solo al bajar), renglones o fotos, y buscar. */
@Composable
internal fun BarraInterior(
    titulo: String, encogida: Boolean, onBack: () -> Unit, onBuscar: (() -> Unit)?,
    /** Si se ve en fotos (true) o en renglones; null = aquí no se escoge. */
    enFotos: Boolean? = null, onVista: () -> Unit = {},
) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    val t by animateFloatAsState(if (encogida) 1f else 0f, tween(200), label = "encoger")
    // Con el color de Foster detrás, quien la pone ya pintó su fondo.
    val lisa = LocalLuzDeArriba.current == null
    Row(
        Modifier.fillMaxWidth().height(56.dp)
            .drawBehind {
                if (lisa) drawRect(p.background.copy(alpha = t))
                drawRect(e.linea.copy(alpha = e.linea.alpha * t), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()))
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).tocableHundido(onBack, hundir = 0.9f), contentAlignment = Alignment.Center) {
            Icon(IconosBib.atras, "Volver", tint = p.textPrimary, modifier = Modifier.size(24.dp))
        }
        OnixText(
            titulo, size = o.text(17), color = p.textPrimary, weight = FontWeight.Bold, maxLines = 1, align = TextAlign.Start,
            numerosFijos = false,
            modifier = Modifier.weight(1f).padding(start = 4.dp).graphicsLayer { alpha = t; translationY = (1f - t) * 6.dp.toPx() },
        )
        if (enFotos != null) BotonVista(enFotos, onVista, lado = 48.dp, tinta = p.textPrimary)
        if (onBuscar != null) Box(Modifier.size(48.dp).clickableSinOnda(onBuscar), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Search, "Buscar", tint = p.textPrimary, modifier = Modifier.size(24.dp))
        }
    }
}

/** Título grande de una pantalla de adentro (32, negritas) con un renglón debajo o un dato a la derecha. */
@Composable
internal fun CabezaInterior(titulo: String, sub: String?, derecha: String? = null) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            OnixText(
                titulo, size = o.text(e.tituloPantalla), color = p.textPrimary, weight = FontWeight.Bold, align = TextAlign.Start,
                letterSpacing = e.tituloEspaciado, numerosFijos = false, maxLines = 1, modifier = Modifier.weight(1f),
            )
            if (derecha != null) OnixText(derecha, size = o.text(14), color = p.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (sub != null) {
            Spacer(Modifier.height(4.dp))
            OnixText(sub, size = o.text(14), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** "2 h 14 min" o "38 min". */
internal fun tiempoTotal(l: List<Song>): String {
    val min = l.sumOf { it.durationMs } / 60000
    return if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
}

// ---------- Favoritas: Diario ----------

private val MESES = listOf("Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre")
private val MESES_CORTOS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

/** Un tramo del Diario: "Esta semana", "Noviembre", "Marzo 2025" o "Antes" (las que no tienen fecha). */
internal data class TramoDiario(val nombre: String, val canciones: List<Song>)

/**
 * Cuándo le diste corazón a cada favorita: el último "favorita" del registro de acciones (y la fecha guardada de las
 * de internet). Las de antes de que existiera el registro no tienen fecha.
 */
@Composable
internal fun rememberFechasFavoritas(favorites: Set<Long>, remotas: List<Song>): Map<Long, Long> {
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val fechas by produceState(emptyMap<Long, Long>(), favorites, remotas) {
        // El corazón se anota en otro hilo: un respiro para que el recién dado ya esté.
        kotlinx.coroutines.delay(300)
        val acciones = dev.moros.onix.data.Acciones.todas(contexto)
        val m = HashMap<Long, Long>()
        acciones.forEach { a -> if (a.tipo == dev.moros.onix.data.Acciones.FAVORITA && a.cuando > (m[a.id] ?: 0L)) m[a.id] = a.cuando }
        m.putAll(dev.moros.onix.data.FavoritasRemotas.fechas())
        value = m
    }
    return fechas
}

/** Las favoritas de la más reciente a la más vieja, en tramos. Las que no tienen fecha van al final, en "Antes". */
internal fun diarioDeFavoritas(favoritas: List<Song>, fechas: Map<Long, Long>, ahora: Long = System.currentTimeMillis()): List<TramoDiario> {
    val (conFecha, sinFecha) = favoritas.partition { fechas[it.id] != null }
    val hoy = java.util.Calendar.getInstance().apply { timeInMillis = ahora }
    val tramos = mutableListOf<TramoDiario>()
    conFecha.sortedByDescending { fechas[it.id] }.groupBy { s ->
        val f = fechas.getValue(s.id)
        if (ahora - f < 7 * 86_400_000L) "Esta semana"
        else {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = f }
            MESES[c.get(java.util.Calendar.MONTH)] + if (c.get(java.util.Calendar.YEAR) != hoy.get(java.util.Calendar.YEAR)) " " + c.get(java.util.Calendar.YEAR) else ""
        }
    }.forEach { (n, l) -> tramos += TramoDiario(n, l) }
    if (sinFecha.isNotEmpty()) tramos += TramoDiario(if (tramos.isEmpty()) "Tus favoritas" else "Antes", sinFecha)
    return tramos
}

/** "hoy", "ayer", "hace 3 días" o "12 dic". */
internal fun cuandoCorto(f: Long, ahora: Long = System.currentTimeMillis()): String {
    val inicioHoy = java.util.Calendar.getInstance().apply {
        timeInMillis = ahora; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val dias = if (f >= inicioHoy) 0 else ((inicioHoy - f) / 86_400_000L + 1).toInt()
    return when {
        dias == 0 -> "hoy"
        dias == 1 -> "ayer"
        dias < 7 -> "hace $dias días"
        else -> java.util.Calendar.getInstance().apply { timeInMillis = f }.let { "${it.get(java.util.Calendar.DAY_OF_MONTH)} ${MESES_CORTOS[it.get(java.util.Calendar.MONTH)]}" }
    }
}

/** "Lo último que te gustó": la favorita más reciente en grande (tocar = ponerla). */
@Composable
internal fun UltimaFavorita(song: Song, cuando: Long?, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 16.dp)
            .tarjeta(RoundedCornerShape(12.dp)).tocableHundido(onClick, hundir = 0.98f).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(8.dp))) { ArtThumb(song, 96.dp) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            EtiquetaBib("Lo último que te gustó" + (cuando?.let { " · " + cuandoCorto(it) } ?: ""))
            Spacer(Modifier.height(8.dp))
            OnixText(song.title, size = o.text(19), color = p.textPrimary, weight = FontWeight.Bold, maxLines = 2, align = TextAlign.Start, numerosFijos = false)
            Spacer(Modifier.height(2.dp))
            OnixText(song.artist, size = o.text(14), color = p.textSecondary, maxLines = 1, align = TextAlign.Start, numerosFijos = false)
        }
        Spacer(Modifier.width(8.dp))
        Icon(IconosBib.corazon, null, tint = p.textPrimary, modifier = Modifier.size(20.dp))
    }
}

/** Fila que se queda pegada arriba al bajar: play blanco, ruleta y, a la derecha, lo que la pantalla quiera. */
@Composable
internal fun AccionesPegadas(onPlay: (() -> Unit)?, onRuleta: (() -> Unit)?, derecha: (@Composable () -> Unit)? = null) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Row(
        Modifier.aSangre(8.dp).fondoBib(p.background).padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onPlay != null) Box(
            Modifier.size(48.dp).tocableHundido(onPlay, hundir = 0.9f).background(e.principal, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.PlayArrow, "Reproducir", tint = e.sobrePrincipal, modifier = Modifier.size(28.dp)) }
        if (onRuleta != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(48.dp).tocableHundido(onRuleta, hundir = 0.9f).background(e.lineaSuave, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Shuffle, "Aleatorio", tint = p.textPrimary, modifier = Modifier.size(22.dp)) }
        }
        Spacer(Modifier.weight(1f))
        derecha?.invoke()
    }
}

/** Nombre de un tramo del Diario y cuántas trae. */
@Composable
internal fun TituloTramo(nombre: String, cuantas: Int) {
    val o = Onix.current
    val p = o.palette
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        OnixText(nombre, size = o.text(17), color = p.textPrimary, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
        OnixText("$cuantas", size = o.text(13), color = p.textSecondary)
    }
}

// ---------- Álbumes ----------

internal enum class OrdenAlbumes(val nombre: String) { RECIENTES("Última escucha"), MAS("Más escuchados"), AZ("A–Z") }

/** El álbum que más pones, en grande: su portada desenfocada de fondo y nítida a la derecha. */
@Composable
internal fun AlbumQueMasPones(g: Grupo, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val img = rememberArtwork(g.canciones.first().uri, 160.dp)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 16.dp).height(176.dp)
            .clip(RoundedCornerShape(16.dp)).background(Color.Black).tocableHundido(onClick, hundir = 0.98f),
    ) {
        // El desenfoque solo existe desde Android 12; antes queda la portada oscurecida.
        val borrosa = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        if (img != null) ImagenSuave(
            img,
            Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }.then(if (borrosa) Modifier.blur(24.dp) else Modifier),
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = if (borrosa) 0.75f else 0.85f), Color.Black.copy(alpha = if (borrosa) 0.2f else 0.5f)))))
        Box(Modifier.align(Alignment.CenterEnd).padding(16.dp).size(144.dp).clip(RoundedCornerShape(8.dp)).background(p.border)) {
            ImagenSuave(img, Modifier.fillMaxSize())
        }
        Column(Modifier.fillMaxHeight().padding(16.dp).width(160.dp)) {
            OnixText(
                "EL QUE MÁS PONES", size = o.text(o.biblioteca.etiqueta), color = Color.White.copy(alpha = 0.7f), weight = FontWeight.Bold,
                letterSpacing = o.biblioteca.etiquetaEspaciado, align = TextAlign.Start, numerosFijos = false,
            )
            Spacer(Modifier.height(8.dp))
            OnixText(g.nombre, size = o.text(24), color = Color.White, weight = FontWeight.Bold, maxLines = 3, align = TextAlign.Start, numerosFijos = false)
            Spacer(Modifier.weight(1f))
            OnixText(
                (g.canciones.first().artist.ifBlank { "Álbum" }) + " · " + cuantas(g.canciones.size),
                size = o.text(13), color = Color.White.copy(alpha = 0.8f), maxLines = 1, align = TextAlign.Start, numerosFijos = false,
            )
        }
    }
}

/** Píldoras para ordenar (la elegida rellena), pegadas arriba al bajar. */
@Composable
internal fun <T> PildorasOrden(opciones: List<T>, elegida: T, nombre: (T) -> String, onElegir: (T) -> Unit, titulo: String? = null) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Row(
        // Con la letra muy grande no caben todas: se deslizan. Con título al lado no hace falta (él es el que cede).
        Modifier.aSangre(8.dp).fondoBib(p.background).then(if (titulo == null) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (titulo != null) OnixText(titulo, size = o.text(19), color = p.textPrimary, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
        opciones.forEach { op ->
            val si = op == elegida
            val forma = RoundedCornerShape(18.dp)
            Box(
                Modifier.height(36.dp).clip(forma)
                    .then(if (si) Modifier.background(e.lineaSuave, forma) else Modifier.border(1.dp, e.lineaSuave, forma))
                    .clickableSinOnda { onElegir(op) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                OnixText(nombre(op), size = o.text(14), color = if (si) p.textPrimary else p.textSecondary, weight = if (si) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

/** Un álbum en la cuadrícula de 2: portada cuadrada, nombre y "artista · N canciones". */
@Composable
internal fun CeldaAlbum(g: Grupo, modifier: Modifier, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val img = rememberArtwork(g.canciones.first().uri, 160.dp)
    Column(modifier.tocableHundido(onClick, hundir = 0.96f)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(p.border)) { ImagenSuave(img, Modifier.fillMaxSize()) }
        Spacer(Modifier.height(8.dp))
        OnixText(g.nombre, size = o.text(15), color = p.textPrimary, weight = FontWeight.Bold, maxLines = 1, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        OnixText(g.sub, size = o.text(13), color = p.textSecondary, maxLines = 1, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

// ---------- Artistas ----------

internal enum class OrdenArtistas(val nombre: String) { MAS("Más canciones"), AZ("A–Z") }

/** Foto de un artista: su canción tuya, o la de YouTube Music si no tienes nada suyo (por canal o por nombre). */
@Composable
internal fun FotoArtista(nombre: String, canal: String, suya: Song?, lado: androidx.compose.ui.unit.Dp) {
    val o = Onix.current
    val p = o.palette
    // La foto del artista va primero; la portada de una canción suya solo mientras llega o si no tiene foto.
    val context = androidx.compose.ui.platform.LocalContext.current
    val inicial = remember(nombre, canal) {
        if (canal.isNotBlank()) dev.moros.onix.data.FotosDeArtista.enMemoria(canal)?.ifEmpty { null }
        else dev.moros.onix.grimorio.FotosDelGrimorio.enMemoria(context, nombre)
    }
    val url by produceState(inicial, nombre, canal) {
        value = inicial
        if (inicial == null) {
            value = (if (canal.isNotBlank()) dev.moros.onix.data.FotosDeArtista.foto(context, canal)?.ifEmpty { null } else null)
                ?: dev.moros.onix.grimorio.FotosDelGrimorio.foto(context, nombre)
        }
    }
    val foto = dev.moros.onix.data.rememberImagenRemota(url)
    Box(Modifier.size(lado).clip(CircleShape).background(p.border), contentAlignment = Alignment.Center) {
        if (foto == null) {
            if (suya != null) ArtThumb(suya, lado, round = true)
            else OnixText(dev.moros.onix.data.inicial(nombre), size = o.text(20), color = p.textSecondary, weight = FontWeight.Medium)
        }
        ImagenSuave(foto, Modifier.fillMaxSize(), nombre)
    }
}

/** "Siguiendo": círculos de 72 con su nombre, en una fila que se desliza. */
@Composable
internal fun FilaSiguiendo(seguidos: List<dev.moros.onix.data.ArtistaSeguido>, biblioteca: List<Song>, onAbrir: (dev.moros.onix.data.ArtistaSeguido) -> Unit) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    val suyas = remember(biblioteca, seguidos) {
        val porArtista = biblioteca.groupBy { dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it.artist)) }
        seguidos.associate { it.nombre to porArtista[dev.moros.onix.data.normalTexto(it.nombre)]?.firstOrNull() }
    }
    // Los que ya estaban al entrar; uno que se sigue después entra al principio con un rebote.
    val yaEstaban = remember { seguidos.map { it.nombre }.toMutableSet() }
    val fila = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(seguidos.firstOrNull()?.nombre) {
        if (seguidos.firstOrNull()?.nombre?.let { it !in yaEstaban } == true) fila.animateScrollToItem(0)
    }
    LazyRow(
        Modifier.aSangre(8.dp),
        state = fila,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(seguidos, key = { "sg-" + it.nombre }) { a ->
            val nuevo = remember(a.nombre) { a.nombre !in yaEstaban }
            val entrada = remember(a.nombre) { androidx.compose.animation.core.Animatable(if (nuevo) 0f else 1f) }
            LaunchedEffect(a.nombre) {
                yaEstaban += a.nombre
                if (nuevo) entrada.animateTo(1f, androidx.compose.animation.core.tween(480, delayMillis = 120, easing = REBOTE_SEGUIR))
            }
            Column(
                Modifier.animateItem().width(72.dp).tocableHundido({ onAbrir(a) }, hundir = 0.94f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(72.dp)
                        .graphicsLayer {
                            val v = entrada.value
                            scaleX = 0.4f + 0.6f * v; scaleY = scaleX; alpha = v.coerceIn(0f, 1f)
                        },
                ) {
                    // La foto llena todo el círculo (con el aro gris alrededor se veía chica y enmarcada).
                    FotoArtista(a.nombre, a.canal, suyas[a.nombre], 72.dp)
                }
                Spacer(Modifier.height(8.dp))
                OnixText(a.nombre, size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, maxLines = 1, numerosFijos = false)
            }
        }
    }
}

/** Pasa de 0.4 a un poco más de su tamaño y regresa: el rebote del que acabas de seguir. */
private val REBOTE_SEGUIR = androidx.compose.animation.core.Easing { t ->
    // Sube a 1.17 (escala 1.1) al 70 % y se asienta en 1.
    if (t < 0.7f) { val u = t / 0.7f; 1.17f * (1f - (1f - u) * (1f - u)) } else { val u = (t - 0.7f) / 0.3f; 1.17f - 0.17f * u }
}

/** Aro blanco que se dibuja alrededor de la foto al seguir (como las historias) y se recoge al dejar de seguir. */
@Composable
private fun AroSeguir(siguiendo: Boolean, content: @Composable () -> Unit) {
    val avance = remember { androidx.compose.animation.core.Animatable(if (siguiendo) 1f else 0f) }
    LaunchedEffect(siguiendo) {
        avance.animateTo(if (siguiendo) 1f else 0f, androidx.compose.animation.core.tween(480, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)))
    }
    val color = Onix.current.palette.textPrimary
    Box(
        Modifier.drawWithContent {
            drawContent()
            if (avance.value > 0f) {
                val grosor = 2.dp.toPx()
                val r = size.minDimension / 2f + 5.dp.toPx() - grosor / 2f
                drawArc(
                    color, -90f, 360f * avance.value, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(center.x - r, center.y - r),
                    size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(grosor, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
        },
    ) { content() }
}

/** "Para ti": artistas que te recomendamos, cada uno con su botón de Seguir. */
@Composable
internal fun FilaParaTi(
    recomendados: List<dev.moros.onix.data.ArtistaRecomendado>,
    onAbrir: (dev.moros.onix.data.ArtistaRecomendado) -> Unit,
    onSeguir: (dev.moros.onix.data.ArtistaRecomendado) -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    LazyRow(
        Modifier.aSangre(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(recomendados, key = { "pt-" + it.nombre }) { a ->
            val sigue = dev.moros.onix.data.ArtistasSeguidos.sigue(a.nombre)
            Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AroSeguir(sigue) {
                    Box(Modifier.tocableHundido({ onAbrir(a) }, hundir = 0.94f)) { FotoArtista(a.nombre, a.canal.orEmpty(), null, 96.dp) }
                }
                Spacer(Modifier.height(8.dp))
                OnixText(a.nombre, size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, maxLines = 1, numerosFijos = false)
                Spacer(Modifier.height(8.dp))
                PildoraSeguir(sigue) { onSeguir(a) }
            }
        }
    }
}

/** Un artista en la cuadrícula de 3: círculo, nombre y cuántas canciones tuyas. */
@Composable
internal fun CeldaArtista(g: Grupo, modifier: Modifier, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Column(modifier.tocableHundido(onClick, hundir = 0.96f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(p.border)) {
            val img = rememberArtwork(g.canciones.first().uri, 104.dp)
            ImagenSuave(img, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(8.dp))
        OnixText(g.nombre, size = o.text(14), color = p.textPrimary, weight = FontWeight.Bold, maxLines = 1, numerosFijos = false)
        OnixText(cuantas(g.canciones.size), size = o.text(12), color = p.textSecondary, maxLines = 1, numerosFijos = false)
    }
}

/** Separación con nombre dentro de una pantalla de adentro (como "Siguiendo" o "Para ti"). */
@Composable
internal fun EtiquetaInterior(texto: String) {
    Box(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 16.dp)) { EtiquetaBib(texto) }
}
