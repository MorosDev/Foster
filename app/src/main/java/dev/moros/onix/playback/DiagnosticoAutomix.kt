package dev.moros.onix.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class ParejaAutomix(val saliente: String, val entrante: String)

internal data class InformeAutomix(
    val pareja: ParejaAutomix,
    val titulos: String,
    val alineacionActiva: Boolean,
    val resultado: String,
    val lecturaFinal: String? = null,
    val lecturaEntrada: String? = null,
    val djActivo: Boolean = false,
    val mezclaDj: String? = null,
    val presencia: PresenciaAutomix? = null,
    val presenciaAnteriorMs: Long? = null,
    val intercambioMs: Long = 0L,
    val armonia: ArmoniaAutomix? = null,
    val decisionArmonica: String? = null,
    val detalleRelevo: String? = null,
    val anticipacion: String? = null,
    val velocidadEntrada: Double = 1.0,
    val frasesActivas: Boolean = false,
    val motivoFrase: String? = null,
    val motivoRitmo: String? = null,
    val detectorSalida: String? = null,
    val detectorEntrada: String? = null,
    val compatibilidad: String? = null,
    val bpmSalida: Int? = null,
    val bpmEntrada: Int? = null,
    val planMs: Long? = null,
    val ordenMs: Long? = null,
    val audioMs: Long? = null,
    val compensar: Boolean = true,
    val perfil: PerfilAutomix? = null,
    val anticipoMs: Long = 0L,
    val calibracion: String? = null,
    val posicionEntradaMs: Long = 0,
    val silencioFinalMs: Long = 0,
    val solapamientoMs: Long? = null,
    val duracionPrevistaMs: Long? = null,
    val motivoDuracion: String? = null,
    val fuentes: String? = null,
    val bloqueoFuente: String? = null,
    /** Cuánto se corrió la nueva respecto al compás, según las posiciones de los dos reproductores. */
    /** Qué tan corridas entraron, y cómo quedaron después de corregirlas. */
    val desfaseMs: Int? = null,
    val desfaseFinalMs: Int? = null,
    /** Lo más que tardó la app en volver a revisar la mezcla. Si pasa de medio segundo, Android la estaba frenando. */
    val huecoMs: Long = 0L,
)

/** Última escucha de cada variante y pareja. Vive en memoria durante la prueba. */
/** Las últimas mezclas en pocas líneas: qué pareja, qué se hizo, por qué se escogió eso y cómo acabó. */
internal fun resumenDeMezclas(informes: List<InformeAutomix>, cuantas: Int = 8): String =
    informes.take(cuantas).joinToString("\n") { i ->
        listOfNotNull(i.titulos, i.mezclaDj ?: i.bloqueoFuente ?: i.motivoRitmo, i.desfaseMs?.let { "desfase $it ms, quedó en ${i.desfaseFinalMs}" }, i.resultado)
            .joinToString(" · ").replace("\n", " · ")
    }

internal class HistorialAutomix {
    private val _informes = MutableStateFlow<List<InformeAutomix>>(emptyList())
    val informes = _informes.asStateFlow()

    fun registrar(informe: InformeAutomix) {
        val anteriores = _informes.value.filterNot {
            it.pareja == informe.pareja && it.djActivo == informe.djActivo && it.presencia?.intenso == informe.presencia?.intenso &&
                (it.armonia != null) == (informe.armonia != null) && it.alineacionActiva == informe.alineacionActiva &&
                it.frasesActivas == informe.frasesActivas && it.compensar == informe.compensar && it.perfil == informe.perfil
        }
        _informes.value = listOf(informe) + anteriores.take(11)
    }
}

/** Convierte la hora del primer avance de AudioTrack a la posición de la saliente a velocidad 1. */
internal fun inicioDeAudioAutomix(ordenMs: Long, horaOrdenMs: Long, horaAudioMs: Long, avanceMs: Long): Long? {
    val demora = horaAudioMs - horaOrdenMs
    return if (demora in 0L..avanceMs) ordenMs + demora else null
}
