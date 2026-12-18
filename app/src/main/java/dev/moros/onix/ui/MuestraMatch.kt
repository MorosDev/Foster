package dev.moros.onix.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.playback.Fuentes
import kotlinx.coroutines.delay

/** La muestra nunca se inserta en la cola. El reproductor se crea solo al pedir audio. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class MuestraMatch(private val context: Context) {
    private var motor: ExoPlayer? = null
    var activa by mutableStateOf(false)
        private set
    var posicion by mutableLongStateOf(0L)
        private set
    var duracion by mutableLongStateOf(30_000L)
        private set

    fun alternar(c: Recomendacion, repetir: Boolean = false) {
        val id = c.ytId ?: return
        val p = motor ?: ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(Fuentes.fabrica(context)))
            .build().also { nuevo ->
                motor = nuevo
                nuevo.setAudioAttributes(AudioAttributes.DEFAULT, true)
                nuevo.setHandleAudioBecomingNoisy(true)
                nuevo.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        activa = false
                        Toast.makeText(context, "No se pudo escuchar la muestra", Toast.LENGTH_SHORT).show()
                    }
                    override fun onEvents(player: Player, events: Player.Events) {
                        activa = player.playWhenReady && player.playbackState != Player.STATE_ENDED &&
                            player.playbackState != Player.STATE_IDLE
                        actualizar()
                    }
                })
            }
        if (p.currentMediaItem?.mediaId != id || p.playerError != null) {
            val clip = MediaItem.ClippingConfiguration.Builder().setEndPositionMs(30_000L).build()
            p.setMediaItem(MediaItem.Builder().setMediaId(id).setUri(Remotas.uriDe(id)).setClippingConfiguration(clip).build())
            p.prepare()
        } else if (repetir || p.playbackState == Player.STATE_ENDED) p.seekTo(0)
        else if (p.playWhenReady) { p.pause(); return }
        p.play()
    }

    fun actualizar() {
        val p = motor ?: return
        duracion = p.duration.takeIf { it > 0 }?.coerceAtMost(30_000L) ?: 30_000L
        posicion = p.currentPosition.coerceIn(0L, duracion)
    }

    fun detener() {
        motor?.release()
        motor = null
        activa = false
        posicion = 0L
        duracion = 30_000L
    }
}

@Composable
internal fun rememberMuestraMatch(): MuestraMatch {
    val app = LocalContext.current.applicationContext
    val muestra = remember(app) { MuestraMatch(app) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo, muestra) {
        val observer = LifecycleEventObserver { _, evento -> if (evento == Lifecycle.Event.ON_STOP) muestra.detener() }
        ciclo.addObserver(observer)
        onDispose { ciclo.removeObserver(observer); muestra.detener() }
    }
    LaunchedEffect(muestra.activa) {
        while (muestra.activa) { muestra.actualizar(); delay(200) }
    }
    return muestra
}
