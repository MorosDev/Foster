package dev.moros.onix.ui

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.moros.onix.data.HacerVersos
import dev.moros.onix.data.OrillasSuaves
import dev.moros.onix.playback.Fuentes

/**
 * El pedazo de canción que acompaña a los versos mientras se escogen los estilos, dando vueltas y con las mismas orillas suaves que va a llevar el
 * video. Es un reproductor aparte: la cola y la canción de la app no se enteran.
 */
@OptIn(UnstableApi::class)
internal class SonidoDeVersos(private val context: Context) {
    private var motor: ExoPlayer? = null
    private var duraMs = 0L
    /** No se pudo leer la canción. */
    var fallo by mutableStateOf(false)
        private set

    fun pon(uri: Uri, desde: Long, hasta: Long) {
        quita()
        duraMs = hasta - desde
        val tramo = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(desde).setEndPositionMs(hasta).build()
        motor = ExoPlayer.Builder(context).setMediaSourceFactory(HacerVersos.medios(Fuentes.fabrica(context))).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) { quita(); fallo = true }
            })
            setMediaItem(MediaItem.Builder().setUri(uri).setClippingConfiguration(tramo).build())
            prepare()
        }
    }

    fun anda(si: Boolean) { motor?.playWhenReady = si }

    /** Por dónde va el pedazo, o null si no está sonando. De paso le pone el volumen que le toca ahí. */
    fun posicion(): Long? {
        val m = motor?.takeIf { it.isPlaying } ?: return null
        val va = m.currentPosition
        m.volume = OrillasSuaves.fuerza(va * 1000, duraMs * 1000)
        return va
    }

    fun quita() {
        motor?.release()
        motor = null
        fallo = false
    }
}
