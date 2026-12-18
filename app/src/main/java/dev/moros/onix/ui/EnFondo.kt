package dev.moros.onix.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Lo ya calculado por pantalla (mixes, accesos, filas…), vivo mientras la app está abierta. Así, al regresar a una
 * pestaña se pinta al instante lo de la última vez y no se recalcula si nada cambió.
 */
private object Calculados {
    class Guardado(val claves: List<Any?>, val valor: Any?)

    val mapa = ConcurrentHashMap<String, Guardado>()
}

/**
 * Calcula [calcular] FUERA del hilo de la pantalla (no traba toques ni animaciones) y lo recuerda con [etiqueta].
 * Mientras se calcula se muestra lo de la vez anterior (o [inicial] la primera vez). Se vuelve a calcular solo si
 * cambia alguna de [claves]. Ojo: [calcular] no debe leer estado de Compose que no esté en [claves].
 */
@Composable
fun <T> rememberEnFondo(etiqueta: String, claves: List<Any?>, inicial: T, calcular: () -> T): T {
    val estado = remember(etiqueta) {
        @Suppress("UNCHECKED_CAST")
        mutableStateOf(Calculados.mapa[etiqueta]?.let { it.valor as T } ?: inicial)
    }
    LaunchedEffect(etiqueta, claves) {
        val previo = Calculados.mapa[etiqueta]
        if (previo != null && previo.claves == claves) {
            @Suppress("UNCHECKED_CAST")
            estado.value = previo.valor as T
            return@LaunchedEffect
        }
        val nuevo = withContext(Dispatchers.Default) { calcular() }
        Calculados.mapa[etiqueta] = Calculados.Guardado(claves, nuevo)
        estado.value = nuevo
    }
    return estado.value
}

/**
 * Lo que llega de internet mientras ves la pantalla no la mueve: se toma el valor en cuanto está [listo] y desde
 * ahí se queda fijo hasta que salgas y vuelvas (o cambie [clave]). Mientras no esté listo, se sigue lo que llegue.
 */
@Composable
fun <T> rememberAlEntrar(vivo: T, clave: Any? = Unit, listo: (T) -> Boolean): T {
    val caja = remember(clave) { CajaFija() }
    if (!caja.fijo && listo(vivo)) {
        caja.valor = vivo
        caja.fijo = true
    }
    @Suppress("UNCHECKED_CAST")
    return if (caja.fijo) caja.valor as T else vivo
}

private class CajaFija {
    var valor: Any? = null
    var fijo = false
}
