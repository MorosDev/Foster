package dev.moros.onix.ui

import dev.moros.onix.data.Song
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.playback.ordenRuletaDeCola
import kotlin.math.roundToInt

/** Conserva el ancla visual y proyecta solo las canciones de la playlist. */
internal fun recorridoVisibleRuleta(ids: List<Long>, recorrido: List<Long>): List<Long> {
    val permitidas = ids.toHashSet()
    val reales = recorrido.filter { it in permitidas }.distinct()
    val ancla = ids.firstOrNull { it in reales }
    val pos = ancla?.let { reales.indexOf(it) } ?: 0
    val rotadas = reales.drop(pos) + reales.take(pos)
    val usadas = rotadas.toHashSet()
    return rotadas + ids.filterNot { it in usadas }
}

internal fun cancionesEnRecorrido(canciones: List<Song>, recorrido: List<Long>): List<Song> {
    val porId = canciones.associateBy { it.id }
    return recorridoVisibleRuleta(canciones.map { it.id }, recorrido).mapNotNull { porId[it] }
}

/** Prevé el resultado del servicio sin modificar la cola ni el audio. */
internal fun predecirRecorridoRuleta(deseado: List<Song>, estado: PlayerState): List<Song> {
    val recorrido = estado.recorridoCola
    val natural = recorrido.sortedBy { it.index }
    if (natural.indices.any { natural[it].index != it }) return deseado
    val actual = natural.indexOfFirst { it.song.id == estado.song?.id }
    if (actual < 0 || deseado.none { it.id == estado.song?.id }) return deseado
    val ids = natural.map { it.song.id.toString() }
    val previa = if (estado.shuffle) recorrido.map { it.index } else natural.indices.toList()
    val resultado = ordenRuletaDeCola(ids, previa, actual, deseado.map { it.id.toString() }, false)
    return cancionesEnRecorrido(deseado, resultado.map { natural[it].song.id })
}

/** La portada se centra por el camino corto sin cambiar la lista. */
internal fun faseCercana(fase: Float, indice: Int, total: Int): Float {
    if (total <= 0 || indice < 0) return fase
    return indice + ((fase - indice) / total).roundToInt() * total.toFloat()
}

/** Cuántas cartas se ven a cada lado del Pasillo con [n] canciones (hasta 4: no lee todas en una playlist larga). */
internal fun ladosPasillo(n: Int): Pair<Int, Int> = if (n >= 9) 4 to 4 else n / 2 to (n - 1) / 2

/**
 * La tira que recorre el Pasillo al prender o quitar la ruleta. Empieza con lo que se ve ahora y termina con lo que
 * se verá en el orden nuevo, pegados: así nunca se cambian todas las cartas de golpe a media vuelta (con varias
 * portadas a la vista, ese cambio se notaba como un brinco). [desde] y [hasta] son posiciones dentro de [canciones];
 * [portadas] marca dónde va la portada de la playlist en vez de la de la canción.
 */
internal class CintaPasillo(
    val canciones: List<Song>,
    val desde: Int,
    val hasta: Int,
    val portadas: Set<Int>,
    /** El tamaño de la playlist: decide cuántas cartas se ven a los lados, igual antes y después del giro. */
    val lados: Int,
)

/** Posiciones de la tira: cada carta dice si sale de la lista de antes (true) o de la de después, y su índice ahí. */
internal class PosicionesCinta(val cartas: List<Pair<Boolean, Int>>, val desde: Int, val hasta: Int)

internal fun posicionesCinta(
    nAntes: Int,
    enfrenteAntes: Int,
    nDespues: Int,
    enfrenteDespues: Int,
    recorrido: Int,
    haciaAtras: Boolean,
): PosicionesCinta {
    val (izq, der) = ladosPasillo(minOf(nAntes, nDespues).coerceAtLeast(1))
    // Menos de una ventana completa de recorrido obligaría a cambiar cartas que están a la vista.
    val extra = (recorrido - (izq + der + 1)).coerceAtLeast(0)
    val deMasAntes = extra / 2
    val deMasDespues = extra - deMasAntes
    val cartas = ArrayList<Pair<Boolean, Int>>()
    fun tramo(deAntes: Boolean, centro: Int, desdeOff: Int, hastaOff: Int) {
        val n = if (deAntes) nAntes else nDespues
        for (off in desdeOff..hastaOff) cartas += deAntes to Math.floorMod(centro + off, n)
    }
    return if (!haciaAtras) {
        tramo(true, enfrenteAntes, -izq, der + deMasAntes)
        val largoAntes = cartas.size
        tramo(false, enfrenteDespues, -izq - deMasDespues, der)
        PosicionesCinta(cartas, izq, largoAntes + izq + deMasDespues)
    } else {
        tramo(false, enfrenteDespues, -izq, der + deMasDespues)
        val largoDespues = cartas.size
        tramo(true, enfrenteAntes, -izq - deMasAntes, der)
        PosicionesCinta(cartas, largoDespues + deMasAntes + izq, izq)
    }
}

internal fun armarCinta(
    antes: List<Song>,
    enfrenteAntes: Int,
    despues: List<Song>,
    enfrenteDespues: Int,
    recorrido: Int,
    haciaAtras: Boolean,
    portadaAntes: Long? = null,
    portadaDespues: Long? = null,
): CintaPasillo {
    val p = posicionesCinta(antes.size, enfrenteAntes, despues.size, enfrenteDespues, recorrido, haciaAtras)
    val canciones = p.cartas.map { (deAntes, i) -> if (deAntes) antes[i] else despues[i] }
    val portadas = p.cartas.indices.filter { k ->
        val (deAntes, _) = p.cartas[k]
        val portada = if (deAntes) portadaAntes else portadaDespues
        portada != null && canciones[k].id == portada
    }.toSet()
    return CintaPasillo(canciones, p.desde, p.hasta, portadas, despues.size.coerceAtLeast(1))
}
