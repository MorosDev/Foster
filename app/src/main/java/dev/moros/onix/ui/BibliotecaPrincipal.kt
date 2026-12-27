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
import dev.moros.onix.data.claveDePlaylist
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
    val aMedias: Boolean get() = vaAMedias(desde, canciones.size)
}

internal fun vaAMedias(desde: Int, cuantas: Int) = desde in 1 until cuantas - 1

/** Un mismo rato oyendo música. */
internal const val RATO_MS = 3 * 60 * 60 * 1000L

/**
 * Las playlists fijadas primero y luego las playlists y álbumes que oíste más recientemente, con la canción
 * en la que ibas. Se arma con el registro de escuchas: no guarda nada aparte.
 */
internal fun sigueDondeTeQuedaste(
    playlists: List<Playlist>,
    cancionesDe: (Playlist) -> List<Song>,
    albumes: List<Grupo>,
    fijadas: Set<String>,
    ultimas: dev.moros.onix.data.UltimasEscuchas,
    maximo: Int = 8,
): List<Continuar> {
    fun cuando(l: List<Song>, ultima: (Long) -> Long): Pair<Long, Int> {
        var mejor = 0L
        var indice = 0
        l.forEachIndexed { i, s -> val t = ultima(s.id); if (t > mejor) { mejor = t; indice = i } }
        return mejor to indice
    }
    val candidatas = ArrayList<Pair<Continuar, Long>>()
    playlists.filter { it.grimorio == null }.forEach { pl ->
        val l = cancionesDe(pl)
        if (l.isEmpty()) return@forEach
        val fijada = pl.id in fijadas
        // Solo lo que sonó desde ella: una canción suya puesta suelta no es ir a la mitad de la playlist.
        val (t, i) = cuando(l) { ultimas.en(claveDePlaylist(pl.id), it) }
        if (t == 0L && !fijada) return@forEach
        candidatas += Continuar("pl-" + pl.id, pl.nombre, pl, l, i, fijada, "") to t
    }
    albumes.forEach { g ->
        val (t, i) = cuando(g.canciones, ultimas::de)
        // Un álbum no se anota como lista: cuenta si oíste al menos dos suyas en el mismo rato.
        if (t == 0L || g.canciones.count { s -> kotlin.math.abs(ultimas.de(s.id) - t) < RATO_MS } < 2) return@forEach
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
