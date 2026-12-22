package dev.moros.onix.playback

import kotlin.math.*

/**
 * Reconstrucción 4× por canal. La fase entera ya está en la entrada. Las otras tres
 * usan sinc con ventana Blackman y ganancia unitaria en continua. El historial
 * duplicado evita el módulo en el producto escalar. Las amplitudes están en PCM16.
 */
internal class DetectorPicoReal(techo: Float = 0f) {
    private val umbral = techo / margen
    private var revisar = 0
    private val izq = FloatArray(2 * N)
    private val der = FloatArray(2 * N)
    private var cursor = 0

    fun agregar(i: Float, d: Float): Float {
        val k = cursor
        izq[k] = i
        izq[k + N] = i
        der[k] = d
        der[k + N] = d
        cursor = (k + 1) % N
        var pico = max(abs(i), abs(d))
        // Si las N muestras de ambos canales son pequeñas, ni la suma de los valores
        // absolutos de los coeficientes alcanza el techo. El medidor siempre reconstruye.
        if (umbral > 0f) {
            if (pico >= umbral) revisar = N
            if (revisar == 0) return pico
            revisar--
        }
        // Las tres fases leen el mismo par de muestras. Acumularlas juntas conserva
        // el orden de las sumas de cada canal y evita recorrer el historial tres veces.
        val f1 = fases[0]
        val f2 = fases[1]
        val f3 = fases[2]
        var izq1 = 0f
        var der1 = 0f
        var izq2 = 0f
        var der2 = 0f
        var izq3 = 0f
        var der3 = 0f
        for (j in 0 until N) {
            val l = izq[cursor + j]
            val r = der[cursor + j]
            izq1 += l * f1[j]
            der1 += r * f1[j]
            izq2 += l * f2[j]
            der2 += r * f2[j]
            izq3 += l * f3[j]
            der3 += r * f3[j]
        }
        pico = max(pico, max(abs(izq1), abs(der1)))
        pico = max(pico, max(abs(izq2), abs(der2)))
        pico = max(pico, max(abs(izq3), abs(der3)))
        return pico
    }

    companion object {
        const val N = 32
        private val fases = Array(3) { fase ->
            val h = DoubleArray(N) { j ->
                val x = PI * (j - (N / 2 - 1) - (fase + 1) / 4.0)
                val w = x / (N / 2)
                sin(x) / x * (0.42 + 0.5 * cos(w) + 0.08 * cos(2 * w))
            }
            val suma = h.sum()
            FloatArray(N) { (h[it] / suma).toFloat() }
        }
        // Holgura para el redondeo de las 32 multiplicaciones y sumas en Float.
        private val margen = fases.maxOf { h -> h.sumOf { abs(it.toDouble()) } }.toFloat() * 1.001f
    }
}

/**
 * Anticipación de 1,5 ms más el soporte del interpolador. La media móvil de las
 * ganancias termina el ataque antes de emitir la primera muestra del pico.
 * Retiene el mínimo durante toda la ventana y recupera con una constante de 80 ms.
 */
internal class LimitadorPicoReal(fs: Int) {
    private val detector = DetectorPicoReal(TECHO)
    private val ataque = (fs * 0.0015).roundToInt().coerceAtLeast(1)
    val retardo = ataque + DetectorPicoReal.N
    private val izq = FloatArray(retardo)
    private val der = FloatArray(retardo)
    private val pasos = FloatArray(ataque) { 1f }
    private val soltar = (1.0 - exp(-1.0 / (fs * 0.080))).toFloat()
    private var suma = ataque.toDouble()
    private var paso = 0
    private var cursor = 0
    private var mantener = 0
    private var nivel = 1f
    private var espera = retardo
    var pendientes = 0
        private set
    var izquierda = 0f
        private set
    var derecha = 0f
        private set
    var ganancia = 1f
        private set

    /** Al terminar se inyectan ceros hasta devolver exactamente los cuadros retenidos. */
    fun procesar(i: Float, d: Float, fin: Boolean = false): Boolean {
        val pico = detector.agregar(i, d)
        val seguro = if (pico > TECHO) TECHO / pico else 1f
        if (seguro <= nivel) {
            nivel = seguro
            mantener = retardo
        } else if (mantener > 0) {
            mantener--
        } else {
            nivel = min(seguro, nivel + (1f - nivel) * soltar)
        }
        suma += nivel.toDouble() - pasos[paso]
        pasos[paso] = nivel
        paso = (paso + 1) % ataque
        ganancia = (suma / ataque).toFloat()
        izquierda = izq[cursor] * ganancia
        derecha = der[cursor] * ganancia
        izq[cursor] = i
        der[cursor] = d
        cursor = (cursor + 1) % retardo
        if (!fin) pendientes++
        if (espera > 0) {
            espera--
            return false
        }
        pendientes--
        return true
    }

    companion object {
        // Reserva 0,6 dB para diferencias entre filtros de reconstrucción y redondeo PCM16.
        private val TECHO = (32768.0 * 10.0.pow(-1.6 / 20)).toFloat()
    }
}
