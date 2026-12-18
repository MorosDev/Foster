package dev.moros.onix.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PuertasServiciosTest {
    @Test
    fun reconoceFotosDeYoutube() {
        assertTrue(esDeYoutube("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
        assertTrue(esDeYoutube("//i.ytimg.com/vi/abc/hqdefault.jpg"))
        assertTrue(esDeYoutube("https://lh3.googleusercontent.com/xyz=w544-h544"))
        assertTrue(esDeYoutube("https://yt3.ggpht.com/abc=s88"))
        assertFalse(esDeYoutube("https://lrclib.net/api/get"))
        assertFalse(esDeYoutube("https://onixmusic.pages.dev/c/abc"))
        assertFalse(esDeYoutube("no es una url"))
    }

    @Test
    fun apagadoNoEsFallaDeLasFuentes() {
        // Lo mismo que el freno: quien lo atrapa no le echa la culpa a NewPipe, InnerTube ni al cliente propio.
        assertTrue(ContadorYt.fueElFreno(ServicioApagado(Servicio.YOUTUBE)))
        assertTrue(ContadorYt.fueElFreno(RuntimeException("envuelto", ServicioApagado(Servicio.YOUTUBE))))
        assertFalse(ContadorYt.fueElFreno(java.io.IOException("otra cosa")))
    }
}
