package dev.moros.onix.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ServiciosTest {
    @Test fun respetaEsperaEnSegundosYFecha() {
        assertEquals(15_000L, esperaServicio("15", 0, 1))
        assertEquals(10_000L, esperaServicio("Thu, 1 Jan 1970 00:00:12 GMT", 2_000L, 1))
        assertEquals(5000L, esperaServicio("-1", 0, 5000))
    }

    @Test fun aceptaSoloEspejosDelDirectorio() {
        assertEquals(listOf("https://de1.api.radio-browser.info"), servidoresRadio(listOf(
            "DE1.api.radio-browser.info.", "de1.api.radio-browser.info", "a.api.radio-browser.info.invalid",
            "malicioso.org/x.api.radio-browser.info", "192.0.2.1")))
    }

    @Test fun reporteSinDetallesNoFiltraElErrorPorOtroCampo() {
        for (causa in CausaFallo.entries) {
            val base = Reportes.Reporte(causa.name, Reportes.mensajeDe(causa), cancion = "PRIVADO",
                tecnico = "PRIVADO", version = "v1 · build 21", firma = "PRIVADO")
            val r = Reportes.preparar(base, " texto editado ", false)
            assertFalse(Json.encodeToString(r).contains("PRIVADO"))
            assertEquals("texto editado", r.mensaje)
            assertEquals(causa.name + "|v1", r.firma)
        }
    }

    @Test fun diagnosticoNoIncluyeMensajesNiRutas() {
        val error = "java.io.IOException: /PRIVADO/error\n at dev.moros.onix.Main.click(PRIVADO.kt:22)\nhttps://example.org/PRIVADO"
        assertEquals("IOException\ndev.moros.onix.Main.click", Reportes.diagnostico(error))
    }
}
