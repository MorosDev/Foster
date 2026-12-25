package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Pasar de canción mezclando. No hay final que buscar: se sale de donde vayas, en el siguiente golpe que alcance, y la que sale se
 * adelgaza hasta irse. Dura poco a propósito, porque a la que suena ya no la quieres oír.
 */
internal object SaltoDj {
    /** Un golpe de una canción y cada cuánto cae otro, medidos cerca de donde se van a cruzar. */
    data class Pulso(val golpeMs: Double, val periodoMs: Double)

    /** Lo que la nueva se asoma antes del golpe y lo que la otra tarda en irse, cuando no hay compás que contar. */
    const val ANTES_MS = 1_600.0
    const val DESPUES_MS = 1_100.0

    /** Lo más que se le quita de intro a la nueva para caer donde ya cantan. Más que eso ya es empezarla a la mitad. */
    const val INTRO_MS = 8_000L

    /** Aire antes de que se acabe el archivo de la que sale. */
    private const val ORILLA_MS = 300L

    private fun tiempos(periodoMs: Double, minimoMs: Double) = listOf(2, 4, 8).firstOrNull { it * periodoMs >= minimoMs } ?: 8

    /**
     * [toqueMs] = por dónde iba la que sale cuando lo pediste; [desdeMs] = lo más pronto que la nueva alcanza a arrancar. [finMs] = donde
     * se acaba el archivo de la que sale. [suenaMs] y [puntoMs] = desde dónde se oye la nueva y dónde empiezan a cantar.
     *
     * De dónde arranca la nueva ([PlanDj.arranqueB]) no depende de [desdeMs]: así se puede ir cargando mientras se decide el golpe.
     * null = ya no cabe: que se cambie como siempre.
     */
    fun planear(
        toqueMs: Long, desdeMs: Long, finMs: Long, a: Pulso?, b: Pulso?, suenaMs: Long, puntoMs: Long?,
    ): PlanDj? {
        val octava = if (a == null || b == null) 1.0 else listOf(1.0, 0.5, 2.0).minBy { abs(b.periodoMs * it / a.periodoMs - 1) }
        val exacta = if (a == null || b == null) null else (b.periodoMs * octava / a.periodoMs).takeIf { abs(it - 1) <= AJUSTE_TEMPO }
        val velocidad = if (exacta == null || abs(exacta - 1) < 0.001) 1.0 else exacta
        val alCompas = a?.takeIf { exacta != null }
        val antes: Double
        val despues: Double
        if (alCompas != null) {
            antes = tiempos(alCompas.periodoMs, 1_300.0) * alCompas.periodoMs
            despues = tiempos(alCompas.periodoMs, 1_000.0) * alCompas.periodoMs
        } else {
            antes = ANTES_MS
            despues = DESPUES_MS
        }

        val antesB = antes * velocidad
        val periodoB = b?.periodoMs ?: 0.0
        // Que se alcance a asomar antes de su golpe: si el primero cae muy pegado al principio, se usa uno más adelante.
        val primero = maxOf(suenaMs + antesB - periodoB * 0.25, antesB)
        val meta = puntoMs?.takeIf { it - antesB <= suenaMs + INTRO_MS }?.let { maxOf(primero, it - periodoB * 0.4) } ?: primero
        val cambioB = if (b == null) meta else b.golpeMs + ceil((meta - b.golpeMs) / b.periodoMs - 1e-6) * b.periodoMs

        val cambio = if (a == null) desdeMs + antes else a.golpeMs + ceil((desdeMs + antes - a.golpeMs) / a.periodoMs) * a.periodoMs
        val fin = (cambio + despues).roundToLong()
        if (fin > finMs - ORILLA_MS) return null
        return PlanDj(
            pase = if (alCompas != null) PaseDj.MEZCLA else PaseDj.RELEVO,
            inicioMs = (cambio - antes).roundToLong(), cambioMs = cambio.roundToLong(), finMs = fin,
            posicionB = (cambioB - antesB).roundToLong(), cambioB = cambioB.roundToLong(),
            // Sin compás en común, lo que se mueve en la pantalla late con la que entra.
            periodoMs = alCompas?.periodoMs ?: b?.periodoMs ?: a?.periodoMs ?: 500.0, velocidadB = velocidad,
            motivo = when {
                alCompas != null -> "Al saltar, al compás" + if (abs(velocidad - 1) > 0.002) " · tempo ${"%+.1f".format((velocidad - 1) * 100)} %" else ""
                a == null || b == null -> "Al saltar · sin ritmo medido en una de las dos"
                else -> "Al saltar · los tempos no se llevan"
            },
            toqueMs = toqueMs,
        )
    }

    // ── Cómo se oye. [x] = 0 al empezar, 1 en el golpe; [y] = 0 en el golpe, 1 al soltar a la que sale. ──

    private fun suave(x: Double) = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    /** La que sale aguanta casi completa hasta el golpe, para que no quede un hueco, y de ahí se deshace. */
    fun volumenSale(x: Double, y: Double) = (1 - 0.16 * suave(x)) * cos(suave(y / 0.9) * PI / 2)

    /** La nueva se asoma por debajo y en el último cuarto de tiempo ([q] = tiempos que faltan, negativo antes) llega entera. */
    fun volumenEntra(x: Double, q: Double) = 0.72 * suave(x / 0.85) + 0.28 * suave((q + 0.25) / 0.25)

    /** El filtro que se come a la que sale, en Hz: casi nada al principio, solo brillo en el golpe y un hilito al final. */
    fun corte(x: Double, y: Double): Double =
        if (x <= 0) 0.0 else 20.0 * 35.0.pow(x.coerceAtMost(1.0).pow(1.3)) * 4.0.pow(suave(y))
}
