package dev.moros.onix.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Las cuentas para sacar cada [Zona] de una portada, sin Android. Los cuadros son de [N] × [N], por renglones y de arriba hacia abajo; cada punto va de 0 (fuera) a 1
 * (dentro).
 */
internal object ZonasDePortada {
    const val N = 400
    /** Qué tan juntos van los puntitos de una portada impresa: uno cada cuatro. */
    private const val PUNTEADO = 1.5f

    /** Todas las de [receta], en su orden. [foto] = la portada en [N] × [N] puntos. */
    fun de(receta: RecetaDePortada, foto: IntArray): List<FloatArray> {
        val hechas = LinkedHashMap<String, FloatArray>()
        receta.zonas.forEach { (nombre, z) -> hechas[nombre] = una(z, foto, hechas) }
        return hechas.values.toList()
    }

    internal fun una(z: Zona, foto: IntArray, hechas: Map<String, FloatArray>): FloatArray {
        var m = BooleanArray(N * N) { z.figuras.isEmpty() }
        z.figuras.forEach { pinta(m, it, true) }
        z.menos.forEach { pinta(m, it, false) }
        if (z.colores.isNotEmpty() || z.noColores.isNotEmpty() || z.luz.size == 2) for (i in m.indices) if (m[i]) m[i] = pasa(z, foto[i])
        val k = N / 1000f
        fun puntos(milesimas: Int) = (abs(milesimas) * k + 0.5f).toInt().coerceAtLeast(1)
        // Primero se quita la basurita y luego se cierran los huecos: al revés, la basurita se vuelve mancha.
        if (z.abre > 0) puntos(z.abre).let { m = crece(encoge(m, it), it) }
        if (z.cierra > 0) puntos(z.cierra).let { m = encoge(crece(m, it), it) }
        if (z.grandes > 0) m = lasMasGrandes(m, z.grandes)
        if (z.tapaHoyos) m = sinHoyos(m)
        if (z.crece != 0) puntos(z.crece).let { m = if (z.crece > 0) crece(m, it) else encoge(m, it) }
        var s = FloatArray(N * N) { if (m[it]) 1f else 0f }
        // Siempre tantito: una orilla de sí o no se ve con escalones.
        s = MascaraDeRecorte.promedio(MascaraDeRecorte.promedio(s, N, puntos(z.suave.coerceAtLeast(2))), N, puntos(z.suave.coerceAtLeast(2)))
        z.sin.forEach { otra -> hechas[otra]?.let { o -> for (i in s.indices) s[i] *= 1f - o[i] } }
        return s
    }

    private fun pasa(z: Zona, p: Int): Boolean {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        fun cae(c: List<Float>) = c.size == 4 && (r - c[0]) * (r - c[0]) + (g - c[1]) * (g - c[1]) + (b - c[2]) * (b - c[2]) <= c[3] * c[3]
        if (z.luz.size == 2 && (0.299f * r + 0.587f * g + 0.114f * b) / 255f !in z.luz[0]..z.luz[1]) return false
        return (z.colores.isEmpty() || z.colores.any(::cae)) && z.noColores.none(::cae)
    }

    /** Pone (o quita) lo de adentro de una figura: un óvalo si trae cinco números, un polígono si trae pares. */
    private fun pinta(m: BooleanArray, f: List<Float>, si: Boolean) {
        if (f.size == 5) {
            val (cx, cy, rx, ry, giro) = f
            val c = cos(giro)
            val s = sin(giro)
            val r = max(rx, ry)
            for (y in fila(cy - r)..fila(cy + r)) for (x in fila(cx - r)..fila(cx + r)) {
                val px = (x + 0.5f) / N - cx
                val py = (y + 0.5f) / N - cy
                val u = (px * c + py * s) / rx
                val v = (py * c - px * s) / ry
                if (u * u + v * v <= 1f) m[y * N + x] = si
            }
            return
        }
        val n = f.size / 2
        if (n < 3) return
        val cruces = FloatArray(n)
        for (y in 0 until N) {
            val py = (y + 0.5f) / N
            var k = 0
            for (i in 0 until n) {
                val j = (i + 1) % n
                val y0 = f[i * 2 + 1]
                val y1 = f[j * 2 + 1]
                if ((y0 <= py) != (y1 <= py)) cruces[k++] = f[i * 2] + (py - y0) / (y1 - y0) * (f[j * 2] - f[i * 2])
            }
            cruces.sort(0, k)
            for (i in 0 until k - 1 step 2) for (x in max(0, (cruces[i] * N - 0.5f).toInt() + 1)..min(N - 1, (cruces[i + 1] * N - 0.5f).toInt())) m[y * N + x] = si
        }
    }

    private fun fila(v: Float) = (v * N).toInt().coerceIn(0, N - 1)

    internal fun crece(m: BooleanArray, r: Int): BooleanArray = alrededor(m, r) { dentro, _ -> dentro > 0 }
    internal fun encoge(m: BooleanArray, r: Int): BooleanArray = alrededor(m, r) { dentro, todos -> dentro == todos }

    /** Con un círculo de radio [r]: con un cuadro las esquinas salían picudas. Va por renglones y cuenta con sumas para no releer cada punto. */
    private inline fun alrededor(m: BooleanArray, r: Int, queda: (Int, Int) -> Boolean): BooleanArray {
        val suma = IntArray((N + 1) * N)
        for (y in 0 until N) for (x in 0 until N) suma[y * (N + 1) + x + 1] = suma[y * (N + 1) + x] + if (m[y * N + x]) 1 else 0
        val ancho = IntArray(2 * r + 1) { val d = it - r; sqrt((r + 0.4f) * (r + 0.4f) - d * d).toInt() }
        return BooleanArray(N * N) { i ->
            val x = i % N
            val y = i / N
            var dentro = 0
            var todos = 0
            for (d in -r..r) {
                val v = y + d
                if (v < 0 || v >= N) continue
                val a = max(0, x - ancho[d + r])
                val b = min(N - 1, x + ancho[d + r])
                dentro += suma[v * (N + 1) + b + 1] - suma[v * (N + 1) + a]
                todos += b - a + 1
            }
            queda(dentro, todos)
        }
    }

    /** De cada mancha junta, cuáles puntos son suyos. */
    private fun manchas(m: BooleanArray): List<IntArray> {
        val visto = BooleanArray(m.size)
        val fila = IntArray(m.size)
        val salen = ArrayList<IntArray>()
        for (i0 in m.indices) {
            if (!m[i0] || visto[i0]) continue
            var lee = 0
            var pone = 0
            fila[pone++] = i0
            visto[i0] = true
            while (lee < pone) {
                val i = fila[lee++]
                val x = i % N
                fun ve(j: Int) { if (m[j] && !visto[j]) { visto[j] = true; fila[pone++] = j } }
                if (x > 0) ve(i - 1)
                if (x < N - 1) ve(i + 1)
                if (i >= N) ve(i - N)
                if (i < N * N - N) ve(i + N)
            }
            salen += fila.copyOf(pone)
        }
        return salen
    }

    private fun lasMasGrandes(m: BooleanArray, cuantas: Int): BooleanArray {
        val o = BooleanArray(m.size)
        manchas(m).sortedByDescending { it.size }.take(cuantas).forEach { mancha -> mancha.forEach { o[it] = true } }
        return o
    }

    /** Lo de fuera que no llega a ninguna orilla de la portada es un hoyo. */
    private fun sinHoyos(m: BooleanArray): BooleanArray {
        val o = m.copyOf()
        manchas(BooleanArray(m.size) { !m[it] }).forEach { mancha ->
            if (mancha.none { it % N == 0 || it % N == N - 1 || it < N || it >= N * N - N }) mancha.forEach { o[it] = true }
        }
        return o
    }

    /**
     * La portada ([foto], de [lado] × [lado]) sin lo que se despega. Cada hueco se llena con lo que diga su parche o, si no trae, con el color de alrededor. [zonas] van con
     * su [Zona] y en [N] × [N].
     */
    fun sinLoSuelto(foto: IntArray, lado: Int, zonas: List<Pair<Zona, FloatArray>>): IntArray {
        val o = foto.copyOf()
        // Tantito más grande que el pedazo: si no, su orilla se queda pintada en el fondo.
        val gordas = zonas.map { (z, m) -> z to MascaraDeRecorte.promedio(crece(BooleanArray(m.size) { m[it] > 0.08f }, 4).let { g -> FloatArray(g.size) { if (g[it]) 1f else 0f } }, N, 2) }
        val sinParche = gordas.filter { it.first.parche.size !in 2..3 }
        if (sinParche.isNotEmpty()) {
            val chico = CuentasDeCapas.LADO
            val junta = FloatArray(N * N) { i -> sinParche.maxOf { it.second[i] } }
            val alfa = FloatArray(chico * chico) { lee(junta, N, (it % chico + 0.5f) / chico, (it / chico + 0.5f) / chico) }
            val colores = Array(3) { c -> FloatArray(chico * chico) { i -> val p = foto[((i / chico + 0.5f) / chico * lado).toInt() * lado + ((i % chico + 0.5f) / chico * lado).toInt()]; ((p shr (16 - 8 * c)) and 0xFF) / 255f } }
            val r = CuentasDeCapas.rellenar(colores, alfa, chico)
            val tintas = sinParche.firstNotNullOfOrNull { it.first.tintas.takeIf { t -> t.size == 6 } }?.map { it / 255f }
            val grano = if (tintas == null) Grano(foto, lado, junta) else null
            enCada(o, lado) { u, v, p ->
                val k = lee(junta, N, u, v)
                if (k <= 0f) p else {
                    val color = floatArrayOf(lee(r[0], chico, u, v), lee(r[1], chico, u, v), lee(r[2], chico, u, v))
                    grano?.ponle(color, u, v)
                    if (tintas == null) mezcla(p, color, k) else mezcla(p, puntea(color, tintas, (u * lado).toInt(), (v * lado).toInt()), min(1f, k * 1.6f))
                }
            }
        }
        gordas.filter { it.first.parche.size in 2..3 }.forEach { (z, m) ->
            val de = deDonde(z.parche)
            enCada(o, lado) { u, v, p ->
                val k = lee(m, N, u, v)
                if (k <= 0f) p else {
                    val (x, y) = de(u, v)
                    val q = foto[(y.coerceIn(0f, 0.9999f) * lado).toInt() * lado + (x.coerceIn(0f, 0.9999f) * lado).toInt()]
                    mezcla(p, FloatArray(3) { ((q shr (16 - 8 * it)) and 0xFF) / 255f }, k)
                }
            }
        }
        return o
    }

    /** De qué lugar se copia cada uno, según [Zona.parche]. */
    private fun deDonde(parche: List<Float>): (Float, Float) -> Pair<Float, Float> {
        val (a, b) = parche
        if (parche.size == 2) return { u, v -> u + a to v + b }
        val c = cos(parche[2])
        val s = sin(parche[2])
        return { u, v -> a + (u - a) * c - (v - b) * s to b + (u - a) * s + (v - b) * c }
    }

    /**
     * Lo fino de una portada (el grano, las estrellas, la veta de la madera), tomado de junto al hueco. Con puro color el relleno queda liso y se ve como un aro borroso
     * alrededor de lo que se despegó.
     */
    private class Grano(private val foto: IntArray, private val lado: Int, junta: FloatArray) {
        private val paso = max(2, lado / 200)
        private val n = lado / paso
        private val liso = Array(3) { c ->
            FloatArray(n * n) { i ->
                var s = 0
                for (y in 0 until paso) for (x in 0 until paso) s += (foto[(i / n * paso + y) * lado + i % n * paso + x] shr (16 - 8 * c)) and 0xFF
                s / (paso * paso * 255f)
            }
        }
        /** Para cada cuadrito, de qué lugar se copia: de los cercanos que no son parte de ningún hueco, el más parejo (una palmera de junto dejaba rayitas). */
        private val deX = FloatArray(CUADROS * CUADROS)
        private val deY = FloatArray(CUADROS * CUADROS)

        init {
            // Qué tan revuelto está cada cuadrito.
            val revuelto = FloatArray(CUADROS * CUADROS)
            val cuantos = IntArray(CUADROS * CUADROS)
            for (y in 0 until n * paso) for (x in 0 until n * paso) {
                val i = y * CUADROS / lado * CUADROS + x * CUADROS / lado
                revuelto[i] += abs(((foto[y * lado + x] shr 8) and 0xFF) / 255f - liso[1][y / paso * n + x / paso])
                cuantos[i]++
            }
            fun revueltoEn(u: Float, v: Float): Float {
                val x = fila(u, CUADROS)
                val y = fila(v, CUADROS)
                var s = 0f
                for (b in -1..1) for (a in -1..1) ((y + b).coerceIn(0, CUADROS - 1) * CUADROS + (x + a).coerceIn(0, CUADROS - 1)).let { s += revuelto[it] / max(1, cuantos[it]) }
                return s
            }
            for (i in deX.indices) {
                val u = (i % CUADROS + 0.5f) / CUADROS
                val v = (i / CUADROS + 0.5f) / CUADROS
                if (fuera(junta, u, v, 1f / CUADROS)) continue
                var mejor = Float.MAX_VALUE
                for (r in 1..8) for (d in 0 until 8) {
                    val x = cos(d * PI_4) * r * 0.03f
                    val y = sin(d * PI_4) * r * 0.03f
                    val cabe = u + x in 0.01f..0.99f && v + y in 0.01f..0.99f && fuera(junta, u + x, v + y, 0.5f / CUADROS)
                    val pierde = if (cabe) revueltoEn(u + x, v + y) * (1f + r * 0.06f) else Float.MAX_VALUE
                    if (pierde < mejor) { mejor = pierde; deX[i] = x; deY[i] = y }
                }
            }
        }

        fun ponle(color: FloatArray, u: Float, v: Float) {
            val i = fila(v, CUADROS) * CUADROS + fila(u, CUADROS)
            if (deX[i] == 0f && deY[i] == 0f) return
            val x = u + deX[i]
            val y = v + deY[i]
            val p = foto[fila(y, lado) * lado + fila(x, lado)]
            for (c in 0..2) color[c] = (color[c] + (((p shr (16 - 8 * c)) and 0xFF) / 255f - lee(liso[c], n, x, y)).coerceIn(-0.2f, 0.2f)).coerceIn(0f, 1f)
        }

        /** Si un cuadrito de [r] a cada lado de (u, v) no toca ningún hueco. */
        private fun fuera(junta: FloatArray, u: Float, v: Float, r: Float): Boolean {
            for (b in -1..1) for (a in -1..1) if (lee(junta, N, u + a * r, v + b * r) > 0f) return false
            return true
        }

        private fun fila(v: Float, n: Int) = (v * n).toInt().coerceIn(0, n - 1)

        private companion object {
            const val CUADROS = 50
            const val PI_4 = 0.7853982f
        }
    }

    /** Una de las dos tintas, más seguido la que más se parezca a [color]. */
    private fun puntea(color: FloatArray, t: List<Float>, x: Int, y: Int): FloatArray {
        var va = 0f
        var todo = 1e-6f
        for (c in 0..2) { val d = t[c + 3] - t[c]; va += (color[c] - t[c]) * d; todo += d * d }
        // Como en la imprenta: una cuadrícula de puntitos de lado, que crecen o se achican según el color, con tantito azar para que no se note dónde empieza.
        val punto = (cos(PUNTEADO * (x + y)) + cos(PUNTEADO * (x - y))) / 4f + 0.5f
        val corte = 0.62f * punto + 0.38f * suerte(x, y)
        val de = if (corte < MascaraDeRecorte.decide(va / todo, 0.2f, 0.8f)) 3 else 0
        return FloatArray(3) { t[de + it] }
    }

    private fun suerte(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    private inline fun enCada(px: IntArray, lado: Int, hace: (Float, Float, Int) -> Int) { for (i in px.indices) px[i] = hace((i % lado + 0.5f) / lado, (i / lado + 0.5f) / lado, px[i]) }

    private fun mezcla(p: Int, con: FloatArray, k: Float): Int {
        var o = 0xFF shl 24
        for (c in 0..2) { val a = ((p shr (16 - 8 * c)) and 0xFF); o = o or ((a + (con[c] * 255f - a) * k).toInt().coerceIn(0, 255) shl (16 - 8 * c)) }
        return o
    }

    /** Lo que hay en (u, v), entre los cuatro puntos más cercanos. */
    internal fun lee(m: FloatArray, n: Int, u: Float, v: Float): Float {
        val x = (u * n - 0.5f).coerceIn(0f, n - 1f)
        val y = (v * n - 0.5f).coerceIn(0f, n - 1f)
        val x0 = x.toInt()
        val y0 = y.toInt()
        val x1 = min(n - 1, x0 + 1)
        val y1 = min(n - 1, y0 + 1)
        val kx = x - x0
        val ky = y - y0
        return (m[y0 * n + x0] * (1 - kx) + m[y0 * n + x1] * kx) * (1 - ky) + (m[y1 * n + x0] * (1 - kx) + m[y1 * n + x1] * kx) * ky
    }
}
