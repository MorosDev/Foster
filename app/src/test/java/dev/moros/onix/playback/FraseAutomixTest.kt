package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FraseAutomixTest {
    private val salida = PulsoAutomix(500.0, 55_000.0, 42_000L, 59_500L)
    private val entrada = PulsoAutomix(500.0, 605.0, 105L, 9_605L)

    private fun acentos(compases: Int) = (0..119).map { i ->
        val peso = when {
            (i - 110) % (4 * compases) == 0 -> 3f
            (i - 110) % 4 == 0 -> 1.5f
            else -> 1f
        }
        AcentoAutomix(500L * i, peso)
    }

    private fun buscar(lista: List<AcentoAutomix>) = entradaPorFrase(60_000, 57_500, salida, 0, lista)

    @Test
    fun distingueCuatroOchoYDieciseisSinConfundirSubdivisiones() {
        for (n in listOf(4, 8, 16)) {
            assertEquals(FraseAutomix(55_000, n, 55_000), buscar(acentos(n)))
        }
    }

    @Test
    fun unPulsoUniformeUnCompasRepetidoOUnSoloAcentoNoSonFrases() {
        assertNull(buscar(acentos(1)))
        assertNull(buscar(acentos(4).map { it.copy(fuerza = if (it.ms == 55_000L) 4f else 1f) }))
        assertNull(buscar(acentos(4).map { it.copy(fuerza = 1f) }))
    }

    @Test
    fun descartaTramosIncompletosYLimitesFueraDeLaVentana() {
        assertNull(buscar(acentos(16).filter { it.ms >= 42_000L }))
        assertNull(buscar(acentos(4).filter { it.fuerza == 3f }))
        assertNull(entradaPorFrase(60_000, 54_000, salida, 0, acentos(4)))
        assertNull(entradaPorFrase(60_000, 57_500, salida.copy(ultimoGolpeMs = 54_500), 0, acentos(4)))
    }

    @Test
    fun respetaLaPosicionDeEntradaYElTiempoDebilPrevio() {
        val golpes = (0..19).map { AcentoAutomix(105L + 500L * it, if (it % 4 == 1) 2f else 1f) }
        val lectura = LecturaPulso(entrada, acentos = golpes)
        val espera = inicioDeCompas(lectura, 100L)
        assertEquals(505L, espera)
        assertEquals(FraseAutomix(54_495, 8, 55_000), entradaPorFrase(60_000, 57_500, salida, espera!!, acentos(8)))
        assertNull(inicioDeCompas(lectura.copy(acentos = golpes.map { it.copy(fuerza = 1f) }), 100))
        assertNull(inicioDeCompas(lectura.copy(pulso = null), 100))
    }

    @Test
    fun enlazaAnalisisDeDosTramosConLaEntradaA120Bpm() {
        val anteriores = DetectorPulsoAutomix(0, 42_000)
        val final = DetectorPulsoAutomix(42_000, 60_000)
        val principio = DetectorPulsoAutomix(0, 10_000)
        repeat(120) { i ->
            val ms = 105L + i * 500L
            val fuerza = when {
                (i - 110) % 64 == 0 -> 0.8
                (i - 110) % 4 == 0 -> 0.19
                else -> 0.08
            }
            val detector = if (ms < 42_000) anteriores else final
            detector.medir(ms * 1000, fuerza, fuerza)
            if (ms < 10_000) {
                val ataque = if (i % 4 == 0) 0.3 else 0.08
                principio.medir(ms * 1000, ataque, ataque)
            }
        }
        val a = final.detectar()
        val b = principio.detectar()
        val pulso = checkNotNull(a.pulso)
        val base = checkNotNull(entradaAlPulso(57_500, pulso, checkNotNull(b.pulso), 0).inicioMs)
        val espera = checkNotNull(inicioDeCompas(b, 0))
        assertNull(entradaPorFrase(60_000, base, pulso, espera, a.acentos))
        assertEquals(FraseAutomix(55_000, 16, 55_105),
            entradaPorFrase(60_000, base, pulso, espera, anteriores.detectarAcentos() + a.acentos))
    }

    @Test
    fun conservaAmbasVariantesEnElDiagnostico() {
        val historial = HistorialAutomix()
        val con = InformeAutomix(ParejaAutomix("a", "b"), "A → B", true, "Frase", frasesActivas = true)
        val sin = con.copy(frasesActivas = false)
        listOf(con, sin).forEach(historial::registrar)
        assertEquals(listOf(sin, con), historial.informes.value)
    }
}
