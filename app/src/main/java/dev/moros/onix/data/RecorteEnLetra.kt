package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Cómo sale la portada en la letra «Detrás»: true = recortada, la persona encima de los versos; false = completa. Lo de una canción le gana a lo de todas. */
internal data class QuienRecortada(val todas: Boolean = true, val canciones: Map<Long, Boolean> = emptyMap()) {
    fun de(id: Long?): Boolean = id?.let { canciones[it] } ?: todas

    /** Lo mismo que las demás no se anota: así esa canción sigue cambiando junto con ellas. */
    fun enUna(id: Long, si: Boolean) = copy(canciones = if (si == todas) canciones - id else canciones + (id to si))
    fun enTodas(si: Boolean) = copy(todas = si)

    /** Una de internet que se descargó: el archivo se queda con lo suyo. */
    fun hereda(internet: Long, archivo: Long) = canciones[internet]?.takeIf { archivo !in canciones }?.let { copy(canciones = canciones + (archivo to it)) } ?: this
}

internal object RecorteEnLetra {
    private var que by mutableStateOf(QuienRecortada())
    val enTodas: Boolean get() = que.todas
    fun de(id: Long?): Boolean = que.de(id)

    fun iniciar(context: Context) {
        val p = prefs(context)
        fun ids(clave: String) = p.getStringSet(clave, null).orEmpty().mapNotNull { it.toLongOrNull() }
        que = QuienRecortada(p.getBoolean("todas", true), ids("completas").associateWith { false } + ids("recortadas").associateWith { true })
    }

    fun ponerEnTodas(context: Context, si: Boolean) = cambiar(context) { it.enTodas(si) }
    fun ponerEnUna(context: Context, id: Long, si: Boolean) = cambiar(context) { it.enUna(id, si) }
    fun heredar(context: Context, internet: Long, archivo: Long) = cambiar(context) { it.hereda(internet, archivo) }

    private fun prefs(c: Context) = c.getSharedPreferences("recorte_letra", Context.MODE_PRIVATE)

    @Synchronized
    private fun cambiar(c: Context, como: (QuienRecortada) -> QuienRecortada) {
        val ahora = como(que)
        if (ahora == que) return
        que = ahora
        fun ids(si: Boolean) = ahora.canciones.filterValues { it == si }.keys.map { it.toString() }.toSet()
        prefs(c).edit().putBoolean("todas", ahora.todas).putStringSet("completas", ids(false)).putStringSet("recortadas", ids(true)).apply()
    }
}
