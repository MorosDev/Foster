package dev.moros.onix.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Cómo se ve lo de abajo: las tres pestañas y cómo se llevan con el mini reproductor. Abiertas, todas miden lo mismo. */
enum class EstiloBarra(val clave: String, val nombre: String, val corto: String) {
    /** La canción y las pestañas en un bloque que flota; al bajar la lista se aprieta a un solo renglón. */
    CAPSULA("capsula", "Cápsula", "Flota, y al bajar en la lista se encoge"),
    /** Sin caja: los íconos directo sobre la pantalla, que se va apagando hacia abajo. */
    FUNDIDA("fundida", "Fundida", "Sin caja, sobre la pantalla"),
    /** La canción y las pestañas en un solo bloque del color de la portada. */
    UNA_PIEZA("una_pieza", "Una sola pieza", "Todo junto, del color de la canción"),
    /** Solo los nombres, con la letra de los títulos y una raya. */
    PALABRAS("palabras", "Palabras", "Solo los nombres"),
    /** La pantalla baja hasta la pestaña donde estás, como la ceja de una carpeta. */
    CARPETA("carpeta", "Carpeta", "La pantalla baja a tu pestaña"),
    ;

    companion object {
        /** La que trae la app si nadie ha escogido otra. */
        val DE_FABRICA = CAPSULA

        fun de(clave: String?): EstiloBarra = entries.firstOrNull { it.clave == clave } ?: DE_FABRICA
    }
}

object BarraElegida {
    private const val PREFS = "apariencia"
    private const val CLAVE = "barra_abajo"

    /** Estado de Compose: al cambiarla en Ajustes, la de atrás cambia al momento. */
    var estilo by mutableStateOf(EstiloBarra.DE_FABRICA)
        private set

    fun iniciar(context: Context) {
        estilo = EstiloBarra.de(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLAVE, null))
    }

    fun elegir(context: Context, e: EstiloBarra) {
        estilo = e
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, e.clave).apply()
    }
}
