package dev.moros.onix.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.pow
import kotlin.math.sqrt

/** El vino de Foster: es lo que pinta cuando la portada no tiene color, o mientras llega. */
val VINO_DE_FOSTER = Color(0xFFA81C44)

/**
 * El Inicio del Tocadiscos pintado con un solo tono: el de la portada del disco de enfrente. Cada papel trae su propia luz y qué tanto color lleva, así que una
 * portada blanca, una negra y una roja dejan la misma pantalla con otro tono, y nunca queda negra.
 */
@Immutable
data class TintasDeInicio(
    /** Detrás del disco. */
    val cabeza: Color,
    /** La hoja donde va todo lo demás: su orilla de arriba y hasta abajo. */
    val hoja: Color,
    val hojaAbajo: Color,
    val tarjeta: Color,
    /** Un botón o lo que va encima de una tarjeta. */
    val boton: Color,
    /** Las barras de una gráfica. */
    val barra: Color,
    /** Lo que más resalta. Encima va [SOBRE_FUERTE]. */
    val fuerte: Color,
)

val SOBRE_FUERTE = Color(0xFFF5F5F5)

/** Luz y color de cada papel, en Oklab: ahí la misma luz se ve igual en un azul que en un amarillo. */
private class Papel(val luz: Float, val color: Float)

private class Papeles(val cabeza: Papel, val hoja: Papel, val abajo: Papel, val tarjeta: Papel, val boton: Papel, val barra: Papel, val fuerte: Papel)

private val DE_NOCHE = Papeles(
    cabeza = Papel(0.240f, 0.074f), hoja = Papel(0.194f, 0.040f), abajo = Papel(0.166f, 0.026f), tarjeta = Papel(0.236f, 0.042f),
    boton = Papel(0.300f, 0.054f), barra = Papel(0.400f, 0.126f), fuerte = Papel(0.490f, 0.176f),
)
private val DE_DIA = Papeles(
    cabeza = Papel(0.865f, 0.050f), hoja = Papel(0.945f, 0.014f), abajo = Papel(0.955f, 0.010f), tarjeta = Papel(0.895f, 0.026f),
    boton = Papel(0.840f, 0.040f), barra = Papel(0.680f, 0.120f), fuerte = Papel(0.480f, 0.170f),
)

fun tintasDeInicio(portada: Color?, oscuro: Boolean): TintasDeInicio {
    val (a, b) = haciaDonde(portada)
    val p = if (oscuro) DE_NOCHE else DE_DIA
    fun de(q: Papel) = tono(q.luz, q.color * a, q.color * b)
    return TintasDeInicio(de(p.cabeza), de(p.hoja), de(p.abajo), de(p.tarjeta), de(p.boton), de(p.barra), de(p.fuerte))
}

fun lerp(a: TintasDeInicio, b: TintasDeInicio, k: Float): TintasDeInicio = when {
    k <= 0f || a == b -> a
    k >= 1f -> b
    else -> TintasDeInicio(
        lerp(a.cabeza, b.cabeza, k), lerp(a.hoja, b.hoja, k), lerp(a.hojaAbajo, b.hojaAbajo, k), lerp(a.tarjeta, b.tarjeta, k),
        lerp(a.boton, b.boton, k), lerp(a.barra, b.barra, k), lerp(a.fuerte, b.fuerte, k),
    )
}

/**
 * El tono de una portada como una dirección (0 a 1 de largo). Sin color, el vino de Foster: en blanco y negro la pantalla quedaba gris. Es uno o el otro y no una mezcla,
 * porque el vino con un verde pálido también da gris.
 */
private fun haciaDonde(c: Color?): Pair<Float, Float> {
    val de = c?.sinLuz()?.takeIf { (a, b) -> sqrt(a * a + b * b) >= APENAS_COLOR } ?: VINO_DE_FOSTER.sinLuz()
    val color = sqrt(de.first * de.first + de.second * de.second)
    val cuanto = (color / BASTANTE_COLOR).coerceIn(0.6f, 1f) / color
    return de.first * cuanto to de.second * cuanto
}

private const val APENAS_COLOR = 0.03f
private const val BASTANTE_COLOR = 0.07f

/** Lo que tiene de color en Oklab: hacia el rojo y hacia el amarillo. */
private fun Color.sinLuz(): Pair<Float, Float> {
    val r = aLuzRecta(red); val g = aLuzRecta(green); val b = aLuzRecta(blue)
    val l = (0.41222146f * r + 0.53633255f * g + 0.05144599f * b).pow(1 / 3f)
    val m = (0.2119035f * r + 0.6806995f * g + 0.10739696f * b).pow(1 / 3f)
    val s = (0.08830246f * r + 0.28171885f * g + 0.6299787f * b).pow(1 / 3f)
    return 1.9779985f * l - 2.4285922f * m + 0.4505937f * s to 0.02590404f * l + 0.7827718f * m - 0.80867577f * s
}

/** De Oklab a la pantalla. Si ese color no existe en la pantalla se le baja lo pintado, no la luz: recortarlo por canal le cambia el tono. */
private fun tono(luz: Float, a0: Float, b0: Float): Color {
    var a = a0
    var b = b0
    repeat(40) {
        val l = (luz + 0.39633778f * a + 0.21580376f * b).pow(3)
        val m = (luz - 0.105561346f * a - 0.06385417f * b).pow(3)
        val s = (luz - 0.08948418f * a - 1.2914855f * b).pow(3)
        val r = 4.0767417f * l - 3.3077116f * m + 0.23096993f * s
        val g = -1.268438f * l + 2.6097574f * m - 0.34131938f * s
        val z = -0.0041960863f * l - 0.7034186f * m + 1.7076147f * s
        if (minOf(r, g, z) >= -0.0005f && maxOf(r, g, z) <= 1.0005f) return Color(aPantalla(r), aPantalla(g), aPantalla(z))
        a *= 0.92f; b *= 0.92f
    }
    return Color(luz, luz, luz)
}

private fun aLuzRecta(v: Float) = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
private fun aPantalla(v: Float): Float = v.coerceIn(0f, 1f).let { if (it <= 0.0031308f) it * 12.92f else 1.055f * it.pow(1 / 2.4f) - 0.055f }

/** Lo que no sale de una portada: la luz de cada hora en el mix de ahorita y las iniciales de las canciones sin portada. No cambian con el tema. */
object TintasDeMix {
    val madrugada = Color(0xFF14142C)
    val noche = Color(0xFF212452)
    val manana = Color(0xFF9A5238)
    val tarde = Color(0xFF8E2F1C)
    val luna = Color(0xFFF1EADC)
    val solDeManana = Color(0xFFFFE3AE)
    val solDeTarde = Color(0xFFFFB650)
    /** Lo escrito encima. */
    val claro = Color(0xFFF7F1EE)

    /** Fondos para una inicial en letra clara. */
    val iniciales = listOf(Color(0xFF7A1E32), Color(0xFF53330F), Color(0xFF262A40), Color(0xFF1D4A3C), Color(0xFF4A2A5C), Color(0xFF5A3A2A))
}
