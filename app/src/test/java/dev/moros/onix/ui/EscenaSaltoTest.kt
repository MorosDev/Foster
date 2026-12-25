package dev.moros.onix.ui

import dev.moros.onix.playback.PaseDj
import dev.moros.onix.playback.PlanDj
import dev.moros.onix.playback.SaltoDj
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.floor

class EscenaSaltoTest {
    private fun pulso(bpm: Double) = SaltoDj.Pulso(137.0, 60_000 / bpm)
    private fun plan(a: Double?, b: Double?, desde: Long = 60_700) =
        SaltoDj.planear(60_000, desde, 200_000, a?.let(::pulso), b?.let(::pulso), 0, null)!!

    /** Al compás lento, medio y rápido, sin ritmo, y con la nueva tardando mucho o nada en cargar. */
    private val planes = listOf(plan(74.0, 75.0), plan(100.0, 101.0), plan(172.0, 170.0), plan(null, null), plan(100.0, 101.0, 60_050), plan(100.0, null, 63_300))
    private val modos = listOf(true to false, false to false, true to true, false to true)

    private fun campos(e: EscenaCruce) = listOf(
        e.sale.x, e.sale.escala, e.sale.alfa, e.sale.giro / 90, e.entra.x, e.entra.escala, e.entra.alfa, e.entra.giro / 90,
        e.sombra, e.fondo, e.luz, e.crece, e.llena, e.avance, e.zoomSale, e.zoomEntra, e.giroDisco / 720,
    )

    @Test fun `sale de lo que ya se veia y acaba en reposo`() {
        for (p in planes) for ((carrusel, chica) in modos) {
            val i = escenaDe(p, 60_000.0, carrusel, chica)
            assertEquals(Pose(0f, 1f, 1f), i.sale.copy(giro = i.sale.giro + 0f, vuelta = i.sale.vuelta + 0f))
            assertEquals(0f, i.entra.alfa, 0f)
            assertEquals(0f, i.avance, 0f)
            assertEquals(0f, i.giroDisco, 0f)
            assertEquals(0f, i.luz + i.fondo + i.sombra, 0f)
            // La pantalla tarda un instante en recibir la nueva: mientras, todo se queda quieto en su lugar.
            for (ms in listOf(p.finMs.toDouble(), p.finMs + 900.0)) {
                val f = escenaDe(p, ms, carrusel, chica)
                assertEquals("${ms - p.cambioMs}", 0f, f.entra.x, 0.01f)
                assertEquals(1f, f.entra.escala, 0.01f)
                assertEquals(1f, f.entra.alfa, 0f)
                assertEquals(0f, f.entra.giro, 0.3f)
                assertEquals(0f, f.entra.vuelta % 360, 0.01f)
                assertEquals(1f, f.fondo, 0f)
                assertEquals(0f, f.luz, 0.01f)
                assertEquals(1f, f.avance, 0f)
                assertEquals(1f, f.zoomEntra, 0f)
                assertEquals("el disco queda derecho", 0f, f.giroDisco % 360, 0.01f)
                val e = estelaDe(p, ms)
                assertTrue(e.fuerza < 0.05f && e.destello < 0.02f)
            }
        }
    }

    @Test fun `nada brinca entre cuadros`() {
        for (p in planes) for ((carrusel, chica) in modos) {
            (60_000L..p.finMs step 16).map { it to campos(escenaDe(p, it.toDouble(), carrusel, chica)) }.zipWithNext { (_, a), (t, b) ->
                for (i in a.indices) {
                    // En la chica, las caras de la moneda se cambian de canto: ahí no se nota.
                    if (chica && carrusel && (i == 2 || i == 6)) continue
                    assertTrue("campo $i en ${t - p.cambioMs}: ${a[i]} → ${b[i]}", abs(a[i] - b[i]) < 0.2f)
                }
            }
        }
    }

    @Test fun `la moneda cambia de cara justo de canto`() {
        for (p in planes) (60_000L..p.finMs step 4).map { escenaDe(p, it.toDouble(), carrusel = true, chica = true) }.zipWithNext { a, b ->
            assertEquals(1f, a.sale.alfa + a.entra.alfa, 0f)
            if (a.sale.alfa != b.sale.alfa) assertTrue(abs(abs(b.sale.vuelta % 180) - 90) < 10)
        }
    }

    @Test fun `mientras carga la nueva da igual a que hora vaya a empezar`() {
        val p = plan(100.0, 101.0, 62_000)
        for ((carrusel, chica) in modos) for (ms in 60_000L..p.inicioMs step 16) {
            val a = campos(escenaDe(p.enEspera(), ms.toDouble(), carrusel, chica))
            val b = campos(escenaDe(p, ms.toDouble(), carrusel, chica))
            for (i in a.indices) assertEquals("campo $i a ${p.inicioMs - ms} del arranque", a[i], b[i], 0.02f)
        }
    }

    @Test fun `responde al dedo antes de medio segundo`() {
        for (p in planes) {
            val e = escenaDe(p.enEspera(), 60_300.0, carrusel = true)
            assertTrue(e.sale.escala < 0.93f && e.entra.alfa == 1f && e.entra.x < 0.9f)
            assertTrue(estelaDe(p.enEspera(), 60_300.0).fuerza > 0.25f)
        }
    }

    @Test fun `empuja un paso por tiempo y nunca para atras`() {
        for (p in planes) {
            var antes = 0.0
            for (ms in p.inicioMs..p.cambioMs) {
                val c = cargaDeSalto(p, ms.toDouble())
                assertTrue(c >= antes - 1e-9)
                antes = c
            }
            assertEquals(1.0, antes, 1e-6)
            // En la segunda mitad de cada tiempo ya está quieta, tomando vuelo para el siguiente.
            val caben = floor((p.cambioMs - p.inicioMs) / p.periodoMs + 0.05).toInt()
            for (n in 1..caben) {
                val t = p.cambioMs - (n - 0.6) * p.periodoMs
                assertEquals(cargaDeSalto(p, t), cargaDeSalto(p, t + p.periodoMs * 0.3), 1e-6)
            }
        }
    }

    @Test fun `en el golpe la nueva se queda con el centro`() {
        for (p in planes) {
            val antes = escenaDe(p, p.cambioMs - 200.0, carrusel = true)
            val luego = escenaDe(p, p.cambioMs + 350.0, carrusel = true)
            assertTrue(antes.sale.x < 0.2f && antes.entra.x > 0.45f)
            assertTrue("${luego.sale.x}", luego.sale.x < -0.9f && abs(luego.entra.x) < 0.12f && luego.sale.giro < -15f)
            assertTrue(estelaDe(p, p.cambioMs + 30.0).let { it.onda >= 0 && it.destello > 0.6f && it.fuerza > 0.8f })
        }
    }

    @Test fun `las mezclas de siempre no cambian`() {
        val p = PlanDj(PaseDj.MEZCLA, 100_000, 106_000, 112_000, 10_000, 16_000, 690.0)
        for (ms in p.inicioMs..p.finMs step 50) for ((carrusel, chica) in modos) {
            val e = escenaDe(p, ms.toDouble(), carrusel, chica)
            assertTrue(e.sale.giro == 0f && e.entra.giro == 0f && e.entra.vuelta == 0f && e.zoomSale == 1f && e.zoomEntra == 1f && e.giroDisco == 0f)
            assertEquals(e.entra.alfa, e.avance, 0f)
        }
    }
}
