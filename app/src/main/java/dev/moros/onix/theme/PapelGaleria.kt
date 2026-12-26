package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Cuánto color deja pasar el papel y cuánto la tinta: más, y el papel deja de verse como papel. */
private const val COLOR_DEL_PAPEL = 0.13f
private const val COLOR_DE_LA_TINTA = 0.5f

/** Sin portada: un papel tibio. */
private val SIN_COLOR = Color(0xFF8A7F72)

/** Tono (0..360) y viveza (0..1) de [c]. */
private fun tonoYViveza(c: Color): Pair<Float, Float> {
    val alto = maxOf(c.red, c.green, c.blue)
    val rango = alto - minOf(c.red, c.green, c.blue)
    if (rango < 0.001f || alto <= 0f) return 0f to 0f
    val tono = when (alto) {
        c.red -> ((c.green - c.blue) / rango).mod(6f)
        c.green -> (c.blue - c.red) / rango + 2f
        else -> (c.red - c.green) / rango + 4f
    } * 60f
    return tono.coerceIn(0f, 360f) to rango / alto
}

/** El papel de Galería: claro, con apenas el color de la portada. */
fun papelDe(portada: Color?): Color {
    val (tono, viveza) = tonoYViveza(portada ?: SIN_COLOR)
    return Color.hsv(tono, viveza.coerceAtMost(COLOR_DEL_PAPEL), 0.93f)
}

/** Los colores de Galería con la portada que suena: es clara en cualquier tema, así que trae los suyos completos. */
fun baseDeGaleria(portada: Color?): BaseDeTema {
    val (tono, viveza) = tonoYViveza(portada ?: SIN_COLOR)
    val papel = papelDe(portada)
    val tinta = Color.hsv(tono, viveza.coerceAtMost(COLOR_DE_LA_TINTA), 0.2f)
    val tenue = lerp(tinta, papel, 0.24f)
    val claro = lerp(papel, Color.White, 0.5f)
    return BaseDeTema(
        oscuro = false,
        colores = OnixPalette(
            background = papel, surface = claro, raised = claro, border = lerp(papel, tinta, 0.16f), borderStrong = lerp(papel, tinta, 0.28f),
            textPrimary = tinta, textSecondary = tenue, principal = tinta, onPrincipal = papel, accent = tinta, onAccent = papel,
        ),
        caracter = CaracterTema(Separacion.SOMBRA, luz = 0f),
        papel = true,
    )
}
