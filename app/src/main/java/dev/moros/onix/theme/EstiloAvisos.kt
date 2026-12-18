package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color

/**
 * Colores de los avisos de fallos. Las tarjetas son siempre oscuras porque flotan encima de cualquier
 * pantalla (como el "Deshacer"); la guía y "Problemas comunes" usan el tema y de aquí solo toman el color de cada fallo.
 */
data class EstiloAvisos(
    /** Tarjeta de arriba (tipo notificación). */
    val tarjeta: Color = Color(0xFF26222B),
    /** Tarjeta sobre la portada. */
    val vidrio: Color = Color(0xEB141118),
    /** Velo sobre la portada mientras hay aviso. */
    val veloPortada: Color = Color(0x66000000),
    val tinta: Color = Color(0xFFF2F1F4),
    /** Texto sobre el botón claro ("¿Cómo lo soluciono?"). */
    val sobreTinta: Color = Color(0xFF151417),
    val tenue: Color = Color(0xFFAAA7B0),
    val borde: Color = Color(0x1FFFFFFF),
    val boton: Color = Color(0x1FFFFFFF),
    /** De YouTube o SoundCloud (afuera de Foster). */
    val ambar: Color = Color(0xFFE8A23A),
    /** Culpa de Foster o algo que no se guardó. */
    val rojo: Color = Color(0xFFF0213F),
    /** Tu conexión. */
    val azul: Color = Color(0xFF7FA8E8),
    /** Tu celular. */
    val gris: Color = Color(0xFFB9B5C0),
    /** Las palomitas de "Lo que Foster ya hizo". */
    val bien: Color = Color(0xFF5FBF7F),
)

val AVISOS = EstiloAvisos()
