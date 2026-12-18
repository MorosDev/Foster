package dev.moros.onix.ui

import dev.moros.onix.data.FilaDescubrir
import dev.moros.onix.data.Gusto
import dev.moros.onix.data.Nucleos
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.normalTexto

/** Índices reales en la cola. Primero se reparte entre artistas y portadas distintas. */
internal fun indicesBaraja(cs: List<Recomendacion>): List<Int> {
    val artistas = mutableSetOf<String>()
    val tapas = mutableSetOf<String>()
    val indices = mutableListOf<Int>()
    for (i in cs.indices) {
        val c = cs[i]
        val a = normalTexto(artistaPrincipal(c.artista))
        if (a in artistas || (c.portada == null && c.ytId != null) || !tapas.add(c.portada ?: c.clave)) continue
        artistas += a
        indices += i
        if (indices.size == 5) break
    }
    for (i in cs.indices) {
        if (indices.size == 5) break
        if (i !in indices && tapas.add(cs[i].portada ?: cs[i].clave)) indices += i
    }
    return indices
}

internal fun <T> desdePortada(lista: List<T>, inicio: Int): List<T> =
    if (inicio !in lista.indices || inicio == 0) lista else lista.drop(inicio) + lista.take(inicio)

/** Usa los núcleos locales y las radios que ya tiene Explorar. Nunca hace búsquedas por estilo. */
internal fun momentosPropios(nucleos: List<Nucleos.Nucleo>, filas: List<FilaDescubrir>): List<MomentoExplorar> {
    val radios = filas.mapNotNull { it.artistaSemilla?.let(::normalTexto) }.toSet()
    return nucleos.filter { grupo -> grupo.artistas.any { normalTexto(it) in radios } }
        .sortedByDescending { it.reciente }.take(3).map { grupo ->
            val estilo = grupo.nombre.substringBefore(" · ")
            MomentoExplorar("propio:" + grupo.nombre, estilo, estilo, grupo.artistas.take(3).joinToString(" · "), "", grupo.artistas)
        }
}

internal fun candidatasPropias(artistas: List<String>, filas: List<FilaDescubrir>): List<Recomendacion> {
    val nombres = artistas.map(::normalTexto).toSet()
    return filas.filter { it.artistaSemilla?.let(::normalTexto) in nombres }.flatMap { it.canciones }
        .distinctBy { it.clave }
}

/** Durante el arranque, aún sin historial, el ánimo seleccionado basta para ofrecer música. */
internal fun limiteSinAfinidad(cuantas: Int, afinidad: Int, factor: Double, arranque: Boolean): Int {
    if (arranque && afinidad == 0) return cuantas
    return (minOf(cuantas / 4, afinidad / 2) * factor).toInt().coerceIn(0, cuantas / 3)
}

internal fun candidatasMatches(cs: List<Recomendacion>, perfil: Gusto.Perfil): List<Recomendacion> =
    cs.filter { it.ytId != null && !esRelleno(it) && !perfil.noTeGusta(it.titulo, it.artista) &&
        perfil.de(it.titulo, it.artista)?.favorita != true }
        .distinctBy { Gusto.clave(it.titulo, it.artista) }
        .sortedByDescending { Gusto.puntuar(perfil, it.titulo, it.artista, Gusto.Seccion.EXPLORAR) }

/** Las exclusiones son de un momento concreto. Una lista nueva nunca queda vacía por decisiones anteriores. */
internal fun cancionesDelMomento(base: List<Recomendacion>, ocultas: Set<String>): List<Recomendacion> =
    if (ocultas.isEmpty()) base else base.filterNot { Gusto.clave(it.titulo, it.artista) in ocultas }.ifEmpty { base }
