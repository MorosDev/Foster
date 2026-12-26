package dev.moros.onix.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.SpannableString
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Retrato: toda la letra de la canción, apretada, forma la portada. Empieza en gris y cada palabra que se canta toma su pedazo de foto: la portada es la
 * barra de avance. Abajo va el verso en grande para leerlo. Pasarle el dedo enseña el verso que tocas; tocarlo brinca ahí.
 *
 * Entra desde la portada: ahí mismo se deshace en palabras y cada una viaja a su lugar.
 */
internal class LetraRetrato(d: DatosDeEscena) : EscenaDeLetra(d) {
    private class Palabra(val texto: String, val verso: Int, val de: PalabraViva) {
        var ancho = 0f; var x = 0f; var renglon = 0
        /** Cuánto se tarda en salir y hacia dónde se desvía al viajar: todas a la vez y derechitas parecerían una sola imagen. */
        var tarda = 0f; var haciaX = 0f; var haciaY = 0f
    }
    private class Renglon { val palabras = ArrayList<Palabra>(); var ancho = 0f; var estira = 1f }

    override val tinta = 0xFFFFFFFF.toInt()
    override val pie = d.colores.noche.toArgb()
    override val controlesFijos = true
    override val traeTexto = true

    private val x0 = 16 * dp
    // Debajo de los botones de arriba: aquí no se esconden y taparían la foto.
    private val y0 = d.arriba + 64 * dp
    private val ancho = w - 32 * dp
    /** Lo de abajo: el verso y los controles. */
    private val alto = h - y0 - d.abajo - ALTO_ABAJO * dp

    private val palabras = versos.flatMapIndexed { i, v -> v.palabras.map { Palabra(it.texto.uppercase().replace(",", ""), i, it) } }
    private val renglones = ArrayList<Renglon>()
    private val deAlto: Float
    /** Las palabras se midieron a 100; en su renglón van al tamaño de todas. */
    private val escala: Float

    private val fondo = Paint().apply { color = pie }
    private val foto = Paint(LISO)
    /** La portada en su recuadro y las letras: con la foto por dentro y solo su forma. */
    private val cuadro: Bitmap?
    private val conFoto: Bitmap
    private val forma: Bitmap
    /** El cuadro completo de la portada dentro del retrato: de ahí se sabe qué pedazo de foto es cada palabra. */
    private val enRetrato: RectF
    private val blanco = Paint(LISO).apply { typeface = d.tipos.ancha(800).typeface; color = 0xFFFFFFFF.toInt() }
    private val apagado = Paint(LISO).apply { color = 0x24FFFFFF }
    private val suelta = Paint(LISO)
    private val de = Rect()
    private val a = RectF()

    private val leer: TextPaint = d.tipos.deTexto(700).apply { textSize = 22 * dp; color = 0xFFFFFFFF.toInt() }
    private val chico: TextPaint = d.tipos.deTexto(500).apply { textSize = 15 * dp; color = 0xB3FFFFFF.toInt() }
    private var leyendo: Triple<Int, Int, StaticLayout>? = null
    private var debajo: Pair<Int, StaticLayout>? = null

    init {
        val p = d.tipos.ancha(800).apply { textSize = 100f; color = 0xFFFFFFFF.toInt() }
        val esp = 22f
        var todo = 0f
        val azar = Random(9)
        for (q in palabras) {
            q.ancho = p.measureText(q.texto)
            todo += q.ancho + esp
            q.tarda = azar.nextFloat() * 0.18f
            q.haciaX = (azar.nextFloat() - 0.5f) * 56 * dp
            q.haciaY = (azar.nextFloat() - 0.5f) * 56 * dp
        }
        // El tamaño con que todo cabe justo en el recuadro; luego se ajusta porque los renglones nunca salen parejos.
        var s = if (todo > 0f) sqrt(ancho * alto / (0.76f * todo / 100f)).coerceAtMost(alto * 0.4f) else 20 * dp
        fun arma() {
            renglones.clear()
            for (q in palabras) {
                val a = q.ancho * s / 100f
                val e = esp * s / 100f
                var r = renglones.lastOrNull()
                if (r == null || r.ancho + e + a > ancho * 1.03f) r = Renglon().also { renglones += it; q.x = 0f } else q.x = r.ancho + e
                r.ancho = q.x + a
                q.renglon = renglones.lastIndex
                r.palabras += q
            }
        }
        arma()
        while (renglones.size * s * 0.73f > alto && s > 3f) { s *= 0.985f; arma() }
        escala = s / 100f
        deAlto = if (renglones.isEmpty()) alto else min(alto / renglones.size, s * 1.1f)
        for (r in renglones) r.estira = if (r !== renglones.last() || r.ancho > ancho * 0.7f) ancho / r.ancho else 1f

        val an = ancho.toInt().coerceAtLeast(1)
        val al = alto.toInt().coerceAtLeast(1)
        val lado = max(alto * d.encuadre.cerca, ancho)
        val fx = (ancho / 2 - d.encuadre.x * lado).coerceIn(ancho - lado, 0f)
        val fy = (alto * 0.46f - d.encuadre.y * lado).coerceIn(alto - lado, 0f)
        enRetrato = RectF(x0 + fx, y0 + fy, x0 + fx + lado, y0 + fy + lado)
        blanco.textSize = s
        cuadro = d.portada?.let { f ->
            Bitmap.createBitmap(an, al, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(f, null, RectF(fx, fy, fx + lado, fy + lado), Paint(LISO)) }
        }
        forma = Bitmap.createBitmap(an, al, Bitmap.Config.ALPHA_8)
        Canvas(forma).run {
            p.textSize = s
            renglones.forEachIndexed { n, r ->
                save()
                translate(0f, (n + 0.95f) * deAlto)
                scale(r.estira, 1f)
                for (q in r.palabras) drawText(q.texto, q.x, 0f, p)
                restore()
            }
        }
        // Primero las letras y luego la foto solo donde hay letras: al revés no recorta, porque una imagen de pura forma cuenta como «dónde pintar».
        conFoto = Bitmap.createBitmap(an, al, Bitmap.Config.ARGB_8888)
        val clara = cuadro?.copy(Bitmap.Config.ARGB_8888, true)?.also { b ->
            // Más clara que la portada: con puras letras, lo oscuro de una cara se perdía.
            Canvas(b).run {
                drawBitmap(cuadro, 0f, 0f, Paint().apply { alpha = 191; xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) })
                drawColor(0xFF3C3C3C.toInt(), PorterDuff.Mode.LIGHTEN)
            }
        }
        Canvas(conFoto).run {
            drawBitmap(forma, 0f, 0f, Paint().apply { color = d.colores.fuerte.toArgb() })
            if (clara != null) drawBitmap(clara, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
        }
        clara?.recycle()
    }

    /** La última palabra que ya se cantó o se está cantando. */
    private fun hasta(ms: Long): Palabra? {
        var a = 0
        var b = palabras.size
        while (a < b) { val m = (a + b) / 2; if (palabras[m].de.ms <= ms) a = m + 1 else b = m }
        return palabras.getOrNull(a - 1)
    }

    override fun dibuja(c: Canvas, ms: Long, dt: Float, k: Float) {
        fondo.alpha = (255 * parejo(k / 0.45f)).toInt()
        c.drawRect(0f, 0f, w, h, fondo)
        if (k < 1f) ponPortada(c, cuadroDelMarco(), marco.donde, marco.radio, llega(k) * (1f - parejo((k - 0.12f) / 0.3f)))
        c.save()
        c.translate(x0, y0)
        val llego = parejo((k - 0.75f) / 0.25f)
        if (llego > 0f) cuadro?.let { foto.alpha = (18 * llego).toInt(); c.drawBitmap(it, 0f, 0f, foto) }
        if (k >= 1f) c.drawBitmap(forma, 0f, 0f, apagado)
        hasta(ms)?.let { u ->
            val arriba = u.renglon * deAlto
            val r = renglones[u.renglon]
            fun lo(de: Float, a: Float, y: Float, y2: Float) {
                c.save()
                c.clipRect(de, y, a, y2)
                cuadro?.let { foto.alpha = (107 * llego).toInt(); c.drawBitmap(it, 0f, 0f, foto) }
                if (k >= 1f) c.drawBitmap(conFoto, 0f, 0f, null)
                c.restore()
            }
            if (llego <= 0f) return@let
            if (arriba > 0f) lo(0f, ancho, 0f, arriba)
            lo(0f, (u.x + u.ancho * escala * cantado(u.de, ms)) * r.estira, arriba, arriba + deAlto)
        }
        c.restore()
        if (k < 1f) viajan(c, ms, k)
        val i = mira ?: versos.cual(ms)
        if (llego > 0f) enBlanco(c, i, ms, llego)
        if (llego < 1f) c.saveLayerAlpha(0f, y0 + alto, w, h, (255 * llego).toInt()) else c.save()
        if (llego > 0f) escribe(c, i, ms)
        c.restore()
    }

    /** Cada palabra, desde su pedazo de la portada hasta su lugar en el retrato. */
    private fun viajan(c: Canvas, ms: Long, k: Float) {
        val seVe = parejo((k - 0.06f) / 0.2f)
        if (seVe <= 0f) return
        val m = cuadroDelMarco()
        val e = m.width() / enRetrato.width()
        for (q in palabras) {
            val estira = renglones[q.renglon].estira
            val x = q.x * estira - 1
            val y = q.renglon * deAlto
            de.set(x.toInt().coerceAtLeast(0), y.toInt(), (x + q.ancho * escala * estira + 3).toInt().coerceAtMost(conFoto.width), (y + deAlto + 1).toInt().coerceAtMost(conFoto.height))
            if (de.isEmpty) continue
            val t = vaiven((k - 0.2f - q.tarda) / 0.6f)
            val vuela = sin(PI.toFloat() * t)
            val f = entre(e, 1f, t)
            val nx = entre(m.left + (x0 + de.left - enRetrato.left) * e, x0 + de.left, t) + vuela * q.haciaX
            val ny = entre(m.top + (y0 + de.top - enRetrato.top) * e, y0 + de.top, t) + vuela * q.haciaY
            a.set(nx, ny, nx + de.width() * f, ny + de.height() * f)
            suelta.alpha = (255 * seVe * if (q.de.ms <= ms) 1f else 1f - 0.86f * t).toInt()
            c.drawBitmap(conFoto, de, a, suelta)
        }
    }

    /** El verso [i], en blanco para encontrarlo entre todos. Se escribe entero: recortado de su renglón, una Ñ perdía la tilde. */
    private fun enBlanco(c: Canvas, i: Int, ms: Long, seVe: Float) {
        blanco.alpha = (255 * seVe).toInt()
        for (q in deVerso(i)) {
            if (mira == null && q.de.ms > ms) continue
            val va = if (mira != null) 1f else cantado(q.de, ms)
            c.save()
            c.translate(x0, y0 + (q.renglon + 0.95f) * deAlto)
            c.scale(renglones[q.renglon].estira, 1f)
            if (va < 1f) c.clipRect(q.x - 1, -deAlto * 1.3f, q.x + q.ancho * escala * va + 1, deAlto * 0.3f)
            c.drawText(q.texto, q.x, 0f, blanco)
            c.restore()
        }
    }

    private val primera = IntArray(versos.size + 1).also { ini ->
        var k = 0
        for (i in versos.indices) { ini[i] = k; k += versos[i].palabras.size }
        ini[versos.size] = k
    }

    private fun deVerso(i: Int): List<Palabra> = if (i !in versos.indices) emptyList() else palabras.subList(primera[i], primera[i + 1])

    private fun escribe(c: Canvas, i: Int, ms: Long) {
        val v = versos.getOrNull(i)?.takeUnless { it.esMusica } ?: return
        val van = if (mira != null) v.palabras.size else v.palabras.count { it.ms <= ms + 50 }
        val l = leyendo?.takeIf { it.first == i && it.second == van }?.third ?: run {
            val s = SpannableString(v.texto)
            val corte = v.palabras.take(van).sumOf { it.texto.length + 1 }.coerceAtMost(s.length)
            s.setSpan(ForegroundColorSpan(0x80FFFFFF.toInt()), corte, s.length, 0)
            parrafo(s, leer, 3).also { leyendo = Triple(i, van, it) }
        }
        val t = if (v.debajo.isBlank()) null else debajo?.takeIf { it.first == i }?.second ?: parrafo(v.debajo, chico, 2).also { debajo = i to it }
        val total = l.height + (t?.let { it.height + 4 * dp } ?: 0f)
        c.save()
        // En medio de lo que queda entre el retrato y los controles.
        c.translate(x0, y0 + alto + 8 * dp + max(0f, (ALTO_TEXTO * dp - total) / 2))
        l.draw(c)
        if (t != null) { c.translate(0f, l.height + 4 * dp); t.draw(c) }
        c.restore()
    }

    private fun parrafo(s: CharSequence, p: TextPaint, renglones: Int): StaticLayout =
        StaticLayout.Builder.obtain(s, 0, s.length, p, ancho.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.04f).setIncludePad(false)
            .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).setMaxLines(renglones).setEllipsize(android.text.TextUtils.TruncateAt.END).build()

    private fun en(x: Float, y: Float): Int? {
        val r = renglones.getOrNull(((y - y0) / deAlto).toInt()) ?: return null
        if (y < y0) return null
        return (r.palabras.lastOrNull { x0 + it.x * r.estira <= x } ?: r.palabras.first()).verso
    }

    override fun versoAhi(x: Float, y: Float): Int? = en(x, y)
    override fun arrastra(x: Float, y: Float, dy: Float) { en(x, y)?.let(::lee) }
    /** Un verso del retrato, o el que se está leyendo si se tocó abajo, donde va escrito. */
    override fun toca(x: Float, y: Float, ms: Long): Long? = (en(x, y) ?: mira)?.let(::momento)?.also { sigue() }

    private companion object {
        /** Lo que ocupan el verso escrito y, con el botón de seguir y los controles, todo lo de abajo. */
        const val ALTO_TEXTO = 96
        const val ALTO_ABAJO = 280
    }
}
