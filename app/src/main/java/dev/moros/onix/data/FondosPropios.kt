package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Lo que va detrás de todo en el reproductor cuando no quieres el de siempre (la portada desenfocada): una [foto] tuya, con su
 * [archivo] si se mueve (un GIF con su [encuadre] o un video ya cortado), o una escena ([dibujo]). Vacío = el de siempre, dicho a
 * propósito para una canción aunque haya uno para todas.
 */
@Serializable
data class FondoPropio(
    val foto: String = "",
    val archivo: String = "",
    val encuadre: Encuadre = Encuadre(),
    val dibujo: Dibujo? = null,
    /** Una escena con los colores de la canción que suena: no se guardan aquí porque el fondo puede ser de todas. */
    val deLaCancion: Boolean = true,
    /** Cuánto se oscurece para que se lean los controles ([OSCURO]). */
    val oscuro: Float = OSCURO_NORMAL,
    /** Que se mueva también cuando la portada ya se mueve: son dos animaciones a la vez. */
    val conPortada: Boolean = false,
) {
    val elDeSiempre: Boolean get() = foto.isEmpty() && dibujo == null
    val seMueve: Boolean get() = archivo.isNotEmpty() || dibujo != null
    val esVideo: Boolean get() = archivo.endsWith(".mp4")

    companion object {
        /** La forma del fondo: la de una pantalla común de celular, con lados que cualquier codificador de video acepta. */
        const val ANCHO = 544
        const val ALTO = 1168
        const val FORMA = ANCHO.toFloat() / ALTO
        val OSCURO = 0.3f..0.9f
        const val OSCURO_NORMAL = 0.5f

        /** Con qué tanto empieza una imagen según qué tan clara es (0..1): una blanca necesita más para que se lean las letras. */
        fun oscuroPara(claridad: Float): Float = (OSCURO_NORMAL + 0.3f * claridad.coerceIn(0f, 1f)).coerceIn(OSCURO)
    }
}

/** Los fondos que has puesto: uno para todas y los de cada canción, que le ganan. */
@Serializable
data class RegistroFondos(val todas: FondoPropio? = null, val canciones: Map<String, FondoPropio> = emptyMap()) {
    /** El que le toca a una canción; null = el de siempre. */
    fun de(id: Long?): FondoPropio? = (id?.let { canciones[it.toString()] } ?: todas)?.takeUnless { it.elDeSiempre }

    /** Solo en esa canción. Regresarla al de siempre se anota únicamente si hay uno para todas que lo taparía. */
    fun enUna(id: Long, f: FondoPropio?): RegistroFondos {
        val k = id.toString()
        val queda = f?.takeUnless { it.elDeSiempre } ?: if (todas != null) FondoPropio() else null
        return copy(canciones = if (queda == null) canciones - k else canciones + (k to queda))
    }

    /** En todas. La canción desde donde se pone deja el suyo (si no, no se vería el cambio); las demás que tienen uno lo conservan. */
    fun enTodas(desde: Long, f: FondoPropio?) = copy(todas = f?.takeUnless { it.elDeSiempre }, canciones = canciones - desde.toString())

    fun archivos(): Set<String> = (canciones.values + listOfNotNull(todas)).flatMap { listOf(it.foto, it.archivo) }.toSet() - ""
}

object FondosPropios {
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var registro: RegistroFondos? = null

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun carpeta(context: Context) = File(context.filesDir, "fondos").apply { mkdirs() }
    fun archivo(context: Context, nombre: String) = File(carpeta(context), nombre)
    private fun indice(context: Context) = File(context.filesDir, "fondos.json")

    @Synchronized
    fun todos(context: Context): RegistroFondos =
        registro ?: runCatching { json.decodeFromString<RegistroFondos>(indice(context).readText()) }.getOrDefault(RegistroFondos()).also { registro = it }

    fun ponerEnUna(context: Context, id: Long, f: FondoPropio?) = cambiar(context) { it.enUna(id, f) }
    fun ponerEnTodas(context: Context, desde: Long, f: FondoPropio?) = cambiar(context) { it.enTodas(desde, f) }

    /** Al descargar una de internet, el archivo se queda con el fondo que ya tenía. */
    fun heredar(context: Context, internet: Long, archivo: Long) = cambiar(context) { r ->
        val suyo = r.canciones[internet.toString()]
        if (suyo == null || archivo.toString() in r.canciones) r else r.copy(canciones = r.canciones + (archivo.toString() to suyo))
    }

    @Synchronized
    private fun cambiar(context: Context, como: (RegistroFondos) -> RegistroFondos) {
        val antes = todos(context)
        val ahora = como(antes)
        if (ahora == antes) return
        val tmp = File(context.filesDir, "fondos.json.tmp")
        tmp.writeText(json.encodeToString(ahora))
        if (!tmp.renameTo(indice(context))) error("no se pudo guardar el fondo")
        registro = ahora
        // Los que ya nadie usa: uno heredado se comparte entre la de internet y su archivo.
        (antes.archivos() - ahora.archivos()).forEach { File(carpeta(context), it).delete() }
        _version.value++
    }
}
