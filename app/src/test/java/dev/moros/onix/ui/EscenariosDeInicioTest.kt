package dev.moros.onix.ui

import dev.moros.onix.data.CajaDeFigura
import dev.moros.onix.data.FiguraLimpia
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EscenariosDeInicioTest {
    // ── Rendijas ──

    /** Sean cuantas sean y vaya donde vaya, las tiras llenan lo ancho sin encimarse ni dejar huecos de más. */
    @Test fun lasTirasSiempreLlenanLoAncho() = (1..11).forEach { n ->
        val p = Persiana(n, 328f, 4f)
        for (k in 0..(n - 1) * 10) {
            val en = k / 10f
            p.en(en)
            assertEquals("$n en $en", 328f, p.x[n - 1] + p.w[n - 1], 0.05f)
            (1 until n).forEach { assertEquals("$n en $en: hueco antes de la $it", 4f, p.x[it] - p.x[it - 1] - p.w[it - 1], 0.05f) }
            assertTrue("$n en $en: ninguna desaparece", p.w.all { it > 4f })
        }
        assertEquals("la de enfrente es la más ancha", n - 1, p.en(n - 1f).w.indices.maxBy { p.w[it] })
    }

    /** Se abren y se cierran sin brincos. */
    @Test fun lasTirasNoBrincan() {
        val p = Persiana(10, 328f, 4f)
        var antes = p.en(0f).w.copyOf()
        for (k in 1..900) {
            val ahora = p.en(k / 100f).w
            ahora.indices.forEach { assertTrue("la $it brinca en ${k / 100f}", abs(ahora[it] - antes[it]) < 4f) }
            antes = ahora.copyOf()
        }
    }

    @Test fun seTocaLaQueSeVe() {
        val p = Persiana(10, 328f, 4f).en(3f)
        (0 until 10).forEach { assertEquals(it, p.cual(p.x[it] + p.w[it] / 2f)) }
        assertEquals(0, p.cual(-20f))
        assertEquals(9, p.cual(900f))
    }

    /** Cerrada enseña la cara si hay; si no, donde pasa algo; y a parejas, lo de en medio. */
    @Test fun unaTiraEnsenaLoMejorDeSuPortada() {
        val n = 48
        val lisa = IntArray(n * n) { 0xFF909090.toInt() }
        assertEquals(0.5f, asomoDe(lisa, n, null).centro, 0.03f)
        assertEquals(0f, asomoDe(lisa, n, null).oscura, 0f)
        val conAlgo = IntArray(n * n) { i -> if (i % n in 32..38 && i / n % 2 == 0) 0xFFFF3040.toInt() else 0xFF202020.toInt() }
        assertEquals(35f / n, asomoDe(conAlgo, n, null).centro, 0.05f)
        assertEquals("la cara manda", 0.25f, asomoDe(conAlgo, n, 0.25f).centro, 0.03f)
        assertEquals("una negra pide toda la luz", 1f, asomoDe(IntArray(n * n) { 0xFF000000.toInt() }, n, null).oscura, 0f)
    }

    // ── Títulos ──

    @Test fun unTituloEnormeVaSinLoQueLeSobra() {
        assertEquals("Levitating", tituloDeCartel("Levitating (feat. DaBaby)"))
        assertEquals("Levitating", tituloDeCartel("Levitating ft. DaBaby"))
        assertEquals("Bohemian Rhapsody", tituloDeCartel("Bohemian Rhapsody - Remastered 2011"))
        assertEquals("La Puerta Negra", tituloDeCartel("La Puerta Negra [En Vivo]"))
        assertEquals("lo que solo trae paréntesis se queda igual", "(Untitled)", tituloDeCartel("(Untitled)"))
        assertEquals("un guion no siempre es una edición", "Blinding - Lights", tituloDeCartel("Blinding - Lights"))
        assertTrue(tituloDeCartel("palabra ".repeat(30)).let { it.length <= 57 && it.endsWith("…") })
    }

    private val mide = { t: String -> t.length * 0.55f }

    @Test fun unCartelLlenaLaPantallaYNuncaSeSale() =
        listOf("A", "Levitating", "Limón y Sal", "Abrázame Muy Fuerte", "Supercalifragilisticoespialidoso", "Un título muy largo que ni así cabe completo en la pantalla").forEach { t ->
            val c = cartelDe(t, 330f, 92f, mide)
            assertEquals("no se pierde ninguna palabra", t, c.renglones.joinToString(" "))
            assertTrue("$t mide ${c.ancho}", c.ancho <= 330.5f && c.renglones.all { mide(it) * c.tamano <= 330.5f })
            assertTrue("$t lleno", c.tamano == 92f || c.ancho > 329f)
            assertTrue(c.renglones.size <= 3)
        }

    @Test fun unTituloTomaElPrimerPasoDondeCabe() {
        val pasos = listOf(PasoDeTitulo(1, 25, 19), PasoDeTitulo(2, 19, 17))
        assertEquals(25f, tituloEn("COQUETA", 256f, pasos, mide = mide)!!.tamano, 0f)
        val dos = tituloEn("Un título que en un renglón no cabe", 256f, pasos, mide = mide)!!
        assertEquals(2, dos.renglones.size)
        assertTrue(dos.renglones.all { mide(it) * dos.tamano <= 256f })
        assertNull("ni en dos", tituloEn("palabra ".repeat(20), 256f, pasos, mide = mide))
        // Con la letra del celular en grande cabe menos: baja de tamaño antes de cortarse.
        val grande = tituloEn("Abrázame Muy Fuerte", 256f, pasos, letra = { it * 1.3f }, mide = mide)!!
        assertTrue(grande.ancho <= 256f)
        assertTrue(grande.tamano < tituloEn("Abrázame Muy Fuerte", 256f, pasos, mide = mide)!!.tamano)
    }

    // ── Figuras ──

    @Test fun alFrenteLoQueCortoLaFotoQuedaEnLaOrilla() {
        val suelta = CajaDeFigura(0.2f, 0.15f, 0.8f, 1f)
        alFrente(suelta, 60f, 360f, 340f).let { assertEquals("en medio", 180f, it.x + 0.5f * it.lado, 0.5f) }
        val izquierda = CajaDeFigura(0f, 0.15f, 0.7f, 1f)
        assertEquals(0f, alFrente(izquierda, 60f, 360f, 340f).x, 0.01f)
        val derecha = CajaDeFigura(0.3f, 0.15f, 1f, 1f)
        alFrente(derecha, 60f, 360f, 340f).let { assertEquals(360f, it.x + it.lado, 0.01f) }
        val completa = CajaDeFigura(0f, 0.15f, 1f, 1f)
        alFrente(completa, 60f, 480f, 340f).let { assertTrue("tapa de lado a lado", it.x <= 0f && it.x + it.lado >= 480f) }
        alFrente(completa, 60f, 640f, 340f, suelta = true).let { assertTrue("en una tablet no se agranda", it.lado < 480f) }
        listOf(suelta, izquierda, derecha, completa).forEach { c -> alFrente(c, 60f, 360f, 340f).let { assertTrue("llega hasta donde se deshace", it.y + c.abajo * it.lado >= 339f) } }
    }

    /** Quien se asoma nunca queda encima de lo escrito. */
    @Test fun alAsomarseNoTapaElTitulo() {
        val recta = FloatArray(32) { 0f }
        val escritos = listOf(AlLado(41f, 96f, 148f), AlLado(96f, 115f, 110f))
        listOf(CajaDeFigura(0.1f, 0.1f, 0.9f, 1f), CajaDeFigura(0.3f, 0.05f, 1f, 1f), CajaDeFigura(0.35f, 0.1f, 0.65f, 0.9f)).forEach { c ->
            val a = alAsomarse(c, (c.izquierda + c.derecha) / 2f, recta, escritos, 312f, 192f)
            val arriba = 192f - a.alto
            escritos.forEach { if (arriba < it.a) assertTrue("$c tapa: empieza en ${a.x}", a.x >= it.hasta) }
            assertTrue("$c se sale: ${a.x}", a.x < 290f)
        }
        val cortada = CajaDeFigura(0.3f, 0.05f, 1f, 1f)
        val a = alAsomarse(cortada, 0.6f, recta, emptyList(), 312f, 192f)
        assertTrue("la cortada por la derecha no se despega de la orilla", a.x + a.alto * cortada.forma >= 311.9f)
    }

    @Test fun enElGrupoSeTocaAlDeAdelante() {
        assertEquals(0, cualDelGrupo(0f)); assertEquals(0, cualDelGrupo(-50f))
        assertEquals(1, cualDelGrupo(116f)); assertEquals(-1, cualDelGrupo(-160f))
        assertEquals(2, cualDelGrupo(200f))
        assertEquals(0f, lugarEnGrupo(0f), 0f)
        assertTrue((1..30).all { lugarEnGrupo(it / 10f) > lugarEnGrupo((it - 1) / 10f) && tamanoEnGrupo(it / 10f) < tamanoEnGrupo((it - 1) / 10f) })
    }

    // ── Qué recortes sirven ──

    private val n = FiguraLimpia.LADO
    private fun silueta(dentro: (x: Float, y: Float) -> Boolean) = FloatArray(n * n) { if (dentro((it % n + 0.5f) / n, (it / n + 0.5f) / n)) 1f else 0f }
    private fun ovalo(x: Float, y: Float, cx: Float, cy: Float, rx: Float, ry: Float) = ((x - cx) / rx).let { it * it } + ((y - cy) / ry).let { it * it } < 1f
    private fun persona(x: Float, y: Float, cx: Float = 0.5f, k: Float = 1f) = ovalo(x, y, cx, 0.32f, 0.12f * k, 0.17f * k) || ovalo(x, y, cx, 1.02f, 0.34f * k, 0.55f * k)

    @Test fun unaPersonaBienRecortadaSirve() {
        val a = silueta { x, y -> persona(x, y) }
        assertTrue(FiguraLimpia.sirve(a))
        val c = FiguraLimpia.caja(a)
        assertNotNull(c)
        assertTrue(c!!.parada && !c.cortaIzquierda && !c.cortaDerecha)
        val o = FiguraLimpia.orilla(a, c)
        assertTrue("la cabeza empieza más adentro que los hombros", o.first() > o.last())
    }

    @Test fun loQueSeVeriaMalVaConSuPortadaCompleta() {
        assertFalse("nadie", FiguraLimpia.sirve(silueta { _, _ -> false }))
        assertFalse("un marco", FiguraLimpia.sirve(silueta { x, y -> x in 0.2f..0.8f && y in 0.2f..0.8f }))
        assertFalse("la portada entera", FiguraLimpia.sirve(silueta { _, _ -> true }))
        assertFalse("un collage", FiguraLimpia.sirve(silueta { x, y -> listOf(0.2f, 0.5f, 0.8f).any { ovalo(x, y, it, 0.4f, 0.1f, 0.15f) } }))
        assertFalse("sin cabeza", FiguraLimpia.sirve(silueta { x, y -> ovalo(x, y, 0.5f, 0.2f, 0.3f, 0.7f) }))
        assertFalse("un detalle de abajo", FiguraLimpia.sirve(silueta { x, y -> ovalo(x, y, 0.5f, 0.85f, 0.2f, 0.12f) }))
        assertFalse("una orilla borrosa", FiguraLimpia.sirve(FloatArray(n * n) { i ->
            val x = (i % n + 0.5f) / n; val y = (i / n + 0.5f) / n
            if (persona(x, y)) 1f else if (persona(x, y, k = 1.35f)) 0.4f else 0f
        }))
    }
}
