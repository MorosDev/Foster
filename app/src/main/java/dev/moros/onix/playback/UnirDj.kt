package dev.moros.onix.playback

import dev.moros.onix.data.EtiquetasMb
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal

/** Cómo pasa una canción a la siguiente: lo que se lee en la unión y si de verdad se van a mezclar. Sin [texto] = no se sabe. */
internal data class Union(val texto: String, val juntas: Boolean) {
    val porConocer get() = texto.isEmpty()
}

/**
 * Las canciones en el orden en que sonarían. De [corte] en adelante van las que Foster todavía no ha oído: no se sabe con
 * quién se llevan, así que se quedan hasta el final.
 */
internal class ListaUnida<T>(val canciones: List<T>, val corte: Int, val alCompas: Int, val conocidas: Int) {
    val cambios get() = (corte - 1).coerceAtLeast(0)
}

internal object UnirDj {
    fun cancion(s: Song): CancionDj {
        val estilos = EtiquetasMb.de(s.artist)
        return CancionDj(artistaPrincipal(s.artist).lowercase(), FichasDj.de(s.uri.toString()),
            estilos.toSet() + listOfNotNull(EstiloDj.de(estilos)?.nombre))
    }

    private fun conocida(c: CancionDj) = c.ficha?.let { it.entra != null || it.sale != null } == true

    /**
     * [sonando] = la que ya suena: va primero aunque no se conozca. [anterior] = el orden que no convenció (se evitan sus
     * parejas). Tarda hasta segundo y medio: fuera del hilo de la pantalla.
     */
    fun <T> unir(lista: List<T>, sonando: Int?, anterior: List<T>? = null, semilla: Int = 0, plazoMs: Long = 1_200, dj: (T) -> CancionDj): ListaUnida<T> {
        val datos = lista.map(dj)
        val (si, no) = lista.indices.partition { it == sonando || conocida(datos[it]) }
        fun acomoda(cuales: List<Int>, primera: Int?, plazo: Long): List<Int> {
            val lugar = cuales.withIndex().associate { (k, i) -> lista[i] to k }
            val previo = anterior?.mapNotNull { lugar[it] }
            return OrdenDj.ordenar(cuales.map { datos[it] }, primera?.let(cuales::indexOf), semilla, previo, plazo).map { cuales[it] }
        }
        return leer((acomoda(si, sonando, plazoMs) + acomoda(no, null, 200)).map { lista[it] }, dj)
    }

    /** Un orden que ya existe, visto con lo que se sabe hoy de cada canción. */
    fun <T> leer(orden: List<T>, dj: (T) -> CancionDj): ListaUnida<T> {
        val datos = orden.map(dj)
        val corte = maxOf(datos.indexOfLast(::conocida) + 1, minOf(1, orden.size))
        return ListaUnida(orden, corte, (1 until corte).count { OrdenDj.alCompas(datos[it - 1], datos[it]) }, datos.count(::conocida))
    }

    /** [estimar] = si de la que sale solo se conoce el principio, se supone que acaba igual (lo mismo con lo que se escogió). */
    fun union(a: CancionDj, b: CancionDj, estimar: Boolean): Union = union(if (estimar) BuscadorDj.conInicio(a) else a, b)

    fun union(a: CancionDj, b: CancionDj): Union {
        if (a.ficha?.sale == null || b.ficha?.entra == null) return Union("", false)
        if (!OrdenDj.alCompas(a, b)) return Union("Fundido suave", false)
        val afines = ArmoniaAutomix(a.ficha.sale.tono, b.ficha.entra.tono).afinidad.afin
        val sube = (b.ficha.entra.fuerzaDb ?: 0.0) - (a.ficha.sale.fuerzaDb ?: b.ficha.entra.fuerzaDb ?: 0.0)
        return Union("Mismo ritmo" + when {
            afines -> " · mismo tono"
            sube > 2 -> " · sube la energía"
            sube < -2 -> " · baja la energía"
            else -> ""
        }, true)
    }
}
