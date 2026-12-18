package dev.moros.onix.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.moros.onix.data.TemaRolo

/**
 * Colores de Rolo, el DJ. Siempre oscuro: sus cartas viven en el Inicio,
 * Explorar y la Biblioteca (carbón) y su tarjeta flota sobre la portada.
 */
data class EstiloDj(
    /** Fondo de la carta del Inicio y la Biblioteca. */
    val carta: Color = Color(0xFF1F1D22),
    /** Recuadros dentro de la carta (primer bloque, números). */
    val hueco: Color = Color(0xFF151417),
    /** El círculo del ícono, las burbujas de Rolo y la barra para escribir. */
    val circulo: Color = Color(0xFF2A292E),
    val borde: Color = Color(0x14FFFFFF),
    val bordeBoton: Color = Color(0x2EFFFFFF),
    val tinta: Color = Color(0xFFF2F1F4),
    /** Texto sobre lo claro (botón principal, BETA, tus mensajes). */
    val sobreTinta: Color = Color(0xFF151417),
    val texto: Color = Color(0xFFE4E1E8),
    val suave: Color = Color(0xFFB3B0B9),
    val tenue: Color = Color(0xFF9C99A2),
    /** La tarjeta sobre la portada cuando habla. */
    val vidrio: Color = Color(0xE6151417),
    val bordeVidrio: Color = Color(0x1FFFFFFF),
    /** "BLOQUE 2 · …" (el bloque que suena). */
    val bloque: Color = Color(0xFFF0A0A8),
    /** La hoja de "Pídele algo". */
    val hoja: Color = Color(0xFF1C1A1F),
    /** Las ideas (píldoras). */
    val idea: Color = Color(0x0AFFFFFF),
    val bordeIdea: Color = Color(0x24FFFFFF),
    /** Velo de la carta de Explorar (sobre la foto). */
    val veloFoto: Color = Color(0xE60B0A0D),
    val etiquetaFoto: Color = Color(0x66000000),
    // ── Su reproductor ("Palabras") ──
    /** Fondo del reproductor de Rolo (con su luz cuando habla, con la portada cuando suena). */
    val fondoRolo: Color = Color(0xFF0E0D10),
    /** La luz del color del bloque mientras habla (transparencia del color). */
    val luzHabla: Float = 0.40f,
    /** Las palabras que aún no dice. */
    val palabraApagada: Float = 0.24f,
    /** El artista bajo el título. */
    val artista: Color = Color(0xFFC9C5CD),
    /** El play: círculo claro con el ícono oscuro. */
    val play: Color = Color(0xFFF2F1F4),
    val sobrePlay: Color = Color(0xFF141217),
    val sombraPortada: Color = Color(0x99000000),
    /** "Regresar a lo de antes" sobre la portada. */
    val vidrioChip: Color = Color(0x99000000),
)

/** El color de un bloque (la luz, el cuadro de la mini, el círculo del aviso) y su tinta (letras sobre lo oscuro). */
@Immutable
data class ColorBloque(val color: Color, val tinta: Color)

/** Cada tema de bloque con su color (rojo, ámbar y morado los primeros). */
fun EstiloDj.colorDe(tema: TemaRolo?): ColorBloque = when (tema) {
    TemaRolo.NUEVAS -> ColorBloque(Color(0xFFF0213F), Color(0xFFFF8593))
    TemaRolo.OLVIDADAS -> ColorBloque(Color(0xFFE8A23A), Color(0xFFF2C374))
    TemaRolo.ARTISTA -> ColorBloque(Color(0xFF8F7CF0), Color(0xFFBDB2FF))
    TemaRolo.LO_TUYO -> ColorBloque(Color(0xFF2FB38A), Color(0xFF8EE0C2))
    TemaRolo.RECIENTE -> ColorBloque(Color(0xFF3C8CF0), Color(0xFFA3C8FF))
    TemaRolo.TU_HORA -> ColorBloque(Color(0xFFE0702E), Color(0xFFF5B48A))
    TemaRolo.CASI_SIN_OIR -> ColorBloque(Color(0xFFC25CD6), Color(0xFFE7A9F2))
    TemaRolo.PEDIDO -> ColorBloque(Color(0xFFE8C33A), Color(0xFFF5E08F))
    null -> ColorBloque(Color(0xFF8E8A93), Color(0xFFD9D6DD))
}

/** El fondo con la portada: su color avivado y mezclado con el fondo (centro del degradado). */
fun EstiloDj.fondoDePortada(color: Color?): Color {
    val c = color ?: return Color(0xFF2A262E)
    val gris = (c.red + c.green + c.blue) / 3f
    fun viva(x: Float) = (gris + (x - gris) * 1.3f).coerceIn(0f, 1f)
    return lerp(fondoRolo, Color(viva(c.red), viva(c.green), viva(c.blue)), 0.5f)
}

val DJ = EstiloDj()
