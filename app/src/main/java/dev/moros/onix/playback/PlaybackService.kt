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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withTimeoutOrNull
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
        /** La siguiente, mezclada con la que suena si se puede (ver [Automix.pasar]); si no, como siempre. */
        const val PASAR = "dev.moros.onix.PASAR"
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
    private val ganancias = mutableMapOf<ExoPlayer, GananciaMotor>()
    private lateinit var automix: Automix
    private var escuchadoDuranteCruceMs: Long? = null
    /** Desde cuándo está en pausa (0 = sonando) y el aviso que suelta la notificación pasado el rato. */
    private var pausadaDesde = 0L
    private var soltarNotificacion: kotlinx.coroutines.Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var cola: QueueStore
    private var recuperar: kotlinx.coroutines.Job? = null
    /** La última canción que se volvió a preparar sola porque falló el procesamiento del sonido. */
    private var rescatada: String? = null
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

    private val volumenCancion get() = volumenBaseAutomix(player)
    private var bajandoVolumen = false

    private fun actualizarReproduccion() {
        reproduciendo.value = player.isPlaying
        revisarMezcla.trySend(Unit)
    }

    /** Fundido entre canciones: cuánto (ms) y en qué punto va (0 = callada, 1 = normal). */
    private var fundidoMs = 0L
    private val reproduciendo = MutableStateFlow(false)
    private val revisarMezcla = Channel<Unit>(Channel.CONFLATED)
    /** Ajustes → Entre canciones = Automix. */
    private var automixPorDefecto = false
    private var factorFundido = 1f
    /** ¿La canción actual empezó sola (al terminar la anterior)? Solo entonces sube con fundido. */
    private var entroSola = false

    private fun gananciaPista(id: String): Float {
        val parejo = if (Radios.esRadio(id)) 0f else VolumenParejo.gananciaDb(id)
        return dev.moros.onix.data.Metadatos.gananciaDe(applicationContext, id) + parejo
    }

    private fun ajustarGananciaSuave(manual: Boolean) {
        ganancias.forEach { (motor, estado) ->
            val id = motor.currentMediaItem?.mediaId ?: return@forEach
            if (admitirGanancia(manual, motor.currentPosition)) estado.ajustar(gananciaPista(id))
        }
    }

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
        if (id == null) return
        val medir = VolumenParejo.activo && !Radios.esRadio(id) && !VolumenParejo.conocida(id)
        balance.tomarMedida(medir)
        if (medir) medida = id to balance
    }

    /** Tus archivos que van a sonar (la actual y las 2 siguientes) se miden antes de que lleguen. */
    private fun medirSiguientes() {
        val linea = player.currentTimeline
        if (!player.puedeAnticipar() || !VolumenParejo.activo || linea.isEmpty) {
            VolumenParejo.medirArchivos(applicationContext, emptyList())
            return
        }
        var i = player.currentMediaItemIndex
        val lista = mutableListOf<Pair<String, android.net.Uri>>()
        repeat(3) {
            if (i == C.INDEX_UNSET || i >= player.mediaItemCount) return@repeat
            val item = player.getMediaItemAt(i)
            item.mediaId.toLongOrNull()?.takeIf { it > 0 }?.let {
                lista += item.mediaId to songUri(it)
            }
            i = linea.getNextWindowIndex(i, player.repeatMode, player.shuffleModeEnabled)
        }
        VolumenParejo.medirArchivos(applicationContext, lista)
    }

    /** Cuándo empiezan y cuándo dejan de cantar, según su letra con tiempos. */
    private suspend fun vozDe(item: MediaItem, duracionMs: Long): PuntosDj.Voz? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val song = item.toSong() ?: return@withContext null
        vozDeCancion(applicationContext, song, duracionMs)
    }

    private fun atenuacion(db: Float) = if (db < 0) Math.pow(10.0, db / 20.0).toFloat() else 1f

    private fun volumenBaseAutomix(motor: ExoPlayer) = ganancias[motor]?.volumen ?: 1f

    /** Cómo suena la canción de cada motor, para que el modo nocturno sepa qué es "bajito" en ella desde el principio. */
    private fun ponerReferencia(motor: ExoPlayer) {
        balances[motor]?.referencia = motor.currentMediaItem?.mediaId?.let { VolumenParejo.lufs(it) } ?: Float.NaN
    }

    private fun aplicarGanancia(motor: ExoPlayer) {
        ponerReferencia(motor)
        ganancias[motor]?.iniciar(motor.currentMediaItem?.let { gananciaPista(it.mediaId) } ?: 0f)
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
                SalidaConReloj(androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setAudioTrackProvider(salida)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(balance))
                    .build(), balance)
        }
        return ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(ConVideo(DefaultMediaSourceFactory(fuentes), fuentes))
            .setAudioAttributes(
                atributosAudio,
                /* handleAudioFocus = */ principal,
            )
            // Con la pantalla apagada o fuera de la app, Android puede dormir el procesador: la música seguía con lo ya
            // cargado, pero la mezcla (que corre en la app) llegaba tarde. Solo se pide mientras suena. El Wi-Fi despierto
            // gasta más: se pide aparte, y solo con canciones de internet.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            // Pausa sola si se desconectan los audífonos.
            .setHandleAudioBecomingNoisy(principal)
            .build()
            .also { motor ->
                val efecto = Efectos(this, motor, balance, scope)
                motorPrincipal[motor] = enPrimerPlano
                efectos[motor] = efecto
                salidas[motor] = salida
                balances[motor] = balance
                val ganancia = GananciaMotor(motor, scope, balance) { volumen ->
                    // El cruce y el temporizador aplican su propia envolvente sobre este mismo volumen.
                    if (motor === player && !bajandoVolumen && !automix.mezclando) {
                        motor.volume = volumen * factorFundido * VozRolo.agache
                    }
                }
                ganancias[motor] = ganancia
                if (principal) LecturaEstudio.principal = balance
                scope.launch {
                    dev.moros.onix.data.Ecualizador.ajustes.map { it.activo && it.foster && it.picoReal }
                        .distinctUntilChanged().collect { ganancia.protegerPicos(it) }
                }
                motor.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        motor.setWakeMode(if (mediaItem?.mediaId?.toLongOrNull() != null) C.WAKE_MODE_LOCAL else C.WAKE_MODE_NETWORK)
                        if (motor !== player) aplicarGanancia(motor)
                    }
                    override fun onVolumeChanged(volume: Float) { salida.volumen = volume }
                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        efecto.nuevaSesion()
                        ganancia.nuevaSesion()
                    }
                })
            }
    }

    private fun observar(listener: Player.Listener) {
        observadores += listener
        player.addListener(listener)
    }

    private fun entregarAutomix(saliente: ExoPlayer, entrante: ExoPlayer, escuchadoMs: Long, laPasaste: Boolean) {
        observadores.forEach { saliente.removeListener(it) }
        saliente.volume = 0f
        motorPrincipal[saliente]?.set(false)
        motorPrincipal[entrante]?.set(true)
        player = entrante
        actualizarReproduccion()
        LecturaEstudio.principal = balances[entrante]
        reserva = saliente
        ganancias[saliente]?.iniciar(0f)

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
            // Si la pasaste, para lo que aprende de tu gusto es una brincada: que se haya ido con una mezcla no la hace terminada.
            val motivo = if (laPasaste) Player.MEDIA_ITEM_TRANSITION_REASON_SEEK else Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            observadores.forEach { it.onMediaItemTransition(entrante.currentMediaItem, motivo) }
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
        if (dev.moros.onix.BuildConfig.LAB && ActividadAudio.actual == null) ActividadAudio.actual = ActividadAudio()
        scope.launch {
            kotlinx.coroutines.flow.combine(reproduciendo, ModoGrimorio.fecha) { suena, fecha -> suena && fecha != null }
                .distinctUntilChanged().collectLatest { contar ->
                    while (contar) {
                        delay(2_000)
                        revisarGrimorio(llegoAlFinal = false)
                    }
                }
        }
        VolumenParejo.iniciar(applicationContext)
        EstadoAutomix.iniciar(applicationContext)
        player = crearMotor(principal = true)
        automix = Automix(
            scope = scope,
            medirFinal = { uri, duracion, ampliar, armonia, voz ->
                AnalisisColaAutomix.medirFinal(applicationContext, uri, duracion, ampliar, armonia, voz)
            },
            voz = ::vozDe,
            acentosPrevios = { uri, duracion, desde ->
                AnalisisColaAutomix.acentosPrevios(applicationContext, uri, duracion, desde)
            },
            tejer = { uri, lazo, dura, destino, instante, graves -> AnalisisColaAutomix.tejerCompas(applicationContext, uri, lazo, dura, destino, instante, graves) },
            medirInicio = { uri, ampliar, armonia, voz -> AnalisisColaAutomix.medirInicio(applicationContext, uri, ampliar, armonia, voz) },
            auxiliar = { reserva ?: crearMotor(principal = false).also { reserva = it } },
            etiquetas = { artista -> dev.moros.onix.data.EtiquetasMb.de(artista) },
            recortarGraves = { motor, cantidad -> efectos[motor]?.recortarGraves(cantidad) },
            seguirGuion = { motor, guion -> efectos[motor]?.seguirGuion(guion) },
            volumenBase = ::volumenBaseAutomix,
            atenuacionPista = { id -> atenuacion(gananciaPista(id)) },
            aplicarVolumen = { motor, factor ->
                motor.volume = volumenBaseAutomix(motor) * factor * VozRolo.agache
            },
            entregar = ::entregarAutomix,
            oirRitmo = { item, duracion ->
                item.toSong()?.let { AprendizDj.oirRitmo(applicationContext, if (it.durationMs > 0) it else it.copy(durationMs = duracion)) } ?: true
            },
            salidaActual = { salidas[it]?.actual() },
        )

        val abrirApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(abrirApp)
            .setCallback(Callback({ player }, ::cambiarAutomix, { automix.entregarSiYaManda() }, ::pasarMezclando) { accion -> botones?.atender(accion) == true })
            // Portadas de internet en grande y cuadradas para la notificación y la pantalla de bloqueo.
            .setBitmapLoader(PortadaPropiaPrimero(this, scope, androidx.media3.session.CacheBitmapLoader(CargadorPortadas(this, scope))) { player.currentMediaItem?.mediaId })
            .build()
        // Corazón / ⬇ y aleatorio en la notificación y la pantalla de bloqueo.
        botones = session?.let { BotonesNotificacion(this, it, { player }, scope) }
        observar(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                automix.sincronizarPausa()
                actualizarReproduccion()
            }

            override fun onPositionDiscontinuity(anterior: Player.PositionInfo, nueva: Player.PositionInfo, reason: Int) {
                automix.soltarCola()
                automix.reiniciar()
                revisarMezcla.trySend(Unit)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) cambiarAutomix(automixPorDefecto)
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)) {
                    automix.reiniciar()
                    revisarMezcla.trySend(Unit)
                } else if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED)) {
                    automix.colaCambio()
                    revisarMezcla.trySend(Unit)
                }
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) botones?.actualizar()
            }

            override fun onPlayerError(error: PlaybackException) = automix.fallo()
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
                // Tronó algo del procesamiento del sonido, no la canción: casi siempre basta con volver a prepararla. Una sola
                // vez por canción; si se repite, se pausa y se avisa.
                if (error.errorCode == PlaybackException.ERROR_CODE_UNSPECIFIED && player.playWhenReady && !esRadio && rescatada != id) {
                    rescatada = id
                    recuperar?.cancel()
                    player.prepare()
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
                // En la entrega ya está sonando el segundo motor, incluida cualquier transición en curso.
                balances[player]?.reiniciarLectura()
                if (escuchadoDuranteCruceMs == null) aplicarGanancia(player)
                else if (!bajandoVolumen) player.volume = volumenCancion * VozRolo.agache
                // Temporizador "al terminar esta canción": la siguiente ya no suena.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && Temporizador.alTerminarCancion.value) {
                    Pausas.siguiente = "Temporizador (al terminar la canción)"
                    player.pause()
                    Temporizador.quitar()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && Temporizador.alTerminarCancion.value) Temporizador.quitar()
                // Se acabó la página del Grimorio: todo vuelve a lo normal.
                // (Antes se cuenta la última canción: si no, se apagaba el modo y no contaba.)
                if (playbackState == Player.STATE_ENDED) { revisarGrimorio(llegoAlFinal = true); ModoGrimorio.terminar() }
            }
        })
        scope.launch { dev.moros.onix.data.Metadatos.version.collect { ajustarGananciaSuave(manual = true) } }

        // Volumen parejo: medir lo que suena y lo que viene; aplicar las medidas que van llegando.
        observar(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                cambiarMedida()
                medirSiguientes()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = medirSiguientes()
            override fun onPlaybackStateChanged(playbackState: Int) {
                medirSiguientes()
            }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = medirSiguientes()
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = medirSiguientes()
            override fun onRepeatModeChanged(repeatMode: Int) = medirSiguientes()
        })
        scope.launch {
            dev.moros.onix.data.Ecualizador.ajustes.map { it.objetivoLufs }.distinctUntilChanged()
                .collect { ajustarGananciaSuave(manual = true) }
        }
        scope.launch {
            VolumenParejo.version.collect {
                balances.keys.forEach(::ponerReferencia)
                ajustarGananciaSuave(manual = false)
                // Si llegó la medida de la fuente o del archivo, ya no hace falta medir cada muestra.
                medida?.let { (id, balance) ->
                    if (VolumenParejo.conocida(id)) {
                        balance.tomarMedida(false)
                        medida = null
                    }
                }
            }
        }
        scope.launch {
            dev.moros.onix.data.Ecualizador.ajustes.map { it.volumenParejo }.distinctUntilChanged().collect {
                ajustarGananciaSuave(manual = true)
                cambiarMedida()
                medirSiguientes()
            }
        }
        // Por dónde suena y a qué volumen: cada salida puede tener su perfil y el volumen bajo realza graves.
        scope.launch {
            val audio = getSystemService(android.media.AudioManager::class.java)
            reproduciendo.collectLatest { suena ->
                while (suena) {
                    salidas[player]?.salida()?.let { EstadoSalida.publicarSalida(applicationContext, it) }
                    runCatching {
                        val maximo = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                        if (maximo > 0) EstadoSalida.publicarVolumen(
                            audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() / maximo)
                    }
                    if (medida?.first == player.currentMediaItem?.mediaId && player.duration > 0) duracionMedidaMs = player.duration
                    delay(1_000)
                }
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
            Temporizador.fin.collectLatest { fin ->
                if (fin == null) return@collectLatest
                // Se comprueba el reloj a intervalos largos por si cambia la hora del sistema.
                while (true) {
                    val falta = fin - System.currentTimeMillis()
                    if (falta <= 0) break
                    delay(falta.coerceAtMost(30_000L))
                }
                automix.cancelar()
                bajandoVolumen = true
                val desde = player.volume
                try {
                    for (i in 1..16) {
                        delay(500)
                        player.volume = desde * (1f - i / 16f)
                    }
                    Pausas.siguiente = "Temporizador"
                    player.pause()
                    Temporizador.quitar()
                } finally {
                    bajandoVolumen = false
                    if (scope.isActive) {
                        player.volume = volumenCancion * factorFundido * VozRolo.agache
                        revisarMezcla.trySend(Unit)
                    }
                }
            }
        }

        // Fundido entre canciones (ajuste): los últimos segundos bajan y los primeros de la siguiente suben.
        // El fundido de Ajustes se usa cuando Automix no está cruzando dos canciones.
        scope.launch {
            LibraryPrefs(applicationContext).fundidoEfectivo.distinctUntilChanged().collect {
                fundidoMs = it * 1000L
                revisarMezcla.trySend(Unit)
            }
        }
        // Automix se recuerda (Ajustes y el interruptor de la cola son lo mismo). Cada cola nueva regresa a lo guardado porque el Modo DJ lo
        // prende solo para la suya.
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
                if (bajandoVolumen || !requiereRevision(player.isPlaying, activo, fundidoMs, factorFundido)) {
                    revisarMezcla.receive()
                    continue
                }
                // Los saltos y cambios de pista interrumpen la espera larga. Cerca del cruce
                // conservamos la resolución original sin crear un temporizador extra a cada paso.
                val espera = when {
                    activo -> (if (automixDisponible || automix.mezclando) automix.esperaHastaRevision(player) else 500L).coerceAtMost(if (fundidoMs > 0) 80L else 500L)
                    factorFundido != 1f || player.duration <= 0 || player.playbackParameters.speed != 1f -> 80L
                    else -> esperaLejana(player.duration - player.currentPosition - fundidoMs, 80L)
                }
                if (espera > 80L) withTimeoutOrNull(espera) { revisarMezcla.receive() } else delay(espera)
                if (!player.isPlaying || bajandoVolumen) continue
                ActividadAudio.actual?.revisiones?.incrementAndGet()
                if (automix.avanzar(player, automixDisponible)) continue
                val nuevo = if (fundidoMs <= 0) 1f else {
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
        dev.moros.onix.data.OrigenCola.cargar(applicationContext)
        scope.launch { registro.recuperar() }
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
                if (!isPlaying) apartarEscucha()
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
            reproduciendo.collectLatest { suena ->
                while (suena) {
                    delay(10_000)
                    if (player.isPlaying) {
                        guardar()
                        apartarEscucha()
                    }
                }
            }
        }
    }

    private var estilosEnCamino: kotlinx.coroutines.Job? = null

    /**
     * Automix escoge cómo mezclar según el estilo de cada artista. Se averigua con unas canciones de ventaja: preguntarlo
     * cuando ya toca mezclar sería tarde. Lo que ya se sabe no se vuelve a pedir.
     */
    private fun adelantarEstilos(player: Player) {
        if (!EstadoAutomix.activo.value || Dj.activo || estilosEnCamino?.isActive == true) return
        val artistas = ArrayList<String>()
        var i = player.currentMediaItemIndex
        while (i != C.INDEX_UNSET && artistas.size < 6) {
            player.getMediaItemAt(i).mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() }?.let(artistas::add)
            i = player.currentTimeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
        }
        estilosEnCamino = scope.launch(Dispatchers.IO) {
            delay(8_000)
            if (!dev.moros.onix.data.hayInternet(applicationContext)) return@launch
            runCatching {
                dev.moros.onix.data.EtiquetasMb.llenar(applicationContext, artistas,
                    dev.moros.onix.data.GustosArranque.generos(applicationContext), maximo = 6)
            }
        }
    }

    private fun actualizarSiguientes(player: Player) {
        adelantarEstilos(player)
        cabinaDj?.revisar()
        continuacion?.revisar()
        adelantarLinks(player)
        colchon?.revisar()
    }

    private val automixDisponible get() = EstadoAutomix.activo.value && !Dj.activo && ModoGrimorio.fecha.value == null &&
        !Temporizador.alTerminarCancion.value && !bajandoVolumen

    /** Pediste la siguiente. true = entra mezclada y ella misma cambia la canción; false = hay que cambiarla como siempre. */
    private fun pasarMezclando(): Boolean {
        automix.entregarSiYaManda()
        if (!automix.pasar(player, automixDisponible)) return false
        revisarMezcla.trySend(Unit)
        return true
    }

    /**
     * Con Rolo prendido Automix no mezcla, pero eso lo decide [automixDisponible], no esto: Rolo se retira DESPUÉS de que cambia la cola,
     * así que preguntarlo aquí dejaba apagado Automix en lo primero que pusieras tú, y nadie lo volvía a prender.
     */
    private fun cambiarAutomix(activo: Boolean) {
        EstadoAutomix.cambiar(activo && player.mediaItemCount > 0)
        automix.reiniciar()
        revisarMezcla.trySend(Unit)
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
        if (!player.puedeAnticipar()) return
        val t = player.currentTimeline
        if (t.isEmpty) return
        val repetir = if (player.repeatMode == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        var i = player.currentMediaItemIndex
        // Solo la siguiente: cada una es una petición a YouTube y si la brincas fue de más.
        repeat(1) {
            i = t.getNextWindowIndex(i, repetir, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET || i == player.currentMediaItemIndex) return
            val id = player.getMediaItemAt(i).mediaId
            if (!id.startsWith(Remotas.PREFIJO)) return@repeat
            val ytId = id.removePrefix(Remotas.PREFIJO)
            if (!adelantando.add(ytId)) return@repeat
            scope.launch(Dispatchers.IO) {
                // Si falla aquí no se marca: cuando le toque, el reproductor lo vuelve a intentar.
                try {
                    if (!Fuentes.completa(applicationContext, ytId)) {
                        ActividadAudio.actual?.enlaces?.incrementAndGet()
                        runCatching { Remotas.enlace(applicationContext, ytId, anotarFallo = false) }
                    }
                } finally {
                    adelantando.remove(ytId)
                }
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
    private var escuchaLista: String? = null
    private var escuchaConError = false

    private fun idDeItem(item: MediaItem): Long? {
        val ytId = item.mediaId.takeIf { it.startsWith(Remotas.PREFIJO) }?.removePrefix(Remotas.PREFIJO)
        return item.mediaId.toLongOrNull() ?: ytId?.let { Remotas.idDe(it) }
    }

    private fun empezarEscucha(item: MediaItem?) {
        grimorioContado = null
        escuchaConError = false
        val id = item?.let { idDeItem(it) }
        dev.moros.onix.data.OrigenCola.alEmpezar(id)
        escuchaLista = id?.let { dev.moros.onix.data.OrigenCola.de(it)?.clave }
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
        val escucha = escuchaDe(item, total, llegoAlFinal, fin)
        scope.launch {
            if (escucha != null) registro.add(escucha)
            registro.apartar(null)
        }
    }

    /** Lo que se anota de [item] con [total] ms sonados, o null si no llegó a contar. */
    private fun escuchaDe(item: MediaItem, total: Long, llegoAlFinal: Boolean, fin: String): Escucha? {
        if (total < 5_000) return null
        val id = idDeItem(item) ?: return null
        return Escucha(
            id = id,
            titulo = item.mediaMetadata.title?.toString().orEmpty(),
            artista = item.mediaMetadata.artist?.toString().orEmpty(),
            inicio = escuchaInicio,
            escuchadoMs = total,
            duracionMs = duracionMs,
            completa = llegoAlFinal || (duracionMs > 0 && total >= duracionMs * 0.8),
            ytId = item.mediaId.takeIf { it.startsWith(Remotas.PREFIJO) }?.removePrefix(Remotas.PREFIJO),
            portada = item.mediaMetadata.artworkUri?.toString(),
            origen = escuchaOrigen,
            manual = escuchaManual,
            fin = if (escuchaConError && !llegoAlFinal) "error" else fin,
            lista = escuchaLista,
        )
    }

    /** Lo que va de la que suena, por si Android cierra la app sin avisar ([PlayLog.apartar]). */
    private fun apartarEscucha() {
        val item = escuchaItem ?: return
        val va = escuchaDe(item, acumuladoMs + (sonandoDesde?.let { System.currentTimeMillis() - it } ?: 0L), llegoAlFinal = false, fin = "salida") ?: return
        scope.launch {
            // Mientras esperaba turno pudo cerrarse: esa ya está en el registro.
            if (escuchaItem != null && escuchaInicio == va.inicio) registro.apartar(va)
        }
    }

    private fun cerrarEscuchaAlSalir() {
        val item = escuchaItem ?: return
        val total = acumuladoMs + (sonandoDesde?.let { System.currentTimeMillis() - it } ?: 0L)
        val escucha = escuchaDe(item, total, llegoAlFinal = false, fin = "salida") ?: return
        runBlocking {
            registro.add(escucha)
            registro.apartar(null)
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
        LecturaEstudio.principal = null
        ganancias.values.forEach { it.liberar() }
        VolumenParejo.medirArchivos(applicationContext, emptyList())
        efectos.values.forEach { it.liberar() }
        EstadoSalida.limpiar(applicationContext)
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
        private val antesDeMover: () -> Unit,
        private val pasar: () -> Boolean,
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
                .add(SessionCommand(PASAR, Bundle.EMPTY))
                .apply { BotonesNotificacion.COMANDOS.forEach { add(SessionCommand(it, Bundle.EMPTY)) } }
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(comandos)
                .build()
        }

        override fun onPlayerCommandRequest(session: MediaSession, controller: MediaSession.ControllerInfo, playerCommand: Int): Int {
            when (playerCommand) {
                // La notificación, los audífonos y el coche piden la siguiente por aquí. Si entra mezclada, su orden ya se atendió.
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> if (pasar()) return SessionResult.RESULT_INFO_SKIPPED
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD, Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_CHANGE_MEDIA_ITEMS,
                Player.COMMAND_SET_SHUFFLE_MODE, Player.COMMAND_SET_REPEAT_MODE, Player.COMMAND_SET_SPEED_AND_PITCH -> antesDeMover()
            }
            return super.onPlayerCommandRequest(session, controller, playerCommand)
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
            if (customCommand.customAction == PASAR) {
                if (!pasar()) motor().let { m ->
                    m.seekToNext()
                    if (m.playWhenReady && m.playbackState == Player.STATE_IDLE) m.prepare()
                }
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
