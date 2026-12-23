package dev.moros.onix.playback

internal data class SalidaAutomix(val id: Int, val tipo: Int, val nombre: String)
internal data class PerfilAutomix(val remota: Boolean, val salida: SalidaAutomix) {
    val descripcion get() = (if (remota) "Internet" else "Local") + " · " + salida.nombre
}

/**
 * Cuánto tarda en oírse la nueva desde que se le da play, por fuente y por salida. Se aprende de cada mezcla. El reloj de
 * Media3 estima el inicio de reproducción, no la latencia acústica del altavoz; esa le toca igual a las dos canciones.
 */
internal class LatenciaAutomix {
    companion object {
        /** Lo normal en un celular (100 a 140 ms). Suponer cero dejaba la primera mezcla de cada salida con golpe doble. */
        const val TIPICA_MS = 115L
        private const val MAXIMA_MS = 250L
        private const val CUANTAS = 5
    }

    private val muestras = mutableMapOf<PerfilAutomix, List<Long>>()

    fun anticipo(perfil: PerfilAutomix?): Long {
        if (perfil == null) return 0L
        // Sin haber oído esa fuente, lo que más se le parece es la otra por la misma salida.
        val serie = muestras[perfil] ?: muestras[perfil.copy(remota = !perfil.remota)] ?: return TIPICA_MS
        // Con una o dos medidas, lo típico también vota: una rara no se cree sola.
        val votos = (if (serie.size < 3) serie + TIPICA_MS else serie).sorted()
        return ((votos[(votos.size - 1) / 2] + votos[votos.size / 2]) / 2).coerceAtMost(MAXIMA_MS)
    }

    fun registrar(perfil: PerfilAutomix, demoraMs: Long): String {
        // El celular se trabó justo ahí: no dice nada de la siguiente vez.
        if (demoraMs !in 0L..350L) return "Demora fuera de rango · no se toma en cuenta"
        muestras[perfil] = (muestras[perfil].orEmpty() + demoraMs).takeLast(CUANTAS)
        return "Tardó $demoraMs ms en oírse · adelanto para la próxima ${anticipo(perfil)} ms"
    }
}

internal fun esperaParaEntradaAutomix(restanteMs: Long): Long = restanteMs.coerceIn(4L, 40L)

/** Si falta búfer se conserva toda la ventana original de preparación. */
internal fun puedeOrdenarEntrada(plan: Long, posicion: Long, anticipo: Long, lista: Boolean): Boolean =
    posicion >= plan || (lista && posicion >= plan - anticipo)
