package dev.moros.onix.data

import dev.moros.onix.ui.pesoDeUso
import dev.moros.onix.ui.usoDe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DelDiaTest {
    private val zona = ZoneId.of("America/Mexico_City")
    private fun a(h: Int, m: Int = 0, dia: Int = 22) = LocalDateTime.of(2026, 12, dia, h, m).atZone(zona).toInstant().toEpochMilli()

    @Test fun elDiaNoCambiaAMediaTardeNiAMedianoche() {
        val hoy = DelDia.hoy(a(8), zona)
        for ((h, m) in listOf(11 to 59, 12 to 1, 19 to 30, 23 to 59)) assertEquals(hoy, DelDia.hoy(a(h, m), zona))
        assertEquals(hoy, DelDia.hoy(a(1, 30, dia = 23), zona))
        assertNotEquals(hoy, DelDia.hoy(a(5, 1, dia = 23), zona))
    }

    private val ahora = a(20)
    private val horas = 60 * 60 * 1000L
    private fun oida(id: Long, haceHoras: Long, completa: Boolean = true) = Escucha(
        id = id, titulo = "c$id", artista = "a", inicio = ahora - haceHoras * horas, escuchadoMs = if (completa) 200_000 else 5_000,
        duracionMs = 200_000, completa = completa,
    )

    @Test fun laUltimaQuePusisteNoLeGanaALoQueUsas() {
        // La 1, casi diario; la 2, seis veces seguidas hace rato; la 3, la brincaste.
        val r = (0L..6L).map { oida(1, 24 * it + 3) } + (0L..5L).map { oida(2, 1) } + oida(3, 0, completa = false)
        val p = pesoDeUso(r, ahora)
        assertTrue(p[1]!! > p[2]!! * 2)
        assertTrue(3L !in p)
        assertTrue(pesoDeUso(listOf(oida(4, 24 * 60)), ahora)[4]!! < 0.1)
    }

    @Test fun unaListaEnormeNoGanaPorTamano() {
        val peso = (1L..200L).associateWith { 0.1 } + (300L..310L).associateWith { 3.0 }
        assertTrue(usoDe((300L..310L).toList(), peso) > usoDe((1L..200L).toList(), peso))
    }
}
