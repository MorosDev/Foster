package dev.moros.onix.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.moros.onix.theme.ajustes
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SavedQueue(
    val ids: List<String>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val shuffleOrder: List<Int> = emptyList(),
    val remotas: Map<String, CancionGuardada> = emptyMap(),
    val radios: Map<String, Radios.Estacion> = emptyMap(),
) {
    fun ordenDisponible(indices: Map<Int, Int>): List<Int> {
        if (!shuffle) return emptyList()
        val orden = shuffleOrder.mapNotNull { indices[it] }
        return orden.takeIf { it.size == indices.size && it.distinct().size == it.size }.orEmpty()
    }
}

/** Guarda la cola y el punto exacto donde te quedaste, para retomarlo al reabrir. */
class QueueStore(private val context: Context) {
    private val snapshotKey = stringPreferencesKey("cola_v2")
    private val json = Json { ignoreUnknownKeys = true }
    private val colaKey = stringPreferencesKey("cola_ids")
    private val actualKey = longPreferencesKey("cola_actual")
    private val posicionKey = longPreferencesKey("cola_posicion")
    private val aleatorioKey = booleanPreferencesKey("cola_aleatorio")

    suspend fun save(queue: SavedQueue) {
        context.ajustes.edit { prefs ->
            prefs[snapshotKey] = json.encodeToString(queue)
        }
    }

    suspend fun load(): SavedQueue? {
        val prefs = context.ajustes.data.first()
        prefs[snapshotKey]?.let { encoded ->
            // Si algún día cambia el formato y no se puede leer, se arranca sin cola en vez de cerrarse.
            return runCatching { json.decodeFromString<SavedQueue>(encoded) }.getOrNull()
        }
        val ids = prefs[colaKey].orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        if (ids.isEmpty()) return null
        return SavedQueue(
            ids = ids.map { it.toString() },
            currentIndex = ids.indexOfFirst { it == prefs[actualKey] },
            positionMs = prefs[posicionKey] ?: 0L,
            shuffle = prefs[aleatorioKey] ?: false,
        )
    }
}
