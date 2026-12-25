package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color

/**
 * Colores de los avisos de fallos. Las tarjetas son siempre oscuras porque flotan encima de cualquier
 * pantalla (como el "Deshacer"); la guía y "Problemas comunes" usan el tema y de aquí solo toman el color de cada fallo.
 */
data class EstiloAvisos(
    /** Tarjeta de arriba (tipo notificación). */
    val tarjeta: Color = Color(0xFF212121),
    /** Tarjeta sobre la portada. */
    val vidrio: Color = Color(0xEB0A0A0A),
    /** Velo sobre la portada mientras hay aviso. */
    val veloPortada: Color = Color(0x66000000),
    val tinta: Color = Color(0xFFF2F2F2),
    /** Texto sobre el botón claro ("¿Cómo lo soluciono?"). */
    val sobreTinta: Color = Color(0xFF0A0A0A),
    val tenue: Color = Color(0xFFA9A9A9),
    val borde: Color = Color(0x1FFFFFFF),
    val boton: Color = Color(0x1FFFFFFF),
    /** De YouTube o SoundCloud (afuera de Foster). */
    val ambar: Color = Color(0xFFE8A23A),
    /** Culpa de Foster o algo que no se guardó. */
    val rojo: Color = Color(0xFFF0213F),
    /** Tu conexión. */
    val azul: Color = Color(0xFF7FA8E8),
    /** Tu celular. */
    val gris: Color = Color(0xFFB7B7B7),
    /** Las palomitas de "Lo que Foster ya hizo". */
    val bien: Color = Color(0xFF5FBF7F),
)

val AVISOS = EstiloAvisos()
