package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Sugerencias para UNA playlist, sacadas de ella misma: unas cuantas de sus canciones son las semillas, se piden
 * sus parecidas (la radio de cada una) y se ordenan por qué tanto encajan con la playlist. Antes se tomaba lo que
 * Foster te recomienda en general, así que a una playlist de puro rap le salían corridos y reggaetón.
 */
object SugerenciasDePlaylist {
    /** Cuántas semillas se piden por vuelta (cada una cuesta una búsqueda y una radio). */
    private const val SEMILLAS = 4
    private const val POR_SEMILLA = 25

    /** Lo ya armado por playlist, en esta sesión: volver a la pantalla no vuelve a pedir nada. */
    private val listas = HashMap<String, Pair<Long, List<Recomendacion>>>()
    private val candado = Mutex()

    fun enMemoria(playlistId: String): List<Recomendacion>? =
        listas[playlistId]?.takeIf { System.currentTimeMillis() - it.first < 6 * 3_600_000L }?.second

    /** Arma (o devuelve lo ya armado) las sugerencias. Lista vacía si no hubo semillas en YouTube o no hay red. */
    suspend fun pedir(context: Context, playlistId: String, canciones: List<Song>, vuelta: Int = 0): List<Recomendacion> =
        candado.withLock {
            if (vuelta == 0) enMemoria(playlistId)?.let { return@withLock it }
            val escuchas = HashMap<Long, Int>()
            PlayLog.enMemoria.orEmpty().forEach { if (it.escuchadoMs >= 30_000L) escuchas[it.id] = (escuchas[it.id] ?: 0) + 1 }
            val semillas = semillasDePlaylist(canciones, escuchas, vuelta, SEMILLAS)
            val radios = withContext(Dispatchers.IO) {
                semillas.mapNotNull { s ->
                    val base = Recomendaciones.semillaEnYoutube(s)?.ytId ?: return@mapNotNull null
                    YouTubeMusica.radio(context, base, POR_SEMILLA).filter { it.ytId != base }.takeIf { it.isNotEmpty() }
                }
            }
            val resultado = puntuarSugerencias(
                radios = radios,
                canciones = canciones.map { it.title to it.artist },
                bloqueadas = NoMeInteresa.claves(context),
                etiquetasDe = EtiquetasMb::de,
            )
            if (resultado.isNotEmpty()) listas[playlistId] = System.currentTimeMillis() to resultado
            resultado
        }
}

/**
 * Las semillas: alternando las que más pones de la playlist y las últimas que le agregaste (lo de siempre + hacia
 * dónde va). Cada [vuelta] toma las siguientes, para que refrescar traiga otras.
 */
internal fun semillasDePlaylist(canciones: List<Song>, escuchas: Map<Long, Int>, vuelta: Int, cuantas: Int): List<Song> {
    if (canciones.isEmpty()) return emptyList()
    val masPuestas = canciones.filter { (escuchas[it.id] ?: 0) > 0 }.sortedByDescending { escuchas[it.id] ?: 0 }
    val recientes = canciones.asReversed()
    val mezcla = LinkedHashMap<Long, Song>()
    val n = maxOf(masPuestas.size, recientes.size)
    for (i in 0 until n) {
        masPuestas.getOrNull(i)?.let { mezcla.putIfAbsent(it.id, it) }
        recientes.getOrNull(i)?.let { mezcla.putIfAbsent(it.id, it) }
    }
    val todas = mezcla.values.toList()
    if (todas.size <= cuantas) return todas
    val desde = (vuelta * cuantas) % todas.size
    return List(cuantas) { todas[(desde + it) % todas.size] }
}

/**
 * Ordena lo que trajeron las radios. Pesa, en este orden:
 * - salir en la radio de varias semillas (lo que comparten es lo más "de la playlist");
 * - que su artista ya esté en la playlist;
 * - que sus géneros (MusicBrainz) coincidan con los de la playlist; si se saben y no coincide ninguno, baja mucho.
 * Fuera lo que ya está, lo que marcaste "No me interesa" y más de 2 del mismo artista.
 */
internal fun puntuarSugerencias(
    radios: List<List<Recomendacion>>,
    /** Título y artista de cada canción de la playlist. */
    canciones: List<Pair<String, String>>,
    bloqueadas: Set<String>,
    etiquetasDe: (String) -> List<String>,
    maximo: Int = 30,
): List<Recomendacion> {
    val clave = { t: String, a: String -> normalTexto(t) + "|" + normalTexto(artistaPrincipal(a)) }
    val yaEsta = canciones.map { (t, a) -> clave(t, a) }.toSet()
    val artistasPl = canciones.flatMap { artistasDe(it.second) }.map { normalTexto(it) }.toSet()

    // Los géneros de la playlist: cuántos de sus artistas tienen cada uno, a escala de 0 a 1.
    val cuentaEtiquetas = HashMap<String, Int>()
    canciones.map { artistaPrincipal(it.second) }.distinctBy { normalTexto(it) }.forEach { a ->
        etiquetasDe(a).forEach { cuentaEtiquetas[it] = (cuentaEtiquetas[it] ?: 0) + 1 }
    }
    val tope = cuentaEtiquetas.values.maxOrNull() ?: 0
    val etiquetasPl = cuentaEtiquetas.entries.sortedByDescending { it.value }.take(12)
        .associate { it.key to it.value.toDouble() / tope }
    val pesoTotal = etiquetasPl.values.sum()

    val puntos = HashMap<String, Double>()
    val primera = LinkedHashMap<String, Recomendacion>()
    radios.forEach { radio ->
        val vistasAqui = HashSet<String>()
        radio.forEachIndexed { pos, r ->
            if (r.ytId == null) return@forEachIndexed
            val k = clave(r.titulo, r.artista)
            if (k in yaEsta || k in bloqueadas || !vistasAqui.add(k)) return@forEachIndexed
            primera.putIfAbsent(k, r)
            // Cada radio suma: 1 por salir, y hasta 1 más si salió arriba.
            puntos[k] = (puntos[k] ?: 0.0) + 1.0 + (radio.size - pos).toDouble() / radio.size
        }
    }
    val total = puntos.mapValues { (k, base) ->
        val r = primera.getValue(k)
        var p = base * 2.0
        if (artistasDe(r.artista).any { normalTexto(it) in artistasPl }) p += 1.5
        val suyas = etiquetasDe(artistaPrincipal(r.artista))
        if (suyas.isNotEmpty() && pesoTotal > 0.0) {
            val comun = suyas.sumOf { etiquetasPl[it] ?: 0.0 }
            p += if (comun > 0.0) 6.0 * (comun / pesoTotal).coerceAtMost(1.0) else -3.0
        }
        p
    }
    val porArtista = HashMap<String, Int>()
    return total.entries.sortedByDescending { it.value }.mapNotNull { (k, _) ->
        val r = primera.getValue(k)
        val a = normalTexto(artistaPrincipal(r.artista))
        val n = porArtista[a] ?: 0
        if (n >= 2) null else { porArtista[a] = n + 1; r }
    }.take(maximo)
}
