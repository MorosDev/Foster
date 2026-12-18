package dev.moros.onix.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Song(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    /** Cuándo llegó el archivo al celular (segundos), para "recién agregadas". */
    val dateAdded: Long = 0,
    /** Carpeta del archivo, como "Download/REAL ☁️/" (en Android 9 o menos, la ruta completa). */
    val carpeta: String = "",
)

fun songUri(id: Long): Uri =
    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

/** Lee la música del almacenamiento compartido (lo mismo que ven otros reproductores). */
object MusicLibrary {

    private val carpetaColumna: String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.RELATIVE_PATH
        } else {
            @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA
        }

    /** Menos de esto se considera tono, nota de voz o sonido suelto. */
    private const val DURACION_MINIMA_MS = 30_000L

    suspend fun load(context: Context, incluirWhatsApp: Boolean = false): List<Song> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            carpetaColumna,
        )
        // Fuera tonos cortos y audios de WhatsApp (notas de voz, audios reenviados).
        val carpeta = carpetaColumna
        val sinWhatsApp = "AND ${MediaStore.Audio.Media.DISPLAY_NAME} NOT LIKE 'AUD-%-WA%' " +
            "AND ${MediaStore.Audio.Media.DISPLAY_NAME} NOT LIKE 'PTT-%-WA%' " +
            "AND ($carpeta IS NULL OR $carpeta NOT LIKE '%WhatsApp%')"
        // Fuera también los tonos que hiciste con Foster ("Usar como tono": se guardan en Ringtones/Foster, etc.).
        // Las carpetas viejas (Ónix) también: los tonos hechos antes del cambio de nombre siguen ahí.
        val sinTonosDeOnix = "AND ($carpeta IS NULL OR ($carpeta NOT LIKE 'Ringtones/Ónix%' AND $carpeta NOT LIKE 'Notifications/Ónix%' " +
            "AND $carpeta NOT LIKE 'Alarms/Ónix%' AND $carpeta NOT LIKE 'Ringtones/Foster%' " +
            "AND $carpeta NOT LIKE 'Notifications/Foster%' AND $carpeta NOT LIKE 'Alarms/Foster%')) "
        val selection = "${MediaStore.Audio.Media.DURATION} >= ? " + sinTonosDeOnix + if (incluirWhatsApp) "" else sinWhatsApp
        val args = arrayOf(DURACION_MINIMA_MS.toString())
        val order = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val songs = mutableListOf<Song>()
        context.contentResolver.query(collection, projection, selection, args, order)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val addedCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val carpetaCol = c.getColumnIndexOrThrow(carpetaColumna)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val artista = c.getString(artistCol)?.let(::repararTexto)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: ""
                songs += Song(
                    id = id,
                    uri = songUri(id),
                    title = c.getString(titleCol)?.let(::repararTexto)?.let(::limpiarTitulo)?.let { sinArtista(it, artista) }
                        ?.takeIf { it.isNotBlank() } ?: "Sin título",
                    artist = artista,
                    album = c.getString(albumCol)?.let(::repararTexto) ?: "",
                    durationMs = c.getLong(durCol),
                    dateAdded = c.getLong(addedCol),
                    carpeta = c.getString(carpetaCol)?.let { valor ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) valor else valor.substringBeforeLast('/') + "/"
                    } ?: "",
                )
            }
        }
        songs
    }
}

private val numeroInicial = Regex("""^\s*\d{1,3}\s*[-–.)]\s*""")
private val etiquetasDeVideo = Regex(
    """\s*[(\[](official\s*(music\s*)?(video|audio|visualizer)|lyric\s*video|lyrics?|video\s*oficial|audio\s*oficial|visualizer|letra)[)\]]""",
    RegexOption.IGNORE_CASE,
)

/**
 * Quita lo que ensucia los nombres que deja yt-dlp: el número al inicio ("33 - ")
 * y etiquetas como "(Official Video)". Solo cambia cómo se muestra; el archivo no se toca.
 */
fun limpiarTitulo(titulo: String): String =
    titulo.replace(numeroInicial, "").replace(etiquetasDeVideo, "").trim()

/**
 * Quita el artista repetido en el título, como lo dejan los videos: "Christian Nodal - Adiós Amor" → "Adiós Amor",
 * "Culpable Soy Yo - Gera MX" → "Culpable Soy Yo". Solo si el artista de la canción coincide (no toca
 * "Charles Ans x Neto Peña - …" si el artista es otro). Solo cambia cómo se muestra.
 */
fun sinArtista(titulo: String, artista: String): String {
    if (artista.isBlank() || " - " !in titulo) return titulo
    val a = normalTexto(artistaPrincipal(artista))
    if (a.isEmpty()) return titulo
    val antes = titulo.substringBefore(" - ")
    val despues = titulo.substringAfterLast(" - ")
    return when {
        normalTexto(antes).startsWith(a) -> titulo.substringAfter(" - ").trim()
        normalTexto(despues) == a -> titulo.substringBeforeLast(" - ").trim()
        else -> titulo
    }.ifBlank { titulo }
}

private val cp1252 = java.nio.charset.Charset.forName("windows-1252")
private val senalesDeError = listOf("â€", "Ã", "Â")

/**
 * Corrige texto UTF-8 que Android leyó como Windows-1252 ("Paâ€™" → "Pa’").
 * Solo se aplica si el texto tiene las marcas típicas del error y el resultado es válido.
 */
fun repararTexto(texto: String): String {
    if (senalesDeError.none { it in texto }) return texto
    return try {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        decoder.decode(java.nio.ByteBuffer.wrap(texto.toByteArray(cp1252))).toString()
    } catch (e: Exception) {
        texto
    }
}

/** Nombre visible de una carpeta: "Download/REAL ☁️/" → "REAL ☁️". */
fun nombreDeCarpeta(carpeta: String): String = carpeta.trimEnd('/').substringAfterLast('/')

/** Carpeta de arriba: "Download/REAL ☁️/" → "Download/". */
fun carpetaPadre(carpeta: String): String {
    val sin = carpeta.trimEnd('/')
    return if ('/' in sin) sin.substringBeforeLast('/') + "/" else sin + "/"
}

// ───────── Texto con cualquier Unicode (emojis, letras de adorno, otros idiomas) ─────────

/** Los "caracteres" como los ve una persona (un emoji con tono de piel o una familia cuenta como uno). */
private fun grafemas(texto: String): List<String> {
    val it = java.text.BreakIterator.getCharacterInstance()
    it.setText(texto)
    val r = ArrayList<String>()
    var inicio = it.first()
    var fin = it.next()
    while (fin != java.text.BreakIterator.DONE) {
        r += texto.substring(inicio, fin)
        inicio = fin
        fin = it.next()
    }
    return r
}

/** Recorta a [n] caracteres sin partir un emoji ni una letra especial a la mitad. */
fun String.tomar(n: Int): String {
    if (length <= n) return this
    return grafemas(this).take(n).joinToString("")
}

/** La inicial para un círculo o portada: la primera letra o número (de cualquier alfabeto); si no hay, el primer emoji. */
fun inicial(texto: String): String {
    val gs = grafemas(texto.trim())
    val letra = gs.firstOrNull { g -> Character.isLetterOrDigit(g.codePointAt(0)) }
    return (letra ?: gs.firstOrNull { it.isNotBlank() })?.uppercase() ?: "·"
}
