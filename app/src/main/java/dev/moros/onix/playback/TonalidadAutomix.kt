package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** La tónica se numera en semitonos desde Do. La rueda avanza por quintas. */
internal data class TonalidadAutomix(val tonica: Int, val menor: Boolean) {
    val numero = 1 + (7 * tonica + if (menor) 4 else 7) % 12
    val camelot get() = numero.toString() + if (menor) "A" else "B"
    val nombre get() = notas[tonica] + (if (menor) " menor" else " mayor") + " ($camelot)"

    private companion object {
        val notas = listOf("Do", "Do♯", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si")
    }
}

internal enum class AfinidadAutomix(val descripcion: String, val afin: Boolean = false) {
    MISMA("Misma tonalidad", true), RELATIVA("Mayor y menor relativas", true), VECINA("Tonalidades vecinas", true),
    NEUTRA("Afinidad intermedia"), DISTANTE("Tonalidades distantes"), INCIERTA("Sin dos tonalidades fiables")
}

internal data class ArmoniaAutomix(val salida: TonalidadAutomix?, val entrada: TonalidadAutomix?) {
    val afinidad = when {
        salida == null || entrada == null -> AfinidadAutomix.INCIERTA
        salida == entrada -> AfinidadAutomix.MISMA
        salida.numero == entrada.numero -> AfinidadAutomix.RELATIVA
        else -> {
            val d = abs(salida.numero - entrada.numero)
            when {
                minOf(d, 12 - d) == 1 && salida.menor == entrada.menor -> AfinidadAutomix.VECINA
                minOf(d, 12 - d) >= 3 -> AfinidadAutomix.DISTANTE
                else -> AfinidadAutomix.NEUTRA
            }
        }
    }
}

/** Guarda solo un promedio mono por grupo de muestras. La transformada se calcula después
 * de liberar el códec, en el hilo de análisis, y solo en el extremo que se va a escuchar. */
internal class DetectorTonalAutomix(private val desdeMs: Long, private val hastaMs: Long) {
    private var tasa = 0
    private var paso = 1
    private var indice = 0
    private var pendientes = 0
    private var suma = 0.0
    private var audio = FloatArray(0)
    private var valido = true

    fun iniciarBloque(inicioUs: Long, frecuencia: Int) {
        if (!valido || frecuencia !in 8_000..192_000 || hastaMs - desdeMs !in 1..32_000L ||
            (tasa != 0 && tasa != frecuencia)) {
            valido = false
            return
        }
        if (tasa == 0) {
            tasa = frecuencia
            paso = (tasa / 5_500.0).roundToInt()
            // Distinguir huecos de decodificación del silencio que sí se leyó.
            audio = FloatArray(((hastaMs - desdeMs) * tasa / (paso * 1000)).toInt()) { Float.NaN }
        }
        val muestra = ((inicioUs - desdeMs * 1000) * (tasa / 1_000_000.0)).roundToLong()
        if (abs(muestra - (indice.toLong() * paso + pendientes)) > 1) {
            indice = (muestra / paso).coerceIn(-audio.size.toLong(), audio.size.toLong()).toInt()
            pendientes = 0
            suma = 0.0
        }
    }

    fun agregar(mono: Double) {
        if (!valido) return
        suma += mono
        if (++pendientes == paso) {
            if (indice in audio.indices) audio[indice] = (suma / paso).toFloat()
            indice++
            pendientes = 0
            suma = 0.0
        }
    }

    var conApoyo = false
        private set

    fun estimar(bordeMs: Long, entrada: Boolean): TonalidadAutomix? {
        conApoyo = false
        if (!valido || tasa == 0 || bordeMs !in desdeMs..hastaMs) return null
        val hz = tasa.toDouble() / paso
        val borde = ((bordeMs - desdeMs) * hz / 1000).roundToInt()
        val limite = (12 * hz).roundToInt()
        val desde = if (entrada) borde else maxOf(0, borde - limite)
        val hasta = if (entrada) minOf(audio.size, borde + limite) else minOf(audio.size, borde)
        val local = medir(desde, hasta, hz) ?: return null
        local.fiable()?.let { return it }
        // Consultar la estrofa contigua solo para desempatar candidatos que ya se oyen
        // en el cruce. Nunca copiar una tonalidad sobre silencio o una modulación.
        val interior = if (entrada) medir(hasta, minOf(audio.size, hasta + limite), hz)
            else medir(maxOf(0, desde - limite), desde, hz)
        val apoyo = interior?.fiable() ?: return null
        if (!local.coherente(apoyo)) return null
        val notas = normalizar(local.perfil)
        val afin = correlacion(notas, apoyo)
        if (afin < 0.55 || afin < mejorCandidata(notas).valor - 0.07) return null
        val conjunto = DoubleArray(12) { local.perfil[it] / local.utiles + interior.perfil[it] / interior.utiles }
        if (mejorTonalidad(conjunto) != apoyo) return null
        conApoyo = true
        return apoyo
    }

    private class Fragmento(
        val perfil: DoubleArray, val utiles: Int, val segundos: Double, val mitades: List<DoubleArray>,
    ) {
        fun fiable() = if (segundos < 4) null else mejorTonalidad(perfil)?.takeIf { coherente(it) }

        fun coherente(clave: TonalidadAutomix): Boolean = mitades.none { mitad ->
            mitad.sum() >= utiles * 0.25 &&
                ArmoniaAutomix(clave, mejorTonalidad(mitad)).afinidad == AfinidadAutomix.DISTANTE
        }
    }

    private fun medir(desde: Int, hasta: Int, hz: Double): Fragmento? {
        val leidas = (desde until hasta).count { audio[it].isFinite() }
        if (leidas < 7.5 * hz || leidas < (hasta - desde) * 0.95) return null
        val espectro = EspectroTonal(hz)
        val perfil = DoubleArray(12)
        val primera = DoubleArray(12)
        val segunda = DoubleArray(12)
        var utiles = 0
        for (i in desde..(hasta - N) step (N / 2)) {
            val notas = espectro.croma(audio, i) ?: continue
            val mitad = if (i + N / 2 < (desde + hasta) / 2) primera else segunda
            for (j in notas.indices) {
                perfil[j] += notas[j]
                mitad[j] += notas[j]
            }
            utiles++
        }
        val segundos = utiles * (N / 2) / hz
        if (segundos < 2.5 || perfil.count { it > utiles * 0.055 } < 3) return null
        return Fragmento(perfil, utiles, segundos, listOf(primera, segunda))
    }
}

private const val N = 2048

/** Perfil de clases de altura. Combina los picos de distintas octavas de una ventana Hann. */
private class EspectroTonal(private val hz: Double) {
    private val re = DoubleArray(N)
    private val im = DoubleArray(N)
    private val potencia = DoubleArray(N / 2)
    private val notas = DoubleArray(12)

    fun croma(audio: FloatArray, desde: Int): DoubleArray? {
        var energia = 0.0
        for (i in 0 until N) {
            val muestra = audio[desde + i]
            val x = if (muestra.isFinite()) muestra * hann[i] else 0.0
            energia += x * x
            re[inverso[i]] = x
        }
        if (!energia.isFinite() || energia < N * 0.000001) return null
        im.fill(0.0)
        transformar()
        val inicio = (65 * N / hz).roundToInt()
        val fin = (1_250 * N / hz).roundToInt()
        var total = 0.0
        for (k in inicio - 1..fin + 1) {
            potencia[k] = re[k] * re[k] + im[k] * im[k]
            total += potencia[k]
        }
        if (total < energia * N * 0.04) return null
        notas.fill(0.0)
        var picos = 0.0
        for (k in inicio..fin) {
            val p = potencia[k]
            if (p < total * 0.012 || p <= potencia[k - 1] || p <= potencia[k + 1]) continue
            // Interpolación parabólica del logaritmo de potencia entre frecuencias discretas.
            val izq = ln((potencia[k - 1] / p).coerceAtLeast(1e-12))
            val der = ln((potencia[k + 1] / p).coerceAtLeast(1e-12))
            val frecuencia = (k + 0.5 * (izq - der) / (izq + der)) * hz / N
            val nota = 69.0 + 12.0 * log2(frecuencia / 440.0)
            if (!nota.isFinite()) continue
            val midi = nota.roundToInt()
            if (abs(nota - midi) > 0.42) continue
            notas[midi % 12] += sqrt(p)
            picos += p
        }
        if (picos < total * 0.26) return null
        val suma = notas.sum()
        for (i in notas.indices) notas[i] /= suma
        return notas
    }

    // FFT radix 2 iterativa, con las muestras ya ordenadas por inversión de bits.
    private fun transformar() {
        var mitad = 1
        while (mitad < N) {
            val salto = N / (2 * mitad)
            for (base in 0 until N step 2 * mitad) {
                for (j in 0 until mitad) {
                    val a = base + j
                    val b = a + mitad
                    val w = j * salto
                    val x = real[w] * re[b] - imag[w] * im[b]
                    val y = real[w] * im[b] + imag[w] * re[b]
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
            }
            mitad *= 2
        }
    }

    private companion object {
        val inverso = IntArray(N) { Integer.reverse(it) ushr (32 - Integer.numberOfTrailingZeros(N)) }
        val hann = DoubleArray(N) { 0.5 - 0.5 * cos(2.0 * PI * it / N) }
        val real = DoubleArray(N / 2) { cos(2.0 * PI * it / N) }
        val imag = DoubleArray(N / 2) { -sin(2.0 * PI * it / N) }
    }
}

// Perfiles mayor y menor de Krumhansl y Kessler, centrados y normalizados para correlación.
private val mayor = normalizar(doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88))
private val menor = normalizar(doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17))

private fun normalizar(valores: DoubleArray): DoubleArray {
    val media = valores.average()
    val norma = sqrt(valores.sumOf { (it - media) * (it - media) }).coerceAtLeast(1e-12)
    return DoubleArray(12) { (valores[it] - media) / norma }
}

private val claves = (0..11).map { TonalidadAutomix(it, false) } + (0..11).map { TonalidadAutomix(it, true) }

private fun correlacion(notas: DoubleArray, clave: TonalidadAutomix): Double {
    val modelo = if (clave.menor) menor else mayor
    var valor = 0.0
    for (i in 0..11) valor += modelo[i] * notas[(i + clave.tonica) % 12]
    return valor
}

private data class Candidata(val clave: TonalidadAutomix, val valor: Double, val margen: Double)

private fun mejorCandidata(notas: DoubleArray): Candidata {
    var clave = claves.first()
    var mejor = Double.NEGATIVE_INFINITY
    var siguiente = Double.NEGATIVE_INFINITY
    for (opcion in claves) {
        val valor = correlacion(notas, opcion)
        if (valor > mejor) {
            siguiente = mejor
            mejor = valor
            clave = opcion
        } else if (valor > siguiente) siguiente = valor
    }
    return Candidata(clave, mejor, mejor - siguiente)
}

private fun mejorTonalidad(perfil: DoubleArray): TonalidadAutomix? =
    mejorCandidata(normalizar(perfil)).takeIf { it.valor >= 0.68 && it.margen >= 0.09 }?.clave
