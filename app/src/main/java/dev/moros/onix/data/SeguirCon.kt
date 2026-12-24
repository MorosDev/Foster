package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Con "Al terminar: seguir", qué canciones agrega Foster. */
enum class SeguirCon(val clave: String) {
    /** Las del mismo mundo, en el orden de su radio. */
    PARECIDAS("parecidas"),
    /** De esas y de las tuyas, las que mejor entran después de la que va. */
    COMBINAN("combinan"),
}

/** Lo que elegiste. Sin elegir, combinan mientras Automix esté prendido: es cuando se nota que una entre bien después de otra. */
object SeguirElegido {
    private val _elegido = MutableStateFlow<SeguirCon?>(null)
    val elegido: StateFlow<SeguirCon?> = _elegido

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("reproductor", Context.MODE_PRIVATE)

    private var cargado = false

    /** Lo lee una sola vez, venga primero la pantalla o el servicio. */
    @Synchronized
    fun cargar(c: Context) {
        if (cargado) return
        cargado = true
        val clave = prefs(c).getString("seguir_con", null)
        _elegido.value = SeguirCon.entries.firstOrNull { it.clave == clave }
    }

    fun poner(c: Context, valor: SeguirCon) {
        _elegido.value = valor
        prefs(c).edit().putString("seguir_con", valor.clave).apply()
    }

    fun de(elegido: SeguirCon?, automix: Boolean): SeguirCon = elegido ?: if (automix) SeguirCon.COMBINAN else SeguirCon.PARECIDAS
}
