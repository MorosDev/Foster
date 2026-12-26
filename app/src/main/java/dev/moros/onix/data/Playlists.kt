package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Una playlist. Guarda las canciones por su ID de MediaStore, en el orden que tú elijas.
 * [portada] dice qué se ve como su portada (ver [PortadaElegida]); sin nada, la de su primera canción.
 */
@Serializable
data class Playlist(
    val id: String = UUID.randomUUID().toString(),
    val nombre: String,
    val descripcion: String = "",
    /** Su tono: "#RRGGBB" elegido, o null = sale de la portada. */
    val color: String? = null,
    val portada: String? = null,
    val canciones: List<Long> = emptyList(),
    val creada: Long = System.currentTimeMillis(),
    /**
     * Si está vinculada a una carpeta ("Download/REAL ☁️/"): todo lo que esté en ella aparece solo.
     * [canciones] guarda el orden y las que se agregaron a mano desde otras carpetas.
     */
    val carpeta: String? = null,
    /** Veces que se reprodujo desde la playlist. */
    val reproducciones: Int = 0,
    /** Quién la hizo, si vino importada de otra persona; null = tuya. */
    val creador: String? = null,
    /**
     * En una vinculada: canciones de la carpeta que quitaste de la playlist. El archivo no se toca;
     * solo deja de mostrarse aquí y no vuelve a entrar sola.
     */
    val quitadas: List<Long> = emptyList(),
    /**
     * Canciones de internet (sin archivo). Van en [canciones] con su ID negativo ([CancionGuardada.id])
     * para conservar el orden; aquí están sus datos. Con internet suenan, sin internet se brincan.
     */
    val remotas: List<CancionGuardada> = emptyList(),
    /** Si sigue un mix de Foster ("que se actualice cada día"): su id. Sus canciones las arma el mix, no se editan. */
    val mixId: String? = null,
    /** Si sigue una playlist (o álbum) de YouTube ("que se mantenga al día"): su ID; se vuelve a leer 1 vez al día. */
    val ytLista: String? = null,
    /** Cuándo se leyó por última vez la de YouTube. */
    val sincronizada: Long = 0,
    /** Página del Grimorio guardada ("2026-11-27"): no se edita; solo se agrega o se quita de tu biblioteca. */
    val grimorio: String? = null,
    /** Cómo se ve por dentro; null = como viene (ver [dentroE]). */
    val dentro: DentroPlaylist? = null,
) {
    /** Página del Grimorio, mix que se rehace o lista de YouTube al día: nadie le agrega ni le quita canciones a mano. */
    val soloLectura: Boolean get() = grimorio != null || mixId != null || ytLista != null
}

/**
 * Las canciones de una playlist, en su orden. En una vinculada: primero las que ya tienen lugar,
 * luego las nuevas de la carpeta (las más viejas primero, como fueron llegando).
 */
fun resolverCanciones(pl: Playlist, porId: Map<Long, Song>, porCarpeta: Map<String, List<Song>>): List<Song> {
    val deInternet = pl.remotas.associateBy { it.id }
    val guardadas = pl.canciones.mapNotNull { id -> porId[id] ?: deInternet[id]?.let { Remotas.registrar(it) } }
    val carpeta = pl.carpeta ?: return guardadas
    val conocidas = pl.canciones.toSet() + pl.quitadas
    val nuevas = porCarpeta[carpeta].orEmpty().filterNot { it.id in conocidas }.sortedBy { it.dateAdded }
    return guardadas + nuevas
}

/** Carpetas que no se sugieren: las de sistema y las raíces sueltas como "Download/". */
private val carpetasExcluidas = listOf("whatsapp", "recordings", "grabaciones", "call", "ringtones", "notifications", "alarms", "telegram")

/**
 * Carpetas que podrían ser playlists: subcarpetas (no raíces) con 2 canciones o más,
 * que no estén ya vinculadas ni ignoradas. La más grande primero.
 */
fun carpetasSugeridas(
    porCarpeta: Map<String, List<Song>>,
    playlists: List<Playlist>,
    ignoradas: Set<String>,
): List<Pair<String, Int>> {
    val vinculadas = playlists.mapNotNull { it.carpeta }.toSet()
    return porCarpeta
        .filter { (carpeta, canciones) ->
            canciones.size >= 2 &&
                carpeta.trimEnd('/').contains('/') &&
                carpeta !in vinculadas &&
                carpeta !in ignoradas &&
                carpetasExcluidas.none { carpeta.lowercase().contains(it) } &&
                // El cajón general del descargador no es una playlist.
                carpeta != Descargador.CARPETA_GENERAL && carpeta != Descargador.CARPETA_GENERAL_VIEJA
        }
        .map { (carpeta, canciones) -> carpeta to canciones.size }
        .sortedByDescending { it.second }
}

@Serializable
private data class ArchivoPlaylists(val version: Int = 1, val playlists: List<Playlist> = emptyList())

/**
 * Tonos para elegir: con color suficiente para notarse en la luz de la página y en la ruleta, pero apagados para
 * acompañar al carbón. Los viejos (más oscuros) se siguen respetando si una playlist ya los tenía.
 */
val tonosDePlaylist: List<Pair<String, String>> = listOf(
    "#7A2E3A" to "Vino",
    "#8A5A2B" to "Ámbar",
    "#5E6B2F" to "Olivo",
    "#2F6B5E" to "Jade",
    "#2E4E7A" to "Pizarra",
    "#4A3A7A" to "Violeta",
    "#6B3A6B" to "Ciruela",
    "#5A5A60" to "Humo",
)

/**
 * Portadas que Foster dibuja al vuelo con lo que ya sabe de la playlist (nombre, tono, portadas de sus canciones y
 * cuánto las pones). No se guarda ninguna imagen: cambian solas si cambias el nombre, el tono o las canciones.
 * [clave] es lo que se escribe en el archivo: no cambiarla.
 */
enum class EstiloPortada(val clave: String, val nombre: String) {
    RECORTE("recorte", "Recorte"),
    VINILO("vinilo", "Vinilo"),
    HUELLA("huella", "Huella"),
    SELLO("sello", "Sello");

    companion object {
        fun de(clave: String): EstiloPortada? = entries.firstOrNull { it.clave == clave }
    }
}

/**
 * Qué se ve como portada. Se guarda en [Playlist.portada] como texto para no cambiar el archivo de playlists:
 * null = su primera canción; "mosaico" = cuatro de sus portadas; "cancion:<id>" = la de esa canción;
 * "estilo:<clave>" = una de [EstiloPortada]; cualquier otro texto = el nombre de una imagen propia ([PortadasDePlaylist]).
 */
sealed interface PortadaElegida {
    data object Primera : PortadaElegida
    data object Mosaico : PortadaElegida
    data class DeCancion(val id: Long) : PortadaElegida
    data class Imagen(val nombre: String) : PortadaElegida
    data class Estilo(val estilo: EstiloPortada) : PortadaElegida

    /** Cómo se guarda en [Playlist.portada]. */
    val guardada: String? get() = when (this) {
        Primera -> null
        Mosaico -> MOSAICO
        is DeCancion -> "$CANCION$id"
        is Imagen -> nombre
        is Estilo -> "$ESTILO${estilo.clave}"
    }

    companion object {
        private const val MOSAICO = "mosaico"
        private const val CANCION = "cancion:"
        // Ninguna imagen propia empieza así: se llaman "<id de la playlist>-<hora>.jpg".
        private const val ESTILO = "estilo:"

        fun de(portada: String?): PortadaElegida = when {
            portada.isNullOrBlank() -> Primera
            portada == MOSAICO -> Mosaico
            portada.startsWith(CANCION) -> portada.removePrefix(CANCION).toLongOrNull()?.let { DeCancion(it) } ?: Primera
            portada.startsWith(ESTILO) -> EstiloPortada.de(portada.removePrefix(ESTILO))?.let { Estilo(it) } ?: Primera
            else -> Imagen(portada)
        }
    }
}

val Playlist.portadaElegida: PortadaElegida get() = PortadaElegida.de(portada)

/** El nombre del archivo de su imagen propia, si tiene (lo único de [Playlist.portada] que es un archivo). */
val Playlist.imagenPropia: String? get() = (portadaElegida as? PortadaElegida.Imagen)?.nombre

/**
 * Playlists guardadas en `playlists.json` dentro de la app. Hay una sola instancia
 * para toda la app; los cambios se ven al instante y se escriben en segundo plano.
 */
class PlaylistStore private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val archivo = File(context.filesDir, "playlists.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val candado = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cargado = CompletableDeferred<Unit>()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists

    init {
        scope.launch {
            _playlists.value = leer()
            cargado.complete(Unit)
        }
    }

    /** Las playlists ya leídas del archivo (para quien corre sin pantalla, como el Worker del Grimorio). */
    suspend fun listas(): List<Playlist> { cargado.await(); return _playlists.value }

    private fun leer(): List<Playlist> {
        if (!archivo.exists()) return emptyList()
        return runCatching { json.decodeFromString<ArchivoPlaylists>(archivo.readText()).playlists }
            .getOrDefault(emptyList())
    }

    private fun escribir(lista: List<Playlist>) {
        // Primero a un archivo temporal: si algo falla a medias, no se pierde lo anterior.
        val tmp = File(archivo.parentFile, "playlists.json.tmp")
        tmp.writeText(json.encodeToString(ArchivoPlaylists(playlists = lista)))
        if (!tmp.renameTo(archivo)) {
            archivo.writeText(tmp.readText())
            tmp.delete()
        }
    }

    /** Aplica un cambio sobre la lista ya cargada (nunca sobre una vacía por error). */
    private fun cambiar(transformar: (List<Playlist>) -> List<Playlist>) {
        scope.launch {
            cargado.await()
            candado.withLock {
                val nueva = transformar(_playlists.value)
                _playlists.value = nueva
                runCatching { escribir(nueva) }
            }
        }
    }

    private fun cambiarUna(id: String, transformar: (Playlist) -> Playlist) =
        cambiar { lista -> lista.map { if (it.id == id) transformar(it) else it } }

    /** Les pone el artista a las canciones de internet que ya se les encontró. */
    fun completarArtistas() = cambiar { lista ->
        lista.map { p -> if (p.remotas.none { it.artista.isBlank() }) p else p.copy(remotas = p.remotas.map { it.copy(artista = ArtistasPerdidos.completar(it.ytId, it.artista)) }) }
    }

    /** La primera tanda puede llegar antes de terminar de leer playlists.json. Crea una sola lista. */
    fun guardarMatch(id: String, pista: Song) {
        val guardada = Remotas.guardada(pista)
        cambiar { listas ->
            val pl = listas.firstOrNull { it.id == id } ?: Playlist(id = id, nombre = "Mis matches")
            if (pl.soloLectura || pista.id in pl.canciones) return@cambiar listas
            Acciones.anotar(appContext, Acciones.PLAYLIST, pista.id)
            RecientesBib.agregadaAPlaylist(appContext, id, pista.id)
            val nueva = pl.copy(canciones = pl.canciones + pista.id, remotas = pl.remotas + listOfNotNull(guardada))
            if (pl in listas) listas.map { if (it.id == id) nueva else it } else listas + nueva
        }
    }

    fun crear(playlist: Playlist) {
        // Una playlist nueva con canciones también le da su foto a la tarjeta de Playlists.
        playlist.canciones.lastOrNull()?.let { RecientesBib.agregadaAPlaylist(appContext, playlist.id, it) }
        cambiar { it + playlist }
    }

    /** Una que sigue a YouTube: sus canciones nuevas (IDs: tu archivo si ya la tienes, si no la de internet). */
    fun actualizarDeYoutube(id: String, canciones: List<Long>, remotas: List<CancionGuardada>) = cambiarUna(id) {
        it.copy(canciones = canciones, remotas = remotas, sincronizada = System.currentTimeMillis())
    }

    fun actualizar(id: String, nombre: String, descripcion: String, color: String?, portada: String?, dentro: DentroPlaylist?) =
        cambiarUna(id) { it.copy(nombre = nombre, descripcion = descripcion, color = color, portada = portada, dentro = dentro) }

    fun borrar(id: String) = cambiar { lista -> lista.filterNot { it.id == id } }

    /** Agrega al final las que no estén ya. Devuelve cuántas eran nuevas. */
    fun agregar(id: String, ids: List<Long>, remotas: List<CancionGuardada> = emptyList()): Int {
        val actual = _playlists.value.firstOrNull { it.id == id } ?: return 0
        if (actual.soloLectura) return 0
        val nuevas = ids.distinct().filterNot { it in actual.canciones }
        if (nuevas.isNotEmpty()) {
            RecientesBib.agregadaAPlaylist(appContext, id, nuevas.last())
            // Para el algoritmo (de a pocas: una playlist importada de golpe no dice que te guste cada canción).
            if (nuevas.size <= 10) nuevas.forEach { Acciones.anotar(appContext, Acciones.PLAYLIST, it) }
            cambiarUna(id) { p ->
                val yaGuardadas = p.remotas.map { it.ytId }.toSet()
                p.copy(
                    canciones = p.canciones + nuevas.filterNot { it in p.canciones },
                    remotas = p.remotas + remotas.filter { it.ytId !in yaGuardadas && it.id in nuevas },
                )
            }
        }
        return nuevas.size
    }

    /** Quita de la playlist. En una vinculada, además la marca como quitada para que no vuelva sola. */
    fun quitar(id: String, cancion: Long) = cambiarUna(id) {
        it.copy(
            canciones = it.canciones - cancion,
            remotas = it.remotas.filterNot { r -> r.id == cancion },
            quitadas = if (it.carpeta != null && cancion !in it.quitadas) it.quitadas + cancion else it.quitadas,
        )
    }

    /** Regresa una quitada: vuelve a aparecer al final. */
    fun regresar(id: String, cancion: Long) = cambiarUna(id) {
        it.copy(quitadas = it.quitadas - cancion, canciones = it.canciones - cancion + cancion)
    }

    /**
     * Nuevo orden de lo que se ve. Las canciones que no están en la biblioteca ahora mismo
     * (por ejemplo, una tarjeta SD sin montar) no se pierden: se quedan al final.
     */
    fun reordenar(id: String, visibles: List<Long>) = cambiarUna(id) { p ->
        val vistas = visibles.toSet()
        p.copy(canciones = visibles + p.canciones.filterNot { it in vistas })
    }

    fun sumarReproduccion(id: String) = cambiarUna(id) { it.copy(reproducciones = it.reproducciones + 1) }

    /** Desvincular: se vuelve una playlist normal con lo que tiene ahora, en su orden. */
    fun desvincular(id: String, actuales: List<Long>) = cambiarUna(id) {
        it.copy(carpeta = null, canciones = actuales, quitadas = emptyList())
    }

    /** Playlists que llegan de un respaldo o de un archivo importado. */
    fun agregarVarias(nuevas: List<Playlist>) = cambiar { it + nuevas }

    /** Una canción de internet que ya se descargó: en todas las playlists se cambia por el archivo, en su lugar. */
    fun reemplazar(viejo: Long, nuevo: Long) = cambiar { lista ->
        lista.map { p ->
            if (viejo !in p.canciones) {
                p
            } else {
                p.copy(
                    canciones = p.canciones.map { if (it == viejo) nuevo else it }.distinct(),
                    remotas = p.remotas.filterNot { it.id == viejo },
                )
            }
        }
    }

    /** Cuando se borra un archivo, sale de todas las playlists. */
    fun quitarDeTodas(ids: Set<Long>) = cambiar { lista ->
        lista.map { p -> if (p.canciones.any { it in ids }) p.copy(canciones = p.canciones.filterNot { it in ids }) else p }
    }

    companion object {
        @Volatile
        private var instancia: PlaylistStore? = null

        fun get(context: Context): PlaylistStore = instancia ?: synchronized(this) {
            instancia ?: PlaylistStore(context.applicationContext).also { instancia = it }
        }
    }
}

/** Imágenes propias de las playlists, guardadas dentro de la app (no dependen de la galería). */
object PortadasDePlaylist {
    private const val LADO = 640

    fun archivo(context: Context, nombre: String) = File(PortadasVivas.carpeta(context), nombre)

    /** Un nombre nuevo cada vez (con la hora), para que la imagen nueva no se confunda con la vieja en caché. */
    fun nombreNuevo(playlistId: String) = "$playlistId-${System.currentTimeMillis()}.jpg"

    /** Copia la imagen elegida, reducida a 640 px. Devuelve el nombre del archivo guardado. */
    suspend fun guardar(context: Context, uri: Uri, playlistId: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, limites) }
            var muestra = 1
            while (limites.outWidth / (muestra * 2) >= LADO && limites.outHeight / (muestra * 2) >= LADO) muestra *= 2
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestra })
            } ?: return@runCatching null
            val nombre = nombreNuevo(playlistId)
            archivo(context, nombre).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
            nombre
        }.getOrNull()
    }

    fun borrar(context: Context, nombre: String?) {
        if (nombre != null) runCatching { archivo(context, nombre).delete(); PortadasVivas.poner(context, nombre, null) }
    }
}

@Composable
fun rememberPortadaDePlaylist(nombre: String?): ImageBitmap? {
    val context = LocalContext.current
    // Desde memoria si ya se leyó (la foto de perfil y las portadas no parpadean al cambiar de pestaña).
    val inicial = androidx.compose.runtime.remember(nombre) { nombre?.let { imagenesPropias.get(it) } }
    val imagen by produceState(initialValue = inicial, nombre) {
        value = inicial
        if (inicial != null) return@produceState
        value = nombre?.let { n ->
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(PortadasDePlaylist.archivo(context, n).path)?.asImageBitmap() }.getOrNull()
            }?.also { imagenesPropias.put(n, it) }
        }
    }
    return imagen
}

/** Portadas propias y foto de perfil ya leídas (los nombres cambian al editarlas, así que no se quedan viejas). */
private val imagenesPropias = android.util.LruCache<String, ImageBitmap>(48)
