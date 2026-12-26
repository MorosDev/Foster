package dev.moros.onix.ui

import dev.moros.onix.data.Letras
import dev.moros.onix.data.OrillasSuaves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersosEscogidosTest {
    private fun l(ms: Long, t: String) = Letras.Linea(ms, t)
    private val lineas = listOf(
        l(200, "Dejé la luz prendida en el pasillo"), l(4_000, "por si volvías tarde y sin hablar"), l(8_000, ""), l(20_000, "Quédate"), l(22_000, "aunque sea lo que dura esta canción"),
        l(27_000, "que el silencio hace más ruido que los dos"), l(32_000, "y si mañana ya no somos nada"), l(95_000, "que hoy se nos caiga la ciudad"),
    )
    private val letra = letraParaVersos(Letras.Letra.Sincronizada(lineas), 100_000)!!

    @Test fun `la musica no se escoge`() {
        assertEquals(7, letra.versos.size)
        assertTrue(letra.versos.none { it.esMusica })
        assertNull(letraParaVersos(Letras.Letra.NoHay, 100_000))
        assertNull(letraParaVersos(Letras.Letra.Sincronizada(listOf(l(0, "♪"))), 100_000))
    }

    @Test fun `tocar junto alarga, tocar la orilla quita y tocar lejos empieza de nuevo`() {
        assertEquals(2..3, letra.alTocar(2..2, 3).cuales)
        assertEquals(1..2, letra.alTocar(2..2, 1).cuales)
        assertEquals(3..4, letra.alTocar(2..4, 2).cuales)
        assertEquals(2..3, letra.alTocar(2..4, 4).cuales)
        assertEquals(0..0, letra.alTocar(2..4, 0).cuales)
        assertEquals("siempre queda uno", 2..2, letra.alTocar(2..2, 2).cuales)
    }

    @Test fun `si no se puede alargar se queda igual y se dice por que`() {
        val muchos = letra.alTocar(1..4, 5)
        assertEquals(1..4, muchos.cuales)
        assertNotNull("ya son cuatro", muchos.porQueNo)
        val lejos = letra.alTocar(5..5, 6)
        assertEquals(5..5, lejos.cuales)
        assertNotNull("hay más de un minuto entre los dos", lejos.porQueNo)
    }

    @Test fun `la toma no se sale de la cancion`() {
        assertEquals("antes no hay nada", 0L, letra.toma(0..0).desde)
        val alFinal = letraParaVersos(Letras.Letra.Sincronizada(lineas.dropLast(1) + l(93_000, "que hoy se nos caiga")), 97_000)!!
        assertEquals("acaba con la canción", 97_000L, alFinal.toma(6..6).hasta)
        val media = letra.toma(2..3)
        assertEquals(20_000 - ANTES_DE_LA_TOMA, media.desde)
        assertEquals(letra.versos[3].fin + DESPUES_DE_LA_TOMA, media.hasta)
        // Con la letra adelantada a mano, el audio tampoco empieza antes de la canción.
        val movida = letraParaVersos(Letras.Letra.Sincronizada(lineas), 100_000, -1_500)!!
        assertTrue(movida.toma(0..0).desde + movida.desfase >= 0)
        val atrasada = letraParaVersos(Letras.Letra.Sincronizada(lineas.dropLast(1) + l(93_000, "que hoy se nos caiga")), 98_000, 1_000)!!
        assertEquals("el audio va después que la letra", 97_000L, atrasada.toma(6..6).hasta)
    }

    @Test fun `sin tiempos se encuentra el renglon presionado`() {
        val simple = letraParaVersos(Letras.Letra.Simple("uno dos\n\n  \ntres\ncuatro"), 0)!!
        assertEquals(listOf("uno dos", "tres", "cuatro"), simple.versos.map { it.texto })
        assertEquals("el renglón 3 es el segundo verso", 1, simple.masCerca(3))
        assertEquals(0, simple.masCerca(0))
        assertTrue("todo se ve cantado en la imagen", simple.toma(0..2).hasta >= 500)
        assertEquals(3, letra.masCerca(23_000))
        assertEquals("antes del primero, el primero", 0, letra.masCerca(-5_000))
    }

    @Test fun `con la traduccion puesta se encuentra el verso de la cancion`() {
        val original = Letras.Letra.Simple("uno\n\ndos\ndos\ntres")
        val vista = dev.moros.onix.data.TraduccionLetra.intercalar(original, mapOf(0 to "one", 2 to "two", 3 to "two again", 4 to "three")) as Letras.Letra.Simple
        assertEquals(listOf(0, 0, 1, 2, 2, 3, 3, 4, 4), renglonesDelOriginal(vista.texto.lines(), original.texto.lines()))
        assertEquals(listOf(0, 1, 2), renglonesDelOriginal(listOf("a", "b", "c"), null))
    }

    private val m = MedidaDeParrafo(grande = 50f, chico = 20f, renglon = 1.1f, junta = 0.4f)
    private val mide = { t: String, s: Float -> t.length * s * 0.5f }

    @Test fun `el parrafo siempre cabe`() {
        for (cuales in listOf(0..0, 2..4, 1..4)) for (ancho in listOf(120f, 312f)) {
            val p = parrafo(letra.versos.slice(cuales), ancho, 250f, m, mide)
            assertTrue("$cuales en $ancho mide ${p.alto}", p.alto <= 250f)
            assertTrue(p.renglones.all { it.ancho <= ancho + 1 })
            assertEquals("no se pierde ni una palabra", letra.versos.slice(cuales).flatMap { v -> v.palabras.map { it.texto } }, p.renglones.flatMap { r -> r.palabras.map { it.palabra.texto } })
        }
        val largo = letraParaVersos(Letras.Letra.Simple(List(4) { "Otorrinolaringólogo desafortunadamente internacionalización electroencefalografista número $it de los que ya no caben" }.joinToString("\n")), 0)!!
        assertTrue(parrafo(largo.versos, 300f, 200f, m, mide).alto <= 200f)
    }

    @Test fun `no queda una palabra sola en el segundo renglon`() {
        val p = parrafo(letra.versos.slice(3..3), 312f, 80f, m, mide)
        assertTrue("se partió", p.renglones.size > 1)
        assertTrue(p.renglones.minOf { it.ancho } > p.renglones.maxOf { it.ancho } * 0.45f)
    }

    @Test fun `la letra corrida trae lo tuyo completo y no empieza renglon con la diagonal`() {
        val filas = letraCorrida(letra.versos, 2..3, 300f, 9, 5f) { t, mia -> t.length * if (mia) 9f else 8f }
        assertTrue(filas.size <= 9)
        assertEquals(letra.versos.slice(2..3).flatMap { v -> v.palabras.map { it.texto } }, filas.flatten().filter { it.mia && it.palabra != null }.map { it.texto })
        assertTrue(filas.none { f -> f.first().palabra == null })
        assertTrue("también se ven los de alrededor", filas.flatten().any { !it.mia && it.palabra != null })
    }

    @Test fun `el pedazo entra y sale suave`() {
        assertEquals(0f, OrillasSuaves.fuerza(0, 5_000_000), 0f)
        assertEquals(1f, OrillasSuaves.fuerza(2_000_000, 5_000_000), 0f)
        assertEquals(0f, OrillasSuaves.fuerza(5_000_000, 5_000_000), 0f)
        assertEquals(0f, OrillasSuaves.fuerza(5_100_000, 5_000_000), 0f)
    }

    @Test fun `las claves guardadas no cambian`() {
        assertEquals(listOf("surco", "funda", "etiqueta", "sencilla", "portada", "librito"), EstiloVersos.entries.map { it.clave })
        assertEquals(EstiloVersos.SURCO, EstiloVersos.de("algo que ya no existe"))
    }
}
