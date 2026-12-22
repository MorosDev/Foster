package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Lo que un DJ hace con las manos en UNA de las dos pistas: quitar o soltar los graves, adelgazar y dejar en eco. Va por
 * tiempo del archivo y no por reloj: el audio se procesa medio segundo antes de oírse, y movido desde fuera el cambio
 * de graves caía después del golpe.
 */
internal class GuionDj(val plan: PlanDj, val entra: Boolean) {
    /** Cuánto quedan quitados los graves en ese instante: 0 = completos, 1 = fuera. */
    fun sinGraves(ms: Double): Double {
        if (plan.pase != PaseDj.MEZCLA) return 0.0
        val velocidad = if (entra) plan.velocidadB else 1.0
        val centro = if (entra) plan.cambioB.toDouble() else plan.cambioMs.toDouble()
        // En medio tiempo: se siente como un cambio y no como un fundido.
        val x = ((ms - centro) / (plan.periodoMs * velocidad) * 2 + 1).coerceIn(0.0, 1.0)
        val s = x * x * (3 - 2 * x)
        return if (entra) 1 - s else s
    }

    /** Frecuencia desde la que se deja pasar (barrido), en Hz; 0 = sin filtro. */
    fun corte(ms: Double): Double {
        if (entra || plan.pase == PaseDj.MEZCLA) return 0.0
        val x = ((ms - (plan.cambioMs - plan.preparacionMs)) / plan.preparacionMs).coerceIn(0.0, 1.0)
        if (x <= 0) return 0.0
        return 25.0 * (if (plan.pase == PaseDj.BARRIDO) 36.0 else 9.0).pow(x)
    }

    /** La señal directa: se corta en el golpe y queda el eco. */
    fun directa(ms: Double): Double =
        if (entra || plan.pase == PaseDj.MEZCLA) 1.0 else 1 - ((ms - plan.cambioMs + 12) / 12).coerceIn(0.0, 1.0)

    /** Cuánto entra al eco: solo el último tiempo, para que repita eso y no una papilla. */
    fun alEco(ms: Double): Double {
        if (entra || plan.pase == PaseDj.MEZCLA) return 0.0
        val x = (ms - (plan.cambioMs - plan.periodoMs)) / plan.periodoMs
        return if (x <= 0 || x >= 1) 0.0 else minOf(x * 8, (1 - x) * 40, 1.0)
    }
}

/** Ejecuta un [GuionDj]. Trabaja en unidades PCM, en el hilo de audio, sin reservar memoria al sonar. */
internal class MezcladorDj(private val fs: Int) {
    /** Filtro de estado variable (TPT): se puede mover su frecuencia o su ganancia sin que truene. */
    private class Svf {
        var g = 0.0
        var k = 1.4142
        var m0 = 1.0
        var m1 = 0.0
        var m2 = 0.0
        private var a1 = 1.0
        private var a2 = 0.0
        private var a3 = 0.0
        private var s1 = 0.0
        private var s2 = 0.0

        fun poner() {
            a1 = 1 / (1 + g * (g + k))
            a2 = g * a1
            a3 = g * a2
        }

        fun pasar(x: Double): Double {
            val v3 = x - s2
            val v1 = a1 * s1 + a2 * v3
            val v2 = s2 + a2 * s1 + a3 * v3
            s1 = 2 * v1 - s1
            s2 = 2 * v2 - s2
            return m0 * x + m1 * v1 + m2 * v2
        }

        fun limpiar() { s1 = 0.0; s2 = 0.0 }
    }

    private val graves = Array(4) { Svf() }
    private val barrido = Array(2) { Svf() }
    private val base = tan(PI * 190.0 / fs)
    private val eco = Array(2) { FloatArray((fs * 0.8).roundToInt()) }
    private var largo = 0
    private var cursor = 0
    private val pasaBajos = 1 - exp(-2 * PI * 4_500 / fs)
    private val pasaAltos = 1 - exp(-2 * PI * 220 / fs)
    private val lp = DoubleArray(2)
    private val hp = DoubleArray(2)
    private var guion: GuionDj? = null
    private var n = 0
    private var quitados = 0.0
    private var hz = 0.0
    private var directa = 1.0
    private var pasoDirecta = 0.0
    private var envio = 0.0
    private var pasoEnvio = 0.0

    var izquierda = 0f
        private set
    var derecha = 0f
        private set

    fun usar(g: GuionDj?) {
        if (g === guion) return
        guion = g
        n = 0
        quitados = 0.0; hz = 0.0; directa = 1.0; envio = 0.0; pasoDirecta = 0.0; pasoEnvio = 0.0
        graves.forEach { it.limpiar() }
        barrido.forEach { it.limpiar() }
        eco.forEach { it.fill(0f) }
        lp.fill(0.0); hp.fill(0.0)
        cursor = 0
        if (g != null) {
            // Con tempos lentos, el eco a medio tiempo se siente más rítmico (y cabe en la memoria).
            var p = g.plan.periodoMs
            while (p > 560) p /= 2
            largo = (p * fs / 1000).roundToInt().coerceIn(1, eco[0].size)
            if (g.entra) mover(g.plan.posicionB.toDouble(), g, true)
        }
    }

    private fun mover(ms: Double, g: GuionDj, deGolpe: Boolean) {
        val q = g.sinGraves(ms)
        if (q != quitados || deGolpe) {
            quitados = q
            // Dos repisas de −20 dB: el bajo se va de verdad y no queda peleando con el otro.
            val amp = 10.0.pow(-20 * q / 40)
            for (f in graves) {
                f.g = base / sqrt(amp)
                f.m1 = f.k * (amp - 1)
                f.m2 = amp * amp - 1
                f.poner()
            }
        }
        val c = g.corte(ms)
        if (c != hz) {
            hz = c
            for (f in barrido) {
                f.k = 1.1
                f.g = tan(PI * minOf(c, fs * 0.4) / fs)
                f.m0 = 1.0; f.m1 = -f.k; f.m2 = -1.0
                f.poner()
            }
        }
        val siguiente = ms + PASO * 1000.0 / fs
        pasoDirecta = (g.directa(siguiente) - directa) / PASO
        pasoEnvio = (g.alEco(siguiente) - envio) / PASO
    }

    /** [ms] = instante del archivo de esta muestra. */
    fun procesar(l: Float, r: Float, ms: Double) {
        val g = guion
        if (g == null) {
            izquierda = l
            derecha = r
            return
        }
        if (n == 0) mover(ms, g, false)
        if (++n == PASO) n = 0
        directa += pasoDirecta
        envio += pasoEnvio
        var i = l.toDouble()
        var d = r.toDouble()
        if (quitados > 0) {
            i = graves[1].pasar(graves[0].pasar(i))
            d = graves[3].pasar(graves[2].pasar(d))
        }
        if (hz > 0) {
            i = barrido[0].pasar(i)
            d = barrido[1].pasar(d)
        }
        if (!g.entra && g.plan.pase != PaseDj.MEZCLA) {
            i = conEco(0, i)
            d = conEco(1, d)
            cursor = (cursor + 1) % largo
        }
        izquierda = i.toFloat()
        derecha = d.toFloat()
    }

    private fun conEco(canal: Int, x: Double): Double {
        val linea = eco[canal]
        val vuelve = linea[cursor].toDouble()
        // Cada repetición pierde graves y brillo: se aleja en vez de amontonarse sobre la nueva.
        lp[canal] += pasaBajos * (vuelve - lp[canal])
        hp[canal] += pasaAltos * (lp[canal] - hp[canal])
        val limpia = lp[canal] - hp[canal]
        val guarda = x * envio + limpia * 0.62
        linea[cursor] = if (abs(guarda) < 1e-6) 0f else guarda.toFloat()
        return x * directa + limpia * 0.8
    }

    private companion object {
        const val PASO = 16
    }
}
