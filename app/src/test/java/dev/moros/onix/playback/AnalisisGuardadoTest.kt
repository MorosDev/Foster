package dev.moros.onix.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalisisGuardadoTest {
    private val energia = EnergiaAutomix(1_000, 21_000).also { e ->
        for (i in 0 until 60) e.medir((1_000L + i * 250) * 1000, (1_250L + i * 250) * 1000, 0.02 + i * 0.001, 0.01, 0.4f, 0.005 + i * 0.0002)
    }
    private val rejilla = RejillaAutomix.Resultado(PulsoAutomix(689.7, 1_234.5, 1_300, 19_000, 0.91), CompasAutomix(FloatArray(16) { it * 0.1f }, FloatArray(16) { 1f - it * 0.05f }))
    private val ritmo = LecturaPulso(rejilla.pulso, null, listOf(AcentoAutomix(1_500, 0.9f, true), AcentoAutomix(2_200, 0.4f)), "autocorrelación")

    @Test fun loGuardadoDaLaMismaMezcla() {
        val r = FinalAutomix(198_000, ritmo, energia = energia, lectura = "Voz al final · 1 2 3", tono = TonalidadAutomix(3, true), rejilla = rejilla, puntoMs = 175_000, timbre = FloatArray(36) { it * 0.1f })
        val b = AnalisisGuardado.escribir(r, 200_000)
        assertTrue("${b.size}", b.size < 8_000)
        val l = AnalisisGuardado.leerFinal(b, 200_026)!!
        assertEquals(r.finAudibleMs, l.finAudibleMs)
        assertNull(AnalisisGuardado.leerFinal(b, 203_000))
        assertEquals(r.puntoMs, l.puntoMs)
        assertArrayEquals(r.timbre, l.timbre, 0f)
        assertEquals(r.tono, l.tono)
        assertEquals(r.ritmo, l.ritmo)
        assertEquals(r.lectura, l.lectura)
        assertEquals(rejilla.pulso, l.rejilla!!.pulso)
        assertArrayEquals(rejilla.compas.graves, l.rejilla!!.compas.graves, 0f)
        for (ms in 1_100L..20_900L step 500) {
            val x = energia.ventanaDj(ms)
            val y = l.energia!!.ventanaDj(ms)
            // Lo que no se leyó sigue siendo desconocido, no silencio.
            if (x == null) assertNull(y) else {
                assertEquals(x.potencia, y!!.potencia, 1e-6)
                assertEquals(x.potenciaMedia, y.potenciaMedia, 1e-6)
                assertEquals(x.mediosDestacados, y.mediosDestacados)
            }
        }
    }

    @Test fun sinDatosTambienVaYViene() {
        val l = AnalisisGuardado.leerInicio(AnalisisGuardado.escribir(InicioAutomix(320, null)))!!
        assertEquals(320L, l.posicionMs)
        assertNull(l.energia)
        assertNull(l.rejilla)
        assertNull(l.puntoMs)
    }

    @Test fun otraVersionSeVuelveAAnalizar() {
        val b = AnalisisGuardado.escribir(InicioAutomix(0, null))
        b[3] = 99
        assertNull(AnalisisGuardado.leerInicio(b))
    }

    @Test fun laLetraCambiaLaClave() {
        fun k(final: Boolean, voz: Long?) = AnalisisGuardado.clave(final, "onixyt://abc", true, voz)
        assertNotEquals(k(true, null), k(true, 170_000))
        assertNotEquals(k(true, null), k(false, null))
        assertEquals(k(true, 5), k(true, 5))
    }
}
