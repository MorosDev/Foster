package dev.moros.onix.playback

import androidx.media3.common.Player
import kotlin.math.min
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class AutonomiaTest {
    @Test fun pausaSoloDejaTerminarLaReservaQueYaEmpezo() {
        for (estado in listOf(Player.STATE_READY, Player.STATE_BUFFERING)) {
            assertTrue(conservarReservaEnPausa(estado, true))
            assertFalse(conservarReservaEnPausa(estado, false))
            assertFalse(permiteAnticipo(false, estado))
        }
        assertFalse(conservarReservaEnPausa(Player.STATE_ENDED, true))
        assertFalse(conservarReservaEnPausa(Player.STATE_IDLE, true))
    }

    @Test fun seAnticipaSoloSiSeVaAReproducir() {
        for (estado in listOf(Player.STATE_IDLE, Player.STATE_ENDED, Player.STATE_READY, Player.STATE_BUFFERING)) {
            assertFalse(permiteAnticipo(false, estado))
        }
        assertFalse(permiteAnticipo(true, Player.STATE_ENDED))
        assertFalse(permiteAnticipo(true, Player.STATE_IDLE))
        assertTrue(permiteAnticipo(true, Player.STATE_BUFFERING))
        assertTrue(permiteAnticipo(true, Player.STATE_READY))
    }

    @Test fun noHayRelojDeMezclaEnPausaNiEnCorte() {
        assertFalse(requiereRevision(false, true, 3000, 0.2f))
        assertFalse(requiereRevision(true, false, 0, 1f))
        assertTrue(requiereRevision(true, true, 0, 1f))
        assertTrue(requiereRevision(true, false, 3000, 1f))
        // Al quitar el fundido hay que devolver el volumen normal.
        assertTrue(requiereRevision(true, false, 0, 0.7f))
    }

    @Test fun seConservaElPasoFinoAntesDePrepararOEntrar() {
        for (paso in listOf(40L, 80L)) {
            assertEquals(paso, esperaLejana(-1300, paso))
            assertEquals(paso, esperaLejana(1000, paso))
            assertEquals(250L, esperaLejana(1250, paso))
            assertEquals(500L, esperaLejana(90000, paso))
        }
    }

    @Test fun elAtajoConservaTodasLasDecisionesDelLimitador() {
        val techo = 27256f
        val original = DetectorPicoReal()
        val optimizado = DetectorPicoReal(techo)
        val azar = Random(48)
        fun agregar(i: Float, d: Float) {
            val a = original.agregar(i, d)
            val b = optimizado.agregar(i, d)
            assertEquals(min(1f, techo / a), min(1f, techo / b), 0f)
        }
        repeat(60000) { n ->
            val amplitud = when (n % 1024) {
                in 0..511 -> 11000f
                in 512..700 -> 11600f
                else -> 42000f
            }
            agregar((azar.nextFloat() * 2 - 1) * amplitud, (azar.nextFloat() * 2 - 1) * amplitud)
        }
        repeat(100) {
            agregar(0f, -52000f)
            repeat(DetectorPicoReal.N + 1) { agregar(0f, 0f) }
        }
    }

    @Test fun elDiagnosticoSeparaLaProteccionYNormalizaPorDuracion() {
        val a = ActividadAudio()
        a.medir(true, 48000, 48000, 12_000_000L)
        a.medir(false, 22050, 44100, 2_000_000L)
        val filas = a.texto().lines()
        assertTrue(filas[0].contains("%.1f ms".format(12.0)))
        assertTrue(filas[1].contains("%.1f ms".format(4.0)))
    }
}
