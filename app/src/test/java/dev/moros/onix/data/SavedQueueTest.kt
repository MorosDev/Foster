package dev.moros.onix.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedQueueTest {
    @Test fun recuperaLaSegundaAparicionYLosMetadatos() {
        val id = "yt:tema"
        val cola = SavedQueue(
            ids = listOf(id, "85", id),
            currentIndex = 2,
            positionMs = 25000,
            shuffle = true,
            shuffleOrder = listOf(1, 2, 0),
            remotas = mapOf(id to CancionGuardada("tema", "Título", "Artista")),
        )
        assertEquals(cola, Json.decodeFromString<SavedQueue>(Json.encodeToString(cola)))
    }

    @Test fun conservaElOrdenCuandoFaltaUnArchivoLocal() {
        val cola = SavedQueue(listOf("12", "17", "yt:a"), 2, 500, true, listOf(2, 0, 1))
        val indices = mapOf(0 to 0, 2 to 1)
        assertEquals(listOf(1, 0), cola.ordenDisponible(indices))
        assertTrue(cola.copy(shuffleOrder = listOf(0, 0, 1)).ordenDisponible(indices).isEmpty())
    }
}
