package dev.moros.onix.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Le dice a [Balance] de qué instante de la canción es el audio que le llega. Un procesador de Media3 solo recibe
 * muestras; sin esto no puede hacer nada "en el golpe", porque trabaja medio segundo antes de que se oiga.
 */
@UnstableApi
internal class SalidaConReloj(salida: AudioSink, private val balance: Balance) : ForwardingAudioSink(salida) {
    private var origenUs = 0L

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        origenUs = outputStreamOffsetUs
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        balance.marcar((presentationTimeUs - origenUs) / 1000.0)
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun flush() {
        balance.saltar()
        super.flush()
    }
}
