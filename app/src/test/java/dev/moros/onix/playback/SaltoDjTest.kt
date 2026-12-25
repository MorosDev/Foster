package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

class SaltoDjTest {
    private fun pulso(bpm: Double, golpe: Double = 137.0) = SaltoDj.Pulso(golpe, 60_000 / bpm)

    private fun planear(
        a: SaltoDj.Pulso?, b: SaltoDj.Pulso?, toque: Long = 60_000, desde: Long = toque + 500, fin: Long = 200_000, suena: Long = 0, punto: Long? = null,
    ) = SaltoDj.planear(toque, desde, fin, a, b, suena, punto)

    /** Qué tan lejos cae [ms] del golpe más cercano. */
    private fun fuera(ms: Double, p: SaltoDj.Pulso) = ((ms - p.golpeMs) / p.periodoMs).let { abs(it - it.roundToInt()) * p.periodoMs }

    @Test fun `el cambio cae en un golpe de las dos y es rapido`() {
        for (bpm in listOf(72.0, 90.0, 104.0, 126.0, 150.0, 178.0)) for (otro in listOf(0.95, 1.0, 1.06)) {
            val a = pulso(bpm)
            val b = pulso(bpm * otro, 412.0)
            for (d in 0L..900L step 90) {
                val p = planear(a, b, desde = 60_300 + d)!!
                assertEquals(PaseDj.MEZCLA, p.pase)
                assertTrue(fuera(p.cambioMs.toDouble(), a) < 1.5 && fuera(p.cambioB.toDouble(), b) < 1.5)
                // Un golpe de la nueva sigue siendo un golpe ya estirada: se oyen juntas todo el rato.
                val enB = p.posicionB + (p.cambioMs - p.inicioMs) * p.velocidadB
                assertEquals(p.cambioB.toDouble(), enB, 3.0)
                assertTrue("${p.duracionMs}", p.duracionMs in 2_300..4_700)
                assertTrue("espera", p.inicioMs >= 60_300 + d - 1 && p.inicioMs - (60_300 + d) <= a.periodoMs + 1)
                assertTrue(p.posicionB >= 0 && p.alSaltar && p.toqueMs == 60_000L)
            }
        }
    }

    @Test fun `de donde entra la nueva no depende de cuando se alcance`() {
        for ((a, b) in listOf(pulso(100.0) to pulso(102.0), null to pulso(90.0), pulso(100.0) to null, null to null, pulso(80.0) to pulso(131.0))) {
            val uno = planear(a, b, punto = 6_500)!!
            val otro = planear(a, b, desde = 63_217, punto = 6_500)!!
            assertEquals(uno.arranqueB, otro.arranqueB)
            assertEquals(uno.velocidadB, otro.velocidadB, 0.0)
            assertEquals(uno.duracionMs.toDouble(), otro.duracionMs.toDouble(), 1.5)
        }
    }

    @Test fun `al doble o a la mitad del tempo tambien van juntas`() {
        val p = planear(pulso(70.0), pulso(141.0))!!
        assertEquals(PaseDj.MEZCLA, p.pase)
        assertEquals(70.0 / 141.0 * 2, p.velocidadB, 0.001)
    }

    @Test fun `sin ritmo o con tempos que no se llevan es un relevo corto sin estirar nada`() {
        for ((a, b) in listOf(null to null, pulso(100.0) to null, null to pulso(100.0), pulso(84.0) to pulso(103.0))) {
            val p = planear(a, b)!!
            assertEquals(PaseDj.RELEVO, p.pase)
            assertEquals(1.0, p.velocidadB, 0.0)
            assertTrue(p.duracionMs in 2_600..2_800)
        }
    }

    @Test fun `cae donde cantan si esta cerca y si no empieza desde el principio`() {
        assertTrue(abs(planear(pulso(100.0), pulso(100.0), punto = 7_000)!!.cambioB - 7_000) <= 600)
        assertTrue(planear(pulso(100.0), pulso(100.0), punto = 34_000)!!.arranqueB < 700)
        assertTrue(planear(null, null, suena = 3_000)!!.arranqueB in 3_000..3_010)
    }

    @Test fun `si ya casi se acaba no se mezcla`() {
        assertNotNull(planear(pulso(100.0), pulso(100.0), toque = 190_000))
        assertNull(planear(pulso(100.0), pulso(100.0), toque = 196_800))
        assertNull(planear(null, null, toque = 198_000))
    }

    @Test fun `no hay hueco ni salto de volumen`() {
        for (p in listOf(planear(pulso(100.0), pulso(100.0))!!, planear(null, null)!!, planear(pulso(170.0), pulso(168.0))!!)) {
            var antes = p.volumenes(p.inicioMs)
            assertEquals(1f, antes.first, 0.01f)
            assertEquals(0f, antes.second, 0.01f)
            for (ms in p.inicioMs..p.finMs step 10) {
                val v = p.volumenes(ms)
                assertTrue("hueco en ${ms - p.inicioMs}", v.first * v.first + v.second * v.second > 0.8f)
                assertTrue("brinco en ${ms - p.inicioMs}", abs(v.first - antes.first) < 0.06f && abs(v.second - antes.second) < 0.06f)
                antes = v
            }
            assertEquals(0f, antes.first, 0.01f)
            assertEquals(1f, antes.second, 0.01f)
            // En el golpe ya manda la nueva.
            assertEquals(1f, p.volumenes(p.cambioMs).second, 0.02f)
        }
    }

    @Test fun `el filtro se come a la que sale sin tocar a la nueva`() {
        val p = planear(pulso(100.0), pulso(100.0))!!
        val sale = GuionDj(p, entra = false)
        val entra = GuionDj(p, entra = true)
        assertEquals(0.0, sale.corte(p.inicioMs - 500.0), 0.0)
        // Lo ya procesado al tocar no trae filtro: el arranque tiene que ser tan leve que no se note.
        assertTrue(sale.corte(p.inicioMs + 400.0) < 45)
        var antes = 0.0
        for (ms in p.inicioMs..p.finMs step 10) {
            val hz = sale.corte(ms.toDouble())
            assertTrue(hz >= antes)
            antes = hz
            assertEquals(0.0, entra.corte(ms.toDouble()), 0.0)
        }
        assertTrue(sale.corte(p.cambioMs.toDouble()) in 600.0..800.0 && antes in 2_500.0..3_000.0)
        assertEquals(1.0, entra.sinGraves(p.posicionB.toDouble()), 0.0)
        assertEquals(0.0, entra.sinGraves(p.cambioB.toDouble()), 0.01)
    }

    @Test fun `mientras carga se queda esperando y al recorrerse sigue siendo un salto`() {
        val p = planear(pulso(100.0), pulso(100.0))!!
        val espera = p.enEspera()
        assertEquals(p.toqueMs, espera.toqueMs)
        assertTrue(espera.inicioMs > 300_000 && espera.duracionMs == p.duracionMs)
        assertTrue(p.corrida(2).alSaltar)
        assertEquals(p.cambioMs + 1_200, p.corrida(2).cambioMs)
    }

    @Test fun `el golpe de media cancion solo vale si la cuenta es segura`() {
        fun lado(periodo: Double, golpe: Double) = LadoDj(periodoMs = periodo, confianza = 0.9, golpeMs = golpe)
        // Cuadran casi exactas: vale en toda la canción.
        val firme = RitmoDeCancion.de(FichaDj(lado(600.0, 12_000.0), lado(600.02, 12_000.0 + 600 * 300)))!!
        val medio = firme.pulso(90_000.0, 100_000.0)!!
        assertTrue(abs((medio.golpeMs - 12_000.0) % 600.0) < 1)
        // Se corren medio golpe de una orilla a la otra: en medio no se sabe, cerca de cada orilla sí.
        val dudosa = RitmoDeCancion.de(FichaDj(lado(601.0, 12_000.0), lado(601.0, 12_000.0 + 600 * 300)))!!
        assertNotNull(dudosa.golpe(90_000.0))
        assertNull(dudosa.pulso(90_000.0, 100_000.0))
        assertEquals(601.0, dudosa.pulso(15_000.0, 25_000.0)!!.periodoMs, 0.0)
    }
}
