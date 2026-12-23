package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * De qué está hecho el sonido: qué instrumentos y qué voz, sin importar las notas. Son los coeficientes que se usan para
 * reconocer voces: se mira el espectro once veces por segundo y se guarda su forma, cuánto cambia y qué tan seguido.
 *
 * El tempo y el tono dicen si dos canciones CABEN juntas; esto dice si se PARECEN. Una bachata y un reguetón al mismo tempo
 * se mezclan perfecto y de todos modos suenan raras.
 */
internal class TimbreAutomix {
    private var fs = 0
    private var filtros: Array<Array<Pair<Int, Double>>> = emptyArray()
    private val re = DoubleArray(N)
    private val im = DoubleArray(N)
    private val buffer = DoubleArray(N)
    private var n = 0
    private var bloqueUs = 0L
    private var enBloque = 0
    private val cuando = ArrayList<Long>()
    private val cuadros = ArrayList<FloatArray>()

    fun iniciarBloque(inicioUs: Long, frecuencia: Int) {
        if (fs == 0) {
            fs = frecuencia
            // Con menos frecuencia faltan los agudos y ya no se compara con lo mismo.
            if (fs >= 32_000) filtros = filtrosDe(fs)
        }
        bloqueUs = inicioUs
        enBloque = 0
    }

    fun agregar(mono: Double) {
        if (filtros.isEmpty()) return
        if (n < N) buffer[n] = mono
        n++
        enBloque++
        if (n == N) mirar(bloqueUs / 1000 + enBloque * 1000L / fs)
        if (n >= SALTO) n = 0
    }

    private fun mirar(ms: Long) {
        for (i in 0 until N) { re[i] = buffer[i] * VENTANA[i]; im[i] = 0.0 }
        transformar(re, im)
        var total = 0.0
        val bandas = DoubleArray(BANDAS) { b ->
            var s = 0.0
            for ((k, peso) in filtros[b]) s += (re[k] * re[k] + im[k] * im[k]) * peso
            total += s
            ln(s + 1e-6)
        }
        // El silencio no tiene timbre.
        if (total < 1e-3) return
        cuando += ms
        cuadros += FloatArray(COEFICIENTES) { c ->
            var x = 0.0
            for (b in 0 until BANDAS) x += bandas[b] * COSENOS[c][b]
            x.toFloat()
        }
    }

    /** El timbre de ese tramo, ya en la escala con la que se compara. null = muy poco audio. */
    fun resumen(desdeMs: Long, hastaMs: Long): FloatArray? {
        val x = cuando.indices.filter { cuando[it] in desdeMs..hastaMs }.map { cuadros[it] }
        if (x.size < 60) return null
        val salida = FloatArray(COEFICIENTES * 3)
        for (c in 0 until COEFICIENTES) {
            val media = x.sumOf { it[c].toDouble() } / x.size
            var varia = 0.0
            var brinca = 0.0
            for (i in x.indices) {
                varia += (x[i][c] - media).pow(2)
                if (i > 0) brinca += (x[i][c] - x[i - 1][c]).toDouble().pow(2)
            }
            salida[c] = (media / ESCALA[c]).toFloat()
            salida[COEFICIENTES + c] = (sqrt(varia / x.size) / ESCALA[COEFICIENTES + c]).toFloat()
            salida[COEFICIENTES * 2 + c] = (sqrt(brinca / x.size) / ESCALA[COEFICIENTES * 2 + c]).toFloat()
        }
        return salida
    }

    companion object {
        private const val N = 2_048
        private const val SALTO = 4_096
        private const val BANDAS = 26
        const val COEFICIENTES = 12

        private val VENTANA = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / N) }
        private val COSENOS = Array(COEFICIENTES) { c -> DoubleArray(BANDAS) { b -> cos(PI * (c + 1) * (b + 0.5) / BANDAS) } }
        private val GIROS = DoubleArray(N / 2) { cos(2 * PI * it / N) } to DoubleArray(N / 2) { -sin(2 * PI * it / N) }

        /** Cuánto varía cada número entre canciones de muchos estilos. Sin esto, unos pocos decidirían todo. */
        private val ESCALA = floatArrayOf(
            8.329f, 7.047f, 4.964f, 3.219f, 2.624f, 2.683f, 2.320f, 2.036f, 1.333f, 1.480f, 1.074f, 1.238f,
            3.684f, 2.089f, 1.207f, 1.153f, 0.964f, 0.891f, 0.740f, 0.843f, 0.673f, 0.600f, 0.576f, 0.516f,
            4.054f, 1.811f, 1.348f, 1.153f, 1.024f, 0.952f, 0.744f, 0.831f, 0.681f, 0.606f, 0.616f, 0.564f,
        )

        private fun filtrosDe(fs: Int): Array<Array<Pair<Int, Double>>> {
            fun mel(f: Double) = 2_595 * log10(1 + f / 700)
            val a = mel(60.0)
            val b = mel(14_000.0)
            val p = DoubleArray(BANDAS + 2) { 700 * (10.0.pow((a + (b - a) * it / (BANDAS + 1)) / 2_595) - 1) * N / fs }
            return Array(BANDAS) { q ->
                (ceil(p[q]).toInt()..floor(p[q + 2]).toInt()).map { k ->
                    k to (if (k <= p[q + 1]) (k - p[q]) / (p[q + 1] - p[q]) else (p[q + 2] - k) / (p[q + 2] - p[q + 1])).coerceAtLeast(0.0)
                }.ifEmpty { listOf(p[q + 1].roundToInt() to 1.0) }.toTypedArray()
            }
        }

        private fun transformar(re: DoubleArray, im: DoubleArray) {
            var j = 0
            for (i in 1 until N) {
                var b = N shr 1
                while (j and b != 0) { j = j xor b; b = b shr 1 }
                j = j xor b
                if (i < j) {
                    val x = re[i]; re[i] = re[j]; re[j] = x
                    val y = im[i]; im[i] = im[j]; im[j] = y
                }
            }
            val (cosenos, senos) = GIROS
            var l = 2
            while (l <= N) {
                val paso = N / l
                for (i in 0 until N step l) for (k in 0 until l / 2) {
                    val c = cosenos[k * paso]
                    val s = senos[k * paso]
                    val a = i + k
                    val b = a + l / 2
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x; im[b] = im[a] - y
                    re[a] += x; im[a] += y
                }
                l *= 2
            }
        }

        /** Qué tan distintas suenan: menos de 0.8 son primas; de 1.3 para arriba, ni se conocen. */
        fun distancia(a: FloatArray, b: FloatArray): Double {
            var s = 0.0
            for (i in a.indices) s += (a[i] - b[i]).toDouble().pow(2)
            return sqrt(s / a.size)
        }
    }
}
