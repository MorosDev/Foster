package dev.moros.onix.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.moros.onix.theme.ajustes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.io.File
import kotlin.math.abs

/** Una canción dentro de un archivo: el ID y lo necesario para encontrarla si el ID cambió. */
@Serializable
data class CancionRef(val id: Long, val titulo: String, val artista: String, val duracionMs: Long)

@Serializable
data class PlaylistRespaldo(
    val id: String,
    val nombre: String,
    val descripcion: String = "",
    val color: String? = null,
    val carpeta: String? = null,
    val reproducciones: Int = 0,
    val creador: String? = null,
    val creada: Long = 0,
    val canciones: List<CancionRef> = emptyList(),
    val quitadas: List<CancionRef> = emptyList(),
    /** Canciones de internet (en [canciones] van con su ID negativo, para el orden). */
    val remotas: List<CancionGuardada> = emptyList(),
    val mixId: String? = null,
    /** Imagen propia en JPG, como texto base64. */
    val portada: String? = null,
    /**
     * Si la portada no es una imagen: "mosaico", o "pos:<n>" = la canción n de [canciones] (por posición, porque los
     * IDs cambian de un celular a otro).
     */
    val portadaModo: String? = null,
    /** Cómo se ve por dentro (sin sus fotos: esas van en [fotosDentro]). */
    val dentro: DentroPlaylist? = null,
    /** Las fotos de adentro en JPG, como texto base64, en su orden. */
    val fotosDentro: List<String> = emptyList(),
)

@Serializable
data class PerfilRespaldo(val nombre: String, val foto: String? = null, val descripcion: String = "")

/**
 * Archivo de Foster (.onix): lleva lo que elijas — ajustes y tema, playlists, perfil —
 * firmado con el nombre de quien lo hizo.
 */
@Serializable
data class ArchivoOnix(
    val formato: String = "onix",
    val version: Int = 1,
    val creador: String = "",
    val fecha: Long = System.currentTimeMillis(),
    val perfil: PerfilRespaldo? = null,
    val ajustes: Map<String, JsonElement>? = null,
    val playlists: List<PlaylistRespaldo>? = null,
    /** Canciones con corazón (las tuyas: se re-encuentran por título, artista y duración si cambió el ID). */
    val favoritas: List<CancionRef>? = null,
)

/** Qué partes lleva un archivo exportado. */
data class PartesExportar(val ajustes: Boolean, val playlists: Boolean, val perfil: Boolean, val favoritas: Boolean = false)

object Respaldo {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; prettyPrint = true }

    /** Ajustes que viajan en el archivo (tema, apariencia y comportamiento; nunca favoritos ni cola). */
    private val clavesDeAjustes = listOf(
        "tema_activo", "fuente_encabezado", "marco_portada", "tamano_portada_2", "diseno_reproductor_2",
        "mini_girar", "mini_vuelta", "mini_relleno",
        "orden_biblioteca", "vista_biblioteca", "incluir_whatsapp", "detener_al_cerrar",
    )

    private const val CARPETA_AUTO = "Documents/Foster/"
    private const val NOMBRE_AUTO = "Foster-playlists.json"
    private var uriAuto: Uri? = null

    private fun Song.ref() = CancionRef(id, title, artist, durationMs)

    // ───────── Armar ─────────

    private fun portadaBase64(context: Context, nombre: String?): String? = nombre?.let {
        runCatching { Base64.encodeToString(PortadasDePlaylist.archivo(context, it).readBytes(), Base64.NO_WRAP) }.getOrNull()
    }

    private fun aRespaldo(context: Context, pl: Playlist, canciones: List<Song>, porId: Map<Long, Song>) = PlaylistRespaldo(
        id = pl.id,
        nombre = pl.nombre,
        descripcion = pl.descripcion,
        color = pl.color,
        carpeta = pl.carpeta,
        reproducciones = pl.reproducciones,
        creador = pl.creador,
        creada = pl.creada,
        canciones = canciones.map { it.ref() },
        quitadas = pl.quitadas.mapNotNull { porId[it]?.ref() },
        remotas = pl.remotas,
        mixId = pl.mixId,
        portada = portadaBase64(context, pl.imagenPropia),
        portadaModo = when (val e = pl.portadaElegida) {
            PortadaElegida.Mosaico -> "mosaico"
            is PortadaElegida.DeCancion -> canciones.indexOfFirst { it.id == e.id }.takeIf { it >= 0 }?.let { "pos:$it" }
            is PortadaElegida.Estilo -> e.guardada
            else -> null
        },
        dentro = pl.dentro?.copy(fotos = emptyList()),
        fotosDentro = pl.dentro?.fotos.orEmpty().mapNotNull { portadaBase64(context, it) },
    )

    suspend fun armar(
        context: Context,
        partes: PartesExportar,
        perfil: Perfil,
        playlists: List<Playlist>,
        cancionesDe: (Playlist) -> List<Song>,
        porId: Map<Long, Song>,
        favoritos: Set<Long> = emptySet(),
    ): ArchivoOnix = withContext(Dispatchers.IO) {
        val prefs = context.ajustes.data.first().asMap()
        ArchivoOnix(
            creador = perfil.nombre,
            perfil = if (partes.perfil) PerfilRespaldo(perfil.nombre, portadaBase64(context, perfil.foto), perfil.descripcion) else null,
            ajustes = if (partes.ajustes) {
                prefs.mapNotNull { (k, v) ->
                    if (k.name !in clavesDeAjustes) return@mapNotNull null
                    when (v) {
                        is String -> k.name to JsonPrimitive(v)
                        is Boolean -> k.name to JsonPrimitive(v)
                        else -> null
                    }
                }.toMap()
            } else {
                null
            },
            playlists = if (partes.playlists) playlists.map { aRespaldo(context, it, cancionesDe(it), porId) } else null,
            favoritas = if (partes.favoritas) favoritos.mapNotNull { porId[it]?.ref() } else null,
        )
    }

    fun aTexto(archivo: ArchivoOnix): String = json.encodeToString(archivo)

    suspend fun leer(context: Context, uri: Uri): ArchivoOnix? = withContext(Dispatchers.IO) {
        runCatching {
            val texto = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return@runCatching null
            json.decodeFromString<ArchivoOnix>(texto).takeIf { it.formato == "onix" }
        }.getOrNull()
    }

    suspend fun escribir(context: Context, uri: Uri, archivo: ArchivoOnix): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(aTexto(archivo).toByteArray()) } != null
        }.getOrDefault(false)
    }

    /** Archivo en la caché para compartirlo con otras apps. */
    suspend fun paraCompartir(context: Context, archivo: ArchivoOnix): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "compartir").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val nombre = (archivo.creador.ifBlank { "Foster" }).replace(Regex("[\\\\/:*?\"<>|]"), "") + ".foster"
        File(dir, nombre).apply { writeText(aTexto(archivo)) }
    }

    // ───────── Respaldo automático de playlists ─────────

    /**
     * Escribe todas las playlists en Documentos/Foster/Foster-playlists.json, fuera de la app,
     * para que sobrevivan a desinstalarla o a volver a descargar la música.
     * Necesita Android 10 o más. Devuelve true si quedó guardado.
     */
    suspend fun guardarAuto(
        context: Context,
        playlists: List<Playlist>,
        cancionesDe: (Playlist) -> List<Song>,
        porId: Map<Long, Song>,
        favoritos: Set<Long> = emptySet(),
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
            runCatching {
                val archivo = ArchivoOnix(
                    playlists = playlists.map { aRespaldo(context, it, cancionesDe(it), porId) },
                    favoritas = favoritos.mapNotNull { porId[it]?.ref() },
                )
                val uri = uriAuto ?: buscarPropio(context) ?: crearPropio(context) ?: return@runCatching false
                val ok = context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(aTexto(archivo).toByteArray()) } != null
                if (ok) uriAuto = uri
                ok
            }.getOrDefault(false).also { if (!it) uriAuto = null }
        }

    private fun coleccion(): Uri = MediaStore.Files.getContentUri("external")

    @androidx.annotation.RequiresApi(29)
    /** Solo encuentra el que creó esta instalación (Android no deja ver archivos ajenos). */
    private fun buscarPropio(context: Context): Uri? {
        val sel = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
        context.contentResolver.query(coleccion(), arrayOf(MediaStore.MediaColumns._ID), sel, arrayOf(CARPETA_AUTO, NOMBRE_AUTO), null)?.use { c ->
            if (c.moveToFirst()) return ContentUris.withAppendedId(coleccion(), c.getLong(0))
        }
        return null
    }

    @androidx.annotation.RequiresApi(29)
    private fun crearPropio(context: Context): Uri? {
        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, NOMBRE_AUTO)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH, CARPETA_AUTO)
        }
        return context.contentResolver.insert(coleccion(), valores)
    }

    // ───────── Importar ─────────

    private fun normal(texto: String): String =
        java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFKD).replace(dev.moros.onix.ui.MARCAS_DIACRITICAS, "").lowercase().trim()

    /**
     * Encuentra cada canción en tu biblioteca: primero por ID (si el título coincide), luego por
     * título + artista con duración parecida, luego solo por título y duración.
     * Las que no aparecen se quedan fuera.
     */
    fun emparejar(refs: List<CancionRef>, biblioteca: List<Song>): List<Long> {
        val porId = biblioteca.associateBy { it.id }
        val porTitulo = biblioteca.groupBy { normal(it.title) }
        fun parecida(a: Long, b: Long) = a <= 0 || b <= 0 || abs(a - b) <= 3_000
        return refs.mapNotNull { ref ->
            porId[ref.id]?.takeIf { normal(it.title) == normal(ref.titulo) }?.id
                ?: porTitulo[normal(ref.titulo)].orEmpty().let { mismos ->
                    mismos.firstOrNull { normal(it.artist) == normal(ref.artista) && parecida(it.durationMs, ref.duracionMs) }
                        ?: mismos.firstOrNull { parecida(it.durationMs, ref.duracionMs) }
                }?.id
        }.distinct()
    }

    private fun guardarImagen(context: Context, base64: String?, prefijo: String): String? = base64?.let {
        runCatching {
            val nombre = "$prefijo-${System.currentTimeMillis()}.jpg"
            PortadasDePlaylist.archivo(context, nombre).writeBytes(Base64.decode(it, Base64.DEFAULT))
            nombre
        }.getOrNull()
    }

    /**
     * La portada elegida que no es imagen. La canción va por posición en la lista del archivo; si esa no se encontró en
     * este celular, se queda la primera canción.
     */
    private fun portadaDeModo(modo: String?, refs: List<CancionRef>, canciones: List<Long>): String? = when {
        modo == "mosaico" -> PortadaElegida.Mosaico.guardada
        modo?.startsWith("estilo:") == true -> (PortadaElegida.de(modo) as? PortadaElegida.Estilo)?.guardada
        modo?.startsWith("pos:") == true -> {
            val n = modo.removePrefix("pos:").toIntOrNull()
            // Solo si cada referencia se emparejó (si no, las posiciones ya no coinciden).
            if (n != null && refs.size == canciones.size) canciones.getOrNull(n)?.let { PortadaElegida.DeCancion(it).guardada } else null
        }
        else -> null
    }

    /** Convierte las playlists del archivo en playlists tuyas; se saltan las que ya tienes (mismo ID). */
    suspend fun playlistsDe(
        context: Context,
        archivo: ArchivoOnix,
        biblioteca: List<Song>,
        existentes: List<Playlist>,
        miNombre: String,
    ): List<Playlist> = withContext(Dispatchers.IO) {
        val ya = existentes.map { it.id }.toSet()
        val autor = archivo.creador.takeIf { it.isNotBlank() && it != miNombre }
        archivo.playlists.orEmpty().filterNot { it.id in ya }.map { r ->
            // Las de internet no se emparejan: se quedan con su ID en su lugar.
            val locales = emparejar(r.canciones.filter { it.id >= 0 }, biblioteca).toMutableList()
            val deInternet = r.remotas.map { it.id }.toSet()
            val canciones = r.canciones.mapNotNull { ref -> if (ref.id in deInternet) ref.id else locales.removeFirstOrNull() }
            Playlist(
                id = r.id,
                nombre = r.nombre,
                descripcion = r.descripcion,
                color = r.color,
                canciones = canciones,
                portada = guardarImagen(context, r.portada, r.id) ?: portadaDeModo(r.portadaModo, r.canciones, canciones),
                remotas = r.remotas,
                mixId = r.mixId,
                creada = if (r.creada > 0) r.creada else System.currentTimeMillis(),
                carpeta = r.carpeta,
                reproducciones = r.reproducciones,
                creador = r.creador ?: autor,
                quitadas = emparejar(r.quitadas, biblioteca),
                // Cada foto con su número en el nombre: guardadas en el mismo milisegundo se pisarían.
                dentro = r.dentro?.copy(fotos = r.fotosDentro.mapIndexedNotNull { k, f -> guardarImagen(context, f, "${r.id}-d$k") }),
            )
        }
    }

    /** Los IDs de tu biblioteca que corresponden a los favoritos del archivo. */
    fun favoritasDe(archivo: ArchivoOnix, biblioteca: List<Song>): List<Long> = emparejar(archivo.favoritas.orEmpty(), biblioteca)

    suspend fun aplicarAjustes(context: Context, ajustes: Map<String, JsonElement>) {
        context.ajustes.edit { prefs ->
            ajustes.forEach { (clave, valor) ->
                if (clave !in clavesDeAjustes || valor !is JsonPrimitive) return@forEach
                if (valor.isString) {
                    prefs[stringPreferencesKey(clave)] = valor.content
                } else {
                    valor.booleanOrNull?.let { prefs[booleanPreferencesKey(clave)] = it }
                }
            }
        }
    }

    suspend fun aplicarPerfil(context: Context, perfil: PerfilRespaldo) {
        val store = PerfilStore(context)
        store.setNombre(perfil.nombre)
        store.setDescripcion(perfil.descripcion)
        guardarImagen(context, perfil.foto, "perfil")?.let { store.setFoto(it) }
    }
}
