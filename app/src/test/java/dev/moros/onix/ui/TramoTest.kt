package dev.moros.onix.ui

import dev.moros.onix.data.Escucha
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Las cuentas de «Tu semana» y «Tu mes». */
class TramoTest {
    private val antes = TimeZone.getDefault()
    @Before fun zona() = TimeZone.setDefault(TimeZone.getTimeZone("America/Mexico_City"))
    @After fun regresa() = TimeZone.setDefault(antes)

    private fun el(anio: Int, mes: Int, dia: Int, hora: Int = 12, min: Int = 0) = Calendar.getInstance().apply { clear(); set(anio, mes - 1, dia, hora, min) }.timeInMillis
    private fun oida(id: Long, cuando: Long, artista: String = "Uno", ms: Long = 180_000) = Escucha(id, "c$id", artista, cuando, ms, 200_000, true)
    private val hoy = el(2026, 12, 25, 9)
    private fun tramo(r: List<Escucha>, mes: Boolean = false, atras: Int = 0, ahora: Long = hoy) = tramoDe(r, emptyMap(), mes, atras, ahora)

    @Test fun `la semana son siete dias completos y termina hoy`() {
        val t = tramo(listOf(oida(1, el(2026, 12, 19, 0, 1)), oida(2, el(2026, 12, 25, 8)), oida(3, el(2026, 12, 18, 23, 59))))
        assertEquals("Del 19 al 25 de diciembre", t.fechas)
        assertEquals(2, t.canciones)
        assertEquals(listOf("S", "D", "L", "M", "M", "J", "V"), t.dias.map { it.nombre })
        assertEquals(listOf(180_000L, 0, 0, 0, 0, 0, 180_000L), t.dias.map { it.ms })
        assertEquals(listOf(6), t.dias.indices.filter { t.dias[it].hoy })
        assertTrue("hay una del 18", t.hayAntes)
    }

    @Test fun `nueva es la que nunca habias oido antes`() {
        val t = tramo(listOf(oida(1, el(2026, 11, 2)), oida(1, el(2026, 12, 20)), oida(2, el(2026, 12, 21)), oida(2, el(2026, 12, 22))))
        assertEquals(3, t.canciones)
        assertEquals(1, t.nuevas)
    }

    @Test fun `las flechas van a las de antes sin encimarse`() {
        val r = (0..20).map { oida(it.toLong(), el(2026, 12, 25) - it * 86_400_000L) }
        assertEquals("Del 12 al 18 de diciembre", tramo(r, atras = 1).fechas)
        assertEquals(7, tramo(r, atras = 1).canciones)
        assertEquals("ya no hay más atrás", false, tramo(r, atras = 2).hayAntes)
        assertEquals("Del 28 de noviembre al 4 de diciembre", tramo(r, atras = 3).fechas)
    }

    @Test fun `el mes trae todos sus dias aunque no hayan llegado`() {
        val t = tramo(listOf(oida(1, el(2026, 12, 1, 0, 0)), oida(2, el(2026, 11, 30, 23, 59))), mes = true)
        assertEquals(31, t.dias.size)
        assertEquals("Del 1 al 25 de diciembre", t.fechas)
        assertEquals(1, t.canciones)
        assertEquals(24, t.dias.indexOfFirst { it.hoy })
        assertEquals(listOf("1", "8", "15", "22", "29"), t.dias.map { it.nombre }.filter { it.isNotEmpty() })
        val nov = tramo(listOf(oida(2, el(2026, 11, 30, 23, 59))), mes = true, atras = 1)
        assertEquals("Del 1 al 30 de noviembre", nov.fechas)
        assertEquals(180_000L, nov.dias.last().ms)
        assertEquals("Del 1 al 31 de diciembre de 2025", tramo(emptyList(), mes = true, atras = 12).fechas)
        assertEquals("El 1 de enero", tramo(emptyList(), mes = true, ahora = el(2027, 1, 1, 8)).fechas)
    }

    /** El día que se atrasa el reloj dura 25 horas: contando de 24 en 24 una canción caía en el día de al lado. */
    @Test fun `el cambio de horario no mueve los dias`() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        val t = tramo(listOf(oida(1, el(2026, 11, 1, 23, 30)), oida(2, el(2026, 11, 2, 0, 10))), ahora = el(2026, 11, 4))
        assertEquals(listOf(0L, 0, 0, 180_000, 180_000, 0, 0), t.dias.map { it.ms })
    }

    @Test fun `el artista es el que mas tiempo sono`() {
        val t = tramo(listOf(oida(1, el(2026, 12, 20), "Uno"), oida(2, el(2026, 12, 21), "Uno"), oida(3, el(2026, 12, 22), "Dos, Uno", 600_000)))
        assertEquals("Dos", t.artista)
        assertEquals(600_000L, t.artistaMs)
        val nada = tramo(emptyList())
        assertNull(nada.artista)
        assertFalse(nada.hayAntes)
        assertEquals(7, nada.dias.size)
    }

    @Test fun `el tiempo se dice como se habla`() {
        assertEquals("42 min", horasDe(42 * 60_000L))
        assertEquals("24.9 h", horasDe((24.9 * 3_600_000).toLong()))
        assertEquals("2 h 37 min", duracionHumana(157 * 60_000L))
        assertEquals("2 h", duracionHumana(120 * 60_000L))
    }
}
