package dev.moros.onix.data

import dev.moros.onix.data.MascaraDeRecorte.estirar
import dev.moros.onix.data.MascaraDeRecorte.promedio
import dev.moros.onix.data.MascaraDeRecorte.trozos
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Un punto de luz (un faro, una vela, un destello en un arete): dónde está, de izquierda a derecha y de arriba hacia abajo, y cuánto mide (0..1). */
data class Luz(val x: Float, val y: Float, val lado: Float)

/** El cristal de unos lentes: su centro, la mitad de su ancho (en partes de la portada) y qué tan chuecos van, en radianes. */
data class Lente(val x: Float, val y: Float, val radio: Float, val giro: Float)

/**
 * Lo que brilla en una portada, en cuadros de [CuentasDeBrillos.LADO] por renglones, de 0 a 1. [orden] = en qué momento le toca a cada letra; [reflejos] = lo
 * que ya brilla solo (cromo, vidrio, agua, las luces de una ciudad).
 */
internal class QueBrilla(val letras: FloatArray, val orden: FloatArray, val lentes: FloatArray, val reflejos: FloatArray, val luces: List<Luz>, val cristales: List<Lente>)

/**
 * Encuentra lo que puede brillar en una portada, sin Android: el modelo de letras solo dice por dónde va cada renglón y aquí se separa la letra de lo que tiene
 * atrás; los lentes salen de ver de cerca cada cara, y las luces, de su resplandor: un sombrero blanco es igual de claro que un foco, pero no alumbra lo que tiene
 * junto. Lo dudoso se deja fuera: una luz que pasa por un cuadro de fondo se ve peor que ninguna.
 */
internal object CuentasDeBrillos {
    const val LADO = 480
    const val LUCES = 8
    const val CRISTALES = 6
    private const val N = LADO
    /** Más chico que esto (en partes de la portada) no se alcanza a ver. */
    private const val LETRA_CHICA = 0.022f
    /** Un trazo mide de ancho menos de dos veces esto, en partes de lo alto de su letra. */
    private const val MEDIO_TRAZO = 0.23f

    /** Lo que vio el modelo de letras en una copia de la portada de [lado] puntos. [seguro] = desde cuánto se le cree. */
    class Vista(val lado: Int, val visto: FloatArray, val seguro: Float)

    /** Un pedazo de la portada: todo lo de un renglón se hace nada más ahí. */
    private class Ventana(val x0: Int, val y0: Int, val w: Int, val h: Int) {
        val puntos get() = w * h
        fun enFoto(i: Int) = (y0 + i / w) * N + x0 + i % w
    }

    private class Renglon(val v: Ventana, val dentro: BooleanArray, /** Qué tan alta es su letra (0..1). */ val alto: Float)

    /** Un renglón ya separado: [letra] = qué tanto es letra cada punto de su ventana; [tinta] y [fondo] sus dos colores, si son nada más dos. */
    private class Separado(val r: Renglon, val letra: FloatArray, val tinta: FloatArray?, val fondo: FloatArray?) {
        val izq: Float
        val der: Float
        val medio: Float
        val alto: Float
        init {
            var a = N; var b = 0; var c = N; var d = 0; var sy = 0L; var van = 0
            for (i in r.dentro.indices) if (r.dentro[i]) { val x = r.v.x0 + i % r.v.w; val y = r.v.y0 + i / r.v.w; a = min(a, x); b = max(b, x); c = min(c, y); d = max(d, y); sy += y; van++ }
            izq = a.toFloat() / N; der = b.toFloat() / N; alto = (d - c).toFloat() / N; medio = sy.toFloat() / max(1, van) / N
        }
    }

    /**
     * [rojo], [verde] y [azul] de la portada en cuadros de [LADO]. Del modelo de personas ([lado] × [lado]): [accesorios], [cara] y toda la [gente]. [caras] = las que
     * se vieron de cerca.
     */
    fun buscar(
        rojo: FloatArray, verde: FloatArray, azul: FloatArray, vistas: List<Vista>, accesorios: FloatArray, cara: FloatArray, gente: FloatArray, lado: Int, caras: List<Cara> = emptyList(),
    ): QueBrilla {
        val luz = luzDe(rojo, verde, azul)
        val (letras, listos) = separadas(rojo, azul, luz, vistas)
        val cerca = crecer(BooleanArray(N * N) { letras[it] > 0.3f }, N, N, 5)
        val deGente = estirar(gente, lado, N)
        // Una luz de color también alumbra: por su color más fuerte y no nada más por lo clara.
        val brillo = FloatArray(N * N) { 0.55f * maxOf(rojo[it], verde[it], azul[it]) + 0.45f * luz[it] }
        val (lentes, cristales) = lentes(estirar(accesorios, lado, N), estirar(cara, lado, N), caras, luz, letras)
        return QueBrilla(letras, ordenar(listos), lentes, loQueYaBrilla(brillo, cerca, deGente), luces(brillo, cerca, deGente), cristales)
    }

    // ── Letras ──

    /** Nada más qué tanto es letra cada punto, como en [buscar]. */
    fun letras(rojo: FloatArray, verde: FloatArray, azul: FloatArray, vistas: List<Vista>): FloatArray = separadas(rojo, azul, luzDe(rojo, verde, azul), vistas).first

    private fun luzDe(rojo: FloatArray, verde: FloatArray, azul: FloatArray) = FloatArray(N * N) { 0.299f * rojo[it] + 0.587f * verde[it] + 0.114f * azul[it] }

    private fun separadas(rojo: FloatArray, azul: FloatArray, luz: FloatArray, vistas: List<Vista>): Pair<FloatArray, List<Separado>> {
        // Luz por un lado y color por el otro: dos tonos de la misma luz también son dos colores.
        val foto = arrayOf(luz, FloatArray(N * N) { (rojo[it] - luz[it]) * 0.7f }, FloatArray(N * N) { (azul[it] - luz[it]) * 0.6f })
        val tapa = BooleanArray(N * N)
        val renglones = vistas.flatMap { renglones(it, tapa) }
        val listos = renglones.filter { it.alto >= LETRA_CHICA }.mapNotNull { separar(foto, it, tapa) }.filterNot(::esAviso)
        val letras = FloatArray(N * N)
        for (s in listos) for (i in s.letra.indices) { val j = s.r.v.enFoto(i); letras[j] = max(letras[j], s.letra[i]) }
        return letras to listos
    }

    /** Los renglones que hay en [vista]. El modelo marca nada más el corazón de cada uno, así que se engordan; los que ya estaban en [tapa] no se repiten. */
    private fun renglones(vista: Vista, tapa: BooleanArray): List<Renglon> {
        val t = vista.lado
        val (de, tam) = trozos(vista.visto, t, 0.3f)
        val k = tam.size
        val suma = FloatArray(k); val orilla = IntArray(k)
        val x0 = IntArray(k) { t }; val x1 = IntArray(k); val y0 = IntArray(k) { t }; val y1 = IntArray(k)
        for (i in de.indices) {
            val q = de[i]
            if (q == 0) continue
            val x = i % t; val y = i / t
            suma[q] += vista.visto[i]
            x0[q] = min(x0[q], x); x1[q] = max(x1[q], x); y0[q] = min(y0[q], y); y1[q] = max(y1[q], y)
            if (x == 0 || y == 0 || x == t - 1 || y == t - 1 || de[i - 1] != q || de[i + 1] != q || de[i - t] != q || de[i + t] != q) orilla[q]++
        }
        val sale = ArrayList<Renglon>()
        val e = N.toFloat() / t
        for (q in 1 until k) {
            if (tam[q] < 8 || suma[q] / tam[q] < vista.seguro) continue
            val engorda = tam[q] * 1.6f / max(1, orilla[q])
            val r = max(1, (engorda * e).roundToInt())
            val aire = r + 8
            val vx = (x0[q] * e - aire).toInt().coerceAtLeast(0); val vy = (y0[q] * e - aire).toInt().coerceAtLeast(0)
            val v = Ventana(vx, vy, ((x1[q] + 1) * e + aire).toInt().coerceAtMost(N) - vx, ((y1[q] + 1) * e + aire).toInt().coerceAtMost(N) - vy)
            val nucleo = BooleanArray(v.puntos) { i ->
                val fx = ((v.x0 + i % v.w + 0.5f) / e - 0.5f).coerceIn(0f, t - 1f); val fy = ((v.y0 + i / v.w + 0.5f) / e - 0.5f).coerceIn(0f, t - 1f)
                de[(fy + 0.5f).toInt().coerceAtMost(t - 1) * t + (fx + 0.5f).toInt().coerceAtMost(t - 1)] == q
            }
            val dentro = crecer(nucleo, v.w, v.h, r)
            var suyos = 0; var ajenos = 0
            for (i in dentro.indices) if (dentro[i]) { suyos++; if (tapa[v.enFoto(i)]) ajenos++ }
            if (ajenos > 0.35f * suyos) continue
            for (i in dentro.indices) if (dentro[i]) tapa[v.enFoto(i)] = true
            sale += Renglon(v, dentro, 2 * (tam[q].toFloat() / max(1, orilla[q]) + engorda) / t)
        }
        return sale
    }

    private class Intento(val seSale: Float, val letra: FloatArray, val tinta: FloatArray?, val fondo: FloatArray?)

    /** Dentro de un renglón hay dos colores: el que se ve a su alrededor es el fondo y el otro la letra. null si no queda claro. */
    private fun separar(foto: Array<FloatArray>, r: Renglon, tapa: BooleanArray): Separado? {
        val v = r.v
        val z = r.dentro
        val y = Array(3) { c -> FloatArray(v.puntos) { foto[c][v.enFoto(it)] } }
        val suyos = z.indices.filter { z[it] }.toIntArray()
        val hondo = menguar(z, v.w, v.h, 2)
        val dentro = suyos.filter { !hondo[it] }.toIntArray()
        val gordo = crecer(z, v.w, v.h, 5)
        val fuera = z.indices.filter { gordo[it] && !z[it] && !tapa[v.enFoto(it)] }.toIntArray()
        var mejor: Intento? = null
        for (alrededor in listOf(dentro, fuera)) if (alrededor.size >= 20) dosColores(y, z, suyos, alrededor)?.let { if (it.seSale < (mejor?.seSale ?: 9f)) mejor = it }
        // Atrás hay más de un color (un vestido, un paisaje): la letra es lo que se sale de la luz que la rodea.
        if ((mejor?.seSale ?: 9f) > 0.3f) porSuLuz(y[0], r, suyos, dentro)?.let { if (it.seSale < (mejor?.seSale ?: 9f)) mejor = it }
        val m = mejor ?: return null
        if (m.seSale > (if (m.tinta == null) 0.2f else 0.24f)) return null
        // Un trazo es más angosto que su letra: una mancha más ancha es un pedazo de lo de atrás.
        val radio = max(2, (r.alto * N * MEDIO_TRAZO).roundToInt())
        val fuerte = BooleanArray(v.puntos) { m.letra[it] > 0.5f }
        val mancha = crecer(menguar(fuerte, v.w, v.h, radio), v.w, v.h, radio + 1)
        val quita = promediar(FloatArray(v.puntos) { if (mancha[it] && fuerte[it]) 1f else 0f }, v.w, v.h, 1)
        val letra = FloatArray(v.puntos) { if (mancha[it]) m.letra[it] * (1f - quita[it]) else m.letra[it] }
        if (letra.count { it > 0.5f } < 0.35f * fuerte.count { it }) return null
        return Separado(r, letra, m.tinta, m.fondo)
    }

    private fun dosColores(y: Array<FloatArray>, z: BooleanArray, suyos: IntArray, alrededor: IntArray): Intento? {
        var f = FloatArray(3) { c -> FloatArray(alrededor.size) { y[c][alrededor[it]] }.also { it.sort() }.let { it[it.size / 2] } }
        fun lejos(i: Int, de: FloatArray): Float { var s = 0f; for (c in 0..2) { val d = y[c][i] - de[c]; s += d * d }; return sqrt(s) }
        val d = FloatArray(suyos.size) { lejos(suyos[it], f) }
        val enOrden = d.copyOf().also { it.sort() }
        if (enOrden[(enOrden.size * 0.92f).toInt().coerceAtMost(enOrden.size - 1)] < 0.12f) return null
        val corte = enOrden[(enOrden.size * 0.85f).toInt().coerceAtMost(enOrden.size - 1)]
        fun medio(si: (Int) -> Boolean): FloatArray? {
            val s = FloatArray(3); var van = 0
            for (q in suyos.indices) if (si(q)) { for (c in 0..2) s[c] += y[c][suyos[q]]; van++ }
            return if (van < 4) null else FloatArray(3) { s[it] / van }
        }
        var k = medio { d[it] >= corte } ?: return null
        for (vuelta in 0 until 6) {
            val deLetra = BooleanArray(suyos.size) { lejos(suyos[it], k) < lejos(suyos[it], f) }
            val a = medio { deLetra[it] } ?: break
            val b = medio { !deLetra[it] } ?: break
            k = a; f = b
        }
        val v = FloatArray(3) { k[it] - f[it] }
        val v2 = v[0] * v[0] + v[1] * v[1] + v[2] * v[2]
        if (v2 < 0.12f * 0.12f) return null
        val letra = FloatArray(z.size) { i ->
            var x = 0f
            for (c in 0..2) x += (y[c][i] - f[c]) * v[c]
            x /= v2
            // Lejos de la línea entre los dos colores es otra cosa (la cara de alguien, un adorno).
            var s = 0f
            for (c in 0..2) { val e = y[c][i] - f[c] - x * v[c]; s += e * e }
            ((x - 0.3f) / 0.45f).coerceIn(0f, 1f) * (1.7f - sqrt(s) / 0.14f).coerceIn(0f, 1f)
        }
        val seSale = alrededor.count { letra[it] > 0.5f } / alrededor.size.toFloat()
        val llena = suyos.count { letra[it] > 0.5f } / suyos.size.toFloat()
        if (llena <= 0.06f || llena >= 0.78f) return null
        for (i in z.indices) if (!z[i]) letra[i] = 0f
        return Intento(seSale, letra, k, f)
    }

    private fun porSuLuz(luz: FloatArray, r: Renglon, suyos: IntArray, orilla: IntArray): Intento? {
        val v = r.v
        val radio = max(3, (r.alto * N * 0.6f).toInt())
        val suave = promediar(promediar(luz, v.w, v.h, radio), v.w, v.h, radio)
        var s = 0f
        for (i in suyos) { val e = luz[i] - suave[i]; if (abs(e) > 0.08f) s += e }
        val lado = if (s < 0) -1f else 1f
        val letra = FloatArray(v.puntos) { if (r.dentro[it]) (((luz[it] - suave[it]) * lado - 0.06f) / 0.1f).coerceIn(0f, 1f) else 0f }
        val llena = suyos.count { letra[it] > 0.5f } / suyos.size.toFloat()
        if (llena <= 0.06f || llena >= 0.7f || orilla.isEmpty()) return null
        return Intento(orilla.count { letra[it] > 0.5f } / orilla.size.toFloat(), letra, null, null)
    }

    /** La etiqueta de contenido explícito: chiquita, en una esquina y en blanco y negro. No es parte del dibujo de la portada. */
    private fun esAviso(s: Separado): Boolean {
        val a = s.tinta ?: return false
        val b = s.fondo ?: return false
        val x = (s.izq + s.der) / 2
        return s.der - s.izq < 0.2f && s.alto < 0.16f && min(x, 1 - x) < 0.17f && min(s.medio, 1 - s.medio) < 0.17f &&
            maxOf(abs(a[1]), abs(a[2]), abs(b[1]), abs(b[2])) < 0.06f && abs(a[0] - b[0]) > 0.45f
    }

    /** En qué momento le toca a cada punto: los renglones de arriba hacia abajo, y cada uno de izquierda a derecha. Los que van a la misma altura son uno solo. */
    private fun ordenar(listos: List<Separado>): FloatArray {
        val filas = ArrayList<ArrayList<Separado>>()
        for (s in listos.sortedBy { it.medio }) {
            val u = filas.lastOrNull()?.first()
            if (u != null && s.medio - u.medio < 0.5f * max(s.r.alto, u.r.alto)) filas.last() += s else filas += arrayListOf(s)
        }
        val total = listos.sumOf { (it.der - it.izq).toDouble() }.toFloat().coerceAtLeast(1e-3f)
        val orden = FloatArray(N * N)
        val cuanto = IntArray(N * N)
        var va = 0f
        for (s in filas.flatMap { f -> f.sortedBy { it.izq } }) {
            // Llega un poco más allá de sus letras, porque el resplandor también se sale de ellas. Donde se enciman dos, manda la que está dentro.
            val v = s.r.v
            val g = Ventana(max(0, v.x0 - 16), max(0, v.y0 - 16), min(N, v.x0 + v.w + 16) - max(0, v.x0 - 16), min(N, v.y0 + v.h + 16) - max(0, v.y0 - 16))
            for (i in 0 until g.puntos) {
                val x = g.x0 + i % g.w; val y = g.y0 + i / g.w
                val j = y * N + x
                val suyo = x in v.x0 until v.x0 + v.w && y in v.y0 until v.y0 + v.h && s.r.dentro[(y - v.y0) * v.w + x - v.x0]
                val vale = if (suyo) 2 else 1
                if (vale <= cuanto[j]) continue
                cuanto[j] = vale
                orden[j] = (va + (x.toFloat() / N - s.izq).coerceIn(0f, s.der - s.izq)) / total
            }
            va += s.der - s.izq
        }
        return orden
    }

    // ── Lentes ──

    /** Los de cada cara que se pudo ver de cerca y, donde el modelo no vio una (de perfil, muy chica), los oscuros que se notan de lejos. */
    private fun lentes(accesorios: FloatArray, cara: FloatArray, caras: List<Cara>, luz: FloatArray, letras: FloatArray): Pair<FloatArray, List<Lente>> {
        val mapa = FloatArray(N * N)
        val cristales = ArrayList<Lente>()
        for (c in caras) puestos(c, letras, mapa, cristales)
        val (de, tam) = trozos(accesorios, N, 0.45f)
        for (q in 1 until tam.size) {
            if (tam[q] < N * N * 0.0006f || tam[q] > N * N * 0.06f) continue
            val suyo = BooleanArray(N * N) { de[it] == q }
            var claro = 0f; var x0 = N; var x1 = 0; var y0 = N; var y1 = 0; var ya = false
            for (i in suyo.indices) if (suyo[i]) {
                claro += luz[i]; val x = i % N; val y = i / N
                x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
                if (mapa[i] > 0f) ya = true
            }
            val w = x1 - x0 + 1f; val h = y1 - y0 + 1f
            // De lejos solo se distinguen los oscuros: lo claro que toca una cara casi siempre es una flor, una mano o la orilla de la foto.
            if (ya || claro / tam[q] > 0.3f || w < h * 0.7f || w > h * 5 || tam[q] < 0.4f * w * h) continue
            val gordo = crecer(suyo, N, N, 4)
            var junto = 0; var deCara = 0
            for (i in gordo.indices) if (gordo[i] && !suyo[i]) { junto++; if (cara[i] > 0.4f) deCara++ }
            if (junto == 0 || deCara < 0.42f * junto) continue
            val cerca = crecer(suyo, N, N, 2)
            for (i in cerca.indices) if (cerca[i]) mapa[i] = max(mapa[i], ((accesorios[i] - 0.25f) / 0.35f).coerceIn(0f, 1f))
            val medio = (y0 + h / 2) / N
            if (w < h * 1.7f) cristales += Lente((x0 + w / 2) / N, medio, w / 2 / N, 0f)
            else for (k in listOf(0.25f, 0.75f)) cristales += Lente((x0 + w * k) / N, medio, w / 4 / N, 0f)
        }
        return mapa to cristales.take(CRISTALES)
    }

    /** Si [c] trae lentes, sus dos cristales. Se notan en los ojos y en lo que los une encima de la nariz: en unos de armazón delgado, casi nada más ahí. */
    private fun puestos(c: Cara, letras: FloatArray, mapa: FloatArray, cristales: MutableList<Lente>) {
        val m = c.marcas
        val d = m.entreOjos
        val co = cos(m.giro); val se = sin(m.giro)
        /** El promedio de [de] en un óvalo alrededor de ese lugar, derecho con la cara. */
        fun ovalo(x: Float, y: Float, ancho: Float, alto: Float, de: (Float, Float) -> Float): Float {
            var s = 0f; var van = 0
            for (a in -6..6) for (b in -6..6) {
                if (a * a + b * b > 36) continue
                val u = a / 6f * ancho * d; val v = b / 6f * alto * d
                s += de(x + u * co - v * se, y + u * se + v * co); van++
            }
            return s / van
        }
        fun enFoto(x: Float, y: Float) = (y * N).toInt().coerceIn(0, N - 1) * N + (x * N).toInt().coerceIn(0, N - 1)
        // El cristal cae tantito más abajo que el ojo.
        val ojos = listOf(m.izqX to m.izqY, m.derX to m.derY).map { (x, y) -> (x - se * d * 0.05f) to (y + co * d * 0.05f) }
        val tapan = ojos.map { (x, y) -> ovalo(x, y, 0.42f, 0.34f, c::accesorio) }
        val puente = ovalo((m.izqX + m.derX) / 2, (m.izqY + m.derY) / 2, 0.15f, 0.18f, c::accesorio)
        if (min(tapan.min() * 1.5f, 0.6f) + puente <= 0.22f) return
        // Nada en la nariz y apenas algo en los ojos: es la sombra de una gorra.
        if (puente < 0.05f && tapan.max() < 0.4f) return
        // Un título encima de los ojos también es algo puesto.
        if (ojos.any { (x, y) -> ovalo(x, y, 0.42f, 0.34f) { a, b -> letras[enFoto(a, b)] } > 0.15f }) return
        for ((k, o) in ojos.withIndex()) {
            // Unos lentes casi nunca quedan justo sobre los ojos: se corre a donde están de verdad, sin pasarse al otro lado de la nariz.
            var su = 0f; var sv = 0f; var peso = 0.001f
            for (a in -8..8) for (b in -8..8) {
                val u = a / 8f * 0.75f; val v = b / 8f * 0.6f
                if (if (k == 0) u > 0.42f else u < -0.42f) continue
                val hay = c.accesorio(o.first + (u * co - v * se) * d, o.second + (u * se + v * co) * d)
                su += u * hay; sv += v * hay; peso += hay
            }
            val cu = (su / peso).coerceIn(-0.3f, 0.3f) * d; val cv = (sv / peso).coerceIn(-0.1f, 0.4f) * d
            val x = o.first + cu * co - cv * se; val y = o.second + cu * se + cv * co
            // De unos oscuros se ve el cristal completo; de unos transparentes nada más el armazón, y el cristal se imagina.
            val oscuro = ovalo(x, y, 0.42f, 0.34f, c::accesorio) > 0.4f
            val hasta = (d * 0.75f * N).toInt() + 1
            val px = (x * N).toInt(); val py = (y * N).toInt()
            for (j in max(0, py - hasta)..min(N - 1, py + hasta)) for (i in max(0, px - hasta)..min(N - 1, px + hasta)) {
                val ax = (i + 0.5f) / N; val ay = (j + 0.5f) / N
                val u = ((ax - x) * co + (ay - y) * se) / d; val v = ((ay - y) * co - (ax - x) * se) / d
                val lejos = hypot(u / 0.42f, v / 0.33f)
                val hay = if (oscuro) ((c.accesorio(ax, ay) - 0.3f) / 0.3f).coerceIn(0f, 1f) * ((1.8f - lejos) / 0.3f).coerceIn(0f, 1f) else ((1.05f - lejos) / 0.15f).coerceIn(0f, 1f)
                mapa[j * N + i] = max(mapa[j * N + i], hay)
            }
            cristales += Lente(x, y, d * 0.44f, m.giro)
        }
    }

    // ── Luces y reflejos ──

    /**
     * Lo fino y claro sobre algo más oscuro: una cuerda, la orilla del cromo, el agua, las ventanas de una ciudad. Una mancha clara no, aunque sea blanca. En la
     * gente tampoco; y si hay demasiado junto es la textura de la foto (una multitud, un papel arrugado) y se apaga.
     */
    private fun loQueYaBrilla(brillo: FloatArray, letras: BooleanArray, gente: FloatArray): FloatArray {
        val b = tantitoSuave(brillo)
        val sinLoFino = extremo(extremo(b, FINO, min = true), FINO, min = false)
        val o = FloatArray(N * N) {
            if (letras[it]) 0f
            else ((b[it] - sinLoFino[it] - 0.12f) / 0.22f).coerceIn(0f, 1f) * ((b[it] - 0.45f) / 0.25f).coerceIn(0f, 1f) * (1f - gente[it] * 2.5f).coerceIn(0f, 1f)
        }
        val cuanto = promedio(promedio(FloatArray(N * N) { if (o[it] > 0.3f) 1f else 0f }, N, 30), N, 30)
        return FloatArray(N * N) { o[it] * (1.6f - cuanto[it] * 9f).coerceIn(0f, 1f) }
    }

    /** Lo que mide a cada lado lo más ancho que todavía es «fino». */
    private const val FINO = 5

    private fun tantitoSuave(m: FloatArray): FloatArray {
        val a = FloatArray(N * N) { i -> val x = i % N; m[i] * 0.668f + (m[if (x > 0) i - 1 else i] + m[if (x < N - 1) i + 1 else i]) * 0.166f }
        return FloatArray(N * N) { i -> a[i] * 0.668f + (a[if (i >= N) i - N else i] + a[if (i < N * (N - 1)) i + N else i]) * 0.166f }
    }

    /** Lo más oscuro ([min]) o lo más claro en el cuadro de [r] puntos alrededor de cada uno. */
    private fun extremo(m: FloatArray, r: Int, min: Boolean): FloatArray {
        val a = FloatArray(N * N)
        for (y in 0 until N) for (x in 0 until N) {
            var e = m[y * N + x]
            for (k in max(0, x - r)..min(N - 1, x + r)) { val v = m[y * N + k]; if (if (min) v < e else v > e) e = v }
            a[y * N + x] = e
        }
        val o = FloatArray(N * N)
        for (y in 0 until N) for (k in max(0, y - r)..min(N - 1, y + r)) for (x in 0 until N) {
            val v = a[k * N + x]; val i = y * N + x
            if (k == max(0, y - r) || (if (min) v < o[i] else v > o[i])) o[i] = v
        }
        return o
    }

    /** Un lugar que podría ser una luz: qué tan claro es, qué tan claro queda lejos de él y qué tanto [alumbra] a media distancia (0..1). */
    private class Posible(val x: Float, val y: Float, val r: Float, val claro: Float, val lejos: Float, val alumbra: Float, val vale: Float) { var alargada = 1f }

    /**
     * Lo que alumbra: claro en medio y con un resplandor que se va apagando parejo hacia todos lados. Casi nunca vienen solas (velas, focos, luces desenfocadas), así
     * que una sola tiene que ser más clara que muchas juntas. Ni en la piel ni en la ropa: en unos ojos o en unos dientes se ve raro.
     */
    private fun luces(brillo: FloatArray, letras: BooleanArray, gente: FloatArray): List<Luz> {
        val vistas = ArrayList<Posible>()
        for (corte in listOf(0.92f, 0.8f, 0.68f)) {
            val (de, tam) = trozos(brillo, N, corte)
            val k = tam.size
            val sx = FloatArray(k); val sy = FloatArray(k); val suma = FloatArray(k)
            val x0 = IntArray(k) { N }; val x1 = IntArray(k); val y0 = IntArray(k) { N }; val y1 = IntArray(k)
            for (i in de.indices) {
                val q = de[i]
                if (q == 0 || tam[q] > N * N * 0.02f) continue
                val x = i % N; val y = i / N
                sx[q] += x.toFloat(); sy[q] += y.toFloat(); suma[q] += brillo[i]
                x0[q] = min(x0[q], x); x1[q] = max(x1[q], x); y0[q] = min(y0[q], y); y1[q] = max(y1[q], y)
            }
            for (q in 1 until k) {
                val w = x1[q] - x0[q] + 1; val h = y1[q] - y0[q] + 1
                if (tam[q] < 5 || tam[q] > N * N * 0.02f || max(w, h) > 2.2f * min(w, h) + 2 || tam[q] < 0.5f * w * h) continue
                val x = sx[q] / tam[q]; val y = sy[q] / tam[q]
                val i = (y + 0.5f).toInt().coerceAtMost(N - 1) * N + (x + 0.5f).toInt().coerceAtMost(N - 1)
                if (letras[i] || gente[i] > 0.35f) continue
                resplandor(brillo, x, y, sqrt(tam[q] / PI.toFloat()), suma[q] / tam[q])?.let { vistas += it }
            }
        }
        val buenas = ArrayList<Posible>()
        val marca = IntArray(N * N)
        var turno = 0
        for (p in vistas.sortedByDescending { it.vale }) {
            if (buenas.any { hypot(p.x - it.x, p.y - it.y) <= max(14f, 1.2f * (p.r + it.r)) }) continue
            val cerca = mancha(brillo, marca, ++turno, p, 0.5f) ?: continue
            val lejos = mancha(brillo, marca, ++turno, p, 0.3f) ?: continue
            if (cerca.alargada > 2.3f || cerca.llena < 0.72f || cerca.corrida > 0.9f * max(cerca.r, 3f) || lejos.alargada > 3f || lejos.llena < 0.45f) continue
            p.alargada = lejos.alargada
            buenas += p
            if (buenas.size == 20) break
        }
        fun puntos(p: Posible) = 0.7f * min(buenas.size - 1, 6) + 1.2f * min(ln(p.r), 2.3f) - 2.8f * p.alumbra - p.alargada + 0.2f
        return buenas.map { it to puntos(it) }.filter { it.second > 0f }.sortedByDescending { it.second }.take(LUCES).map { (p, _) -> Luz((p.x + 0.5f) / N, (p.y + 0.5f) / N, p.r / N) }
    }

    /** Cómo se va apagando la luz alrededor de un lugar, en cuatro anillos y hacia ocho lados. null si se corta de golpe (es un objeto) o si no contrasta con lo que tiene atrás. */
    private fun resplandor(brillo: FloatArray, x: Float, y: Float, r: Float, claro: Float): Posible? {
        val e = max(r, 4f)
        val hasta = floatArrayOf(max(3f, 0.6f * e), 1.4f * e + 1, 2.4f * e + 2, 4 * e + 2)
        val suma = FloatArray(32); val van = IntArray(32)
        val d = (r + 4 * e + 3).toInt()
        for (j in max(0, y.toInt() - d)..min(N - 1, y.toInt() + d + 1)) for (i in max(0, x.toInt() - d)..min(N - 1, x.toInt() + d + 1)) {
            val dx = i - x; val dy = j - y
            val lejos = hypot(dx, dy) - r
            if (lejos <= 1.5f || lejos > hasta[3]) continue
            val anillo = hasta.indexOfFirst { lejos <= it }
            val c = anillo * 8 + (if (dx > 0) 1 else 0) + (if (dy > 0) 2 else 0) + (if (abs(dx) > abs(dy)) 4 else 0)
            suma[c] += brillo[j * N + i]; van[c]++
        }
        val medio = FloatArray(4); val menos = FloatArray(4)
        for (a in 0..3) {
            val lados = (a * 8 until a * 8 + 8).filter { van[it] > 0 }.map { suma[it] / van[it] }.sorted()
            if (lados.isEmpty()) return null
            medio[a] = (lados[(lados.size - 1) / 2] + lados[lados.size / 2]) / 2; menos[a] = lados.first()
        }
        val fondo = medio[3]
        val contrasta = claro - fondo
        if (contrasta < 0.3f || fondo > 0.6f) return null
        fun parte(v: Float) = (v - fondo) / contrasta
        if (parte(medio[0]) < 0.3f || parte(medio[1]) < 0.12f || parte(menos[0]) < 0.12f || parte(menos[1]) < -0.05f) return null
        return Posible(x, y, r, claro, fondo, parte(medio[1]), contrasta * (parte(medio[0]) + parte(medio[1]) + parte(medio[2]) * 0.5f + parte(menos[0])) * sqrt(min(1f, r / 2.5f)))
    }

    /** La forma de todo lo que alrededor de una luz pasa de cierta claridad. Una luz hace un círculo; el pedazo claro de un brazo, no. */
    private class Mancha(val r: Float, val alargada: Float, val llena: Float, val corrida: Float)

    /** [marca] se reusa entre una y otra: [yo] dice de cuál es cada punto. */
    private fun mancha(brillo: FloatArray, marca: IntArray, yo: Int, p: Posible, parte: Float): Mancha? {
        val corte = p.lejos + parte * (p.claro - p.lejos)
        val s = (p.y + 0.5f).toInt().coerceAtMost(N - 1) * N + (p.x + 0.5f).toInt().coerceAtMost(N - 1)
        if (brillo[s] <= corte) return null
        val tope = min(N * N.toFloat(), PI.toFloat() * 81 * max(p.r, 3f) * max(p.r, 3f)).toInt()
        val fila = IntArray(tope + 5)
        var lee = 0; var pone = 0
        fila[pone++] = s; marca[s] = yo
        var mx = 0.0; var my = 0.0; var xx = 0.0; var yy = 0.0; var xy = 0.0
        while (lee < pone) {
            if (pone > tope) return null
            val i = fila[lee++]
            val x = i % N; val y = i / N
            mx += x; my += y; xx += x.toDouble() * x; yy += y.toDouble() * y; xy += x.toDouble() * y
            fun ve(j: Int) { if (marca[j] != yo && brillo[j] > corte) { marca[j] = yo; fila[pone++] = j } }
            if (x > 0) ve(i - 1)
            if (x < N - 1) ve(i + 1)
            if (i >= N) ve(i - N)
            if (i < N * (N - 1)) ve(i + N)
        }
        mx /= pone; my /= pone
        val a = xx / pone - mx * mx + 0.08; val b = yy / pone - my * my + 0.08; val c = xy / pone - mx * my
        val q = sqrt((a - b) * (a - b) / 4 + c * c)
        val largo = (a + b) / 2 + q; val corto = ((a + b) / 2 - q).coerceAtLeast(0.02)
        return Mancha(sqrt(pone / PI).toFloat(), sqrt(largo / corto).toFloat(), (pone / (4 * PI * sqrt(largo * corto))).toFloat(), hypot(mx - p.x, my - p.y).toFloat())
    }

    // ── Cuadros que no son cuadrados ──

    /** Lo que suma el cuadro de [r] puntos alrededor de cada uno, y cuántos puntos tuvo (en la orilla son menos). Cuesta lo mismo con cualquier [r]. */
    private inline fun alrededor(w: Int, h: Int, r: Int, de: (Int) -> Float, pone: (Int, Float, Int) -> Unit) {
        val s = DoubleArray((w + 1) * (h + 1))
        for (y in 0 until h) { var fila = 0.0; for (x in 0 until w) { fila += de(y * w + x); s[(y + 1) * (w + 1) + x + 1] = s[y * (w + 1) + x + 1] + fila } }
        for (y in 0 until h) {
            val a = max(0, y - r); val b = min(h, y + r + 1)
            for (x in 0 until w) {
                val c = max(0, x - r); val d = min(w, x + r + 1)
                pone(y * w + x, (s[b * (w + 1) + d] - s[a * (w + 1) + d] - s[b * (w + 1) + c] + s[a * (w + 1) + c]).toFloat(), (b - a) * (d - c))
            }
        }
    }

    private fun crecer(m: BooleanArray, w: Int, h: Int, r: Int) = BooleanArray(m.size).also { o -> alrededor(w, h, r, { if (m[it]) 1f else 0f }) { i, s, _ -> o[i] = s > 0.5f } }
    private fun menguar(m: BooleanArray, w: Int, h: Int, r: Int) = BooleanArray(m.size).also { o -> alrededor(w, h, r, { if (m[it]) 1f else 0f }) { i, s, n -> o[i] = s > n - 0.5f } }
    private fun promediar(m: FloatArray, w: Int, h: Int, r: Int) = FloatArray(m.size).also { o -> alrededor(w, h, r, { m[it] }) { i, s, n -> o[i] = s / n } }
}
