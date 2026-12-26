package dev.moros.onix.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Qué diseños salen en el ⋮ del reproductor. En Ajustes están todos; aquí solo los que la persona quiere a la mano, para que la fila no
 * crezca con cada diseño nuevo. El que está puesto sale aunque no esté marcado: si no, no se vería cuál es.
 */
class AccesosRapidos(private val clave: String, private val deFabrica: List<String>) {
    private var elegidos by mutableStateOf(deFabrica.toSet())

    fun iniciar(context: Context) {
        elegidos = prefs(context).getString(clave, null)?.split(',')?.filter { it.isNotEmpty() }?.toSet() ?: deFabrica.toSet()
    }

    fun tiene(cual: String): Boolean = cual in elegidos

    fun cambiar(context: Context, cual: String) {
        elegidos = if (cual in elegidos) elegidos - cual else elegidos + cual
        prefs(context).edit().putString(clave, elegidos.joinToString(",")).apply()
    }

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("apariencia", Context.MODE_PRIVATE)

        // Escritos uno por uno: un diseño nuevo nace solo en Ajustes, sin meterse en la fila de nadie.
        val reproductores = AccesosRapidos("accesos_reproductor", listOf("clasico", "sangre", "foto", "pasillo", "galeria", "cola"))
        val letras = AccesosRapidos("accesos_letra", listOf("DETRAS", "VAHO", "RETRATO", "ACORDEON"))

        fun iniciar(context: Context) {
            reproductores.iniciar(context)
            letras.iniciar(context)
        }
    }
}
