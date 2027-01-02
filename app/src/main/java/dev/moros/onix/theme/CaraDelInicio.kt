package dev.moros.onix.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moros.onix.theme.SeccionInicio.ACCESOS
import dev.moros.onix.theme.SeccionInicio.ANIO
import dev.moros.onix.theme.SeccionInicio.DISCO_COMPLETO
import dev.moros.onix.theme.SeccionInicio.EPOCAS
import dev.moros.onix.theme.SeccionInicio.ESTRENOS
import dev.moros.onix.theme.SeccionInicio.FRANJA
import dev.moros.onix.theme.SeccionInicio.JUEGO
import dev.moros.onix.theme.SeccionInicio.MAS_DE
import dev.moros.onix.theme.SeccionInicio.MIXES
import dev.moros.onix.theme.SeccionInicio.NUEVO
import dev.moros.onix.theme.SeccionInicio.OLVIDADAS
import dev.moros.onix.theme.SeccionInicio.PAREJA
import dev.moros.onix.theme.SeccionInicio.PORQUE
import dev.moros.onix.theme.SeccionInicio.PORQUE_2
import dev.moros.onix.theme.SeccionInicio.PORQUE_3
import dev.moros.onix.theme.SeccionInicio.PORQUE_4
import dev.moros.onix.theme.SeccionInicio.ROLO
import dev.moros.onix.theme.SeccionInicio.SEGUIDOS
import dev.moros.onix.theme.SeccionInicio.SEMANA
import dev.moros.onix.theme.SeccionInicio.VERSO
import dev.moros.onix.theme.SeccionInicio.VOLVER

/** Las secciones del Inicio que van debajo de «Para ti, hoy». Las [PORQUE] son de un artista cada una: van separadas, para que no se sienta una sola muy larga. */
enum class SeccionInicio {
    ACCESOS, ROLO, MIXES, FRANJA, VERSO, VOLVER, JUEGO, PORQUE, PAREJA, SEMANA, NUEVO, ESTRENOS, PORQUE_2, DISCO_COMPLETO, EPOCAS, ANIO, PORQUE_3, MAS_DE, OLVIDADAS, SEGUIDOS, PORQUE_4;

    /** Cuál de los artistas le toca a esta. null = no es de esas. */
    val cualPorque: Int? get() = when (this) { PORQUE -> 0; PORQUE_2 -> 1; PORQUE_3 -> 2; PORQUE_4 -> 3; else -> null }
}

/** Las secciones en los Inicios que las llevan en una hoja del color de la portada. */
private val EN_HOJA = listOf(
    ACCESOS, VERSO, FRANJA, JUEGO, MIXES, PAREJA, ROLO, SEMANA, PORQUE, ESTRENOS, MAS_DE, DISCO_COMPLETO, PORQUE_2, OLVIDADAS, SEGUIDOS, VOLVER, NUEVO, PORQUE_3, ANIO, EPOCAS, PORQUE_4,
)

/**
 * Quién dibuja el Inicio de Foster: cómo se ven las de hoy, los accesos, los mixes, «Hace un año» y tus artistas, y en qué orden van las
 * secciones. Lo que hay adentro es lo mismo en todos. Disco trae el suyo.
 */
enum class CaraInicio(
    val clave: String, val nombre: String, val corto: String, val orden: List<SeccionInicio>,
    /** Lo de abajo va en una hoja con el tono de la portada de enfrente. */
    val conHoja: Boolean = false,
    /** Saca de su portada a quien canta. La portada que no se deja recortar limpia sale completa. */
    val recorta: Boolean = false,
) {
    /** Todas las de hoy en tiras, como una persiana: la que se toca se abre y las demás se cierran. */
    RENDIJAS("rendijas", "Rendijas", "Todas las de hoy a la vista: tocas una y se abre", EN_HOJA, conHoja = true),
    /** Quien canta, recortado y parado delante del título. */
    FRENTE("frente", "Al frente", "Quien canta, delante del título, como en un cartel", EN_HOJA, conHoja = true, recorta = true),
    /** Los de hoy juntos; al deslizar, el que sigue da un paso al frente. */
    GRUPO("grupo", "El grupo", "Los que suenan hoy, juntos como en una foto", EN_HOJA, conHoja = true, recorta = true),
    /** Una tarjeta baja de la que sale quien canta: lo de abajo queda a la mano. */
    ASOMA("asoma", "Se asoma", "Una tarjeta chica de la que sale quien canta", EN_HOJA, conHoja = true, recorta = true),
    /** Las portadas apiladas: se avienta la de encima. */
    MAZO("mazo", "Mazo", "Las de hoy apiladas: avientas una y sube la otra", EN_HOJA, conHoja = true),
    /** Un disco que se sale por la orilla y, encima, una hoja con lo demás; todo con el tono de su portada. */
    TOCADISCOS("tocadiscos", "Tocadiscos", "Lo de hoy en un disco, y su color pinta todo", EN_HOJA, conHoja = true),
    /** La foto de orilla a orilla, que se deshace en su propio color. */
    SANGRE(
        "sangre", "A sangre", "La foto llega a las orillas y su color pinta todo",
        listOf(ACCESOS, MIXES, VERSO, FRANJA, JUEGO, ANIO, ROLO, VOLVER, PORQUE, PAREJA, SEMANA, NUEVO, PORQUE_2, ESTRENOS, DISCO_COMPLETO, EPOCAS, PORQUE_3, MAS_DE, OLVIDADAS, SEGUIDOS, PORQUE_4),
    ),
    /** La foto es el fondo de la pantalla; al bajar se queda atrás, desenfocada. */
    FOTO(
        "foto", "Foto completa", "La canción de hoy llena la pantalla",
        listOf(ACCESOS, MIXES, VERSO, ESTRENOS, FRANJA, JUEGO, ANIO, PORQUE, PAREJA, SEGUIDOS, ROLO, PORQUE_2, SEMANA, VOLVER, DISCO_COMPLETO, NUEVO, PORQUE_3, EPOCAS, MAS_DE, OLVIDADAS, PORQUE_4),
    ),
    /** Paradas en fila, con su reflejo. */
    PASILLO(
        "pasillo", "Pasillo", "Las de hoy en fila, con su reflejo",
        listOf(ACCESOS, MIXES, VERSO, FRANJA, ROLO, VOLVER, JUEGO, PORQUE, PAREJA, ANIO, SEMANA, PORQUE_2, NUEVO, ESTRENOS, DISCO_COMPLETO, EPOCAS, PORQUE_3, MAS_DE, OLVIDADAS, SEGUIDOS, PORQUE_4),
    ),
    /** Una pared con el color de la portada. */
    GALERIA(
        "galeria", "Galería", "Cuadros en una pared, con mucho aire",
        listOf(MIXES, ACCESOS, VERSO, ANIO, FRANJA, JUEGO, PORQUE, PAREJA, SEGUIDOS, SEMANA, PORQUE_2, ROLO, VOLVER, DISCO_COMPLETO, NUEVO, PORQUE_3, ESTRENOS, EPOCAS, MAS_DE, OLVIDADAS, PORQUE_4),
    ),
    /** Las de hoy en renglones. */
    LISTA(
        "lista", "Con la lista", "Lo de hoy de un vistazo: tocas una y suena",
        listOf(MIXES, ACCESOS, VERSO, ROLO, VOLVER, JUEGO, PORQUE, PAREJA, ANIO, ESTRENOS, PORQUE_2, SEMANA, FRANJA, DISCO_COMPLETO, NUEVO, PORQUE_3, EPOCAS, MAS_DE, OLVIDADAS, SEGUIDOS, PORQUE_4),
    ),
    /** Las diez y el Grimorio, pegados. */
    MURO(
        "muro", "Muro", "Todas las de hoy pegadas, de orilla a orilla",
        listOf(ACCESOS, MIXES, VERSO, FRANJA, JUEGO, ANIO, ROLO, VOLVER, PORQUE, PAREJA, SEGUIDOS, SEMANA, PORQUE_2, NUEVO, ESTRENOS, DISCO_COMPLETO, EPOCAS, PORQUE_3, MAS_DE, OLVIDADAS, PORQUE_4),
    ),
    /** El tema Disco: dibuja lo suyo y no se escoge aquí. */
    DISCO("disco", "Disco", "El del tema Disco", SeccionInicio.entries),
    ;

    companion object {
        /** Las que se pueden escoger. */
        val deFoster: List<CaraInicio> = entries - DISCO

        /** La que trae la app si nadie ha escogido otra. */
        val DE_FABRICA = RENDIJAS

        fun de(clave: String?): CaraInicio = deFoster.firstOrNull { it.clave == clave } ?: DE_FABRICA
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
