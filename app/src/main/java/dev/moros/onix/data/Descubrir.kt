package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.UUID

// ───────── Tus horas ─────────

/** Partes del día, para "lo que sueles escuchar a esta hora". */
enum class Franja(val nombre: String, val horas: IntRange) {
    MADRUGADA("de madrugada", 0..5),
    MANANA("en la mañana", 6..11),
    TARDE("en la tarde", 12..18),
    NOCHE("de noche", 19..23),
}

fun franjaDe(millis: Long): Franja {
    val h = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.HOUR_OF_DAY)
    return Franja.entries.first { h in it.horas }
}

/** Lo que más escuchas en esta parte del día (necesita al menos 3 canciones distintas). */
fun deTuHora(registro: List<Escucha>, porId: Map<Long, Song>, franja: Franja): List<Song> =
    registro.filter { (it.completa || it.escuchadoMs >= 30_000) && franjaDe(it.inicio) == franja }
        .groupingBy { it.id }.eachCount()
        .entries.sortedByDescending { it.value }
        .mapNotNull { porId[it.key] }
        .take(20)
        .takeIf { it.size >= 3 }
        .orEmpty()

// ───────── Olvidadas ─────────

private const val DIA = 24 * 60 * 60 * 1000L

/**
 * Canciones que tienes y no suenan desde hace mucho: las que no escuchas hace 45 días o más,
 * y las que llevan 30 días o más en tu celular sin sonar en Foster. Las más abandonadas primero.
 */
fun olvidadas(registro: List<Escucha>, biblioteca: List<Song>, ahora: Long = System.currentTimeMillis()): List<Song> {
    val ultima = registro.groupBy { it.id }.mapValues { (_, l) -> l.maxOf { it.inicio } }
    return biblioteca.mapNotNull { s ->
        val escuchada = ultima[s.id]
        if (escuchada != null) {
            if (ahora - escuchada > 45 * DIA) s to escuchada else null
        } else {
            val agregada = s.dateAdded * 1000
            if (agregada > 0 && ahora - agregada > 30 * DIA) s to agregada else null
        }
    }.sortedBy { it.second }.map { it.first }.take(20)
}

// ───────── Hace un año ─────────

/** Lo que escuchabas hace un año, ±3 días. Vacío hasta que el registro tenga un año. */
fun haceUnAnio(registro: List<Escucha>, porId: Map<Long, Song>, ahora: Long = System.currentTimeMillis()): List<Song> {
    val centro = ahora - 365 * DIA
    return registro.filter { kotlin.math.abs(it.inicio - centro) <= 3 * DIA }
        .groupingBy { it.id }.eachCount().entries.sortedByDescending { it.value }
        .mapNotNull { porId[it.key] }.take(20)
}

/** Tus artistas más escuchados (o, si casi no hay registro, los que más tienes). */
fun artistasSemilla(registro: List<Escucha>, biblioteca: List<Song>): List<String> = topArtistas(registro, biblioteca, 3)

/** Tus [cuantos] artistas más escuchados (completando con los que más tienes). */
fun topArtistas(registro: List<Escucha>, biblioteca: List<Song>, cuantos: Int): List<String> {
    val porEscuchas = registro.filter { it.artista.isNotBlank() }.groupingBy { artistaPrincipal(it.artista) }
        .eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val porBiblioteca = biblioteca.filter { it.artist.isNotBlank() }.groupingBy { artistaPrincipal(it.artist) }
        .eachCount().entries.sortedByDescending { it.value }.map { it.key }
    return (porEscuchas + porBiblioteca).distinctBy { it.lowercase() }.take(cuantos)
}

// ───────── Cápsulas del tiempo ─────────

/** Una canción con una nota, guardada para que aparezca en una fecha futura. */
@Serializable
data class Capsula(
    val id: String = UUID.randomUUID().toString(),
    val cancionId: Long,
    val titulo: String,
    @Serializable(with = NombreDeArtista::class) val artista: String,
    val nota: String,
    val creada: Long = System.currentTimeMillis(),
    val abre: Long,
)

@Serializable
private data class ArchivoCapsulas(val capsulas: List<Capsula> = emptyList())

class CapsulaStore private constructor(context: Context) {
    private val archivo = File(context.filesDir, "capsulas.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _capsulas = MutableStateFlow(
        runCatching { json.decodeFromString<ArchivoCapsulas>(archivo.readText()).capsulas }.getOrDefault(emptyList()),
    )
    val capsulas: StateFlow<List<Capsula>> = _capsulas

    private fun guardar() {
        val copia = _capsulas.value
        scope.launch { runCatching { archivo.writeText(json.encodeToString(ArchivoCapsulas(copia))) } }
    }

    fun crear(c: Capsula) {
        _capsulas.update { it + c }
        guardar()
    }

    fun borrar(id: String) {
        _capsulas.update { l -> l.filterNot { it.id == id } }
        guardar()
    }

    companion object {
        @Volatile private var instancia: CapsulaStore? = null
        fun get(context: Context): CapsulaStore = instancia ?: synchronized(this) {
            instancia ?: CapsulaStore(context.applicationContext).also { instancia = it }
        }
    }
}
