package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Reconocer tus canciones aunque cambie su ID: Android le da a cada archivo un número (ID) y Foster guarda playlists y
 * favoritas con ese número. Si vuelves a descargar tu música (o la pasas a otro celular), los números cambian y antes se
 * perdían. Ahora Foster guarda una "huella" de cada canción (título, artista, duración) en `filesDir/huellas.json`; si un
 * ID de una playlist o favorita ya no existe, busca la misma canción con su ID nuevo y la cambia.
 */
object Huellas {
    @Serializable
    private data class Huella(val t: String, val a: String, val d: Long)

    private val json = Json { ignoreUnknownKeys = true }
    private fun archivo(context: Context) = File(context.filesDir, "huellas.json")

    private fun clave(titulo: String, artista: String) = normalTexto(titulo) + "|" + normalTexto(artistaPrincipal(artista))

    /**
     * Devuelve ID viejo → ID nuevo de las canciones que se re-encontraron (las que [usadas] menciona y ya no están en
     * [biblioteca]) y actualiza las huellas con la biblioteca de ahora.
     */
    suspend fun reconocer(context: Context, biblioteca: List<Song>, usadas: Set<Long>): Map<Long, Long> = withContext(Dispatchers.IO) {
        val guardadas: MutableMap<Long, Huella> = runCatching {
            json.decodeFromString<Map<String, Huella>>(archivo(context).readText()).mapKeys { it.key.toLong() }
        }.getOrDefault(emptyMap()).toMutableMap()
        val porId = biblioteca.associateBy { it.id }
        val faltan = usadas.filter { it >= 0 && it !in porId }
        val cambios = mutableMapOf<Long, Long>()
        if (faltan.isNotEmpty() && biblioteca.isNotEmpty()) {
            val porClave = biblioteca.groupBy { clave(it.title, it.artist) }
            val tomadas = mutableSetOf<Long>()
            faltan.forEach { viejo ->
                val h = guardadas[viejo] ?: return@forEach
                val candidato = porClave[clave(h.t, h.a)].orEmpty()
                    .filter { kotlin.math.abs(it.durationMs - h.d) <= 3_000 && it.id !in tomadas }
                    // Mejor una que no esté ya en tus playlists/favoritas.
                    .sortedBy { if (it.id in usadas) 1 else 0 }
                    .firstOrNull() ?: return@forEach
                cambios[viejo] = candidato.id
                tomadas += candidato.id
            }
        }
        // Huellas al día (las de canciones que ya no están se quedan, por si regresan con otro ID).
        biblioteca.forEach { if (!it.esRemota) guardadas[it.id] = Huella(it.title, it.artist, it.durationMs) }
        runCatching { archivo(context).writeText(json.encodeToString(guardadas.mapKeys { it.key.toString() })) }
        cambios
    }
}
