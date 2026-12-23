package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * La "edición" de Inicio: mixes, accesos rápidos, recomendadas, artistas y comunidad armados UNA vez y guardados.
 * No se mueve mientras usas la app (agregar a una playlist, dar like o que llegue algo de internet ya no reacomoda
 * nada). Se arma de nuevo una vez al día. Lo único que cambia a media jornada es el mix de tu hora, porque de eso se
 * trata. El mix que estás oyendo no se toca hasta que pongas otra cosa.
 * Lo de internet que no estaba listo al armarla se agrega después, en su lugar, sin revolver lo demás.
 * Todo vive en el celular (`filesDir/inicio.json`).
 */
@Serializable
data class MixGuardado(val id: String, val nombre: String, val descripcion: String, val ids: List<Long>)

@Serializable
data class ArtistaGuardado(val nombre: String, val canal: String? = null, val canciones: List<Recomendacion> = emptyList())

@Serializable
data class EdicionInicio(
    /** El día (ver [DelDia]): si cambia, toca edición nueva. */
    val base: String,
    val creada: Long,
    /** La parte del día con la que se armó el mix de tu hora. */
    val franja: String = "",
    /** Cuántas veces se refrescó a mano en esta franja (cambia el azar). */
    val vuelta: Int = 0,
    val mixes: List<MixGuardado> = emptyList(),
    /** Claves de los accesos rápidos en orden ("pl:…", "mix:…", "c:…", "yt:…", "ar:…", "fav"), sin el dado. */
    val accesos: List<String> = emptyList(),
    val recomendadas: List<Recomendacion> = emptyList(),
    val artistas: List<ArtistaGuardado> = emptyList(),
    val comunidad: List<ListaYt> = emptyList(),
    /** Las canciones de internet que usan los mixes y accesos (para reconocerlas tras cerrar la app). */
    val remotas: List<CancionGuardada> = emptyList(),
    /** ¿Ya trae las recomendaciones? ¿Ya trae la comunidad? (si no, se completan cuando lleguen). */
    val conFilas: Boolean = false,
    val conComunidad: Boolean = false,
)

/** Lo que hace falta para armar una edición (lo que hay en este momento). */
class InsumosEdicion(
    val registro: List<Escucha>,
    val biblioteca: List<Song>,
    val porId: Map<Long, Song>,
    val favoritos: Set<Long>,
    val playlists: List<Playlist>,
    val filas: List<FilaDescubrir>?,
    val comunidad: List<ListaYt>?,
    /** ¿Se sigue pidiendo la comunidad? (para no armarla con solo unas cuantas). */
    val comunidadCargando: Boolean,
    val enLinea: Boolean,
)

object Ediciones {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val candado = Mutex()
    private fun archivo(context: Context) = File(context.filesDir, "inicio.json")

    /** La edición vigente (estado de Compose). Inicio toma la que haya AL ENTRAR y no la cambia mientras lo ves. */
    var actual by mutableStateOf<EdicionInicio?>(null)
        private set

    fun baseAhora(): String = DelDia.hoy()

    private fun franjaAhora() = franjaDe(System.currentTimeMillis()).name

    /**
     * Deja lista la edición: la lee del archivo si hace falta; si es de otro día, arma otra; si cambió la parte del día,
     * solo rehace el mix de tu hora; si le falta lo de internet y ya llegó, solo agrega eso.
     */
    suspend fun asegurar(context: Context, insumos: InsumosEdicion): EdicionInicio =
        candado.withLock {
            withContext(Dispatchers.Default) {
                if (actual == null) actual = leer(context)
                val previa = actual
                val base = baseAhora()
                // Si algo sale mal al armarla, se queda la que había (nunca tumba la app).
                val nueva = runCatching {
                    when {
                        previa == null || previa.base != base -> armar(insumos, base, 0).conElQueSuena(previa)
                        previa.franja != franjaAhora() -> completar(previa.conOtraHora(insumos), insumos)
                        else -> completar(previa, insumos)
                    }
                }.onFailure { android.util.Log.e("Foster", "No se pudo armar la edición de Inicio", it) }.getOrNull()
                    ?: previa ?: return@withContext EdicionInicio(base, System.currentTimeMillis())
                if (nueva !== previa) {
                    actual = nueva
                    withContext(Dispatchers.IO) { runCatching { archivo(context).writeText(json.encodeToString(nueva)) } }
                }
                nueva
            }
        }

    /** Al abrir la app: la edición guardada, al instante (si es de esta franja, Inicio sale completo de una). */
    suspend fun cargar(context: Context) = candado.withLock {
        withContext(Dispatchers.IO) { if (actual == null) actual = leer(context) }
    }

    private fun leer(context: Context): EdicionInicio? =
        runCatching { json.decodeFromString<EdicionInicio>(archivo(context).readText()) }.getOrNull()

    /** Comunidad: solo si ya terminó de llegar (o hay bastantes), nunca a medias. */
    private fun comunidadLista(i: InsumosEdicion): List<ListaYt>? {
        val completas = i.comunidad.orEmpty().filter { it.canciones.size >= MIN_MIX }
        return if (completas.isNotEmpty() && (!i.comunidadCargando || completas.size >= 6)) completas.take(12) else null
    }

    private fun recomendadasDe(filas: List<FilaDescubrir>, semilla: Long): List<Recomendacion> =
        mezclaDeFilas(filas, soloYouTube = true).shuffled(java.util.Random(semilla + 7)).take(12)

    private fun armar(i: InsumosEdicion, base: String, vuelta: Int): EdicionInicio {
        val ahora = System.currentTimeMillis()
        val semilla = base.hashCode().toLong()
        val azar = java.util.Random(semilla * 31 + vuelta)
        val filas = i.filas?.takeIf { it.isNotEmpty() && i.enLinea }
        val extras = filas?.let { mezclaDeFilas(it, soloYouTube = true).map { r -> Remotas.registrar(r) } }.orEmpty()
        val fijos = i.playlists.mapNotNull { it.mixId?.takeIf { id -> id.startsWith("artista:") }?.removePrefix("artista:") }.toSet()
        val locales = armarMixes(i.registro, i.biblioteca, i.porId, i.favoritos, ahora, vuelta, artistasFijos = fijos, extras = extras)
        val descubrir = mixDescubrir(filas)
        val mixes = listOfNotNull(descubrir) + locales
        val recomendadas = filas?.let { recomendadasDe(it, semilla) }.orEmpty()
        val artistas = filas?.let { artistasRecomendados(it, i.biblioteca) }.orEmpty()
        val comunidad = comunidadLista(i)

        // Accesos rápidos: tus cosas + algo de internet, revueltos con el azar de esta edición.
        val todas = conInternet(i.registro, i.porId)
        val colecciones = mutableListOf<String>()
        if (mixFavoritas(i.favoritos, i.biblioteca) != null) colecciones += "fav"
        i.playlists.sortedWith(compareByDescending<Playlist> { it.reproducciones }.thenByDescending { it.creada }).take(6)
            .forEach { colecciones += "pl:" + it.id }
        (listOfNotNull(descubrir) + locales.shuffled(azar).take(5)).forEach { colecciones += "mix:" + it.id }
        comunidad.orEmpty().shuffled(azar).take(4).forEach { colecciones += "yt:" + it.id }
        artistas.shuffled(azar).take(3).forEach { colecciones += "ar:" + it.nombre }
        val recSongs = recomendadas.map { Remotas.registrar(it) }
        val canciones = (recientes(i.registro, todas).take(9) + masEscuchadas(i.registro, todas).take(9) +
            i.biblioteca.filter { it.id in i.favoritos }.shuffled(azar).take(6) + recSongs)
            .distinctBy { it.id }
        val todos = (colecciones + canciones.map { "c:" + it.id }).distinct().shuffled(azar)
        // Hasta 4 páginas de 9, siempre completas, contando el dado que va al final.
        val n = (todos.size + 1).coerceAtMost(36)
        val cuantos = if (n >= 9) n - n % 9 else n - n % 3
        val accesos = if (cuantos < 3) todos.take(cuantos) else todos.take(cuantos - 1)

        val remotas = (mixes.flatMap { it.canciones } + canciones).filter { it.esRemota }
            .mapNotNull { Remotas.guardada(it) }.distinctBy { it.ytId }
        return EdicionInicio(
            base = base,
            creada = ahora,
            franja = franjaAhora(),
            vuelta = vuelta,
            mixes = mixes.map { MixGuardado(it.id, it.nombre, it.descripcion, it.canciones.map { s -> s.id }) },
            accesos = accesos,
            recomendadas = recomendadas,
            artistas = artistas.map { ArtistaGuardado(it.nombre, it.canal, it.canciones) },
            comunidad = comunidad.orEmpty(),
            remotas = remotas,
            conFilas = filas != null,
            conComunidad = comunidad != null,
        )
    }

    /** Al cambiar de día, el mix que estás oyendo se queda como estaba. */
    private fun EdicionInicio.conElQueSuena(previa: EdicionInicio?): EdicionInicio {
        val id = OrigenCola.mix ?: return this
        val suyo = previa?.mixes?.firstOrNull { it.id == id } ?: return this
        return copy(
            mixes = if (mixes.any { it.id == id }) mixes.map { if (it.id == id) suyo else it } else mixes + suyo,
            remotas = (remotas + previa.remotas.filter { it.id in suyo.ids }).distinctBy { it.ytId },
        )
    }

    private fun EdicionInicio.conOtraHora(i: InsumosEdicion): EdicionInicio {
        if (OrigenCola.mix == MIX_HORA) return this
        val nuevo = armarMixes(i.registro, i.biblioteca, i.porId, i.favoritos).firstOrNull { it.id == MIX_HORA }
            ?.let { MixGuardado(it.id, it.nombre, it.descripcion, it.canciones.map { s -> s.id }) to it.canciones }
        val resto = mixes.filterNot { it.id == MIX_HORA }
        val lugar = mixes.indexOfFirst { it.id == MIX_HORA }.takeIf { it >= 0 } ?: minOf(2, resto.size)
        return copy(
            franja = franjaAhora(),
            mixes = if (nuevo == null) resto else resto.take(lugar) + nuevo.first + resto.drop(lugar),
            remotas = (remotas + nuevo?.second.orEmpty().mapNotNull { Remotas.guardada(it) }).distinctBy { it.ytId },
        )
    }

    /** Agrega lo de internet que faltaba (al final de su sección), sin tocar lo que ya estaba ni los accesos. */
    private fun completar(e: EdicionInicio, i: InsumosEdicion): EdicionInicio {
        var r = e
        val filas = i.filas?.takeIf { it.isNotEmpty() && i.enLinea }
        if (!e.conFilas && filas != null) {
            val descubrir = mixDescubrir(filas)
            val artistas = artistasRecomendados(filas, i.biblioteca)
            val nuevasRemotas = descubrir?.canciones.orEmpty().mapNotNull { Remotas.guardada(it) }
            r = r.copy(
                mixes = listOfNotNull(descubrir?.let { MixGuardado(it.id, it.nombre, it.descripcion, it.canciones.map { s -> s.id }) }) +
                    r.mixes.filterNot { it.id == descubrir?.id },
                recomendadas = recomendadasDe(filas, e.base.hashCode().toLong()),
                artistas = artistas.map { ArtistaGuardado(it.nombre, it.canal, it.canciones) },
                remotas = (r.remotas + nuevasRemotas).distinctBy { it.ytId },
                conFilas = true,
            )
        }
        if (!e.conComunidad) comunidadLista(i)?.let { r = r.copy(comunidad = it, conComunidad = true) }
        return r
    }

    /** Las canciones de internet de la edición, por su ID (se registran para que suenen). */
    fun remotasDe(e: EdicionInicio): Map<Long, Song> = e.remotas.associate { g -> Remotas.registrar(g).let { it.id to it } }

    /** Los mixes de la edición con sus canciones (las que ya no existen se brincan). */
    fun mixesDe(e: EdicionInicio, porId: Map<Long, Song>, remotas: Map<Long, Song> = remotasDe(e)): List<Mix> =
        e.mixes.map { m -> Mix(m.id, m.nombre, m.descripcion, m.ids.mapNotNull { porId[it] ?: remotas[it] }) }
            .filter { it.canciones.isNotEmpty() }
}
