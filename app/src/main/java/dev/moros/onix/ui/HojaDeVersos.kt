package dev.moros.onix.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import dev.moros.onix.R
import dev.moros.onix.theme.ColoresDeLetra
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Las maneras de compartir unos versos. La clave se guarda: no cambiarla. */
internal enum class EstiloVersos(val clave: String, val nombre: String, val que: String) {
    SURCO("surco", "Surco", "Los versos grabados en el disco"),
    FUNDA("funda", "Funda", "El disco sale de su portada mientras suena"),
    ETIQUETA("etiqueta", "Etiqueta", "El papel de en medio del disco, de cerca"),
    SENCILLA("sencilla", "Sencilla", "El verso y nada más"),
    PORTADA("portada", "Portada", "La portada completa arriba y el verso debajo"),
    LIBRITO("librito", "Librito", "La hoja de letras: lo tuyo en tinta, lo demás tenue");

    companion object { fun de(clave: String?): EstiloVersos = entries.firstOrNull { it.clave == clave } ?: SURCO }
}

/** De qué va el fondo y de qué va la letra. */
internal class Par(val fondo: Int, val letra: Int)

/** Los colores de una hoja, sacados de la portada; todos los pares se leen porque vienen de [ColoresDeLetra]. */
internal class ColoresDeVersos(c: ColoresDeLetra) {
    val honda = Par(c.hondo.toArgb(), c.fuerte.toArgb())
    val clara = Par(c.fuerte.toArgb(), c.hondo.toArgb())
    val viva = Par(c.pared.toArgb(), c.letra.toArgb())
    val noche = Par(c.noche.toArgb(), Color.WHITE)

    companion object { val PAPEL = Par(0xFFF4F3F1.toInt(), 0xFF141414.toInt()) }
}

/** Entre qué colores se puede escoger en cada estilo. El primero es con el que sale. */
internal fun EstiloVersos.pares(c: ColoresDeVersos): List<Par> = when (this) {
    EstiloVersos.SURCO -> listOf(c.viva, c.honda)
    EstiloVersos.FUNDA, EstiloVersos.SENCILLA -> listOf(c.honda, c.clara, ColoresDeVersos.PAPEL)
    EstiloVersos.ETIQUETA -> listOf(c.clara, c.honda, ColoresDeVersos.PAPEL)
    EstiloVersos.PORTADA -> listOf(c.honda, c.noche, c.clara)
    EstiloVersos.LIBRITO -> listOf(c.clara, ColoresDeVersos.PAPEL, c.honda)
}

/** Las letras y el nombre de Foster con que se dibujan las hojas. Las letras son del diseño, no las que escogió la persona. */
internal class TiposDeVersos(private val context: Context) {
    private val gruesa = ResourcesCompat.getFont(context, R.font.letra_bricolage)
    private val texto = ResourcesCompat.getFont(context, R.font.letra_figtree)
    private val angosta: Typeface? = ResourcesCompat.getFont(context, R.font.letra_archivo_angosta)
    private val firmas = ConcurrentHashMap<Int, Bitmap>()

    /** La del verso. Cambia de forma con el tamaño: chica va más abierta. De a escalones, porque armar cada forma cuesta. */
    fun deVerso(tamano: Float): TextPaint {
        val forma = FORMAS.lastOrNull { it <= tamano } ?: FORMAS.first()
        return TextPaint(DE_LETRA).apply { typeface = gruesa; fontVariationSettings = "'opsz' $forma, 'wght' 800"; textSize = tamano }
    }
    fun deTexto(tamano: Float, peso: Int) = TextPaint(DE_LETRA).apply { typeface = texto; fontVariationSettings = "'wght' $peso"; textSize = tamano }
    fun angosta(tamano: Float) = TextPaint(DE_LETRA).apply { typeface = angosta; textSize = tamano }

    /** El nombre de Foster, solo su forma: se pinta del color que toque. */
    fun firma(alto: Int): Bitmap = firmas.getOrPut(alto) {
        val ancho = ceil(alto * FORMA_FIRMA).toInt()
        Bitmap.createBitmap(ancho, alto, Bitmap.Config.ALPHA_8).also { b ->
            ContextCompat.getDrawable(context, R.drawable.firma_foster)?.mutate()?.run { setBounds(0, 0, ancho, alto); draw(Canvas(b)) }
        }
    }

    /** Lo que se pone cuando la canción no tiene portada. */
    fun sinPortada(lado: Int, c: Par): Bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888).also { b ->
        val lienzo = Canvas(b)
        lienzo.drawColor(mezclaDe(c.fondo, c.letra, 0.16f))
        ContextCompat.getDrawable(context, R.drawable.foster_f)?.mutate()?.run {
            val alto = (lado * 0.44f).toInt()
            val ancho = (alto * intrinsicWidth / intrinsicHeight.toFloat()).toInt()
            setTint(c.letra)
            setBounds((lado - ancho) / 2, (lado - alto) / 2, (lado + ancho) / 2, (lado + alto) / 2)
            draw(lienzo)
        }
    }

    companion object {
        /** Medidas sueltas: la hoja se dibuja a varios tamaños y las palabras tienen que caer siempre en el mismo lugar. */
        const val DE_LETRA = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
        const val FORMA_FIRMA = 2490f / 1118f
        private val FORMAS = listOf(12, 18, 24, 32, 40, 50)
    }
}

/** Lo que va en la hoja: los versos escogidos (y los de alrededor, para el librito), de qué canción son y su portada. */
internal class DatosDeVersos(
    val versos: List<VersoVivo>, val cuales: IntRange, val toma: Toma, val titulo: String, val artista: String,
    /** Cuadrada y que se pueda leer; null si la canción no tiene. */
    val portada: Bitmap?, val colores: ColoresDeVersos, val tipos: TiposDeVersos,
) {
    val escogidos get() = versos.slice(cuales)
}

/**
 * Una hoja con unos versos, de [ANCHO] × [ALTO]. La imagen es la hoja al final de su toma, ya con todo escrito; el video la recorre. Se arma fuera
 * del hilo principal y deja hecho lo pesado: [pinta] corre en cada cuadro, igual en la pantalla que al hacer el video. [escala] = cuántos puntos
 * por unidad va a tener.
 */
internal abstract class HojaDeVersos(protected val d: DatosDeVersos, protected val par: Par, protected val escala: Float) {
    protected val desde = d.toma.desde
    protected val hasta = d.toma.hasta
    private val firma = d.tipos.firma((ALTO_FIRMA * escala).roundToInt().coerceAtLeast(8))
    private val deLaFirma = Paint(LISO)
    private val conFiltro = Paint(LISO)
    private val donde = RectF()

    /** [ms] = por dónde va la canción. El lienzo ya viene en unidades de la hoja. */
    abstract fun pinta(c: Canvas, ms: Long)

    /** Un dibujo que se hace una vez y luego solo se pone. */
    protected inner class Capa(val ancho: Float, val alto: Float, dibuja: (Canvas) -> Unit) {
        private val mapa = Bitmap.createBitmap((ancho * escala).roundToInt().coerceAtLeast(1), (alto * escala).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            .also { b -> Canvas(b).run { scale(escala, escala); dibuja(this) } }
        fun pon(c: Canvas, x: Float = 0f, y: Float = 0f) { donde.set(x, y, x + ancho, y + alto); c.drawBitmap(mapa, null, donde, conFiltro) }
    }

    /** La portada a [lado] unidades. De mitad en mitad: achicarla de un jalón la deja con dientes. */
    protected fun foto(lado: Float): Bitmap {
        val px = (lado * escala).roundToInt().coerceAtLeast(1)
        var b = d.portada ?: return d.tipos.sinPortada(px, d.colores.honda)
        while (b.width > px * 2) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        return if (b.width == px) b else Bitmap.createScaledBitmap(b, px, px, true)
    }
    protected fun ponFoto(c: Canvas, foto: Bitmap, x: Float, y: Float, lado: Float, esquina: Float = 0f) {
        c.save()
        if (esquina > 0) c.clipPath(Path().apply { addRoundRect(RectF(x, y, x + lado, y + lado), esquina, esquina, Path.Direction.CW) })
        c.drawBitmap(foto, null, RectF(x, y, x + lado, y + lado), conFiltro)
        c.restore()
    }

    /** El nombre de Foster a [alto], pintado de [color]. Regresa lo que ocupa de ancho. */
    protected fun firma(c: Canvas, x: Float, y: Float, alto: Float, color: Int): Float {
        val ancho = alto * TiposDeVersos.FORMA_FIRMA
        deLaFirma.color = color
        donde.set(x, y, x + ancho, y + alto)
        c.drawBitmap(firma, null, donde, deLaFirma)
        return ancho
    }

    /** Un renglón que no se sale: lo que no cabe se cambia por puntos. */
    protected inner class Renglon(texto: String, private val p: TextPaint, ancho: Float) {
        private val cabe = TextUtils.ellipsize(texto, p, ancho, TextUtils.TruncateAt.END).toString()
        fun pon(c: Canvas, x: Float, base: Float) = c.drawText(cabe, x, base, p)
    }

    /** Qué canción es, y Foster al otro lado. */
    protected inner class Credito(private val x: Float, private val y: Float, private val ancho: Float, private val color: Int, conFoto: Boolean = false) {
        private val foto = if (conFoto) foto(LADO) else null
        private val deLado = if (conFoto) LADO + 10 else 0f
        private val cabe = ancho - deLado - ALTO * TiposDeVersos.FORMA_FIRMA - 10
        private val titulo = Renglon(d.titulo, d.tipos.deTexto(14f, 700).apply { color = this@Credito.color }, cabe)
        private val artista = Renglon(d.artista, d.tipos.deTexto(12.5f, 500).apply { color = this@Credito.color; alpha = TENUE }, cabe)
        fun pon(c: Canvas) {
            foto?.let { ponFoto(c, it, x, y, LADO, 5f) }
            titulo.pon(c, x + deLado, y + 15.5f)
            artista.pon(c, x + deLado, y + 31)
            firma(c, x + ancho - ALTO * TiposDeVersos.FORMA_FIRMA, y + 3, ALTO, color)
        }
    }

    /** Los versos en un párrafo: las palabras están desde el principio, tenues, y se encienden cuando se cantan. */
    protected inner class Versos(ancho: Float, alto: Float, m: MedidaDeParrafo, color: Int) {
        private val p = parrafo(d.escogidos, ancho, alto, m) { t, s -> d.tipos.deVerso(s).measureText(t) }
        private val tinta = d.tipos.deVerso(p.tamano).apply { this.color = color }
        val alto get() = p.alto
        /** [centrado] = el ancho en que se centra cada renglón; null = todos pegados a la izquierda. */
        fun pon(c: Canvas, x: Float, y: Float, ms: Long, centrado: Float? = null) = p.renglones.forEach { r ->
            val desde = x + if (centrado != null) (centrado - r.ancho) / 2 else 0f
            r.palabras.forEach { w ->
                tinta.alpha = (255 * entre(APAGADA, 1f, cantada(w.palabra, ms))).toInt()
                c.drawText(w.palabra.texto, desde + w.x, y + r.base, tinta)
            }
        }
    }

    /** Cuánto se ha encendido una palabra (0..1). */
    protected fun cantada(p: PalabraViva, ms: Long, tarda: Float = 220f): Float = ((ms - p.ms + 50) / tarda).coerceIn(0f, 1f)

    protected fun sombra(borrosa: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; maskFilter = BlurMaskFilter(borrosa, BlurMaskFilter.Blur.NORMAL) }

    /** Un vinilo de radio [r] con centro en (0, 0). Sus surcos son círculos: para que gire basta mover lo que lleve en medio. */
    protected fun vinilo(c: Canvas, r: Float, etiqueta: Float, paso: Float = 1.5f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF0E0D0E.toInt()
        c.drawCircle(0f, 0f, r - 1, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 0.6f
        var x = r - 6
        while (x > etiqueta) {
            p.color = blanco(0.035f + 0.05f * ((x * 7.3f).toInt() % 5) / 5)
            c.drawCircle(0f, 0f, x, p)
            x -= paso
        }
        p.strokeWidth = 1f
        p.color = blanco(0.18f)
        c.drawCircle(0f, 0f, r - 1.5f, p)
        // El brillo no gira con el disco: es la luz del cuarto.
        c.save()
        c.rotate(-57.3f)
        p.style = Paint.Style.STROKE
        p.strokeWidth = r - 1 - etiqueta
        p.color = Color.WHITE
        p.shader = SweepGradient(0f, 0f, intArrayOf(blanco(0f), blanco(0.2f), blanco(0f), blanco(0f), blanco(0.16f), blanco(0f), blanco(0f)), floatArrayOf(0f, 0.08f, 0.16f, 0.5f, 0.58f, 0.67f, 1f))
        c.drawCircle(0f, 0f, (r - 1 + etiqueta) / 2, p)
        c.restore()
    }

    protected companion object {
        const val APAGADA = 0.24f
        const val TENUE = 184
        private const val ALTO_FIRMA = 38f
        private const val ALTO = 30f
        private const val LADO = 36f
        fun blanco(alfa: Float) = ((255 * alfa).roundToInt() shl 24) or 0xFFFFFF
        fun negro(alfa: Float) = (255 * alfa).roundToInt() shl 24
    }
}

internal const val ANCHO_HOJA = 360f
internal const val ALTO_HOJA = 640f

internal fun EstiloVersos.hoja(d: DatosDeVersos, color: Int, escala: Float): HojaDeVersos {
    val par = pares(d.colores).let { it[color.mod(it.size)] }
    return when (this) {
        EstiloVersos.SURCO -> HojaSurco(d, par, escala)
        EstiloVersos.FUNDA -> HojaFunda(d, par, escala)
        EstiloVersos.ETIQUETA -> HojaEtiqueta(d, par, escala)
        EstiloVersos.SENCILLA -> HojaSencilla(d, par, escala)
        EstiloVersos.PORTADA -> HojaPortada(d, par, escala)
        EstiloVersos.LIBRITO -> HojaLibrito(d, par, escala)
    }
}

/** La hoja en [ms] ya hecha imagen, a la escala con que se armó. */
internal fun HojaDeVersos.imagen(escala: Float, ms: Long): Bitmap =
    Bitmap.createBitmap((ANCHO_HOJA * escala).roundToInt(), (ALTO_HOJA * escala).roundToInt(), Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).run { scale(escala, escala); pinta(this, ms) }
    }
