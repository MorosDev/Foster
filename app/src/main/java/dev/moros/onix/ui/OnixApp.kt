package dev.moros.onix.ui

import dev.moros.onix.theme.ConTema
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import dev.moros.onix.data.EstadoDescarga
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.moros.onix.data.DeleteStep
import dev.moros.onix.data.FileOps
import dev.moros.onix.data.LibraryPrefs
import dev.moros.onix.data.MusicLibrary
import dev.moros.onix.data.Orden
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.imagenPropia
import dev.moros.onix.data.imagenesPropias
import dev.moros.onix.data.PlaylistStore
import dev.moros.onix.data.Descargador
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.comoMix
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.hayInternet
import dev.moros.onix.data.ArchivoOnix
import dev.moros.onix.data.PartesExportar
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.PerfilStore
import dev.moros.onix.data.Respaldo
import dev.moros.onix.data.carpetasSugeridas
import dev.moros.onix.data.nombreDeCarpeta
import dev.moros.onix.data.resolverCanciones
import dev.moros.onix.data.contarEscuchas
import dev.moros.onix.data.ordenar
import dev.moros.onix.theme.ThemeStore
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import java.util.UUID
import dev.moros.onix.data.QueueStore
import dev.moros.onix.data.Song
import dev.moros.onix.playback.OnixPlayer
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.OnixTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val permisoAudio: String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

/** Raíz de la app: permiso, biblioteca, reproductor y menú. */
@Composable
fun OnixApp(
    theme: OnixTheme,
    player: OnixPlayer,
    prefs: LibraryPrefs,
    themes: ThemeStore,
    /** Link que llegó al compartir desde otra app (YouTube, navegador…). */
    linkEntrante: String?,
    onLinkUsado: () -> Unit,
    /** Atajo del ícono de Foster (mantener presionado): ALEATORIO, FAVORITAS, CONTINUAR o BUSCAR. */
    atajo: String? = null,
    onAtajoUsado: () -> Unit = {},
    /** Link de Foster que alguien te mandó (https://morosdev.github.io/c/?v=…&t=…&a=…). */
    cancionCompartida: android.net.Uri? = null,
    onCancionCompartidaUsada: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var permitido by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permisoAudio) == PackageManager.PERMISSION_GRANTED,
        )
    }
    // El permiso de la música ya NO se pide al entrar: se puede escuchar todo con internet sin darlo.
    // Se pide desde el aviso dentro de la app, desde Biblioteca o al querer descargar (y entonces la descarga sigue sola).
    var accionConPermiso by remember { mutableStateOf<(() -> Unit)?>(null) }
    var avisoPermisoCerrado by remember { mutableStateOf(AvisoPermisoSesion.cerrado) }
    var hojaPermiso by remember { mutableStateOf(false) }
    var revisarActualizacion by remember { mutableStateOf(0) }
    // "Seleccionar varias" desde una canción de una playlist abierta: la selección se hace DENTRO de la playlist.
    var seleccionarEnPlaylist by remember { mutableStateOf<Long?>(null) }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitido = it
        if (it) accionConPermiso?.invoke()
        accionConPermiso = null
    }
    /** Hace [accion] si ya hay permiso; si no, primero explica para qué es y lo pide. */
    fun conPermiso(accion: () -> Unit) {
        if (permitido) accion() else { accionConPermiso = accion; hojaPermiso = true }
    }
    // null mientras se lee el ajuste, para no mostrar la bienvenida un instante por error.
    val bienvenidaVista by prefs.welcomeSeen.collectAsState(initial = null)

    var songs by remember { mutableStateOf<List<Song>?>(null) }
    var recargas by remember { mutableIntStateOf(0) }
    val incluirWhatsApp by prefs.incluirWhatsApp.collectAsState(initial = false)
    val detenerAlCerrar by prefs.detenerAlCerrar.collectAsState(initial = false)
    val alTerminar by prefs.alTerminar.collectAsState(initial = dev.moros.onix.data.AlTerminar.SEGUIR)
    val entreCanciones by prefs.entreCanciones.collectAsState(initial = dev.moros.onix.data.EntreCanciones.CORTE)
    val segundosFundido by prefs.segundosFundido.collectAsState(initial = 3)
    val orden by prefs.orden.collectAsState(initial = Orden.TITULO)
    // Veces que se escuchó cada canción (para "Más escuchadas"); se relee junto con la biblioteca.
    var escuchas by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    /** El registro completo de escuchas (para armar los mixes que sigues como playlist). */
    var registroApp by remember { mutableStateOf<List<dev.moros.onix.data.Escucha>>(emptyList()) }

    // Recomendaciones de internet desde que abre la app (aunque estés en la Biblioteca): primero lo guardado la vez
    // pasada (al instante, aunque sea viejo), luego lo nuevo en silencio. Después se adelantan fotos de artistas y
    // portadas, para que Inicio y Explorar ya estén llenos al llegar.
    LaunchedEffect(Unit) {
        // Primero lo de hasta arriba del Inicio: es lo primero que se ve.
        dev.moros.onix.data.Recomendaciones.cargarGuardadas(context)
        dev.moros.onix.data.AparienciaMix.cargar(context)
        dev.moros.onix.data.Ediciones.cargar(context)
        dev.moros.onix.data.Estrenos.cargarGuardados(context)
        dev.moros.onix.data.ListasYt.precargar(context)
    }
    LaunchedEffect(songs != null) {
        val bib = songs ?: return@LaunchedEffect
        if ((bib.isEmpty() && !dev.moros.onix.data.GustosArranque.hay(context)) || !hayInternet(context)) return@LaunchedEffect
        // En un celular económico se deja que la app termine de abrir antes de arrancar yt-dlp.
        if (dev.moros.onix.data.Rendimiento.ligero) delay(2500)
        // Las semillas salen del algoritmo: se calcula antes si aún no está.
        if (dev.moros.onix.data.Gusto.enMemoria == null) {
            val favs = prefs.favorites.first()
            val acciones = dev.moros.onix.data.Acciones.todas(context)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                dev.moros.onix.data.Gusto.calcular(registroApp, bib, favs, PlaylistStore.get(context).playlists.value.flatMap { it.canciones }.toSet(),
                    dev.moros.onix.data.GustosArranque.artistas(context), dev.moros.onix.data.NoMeInteresa.claves(context), acciones)
            }
        }
        val filas = dev.moros.onix.data.Recomendaciones.filas(context, registroApp, bib)
            .ifEmpty { dev.moros.onix.data.Recomendaciones.enMemoria.orEmpty() }
        // Lo demás (portadas, fotos, playlists de Explorar) solo se adelanta si conviene: en un celular económico,
        // con Wi-Fi o cargando. Si no, se trae cuando abres Explorar.
        if (!dev.moros.onix.data.Rendimiento.puedeAdelantar(context)) return@LaunchedEffect
        dev.moros.onix.data.mezclaDeFilas(filas).take(24).forEach { r -> r.portada?.let { dev.moros.onix.data.ImagenRemota.cargarLista(it) } }
        dev.moros.onix.data.artistasRecomendados(filas, bib).forEach { a -> a.canal?.let { dev.moros.onix.data.FotosDeArtista.foto(context, it) } }
        // Las secciones de playlists de Explorar también se adelantan (se guardan 24 h).
        dev.moros.onix.data.ListasYt.pedir(context, dev.moros.onix.data.Categorias.RANKINGS)
        dev.moros.onix.data.ListasYt.pedir(context, dev.moros.onix.data.Categorias.LANZAMIENTOS)
        dev.moros.onix.data.ListasYt.pedir(context, dev.moros.onix.data.Categorias.comunidad(dev.moros.onix.data.topArtistas(registroApp, bib, 6)))
    }

    // Se vuelve a leer la biblioteca al regresar a la app y cuando cambia el almacenamiento.
    // Si llegan varios cambios seguidos, solo cuenta el último (la pausa corta los agrupa).
    LaunchedEffect(permitido, recargas, incluirWhatsApp) {
        if (!permitido) {
            // Sin permiso no hay música del celular, pero la app funciona igual (todo lo de internet y tu historial).
            val leido = PlayLog(context).all()
            registroApp = leido
            escuchas = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { contarEscuchas(leido) }
            if (songs == null) songs = emptyList()
            return@LaunchedEffect
        }
        if (recargas > 0) delay(400)
        val leido = PlayLog(context).all()
        // Todo fuera del hilo de la pantalla: al regresar a la app ya no se traba mientras se relee.
        val conteo = if (leido === registroApp && escuchas.isNotEmpty()) escuchas else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { contarEscuchas(leido) }
        registroApp = leido
        escuchas = conteo
        // Lo que editaste en Foster (título, artista, álbum) va encima de lo del archivo.
        val nuevas = MusicLibrary.load(context, incluirWhatsApp).let { lista ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { lista.map { dev.moros.onix.data.Metadatos.aplicar(context, it) } }
        }
        // Si nada cambió no se reemplaza: así no se rehace en cadena todo lo que depende de la biblioteca.
        // Reconocer tus canciones si cambiaron de ID (volviste a descargar tu música): playlists y favoritas se
        // reconectan solas con la misma canción (título, artista y duración). Ver data/Huellas.kt.
        runCatching {
            val tienda = PlaylistStore.get(context)
            val favs = prefs.favorites.first()
            val usadas = tienda.playlists.value.flatMap { it.canciones }.filter { it >= 0 }.toSet() + favs
            val cambios = dev.moros.onix.data.Huellas.reconocer(context, nuevas, usadas)
            cambios.forEach { (viejo, nuevo) ->
                tienda.reemplazar(viejo, nuevo)
                if (viejo in favs) { prefs.setFavorite(nuevo, true); prefs.setFavorite(viejo, false) }
            }
            if (cambios.isNotEmpty()) android.util.Log.i("Foster", "Canciones re-encontradas con otro ID: ${cambios.size}")
        }
        if (nuevas != songs) {
            songs = nuevas
            player.keepOnly(nuevas.map { it.id }.toSet())
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_START) recargas++
        }
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observador) }
    }
    DisposableEffect(permitido) {
        val observador = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                recargas++
            }
        }
        if (permitido) {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observador,
            )
        }
        onDispose { context.contentResolver.unregisterContentObserver(observador) }
    }

    val state by player.state.collectAsState()

    // Retomar donde te quedaste: una vez por apertura, cuando ya hay biblioteca y conexión.
    val conectado by player.connected.collectAsState()
    var restaurado by remember { mutableStateOf(false) }
    LaunchedEffect(conectado, songs) {
        val biblioteca = songs
        if (conectado && biblioteca != null && !restaurado) {
            restaurado = true
            player.restoreIfEmpty(biblioteca, QueueStore(context).load())
        }
    }
    // Corazón optimista: se pinta al instante con lo tocado y se guarda por detrás. Cuando lo guardado ya
    // coincide, el cambio pendiente se olvida.
    val favoritosGuardados by prefs.favorites.collectAsState(initial = emptySet())
    var favoritosPendientes by remember { mutableStateOf(mapOf<Long, Boolean>()) }
    LaunchedEffect(favoritosGuardados) {
        favoritosPendientes = favoritosPendientes.filter { (id, quiere) -> (id in favoritosGuardados) != quiere }
    }
    val favoritos = remember(favoritosGuardados, favoritosPendientes) {
        if (favoritosPendientes.isEmpty()) favoritosGuardados
        else favoritosGuardados + favoritosPendientes.filterValues { it }.keys - favoritosPendientes.filterValues { !it }.keys
    }
    // Lo que cuesta (mixes, respaldo) no se rehace en cada toque del corazón: espera a que dejes de tocar.
    var favoritosQuietos by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(favoritos) {
        if (favoritosQuietos.isNotEmpty() || favoritos.isEmpty()) delay(1200)
        favoritosQuietos = favoritos
    }
    fun alternarFavorito(id: Long) {
        val quiere = id !in favoritos
        favoritosPendientes = favoritosPendientes + (id to quiere)
        scope.launch { prefs.setFavorite(id, quiere) }
    }

    // Biblioteca en el orden elegido; las playlists usan su propio orden.
    val ordenadas = remember(songs, orden, escuchas) { songs?.let { ordenar(it, orden, escuchas) } }
    val porId = remember(songs) { songs.orEmpty().associateBy { it.id } }
    val porCarpeta = remember(songs) { songs.orEmpty().groupBy { it.carpeta } }
    val store = remember { PlaylistStore.get(context) }
    // El algoritmo (Gusto) para toda la app: se recalcula de fondo cuando cambia lo que escuchas, tus favoritas, tus
    // playlists o lo que marcaste "No me interesa". Inicio, "Para ti", la radio y los mixes leen lo último calculado.
    val playlistsGusto by store.playlists.collectAsState()
    LaunchedEffect(registroApp.size, songs?.size, favoritosQuietos, playlistsGusto.sumOf { it.canciones.size }, dev.moros.onix.data.NoMeInteresa.version) {
        val bib = songs ?: return@LaunchedEffect
        delay(800)
        val acciones = dev.moros.onix.data.Acciones.todas(context)
        val etiquetas = dev.moros.onix.data.EtiquetasMb.cargar(context)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val perfil = dev.moros.onix.data.Gusto.calcular(registroApp, bib, favoritosQuietos, playlistsGusto.flatMap { it.canciones }.toSet(),
                dev.moros.onix.data.GustosArranque.artistas(context), dev.moros.onix.data.NoMeInteresa.claves(context), acciones)
            dev.moros.onix.data.Nucleos.calcular(perfil, etiquetas)
        }
        // "¿Le atina Foster?": qué pasó con lo que te recomendó (ajusta el descubrir, las etiquetas y las pausas).
        dev.moros.onix.data.Aciertos.calcular(context, registroApp, bib, acciones)
    }
    // Etiquetas de MusicBrainz de tus artistas (para los núcleos): de fondo, un rato después de abrir y sin prisa
    // (1 por segundo, máximo 40 por vuelta; lo ya pedido se guarda para siempre).
    LaunchedEffect(songs != null) {
        if (songs == null) return@LaunchedEffect
        delay(25_000)
        if (!hayInternet(context)) return@LaunchedEffect
        val perfil = dev.moros.onix.data.Gusto.enMemoria ?: return@LaunchedEffect
        val artistas = (perfil.topArtistas(60) + dev.moros.onix.data.GustosArranque.artistas(context)).distinct()
        dev.moros.onix.data.EtiquetasMb.llenar(context, artistas, dev.moros.onix.data.GustosArranque.generos(context))
        // Luego, artistas que Foster te podría recomendar (los de las radios de tus canciones), los que más salen primero:
        // así se sabe si caen en tus núcleos. Pocos por vuelta; se van juntando con los días.
        val candidatos = dev.moros.onix.data.Recomendaciones.enMemoria.orEmpty().flatMap { f -> f.canciones.map { it.artista } }
            .groupingBy { dev.moros.onix.data.artistaPrincipal(it) }.eachCount().entries
            .filter { perfil.deArtista(it.key) == null }.sortedByDescending { it.value }.map { it.key }
        // Una vez al día: son hasta 25 consultas con pausas, casi un minuto de red despierta, y antes era en cada apertura.
        val turno = context.getSharedPreferences("etiquetas", android.content.Context.MODE_PRIVATE)
        if (candidatos.isNotEmpty() && turno.getString("candidatos", null) != dev.moros.onix.data.DelDia.hoy()) {
            turno.edit().putString("candidatos", dev.moros.onix.data.DelDia.hoy()).apply()
            dev.moros.onix.data.EtiquetasMb.llenar(context, candidatos, dev.moros.onix.data.GustosArranque.generos(context), maximo = 25)
        }
        val etiquetas = dev.moros.onix.data.EtiquetasMb.cargar(context)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            dev.moros.onix.data.Nucleos.calcular(dev.moros.onix.data.Gusto.enMemoria ?: perfil, etiquetas)
        }
    }
    val todasLasPlaylists by store.playlists.collectAsState()
    // Sin internet, las playlists que son 100 % de internet no se muestran (las mixtas sí, con lo descargado).
    val enLinea = dev.moros.onix.data.rememberHayInternet()
    // El aviso de "Sin conexión" / "De vuelta en línea" (ver AvisoConexion). Nunca se cambia de pestaña solo.
    LaunchedEffect(enLinea) {
        if (Conexion.actualizar(enLinea)) {
            Conexion.deVuelta = true
            delay(2_500)
            Conexion.deVuelta = false
        }
    }
    val playlists = remember(todasLasPlaylists, enLinea) {
        if (enLinea) todasLasPlaylists else todasLasPlaylists.filterNot { pl -> pl.carpeta == null && pl.canciones.isNotEmpty() && pl.canciones.all { it < 0 } }
    }
    // ── La edición de Inicio (ver data/Edicion.kt): se arma una vez al día y no se mueve mientras usas la app ──
    val filasInternet = dev.moros.onix.data.Recomendaciones.enMemoria
    val comunidadViva = dev.moros.onix.data.ListasYt.estado["comunidad"]
    fun insumosEdicion() = dev.moros.onix.data.InsumosEdicion(
        registro = registroApp, biblioteca = songs.orEmpty(), porId = porId, favoritos = favoritosQuietos,
        playlists = todasLasPlaylists, filas = filasInternet, comunidad = comunidadViva,
        comunidadCargando = dev.moros.onix.data.ListasYt.cargando("comunidad"), enLinea = enLinea,
    )
    // Al tener la biblioteca, al regresar a la app (por si cambió el día o la parte del día) y cuando llega lo de internet que le
    // faltaba. Si nada de eso aplica, no hace nada.
    LaunchedEffect(songs, registroApp, filasInternet, comunidadViva, enLinea) {
        if (songs == null) return@LaunchedEffect
        // La primera vez (sin edición de hoy) se arma ya: Inicio la está esperando con siluetas.
        if (dev.moros.onix.data.Ediciones.actual?.base == dev.moros.onix.data.Ediciones.baseAhora()) delay(300)
        dev.moros.onix.data.Ediciones.asegurar(context, insumosEdicion())
    }
    // Playlists que siguen una de YouTube: una vez al día se vuelven a leer (de fondo). Las que ya tienes descargadas
    // entran como tu archivo; las demás, de internet.
    LaunchedEffect(songs != null, todasLasPlaylists.count { it.ytLista != null }) {
        val bib = songs ?: return@LaunchedEffect
        val porClave = bib.associateBy { dev.moros.onix.data.normalTexto(it.title) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it.artist)) }
        todasLasPlaylists.filter { it.ytLista != null && System.currentTimeMillis() - it.sincronizada > 24 * 60 * 60 * 1000L }.forEach { pl ->
            if (!hayInternet(context) || !dev.moros.onix.data.Rendimiento.puedeAdelantar(context)) return@LaunchedEffect
            val lista = dev.moros.onix.data.ListasYt.leerLista(context, pl.ytLista!!, 50) ?: return@forEach
            val ids = mutableListOf<Long>()
            val remotas = mutableListOf<dev.moros.onix.data.CancionGuardada>()
            lista.canciones.forEach { r ->
                val propia = porClave[dev.moros.onix.data.normalTexto(r.titulo) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(r.artista))]
                if (propia != null) ids += propia.id else {
                    val s = Remotas.registrar(r)
                    ids += s.id
                    Remotas.guardada(s)?.let { remotas += it }
                }
            }
            if (ids.isNotEmpty()) store.actualizarDeYoutube(pl.id, ids.distinct(), remotas.distinctBy { it.ytId })
        }
    }
    val edicion = dev.moros.onix.data.Ediciones.actual
    // Los mixes de la edición: también son los de las playlists que siguen un mix ("que se actualice cada día").
    val mixesEdicion = remember(edicion, porId) { edicion?.let { dev.moros.onix.data.Ediciones.mixesDe(it, porId) }.orEmpty() }
    // Un mix que sigues y que esta edición no trae (lo guardaste después): se arma aparte, solo ese.
    val faltantes = remember(todasLasPlaylists, mixesEdicion) {
        todasLasPlaylists.mapNotNull { it.mixId }.filter { id -> mixesEdicion.none { it.id == id } }.toSet()
    }
    val mixesExtra = rememberEnFondo<List<dev.moros.onix.data.Mix>>("mixes-faltantes", listOf(faltantes, edicion?.base, songs), emptyList()) {
        if (faltantes.isEmpty()) emptyList() else {
            val fijos = faltantes.filter { it.startsWith("artista:") }.map { it.removePrefix("artista:") }.toSet()
            dev.moros.onix.data.armarMixes(registroApp, songs.orEmpty(), porId, favoritosQuietos, artistasFijos = fijos)
                .filter { it.id in faltantes }
        }
    }
    val mixesHoy = mixesEdicion + mixesExtra
    fun cancionesDe(pl: Playlist): List<Song> =
        if (pl.mixId != null) mixesHoy.firstOrNull { it.id == pl.mixId }?.canciones.orEmpty() else resolverCanciones(pl, porId, porCarpeta)

    val perfilStore = remember { PerfilStore(context) }
    val perfil by perfilStore.perfil.collectAsState(initial = Perfil())
    val ignoradas by prefs.carpetasIgnoradas.collectAsState(initial = emptySet())
    val sugerencias = remember(porCarpeta, playlists, ignoradas) { carpetasSugeridas(porCarpeta, playlists, ignoradas) }

    // Respaldo automático en Documentos/Foster: un momento después de cada cambio.
    var guardadas by remember { mutableStateOf(false) }
    LaunchedEffect(todasLasPlaylists, songs, favoritosQuietos) {
        if (songs == null || (todasLasPlaylists.isEmpty() && favoritos.isEmpty())) return@LaunchedEffect
        // Con fotos propias el archivo pesa varios MB y se escribe entero: tras el primero, se juntan los cambios de
        // medio minuto en uno. Si la app se cierra antes, se escribe al volver a abrirla.
        delay(if (guardadas && todasLasPlaylists.any { it.imagenesPropias.isNotEmpty() }) 30_000 else 1_500)
        guardadas = Respaldo.guardarAuto(context, todasLasPlaylists, ::cancionesDe, porId, favoritosQuietos)
    }

    // Playlist abierta (se recuerda la última para que la animación de salida tenga qué mostrar).
    var abierta by rememberSaveable { mutableStateOf<String?>(null) }
    var ultimaAbierta by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(abierta) { if (abierta != null) ultimaAbierta = abierta }
    // Si se borra la playlist abierta, se cierra.
    LaunchedEffect(playlists, abierta) {
        if (abierta != null && playlists.none { it.id == abierta }) abierta = null
    }

    var agregarAPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var editor by remember { mutableStateOf<EditorPlaylist?>(null) }
    var menuPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var borrarPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var elegirPara by remember { mutableStateOf<Playlist?>(null) }
    var showOrden by remember { mutableStateOf(false) }
    var showPerfil by remember { mutableStateOf(false) }
    var archivoAbierto by remember { mutableStateOf<ArchivoOnix?>(null) }
    var porGuardar by remember { mutableStateOf<ArchivoOnix?>(null) }
    var verQuitadas by remember { mutableStateOf<Playlist?>(null) }
    var showDescargar by remember { mutableStateOf(false) }
    var pestana by rememberSaveable { mutableStateOf(Pestana.INICIO) }
    val estadoPestanas = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var mixAbierto by remember { mutableStateOf<dev.moros.onix.data.Mix?>(null) }
    /** Páginas de artista abiertas, una sobre otra ("Los fans también escuchan" abre otra; atrás regresa). */
    var pilaArtistas by remember { mutableStateOf<List<dev.moros.onix.data.InnerTube.ArtistaYt>>(emptyList()) }
    fun abrirArtistaYt(a: dev.moros.onix.data.InnerTube.ArtistaYt) {
        mixAbierto = null
        pilaArtistas = (pilaArtistas.filterNot { it.canal == a.canal && it.nombre == a.nombre } + a).takeLast(6)
    }
    // Cada pestaña recuerda la playlist o el mix que tenía abierto.
    val abiertaPor = remember { androidx.compose.runtime.mutableStateMapOf<Pestana, String>() }
    val mixPor = remember { androidx.compose.runtime.mutableStateMapOf<Pestana, dev.moros.onix.data.Mix>() }
    // Cuántas veces se volvió a tocar cada pestaña (para regresar a su principio).
    val alTope = remember { androidx.compose.runtime.mutableStateMapOf<Pestana, Int>() }
    /**
     * Cambiar de pestaña: se guarda lo abierto en la actual y se recupera lo de la otra.
     * Tocar la pestaña en la que ya estás: se cierra lo abierto y la lista regresa al principio.
     */
    fun irA(t: Pestana) {
        // Cambiar de pestaña olvida de dónde venías: si no, un atrás de mucho después te mandaba al Inicio.
        PedidoBiblioteca.volverAlInicio = false
        PedidoExplorar.volverAlInicio = false
        // La página de artista no se guarda por pestaña: se cierra al cambiar.
        pilaArtistas = emptyList()
        if (t == pestana) {
            abierta = null
            mixAbierto = null
            abiertaPor.remove(t)
            mixPor.remove(t)
            alTope[t] = (alTope[t] ?: 0) + 1
            return
        }
        abierta?.let { abiertaPor[pestana] = it } ?: abiertaPor.remove(pestana)
        mixAbierto?.let { mixPor[pestana] = it } ?: mixPor.remove(pestana)
        pestana = t
        abierta = abiertaPor[t]
        mixAbierto = mixPor[t]
    }
    /** Playlist que debe abrirse en "elige cuáles descargar". */
    var elegirDescargasEn by remember { mutableStateOf<String?>(null) }
    /** Mix que se va a guardar como playlist (abre la hoja con las dos opciones). */
    var guardarMix by remember { mutableStateOf<dev.moros.onix.data.Mix?>(null) }
    /** Búsqueda que la Biblioteca le pasa a Explorar ("Buscar «x» en internet"). */
    var buscarEnInternet by remember { mutableStateOf<String?>(null) }
    var capsulaPara by remember { mutableStateOf<Song?>(null) }
    val capsulaStore = remember { dev.moros.onix.data.CapsulaStore.get(context) }
    val capsulas by capsulaStore.capsulas.collectAsState()
    var linkParaDescargar by remember { mutableStateOf<String?>(null) }
    val descargas by Descargador.descargas.collectAsState()
    val pedirNotificaciones = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // Al terminar una descarga se relee la biblioteca para que aparezca de inmediato.
    LaunchedEffect(Unit) {
        Descargador.guardadas.collect { recargas++ }
    }
    // Un link compartido desde otra app abre el descargador con el link puesto.
    LaunchedEffect(linkEntrante) {
        if (linkEntrante != null) {
            linkParaDescargar = linkEntrante
            showDescargar = true
            onLinkUsado()
        }
    }

    // De dónde salió la cola (ver OrigenCola) y la reproducción que falta contar.
    remember { dev.moros.onix.data.OrigenCola.cargar(context) }
    val origenCola = dev.moros.onix.data.OrigenCola.actual?.clave
    fun suenaDe(clave: String) = dev.moros.onix.data.OrigenCola.suena(clave, state.song?.id)
    var reproduccionPendiente by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(reproduccionPendiente, state.isPlaying) {
        val pendiente = reproduccionPendiente ?: return@LaunchedEffect
        if (!state.isPlaying) return@LaunchedEffect
        delay(30_000)
        if (dev.moros.onix.data.OrigenCola.actual?.clave == pendiente) store.sumarReproduccion(pendiente.removePrefix("pl:"))
        reproduccionPendiente = null
    }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    /** El reproductor grande se abre/cierra por pellizco: sin el deslizar desde abajo. Vuelve a false solo. */
    var transicionSuave by remember { mutableStateOf(false) }
    // El reproductor grande ya terminó de abrir y nada lo encoge: tapa toda la app. Lo de abajo deja de moverse y de
    // dibujarse (sigue vivo: al cerrar está donde lo dejaste). Al pellizcar para cerrar ya se asoma, así que vuelve.
    var reproductorEncima by remember { mutableStateOf(false) }
    var pellizcoDestapa by remember { mutableStateOf(false) }
    val reproductorTapa = reproductorEncima && !pellizcoDestapa
    androidx.compose.runtime.SideEffect { CambioDeTema.porSuCuenta = reproductorTapa }
    LaunchedEffect(showPlayer) {
        kotlinx.coroutines.delay(700)
        transicionSuave = false
    }
    /** La página del artista de una canción (desde su menú o el reproductor). Se cierra lo que la tape. */
    // Canción de varios artistas: la hojita para elegir a cuál ir (ElegirArtistaSheet).
    var artistasElegir by remember { mutableStateOf<List<Pair<String, String?>>?>(null) }
    fun abrirArtistaDeCancion(a: dev.moros.onix.data.InnerTube.ArtistaYt) {
        showPlayer = false
        abierta = null
        abrirArtistaYt(a)
    }
    fun irAlArtistaDe(song: Song) {
        val rec = Remotas.recomendacion(song)
        val artistas = dev.moros.onix.data.artistasDe(song.artist, rec?.canal, rec?.canales.orEmpty())
        if (artistas.size > 1) {
            artistasElegir = artistas
            return
        }
        val yt = rec?.ytId
        if (song.artist.isBlank() && yt != null) {
            // Se guardó sin decir de quién es: se pregunta ahora, en vez de abrir una página sin nombre.
            scope.launch {
                val suyo = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.moros.onix.data.ArtistasPerdidos.preguntar(context, yt) }
                if (suyo == null) android.widget.Toast.makeText(context, "No se pudo saber de quién es", android.widget.Toast.LENGTH_SHORT).show()
                else abrirArtistaDeCancion(dev.moros.onix.data.InnerTube.ArtistaYt(dev.moros.onix.data.artistaPrincipal(suyo), "", null))
            }
            return
        }
        val (nombre, canal) = artistas.firstOrNull() ?: (dev.moros.onix.data.artistaPrincipal(song.artist) to rec?.canal)
        abrirArtistaDeCancion(dev.moros.onix.data.InnerTube.ArtistaYt(nombre, canal.orEmpty(), null))
    }
    // Mini reproductor flotante (solo de gusto): dónde quedó y si está escondido en un costado.
    var miniFuera by rememberSaveable { mutableStateOf(false) }
    /** Disco trae su propia barra: las pestañas en una píldora y el disco de lo que suena en lugar de la mini. */
    val enDisco = dev.moros.onix.theme.DisenoElegido.diseno == dev.moros.onix.theme.Diseno.DISCO
    var discoRegresa by remember { mutableStateOf(false) }
    /** La cápsula de abajo, que se encoge al bajar en las listas. */
    val umbralEncoge = with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.toPx() }
    val encoge = remember(umbralEncoge) { EncogeBarra(umbralEncoge) }
    var miniX by rememberSaveable { mutableStateOf(0f) }
    var miniY by rememberSaveable { mutableStateOf(0f) }
    var miniOculto by rememberSaveable { mutableStateOf<LadoOculto?>(null) }
    /** La píldora se acaba de acomodar abajo: el mini entra chiquito y crece. */
    var miniCreciendo by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showAjustes by rememberSaveable { mutableStateOf(false) }
    /** La página de Ajustes que se abrió desde el reproductor: al salir de ella se regresa a él. */
    var ajustesDelReproductor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(showAjustes) { if (!showAjustes) ajustesDelReproductor = null }
    LaunchedEffect(PedidoAjustes.pagina) {
        val pagina = PedidoAjustes.pagina ?: return@LaunchedEffect
        PedidoAjustes.pagina = null
        ajustesDelReproductor = pagina.takeIf { showPlayer }
        showMenu = false
        showAjustes = true
        transicionSuave = true
        showPlayer = false
    }
    var showEstadisticas by rememberSaveable { mutableStateOf(false) }
    var estadisticasSobrePerfil by rememberSaveable { mutableStateOf(false) }
    var estadisticasSong by remember { mutableStateOf<Song?>(null) }
    var showEcualizador by remember { mutableStateOf(false) }
    // El Grimorio (pantalla completa aparte) y la página suya que está sonando.
    var grimorioAbierto by rememberSaveable { mutableStateOf(false) }
    /** «Adivina la canción»: con qué manera de jugar está abierto. null = cerrado. */
    var juego by rememberSaveable { mutableStateOf<String?>(null) }
    /** Cierra lo que se abre encima de las pestañas (al ponerse otro tema). */
    fun soloLaApp() {
        showAjustes = false; showPlayer = false; showPerfil = false; showEstadisticas = false; estadisticasSobrePerfil = false; grimorioAbierto = false
    }
    /** Fecha de la página del Grimorio que suena (la apaga el servicio al acabarse, o `reproducir` al poner otra cosa). */
    val grimorioSonando by dev.moros.onix.playback.ModoGrimorio.fecha.collectAsState()
    /**
     * El mini se viste de Grimorio solo FUERA del Grimorio: al salir de él (con su página sonando) el mini normal se
     * transforma. Dentro del Grimorio no se ve (su pantalla tiene su propio reproductor).
     */
    var miniDeGrimorio by remember { mutableStateOf(false) }
    var recorteSong by remember { mutableStateOf<Song?>(null) }
    var tonoSong by remember { mutableStateOf<Song?>(null) }
    var verDuplicados by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }

    // Menú de canción (y desde qué playlist se abrió, si fue dentro de una), borrar e información
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var editarSong by remember { mutableStateOf<Song?>(null) }
    var portadaSong by remember { mutableStateOf<Song?>(null) }
    var volumenSong by remember { mutableStateOf<Song?>(null) }
    var showTemporizador by remember { mutableStateOf(false) }
    var showVelocidad by remember { mutableStateOf(false) }
    var showSalida by remember { mutableStateOf(false) }
    var menuDesde by remember { mutableStateOf<Playlist?>(null) }
    var borrar by remember { mutableStateOf<List<Song>?>(null) }
    var infoSong by remember { mutableStateOf<Song?>(null) }
    var pendientes by remember { mutableStateOf<List<Song>>(emptyList()) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var seleccion by remember { mutableStateOf<Set<Long>?>(null) }

    /** Lo que se está borrando ya no va a volver (de la papelera sí puede, y ahí se le guarda su portada). */
    var paraSiempre by remember { mutableStateOf(false) }

    fun quitarDeLaLista(eliminadas: List<Song>) {
        val ids = eliminadas.map { it.id }.toSet()
        if (paraSiempre) dev.moros.onix.data.Metadatos.quitarPortada(context, ids.toList())
        songs = songs?.filterNot { it.id in ids }
        player.removeSongs(ids)
        store.quitarDeTodas(ids)
        seleccion = null
    }

    // Confirmación de Android (papelera o borrar)
    val confirmarSistema = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            FileOps.finishLegacyDelete(context, pendientes)
            quitarDeLaLista(pendientes)
        }
        pendientes = emptyList()
    }

    fun ejecutar(paso: DeleteStep, canciones: List<Song>) {
        when (paso) {
            DeleteStep.Done -> quitarDeLaLista(canciones)
            is DeleteStep.NeedsConfirmation -> {
                pendientes = canciones
                confirmarSistema.launch(IntentSenderRequest.Builder(paso.sender).build())
            }
            is DeleteStep.Unsupported -> aviso = paso.reason
        }
    }

    // ── Archivos .onix ──
    val abrirArchivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val leido = Respaldo.leer(context, uri)
                if (leido == null) aviso = "Ese archivo no es de Foster" else archivoAbierto = leido
            }
        }
    }
    val crearArchivo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val archivo = porGuardar
        porGuardar = null
        if (uri != null && archivo != null) {
            scope.launch { aviso = if (Respaldo.escribir(context, uri, archivo)) "Archivo guardado" else "No se pudo guardar" }
        }
    }

    fun exportar(partes: PartesExportar, compartir: Boolean) {
        scope.launch {
            val archivo = Respaldo.armar(context, partes, perfil, todasLasPlaylists, ::cancionesDe, porId, favoritos)
            if (compartir) {
                val f = Respaldo.paraCompartir(context, archivo)
                val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".archivos", f)
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(android.content.Intent.createChooser(intent, "Compartir archivo de Foster"))
            } else {
                porGuardar = archivo
                crearArchivo.launch((perfil.nombre.ifBlank { "Foster" }) + ".foster")
            }
        }
    }

    val paginasGrimorio by dev.moros.onix.grimorio.Grimorio.paginas.collectAsState()
    // La página del Grimorio que suena: solo mientras la canción actual sea de esa página. Se decide con la página misma
    // (no con datos de la pantalla), así sigue valiendo si Android cerró Foster y la cola volvió.
    val fechaGrimorio = remember(grimorioSonando, state.song?.id, paginasGrimorio) {
        val f = grimorioSonando ?: return@remember null
        val p = paginasGrimorio.firstOrNull { it.fecha == f } ?: return@remember null
        val s = state.song ?: return@remember null
        f.takeIf { dev.moros.onix.grimorio.Grimorio.claveDeCancion(p, s) != null }
    }
    /** La página que suena (con ella, el reproductor grande y la cola son los del Grimorio). */
    val paginaSonando = fechaGrimorio?.let { f -> paginasGrimorio.firstOrNull { it.fecha == f } }
    /** Página, verso y si la que suena va velada: para el anillo grabado de la cápsula del Grimorio. */
    val infoMiniGrimorio = remember(paginaSonando, porId, state.song?.id) {
        paginaSonando?.let { dev.moros.onix.grimorio.infoMiniGrimorio(it, porId, state.song) }
    }
    // Al salir del Grimorio con su página sonando, el mini se transforma (un instante después, para que se vea).
    LaunchedEffect(grimorioAbierto, fechaGrimorio != null) {
        if (grimorioAbierto || fechaGrimorio == null) { miniDeGrimorio = false; return@LaunchedEffect }
        delay(350)
        miniDeGrimorio = true
    }

    /** Reproduce una lista; solo la primera canción de la sesión abre el reproductor grande. */
    fun reproducir(lista: List<Song>, inicio: Int, aleatorio: Boolean? = null, origen: String? = null, nombreDesde: String? = null, ordenRuleta: List<Song>? = null, desdeMs: Long = 0L) {
        dev.moros.onix.playback.ModoGrimorio.terminar()
        // Sin internet, las canciones de internet no entran a la cola: solo suena lo que de verdad tienes.
        var cola = lista
        var desde = inicio
        if (lista.any { it.esRemota } && !hayInternet(context)) {
            val elegida = lista.getOrNull(inicio)
            if (elegida?.esRemota == true && aleatorio != true) {
                aviso = "Sin internet: esa canción no está descargada"
                return
            }
            cola = lista.filterNot { it.esRemota }
            desde = cola.indexOfFirst { it.id == elegida?.id }.coerceAtLeast(0)
        }
        if (cola.isEmpty()) {
            aviso = "Sin internet y aquí no hay canciones descargadas"
            return
        }
        // Para el algoritmo: de dónde sale esta cola y cuál elegiste tú (con aleatorio no elegiste una).
        dev.moros.onix.data.ContextoEscucha.poner(dev.moros.onix.data.ContextoEscucha.tipoDe(origen, nombreDesde), cola.map { it.id },
            if (aleatorio == true && ordenRuleta == null) null else cola.getOrNull(desde)?.id)
        // De dónde salió la cola. Una playlist cuenta UNA reproducción cuando empiezas a escucharla (tras 30 s sonando);
        // volver a darle play mientras sigue siendo la que suena no suma.
        val otra = origen != dev.moros.onix.data.OrigenCola.actual?.clave
        // "Sonando desde": vale mientras suene algo de esta cola (lo que entre después, p. ej. de una búsqueda, no).
        // Va antes de darle play: el servicio anota de qué lista es la escucha en cuanto empieza.
        dev.moros.onix.data.OrigenCola.poner(context, origen, nombreDesde, cola.map { it.id })
        player.playAll(cola, desde, aleatorio, ordenRuleta, desdeMs)
        if (otra) {
            reproduccionPendiente = origen?.takeIf { it.startsWith("pl:") }
        }
        if (!Sesion.reproductorMostrado) {
            Sesion.reproductorMostrado = true
            showPlayer = true
        }
    }

    // Atajos del ícono: se atienden en cuanto la biblioteca está leída (y el reproductor conectado, para "Continuar").
    LaunchedEffect(atajo, songs != null) {
        val a = atajo ?: return@LaunchedEffect
        val todas = songs ?: return@LaunchedEffect
        onAtajoUsado()
        when (a) {
            ATAJO_ALEATORIO -> if (todas.isNotEmpty()) {
                reproducir(todas.shuffled(), 0, aleatorio = true, nombreDesde = "Aleatorio")
                showPlayer = true
            }
            ATAJO_FAVORITAS -> {
                val favs = todas.filter { it.id in favoritos }
                if (favs.isEmpty()) aviso = "Aún no tienes favoritas" else {
                    reproducir(favs, 0, nombreDesde = "Favoritas")
                    showPlayer = true
                }
            }
            ATAJO_CONTINUAR -> {
                // La cola que quedó guardada: se espera a que el reproductor la tenga.
                kotlinx.coroutines.withTimeoutOrNull(4_000) { while (state.song == null) delay(100) }
                if (state.song == null) aviso = "No hay nada que continuar" else {
                    if (!state.isPlaying) player.togglePlay()
                    showPlayer = true
                }
            }
            ATAJO_BUSCAR -> {
                showPlayer = false
                irA(Pestana.EXPLORAR)
            }
        }
    }

    /**
     * "Comenzar radio": la canción y sus parecidas de YouTube Music (radio + relacionadas), como "Comenzar mix".
     * Lo que ya tienes suena de tu archivo. Reemplaza la cola.
     */
    var armandoRadio by remember { mutableStateOf(false) }
    fun comenzarRadio(song: Song) {
        if (armandoRadio) return
        if (!hayInternet(context)) { aviso = "La radio necesita internet"; return }
        armandoRadio = true
        aviso = "Armando la radio…"
        scope.launch {
            val propio = Remotas.recomendacion(song)?.ytId?.takeIf { !Remotas.esSoundCloud(it) }
            val ytId = propio ?: YouTubeMusica.buscarId(context, "${song.title} ${dev.moros.onix.data.artistaPrincipal(song.artist)}")
            val radio = ytId?.let { YouTubeMusica.radio(context, it) }.orEmpty()
            val relacionadas = ytId?.let { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.moros.onix.data.InnerTube.relacionadas(it) } }.orEmpty()
            armandoRadio = false
            if (radio.isEmpty() && relacionadas.isEmpty()) { aviso = "No pude armar la radio"; return@launch }
            val tuyas = songs.orEmpty().associateBy { dev.moros.onix.data.normalTexto(it.title) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it.artist)) }
            val mezcla = buildList {
                val r = radio.iterator()
                val x = relacionadas.iterator()
                while (r.hasNext() || x.hasNext()) {
                    repeat(2) { if (r.hasNext()) add(r.next()) }
                    if (x.hasNext()) add(x.next())
                }
            }
            val siguen = mezcla
                .filter { it.ytId != null && it.ytId != ytId && dev.moros.onix.data.normalTexto(it.titulo) != dev.moros.onix.data.normalTexto(song.title) }
                .distinctBy { dev.moros.onix.data.normalTexto(it.titulo) }
                .take(dev.moros.onix.data.MAX_MIX)
                .map { rec -> tuyas[dev.moros.onix.data.normalTexto(rec.titulo) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(rec.artista))] ?: Remotas.registrar(rec) }
            aviso = null
            reproducir(listOf(song) + siguen, 0, aleatorio = false, nombreDesde = "Radio de ${song.title}")
        }
    }

    // ── Compartir canciones con links de Foster ──
    /** La canción que llegó por un link (se muestra en su hojita). */
    var compartidaAbierta by remember { mutableStateOf<dev.moros.onix.data.Recomendacion?>(null) }
    /** Playlist que te mandaron por link, y si está oculta / ya la guardaste. */
    var playlistRecibida by remember { mutableStateOf<dev.moros.onix.data.Compartir.PlaylistCompartida?>(null) }
    var playlistRecibidaOculta by remember { mutableStateOf(false) }
    var playlistRecibidaGuardada by remember { mutableStateOf(false) }
    /** Link de playlist en preparación: nombre, cuántas van y total (null = nada). */
    var preparandoPlaylist by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var trabajoPlaylist by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    /** Playlist a la que se le está eligiendo cómo compartirse. */
    var compartirPlaylist by remember { mutableStateOf<Pair<Playlist, List<Song>>?>(null) }
    /** Con qué se recuerda que ese link oculto ya se destapó. */
    var compartidaClave by remember { mutableStateOf("") }
    /** La que llegó está oculta (aún no la escuchas). */
    var compartidaOculta by remember { mutableStateOf(false) }
    /** Aún se están pidiendo título y artista (links nuevos: solo traen el id). */
    var compartidaCargando by remember { mutableStateOf(false) }
    LaunchedEffect(cancionCompartida) {
        val u = cancionCompartida ?: return@LaunchedEffect
        onCancionCompartidaUsada()
        // OJO: limpiar el link cambia la clave de este efecto y lo cancela; el trabajo va en `scope` para que termine.
        scope.launch {
            dev.moros.onix.data.Compartir.codigoPlaylist(u)?.let { codigo ->
                showPlayer = false
                if (!hayInternet(context)) { aviso = "Para abrir una playlist compartida hace falta internet"; return@launch }
                aviso = "Abriendo la playlist…"
                val pl = dev.moros.onix.data.Compartir.leerPlaylist(codigo)
                if (pl == null) { aviso = "No encontré esa playlist"; return@launch }
                aviso = null
                playlistRecibidaOculta = pl.oculta && !dev.moros.onix.data.Compartir.revelada(context, "p:$codigo")
                playlistRecibidaGuardada = false
                playlistRecibida = pl
                return@launch
            }
            val e = dev.moros.onix.data.Compartir.leer(u)
            if (e == null) { aviso = "Ese link no trae una canción"; return@launch }
            val v = e.id
            if (Remotas.esSoundCloud(v)) {
                aviso = "Este enlace de SoundCloud ya no se reproduce en Foster."
                return@launch
            }
            showPlayer = false
            compartidaClave = e.claveRevelada
            compartidaOculta = e.oculta && !dev.moros.onix.data.Compartir.revelada(context, e.claveRevelada)
            val base = dev.moros.onix.data.Recomendacion(
                clave = Remotas.PREFIJO + v,
                titulo = e.titulo.ifBlank { "Canción compartida" },
                artista = e.artista,
                portada = dev.moros.onix.data.InnerTube.portada(null, v),
                ytId = v,
            )
            compartidaAbierta = base
            if (e.titulo.isNotBlank()) return@launch
            // Link nuevo: título, artista y portada cuadrada de YouTube Music (la radio empieza con la misma canción).
            compartidaCargando = true
            val datos = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                dev.moros.onix.data.InnerTube.radio(v, 3)?.firstOrNull { it.ytId == v }
            }
            compartidaCargando = false
            if (compartidaAbierta?.clave != base.clave) return@launch
            compartidaAbierta = if (datos != null) datos.copy(clave = base.clave, portada = datos.portada ?: base.portada)
            else dev.moros.onix.data.Compartir.datosOembed(v)?.let { (t, a) -> base.copy(titulo = t, artista = a) }
                ?: base.copy(artista = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { YouTubeMusica.detalles(context, v)?.first }.orEmpty())
        }
    }
    /** Tu archivo, si ya la tienes (mismo título y artista). */
    fun tuArchivoDe(rec: dev.moros.onix.data.Recomendacion): Song? {
        val clave = dev.moros.onix.data.normalTexto(rec.titulo) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(rec.artista))
        return songs.orEmpty().firstOrNull { dev.moros.onix.data.normalTexto(it.title) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it.artist)) == clave }
    }
    var preparandoCompartir by remember { mutableStateOf(false) }
    /** Canción a la que se le está eligiendo cómo compartirse (normal u oculta). */
    var compartirEleccion by remember { mutableStateOf<Song?>(null) }
    /** «Compartir versos» abierto: de qué canción y en qué verso empezar. */
    var versosDe by remember { mutableStateOf<PedidoVersos?>(null) }
    /** Un link para compartir que no salió (hoja "No salió el link"). */
    var falloCompartir by remember { mutableStateOf<FalloCompartir?>(null) }
    /** El video que se ve en lugar de la canción actual (null = suena como canción). */
    val videoActual by player.video.collectAsState()
    /** Canción de la que se están viendo los comentarios de YouTube. */
    var comentariosDe by remember { mutableStateOf<Song?>(null) }
    val comentariosDeLaActual: (() -> Unit)? = state.song?.takeIf { s ->
        !dev.moros.onix.data.Radios.esRadio(s) && Remotas.recomendacion(s)?.ytId?.let { Remotas.esSoundCloud(it) } != true
    }?.let { s -> { comentariosDe = s } }
    /** El videoclip de la canción que suena (id de la canción → id del video), cuando ya se sabe. */
    var videoclip by remember { mutableStateOf<Pair<Long, String?>?>(null) }
    /** Abre la hojita para elegir: compartir normal o oculta. */
    fun compartir(song: Song) {
        if (Remotas.esSoundCloud(Remotas.recomendacion(song)?.ytId)) {
            aviso = "No se puede compartir el enlace de una fuente retirada."
            return
        }
        compartirEleccion = song
    }
    /** Abre el "Compartir con…" de Android con este texto. */
    fun mandarTexto(texto: String, titulo: String) {
        val envio = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, texto)
        }
        runCatching { context.startActivity(android.content.Intent.createChooser(envio, titulo)) }
    }
    /** Manda una canción con un link de Foster (las tuyas se buscan en YouTube Music para que se puedan escuchar). */
    fun compartirAhora(song: Song, oculta: Boolean) {
        if (preparandoCompartir) return
        val propio = Remotas.recomendacion(song)?.ytId
        // Si no sale el link: la hoja "No salió el link" con Reintentar y, si no es oculta, mandar solo el nombre.
        val soloNombre = if (oculta) null else dev.moros.onix.data.Compartir.soloNombre(song.title, song.artist)
        // Links apagados en Ajustes (o YouTube apagado y la canción es tuya: no se puede buscar su link): solo el nombre.
        if (!dev.moros.onix.data.Servicio.COMPARTIR.activo || (propio == null && !dev.moros.onix.data.Servicio.YOUTUBE.activo)) {
            if (soloNombre != null) mandarTexto(soloNombre, "Compartir canción")
            else aviso = "Para compartirla oculta, enciende los links y YouTube en Ajustes → Servicios de internet"
            return
        }
        scope.launch {
            val id = propio ?: run {
                if (!hayInternet(context)) {
                    falloCompartir = FalloCompartir(
                        "Sin conexión", "Para armar el link de una canción tuya, Foster la busca en internet, y eso necesita conexión.",
                        { compartirAhora(song, oculta) }, soloNombre, "Compartir canción",
                    )
                    return@launch
                }
                preparandoCompartir = true
                aviso = "Preparando el link…"
                YouTubeMusica.buscarId(context, "${song.title} ${dev.moros.onix.data.artistaPrincipal(song.artist)}").also { preparandoCompartir = false }
            }
            if (id == null) {
                aviso = null
                falloCompartir = FalloCompartir(
                    "No la encontré en internet",
                    "Sin eso no hay link para que suene en otro celular. Puede que ahí tenga otro nombre o que no haya habido respuesta.",
                    { compartirAhora(song, oculta) }, soloNombre, "Compartir canción",
                )
                return@launch
            }
            aviso = null
            mandarTexto(dev.moros.onix.data.Compartir.mensaje(id, song.title, song.artist, oculta && dev.moros.onix.data.Compartir.admiteOculta(id)), "Compartir canción")
        }
    }

    /** Sube la playlist a la página de Foster y manda su link; si no sale, la hoja "No salió el link". */
    fun subirPlaylist(pl: Playlist, canciones: List<Song>, oculta: Boolean) {
        val soloNombre = if (oculta) null else dev.moros.onix.data.Compartir.soloNombres(pl.nombre, canciones)
        if (!dev.moros.onix.data.Servicio.COMPARTIR.activo || !dev.moros.onix.data.Servicio.YOUTUBE.activo) {
            if (soloNombre != null) mandarTexto(soloNombre, "Compartir playlist")
            else aviso = "Para compartirla oculta, enciende los links y YouTube en Ajustes → Servicios de internet"
            return
        }
        if (!hayInternet(context)) {
            falloCompartir = FalloCompartir(
                "Sin conexión", "El link de una playlist se guarda en la página de Foster, y eso necesita internet.",
                { subirPlaylist(pl, canciones, oculta) }, soloNombre, "Compartir playlist",
            )
            return
        }
        preparandoPlaylist = Triple(pl.nombre, 0, canciones.size)
        trabajoPlaylist = scope.launch {
            val r = dev.moros.onix.data.Compartir.subirPlaylist(context, pl.nombre, canciones, oculta) { n ->
                scope.launch { preparandoPlaylist = preparandoPlaylist?.copy(second = n) }
            }
            preparandoPlaylist = null
            if (r == null) {
                falloCompartir = FalloCompartir(
                    "No se pudo crear el link", dev.moros.onix.data.Compartir.porQueNoSubio(),
                    { subirPlaylist(pl, canciones, oculta) }, soloNombre, "Compartir playlist",
                )
                return@launch
            }
            val (link, fuera) = r
            if (fuera > 0) aviso = "$fuera ${if (fuera == 1) "canción no se encontró" else "canciones no se encontraron"} en internet"
            mandarTexto(dev.moros.onix.data.Compartir.mensajePlaylist(pl.nombre, canciones.size - fuera, link, oculta), "Compartir playlist")
        }
    }

    fun agregarA(pl: Playlist, canciones: List<Song>) {
        val nuevas = store.agregar(pl.id, canciones.map { it.id }, canciones.mapNotNull { Remotas.guardada(it) })
        aviso = when {
            nuevas == 0 -> if (canciones.size == 1) "Ya estaba en ${pl.nombre}" else "Ya estaban en ${pl.nombre}"
            nuevas == 1 -> "Agregada a ${pl.nombre}"
            else -> "$nuevas agregadas a ${pl.nombre}"
        }
    }

    val menuAcciones = MenuActions(
        onSelectTheme = { id -> scope.launch { themes.select(id) } },
        onIncluirWhatsApp = { v -> scope.launch { prefs.setIncluirWhatsApp(v) } },
        onDetenerAlCerrar = { v -> scope.launch { prefs.setDetenerAlCerrar(v) } },
    )

    /**
     * Baja una recomendación (de Descubrir o la que suena sin descargar). Con ID de YouTube se baja exactamente
     * esa; si no (Deezer), se busca en YouTube Music (sección Canciones) y, si falla, en YouTube normal.
     */
    // Títulos (y título+artista) de tu música, ya normalizados una vez (para no recalcular en cada fila).
    val tusTitulos = remember(songs) { songs.orEmpty().map { dev.moros.onix.data.normalTexto(it.title) }.toSet() }
    val tusTitulosArtista = remember(songs) {
        songs.orEmpty().map { dev.moros.onix.data.normalTexto(it.title) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it.artist)) }.toSet()
    }

    /**
     * ¿Ya tienes esta canción en el celular? Por título y artista, o porque ya se terminó de bajar
     * (eso cuenta al instante, aunque la biblioteca tarde unos segundos en releerse: así el ✓ no parpadea).
     */
    // Una sola función recordada: si cambiara en cada redibujado, todas las filas con ⬇/✓ se redibujarían también.
    // (Las descargas cambian a cada rato mientras avanzan; solo importa cuáles ya terminaron.)
    val descargasListas = remember(descargas) { descargas.filter { it.estado == EstadoDescarga.LISTA } }
    val clavesListas = remember(descargasListas) { descargasListas.mapNotNull { it.origen }.toSet() }
    val idsListos = remember(descargasListas) { descargasListas.mapNotNull { it.ytId }.toSet() }
    val yaLaTengo: (Recomendacion) -> Boolean = remember(clavesListas, idsListos, tusTitulos, tusTitulosArtista) {
        { c: Recomendacion ->
            if (c.clave in clavesListas || (c.ytId != null && c.ytId in idsListos)) {
                true
            } else {
                val t = dev.moros.onix.data.normalTexto(c.titulo)
                val a = dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(c.artista))
                if (a.isEmpty()) t in tusTitulos else "$t|$a" in tusTitulosArtista
            }
        }
    }
    fun yaLaTienes(c: Recomendacion): Boolean = yaLaTengo(c)
    // Tu archivo de una canción de internet (por título y artista), para el corazón de una que ya bajaste.
    val tuyaPorClave = remember(songs) {
        songs.orEmpty().associateBy {
            dev.moros.onix.data.normalTexto(it.title) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(it.artist))
        }
    }
    fun tuyaDe(c: Recomendacion): dev.moros.onix.data.Song? =
        tuyaPorClave[dev.moros.onix.data.normalTexto(c.titulo) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(c.artista))]
    LaunchedEffect(Unit) { dev.moros.onix.data.FavoritasAlBajar.cargar(context) }
    val favoritasAlBajar by dev.moros.onix.data.FavoritasAlBajar.claves
    remember { dev.moros.onix.data.FavoritasRemotas.cargar(context) }
    val favoritasRemotas by dev.moros.onix.data.FavoritasRemotas.lista
    val favoritasRemotasCanciones = remember(favoritasRemotas) { favoritasRemotas.map { Remotas.registrar(it) } }

    /** Descargas que están buscando su versión de audio (para no pedirlas dos veces mientras). */
    val pidiendoAudio = remember { java.util.Collections.synchronizedSet(mutableSetOf<String>()) }
    fun descargarRecomendacion(c: Recomendacion, grupo: String? = null, destino: String = Descargador.CARPETA_GENERAL, avisar: Boolean = true) {
        if (Remotas.esSoundCloud(c.ytId)) {
            if (avisar) aviso = "Esta pista de SoundCloud ya no está disponible en Foster."
            return
        }
        if (!permitido) { conPermiso { descargarRecomendacion(c, grupo, destino, avisar) }; return }
        // No se baja dos veces: ni si ya se está bajando, ni si ya la tienes.
        if (descargas.any { it.activa && (it.origen == c.clave || (c.ytId != null && it.ytId == c.ytId)) }) return
        if (yaLaTienes(c)) return
        if (!pidiendoAudio.add(c.clave)) return
        scope.launch {
            // Si es un videoclip, se baja su versión de AUDIO (la "canción" de YouTube Music: sin intros ni escenas del
            // video, con su portada de álbum). Se busca por título y artista; si no hay una que coincida, o es en vivo,
            // se baja tal cual.
            val audio = c.ytId?.takeIf { !YouTubeMusica.esEnVivo(c.titulo) && !Remotas.esSoundCloud(it) }?.let {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    dev.moros.onix.data.InnerTube.buscar("${dev.moros.onix.data.artistaPrincipal(c.artista)} ${c.titulo}", dev.moros.onix.data.InnerTube.SOLO_CANCIONES, 3)
                }?.firstOrNull { r ->
                    dev.moros.onix.data.normalTexto(r.titulo) == dev.moros.onix.data.normalTexto(c.titulo) &&
                        dev.moros.onix.data.normalTexto(r.artista).contains(dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(c.artista)))
                }?.ytId
            }
            pidiendoAudio.remove(c.clave)
            val id = audio ?: c.ytId
            Descargador.agregar(
                context,
                when {
                    id == null -> YouTubeMusica.urlBusqueda("${c.artista} ${c.titulo}")
                    else -> YouTubeMusica.urlCancion(id)
                },
                null,
                destino,
                titulo = "${c.titulo} · ${c.artista}",
                respaldo = if (id != null) null else "ytsearch1:${c.artista} - ${c.titulo} audio",
                grupo = grupo,
                origen = c.clave,
            )
        }
    }

    /**
     * Baja las canciones de internet de una playlist o mix (todas las que faltan, o las elegidas). Van como grupo
     * para seguir su avance y poder detenerlas juntas. En una vinculada van a su carpeta.
     */
    fun descargarDe(grupo: String, canciones: List<Song>, destino: String = Descargador.CARPETA_GENERAL) {
        val recs = canciones.mapNotNull { Remotas.recomendacion(it) }
        if (recs.isEmpty()) return
        if (!hayInternet(context)) { aviso = "Sin internet"; return }
        if (!permitido) { conPermiso { descargarDe(grupo, canciones, destino) }; return }
        recs.forEach { descargarRecomendacion(it, grupo = grupo, destino = destino, avisar = false) }
        // Sin aviso: el ⬇ ya se vuelve círculo de progreso (los avisos rompían la estética).
    }

    /**
     * Un mix completo (no unas cuantas elegidas): además se guarda como playlist con su nombre y fecha, para que lo
     * bajado no se pierda cuando el mix se rearme; cada canción bajada se cambia sola por su archivo.
     */
    fun descargarMixCompleto(m: dev.moros.onix.data.Mix, lista: List<Song>) {
        val faltantes = m.canciones.count { it.esRemota }
        if (lista.size >= faltantes && !m.id.startsWith("ytpl:")) {
            val fecha = java.text.SimpleDateFormat("d MMM", java.util.Locale("es", "MX")).format(java.util.Date())
            val nombre = "${m.nombre} · $fecha"
            if (todasLasPlaylists.none { it.nombre == nombre }) {
                store.crear(
                    Playlist(
                        nombre = nombre,
                        descripcion = m.descripcion,
                        canciones = m.canciones.map { it.id },
                        remotas = m.canciones.mapNotNull { Remotas.guardada(it) },
                    ),
                )
            }
        }
        descargarDe("mix:${m.id}", lista)
    }

    /** Para lo que suena aparte (los versos, el juego): callar la música y regresarla. */
    val musicaDeLaApp = remember { MusicaDeLaApp(pausar = { state.isPlaying.also { if (it) player.togglePlay() } }, seguir = { if (!state.isPlaying) player.togglePlay() }) }

    // ── "Tu año en Foster" (wrapped del aniversario de tu primer día en la app) ──
    /** Lo que se está mostrando (null = nada). [tuAnioK] = el año cumplido (0 = vista previa escondida). */
    var tuAnio by remember { mutableStateOf<dev.moros.onix.aniversario.DatosDelAnio?>(null) }
    var tuAnioK by remember { mutableStateOf(0) }
    // Las pantallas que se abren encima de todo son opacas y van en este orden, de abajo hacia arriba: la app, el Grimorio,
    // «Adivina la canción», Estadísticas, Ajustes, el reproductor, el Perfil, sus Estadísticas y "Tu año". Cada una deja quieto lo que tapa.
    val hayApp = bienvenidaVista == true
    val anioTapa = yaTapa(hayApp && tuAnio != null)
    val estadisticasPerfilTapan = yaTapa(hayApp && showEstadisticas && estadisticasSobrePerfil)
    val perfilTapa = yaTapa(hayApp && showPerfil)
    val ajustesTapa = yaTapa(hayApp && showAjustes)
    val estadisticasTapan = yaTapa(hayApp && showEstadisticas && !estadisticasSobrePerfil)
    val juegoTapa = yaTapa(hayApp && juego != null)
    val grimorioTapa = yaTapa(hayApp && grimorioAbierto)
    val sobrePerfil = anioTapa || estadisticasPerfilTapan
    val sobreReproductor = sobrePerfil || perfilTapa
    val sobreAjustes = sobreReproductor || reproductorTapa
    val sobreEstadisticas = sobreAjustes || ajustesTapa
    val sobreJuego = sobreEstadisticas || estadisticasTapan
    val sobreGrimorio = sobreJuego || juegoTapa
    val sobreLaApp = sobreGrimorio || grimorioTapa
    /** Año cumplido que se puede volver a ver (hasta 30 días después); null = ninguno. */
    var anioDisponible by remember { mutableStateOf<Int?>(null) }
    var musicaPausadaPorAnio by remember { mutableStateOf(false) }
    fun abrirTuAnio(k: Int) {
        scope.launch {
            val d = dev.moros.onix.aniversario.Aniversario.datos(context, k, perfil.nombre, porId)
            if (state.isPlaying) { player.togglePlay(); musicaPausadaPorAnio = true }
            tuAnioK = k
            tuAnio = d
        }
    }
    fun cerrarTuAnio() {
        if (tuAnioK > 0) dev.moros.onix.aniversario.Aniversario.marcarVisto(context, tuAnioK)
        tuAnio = null
        if (musicaPausadaPorAnio) { musicaPausadaPorAnio = false; scope.launch { kotlinx.coroutines.delay(900); if (!state.isPlaying) player.togglePlay() } }
    }
    fun guardarTuAnio(d: dev.moros.onix.aniversario.DatosDelAnio) {
        // Con sus canciones desde el principio (crear y luego agregar se pisaban: el guardado va un instante atrás).
        // Sin portada propia: sale el collage de sus primeras 4, como las demás.
        // Portada de "Tu año" (collage de tus 4 + sello de Foster): se arma ANTES de crear, para crearla ya completa.
        scope.launch {
            val id = java.util.UUID.randomUUID().toString()
            val portada = dev.moros.onix.aniversario.guardarPortadaDelAnio(context, d, id)
            store.crear(
                Playlist(
                    id = id,
                    nombre = "Tu año en Foster",
                    descripcion = "Lo que más sonó de ${d.desde.year} a ${d.hasta.year}",
                    creador = "Foster",
                    portada = portada,
                    canciones = d.paraPlaylist.map { it.id },
                    remotas = d.paraPlaylist.mapNotNull { Remotas.guardada(it) },
                ),
            )
        }
    }
    LaunchedEffect(songs != null) {
        if (songs == null) return@LaunchedEffect
        val inicio = dev.moros.onix.aniversario.Aniversario.asegurarInicio(context)
        val k = dev.moros.onix.aniversario.Aniversario.disponible(inicio) ?: return@LaunchedEffect
        anioDisponible = k
        // Sale solo una vez al abrir la app (después, desde Perfil durante el mes).
        if (!dev.moros.onix.aniversario.Aniversario.visto(context, k)) { kotlinx.coroutines.delay(1600); abrirTuAnio(k) }
    }

    // Hasta la v2.9.7 "Agregar a playlist" dejaba meter canciones a una página guardada del Grimorio: se sacan solas.
    // Se queda todo lo que sea de la página (por id, por ytId, por su archivo o por título); lo demás sale.
    LaunchedEffect(songs != null, paginasGrimorio, todasLasPlaylists) {
        if (songs == null || paginasGrimorio.isEmpty()) return@LaunchedEffect
        for (pl in todasLasPlaylists) {
            val p = paginasGrimorio.firstOrNull { it.fecha == pl.grimorio } ?: continue
            val ids = dev.moros.onix.grimorio.Grimorio.cancionesDe(p, porId).map { it.id }.toSet() +
                p.entradas.mapNotNull { it.local } + p.entradas.mapNotNull { it.yt?.id }
            val titulos = p.entradas.map { dev.moros.onix.data.normalTexto(it.titulo) }.toSet()
            val remotas = pl.remotas.associateBy { it.id }
            val extra = pl.canciones.filter { id ->
                if (id in ids) return@filter false
                val titulo = porId[id]?.title ?: remotas[id]?.titulo ?: return@filter false
                dev.moros.onix.data.normalTexto(titulo) !in titulos
            }
            extra.forEach { store.quitar(pl.id, it) }
        }
    }

    // ── Guardar páginas del Grimorio en tu biblioteca ──
    /** Agrega la página como playlist que no se edita (si ya estaba, no hace nada). */
    fun agregarPaginaABiblioteca(p: dev.moros.onix.grimorio.PaginaGrimorio, avisar: Boolean = true) {
        if (todasLasPlaylists.any { it.grimorio == p.fecha }) return
        val canciones = dev.moros.onix.grimorio.Grimorio.cancionesDe(p, porId)
        val fecha = p.dia.format(java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM yyyy", java.util.Locale("es", "MX")))
        store.crear(
            Playlist(
                nombre = "Grimorio · ${p.numero}", descripcion = "Página del $fecha", creador = "Grimorio", grimorio = p.fecha,
                canciones = canciones.map { it.id }, remotas = canciones.mapNotNull { Remotas.guardada(it) },
            ),
        )
        if (avisar) aviso = "Agregada a tu biblioteca"
    }
    val guardadoGrimorio = dev.moros.onix.grimorio.GuardadoDePaginas(
        enBiblioteca = { f -> todasLasPlaylists.any { it.grimorio == f } },
        diaGuardado = { p ->
            dev.moros.onix.grimorio.Grimorio.cancionesDe(p, porId).none { s ->
                s.esRemota && Remotas.recomendacion(s)?.let { yaLaTienes(it) } != true
            }
        },
        avanceDia = { f -> dev.moros.onix.data.avanceDe(descargas) { it.grupo == "gr:$f" }?.progreso },
        alternarBiblioteca = { p ->
            val ya = todasLasPlaylists.firstOrNull { it.grimorio == p.fecha }
            if (ya != null) { store.borrar(ya.id); aviso = "Quitada de tu biblioteca" } else agregarPaginaABiblioteca(p)
        },
        guardarDia = { p ->
            agregarPaginaABiblioteca(p, avisar = false)
            val faltan = dev.moros.onix.grimorio.Grimorio.cancionesDe(p, porId).filter { s ->
                s.esRemota && Remotas.recomendacion(s)?.let { yaLaTienes(it) } != true
            }
            if (faltan.isEmpty()) aviso = "Ya tienes todas sus canciones"
            else descargarDe("gr:${p.fecha}", faltan, Descargador.CARPETA_GENERAL)
        },
        detenerDia = { f -> Descargador.cancelarGrupo("gr:$f") },
    )


    /**
     * Mantener presionada una recomendación: su menú de canción al instante. Las de Deezer todavía no tienen su
     * código de YouTube: mientras se busca se ve "Buscando…" (antes no salía nada por unos segundos).
     */
    var buscandoRec by remember { mutableStateOf<Recomendacion?>(null) }
    var trabajoRec by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun menuDeRecomendacion(rec: Recomendacion) {
        if (rec.ytId != null) {
            menuSong = Remotas.registrar(rec)
            return
        }
        trabajoRec?.cancel()
        buscandoRec = rec
        trabajoRec = scope.launch {
            Remotas.sinPreparar(context, rec)
                .onSuccess { if (buscandoRec == rec) menuSong = it }
                .onFailure { if (buscandoRec == rec) aviso = "No encontré ${rec.titulo} en internet" }
            if (buscandoRec == rec) buscandoRec = null
        }
    }

    /**
     * Abrir un artista recomendado: salen al instante las canciones suyas que ya había en las radios y se
     * completan con su música (búsqueda en YouTube, una vez; luego sale guardada).
     */
    /** Playlists de YouTube abiertas desde Explorar (para bajarlas completas con su carpeta). */
    val listasYt = remember { mutableMapOf<String, dev.moros.onix.data.ListaYt>() }
    /**
     * Abre una lista de YouTube. Con [sencilloSuena] (Estrenos del Inicio): si trae UNA sola canción, la
     * reproduce en vez de abrir una "playlist" de una.
     */
    fun abrirListaYt(l: dev.moros.onix.data.ListaYt, sencilloSuena: Boolean = false) {
        if (sencilloSuena && l.canciones.size == 1) {
            reproducir(l.comoMix().canciones, 0, nombreDesde = l.titulo)
            return
        }
        if (l.canciones.isNotEmpty()) {
            val mix = l.comoMix()
            listasYt[mix.id] = l
            mixAbierto = mix
            return
        }
        // Salió en la búsqueda sin canciones: se leen (círculo en su tarjeta) y luego se abre.
        if (dev.moros.onix.data.ListasYt.abriendo != null) return
        scope.launch {
            val llena = dev.moros.onix.data.ListasYt.completar(context, l)
            if (llena == null) { aviso = "No pude abrir esa playlist"; return@launch }
            val mix = llena.comoMix()
            if (sencilloSuena && mix.canciones.size == 1) {
                reproducir(mix.canciones, 0, nombreDesde = llena.titulo)
                return@launch
            }
            listasYt[mix.id] = llena
            mixAbierto = mix
        }
    }

    /** Sonar una playlist de YouTube desde la canción [desde] (si aún no tiene canciones, se leen primero). */
    fun tocarListaYt(l: dev.moros.onix.data.ListaYt, desde: Int) {
        scope.launch {
            val llena = if (l.canciones.isNotEmpty()) l else dev.moros.onix.data.ListasYt.completar(context, l)
            if (llena == null) { aviso = "No pude abrir esa playlist"; return@launch }
            val canciones = llena.comoMix().canciones
            if (canciones.isNotEmpty()) reproducir(canciones, desde.coerceIn(0, canciones.lastIndex), nombreDesde = l.titulo)
        }
    }

    /** Abre la página de un artista (InnerTube). Sin canal, se busca por nombre dentro de la pantalla. */
    fun abrirArtista(a: dev.moros.onix.data.ArtistaRecomendado) {
        abrirArtistaYt(dev.moros.onix.data.InnerTube.ArtistaYt(a.nombre, a.canal.orEmpty(), a.canal?.let { dev.moros.onix.data.FotosDeArtista.enMemoria(it) }))
    }

    /** Lo de antes (mix con sus canciones buscadas): queda por si se necesita. */
    fun abrirArtistaComoMix(a: dev.moros.onix.data.ArtistaRecomendado) {
        val mix = dev.moros.onix.data.mixDeArtista(a)
        mixAbierto = mix
        scope.launch {
            val todas = YouTubeMusica.cancionesDeArtista(context, a.nombre)
            if (todas.isEmpty()) return@launch
            val canciones = (todas + a.canciones).filter { it.ytId != null }
                .distinctBy { dev.moros.onix.data.normalTexto(it.titulo) }.take(dev.moros.onix.data.MAX_MIX).map { Remotas.registrar(it) }
            val completo = mix.copy(canciones = canciones)
            if (mixAbierto?.id == mix.id) mixAbierto = completo
            mixPor.entries.filter { it.value.id == mix.id }.forEach { mixPor[it.key] = completo }
        }
    }

    /** Avance de cada descarga por la clave de su recomendación (Explorar y página de artista). */
    val avancePorClave = remember(descargas) {
        descargas.filter { it.activa }.mapNotNull { it.origen }.distinct()
            .mapNotNull { k -> dev.moros.onix.data.avanceDe(descargas) { d -> d.origen == k }?.let { k to it } }.toMap()
    }

    /** Avance de cada canción de internet que se está bajando, por su ID (negativo) de canción. */
    fun avancesPorCancion(): Map<Long, dev.moros.onix.data.Avance> =
        descargas.filter { it.activa }.mapNotNull { d -> d.ytId?.let { Remotas.idDe(it) } }.distinct()
            .mapNotNull { id -> dev.moros.onix.data.avanceDe(descargas) { d -> d.ytId?.let { Remotas.idDe(it) } == id }?.let { id to it } }
            .toMap()

    fun detenerCancion(song: Song) {
        val yt = Remotas.recomendacion(song)?.ytId ?: return
        descargas.filter { it.activa && it.ytId == yt }.forEach { Descargador.cancelar(it.id) }
    }
    val descargarActual: (() -> Unit)? = state.song?.let { Remotas.recomendacion(it) }?.takeUnless { Remotas.esSoundCloud(it.ytId) }?.let { rec -> { descargarRecomendacion(rec) } }

    /** Si la canción ya tiene corazón (tu archivo, o de internet guardada en Favoritos). */
    fun esFavoritaDe(s: Song): Boolean =
        if (!s.esRemota) s.id in favoritos
        else Remotas.recomendacion(s)?.let { rec ->
            tuyaDe(rec)?.let { it.id in favoritos }
                ?: (rec.clave in favoritasAlBajar || favoritasRemotas.any { it.ytId == rec.ytId })
        } == true

    /** El corazón de una canción (también al deslizar en Favoritos). Llamarla otra vez lo deshace. */
    fun alternarFavoritaDe(s: Song) {
        if (!s.esRemota) {
            alternarFavorito(s.id)
        } else {
            // De internet: si ya la tienes, el corazón va a tu archivo; si no, queda en Favoritos SIN bajarla
            // (como en las playlists; sin internet no suena).
            Remotas.recomendacion(s)?.let { rec ->
                val tuya = tuyaDe(rec)
                val yt = rec.ytId
                when {
                    tuya != null -> alternarFavorito(tuya.id)
                    rec.clave in favoritasAlBajar -> dev.moros.onix.data.FavoritasAlBajar.quitar(context, rec.clave)
                    yt != null && dev.moros.onix.data.FavoritasRemotas.tiene(yt) -> dev.moros.onix.data.FavoritasRemotas.quitar(context, yt)
                    else -> Remotas.guardada(s)?.let { g -> dev.moros.onix.data.FavoritasRemotas.poner(context, g) }
                }
            }
        }
    }
    fun pistaExplorar(rec: Recomendacion): Song? =
        rec.clave.removePrefix("local:").toLongOrNull()?.let { porId[it] }
            ?: dev.moros.onix.data.CancionesLocalesMix.de(rec) ?: tuyaDe(rec)
            ?: rec.takeIf { it.ytId != null }?.let { Remotas.registrar(it) }

    // Aviso con "Deshacer" (al deslizar para quitar).
    var avisoDeshacer by remember { mutableStateOf<AvisoDeshacer?>(null) }
    /** Otro tema, u otro color de Foster: se cierra lo que haya encima y se llega al Inicio, ya vestido, con cómo regresar. */
    fun ponerTema(a: Atuendo, regreso: Boolean = true) {
        val antes = Atuendo(dev.moros.onix.theme.DisenoElegido.diseno, theme)
        scope.launch {
            // Con otro tema puesto el color no se ve: se deja listo antes, para que Foster salga ya con él.
            if (antes.diseno != dev.moros.onix.theme.Diseno.FOSTER) themes.select(a.color.id)
            CambioDeTema.deGolpe {
                scope.launch { themes.select(a.color.id) }
                dev.moros.onix.theme.DisenoElegido.elegir(context, a.diseno)
                soloLaApp()
                // Dos veces: la primera llega al Inicio y la segunda cierra lo que tuviera abierto.
                if (pestana != Pestana.INICIO) irA(Pestana.INICIO)
                irA(Pestana.INICIO)
                avisoDeshacer = if (regreso) AvisoDeshacer("Quedó ${a.nombre}", "Regresar a ${antes.nombre}", dura = 15_000) { ponerTema(antes, regreso = false) } else null
            }
        }
    }

    // Avisos de fallos: con el reproductor abierto y si es la que suena, tarjeta sobre la portada;
    // si no, tarjeta arriba como notificación. "¿Cómo lo soluciono?" abre la guía.
    val avisoVisible by dev.moros.onix.data.Avisos.visible.collectAsState()
    val historialAvisos by dev.moros.onix.data.Avisos.historial.collectAsState()
    var guiaAviso by remember { mutableStateOf<Pair<dev.moros.onix.data.CausaFallo, dev.moros.onix.data.AvisoFallo?>?>(null) }
    var avisoVistoEnPortada by remember { mutableStateOf<dev.moros.onix.data.AvisoFallo?>(null) }
    val avisoEnPortada = avisoVisible?.takeIf {
        showPlayer && paginaSonando == null && it.mediaId != null && it.mediaId == state.mediaId
    }
    LaunchedEffect(avisoEnPortada) { if (avisoEnPortada != null) avisoVistoEnPortada = avisoEnPortada }
    // La que falló ya no suena (Foster pasó a la siguiente) y ya la viste en la portada: se quita.
    LaunchedEffect(state.mediaId) { avisoVistoEnPortada?.let { if (it.mediaId != state.mediaId) dev.moros.onix.data.Avisos.cerrar(it) } }
    val avisoArriba = avisoVisible?.takeIf { avisoEnPortada == null && it != avisoVistoEnPortada && bienvenidaVista == true }
    // Junto al artista, mientras la que suena no puede sonar ("Esperando conexión" se queda como estaba).
    val avisoCortoDeLaActual = state.mediaId?.takeIf { state.conError }?.let { id ->
        val ahora = System.currentTimeMillis()
        historialAvisos.firstOrNull { a ->
            a.causa != dev.moros.onix.data.CausaFallo.SIN_RED && ahora - a.cuando < 15 * 60_000L &&
                (a.mediaId == id || (a.causa == dev.moros.onix.data.CausaFallo.BLOQUEO && id.startsWith(Remotas.PREFIJO)))
        }?.corta
    }

    val acciones = PlayerActions(
        onTogglePlay = player::togglePlay,
        onNext = player::next,
        onPrevious = player::previous,
        onSeek = player::seekTo,
        onToggleShuffle = player::toggleShuffle,
        onToggleFavorite = { state.song?.let { alternarFavoritaDe(it) } },
        onSaltar = player::saltar,
        onAnteriorCancion = player::anteriorCancion,
        onDobleVelocidad = player::cambiarDobleVelocidad,
    )


    val encima = remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val automixDj = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // La posición de la canción solo la leen las barras de progreso (no toda la app cada medio segundo).
    CompositionLocalProvider(
        dev.moros.onix.playback.LocalPosicion provides player.posicion,
        LocalCambiarAutomix provides { activo ->
            // Se guarda: si solo valiera para esta cola, se apagaría al poner cualquier otra canción. El aviso al reproductor va aparte
            // por el Modo DJ, que lo prende sin tocar el ajuste: apagarlo ahí no cambia nada guardado y nadie se enteraría.
            automixDj.value?.cancel()
            player.cambiarAutomix(activo)
            scope.launch { prefs.setAutomix(activo) }
        },
        LocalEncima provides encima,
        LocalAutomixDelDj provides { activo ->
            automixDj.value?.cancel()
            automixDj.value = scope.launch {
                player.cambiarAutomix(activo || entreCanciones == dev.moros.onix.data.EntreCanciones.AUTOMIX)
                // Una cola nueva regresa Automix a lo de Ajustes, y eso puede llegar después de este aviso.
                if (activo) repeat(3) {
                    delay(700)
                    if (!dev.moros.onix.playback.EstadoAutomix.activo.value) player.cambiarAutomix(true)
                }
            }
        },
        // El menú de tu foto (Inicio, Explorar y Biblioteca) lleva a lo mismo desde cualquier lado.
        // (Recordado: un objeto nuevo en cada vuelta haría repintar toda la app.)
        LocalAccionesFoto provides remember {
            AccionesFoto(
                onPerfil = { showPerfil = true },
                onEstadisticas = { showEstadisticas = true },
                onAjustes = { showAjustes = true },
            )
        },
    ) {
    Box(Modifier.fillMaxSize().background(Onix.current.palette.background).observarDedo()) {
        if (bienvenidaVista == null) {
            // Leyendo ajustes: pantalla vacía del color del tema.
        } else if (bienvenidaVista == false) {
            BienvenidaOnix(
                perfil = perfil,
                biblioteca = songs.orEmpty(),
                onNombre = { n -> scope.launch { perfilStore.setNombre(n.trim()) } },
                onFoto = { f -> scope.launch { perfilStore.setFoto(f) } },
                onEntrar = { scope.launch { prefs.setWelcomeSeen() } },
            )
        } else {
            // Pestañas: Inicio · Explorar · Biblioteca. Las playlists y los mixes se abren encima de la
            // pestaña (con la barra de abajo visible); el reproductor grande, encima de todo.
            CompositionLocalProvider(
                LocalEnPestanas provides true, LocalYaLaTengo provides yaLaTengo, LocalIrABiblioteca provides { irA(Pestana.BIBLIOTECA) },
                LocalTapado provides sobreLaApp,
                // Aire al final de las listas: la barra de pestañas flotante + la mini barra (si está) + la barra del sistema.
                LocalEspacioMini provides (
                    (if (enDisco) ALTO_BARRA_DISCO else (if (state.song != null && !miniFuera) MedidasMini.espacio else 0.dp) + ALTO_BARRA_PESTANAS) +
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    ),
            ) {
                Box(Modifier.fillMaxSize().nestedScroll(encoge).drawWithContent { if (!sobreLaApp) drawContent() }) {
                    // Atrás desde Explorar o Biblioteca regresa a Inicio (lo de adentro, como la búsqueda o una
                    // playlist abierta, se cierra primero porque registra su propio "atrás" después).
                    BackHandler(enabled = pestana != Pestana.INICIO && abierta == null && mixAbierto == null) { irA(Pestana.INICIO) }
                    // Una playlist, un mix o un artista abiertos encima tapan la pestaña con fondo sólido desde el primer instante.
                    val capaEncima = abierta != null || mixAbierto != null || pilaArtistas.isNotEmpty()
                    val pestanaTapada = sobreLaApp || capaEncima
                    Box(Modifier.fillMaxSize()) {
                        // Cada pestaña recuerda dónde ibas (scroll, búsqueda) al cambiar y regresar.
                        // Cambio instantáneo: el desvanecido dibujaba las dos pestañas a la vez justo al cambiar,
                        // y eso era lo que se sentía trabado. Solo la pestaña se deja de dibujar si está tapada: las
                        // playlists, mixes y artistas de encima viven en esta misma caja.
                        Box(Modifier.fillMaxSize().drawWithContent { if (!pestanaTapada) drawContent() }) {
                        val pestanaVista = pestana
                        CompositionLocalProvider(LocalAlTope provides (alTope[pestanaVista] ?: 0), LocalTapado provides pestanaTapada) {
                        estadoPestanas.SaveableStateProvider(pestanaVista.name) {
                        when (pestanaVista) {
                            Pestana.INICIO -> dev.moros.onix.theme.ConLetraElegida(sobreLuz = true) { InicioOnix(
                                biblioteca = songs.orEmpty(),
                                porId = porId,
                                favoritos = favoritosQuietos,
                                favoritasRemotas = favoritasRemotasCanciones,
                                playlists = playlists,
                                perfil = perfil,
                                player = state,
                                onPlay = { lista, i -> reproducir(lista, i, nombreDesde = "Inicio") },
                                onOpenMix = { mixAbierto = it },
                                onSongMenu = { menuSong = it },
                                onOpenArtista = { a -> abrirArtista(a) },
                                onOpenLista = { abrirListaYt(it) },
                                onAbrirEstreno = { abrirListaYt(it, sencilloSuena = true) },
                                onRecomendacionMenu = { rec -> menuDeRecomendacion(rec) },
                                onIrAExplorar = { irA(Pestana.EXPLORAR) },
                                onAbrirGrimorio = { grimorioAbierto = true },
                                onOpenPerfil = { showPerfil = true },
                                onOpenPlaylist = { abierta = it },
                                cargando = songs == null,
                                onVerEstadisticas = { showEstadisticas = true },
                                onOirVerso = { s, ms ->
                                    when {
                                        state.song?.id != s.id -> reproducir(listOf(s), 0, nombreDesde = "Inicio", desdeMs = ms)
                                        // Ya va por el verso o más adelante: el mismo botón la pausa.
                                        state.isPlaying && player.posicion.value >= ms -> player.togglePlay()
                                        else -> player.oirDesde(ms)
                                    }
                                },
                                onCompartirVerso = { s, ms -> versosDe = PedidoVersos(s, ms) },
                                onMezclar = { dos, ms -> reproducir(dos, 0, aleatorio = false, nombreDesde = dev.moros.onix.data.ContextoEscucha.PAREJA, desdeMs = ms) },
                                onJugar = { juego = it },
                                onOirDisco = { l, i -> reproducir(l.comoMix().canciones, i, aleatorio = false, nombreDesde = l.titulo) },
                                onSonarGrimorio = {
                                    val p = paginasGrimorio.lastOrNull()?.takeIf { it.dia == dev.moros.onix.grimorio.Grimorio.hoy() }
                                    val pares = p?.let { dev.moros.onix.grimorio.Grimorio.resolver(it, porId) }.orEmpty()
                                    when {
                                        p == null || pares.isEmpty() -> grimorioAbierto = true
                                        p.fecha == fechaGrimorio -> player.togglePlay()
                                        else -> {
                                            val desde = dev.moros.onix.grimorio.Grimorio.porDondeVas(p, pares.map { it.first.clave }) { enLinea || !pares[it].second.esRemota }
                                            reproducir(pares.map { it.second }, desde, nombreDesde = "Grimorio · ${p.numero}")
                                            dev.moros.onix.playback.ModoGrimorio.empezar(p.fecha)
                                        }
                                    }
                                },
                                versoPuesto = infoMiniGrimorio?.verso?.takeIf { it > 0 && paginaSonando?.dia == dev.moros.onix.grimorio.Grimorio.hoy() },
                                onAbrirBiblioteca = { f ->
                                    PedidoBiblioteca.filtro = f
                                    irA(Pestana.BIBLIOTECA)
                                    PedidoBiblioteca.volverAlInicio = true
                                },
                                onAbrirArtista = { n ->
                                    val canal = dev.moros.onix.data.ArtistasSeguidos.lista
                                        .firstOrNull { dev.moros.onix.data.normalTexto(it.nombre) == dev.moros.onix.data.normalTexto(n) }?.canal.orEmpty()
                                    abrirArtistaYt(dev.moros.onix.data.InnerTube.ArtistaYt(n, if (enLinea) canal else ARTISTA_LOCAL, null))
                                },
                                onAlternar = player::togglePlay,
                                onSeguirLista = { c, i ->
                                    val clave = c.playlist?.let { "pl:${it.id}" }
                                    if (clave != null && suenaDe(clave)) player.togglePlay()
                                    else reproducir(c.canciones, i, origen = clave, nombreDesde = c.nombre)
                                },
                                onBuscar = {
                                    PedidoExplorar.buscar = true
                                    irA(Pestana.EXPLORAR)
                                    PedidoExplorar.volverAlInicio = true
                                },
                                mixPuesto = { suenaDe("mix:${it.id}") },
                                onTocarMix = { m, s ->
                                    if (suenaDe("mix:${m.id}") && (s == null || s.id == state.song?.id)) player.togglePlay()
                                    else {
                                        val las = m.canciones.filter { enLinea || !it.esRemota }
                                        reproducir(las, las.indexOfFirst { it.id == s?.id }.coerceAtLeast(0), origen = "mix:${m.id}", nombreDesde = m.nombre)
                                    }
                                },
                            ) }
                            Pestana.EXPLORAR -> dev.moros.onix.theme.ConLetraElegida(sobreLuz = true) { ConHojaDeExplorar { DescubrirScreen(
                                biblioteca = songs.orEmpty(),
                                porId = porId,
                                capsulas = capsulas,
                                player = state,
                                onBack = { irA(Pestana.INICIO) },
                                onPlay = { lista, i -> reproducir(lista, i, nombreDesde = "Explorar") },
                                onBorrarCapsula = { id -> capsulaStore.borrar(id) },
                                onSongMenu = { menuSong = it },
                                onDescargar = { descargarRecomendacion(it) },
                                onColaExplorar = { rec -> pistaExplorar(rec)?.let { player.addToQueue(it) } },
                                esFavoritaMix = { rec ->
                                    val local = dev.moros.onix.data.CancionesLocalesMix.de(rec) ?: tuyaDe(rec)
                                    if (local != null) local.id in favoritos else rec.clave in favoritasAlBajar ||
                                        favoritasRemotas.any { it.ytId == rec.ytId }
                                },
                                onFavoritaMix = { rec -> pistaExplorar(rec)?.let { alternarFavoritaDe(it) } },
                                contenidoMatch = { destino ->
                                    when (destino) {
                                        MATCH_FAVORITAS -> songs.orEmpty().filter { it.id in favoritos } + favoritasRemotasCanciones
                                        MATCH_DESCARGAS -> dev.moros.onix.data.DescargasOnix.ids.mapNotNull { porId[it] }
                                        else -> store.playlists.value.firstOrNull { it.id == destino }?.let { cancionesDe(it) }.orEmpty()
                                    }
                                },
                                onGuardarMatch = { rec, destino ->
                                    val local = tuyaDe(rec)
                                    val pista = local ?: Remotas.registrar(rec)
                                    when (destino) {
                                        MATCH_DESCARGAS -> descargarRecomendacion(rec)
                                        MATCH_FAVORITAS -> if (local != null) {
                                            if (local.id !in favoritos) alternarFavorito(local.id)
                                        } else {
                                            Remotas.guardada(pista)?.let { dev.moros.onix.data.FavoritasRemotas.poner(context, it) }
                                        }
                                        else -> {
                                            val pl = store.playlists.value.firstOrNull { it.id == destino }
                                            if (pl != null && !pl.soloLectura) agregarA(pl, listOf(pista))
                                            else if (destino == MIS_MATCHES) store.guardarMatch(MIS_MATCHES, pista)
                                            else aviso = "La playlist ya no está disponible"
                                        }
                                    }
                                },
                                onProbar = { s -> dev.moros.onix.data.ContextoEscucha.probar(s.id); player.probar(s) },
                                onResultadoBusqueda = { s ->
                                    if (dev.moros.onix.playback.Dj.activo || dev.moros.onix.playback.Dj.preparando) {
                                        dev.moros.onix.data.ContextoEscucha.probar(s.id)
                                        player.probar(s)
                                    } else {
                                        dev.moros.onix.data.ContextoEscucha.poner("busqueda", listOf(s.id), s.id)
                                        dev.moros.onix.playback.ModoGrimorio.terminar()
                                        dev.moros.onix.data.OrigenCola.olvidar(context)
                                        reproduccionPendiente = null
                                        player.playAll(listOf(s), 0, shuffle = false)
                                    }
                                },
                                avancePorClave = avancePorClave,
                                onDetenerDescarga = { rec -> descargas.filter { it.activa && it.origen == rec.clave }.forEach { Descargador.cancelar(it.id) } },
                                busquedaPedida = buscarEnInternet,
                                onBusquedaUsada = { buscarEnInternet = null },
                                onOpenLista = { abrirListaYt(it) },
                                onTocarLista = { l, i -> tocarListaYt(l, i) },
                                onPlayDesde = { lista, i, nombre -> reproducir(lista, i, nombreDesde = nombre) },
                                onJugar = { juego = it },
                                onAgregarAPlaylist = { rec -> menuDeRecomendacion(rec) },
                                onAbrirArtistaYt = { a -> abrirArtistaYt(a) },
                                onOpenPlayer = {
                                    Sesion.reproductorMostrado = true
                                    showPlayer = true
                                },
                                onTogglePlay = player::togglePlay,
                                perfil = perfil,
                                onOpenPerfil = { showPerfil = true },
                                onOpenMenu = { showAjustes = true },
                                onOpenDescargar = { linkParaDescargar = null; showDescargar = true },
                                descargando = descargas.count {
                                    it.estado == EstadoDescarga.EN_COLA || it.estado == EstadoDescarga.DESCARGANDO || it.estado == EstadoDescarga.GUARDANDO
                                },
                            ) } }
                            Pestana.BIBLIOTECA -> dev.moros.onix.theme.ConEstiloDeBiblioteca { LibraryScreen(
                                songs = ordenadas,
                                favorites = favoritos,
                                favoritasRemotas = favoritasRemotasCanciones,
                                player = state,
                                onDarPermiso = if (permitido) null else ({ pedirPermiso.launch(permisoAudio) }),
                                // Con internet, su página de internet; sin internet, la tuya.
                                onAbrirArtista = { n, c -> abrirArtistaYt(dev.moros.onix.data.InnerTube.ArtistaYt(n, if (enLinea) c else ARTISTA_LOCAL, null)) },
                                onVolverAlInicio = { irA(Pestana.INICIO) },
                                onPlay = { lista, i -> reproducir(lista, i, nombreDesde = "Tu biblioteca") },
                                onOpenPlayer = {
                                    Sesion.reproductorMostrado = true
                                    showPlayer = true
                                },
                                onTogglePlay = player::togglePlay,
                                onOpenMenu = { showAjustes = true },
                                onLongPress = { menuSong = it },
                                selection = seleccion,
                                onToggleSelect = { id ->
                                    val actual = seleccion.orEmpty()
                                    seleccion = if (id in actual) actual - id else actual + id
                                },
                                onSelectAll = { visibles ->
                                    val ids = visibles.map { it.id }.toSet()
                                    seleccion = if (seleccion.orEmpty().containsAll(ids)) emptySet() else ids
                                },
                                onExitSelection = { seleccion = null },
                                onDeleteSelected = {
                                    val ids = seleccion.orEmpty()
                                    borrar = songs.orEmpty().filter { it.id in ids }.takeIf { it.isNotEmpty() }
                                },
                                onAddSelectedToPlaylist = {
                                    val ids = seleccion.orEmpty()
                                    // En el orden en que se ven en la biblioteca.
                                    agregarAPlaylist = ordenadas.orEmpty().filter { it.id in ids }.takeIf { it.isNotEmpty() }
                                },
                                playlists = playlists,
                                cancionesDe = ::cancionesDe,
                                onOpenPlaylist = { abierta = it.id },
                                onPlaylistLongPress = { menuPlaylist = it },
                                sonandoPlaylistId = origenCola?.takeIf { it.startsWith("pl:") && suenaDe(it) }?.removePrefix("pl:"),
                                onTogglePlaylist = { pl ->
                                    if (suenaDe("pl:${pl.id}")) {
                                        player.togglePlay()
                                    } else {
                                        val lista = cancionesDe(pl).filter { enLinea || !it.esRemota }
                                        if (lista.isNotEmpty()) reproducir(lista, 0, null, origen = "pl:${pl.id}", nombreDesde = pl.nombre)
                                    }
                                },
                                onSeguirLista = { c ->
                                    val clave = c.playlist?.let { dev.moros.onix.data.claveDePlaylist(it.id) }
                                    if (clave != null && suenaDe(clave)) player.togglePlay()
                                    else reproducir(c.canciones, if (c.aMedias) c.desde else 0, origen = clave, nombreDesde = c.nombre)
                                },
                                onNewPlaylist = { editor = EditorPlaylist(null, UUID.randomUUID().toString(), emptyList()) },
                                orden = orden,
                                onOpenOrden = { showOrden = true },
                                perfil = perfil,
                                onOpenPerfil = { showPerfil = true },
                                sugerencias = sugerencias,
                                onCrearDeCarpeta = { carpeta ->
                                    val nueva = Playlist(nombre = nombreDeCarpeta(carpeta), carpeta = carpeta)
                                    store.crear(nueva)
                                    aviso = "Playlist creada y vinculada a la carpeta"
                                    abierta = nueva.id
                                },
                                onIgnorarCarpeta = { carpeta -> scope.launch { prefs.ignorarCarpeta(carpeta) } },
                                onRestaurar = { abrirArchivo.launch(arrayOf("*/*")) },
                                onBuscarEnInternet = { q -> buscarEnInternet = q; irA(Pestana.EXPLORAR) },
                                onIrAExplorar = { irA(Pestana.EXPLORAR) },
                                onRefrescar = { recargas++ },
                                onAbrirGrimorio = { grimorioAbierto = true },
                                onDeslizarBorrar = { song -> borrar = listOf(song) },
                                onDeslizarQuitarFavorita = { song ->
                                    alternarFavoritaDe(song)
                                    avisoDeshacer = AvisoDeshacer("Quitada de favoritos") { alternarFavoritaDe(song) }
                                },
                                onDeslizarAPlaylist = { song -> agregarAPlaylist = listOf(song) },
                            ) }
                        }
                        }
                        }
                        }

                        if (abierta != null) AparecerSuave(abierta) {
                            val pl = playlists.firstOrNull { it.id == (abierta ?: ultimaAbierta) }
                            if (pl != null && pl.grimorio != null) {
                                // Página del Grimorio guardada: su propio diseño y suena como página del Grimorio.
                                val cancionesGr = cancionesDe(pl).filter { enLinea || !it.esRemota }
                                val faltantesGr = cancionesGr.filter { s -> s.esRemota && Remotas.recomendacion(s)?.let { yaLaTienes(it) } != true }
                                dev.moros.onix.grimorio.PlaylistGrimorioScreen(
                                    pl = pl,
                                    canciones = cancionesGr,
                                    player = state,
                                    sonandoAqui = suenaDe("pl:${pl.id}"),
                                    faltan = faltantesGr.size,
                                    onBack = { abierta = null },
                                    onMenu = { menuPlaylist = pl },
                                    onPlay = { lista, i, aleatorio ->
                                        reproducir(lista, i, aleatorio, origen = "pl:${pl.id}", nombreDesde = pl.nombre)
                                        pl.grimorio?.let { f -> if (paginasGrimorio.any { it.fecha == f }) dev.moros.onix.playback.ModoGrimorio.empezar(f) }
                                    },
                                    onTogglePlay = player::togglePlay,
                                    onCompartir = { compartirPlaylist = pl to cancionesGr },
                                    onDescargar = { descargarDe("pl:${pl.id}", faltantesGr) },
                                    onSongMenu = { song -> menuSong = song },
                                )
                            } else if (pl != null) {
                                ConTema(temaSobreLuz()) { PlaylistScreen(
                                    playlist = pl,
                                    canciones = cancionesDe(pl).filter { enLinea || !it.esRemota },
                                    player = state,
                                    perfil = perfil,
                                    guardada = guardadas,
                                    onBack = { abierta = null },
                                    onPlay = { lista, i, aleatorio -> reproducir(lista, i, aleatorio, origen = "pl:${pl.id}", nombreDesde = pl.nombre) },
                                    sonandoAqui = suenaDe("pl:${pl.id}"),
                                    onSongMenu = { song -> menuDesde = pl; menuSong = song },
                                    onReorder = { ids -> store.reordenar(pl.id, ids) },
                                    onPlayDesdeRuleta = { lista, i, mezcla ->
                                        reproducir(lista, i, true, origen = "pl:${pl.id}", nombreDesde = pl.nombre, ordenRuleta = mezcla)
                                    },
                                    onSaltarEnCola = { i -> player.jumpTo(i) },
                                    onOrdenDj = { lista -> player.ordenarComoDj(lista) },
                                    onCambiarRuleta = { mezcla ->
                                        if (suenaDe("pl:${pl.id}")) {
                                            player.ordenarRuletaPlaylist(mezcla)
                                        }
                                    },
                                    onOpenMenu = { menuPlaylist = pl },
                                    onEdit = { editor = EditorPlaylist(pl, pl.id, emptyList()) },
                                    onPlayNext = { player.playNextAll(cancionesDe(pl)); aviso = "Sonará a continuación" },
                                    onAddToQueue = { player.addAllToQueue(cancionesDe(pl)); aviso = "Agregada a la cola" },
                                    onAddSongs = { elegirPara = pl },
                                    onOpenPlayer = {
                                        Sesion.reproductorMostrado = true
                                        showPlayer = true
                                    },
                                    onTogglePlay = player::togglePlay,
                                    avanceFaltantes = dev.moros.onix.data.avanceDe(descargas) { it.grupo == "pl:${pl.id}" },
                                    avancePorCancion = avancesPorCancion(),
                                    onDescargar = { lista -> descargarDe("pl:${pl.id}", lista, pl.carpeta ?: Descargador.CARPETA_GENERAL) },
                                    onDetenerFaltantes = { Descargador.cancelarGrupo("pl:${pl.id}") },
                                    onDetenerCancion = { detenerCancion(it) },
                                    empezarEligiendo = elegirDescargasEn == pl.id,
                                    onEligiendoUsado = { elegirDescargasEn = null },
                                    soloLectura = pl.soloLectura,
                                    redisenada = pl.mixId == null,
                                    onCompartir = { compartirPlaylist = pl to cancionesDe(pl) },
                                    menuEnSoloLectura = true,
                                    onRefrescar = { recargas++ },
                                    onProbarSugerencia = { rec -> player.probar(Remotas.registrar(rec)) },
                                    onAgregarSugerencia = { rec -> agregarA(pl, listOf(Remotas.registrar(rec))) },
                                    onColaSugerencia = { rec -> player.addToQueue(Remotas.registrar(rec)) },
                                    seleccionarDesde = seleccionarEnPlaylist,
                                    onSeleccionUsada = { seleccionarEnPlaylist = null },
                                    onAgregarSeleccion = { lista -> agregarAPlaylist = lista },
                                    onQuitarSeleccion = { lista ->
                                        lista.forEach { store.quitar(pl.id, it.id) }
                                        aviso = if (lista.size == 1) "Quitada de ${pl.nombre}" else "${lista.size} quitadas de ${pl.nombre}"
                                    },
                                    onBorrarSeleccion = { lista -> borrar = lista },
                                    onDeslizarQuitar = { song ->
                                        val antes = pl.canciones
                                        store.quitar(pl.id, song.id)
                                        avisoDeshacer = AvisoDeshacer("Quitada de ${pl.nombre}") {
                                            if (pl.carpeta != null) store.regresar(pl.id, song.id)
                                            else store.agregar(pl.id, listOf(song.id), listOfNotNull(Remotas.guardada(song)))
                                            store.reordenar(pl.id, antes)
                                        }
                                    },
                                    onDeslizarAPlaylist = { song -> agregarAPlaylist = listOf(song) },
                                ) }
                            }
                        }

                        // Página de artista (debajo de un mix/álbum que se abra desde ella; atrás regresa a ella).
                        pilaArtistas.lastOrNull()?.let { art -> AparecerSuave(art.canal + art.nombre) { dev.moros.onix.theme.ConEstiloDeBiblioteca {
                            if (art.canal == ARTISTA_LOCAL) ArtistaLocalScreen(
                                nombre = art.nombre,
                                biblioteca = songs.orEmpty(),
                                player = state,
                                onBack = { pilaArtistas = pilaArtistas.dropLast(1) },
                                onPlay = { lista, i -> reproducir(lista, i, nombreDesde = art.nombre) },
                                onSongMenu = { menuSong = it },
                                onVerEnInternet = if (enLinea) ({
                                    val canal = dev.moros.onix.data.ArtistasSeguidos.lista
                                        .firstOrNull { dev.moros.onix.data.normalTexto(it.nombre) == dev.moros.onix.data.normalTexto(art.nombre) }?.canal.orEmpty()
                                    abrirArtistaYt(dev.moros.onix.data.InnerTube.ArtistaYt(art.nombre, canal, null))
                                }) else null,
                            ) else ArtistaScreen(
                                artista = art,
                                player = state,
                                onBack = { pilaArtistas = pilaArtistas.dropLast(1) },
                                onPlay = { lista, i -> reproducir(lista, i, nombreDesde = art.nombre) },
                                onMenu = { rec -> menuDeRecomendacion(rec) },
                                onDescargar = { descargarRecomendacion(it) },
                                onDetenerDescarga = { rec -> descargas.filter { it.activa && it.origen == rec.clave }.forEach { Descargador.cancelar(it.id) } },
                                avancePorClave = avancePorClave,
                                onAbrirLista = { abrirListaYt(it) },
                                onAbrirArtista = { otro -> abrirArtistaYt(otro) },
                                suyas = remember(songs, art.nombre) { cancionesDelArtista(songs.orEmpty(), art.nombre) },
                                onAbrirTuyas = { abrirArtistaYt(dev.moros.onix.data.InnerTube.ArtistaYt(art.nombre, ARTISTA_LOCAL, null)) },
                            )
                        } } }

                        // En Foto completa se pasa de un mix a otro deslizando: para la pantalla es el mismo lugar.
                        mixAbierto?.let { m -> AparecerSuave(if (dev.moros.onix.data.AparienciaMix.estilo == dev.moros.onix.data.EstiloMix.FOTO && mixesHoy.any { it.id == m.id }) "mixes" else m.id) {
                            val esListaYt = m.id in listasYt
                            // Los mixes que arma Foster tienen su pantalla propia; listas de internet y artistas, la de playlist.
                            if (!esListaYt && mixesHoy.any { it.id == m.id }) {
                                val nuevasMix = remember(m.id, m.canciones, registroApp) { dev.moros.onix.data.nuevasDelMix(m, registroApp) }
                                val porQue = remember(m.id, m.canciones, nuevasMix) { dev.moros.onix.data.porQueDelMix(m, nuevasMix) }
                                ConTema(temaDeHoja()) { MixPorDentro(
                                    mix = m,
                                    canciones = m.canciones.filter { enLinea || !it.esRemota },
                                    estilo = dev.moros.onix.data.AparienciaMix.estilo,
                                    player = state,
                                    sonandoAqui = suenaDe("mix:${m.id}"),
                                    porQue = porQue,
                                    nuevas = nuevasMix,
                                    todos = mixesHoy,
                                    guardado = todasLasPlaylists.any { it.mixId == m.id },
                                    faltan = m.canciones.count { it.esRemota },
                                    avanceDescarga = dev.moros.onix.data.avanceDe(descargas) { it.grupo == "mix:${m.id}" },
                                    onBack = { mixAbierto = null },
                                    onPlay = { lista, i, aleatorio -> reproducir(lista, i, aleatorio, origen = "mix:${m.id}", nombreDesde = m.nombre) },
                                    onQuitarAleatorio = player::toggleShuffle,
                                    onTogglePlay = player::togglePlay,
                                    onSiguiente = player::next,
                                    onSongMenu = { song -> menuSong = song },
                                    onGuardar = { guardarMix = m },
                                    onDescargar = { descargarMixCompleto(m, m.canciones.filter { it.esRemota }) },
                                    onDetenerDescarga = { Descargador.cancelarGrupo("mix:${m.id}") },
                                    onCompartir = { compartirPlaylist = m.comoPlaylist() to m.canciones },
                                    onPlayNext = { player.playNextAll(m.canciones); aviso = "Sonará a continuación" },
                                    onAddToQueue = { player.addAllToQueue(m.canciones); aviso = "Agregado a la cola" },
                                    onAbrirMix = { mixAbierto = it },
                                    onSaltar = player::jumpTo,
                                ) }
                            } else ConTema(temaSobreLuz()) { PlaylistScreen(
                                playlist = m.comoPlaylist(),
                                canciones = m.canciones.filter { enLinea || !it.esRemota },
                                player = state,
                                perfil = perfil,
                                // Una lista de internet que ya sigues sale como "Guardada" (con palomita en el botón).
                                guardada = esListaYt && m.id.startsWith("ytpl:") &&
                                    todasLasPlaylists.any { it.ytLista == m.id.removePrefix("ytpl:") },
                                onBack = { mixAbierto = null },
                                onPlay = { lista, i, aleatorio -> reproducir(lista, i, aleatorio, origen = "mix:${m.id}", nombreDesde = m.nombre) },
                                sonandoAqui = suenaDe("mix:${m.id}"),
                                onSongMenu = { song -> menuSong = song },
                                onReorder = {},
                                onOpenMenu = {},
                                onEdit = {},
                                onPlayNext = { player.playNextAll(m.canciones); aviso = "Sonará a continuación" },
                                onAddToQueue = { player.addAllToQueue(m.canciones); aviso = "Agregado a la cola" },
                                onAddSongs = {},
                                onCompartir = { compartirPlaylist = m.comoPlaylist() to m.canciones },
                                onOpenPlayer = {
                                    Sesion.reproductorMostrado = true
                                    showPlayer = true
                                },
                                onTogglePlay = player::togglePlay,
                                soloLectura = true,
                                // Todas las listas que se abren aquí (internet, "todas sus canciones" de un artista,
                                // olvidadas…) con la pantalla nueva de playlist; la vieja ya no se usa para ellas.
                                redisenada = true,
                                onPlayDesdeRuleta = { lista, i, mezcla ->
                                    reproducir(lista, i, true, origen = "mix:${m.id}", nombreDesde = m.nombre, ordenRuleta = mezcla)
                                },
                                onOrdenDj = { lista -> player.ordenarComoDj(lista) },
                                onCambiarRuleta = { mezcla ->
                                    if (suenaDe("mix:${m.id}")) {
                                        player.ordenarRuletaPlaylist(mezcla)
                                    }
                                },
                                onSaltarEnCola = { i -> player.jumpTo(i) },
                                avanceFaltantes = dev.moros.onix.data.avanceDe(descargas) { it.grupo == "mix:${m.id}" },
                                avancePorCancion = avancesPorCancion(),
                                onDescargar = { lista ->
                                    val yt = listasYt[m.id]
                                    if (yt != null) {
                                        // Playlist de YouTube: SOLO las que faltan, una por una, a su carpeta (con su nombre) y
                                        // con su playlist vinculada. Antes se le pasaba el link entero a yt-dlp, que volvía a
                                        // bajar TODO (y hasta las de más de 50) aunque ya tuvieras varias: duplicados.
                                        val nombre = yt.titulo.replace(Regex("[\\/:*?\"<>|]"), "").trim().take(80).ifBlank { "Playlist" }
                                        val carpeta = "Download/$nombre/"
                                        if (todasLasPlaylists.none { it.carpeta == carpeta }) store.crear(Playlist(nombre = nombre, carpeta = carpeta))
                                        descargarDe("mix:${m.id}", lista, carpeta)
                                    } else {
                                        descargarMixCompleto(m, lista)
                                    }
                                },
                                onDetenerFaltantes = { Descargador.cancelarGrupo("mix:${m.id}") },
                                onDetenerCancion = { detenerCancion(it) },
                                // Los de artistas recomendados no se pueden seguir (no se rehacen solos).
                                onGuardar = { guardarMix = m },
                                onRefrescar = { recargas++ },
                            ) }
                        } }
                    }
                    // La mini barra y las pestañas van ENCIMA del contenido; las listas dejan LocalEspacioMini de aire al
                    // final para que nada quede tapado.
                    val barra = dev.moros.onix.theme.BarraElegida.estilo
                    val miniAqui = state.song != null && !miniFuera
                    // Una pantalla nueva empieza con las pestañas a la vista. También al abrir el reproductor: al cerrarlo
                    // con un pellizco regresa al lugar de la mini con la barra abierta.
                    LaunchedEffect(pestana, abierta, mixAbierto, pilaArtistas, showPlayer, miniAqui) { encoge.abrir() }
                    if (enDisco) {
                        PildoraDisco(
                            pestana, { t -> irA(t) }, conDisco = { state.song != null && (discoRegresa || dev.moros.onix.theme.DisenoElegido.discoSuelto == null) },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    } else BarraDeAbajo(
                        barra, pestana, { t -> irA(t) },
                        // Una del Grimorio que va velada no adelanta su color.
                        song = state.song.takeIf { miniAqui && !miniDeGrimorio },
                        modifier = Modifier.align(Alignment.BottomCenter),
                        encogida = { encoge.encogida },
                        onAbrir = encoge::abrir,
                        grimorio = miniAqui && miniDeGrimorio,
                        piso = { HojaALaVista.hoja?.takeIf { !capaEncima }?.tintas(mas = 1f)?.hojaAbajo },
                        mini = if (!miniAqui) null else ({
                            MiniArrastrable(
                                state,
                                onOpen = {
                                    Sesion.reproductorMostrado = true
                                    showPlayer = true
                                },
                                onTogglePlay = player::togglePlay,
                                onNext = player::next,
                                onSacar = { donde ->
                                    miniX = donde.x
                                    miniY = donde.y
                                    miniOculto = null
                                    miniFuera = true
                                },
                                entrarCreciendo = miniCreciendo,
                                onEntro = { miniCreciendo = false },
                                grimorio = miniDeGrimorio,
                                grimorioTitulo = paginaSonando?.let { "Grimorio · ${it.numero}" } ?: dev.moros.onix.data.OrigenCola.actual?.nombre.orEmpty(),
                                grimorioInfo = infoMiniGrimorio,
                                barra = barra,
                            )
                        }),
                    )
                }
            }
        }

        // Sin permiso de la música: un aviso dentro de la app (una vez por sesión) y la hoja antes de descargar.
        if (bienvenidaVista == true && !permitido && !avisoPermisoCerrado && !AvisoPermisoSesion.cerrado && pestana == Pestana.INICIO && !showPlayer) {
            AvisoPermiso(
                onTocar = { AvisoPermisoSesion.cerrado = true; pedirPermiso.launch(permisoAudio) },
                onCerrar = { AvisoPermisoSesion.cerrado = true; avisoPermisoCerrado = true },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        // Versión nueva en los Releases de Foster: se revisa al abrir (máx. 1 vez al día) o desde Ajustes.
        if (bienvenidaVista == true) AvisoActualizacion(revisarActualizacion)

        if (hojaPermiso) {
            HojaPermiso(
                onDar = { hojaPermiso = false; pedirPermiso.launch(permisoAudio) },
                onAhoraNo = { hojaPermiso = false; accionConPermiso = null },
            )
        }

        if (enDisco) {
            // El disco va encima de todo lo de las pestañas aunque esté en su lugar: así sale a cualquier parte sin cambiar de capa.
            if (state.song != null && bienvenidaVista == true) {
                Tapable(sobreLaApp) {
                    DiscoDeAbajo(
                        state, velada = infoMiniGrimorio?.velada == true, onRegresando = { discoRegresa = it },
                        onOpen = { Sesion.reproductorMostrado = true; showPlayer = true },
                        onTogglePlay = player::togglePlay, onNext = player::next,
                    )
                }
            }
        } else if (miniFuera && state.song != null && bienvenidaVista == true) {
            // El mini reproductor sacado de su lugar: píldora flotante o disco escondido en un costado.
            Tapable(sobreLaApp) {
                MiniFlotante(
                    state,
                    x = miniX,
                    y = miniY,
                    oculto = miniOculto,
                    onMover = { x, y, lado ->
                        miniX = x
                        miniY = y
                        miniOculto = lado
                    },
                    onAcomodar = { miniCreciendo = true; miniFuera = false; miniOculto = null },
                    onOpen = {
                        Sesion.reproductorMostrado = true
                        showPlayer = true
                    },
                    onTogglePlay = player::togglePlay,
                    onNext = player::next,
                    onAbrirPorPellizco = {
                        transicionSuave = true
                        Sesion.reproductorMostrado = true
                        showPlayer = true
                    },
                    grimorio = paginaSonando != null,
                    grimorioInfo = infoMiniGrimorio,
                )
            }
        }

        // Las escuchadas de la página las cuenta el SERVICIO (ver PlaybackService.revisarGrimorio).
        val pantallaEstadisticas: @Composable () -> Unit = {
            EstadisticasNuevas(
                porId = porId,
                onPlay = { lista, i -> reproducir(lista, i, nombreDesde = "Tus estadísticas") },
                onArtista = { nombre ->
                    // La página del artista va debajo de Ajustes y del Perfil: se cierra lo que la taparía.
                    showEstadisticas = false; estadisticasSobrePerfil = false; showPerfil = false; showAjustes = false
                    abrirArtistaYt(dev.moros.onix.data.InnerTube.ArtistaYt(nombre, "", null))
                },
                onBack = { showEstadisticas = false; estadisticasSobrePerfil = false },
            )
        }
        if (grimorioAbierto && bienvenidaVista == true) {
            Tapable(sobreGrimorio) {
                dev.moros.onix.grimorio.GrimorioScreen(
                    porId = porId,
                    biblioteca = songs.orEmpty(),
                    player = state,
                    fechaSonando = fechaGrimorio,
                    onReproducir = { p, canciones, desde, aleatorio ->
                        reproducir(canciones, desde, aleatorio = aleatorio, nombreDesde = "Grimorio · ${p.numero}")
                        dev.moros.onix.playback.ModoGrimorio.empezar(p.fecha)
                    },
                    onTogglePlay = player::togglePlay,
                    guardado = guardadoGrimorio,
                    onEstadisticas = { showEstadisticas = true },
                    onPlaySongs = { lista, i -> reproducir(lista, i, nombreDesde = "Grimorio") },
                    onSongMenu = { menuSong = it },
                    onSellar = { capsulaPara = it },
                    onBack = { grimorioAbierto = false },
                    onSecreto = { abrirTuAnio(0) },
                    onAbrirReproductor = { Sesion.reproductorMostrado = true; showPlayer = true },
                )
            }
        }
        juego?.takeIf { bienvenidaVista == true }?.let { modo ->
            Tapable(sobreJuego) {
                dev.moros.onix.theme.ConLetraElegida(sobreLuz = true) {
                    dev.moros.onix.juego.JuegoScreen(
                        modo = modo,
                        porId = porId,
                        musica = musicaDeLaApp,
                        onModo = { juego = it },
                        onOir = { lista, i -> reproducir(lista, i, aleatorio = false, nombreDesde = dev.moros.onix.juego.Juego.NOMBRE) },
                        onCerrar = { juego = null },
                    )
                }
            }
        }
        // Abiertas desde el Perfil se pintan encima de él (más abajo): atrás regresa al Perfil y luego a Ajustes.
        if (showEstadisticas && !estadisticasSobrePerfil && bienvenidaVista == true) {
            Tapable(sobreEstadisticas) {
                pantallaEstadisticas()
            }
        }
        if (showAjustes && bienvenidaVista == true) {
            Tapable(sobreAjustes) {
                AjustesScreen(
                    current = theme,
                    sonando = state.song,
                    muestra = { estadoDeMuestra(state, songs.orEmpty()) },
                    acciones = menuAcciones,
                    perfil = perfil,
                    alTerminar = alTerminar,
                    onAlTerminar = { v -> scope.launch { prefs.setAlTerminar(v) } },
                    entre = entreCanciones,
                    onEntre = { v -> scope.launch { prefs.setEntreCanciones(v) } },
                    fundido = segundosFundido,
                    onFundido = { v -> scope.launch { prefs.setFundido(v) } },
                    incluirWhatsApp = incluirWhatsApp,
                    detenerAlCerrar = detenerAlCerrar,
                    respaldoAuto = guardadas,
                    idsMusica = remember(songs) { songs.orEmpty().filter { !it.esRemota }.map { it.id } },
                    onPerfilYRespaldo = { showPerfil = true },
                    onVerBienvenida = { showAjustes = false; scope.launch { prefs.setWelcomeSeen(false) } },
                    onBuscarActualizacion = { revisarActualizacion++ },
                    onReleerMusica = { recargas++ },
                    onDuplicados = { verDuplicados = true },
                    onPonerTema = { ponerTema(it) },
                    abrirEn = ajustesDelReproductor,
                    onBack = {
                        if (ajustesDelReproductor != null && state.song != null) {
                            transicionSuave = true
                            showPlayer = true
                            // Se quita cuando el reproductor ya lo tapó: antes, en medio se asomaría el Inicio.
                            scope.launch { kotlinx.coroutines.delay(200); showAjustes = false }
                        } else showAjustes = false
                    },
                    onIr = { destino ->
                        when (destino) {
                            DestinoAjuste.ECUALIZADOR -> showEcualizador = true
                            DestinoAjuste.VELOCIDAD -> showVelocidad = true
                            DestinoAjuste.TEMPORIZADOR -> showTemporizador = true
                            DestinoAjuste.LETRA, DestinoAjuste.ROLO -> {
                                if (state.song == null) {
                                    aviso = "Pon una canción y ábrelo desde el reproductor"
                                } else {
                                    showAjustes = false
                                    showPlayer = true
                                }
                            }
                        }
                    },
                )
            }
        }

        // A dónde regresa el grande al cerrarlo con pellizco: la cápsula si está fuera, si no la mini barra.
        val densidadApp = androidx.compose.ui.platform.LocalDensity.current
        val barraSistemaPx = WindowInsets.navigationBars.getBottom(densidadApp).toFloat()
        val barraEstadoPx = with(densidadApp) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
        fun destinoMini(w: Float, h: Float): androidx.compose.ui.geometry.Rect = with(densidadApp) {
            if (enDisco) {
                LugarDelDisco(w, h, barraEstadoPx, barraSistemaPx, density).caja(dev.moros.onix.theme.DisenoElegido.discoSuelto)
            } else if (miniFuera) {
                androidx.compose.ui.geometry.Rect(
                    androidx.compose.ui.geometry.Offset(miniX, miniY),
                    androidx.compose.ui.geometry.Size(MedidasMini.capsulaAncho.toPx(), MedidasMini.capsulaAlto.toPx()),
                )
            } else {
                val alto = MedidasMini.alto.toPx()
                val y = h - barraSistemaPx - ALTO_BARRA_PESTANAS.toPx() - alto - MedidasMini.margen.toPx()
                androidx.compose.ui.geometry.Rect(MedidasMini.margen.toPx(), y, w - MedidasMini.margen.toPx(), y + alto)
            }
        }

        Tapable(sobreReproductor) {
            AnimatedVisibility(
                visible = showPlayer && bienvenidaVista == true,
                // Por pellizco no se desliza: aparece (al abrir, la pantalla ya se expandió; al cerrar, ya se encogió).
                enter = if (transicionSuave) androidx.compose.animation.fadeIn(tween(120)) else slideInVertically(tween(320)) { it },
                exit = if (transicionSuave) androidx.compose.animation.fadeOut(tween(160)) else slideOutVertically(tween(260)) { it },
            ) {
                // Solo cuando ya quedó quieto y entero: mientras sube o baja todavía se ve lo de abajo.
                val asentado = transition.currentState == androidx.compose.animation.EnterExitState.Visible &&
                    transition.targetState == androidx.compose.animation.EnterExitState.Visible
                LaunchedEffect(asentado) { reproductorEncima = asentado }
                DisposableEffect(Unit) { onDispose { reproductorEncima = false; pellizcoDestapa = false } }
                if (paginaSonando != null) {
                    dev.moros.onix.grimorio.ReproductorSello(
                        state = state,
                        pagina = paginaSonando,
                        porId = porId,
                        liked = state.song?.id?.let { it in favoritos } == true,
                        remota = state.song?.esRemota == true,
                        descargada = state.song?.let { Remotas.recomendacion(it) }?.let { yaLaTienes(it) } == true,
                        actions = acciones,
                        onClose = { showPlayer = false },
                        onMenu = { showMenu = true },
                        onAgregarAPlaylist = state.song?.let { s -> { agregarAPlaylist = listOf(s) } },
                        onCompartir = state.song?.let { s -> { compartir(s) } },
                        onDescargar = { descargarActual?.invoke() },
                        onCancion = { s -> player.probar(s) },
                    )
                } else if (dev.moros.onix.playback.Dj.suena(state.mediaId)) {
                    // Rolo (el DJ): su propio reproductor mientras suena lo que él puso.
                    CerrarConPellizco(state.song, destino = ::destinoMini, onCerrar = { transicionSuave = true; showPlayer = false }, onDestapando = { pellizcoDestapa = it }) {
                        ReproductorRolo(
                            state = state,
                            actions = acciones,
                            onClose = { showPlayer = false },
                            onOpcionesCancion = { state.song?.let { menuSong = it } },
                        )
                    }
                } else CompositionLocalProvider(
                    LocalAlDejarVerso provides state.song?.id.let { id -> remember(id) { { ms: Long -> state.song?.takeIf { !dev.moros.onix.data.Radios.esRadio(it) }?.let { versosDe = PedidoVersos(it, ms) }; Unit } } },
                ) { CerrarConPellizco(state.song, destino = ::destinoMini, onCerrar = { transicionSuave = true; showPlayer = false }, onDestapando = { pellizcoDestapa = it }) { ReproductorOnix(
                    state = state,
                    liked = state.song?.let { s ->
                        if (!s.esRemota) s.id in favoritos
                        else Remotas.recomendacion(s)?.let { rec ->
                            tuyaDe(rec)?.let { it.id in favoritos }
                                ?: (rec.clave in favoritasAlBajar || favoritasRemotas.any { it.ytId == rec.ytId })
                        } == true
                    } == true,
                    actions = acciones,
                    onClose = { showPlayer = false },
                    onOpenMenu = { showMenu = true },
                    onMenuCancion = { state.song?.let { menuSong = it } },
                    alTerminar = alTerminar,
                    onAlTerminar = { m -> scope.launch { prefs.setAlTerminar(m) } },
                    velocidad = player.velocidad(),
                    onVelocidad = { showVelocidad = true },
                    onElegirVelocidad = { player.setVelocidad(it) },
                    onTemporizador = { showTemporizador = true },
                    onEcualizador = { showEcualizador = true },
                    onJump = { i -> player.jumpTo(i) },
                    onRemove = { i -> player.removeAt(i) },
                    onMove = { de, a -> player.move(de, a) },
                    onReorderShuffled = { orden -> player.reorderShuffled(orden) },
                    onAgregarCancion = { s -> agregarAPlaylist = listOf(s) },
                    aviso = avisoEnPortada,
                    avisoCorto = avisoCortoDeLaActual,
                    onAvisoGuia = { avisoEnPortada?.let { guiaAviso = it.causa to it } },
                    onAvisoCerrar = { avisoEnPortada?.let { dev.moros.onix.data.Avisos.cerrar(it) } },
                    onAvisoReintentar = avisoEnPortada?.let { a -> { dev.moros.onix.data.Avisos.cerrar(a); player.reintentar() } },
                    dobleVelocidad = player.dobleVelocidad,
                    // Sin origen conocido (lo que entró después: parecidas, una búsqueda…): de dónde es la canción.
                    sonandoDesde = (if (dev.moros.onix.playback.Dj.suena(state.mediaId)) "DJ ${dev.moros.onix.playback.Dj.NOMBRE}" else null)
                        ?: state.song?.let { dev.moros.onix.data.OrigenCola.de(it.id) }?.nombre ?: state.song?.let {
                        when {
                            dev.moros.onix.data.Radios.esRadio(it) -> "Radio"
                            it.esRemota -> "Internet"
                            else -> "Tu biblioteca"
                        }
                    },
                    onCompartir = state.song?.takeIf { !dev.moros.onix.data.Radios.esRadio(it) }?.let { s -> { compartir(s) } },
                    onAgregarAPlaylist = state.song?.takeIf { !dev.moros.onix.data.Radios.esRadio(it) }?.let { s -> { agregarAPlaylist = listOf(s) } },
                    onComentarios = comentariosDeLaActual,
                    remota = state.song?.let { it.esRemota && !dev.moros.onix.data.Radios.esRadio(it) } == true,
                    enVivo = state.song?.let { dev.moros.onix.data.Radios.esRadio(it) } == true,
                    onDescargar = { descargarActual?.invoke() },
                    avanceDescarga = state.song?.takeIf { it.esRemota }?.let { avancesPorCancion()[it.id] },
                    // Ya se bajó (sigue sonando la de internet en la cola): ✓ en vez de ⬇, para no bajarla otra vez.
                    descargada = state.song?.let { Remotas.recomendacion(it) }?.let { yaLaTienes(it) } == true,
                    onDetenerDescarga = { state.song?.let { detenerCancion(it) } },
                    onArtista = { state.song?.let { irAlArtistaDe(it) } },
                    videoclip = videoActual ?: videoclip?.takeIf { enLinea && it.first == state.song?.id }?.second,
                    enVideo = videoActual != null,
                    onVideo = { ver ->
                        val clip = videoclip?.takeIf { it.first == state.song?.id }?.second
                        player.ponerVideo(if (ver) clip else null)
                    },
                    vistaVideo = { m -> VistaVideo(player, m) },
                    esFavorita = ::esFavoritaDe,
                    onAlternarFavorita = ::alternarFavoritaDe,
                ) } }
            }
        }

        comentariosDe?.let { s -> ComentariosSheet(s, onDismiss = { comentariosDe = null }) }
        // Con el reproductor abierto y en línea: ¿la canción tiene videoclip? (para el selector "Canción | Video").
        LaunchedEffect(showPlayer, state.song?.id, enLinea) {
            val s = state.song ?: return@LaunchedEffect
            if (!showPlayer || !enLinea || paginaSonando != null) return@LaunchedEffect
            if (videoclip?.first == s.id) return@LaunchedEffect
            videoclip = s.id to dev.moros.onix.data.Videos.videoclip(context, s)
        }
        buscandoRec?.let { rec ->
            OnixSheet(onDismiss = { trabajoRec?.cancel(); buscandoRec = null }) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = Onix.current.palette.textSecondary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        OnixText(rec.titulo, size = Onix.current.text(16), color = Onix.current.palette.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(2.dp))
                        OnixText("Buscándola…", size = Onix.current.text(13), color = Onix.current.palette.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        menuSong?.let { song ->
            val desde = menuDesde
            fun cerrar() {
                menuSong = null
                menuDesde = null
            }
            val esRadio = dev.moros.onix.data.Radios.esRadio(song)
            // Abierto manteniendo presionado (el dedo sigue abajo): primero la rueda. Con el ⋮, la hoja directo.
            var enRueda by remember(song) { mutableStateOf(DedoApp.abajo && !esRadio) }
            val centroRueda = remember(song) { DedoApp.pos }
            if (enRueda) {
                RuedaCancion(
                    centro = centroRueda,
                    favorita = esFavoritaDe(song),
                    acciones = AccionRueda.entries.toList(),
                    onSoltar = { accion ->
                        when (accion) {
                            null -> enRueda = false
                            AccionRueda.FAVORITA -> {
                                val era = esFavoritaDe(song)
                                cerrar(); alternarFavoritaDe(song)
                                aviso = if (era) "Quitada de Favoritas" else "Agregada a Favoritas"
                            }
                            AccionRueda.SIGUIENTE -> { cerrar(); player.playNext(song); aviso = "Sonará a continuación" }
                            AccionRueda.COLA -> { cerrar(); player.addToQueue(song); aviso = "Agregada a la cola" }
                            AccionRueda.PLAYLIST -> { cerrar(); agregarAPlaylist = listOf(song) }
                            AccionRueda.COMPARTIR -> {
                                cerrar(); compartir(song)
                                dev.moros.onix.data.Acciones.anotar(context, dev.moros.onix.data.Acciones.COMPARTIR, song.id, song.title, song.artist)
                            }
                        }
                    },
                )
            } else SongMenuSheet(
                favorita = esFavoritaDe(song),
                onFavorita = if (esRadio) null else ({ alternarFavoritaDe(song) }),
                veces = escuchas[song.id] ?: 0,
                song = song,
                onPlayNext = { cerrar(); player.playNext(song); aviso = "Sonará a continuación" },
                onAddToQueue = { cerrar(); player.addToQueue(song); aviso = "Agregada a la cola" },
                onAddToPlaylist = { cerrar(); agregarAPlaylist = listOf(song) },
                onCapsula = { cerrar(); capsulaPara = song },
                onRemoveFromPlaylist = desde?.let { pl ->
                    {
                        cerrar()
                        // En una vinculada el archivo se queda en la carpeta: solo sale de la playlist.
                        store.quitar(pl.id, song.id)
                        aviso = "Quitada de ${pl.nombre}"

                    }
                },
                onInfo = { cerrar(); infoSong = song },
                onDescargar = Remotas.recomendacion(song)?.let { rec -> { cerrar(); descargarRecomendacion(rec) } },
                // Desde una playlist abierta se selecciona ahí mismo; si no, en la biblioteca.
                onSelect = {
                    cerrar()
                    if (desde != null && abierta == desde.id) {
                        seleccionarEnPlaylist = song.id
                    } else {
                        abierta = null
                        seleccion = setOf(song.id)
                    }
                },
                onDelete = { cerrar(); borrar = listOf(song) },
                onDismiss = { cerrar() },
                onEditar = if (song.esRemota) null else ({ cerrar(); editarSong = song }),
                onPortada = if (dev.moros.onix.data.Radios.esRadio(song)) null else ({ cerrar(); portadaSong = song }),
                onVolumen = if (song.esRemota) null else ({ cerrar(); volumenSong = song }),
                onIrAlArtista = { cerrar(); irAlArtistaDe(song) },
                onEstadisticas = if (dev.moros.onix.data.Radios.esRadio(song)) null else ({ cerrar(); estadisticasSong = song }),
                onRadio = if (dev.moros.onix.data.Radios.esRadio(song)) null else ({ cerrar(); comenzarRadio(song) }),
                onCompartir = if (dev.moros.onix.data.Radios.esRadio(song)) null else ({
                    cerrar(); compartir(song)
                    dev.moros.onix.data.Acciones.anotar(context, dev.moros.onix.data.Acciones.COMPARTIR, song.id, song.title, song.artist)
                }),
                noMeInteresa = remember(song, dev.moros.onix.data.NoMeInteresa.version) { dev.moros.onix.data.NoMeInteresa.hay(context, song.title, song.artist) },
                onNoMeInteresa = if (dev.moros.onix.data.Radios.esRadio(song)) null else ({
                    cerrar()
                    val ya = dev.moros.onix.data.NoMeInteresa.hay(context, song.title, song.artist)
                    dev.moros.onix.data.NoMeInteresa.poner(context, song, !ya)
                    aviso = if (ya) "Foster la puede volver a recomendar" else "Foster ya no te la va a recomendar"
                }),
                onRecortar = if (song.esRemota || song.durationMs <= 0) null else ({ cerrar(); recorteSong = song }),
                onTono = if (song.esRemota) null else ({ cerrar(); tonoSong = song }),
            )
        }
        artistasElegir?.let { lista ->
            ElegirArtistaSheet(
                artistas = lista,
                onDismiss = { artistasElegir = null },
                onElegir = { a -> artistasElegir = null; abrirArtistaDeCancion(a) },
            )
        }
        if (verDuplicados) {
            val grupos = remember(songs) { dev.moros.onix.data.Duplicados.buscar(songs.orEmpty()) }
            DuplicadosSheet(
                grupos = grupos,
                onBorrar = { quedan, aBorrar ->
                    verDuplicados = false
                    // Primero: playlists y favoritas pasan a la copia que se queda (así no se pierde nada).
                    quedan.forEach { (viejo, queda) ->
                        store.reemplazar(viejo, queda.id)
                        if (viejo in favoritos && queda.id !in favoritos) alternarFavorito(queda.id)
                    }
                    borrar = aBorrar
                },
                onDismiss = { verDuplicados = false },
            )
        }
        editarSong?.let { s ->
            EditarCancionSheet(s, onPortada = { portadaSong = s }, onGuardado = { editarSong = null; recargas++ }, onDismiss = { editarSong = null })
        }
        portadaSong?.let { s ->
            // Su álbum como lo arma la Biblioteca: una carpeta con música revuelta no cuenta como álbum.
            val delAlbum = remember(s.id) {
                if (s.esRemota || s.album.isBlank()) emptyList()
                else agrupar(songs.orEmpty().filter { it.album == s.album }, porArtista = false).firstOrNull()?.canciones.orEmpty()
            }
            EditorPortada(s, delAlbum, sonando = state.isPlaying && state.song?.id == s.id, onAviso = { aviso = it }, onCerrar = { portadaSong = null })
        }
        volumenSong?.let { s -> GananciaSheet(s, onDismiss = { volumenSong = null }) }
        estadisticasSong?.let { s -> EstadisticasCancionSheet(s, onDismiss = { estadisticasSong = null }) }
        if (showEcualizador) EcualizadorSheet(onDismiss = { showEcualizador = false })
        recorteSong?.let { s ->
            TonoSheet(s, onPausarMusica = { if (state.isPlaying) player.togglePlay() },
                onDismiss = { recorteSong = null }, recorteLibre = true)
        }
        tonoSong?.let { s -> TonoSheet(s, onPausarMusica = { if (state.isPlaying) player.togglePlay() }, onDismiss = { tonoSong = null }) }
        compartidaAbierta?.let { rec ->
            val tuya = tuArchivoDe(rec)
            CancionCompartidaSheet(
                rec = rec,
                oculta = compartidaOculta,
                cargando = compartidaCargando,
                laTienes = tuya != null || yaLaTienes(rec),
                descargando = descargas.any { it.activa && (it.origen == rec.clave || it.ytId == rec.ytId) },
                onEscuchar = {
                    val s = tuya ?: Remotas.registrar(rec)
                    if (s.esRemota && !hayInternet(context)) aviso = "Sin internet: esa canción no está descargada"
                    else if (compartidaOculta) {
                        // Oculta: suena y se revela AHÍ MISMO (la hojita se queda para ver qué era).
                        dev.moros.onix.data.Compartir.revelar(context, compartidaClave)
                        compartidaOculta = false
                        reproducir(listOf(s), 0, nombreDesde = "Compartida contigo")
                    } else {
                        compartidaAbierta = null
                        reproducir(listOf(s), 0, nombreDesde = "Compartida contigo"); showPlayer = true
                    }
                },
                onGuardar = { compartidaAbierta = null; agregarAPlaylist = listOf(tuya ?: Remotas.registrar(rec)) },
                onDescargar = { descargarRecomendacion(rec) },
                onDismiss = { compartidaAbierta = null },
            )
        }
        compartirPlaylist?.let { (pl, canciones) ->
            CompartirPlaylistSheet(
                nombre = pl.nombre,
                cuantas = canciones.size,
                onElegir = { oculta ->
                    compartirPlaylist = null
                    subirPlaylist(pl, canciones, oculta)
                },
                onDismiss = { compartirPlaylist = null },
            )
        }
        falloCompartir?.let { f ->
            NoSalioElLink(
                titulo = f.titulo,
                porque = f.porque,
                onReintentar = f.reintentar?.let { r -> { falloCompartir = null; r() } },
                onSoloNombre = f.soloNombre?.let { t -> { falloCompartir = null; mandarTexto(t, f.envio) } },
                onDismiss = { falloCompartir = null },
            )
        }
        preparandoPlaylist?.let { (nombre, van, total) ->
            OnixSheet(onDismiss = {}) {
                TituloSeccion("COMPARTIR «${nombre.uppercase()}»")
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp)) {
                    val o = Onix.current
                    val listo = total > 0 && van >= total
                    OnixText(
                        if (listo) "Creando el link…" else "Buscando tus canciones · $van de $total",
                        size = o.text(14), color = o.palette.textPrimary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    val avance by androidx.compose.animation.core.animateFloatAsState(if (total > 0) van.toFloat() / total else 0f, label = "avance")
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(o.palette.border)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(avance).background(o.palette.accent))
                    }
                    Spacer(Modifier.height(8.dp))
                    OnixText("La próxima vez será casi al instante: lo que encuentre se queda guardado.", size = o.text(12), color = o.palette.textSecondary, align = TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(16.dp))
                    OnixText(
                        "Cancelar", size = o.text(14), color = o.palette.textSecondary,
                        modifier = Modifier.align(Alignment.End).clickableSinOnda { trabajoPlaylist?.cancel(); preparandoPlaylist = null }.padding(8.dp),
                    )
                }
            }
        }
        playlistRecibida?.let { lista ->
            val canciones = remember(lista, songs) {
                lista.canciones.map { g -> tuArchivoDe(g.comoRecomendacion()) ?: Remotas.registrar(g) }
            }
            PlaylistCompartidaSheet(
                lista = lista,
                oculta = playlistRecibidaOculta,
                tuyas = canciones.count { !it.esRemota },
                guardada = playlistRecibidaGuardada,
                descargando = descargas.any { it.activa && it.grupo == "comp:${lista.codigo}" },
                onEscuchar = {
                    if (playlistRecibidaOculta) {
                        dev.moros.onix.data.Compartir.revelar(context, "p:${lista.codigo}")
                        playlistRecibidaOculta = false
                        reproducir(canciones, 0, nombreDesde = lista.nombre)
                    } else {
                        playlistRecibida = null
                        reproducir(canciones, 0, nombreDesde = lista.nombre)
                        showPlayer = true
                    }
                },
                onGuardar = {
                    store.crear(
                        Playlist(
                            nombre = lista.nombre,
                            creador = "Compartida",
                            canciones = canciones.map { it.id },
                            remotas = canciones.mapNotNull { Remotas.guardada(it) },
                        ),
                    )
                    playlistRecibidaGuardada = true
                    aviso = "Guardada en tu biblioteca"
                },
                onDescargar = { descargarDe("comp:${lista.codigo}", canciones.filter { it.esRemota }) },
                onDismiss = { playlistRecibida = null },
            )
        }
        compartirEleccion?.let { s ->
            CompartirSheet(
                song = s,
                admiteOculta = Remotas.recomendacion(s)?.ytId?.let { dev.moros.onix.data.Compartir.admiteOculta(it) } ?: true,
                onElegir = { oculta -> compartirEleccion = null; compartirAhora(s, oculta) },
                onDismiss = { compartirEleccion = null },
                // Si todavía no se ha buscado su letra se ofrece: al abrir se busca y, si no tiene, se dice.
                onVersos = if (dev.moros.onix.data.Letras.enMemoria(s).let { it == dev.moros.onix.data.Letras.Letra.NoHay || it == dev.moros.onix.data.Letras.Letra.Instrumental }) null else {
                    {
                        compartirEleccion = null
                        // Si es la que suena, empieza en el verso que va.
                        versosDe = PedidoVersos(s, if (state.song?.id == s.id) player.posicion.value - (LetraReproductor.ajustes[s.id] ?: 0L) else null)
                    }
                },
            )
        }
        versosDe?.let { pedido ->
            CompartirVersos(
                pedido, musicaDeLaApp,
                onCompartido = { dev.moros.onix.data.Acciones.anotar(context, dev.moros.onix.data.Acciones.COMPARTIR, pedido.song.id, pedido.song.title, pedido.song.artist) },
                onCerrar = { versosDe = null },
            )
        }
        if (showTemporizador) TemporizadorSheet(onDismiss = { showTemporizador = false })
        if (showSalida) HojaSalida(state.isPlaying) { showSalida = false }
        if (showVelocidad) VelocidadSheet(player.velocidad(), onElegir = { player.setVelocidad(it) }, onDismiss = { showVelocidad = false })
        agregarAPlaylist?.let { canciones ->
            AddToPlaylistSheet(
                songs = canciones,
                playlists = playlists.filterNot { it.soloLectura },
                portadas = ::cancionesDe,
                onPick = { pl ->
                    agregarAPlaylist = null
                    agregarA(pl, canciones)
                    seleccion = null
                },
                onNew = {
                    agregarAPlaylist = null
                    editor = EditorPlaylist(null, UUID.randomUUID().toString(), canciones.map { it.id })
                },
                onDismiss = { agregarAPlaylist = null },
            )
        }
        editor?.let { e ->
            PlaylistEditor(
                original = e.original,
                nuevaId = e.nuevaId,
                canciones = e.original?.let { cancionesDe(it) } ?: e.agregar.mapNotNull { porId[it] },
                perfil = perfil,
                fijadaAntes = e.original?.id?.let { it in FijadasPl.ids } ?: false,
                onSave = { nombre, descripcion, color, portada, dentro, fijada ->
                    editor = null
                    if (fijada != (e.nuevaId in FijadasPl.ids)) FijadasPl.alternar(context, e.nuevaId)
                    val o = e.original
                    if (o == null) {
                        store.crear(Playlist(id = e.nuevaId, nombre = nombre, descripcion = descripcion, color = color, portada = portada, canciones = e.agregar, dentro = dentro))
                        aviso = if (e.agregar.isEmpty()) "Playlist creada" else "Creada con ${cuantas(e.agregar.size)}"
                        seleccion = null
                    } else {
                        store.actualizar(o.id, nombre, descripcion, color, portada, dentro)
                    }
                },
                onDismiss = { editor = null },
            )
        }
        menuPlaylist?.let { pl ->
            val canciones = cancionesDe(pl)
            PlaylistMenuSheet(
                playlist = pl,
                canciones = canciones,
                fijada = pl.id in FijadasPl.ids,
                onFijar = { menuPlaylist = null; FijadasPl.alternar(context, pl.id) },
                onPlayNext = { menuPlaylist = null; player.playNextAll(canciones); aviso = "Sonará a continuación" },
                onAddToQueue = { menuPlaylist = null; player.addAllToQueue(canciones); aviso = "Agregada a la cola" },
                onAddSongs = { menuPlaylist = null; elegirPara = pl },
                onEdit = { menuPlaylist = null; editor = EditorPlaylist(pl, pl.id, emptyList()) },
                quitadas = pl.quitadas.count { it in porId },
                onQuitadas = { menuPlaylist = null; verQuitadas = pl },
                onUnlink = if (pl.carpeta != null) {
                    {
                        menuPlaylist = null
                        store.desvincular(pl.id, canciones.map { it.id })
                        aviso = "Ya es una playlist normal"
                    }
                } else {
                    null
                },
                onDelete = { menuPlaylist = null; borrarPlaylist = pl },
                onDismiss = { menuPlaylist = null },
                esMix = pl.mixId != null,
                deGrimorio = pl.grimorio != null,
                onCompartir = if (canciones.isNotEmpty()) ({ menuPlaylist = null; compartirPlaylist = pl to canciones }) else null,
                onElegirDescargas = if (canciones.any { it.esRemota }) {
                    { menuPlaylist = null; abierta = pl.id; elegirDescargasEn = pl.id }
                } else {
                    null
                },
            )
        }
        guardarMix?.let { m ->
            // Playlist/álbum de YouTube ("ytpl:<id>") o canciones de un artista ("rec:"): también se pueden guardar.
            val idYt = m.id.removePrefix("ytpl:").takeIf { m.id.startsWith("ytpl:") }
            val esArtista = m.id.startsWith("rec:")
            GuardarMixSheet(
                nombre = m.nombre,
                deYoutube = idYt != null || esArtista,
                onCopia = {
                    guardarMix = null
                    val fecha = java.text.SimpleDateFormat("d MMM", java.util.Locale("es", "MX")).format(java.util.Date())
                    store.crear(
                        Playlist(
                            nombre = if (idYt != null || esArtista) m.nombre else "${m.nombre} · $fecha",
                            descripcion = m.descripcion,
                            canciones = m.canciones.map { it.id },
                            remotas = m.canciones.mapNotNull { Remotas.guardada(it) },
                        ),
                    )
                    aviso = "Guardada en tu biblioteca"
                },
                onSeguir = if (esArtista) null else if (idYt != null) ({
                    guardarMix = null
                    if (todasLasPlaylists.any { it.ytLista == idYt }) {
                        aviso = "Ya la tienes en tu biblioteca"
                    } else {
                        store.crear(
                            Playlist(
                                nombre = m.nombre,
                                descripcion = "De internet · se mantiene al día",
                                canciones = m.canciones.map { it.id },
                                remotas = m.canciones.mapNotNull { Remotas.guardada(it) },
                                ytLista = idYt,
                                sincronizada = System.currentTimeMillis(),
                            ),
                        )
                        aviso = "En tu biblioteca: se mantiene al día"
                    }
                }) else ({
                    guardarMix = null
                    if (todasLasPlaylists.any { it.mixId == m.id }) {
                        aviso = "Ya lo tienes en tu biblioteca"
                    } else {
                        store.crear(Playlist(nombre = m.nombre, descripcion = "Mix de Foster · se actualiza cada día", mixId = m.id))
                        aviso = "En tu biblioteca: se actualiza cada día"
                    }
                }),
                onDismiss = { guardarMix = null },
            )
        }
        borrarPlaylist?.let { pl ->
            BorrarPlaylistDialog(
                playlist = pl,
                onConfirm = {
                    borrarPlaylist = null
                    store.borrar(pl.id)
                    pl.imagenesPropias.forEach { dev.moros.onix.data.PortadasDePlaylist.borrar(context, it) }
                    aviso = "Playlist eliminada"
                },
                onDismiss = { borrarPlaylist = null },
            )
        }
        elegirPara?.let { pl ->
            // La versión más reciente (por si cambió mientras estaba abierta).
            val actual = playlists.firstOrNull { it.id == pl.id } ?: pl
            SongPickerSheet(
                playlist = actual,
                biblioteca = ordenadas.orEmpty(),
                onAdd = { ids ->
                    elegirPara = null
                    agregarA(actual, ids.mapNotNull { porId[it] })
                },
                onDismiss = { elegirPara = null },
            )
        }
        capsulaPara?.let { song ->
            CapsulaDialog(
                song = song,
                onCrear = { nota, dias ->
                    capsulaPara = null
                    capsulaStore.crear(
                        dev.moros.onix.data.Capsula(
                            cancionId = song.id,
                            titulo = song.title,
                            artista = song.artist,
                            nota = nota,
                            abre = System.currentTimeMillis() + dias * 24L * 60 * 60 * 1000,
                        ),
                    )
                    aviso = "Sellada: está en el Grimorio, en Cápsulas"
                },
                onDismiss = { capsulaPara = null },
            )
        }
        if (showDescargar) {
            DescargarSheet(
                linkInicial = linkParaDescargar,
                playlists = playlists.filterNot { it.soloLectura },
                descargas = descargas,
                onDescargar = onDescargar@{ url, pl ->
                    // Android 13+: permiso para mostrar el progreso en la notificación (si no, igual descarga).
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    conPermiso { Descargador.agregar(context, url, pl?.id, pl?.carpeta ?: Descargador.CARPETA_GENERAL) }
                },
                onDismiss = { showDescargar = false },
            )
        }
        verQuitadas?.let { pl ->
            val actual = playlists.firstOrNull { it.id == pl.id } ?: pl
            QuitadasSheet(
                playlist = actual,
                canciones = actual.quitadas.mapNotNull { porId[it] },
                onRegresar = { song -> store.regresar(actual.id, song.id); aviso = "Regresó a ${actual.nombre}" },
                onDismiss = { verQuitadas = null },
            )
        }
        if (showPerfil && bienvenidaVista == true) {
            Tapable(sobrePerfil) {
                val escuchado = rememberEnFondo("perfil-escuchado", listOf(registroApp.size), null as Long?) {
                    registroApp.sumOf { it.escuchadoMs }
                }
                PerfilPantalla(
                    perfil = perfil,
                    cuantasPlaylists = playlists.size,
                    cuantasCanciones = songs.orEmpty().count { !it.esRemota },
                    escuchadoMs = escuchado,
                    onNombre = { n -> scope.launch { perfilStore.setNombre(n) } },
                    onFoto = { f -> scope.launch { perfilStore.setFoto(f) } },
                    onDescripcion = { d -> scope.launch { perfilStore.setDescripcion(d) } },
                    onCompartir = { partes -> exportar(partes, compartir = true) },
                    onGuardar = { partes -> exportar(partes, compartir = false) },
                    onImportar = { abrirArchivo.launch(arrayOf("*/*")) },
                    onBack = { showPerfil = false },
                    onEstadisticas = { estadisticasSobrePerfil = true; showEstadisticas = true },
                    // El Grimorio se pinta debajo de Ajustes: si el Perfil se abrió desde ahí, Ajustes se cierra.
                    onGrimorio = { showPerfil = false; showAjustes = false; grimorioAbierto = true },
                    onTuAnio = anioDisponible?.let { k -> { showPerfil = false; abrirTuAnio(k) } },
                )
            }
        }
        if (showEstadisticas && estadisticasSobrePerfil && bienvenidaVista == true) {
            pantallaEstadisticas()
        }
        archivoAbierto?.let { archivo ->
            ImportarDialog(
                archivo = archivo,
                onAplicar = { conAjustes, conPlaylists, conPerfil, conFavoritas ->
                    archivoAbierto = null
                    scope.launch {
                        archivo.ajustes?.takeIf { conAjustes }?.let { Respaldo.aplicarAjustes(context, it) }
                        archivo.perfil?.takeIf { conPerfil }?.let { Respaldo.aplicarPerfil(context, it) }
                        if (conFavoritas) prefs.agregarFavoritos(Respaldo.favoritasDe(archivo, songs.orEmpty()))
                        var nuevas = 0
                        if (conPlaylists) {
                            val lista = Respaldo.playlistsDe(context, archivo, songs.orEmpty(), todasLasPlaylists, perfil.nombre)
                            store.agregarVarias(lista)
                            nuevas = lista.size
                        }
                        aviso = when {
                            conPlaylists && nuevas == 0 -> "Ya tenías esas playlists"
                            conPlaylists -> if (nuevas == 1) "1 playlist importada" else "$nuevas playlists importadas"
                            conFavoritas && !conPlaylists -> "Favoritas importadas"
                            else -> "Importado"
                        }
                    }
                },
                onDismiss = { archivoAbierto = null },
            )
        }
        if (showOrden) {
            OrdenSheet(
                actual = orden,
                onPick = { o -> showOrden = false; scope.launch { prefs.setOrden(o) } },
                onDismiss = { showOrden = false },
            )
        }
        borrar?.let { lista ->
            DeleteDialog(
                songs = lista,
                onTrash = { borrar = null; paraSiempre = false; ejecutar(FileOps.trash(context, lista), lista) },
                onDelete = { borrar = null; paraSiempre = true; ejecutar(FileOps.delete(context, lista), lista) },
                onDismiss = { borrar = null },
            )
        }
        infoSong?.let { song -> InfoDialog(song, onDismiss = { infoSong = null }) }
        if (showQueue && paginaSonando != null) {
            dev.moros.onix.grimorio.ColaGrimorio(
                state = state,
                pagina = paginaSonando,
                porId = porId,
                onCancion = { s -> player.probar(s) },
                onTogglePlay = player::togglePlay,
                onClose = { showQueue = false },
            )
        } else if (showQueue) {
            QueueSheet(
                state = state,
                onJump = { i -> player.jumpTo(i) },
                onRemove = { i -> player.removeAt(i) },
                onMove = { de, a -> player.move(de, a) },
                onReorderShuffled = { orden -> player.reorderShuffled(orden) },
                onDismiss = { showQueue = false },
                alTerminar = alTerminar,
                onAlTerminar = { m -> scope.launch { prefs.setAlTerminar(m) } },
            )
        }
        tuAnio?.let { d ->
            dev.moros.onix.aniversario.TuAnioScreen(d, onGuardarPlaylist = { guardarTuAnio(d) }, onCerrar = { cerrarTuAnio() })
        }
        // Lo que sale de adentro de una pantalla pero va encima de todas (la burbuja del Modo DJ).
        encima.value?.invoke()
        DeshacerSobreLaBarra(
            avisoDeshacer,
            onCerrar = { avisoDeshacer = null },
            conMini = state.song != null && !miniFuera,
            encoge = encoge,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        NotificacionAviso(
            avisoArriba,
            onGuia = { a -> dev.moros.onix.data.Avisos.cerrar(a); guiaAviso = a.causa to a },
            onCerrar = { a -> dev.moros.onix.data.Avisos.cerrar(a) },
            modifier = Modifier.align(Alignment.TopCenter),
        )
        CaducarAviso(avisoVisible)
        // Rolo (el DJ): con el reproductor cerrado, lo que dice sale arriba; "Pídele algo" desde cualquier carta.
        AvisoRolo(
            visible = !showPlayer && avisoArriba == null,
            onAbrir = { if (state.song != null) showPlayer = true },
            modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp),
        )
        if (dev.moros.onix.playback.Dj.pedirAbierto) PedirleARolo(onDismiss = { dev.moros.onix.playback.Dj.pedirAbierto = false })
        guiaAviso?.let { (causa, a) ->
            GuiaFallo(
                causa, a,
                onCerrar = { guiaAviso = null },
                alBuscar = { q -> guiaAviso = null; buscarEnInternet = q; showPlayer = false; irA(Pestana.EXPLORAR) },
                alReleer = { recargas++ },
                alActualizar = { revisarActualizacion++ },
            )
        }
        aviso?.let { texto ->
            LaunchedEffect(texto) {
                android.widget.Toast.makeText(context, texto, android.widget.Toast.LENGTH_SHORT).show()
                aviso = null
            }
        }

        if (showMenu) {
            MenuSheet(
                onDismiss = { showMenu = false },
                onTemporizador = { showMenu = false; showTemporizador = true },
                onVelocidad = { showMenu = false; showVelocidad = true },
                onEcualizador = { showMenu = false; showEcualizador = true },
                velocidad = player.velocidad(),
                herramientasReproductor = showPlayer && paginaSonando == null,
                sonando = state.song,
                deMas = if (!showPlayer || paginaSonando != null) emptyList() else accionesDeMas(onSalida = { showMenu = false; showSalida = true }),
                // En el Grimorio, una canción aún velada no abre su hoja (se vería el título).
                onOpcionesCancion = state.song?.takeIf { infoMiniGrimorio?.velada != true }?.let { s -> { showMenu = false; menuSong = s } },
            )
        }
    }
    }
}

/** Quitar [song] de una playlist vinculada moviendo su archivo a [destino]. */

/** Ventana de crear/editar playlist: [original] null es nueva; [agregar] son las canciones que entran al crearla. */
private data class EditorPlaylist(val original: Playlist?, val nuevaId: String, val agregar: List<Long>)


/** Lo que se abre encima (playlist, mix) entra con un desvanecido muy corto, sin deslizarse. */
@Composable
private fun AparecerSuave(clave: Any?, contenido: @Composable () -> Unit) {
    val alfa = remember(clave) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(clave) { alfa.animateTo(1f, androidx.compose.animation.core.tween(160)) }
    // El fondo va sólido desde el primer instante: solo el contenido aparece suave. Antes todo empezaba transparente y
    // se asomaba lo de abajo (Inicio) un momento, sobre todo al pasar de un artista a otro.
    Box(Modifier.fillMaxSize().background(Onix.current.palette.background)) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = alfa.value }) {
            // Cada cosa abierta empieza de cero (no se ve un instante lo del artista o la playlist anterior).
            androidx.compose.runtime.key(clave) { contenido() }
        }
    }
}

const val ATAJO_ALEATORIO = "dev.moros.onix.ALEATORIO"
const val ATAJO_FAVORITAS = "dev.moros.onix.FAVORITAS"
const val ATAJO_CONTINUAR = "dev.moros.onix.CONTINUAR"
const val ATAJO_BUSCAR = "dev.moros.onix.BUSCAR"

/** Un link para compartir que no salió: qué decir, si vale la pena reintentar y el texto sin link (null en las ocultas). */
private class FalloCompartir(
    val titulo: String,
    val porque: String,
    val reintentar: (() -> Unit)?,
    val soloNombre: String?,
    /** Título del "Compartir con…" de Android. */
    val envio: String,
)

/** Marca de [InnerTube.ArtistaYt.canal] para la página de un artista con TU música (sin internet). */
internal const val ARTISTA_LOCAL = "local:"
