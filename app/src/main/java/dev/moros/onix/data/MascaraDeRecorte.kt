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
    /** Lo que tiene que caber a lo ancho: con varias personas, de una cabeza a la otra; si está acostada o con los brazos abiertos, casi toda. */
    val ancho: Float = 0f,
    /** La foto le corta la cabeza: arriba se desvanece, para que no quede un tajo derecho. */
    val cortada: Boolean = false,
    /**
     * Sirve para ponerla sola delante de unas letras. Si no (no llega hasta abajo, la foto le corta media cabeza, a alguien le falta su cuerpo), solo
     * sirve encima de su propia portada, donde a los lados sigue estando lo demás de la foto.
     */
    val delante: Boolean = true,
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

    /**
     * [figura] sin lo que el modelo de personas no ve ni de cerca: un título grande o un coche resaltan igual que quien canta, y pegados a él ya no se
     * sabe dónde está la cabeza de nadie.
     */
    fun soloPersonas(figura: FloatArray, persona: FloatArray, n: Int = LADO): FloatArray {
        val cerca = crecer(persona, n, max(1, n / 56))
        return FloatArray(n * n) { min(figura[it], decide(cerca[it], 0.25f, 0.75f)) }
    }

    /** Cada punto toma lo más alto que haya a [r] puntos de él: lo que se ve crece por la orilla. */
    fun crecer(m: FloatArray, n: Int, r: Int): FloatArray {
        val medio = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) { var v = 0f; for (k in max(0, x - r)..min(n - 1, x + r)) v = max(v, m[y * n + k]); medio[y * n + x] = v }
        return FloatArray(n * n) { i -> var v = 0f; for (k in max(0, i / n - r)..min(n - 1, i / n + r)) v = max(v, medio[k * n + i % n]); v }
    }

    /** Qué tanto ven lo mismo los dos modelos (0..1). Donde no se ponen de acuerdo, el recorte sale mordido. */
    fun acuerdo(figura: FloatArray, persona: FloatArray): Float {
        var dos = 0
        var alguno = 0
        for (i in figura.indices) { val f = figura[i] > 0.5f; val p = persona[i] > 0.5f; if (f && p) dos++; if (f || p) alguno++ }
        return if (alguno == 0) 0f else dos.toFloat() / alguno
    }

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

    /** Los pedazos separados de [m] desde [corte]: de cuál es cada punto (0 = de ninguno) y cuántos puntos tiene cada uno. */
    fun trozos(m: FloatArray, n: Int, corte: Float): Pair<IntArray, List<Int>> {
        val de = IntArray(n * n)
        val tam = ArrayList<Int>().apply { add(0) }
        val fila = IntArray(n * n)
        for (s in 0 until n * n) {
            if (de[s] != 0 || m[s] < corte) continue
            val yo = tam.size
            var lee = 0
            var pone = 0
            fila[pone++] = s
            de[s] = yo
            while (lee < pone) {
                val i = fila[lee++]
                val x = i % n
                fun ve(j: Int) { if (de[j] == 0 && m[j] >= corte) { de[j] = yo; fila[pone++] = j } }
                if (x > 0) ve(i - 1)
                if (x < n - 1) ve(i + 1)
                if (i >= n) ve(i - n)
                if (i < n * (n - 1)) ve(i + n)
            }
            tam += pone
        }
        return de to tam
    }

    /** true donde hay figura de verdad: el pedazo más grande y los que se le acercan en tamaño. Quita las migajas (una letra del título, una mancha). */
    fun pedazos(m: FloatArray, n: Int = LADO): BooleanArray {
        val (de, tam) = trozos(m, n, 0.35f)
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
     * Dónde está la figura, o null si no sirve: está hueca, es muy chica, es casi toda la portada o su orilla sale borrosa (es como se ve cuando los
     * modelos no supieron por dónde cortar). Del pie para abajo no importa: ahí termina la pantalla. [acuerdo] es qué tanto vieron lo mismo los dos modelos y [gente] si el de personas vio a alguien: mientras menos seguros
     * estén, más limpia tiene que salir. [todas] = si hay varias personas, cada una tiene que tener su cuerpo. [nitida] = la silueta la hizo el servidor
     * ([SiluetaDeInternet]): sus huecos son de verdad (entre un brazo y el cuerpo, entre dos personas) y lo angosto de abajo son pies, no migajas.
     */
    fun lugar(m: FloatArray, n: Int = LADO, acuerdo: Float = 1f, gente: Boolean = true, todas: Boolean = false, nitida: Boolean = false): LugarDeFigura? {
        val area = m.sum() / m.size
        if (area < 0.05f || area > (if (gente) 0.86f else 0.6f)) return null
        var delante = area >= 0.1f
        val anchos = IntArray(n) { y -> (0 until n).count { m[y * n + it] > 0.5f } }
        val alto = anchos.indexOfFirst { it >= n * 0.02f }
        if (alto < 0) return null
        val masAncho = anchos.max()
        val pie = anchos.indexOfLast { it >= max(n * 0.12f, masAncho * 0.45f) }
        // Si abajo le falta poco (una barbilla, unas puntas de pelo), va hasta donde termina: cortarla ahí se vería como un tajo.
        val fin = anchos.indexOfLast { it >= n * 0.02f }.let { if (pie >= 0 && it - pie in 0..(if (nitida) n else (n * 0.12f).toInt())) it else pie }
        if (fin < n * 0.6f) delante = false
        val corte = if (alto < n * 0.02f) (0..(n * 0.02f).toInt()).maxOf { anchos[it] } else 0
        if (corte > n * (if (gente) 0.56f else 0f)) delante = false
        // Si no llega hasta abajo se mide completa: de un marco, el puro renglón de arriba parece macizo.
        if (relleno(m, n, alto, if (pie < n * 0.6f) anchos.indexOfLast { it > 0 } else pie) < (if (!gente) 0.9f else if (nitida) 0.5f else 0.8f)) return null
        val limpia = if (!gente) 2.6f else if (acuerdo >= 0.7f) 6.6f else if (acuerdo >= 0.5f) 5.2f else 3f
        if (difusa(m, n) > limpia) return null

        val picos = cabezas(m, n)
        if (todas && picos.any { (donde, arriba) -> !conCuerpo(m, n, donde, arriba, pie) }) delante = false
        val centros = picos.takeIf { it.size > 1 }?.map { (donde, arriba) -> centro(m, n, donde, arriba) } ?: listOf(centro(m, n, 0 until n, alto))
        // Una cabeza mide de ancho como un quinto de su portada; de más, para que no quede pegada a la orilla.
        val ancho = max(if (centros.size < 2) 0f else (centros.max() - centros.min()) / n + 0.24f, 0.75f * masAncho / n)
        return LugarDeFigura(alto.toFloat() / n, (centros.min() + centros.max()) / 2 / n, (fin + 1f) / n, ancho.coerceAtMost(1f), corte > 0, delante)
    }

    /** Qué tan maciza es: de orilla a orilla de cada renglón, cuánto está lleno. Un cuerpo pasa de 0.9; unas letras sueltas o un marco, no. */
    private fun relleno(m: FloatArray, n: Int, alto: Int, pie: Int): Float {
        var suma = 0f
        var van = 0
        for (y in alto..pie) {
            var de = -1
            var a = 0
            var llenos = 0
            for (x in 0 until n) if (m[y * n + x] > 0.5f) { if (de < 0) de = x; a = x; llenos++ }
            if (de >= 0) { suma += llenos.toFloat() / (a - de + 1); van++ }
        }
        return if (van == 0) 0f else suma / van
    }

    /** Cuántos puntos de duda hay por cada punto de orilla. Una orilla buena tiene de uno a tres; una manchada, más de seis. */
    private fun difusa(m: FloatArray, n: Int): Float {
        var orilla = 0
        var duda = 0
        for (i in m.indices) {
            if (m[i] > 0.1f && m[i] < 0.9f) duda++
            if (m[i] <= 0.5f) continue
            val x = i % n
            if (x == 0 || x == n - 1 || i < n || i >= n * (n - 1) || m[i - 1] <= 0.5f || m[i + 1] <= 0.5f || m[i - n] <= 0.5f || m[i + n] <= 0.5f) orilla++
        }
        return if (orilla == 0) Float.MAX_VALUE else duda.toFloat() / orilla
    }

    /** El centro de la cabeza que empieza en [arriba] dentro de las columnas [donde]. */
    private fun centro(m: FloatArray, n: Int, donde: IntRange, arriba: Int): Float {
        var peso = 1e-6f
        var suma = 1e-6f * (donde.first + donde.last) / 2
        for (y in arriba until min(n, arriba + (n * 0.14f).toInt())) for (x in donde) { val v = m[y * n + x]; peso += v; suma += v * x }
        return suma / peso
    }

    private fun conCuerpo(m: FloatArray, n: Int, donde: IntRange, arriba: Int, pie: Int): Boolean {
        val cx = centro(m, n, donde, arriba)
        var lleno = 0f
        var van = 0
        for (y in arriba + (n * 0.06f).toInt()..pie) for (x in (cx - n * 0.03f).toInt().coerceAtLeast(0)..(cx + n * 0.03f).toInt().coerceAtMost(n - 1)) { lleno += m[y * n + x]; van++ }
        return van > 0 && lleno / van >= 0.88f
    }

    /** Cada pico de la silueta que se separa del de junto por un valle: entre qué columnas está y dónde empieza. */
    private fun cabezas(m: FloatArray, n: Int): List<Pair<IntRange, Int>> {
        val techo = FloatArray(n) { x -> ((0 until n).firstOrNull { m[it * n + x] > 0.5f } ?: n).toFloat() }
        val suave = FloatArray(n) { x -> (x - 4..x + 4).map { techo[it.coerceIn(0, n - 1)] }.average().toFloat() }
        val picos = ArrayList<Int>()
        for (x in suave.indices.sortedBy { suave[it] }) {
            // De la mitad para abajo ya no son cabezas: son manos, o lo que cargan.
            if (suave[x] > n * 0.6f) break
            if (picos.all { q -> (min(x, q)..max(x, q)).maxOf { suave[it] } - suave[x] >= n * 0.05f }) picos += x
        }
        return picos.map { x -> (x - (n * 0.12f).toInt()).coerceAtLeast(0)..(x + (n * 0.12f).toInt()).coerceAtMost(n - 1) to suave[x].toInt() }
    }
}
