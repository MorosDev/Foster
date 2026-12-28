package dev.moros.onix.playback

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.yield
import dev.moros.onix.data.Remotas
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.log10

class EstabilidadAudioTest {
    @Test fun ajusteManualSinLimiteTemporal() {
        assertTrue(admitirGanancia(false, 8_000))
        assertFalse(admitirGanancia(false, 8_001))
        assertTrue(admitirGanancia(true, 20_000))
        val pasos = (0..12).map { pasoGanancia(-6f, 3f, it) }
        assertTrue(pasos.zipWithNext().all { (a, b) -> a < b })
        assertEquals(0f, pasos[8])
        assertEquals(3f, pasos.last())
        assertEquals(-6f, pasoGanancia(3f, -6f, 12))
    }

    @Test fun unaCoincidenciaDeTextoNoIdentificaUnaGrabacion() {
        val medidas = mapOf("t:hola|artista" to -9f, "yt:uno" to -10f, "42" to -18f)
        val origenes = mapOf("42" to "yt:uno", "43" to "yt:uno")
        assertNull(buscarMedida("44", medidas, origenes))
        assertNull(buscarMedida("yt:dos", medidas, origenes))
        assertEquals(-10f, buscarMedida("43", medidas, origenes))
        assertEquals(-18f, buscarMedida("42", medidas, origenes))
    }

    @Test fun `una cancion de internet conoce a su archivo y al reves`() {
        val origenes = mapOf("42" to "yt:uno", "43" to "yt:uno", "44" to "yt:dos", "45" to "t:hola|artista")
        val uno = Remotas.idDe("uno")
        assertEquals(setOf(uno, 43L), otrasCopias(42, origenes).toSet())
        assertEquals(setOf(42L, 43L), otrasCopias(uno, origenes).toSet())
        assertEquals("sin saber de dónde salió no se adivina", emptyList<Long>(), otrasCopias(45, origenes) + otrasCopias(99, origenes) + otrasCopias(Remotas.idDe("tres"), origenes))
    }

    @Test fun margenDelEstudioCoincideConLaReservaDelMotor() {
        val plana = CurvaPro(5, CurvaFoster.frecuencias.map { BandaPro(it) })
        val respuesta = RespuestaEq(plana)
        assertEquals(0f, respuesta.margen())
        assertEquals(4.81f, respuesta.margen(1f), 0.02f)
        for (nivel in listOf(0f, 0.25f, 1f)) {
            val curva = CurvaFoster(emptyList(), -2f, 0f, 1f, bajito = nivel)
            assertEquals(-2f - respuesta.margen(nivel), 20f * log10(curva.previo), 0.001f)
        }
    }

    @Test fun cambiarPistaDuranteUnCruceCancelaSoloSuTransicion() = runBlocking {
        val a = mutableListOf<Float>()
        val b = mutableListOf<Float>()
        coroutineScope {
            val saliente = TransicionGanancia(this) { a += it }
            val entrante = TransicionGanancia(this) { b += it }
            saliente.iniciar(-6f)
            entrante.iniciar(3f)
            saliente.ajustar(0f)
            entrante.ajustar(-3f)
            yield()
            saliente.iniciar(-1f)
        }
        assertEquals(listOf(-6f, -1f), a)
        assertEquals(13, b.size)
        assertEquals(-3f, b.last())
        assertTrue(b.zipWithNext().all { (x, y) -> x > y })
    }
}
