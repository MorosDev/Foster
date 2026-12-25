package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.EstiloMixFuera
import dev.moros.onix.data.Song
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CaraInicio
import dev.moros.onix.theme.InicioElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.SeccionInicio
import dev.moros.onix.theme.inicio

/** Ajustes → Apariencia → Inicio: cada cara con lo tuyo de hoy. [tuyas] = de dónde salen las portadas si hoy no ha llegado nada. */
@Composable
internal fun PaginaInicio(tuyas: PlayerState) {
    val context = LocalContext.current
    val deReserva = remember(tuyas) { (listOfNotNull(tuyas.song) + tuyas.upNext.map { it.song }).distinctBy { it.id }.take(10) }
    MuestrasDeDos(CaraInicio.entries, InicioElegido.cara, { it.nombre }, { it.corto }, onElegir = { InicioElegido.elegir(context, it) }) { c, m ->
        EnChico(m) { alto -> InicioDeMuestra(c, alto, deReserva) }
    }
}

/** Lo de arriba del Inicio y las dos secciones que más cambian: es lo que cabe en una pantalla. */
@Composable
private fun InicioDeMuestra(cara: CaraInicio, alto: Dp, deReserva: List<Song>) {
    val lo = LoDelInicio
    val quieto = remember { PlayerState() }
    Box(Modifier.fillMaxSize().background(Onix.inicio.fondo)) {
        ConCara(cara) {
            val deHoy = if (cara == CaraInicio.TOCADISCOS) null else {
                val las = if (lo.hoy.isEmpty()) remember(deReserva) { deReserva.map { UnaDeHoy(it, "Para ti", null) } } else rememberLasDeHoy(lo.hoy)
                rememberDeHoy(las, quieto, remember(alto) { PantallaInicio(360.dp, alto, 24.dp, 144.dp) })
            }
            if (deHoy != null) FondoDeInicio(cara, deHoy) { 0.dp }
            Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true)) {
                if (deHoy != null) CabezaDeInicio(cara, deHoy, lo.perfil)
                else TocadiscosInicio(lo.hoy, quieto, lo.perfil, { _, _ -> }, {}, {}, {}, arriba = 24.dp)
                cara.orden.filter { it == SeccionInicio.ACCESOS || it == SeccionInicio.MIXES }.forEach { s ->
                    if (s == SeccionInicio.ACCESOS && lo.accesos.size >= 4) AccesosDe(cara, lo.accesos) {}
                    if (s == SeccionInicio.MIXES && lo.mixes.isNotEmpty()) MixesDe(cara, MixesAfuera(lo.mixes), EstiloMixFuera.INICIO)
                }
            }
        }
    }
}
