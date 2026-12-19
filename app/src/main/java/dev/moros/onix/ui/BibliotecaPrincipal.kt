package dev.moros.onix.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.biblioteca

/** Qué enseña la lista de la pantalla principal (los filtros bajo "Tus canciones"). */
internal enum class VistaTodo(val nombre: String) { CANCIONES("Todo"), PLAYLISTS("Playlists"), DESCARGAS("Descargas") }

/** Una tarjeta de "Sigue donde te quedaste": una playlist (fijada o la última que oíste) o un álbum. */
internal data class Continuar(
    val clave: String,
    val nombre: String,
    val playlist: Playlist?,
    val canciones: List<Song>,
    /** Por cuál canción ibas (índice en [canciones]); 0 si no hay a medias. */
    val desde: Int,
    val fijada: Boolean,
    val artista: String,
) {
    /** "Ibas en la N de M" solo si quedó a medias (ni en la primera ni en la última). */
    val aMedias: Boolean get() = desde in 1 until canciones.lastIndex
}

/**
 * Las playlists fijadas primero y luego las playlists y álbumes que oíste más recientemente, con la canción
 * en la que ibas. Se arma con el registro de escuchas: no guarda nada aparte.
 */
internal fun sigueDondeTeQuedaste(
    playlists: List<Playlist>,
    cancionesDe: (Playlist) -> List<Song>,
    albumes: List<Grupo>,
    fijadas: Set<String>,
    escuchas: List<dev.moros.onix.data.Escucha>?,
    maximo: Int = 8,
): List<Continuar> {
    val ultima = HashMap<Long, Long>()
    escuchas.orEmpty().forEach { e -> if (e.inicio > (ultima[e.id] ?: 0L)) ultima[e.id] = e.inicio }
    fun cuando(l: List<Song>): Pair<Long, Int> {
        var mejor = 0L
        var indice = 0
        l.forEachIndexed { i, s -> val t = ultima[s.id] ?: 0L; if (t > mejor) { mejor = t; indice = i } }
        return mejor to indice
    }
    val candidatas = ArrayList<Pair<Continuar, Long>>()
    playlists.filter { it.grimorio == null }.forEach { pl ->
        val l = cancionesDe(pl)
        if (l.isEmpty()) return@forEach
        val fijada = pl.id in fijadas
        val (t, i) = cuando(l)
        if (t == 0L && !fijada) return@forEach
        candidatas += Continuar("pl-" + pl.id, pl.nombre, pl, l, i, fijada, "") to t
    }
    albumes.forEach { g ->
        val (t, i) = cuando(g.canciones)
        if (t == 0L) return@forEach
        val artista = g.canciones.groupingBy { dev.moros.onix.data.artistaPrincipal(it.artist) }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
        candidatas += Continuar("al-" + g.nombre, g.nombre, null, g.canciones, i, false, artista) to t
    }
    return candidatas
        .sortedWith(compareByDescending<Pair<Continuar, Long>> { it.first.fijada }.thenByDescending { it.second })
        .take(maximo)
        .map { it.first }
}

/** Ensancha algo que va dentro de un margen para que llegue de orilla a orilla (carruseles, barra pegada). */
internal fun Modifier.aSangre(margen: Dp): Modifier = layout { medible, restr ->
    val extra = margen.roundToPx() * 2
    val ancho = restr.maxWidth + extra
    val colocable = medible.measure(restr.copy(minWidth = ancho, maxWidth = ancho))
    layout(restr.maxWidth, colocable.height) { colocable.place(-extra / 2, 0) }
}

/** Título con ajustes y perfil, y el buscador. */
@Composable
internal fun CabezaBibliotecaNueva(perfil: Perfil, onOpenPerfil: () -> Unit, onAjustes: () -> Unit, onBuscar: () -> Unit, conRolo: Boolean = true) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            OnixText(
                "Biblioteca", size = o.text(e.tituloPantalla), color = p.textPrimary, align = TextAlign.Start,
                weight = FontWeight.Bold, letterSpacing = e.tituloEspaciado, maxLines = 1, modifier = Modifier.weight(1f),
            )
            // Rolo (el DJ) a la mano junto a ajustes y perfil, con tu música del celular (sirve sin internet).
            if (conRolo) BotonRoloBib(Modifier.padding(end = 4.dp))
            Box(Modifier.size(48.dp).clickableSinOnda(onAjustes), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Tune, "Ajustes de la Biblioteca", tint = p.textPrimary, modifier = Modifier.size(24.dp))
            }
            Box(Modifier.size(48.dp).clickableSinOnda(onOpenPerfil), contentAlignment = Alignment.Center) { Avatar(perfil, 40.dp) }
        }
        Spacer(Modifier.height(16.dp))
        val forma = RoundedCornerShape(12.dp)
        Row(
            Modifier.fillMaxWidth().height(48.dp).clip(forma).background(p.surface, forma).clickableSinOnda(onBuscar).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            OnixText("Busca en tu música", size = o.text(16), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.Mic, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Los accesos: Favoritas y Descargas grandes con la portada de la última (Favoritas desvanecida sobre negro; sin
 * favoritas, negro total. Descargas borrosa), y Playlists, Álbumes y Artistas con sus portadas en chiquito.
 */
@Composable
internal fun AccesosBibliotecaNueva(
    ultimaFavorita: Song?,
    favoritas: Int,
    ultimaDescarga: Song?,
    descargas: Int,
    playlists: List<Pair<Playlist, List<Song>>>,
    totalPlaylists: Int,
    albumes: List<Song>,
    totalAlbumes: Int,
    artistas: List<Song>,
    totalArtistas: Int,
    onElegir: (Filtro) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccesoGrande(
                "Favoritas", if (favoritas == 0) "Aún ninguna" else cuantas(favoritas), ultimaFavorita, borrosa = false,
                icono = { Icon(Icons.Filled.Favorite, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                marca = null, modifier = Modifier.weight(1f),
            ) { onElegir(Filtro.FAVORITAS) }
            AccesoGrande(
                "Descargas", if (descargas == 0) "Aún ninguna" else cuantas(descargas), ultimaDescarga, borrosa = true,
                icono = { Icon(Icons.Outlined.Download, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                marca = if (descargas > 0) "Sin conexión" else null, modifier = Modifier.weight(1f),
            ) { onElegir(Filtro.DESCARGADAS) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccesoChico("Playlists", if (totalPlaylists == 1) "1 creada" else "$totalPlaylists creadas", Modifier.weight(1f), { onElegir(Filtro.PLAYLISTS) }) {
                playlists.forEach { (pl, l) -> PlaylistCover(pl, l, 32.dp) }
            }
            AccesoChico("Álbumes", if (totalAlbumes == 1) "1 guardado" else "$totalAlbumes guardados", Modifier.weight(1f), { onElegir(Filtro.ALBUMES) }) {
                albumes.forEach { ArtThumb(it, 32.dp) }
            }
            AccesoChico("Artistas", if (totalArtistas == 1) "1 tuyo" else "$totalArtistas tuyos", Modifier.weight(1f), { onElegir(Filtro.ARTISTAS) }) {
                artistas.forEach { ArtThumb(it, 32.dp, round = true) }
            }
        }
    }
}

@Composable
private fun AccesoGrande(
    nombre: String,
    sub: String,
    song: Song?,
    borrosa: Boolean,
    icono: @Composable () -> Unit,
    marca: String?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val o = Onix.current
    val forma = RoundedCornerShape(16.dp)
    val arte = rememberArtwork(song?.uri, 160.dp)
    Box(modifier.height(104.dp).tocableHundido(onClick, hundir = 0.97f).clip(forma).background(if (borrosa) o.palette.surface else Color.Black)) {
        if (arte != null) {
            if (borrosa) {
                // Sin desenfoque en Android viejos (antes de 12): queda la portada más oscura.
                ImagenSuave(arte, Modifier.fillMaxSize().then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(24.dp) else Modifier))
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (Build.VERSION.SDK_INT >= 31) 0.45f else 0.6f)))
            } else {
                // La portada a la derecha, desvaneciéndose en el negro hacia la izquierda.
                Box(Modifier.fillMaxHeight().fillMaxWidth(0.76f).align(Alignment.CenterEnd)) {
                    ImagenSuave(arte, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black, 0.7f to Color.Black.copy(alpha = 0.3f), 1f to Color.Black.copy(alpha = 0.15f))))
                }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))))
        }
        Box(Modifier.padding(12.dp).size(32.dp).background(Color.White.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) { icono() }
        if (marca != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(12.dp).height(24.dp).background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(12.dp)).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { OnixText(marca, size = o.text(11), color = Color.White, weight = FontWeight.SemiBold, numerosFijos = false) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            OnixText(nombre, size = o.text(15), color = Color.White, weight = FontWeight.Bold, align = TextAlign.Start)
            OnixText(sub, size = o.text(12), color = Color.White.copy(alpha = 0.72f), align = TextAlign.Start, numerosFijos = false)
        }
    }
}

@Composable
private fun AccesoChico(nombre: String, sub: String, modifier: Modifier, onClick: () -> Unit, portadas: @Composable () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(16.dp)
    Column(
        modifier.height(96.dp).tocableHundido(onClick, hundir = 0.97f).clip(forma).background(p.surface).padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        PilaDePortadas(p.surface, portadas)
        Column {
            OnixText(nombre, size = o.text(14), color = p.textPrimary, weight = FontWeight.Bold, align = TextAlign.Start)
            OnixText(sub, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false)
        }
    }
}

/** Hasta 3 portadas de 32 encimadas (cada una se mete 10 bajo la anterior, con orilla del color de la tarjeta). */
@Composable
private fun PilaDePortadas(orilla: Color, contenido: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(contenido, Modifier.height(32.dp)) { medibles, restr ->
        val paso = (32 - 10).dp.roundToPx()
        val lado = 32.dp.roundToPx()
        val colocables = medibles.take(3).map { it.measure(androidx.compose.ui.unit.Constraints.fixed(lado, lado)) }
        val ancho = if (colocables.isEmpty()) 0 else lado + paso * (colocables.size - 1)
        layout(ancho.coerceAtMost(restr.maxWidth), lado) { colocables.forEachIndexed { i, c -> c.place(i * paso, 0, zIndex = -i.toFloat()) } }
    }
}

/** "Sigue donde te quedaste": portadas de 128 con play encima, "ibas en la N de M" y su rayita de avance. */
@Composable
internal fun SigueDondeTeQuedaste(lista: List<Continuar>, onAbrir: (Continuar) -> Unit, onPlay: (Continuar) -> Unit) {
    val o = Onix.current
    val p = o.palette
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(24.dp))
        EtiquetaBib("Sigue donde te quedaste")
        Spacer(Modifier.height(12.dp))
        LazyRow(Modifier.aSangre(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(lista, key = { it.clave }) { c ->
                Column(Modifier.width(128.dp).clickableSinOnda { onAbrir(c) }) {
                    Box(Modifier.size(128.dp).clip(RoundedCornerShape(8.dp))) {
                        if (c.playlist != null) PlaylistCover(c.playlist, c.canciones, 128.dp)
                        else c.canciones.firstOrNull()?.let { ArtThumb(it, 128.dp) }
                        Box(
                            Modifier.align(Alignment.BottomEnd).padding(8.dp).size(40.dp).tocableHundido({ onPlay(c) }, hundir = 0.9f)
                                .background(o.biblioteca.principal, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.PlayArrow, "Reproducir ${c.nombre}", tint = o.biblioteca.sobrePrincipal, modifier = Modifier.size(24.dp)) }
                        if (c.aMedias) {
                            val f = (c.desde + 1f) / c.canciones.size
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.5f))) {
                                Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(o.biblioteca.principal))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OnixText(c.nombre, size = o.text(14), color = p.textPrimary, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    OnixText(
                        when {
                            c.aMedias -> "Ibas en la ${c.desde + 1} de ${c.canciones.size}"
                            c.playlist != null && c.fijada -> "Playlist · fijada"
                            c.playlist != null -> "Playlist"
                            c.artista.isNotBlank() -> "Álbum · ${c.artista}"
                            else -> "Álbum"
                        },
                        size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * La barra que se queda pegada arriba al bajar: "Tus canciones · N", orden, aleatorio y play, y debajo los filtros
 * (todo, playlists o descargas). Ocupa de orilla a orilla con el fondo de la pantalla para tapar lo que pasa debajo.
 */
@Composable
internal fun BarraTusCanciones(
    vista: VistaTodo,
    cuantas: Int,
    orden: String,
    onOrden: () -> Unit,
    onAleatorio: (() -> Unit)?,
    onPlay: (() -> Unit)?,
    onVista: (VistaTodo) -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Column(Modifier.aSangre(8.dp).background(p.background).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            val titulo = when (vista) {
                VistaTodo.CANCIONES -> "Tus canciones"
                VistaTodo.PLAYLISTS -> "Tus playlists"
                VistaTodo.DESCARGAS -> "Tus descargas"
            }
            OnixText(
                androidx.compose.ui.text.buildAnnotatedString {
                    append(titulo)
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = p.textSecondary, fontWeight = FontWeight.Medium, fontSize = o.text(15)))
                    append(" · $cuantas")
                    pop()
                },
                size = o.text(20), color = p.textPrimary, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f),
            )
            if (vista != VistaTodo.PLAYLISTS) {
                Row(Modifier.fillMaxHeight().clickableSinOnda(onOrden).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OnixText("$orden ⌄", size = o.text(14), color = p.textSecondary, numerosFijos = false)
                }
            }
            if (onAleatorio != null) Box(Modifier.size(48.dp).clickableSinOnda(onAleatorio), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Shuffle, "Aleatorio", tint = p.textPrimary, modifier = Modifier.size(20.dp))
            }
            if (onPlay != null) Box(
                Modifier.size(40.dp).tocableHundido(onPlay, hundir = 0.9f).background(e.principal, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.PlayArrow, "Reproducir todo", tint = e.sobrePrincipal, modifier = Modifier.size(24.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VistaTodo.entries.forEach { v ->
                val elegida = v == vista
                val forma = RoundedCornerShape(18.dp)
                Box(
                    Modifier.height(36.dp).clip(forma)
                        .then(if (elegida) Modifier.background(e.lineaSuave, forma) else Modifier.border(1.dp, e.lineaSuave, forma))
                        .clickableSinOnda { onVista(v) }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OnixText(
                        v.nombre, size = o.text(14), color = if (elegida) p.textPrimary else p.textSecondary,
                        weight = if (elegida) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** La ondita de la tarjeta de Rolo: barras fijas que se apagan hacia la izquierda. */
@Composable
internal fun OndaQuieta(modifier: Modifier = Modifier) {
    Canvas(modifier.width(64.dp).height(40.dp)) {
        val n = 16
        val paso = size.width / n
        for (i in 0 until n) {
            val h = (6f + 28f * kotlin.math.abs(kotlin.math.sin(i * 1.7f) * kotlin.math.cos(i * 0.45f))) / 40f * size.height
            val alfa = 0.28f * (i + 1f) / n * 1.6f
            drawRoundRect(
                Color.White.copy(alpha = alfa.coerceAtMost(0.32f)),
                topLeft = androidx.compose.ui.geometry.Offset(i * paso, (size.height - h) / 2),
                size = androidx.compose.ui.geometry.Size(paso * 0.5f, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(paso * 0.25f),
            )
        }
    }
}
