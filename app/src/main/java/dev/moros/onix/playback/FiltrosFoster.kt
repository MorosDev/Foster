package dev.moros.onix.playback

import kotlinx.serialization.Serializable
import kotlin.math.*

@Serializable
data class BandaPro(val hz: Int, val db: Float = 0f, val q: Float = 1f, val activa: Boolean = true) {
    fun acotada() = copy(hz = hz.coerceIn(20, 20000),
        db = if (db.isFinite()) db.coerceIn(-12f, 12f) else 0f,
        q = if (q.isFinite()) q.coerceIn(0.25f, 12f) else 1f)
}

@Serializable
data class CurvaPro(val modo: Int, val puntos: List<BandaPro>) {
    companion object {
        const val PARAMETRICO = 0
        val modos = listOf(5, 10, 15, 31, PARAMETRICO)
        private val tercio = listOf(20, 25, 32, 40, 50, 63, 80, 100, 125, 160, 200, 250, 315, 400, 500,
            630, 800, 1000, 1250, 1600, 2000, 2500, 3150, 4000, 5000, 6300, 8000, 10000, 12500, 16000, 20000)

        fun crear(modo: Int, anterior: CurvaPro? = null): CurvaPro {
            val centros = when (modo) {
                5 -> CurvaFoster.frecuencias
                10 -> tercio.filterIndexed { i, _ -> i % 3 == 2 }
                15 -> tercio.filterIndexed { i, _ -> i % 2 == 1 }
                31 -> tercio
                else -> CurvaFoster.frecuencias
            }
            val q = when (modo) { 10 -> 1.41f; 15 -> 2.14f; 31 -> 4.32f; else -> 0.85f }
            val previos = anterior?.puntos.orEmpty().filter { it.activa }.sortedBy { it.hz }
            if (modo == PARAMETRICO && previos.size in 1..10) return CurvaPro(modo, previos)
            return CurvaPro(modo, centros.map { hz ->
                val inf = previos.lastOrNull { it.hz <= hz } ?: previos.firstOrNull()
                val sup = previos.firstOrNull { it.hz >= hz } ?: previos.lastOrNull()
                val db = when {
                    inf == null || sup == null -> 0f
                    inf.hz == sup.hz -> inf.db
                    else -> inf.db + (sup.db - inf.db) * (ln(hz.toFloat() / inf.hz) / ln(sup.hz.toFloat() / inf.hz))
                }
                BandaPro(hz, db, q)
            })
        }
    }
}

/**
 * Respuesta en magnitud de los filtros en cascada. Para cinco bandas se usa el
 * pasabanda sumado del motor original. En los demás modos son campanas de Q constante.
 */
internal class RespuestaEq(curva: CurvaPro, private val fs: Int = 48000) {
    private class Pico(p: BandaPro, fs: Int, clasico: Boolean) {
        val centro = p.hz
        val coseno = cos(2 * PI * p.hz / fs)
        val g = 10.0.pow(p.db / 20.0)
        val alfa = sin(2 * PI * p.hz / fs) / (2 * p.q * if (clasico) 1.0 else sqrt(g))
        val cuadrado = g * g
    }
    private val picos = curva.puntos.filter { it.activa && it.db != 0f && it.hz * 2 < fs }
        .map { Pico(it.acotada(), fs, curva.modo == 5) }.toTypedArray()

    fun db(hz: Double): Float {
        if (hz * 2 >= fs || picos.isEmpty()) return 0f
        val w = 2 * PI * hz / fs
        val c = cos(w)
        val s = sin(w)
        var potencia = 1.0
        for (p in picos) {
            val d = c - p.coseno
            val b = p.alfa * s
            potencia *= (d * d + b * b * p.cuadrado) / (d * d + b * b)
        }
        return (10 * log10(potencia)).toFloat()
    }

    // Reserva para el máximo estimado del EQ, independiente del nivel de la canción.
    fun margen(realce: Float = 0f): Float {
        fun combinado(hz: Double) = db(hz) + realce * Bajito.db(hz)
        var pico = 0f
        for (p in picos) pico = max(pico, combinado(p.centro.toDouble()))
        if (realce > 0f || picos.isNotEmpty()) for (i in 0..240) pico = max(pico, combinado(20.0 * 10.0.pow(i / 80.0)))
        return pico
    }
}

/** Dos bancos precalculados en memoria para cruzar curvas sin interpolar polos ni reservar por muestra. */
internal class FiltrosFoster(private val fs: Int) {
    private class Pico {
        var b0 = 0.0
        var b1 = 0.0
        var b2 = 0.0
        var a2 = 0.0
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0

        fun configurar(b: BandaPro, fs: Int) {
            val w = 2 * PI * b.hz / fs
            val a = 10.0.pow(b.db / 40.0)
            val alfa = sin(w) / (2.0 * b.q)
            val escala = 1.0 / (1 + alfa / a)
            b0 = (1 + alfa * a) * escala
            b1 = -2 * cos(w) * escala
            b2 = (1 - alfa * a) * escala
            a2 = (1 - alfa / a) * escala
            x1 = 0.0
            x2 = 0.0
            y1 = 0.0
            y2 = 0.0
        }
    }

    private class Banco {
        val picos = Array(31) { Pico() }
        var cantidad = 0
        var izq = 0f
        var der = 0f

        fun configurar(curva: CurvaPro?, fs: Int) {
            cantidad = 0
            if (curva == null) return
            for (i in 0 until min(31, curva.puntos.size)) {
                val b = curva.puntos[i]
                if (b.activa && b.db != 0f && b.hz * 2 < fs) picos[cantidad++].configurar(b, fs)
            }
        }

        fun procesar(l: Float, r: Float) {
            var x = l.toDouble()
            var y = r.toDouble()
            for (i in 0 until cantidad) {
                val p = picos[i]
                val u = p.b0 * x + p.x1
                val v = p.b0 * y + p.y1
                p.x1 = p.b1 * (x - u) + p.x2
                p.y1 = p.b1 * (y - v) + p.y2
                p.x2 = p.b2 * x - p.a2 * u
                p.y2 = p.b2 * y - p.a2 * v
                x = u
                y = v
            }
            izq = x.toFloat()
            der = y.toFloat()
        }
    }

    private var actual = Banco()
    private var otro = Banco()
    private var objetivo: CurvaPro? = null
    private var restante = 0
    private var pasos = 1
    var izq = 0f
        private set
    var der = 0f
        private set
    val activo get() = actual.cantidad > 0 || restante > 0

    fun limpiar() {
        actual.cantidad = 0
        otro.cantidad = 0
        restante = 0
        objetivo = null
    }

    fun iniciar(curva: CurvaPro?) {
        objetivo = curva
        actual.configurar(curva, fs)
    }

    private fun resonante(curva: CurvaPro?) =
        curva?.puntos?.any { it.activa && it.db != 0f && it.q >= 4f && it.hz <= 150 } == true

    fun ajustar(curva: CurvaPro?) {
        if (objetivo == curva || restante > 0) return
        // Los graves estrechos tardan más en asentarse. Durante el cruce se conserva
        // el banco saliente y se toma el ajuste más reciente al siguiente bloque libre.
        pasos = max(1, fs / if (resonante(curva) || resonante(objetivo)) 20 else 50)
        objetivo = curva
        otro.configurar(curva, fs)
        restante = pasos
    }

    fun procesar(l: Float, r: Float) {
        actual.procesar(l, r)
        izq = actual.izq
        der = actual.der
        if (restante > 0) {
            otro.procesar(l, r)
            val u = 1f - (--restante).toFloat() / pasos
            val t = u * u * (3f - 2f * u)
            izq += (otro.izq - izq) * t
            der += (otro.der - der) * t
            if (restante == 0) {
                val viejo = actual
                actual = otro
                otro = viejo
            }
        }
    }
}
