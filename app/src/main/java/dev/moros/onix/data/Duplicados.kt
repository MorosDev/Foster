package dev.moros.onix.data

/**
 * Canciones repetidas en el celular: mismo título y artista (sin acentos, mayúsculas ni lo de entre paréntesis) y casi
 * la misma duración (±2 s), sin importar cómo se llame el archivo ("Canción", "Canción (1)"…).
 * En cada grupo se sugiere quedarse con la MÁS ANTIGUA (la original: la que ya suele estar en playlists y favoritos).
 */
object Duplicados {
    data class Grupo(val queda: Song, val copias: List<Song>) {
        val todas get() = listOf(queda) + copias
    }

    fun buscar(canciones: List<Song>): List<Grupo> =
        canciones.filter { !it.esRemota }
            .groupBy { normalTexto(it.title) + "|" + normalTexto(artistaPrincipal(it.artist)) }
            .values
            .flatMap { mismas -> porDuracion(mismas.sortedBy { it.durationMs }) }
            .filter { it.size > 1 }
            .map { g ->
                val orden = g.sortedWith(compareBy<Song> { it.dateAdded }.thenBy { it.id })
                Grupo(orden.first(), orden.drop(1))
            }
            .sortedBy { it.queda.title.lowercase() }

    /** Separa las que tienen el mismo nombre pero duran distinto (otra versión, en vivo…): esas no son copias. */
    private fun porDuracion(ordenadas: List<Song>): List<List<Song>> {
        val grupos = mutableListOf<MutableList<Song>>()
        ordenadas.forEach { s ->
            val ultimo = grupos.lastOrNull()
            if (ultimo != null && s.durationMs - ultimo.last().durationMs <= 2_000) ultimo += s else grupos += mutableListOf(s)
        }
        return grupos
    }
}
