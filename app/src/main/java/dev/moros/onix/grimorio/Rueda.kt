package dev.moros.onix.grimorio

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Una rueda de lugares numerados (los días, los sellos): el de arriba es el elegido. [pos] va con decimales mientras gira
 * y siempre se acomoda en un lugar entero. [topes]: hasta dónde llega; null = da vueltas sin fin.
 */
@Stable
internal class Rueda(inicial: Int, private val alcance: CoroutineScope, private val topes: () -> IntRange?) {
    var pos by mutableFloatStateOf(inicial.toFloat())
        private set
    /** Con el dedo encima o acomodándose: lo que cueste trabajo puede esperar. */
    var girando by mutableStateOf(false)
        private set
    val lugar: Int by derivedStateOf { pos.roundToInt() }
    private var viaje: Job? = null

    fun tomar() { viaje?.cancel(); girando = true }

    fun mover(lugares: Float) {
        val t = topes()
        // En la orilla cede un poquito y ya: se siente que ahí acaba.
        pos = if (t == null) pos + lugares else (pos + lugares).coerceIn(t.first - 0.4f, t.last + 0.4f)
    }

    /** Suelta la rueda con [velocidad] (lugares por segundo): sigue de largo y cae en un lugar. */
    fun soltar(velocidad: Float) = irA((pos + velocidad * 0.22f).roundToInt(), velocidad)

    fun irA(destino: Int, velocidad: Float = 0f) {
        val meta = topes()?.let { destino.coerceIn(it.first, it.last) } ?: destino
        viaje?.cancel()
        girando = true
        viaje = alcance.launch {
            animate(pos, meta.toFloat(), velocidad, spring(dampingRatio = 0.86f, stiffness = 130f, visibilityThreshold = 0.002f)) { v, _ -> pos = v }
            girando = false
        }
    }
}

/** Un golpecito por cada lugar que pasa, como la rueda de una caja fuerte. */
@Composable
internal fun GolpecitosDeLaRueda(rueda: Rueda) {
    val haptico = LocalHapticFeedback.current
    LaunchedEffect(rueda) { snapshotFlow { rueda.lugar }.drop(1).collect { haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
}

@Composable
internal fun rememberRueda(inicial: Int, topes: () -> IntRange?): Rueda {
    val alcance = rememberCoroutineScope()
    return remember(alcance) { Rueda(inicial, alcance, topes) }
}

/** De un ángulo al siguiente por el camino corto (−180..180): de 359° a 1° son 2°, no una vuelta al revés. */
internal fun porLoCorto(grados: Float): Float = ((grados + 180f) % 360f + 360f) % 360f - 180f

/** El lugar que está a [grados] desde arriba, con la rueda en [pos] y [porVuelta] lugares en la vuelta. */
internal fun lugarEn(grados: Float, pos: Float, porVuelta: Int): Int = (pos + porLoCorto(grados) * porVuelta / 360f).roundToInt()

/**
 * Girar la rueda con el dedo. Sobre el aro sigue al dedo en círculo; sobre el disco de en medio basta con deslizar a un
 * lado (ahí un círculo chiquito daría vueltas locas). Un toque: [onAro] en el aro, [onDisco] en el disco.
 */
@Composable
internal fun Modifier.giraLaRueda(rueda: Rueda, porVuelta: () -> Int, onDisco: () -> Unit, onAro: (grados: Float) -> Unit): Modifier {
    // El gesto vive lo que viva la pantalla: sin esto, tocar el disco abriría siempre la página del día en que se entró.
    val enElDisco by rememberUpdatedState(onDisco)
    val enElAro by rememberUpdatedState(onAro)
    val lugares by rememberUpdatedState(porVuelta)
    return pointerInput(rueda) { girar(rueda, { lugares() }, { enElDisco() }, { enElAro(it) }) }
}

private suspend fun PointerInputScope.girar(rueda: Rueda, porVuelta: () -> Int, onDisco: () -> Unit, onAro: (grados: Float) -> Unit) {
    awaitEachGesture {
        val abajo = awaitFirstDown()
        val medio = Offset(size.width / 2f, size.height / 2f)
        val radio = size.width / 2f
        fun desdeArriba(p: Offset) = atan2(p.x - medio.x, medio.y - p.y) * 180f / PI.toFloat()
        val desde = abajo.position - medio
        val enDisco = hypot(desde.x, desde.y) < radio * 0.62f
        val velocidad = VelocityTracker()
        // Si iba girando, tocarla la detiene; no es abrir la página que iba pasando.
        val iba = rueda.girando
        if (iba) rueda.tomar()
        var antes = abajo.position
        var van = 0f
        var arrastra = false
        while (true) {
            val c = awaitPointerEvent().changes.firstOrNull { it.id == abajo.id } ?: break
            if (!c.pressed) {
                if (arrastra) {
                    c.consume()
                    rueda.soltar(-velocidad.calculateVelocity().x * porVuelta() / 360f)
                } else if (iba) {
                    rueda.soltar(0f)
                } else if (!c.isConsumed) {
                    if (enDisco) onDisco() else onAro(desdeArriba(abajo.position))
                }
                return@awaitEachGesture
            }
            if (c.isConsumed) break
            val ahora = c.position
            val grados = if (enDisco) (ahora.x - antes.x) / (radio * 0.84f) * 180f / PI.toFloat() else porLoCorto(desdeArriba(ahora) - desdeArriba(antes))
            if (!arrastra && (ahora - abajo.position).getDistance() > viewConfiguration.touchSlop) {
                arrastra = true
                antes = ahora
                rueda.tomar()
                c.consume()
                continue
            }
            if (arrastra) {
                antes = ahora
                van += grados
                velocidad.addPosition(c.uptimeMillis, Offset(van, 0f))
                rueda.mover(-grados * porVuelta() / 360f)
                c.consume()
            }
        }
        if (arrastra || iba) rueda.soltar(0f)
    }
}
