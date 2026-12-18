package dev.moros.onix.playback

internal data class SalidaAutomix(val id: Int, val tipo: Int, val nombre: String)
internal data class PerfilAutomix(val remota: Boolean, val salida: SalidaAutomix) {
    val descripcion get() = (if (remota) "YouTube Music" else "Local") + " · " + salida.nombre
}

/** El reloj de Media3 estima el inicio de reproducción, no la latencia acústica del altavoz. */
internal class LatenciaAutomix {
    private val muestras = mutableMapOf<PerfilAutomix, List<Long>>()

    // Tres cruces consecutivos estables. Una variación grande suspende la corrección.
    fun anticipo(perfil: PerfilAutomix?): Long {
        val serie = muestras[perfil] ?: return 0L
        if (serie.size < 3 || serie.max() - serie.min() > 30L) return 0L
        return serie.sorted()[1].coerceAtMost(150L)
    }

    fun registrar(perfil: PerfilAutomix, demoraMs: Long): String {
        if (demoraMs !in 0L..350L) {
            muestras.remove(perfil)
            return "Demora fuera de rango · reiniciando mediciones"
        }
        val serie = muestras[perfil].orEmpty().takeLast(2) + demoraMs
        muestras[perfil] = serie
        return when {
            serie.size < 3 -> "Calibrando · ${serie.size} de 3 mediciones"
            serie.max() - serie.min() > 30L -> "Demoras variables · sin adelanto"
            else -> "Adelanto estimado para el próximo cruce · ${anticipo(perfil)} ms"
        }
    }
}

internal fun esperaParaEntradaAutomix(restanteMs: Long): Long = restanteMs.coerceIn(4L, 40L)

/** Si falta búfer se conserva toda la ventana original de preparación. */
internal fun puedeOrdenarEntrada(plan: Long, posicion: Long, anticipo: Long, lista: Boolean): Boolean =
    posicion >= plan || (lista && posicion >= plan - anticipo)
