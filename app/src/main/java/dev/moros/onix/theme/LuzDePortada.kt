package dev.moros.onix.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * El color de una portada como luz de fondo. Todo sale de la portada en poquitos puntos (ARGB, un cuadro): es lo único que se alcanza a ver
 * de algo tan borroso, y así se calcula una vez por canción y no cuesta nada al dibujar.
 */

private fun suave(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
private fun entre(a: Float, b: Float, k: Float) = a + (b - a) * k

/** El color más vivo de una portada, para pintarlo con la luz que haga falta. */
@Immutable
class TonoDePortada internal constructor(private val tinte: Tinte, private val enTotal: Float) {
    /** No hay ningún color: lo que se pinte sale gris grafito. */
    val gris get() = tinte.viveza < 0.022f

    /** Con luz [luz] y a lo más [viveza]. Una manchita de color en una foto casi gris no la pinta entera: cuenta cuánto color hay en total. */
    fun con(luz: Float, viveza: Float): Color {
        val v = if (gris) min(0.014f, tinte.viveza) else minOf(viveza, tinte.viveza * 1.6f, 0.008f + enTotal * 1.7f)
        return Tinte(luz, v, tinte.tono).color()
    }

    /** Como [con], para algo hondo de un solo color: un amarillo muy oscuro se vuelve olivo y a ese le toca menos. */
    fun hondo(luz: Float, viveza: Float): Color = con(luz, viveza * (1f - 0.62f * exp(-((grados(tinte.tono) - 98f) / 30f).pow(2))))
}

private fun grados(tono: Float) = tono * 180f / PI.toFloat()

fun tonoDePortada(px: IntArray): TonoDePortada {
    // Se juntan los puntos por color y gana el grupo que más tiene, no el que más ocupa.
    val grupos = Array(12) { FloatArray(4) }
    var luz = 0f
    var total = 0f
    for (p in px) {
        val t = Tinte.de(p)
        luz += t.luz
        total += t.viveza
        val g = grupos[((t.tono / PI.toFloat() + 1f) * 6f).toInt().coerceIn(0, 11)]
        val peso = t.viveza * t.viveza
        g[0] += t.luz * peso
        g[1] += t.viveza * cos(t.tono) * peso
        g[2] += t.viveza * sin(t.tono) * peso
        g[3] += peso
    }
    val n = px.size.coerceAtLeast(1)
    val g = grupos.maxBy { it[3] }
    val tinte = if (g[3] <= 1e-9f) Tinte(luz / n, 0f, 0f) else Tinte(g[0] / g[3], hypot(g[1], g[2]) / g[3], atan2(g[2], g[1]))
    return TonoDePortada(tinte, total / n)
}

/** Cuánto más grande que la pantalla se dibuja el fondo del reproductor: al desenfocarse, sus orillas se transparentan. */
const val HOLGURA_DEL_FONDO = 1.2f

/** Lo más oscuro que puede quedar el fondo del reproductor: luz y viveza. */
@Immutable
data class LuzMinima(val luz: Float, val viveza: Float)

/** El fondo del reproductor para una portada: los mismos puntos, ya con su velo, y lo que hace falta para que ella no se pierda. */
@Immutable
class FondoDePortada(
    val puntos: IntArray,
    /** 0 = se ve bien como es; 1 = es casi negra y toda la luz se la puso Foster. */
    val falta: Float,
    /** Qué tan claro quedó donde hay letras (0..1): lo tenue tiene que ir más marcado. */
    val claro: Float,
    /** La luz suave detrás de la portada (transparente si no la necesita). */
    val halo: Color,
    /** Qué tanto se marca su orilla (0 = nada). */
    val orilla: Float,
    /** El color de la portada con la luz mínima, para la cola. */
    val piso: Color,
)

/** Qué tan clara es en promedio (0 = negra, 1 = blanca). */
private fun claridadDe(px: IntArray): Float =
    px.fold(0f) { a, c -> a + (0.2126f * (c shr 16 and 255) + 0.7152f * (c shr 8 and 255) + 0.0722f * (c and 255)) / 255f } / px.size.coerceAtLeast(1)

/**
 * La portada ([px], un cuadro de puntos) hundida bajo el velo de este estilo, como siempre, con dos topes: ni tan negra que la portada se pierda en
 * ella ([EstiloReproductor.luzMinima]) ni tan clara que tape las letras. A las que ya se ven bien casi no las toca.
 *
 * [velo] = cuánto negro lleva a cada altura (0..1); null = el del reproductor. [conVelo] false = se regresa sin él, para quien lo pinta aparte.
 */
fun EstiloReproductor.fondoDe(px: IntArray, conVelo: Boolean = true, velo: ((Float) -> Float)? = null): FondoDePortada {
    val n = sqrt(px.size.toFloat()).toInt()
    val tono = tonoDePortada(px)
    // Con una portada muy clara, el velo carga más.
    val mas = ((claridadDe(px) - 0.35f) / 0.4f).coerceIn(0f, 1f) * 0.3f
    fun cuanto(y: Float): Float {
        if (velo != null) return velo(y).let { if (it == 0f) 0f else (it + mas).coerceAtMost(0.9f) }
        // El fondo se dibuja un poco más grande que la pantalla.
        val f = (0.5f + (y - 0.5f) * HOLGURA_DEL_FONDO).coerceIn(0f, 1f)
        return ((if (f < 0.5f) entre(veloArriba.alpha, veloMedio.alpha, f * 2f) else entre(veloMedio.alpha, veloAbajo.alpha, f * 2f - 1f)) + mas).coerceAtMost(0.9f)
    }
    val queda = FloatArray(n) { 1f - cuanto((it + 0.5f) / n) }
    val hundida = IntArray(px.size) { i ->
        val k = queda[i / n]
        val p = px[i]
        argb((p shr 16 and 255) * k, (p shr 8 and 255) * k, (p and 255) * k)
    }
    val falta = suave((hundida.fold(0f) { a, p -> a + ((0.3f - Tinte.de(p).luz) / 0.3f).coerceIn(0f, 1f) } / px.size - 0.12f) / 0.55f)
    val pone = suave((falta - 0.05f) / 0.15f)
    val centro = tono.con(luzMinima.luz, luzMinima.viveza).toArgb()
    val orillas = tono.con(luzMinima.luz * 0.74f, luzMinima.viveza * 0.85f).toArgb()
    val luces = FloatArray(px.size)
    for (i in hundida.indices) {
        val x = (i % n + 0.5f) / n - 0.5f
        val y = (i / n + 0.5f) / n
        val r = suave(hypot(x * 0.8f, (y - 0.3f) / 0.75f))
        var p = hundida[i]
        if (pone > 0f) {
            fun canal(corre: Int): Float {
                val era = (p shr corre and 255).toFloat()
                return entre(era, max(era, entre((centro shr corre and 255).toFloat(), (orillas shr corre and 255).toFloat(), r)), pone)
            }
            p = argb(canal(16), canal(8), canal(0))
        }
        val t = Tinte.de(p)
        luces[i] = t.luz
        if (t.luz > TECHO) {
            val l = TECHO + RODILLA * (1f - exp(-(t.luz - TECHO) / 0.12f))
            p = t.con(l, t.viveza * l / t.luz * 1.06f).color().toArgb()
            luces[i] = l
        }
        if (!conVelo) {
            val k = queda[i / n]
            p = argb((p shr 16 and 255) / k, (p shr 8 and 255) / k, (p and 255) / k)
        }
        hundida[i] = p
    }
    luces.sort()
    return FondoDePortada(
        hundida, falta,
        claro = suave((luces[(luces.size * 0.95f).toInt()] - 0.28f) / 0.12f),
        halo = tono.con(0.66f, luzMinima.viveza * 1.5f).copy(alpha = 0.44f * falta),
        orilla = 0.17f * falta,
        piso = tono.con(luzMinima.luz * 0.92f, luzMinima.viveza * 0.8f),
    )
}

/** [this], tenue, para escribir directo sobre la portada borrosa: si quedó clara, más marcado. */
fun Color.sobreFondo(fondo: FondoDePortada?): Color = if (fondo == null) this else lerp(this, TENUE_SOBRE_CLARO.copy(alpha = alpha), fondo.claro)

private val TENUE_SOBRE_CLARO = Color(0xFFDEDEE0)

/** De aquí para arriba el fondo del reproductor ya no sube parejo: se aplana hasta [RODILLA] más. */
private const val TECHO = 0.4f
private const val RODILLA = 0.07f

private fun argb(r: Float, g: Float, b: Float): Int =
    (0xFF shl 24) or ((r + 0.5f).toInt().coerceIn(0, 255) shl 16) or ((g + 0.5f).toInt().coerceIn(0, 255) shl 8) or (b + 0.5f).toInt().coerceIn(0, 255)

/** Qué tanto color lleva la luz de una portada sobre una pantalla clara: de lo más hondo a lo más claro, el tope de viveza y cuánto se le sube. */
enum class LuzClara(internal val honda: Float, internal val alta: Float, internal val tope: Float, internal val sube: Float) {
    /** Detrás de letras. */
    PANTALLA(0.86f, 0.95f, 0.072f, 1.5f),
    /** Detrás de portadas: aguanta más. */
    ABANICO(0.79f, 0.925f, 0.1f, 1.9f),
}

/**
 * La portada como luz sobre una pantalla clara. Mezclarla con blanco la dejaba gris, porque con ella se revuelve también su negro: aquí cada punto
 * conserva su color, se le sube la luz y se le pone un tope para que no quede un rojo entero de fondo. Lo negro y lo blanco toman el color de lo que
 * tienen junto. [papel] = el fondo de la pantalla donde va.
 */
fun luzClara(px: IntArray, nivel: LuzClara, papel: Color = Color(0xFFEEF0F3)): IntArray {
    val n = sqrt(px.size.toFloat()).toInt()
    // Medida sobre un papel casi blanco; en uno más gris baja con él, para que siga siendo un color y no una mancha de luz.
    val baja = 1f - (1f - min(1f, Tinte.de(papel.toArgb()).luz / 0.955f)) * 0.7f
    val t = px.map(Tinte::de)
    val gris = tonoDePortada(px).gris
    val lejos = n / 4
    val cerca = Array(2 * lejos + 1) { v -> FloatArray(2 * lejos + 1) { u -> exp(-((u - lejos).toFloat().pow(2) + (v - lejos).toFloat().pow(2)) / (n * n * 0.035f)) } }
    return IntArray(px.size) { i ->
        var luz = 0f; var pesaLuz = 0f
        var a = 0f; var b = 0f; var pesa = 0f
        for (v in -lejos..lejos) for (u in -lejos..lejos) {
            val p = t[(i / n + v).coerceIn(0, n - 1) * n + (i % n + u).coerceIn(0, n - 1)]
            val e = cerca[v + lejos][u + lejos]
            val z = e * (p.viveza.pow(1.5f) + 1e-5f)
            luz += p.luz * e; pesaLuz += e
            a += p.viveza * cos(p.tono) * z; b += p.viveza * sin(p.tono) * z; pesa += z
        }
        a /= pesa; b /= pesa
        val tono = atan2(b, a)
        // Los verdes claros se ven fosforescentes mucho antes que los demás colores.
        val calma = 1f - 0.42f * exp(-((grados(tono) - 155f) / 38f).pow(2))
        val viveza = if (gris) 0.006f else min(nivel.tope, hypot(a, b) * nivel.sube) * calma
        Tinte(entre(nivel.honda, nivel.alta, suave(luz / pesaLuz)) * baja, viveza, tono).color().toArgb()
    }
}

/** El color de la portada de enfrente detrás de las cartas de Explorar: más luz donde van ellas que en las orillas. */
@Immutable
data class LuzDeCartas(val arriba: Color, val centro: Color, val abajo: Color)

/** Siempre la pone la portada: una en blanco y negro da gris, no el vino. [tono] null = todavía no llega. */
fun luzDeCartas(tono: TonoDePortada?, oscuro: Boolean): LuzDeCartas {
    if (tono == null) return tintasDeInicio(null, oscuro).let { LuzDeCartas(it.cabeza, it.cabeza, it.cabeza) }
    return if (oscuro) LuzDeCartas(tono.hondo(0.31f, 0.11f), tono.hondo(0.42f, 0.15f), tono.hondo(0.29f, 0.10f))
    else LuzDeCartas(tono.con(0.88f, 0.055f), tono.con(0.82f, 0.09f), tono.con(0.88f, 0.055f))
}
