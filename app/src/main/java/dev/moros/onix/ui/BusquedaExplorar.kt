package dev.moros.onix.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import dev.moros.onix.data.ResultadosBusqueda
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.hayInternet
import androidx.compose.runtime.remember
import dev.moros.onix.data.Servicio
import dev.moros.onix.data.MemoriaBusqueda

internal data class BusquedaExplorar(val resultados: ResultadosBusqueda = ResultadosBusqueda(), val terminada: Boolean = false)

// Solo dura mientras Explorar siga en composición. No se guardan errores ni búsquedas parciales.
@Composable
internal fun recordarBusqueda(texto: String?, intento: Int): BusquedaExplorar {
    val context = LocalContext.current
    val activo = Servicio.YOUTUBE.activo
    val memoria = remember(activo, intento) { MemoriaBusqueda { android.os.SystemClock.elapsedRealtime() } }
    val consulta = texto?.trim()?.takeIf { it.isNotBlank() }
    return key(consulta, intento, activo) {
        val estado by produceState(BusquedaExplorar()) {
            if (consulta == null || !activo) {
                value = BusquedaExplorar(terminada = true)
                return@produceState
            }
            val previo = memoria.leer(consulta)
            if (previo != null) {
                value = BusquedaExplorar(previo, true)
                return@produceState
            }
            if (hayInternet(context)) {
                YouTubeMusica.buscarPorSecciones(context, consulta).collect { value = BusquedaExplorar(it) }
                memoria.guardar(consulta, value.resultados)
            }
            value = value.copy(terminada = true)
        }
        estado
    }
}

internal enum class RadioExplorar { EN_VIVO, DE_ARTISTAS }

internal fun LazyListScope.seccionRadio(tipo: RadioExplorar, contenido: @Composable () -> Unit) =
    itemSuave(key = tipo.name, contenido = contenido)
