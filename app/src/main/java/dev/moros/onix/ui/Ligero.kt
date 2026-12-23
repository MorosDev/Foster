package dev.moros.onix.ui

import android.os.SystemClock
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import dev.moros.onix.BuildConfig
import dev.moros.onix.data.Cuadros
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.playback.LocalPosicion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

/**
 * true cuando algo opaco cubre por completo esta parte de la app (el reproductor grande, una playlist, un mix): lo
 * de abajo sigue vivo (recuerda dónde ibas) pero no se ve, así que no tiene caso que se mueva.
 */
internal val LocalTapado = compositionLocalOf { false }

/** Lo que se mueve sin fin se queda quieto: por el modo ligero o porque algo lo tapa. */
@Composable
internal fun quieto(): Boolean = ModoLigero.activo || LocalTapado.current

/**
 * Una pantalla que puede quedar debajo de otra opaca. Mientras [tapada], [contenido] sigue vivo (recuerda dónde ibas) pero
 * ni se dibuja ni se mueve: si no, la app redibujaba dos pantallas para enseñar una.
 */
@Composable
internal fun Tapable(tapada: Boolean, contenido: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTapado provides (tapada || LocalTapado.current)) {
        Box(Modifier.fillMaxSize().drawWithContent { if (!tapada) drawContent() }) { contenido() }
    }
}

/**
 * Una pantalla opaca [abierta] encima de otras ya las tapa: un momento después de abrirse, porque mientras entra (con su
 * fundido) todavía se ve lo de abajo. Al cerrarse deja de tapar al instante.
 */
@Composable
internal fun yaTapa(abierta: Boolean): Boolean {
    var asentada by remember { mutableStateOf(false) }
    LaunchedEffect(abierta) {
        if (abierta) delay(500)
        asentada = abierta
    }
    return abierta && asentada
}

/**
 * Cada cuánto (ms) despierta algo que se mueve a [cuadros] por segundo. Los lentos van en múltiplos del de 30: así caen en
 * los mismos momentos que los demás y no piden cuadros de más.
 */
internal fun pasoDe(cuadros: Int): Long = if (cuadros > 30) 1_000L / cuadros else 33L * (30 / cuadros.coerceIn(1, 30))

/**
 * Llama a [alPaso] con los nanosegundos que pasaron, a [cuadros] por segundo (no a los 90 o 120 de la pantalla), mientras
 * [sigue]. Es la base de todo lo que se mueve sin fin: una animación normal pide todos los cuadros de la pantalla.
 */
internal suspend fun aPasos(cuadros: Int = 30, sigue: () -> Boolean = { true }, alPaso: (Long) -> Unit) {
    val paso = pasoDe(cuadros)
    var antes = withFrameNanos { it }
    while (sigue()) {
        // Todos despiertan en los mismos momentos: tres barritas cuestan un cuadro, no tres.
        delay(paso - SystemClock.uptimeMillis() % paso)
        withFrameNanos { ahora -> alPaso(ahora - antes); antes = ahora }
    }
}

/** Grados (0..360) de algo que da una vuelta cada [vueltaMs] mientras [girando]; al pararse se queda donde iba. */
@Composable
internal fun rememberGiro(girando: Boolean, vueltaMs: Int): FloatState {
    val angulo = remember { mutableFloatStateOf(0f) }
    val gira = girando && !quieto()
    LaunchedEffect(gira, vueltaMs) {
        if (gira) aPasos { ns -> angulo.floatValue = (angulo.floatValue + ns / 1e6f * 360f / vueltaMs) % 360f }
    }
    return angulo
}

/**
 * Lo que va de la canción (0..1), sin brincos entre una lectura de la posición y la siguiente (llega cada medio segundo).
 * A 10 pasos por segundo: la rayita de una mini avanza unos pixeles por segundo, y animada a la velocidad de la pantalla
 * tenía a TODA la app redibujando mientras hubiera música. Solo un brinco (cambiar de canción, adelantar) va fluido.
 * No lee la posición al componer: quien la usa la lee al dibujar.
 */
@Composable
internal fun rememberAvance(durationMs: Long): FloatState {
    val posicion = LocalPosicion.current
    fun parte(ms: Long) = if (durationMs > 0) (ms.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val avance = remember { mutableFloatStateOf(parte(posicion.value)) }
    val quieto = quieto()
    LaunchedEffect(posicion, durationMs, quieto) {
        posicion.collectLatest { ms ->
            val desde = avance.floatValue
            val meta = parte(ms)
            if (quieto || desde == meta) { avance.floatValue = meta; return@collectLatest }
            var van = 0L
            aPasos(if (abs(meta - desde) > BRINCO) 60 else 10, sigue = { van < ENTRE_LECTURAS }) { ns ->
                van += ns
                avance.floatValue = desde + (meta - desde) * (van.toFloat() / ENTRE_LECTURAS).coerceAtMost(1f)
            }
        }
    }
    return avance
}

/** Lo que tarda en llegar la siguiente lectura de la posición (ns). */
private const val ENTRE_LECTURAS = 500_000_000L

/** Más de esto (una parte de la canción) no es que avanzó: brincó. */
private const val BRINCO = 0.02f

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
        var van = 0L
        aPasos(cuadros) { ns ->
            van += ns
            valor.floatValue = curva.getValueFromNanos(van, a, b, cero).value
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
