package dev.moros.onix.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.moros.onix.R

/**
 * Colores y medidas del reproductor, la cola y los reproductores chicos. El fondo SIEMPRE sale de la portada, hundida bajo un velo negro, también
 * cuando la app es clara: ahí es donde la canción se ve de su color. El único claro ([claro]) es Galería.
 */
@Immutable
data class EstiloReproductor(
    val claro: Boolean = false,
    /** Con lo que se mezcla el color de la portada. */
    val base: Color = Color(0xFF0A0A0A),
    val tinta: Color = Color(0xFFECECEC),
    val tenue: Color = Color(0xFFB1B1B1),
    /** Tiempos, "Sonando desde" y el aleatorio/repetir apagados. */
    val apagado: Color = Color(0xFF8C8C8C),
    val rojo: Color = Color(0xFFC8102E),
    val corazon: Color = Color(0xFFF0213F),
    /** La raya entre la portada y la columna de herramientas (Lateral). */
    val raya: Color = Color(0x24FFFFFF),
    /** "A continuación" y la cola abierta. */
    val cola: Color = Color(0xFF141414),
    /** Píldoras cuando no hay portada de donde tomar el color. */
    val pildora: Color = Color(0xB8262626),
    /** Contorno de "A continuación" (que se note la orilla sobre el fondo de la portada). */
    val colaBorde: Color = Color(0x38FFFFFF),
    val asa: Color = Color(0xFF5C5C5C),
    /** "Ver video" sobre la portada: vidrio con orilla (se ve en portadas claras y oscuras). */
    val vidrio: Color = Color(0x73000000),
    val vidrioBorde: Color = Color(0x66FFFFFF),
    /** "Ver video": transparencia cuando ya se apagó (tras unos segundos fuerte). */
    val vidrioTenue: Float = 0.72f,
    /** Fondo: la portada desenfocada (dp de desenfoque) y el velo de arriba a abajo; ligero para que se note. */
    val desenfoque: Int = 48,
    val veloArriba: Color = Color(0x33000000),
    val veloMedio: Color = Color(0x52000000),
    val veloAbajo: Color = Color(0x9E000000),
    /** Lo más oscuro que puede quedar el fondo: con una portada casi negra, ella se perdería en él. */
    val luzMinima: LuzMinima = LuzMinima(0.34f, 0.08f),
    /** Velo sobre la portada cuando se ve la letra. */
    val veloLetra: Color = Color(0xA80A0A0A),
    /** El mini reproductor: con qué se mezcla el color de la portada y cómo se ve sin portada. */
    val miniBase: Color = Color(0xFF0A0A0A),
    val miniSinPortada: TonoMini = TonoMini(Color(0xFF1C1C1C), Color(0xFF313131)),
    /** Lo que se ve detrás de una portada mientras carga. */
    val hueco: Color = Color(0xFF262626),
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
    // ── Letra (sp) ──
    val titulo: Int = 26,
    val artista: Int = 16,
    /** Un título largo baja a este tamaño para caber en dos renglones. */
    val tituloLargo: Int = titulo,
    val pesoTitulo: FontWeight = FontWeight.Bold,
    /** El tema ya trae el color de la canción: la cola y las píldoras lo usan tal cual en vez de teñirse otra vez. */
    val deLaPortada: Boolean = false,
    /** El play dentro de un círculo claro. */
    val playRedondo: Boolean = false,
    /** Va sobre una pantalla clara: el mini reproductor lleva más luz. */
    val sobreClaro: Boolean = false,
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

private val OSCURO = EstiloReproductor()
private val SOBRE_CLARO = OSCURO.copy(sobreClaro = true, miniSinPortada = TonoMini(Color(0xFF2A2A2A), Color(0xFF3D3D3D)))

fun BaseDeTema.reproductor(): EstiloReproductor {
    val c = colores
    return when {
        papel -> EstiloReproductor(
            claro = true,
            base = c.background,
            tinta = c.textPrimary,
            tenue = lerp(c.textSecondary, c.textPrimary, 0.35f),
            apagado = c.textSecondary.copy(alpha = 0.8f),
            rojo = corazonDe(this),
            corazon = corazonDe(this),
            raya = c.textPrimary.copy(alpha = 0.16f),
            cola = c.raised,
            pildora = c.raised.copy(alpha = 0.78f),
            colaBorde = c.textPrimary.copy(alpha = 0.14f),
            asa = c.textSecondary.copy(alpha = 0.6f),
            vidrio = c.raised.copy(alpha = 0.82f),
            vidrioBorde = c.textPrimary.copy(alpha = 0.16f),
            vidrioTenue = 0.86f,
            veloArriba = c.background.copy(alpha = 0.20f),
            veloMedio = c.background.copy(alpha = 0.10f),
            veloAbajo = c.background.copy(alpha = 0.50f),
            veloLetra = c.background.copy(alpha = 0.80f),
            miniBase = c.raised,
            miniSinPortada = TonoMini(c.raised, c.raised),
            hueco = c.border,
        )
        !oscuro || sobreClaro -> SOBRE_CLARO
        caracter.deLaPortada -> OSCURO.copy(
            base = c.background,
            tinta = c.textPrimary,
            tenue = c.textSecondary,
            apagado = lerp(c.textSecondary, c.background, 0.3f),
            cola = c.surface,
            pildora = c.surface,
            hueco = c.surface,
            veloLetra = c.background.copy(alpha = 0.86f),
            miniBase = c.background,
            miniSinPortada = TonoMini(c.surface, c.raised),
            deLaPortada = true,
            play = 80,
            playRedondo = true,
            titulo = 36,
            tituloLargo = 28,
            artista = 17,
            pesoTitulo = FontWeight.ExtraBold,
        )
        // En negro puro el reproductor también baja hasta el negro.
        c.background == Color.Black -> OSCURO.copy(
            base = Color(0xFF050505),
            cola = Color(0xFF0E0E0E),
            veloMedio = Color(0x80000000),
            veloAbajo = Color(0xD9000000),
            miniBase = Color(0xFF080808),
            luzMinima = LuzMinima(0.265f, 0.06f),
        )
        else -> OSCURO
    }
}

/** El estilo del reproductor en el tema de la app. */
val Onix.reproductor: EstiloReproductor
    @Composable get() {
        val base = current.base
        return remember(base) { base.reproductor() }
    }

/** Píldoras y cola con el tono de la portada: más sólidas que el fondo y del color de la canción. */
@Immutable
data class TonoReproductor(val pildora: Color, val pildoraBorde: Color, val cola: Color)

/** El color de la portada un poco más vivo. */
fun vivo(color: Color): Color {
    val gris = (color.red + color.green + color.blue) / 3f
    fun viva(x: Float) = (gris + (x - gris) * 1.3f).coerceIn(0f, 1f)
    return Color(viva(color.red), viva(color.green), viva(color.blue))
}

/** [fondo] = el que se está viendo: si Foster lo tuvo que aclarar, las píldoras y la cola suben con él. */
fun EstiloReproductor.tonoDe(color: Color?, fondo: FondoDePortada? = null): TonoReproductor {
    val suyo = if (color == null || deLaPortada) TonoReproductor(pildora, tinta.copy(alpha = 0.12f), cola) else {
        val tono = vivo(color)
        TonoReproductor(
            pildora = lerp(base, tono, 0.34f).copy(alpha = 0.78f),
            pildoraBorde = lerp(tinta, tono, 0.4f).copy(alpha = 0.18f),
            cola = lerp(base, tono, 0.22f),
        )
    }
    if (fondo == null || fondo.falta <= 0f || deLaPortada || claro) return suyo
    return suyo.copy(pildora = lerp(suyo.pildora, tinta.copy(alpha = 0.12f), fondo.falta), cola = lerp(suyo.cola, fondo.piso, fondo.falta))
}

/**
 * Dibuja [content] con los colores del reproductor para que las piezas compartidas (barra de tiempo, botones, letra) se
 * vean igual que él. Con la app clara, van en carbón. [siempreOscuro]: en carbón también con otro tema oscuro, para lo que tiene su propia
 * escena (Rolo). [propia]: los colores de un diseño que no usa los del tema.
 */
@Composable
fun ConEstiloDeReproductor(siempreOscuro: Boolean = false, propia: BaseDeTema? = null, content: @Composable () -> Unit) {
    val actual = Onix.current
    val tema = remember(actual, siempreOscuro, propia) {
        val base = if (siempreOscuro) CARBON else propia ?: if (actual.base.oscuro) actual.base else CARBON
        val e = base.reproductor()
        actual.copy(
            base = base,
            palette = base.colores.copy(
                background = e.base,
                surface = e.cola,
                border = e.tinta.copy(alpha = 0.2f),
                borderStrong = e.tinta.copy(alpha = 0.32f),
                textPrimary = e.tinta,
                textSecondary = e.tenue,
                principal = e.tinta,
                onPrincipal = e.base,
                accent = e.rojo,
                onAccent = Color.White,
            ),
        )
    }
    ConTema(tema, content)
}

/** Fondo de la mini barra y la cápsula: el tono de la portada, con luz en la esquina. */
@Immutable
data class TonoMini(val fondo: Color, val luz: Color)

fun EstiloReproductor.miniDe(color: Color?): TonoMini {
    if (color == null || deLaPortada) return miniSinPortada
    if (sobreClaro) return tonoDePortada(intArrayOf(color.toArgb())).let { TonoMini(fondo = it.hondo(0.28f, 0.066f), luz = it.hondo(0.36f, 0.085f)) }
    val tono = vivo(color)
    return TonoMini(fondo = lerp(miniBase, tono, 0.16f), luz = lerp(miniBase, tono, 0.36f))
}
