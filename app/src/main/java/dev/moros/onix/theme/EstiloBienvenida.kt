package dev.moros.onix.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.moros.onix.R

/**
 * Colores y letras del arranque y la bienvenida. Todo lo de esas pantallas lee de
 * aquí y no trae colores escritos a mano: así luego puede ser parte de un tema.
 */
@Immutable
data class EstiloBienvenida(
    /** Fondo de la bienvenida y las preguntas. */
    val fondo: Color = Color(0xFF121214),
    /** El círculo que se abre al final del arranque. */
    val fondoSalida: Color = Color(0xFF0B0B0C),
    /** Rojo sangre: ecualizador, píldora principal. */
    val rojo: Color = Color(0xFFC41616),
    /** Rojo un poco más vivo: punto de página activo, selección, barras de carga. */
    val rojoVivo: Color = Color(0xFFE02A2A),
    val ambar: Color = Color(0xFFF2B544),
    val coral: Color = Color(0xFFFF6A3D),
    val crema: Color = Color(0xFFFFF7E0),
    val brillo: Color = Color(0xFFFF8A3D),
    val tinta: Color = Color(0xFFF1F0EE),
    val tenue: Color = Color(0xFFA9A7A3),
    val raya: Color = Color(0xFF5A5A5E),
    val puntoApagado: Color = Color(0xFF3A3A3F),
    /** Chips, buscador y tarjetas de artistas. */
    val tarjeta: Color = Color(0xFF18181B),
    val linea: Color = Color(0xFF2C2C31),
    /** Notificación dentro de la app. */
    val aviso: Color = Color(0xFF1D1D20),
    val avisoLinea: Color = Color(0xFF333333),
)

val BIENVENIDA = EstiloBienvenida()

@OptIn(ExperimentalTextApi::class)
private fun manropeVar(w: FontWeight) = Font(R.font.manrope, weight = w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

/** Manrope con Light (300), que el resto de la app no usa: "music" del arranque. */
val ManropeConLigera = FontFamily(
    manropeVar(FontWeight.Light),
    manropeVar(FontWeight.Normal),
    manropeVar(FontWeight.Medium),
    manropeVar(FontWeight.SemiBold),
    manropeVar(FontWeight.Bold),
    manropeVar(FontWeight.ExtraBold),
)

@OptIn(ExperimentalTextApi::class)
private fun unboundedVar(w: FontWeight) = Font(R.font.unbounded, weight = w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

/** "Foster" de la bienvenida y "Todo listo" (Unbounded, OFL, variable). */
val Unbounded = FontFamily(unboundedVar(FontWeight.Medium), unboundedVar(FontWeight.SemiBold), unboundedVar(FontWeight.Bold))

/** Títulos con serif de Explorar y Matches (Cormorant Garamond 600, OFL). */
val CormorantGaramond = FontFamily(Font(R.font.cormorant_garamond_semibold, FontWeight.SemiBold))
