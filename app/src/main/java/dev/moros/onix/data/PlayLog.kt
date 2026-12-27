package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Una escucha: qué canción, cuándo empezó, cuánto se escuchó y si llegó al final.
 * Es la base de las estadísticas y de las recomendaciones que vienen después.
 */
@Serializable
data class Escucha(
    val id: Long,
    val titulo: String,
    @Serializable(with = NombreDeArtista::class) val artista: String,
    val inicio: Long,
    val escuchadoMs: Long,
    val duracionMs: Long,
    val completa: Boolean,
    /** Si fue una canción de internet (sin descargar): su ID de YouTube y su portada. [id] es su ID negativo. */
    val ytId: String? = null,
    val portada: String? = null,
    /** De dónde sonó ([ContextoEscucha.tipoDe]; "cola" = entró sola o por "a continuación"). Desde v3.31. */
    val origen: String? = null,
    /** true = la elegiste tú; false = entró sola. null = no se sabe (antes de v3.31). */
    val manual: Boolean? = null,
    /** Cómo terminó: "final", "salto" (pasaste a otra), "error" o "salida" (se cerró Foster). null = antes de v3.31. */
    val fin: String? = null,
    /** De cuál lista tuya sonó: "pl:<id>" o "mix:<id>". null = de ninguna, o de cuando no se anotaba (ver [UltimasEscuchas]). */
    val lista: String? = null,
) {
    /** La canción de internet que fue (para mostrarla en Inicio, mixes, etc.). */
    fun comoGuardada(): CancionGuardada? = ytId?.let { CancionGuardada(it, titulo, artista, (duracionMs / 1000).toInt(), portada) }
}

/** Registro de escuchas: un archivo de texto dentro de la app, una línea por escucha. */
class PlayLog(context: Context) {
    private val contexto = context.applicationContext
    private val archivo = File(context.filesDir, "escuchas.jsonl")
    private val pendiente = File(context.filesDir, "escucha-a-medias.json")
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun add(escucha: Escucha) = withContext(Dispatchers.IO) {
        archivo.appendText(json.encodeToString(escucha) + "\n")
        enMemoria = enMemoria?.plus(escucha)
        version++
    }

    /**
     * Lo que va de la canción que suena. Android puede cerrar la app en pausa sin avisar, y esa última escucha no llegaba al registro.
     * null = ya se anotó completa (o no llegó a contar).
     */
    suspend fun apartar(escucha: Escucha?) = withContext(Dispatchers.IO) {
        candado.withLock {
            if (escucha == null) pendiente.delete() else pendiente.writeText(json.encodeToString(escucha))
        }
    }

    /** Al arrancar: la que se quedó apartada entra al registro. */
    suspend fun recuperar() {
        val quedo = withContext(Dispatchers.IO) {
            candado.withLock { runCatching { json.decodeFromString<Escucha>(pendiente.readText()) }.getOrNull().also { pendiente.delete() } }
        } ?: return
        if (all().none { it.inicio == quedo.inicio && it.id == quedo.id }) add(quedo)
    }

    /**
     * Todo el registro. El servicio vive en el mismo proceso y [add] lo va sumando en memoria, así que el archivo
     * solo se lee la primera vez (antes se volvía a leer y parsear completo en cada cambio de pestaña o canción).
     */
    suspend fun all(): List<Escucha> = enMemoria ?: releer()

    /** Lee el archivo completo (la primera vez, o si se quiere asegurar). */
    suspend fun releer(): List<Escucha> = withContext(Dispatchers.IO) {
        ArtistasPerdidos.cargar(contexto)
        if (!archivo.exists()) return@withContext emptyList<Escucha>().also { enMemoria = it }
        archivo.readLines().mapNotNull { linea ->
            runCatching { json.decodeFromString<Escucha>(linea) }.getOrNull()?.completa()
        }.also { enMemoria = it }
    }

    /** Lo que se acaba de averiguar entra a lo que ya estaba leído. */
    fun completarArtistas() {
        val l = enMemoria ?: return
        if (l.any { it.artista.isBlank() && it.completa().artista.isNotBlank() }) enMemoria = l.map { it.completa() }
    }

    private fun Escucha.completa() = if (artista.isNotBlank() || ytId == null) this else copy(artista = ArtistasPerdidos.completar(ytId, artista))

    companion object {
        /** La última lectura, para pintar al instante al cambiar de pestaña (luego se relee). */
        @Volatile
        var enMemoria: List<Escucha>? = null
            private set

        /** Sube con cada escucha que se anota: para lo que se está viendo y tiene que ponerse al día solo (el historial). */
        var version by mutableIntStateOf(0)
            private set

        private val candado = kotlinx.coroutines.sync.Mutex()

        @Volatile private var conteoDe: List<Escucha>? = null
        @Volatile private var conteo: Map<Long, Int> = emptyMap()

        /**
         * Cuántas veces sonó cada canción (30 s o más), de lo que hay en memoria. Se recalcula solo cuando el registro
         * cambia: [add] pone una lista nueva, así que basta comparar por identidad.
         */
        fun vecesPorCancion(): Map<Long, Int> {
            val l = enMemoria ?: return emptyMap()
            if (l !== conteoDe) {
                val m = HashMap<Long, Int>()
                l.forEach { if (it.escuchadoMs >= 30_000L) m[it.id] = (m[it.id] ?: 0) + 1 }
                conteo = m
                conteoDe = l
            }
            return conteo
        }
    }
}
