package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Lo que Foster ha descargado (ids de MediaStore, la más reciente primero). Biblioteca → Descargadas muestra las últimas [MOSTRAR]. */
object DescargasOnix {
    const val MOSTRAR = 50
    private const val GUARDAR = 300

    var ids by mutableStateOf<List<Long>>(emptyList())
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("descargas_onix", 0)

    fun cargar(c: Context) {
        ids = prefs(c).getString("ids", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }
    }

    private fun guardar(c: Context, nuevos: List<Long>) {
        ids = nuevos
        prefs(c).edit().putString("ids", nuevos.joinToString(",")).apply()
    }

    /** Se llama al terminar de guardar cada canción descargada. */
    fun anotar(c: Context, id: Long) {
        Acciones.anotar(c, Acciones.DESCARGA, id)
        val actuales = if (ids.isEmpty()) prefs(c).getString("ids", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() } else ids
        guardar(c, (listOf(id) + actuales.filter { it != id }).take(GUARDAR))
        prefs(c).edit().putBoolean("sembrado", true).apply()
    }

    /** Una sola vez: lo que ya estaba en las carpetas de Descargas cuenta como descargado (por fecha). */
    fun sembrarSiHaceFalta(c: Context, canciones: List<Song>) {
        if (prefs(c).getBoolean("sembrado", false) || canciones.isEmpty()) return
        guardar(c, canciones.filter { it.carpeta.startsWith("Download") }.sortedByDescending { it.dateAdded }.take(GUARDAR).map { it.id })
        prefs(c).edit().putBoolean("sembrado", true).apply()
    }

    /** Las descargadas que existen en tu biblioteca, la más reciente primero, hasta [MOSTRAR]. */
    fun de(canciones: List<Song>): List<Song> {
        val porId = canciones.associateBy { it.id }
        return ids.mapNotNull { porId[it] }.take(MOSTRAR)
    }
}
