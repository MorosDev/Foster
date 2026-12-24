package dev.moros.onix.ui

import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.EstiloRepro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReproductoresFosterTest {
    @Test fun cadaDisenoTieneSuClaveYSuNombre() {
        assertEquals(EstiloRepro.entries.size, EstiloRepro.entries.map { it.clave }.distinct().size)
        assertEquals(EstiloRepro.entries.size, EstiloRepro.entries.map { it.nombre }.distinct().size)
        EstiloRepro.entries.forEach { assertEquals(it, EstiloRepro.de(it.clave)) }
    }

    @Test fun quienNoHaEscogidoSigueConElDeSiempre() {
        assertEquals(EstiloRepro.CLASICO, EstiloRepro.de(null))
        assertEquals(EstiloRepro.CLASICO, EstiloRepro.de("no-existe"))
    }

    /** Si el dedo tuviera que caminar más que la pantalla, no se podría pasar de canción de un jalón. */
    @Test fun elPasoCabeEnLaPantalla() = EstiloRepro.entries.forEach { e ->
        for (densidad in listOf(1.75f, 2f, 3f)) for (ancho in listOf(320f, 360f, 411f)) {
            val paso = pasoDe(e, ancho * densidad, densidad)
            // Con la cola, la zona del dedo es la portada chica: de ahí hasta la otra orilla sobra.
            assertTrue("$e en $ancho", paso > 0f && paso <= (ancho + 24f) * densidad)
        }
    }

    @Test fun alFundirseSiempreHayUnaEntera() {
        assertEquals(1f, fundido(0f), 0f)
        assertEquals(0f, fundido(1f), 0f)
        assertEquals(0f, fundido(-1f), 0f)
        for (i in 1..99) {
            val sale = fundido(-i / 100f)
            val entra = fundido(1f - i / 100f)
            assertEquals("la de abajo no deja ver el fondo", 1f, entra, 0f)
            assertEquals(1f - i / 100f, sale, 0.001f)
        }
    }

    @Test fun sinCarasSeQuedaEnMedio() = assertNull(centroDeCaras(emptyList()))

    @Test fun carasJuntasSeVenTodasYSeparadasLaMasGrande() {
        assertEquals(0.5f, centroDeCaras(listOf(0.4f to 10f, 0.6f to 30f))!!, 0.001f)
        assertEquals(0.8f, centroDeCaras(listOf(0.2f to 10f, 0.8f to 30f))!!, 0.001f)
        assertEquals(0.3f, centroDeCaras(listOf(0.3f to 10f))!!, 0.001f)
    }

    private fun gris(x: Int) = (0xFF shl 24) or (x shl 16) or (x shl 8) or x

    @Test fun difuminarNoCambiaUnColorParejoNiDejaHuecos() {
        val px = IntArray(12 * 8) { gris(120) }
        difumina(px, 12, 8, 3)
        assertTrue(px.all { it == gris(120) })
        val hoyo = IntArray(12 * 8) { 0 }
        difumina(hoyo, 12, 8, 3)
        assertTrue("queda opaca", hoyo.all { it ushr 24 == 0xFF })
    }

    @Test fun difuminarSuavizaElCorte() {
        val px = IntArray(32 * 4) { if (it % 32 < 16) gris(0) else gris(255) }
        difumina(px, 32, 4, 2)
        val fila = (0 until 32).map { px[it] and 0xFF }
        assertTrue("nunca regresa", fila.zipWithNext().all { (a, b) -> b >= a })
        assertTrue("sin brincos", fila.zipWithNext().all { (a, b) -> b - a < 70 })
        assertEquals(0, fila.first())
        assertEquals(255, fila.last())
    }

    @Test fun sinNadaSonandoYSinMusicaLaMuestraNoTruena() = assertEquals(PlayerState(), estadoDeMuestra(PlayerState(), emptyList()))
}
