package dev.moros.onix.ui

import androidx.compose.ui.graphics.lerp
import dev.moros.onix.theme.tarjeta
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.Song
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.biblioteca

/*
 * La pantalla principal de la Biblioteca "Todo junto": una sola lista con Favoritas, Descargas y tus playlists
 * fijadas arriba, y luego playlists, álbumes y artistas por última escucha. Arriba, filtros para ver solo una cosa
 * (Canciones y Descargas cambian la lista a canciones). Tocar algo abre las pantallas de adentro de siempre.
 */

/** Los filtros de arriba. Canciones y Descargas enseñan canciones; los demás, colecciones. */
internal enum class FiltroTodo(val nombre: String, val deCanciones: Boolean = false) {
    PLAYLISTS("Playlists"), ALBUMES("Álbumes"), ARTISTAS("Artistas"), DESCARGAS("Descargas", true), CANCIONES("Canciones", true)
}

internal enum class OrdenTodo(val nombre: String) { RECIENTES("Recientes"), AZ("A–Z") }

/** Un renglón de la lista. [ultima] = cuándo sonó por última vez algo de adentro (0 = nunca), para ordenar. */
internal sealed class ElementoBib(val clave: String, val nombre: String, val ultima: Long) {
    class Favoritas(val cuantas: Int) : ElementoBib("fav", "Favoritas", Long.MAX_VALUE)
    class Descargas(val cuantas: Int) : ElementoBib("desc", "Descargas", Long.MAX_VALUE)
    class DePlaylist(val pl: Playlist, val canciones: List<Song>, val fijada: Boolean, ultima: Long) :
        ElementoBib("pl-" + pl.id, pl.nombre, ultima)
    class DeAlbum(val g: Grupo, ultima: Long) : ElementoBib("al-" + g.nombre + "\u0000" + g.sub, g.nombre, ultima)
    class DeArtista(val g: Grupo, ultima: Long) : ElementoBib("ar-" + g.nombre, g.nombre, ultima)
}

/**
 * Arma la lista. Sin filtro: Favoritas, Descargas y las playlists fijadas siempre arriba; después el resto de las
 * playlists, los álbumes (2+ canciones tuyas) y los artistas que sigues o de los que tienes 3+ canciones (con todos,
 * cientos de artistas taparían lo demás; están completos en su filtro).
 */
internal fun armarTodoJunto(
    filtro: FiltroTodo?,
    orden: OrdenTodo,
    favoritas: Int,
    descargas: Int,
    playlists: List<Playlist>,
    cancionesDe: (Playlist) -> List<Song>,
    fijadas: Collection<String>,
    albumes: List<Grupo>,
    artistas: List<Grupo>,
    ultimas: dev.moros.onix.data.UltimasEscuchas,
    seguidos: Set<String>,
): List<ElementoBib> {
    fun ultimaDe(l: List<Song>) = l.maxOfOrNull { ultimas.de(it.id) } ?: 0L
    val pls = playlists.map { pl ->
        val c = cancionesDe(pl)
        // La última vez que la pusiste a ella, no la última que sonó por otro lado una canción que también tiene.
        val clave = dev.moros.onix.data.claveDePlaylist(pl.id)
        ElementoBib.DePlaylist(pl, c, pl.id in fijadas, c.maxOfOrNull { ultimas.en(clave, it.id) } ?: 0L)
    }
    val albs = albumes.map { ElementoBib.DeAlbum(it, ultimaDe(it.canciones)) }
    val arts = artistas.map { ElementoBib.DeArtista(it, ultimaDe(it.canciones)) }
    val ordenar: (List<ElementoBib>) -> List<ElementoBib> = { l ->
        when (orden) {
            // Lo que nunca sonó va después, por cuándo llegó (la playlist más nueva primero).
            OrdenTodo.RECIENTES -> l.sortedWith(compareByDescending<ElementoBib> { it.ultima }
                .thenByDescending { (it as? ElementoBib.DePlaylist)?.pl?.creada ?: 0L })
            OrdenTodo.AZ -> l.sortedBy { normalizar(it.nombre) }
        }
    }
    return when (filtro) {
        null -> {
            val fijas = ordenar(pls.filter { it.fijada })
            val resto = pls.filter { !it.fijada } + albs +
                arts.filter { comoPrincipal(it.g) >= 3 || normalizar(it.nombre) in seguidos }
            listOf(ElementoBib.Favoritas(favoritas), ElementoBib.Descargas(descargas)) + fijas + ordenar(resto)
        }
        FiltroTodo.PLAYLISTS -> listOf(ElementoBib.Favoritas(favoritas)) + ordenar(pls.filter { it.fijada }) + ordenar(pls.filter { !it.fijada })
        FiltroTodo.ALBUMES -> ordenar(albs)
        FiltroTodo.ARTISTAS -> ordenar(arts)
        else -> emptyList()
    }
}

private const val TITULO_BIBLIOTECA = "Biblioteca"
private val MEDIDAS_TITULO_BIBLIOTECA = MedidasTitulo(24, 14, 1)

/** Arriba: tu foto, "Biblioteca", Rolo, buscar y ajustes. */
@Composable
internal fun CabezaTodoJunto(perfil: Perfil, onOpenPerfil: () -> Unit, onAjustes: () -> Unit, onBuscar: () -> Unit, conRolo: Boolean) {
    val o = Onix.current
    val p = o.palette
    // La foto y los íconos traen su propio aire para el toque: con esto lo que se ve cae en el margen de la pantalla.
    Row(Modifier.aSangre(8.dp).fillMaxWidth().height(56.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        FotoConMenu(perfil, 32.dp, area = 40.dp)
        Spacer(Modifier.width(8.dp))
        // En una pantalla angosta, o con la letra en grande, el título se achica en vez de pegarse a Rolo.
        BoxWithConstraints(Modifier.weight(1f).padding(end = 8.dp)) {
            OnixText(
                TITULO_BIBLIOTECA, size = o.text(rememberTamanoDeTitulo(TITULO_BIBLIOTECA, MEDIDAS_TITULO_BIBLIOTECA, constraints.maxWidth, FontWeight.ExtraBold)),
                color = p.textPrimary, align = TextAlign.Start, weight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, maxLines = 1, numerosFijos = false,
            )
        }
        if (conRolo) BotonRoloBib(Modifier.padding(end = 4.dp))
        Box(Modifier.size(48.dp).clickableSinOnda(onBuscar), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Search, "Buscar en tu música", tint = p.textPrimary, modifier = Modifier.size(24.dp))
        }
        Box(Modifier.size(48.dp).clickableSinOnda(onAjustes), contentAlignment = Alignment.Center) {
            Icon(IconosAjustes.ajustes, "Ajustes", tint = p.textPrimary, modifier = Modifier.size(24.dp))
        }
    }
}

/**
 * Los filtros y la línea de orden; se quedan pegados arriba al bajar. Con un filtro elegido solo queda ése y una ✕
 * para quitarlo. En canciones: el orden de siempre + aleatorio y play; en colecciones: Recientes / A–Z y lista o
 * cuadrícula.
 */
@Composable
internal fun FiltrosTodoJunto(
    filtro: FiltroTodo?,
    onFiltro: (FiltroTodo?) -> Unit,
    orden: OrdenTodo,
    onOrden: () -> Unit,
    rejilla: Boolean,
    onRejilla: () -> Unit,
    /** Solo con canciones: el nombre del orden de canciones, cuántas, y qué hacer. */
    ordenCanciones: String,
    cuantas: Int,
    onOrdenCanciones: () -> Unit,
    onAleatorio: (() -> Unit)?,
    onPlay: (() -> Unit)?,
    onHistorial: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Column(Modifier.aSangre(8.dp).fondoBib(p.background).padding(top = 8.dp, bottom = 8.dp)) {
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (filtro != null) item(key = "quitar") {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).border(1.dp, e.linea, CircleShape).clickableSinOnda { onFiltro(null) },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Close, "Quitar el filtro", tint = p.textPrimary, modifier = Modifier.size(16.dp)) }
            } else item(key = "historial") {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).border(1.dp, e.linea, CircleShape).clickableSinOnda(onHistorial),
                    contentAlignment = Alignment.Center,
                ) { Icon(IconosBib.historial, "Historial", tint = p.textPrimary, modifier = Modifier.size(18.dp)) }
            }
            items(FiltroTodo.entries.filter { filtro == null || it == filtro }, key = { it.name }) { f ->
                val elegido = f == filtro
                val forma = RoundedCornerShape(16.dp)
                Box(
                    Modifier.height(32.dp).clip(forma)
                        .then(if (elegido) Modifier.background(p.textPrimary, forma) else Modifier.border(1.dp, e.linea, forma))
                        .clickableSinOnda { onFiltro(if (elegido) null else f) }.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OnixText(f.nombre, size = 14.sp, color = if (elegido) p.background else p.textPrimary,
                        weight = if (elegido) FontWeight.SemiBold else FontWeight.Normal, numerosFijos = false)
                }
            }
        }
        // Playlists, álbumes y artistas traen su propio orden adentro, por tramos: aquí solo quedan los filtros.
        if (filtro == null || filtro.deCanciones) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val deCanciones = filtro?.deCanciones == true
            Row(
                Modifier.fillMaxHeight().clickableSinOnda(if (deCanciones) onOrdenCanciones else onOrden),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(IconosBib.orden, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                OnixText(if (deCanciones) ordenCanciones else orden.nombre, size = 14.sp, color = p.textPrimary, weight = FontWeight.SemiBold, numerosFijos = false)
                if (deCanciones) OnixText("  ·  $cuantas", size = 14.sp, color = p.textSecondary, numerosFijos = false)
            }
            Spacer(Modifier.weight(1f))
            if (deCanciones) {
                if (onAleatorio != null) Box(
                    Modifier.size(40.dp).clip(CircleShape).background(e.lineaSuave).clickableSinOnda(onAleatorio),
                    contentAlignment = Alignment.Center,
                ) { Icon(IconosBib.aleatorio, "Aleatorio", tint = p.textPrimary, modifier = Modifier.size(18.dp)) }
                if (onPlay != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(40.dp).clip(CircleShape).background(e.principal).tocableHundido(onPlay, 0.9f), contentAlignment = Alignment.Center) {
                        Icon(IconosBib.play, "Reproducir todo", tint = e.sobrePrincipal, modifier = Modifier.size(20.dp))
                    }
                }
            } else {
                Box(Modifier.size(40.dp).clickableSinOnda(onRejilla), contentAlignment = Alignment.Center) {
                    Icon(if (rejilla) IconosBib.orden else Icons.Outlined.GridView, if (rejilla) "Ver en lista" else "Ver en cuadrícula",
                        tint = p.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
        }
    }
}

private val TINTA_FAVORITAS = Color(0xFF3B2A4F)
private val TINTA_DESCARGAS = Color(0xFF1F3D34)

/** El cuadro de cada cosa: Favoritas y Descargas en su color con ícono, playlists con su portada, álbum, artista en círculo. */
@Composable
private fun CuadroElemento(el: ElementoBib, modifier: Modifier, iconoLado: Dp, enFunda: Boolean = false) {
    val forma: Shape = if (el is ElementoBib.DeArtista) CircleShape else if (enFunda) FORMA_FUNDA else RoundedCornerShape(6.dp)
    val linea = Onix.current.biblioteca.linea
    when (el) {
        is ElementoBib.Favoritas, is ElementoBib.Descargas -> {
            val tinta = if (el is ElementoBib.Favoritas) TINTA_FAVORITAS else TINTA_DESCARGAS
            Box(
                modifier.clip(forma).background(Brush.linearGradient(listOf(tinta, lerp(tinta, Color.Black, 0.5f)), start = Offset.Zero, end = Offset.Infinite)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (el is ElementoBib.Favoritas) IconosBib.corazon else IconosRepro.descargar, null, tint = Color.White, modifier = Modifier.size(iconoLado))
            }
        }
        // La misma portada que en todos lados (la que elegiste, o la primera canción); los mixes guardados, en mosaico.
        is ElementoBib.DePlaylist -> PortadaDePlaylistAdentro(el.pl, el.canciones, 96.dp, modifier.clip(forma), mosaicoSiNada = el.pl.mixId != null)
        is ElementoBib.DeAlbum -> Box(modifier.clip(forma).background(linea)) { el.g.canciones.firstOrNull()?.let { PortadaPlana(it, 96.dp, Modifier.fillMaxSize()) } }
        is ElementoBib.DeArtista -> CaraArtista(el.nombre, el.g.canciones.firstOrNull(), modifier)
    }
}

private fun subDe(el: ElementoBib): String = when (el) {
    is ElementoBib.Favoritas -> "Playlist · " + nCanciones(el.cuantas)
    is ElementoBib.Descargas -> nCanciones(el.cuantas) + " · sin conexión"
    is ElementoBib.DePlaylist -> "Playlist · " + nCanciones(el.canciones.size)
    is ElementoBib.DeAlbum -> "Álbum" + (el.g.sub.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
    is ElementoBib.DeArtista -> "Artista · " + nCanciones(el.g.canciones.size)
}

private fun nCanciones(n: Int) = if (n == 1) "1 canción" else "$n canciones"

/** Un renglón de 64: cuadro de 48, nombre (con chincheta si está fijada) y qué es. */
@Composable
internal fun FilaElementoBib(el: ElementoBib, sonando: Boolean, girando: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    val fijada = el is ElementoBib.Favoritas || el is ElementoBib.Descargas || (el is ElementoBib.DePlaylist && el.fijada)
    Row(
        // Sin recortar el renglón: la sombra de las fundas se sale de él y quedaba cortada en cuadro.
        Modifier.fillMaxWidth().height(64.dp)
            .then(if (sonando) Modifier.background(e.filaSonando, RoundedCornerShape(8.dp)) else Modifier)
            .toqueSinOnda(onClick, onLongClick ?: {}).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (DisenoElegido.diseno == Diseno.DISCO && el !is ElementoBib.DeArtista) {
            val primera = when (el) { is ElementoBib.DePlaylist -> el.canciones.firstOrNull(); is ElementoBib.DeAlbum -> el.g.canciones.firstOrNull(); else -> null }
            FundaDeLista(sonando, girando, primera) { CuadroElemento(el, Modifier.fillMaxSize(), 22.dp, enFunda = true) }
        } else CuadroElemento(el, Modifier.size(48.dp), 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (fijada) {
                    Icon(IconosBib.pin, "Fijada", tint = e.acento, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                }
                OnixText(el.nombre, size = 15.sp, color = p.textPrimary, weight = FontWeight.SemiBold, maxLines = 1,
                    align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f, fill = false))
            }
            Spacer(Modifier.height(2.dp))
            OnixText(subDe(el), size = 13.sp, color = p.textSecondary, maxLines = 1, align = TextAlign.Start, numerosFijos = false)
        }
    }
}

/** Una celda de la cuadrícula de 3: cuadro, nombre y qué es. */
@Composable
internal fun CeldaElementoBib(el: ElementoBib, modifier: Modifier, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val o = Onix.current
    val p = o.palette
    val centrado = if (el is ElementoBib.DeArtista) TextAlign.Center else TextAlign.Start
    Column(modifier.toqueSinOnda(onClick, onLongClick ?: {})) {
        CuadroElemento(el, Modifier.fillMaxWidth().aspectRatio(1f), 32.dp)
        Spacer(Modifier.height(8.dp))
        OnixText(el.nombre, size = 13.sp, color = p.textPrimary, weight = FontWeight.SemiBold, maxLines = 1, align = centrado,
            numerosFijos = false, modifier = Modifier.fillMaxWidth())
        OnixText(subDe(el).substringBefore(" · "), size = 12.sp, color = p.textSecondary, maxLines = 1, align = centrado,
            numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

// ---------- Arriba de la lista y adentro de cada filtro ----------

internal enum class OrdenPlTodo(val nombre: String) { RECIENTES("Última escucha"), AZ("A–Z"), MAS("Más canciones") }
internal enum class OrdenArtTodo(val nombre: String) { MAS("Más escuchados"), AZ("A–Z") }

/** "Sigue donde te quedaste": tarjetas de 272 que se deslizan, con "Ibas en la N de M", su rayita y play. */
@Composable
internal fun TarjetasSigue(lista: List<Continuar>, onAbrir: (Continuar) -> Unit, onPlay: (Continuar) -> Unit) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))
        OnixText(
            "Sigue donde te quedaste", size = 16.sp, color = p.textPrimary, weight = FontWeight.Bold, align = TextAlign.Start,
            numerosFijos = false,
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(
            Modifier.aSangre(16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(lista, key = { it.clave }) { c ->
                val forma = RoundedCornerShape(12.dp)
                Row(
                    Modifier.width(272.dp).height(80.dp).tarjeta(forma)
                        .tocableHundido({ onAbrir(c) }, hundir = 0.97f).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)).background(e.linea)) {
                        if (c.playlist != null) PlaylistCover(c.playlist, c.canciones, 56.dp)
                        else c.canciones.firstOrNull()?.let { ArtThumb(it, 56.dp) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        OnixText(c.nombre, size = 15.sp, color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start,
                            numerosFijos = false, modifier = Modifier.fillMaxWidth())
                        OnixText(
                            when {
                                c.aMedias -> "Ibas en la ${c.desde + 1} de ${c.canciones.size}"
                                c.playlist != null -> "Playlist · ${c.canciones.size} canciones"
                                c.artista.isNotBlank() -> "Álbum · ${c.artista}"
                                else -> "Álbum"
                            },
                            size = 13.sp, color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        val f = if (c.aMedias) (c.desde + 1f) / c.canciones.size else 0f
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(e.lineaSuave)) {
                            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(e.acento))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(e.principal).tocableHundido({ onPlay(c) }, 0.9f),
                        contentAlignment = Alignment.Center,
                    ) { Icon(IconosBib.play, "Reproducir ${c.nombre}", tint = e.sobrePrincipal, modifier = Modifier.size(20.dp)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Nombre de un tramo dentro de un filtro ("FIJADAS · 3", "TODOS · 120"). */
@Composable
internal fun TramoTodo(texto: String) {
    Box(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 8.dp)) { EtiquetaBib(texto) }
}

/** Un nombre para ordenarlo, sin los signos con los que empieza: "¿Téo?" va con la T. */
private fun claveAZ(nombre: String): String = normalizar(nombre).let { n -> n.trimStart { !it.isLetterOrDigit() }.ifEmpty { n } }

/** La letra bajo la que va un artista en la A–Z; "#" para números y nombres sin letras. */
internal fun letraAZ(nombre: String): String = claveAZ(nombre).firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "#"

/**
 * El orden de la A–Z. Va primero por letra para que cada una salga UNA vez: su encabezado es una clave de la lista, y
 * una clave repetida cierra la app.
 */
internal val ORDEN_AZ: Comparator<String> = compareBy({ letraAZ(it) != "#" }, { letraAZ(it) }, { claveAZ(it) })

/** Letra de la A–Z entre artistas. */
@Composable
internal fun LetraTodo(letra: String) {
    OnixText(
        letra, size = 13.sp, color = Onix.current.palette.textSecondary, weight = FontWeight.Bold, align = TextAlign.Start,
        numerosFijos = false, modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** "12 h", "40 min" o "" si nunca sonó. */
internal fun horasOidas(ms: Long): String {
    val min = ms / 60_000
    return when {
        min >= 60 -> "${min / 60} h"
        min > 0 -> "$min min"
        else -> ""
    }
}

/** Un artista en renglón: círculo de 48, nombre, "N canciones · 12 h" y flecha. */
@Composable
internal fun FilaArtistaTodo(g: Grupo, oidoMs: Long, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(8.dp)).tocableHundido(onClick, hundir = 0.98f).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CaraArtista(g.nombre, g.canciones.firstOrNull(), Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(g.nombre, size = 15.sp, color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start,
                numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(
                listOf(if (g.canciones.isEmpty()) "Por internet" else nCanciones(g.canciones.size), horasOidas(oidoMs))
                    .filter { it.isNotEmpty() }.joinToString(" · "),
                size = 13.sp, color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
            )
        }
        Icon(IconosBib.adelante, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
    }
}

/** "Los que más pones": círculos de 72 con su nombre y cuánto los has oído. */
@Composable
internal fun CirculosTop(lista: List<Pair<Grupo, Long>>, onAbrir: (Grupo) -> Unit) {
    val o = Onix.current
    val p = o.palette
    LazyRow(
        Modifier.aSangre(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(lista, key = { "top-" + it.first.nombre }) { (g, ms) ->
            Column(Modifier.width(72.dp).tocableHundido({ onAbrir(g) }, hundir = 0.94f), horizontalAlignment = Alignment.CenterHorizontally) {
                CaraArtista(g.nombre, g.canciones.firstOrNull(), Modifier.size(72.dp))
                Spacer(Modifier.height(8.dp))
                OnixText(g.nombre, size = 13.sp, color = p.textPrimary, weight = FontWeight.Medium, maxLines = 1, numerosFijos = false)
                OnixText(horasOidas(ms), size = 12.sp, color = p.textSecondary, maxLines = 1, numerosFijos = false)
            }
        }
    }
}


// ---------- Cuánto escuchas a cada artista ----------

/** Lo que cuenta un invitado ("feat.", la 2.ª voz) contra el artista principal de la canción. */
private const val PESO_INVITADO = 0.2

/** Desde aquí un artista "lo escuchas" aunque tengas pocas canciones suyas. */
private const val OIDO_PARA_CONTAR = 60_000L

/** Un artista sin canciones en tu celular entra si lo has oído al menos esto por internet. */
private const val OIDO_SOLO_INTERNET = 10 * 60_000L

/**
 * Cuánto has oído a cada artista, de TODO tu registro: lo de tu celular y lo de internet (antes solo contaba lo
 * del celular, por id de archivo). El principal se lleva el tiempo completo y un invitado la quinta parte: así
 * quien sale en una colaboración no queda arriba del que la canta.
 */
internal class OidoDeArtistas(
    /** Por [dev.moros.onix.data.normalTexto] del nombre. */
    val ms: Map<String, Long>,
    /** Solo lo que sonó con él de principal: decide si de verdad lo escuchas. */
    val comoPrincipal: Map<String, Long>,
    /** Cómo se escribe su nombre (el que más aparece). */
    val nombres: Map<String, String>,
) {
    fun de(nombre: String): Long = ms[dev.moros.onix.data.normalTexto(nombre)] ?: 0L
}

internal fun oidoDeArtistas(escuchas: List<dev.moros.onix.data.Escucha>): OidoDeArtistas {
    val ms = HashMap<String, Double>()
    val principal = HashMap<String, Long>()
    val formas = HashMap<String, HashMap<String, Int>>()
    escuchas.forEach { e ->
        if (e.escuchadoMs <= 0L) return@forEach
        dev.moros.onix.data.artistasDe(e.artista).forEachIndexed { i, n ->
            val k = dev.moros.onix.data.normalTexto(n)
            if (k.isEmpty()) return@forEachIndexed
            ms[k] = (ms[k] ?: 0.0) + e.escuchadoMs * (if (i == 0) 1.0 else PESO_INVITADO)
            if (i == 0) principal[k] = (principal[k] ?: 0L) + e.escuchadoMs
            formas.getOrPut(k) { HashMap() }.merge(n, 1, Int::plus)
        }
    }
    return OidoDeArtistas(
        ms.mapValues { it.value.toLong() },
        principal,
        formas.mapValues { (_, f) -> f.maxByOrNull { it.value }!!.key },
    )
}

/** Cuántas canciones del grupo canta él de principal (no de invitado). */
internal fun comoPrincipal(g: Grupo): Int {
    val k = dev.moros.onix.data.normalTexto(g.nombre)
    return g.canciones.count { s -> dev.moros.onix.data.artistasDe(s.artist).firstOrNull()?.let { dev.moros.onix.data.normalTexto(it) } == k }
}

/**
 * Los artistas del filtro Artistas: los que cantan 2 o más de tus canciones, los que de verdad escuchas y los que
 * sigues. Quien solo sale de invitado en una canción no aparece aquí (sí al buscar). Se suman los que oyes mucho
 * por internet aunque no tengas nada suyo en el celular.
 */
internal fun artistasDelFiltro(locales: List<Grupo>, oido: OidoDeArtistas, seguidos: Set<String>): List<Grupo> {
    val claves = HashSet<String>()
    val tuyos = locales.filter { g ->
        val k = dev.moros.onix.data.normalTexto(g.nombre)
        claves += k
        comoPrincipal(g) >= 2 || (oido.comoPrincipal[k] ?: 0L) >= OIDO_PARA_CONTAR || k in seguidos
    }
    val deInternet = oido.comoPrincipal.filter { (k, v) -> k !in claves && (v >= OIDO_SOLO_INTERNET || k in seguidos) }
        .mapNotNull { (k, _) -> oido.nombres[k]?.let { Grupo(it, "", emptyList()) } }
    return tuyos + deInternet
}


// ---------- Luz de lo que suena detrás de las barras pegadas ----------

/** La luz del color de lo que suena que la principal pinta detrás de todo, y dónde queda la pantalla. */
internal class LuzBiblioteca(val color: Color, val radio: Dp) {
    var caja by androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
}

internal val LocalLuzBiblioteca = androidx.compose.runtime.staticCompositionLocalOf<LuzBiblioteca?> { null }

/**
 * Fondo de una barra que se pega arriba. La barra tiene que tapar la lista que pasa por debajo, pero un carbón liso
 * dejaba un rectángulo más oscuro cortando la luz: aquí pinta encima de su carbón el mismo pedazo de luz que hay
 * detrás, y no se nota la orilla.
 */
@Composable
internal fun Modifier.fondoBib(color: Color): Modifier {
    val luz = LocalLuzBiblioteca.current ?: return background(color)
    var donde by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { donde = it.positionInRoot() }
        .drawBehind {
            drawRect(color)
            val c = luz.caja
            drawRect(
                Brush.radialGradient(
                    listOf(luz.color, Color.Transparent),
                    center = Offset(c.center.x - donde.x, c.top - donde.y),
                    radius = luz.radio.toPx(),
                ),
            )
        }
}
