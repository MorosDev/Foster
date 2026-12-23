package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * De qué lista salió lo que suena. Vive fuera de la pantalla y se guarda: la música sigue aunque Android cierre la pantalla
 * o la quites de recientes, y al volver el mix aparecía como si no lo estuvieras oyendo (y darle play lo empezaba de cero).
 */
object OrigenCola {
    /** [clave] = "pl:<id>", "mix:<id>" o null; [nombre] = lo que dice "Sonando desde"; [ids] = las canciones que eran de ahí. */
    data class Origen(val clave: String?, val nombre: String?, val ids: Set<Long>)

    var actual by mutableStateOf<Origen?>(null)
        private set
    private var cargado = false

    private fun prefs(c: Context) = c.getSharedPreferences("origen_cola", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        val p = prefs(c)
        val clave = p.getString("clave", null)
        val nombre = p.getString("nombre", null)
        if (clave == null && nombre == null) return
        actual = Origen(clave, nombre, p.getString("ids", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet())
    }

    fun poner(c: Context, clave: String?, nombre: String?, ids: Collection<Long>) {
        cargado = true
        actual = Origen(clave, nombre, ids.toSet())
        prefs(c).edit().putString("clave", clave).putString("nombre", nombre).putString("ids", ids.joinToString(",")).apply()
    }

    fun olvidar(c: Context) {
        cargado = true
        actual = null
        prefs(c).edit().clear().apply()
    }

    /** ¿Lo que suena es de esta lista? Cuando se acaba y siguen las parecidas, ya no. */
    fun suena(clave: String, cancion: Long?): Boolean = actual.let { it != null && it.clave == clave && cancion != null && cancion in it.ids }

    /** El mix que está en la cola: ese no se cambia mientras lo oyes, aunque ya le toque. */
    val mix: String? get() = actual?.clave?.takeIf { it.startsWith("mix:") }?.removePrefix("mix:")
}
