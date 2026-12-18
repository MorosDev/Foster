package dev.moros.onix.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Arrastrar para reordenar dentro de una LazyColumn, tomando la fila de su asa.
 * La fila sigue al dedo; cuando su centro pasa sobre otra, se piden cambiar de lugar
 * ([onMove]) y la lista se reacomoda. Cerca de los bordes la lista se desplaza sola.
 */
@Stable
class ReorderState internal constructor(
    private val lista: LazyListState,
    private val scope: CoroutineScope,
    private val zonaBordePx: Float,
    private val sePuedeMover: (Any) -> Boolean,
    private val onMove: (desde: Any, hacia: Any) -> Unit,
    private val onEnd: (Any) -> Unit,
) {
    /** La fila que se está arrastrando (su key), o null. */
    var arrastrando by mutableStateOf<Any?>(null)
        private set

    private var inicio by mutableIntStateOf(0)
    private var recorrido by mutableFloatStateOf(0f)
    private var autoDesplazar: Job? = null

    private val actual: LazyListItemInfo?
        get() = lista.layoutInfo.visibleItemsInfo.firstOrNull { it.key == arrastrando }

    /** Cuánto se dibuja desplazada la fila arrastrada respecto a su lugar en la lista. */
    val desplazamiento: Float
        get() = actual?.let { inicio + recorrido - it.offset } ?: 0f

    fun empezar(key: Any) {
        val fila = lista.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        arrastrando = key
        inicio = fila.offset
        recorrido = 0f
        autoDesplazar?.cancel()
        autoDesplazar = scope.launch {
            while (isActive) {
                val paso = pasoDeBorde()
                if (paso != 0f) {
                    lista.scrollBy(paso)
                    revisar()
                }
                delay(16)
            }
        }
    }

    fun arrastrar(dy: Float) {
        recorrido += dy
        revisar()
    }

    fun terminar() {
        val key = arrastrando
        autoDesplazar?.cancel()
        autoDesplazar = null
        arrastrando = null
        recorrido = 0f
        if (key != null) onEnd(key)
    }

    private fun revisar() {
        val fila = actual ?: return
        val centro = (inicio + recorrido + fila.size / 2f).toInt()
        val destino = lista.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != fila.key && sePuedeMover(it.key) && centro in it.offset..(it.offset + it.size)
        } ?: return
        // Si se mueve la primera fila visible, la lista intentaría seguirla: se fija en su lugar.
        if (fila.index == lista.firstVisibleItemIndex || destino.index == lista.firstVisibleItemIndex) {
            lista.requestScrollToItem(lista.firstVisibleItemIndex, lista.firstVisibleItemScrollOffset)
        }
        onMove(fila.key, destino.key)
    }

    private fun pasoDeBorde(): Float {
        val fila = actual ?: return 0f
        val arriba = inicio + recorrido
        val abajo = arriba + fila.size
        val ini = lista.layoutInfo.viewportStartOffset
        val fin = lista.layoutInfo.viewportEndOffset
        val maximo = 24f
        return when {
            arriba < ini + zonaBordePx -> -(((ini + zonaBordePx - arriba) / zonaBordePx) * maximo).coerceAtMost(maximo)
            abajo > fin - zonaBordePx -> (((abajo - (fin - zonaBordePx)) / zonaBordePx) * maximo).coerceAtMost(maximo)
            else -> 0f
        }
    }
}

@Composable
fun rememberReorderState(
    lista: LazyListState,
    sePuedeMover: (Any) -> Boolean,
    onMove: (desde: Any, hacia: Any) -> Unit,
    onEnd: (Any) -> Unit,
): ReorderState {
    val scope = rememberCoroutineScope()
    val zona = with(LocalDensity.current) { 72.dp.toPx() }
    val mover by rememberUpdatedState(sePuedeMover)
    val alMover by rememberUpdatedState(onMove)
    val alTerminar by rememberUpdatedState(onEnd)
    return remember(lista) {
        ReorderState(lista, scope, zona, { mover(it) }, { a, b -> alMover(a, b) }, { alTerminar(it) })
    }
}

/** El asa: arrastrarla mueve la fila [key]. */
fun Modifier.asaDeArrastre(estado: ReorderState, key: Any): Modifier =
    this.pointerInput(estado, key) {
        detectDragGestures(
            onDragStart = { estado.empezar(key) },
            onDragEnd = { estado.terminar() },
            onDragCancel = { estado.terminar() },
        ) { cambio, cantidad ->
            cambio.consume()
            estado.arrastrar(cantidad.y)
        }
    }

/**
 * Mantener presionada la fila [key] y arrastrar la mueve (sin asa).
 * [alEmpezar] se llama al "agarrarla" (para la vibración).
 */
fun Modifier.arrastrarAlMantener(estado: ReorderState, key: Any, alEmpezar: () -> Unit = {}): Modifier =
    this.pointerInput(estado, key) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                alEmpezar()
                estado.empezar(key)
            },
            onDragEnd = { estado.terminar() },
            onDragCancel = { estado.terminar() },
        ) { cambio, cantidad ->
            cambio.consume()
            estado.arrastrar(cantidad.y)
        }
    }
