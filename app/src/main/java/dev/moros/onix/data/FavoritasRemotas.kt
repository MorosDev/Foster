package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Favoritas de internet SIN descargarlas (el corazón no debe bajar nada que no pediste). Se guardan como las
 * canciones de internet de las playlists ([CancionGuardada]) y salen en Favoritos junto a las tuyas; si luego la bajas,
 * el archivo nuevo queda como favorita y esta se borra de aquí (lo hace `Descargador`). Sin internet no suenan.
 */
object FavoritasRemotas {
    private var cargado = false
    val lista = mutableStateOf<List<CancionGuardada>>(emptyList())

    private fun prefs(c: Context) = c.getSharedPreferences("favoritas_remotas", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        val texto = prefs(c).getString("lista", null) ?: return
        lista.value = runCatching {
            val arr = org.json.JSONArray(texto)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                CancionGuardada(
                    ytId = o.getString("yt"),
                    titulo = o.optString("t"),
                    artista = o.optString("a"),
                    duracion = o.optInt("d"),
                    portada = o.optString("p").ifBlank { null },
                )
            }
        }.getOrDefault(emptyList())
        lista.value.forEach { Remotas.registrar(it) }
    }

    private fun guardar(c: Context, nueva: List<CancionGuardada>) {
        lista.value = nueva
        val arr = org.json.JSONArray()
        nueva.forEach { g ->
            arr.put(
                org.json.JSONObject().put("yt", g.ytId).put("t", g.titulo).put("a", g.artista).put("d", g.duracion).put("p", g.portada ?: ""),
            )
        }
        prefs(c).edit().putString("lista", arr.toString()).apply()
    }

    fun tiene(ytId: String): Boolean = lista.value.any { it.ytId == ytId }

    /** Las más recientes primero. */
    fun poner(c: Context, g: CancionGuardada) {
        cargar(c)
        if (tiene(g.ytId)) return
        Remotas.registrar(g)
        guardar(c, listOf(g) + lista.value)
    }

    /** Quita la de [ytId]; true si estaba. */
    fun quitar(c: Context, ytId: String): Boolean {
        cargar(c)
        if (!tiene(ytId)) return false
        guardar(c, lista.value.filterNot { it.ytId == ytId })
        return true
    }
}
