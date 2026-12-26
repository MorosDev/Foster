package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiluetaDeInternetTest {
    private val n = 320
    private fun cuadro(f: (Int, Int) -> Boolean) = FloatArray(n * n) { if (f(it % n, it / n)) 1f else 0f }
    private fun FloatArray.en(x: Int, y: Int) = this[y * n + x]

    private val gente = { x: Int, y: Int -> x in 110..210 && y in 50..140 || x in 60..260 && y in 141..319 }
    private val nada = FloatArray(n * n)
    private val celularSi = LugarDeFigura(0.1f, 0.5f, 1f)

    @Test fun `la gente va delante aunque el celular no haya podido`() {
        val j = SiluetaDeInternet.juntar(cuadro(gente), cuadro(gente), null)!!
        assertTrue(j.lugar.delante)
        assertEquals(1f, j.lugar.pie, 0.01f)
        assertEquals(1f, j.queda.en(160, 200), 0f)
    }

    @Test fun `un titulo que apenas la roza se quita y su orilla no se toca`() {
        val titulo = { x: Int, y: Int -> x in 214..319 && y in 60..90 }
        val j = SiluetaDeInternet.juntar(cuadro { x, y -> gente(x, y) || titulo(x, y) }, cuadro(gente), null)!!
        assertEquals("el título", 0f, j.queda.en(290, 75), 0.02f)
        assertEquals("la cara", 1f, j.queda.en(160, 100), 0.02f)
    }

    @Test fun `si se fue con el letrero y no con la gente se queda lo del celular`() {
        assertNull(SiluetaDeInternet.juntar(cuadro { x, y -> x in 20..300 && y in 5..40 }, cuadro(gente), celularSi))
    }

    @Test fun `algo que no es gente solo va delante si el celular tambien lo dijo`() {
        val disco = cuadro { x, y -> (x - 160) * (x - 160) + (y - 190) * (y - 190) < 120 * 120 }
        assertFalse(SiluetaDeInternet.juntar(disco, nada, null)!!.lugar.delante)
        assertTrue(SiluetaDeInternet.juntar(disco, nada, celularSi)!!.lugar.delante)
    }

    @Test fun `dos personas separadas no son un hueco`() {
        val dos = { x: Int, y: Int -> (x in 30..100 || x in 220..290) && y in 60..319 }
        val j = SiluetaDeInternet.juntar(cuadro(dos), cuadro(dos), null)
        assertNotNull(j)
        assertTrue(j!!.lugar.delante)
    }

    @Test fun `al achicar no se pierde lo delgado`() {
        val pelo = FloatArray(800 * 800) { if (it % 800 == 401) 1f else 0f }
        val chico = SiluetaDeInternet.achicar(pelo, 800, 320)
        assertEquals("se conserva cuánto había", 800f * 0.4f * 0.4f, chico.sum(), 0.5f)
        assertEquals(0.4f, chico[100 * 320 + 160], 0.01f)
        assertEquals("no queda volteado", 0f, chico[160 * 320 + 100], 0f)
    }

    @Test fun `se nota si llego otra foto`() {
        val mia = IntArray(64) { 0xFF204080.toInt() }
        val parecida = IntArray(64) { if (it < 32) 0xFF244484.toInt() else 0 }
        assertTrue(SiluetaDeInternet.esLaMisma(parecida, mia))
        assertFalse(SiluetaDeInternet.esLaMisma(IntArray(64) { if (it < 32) 0xFFE0D090.toInt() else 0 }, mia))
        assertTrue("lo de afuera de la silueta no cuenta", SiluetaDeInternet.esLaMisma(IntArray(64) { if (it < 32) 0xFF204080.toInt() else 0x10FFFFFF }, mia))
    }
}
