package dev.moros.onix.data

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Si Foster se cierra sola (un error que nadie atrapó), antes de cerrarse guarda qué pasó en `filesDir/ultimo-fallo.txt`.
 * Se ve en Ajustes avanzados → "Último cierre inesperado", con botón para copiarlo y mandárselo a Claude.
 * Solo se guarda en el celular; no se manda a ningún lado.
 */
object Fallos {
    private fun archivo(context: Context) = File(context.filesDir, "ultimo-fallo.txt")

    fun instalar(context: Context, version: String) {
        val app = context.applicationContext
        val previo = Thread.getDefaultUncaughtExceptionHandler()
        if (previo is Guardian) return
        Thread.setDefaultUncaughtExceptionHandler(Guardian(app, version, previo))
    }

    private class Guardian(
        val context: Context,
        val version: String,
        val previo: Thread.UncaughtExceptionHandler?,
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching {
                val traza = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()
                val fecha = SimpleDateFormat("d MMM yyyy, HH:mm:ss", Locale("es", "MX")).format(Date())
                archivo(context).writeText("$fecha · $version · hilo ${t.name}\n$traza".take(12_000))
            }
            previo?.uncaughtException(t, e)
        }
    }

    /** El último cierre inesperado (null = ninguno). */
    fun ultimo(context: Context): String? = runCatching { archivo(context).takeIf { it.exists() }?.readText() }.getOrNull()

    /** Cuándo fue el último cierre inesperado (null = ninguno). */
    fun cuando(context: Context): Long? = runCatching { archivo(context).takeIf { it.exists() }?.lastModified() }.getOrNull()

    /** Cuándo se instaló o actualizó Foster por última vez (0 si no se sabe). */
    fun actualizada(context: Context): Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)

    fun borrar(context: Context) {
        runCatching { archivo(context).delete() }
    }
}
