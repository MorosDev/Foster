package dev.moros.onix.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlanDj
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/*
 * Lo que se ve al pasar de canción mezclando (Pasar inteligente). Tres momentos, contados desde que tocas:
 *  1. Agarra: la portada se hace para atrás y la que sigue se asoma. Es inmediato y dura lo que tarde en cargar.
 *  2. Carga: con cada tiempo de la música la nueva empuja un paso más y las estelas corren más rápido.
 *  3. Pega: en el golpe la nueva se planta en medio, la otra sale volando y de atrás sale una onda.
 * Todo sale del plan y del instante, igual que en la mezcla normal ([escenaDe]): va con lo que se oye.
 */

private fun s(x: Double) = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
private fun entre(a: Double, b: Double, k: Double) = a + (b - a) * k

private fun toque(p: PlanDj) = (p.toqueMs ?: p.inicioMs).toDouble()

/** En qué tiempo va la carga, contando para atrás desde el golpe: 0 = todavía ninguno. */
private fun tiempo(p: PlanDj, ms: Double): Double {
    val caben = floor((p.cambioMs - p.inicioMs) / p.periodoMs + 0.05)
    return ((ms - p.cambioMs) / p.periodoMs + caben).coerceIn(0.0, caben)
}

/** Avanza a empujones: uno por tiempo, y se queda quieto hasta el siguiente. */
internal fun cargaDeSalto(p: PlanDj, ms: Double): Double {
    val caben = floor((p.cambioMs - p.inicioMs) / p.periodoMs + 0.05).coerceAtLeast(1.0)
    val t = tiempo(p, ms)
    return ((floor(t) + s((t - floor(t)) / 0.55)) / caben).coerceIn(0.0, 1.0)
}

/** El brinco de cada tiempo, cada vez más fuerte. Mientras carga la nueva, solo respira. */
private fun latido(p: PlanDj, ms: Double): Double {
    if (ms >= p.cambioMs) return 0.0
    if (ms < p.inicioMs) return 0.25 * s((ms - toque(p) - 260) / 300) * (1 - cos(2 * PI * (ms - toque(p) - 260) / 640)) / 2 * s((p.inicioMs - ms) / 160)
    val t = tiempo(p, ms)
    if (t <= 0.0) return 0.0
    val va = t - floor(t)
    return s(va / 0.1) * exp(-4.5 * va) * (0.55 + 0.45 * cargaDeSalto(p, ms))
}

/** Lo que tarda en apagarse el golpe, desde que cae. */
private fun impacto(ms: Double, cambio: Double) = s((ms - cambio + 30) / 70) * exp(-(ms - cambio).coerceAtLeast(0.0) / 170)

/** Resorte más brincón que el de la mezcla normal: aquí la nueva llega con prisa. */
private fun pega(x: Double) = if (x <= 0) 0.0 else 1 - exp(-6.8 * x) * (cos(9 * x) + 0.755 * sin(9 * x))

internal fun escenaDeSalto(p: PlanDj, ms: Double, carrusel: Boolean, chica: Boolean): EscenaCruce {
    val cambio = p.cambioMs.toDouble()
    val fin = p.entregaMs.toDouble()
    val agarra = s((ms - toque(p)) / 260)
    val carga = cargaDeSalto(p, ms)
    val late = latido(p, ms)
    val golpe = pega((ms - cambio + 50) / 640)
    val vuela = s((ms - cambio + 50) / 420)
    val truena = impacto(ms, cambio)
    // Solo el fundido: sin brincos ni nada que vuele.
    val funde = s((ms - cambio + 220) / 440)

    val sale: Pose
    val entra: Pose
    when {
        chica -> {
            // Un volado: la portada gira como moneda, y del otro lado está la nueva.
            val vuelta = 540 * s((ms - cambio + 430) / 600)
            val dorso = cos(vuelta * PI / 180) < 0
            val escala = 1 - 0.10 * agarra * (1 - vuela) + 0.07 * late + 0.10 * truena
            val giro = -5 * agarra * (1 - vuela)
            if (!carrusel) {
                sale = Pose(0f, 1f, 1f)
                entra = Pose(0f, 1f, funde.toFloat())
            } else {
                sale = Pose(0f, escala.toFloat(), if (dorso) 0f else 1f, giro.toFloat(), vuelta.toFloat())
                entra = Pose(0f, escala.toFloat(), if (dorso) 1f else 0f, giro.toFloat(), (vuelta - 180).toFloat())
            }
        }
        carrusel -> {
            sale = Pose(
                entre(0.035 * agarra + 0.07 * carga, -1.30, vuela).toFloat(),
                entre(1 - 0.09 * agarra - 0.08 * carga + 0.035 * late, 0.72, vuela).toFloat(),
                (1 - s((ms - cambio - 110) / 300)).toFloat(),
                entre(-1.8 * agarra - 4.6 * carga, -26.0, vuela).toFloat(),
            )
            entra = Pose(
                entre(entre(1.15, 0.88, agarra) - 0.26 * carga, 0.0, golpe).toFloat(),
                (entre(0.78 + 0.05 * carga + 0.035 * late, 1.0, golpe) + 0.05 * truena).toFloat(),
                s((ms - toque(p)) / 160).toFloat(),
                entre(6.5 * agarra + 3 * carga, 0.0, golpe).toFloat(),
            )
        }
        else -> {
            // Sin lugar a los lados: la que suena late en su sitio y la nueva cae encima.
            sale = Pose(0f, (1 - 0.04 * agarra * (1 - vuela) - 0.04 * carga * (1 - vuela) + 0.03 * late).toFloat(), 1f)
            entra = Pose(0f, entre(0.84, 1.0, golpe).toFloat(), s((ms - cambio + 70) / 130).toFloat())
        }
    }
    val sube = 0.4 * agarra + 0.6 * carga
    return EscenaCruce(
        sale, entra,
        sombra = (agarra * (1 - s((ms - cambio - 200) / 500))).toFloat(),
        fondo = s((ms - cambio + 110) / 420).toFloat(),
        luz = (sube * (1 - s((ms - cambio - 300) / (fin - cambio - 300).coerceAtLeast(400.0))) * 0.9).toFloat(),
        crece = sube.toFloat(), llena = s((ms - cambio + 90) / 340).toFloat(),
        brilloSale = -1f, brilloEntra = ((ms - cambio - 40) / 900).let { if (it in 0.0..1.0) it.toFloat() else -1f },
        avance = entre(0.05 * agarra + 0.10 * carga, 1.0, s((ms - cambio + 70) / 360)).toFloat(),
        zoomSale = (1 + 0.04 * agarra + 0.12 * carga + 0.04 * late).toFloat(),
        zoomEntra = (entre(1.30, 1.0, s((ms - cambio + 70) / 560))).toFloat(),
        // Como la mano sobre el plato: lo jala para atrás con cada tiempo y en el golpe lo suelta. Acaba en vueltas completas.
        giroDisco = entre(-14 * agarra - 46 * carga - 10 * late, 720.0, s((ms - cambio + 40) / (fin - cambio).coerceIn(700.0, 1_100.0))).toFloat(),
    )
}

/** Lo que corre por detrás: [fuerza] de las estelas, cuánto llevan [recorrido] (en anchos de pantalla), la [onda] del golpe (0..1, −1 = no hay) y su [destello]. */
internal data class Estela(val fuerza: Float, val recorrido: Float, val onda: Float, val destello: Float)

internal fun estelaDe(p: PlanDj, ms: Double): Estela {
    val cambio = p.cambioMs.toDouble()
    val desde = (ms - toque(p)).coerceAtLeast(0.0) / 1_000
    val corre = (ms - p.inicioMs).coerceAtLeast(0.0) / 1_000
    val antes = 0.30 * s(desde / 0.3) + 0.45 * cargaDeSalto(p, ms) + 0.2 * latido(p, ms)
    val x = entre(antes, 1.0, s((ms - cambio + 70) / 90)) * (1 - s((ms - cambio - 90) / 640))
    val onda = (ms - cambio) / 760
    return Estela(
        fuerza = x.coerceIn(0.0, 1.0).toFloat(), recorrido = (0.55 * desde + 0.95 * corre * corre).toFloat(),
        onda = if (onda in 0.0..1.0) onda.toFloat() else -1f, destello = if (ms > cambio + 1_200) 0f else impacto(ms, cambio).toFloat(),
    )
}

private fun azar(i: Int, k: Int): Float = (sin(i * 12.9898 + k * 78.233) * 43_758.5453).let { it - floor(it) }.toFloat()

/** Las estelas y, con [onda], el estallido del golpe, a la altura de la portada. Del color de la que entra ([color]). */
internal fun Modifier.estelaDeSalto(momento: MomentoCruce?, tinta: Color, claro: Boolean, onda: Boolean, color: () -> Color?): Modifier {
    if (momento == null || !momento.plan.alSaltar || cruceQuieto) return this
    return drawWithCache {
        val suyo = color() ?: tinta
        // Con una portada casi negra, su puro color no se vería.
        val raya = lerp(suyo, tinta, if (claro) 0.15f else 0.45f)
        val pincel = Brush.horizontalGradient(0f to raya, 0.12f to raya.copy(alpha = 0.7f), 1f to raya.copy(alpha = 0f), startX = 0f, endX = size.width)
        val flash = if (claro) suyo else lerp(suyo, Color.White, 0.55f)
        val lineas = if (size.height > size.width * 0.5f) 22 else 9
        val centro = Offset(size.width / 2, size.height * 0.36f)
        onDrawBehind {
            val e = estelaDe(momento.plan, momento.ms)
            val f = e.fuerza * momento.fuerza
            if (f > 0.01f) for (i in 0 until lineas) {
                val cerca = 0.35f + 0.65f * azar(i, 1)
                val largo = 0.25f + 0.55f * cerca
                val va = (e.recorrido * cerca * 1.5f + azar(i, 2)).let { it - floor(it) }
                val alto = (1f + 3f * cerca).dp.toPx()
                // Detrás de los botones y de los nombres, una raya parece que los tacha: ahí casi no se ven.
                val y = (i + azar(i, 3)) / lineas
                val libre = if (!onda) 0.4f else if (y < 0.5f) 1f else 0.3f
                withTransform({
                    translate(size.width * (1f - va * (1f + largo)), size.height * y)
                    scale(largo, alto, Offset.Zero)
                }) { drawRect(pincel, size = Size(size.width, 1f), alpha = f * libre * (0.25f + 0.65f * cerca)) }
            }
            if (!onda) return@onDrawBehind
            if (e.destello > 0.01f) drawRect(
                Brush.radialGradient(listOf(flash.copy(alpha = 0.5f * e.destello * momento.fuerza), flash.copy(alpha = 0f)), centro, size.height * 0.62f),
            )
            // Dos anillos: el segundo va persiguiendo al primero.
            for (n in 0..1) {
                val o = (e.onda - n * 0.14f) / (1f - n * 0.14f)
                if (e.onda < 0f || o <= 0f) continue
                val abre = 1f - (1f - o) * (1f - o) * (1f - o)
                drawCircle(
                    raya.copy(alpha = (if (n == 0) 0.7f else 0.4f) * (1f - o) * (1f - o) * momento.fuerza),
                    radius = size.width * 0.3f + size.height * 0.62f * abre, center = centro, style = Stroke((1f + 15f * (1f - o)).dp.toPx()),
                )
            }
        }
    }
}

/** El color de la portada que entra, para sus estelas. null mientras no se sepa o si pediste mezclas sin color. */
@Composable
internal fun rememberColorDeSalto(momento: MomentoCruce?): () -> Color? {
    val arte = rememberArtwork(momento?.takeIf { it.plan.alSaltar && VistaMezcla.estilo == VistaMezcla.Estilo.LUZ }?.cruce?.uri, 48.dp)
    val color by produceState<Color?>(null, arte) {
        val img = arte
        value = if (img == null) null else withContext(Dispatchers.Default) { colorDominante(img) }
    }
    return { color }
}

/** La capa del reproductor grande, detrás de todo lo que se toca. En el golpe, además, se siente. */
@Composable
internal fun EstelaDeSalto() {
    val momento = LocalMomentoCruce.current?.takeIf { it.plan.alSaltar } ?: return
    val e = Onix.reproductor
    val vibrar = LocalHapticFeedback.current
    LaunchedEffect(momento) {
        // Si abriste el reproductor cuando ya había caído, no hay nada que sentir.
        if (momento.cambiada) return@LaunchedEffect
        snapshotFlow { momento.cambiada }.first { it }
        vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val color = rememberColorDeSalto(momento)
    // En su propia capa: se redibuja a cada cuadro y no tiene por qué llevarse al fondo con ella.
    Spacer(Modifier.fillMaxSize().graphicsLayer { }.estelaDeSalto(momento, e.tinta, e.claro, onda = true, color = color))
}
