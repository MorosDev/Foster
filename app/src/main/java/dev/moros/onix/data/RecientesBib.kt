package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Lo más reciente para las fotos de las tarjetas de la Biblioteca:
 * - Favoritos: la última canción a la que le diste corazón.
 * - Playlists: la última canción agregada a CUALQUIER playlist (también al crear una nueva con canciones).
 * Se guarda en SharedPreferences "recientes_biblioteca". Lo de antes de v3.13 no tiene fecha: empieza a contar desde aquí.
 */
object RecientesBib {
    private const val ARCHIVO = "recientes_biblioteca"
    private var cargado = false

    var ultimaFavorita by mutableStateOf<Long?>(null)
        private set

    /** (id de la playlist, id de la canción). */
    var ultimaEnPlaylist by mutableStateOf<Pair<String, Long>?>(null)
        private set

    fun cargar(context: Context) {
        if (cargado) return
        cargado = true
        val p = context.getSharedPreferences(ARCHIVO, 0)
        if (p.contains("fav")) ultimaFavorita = p.getLong("fav", 0)
        val pl = p.getString("pl", null)
        if (pl != null && p.contains("pl_cancion")) ultimaEnPlaylist = pl to p.getLong("pl_cancion", 0)
    }

    fun favorita(context: Context, id: Long) {
        cargar(context)
        ultimaFavorita = id
        context.getSharedPreferences(ARCHIVO, 0).edit().putLong("fav", id).apply()
    }

    fun agregadaAPlaylist(context: Context, playlist: String, cancion: Long) {
        cargar(context)
        ultimaEnPlaylist = playlist to cancion
        context.getSharedPreferences(ARCHIVO, 0).edit().putString("pl", playlist).putLong("pl_cancion", cancion).apply()
    }
}
