# Foster — guía técnica

Reproductor de música para Android (Kotlin + Jetpack Compose, minSdk 26, Media3). Antes se llamaba Ónix: el paquete
interno sigue siendo `dev.moros.onix` y muchos nombres del código empiezan con `Onix` para que la app se instale encima
de la anterior sin perder datos. **No cambiar** el `applicationId`, los nombres de SharedPreferences ni los archivos
guardados: se perderían los datos de quien actualiza.

## Cómo se trabaja
- Commits y PR sin firma de Claude: sin `Co-Authored-By`, sin `Claude-Session` y sin "Generated with Claude Code"
  (`.claude/settings.json`). El autor es la cuenta del repo; en una sesión en la nube, antes del primer commit:
  `git config user.name Moros && git config user.email 354258917+MorosDev@users.noreply.github.com`.
- Se escribe en español (código, comentarios, textos de la app y commits).
- Antes de cambios grandes o dudosos: dar opinión y esperar el OK.
- Medidas en múltiplos de 8 dp; margen de 16 dp.
- Los comentarios explican POR QUÉ el código es así. La historia de cada decisión vive en git, no en comentarios
  (sin nombres, fechas ni números de versión).

## Compilar
- Local: `gradle assembleDebug testDebugUnitTest` (JDK 17, SDK de Android 35).
- GitHub Actions (`.github/workflows/build.yml`), al hacer push:
  - `main` → APK firmada en los Releases de este repo (`Foster-<versión>-build<n>.apk`). De ahí la toma el
    actualizador de la app (`Actualizaciones.REPO`).
  - `lab` → Foster Lab (`dev.moros.onix.lab`), que se publica en los Releases de un repo privado.
  - Una rama nueva sin cambios no dispara el workflow: arrancarlo a mano (workflow_dispatch) sobre esa rama.
  - El número de build es 300 + la corrida (Lab: 1400 + la corrida) y va igual en el versionCode, el tag y el nombre
    de la APK: el actualizador los compara.
- Secretos: `FOSTER_KEYSTORE_B64` y `FOSTER_KEYSTORE_PASSWORD` (llave de firma, alias `onix`) y `FOSTER_PRIVADO` (trae las
  fotos de fondo y publica Foster Lab). La llave **nunca** va en el repo.
- Las fotos de fondo (`res/drawable-nodpi`: `bienvenida_*`, `grimorio_*`) no están en el repo: el workflow
  las trae al compilar sin pisar las que ya estén. El código las busca por nombre (`ImagenOpcional`, `ArteGrimorio`) y
  sin ellas usa fondos de reserva.

## En cada versión
Subir `versionName` en `app/build.gradle.kts` y `VERSION_ONIX` en `ui/AjustesScreen.kt`, y agregar arriba en
`CAMBIOS.md` una sección `## <versión> — <fecha>` con viñetas para quien usa la app (sin nombres de código). El
workflow la usa como descripción del Release.

## Arquitectura
- `theme/`: un tema (`OnixTheme`) es una ficha: diez papeles de color y su carácter (cómo separa las tarjetas, cuánta luz y
  cuánto grano). De ahí salen `Onix.inicio`, `Onix.biblioteca` y `Onix.reproductor` (`Estilo*.kt`): un tema nuevo es llenar
  la ficha en `BuiltInThemes`. Las pantallas piden un papel, nunca un color (`ColoresAManoTest` los cuenta y `TemasSeLeenTest`
  mide que las letras se lean); una tarjeta se pinta con `Modifier.tarjeta`. `ResolvedTheme.base` es el tema de la app;
  Rolo y el Grimorio lo cambian por `CARBON` porque son oscuros siempre (con `IconosDelSistemaClaros`).
- Lo de la canción que suena va oscuro aunque la app sea clara: el reproductor (`ConEstiloDeReproductor`; el único claro es Galería, `BaseDeTema.papel`), la barra y
  la mini (`paraLaCancion`) y las hojas que se abren encima (`HojasOscuras`, que lee `Onix.hoja`). `LuzDePortada.kt` hace las cuentas de la luz sin Compose y
  `FondoPortada.kt` las vuelve imagen: `fondoDe` le pone al fondo del reproductor un mínimo de luz (con una portada casi negra también sale un halo y se marca su
  orilla) y `luzClara` es la portada como luz sobre una pantalla clara (Inicio, Explorar y playlists). Una pantalla con esa luz detrás usa `sobreLuzClara`, que marca más lo tenue.
- `Diseno` (`theme/Diseno.kt`) dice quién dibuja la app: Foster, o un tema con todo puesto (por ahora
  Disco). Disco no tiene colores fijos: `temaDisco(color)` llena la ficha con la portada que suena y `rememberTemaDisco` la
  pone en toda la app (en una mezcla, desde el golpe de la que entra). Su letra manda sobre la de la persona (`LetraFoster.elegidas`; lo
  suyo sigue en `propias`). Su reproductor es `EscenaDisco`, que va dentro de `ReproductorOnix`: la cola, la letra, los avisos y el botón de
  atrás son los de siempre. `MedidasDisco` calcula dónde cae la aguja.
  Su Inicio es `ui/InicioDisco.kt` (`FundasParaTi`, `MixesEn45`, `FilaAMedias`): son piezas dentro de `InicioOnix`, que decide el orden y de dónde
  salen los datos; `FundaChica` toma el lugar de las tarjetas cuadradas. `Vinilos.kt` tiene el disco y la funda que comparten el reproductor, la barra y
  el Inicio. La lupa abre Explorar en su buscador con `PedidoExplorar`.
  Su Biblioteca es `ui/BibliotecaDisco.kt`: `LibraryScreen` sigue siendo la dueña de los datos, y cada `Separador` es uno de sus filtros de siempre.
  La caja (`CajaDeDiscos`) se dibuja toda a partir de un solo número, `EstadoCaja.pos`.
  Su Explorar es `ui/ExplorarDisco.kt` (`ParedDeFundas`, `GenerosEn45`, `MomentoEnFunda`): son piezas dentro de `DescubrirScreen`, que sigue siendo la dueña
  de los datos. Las portadas de las listas que comparten los dos diseños piden su esquina a `formaPortada`.
  Su barra es `PildoraDisco` + `DiscoDeAbajo` (`ui/BarraDisco.kt`), que reemplaza a la mini y a `BarraDeAbajo`: el disco vive en una capa de toda la
  pantalla aunque esté en su lugar (`LugarDelDisco`, `DisenoElegido.discoSuelto`). `FundidoDeTema` cambia el color de toda la app con una foto que
  se desvanece, no animando los colores.
- Escoger tema: `ui/Vestidor.kt` es Ajustes → Apariencia. Un `Atuendo` es un tema con su color (lo que se pone y a lo que se regresa). Cada tema trae sus opciones
  (`OpcionesDelTema`), así que ninguna sale apagada. Un tema nuevo necesita su `presentacion`, sus fotos (`pantallasDe`: el reproductor primero y el Inicio segundo, que es a donde
  crece el teléfono) y entrar en `Diseno.disponibles`. Las fotos son `res/drawable-nodpi/tema_*.webp`: la app de verdad con canciones y portadas inventadas, porque el repo es público;
  si cambia mucho una pantalla, hay que rehacerlas. El cambio va dentro de `CambioDeTema.deGolpe`, que toma la foto antes de cambiar.
- La barra de abajo (`ui/BarraDeAbajo.kt`, elegida en `BarraElegida`): abiertos, todos los estilos dejan la mini en el mismo
  lugar (`ALTO_BARRA_PESTANAS`), y de ahí salen el aire de las listas, el lugar de la mini suelta y a dónde regresa el
  reproductor. La Cápsula además se encoge al bajar (`EncogeBarra`, que escucha el scroll de todo lo que está en las pestañas) y
  se abre sola al cambiar de pantalla: el aire de las listas no cambia, para que no brinquen.
- `data/`: biblioteca (`MusicLibrary`, MediaStore), `LibraryPrefs`, `PlaylistStore`, `PlayLog` (escuchas),
  `Gusto`/`Nucleos`/`Aciertos` (recomendaciones), `Letras` (LRCLIB → InnerTube), `Compartir`, `Descargas`, `Avisos`,
  `Reportes`, `Servicios` (a qué se conecta la app). Lo que la app promete "cada día" se fija con `DelDia` (el día empieza a
  las 5); `OrigenCola` recuerda de qué lista viene la cola aunque se cierre la pantalla, y `suelta` es la canción que se puso sin tocar la cola (aunque también sea de esa lista, no suena desde
  ahí): preguntarle con `de(cancion)`. Cada `Escucha` guarda en `lista` de cuál salió; «dónde ibas» en una playlist se saca con `UltimasEscuchas.en`, nunca con la última vez que sonó de donde
  fuera. La que suena se aparta cada 10 s (`PlayLog.apartar`) porque Android puede cerrar la app sin avisar; al arrancar se recupera. El historial es `ui/Historial.kt`, un `Filtro` de la Biblioteca.
- Portadas propias: siempre hay una foto fija (`filesDir/portadas/`; la de una canción la apunta `Metadatos`, también con el ID de las de internet) y, si se mueve,
  `PortadasVivas` anota por el nombre de esa foto qué GIF o video va encima. `PrepararPortada` lee lo escogido y lo corta (el video con Transformer);
  `EditorPortada` es la página y `MovimientoDePortada` lo que se mueve. Solo se mueve en el reproductor y donde `LocalAlFrente` es true (la carta de
  enfrente de una playlist): en listas, mini y notificación va la foto. La portada propia NO se pone como dirección en la cola: `PortadaPropiaPrimero` se la da
  a la notificación.
- Escenas y movimientos de portada (Android 13+): `DibujosDePortada` son los programas (AGSL, uno por entrada de `Escena` o `Movimiento`), `Pincel` los arma y
  `DibujoVivo` los mueve con menos puntos de los que ocupan. Se anotan en `Viva.dibujo`; una escena guarda además su foto fija (`fotoDeEscena`, que pasa por la
  tarjeta gráfica). Dentro de un programa van `ex`/`pw`/`cua` en vez de `exp`/`pow` (dan manchas negras), y los valores se le pasan en arreglo. Cambiarle la clave a uno
  deja sin él a quien ya lo puso. El golpe sale de `RitmoDeCancion`, que cuenta desde los golpes que guarda la `FichaDj`; si no hay ficha, `rememberGolpe` pide oírla.
- Inicios de Foster: `InicioElegido` dice cuál (`CaraInicio`), con el orden de sus secciones (`SeccionInicio`; `IniciosFosterTest` cuida que no falte ninguna). `InicioOnix`
  sigue siendo la dueña de los datos y de la lista; cada cara dibuja lo de arriba (`CabezaDeInicio`), lo de atrás (`FondoDeInicio`, fuera de la lista: no se va al bajar) y las
  cuatro secciones que cambian de forma (`PiezasDeInicios.kt`: accesos, mixes, «Hace un año» y artistas). Las demás son las mismas y siguen el molde (`LocalMoldeInicio`:
  orilla y esquinas). `DeHoy` es «Para ti, hoy» para la cabeza y el fondo a la vez; el Grimorio es la primera. Donde el fondo lo pone la portada, sus puntos pasan por `aLaLuz` (un tope de
  luz) y el tema por `sobreLaLuz` (tarjetas = velo): lo que necesite un fondo de verdad usa `LocalTemaSinVelo`. `DISCO` es la
  cara del tema Disco: no se escoge (`deFoster` son las que sí). Una cara nueva entra en `CaraInicio`,
  `CabezaDeInicio`, `FondoDeInicio`, `moldeDe` y los `when` de `PiezasDeInicios`; en Ajustes sale sola, dibujada con `LoDelInicio` (lo último que enseñó el Inicio).
- Los cinco Inicios con escenario (Rendijas, que es el de fábrica, Al frente, El grupo, Se asoma y Mazo) están en `EscenariosDeInicio.kt`: `Escenario` es el armazón y cada uno dibuja lo suyo encima. Llevan la misma hoja que el
  Tocadiscos (`CaraInicio.conHoja`) con los tonos encendidos (`tintasDeInicio(viva = true)`, del color que da `colorVivo`: por el que se recuerda una portada, no el que más ocupa). Todas las cuentas (qué tan
  ancha va cada tira, dónde se para cada figura, de qué tamaño va un título) son funciones sin Android en `CuentasDeEscenarios.kt`, con sus pruebas en `EscenariosDeInicioTest`. Un título se mide con la letra de verdad
  (`Regla`) y a la escala del celular, para que nunca se corte ni se encime. Lo que se mueve al deslizar se lee al dibujar (`h.lugar(i)`), no al componer.
- Lo que cambia solo en el Inicio (`InicioDeHoy.kt` lo dibuja): `VersoDeHoy` y `ParejaDeHoy` escogen una vez al día y `DiscoDeLaSemana` cada lunes; lo escogido se guarda y pedirlo otra vez no hace nada. Las reglas van aparte y sin Android
  (`CuentasDeVerso`, `CuentasDePareja`, `CuentasDeDisco`, `sorpresaDe`). El verso sale de las letras que ya están en el celular; la pareja, de las `FichaDj` que ya se midieron (no mide nada), y por eso puede no haber. Se leen con `rememberAlEntrar`, para que nada
  brinque mientras se ve. «Mézclalas» usa `LocalAutomixDelDj`: Automix solo para esa cola. Las `PORQUE` son una por artista y van separadas; en las caras con hoja el subtítulo no sale, así que lo que haya que decir va dentro de la pieza.
- Figuras de esos Inicios: `FigurasDeHoy` las saca de `Recortes` y `FiguraLimpia.sirve` decide si se pueden parar solas: que el recorte sea bueno no basta (un marco, un collage o un letrero están bien recortados y
  se ven mal). Si no sirve, o mientras no hay internet, va la portada completa: ningún Inicio depende de que haya figura.
- Detrás de lo de hoy, en todas las caras con hoja, va la portada de enfrente desenfocada (`PortadasDetras`: la misma imagen que detrás de las cartas de Explorar); en el Grimorio es la foto de su artista. Sobre ella solo van las tintas de la
  hoja, que salen del mismo color (`colorVivo`) para que no se contradigan.
- Las pantallas sin portada detrás (Biblioteca, Ajustes, Perfil, estadísticas) usan `FondoDeFoster.kt`: el color solo hasta arriba y de ahí se deshace en el fondo del tema (`fondoDeFoster`). Una barra que se pega arriba pinta su mismo pedazo con
  `fondoBib` (`LuzDeArriba` dice qué hay detrás y dónde). En Disco no sale: ahí el color lo pone la portada.
- La Biblioteca se ve en renglones o en fotos por sección (`BibliotecaEnFotos.kt`): lo recuerda `LibraryScreen` en `vistas_biblioteca`, con una clave por `seccion`. Las fotos van dentro de la misma lista (`enFotos`), no en una cuadrícula aparte: así los
  filtros, el orden y los tramos no se repiten. Una sección nueva pasa por `ponElementos`, `ponArtistas` o `ponCanciones`.
- El Tocadiscos toma su color del disco de enfrente: `tintasDeInicio` saca de su portada los de la cabeza, la hoja, las tarjetas y los botones, siempre con la misma luz para
  que se lea (`TemasSeLeenTest`); una portada sin color y el Grimorio dan `VINO_DE_FOSTER`. `HojaDeInicio` guarda los de cada disco y los mezcla al deslizar; se leen al dibujar (`pintada`), no al
  componer. Al bajar, el color de la portada se pierde poco a poco hacia el vino (`sePierde`, por secciones); el botón de Rolo es vino siempre. Quien vaya sobre la hoja usa `tarjetaDeInicio`: en las demás caras es la tarjeta del tema. Sus piezas están en `PiezasTocadiscos.kt`; `MixEnCuadro` hace la portada de cada mix con las de sus
  canciones. `TuSemana.kt` tiene la semana y el mes de todas las caras, y `tramoDe` sus cuentas.
- Explorar usa la misma hoja (`HojaDeExplorar.kt`): `ConHojaDeExplorar` la pone alrededor de `DescubrirScreen` (en Disco no hace nada), siempre en vino. Detrás de las cartas va la portada de enfrente ya desenfocada (`rememberFondoDeCartas`: en un
  tema oscuro es la del reproductor; en uno claro, `luzClara`), hecha una vez y no en vivo, para que bajar no cueste. `HojaALaVista` dice qué hoja se está viendo, para que la lista se apague con su color detrás de la barra de abajo. Todo va dentro de `ConVelo`: las tarjetas son un velo, y `OnixSheet` regresa sola al tema de verdad (`LocalTemaSinVelo`). Una lista larga va en `tarjetaDeInicio` del ancho de `anchoDeTarjeta`; junto a una foto, `fondoDeFoto`.
- Mixes: `AparienciaMix` guarda dos cosas aparte. Por fuera (`EstiloMixFuera`, solo en Foster): `MixesDe` dibuja los de la cara del Inicio o, si la persona escogió otro, `MixesPorFuera`, que
  recibe todo en `MixesAfuera`. Por dentro (`EstiloMix`, con cualquier tema): `MixPorDentro` es el dueño de qué suena y de las acciones; los cinco primeros los dibuja él y los de
  `enEscena` van en `EscenasDeMix.kt` con `DatosMix`. Esas escenas usan `DeHoy` con las canciones del mix en lugar de «Para ti, hoy» (en Foto completa, con los mixes: deslizar abre el
  de al lado y para `OnixApp` sigue siendo la misma pantalla). Con el aleatorio puesto, tocar una canción brinca dentro de la cola (`onSaltar`): volver a mandarla lo quitaría. Un estilo
  nuevo entra en su enum y en su `when`; en Ajustes sale solo (`MuestrasMixes.kt`).
- Reproductores de Foster: `ReproductorElegido` dice cuál (`EstiloRepro`). El Clásico es `Contenido` (`ReproductorNuevo.kt`); los otros son escenas de
  `ui/ReproductoresFoster.kt` que reciben lo mismo en `DatosRepro`. Todos viven dentro de `ReproductorOnix`, la dueña de la cola, la letra y el botón de atrás; con el
  videoclip puesto siempre es el Clásico. `Acomodo` reparte el alto de abajo hacia arriba (la foto toma lo que quede) y `Tira` dibuja las portadas: con dedo, al
  cambiar de canción y en una mezcla, según `corrida`. Los gestos salen de `rememberGestosPortada`, uno solo por pantalla: la canción se pide al soltar, no al acabar la animación
  (otra deslizada la cortaría y se perdería el cambio), y `corrida` se cuenta desde la canción que ya está en medio. Galería es clara en cualquier tema:
  `baseDeGaleria` llena sus colores con la portada. Un diseño nuevo entra en `EstiloRepro`, en `EscenaFoster` y `FondoDeEscena`, en `pasoDe` y en `Croquis` (su dibujito
  del ⋮); en Ajustes sale solo, porque `ReproductorDeMuestra` dibuja el de verdad en chico. Los botones van en `Fila`, que se desliza: ninguno se queda
  sin lugar. Lo que un diseño no enseñe va en `accionesDeMas`. En el ⋮ solo salen los marcados en `AccesosRapidos` (y el que está puesto); un diseño o una letra nueva nace solo en Ajustes. `FilaDeAccesos` termina en
  «Ver más», que abre su página con `PedidoAjustes` y al salir regresa al reproductor.
- Letra del reproductor: `EstiloLetraRepro`. Las de siempre (`deSiempre`) son listas dentro del Clásico; las de escena (`deEscena`: Detrás, Vaho, Retrato y Acordeón) tapan el
  reproductor completo, con cualquier diseño y con Disco, y viven en `LetraEnEscena`, que pone los controles, la hoja del ⋮ y la portada con sus colores. Cada una es una `EscenaDeLetra`
  que pinta en un Canvas de Android con `DatosDeEscena` y no sabe nada de Compose: por eso la misma sale en chico en Ajustes y en el ⋮ (`MuestrasLetra.kt`). `versosVivos` le pone hora a
  cada palabra aunque la letra solo traiga la del verso, y `RelojDeLetra` dice en qué milisegundo va. `coloresDeLetra` saca los colores de la portada y les cambia la luz hasta que el verso se
  lea (`ColoresDeLetraTest`). `prepara` hace lo pesado fuera del hilo principal; en `pinta` no se crean imágenes. Una letra nueva entra en `EstiloLetraRepro` y en `EstiloLetraRepro.escena`.
  Entran saliendo de la portada y salen al revés (`EntradaDeLetra.kt`): cada diseño anota dónde está la suya con `marcoDePortada`, un solo número (`k`, 0 a 1) lleva la
  entrada y cada escena reparte ese tiempo a su modo en `dibuja`. De camino no se toca. Arrastrar solo lee (`mira`, `lee`); la canción se mueve si se toca un verso (`toca` regresa a
  qué milisegundo) y `sigue` regresa a ir con ella. Una escena donde el dedo sirve para otra cosa pide las rayitas (`conRayitas`).
- Portada en capas: `CapasDePortada` separa a la persona (con la orilla sin el color del fondo), lo de atrás con su hueco rellenado y a qué distancia queda la silueta; `CuentasDeCapas` lo
  hace sin Android. Los `Movimiento` que son `CON_FIGURA` definen `vec4 ver(vec2 u)` y leen `tras`, `quien` y `lejos` (`CABEZA_DE_FIGURA`); los `TAMBIEN_ATRAS` se pueden poner nada más en lo de
  atrás (`Dibujo.atras`). `Papel` decide qué se dibuja de verdad según lo que haya: sin recorte, Respira; sin marco del que salir, Profundidad. Un lugar donde la portada es un cuadro con
  orillas pasa su `MarcoSuelto`, y mientras `fuera` pase de 0 no dibuja ni la foto quieta (`bajoElMarco`) ni su orilla: el cuadro ya es más chico y se verían por detrás.
- Brillos (`Movimiento.BRILLOS`, tipo `CON_BRILLO`): `BrillosElegidos` guarda un interruptor para todas las portadas y qué cosas brillan (`Brillo`). En una portada solo se anota lo que sea distinto a eso
  (`paraGuardar`; `QUIETA` = la dejaron sin movimiento a propósito). `BrillosDePortada` busca una vez por portada qué brilla y lo guarda; `CuentasDeBrillos` hace las cuentas sin Android. El modelo de letras
  (`letras.tflite`) solo dice por dónde va cada renglón: `separar` decide qué es letra por sus dos colores, y lo dudoso se deja fuera. Se ve también la portada en chico porque de cerca no reconoce
  los títulos enormes. Los lentes se buscan de cerca: `CuentasDeCaras` da los cuadros con piel de cara, `caras.tflite` pone los ojos y ahí se vuelve a correr el modelo de personas; se notan en los ojos y, los
  delgados, en lo que los une encima de la nariz. Un foco es claro en medio y se apaga parejo hacia afuera; un reflejo es algo fino y claro. El programa lee dos imágenes con números, no colores
  (`CABEZA_DE_BRILLO`): sus tamaños van escritos ahí y los cuida `DibujosDePortadaTest`. `Dibujo.mece` = las letras también se mueven. Al cambiar qué se busca, cambiar el número de `carpeta`.
- Portadas hechas a mano: `assets/portadas/hechas.json` trae una `RecetaDePortada` por disco y es PURO DATO, nunca código ni la imagen: `zonas` (qué pedazos tiene la portada: figuras, colores, lo que se quita) y `piezas` (qué hace
  cada uno: `TipoPieza`). `ZonasDePortada` saca los pedazos de la portada que ya está en el celular (y rellena el hueco de lo que se despega), `programaDePiezas` arma el AGSL con piezas fijas de la app y solo mete números. La portada se
  reconoce por su `firma` (`FirmaDePortada`: 8 × 8 colores), así vale para cualquier canción del disco. Orden: lo que puso la persona, la hecha a mano, los Brillos. En una canción solo se anota (`a-mano:<clave>`) lo que sea distinto a eso.
  Para agregar una: su renglón en el JSON y subirle `version` (si el commit no trae nada más, con `[skip ci]`: no hay que compilar); la app baja la copia nueva una vez al día de su propia rama (`HechasAMano.buscarNuevas`), sin actualizarse. Una pieza nueva sí pide versión: subir `RecetaDePortada.MOTOR` y
  ponerle ese `motor` a las recetas que la usen. `HechasAManoTest` revisa que todas se entiendan. En fotos de personas no se mueven ojos ni boca.
  Los estilos que cambian la portada completa están en `PiezasDeEstilo.kt`: `camara` con sus `capa` (cada zona a su distancia), `papel` (dobleces, sombra y canto; su sombra se despeja, no se busca), `escribe` (los `trazos` de la receta; `Escritura`
  saca a qué hora aparece cada punto y dónde va la pluma, y solo se escribe la primera vez del día: `HechasAMano.tocaEscribir`) y la caricatura (`cuadros` = dibujos por segundo; `calca`, `aplasta`, `bisagra`…). El programa solo trae las funciones que
  esa receta usa. Lo que una canción guardó gana, menos unos Brillos de antes de que la portada trajera la suya (`Viva.cede`; `Dibujo.adrede` = los escogieron sabiéndolo). La copia de internet y la descargada guardan cada quien lo suyo.
- Compartir versos: se entra dejando presionado un verso (`LocalAlDejarVerso`; en las letras de escena lo dice `versoAhi`) o por la hoja de compartir. `VersosEscogidos` hace las cuentas sin Compose: cuáles
  (`alTocar`), qué pedazo de canción es (`toma`) y cómo se acomodan las palabras. Cada `EstiloVersos` es una `HojaDeVersos` (`EstilosDeVersos.kt`) que se pinta en un Canvas de Android de 360×640 para un momento `ms`: el
  mismo dibujo es la vista, la miniatura, la imagen y cada cuadro del video. La imagen es la hoja al final de su pedazo. `HacerVersos` hace los archivos (el video con Transformer) y `SonidoDeVersos` es el
  reproductor de la vista, aparte del de la app: su posición es el reloj de la hoja. Los dos leen el audio con `HacerVersos.medios`, que cae en el momento exacto también en un mp3 de calidad variable. Un estilo nuevo entra en
  `EstiloVersos` con su clave, que se guarda.
- `RecorteEnLetra`: en la letra Detrás, la persona recortada o la portada completa; lo de una canción le gana a lo de todas. Completa no pide ningún recorte.
- Recorte en internet: `RecorteDeInternet` le pide la silueta al recortador (`recorte/` en el repo de la página, un Worker de Cloudflare) y `SiluetaDeInternet` decide si se usa. Es una mejora, nunca un requisito: lo del
  celular se hace igual y se guarda como pendiente hasta que llegue; quien ya lo está enseñando espera con `mejora` y lo cambia. Solo sale la portada original (`Recortes.origen`, null si la persona puso la suya); la imagen se lee ahí mismo del archivo, no se recibe de
  quien la enseña. Que la silueta venga del servidor no basta: a veces deja fuera a la persona y se queda con un objeto, por eso se compara con el modelo de personas.
- Recorte de personas: `Recortes` saca a quien sale en una portada con dos modelos chicos (`assets/recorte/`, con LiteRT) y `MascaraDeRecorte` hace las cuentas sin Android. Se hace una
  vez por portada, por adelantado con la que sigue, y se guarda (también que no había a quién). Regresa null si no quedaría bien (`lugar`): quien lo use necesita su versión sin
  recorte. `de` es para ponerla sola delante de unas letras y `figura` para encima de su propia portada, que acepta más (`LugarDeFigura.delante`). Lo que decide es qué tan limpia sale la orilla: mientras menos coinciden los dos modelos (`acuerdo`), más limpia tiene que estar. No usar `acuerdo` solo como freno: tira la mitad de las buenas (sombreros, pelo, dibujos).
  Si la foto corta la cabeza, arriba se desvanece (`cortada`). Si como sale no sirve, se quita lo que no es gente (`soloPersonas`) y se revisa a cada quien. Antes de juntar los dos modelos, `LimpiezaDeRecorte` le quita a cada uno lo que se equivoca solo: ropa del color del fondo que el de personas se imagina y títulos que apenas rozan a quien canta. Al cambiar la regla, cambiar el número de `carpeta`: si no,
  las dadas por perdidas nunca se vuelven a ver. Medir los cambios con cientos de portadas, no con diez. El motor solo corre en un celular: en las pruebas se mide lo demás, y lo que pasó de verdad se lee en el diagnóstico de Lab.
- Título impreso encima de la persona: al ponerla sola quedaría a la mitad. `SinTitulo` lo revisa una vez por recorte (en `Recortes.de` y `delServidor`, no en `figura`: encima de su propia portada el título sigue entero) y `CuentasDeTitulo` decide sin
  Android: no estorba (cabe entero, o pasa por detrás), se quita limpio, o esa portada va completa. Con la duda, completa: nunca se rellena una cara, ni una franja, ni un hueco tan hondo que quede mancha. Son pocas las que salen limpias y está
  bien así. Lo guardado va en `sin-titulo-N`: subir el número al cambiar la regla.
- Fondo propio del reproductor: `FondosPropios` guarda uno para todas y los de cada canción (`RegistroFondos`: el suyo le gana; uno vacío = «el de siempre» dicho a
  propósito). `FondoDelReproductor` lo pinta con su velo y `EditorFondo` es la pestaña «Fondo» de `EditorPortada`. Los colores de una escena no se guardan: salen de la
  canción que suena. En los diseños `sobreFoto` no se ve: la portada va en su lugar. Con un fondo propio el reproductor va oscuro en cualquier tema, y si la portada se mueve el fondo se queda quieto (`conPortada`).
- Internet: datos con InnerTube → NewPipe → yt-dlp; links de audio/video con la cadena de `Enlaces` (cliente propio
  `ClienteYt` → NewPipe → yt-dlp). Todo lo de YouTube pasa por `NewPipeYt.Red.execute`; `ContadorYt` cuenta y frena lo
  de fondo. En la página de un álbum o sencillo las canciones no traen artista (es el de arriba, `conElArtistaDe`) y sí cuántas veces se han oído: `esCifra` lo reconoce,
  un artista guardado se lee con `NombreDeArtista` (una cifra = no se sabe) y `ArtistasPerdidos` busca de fondo los que falten. `NewPipeYt.kt` y `YtDlp.kt` son los únicos lugares que usan esas bibliotecas.
- `playback/`: `PlaybackService` (MediaSessionService), `OnixPlayer` (controlador para la UI), `Continuacion`, `Dj`.
- Automix: `RejillaAutomix` (tempo, fase y dibujo del compás) y `PuntosDj` (dónde salir y dónde entrar: por la letra con tiempos o, si no
  hay, por el audio) → `planearDj` (`PlanDj`: qué pase y en qué golpe) →
  `Automix.mezclar` (arranque y `CorrectorDj`) y `MezcladorDj` (volumen, graves y filtro dentro del audio, con la
  hora que da `SalidaConReloj`). Para alargar, `LazosDj` escoge un compás sin voz y `TejedorDj` lo cose; suena como `CapaDj`
  DENTRO del audio de la otra canción (no en su reproductor: la barra, la letra y la cola no se enteran). `EleccionDj` decide qué tanto se
  luce el cambio (`TrucoDj`: discreta, larga o con subida) según qué tanto se parecen: `TimbreAutomix`, el dibujo del compás y las
  etiquetas del artista. En pantalla: `EscenaCruce` (ui) calcula las portadas, la luz y el brillo
  a partir del plan y de `EstadoAutomix.reloj`. `AnalisisGuardado` evita analizar dos veces la misma canción: subir su
  `VERSION` al cambiar lo que se mide. De ahí sale la `FichaDj` de cada canción (tempo, golpe, tono y fuerza de sus dos orillas),
  `OrdenDj` acomoda una lista con ellas y `AnalistaDj` las completa mientras el celular carga (`AprendizDj` hace una
  oída rápida cuando la piden). El Modo DJ (`UnirDj`, `ui/ModoDjPlaylist.kt`) entra por la puerta de la
  ruleta (`MezclasPlaylist` y `ORDEN_RULETA`): cambia la cola, nunca la playlist. Si no hay plan, queda el fundido de `FundidoAutomix`/`MezclaDjAutomix`.
- Pasar inteligente (ajuste `pasar` de `EstadoAutomix`, apagado de fábrica): `Automix.pasar` recibe el «siguiente» y lo vuelve una mezcla. `SaltoDj.planear` arma un
  `PlanDj` con `toqueMs` (= la pasaste tú) y de ahí en adelante es una mezcla normal; de dónde entra la nueva no depende de cuándo termine de cargar, así se prepara mientras se
  decide el golpe. Un salto pedido nunca se pierde: lo que en una mezcla del final sería `cancelar`, aquí es `dejar`, que cambia la canción como siempre. La app lo pide con el
  comando `PASAR`; la notificación y los audífonos llegan por `onPlayerCommandRequest`, que rechaza el «siguiente» normal si ya lo atendió. Se entrega como SEEK y no como AUTO:
  para `Gusto` es una brincada. `adelantarSalto` va midiendo a la que suena y a la que sigue; sin ritmo de las dos sale un relevo corto. La animación es `escenaDeSalto`
  (`ui/EscenaSalto.kt`), que entra por `escenaDe`: mientras carga solo depende de lo que lleva desde el toque, porque el plan definitivo llega después.
- `juego/` es «Adivina la canción». `CuentasDelJuego` tiene las reglas sin Android (qué se pregunta, entre cuáles se escoge, puntos, racha) y `Juego` lo guardado y de dónde salen las canciones: la de hoy se arma una vez al día con
  lo tuyo, y las demás con un modo (`tuya`, `artista:Nombre`, `epoca:80`, `mexico`). `SonidoDelJuego` es un reproductor aparte del de la app: no toca la cola ni cuenta como escucha, y `PedazoExacto` hace que un segundo sea un segundo (se
  brinca el silencio del principio y corta dentro del audio, no con un reloj). Una canción que no se pueda oír se cambia por una de `reserva`. Nada debe dar pistas antes de contestar: ni la portada, ni su color, ni lo que lee TalkBack.
  `JuegoScreen` es la pantalla y `EntradasDelJuego` lo que sale en el Inicio (`SeccionInicio.JUEGO`) y en Explorar.
- `grimorio/` y `aniversario/`: secciones con estilo propio. El Grimorio es una rueda: `GrimorioScreen` es el armazón (sección, página abierta, su
  cápsula de abajo), `Rueda` el gesto y los ángulos (sirve igual para días y sellos), `HoyEnLaRueda`, `PaginaDelDia` y `SeccionesDelGrimorio` las
  pantallas, y `PiezasGrimorio` lo que comparten (lacre, tachón, aros). Los aros se dibujan en una caja de 344 unidades y, para girar, solo gira
  su capa. `Grabados` convierte las fotos en grabado una vez y las guarda en caché. Colores: `TintasGrimorio` (pantallas) y `ColoresGrimorio`
  (su reproductor y la página guardada en la Biblioteca).
- `ui/`: `OnixApp` (raíz: estado global, navegación, diálogos) y una pantalla por archivo. En Ajustes, algo que se escoge entre varias
  muestras va en su propia página (`PAGINA_*`), con un renglón que dice lo elegido y su entrada en el buscador (`Buscable`).
- Texto siempre con `OnixText`; toques con `clickableSinOnda` / `toqueSinOnda`; hojas con `OnixSheet`.

## Trampas aprendidas
- No meter en `PlayerState` cosas que cambian seguido: la posición va en `OnixPlayer.posicion` (`LocalPosicion`).
- `produceState(inicial, clave)` no reinicia el valor al cambiar la clave: poner `value = inicial` primero.
- Un `item` de LazyColumn con varios hijos va en `Column`, no `Box`. Las keys deben ser únicas.
- `PlaylistStore`: no `crear` + `agregar` seguidos (queda vacía); crear con las canciones en el constructor.
- Un trabajo dentro de `LaunchedEffect(x)` se cancela si `x` cambia: usar `scope.launch` si debe terminar.
- Un Canvas con `pointerInput` a pantalla completa tapa los toques de lo que está debajo.
- Cálculos pesados con `rememberEnFondo` (EnFondo.kt).
- Algo que se mueve sin parar va con `cicloInfinito`, `rememberGiro` o `aPasos` (30 cuadros por segundo), y el avance de la
  canción con `rememberAvance`: a la velocidad de la pantalla, la app redibuja sin descanso mientras está abierta.
  `AnimacionesSinFinTest` busca las que se escapen.
- Una pantalla opaca que se abre encima de otra va en el orden de `OnixApp` (`yaTapa`) y lo de abajo dentro de `Tapable`: si
  no, se dibujan las dos.
- Al reproductor solo se le pregunta desde el hilo principal: leer `player.currentPosition` dentro de
  `withContext(Dispatchers.IO)` cierra la app. `HiloDelReproductorTest` lo busca en el código.
- Un `pointerInput` con la misma clave se queda con las funciones de la primera vez: pasarlas por `rememberUpdatedState` (si no, tocar
  la rueda abre siempre el día en que se entró).
- Una función local pasada como `::guardar` le parece siempre la misma a Compose: el botón se queda con la de la primera vez y con los valores (los que no son estado) de
  ese momento. Pasarla como `{ guardar() }` y leer lo que cambia con `rememberUpdatedState`.
- Algo que nace en una pantalla pero va encima de todas (mini barra y pestañas incluidas) se pone en `LocalEncima`.
- Un `pathData` de un vector debe medir menos de 32 767 caracteres: con más, la app se cierra al abrir.
