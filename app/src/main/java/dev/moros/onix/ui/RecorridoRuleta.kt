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
