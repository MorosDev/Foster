package dev.moros.onix.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.ResultadosBusqueda
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.hayInternet
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal data class BusquedaExplorar(val resultados: ResultadosBusqueda = ResultadosBusqueda(), val terminada: Boolean = false)

@Composable
internal fun recordarBusqueda(texto: String?, intento: Int): BusquedaExplorar = key(texto, intento) {
    val context = LocalContext.current
    val estado by produceState(BusquedaExplorar(), texto, intento) {
        if (texto == null) return@produceState
        if (hayInternet(context)) {
            YouTubeMusica.buscarPorSecciones(context, texto).collect { value = BusquedaExplorar(it) }
        }
        value = value.copy(terminada = true)
    }
    estado
}

@Composable
internal fun completarFilaVisible(pista: Recomendacion, turnos: Semaphore): Recomendacion {
    val id = pista.ytId ?: return pista
    if (pista.artista.isNotBlank()) return pista
    val context = LocalContext.current
    return key(pista) {
        val resultado by produceState(pista, pista) {
            val datos = turnos.withPermit { YouTubeMusica.detalles(context, id) }
            if (datos != null) value = pista.copy(artista = datos.first, duracion = datos.second)
        }
        resultado
    }
}

internal enum class RadioExplorar { EN_VIVO, DE_ARTISTAS }

internal fun LazyListScope.seccionRadio(tipo: RadioExplorar, contenido: @Composable () -> Unit) =
    itemSuave(key = tipo.name, contenido = contenido)
