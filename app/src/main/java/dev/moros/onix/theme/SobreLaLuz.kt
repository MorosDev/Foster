package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.pow

/*
 * Pantallas pintadas con la portada: su color va de fondo y encima lo escrito. Una portada blanca y una negra tienen que dejar leer
 * lo mismo, así que cada punto del fondo se lleva a un tope de luz (o a un mínimo, en los temas claros) antes de pintarlo.
 */

/** Lo más claro que puede ser el fondo en un tema oscuro y lo más oscuro en uno claro (0..1, luz de verdad). */
private const val TOPE = 0.054f
private const val PISO = 0.66f

private fun aLuz(v: Float) = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
private fun aTono(v: Float) = if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - 0.055f

private inline fun <T> aLaLuz(r0: Float, g0: Float, b0: Float, oscuro: Boolean, sale: (Float, Float, Float) -> T): T {
    var r = aLuz(r0); var g = aLuz(g0); var b = aLuz(b0)
    if (oscuro) {
        val luz = 0.2126f * r + 0.7152f * g + 0.0722f * b
        // Lo muy claro baja hasta el tope y lo demás un poco, para que no quede todo parejo.
        val k = (TOPE / (luz + 0.0001f)).coerceAtMost(0.7f)
        r *= k; g *= k; b *= k
    } else {
        // Primero, un tercio de su color sobre blanco: entero, un rojo o un amarillo de fondo cansa.
        r = 0.7f + 0.3f * r; g = 0.7f + 0.3f * g; b = 0.7f + 0.3f * b
        val luz = 0.2126f * r + 0.7152f * g + 0.0722f * b
        if (luz < PISO) {
            val t = (PISO - luz) / (1f - luz)
            r += (1f - r) * t; g += (1f - g) * t; b += (1f - b) * t
        }
    }
    return sale(aTono(r).coerceIn(0f, 1f), aTono(g).coerceIn(0f, 1f), aTono(b).coerceIn(0f, 1f))
}

/** [c] como fondo de una pantalla [oscuro]a (o clara). */
fun aLaLuz(c: Color, oscuro: Boolean): Color = aLaLuz(c.red, c.green, c.blue, oscuro) { r, g, b -> Color(r, g, b) }

/** Lo mismo para una imagen entera. */
internal fun aLaLuz(px: IntArray, oscuro: Boolean) {
    for (i in px.indices) {
        val p = px[i]
        px[i] = aLaLuz((p shr 16 and 255) / 255f, (p shr 8 and 255) / 255f, (p and 255) / 255f, oscuro) { r, g, b ->
            (0xFF shl 24) or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
        }
    }
}

/** La pared de Galería: papel claro con apenas el color de la portada o, en un tema oscuro, la misma pared de noche. */
fun paredDe(portada: Color?, oscuro: Boolean): Color {
    val papel = papelDe(portada)
    return if (oscuro) lerp(Color.Black, papel, 0.13f).let { b -> lerp(b, aLaLuz(portada ?: papel, true), 0.28f) } else papel
}

/**
 * Los colores de un tema cuando el fondo lo pone la portada: no se sabe cuál será, así que las tarjetas son un velo y lo tenue va más
 * marcado que de costumbre.
 */
fun BaseDeTema.sobreLaLuz(): BaseDeTema {
    val tinta = if (oscuro) Color(0xFFF5F5F5) else Color(0xFF0A0A0A)
    val fondo = if (oscuro) Color(0xFF0A0A0A) else Color(0xFFE5E5E5)
    return copy(
        colores = colores.copy(
            background = fondo,
            surface = if (oscuro) Color.White.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.42f),
            border = tinta.copy(alpha = if (oscuro) 0.2f else 0.16f),
            borderStrong = tinta.copy(alpha = 0.32f),
            textPrimary = tinta,
            textSecondary = if (oscuro) Color(0xFFD3D3D3) else Color(0xFF444444),
            principal = tinta,
            onPrincipal = fondo,
            // El acento del tema chocaría con el color de la portada.
            accent = tinta,
            onAccent = fondo,
        ),
        caracter = caracter.copy(separacion = Separacion.RELLENO),
    )
}

/** Una pantalla clara con la luz de la portada detrás de lo de arriba: lo tenue va un poco más marcado, para que se lea también donde hay más color. */
fun BaseDeTema.sobreLuzClara(): BaseDeTema =
    if (oscuro || caracter.deLaPortada) this else copy(colores = colores.copy(textSecondary = lerp(colores.textSecondary, colores.textPrimary, 0.35f)))

fun ResolvedTheme.sobreLuzClara(): ResolvedTheme = base.sobreLuzClara().let { if (it == base) this else copy(base = it, palette = it.colores) }
