package dev.moros.onix.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Foster consulta el último release de su propio repo (público, sin token). Foster Lab usa los prelanzamientos privados de lab,
 * con el token local de solo lectura, y compara su número de build con el instalado.
 */
object Actualizaciones {
    /** El repo público de Foster: de sus Releases salen las actualizaciones. */
    const val REPO = "MorosDev/Foster"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val LAB_API = "https://api.github.com/repos/MorosDev/On-x"
    private const val PREFS = "actualizaciones"
    private const val UN_DIA = 24L * 60 * 60 * 1000
    private val tagLab = Regex("^onix2-build([1-9][0-9]*)$")
    private val activoLab = Regex("${Regex.escape(LAB_API)}/releases/assets/[1-9][0-9]*")

    data class Nueva(
        val build: Int,
        val version: String,
        val notas: String,
        val apk: String,
        val tamano: Long,
    )

    /** La última revisión no pudo leer GitHub (sin red, límite de la API…). */
    @Volatile var ultimaFallo = false
        private set

    /** Foster Lab: GitHub rechazó el token (401/403). Solo entonces vale la pena pedir otro. */
    @Volatile var tokenRechazado = false
        private set

    /** GitHub contestó que no a la credencial (no una falla de red ni de otra cosa). */
    private class TokenRechazado(codigo: Int) : IOException("GitHub rechazó el token (HTTP $codigo)")

    fun buildPropio(context: Context): Int = runCatching {
        codigoBuild(context.packageManager.getPackageInfo(context.packageName, 0))
    }.getOrDefault(0)

    private fun codigoBuild(info: PackageInfo): Int =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode

    /**
     * Revisa si hay una versión más nueva. Sin [forzar], como mucho una vez al día.
     * Nunca lanza: sin red o con error regresa null.
     */
    suspend fun buscar(context: Context, forzar: Boolean = false): Nueva? = withContext(Dispatchers.IO) {
        if (!forzar && !Servicio.ACTUALIZACIONES.activo) return@withContext null
        if (context.packageName.endsWith(".lab")) {
            val token = LabCredencial.leer(context) ?: return@withContext null
            val resultado = runCatching { leerLab(token) }
            ultimaFallo = resultado.isFailure
            tokenRechazado = resultado.exceptionOrNull() is TokenRechazado
            return@withContext resultado.getOrNull()?.takeIf { it.build > buildPropio(context) }
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ahora = System.currentTimeMillis()
        if (!forzar && ahora - prefs.getLong("ultima_revision", 0L) < UN_DIA) return@withContext null
        val nueva = runCatching { leerUltima() }.getOrNull()
        ultimaFallo = nueva == null
        if (nueva != null) prefs.edit().putLong("ultima_revision", ahora).apply()
        nueva?.takeIf { it.build > buildPropio(context) }
    }

    private fun leerLab(token: String): Nueva? {
        var pagina = 1
        while (true) {
            val c = conexionDescarga("$LAB_API/releases?per_page=100&page=$pagina", seguirRedireccion = false)
            c.setRequestProperty("Authorization", "Bearer $token")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            try {
                val codigo = c.responseCode
                // Un 403 por límite de la API no es culpa del token.
                val limite = c.getHeaderField("x-ratelimit-remaining") == "0"
                if (codigo == HttpURLConnection.HTTP_UNAUTHORIZED || (codigo == HttpURLConnection.HTTP_FORBIDDEN && !limite)) throw TokenRechazado(codigo)
                if (codigo != HttpURLConnection.HTTP_OK) throw IOException("GitHub respondió HTTP $codigo")
                val releases = Json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }) as JsonArray
                elegirLab(releases)?.let { return it }
                if (c.getHeaderField("Link")?.contains("rel=\"next\"") != true) return null
            } finally {
                c.disconnect()
            }
            pagina++
        }
    }

    internal fun elegirLab(releases: JsonArray): Nueva? = releases.mapNotNull { item ->
        val release = item as? JsonObject ?: return@mapNotNull null
        if ((release["draft"] as? JsonPrimitive)?.booleanOrNull != false ||
            (release["prerelease"] as? JsonPrimitive)?.booleanOrNull != true
        ) return@mapNotNull null
        val tag = (release["tag_name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val build = tagLab.matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
        val activo = (release["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.firstOrNull {
            (it["name"] as? JsonPrimitive)?.contentOrNull == "Onix2-build$build.apk" &&
                (it["state"] as? JsonPrimitive)?.contentOrNull == "uploaded"
        } ?: return@mapNotNull null
        val id = (activo["id"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 } ?: return@mapNotNull null
        val tamano = (activo["size"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 } ?: return@mapNotNull null
        val notas = (release["body"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        Nueva(build, "Lab · build $build", limpiarNotas(notas), "$LAB_API/releases/assets/$id", tamano)
    }.maxByOrNull { it.build }

    private fun leerUltima(): Nueva? {
        val c = URL(API).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Foster")
        try {
            if (c.responseCode != 200) return null
            val raiz = Json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }) as? JsonObject ?: return null
            val tag = (raiz["tag_name"] as? JsonPrimitive)?.contentOrNull ?: return null
            val build = Regex("build(\\d+)").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return null
            val version = Regex("^v?(.+?)-build").find(tag)?.groupValues?.get(1) ?: tag
            val notas = (raiz["body"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val activo = (raiz["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }
                ?.firstOrNull { (it["name"] as? JsonPrimitive)?.contentOrNull?.endsWith(".apk") == true }
                ?: return null
            val url = (activo["browser_download_url"] as? JsonPrimitive)?.contentOrNull ?: return null
            val tamano = (activo["size"] as? JsonPrimitive)?.longOrNull ?: 0L
            return Nueva(build, version, limpiarNotas(notas), url, tamano)
        } finally {
            c.disconnect()
        }
    }

    /** Las notas vienen en Markdown (sección de CAMBIOS.md): se dejan en texto simple con viñetas. */
    private fun limpiarNotas(md: String): String = md.lines()
        .map { it.trimEnd() }
        .filterNot { it.startsWith("#") }
        .map { l ->
            val t = l.trimStart()
            if (t.startsWith("- ") || t.startsWith("* ")) "•  " + t.drop(2) else l
        }
        .joinToString("\n")
        .replace("**", "")
        .replace("`", "")
        .trim()

    private fun archivo(context: Context) = File(File(context.cacheDir, "compartir"), "Foster-actualizacion.apk")

    private fun conexionDescarga(url: String, seguirRedireccion: Boolean = true): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = seguirRedireccion
            setRequestProperty("User-Agent", "Foster")
        }

    private fun abrirActivoLab(nueva: Nueva, token: String): HttpURLConnection? {
        require(activoLab.matches(nueva.apk))
        val auth = conexionDescarga(nueva.apk, seguirRedireccion = false)
        auth.setRequestProperty("Authorization", "Bearer $token")
        auth.setRequestProperty("Accept", "application/octet-stream")
        var directa = false
        return try {
            when (auth.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    directa = true
                    auth
                }
                HttpURLConnection.HTTP_MOVED_TEMP -> {
                    val url = auth.getHeaderField("Location") ?: return null
                    val remota = URL(url)
                    require(remota.protocol == "https" && remota.userInfo == null)
                    // El enlace temporal se abre sin reenviar el token de GitHub.
                    conexionDescarga(url)
                }
                else -> null
            }
        } finally {
            if (!directa) auth.disconnect()
        }
    }

    /** Baja la APK a la caché (carpeta que ya comparte el FileProvider). [onAvance] de 0 a 1. */
    suspend fun descargar(context: Context, nueva: Nueva, onAvance: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        val destino = archivo(context)
        destino.parentFile?.mkdirs()
        val lab = context.packageName.endsWith(".lab")
        val temporal = File(destino.parentFile, if (lab) "Onix2-actualizacion.parte.apk" else destino.name + ".parte")
        runCatching {
            val c = if (lab) {
                val token = LabCredencial.leer(context) ?: return@runCatching null
                abrirActivoLab(nueva, token) ?: return@runCatching null
            } else conexionDescarga(nueva.apk)
            try {
                if (c.responseCode != 200) return@runCatching null
                val total = c.contentLengthLong.takeIf { it > 0 } ?: nueva.tamano
                if (lab && total != nueva.tamano) return@runCatching null
                var llevado = 0L
                c.inputStream.use { entrada ->
                    temporal.outputStream().use { salida ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = entrada.read(buf)
                            if (n < 0) break
                            salida.write(buf, 0, n)
                            llevado += n
                            if (total > 0) onAvance((llevado.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if (total > 0 && llevado < total) return@runCatching null
                if (lab) {
                    val info = context.packageManager.getPackageArchiveInfo(temporal.path, 0)
                    if (llevado != nueva.tamano || info == null || info.packageName != context.packageName || codigoBuild(info) != nueva.build) {
                        return@runCatching null
                    }
                }
                destino.delete()
                if (temporal.renameTo(destino)) destino else null
            } finally {
                c.disconnect()
            }
        }.getOrNull().also { if (it == null) temporal.delete() }
    }

    /** ¿Android ya deja que Foster instale apps? (la 1.ª vez hay que permitirlo en Ajustes). */
    fun puedeInstalar(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun pedirPermisoInstalar(context: Context) {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }
    }

    /** Abre el instalador de Android con la APK bajada. Regresa false si no se pudo. */
    fun instalar(context: Context, apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.archivos", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        true
    }.getOrDefault(false)

    /** Borra la APK de una actualización ya instalada (o vieja). */
    fun limpiar(context: Context) {
        runCatching { archivo(context).delete() }
    }
}
