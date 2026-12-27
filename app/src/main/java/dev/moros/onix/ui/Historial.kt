package dev.moros.onix.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Radios
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.songUri
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** Una escucha del historial. La misma varias veces seguidas (repetir una) va en un solo renglón, con la hora de la última. */
internal class Oida(val escucha: Escucha, val veces: Int) {
    val clave get() = "h-${escucha.inicio}-${escucha.id}"
}

internal class DiaDeHistorial(val dia: LocalDate, val oidas: List<Oida>)

/** Todo lo escuchado, de lo último a lo primero y partido por día. */
internal fun historialPorDia(escuchas: List<Escucha>, zona: ZoneId = ZoneId.systemDefault()): List<DiaDeHistorial> {
    val dias = LinkedHashMap<LocalDate, MutableList<Oida>>()
    escuchas.sortedByDescending { it.inicio }.distinctBy { it.inicio to it.id }.forEach { e ->
        val delDia = dias.getOrPut(Instant.ofEpochMilli(e.inicio).atZone(zona).toLocalDate()) { ArrayList() }
        val ultima = delDia.lastOrNull()
        // La dejaste a medias, se cerró la app y la seguiste: es la misma vez en dos pedazos.
        val otroPedazo = e.fin == "salida" && !e.completa
        if (ultima != null && ultima.escucha.id == e.id) delDia[delDia.lastIndex] = Oida(ultima.escucha, ultima.veces + if (otroPedazo) 0 else 1)
        else delDia += Oida(e, 1)
    }
    return dias.map { (d, l) -> DiaDeHistorial(d, l) }
}

private val ESTE_ANIO = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale("es", "MX"))
private val OTRO_ANIO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale("es", "MX"))

internal fun nombreDelDia(dia: LocalDate, hoy: LocalDate): String = when {
    dia == hoy -> "Hoy"
    dia == hoy.minusDays(1) -> "Ayer"
    dia.year == hoy.year -> dia.format(ESTE_ANIO).replaceFirstChar { it.uppercase() }
    else -> dia.format(OTRO_ANIO)
}

@Composable
internal fun rememberHistorial(): List<DiaDeHistorial> {
    val anotadas = PlayLog.version
    return rememberEnFondo("historial", listOf(anotadas, PlayLog.enMemoria?.size, ZoneId.systemDefault()), emptyList()) { historialPorDia(PlayLog.enMemoria.orEmpty()) }
}

/** La canción de una escucha: la tuya si sigue en el celular, la de internet, o null si era un archivo que ya no está. */
internal fun cancionDe(e: Escucha, porId: Map<Long, Song>): Song? = porId[e.id] ?: e.comoGuardada()?.let { Remotas.registrar(it) }

/** La que suena va arriba aunque todavía no se anote, menos cuando es la última anotada: saldría dos veces. */
internal fun laDeAhorita(player: PlayerState, dias: List<DiaDeHistorial>): Song? =
    player.song?.takeIf { s -> !Radios.esRadio(s) && dias.firstOrNull()?.oidas?.firstOrNull()?.escucha?.id != s.id }

private fun horaDe(c: Context, ms: Long): String = DateFormat.getTimeFormat(c).format(Date(ms))

/** Los renglones del historial, adentro de la lista de la Biblioteca. */
internal fun LazyListScope.historial(
    dias: List<DiaDeHistorial>,
    porId: Map<Long, Song>,
    player: PlayerState,
    hoy: LocalDate,
    onPlay: (List<Song>, Int) -> Unit,
    /** Pausa o sigue la que suena. */
    onAlternar: () -> Unit,
    onMenu: (Song) -> Unit,
    onAPlaylist: ((Song) -> Unit)?,
    onBuscar: ((String) -> Unit)?,
) {
    val ahorita = laDeAhorita(player, dias)
    // Tocar una sigue con las que oíste antes que ella, como en cualquier lista. Se arma al tocarla: son miles.
    fun desde(d: Int, i: Int) {
        val siguen = dias[d].oidas.drop(i) + dias.drop(d + 1).flatMap { it.oidas }
        val cola = siguen.asSequence().mapNotNull { cancionDe(it.escucha, porId) }.distinctBy { it.id }.take(COLA_DEL_HISTORIAL).toList()
        if (cola.isNotEmpty()) onPlay(cola, 0)
    }
    // Lo de hoy va primero aunque hoy solo haya sonado la que está puesta.
    val hoyVacio = if (ahorita != null && dias.firstOrNull()?.dia != hoy) listOf(DiaDeHistorial(hoy, emptyList())) else emptyList()
    val corrido = hoyVacio.size
    (hoyVacio + dias).forEachIndexed { n, dia ->
        val d = n - corrido
        val conAhorita = ahorita.takeIf { dia.dia == hoy }
        item(key = "h-dia-${dia.dia}") { TituloTramo(nombreDelDia(dia.dia, hoy), dia.oidas.sumOf { it.veces } + if (conAhorita != null) 1 else 0) }
        if (conAhorita != null) item(key = "h-ahorita") {
            FilaCancionBib(
                conAhorita, isCurrent = true, isPlaying = player.isPlaying, tarjeta = false, onClick = onAlternar, onLongClick = { onMenu(conAhorita) }, conMenu = true,
                sub = listOf(if (player.isPlaying) "Ahora" else "En pausa", conAhorita.artist).filter { it.isNotBlank() }.joinToString(" · "),
            )
        }
        items(dia.oidas.withIndex().toList(), key = { it.value.clave }) { (i, oida) ->
            val e = oida.escucha
            val contexto = LocalContext.current
            val hora = remember(e.inicio) { horaDe(contexto, e.inicio) }
            val suya = remember(e, porId) { cancionDe(e, porId) }
            val primera = ahorita == null && d == 0 && i == 0
            if (suya == null) {
                // El archivo ya no está: queda el renglón, y tocarlo la busca en internet.
                val perdida = remember(e) { Song(e.id, songUri(e.id), e.titulo, e.artista, "", e.duracionMs) }
                FilaCancionBib(perdida, isCurrent = false, isPlaying = false, tarjeta = false, onClick = { onBuscar?.invoke("${e.titulo} ${e.artista}".trim()) }, onLongClick = {},
                    sub = "$hora · Ya no está en tu celular", modifier = Modifier.alpha(0.6f))
            } else Deslizable(
                clave = oida.clave, derecha = null,
                izquierda = onAPlaylist?.let { f -> AccionDeslizar("A una playlist", Icons.AutoMirrored.Outlined.PlaylistAdd, peligro = false, seVa = false) { f(suya) } },
            ) {
                FilaCancionBib(
                    suya, isCurrent = primera && player.song?.id == suya.id, isPlaying = player.isPlaying, tarjeta = false,
                    onClick = { if (primera && player.song?.id == suya.id) onAlternar() else desde(d, i) }, onLongClick = { onMenu(suya) }, conMenu = true,
                    // La hora va primero: un artista de nombre largo no se la come.
                    sub = listOf(hora, if (oida.veces > 1) "${oida.veces} veces" else "", suya.artist).filter { it.isNotBlank() }.joinToString(" · "),
                )
            }
        }
    }
}

private const val COLA_DEL_HISTORIAL = 200

@Composable
internal fun SinHistorial() {
    val o = Onix.current
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText("Aún no has escuchado nada", size = o.text(16), color = o.palette.textPrimary, weight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        OnixText("Pon una canción y va a salir aquí", size = o.text(13), color = o.palette.textSecondary)
    }
}
