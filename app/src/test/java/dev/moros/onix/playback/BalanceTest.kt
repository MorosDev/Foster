package dev.moros.onix.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import com.google.common.collect.ImmutableList
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class BalanceTest {
    @Test fun media3PuedePedirSalidaAntesDeLaPrimeraMuestraYTrasReiniciar() {
        val balance = Balance()
        val cadena = AudioProcessingPipeline(ImmutableList.of<AudioProcessor>(balance))
        val formato = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        repeat(3) {
            cadena.configure(formato)
            cadena.flush()
            assertTrue(cadena.isOperational)
            // DefaultAudioSink consulta getOutput() antes de enviar el primer bloque de PCM.
            assertFalse(cadena.output.hasRemaining())
            cadena.queueInput(AudioProcessor.EMPTY_BUFFER)
            assertFalse(cadena.output.hasRemaining())
            val muestras = byteArrayOf(0, 1, 2, 3, -1, 0, 4, 5)
            val entrada = ByteBuffer.allocateDirect(muestras.size).order(ByteOrder.nativeOrder())
            entrada.put(muestras)
            entrada.flip()
            cadena.queueInput(entrada)
            assertFalse(entrada.hasRemaining())
            val salida = ByteArray(muestras.size)
            cadena.output.get(salida)
            assertArrayEquals(muestras, salida)
            assertFalse(cadena.output.hasRemaining())
            cadena.queueEndOfStream()
            assertTrue(cadena.isEnded)
            cadena.reset()
        }
    }

    @Test fun ignoraVaciosConYsinFiltroYConservaElBalance() {
        val balance = Balance()
        balance.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        balance.flush()
        for (recorte in listOf(0f, 0.82f, 0f)) {
            balance.recorte = recorte
            balance.queueInput(AudioProcessor.EMPTY_BUFFER)
            assertFalse(balance.output.hasRemaining())
        }
        balance.valor = -0.5f
        val entrada = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        entrada.putShort(1000).putShort(-2000)
        entrada.flip()
        balance.queueInput(entrada)
        val salida = balance.output
        assertEquals(1000, salida.short.toInt())
        assertEquals(-1000, salida.short.toInt())
    }
}
