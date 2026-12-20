package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color

/**
 * Colores fijos de las portadas que dibuja Foster ([dev.moros.onix.data.EstiloPortada]). Son arte, como la portada
 * de un disco: no cambian con el tema claro u oscuro. Lo demás de cada portada sale del tono de la playlist.
 */
object TintasPortada {
    /** Fondo neutro detrás de las letras de Recorte y de las barras de Huella. */
    val carbon = Color(0xFF1C1A1F)
    /** El acetato del disco y sus surcos. */
    val disco = Color(0xFF121113)
    val surco = Color(0xFF242226)
    /** Papel de la estampilla y su letra. */
    val papel = Color(0xFFF3EEE4)
    val texto = Color.White
    val tenue = Color(0xFFA29DA8)
}
