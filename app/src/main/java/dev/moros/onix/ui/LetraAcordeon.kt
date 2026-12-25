package dev.moros.onix.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Acordeón: las palabras llenan la pantalla de orilla a orilla. La línea que se canta se abre y las demás se aplastan, como un fuelle; la portada es
 * otro pliegue, que respira entre estrofas y se abre completa cuando solo hay música. Arrastrar la recorre; tocar una línea brinca ahí.
 */
internal class LetraAcordeon(d: DatosDeEscena) : EscenaDeLetra(d) {
    /** Un pliegue: unas palabras de un verso, o la portada ([palabras] vacías) abierta hasta [abierta] partes de la pantalla. */
    private class Pliegue(val ms: Long, val palabras: List<PalabraViva>, val fuerza: Float = 0.5f, val abierta: Float = 0f) { val esFoto get() = palabras.isEmpty() }
    /** Las palabras de un pliegue ya dibujadas a cierto [alto] y repartidas a lo ancho. */
    private class Dibujo(val piezas: List<Pieza>, val alto: Float)

    private val fondo = d.colores.hondo.toArgb()
    private val fuerte = d.colores.fuerte.toArgb()
    private val apagado = d.colores.apagado.toArgb()
    override val tinta = fuerte
    override val pie = fondo

    private val margen = 16 * dp
    private val pliegues = arma()
    private val letra = d.tipos.ancha(900).apply { textSize = 100f }
    private val pinta = Paint(LISO)
    private val foto = Paint(LISO)
    /** Aplastadas se usan dibujos bajitos y abiertas altos: achicar mucho uno alto deja los trazos cortados. */
    private val altos = ConcurrentHashMap<Int, Dibujo>()
    private val bajos = ConcurrentHashMap<Int, Dibujo>()
    /** Entre qué pliegues va, con decimales: se acerca suave al que toca. */
    private var p = -1f
    private var mira: Float? = null
    private var desde = 0f
    private var ultimo = 0L
    private val cajas = ArrayList<Triple<Int, Float, Float>>()
    private val recorte = Rect()
    private val donde = RectF()

    private fun arma(): List<Pliegue> {
        val sale = ArrayList<Pliegue>()
        if (versos.firstOrNull()?.esMusica != true) sale += Pliegue(0, emptyList(), abierta = 0.42f)
        for ((i, v) in versos.withIndex()) {
            if (v.esMusica) { sale += Pliegue(v.ms, emptyList(), abierta = if (i == 0) 0.42f else 0.6f); continue }
            if (v.abre && sale.lastOrNull()?.esFoto == false) sale += Pliegue(v.ms - 1_150, emptyList(), abierta = 0.2f)
            // Pocas letras por línea y parecidas entre sí: estirada de orilla a orilla, una corta sale gordísima.
            val largos = v.palabras.map { it.texto.length + 1f }
            val c = cortes(largos).minBy { corte ->
                val l = corte.map { r -> r.sumOf { largos[it].toDouble() }.toFloat() - 1 }
                max(0f, l.max() - 13) * 9 + corte.size * 3 + (l.max() - l.min()) * 0.7f
            }
            for (r in c) v.palabras.subList(r.first, r.last + 1).let { q -> sale += Pliegue(q.first().ms, q, q.maxOf { it.fuerza }) }
        }
        return sale
    }

    private fun cual(ms: Long): Int {
        var a = 0
        var b = pliegues.size
        while (a < b) { val m = (a + b) / 2; if (pliegues[m].ms - 160 <= ms) a = m + 1 else b = m }
        return (a - 1).coerceAtLeast(0)
    }

    private fun dibujo(j: Int, alto: Boolean): Dibujo {
        val donde = if (alto) altos else bajos
        donde[j]?.let { return it }
        val q = pliegues[j].palabras.map { it.texto.uppercase().trim(',', '.', ';') }
        val pl = Paint(letra)
        // Más que un espacio normal: estirada a lo alto, una palabra corta se pegaba con la de junto.
        val esp = 30f
        val caja = Rect()
        var arriba = 0
        var abajo = 0
        var x = 0f
        val xs = q.map { t -> pl.getTextBounds(t, 0, t.length, caja); arriba = min(arriba, caja.top); abajo = max(abajo, caja.bottom); x.also { x += pl.measureText(t) + esp } }
        pl.getTextBounds(q.first(), 0, q.first().length, caja)
        val izq = caja.left
        pl.getTextBounds(q.last(), 0, q.last().length, caja)
        val der = xs.last() + caja.right
        // El renglón mide justo lo ancho de la pantalla; a lo alto se estira aparte.
        val s = (w - margen * 2) / (der - izq).coerceAtLeast(1f)
        val a = h * if (alto) 0.24f else 0.08f
        val estira = a / ((abajo - arriba).coerceAtLeast(1) * s)
        pl.textSize = 100f * s
        val piezas = q.mapIndexed { k, t -> pieza(t, pl, margen + (xs[k] - izq) * s, -arriba * s * estira, estira) }
        return Dibujo(piezas, a).also { donde[j] = it }
    }

    override fun prepara(ms: Long) {
        val i = mira?.toInt() ?: cual(ms)
        for (j in i - 10..i + 11) if (pliegues.getOrNull(j)?.esFoto == false) dibujo(j, alto = false)
        for (j in i - 1..i + 2) if (pliegues.getOrNull(j)?.esFoto == false) dibujo(j, alto = true)
        bajos.keys.filter { abs(it - i) > 20 }.forEach { bajos.remove(it) }
        altos.keys.filter { abs(it - i) > 5 }.forEach { altos.remove(it) }
    }

    private fun alto(j: Int): Float {
        val f = pliegues[j]
        val lejos = abs(j - p)
        val cerca = max(0f, 1f - lejos)
        val a = abre(lejos)
        return h * if (f.esFoto) entre(min(a, 0.05f), f.abierta, parejo(cerca)) else a * (1f + 0.22f * (f.fuerza - 0.5f) * 2f * parejo(cerca))
    }

    override fun pinta(c: Canvas, ms: Long, dt: Float) {
        c.drawColor(fondo)
        cajas.clear()
        if (pliegues.isEmpty()) return
        val i = cual(ms)
        ultimo = ms
        val meta = mira ?: i.toFloat()
        p = if (p < 0f || abs(meta - p) > 6f) meta else p + (meta - p) * (1f - exp(-dt * 10f))
        if (abs(meta - p) < 0.004f) p = meta
        seMueve = p != meta
        val j0 = floor(p).toInt().coerceIn(0, pliegues.lastIndex)
        // La que va queda siempre a la misma altura; entre una y otra se recorre junto con el fuelle.
        val a0 = alto(j0)
        val centro = h * 0.43f - if (j0 < pliegues.lastIndex) (p - j0) * (a0 + alto(j0 + 1)) / 2 else 0f
        var y = centro - a0 / 2
        pliegue(c, j0, y, a0, i, ms)
        var sube = y
        var j = j0 - 1
        while (j >= 0 && sube > 0f) { val a = alto(j); sube -= a; pliegue(c, j, sube, a, i, ms); j-- }
        y += a0
        j = j0 + 1
        while (j <= pliegues.lastIndex && y < h) { val a = alto(j); pliegue(c, j, y, a, i, ms); y += a; j++ }
    }

    private fun pliegue(c: Canvas, j: Int, y: Float, a: Float, i: Int, ms: Long) {
        cajas += Triple(j, y, y + a)
        val g = min(7 * dp, a * 0.16f)
        val f = pliegues[j]
        if (f.esFoto) {
            val img = d.portada ?: return
            val lado = max(w, a)
            val yy = (a / 2 - d.encuadre.y * lado).coerceIn(a - lado, 0f)
            val k = img.width / lado
            recorte.set((k * (lado - w) / 2).toInt(), (k * (g / 2 - yy)).toInt(), (k * (lado + w) / 2).toInt(), (k * (a - g / 2 - yy)).toInt())
            donde.set(0f, y + g / 2, w, y + a - g / 2)
            c.drawBitmap(img, recorte, donde, foto)
            return
        }
        val z = dibujo(j, alto = a - g > h * 0.11f)
        val k = (a - g) / z.alto
        c.save()
        c.translate(0f, y + g / 2)
        c.scale(1f, k)
        z.piezas.forEachIndexed { q, pieza ->
            val ya = if (j == i && mira == null) ((ms + 80 - f.palabras[q].ms) / 120f).coerceIn(0f, 1f) else 0f
            pinta.color = mezclaDe(apagado, fuerte, ya)
            pieza.pinta(c, 0f, 0f, pinta)
        }
        c.restore()
    }

    override fun apoya(x: Float, y: Float) { desde = p.coerceAtLeast(0f) }
    override fun arrastra(x: Float, y: Float, dy: Float) { mira = (desde - dy / (44 * dp)).coerceIn(0f, pliegues.lastIndex.coerceAtLeast(0).toFloat()); seMueve = true }
    override fun suelta(dy: Float, ms: Long): Long? = mira?.let { pliegues.getOrNull((it + 0.5f).toInt())?.ms?.plus(20) }?.coerceAtLeast(0).also { mira = null }
    override fun toca(x: Float, y: Float, ms: Long): Long? = cajas.firstOrNull { y >= it.second && y < it.third }?.first?.takeIf { it != cual(ms) }?.let { (pliegues[it].ms + 20).coerceAtLeast(0) }
    override fun cancela() { mira = null }

    private companion object {
        /** Qué parte de la pantalla ocupa una línea según qué tan lejos está de la que se canta. */
        val FUELLE = listOf(0f to 0.33f, 1f to 0.12f, 2f to 0.074f, 3f to 0.052f, 4f to 0.042f, 9f to 0.036f)
        fun abre(lejos: Float): Float {
            for (i in 1 until FUELLE.size) if (lejos <= FUELLE[i].first) {
                val (a, x) = FUELLE[i - 1]
                val (b, y) = FUELLE[i]
                return entre(x, y, parejo((lejos - a) / (b - a)))
            }
            return FUELLE.last().second
        }
    }
}
