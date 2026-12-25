package dev.moros.onix.data

import kotlin.math.max
import kotlin.math.min

/** Dónde quedó la figura dentro de su portada, en partes de su lado (0..1). */
data class LugarDeFigura(
    /** Lo más alto de la cabeza. */
    val alto: Float,
    /** El centro de la cabeza. */
    val centro: Float,
    /** Hasta dónde llega el cuerpo por abajo: de ahí para abajo ya no hay figura. */
    val pie: Float,
)

/**
 * Las cuentas del recorte, sin Android: de lo que ven los dos modelos a una orilla limpia. Uno encuentra lo que resalta (también cosas) y el otro
 * a las personas; donde uno duda, el otro suele estar seguro. Todo va en cuadros de [LADO] × [LADO], por renglones.
 */
internal object MascaraDeRecorte {
    const val LADO = 320
    private const val RADIO = 8
    private const val EPS = 1e-4f

    /** Lo dudoso se decide: abajo de [a] es fondo y arriba de [b] es figura, con una rampa suave en medio. */
    fun decide(x: Float, a: Float, b: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun juntar(figura: FloatArray, persona: FloatArray): FloatArray = FloatArray(figura.size) { decide(max(figura[it], persona[it]), 0.12f, 0.8f) }

    /** Un cuadro de [de] × [de] estirado a [a] × [a]. */
    fun estirar(m: FloatArray, de: Int, a: Int): FloatArray {
        if (de == a) return m.copyOf()
        val sale = FloatArray(a * a)
        val paso = de.toFloat() / a
        for (y in 0 until a) {
            val fy = ((y + 0.5f) * paso - 0.5f).coerceIn(0f, de - 1f)
            val y0 = fy.toInt()
            val y1 = min(y0 + 1, de - 1)
            val ky = fy - y0
            for (x in 0 until a) {
                val fx = ((x + 0.5f) * paso - 0.5f).coerceIn(0f, de - 1f)
                val x0 = fx.toInt()
                val x1 = min(x0 + 1, de - 1)
                val kx = fx - x0
                val arriba = m[y0 * de + x0] * (1 - kx) + m[y0 * de + x1] * kx
                val abajo = m[y1 * de + x0] * (1 - kx) + m[y1 * de + x1] * kx
                sale[y * a + x] = arriba * (1 - ky) + abajo * ky
            }
        }
        return sale
    }

    /**
     * La máscara sigue los bordes de la foto (filtro guiado por color): el modelo ve la portada muy chica y sin esto el pelo y los dedos salen
     * como mancha. Regresa cuatro cuadros (cuánto pesa cada color y lo fijo) en vez de la máscara, para poder dibujarla al tamaño de la foto.
     */
    fun seguirBordes(rojo: FloatArray, verde: FloatArray, azul: FloatArray, m: FloatArray, n: Int = LADO): Array<FloatArray> {
        val foto = arrayOf(rojo, verde, azul)
        fun medio(f: (Int) -> Float) = promedio(FloatArray(n * n, f), n, RADIO)
        val mm = promedio(m, n, RADIO)
        val mu = Array(3) { promedio(foto[it], n, RADIO) }
        val rr = medio { rojo[it] * rojo[it] }
        val rg = medio { rojo[it] * verde[it] }
        val rb = medio { rojo[it] * azul[it] }
        val gg = medio { verde[it] * verde[it] }
        val gb = medio { verde[it] * azul[it] }
        val bb = medio { azul[it] * azul[it] }
        val cr = medio { rojo[it] * m[it] }
        val cg = medio { verde[it] * m[it] }
        val cb = medio { azul[it] * m[it] }
        val a = Array(4) { FloatArray(n * n) }
        for (i in 0 until n * n) {
            val r = mu[0][i]
            val g = mu[1][i]
            val b = mu[2][i]
            val s00 = rr[i] - r * r + EPS
            val s01 = rg[i] - r * g
            val s02 = rb[i] - r * b
            val s11 = gg[i] - g * g + EPS
            val s12 = gb[i] - g * b
            val s22 = bb[i] - b * b + EPS
            val c0 = cr[i] - r * mm[i]
            val c1 = cg[i] - g * mm[i]
            val c2 = cb[i] - b * mm[i]
            val i00 = s11 * s22 - s12 * s12
            val i01 = s02 * s12 - s01 * s22
            val i02 = s01 * s12 - s02 * s11
            val det = s00 * i00 + s01 * i01 + s02 * i02
            // Un pedazo de un solo color no dice nada del borde: ahí la máscara se queda como estaba.
            if (det <= 1e-13f) { a[3][i] = mm[i]; continue }
            val i11 = s00 * s22 - s02 * s02
            val i12 = s01 * s02 - s00 * s12
            val i22 = s00 * s11 - s01 * s01
            val x0 = (i00 * c0 + i01 * c1 + i02 * c2) / det
            val x1 = (i01 * c0 + i11 * c1 + i12 * c2) / det
            val x2 = (i02 * c0 + i12 * c1 + i22 * c2) / det
            a[0][i] = x0
            a[1][i] = x1
            a[2][i] = x2
            a[3][i] = mm[i] - x0 * r - x1 * g - x2 * b
        }
        return Array(4) { promedio(a[it], n, RADIO) }
    }

    fun limpia(a: Array<FloatArray>, i: Int, r: Float, g: Float, b: Float): Float = decide(a[0][i] * r + a[1][i] * g + a[2][i] * b + a[3][i], 0.08f, 0.92f)

    /** El promedio de cada punto con sus vecinos. Va por sumas corridas: cuesta lo mismo con cualquier [radio]. */
    fun promedio(m: FloatArray, n: Int, radio: Int): FloatArray {
        val medio = FloatArray(n * n)
        val sale = FloatArray(n * n)
        val entre = 1f / (2 * radio + 1)
        for (y in 0 until n) {
            val f = y * n
            var suma = 0f
            for (k in -radio..radio) suma += m[f + k.coerceIn(0, n - 1)]
            for (x in 0 until n) {
                medio[f + x] = suma * entre
                suma += m[f + min(x + radio + 1, n - 1)] - m[f + max(x - radio, 0)]
            }
        }
        for (x in 0 until n) {
            var suma = 0f
            for (k in -radio..radio) suma += medio[k.coerceIn(0, n - 1) * n + x]
            for (y in 0 until n) {
                sale[y * n + x] = suma * entre
                suma += medio[min(y + radio + 1, n - 1) * n + x] - medio[max(y - radio, 0) * n + x]
            }
        }
        return sale
    }

    /** true donde hay figura de verdad: el pedazo más grande y los que se le acercan en tamaño. Quita las migajas (una letra del título, una mancha). */
    fun pedazos(m: FloatArray, n: Int = LADO): BooleanArray {
        val de = IntArray(n * n)
        val tam = ArrayList<Int>().apply { add(0) }
        val fila = IntArray(n * n)
        for (s in 0 until n * n) {
            if (de[s] != 0 || m[s] < 0.35f) continue
            val yo = tam.size
            var lee = 0
            var pone = 0
            fila[pone++] = s
            de[s] = yo
            while (lee < pone) {
                val i = fila[lee++]
                val x = i % n
                fun ve(j: Int) { if (de[j] == 0 && m[j] >= 0.35f) { de[j] = yo; fila[pone++] = j } }
                if (x > 0) ve(i - 1)
                if (x < n - 1) ve(i + 1)
                if (i >= n) ve(i - n)
                if (i < n * (n - 1)) ve(i + n)
            }
            tam += pone
        }
        val minimo = (tam.maxOrNull() ?: 0) * 0.08f
        val base = BooleanArray(n * n) { de[it] != 0 && tam[de[it]] >= minimo }
        // Con un poco de orilla: la parte suave del borde queda por debajo del corte de arriba.
        val sale = BooleanArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            if (!base[y * n + x]) continue
            for (j in max(0, y - 3)..min(n - 1, y + 3)) for (i in max(0, x - 3)..min(n - 1, x + 3)) sale[j * n + i] = true
        }
        return sale
    }

    /**
     * Dónde está la figura, o null si así no se puede poner delante de algo: la foto le corta la cabeza, no llega hasta abajo (quedaría
     * flotando), está hueca o es casi toda la portada.
     */
    fun lugar(m: FloatArray, n: Int = LADO): LugarDeFigura? {
        val area = m.sum() / m.size
        if (area < 0.12f || area > 0.85f) return null
        val anchos = IntArray(n) { y -> (0 until n).count { m[y * n + it] > 0.5f } }
        val alto = anchos.indexOfFirst { it >= n * 0.02f }
        if (alto < n * 0.02f) return null
        val pie = anchos.indexOfLast { it >= n * 0.24f }
        if (pie < n * 0.9f) return null
        // La cabeza: por dónde va lo de hasta arriba.
        var peso = 0f
        var suma = 0f
        for (y in alto until min(n, alto + (n * 0.14f).toInt())) for (x in 0 until n) { val v = m[y * n + x]; peso += v; suma += v * x }
        if (peso <= 0f) return null
        val cx = suma / peso
        var lleno = 0f
        var van = 0
        for (y in alto + (n * 0.06f).toInt()..pie) for (x in (cx - n * 0.03f).toInt().coerceAtLeast(0)..(cx + n * 0.03f).toInt().coerceAtMost(n - 1)) { lleno += m[y * n + x]; van++ }
        if (van == 0 || lleno / van < 0.88f) return null
        return LugarDeFigura(alto.toFloat() / n, cx / n, (pie + 1f) / n)
    }
}
