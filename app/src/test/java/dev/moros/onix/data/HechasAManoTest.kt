package dev.moros.onix.data

import dev.moros.onix.ui.cajaDe
import dev.moros.onix.ui.programaDePiezas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Las portadas hechas a mano son un archivo de datos: un error ahí no falla al compilar, la portada nada más se queda quieta. */
class HechasAManoTest {
    private val paquete = HechasAMano.leer(File("src/main/assets/portadas/hechas.json").readText())
    private val n = ZonasDePortada.N
    private fun en(m: FloatArray, x: Float, y: Float) = m[(y * n).toInt() * n + (x * n).toInt()]
    private fun una(z: Zona, foto: IntArray = IntArray(n * n)) = ZonasDePortada.una(z, foto, emptyMap())

    @Test fun `todas se entienden y dicen que se mueve`() {
        assertTrue(paquete.version >= 1 && paquete.portadas.isNotEmpty())
        for (r in paquete.portadas) {
            assertTrue(r.clave, r.seEntiende)
            assertTrue(r.clave, r.titulo.isNotBlank() && r.artista.isNotBlank() && r.que.endsWith("."))
            // Una zona que nadie usa es trabajo del celular para nada.
            val usadas = r.piezas.map { it.zona }.toSet() + r.zonas.values.flatMap { it.sin }
            assertEquals(r.clave, emptySet<String>(), r.zonas.keys - usadas)
            // Una zona solo puede quitarse otra que ya esté hecha.
            r.zonas.values.forEachIndexed { i, z -> assertTrue(r.clave, z.sin.all { it in r.nombresDeZonas.take(i) }) }
        }
        assertEquals(paquete.portadas.size, paquete.portadas.map { it.clave }.toSet().size)
    }

    @Test fun `ninguna se confunde con otra`() {
        val firmas = paquete.portadas.map { FirmaDePortada.leer(it.firma)!! }
        for (i in firmas.indices) for (j in 0 until i) assertTrue("${paquete.portadas[i].clave} y ${paquete.portadas[j].clave}", FirmaDePortada.distancia(firmas[i], firmas[j]) > FirmaDePortada.PARECIDAS * 2)
    }

    @Test fun `la firma aguanta otra copia de la misma portada`() {
        val una = IntArray(64 * 64) { i -> (0xFF shl 24) or ((i % 64 * 4) shl 16) or ((i / 64 * 4) shl 8) or 90 }
        // Como si viniera de internet más apretada: cada punto un poco distinto.
        val otra = IntArray(una.size) { i -> una[i] + if (i % 2 == 0) 0x030201 else -0x020102 }
        val a = FirmaDePortada.promedio(una, 64)
        assertTrue(FirmaDePortada.distancia(a, FirmaDePortada.promedio(otra, 64)) < 2f)
        assertTrue(a.contentEquals(FirmaDePortada.leer(FirmaDePortada.de(a))))
        assertNull(FirmaDePortada.leer("no es una firma"))
    }

    @Test fun `el programa queda completo y solo trae numeros de la receta`() {
        for (r in paquete.portadas) {
            val codigo = programaDePiezas(r)
            for ((abre, cierra) in listOf('(' to ')', '{' to '}')) assertEquals(r.clave, codigo.count { it == abre }, codigo.count { it == cierra })
            assertEquals(r.clave, 1, Regex("""vec4 ver\(vec2 u\)""").findAll(codigo).count())
            assertEquals(r.clave, r.sueltas.isNotEmpty(), "uniform shader F;" in codigo)
            assertFalse(r.clave, r.titulo in codigo || "NaN" in codigo || Regex("""\d,\d{3}\b""").containsMatchIn(codigo.lines().filter { "(s, " in it }.joinToString()))
        }
    }

    @Test fun `lo que no se conoce o no tiene sentido no entra`() {
        val buena = paquete.portadas.first()
        fun con(p: Pieza) = buena.copy(piezas = listOf(p)).seEntiende
        assertTrue(con(Pieza("luz", cuanto = 0.5f)))
        assertFalse("una pieza de una versión que todavía no existe", con(Pieza("holograma")))
        assertFalse("una zona que no hay", con(Pieza("luz", zona = "nada")))
        assertFalse(con(Pieza("luz", x = Float.NaN)))
        assertFalse(con(Pieza("luz", color = listOf(1f, 2f))))
        assertFalse(con(Pieza("luz", modo = "); alguien escribió código")))
        assertFalse("necesita una app más nueva", buena.copy(motor = RecetaDePortada.MOTOR + 1).seEntiende)
        assertFalse(buena.copy(firma = "00").seEntiende)
        assertFalse(buena.copy(zonas = mapOf("a" to Zona(cierra = 5000))).seEntiende)
    }

    @Test fun `una figura es un poligono o un ovalo`() {
        val cuadro = una(Zona(figuras = listOf(listOf(.2f, .2f, .6f, .2f, .6f, .6f, .2f, .6f))))
        assertEquals(1f, en(cuadro, .4f, .4f), .01f)
        assertEquals(0f, en(cuadro, .7f, .4f), .01f)
        val ovalo = una(Zona(figuras = listOf(listOf(.5f, .5f, .3f, .1f, 0f)), menos = listOf(listOf(.5f, .5f, .05f, .05f, 0f))))
        assertEquals(1f, en(ovalo, .7f, .5f), .01f)
        assertEquals("a lo alto es más chico", 0f, en(ovalo, .5f, .7f), .01f)
        assertEquals("lo que se le quita", 0f, en(ovalo, .5f, .5f), .01f)
        val parado = una(Zona(figuras = listOf(listOf(.5f, .5f, .3f, .1f, (Math.PI / 2).toFloat()))))
        assertEquals("ladeado", 1f, en(parado, .5f, .7f), .01f)
    }

    @Test fun `el color escoge, y se quitan la basurita y los hoyos`() {
        val rojo = 0xFFE01808.toInt()
        val foto = IntArray(n * n) { i ->
            val x = i % n
            val y = i / n
            when {
                x in 180..200 && y in 180..200 -> 0xFFFFFFFF.toInt()
                x in 100..300 && y in 100..300 -> rojo
                x in 340..342 && y in 50..52 -> rojo
                else -> 0xFF2040A0.toInt()
            }
        }
        val z = Zona(colores = listOf(listOf(224f, 24f, 8f, 40f)))
        val tal = una(z, foto)
        assertEquals(0f, en(tal, .475f, .475f), .01f)
        assertTrue(en(tal, .853f, .127f) > .3f)
        val limpia = una(z.copy(abre = 10, grandes = 1, tapaHoyos = true), foto)
        assertEquals("el hoyo de en medio", 1f, en(limpia, .475f, .475f), .01f)
        assertEquals("la basurita", 0f, en(limpia, .853f, .127f), .01f)
        assertTrue(una(z.copy(crece = 30), foto).sum() > una(z, foto).sum() && una(z.copy(crece = -30), foto).sum() < una(z, foto).sum())
    }

    @Test fun `donde habia algo que se despego queda el fondo`() {
        val lado = 200
        val azul = 0xFF2040A0.toInt()
        val foto = IntArray(lado * lado) { i -> if (i % lado in 80..120 && i / lado in 80..120) 0xFFFFFFFF.toInt() else azul }
        val zona = Zona(figuras = listOf(listOf(.4f, .4f, .61f, .4f, .61f, .61f, .4f, .61f)))
        fun enMedio(z: Zona) = ZonasDePortada.sinLoSuelto(foto, lado, listOf(z to una(z)))[100 * lado + 100]
        fun lejos(a: Int, b: Int) = (0..2).maxOf { kotlin.math.abs(((a shr (8 * it)) and 0xFF) - ((b shr (8 * it)) and 0xFF)) }
        assertTrue("con lo de alrededor", lejos(enMedio(zona), azul) < 12)
        assertTrue("copiado de otro lado", lejos(enMedio(zona.copy(parche = listOf(.3f, 0f))), azul) < 4)
        // La cosa blanca está a un lado de en medio: con media vuelta alrededor de (.7, .5) se copia de allá, que es azul.
        assertTrue("copiado dándole la vuelta", lejos(enMedio(zona.copy(parche = listOf(.7f, .5f, Math.PI.toFloat()))), azul) < 4)
        assertTrue("punteado con sus dos tintas", enMedio(zona.copy(tintas = listOf(255f, 0f, 0f, 0f, 255f, 0f))) in listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt()))
        assertEquals("lo demás ni se toca", azul, ZonasDePortada.sinLoSuelto(foto, lado, listOf(zona to una(zona)))[5])
    }

    @Test fun `el hueco se llena con el grano de junto, no liso`() {
        val lado = 200
        val azar = kotlin.random.Random(7)
        val foto = IntArray(lado * lado) { i ->
            if (i % lado in 80..120 && i / lado in 80..120) 0xFFFFFFFF.toInt() else (90 + azar.nextInt(40)).let { (0xFF shl 24) or (it shl 16) or (it shl 8) or it }
        }
        val zona = Zona(figuras = listOf(listOf(.4f, .4f, .61f, .4f, .61f, .61f, .4f, .61f)))
        val sin = ZonasDePortada.sinLoSuelto(foto, lado, listOf(zona to una(zona)))
        fun revuelto(px: IntArray, x0: Int, y0: Int): Float {
            val v = (0 until 400).map { (px[(y0 + it / 20) * lado + x0 + it % 20] and 0xFF).toFloat() }
            return kotlin.math.sqrt(v.map { (it - v.average().toFloat()).let { d -> d * d } }.average().toFloat())
        }
        assertTrue("${revuelto(sin, 90, 90)} contra ${revuelto(foto, 20, 20)}", revuelto(sin, 90, 90) > revuelto(foto, 20, 20) * .6f)
        assertTrue("sin nada de lo blanco", (0 until 400).all { (sin[(90 + it / 20) * lado + 90 + it % 20] and 0xFF) < 160 })
    }

    @Test fun `los cuatro estilos piden lo que necesitan y nada mas`() {
        val zona = Zona(figuras = listOf(listOf(.4f, .4f, .6f, .4f, .6f, .6f, .4f, .6f)))
        fun con(vararg p: Pieza, trazos: List<List<Float>> = emptyList(), cuadros: Int = 0) =
            RecetaDePortada(clave = "prueba", titulo = "", artista = "", firma = "00".repeat(192), zonas = mapOf("cosa" to zona), piezas = p.toList(), trazos = trazos, cuadros = cuadros)
        val raya = listOf(listOf(.1f, .1f, .9f, .9f))
        val escribe = Pieza("escribe", zona = "cosa", cuanto = 8f)
        assertFalse("no hay por dónde escribir", con(escribe).seEntiende)
        assertTrue(con(escribe, trazos = raya).seEntiende)
        assertFalse("fuera de la portada", con(escribe, trazos = listOf(listOf(.1f, .1f, 1.9f, .9f))).seEntiende)
        assertTrue("uniform shader W;" in programaDePiezas(con(escribe, trazos = raya)))
        val doblez = List(9) { .1f }
        assertTrue(con(Pieza("papel", zona = "cosa", lugares = doblez + doblez)).seEntiende)
        assertFalse("un doblez a medias", con(Pieza("papel", zona = "cosa", lugares = doblez.drop(1))).seEntiende)
        assertFalse(con(Pieza("luz"), cuadros = 200).seEntiende)
        // Lo que se queda en su lugar no deja hueco y se pinta sin lo que llevaba encima.
        val piso = con(Pieza("camara", ritmo = 14f), Pieza("capa", zona = "cosa", queda = true))
        assertEquals(emptySet<String>(), piso.sueltas)
        assertTrue("atr(q)" in programaDePiezas(piso))
        assertEquals(setOf("cosa"), con(Pieza("camara", ritmo = 14f), Pieza("capa", zona = "cosa")).sueltas)
        val solaUna = programaDePiezas(con(Pieza("luz")))
        for (de in listOf("camara(", "dobla(", "escribe(", "manecilla(")) assertFalse("una sin estilo no carga lo de los estilos: $de", de in solaUna)
    }

    @Test fun `la caja de un papel lo cubre completo`() {
        val caja = cajaDe(Zona(figuras = listOf(listOf(.2f, .3f, .6f, .3f, .4f, .8f), listOf(.8f, .5f, .1f, .05f, 0f)), suave = 0))
        assertEquals(listOf(.2f, .3f, .9f, .8f), caja.map { Math.round(it * 100) / 100f })
        assertEquals("una zona de puro color puede estar en cualquier lado", listOf(0f, 0f, 1f, 1f), cajaDe(Zona(colores = listOf(listOf(1f, 2f, 3f, 4f)))).toList())
    }

    @Test fun `las piezas que se llevan su zona la leen de donde vienen`() {
        val zona = Zona(figuras = listOf(listOf(.4f, .4f, .6f, .4f, .6f, .6f, .4f, .6f)))
        fun programa(p: Pieza) = programaDePiezas(RecetaDePortada(clave = "prueba", titulo = "", artista = "", firma = "", zonas = mapOf("cosa" to zona), piezas = listOf(p)))
        val una = programa(Pieza(tipo = "suelta", zona = "cosa", x = .5f, y = .5f, alto = .1f, dy = .02f))
        assertTrue("sola en su círculo", "if (length(v - " in una && "zona(q, " in una)
        val fuelle = programa(Pieza(tipo = "fuelle", zona = "cosa", y = .6f, alto = .1f, dy = .03f))
        assertTrue("fuelle(v, " in fuelle && "zona(q, " in fuelle)
        assertTrue("c = gira(c, s, " in programa(Pieza(tipo = "gira", x = .5f, y = .5f, radio = .1f)))
    }
}
