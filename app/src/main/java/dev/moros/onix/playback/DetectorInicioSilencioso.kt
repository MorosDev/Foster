package dev.moros.onix.playback

/** Busca el primer sonido de una lectura continua desde el comienzo de la canción. */
internal class DetectorInicioSilencioso {
    private var medidoHastaUs = 0L
    private var primerSonidoUs: Long? = null
    private var incompleto = false

    fun medir(desdeUs: Long, hastaUs: Long, pico: Float, mediaCuadratica: Double) {
        if (incompleto || primerSonidoUs != null) return
        if (desdeUs - medidoHastaUs > 150_000L || !pico.isFinite() || !mediaCuadratica.isFinite()) {
            incompleto = true
            return
        }
        medidoHastaUs = maxOf(medidoHastaUs, hastaUs)
        // Un umbral bajo conserva intros suaves y fundidos de entrada.
        if (pico >= 0.0032f || mediaCuadratica >= 0.000001) primerSonidoUs = desdeUs.coerceAtLeast(0L)
    }

    fun posicionEntradaMs(): Long {
        val sonido = primerSonidoUs ?: return 0L
        return if (sonido >= 900_000L) (sonido - 150_000L) / 1_000L else 0L
    }
}
