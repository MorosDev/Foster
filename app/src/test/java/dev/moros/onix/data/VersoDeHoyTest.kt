package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class VersoDeHoyTest {
    private fun letra(vararg t: String) = t.mapIndexed { i, x -> Letras.Linea(10_000L + i * 4_000L, x) }

    private val cancion = letra(
        "Letra: Fulano de Tal", "Caminando por la orilla del río", "me encontré tu retrato mojado", "", "Vuelve pronto que la casa espera,", "con la luz de la cocina encendida",
        "Na na na na na na", "Oh oh oh yeah", "Otra tarde se me va sin verte", "(con la luz)", "Vuelve pronto que la casa espera,", "con la luz de la cocina encendida",
    )

    @Test fun loQueNoSeLeeSoloNoSale() {
        listOf("Na na na na na na", "Oh oh oh yeah", "Letra: Fulano de Tal", "(con la luz)", "Ven ven ven ven ven ya", "Sí", "La la la mi amor la la la la").forEach { assertFalse(it, CuentasDeVerso.seLee(it)) }
        listOf("Caminando por la orilla del río", "Me dijo: ya no vuelvas", "I'm walking down the line").forEach { assertTrue(it, CuentasDeVerso.seLee(it)) }
    }

    @Test fun siempreEsUnPedazoDeLaCancionEnSuMomento() = repeat(40) { n ->
        val v = CuentasDeVerso.escoge(cancion, 200_000, Random(n))
        assertNotNull(v)
        val i = cancion.indexOfFirst { it.ms == v!!.ms }
        assertEquals(cancion[i].texto.trimEnd(','), v!!.lineas.first())
        assertTrue(v.lineas.size in 1..2 && v.lineas.sumOf { it.length } <= 88)
        assertTrue(v.lineas.none { it.endsWith(",") })
    }

    @Test fun elMismoDiaDaElMismo() = assertEquals(CuentasDeVerso.escoge(cancion, 200_000, Random(7)), CuentasDeVerso.escoge(cancion, 200_000, Random(7)))

    @Test fun unaLetraDeOtraGrabacionNoSirve() {
        assertNull("acaba después que la canción", CuentasDeVerso.escoge(cancion, 30_000, Random(1)))
        assertNull("casi no trae letra", CuentasDeVerso.escoge(cancion.take(4), 200_000, Random(1)))
        assertNull("puro relleno", CuentasDeVerso.escoge(letra("La la la la", "Oh oh oh", "Na na na", "Eh eh", "Uh uh uh", "Hey hey hey"), 200_000, Random(1)))
    }

    /** El coro es lo que se reconoce, y desde su principio: entrar a la mitad se lee cortado. */
    @Test fun saleElCoroYNoAMedias() {
        val salen = (0..60).mapNotNull { CuentasDeVerso.escoge(cancion, 200_000, Random(it))?.lineas }.toSet()
        assertEquals(setOf(listOf("Vuelve pronto que la casa espera", "con la luz de la cocina encendida")), salen)
    }
}
