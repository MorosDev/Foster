package dev.moros.onix.playback

import org.junit.Assert.*
import org.junit.Test

class EntradaAnticipadaAutomixTest {
    private val a = PulsoAutomix(500.0, 90_000.0, 76_000, 99_500, 0.85)
    private val b = PulsoAutomix(510.0, 0.0, 0, 15_300, 0.82)
    private val capas = FundidoAutomix(8_000, 0.5f, "base", true, dj =
        MezclaDjAutomix(TransicionDj.CAPAS, "", 0.55f, 0.8f, 0.8f, null, 0, 0))
    private val ritmo = capas.copy(duracionMs = 10_000, dj = capas.dj!!.copy(
        tipo = TransicionDj.RITMO, pulsoSalida = a, velocidadEntrada = 1.02))

    private fun tramo(
        desde: Long, hasta: Long, cambio: Long = -1, voces: LongRange = LongRange.EMPTY,
        hueco: LongRange = LongRange.EMPTY, silencio: Boolean = false,
    ): EnergiaAutomix {
        val e = EnergiaAutomix(desde, hasta)
        for (ms in desde until hasta step 250) {
            if (ms in hueco) continue
            val fuerte = cambio < 0 || (if (desde == 0L) ms >= cambio else ms < cambio)
            val energia = if (silencio) 0.0 else if (fuerte) 0.12 else 0.008
            e.medir(ms * 1000, (ms + 250) * 1000, energia, potenciaMedia = if (ms in voces) energia * 0.65 else 0.0)
        }
        return e
    }

    private fun plan(
        base: FundidoAutomix = capas, salida: EnergiaAutomix = tramo(68_000, 100_000),
        entrada: EnergiaAutomix = tramo(0, 28_000), posicion: Long = 0,
        disponible: Long = 30_000, pulso: PulsoAutomix? = null, especial: Boolean = false, acento: Boolean = false,
    ) = entradaAnticipadaDj(base, 100_000, posicion, disponible, salida, entrada, pulso, especial, acento)

    @Test fun calculaHaciaAtrasConElRecorteRealDeLaEntrada() {
        val salida = tramo(68_000, 100_000, 94_000)
        val entrada = tramo(0, 28_000, 12_000)
        val p = plan(salida = salida, entrada = entrada, posicion = 2000)!!
        assertEquals(84_000L, p.inicioMs)
        assertEquals(94_000L, p.relevoMs)
        assertTrue(p.motivo.contains("subida"))
        assertNull(plan(salida = salida, entrada = entrada, posicion = 2000, acento = true,
            base = capas.copy(duracionMs = 11_750)))
    }

    @Test fun permiteVeinticuatroSoloEnInstrumentalesConDosCambios() {
        val x = tramo(68_000, 100_000, 88_000)
        val y = tramo(0, 28_000, 12_000)
        assertEquals(76_000L, plan(salida = x, entrada = y, especial = true)!!.inicioMs)
        assertTrue(plan(salida = x, entrada = y)!!.inicioMs >= 84_000)
        assertEquals(88_000L, plan(especial = true)!!.inicioMs)
    }

    @Test fun respetaLaRejillaCorregidaYLaConfianza() {
        val p = plan(ritmo, pulso = b)!!
        assertEquals(84_000L, p.inicioMs)
        assertEquals(92_000L, p.relevoMs)
        assertEquals(p.inicioMs, entradaAlPulso(p.inicioMs, a, b, velocidadEntrada = 1.02).inicioMs)
        assertNull(plan(ritmo, pulso = b.copy(confianza = 0.65)))
        assertNull(plan(ritmo, pulso = b.copy(ultimoGolpeMs = 4_000)))
        assertNull(plan(ritmo, pulso = b.copy(periodoMs = 560.0)))
        val largo = plan(ritmo, tramo(68_000, 100_000, 90_000), tramo(0, 28_000, 10_250), pulso = b)!!
        assertEquals(80_000L, largo.inicioMs)
        assertEquals(90_000L, largo.relevoMs)
    }

    @Test fun mantieneLaAlternativaHabitualSiNoHayCoberturaOSeCruzanLasVoces() {
        assertNull(plan(entrada = tramo(0, 28_000, hueco = 1250L..1750L)))
        assertNull(plan(entrada = tramo(0, 28_000, silencio = true)))
        assertNull(plan(salida = tramo(68_000, 100_000, voces = 90_000L..98_000L),
            entrada = tramo(0, 28_000, voces = 3000L..8000L)))
        assertNull(plan(base = capas.copy(dj = capas.dj!!.copy(tipo = TransicionDj.CONTRASTE))))
        assertNull(plan(base = FundidoAutomix.base))
    }

    @Test fun incluyeLosPicosFueraDeLosDoceSegundosOriginales() {
        val x = EnergiaAutomix(68_000, 100_000)
        x.medir(68_000_000, 85_000_000, 0.1, pico = 0.98f)
        x.medir(85_000_000, 100_000_000, 0.1, pico = 0.65f)
        val y = EnergiaAutomix(0, 28_000)
        y.medir(0, 16_000_000, 0.1, pico = 0.4f)
        y.medir(16_000_000, 28_000_000, 0.1, pico = 0.96f)
        val p = plan(ritmo, x, y, pulso = b)!!
        assertEquals(0.98f, p.picoSalida, 0f)
        assertEquals(0.96f, p.picoEntrada, 0f)
        assertEquals(0.65f, x.picoEntre(88_000, 100_000), 0f)
        assertEquals(1f, x.picoEntre(67_000, 100_000), 0f)
        assertEquals(1f, EnergiaAutomix(0, 2000).picoEntre(0, 2000), 0f)
    }

    @Test fun respetaElMargenDePreparacionYElCambioDeControles() {
        assertNull(plan(disponible = 9_999))
        val p = plan(disponible = 10_500)!!
        assertEquals(90_000L, p.inicioMs)
        assertTrue(p.vigente(89_950, dj = true, alinear = true, frase = false))
        assertFalse(p.vigente(90_101, true, true, false))
        assertFalse(p.vigente(80_000, false, true, false))
        assertFalse(p.vigente(80_000, true, false, false))
        assertFalse(p.vigente(80_000, true, true, true))
    }
}
