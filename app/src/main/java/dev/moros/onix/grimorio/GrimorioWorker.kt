package dev.moros.onix.grimorio

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Arma la página del día a las 5:00 aunque no abras Foster (Android puede retrasarla un poco). */
class GrimorioWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { Grimorio.asegurar(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val NOMBRE = "grimorio-diario"

        /** Se programa al abrir Foster; si ya estaba, se actualiza (UPDATE: conserva su horario y toma las condiciones nuevas). */
        fun programar(context: Context) {
            val ahora = LocalDateTime.now()
            var proxima = ahora.toLocalDate().atTime(Grimorio.HORA_DE_PAGINA).plusMinutes(5)
            if (!proxima.isAfter(ahora)) proxima = proxima.plusDays(1)
            val espera = Duration.between(ahora, proxima).toMinutes()
            // Con internet: así la página trae sus "por descubrir" (si no hay red a las 5:05, espera a que la haya).
            val pedido = PeriodicWorkRequestBuilder<GrimorioWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(espera, TimeUnit.MINUTES)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.UPDATE, pedido)
            }
        }
    }
}
