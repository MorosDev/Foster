package dev.moros.onix.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Modo ligero: lo que se mueve todo el tiempo (discos que giran, barritas, luces que respiran, filas que desfilan, la
 * letra borrosa) se queda quieto o se simplifica. Se prende solo con el ahorro de batería, con "quitar animaciones" de
 * Android o en un celular con poca memoria; también se puede dejar siempre prendido o siempre apagado.
 *
 * Es aparte de [Rendimiento.ligero], que solo cambia el trabajo de fondo (internet, memoria de imágenes) y no cómo se
 * ve; aquí se usa como la señal de "celular modesto".
 */
object ModoLigero {
    private const val PREFS = "apariencia"
    private const val CLAVE = "modo_ligero"

    enum class Preferencia(val clave: String, val nombre: String) {
        AUTO("auto", "Automático"),
        SIEMPRE("siempre", "Siempre"),
        NUNCA("nunca", "Nunca");

        companion object {
            fun de(clave: String?) = entries.firstOrNull { it.clave == clave } ?: AUTO
        }
    }

    /** Por qué está prendido (se enseña en Ajustes). */
    enum class Motivo(val texto: String) {
        ELEGIDO("Lo dejaste siempre prendido."),
        AHORRO("Está prendido porque el ahorro de batería del celular está activo."),
        SIN_ANIMACIONES("Está prendido porque Android tiene quitadas las animaciones."),
        MODESTO("Está prendido porque tu celular tiene poca memoria."),
    }

    /** null = apagado. El ahorro de batería manda sobre lo demás: es lo que cambia a cada rato. */
    internal fun decidir(pref: Preferencia, ahorro: Boolean, sinAnimaciones: Boolean, modesto: Boolean): Motivo? = when (pref) {
        Preferencia.NUNCA -> null
        Preferencia.SIEMPRE -> Motivo.ELEGIDO
        Preferencia.AUTO -> when {
            ahorro -> Motivo.AHORRO
            sinAnimaciones -> Motivo.SIN_ANIMACIONES
            modesto -> Motivo.MODESTO
            else -> null
        }
    }

    /** Estado de Compose: al cambiar (p. ej. se prende el ahorro de batería) todo lo que se mueve cambia al momento. */
    var preferencia by mutableStateOf(Preferencia.AUTO)
        private set
    var motivo by mutableStateOf<Motivo?>(null)
        private set
    val activo: Boolean get() = motivo != null

    private var ahorro = false
    private var sinAnimaciones = false
    private var modesto = false
    private var iniciado = false

    fun iniciar(context: Context) {
        val app = context.applicationContext
        preferencia = Preferencia.de(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLAVE, null))
        modesto = Rendimiento.ligero
        leerSistema(app)
        if (!iniciado) {
            iniciado = true
            // Vive lo que viva el proceso: no hace falta quitarlos.
            androidx.core.content.ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) = leerSistema(app)
            }, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
            app.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = leerSistema(app)
                },
            )
        }
    }

    fun elegir(context: Context, p: Preferencia) {
        preferencia = p
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, p.clave).apply()
        recalcular()
    }

    private fun leerSistema(context: Context) {
        ahorro = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        sinAnimaciones = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
        recalcular()
    }

    private fun recalcular() {
        motivo = decidir(preferencia, ahorro, sinAnimaciones, modesto)
    }
}
