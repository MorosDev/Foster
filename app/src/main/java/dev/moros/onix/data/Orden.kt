package dev.moros.onix.data

import java.text.Collator
import java.util.Locale

/** Cómo se ordena la biblioteca. Las playlists y la cola se ordenan a mano. */
enum class Orden(val nombre: String) {
    TITULO("Título"),
    ARTISTA("Artista"),
    RECIENTES("Recién agregadas"),
    ESCUCHADAS("Más escuchadas"),
}

/** Compara sin fijarse en acentos ni mayúsculas ("Ángel" va con "angel"). */
private val colacion: Collator = Collator.getInstance(Locale("es", "MX")).apply { strength = Collator.PRIMARY }

private val porTitulo = Comparator<Song> { a, b -> colacion.compare(a.title, b.title) }

/**
 * Ordena las canciones. [escuchas] es cuántas veces se escuchó cada una (por ID);
 * se usa para "Más escuchadas", y los empates se resuelven por título.
 */
fun ordenar(songs: List<Song>, orden: Orden, escuchas: Map<Long, Int>): List<Song> = when (orden) {
    Orden.TITULO -> songs.sortedWith(porTitulo)
    // Las que no tienen artista van al final.
    Orden.ARTISTA -> songs.sortedWith(
        compareBy<Song> { it.artist.isBlank() }
            .thenComparator { a, b -> colacion.compare(a.artist, b.artist) }
            .then(porTitulo),
    )
    Orden.RECIENTES -> songs.sortedWith(compareByDescending<Song> { it.dateAdded }.then(porTitulo))
    Orden.ESCUCHADAS -> songs.sortedWith(compareByDescending<Song> { escuchas[it.id] ?: 0 }.then(porTitulo))
}

/** Cuenta como escuchada si sonó al menos 30 s o llegó al final. */
fun contarEscuchas(registro: List<Escucha>): Map<Long, Int> =
    registro.filter { it.completa || it.escuchadoMs >= 30_000 }.groupingBy { it.id }.eachCount()
