package dev.moros.onix.theme

import kotlinx.serialization.Serializable

/**
 * Un tema de Foster. Todo lo visual de la app sale de aquí: nada de colores,
 * fuentes ni tamaños escritos a mano en las pantallas.
 *
 * Es serializable a JSON para poder exportar, importar y compartir temas.
 * Los colores se guardan como texto "#RRGGBB" para que se puedan editar a mano.
 */
@Serializable
data class OnixTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val colors: ThemeColors,
    val shape: ThemeShape = ThemeShape(),
    val type: ThemeType = ThemeType(),
    val density: Density = Density.EQUILIBRADA,
    val mini: MiniStyle = MiniStyle(),
    val reproductor: ReproductorStyle = ReproductorStyle(),
)

/** Diseño del reproductor grande y si lleva de fondo la portada desenfocada. */
@Serializable
data class ReproductorStyle(
    /** Inmersivo por defecto. */
    val diseno: DisenoReproductor = DisenoReproductor.INMERSIVO,
    val fondo: Boolean = true,
)

@Serializable
enum class DisenoReproductor(val nombre: String) {
    /** El de siempre: portada con marco, ornamento, título centrado. */
    CLASICO("Clásico"),
    /** Portada grande sin marco, título y artista a la izquierda, controles abajo. */
    INMERSIVO("Inmersivo"),
}

@Serializable
data class ThemeColors(
    val background: String,
    val surface: String,
    val border: String,
    val borderStrong: String,
    val textPrimary: String,
    val textSecondary: String,
    /** Rojo sangre: solo play/pausa, corazón y progreso. */
    val accent: String,
    val accentDeep: String,
    val onAccent: String,
    val progressThumb: String,
    /** Relleno que avanza con la canción en el mini reproductor: vino muy oscuro. */
    val progressFill: String = "#2A0A0D",
)

@Serializable
data class ThemeShape(
    val cardRadius: Int = 12,
    val coverRadius: Int = 4,
    val coverFrame: CoverFrame = CoverFrame.DOBLE_LINEA,
    val progressThumb: ThumbStyle = ThumbStyle.CIRCULO,
    val coverSize: CoverSize = CoverSize.MEDIANA,
)

/** Mini reproductor: si el disco gira, qué tan rápido y con qué se rellena al avanzar. */
@Serializable
data class MiniStyle(
    val girar: Boolean = true,
    val vuelta: VueltaDisco = VueltaDisco.NORMAL,
    val relleno: RellenoMini = RellenoMini.VINO,
)

@Serializable
enum class VueltaDisco(val ms: Int, val nombre: String) {
    LENTA(16_000, "Lenta"),
    NORMAL(9_000, "Normal"),
    RAPIDA(5_000, "Rápida"),
}

@Serializable
enum class RellenoMini(val nombre: String) { VINO("Vino"), GRIS("Gris"), NINGUNO("Ninguno") }

/** Tamaño de la portada en el reproductor: parte del ancho y lado máximo. */
@Serializable
enum class CoverSize(val ancho: Float, val maximoDp: Int, val nombre: String) {
    // Más grandes (la chica en medio se veía perdida). La mediana es el punto intermedio
    // que ocupa buena parte del espacio; siempre se ajusta al alto libre de cada celular.
    CHICA(0.80f, 320, "Chica"),
    MEDIANA(0.92f, 420, "Mediana"),
    GRANDE(1f, 560, "Grande"),
}

@Serializable
data class ThemeType(
    /** Solo para encabezados grandes ("Mi música"). */
    val headingFont: FontChoice = FontChoice.GOTICA,
    val titleFont: FontChoice = FontChoice.MANROPE,
    val bodyFont: FontChoice = FontChoice.MANROPE,
    val scale: Float = 1f,
)

@Serializable
enum class CoverFrame { DOBLE_LINEA, SIMPLE, NINGUNO }

@Serializable
enum class ThumbStyle { CIRCULO, NINGUNO }

@Serializable
enum class Density(val factor: Float) {
    COMPACTA(0.75f),
    EQUILIBRADA(1f),
    ESPACIOSA(1.25f),
}

@Serializable
enum class FontChoice { MANROPE, GOTICA, MARCELLUS, IM_FELL, SISTEMA }

/** Temas que vienen con la app. Más adelante se suman los creados por el usuario. */
object BuiltInThemes {
    val Negro = OnixTheme(
        id = "onix-negro",
        name = "Ónix",
        dark = true,
        colors = ThemeColors(
            // Negro puro (AMOLED): sin tinte café.
            background = "#000000",
            surface = "#0D0D0D",
            border = "#1F1F1F",
            borderStrong = "#2E2E2E",
            // Hueso apagado: no deslumbra sobre el negro puro.
            // Blanco gris neutro: sin tono crema.
            textPrimary = "#DEDEDE",
            textSecondary = "#8A8A8A",
            accent = "#8A0F14",
            accentDeep = "#5C0A0E",
            onAccent = "#DEDEDE",
            progressThumb = "#DEDEDE",
        ),
    )

    val Carbon = OnixTheme(
        id = "onix-carbon",
        name = "Carbón",
        dark = true,
        colors = ThemeColors(
            // Negro neutro, un paso arriba del puro.
            background = "#111112",
            surface = "#18181A",
            border = "#262628",
            borderStrong = "#363638",
            textPrimary = "#DCDCDC",
            textSecondary = "#8C8C8C",
            accent = "#8A0F14",
            accentDeep = "#5C0A0E",
            onAccent = "#DCDCDC",
            progressThumb = "#DCDCDC",
            progressFill = "#2E0E11",
        ),
    )

    val Hueso = OnixTheme(
        id = "onix-hueso",
        name = "Niebla",
        dark = false,
        colors = ThemeColors(
            // Gris claro neutro, no blanco: menos brillo, sin tono crema.
            background = "#E2E2E0",
            surface = "#EAEAE8",
            border = "#C2C2BE",
            borderStrong = "#A8A8A3",
            textPrimary = "#1F1F1F",
            textSecondary = "#5A5A5A",
            accent = "#8A0F14",
            accentDeep = "#5C0A0E",
            onAccent = "#EAEAE8",
            progressThumb = "#1F1F1F",
            // Gris con apenas un toque vino (no rosa).
            progressFill = "#D4CBCB",
        ),
    )

    val Ceniza = OnixTheme(
        id = "onix-ceniza",
        name = "Ceniza",
        dark = false,
        colors = ThemeColors(
            // Claro tenue: gris medio que no encandila, con más contraste.
            background = "#C9C9C5",
            surface = "#D2D2CE",
            border = "#ABABA6",
            borderStrong = "#93938E",
            textPrimary = "#161616",
            textSecondary = "#474747",
            accent = "#8A0F14",
            accentDeep = "#5C0A0E",
            onAccent = "#E2E2E0",
            progressThumb = "#161616",
            progressFill = "#BDB1B1",
        ),
    )

    val all: List<OnixTheme> = listOf(Negro, Carbon, Ceniza, Hueso)

    fun byId(id: String?): OnixTheme = all.firstOrNull { it.id == id } ?: Negro
}
