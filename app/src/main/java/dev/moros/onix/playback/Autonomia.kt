package dev.moros.onix.playback

import androidx.media3.common.Player
import java.util.concurrent.atomic.AtomicLong

/** Un cambio de cola en pausa o al terminar no debe arrancar descargas ni análisis de archivos. */
internal fun permiteAnticipo(reproducir: Boolean, estado: Int) =
    reproducir && (estado == Player.STATE_READY || estado == Player.STATE_BUFFERING)

/** En pausa solo se permite terminar la transferencia que ya empezó. */
internal fun conservarReservaEnPausa(estado: Int, enCurso: Boolean) =
    enCurso && (estado == Player.STATE_READY || estado == Player.STATE_BUFFERING)

internal fun Player.puedeAnticipar() = permiteAnticipo(playWhenReady, playbackState)

/** Lejos de una transición basta revisar dos veces por segundo. Al acercarse se usa el reloj fino. */
internal fun esperaLejana(margenMs: Long, normalMs: Long): Long =
    (margenMs - 1_000L).coerceIn(normalMs, 500L)

/** En reposo, el servicio espera un evento de reproducción o un cambio de ajustes. */
internal fun requiereRevision(sonando: Boolean, automix: Boolean, fundidoMs: Long, factor: Float) =
    sonando && (automix || fundidoMs > 0 || factor != 1f)

/** Diagnóstico local de Lab. Una muestra por cada 32 bloques, sin registrar canciones ni despertar al equipo. */
internal class ActividadAudio {
    val revisiones = AtomicLong()
    val enlaces = AtomicLong()
    val reservas = AtomicLong()
    private val conPico = Tiempo()
    private val sinPico = Tiempo()

    private class Tiempo {
        val audioUs = AtomicLong()
        val cpuNs = AtomicLong()
        fun texto(): String {
            val us = audioUs.get()
            if (us < 100_000L) return "Faltan muestras"
            return "%.1f ms de CPU por segundo de audio".format(cpuNs.get().toDouble() / us)
        }
    }

    fun medir(protegido: Boolean, cuadros: Int, frecuencia: Int, cpuNs: Long) {
        if (cpuNs < 0 || frecuencia <= 0 || cuadros <= 0) return
        val cuenta = if (protegido) conPico else sinPico
        cuenta.cpuNs.addAndGet(cpuNs)
        cuenta.audioUs.addAndGet(cuadros * 1_000_000L / frecuencia)
    }

    fun texto() = listOf(
        "Con True Peak · ${conPico.texto()}",
        "Sin True Peak · ${sinPico.texto()}",
        "Revisiones de mezcla · ${revisiones.get()}",
        "Enlaces anticipados · ${enlaces.get()}",
        "Intentos de reserva · ${reservas.get()}",
        "Muestreo del procesador de audio. Excluye red, decodificación e interfaz.",
    ).joinToString("\n")

    companion object {
        @Volatile var actual: ActividadAudio? = null
    }
}
