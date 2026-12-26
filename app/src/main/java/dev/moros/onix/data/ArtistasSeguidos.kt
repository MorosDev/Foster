package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Un artista que sigues: su nombre y, si se conoce, su canal de YouTube Music. */
data class ArtistaSeguido(val nombre: String, val canal: String)

/** Artistas que sigues (SharedPreferences "artistas_seguidos"). Los más nuevos van primero. */
object ArtistasSeguidos {
    var lista by mutableStateOf<List<ArtistaSeguido>>(emptyList())
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("artistas_seguidos", 0)

    fun cargar(c: Context) {
        lista = prefs(c).getString("lista", "").orEmpty().split("\n").mapNotNull {
            val partes = it.split("\t")
            if (partes[0].isBlank() || esCifra(partes[0])) null else ArtistaSeguido(partes[0], partes.getOrElse(1) { "" })
        }
    }

    fun sigue(nombre: String): Boolean = lista.any { normalTexto(it.nombre) == normalTexto(nombre) }

    fun alternar(c: Context, nombre: String, canal: String) {
        val clave = normalTexto(nombre)
        lista = if (sigue(nombre)) lista.filter { normalTexto(it.nombre) != clave }
        else listOf(ArtistaSeguido(nombre, canal)) + lista
        prefs(c).edit().putString("lista", lista.joinToString("\n") { it.nombre + "\t" + it.canal }).apply()
    }
}
