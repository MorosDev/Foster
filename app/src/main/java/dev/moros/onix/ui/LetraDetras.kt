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
 */
internal class LetraDetras(d: DatosDeEscena) : EscenaDeLetra(d) {
    private class Bloque(val piezas: List<Pieza>, val alto: Float) { val y = Viaje(0f, 0.55f); val seVe = Viaje(1f, 0.3f); var puesto = false }

    private val col = d.colores
    override val tinta = 0xFFFFFFFF.toInt()
    override val pie = col.noche.toArgb()
    override val claraArriba = col.pared.luminance() > 0.35f

    private val margen = 16 * dp
    private val letra = Paint(LISO).apply { typeface = d.tipos.angosta; textSize = 100f }
    private val pinta = Paint(LISO)
    private val foto = Paint(LISO)
    private val halo = Paint().apply {
        // Más oscuro donde está la figura: la despega de la pared.
        shader = RadialGradient(0f, 0f, 1f, col.sombra.toArgb(), col.sombra.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
            .apply { setLocalMatrix(Matrix().apply { setScale(w * 0.9f, h * 0.6f); postTranslate(w * 0.5f, h * 0.78f) }) }
    }

    /** Dónde se dibuja la figura (o la portada) y hasta dónde baja el verso para quedar detrás. */
    private val caja: RectF
    private val base: Float
    private val imagen: Bitmap? = d.figura?.mapa ?: d.portada.takeUnless { d.esperando }
    private val conFigura = d.figura != null
    private val sombraDeLamina: Paint?

    init {
        val f = d.figura
        val cabeza = h * 0.43f
        if (f != null) {
            // Con el cuerpo hasta abajo y la cabeza un poco arriba de la mitad.
            val lado = (h - cabeza) / (f.lugar.pie - f.lugar.alto)
            val x = (w / 2 - f.lugar.centro * lado).let { if (lado > w) it.coerceIn(w - lado, 0f) else it }
            caja = RectF(x, h - lado * f.lugar.pie, x + lado, h)
            base = cabeza + h * 0.03f
            sombraDeLamina = null
        } else {
            val lado = w - margen * 2
            val y = max(cabeza, h - d.abajo - 136 * dp - lado)
            caja = RectF(margen, y, margen + lado, y + lado)
            base = if (d.esperando) cabeza + h * 0.03f else y + h * 0.02f
            sombraDeLamina = if (imagen == null) null else Paint(LISO).apply { color = 0x80000000.toInt(); maskFilter = BlurMaskFilter(24 * dp, BlurMaskFilter.Blur.NORMAL) }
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
    private var i0 = -9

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
        return Bloque(piezas, y).also { hechos[i] = it }
    }

    override fun prepara(ms: Long) {
        val i = versos.cual(ms)
        for (j in i - 1..i + 2) bloque(j)
        hechos.keys.filter { abs(it - i) > 4 }.forEach { hechos.remove(it) }
    }

    override fun pinta(c: Canvas, ms: Long, dt: Float) {
        c.drawColor(col.pared.toArgb())
        c.drawRect(0f, 0f, w, h, halo)
        val i = versos.cual(ms)
        if (i != i0) {
            val lejos = abs(i - i0) > 2
            for (j in i - 1..i + 1) if (j !in puestos) bloque(j)?.let { puestos[j] = it }
            for (j in puestos.keys.toList()) {
                if (j < i - 1 || j > i + 1) { puestos.remove(j)?.puesto = false; continue }
                val b = puestos.getValue(j)
                val meta = if (j < i) base - b.alto - 72 * dp else if (j == i) base - b.alto else base + 12 * dp
                if (!b.puesto) { b.y.pon(if (j > i || lejos) h else meta); b.seVe.pon(if (j < i) 0f else 1f); b.puesto = true }
                b.y.ve(meta)
                b.seVe.ve(if (j < i) 0f else 1f)
            }
            i0 = i
        }
        var mueve = false
        for ((j, b) in puestos) {
            b.y.avanza(dt)
            b.seVe.avanza(dt)
            if (!b.y.quieto || !b.seVe.quieto) mueve = true
            val v = versos[j]
            val y = b.y.aqui
            if (y >= h || b.seVe.aqui <= 0f) continue
            b.piezas.forEachIndexed { k, z ->
                // Se prende en un momento, no de golpe.
                val ya = v.palabras.getOrNull(k)?.let { ((ms + 60 - it.ms) / 180f).coerceIn(0f, 1f) } ?: 0f
                pinta.color = when {
                    j < i -> if (v.esMusica) col.asoma.toArgb() else col.letra.toArgb()
                    j == i && !v.esMusica -> mezclaDe(col.falta.toArgb(), col.letra.toArgb(), ya)
                    else -> col.asoma.toArgb()
                }
                pinta.alpha = (255 * b.seVe.aqui).toInt()
                z.pinta(c, 0f, y, pinta)
            }
        }
        seMueve = mueve
        if (imagen == null) return
        if (sombra != null) c.drawBitmap(sombra, null, RectF(0f, caja.top - 48 * dp, w, caja.bottom + 48 * dp), foto)
        // Respira apenas, para que no parezca una calcomanía.
        val s = if (conFigura) 1.012f + 0.012f * sin(ms / 2000f) else 1f
        c.save()
        c.scale(s, s, w / 2, h)
        c.drawBitmap(imagen, null, caja, foto)
        c.restore()
    }

    override fun suelta(dy: Float, ms: Long): Long? = if (abs(dy) < 32 * dp) null else momento((versos.cual(ms) + if (dy < 0) 1 else -1).coerceIn(0, versos.lastIndex.coerceAtLeast(0)))

    private companion object {
        /** Renglones apretados: en mayúsculas no hay nada que baje de la línea. */
        const val RENGLON = 0.83f
        const val LINEA_BASE = 0.75f
    }
}

internal fun mezclaDe(a: Int, b: Int, k: Float): Int {
    if (k <= 0f) return a
    if (k >= 1f) return b
    fun canal(corre: Int) = (((a ushr corre) and 0xFF) + (((b ushr corre) and 0xFF) - ((a ushr corre) and 0xFF)) * k + 0.5f).toInt() shl corre
    return canal(24) or canal(16) or canal(8) or canal(0)
}
