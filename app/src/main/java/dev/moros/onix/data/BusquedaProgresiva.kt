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
        val titulos = (canciones + videos).mapTo(mutableSetOf()) { normalTexto(it.titulo) }
        emit(crudo.copy(
            canciones = canciones,
            videos = videos,
            otros = crudo.otros.filter { ids.add(it.clave) && normalTexto(it.titulo) !in titulos },
            artistas = crudo.artistas.distinctBy { it.canal },
            albumes = crudo.albumes.distinctBy { it.album ?: it.id },
            listas = crudo.listas.distinctBy { it.id },
        ))
    }
}
