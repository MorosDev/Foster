# Foster
Para la música que vale la pena.

Reproductor de música para Android, oscuro y muy personalizable. Toca la música de tu celular y también
canciones de internet. Kotlin + Jetpack Compose.

Es un proyecto personal: no está en ninguna tienda de apps.

## Compilar
Necesitas JDK 17, el SDK de Android 35 y Gradle 8.

```
gradle assembleDebug          # APK de prueba (firmada con la llave de depuración)
gradle testDebugUnitTest      # pruebas
```

La APK de versión se firma con una llave que **no** está en el repositorio. El workflow la lee de dos secretos,
`ONIX_KEYSTORE_B64` (el archivo en base64) y `ONIX_KEYSTORE_PASSWORD`; sin ellos compila sin firmar, solo para
comprobar el código, y no publica nada.

## Estructura
- `theme/`: motor de temas. Todo lo visual sale de aquí (colores, fuentes, medidas, densidad).
- `ui/`: pantallas y componentes.
- `data/`: biblioteca, playlists, escuchas, recomendaciones y fuentes de internet.
- `playback/`: el servicio de reproducción y la cola.
- `grimorio/` y `aniversario/`: secciones con estilo propio.

Las fotos de fondo (arranque, bienvenida y Grimorio) no están en el repositorio: el workflow las agrega al compilar.
Sin ellas la app compila igual y usa fondos de reserva.

El paquete interno sigue llamándose `dev.moros.onix` (el nombre anterior de la app) para que las actualizaciones se
instalen encima sin perder nada.

## Licencia
Software libre bajo la [GNU GPL v3](LICENSE). Las piezas de otras personas que usa (bibliotecas, fuentes y servicios)
están en [AVISOS-DE-TERCEROS.md](AVISOS-DE-TERCEROS.md), y qué datos salen del celular, en
[PRIVACIDAD.md](PRIVACIDAD.md).

Foster no está afiliado a YouTube, Google, Shazam ni Apple.
