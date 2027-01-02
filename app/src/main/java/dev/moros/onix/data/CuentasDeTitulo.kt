package dev.moros.onix.data

import kotlin.math.max
import kotlin.math.min

/**
 * El título que va impreso encima de quien sale en la portada, sin Android. Al recortarlo se viene con él y queda mocho: aquí se ve qué puntos son letra, si se puede
 * quitar sin que se note y, si sí, qué se rellena y qué se quita con todo y silueta. Con cualquier duda no se puede: una mancha se ve peor que la portada completa.
 */
internal object CuentasDeTitulo {
    const val LADO = CuentasDeBrillos.LADO
    private const val N = LADO

    enum class Que { /** No trae letras a la mitad, o son tan chicas que no estorban. */ NADA, LIMPIO, /** Las trae y no se pueden quitar bien. */ SUCIO }

    /** En cuadros de [LADO]: [hueco] = qué tanto se rellena cada punto; [queda] = qué tanto se queda de la silueta (lo demás era letra fuera del cuerpo). */
    class Visto(val que: Que, val hueco: FloatArray, val queda: FloatArray, val medidas: Medidas)

    /** Todo en partes de la figura, menos [hondo], que va en puntos. */
    data class Medidas(
        /** Las de renglones que se salen de la figura: al recortarla quedaron a la mitad. Un título (o lo que diga una playera) que cabe entero no estorba. */
        val mochas: Float,
        /** Lo que sí se pudo separar como letra. */
        val separadas: Float,
        /** Renglones que vio el modelo y que no se pudieron separar: se quedarían. */
        val sobra: Float,
        /** Qué tanto es gente lo que rodea a las letras: en una franja, un sello o un marco, al quitarlas queda la franja vacía. */
        val sobreGente: Float,
        /** Qué tan adentro queda lo más hondo del hueco: de ahí ya no se sabe qué había y sale una mancha. */
        val hondo: Float,
        /** Cuánto del hueco cae en una cara: a nadie se le pinta la cara. */
        val enCara: Float = 0f,
    )

    /**
     * [foto] = rojo, verde y azul de la portada, en cuadros de [LADO]. [vistas] = lo que vio el modelo de letras. [clases] = lo del modelo de personas, seis por punto en un cuadro de [lado]. [silueta] = qué
     * tan tapado está cada punto de la figura.
     */
    fun ver(foto: Array<FloatArray>, vistas: List<CuentasDeBrillos.Vista>, clases: FloatArray, lado: Int, silueta: FloatArray): Visto {
        fun clase(vararg k: Int) = MascaraDeRecorte.estirar(FloatArray(lado * lado) { i -> k.fold(0f) { s, c -> s + clases[i * 6 + c] } }, lado, N)
        // 1 pelo, 2 piel, 3 cara, 4 ropa.
        val gente = clase(1, 2, 3, 4)
        val cara = clase(3)
        val piel = clase(1, 2, 3)
        val figura = BooleanArray(N * N) { silueta[it] > 0.5f }
        val area = max(1, figura.count { it }).toFloat()

        val vio = BooleanArray(N * N)
        for (v in vistas) { val m = MascaraDeRecorte.estirar(v.visto, v.lado, N); val corte = if (v.seguro > 0.9f) 0.6f else 0.5f; for (i in vio.indices) if (m[i] > corte) vio[i] = true }
        val letras = CuentasDeBrillos.letras(foto[0], foto[1], foto[2], vistas)
        soloRenglones(vio, letras, figura, cara, clase(5))
        val soloLetras = letras.copyOf()
        // Un «renglón» que tapa una cara o que es casi todo piel no es un título: confundió a la persona con letras.
        val (de, cuantos) = MascaraDeRecorte.trozos(MascaraDeRecorte.crecer(letras, N, 6), N, 0.3f)
        val total = IntArray(cuantos.size); val enCara = IntArray(cuantos.size); val enPiel = IntArray(cuantos.size)
        val conRenglon = BooleanArray(cuantos.size)
        for (i in de.indices) if (de[i] > 0) { if (vio[i]) conRenglon[de[i]] = true; if (letras[i] > 0.3f) { total[de[i]]++; if (cara[i] > 0.5f) enCara[de[i]]++; if (piel[i] > 0.6f) enPiel[de[i]]++ } }
        for (i in de.indices) if (de[i] > 0 && (!conRenglon[de[i]] || enCara[de[i]] > 0.12f * total[de[i]] || enPiel[de[i]] > 0.6f * total[de[i]])) soloLetras[i] = 0f

        // Antes de completarlas: una ropa del color de la tinta contaría como letra.
        val mochas = mochas(soloLetras, vio, figura)
        completar(soloLetras, vio, foto)
        for (i in vio.indices) if (!figura[i]) vio[i] = false

        // Con su sombra y su contorno, y también lo que queda entre una letra y otra: si no, del relleno asoman puntitos y se vuelve a leer.
        val lejos = cerca(BooleanArray(N * N) { soloLetras[it] > 0.4f }, SOMBRA)
        val es = BooleanArray(N * N) { lejos[it] < 0f }
        val cuerpo = BooleanArray(N * N) { !es[it] && figura[it] && gente[it] > 0.45f }
        val fuera = salidas(es, cuerpo, figura)
        val hueco = FloatArray(N * N) { if (es[it] && figura[it] && !fuera[it]) 1f else 0f }

        val rodea = vio.indices.filter { !es[it] && figura[it] && lejos[it] < 5f }
        val medidas = Medidas(
            mochas = mochas / area,
            separadas = es.indices.count { es[it] && figura[it] } / area,
            sobra = sobra(vio, es) / area,
            sobreGente = if (rodea.isEmpty()) 1f else rodea.sumOf { gente[it].toDouble() }.toFloat() / rodea.size,
            hondo = -CuentasDeCapas.distancia(hueco, N).min().coerceAtMost(0f),
            enCara = hueco.indices.count { hueco[it] > 0f && cara[it] > 0.5f } / area,
        )
        return Visto(
            decidir(medidas), MascaraDeRecorte.promedio(hueco, N, 1), MascaraDeRecorte.promedio(FloatArray(N * N) { if (fuera[it]) 0f else 1f }, N, 1), medidas,
        )
    }

    fun decidir(m: Medidas): Que = when {
        m.mochas <= 0.006f -> Que.NADA
        m.sobra <= 0.004f && m.sobreGente >= 0.6f && m.hondo <= 19f && m.enCara <= 0.001f && m.separadas <= 0.25f -> Que.LIMPIO
        else -> Que.SUCIO
    }

    /** Cuánto se le agrega a una letra por cada lado, en puntos. */
    private const val SOMBRA = 5f
    /** Dos letras más juntas que el doble de esto se vuelven una sola mancha. */
    private const val JUNTAS = 8f

    /** A cuántos puntos queda [m] ya crecida [crece] y con sus huecos angostos cerrados: negativo es adentro. */
    private fun cerca(m: BooleanArray, crece: Float): FloatArray {
        val d = CuentasDeCapas.distancia(FloatArray(N * N) { if (m[it]) 1f else 0f }, N)
        val cerrada = CuentasDeCapas.distancia(FloatArray(N * N) { if (d[it] < crece + JUNTAS) 1f else 0f }, N)
        return FloatArray(N * N) { min(d[it] - crece, cerrada[it] + JUNTAS) }
    }

    /** Lo que le faltó a cada renglón de [vio]: los puntos de junto que se parecen más a la tinta que a lo que tiene atrás. */
    private fun completar(letras: FloatArray, vio: BooleanArray, foto: Array<FloatArray>) {
        val (de, mide) = MascaraDeRecorte.trozos(FloatArray(N * N) { if (vio[it]) 1f else 0f }, N, 0.5f)
        for (d in 1 until mide.size) {
            if (mide[d] < 40) continue
            var x0 = N; var x1 = 0; var y0 = N; var y1 = 0
            for (i in de.indices) if (de[i] == d) { x0 = min(x0, i % N); x1 = max(x1, i % N); y0 = min(y0, i / N); y1 = max(y1, i / N) }
            // El modelo marca nada más lo de en medio de cada renglón: la letra llega como a otro tanto por arriba y por abajo.
            val aire = (min(x1 - x0, y1 - y0) * 0.8f).toInt().coerceIn(6, 28)
            val junto = CuentasDeCapas.distancia(FloatArray(N * N) { if (de[it] == d) 1f else 0f }, N)
            val zona = ArrayList<Int>()
            for (y in max(0, y0 - aire)..min(N - 1, y1 + aire)) for (x in max(0, x0 - aire)..min(N - 1, x1 + aire)) if (junto[y * N + x] < aire) zona += y * N + x
            fun color(si: (Int) -> Boolean): FloatArray? { val s = FloatArray(3); var van = 0; for (i in zona) if (si(i)) { for (k in 0..2) s[k] += foto[k][i]; van++ }; return if (van < 30) null else FloatArray(3) { s[it] / van } }
            val tinta = color { letras[it] > 0.7f } ?: continue
            val atras = color { letras[it] < 0.1f } ?: continue
            val va = FloatArray(3) { tinta[it] - atras[it] }
            val largo = va[0] * va[0] + va[1] * va[1] + va[2] * va[2]
            if (largo < 0.06f) continue
            for (i in zona) {
                val t = (0..2).sumOf { k -> ((foto[k][i] - atras[k]) * va[k]).toDouble() }.toFloat() / largo
                if (t > 0.45f) letras[i] = max(letras[i], 0.6f)
            }
        }
    }

    private val LADOS = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, -1 to 1, 1 to -1, -1 to -1)

    /** Las letras (y lo que queda entre ellas) que no están encima del cuerpo: para casi todos lados dan al fondo. Se quitan con todo y silueta. */
    private fun salidas(es: BooleanArray, cuerpo: BooleanArray, figura: BooleanArray): BooleanArray {
        val dentro = FloatArray(N * N)
        for (i in es.indices) {
            if (!es[i]) continue
            val alFondo = LADOS.count { (dx, dy) ->
                var x = i % N + dx
                var y = i / N + dy
                while (x in 0 until N && y in 0 until N) {
                    val j = y * N + x
                    if (cuerpo[j]) return@count false
                    if (!es[j] && !figura[j]) return@count true
                    x += dx; y += dy
                }
                false
            }
            dentro[i] = if (alFondo <= 3) 1f else 0f
        }
        val parejo = MascaraDeRecorte.promedio(dentro, N, 3)
        val sale = FloatArray(N * N) { if (es[it] && parejo[it] < 0.5f && !cuerpo[it]) 1f else 0f }
        if (sale.none { it > 0f }) return BooleanArray(N * N)
        // Se cierra: entre una letra y otra quedaban puntitos de lo que tenían atrás.
        val cerrada = cerca(BooleanArray(N * N) { sale[it] > 0f }, 0f)
        val fuera = BooleanArray(N * N) { sale[it] > 0f || cerrada[it] < 0f && !cuerpo[it] }
        // Lo que se queda suelto y es una migaja, también se va.
        val (de, mide) = MascaraDeRecorte.trozos(FloatArray(N * N) { if (figura[it] && !fuera[it]) 1f else 0f }, N, 0.5f)
        val minimo = (mide.maxOrNull() ?: 0) * 0.03f
        for (i in de.indices) if (de[i] > 0 && mide[de[i]] < minimo) fuera[i] = true
        return fuera
    }

    /**
     * Los tres colores de la portada ([foto], en cuadros de [n]) con el hueco de [v] relleno. Solo cuentan los colores de la figura que no son letra: los del fondo
     * de la foto se le meterían por la orilla.
     */
    fun rellenar(foto: Array<FloatArray>, v: Visto, silueta: FloatArray, n: Int): Array<FloatArray> {
        val hueco = MascaraDeRecorte.estirar(v.hueco, N, n)
        val queda = MascaraDeRecorte.estirar(FloatArray(N * N) { v.queda[it] * silueta[it] }, N, n)
        return CuentasDeCapas.rellenar(foto, FloatArray(n * n) { max(if (hueco[it] > 0.05f) 1f else 0f, 1f - queda[it]) }, n)
    }

    /** Deja en [vio] nada más lo que puede ser un renglón: el modelo también ve letras en unas cejas, en una tela con dibujos o en la cinta de un sombrero. */
    private fun soloRenglones(vio: BooleanArray, letras: FloatArray, figura: BooleanArray, cara: FloatArray, cosas: FloatArray) {
        val (de, mide) = MascaraDeRecorte.trozos(FloatArray(N * N) { if (vio[it]) 1f else 0f }, N, 0.5f)
        val k = mide.size
        val x0 = IntArray(k) { N }; val x1 = IntArray(k); val y0 = IntArray(k) { N }; val y1 = IntArray(k); val enCara = FloatArray(k); val enCosas = FloatArray(k); val dentro = IntArray(k); val separadas = IntArray(k); val enFigura = IntArray(k)
        for (i in de.indices) {
            val d = de[i]
            if (d == 0) continue
            x0[d] = min(x0[d], i % N); x1[d] = max(x1[d], i % N); y0[d] = min(y0[d], i / N); y1[d] = max(y1[d], i / N)
            enCara[d] += cara[i]; enCosas[d] += cosas[i]
            if (figura[i]) dentro[d]++
            if (letras[i] > 0.4f) { separadas[d]++; if (figura[i]) enFigura[d]++ }
        }
        val no = BooleanArray(k) { d ->
            val ancho = x1[d] - x0[d] + 1
            val alto = y1[d] - y0[d] + 1
            d > 0 && (enCara[d] > 0.5f * mide[d] || enCosas[d] > 0.5f * mide[d] && ancho < N / 6 || ancho < 1.5f * alto && max(ancho, alto) < N / 8 ||
                // Enorme, sin una sola letra que separar y a medias fuera de la figura: el título va por detrás, o es el hueco entre dos personas.
                alto > N / 8 && separadas[d] < 0.02f * mide[d] && dentro[d] < 0.7f * mide[d] ||
                // Hay letras fuera de la figura y adentro ninguna: pasa por detrás de ella.
                dentro[d] < 0.9f * mide[d] && enFigura[d] < 0.02f * dentro[d] && separadas[d] > 0.1f * (mide[d] - dentro[d]))
        }
        for (i in de.indices) if (no[de[i]]) vio[i] = false
    }

    /** Cuántos puntos de la figura son de un renglón que se sale de ella. */
    private fun mochas(letras: FloatArray, vio: BooleanArray, figura: BooleanArray): Float {
        val son = FloatArray(N * N) { if (letras[it] > 0.4f || vio[it]) 1f else 0f }
        val (de, mide) = MascaraDeRecorte.trozos(MascaraDeRecorte.crecer(son, N, 6), N, 0.5f)
        val todas = IntArray(mide.size)
        val dentro = IntArray(mide.size)
        for (i in de.indices) if (de[i] > 0 && son[i] > 0f) { todas[de[i]]++; if (figura[i]) dentro[de[i]]++ }
        return mide.indices.sumOf { k -> if (dentro[k] < 0.97f * todas[k]) dentro[k] else 0 }.toFloat()
    }

    /** Los puntos de los renglones de [vio] de los que se separó menos de la mitad. */
    private fun sobra(vio: BooleanArray, es: BooleanArray): Float {
        val (de, mide) = MascaraDeRecorte.trozos(FloatArray(N * N) { if (vio[it]) 1f else 0f }, N, 0.5f)
        val cubre = IntArray(mide.size)
        for (i in de.indices) if (de[i] > 0 && es[i]) cubre[de[i]]++
        return mide.indices.sumOf { k -> if (k > 0 && mide[k] > 40 && cubre[k] < 0.5f * mide[k]) mide[k] else 0 }.toFloat()
    }
}
