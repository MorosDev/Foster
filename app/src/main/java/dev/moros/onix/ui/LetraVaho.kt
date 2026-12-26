package dev.moros.onix.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Vaho: un vidrio empañado y el verso escrito con el dedo. Por las letras se ve la portada, más honda para que se lean sobre piel o blanco. Al cambiar de
 * verso se vuelve a empañar y algunas letras escurren. Pasarle el dedo limpia el vidrio un rato; por eso la letra se recorre con las rayitas.
 *
 * Entra desde la portada: crece hasta las orillas y el vaho la va cerrando de afuera hacia el centro.
 *
 * Nada se recorta en cada cuadro: el vidrio es una sola imagen y lo «limpio» son letras y trazos pintados encima con la foto como color.
 */
internal class LetraVaho(d: DatosDeEscena) : EscenaDeLetra(d) {
    private class Palabra(val texto: String, val x: Float, val y: Float, val ancho: Float, val de: PalabraViva)
    private class Gota(val x: Float, val y: Float, val desde: Long, val largo: Float, val grosor: Float)
    private class Escrito(val tamano: Float, val palabras: List<Palabra>, val gotas: List<Gota>)
    private class Trazo(x: Float, y: Float) { val linea = Path().apply { moveTo(x, y); lineTo(x + 0.1f, y) }; var puntos = 1; var edad = 0f; var x = x; var y = y }

    override val tinta = 0xFF121414.toInt()
    override val claraArriba = true
    override val pie: Int
    override val conRayitas = true

    private val vidrio: Bitmap
    private val porLetra = Paint(LISO).apply { typeface = d.tipos.mano; style = Paint.Style.FILL_AND_STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    /** La orilla mojada del trazo: sin ella las letras parecen impresas. */
    private val orilla = Paint(porLetra)
    private val limpio = Paint(LISO).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = max(30 * dp, w * 0.1f) }
    private val gota = Paint(LISO).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val hechos = ConcurrentHashMap<Int, Escrito>()
    private val trazos = ArrayList<Trazo>()
    private var actual: Trazo? = null
    /** El cuadro completo de la portada cuando ya llena la pantalla. */
    private val lleno: RectF
    private val pantalla = RectF(0f, 0f, w, h)
    private val ve = RectF()
    private val cuadro = RectF()
    private val empana = Paint(LISO)
    private val delVidrio: BitmapShader
    /** El verso que se leía por su cuenta antes del de ahora, y hace cuánto se cambió. */
    private var leido: Int? = null
    private var salia: Int? = null
    private var desdeCambio = 9f

    init {
        val foto = d.portada ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF4A5054.toInt()) }
        val lado = max(w, h)
        val x = (w / 2 - d.encuadre.x * lado).coerceIn(w - lado, 0f)
        val y = (h - lado) / 2
        lleno = RectF(x, y, x + lado, y + lado)
        // La niebla: la portada en chiquito y muy borrosa, con un velo blanco.
        val chica = Bitmap.createBitmap(72, 160, Bitmap.Config.ARGB_8888).also { b ->
            var f = foto
            // De a mitades: achicarla de un jalón se salta puntos y salen cuadritos.
            while (f.width > 320) f = Bitmap.createScaledBitmap(f, f.width / 2, f.height / 2, true)
            Canvas(b).run { scale(72 / w, 160 / h); drawBitmap(f, null, RectF(x, y, x + lado, y + lado), Paint(LISO)) }
        }
        val px = IntArray(72 * 160)
        chica.getPixels(px, 0, 72, 0, 0, 72, 160)
        repeat(3) { borra(px, 72, 160, 4) }
        chica.setPixels(px, 0, 72, 0, 0, 72, 160)
        // Lo que se ve por las letras: la foto más honda, y todavía más si es muy clara (sobre blanco el vaho casi no se distingue).
        val claridad = px.sumOf { ((it shr 16) and 0xFF) * 3 + ((it shr 8) and 0xFF) * 6 + (it and 0xFF) } / (px.size * 10f * 255f)
        val tope = (0x98 - 0x30 * parejo((claridad - 0.4f) / 0.35f)).toInt()
        val honda = foto.copy(Bitmap.Config.ARGB_8888, true).also { b ->
            Canvas(b).run {
                val por = Paint(LISO).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }
                drawBitmap(foto, 0f, 0f, por)
                drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), por.apply { color = android.graphics.Color.rgb(tope, tope, tope) })
            }
        }
        porLetra.shader = tintaDeFoto(honda, lado, x, y)
        gota.shader = porLetra.shader
        limpio.shader = tintaDeFoto(foto, lado, x, y)
        val azar = Random(41)
        vidrio = Bitmap.createBitmap(d.ancho, d.alto, Bitmap.Config.ARGB_8888)
        Canvas(vidrio).run {
            drawBitmap(chica, null, RectF(-w * 0.02f, -h * 0.02f, w * 1.02f, h * 1.02f), Paint(LISO))
            drawColor(VELO)
            val p = Paint(LISO)
            repeat((w * h / (dp * dp) / 210).toInt()) {
                p.color = ((0.06f + azar.nextFloat() * 0.2f) * 255).toInt() shl 24 or 0xFFFFFF
                drawCircle(azar.nextFloat() * w, azar.nextFloat() * h, (0.4f + azar.nextFloat() * azar.nextFloat() * 1.7f) * dp, p)
            }
            // Unas cuantas que ya habían escurrido: dejan ver un poco la foto.
            val e = Paint(limpio)
            repeat(5) { k ->
                val gx = w * (0.1f + 0.2f * k + azar.nextFloat() * 0.12f)
                val gy = h * (0.02f + azar.nextFloat() * 0.5f)
                val largo = h * (0.08f + azar.nextFloat() * 0.24f)
                val n = (1.4f + azar.nextFloat() * 1.3f) * dp
                e.strokeWidth = n
                val pasos = 12
                for (s in 0 until pasos) { e.alpha = 120 * (s + 1) / pasos; drawLine(gx, gy + largo * s / pasos, gx, gy + largo * (s + 1) / pasos, e) }
                e.alpha = 150
                e.strokeWidth = n * 2.4f
                drawPoint(gx, gy + largo, e)
            }
        }
        delVidrio = BitmapShader(vidrio, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        // Lo de abajo, donde van los controles.
        val suelo = px.copyOfRange(72 * 128, px.size)
        fun medio(corre: Int) = suelo.sumOf { (it shr corre) and 0xFF } / suelo.size
        pie = mezclaDe(0xFF shl 24 or (medio(16) shl 16) or (medio(8) shl 8) or medio(0), VELO or (0xFF shl 24), 0.6f)
    }

    private fun escrito(i: Int): Escrito? {
        val v = versos.getOrNull(i)?.takeUnless { it.esMusica } ?: return null
        hechos[i]?.let { return it }
        val p = Paint(porLetra)
        val cabe = w - 44 * dp
        var s = 68 * dp * min(w / dp / 360f, 1.25f)
        var renglones: List<List<Pair<PalabraViva, Float>>>
        var anchos: Map<PalabraViva, Float>
        while (true) {
            p.textSize = s
            anchos = v.palabras.associateWith { p.measureText(it.texto) }
            val esp = s * 0.24f
            val sale = ArrayList<ArrayList<Pair<PalabraViva, Float>>>()
            var va = 0f
            for (q in v.palabras) {
                val a = anchos.getValue(q)
                if (sale.isEmpty() || va + esp + a > cabe) { sale += arrayListOf(q to 0f); va = a } else { sale.last() += q to va + esp; va += esp + a }
            }
            renglones = sale
            if ((sale.size <= 5 && anchos.values.max() <= cabe) || s < 20 * dp) break
            s *= 0.94f
        }
        val azar = Random(i * 77 + 5)
        val y0 = h * 0.36f - (renglones.size - 1) * s * 0.48f
        val palabras = ArrayList<Palabra>()
        val gotas = ArrayList<Gota>()
        renglones.forEachIndexed { n, r ->
            for ((q, x) in r) {
                // Nadie escribe derechito con el dedo.
                val y = y0 + n * s * 0.98f + (azar.nextFloat() - 0.5f) * s * 0.09f
                val a = anchos.getValue(q)
                palabras += Palabra(q.texto, 22 * dp + x, y, a, q)
                if (azar.nextFloat() < 0.34f) gotas += Gota(22 * dp + x + a * (0.2f + 0.6f * azar.nextFloat()), y - s * 0.04f, q.ms + q.dura, h * (0.05f + 0.12f * azar.nextFloat()), s * (0.09f + 0.05f * azar.nextFloat()))
            }
        }
        return Escrito(s, palabras, gotas).also { hechos[i] = it }
    }

    override fun prepara(ms: Long) {
        val i = mira ?: versos.cual(ms)
        for (j in i - 1..i + 2) escrito(j)
    }

    /** [van] = cuántas palabras ya se escribieron al entrar. [suelto] = se lee por su cuenta: completo, más tenue y sin escurrir. */
    private fun pon(c: Canvas, i: Int, seVe: Float, ms: Long, van: Float = 999f, suelto: Boolean = false) {
        if (seVe <= 0f) return
        val e = escrito(i) ?: return
        porLetra.textSize = e.tamano
        porLetra.strokeWidth = e.tamano * 0.065f
        orilla.textSize = e.tamano
        orilla.strokeWidth = e.tamano * 0.065f + 3.2f * dp
        val fuerza = if (suelto) 0.62f * seVe else seVe
        e.palabras.forEachIndexed { n, q ->
            val llega = (van * e.palabras.size - n).coerceIn(0f, 1f)
            val va = min(llega, if (suelto) 1f else ((ms - q.de.ms + 80) / (q.de.dura * 0.9f)).coerceIn(0f, 1f))
            val m = e.tamano * 0.14f
            if (va < 1f && !suelto) { porLetra.alpha = (52 * seVe * llega).toInt(); c.drawText(q.texto, q.x, q.y, porLetra) }
            if (va <= 0f) return@forEachIndexed
            if (va < 1f) { c.save(); c.clipRect(q.x - m, q.y - e.tamano * 1.1f, q.x - m + (q.ancho + m * 2) * va, q.y + e.tamano * 0.5f) }
            orilla.color = ((72 * fuerza).toInt() shl 24)
            c.drawText(q.texto, q.x, q.y + 0.4f * dp, orilla)
            porLetra.alpha = (255 * fuerza).toInt()
            c.drawText(q.texto, q.x, q.y, porLetra)
            if (va < 1f) c.restore()
        }
        if (suelto || van < 1f) return
        for (g in e.gotas) {
            val t = (ms - g.desde) / 1000f
            if (t <= 0f) continue
            gota.strokeWidth = g.grosor
            gota.alpha = (255 * seVe).toInt()
            c.drawLine(g.x, g.y - 4 * dp, g.x, g.y + g.largo * (1 - exp(-t * 0.55f)), gota)
        }
    }

    override fun dibuja(c: Canvas, ms: Long, dt: Float, k: Float) {
        if (k >= 1f) c.drawBitmap(vidrio, 0f, 0f, null) else empieza(c, k)
        val van = trazos.iterator()
        while (van.hasNext()) {
            val t = van.next()
            if (t !== actual) t.edad += dt
            if (t.edad >= DURA_LIMPIO) { van.remove(); continue }
            limpio.alpha = (255 * min(1f, (DURA_LIMPIO - t.edad) / 5f) * parejo((k - 0.7f) / 0.3f)).toInt()
            c.drawPath(t.linea, limpio)
        }
        if (mira != leido) { salia = leido; leido = mira; desdeCambio = 0f }
        desdeCambio += dt
        seMueve = trazos.isNotEmpty() || desdeCambio < 0.3f
        val escritas = if (k >= 1f) 999f else (k - 0.72f) / 0.28f
        if (escritas <= 0f) return
        val entra = parejo(desdeCambio / 0.25f)
        val sale = 1f - parejo(desdeCambio / 0.18f)
        val lee = mira
        if (lee != null) pon(c, lee, entra, ms, escritas, suelto = true) else conLaCancion(c, ms, entra, escritas)
        if (sale > 0f) salia.let { if (it != null) pon(c, it, sale, ms, suelto = true) else if (lee != null) conLaCancion(c, ms, sale, escritas) }
    }

    /** El verso que suena, con el de antes borrándose. */
    private fun conLaCancion(c: Canvas, ms: Long, seVe: Float, van: Float) {
        val i = versos.cual(ms)
        val v = versos.getOrNull(i) ?: return
        val desde = v.ms - ADELANTO_VERSO
        if (v.esMusica) {
            val antes = versos.getOrNull(i - 1) ?: return
            pon(c, i - 1, seVe * (1f - parejo((ms - antes.fin) / 2400f)), ms, van)
        } else {
            pon(c, i - 1, seVe * (1f - parejo((ms - desde) / 240f)), ms, van)
            val sigue = versos.getOrNull(i + 1)
            // Se empieza a empañar en cuanto se acaba de cantar.
            val tarda = if (sigue != null && !sigue.esMusica) 500f else 9000f
            pon(c, i, seVe * parejo((ms - v.ms + 120) / 400f) * (1f - parejo((ms - v.fin - 20) / tarda) * 0.45f), ms, van)
        }
    }

    /** La portada crece desde su marco y el vaho la cierra de las orillas al centro. */
    private fun empieza(c: Canvas, k: Float) {
        val a = vaiven(k / 0.52f)
        ve.entre(marco.donde, pantalla, a)
        cuadro.entre(cuadroDelMarco(), lleno, a)
        val r = marco.radio * (1f - a)
        ponPortada(c, cuadro, ve, r, llega(k))
        val u = parejo((k - 0.3f) / 0.52f)
        if (u <= 0f) return
        val q = entre(1.3f, -0.35f, u)
        val hasta = IntArray(9) { (255 * parejo((it / 8f - q) / 0.35f)).toInt() shl 24 }
        val cierra = RadialGradient(w / 2, h * 0.4f, hypot(w, h) * 0.575f, hasta, null, Shader.TileMode.CLAMP)
        empana.shader = ComposeShader(delVidrio, cierra, PorterDuff.Mode.DST_IN)
        c.drawRoundRect(ve, r, r, empana)
    }

    override fun apoya(x: Float, y: Float) { actual = null }

    override fun arrastra(x: Float, y: Float, dy: Float) {
        var t = actual
        // Uno larguísimo tarda en dibujarse: se parte.
        if (t == null || t.puntos > 80) { t = Trazo(t?.x ?: x, t?.y ?: y); actual = t; trazos += t; if (trazos.size > 16) trazos.removeAt(0) }
        if (hypot(x - t.x, y - t.y) < 3 * dp) return
        t.linea.quadTo(t.x, t.y, (t.x + x) / 2, (t.y + y) / 2)
        t.x = x
        t.y = y
        t.puntos++
        seMueve = true
    }

    override fun suelta(dy: Float, vy: Float) { actual = null }
    override fun toca(x: Float, y: Float, ms: Long): Long? = mira?.let(::momento)?.also { sigue() }
    override fun cancela() { actual = null }

    private companion object {
        const val VELO = 0x94E6EBEB.toInt()
        /** Segundos que tarda en volverse a empañar lo que limpiaste. */
        const val DURA_LIMPIO = 9f
    }
}

/** Hace borrosos unos puntos: cada uno queda como el promedio de sus vecinos, a [r] de distancia, a lo ancho y a lo alto. */
internal fun borra(px: IntArray, w: Int, h: Int, r: Int) {
    val fila = IntArray(maxOf(w, h))
    fun pasa(n: Int, donde: (Int) -> Int) {
        for (i in 0 until n) fila[i] = px[donde(i)]
        var a = 0
        var b = 0
        var c = 0
        fun suma(k: Int, s: Int) { val p = fila[k.coerceIn(0, n - 1)]; a += s * ((p shr 16) and 0xFF); b += s * ((p shr 8) and 0xFF); c += s * (p and 0xFF) }
        for (k in -r..r) suma(k, 1)
        val m = 2 * r + 1
        for (i in 0 until n) {
            px[donde(i)] = (0xFF shl 24) or (a / m shl 16) or (b / m shl 8) or c / m
            suma(i + r + 1, 1)
            suma(i - r, -1)
        }
    }
    for (y in 0 until h) pasa(w) { y * w + it }
    for (x in 0 until w) pasa(h) { it * w + x }
}
