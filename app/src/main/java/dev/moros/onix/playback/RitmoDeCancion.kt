package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

/**
 * Dónde cae cada golpe de una canción, para lo que se mueve con ella. Solo se midieron sus dos orillas ([FichaDj]): si las dos
 * cuadran en una misma cuenta, vale para toda la canción; si no (una que acelera, una banda en vivo), cada una vale nada más
 * cerca de donde se midió, porque seguir contando desde ahí ya caería fuera del golpe.
 */
internal class RitmoDeCancion private constructor(private val tramos: List<Tramo>, private val sueltos: List<Tramo> = tramos) {
    /** [corridoGolpes] = cuánto se separan, de una orilla a la otra, el tempo que se midió y el que las hace cuadrar. */
    private class Tramo(val desdeMs: Double, val hastaMs: Double, val golpeMs: Double, val periodoMs: Double, val corridoGolpes: Double = 0.0)

    /** Qué tanto se siente el golpe en [ms]: 1 justo al caer y de ahí se apaga. null = en ese pedazo no se sabe. */
    fun golpe(ms: Double): Float? {
        val t = tramos.firstOrNull { ms >= it.desdeMs && ms <= it.hastaMs } ?: return null
        return empuje((ms - t.golpeMs) / t.periodoMs)
    }

    /**
     * El golpe de [desdeMs] a [hastaMs], para encimarle otra canción: aquí medio tiempo de error se oye como un tropiezo. Entre dos
     * orillas lejanas, un tempo apenas distinto ya no deja saber cuántos golpes hubo en medio: ahí mejor null.
     */
    fun pulso(desdeMs: Double, hastaMs: Double): SaltoDj.Pulso? {
        val t = tramos.firstOrNull { desdeMs >= it.desdeMs && hastaMs <= it.hastaMs && it.corridoGolpes <= MEDIO_SEGURO } ?: sueltos.firstOrNull { desdeMs >= it.desdeMs && hastaMs <= it.hastaMs }
        return t?.let { SaltoDj.Pulso(it.golpeMs, it.periodoMs) }
    }

    companion object {
        /** Qué parte de un golpe se puede haber corrido la cuenta de una orilla a la otra. */
        private const val MEDIO_SEGURO = 0.35

        /** Lo que se sigue contando a cada lado de donde se midió, sin otra orilla que lo confirme. */
        private const val CERCA_MS = 30_000.0

        /** Lo más que pueden diferir el tempo medido y el que hace cuadrar las dos orillas: más que eso y se perdió un golpe. */
        private const val TOLERANCIA = 0.002

        /** [van] = golpes que han pasado, con decimales. */
        fun empuje(van: Double): Float = Math.exp(-5.0 * (van - floor(van))).toFloat()

        fun de(ficha: FichaDj?): RitmoDeCancion? {
            val a = ficha?.entra?.anclada()
            val b = ficha?.sale?.anclada()
            val sueltos = listOfNotNull(a, b).map { (golpe, periodo) -> Tramo(golpe - CERCA_MS, golpe + CERCA_MS, golpe, periodo) }
            if (a != null && b != null) corrida(a, b)?.let { return RitmoDeCancion(listOf(it), sueltos) }
            return if (sueltos.isEmpty()) null else RitmoDeCancion(sueltos)
        }

        private fun LadoDj.anclada(): Pair<Double, Double>? {
            val p = tempo ?: return null
            return golpeMs?.let { it to p }
        }

        /** Una sola cuenta de orilla a orilla: el tempo exacto es el que pone un número entero de golpes entre las dos. */
        private fun corrida(a: Pair<Double, Double>, b: Pair<Double, Double>): Tramo? {
            val entre = b.first - a.first
            val golpes = round(entre / ((a.second + b.second) / 2))
            if (golpes < 1) return null
            val periodo = entre / golpes
            if (abs(periodo / a.second - 1) > TOLERANCIA || abs(periodo / b.second - 1) > TOLERANCIA) return null
            return Tramo(0.0, Double.MAX_VALUE, a.first, periodo, golpes * maxOf(abs(periodo / a.second - 1), abs(periodo / b.second - 1)))
        }
    }
}
