package dev.moros.onix.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiagnosticoAutomixTest {
    @Test
    fun ajustaLaEsperaSoloAlAcercarseLaEntrada() {
        assertEquals(40L, esperaParaEntradaAutomix(4_000L))
        assertEquals(17L, esperaParaEntradaAutomix(17L))
        assertEquals(4L, esperaParaEntradaAutomix(0L))
    }

    @Test
    fun usaLaHoraDelAudioAunqueElAvisoLlegueDespues() {
        assertEquals(90_027L, inicioDeAudioAutomix(90_000, 10_000, 10_027, 90))
        assertNull(inicioDeAudioAutomix(90_000, 10_000, 9_995, 90))
        assertNull(inicioDeAudioAutomix(90_000, 10_000, 10_500, 90))
    }

    @Test
    fun comparaSoloLaMismaParejaEnElMismoOrdenYReemplazaSuVarianteAnterior() {
        val historial = HistorialAutomix()
        val pareja = ParejaAutomix("a", "b")
        val con = InformeAutomix(pareja, "A → B", true, "Primera escucha")
        val sin = con.copy(alineacionActiva = false)
        val inversa = con.copy(pareja = ParejaAutomix("b", "a"))
        val repetida = con.copy(resultado = "Última escucha")
        listOf(con, sin, inversa, repetida).forEach(historial::registrar)
        assertEquals(listOf(repetida, sin), historial.informes.value.filter { it.pareja == pareja })
        assertEquals(inversa, historial.informes.value[1])
    }

    @Test fun elResumenDiceQueSeEscogioYPorQue() {
        val i = InformeAutomix(pareja = ParejaAutomix("1", "2"), titulos = "Uno → Dos", alineacionActiva = true, resultado = "Mezcla al compás · completada",
            mezclaDj = "Mezcla al compás · 16 tiempos juntas\nElección · se parecen 25 de 100 · discreta porque suenan muy distinto")
        val t = resumenDeMezclas(List(12) { i })
        assertEquals(8, t.lines().size)
        assertEquals("Uno → Dos · Mezcla al compás · 16 tiempos juntas · Elección · se parecen 25 de 100 · discreta porque suenan muy distinto · Mezcla al compás · completada", t.lines().first())
        assertEquals("", resumenDeMezclas(emptyList()))
    }
}
