package dev.moros.onix.grimorio

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.moros.onix.data.Capsula
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class RuedaDelGrimorioTest {
    private fun dia(d: String) = LocalDate.parse(d).toEpochDay().toFloat()

    @Test fun `el dia elegido queda derecho arriba`() {
        assertEquals(0f, giroDelMes(YearMonth.of(2026, 12), dia("2026-12-01")), 0.01f)
        // El 23 está a 22 lugares del 1: el aro gira esos lugares hacia atrás.
        assertEquals(-22 * 360f / 31, giroDelMes(YearMonth.of(2026, 12), dia("2026-12-23")), 0.01f)
        assertEquals(-27 * 360f / 28, giroDelMes(YearMonth.of(2027, 2), dia("2027-02-28")), 0.01f)
    }

    @Test fun `la rueda va de la primera pagina al fin del mes`() {
        val r = diasDeLaRueda(LocalDate.parse("2026-11-27"), LocalDate.parse("2026-12-23"))
        assertEquals("2026-11-27", LocalDate.ofEpochDay(r.first.toLong()).toString())
        assertEquals("2026-12-31", LocalDate.ofEpochDay(r.last.toLong()).toString())
        // Con el reloj del celular atrasado no debe quedar un rango al revés.
        val raro = diasDeLaRueda(LocalDate.parse("2026-11-27"), LocalDate.parse("2026-10-01"))
        assertTrue(raro.first <= raro.last)
    }

    @Test fun `la vuelta mide lo que el mes de arriba`() {
        assertEquals(31, diasDeLaVuelta(dia("2026-12-23")))
        assertEquals(30, diasDeLaVuelta(dia("2026-12-01") - 0.6f))
        assertEquals(28, diasDeLaVuelta(dia("2027-02-10")))
    }

    @Test fun `tocar el aro cae en el dia que se ve ahi`() {
        val hoy = dia("2026-12-15")
        val paso = 360f / 31
        assertEquals(hoy.toInt(), lugarEn(3f, hoy, 31))
        assertEquals(hoy.toInt() + 2, lugarEn(2 * paso, hoy, 31))
        assertEquals(hoy.toInt() - 3, lugarEn(-3 * paso + 1, hoy, 31))
        // A mano izquierda de hasta arriba están los días de antes, aunque el ángulo se mida como 350°.
        assertEquals(hoy.toInt() - 1, lugarEn(360 - paso, hoy, 31))
    }

    @Test fun `de un angulo a otro por lo corto`() {
        assertEquals(2f, porLoCorto(1f - 359f), 0.001f)
        assertEquals(-2f, porLoCorto(359f - 1f), 0.001f)
        assertEquals(90f, porLoCorto(90f + 720f), 0.001f)
    }

    private fun pagina(fecha: String, oidas: Int) = List(10) { EntradaGrimorio(local = it + 1L, tipo = "gusto", titulo = "t$it", artista = "a") }
        .let { e -> PaginaGrimorio(fecha, e, escuchadas = e.take(oidas).map { it.clave }.toSet()) }

    @Test fun `la racha cuenta dias seguidos con casi toda la pagina`() {
        val p = listOf(pagina("2026-12-01", 10), pagina("2026-12-02", 8), pagina("2026-12-03", 9), pagina("2026-12-04", 7), pagina("2026-12-05", 10), pagina("2026-12-06", 10))
        assertEquals(RachaDePaginas(actual = 2, mejor = 3), rachaDePaginas(p))
        // Un día sin página la corta aunque las dos orillas estén completas.
        assertEquals(RachaDePaginas(1, 1), rachaDePaginas(listOf(pagina("2026-12-01", 10), pagina("2026-12-03", 10))))
        assertEquals(RachaDePaginas(0, 0), rachaDePaginas(emptyList()))
    }

    @Test fun `la marca de cada dia`() {
        assertEquals(Marca.COMPLETA, marcaDe(pagina("2026-12-01", 10)))
        // Con 8 de 10 cuenta para la racha, pero no está completa.
        assertEquals(Marca.A_MEDIAS, marcaDe(pagina("2026-12-01", 8)))
        assertEquals(Marca.SIN_ESCUCHAR, marcaDe(pagina("2026-12-01", 0)))
        assertEquals(Marca.SIN_PAGINA, marcaDe(null))
    }

    private fun ms(fecha: String) = java.time.LocalDateTime.parse(fecha).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun `los dias que faltan van con la fecha que se ve`() {
        val c = Capsula(cancionId = 1, titulo = "t", artista = "a", nota = "", creada = ms("2026-12-23T22:00"), abre = ms("2026-12-30T22:00"))
        assertEquals(7, diasQueFaltan(c, ms("2026-12-23T22:00")))
        assertEquals(6, diasQueFaltan(c, ms("2026-12-24T08:00")))
        assertEquals(0, diasQueFaltan(c, ms("2026-12-30T09:00")))
        assertEquals(0f, avanceDeCapsula(c, c.creada), 0.001f)
        assertEquals(1f, avanceDeCapsula(c, c.abre + 5), 0.001f)
        assertEquals(1f, avanceDeCapsula(c.copy(abre = c.creada), c.creada), 0.001f)
    }

    @Test fun `la hora y el tiempo se dicen como en Mexico`() {
        assertEquals(listOf("12 a. m.", "9 a. m.", "12 p. m.", "10 p. m."), listOf(0, 9, 12, 22).map(::horaDicha))
        assertEquals("53 h", tiempoCorto(53 * 3_600_000L + 59 * 60_000))
        assertEquals("42 min", tiempoCorto(42 * 60_000L))
    }

    private fun contraste(encima: Color, abajo: Color): Float {
        val a = encima.compositeOver(abajo).luminance() + 0.05f
        val b = abajo.luminance() + 0.05f
        return maxOf(a, b) / minOf(a, b)
    }

    @Test fun `las tintas se leen sobre la noche y sobre el vino`() {
        for (fondo in listOf(TintasGrimorio.noche, TintasGrimorio.penumbra, TintasGrimorio.vino)) {
            assertTrue(contraste(TintasGrimorio.hueso, fondo) >= 7f)
            assertTrue(contraste(TintasGrimorio.sepia, fondo) >= 4.5f)
            // El rojo es para dibujos y números grandes: ahí con 3 alcanza.
            assertTrue(contraste(TintasGrimorio.vivo, fondo) >= 3f)
        }
        // Las palabras sin elegir van siempre abajo, donde el fondo ya es noche; ahí sí deben alcanzar.
        assertTrue(contraste(TintasGrimorio.apagada, TintasGrimorio.noche) >= 4.5f)
    }
}
