# Avisos de terceros

Foster es software libre bajo la **GNU General Public License v3** (ver `LICENSE`). Usa el trabajo de otras personas;
aquí está quién lo hizo y bajo qué licencia. Los textos completos van dentro de la app, en
`app/src/main/assets/licencias/`, y se pueden leer en **Ajustes → Licencias**.

## Bibliotecas

| Qué | Para qué | Licencia |
|---|---|---|
| NewPipe Extractor (TeamNewPipe) | Leer YouTube: búsquedas, listas, comentarios, links de audio | GPL-3.0 |
| youtubedl-android (JunkFood02, yausername) | Descargas y respaldo de las fuentes | GPL-3.0 |
| ↳ yt-dlp (dentro de youtubedl-android) | | Unlicense |
| ↳ Python (dentro de youtubedl-android) | Ejecuta yt-dlp | PSF-2.0 |
| ↳ FFmpeg (dentro de youtubedl-android) | Convierte el audio descargado | LGPL-2.1 o posterior (partes GPL) |
| ↳ Jackson, Apache Commons IO y Compress | | Apache-2.0 |
| AndroidX Media3 (ExoPlayer y sesión) | El reproductor | Apache-2.0 |
| Jetpack Compose, Material 3 e íconos, AndroidX (core, activity, lifecycle, datastore, work, profileinstaller) | La interfaz y el sistema | Apache-2.0 |
| Kotlin y kotlinx.serialization (JetBrains) | El lenguaje y el JSON | Apache-2.0 |
| Guava (Google) | Utilidades que pide Media3 | Apache-2.0 |
| LiteRT (Google) | Corre en el celular los modelos que leen una portada | Apache-2.0 |
| ↳ U²-Net, versión chica (Xuebin Qin y otros) | Encuentra lo que resalta en la portada | Apache-2.0 |
| ↳ MediaPipe, segmentación de varias clases (Google) | Encuentra a las personas y los lentes | Apache-2.0 |
| ↳ MediaPipe, puntos de la cara (Google) | Encuentra los ojos, para el destello de los lentes | Apache-2.0 |
| ↳ PP-OCRv3, detección de texto (PaddlePaddle) | Encuentra dónde hay letras, sin leerlas | Apache-2.0 |
| desugar_jdk_libs (Google) | Funciones de Java en Androids viejos | GPL-2.0 con Classpath Exception |

JUnit (EPL-1.0) solo se usa en las pruebas y no va dentro de la app.

## Tipografías

Todas bajo la **SIL Open Font License 1.1**. Las que se eligen en Ajustes → Apariencia → Letra van recortadas al
alfabeto latino (solo se quitaron letras de otros idiomas; el dibujo no cambia).

| Tipografía | Autores | Nombre reservado |
|---|---|---|
| Inter | The Inter Project Authors | — |
| Manrope | The Manrope Project Authors | — |
| Sora | The Sora Project Authors | — |
| Cormorant Garamond | The Cormorant Project Authors | — |
| IM FELL English | Igino Marini | IM FELL English Roman |
| Marcellus | Brian J. Bonislawsky (Astigmatic) | Marcellus |
| UnifrakturMaguntia | j. 'mach' wust, Peter Wiegel | UnifrakturMaguntia |
| Unbounded | The Unbounded Project Authors | — |
| Bricolage Grotesque | The Bricolage Grotesque Project Authors | — |
| Figtree | The Figtree Project Authors | — |
| Geist | The Geist Project Authors | — |
| Onest | The Onest Project Authors | — |
| Rethink Sans | The Rethink Sans Project Authors | — |
| Schibsted Grotesk | The Schibsted-Grotesk Project Authors | — |
| Familjen Grotesk | The Familjen Grotesk Project Authors | — |
| Plus Jakarta Sans | The Plus Jakarta Sans Project Authors | — |
| DM Sans | The DM Sans Project Authors | — |
| Hanken Grotesk | The Hanken Grotesk Project Authors | — |
| Space Grotesk | The Space Grotesk Project Authors | — |
| Outfit | The Outfit Project Authors | — |
| Syne | The Syne Project Authors | — |
| Fraunces | The Fraunces Project Authors | — |
| Instrument Serif | The Instrument Serif Project Authors | — |
| Archivo | The Archivo Project Authors | — |
| Gochi Hand | Juan Pablo del Peral (Huerta Tipográfica) | Gochi, Gochi Hand |

## Datos y servicios

| Servicio | Qué da | Condiciones |
|---|---|---|
| MusicBrainz | Géneros y etiquetas de artistas | Etiquetas bajo CC BY-NC-SA 3.0; Foster las filtra y normaliza |
| LRCLIB | Letras sincronizadas | Servicio comunitario gratuito; las letras son de sus autores |
| Radio Browser | Directorio de radios | Servicio comunitario gratuito; cada emisora transmite desde su servidor |
| YouTube / YouTube Music | Música, videos, búsquedas y fotos | Foster no está afiliado a YouTube ni a Google |
| Apple Music | Nombres y orden del Top México (feed público) | Solo nombres y orden, con su crédito; Foster no está afiliado a Apple |
| Shazam | Reconocer la canción que suena; Top México de respaldo | Foster no está afiliado a Shazam |

Lo que recibe cada servicio está en `PRIVACIDAD.md`.
