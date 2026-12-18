package dev.moros.onix.data;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Evita que un enlace directo o una portada guardada reactive un proveedor retirado. */
public final class FuentesRetiradas {
    private FuentesRetiradas() {}

    private static final String[] DOMINIOS = {
        "soundcloud.com", "soundcloud.app.link", "sndcdn.com", "soundcloud.app.goo.gl", "snd.sc",
        "spotify.com", "spotify.app.goo.gl", "spotify.link", "spotify.app.link", "spotifycdn.com",
        "scdn.co", "spoti.fi", "music.apple.com", "itunes.apple.com",
        "apple.co", "applemusic.com", "rss.applemarketingtools.com", "rss.marketingtools.apple.com"
    };

    public static boolean contiene(String url) {
        if (url == null) return false;
        try {
            String texto = url.trim();
            int inicio;
            if (texto.startsWith("//")) inicio = 2;
            else if (texto.regionMatches(true, 0, "https://", 0, 8)) inicio = 8;
            else if (texto.regionMatches(true, 0, "http://", 0, 7)) inicio = 7;
            else return false;
            int fin = texto.length();
            for (char separador : new char[]{'/', '?', '#'}) {
                int pos = texto.indexOf(separador, inicio);
                if (pos >= 0 && pos < fin) fin = pos;
            }
            String host = new URI(texto.substring(0, fin)).getHost();
            if (host == null) return true;
            host = host.toLowerCase(Locale.ROOT);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            for (String dominio : DOMINIOS) {
                if (host.equals(dominio) || host.endsWith("." + dominio)) return true;
            }
        } catch (URISyntaxException ignored) {
            // Si el host es inválido, no pasarlo al descargador.
            return true;
        }
        return false;
    }
}
