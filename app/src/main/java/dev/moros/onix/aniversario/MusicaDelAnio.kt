package dev.moros.onix.aniversario

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.moros.onix.data.Song
import dev.moros.onix.data.esRemota
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * La música de "Tu año en Foster": un reproductor APARTE (no toca tu cola). Cada pantalla pide su canción; suena desde
 * el coro (≈35 % de la canción) y entre una y otra hay fundido. Solo archivos tuyos (las de internet necesitarían el
 * servicio): si la pedida es de internet, se usa [respaldo]. Sin foco de audio propio: OnixApp pausa tu música antes.
 */
class MusicaDelAnio(context: Context, private val respaldo: Song?) {
    /** Su propio alcance: sigue vivo para apagarse con fundido aunque la pantalla ya se haya ido. */
    private val alcance = CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    private val exo: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        .build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
        }
    private var actual: Long? = null
    private var trabajo: Job? = null

    /** Cambia a [song] (o al respaldo) con fundido. Si ya suena esa, no hace nada. */
    fun tocar(song: Song?) {
        val s = song?.takeIf { !it.esRemota } ?: respaldo?.takeIf { !it.esRemota } ?: return
        if (s.id == actual) return
        actual = s.id
        trabajo?.cancel()
        trabajo = alcance.launch {
            fundir(exo.volume, 0f, 600)
            exo.setMediaItem(MediaItem.fromUri(s.uri))
            exo.prepare()
            val dur = s.durationMs.takeIf { it > 0 } ?: 180_000L
            exo.seekTo((dur * 0.35).toLong())
            exo.play()
            fundir(0f, 0.85f, 1400)
        }
    }

    private suspend fun fundir(de: Float, a: Float, ms: Int) {
        val pasos = (ms / 40).coerceAtLeast(1)
        for (i in 1..pasos) {
            exo.volume = de + (a - de) * i / pasos
            delay(40)
        }
    }

    /** Se apaga con fundido y libera el reproductor. */
    fun terminar(alFinal: () -> Unit = {}) {
        trabajo?.cancel()
        alcance.launch {
            runCatching { fundir(exo.volume, 0f, 800) }
            exo.release()
            alFinal()
            alcance.coroutineContext[Job]?.cancel()
        }
    }
}
