package dev.moros.onix.playback

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.moros.onix.data.Letras
import dev.moros.onix.data.MusicLibrary
import dev.moros.onix.data.PlaylistStore
import dev.moros.onix.data.Song
import dev.moros.onix.data.resolverCanciones
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Cuándo empiezan y cuándo dejan de cantar, según su letra con tiempos. */
internal suspend fun vozDeCancion(context: Context, song: Song, duracionMs: Long): PuntosDj.Voz? = withContext(Dispatchers.IO) {
    val dura = duracionMs.takeIf { it > 0 } ?: song.durationMs.takeIf { it > 0 } ?: runCatching {
        MediaMetadataRetriever().run {
            try {
                setDataSource(context, song.uri)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            } finally { release() }
        }
    }.getOrNull() ?: return@withContext null
    Letras.conTiempos(context, song.copy(durationMs = dura))?.let { PuntosDj.vozDe(it, dura) }
}

/**
 * Se aprende las playlists con Modo DJ mientras el celular está CARGANDO, para que ordenar no dependa de haberlas oído
 * completas. Solo archivos del celular: oír una de internet pide bajarla, y eso gasta datos y pedidos a YouTube.
 *
 * Mide lo mismo que Automix y lo deja guardado: esas canciones ya no se analizan al sonar. Si desconectas el cable, Android
 * lo detiene y sigue donde iba la próxima vez.
 */
class AnalistaDj(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        if (pendientes(c).isEmpty()) return@withContext Result.success()
        FichasDj.iniciar(c)
        val vence = SystemClock.elapsedRealtime() + TURNO_MS
        val biblioteca = MusicLibrary.load(c)
        val porId = biblioteca.associateBy { it.id }
        val porCarpeta = biblioteca.groupBy { it.carpeta }
        val guardadas = PlaylistStore.get(c).listas().associateBy { it.id }
        try {
            // Se vuelve a leer en cada vuelta: puedes prender el modo en otra playlist a medio trabajo.
            while (true) {
                val id = pendientes(c).firstOrNull() ?: break
                val faltan = guardadas[id]?.let { resolverCanciones(it, porId, porCarpeta) }.orEmpty().filter { leFalta(it) }
                for (s in faltan) {
                    // Android corta estos trabajos a los 10 minutos: mejor irse antes y pedir otro turno.
                    if (SystemClock.elapsedRealtime() > vence) return@withContext Result.retry()
                    aprender(c, s)
                    delay(RESPIRO_MS)
                }
                quitar(c, id)
            }
        } finally {
            FichasDj.guardar()
        }
        Result.success()
    }

    private suspend fun aprender(c: Context, s: Song) {
        val uri = s.uri.toString()
        try {
            val voz = withTimeoutOrNull(8_000L) { vozDeCancion(c, s, s.durationMs) }
            val inicio = AnalisisColaAutomix.medirInicio(c, s.uri, ampliar = true, armonia = true, vozMs = voz?.desdeMs, fondo = true)
            val final = AnalisisColaAutomix.medirFinal(c, s.uri, s.durationMs, ampliar = true, armonia = true, vozMs = voz?.hastaMs, fondo = true)
            if (inicio?.fallo != null || final.fallo != null) FichasDj.anotar(c, uri, fallo = true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Un archivo dañado no detiene a los demás, ni se intenta para siempre.
            FichasDj.anotar(c, uri, fallo = true)
        }
    }

    companion object {
        private const val NOMBRE = "analista-dj"
        private const val TURNO_MS = 8 * 60_000L
        /** Entre canción y canción, para no calentar un celular que ya se está calentando por cargar. */
        private const val RESPIRO_MS = 1_500L
        private const val MIN_MS = 40_000L

        private fun prefs(c: Context) = c.getSharedPreferences("modo_dj", Context.MODE_PRIVATE)
        private fun pendientes(c: Context) = prefs(c).getStringSet("por_aprender", emptySet()).orEmpty().sorted()
        @Synchronized
        private fun quitar(c: Context, id: String) = prefs(c).edit().putStringSet("por_aprender", pendientes(c).toSet() - id).apply()

        internal fun leFalta(s: Song): Boolean {
            if (s.id <= 0 || s.durationMs < MIN_MS) return false
            val f = FichasDj.de(s.uri.toString()) ?: return true
            return !f.completa && f.fallas < 2
        }

        /** Que se aprenda esta playlist en cuanto el celular esté cargando (o ya, si lo está). */
        @Synchronized
        fun aprender(context: Context, playlist: String) {
            val c = context.applicationContext
            prefs(c).edit().putStringSet("por_aprender", pendientes(c).toSet() + playlist).apply()
            val pedido = OneTimeWorkRequestBuilder<AnalistaDj>()
                .setConstraints(Constraints.Builder().setRequiresCharging(true).setRequiresStorageNotLow(true).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .build()
            // KEEP: si ya va a la mitad de otra playlist, no se empieza de nuevo; esta espera su turno en la lista.
            runCatching { WorkManager.getInstance(c).enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.KEEP, pedido) }
        }
    }
}
