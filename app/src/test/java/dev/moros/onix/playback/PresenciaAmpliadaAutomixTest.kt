package dev.moros.onix.playback

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class PresenciaAmpliadaAutomixTest {
    private val fin = 100_000L
    private val dj = MezclaDjAutomix(TransicionDj.CONTRASTE, "", 0.55f, 1f, 1f, null, 0, 0)
    private val corta = FundidoAutomix(4_268, 0.5f, "Contraste", true, dj = dj)
    private val golpesA = (70..99).map { AcentoAutomix(it * 1_000L, 1.4f, true) }
    private val golpesB = (1..18).map { AcentoAutomix(it * 1_000L, 1.3f, true) }

    private fun pista(
        inicio: Long, hasta: Long, voces: LongRange = LongRange.EMPTY, bajo: Double = 0.015,
        hueco: LongRange = LongRange.EMPTY, silencio: Long = 0,
    ) = EnergiaAutomix(inicio, hasta).apply {
        for (ms in inicio until hasta step 250L) {
            if (ms in hueco) continue
            val potencia = if (ms < silencio) 0.0 else 0.05
            medir(ms * 1000, (ms + 250) * 1000, potencia, minOf(bajo, potencia), 0.85f,
                if (ms in voces) potencia * 0.6 else 0.0)
        }
    }

    private val a = pista(68_000, fin)
    private val b = pista(0, 28_000)
    private fun plan(
        base: FundidoAutomix = corta, salida: EnergiaAutomix = a, entrada: EnergiaAutomix = b,
        posicion: Long = 0, margen: Long = 30_000, afinidad: AfinidadAutomix = AfinidadAutomix.INCIERTA,
        acentos: List<AcentoAutomix> = golpesB, volumen: Float = 1f, anterior: EntradaAnticipadaDj? = null,
    ) = RelevoMusicalAutomix(salida, entrada).entradaConPresencia(base, fin, 160, posicion, margen, anterior,
        fin - base.duracionMs, fin - base.duracionMs / 2, golpesA, acentos, null, afinidad, 1f, volumen)

    @Test fun sustituyeContrasteSoloConAcentosYUnaMejoraAudibleEstimada() {
        val propuesta = checkNotNull(plan())
        val mezcla = propuesta.aplicar(corta, fin)
        assertEquals(TransicionDj.CAPAS, mezcla.dj?.tipo)
        assertTrue(mezcla.duracionMs in 8_000L..12_000L)
        assertTrue(propuesta.porAcentos)
        assertTrue(golpesA.any { it.ms == propuesta.relevoMs })
        assertTrue(golpesB.any { it.ms == propuesta.relevoMs - propuesta.inicioMs })
        val duracion = mezcla.duracionMs - 160
        val centro = (propuesta.relevoMs - propuesta.inicioMs).toFloat() / duracion
        val musica = RelevoMusicalAutomix(a, b)
        val definitiva = musica.intercambiarGraves(mezcla.copy(centro = centro), propuesta.inicioMs,
            fin - 160, 0, 1.0, true)
        val actual = musica.presencia(definitiva, propuesta.inicioMs, fin - 160, 0, 1.0, 1f, 1f, true)
        assertTrue(actual.estimadaMs!! in 5_000L..8_000L)
        assertTrue(actual.estimadaMs >= propuesta.presenciaAnteriorMs!! + 1_000L)
        assertEquals(0.85f, mezcla.dj!!.picoEntrada)
        assertNull(plan(acentos = emptyList()))
        assertNull(plan(margen = 7_500))
        assertNull(plan(volumen = 0.02f))
        assertNull(plan(afinidad = AfinidadAutomix.DISTANTE))
        assertNull(plan(base = corta.copy(dj = dj.copy(tipo = TransicionDj.RITMO))))
    }

    @Test fun evitaLasVocesDesplazandoLaEntradaSinCortarElInicio() {
        val vocesA = pista(68_000, fin, 94_000L..95_750L)
        val vocesB = pista(0, 28_000, 5_000L..6_750L)
        val base = corta.copy(duracionMs = 10_770, dj = dj.copy(tipo = TransicionDj.SUBIDA))
        val propuesta = checkNotNull(plan(base, vocesA, vocesB))
        assertTrue(propuesta.inicioMs < fin - base.duracionMs)
        for (t in propuesta.inicioMs + 125 until fin step 250) {
            assertFalse(vocesA.ventanaDj(t)!!.mediosDestacados &&
                vocesB.ventanaDj(t - propuesta.inicioMs)!!.mediosDestacados)
        }
        assertNull(plan(base, vocesA, pista(0, 28_000, 0L..28_000L)))
        assertNull(plan(base, vocesA, pista(0, 28_000, hueco = 1_000L..2_000L)))
    }

    @Test fun conservaUnCruceBuenoTrasElSilencioLargo() {
        val anterior = EntradaAnticipadaDj(fin - 13_250, fin - 7_250, "Caída", 0.85f, 0.85f)
        val entrada = pista(0, 28_000, silencio = 10_816)
        val capas = corta.copy(duracionMs = 9_460, dj = dj.copy(tipo = TransicionDj.CAPAS))
        assertNull(plan(capas, entrada = entrada, posicion = 10_816, anterior = anterior))
        assertNull(plan(entrada = pista(0, 16_000, silencio = 10_816), posicion = 10_816))
    }

    @Test fun unSoloIntercambioDeGravesConAtaqueYSinCambiarLaPortada() {
        val capas = corta.copy(duracionMs = 10_000, dj = dj.copy(tipo = TransicionDj.CAPAS))
        fun preparar(a: EnergiaAutomix, b: EnergiaAutomix, golpe: Boolean) =
            RelevoMusicalAutomix(a, b).intercambiarGraves(capas, 90_000, fin, 0, 1.0, golpe)
        val nuevo = preparar(a, b, true)
        val mezcla = nuevo.dj!!
        assertEquals(600L, mezcla.intercambioMs)
        assertEquals(0.75f, mezcla.recorte, 0.0001f)
        assertEquals(0f, mezcla.relevo(0.46f, 0.5f, 10_000), 0f)
        assertEquals(1f, mezcla.relevo(0.54f, 0.5f, 10_000), 0f)
        var previo = 0f
        for (i in 0..1000) {
            val t = i / 1000f
            assertEquals(capas.gananciaEntrada(t), nuevo.gananciaEntrada(t), 0f)
            val x = mezcla.relevo(t, 0.5f, 10_000)
            assertTrue(x in previo..1f)
            previo = x
        }
        assertSame(capas, preparar(a, b, false))
        assertSame(capas, preparar(a, pista(0, 28_000, bajo = 0.001), true))
        assertSame(capas, preparar(pista(68_000, fin, 94_000L..96_000L), pista(0, 28_000, 4_000L..6_000L), true))
    }

    @Test fun recuperaUnPulsoDespuesDeUnSilencioLargoSinInventarPulsosPrevios() {
        val d = DetectorPulsoAutomix(0, 28_000)
        repeat(21) { i ->
            val t = 14_000L + i * 500L
            d.medir(t * 1000, 0.4, 0.4, 0.25)
            d.medir((t + 150) * 1000, 0.2, 0.2, 0.0)
            d.medir((t + 305) * 1000, 0.0, 0.0, 0.25)
        }
        val nueva = d.recuperar(LecturaPulso(null), 10_816, false)
        val p = checkNotNull(nueva.pulso)
        assertEquals(500.0, p.periodoMs, 5.0)
        assertTrue(p.primerGolpeMs >= 14_000)
        assertTrue(nueva.diagnostico!!.contains("coincidentes"))
        assertSame(nueva, d.recuperar(nueva, 10_816, false))
        assertNull(d.recuperar(LecturaPulso(null), 0, false).pulso)
    }

    @Test fun confirmaElFinalYAcotaElIntercambioAUnPulso() {
        val d = DetectorPulsoAutomix(68_000, fin)
        repeat(22) { i ->
            d.medir((85_000L + 500L * i) * 1000L, 0.32, 0.4, 0.3)
        }
        val pulso = checkNotNull(d.recuperar(LecturaPulso(null), fin, true).pulso)
        assertEquals(500.0, pulso.periodoMs, 5.0)
        assertTrue(pulso.ultimoGolpeMs < 96_000)
        val f = corta.copy(duracionMs = 10_000, dj = dj.copy(tipo = TransicionDj.RITMO, pulsoSalida = pulso))
        val mezcla = RelevoMusicalAutomix(a, b).intercambiarGraves(f, 90_000, fin, 0, 1.0, true)
        assertEquals(500L, mezcla.dj!!.intercambioMs)
        val subida = EnergiaAutomix(0, 28_000).apply {
            medir(0, 5_000_000, 0.05, potenciaGrave = 0.001)
            medir(5_000_000, 28_000_000, 0.05, potenciaGrave = 0.02)
        }
        val porEnergia = RelevoMusicalAutomix(a, subida).intercambiarGraves(
            f.copy(dj = dj.copy(tipo = TransicionDj.SUBIDA)), 90_000, fin, 0, 1.0, false)
        assertEquals(950L, porEnergia.dj!!.intercambioMs)
    }

    @Test fun seAbstieneEnGolpesSinPatron() {
        val r = Random(1318)
        repeat(40) {
            val d = DetectorPulsoAutomix(0, 28_000)
            var t = 100L
            while (t < 28_000L) {
                d.medir(t * 1000, r.nextDouble(), r.nextDouble(), r.nextDouble())
                t += r.nextLong(100, 520)
            }
            assertNull(d.recuperar(LecturaPulso(null), 0, false).pulso)
        }
    }
}
