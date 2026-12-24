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
    /** Cuántas semillas se usan por vuelta (cada una cuesta una o dos búsquedas y una radio). */
    private const val SEMILLAS = 4

    /** Cuántas canciones se prueban para juntarlas: si una no sale en YouTube, sigue la siguiente. */
    private const val INTENTOS = 8

    /** Tantas seguidas sin hallar y se deja de insistir: las demás son del mismo origen y tampoco van a salir. */
    private const val FALLAS_SEGUIDAS = 3
    private const val POR_SEMILLA = 25

    /** Lo ya armado por playlist, en esta sesión: volver a la pantalla no vuelve a pedir nada. */
    private val listas = HashMap<String, Pair<Long, List<Recomendacion>>>()
    private val candado = Mutex()

    fun enMemoria(playlistId: String): List<Recomendacion>? =
        listas[playlistId]?.takeIf { System.currentTimeMillis() - it.first < 6 * 3_600_000L }?.second

    /** Arma (o devuelve lo ya armado) las sugerencias. Lista vacía si no hubo semillas en YouTube o no hay red. */
    suspend fun pedir(context: Context, playlistId: String, nombre: String, canciones: List<Song>, vuelta: Int = 0): List<Recomendacion> =
        candado.withLock {
            if (vuelta == 0) enMemoria(playlistId)?.let { return@withLock it }
            val escuchas = HashMap<Long, Int>()
            PlayLog.enMemoria.orEmpty().forEach { if (it.escuchadoMs >= 30_000L) escuchas[it.id] = (escuchas[it.id] ?: 0) + 1 }
            val semillas = semillasDePlaylist(canciones, escuchas, vuelta, INTENTOS, SEMILLAS)
            val halladas = ArrayList<Recomendacion>()
            val radios = withContext(Dispatchers.IO) {
                val juntas = ArrayList<List<Recomendacion>>()
                var fallas = 0
                for (s in semillas) {
                    if (juntas.size >= SEMILLAS || fallas >= FALLAS_SEGUIDAS) break
                    val base = hallar(s)
                    val id = base?.ytId
                    val radio = if (id == null) emptyList() else YouTubeMusica.radio(context, id, POR_SEMILLA).filter { it.ytId != id }
                    if (base == null || radio.isEmpty()) { fallas++; continue }
                    fallas = 0
                    halladas += base
                    juntas += radio
                }
                juntas.ifEmpty { porEstilo(estilosDePlaylist(nombre, canciones.map { it.title to it.artist }, EtiquetasMb::de), vuelta) }
            }
            val resultado = puntuarSugerencias(
                radios = radios,
                // Las halladas traen el nombre y el artista de verdad: así no se sugiere la misma canción con otro crédito.
                canciones = canciones.map { it.title to it.artist } + halladas.map { it.titulo to it.artista },
                bloqueadas = NoMeInteresa.claves(context),
                etiquetasDe = EtiquetasMb::de,
            )
            if (resultado.isNotEmpty()) listas[playlistId] = System.currentTimeMillis() to resultado
            resultado
        }

    /** La canción en YouTube: primero la misma exacta; si no, la misma rola en otra versión o de otro canal. */
    private fun hallar(s: Song): Recomendacion? {
        Remotas.recomendacion(s)?.takeIf { it.ytId != null }?.let { return it }
        val consulta = Recomendaciones.consultaDeSemilla(s)
        val canciones = InnerTube.buscar(consulta, InnerTube.SOLO_CANCIONES, 5).orEmpty()
        return Recomendaciones.semillaExacta(s, canciones)
            ?: semillaSuelta(s.title, s.artist, canciones)
            ?: semillaSuelta(s.title, s.artist, InnerTube.buscar(consulta, InnerTube.SOLO_VIDEOS, 8).orEmpty())
    }

    /** Cuando ninguna canción salió: playlists de YouTube Music del estilo de esta. Cada una cuenta como una radio. */
    private fun porEstilo(estilos: List<String>, vuelta: Int): List<List<Recomendacion>> {
        if (estilos.isEmpty()) return emptyList()
        val listas = InnerTube.buscarListas(estilos.joinToString(" "), 8).orEmpty()
        if (listas.isEmpty()) return emptyList()
        return List(minOf(2, listas.size)) { listas[(vuelta * 2 + it) % listas.size] }.mapNotNull { l ->
            // Fuera las mezclas de una hora que se cuelan en estas listas.
            InnerTube.lista(l.id, 50)?.canciones?.filter { it.duracion <= 10 * 60 }?.takeIf { it.isNotEmpty() }
        }
    }
}

/**
 * Las semillas: alternando las que más pones de la playlist y las últimas que le agregaste (lo de siempre + hacia
 * dónde va). Cada [vuelta] empieza [salto] más adelante, para que refrescar traiga otras.
 */
internal fun semillasDePlaylist(canciones: List<Song>, escuchas: Map<Long, Int>, vuelta: Int, cuantas: Int, salto: Int = cuantas): List<Song> {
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
    val desde = (vuelta * salto) % todas.size
    return List(minOf(cuantas, todas.size)) { todas[(desde + it) % todas.size] }
}

/** Lo que dice la versión, no la canción. */
private val DE_LA_VERSION = setOf(
    "slowed", "super", "ultra", "reverb", "sped", "speed", "up", "extended", "tiktok", "version", "remix", "edit", "official", "audio", "video",
)
private val ENTRE_PARENTESIS = Regex("\\(.*?\\)|\\[.*?]")
private val ACENTOS = Regex("\\p{Mn}+")
private val NO_ES_LETRA = Regex("[^\\p{L}\\p{N}]+")

/** Palabra por palabra ([normalTexto] las pega todas): "NO BATIDÃO" → no, batidao. */
private fun palabras(t: String): List<String> =
    java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFKD).replace(ACENTOS, "").lowercase().split(NO_ES_LETRA).filter { it.isNotEmpty() }

private fun tituloSinVersion(t: String): String {
    val todas = palabras(t.replace(ENTRE_PARENTESIS, " ")).ifEmpty { palabras(t) }
    return todas.filter { it !in DE_LA_VERSION }.ifEmpty { todas }.joinToString(" ")
}

/**
 * La misma rola aunque sea otra versión (slowed, extendida) o la haya subido otro canal. Lo bajado de una lista de
 * YouTube suele traer de artista al canal que la subió, y así no cuadra con nadie. Sin el artista, un título de una
 * sola palabra no basta: hay muchas canciones que se llaman igual.
 */
internal fun semillaSuelta(titulo: String, artista: String, resultados: List<Recomendacion>): Recomendacion? {
    val t = tituloSinVersion(titulo)
    if (t.isBlank()) return null
    val a = normalTexto(artistaPrincipal(artista))
    val iguales = resultados.filter { it.ytId != null && tituloSinVersion(it.titulo) == t }
    return iguales.firstOrNull { a.isNotBlank() && a in normalTexto(it.artista) }
        ?: iguales.firstOrNull().takeIf { ' ' in t }
}

private val ESTILOS: List<String> = GENEROS_BIENVENIDA + listOf("Jumpstyle", "Hardstyle", "Drum and bass", "Dubstep", "Dembow", "Mariachi", "Bolero", "Flamenco")

/**
 * De qué va la playlist, en palabras para buscar: los estilos que salen en su nombre o en al menos una de cada cinco
 * canciones (título o artista). Si no se nombra ninguno, los géneros más repetidos de sus artistas.
 */
internal fun estilosDePlaylist(nombre: String, canciones: List<Pair<String, String>>, etiquetasDe: (String) -> List<String>): List<String> {
    val n = palabras(nombre).joinToString(" ", " ", " ")
    val textos = canciones.map { (t, a) -> palabras("$t $a").joinToString(" ", " ", " ") }
    val nombrados = ESTILOS.mapNotNull { e ->
        val k = palabras(e).joinToString(" ")
        val veces = textos.count { " $k " in it }
        // En el nombre cuenta aunque vaya pegado ("PHONKFUNK") si la palabra es larga; una corta engaña: "rap" sale en "trap".
        val enNombre = " $k " in n || (k.length >= 5 && ' ' !in k && k in n)
        val peso = (if (enNombre) canciones.size else 0) + veces
        (e to peso).takeIf { enNombre || (veces > 0 && veces * 5 >= canciones.size) }
    }.sortedByDescending { it.second }.map { it.first }
    if (nombrados.isNotEmpty()) return nombrados.take(2)
    return canciones.map { artistaPrincipal(it.second) }.distinctBy { normalTexto(it) }.flatMap(etiquetasDe)
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(2).map { it.key }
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
