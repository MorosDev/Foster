package dev.moros.onix.playback

import java.nio.ByteBuffer
import kotlin.math.*

/** Solo existe una captura mientras el estudio está abierto y el espectro está encendido. */
internal object EspectroFoster {
    @Volatile var captura: CapturaAudio? = null
}

internal const val N_FFT = 4096

/** El reloj se consulta en el hilo del analizador. Cada pista de Automix tiene el suyo. */
internal interface RelojEspectro {
    val volumen: Float
    /** Fotogramas reproducidos desde el último vaciado. Un valor negativo indica pausa. */
    fun posicion(): Long?
}

internal class CapturaAudio {
    // Un segundo a 192 kHz más la ventana. Solo se reserva mientras se ve el espectro.
    private val pistas = Array(2) { Historial() }

    fun recibir(origen: Any, salida: ByteBuffer, frecuencia: Int, canal: Int = 0,
                reloj: RelojEspectro? = null, hasta: Long = 0L) {
        pistas[canal].recibir(origen, salida, frecuencia, reloj, hasta)
    }

    fun copiar(canal: Int, destino: ShortArray) = pistas[canal].copiar(destino)
    fun volumen(canal: Int) = pistas[canal].nivel

    private class Historial {
        private val capacidad = 192000 + N_FFT
        private val pcm = ShortArray(2 * capacidad)
        private var fuente: Any? = null
        private var reloj: RelojEspectro? = null
        private var cuantos = 0
        private var fs = 0
        private var ultimo = 0L
        private var fin = 0L
        @Volatile private var version = 0L
        var nivel = 1f
            private set

        // Solo escribe el hilo de su reproductor. Una copia concurrente se descarta
        // en el lector, nunca se bloquea ni se pierde un bloque en el hilo de audio.
        fun recibir(origen: Any, salida: ByteBuffer, frecuencia: Int, reloj: RelojEspectro?, hasta: Long) {
            val total = salida.remaining() / 4
            if (total == 0) return
            version++
            if (fuente !== origen || fs != frecuencia) {
                fuente = origen
                fs = frecuencia
                cuantos = 0
                fin = 0L
            }
            this.reloj = reloj
            fin = if (hasta > 0) hasta else fin + total
            val n = min(capacidad, total)
            var cursor = 2 * ((fin - n) % capacidad).toInt()
            var pos = salida.position() + (total - n) * 4
            repeat(n) {
                pcm[cursor++] = salida.getShort(pos)
                pcm[cursor++] = salida.getShort(pos + 2)
                pos += 4
                if (cursor == pcm.size) cursor = 0
            }
            cuantos = min(capacidad, cuantos + n)
            ultimo = System.nanoTime()
            version++
        }

        fun copiar(destino: ShortArray): Int {
            val v = version
            if (v and 1L != 0L) return -1
            val frecuencia = fs
            val ahora = System.nanoTime()
            if (cuantos < N_FFT || ahora - ultimo > 1_200_000_000L) return 0
            val salida = reloj
            nivel = salida?.volumen ?: 1f
            if (nivel <= 0f) return 0
            val tocado = salida?.posicion()
            if (tocado != null && tocado < 0) return 0
            val hasta = fin
            // El cabezal y el PCM pueden dejar de coincidir con cambios de velocidad
            // o saltos de silencio. En ese caso se usa la ventana más reciente.
            val retraso = if (tocado == null) 0 else (hasta - tocado)
                .takeIf { it in 0L..frecuencia.toLong() }?.toInt() ?: 0
            if (retraso + N_FFT > cuantos) return 0
            val inicio = 2 * ((hasta - retraso - N_FFT) % capacidad).toInt()
            if (inicio < 0 || v != version) return -1
            val n = min(destino.size, pcm.size - inicio)
            pcm.copyInto(destino, 0, inicio, inicio + n)
            if (n < destino.size) pcm.copyInto(destino, n, 0, destino.size - n)
            return if (v == version) frecuencia else -1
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

    private val potenciaBanda = DoubleArray(previo.size)
    private val suma = DoubleArray(previo.size)

    fun leer(captura: CapturaAudio): FloatArray {
        suma.fill(0.0)
        var ocupada = false
        var mayor = 0f
        var tasa = 0
        for (canal in 0..1) {
            val fs = captura.copiar(canal, pcm)
            if (fs < 0) ocupada = true
            if (fs <= 0) continue
            val nivel = captura.volumen(canal)
            if (nivel > mayor) {
                mayor = nivel
                tasa = fs
            }
            analizar(fs, nivel)
        }
        if (tasa == 0 && ocupada) return previo.copyOf()
        frecuencia = tasa
        for (i in previo.indices) {
            val nivel = (1 + log10(max(suma[i], 1e-8)) / 8).toFloat().coerceIn(0f, 1f)
            previo[i] = max(nivel, previo[i] * 0.82f)
        }
        return previo.copyOf()
    }

    private fun analizar(fs: Int, nivel: Float) {
        // -1 distingue una banda sin bin de una medición real de silencio.
        potenciaBanda.fill(-1.0)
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
            val pos = (log10(hz / 20) * previo.size / 3).toInt().coerceIn(previo.indices)
            potenciaBanda[pos] = max(potenciaBanda[pos], potencia)
        }
        // Interpolar solo huecos de resolución, sin prolongar la curva sobre Nyquist.
        var anterior = -1
        for (i in potenciaBanda.indices) {
            val valor = potenciaBanda[i]
            if (valor < 0) continue
            val desde = if (anterior < 0) valor else potenciaBanda[anterior]
            for (j in anterior + 1 until i) {
                potenciaBanda[j] = desde + (valor - desde) * (j - anterior) / (i - anterior)
            }
            anterior = i
        }
        // Automix puede cruzar pistas con distintas frecuencias de muestreo.
        for (i in 0..anterior) suma[i] += potenciaBanda[i] * nivel * nivel
    }
}
