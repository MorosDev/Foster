package dev.moros.onix.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.moros.onix.R

/**
 * Colores y medidas del reproductor predeterminado. Todo lo del reproductor lee
 * de aquí, nada escrito a mano en la pantalla: así luego puede ser parte de un tema. Siempre oscuro;
 * el fondo es la portada desenfocada ([fondoDe] queda para un fondo solo de colores).
 */
@Immutable
data class EstiloReproductor(
    /** Base oscura con la que se mezcla el color de la portada. */
    val base: Color = Color(0xFF141118),
    val tinta: Color = Color(0xFFEDEBEF),
    val tenue: Color = Color(0xFFB3AFB8),
    /** Tiempos, "Sonando desde" y el aleatorio/repetir apagados. */
    val apagado: Color = Color(0xFF8E8A93),
    val rojo: Color = Color(0xFFC8102E),
    val corazon: Color = Color(0xFFF0213F),
    /** Píldoras de herramientas: relleno y borde blancos muy tenues. */
    val pildora: Color = Color(0x12FFFFFF),
    val pildoraBorde: Color = Color(0x14FFFFFF),
    /** La raya entre la portada y la columna de herramientas (Lateral). */
    val raya: Color = Color(0x24FFFFFF),
    /** "A continuación" y la cola abierta. */
    val cola: Color = Color(0xFF19171B),
    /** Contorno de "A continuación" (que se note la orilla sobre el fondo de la portada). */
    val colaBorde: Color = Color(0x38FFFFFF),
    val asa: Color = Color(0xFF5E5A63),
    /** Circulito oscuro detrás del corazón (que se vea en cualquier portada). */
    val corazonFondo: Color = Color(0x47000000),
    /** "Ver video" sobre la portada: vidrio OSCURO con orilla clara (se ve en portadas claras y oscuras). */
    val vidrio: Color = Color(0x73000000),
    val vidrioBorde: Color = Color(0x66FFFFFF),
    /** "Ver video": transparencia cuando ya se apagó (tras unos segundos fuerte). */
    val vidrioTenue: Float = 0.72f,
    /** Fondo: la portada desenfocada (dp de desenfoque) y el velo de arriba a abajo; ligero para que se note. */
    val desenfoque: Int = 48,
    val veloArriba: Color = Color(0x33000000),
    val veloMedio: Color = Color(0x52000000),
    val veloAbajo: Color = Color(0x9E000000),
    /** Velo sobre la portada cuando se ve la letra. */
    val veloLetra: Color = Color(0xA8141118),
    // ── Medidas (dp) ──
    val margen: Int = 16,
    val cabeza: Int = 56,
    val radioPortada: Int = 12,
    /** Columna de herramientas en Lateral y su separación de la portada. */
    val columna: Int = 48,
    val separacion: Int = 8,
    val pildoraAlto: Int = 40,
    val play: Int = 72,
    val colaAlto: Int = 64,
    val radioCola: Int = 24,
    /** Barra de tiempo: grosor normal y mientras la arrastras. */
    val barra: Int = 6,
    val barraArrastre: Int = 10,
    /** Letra de los versos: Sora. */
    val fuenteLetra: FontFamily = SoraLetra,
    // ── Letra (sp) ──
    val titulo: Int = 26,
    val artista: Int = 16,
)

@OptIn(ExperimentalTextApi::class)
private fun soraVar(w: FontWeight) = Font(R.font.sora, weight = w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

/** Sora (OFL, variable): la letra de las canciones en el reproductor. */
val SoraLetra = FontFamily(
    soraVar(FontWeight.Normal),
    soraVar(FontWeight.Medium),
    soraVar(FontWeight.SemiBold),
    soraVar(FontWeight.Bold),
    soraVar(FontWeight.ExtraBold),
)

val REPRODUCTOR = EstiloReproductor()

/** Píldoras y cola con el tono de la portada: más sólidas que antes y del color de la canción. */
@Immutable
data class TonoReproductor(val pildora: Color, val pildoraBorde: Color, val cola: Color)

fun EstiloReproductor.tonoDe(color: Color?): TonoReproductor {
    if (color == null) return TonoReproductor(Color(0xB82A262E), Color(0x1FFFFFFF), cola)
    val gris = (color.red + color.green + color.blue) / 3f
    fun viva(x: Float) = (gris + (x - gris) * 1.3f).coerceIn(0f, 1f)
    val tono = Color(viva(color.red), viva(color.green), viva(color.blue))
    return TonoReproductor(
        pildora = lerp(base, tono, 0.34f).copy(alpha = 0.78f),
        pildoraBorde = lerp(tinta, tono, 0.4f).copy(alpha = 0.18f),
        cola = lerp(base, tono, 0.22f),
    )
}

/** Los cuatro tonos del fondo (brillo de arriba a la derecha y degradado de arriba a abajo). */
@Immutable
data class FondoReproductor(val brillo: Color, val arriba: Color, val medio: Color, val abajo: Color)

/**
 * El fondo con el color de la portada, como la demo: el color se aviva un poco (saturación × 1.5) y se mezcla con la
 * base oscura en cuatro proporciones. Sin color (sin portada), un gris cálido.
 */
fun EstiloReproductor.fondoDe(color: Color?): FondoReproductor {
    val c = color ?: Color(0xFF6E6658)
    val gris = (c.red + c.green + c.blue) / 3f
    fun viva(x: Float) = (gris + (x - gris) * 1.52f).coerceIn(0f, 1f)
    val tono = Color(viva(c.red), viva(c.green), viva(c.blue))
    return FondoReproductor(
        brillo = lerp(base, tono, 0.35f),
        arriba = lerp(base, tono, 0.26f),
        medio = lerp(base, tono, 0.20f),
        abajo = lerp(base, tono, 0.115f),
    )
}

/**
 * Dibuja [content] con los colores del reproductor (texto, líneas, rojo) para que las piezas compartidas (barra de
 * tiempo, botones, letra) se vean igual en cualquier tema.
 */
@Composable
fun ConEstiloDeReproductor(content: @Composable () -> Unit) {
    val actual = Onix.current
    val e = REPRODUCTOR
    val tema = remember(actual) {
        actual.copy(
            palette = actual.palette.copy(
                background = e.base,
                surface = e.cola,
                border = Color(0x33FFFFFF),
                borderStrong = Color(0x52FFFFFF),
                textPrimary = e.tinta,
                textSecondary = e.tenue,
                accent = e.rojo,
                onAccent = Color.White,
                progressThumb = e.tinta,
            ),
        )
    }
    ConTema(tema, content)
}

/** Fondo de la mini barra y la cápsula: el tono de la portada, un poco más oscuro que las píldoras, con luz en la esquina. */
@Immutable
data class TonoMini(val fondo: Color, val luz: Color)

/**
 * Como [tonoDe]: el color de la portada se aviva (×1.3) y se mezcla con la base. Fondo 16 % y luz 36 %.
 * Sin portada, gris cálido.
 */
fun EstiloReproductor.miniDe(color: Color?): TonoMini {
    if (color == null) return TonoMini(Color(0xFF221F26), Color(0xFF36323B))
    val gris = (color.red + color.green + color.blue) / 3f
    fun viva(x: Float) = (gris + (x - gris) * 1.3f).coerceIn(0f, 1f)
    val tono = Color(viva(color.red), viva(color.green), viva(color.blue))
    return TonoMini(fondo = lerp(base, tono, 0.16f), luz = lerp(base, tono, 0.36f))
}
