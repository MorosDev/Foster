package dev.moros.onix.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.moros.onix.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Mantiene vivas las descargas con una notificación ("Descargando · canción 3 de 12").
 * Así Android no las corta aunque cierres Foster o bloquees el celular. Al terminar avisa
 * cuántas canciones quedaron y se quita sola.
 */
class DescargaService : Service() {

    companion object {
        private const val CANAL = "descargas"
        private const val ID_PROGRESO = 41
        private const val ID_FINAL = 42
        private const val CANCELAR = "dev.moros.onix.CANCELAR_DESCARGAS"

        fun iniciar(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DescargaService::class.java)) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** Descargas que pasaron por esta notificación (para el resumen final). */
    private val vistas = mutableSetOf<String>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CANAL, "Descargas", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Progreso de las canciones que bajas con Foster"
                    setShowBadge(false)
                },
            )
        }
        val tipo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, ID_PROGRESO, notificacion("Preparando descarga…", "", 0f, true), tipo)

        scope.launch {
            Descargador.descargas.collect { lista ->
                val activas = lista.filter { it.activa }
                vistas += activas.map { it.id }
                if (activas.isEmpty()) {
                    terminar(lista)
                } else {
                    val actual = activas.firstOrNull { it.estado != EstadoDescarga.EN_COLA } ?: activas.first()
                    val enEspera = activas.size - 1
                    val texto = actual.detalle + if (enEspera > 0) " · $enEspera en espera" else ""
                    manager.notify(ID_PROGRESO, notificacion(actual.titulo, texto, actual.progreso, actual.progreso <= 0f))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCELAR) {
            Descargador.descargas.value.filter { it.activa }.forEach { Descargador.cancelar(it.id) }
        }
        return START_NOT_STICKY
    }

    private fun abrirApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notificacion(titulo: String, texto: String, progreso: Float, indeterminado: Boolean): Notification {
        val cancelar = PendingIntent.getService(
            this, 1, Intent(this, DescargaService::class.java).setAction(CANCELAR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setProgress(100, (progreso * 100).toInt(), indeterminado)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(abrirApp())
            .addAction(0, "Cancelar", cancelar)
            .build()
    }

    private fun terminar(lista: List<Descarga>) {
        val mias = lista.filter { it.id in vistas }
        val canciones = mias.filter { it.estado == EstadoDescarga.LISTA }.sumOf { it.guardadas }
        val errores = mias.count { it.estado == EstadoDescarga.ERROR }
        if (canciones > 0 || errores > 0) {
            val titulo = when {
                canciones == 1 -> "1 canción lista"
                canciones > 1 -> "$canciones canciones listas"
                else -> "No se pudo descargar"
            }
            val destinos = mias.filter { it.estado == EstadoDescarga.LISTA }.map { nombreDeCarpeta(it.destino) }.distinct()
            val texto = listOfNotNull(
                destinos.takeIf { it.isNotEmpty() }?.joinToString(", ")?.let { "En $it" },
                errores.takeIf { it > 0 }?.let { if (it == 1) "1 con error" else "$it con error" },
            ).joinToString(" · ")
            val final = NotificationCompat.Builder(this, CANAL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setAutoCancel(true)
                .setContentIntent(abrirApp())
                .build()
            runCatching { getSystemService(NotificationManager::class.java).notify(ID_FINAL, final) }
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
