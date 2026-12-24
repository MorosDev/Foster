package dev.moros.onix.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FondosPropiosTest {
    private val foto = FondoPropio(foto = "a.jpg")
    private val video = FondoPropio(foto = "b.jpg", archivo = "b.mp4")
    private val lluvia = FondoPropio(dibujo = Dibujo("lluvia"))

    @Test fun deInicioNadieLlevaFondo() {
        assertNull(RegistroFondos().de(1))
        assertNull(RegistroFondos().de(null))
    }

    @Test fun elDeLaCancionLeGanaAlDeTodas() {
        val r = RegistroFondos().enUna(1, foto).enTodas(2, lluvia)
        assertEquals(foto, r.de(1))
        assertEquals(lluvia, r.de(2))
        assertEquals(lluvia, r.de(null))
    }

    @Test fun ponerUnoParaTodasNoBorraLosDeLasDemas() {
        val r = RegistroFondos().enUna(1, foto).enUna(2, video).enTodas(2, lluvia)
        // Desde donde se puso sí cambia: si no, parecería que no hizo nada.
        assertEquals(lluvia, r.de(2))
        assertEquals(foto, r.de(1))
        assertEquals(foto, r.enTodas(3, null).de(1))
        assertNull(r.enTodas(3, null).de(2))
    }

    @Test fun unaCancionSePuedeQuedarConElDeSiempre() {
        val r = RegistroFondos().enTodas(9, lluvia).enUna(1, null)
        assertNull(r.de(1))
        assertEquals(lluvia, r.de(2))
        // Sin uno para todas no hay nada que recordar.
        assertTrue(RegistroFondos().enUna(1, foto).enUna(1, null).canciones.isEmpty())
    }

    @Test fun losArchivosSeBorranHastaQueNadieLosUsa() {
        val r = RegistroFondos().enUna(1, video).enUna(2, video)
        assertEquals(setOf("b.jpg", "b.mp4"), r.archivos())
        assertEquals(setOf("b.jpg", "b.mp4"), r.enUna(1, null).archivos())
        assertEquals(emptySet<String>(), r.enUna(1, null).enUna(2, foto).enTodas(2, null).archivos())
    }

    @Test fun seGuardaYSeLeeIgual() {
        val r = RegistroFondos().enUna(1, video.copy(oscuro = 0.7f, conPortada = true)).enTodas(2, lluvia).enUna(3, null)
        assertEquals(r, Json.decodeFromString<RegistroFondos>(Json.encodeToString(r)))
    }

    @Test fun unaImagenClaraEmpiezaMasOscura() {
        assertTrue(FondoPropio.oscuroPara(1f) > FondoPropio.oscuroPara(0.1f))
        for (c in listOf(-1f, 0f, 0.5f, 1f, 3f)) assertTrue(FondoPropio.oscuroPara(c) in FondoPropio.OSCURO)
    }

    // ───────── Encuadre de algo más alto que ancho ─────────

    @Test fun elPedazoDeUnFondoTieneSuFormaYNoSeSale() {
        val f = FondoPropio.FORMA
        for ((ancho, alto) in listOf(1920 to 1080, 1080 to 1920, 1000 to 1000, 300 to 2000)) for (x in listOf(-1f, 0.5f, 2f)) for (z in listOf(1f, 3f)) {
            val c = Encuadre(x, 1f - x, z).cuadro(ancho, alto, f)
            assertEquals(f, c.lado / c.alto, 0.001f)
            assertTrue("$c en $ancho×$alto", c.izq >= 0f && c.arriba >= 0f && c.izq + c.lado <= ancho + 0.1f && c.arriba + c.alto <= alto + 0.1f)
        }
    }

    @Test fun arrastrarElFondoSigueAlDedo() {
        val f = FondoPropio.FORMA
        val antes = Encuadre().cuadro(1920, 1080, f)
        val despues = Encuadre().movido(-50f, 0f, 200f, 1920, 1080, f).cuadro(1920, 1080, f)
        assertEquals(antes.izq + 50f * antes.lado / 200f, despues.izq, 0.1f)
    }

    @Test fun elVideoDelFondoSeCortaALoAlto() {
        // De un video acostado se queda todo lo alto y una franja en medio.
        val c = Encuadre().cuadro(1920, 1080, FondoPropio.FORMA)
        val ancho = 1080 * FondoPropio.FORMA / 1920
        assertArrayEquals(floatArrayOf(-ancho, ancho, -1f, 1f), PrepararPortada.recorteDeVideo(c, 1920, 1080), 0.001f)
        assertEquals(0, FondoPropio.ANCHO % 16 + FondoPropio.ALTO % 16)
    }
}
