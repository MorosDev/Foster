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
}
