package dev.moros.onix.data

import android.content.Context
import dev.moros.onix.data.EstadoFuentes.Fuente
import dev.moros.onix.data.EstadoFuentes.Tarea
import java.net.HttpURLConnection
import java.net.URL

/** Lo que una fuente sabe de una canción/video de YouTube: sus links directos (sin probar todavía). */
class FuentesYt(
    /** Imagen sin sonido (para el modo video). */
    val videos: List<OpcionVideo>,
    /** Sonido, del mejor al peor (m4a primero). */
    val audios: List<String>,
    /** 0 = no se sabe. */
    val duracionMs: Long,
    val cabeceras: Map<String, String>,
)

class OpcionVideo(val altura: Int, val fps: Int, val url: String, val mp4: Boolean)

/**
 * LA CADENA DE RESPALDOS para los links de YouTube:
 *   cliente propio (visionOS) → cliente propio (iOS Producer) → NewPipe → yt-dlp (que se actualiza solo si falla).
 * Empieza por la que funcionó la última vez PARA ESA TAREA y deja descansar a la que falla seguido en esa tarea
 * ([EstadoFuentes]).
 *
 * [elegir] decide si lo que dio una fuente sirve (p. ej. que el link sí responda) y devuelve lo que se va a usar;
 * si devuelve null se pasa a la siguiente fuente. BLOQUEA (red): llamar fuera del hilo principal.
 */
/**
 * Cuando YouTube contesta "confirma que no eres un bot" (LOGIN_REQUIRED / Sign in to confirm) el problema es la
 * CONEXIÓN (YouTube marcó esa IP), no las fuentes ni la canción (al cambiar de Wi-Fi a datos vuelve a
 * sonar). Mientras dura, insistir solo lo empeora: durante [PAUSA_MS] y en ESA misma red, lo de fondo (colchón, adelantar
 * la siguiente) no pide nada y lo que pide el usuario prueba UNA sola fuente. Al cambiar de red se olvida.
 */
object BloqueoYt {
    private const val PAUSA_MS = 5 * 60_000L
    @Volatile private var hasta = 0L
    @Volatile private var red: Long? = null
    /** Cuándo empezó el último bloqueo (para Ajustes). */
    @Volatile var desde: Long? = null
        private set

    fun esBloqueo(motivo: String?): Boolean {
        val m = motivo.orEmpty()
        return listOf("LOGIN_REQUIRED", "not a bot", "no eres un bot", "Sign in to confirm", "iniciar sesión").any { m.contains(it, ignoreCase = true) }
    }

    private fun redActual(context: Context): Long? = runCatching {
        context.getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork?.networkHandle
    }.getOrNull()

    fun activo(context: Context): Boolean = System.currentTimeMillis() < hasta && redActual(context) == red

    fun marcar(context: Context) {
        if (!activo(context)) {
            desde = System.currentTimeMillis()
            ClienteYt.olvidarVisitantes()
        }
        red = redActual(context)
        hasta = System.currentTimeMillis() + PAUSA_MS
    }

    fun quitar() {
        hasta = 0L
    }

    /** Para Ajustes: null = sin bloqueo ahora. */
    fun aviso(context: Context): String? =
        if (activo(context)) "YouTube bloqueó esta conexión (pide confirmar que no eres un bot). Cambia de red o espera; Foster no insiste por ${((hasta - System.currentTimeMillis()) / 60_000L) + 1} min." else null
}

object Enlaces {
    private fun deYoutube() = buildList {
        add(Fuente.PROPIO_VISION)
        add(Fuente.PROPIO_PRODUCER)
        add(Fuente.NEWPIPE)
        add(Fuente.YTDLP)
    }

    /** Qué fuente dio el último link (para Ajustes). */
    @Volatile var ultima: Pair<Fuente, Tarea>? = null
        private set

    /** Por qué no salió la última vez, por ID (para el aviso de fallo y sus detalles técnicos). */
    class PorQue(val bloqueo: Boolean, val delVideo: Boolean, val detalle: String)
    val porQue = java.util.concurrent.ConcurrentHashMap<String, PorQue>()

    fun <T : Any> conseguir(
        context: Context, id: String, tarea: Tarea, deFondo: Boolean = false, evitar: Set<Fuente> = emptySet(),
        elegir: (FuentesYt) -> T?,
    ): T? {
        // Sin internet (o con YouTube apagado en Ajustes) no se prueba nada (ni se le echa la culpa a las fuentes).
        if (!Servicio.YOUTUBE.activo || !hayInternet(context)) return null
        ClienteYt.recordarEn(context)
        val fallas = ArrayList<Pair<Fuente, String>>()
        var delVideo = false
        var frenado = false
        ContadorYt.frenadoAqui.set(false)
        // Con YouTube bloqueando esta red: una sola fuente (la que mejor iba), no las cuatro.
        // Lo de fondo (colchón, adelantar la siguiente) prueba solo las DOS mejores: si fallan, ya se intentará al
        // tocarle sonar, en vez de gastar cuatro pedidos por canción.
        // [evitar] = las que ya dieron un link que YouTube rechazó al sonar esta canción: al final, no primero.
        val orden = EstadoFuentes.orden(tarea, deYoutube()).let { o -> o.filterNot { it in evitar } + o.filter { it in evitar } }.let {
            when {
                BloqueoYt.activo(context) -> it.take(1)
                deFondo -> it.take(2)
                else -> it
            }
        }
        for (f in orden) {
            val fuentes: FuentesYt? = ContadorYt.comoFondo(deFondo) { when (f) {
                Fuente.PROPIO_VISION -> ClienteYt.fuentes(id, ClienteYt.Cliente.VISION).also { delVideo = delVideo || ClienteYt.culpaDelVideo }
                Fuente.PROPIO_PRODUCER -> ClienteYt.fuentes(id, ClienteYt.Cliente.PRODUCER).also { delVideo = delVideo || ClienteYt.culpaDelVideo }
                Fuente.NEWPIPE -> NewPipeYt.fuentes(id)
                Fuente.YTDLP -> YtDlp.fuentes(context, id, tarea)
                else -> null
            } }
            if (ContadorYt.fueElFreno()) { frenado = true; break }
            val usado = fuentes?.let { runCatching { elegir(it) }.getOrNull() }
            if (usado != null) {
                EstadoFuentes.bien(f, tarea)
                EstadoFuentes.perdonarBloqueo(tarea, BloqueoYt.desde)
                BloqueoYt.quitar()
                ultima = f to tarea
                // Las que fallaron antes que esta sí cuentan (esta sí pudo: la canción estaba bien), salvo si fue por
                // el "no eres un bot": eso es de la conexión o del tipo de cliente, no un descompuesto.
                fallas.filterNot { BloqueoYt.esBloqueo(it.second) }.forEach { (ff, porque) -> EstadoFuentes.mal(ff, tarea, porque) }
                return usado
            }
            fallas += f to when {
                fuentes != null -> "Dio links pero no respondieron"
                f == Fuente.PROPIO_VISION || f == Fuente.PROPIO_PRODUCER -> ClienteYt.ultimoMotivo.ifBlank { "No respondió" }
                f == Fuente.YTDLP -> YtDlp.ultimoError.ifBlank { "No respondió" }
                else -> "No respondió"
            }
        }
        // El freno pospuso algo de fondo: tampoco es culpa de las fuentes; ya se pedirá cuando toque sonar.
        if (frenado) return null
        if (porQue.size > 64) porQue.clear()
        porQue[id] = PorQue(
            bloqueo = fallas.any { BloqueoYt.esBloqueo(it.second) },
            delVideo = delVideo,
            detalle = fallas.joinToString("\n") { (ff, porque) -> "${ff.nombre}: $porque" },
        )
        // YouTube bloqueó la conexión: no es culpa de las fuentes (no se les marca) y se deja de insistir un rato.
        if (fallas.any { BloqueoYt.esBloqueo(it.second) }) {
            BloqueoYt.marcar(context)
            return null
        }
        // Si la canción misma no está disponible no es culpa de las fuentes: no se les marca nada.
        if (!delVideo) fallas.forEach { (ff, porque) -> EstadoFuentes.mal(ff, tarea, porque) }
        return null
    }

    /** ¿El link sí entrega? (pide 1 byte) */
    fun responde(url: String, cabeceras: Map<String, String>): Boolean = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 6_000
        c.readTimeout = 6_000
        cabeceras.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.setRequestProperty("Range", "bytes=0-0")
        try {
            c.responseCode in 200..299
        } finally {
            c.disconnect()
        }
    }.getOrDefault(false)
}
