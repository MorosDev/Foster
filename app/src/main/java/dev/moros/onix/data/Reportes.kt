package dev.moros.onix.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reportes de fallos: lo que es culpa de Foster le llega a quien la hace, no a la persona. La app manda
 * el reporte a la página de Foster (`/api/reporte`, repo MorosDev.github.io) y ESA crea el Issue en MorosDev/On-x con
 * su propia llave: aquí no va ninguna (la APK es pública). Solo se manda lo que la persona ve en la hoja (qué pasó,
 * su mensaje, versión, Android, modelo y, si quiere, los detalles técnicos); nunca su nombre, correo ni su música.
 * Los cierres se mandan solos únicamente si la persona lo prende en Ajustes ([cierresSolos], apagado por defecto).
 */
object Reportes {
    private const val URL_REPORTE = "https://${Compartir.DOMINIO}/api/reporte"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    data class Reporte(
        val causa: String,
        val titulo: String,
        val cancion: String = "",
        /** El texto que Foster escribe y la persona puede cambiar. */
        val mensaje: String = "",
        val tecnico: String = "",
        val version: String = "",
        val android: String = "",
        val celular: String = "",
        val cuando: String = "",
        /** El mismo fallo = el mismo Issue (se junta como comentario mientras siga abierto). */
        val firma: String = "",
        val automatico: Boolean = false,
    )

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("reportes", Context.MODE_PRIVATE)

    /** ¿Mandar solos los cierres? (apagado por defecto: la persona lo prende en Ajustes → Si algo falla). */
    fun cierresSolos(context: Context): Boolean = prefs(context).getBoolean("cierres_solos", false)
    fun setCierresSolos(context: Context, v: Boolean) { prefs(context).edit().putBoolean("cierres_solos", v).apply() }

    /** Ya se mandó un reporte con esta firma (para no ofrecerlo dos veces). */
    fun yaMandado(context: Context, firma: String): Boolean = prefs(context).getStringSet("mandados", emptySet())!!.contains(firma)
    private fun anotarMandado(context: Context, firma: String) {
        val previos = prefs(context).getStringSet("mandados", emptySet())!!.toList().takeLast(40)
        prefs(context).edit().putStringSet("mandados", (previos + firma).toSet()).apply()
    }

    fun celular(): String = listOf(Build.MANUFACTURER.replaceFirstChar { it.uppercase() }, Build.MODEL)
        .distinct().joinToString(" ").trim()

    fun android(): String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    private fun version(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "v${info.versionName} · build ${Actualizaciones.buildPropio(context)}"
    }.getOrDefault("")

    // Solo códigos definidos aquí. Nunca se usa el mensaje de una excepción como identificador remoto.
    internal fun firmaDe(causa: CausaFallo, version: String) = causa.name + "|" + version.substringBefore(" · ")

    private val marco = Regex("""at (dev\.moros\.onix\.[a-zA-Z0-9_.$]+)\([^)]*\)""")
    private val tipos = setOf("IOException", "IllegalStateException", "IllegalArgumentException",
        "NullPointerException", "SecurityException", "OutOfMemoryError", "IndexOutOfBoundsException",
        "SocketTimeoutException", "UnknownHostException", "FileNotFoundException", "RuntimeException")

    internal fun diagnostico(texto: String): String = texto.lineSequence().mapNotNull { linea ->
        val l = linea.trim()
        val tipo = l.removePrefix("Caused by: ").substringBefore(':').substringAfterLast('.')
        if (tipo in tipos) tipo else marco.matchEntire(l)?.groupValues?.get(1)
    }.distinct().take(8).joinToString("\n")

    internal fun preparar(base: Reporte, mensaje: String, detalles: Boolean): Reporte = base.copy(
        cancion = "", mensaje = mensaje.trim().take(2000),
        tecnico = if (detalles) base.tecnico else "",
        firma = firmaDe(CausaFallo.valueOf(base.causa), base.version),
    )

    /** El reporte de un aviso (o del último cierre) con el texto que Foster propone. */
    fun armar(context: Context, causa: CausaFallo, aviso: AvisoFallo?, tecnico: String?): Reporte {
        val v = version(context)
        val t = diagnostico(tecnico.orEmpty())
        val fecha = aviso?.cuando ?: (Fallos.cuando(context) ?: System.currentTimeMillis())
        return Reporte(
            causa = causa.name,
            titulo = mensajeDe(causa),
            cancion = "",
            mensaje = mensajeDe(causa),
            tecnico = t,
            version = v,
            android = android(),
            celular = celular(),
            cuando = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es", "MX")).format(Date(fecha)),
            firma = firmaDe(causa, v),
        )
    }

    internal fun mensajeDe(causa: CausaFallo): String = when (causa) {
        CausaFallo.CIERRE -> "Foster se cerró solo mientras la usaba."
        CausaFallo.SIN_FUENTE -> "No se encontró audio para reproducir."
        CausaFallo.DESCARGA -> "No se pudo completar la descarga."
        CausaFallo.ARCHIVO -> "No se pudo abrir un archivo del celular."
        CausaFallo.SIN_RED -> "Falló la conexión."
        CausaFallo.BLOQUEO -> "Se bloqueó la conexión al servicio."
        CausaFallo.NO_DISPONIBLE -> "El contenido no está disponible."
        CausaFallo.FUENTE_RETIRADA -> "La fuente se retiró."
        CausaFallo.SERVICIO_APAGADO -> "El servicio está apagado en Ajustes."
        CausaFallo.REPRODUCCION -> "Falló la reproducción."
    }

    /** Lo manda. Éxito = número del reporte; si no, un motivo en palabras de todos. */
    suspend fun mandar(context: Context, r: Reporte): Result<Int> = withContext(Dispatchers.IO) {
        if (!hayInternet(context)) return@withContext Result.failure(Exception("Sin conexión: mándalo cuando vuelva el internet."))
        runCatching {
            val c = (URL(URL_REPORTE).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("User-Agent", "Foster")
            }
            try {
                c.outputStream.use { it.write(json.encodeToString(r).toByteArray()) }
                val codigo = c.responseCode
                val texto = (if (codigo in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val o = runCatching { Json.parseToJsonElement(texto) as? JsonObject }.getOrNull()
                val numero = (o?.get("numero") as? JsonPrimitive)?.intOrNull
                if (codigo in 200..299 && numero != null) {
                    if (r.causa == CausaFallo.CIERRE.name) {
                        Fallos.cuando(context)?.let { prefs(context).edit().putLong("cierre_mandado", it).apply() }
                    } else anotarMandado(context, r.firma)
                    numero
                } else {
                    val error = (o?.get("error") as? JsonPrimitive)?.contentOrNull
                    throw Rechazo(
                        when {
                            codigo == 429 && error != null -> error
                            codigo == 503 -> "Los reportes aún no están listos del lado de Foster. Inténtalo más tarde."
                            else -> "No se pudo mandar (la página respondió $codigo). Inténtalo más tarde."
                        },
                    )
                }
            } finally {
                c.disconnect()
            }
        }.recoverCatching { e ->
            throw if (e is Rechazo) e else Exception("Se cortó la conexión al mandarlo. Inténtalo otra vez.")
        }
    }

    /** La página contestó que no (con su motivo ya en palabras de todos). */
    private class Rechazo(mensaje: String) : Exception(mensaje)

    /** Al abrir: si la persona prendió "mandar cierres solos" y hay uno sin mandar, lo manda (si falla, la próxima vez). */
    suspend fun mandarCierreSiToca(context: Context) {
        if (!cierresSolos(context)) return
        val cuando = Fallos.cuando(context) ?: return
        if (System.currentTimeMillis() - cuando > 7 * 24 * 3_600_000L) return
        if (cuando < Fallos.actualizada(context)) return
        val p = prefs(context)
        if (p.getLong("cierre_mandado", 0L) >= cuando) return
        val texto = Fallos.ultimo(context) ?: return
        val r = armar(context, CausaFallo.CIERRE, null, texto).copy(automatico = true)
        if (mandar(context, r).isSuccess) p.edit().putLong("cierre_mandado", cuando).apply()
    }

    /** ¿Ya se mandó el último cierre (solo o a mano)? */
    fun cierreMandado(context: Context): Boolean {
        val cuando = Fallos.cuando(context) ?: return false
        if (prefs(context).getLong("cierre_mandado", 0L) >= cuando) return true
        return false
    }

    /** Para "Pedir ayuda": la pregunta ya escrita (para pegarla en una IA) y lo que conviene buscar en Google. */
    fun preguntaIA(causa: CausaFallo, aviso: AvisoFallo?, tecnico: String?): String = buildString {
        append("Uso Foster, un reproductor de música para Android que también saca canciones de YouTube, y me salió este aviso: «")
        append(aviso?.titulo ?: causa.name)
        aviso?.linea?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
        append("».")
        tecnico?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { append(" El detalle técnico dice: ").append(it).append('.') }
        append(" Mi celular es ").append(celular()).append(" con ").append(android()).append('.')
        append(" ¿Qué significa y qué puedo hacer yo en mi celular para solucionarlo? Explícamelo paso a paso y sin palabras técnicas.")
    }

    fun busquedaGoogle(causa: CausaFallo, aviso: AvisoFallo?): String = when (causa) {
        CausaFallo.BLOQUEO -> "YouTube \"confirma que no eres un bot\" cambiar IP android"
        CausaFallo.SIN_RED -> "wifi conectado pero sin internet android cómo arreglar"
        CausaFallo.ARCHIVO -> "android permiso música y audio archivo no encontrado"
        CausaFallo.DESCARGA ->
            if (aviso?.titulo?.contains("lleno") == true) "cómo liberar espacio en android ${celular()}"
            else "descarga se corta android datos en segundo plano"
        else -> listOfNotNull(aviso?.titulo, "android").joinToString(" ")
    }
}
