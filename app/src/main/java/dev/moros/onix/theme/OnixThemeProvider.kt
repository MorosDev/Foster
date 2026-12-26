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
import androidx.compose.ui.graphics.lerp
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

/** Colores del tema ya convertidos para Compose (los papeles de [ThemeColors]). */
@Immutable
data class OnixPalette(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val border: Color,
    /** Una línea más marcada (contornos de botones, el asa de una hoja): sale de la línea y lo tenue. */
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val principal: Color,
    val onPrincipal: Color,
    val accent: Color,
    val onAccent: Color,
)

/** El tema listo para usarse en pantalla: colores, fuentes y medidas. */
@Immutable
data class ResolvedTheme(
    val source: OnixTheme,
    /** Los colores con los que se dibuja AQUÍ (el reproductor y el Grimorio ponen los suyos). */
    val palette: OnixPalette,
    /** El tema de la app tal cual, aunque estés dentro del reproductor: de aquí salen las hojas que se abren encima. */
    val base: BaseDeTema,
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

/** Los colores de un tema y su carácter, sin nada encima. */
@Immutable
data class BaseDeTema(
    val oscuro: Boolean, val colores: OnixPalette, val caracter: CaracterTema,
    /** Lo oscuro de una app clara (la barra de abajo): sobre blanco, el casi negro de siempre se ve como un hoyo. */
    val sobreClaro: Boolean = false,
    /** Un diseño del reproductor que va claro en cualquier tema (Galería). Los demás van siempre oscuros. */
    val papel: Boolean = false,
)

fun OnixTheme.base() = BaseDeTema(dark, colors.resolve(), caracter)

private fun ThemeColors.resolve(): OnixPalette {
    val linea = border.toColor()
    val tenue = textSecondary.toColor()
    return OnixPalette(
        background = background.toColor(),
        surface = surface.toColor(),
        raised = raised.toColor(),
        border = linea,
        borderStrong = lerp(linea, tenue, 0.14f),
        textPrimary = textPrimary.toColor(),
        textSecondary = tenue,
        principal = principal.toColor(),
        onPrincipal = onPrincipal.toColor(),
        accent = accent.toColor(),
        onAccent = onAccent.toColor(),
    )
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

/** Inter: la de las portadas hechas por Foster (y una de las que se pueden elegir). */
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

fun String.toColor(): Color {
    val hex = removePrefix("#")
    // Sin transparencia escrita, opaco.
    return Color((if (hex.length == 6) "FF$hex" else hex).toLong(16))
}

fun OnixTheme.resolve(): ResolvedTheme = base().let { b -> ResolvedTheme(
    source = this,
    palette = b.colores,
    base = b,
    headingFont = type.headingFont.family(),
    titleFont = type.titleFont.family(),
    bodyFont = type.bodyFont.family(),
    cardRadius = shape.cardRadius.dp,
    coverRadius = shape.coverRadius.dp,
    unit = 8.dp * density.factor,
    textScale = type.scale,
) }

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
    // Un tema con su propio diseño trae su letra para todo, también para lo que no la pide.
    val letras = DisenoElegido.diseno.letras
    val resolved = remember(theme, letras) { theme.resolve().let { if (letras == null) it else conLetras(it, letras) } }
    val p = resolved.palette
    val scheme = if (theme.dark) {
        darkColorScheme(
            primary = p.principal,
            onPrimary = p.onPrincipal,
            background = p.background,
            onBackground = p.textPrimary,
            surface = p.surface,
            onSurface = p.textPrimary,
            onSurfaceVariant = p.textSecondary,
            outline = p.borderStrong,
        )
    } else {
        lightColorScheme(
            primary = p.principal,
            onPrimary = p.onPrincipal,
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

/** Carbón ya resuelto: lo que siempre va oscuro (Grimorio, Rolo) se apoya en él. */
internal val CARBON: BaseDeTema by lazy { BuiltInThemes.Carbon.base() }

private val CARBON_SOBRE_CLARO: BaseDeTema by lazy { CARBON.copy(sobreClaro = true) }

/** Con qué se viste lo que es de la canción que suena (la barra de abajo): oscuro también cuando la app es clara. */
fun ResolvedTheme.paraLaCancion(): ResolvedTheme = if (base.oscuro) this else copy(base = CARBON_SOBRE_CLARO, palette = CARBON_SOBRE_CLARO.colores)

/**
 * Pantallas de siempre dibujadas DENTRO del Grimorio (p. ej. Estadísticas): su fondo propio se ve detrás y los colores
 * son los fijos del Grimorio (no los del tema). El rojo se queda solo en lo de siempre.
 */
@Composable
fun ConColoresDelGrimorio(content: @Composable () -> Unit) {
    val actual = LocalOnix.current
    val grimorio = remember(actual) { temaDelGrimorio(actual) }
    CompositionLocalProvider(LocalOnix provides grimorio) { content() }
}

/** [actual] con los colores fijos del Grimorio. */
fun temaDelGrimorio(actual: ResolvedTheme): ResolvedTheme = actual.copy(
    // Sus hojas y lo que se abra desde aquí van en carbón, sea cual sea el tema: encima del vino lo claro encandila.
    base = CARBON,
    palette = CARBON.colores.copy(
        background = Color.Transparent,
        surface = Color(0x99120A0B),
        border = Color(0xFF2A1517),
        borderStrong = Color(0xFF4A1A20),
        textPrimary = Color(0xFFDEDEDE),
        textSecondary = Color(0xFF8A8A8A),
    ),
)

/** Dibuja [content] con otro tema ya resuelto (p. ej. la Biblioteca con sus colores). */
@Composable
fun ConTema(tema: ResolvedTheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOnix provides tema) { content() }
}

/** [ConColoresDelGrimorio] solo si [si]. */
@Composable
fun ConTemaSi(si: Boolean, content: @Composable () -> Unit) {
    if (si) ConColoresDelGrimorio(content) else content()
}
