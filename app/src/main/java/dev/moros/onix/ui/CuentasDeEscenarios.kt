package dev.moros.onix.ui

import dev.moros.onix.data.CajaDeFigura
import kotlin.math.abs
import kotlin.math.floor

/*
 * Dónde va cada cosa en los Inicios con escenario (EscenariosDeInicio.kt), sin nada de Android. Las medidas son las de una pantalla de 360 de ancho; quien dibuja
 * las estira.
 */

// ── Rendijas ──

/** Lo que mide una tira según a cuántos lugares está de la abierta, antes de repartir lo ancho de la pantalla. */
private val TIRAS = floatArrayOf(240f, 44f, 26f, 14f, 8f)

/** Las tiras de la persiana: dónde empieza cada una y cuánto mide. Siempre llenan [ancho], sean cuantas sean. */
internal class Persiana(val cuantas: Int, val ancho: Float, val hueco: Float) {
    val x = FloatArray(cuantas)
    val w = FloatArray(cuantas)
    private var va = Float.NaN

    /** Las acomoda con [lugar] enfrente (con decimales mientras se mueve). Todas las tiras preguntan por el mismo: la cuenta se hace una vez. */
    fun en(lugar: Float): Persiana {
        if (lugar == va) return this
        va = lugar
        var suma = 0f
        for (i in 0 until cuantas) { w[i] = tira(abs(i - lugar)); suma += w[i] }
        val k = (ancho - hueco * (cuantas - 1)) / suma
        var desde = 0f
        for (i in 0 until cuantas) { w[i] *= k; x[i] = desde; desde += w[i] + hueco }
        return this
    }

    /** Cuál está en ese punto; los huecos son de la más cercana. */
    fun cual(en: Float): Int = (0 until cuantas).firstOrNull { en < x[it] + w[it] + hueco / 2f } ?: (cuantas - 1)

    private fun tira(d: Float): Float {
        val i = floor(d).toInt()
        if (i >= TIRAS.lastIndex) return TIRAS.last()
        return TIRAS[i] + (TIRAS[i + 1] - TIRAS[i]) * (d - i)
    }
}

/** Qué columna de una portada se asoma en una tira cerrada, y qué tanta luz le falta (0 a 1). */
internal class Asomo(val centro: Float, val oscura: Float)

/** Sin una cara, la columna con más cosas que ver y más color; a parejas, la de en medio. [px] = una imagen de [n] de lado. */
internal fun asomoDe(px: IntArray, n: Int, cara: Float?): Asomo {
    val luz = FloatArray(n * n)
    val color = FloatArray(n)
    for (i in px.indices) {
        val p = px[i]
        val r = ((p shr 16) and 0xFF) / 255f; val g = ((p shr 8) and 0xFF) / 255f; val b = (p and 0xFF) / 255f
        luz[i] = 0.299f * r + 0.587f * g + 0.114f * b
        color[i % n] += (maxOf(r, g, b) - minOf(r, g, b)) / n
    }
    val clara = FloatArray(n) { x -> (0 until n).sumOf { luz[it * n + x].toDouble() }.toFloat() / n }
    val cosas = FloatArray(n) { x ->
        var suma = 0f
        for (y in 0 until n) {
            if (y > 0) suma += abs(luz[y * n + x] - luz[(y - 1) * n + x])
            if (x > 0) suma += abs(luz[y * n + x] - luz[y * n + x - 1])
        }
        suma / n
    }
    val gracia = FloatArray(n) { color[it] + 5f * cosas[it] + 0.5f * clara[it] }
    val medio = (n * 0.09f).toInt().coerceAtLeast(1)
    fun ventana(de: FloatArray, c: Int) = (c - medio..c + medio).sumOf { de[it].toDouble() }.toFloat() / (2 * medio + 1)
    val c = cara?.let { (it * n).toInt().coerceIn(medio, n - 1 - medio) }
        ?: ((n * 0.15f).toInt().coerceAtLeast(medio)..(n * 0.85f).toInt().coerceAtMost(n - 1 - medio)).maxBy { ventana(gracia, it) * (1f - 0.35f * abs(it / (n - 1f) - 0.5f) * 2f) }
    return Asomo((c + 0.5f) / n, ((0.24f - ventana(clara, c)) / 0.24f).coerceIn(0f, 1f))
}

/**
 * Cuánto de su fuerza lleva la portada borrosa del fondo, según su luz (0 a 1). Una casi blanca en un tema oscuro, o una casi negra en uno claro, se vuelve una niebla en la que
 * lo escrito ya no se lee: esa va más tenue.
 */
internal fun fuerzaDeBorrosa(luz: Float, oscuro: Boolean): Float =
    if (oscuro) 1f - 0.66f * ((luz - 0.42f) / 0.58f).coerceIn(0f, 1f) else 1f - 0.5f * ((0.16f - luz) / 0.12f).coerceIn(0f, 1f)

// ── Al frente ──

private val PARENTESIS = Regex("""\s*[(\[][^)\]]*[)\]]""")
private val COLABORACION = Regex("""\s+(feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
private val EDICION = Regex("""\s+[-–]\s+.*(remaster|version|versión|vivo|live|remix|edit|mix|session|soundtrack|from |de la |banda sonora|bonus|deluxe|mono|stereo).*$""", RegexOption.IGNORE_CASE)

/** El nombre de una canción para verse enorme: sin con quién va, sin la edición y sin lo que traiga entre paréntesis, si con eso le queda nombre. */
internal fun tituloDeCartel(titulo: String): String {
    val corto = titulo.replace(PARENTESIS, "").replace(COLABORACION, "").replace(EDICION, "").trim()
    val t = if (corto.any { it.isLetterOrDigit() }) corto else titulo.trim()
    if (t.length <= LARGO_DE_CARTEL) return t
    return t.take(LARGO_DE_CARTEL).substringBeforeLast(' ').trimEnd(',', '.', ' ', '-') + "…"
}

private const val LARGO_DE_CARTEL = 56

/** Un título repartido en renglones y de qué tamaño va la letra. [ancho] = lo que mide el más largo con esa letra. */
internal class Cartel(val renglones: List<String>, val tamano: Float, val ancho: Float)

/** El reparto más parejo de unas palabras en [n] renglones y lo que mide el más largo; null = no alcanzan. */
private fun reparto(palabras: List<String>, n: Int, mide: (String) -> Float): Pair<List<String>, Float>? {
    if (palabras.size < n) return null
    if (n == 1) return palabras.joinToString(" ").let { listOf(it) to mide(it) }
    return (1..palabras.size - n + 1).mapNotNull { corte ->
        val primero = palabras.take(corte).joinToString(" ")
        reparto(palabras.drop(corte), n - 1, mide)?.let { (r, ancho) -> listOf(primero) + r to maxOf(mide(primero), ancho) }
    }.minBy { it.second }
}

/**
 * Parte un título para que llene [ancho] sin pasar de [tope]. [mide] = lo ancho de un renglón con letra de tamaño 1. Va en dos renglones si así se hace más grande, y en
 * tres solo si con dos queda chico.
 */
internal fun cartelDe(titulo: String, ancho: Float, tope: Float, mide: (String) -> Float): Cartel {
    val palabras = titulo.split(' ').filter { it.isNotBlank() }
    if (palabras.isEmpty()) return Cartel(emptyList(), tope, 0f)
    fun en(n: Int) = reparto(palabras, n, mide)?.let { (r, w) -> val t = (ancho / w.coerceAtLeast(0.01f)).coerceAtMost(tope); Cartel(r, t, w * t) }
    val uno = en(1)!!
    val dos = en(2)?.takeIf { it.tamano > uno.tamano * 1.15f } ?: uno
    if (dos.tamano >= tope * 0.52f) return dos
    return en(3)?.takeIf { it.tamano > dos.tamano * 1.2f } ?: dos
}

/** Cómo se deja escribir un título: en cuántos renglones y de qué tamaño a qué tamaño. */
internal class PasoDeTitulo(val renglones: Int, val grande: Int, val chico: Int)

/**
 * El primer paso en el que [titulo] cabe en [ancho], repartido parejo y lo más grande que se pueda; null = en ninguno. [letra] = lo que mide de verdad cada tamaño: con la
 * letra del celular en grande, las chicas crecen más que las grandes.
 */
internal fun tituloEn(titulo: String, ancho: Float, pasos: List<PasoDeTitulo>, letra: (Int) -> Float = { it.toFloat() }, mide: (String) -> Float): Cartel? {
    val palabras = titulo.split(' ').filter { it.isNotBlank() }
    for (p in pasos) {
        val (r, w) = reparto(palabras, p.renglones, mide) ?: continue
        val t = (p.grande downTo p.chico).firstOrNull { w * letra(it) <= ancho } ?: continue
        return Cartel(r, t.toFloat(), w * letra(t))
    }
    return null
}

/** Dónde queda una portada para que su figura caiga en su lugar: [lado] de la portada completa y su esquina de arriba a la izquierda. */
internal class Puesta(val lado: Float, val x: Float, val y: Float)

/**
 * Al frente: la cabeza en [cabeza] y el cuerpo hasta [piso], donde ya se está deshaciendo. La orilla que cortó la foto queda en la orilla de la pantalla ([ancho]): así
 * no se ve cortada. Una [suelta] (con sus orillas desvanecidas) va siempre en medio.
 */
internal fun alFrente(c: CajaDeFigura, cabeza: Float, ancho: Float, piso: Float, suelta: Boolean = !c.cortaIzquierda && !c.cortaDerecha): Puesta {
    var lado = if (suelta) (LADO_NORMAL * 0.78f / c.ancho).coerceIn(LADO_NORMAL, LADO_NORMAL * 1.15f) else LADO_NORMAL
    if (cabeza + c.alto * lado < piso) lado = ((piso - cabeza) / c.alto).coerceIn(lado, LADO_NORMAL * 1.25f)
    if (suelta) lado = minOf(lado, (ancho - 8f) / c.ancho)
    else if (c.cortaIzquierda && c.cortaDerecha) lado = maxOf(lado, ancho)
    val y = maxOf(cabeza - c.arriba * lado, piso - c.abajo * lado)
    val x = when {
        suelta -> (ancho - c.ancho * lado) / 2f - c.izquierda * lado
        c.cortaIzquierda && c.cortaDerecha -> (ancho - lado) / 2f
        c.cortaIzquierda -> 0f
        else -> ancho - lado
    }
    return Puesta(lado, x, y)
}

private const val LADO_NORMAL = 360f

// ── El grupo y Se asoma ──

/** Cuánto mide una figura para pararse en algo: [parada] si llega hasta abajo de su foto; si no, un poco menos, o [echada] si es más ancha que alta. */
internal fun altoDeFigura(c: CajaDeFigura, parada: Float, echada: Float, anchoMaximo: Float): Float {
    val alto = if (c.parada) parada else if (c.forma < 0.8f) parada * 0.95f else echada
    return minOf(alto, anchoMaximo / c.forma)
}

/** A cuántos puntos del centro va quien está a [d] lugares del que está al frente. */
internal fun lugarEnGrupo(d: Float): Float = (if (d < 0f) -1f else 1f) * (minOf(abs(d), 1f) * 116f + (abs(d) - 1f).coerceAtLeast(0f) * 76f)

/** A cuántos lugares del que está al frente está quien se ve a [x] puntos del centro: los de adelante tapan a los de atrás. */
internal fun cualDelGrupo(x: Float): Int = (if (abs(x) < 58f) 0 else if (abs(x) < 178f) 1 else if (abs(x) < 254f) 2 else 3) * (if (x < 0f) -1 else 1)

/** De qué tamaño se ve, según qué tan atrás está. */
internal fun tamanoEnGrupo(d: Float): Float = if (abs(d) < 1f) 1f - 0.3f * abs(d) else 0.7f - 0.1f * (abs(d) - 1f)

/** Un renglón junto al que se para una figura: de qué altura a qué altura va y hasta dónde llega. */
internal class AlLado(val de: Float, val a: Float, val hasta: Float)

/** Dónde se asoma una figura en su tarjeta: su alto y dónde empieza. */
internal class Asomada(val alto: Float, val x: Float)

/**
 * La figura de una tarjeta de [ancho] × [tarjeta], parada en su orilla de abajo: con la cabeza cerca de [CABEZA_ASOMADA], corrida lo que haga falta para no tapar lo
 * escrito y, si ni así, más chica. [orilla] = dónde empieza en cada altura (de arriba a abajo, 0..1 de su ancho). La que la foto cortó de la derecha nunca se despega
 * de la orilla de la tarjeta.
 */
internal fun alAsomarse(c: CajaDeFigura, centroCabeza: Float, orilla: FloatArray, escritos: List<AlLado>, ancho: Float, tarjeta: Float): Asomada {
    var sale = Asomada(0f, 0f)
    for (k in 0..5) {
        val alto = altoDeFigura(c, 252f - 16f * k, 150f - 8f * k, 288f - 16f * k)
        val mide = alto * c.forma
        val cabeza = (centroCabeza - c.izquierda) / c.ancho * mide
        var x = CABEZA_ASOMADA - cabeza
        x = if (c.cortaDerecha) maxOf(x, ancho - mide) else minOf(x, ancho - mide + 12f)
        for (e in escritos) for (n in orilla.indices) {
            val y = tarjeta - alto + (n + 0.5f) / orilla.size * alto
            if (y > e.de - 4f && y < e.a + 4f && orilla[n] < 1f) x = maxOf(x, e.hasta + 8f - orilla[n] * mide)
        }
        sale = Asomada(alto, x)
        if (x + cabeza <= CABEZA_ASOMADA_MAX && x + mide <= ancho + mide * 0.3f) return sale
    }
    return sale
}

private const val CABEZA_ASOMADA = 205f
private const val CABEZA_ASOMADA_MAX = 248f
