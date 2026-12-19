package dev.moros.onix.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.R

/** Colores del tema ya convertidos para Compose. */
@Immutable
data class OnixPalette(
    val background: Color,
    val surface: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentDeep: Color,
    val onAccent: Color,
    val progressThumb: Color,
    val progressFill: Color,
)

/** El tema listo para usarse en pantalla: colores, fuentes y medidas. */
@Immutable
data class ResolvedTheme(
    val source: OnixTheme,
    val palette: OnixPalette,
    val headingFont: FontFamily,
    val titleFont: FontFamily,
    val bodyFont: FontFamily,
    val cardRadius: Dp,
    val coverRadius: Dp,
    private val unit: Dp,
    private val textScale: Float,
) {
    /** Espaciado en pasos de 8dp, ajustado por la densidad del tema. */
    fun space(steps: Int): Dp = unit * steps

    /** Tamaño de texto ajustado por la escala del tema. */
    fun text(size: Int): TextUnit = (size * textScale).sp
}

@OptIn(ExperimentalTextApi::class)
private fun manrope(weight: FontWeight) = Font(
    R.font.manrope,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Manrope = FontFamily(
    manrope(FontWeight.Normal),
    manrope(FontWeight.Medium),
    manrope(FontWeight.SemiBold),
    // Sin estos dos, todo lo que pedía Bold/ExtraBold caía a SemiBold (títulos delgados).
    manrope(FontWeight.Bold),
    manrope(FontWeight.ExtraBold),
)
@OptIn(ExperimentalTextApi::class)
private fun inter(weight: FontWeight) = Font(
    R.font.inter,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** Inter: letra limpia y ordenada para lo nuevo (la Biblioteca). */
val Inter = FontFamily(
    inter(FontWeight.Normal),
    inter(FontWeight.Medium),
    inter(FontWeight.SemiBold),
    inter(FontWeight.Bold),
    inter(FontWeight.ExtraBold),
)
val Marcellus = FontFamily(Font(R.font.marcellus))
val Gotica = FontFamily(Font(R.font.unifraktur))
val ImFellEnglish = FontFamily(Font(R.font.im_fell_english))

fun FontChoice.family(): FontFamily = when (this) {
    FontChoice.MANROPE -> Manrope
    FontChoice.GOTICA -> Gotica
    FontChoice.MARCELLUS -> Marcellus
    FontChoice.IM_FELL -> ImFellEnglish
    FontChoice.SISTEMA -> FontFamily.Serif
}

fun String.toColor(): Color = Color(android.graphics.Color.parseColor(this))

fun OnixTheme.resolve(): ResolvedTheme = ResolvedTheme(
    source = this,
    palette = OnixPalette(
        background = colors.background.toColor(),
        surface = colors.surface.toColor(),
        border = colors.border.toColor(),
        borderStrong = colors.borderStrong.toColor(),
        textPrimary = colors.textPrimary.toColor(),
        textSecondary = colors.textSecondary.toColor(),
        accent = colors.accent.toColor(),
        accentDeep = colors.accentDeep.toColor(),
        onAccent = colors.onAccent.toColor(),
        progressThumb = colors.progressThumb.toColor(),
        progressFill = colors.progressFill.toColor(),
    ),
    headingFont = type.headingFont.family(),
    titleFont = type.titleFont.family(),
    bodyFont = type.bodyFont.family(),
    cardRadius = shape.cardRadius.dp,
    coverRadius = shape.coverRadius.dp,
    unit = 8.dp * density.factor,
    textScale = type.scale,
)

private val LocalOnix = staticCompositionLocalOf<ResolvedTheme> {
    error("Foster: falta OnixThemeProvider")
}

/** Acceso al tema activo desde cualquier pantalla: `Onix.current`. */
object Onix {
    val current: ResolvedTheme
        @Composable get() = LocalOnix.current
}

@Composable
fun OnixThemeProvider(theme: OnixTheme, content: @Composable () -> Unit) {
    val resolved = remember(theme) { theme.resolve() }
    val p = resolved.palette
    val scheme = if (theme.dark) {
        darkColorScheme(
            primary = p.accent,
            onPrimary = p.onAccent,
            background = p.background,
            onBackground = p.textPrimary,
            surface = p.surface,
            onSurface = p.textPrimary,
            onSurfaceVariant = p.textSecondary,
            outline = p.borderStrong,
        )
    } else {
        lightColorScheme(
            primary = p.accent,
            onPrimary = p.onAccent,
            background = p.background,
            onBackground = p.textPrimary,
            surface = p.surface,
            onSurface = p.textPrimary,
            onSurfaceVariant = p.textSecondary,
            outline = p.borderStrong,
        )
    }
    CompositionLocalProvider(LocalOnix provides resolved) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/**
 * Para cuando hay una imagen de fondo (la portada desenfocada en el reproductor): las líneas se marcan más
 * (ornamento, barra de progreso, marco, bordes) para que la separación se siga notando sin perder lo sobrio.
 */
@Composable
fun ConLineasMarcadas(content: @Composable () -> Unit) {
    val actual = LocalOnix.current
    val p = actual.palette
    val marcado = remember(actual) {
        actual.copy(
            palette = p.copy(
                border = p.textSecondary.copy(alpha = 0.55f),
                borderStrong = p.textSecondary.copy(alpha = 0.8f),
            ),
        )
    }
    CompositionLocalProvider(LocalOnix provides marcado) { content() }
}

/**
 * Pantallas de siempre dibujadas DENTRO del Grimorio (p. ej. Estadísticas): su fondo propio se ve detrás y los colores
 * son los fijos del Grimorio (no los del tema). El rojo se queda solo en lo de siempre.
 */
@Composable
fun ConColoresDelGrimorio(content: @Composable () -> Unit) {
    val actual = LocalOnix.current
    val grimorio = remember(actual) {
        actual.copy(
            palette = actual.palette.copy(
                background = Color.Transparent,
                surface = Color(0x99120A0B),
                border = Color(0xFF2A1517),
                borderStrong = Color(0xFF4A1A20),
                textPrimary = Color(0xFFDEDEDE),
                textSecondary = Color(0xFF8A8A8A),
                progressFill = Color(0xFF3A1216),
            ),
        )
    }
    CompositionLocalProvider(LocalOnix provides grimorio) { content() }
}

/** Dibuja [content] con otro tema ya resuelto (p. ej. la Biblioteca con sus colores). */
/** Todo en Inter (las pantallas del rediseño: Inicio y Biblioteca). Lo que pide otra letra a propósito la sigue usando. */
@Composable
fun ConLetraInter(content: @Composable () -> Unit) {
    val actual = Onix.current
    val tema = remember(actual) { actual.copy(headingFont = Inter, titleFont = Inter, bodyFont = Inter) }
    ConTema(tema, content)
}

@Composable
fun ConTema(tema: ResolvedTheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOnix provides tema) { content() }
}

/** [ConColoresDelGrimorio] solo si [si]. */
@Composable
fun ConTemaSi(si: Boolean, content: @Composable () -> Unit) {
    if (si) ConColoresDelGrimorio(content) else content()
}
