package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import dev.moros.onix.BuildConfig
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal val agenteOnix = "Foster/" + BuildConfig.VERSION_NAME + " ( https://github.com/" + Actualizaciones.REPO + " )"

internal fun esperaServicio(valor: String?, ahora: Long, defecto: Long): Long {
    val texto = valor?.trim() ?: return defecto
    texto.toLongOrNull()?.takeIf { it >= 0 }?.let { return it.coerceAtMost(Long.MAX_VALUE / 2000) * 1000 }
    return runCatching {
        (ZonedDateTime.parse(texto, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - ahora).coerceAtLeast(0)
    }.getOrDefault(defecto)
}

internal fun servidoresRadio(nombres: List<String>): List<String> =
    nombres.map { it.lowercase().trimEnd('.') }
        .filter { it.matches(Regex("[a-z0-9-]+\\.api\\.radio-browser\\.info")) }
        .distinct().shuffled().map { "https://$it" }

/**
 * Los servicios de internet con "puerta": el único lugar por donde sale cada uno (ver [exigir]). Todos van encendidos;
 * la puerta sirve para cerrarlo de golpe desde el código si algún día hace falta (p. ej. si YouTube da problemas). El de recortes además se apaga en Ajustes:
 * sin él todo sigue funcionando, solo que el recorte lo hace el celular.
 * Lo que recibe cada servicio se explica a la persona en [INFO_SERVICIOS] (Ajustes) y en PRIVACIDAD.md.
 */
enum class Servicio(val clave: String, val nombre: String) {
    YOUTUBE("youtube", "YouTube"),
    RADIOS("radios", "Radio Browser"),
    RECONOCER("reconocer", "¿Qué suena?"),
    RECORTES("recortes", "El recorte de portadas"),
    COMPARTIR("compartir", "Los links para compartir"),
    ACTUALIZACIONES("actualizaciones", "La búsqueda automática de actualizaciones"),
    ;

    val activo: Boolean get() = Servicios.activo(this)

    /** La puerta: lanza [ServicioApagado] si el servicio está apagado. */
    fun exigir() {
        if (!activo) throw ServicioApagado(this)
    }
}

/** Lo que se lanza cuando algo intenta salir por un servicio apagado. No es una falla de las fuentes (ver [FrenoYt]). */
class ServicioApagado(val servicio: Servicio) : FrenoYt("${servicio.nombre} está apagado en Ajustes")

object Servicios {
    /** Estado de Compose: la pantalla de Ajustes y los avisos se enteran solos. Todos encendidos si no se ha elegido. */
    private val estado = mutableStateMapOf<Servicio, Boolean>()
    @Volatile private var cargado = false

    private fun prefs(c: Context) = c.getSharedPreferences("servicios", Context.MODE_PRIVATE)

    /** Se llama al abrir el proceso (Aplicacion), antes que cualquier pedido. */
    fun iniciar(c: Context) {
        if (cargado) return
        val p = prefs(c)
        Servicio.entries.forEach { estado[it] = p.getBoolean(it.clave, true) }
        cargado = true
    }

    fun activo(s: Servicio): Boolean = estado[s] ?: true

    fun poner(c: Context, s: Servicio, encendido: Boolean) {
        prefs(c).edit().putBoolean(s.clave, encendido).apply()
        estado[s] = encendido
    }
}

/** Para Ajustes → "Servicios de internet": a dónde se conecta Foster y qué recibe cada uno (mismo texto que PRIVACIDAD.md). */
val INFO_SERVICIOS: List<Pair<String, String>> = listOf(
    "YouTube y YouTube Music" to "Búsquedas, Inicio y Explorar, las canciones y videos que escuchas sin descargar, descargas, " +
        "comentarios y fotos. Recibe lo que buscas y el ID de lo que pides; no usa tu cuenta de Google.",
    "LRCLIB" to "Las letras. Recibe título, artista y, a veces, álbum y duración de la canción. Si no la tiene, se busca en YouTube Music.",
    "MusicBrainz" to "Los géneros de tus artistas, para las recomendaciones. Recibe solo nombres de artistas, de fondo y sin prisa.",
    "Radio Browser" to "El directorio de radios en vivo. Recibe lo que buscas (género o nombre). Cada radio transmite desde su propio servidor.",
    "Apple Music" to "El Top México de Explorar (nombres y orden de las canciones). Recibe solo el pedido de la lista, nada tuyo.",
    "Shazam" to "Cuando usas \"¿Qué suena?\": recibe una huella de unos segundos de lo que escucha el micrófono, no la grabación. " +
        "Y el Top México si Apple Music no responde: ahí recibe solo el pedido de la lista.",
    "Página de Foster (Cloudflare)" to "Los links para compartir. Una canción va dentro del propio link; una playlist se guarda con su " +
        "nombre y sus canciones. También recibe los reportes de fallos que tú decidas mandar.",
    "Recortador de Foster (Cloudflare)" to "Separa a quien sale en una portada, para la letra Detrás y las portadas que se mueven. Recibe la dirección de la " +
        "portada o, si la canción es un archivo, la portada que trae. Nunca una foto que pusiste tú.",
    "GitHub" to "Las actualizaciones: una vez al día pregunta si hay versión nueva y de ahí se baja. De ahí mismo llegan las portadas hechas a mano nuevas. Los reportes que mandas llegan ahí.",
)
