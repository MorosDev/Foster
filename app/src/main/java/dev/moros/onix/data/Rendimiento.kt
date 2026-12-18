package dev.moros.onix.data

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager

/**
 * Qué tan fuerte es el celular y cuánto conviene trabajar por detrás. Nada de esto cambia cómo se VE Foster:
 * solo cuánto se adelanta de internet y cuánta memoria usan las imágenes.
 */
object Rendimiento {
    /**
     * Celular económico: Android lo marca como de poca RAM, le da a la app poca memoria o tiene ≤ 3 GB en total.
     * En modo ligero: una sola consulta de yt-dlp a la vez y nada se adelanta al abrir (solo lo que pidas).
     */
    @Volatile
    var ligero = false
        private set

    fun iniciar(context: Context) {
        val am = context.getSystemService(ActivityManager::class.java) ?: return
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        ligero = am.isLowRamDevice || am.memoryClass < 192 || info.totalMem <= 3L * 1024 * 1024 * 1024
    }

    /** Cuántas consultas de yt-dlp pueden correr juntas (cada una es un Python entero dentro del celular). */
    fun consultasALaVez(): Int = if (ligero) 1 else 2

    /**
     * ¿Vale la pena adelantar cosas de internet ahora (fotos de artistas, playlists de Explorar, portadas)?
     * Con Wi-Fi o cargando, sí. Con datos y sin cargar, solo en un celular fuerte; en uno económico se espera a que
     * las pidas (abrir Explorar las sigue trayendo).
     */
    fun puedeAdelantar(context: Context): Boolean = !ligero || conWifi(context) || cargando(context)

    fun conWifi(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun cargando(context: Context): Boolean =
        context.getSystemService(BatteryManager::class.java)?.isCharging == true

    /** Memoria para cada caché de imágenes, en KB: un octavo de lo que Android le da a la app (máx. 64 MB). */
    fun kbParaImagenes(): Int = (Runtime.getRuntime().maxMemory() / 1024 / 6).toInt().coerceIn(8 * 1024, 80 * 1024)

    /**
     * Decodifica una imagen ya reducida a [ladoCorto] px en su lado corto (nunca más grande de lo que se dibuja) y
     * la deja lista para la GPU, para que no dé un tirón la primera vez que aparece al deslizar.
     */
    fun decodificar(bytes: ByteArray, ladoCorto: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val corto = minOf(bounds.outWidth, bounds.outHeight)
        if (corto <= 0) return null
        var sample = 1
        while (corto / (sample * 2) >= ladoCorto) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        return ajustar(bmp, ladoCorto)
    }

    /** Si aún sobra bastante, se reduce al tamaño exacto (y se prepara para la GPU). */
    fun ajustar(bmp: Bitmap, ladoCorto: Int): Bitmap {
        val corto = minOf(bmp.width, bmp.height)
        val final = if (corto > ladoCorto * 5 / 4) {
            val f = ladoCorto.toFloat() / corto
            Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true)
                .also { if (it !== bmp) bmp.recycle() }
        } else {
            bmp
        }
        final.prepareToDraw()
        return final
    }
}
