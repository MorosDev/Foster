package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.math.roundToLong

internal data class FraseAutomix(val inicioMs: Long, val compases: Int, val limiteMs: Long)

/** Hipótesis de 4/4. Un pulso uniforme por sí solo no permite deducir el comienzo del compás. */
private fun List<AcentoAutomix>.pesoEn(ms: Double, margen: Double = 55.0): Double =
    asSequence().filter { abs(it.ms - ms) <= margen }.maxOfOrNull { it.fuerza.toDouble() } ?: 0.0

// Busca un primer tiempo marcado que vuelva a destacar en los siguientes compases.
internal fun inicioDeCompas(
    lectura: LecturaPulso, posicionMs: Long, esperaMaxMs: Long = 2_000L, velocidadEntrada: Double = 1.0,
): Long? {
    val pulso = lectura.pulso ?: return null
    val periodo = pulso.periodoMs
    val primero = pulso.primerPulsoDesde(posicionMs)
    val pesos = (0..15).map { lectura.acentos.pesoEn(primero + it * periodo) }
    val completos = (pesos.size / 4 downTo 2).firstOrNull {
        primero + (it * 4 - 1) * periodo <= pulso.ultimoGolpeMs + 40
    } ?: return null
    val fases = (0..3).map { fase ->
        val golpes = List(completos) { pesos[it * 4 + fase] }
        // Evita que un solo ataque enorme determine el compás.
        golpes.sorted()[(completos - 1) / 2]
    }
    val fase = fases.indices.maxBy { fases[it] }
    val segunda = fases.sortedDescending()[1]
    if (fases[fase] < 0.8 || fases[fase] < segunda * 1.12 || pesos[fase] < fases[fase] * 0.85) return null
    val desfase = ((primero + fase * periodo - posicionMs) / velocidadEntrada).roundToLong()
    return desfase.takeIf { it in 0L..esperaMaxMs }
}

/**
 * Dos acentos de sección deben sobresalir frente a los compases intermedios.
 * Para tolerar el redondeo del BPM, refinamos el periodo entre ambos extremos.
 */
private fun coincideFrase(acentos: List<AcentoAutomix>, limite: Long, periodo: Double, compases: Int): Boolean {
    val pasos = compases * 4
    val anterior = limite - pasos * periodo
    val margen = minOf(periodo * 0.35, 45.0 + pasos * 2.5)
    val marca = acentos.asSequence().filter { abs(it.ms - anterior) <= margen }.maxByOrNull { it.fuerza } ?: return false
    val umbral = minOf(marca.fuerza.toDouble(), acentos.pesoEn(limite.toDouble()))
    if (umbral < 0.8) return false
    val paso = (limite - marca.ms).toDouble() / pasos
    val golpes = (1 until pasos).map { acentos.pesoEn(marca.ms + it * paso, 70.0) }
    if (golpes.count { it > 0 } < golpes.size * 0.7) return false
    val compasesInternos = (1 until compases).map { golpes[it * 4 - 1] }
    if (compasesInternos.count { it > 0 } < compasesInternos.size * 0.65) return false
    val tipico = golpes.sorted()[golpes.size / 2]
    return umbral >= 1.25 * tipico && umbral >= 1.15 * compasesInternos.average() &&
        compasesInternos.max() < umbral * 0.97
}

internal fun entradaPorFrase(
    finMs: Long, inicioPulsoMs: Long, salida: PulsoAutomix, desfaseMs: Long, acentos: List<AcentoAutomix>,
    maxCruceMs: Long = 8_000L,
): FraseAutomix? {
    // Solo anticipar respecto al pulso. Así la reserva aún tiene su oportunidad original si falta audio.
    val desde = maxOf(finMs - maxCruceMs, inicioPulsoMs - 4_000L)
    val hasta = minOf(finMs - 2_500L, inicioPulsoMs)
    val ultimo = kotlin.math.floor((hasta + desfaseMs + 0.5 - salida.referenciaMs) / salida.periodoMs).toLong()
    val primero = kotlin.math.ceil((desde + desfaseMs - 0.5 - salida.referenciaMs) / salida.periodoMs).toLong()
    for (i in ultimo downTo primero) {
        val limite = (salida.referenciaMs + i * salida.periodoMs).roundToLong()
        val inicio = limite - desfaseMs
        if (inicio < desde) break
        if (inicio > hasta || limite !in salida.primerGolpeMs..salida.ultimoGolpeMs ||
            finMs - limite < 1_000L || acentos.pesoEn(limite.toDouble()) < 0.8) continue
        for (compases in listOf(4, 8, 16)) {
            if (coincideFrase(acentos, limite, salida.periodoMs, compases))
                return FraseAutomix(inicio, compases, limite)
        }
    }
    return null
}
