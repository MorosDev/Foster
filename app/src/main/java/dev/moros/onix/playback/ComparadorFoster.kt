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
 * Mide ambos caminos a la vez, sobre los mismos fotogramas y después del balance.
 * La relación de sus valores RMS solo atenúa el más fuerte. No estima LUFS.
 */
internal class ComparadorFoster(fs: Int) {
    private val bloque = (fs / 50).coerceAtLeast(1)
    private var n = 0
    private var sumaA = 0.0
    private var sumaB = 0.0
    private var energiaA = 0.0
    private var energiaB = 0.0
    private var gananciaA = 1f
    private var gananciaB = 1f
    private var inicio = true
    private var modo = EscuchaEstudio.NORMAL
    private var original = 0f
    private var procesado = 1f
    private var objetivoA = 0f
    private var objetivoB = 1f
    private var falta = 0

    var izquierda = 0f
        private set
    var derecha = 0f
        private set

    fun configurar(escucha: EscuchaEstudio, previo: Float = 1f): Boolean {
        if (inicio) {
            // Tras un salto no hay historial de nivel. En A se respeta desde el
            // primer fotograma el margen de B hasta disponer de la primera medida.
            inicio = false
            modo = escucha
            gananciaA = previo.coerceIn(0f, 1f)
            ajustarMezcla()
            original = objetivoA
            procesado = objetivoB
            falta = 0
        }
        if (escucha != modo) {
            modo = escucha
            ajustarMezcla()
        }
        return modo != EscuchaEstudio.NORMAL || falta > 0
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
        // Ventana de unos 600 ms. Ignorar el silencio para no seguir el ruido de fondo.
        if (sumaA > 512.0 * bloque) {
            energiaA = 0.967 * energiaA + sumaA
            energiaB = 0.967 * energiaB + sumaB
            gananciaA = if (energiaA > energiaB) sqrt(energiaB / energiaA).toFloat() else 1f
            gananciaB = if (energiaB > energiaA) sqrt(energiaA / energiaB).toFloat() else 1f
            if (falta == 0) ajustarMezcla()
        }
        n = 0
        sumaA = 0.0
        sumaB = 0.0
    }

    fun procesar(li: Float, rd: Float, fi: Float, fd: Float) {
        if (falta > 0) {
            original += (objetivoA - original) / falta
            procesado += (objetivoB - procesado) / falta
            falta--
            if (falta == 0 && modo == EscuchaEstudio.NORMAL) {
                energiaA = 0.0
                energiaB = 0.0
                sumaA = 0.0
                sumaB = 0.0
                n = 0
                gananciaA = 1f
                gananciaB = 1f
            }
        }
        if (modo == EscuchaEstudio.A_NIVELADA || modo == EscuchaEstudio.B_NIVELADA) {
            sumaA += li * li + rd * rd
            sumaB += fi * fi + fd * fd
            if (++n == bloque) medir()
        }
        izquierda = li * original + fi * procesado
        derecha = rd * original + fd * procesado
    }
}
