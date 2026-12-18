package dev.moros.onix.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.moros.onix.theme.ajustes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Perfil de decoración: un nombre y una foto. No es una cuenta ni tiene datos;
 * sirve de firma en lo que exportas (temas, ajustes, playlists) y se ve en tus playlists.
 */
data class Perfil(
    val nombre: String = "",
    val foto: String? = null,
    /** Unas líneas sobre ti. No se ve en la app: viaja en lo que compartes (.onix). */
    val descripcion: String = "",
)

class PerfilStore(private val context: Context) {
    private val nombreKey = stringPreferencesKey("perfil_nombre")
    private val fotoKey = stringPreferencesKey("perfil_foto")
    private val descripcionKey = stringPreferencesKey("perfil_descripcion")

    val perfil: Flow<Perfil> = context.ajustes.data.map { Perfil(it[nombreKey].orEmpty(), it[fotoKey], it[descripcionKey].orEmpty()) }

    suspend fun setNombre(nombre: String) {
        context.ajustes.edit { it[nombreKey] = nombre }
    }

    suspend fun setDescripcion(texto: String) {
        context.ajustes.edit { it[descripcionKey] = texto }
    }

    suspend fun setFoto(nombreArchivo: String?) {
        context.ajustes.edit { if (nombreArchivo == null) it.remove(fotoKey) else it[fotoKey] = nombreArchivo }
    }
}
