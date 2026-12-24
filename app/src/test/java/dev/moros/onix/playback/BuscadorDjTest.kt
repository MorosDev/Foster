package dev.moros.onix.playback

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BuscadorDjTest {
    private fun lado(bpm: Double?, tonica: Int? = 0, db: Double = -12.0) = LadoDj(bpm?.let { 60_000 / it }, 0.9, tonica, true, db)
    private fun ficha(bpm: Double?, tonica: Int? = 0, db: Double = -12.0) = FichaDj(lado(bpm, tonica, db), lado(bpm, tonica, db))
    private val phonk = setOf("phonk", "Electrónica")
    private val cumbia = setOf("cumbia", "Tropical")
    private fun c(n: String, gusto: Double = 0.7, cerca: Double = 0.7, estilos: Set<String> = phonk, tuya: Boolean = false, artista: String = "de $n") =
        CandidataDj(n, n, artista, estilos, gusto, cerca, tuya)

    /** Un mundo donde oír enseña la ficha de verdad y cada pedido se cuenta. */
    private class Mundo(val verdad: Map<String, FichaDj>, sabidas: Set<String> = emptySet(), val enElCelular: Set<String> = emptySet(), porHora: Int = 6) {
        val conocidas = verdad.filterKeys { it in sabidas }.toMutableMap()
        val oidas = mutableListOf<String>()
        var hora = 0L
        val presupuesto = PresupuestoDj(porHora) { hora }
        fun costo(n: String) = when (n) { in conocidas -> CostoOir.SABIDA; in enElCelular -> CostoOir.GRATIS; else -> CostoOir.PIDE }
        fun escoger(m: BuscadorDj.Momento, l: List<CandidataDj<String>>, costo: (String) -> CostoOir = ::costo) = runBlocking {
            BuscadorDj.escoger(m, l, { conocidas[it] }, costo, presupuesto) { n -> oidas += n; verdad[n]?.let { conocidas[n] = FichaDj(entra = it.entra) } }
        }
    }

    private val suena = BuscadorDj.Momento(CancionDj("quien suena", ficha(130.0), phonk), listOf("quien suena"))

    @Test fun siYaConoceUnaBuenaNoPideNada() {
        val w = Mundo(mapOf("buena" to ficha(131.0), "otra" to ficha(100.0)), sabidas = setOf("buena"))
        assertEquals("buena", w.escoger(suena, listOf(c("otra", 0.9, 0.9), c("buena")))!!.candidata.cancion)
        assertEquals(emptyList<String>(), w.oidas)
    }

    @Test fun oyeDeUnaEnUnaYSeDetieneEnCuantoUnaQueda() {
        val w = Mundo(mapOf("a" to ficha(100.0), "b" to ficha(129.0), "c" to ficha(130.0), "d" to ficha(130.0)))
        val e = w.escoger(suena, listOf(c("a", 0.9, 0.9), c("b", 0.8, 0.8), c("c"), c("d", 0.5, 0.5)))!!
        assertEquals("b", e.candidata.cancion)
        assertTrue(e.buena)
        assertEquals(listOf("a", "b"), w.oidas)
    }

    @Test fun loQueOyoYNoQuedoSirveDespuesSinPedirlo() {
        val w = Mundo(mapOf("a" to ficha(100.0), "b" to ficha(129.0)))
        val l = listOf(c("a", 0.9, 0.9), c("b"))
        w.escoger(suena, l)
        val luego = BuscadorDj.Momento(CancionDj("x", ficha(101.0), phonk), listOf("x"))
        assertEquals("a", w.escoger(luego, l.dropLast(1))!!.candidata.cancion)
        assertEquals(2, w.oidas.size)
    }

    @Test fun unaCumbiaNoEntraDespuesDeUnPhonkAunqueEmpatePerfecto() {
        val w = Mundo(mapOf("cumbia" to ficha(130.0), "phonk" to ficha(100.0)), sabidas = setOf("cumbia", "phonk"))
        assertEquals("phonk", w.escoger(suena, listOf(c("cumbia", 1.0, 1.0, cumbia), c("phonk")))!!.candidata.cancion)
        assertNull(w.escoger(suena, listOf(c("cumbia", 1.0, 1.0, cumbia))))
        // Si no se sabe de qué estilo es, no se tira.
        assertNotNull(w.escoger(suena, listOf(c("cumbia", 1.0, 1.0, emptySet()))))
    }

    @Test fun mezclarBonitoNoLeGanaAQueNoTeGuste() {
        val w = Mundo(mapOf("no va contigo" to ficha(130.0), "si" to ficha(126.0, tonica = 7)), sabidas = setOf("no va contigo", "si"))
        assertEquals("si", w.escoger(suena, listOf(c("no va contigo", 0.1, 0.1), c("si", 0.9, 0.9)))!!.candidata.cancion)
    }

    @Test fun sinPresupuestoNiRedEscogeConLoQueSabe() {
        val verdad = mapOf("a" to ficha(130.0), "b" to ficha(130.0))
        val seco = Mundo(verdad, porHora = 0)
        assertEquals("a", seco.escoger(suena, listOf(c("a", 0.9, 0.9), c("b", 0.4, 0.4)))!!.candidata.cancion)
        val sinRed = Mundo(verdad)
        assertEquals("a", sinRed.escoger(suena, listOf(c("a", 0.9, 0.9), c("b", 0.4, 0.4))) { CostoOir.NO }!!.candidata.cancion)
        assertEquals(0, seco.oidas.size + sinRed.oidas.size)
    }

    @Test fun lasDelCelularNoGastanPresupuesto() {
        val verdad = (0 until 6).associate { "l$it" to ficha(100.0) }
        val w = Mundo(verdad, enElCelular = verdad.keys, porHora = 1)
        w.escoger(suena, verdad.keys.map { c(it, tuya = true) })
        assertEquals(BuscadorDj.POR_CANCION, w.oidas.size)
        assertEquals(1, w.presupuesto.quedan())
    }

    @Test fun elPresupuestoSeRecuperaConLaHora() {
        var t = 0L
        val p = PresupuestoDj(2) { t }
        p.gastar("a"); p.gastar("b")
        assertEquals(0, p.quedan())
        t = 3_600_001L
        assertEquals(2, p.quedan())
    }

    @Test fun siNoSeConoceLaQueSuenaNoGastaEnComparar() {
        val w = Mundo(mapOf("a" to ficha(130.0)))
        val m = BuscadorDj.Momento(CancionDj("y", null, phonk), listOf("y"))
        assertEquals("a", w.escoger(m, listOf(c("a")))!!.candidata.cancion)
        assertEquals(0, w.oidas.size)
    }

    @Test fun rolaAlFinalIgualQueAlPrincipioMientrasNoSeSepa() {
        val m = BuscadorDj.conInicio(CancionDj("a", FichaDj(entra = lado(120.0)), phonk))
        assertEquals(lado(120.0), m.ficha!!.sale)
        assertNull(BuscadorDj.conInicio(CancionDj("a", null)).ficha)
    }

    @Test fun laFilaDeRoloConservaLaPrimeraYSeMezclaMejor() {
        val r = Random(4)
        val verdad = (0 until 40).associate { "r$it" to ficha(r.nextDouble(80.0, 160.0), r.nextInt(12)) }
        val l = verdad.keys.mapIndexed { i, n -> c(n, 1 - i / 40.0, 1 - i / 40.0, tuya = true, artista = "a${i % 9}") }
        val f = BuscadorDj.fila(l, 20, { verdad[it] })
        fun juntas(o: List<String>) = o.zipWithNext().count { (a, b) -> OrdenDj.alCompas(CancionDj("", verdad[a]), CancionDj("", verdad[b])) }
        assertEquals(20, f.toSet().size)
        assertEquals("r0", f.first())
        assertTrue("antes ${juntas(l.take(20).map { it.cancion })}, ahora ${juntas(f)}", juntas(f) >= 17 && juntas(l.take(20).map { it.cancion }) < 10)
    }

    @Test fun laQueSeQuedaNoGastaPorqueDeTodosModosSeIbaAPedir() {
        val p = PresupuestoDj(1) { 0L }
        p.gastar("a")
        assertEquals(0, p.quedan())
        p.aprovechar("a")
        assertEquals(1, p.quedan())
    }

    /**
     * Una tarde de verdad: 18 canciones seguidas (una hora) saliendo de la radio de una. Cuenta cuántas se le piden a YouTube EN BALDE (se
     * oyeron y no sonaron) y qué tan bien quedan los cambios, contra tomarlas en el orden de la radio como "Parecidas".
     */
    private class Tarde(val juntas: Int, val deRadio: Int, val pedidas: Int, val deMas: Int)

    private fun tarde(semilla: Int, sabidas: Double): Tarde {
        val r = java.util.Random(semilla.toLong())
        val azar = Random(semilla)
        val verdad = (0 until 48).associate { "y$it" to ficha((118 + r.nextGaussian() * 22).coerceIn(70.0, 175.0), azar.nextInt(12), -12 + r.nextGaussian() * 2) }
        val radio = verdad.keys.mapIndexed { i, n -> c(n, azar.nextDouble(0.3, 1.0), 1 - 0.6 * i / 48, artista = "a${azar.nextInt(24)}") }
        val w = Mundo(verdad, sabidas = verdad.keys.filter { azar.nextDouble() < sabidas }.toSet())
        val fila = mutableListOf("inicio" to ficha(120.0))
        val artistas = mutableListOf("inicio")
        repeat(18) { n ->
            w.hora = n * 200_000L
            val m = BuscadorDj.Momento(CancionDj(artistas.last(), fila.last().second, phonk), artistas.takeLast(4))
            val e = w.escoger(m, radio.filter { x -> fila.none { it.first == x.cancion } })!!.candidata
            fila += e.cancion to verdad.getValue(e.cancion)
            artistas += e.artista
        }
        fun juntas(l: List<FichaDj>) = l.zipWithNext().count { (a, b) -> OrdenDj.alCompas(CancionDj("", a), CancionDj("", b)) }
        return Tarde(juntas(fila.map { it.second }), juntas(listOf(ficha(120.0)) + verdad.values.take(18)), w.oidas.size, w.oidas.count { o -> fila.none { it.first == o } })
    }

    @Test fun unaHoraPidePocoYMezclaMucho() {
        val nuevas = (1..40).map { tarde(it, 0.0) }
        val conocidas = (1..40).map { tarde(it, 0.5) }
        fun p(l: List<Tarde>, f: (Tarde) -> Int) = l.map(f).average()
        val dice = "sin conocer nada: ${p(nuevas) { it.juntas }} de 18 al compás (radio ${p(nuevas) { it.deRadio }}), oídas ${p(nuevas) { it.pedidas }}, " +
            "que no sonaron ${p(nuevas) { it.deMas }}, máximo ${nuevas.maxOf { it.pedidas }} · conociendo la mitad: ${p(conocidas) { it.juntas }}, oídas " +
            "${p(conocidas) { it.pedidas }}, que no sonaron ${p(conocidas) { it.deMas }}"
        println(dice)
        assertTrue(dice, nuevas.all { it.deMas <= 6 } && p(nuevas) { it.juntas } >= 13 && p(nuevas) { it.deRadio } < 9)
        assertTrue(dice, p(conocidas) { it.pedidas } < p(nuevas) { it.pedidas } / 2)
    }
}
