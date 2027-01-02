package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Avance
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Song
import dev.moros.onix.data.normalTexto
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.biblioteca

/** Cómo se acomodan: como las ordena YouTube Music (de las más escuchadas a las menos) o por nombre. */
private enum class OrdenTodas(val nombre: String) { POPULARES("Populares"), AZ("A–Z") }

/**
 * Todas las canciones de un artista de internet, y nada más: sin portada armada ni botones de playlist. La lista
 * se va llenando mientras llegan las páginas de YouTube Music.
 */
@Composable
internal fun TodasSusCanciones(
    nombre: String,
    canciones: List<Recomendacion>,
    songs: List<Song>,
    cargando: Boolean,
    player: PlayerState,
    sonando: String?,
    avancePorClave: Map<String, Avance>,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onMenu: (Recomendacion) -> Unit,
    onDescargar: (Recomendacion) -> Unit,
    onDetenerDescarga: (Recomendacion) -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    BackHandler(onBack = onBack)
    var orden by rememberSaveable { mutableStateOf(OrdenTodas.POPULARES) }
    val pares = remember(canciones, songs) { canciones.zip(songs) }
    val vistas = remember(pares, orden) {
        if (orden == OrdenTodas.AZ) pares.sortedBy { normalTexto(it.first.titulo) } else pares
    }
    val lista = vistas.map { it.second }
    val estado = rememberLazyListState()
    val encogida by remember { derivedStateOf { estado.firstVisibleItemIndex > 0 || estado.firstVisibleItemScrollOffset > 48 } }

    val tinta = rememberTintaDeArriba()
    val luz = remember(tinta) { LuzDeArriba(tinta) }
    CompositionLocalProvider(LocalLuzDeArriba provides luz) {
    Box(Modifier.fillMaxSize().fondoDeFoster(p.background).then(with(luz) { Modifier.seMide() }).clickableSinOnda {}) {
        LazyColumn(
            state = estado, modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = PaddingValues(top = 56.dp, bottom = 16.dp + LocalEspacioMini.current),
        ) {
            item(key = "cabeza") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    CabezaInterior(nombre, listOfNotNull(
                        "Todas sus canciones",
                        cuantas(canciones.size) + if (cargando) "…" else "",
                        tiempoTotal(songs).takeIf { songs.isNotEmpty() },
                    ).joinToString(" · "))
                }
            }
            item(key = "acciones") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrdenTodas.entries.forEach { op -> PildoraOrdenTodas(op.nombre, op == orden) { orden = op } }
                    Spacer(Modifier.weight(1f))
                    BotonGrisArtista(IconosBib.aleatorio, "Aleatorio", if (lista.isEmpty()) null else ({ onPlay(lista.shuffled(), 0) }))
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(if (lista.isNotEmpty()) o.biblioteca.principal else o.biblioteca.lineaSuave)
                            .then(if (lista.isNotEmpty()) Modifier.tocableHundido({ onPlay(lista, 0) }, 0.9f) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { Icon(IconosBib.play, "Reproducir", tint = o.biblioteca.sobrePrincipal, modifier = Modifier.size(24.dp)) }
                }
            }
            items(vistas, key = { "c-" + it.first.clave }) { (c, _) ->
                FilaResultado(
                    c, sonando == c.clave, player.isPlaying, false,
                    onEscuchar = { onPlay(lista, vistas.indexOfFirst { it.first.clave == c.clave }.coerceAtLeast(0)) },
                    onMantener = { onMenu(c) },
                    onDescargar = { onDescargar(c) },
                    avance = avancePorClave[c.clave],
                    onDetener = { onDetenerDescarga(c) },
                )
            }
            if (cargando) item(key = "cargando") { Column { repeat(3) { SiluetaResultado() } } }
        }
        Box(Modifier.fondoBib(p.background).windowInsetsPadding(WindowInsets.statusBars)) {
            BarraInterior(nombre, encogida, onBack, onBuscar = null)
        }
    }
    }
}

@Composable
private fun PildoraOrdenTodas(texto: String, elegida: Boolean, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
            .background(if (elegida) p.textPrimary else o.biblioteca.lineaSuave)
            .clickableSinOnda(onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        OnixText(texto, size = o.text(14), color = if (elegida) p.background else p.textPrimary, weight = FontWeight.Medium)
    }
}
