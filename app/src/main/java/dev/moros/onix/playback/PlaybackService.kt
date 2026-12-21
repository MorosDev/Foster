package dev.moros.onix.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import android.os.Bundle
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.moros.onix.MainActivity
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.LibraryPrefs
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Radios
import dev.moros.onix.data.CancionGuardada
import dev.moros.onix.data.QueueStore
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Avisos
import dev.moros.onix.data.CausaFallo
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.moros.onix.data.SavedQueue
import dev.moros.onix.data.songUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/**
 * Servicio que reproduce la música. Vive aparte de la pantalla, así que la música
 * sigue con la app cerrada, y da los controles de la notificación y la pantalla de bloqueo.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaSessionService() {

    companion object {
        /** Comando propio: fijar el orden del aleatorio (para reordenar la cola en aleatorio). */
        const val ORDEN_ALEATORIO = "dev.moros.onix.ORDEN_ALEATORIO"
        const val ORDEN_EXTRA = "orden"
        const val ORDEN_RULETA = "dev.moros.onix.ORDEN_RULETA"
        const val RULETA_NUEVA = "nueva"
        /** Comando propio: la canción que suena como video (con el id en [VIDEO_EXTRA]) o de vuelta como canción (sin él). */
        const val VIDEO = "dev.moros.onix.VIDEO"
        const val VIDEO_EXTRA = "video"
        const val AUTOMIX = "dev.moros.onix.AUTOMIX"
        const val AUTOMIX_ACTIVO = "automix_activo"
        /** Cuánto se queda la notificación (y Foster viva) después de pausar. */
        const val MANTENER_PAUSADA_MS = 30L * 60 * 1000
    }

    private var session: MediaSession? = null
    private var botones: BotonesNotificacion? = null
    private lateinit var player: ExoPlayer
    private var reserva: ExoPlayer? = null
    private val observadores = mutableListOf<Player.Listener>()
    private val motorPrincipal = mutableMapOf<ExoPlayer, java.util.concurrent.atomic.AtomicBoolean>()
    private val efectos = mutableMapOf<ExoPlayer, Efectos>()
    private val salidas = mutableMapOf<ExoPlayer, SalidaDeMotor>()
    private val balances = mutableMapOf<ExoPlayer, Balance>()
    /** La canción cuyo volumen se está midiendo mientras suena, y en qué motor. */
    private var medida: Pair<String, Balance>? = null
    private var duracionMedidaMs = 0L
    private var suavizado: kotlinx.coroutines.Job? = null
    private lateinit var automix: Automix
    private var escuchadoDuranteCruceMs: Long? = null
    /** Desde cuándo está en pausa (0 = sonando) y el aviso que suelta la notificación pasado el rato. */
    private var pausadaDesde = 0L
    private var soltarNotificacion: kotlinx.coroutines.Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var cola: QueueStore
    private var recuperar: kotlinx.coroutines.Job? = null
    private var continuacion: Continuacion? = null
    private var cabinaDj: CabinaDj? = null
    private var colchon: Colchon? = null
    private var vigiaRed: android.net.ConnectivityManager.NetworkCallback? = null
    private val reintentos = ReintentosRed()
    private lateinit var registro: PlayLog

    /** Ajuste "al quitar Foster de recientes": detener la música. */
    @Volatile
    private var detenerAlCerrar = false

    // Escucha en curso (para el registro)
    private var escuchaItem: MediaItem? = null
    private var escuchaInicio = 0L
    private var sonandoDesde: Long? = null
    private var acumuladoMs = 0L
    private var duracionMs = 0L

    /** Sube el volumen de las canciones con ganancia positiva (el volumen normal no pasa de 1). */
    private var realce: android.media.audiofx.LoudnessEnhancer? = null
    /** Volumen de la canción actual (por su ganancia negativa); el temporizador lo baja encima de esto. */
    private var volumenCancion = 1f
    private var bajandoVolumen = false
    /** Fundido entre canciones: cuánto (ms) y en qué punto va (0 = callada, 1 = normal). */
    private var fundidoMs = 0L
    /** Ajustes → Entre canciones = Automix. */
    private var automixPorDefecto = false
    private var factorFundido = 1f
    /** ¿La canción actual empezó sola (al terminar la anterior)? Solo entonces sube con fundido. */
    private var entroSola = false

    private fun gananciaDe(motor: ExoPlayer): Float =
        motor.currentMediaItem?.let { gananciaPista(it.mediaId, it) } ?: 0f

    /** El volumen que le pusiste a mano más el del volumen parejo. */
    private fun gananciaPista(id: String, item: MediaItem? = null): Float {
        item?.let { VolumenParejo.recordar(id, VolumenParejo.clave(it.mediaMetadata.title?.toString(), it.mediaMetadata.artist?.toString())) }
        val parejo = if (Radios.esRadio(id)) 0f else VolumenParejo.gananciaDb(id)
        return dev.moros.onix.data.Metadatos.gananciaDe(applicationContext, id) + parejo
    }

    /**
     * La medida de una canción puede llegar cuando ya empezó (la de YouTube llega con el link). Al principio se
     * acomoda en medio segundo; ya avanzada se deja igual hasta la próxima vez, para que no cambie a media canción.
     */
    private fun ajustarGananciaSuave() {
        val antes = volumenCancion
        val db = gananciaDe(player)
        val despues = atenuacion(db)
        suavizado?.cancel()
        if (player.currentPosition > 8_000 || kotlin.math.abs(antes - despues) < 0.01f) {
            if (player.currentPosition <= 8_000) aplicarGanancia(player)
            return
        }
        suavizado = scope.launch {
            for (n in 1..12) {
                volumenCancion = antes + (despues - antes) * n / 12f
                if (!bajandoVolumen && !automix.mezclando) player.volume = volumenCancion * factorFundido * VozRolo.agache
                delay(40)
            }
            aplicarGanancia(player)
        }
    }

    /** Guarda lo medido de la canción que terminó y empieza a medir la nueva si aún no se conoce. */
    private fun cambiarMedida() {
        medida?.let { (id, balance) ->
            val m = balance.tomarMedida(false)
            val minimo = maxOf(40.0, duracionMedidaMs * 0.0006)
            // Si mientras sonaba ya se midió el archivo completo (o llegó la de YouTube), esa se queda.
            if (m != null && m.segundos >= minimo && !VolumenParejo.conocida(id)) m.lufs()?.let { VolumenParejo.anotar(id, it) }
        }
        medida = null
        duracionMedidaMs = 0L
        val item = player.currentMediaItem
        val id = item?.mediaId
        val balance = balances[player] ?: return
        gananciaPista(id ?: return, item)
        val medir = VolumenParejo.activo && !Radios.esRadio(id) && !VolumenParejo.conocida(id)
        balance.tomarMedida(medir)
        if (medir) medida = id to balance
    }

    /** Tus archivos que van a sonar (la actual y las 2 siguientes) se miden antes de que lleguen. */
    private fun medirSiguientes() {
        if (!VolumenParejo.activo) return
        val linea = player.currentTimeline
        if (linea.isEmpty) return
        var i = player.currentMediaItemIndex
        val lista = mutableListOf<Pair<String, android.net.Uri>>()
        repeat(3) {
            if (i == C.INDEX_UNSET || i >= player.mediaItemCount) return@repeat
            val item = player.getMediaItemAt(i)
            item.mediaId.toLongOrNull()?.takeIf { it > 0 }?.let {
                gananciaPista(item.mediaId, item)
                lista += item.mediaId to songUri(it)
            }
            i = linea.getNextWindowIndex(i, Player.REPEAT_MODE_ALL, player.shuffleModeEnabled)
        }
        VolumenParejo.medirArchivos(applicationContext, lista)
    }

    private fun atenuacion(db: Float) = if (db < 0) Math.pow(10.0, db / 20.0).toFloat() else 1f

    private fun volumenBaseAutomix(motor: ExoPlayer) =
        if (motor === player) volumenCancion else atenuacion(gananciaDe(motor))

    /** Aplica el volumen propio (dB) de la canción que suena. */
    private fun aplicarGanancia(player: ExoPlayer) {
        val db = gananciaDe(player)
        volumenCancion = atenuacion(db)
        if (!bajandoVolumen && !automix.mezclando) player.volume = volumenCancion * factorFundido * VozRolo.agache
        runCatching {
            if (realce == null && player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                realce = android.media.audiofx.LoudnessEnhancer(player.audioSessionId)
            }
            realce?.setTargetGain(if (db > 0) (db * 100).toInt() else 0)
            realce?.enabled = db > 0
        }
    }

    private val atributosAudio = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private fun crearMotor(principal: Boolean): ExoPlayer {
        // Tus archivos directo; las de internet ("onixyt://<id>") por la caché y con el link que saca yt-dlp justo
        // antes de sonar (ver Fuentes). Si se corta la red, se conserva la pista.
        val enPrimerPlano = java.util.concurrent.atomic.AtomicBoolean(principal)
        val fuentes = Fuentes.fabrica(this) { enPrimerPlano.get() }
        // El balance izquierda/derecha va dentro de ExoPlayer (ver Efectos.kt).
        val salida = SalidaDeMotor()
        val balance = Balance(if (principal) 0 else 1, salida)
        val renderers = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink =
                androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setAudioTrackProvider(salida)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(balance))
                    .build()
        }
        return ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(ConVideo(DefaultMediaSourceFactory(fuentes), fuentes))
            .setAudioAttributes(
                atributosAudio,
                /* handleAudioFocus = */ principal,
            )
            // Pausa sola si se desconectan los audífonos.
            .setHandleAudioBecomingNoisy(principal)
            .build()
            .also { motor ->
                val efecto = Efectos(this, motor, balance, scope)
                motorPrincipal[motor] = enPrimerPlano
                efectos[motor] = efecto
                salidas[motor] = salida
                balances[motor] = balance
                motor.addListener(object : Player.Listener {
                    override fun onVolumeChanged(volume: Float) { salida.volumen = volume }
                    override fun onAudioSessionIdChanged(audioSessionId: Int) = efecto.nuevaSesion()
                })
            }
    }

    private fun observar(listener: Player.Listener) {
        observadores += listener
        player.addListener(listener)
    }

    private fun entregarAutomix(saliente: ExoPlayer, entrante: ExoPlayer, escuchadoMs: Long) {
        observadores.forEach { saliente.removeListener(it) }
        saliente.volume = 0f
        motorPrincipal[saliente]?.set(false)
        motorPrincipal[entrante]?.set(true)
        player = entrante
        reserva = saliente
        runCatching { realce?.release() }
        realce = null

        escuchadoDuranteCruceMs = escuchadoMs
        try {
            observadores.forEach { entrante.addListener(it) }
            session?.setPlayer(entrante)
            // La sesión ya muestra la entrante cuando se detiene la anterior.
            saliente.pause()
            saliente.setHandleAudioBecomingNoisy(false)
            saliente.setAudioAttributes(atributosAudio, false)
            entrante.setHandleAudioBecomingNoisy(true)
            entrante.setAudioAttributes(atributosAudio, true)
            observadores.forEach { it.onMediaItemTransition(entrante.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) }
        } finally {
            escuchadoDuranteCruceMs = null
        }

        saliente.stop()
        saliente.clearMediaItems()
        botones?.actualizar()
        actualizarSiguientes(entrante)
        guardar()
    }

    override fun onCreate() {
        super.onCreate()
        dev.moros.onix.data.EstadoFuentes.iniciar(applicationContext)
        dev.moros.onix.data.Rendimiento.iniciar(applicationContext)
        dev.moros.onix.data.Fallos.instalar(applicationContext, dev.moros.onix.ui.VERSION_ONIX)
        dev.moros.onix.data.Avisos.iniciar(applicationContext)
        ModoGrimorio.iniciar(applicationContext)
        // El Grimorio cuenta aquí (no en la pantalla): cada canción de la página que lleve 30 s sonados.
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(2_000)
                revisarGrimorio(llegoAlFinal = false)
            }
        }
        VolumenParejo.iniciar(applicationContext)
        player = crearMotor(principal = true)
        automix = Automix(
            scope = scope,
            medirFinal = { uri, duracion, ampliar, armonia ->
                AnalisisColaAutomix.medirFinal(applicationContext, uri, duracion, ampliar, armonia)
            },
            acentosPrevios = { uri, duracion, desde ->
                AnalisisColaAutomix.acentosPrevios(applicationContext, uri, duracion, desde)
            },
            medirInicio = { uri, ampliar, armonia -> AnalisisColaAutomix.medirInicio(applicationContext, uri, ampliar, armonia) },
            auxiliar = { reserva ?: crearMotor(principal = false).also { reserva = it } },
            etiquetas = { artista -> dev.moros.onix.data.EtiquetasMb.de(artista) },
            recortarGraves = { motor, cantidad -> efectos[motor]?.recortarGraves(cantidad) },
            volumenBase = ::volumenBaseAutomix,
            atenuacionPista = { id -> atenuacion(gananciaPista(id)) },
            aplicarVolumen = { motor, factor ->
                motor.volume = volumenBaseAutomix(motor) * factor * VozRolo.agache
            },
            entregar = ::entregarAutomix,
            salidaActual = { salidas[it]?.actual() },
            diagnosticoLab = packageName.endsWith(".lab"),
        )

        val abrirApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(abrirApp)
            .setCallback(Callback({ player }, ::cambiarAutomix) { accion -> botones?.atender(accion) == true })
            // Portadas de internet en grande y cuadradas para la notificación y la pantalla de bloqueo.
            .setBitmapLoader(androidx.media3.session.CacheBitmapLoader(CargadorPortadas(this, scope)))
            .build()
        // Corazón / ⬇ y aleatorio en la notificación y la pantalla de bloqueo.
        botones = session?.let { BotonesNotificacion(this, it, { player }, scope) }
        observar(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = automix.sincronizarPausa()

            override fun onPositionDiscontinuity(anterior: Player.PositionInfo, nueva: Player.PositionInfo, reason: Int) {
                automix.reiniciar()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) cambiarAutomix(automixPorDefecto)
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)) {
                    automix.reiniciar()
                }
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) botones?.actualizar()
            }

            override fun onPlayerError(error: PlaybackException) = automix.cancelar()
        })

        observar(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val item = player.currentMediaItem ?: return
                // El video no cargó: vuelve a sonar la canción (en el mismo punto) en vez de reintentar o quitarla.
                if (item.mediaMetadata.extras?.getString(dev.moros.onix.data.Videos.EXTRA) != null) {
                    cambiarVideo(player, null)
                    return
                }
                val id = item.mediaId
                val esRadio = Radios.esRadio(id)
                if (id.startsWith(Remotas.PREFIJO) && Remotas.esSoundCloud(id.removePrefix(Remotas.PREFIJO))) {
                    recuperar?.cancel()
                    reintentos.reiniciar()
                    avisarFallo(item, CausaFallo.FUENTE_RETIRADA, error)
                    if (player.hasNextMediaItem() && player.nextMediaItemIndex > player.currentMediaItemIndex) {
                        player.seekToNextMediaItem()
                        player.prepare()
                    } else player.pause()
                    return
                }
                // YouTube apagado en Ajustes: se pausa y se avisa (sin brincar en cadena por toda la cola).
                if (id.startsWith(Remotas.PREFIJO) && !dev.moros.onix.data.Servicio.YOUTUBE.activo) {
                    recuperar?.cancel()
                    reintentos.reiniciar()
                    avisarFallo(item, CausaFallo.SERVICIO_APAGADO, error)
                    player.pause()
                    return
                }
                val accion = accionTrasError(esRadio || id.startsWith(Remotas.PREFIJO), error.errorCode)
                if (accion != AccionTrasError.RECUPERAR_RED) {
                    recuperar?.cancel()
                    reintentos.reiniciar()
                    val sonaba = player.playWhenReady
                    player.pause()
                    if (sonaba) {
                        val causa = if (accion == AccionTrasError.ARCHIVO_AUSENTE) CausaFallo.ARCHIVO
                            else CausaFallo.REPRODUCCION
                        avisarFallo(item, causa, error)
                    }
                    return
                }
                val ytId = id.removePrefix(Remotas.PREFIJO)
                // El link llegó pero YouTube lo rechazó al bajarlo (403…): la próxima vez, otra fuente.
                if (!esRadio && error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) Remotas.rechazadoAlSonar(this@PlaybackService, ytId)
                recuperar?.cancel()
                recuperar = scope.launch {
                    // ExoPlayer conserva la posición al volver a preparar la misma pista.
                    // No se llama a play(): la intención del usuario sigue siendo la del reproductor.
                    var yaBusco = false
                    var avisado = false
                    while (isActive) {
                        delay(1_000)
                        if (player.currentMediaItem != item) return@launch
                        if (player.playerError == null || !player.playWhenReady) return@launch
                        val enLinea = redValidada(this@PlaybackService)
                        val ahora = android.os.SystemClock.elapsedRealtime()
                        if (!enLinea) {
                            reintentos.toca(false, ahora)
                            // Sin internet: a la siguiente que sí suene (tuya o del colchón) o, si no hay, de tu
                            // música. Si nada de eso se puede, se espera a que vuelva la red.
                            if (!yaBusco) {
                                yaBusco = true
                                if (!esRadio) avisarFallo(item, CausaFallo.SIN_RED, error)
                                if (brincarSinRed(player)) return@launch
                            }
                        } else if (!esRadio && !avisado && Remotas.causa(ytId).let {
                                it == CausaFallo.BLOQUEO || it == CausaFallo.NO_DISPONIBLE
                            }
                        ) {
                            // Lo que reintentar no arregla (bloqueo, quitada): se avisa ya; los
                            // reintentos siguen su curso en la siguiente vuelta.
                            avisado = true
                            avisarFallo(item, Remotas.causa(ytId) ?: CausaFallo.SIN_FUENTE, error)
                        } else if (reintentos.agotados(true, ahora)) {
                            // Con internet y tres intentos fallidos: esa canción no sirve (borrada, bloqueada,
                            // estación caída). Se quita y sigue la siguiente, como antes.
                            if (!esRadio) avisarFallo(item, Remotas.causa(ytId) ?: CausaFallo.SIN_FUENTE, error)
                            val i = player.currentMediaItemIndex
                            if (i in 0 until player.mediaItemCount) player.removeMediaItem(i)
                            if (player.mediaItemCount > 0) player.prepare()
                            return@launch
                        } else if (reintentos.toca(true, ahora)) {
                            if (id.startsWith(Remotas.PREFIJO)) Remotas.permitirReintento(id.removePrefix(Remotas.PREFIJO))
                            player.prepare()
                            return@launch
                        }
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val estabaEsperando = recuperar?.isActive == true
                recuperar?.cancel()
                reintentos.reiniciar()
                if (estabaEsperando && mediaItem != null && player.playWhenReady && player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) {
                    recuperar?.cancel()
                    reintentos.reiniciar()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) reintentos.reiniciar()
            }
        })

        // Volumen propio por canción: al cambiar de canción y al editarlo.
        observar(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Si la anterior terminó sola, la nueva empieza callada y sube (fundido); si la elegiste tú, suena ya.
                entroSola = escuchadoDuranteCruceMs == null &&
                    (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
                factorFundido = if (entroSola && fundidoMs > 0) 0f else 1f
                aplicarGanancia(player)
                // Temporizador "al terminar esta canción": la siguiente ya no suena.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && Temporizador.alTerminarCancion.value) {
                    Pausas.siguiente = "Temporizador (al terminar la canción)"
                    player.pause()
                    Temporizador.quitar()
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                runCatching { realce?.release() }
                realce = null
                aplicarGanancia(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && Temporizador.alTerminarCancion.value) Temporizador.quitar()
                // Se acabó la página del Grimorio: todo vuelve a lo normal.
                // (Antes se cuenta la última canción: si no, se apagaba el modo y no contaba.)
                if (playbackState == Player.STATE_ENDED) { revisarGrimorio(llegoAlFinal = true); ModoGrimorio.terminar() }
            }
        })
        scope.launch { dev.moros.onix.data.Metadatos.version.collect { aplicarGanancia(player) } }

        // Volumen parejo: medir lo que suena y lo que viene; aplicar las medidas que van llegando.
        observar(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                cambiarMedida()
                medirSiguientes()
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = medirSiguientes()
        })
        scope.launch { VolumenParejo.version.collect { ajustarGananciaSuave() } }
        scope.launch {
            dev.moros.onix.data.Ecualizador.ajustes.map { it.volumenParejo }.distinctUntilChanged().collect {
                ajustarGananciaSuave()
                cambiarMedida()
                medirSiguientes()
            }
        }
        // Por dónde suena y a qué volumen: cada salida puede tener su perfil y el volumen bajo realza graves.
        scope.launch {
            val audio = getSystemService(android.media.AudioManager::class.java)
            while (isActive) {
                salidas[player]?.salida()?.let { EstadoSalida.publicarSalida(applicationContext, it) }
                runCatching {
                    val maximo = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                    if (maximo > 0) EstadoSalida.publicarVolumen(
                        audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() / maximo)
                }
                if (medida?.first == player.currentMediaItem?.mediaId && player.duration > 0) duracionMedidaMs = player.duration
                delay(if (player.isPlaying) 1_000 else 4_000)
            }
        }

        // Por qué se pausó (Ajustes avanzados → ÚLTIMAS PAUSAS) y la notificación que se queda un rato al pausar.
        if (Pausas.estabaSonando(this)) Pausas.anotar(this, "Android cerró Foster mientras sonaba (poca memoria o ahorro de batería)")
        Pausas.sonando(this, false)
        observar(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                Pausas.sonando(this@PlaybackService, playWhenReady)
                if (playWhenReady) {
                    pausadaDesde = 0L
                    soltarNotificacion?.cancel()
                    return
                }
                Pausas.anotar(this@PlaybackService, Pausas.siguiente ?: Pausas.motivo(reason))
                Pausas.siguiente = null
                pausadaDesde = System.currentTimeMillis()
                // Pasado el rato, la notificación ya puede quitarse (y Android puede cerrar Foster si quiere).
                soltarNotificacion?.cancel()
                soltarNotificacion = scope.launch {
                    delay(MANTENER_PAUSADA_MS + 1_000)
                    session?.let { onUpdateNotification(it, false) }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                escuchaConError = true
                // Con el motivo de verdad (el primero que traiga texto), no solo el código.
                val motivo = generateSequence<Throwable>(error.cause) { it.cause }.mapNotNull { it.message?.takeIf { m -> m.isNotBlank() } }
                    .firstOrNull()?.take(140)
                // Con la canción: sin ella no se sabe cuál falló.
                val cual = player.currentMediaItem?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() }
                Pausas.anotar(
                    this@PlaybackService,
                    "Falló al reproducir" + (cual?.let { " «$it»" } ?: "") + ": ${error.errorCodeName}" + (motivo?.let { " · $it" } ?: ""),
                )
            }
        })
        // Temporizador por minutos: al llegar la hora baja el volumen 8 s y pausa.
        scope.launch {
            while (isActive) {
                delay(1_000)
                val fin = Temporizador.fin.value ?: continue
                if (System.currentTimeMillis() < fin) continue
                automix.cancelar()
                bajandoVolumen = true
                val desde = player.volume
                for (i in 1..16) {
                    player.volume = desde * (1f - i / 16f)
                    delay(500)
                }
                Pausas.siguiente = "Temporizador"
                player.pause()
                player.volume = volumenCancion * VozRolo.agache
                bajandoVolumen = false
                Temporizador.quitar()
            }
        }

        // Fundido entre canciones (ajuste): los últimos segundos bajan y los primeros de la siguiente suben.
        // El fundido de Ajustes se usa cuando Automix no está cruzando dos canciones.
        scope.launch { dev.moros.onix.data.LibraryPrefs(applicationContext).fundidoEfectivo.collect { fundidoMs = it * 1000L } }
        // Automix como predeterminado (Ajustes): prende con cada cola nueva; en la cola se apaga o prende al momento.
        scope.launch {
            dev.moros.onix.data.LibraryPrefs(applicationContext).entreCanciones.collect { modo ->
                val antes = automixPorDefecto
                automixPorDefecto = modo == dev.moros.onix.data.EntreCanciones.AUTOMIX
                if (antes != automixPorDefecto) cambiarAutomix(automixPorDefecto)
            }
        }
        scope.launch {
            while (isActive) {
                val activo = EstadoAutomix.activo.value
                delay(if (activo && player.isPlaying && !bajandoVolumen) automix.esperaHastaRevision(player) else 80L)
                if (bajandoVolumen) continue
                val disponible = EstadoAutomix.activo.value && !Dj.activo && ModoGrimorio.fecha.value == null &&
                    !Temporizador.alTerminarCancion.value
                if (automix.avanzar(player, disponible)) continue
                val nuevo = if (fundidoMs <= 0) 1f else {
                    if (!player.isPlaying) continue
                    val pos = player.currentPosition
                    val dur = player.duration
                    var x = 1f
                    if (entroSola && pos < fundidoMs) x = pos.toFloat() / fundidoMs
                    val sigue = player.hasNextMediaItem() || player.repeatMode != Player.REPEAT_MODE_OFF
                    if (sigue && !automix.siguienteLista && dur != C.TIME_UNSET && dur > fundidoMs * 2 && dur - pos < fundidoMs) {
                        x = minOf(x, (dur - pos).toFloat() / fundidoMs)
                    }
                    // Curva suave (no lineal): el cambio no se nota como "escalón".
                    x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
                }
                if (nuevo != factorFundido) {
                    factorFundido = nuevo
                    player.volume = volumenCancion * factorFundido * VozRolo.agache
                }
            }
        }

        // Al acabarse la cola: seguir con parecidas, repetir o detener (ajuste "al terminar").
        val continuacion = Continuacion(applicationContext, { player }, scope).also { this.continuacion = it }
        // Rolo, el DJ (beta): cuando está prendido arma la cola por bloques (y Continuacion se hace a un lado).
        cabinaDj = CabinaDj(applicationContext, { player }, scope)
        // Mientras Rolo habla con voz, la música se agacha (VozRolo.agache) y vuelve a subir.
        VozRolo.alCambiar = {
            if (!bajandoVolumen && !automix.mezclando) player.volume = volumenCancion * factorFundido * VozRolo.agache
        }
        // Las siguientes de internet, bajadas de reserva por si se va la señal (ver Colchon).
        val colchon = Colchon(applicationContext, { player }, scope).also { this.colchon = it }
        vigilarRed(colchon)
        observar(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_TIMELINE_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    )
                ) {
                    actualizarSiguientes(player)
                }
            }
        })
        scope.launch {
            // Mientras suena una página del Grimorio: solo esa página (sin parecidas ni repetir).
            kotlinx.coroutines.flow.combine(LibraryPrefs(applicationContext).alTerminar, ModoGrimorio.fecha) { modo, grimorio ->
                if (grimorio != null) dev.moros.onix.data.AlTerminar.DETENER else modo
            }.collect { continuacion.modo = it }
        }

        // Guarda la cola y la posición en cada cambio importante, y cada 10 s mientras suena.
        cola = QueueStore(applicationContext)
        registro = PlayLog(applicationContext)
        observar(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val ahora = System.currentTimeMillis()
                if (isPlaying) {
                    if (escuchaItem == null) empezarEscucha(player.currentMediaItem)
                    sonandoDesde = ahora
                } else {
                    sonandoDesde?.let { acumuladoMs += ahora - it }
                    sonandoDesde = null
                }
                player.duration.takeIf { it > 0 }?.let { duracionMs = it }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // La misma canción cambiada a video (o de vuelta): sigue siendo la misma escucha.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem != null && mediaItem.mediaId == escuchaItem?.mediaId) {
                    escuchaItem = mediaItem
                    return
                }
                // Un video que quedó atrás vuelve a ser canción: si regresas a ella suena el audio (no gasta datos).
                for (j in 0 until player.mediaItemCount) {
                    if (j == player.currentMediaItemIndex) continue
                    val otro = player.getMediaItemAt(j)
                    if (otro.mediaMetadata.extras?.getString(dev.moros.onix.data.Videos.EXTRA) != null) player.replaceMediaItem(j, comoVideo(otro, null))
                }
                cerrarEscucha(llegoAlFinal = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
                empezarEscucha(mediaItem)
                escuchadoDuranteCruceMs?.let { escuchadoMs ->
                    acumuladoMs = escuchadoMs
                    escuchaInicio -= acumuladoMs
                    duracionMs = player.duration.coerceAtLeast(0L)
                }
                cabinaDj?.alCambiar(mediaItem)
                if (player.isPlaying) sonandoDesde = System.currentTimeMillis()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                player.duration.takeIf { it > 0 }?.let { duracionMs = it }
                if (playbackState == Player.STATE_ENDED) cerrarEscucha(llegoAlFinal = true)
            }
        })
        observar(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_TIMELINE_CHANGED,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        Player.EVENT_POSITION_DISCONTINUITY,
                    )
                ) {
                    guardar()
                }
            }
        })
        scope.launch {
            LibraryPrefs(applicationContext).detenerAlCerrar.collect { detenerAlCerrar = it }
        }
        scope.launch {
            while (isActive) {
                delay(10_000)
                if (session?.player?.isPlaying == true) guardar()
            }
        }
    }

    private fun actualizarSiguientes(player: Player) {
        cabinaDj?.revisar()
        continuacion?.revisar()
        adelantarLinks(player)
        colchon?.revisar()
    }

    private fun cambiarAutomix(activo: Boolean) {
        EstadoAutomix.cambiar(activo && !Dj.activo && player.mediaItemCount > 0)
        automix.reiniciar()
    }

    /** Aviso de fallo de la canción que no sonó, con lo técnico para "Detalles técnicos". */
    private fun avisarFallo(item: MediaItem, causa: CausaFallo, error: PlaybackException) {
        val ytId = item.mediaId.takeIf { it.startsWith(Remotas.PREFIJO) }?.removePrefix(Remotas.PREFIJO)
        val motivo = generateSequence<Throwable>(error.cause) { it.cause }
            .mapNotNull { it.message?.takeIf { m -> m.isNotBlank() } }.firstOrNull()?.take(160)
        val tecnico = listOfNotNull(
            error.errorCodeName + (motivo?.let { " · $it" } ?: ""),
            ytId?.let { Remotas.detalle(it) },
            ytId?.let { "ID: $it" },
            java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale("es", "MX")).format(java.util.Date()),
        ).joinToString("\n")
        Avisos.avisar(
            Avisos.deCancion(
                causa,
                item.mediaMetadata.title?.toString().orEmpty(),
                item.mediaMetadata.artist?.toString().orEmpty(),
                item.mediaId,
                tecnico,
                noEsta = error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            ),
        )
    }

    /**
     * Sin internet: brinca a la siguiente de la cola que sí puede sonar (tuya, o de internet ya completa en la caché).
     * Si no queda ninguna y "al terminar" es seguir, agrega de tu música. false = no hubo a dónde ir.
     */
    private fun brincarSinRed(player: Player): Boolean {
        val t = player.currentTimeline
        if (t.isEmpty) return false
        // La que suena ya está completa en la caché (la bajó la reserva mientras sonaba desde internet):
        // se vuelve a preparar y sigue desde donde iba, ahora leyendo de la caché.
        player.currentMediaItem?.mediaId?.takeIf { it.startsWith(Remotas.PREFIJO) }?.let { id ->
            if (Fuentes.completa(this, id.removePrefix(Remotas.PREFIJO))) {
                player.prepare()
                return true
            }
        }
        var i = player.currentMediaItemIndex
        var vistas = 0
        while (vistas < player.mediaItemCount) {
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET) break
            vistas++
            val id = player.getMediaItemAt(i).mediaId
            val suena = id.toLongOrNull() != null ||
                (id.startsWith(Remotas.PREFIJO) && Fuentes.completa(this, id.removePrefix(Remotas.PREFIJO)))
            if (suena) {
                player.seekToDefaultPosition(i)
                player.prepare()
                return true
            }
        }
        return continuacion?.rescatarSinRed() == true
    }

    /** Avisa al colchón cuando entra o se va el internet (y al arrancar, por si se cerró la app sin red). */
    private fun vigilarRed(colchon: Colchon) {
        dev.moros.onix.data.EstadoRed.iniciar(this)
        scope.launch {
            // Al arrancar también avisa (por si se cerró la app sin red); luego solo cuando cambia.
            dev.moros.onix.data.EstadoRed.hay.collect { hay -> if (hay) colchon.conRed() else colchon.sinRed() }
        }
    }

    /** Canciones de internet a las que ya se les está sacando el link. */
    private val adelantando = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * Saca por adelantado (en segundo plano) los links de las siguientes 3 canciones de internet de la cola,
     * para que al darle "siguiente" suenen casi al instante. Solo pide el link, no baja el audio.
     */
    private fun adelantarLinks(player: Player) {
        val t = player.currentTimeline
        if (t.isEmpty) return
        val repetir = if (player.repeatMode == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        var i = player.currentMediaItemIndex
        // Solo la siguiente: cada una es una petición a YouTube y si la brincas fue de más.
        repeat(1) {
            i = t.getNextWindowIndex(i, repetir, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET) return
            val id = player.getMediaItemAt(i).mediaId
            if (!id.startsWith(Remotas.PREFIJO)) return@repeat
            val ytId = id.removePrefix(Remotas.PREFIJO)
            if (!adelantando.add(ytId)) return@repeat
            scope.launch(Dispatchers.IO) {
                // Si falla aquí no se marca: cuando le toque, el reproductor lo vuelve a intentar.
                runCatching { Remotas.enlace(applicationContext, ytId, anotarFallo = false) }
                adelantando.remove(ytId)
            }
        }
    }

    /** La canción que ya se contó en la página del Grimorio (para no contarla dos veces en la misma escucha). */
    private var grimorioContado: String? = null

    /** Si suena una página del Grimorio y esta canción ya lleva 30 s sonados en total (aunque la pausaras), cuenta. */
    private fun revisarGrimorio(llegoAlFinal: Boolean) {
        val fecha = ModoGrimorio.fecha.value ?: return
        val item = escuchaItem ?: return
        if (grimorioContado == item.mediaId) return
        val total = acumuladoMs + (sonandoDesde?.let { System.currentTimeMillis() - it } ?: 0L)
        // Canciones de menos de 30 s: cuentan si se oyeron completas.
        if (total < 30_000 && !(llegoAlFinal && total >= 5_000)) return
        grimorioContado = item.mediaId
        val titulo = item.mediaMetadata.title?.toString().orEmpty()
        val artista = item.mediaMetadata.artist?.toString().orEmpty()
        scope.launch(Dispatchers.IO) {
            runCatching { dev.moros.onix.grimorio.Grimorio.marcarSonando(applicationContext, fecha, item.mediaId, titulo, artista) }
        }
    }

    /** Origen de la escucha que suena, si la elegiste tú y si hubo un error (para no contarlo como brincada). */
    private var escuchaOrigen: String? = null
    private var escuchaManual: Boolean? = null
    private var escuchaConError = false

    private fun idDeItem(item: MediaItem): Long? {
        val ytId = item.mediaId.takeIf { it.startsWith(Remotas.PREFIJO) }?.removePrefix(Remotas.PREFIJO)
        return item.mediaId.toLongOrNull() ?: ytId?.let { Remotas.idDe(it) }
    }

    private fun empezarEscucha(item: MediaItem?) {
        grimorioContado = null
        escuchaConError = false
        val id = item?.let { idDeItem(it) }
        escuchaOrigen = id?.let { dev.moros.onix.data.ContextoEscucha.origenDe(it) }
        escuchaManual = id?.let { dev.moros.onix.data.ContextoEscucha.tomarManual(it) }
        escuchaItem = item
        escuchaInicio = System.currentTimeMillis()
        acumuladoMs = 0
        sonandoDesde = null
        duracionMs = 0
    }

    /** Guarda la escucha que termina si se oyó al menos 5 segundos. */
    private fun cerrarEscucha(llegoAlFinal: Boolean, fin: String = if (llegoAlFinal) "final" else "salto") {
        revisarGrimorio(llegoAlFinal)
        val item = escuchaItem ?: return
        val total = acumuladoMs + (sonandoDesde?.let { System.currentTimeMillis() - it } ?: 0L)
        escuchaItem = null
        sonandoDesde = null
        // Las de internet también cuentan (con su ID negativo y su ID de YouTube).
        val ytId = item.mediaId.takeIf { it.startsWith(Remotas.PREFIJO) }?.removePrefix(Remotas.PREFIJO)
        val id = item.mediaId.toLongOrNull() ?: ytId?.let { Remotas.idDe(it) } ?: return
        // La radio aprende de cada brinco (aunque sea de 2 s) y "¿le atina?" anota los brincos rápidos de lo recomendado.
        val finReal = if (escuchaConError && !llegoAlFinal) "error" else fin
        continuacion?.alTerminar(item, total, llegoAlFinal || (duracionMs > 0 && total >= duracionMs * 0.8), finReal)
        cabinaDj?.alTerminar(item, total, llegoAlFinal || (duracionMs > 0 && total >= duracionMs * 0.8), finReal)
        if (total in 1_000 until 5_000 && finReal == "salto") {
            dev.moros.onix.data.Aciertos.brincoRapido(applicationContext, item.mediaMetadata.title?.toString().orEmpty(),
                item.mediaMetadata.artist?.toString().orEmpty(), escuchaInicio)
        }
        if (total < 5_000) return
        val escucha = Escucha(
            id = id,
            titulo = item.mediaMetadata.title?.toString().orEmpty(),
            artista = item.mediaMetadata.artist?.toString().orEmpty(),
            inicio = escuchaInicio,
            escuchadoMs = total,
            duracionMs = duracionMs,
            completa = llegoAlFinal || (duracionMs > 0 && total >= duracionMs * 0.8),
            ytId = ytId,
            portada = item.mediaMetadata.artworkUri?.toString(),
            origen = escuchaOrigen,
            manual = escuchaManual,
            fin = if (escuchaConError && !llegoAlFinal) "error" else fin,
        )
        scope.launch { registro.add(escucha) }
    }

    private fun cerrarEscuchaAlSalir() {
        val item = escuchaItem ?: return
        val total = acumuladoMs + (sonandoDesde?.let { System.currentTimeMillis() - it } ?: 0L)
        val ytId = item.mediaId.takeIf { it.startsWith(Remotas.PREFIJO) }?.removePrefix(Remotas.PREFIJO)
        val id = item.mediaId.toLongOrNull() ?: ytId?.let { Remotas.idDe(it) } ?: return
        if (total < 5_000) return
        runBlocking {
            registro.add(
                Escucha(
                    id, item.mediaMetadata.title?.toString().orEmpty(), item.mediaMetadata.artist?.toString().orEmpty(),
                    escuchaInicio, total, duracionMs, duracionMs > 0 && total >= duracionMs * 0.8,
                    ytId = ytId, portada = item.mediaMetadata.artworkUri?.toString(),
                    origen = escuchaOrigen, manual = escuchaManual, fin = if (escuchaConError) "error" else "salida",
                ),
            )
        }
        escuchaItem = null
    }

    private var timelineGuardada: androidx.media3.common.Timeline? = null
    private var ultimaCola: SavedQueue? = null

    private fun instantanea(): SavedQueue? {
        val p = session?.player ?: return null
        val timeline = p.currentTimeline
        val anterior = ultimaCola
        if (timeline.isEmpty && anterior == null) return null
        if (timeline === timelineGuardada && anterior != null && anterior.shuffle == p.shuffleModeEnabled) {
            return anterior.copy(currentIndex = p.currentMediaItemIndex, positionMs = p.currentPosition.coerceAtLeast(0))
        }
        val ids = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }
        val remotas = mutableMapOf<String, CancionGuardada>()
        val radios = mutableMapOf<String, Radios.Estacion>()
        for (id in ids.distinct()) {
            if (id.startsWith(Remotas.PREFIJO)) {
                Remotas.cancion(id)?.let { Remotas.guardada(it) }?.let { remotas[id] = it }
            } else if (Radios.esRadio(id)) {
                Radios.estacion(id)?.let { radios[id] = it }
            }
        }
        val orden = buildList<Int> {
            if (p.shuffleModeEnabled) {
                var i = timeline.getFirstWindowIndex(true)
                while (i != C.INDEX_UNSET && size < ids.size) {
                    add(i)
                    i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
                }
            }
        }
        return SavedQueue(
            ids = ids,
            currentIndex = p.currentMediaItemIndex,
            shuffleOrder = orden,
            remotas = remotas,
            radios = radios,
            positionMs = p.currentPosition.coerceAtLeast(0),
            shuffle = p.shuffleModeEnabled,
        ).also {
            timelineGuardada = timeline
            ultimaCola = it
        }
    }

    private fun guardar() {
        val q = instantanea() ?: return
        scope.launch { cola.save(q) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * Al pausar, Android le quita a Foster el permiso de seguir viva y Samsung la cerraba a los pocos segundos (se iba la
     * notificación). Ahora se queda en primer plano [MANTENER_PAUSADA_MS] después de pausar: la notificación sigue ahí
     * para retomar. Pasado ese rato se suelta.
     */
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val p = session.player
        val mantener = !startInForegroundRequired && p.mediaItemCount > 0 && !p.playWhenReady && pausadaDesde > 0 &&
            System.currentTimeMillis() - pausadaDesde < MANTENER_PAUSADA_MS
        super.onUpdateNotification(session, startInForegroundRequired || mantener)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player != null && detenerAlCerrar) {
            // La cola y la posición se guardan en onDestroy: al reabrir, retoma ahí en pausa.
            player.pause()
            stopSelf()
        } else if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        EstadoAutomix.mostrar(null)
        instantanea()?.let { q -> runBlocking { cola.save(q) } }
        cerrarEscuchaAlSalir()
        colchon?.detener()
        cabinaDj?.liberar()
        VozRolo.alCambiar = null
        VozRolo.parar()
        VozRolo.liberar()
        vigiaRed?.let { cb -> runCatching { getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } }
        cambiarAutomix(false)
        scope.cancel()
        session?.release()
        observadores.forEach { player.removeListener(it) }
        runCatching { realce?.release() }
        efectos.values.forEach { it.liberar() }
        reserva?.release()
        player.release()
        Fuentes.liberar()
        Pausas.sonando(this, false)
        Temporizador.quitar()
        session = null
        super.onDestroy()
    }

    /**
     * Asegura que cada canción que llega tenga su dirección en el almacenamiento,
     * y atiende el comando propio del orden aleatorio.
     */
    private class Callback(
        private val motor: () -> ExoPlayer,
        private val cambiarAutomix: (Boolean) -> Unit,
        private val boton: (String) -> Boolean,
    ) : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val comandos = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ORDEN_ALEATORIO, Bundle.EMPTY))
                .add(SessionCommand(ORDEN_RULETA, Bundle.EMPTY))
                .add(SessionCommand(VIDEO, Bundle.EMPTY))
                .add(SessionCommand(AUTOMIX, Bundle.EMPTY))
                .apply { BotonesNotificacion.COMANDOS.forEach { add(SessionCommand(it, Bundle.EMPTY)) } }
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(comandos)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == AUTOMIX) {
                cambiarAutomix(args.getBoolean(AUTOMIX_ACTIVO))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            val exo = motor()
            if (boton(customCommand.customAction)) return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            if (customCommand.customAction == VIDEO) {
                cambiarVideo(exo, args.getString(VIDEO_EXTRA))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ORDEN_RULETA) {
                val deseado = args.getStringArrayList(ORDEN_EXTRA).orEmpty()
                val actual = exo.currentMediaItemIndex
                val cola = (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it).mediaId }
                if (actual !in cola.indices || cola[actual] !in deseado) {
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                }
                val nueva = args.getBoolean(RULETA_NUEVA)
                val previa = if (!nueva && exo.shuffleModeEnabled) {
                    val t = exo.currentTimeline
                    buildList {
                        var i = t.getFirstWindowIndex(true)
                        while (i != C.INDEX_UNSET && size < cola.size) {
                            add(i)
                            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
                        }
                    }
                } else cola.indices.toList()
                val orden = ordenRuletaDeCola(cola, previa, actual, deseado, nueva)
                // ExoPlayer conserva su media item, posición y estado de reproducción.
                exo.setShuffleOrder(DefaultShuffleOrder(orden, System.currentTimeMillis()))
                exo.shuffleModeEnabled = true
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ORDEN_ALEATORIO) {
                val orden = args.getIntArray(ORDEN_EXTRA)
                if (orden != null && orden.size == exo.mediaItemCount && orden.toSet().size == orden.size && orden.all { it in orden.indices }) {
                    exo.setShuffleOrder(DefaultShuffleOrder(orden, System.currentTimeMillis()))
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val resueltos = mediaItems.map { item ->
                val id = item.mediaId.toLongOrNull()
                if (item.localConfiguration == null && Radios.esRadio(item.mediaId)) {
                    // Radio en vivo: su link directo viaja en requestMetadata.
                    item.requestMetadata.mediaUri?.let { u ->
                        item.buildUpon().setUri(u)
                            .apply { if (Radios.esHls(item.mediaId)) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8) }
                            .build()
                    } ?: item
                } else if (item.localConfiguration == null && item.mediaId.startsWith(Remotas.PREFIJO)) {
                    // Canción de internet: su uri "onixyt://<id>" (el link real se saca al cargarla).
                    item.buildUpon().setUri(Remotas.uriDe(item.mediaId.removePrefix(Remotas.PREFIJO))).build()
                } else if (item.localConfiguration != null || id == null) {
                    item
                } else {
                    item.buildUpon().setUri(songUri(id)).build()
                }
            }.toMutableList()
            return Futures.immediateFuture(resueltos)
        }
    }
}

/** La misma canción como video ([videoId]) o de vuelta como canción (null), sin cambiar su mediaId ni sus datos. */
internal fun comoVideo(item: MediaItem, videoId: String?): MediaItem {
    val extras = Bundle(item.mediaMetadata.extras ?: Bundle.EMPTY)
    if (videoId != null) extras.putString(dev.moros.onix.data.Videos.EXTRA, videoId) else extras.remove(dev.moros.onix.data.Videos.EXTRA)
    val uri = when {
        videoId != null -> dev.moros.onix.data.Videos.uriDe(videoId)
        item.mediaId.startsWith(Remotas.PREFIJO) -> Remotas.uriDe(item.mediaId.removePrefix(Remotas.PREFIJO))
        else -> item.mediaId.toLongOrNull()?.let { songUri(it) } ?: item.localConfiguration?.uri
    }
    return item.buildUpon()
        .setUri(uri)
        .setMimeType(null)
        .setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build())
        .build()
}

/** Cambia lo que suena a video o de vuelta a canción, en el mismo punto (si el otro dura menos, hasta donde llegue). */
internal fun cambiarVideo(player: ExoPlayer, videoId: String?) {
    val item = player.currentMediaItem ?: return
    if (item.mediaMetadata.extras?.getString(dev.moros.onix.data.Videos.EXTRA) == videoId) return
    val i = player.currentMediaItemIndex
    val pos = player.currentPosition
    player.replaceMediaItem(i, comoVideo(item, videoId))
    player.seekTo(i, pos)
    if (player.playbackState == Player.STATE_IDLE) player.prepare()
}

/**
 * Lo de siempre, más el modo video: "onixvid://<id>" se arma con DOS fuentes juntas, la imagen ("/v", con los datos
 * de la canción para que siga siendo ella en la cola) y el sonido del video ("/a").
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class ConVideo(
    private val base: androidx.media3.exoplayer.source.MediaSource.Factory,
    datos: androidx.media3.datasource.DataSource.Factory,
) : androidx.media3.exoplayer.source.MediaSource.Factory by base {
    private val progresiva = androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(datos)

    override fun createMediaSource(mediaItem: MediaItem): androidx.media3.exoplayer.source.MediaSource {
        val uri = mediaItem.localConfiguration?.uri
        val id = uri?.host
        if (uri?.scheme != dev.moros.onix.data.Videos.ESQUEMA || id == null) return base.createMediaSource(mediaItem)
        val imagen = progresiva.createMediaSource(mediaItem.buildUpon().setUri(android.net.Uri.parse("${dev.moros.onix.data.Videos.ESQUEMA}://$id/v")).build())
        val sonido = progresiva.createMediaSource(MediaItem.fromUri("${dev.moros.onix.data.Videos.ESQUEMA}://$id/a"))
        return androidx.media3.exoplayer.source.MergingMediaSource(true, true, imagen, sonido)
    }
}
