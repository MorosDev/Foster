package dev.moros.onix.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.asin
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private const val W = ANCHO_HOJA
private const val H = ALTO_HOJA
private const val GRADOS = 57.29578f

private fun lisa(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
private fun raya(color: Int, grosor: Float) = lisa(color).apply { style = Paint.Style.STROKE; strokeWidth = grosor }

/** Los versos van grabados en el disco, uno por surco, y se encienden cuando la aguja pasa por ellos. */
internal class HojaSurco(d: DatosDeVersos, par: Par, escala: Float) : HojaDeVersos(d, par, escala) {
    private class Letra(val texto: String, val ancho: Float)
    private class Palabra(val palabra: PalabraViva, val letras: List<Letra>)
    private class Surco(val verso: VersoVivo, val palabras: List<Palabra>, val radio: Float, val tamano: Float, val giro: Float)

    private val tinta = d.tipos.angosta(100f)
    private val encendida = d.colores.honda.letra
    private val surcos: List<Surco> = run {
        val alta = Rect().also { tinta.getTextBounds("H", 0, 1, it) }.height() / 100f
        val versos = d.escogidos
        // Un anillo por verso, lo más grande que se alcance a ver sin salirse de la orilla.
        val cabe = when (versos.size) { 1 -> 58f; 2 -> 46f; 3 -> 38f; else -> 33f }
        var r = R - 12
        versos.map { v ->
            val palabras = v.palabras.map { p ->
                val limpia = p.texto.uppercase().filterNot { it == ',' || it == '.' }.ifEmpty { p.texto }
                Palabra(p, letras(limpia).map { Letra(it, tinta.measureText(it) / 100f) })
            }
            val largo = palabras.sumOf { p -> p.letras.sumOf { it.ancho.toDouble() } }.toFloat() + (palabras.size - 1) * ESPACIO
            val medio = r - cabe * 0.4f
            val seVe = 2 * min(1.25f, asin(min(1f, (W / 2 - 14) / (medio + cabe * 0.35f))))
            val z = min(cabe / alta * 0.92f, seVe * medio / largo)
            val radio = r - z * alta
            r = radio - max(9f, z * 0.3f)
            Surco(v, palabras, radio, z, largo * z / radio)
        }
    }
    private val fondo = Capa(W, H) { c ->
        c.drawColor(par.fondo)
        c.drawRect(0f, 0f, W, H, Paint().apply { shader = RadialGradient(W / 2, 320f, 430f, intArrayOf(negro(0.33f), negro(0.33f), negro(0f)), floatArrayOf(0f, 0.28f, 1f), Shader.TileMode.CLAMP) })
        c.translate(W / 2, CENTRO)
        c.drawCircle(0f, 9f, R - 1, sombra(17f, negro(0.6f)))
        vinilo(c, R, ETIQUETA + 2)
    }
    private val etiqueta = Capa(ETIQUETA * 2, ETIQUETA * 2) { c ->
        c.save()
        c.clipPath(Path().apply { addCircle(ETIQUETA, ETIQUETA, ETIQUETA - 1, Path.Direction.CW) })
        ponFoto(c, foto(ETIQUETA * 2), 0f, 0f, ETIQUETA * 2)
        c.restore()
        c.drawCircle(ETIQUETA, ETIQUETA, ETIQUETA - 1, raya(negro(0.53f), 2f))
        c.drawCircle(ETIQUETA, ETIQUETA, 5.2f, lisa(par.fondo))
    }
    // El brazo sale de abajo: arriba taparía los versos.
    private val brazo = Capa(ANCHO_BRAZO, ALTO_BRAZO) { c ->
        c.translate(PIVOTE_X, PIVOTE_Y)
        val tubo = Path().apply { moveTo(0f, 0f); lineTo(0f, -150f); lineTo(-30f, -196f) }
        val cabeza = RectF(-9f, -30f, 9f, 6f)
        fun enCabeza(dx: Float, dy: Float, p: Paint) { c.save(); c.translate(-32f + dx, -199f + dy); c.rotate(-0.58f * GRADOS); c.drawRoundRect(cabeza, 3f, 3f, p); c.restore() }
        fun redondo(p: Paint) = p.apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        c.save(); c.translate(3f, 4f)
        c.drawPath(tubo, redondo(sombra(4f, negro(0.6f))).apply { strokeWidth = 6f })
        c.drawCircle(0f, 4f, 25f, sombra(6f, negro(0.6f)))
        c.restore()
        enCabeza(3f, 4f, sombra(4f, negro(0.6f)))
        c.drawPath(tubo, redondo(lisa(0xFFCFCFD3.toInt())).apply { strokeWidth = 6f })
        c.drawPath(Path().apply { moveTo(-1.4f, -6f); lineTo(-1.4f, -149f); lineTo(-30f, -193f) }, redondo(lisa(Color.WHITE)).apply { strokeWidth = 1.4f })
        enCabeza(0f, 0f, lisa(0xFF1B1B1D.toInt()))
        c.drawCircle(0f, 4f, 25f, lisa(0xFF1B1B1D.toInt()))
        c.drawCircle(0f, 4f, 12f, lisa(0xFFCFCFD3.toInt()))
    }
    private val credito = Credito(20f, 590f, 264f, par.letra)

    override fun pinta(c: Canvas, ms: Long) {
        fondo.pon(c)
        c.save()
        c.translate(W / 2, CENTRO)
        c.save()
        // Se cuenta desde el final: en la imagen la portada queda derecha.
        c.rotate((ms - hasta) / 1000f * 0.55f * GRADOS)
        etiqueta.pon(c, -ETIQUETA, -ETIQUETA)
        c.restore()
        surcos.forEach { s ->
            tinta.textSize = s.tamano
            val llega = (ms - s.verso.ms + 1000f) / (s.verso.fin - s.verso.ms + 1000f)
            var q = -s.giro / 2 + entre(0.16f, 0f, parejo(llega))
            s.palabras.forEach { p ->
                tinta.color = mezclaDe(APAGADO, encendida, cantada(p.palabra, ms, 180f))
                p.letras.forEach { l ->
                    val ancho = l.ancho * s.tamano
                    val angulo = ancho / s.radio
                    c.save()
                    c.rotate((q + angulo / 2) * GRADOS)
                    c.drawText(l.texto, -ancho / 2, -s.radio, tinta)
                    c.restore()
                    q += angulo
                }
                q += ESPACIO * s.tamano / s.radio
            }
        }
        c.restore()
        c.save()
        c.translate(W - 34, H - 74)
        val u = ((ms - desde).toFloat() / (hasta - desde).coerceAtLeast(1)).coerceIn(0f, 1f)
        c.rotate((-0.1f - 0.09f * u) * GRADOS)
        brazo.pon(c, -PIVOTE_X, -PIVOTE_Y)
        c.restore()
        credito.pon(c)
    }

    private companion object {
        const val R = 262f
        const val CENTRO = 318f
        const val ETIQUETA = 76f
        const val ESPACIO = 0.24f
        const val APAGADO = 0xFF5C5A5C.toInt()
        const val ANCHO_BRAZO = 128f
        const val ALTO_BRAZO = 296f
        const val PIVOTE_X = 80f
        const val PIVOTE_Y = 248f
        /** De a una letra con sus acentos: separarlos los dejaría volando en la curva. */
        fun letras(t: String): List<String> = java.text.BreakIterator.getCharacterInstance().run {
            setText(t)
            var de = first()
            generateSequence { next().takeIf { it != java.text.BreakIterator.DONE }?.let { a -> t.substring(de, a).also { de = a } } }.toList()
        }
    }
}

/** El disco sale de su portada mientras suena. */
internal class HojaFunda(d: DatosDeVersos, par: Par, escala: Float) : HojaDeVersos(d, par, escala) {
    private val disco = Capa(CAJA_DISCO, CAJA_DISCO) { c ->
        c.translate(CAJA_DISCO / 2, CAJA_DISCO / 2)
        c.drawCircle(3f, 6f, R - 2, sombra(10f, negro(0.46f)))
        vinilo(c, R, ETIQUETA + 1)
    }
    private val etiqueta = Capa(ETIQUETA * 2, ETIQUETA * 2) { c ->
        c.save()
        c.clipPath(Path().apply { addCircle(ETIQUETA, ETIQUETA, ETIQUETA - 0.5f, Path.Direction.CW) })
        ponFoto(c, foto(ETIQUETA * 2), 0f, 0f, ETIQUETA * 2)
        c.restore()
        c.drawCircle(ETIQUETA, ETIQUETA, ETIQUETA - 1, raya(negro(0.53f), 1.5f))
        c.drawCircle(ETIQUETA, ETIQUETA, 2.4f, lisa(par.fondo))
    }
    private val funda = Capa(S + AIRE * 2, S + AIRE * 2) { c ->
        c.translate(AIRE, AIRE)
        c.drawRect(0f, 8f, S, S + 8, sombra(13f, negro(0.4f)))
        ponFoto(c, foto(S), 0f, 0f, S)
        // El filo del cartón y la boca por donde sale el disco.
        c.drawRect(S - 5, 0f, S, S, Paint().apply { shader = LinearGradient(S - 5, 0f, S, 0f, negro(0f), negro(0.4f), Shader.TileMode.CLAMP) })
        c.drawRect(0f, 0f, 1f, S, lisa(blanco(0.25f)))
        c.drawRect(0f, 0f, S, 0.7f, lisa(blanco(0.25f)))
    }
    private val sombraDeFunda = Paint().apply { shader = LinearGradient(X + S, 0f, X + S + 26, 0f, negro(0.73f), negro(0f), Shader.TileMode.CLAMP) }
    private val versos = Versos(W - 48, 208f, MedidaDeParrafo(36f, 17f, 1.12f, 0.26f), par.letra)
    private val credito = Credito(24f, 584f, 312f, par.letra)
    private val orilla = Path()

    override fun pinta(c: Canvas, ms: Long) {
        c.drawColor(par.fondo)
        val t = (ms - desde) / 1000f
        val x = X + S - R - 3 + parejo(t / 1.3f) * 80
        val y = Y + S / 2
        disco.pon(c, x - CAJA_DISCO / 2, y - CAJA_DISCO / 2)
        c.save()
        c.translate(x, y)
        c.rotate(t * 1.5f * GRADOS)
        etiqueta.pon(c, -ETIQUETA, -ETIQUETA)
        c.restore()
        c.save()
        orilla.rewind()
        orilla.addCircle(x, y, R - 1, Path.Direction.CW)
        c.clipPath(orilla)
        c.drawRect(X + S, Y, X + S + 26, Y + S, sombraDeFunda)
        c.restore()
        funda.pon(c, X - AIRE, Y - AIRE)
        versos.pon(c, 24f, 350 + (208 - versos.alto) * 0.3f, ms)
        credito.pon(c)
    }

    private companion object {
        const val S = 240f
        const val X = 24f
        const val Y = 72f
        const val R = 113f
        const val ETIQUETA = 38f
        const val CAJA_DISCO = R * 2 + 48
        const val AIRE = 24f
    }
}

/** El papel de en medio del disco, visto de cerca. Llega girando y se para derecho, como cuando lo detienes con el dedo. */
internal class HojaEtiqueta(d: DatosDeVersos, par: Par, escala: Float) : HojaDeVersos(d, par, escala) {
    private val fondo = Capa(W, H) { c ->
        c.drawColor(0xFF0B0A0B.toInt())
        c.translate(W / 2, CENTRO)
        vinilo(c, 430f, R, 2.2f)
    }
    private val papel = Capa(R * 2, R * 2) { c ->
        c.translate(R, R)
        c.drawCircle(0f, 0f, R - 0.5f, lisa(par.fondo))
        val linea = raya(par.letra, 1f).apply { alpha = 102 }
        c.drawCircle(0f, 0f, R - 9, linea)
        c.drawCircle(0f, 0f, 25f, linea)
        c.drawCircle(0f, 0f, R - 2, raya(negro(0.33f), 3f))
        ponFoto(c, foto(LADO), -LADO / 2, -206f, LADO, 4f)
        fun centrado(t: String, x: Float, base: Float, tamano: Float, peso: Int, cabe: Float, alfa: Int = 255) =
            Renglon(t, d.tipos.deTexto(tamano, peso).apply { color = par.letra; alpha = alfa; textAlign = Paint.Align.CENTER }, cabe).pon(c, x, base)
        centrado(d.titulo, 0f, -86f, 18f, 700, 290f)
        centrado(d.artista, 0f, -65f, 14.5f, 500, 280f, TENUE)
        centrado("Lado A", -112f, 5f, 13f, 600, 120f, TENUE)
        centrado("33⅓ rpm", 112f, 5f, 13f, 600, 120f, TENUE)
        c.drawCircle(0f, 0f, 10f, lisa(0xFF0B0A0B.toInt()))
        c.drawCircle(0f, 0f, 10f, raya(blanco(0.19f), 1f))
    }
    private val versos = Versos(292f, 160f, MedidaDeParrafo(34f, 15f, 1.12f, 0.22f), par.letra)

    override fun pinta(c: Canvas, ms: Long) {
        fondo.pon(c)
        c.save()
        c.translate(W / 2, CENTRO)
        val falta = 1 - frena((ms - desde) / 1100f)
        c.rotate(-1.5f * falta * falta * GRADOS)
        papel.pon(c, -R, -R)
        versos.pon(c, -150f, 38 + (158 - versos.alto) / 2, ms, centrado = 300f)
        c.restore()
        firma(c, (W - 34 * TiposDeVersos.FORMA_FIRMA) / 2, 574f, 34f, Color.WHITE)
    }

    private companion object {
        const val R = 246f
        const val CENTRO = 296f
        const val LADO = 92f
    }
}

/** El verso y ya. */
internal class HojaSencilla(d: DatosDeVersos, par: Par, escala: Float) : HojaDeVersos(d, par, escala) {
    private val foto = Capa(LADO, LADO) { c -> ponFoto(c, foto(LADO), 0f, 0f, LADO, 8f) }
    private val titulo = Renglon(d.titulo, d.tipos.deTexto(19f, 700).apply { color = par.letra }, 210f)
    private val artista = Renglon(d.artista, d.tipos.deTexto(15f, 500).apply { color = par.letra; alpha = TENUE }, 210f)
    private val versos = Versos(W - 48, 356f, MedidaDeParrafo(50f, 20f, 1.08f, 0.3f), par.letra)

    override fun pinta(c: Canvas, ms: Long) {
        c.drawColor(par.fondo)
        foto.pon(c, 24f, 56f)
        titulo.pon(c, 126f, 98f)
        artista.pon(c, 126f, 119f)
        versos.pon(c, 24f, 184 + (356 - versos.alto) / 2, ms)
        firma(c, 24f, 574f, 38f, par.letra)
    }

    private companion object { const val LADO = 88f }
}

/** La portada completa arriba, se funde con su color y el verso va debajo. */
internal class HojaPortada(d: DatosDeVersos, par: Par, escala: Float) : HojaDeVersos(d, par, escala) {
    private val fondo = Capa(W, H) { c ->
        c.drawColor(par.fondo)
        ponFoto(c, foto(W), 0f, 0f, W)
        // En seis pasos y no en dos: con dos se nota la raya donde empieza.
        val pasos = FloatArray(7) { it / 6f }
        val tonos = IntArray(7) { (par.fondo and 0xFFFFFF) or ((255 * parejo(pasos[it])).toInt() shl 24) }
        c.drawRect(0f, 288f, W, W + 1, Paint().apply { shader = LinearGradient(0f, 288f, 0f, W, tonos, pasos, Shader.TileMode.CLAMP) })
    }
    private val versos = Versos(W - 48, 188f, MedidaDeParrafo(38f, 17f, 1.1f, 0.26f), par.letra)
    private val credito = Credito(24f, 584f, 312f, par.letra)

    override fun pinta(c: Canvas, ms: Long) {
        fondo.pon(c)
        versos.pon(c, 24f, 374 + (188 - versos.alto) * 0.4f, ms)
        credito.pon(c)
    }
}

/** La hoja de letras que venía con el disco: lo escogido en tinta y lo demás tenue. */
internal class HojaLibrito(d: DatosDeVersos, par: Par, escala: Float) : HojaDeVersos(d, par, escala) {
    // Los cuatro versos de una canción que habla mucho pueden no caber ni solos: baja la letra.
    private val tamano: Float
    private val renglones: List<List<Corrida>>

    init {
        var z = 20f
        var r = corrida(z)
        while (r.size > caben(z) && z > 10f) { z *= 0.93f; r = corrida(z) }
        tamano = z
        renglones = r
    }

    private fun caben(z: Float) = floor(LUGAR / (z * RENGLON)).toInt()
    private fun corrida(z: Float): List<List<Corrida>> {
        val gruesa = d.tipos.deTexto(z, 800)
        val delgada = d.tipos.deTexto(z, 500)
        return letraCorrida(d.versos, d.cuales, W - 52, caben(z), z * 0.27f) { t, mia -> (if (mia) gruesa else delgada).measureText(t) }
    }

    private val fondo = Capa(W, H) { c ->
        c.drawColor(par.fondo)
        // El doblez del papel.
        c.drawRect(0f, 0f, 34f, H, Paint().apply { shader = LinearGradient(0f, 0f, 34f, 0f, intArrayOf(negro(0.24f), negro(0.08f), negro(0f)), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP) })
    }
    private val mia = d.tipos.deTexto(tamano, 800).apply { color = par.letra }
    private val otra = d.tipos.deTexto(tamano, 500).apply { color = par.letra; alpha = (255 * TENUES).toInt() }
    private val arriba = 52 + (LUGAR - renglones.size * tamano * RENGLON) / 2
    private val credito = Credito(26f, 578f, 308f, par.letra, conFoto = true)

    override fun pinta(c: Canvas, ms: Long) {
        fondo.pon(c)
        renglones.forEachIndexed { i, r ->
            val base = arriba + i * tamano * RENGLON + tamano
            r.forEach { p ->
                val suya = p.palabra?.takeIf { p.mia }
                if (suya != null) mia.alpha = (255 * entre(TENUES, 1f, cantada(suya, ms))).toInt()
                c.drawText(p.texto, 26 + p.x, base, if (suya != null) mia else otra)
            }
        }
        credito.pon(c)
    }

    private companion object {
        const val RENGLON = 1.44f
        const val LUGAR = 500f
        const val TENUES = 0.34f
    }
}
