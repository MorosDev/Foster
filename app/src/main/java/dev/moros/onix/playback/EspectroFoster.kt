package dev.moros.onix.playback

import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.*

/** Solo existe una captura mientras el estudio está abierto y el espectro está encendido. */
internal object EspectroFoster {
    @Volatile var captura: CapturaAudio? = null
}

internal const val N_FFT = 4096

internal class CapturaAudio {
    private val ocupado = AtomicBoolean()
    private val pcm = ShortArray(2 * N_FFT)
    private var fuente: Any? = null
    private var cursor = 0
    private var cuantos = 0
    private var fs = 0
    private var ultimo = 0L

    // El productor no se bloquea. Leer con índices absolutos conserva la posición para Media3.
    fun recibir(origen: Any, salida: ByteBuffer, frecuencia: Int) {
        if (!ocupado.compareAndSet(false, true)) return
        try {
            if (origen !== fuente || frecuencia != fs) {
                fuente = origen
                cursor = 0
                cuantos = 0
                fs = frecuencia
            }
            val n = min(N_FFT, salida.remaining() / 4)
            var pos = salida.position() + (salida.remaining() / 4 - n) * 4
            repeat(n) {
                pcm[cursor++] = salida.getShort(pos)
                pcm[cursor++] = salida.getShort(pos + 2)
                pos += 4
                if (cursor == pcm.size) cursor = 0
            }
            cuantos = min(N_FFT, cuantos + n)
            ultimo = System.nanoTime()
        } finally {
            ocupado.set(false)
        }
    }

    fun copiar(destino: ShortArray): Int {
        if (!ocupado.compareAndSet(false, true)) return -1
        try {
            if (cuantos < N_FFT || System.nanoTime() - ultimo > 450_000_000L) return 0
            pcm.copyInto(destino, 0, cursor)
            pcm.copyInto(destino, pcm.size - cursor, 0, cursor)
            return fs
        } finally {
            ocupado.set(false)
        }
    }
}

/** FFT estéreo en un hilo de cálculo. Los canales se combinan en potencia para conservar la contrafase. */
internal class AnalizadorFoster {
    private val pcm = ShortArray(2 * N_FFT)
    private val x = DoubleArray(N_FFT)
    private val y = DoubleArray(N_FFT)
    private val ventana = DoubleArray(N_FFT) { (0.5 - 0.5 * cos(2 * PI * it / N_FFT)) / 32768.0 }
    private val previo = FloatArray(72)
    var frecuencia = 0
        private set

    fun leer(captura: CapturaAudio): FloatArray {
        val fs = captura.copiar(pcm)
        if (fs < 0) return previo.copyOf()
        frecuencia = fs
        val niveles = FloatArray(previo.size)
        if (fs > 0) {
            for (i in 0 until N_FFT) {
                val j = Integer.reverse(i) ushr (32 - Integer.numberOfTrailingZeros(N_FFT))
                x[j] = pcm[2 * i] * ventana[i]
                y[j] = pcm[2 * i + 1] * ventana[i]
            }
            var n = 2
            while (n <= N_FFT) {
                val cr = cos(2 * PI / n)
                val ci = -sin(2 * PI / n)
                for (i in 0 until N_FFT step n) {
                    var u = 1.0
                    var v = 0.0
                    for (j in i until i + n / 2) {
                        val k = j + n / 2
                        val a = u * x[k] - v * y[k]
                        val b = u * y[k] + v * x[k]
                        x[k] = x[j] - a
                        y[k] = y[j] - b
                        x[j] += a
                        y[j] += b
                        val nuevo = u * cr - v * ci
                        v = v * cr + u * ci
                        u = nuevo
                    }
                }
                n *= 2
            }
            for (i in 1 until N_FFT / 2) {
                val hz = i.toDouble() * fs / N_FFT
                if (hz !in 20.0..20000.0) continue
                val k = N_FFT - i
                val potencia = (x[i] * x[i] + y[i] * y[i] + x[k] * x[k] + y[k] * y[k]) * 4 / (N_FFT * N_FFT)
                val pos = (log10(hz / 20) * niveles.size / 3).toInt().coerceIn(niveles.indices)
                niveles[pos] = max(niveles[pos], (1 + log10(max(potencia, 1e-8)) / 8).toFloat().coerceIn(0f, 1f))
            }
        }
        for (i in niveles.indices) niveles[i] = max(niveles[i], previo[i] * 0.82f)
        niveles.copyInto(previo)
        return niveles
    }
}
