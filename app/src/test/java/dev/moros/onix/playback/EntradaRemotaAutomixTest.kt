package dev.moros.onix.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntradaRemotaAutomixTest {
    @Test
    fun aceptaLaCancionDeYoutubeDeLaCola() {
        assertTrue(esEntradaDeYoutubeAutomix("yt:AbCd", "onixyt", "AbCd"))
        assertFalse(esEntradaDeYoutubeAutomix("yt:AbCd", "onixyt", "otra"))
        assertFalse(esEntradaDeYoutubeAutomix("yt:AbCd", "onixvid", "AbCd"))
        assertFalse(esEntradaDeYoutubeAutomix("yt:sc_123", "onixyt", "sc_123"))
        assertFalse(esEntradaDeYoutubeAutomix("radio:1", "https", "radio"))
        assertFalse(esEntradaDeYoutubeAutomix("yt:", "onixyt", null))
    }

    @Test
    fun esperaUnInicioContinuoOElArchivoCompletoSiEsCorto() {
        assertFalse(inicioEnCacheSuficiente(-1L, -1L))
        assertFalse(inicioEnCacheSuficiente(0L, 0L))
        assertFalse(inicioEnCacheSuficiente(400_000L, 4_000_000L))
        assertTrue(inicioEnCacheSuficiente(400_000L, 400_000L))
        assertTrue(inicioEnCacheSuficiente(524_288L, -1L))
    }

    @Test fun permiteLosCuatroParesDeAudio() {
        val local = fuenteAutomix("123", "content", "media")
        val red = fuenteAutomix("yt:AbCd", "onixyt", "AbCd")
        for (a in listOf(local, red)) for (b in listOf(local, red)) {
            org.junit.Assert.assertNull(bloqueoAutomix(a, b, false))
        }
        assertTrue(bloqueoAutomix(red, local, true) != null)
    }

    @Test fun reconoceArchivosPorSuUbicacion() {
        assertTrue(fuenteAutomix("descarga", "file", null) == FuenteAutomix.LOCAL)
        assertTrue(fuenteAutomix("-12", "content", "media") == FuenteAutomix.LOCAL)
    }

    @Test fun rechazaFuentesNoCompatiblesEnAmbosSentidos() {
        for (fuente in listOf(fuenteAutomix("radio:1", "https", "radio"),
            fuenteAutomix("yt:sc_123", "onixyt", "sc_123"), fuenteAutomix("yt:a", "onixyt", "b"),
            fuenteAutomix("yt:a", "onixvid", "a"), fuenteAutomix("1", null, null))) {
            assertTrue(bloqueoAutomix(fuente, FuenteAutomix.LOCAL, false) != null)
            assertTrue(bloqueoAutomix(FuenteAutomix.LOCAL, fuente, false) != null)
        }
    }

    @Test fun elFinalNecesitaElArchivoCompletoOUsaFundidoBase() {
        assertTrue(cacheSuficienteAutomix(524288L, 600000L, false))
        assertFalse(cacheSuficienteAutomix(524288L, 600000L, true))
        assertFalse(cacheSuficienteAutomix(524288L, -1L, true))
        assertTrue(cacheSuficienteAutomix(600000L, 600000L, true))
        assertTrue(FundidoAutomix.elegir(null, 200L) == FundidoAutomix.base)
    }
}
