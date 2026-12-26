# Privacidad

Foster es un reproductor de música sin cuentas, sin anuncios y sin estadísticas de uso. No tiene un servidor que guarde
lo que escuchas. Este documento dice qué se queda en tu celular y qué sale de él, a dónde y para qué.

## Lo que se queda en tu celular

- **Tu música, tus playlists y tus favoritas.**
- **Lo que escuchas**: el historial de escuchas (qué, cuándo, cuánto, si la brincaste), lo que hiciste con cada canción
  (corazón, playlist, descarga, compartir, "No me interesa") y lo que Foster te recomendó y si le atinó. Con eso se
  arman las recomendaciones, el Grimorio, "Tu año en Foster" y Rolo. **Nada de esto se manda a ningún lado.**
- **Lo que elegiste en la bienvenida** (géneros y artistas) y tu perfil (nombre y foto, si pusiste).
- **Copias para no gastar datos**: letras, fotos, partes de canciones de internet y los géneros de tus artistas.
- **El último cierre inesperado**, para poder avisarte y, si tú quieres, mandar un reporte.

Rolo (el DJ) elige la música, entiende tus pedidos y habla **en tu celular**. El dictado usa solo el reconocimiento de
voz del propio celular; si tu celular no lo tiene, puedes escribir el pedido.

Las letras y las luces de una portada (el movimiento «Brillos») se buscan **en tu celular**. **Una foto que pongas tú, en una
canción o en una playlist, nunca sale de él.**

## Lo que sale de tu celular

Foster se conecta a estos servicios. Ninguno recibe tu nombre ni tu historial. Como en cualquier conexión a internet,
todos ven tu dirección IP.

| Servicio | Cuándo | Qué recibe |
|---|---|---|
| **YouTube y YouTube Music** | Al buscar, abrir Inicio o Explorar, escuchar o ver algo sin descargar, descargar, leer comentarios y cargar fotos; también de fondo, para armar la página del Grimorio y adelantar la siguiente canción | Lo que buscas y el ID de lo que pides. No usa tu cuenta de Google. |
| **LRCLIB** (lrclib.net) | Al abrir la letra de una canción que aún no está guardada | Título, artista y, a veces, álbum y duración. Si no la tiene, se busca en YouTube Music. |
| **MusicBrainz** (musicbrainz.org) | De fondo, poco a poco, unos segundos después de abrir Foster | Nombres de artistas, para saber sus géneros. |
| **Radio Browser** | Al buscar o ver radios | El género o nombre que buscas. La radio que escuchas recibe tu conexión desde su propio servidor. |
| **Apple Music** (feed público) | Al abrir Explorar, como mucho cada 6 horas | Solo el pedido de la lista del Top México; nada tuyo. |
| **Shazam** | Cuando usas "¿Qué suena?"; y para el Top México solo si Apple Music no responde (ahí recibe solo el pedido de la lista) | Una huella de unos segundos de lo que escucha el micrófono, **no la grabación**. Como ubicación se manda siempre la misma (Ciudad de México), no la tuya. |
| **Página de Foster** (Cloudflare) | Al compartir, abrir un link de Foster o mandar un reporte | Ver abajo. |
| **Recortador de Foster** (Cloudflare) | Con el internet disponible, cuando una portada se va a ver con la persona separada del fondo (la letra Detrás, un movimiento) | La dirección de la portada o, si la canción es un archivo tuyo, la portada que trae dentro. Nunca una foto que hayas puesto tú. Ver abajo. |
| **GitHub** | Una vez al día, y cuando buscas actualización | Pregunta si hay versión nueva y de ahí se baja. También el archivo con las portadas hechas a mano, el mismo para todos. |
| **Las páginas de los logos de radios** | Al ver radios | La petición de la imagen. |

### Compartir

- **Una canción**: el título y el artista van **dentro del link** que mandas. La página solo los muestra a quien lo abre.
- **Una playlist**: su nombre y sus canciones (título, artista, duración y el ID de YouTube de cada una) se guardan en la
  página para que el link funcione.
- **"Oculta"**: el link no dice qué canción es hasta que la otra persona la escucha.
- Si algo falla, siempre puedes compartir solo el nombre, sin link.

### Recortar portadas

Un recortador en internet separa a quien sale en la portada mucho mejor que el celular. Recibe solo la imagen, no de qué
canción es ni quién la pide. De una portada de internet guarda el recorte, para no repetirlo; la que viene dentro de tus
archivos la recorta y la olvida. Se apaga en **Ajustes → Privacidad → «Recortar portadas en internet»**, y entonces las
recorta tu celular y no sale ninguna.

### Reportes de fallos

Solo se mandan **si tú los mandas**. Antes de mandarlo ves todo el reporte y puedes cambiar el mensaje. Un reporte lleva:

- qué falló, la canción (si fue con una) y tu mensaje;
- la versión de Foster, la versión de Android y el modelo del celular;
- los detalles técnicos, **solo si los marcas**.

Llegan a una lista privada de GitHub que solo lee quien hace Foster. Para evitar abusos, la página cuenta cuántos
reportes llegan de cada red usando una versión revuelta de la dirección IP, que se borra a los 2 días.

**"Si Foster se cierra solo → Mandar reporte solo"** viene **apagado**. Si lo enciendes, al volver a abrir Foster después
de un cierre se manda el reporte de ese cierre sin preguntarte.

## Respaldos

- **Respaldo de Foster**: tus playlists y favoritas se guardan en `Documentos/Foster` de tu celular, para recuperarlas si
  reinstalas. No sale de tu celular salvo que tú lo copies.
- **Respaldo de Android**: si tienes activado el respaldo de tu celular, Android puede guardar los datos de Foster en tu
  propia cuenta de Google. Foster deja fuera de ese respaldo las letras guardadas, los géneros y los datos de reportes.

## Permisos

| Permiso | Para qué |
|---|---|
| Música y audio | Leer tu música del celular |
| Micrófono | "¿Qué suena?" y dictarle a Rolo; solo mientras los usas |
| Notificaciones | Los controles de la música y el avance de las descargas |
| Instalar apps | Instalar las actualizaciones de Foster |
| Modificar ajustes del sistema | Poner una canción como tono, solo si tú lo pides |
| Internet, estado de la red, servicios en primer plano, mantener activo | Sonar y descargar aunque la pantalla esté apagada |

## Borrar tus datos

Todo lo de Foster se borra al desinstalarlo o con Ajustes de Android → Apps → Foster → Borrar datos. El respaldo de
`Documentos/Foster` se queda hasta que lo borres tú. Las letras guardadas y la caché también se pueden borrar desde
Ajustes de Foster.
