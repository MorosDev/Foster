package dev.moros.onix.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Quién dibuja el reproductor grande de Foster. Cambia dónde va cada cosa, no lo que hace: la cola, la letra, los avisos y los
 * gestos son los mismos en todos. Disco, Rolo y el Grimorio traen el suyo.
 */
enum class EstiloRepro(val clave: String, val nombre: String, val corto: String) {
    CLASICO("clasico", "Clásico", "La portada en su marco y las herramientas a la mano"),
    /** La foto de orilla a orilla, que se deshace en su propio color. */
    SANGRE("sangre", "A sangre", "La foto llega a las orillas y se deshace en su color"),
    /** La foto ocupa la pantalla; al tocarla se queda sola. */
    FOTO("foto", "Foto completa", "La portada llena la pantalla. Tócala y se queda sola"),
    /** La que sonó y la que sigue, a los lados. */
    PASILLO("pasillo", "Pasillo", "La que sonó y la que sigue, a los lados"),
    /** Sobre un papel claro del color de la portada. */
    GALERIA("galeria", "Galería", "Un cuadro en una pared clara, con mucho aire"),
    /** La portada chica y lo que sigue siempre a la vista. */
    COLA("cola", "Con la cola", "Lo que sigue, siempre a la vista"),
    ;

    /** Lo escrito va encima de una foto: letras claras en cualquier tema, porque con tinta oscura se perderían. */
    val sobreFoto get() = this == SANGRE || this == FOTO

    companion object {
        /** El que trae la app si nadie ha escogido otro. */
        val DE_FABRICA = CLASICO

        fun de(clave: String?): EstiloRepro = entries.firstOrNull { it.clave == clave } ?: DE_FABRICA
    }
}

object ReproductorElegido {
    private const val PREFS = "apariencia"
    private const val CLAVE = "reproductor_estilo"

    /** Estado de Compose: al cambiarlo en el ⋮, el que está atrás cambia al momento. */
    var estilo by mutableStateOf(EstiloRepro.DE_FABRICA)
        private set

    fun iniciar(context: Context) {
        estilo = EstiloRepro.de(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLAVE, null))
    }

    fun elegir(context: Context, e: EstiloRepro) {
        estilo = e
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, e.clave).apply()
    }
}
