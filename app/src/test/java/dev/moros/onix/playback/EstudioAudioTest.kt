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
    @Test fun elRuidoLlenaLas72BarrasYElSilencioNoInventaEnergia() {
        for (fs in listOf(44100, 48000, 96000)) {
            val c = CapturaAudio()
            val buffer = ByteBuffer.allocate(4 * N_FFT)
            c.recibir(this, buffer, fs)
            assertTrue(AnalizadorFoster().leer(c).all { it == 0f })
            kotlin.random.Random(42).nextBytes(buffer.array())
            c.recibir(this, buffer, fs)
            val niveles = AnalizadorFoster().leer(c)
            assertEquals(72, niveles.size)
            assertTrue("Hay huecos a $fs Hz", niveles.all { it > 0f })
        }
    }

    private class Reloj(var fotogramas: Long, override var volumen: Float = 1f) : RelojEspectro {
        override fun posicion() = fotogramas
    }

    private fun tono(hz: Int, fs: Int, n: Int = N_FFT): ByteBuffer {
        val buffer = ByteBuffer.allocate(4 * n)
        repeat(n) { i ->
            val x = (16000 * sin(2 * PI * hz * i / fs)).toInt().toShort()
            buffer.putShort(x).putShort(x)
        }
        buffer.flip()
        return buffer
    }

    private fun barra(hz: Int) = (log10(hz / 20.0) * 72 / 3).toInt()

    @Test fun elEspectroSigueElCabezalYDescartaDatosAnterioresAlSalto() {
        val c = CapturaAudio()
        val reloj = Reloj(N_FFT.toLong())
        c.recibir(this, tono(500, 48000), 48000, 0, reloj)
        c.recibir(this, tono(4000, 48000, 24000), 48000, 0, reloj)
        var niveles = AnalizadorFoster().leer(c)
        assertTrue(niveles[barra(500)] > 0.8f)
        assertTrue(niveles[barra(4000)] < 0.1f)
        reloj.fotogramas += 24000
        niveles = AnalizadorFoster().leer(c)
        assertTrue(niveles[barra(4000)] > 0.8f)
        reloj.fotogramas = 256
        c.recibir(Any(), tono(500, 48000, 256), 48000, 0, reloj)
        assertTrue(AnalizadorFoster().leer(c).all { it == 0f })
    }

    @Test fun automixConservaAmbosEspectrosConBloquesAlternosYDistintoMuestreo() {
        val c = CapturaAudio()
        val a = Reloj(N_FFT.toLong(), 0.8f)
        val b = Reloj(N_FFT.toLong(), 0.6f)
        repeat(8) {
            c.recibir(a, tono(750, 48000, 512), 48000, 0, a)
            c.recibir(b, tono(2756, 44100, 512), 44100, 1, b)
        }
        val niveles = AnalizadorFoster().leer(c)
        assertTrue(niveles[barra(750)] > 0.7f)
        assertTrue(niveles[barra(2756)] > 0.7f)
        b.volumen = 0f
        assertTrue(AnalizadorFoster().leer(c)[barra(2756)] < 0.1f)
        a.fotogramas = -1
        assertTrue(AnalizadorFoster().leer(c).all { it == 0f })
    }

    @Test fun originalTrasUnSaltoRespetaElMargenDesdeLaPrimeraMuestra() {
        val ab = ComparadorFoster(48000)
        ab.configurar(EscuchaEstudio.A_NIVELADA, 0.25f)
        ab.procesar(10000f, -10000f, 9000f, 9000f)
        assertEquals(2500f, ab.izquierda, 0.01f)
        assertEquals(-2500f, ab.derecha, 0.01f)
    }

    @Test fun comparaLaMismaMusicaAtenuandoSoloLaVersionMasFuerte() {
        for (ganancia in listOf(0.25f, 2f)) {
            val ab = ComparadorFoster(48000)
            val menor = 1000f * min(1f, ganancia)
            var n = 0
            for (modo in listOf(EscuchaEstudio.B_NIVELADA, EscuchaEstudio.A_NIVELADA,
                EscuchaEstudio.B_NIVELADA, EscuchaEstudio.ORIGINAL, EscuchaEstudio.NORMAL)) {
                ab.configurar(modo)
                var pico = 0f
                repeat(48000) { i ->
                    val x = (1000 * sin(2 * PI * 1000 * n++ / 48000)).toFloat()
                    ab.procesar(x, -x, x * ganancia, -x * ganancia)
                    assertTrue(abs(ab.izquierda) <= 1000f * max(1f, ganancia) + 0.01f)
                    if (i >= 47040) pico = max(pico, abs(ab.izquierda))
                }
                val meta = when (modo) {
                    EscuchaEstudio.NORMAL -> 1000f * ganancia
                    EscuchaEstudio.ORIGINAL -> 1000f
                    else -> menor
                }
                assertEquals(meta, pico, meta * 0.01f)
            }
            assertFalse(ab.configurar(EscuchaEstudio.NORMAL))
        }
    }

    @Test fun laComparacionSeFijaYNoSigueALaMusica() {
        val ab = ComparadorFoster(48000)
        ab.configurar(EscuchaEstudio.B_NIVELADA)
        fun sonar(segundos: Int, b: Float): Float {
            var pico = 0f
            repeat(48000 * segundos) { i ->
                val x = (1000 * sin(2 * PI * 440 * i / 48000)).toFloat()
                ab.procesar(x, x, x * b, x * b)
                if (i >= 48000 * segundos - 960) pico = max(pico, abs(ab.izquierda))
            }
            return pico
        }
        assertEquals(1000f, sonar(7, 2f), 10f)
        assertTrue(ab.fija)
        // La música cambia (B ahora 4 veces más fuerte que A): la ganancia ya no se mueve.
        assertEquals(2000f, sonar(2, 4f), 20f)
        // Otra curva: se vuelve a medir.
        ab.configurar(EscuchaEstudio.B_NIVELADA, 1f, Any())
        assertEquals(1000f, sonar(7, 4f), 10f)
    }

    @Test fun moverUnaBandaEstrechaDeGravesNoCortaElBancoSaliente() {
        val m = MotorFoster(48000)
        var anterior = 0f
        repeat(48000) { n ->
            if (n % 256 == 0) {
                val pro = CurvaPro(0, listOf(BandaPro(50 + (n / 256) % 21, 12f, 12f)))
                m.ajustar(CurvaFoster(emptyList(), 0f, 0f, 1f, pro, true))
            }
            val x = (8000 * sin(2 * PI * n * 60 / 48000)).toFloat()
            m.procesar(x, x)
            assertTrue(abs(m.izquierda - anterior) < 100f)
            anterior = m.izquierda
        }
    }
}
