package dev.moros.onix.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Las cuentas de una portada que se escribe sola, sin Android: a qué hora pasa la pluma por cada lugar de los [trazos] (de 0 a 1, en el orden en que se escriben) y,
 * para cada punto de la portada, a qué hora le toca aparecer. [segundos] = lo que tarda en escribir todo.
 */
class Escritura(trazos: List<List<Float>>, segundos: Float) {
    /** Por dónde pasa la pluma (x, y, x, y…) y a qué hora. */
    private val lugares: FloatArray
    private val horas: FloatArray
    /** Cuándo suelta la pluma. */
    val fin: Float

    init {
        val xy = ArrayList<Float>()
        val h = ArrayList<Float>()
        var t = 0f
        for (z in trazos) {
            val puntos = parejos(z)
            val n = puntos.size / 2
            val curva = curvas(puntos)
            for (i in 0 until n) {
                // Despacio en las vueltas cerradas y al empezar y acabar cada trazo, como la mano.
                val orilla = min(i, n - 1 - i) * PASO
                t += PASO / ((0.45f + 0.55f * min(1f, orilla / 0.05f)) / (1f + 3.2f * min(curva[i], 0.35f)))
                xy += puntos[i * 2]; xy += puntos[i * 2 + 1]; h += t
            }
            t += ALZA
        }
        val k = segundos / (h.lastOrNull() ?: 1f)
        lugares = xy.toFloatArray()
        horas = FloatArray(h.size) { ESPERA + h[it] * k }
        fin = horas.lastOrNull() ?: 0f
    }

    /** El camino con un punto cada [PASO], suavizado: en la receta viene con los menos que se puede. */
    private fun parejos(z: List<Float>): FloatArray {
        val n = z.size / 2
        val va = FloatArray(n)
        for (i in 1 until n) va[i] = va[i - 1] + hypot(z[i * 2] - z[i * 2 - 2], z[i * 2 + 1] - z[i * 2 - 1])
        val cuantos = max(2, (va[n - 1] / PASO).toInt())
        val o = FloatArray(cuantos * 2)
        var j = 0
        for (i in 0 until cuantos) {
            val s = va[n - 1] * i / (cuantos - 1)
            while (j < n - 2 && va[j + 1] < s) j++
            val k = if (n < 2 || va[j + 1] == va[j]) 0f else ((s - va[j]) / (va[j + 1] - va[j])).coerceIn(0f, 1f)
            val b = min(n - 1, j + 1)
            o[i * 2] = z[j * 2] + (z[b * 2] - z[j * 2]) * k
            o[i * 2 + 1] = z[j * 2 + 1] + (z[b * 2 + 1] - z[j * 2 + 1]) * k
        }
        return FloatArray(o.size) { i ->
            val m = i / 2
            val r = min(3, min(m, cuantos - 1 - m))
            var s = 0f
            for (d in -r..r) s += o[(m + d) * 2 + i % 2]
            s / (2 * r + 1)
        }
    }

    /** Cuánto da vuelta en cada punto. */
    private fun curvas(p: FloatArray): FloatArray {
        val n = p.size / 2
        val hacia = FloatArray(n) { i -> val a = max(0, i - 1); val b = min(n - 1, i + 1); atan2(p[b * 2 + 1] - p[a * 2 + 1], p[b * 2] - p[a * 2]) }
        val gira = FloatArray(n) { i ->
            var d = hacia[min(n - 1, i + 1)] - hacia[max(0, i - 1)]
            if (d > PI) d -= 2 * PI.toFloat() else if (d < -PI) d += 2 * PI.toFloat()
            abs(d) / 2
        }
        return FloatArray(n) { i -> val a = max(0, i - 6); val b = min(n - 1, i + 6); (a..b).sumOf { gira[it].toDouble() }.toFloat() / (b - a + 1) }
    }

    /** En qué lugar de la lista va la pluma a los [t] segundos. */
    private fun en(t: Float): Int { val i = horas.binarySearch(t); return (if (i >= 0) i else -i - 1).coerceIn(0, horas.size - 1) }

    /** Dónde va la pluma y qué tanto se ve: (x, y, luz). Entre un trazo y el otro viaja por el aire y se apaga un poco. */
    fun pluma(t: Float, sale: FloatArray) {
        val i = en(t)
        var x = lugares[i * 2]
        var y = lugares[i * 2 + 1]
        var luz = suave(ESPERA - 0.3f, ESPERA + 0.1f, t) * (1f - suave(fin, fin + 0.6f, t))
        if (i > 0 && horas[i] - horas[i - 1] > 0.06f) {
            val k = suave(horas[i - 1], horas[i], t)
            x = lugares[i * 2 - 2] + (x - lugares[i * 2 - 2]) * k
            y = lugares[i * 2 - 1] + (y - lugares[i * 2 - 1]) * k
            luz *= 1f - 0.75f * 4f * k * (1f - k)
        }
        sale[0] = x; sale[1] = y; sale[2] = luz
    }

    /** El polvito que va soltando la pluma: [CHISPAS] veces (x, y, luz). Sale siempre igual para la misma hora, así no hay que recordar nada entre cuadros. */
    fun chispas(t: Float, sale: FloatArray) {
        // Una cada CADA segundos y la que ya se apagó deja su lugar.
        val ultima = ((t - ESPERA) / CADA).toInt()
        for (n in 0 until CHISPAS) {
            val k = ultima - n
            val nace = ESPERA + k * CADA
            val vive = 1.2f + 0.5f * azar(k * 4)
            val d = t - nace
            if (k < 0 || nace > fin || d < 0f || d > vive) { sale[n * 3 + 2] = 0f; continue }
            val i = en(nace)
            sale[n * 3] = lugares[i * 2] + (azar(k * 4 + 1) - 0.5f) * 0.024f * d
            sale[n * 3 + 1] = lugares[i * 2 + 1] + (0.01f + 0.016f * azar(k * 4 + 2)) * d + 0.0055f * d * d
            sale[n * 3 + 2] = (0.25f + 0.45f * azar(k * 4 + 3)) * suave(0f, 0.15f, d) * (1f - d / vive)
        }
    }

    private fun azar(n: Int): Float { var h = n * 374761393 + 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }

    /**
     * Para cada punto de una portada de [n] × [n]: arriba, a qué hora le toca (de 0 a 65535, en partes de [TOPE] segundos) y en los últimos 8 bits qué tan despacio aparece. Cerca
     * de un trazo la luz sale de golpe; la bruma de los lados se tarda.
     */
    fun mapa(n: Int): IntArray {
        val cual = IntArray(n * n) { -1 }
        val temprano = FloatArray(n * n) { Float.MAX_VALUE }
        val r = CERCA * n
        for (i in horas.indices) {
            val x = lugares[i * 2] * n - 0.5f
            val y = lugares[i * 2 + 1] * n - 0.5f
            for (b in max(0, (y - r).toInt())..min(n - 1, (y + r).toInt() + 1)) for (a in max(0, (x - r).toInt())..min(n - 1, (x + r).toInt() + 1)) {
                val d = hypot(a - x, b - y)
                val j = b * n + a
                // Donde se cruzan dos trazos manda el primero: si no, al primero le queda un hueco hasta que pasa el otro.
                if (d <= r && horas[i] < temprano[j]) temprano[j] = horas[i]
                if (d <= 1.5f && (cual[j] < 0 || d < lejos(cual[j], a, b, n))) cual[j] = i
            }
        }
        acercar(cual, n)
        val cerca = FloatArray(n * n) { lejos(cual[it], it % n, it / n, n) / n }
        val hora = FloatArray(n * n) { min(temprano[it], horas[max(0, cual[it])]) }
        // Lejos de las letras, a media distancia de dos trazos se notaba la raya donde acaba la bruma de uno: ahí las horas se revuelven.
        val revuelta = MascaraDeRecorte.promedio(MascaraDeRecorte.promedio(hora, n, (0.02f * n).toInt()), n, (0.015f * n).toInt())
        return IntArray(n * n) { i ->
            val d = cerca[i] * 900f
            val k = suave(8f, 45f, d)
            val h = min(hora[i] + (revuelta[i] - hora[i]) * k + d / 80f - 0.05f * exp(-d / 4f), fin + ACABA - TARDA)
            val tarda = 0.07f + 0.3f * suave(2f, 9f, d) + 1.5f * suave(3f, 70f, d)
            ((h / TOPE * 65535f).toInt().coerceIn(0, 65535) shl 8) or (tarda / TARDA * 255f).toInt().coerceIn(0, 255)
        }
    }

    private fun lejos(i: Int, x: Int, y: Int, n: Int): Float = if (i < 0) Float.MAX_VALUE else hypot(lugares[i * 2] * n - 0.5f - x, lugares[i * 2 + 1] * n - 0.5f - y)

    /** Cada punto aprende de los de junto cuál trazo le queda más cerca. Con dos pasadas alcanza para todos: preguntarle a cada uno por todos los trazos tardaba segundos. */
    private fun acercar(cual: IntArray, n: Int) {
        fun ve(j: Int, x: Int, y: Int) { val i = y * n + x; if (cual[j] >= 0 && lejos(cual[j], x, y, n) < lejos(cual[i], x, y, n)) cual[i] = cual[j] }
        for (vuelta in 0..1) {
            for (y in 0 until n) {
                for (x in 0 until n) { val i = y * n + x; if (y > 0) { ve(i - n, x, y); if (x > 0) ve(i - n - 1, x, y); if (x < n - 1) ve(i - n + 1, x, y) }; if (x > 0) ve(i - 1, x, y) }
                for (x in n - 2 downTo 0) ve(y * n + x + 1, x, y)
            }
            for (y in n - 1 downTo 0) {
                for (x in 0 until n) { val i = y * n + x; if (y < n - 1) { ve(i + n, x, y); if (x > 0) ve(i + n - 1, x, y); if (x < n - 1) ve(i + n + 1, x, y) }; if (x > 0) ve(i - 1, x, y) }
                for (x in n - 2 downTo 0) ve(y * n + x + 1, x, y)
            }
        }
    }

    companion object {
        /** Lo que espera la hoja vacía antes de que baje la pluma. */
        const val ESPERA = 0.8f
        /** Lo más que puede durar, con todo y lo que tarda en aparecer lo último. */
        const val TOPE = 24f
        const val TARDA = 2f
        /** Lo que falta desde que suelta la pluma hasta que ya apareció todo. */
        const val ACABA = 6f
        const val CHISPAS = 12
        private const val CADA = 0.14f
        private const val PASO = 0.0028f
        private const val ALZA = 0.11f
        private const val CERCA = 0.0065f

        internal fun suave(a: Float, b: Float, x: Float): Float { val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
    }
}
