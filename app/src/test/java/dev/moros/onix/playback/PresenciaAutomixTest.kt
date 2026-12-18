package dev.moros.onix.playback

import org.junit.Assert.*
import org.junit.Test

class PresenciaAutomixTest {
    private val dj = MezclaDjAutomix(TransicionDj.CAPAS, "", 0.82f, 1f, 1f, null, 0, 0)
    private val base = FundidoAutomix(12_000, 6000f / 11840f, "", true, dj = dj)
    private val fin = 100_000L

    private fun tramo(desde: Long, hasta: Long, potencia: Double = 0.04, graves: Double = 0.0) =
        EnergiaAutomix(desde, hasta).apply {
            medir(desde * 1000, hasta * 1000, potencia, potenciaGrave = graves)
        }

    private fun estimar(
        f: FundidoAutomix = base, a: EnergiaAutomix = tramo(68_000, fin), b: EnergiaAutomix = tramo(0, 28_000),
        pos: Long = 0, velocidad: Double = 1.0, nivelA: Float = 1f, nivelB: Float = 1f, intenso: Boolean = true,
    ) = RelevoMusicalAutomix(a, b).presencia(f, fin - f.duracionMs + 160, fin, pos, velocidad, nivelA, nivelB, intenso)

    @Test fun ampliaElTiempoCompartidoConLosTiemposDeLasCapturasYAudioSintetico() {
        val primera = estimar()
        assertEquals(7000L, primera.habitualMs)
        assertEquals(9250L, primera.estimadaMs)
        assertEquals(0f, primera.sesgo)
        val x = base.gananciaEntrada(2000f / 11840f)
        assertTrue(primera.repartir(x) > x)
        // La segunda captura no informa el centro. Probar con el relevo a mitad del cruce.
        val segunda = estimar(base.copy(duracionMs = 9185, centro = 0.5f), pos = 1415L)
        assertTrue(segunda.estimadaMs!! > segunda.habitualMs!!)
        val tercera = estimar(base.copy(duracionMs = 11_250, centro = 3500f / 11090f), pos = 3041L)
        assertTrue(tercera.sesgo!! < 0f)
        assertTrue(tercera.estimadaMs!! >= tercera.habitualMs!! + 1500L)
    }

    @Test fun favoreceLaPistaDebilSinSuperarElVolumenIndividual() {
        val bajaB = estimar(b = tramo(0, 28_000, 0.01))
        val bajaA = estimar(a = tramo(68_000, fin, 0.01))
        assertTrue(bajaB.repartir(0.5f) > 0.5f)
        assertTrue(bajaA.repartir(0.5f) < 0.5f)
        assertEquals(bajaB, estimar(nivelB = 0.5f))
        assertEquals(bajaA, estimar(nivelA = 0.5f))
        val bajos = estimar(b = tramo(0, 28_000, graves = 0.035))
        assertTrue(bajos.habitualMs!! < estimar().habitualMs!!)
        assertTrue(bajos.estimadaMs!! > bajos.habitualMs)
    }

    @Test fun conservaLa1315AlDesactivarOAlDetectarRiesgo() {
        val apagada = estimar(intenso = false)
        assertFalse(apagada.intenso)
        assertEquals(7000L, apagada.estimadaMs)
        val vocesA = EnergiaAutomix(68_000, 100_000)
        vocesA.medir(68_000_000, 90_000_000, 0.04)
        vocesA.medir(90_000_000, 91_000_000, 0.04, potenciaMedia = 0.03)
        vocesA.medir(91_000_000, 100_000_000, 0.04)
        val vocesB = EnergiaAutomix(0, 28_000).apply {
            medir(0, 28_000_000, 0.04, potenciaMedia = 0.03)
        }
        val choque = estimar(a = vocesA, b = vocesB)
        assertEquals("Posibles voces simultáneas", choque.motivo)
        val opciones = listOf(apagada, estimar(base.copy(dj = dj.copy(separarVoces = true))),
            estimar(base.copy(dj = dj.copy(tipo = TransicionDj.CONTRASTE))),
            choque, estimar(b = tramo(0, 28_000, 0.0)),
            estimar(b = tramo(0, 28_000, 0.000001)), estimar(b = tramo(0, 9_000)))
        for (opcion in opciones) {
            assertNull(opcion.sesgo)
            assertEquals(opcion.habitualMs, opcion.estimadaMs)
            for (i in 0..100) assertEquals(i / 100f, opcion.repartir(i / 100f), 0f)
        }
    }

    @Test fun noUsaSilencioInicialNiInventaUnaMedidaCuandoFaltanDatos() {
        val b = EnergiaAutomix(0, 16_000).apply {
            medir(0, 3_000_000, 0.0)
            medir(3_000_000, 16_000_000, 0.04)
        }
        assertEquals(estimar(), estimar(b = b, pos = 3_000))
        assertNull(estimar(b = b, pos = 5_000).estimadaMs)
        // 150 ms disponibles de la última ventana de 250 ms quedan por debajo de la cobertura mínima.
        assertNull(estimar(b = tramo(0, 11_900)).estimadaMs)
        val corta = tramo(0, 12_000)
        // Tras acelerar la entrada un 2,5 %, la lectura ya no cubre todo el cruce.
        assertNotNull(estimar(b = corta).estimadaMs)
        assertNull(estimar(b = corta, velocidad = 1.025).estimadaMs)
        assertEquals(0L, estimar(a = tramo(68_000, fin, 0.0)).estimadaMs)
    }

    @Test fun laCurvaEsMonotonaConMargenDePicosYExtremosIntactos() {
        for (paso in -3..3) {
            val p = PresenciaAutomix(true, 0, 0, paso * 0.04f)
            assertEquals(0f, p.repartir(0f), 0f)
            assertEquals(1f, p.repartir(1f), 0f)
            for ((picoA, picoB) in listOf(1f to 1f, 0.8f to 0.5f, 0.6f to 0.95f)) {
                val mezcla = dj.copy(picoSalida = picoA, picoEntrada = picoB)
                var previo = 0f
                for (i in 0..1000) {
                    val x = p.repartir(i / 1000f)
                    val nivel = mezcla.nivel(x)
                    assertTrue(x in previo..1f)
                    assertTrue(maxOf(x, 1 - x) * nivel <= 1.00001f)
                    assertTrue((picoA * (1 - x) + picoB * x) * nivel <= 1.00001f)
                    previo = x
                }
            }
        }
    }

    @Test fun elHistorialDistingueIntensoDelModoHabitualSinDuplicarEscuchas() {
        val historial = HistorialAutomix()
        val con = InformeAutomix(ParejaAutomix("a", "b"), "A → B", true, "Cruce", djActivo = true, presencia = estimar())
        val sin = con.copy(presencia = estimar(intenso = false))
        val otra = con.copy(presencia = estimar(nivelA = 0.5f))
        listOf(con, sin, otra).forEach(historial::registrar)
        assertEquals(listOf(otra, sin), historial.informes.value)
    }
}
