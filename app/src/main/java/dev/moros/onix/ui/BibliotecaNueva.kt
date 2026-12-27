package dev.moros.onix.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.biblioteca

/** Un acceso de la Biblioteca: color propio, ícono y la foto de lo más reciente que hay adentro. */
internal data class AccesoBib(val filtro: Filtro, val icono: ImageVector, val color: Color)

internal val ACCESOS_BIB = listOf(
    AccesoBib(Filtro.FAVORITAS, Icons.Outlined.FavoriteBorder, Color(0xFFE5484D)),
    AccesoBib(Filtro.PLAYLISTS, Icons.AutoMirrored.Outlined.PlaylistAdd, Color(0xFFE8A317)),
    AccesoBib(Filtro.ALBUMES, Icons.Outlined.Album, Color(0xFF5B8DEF)),
    AccesoBib(Filtro.ARTISTAS, Icons.Outlined.Person, Color(0xFFC77DDB)),
    AccesoBib(Filtro.DESCARGADAS, Icons.Outlined.Download, Color(0xFF7BC47F)),
)

/** Etiqueta en mayúsculas espaciadas (12, negritas, 0.16 em). */
@Composable
internal fun EtiquetaBib(texto: String, modifier: Modifier = Modifier) {
    val o = Onix.current
    val e = o.biblioteca
    OnixText(
        texto.uppercase(), size = o.text(e.etiqueta), color = o.palette.textSecondary, letterSpacing = e.etiquetaEspaciado,
        weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = modifier,
    )
}

/** Título de sección dentro de una pantalla de la Biblioteca (24 arriba, 32 de alto, 8 abajo). */
@Composable
internal fun SeccionBib(texto: String, derecha: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 8.dp).height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EtiquetaBib(texto, Modifier.weight(1f))
        derecha?.invoke()
    }
}

/** "24 canciones · 2 álbumes" (con singular). */
internal fun subArtista(l: List<Song>): String {
    val albumes = l.map { it.album }.filter { it.isNotBlank() }.distinct().size
    return cuantas(l.size) + if (albumes > 0) " · " + (if (albumes == 1) "1 álbum" else "$albumes álbumes") else ""
}

internal data class Grupo(val nombre: String, val sub: String, val canciones: List<Song>)

/** Álbumes o artistas armados con tu música. */
internal fun agrupar(songs: List<Song>, porArtista: Boolean): List<Grupo> =
    if (porArtista) agruparArtistas(songs) else songs.filter { it.album.isNotBlank() }
        .groupBy { it.album }
        .filter { (n, l) -> !albumDeCarpeta(n, l) }
        .map { (n, l) -> Grupo(n, l.first().artist.ifBlank { "Álbum" } + " · " + cuantas(l.size), l) }
        .sortedBy { it.nombre.lowercase() }

/**
 * Un archivo sin etiqueta de álbum recibe de Android el nombre de su CARPETA como álbum: así una playlist bajada
 * (Download/<lista>/) o la carpeta de descargas salían como "álbumes". Se reconoce porque el álbum se llama igual
 * que la carpeta de todas sus canciones y trae a varios artistas; un disco de verdad guardado en una carpeta con su
 * nombre es de un solo artista y se queda.
 */
private fun albumDeCarpeta(nombre: String, l: List<Song>): Boolean {
    val n = dev.moros.onix.data.normalTexto(nombre)
    if (!l.all { dev.moros.onix.data.normalTexto(dev.moros.onix.data.nombreDeCarpeta(it.carpeta)) == n }) return false
    return l.map { dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it.artist)) }.distinct().size >= 2
}

/** Un grupo por artista; una colaboración cuenta para cada uno de los que la cantan. */
private fun agruparArtistas(songs: List<Song>): List<Grupo> {
    val porClave = LinkedHashMap<String, Pair<String, MutableList<Song>>>()
    songs.forEach { s ->
        dev.moros.onix.data.artistasDe(s.artist).forEach { n ->
            porClave.getOrPut(dev.moros.onix.data.normalTexto(n)) { n to mutableListOf() }.second += s
        }
    }
    return porClave.values.map { (n, l) -> Grupo(n, subArtista(l), l) }.sortedBy { it.nombre.lowercase() }
}

@Composable
internal fun FilaGrupo(g: Grupo, redonda: Boolean, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    FilaArtistaBib(onClick) {
        if (redonda) CirculoArtista { ArtThumb(g.canciones.first(), 56.dp, round = true) }
        else ArtThumb(g.canciones.first(), 56.dp, round = false)
        Spacer(Modifier.width(16.dp))
        TextosArtista(g.nombre, g.sub, Modifier.weight(1f))
        Icon(IconosBib.adelante, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
    }
}


/** Búsquedas recientes de la Biblioteca (las últimas 8, la más nueva primero). */
internal object BusquedasRecientes {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("busquedas_biblioteca", 0)

    fun leer(c: android.content.Context): List<String> =
        prefs(c).getString("lista", "").orEmpty().split("\n").filter { it.isNotBlank() }

    private fun guardar(c: android.content.Context, l: List<String>): List<String> {
        prefs(c).edit().putString("lista", l.joinToString("\n")).apply()
        return l
    }

    fun agregar(c: android.content.Context, texto: String): List<String> =
        guardar(c, (listOf(texto) + leer(c).filter { !it.equals(texto, ignoreCase = true) }).take(8))

    fun quitar(c: android.content.Context, texto: String): List<String> = guardar(c, leer(c).filter { it != texto })

    fun borrar(c: android.content.Context): List<String> = guardar(c, emptyList())
}

/** Lo que se ve al buscar: sin texto, recientes y sugerencias; con texto, resultados por tipo (siempre desde arriba). */
@Composable
internal fun PanelBusqueda(
    consulta: String,
    termino: String,
    songs: List<Song>,
    indice: Map<Long, String>,
    playlists: List<dev.moros.onix.data.Playlist>,
    recientes: List<String>,
    actualId: Long?,
    isPlaying: Boolean,
    onElegirReciente: (String) -> Unit,
    onQuitarReciente: (String) -> Unit,
    onBorrarRecientes: () -> Unit,
    onUsada: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onLongPress: (Song) -> Unit,
    onOpenPlaylist: (dev.moros.onix.data.Playlist) -> Unit,
    cancionesDe: (dev.moros.onix.data.Playlist) -> List<Song>,
    onBuscarEnInternet: ((String) -> Unit)?,
) {
    val o = Onix.current
    val p = o.palette
    val estado = androidx.compose.foundation.lazy.rememberLazyListState()
    // Cada vez que cambia lo escrito, los resultados arrancan desde arriba.
    androidx.compose.runtime.LaunchedEffect(termino) { estado.scrollToItem(0) }
    val sugeridos = androidx.compose.runtime.remember(songs) {
        songs.filter { it.artist.isNotBlank() }.groupBy { it.artist }.entries
            .sortedByDescending { it.value.size }.take(8).map { it.key }
    }
    val canciones = androidx.compose.runtime.remember(termino, songs, indice) {
        if (termino.isEmpty()) emptyList() else songs.filter { s ->
            (indice[s.id] ?: (normalizar(s.title) + "\n" + normalizar(s.artist) + "\n" + normalizar(s.album))).contains(termino)
        }
    }
    val artistas = androidx.compose.runtime.remember(termino, songs) {
        if (termino.isEmpty()) emptyList() else agrupar(songs, true).filter { normalizar(it.nombre).contains(termino) }.take(5)
    }
    val albumes = androidx.compose.runtime.remember(termino, songs) {
        if (termino.isEmpty()) emptyList() else agrupar(songs, false).filter { normalizar(it.nombre).contains(termino) }.take(5)
    }
    val listas = androidx.compose.runtime.remember(termino, playlists) {
        if (termino.isEmpty()) emptyList() else playlists.filter { normalizar(it.nombre).contains(termino) }.take(5)
    }
    androidx.compose.foundation.lazy.LazyColumn(
        state = estado,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp + LocalEspacioMini.current),
    ) {
        if (termino.isEmpty()) {
            if (recientes.isNotEmpty()) {
                item(key = "rec-titulo") {
                    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OnixText("Recientes", size = o.text(13), color = p.textSecondary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        OnixText("Borrar todo", size = o.text(13), color = p.textSecondary, modifier = Modifier.clickableSinOnda(onBorrarRecientes))
                    }
                }
                items(recientes.size, key = { "rec-" + recientes[it] }) { i ->
                    val r = recientes[i]
                    Row(Modifier.fillMaxWidth().height(48.dp).clickableSinOnda { onElegirReciente(r) }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.History, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(16.dp))
                        OnixText(r, size = o.text(15), color = p.textPrimary, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        ControlSlot(size = 40, onClick = { onQuitarReciente(r) }) { Icon(Icons.Filled.Close, "Quitar", tint = p.textSecondary, modifier = Modifier.size(16.dp)) }
                    }
                }
            }
            if (sugeridos.isNotEmpty()) {
                item(key = "sug-titulo-b") {
                    OnixText("Prueba con", size = o.text(13), color = p.textSecondary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 8.dp).wrapContentHeight(Alignment.CenterVertically))
                }
                item(key = "sug-chips") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sugeridos.forEach { a -> Chip(a, selected = false, onClick = { onElegirReciente(a) }) }
                    }
                }
            }
        } else {
            if (canciones.isNotEmpty()) {
                item(key = "t-canciones") { TituloBusqueda("Canciones") }
                items(canciones.size, key = { "c-" + canciones[it].id }) { i ->
                    val song = canciones[i]
                    SongRow(
                        song,
                        isCurrent = song.id == actualId,
                        isPlaying = isPlaying,
                        showDivider = i < canciones.lastIndex,
                        selecting = false,
                        selected = false,
                        onClick = { onUsada(); onPlay(canciones, i) },
                        onLongClick = { onLongPress(song) },
                    )
                }
            }
            if (artistas.isNotEmpty()) {
                item(key = "t-artistas") { TituloBusqueda("Artistas") }
                items(artistas.size, key = { "a-" + artistas[it].nombre }) { i ->
                    FilaGrupo(artistas[i], redonda = true, onClick = { onUsada(); onPlay(artistas[i].canciones, 0) })
                }
            }
            if (albumes.isNotEmpty()) {
                item(key = "t-albumes") { TituloBusqueda("Álbumes") }
                items(albumes.size, key = { "al-" + albumes[it].nombre }) { i ->
                    FilaGrupo(albumes[i], redonda = false, onClick = { onUsada(); onPlay(albumes[i].canciones, 0) })
                }
            }
            if (listas.isNotEmpty()) {
                item(key = "t-playlists") { TituloBusqueda("Playlists") }
                items(listas.size, key = { "p-" + listas[it].id }) { i ->
                    PlaylistRow(
                        listas[i], cancionesDe(listas[i]), showDivider = i < listas.lastIndex,
                        onClick = { onUsada(); onOpenPlaylist(listas[i]) }, onLongClick = {},
                    )
                }
            }
            if (canciones.isEmpty() && artistas.isEmpty() && albumes.isEmpty() && listas.isEmpty()) {
                item(key = "nada") {
                    OnixText("No encontré «${consulta.trim()}» en tu música", size = o.text(15), color = p.textSecondary, modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp))
                }
            }
            if (onBuscarEnInternet != null) {
                item(key = "internet-b") { BuscarEnInternet(consulta.trim()) { onUsada(); onBuscarEnInternet(consulta.trim()) } }
            }
        }
    }
}

@Composable
private fun TituloBusqueda(texto: String) {
    val o = Onix.current
    OnixText(texto, size = o.text(13), color = o.palette.textSecondary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 8.dp).wrapContentHeight(Alignment.CenterVertically))
}

/** Fila de artista (72 de alto con línea suave abajo). */
@Composable
internal fun FilaArtistaBib(onClick: () -> Unit, contenido: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val e = Onix.current.biblioteca
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().height(72.dp).tocableHundido(onClick, hundir = 0.98f),
            verticalAlignment = Alignment.CenterVertically,
            content = contenido,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(e.lineaSuave))
    }
}

/** Foto redonda de 56 con su orilla (o la inicial si no hay foto). */
@Composable
internal fun CirculoArtista(contenido: @Composable () -> Unit) {
    val o = Onix.current
    val forma = androidx.compose.foundation.shape.CircleShape
    Box(
        Modifier.size(56.dp).clip(forma).background(o.palette.surface).border(1.dp, o.biblioteca.linea, forma),
        contentAlignment = Alignment.Center,
    ) { contenido() }
}

@Composable
private fun TextosArtista(nombre: String, sub: String, modifier: Modifier) {
    val o = Onix.current
    val p = o.palette
    Column(modifier) {
        OnixText(nombre, size = o.text(16), color = p.textPrimary, align = TextAlign.Start, weight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(2.dp))
        OnixText(sub, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/** Botón "Seguir" / "Siguiendo" (32 de alto, 16 a los lados, letra 13). */
@Composable
internal fun PildoraSeguir(siguiendo: Boolean, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    val forma = RoundedCornerShape(16.dp)
    // Un brinquito al cambiar (no al aparecer): se nota que el toque sí hizo algo.
    val escala = remember { androidx.compose.animation.core.Animatable(1f) }
    var antes by remember { androidx.compose.runtime.mutableStateOf(siguiendo) }
    LaunchedEffect(siguiendo) {
        if (siguiendo != antes) {
            antes = siguiendo
            escala.snapTo(0.9f)
            escala.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 500f))
        }
    }
    Row(
        Modifier.height(32.dp).graphicsLayer { scaleX = escala.value; scaleY = escala.value }
            .tocableHundido(onClick, hundir = 0.94f)
            .background(e.velo, forma)
            .border(1.dp, if (siguiendo) e.lineaSuave else p.textPrimary, forma)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (siguiendo) IconosBib.check else IconosBib.personaMas, null, tint = if (siguiendo) p.textSecondary else p.textPrimary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        OnixText(
            if (siguiendo) "Siguiendo" else "Seguir", size = o.text(13),
            color = if (siguiendo) p.textSecondary else p.textPrimary, weight = FontWeight.Bold,
        )
    }
}

/** Mensaje corto cuando aún no sigues a nadie. */
@Composable
internal fun SinSeguidos() {
    val o = Onix.current
    val p = o.palette
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
            .bordePunteado(o.biblioteca.linea, 16.dp).padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OnixText("Aún no sigues a ningún artista", size = o.text(16), color = p.textPrimary, weight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        OnixText("Sigue a tus favoritos para tenerlos aquí.", size = o.text(13), color = p.textSecondary)
    }
}

@Composable
internal fun OrdenSeguidosSheet(actual: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    OnixSheet(onDismiss) {
        TituloSeccion("ORDENAR ARTISTAS")
        listOf("top" to "Más escuchados", "az" to "De la A a la Z", "za" to "De la Z a la A", "new" to "Recién seguidos").forEach { (clave, nombre) ->
            Row(
                Modifier.fillMaxWidth().clickableSinOnda { onPick(clave) }.padding(horizontal = 8.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnixText(nombre, size = o.text(15), color = if (clave == actual) p.textPrimary else p.textSecondary,
                    weight = if (clave == actual) FontWeight.SemiBold else FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.weight(1f))
                if (clave == actual) Icon(Icons.Filled.Check, null, tint = p.textPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private fun pesoLegible(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 1.0) "%.1f GB".format(gb).replace('.', ',') else "${(bytes / 1_048_576)} MB"
}

/** Cuánto pesan en el celular estos archivos (MediaStore). */
internal fun bytesDe(context: android.content.Context, ids: List<Long>): Long {
    var total = 0L
    ids.chunked(400).forEach { grupo ->
        runCatching {
            context.contentResolver.query(
                android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(android.provider.MediaStore.Audio.Media.SIZE),
                "${android.provider.MediaStore.Audio.Media._ID} IN (${grupo.joinToString(",")})", null, null,
            )?.use { c -> while (c.moveToNext()) total += c.getLong(0) }
        }
    }
    return total
}

/**
 * Resumen de Descargadas: cuánto ocupan, cuánto espacio libre le queda al celular y cuántas son.
 * La barra compara lo descargado contra lo que Foster aún podría usar (lo descargado + lo libre): si el celular está casi
 * lleno, la barra se ve casi llena.
 */
@Composable
internal fun TarjetaDescargadas(ids: List<Long>, canciones: Int, playlistsCompletas: Int) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    val context = androidx.compose.ui.platform.LocalContext.current
    val bytes by androidx.compose.runtime.produceState(0L, ids) {
        value = 0L
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { bytesDe(context, ids) }
    }
    val libre = remember(ids) { runCatching { android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path).availableBytes }.getOrDefault(0L) }
    val fraccion = if (bytes + libre > 0) (bytes.toFloat() / (bytes + libre)).coerceIn(0f, 1f) else 0f
    val animada by androidx.compose.animation.core.animateFloatAsState(fraccion, androidx.compose.animation.core.tween(800, 300), label = "espacio")
    val forma = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            .background(e.tarjeta, forma)
            .border(1.dp, e.lineaSuave, forma).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            OnixText(pesoLegible(bytes), size = o.text(24), color = p.textPrimary, weight = FontWeight.ExtraBold, numerosFijos = false)
            if (libre > 0) {
                Spacer(Modifier.width(8.dp))
                OnixText("· quedan ${pesoLegible(libre)} libres", size = o.text(13), color = p.textSecondary, numerosFijos = false, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(e.lineaSuave)) {
            if (animada > 0f) Box(Modifier.fillMaxWidth(animada).height(8.dp).clip(RoundedCornerShape(4.dp)).background(e.verde))
        }
        Spacer(Modifier.height(12.dp))
        Row {
            OnixText("$canciones", size = o.text(13), color = p.textPrimary, weight = FontWeight.Bold, numerosFijos = false)
            OnixText(if (canciones == 1) " canción" else " canciones", size = o.text(13), color = p.textSecondary)
            Spacer(Modifier.width(24.dp))
            OnixText("$playlistsCompletas", size = o.text(13), color = p.textPrimary, weight = FontWeight.Bold, numerosFijos = false)
            OnixText(if (playlistsCompletas == 1) " playlist completa" else " playlists completas", size = o.text(13), color = p.textSecondary)
        }
    }
}

/** "DESCARGANDO": lo que Foster está bajando ahora, con su avance; tocar el círculo lo detiene. */
@Composable
internal fun DescargandoAhora() {
    val o = Onix.current
    val p = o.palette
    val activas = dev.moros.onix.data.Descargador.descargas.collectAsState().value.filter {
        it.estado == dev.moros.onix.data.EstadoDescarga.DESCARGANDO || it.estado == dev.moros.onix.data.EstadoDescarga.EN_COLA || it.estado == dev.moros.onix.data.EstadoDescarga.GUARDANDO
    }
    if (activas.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        SeccionBib("Descargando")
        activas.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(p.surface, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Download, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    OnixText(d.titulo, size = o.text(16), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(2.dp))
                    OnixText(d.detalle, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                }
                val avance = d.progreso
                val trazo = p.textPrimary
                val pista = o.biblioteca.linea
                ControlSlot(size = 40, onClick = { dev.moros.onix.data.Descargador.cancelar(d.id) }) {
                    Box(
                        Modifier.size(40.dp).drawBehind {
                            val g = 2.5.dp.toPx()
                            val m = 4.dp.toPx()
                            val tam = androidx.compose.ui.geometry.Size(size.width - 2 * m, size.height - 2 * m)
                            val sup = androidx.compose.ui.geometry.Offset(m, m)
                            drawArc(pista, 0f, 360f, false, topLeft = sup, size = tam, style = androidx.compose.ui.graphics.drawscope.Stroke(g))
                            drawArc(trazo, -90f, 360f * avance.coerceIn(0.03f, 1f), false, topLeft = sup, size = tam, style = androidx.compose.ui.graphics.drawscope.Stroke(g, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(10.dp).background(p.textPrimary, RoundedCornerShape(2.dp))) }
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(o.biblioteca.lineaSuave))
        }
    }
}

/** Orilla punteada fina (1 dp). */
internal fun Modifier.bordePunteado(color: Color, radio: androidx.compose.ui.unit.Dp): Modifier = drawBehind {
    val g = 1.dp.toPx()
    drawRoundRect(
        color,
        topLeft = androidx.compose.ui.geometry.Offset(g / 2, g / 2),
        size = androidx.compose.ui.geometry.Size(size.width - g, size.height - g),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radio.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(g, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
    )
}

/**
 * Canción en las pantallas de la Biblioteca. [tarjeta] = fila en tarjeta (Favoritos: 72 de alto, tarjeta con tinte vino);
 * si no, .srow (64 de alto con línea suave abajo). Segunda línea = "Artista · duración"; la que suena lleva la onda sobre la portada.
 */
@Composable
internal fun FilaCancionBib(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    tarjeta: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    derecha: (@Composable () -> Unit)? = null,
    /** Modo selección: la marca va a la derecha y la fila elegida se tiñe. */
    seleccionando: Boolean = false,
    elegida: Boolean = false,
    /** Botón ⋮ a la derecha (abre el mismo menú que mantener presionado). */
    conMenu: Boolean = false,
    /** En Disco, en qué lado del disco va ("A1"): sale a la izquierda, y la duración pasa a la derecha en lugar del ⋮. */
    lado: String? = null,
    /** Lo que dice abajo del título, si no es "artista · duración". */
    sub: String? = null,
    modifier: Modifier = Modifier,
) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    val forma = RoundedCornerShape(16.dp)
    val menuAqui = conMenu && lado == null
    val contenido: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (lado != null) LadoDelDisco(lado, isCurrent)
        Box(Modifier.size(48.dp).clip(if (lado != null) FORMA_FUNDA else RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            if (lado != null) PortadaPlana(song, 64.dp, Modifier.fillMaxSize()) else ArtThumb(song, 48.dp)
            if (isCurrent) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Onda(animada = isPlaying, color = p.textPrimary)
                }
            }
        }
        Spacer(Modifier.width(if (lado != null) 12.dp else 16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(song.title, size = o.text(16), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            val abajo = sub ?: listOf(song.artist, if (lado != null) "" else tiempo(song.durationMs)).filter { it.isNotBlank() }.joinToString(" · ")
            OnixText(abajo, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        when {
            seleccionando -> { Spacer(Modifier.width(16.dp)); Marca(elegida) }
            derecha != null -> { Spacer(Modifier.width(16.dp)); derecha() }
            lado != null -> {
                Spacer(Modifier.width(12.dp))
                OnixText(tiempo(song.durationMs), size = o.text(13), color = p.textSecondary)
            }
            menuAqui -> Box(Modifier.size(40.dp).clickableSinOnda(onLongClick), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MoreVert, "Más opciones", tint = p.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
    if (tarjeta) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).height(72.dp)
                .toqueHundido(onClick, onLongClick, 0.98f)
                .clip(forma)
                .background(e.tarjeta)
                .border(1.dp, if (isCurrent || elegida) e.linea else e.lineaSuave, forma)
                .padding(start = 12.dp, end = if (menuAqui && !seleccionando && derecha == null) 4.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = contenido,
        )
    } else {
        // Sin líneas entre filas: el aire las separa. La que suena (o la elegida) lleva un velo rojo que se desvanece
        // hacia la derecha. El velo ocupa de 8 a 8 dp y el contenido entra 8 más: la portada queda a 16 del borde.
        val marcada = isCurrent || elegida
        Row(
            modifier.fillMaxWidth().height(64.dp)
                .toqueHundido(onClick, onLongClick, 0.98f)
                .clip(forma)
                .then(if (marcada) Modifier.background(Brush.horizontalGradient(listOf(e.filaSonando, e.filaSonando.copy(alpha = 0f)))) else Modifier)
                .padding(start = 8.dp, end = if (menuAqui && !seleccionando && derecha == null) 0.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = contenido,
        )
    }
}
