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

    /**
     * La canción que pusiste suelta (de una búsqueda, de un link) sin tocar tu cola. Aunque también sea de la lista de la cola, esta vez no
     * suena desde ahí. Se olvida al pasar a otra ([alEmpezar]).
     */
    var suelta by mutableStateOf<Long?>(null)
        private set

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
        suelta = null
        actual = Origen(clave, nombre, ids.toSet())
        prefs(c).edit().putString("clave", clave).putString("nombre", nombre).putString("ids", ids.joinToString(",")).apply()
    }

    fun olvidar(c: Context) {
        cargado = true
        suelta = null
        actual = null
        prefs(c).edit().clear().apply()
    }

    /** ¿Lo que suena es de esta lista? Cuando se acaba y siguen las parecidas, ya no. */
    fun suena(clave: String, cancion: Long?): Boolean = cancion != null && de(cancion)?.clave == clave

    /** De dónde viene [cancion] si suena ahora: la lista de la cola, o null si no es de ahí o la pusiste suelta. */
    fun de(cancion: Long): Origen? = actual?.takeIf { cancion in it.ids && cancion != suelta }

    fun alProbar(cancion: Long) { suelta = cancion }

    fun alEmpezar(cancion: Long?) { if (cancion != suelta) suelta = null }

    @androidx.annotation.VisibleForTesting
    internal fun ponerParaPruebas(o: Origen?) {
        suelta = null
        actual = o
    }

    /** Lo de antes, tal cual (Rolo: "Regresar a lo de antes"). */
    fun volver(c: Context, o: Origen?) = if (o == null) olvidar(c) else poner(c, o.clave, o.nombre, o.ids)

    /** El mix que está en la cola: ese no se cambia mientras lo oyes, aunque ya le toque. */
    val mix: String? get() = actual?.clave?.takeIf { it.startsWith("mix:") }?.removePrefix("mix:")
}
