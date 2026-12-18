package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class TonalidadAutomixTest {
    private val doMayor = TonalidadAutomix(0, false)
    private val laMenor = TonalidadAutomix(9, true)

    /** Fragmentos PCM de prueba, con tiempos de presentación como los de un decodificador. */
    private fun acorde(
        detector: DetectorTonalAutomix, clave: TonalidadAutomix, desde: Long, ms: Long, tasa: Int = 16_000,
        aislada: Boolean = false,
    ) {
        val tercero = if (clave.menor) 3 else 4
        val w = 2 * PI * 440 * 2.0.pow((clave.tonica - 21) / 12.0) / tasa
        val w3 = w * 2.0.pow(tercero / 12.0)
        val w5 = w * 2.0.pow(7 / 12.0)
        repeat((ms * tasa / 1000).toInt()) { i ->
            if (i % 1024 == 0) detector.iniciarBloque(desde * 1000 + i * 1_000_000L / tasa, tasa)
            val resto = if (aislada) 0.0 else 0.15 * (sin(i * w3) + sin(i * w5))
            detector.agregar(0.2 * sin(i * w) + resto)
        }
    }

    @Test fun reconoceLasDoceTonicasEnMayorYMenor() {
        for (menor in listOf(false, true)) for (nota in 0..11) {
            val clave = TonalidadAutomix(nota, menor)
            val d = DetectorTonalAutomix(0, 8_000)
            acorde(d, clave, 0, 8_000)
            assertEquals(clave, d.estimar(0, entrada = true))
        }
    }

    @Test fun eligeLosExtremosRealesConDistintasFrecuenciasDeMuestreo() {
        for (hz in listOf(44_100, 48_000)) {
            val d = DetectorTonalAutomix(90_000, 118_000)
            acorde(d, doMayor, 90_000, 12_000, hz)
            acorde(d, laMenor, 102_000, 12_000, hz)
            assertEquals(doMayor, d.estimar(90_000, true))
            assertEquals(laMenor, d.estimar(114_000, false))
        }
    }

    @Test fun conservaLaEntradaConDiezSegundosDeSilencioYLecturaCorta() {
        val silencio = DetectorInicioSilencioso()
        silencio.medir(0, 10_966_000, 0f, 0.0)
        silencio.medir(10_966_000, 10_976_000, 0.5f, 0.04)
        val inicio = silencio.posicionEntradaMs()
        assertEquals(10_816L, inicio)
        val corta = DetectorTonalAutomix(0, 16_000)
        acorde(corta, laMenor, 10_966, 5_000)
        assertNull(corta.estimar(inicio, true))
        val larga = DetectorTonalAutomix(0, 28_000)
        acorde(larga, laMenor, 10_966, 12_000)
        assertEquals(laMenor, larga.estimar(inicio, true))
        val energia = EnergiaAutomix(0, 16_000)
        energia.medir(0, 10_966_000, 0.0)
        energia.medir(10_966_000, 16_000_000, 0.04)
        assertNull(energia.tramoDj(inicio, true, null, emptyList()))
        assertEquals(8_000L, FundidoAutomix.elegir(4_250, 0).duracionMs)
    }

    @Test fun rechazaSilencioRuidoNotasAisladasYCambiosDeFormato() {
        val d = DetectorTonalAutomix(0, 10_000)
        d.iniciarBloque(0, 44_100)
        repeat(441_000) { d.agregar(0.0) }
        assertNull(d.estimar(0, true))
        val ruido = Random(1317)
        d.iniciarBloque(0, 44_100)
        repeat(441_000) { d.agregar(ruido.nextDouble(-0.5, 0.5)) }
        assertNull(d.estimar(0, true))
        acorde(d, doMayor, 0, 10_000, 44_100, aislada = true)
        assertNull(d.estimar(0, true))
        acorde(d, laMenor, 0, 10_000, 48_000)
        assertNull(d.estimar(0, true))
    }

    @Test fun descartaUnaLecturaConHuecosYUnaModulacionDistante() {
        val incompleta = DetectorTonalAutomix(0, 10_000)
        acorde(incompleta, doMayor, 0, 4_000)
        acorde(incompleta, doMayor, 5_000, 5_000)
        assertNull(incompleta.estimar(0, true))
        val cambio = DetectorTonalAutomix(0, 10_000)
        acorde(cambio, doMayor, 0, 5_000)
        acorde(cambio, TonalidadAutomix(6, false), 5_000, 5_000)
        assertNull(cambio.estimar(10_000, false))
    }

    @Test fun confirmaUnaColaDebilConNotasDelTramoAnteriorSinCopiarlasASilencio() {
        val d = DetectorTonalAutomix(0, 24_000)
        acorde(d, doMayor, 0, 12_000)
        d.iniciarBloque(12_000_000, 16_000)
        repeat(192_000) { d.agregar(0.0) }
        assertNull(d.estimar(24_000, false))
        acorde(d, doMayor, 12_000, 3_200)
        assertEquals(doMayor, d.estimar(24_000, false))
        assertTrue(d.conApoyo)
        acorde(d, TonalidadAutomix(6, false), 12_000, 3_200)
        assertNull(d.estimar(24_000, false))
        assertFalse(d.conApoyo)
    }

    @Test fun confirmaLaEntradaConLaEstrofaPosteriorYRespetaUnaTonalidadLocalClara() {
        val d = DetectorTonalAutomix(0, 28_000)
        d.iniciarBloque(0, 16_000)
        repeat(192_000) { d.agregar(0.0) }
        acorde(d, laMenor, 8_800, 15_200)
        assertEquals(laMenor, d.estimar(0, true))
        assertTrue(d.conApoyo)
        acorde(d, doMayor, 0, 12_000)
        assertEquals(doMayor, d.estimar(0, true))
        assertFalse(d.conApoyo)
    }

    @Test fun laRuedaDistingueRelativasVecinasYElPasoDeDoceAUno() {
        assertEquals("8B", doMayor.camelot)
        assertEquals("8A", laMenor.camelot)
        assertEquals(AfinidadAutomix.MISMA, ArmoniaAutomix(doMayor, doMayor).afinidad)
        assertEquals(AfinidadAutomix.RELATIVA, ArmoniaAutomix(laMenor, doMayor).afinidad)
        val mi = TonalidadAutomix(4, false)
        val si = TonalidadAutomix(11, false)
        assertEquals("12B", mi.camelot)
        assertEquals("1B", si.camelot)
        assertEquals(AfinidadAutomix.VECINA, ArmoniaAutomix(mi, si).afinidad)
        assertEquals(AfinidadAutomix.VECINA, ArmoniaAutomix(si, mi).afinidad)
        assertEquals(AfinidadAutomix.NEUTRA, ArmoniaAutomix(doMayor, TonalidadAutomix(4, true)).afinidad)
        assertEquals(AfinidadAutomix.DISTANTE, ArmoniaAutomix(doMayor, mi).afinidad)
        assertEquals(AfinidadAutomix.INCIERTA, ArmoniaAutomix(null, si).afinidad)
    }

    @Test fun prefiereAtaquesDePercusionSoloAlSolicitarlo() {
        val a = listOf(AcentoAutomix(95_000, 1.5f), AcentoAutomix(95_250, 1.3f, true))
        val b = listOf(AcentoAutomix(5_000, 1.5f), AcentoAutomix(5_250, 1.3f, true))
        assertEquals(RelevoDj(90_000, 95_000), relevoPorAcentos(90_000, 100_000, 0, 0.5f, a, b))
        assertEquals(RelevoDj(90_000, 95_250, true), relevoPorAcentos(90_000, 100_000, 0, 0.5f, a, b, true))
        assertEquals(RelevoDj(90_000, 95_000), relevoPorAcentos(90_000, 100_000, 0, 0.5f, a, b.take(1), true))
    }

    @Test fun cambiaElObjetivoSinSaltarseLaReservaLosAcentosNiLosLimites() {
        val a = EnergiaAutomix(68_000, 100_000).apply { medir(68_000_000, 100_000_000, 0.1) }
        val b = EnergiaAutomix(0, 28_000).apply { medir(0, 28_000_000, 0.1) }
        val dj = MezclaDjAutomix(TransicionDj.CAPAS, "", 0.5f, 1f, 1f, null, 0, 0)
        val base = FundidoAutomix(8_000, 0.5f, "", true, dj = dj)
        fun plan(afinidad: AfinidadAutomix, margen: Long = 30_000, f: FundidoAutomix = base, acento: Boolean = false) =
            entradaAnticipadaDj(f, 100_000, 0, margen, a, b, null, false, acento, afinidad)
        assertEquals(88_000L, plan(AfinidadAutomix.INCIERTA)!!.inicioMs)
        assertEquals(84_000L, plan(AfinidadAutomix.RELATIVA)!!.inicioMs)
        assertEquals(86_000L, plan(AfinidadAutomix.VECINA, 14_000)!!.inicioMs)
        assertNull(plan(AfinidadAutomix.MISMA, 8_000))
        assertNull(plan(AfinidadAutomix.DISTANTE))
        // Entrada progresiva de 10,504 s por acento como en Hilito → Mala Mujer.
        assertNull(plan(AfinidadAutomix.MISMA, f = base.copy(duracionMs = 10_504,
            dj = dj.copy(tipo = TransicionDj.SUBIDA)), acento = true))
        val percusivo = base.copy(dj = dj.copy(relevoPercusivo = true))
        val presencia = RelevoMusicalAutomix(a, b).presencia(percusivo, 92_000, 100_000, 0, 1.0, 1f, 1f, true)
        assertNull(presencia.sesgo)
    }

    @Test fun permiteCompararConLa1316EnElHistorial() {
        val i = InformeAutomix(ParejaAutomix("a", "b"), "A → B", true, "Cruce", djActivo = true)
        val nueva = i.copy(armonia = ArmoniaAutomix(laMenor, doMayor))
        val historial = HistorialAutomix()
        listOf(i, nueva, nueva).forEach(historial::registrar)
        assertEquals(listOf(nueva, i), historial.informes.value)
    }
}
