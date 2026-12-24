package dev.moros.onix.playback

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.log10

/** Cómo suena una orilla de la canción: lo que importa para pegarla con otra. */
@Serializable
internal data class LadoDj(
    val periodoMs: Double? = null, val confianza: Double = 0.0,
    val tonica: Int? = null, val menor: Boolean = false,
    /** Qué tan llena suena, en dB. */
    val fuerzaDb: Double? = null,
    /** De una oída rápida ([AprendizDj]): alcanza para ordenar, y se cambia por la completa en cuanto se pueda. */
    val rapida: Boolean = false,
    /** De qué está hecho su sonido ([TimbreAutomix]), en centésimas. */
    val timbre: List<Int>? = null,
    /** Dónde cayó uno de sus golpes, en ms de la canción: con el tempo dice dónde caen los demás ([RitmoDeCancion]). */
    val golpeMs: Double? = null,
) {
    val timbreReal get() = timbre?.let { t -> FloatArray(t.size) { t[it] / 100f } }
    val tono get() = tonica?.let { TonalidadAutomix(it, menor) }
    /** El tempo, solo si se puede confiar en él para mezclar. */
    val tempo get() = periodoMs?.takeIf { it > 0 && confianza >= CONFIANZA_DJ }
}

/**
 * Lo que un DJ sabe de una canción antes de ponerla. Entrada y salida van aparte: muchas empiezan tranquilas y acaban
 * arriba, y lo que se pega es el final de una con el principio de otra.
 */
@Serializable
internal data class FichaDj(val entra: LadoDj? = null, val sale: LadoDj? = null, val fallas: Int = 0) {
    val completa get() = entra != null && sale != null
    /** Ya se oyó con calma por los dos lados. */
    val aFondo get() = listOf(entra, sale).all { it != null && !it.rapida && it.timbre != null }
}

private fun fuerza(e: EnergiaAutomix?, desdeMs: Long, hastaMs: Long): Double? {
    if (e == null) return null
    // La parte llena, no el promedio: un final que se desvanece no hace tranquila a la canción.
    val x = (desdeMs + 125 until hastaMs step 250).mapNotNull { e.ventanaDj(it)?.potencia }.sorted()
    return if (x.size < 16) null else 10 * log10(x[x.size * 3 / 4] + 1e-7)
}

private fun lado(r: RejillaAutomix.Resultado?, tono: TonalidadAutomix?, fuerza: Double?, timbre: FloatArray?, rapida: Boolean = false) =
    LadoDj(r?.pulso?.periodoMs, r?.pulso?.confianza ?: 0.0, tono?.tonica, tono?.menor ?: false, fuerza, rapida,
        timbre?.map { Math.round(it * 100) }, r?.pulso?.let { golpeDelCentro(it) })

/** El golpe de en medio de lo que se oyó: es donde el tempo medido se equivoca menos. */
private fun golpeDelCentro(p: PulsoAutomix): Double {
    val centro = (p.primerGolpeMs + p.ultimoGolpeMs) / 2.0
    return p.referenciaMs + Math.round((centro - p.referenciaMs) / p.periodoMs) * p.periodoMs
}

internal fun ladoRapido(r: RejillaAutomix.Resultado?, tono: TonalidadAutomix?, e: EnergiaAutomix, timbre: FloatArray?, desdeMs: Long, hastaMs: Long) =
    lado(r, tono, fuerza(e, desdeMs, hastaMs), timbre, rapida = true)

internal fun FinalAutomix.comoLado(duracionMs: Long) =
    lado(rejilla, tono, fuerza(energia, (duracionMs - PuntosDj.VENTANA_FINAL_MS).coerceAtLeast(0), finAudibleMs ?: duracionMs), timbre)
internal fun InicioAutomix.comoLado() = lado(rejilla, tono, fuerza(energia, posicionMs, PuntosDj.VENTANA_INICIO_MS), timbre)

/**
 * Las fichas de todas las canciones que Foster ya oyó. Se llenan solas con lo que Automix mide para mezclar, y pesan
 * tan poco que no se borran. La clave es la dirección de la canción, la misma con la que se analiza.
 */
internal object FichasDj {
    private const val MAXIMO = 6_000
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val formato = MapSerializer(String.serializer(), FichaDj.serializer())
    private val fichas = ConcurrentHashMap<String, FichaDj>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var archivo: File? = null
    private var guardado: Job? = null
    private val _version = MutableStateFlow(0)
    /** Sube con cada canción que se aprende. */
    val version: StateFlow<Int> = _version

    /** Lee disco la primera vez: llamarla fuera del hilo de la pantalla. */
    @Synchronized
    fun iniciar(c: Context) {
        if (archivo != null) return
        val f = File(c.applicationContext.filesDir, "fichas-dj.json")
        archivo = f
        runCatching { if (f.exists()) json.decodeFromString(formato, f.readText()).forEach { (k, v) -> fichas.putIfAbsent(k, v) } }
        _version.value++
    }

    fun de(uri: String): FichaDj? = fichas[uri]

    /** Lo que se midió con calma no se cambia por una oída rápida, aunque llegue después. */
    internal fun mejor(antes: LadoDj?, nuevo: LadoDj?) = when {
        nuevo == null -> antes
        antes == null || antes.rapida || !nuevo.rapida -> nuevo
        // Lo único que sí le falta a una de antes de que se guardaran los golpes, si las dos oyeron el mismo tempo.
        antes.golpeMs == null && mismoTempo(antes, nuevo) -> antes.copy(golpeMs = nuevo.golpeMs)
        else -> antes
    }

    private fun mismoTempo(a: LadoDj, b: LadoDj): Boolean {
        val x = a.periodoMs ?: return false
        val y = b.periodoMs ?: return false
        return kotlin.math.abs(x / y - 1) < 0.005
    }
    val completas get() = fichas.values.count { it.completa }

    fun anotar(c: Context, uri: String, entra: LadoDj? = null, sale: LadoDj? = null, fallo: Boolean = false) {
        iniciar(c)
        val antes = fichas[uri]
        val nueva = (antes ?: FichaDj()).let {
            it.copy(entra = mejor(it.entra, entra), sale = mejor(it.sale, sale), fallas = if (fallo) it.fallas + 1 else it.fallas)
        }
        if (nueva == antes) return
        fichas[uri] = nueva
        _version.value++
        guardarLuego()
    }

    @Synchronized
    private fun guardarLuego() {
        guardado?.cancel()
        guardado = scope.launch {
            delay(3_000)
            guardar()
        }
    }

    @Synchronized
    fun guardar() {
        val f = archivo ?: return
        runCatching {
            if (fichas.size > MAXIMO) fichas.keys.take(fichas.size - MAXIMO).forEach(fichas::remove)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(formato, HashMap(fichas)))
            tmp.renameTo(f)
        }
    }
}
