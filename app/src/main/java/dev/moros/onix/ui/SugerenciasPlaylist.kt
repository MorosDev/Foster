package dev.moros.onix.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Song
import dev.moros.onix.data.SugerenciasDePlaylist
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.normalTexto
import dev.moros.onix.theme.Onix

/**
 * Canciones parecidas a lo que tiene la playlist (salen de sus propias canciones, ver [SugerenciasDePlaylist]).
 * Se agregan con un toque, o con "Matches" se van viendo de una en una con su muestra.
 */
@Composable
internal fun SugerenciasPlaylist(
    playlistId: String,
    nombre: String,
    canciones: List<Song>,
    onProbar: ((Recomendacion) -> Unit)?,
    onAgregar: (Recomendacion) -> Unit,
    onCola: ((Recomendacion) -> Unit)?,
    /** Pausa lo que suena para escuchar la muestra de un match (si no, sonarían las dos). */
    pausar: () -> Unit = {},
) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val hayRed = dev.moros.onix.data.rememberHayInternet()
    // Cada "ronda" pide con otras semillas; se piden más cuando ya se vieron todas las de la ronda.
    var ronda by remember(playlistId) { mutableIntStateOf(0) }
    // Agregar una canción no vuelve a pedir: cada vuelta son varias búsquedas a YouTube y además cambiaba la lista
    // que estabas viendo. Las semillas nuevas entran en la siguiente ronda.
    val semillas by rememberUpdatedState(canciones)
    val titulo by rememberUpdatedState(nombre)
    val traida = remember(playlistId) { intArrayOf(-1) }
    val pool by produceState<List<Recomendacion>?>(SugerenciasDePlaylist.enMemoria(playlistId), playlistId, ronda, hayRed, canciones.isEmpty()) {
        if (ronda == 0) SugerenciasDePlaylist.enMemoria(playlistId)?.let { value = it; return@produceState }
        if (!hayRed || traida[0] == ronda) return@produceState
        val nuevas = SugerenciasDePlaylist.pedir(context, playlistId, titulo, semillas, ronda)
        value = nuevas
        if (nuevas.isNotEmpty()) traida[0] = ronda
    }
    var vuelta by remember(playlistId, pool) { mutableIntStateOf(0) }
    var agregadas by remember(playlistId) { mutableStateOf(emptySet<String>()) }
    var matches by remember { mutableStateOf(false) }
    val yaEstan = remember(canciones) { canciones.map { normalTexto(it.title) + "|" + normalTexto(artistaPrincipal(it.artist)) }.toSet() }
    val disponibles = remember(pool, agregadas, yaEstan) {
        pool.orEmpty().filter { it.clave !in agregadas && normalTexto(it.titulo) + "|" + normalTexto(artistaPrincipal(it.artista)) !in yaEstan }
    }
    val visibles = remember(disponibles, vuelta) {
        if (disponibles.isEmpty()) emptyList()
        else List(minOf(4, disponibles.size)) { i -> disponibles[(vuelta * 4 + i) % disponibles.size] }
    }

    Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                OnixText("SUGERENCIAS", size = o.text(12), color = p.textSecondary, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                OnixText("Parecidas a lo que tiene esta playlist.", size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
            if (disponibles.size >= 2) {
                Row(
                    Modifier.height(32.dp).clip(CircleShape).background(p.textPrimary.copy(alpha = .1f))
                        .clickableSinOnda { matches = true }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.Style, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                    OnixText("Matches", size = o.text(13), color = p.textPrimary, weight = FontWeight.Bold)
                }
            }
            if (pool != null) ControlSlot(size = 40, onClick = {
                // Al dar la vuelta a todas, se piden otras con nuevas semillas.
                if ((vuelta + 1) * 4 >= disponibles.size) ronda++ else vuelta++
            }) {
                Icon(Icons.Filled.Refresh, "Otras sugerencias", tint = p.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            pool == null -> OnixText(
                if (hayRed) "Buscando canciones que combinen…" else "Las sugerencias aparecen cuando hay internet.",
                size = o.text(13), color = p.textSecondary, align = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            visibles.isEmpty() -> OnixText(
                "No encontré canciones parecidas por ahora.", size = o.text(13), color = p.textSecondary, align = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            else -> visibles.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(64.dp)
                        .then(if (onProbar != null) Modifier.clickableSinOnda { onProbar(r) } else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val img = dev.moros.onix.data.rememberImagenRemota(r.portada)
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(p.border)) { ImagenSuave(img, Modifier.fillMaxSize(), r.titulo) }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        OnixText(r.titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
                        OnixText(r.artista, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.height(32.dp).border(1.dp, p.borderStrong, RoundedCornerShape(16.dp))
                            .clickableSinOnda { onAgregar(r); agregadas = agregadas + r.clave }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { OnixText("+ Agregar", size = o.text(13), color = p.textPrimary, weight = FontWeight.Bold) }
                }
            }
        }
    }

    if (matches) MatchesDePlaylist(
        nombre = nombre,
        canciones = disponibles,
        onAgregar = { onAgregar(it); agregadas = agregadas + it.clave },
        onCola = onCola,
        pausar = pausar,
        cerrar = { matches = false },
    )
}

/** Matches con destino fijo en la playlist: derecha = se agrega, izquierda = se pasa. */
@Composable
private fun MatchesDePlaylist(
    nombre: String,
    canciones: List<Recomendacion>,
    onAgregar: (Recomendacion) -> Unit,
    onCola: ((Recomendacion) -> Unit)?,
    pausar: () -> Unit,
    cerrar: () -> Unit,
) {
    val context = LocalContext.current
    // La ronda se fija al abrir: agregar una canción no debe reordenar las que faltan.
    var ronda by remember { mutableStateOf(rondaMatches(canciones, emptySet(), emptySet())) }
    var vistas by remember { mutableStateOf(emptySet<String>()) }
    var indice by remember { mutableIntStateOf(0) }
    var guardadas by remember { mutableIntStateOf(0) }
    var regresar by remember { mutableStateOf(false) }
    val c = ronda.getOrNull(indice)
    DialogoCompleto(cerrar) { barras ->
        val muestra = rememberMuestraMatch()
        DisposableEffect(c?.clave) { onDispose { muestra.detener() } }
        PantallaMatches(
            c, indice + 1, ronda.size, guardadas, "", false, "Para tu playlist «$nombre»",
            nombre, Icons.Outlined.MusicNote, muestra, cerrar, {}, barras = barras,
            paraTi = {},
            otraRonda = {
                ronda = rondaMatches(canciones, vistas, emptySet())
                indice = 0
                regresar = false
            },
            atras = if (!regresar || indice < 1) null else ({
                indice--
                vistas = vistas - ronda[indice].clave
                regresar = false
            }),
            escuchar = {
                if (c != null) {
                    if (!muestra.activa) pausar()
                    muestra.alternar(c, false)
                }
            },
            cola = {
                if (c != null && onCola != null) {
                    onCola(c)
                    Toast.makeText(context, "Añadida a la cola", Toast.LENGTH_SHORT).show()
                }
            },
            confirmar = { guardar ->
                val pista = c
                if (pista != null) {
                    if (guardar) {
                        onAgregar(pista)
                        guardadas++
                        Toast.makeText(context, "Agregada a $nombre", Toast.LENGTH_SHORT).show()
                    }
                    vistas = vistas + pista.clave
                    regresar = !guardar
                    indice++
                }
            },
            simple = true, titulo = "Matches", volver = "Volver a la playlist",
        )
    }
}
