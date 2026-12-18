package dev.moros.onix.data;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FuentesRetiradasTest {
    @Test public void rechazaEnlacesYPortadasAnteriores() {
        for (String url : new String[] {
            "https://open.spotify.com/playlist/ejemplo", "https://spotify.link/a",
            "https://spotify.app.link/a", "https://spoti.fi/a", "https://music.apple.com/mx/album/1",
            "https://itunes.apple.com./mx", "https://apple.co/a", "https://SoundCloud.com/a/b",
            "https://usuario@on.soundcloud.com:443/a", "https://api-v2.soundcloud.com/resolve?url=x",
            "https://soundcloud.com/a%20b?title=sin espacios", "//i1.sndcdn.com/portada.jpg"
        }) assertTrue(url, FuentesRetiradas.contiene(url));
    }

    @Test public void mantieneYoutubeYLosOtrosOrigenes() {
        for (String url : new String[] {
            "https://music.youtube.com/watch?v=1", "https://www.youtube.com/playlist?list=ejemplo",
            "https://youtu.be/1", "https://i.ytimg.com/vi/x", "https://www.youtube.com/results?q=spotify.com",
            "https://radio.example.org/musica", "https://nosoundcloud.com/a", "ytsearch1:artista titulo", null
        }) assertFalse(url, FuentesRetiradas.contiene(url));
    }
}
