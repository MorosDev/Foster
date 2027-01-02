package dev.moros.onix.juego

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PedazoExactoTest {
    private val hz = 44_100

    private fun oye(p: PedazoExacto, muestras: ShortArray, porVez: Int = 1000): ShortArray {
        val salen = ArrayList<Short>()
        for (i in muestras.indices step porVez) {
            val parte = muestras.copyOfRange(i, minOf(i + porVez, muestras.size))
            val b = ByteBuffer.allocateDirect(parte.size * 2).order(ByteOrder.nativeOrder())
            parte.forEach(b::putShort)
            b.flip()
            p.queueInput(b)
            assertEquals("se lo come completo", 0, b.remaining())
            val o = p.output.order(ByteOrder.nativeOrder())
            while (o.hasRemaining()) salen += o.short
        }
        return salen.toShortArray()
    }

    private fun listo(dura: Long) = PedazoExacto().apply { duraMs = dura; configure(AudioFormat(hz, 2, C.ENCODING_PCM_16BIT)); flush() }
    private fun tono(segundos: Int) = ShortArray(hz * 2 * segundos) { if (it / 40 % 2 == 0) 9000 else -9000 }

    @Test fun suenaExactoYTiraElSilencio() {
        val p = listo(1_000)
        val sale = oye(p, ShortArray(hz * 2 * 3 + 2 * 777) + tono(5))
        assertEquals("solo tira el silencio", hz * 2 * 5, sale.size)
        val ultima = sale.indexOfLast { it.toInt() != 0 } / 2 * 1000.0 / hz
        assertEquals(1_000.0, ultima, 3.0)
        assertTrue("arranca luego luego", sale.take(hz / 20 * 2).any { it > 8000 })
    }

    @Test fun cadaVezEmpiezaDeCero() {
        val p = listo(1_000)
        oye(p, tono(4))
        p.duraMs = 3_000
        p.flush()
        val sale = oye(p, tono(5))
        assertEquals(3_000.0, sale.indexOfLast { it.toInt() != 0 } / 2 * 1000.0 / hz, 3.0)
    }

    @Test fun unaMuyCalladaNoSeEsperaPorSiempre() {
        val sale = oye(listo(1_000), ShortArray(hz * 2 * 25) { if (it / 40 % 2 == 0) 90 else -90 }, porVez = 4000)
        assertTrue(sale.size >= hz * 2 * 4)
    }

    @Test fun lasBarrasVanConElSonido() {
        val p = listo(6_000)
        oye(p, tono(2) + ShortArray(hz * 2 * 2))
        assertTrue(p.fuerza(1_000) > 0.9f)
        assertEquals(0f, p.fuerza(3_000), 0.01f)
        assertEquals("todavía no llega ahí", 0f, p.fuerza(5_000), 0f)
    }
}
