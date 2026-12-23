package dev.moros.onix.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.moros.onix.BuildConfig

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
        /** Los que se pueden escoger en Ajustes. Disco se ofrece primero en Foster Lab. */
        val disponibles: List<Diseno> = if (BuildConfig.LAB || BuildConfig.DEBUG) entries.toList() else listOf(FOSTER)

        fun de(clave: String?): Diseno = disponibles.firstOrNull { it.clave == clave } ?: FOSTER
    }
}

/** El disco flotante fuera de su lugar: en qué orilla y a qué altura (0 = arriba, 1 = junto a las pestañas). */
data class DiscoSuelto(val izquierda: Boolean, val altura: Float)

object DisenoElegido {
    private const val PREFS = "apariencia"
    private const val CLAVE = "diseno"
    private const val CLAVE_COLOR = "disco_color"
    private const val CLAVE_LUGAR = "disco_lugar"

    /** El que la persona trae puesto. */
    var puesto by mutableStateOf(Diseno.FOSTER)
        private set

    /** El que está probando, que se ve en lugar del suyo. No se guarda: cerrar la app a media prueba regresa al que traía. */
    var prueba by mutableStateOf<Diseno?>(null)
        private set

    /** El que se ve. Es estado de Compose: al cambiarlo, toda la app cambia al momento. */
    val diseno: Diseno get() = prueba ?: puesto

    /** El color de la última portada: al abrir la app, Disco sale con él y no con uno neutro que luego brinca. */
    var ultimoColor: Color? = null
        private set

    /** Dónde dejó la persona el disco flotante; null = en su lugar, junto a las pestañas. */
    var discoSuelto by mutableStateOf<DiscoSuelto?>(null)
        private set

    /** [abriendo] = la app empieza de cero. Con la música sonando el proceso sigue vivo aunque se cierre la app, y la prueba con él. */
    fun iniciar(context: Context, abriendo: Boolean = true) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        puesto = Diseno.de(p.getString(CLAVE, null))
        if (abriendo) prueba = null
        ultimoColor = if (p.contains(CLAVE_COLOR)) Color(p.getInt(CLAVE_COLOR, 0)) else null
        // Positivo = a la derecha, negativo = a la izquierda; se guarda de 1 a 2 para que arriba (0) también tenga signo.
        discoSuelto = p.getFloat(CLAVE_LUGAR, 0f).takeIf { it != 0f }?.let { DiscoSuelto(izquierda = it < 0f, altura = kotlin.math.abs(it) - 1f) }
    }

    fun probar(d: Diseno) { prueba = d }

    fun dejarPrueba() { prueba = null }

    fun elegir(context: Context, d: Diseno) {
        puesto = d
        prueba = null
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, d.clave).apply()
    }

    fun soltarDisco(context: Context, lugar: DiscoSuelto?) {
        discoSuelto = lugar
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .apply { if (lugar == null) remove(CLAVE_LUGAR) else putFloat(CLAVE_LUGAR, (1f + lugar.altura) * if (lugar.izquierda) -1f else 1f) }.apply()
    }

    fun recordarColor(context: Context, c: Color?) {
        if (c == ultimoColor) return
        ultimoColor = c
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .apply { if (c == null) remove(CLAVE_COLOR) else putInt(CLAVE_COLOR, c.toArgb()) }.apply()
    }
}
