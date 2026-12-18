package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Canciones de internet a las que les diste corazón: se bajan y, al terminar, quedan en Favoritos (las favoritas solo
 * existen para canciones en el celular). Se guardan por la clave de la recomendación, así sobrevive aunque Foster se
 * cierre mientras baja.
 */
object FavoritasAlBajar {
    private var cargado = false
    val claves = mutableStateOf<Set<String>>(emptySet())

    private fun prefs(c: Context) = c.getSharedPreferences("favoritas_al_bajar", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        claves.value = prefs(c).getStringSet("claves", emptySet()).orEmpty().toSet()
    }

    private fun guardar(c: Context, nuevas: Set<String>) {
        claves.value = nuevas
        prefs(c).edit().putStringSet("claves", nuevas).apply()
    }

    fun poner(c: Context, clave: String) { cargar(c); guardar(c, claves.value + clave) }

    /** Quita la clave; true si estaba (o sea, había que marcarla favorita). */
    fun quitar(c: Context, clave: String): Boolean {
        cargar(c)
        if (clave !in claves.value) return false
        guardar(c, claves.value - clave)
        return true
    }
}
