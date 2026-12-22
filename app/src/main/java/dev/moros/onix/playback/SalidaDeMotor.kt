package dev.moros.onix.playback

import android.media.AudioDeviceInfo
import android.media.AudioTrack
import androidx.media3.common.AudioAttributes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.lang.ref.WeakReference

/** Media3 crea y libera la pista en su hilo. Consultamos la ruta efectiva, no los dispositivos conectados. */
@UnstableApi
internal class SalidaDeMotor : DefaultAudioSink.AudioTrackProvider, RelojEspectro {
    @Volatile override var volumen = 1f

    override fun posicion(): Long? = runCatching {
        val audio = pista?.get() ?: return null
        if (audio.playState != AudioTrack.PLAYSTATE_PLAYING) -1L
        else audio.playbackHeadPosition.toLong() and 0xffffffffL
    }.getOrNull()

    @Volatile private var pista: WeakReference<AudioTrack>? = null

    override fun getAudioTrack(
        config: AudioSink.AudioTrackConfig,
        attributes: AudioAttributes,
        sessionId: Int,
    ): AudioTrack = DefaultAudioSink.AudioTrackProvider.DEFAULT.getAudioTrack(config, attributes, sessionId)
        .also { pista = WeakReference(it) }

    fun salida(): SalidaAudio? = runCatching { pista?.get()?.routedDevice }.getOrNull()?.let { SalidaAudio.de(it) }

    fun actual(): SalidaAutomix? {
        val dispositivo = runCatching { pista?.get()?.routedDevice }.getOrNull() ?: return null
        val nombre = when (dispositivo.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_HEARING_AID -> "Bluetooth"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "Altavoz"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Cable"
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
            else -> "Salida ${dispositivo.type}"
        }
        return SalidaAutomix(dispositivo.id, dispositivo.type, nombre)
    }
}
