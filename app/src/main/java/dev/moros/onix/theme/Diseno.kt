package dev.moros.onix.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * El diseño de toda la app. En [FOSTER] la persona escoge el color, la barra y la letra; los demás traen todo puesto ([letras])
 * y lo que ella había escogido se queda guardado para cuando regrese.
 */
enum class Diseno(val clave: String, val nombre: String, val letras: LetrasElegidas? = null) {
    FOSTER("foster", "Foster de siempre"),
    /** Todo son discos, y los colores salen de la portada que suena. */
    DISCO("disco", "Disco", LetrasElegidas(titulos = Letra.ARCHIVO, texto = Letra.ARCHIVO, canciones = Letra.ARCHIVO)),
    ;

    companion object {
        fun de(clave: String?): Diseno = entries.firstOrNull { it.clave == clave } ?: FOSTER
    }
}

object DisenoElegido {
    private const val PREFS = "apariencia"
    private const val CLAVE = "diseno"
    private const val CLAVE_COLOR = "disco_color"

    /** Estado de Compose: al cambiarlo, toda la app cambia al momento. */
    var diseno by mutableStateOf(Diseno.FOSTER)
        private set

    /** El color de la última portada: al abrir la app, Disco sale con él y no con uno neutro que luego brinca. */
    var ultimoColor: Color? = null
        private set

    fun iniciar(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        diseno = Diseno.de(p.getString(CLAVE, null))
        ultimoColor = if (p.contains(CLAVE_COLOR)) Color(p.getInt(CLAVE_COLOR, 0)) else null
    }

    fun elegir(context: Context, d: Diseno) {
        diseno = d
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, d.clave).apply()
    }

    fun recordarColor(context: Context, c: Color?) {
        if (c == ultimoColor) return
        ultimoColor = c
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .apply { if (c == null) remove(CLAVE_COLOR) else putInt(CLAVE_COLOR, c.toArgb()) }.apply()
    }
}
