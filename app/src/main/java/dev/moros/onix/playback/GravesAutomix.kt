package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.exp

/** Recorte de graves por canal antes del balance. El control llega del servicio y se
 * suaviza muestra a muestra. Nunca modifica el ecualizador del usuario. */
internal class GravesAutomix(frecuencia: Int) {
    private val paso = (1.0 - exp(-2.0 * PI * 165.0 / frecuencia)).toFloat()
    private val suavizado = (1.0 - exp(-1.0 / (0.012 * frecuencia))).toFloat()
    private val bajo = FloatArray(2)
    private var cantidad = 0f

    val activo get() = cantidad != 0f

    fun avanzar(objetivo: Float) {
        cantidad += suavizado * (objetivo - cantidad)
        if (objetivo == 0f && cantidad > 0f && cantidad < 0.0001f) limpiar()
    }

    fun procesar(muestra: Short, canal: Int): Short {
        if (cantidad == 0f) return muestra
        bajo[canal] += paso * (muestra - bajo[canal])
        return (muestra - cantidad * bajo[canal]).toInt().coerceIn(-32768, 32767).toShort()
    }

    fun limpiar() {
        cantidad = 0f
        bajo.fill(0f)
    }
}
