package dev.moros.onix.ui

import dev.moros.onix.playback.PaseDj
import dev.moros.onix.playback.PlanDj
import dev.moros.onix.playback.RelojCruce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class EscenaCruceTest {
    private val mezcla = PlanDj(PaseDj.MEZCLA, 100_000, 106_000, 112_000, 10_000, 16_000, 690.0)
    private val relevo = PlanDj(PaseDj.RELEVO, 100_000, 103_500, 107_000, 0, 3_500, 570.0)

    private fun cada(p: PlanDj, carrusel: Boolean, chica: Boolean = false) =
        (p.inicioMs..p.finMs step 16).map { it to escenaDe(p, it.toDouble(), carrusel, chica) }

    @Test fun empiezaYTerminaSinBrincos() {
        for (p in listOf(mezcla, relevo)) for (carrusel in listOf(true, false)) for (chica in listOf(true, false)) {
            val i = escenaDe(p, p.inicioMs.toDouble(), carrusel, chica)
            assertEquals(0f, i.sale.x, 0.001f)
            assertEquals(1f, i.sale.escala, 0.001f)
            assertEquals(1f, i.sale.alfa, 0.001f)
            assertEquals(0f, i.entra.alfa, 0.01f)
            assertEquals(0f, i.fondo, 0.01f)
            val f = escenaDe(p, p.finMs.toDouble(), carrusel, chica)
            assertEquals(0f, f.entra.x, 0.005f)
            assertEquals(1f, f.entra.escala, 0.005f)
            assertEquals(1f, f.entra.alfa, 0.01f)
            assertEquals(1f, f.fondo, 0.01f)
            assertEquals(0f, f.luz, 0.01f)
            assertEquals(0f, f.sombra, 0.01f)
            // La pantalla tarda un instante en recibir la nueva: mientras, no se debe mover nada.
            val d = escenaDe(p, p.finMs + 900.0, carrusel, chica)
            assertEquals(f.entra.x, d.entra.x, 0.005f)
            assertEquals(f.entra.escala, d.entra.escala, 0.005f)
            assertEquals(f.sale.alfa, d.sale.alfa, 0.02f)
        }
    }

    @Test fun nadaBrincaEntreCuadros() {
        for (p in listOf(mezcla, relevo)) for (chica in listOf(true, false)) cada(p, true, chica).zipWithNext { (_, a), (t, b) ->
            for ((x, y) in listOf(a.sale to b.sale, a.entra to b.entra)) {
                assertTrue("en $t", abs(x.x - y.x) < 0.06f && abs(x.escala - y.escala) < 0.05f && abs(x.alfa - y.alfa) < 0.12f)
            }
            assertTrue("luz en $t", abs(a.luz - b.luz) < 0.05f)
        }
    }

    @Test fun enElGolpeLaNuevaTomaElCentro() {
        val antes = escenaDe(mezcla, 105_500.0, true)
        val luego = escenaDe(mezcla, 107_200.0, true)
        assertTrue(antes.entra.x > 0.2f && antes.sale.escala >= antes.entra.escala)
        assertTrue(abs(luego.entra.x) < 0.08f && luego.entra.escala > luego.sale.escala)
    }

    @Test fun sinCarruselNadaSeMueveDeLado() {
        for ((_, x) in cada(mezcla, false)) assertTrue(x.sale == Pose(0f, 1f, 1f) && x.entra.x == 0f)
    }

    @Test fun elBrilloPasaUnaVezPorPortada() {
        for (p in listOf(mezcla, relevo)) {
            val e = cada(p, true).map { it.second }
            fun veces(v: List<Float>) = v.zipWithNext().count { (a, b) -> a < 0 && b >= 0 }
            assertEquals(1, veces(e.map { it.brilloSale }))
            assertEquals(1, veces(e.map { it.brilloEntra }))
        }
    }

    @Test fun elRelojNoSeEscapaEnPausa() {
        assertEquals(5_000.0, RelojCruce(5_000, 100, sonando = false).ahora(9_999), 0.0)
        assertEquals(5_040.0, RelojCruce(5_000, 100, sonando = true).ahora(140), 0.0)
        // Si el servicio deja de avisar, no sigue solo para siempre.
        assertEquals(6_000.0, RelojCruce(5_000, 100, sonando = true).ahora(90_000), 0.0)
    }
}
