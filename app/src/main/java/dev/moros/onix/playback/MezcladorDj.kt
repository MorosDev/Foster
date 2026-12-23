package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Lo que un DJ hace con las manos en UNA de las dos pistas: subirla o bajarla, quitar o soltar los graves y adelgazar. Va por
 * tiempo del archivo y no por reloj: el audio se procesa medio segundo antes de oírse, y movido desde fuera el cambio
 * de graves caía después del golpe. Además así la mezcla sale pareja aunque la app se trabe o Android la frene.
 */
internal class GuionDj(val plan: PlanDj, val entra: Boolean) {
    @Volatile private var empezo = false

    fun volumen(ms: Double): Double {
        if (entra) return plan.volumenEntra(plan.inicioMs + (ms - plan.posicionB) / plan.velocidadB)
        // El mismo reproductor sigue de corrido con la siguiente de la cola: esa ya va sonando en el otro.
        if (ms >= plan.inicioMs) empezo = true else if (empezo && ms < plan.inicioMs - 5_000) return 0.0
        return plan.volumenSale(ms)
    }

    /** Cuánto quedan quitados los graves en ese instante: 0 = completos, 1 = fuera. */
    fun sinGraves(ms: Double): Double {
        val velocidad = if (entra) plan.velocidadB else 1.0
        val centro = if (entra) plan.cambioB.toDouble() else plan.cambioMs.toDouble()
        // Al compás, en medio tiempo: se siente como un cambio. En el relevo, poco a poco: ahí no debe sentirse nada.
        val ancho = plan.periodoMs * velocidad * if (plan.pase == PaseDj.MEZCLA) 0.5 else 3.0
        val x = ((ms - centro) / ancho + if (plan.pase == PaseDj.MEZCLA) 1.0 else 0.5).coerceIn(0.0, 1.0)
        val s = x * x * (3 - 2 * x)
        return if (entra) 1 - s else s
    }

    /** Frecuencia desde la que se deja pasar a la que sale, en Hz; 0 = sin filtro. Se adelgaza para hacerle lugar a la otra. */
    fun corte(ms: Double): Double {
        if (entra || plan.pase == PaseDj.MEZCLA) return 0.0
        val x = ((ms - plan.inicioMs) / plan.duracionMs).coerceIn(0.0, 1.0)
        return if (x <= 0) 0.0 else 20.0 * 22.0.pow(x)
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
    private var guion: GuionDj? = null
    private var n = 0
    private var quitados = 0.0
    private var hz = 0.0
    /** Va aparte y se aplica al final: antes del compresor o del modo nocturno, ellos lo volverían a subir. */
    var ganancia = 1f
        private set
    private var pasoGanancia = 0f
    var izquierda = 0f
        private set
    var derecha = 0f
        private set

    fun usar(g: GuionDj?) {
        if (g === guion) return
        guion = g
        n = 0
        quitados = 0.0
        hz = 0.0
        graves.forEach { it.limpiar() }
        barrido.forEach { it.limpiar() }
        pasoGanancia = 0f
        if (g == null) ganancia = 1f
        else if (g.entra) {
            ganancia = g.volumen(g.plan.posicionB.toDouble()).toFloat()
            mover(g.plan.posicionB.toDouble(), g, true)
        }
    }

    private fun mover(ms: Double, g: GuionDj, deGolpe: Boolean) {
        pasoGanancia = (g.volumen(ms + PASO * 1000.0 / fs).toFloat() - ganancia) / PASO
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
        ganancia += pasoGanancia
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
        izquierda = i.toFloat()
        derecha = d.toFloat()
    }

    private companion object {
        const val PASO = 16
    }
}
