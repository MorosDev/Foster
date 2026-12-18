package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** Una sola curva por cruce. El sesgo positivo favorece la entrada y el negativo sostiene la salida.
 * La curva es creciente para todos los sesgos ensayados y conserva los extremos 0 y 1. */
internal data class PresenciaAutomix(
    val intenso: Boolean,
    val habitualMs: Long?,
    val estimadaMs: Long?,
    val sesgo: Float? = null,
    val motivo: String? = null,
) {
    fun repartir(x: Float): Float = if (sesgo == null) x else curvaIntensa(x, sesgo)
}

private fun curvaIntensa(x: Float, sesgo: Float): Float =
    (x + 4f * x * (1f - x) * (0.60f * (0.5f - x) + sesgo)).coerceIn(0f, 1f)

private val sesgos = floatArrayOf(0f, 0.04f, -0.04f, 0.08f, -0.08f, 0.12f, -0.12f)

// Aproximación del relevo de graves previsto. No incluye el procesamiento del dispositivo de salida.
private fun VentanaDj.potenciaMezclada(recorte: Float, volumen: Float): Double {
    val retenido = 1f - recorte
    return (potencia - potenciaGrave.coerceIn(0.0, potencia) * (1f - retenido * retenido)) * volumen * volumen
}

private class Candidato(val sesgo: Float?) {
    var compartidosMs = 0L
    var equilibrio = 0.0

    fun medir(x: Float, a: Double, b: Double, ms: Long, dj: MezclaDjAutomix) {
        val entrada = if (sesgo == null) x else curvaIntensa(x, sesgo)
        val nivel = dj.nivel(entrada)
        val salida = (1f - entrada) * nivel
        val llegada = entrada * nivel
        val pa = a * salida * salida
        val pb = b * llegada * llegada
        val menor = minOf(pa, pb)
        val mayor = maxOf(pa, pb)
        // Ambas por encima de -50 dBFS y separadas por un máximo de 8 dB de energía.
        if (menor >= 0.00001 && menor * 6.309573 >= mayor) {
            compartidosMs += ms
            equilibrio += ms * sqrt(menor / mayor)
        }
    }
}

/** Compara la 1315 con varios repartos sin repetir la decodificación ni cambiar el reloj musical.
 * Se evalúa una sola vez, con el recorte, tempo, centro y duración definitivos. */
internal fun RelevoMusicalAutomix.presencia(
    fundido: FundidoAutomix, inicio: Long, fin: Long, posicion: Long, velocidad: Double,
    volumenSalida: Float, volumenEntrada: Float, intenso: Boolean,
): PresenciaAutomix {
    val dj = fundido.dj
    val duracion = fin - inicio
    val sinLectura = PresenciaAutomix(intenso, null, null, motivo = "Análisis incompleto")
    if (dj == null || duracion !in 1L..24_000L) return sinLectura
    val habitual = Candidato(null)
    val opciones = if (intenso && !dj.separarVoces && !dj.relevoPercusivo && dj.tipo != TransicionDj.CONTRASTE)
        sesgos.map { Candidato(it) } else emptyList()
    var posicionB = posicion.toDouble()
    var vocesMs = 0L
    var conflicto = dj.separarVoces
    for (t in 0L until duracion step 250L) {
        val ms = minOf(250L, duracion - t)
        val centro = t + ms / 2
        val avance = ms * velocidadDeRelevo(velocidad, duracion - centro).toDouble()
        val a = salida.ventanaDj(inicio + centro) ?: return sinLectura
        val b = entrada.ventanaDj((posicionB + avance / 2).roundToLong()) ?: return sinLectura
        posicionB += avance
        val progreso = centro.toFloat() / duracion
        val x = fundido.gananciaEntrada(progreso)
        val relevo = dj.relevo(progreso, fundido.centro, duracion)
        val pa = a.potenciaMezclada(dj.recorte * relevo, volumenSalida)
        val pb = b.potenciaMezclada(dj.recorte * (1f - relevo), volumenEntrada)
        habitual.medir(x, pa, pb, ms, dj)
        vocesMs = if (a.mediosDestacados && b.mediosDestacados) vocesMs + ms else 0L
        if (vocesMs >= 750L) conflicto = true
        if (!conflicto) for (opcion in opciones) opcion.medir(x, pa, pb, ms, dj)
    }
    val base = habitual.compartidosMs
    fun conservar(motivo: String?) = PresenciaAutomix(intenso, base, base, motivo = motivo)
    if (!intenso) return conservar(null)
    if (dj.tipo == TransicionDj.CONTRASTE) return conservar("Cambio por contraste")
    if (conflicto) return conservar("Posibles voces simultáneas")
    if (dj.relevoPercusivo) return conservar("Prioridad al relevo rítmico")

    // Exigir al menos una ventana más y favorecer niveles parejos sin sesgos innecesarios.
    val mejor = opciones.filter { it.compartidosMs >= base + 250 && it.equilibrio >= habitual.equilibrio }
        .maxByOrNull { it.compartidosMs + it.equilibrio * 0.5 - abs(it.sesgo ?: 0f) * 500 }
        ?: return conservar("Sin mejora de presencia prevista")
    return PresenciaAutomix(true, base, mejor.compartidosMs, mejor.sesgo)
}
