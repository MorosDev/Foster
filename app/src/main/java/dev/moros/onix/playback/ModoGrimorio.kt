package dev.moros.onix.playback

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Suena una página del Grimorio. Lo comparten la app y el servicio (mismo proceso):
 *  - La app lo enciende al poner una página y lo apaga al poner cualquier otra cosa.
 *  - Mientras está encendido, el servicio NO agrega parecidas ni repite: solo suenan las canciones de la página,
 *    y el SERVICIO cuenta las escuchadas (30 s sonados de cada una), aunque la pantalla esté apagada o la app cerrada.
 *  - Al acabarse la página, el servicio lo apaga y todo vuelve a lo normal (mini, reproductor, al terminar la cola).
 * Se guarda en el celular: si Android cierra Foster y la cola vuelve, sigue siendo la página.
 */
object ModoGrimorio {
    private val _fecha = MutableStateFlow<String?>(null)
    /** Fecha (yyyy-MM-dd) de la página que suena, o null. */
    val fecha: StateFlow<String?> = _fecha

    private var prefs: SharedPreferences? = null

    val activo: Boolean get() = _fecha.value != null

    /** Lee lo guardado (una vez por proceso; lo llaman MainActivity y el servicio). */
    fun iniciar(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("modo_grimorio", Context.MODE_PRIVATE)
        prefs = p
        if (_fecha.value == null) _fecha.value = p.getString("fecha", null)
    }

    fun empezar(fecha: String) {
        _fecha.value = fecha
        prefs?.edit()?.putString("fecha", fecha)?.apply()
    }

    fun terminar() {
        _fecha.value = null
        prefs?.edit()?.remove("fecha")?.apply()
    }
}
