package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb

/** Lo que en Disco no cambia con la canción: el acetato, el metal del brazo y la aguja. */
object TintasDisco {
    val surco = Color(0xFF0E0D10)
    val cresta = Color(0xFF1C1A1F)
    /** Las rayas lisas entre una canción y otra del disco. */
    val separador = Color(0xFF000000)
    val orilla = Color(0x14FFFFFF)
    val brillo = Color.White
    /** La parte que la aguja ya recorrió. */
    val oido = Color(0x1CFFFFFF)
    val aroEtiqueta = Color(0xFF0A090B)
    val sombra = Color.Black
    val baseBrazo = Color(0xFF2C292F)
    val orillaBase = Color(0x33FFFFFF)
    val metalClaro = Color(0xFFFFFFFF)
    val metal = Color(0xFFB9B6B2)
    val metalOscuro = Color(0xFF5D5A58)
    val tornillo = Color(0xFF3A363D)
    val capsula = Color(0xFFE8E4DE)
    val aguja = Color(0xFFFF5B2C)
    /** Encima del acetato siempre va claro. */
    val sobreDisco = Color(0xFFFFFFFF)
    val sobreDiscoTenue = Color(0xFFD9D4CD)
    val raya45 = Color(0xFF2A272E)
    /** Los papeles de los discos de 45, cada uno con la tinta que se lee encima. */
    val papeles45 = listOf(
        Color(0xFFD93A2B) to Color.White, Color(0xFFEFE3C8) to Color(0xFF241A14), Color(0xFF1F7A6B) to Color.White,
        Color(0xFFE9B32C) to Color(0xFF241A14), Color(0xFF22357F) to Color.White, Color(0xFFA3142C) to Color.White,
    )
    /** La calcomanía de una funda ("NUEVO"). */
    val calcomania = Color(0xFFE9B32C)
    val tintaCalcomania = Color(0xFF241A14)
    /** El papel crema de los separadores y de la etiqueta de la caja, y su tinta. */
    val etiqueta = Color(0xFFF3EDE0)
    val tintaEtiqueta = Color(0xFF1B1719)
    /** La portada de sus capturas en Ajustes: su muestra se pinta con ella. */
    val muestra = Color(0xFF8E2433)
}

private val NOCHE = Color(0xFF0D0B0E)
private val CARTON = Color(0xFF1A171C)
private val TIZA = Color(0xFFD5CFC8)
private val CREMA = Color(0xFFF6F2EC)
/** Sin portada (o de puro negro): un gris tibio. */
private val SIN_PORTADA = Color(0xFF6E665C)

/** Una portada muy clara dejaría el fondo gris y las letras sin contraste: aporta su tono, no su luz. */
private const val LUZ_MAXIMA = 0.56f

private fun sinTantaLuz(c: Color): Color {
    val ok = c.convert(ColorSpaces.Oklab)
    val luz = ok.component1()
    if (luz <= LUZ_MAXIMA) return c
    val baja = LUZ_MAXIMA / luz
    return Color(LUZ_MAXIMA, ok.component2() * baja, ok.component3() * baja, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

private fun Color.texto() = "#%06X".format(toArgb() and 0xFFFFFF)

/** Cuánto de la portada lleva una tarjeta; lo demás es cartón. */
private const val PORTADA_EN_TARJETA = 0.46f

/**
 * El color de la portada, sin el cartón que lo apaga. Se saca de la tarjeta para que no haga falta pasarlo aparte: siempre
 * es el mismo que el de lo demás, también a media mezcla o en el Grimorio.
 */
fun colorDelDisco(tarjeta: Color): Color {
    val t = tarjeta.convert(ColorSpaces.Oklab)
    val c = CARTON.convert(ColorSpaces.Oklab)
    fun sin(mezcla: Float, carton: Float) = carton + (mezcla - carton) / PORTADA_EN_TARJETA
    return Color(
        sin(t.component1(), c.component1()).coerceIn(0f, 1f), sin(t.component2(), c.component2()).coerceIn(-0.5f, 0.5f),
        sin(t.component3(), c.component3()).coerceIn(-0.5f, 0.5f), 1f, ColorSpaces.Oklab,
    ).convert(ColorSpaces.Srgb)
}

/** La ficha de Disco con los colores de la portada que suena: el mismo tono en la pantalla, las tarjetas y lo tenue. */
fun temaDisco(portada: Color?): OnixTheme {
    val c = sinTantaLuz(portada ?: SIN_PORTADA)
    val tarjeta = lerp(CARTON, c, PORTADA_EN_TARJETA)
    return OnixTheme(
        id = "disco",
        name = "Disco",
        dark = true,
        colors = ThemeColors(
            background = lerp(NOCHE, c, 0.34f).texto(),
            surface = tarjeta.texto(),
            // Un paso más claro que la tarjeta: en una hoja van una encima de la otra.
            raised = lerp(tarjeta, Color.White, 0.07f).texto(),
            border = lerp(tarjeta, Color.White, 0.12f).texto(),
            textPrimary = CREMA.texto(),
            textSecondary = lerp(TIZA, c, 0.18f).texto(),
            principal = CREMA.texto(),
            onPrincipal = CARTON.texto(),
            accent = CREMA.texto(),
            onAccent = CARTON.texto(),
        ),
        caracter = CaracterTema(Separacion.RELLENO, luz = 0f, deLaPortada = true),
        reproductor = ReproductorStyle(DisenoReproductor.VINILO),
    )
}
