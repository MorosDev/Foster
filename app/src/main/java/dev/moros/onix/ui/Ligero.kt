package dev.moros.onix.ui

import android.os.SystemClock
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import dev.moros.onix.BuildConfig
import dev.moros.onix.data.Cuadros
import dev.moros.onix.data.ModoLigero
import kotlinx.coroutines.delay

/**
 * true cuando algo opaco cubre por completo esta parte de la app (el reproductor grande, una playlist, un mix): lo
 * de abajo sigue vivo (recuerda dónde ibas) pero no se ve, así que no tiene caso que se mueva.
 */
internal val LocalTapado = compositionLocalOf { false }

/** Lo que se mueve sin fin se queda quieto: por el modo ligero o porque algo lo tapa. */
@Composable
internal fun quieto(): Boolean = ModoLigero.activo || LocalTapado.current

/**
 * Un valor que va y viene sin fin (barritas, luces que respiran, discos que giran). Con el modo ligero se queda
 * quieto en [quieto] y ni siquiera se pide el reloj de cuadros: así una pantalla con varios no despierta al
 * celular 60 veces por segundo. Lo mismo mientras algo lo tapa ([LocalTapado]).
 *
 * Fuera de eso se mueve a [cuadros] por segundo, no a los 90 o 120 de la pantalla: estas cosas están puestas todo el
 * tiempo que la app está abierta y a esa velocidad la obligaban a redibujar sin parar, aunque no tocaras nada.
 */
@Composable
internal fun cicloInfinito(
    desde: Float,
    hasta: Float,
    spec: InfiniteRepeatableSpec<Float>,
    label: String,
    quieto: Float = desde,
    cuadros: Int = 30,
): State<Float> {
    if (quieto()) return remember(quieto) { mutableFloatStateOf(quieto) }
    val valor = remember(label) { mutableFloatStateOf(desde) }
    val curva = remember(label) { spec.vectorize(Float.VectorConverter) }
    LaunchedEffect(label, cuadros) {
        val a = AnimationVector1D(desde)
        val b = AnimationVector1D(hasta)
        val cero = AnimationVector1D(0f)
        val paso = 1_000L / cuadros
        val inicio = withFrameNanos { it }
        while (true) {
            withFrameNanos { ahora -> valor.floatValue = curva.getValueFromNanos(ahora - inicio, a, b, cero).value }
            // Todos despiertan en los mismos momentos: tres barritas cuestan un cuadro, no tres.
            delay(paso - SystemClock.uptimeMillis() % paso)
        }
    }
    return valor
}

/** Anota qué pantalla se ve para contar sus cuadros trabados (solo Foster Lab; en el normal no hace nada). */
@Composable
internal fun MedirCuadros(nombre: String) {
    if (!BuildConfig.LAB) return
    DisposableEffect(nombre) {
        val ficha = Cuadros.entrar(nombre)
        onDispose { Cuadros.salir(ficha) }
    }
}
