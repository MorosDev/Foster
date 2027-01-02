package dev.moros.onix.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import android.os.Bundle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import dev.moros.onix.data.Radios
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.SavedQueue
import dev.moros.onix.data.Song
import dev.moros.onix.data.songUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerState(
    val song: Song? = null,
    val isPlaying: Boolean = false,
    /** La posición NO va aquí: cambia cada medio segundo y haría redibujar toda la app. Ver [OnixPlayer.posicion]. */
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val esperaRed: Boolean = false,
    val reintentoPendiente: Boolean = false,
    /** Lo que sigue, en el orden en que va a sonar (respeta el aleatorio). */
    val upNext: List<QueueEntry> = emptyList(),
    /** La que sonó antes en la cola (para deslizar la portada hacia atrás). */
    val anterior: Song? = null,
    /** El mediaId de la que suena y si el reproductor quedó con error (para los avisos de fallos). */
    val mediaId: String? = null,
    val conError: Boolean = false,
    /** Recorrido completo de la cola, incluido el historial, sin cambiar el motor. */
    val recorridoCola: List<QueueEntry> = emptyList(),
)

/** La posición de lo que suena, para las barras de progreso (la da OnixApp). Leerla solo donde se dibuja la barra. */
val LocalPosicion = androidx.compose.runtime.staticCompositionLocalOf<StateFlow<Long>> { MutableStateFlow(0L) }

/** Una canción de la cola y su lugar real dentro de ella. */
data class QueueEntry(
    val index: Int,
    val song: Song,
    /** Si la agregó "seguir con parecidas": el título de la canción de la que salió. */
    val parecidasA: String? = null,
    /** Si la puso Rolo (el DJ): el nombre de su bloque ("Fuera de tu radar"). */
    val bloque: String? = null,
)

/** Lo que la pantalla usa para controlar el servicio de reproducción. */
class OnixPlayer(private val context: Context) {

    private var controller: MediaController? = null
    private var ticker: Job? = null
    private val conocidas = mutableMapOf<String, Song>()

    /** "A continuación" solo se recalcula cuando cambia la cola, no en cada tic del reloj. */
    private var siguientesCache: List<QueueEntry> = emptyList()
    private var anteriorCache: Song? = null
    private var recorridoCache: List<QueueEntry> = emptyList()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state

    /** Posición de la canción (cada 500 ms). Solo la leen la barra del mini y la del reproductor (con [LocalPosicion]). */
    private val _posicion = MutableStateFlow(0L)
    val posicion: StateFlow<Long> = _posicion

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    fun connect(scope: CoroutineScope) {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                val c = runCatching { future.get() }.getOrNull() ?: return@addListener
                controller = c
                // El servicio gestiona los errores de reproducción y conserva la cola local.
                c.addListener(object : Player.Listener {
                    // "A continuación" solo se rehace si cambió la cola, la canción o el aleatorio (no al pausar o adelantar).
                    override fun onEvents(player: Player, events: Player.Events) = refresh(
                        cola = events.containsAny(
                            Player.EVENT_TIMELINE_CHANGED,
                            Player.EVENT_MEDIA_ITEM_TRANSITION,
                            Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                            Player.EVENT_REPEAT_MODE_CHANGED,
                            Player.EVENT_MEDIA_METADATA_CHANGED,
                        ),
                    )

                    override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                        _tamanoVideo.value = videoSize.width to videoSize.height
                    }
                })
                refresh()
                _connected.value = true
            },
            ContextCompat.getMainExecutor(context),
        )
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                if (!_state.value.isPlaying) _state.first { it.isPlaying }
                controller?.takeIf { it.isPlaying }?.let { _posicion.value = it.currentPosition.coerceAtLeast(0) }
                delay(500)
            }
        }
    }

    fun release() {
        ticker?.cancel()
        ticker = null
        controller?.release()
        controller = null
        _connected.value = false
    }

    private fun refresh(cola: Boolean = true) {
        val c = controller ?: return
        if (cola) {
            siguientesCache = siguientes(c)
            recorridoCache = recorrido(c)
            anteriorCache = c.currentTimeline.takeIf { !it.isEmpty }
                ?.getPreviousWindowIndex(c.currentMediaItemIndex, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
                ?.takeIf { it != C.INDEX_UNSET }
                ?.let { i -> c.getMediaItemAt(i).let { conocidas[it.mediaId] ?: it.toSong() } }
        }
        _posicion.value = c.currentPosition.coerceAtLeast(0)
        val item = c.currentMediaItem
        _video.value = item?.mediaMetadata?.extras?.getString(dev.moros.onix.data.Videos.EXTRA)
        val song = item?.let { conocidas[it.mediaId] ?: it.toSong() }
        val duracion = c.duration.takeIf { it > 0 } ?: song?.durationMs ?: 0L
        _state.value = PlayerState(
            song = song,
            isPlaying = c.isPlaying,
            durationMs = duracion,
            shuffle = c.shuffleModeEnabled,
            esperaRed = item != null && (item.mediaId.startsWith(Remotas.PREFIJO) || Radios.esRadio(item.mediaId)) && c.playerError != null,
            reintentoPendiente = c.playerError != null && c.playWhenReady,
            upNext = siguientesCache,
            anterior = anteriorCache,
            mediaId = item?.mediaId,
            conError = c.playerError != null,
            recorridoCola = recorridoCache,
        )
    }

    private fun recorrido(c: MediaController): List<QueueEntry> {
        val t = c.currentTimeline
        if (t.isEmpty) return emptyList()
        return buildList {
            var i = t.getFirstWindowIndex(c.shuffleModeEnabled)
            var visitados = 0
            while (i in 0 until c.mediaItemCount && visitados++ < c.mediaItemCount) {
                val item = c.getMediaItemAt(i)
                val song = conocidas[item.mediaId] ?: item.toSong()
                if (song != null) add(QueueEntry(i, song))
                i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
            }
        }
    }

    private fun siguientes(c: MediaController): List<QueueEntry> {
        val timeline = c.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val lista = mutableListOf<QueueEntry>()
        var i = c.currentMediaItemIndex
        while (lista.size < 500) {
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
            if (i == C.INDEX_UNSET) break
            val item = c.getMediaItemAt(i)
            val song = conocidas[item.mediaId] ?: item.toSong() ?: continue
            val extras = item.mediaMetadata.extras
            lista += QueueEntry(i, song, extras?.getString(Continuacion.MARCA), extras?.getString(Dj.NOMBRE_BLOQUE))
        }
        return lista
    }

    // ── Modo video ──

    private val _video = MutableStateFlow<String?>(null)
    /** El video que se está viendo en lugar de la canción actual (null = suena como canción). */
    val video: StateFlow<String?> = _video
    private val _tamanoVideo = MutableStateFlow(0 to 0)
    /** Ancho y alto del video (0 a 0 = aún no llega la imagen). */
    val tamanoVideo: StateFlow<Pair<Int, Int>> = _tamanoVideo

    /** Lo que suena, como video ([videoId]) o de vuelta como canción (null). El servicio lo cambia en el mismo punto. */
    fun ponerVideo(videoId: String?) {
        val c = controller ?: return
        if (videoId != null) {
            _tamanoVideo.value = 0 to 0
            videoVisible(true)
        }
        c.sendCustomCommand(
            SessionCommand(PlaybackService.VIDEO, Bundle.EMPTY),
            Bundle().apply { if (videoId != null) putString(PlaybackService.VIDEO_EXTRA, videoId) },
        )
    }

    /** Dónde se dibuja el video (null = ya no se ve). */
    fun superficie(vista: android.view.TextureView?, anterior: android.view.TextureView? = null) {
        val c = controller ?: return
        if (vista != null) c.setVideoTextureView(vista) else c.clearVideoTextureView(anterior)
    }

    /** Si nadie ve el video (pantalla cerrada, app en segundo plano), no se baja su imagen: solo suena. */
    fun videoVisible(visible: Boolean) {
        val c = controller ?: return
        val ahora = c.trackSelectionParameters
        if (ahora.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO) == !visible) return
        c.trackSelectionParameters = ahora.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !visible).build()
    }

    /** Salta a una canción de la cola. */
    fun jumpTo(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekToDefaultPosition(index)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    /** Quita una canción de la cola (no borra el archivo). */
    fun removeAt(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) c.removeMediaItem(index)
        refresh()
    }

    /** Mueve una canción de la cola de un lugar a otro (posiciones reales). */
    fun move(from: Int, to: Int) {
        val c = controller ?: return
        if (from !in 0 until c.mediaItemCount || to !in 0 until c.mediaItemCount || from == to) return
        c.moveMediaItem(from, to)
        refresh()
    }

    /**
     * Con aleatorio activado: fija el orden de lo que sigue. [siguientes] son posiciones reales
     * de la cola en el orden deseado. Lo ya escuchado y la actual se quedan como están.
     */
    fun reorderShuffled(siguientes: List<Int>) {
        val c = controller ?: return
        val t = c.currentTimeline
        if (t.isEmpty || !c.shuffleModeEnabled) return
        val completo = mutableListOf<Int>()
        var i = t.getFirstWindowIndex(true)
        while (i != C.INDEX_UNSET && completo.size <= c.mediaItemCount) {
            completo += i
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
        }
        val pos = completo.indexOf(c.currentMediaItemIndex)
        if (pos < 0) return
        val pedidas = siguientes.toSet()
        val orden = completo.take(pos + 1) + siguientes + completo.drop(pos + 1).filterNot { it in pedidas }
        if (orden.size != c.mediaItemCount || orden.toSet().size != orden.size) return
        c.sendCustomCommand(
            SessionCommand(PlaybackService.ORDEN_ALEATORIO, Bundle.EMPTY),
            Bundle().apply { putIntArray(PlaybackService.ORDEN_EXTRA, orden.toIntArray()) },
        )
    }

    /** Pone varias canciones justo después de la que suena, en su orden. */
    fun playNextAll(songs: List<Song>) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        if (c.mediaItemCount == 0) return playAll(songs, 0)
        songs.forEach { conocidas[Remotas.mediaIdDe(it)] = it }
        c.addMediaItems(c.currentMediaItemIndex + 1, songs.map { it.toMediaItem() })
        refresh()
    }

    /** Agrega varias canciones al final de la cola. */
    fun addAllToQueue(songs: List<Song>) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        if (c.mediaItemCount == 0) return playAll(songs, 0)
        songs.forEach { conocidas[Remotas.mediaIdDe(it)] = it }
        c.addMediaItems(songs.map { it.toMediaItem() })
        refresh()
    }

    /** La pone justo después de la que suena. */
    fun playNext(song: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playAll(listOf(song), 0)
        conocidas[Remotas.mediaIdDe(song)] = song
        c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
        refresh()
    }

    /** La agrega al final de la cola. */
    fun addToQueue(song: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playAll(listOf(song), 0)
        conocidas[Remotas.mediaIdDe(song)] = song
        c.addMediaItem(song.toMediaItem())
        refresh()
    }

    /**
     * Pone toda la lista en cola y empieza por la canción tocada.
     * [shuffle] en null respeta el aleatorio actual; true/false lo cambia.
     */
    fun playAll(songs: List<Song>, startIndex: Int, shuffle: Boolean? = null) =
        playAll(songs, startIndex, shuffle, null)

    /** [desdeMs] = en qué momento de la primera empieza. */
    fun playAll(songs: List<Song>, startIndex: Int, shuffle: Boolean?, ordenRuleta: List<Song>?, desdeMs: Long = 0L) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        songs.forEach { conocidas[Remotas.mediaIdDe(it)] = it }
        if (ordenRuleta == null && shuffle != null) c.shuffleModeEnabled = shuffle
        c.setMediaItems(songs.map { it.toMediaItem() }, startIndex, desdeMs)
        if (ordenRuleta != null) {
            enviarRuleta(c, ordenRuleta, nueva = true)
            c.shuffleModeEnabled = true // el servicio ya lo prende; así la pantalla lo ve de inmediato
        }
        c.prepare()
        c.play()
    }

    /**
     * Escucha una canción de internet sin descargarla: entra justo después de la que suena y empieza
     * ya, sin tocar el resto de tu cola. Si ya estaba en la cola, salta a ella.
     */
    fun probar(song: Song) {
        val c = controller ?: return
        val clave = Remotas.mediaIdDe(song)
        conocidas[clave] = song
        if (c.mediaItemCount == 0) return playAll(listOf(song), 0)
        val ya = (0 until c.mediaItemCount).firstOrNull { c.getMediaItemAt(it).mediaId == clave }
        if (ya != null) return jumpTo(ya)
        val i = c.currentMediaItemIndex + 1
        c.addMediaItem(i, song.toMediaItem())
        c.seekToDefaultPosition(i)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
        refresh()
    }

    fun cambiarAutomix(activo: Boolean) {
        val comando = PlaybackService.AUTOMIX
        controller?.sendCustomCommand(
            SessionCommand(comando, Bundle.EMPTY),
            Bundle().apply { putBoolean(PlaybackService.AUTOMIX_ACTIVO, activo) },
        )
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying || (c.playWhenReady && (c.playerError != null || c.playbackState == Player.STATE_BUFFERING))) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    /** "Reintentar" del aviso de fallo: vuelve a pedir el audio de la que suena (sin esperar los 30 s). */
    fun reintentar() {
        val c = controller ?: return
        c.currentMediaItem?.mediaId?.takeIf { it.startsWith(Remotas.PREFIJO) }?.let { Remotas.permitirReintento(it.removePrefix(Remotas.PREFIJO)) }
        c.prepare()
        c.play()
    }

    fun next() {
        controller?.let { c ->
            if (c.hasNextMediaItem() && EstadoAutomix.mezclaAlPasar(c.isPlaying)) {
                // Decide el servicio: pedírselo al reproductor cambiaría la canción aquí mismo, antes de que haya mezcla.
                c.sendCustomCommand(SessionCommand(PlaybackService.PASAR, Bundle.EMPTY), Bundle.EMPTY)
                return
            }
            c.seekToNext()
            if (c.playWhenReady && c.playbackState == Player.STATE_IDLE) c.prepare()
        }
    }

    fun previous() {
        controller?.let { c ->
            c.seekToPrevious()
            if (c.playWhenReady && c.playbackState == Player.STATE_IDLE) c.prepare()
        }
    }

    fun seekTo(fraction: Float) {
        val c = controller ?: return
        val d = EstadoAutomix.enLaNueva(c.currentMediaItem?.mediaId)?.second ?: c.duration
        if (d > 0) c.seekTo((d * fraction).toLong())
        refresh()
    }

    /** La que suena, desde ese momento. Si estaba en pausa, sigue. */
    fun oirDesde(ms: Long) {
        val c = controller ?: return
        c.seekTo(ms)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
        refresh()
    }

    /** Quita de la cola las canciones borradas (si alguna estaba sonando, pasa a la siguiente). */
    fun removeSongs(ids: Set<Long>) {
        val c = controller ?: return
        for (i in c.mediaItemCount - 1 downTo 0) {
            if (c.getMediaItemAt(i).mediaId.toLongOrNull() in ids) c.removeMediaItem(i)
        }
        ids.forEach { conocidas.remove(it.toString()) }
        if (c.mediaItemCount == 0) {
            c.stop()
            c.clearMediaItems()
        }
        refresh()
    }

    /**
     * Si al abrir no hay nada en cola, retoma la cola guardada: misma canción y mismo segundo,
     * en pausa. Las canciones que ya no existen se saltan.
     */
    fun restoreIfEmpty(library: List<Song>, saved: SavedQueue?) {
        val c = controller ?: return
        if (saved == null || c.mediaItemCount > 0) return
        val porId = library.associateBy { it.id }
        val indices = mutableMapOf<Int, Int>()
        val canciones = mutableListOf<Song>()
        saved.ids.forEachIndexed { original, id ->
            val song = id.toLongOrNull()?.let { porId[it] }
                ?: saved.remotas[id]?.let { Remotas.registrar(it) }
                ?: saved.radios[id]?.let { Radios.registrar(it) }
            if (song != null) {
                indices[original] = canciones.size
                canciones += song
                conocidas[id] = song
            }
        }
        if (canciones.isEmpty()) return
        val indice = indices[saved.currentIndex]
        c.setMediaItems(canciones.map { it.toMediaItem() }, indice ?: 0, if (indice != null) saved.positionMs else 0L)
        c.shuffleModeEnabled = saved.shuffle
        val orden = saved.ordenDisponible(indices)
        if (orden.isNotEmpty()) {
            c.sendCustomCommand(
                SessionCommand(PlaybackService.ORDEN_ALEATORIO, Bundle.EMPTY),
                Bundle().apply { putIntArray(PlaybackService.ORDEN_EXTRA, orden.toIntArray()) },
            )
        }
        c.prepare()
        refresh()
    }

    /** Quita de la cola todo lo que ya no existe en la biblioteca. */
    fun keepOnly(validIds: Set<Long>) {
        val c = controller ?: return
        val faltan = (0 until c.mediaItemCount)
            .mapNotNull { c.getMediaItemAt(it).mediaId.toLongOrNull() }
            .filterNot { it in validIds }
            .toSet()
        if (faltan.isNotEmpty()) removeSongs(faltan)
    }

    /** Velocidad de reproducción (0.5× a 2×), sin cambiar el tono. Elegirla quita el 2× de la portada. */
    fun setVelocidad(v: Float) {
        velocidadAntes = null
        dobleVelocidad = DOBLE_NO
        controller?.setPlaybackSpeed(v.coerceIn(0.5f, 2f))
    }

    /** El 2× de mantener presionada la portada: [DOBLE_NO], [DOBLE_MANTENIDO] o [DOBLE_FIJO] (deslizando abajo). */
    var dobleVelocidad by androidx.compose.runtime.mutableIntStateOf(DOBLE_NO)
        private set
    private var velocidadAntes: Float? = null

    fun cambiarDobleVelocidad(modo: Int) {
        val c = controller ?: return
        if (modo == DOBLE_NO) {
            velocidadAntes?.let { c.setPlaybackSpeed(it) }
            velocidadAntes = null
        } else if (velocidadAntes == null) {
            velocidadAntes = c.playbackParameters.speed
            c.setPlaybackSpeed(2f)
        }
        dobleVelocidad = modo
    }

    /** Adelanta (o atrasa, si es negativo) unos milisegundos dentro de la canción. */
    fun saltar(ms: Long) {
        val c = controller ?: return
        val nueva = EstadoAutomix.enLaNueva(c.currentMediaItem?.mediaId)
        val dur = (nueva?.second ?: c.duration).takeIf { it > 0 } ?: return
        c.seekTo(((nueva?.first ?: c.currentPosition) + ms).coerceIn(0L, dur - 500L))
        _posicion.value = c.currentPosition
    }

    /** La canción anterior (no "regresar al inicio" como el botón): para deslizar la portada. */
    fun anteriorCancion() {
        val c = controller ?: return
        if (c.hasPreviousMediaItem()) c.seekToPreviousMediaItem() else c.seekTo(0)
        if (c.playWhenReady && c.playbackState == Player.STATE_IDLE) c.prepare()
    }

    fun velocidad(): Float = controller?.playbackParameters?.speed ?: 1f

    /** Cambia la navegación de la cola activa, sin volver a cargar ni saltar la canción. */
    fun ordenarRuletaPlaylist(orden: List<Song>?) {
        val c = controller ?: return
        if (orden == null) c.shuffleModeEnabled = false else enviarRuleta(c, orden, nueva = false)
    }

    /** Toda la lista en el orden del Modo DJ a partir de la que suena, aunque ya se haya oído parte. */
    fun ordenarComoDj(orden: List<Song>) {
        enviarRuleta(controller ?: return, orden, nueva = true)
    }

    private fun enviarRuleta(c: MediaController, orden: List<Song>, nueva: Boolean) {
        c.sendCustomCommand(
            SessionCommand(PlaybackService.ORDEN_RULETA, Bundle.EMPTY),
            Bundle().apply {
                putStringArrayList(PlaybackService.ORDEN_EXTRA, ArrayList(orden.map { Remotas.mediaIdDe(it) }))
                putBoolean(PlaybackService.RULETA_NUEVA, nueva)
            },
        )
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }
}

fun Song.toMediaItem(): MediaItem {
    val remota = Remotas.recomendacion(this)
    val radio = Radios.esRadio(this)
    return MediaItem.Builder()
        .setMediaId(Remotas.mediaIdDe(this))
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .apply { (remota?.portada ?: if (radio) Radios.logoDe(this@toMediaItem) else null)?.let { setArtworkUri(android.net.Uri.parse(it)) } }
                .build(),
        )
        // El uri no viaja de la pantalla al servicio; para las de internet va también aquí.
        .apply { if (remota != null || radio) setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build()) }
        .build()
}

/** Si la app se abre con música ya sonando, reconstruye la canción desde la cola. */
internal fun MediaItem.toSong(): Song? {
    Remotas.cancion(mediaId)?.let { return it }
    if (Radios.esRadio(mediaId)) return Radios.cancion(mediaId)
    val id = mediaId.toLongOrNull() ?: return null
    return Song(
        id = id,
        uri = songUri(id),
        title = mediaMetadata.title?.toString() ?: "Sin título",
        artist = mediaMetadata.artist?.toString() ?: "",
        album = mediaMetadata.albumTitle?.toString() ?: "",
        durationMs = 0,
    )
}

const val DOBLE_NO = 0
const val DOBLE_MANTENIDO = 1
const val DOBLE_FIJO = 2
