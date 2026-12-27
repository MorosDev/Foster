package dev.moros.onix.data

/**
 * Cuándo sonó por última vez cada canción, por separado para cada lista. Una canción puede estar en varias playlists, o ponerse suelta:
 * que sea de una lista no quiere decir que se oyó desde ahí, y con la última escucha de donde fuera esa playlist salía como si la
 * hubieras dejado a medias.
 */
class UltimasEscuchas(escuchas: List<Escucha>) {
    private val deDonde = HashMap<Long, Long>()
    private val porLista = HashMap<String, HashMap<Long, Long>>()

    /** Las de antes solo dicen "playlist", sin cuál: cuentan para todas en las que esté la canción. */
    private val sinDecirCual = HashMap<Long, Long>()

    init {
        escuchas.forEach { e ->
            deDonde.alMenos(e)
            when {
                e.lista != null -> porLista.getOrPut(e.lista) { HashMap() }.alMenos(e)
                e.origen == "playlist" -> sinDecirCual.alMenos(e)
            }
        }
    }

    private fun HashMap<Long, Long>.alMenos(e: Escucha) { if (e.inicio > (this[e.id] ?: 0L)) this[e.id] = e.inicio }

    /** La última vez que sonó, viniera de donde viniera (0 = nunca). */
    fun de(id: Long): Long = deDonde[id] ?: 0L

    /** La última vez que sonó desde [lista] (0 = nunca). */
    fun en(lista: String, id: Long): Long = maxOf(porLista[lista]?.get(id) ?: 0L, sinDecirCual[id] ?: 0L)
}

/** Cómo se llama una playlist en [Escucha.lista] y en [OrigenCola]. */
fun claveDePlaylist(id: String) = "pl:$id"
