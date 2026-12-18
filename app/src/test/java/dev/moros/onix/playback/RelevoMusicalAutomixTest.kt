package dev.moros.onix.playback

import org.junit.Assert.*
import org.junit.Test

class RelevoMusicalAutomixTest {
    private val a = TramoDj(0, 0.35, 0.9f, null,
        PulsoAutomix(500.0, 90_000.0, 80_000, 99_500, 0.82), emptyList())
    private val b = a.copy(pulso = PulsoAutomix(510.0, 0.0, 0, 15_300, 0.76))
    private fun plan(salida: TramoDj = a, entrada: TramoDj = b) = mezclaDj(salida, entrada, 100_000, 0, true)

    @Test fun conservaLasCapasYElAcentoConPulsoInciertoADobleTiempo() {
        // Caso sintético inspirado en 136 → 67 BPM con 6250 ms suaves.
        val salida = a.copy(suaveMs = 6250, pulso = a.pulso!!.copy(periodoMs = 440.0, confianza = 0.54))
        val entrada = b.copy(estilo = EstiloDj.URBANO, pulso = b.pulso!!.copy(periodoMs = 900.0))
        val f = plan(salida, entrada)
        assertEquals(TransicionDj.CAPAS, f.dj?.tipo)
        assertEquals(1.0, f.dj!!.velocidadEntrada, 0.0)
        assertNull(entradaAlPulso(88_250, salida.pulso!!, entrada.pulso!!).inicioMs)
        val acento = relevoPorAcentos(100_000 - f.duracionMs, 100_000, 0, f.centro,
            listOf(AcentoAutomix(91_400, 2f)), listOf(AcentoAutomix(3_302, 2f)))
        assertEquals(11_902L, 100_000 - acento!!.inicioMs)
    }

    @Test fun alargaSoloSiEncajanYVuelveALaVelocidadOriginal() {
        for (periodo in listOf(490.0, 510.0, 500.0)) {
            val f = plan(entrada = b.copy(pulso = b.pulso!!.copy(periodoMs = periodo)))
            assertEquals(TransicionDj.RITMO, f.dj?.tipo)
            assertEquals(10_000L, f.duracionMs)
            val velocidad = f.dj!!.velocidadEntrada
            assertEquals(500.0, periodo / velocidad, 0.001)
            assertEquals(velocidad.toFloat(), velocidadDeRelevo(velocidad, 5000), 0f)
            assertEquals(1f, velocidadDeRelevo(velocidad, -10), 0f)
            val pasos = (2000L downTo 0L step 500L).map { velocidadDeRelevo(velocidad, it) }
            assertEquals(pasos.sortedByDescending { kotlin.math.abs(it - 1f) }, pasos)
        }
    }

    @Test fun respetaLosLimitesDeLaRejillaYLaFuente() {
        assertEquals(1.0, mezclaDj(a, b, 100_000, 0, false).dj!!.velocidadEntrada, 0.0)
        assertEquals(1.0, mezclaDj(a, b, 100_000, 0, true, permitirTempo = false).dj!!.velocidadEntrada, 0.0)
        for (pulso in listOf(b.pulso!!.copy(confianza = 0.69), b.pulso.copy(ultimoGolpeMs = 2500),
            b.pulso.copy(periodoMs = 515.0), b.pulso.copy(periodoMs = 480.0))) {
            assertEquals(1.0, plan(entrada = b.copy(pulso = pulso)).dj!!.velocidadEntrada, 0.0)
        }
        val corta = a.copy(pulso = a.pulso!!.copy(primerGolpeMs = 91_000))
        assertEquals(8_000L, plan(corta).duracionMs)
        val doble = plan(a.copy(pulso = a.pulso.copy(periodoMs = 440.0)), b.copy(pulso = b.pulso.copy(periodoMs = 900.0)))
        assertEquals(900.0 / 880, doble.dj!!.velocidadEntrada, 0.0001)
    }

    @Test fun escalaSoloElTiempoDesdeElRecorteInclusoAlBuscarLaFrase() {
        val pulso = b.pulso!!.copy(referenciaMs = 3020.0, primerGolpeMs = 3020)
        val acentos = (0..15).map { AcentoAutomix(3020L + it * 510, if (it % 4 == 1) 2f else 1f) }
        assertEquals(90_000L, entradaAlPulso(90_000, a.pulso!!, pulso, 2000, 1500, 1.02).inicioMs)
        assertEquals(1500L, inicioDeCompas(LecturaPulso(pulso, acentos = acentos), 2000, 1500, 1.02))
    }

    private fun energia(desde: Long = 0, voz: LongRange = LongRange.EMPTY, cae: Boolean? = null): EnergiaAutomix {
        val e = EnergiaAutomix(desde, desde + 10000)
        for (ms in 0L until 10_000 step 250) {
            val potencia = if (cae == null || cae == (ms < 6000)) 0.1 else 0.004
            e.medir((desde + ms) * 1000, (desde + ms + 250) * 1000, potencia,
                potenciaMedia = if (ms in voz) potencia * 0.6 else 0.0)
        }
        return e
    }

    @Test fun buscaCambioDeIntensidadEnUnPulsoYRespetaElAcentoFijo() {
        val musica = RelevoMusicalAutomix(energia(90_000, cae = true), energia(cae = false))
        val ajuste = musica.elegir(90_000, 100_000, 0, 1.0, 0.5f, a.pulso, false)
        assertEquals(0.6f, ajuste.centro, 0.001f)
        assertFalse(ajuste.separarVoces)
        assertEquals(0.5f, musica.elegir(90_000, 100_000, 0, 1.0, 0.5f, null, true).centro, 0f)
    }

    @Test fun juntaLaSubidaDeLaEntradaConLaCaidaDelFinalSinForzarCambiosDebiles() {
        val salida = energia(90_000, cae = true)
        val musica = RelevoMusicalAutomix(salida, energia(cae = false))
        assertEquals(RelevoDj(90_500, 96_000), musica.porIntensidad(90_000, 100_000, 500, 0.5f))
        assertNull(RelevoMusicalAutomix(salida, energia()).porIntensidad(90_000, 100_000, 0, 0.5f))
    }

    @Test fun buscaUnHuecoYAcortaElRelevoSoloSiPersistenLasDosPosiblesVoces() {
        fun elegir(voz: LongRange) = RelevoMusicalAutomix(energia(90_000, 0L..9999), energia(voz = voz))
            .elegir(90_000, 100_000, 0, 1.0, 0.5f, null, false)
        val hueco = elegir(0L..5250)
        assertTrue(hueco.centro > 0.5f)
        assertFalse(hueco.separarVoces)
        assertTrue(elegir(0L..9999).separarVoces)
        assertEquals(CentroDj(0.5f, false, null), elegir(5000L..5000))
        val sinDatos = RelevoMusicalAutomix(energia(90_000), EnergiaAutomix(0, 10_000))
        assertEquals(CentroDj(0.5f, false, null), sinDatos.elegir(90_000, 100_000, 0, 1.0, 0.5f, null, false))
        val dj = plan().dj!!
        val breve = dj.copy(separarVoces = true)
        assertTrue(breve.proporcion(0.3f) < dj.proporcion(0.3f))
        assertTrue(breve.proporcion(0.7f) > dj.proporcion(0.7f))
        assertEquals(0.5f, breve.proporcion(0.5f), 0f)
    }
}
