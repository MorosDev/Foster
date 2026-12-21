package dev.moros.onix.playback

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class SonoridadTest {
    private fun tono(fs: Int, hz: Double, amplitud: Double, segundos: Double, izquierda: Boolean = true, derecha: Boolean = true,
                     m: MedidorSonoridad = MedidorSonoridad(fs)): MedidorSonoridad {
        repeat((fs * segundos).toInt()) { i ->
            val x = (amplitud * sin(2 * PI * hz * i / fs)).toFloat()
            m.agregar(if (izquierda) x else 0f, if (derecha) x else 0f)
        }
        return m
    }

    @Test fun senoDe1kHzAEscalaCompletaMideLoQueDiceLaNorma() {
        for (fs in listOf(44100, 48000)) {
            // BS.1770: 0 dBFS a 1 kHz en un canal = −3.01 LUFS; en los dos, 0.
            assertEquals(-3.01, tono(fs, 1000.0, 1.0, 5.0, derecha = false).lufs()!!, 0.1)
            assertEquals(0.0, tono(fs, 1000.0, 1.0, 5.0).lufs()!!, 0.1)
            assertEquals(-20.0, tono(fs, 1000.0, 0.1, 5.0).lufs()!!, 0.1)
        }
    }

    @Test fun elSilencioYLasPartesMuyBajasNoBajanLaMedida() {
        val m = tono(48000, 1000.0, 0.1, 10.0)
        tono(48000, 1000.0, 0.0, 20.0, m = m)
        tono(48000, 1000.0, 0.001, 20.0, m = m)
        assertEquals(-20.0, m.lufs()!!, 0.15)
        assertNull(MedidorSonoridad(48000).lufs())
    }

    @Test fun losGravesPesanMenosQueLosMedios() {
        val graves = tono(48000, 30.0, 0.5, 5.0).lufs()!!
        val medios = tono(48000, 1000.0, 0.5, 5.0).lufs()!!
        assertTrue(graves < medios - 2)
    }

    private fun nivel(curva: CurvaFoster, hz: Int, izquierda: Boolean = true, derecha: Boolean = true): Pair<Double, Double> {
        val fs = 48000
        val m = MotorFoster(fs)
        m.ajustar(curva)
        var e = 0.0
        var si = 0.0
        var sd = 0.0
        repeat(fs) { j ->
            val x = (1000 * sin(2 * PI * j * hz / fs)).toFloat()
            m.procesar(if (izquierda) x else 0f, if (derecha) x else 0f)
            if (j >= fs / 2) {
                e += x * x
                si += m.izquierda * m.izquierda
                sd += m.derecha * m.derecha
            }
        }
        return 10 * log10(si / e) to 10 * log10(sd / e)
    }

    @Test fun volumenBajitoRealzaGravesYAgudosSinTocarLosMedios() {
        val c = CurvaFoster(emptyList(), 0f, 0f, 1f, compensar = false, bajito = 1f)
        assertFalse(c.plana)
        assertEquals(5.0, nivel(c, 30).first, 0.5)
        assertEquals(0.0, nivel(c, 1000).first, 0.5)
        assertTrue(nivel(c, 14000).first > 1.0)
        // Con compensación se reserva lo que se realza, para no saturar.
        val reservado = CurvaFoster(emptyList(), 0f, 0f, 1f, compensar = true, bajito = 1f)
        assertTrue(reservado.previo < 0.6f)
        assertTrue(CurvaFoster(emptyList(), 0f, 0f, 1f).plana)
    }

    @Test fun cruceNoCambiaLoQueEstaAlCentroYAcercaLosGravesDeUnSoloLado() {
        val c = CurvaFoster(emptyList(), 0f, 0f, 1f, compensar = false, cruce = 1f)
        val centro = nivel(c, 100)
        assertEquals(0.0, centro.first, 0.01)
        assertEquals(0.0, centro.second, 0.01)
        val graves = nivel(c, 100, derecha = false)
        assertTrue(graves.first < -1.0)
        assertTrue(graves.second > -15.0)
        val agudos = nivel(c, 8000, derecha = false)
        assertEquals(0.0, agudos.first, 0.5)
        assertTrue(agudos.second < -15.0)
    }
}
