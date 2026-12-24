package dev.moros.onix.playback

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dev.moros.onix.R
import dev.moros.onix.data.Descargador
import dev.moros.onix.data.ImagenRemota
import dev.moros.onix.data.LibraryPrefs
import dev.moros.onix.data.Metadatos
import dev.moros.onix.data.MusicLibrary
import dev.moros.onix.data.Radios
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.normalTexto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Los botones propios de la notificación y la pantalla de bloqueo (junto a anterior / play / siguiente):
 * - Corazón (favorita) en tus canciones; ⬇ Descargar en las de internet. Nada en las radios.
 * - Aleatorio (encendido = ícono con un punto abajo; la notificación no deja usar colores).
 */
@UnstableApi
internal class BotonesNotificacion(
    context: Context,
    private val session: MediaSession,
    private val motor: () -> Player,
    private val scope: CoroutineScope,
) {
    private val player get() = motor()

    companion object {
        const val FAVORITO = "dev.moros.onix.FAVORITO"
        const val DESCARGAR = "dev.moros.onix.DESCARGAR"
        const val ALEATORIO = "dev.moros.onix.ALEATORIO_NOTIF"
        val COMANDOS = listOf(FAVORITO, DESCARGAR, ALEATORIO)
    }

    private val app = context.applicationContext
    private val prefs = LibraryPrefs(app)
    private var favoritos: Set<Long> = emptySet()

    init {
        scope.launch { prefs.favorites.collect { favoritos = it; actualizar() } }
        actualizar()
    }

    private fun boton(nombre: String, icono: Int, accion: String) =
        CommandButton.Builder()
            .setDisplayName(nombre)
            .setIconResId(icono)
            .setSessionCommand(SessionCommand(accion, Bundle.EMPTY))
            .build()

    fun actualizar() {
        val id = player.currentMediaItem?.mediaId
        val primero = when {
            id == null || Radios.esRadio(id) -> null
            Remotas.esSoundCloud(id.removePrefix(Remotas.PREFIJO)) -> null
            id.startsWith(Remotas.PREFIJO) -> boton("Descargar", R.drawable.notif_descargar, DESCARGAR)
            id.toLongOrNull()?.let { it in favoritos } == true -> boton("Quitar de favoritas", R.drawable.notif_corazon_lleno, FAVORITO)
            else -> boton("Agregar a favoritas", R.drawable.notif_corazon, FAVORITO)
        }
        val aleatorio = if (player.shuffleModeEnabled) {
            boton("Aleatorio activado", R.drawable.notif_aleatorio_activo, ALEATORIO)
        } else {
            boton("Aleatorio", R.drawable.notif_aleatorio, ALEATORIO)
        }
        session.setCustomLayout(listOfNotNull(primero, aleatorio))
    }

    /** true = era uno de estos botones. */
    fun atender(accion: String): Boolean {
        when (accion) {
            FAVORITO -> {
                val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return true
                val nueva = id !in favoritos
                // Se pinta al instante; DataStore confirma después (y la app se entera sola).
                favoritos = if (nueva) favoritos + id else favoritos - id
                actualizar()
                scope.launch { prefs.setFavorite(id, nueva) }
            }
            ALEATORIO -> player.shuffleModeEnabled = !player.shuffleModeEnabled
            DESCARGAR -> descargar()
            else -> return false
        }
        return true
    }

    private fun descargar() {
        val item = player.currentMediaItem ?: return
        val ytId = item.mediaId.removePrefix(Remotas.PREFIJO)
        val titulo = item.mediaMetadata.title?.toString().orEmpty()
        val artista = item.mediaMetadata.artist?.toString().orEmpty()
        if (Remotas.esSoundCloud(ytId)) return
        val clave = Remotas.PREFIJO + ytId
        if (Descargador.descargas.value.any { it.activa && (it.origen == clave || it.ytId == ytId) }) {
            avisar("Ya se está descargando")
            return
        }
        scope.launch {
            // ¿Ya la tienes? (mismo título y artista en tu música).
            val yaEsta = withContext(Dispatchers.IO) {
                val buscada = normalTexto(titulo) + "|" + normalTexto(artistaPrincipal(artista))
                runCatching { MusicLibrary.load(app) }.getOrDefault(emptyList())
                    .any { normalTexto(it.title) + "|" + normalTexto(artistaPrincipal(it.artist)) == buscada }
            }
            if (yaEsta) {
                avisar("Ya la tienes descargada")
                return@launch
            }
            Descargador.agregar(
                app,
                YouTubeMusica.urlCancion(ytId),
                null,
                Descargador.CARPETA_GENERAL,
                titulo = "$titulo · $artista",
                origen = clave,
            )
            avisar("Descargando «$titulo»")
        }
    }

    private fun avisar(texto: String) {
        scope.launch(Dispatchers.Main) { Toast.makeText(app, texto, Toast.LENGTH_SHORT).show() }
    }
}

/**
 * Las portadas de la notificación y la pantalla de bloqueo: las de internet en GRANDE y recortadas cuadradas (las de
 * video vienen en 16:9 y salían con franjas). Lo demás (la portada dentro de tus archivos), como siempre.
 */
@UnstableApi
internal class CargadorPortadas(context: Context, private val scope: CoroutineScope) : BitmapLoader {
    private val base = DataSourceBitmapLoader(context.applicationContext)

    override fun supportsMimeType(mimeType: String): Boolean = base.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = base.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        if (uri.scheme != "http" && uri.scheme != "https") return base.loadBitmap(uri)
        val futuro = SettableFuture.create<Bitmap>()
        scope.launch(Dispatchers.IO) {
            val bmp = runCatching { ImagenRemota.cargar(uri.toString()) }.getOrNull()
            if (bmp == null) {
                futuro.setException(java.io.IOException("No se pudo bajar la portada"))
            } else {
                val lado = minOf(bmp.width, bmp.height)
                val cuadrada = if (bmp.width == bmp.height) bmp
                else Bitmap.createBitmap(bmp, (bmp.width - lado) / 2, (bmp.height - lado) / 2, lado, lado)
                futuro.set(cuadrada)
            }
        }
        return futuro
    }
}

/**
 * La notificación y la pantalla de bloqueo con la portada que tú le pusiste a la canción. Se resuelve aquí, y no como dirección de
 * portada en la cola, porque esa se guarda como la portada de la canción de internet.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class PortadaPropiaPrimero(
    private val context: Context, private val scope: CoroutineScope, private val base: BitmapLoader,
    /** La que suena (se pregunta desde el hilo principal, que es donde la sesión pide la imagen). */
    private val sonando: () -> String?,
) : BitmapLoader by base {
    private var ultima: Pair<String, ListenableFuture<Bitmap>>? = null

    override fun loadBitmapFromMetadata(metadata: androidx.media3.common.MediaMetadata): ListenableFuture<Bitmap>? {
        val id = sonando()?.let(Metadatos::idDeMedia)?.takeIf { Metadatos.de(context, it).portada } ?: return base.loadBitmapFromMetadata(metadata)
        val foto = Metadatos.archivoPortada(context, id)
        // Se pide de nuevo en cada pausa: la misma respuesta mientras la foto sea la misma.
        val clave = "$id@${foto.lastModified()}"
        ultima?.takeIf { it.first == clave }?.let { return it.second }
        val futuro = SettableFuture.create<Bitmap>()
        scope.launch(Dispatchers.IO) {
            val bmp = runCatching { android.graphics.BitmapFactory.decodeFile(foto.path) }.getOrNull()
            if (bmp == null) futuro.setException(java.io.IOException("No se pudo leer la portada")) else futuro.set(bmp)
        }
        ultima = clave to futuro
        return futuro
    }
}
