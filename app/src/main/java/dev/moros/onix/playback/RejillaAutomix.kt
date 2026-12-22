package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * El dibujo del compás: cuánto golpe hay en cada dieciseisavo de cuatro tiempos, en graves y en agudos. El tiempo 0 es
 * el de [PulsoAutomix.referenciaMs]. No dice cuál es el "uno"; sirve para que dos canciones caigan bombo con bombo y
 * tarola con tarola.
 */
internal class CompasAutomix(val graves: FloatArray, val agudos: FloatArray)

/**
 * Tempo y fase sobre la envolvente de ataques COMPLETA, no sobre una lista de golpes. Buscar golpes sueltos fallaba con
 * ritmos sincopados (reguetón, cumbia, corridos) y daba el tempo en pasos de 5 ms: medio por ciento de error son 60 ms de
 * separación entre bombos después de doce segundos.
 */
internal object RejillaAutomix {
    private const val PASO_MS = 10.0
    private const val MIN_MS = 6_000

    class Resultado(val pulso: PulsoAutomix, val compas: CompasAutomix)

    /** Lo que crece cada banda, sin su promedio local y a la misma escala para todas. */
    private fun ataques(banda: FloatArray, desde: Int, hasta: Int): DoubleArray {
        val n = hasta - desde
        val f = DoubleArray(n)
        for (i in 4 until n) {
            val k = desde + i
            f[i] = max(0.0, banda[k] - (banda[k - 2] + banda[k - 3] + banda[k - 4]) / 3.0)
        }
        var suma = 0.0
        for (v in f) suma += v * v
        val escala = sqrt(suma / n)
        if (escala < 0.01) return DoubleArray(n)
        // Un solo golpe enorme (un platillo, una voz) no debe mandar sobre toda la cuenta.
        for (i in f.indices) f[i] = min(f[i] / escala, 4.0)
        return f
    }

    private fun centrar(e: DoubleArray): DoubleArray {
        val acum = DoubleArray(e.size + 1)
        for (i in e.indices) acum[i + 1] = acum[i] + e[i]
        return DoubleArray(e.size) { i ->
            val a = max(0, i - 50)
            val b = min(e.size, i + 51)
            e[i] - (acum[b] - acum[a]) / (b - a)
        }
    }

    /** [desde]..[hasta] en cuadros de 10 ms. [desdeMs] = el instante del cuadro 0. */
    fun buscar(energia: FloatArray, graves: FloatArray, brillo: FloatArray, desdeMs: Long, desde: Int, hasta: Int): Resultado? {
        val n = hasta - desde
        if (n * PASO_MS < MIN_MS) return null
        val g = ataques(graves, desde, hasta)
        val t = ataques(energia, desde, hasta)
        val b = ataques(brillo, desde, hasta)
        val env = centrar(DoubleArray(n) { g[it] + t[it] + 0.8 * b[it] })
        var total = 0.0
        for (v in env) total += v * v
        if (total <= 0.0) return null

        val r = DoubleArray(min(420, n / 2))
        for (lag in 20 until r.size) {
            var xy = 0.0
            for (i in lag until n) xy += env[i] * env[i - lag]
            r[lag] = xy / total * n / (n - lag)
        }
        fun en(x: Double): Double {
            val i = floor(x).toInt()
            if (i < 21 || i + 2 >= r.size) return 0.0
            // El pico puede caer entre dos cuadros o moverse uno.
            return max(r[i - 1], max(r[i], max(r[i + 1], r[i + 2])))
        }
        // Un tempo de verdad también se repite a los 2 y a los 4 tiempos (el compás).
        fun nota(p: Double): Double {
            val octavas = ln(p / 50.0) / ln(2.0)
            return (en(p) + 0.8 * en(2 * p) + 0.8 * en(4 * p)) * exp(-0.5 * (octavas / 0.75) * (octavas / 0.75))
        }
        val candidatos = ArrayList<Pair<Double, Double>>()
        var p = 30.0
        while (p <= 100.0) {
            candidatos += p to nota(p)
            p += 0.5
        }
        val elegidos = ArrayList<Pair<Double, Double>>()
        for ((q, v) in candidatos.sortedByDescending { it.second }) {
            if (v <= 0.05 || elegidos.size == 4) break
            // Todas en la misma escala (75 a 150 por minuto): contar una a 62 y la otra a 124 no deja comparar sus golpes.
            val escala = if (q > 80) q / 2 else if (q < 40) q * 2 else q
            if (elegidos.none { abs(it.first - escala) < escala * 0.04 }) elegidos += escala to v
        }
        return elegidos.mapNotNull { (q, v) -> evaluar(q, env, g, b, desdeMs + desde * PASO_MS, v) }
            .maxByOrNull { it.pulso.confianza }
    }

    private fun evaluar(inicial: Double, env: DoubleArray, g: DoubleArray, b: DoubleArray, origenMs: Double, nota: Double): Resultado? {
        val n = env.size
        // 1 · Afinar el periodo: donde la envolvente gira más junta.
        fun fuerza(p: Double): Double {
            var s = 0.0
            for (armonico in 1..2) {
                val w = 2 * PI * armonico / p
                val c1 = cos(w)
                val s1 = sin(w)
                var c = 1.0
                var q = 0.0
                var x = 0.0
                var y = 0.0
                for (v in env) {
                    x += v * c
                    y += v * q
                    val nc = c * c1 - q * s1
                    q = q * c1 + c * s1
                    c = nc
                }
                s += hypot(x, y) / armonico
            }
            return s
        }
        var periodo = inicial
        for ((ancho, paso) in listOf(0.02 to 0.002, 0.002 to 0.0002)) {
            val centro = periodo
            var mejor = -1.0
            var k = -ancho
            while (k <= ancho) {
                val f = fuerza(centro * (1 + k))
                if (f > mejor) { mejor = f; periodo = centro * (1 + k) }
                k += paso
            }
        }
        // 2 · Fase: doblar la envolvente sobre un tiempo y tomar donde pega.
        val casillas = 64
        fun doblar(desde: Int, hasta: Int): DoubleArray {
            val d = DoubleArray(casillas)
            for (i in desde until hasta) {
                val f = (i / periodo - floor(i / periodo)) * casillas
                d[floor(f).toInt().coerceIn(0, casillas - 1)] += env[i]
            }
            return DoubleArray(casillas) { i -> (-2..2).sumOf { j -> d[Math.floorMod(i + j, casillas)] * (3 - abs(j)) } }
        }
        val doblez = doblar(0, n)
        var fase = (doblez.indices.maxBy { doblez[it] } + 0.5) / casillas * periodo
        // 3 · Ajuste fino con los golpes que sí caen: recta por mínimos cuadrados.
        repeat(3) {
            var sw = 0.0; var sk = 0.0; var st = 0.0; var skk = 0.0; var skt = 0.0
            val golpes = ((n - 1 - fase) / periodo).toInt()
            for (k in 0..golpes) {
                val c = fase + k * periodo
                var v = 0.35
                var donde = -1
                for (i in (c - 5).toInt()..(c + 5).toInt()) if (i in 1 until n - 1 && env[i] > v) { v = env[i]; donde = i }
                if (donde < 0) continue
                // Entre cuadros: 10 ms es demasiado grueso para fijar la fase.
                val izq = env[donde - 1]
                val der = env[donde + 1]
                val curva = izq - 2 * v + der
                val x = donde + if (curva < 0) (0.5 * (izq - der) / curva).coerceIn(-0.5, 0.5) else 0.0
                val w = v / (1 + (x - c) * (x - c))
                sw += w; sk += w * k; st += w * x; skk += w * k * k; skt += w * k * x
            }
            val den = sw * skk - sk * sk
            if (sw <= 0 || den <= 0) return null
            val nuevo = (sw * skt - sk * st) / den
            if (abs(nuevo / periodo - 1) > 0.01) return@repeat
            periodo = nuevo
            fase = (st - nuevo * sk) / sw
        }
        // Los platillos y el güiro van a contratiempo, y el bajo del house también: cada uno por su lado engaña. Un bombo
        // trae grave y chasquido en el mismo instante; el tiempo es donde caen los dos juntos.
        fun bajo(corrido: Double): Double {
            var s = 0.0
            var x = fase + corrido
            while (x < n - 3) {
                if (x >= 3) {
                    val grave = (-2..2).maxOf { g[round(x).toInt() + it] }
                    s += 0.5 * grave + min(grave, (-2..2).maxOf { b[round(x).toInt() + it] })
                }
                x += periodo
            }
            return s
        }
        if (bajo(periodo / 2) > bajo(0.0) * 1.15) fase += periodo / 2
        fase -= floor(fase / periodo) * periodo
        // 4 · ¿Se sostiene? Cuántos tiempos traen golpe y si la fase es la misma al principio y al final.
        val golpes = ((n - 1 - fase) / periodo).toInt()
        val con = BooleanArray(golpes + 1)
        var encima = 0.0
        var fuera = 0.0
        for (k in con.indices) {
            val c = fase + k * periodo
            fun pico(x: Double): Double {
                var v = 0.0
                for (i in round(x).toInt() - 2..round(x).toInt() + 2) if (i in 0 until n) v = max(v, env[i])
                return v
            }
            val v = pico(c)
            con[k] = v > 0.35
            encima += v
            fuera += pico(c + periodo * 0.37)
        }
        val primero = con.indices.firstOrNull { con[it] } ?: return null
        val ultimo = con.indices.last { con[it] }
        if (ultimo - primero < 10) return null
        val densidad = con.count { it }.toDouble() / (ultimo - primero + 1)
        val contraste = ((encima - fuera) / (encima + fuera + 1e-9)).coerceIn(0.0, 1.0)
        fun centro(d: DoubleArray): Double {
            // Solo cerca de la fase elegida: un contratiempo fuerte en una mitad no es otro tempo.
            val base = fase / periodo * casillas
            val i = (-9..9).maxBy { d[Math.floorMod(round(base).toInt() + it, casillas)] }
            return i / casillas.toDouble() * periodo * PASO_MS
        }
        val deriva = abs(centro(doblar(0, n / 2)) - centro(doblar(n / 2, n)))
        val estable = (1 - (deriva - 20) / 60).coerceIn(0.0, 1.0)
        val confianza = (0.40 * densidad + 0.35 * contraste + 0.25 * (nota / 1.2).coerceIn(0.0, 1.0)) * (0.5 + 0.5 * estable)
        val periodoMs = periodo * PASO_MS
        val referencia = origenMs + (fase + 0.5) * PASO_MS
        return Resultado(
            PulsoAutomix(periodoMs, referencia, (referencia + primero * periodoMs).toLong(), (referencia + ultimo * periodoMs).toLong(), confianza),
            compas(g, b, periodo, fase),
        )
    }

    private fun compas(g: DoubleArray, b: DoubleArray, periodo: Double, fase: Double): CompasAutomix {
        fun perfil(e: DoubleArray): FloatArray {
            val s = DoubleArray(16)
            val c = IntArray(16)
            for (i in e.indices) {
                val k = Math.floorMod(round((i - fase) / periodo * 4).toInt(), 16)
                s[k] += e[i]
                c[k]++
            }
            return FloatArray(16) { (s[it] / max(1, c[it])).toFloat() }
        }
        return CompasAutomix(perfil(g), perfil(b))
    }
}
