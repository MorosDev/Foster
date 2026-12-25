package dev.moros.onix.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import dev.moros.onix.R
import dev.moros.onix.data.Recorte
import dev.moros.onix.theme.ColoresDeLetra
import kotlin.math.ceil
import kotlin.math.floor

/** Las letras con que se pintan las escenas. No son las que elige la persona: cada escena está medida con la suya. */
internal class TiposDeEscena(context: Context) {
    private val archivo = ResourcesCompat.getFont(context, R.font.letra_archivo)
    /** Muy angosta y muy gruesa. */
    val angosta: Typeface? = ResourcesCompat.getFont(context, R.font.letra_archivo_angosta)
    val mano: Typeface? = ResourcesCompat.getFont(context, R.font.letra_gochi)
    val texto: Typeface? = ResourcesCompat.getFont(context, R.font.letra_figtree)

    fun ancha(peso: Int) = Paint(LISO).apply { typeface = archivo; fontVariationSettings = "'wght' $peso, 'wdth' 100" }
    fun deTexto(peso: Int) = android.text.TextPaint(LISO).apply { typeface = texto; fontVariationSettings = "'wght' $peso" }
}

internal const val LISO = Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG

/** Dónde está la cara en la portada (0..1) y qué tanto conviene acercarse. */
internal class MiraDeFoto(val x: Float = 0.5f, val y: Float = 0.5f, val cerca: Float = 1f)

/** Con lo que se arma una escena: la pantalla, la letra y la portada. */
internal class DatosDeEscena(
    val ancho: Int, val alto: Int, val dp: Float,
    /** Lo que ocupan la hora y los botones del celular. */
    val arriba: Float, val abajo: Float,
    val versos: List<VersoVivo>, val titulo: String,
    /** Cuadrada y que se pueda leer; null si la canción no tiene. */
    val portada: Bitmap?,
    val figura: Recorte?, val encuadre: MiraDeFoto, val colores: ColoresDeLetra, val tipos: TiposDeEscena,
    /** Todavía se está recortando a quien sale: no hay que poner la portada completa para quitarla al segundo. */
    val esperando: Boolean = false,
)

/** Una palabra (o un renglón) ya dibujada: solo su forma, para pintarla del color que toque sin volver a dibujar las letras. */
internal class Pieza(val mapa: Bitmap, val x: Float, val y: Float) {
    fun pinta(c: Canvas, dx: Float, dy: Float, p: Paint) = c.drawBitmap(mapa, x + dx, y + dy, p)
}

/**
 * Dibuja [texto] con su línea base en ([x], [base]), estirado a lo alto [estira] veces. Una letra enorme se dibuja una vez y luego solo se mueve: volver a
 * trazarla en cada cuadro es lo que trababa a los celulares sencillos.
 */
internal fun pieza(texto: String, p: Paint, x: Float, base: Float, estira: Float = 1f): Pieza {
    val caja = Rect().also { p.getTextBounds(texto, 0, texto.length, it) }
    val izq = floor(caja.left.toFloat()) - 1f
    val arriba = floor(caja.top * estira) - 1f
    val mapa = Bitmap.createBitmap((ceil(caja.right - izq) + 1).toInt().coerceAtLeast(1), (ceil(caja.bottom * estira - arriba) + 1).toInt().coerceAtLeast(1), Bitmap.Config.ALPHA_8)
    Canvas(mapa).run { translate(-izq, -arriba); scale(1f, estira); drawText(texto, 0f, 0f, p) }
    return Pieza(mapa, x + izq, base + arriba)
}

/** Pintar con una foto: lo que se dibuje con este color deja ver la portada como si llenara toda la pantalla. */
internal fun tintaDeFoto(foto: Bitmap, lado: Float, x: Float, y: Float) = BitmapShader(foto, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
    setLocalMatrix(Matrix().apply { setScale(lado / foto.width, lado / foto.height); postTranslate(x, y) })
}

/**
 * Una manera de que aparezca la letra llenando la pantalla. Se arma fuera del hilo principal (medir y dibujar todas las palabras tarda) y luego
 * [pinta] corre en cada cuadro: lo que pueda venir ya hecho, que venga hecho.
 */
internal abstract class EscenaDeLetra(protected val d: DatosDeEscena) {
    protected val w = d.ancho.toFloat()
    protected val h = d.alto.toFloat()
    protected val dp = d.dp
    protected val versos = d.versos
    val losVersos: List<VersoVivo> get() = versos

    /** De qué color van los controles y lo que queda detrás de ellos. */
    abstract val tinta: Int
    abstract val pie: Int
    /** La hora y la batería, en negro. */
    open val claraArriba: Boolean get() = false
    /** Los controles no se esconden. */
    open val controlesFijos: Boolean get() = false
    /** Ya enseña el verso escrito abajo, con todo y traducción. */
    open val traeTexto: Boolean get() = false

    /** Algo se sigue moviendo aunque la canción esté en pausa: hay que volver a dibujar. */
    var seMueve = false
        protected set

    /** [ms] = por dónde va la canción; [dt] = segundos desde el cuadro anterior. */
    abstract fun pinta(c: Canvas, ms: Long, dt: Float)

    /** Deja hecho lo que se va a ver pronto. Corre fuera del hilo principal. */
    open fun prepara(ms: Long) {}

    // El dedo. Los que regresan un momento piden que la canción brinque ahí.
    open fun apoya(x: Float, y: Float) {}
    open fun arrastra(x: Float, y: Float, dy: Float) {}
    /** Se levantó después de moverse [dy]. */
    open fun suelta(dy: Float, ms: Long): Long? = null
    /** Un toque sin moverse; null = no era para ella. */
    open fun toca(x: Float, y: Float, ms: Long): Long? = null
    open fun cancela() {}

    protected fun momento(i: Int): Long? = versos.getOrNull(i)?.let { (it.ms - 100).coerceAtLeast(0) }

    /** Cuánto de una palabra se ha cantado (0..1). */
    protected fun cantado(p: PalabraViva, ms: Long, antes: Long = 0): Float = ((ms + antes - p.ms).toFloat() / p.dura).coerceIn(0f, 1f)
}

/** Algo que va de un lado a otro: arranca rápido y se asienta suave. */
internal class Viaje(inicio: Float, private val dura: Float) {
    private var de = inicio
    var hacia = inicio
        private set
    private var va = 1f
    val quieto get() = va >= 1f
    val aqui: Float get() = de + (hacia - de) * CURVA.getInterpolation(va)

    fun ve(a: Float) { if (a != hacia) { de = aqui; hacia = a; va = 0f } }
    fun pon(a: Float) { de = a; hacia = a; va = 1f }
    fun avanza(dt: Float) { if (va < 1f) va = (va + dt / dura).coerceAtMost(1f) }

    private companion object { val CURVA = android.view.animation.PathInterpolator(0.2f, 0.75f, 0.2f, 1f) }
}

internal fun parejo(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
internal fun entre(a: Float, b: Float, k: Float): Float = a + (b - a) * k

/** Qué escena dibuja cada estilo; null = los que van dentro del reproductor. */
internal fun EstiloLetraRepro.escena(d: DatosDeEscena): EscenaDeLetra? = when (this) {
    EstiloLetraRepro.DETRAS -> LetraDetras(d)
    EstiloLetraRepro.VAHO -> LetraVaho(d)
    EstiloLetraRepro.RETRATO -> LetraRetrato(d)
    EstiloLetraRepro.ACORDEON -> LetraAcordeon(d)
    else -> null
}
