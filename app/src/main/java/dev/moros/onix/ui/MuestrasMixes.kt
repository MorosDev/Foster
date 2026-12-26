package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.AparienciaMix
import dev.moros.onix.data.EstiloMix
import dev.moros.onix.data.EstiloMixFuera
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Song
import dev.moros.onix.data.porQueDelMix
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CaraInicio
import dev.moros.onix.theme.InicioElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio

/** De ancho por alto: los mixes ocupan media pantalla y con el alto de un celular entero quedaría un hueco. */
private const val FORMA_DE_FUERA = 360f / 584f

/** Los mixes de hoy o, si aún no hay, unos armados con [tuyas] para que las muestras no salgan vacías. */
@Composable
private fun mixesDeMuestra(tuyas: PlayerState): List<Mix> = LoDelInicio.mixes.ifEmpty {
    val las = (listOfNotNull(tuyas.song) + tuyas.upNext.map { it.song }).distinctBy { it.id }
    remember(las) { if (las.isEmpty()) emptyList() else mixesDeReserva(las) }
}

internal fun mixesDeReserva(las: List<Song>): List<Mix> = listOf(
    Triple("hora", "Para esta tarde", "Lo que sueles poner a esta hora"),
    Triple("lotuyo", "Lo tuyo de hoy", "Tus favoritas y lo que más suena"),
    Triple("semana", "Tu semana", "Lo que más ha sonado"),
).mapIndexed { i, (id, nombre, que) -> Mix(id, nombre, que, List(las.size) { las[(it + i * 2) % las.size] }) }

/** Ajustes → Apariencia → Mixes por fuera: cómo salen en el Inicio que traes. */
@Composable
internal fun PaginaMixesFuera(tuyas: PlayerState) {
    val context = LocalContext.current
    val mixes = mixesDeMuestra(tuyas)
    MuestrasDeDos(EstiloMixFuera.entries, AparienciaMix.fuera, { it.nombre }, { it.corto }, onElegir = { AparienciaMix.elegirFuera(context, it) }, forma = FORMA_DE_FUERA) { f, m ->
        EnChico(m) { alto -> MixesDeMuestra(f, alto, mixes) }
    }
}

@Composable
private fun MixesDeMuestra(fuera: EstiloMixFuera, alto: Dp, mixes: List<Mix>) {
    val cara = InicioElegido.cara
    val lo = LoDelInicio
    val quieto = remember { PlayerState() }
    Box(Modifier.fillMaxSize().background(Onix.inicio.fondo)) {
        ConCara(cara) {
            val deReserva = remember(mixes) { mixes.firstOrNull()?.canciones.orEmpty().take(1).map { UnaDeHoy(it, "", null) } }
            val deHoy = rememberDeHoy(if (lo.hoy.isEmpty()) deReserva else rememberLasDeHoy(lo.hoy), quieto, remember(alto) { PantallaInicio(360.dp, alto, 24.dp, 144.dp) })
            ConHoja(cara, deHoy) {
                // Con la lista ya bajada, que es donde van los mixes.
                FondoDeInicio(cara, deHoy) { if (cara == CaraInicio.TOCADISCOS) alto else 0.dp }
                Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true)) {
                    if (mixes.isNotEmpty()) MixesDe(cara, MixesAfuera(mixes), fuera)
                    Spacer(Modifier.height(8.dp))
                    if (lo.accesos.size >= 4) AccesosDe(cara, lo.accesos) {}
                }
            }
        }
    }
}

/** Ajustes → Apariencia → Mixes por dentro: el primero de hoy, abierto en cada estilo. */
@Composable
internal fun PaginaMixes(tuyas: PlayerState) {
    val context = LocalContext.current
    val mixes = mixesDeMuestra(tuyas)
    MuestrasDeDos(EstiloMix.entries, AparienciaMix.estilo, { it.nombre }, { if (it == EstiloMix.CARTA) "Predeterminada" else it.corto }, onElegir = { AparienciaMix.elegir(context, it) }) { estilo, m ->
        // Tapado = las animaciones que nunca paran se quedan quietas: once pantallas moviéndose a la vez trababan la página.
        if (mixes.isNotEmpty()) EnChico(m) { CompositionLocalProvider(LocalTapado provides true, LocalEspacioMini provides 144.dp) { MixDeMuestra(estilo, mixes) } }
    }
}

@Composable
private fun MixDeMuestra(estilo: EstiloMix, mixes: List<Mix>) {
    val m = mixes.first()
    val quieto = remember { PlayerState() }
    MixPorDentro(
        mix = m, canciones = m.canciones, estilo = estilo, player = quieto, sonandoAqui = false, porQue = remember(m) { porQueDelMix(m, emptySet()) }, nuevas = emptySet(), todos = mixes,
        guardado = false, faltan = 0, avanceDescarga = null, onBack = {}, onPlay = { _, _, _ -> }, onQuitarAleatorio = {}, onTogglePlay = {}, onSiguiente = {}, onSongMenu = {}, onGuardar = {},
        onDescargar = {}, onDetenerDescarga = {}, onCompartir = {}, onPlayNext = {}, onAddToQueue = {}, onAbrirMix = {},
    )
}
