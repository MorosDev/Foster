package dev.moros.onix.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.math.exp

/**
 * Núcleos de afinidad (OIMA §5): tus grupos de gustos, armados con las etiquetas de MusicBrainz de TUS artistas
 * ([EtiquetasMb]) y lo que dice [Gusto]. Un núcleo = una o varias etiquetas que comparten los mismos artistas
 * ("regional mexicano · banda" con 6 artistas). Un artista puede estar en varios; escuchar mucho de uno no baja a los
 * demás (cada núcleo suma solo lo suyo). Se recalcula entero cada vez (son pocos artistas): no hay que migrar nada.
 */
object Nucleos {
    data class Nucleo(
        val nombre: String,
        val etiquetas: List<String>,
        /** Nombres de los artistas, del que más te gusta al que menos. */
        val artistas: List<String>,
        val permanente: Double,
        val reciente: Double,
        val confianza: Double,
    ) {
        val puntos: Double get() = permanente + reciente * 0.5
        /** Despierto = lo escuchas estas semanas; dormido = te gustó y no lo has vuelto a escuchar (no se borra). */
        val despierto: Boolean get() = reciente > permanente * 0.08
    }

    @Volatile var enMemoria: List<Nucleo> = emptyList()
        private set

    /** Cambia cada vez que se recalculan (para que Explorar vuelva a armar lo que depende de ellos). */
    var version by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    private const val MAX_ARTISTAS = 80
    private const val MAX_NUCLEOS = 10

    fun calcular(perfil: Gusto.Perfil, etiquetas: Map<String, EtiquetasMb.Entrada>): List<Nucleo> {
        // Tus artistas que suman, con sus etiquetas (la 1.ª pesa más que la 8.ª).
        val arts = perfil.porArtista.entries.filter { it.value.puntos > 0 }
            .sortedByDescending { it.value.puntos }.take(MAX_ARTISTAS)
            .mapNotNull { (k, a) -> etiquetas[k]?.etiquetas?.filter { !EtiquetasMb.basura(it) }?.takeIf { it.isNotEmpty() }?.let { Triple(k, a, it) } }
        if (arts.size < 2) return emptyList<Nucleo>().also { enMemoria = it }

        // Etiqueta → artistas que la tienen (con su peso por lugar).
        val porEtiqueta = HashMap<String, MutableMap<String, Double>>()
        for ((k, a, et) in arts) et.forEachIndexed { i, t ->
            porEtiqueta.getOrPut(t) { HashMap() }[k] = a.puntos * (1.0 - i * 0.08)
        }
        // Una etiqueta que tienen casi todos tus artistas (más de 60 %) no separa nada: no arma núcleo.
        val demasiado = if (arts.size >= 5) (arts.size * 0.6) else Double.MAX_VALUE
        val ordenadas = porEtiqueta.entries.filter { it.value.size >= 2 && it.value.size <= demasiado }
            .sortedByDescending { it.value.values.sum() }

        // Agrupar: una etiqueta se une al núcleo con el que comparte la mayoría de sus artistas (Jaccard ≥ 0.5);
        // si no, empieza uno nuevo.
        class Grupo(val etiquetas: MutableList<String>, val artistas: MutableSet<String>)
        val grupos = mutableListOf<Grupo>()
        for ((t, quienes) in ordenadas) {
            val s = quienes.keys
            val mejor = grupos.maxByOrNull { jaccard(it.artistas, s) }
            if (mejor != null && jaccard(mejor.artistas, s) >= 0.5) {
                mejor.etiquetas += t; mejor.artistas += s
            } else grupos += Grupo(mutableListOf(t), s.toMutableSet())
        }

        val resultado = grupos.map { g ->
            val miembros = g.artistas.mapNotNull { perfil.porArtista[it] }.sortedByDescending { it.puntos }
            val sesiones = miembros.size
            Nucleo(
                nombre = g.etiquetas.take(2).joinToString(" · ") { it.replaceFirstChar(Char::titlecase) },
                etiquetas = g.etiquetas.toList(),
                artistas = miembros.map { it.nombre },
                permanente = miembros.sumOf { it.permanente },
                reciente = miembros.sumOf { it.reciente + it.curiosidad },
                // Más artistas distintos y más confianza en cada uno = más creíble (no 20 escuchas de uno solo).
                confianza = 1 - exp(-(sesiones + miembros.sumOf { it.confianza }) / 4.0),
            )
        }
            // Un núcleo casi igual a otro más grande (los mismos artistas) no aporta: fuera.
            .sortedByDescending { it.puntos }
            .fold(mutableListOf<Nucleo>()) { acc, n ->
                if (acc.none { jaccard(it.artistas.toSet(), n.artistas.toSet()) >= 0.8 }) acc += n
                acc
            }
            .take(MAX_NUCLEOS)
        enMemoria = resultado
        version++
        return resultado
    }

    /**
     * Qué tanto encaja un artista (por sus etiquetas) con tus núcleos: 0 = nada que ver, 1 = de lleno en el principal.
     * [conAciertos]: las etiquetas en común pesan según qué tanto le ha atinado Foster al recomendarte de ellas
     * ([Aciertos.ajusteEtiquetas]: lo que brincas baja un tiempo, lo que aceptas sube). Sin eso, el encaje "puro".
     */
    fun encaje(etiquetasArtista: List<String>, conAciertos: Boolean = true): Double {
        val ns = enMemoria
        if (ns.isEmpty() || etiquetasArtista.isEmpty()) return 0.0
        val tope = ns.maxOf { it.puntos }.takeIf { it > 0 } ?: return 0.0
        return ns.maxOf { n ->
            val comunes = etiquetasArtista.filter { it in n.etiquetas }
            if (comunes.isEmpty()) 0.0 else {
                val ajuste = if (conAciertos) Aciertos.ajusteEtiquetas(comunes) else 1.0
                ((comunes.size.toDouble() / minOf(3, etiquetasArtista.size)).coerceAtMost(1.0) * (n.puntos / tope) * n.confianza * ajuste).coerceAtMost(1.0)
            }
        }
    }

    /**
     * Qué tanto encaja un artista con tus núcleos, o null si no se sabe (MusicBrainz aún no lo revisa o no tiene
     * etiquetas): lo desconocido se queda desconocido, no se castiga.
     */
    fun encajeDe(artista: String, conAciertos: Boolean = true): Double? {
        if (enMemoria.isEmpty()) return null
        val et = EtiquetasMb.de(artista).filter { !EtiquetasMb.basura(it) }
        return if (et.isEmpty()) null else encaje(et, conAciertos)
    }

    /** Texto para Ajustes avanzados. */
    fun diagnostico(): String {
        val ns = enMemoria
        val conEtiquetas = EtiquetasMb.enMemoria.count { it.value.etiquetas.isNotEmpty() }
        val cabeza = "$conEtiquetas artistas con etiquetas de ${EtiquetasMb.enMemoria.size} revisados" +
            (EtiquetasMb.ultimaVuelta?.let { "\nÚltima vuelta: $it" } ?: "")
        if (ns.isEmpty()) return "$cabeza\nAún sin núcleos (hacen falta 2 artistas con etiquetas en común)."
        return cabeza + "\n" + ns.joinToString("\n") { n ->
            "• ${n.nombre}${if (n.despierto) "" else " (dormido)"} · ${n.artistas.size} artistas · confianza ${(n.confianza * 100).toInt()} %\n   " +
                n.artistas.take(4).joinToString(", ")
        }
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() && b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / a.union(b).size
    }
}
