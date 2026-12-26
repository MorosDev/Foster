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

    /** Cuándo le diste corazón a cada una (por ytId), para el Diario de Favoritas. Las de antes no tienen fecha. */
    private val cuando = HashMap<String, Long>()

    /** Fecha del corazón por id de canción (el id negativo de [Remotas]). */
    fun fechas(): Map<Long, Long> = lista.value.mapNotNull { g -> cuando[g.ytId]?.let { Remotas.idDe(g.ytId) to it } }.toMap()

    private fun prefs(c: Context) = c.getSharedPreferences("favoritas_remotas", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        val texto = prefs(c).getString("lista", null) ?: return
        lista.value = runCatching {
            val arr = org.json.JSONArray(texto)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                o.optLong("c").takeIf { it > 0 }?.let { cuando[o.getString("yt")] = it }
                CancionGuardada(
                    ytId = o.getString("yt"),
                    titulo = o.optString("t"),
                    artista = o.optString("a").takeUnless(::esCifra).orEmpty(),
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
                org.json.JSONObject().put("yt", g.ytId).put("t", g.titulo).put("a", g.artista).put("d", g.duracion).put("p", g.portada ?: "")
                    .apply { cuando[g.ytId]?.let { put("c", it) } },
            )
        }
        prefs(c).edit().putString("lista", arr.toString()).apply()
    }

    /** Les pone el artista a las que ya se les encontró. */
    fun completarArtistas(c: Context) {
        val nueva = lista.value.map { it.copy(artista = ArtistasPerdidos.completar(it.ytId, it.artista)) }
        if (nueva == lista.value) return
        nueva.forEach { Remotas.registrar(it) }
        guardar(c, nueva)
    }

    fun tiene(ytId: String): Boolean = lista.value.any { it.ytId == ytId }

    /** Las más recientes primero. */
    fun poner(c: Context, g: CancionGuardada) {
        cargar(c)
        if (tiene(g.ytId)) return
        Remotas.registrar(g)
        cuando[g.ytId] = System.currentTimeMillis()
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
