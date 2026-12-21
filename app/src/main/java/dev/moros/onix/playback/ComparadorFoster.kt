package dev.moros.onix.playback

import kotlin.math.sqrt

/** La escucha del estudio es temporal y nunca forma parte de un perfil. */
internal enum class EscuchaEstudio {
    NORMAL, ORIGINAL, A_NIVELADA, B_NIVELADA;

    companion object {
        @Volatile var actual = NORMAL
    }
}

/**
 * Mide ambos caminos a la vez, sobre los mismos fotogramas y después del balance, con la ponderación K
 * (la del volumen parejo): unos graves de más no cuentan como "más fuerte" si el oído no lo percibe así.
 * La medida se acumula unos segundos y luego se fija: si siguiera a la música, la ganancia subiría y
 * bajaría con cada parte de la canción y la comparación "respiraría". Solo atenúa el más fuerte.
 * Al cambiar la curva se vuelve a medir.
 */
internal class ComparadorFoster(fs: Int) {
    private val bloque = (fs / 50).coerceAtLeast(1)
    private val kA = arrayOf(PonderacionK(fs), PonderacionK(fs))
    private val kB = arrayOf(PonderacionK(fs), PonderacionK(fs))
    private var n = 0
    private var sumaA = 0.0
    private var sumaB = 0.0
    private var cuadradoCrudo = 0.0
    private var energiaA = 0.0
    private var energiaB = 0.0
    private var medidos = 0
    private var gananciaA = 1f
    private var gananciaB = 1f
    private var inicio = true
    private var modo = EscuchaEstudio.NORMAL
    private var curva: Any? = null
    private var original = 0f
    private var procesado = 1f
    private var objetivoA = 0f
    private var objetivoB = 1f
    private var falta = 0

    var izquierda = 0f
        private set
    var derecha = 0f
        private set

    /** ¿Ya se fijó la ganancia de la comparación? */
    val fija: Boolean get() = medidos >= FIJAR

    fun configurar(escucha: EscuchaEstudio, previo: Float = 1f, ajuste: Any? = null): Boolean {
        if (inicio) {
            // Tras un salto no hay historial de nivel. En A se respeta desde el
            // primer fotograma el margen de B hasta disponer de la primera medida.
            inicio = false
            modo = escucha
            curva = ajuste
            gananciaA = previo.coerceIn(0f, 1f)
            ajustarMezcla()
            original = objetivoA
            procesado = objetivoB
            falta = 0
        }
        if (ajuste !== curva) {
            // Otra curva: otro nivel. Se conserva la ganancia de ahora hasta tener la nueva medida.
            curva = ajuste
            reiniciarMedida()
        }
        if (escucha != modo) {
            modo = escucha
            ajustarMezcla()
        }
        return modo != EscuchaEstudio.NORMAL || falta > 0
    }

    private fun reiniciarMedida() {
        energiaA = 0.0
        energiaB = 0.0
        medidos = 0
        sumaA = 0.0
        sumaB = 0.0
        cuadradoCrudo = 0.0
        n = 0
    }

    private fun ajustarMezcla() {
        objetivoA = when (modo) {
            EscuchaEstudio.ORIGINAL -> 1f
            EscuchaEstudio.A_NIVELADA -> gananciaA
            else -> 0f
        }
        objetivoB = when (modo) {
            EscuchaEstudio.NORMAL -> 1f
            EscuchaEstudio.B_NIVELADA -> gananciaB
            else -> 0f
        }
        falta = bloque
    }

    private fun medir() {
        // Bloques de 20 ms. El silencio no cuenta: solo mediría el ruido de fondo.
        if (cuadradoCrudo > 512.0 * bloque && medidos < FIJAR) {
            energiaA += sumaA
            energiaB += sumaB
            medidos++
            if (medidos >= EMPEZAR && energiaA > 0.0 && energiaB > 0.0) {
                gananciaA = if (energiaA > energiaB) sqrt(energiaB / energiaA).toFloat() else 1f
                gananciaB = if (energiaB > energiaA) sqrt(energiaA / energiaB).toFloat() else 1f
                if (falta == 0) ajustarMezcla()
            }
        }
        n = 0
        sumaA = 0.0
        sumaB = 0.0
        cuadradoCrudo = 0.0
    }

    fun procesar(li: Float, rd: Float, fi: Float, fd: Float) {
        if (falta > 0) {
            original += (objetivoA - original) / falta
            procesado += (objetivoB - procesado) / falta
            falta--
            if (falta == 0 && modo == EscuchaEstudio.NORMAL) {
                reiniciarMedida()
                gananciaA = 1f
                gananciaB = 1f
            }
        }
        if (modo == EscuchaEstudio.A_NIVELADA || modo == EscuchaEstudio.B_NIVELADA) {
            val a1 = kA[0].aplicar(li)
            val a2 = kA[1].aplicar(rd)
            val b1 = kB[0].aplicar(fi)
            val b2 = kB[1].aplicar(fd)
            sumaA += a1 * a1 + a2 * a2
            sumaB += b1 * b1 + b2 * b2
            cuadradoCrudo += li * li + rd * rd
            if (++n == bloque) medir()
        }
        izquierda = li * original + fi * procesado
        derecha = rd * original + fd * procesado
    }

    private companion object {
        // Medio segundo de música para la primera estimación; a los 6 s se fija.
        const val EMPEZAR = 25
        const val FIJAR = 300
    }
}
