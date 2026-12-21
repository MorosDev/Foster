package dev.moros.onix.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

internal val ResultadosBusqueda.tieneResultados: Boolean
    get() = canciones.isNotEmpty() || videos.isNotEmpty() || otros.isNotEmpty() || artistas.isNotEmpty() ||
        albumes.isNotEmpty() || listas.isNotEmpty()

/** Cada consulta aporta una sección. Un solo colector reúne las respuestas en el orden en que llegan. */
internal fun reunirSecciones(vararg consultas: suspend () -> ResultadosBusqueda): Flow<ResultadosBusqueda> = flow {
    var crudo = ResultadosBusqueda()
    channelFlow {
        for (consulta in consultas) launch(Dispatchers.IO) {
            val parte = try {
                consulta()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ResultadosBusqueda(fallo = true)
            }
            send(parte)
        }
    }.collect { parte ->
        crudo = ResultadosBusqueda(
            canciones = crudo.canciones + parte.canciones,
            videos = crudo.videos + parte.videos,
            otros = crudo.otros + parte.otros,
            artistas = crudo.artistas + parte.artistas,
            albumes = crudo.albumes + parte.albumes,
            listas = crudo.listas + parte.listas,
            fallo = crudo.fallo || parte.fallo,
        )
        val canciones = crudo.canciones.distinctBy { it.clave }
        val ids = canciones.mapTo(mutableSetOf()) { it.clave }
        val videos = crudo.videos.filter { ids.add(it.clave) }
        // Dos intérpretes pueden compartir título. Conserva también los calificadores entre paréntesis.
        val versiones = mutableSetOf<Pair<String, String>>()
        fun nueva(pista: Recomendacion): Boolean {
            if (pista.artista.isBlank()) return true
            return versiones.add(pista.titulo.trim().lowercase() to pista.artista.trim().lowercase())
        }
        (canciones + videos).forEach { nueva(it) }
        emit(crudo.copy(
            canciones = canciones,
            videos = videos,
            otros = crudo.otros.filter { ids.add(it.clave) && nueva(it) },
            artistas = crudo.artistas.distinctBy { it.canal },
            albumes = crudo.albumes.distinctBy { it.album ?: it.id },
            listas = crudo.listas.distinctBy { it.id },
        ))
    }
}

internal enum class GrupoBusqueda(val titulo: String) {
    CANCIONES("Canciones"), ARTISTAS("Artistas"), ALBUMES("Álbumes"),
    VIDEOS("Videos"), LISTAS("Playlists"), OTROS("Más resultados")
}

internal fun ResultadosBusqueda.cantidad(grupo: GrupoBusqueda): Int = when (grupo) {
    GrupoBusqueda.CANCIONES -> canciones.size
    GrupoBusqueda.ARTISTAS -> artistas.size
    GrupoBusqueda.ALBUMES -> albumes.size
    GrupoBusqueda.VIDEOS -> videos.size
    GrupoBusqueda.LISTAS -> listas.size
    GrupoBusqueda.OTROS -> otros.size
}

internal data class DestacadoBusqueda(val grupo: GrupoBusqueda, val indice: Int)

// Exige una coincidencia clara. Ante empates se conserva el orden de las secciones elegidas.
internal fun ResultadosBusqueda.destacado(texto: String, grupos: List<GrupoBusqueda>): DestacadoBusqueda? {
    val q = texto.trim()
    if (q.isEmpty()) return null
    var mejor: DestacadoBusqueda? = null
    var maximo = 0
    for (grupo in grupos) {
        fun evaluar(i: Int, titulo: String, autor: String = "") {
            val valor = when {
                titulo.equals(q, true) -> 3
                autor.isNotBlank() && (q.equals("$titulo $autor", true) || q.equals("$autor $titulo", true)) -> 4
                titulo.startsWith("$q ", true) -> 1
                else -> 0
            }
            if (valor > maximo) {
                maximo = valor
                mejor = DestacadoBusqueda(grupo, i)
            }
        }
        when (grupo) {
            GrupoBusqueda.ARTISTAS -> artistas.forEachIndexed { i, a -> evaluar(i, a.nombre) }
            GrupoBusqueda.ALBUMES -> albumes.forEachIndexed { i, a -> evaluar(i, a.titulo, a.autor) }
            GrupoBusqueda.LISTAS -> listas.forEachIndexed { i, l -> evaluar(i, l.titulo, l.autor) }
            GrupoBusqueda.CANCIONES -> canciones.forEachIndexed { i, c -> evaluar(i, c.titulo, c.artista) }
            GrupoBusqueda.VIDEOS -> videos.forEachIndexed { i, c -> evaluar(i, c.titulo, c.artista) }
            GrupoBusqueda.OTROS -> otros.forEachIndexed { i, c -> evaluar(i, c.titulo, c.artista) }
        }
    }
    return mejor
}

private val versionesBusqueda = listOf(
    Regex("""\b(remix|remezcla)\b""", RegexOption.IGNORE_CASE) to "Remix",
    Regex("""\b(en vivo|live at|live from|en directo)\b|(?:\(live\)|\[live\])""", RegexOption.IGNORE_CASE) to "En vivo",
    Regex("""\bcover\b""", RegexOption.IGNORE_CASE) to "Cover",
)
internal fun versionBusqueda(titulo: String): String? = versionesBusqueda.firstOrNull { it.first.containsMatchIn(titulo) }?.second

internal fun sugerenciasLocales(texto: String, opciones: Sequence<String>): List<String> {
    val q = texto.trim()
    if (q.length < 2) return emptyList()
    return opciones.map { it.trim() }.filter { it.contains(q, true) && !it.equals(q, true) }
        .distinctBy { it.lowercase() }.take(6).toList()
}

// Caché de la pantalla, sin persistir términos de búsqueda en disco.
internal class MemoriaBusqueda(private val reloj: () -> Long) {
    private val entradas = linkedMapOf<String, Pair<Long, ResultadosBusqueda>>()

    fun leer(texto: String): ResultadosBusqueda? {
        val (inicio, resultados) = entradas[texto.trim().lowercase()] ?: return null
        return resultados.takeIf { reloj() - inicio < 120_000L }
    }

    fun guardar(texto: String, resultados: ResultadosBusqueda) {
        if (resultados.fallo || !resultados.tieneResultados) return
        val clave = texto.trim().lowercase()
        entradas.remove(clave)
        if (entradas.size >= 6) entradas.remove(entradas.keys.first())
        entradas[clave] = reloj() to resultados
    }
}
