package dev.moros.onix.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Detrás: el verso, enorme, sale de atrás de quien canta y se prende con cada palabra; el que sigue se asoma apenas detrás del cuerpo. Si a la portada
 * no se le puede recortar a nadie, sale de atrás de la portada entera.
 *
 * Entra desde la portada: su color llena la pantalla, ella viaja a su lugar y se queda solo la persona; al final sube el verso.
 */
internal class LetraDetras(d: DatosDeEscena) : EscenaDeLetra(d) {
    private class Bloque(val piezas: List<Pieza>, val alto: Float) { val y = Viaje(0f, 0.55f); val seVe = Viaje(1f, 0.3f); val lee = Viaje(0f, 0.2f); var puesto = false }

    private val col = d.colores
    override val tinta = 0xFFFFFFFF.toInt()
    override val pie = col.noche.toArgb()
    override val claraArriba = col.pared.luminance() > 0.35f

    private val margen = 16 * dp
    private val letra = Paint(LISO).apply { typeface = d.tipos.angosta; textSize = 100f }
    private val pinta = Paint(LISO)
    private val pared = Paint(LISO).apply { color = col.pared.toArgb() }
    private val foto = Paint(LISO)
    private val halo = Paint(LISO).apply {
        // Más oscuro donde está la figura: la despega de la pared.
        shader = RadialGradient(0f, 0f, 1f, col.sombra.toArgb(), col.sombra.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
            .apply { setLocalMatrix(Matrix().apply { setScale(w * 0.9f, h * 0.6f); postTranslate(w * 0.5f, h * 0.78f) }) }
    }

    /** Dónde se dibuja la figura (o la portada) y hasta dónde baja el verso para quedar detrás. */
    private val caja: RectF
    private val base: Float
    /** El cuadro completo de la portada cuando ya llegó a su lugar: el de la figura sigue hacia abajo, fuera de la pantalla. */
    private val entera: RectF
    private val hayFoto = d.portada != null
    private val conFigura = d.figura != null
    private val sombraDeLamina: Paint?

    init {
        val f = d.figura
        val cabeza = h * 0.43f
        if (f != null) {
            // Con el cuerpo hasta abajo y la cabeza un poco arriba de la mitad.
            // Si son dos, que quepan las dos cabezas: entonces quedan un poco más abajo.
            val lado = ((h - cabeza) / (f.lugar.pie - f.lugar.alto)).let { if (f.lugar.ancho > 0f) min(it, max(w, w / f.lugar.ancho)) else it }
            val cabezas = h - lado * (f.lugar.pie - f.lugar.alto)
            val x = (w / 2 - f.lugar.centro * lado).let { if (lado > w) it.coerceIn(w - lado, 0f) else it }
            caja = RectF(x, h - lado * f.lugar.pie, x + lado, h)
            entera = RectF(x, caja.top, x + lado, caja.top + lado)
            base = cabezas + h * 0.03f
            sombraDeLamina = null
        } else {
            val lado = w - margen * 2
            val y = max(cabeza, h - d.abajo - 136 * dp - lado)
            caja = RectF(margen, y, margen + lado, y + lado)
            entera = caja
            // Aquí el verso no puede quedar atrás: una foto derecha taparía renglones completos. Sale de atrás de ella y se queda justo encima.
            base = if (d.esperando) cabeza + h * 0.03f else y - 12 * dp
            sombraDeLamina = if (!hayFoto || d.esperando) null else Paint(LISO).apply { color = 0x80000000.toInt(); maskFilter = BlurMaskFilter(24 * dp, BlurMaskFilter.Blur.NORMAL) }
        }
    }
    private val sombra: Bitmap? = sombraDeLamina?.let { p ->
        // La sombra difuminada, una sola vez y en chico.
        Bitmap.createBitmap(((w + 1) / 8).toInt(), ((caja.height() + 96 * dp) / 8).toInt().coerceAtLeast(1), Bitmap.Config.ALPHA_8).also { b ->
            Canvas(b).run { scale(0.125f, 0.125f); translate(0f, 48 * dp - caja.top); drawRect(caja, p) }
        }
    }

    private val titulo = d.titulo.split(' ').filter { it.isNotBlank() }
    private val hechos = ConcurrentHashMap<Int, Bloque>()
    private val puestos = LinkedHashMap<Int, Bloque>()
    private var i0 = NINGUNO

    private fun palabras(i: Int): List<String>? = versos.getOrNull(i)?.let { v -> if (v.esMusica) titulo else v.palabras.map { it.texto } }?.map { it.uppercase() }?.ifEmpty { null }

    /** Un renglón con acentos baja un poco: si no, el acento se encima en las letras de arriba. */
    private fun aire(renglon: IntRange, pal: List<String>) = if (renglon.any { q -> pal[q].any { it in "ÁÉÍÓÚÜÑÀÈÌÒÙÂÊÎÔÛÃÕÄËÏÖ" } }) 0.17f else 0f

    private fun bloque(i: Int): Bloque? {
        hechos[i]?.let { return it }
        val pal = palabras(i) ?: return null
        val cabeAlto = base - d.arriba - 48 * dp
        // Una pintura por armado: este código corre en dos hilos.
        val p = Paint(letra)
        val anchos = pal.map { p.measureText(it) }
        val a = w - margen * 2
        val esp = 17f
        var nota = -Float.MAX_VALUE
        var mejor: List<IntRange> = listOf(pal.indices)
        var tamanos = listOf(20f)
        var chico = 1f
        for (c in cortes(anchos)) {
            val s = c.map { r -> min(a / (r.sumOf { anchos[it].toDouble() }.toFloat() + esp * (r.count() - 1)) * 100f, w * 0.62f) }
            val alto = c.indices.sumOf { (s[it] * (RENGLON + if (it > 0) aire(c[it], pal) else 0f)).toDouble() }.toFloat()
            val k = min(1f, cabeAlto / alto)
            // Que llene, sin que un renglón salga gigante junto a otro chiquito, y achicando lo menos posible.
            val n = alto * k - (s.max() - s.min()) * k * 0.55f - (1 - k) * 900 * dp
            if (n > nota) { nota = n; mejor = c; tamanos = s.map { it * k }; chico = k }
        }
        val piezas = ArrayList<Pieza>()
        var y = 0f
        mejor.forEachIndexed { r, rango ->
            val s = tamanos[r]
            p.textSize = s
            if (r > 0) y += s * aire(rango, pal)
            val suma = rango.sumOf { anchos[it].toDouble() }.toFloat() * s / 100f
            val hueco = if (chico < 1f || rango.count() < 2) esp * s / 100f else (a - suma) / (rango.count() - 1)
            var x = margen
            for (q in rango) { piezas += pieza(pal[q], p, x, y + s * LINEA_BASE); x += anchos[q] * s / 100f + hueco }
            y += s * RENGLON
        }
        val ultimo = tamanos.last()
        val sobra = when {
            // La cabeza (o un sombrero ancho) tapa una parte del último renglón, no todo: si es chico, el verso sube.
            conFigura -> min(0f, ultimo * 0.3f - h * 0.03f)
            d.esperando -> 0f
            // El último renglón trae un poco de aire abajo: junto a una orilla derecha se vería como un hueco.
            else -> ultimo * (RENGLON - LINEA_BASE)
        }
        return Bloque(piezas, y - sobra).also { hechos[i] = it }
    }

    override fun prepara(ms: Long) {
        val i = mira ?: versos.cual(ms)
        for (j in i - 1..i + 2) bloque(j)
        hechos.keys.filter { abs(it - i) > 4 }.forEach { hechos.remove(it) }
    }

    private val ve = RectF()
    private val cuadro = RectF()
    /** Lo que se jala la letra con el dedo antes de cambiar de verso. */
    private var tiron = 0f
    private var jalon = 0f
    private var desde = 0

    /** Dónde le toca estar a cada verso cuando se lee el [i]. */
    private fun acomoda(i: Int) {
        val empieza = i0 == NINGUNO
        val lejos = abs(i - i0) > 2
        for (j in i - 1..i + 1) if (j !in puestos) bloque(j)?.let { puestos[j] = it }
        for (j in puestos.keys.toList()) {
            if (j < i - 1 || j > i + 1) { puestos.remove(j)?.puesto = false; continue }
            val b = puestos.getValue(j)
            val meta = if (j < i) base - b.alto - 72 * dp else if (j == i) base - b.alto else base + 12 * dp
            if (!b.puesto) { b.y.pon(if (!empieza && (j > i || lejos)) h else meta); b.seVe.pon(if (j < i) 0f else 1f); b.puesto = true }
            b.y.ve(meta)
            b.seVe.ve(if (j < i) 0f else 1f)
        }
        i0 = i
    }

    override fun dibuja(c: Canvas, ms: Long, dt: Float, k: Float) {
        val i = mira ?: versos.cual(ms)
        if (k >= 1f) { c.drawColor(col.pared.toArgb()); halo.alpha = 255; c.drawRect(0f, 0f, w, h, halo) } else {
            val a = vaiven(k / 0.62f)
            ve.entre(marco.donde.let { RectF(it.left + 2, it.top + 2, it.right - 2, it.bottom - 2) }, RectF(0f, 0f, w, h), a)
            val r = marco.radio * (1f - a)
            pared.alpha = (255 * llega(k)).toInt()
            halo.alpha = pared.alpha
            c.drawRoundRect(ve, r, r, pared)
            c.drawRoundRect(ve, r, r, halo)
        }
        if (i != i0) acomoda(i)
        val meta = (jalon * 0.35f).coerceIn(-24 * dp, 24 * dp)
        tiron += (meta - tiron) * min(1f, dt * 18f)
        if (abs(meta - tiron) < 0.5f) tiron = meta
        var mueve = tiron != meta
        // El verso sale de atrás de la portada cuando ella ya casi llega.
        val sube = frena((k - 0.6f) / 0.4f)
        if (k > 0.6f) {
            c.save()
            c.translate(0f, tiron + (1f - sube) * (puestos[i]?.alto ?: 0f) * 1.05f)
            for ((j, b) in puestos) if (versoDe(c, j, b, i, ms, dt)) mueve = true
            c.restore()
        }
        seMueve = mueve
        if (hayFoto) figura(c, ms, k)
    }

    /** Pinta uno de los versos puestos. Regresa si todavía va de camino. */
    private fun versoDe(c: Canvas, j: Int, b: Bloque, i: Int, ms: Long, dt: Float): Boolean {
        val leido = mira != null && j == i
        b.lee.ve(if (leido) 1f else 0f)
        b.y.avanza(dt)
        b.seVe.avanza(dt)
        b.lee.avanza(dt)
        val y = b.y.aqui
        if (y < h && b.seVe.aqui > 0f) {
            val v = versos[j]
            // El que se lee por su cuenta no es el que suena: va a medio prender.
            val aMedias = mezclaDe(col.falta.toArgb(), col.letra.toArgb(), 0.45f)
            b.piezas.forEachIndexed { q, z ->
                // Se prende en un momento, no de golpe.
                val ya = if (mira != null) 0f else v.palabras.getOrNull(q)?.let { ((ms + 60 - it.ms) / 180f).coerceIn(0f, 1f) } ?: 0f
                val suyo = when {
                    j < i -> if (v.esMusica) col.asoma.toArgb() else col.letra.toArgb()
                    j == i && !v.esMusica -> mezclaDe(col.falta.toArgb(), col.letra.toArgb(), ya)
                    else -> col.asoma.toArgb()
                }
                pinta.color = mezclaDe(suyo, aMedias, b.lee.aqui)
                pinta.alpha = (255 * b.seVe.aqui).toInt()
                z.pinta(c, 0f, y, pinta)
            }
        }
        return !b.y.quieto || !b.seVe.quieto || !b.lee.quieto
    }

    /** La portada de camino a su lugar y, encima, la persona sola. */
    private fun figura(c: Canvas, ms: Long, k: Float) {
        val b = vaiven((k - 0.04f) / 0.74f)
        cuadro.entre(cuadroDelMarco(), entera, b)
        val sale = if (d.esperando || conFigura) 1f - parejo((k - 0.2f) / 0.38f) else 1f
        if (sombra != null && k > 0.7f) {
            foto.alpha = (255 * parejo((k - 0.7f) / 0.3f)).toInt()
            c.drawBitmap(sombra, null, RectF(0f, caja.top - 48 * dp, w, caja.bottom + 48 * dp), foto)
        }
        if (sale > 0f) {
            ve.entre(marco.donde, entera, b)
            ponPortada(c, cuadro, ve, entre(marco.radio, 12 * dp, b), sale * llega(k))
        }
        val f = d.figura ?: return
        // Respira apenas, para que no parezca una calcomanía.
        val s = 1f + (0.012f + 0.012f * sin(ms / 2000f)) * parejo((k - 0.8f) / 0.2f)
        cuadro.bottom = cuadro.top + cuadro.width() * f.lugar.pie
        foto.alpha = (255 * if (marco.funde) parejo((k - 0.06f) / 0.2f) else 1f).toInt()
        c.save()
        c.scale(s, s, w / 2, h)
        c.drawBitmap(f.mapa, null, cuadro, foto)
        c.restore()
    }

    override fun apoya(x: Float, y: Float) { desde = mira ?: versos.cual(ahora) }

    override fun arrastra(x: Float, y: Float, dy: Float) {
        val n = (dy / (PASO * dp)).toInt()
        lee(desde - n)
        jalon = dy - n * PASO * dp
        seMueve = true
    }

    override fun suelta(dy: Float, vy: Float) {
        if (abs(dy) < PASO * dp && abs(dy) > 32 * dp) lee(desde - if (dy > 0) 1 else -1)
        jalon = 0f
        seMueve = true
    }

    override fun cancela() { jalon = 0f; seMueve = true }
    override fun toca(x: Float, y: Float, ms: Long): Long? = mira?.takeIf { y < base }?.let(::momento)?.also { sigue() }

    private companion object {
        /** Renglones apretados: en mayúsculas no hay nada que baje de la línea. */
        const val RENGLON = 0.83f
        const val LINEA_BASE = 0.75f
        const val NINGUNO = -9
        /** Cuánto hay que arrastrar para pasar al verso de junto. */
        const val PASO = 84
    }
}

internal fun mezclaDe(a: Int, b: Int, k: Float): Int {
    if (k <= 0f) return a
    if (k >= 1f) return b
    fun canal(corre: Int) = (((a ushr corre) and 0xFF) + (((b ushr corre) and 0xFF) - ((a ushr corre) and 0xFF)) * k + 0.5f).toInt() shl corre
    return canal(24) or canal(16) or canal(8) or canal(0)
}
