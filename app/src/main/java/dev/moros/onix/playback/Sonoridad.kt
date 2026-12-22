package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * Ponderación K de ITU-R BS.1770: estantería de agudos (+4 dB) y paso alto a 38 Hz. Aproxima cómo
 * percibe el oído el volumen; sin ella los graves fuertes parecerían más ruidosos de lo que suenan.
 * Los coeficientes se calculan para cualquier frecuencia de muestreo, no solo los tabulados de 48 kHz.
 */
internal class PonderacionK(fs: Int) {
    private val c = DoubleArray(7)
    private var s1 = 0.0
    private var s2 = 0.0
    private var t1 = 0.0
    private var t2 = 0.0

    init {
        // Forma bilineal con prewarping (la misma derivación que libebur128): a 48 kHz da los coeficientes
        // tabulados en la norma, y a 44.1 kHz la misma curva.
        var k = tan(PI * 1681.974450955533 / fs)
        val q = 0.7071752369554196
        val vh = 10.0.pow(3.999843853973347 / 20)
        val vb = vh.pow(0.4996667741545416)
        var a0 = 1 + k / q + k * k
        c[0] = (vh + vb * k / q + k * k) / a0
        c[1] = 2 * (k * k - vh) / a0
        c[2] = (vh - vb * k / q + k * k) / a0
        c[3] = 2 * (k * k - 1) / a0
        c[4] = (1 - k / q + k * k) / a0
        k = tan(PI * 38.13547087613982 / fs)
        val q2 = 0.5003270373253953
        a0 = 1 + k / q2 + k * k
        c[5] = 2 * (k * k - 1) / a0
        c[6] = (1 - k / q2 + k * k) / a0
    }

    fun aplicar(x: Float): Double {
        val y = c[0] * x + s1
        s1 = c[1] * x - c[3] * y + s2
        s2 = c[2] * x - c[4] * y
        // Paso alto: numerador 1, −2, 1.
        val z = y + t1
        t1 = -2 * y - c[5] * z + t2
        t2 = y - c[6] * z
        return z
    }

    fun limpiar() {
        s1 = 0.0; s2 = 0.0; t1 = 0.0; t2 = 0.0
    }
}

/**
 * Sonoridad integrada (BS.1770 / EBU R128) en LUFS: bloques de 400 ms que avanzan de 100 ms,
 * compuerta absoluta de −70 LUFS y relativa de −10 LU. Los bloques se guardan en un histograma de
 * 0.1 dB para que una canción larga no ocupe más memoria; el error de redondeo es despreciable.
 *
 * Se alimenta desde un solo hilo; [lufs] puede leerse desde otro.
 */
internal class MedidorSonoridad(val fs: Int) {
    private val izq = PonderacionK(fs)
    private val der = PonderacionK(fs)
    private val tramo = (fs / 10).coerceAtLeast(1)
    private val tramos = DoubleArray(4)
    private val ultimos = DoubleArray(30)
    @Volatile var corto = Double.NaN
        private set
    private var suma = 0.0
    private var enTramo = 0
    private var llenos = 0
    @Volatile private var version = 0L
    private val cuentas = IntArray(CAJAS)
    private val energias = DoubleArray(CAJAS)
    @Volatile var muestras = 0L
        private set

    val segundos: Double get() = muestras.toDouble() / fs

    /** Conserva el histograma integrado, sin unir dos fragmentos separados por una pausa de medición. */
    fun nuevoTramo() {
        izq.limpiar()
        der.limpiar()
        suma = 0.0
        enTramo = 0
        llenos = 0
        corto = Double.NaN
    }

    /** Una muestra estéreo en escala −1…1. Un archivo mono se mide como suena: igual en los dos canales. */
    fun agregar(l: Float, r: Float) {
        val a = izq.aplicar(l)
        val b = der.aplicar(r)
        suma += a * a + b * b
        muestras++
        if (++enTramo < tramo) return
        ultimos[llenos % 30] = suma
        if (llenos >= 29) {
            val promedio = ultimos.sum() / (30 * tramo)
            corto = if (promedio > 0.0) -0.691 + 10 * log10(promedio) else Double.NaN
        }
        tramos[llenos % 4] = suma
        llenos++
        suma = 0.0
        enTramo = 0
        if (llenos < 4) return
        val z = tramos.sum() / (4 * tramo)
        if (z <= 0.0) return
        val db = -0.691 + 10 * log10(z)
        if (db <= -70.0) return
        val caja = ((db + 70.0) * 10).roundToInt().coerceIn(0, CAJAS - 1)
        version++
        cuentas[caja]++
        energias[caja] += z
        version++
    }

    // El único escritor nunca espera al estudio. Un cambio cada 100 ms como máximo.
    fun lufs(): Double? {
        for (intento in 1..3) {
            val antes = version
            if (antes % 2L != 0L) continue
            val valor = integrada()
            if (antes == version) return valor
        }
        return null
    }

    private fun integrada(): Double? {
        var n = 0
        var e = 0.0
        for (i in 0 until CAJAS) { n += cuentas[i]; e += energias[i] }
        if (n == 0) return null
        val umbral = -0.691 + 10 * log10(e / n) - 10.0
        val desde = ((umbral + 70.0) * 10).roundToInt().coerceIn(0, CAJAS - 1)
        n = 0
        e = 0.0
        for (i in desde until CAJAS) { n += cuentas[i]; e += energias[i] }
        return if (n == 0) null else -0.691 + 10 * log10(e / n)
    }

    private companion object {
        // De −70 a +5 LUFS en pasos de 0.1 dB.
        const val CAJAS = 751
    }
}
