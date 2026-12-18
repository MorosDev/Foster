package dev.moros.onix.playback

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Registro de por qué se pausó la música (Ajustes avanzados → ÚLTIMAS PAUSAS): para saber si fue otra app, los
 * audífonos, el temporizador, un fallo de internet o que Android cerró Foster. Se guardan las últimas [MAXIMO].
 */
object Pausas {
    data class Pausa(val cuando: Long, val motivo: String)

    private const val MAXIMO = 15

    /** Motivo que pone el propio Foster justo antes de pausar (p. ej. el temporizador). */
    @Volatile var siguiente: String? = null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("pausas", Context.MODE_PRIVATE)

    fun anotar(context: Context, motivo: String) = synchronized(this) {
        val p = prefs(context)
        val arr = runCatching { JSONArray(p.getString("lista", "[]")) }.getOrDefault(JSONArray())
        val nueva = JSONArray().put(JSONObject().put("t", System.currentTimeMillis()).put("m", motivo))
        for (i in 0 until minOf(arr.length(), MAXIMO - 1)) nueva.put(arr.get(i))
        p.edit().putString("lista", nueva.toString()).apply()
    }

    /** De la más reciente a la más vieja. */
    fun lista(context: Context): List<Pausa> = runCatching {
        val arr = JSONArray(prefs(context).getString("lista", "[]"))
        (0 until arr.length()).map { i -> arr.getJSONObject(i).let { Pausa(it.getLong("t"), it.getString("m")) } }
    }.getOrDefault(emptyList())

    /** ¿Estaba sonando? Si al arrancar el servicio sigue en true, Android cerró Foster mientras sonaba. */
    fun sonando(context: Context, valor: Boolean) = prefs(context).edit().putBoolean("sonando", valor).apply()
    fun estabaSonando(context: Context) = prefs(context).getBoolean("sonando", false)

    fun motivo(razon: Int): String = when (razon) {
        androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "La pausaste tú (app, notificación o audífonos)"
        androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "Otra app pidió el audio"
        androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "Se desconectaron los audífonos"
        androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "Se pausó desde otro dispositivo"
        androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "Terminó la canción"
        else -> "Otro motivo ($razon)"
    }
}
