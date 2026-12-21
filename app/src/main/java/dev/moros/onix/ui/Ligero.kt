package dev.moros.onix.ui

import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import dev.moros.onix.BuildConfig
import dev.moros.onix.data.Cuadros
import dev.moros.onix.data.ModoLigero

/**
 * Un valor que va y viene sin fin (barritas, luces que respiran, discos que giran). Con el modo ligero se queda
 * quieto en [quieto] y ni siquiera se pide el reloj de cuadros: así una pantalla con varios no despierta al
 * celular 60 veces por segundo.
 */
@Composable
internal fun cicloInfinito(
    desde: Float,
    hasta: Float,
    spec: InfiniteRepeatableSpec<Float>,
    label: String,
    quieto: Float = desde,
): State<Float> {
    if (ModoLigero.activo) return remember(quieto) { mutableFloatStateOf(quieto) }
    return rememberInfiniteTransition(label).animateFloat(desde, hasta, spec, label)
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
