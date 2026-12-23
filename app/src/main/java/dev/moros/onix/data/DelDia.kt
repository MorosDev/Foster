package dev.moros.onix.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * Lo que Foster dice que cambia "cada día" cambia UNA vez al día. Antes se rehacía con lo que ibas escuchando: salías de
 * un mix, volvías a entrar y ya era otro.
 */
object DelDia {
    /** El día empieza a las 5: quien escucha música a la medianoche sigue en el mismo día. */
    private const val EMPIEZA_H = 5L

    fun hoy(ahora: Long = System.currentTimeMillis(), zona: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(ahora).atZone(zona).minusHours(EMPIEZA_H).toLocalDate().toString()

    @Serializable
    data class Guardado(val dia: String, val canciones: List<Recomendacion>, val razones: List<String> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    private var mapa: MutableMap<String, Guardado>? = null
    private fun archivo(c: Context) = File(c.filesDir, "del-dia.json")

    /** Lee disco la primera vez: llamarla fuera del hilo de la pantalla. */
    @Synchronized
    private fun todo(c: Context): MutableMap<String, Guardado> = mapa ?: runCatching {
        json.decodeFromString<Map<String, Guardado>>(archivo(c).readText())
    }.getOrDefault(emptyMap()).toMutableMap().also { mapa = it }

    /** Lo de hoy para [clave], o null si hoy todavía no se arma. */
    fun leer(c: Context, clave: String): Guardado? = todo(c)[clave]?.takeIf { it.dia == hoy() }

    /** Lo último que hubo, aunque sea de otro día (para no repetirlo, o para enseñarlo mientras llega lo de hoy). */
    fun anterior(c: Context, clave: String): Guardado? = todo(c)[clave]?.takeIf { it.dia != hoy() }

    @Synchronized
    fun guardar(c: Context, clave: String, canciones: List<Recomendacion>, razones: List<String> = emptyList()) {
        val m = todo(c)
        m[clave] = Guardado(hoy(), canciones, razones)
        // Los momentos cambian de nombre con tus gustos: los que llevan días sin usarse se van.
        if (m.size > 40) m.entries.sortedBy { it.value.dia }.take(m.size - 40).map { it.key }.forEach(m::remove)
        runCatching {
            val tmp = File(c.filesDir, "del-dia.tmp")
            tmp.writeText(json.encodeToString<Map<String, Guardado>>(m))
            tmp.renameTo(archivo(c))
        }
    }

    /**
     * Lo de hoy si ya está; si no, lo arma. Solo se queda fijo cuando [firme] (ya llegó todo lo que necesita): fijar algo
     * hecho a medias lo dejaría así el día entero.
     */
    fun deHoy(c: Context, clave: String, firme: (List<Recomendacion>) -> Boolean, armar: () -> List<Recomendacion>): List<Recomendacion> {
        leer(c, clave)?.let { return it.canciones }
        val nuevas = armar()
        if (nuevas.isNotEmpty() && firme(nuevas)) guardar(c, clave, nuevas)
        return nuevas
    }
}
