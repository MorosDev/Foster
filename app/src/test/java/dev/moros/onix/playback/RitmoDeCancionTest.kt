package dev.moros.onix.playback

import dev.moros.onix.ui.RelojDeCancion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RitmoDeCancionTest {
    private fun lado(periodo: Double, golpe: Double?, confianza: Double = 0.9) = LadoDj(periodoMs = periodo, confianza = confianza, golpeMs = golpe)

    /** Cuánto se separa el golpe contado del de verdad, en ms, buscando el brinco cerca de [cerca]. */
    private fun error(r: RitmoDeCancion, cerca: Double): Double {
        val x = generateSequence(cerca - 200) { it + 1 }.takeWhile { it < cerca + 200 }
            .firstOrNull { (r.golpe(it) ?: return Double.MAX_VALUE) > (r.golpe(it - 1) ?: return Double.MAX_VALUE) + 0.5f } ?: return Double.MAX_VALUE
        return abs(x - cerca)
    }

    @Test fun `con las dos orillas el golpe no se pierde en toda la cancion`() {
        // 100 golpes por minuto exactos, medidos con el error que de verdad tienen: 10 ms en el golpe y 0.05 % en el tempo.
        val periodo = 600.0
        val r = RitmoDeCancion.de(FichaDj(entra = lado(periodo * 1.0005, 12_010.0), sale = lado(periodo * 0.9995, 12_000.0 + periodo * 280 - 10)))!!
        for (golpe in listOf(0, 50, 140, 220, 300)) assertTrue(error(r, 12_000.0 + golpe * periodo) <= 13)
    }

    @Test fun `con una sola orilla solo vale cerca de ella`() {
        val r = RitmoDeCancion.de(FichaDj(entra = lado(600.0, 12_000.0)))!!
        assertNotNull(r.golpe(20_000.0))
        assertNull(r.golpe(90_000.0))
    }

    @Test fun `si las orillas no llevan el mismo tempo cada una va por su lado`() {
        val r = RitmoDeCancion.de(FichaDj(entra = lado(600.0, 12_000.0), sale = lado(570.0, 180_000.0)))!!
        assertNotNull(r.golpe(12_000.0))
        assertNull(r.golpe(100_000.0))
        assertNotNull(r.golpe(180_000.0))
    }

    @Test fun `sin tempo claro no hay golpe`() {
        assertNull(RitmoDeCancion.de(null))
        assertNull(RitmoDeCancion.de(FichaDj(entra = lado(600.0, null))))
        assertNull(RitmoDeCancion.de(FichaDj(entra = lado(600.0, 12_000.0, confianza = 0.1))))
    }

    @Test fun `el golpe cae fuerte y se apaga antes del siguiente`() {
        assertEquals(1f, RitmoDeCancion.empuje(7.0), 0.001f)
        assertTrue(RitmoDeCancion.empuje(7.5) in 0.05f..0.12f)
        assertTrue(RitmoDeCancion.empuje(7.99) < 0.01f)
        assertEquals(RitmoDeCancion.empuje(0.25), RitmoDeCancion.empuje(-0.75), 0.001f)
    }

    @Test fun `una ficha de antes gana su golpe sin perder lo que se midio con calma`() {
        val calma = lado(600.0, null)
        val oida = LadoDj(periodoMs = 601.0, confianza = 0.7, rapida = true, golpeMs = 9_000.0)
        assertEquals(calma.copy(golpeMs = 9_000.0), FichasDj.mejor(calma, oida))
        // Si oyeron tempos distintos no se mezclan.
        assertEquals(calma, FichasDj.mejor(calma, oida.copy(periodoMs = 450.0)))
    }

    @Test fun `el reloj sigue la velocidad de la cancion y no se va de largo`() {
        val r = RelojDeCancion()
        // A 1.25×, una lectura cada medio segundo.
        for (i in 0..12) r.leer((i * 625).toLong(), 1_000L + i * 500)
        assertEquals(12 * 625 + (400 + 30) * 1.25, r.ahora(1_000L + 12 * 500 + 400), 12.0)
        assertTrue(r.ahora(1_000L + 12 * 500 + 60_000) <= 12 * 625 + 1_500 * 1.26)
        // Un brinco a otro lado de la canción no es velocidad.
        r.leer(120_000, 1_000L + 13 * 500)
        assertEquals(120_130.0, r.ahora(1_000L + 13 * 500 + 100), 0.5)
    }
}
