package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

/** Por qué falló algo que tú pediste. Cada una tiene su guía en ui/AvisosFallo.kt. */
enum class CausaFallo { BLOQUEO, SIN_RED, NO_DISPONIBLE, SIN_FUENTE, FUENTE_RETIRADA, SERVICIO_APAGADO, ARCHIVO, DESCARGA, CIERRE, REPRODUCCION }

/** Un aviso de fallo: lo que se ve en la tarjeta y en "Lo último que pasó". */
@Serializable
data class AvisoFallo(
    val causa: CausaFallo,
    val titulo: String,
    val linea: String,
    /** Para la línea del artista en el reproductor ("Bloqueo de YouTube"). */
    val corta: String,
    /** "Título · Artista" (o lo que se descargaba): de qué fue. */
    val cancion: String = "",
    /** El mediaId de la canción de la cola (null si no es de lo que suena). */
    val mediaId: String? = null,
    /** Para "Buscar otra versión". */
    val busqueda: String = "",
    /** Lo técnico (va doblado en la guía, con Copiar). */
    val tecnico: String = "",
    val cuando: Long = System.currentTimeMillis(),
)

/**
 * Los avisos de fallos: solo de lo que TÚ pediste (lo que suena, una descarga) y solo cuando Foster ya no
 * pudo arreglarlo solo. La tarjeta sale una vez por tipo de fallo cada media hora y dura hasta que la cierras o
 * [DURA_MS]; todos quedan en "Lo último que pasó" (Ajustes → Problemas comunes).
 */
object Avisos {
    const val DURA_MS = 5 * 60_000L
    private const val ENFRIAR_MS = 30 * 60_000L
    private const val REPETIDO_MS = 10 * 60_000L
    private const val HISTORIAL = 12
    private val json = Json { ignoreUnknownKeys = true }

    private val _visible = MutableStateFlow<AvisoFallo?>(null)
    /** La tarjeta que se ve ahorita (sobre la portada o arriba, como notificación). */
    val visible: StateFlow<AvisoFallo?> = _visible.asStateFlow()
    private val _historial = MutableStateFlow<List<AvisoFallo>>(emptyList())
    /** Lo último que pasó, lo más nuevo primero. */
    val historial: StateFlow<List<AvisoFallo>> = _historial.asStateFlow()
    private val ultimaVez = ConcurrentHashMap<CausaFallo, Long>()
    @Volatile private var app: Context? = null

    fun iniciar(context: Context) {
        if (app != null) return
        app = context.applicationContext
        runCatching {
            prefs()?.getString("historial", null)?.let { _historial.value = json.decodeFromString<List<AvisoFallo>>(it) }
        }
    }

    private fun prefs() = app?.getSharedPreferences("avisos", Context.MODE_PRIVATE)

    @Synchronized
    fun avisar(a: AvisoFallo) {
        val previo = _historial.value
        // El mismo fallo de la misma canción hace poco (p. ej. al rendirse tras los reintentos): no se repite.
        // Lo de la conexión (bloqueo, sin red) no se anota por cada canción de la cola que falle.
        val deConexion = a.causa == CausaFallo.BLOQUEO || a.causa == CausaFallo.SIN_RED
        val repetido = previo.any {
            it.causa == a.causa && a.cuando - it.cuando < REPETIDO_MS &&
                (deConexion || (it.mediaId == a.mediaId && it.cancion == a.cancion))
        }
        if (repetido) return
        val nuevo = (listOf(a) + previo).take(HISTORIAL)
        _historial.value = nuevo
        runCatching { prefs()?.edit()?.putString("historial", json.encodeToString(nuevo))?.apply() }
        val antes = ultimaVez[a.causa] ?: 0L
        if (a.cuando - antes >= ENFRIAR_MS) {
            ultimaVez[a.causa] = a.cuando
            _visible.value = a
        }
    }

    /** Quita la tarjeta (si es esa; null = la que sea). */
    fun cerrar(a: AvisoFallo? = null) {
        if (a == null || _visible.value == a) _visible.value = null
    }

    /** El aviso reciente de una canción de la cola (para la línea del artista mientras no suena). */
    fun reciente(lista: List<AvisoFallo>, mediaId: String?): AvisoFallo? = mediaId?.let { id ->
        lista.firstOrNull { it.mediaId == id && System.currentTimeMillis() - it.cuando < 15 * 60_000L }
    }

    /** El aviso de una canción que no sonó. `noEsta`: el archivo tuyo ya no existe (si no, no se pudo leer). */
    fun deCancion(
        causa: CausaFallo,
        titulo: String,
        artista: String,
        mediaId: String?,
        tecnico: String,
        noEsta: Boolean = false,
    ): AvisoFallo {
        val (t, l, c) = when (causa) {
            CausaFallo.BLOQUEO -> Triple("YouTube bloqueó tu conexión", "Pide confirmar que no eres un bot. No es tu celular ni Foster.", "Bloqueo de YouTube")
            CausaFallo.SIN_RED -> Triple("Sin conexión", "Esta canción es de internet. Sonará en cuanto vuelva la red.", "Sin conexión")
            CausaFallo.NO_DISPONIBLE -> Triple("Esta canción ya no está disponible", "YouTube la quitó o no deja escucharla aquí.", "No disponible")
            CausaFallo.FUENTE_RETIRADA -> Triple("Esta fuente ya no está disponible", "La pista se conserva en tu lista. Puedes buscar otra versión.", "Fuente retirada")
            CausaFallo.SERVICIO_APAGADO -> Triple("YouTube está apagado", "Las canciones de internet no suenan mientras esté apagado en Ajustes.", "YouTube apagado")
            CausaFallo.ARCHIVO -> if (noEsta) Triple("No se encontró el archivo", "Quizá se borró o se movió de carpeta.", "No se encontró el archivo")
            else Triple("No se pudo leer el archivo", "Revisa el acceso a tu música.", "Archivo inaccesible")
            CausaFallo.REPRODUCCION -> Triple("Falló la reproducción", "La cola quedó en pausa. Puedes reintentar esta canción.", "Error de reproducción")
            else -> Triple("No se pudo sacar el audio", "Foster probó todos sus caminos y ninguno funcionó.", "No salió el audio")
        }
        return AvisoFallo(
            causa = causa, titulo = t, linea = l, corta = c,
            cancion = listOf(titulo, artista).filter { it.isNotBlank() }.joinToString(" · "),
            mediaId = mediaId,
            busqueda = listOf(titulo, artistaPrincipal(artista)).filter { it.isNotBlank() }.joinToString(" "),
            tecnico = tecnico,
        )
    }

    /** Una descarga que terminó en error (el `detalle` es el texto que ya explica [Descargador]). */
    fun deDescarga(titulo: String, detalle: String) {
        val d = detalle
        val libres = espacioLibre()
        val sinEspacio = (libres in 0 until 300L * 1024 * 1024) || listOf("No space", "ENOSPC", "espacio").any { d.contains(it, true) }
        val a = when {
            BloqueoYt.esBloqueo(d) -> AvisoFallo(
                CausaFallo.BLOQUEO, "YouTube bloqueó tu conexión", "No se pudo descargar: pide confirmar que no eres un bot.",
                "Bloqueo de YouTube", titulo, tecnico = d,
            )
            d.contains("no está disponible", true) || d.contains("privado", true) -> AvisoFallo(
                CausaFallo.NO_DISPONIBLE, "No se descargó: ya no está disponible", "YouTube la quitó o no deja bajarla aquí.",
                "No disponible", titulo, busqueda = titulo, tecnico = d,
            )
            d.contains("Sin conexión", true) -> AvisoFallo(
                CausaFallo.DESCARGA, "No se descargó: se cortó la red", "Vuelve a tocar Descargar cuando tengas buena señal.",
                "No se descargó", titulo, tecnico = d,
            )
            sinEspacio -> AvisoFallo(
                CausaFallo.DESCARGA, "No se descargó: el celular está lleno",
                if (libres >= 0) "Quedan ${megas(libres)} libres." else "No queda espacio para guardarla.",
                "No se descargó", titulo, tecnico = d,
            )
            else -> AvisoFallo(CausaFallo.DESCARGA, "No se pudo descargar", d.take(100), "No se descargó", titulo, tecnico = d)
        }
        avisar(a)
    }

    /** Al abrir: si Foster se cerró solo hace poco (y no se ha avisado), lo dice una vez. */
    fun revisarCierre(context: Context) {
        iniciar(context)
        val cuando = Fallos.cuando(context) ?: return
        if (System.currentTimeMillis() - cuando > 2 * 24 * 3_600_000L) return
        // Un cierre de ANTES de actualizar es de la versión vieja (y al actualizar salía como si fuera nuevo).
        if (cuando < Fallos.actualizada(context)) return
        val p = prefs() ?: return
        if (p.getLong("cierre_visto", 0L) >= cuando) return
        p.edit().putLong("cierre_visto", cuando).apply()
        val texto = Fallos.ultimo(context) ?: return
        avisar(
            AvisoFallo(
                CausaFallo.CIERRE, "Foster se cerró solo la última vez", "Ya guardó qué pasó. Fue culpa nuestra, no tuya.",
                "Se cerró", texto.lineSequence().firstOrNull()?.substringBefore(" · ").orEmpty(),
                tecnico = texto.lineSequence().take(8).joinToString("\n"),
            ),
        )
    }

    private fun espacioLibre(): Long = runCatching {
        android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path).availableBytes
    }.getOrDefault(-1L)

    private fun megas(b: Long): String =
        if (b >= 1024L * 1024 * 1024) String.format(java.util.Locale.US, "%.1f GB", b / (1024.0 * 1024 * 1024)) else "${b / (1024 * 1024)} MB"
}
