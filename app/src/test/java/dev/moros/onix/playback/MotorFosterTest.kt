package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class MotorFosterTest {
    private fun curva(
        bandas: List<Float> = emptyList(), previo: Float = 0f, graves: Float = 0f, ancho: Float = 1f,
    ) = CurvaFoster(bandas, previo, graves, ancho, compensar = false)

    private fun respuesta(c: CurvaFoster, hz: Int, amplitud: Float = 1000f, fs: Int = 48000): Double {
        val motor = MotorFoster(fs)
        motor.ajustar(c)
        var entrada = 0.0
        var salida = 0.0
        repeat(fs) { i ->
            val x = (amplitud * sin(2.0 * PI * hz * i / fs)).toFloat()
            motor.procesar(x, 0f)
            assertEquals(0f, motor.derecha, 0.001f)
            if (i >= fs / 2) {
                entrada += x * x
                salida += motor.izquierda * motor.izquierda
            }
        }
        return 10 * log10(salida / entrada)
    }

    @Test fun neutroConservaHastaLosExtremosDePcm() {
        val motor = MotorFoster(44100)
        motor.ajustar(curva())
        assertFalse(motor.activo)
        for (i in -32768..32767) {
            motor.procesar(i.toFloat(), (-i - 1).toFloat())
            assertEquals(i.toFloat(), motor.izquierda, 0f)
            assertEquals((-i - 1).toFloat(), motor.derecha, 0f)
        }
    }

    @Test fun cadaBandaRespetaLosDecibeliosEnSuCentro() {
        for (fs in listOf(44100, 48000, 96000)) {
            CurvaFoster.frecuencias.forEachIndexed { indice, hz ->
                for (db in listOf(-6f, 6f)) {
                    val c = curva(List(5) { if (it == indice) db else 0f })
                    assertEquals("$fs Hz, banda $hz", db.toDouble(), respuesta(c, hz, fs = fs), 0.05)
                }
            }
        }
        assertEquals(-9.0, respuesta(curva(previo = -9f), 1000), 0.01)
    }

    @Test fun elRefuerzoPrefiereGravesSuaves() {
        val c = curva(graves = 1f)
        val suave = respuesta(c, 50)
        val fuerte = respuesta(c, 50, 26000f)
        assertTrue(suave > 4.5)
        assertTrue(fuerte < 1.5)
        assertTrue(abs(respuesta(c, 6000)) < 0.2)
    }

    @Test fun amplitudConservaCentroYPermiteMono() {
        val motor = MotorFoster(48000)
        motor.ajustar(curva(ancho = 0f))
        repeat(1000) { motor.procesar(6000f, -2000f) }
        assertEquals(2000f, motor.izquierda, 0.01f)
        assertEquals(2000f, motor.derecha, 0.01f)
        motor.ajustar(curva(ancho = 1.5f))
        repeat(4000) { motor.procesar(6000f, -2000f) }
        assertEquals(4000f, motor.izquierda, 0.01f)
        assertEquals(0f, motor.derecha, 0.01f)
        repeat(4000) { motor.procesar(5000f, 5000f) }
        assertEquals(5000f, motor.izquierda, 0.01f)
        assertEquals(5000f, motor.derecha, 0.01f)
    }

    @Test fun limitadorEnlazadoSinDesbordamientoYConRecuperacion() {
        val motor = MotorFoster(48000)
        motor.ajustar(curva(ancho = 2f))
        repeat(1000) { motor.procesar(0f, 0f) }
        val referencia = MotorFoster(48000)
        referencia.ajustar(curva(ancho = 2f))
        referencia.procesar(3200f, 0f)
        motor.procesar(32000f, 0f)
        assertEquals(32767f, motor.izquierda, 0.01f)
        assertEquals(referencia.derecha / referencia.izquierda, motor.derecha / motor.izquierda, 0.0001f)
        motor.procesar(1000f, 1000f)
        assertTrue((motor.izquierda + motor.derecha) / 2 < 700f)
        repeat(48000) { motor.procesar(1000f, 1000f) }
        assertEquals(1000f, motor.izquierda, 0.5f)
    }

    @Test fun ajustesExtremosSonFinitosYAlApagarVuelveElOriginal() {
        for (fs in listOf(8000, 16000, 44100, 48000, 192000)) {
            val motor = MotorFoster(fs)
            motor.ajustar(curva(List(5) { 12f }, graves = 1f, ancho = 2f))
            repeat(fs) { i ->
                motor.procesar(if (i % 7 == 0) -32768f else 32767f, if (i % 11 == 0) 32767f else -32768f)
                assertTrue(abs(motor.izquierda) <= 32767.01f && abs(motor.derecha) <= 32767.01f)
            }
            motor.ajustar(CurvaFoster.neutra)
            repeat(fs / 40) { motor.procesar(3000f, 9000f) }
            assertFalse(motor.activo)
            assertEquals(3000f, motor.izquierda, 0f)
            assertEquals(9000f, motor.derecha, 0f)
        }
    }

    @Test fun cambiosGradualesNoReinicianLaRampaEnCadaBloque() {
        val motor = MotorFoster(48000)
        motor.ajustar(CurvaFoster.neutra)
        val c = curva(previo = -12f)
        var anterior = 10000f
        repeat(960) {
            if (it % 128 == 0) motor.ajustar(c)
            motor.procesar(10000f, 10000f)
            assertTrue(abs(anterior - motor.izquierda) < 9f)
            anterior = motor.izquierda
        }
        assertEquals(2511.89f, anterior, 0.1f)
    }
    @Test fun aplicaLaCurvaDesdeElPrimerFotograma() {
        val motor = MotorFoster(48000)
        motor.ajustar(curva(previo = -12f))
        motor.procesar(10000f, -10000f)
        assertEquals(2511.89f, motor.izquierda, 0.1f)
        assertEquals(-2511.89f, motor.derecha, 0.1f)
        val pro = CurvaPro(0, listOf(BandaPro(6000, 12f)))
        val avanzado = MotorFoster(48000)
        avanzado.ajustar(CurvaFoster(emptyList(), 0f, 0f, 1f, pro, true))
        avanzado.procesar(10000f, 0f)
        // Incluye el primer coeficiente del pico y la atenuación de 12 dB.
        assertTrue(avanzado.izquierda in 3500f..3800f)
    }

    @Test fun laCompensacionPorDefectoEvitaLimitarUnTonoFuerte() {
        val c = CurvaFoster(listOf(12f), 0f, 0f, 1f)
        val m = MotorFoster(48000)
        m.ajustar(c)
        var error = 0.0
        var energia = 0.0
        repeat(48000) {
            val x = (32439 * sin(2 * PI * 60 * it / 48000)).toFloat()
            m.procesar(x, x)
            if (it >= 24000) {
                val e = m.izquierda - x
                error += e * e
                energia += x * x
            }
        }
        assertTrue(error / energia < 1e-8)
    }

    @Test fun gravesAcotadosYEstereoSinAbrirElSubgrave() {
        val c = curva(graves = 1f)
        for (fs in listOf(44100, 48000, 96000)) {
            assertTrue(abs(respuesta(c, 300, fs = fs)) < 0.1)
            assertTrue(abs(respuesta(c, 400, fs = fs)) < 0.05)
        }
        fun lateral(hz: Int): Double {
            val m = MotorFoster(48000)
            m.ajustar(curva(ancho = 2f))
            var salida = 0.0
            repeat(48000) {
                val x = (1000 * sin(2 * PI * hz * it / 48000)).toFloat()
                m.procesar(2000f + x, 2000f - x)
                assertEquals(4000f, m.izquierda + m.derecha, 0.01f)
                val lado = m.izquierda - 2000f
                if (it >= 24000) salida += lado * lado
            }
            return 10 * log10(salida / (12000.0 * 1000 * 1000))
        }
        assertTrue(lateral(50) < -15)
        assertTrue(lateral(150) <= 0)
        assertEquals(6.02, lateral(1000), 0.05)
    }
}
