package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Test

class MezclaDjAutomixTest {
    private val salida = TramoDj(0, 0.34, 0.8f, EstiloDj.ELECTRONICA,
        PulsoAutomix(500.0, 90_100.0, 80_100, 99_600), emptyList())
    private val entrada = salida.copy(pulso = PulsoAutomix(500.0, 100.0, 100, 14_600))
    private fun plan(a: TramoDj, b: TramoDj) = mezclaDj(a, b, 100_000, 0, true)

    @Test fun eligeSegunEstiloYAudioSinForzarUnaRejilla() {
        val baile = plan(salida, entrada)
        assertEquals(TransicionDj.RITMO, baile.dj?.tipo)
        assertEquals(10_000L, baile.duracionMs)
        assertEquals(0.51f, baile.centro, 0.001f)
        val otroTempo = entrada.copy(pulso = entrada.pulso!!.copy(periodoMs = 510.0))
        assertEquals(TransicionDj.CONTRASTE, plan(salida, otroTempo).dj?.tipo)
        val regional = entrada.copy(estilo = EstiloDj.REGIONAL, graves = 0.04)
        assertEquals(TransicionDj.CONTRASTE, plan(salida, regional).dj?.tipo)
        val suave = plan(salida, regional.copy(suaveMs = 4500))
        assertEquals(TransicionDj.SUBIDA, suave.dj?.tipo)
        assertEquals(0f, suave.dj!!.recorte, 0f)
        assertTrue(suave.centro > 0.5f)
        assertEquals(TransicionDj.CAPAS, plan(salida, entrada.copy(estilo = EstiloDj.SUAVE)).dj?.tipo)
        assertNotEquals(TransicionDj.RITMO, mezclaDj(salida, entrada, 100_000, 0, false).dj?.tipo)
    }

    @Test fun reservaDoceSegundosParaElCasoDeDosExtremosMuySuaves() {
        val a = salida.copy(suaveMs = 6000, estilo = null)
        val b = entrada.copy(suaveMs = 5250, pulso = null, estilo = null)
        val plan = plan(a, b)
        assertEquals(12_000L, plan.duracionMs)
        assertEquals(11_250L, plan.extremosSuavesMs)
        assertEquals(TransicionDj.CAPAS, plan.dj?.tipo)
        val anterior = FundidoAutomix.elegir(6000, 5250)
        fun tiempoCompartido(f: FundidoAutomix) = (0..f.duracionMs step 10).count {
            f.gananciaEntrada(it.toFloat() / f.duracionMs) in 0.25f..0.75f
        }
        assertTrue(tiempoCompartido(plan) > 2 * tiempoCompartido(anterior))
    }

    @Test fun conservaElMargenEnLosPicosYHaceUnSoloRelevo() {
        for (tipo in TransicionDj.entries) {
            val dj = plan(salida, entrada).dj!!.copy(tipo = tipo)
            var anterior = 0f
            assertEquals(0f, dj.proporcion(0f), 0.00001f)
            assertEquals(1f, dj.proporcion(1f), 0.00001f)
            for (i in 0..100) {
                val x = dj.proporcion(i / 100f)
                val nivel = dj.nivel(x)
                assertTrue(x >= anterior)
                assertTrue(x * nivel <= 1.00001f && (1 - x) * nivel <= 1.00001f)
                assertTrue(0.8 * nivel <= 0.96001)
                anterior = x
            }
            assertEquals(1f, dj.copy(picoSalida = 1f, picoEntrada = 1f).nivel(0.5f), 0f)
            assertEquals(0f, dj.relevo(0f, 0.5f), 0f)
            assertEquals(1f, dj.relevo(1f, 0.5f), 0f)
            assertEquals(0.5f, dj.relevo(0.5f, 0.5f), 0.001f)
        }
    }

    @Test fun combinaEtiquetasYEnergiaSoloConLecturaSuficiente() {
        val energia = EnergiaAutomix(0, 16_000)
        energia.medir(0, 3_000_000, 0.1, 0.03, 0.7f)
        assertNull(energia.tramoDj(0, true, null, emptyList()))
        energia.medir(3_000_000, 12_000_000, 0.1, 0.03, 0.75f)
        val perfil = checkNotNull(energia.tramoDj(0, true, null, listOf("Reggaetón")))
        assertEquals(0.3, perfil.graves, 0.001)
        assertEquals(0.75f, perfil.pico, 0f)
        assertEquals(EstiloDj.URBANO, perfil.estilo)
        assertEquals(EstiloDj.ELECTRONICA, EstiloDj.de(listOf("progressive house")))
        assertEquals(EstiloDj.REGIONAL, EstiloDj.de(listOf("norteño")))
        assertNull(EstiloDj.de(emptyList()))
    }

    @Test fun cruzaLosAcentosEnElCentroRespetandoRecorteYTope() {
        val a = listOf(AcentoAutomix(96_100, 3f))
        val b = listOf(AcentoAutomix(6_000, 2f))
        val relevo = relevoPorAcentos(92_000, 100_000, 2_000, 0.5f, a, b)
        assertEquals(RelevoDj(92_100, 96_100), relevo)
        assertNull(relevoPorAcentos(92_000, 100_000, 0, 0.5f, a, b))
        assertNull(relevoPorAcentos(92_000, 100_000, 2_000, 0.5f, a, listOf(AcentoAutomix(6_000, 0.3f))))
        assertNull(relevoPorAcentos(88_000, 100_000, 0, 0.5f, listOf(AcentoAutomix(93_900, 2f)), b))
    }

    @Test fun conservaElHistorialAlCompararModos() {
        val historial = HistorialAutomix()
        val normal = InformeAutomix(ParejaAutomix("a", "b"), "A → B", true, "Fundido")
        val dj = normal.copy(djActivo = true)
        listOf(normal, dj).forEach(historial::registrar)
        assertEquals(listOf(dj, normal), historial.informes.value)
    }

    @Test fun permiteUnPulsoTardioSoloSiHayTiempoParaMezclarlo() {
        val tarde = entrada.pulso!!.copy(primerGolpeMs = 4100L)
        assertNull(entradaAlPulso(90_000, salida.pulso!!, tarde).inicioMs)
        assertEquals(90_000L, entradaAlPulso(90_000, salida.pulso, tarde, 0, 6000).inicioMs)
    }

    @Test fun recortaGravesSinCruzarCanalesYDevuelveElAudioIntacto() {
        fun amplitud(hz: Double): Double {
            val filtro = GravesAutomix(48000)
            var energia = 0.0
            var original = 0.0
            repeat(24000) { i ->
                val x = (14000 * sin(2 * PI * hz * i / 48000)).toInt().toShort()
                filtro.avanzar(0.82f)
                val y = filtro.procesar(x, 0)
                assertEquals(0, filtro.procesar(0, 1).toInt())
                if (i >= 12000) {
                    energia += y * y
                    original += x * x
                }
            }
            repeat(7200) { filtro.avanzar(0f) }
            assertFalse(filtro.activo)
            assertEquals(12345, filtro.procesar(12345, 0).toInt())
            return sqrt(energia / original)
        }
        assertTrue(amplitud(50.0) < 0.40)
        assertTrue(amplitud(2000.0) > 0.96)
    }
}
