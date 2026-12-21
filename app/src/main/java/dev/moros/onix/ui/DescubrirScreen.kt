package dev.moros.onix.ui

import dev.moros.onix.data.tomar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import dev.moros.onix.data.tieneResultados
import dev.moros.onix.data.GrupoBusqueda
import dev.moros.onix.data.cantidad
import dev.moros.onix.data.destacado
import dev.moros.onix.data.versionBusqueda
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.Categorias
import dev.moros.onix.data.ListasYt
import dev.moros.onix.data.ListaYt
import dev.moros.onix.data.hayInternet
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Capsula
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.FilaDescubrir
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Song
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Recomendaciones
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.deTuHora
import dev.moros.onix.data.franjaDe
import dev.moros.onix.data.haceUnAnio
import dev.moros.onix.data.olvidadas
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.FontChoice
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val fecha = SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es", "MX"))

/** ¿Ya llegaron playlists con canciones? (entonces se fija lo que se ve: ver [rememberAlEntrar]). */
private fun conCanciones(l: List<dev.moros.onix.data.ListaYt>?) = l != null && (l.isEmpty() || l.any { it.canciones.isNotEmpty() })

/** Lo local de Explorar, armado en segundo plano (ver [rememberEnFondo]). */
private data class LocalesExplorar(
    val deHora: List<Song> = emptyList(),
    val olvido: List<Song> = emptyList(),
    val hace: List<Song> = emptyList(),
)

/**
 * Descubrir: lo tuyo que Foster nota (cápsulas, tus horas, olvidadas, hace un año) y lo nuevo
 * de internet (radio de YouTube Music de tus canciones más escuchadas; Deezer de respaldo y para el
 * top de México). Tocar una portada la pone a sonar completa sin descargarla (streaming); ⬇ la baja.
 */
@Composable
fun DescubrirScreen(
    biblioteca: List<Song>,
    porId: Map<Long, Song>,
    capsulas: List<Capsula>,
    player: PlayerState,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onBorrarCapsula: (String) -> Unit,
    /** Mantener presionada una canción tuya: su menú. */
    onSongMenu: ((Song) -> Unit)? = null,
    onDescargar: (Recomendacion) -> Unit,
    onGuardarMatch: (Recomendacion, String) -> Unit,
    onColaExplorar: (Recomendacion) -> Unit,
    esFavoritaMix: (Recomendacion) -> Boolean,
    onFavoritaMix: (Recomendacion) -> Unit,
    contenidoMatch: (String) -> List<Song>,
    /** Pone a sonar una canción de internet sin descargarla. */
    onProbar: (Song) -> Unit,
    onResultadoBusqueda: (Song) -> Unit = onProbar,
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    // ── Dentro de la pestaña Explorar ──
    perfil: dev.moros.onix.data.Perfil = dev.moros.onix.data.Perfil(),
    onOpenPerfil: () -> Unit = {},
    onOpenMenu: () -> Unit = {},
    /** Abre el descargador por link (null = no se muestra la tarjeta). */
    onOpenDescargar: (() -> Unit)? = null,
    /** Descargas en curso, para la tarjeta del descargador. */
    descargando: Int = 0,
    /** Mantener presionada una recomendación: su menú (playlist, cola, descargar), sin descargarla. */
    onAgregarAPlaylist: (Recomendacion) -> Unit = {},
    /** Abrir la página de un artista (búsqueda, estrenos). */
    onAbrirArtistaYt: (dev.moros.onix.data.InnerTube.ArtistaYt) -> Unit = {},
    /** Búsqueda que llega desde la Biblioteca ("Buscar «x» en internet"). */
    busquedaPedida: String? = null,
    onBusquedaUsada: () -> Unit = {},
    /** Cómo va la descarga de cada recomendación (por su clave) y cómo detenerla. */
    avancePorClave: Map<String, dev.moros.onix.data.Avance> = emptyMap(),
    onDetenerDescarga: (Recomendacion) -> Unit = {},
    /** Abrir una playlist de YouTube (rankings, tendencias, ánimos). */
    onOpenLista: (dev.moros.onix.data.ListaYt) -> Unit = {},
    /** Reproducir una playlist de YouTube desde una canción (sin abrirla). */
    onTocarLista: (dev.moros.onix.data.ListaYt, Int) -> Unit = { l, _ -> onOpenLista(l) },
    /** Reproducir con nombre propio en "Sonando desde" (mix de un momento, Top México). */
    onPlayDesde: (List<Song>, Int, String) -> Unit = { l, i, _ -> onPlay(l, i) },
) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val enPestanas = LocalEnPestanas.current
    if (!enPestanas) BackHandler(onBack = onBack)

    // La recomendación que suena ahora (si es de internet) y la que se está preparando.
    val sonando = player.song?.let { Remotas.recomendacion(it) }?.clave
    var preparando by remember { mutableStateOf<String?>(null) }
    val alcance = rememberCoroutineScope()
    fun escuchar(c: Recomendacion, alPreparar: (Song) -> Unit = onProbar) {
        if (c.clave == sonando) return onTogglePlay()
        if (preparando != null) return
        preparando = c.clave
        alcance.launch {
            val r = Remotas.preparar(context, c)
            preparando = null
            r.onSuccess(alPreparar).onFailure {
                android.widget.Toast.makeText(context, "No se pudo reproducir ${c.titulo}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    // null = todavía se está leyendo (para no pedir recomendaciones con un registro vacío).
    val registroLeido by produceState(PlayLog.enMemoria, biblioteca.size) { value = PlayLog(context).all() }
    val registro = registroLeido.orEmpty()
    val ahora = remember { System.currentTimeMillis() }
    val franja = remember { franjaDe(ahora) }
    // Lo local (tu hora, olvidadas, hace un año) se arma en segundo plano y se recuerda entre pestañas.
    val locales = rememberEnFondo("explorar-local", listOf(registro, porId, biblioteca, franja), LocalesExplorar()) {
        val todas = dev.moros.onix.data.conInternet(registro, porId)
        LocalesExplorar(deTuHora(registro, todas, franja), olvidadas(registro, biblioteca), haceUnAnio(registro, todas))
    }
    val deHora = locales.deHora
    val olvido = locales.olvido
    val hace = locales.hace
    val abiertas = capsulas.filter { it.abre <= ahora }.sortedByDescending { it.abre }
    val esperando = capsulas.count { it.abre > ahora }

    // ── Buscar en internet ──
    var consulta by rememberSaveable { mutableStateOf("") }
    var buscada by rememberSaveable { mutableStateOf<String?>(null) }
    // El buscador abierto (Explorar nuevo): arriba el campo; sin nada escrito, las formas de buscar y las recientes.
    var buscando by rememberSaveable { mutableStateOf(false) }
    var recientes by remember { mutableStateOf(RecientesExplorar.leer(context)) }
    val prefsBusqueda = remember { context.getSharedPreferences("vista_busqueda", 0) }
    var opciones by remember { mutableStateOf(OpcionesBusqueda.leer(prefsBusqueda)) }
    var filtro by rememberSaveable { mutableStateOf<GrupoBusqueda?>(null) }
    var ajustando by rememberSaveable { mutableStateOf(false) }
    if (ajustando) AjustarBusqueda(opciones, { opciones = it; it.guardar(prefsBusqueda) }, { ajustando = false })
    fun buscar(texto: String) {
        val t = texto.trim()
        if (t.isEmpty()) return
        filtro = null
        consulta = t
        buscada = t
        buscando = true
        if (opciones.historial) RecientesExplorar.anotar(context, t)
        recientes = RecientesExplorar.leer(context)
    }
    BackHandler(enabled = buscando && buscada == null) { buscando = false; consulta = "" }
    var filas by remember { mutableStateOf(Recomendaciones.enMemoria) }
    val radiosDisponibles = filas.orEmpty()
    val momentos = remember(dev.moros.onix.data.Nucleos.version, radiosDisponibles) {
        listOf(momentoDeAhorita()) + momentosPropios(dev.moros.onix.data.Nucleos.enMemoria, radiosDisponibles) + MOMENTOS_EXPLORAR
    }
    val prefsMix = rememberPreferenciasMix()
    var descubrir by remember { mutableStateOf(prefsMix.getBoolean("descubrir", false)) }
    var momentoClave by rememberSaveable { mutableStateOf("ahorita") }
    val momento = momentos.firstOrNull { it.clave == momentoClave } ?: momentos.first()
    val propia = momento.semillas.isNotEmpty()
    val categoriaMomento = remember(momento) { if (propia) null else momento.categoria }
    val categoriaTuya = remember(momento) {
        if (propia) null else Categorias.deAnimoTuyo(momento.animo, dev.moros.onix.data.GustosArranque.generos(context))
    }
    // Los toques rápidos y los movimientos de la baraja no deben lanzar búsquedas.
    LaunchedEffect(momento.clave, enPestanas, buscando) {
        if (propia || !enPestanas || buscando || Conexion.soloLocal) return@LaunchedEffect
        kotlinx.coroutines.delay(420)
        categoriaMomento?.let { ListasYt.pedir(context, it) }
        kotlinx.coroutines.delay(800)
        categoriaTuya?.let { ListasYt.pedir(context, it) }
    }
    val listasMomento = categoriaMomento?.let { ListasYt.estado[it.clave] ?: remember(it.clave) { ListasYt.guardadas(context, it) } }
    val listasTuyas = categoriaTuya?.let { ListasYt.estado[it.clave] ?: remember(it.clave) { ListasYt.guardadas(context, it) } }
    // El algoritmo: qué tanto te gusta cada canción y artista (de tus escuchas, brincadas, favoritas, playlists).
    val gusto = rememberGusto(registroLeido, biblioteca)
    // Los artistas que salen en las radios de tus canciones (las filas de Descubrir): "parecidos a lo tuyo".
    val relacionados = rememberEnFondo("explorar-relacionados", listOf(radiosDisponibles), emptySet<String>()) {
        radiosDisponibles.flatMap { f -> f.canciones.map { dev.moros.onix.data.normalTexto(artistaPrincipal(it.artista)) } }.toSet()
    }
    val mixMomento = rememberEnFondo<MixMomento?>("explorar-mix-" + momento.clave,
        listOf(listasMomento, listasTuyas, gusto, relacionados, momento, descubrir, if (propia) radiosDisponibles else null,
            dev.moros.onix.data.Nucleos.version, dev.moros.onix.data.Aciertos.version), null) {
        val material = if (propia) listOf(dev.moros.onix.data.ListaYt(momento.clave, momento.titulo,
            canciones = candidatasPropias(momento.semillas, radiosDisponibles)))
            else listasTuyas.orEmpty() + listasMomento.orEmpty()
        armarMixMomento(gusto, material, relacionados, momento.clave,
            if (momento.clave == "ahorita") franja else null, semillas = momento.semillas, descubrimiento = descubrir)
    }?.takeIf { it.canciones.isNotEmpty() }
    // "¿Le atina?": lo nuevo del mix del momento cuenta como recomendado (lo que ya es tuyo no se anota).
    LaunchedEffect(mixMomento) {
        mixMomento?.let { m -> dev.moros.onix.data.Aciertos.anotar(context, dev.moros.onix.data.Aciertos.MOMENTO, m.canciones.map { it.titulo to it.artista }, deRadio = false) }
    }
    var rotacion by rememberSaveable(momento.clave) { mutableIntStateOf(0) }
    val claveOcultas = "ocultas:" + momento.clave
    var ocultas by remember(claveOcultas) { mutableStateOf(prefsMix.getStringSet(claveOcultas, null).orEmpty().toSet()) }
    val baseMix = remember(mixMomento, ocultas) {
        cancionesDelMomento(mixMomento?.canciones.orEmpty(), ocultas)
    }
    val cancionesMomento = remember(baseMix, rotacion) {
        val base = baseMix
        desdePortada(base, rotacion % base.size.coerceAtLeast(1))
    }
    val indices = remember(cancionesMomento) { indicesBaraja(cancionesMomento) }
    val cartas = remember(cancionesMomento) { indices.map { cancionesMomento[it] } }
    var cartaElegida by rememberSaveable(momento.clave) { mutableStateOf<String?>(null) }
    val posicion = cartas.indexOfFirst { it.clave == cartaElegida }.coerceAtLeast(0)
    val orden = remember(cancionesMomento, posicion) { desdePortada(cancionesMomento, indices.getOrNull(posicion) ?: 0) }
    var hoja by remember { mutableStateOf<String?>(null) }
    fun abrirMix() { if (orden.isNotEmpty()) hoja = "mix" }
    var opcionesMix by remember(momento.clave) { mutableStateOf<Recomendacion?>(null) }
    var regresarAlMix by remember { mutableStateOf(false) }
    fun menuMix(c: Recomendacion) {
        regresarAlMix = hoja == "mix"
        hoja = null
        opcionesMix = c
    }
    fun volverAlMix() {
        opcionesMix = null
        if (regresarAlMix) abrirMix()
    }
    fun cambiarOcultas(nuevas: Set<String>) {
        ocultas = nuevas
        prefsMix.edit().putStringSet(claveOcultas, nuevas).apply()
        rotacion = 0
        volverAlMix()
    }
    opcionesMix?.let { c ->
        OpcionesDelMix(c, momento.boton, esFavoritaMix(c),
            restaurar = if (ocultas.isEmpty()) null else ({ cambiarOcultas(emptySet()) }),
            cerrar = ::volverAlMix, favorito = { onFavoritaMix(c); volverAlMix() },
            ocultar = {
                if (orden.size > 1) cambiarOcultas(ocultas + dev.moros.onix.data.Gusto.clave(c.titulo, c.artista))
                else android.widget.Toast.makeText(context, "Es la última canción del mix", android.widget.Toast.LENGTH_SHORT).show()
            },
            cola = { onColaExplorar(c); volverAlMix() },
            mas = {
                opcionesMix = null
                if (c.ytId != null) onAgregarAPlaylist(c)
                else dev.moros.onix.data.CancionesLocalesMix.de(c)?.let { onSongMenu?.invoke(it) }
            })
    }
    fun tocarMix(desde: Int) {
        val lista = orden.map { if (it.ytId != null) Remotas.registrar(it) else dev.moros.onix.data.CancionesLocalesMix.de(it) }
        if (lista.getOrNull(desde) != null) onPlayDesde(lista.filterNotNull(), lista.take(desde).count { it != null }, momento.titulo)
    }
    LaunchedEffect(busquedaPedida) {
        if (!busquedaPedida.isNullOrBlank()) {
            buscar(busquedaPedida)
            onBusquedaUsada()
        }
    }
    var intentoBusqueda by remember { mutableIntStateOf(0) }
    var escribiendo by remember { mutableStateOf(false) }
    val sugerencias = recordarSugerencias(consulta, buscada, recientes, biblioteca, opciones, escribiendo)
    val busqueda = recordarBusqueda(buscada, intentoBusqueda)
    val grupos = filtro?.let { listOf(it) } ?: opciones.orden.filterNot { it in opciones.ocultas }
    val mejor = remember(busqueda.resultados, busqueda.terminada, grupos, buscada, opciones.destacar) {
        if (opciones.destacar && busqueda.terminada) busqueda.resultados.destacado(buscada.orEmpty(), grupos) else null
    }
    BackHandler(enabled = buscada != null) { escribiendo = false; buscada = null }

    // Dictado (el reconocimiento de voz del celular) y "¿qué canción suena?" (huella tipo Shazam).
    val dictar = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { buscar(it) }
    }
    var reconociendo by remember { mutableStateOf(false) }
    fun dictarVoz() {
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "¿Qué quieres escuchar?")
        runCatching { dictar.launch(intent) }.onFailure {
            android.widget.Toast.makeText(context, "Este celular no tiene dictado por voz", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    if (reconociendo) ReconocerSheet(onBuscar = { q -> reconociendo = false; buscar(q) }, onDismiss = { reconociendo = false })

    // Las últimas filas en memoria: al volver a Explorar salen de una, sin "Buscando…".
    var intento by remember { mutableIntStateOf(0) }
    // Deslizar hacia abajo: otras semillas y música que no te haya mostrado.
    var vuelta by remember { mutableIntStateOf(0) }
    var refrescando by remember { mutableStateOf(false) }
    LaunchedEffect(vuelta) {
        if (vuelta == 0) return@LaunchedEffect
        val leido = registroLeido ?: return@LaunchedEffect
        refrescando = true
        val nuevas = Recomendaciones.filas(context, leido, biblioteca, forzar = true, vuelta = vuelta)
        if (nuevas.isNotEmpty()) filas = nuevas
        refrescando = false
    }
    LaunchedEffect(registroLeido, intento) {
        val leido = registroLeido
        // Con la biblioteca vacía también: sale al menos el top de México.
        if (leido == null) return@LaunchedEffect
        if (intento > 0) filas = null
        // Si falla, se queda lo que ya se veía (no se vacía la pantalla). Si ya había filas, las nuevas no se ponen
        // mientras miras: se ven la próxima vez que entres (Reintentar sí las pone).
        val nuevas = Recomendaciones.filas(context, leido, biblioteca, forzar = intento > 0)
        if (filas.isNullOrEmpty() && (nuevas.isNotEmpty() || filas == null)) filas = nuevas
    }

    // ── Categorías (Rankings, Lanzamientos, Ánimo y géneros) y tendencias: playlists de YouTube ──
    var categoria by rememberSaveable { mutableStateOf<String?>(null) }
    var animo by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = categoria != null && buscada == null) { if (animo != null) animo = null else categoria = null }
    val catActual: dev.moros.onix.data.Categoria? = when (categoria) {
        "rankings" -> Categorias.RANKINGS
        "lanzamientos" -> Categorias.LANZAMIENTOS
        "animos" -> animo?.let { Categorias.deAnimo(it) }
        else -> null
    }
    val tituloCategoria = when (categoria) {
        "rankings" -> Categorias.RANKINGS.titulo
        "lanzamientos" -> Categorias.LANZAMIENTOS.titulo
        "radios" -> "Radios en vivo"
        else -> animo ?: "Estados de ánimo y géneros"
    }
    // ── Radios en vivo (Radio Browser) ──
    var generoRadio by rememberSaveable { mutableStateOf<String?>(null) }
    val radiosMx by produceState<List<dev.moros.onix.data.Radios.Estacion>?>(null, Unit) { value = dev.moros.onix.data.Radios.delPais() ?: emptyList() }
    var reintentoRadio by remember { mutableIntStateOf(0) }
    val radiosCat by produceState<Result<List<dev.moros.onix.data.Radios.Estacion>>?>(null, categoria, generoRadio, reintentoRadio) {
        value = null
        if (categoria == "radios") {
            val genero = generoRadio
            val lista = if (genero == null) dev.moros.onix.data.Radios.delPais() else dev.moros.onix.data.Radios.deGenero(genero)
            value = if (lista == null) Result.failure(java.io.IOException()) else Result.success(lista)
        }
    }
    val radioSonando = player.song?.takeIf { dev.moros.onix.data.Radios.esRadio(it) }?.id
    fun tocarRadio(e: dev.moros.onix.data.Radios.Estacion) {
        if (radioSonando == dev.moros.onix.data.Radios.idDe(e.uuid)) onTogglePlay() else onPlay(listOf(dev.moros.onix.data.Radios.registrar(e)), 0)
    }
    // Se piden aparte de la pantalla (siguen aunque salgas) y se van llenando: primero nombre y portada,
    // luego las canciones. Deslizar para refrescar = pedir de nuevo.
    var vueltaCat by remember { mutableIntStateOf(0) }
    LaunchedEffect(catActual?.clave) {
        val cat = catActual ?: return@LaunchedEffect
        ListasYt.pedir(context, cat)
    }
    // Al refrescar a mano se espera a que termine de llegar y entonces se muestra todo junto.
    val listasDeCategoria = rememberAlEntrar(catActual?.let { ListasYt.estado[it.clave] }, clave = catActual?.clave to vueltaCat) {
        conCanciones(it) && (vueltaCat == 0 || catActual?.let { c -> ListasYt.cargando(c.clave) } != true)
    }
    LaunchedEffect(Unit) {
        ListasYt.pedir(context, Categorias.RANKINGS)
        ListasYt.pedir(context, Categorias.LANZAMIENTOS)
        // Los mismos artistas que usa OnixApp (con lo que escuchas), para no pedir otra comunidad distinta.
        val top = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { dev.moros.onix.data.topArtistas(PlayLog.enMemoria.orEmpty(), biblioteca, 6) }
        ListasYt.pedir(context, Categorias.comunidad(top))
    }
    // Top México de canciones (lo dice Apple; YouTube solo pone el ID para que suene).
    LaunchedEffect(vuelta, Conexion.soloLocal) {
        if (!Conexion.soloLocal) dev.moros.onix.data.TopMexico.pedir(context)
    }
    // Estrenos de tus artistas (una vez al día, de fondo). Fijo mientras ves la pantalla, como lo demás.
    LaunchedEffect(Unit) {
        val top = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { dev.moros.onix.data.topArtistas(PlayLog.enMemoria.orEmpty(), biblioteca, 6) }
        if (top.isNotEmpty()) dev.moros.onix.data.Estrenos.pedir(context, top)
    }
    val estrenos = rememberAlEntrar(dev.moros.onix.data.Estrenos.enMemoria) { it != null }
    val comunidad = rememberAlEntrar(ListasYt.estado["comunidad"]) { conCanciones(it) }
    val lanzamientosYt = ListasYt.estado[Categorias.LANZAMIENTOS.clave]
    val lanzamientos = remember(estrenos, lanzamientosYt) {
        (estrenos.orEmpty().map { it.lista.copy(autor = it.lista.autor.ifBlank { it.artista }) } + lanzamientosYt.orEmpty())
            .distinctBy { it.album ?: it.id }
    }
    val clasificacion = dev.moros.onix.data.TopMexico.clasificacion
    val puestos = clasificacion?.puestos.orEmpty()
    val rankings = rememberAlEntrar(ListasYt.estado[Categorias.RANKINGS.clave]) { conCanciones(it) }.orEmpty()
    val topMexicoLista = clasificacion?.lista
    val enTendencia = clasificacion?.cien
    var topAbierto by remember { mutableIntStateOf(0) }
    fun usarPuesto(c: Recomendacion, accion: (Recomendacion) -> Unit) {
        if (c.ytId != null) return accion(c)
        if (preparando != null) return
        preparando = c.clave
        alcance.launch {
            try {
                val encontrada = dev.moros.onix.data.TopMexico.resolver(context, c)
                if (encontrada != null) accion(encontrada)
                else {
                    topAbierto = 0
                    buscar("${c.titulo} ${c.artista}")
                }
            } finally { preparando = null }
        }
    }
    fun menuPuesto(c: Recomendacion) = usarPuesto(c) {
        topAbierto = 0
        onAgregarAPlaylist(it)
    }
    fun tocarPuesto(l: ListaYt, i: Int) {
        val elegida = l.canciones.getOrNull(i) ?: return
        usarPuesto(elegida) { r ->
            val cola = l.canciones.mapIndexedNotNull { j, c ->
                val pista = if (j == i) r else c
                if (pista.ytId == null) null else Remotas.registrar(pista)
            }
            onPlayDesde(cola, l.canciones.take(i).count { it.ytId != null }, l.titulo)
        }
    }
    when (topAbierto) {
        50 -> topMexicoLista
        100 -> enTendencia
        else -> null
    }?.let { l ->
        ListaExplorar(l.titulo, l.autor, l.canciones, { topAbierto = 0 },
            { topAbierto = 0; tocarPuesto(l, it) }, ::menuPuesto, puestos = puestos)
    }
    val otrosTops = remember(rankings, topMexicoLista) {
        rankings.filter { l ->
            val t = normalTextoUi(l.titulo)
            l.id != topMexicoLista?.id && "mexico" !in t && "video" !in t &&
                ("global" in t || "mundial" in t || Categorias.GENEROS.any { normalTextoUi(it.first) in t })
        }.mapNotNull { listaReproducible(it) }.distinctBy { it.id }.take(3)
    }
    fun tocarSeleccion(l: ListaYt, i: Int) {
        val canciones = l.canciones.map { Remotas.registrar(it) }
        if (i in canciones.indices) onPlayDesde(canciones, i, l.titulo)
    }
    // Lo de arriba a sangre (Cielo) solo en la pestaña, sin búsqueda ni categoría abierta.
    val modoCielo = enPestanas && !buscando && buscada == null && categoria == null
    val ei = Onix.inicio

    // Si Inicio trajo filas nuevas mientras tanto, se usan aquí también.
    val compartidas = Recomendaciones.enMemoria
    LaunchedEffect(compartidas) { if (compartidas != null && filas.isNullOrEmpty()) filas = compartidas }
    val diarios = rememberEnFondo<List<dev.moros.onix.data.Descubrimiento>>("explorar-diarios", listOf(filas), emptyList()) { dev.moros.onix.data.descubrimientosDiarios(filas.orEmpty(), 10) }
    val clavesDiarias = remember(diarios) { diarios.map { it.rec.clave }.toSet() }
    // Todos los artistas que ya conoces (en el celular o escuchados alguna vez), para "Fuera de tu radar".
    val conocidos = rememberEnFondo("explorar-conocidos", listOf(registroLeido, biblioteca.size), emptySet<String>()) {
        (biblioteca.map { it.artist } + registroLeido.orEmpty().map { it.artista } + dev.moros.onix.data.GustosArranque.artistas(context))
            .map { dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it)) }.toSet()
    }
    // Solo de las radios de tus 5 artistas más escuchados (antes de TODAS las filas: salía de todo revuelto).
    val radar = rememberEnFondo("explorar-radar", listOf(filas, conocidos, registroLeido, dev.moros.onix.data.Nucleos.version, dev.moros.onix.data.Aciertos.version), emptyList<dev.moros.onix.data.Recomendacion>()) {
        val top = dev.moros.onix.data.topArtistas(registroLeido.orEmpty(), biblioteca, 5).map { dev.moros.onix.data.normalTexto(it) }.toSet()
        val deTusTop = filas.orEmpty().filter { f -> !f.delMismo && f.artistaSemilla?.let { dev.moros.onix.data.normalTexto(it) in top } == true }
        val principales = fueraDeTuRadar(deTusTop, conocidos)
        if (principales.size >= 4) principales else (principales + fueraDeTuRadar(filas.orEmpty().filterNot { it.delMismo }, conocidos))
            .distinctBy { normalTextoUi(artistaPrincipal(it.artista)) }.take(12)
    }
    LaunchedEffect(radar) { dev.moros.onix.data.Aciertos.anotar(context, dev.moros.onix.data.Aciertos.RADAR, radar.map { it.titulo to it.artista }, deRadio = true) }
    // Se comparte el material ya disponible. Abrir Matches no busca música ni solicita audio.
    val sugerenciasMatch = rememberEnFondo("explorar-matches", listOf(radiosDisponibles, radar, gusto, topMexicoLista), emptyList<Recomendacion>()) {
        val fuente = radar + radiosDisponibles.flatMap { it.canciones.take(12) }
        candidatasMatches(fuente.ifEmpty { topMexicoLista?.canciones.orEmpty() }, gusto)
    }
    val generos = remember { Categorias.GENEROS.map { it.first } }
    val portadasGenero = rememberEnFondo("explorar-estilos", listOf(topMexicoLista, puestos, enTendencia, radiosDisponibles,
        dev.moros.onix.data.Nucleos.version), emptyMap<String, String>()) {
        portadasDeGenero(generos, topMexicoLista?.canciones.orEmpty() + enTendencia?.canciones.orEmpty() +
            radiosDisponibles.flatMap { it.canciones.take(12) }, puestos)
    }
    val artistasParaTi = rememberEnFondo("explorar-artistas", listOf(radiosDisponibles, radar), emptyList<Recomendacion>()) {
        val vistos = radar.map { normalTextoUi(artistaPrincipal(it.artista)) }.toSet()
        radiosDisponibles.flatMap { it.canciones.take(12) }.filter {
            it.artista.isNotBlank() && !it.canal.isNullOrBlank() && normalTextoUi(artistaPrincipal(it.artista)) !in vistos
        }.distinctBy { normalTextoUi(artistaPrincipal(it.artista)) }.take(12)
    }
    // "De la comunidad": solo playlists que se pudieron leer y donde al menos 1 de cada 3 canciones es de artistas que
    // escuchas (así no se cuelan homónimos, como El Solitario de Cacalotepec por Solitario).
    val comunidadTuya = rememberEnFondo("explorar-comunidad", listOf(comunidad, conocidos), emptyList<dev.moros.onix.data.ListaYt>()) {
        comunidad.orEmpty().filter { l ->
            l.canciones.size >= 5 && l.canciones.count { dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it.artista)) in conocidos } * 3 >= l.canciones.size
        }
    }

    fun cerrarHoja() { hoja = null }
    fun elegirGenero(g: String) {
        cerrarHoja()
        Categorias.usar(context, g)
        categoria = "animos"
        animo = g
    }
    var otroTop by remember { mutableStateOf<ListaYt?>(null) }
    otroTop?.let { l ->
        ListaExplorar(l.titulo, l.autor, l.canciones, { otroTop = null },
            { otroTop = null; tocarSeleccion(l, it) }, { otroTop = null; onAgregarAPlaylist(it) }, puestos = emptyMap())
    }
    when (hoja) {
        "mix" -> ListaExplorar(momento.titulo, momento.descripcion, orden, ::cerrarHoja,
            { cerrarHoja(); tocarMix(it) }, ::menuMix, renovar = if (orden.size < 2) null else ({
                val siguiente = orden[if (orden.size > 3) 3 else 1]
                rotacion = baseMix.indexOf(siguiente).coerceAtLeast(0)
                cartaElegida = null
            }))
        "radar" -> HojaExplorar("Fuera de tu radar", ::cerrarHoja) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(radar) { c ->
                    CartaRadar(c, radiosDisponibles, Modifier.fillMaxWidth(), { cerrarHoja(); escuchar(c) },
                        { cerrarHoja(); onAgregarAPlaylist(it) })
                }
            }
        }
        "generos" -> HojaExplorar("Géneros", ::cerrarHoja) {
            LazyColumn { item { GenerosExplorar(generos, portadasGenero, ::elegirGenero) } }
        }
        "nuevos", "comunidad" -> {
            val nuevos = hoja == "nuevos"
            val coleccion = if (nuevos) lanzamientos else comunidadTuya
            HojaExplorar(if (nuevos) "Nuevos lanzamientos" else "De la comunidad", ::cerrarHoja) {
                LazyColumn {
                    items(coleccion) { l ->
                        FilaListaExplorar(l) { cerrarHoja(); onOpenLista(l) }
                    }
                }
            }
        }
        "hora", "olvido" -> {
            val hora = hoja == "hora"
            val cs = if (hora) deHora else olvido
            val nombre = if (hora) "A esta hora" else "Vuelve a escucharlas"
            ListaExplorar(nombre, if (hora) "Lo que sueles escuchar " + franja.nombre else "De tu biblioteca, hace tiempo sin sonar",
                cs.map { Remotas.recomendacion(it) ?: Recomendacion("local:" + it.id, it.title, it.artist) }, ::cerrarHoja,
                { cerrarHoja(); onPlayDesde(cs, it, nombre) },
                { rec -> cerrarHoja(); if (rec.ytId != null) onAgregarAPlaylist(rec) else rec.clave.removePrefix("local:").toLongOrNull()?.let { porId[it] }?.let { onSongMenu?.invoke(it) } })
        }
    }

    Box(Modifier.fillMaxSize().background(if (enPestanas) ei.fondo else p.background).clickableSinOnda {}) {
        Column(Modifier.fillMaxSize().then(if (modoCielo && !Conexion.soloLocal) Modifier else Modifier.margenSistema())) {
            if (enPestanas) {
                // Se abrió la app sin internet: Explorar no muestra nada, solo el camino a tu música.
                if (Conexion.soloLocal) {
                    ExplorarSinConexion()
                    return@Column
                }
                AvisoConexion()
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = o.space(1), vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ControlSlot(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = p.textPrimary) }
                }
            }
            DeslizarParaRefrescar(
                refrescando = refrescando,
                onRefrescar = {
                    if (buscada == null) {
                        if (categoria != null) {
                            catActual?.let { ListasYt.pedir(context, it, forzar = true) }
                            vueltaCat++
                        } else {
                            vuelta++
                        }
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
            val listaExplorar = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(buscada) {
                if (buscada != null) listaExplorar.scrollToItem(0)
            }
            // Tocar otra vez "Explorar": se cierra la búsqueda y regresa arriba.
            SubirAlTocarPestana {
                categoria = null
                animo = null
                buscada = null
                buscando = false
                consulta = ""
                listaExplorar.animateScrollToItem(0)
            }
            LazyColumn(Modifier.fillMaxSize(), state = listaExplorar, contentPadding = PaddingValues(bottom = o.space(2) + LocalEspacioMini.current)) {
                if (modoCielo) {
                    itemSuave(key = "baraja") {
                        CabeceraBaraja(perfil, momentos, momento, cartas, posicion,
                            cargando = !propia && (listasMomento == null || listasMomento.any { it.canciones.isEmpty() }),
                            descubrir = descubrir, onPerfil = onOpenPerfil, onBuscar = { buscando = true },
                            onDictar = ::dictarVoz, onReconocer = { reconociendo = true },
                            onElegir = { momentoClave = it },
                            onDescubrir = { valor ->
                                descubrir = valor
                                prefsMix.edit().putBoolean("descubrir", valor).apply()
                            },
                            onMover = { cartaElegida = cartas.getOrNull(it)?.clave },
                            onPlay = { tocarMix(0) }, onLista = ::abrirMix, filas = radiosDisponibles)
                    }
                } else if (enPestanas && categoria == null) {
                    // Buscador abierto: ← y el campo (con el teclado ya abierto).
                    itemSuave(key = "buscar-abierto") {
                        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            ControlSlot(onClick = { buscada = null; buscando = false; consulta = "" }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = ei.texto)
                            }
                            Box(Modifier.weight(1f)) {
                                CampoBuscar(
                                    consulta = consulta,
                                    onChange = { consulta = it; escribiendo = it.isNotBlank() },
                                    onBuscar = { buscar(consulta) },
                                    onLimpiar = { consulta = ""; buscada = null },
                                    activa = buscada != null,
                                    onDictar = ::dictarVoz,
                                    onReconocer = { reconociendo = true },
                                    enfocar = buscada == null,
                                )
                            }
                        }
                    }
                    if (buscada == null && consulta.isBlank()) itemSuave(key = "panel-buscar") {
                        PanelBuscador(
                            recientes = recientes,
                            onPegarLink = onOpenDescargar,
                            onDictar = ::dictarVoz,
                            onReconocer = { reconociendo = true },
                            onBuscar = { buscar(it) },
                            onBorrarRecientes = { RecientesExplorar.borrar(context); recientes = emptyList() },
                        )
                    }
                } else if (!enPestanas) {
                itemSuave(key = "titulo") {
                    OnixText(
                        if (enPestanas) "Explorar" else "Descubrir",
                        size = o.text(40),
                        color = p.textPrimary,
                        align = TextAlign.Start,
                        fontOverride = o.headingFont,
                        weight = if (o.source.type.headingFont == FontChoice.GOTICA) FontWeight.Normal else FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(o.space(1)))
                }
                    itemSuave(key = "buscar") {
                    CampoBuscar(
                        consulta = consulta,
                        onChange = { consulta = it; escribiendo = it.isNotBlank() },
                        onBuscar = { buscar(consulta) },
                        onLimpiar = { consulta = ""; buscada = null },
                        activa = buscada != null,
                        onDictar = ::dictarVoz,
                        onReconocer = { reconociendo = true },
                    )
                }
                }
                if (sugerencias.isNotEmpty() && consulta.trim() != buscada) {
                    items(sugerencias, key = { "sug-$it" }) { sug ->
                        val teclado = LocalSoftwareKeyboardController.current
                        Row(
                            Modifier.fillMaxWidth().clickableSinOnda { teclado?.hide(); buscar(sug) }.padding(horizontal = 16.dp).height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Search, null, tint = p.textSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(16.dp))
                            OnixText(sug, size = o.text(15), color = p.textPrimary, align = TextAlign.Start, maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (buscada != null && consulta.trim() == buscada) {
                    val r = busqueda.resultados
                    item(key = "filtros") { FiltrosBusqueda(r, opciones, filtro, { filtro = it }, { ajustando = true }) }
                    when {
                        busqueda.terminada && !r.tieneResultados -> itemSuave(key = "sin-resultados") {
                            val conRed = hayInternet(context)
                            val fallaron = r.fallo
                            Column(Modifier.fillMaxWidth().padding(vertical = o.space(4)), horizontalAlignment = Alignment.CenterHorizontally) {
                                OnixText(
                                    when { !dev.moros.onix.data.Servicio.YOUTUBE.activo -> "YouTube está apagado"; !conRed -> "Sin internet"; dev.moros.onix.data.ContadorYt.pausaBusqueda() -> "YouTube ha limitado las consultas"; fallaron -> "YouTube no respondió"; else -> "No encontré nada" },
                                    size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(6.dp))
                                OnixText(
                                    when { !dev.moros.onix.data.Servicio.YOUTUBE.activo -> "Para buscar en internet, enciéndelo en Ajustes → Servicios de internet"; !conRed -> "Buscar en internet necesita conexión"; dev.moros.onix.data.ContadorYt.pausaBusqueda() -> "Vuelve a intentarlo más tarde"; fallaron -> "La búsqueda falló, no es que no exista"; else -> "Prueba con otras palabras" },
                                    size = o.text(13), color = p.textSecondary,
                                )
                                if (dev.moros.onix.data.Servicio.YOUTUBE.activo) {
                                    Spacer(Modifier.height(o.space(2)))
                                    OnixText("Reintentar", size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold, modifier = Modifier.clickableSinOnda { intentoBusqueda++ }.padding(8.dp))
                                }
                            }
                        }
                        !r.tieneResultados -> itemSuave(key = "buscando") {
                            Column {
                                Silueta(Modifier.padding(start = 16.dp, top = o.space(3), bottom = o.space(1)).size(120.dp, 20.dp))
                                repeat(6) { SiluetaResultado() }
                            }
                        }
                        else -> {
                            if (grupos.none { r.cantidad(it) > 0 }) item(key = "sin-grupo") {
                                if (!busqueda.terminada) SiluetaResultado()
                                else Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    OnixText(if (filtro == null) "Los resultados están en secciones ocultas" else "Sin resultados en esta sección",
                                        size = o.text(15), color = p.textPrimary)
                                    OnixText(if (filtro == null) "Editar secciones" else "Volver a Todo", size = o.text(14), color = p.textSecondary,
                                        modifier = Modifier.clickableSinOnda { if (filtro == null) ajustando = true else filtro = null }.padding(vertical = 16.dp))
                                }
                            }
                            // Se destaca una sola vez, con los mismos controles que el resto.
                            val ordenGrupos = mejor?.let { listOf(it.grupo) + (grupos - it.grupo) } ?: grupos
                            for (grupo in ordenGrupos) {
                                if (r.cantidad(grupo) == 0) {
                                    if (filtro == grupo) item(key = "mas-$grupo") { MasDeBusqueda(busqueda, grupo) }
                                    continue
                                }
                                val primero = mejor?.takeIf { it.grupo == grupo }?.indice
                                item(key = "titulo-$grupo") {
                                    Seccion(grupo.titulo, if (primero != null) "Mejor coincidencia primero" else null)
                                }
                                when (grupo) {
                                    GrupoBusqueda.ARTISTAS -> item(key = "artistas-busqueda") {
                                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                            items(r.artistas.priorizar(primero), key = { it.canal }) { a ->
                                                val foto = rememberImagenRemota(a.foto)
                                                val tam = (opciones.tam * 2).dp
                                                Column(Modifier.width(tam).clickableSinOnda { onAbrirArtistaYt(a) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Box(Modifier.size(tam).clip(CircleShape).background(p.surface), contentAlignment = Alignment.Center) {
                                                        if (foto == null) OnixText(dev.moros.onix.data.inicial(a.nombre), size = o.text(24), color = p.textSecondary)
                                                        ImagenSuave(foto, Modifier.fillMaxSize(), a.nombre)
                                                    }
                                                    Spacer(Modifier.height(8.dp))
                                                    OnixText(a.nombre, size = o.text(14), color = p.textPrimary, maxLines = 2)
                                                }
                                            }
                                        }
                                    }
                                    GrupoBusqueda.ALBUMES, GrupoBusqueda.LISTAS -> item(key = "listas-$grupo") {
                                        val listas = if (grupo == GrupoBusqueda.ALBUMES) r.albumes else r.listas
                                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                            items(listas.priorizar(primero), key = { it.album ?: it.id }) { l ->
                                                val info = listOfNotNull(l.autor, l.anio).filter { it.isNotBlank() }.joinToString(" · ")
                                                TarjetaLista(l.copy(autor = info), Modifier.width((opciones.tam * 3).dp)) { onOpenLista(l) }
                                            }
                                        }
                                    }
                                    else -> {
                                        val pistas = when (grupo) {
                                            GrupoBusqueda.CANCIONES -> r.canciones
                                            GrupoBusqueda.VIDEOS -> r.videos
                                            else -> r.otros
                                        }
                                        itemsIndexed(pistas.priorizar(primero), key = { _, c -> "$grupo-${c.clave}" }) { i, c ->
                                            val destacada = i == 0 && primero != null
                                            Box(if (destacada) Modifier.padding(horizontal = 8.dp).background(p.surface, RoundedCornerShape(o.cardRadius)) else Modifier) {
                                                FilaDeBusqueda(c, sonando == c.clave, player.isPlaying, preparando == c.clave,
                                                    { escuchar(c, onResultadoBusqueda) }, { onAgregarAPlaylist(c) }, { onDescargar(c) },
                                                    avancePorClave[c.clave], { onDetenerDescarga(c) },
                                                    opciones.tam + if (destacada) 8 else 0, remember(c.titulo) { versionBusqueda(c.titulo) })
                                            }
                                        }
                                    }
                                }
                                if (grupo in busqueda.conMas || busqueda.aviso?.first == grupo) {
                                    item(key = "mas-$grupo") { MasDeBusqueda(busqueda, grupo) }
                                }
                            }
                            if (busqueda.terminada && r.fallo) itemSuave(key = "fallo-parcial") {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OnixText("Una parte de la búsqueda falló, puede faltar algo", size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
                                    OnixText("Reintentar", size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold, modifier = Modifier.clickableSinOnda { intentoBusqueda++ }.padding(8.dp))
                                }
                            }
                            if (grupos.any { it in listOf(GrupoBusqueda.CANCIONES, GrupoBusqueda.VIDEOS, GrupoBusqueda.OTROS) && r.cantidad(it) > 0 }) item(key = "nota-busqueda") {
                                OnixText(
                                    "Toca para escucharla sin descargar · mantenla presionada para más opciones · ⬇ para bajarla",
                                    size = o.text(12),
                                    color = p.textSecondary,
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = o.space(2)),
                                )
                            }
                        }
                    }
                } else if (consulta.isNotBlank() && (buscando || categoria == null)) {
                    if (sugerencias.isEmpty()) item(key = "confirmar-busqueda") {
                        OnixText("Pulsa Buscar en el teclado para consultar internet", size = o.text(13), color = p.textSecondary,
                            modifier = Modifier.fillMaxWidth().padding(16.dp))
                    }
                } else if (categoria != null) {
                    // ── Una categoría abierta: Rankings, Lanzamientos o Ánimo y géneros ──
                    itemSuave(key = "cat-titulo") {
                        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ControlSlot(onClick = { if (animo != null) animo = null else categoria = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = p.textPrimary)
                            }
                            Spacer(Modifier.width(8.dp))
                            OnixText(tituloCategoria, size = o.text(20), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        }
                    }
                    val listasCat = if (categoria == "lanzamientos" && lanzamientos.isNotEmpty()) lanzamientos else listasDeCategoria
                    when {
                        // Radios: géneros arriba (México = las más escuchadas de aquí) y las estaciones en 2 columnas.
                        categoria == "radios" -> {
                            itemSuave(key = "rad-generos") {
                                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val todos = listOf<Pair<String, String?>>("México" to null) + dev.moros.onix.data.Radios.GENEROS.map { it.first to it.second }
                                    items(todos, key = { it.first }) { (nombre, etiqueta) ->
                                        val elegido = generoRadio == etiqueta
                                        Box(
                                            Modifier.clip(RoundedCornerShape(16.dp))
                                                .background(if (elegido) p.textPrimary else p.surface)
                                                .border(1.dp, if (elegido) p.textPrimary else p.border, RoundedCornerShape(16.dp))
                                                .clickableSinOnda { generoRadio = etiqueta }
                                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                        ) { OnixText(nombre, size = o.text(13), color = if (elegido) p.background else p.textPrimary, weight = FontWeight.Medium) }
                                    }
                                }
                            }
                            val r = radiosCat?.getOrNull()
                            when {
                                radiosCat?.isFailure == true -> itemSuave(key = "rad-error") {
                                    Accion("No se pudo cargar el directorio. Reintentar") { reintentoRadio++ }
                                }
                                r == null -> itemSuave(key = "rad-cargando") { SiluetaCuadricula() }
                                r.isEmpty() -> itemSuave(key = "rad-vacio") {
                                    OnixText("No encontré radios aquí", size = o.text(15), color = p.textSecondary, modifier = Modifier.fillMaxWidth().padding(vertical = o.space(4)))
                                }
                                else -> r.chunked(2).forEachIndexed { i, par ->
                                    itemSuave(key = "rad-$i-${generoRadio}") {
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                            par.forEach { e -> TarjetaRadio(e, radioSonando == dev.moros.onix.data.Radios.idDe(e.uuid), Modifier.weight(1f)) { tocarRadio(e) } }
                                            if (par.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        // Ánimo y géneros: cuadrícula de tarjetas con su franja de color (como YouTube Music).
                        categoria == "animos" && animo == null -> {
                            val elegir = { a: String -> Categorias.usar(context, a); animo = a }
                            val paraTi = Categorias.masUsados(context)
                            if (paraTi.isNotEmpty()) itemSuave(key = "an-parati") { CuadriculaAnimos("Para ti", paraTi, elegir) }
                            itemSuave(key = "an-momentos") { CuadriculaAnimos("Estados de ánimo y momentos", Categorias.MOMENTOS.map { it.first }, elegir) }
                            itemSuave(key = "an-generos") { CuadriculaAnimos("Géneros", Categorias.GENEROS.map { it.first }, elegir) }
                        }
                        listasCat == null -> itemSuave(key = "cat-cargando") { SiluetaCuadricula() }
                        listasCat.isEmpty() -> itemSuave(key = "cat-vacia") {
                            Column(Modifier.fillMaxWidth().padding(vertical = o.space(4)), horizontalAlignment = Alignment.CenterHorizontally) {
                                OnixText("No encontré playlists aquí", size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                OnixText("Desliza hacia abajo para intentar otra vez", size = o.text(13), color = p.textSecondary)
                            }
                        }
                        else -> listasCat.chunked(2).forEachIndexed { i, par ->
                            itemSuave(key = "cat-$i") {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    par.forEach { l -> TarjetaLista(l, Modifier.weight(1f)) { onOpenLista(l) } }
                                    if (par.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                if (!enPestanas) itemSuave(key = "tarjetas") {
                    TarjetasExplorar(
                        descargando = descargando,
                        onAbrir = { clave -> categoria = clave },
                        onDescargar = onOpenDescargar,
                    )
                }
                if (enPestanas) {
                    if (orden.isNotEmpty()) itemSuave(key = "momento-mix") {
                        EnElMix(orden, ::abrirMix, ::tocarMix, ::menuMix)
                    }
                    // Rolo, el DJ (beta), debajo de "En el mix": rescata canciones poco escuchadas.
                    if (modoCielo && biblioteca.isNotEmpty()) itemSuave(key = "rolo") {
                        CartaRoloExplorar(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp))
                    }
                    topMexicoLista?.let { top ->
                        itemSuave(key = "top-mx") {
                            TopMexicoExplorar(top, puestos, { topAbierto = 50 }, { tocarPuesto(top, it) }, ::menuPuesto)
                        }
                    }
                    if (lanzamientos.isNotEmpty()) itemSuave(key = "lo-nuevo") {
                        EncabezadoExplorar("Nuevos lanzamientos", "Para seguirles la pista") { hoja = "nuevos" }
                        NovedadesExplorar(lanzamientos.take(12), onOpenLista)
                    }
                    val candidatas = sugerenciasMatch.ifEmpty { orden.filter { it.ytId != null } }
                    if (candidatas.isNotEmpty()) itemSuave(key = "matches") {
                        MatchesExplorar(candidatas, momento, momentos, orden, radiosDisponibles, onColaExplorar,
                            onGuardarMatch, contenidoMatch, onPlayDesde, player.isPlaying, onTogglePlay)
                    }
                    // "Fuera de tu radar": artistas que no conoces, sacados de lo que escuchas (el algoritmo).
                    radar.takeIf { it.size >= 2 }?.let { cs ->
                        itemSuave(key = "fuera-radar") {
                            val listaRadar = ListaYt("onix-radar", "Fuera de tu radar", portada = cs.first().portada, canciones = cs)
                            EncabezadoExplorar("Fuera de tu radar", "Artistas que podrían ir contigo", "Ver todos") { hoja = "radar" }
                            RadarExplorar(cs, radiosDisponibles, { tocarSeleccion(listaRadar, it) }, onAgregarAPlaylist)
                        }
                    }
                    itemSuave(key = "generos") {
                        EncabezadoExplorar("Géneros", accion = "Ver todos") { hoja = "generos" }
                        val portadas = generos.take(8).associateWith { genero ->
                            ListasYt.estado[Categorias.deAnimo(genero).clave]?.firstNotNullOfOrNull { it.portada } ?: portadasGenero[genero].orEmpty()
                        }.filterValues { it.isNotBlank() }
                        GenerosExplorar(generos.take(8), portadas, ::elegirGenero)
                    }
                }
                if (biblioteca.isEmpty()) itemSuave(key = "nuevo") {
                    OnixText(
                        "Aún no tienes música en el celular. Busca arriba cualquier canción: tócala para escucharla sin descargar, " +
                            "o ⬇ para bajarla. Con lo que escuches, aquí te irá recomendando.",
                        size = o.text(13),
                        color = p.textSecondary,
                        align = TextAlign.Start,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                // "Para ti, hoy" (los descubrimientos diarios) y los estrenos de tus artistas están en Inicio.
                if (if (enPestanas) comunidadTuya.isNotEmpty() else !comunidad.isNullOrEmpty()) itemSuave(key = "comunidad") {
                    if (enPestanas) EncabezadoExplorar("De la comunidad", "Playlists que arman otras personas", "Ver todas") { hoja = "comunidad" }
                    else TituloExplorar("De la comunidad", detalle = "Playlists que arman otras personas")
                    if (enPestanas) ComunidadExplorar(comunidadTuya, onAbrir = onOpenLista, onTocar = onTocarLista)
                    else CarruselComunidad(comunidad.orEmpty(), onAbrir = onOpenLista, onTocar = onTocarLista, onMenu = onAgregarAPlaylist)
                }
                enTendencia?.let { l ->
                    itemSuave(key = "tendencias-hoy") {
                        RankingExplorar("Tendencias", l, { topAbierto = 100 }, { tocarPuesto(l, it) }, ::menuPuesto)
                    }
                }
                if (enPestanas) {
                    if (deHora.size >= 3) itemSuave(key = "a-tu-hora") {
                        EncabezadoExplorar(if (franja == dev.moros.onix.data.Franja.MADRUGADA) "Después de las 12" else "A esta hora",
                            "Lo que sueles escuchar " + franja.nombre) { hoja = "hora" }
                        ReencuentrosExplorar(deHora) { onPlayDesde(deHora, it, "A esta hora") }
                    }
                    if (artistasParaTi.isNotEmpty()) itemSuave(key = "artistas-para-ti") {
                        EncabezadoExplorar("Artistas para ti")
                        ArtistasExplorar(artistasParaTi) { c ->
                            c.canal?.let { canal -> onAbrirArtistaYt(dev.moros.onix.data.InnerTube.ArtistaYt(
                                artistaPrincipal(c.artista), canal, dev.moros.onix.data.FotosDeArtista.enMemoria(canal))) }
                        }
                    }
                    if (olvido.size >= 3) itemSuave(key = "vuelve-a-escuchar") {
                        EncabezadoExplorar("Vuelve a escucharlas", "De tu biblioteca, hace tiempo sin sonar") { hoja = "olvido" }
                        ReencuentrosExplorar(olvido) { onPlayDesde(olvido, it, "Vuelve a escucharlas") }
                    }
                    otrosTops.forEach { l ->
                        itemSuave(key = "ranking-" + l.id) {
                            RankingExplorar(l.titulo, l, { otroTop = l }, { tocarSeleccion(l, it) }, onAgregarAPlaylist)
                        }
                    }
                }
                // En la pestaña, solo las que traen su logo.
                radiosMx?.let { r -> if (enPestanas) r.filter { it.logo != null } else r }?.takeIf { it.isNotEmpty() }?.let { r ->
                    seccionRadio(RadioExplorar.EN_VIVO) { FilaRadios(r, radioSonando, ::tocarRadio) { categoria = "radios" } }
                }

                // De internet (sin repetir lo que ya salió en los descubrimientos diarios), en columnas de 4.
                val lista = filas?.let { fs -> fs.map { f -> f.copy(canciones = f.canciones.filterNot { it.clave in clavesDiarias }) }.filter { it.canciones.size >= 2 } }
                    ?: if (biblioteca.isEmpty()) emptyList() else null
                when {
                    lista == null -> itemSuave(key = "cargando") {
                        // Siluetas con la forma de lo que viene (nada brinca cuando llega).
                        Column {
                            SiluetaFila(lado = 280)
                            SiluetaFila()
                            SiluetaFila()
                        }
                    }
                    lista.isEmpty() && biblioteca.isEmpty() -> Unit
                    lista.isEmpty() -> itemSuave(key = "sin-red") {
                        Column(Modifier.fillMaxWidth().padding(vertical = o.space(4)), horizontalAlignment = Alignment.CenterHorizontally) {
                            OnixText("No pude traer recomendaciones", size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            OnixText("Revisa tu conexión", size = o.text(13), color = p.textSecondary)
                            Spacer(Modifier.height(o.space(2)))
                            OnixText("Reintentar", size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold, modifier = Modifier.clickableSinOnda { intento++ }.padding(8.dp))
                        }
                    }
                    else -> lista.forEachIndexed { i, fila ->
                        itemSuave(key = "remota-$i") {
                            FilaEnColumnas(
                                fila,
                                sonando = sonando,
                                tocando = player.isPlaying,
                                preparando = preparando,
                                onEscuchar = { escuchar(it) },
                                onDescargar = onDescargar,
                                onMantener = onAgregarAPlaylist,
                                avances = avancePorClave,
                                onDetener = onDetenerDescarga,
                                onReproducirTodo = {
                                    val cs = fila.canciones.distinctBy { it.clave }.filter { it.ytId != null }.map { Remotas.registrar(it) }
                                    if (cs.isNotEmpty()) onPlay(cs, 0)
                                },
                            )
                        }
                    }
                }

                // Radios de tus artistas: lo de "Porque escuchas X" + "Más de X" junto, suena de una.
                val radios = radiosDeArtistas(filas.orEmpty())
                if (radios.size >= 2) seccionRadio(RadioExplorar.DE_ARTISTAS) {
                    TituloExplorar("Radios de tus artistas", detalle = "Sus canciones y otras parecidas, sin parar")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(radios, key = { "r-" + it.first }) { (artista, recs) ->
                            TarjetaRadio(artista, recs) {
                                val cs = recs.filter { it.ytId != null }.map { Remotas.registrar(it) }
                                if (cs.isNotEmpty()) onPlay(cs, 0)
                            }
                        }
                    }
                }

                // Cápsulas, Tus horas, Hace un año y Olvidadas se mudaron al Grimorio (Recuerdos y Cápsulas).

                itemSuave(key = "nota") {
                    OnixText(
                        "Toca para escucharla sin descargar · mantenla presionada para más opciones · ⬇ para bajarla",
                        size = o.text(12),
                        color = p.textSecondary,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = o.space(2)),
                    )
                }
                }
            }
            }
            if (!enPestanas && player.song != null) MiniPlayer(player, onOpen = onOpenPlayer, onTogglePlay = onTogglePlay)
        }
    }
}

/** Entrada al descargador por link. */
@Composable
private fun TarjetaDescargar(descargando: Int, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.cardRadius)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(forma)
            .background(p.surface)
            .border(1.dp, p.border, forma)
            .clickableSinOnda(onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Download, null, tint = p.textPrimary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText("Descargar desde un link", size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            OnixText(
                when (descargando) {
                    0 -> "Canción, playlist o álbum"
                    1 -> "1 descarga en curso"
                    else -> "$descargando descargas en curso"
                },
                size = o.text(13),
                color = p.textSecondary,
                align = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun Seccion(titulo: String, detalle: String?) {
    val o = Onix.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = o.space(3), bottom = o.space(1))) {
        OnixText(titulo, size = o.text(18), color = o.palette.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        if (detalle != null) {
            Spacer(Modifier.height(3.dp))
            OnixText(detalle, size = o.text(13), color = o.palette.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun FilaLocal(
    titulo: String,
    detalle: String,
    canciones: List<Song>,
    onPlay: (List<Song>, Int) -> Unit,
    /** Mantener presionada una canción: su menú (playlist, cola, descargar…). */
    onMantener: ((Song) -> Unit)? = null,
) {
    val o = Onix.current
    val p = o.palette
    Seccion(titulo, detalle)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(canciones, key = { _, s -> s.id }) { i, s ->
            val toque = { onPlay(canciones, i) }
            Column(Modifier.width(136.dp).then(if (onMantener != null) Modifier.toqueSinOnda(toque, { onMantener(s) }) else Modifier.clickableSinOnda(toque))) {
                ArtThumb(s, 136.dp)
                Spacer(Modifier.height(8.dp))
                OnixText(s.title, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                if (s.artist.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    OnixText(s.artist, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun FilaRemota(
    fila: FilaDescubrir,
    sonando: String?,
    tocando: Boolean,
    preparando: String?,
    onEscuchar: (Recomendacion) -> Unit,
    onDescargar: (Recomendacion) -> Unit,
    onMantener: (Recomendacion) -> Unit,
    avances: Map<String, dev.moros.onix.data.Avance> = emptyMap(),
    onDetener: (Recomendacion) -> Unit = {},
) {
    val o = Onix.current
    val p = o.palette
    Seccion(fila.titulo, fila.subtitulo)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(fila.canciones, key = { _, c -> c.clave }) { _, c ->
            val forma = RoundedCornerShape(o.coverRadius + 2.dp)
            val portada = rememberImagenRemota(c.portada)
            val esta = sonando == c.clave
            Column(Modifier.width(136.dp)) {
                Box(
                    Modifier.size(136.dp).clip(forma).background(p.surface).border(1.dp, if (esta) p.textPrimary else p.border, forma)
                        .toqueSinOnda({ onEscuchar(c) }, { onMantener(c) }),
                    contentAlignment = Alignment.Center,
                ) {
                    ImagenSuave(portada, Modifier.fillMaxSize())
                    val cargando = preparando == c.clave
                    val grande = esta || cargando
                    Box(
                        Modifier.align(if (grande) Alignment.Center else Alignment.BottomEnd).padding(8.dp)
                            .size(if (grande) 48.dp else 32.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (cargando) {
                            CircularProgressIndicator(color = Color(0xFFDEDEDE), strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        } else {
                            Icon(
                                if (esta && tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (esta && tocando) "Pausar" else "Escuchar sin descargar",
                                tint = Color(0xFFDEDEDE),
                                modifier = Modifier.size(if (grande) 24.dp else 18.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        OnixText(c.titulo, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(2.dp))
                        OnixText(c.artista, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    }
                    BotonDescargaO(c, avances[c.clave], { onDescargar(c) }, { onDetener(c) }, tam = 32, conFondo = false)
                }
            }
        }
    }
}

/**
 * Un descubrimiento diario: portada grande con sombra oscura abajo, la razón ("Vimos que te gustó X"),
 * título y artista encima. Tocar = escuchar sin descargar; mantener = guardar en una playlist; ⬇ = bajarla.
 */
@Composable
private fun TarjetaDescubrimiento(
    d: dev.moros.onix.data.Descubrimiento,
    esta: Boolean,
    tocando: Boolean,
    cargando: Boolean,
    onEscuchar: () -> Unit,
    onMantener: () -> Unit,
    avance: dev.moros.onix.data.Avance?,
    onDescargar: () -> Unit,
    onDetener: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val c = d.rec
    val forma = RoundedCornerShape(o.cardRadius)
    // Tarjeta de 280 dp: la versión grande (las chicas se verían borrosas aquí).
    val portada = rememberImagenRemota(c.portada, grande = true)
    val claro = Color(0xFFDEDEDE)
    // Al aparecer: la foto se acerca despacio y luego se asienta (empieza un poco ampliada), y el texto
    // llega desvanecido un instante después.
    val acercamiento = remember(c.clave) { androidx.compose.animation.core.Animatable(1.14f) }
    val textoAlfa = remember(c.clave) { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(c.clave, portada != null) {
        if (portada == null) return@LaunchedEffect
        launch { acercamiento.animateTo(1f, androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
        launch { kotlinx.coroutines.delay(300); textoAlfa.animateTo(1f, androidx.compose.animation.core.tween(700)) }
    }
    Box(
        Modifier.size(280.dp).clip(forma).background(p.surface).border(1.dp, if (esta) p.textPrimary else p.border, forma)
            .toqueSinOnda(onEscuchar, onMantener),
    ) {
        ImagenSuave(portada, Modifier.fillMaxSize().graphicsLayer { scaleX = acercamiento.value; scaleY = acercamiento.value })
        Box(
            Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)),
            ),
        )
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)) {
            BotonDescargaO(c, avance, onDescargar, onDetener, tam = 40, conFondo = false)
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp).graphicsLayer { alpha = textoAlfa.value }, verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                OnixText(d.razon, size = o.text(12), color = Color(0xFFB0B0B0), align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                OnixText(c.titulo, size = o.text(18), color = claro, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(2.dp))
                OnixText(c.artista, size = o.text(13), color = Color(0xFFB0B0B0), align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
                if (cargando) {
                    CircularProgressIndicator(color = claro, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                } else {
                    Icon(
                        if (esta && tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (esta && tocando) "Pausar" else "Escuchar sin descargar",
                        tint = claro,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

/** Silueta de una fila de recomendaciones: título y 3 portadas (o tarjetas grandes con [lado] = 280). */
@Composable
internal fun SiluetaFila(lado: Int = 136, circulos: Boolean = false) {
    val o = Onix.current
    Column(Modifier.fillMaxWidth().padding(top = o.space(3))) {
        Silueta(Modifier.padding(start = 16.dp).size(200.dp, 20.dp))
        Spacer(Modifier.height(8.dp))
        Silueta(Modifier.padding(start = 16.dp).size(140.dp, 14.dp))
        Spacer(Modifier.height(o.space(1)))
        Row(Modifier.fillMaxWidth().padding(start = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(if (lado > 200) 2 else 3) {
                Column {
                    Silueta(Modifier.size(lado.dp), if (circulos) CircleShape else RoundedCornerShape(o.coverRadius + 2.dp))
                    if (lado <= 200) {
                        Spacer(Modifier.height(8.dp))
                        Silueta(Modifier.size((lado * 0.7f).dp, 14.dp))
                        Spacer(Modifier.height(6.dp))
                        Silueta(Modifier.size((lado * 0.45f).dp, 12.dp))
                    }
                }
            }
        }
    }
}

/** Silueta de un resultado de búsqueda (misma medida que [FilaResultado]). */
@Composable
internal fun SiluetaResultado() {
    val o = Onix.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Silueta(Modifier.size(48.dp), RoundedCornerShape(o.coverRadius))
        Spacer(Modifier.width(16.dp))
        Column {
            Silueta(Modifier.size(180.dp, 14.dp))
            Spacer(Modifier.height(8.dp))
            Silueta(Modifier.size(110.dp, 12.dp))
        }
    }
}

@Composable
private fun TarjetaCapsula(c: Capsula, cancion: Song?, onPlay: () -> Unit, onBorrar: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.cardRadius)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).border(1.dp, p.borderStrong, forma).background(p.surface, forma)
            .clickableSinOnda(onPlay).padding(o.space(2)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.HourglassEmpty, null, tint = p.textSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            OnixText("Te dejaste esto el ${fecha.format(Date(c.creada))}", size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
            ControlSlot(size = 32, onClick = onBorrar) { Icon(Icons.Filled.Close, "Quitar cápsula", tint = p.textSecondary, modifier = Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (cancion != null) {
                ArtThumb(cancion, 48.dp)
                Spacer(Modifier.width(o.space(2)))
            }
            Column(Modifier.weight(1f)) {
                OnixText(c.titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                if (c.artista.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    OnixText(c.artista, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (c.nota.isNotBlank()) {
            Spacer(Modifier.height(o.space(1)))
            OnixText("“${c.nota}”", size = o.text(14), color = p.textPrimary, align = TextAlign.Start, maxLines = 6, modifier = Modifier.fillMaxWidth())
        }
        if (cancion == null) {
            Spacer(Modifier.height(6.dp))
            OnixText("Ya no está en tu celular", size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Guardar una canción con una nota para que aparezca en Descubrir dentro de un tiempo. */
@Composable
fun CapsulaDialog(song: Song, onCrear: (nota: String, dias: Int) -> Unit, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    var nota by remember { mutableStateOf("") }
    var dias by remember { mutableIntStateOf(30) }
    val opciones = listOf(7 to "1 semana", 30 to "1 mes", 182 to "6 meses", 365 to "1 año")
    OnixDialog(onDismiss) {
        OnixText("Cápsula del tiempo", size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        OnixText(song.title, size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(o.space(2)))
        OnixField(nota, { nota = it.tomar(280) }, "Una nota para tu yo del futuro", unaLinea = false)
        Spacer(Modifier.height(o.space(2)))
        OnixText("Que aparezca en", size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            opciones.forEach { (d, nombre) ->
                val elegido = d == dias
                Box(
                    Modifier.weight(1f).height(40.dp)
                        .border(if (elegido) 2.dp else 1.dp, if (elegido) p.textPrimary else p.border, RoundedCornerShape(o.cardRadius))
                        .clickableSinOnda { dias = d },
                    contentAlignment = Alignment.Center,
                ) { OnixText(nombre, size = o.text(12), color = if (elegido) p.textPrimary else p.textSecondary, weight = FontWeight.Medium) }
            }
        }
        Spacer(Modifier.height(o.space(3)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
            BotonDialogo("Cancelar", principal = false, modifier = Modifier.weight(1f), onClick = onDismiss)
            BotonDialogo("Guardar", principal = true, modifier = Modifier.weight(1f)) { onCrear(nota.trim(), dias) }
        }
    }
}

/** Campo para buscar en internet (se busca al darle "Buscar" en el teclado, no mientras escribes). */
@Composable
private fun CampoBuscar(
    consulta: String,
    onChange: (String) -> Unit,
    onBuscar: () -> Unit,
    onLimpiar: () -> Unit,
    activa: Boolean,
    onDictar: () -> Unit = {},
    onReconocer: () -> Unit = {},
    /** Al aparecer, el campo toma el foco y abre el teclado (buscador abierto del Explorar nuevo). */
    enfocar: Boolean = false,
) {
    val o = Onix.current
    val p = o.palette
    val teclado = LocalSoftwareKeyboardController.current
    val foco = remember { androidx.compose.ui.focus.FocusRequester() }
    if (enfocar) LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    val forma = RoundedCornerShape(o.cardRadius)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .heightIn(min = 56.dp)
            .background(p.surface, forma)
            .border(1.dp, if (activa) p.borderStrong else p.border, forma)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (consulta.isEmpty()) {
                OnixText("Canciones, artistas, álbumes…", size = o.text(15), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
            BasicTextField(
                value = consulta,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = o.bodyFont, fontSize = o.text(15), color = p.textPrimary),
                cursorBrush = SolidColor(p.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { teclado?.hide(); onBuscar() }),
                modifier = Modifier.fillMaxWidth().focusRequester(foco),
            )
        }
        if (consulta.isNotEmpty() || activa) {
            ControlSlot(onClick = onLimpiar) { Icon(Icons.Filled.Close, "Borrar búsqueda", tint = p.textSecondary, modifier = Modifier.size(20.dp)) }
        } else {
            ControlSlot(onClick = onDictar) { Icon(Icons.Outlined.Mic, "Buscar con la voz", tint = p.textSecondary, modifier = Modifier.size(20.dp)) }
            ControlSlot(onClick = onReconocer) { Icon(Icons.Outlined.GraphicEq, "¿Qué canción suena?", tint = p.textSecondary, modifier = Modifier.size(20.dp)) }
        }
    }
}

/** Un resultado de la búsqueda: portada, título, artista · duración y ⬇. */
@Composable
internal fun FilaResultado(
    c: Recomendacion,
    esta: Boolean,
    tocando: Boolean,
    cargando: Boolean,
    onEscuchar: () -> Unit,
    onMantener: () -> Unit,
    onDescargar: () -> Unit,
    avance: dev.moros.onix.data.Avance? = null,
    onDetener: () -> Unit = {},
) = FilaDeBusqueda(c, esta, tocando, cargando, onEscuchar, onMantener, onDescargar, avance, onDetener)

@Composable
private fun FilaDeBusqueda(
    c: Recomendacion,
    esta: Boolean,
    tocando: Boolean,
    cargando: Boolean,
    onEscuchar: () -> Unit,
    onMantener: () -> Unit,
    onDescargar: () -> Unit,
    avance: dev.moros.onix.data.Avance? = null,
    onDetener: () -> Unit = {},
    tamPortada: Int = 48,
    version: String? = null,
) {
    val o = Onix.current
    val p = o.palette
    val portada = rememberImagenRemota(c.portada)
    Row(
        Modifier
            .fillMaxWidth()
            .toqueSinOnda(onEscuchar, onMantener)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(tamPortada.dp).clip(RoundedCornerShape(o.coverRadius)).background(p.surface), contentAlignment = Alignment.Center) {
            ImagenSuave(portada, Modifier.fillMaxSize())
            if (cargando) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFFDEDEDE), strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
            } else if (esta) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                    Icon(if (tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color(0xFFDEDEDE), modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(c.titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            val linea = listOf(version.orEmpty(), c.artista, if (c.duracion > 0) tiempo(c.duracion * 1000L) else "").filter { it.isNotBlank() }.joinToString(" · ")
            if (linea.isBlank()) {
                OnixText("Sin datos del artista", size = o.text(13), color = p.textSecondary)
            } else {
                OnixText(linea, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
        }
        BotonDescargaO(c, avance, onDescargar, onDetener, tam = 40, conFondo = false)
    }
}

/** Las 4 entradas de arriba de Explorar, en 2×2: Lanzamientos, Rankings, Ánimo y géneros, Descargar. */
@Composable
private fun TarjetasExplorar(descargando: Int, onAbrir: (String) -> Unit, onDescargar: (() -> Unit)?) {
    val o = Onix.current
    val p = o.palette
    val tarjetas = listOf(
        Triple("lanzamientos", "Nuevos lanzamientos", Icons.Outlined.NewReleases),
        Triple("rankings", "Rankings", Icons.AutoMirrored.Outlined.TrendingUp),
        Triple("animos", "Ánimo y géneros", Icons.Outlined.Mood),
        Triple("descargar", if (descargando > 0) "Descargando ($descargando)" else "Descargar", Icons.Outlined.Download),
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tarjetas.chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                par.forEach { (clave, nombre, icono) ->
                    val forma = RoundedCornerShape(o.cardRadius)
                    Row(
                        Modifier.weight(1f).height(56.dp).tocableHundido({ if (clave == "descargar") onDescargar?.invoke() else onAbrir(clave) }, hundir = 0.96f)
                            .clip(forma).background(p.surface).border(1.dp, p.border, forma)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icono, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        OnixText(nombre, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, maxLines = 1, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Una playlist de YouTube: portada cuadrada, nombre y autor. */
@Composable
internal fun TarjetaLista(l: dev.moros.onix.data.ListaYt, modifier: Modifier, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.coverRadius + 2.dp)
    val (portada, sinPortada) = dev.moros.onix.data.rememberImagenRemotaOFallo(l.portada)
    Column(modifier.tocableHundido(onClick, hundir = 0.96f)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(forma).background(p.surface).border(1.dp, p.border, forma), contentAlignment = Alignment.Center) {
            // Si YouTube no dio portada (o no se pudo bajar): collage de sus primeras canciones, como tus playlists.
            if (sinPortada) CollageLista(l) else ImagenSuave(portada, Modifier.fillMaxSize())
            // Se está terminando de leer para abrirla.
            if (ListasYt.abriendo == l.id) {
                Box(Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFFDEDEDE), strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(l.titulo, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(2.dp))
        OnixText(
            listOf(l.autor, if (l.canciones.isNotEmpty()) "${l.canciones.size} canciones" else "").filter { it.isNotBlank() }.joinToString(" · "),
            size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Las portadas de las primeras 4 canciones de una lista (2×2); con menos de 4, la primera sola. */
@Composable
private fun CollageLista(l: dev.moros.onix.data.ListaYt) {
    val urls = l.canciones.mapNotNull { it.portada }.distinct().take(4)
    if (urls.size < 4) {
        ImagenSuave(rememberImagenRemota(urls.firstOrNull()), Modifier.fillMaxSize())
        return
    }
    Column(Modifier.fillMaxSize()) {
        urls.chunked(2).forEach { fila ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                fila.forEach { u -> ImagenSuave(rememberImagenRemota(u), Modifier.weight(1f).fillMaxSize()) }
            }
        }
    }
}

/** Silueta de una cuadrícula de playlists (2 columnas). */
@Composable
private fun SiluetaCuadricula() {
    val o = Onix.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(3) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(2) {
                    Column(Modifier.weight(1f)) {
                        Silueta(Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(o.coverRadius + 2.dp))
                        Spacer(Modifier.height(8.dp))
                        Silueta(Modifier.fillMaxWidth(0.8f).height(14.dp))
                        Spacer(Modifier.height(6.dp))
                        Silueta(Modifier.fillMaxWidth(0.5f).height(12.dp))
                    }
                }
            }
        }
    }
}

/**
 * Una fila de recomendaciones en columnas de 4 canciones que se deslizan a los lados (como YouTube Music),
 * con "Reproducir todo" arriba.
 */
@Composable
private fun FilaEnColumnas(
    fila: FilaDescubrir,
    sonando: String?,
    tocando: Boolean,
    preparando: String?,
    onEscuchar: (Recomendacion) -> Unit,
    onDescargar: (Recomendacion) -> Unit,
    onMantener: (Recomendacion) -> Unit,
    avances: Map<String, dev.moros.onix.data.Avance>,
    onDetener: (Recomendacion) -> Unit,
    onReproducirTodo: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    // Cada columna deja asomar la siguiente (así se nota que se desliza).
    val ancho = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 56).dp
    EncabezadoExplorar(fila.titulo, fila.subtitulo, accion = "Reproducir todo",
        onAbrir = if (fila.canciones.any { it.ytId != null }) onReproducirTodo else null)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(fila.canciones.distinctBy { it.clave }.chunked(4), key = { col -> "col-" + col.first().clave }) { col ->
            Column(Modifier.width(ancho)) {
                col.forEach { c ->
                    val esta = sonando == c.clave
                    val portada = rememberImagenRemota(c.portada)
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).toqueSinOnda({ onEscuchar(c) }, { onMantener(c) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(o.coverRadius)).background(p.surface), contentAlignment = Alignment.Center) {
                            ImagenSuave(portada, Modifier.fillMaxSize())
                            if (preparando == c.clave || esta) {
                                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                                    if (preparando == c.clave) {
                                        CircularProgressIndicator(color = Color(0xFFDEDEDE), strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                    } else {
                                        Icon(if (tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color(0xFFDEDEDE), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            OnixText(c.titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(2.dp))
                            OnixText(c.artista, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                        }
                        BotonDescargaO(c, avances[c.clave], { onDescargar(c) }, { onDetener(c) }, tam = 40, conFondo = false)
                    }
                }
            }
        }
    }
}

/** Radios de tus artistas: por cada artista semilla, sus canciones de "Más de X" intercaladas con "Porque escuchas X". */
internal fun radiosDeArtistas(filas: List<FilaDescubrir>): List<Pair<String, List<Recomendacion>>> =
    filas.filter { it.artistaSemilla != null }.groupBy { it.artistaSemilla!! }.map { (artista, fs) ->
        val propias = fs.filter { it.delMismo }.flatMap { it.canciones }
        val parecidas = fs.filterNot { it.delMismo }.flatMap { it.canciones }
        val mezcla = mutableListOf<Recomendacion>()
        val largo = maxOf(propias.size, parecidas.size)
        for (i in 0 until largo) {
            propias.getOrNull(i)?.let { mezcla += it }
            parecidas.getOrNull(i * 2)?.let { mezcla += it }
            parecidas.getOrNull(i * 2 + 1)?.let { mezcla += it }
        }
        artista to (mezcla + parecidas).distinctBy { it.clave }
    }.filter { it.second.size >= 5 }

/** Tarjeta de radio: foto del artista (si se consigue) o una portada, con sombra y "Radio de X". */
@Composable
private fun TarjetaRadio(artista: String, recs: List<Recomendacion>, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val canal = recs.firstOrNull { normalTextoUi(it.artista).contains(normalTextoUi(artista)) && it.canal != null }?.canal
    val inicialFoto = remember(canal) { canal?.let { dev.moros.onix.data.FotosDeArtista.enMemoria(it)?.ifEmpty { null } } }
    val foto by produceState(inicialFoto, canal) {
        value = inicialFoto
        if (inicialFoto == null && canal != null) value = dev.moros.onix.data.FotosDeArtista.foto(context, canal)
    }
    val imagen = rememberImagenRemota(foto ?: recs.first().portada)
    val forma = RoundedCornerShape(o.coverRadius + 2.dp)
    Column(Modifier.width(160.dp).tocableHundido(onClick, hundir = 0.96f)) {
        Box(Modifier.size(160.dp).clip(forma).background(p.surface).border(1.dp, p.border, forma)) {
            ImagenSuave(imagen, Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)),
                ),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                OnixText("RADIO", size = o.text(11), color = Color(0xFFB0B0B0), letterSpacing = 2.sp, weight = FontWeight.Medium, align = TextAlign.Start)
                Spacer(Modifier.height(2.dp))
                OnixText(artista, size = o.text(16), color = Color(0xFFDEDEDE), weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 2)
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(
            recs.map { dev.moros.onix.data.artistaPrincipal(it.artista) }.distinct().take(3).joinToString(", "),
            size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun normalTextoUi(t: String) = dev.moros.onix.data.normalTexto(t)


/** Colores apagados para la franja de cada ánimo o género (nunca el rojo del acento). */
private val coloresAnimo = listOf(
    0xFF4A6FA5, 0xFF4F7A55, 0xFFA8693A, 0xFF6E5A9A, 0xFF9A5A7E, 0xFFA8924A, 0xFF4A8A85, 0xFF7A7A7A, 0xFF5A7FA8, 0xFF8A6A4A,
).map { Color(it) }

/** Sección de ánimos o géneros: título y tarjetas en 2 columnas con una franja de color a la izquierda. */
@Composable
private fun CuadriculaAnimos(titulo: String, nombres: List<String>, onElegir: (String) -> Unit) {
    val o = Onix.current
    val p = o.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        OnixText(titulo, size = o.text(20), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(top = o.space(3), bottom = o.space(2)))
        nombres.chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                par.forEach { n ->
                    val forma = RoundedCornerShape(8.dp)
                    Row(
                        Modifier.weight(1f).height(64.dp).tocableHundido({ onElegir(n) }, hundir = 0.96f).clip(forma).background(p.surface),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(6.dp).fillMaxSize().background(coloresAnimo[Math.floorMod(n.hashCode(), coloresAnimo.size)]))
                        Spacer(Modifier.width(16.dp))
                        OnixText(n, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, maxLines = 1, modifier = Modifier.weight(1f).padding(end = 8.dp))
                    }
                }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun <T> List<T>.priorizar(indice: Int?): List<T> =
    if (indice == null || indice == 0) this else toMutableList().apply { add(0, removeAt(indice)) }
