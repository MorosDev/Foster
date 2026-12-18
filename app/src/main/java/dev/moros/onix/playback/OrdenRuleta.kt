package dev.moros.onix.playback

/** Solo cambia la navegación de ExoPlayer. No escribe la playlist ni reemplaza la cola. */
internal fun ordenRuletaDeCola(
    cola: List<String>,
    previa: List<Int>,
    actual: Int,
    deseado: List<String>,
    nueva: Boolean,
): IntArray {
    val natural = cola.indices.toList()
    if (actual !in cola.indices) return natural.toIntArray()
    val recorrido = previa.takeIf {
        it.size == cola.size && it.toSet().size == it.size && it.all { indice -> indice in cola.indices }
    } ?: natural
    val pos = recorrido.indexOf(actual)
    val pasado = if (nueva) listOf(actual) else recorrido.take(pos + 1)
    val futuro = if (nueva) recorrido.filterNot { it == actual } else recorrido.drop(pos + 1)
    // Después de la que suena va lo que está DEBAJO de ella en la lista revuelta; lo de arriba, al final.
    val donde = deseado.indexOf(cola[actual])
    val siguiente = if (donde < 0) deseado else deseado.drop(donde + 1) + deseado.take(donde)
    val rango = siguiente.withIndex().associate { it.value to it.index }
    val mezcladas = futuro.filter { cola[it] in rango }.sortedBy { rango.getValue(cola[it]) }.iterator()
    return (pasado + futuro.map { if (cola[it] in rango) mezcladas.next() else it }).toIntArray()
}
