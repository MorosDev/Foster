package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Los colores de las letras que llenan la pantalla. Salen de la portada, pero no tal cual: se toma su tono y se le pone la luz que hace falta
 * para que el verso se lea. Los promedios de una foto casi siempre son cafés o grises.
 */
class ColoresDeLetra(
    /** Una pared de color detrás de la figura, con su letra: la que ya se cantó, la que falta, la que apenas se asoma y la sombra. */
    val pared: Color, val letra: Color, val falta: Color, val asoma: Color, val sombra: Color,
    /** Casi negro, teñido con la portada. */
    val noche: Color,
    /** Un fondo hondo con dos tintas: la línea que se canta y las demás. */
    val hondo: Color, val fuerte: Color, val apagado: Color,
)

/** Un color en luz (0..1), viveza y tono (radianes): así se cambia la luz sin que cambie de color. */
internal class Tinte(val luz: Float, val viveza: Float, val tono: Float) {
    fun con(luz: Float = this.luz, viveza: Float = this.viveza) = Tinte(luz, viveza, tono)

    /** El más vivo que la pantalla sí puede dar con esa luz. */
    fun color(): Color {
        var a = 0f
        var b = viveza
        if (cabe(b)) return armar(b)
        repeat(12) { val m = (a + b) / 2; if (cabe(m)) a = m else b = m }
        return armar(a)
    }

    private fun lineal(c: Float): FloatArray {
        val x = c * cos(tono)
        val y = c * sin(tono)
        val l = (luz + 0.3963377774f * x + 0.2158037573f * y).pow(3)
        val m = (luz - 0.1055613458f * x - 0.0638541728f * y).pow(3)
        val s = (luz - 0.0894841775f * x - 1.2914855480f * y).pow(3)
        return floatArrayOf(
            4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s,
            -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s,
            -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s,
        )
    }

    private fun cabe(c: Float) = lineal(c).all { it in -0.0005f..1.0005f }

    private fun armar(c: Float): Color {
        val v = lineal(c).map { x -> x.coerceIn(0f, 1f).let { if (it <= 0.0031308f) it * 12.92f else 1.055f * it.pow(1 / 2.4f) - 0.055f } }
        return Color(v[0].coerceIn(0f, 1f), v[1].coerceIn(0f, 1f), v[2].coerceIn(0f, 1f))
    }

    companion object {
        fun de(argb: Int): Tinte {
            fun lin(corre: Int) = (((argb shr corre) and 0xFF) / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
            val r = lin(16)
            val g = lin(8)
            val b = lin(0)
            val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
            val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
            val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
            val x = 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s
            val y = 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s
            return Tinte(0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s, hypot(x, y), atan2(y, x))
        }
    }
}

/** Qué tanto se distinguen dos colores (1 = nada, 21 = negro con blanco). */
fun contraste(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return max(x, y) / min(x, y)
}

/** Un color de la portada con cuánto ocupa (en partes de todo) y cuánto de eso está detrás de la figura. */
private class Mancha(val t: Tinte, val peso: Float, val detras: Float) {
    /** Qué tanto llama la atención: un letrero vivo cuenta aunque sea chico, y la piel casi nada (está en todas las portadas). */
    val fuerza = kotlin.math.sqrt(peso) * t.viveza * if (t.esPiel) 0.35f else 1f
}

private val Tinte.esPiel get() = tono in 0.45f..1.3f && viveza in 0.02f..0.13f && luz in 0.35f..0.92f

/** Con menos viveza que esto se ve gris. */
private const val GRIS = 0.035f

/**
 * [puntos] = la portada achicada (32 × 32 sobra) en ARGB; [figura] = cuánto tapa la persona en cada uno (0..1), si se sabe: la pared sale de lo
 * que hay detrás de ella.
 */
fun coloresDeLetra(puntos: IntArray, figura: FloatArray? = null): ColoresDeLetra {
    val manchas = manchas(puntos, figura)
    // La pared: lo que hay atrás, con ventaja para lo que tiene color.
    val atras = manchas.maxByOrNull { it.detras * (0.2f + 8f * min(it.t.viveza, 0.18f)) * (if (it.t.luz < 0.16f) 0.25f else 1f) * (if (it.t.esPiel) 0.4f * min(1f, it.peso / 0.3f) else 1f) }?.t ?: Tinte(0.5f, 0f, 0f)
    val vivo = manchas.filter { it.t.viveza >= GRIS && it.t.luz > 0.18f && it.peso > 0.015f }
    // Si atrás no hay color, el que traiga la figura. Una pared gris solo cuando la portada entera es gris.
    val deLaPared = if (atras.viveza >= GRIS) atras else vivo.filterNot { it.t.esPiel }.maxByOrNull { it.fuerza }?.t ?: atras
    val gris = deLaPared.viveza < GRIS
    // Honda con letra clara o clara con letra honda, como un cartel: a media luz, ninguna letra con color se lee.
    val clara = deLaPared.luz > 0.7f || gris
    val viva = (deLaPared.viveza * 1.3f).coerceIn(0.1f, 0.2f)
    // La letra: el otro color de la portada, si lo hay.
    val otro = vivo.filter { separados(it.t.tono, deLaPared.tono) > 0.6f }.maxByOrNull { it.fuerza }?.t ?: deLaPared
    val luminosa = Tinte(0.95f, 0.075f, otro.tono).color()
    val pared = when {
        gris -> deLaPared.con(0.84f, min(deLaPared.viveza, 0.012f))
        clara -> deLaPared.con(deLaPared.luz.coerceIn(0.8f, 0.88f), viva)
        // Con la misma luz, un verde brilla más que un azul: baja lo que haga falta.
        else -> generateSequence(deLaPared.luz.coerceIn(0.46f, 0.55f)) { it - 0.01f }.map { deLaPared.con(it, viva) }.first { contraste(luminosa, it.color()) >= 4.6f || it.luz < 0.3f }
    }
    val fondo = pared.color()
    val letra = if (!clara) luminosa else {
        val v = if (gris) 0.006f else 0.13f
        generateSequence(0.36f) { it - 0.02f }.map { Tinte(it, v, otro.tono).color() }.first { contraste(it, fondo) >= 6f || it.luminance() < 0.006f }
    }
    // Para lo hondo, el color que más se recuerda de la portada.
    val base = vivo.maxByOrNull { it.fuerza }?.t
    val segundo = vivo.filter { base != null && separados(it.t.tono, base.tono) > 0.6f }.maxByOrNull { it.fuerza }?.t ?: base
    val hondo = if (base == null) Tinte(0.2f, 0f, 0f) else Tinte(0.29f, base.viveza.coerceIn(0.05f, 0.11f), base.tono)
    val fuerte = if (segundo == null) Tinte(0.96f, 0f, 0f) else Tinte(0.91f, segundo.viveza.coerceIn(0.05f, 0.13f), segundo.tono)
    val apagado = Tinte(if (base == null) 0.46f else 0.5f, hondo.viveza, hondo.tono)
    return ColoresDeLetra(
        pared = fondo, letra = letra, falta = lerp(fondo, letra, 0.36f), asoma = pared.con(pared.luz - 0.035f).color(), sombra = pared.con(pared.luz - 0.15f).color(),
        noche = Tinte(0.15f, if (base == null) 0f else min(base.viveza, 0.022f), base?.tono ?: 0f).color(),
        hondo = hondo.color(), fuerte = fuerte.color(), apagado = apagado.color(),
    )
}

private fun separados(a: Float, b: Float): Float = abs(a - b).let { min(it, 2 * PI.toFloat() - it) }

/** Junta los colores parecidos: se parte de los más distintos entre sí y cada punto se va con el que más se le parece. */
private fun manchas(puntos: IntArray, figura: FloatArray?): List<Mancha> {
    if (puntos.isEmpty()) return emptyList()
    val n = kotlin.math.sqrt(puntos.size.toFloat()).toInt()
    val t = puntos.map(Tinte::de)
    val x = Array(t.size) { floatArrayOf(t[it].luz * 0.8f, t[it].viveza * cos(t[it].tono) * 2f, t[it].viveza * sin(t[it].tono) * 2f) }
    fun lejos(a: FloatArray, b: FloatArray) = (a[0] - b[0]).pow(2) + (a[1] - b[1]).pow(2) + (a[2] - b[2]).pow(2)
    val centros = ArrayList<FloatArray>().apply { add(x[x.size / 2].copyOf()) }
    while (centros.size < 7) centros += x.maxBy { p -> centros.minOf { lejos(p, it) } }.copyOf()
    val cual = IntArray(x.size)
    repeat(8) {
        for (i in x.indices) cual[i] = centros.indices.minBy { lejos(x[i], centros[it]) }
        for (k in centros.indices) {
            val suyos = x.indices.filter { cual[it] == k }
            if (suyos.isNotEmpty()) for (d in 0..2) centros[k][d] = suyos.sumOf { x[it][d].toDouble() }.toFloat() / suyos.size
        }
    }
    // Sin saber dónde está la figura, lo de la orilla es lo más probable que sea fondo.
    fun detras(i: Int): Float = if (figura != null) 1f - figura[i] else {
        val a = i % n
        val b = i / n
        if (min(min(a, n - 1 - a), min(b, n - 1 - b)) < n / 6) 1f else 0.35f
    }
    return centros.indices.mapNotNull { k ->
        val suyos = x.indices.filter { cual[it] == k }
        if (suyos.isEmpty()) return@mapNotNull null
        val c = centros[k]
        Mancha(
            Tinte(c[0] / 0.8f, hypot(c[1], c[2]) / 2f, atan2(c[2], c[1])),
            suyos.size / x.size.toFloat(), suyos.sumOf { detras(it).toDouble() }.toFloat() / x.size,
        )
    }
}
