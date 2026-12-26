package dev.moros.onix.ui

import dev.moros.onix.data.Letras

/** Una palabra con su momento. [fuerza] (0..1) = qué tanto la sostiene quien canta. */
internal class PalabraViva(val texto: String, val ms: Long, val dura: Long, val fuerza: Float)

/** Un verso listo para dibujarse palabra por palabra. Sin palabras es un rato de pura música. */
internal class VersoVivo(
    val ms: Long,
    /** Cuándo se termina de cantar. */
    val fin: Long,
    val palabras: List<PalabraViva>,
    /** Antes de él hubo una pausa: empieza otra parte de la canción. */
    val abre: Boolean = false,
    /** Su traducción, si está puesta. */
    val debajo: String = "",
) {
    val esMusica get() = palabras.isEmpty()
    val texto: String by lazy { palabras.joinToString(" ") { it.texto } }
}

/** El verso se pone un poquito antes de que se cante, para que ya esté cuando empiece. */
internal const val ADELANTO_VERSO = 280L

/** Una pausa más larga que esto entre dos versos es un rato de música. */
private const val PURA_MUSICA = 5_000L
private const val PAUSA = 1_400L

private val VOCALES = Regex("[aeiouáéíóúüàèìòùâêîôûãõäëïö]+", RegexOption.IGNORE_CASE)

internal fun silabas(palabra: String): Int = VOCALES.findAll(palabra).count().coerceAtLeast(1)

/** Lo que tarda en cantarse una palabra, a ojo. Solo importa comparada con las demás del mismo verso. */
private fun esperado(palabra: String): Float = 100f + 170f * silabas(palabra)

/**
 * La letra con el momento de cada palabra. Algunas canciones lo traen; en las demás solo se sabe cuándo empieza el verso, y las palabras se
 * reparten por sus sílabas en lo que dura. [duraMs] = lo que dura la canción (0 si no se sabe).
 */
internal fun versosVivos(lineas: List<Letras.Linea>, duraMs: Long): List<VersoVivo> {
    val sale = ArrayList<VersoVivo>()
    val primera = lineas.firstOrNull() ?: return sale
    if (primera.ms > 2_500 && cantada(primera)) sale += VersoVivo(0, primera.ms, emptyList())
    var abre = true
    lineas.forEachIndexed { i, l ->
        val sigue = lineas.getOrNull(i + 1)?.ms ?: maxOf(duraMs, l.ms + 6_000)
        val hueco = (sigue - l.ms).coerceAtLeast(0)
        if (!cantada(l)) {
            abre = true
            val antes = sale.lastOrNull()
            when {
                antes != null && antes.esMusica -> { sale.removeAt(sale.lastIndex); sale += VersoVivo(antes.ms, sigue, emptyList()) }
                hueco >= 2_500 -> sale += VersoVivo(l.ms, sigue, emptyList())
            }
            return@forEachIndexed
        }
        val principal = l.texto.substringBefore('\n').trim()
        val palabras = if (l.marcas.isNotEmpty()) conMarcas(l, principal, sigue) else repartidas(principal, l.ms, hueco)
        val fin = palabras.last().let { it.ms + it.dura }
        val antes = sale.lastOrNull()
        if (antes != null && !antes.esMusica && l.ms - antes.fin > PAUSA) abre = true
        sale += VersoVivo(l.ms, fin, palabras, abre, l.texto.substringAfter('\n', "").trim())
        abre = false
        if (sigue - fin >= PURA_MUSICA && lineas.getOrNull(i + 1)?.let(::cantada) != false) sale += VersoVivo(fin + 400, sigue, emptyList())
    }
    return sale
}

private fun cantada(l: Letras.Linea) = l.texto.substringBefore('\n').any { it.isLetterOrDigit() }

/** Las palabras con dónde empieza cada una. Un signo suelto («—», «♪») se va con la de antes. */
private fun partir(texto: String): List<Pair<String, Int>> {
    val sale = ArrayList<Pair<String, Int>>()
    for (m in Regex("\\S+").findAll(texto)) {
        if (sale.isNotEmpty() && m.value.none { it.isLetterOrDigit() }) sale[sale.lastIndex] = sale.last().let { "${it.first} ${m.value}" to it.second }
        else sale += m.value to m.range.first
    }
    return sale
}

private fun repartidas(texto: String, ms: Long, hueco: Long): List<PalabraViva> {
    val partes = partir(texto)
    val pesos = partes.map { esperado(it.first) }
    val normal = pesos.sum()
    val cabe = hueco * 0.86f
    // Ni más rápido de lo que alguien puede cantar ni tan lento que la última palabra llegue cuando ya nadie canta.
    val dura = cabe.coerceIn(normal * 0.45f, normal * 1.9f).coerceAtMost(maxOf(hueco - 60f, partes.size * 60f))
    // Si sobra tiempo, casi siempre es porque la última se sostiene.
    val sostenida = if (cabe > normal * 1.9f) normal * 0.35f else 0f
    var t = 0f
    return partes.mapIndexed { i, (p, _) ->
        val d = pesos[i] / normal * dura + if (i == partes.lastIndex) sostenida else 0f
        val ultima = i == partes.lastIndex && dura > normal * 1.3f
        PalabraViva(p, ms + t.toLong(), d.toLong().coerceAtLeast(60), if (ultima) 0.9f else 0.5f).also { t += d }
    }
}

private fun conMarcas(l: Letras.Linea, principal: String, sigue: Long): List<PalabraViva> {
    val corrido = l.texto.indexOf(principal).coerceAtLeast(0)
    val partes = partir(principal)
    val empieza = partes.map { (_, x) -> l.marcas.firstOrNull { it.fin > x + corrido }?.ms ?: l.ms }
    val duran = partes.mapIndexed { i, (p, _) ->
        val hasta = empieza.getOrNull(i + 1) ?: minOf(sigue, empieza[i] + (esperado(p) * 2.2f).toLong())
        // Una pausa a media línea no es una palabra larguísima.
        (hasta - empieza[i]).coerceAtMost((esperado(p) * 3).toLong()).coerceAtLeast(60)
    }
    val ritmo = duran.sum() / partes.sumOf { esperado(it.first).toDouble() }.toFloat()
    return partes.mapIndexed { i, (p, _) ->
        PalabraViva(p, empieza[i], duran[i], (0.5f + 0.4f * (duran[i] / (esperado(p) * ritmo) - 1f)).coerceIn(0.35f, 1f))
    }
}

/** El que va en [ms]: el último que ya empezó, o -1 si todavía no hay ninguno. */
internal fun List<VersoVivo>.cual(ms: Long): Int {
    var a = 0
    var b = size
    while (a < b) {
        val m = (a + b) / 2
        if (this[m].ms - ADELANTO_VERSO <= ms) a = m + 1 else b = m
    }
    return a - 1
}

/** El verso que se puede leer en [i] viniendo de [desde]: los ratos de música se brincan hacia donde se iba. null = no hay ninguno cantado. */
internal fun List<VersoVivo>.paraLeer(i: Int, desde: Int): Int? {
    val de = i.coerceIn(0, lastIndex.coerceAtLeast(0))
    fun busca(paso: Int) = generateSequence(de) { it + paso }.takeWhile { it in indices }.firstOrNull { !this[it].esMusica }
    val hacia = if (i >= desde) 1 else -1
    return busca(hacia) ?: busca(-hacia)
}

/**
 * Maneras de partir unas palabras en renglones, cada renglón con las que lleva. Con pocas son todas; con muchas (serían miles), solo la más
 * pareja de cada cantidad de renglones, según lo que mide cada palabra.
 */
internal fun cortes(anchos: List<Float>): List<List<IntRange>> {
    val n = anchos.size
    if (n == 0) return emptyList()
    if (n <= 9) return (0 until (1 shl (n - 1))).map { b ->
        val sale = ArrayList<IntRange>()
        var de = 0
        for (i in 1 until n) if ((b shr (i - 1)) and 1 == 1) { sale += de until i; de = i }
        sale += de until n
        sale
    }
    val van = FloatArray(n + 1)
    for (i in 0 until n) van[i + 1] = van[i] + anchos[i]
    return (2..minOf(9, n)).map { k ->
        // mejor[r][i] = el renglón más ancho si las primeras i palabras van en r renglones.
        val mejor = Array(k + 1) { FloatArray(n + 1) { Float.MAX_VALUE } }
        val corte = Array(k + 1) { IntArray(n + 1) }
        mejor[0][0] = 0f
        for (r in 1..k) for (i in r..n) for (j in r - 1 until i) {
            val x = maxOf(mejor[r - 1][j], van[i] - van[j])
            if (x < mejor[r][i]) { mejor[r][i] = x; corte[r][i] = j }
        }
        val sale = ArrayList<IntRange>()
        var i = n
        for (r in k downTo 1) { sale += corte[r][i] until i; i = corte[r][i] }
        sale.reversed()
    }
}
