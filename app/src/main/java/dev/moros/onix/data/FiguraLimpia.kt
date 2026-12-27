package dev.moros.onix.data

import kotlin.math.abs

/** Lo que ocupa de verdad una figura dentro de su portada, en partes de su lado (0..1). */
data class CajaDeFigura(val izquierda: Float, val arriba: Float, val derecha: Float, val abajo: Float) {
    val ancho get() = derecha - izquierda
    val alto get() = abajo - arriba
    /** Ancho entre alto. */
    val forma get() = ancho / alto
    /** La orilla de la foto corta la figura de ese lado: ahí termina en una línea recta. */
    val cortaIzquierda get() = izquierda < 0.04f
    val cortaDerecha get() = derecha > 0.96f
    /** Llega hasta abajo de su foto: se puede parar en algo. Si no, está suelta (un coche, alguien sentado en el aire). */
    val parada get() = abajo > 0.96f
}

/**
 * Qué figuras se pueden parar solas, lejos de su portada. Un recorte puede estar perfecto y aun así verse mal: un marco con su foto adentro, un collage, una
 * cabeza que la foto corta. Aquí se ve la pura silueta ([a] = qué tan tapado está cada punto de un cuadro de [n] de lado, 0..1), sin Android.
 */
object FiguraLimpia {
    const val LADO = 128

    fun caja(a: FloatArray, n: Int = LADO): CajaDeFigura? {
        // Un puntito suelto no es la figura.
        val filas = (0 until n).filter { y -> (0 until n).count { a[y * n + it] > 0.5f } >= 3 }
        val columnas = (0 until n).filter { x -> (0 until n).count { a[it * n + x] > 0.5f } >= 2 }
        if (filas.size < n / 16 || columnas.size < n / 16) return null
        val lado = n.toFloat()
        return CajaDeFigura(columnas.first() / lado, filas.first() / lado, (columnas.last() + 1) / lado, (filas.last() + 1) / lado)
    }

    /** Dónde empieza la figura por la izquierda en cada una de [cuantas] alturas de su caja (0..1 de su ancho; 1 = ahí no hay nada). */
    fun orilla(a: FloatArray, c: CajaDeFigura, n: Int = LADO, cuantas: Int = 32): FloatArray = FloatArray(cuantas) { k ->
        val y = ((c.arriba + (k + 0.5f) / cuantas * c.alto) * n).toInt().coerceIn(0, n - 1)
        val x = (0 until n).firstOrNull { a[y * n + it] > 0.5f }
        if (x == null) 1f else ((x / n.toFloat() - c.izquierda) / c.ancho).coerceIn(0f, 1f)
    }

    fun sirve(a: FloatArray, n: Int = LADO): Boolean {
        val caja = caja(a, n) ?: return false
        // Lo que empieza a media portada es un detalle, no alguien.
        if (caja.arriba > 0.5f) return false
        val dentro = BooleanArray(n * n) { a[it] > 0.5f }
        val pedazos = pedazos(dentro, n)
        val total = pedazos.sum()
        // Varias fotitos o varias personas regadas: así solas flotan.
        if (pedazos.count { it > 0.06f * total } >= 3 || (pedazos.size > 1 && pedazos[1] > 0.2f * total && caja.arriba > 0.3f)) return false
        // La foto le corta la cabeza.
        if ((0 until 3).maxOf { y -> (0 until n).count { dentro[y * n + it] } } > 0.2f * n) return false
        // Una orilla derecha y larga es la de un marco, no la de una persona.
        if (recta(n, primera = true) { y, x -> dentro[y * n + x] } > 0.42f || recta(n, primera = false) { y, x -> dentro[y * n + x] } > 0.42f) return false
        if (recta(n, primera = true) { x, y -> dentro[y * n + x] } > 0.4f) return false
        // Nadie tiene la cabeza tan ancha como todo lo demás: es un letrero o un papel.
        val alto = (caja.alto * n).toInt()
        val desde = (caja.arriba * n).toInt()
        val cabeza = (0 until n).count { x -> (desde until desde + (alto * 0.12f).toInt().coerceAtLeast(2)).any { y -> dentro[y * n + x] } }
        if (cabeza > 0.9f * caja.ancho * n) return false
        return dudosa(a, dentro, n) <= 2.6f
    }

    /** Lo que mide cada pedazo que no toca a los demás, del más grande al más chico. */
    private fun pedazos(dentro: BooleanArray, n: Int): List<Int> {
        val visto = BooleanArray(dentro.size)
        val pila = IntArray(dentro.size)
        val salen = ArrayList<Int>()
        for (i in dentro.indices) {
            if (!dentro[i] || visto[i]) continue
            var van = 0
            var mide = 0
            pila[van++] = i; visto[i] = true
            while (van > 0) {
                val p = pila[--van]
                mide++
                val x = p % n
                fun ve(q: Int) { if (dentro[q] && !visto[q]) { visto[q] = true; pila[van++] = q } }
                if (x > 0) ve(p - 1)
                if (x < n - 1) ve(p + 1)
                if (p >= n) ve(p - n)
                if (p < n * (n - 1)) ve(p + n)
            }
            salen += mide
        }
        return salen.sortedDescending()
    }

    /** El tramo derecho más largo de una orilla, en partes de lo que mide la figura. La orilla de la propia portada no cuenta: esa siempre es recta. */
    private fun recta(n: Int, primera: Boolean, hay: (Int, Int) -> Boolean): Float {
        var filas = 0
        var ref = -10
        var van = 0
        var mejor = 0
        for (y in 0 until n) {
            val x = (if (primera) (0 until n).firstOrNull { hay(y, it) } else (n - 1 downTo 0).firstOrNull { hay(y, it) }) ?: continue
            filas++
            if (abs(x - ref) <= 1) van++ else { ref = x; van = 1 }
            if (ref in 2..n - 3) mejor = maxOf(mejor, van)
        }
        return mejor / filas.coerceAtLeast(1).toFloat()
    }

    /** Cuántos puntos a medias hay por cada punto de orilla: una orilla limpia tiene poco más de uno. */
    private fun dudosa(a: FloatArray, dentro: BooleanArray, n: Int): Float {
        val medias = a.count { it > 0.1f && it < 0.9f }
        var orilla = 0
        for (y in 0 until n) for (x in 0 until n) {
            val i = y * n + x
            if (dentro[i] && ((x > 0 && !dentro[i - 1]) || (x < n - 1 && !dentro[i + 1]) || (y > 0 && !dentro[i - n]) || (y < n - 1 && !dentro[i + n]))) orilla++
        }
        return medias / orilla.coerceAtLeast(1).toFloat()
    }
}
