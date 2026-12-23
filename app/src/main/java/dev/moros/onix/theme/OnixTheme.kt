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
    val caracter: CaracterTema = CaracterTema(),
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
    /** Un disco que se gira con el dedo y su aguja en lugar de la barra de tiempo. */
    VINILO("Vinilo"),
}

/**
 * Los diez papeles de color de un tema. Cada pantalla pide un PAPEL ("lo tenue", "la tarjeta"), nunca un color: así un
 * tema nuevo es solo llenar esta ficha.
 */
@Serializable
data class ThemeColors(
    /** La pantalla. */
    val background: String,
    /** Tarjetas y píldoras. */
    val surface: String,
    /** Lo que va encima de todo: hojas, menús, mini reproductor. */
    val raised: String,
    /** Orillas, separadores y rieles. */
    val border: String,
    val textPrimary: String,
    val textSecondary: String,
    /** Play y lo elegido. */
    val principal: String,
    val onPrincipal: String,
    /** Lo prendido, el avance y "aquí estás". Un tema sin acento repite aquí su texto. */
    val accent: String,
    val onAccent: String,
)

/** Con qué se despega una tarjeta del fondo. */
@Serializable
enum class Separacion {
    /** Una línea en la orilla: en negro puro el relleno no se distingue. */
    LINEA,
    /** Solo su color. */
    RELLENO,
    /** Metida en el papel, con la sombra por dentro. */
    HUNDIDO,
    /** Flotando, con sombra suave. */
    SOMBRA,
}

/** Lo que hace a un tema distinto además de sus colores. */
@Serializable
data class CaracterTema(
    val separacion: Separacion = Separacion.RELLENO,
    /** Qué tanto ilumina la portada la parte de arriba del Inicio (0..1). */
    val luz: Float = 0.55f,
    /** Grano de papel encima de la pantalla (0 = liso). */
    val grano: Float = 0f,
    /** Los colores ya salen de la portada que suena: el reproductor los usa tal cual en vez de teñir los suyos. */
    val deLaPortada: Boolean = false,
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

/**
 * Temas que vienen con la app. Los `id` y los nombres de las propiedades son los de siempre aunque el tema cambie de
 * cara: el elegido se guarda por su id.
 */
object BuiltInThemes {
    /** Negro puro (en pantallas AMOLED el fondo se apaga). Sin acento: solo blanco, y el color lo ponen las portadas. */
    val Negro = OnixTheme(
        id = "onix-negro",
        name = "Ónix",
        dark = true,
        colors = ThemeColors(
            background = "#000000",
            surface = "#0B0B0D",
            raised = "#17171A",
            border = "#2A2A2F",
            textPrimary = "#ECEAEF",
            textSecondary = "#9B98A1",
            principal = "#ECEAEF",
            onPrincipal = "#000000",
            accent = "#ECEAEF",
            onAccent = "#000000",
        ),
        caracter = CaracterTema(Separacion.LINEA, luz = 0.7f),
    )

    /** El de fábrica: entre negro y gris, un tono que no se robe la atención. */
    val Carbon = OnixTheme(
        id = "onix-carbon",
        name = "Carbón",
        dark = true,
        colors = ThemeColors(
            background = "#151417",
            surface = "#1D1C20",
            raised = "#26252A",
            border = "#2A292E",
            textPrimary = "#F2F1F4",
            textSecondary = "#9C99A2",
            principal = "#EDEBEF",
            onPrincipal = "#151417",
            accent = "#EBA53C",
            onAccent = "#1B1408",
        ),
        caracter = CaracterTema(Separacion.RELLENO, luz = 0.55f, grano = 0.06f),
    )

    /** Papel gris con tinta negra: claro sin encandilar. */
    val Ceniza = OnixTheme(
        id = "onix-ceniza",
        name = "Ceniza",
        dark = false,
        colors = ThemeColors(
            background = "#C7C7C8",
            surface = "#BBBBBC",
            raised = "#D7D7D8",
            border = "#A3A4A5",
            textPrimary = "#121213",
            textSecondary = "#414244",
            principal = "#121213",
            onPrincipal = "#E9EAEA",
            accent = "#8A0F14",
            onAccent = "#FFFFFF",
        ),
        caracter = CaracterTema(Separacion.HUNDIDO, luz = 0.38f, grano = 0.12f),
    )

    /** Claro y frío, con tarjetas blancas que flotan. */
    val Hueso = OnixTheme(
        id = "onix-hueso",
        name = "Niebla",
        dark = false,
        colors = ThemeColors(
            background = "#EEF0F3",
            surface = "#FFFFFF",
            raised = "#FFFFFF",
            border = "#D5DAE0",
            textPrimary = "#15181C",
            textSecondary = "#59606A",
            principal = "#15181C",
            onPrincipal = "#FFFFFF",
            accent = "#1F5C99",
            onAccent = "#FFFFFF",
        ),
        caracter = CaracterTema(Separacion.SOMBRA, luz = 0.42f),
    )

    val all: List<OnixTheme> = listOf(Negro, Carbon, Ceniza, Hueso)

    /** Quien nunca ha elegido ve Carbón: es el que la app ya mostraba en sus pantallas. */
    fun byId(id: String?): OnixTheme = all.firstOrNull { it.id == id } ?: Carbon
}
