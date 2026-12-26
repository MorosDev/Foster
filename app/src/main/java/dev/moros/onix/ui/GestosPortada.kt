package dev.moros.onix.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.moros.onix.playback.DOBLE_FIJO
import dev.moros.onix.playback.DOBLE_MANTENIDO
import dev.moros.onix.playback.DOBLE_NO
import dev.moros.onix.playback.EstadoAutomix
import dev.moros.onix.playback.PlayerState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Qué hace la portada al jalarla hacia arriba o hacia abajo. */
internal class JalonVertical(
    /** Dónde empieza el jalón, en las unidades de quien lo usa. */
    val base: () -> Float,
    /** Cuántos px mide todo el recorrido, según el ancho de la portada. */
    val tramo: Density.(ancho: Float) -> Float,
    /** Solo si va hacia arriba (abrir la cola); si no, los dos lados. */
    val soloArriba: Boolean = false,
    /** Con lo recorrido, en tramos (positivo = hacia abajo). */
    val alMover: (Float) -> Unit,
    /** Velocidad en px por ms (positiva = hacia abajo) y el tramo en px. */
    val alSoltar: (velocidad: Float, tramo: Float) -> Unit,
)

/**
 * Lo que el dedo hace sobre la portada. Cada diseño la dibuja a su modo y esto solo le dice cuánto va corrida ([corrida], en px):
 * toque, dobles toques (±10 s), mantener (2×), deslizar de lado (cambiar de canción) y jalar arriba o abajo.
 */
@Stable
internal class GestosPortada {
    /** Segundos que van a saltar los dobles toques (negativo = atrás); 0 = ninguno. */
    var salto by mutableIntStateOf(0)
        internal set
    internal var dedo by mutableFloatStateOf(0f)
    internal var conDedo by mutableStateOf(false)
    internal val suelta = Animatable(0f)
    /** La canción a la que se está pasando con el dedo, hasta que su portada termina de llegar. */
    val destino: Long? get() = pasada?.a
    internal var pasada by mutableStateOf<Pasada?>(null)
    internal var cancion by mutableStateOf<Long?>(null)
    /** Cuánto hay de una portada a la de al lado, en px. */
    var paso by mutableFloatStateOf(1f)
        internal set

    /** La canción cambia a media animación: desde ahí lo que falta se cuenta a partir de la nueva, y en la pantalla no brinca nada. */
    val corrida: Float get() = (if (conDedo) dedo else suelta.value) + (pasada?.takeIf { it.a == cancion }?.tramo ?: 0f)
    internal var toques: Modifier = Modifier

    /** Va en lo que se toca. Uno solo por pantalla: son un único detector para que los gestos no se peleen. */
    val modifier: Modifier get() = toques
}

/** Se pasó con el dedo a la canción [a]; [tramo] es lo que hay de la portada que sale a la suya (negativo si es la de antes). */
internal class Pasada(val a: Long, val tramo: Float)

@Composable
internal fun rememberGestosPortada(
    state: PlayerState,
    actions: PlayerActions,
    enVivo: Boolean,
    dobleVelocidad: Int,
    onTocar: () -> Unit,
    vertical: JalonVertical?,
    /** Tocar fuera de la de en medio (el Pasillo): −1 la de antes, 1 la que sigue; 0 = es la de en medio. */
    lado: Density.(x: Float, ancho: Float) -> Int = { _, _ -> 0 },
    paso: Density.(ancho: Float) -> Float,
): GestosPortada {
    val song = state.song
    val g = remember { GestosPortada() }
    g.cancion = song?.id
    val enVivoAhora by rememberUpdatedState(enVivo)
    val accionesAhora by rememberUpdatedState(actions)
    val dobleAhora by rememberUpdatedState(dobleVelocidad)
    val onTocarAhora by rememberUpdatedState(onTocar)
    val verticalAhora by rememberUpdatedState(vertical)
    val ladoAhora by rememberUpdatedState(lado)
    val pasoAhora by rememberUpdatedState(paso)
    val sonandoAhora by rememberUpdatedState(state.isPlaying)
    val siguienteAhora by rememberUpdatedState(state.upNext.firstOrNull()?.song)
    val anteriorAhora by rememberUpdatedState(state.anterior)
    val vibrar = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()

    g.toques = remember {
        // Pendientes: abrir lo del toque sencillo y aplicar el salto.
        val pendientes = arrayOfNulls<Job>(2)
        val ultimoToque = longArrayOf(0L)
        fun alTocar(x: Float, ancho: Float) {
            val ahora = SystemClock.uptimeMillis()
            val signo = if (x < ancho / 2) -1 else 1
            val enRacha = pendientes[1]?.isActive == true
            when {
                dobleAhora == DOBLE_FIJO -> accionesAhora.onDobleVelocidad(DOBLE_NO)
                !enVivoAhora && (enRacha || ahora - ultimoToque[0] < 280) -> {
                    pendientes[0]?.cancel()
                    if (enRacha && g.salto != 0 && (g.salto > 0) != (signo > 0)) {
                        pendientes[1]?.cancel()
                        accionesAhora.onSaltar(g.salto * 1000L)
                        g.salto = 0
                    }
                    g.salto = if (pendientes[1]?.isActive == true) g.salto + 10 * signo else 10 * signo
                    pendientes[1]?.cancel()
                    pendientes[1] = alcance.launch {
                        delay(650)
                        accionesAhora.onSaltar(g.salto * 1000L)
                        delay(250)
                        g.salto = 0
                    }
                }
                else -> pendientes[0] = alcance.launch {
                    delay(280)
                    if (!enVivoAhora) onTocarAhora()
                }
            }
            ultimoToque[0] = ahora
        }
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val inicio = down.position
                val ancho = size.width.toFloat()
                val aUnLado = ladoAhora(inicio.x, ancho)
                var delta = Offset.Zero
                // 1 = se soltó (toque), 2 = se movió, null = siguió presionado (mantener).
                val fase = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var r = 0
                    while (r == 0) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) {
                            r = 1
                        } else {
                            delta = c.position - inicio
                            if (delta.getDistance() > viewConfiguration.touchSlop) r = 2
                        }
                    }
                    r
                }
                when (fase) {
                    1 -> when {
                        aUnLado < 0 && anteriorAhora != null -> accionesAhora.onAnteriorCancion()
                        aUnLado > 0 && siguienteAhora != null -> accionesAhora.onNext()
                        else -> alTocar(inicio.x, ancho)
                    }
                    2 -> if (abs(delta.x) > abs(delta.y)) {
                        // De lado: cambiar de canción.
                        val tramo = pasoAhora(ancho)
                        g.paso = tramo
                        val basta = minOf(ancho, tramo) * 0.3f
                        val rastreo = VelocityTracker()
                        fun seguir(dx: Float): Float {
                            val hay = if (dx < 0) siguienteAhora != null else anteriorAhora != null
                            return if (hay) dx.coerceIn(-tramo, tramo) else dx / 3f
                        }
                        // Si la portada todavía venía llegando, se toma de donde va.
                        val desde = g.corrida
                        g.pasada = null
                        alcance.launch { g.suelta.stop() }
                        g.dedo = (desde + seguir(delta.x)).coerceIn(-tramo, tramo)
                        g.conDedo = true
                        var dx = delta.x
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            rastreo.addPosition(c.uptimeMillis, c.position)
                            if (!c.pressed) break
                            dx = c.position.x - inicio.x
                            g.dedo = (desde + seguir(dx)).coerceIn(-tramo, tramo)
                            c.consume()
                        }
                        val v = rastreo.calculateVelocity().x
                        val haciaSiguiente = dx < 0 && siguienteAhora != null && (dx < -basta || v < -1200f)
                        val haciaAnterior = dx > 0 && anteriorAhora != null && (dx > basta || v > 1200f)
                        val soltar = g.dedo
                        alcance.launch {
                            g.suelta.snapTo(soltar)
                            g.conDedo = false
                            val curva = tween<Float>(220, easing = FastOutSlowInEasing)
                            if (haciaSiguiente && EstadoAutomix.mezclaAlPasar(sonandoAhora)) {
                                // Se va a mezclar: la canción de en medio sigue siendo esta. La portada regresa como liga y de ahí la
                                // toma la animación del salto; dejar ya puesta a la vecina la enseñaría segundos antes de tiempo.
                                accionesAhora.onNext()
                                g.suelta.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                return@launch
                            }
                            val vecina = if (haciaSiguiente) siguienteAhora else if (haciaAnterior) anteriorAhora else null
                            if (vecina != null) {
                                val p = Pasada(vecina.id, if (haciaSiguiente) tramo else -tramo)
                                g.pasada = p
                                // Si se desliza más rápido de lo que llegan, la de en medio se da por llegada: solo hay portada para una a cada lado.
                                g.suelta.snapTo(if (haciaSiguiente) minOf(soltar, 0f) else maxOf(soltar, 0f))
                                // La canción se cambia al soltar, no al acabar la animación: si se vuelve a deslizar antes de que termine, la
                                // animación se corta y con ella se iba el cambio.
                                if (haciaSiguiente) accionesAhora.onNext() else accionesAhora.onAnteriorCancion()
                                g.suelta.animateTo(-p.tramo, curva)
                                val llego = kotlinx.coroutines.withTimeoutOrNull(1_500) { snapshotFlow { g.cancion }.first { it == p.a } } != null
                                if (g.pasada !== p) return@launch
                                if (llego) g.suelta.snapTo(0f)
                                g.pasada = null
                                if (!llego) g.suelta.animateTo(0f, curva)
                            } else {
                                g.suelta.animateTo(0f, spring(dampingRatio = 1f, stiffness = 500f))
                            }
                        }
                    } else {
                        val jalon = verticalAhora?.takeIf { !it.soloArriba || delta.y < 0f } ?: return@awaitEachGesture
                        // La esquina de arriba a la izquierda no se mueve aunque la portada cambie de tamaño: la posición del dedo
                        // sigue valiendo todo el camino.
                        val tramo = jalon.tramo(this, ancho)
                        val base = jalon.base()
                        val rastreo = VelocityTracker()
                        jalon.alMover(base + delta.y / tramo)
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            rastreo.addPosition(c.uptimeMillis, c.position)
                            if (!c.pressed) break
                            jalon.alMover(base + (c.position.y - inicio.y) / tramo)
                            c.consume()
                        }
                        jalon.alSoltar(rastreo.calculateVelocity().y / 1000f, tramo)
                    }
                    else -> if (!enVivoAhora) {
                        // Mantener: 2× mientras sigas presionando; hacia abajo sin soltar = se queda fijo.
                        vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                        accionesAhora.onDobleVelocidad(DOBLE_MANTENIDO)
                        var fijo = false
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            if (!fijo && c.position.y - inicio.y > 48.dp.toPx()) {
                                fijo = true
                                vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                                accionesAhora.onDobleVelocidad(DOBLE_FIJO)
                            }
                            c.consume()
                        }
                        if (!fijo) accionesAhora.onDobleVelocidad(DOBLE_NO)
                    }
                }
            }
        }
    }
    return g
}

internal fun textoDeSalto(salto: Int) = if (salto >= 0) "+$salto s" else "−${-salto} s"
internal fun textoDeDoble(doble: Int) = if (doble == DOBLE_FIJO) "2× · toca para quitar" else "2×"
