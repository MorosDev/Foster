package dev.moros.onix.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Los tres colores con que se pinta una escena a partir de una portada: el oscuro (sombras y noche), el color y la luz (sol, luna,
 * ventanas). Se toma el tono, no el color tal cual: uno sacado directo casi siempre sale lodoso y la escena se veía apagada.
 */
object PaletaDePortada {
    private const val TONOS = 24
    /** Un segundo tono solo cuenta si es otro color de verdad y se nota en la portada. */
    private const val SEPARADOS = 50f
    private const val SE_NOTA = 0.15f

    /** [puntos] = los de la portada ya achicada (32 × 32 sobra), en ARGB. */
    fun de(puntos: IntArray): List<Int> {
        val peso = FloatArray(TONOS)
        val viveza = FloatArray(TONOS)
        val brillo = FloatArray(TONOS)
        var gris = 0f
        for (c in puntos) {
            val (h, s, v) = hsv(c)
            // Lo muy oscuro o casi gris tiene un tono que nadie ve.
            val p = if (v < 0.12f) 0f else max(0f, s - 0.12f) * (0.3f + v)
            gris += v
            if (p <= 0f) continue
            val i = (h / 360f * TONOS).toInt().coerceIn(0, TONOS - 1)
            peso[i] += p
            viveza[i] += p * s
            brillo[i] += p * v
        }
        if (puntos.isEmpty() || peso.sum() < puntos.size * 0.02f) return enGris(if (puntos.isEmpty()) 0.4f else gris / puntos.size)
        // Con sus vecinos: un rojo repartido entre dos casillas no debe perder contra un azul que cayó completo en una.
        fun junto(i: Int) = peso[i] + 0.6f * (peso[(i + 1) % TONOS] + peso[(i + TONOS - 1) % TONOS])
        fun tono(i: Int) = (i + 0.5f) * 360f / TONOS
        val uno = (0 until TONOS).maxBy(::junto)
        val otro = (0 until TONOS).filter { distancia(tono(it), tono(uno)) >= SEPARADOS && peso[it] > 0f }.maxByOrNull(::junto)
            ?.takeIf { junto(it) >= junto(uno) * SE_NOTA }
        val h = tono(uno)
        val s = viveza[uno] / peso[uno]
        val v = brillo[uno] / peso[uno]
        val luz = if (otro != null) color(tono(otro), (viveza[otro] / peso[otro]).coerceIn(0.35f, 0.65f), 0.98f)
        else color(haciaElAmbar(h), 0.35f, 0.98f)
        return listOf(color(h, (s * 1.1f).coerceIn(0.45f, 0.8f), 0.17f), color(h, s.coerceIn(0.45f, 0.82f), v.coerceIn(0.5f, 0.78f)), luz)
    }

    private fun enGris(claro: Float) = listOf(0x141416, color(230f, 0.08f, (0.3f + claro * 0.3f).coerceIn(0.36f, 0.6f)), 0xF1EBDD)

    private fun distancia(a: Float, b: Float) = abs(a - b).let { min(it, 360f - it) }

    /** Una luz del mismo color se ve plana: se corre un poco hacia el ámbar, por el camino corto. */
    private fun haciaElAmbar(h: Float): Float {
        val falta = ((40f - h + 540f) % 360f) - 180f
        return (h + falta.coerceIn(-45f, 45f) + 360f) % 360f
    }

    internal fun hsv(c: Int): Triple<Float, Float, Float> {
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        val alto = max(r, max(g, b))
        val d = alto - min(r, min(g, b))
        val h = when {
            d == 0f -> 0f
            alto == r -> 60f * (((g - b) / d + 6f) % 6f)
            alto == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        return Triple(h, if (alto == 0f) 0f else d / alto, alto)
    }

    private fun color(h: Float, s: Float, v: Float): Int {
        fun canal(n: Float): Int {
            val k = (n + h / 60f) % 6f
            return ((v - v * s * max(0f, min(k, min(4f - k, 1f)))) * 255f + 0.5f).toInt()
        }
        return (canal(5f) shl 16) or (canal(3f) shl 8) or canal(1f)
    }
}
