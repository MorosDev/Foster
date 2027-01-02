package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar

/**
 * "Estrenos de tus artistas": lo que sacaron este año los artistas que más escuchas, sacado de su página de YouTube
 * Music (InnerTube). Se revisa una vez al día, de fondo, y se guarda en `filesDir/estrenos.json` (también el canal de
 * cada artista, para no buscarlo cada vez). Un estreno se queda 30 días desde que Foster lo vio por primera vez.
 */
object Estrenos {
    @Serializable
    data class Estreno(val artista: String, val lista: ListaYt, val visto: Long)

    @Serializable
    private data class Guardado(
        val cuando: Long = 0,
        val estrenos: List<Estreno> = emptyList(),
        /** Nombre normalizado → canal "UC…" ("" en archivos viejos = no se encontró). */
        val canales: Map<String, String> = emptyMap(),
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val candado = Mutex()
    private const val UN_DIA = 24 * 60 * 60 * 1000L
    private const val TREINTA_DIAS = 30 * UN_DIA
    private fun archivo(context: Context) = File(context.filesDir, "estrenos.json")

    /** Lo que hay (estado de Compose: Explorar se actualiza solo). null = todavía no se lee. */
    var enMemoria by mutableStateOf<List<Estreno>?>(null)
        private set

    private fun leer(context: Context): Guardado =
        runCatching { json.decodeFromString<Guardado>(archivo(context).readText()) }.getOrDefault(Guardado())

    /** Al abrir la app: lo guardado, al instante. */
    suspend fun cargarGuardados(context: Context) = withContext(Dispatchers.IO) {
        if (enMemoria == null) enMemoria = vigentes(leer(context).estrenos)
    }

    /** El canal de un artista que ya se buscó, para no volver a preguntarlo. Lee disco. */
    internal fun canalDe(context: Context, artista: String): String? = leer(context).canales[normalTexto(artista)]?.ifEmpty { null }

    private fun vigentes(l: List<Estreno>) = l.filter { !esCifra(it.artista) && System.currentTimeMillis() - it.visto < TREINTA_DIAS }.sortedByDescending { it.visto }

    /** Revisa (una vez al día) lo nuevo de [artistas]. Todo de fondo: no compite con lo que estés haciendo. */
    suspend fun pedir(context: Context, artistas: List<String>) = candado.withLock {
        // Es un extra: si algo falla, no pasa nada (nunca tumba la app).
        runCatching { pedirYa(context, artistas) }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            android.util.Log.e("Foster", "Estrenos: falló", it)
        }
    }

    private suspend fun pedirYa(context: Context, artistas: List<String>) {
        withContext(Dispatchers.IO) {
            val g = leer(context)
            if (enMemoria == null) enMemoria = vigentes(g.estrenos)
            if (System.currentTimeMillis() - g.cuando < UN_DIA || artistas.isEmpty() || !hayInternet(context)) return@withContext
            val anio = Calendar.getInstance().get(Calendar.YEAR).toString()
            val canales = g.canales.toMutableMap()
            val anteriores = g.estrenos.associateBy { it.lista.album ?: it.lista.id }
            val nuevos = mutableListOf<Estreno>()
            for (nombre in artistas.take(6)) {
                val clave = normalTexto(nombre)
                // "" = no salió la vez pasada: pudo ser la red, así que se vuelve a buscar (son 6 artistas, una vez al día).
                val canal = canales[clave]?.ifEmpty { null }
                    ?: YtDlp.deFondo { InnerTube.buscarArtista(nombre)?.canal }.orEmpty().also { if (it.isNotEmpty()) canales[clave] = it }
                if (canal.isEmpty()) continue
                val pagina = YtDlp.deFondo { InnerTube.artista(canal) } ?: continue
                (pagina.sencillos + pagina.albumes).filter { it.anio == anio }.take(2).forEach { l ->
                    val k = l.album ?: l.id
                    nuevos += anteriores[k] ?: Estreno(pagina.nombre, l, System.currentTimeMillis())
                }
            }
            val todos = vigentes((nuevos + g.estrenos).distinctBy { it.lista.album ?: it.lista.id })
            enMemoria = todos
            runCatching { archivo(context).writeText(json.encodeToString(Guardado(System.currentTimeMillis(), todos, canales))) }
        }
    }
}
