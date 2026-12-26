package dev.moros.onix.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Acordeón: las palabras llenan la pantalla de orilla a orilla. La línea que se canta se abre y las demás se aplastan, como un fuelle; la portada es
 * otro pliegue, que respira entre estrofas y se abre completa cuando solo hay música. Arrastrar la recorre; tocar una línea brinca ahí.
 *
 * Entra desde la portada: se dobla en tiras y cada una se estira hasta ser una línea.
 */
internal class LetraAcordeon(d: DatosDeEscena) : EscenaDeLetra(d) {
    /** Un pliegue: unas palabras de un [verso], o la portada ([palabras] vacías) abierta hasta [abierta] partes de la pantalla. */
    private class Pliegue(val ms: Long, val verso: Int, val palabras: List<PalabraViva>, val fuerza: Float = 0.5f, val abierta: Float = 0f) { val esFoto get() = palabras.isEmpty() }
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
    /** Hasta dónde la llevó el dedo, con el vuelo que le quedó al soltarla; null = va con la canción. */
    @Volatile private var llevada: Float? = null
    private var vuelo = 0f
    private var jala = false
    private var desde = 0f
    /** Lo que se ve ahorita, de arriba a abajo: qué pliegue, de dónde a dónde. */
    private val cajas = ArrayList<Triple<Int, Float, Float>>()
    private val tapa = Paint(LISO)
    private val doblez = Paint(LISO)
    private val sombraDoblez = LinearGradient(0f, 0f, 0f, 1f, 0x99000000.toInt(), 0x2EFFFFFF, Shader.TileMode.CLAMP)
    private val lugarDoblez = Matrix()
    private val tira = RectF()
    private val cuadro = RectF()
    private val recorte = Rect()
    private val donde = RectF()

    private fun arma(): List<Pliegue> {
        val sale = ArrayList<Pliegue>()
        if (versos.firstOrNull()?.esMusica != true) sale += Pliegue(0, 0, emptyList(), abierta = 0.42f)
        for ((i, v) in versos.withIndex()) {
            if (v.esMusica) { sale += Pliegue(v.ms, i, emptyList(), abierta = if (i == 0) 0.42f else 0.6f); continue }
            if (v.abre && sale.lastOrNull()?.esFoto == false) sale += Pliegue(v.ms - 1_150, i, emptyList(), abierta = 0.2f)
            // Pocas letras por línea y parecidas entre sí: estirada de orilla a orilla, una corta sale gordísima.
            val largos = v.palabras.map { it.texto.length + 1f }
            val c = cortes(largos).minBy { corte ->
                val l = corte.map { r -> r.sumOf { largos[it].toDouble() }.toFloat() - 1 }
                max(0f, l.max() - 13) * 9 + corte.size * 3 + (l.max() - l.min()) * 0.7f
            }
            for (r in c) v.palabras.subList(r.first, r.last + 1).let { q -> sale += Pliegue(q.first().ms, i, q, q.maxOf { it.fuerza }) }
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
        val i = llevada?.roundToInt() ?: cual(ms)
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

    override fun dibuja(c: Canvas, ms: Long, dt: Float, k: Float) {
        tapa.color = fondo
        tapa.alpha = (255 * if (k < 1f) parejo((k - 0.1f) / 0.4f) else 1f).toInt()
        c.drawRect(0f, 0f, w, h, tapa)
        cajas.clear()
        if (pliegues.isEmpty()) return
        val i = cual(ms)
        val va = llevada?.let { vuela(it, dt) }
        val meta = va ?: i.toFloat()
        p = if (p < 0f || (va == null && abs(meta - p) > 12f)) meta else p + (meta - p) * (1f - exp(-dt * if (va != null) 28f else 10f))
        if (abs(meta - p) < 0.004f) p = meta
        seMueve = p != meta || vuelo != 0f || jala
        val j0 = floor(p).toInt().coerceIn(0, pliegues.lastIndex)
        // La que va queda siempre a la misma altura; entre una y otra se recorre junto con el fuelle.
        val a0 = alto(j0)
        val centro = h * 0.43f - if (j0 < pliegues.lastIndex) (p - j0) * (a0 + alto(j0 + 1)) / 2 else 0f
        var y = centro - a0 / 2
        cajas += Triple(j0, y, y + a0)
        var sube = y
        var j = j0 - 1
        while (j >= 0 && sube > 0f) { val a = alto(j); cajas.add(0, Triple(j, sube - a, sube)); sube -= a; j-- }
        y += a0
        j = j0 + 1
        while (j <= pliegues.lastIndex && y < h) { val a = alto(j); cajas += Triple(j, y, y + a); y += a; j++ }
        if (k < 1f) seDobla(c, k, i, ms) else for ((q, de, a) in cajas) pliegue(c, q, 0f, de, w, a - de, 1f, i, ms)
    }

    /** Lo que sigue corriendo al soltarla, hasta quedar justo en una línea. Regresa dónde va. */
    private fun vuela(de: Float, dt: Float): Float {
        if (jala) return de
        val fin = pliegues.lastIndex.toFloat()
        // Un cuadro que tardó de más (o una muestra, que no se mueve) ya no trae vuelo: ahí mismo se detiene.
        if (dt >= 0.5f) vuelo = 0f
        vuelo *= exp(-dt * 5f)
        var va = (de + vuelo * dt).coerceIn(0f, fin)
        if (abs(vuelo) < 1.2f || va == 0f || va == fin) {
            vuelo = 0f
            val linea = va.roundToInt().toFloat()
            va += (linea - va) * (1f - exp(-dt * 12f))
            if (abs(linea - va) < 0.004f) va = linea else seMueve = true
        }
        llevada = va
        mira = pliegues[va.roundToInt()].verso
        return va
    }

    /** La portada doblada en tantas tiras como líneas se ven. Van apiladas desde la de en medio: siempre se tocan, así no quedan huecos a medio camino. */
    private fun seDobla(c: Canvas, k: Float, i: Int, ms: Long) {
        val n = cajas.size
        val m = marco.donde
        val de = cuadroDelMarco()
        val h0 = m.height() / n
        val medio = cajas.indexOfFirst { it.first == p.roundToInt() }.coerceAtLeast(0)
        val t = FloatArray(n) { vaiven((k - 0.03f - abs(it - medio).toFloat() / n * 0.16f) / 0.8f) }
        val altos = FloatArray(n) { entre(h0, cajas[it].third - cajas[it].second, t[it]) * (1f - 0.24f * sin(PI.toFloat() * t[it])) }
        val ys = FloatArray(n)
        ys[medio] = entre(m.top + (medio + 0.5f) * h0, (cajas[medio].second + cajas[medio].third) / 2, t[medio]) - altos[medio] / 2
        for (q in medio + 1 until n) ys[q] = ys[q - 1] + altos[q - 1]
        for (q in medio - 1 downTo 0) ys[q] = ys[q + 1] - altos[q]
        for (q in 0 until n) {
            val x = entre(m.left, 0f, t[q])
            val ancho = entre(m.width(), w, t[q])
            tira.set(x, ys[q], x + ancho, ys[q] + altos[q] + 0.5f)
            tapa.color = fondo
            tapa.alpha = (255 * parejo(t[q] / 0.3f)).toInt()
            c.drawRect(tira, tapa)
            val foto = (1f - parejo((t[q] - 0.4f) / 0.35f)) * llega(k)
            if (foto > 0f) {
                // Su pedazo de la portada, estirado a como va la tira.
                val ex = ancho / m.width()
                val ey = altos[q] / h0
                val arriba = m.top + q * h0
                cuadro.set(x + (de.left - m.left) * ex, ys[q] + (de.top - arriba) * ey, x + (de.right - m.left) * ex, ys[q] + (de.bottom - arriba) * ey)
                // Solo las de las orillas traen esquinas redondas; el resto de su curva queda debajo de la de junto.
                val r = if (q == 0 || q == n - 1) marco.radio * (1f - parejo(t[q] / 0.12f)) else 0f
                if (q == 0 && n > 1) tira.bottom += r
                if (q == n - 1 && n > 1) tira.top -= r
                ponPortada(c, cuadro, tira, r, foto)
                val doblada = sin(PI.toFloat() * t[q])
                if (doblada > 0.01f) {
                    // Una de cada dos se dobla hacia adentro.
                    lugarDoblez.setScale(1f, if (q % 2 == 0) altos[q] else -altos[q])
                    lugarDoblez.postTranslate(0f, if (q % 2 == 0) ys[q] else ys[q] + altos[q])
                    sombraDoblez.setLocalMatrix(lugarDoblez)
                    doblez.shader = sombraDoblez
                    doblez.alpha = (255 * doblada * foto).toInt()
                    c.drawRect(x, ys[q], x + ancho, ys[q] + altos[q] + 0.5f, doblez)
                }
            }
            pliegue(c, cajas[q].first, x, ys[q], ancho, altos[q], parejo((t[q] - 0.45f) / 0.4f), i, ms)
        }
    }

    private fun pliegue(c: Canvas, j: Int, x: Float, y: Float, ancho: Float, a: Float, seVe: Float, i: Int, ms: Long) {
        if (seVe <= 0f || a < 1f) return
        val g = min(7 * dp, a * 0.16f)
        val f = pliegues[j]
        if (f.esFoto) {
            val img = d.portada ?: return
            val lado = max(ancho, a)
            val yy = (a / 2 - d.encuadre.y * lado).coerceIn(a - lado, 0f)
            val k = img.width / lado
            recorte.set((k * (lado - ancho) / 2).toInt(), (k * (g / 2 - yy)).toInt(), (k * (lado + ancho) / 2).toInt(), (k * (a - g / 2 - yy)).toInt())
            donde.set(x, y + g / 2, x + ancho, y + a - g / 2)
            foto.alpha = (255 * seVe).toInt()
            c.drawBitmap(img, recorte, donde, foto)
            return
        }
        val z = dibujo(j, alto = a - g > h * 0.11f)
        val k = (a - g) / z.alto
        val leyendo = llevada != null
        // Al leerla por su cuenta resaltan la abierta y la que suena.
        val aca = if (!leyendo || j == i || j == p.roundToInt()) 1f else 0.8f
        c.save()
        c.translate(x, y + g / 2)
        c.scale(ancho / w, k)
        z.piezas.forEachIndexed { q, pieza ->
            val ya = if (j == i) ((ms + 80 - f.palabras[q].ms) / 120f).coerceIn(0f, 1f) else 0f
            pinta.color = mezclaDe(apagado, fuerte, ya)
            pinta.alpha = (255 * seVe * aca).toInt()
            pieza.pinta(c, 0f, 0f, pinta)
        }
        c.restore()
    }

    override fun sigue() { llevada = null; vuelo = 0f; jala = false; super.sigue() }

    override fun lee(i: Int) {
        super.lee(i)
        val v = mira ?: return sigue()
        llevada = pliegues.indexOfFirst { it.verso == v && !it.esFoto }.coerceAtLeast(0).toFloat()
        vuelo = 0f
    }

    override fun apoya(x: Float, y: Float) { desde = p.coerceAtLeast(0f); vuelo = 0f }

    override fun arrastra(x: Float, y: Float, dy: Float) {
        if (pliegues.isEmpty()) return
        jala = true
        val va = (desde - dy / (LINEA * dp)).coerceIn(0f, pliegues.lastIndex.toFloat())
        llevada = va
        mira = pliegues[va.roundToInt()].verso
        seMueve = true
    }

    override fun suelta(dy: Float, vy: Float) {
        jala = false
        vuelo = (-vy / (LINEA * dp)).coerceIn(-28f, 28f)
        // Se soltó sobre la que suena: vuelve a ir con ella.
        if (abs(vuelo) < 2f && llevada?.roundToInt() == cual(ahora)) sigue()
        seMueve = true
    }

    override fun cancela() { jala = false; seMueve = true }

    override fun versoAhi(x: Float, y: Float): Int? = cajas.firstOrNull { y >= it.second && y < it.third }?.let { pliegues[it.first].verso }

    override fun toca(x: Float, y: Float, ms: Long): Long? {
        val j = cajas.firstOrNull { y >= it.second && y < it.third }?.first ?: return null
        if (llevada == null && j == cual(ms)) return null
        sigue()
        return (pliegues[j].ms + 20).coerceAtLeast(0)
    }

    private companion object {
        /** Cuánto hay que arrastrar para abrir la línea de junto. */
        const val LINEA = 44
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
