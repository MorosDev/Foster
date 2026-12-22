package dev.moros.onix.data

import kotlinx.serialization.Serializable

/**
 * Cómo se ve una playlist por dentro (lo elige cada quien en su editor). Se guarda como claves de texto, no como los
 * enums, para que un archivo de playlists con una opción que esta versión no conoce no truene: lo desconocido se lee
 * como lo de siempre. Las [clave] van al archivo: no cambiarlas.
 */
@Serializable
data class DentroPlaylist(
    val arriba: String = ArribaPlaylist.PASILLO.clave,
    /** Qué se ve en lo de arriba; null = lo predeterminado de ese estilo. */
    val que: String? = null,
    /** Imágenes propias para lo de arriba (archivos de [PortadasDePlaylist]), hasta [MAX_FOTOS], en orden. */
    val fotos: List<String> = emptyList(),
    /** Segundos entre una foto y otra en "A sangre" con tus fotos. */
    val cada: Int = 8,
    val lista: String = ListaPlaylist.PORTADAS.clave,
    /** null = luz de lo de arriba, o el tono si la playlist ya tenía uno elegido (como antes de que esto existiera). */
    val fondo: String? = null,
    /** Cómo se funde la foto de "A sangre" con lo de abajo; null = [FundeSangre.COLORES]. */
    val funde: String? = null,
) {
    companion object {
        const val MAX_FOTOS = 15
        val CADA = listOf(5, 8, 15)
    }
}

enum class QueSeVe(val clave: String, val nombre: String) {
    SUENA("suena", "Lo que suena"),
    FOTOS("fotos", "Tus fotos"),
    PORTADA("portada", "La portada"),
    QUIETA("quieta", "Quieta"),
    CON_CADA("cancion", "Con cada canción"),
}

enum class ArribaPlaylist(val clave: String, val nombre: String, val opciones: List<QueSeVe>) {
    PASILLO("pasillo", "Pasillo", listOf(QueSeVe.SUENA, QueSeVe.FOTOS)),
    SANGRE("sangre", "A sangre", listOf(QueSeVe.QUIETA, QueSeVe.CON_CADA, QueSeVe.FOTOS)),
    PORTADA("portada", "Portada", listOf(QueSeVe.PORTADA, QueSeVe.SUENA)),
    ABANICO("abanico", "Abanico", listOf(QueSeVe.SUENA, QueSeVe.FOTOS)),
    DISCO("disco", "Disco", listOf(QueSeVe.SUENA, QueSeVe.PORTADA)),
    MINIMA("minima", "Mínima", emptyList());

    /** Lo de cada estilo sin elegir nada: "A sangre" cambia con cada canción (la idea es que se mueva). */
    val porDefecto: QueSeVe? get() = if (this == SANGRE) QueSeVe.CON_CADA else opciones.firstOrNull()

    companion object {
        fun de(clave: String?): ArribaPlaylist = entries.firstOrNull { it.clave == clave } ?: PASILLO
    }
}

enum class ListaPlaylist(val clave: String, val nombre: String) {
    PORTADAS("portadas", "Con portadas"),
    NUMEROS("numeros", "Con números"),
    AMBAS("ambas", "Números y portadas");

    companion object {
        fun de(clave: String?): ListaPlaylist = entries.firstOrNull { it.clave == clave } ?: PORTADAS
    }
}

enum class FondoPlaylist(val clave: String, val nombre: String) {
    LUZ("luz", "Luz de lo de arriba"),
    TONO("tono", "Su tono"),
    LISO("liso", "Liso");

    companion object {
        fun de(clave: String?): FondoPlaylist? = entries.firstOrNull { it.clave == clave }
    }
}

/**
 * La orilla de abajo de "A sangre". En las tres, lo de abajo de la página es del mismo color en que acaba la foto: si
 * no, la foto se ve pegada encima de otro fondo.
 */
enum class FundeSangre(val clave: String, val nombre: String) {
    APAGA("apaga", "Se apaga"),
    COLORES("colores", "Con sus colores"),
    NIEBLA("niebla", "Niebla");

    companion object {
        fun de(clave: String?): FundeSangre = entries.firstOrNull { it.clave == clave } ?: COLORES
    }
}

val DentroPlaylist.fundeE: FundeSangre get() = FundeSangre.de(funde)

val DentroPlaylist.arribaE: ArribaPlaylist get() = ArribaPlaylist.de(arriba)

/** Lo que se ve arriba, siempre una opción válida para el estilo (null en Mínima). Tus fotos sin fotos = lo predeterminado. */
val DentroPlaylist.queE: QueSeVe? get() {
    val a = arribaE
    val elegido = QueSeVe.entries.firstOrNull { it.clave == que }?.takeIf { it in a.opciones }
    return if (elegido == QueSeVe.FOTOS && fotos.isEmpty()) a.porDefecto else elegido ?: a.porDefecto
}

val DentroPlaylist.listaE: ListaPlaylist get() = ListaPlaylist.de(lista)

val DentroPlaylist.cadaSegundos: Int get() = cada.coerceIn(3, 60)

/** Cómo se ve por dentro, con lo de siempre si nunca se eligió. */
val Playlist.dentroE: DentroPlaylist get() = dentro ?: DentroPlaylist()

/** El fondo: el elegido o, sin elegir, el tono si la playlist tiene uno (así se veían antes) y si no la luz. */
val Playlist.fondoE: FondoPlaylist get() = FondoPlaylist.de(dentro?.fondo) ?: if (color != null) FondoPlaylist.TONO else FondoPlaylist.LUZ

/** Todas las imágenes propias de la playlist (portada y fotos de adentro): las que hay que respaldar o borrar con ella. */
val Playlist.imagenesPropias: List<String> get() = listOfNotNull(imagenPropia) + dentro?.fotos.orEmpty()
