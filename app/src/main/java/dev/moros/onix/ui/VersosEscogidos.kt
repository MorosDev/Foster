package dev.moros.onix.ui

import dev.moros.onix.data.Letras

/** Con más versos la letra queda tan chica que ya no se lee en una historia. */
internal const val MAX_VERSOS = 4

/** Lo más que dura un video: es el tope de casi todas las historias y estados. */
internal const val TOPE_DE_TOMA = 60_000L

/** Un poquito de canción antes del primer verso y después del último, para que no entre ni se corte de golpe. */
internal const val ANTES_DE_LA_TOMA = 500L
internal const val DESPUES_DE_LA_TOMA = 900L

/**
 * Los versos que se pueden escoger. Sin [conTiempos] solo se puede hacer una imagen: no se sabe cuándo se canta cada uno, y el momento de un verso es
 * en qué renglón va. [desfase] = lo que la persona le movió a la letra para que cayera con la canción.
 */
internal class LetraParaVersos(val versos: List<VersoVivo>, val conTiempos: Boolean, val duraMs: Long = 0, val desfase: Long = 0)

/** De cada renglón que se ve, cuál es en la letra de la canción: un renglón de la traducción es el del verso que traduce. */
internal fun renglonesDelOriginal(vista: List<String>, original: List<String>?): List<Int> {
    if (original == null || original.size == vista.size) return vista.indices.toList()
    var va = -1
    return vista.map { r -> if (original.getOrNull(va + 1) == r) va++; va.coerceAtLeast(0) }
}

/** null = no hay nada que escoger. */
internal fun letraParaVersos(letra: Letras.Letra?, duraMs: Long, desfase: Long = 0): LetraParaVersos? = when (letra) {
    is Letras.Letra.Sincronizada -> LetraParaVersos(versosVivos(letra.lineas, duraMs).filterNot { it.esMusica }, true, duraMs, desfase)
    is Letras.Letra.Simple -> {
        var abre = true
        val versos = letra.texto.lines().mapIndexedNotNull { i, l ->
            val palabras = l.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (palabras.none { p -> p.any { it.isLetterOrDigit() } }) { abre = true; null }
            else VersoVivo(i.toLong(), i.toLong(), palabras.map { PalabraViva(it, 0, 1, 0.5f) }, abre).also { abre = false }
        }
        LetraParaVersos(versos, false)
    }
    else -> null
}?.takeIf { it.versos.isNotEmpty() }

/** El tramo de la canción que se usa: del [desde] al [hasta], en milisegundos de la letra. */
internal class Toma(val desde: Long, val hasta: Long) { val dura get() = hasta - desde }

/** Nunca se sale de la canción: ahí ya no habría audio y el video quedaría disparejo. */
internal fun LetraParaVersos.toma(cuales: IntRange): Toma {
    val desde = (versos[cuales.first].ms - ANTES_DE_LA_TOMA).coerceAtLeast(maxOf(0, -desfase))
    val fin = versos[cuales.last].fin
    val hasta = fin + DESPUES_DE_LA_TOMA
    val tope = duraMs - desfase
    return Toma(desde, if (conTiempos && duraMs > 0 && tope > fin) minOf(hasta, tope) else hasta)
}

/** Lo escogido después de un toque; [porQueNo] = no se pudo, y se dice. */
internal class Escogidos(val cuales: IntRange, val porQueNo: String? = null)

/** Tocar junto a lo escogido lo alarga, tocar una orilla la quita y tocar lejos empieza de nuevo. */
internal fun LetraParaVersos.alTocar(cuales: IntRange, i: Int): Escogidos {
    if (i !in versos.indices || cuales.first == i && cuales.last == i) return Escogidos(cuales)
    if (i == cuales.first) return Escogidos(i + 1..cuales.last)
    if (i == cuales.last) return Escogidos(cuales.first until i)
    if (i != cuales.first - 1 && i != cuales.last + 1) return Escogidos(i..i)
    if (cuales.count() >= MAX_VERSOS) return Escogidos(cuales, "Hasta cuatro versos: con más, la letra queda muy chica.")
    val nuevos = minOf(i, cuales.first)..maxOf(i, cuales.last)
    if (conTiempos && toma(nuevos).dura > TOPE_DE_TOMA) return Escogidos(cuales, "Entre esos dos versos hay mucha música: el video pasaría de un minuto.")
    return Escogidos(nuevos)
}

/** El verso que va en [ms], o el que sigue si todavía no empieza ninguno. */
internal fun LetraParaVersos.masCerca(ms: Long): Int = (if (conTiempos) versos.cual(ms) else versos.indexOfLast { it.ms <= ms }).coerceAtLeast(0)

// ───────── Acomodar palabras ─────────

/** Una palabra en su lugar: [x] desde donde empieza su renglón. */
internal class PalabraPuesta(val palabra: PalabraViva, val x: Float, val ancho: Float)
internal class RenglonPuesto(val palabras: List<PalabraPuesta>, val ancho: Float, val base: Float)
internal class Parrafo(val tamano: Float, val renglones: List<RenglonPuesto>, val alto: Float)

/** Las medidas de un párrafo, en veces el tamaño de la letra. */
internal class MedidaDeParrafo(val grande: Float, val chico: Float, val renglon: Float, val junta: Float, val espacio: Float = 0.23f)

/**
 * Cada verso en su renglón; si no cabe se parte, y parejo: sin eso queda una palabra sola en el segundo. El tamaño baja hasta que todo entra en
 * [ancho] × [alto]. [mide] = lo que ocupa una palabra a ese tamaño.
 */
internal fun parrafo(versos: List<VersoVivo>, ancho: Float, alto: Float, m: MedidaDeParrafo, mide: (String, Float) -> Float): Parrafo {
    var s = m.grande
    while (true) {
        val medidas = HashMap<String, Float>()
        fun an(p: PalabraViva) = medidas.getOrPut(p.texto) { mide(p.texto, s) }
        val sep = m.espacio * s
        val porVerso = versos.map { v -> repartida(v.palabras, ancho, sep, ::an) }
        val cuantos = porVerso.sumOf { it.size }
        val mide1 = cuantos * m.renglon * s + (versos.size - 1) * m.junta * s
        val anchos = porVerso.flatten().maxOf { r -> anchoDe(r, sep, ::an) }
        val entra = mide1 <= alto && anchos <= ancho + 1
        // Debajo de [MedidaDeParrafo.chico] ya no importa en cuántos renglones quede: lo que no puede pasar es que se salga de su lugar.
        if (entra && (s <= m.chico || cuantos <= versos.size + RENGLONES_DE_MAS) || s < MINIMO) {
            var y = 0f
            val sale = ArrayList<RenglonPuesto>()
            porVerso.forEachIndexed { i, renglones ->
                if (i > 0) y += m.junta * s
                renglones.forEach { r ->
                    var x = 0f
                    val puestas = r.map { p -> PalabraPuesta(p, x, an(p)).also { x += an(p) + sep } }
                    sale += RenglonPuesto(puestas, anchoDe(r, sep, ::an), y + s * LINEA_BASE)
                    y += s * m.renglon
                }
            }
            return Parrafo(s, sale, y)
        }
        s *= 0.95f
    }
}

private const val RENGLONES_DE_MAS = 7
private const val MINIMO = 5f
private const val LINEA_BASE = 0.86f

private fun anchoDe(r: List<PalabraViva>, sep: Float, an: (PalabraViva) -> Float): Float = r.sumOf { an(it).toDouble() }.toFloat() + (r.size - 1) * sep

private fun llena(ps: List<PalabraViva>, ancho: Float, sep: Float, an: (PalabraViva) -> Float): List<List<PalabraViva>> {
    val sale = ArrayList<ArrayList<PalabraViva>>()
    var va = 0f
    ps.forEach { p ->
        if (sale.isEmpty() || va + sep + an(p) > ancho) { sale += arrayListOf(p); va = an(p) }
        else { sale.last() += p; va += sep + an(p) }
    }
    return sale
}

/** Los mismos renglones que salen llenando el ancho, pero lo más parejos que se pueda. */
private fun repartida(ps: List<PalabraViva>, ancho: Float, sep: Float, an: (PalabraViva) -> Float): List<List<PalabraViva>> {
    val llenos = llena(ps, ancho, sep, an)
    if (llenos.size == 1) return llenos
    var a = ancho * 0.4f
    var b = ancho
    repeat(9) {
        val medio = (a + b) / 2
        val asi = llena(ps, medio, sep, an)
        if (asi.size == llenos.size && asi.all { anchoDe(it, sep, an) <= medio + 0.1f }) b = medio else a = medio
    }
    return llena(ps, b, sep, an)
}

/** Un pedazo de la letra corrida: una palabra o la diagonal que separa los versos. [mia] = es de los versos escogidos. */
internal class Corrida(val texto: String, val x: Float, val mia: Boolean, val palabra: PalabraViva?)

/**
 * La letra corrida como en la hojita de un disco, con « / » entre verso y verso. Alrededor de los [cuales] van los versos completos que quepan en
 * [renglones], con los tuyos lo más en medio que se pueda. La diagonal va pegada a la palabra de antes: nunca empieza un renglón.
 */
internal fun letraCorrida(versos: List<VersoVivo>, cuales: IntRange, ancho: Float, renglones: Int, espacio: Float, mide: (String, Boolean) -> Float): List<List<Corrida>> {
    val diagonal = mide("/", false)
    val conDiagonal = mide(" /", false)
    fun corre(de: Int, a: Int): List<List<Corrida>> {
        val sale = arrayListOf(ArrayList<Corrida>())
        var x = 0f
        for (q in de..a) {
            val mio = q in cuales
            val ps = versos[q].palabras
            ps.forEachIndexed { n, p ->
                val w = mide(p.texto, mio)
                val cierra = n == ps.lastIndex && q < a
                val raya = if (cierra) conDiagonal else 0f
                if (x > 0 && x + w + raya > ancho) { sale += ArrayList<Corrida>(); x = 0f }
                sale.last() += Corrida(p.texto, x, mio, p)
                if (cierra) sale.last() += Corrida("/", x + w + raya - diagonal, false, null)
                x += w + raya + espacio
            }
        }
        return sale
    }
    var de = cuales.first
    var a = cuales.last
    var sale = corre(de, a)
    while (true) {
        val falta = if (cuales.first - de <= a - cuales.last) listOf(de - 1 to a, de to a + 1) else listOf(de to a + 1, de - 1 to a)
        val mas = falta.firstNotNullOfOrNull { (i, j) ->
            if (i < 0 || j > versos.lastIndex) null else corre(i, j).takeIf { it.size <= renglones }?.let { Triple(i, j, it) }
        } ?: return sale
        de = mas.first
        a = mas.second
        sale = mas.third
    }
}
