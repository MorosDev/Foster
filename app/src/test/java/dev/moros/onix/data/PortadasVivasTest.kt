package dev.moros.onix.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class PortadasVivasTest {
    // ───────── Encuadre ─────────

    @Test fun deEntradaSeVeElCentroDeLaImagen() {
        assertEquals(Cuadro(420f, 0f, 1080f), Encuadre().cuadro(1920, 1080))
        assertEquals(Cuadro(0f, 420f, 1080f), Encuadre().cuadro(1080, 1920))
    }

    @Test fun nuncaSeSaleDeLaImagen() {
        for (x in listOf(-3f, 0f, 0.2f, 1f, 9f)) for (y in listOf(-3f, 0f, 0.8f, 1f, 9f)) for (z in listOf(0.1f, 1f, 2.5f, 40f)) {
            for ((ancho, alto) in listOf(1920 to 1080, 480 to 480, 300 to 2000)) {
                val c = Encuadre(x, y, z).cuadro(ancho, alto)
                assertTrue("$c", c.izq >= 0f && c.arriba >= 0f && c.izq + c.lado <= ancho + 0.01f && c.arriba + c.lado <= alto + 0.01f)
            }
        }
    }

    @Test fun arrastrarALaDerechaEnsenaLoDeLaIzquierda() {
        val antes = Encuadre().cuadro(1920, 1080)
        val despues = Encuadre().movido(100f, 0f, 500f, 1920, 1080).cuadro(1920, 1080)
        assertEquals(antes.izq - 100f * 1080f / 500f, despues.izq, 0.1f)
        assertEquals(antes.arriba, despues.arriba, 0.1f)
    }

    @Test fun loJaladoDeMasEnLaOrillaNoSeAcumula() {
        // Se jala muchísimo contra la orilla y luego un poco de regreso: tiene que moverse de inmediato.
        var e = Encuadre()
        repeat(20) { e = e.movido(400f, 0f, 500f, 1920, 1080) }
        assertEquals(0f, e.cuadro(1920, 1080).izq, 0.1f)
        e = e.movido(-50f, 0f, 500f, 1920, 1080)
        assertEquals(50f * 1080f / 500f, e.cuadro(1920, 1080).izq, 0.1f)
    }

    @Test fun acercarYAlejarRegresaDentro() {
        val orilla = Encuadre().conZoom(4f, 1000, 1000).movido(9999f, 9999f, 500f, 1000, 1000)
        assertEquals(Cuadro(0f, 0f, 250f), orilla.cuadro(1000, 1000))
        val lejos = orilla.conZoom(0.2f, 1000, 1000)
        assertEquals(1f, lejos.zoom, 0f)
        assertEquals(Cuadro(0f, 0f, 1000f), lejos.cuadro(1000, 1000))
    }

    @Test fun elRecorteDelVideoVaDeMenosUnoAUnoYHaciaArriba() {
        // Toda la imagen.
        assertArrayEquals(floatArrayOf(-1f, 1f, -1f, 1f), PrepararPortada.recorteDeVideo(Cuadro(0f, 0f, 1000f), 1000, 1000), 0.001f)
        // La esquina de arriba a la izquierda: izquierda, derecha, abajo, arriba.
        assertArrayEquals(floatArrayOf(-1f, 0f, 0f, 1f), PrepararPortada.recorteDeVideo(Cuadro(0f, 0f, 500f), 1000, 1000), 0.001f)
        // El centro de un video acostado.
        assertArrayEquals(floatArrayOf(-0.5625f, 0.5625f, -1f, 1f), PrepararPortada.recorteDeVideo(Encuadre().cuadro(1920, 1080), 1920, 1080), 0.001f)
    }

    // ───────── Registro ─────────

    private val gif = Viva("viva-1.anim", Encuadre(0.2f, 0.5f, 2f))
    private val video = Viva("viva-2.mp4")

    @Test fun unaDelAlbumQueCambiaNoLeQuitaElMovimientoALasDemas() {
        val album = PortadasVivas.cambiadas(emptyMap(), listOf("a.jpg", "b.jpg", "c.jpg"), gif)
        assertEquals(setOf("a.jpg", "b.jpg", "c.jpg"), album.keys)
        val sinUna = PortadasVivas.cambiadas(album, listOf("a.jpg"), null)
        assertEquals(emptySet<String>(), PortadasVivas.sobrantes(album, sinUna))
        val conOtra = PortadasVivas.cambiadas(sinUna, listOf("b.jpg"), video)
        assertEquals(emptySet<String>(), PortadasVivas.sobrantes(sinUna, conOtra))
        val ultima = PortadasVivas.cambiadas(conOtra, listOf("c.jpg"), null)
        assertEquals(setOf("viva-1.anim"), PortadasVivas.sobrantes(conOtra, ultima))
    }

    @Test fun cambiarUnaPorOtraBorraLaDeAntes() {
        val antes = mapOf("a.jpg" to gif)
        assertEquals(setOf("viva-1.anim"), PortadasVivas.sobrantes(antes, PortadasVivas.cambiadas(antes, listOf("a.jpg"), video)))
    }

    @Test fun seSabeCualEsVideo() {
        assertTrue(video.esVideo)
        assertFalse(gif.esVideo)
    }

    @Test fun loGuardadoAntesDeLosDibujosSeSigueLeyendo() {
        val json = Json { ignoreUnknownKeys = true }
        val antes = """{"cancion-7.jpg":{"archivo":"viva-1.anim","encuadre":{"x":0.2,"zoom":2.0}},"p.jpg":{"archivo":"viva-2.mp4"}}"""
        assertEquals(mapOf("cancion-7.jpg" to gif, "p.jpg" to video), json.decodeFromString<Map<String, Viva>>(antes))
        val dibujada = mapOf("a.jpg" to Viva(dibujo = Dibujo("mar", listOf(1, 2, 3), 1.6f, ritmo = false)), "b.jpg" to Viva(dibujo = Dibujo("agua")))
        assertEquals(dibujada, json.decodeFromString<Map<String, Viva>>(json.encodeToString(dibujada)))
    }

    @Test fun unDibujoNoTieneArchivoQueBorrar() {
        val antes = mapOf("a.jpg" to Viva(dibujo = Dibujo("mar")), "b.jpg" to gif)
        assertEquals(emptySet<String>(), PortadasVivas.sobrantes(antes, antes - "a.jpg"))
        assertEquals(setOf("viva-1.anim"), PortadasVivas.sobrantes(antes, emptyMap()))
    }
}
