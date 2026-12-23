package dev.moros.onix.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

/**
 * Automix cambia la velocidad varias veces mientras la canción suena. Hubo versiones de Media3 cuyo Sonic se salía de su
 * memoria al vaciarse justo en uno de esos cambios, y la música se detenía sola: esto avisa si una versión lo trae de vuelta.
 */
class CambioDeTempoTest {
    private val formato = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)

    private fun ruido(r: Random, cuadros: Int): ByteBuffer {
        val b = ByteBuffer.allocateDirect(cuadros * 4).order(ByteOrder.nativeOrder())
        repeat(cuadros * 2) { b.putShort(r.nextInt(-9_000, 9_000).toShort()) }
        b.flip()
        return b
    }

    @Test
    fun cambiarLaVelocidadMuchasVecesNoTruena() {
        val r = Random(1)
        var caidas = 0
        repeat(1_000) {
            val p = SonicAudioProcessor()
            var v = if (r.nextBoolean()) 1f / (1 + r.nextFloat() * .08f) else 1 + r.nextFloat() * .08f
            p.setSpeed(v)
            p.configure(formato)
            p.flush()
            // Casi 1×: Sonic se hace a un lado y no hay nada que probar.
            if (!p.isActive) return@repeat
            try {
                for (vuelta in 0 until r.nextInt(3, 12)) {
                    repeat(r.nextInt(1, 14)) {
                        p.queueInput(ruido(r, r.nextInt(64, 2_400)))
                        if (r.nextInt(3) > 0) p.output
                    }
                    // Como lo vacía el reproductor: insiste hasta que diga que ya terminó.
                    p.queueEndOfStream()
                    var vueltas = 0
                    while (!p.isEnded && vueltas++ < 20) if (!p.output.hasRemaining()) p.queueEndOfStream()
                    if (!p.isEnded) throw IndexOutOfBoundsException("nunca terminó de vaciarse")
                    v = if (r.nextInt(5) == 0) 1f else v + (1 - v) * .2f
                    p.setSpeed(v)
                    p.configure(formato)
                    p.flush()
                    if (!p.isActive) break
                }
            } catch (_: IndexOutOfBoundsException) {
                caidas++
            }
        }
        assertEquals("veces que se habría detenido la música", 0, caidas)
    }
}
