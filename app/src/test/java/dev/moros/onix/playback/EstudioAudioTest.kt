package dev.moros.onix.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class EstudioAudioTest {
    private fun medir(c: CurvaPro, hz: Int, compensar: Boolean = false, fs: Int = 48000): Double {
        val m = MotorFoster(fs)
        m.ajustar(CurvaFoster(emptyList(), 0f, 0f, 1f, c, compensar))
        var entrada = 0.0
        var salida = 0.0
        repeat(fs) { j ->
            val x = (1000 * sin(2 * PI * j * hz / fs)).toFloat()
            m.procesar(x, 0f)
            if (j >= fs / 2) {
                entrada += x * x
                salida += m.izquierda * m.izquierda
            }
        }
        assertEquals(0f, m.derecha, 0f)
        return 10 * log10(salida / entrada)
    }

    @Test fun centrosGraficosYCurvasPlanas() {
        for (n in listOf(10, 15, 31)) {
            val c = CurvaPro.crear(n)
            assertEquals(n, c.puntos.size)
            assertTrue(c.puntos.zipWithNext().all { (a,b) -> a.hz < b.hz })
            assertTrue(CurvaFoster(listOf(6f), 0f, 0f, 1f, c).plana)
            val i = n / 2
            val eq = c.copy(puntos = c.puntos.mapIndexed { j, b -> if (i == j) b.copy(db = -6f) else b })
            assertEquals(-6.0, medir(eq, eq.puntos[i].hz), 0.05)
        }
    }

    @Test fun frecuenciaQYCurvaCoincidenConElAudio() {
        val amplia = CurvaPro(0, listOf(BandaPro(1000, 8f, 0.5f)))
        val fina = CurvaPro(0, listOf(BandaPro(1000, 8f, 9f)))
        assertTrue(medir(amplia, 1500) > medir(fina, 1500) + 3)
        for (fs in listOf(44100, 48000, 96000)) {
            for (hz in listOf(500, 1000, 1500)) {
                assertEquals(RespuestaEq(fina, fs).db(hz.toDouble()).toDouble(), medir(fina, hz, fs = fs), 0.05)
            }
        }
        assertEquals(0.0, medir(fina, 1000, true), 0.05)
    }

    @Test fun laCompensacionConsideraLaSumaDeRealces() {
        val c = CurvaPro(0, listOf(BandaPro(800, 6f), BandaPro(800, 5f), BandaPro(800, -6f, activa = false)))
        assertEquals(11f, RespuestaEq(c).margen(), 0.01f)
        assertEquals(0.0, medir(c, 800, true), 0.05)
        assertEquals(0.0, medir(CurvaPro(0, listOf(BandaPro(16000, 12f))), 1000, fs = 16000), 0.01)
    }

    @Test fun espectroEstereoNoPierdeLaContrafaseNiConsumeElBuffer() {
        val c = CapturaAudio()
        val fft = AnalizadorFoster()
        val buffer = ByteBuffer.allocateDirect(4 * N_FFT).order(ByteOrder.nativeOrder())
        repeat(N_FFT) { i ->
            val x = (16000 * sin(2 * PI * 1000 * i / 48000)).toInt()
            buffer.putShort(x.toShort()).putShort((-x).toShort())
        }
        buffer.flip()
        c.recibir(this, buffer, 48000)
        assertEquals(0, buffer.position())
        val datos = fft.leer(c)
        val pico = datos.indices.maxBy { datos[it] }
        assertEquals((log10(1000.0 / 20) * datos.size / 3).toInt(), pico)
        assertTrue(datos[pico] > 0.8f)
        assertEquals(48000, fft.frecuencia)
    }

    @Test fun cambiosRapidosCon31BandasNoDesbordanNiDejanAudioAlApagar() {
        val m = MotorFoster(48000)
        val c = CurvaPro.crear(31)
        repeat(100) { bloque ->
            val curva = c.copy(puntos = c.puntos.mapIndexed { j, b -> b.copy(db = if ((j + bloque) % 3 == 0) -12f else 12f) })
            m.ajustar(CurvaFoster(emptyList(), 0f, 1f, 2f, curva))
            repeat(256) { i ->
                m.procesar(if (i % 11 == 0) 32767f else -32768f, 20000f)
                assertTrue(abs(m.izquierda) < 32768f && abs(m.derecha) < 32768f)
            }
        }
        m.ajustar(CurvaFoster.neutra)
        repeat(1024) { m.procesar(50f, 20f) }
        assertFalse(m.activo)
        assertEquals(50f, m.izquierda, 0f)
        assertEquals(20f, m.derecha, 0f)
    }
}
