package dev.moros.onix.ui

/**
 * Una "sesión" de uso de Foster. Solo controla detalles de la interfaz
 * (por ejemplo, abrir el reproductor grande con la primera canción);
 * nunca toca la música, la cola ni la canción.
 *
 * Se reinicia al cerrar la app (quitarla de recientes) o tras 30 minutos fuera.
 */
object Sesion {
    private const val PAUSA_MAXIMA_MS = 30 * 60 * 1000L

    var reproductorMostrado = false
    private var salida: Long? = null

    fun alSalir() {
        salida = System.currentTimeMillis()
    }

    fun alVolver() {
        val fuera = salida?.let { System.currentTimeMillis() - it }
        if (fuera != null && fuera > PAUSA_MAXIMA_MS) reiniciar()
        salida = null
    }

    fun reiniciar() {
        reproductorMostrado = false
    }
}
