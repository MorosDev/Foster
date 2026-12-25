package dev.moros.onix.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.Song
import dev.moros.onix.playback.EstadoAutomix
import dev.moros.onix.playback.PaseDj
import dev.moros.onix.playback.PlanDj
import dev.moros.onix.playback.VistaCruce
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Cómo se nota en pantalla que Automix está mezclando. No cambia cómo suena. */
internal object VistaMezcla {
    enum class Estilo(val clave: String, val nombre: String, val explica: String) {
        LUZ("luz", "Luz y brillo", "El color de la que entra va ganando la pantalla y un brillo cruza la portada."),
        BRILLO("brillo", "Solo brillo", "Las portadas se cruzan con un brillo suave, sin color en el fondo."),
    }

    var estilo by mutableStateOf(Estilo.LUZ)
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("reproductor", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        val clave = prefs(c).getString("vista_mezcla", null)
        estilo = Estilo.entries.firstOrNull { it.clave == clave } ?: Estilo.LUZ
    }

    fun poner(c: Context, e: Estilo) {
        estilo = e
        prefs(c).edit().putString("vista_mezcla", e.clave).apply()
    }
}

/** Una portada: corrimiento (en anchos de portada), escala, transparencia, giro (en grados) y vuelta, como moneda. */
internal data class Pose(val x: Float, val escala: Float, val alfa: Float, val giro: Float = 0f, val vuelta: Float = 0f)

/**
 * Todo lo que se mueve durante una mezcla, calculado a partir del plan y del momento. Así la imagen va con el sonido
 * aunque se pause, se abra el reproductor a la mitad o el celular pierda cuadros.
 */
internal data class EscenaCruce(
    val sale: Pose, val entra: Pose, val sombra: Float,
    /** Cuánto del fondo es ya de la nueva. */
    val fondo: Float,
    /** Fuerza de la luz de color y qué tanto llenó la pantalla. */
    val luz: Float, val crece: Float, val llena: Float,
    /** Por dónde va el brillo de cada portada (0..1), o -1 si no pasa. */
    val brilloSale: Float, val brilloEntra: Float,
    /** Cuánto se corrió la fila de portadas hacia la nueva, en los diseños que las llevan en fila. */
    val avance: Float = entra.alfa,
    /** Qué tan de cerca se ve cada portada dentro de su marco. */
    val zoomSale: Float = 1f, val zoomEntra: Float = 1f,
    /** Lo que se le mueve al disco además de su vuelta de siempre, en grados. Acaba en vueltas completas. */
    val giroDisco: Float = 0f,
)

private const val BRILLO_MS = 2_400.0

private fun s(x: Double) = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
private fun entre(a: Double, b: Double, k: Double) = a + (b - a) * k

/** Resorte ya resuelto: llega, se pasa un poquito y asienta. */
private fun resorte(x: Double) = if (x <= 0) 0.0 else 1 - exp(-7.5 * x) * (cos(8 * x) + 0.94 * sin(8 * x))

/**
 * [carrusel] = las portadas se acomodan de lado, como al deslizar con el dedo; si no, la nueva aparece sobre la otra.
 * [chica] = la mini barra: mismas ideas en 48 dp.
 */
internal fun escenaDe(p: PlanDj, ms: Double, carrusel: Boolean, chica: Boolean = false): EscenaCruce {
    if (p.alSaltar) return escenaDeSalto(p, ms, carrusel, chica)
    val inicio = p.inicioMs.toDouble()
    val cambio = p.cambioMs.toDouble()
    // Hasta que se suelta la que sale: su compás puede seguir sonando, pero en la pantalla ya no hay nada suyo.
    val fin = p.entregaMs.toDouble()
    val antes = (cambio - inicio).coerceAtLeast(1.0)
    val sube = s((ms - inicio) / antes)
    val llena = s((ms - cambio + 100) / 500)
    val luz = sube * (1 - s((ms - cambio - 500) / (fin - cambio - 500).coerceAtLeast(500.0))) * 0.75
    fun brillo(desde: Double) = ((ms - desde) / BRILLO_MS).let { if (it in 0.0..1.0) it.toFloat() else -1f }
    val brilloA = brillo(inicio + 300)
    val brilloB = brillo(cambio + 250)
    if (p.pase != PaseDj.MEZCLA || !carrusel) {
        // Aquí mismo: dura lo que dura el cruce del sonido.
        val x = if (p.pase == PaseDj.MEZCLA) s((ms - cambio) / (4 * p.periodoMs) + 0.5) else s((ms - inicio) / (fin - inicio))
        return EscenaCruce(Pose(0f, 1f, 1f), Pose(0f, if (chica) 1f else entre(1.05, 1.0, x).toFloat(), x.toFloat()), 0f,
            x.toFloat(), luz.toFloat(), sube.toFloat(), llena.toFloat(), brilloA, brilloB)
    }
    val junta = s((ms - inicio) / 1_100)
    val g = resorte((ms - cambio + 60) / 900)
    val gg = g.coerceIn(0.0, 1.0)
    val cierra = s((ms - fin + 900) / 900)
    // La que sale se queda asomada mientras se siga oyendo.
    val oida = (p.volumenes(ms.toLong()).first * 1.35).coerceIn(0.0, 1.0) * (1 - cierra)
    val juntas = junta * (1 - cierra)
    val sale: Pose
    val entra: Pose
    if (chica) {
        sale = Pose((-0.06 * juntas).toFloat(), (1 - 0.12 * juntas - 0.2 * gg * (1 - cierra)).toFloat(), entre(1.0, oida, gg).toFloat())
        entra = Pose(entre(0.30 * junta, 0.04 * juntas, g).toFloat(), entre(0.74 + 0.1 * sube, 1 - 0.06 * juntas, g).toFloat(), junta.toFloat())
    } else {
        val xA = entre(entre(0.0, -0.092, junta), -0.158, sube)
        val kA = entre(entre(1.0, 0.84, junta), 0.76, sube)
        val xB = entre(entre(0.976, 0.537, junta), 0.256, sube)
        val kB = entre(0.52, 0.76, sube)
        sale = Pose(entre(xA, -0.28, g).toFloat(), entre(kA, 0.7, g).toFloat(), entre(1.0, oida, gg).toFloat())
        entra = Pose(entre(xB, entre(0.049, 0.0, cierra), g).toFloat(), entre(kB, entre(0.9, 1.0, cierra), g).toFloat(),
            entre(entre(0.0, 0.7, junta), 1.0, sube).toFloat())
    }
    return EscenaCruce(sale, entra, juntas.toFloat(), s((ms - cambio + 120) / 700).toFloat(),
        luz.toFloat(), sube.toFloat(), llena.toFloat(), brilloA, brilloB)
}

/** La mezcla que se está viendo. [ms] cambia en cada cuadro: leerlo solo al dibujar. */
@Stable
internal class MomentoCruce(val cruce: VistaCruce, val plan: PlanDj) {
    var ms by mutableDoubleStateOf(plan.inicioMs.toDouble())
    /** Si la mezcla se corta (cambiaste de canción), todo vuelve a su lugar en vez de brincar. */
    var fuerza by mutableFloatStateOf(1f)

    var adelantada by mutableStateOf(false)

    val cambiada by derivedStateOf { ms >= plan.cambioMs - 60 }
    val avisa by derivedStateOf { ms >= (plan.toqueMs?.plus(60) ?: (plan.inicioMs + 200)) }
    /** Lo que se lee mientras entra. */
    fun aviso(titulo: String) = if (plan.alSaltar) "Pasando a $titulo" else "Mezclando con $titulo"

    /** Por dónde va la nueva, en su propio archivo. */
    val posicionNueva get() = (plan.posicionB + (ms - plan.inicioMs) * plan.velocidadB).coerceAtLeast(0.0)
    /** De 0 a 1: la barra de tiempo pasa de una canción a la otra. */
    val relevoBarra get() = if (adelantada) 0f else s((ms - plan.cambioMs + 80) / 400).toFloat() * fuerza

    fun escena(carrusel: Boolean, chica: Boolean = false): EscenaCruce {
        val e = escenaDe(plan, ms, carrusel, chica)
        if (fuerza >= 1f) return e
        val f = fuerza
        return e.copy(
            sale = Pose(e.sale.x * f, 1 + (e.sale.escala - 1) * f, 1 + (e.sale.alfa - 1) * f, e.sale.giro * f, e.sale.vuelta * f),
            entra = e.entra.copy(alfa = e.entra.alfa * f),
            sombra = e.sombra * f, fondo = e.fondo * f, luz = e.luz * f, brilloSale = -1f, brilloEntra = -1f,
            avance = e.avance * f, zoomSale = 1 + (e.zoomSale - 1) * f, giroDisco = e.giroDisco * f,
        )
    }
}

internal val LocalMomentoCruce = compositionLocalOf<MomentoCruce?> { null }

/** Con las animaciones de Android quitadas, solo queda el fundido. En los demás modos dura unos segundos por canción. */
internal val cruceQuieto get() = ModoLigero.motivo == ModoLigero.Motivo.SIN_ANIMACIONES

@Composable
internal fun rememberMomentoCruce(song: Song?): MomentoCruce? {
    val cruce = vistaCrucePara(song)?.takeIf { it.plan != null }
    val cruceAhora by rememberUpdatedState(cruce)
    var momento by remember { mutableStateOf<MomentoCruce?>(null) }
    LaunchedEffect(cruce?.plan) {
        val plan = cruce?.plan
        if (plan == null) {
            val m = momento ?: return@LaunchedEffect
            if (m.ms < plan(m) - 400) {
                animate(m.fuerza, 0f, animationSpec = tween(220, easing = FastOutSlowInEasing)) { v, _ -> m.fuerza = v }
            }
            momento = null
            return@LaunchedEffect
        }
        val m = MomentoCruce(cruce, plan)
        // Al saltar, el plan definitivo llega cuando la nueva termina de cargar: se sigue de corrido desde donde iba la espera.
        m.ms = momento?.takeIf { plan.alSaltar && it.plan.toqueMs == plan.toqueMs }?.ms ?: EstadoAutomix.reloj.ahora(SystemClock.elapsedRealtime())
        momento = m
        var previo = 0L
        while (true) withFrameNanos { cuadro ->
            if (cruceAhora?.mezcla == 1f) {
                // Ya se entregó. Si fue antes de tiempo (adelantaste o saltaste), las portadas acaban de acomodarse rápido y
                // la barra ya es la del reproductor; si no, todo sigue de corrido hasta que la app muestre la nueva.
                if (m.ms < plan.entregaMs - 400) m.adelantada = true
                val paso = if (previo != 0L) (cuadro - previo) / 1e6 else 0.0
                m.ms += if (m.adelantada && m.ms < plan.entregaMs) paso * 14 else paso
            } else {
                // El reproductor da su posición a brincos: el reloj de cuadros avanza parejo y se va corrigiendo.
                val reloj = EstadoAutomix.reloj
                val real = reloj.ahora(SystemClock.elapsedRealtime())
                val sigue = m.ms + if (reloj.sonando && previo != 0L) (cuadro - previo) / 1e6 else 0.0
                m.ms = if (kotlin.math.abs(real - sigue) > 150) real else sigue + (real - sigue) * 0.08
            }
            previo = cuadro
        }
    }
    return momento
}

private fun plan(m: MomentoCruce) = m.plan.entregaMs

/** Una franja de luz que cruza en diagonal. Las orillas oscuras son para que también se vea sobre portadas blancas. */
internal fun Modifier.brillo(avance: () -> Float): Modifier = drawWithContent {
    drawContent()
    val a = avance()
    if (a < 0f || cruceQuieto) return@drawWithContent
    val u = s(a.toDouble()).toFloat()
    val fuerza = sin(PI * a).coerceIn(0.0, 1.0).pow(0.5).toFloat()
    // Dirección de 22° hacia abajo.
    val dx = 0.927f
    val dy = 0.375f
    val largo = size.width * dx + size.height * dy
    val medio = largo * 0.36f
    val c = -medio + (largo + 2 * medio) * u
    drawRect(
        Brush.linearGradient(
            0f to Color.Transparent,
            0.27f to Color.Black.copy(alpha = 0.18f * fuerza),
            0.40f to Color.White.copy(alpha = 0.18f * fuerza),
            0.50f to Color.White.copy(alpha = 0.58f * fuerza),
            0.60f to Color.White.copy(alpha = 0.18f * fuerza),
            0.73f to Color.Black.copy(alpha = 0.18f * fuerza),
            1f to Color.Transparent,
            start = Offset((c - medio) * dx, (c - medio) * dy),
            end = Offset((c + medio) * dx, (c + medio) * dy),
        ),
    )
}

/** El color de la nueva entra por la orilla derecha, a la altura de la portada, y en el golpe llena la pantalla. */
internal fun Modifier.luzDeCruce(momento: MomentoCruce?, color: () -> Color?): Modifier =
    if (momento == null) this else drawWithContent {
        drawContent()
        val c = color() ?: return@drawWithContent
        val e = momento.escena(carrusel = true)
        if (e.luz <= 0.005f || cruceQuieto || VistaMezcla.estilo != VistaMezcla.Estilo.LUZ) return@drawWithContent
        val abre = maxOf(e.crece * 0.45f, e.llena)
        val radio = size.height * (0.38f + 0.72f * abre)
        drawRect(
            Brush.radialGradient(
                0f to c.copy(alpha = 0.72f * e.luz),
                0.45f to c.copy(alpha = 0.32f * e.luz),
                1f to c.copy(alpha = 0f),
                center = Offset(size.width * (1.04f - 0.54f * e.llena), size.height * 0.38f),
                radius = radio.coerceAtLeast(1f),
            ),
        )
    }
