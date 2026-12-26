package dev.moros.onix.data

import dev.moros.onix.data.MascaraDeRecorte.estirar
import dev.moros.onix.data.MascaraDeRecorte.promedio
import dev.moros.onix.data.MascaraDeRecorte.trozos
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Un punto de luz (un faro, una vela, un destello en un arete): dónde está, de izquierda a derecha y de arriba hacia abajo, y cuánto mide (0..1). */
data class Luz(val x: Float, val y: Float, val lado: Float)

/**
 * Lo que brilla en una portada, en cuadros de [CuentasDeBrillos.LADO] por renglones, de 0 a 1. [orden] = en qué momento le toca a cada letra; [reflejos] = lo
 * que ya brilla solo (cromo, vidrio, agua).
 */
internal class QueBrilla(val letras: FloatArray, val orden: FloatArray, val lentes: FloatArray, val reflejos: FloatArray, val luces: List<Luz>)

/**
 * Encuentra lo que puede brillar en una portada, sin Android: el modelo de letras solo dice por dónde va cada renglón y aquí se separa la letra de lo que tiene
 * atrás; del de personas salen los lentes, y las luces se buscan por lo que brillan. Lo dudoso se deja fuera: una luz que pasa por un cuadro de fondo se ve peor
 * que ninguna.
 */
internal object CuentasDeBrillos {
    const val LADO = 480
    const val LUCES = 6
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

    /** [rojo], [verde] y [azul] de la portada en cuadros de [LADO]; [persona] = lo que dice el modelo de personas ([lado] × [lado]): lentes y demás accesorios, cara, y toda la gente. */
    fun buscar(rojo: FloatArray, verde: FloatArray, azul: FloatArray, vistas: List<Vista>, accesorios: FloatArray, cara: FloatArray, gente: FloatArray, lado: Int): QueBrilla {
        // Luz por un lado y color por el otro: dos tonos de la misma luz también son dos colores.
        val luz = FloatArray(N * N) { 0.299f * rojo[it] + 0.587f * verde[it] + 0.114f * azul[it] }
        val foto = arrayOf(luz, FloatArray(N * N) { (rojo[it] - luz[it]) * 0.7f }, FloatArray(N * N) { (azul[it] - luz[it]) * 0.6f })
        val tapa = BooleanArray(N * N)
        val renglones = vistas.flatMap { renglones(it, tapa) }
        val listos = renglones.filter { it.alto >= LETRA_CHICA }.mapNotNull { separar(foto, it, tapa) }.filterNot(::esAviso)
        val letras = FloatArray(N * N)
        for (s in listos) for (i in s.letra.indices) { val j = s.r.v.enFoto(i); letras[j] = max(letras[j], s.letra[i]) }
        val cerca = crecer(BooleanArray(N * N) { letras[it] > 0.3f }, N, N, 5)
        val deGente = estirar(gente, lado, N)
        val suave = promedio(promedio(luz, N, N / 24), N, N / 24)
        return QueBrilla(
            letras, ordenar(listos), lentes(estirar(accesorios, lado, N), estirar(cara, lado, N)), loQueYaBrilla(luz, suave, cerca, deGente), luces(luz, suave, cerca, deGente),
        )
    }

    // ── Letras ──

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

    // ── Lentes y luces ──

    /** Lo que el modelo de personas llama accesorio y está rodeado de cara: unos lentes. Un sombrero la toca nada más por abajo. */
    private fun lentes(accesorios: FloatArray, cara: FloatArray): FloatArray {
        val (de, tam) = trozos(accesorios, N, 0.45f)
        val sale = FloatArray(N * N)
        for (q in 1 until tam.size) {
            if (tam[q] < N * N * 0.0006f || tam[q] > N * N * 0.06f) continue
            val suyo = BooleanArray(N * N) { de[it] == q }
            val gordo = crecer(suyo, N, N, 4)
            var junto = 0; var deCara = 0
            for (i in gordo.indices) if (gordo[i] && !suyo[i]) { junto++; if (cara[i] > 0.4f) deCara++ }
            if (junto == 0 || deCara < 0.42f * junto) continue
            val cerca = crecer(suyo, N, N, 2)
            for (i in cerca.indices) if (cerca[i]) sale[i] = max(sale[i], ((accesorios[i] - 0.25f) / 0.35f).coerceIn(0f, 1f))
        }
        return sale
    }

    /** Las orillas de luz del cromo, el vidrio o el agua. En la piel y en la ropa no; y si media portada es así, es su textura (una multitud, un papel arrugado): nada. */
    private fun loQueYaBrilla(luz: FloatArray, suave: FloatArray, letras: BooleanArray, gente: FloatArray): FloatArray {
        val o = FloatArray(N * N)
        var suma = 0f
        for (i in o.indices) if (!letras[i]) {
            o[i] = ((luz[i] - suave[i] - 0.1f) / 0.2f).coerceIn(0f, 1f) * ((luz[i] - 0.5f) / 0.25f).coerceIn(0f, 1f) * (1f - gente[i] * 2.5f).coerceIn(0f, 1f)
            suma += o[i]
        }
        return if (suma < 0.08f * N * N) o else FloatArray(N * N)
    }

    /** Puntos chicos que alumbran más que lo que los rodea. Ni en la piel ni en la ropa: en unos ojos o en unos dientes se ve raro. */
    private fun luces(luz: FloatArray, suave: FloatArray, letras: BooleanArray, gente: FloatArray): List<Luz> {
        // Lo blanco y grande no es una luz, y sus esquinas tampoco.
        val (grande, cuanto) = trozos(luz, N, 0.7f)
        val c = FloatArray(N * N) { i -> if (luz[i] > 0.8f && luz[i] - suave[i] > 0.28f && !letras[i] && gente[i] < 0.3f && cuanto[grande[i]] < N * N * 0.004f) 1f else 0f }
        val (de, tam) = trozos(c, N, 0.5f)
        // Una multitud o un cielo lleno: prender seis al azar no se entendería.
        if (tam.size > 150) return emptyList()
        val k = tam.size
        val sx = FloatArray(k); val sy = FloatArray(k); val brillo = FloatArray(k)
        val x0 = IntArray(k) { N }; val x1 = IntArray(k); val y0 = IntArray(k) { N }; val y1 = IntArray(k)
        for (i in de.indices) {
            val q = de[i]
            if (q == 0) continue
            val x = i % N; val y = i / N
            sx[q] += x + 0.5f; sy[q] += y + 0.5f; brillo[q] += luz[i] - suave[i]
            x0[q] = min(x0[q], x); x1[q] = max(x1[q], x); y0[q] = min(y0[q], y); y1[q] = max(y1[q], y)
        }
        val sale = ArrayList<Luz>()
        for (q in (1 until k).sortedByDescending { brillo[it] / sqrt(tam[it].toFloat()) }) {
            val w = x1[q] - x0[q] + 1; val h = y1[q] - y0[q] + 1
            if (tam[q] < 4 || tam[q] > N * N * 0.0025f || max(w, h) > 3 * min(w, h) + 2 || tam[q] < 0.45f * w * h) continue
            val una = Luz(sx[q] / tam[q] / N, sy[q] / tam[q] / N, sqrt(tam[q].toFloat()) / N)
            if (sale.all { hypot(it.x - una.x, it.y - una.y) > 0.09f }) sale += una
            if (sale.size == LUCES) break
        }
        return sale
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
