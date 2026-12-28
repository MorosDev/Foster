package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Lo que puede brillar en una portada. [clave] es lo que se guarda: no cambiarla. */
enum class Brillo(val clave: String, val nombre: String, val explica: String) {
    LETRAS("letras", "Letras", "La luz recorre el título en el orden en que se lee."),
    LENTES("lentes", "Lentes", "Un destello cruza los cristales."),
    LUCES("luces", "Focos", "Lámparas, velas y reflectores se prenden y se apagan de a poquito."),
    REFLEJOS("reflejos", "Reflejos", "Brilla el metal, el vidrio, el agua y las ventanas."),
}

/**
 * «Brillos» en todas las portadas del reproductor: un interruptor para todo y, aparte, qué cosas brillan. Lo segundo también vale para la portada a la que se le
 * puso a mano. Una portada que ya trae su propio movimiento se queda con él.
 */
object BrillosElegidos {
    private const val PREFS = "brillos"
    const val CLAVE = "brillos"
    /** El movimiento de una portada que se dejó quieta a propósito aunque las demás brillen. */
    const val QUIETA = "quieta"

    var activo by mutableStateOf(false)
        private set
    /** Se guardan los que se quitaron: uno que se agregue después nace prendido. */
    private var quitados by mutableStateOf(emptySet<Brillo>())
    /** Las letras también se mecen y no nada más les pasa la luz. */
    var mece by mutableStateOf(false)
        private set
    val cuales: Set<Brillo> get() = Brillo.entries.toSet() - quitados

    fun iniciar(context: Context) {
        val p = prefs(context)
        activo = p.getBoolean("activo", false)
        quitados = p.getStringSet("quitados", null).orEmpty().mapNotNull { c -> Brillo.entries.firstOrNull { it.clave == c } }.toSet()
        mece = p.getBoolean("mece", false)
    }

    fun activar(context: Context, si: Boolean) {
        activo = si
        // Prenderlo con todo quitado no haría nada: se empieza de nuevo.
        if (si && quitados.size == Brillo.entries.size) quitados = emptySet()
        guardar(context)
    }

    fun poner(context: Context, cual: Brillo, si: Boolean) {
        quitados = if (si) quitados - cual else quitados + cual
        // Sin nada que brille ya no hay de qué estar prendido.
        if (quitados.size == Brillo.entries.size) activo = false
        guardar(context)
    }

    fun mecer(context: Context, si: Boolean) { mece = si; guardar(context) }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun guardar(c: Context) = prefs(c).edit().putBoolean("activo", activo).putStringSet("quitados", quitados.map { it.clave }.toSet()).putBoolean("mece", mece).apply()

    /** El de una portada sin nada propio, sin sus colores. */
    val deTodas: Dibujo get() = Dibujo(CLAVE, mece = mece)

    /**
     * Lo que se guarda en una portada cuando se escogió [d] en su página (null = quieta): nada si es lo mismo que ya le toca por el interruptor de todas, para que
     * siga cambiando con él; y si se quiere quieta, hay que decirlo. [suya] = la que trae hecha a mano, que entonces es la que le toca.
     */
    fun paraGuardar(d: Dibujo?, todas: Boolean = activo, general: Dibujo = deTodas, suya: Dibujo? = null): Dibujo? = when {
        !todas && suya == null -> d
        d == null -> Dibujo(QUIETA)
        d.copy(colores = null, adrede = false) == (suya ?: general) -> null
        else -> d.copy(adrede = suya != null)
    }
}
