package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Lo que haces con una canción además de escucharla (corazón, quitarlo, playlist, descarga, compartir, "No me
 * interesa"). Es la otra mitad de los datos del algoritmo (la primera es [PlayLog]): un archivo de texto, una línea
 * por acción, con la hora. Desde v3.31; lo de antes no tiene fecha.
 */
@Serializable
data class Accion(val tipo: String, val id: Long, val cuando: Long, val titulo: String = "", @Serializable(with = NombreDeArtista::class) val artista: String = "")

object Acciones {
    const val FAVORITA = "favorita"
    const val QUITAR_FAVORITA = "quitar_favorita"
    const val PLAYLIST = "playlist"
    const val DESCARGA = "descarga"
    const val COMPARTIR = "compartir"
    const val NO_ME_INTERESA = "no_me_interesa"
    const val SI_ME_INTERESA = "si_me_interesa"

    private val json = Json { ignoreUnknownKeys = true }
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val candado = Any()
    private fun archivo(c: Context) = File(c.applicationContext.filesDir, "acciones.jsonl")

    @Volatile var enMemoria: List<Accion>? = null
        private set

    fun anotar(context: Context, tipo: String, id: Long, titulo: String = "", artista: String = "") {
        val a = Accion(tipo, id, System.currentTimeMillis(), titulo, artista)
        val ctx = context.applicationContext
        alcance.launch {
            synchronized(candado) {
                runCatching { archivo(ctx).appendText(json.encodeToString(a) + "\n") }
                enMemoria = enMemoria?.plus(a)
            }
        }
    }

    suspend fun todas(context: Context): List<Accion> = enMemoria ?: withContext(Dispatchers.IO) {
        val f = archivo(context)
        (if (!f.exists()) emptyList() else f.readLines().mapNotNull { runCatching { json.decodeFromString<Accion>(it) }.getOrNull() })
            .also { enMemoria = it }
    }
}

/**
 * "No me interesa": canciones que no quieres que Foster te recomiende (por título + artista, así vale para el archivo y
 * para la de internet). Es un filtro, no una resta: no salen en mixes, momentos ni recomendaciones. Solo esa canción,
 * no su artista.
 */
object NoMeInteresa {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("no_me_interesa", Context.MODE_PRIVATE)

    /** Cambia cada vez que se marca o desmarca una (para recalcular lo que depende). */
    var version by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    fun claves(c: Context): Set<String> = prefs(c).getStringSet("claves", emptySet()).orEmpty()

    fun hay(c: Context, titulo: String, artista: String): Boolean = Gusto.clave(titulo, artista) in claves(c)

    fun poner(c: Context, song: Song, noInteresa: Boolean) {
        val k = Gusto.clave(song.title, song.artist)
        val actual = claves(c)
        prefs(c).edit().putStringSet("claves", if (noInteresa) actual + k else actual - k).apply()
        Acciones.anotar(c, if (noInteresa) Acciones.NO_ME_INTERESA else Acciones.SI_ME_INTERESA, song.id, song.title, song.artist)
        version++
    }
}

/**
 * De dónde viene lo que suena (lo pone la pantalla al reproducir y lo lee el servicio, que vive en el mismo
 * proceso): el tipo de origen, las canciones de esa cola y cuál elegiste tú.
 */
object ContextoEscucha {
    /** «Sonando desde» de la pareja del Inicio. */
    const val PAREJA = "Dos que se llevan"

    @Volatile private var origen: String? = null
    @Volatile private var ids: Set<Long> = emptySet()
    @Volatile private var elegida: Long? = null
    @Volatile private var cuando = 0L

    fun poner(origen: String, canciones: Collection<Long>, elegida: Long?) {
        this.origen = origen
        ids = canciones.toHashSet()
        this.elegida = elegida
        cuando = System.currentTimeMillis()
    }

    /** Lo de ahorita, para volver a ponerlo (Rolo: "Regresar a lo de antes"). */
    class Foto internal constructor(internal val origen: String?, internal val ids: Set<Long>)

    fun foto(): Foto = Foto(origen, ids)

    fun volver(f: Foto) {
        origen = f.origen
        ids = f.ids
        elegida = null
    }

    /** El origen si la canción es de la cola que se puso; si no, entró por "a continuación" o por Foster al acabar. */
    fun origenDe(id: Long): String = when {
        id == OrigenCola.suelta -> "busqueda"
        id in ids -> origen ?: "otro"
        // La app se cerró con la cola puesta: esto se olvidó, pero de qué lista venía sigue guardado.
        origen == null -> OrigenCola.de(id)?.let { tipoDe(it.clave, it.nombre) } ?: "cola"
        else -> "cola"
    }

    /** Pusiste [id] suelta, sin tocar la cola: lo demás sigue siendo de donde era. */
    fun probar(id: Long) {
        OrigenCola.alProbar(id)
        elegida = id
        cuando = System.currentTimeMillis()
    }

    /** ¿La elegiste tú? (solo una vez y en los 20 s después de tocarla). */
    fun tomarManual(id: Long): Boolean {
        if (elegida != id || System.currentTimeMillis() - cuando > 20_000) return false
        elegida = null
        return true
    }

    /** El tipo de origen a partir de lo que ya sabe la pantalla ("Sonando desde" y el origen de la cola). */
    fun tipoDe(origen: String?, nombreDesde: String?): String = when {
        origen?.startsWith("pl:") == true -> "playlist"
        origen?.startsWith("mix:") == true -> "mix"
        nombreDesde == null -> "otro"
        nombreDesde == "Tu biblioteca" || nombreDesde == "Favoritas" || nombreDesde == "Aleatorio" -> "biblioteca"
        nombreDesde.startsWith("Radio de") -> "radio"
        nombreDesde.startsWith("Grimorio") -> "grimorio"
        nombreDesde == "Inicio" || nombreDesde == PAREJA -> "inicio"
        nombreDesde == "Compartida contigo" -> "compartida"
        nombreDesde == "Tus estadísticas" -> "estadisticas"
        else -> "explorar"
    }
}
