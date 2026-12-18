package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * El marcador de cada fuente de internet POR TAREA (`filesDir/fuentes-2.json`): cuándo funcionó,
 * cuántas veces seguidas ha fallado y por qué. Una fuente puede servir para escuchar y fallar al descargar: se le deja
 * "descansar" SOLO en la tarea donde falla (3 seguidas = 3 h fuera; luego se le vuelve a dar chance).
 * [orden] decide con esto qué fuente se prueba primero ([Enlaces]). Se ve en Ajustes → ESTADO DE LAS FUENTES.
 */
object EstadoFuentes {
    enum class Fuente(val nombre: String) {
        PROPIO_VISION("Propio (visionOS)"),
        PROPIO_PRODUCER("Propio (iOS)"),
        INNERTUBE("InnerTube"),
        NEWPIPE("NewPipe"),
        YTDLP("yt-dlp"),
    }

    enum class Tarea(val nombre: String) {
        ESCUCHAR("Escuchar"),
        VIDEO("Video"),
        DESCARGAR("Descargar"),
        DATOS("Buscar y listas"),
    }

    @Serializable
    data class Marcador(
        val bien: Int = 0,
        val mal: Int = 0,
        val seguidas: Int = 0,
        val ultimoBien: Long = 0,
        val ultimoMal: Long = 0,
        val porque: String = "",
    )

    private const val DESCANSO = 3 * 3_600_000L
    private val serial = MapSerializer(String.serializer(), Marcador.serializer())
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var archivo: File? = null
    private val _estado = MutableStateFlow<Map<String, Marcador>>(emptyMap())
    /** Clave "FUENTE/TAREA". */
    val estado: StateFlow<Map<String, Marcador>> = _estado

    /** Lo llaman MainActivity y PlaybackService (el que llegue primero lee el archivo). */
    @Synchronized
    fun iniciar(context: Context) {
        if (archivo != null) return
        val f = File(context.applicationContext.filesDir, "fuentes-2.json")
        archivo = f
        val leido = runCatching { json.decodeFromString(serial, f.readText()) }.getOrDefault(emptyMap())
        _estado.value = leido + _estado.value
    }

    fun clave(f: Fuente, t: Tarea) = "${f.name}/${t.name}"

    fun de(f: Fuente, t: Tarea): Marcador = _estado.value[clave(f, t)] ?: Marcador()

    fun descansando(f: Fuente, t: Tarea, ahora: Long = System.currentTimeMillis()): Boolean {
        val m = de(f, t)
        return m.seguidas >= 3 && ahora - m.ultimoMal < DESCANSO
    }

    @Synchronized
    fun bien(f: Fuente, t: Tarea = Tarea.DATOS) {
        val m = de(f, t)
        val ahora = System.currentTimeMillis()
        // No se escribe el archivo por cada éxito seguido (las búsquedas preguntan muy seguido).
        if (m.seguidas == 0 && m.bien > 0 && ahora - m.ultimoBien < 5_000) return
        val nuevo = m.copy(bien = m.bien + 1, seguidas = 0, ultimoBien = ahora)
        poner(f, t, nuevo, guardar = m.seguidas > 0 || m.bien == 0 || ahora - m.ultimoBien > 600_000)
    }

    @Synchronized
    fun mal(f: Fuente, t: Tarea, porque: String) {
        val m = de(f, t)
        poner(f, t, m.copy(mal = m.mal + 1, seguidas = m.seguidas + 1, ultimoMal = System.currentTimeMillis(), porque = porque.take(140)))
    }

    /**
     * Tras un bloqueo de YouTube a la CONEXIÓN, las fallas de ese rato no eran culpa de las fuentes: en cuanto algo
     * vuelve a funcionar se les quita el descanso a las que fallaron por el bloqueo o desde [desde] (si no,
     * con IP nueva seguían "descansando (28 fallas seguidas)").
     */
    @Synchronized
    fun perdonarBloqueo(t: Tarea, desde: Long?) {
        Fuente.entries.forEach { f ->
            val m = de(f, t)
            if (m.seguidas == 0) return@forEach
            val porBloqueo = BloqueoYt.esBloqueo(m.porque) || (desde != null && m.ultimoMal >= desde - 10 * 60_000L)
            if (porBloqueo) poner(f, t, m.copy(seguidas = 0))
        }
    }

    /** Como antes (sin tarea): buscar, listas, artistas… */
    fun mal(f: Fuente, porque: String) = mal(f, Tarea.DATOS, porque)

    private fun poner(f: Fuente, t: Tarea, m: Marcador, guardar: Boolean = true) {
        val nuevo = _estado.value + (clave(f, t) to m)
        _estado.value = nuevo
        if (guardar) archivo?.let { a ->
            runCatching {
                val tmp = File(a.parentFile, a.name + ".tmp")
                tmp.writeText(json.encodeToString(serial, nuevo))
                tmp.renameTo(a)
            }
        }
    }

    /**
     * En qué orden probar [candidatas] para la tarea [t]: primero la última que funcionó, luego las demás en su orden;
     * las que descansan van al final (si todas fallan, igual se intentan).
     */
    fun orden(t: Tarea, candidatas: List<Fuente>): List<Fuente> {
        val ahora = System.currentTimeMillis()
        val ultima = candidatas.filter { de(it, t).ultimoBien > 0 && de(it, t).seguidas == 0 }.maxByOrNull { de(it, t).ultimoBien }
        val base = listOfNotNull(ultima) + candidatas.filter { it != ultima }
        return base.filterNot { descansando(it, t, ahora) } + base.filter { descansando(it, t, ahora) }
    }
}
