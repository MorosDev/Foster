package dev.moros.onix.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Colores del Inicio. Todo sale de aquí y del tema: en temas
 * oscuros, carbón neutro entre negro y gris (un tono que no se robe la atención); en temas claros,
 * los colores del tema. Lo que va ENCIMA de una foto (portada a sangre, estrenos) siempre es claro.
 */
@Immutable
data class EstiloInicio(
    val oscuro: Boolean,
    val fondo: Color,
    val tarjeta: Color,
    val linea: Color,
    val texto: Color,
    val tenue: Color,
    /** Botón principal (play) y etiquetas que resaltan ("NUEVO"). */
    val principal: Color,
    val sobrePrincipal: Color,
    /** Texto encima de una foto. */
    val sobreFoto: Color,
    val sobreFotoTenue: Color,
    /** Velo arriba de la portada a sangre (para que se lean la firma y la hora). */
    val veloArriba: Color,
)

val Onix.inicio: EstiloInicio
    @Composable get() {
        val p = current.palette
        return if (p.background.luminance() < 0.2f) EstiloInicio(
            oscuro = true,
            fondo = Color(0xFF151417),
            tarjeta = Color(0xFF1D1C20),
            linea = Color(0xFF2A292E),
            texto = Color(0xFFF2F1F4),
            tenue = Color(0xFF9C99A2),
            principal = Color(0xFFEDEBEF),
            sobrePrincipal = Color(0xFF151417),
            sobreFoto = Color(0xFFF6F4F7),
            sobreFotoTenue = Color(0xC8F6F4F7),
            veloArriba = Color(0x73000000),
        ) else EstiloInicio(
            oscuro = false,
            fondo = p.background,
            tarjeta = p.surface,
            linea = p.border,
            texto = p.textPrimary,
            tenue = p.textSecondary,
            principal = p.textPrimary,
            sobrePrincipal = p.background,
            sobreFoto = Color(0xFFF6F4F7),
            sobreFotoTenue = Color(0xC8F6F4F7),
            veloArriba = Color(0x59000000),
        )
    }
