package dev.moros.onix.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Colores y medidas de la Biblioteca. Todo lo de la Biblioteca lee de aquí en lugar de
 * traer números escritos a mano: así luego se puede guardar como parte de un tema.
 */
@Immutable
data class EstiloBiblioteca(
    val oscuro: Boolean,
    /** Fondo de la pantalla: degradado de arriba hacia abajo, repartido parejo en [fondoAlto] y luego el fondo del tema. */
    val fondoArriba: List<Color>,
    /** Hasta dónde baja el vino antes de apagarse del todo. */
    val fondoAlto: Int,
    /** Velo de la fila que suena (o la elegida) en las listas de canciones. */
    val filaSonando: Color,
    /** Tarjetas (filas de playlist, canciones de Favoritos, espacio de Descargadas): degradado de arriba a abajo. */
    val tarjetaArriba: Color,
    val tarjetaAbajo: Color,
    /** Línea marcada (botones, pastillas) y línea suave (tarjetas, separadores). */
    val linea: Color,
    val lineaSuave: Color,
    /** Relleno semitransparente de botones sobre el fondo. */
    val velo: Color,
    /** Botón principal (play, "Reproducir"): claro sobre oscuro, sin rojo. */
    val principal: Color,
    /** Íconos y texto sobre [principal]. */
    val sobrePrincipal: Color,
    /** Verde de lo que ya está sin conexión. */
    val verde: Color,
    /** Velo de la foto de fondo (arriba y abajo): neutro, sin color. */
    val tinteArriba: Color,
    val tinteAbajo: Color,
    /** Círculo del corazón de Favoritos (el corazón va en [corazon]). */
    val corazonArriba: Color,
    val corazonAbajo: Color,
    /** El corazón mismo: blanco, o la tinta del tema claro. */
    val corazon: Color,
) {
    // Tipografía (sp) y espaciado de letras.
    val tituloPantalla: Int get() = 32
    val tituloHero: Int get() = 28
    val etiqueta: Int get() = 12
    val etiquetaEspaciado: TextUnit get() = 1.9.sp
    val tituloEspaciado: TextUnit get() = (-0.6).sp
}

private fun oscuro() = EstiloBiblioteca(
    oscuro = true,
    // Carbón neutro, entre negro y gris: un tono que no se robe la atención.
    fondoArriba = listOf(Color(0xFF2A292E), Color(0xFF242327), Color(0xFF1E1D21), Color(0xFF19181B), Color(0xFF151417)),
    fondoAlto = 720,
    filaSonando = Color(0x1FFFFFFF),
    tarjetaArriba = Color(0xFF211F24),
    tarjetaAbajo = Color(0xFF1B1A1E),
    linea = Color(0xFF38363D),
    lineaSuave = Color(0xFF2A292E),
    velo = Color(0x8C0B0B0D),
    principal = Color(0xFFEDEBEF),
    sobrePrincipal = Color(0xFF151417),
    verde = Color(0xFF7BC47F),
    // Sin color encima: la foto con sus propios colores, solo oscurecida.
    tinteArriba = Color(0x4D000000),
    tinteAbajo = Color(0x8C000000),
    corazonArriba = Color(0xFF3A383F),
    corazonAbajo = Color(0xFF1E1D21),
    corazon = Color.White,
)

private fun claro(p: OnixPalette) = EstiloBiblioteca(
    oscuro = false,
    fondoArriba = emptyList(),
    fondoAlto = 0,
    filaSonando = p.textPrimary.copy(alpha = 0.07f),
    tarjetaArriba = p.surface,
    tarjetaAbajo = p.surface,
    linea = p.borderStrong,
    lineaSuave = p.border,
    velo = p.surface.copy(alpha = 0.55f),
    principal = p.textPrimary,
    sobrePrincipal = p.background,
    verde = Color(0xFF3E8E41),
    tinteArriba = Color(0x1A000000),
    tinteAbajo = Color(0x33000000),
    corazonArriba = p.surface,
    corazonAbajo = p.border,
    corazon = p.textPrimary,
)

private val LocalEstiloBiblioteca = staticCompositionLocalOf<EstiloBiblioteca?> { null }

/** Estilo de la Biblioteca nueva (solo dentro de [ConEstiloDeBiblioteca]). */
val Onix.biblioteca: EstiloBiblioteca
    @Composable get() = LocalEstiloBiblioteca.current ?: oscuro()

/** Lo mismo desde el tema ya leído (`val o = Onix.current; o.biblioteca`). */
@Suppress("UnusedReceiverParameter")
val ResolvedTheme.biblioteca: EstiloBiblioteca
    @Composable get() = LocalEstiloBiblioteca.current ?: oscuro()

/**
 * La Biblioteca nueva: en temas oscuros, carbón neutro (texto, gris, tarjetas y líneas) y play claro.
 * En temas claros todo sale del tema (play = la tinta del tema).
 */
@Composable
fun ConEstiloDeBiblioteca(content: @Composable () -> Unit) {
    val actual = Onix.current
    val p = actual.palette
    val (tema, estilo) = remember(actual) {
        if (p.background.luminance() < 0.2f) {
            val e = oscuro()
            actual.copy(
                headingFont = Inter, titleFont = Inter, bodyFont = Inter,
                palette = p.copy(
                    // Los colores de Explorar: carbón que deja que manden las portadas.
                    background = Color(0xFF151417),
                    textPrimary = Color(0xFFF2F1F4),
                    textSecondary = Color(0xFF9C99A2),
                    surface = Color(0xFF1D1C20),
                    border = e.lineaSuave,
                    borderStrong = e.linea,
                    accent = e.principal,
                    onAccent = e.sobrePrincipal,
                ),
            ) to e
        } else {
            val e = claro(p)
            actual.copy(headingFont = Inter, titleFont = Inter, bodyFont = Inter, palette = p.copy(accent = e.principal, onAccent = e.sobrePrincipal)) to e
        }
    }
    ConTema(tema) { CompositionLocalProvider(LocalEstiloBiblioteca provides estilo) { content() } }
}
