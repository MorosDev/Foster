package dev.moros.onix.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moros.onix.theme.SeccionInicio.ACCESOS
import dev.moros.onix.theme.SeccionInicio.ANIO
import dev.moros.onix.theme.SeccionInicio.EPOCAS
import dev.moros.onix.theme.SeccionInicio.ESTRENOS
import dev.moros.onix.theme.SeccionInicio.FRANJA
import dev.moros.onix.theme.SeccionInicio.MES
import dev.moros.onix.theme.SeccionInicio.MIXES
import dev.moros.onix.theme.SeccionInicio.NUEVO
import dev.moros.onix.theme.SeccionInicio.OLVIDADAS
import dev.moros.onix.theme.SeccionInicio.PORQUE
import dev.moros.onix.theme.SeccionInicio.ROLO
import dev.moros.onix.theme.SeccionInicio.SEGUIDOS
import dev.moros.onix.theme.SeccionInicio.SEMANA
import dev.moros.onix.theme.SeccionInicio.VOLVER

/** Las secciones del Inicio que van debajo de «Para ti, hoy». */
enum class SeccionInicio { ACCESOS, ROLO, MIXES, FRANJA, VOLVER, PORQUE, SEMANA, NUEVO, ESTRENOS, EPOCAS, ANIO, MES, OLVIDADAS, SEGUIDOS }

/**
 * Quién dibuja el Inicio de Foster: cómo se ven las de hoy, los accesos, los mixes, «Hace un año» y tus artistas, y en qué orden van las
 * secciones. Lo que hay adentro es lo mismo en todos. Disco trae el suyo.
 */
enum class CaraInicio(val clave: String, val nombre: String, val corto: String, val orden: List<SeccionInicio>) {
    TOCADISCOS(
        "tocadiscos", "Tocadiscos", "Lo de hoy en discos, y el de enfrente gira",
        SeccionInicio.entries,
    ),
    /** La foto de orilla a orilla, que se deshace en su propio color. */
    SANGRE(
        "sangre", "A sangre", "La foto llega a las orillas y su color pinta todo",
        listOf(ACCESOS, MIXES, FRANJA, ANIO, ROLO, VOLVER, PORQUE, SEMANA, NUEVO, ESTRENOS, EPOCAS, MES, OLVIDADAS, SEGUIDOS),
    ),
    /** La foto es el fondo de la pantalla; al bajar se queda atrás, desenfocada. */
    FOTO(
        "foto", "Foto completa", "La canción de hoy llena la pantalla",
        listOf(ACCESOS, MIXES, ESTRENOS, FRANJA, ANIO, PORQUE, SEGUIDOS, ROLO, SEMANA, VOLVER, NUEVO, EPOCAS, MES, OLVIDADAS),
    ),
    /** Paradas en fila, con su reflejo. */
    PASILLO(
        "pasillo", "Pasillo", "Las de hoy en fila, con su reflejo",
        listOf(ACCESOS, MIXES, FRANJA, ROLO, VOLVER, PORQUE, ANIO, SEMANA, NUEVO, ESTRENOS, EPOCAS, MES, OLVIDADAS, SEGUIDOS),
    ),
    /** Una pared con el color de la portada. */
    GALERIA(
        "galeria", "Galería", "Cuadros en una pared, con mucho aire",
        listOf(MIXES, ACCESOS, ANIO, FRANJA, PORQUE, SEGUIDOS, SEMANA, ROLO, VOLVER, NUEVO, ESTRENOS, EPOCAS, MES, OLVIDADAS),
    ),
    /** Las de hoy en renglones. */
    LISTA(
        "lista", "Con la lista", "Lo de hoy de un vistazo: tocas una y suena",
        listOf(MIXES, ACCESOS, ROLO, VOLVER, PORQUE, ANIO, ESTRENOS, SEMANA, FRANJA, NUEVO, EPOCAS, MES, OLVIDADAS, SEGUIDOS),
    ),
    /** Las diez y el Grimorio, pegados. */
    MURO(
        "muro", "Muro", "Todas las de hoy pegadas, de orilla a orilla",
        listOf(ACCESOS, MIXES, FRANJA, ANIO, ROLO, VOLVER, PORQUE, SEGUIDOS, SEMANA, NUEVO, ESTRENOS, EPOCAS, MES, OLVIDADAS),
    ),
    ;

    companion object {
        /** La que trae la app si nadie ha escogido otra. */
        val DE_FABRICA = TOCADISCOS

        fun de(clave: String?): CaraInicio = entries.firstOrNull { it.clave == clave } ?: DE_FABRICA
    }
}

object InicioElegido {
    private const val PREFS = "apariencia"
    private const val CLAVE = "inicio_estilo"

    /** Estado de Compose: el Inicio ya está distinto cuando regresas de Ajustes. */
    var cara by mutableStateOf(CaraInicio.DE_FABRICA)
        private set

    fun iniciar(context: Context) {
        cara = CaraInicio.de(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLAVE, null))
    }

    fun elegir(context: Context, c: CaraInicio) {
        cara = c
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, c.clave).apply()
    }
}
