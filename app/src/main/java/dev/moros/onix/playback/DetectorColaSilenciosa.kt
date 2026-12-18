package dev.moros.onix.playback

/** Solo adelanta el cruce si hay audio audible seguido de silencio hasta el final del archivo. */
internal class DetectorColaSilenciosa(private val duracionUs: Long) {
    private var ultimoPcmUs = 0L
    private var ultimoAudibleUs: Long? = null

    fun medir(hastaUs: Long, pico: Float, mediaCuadratica: Double) {
        ultimoPcmUs = maxOf(ultimoPcmUs, hastaUs)
        if (pico >= 0.01f || mediaCuadratica >= 0.000004) {
            ultimoAudibleUs = maxOf(ultimoAudibleUs ?: 0L, hastaUs)
        }
    }

    fun finAudibleMs(): Long? {
        val audible = ultimoAudibleUs ?: return null
        // Una lectura incompleta puede parecer silencio al final.
        if (kotlin.math.abs(ultimoPcmUs - duracionUs) > 700_000L || ultimoPcmUs - audible < 900_000L) return null
        // Deja un pequeño margen para cerrar el fundido tras la última ventana audible.
        return (audible + 150_000L) / 1_000L
    }
}
