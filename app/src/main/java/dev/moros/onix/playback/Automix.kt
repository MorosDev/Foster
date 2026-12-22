package dev.moros.onix.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal data class VistaCruce(val saliente: String, val entrante: String, val uri: Uri,
    val titulo: String, val artista: String, val mezcla: Float = 0f)

internal object EstadoAutomix {
    private val _vista = MutableStateFlow<VistaCruce?>(null)
    val vista = _vista.asStateFlow()
    fun mostrar(vista: VistaCruce?) { _vista.value = vista }

    val historial = HistorialAutomix()
    private val _activo = MutableStateFlow(false)
    val activo = _activo.asStateFlow()

    /**
     * ¿Se puede elegir el estilo DJ? Por ahora solo en Foster Lab; para abrirlo a todos basta con cambiar esto. En el
     * Foster normal Automix mezcla siempre en [EstiloAutomix.SUAVE].
     */
    val conDj: Boolean = dev.moros.onix.BuildConfig.LAB

    private var prefs: android.content.SharedPreferences? = null

    /** Un ajuste que se recuerda. Antes de [iniciar] (o en las pruebas) vive solo en memoria. */
    private class Ajuste(val clave: String) {
        val valor = MutableStateFlow(true)
        fun cambiar(v: Boolean) {
            valor.value = v
            prefs?.edit()?.putBoolean(clave, v)?.apply()
        }
    }

    private val ajusteAlinear = Ajuste("alinear")
    private val ajusteDj = Ajuste("dj")
    private val ajusteIntenso = Ajuste("intenso")
    private val ajusteArmonia = Ajuste("armonia")
    private val ajusteFrases = Ajuste("frases")
    private val ajusteCompensar = Ajuste("compensar")

    /** Lee lo guardado. Lo llaman la app y el servicio: cualquiera puede arrancar primero. */
    @Synchronized
    fun iniciar(context: android.content.Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("automix", android.content.Context.MODE_PRIVATE)
        for (a in listOf(ajusteAlinear, ajusteDj, ajusteIntenso, ajusteArmonia, ajusteFrases, ajusteCompensar)) {
            a.valor.value = p.getBoolean(a.clave, true)
        }
        prefs = p
    }

    val alinear = ajusteAlinear.valor.asStateFlow()
    fun cambiarAlineacion(activa: Boolean) = ajusteAlinear.cambiar(activa)

    val mezclaDj = ajusteDj.valor.asStateFlow()
    fun cambiarMezclaDj(activa: Boolean) = ajusteDj.cambiar(activa)

    val intenso = ajusteIntenso.valor.asStateFlow()
    fun cambiarIntensidad(activa: Boolean) = ajusteIntenso.cambiar(activa)

    val armonia = ajusteArmonia.valor.asStateFlow()
    fun cambiarArmonia(activa: Boolean) = ajusteArmonia.cambiar(activa)

    val frases = ajusteFrases.valor.asStateFlow()
    fun cambiarFrases(activa: Boolean) = ajusteFrases.cambiar(activa)

    val compensar = ajusteCompensar.valor.asStateFlow()
    fun cambiarCompensacion(activa: Boolean) = ajusteCompensar.cambiar(activa)

    fun cambiar(activo: Boolean) {
        _activo.value = activo
    }
}

/** Cómo mezcla Automix, en palabras de quien lo usa. */
internal enum class EstiloAutomix(val titulo: String, val explica: String) {
    SUAVE("Suave", "Cruza una canción con otra donde mejor queda y, si se puede, entra al ritmo."),
    DJ("DJ", "Empalma los ritmos, cambia los graves de una a otra y alarga la mezcla cuando las dos combinan.");

    companion object {
        fun de(dj: Boolean) = if (dj && EstadoAutomix.conDj) DJ else SUAVE
    }
}

/** Prepara la siguiente canción y coordina el cruce en el hilo de la sesión. */
@UnstableApi
internal class Automix(
    private val scope: CoroutineScope,
    private val medirFinal: suspend (Uri, Long, Boolean, Boolean) -> FinalAutomix,
    private val acentosPrevios: suspend (Uri, Long, Long) -> List<AcentoAutomix>,
    private val medirInicio: suspend (Uri, Boolean, Boolean) -> InicioAutomix?,
    private val auxiliar: () -> ExoPlayer,
    private val etiquetas: (String) -> List<String>,
    private val recortarGraves: (ExoPlayer, Float) -> Unit,
    private val volumenBase: (ExoPlayer) -> Float,
    private val atenuacionPista: (String) -> Float,
    private val aplicarVolumen: (ExoPlayer, Float) -> Unit,
    private val entregar: (ExoPlayer, ExoPlayer, Long) -> Unit,
    private val diagnosticoLab: Boolean,
    private val conDj: Boolean,
    private val salidaActual: (ExoPlayer) -> SalidaAutomix?,
) {
    private companion object {
        const val PREPARAR_LOCAL_MS = 17_000L
        const val LIMITE_CACHE_MS = 12_000L
        const val ANTICIPO_ANALISIS_MS = 60_000L
        const val PREPARACION_MIN_MS = 2_000L
        const val MARGEN_REPOSICION_MS = 1_200L
        const val MARGEN_MS = 160L
    }

    private class Cruce(
        val saliente: ExoPlayer,
        val cola: Timeline,
        val actual: Int,
        val siguiente: Int,
        val aleatorio: Boolean,
        val repetir: Int,
        var fin: Long,
        val visual: VistaCruce,
        val remota: Boolean,
        var djActivo: Boolean,
        val analizarArmonia: Boolean,
        var armonia: ArmoniaAutomix? = null,
        var fundido: FundidoAutomix = FundidoAutomix.base,
        var entrante: ExoPlayer? = null,
        var inicio: Long? = null,
        var perfil: PerfilAutomix? = null,
        var interrumpido: Boolean = false,
        var posicionEntradaMs: Long = 0L,
        var motivoAcento: String? = null,
        var relevo: RelevoDj? = null,
        var musica: RelevoMusicalAutomix? = null,
        var presencia: PresenciaAutomix? = null,
        var anticipada: EntradaAnticipadaDj? = null,
        var alternativaIntensa: EntradaAnticipadaDj? = null,
        var velocidadInicial: Double = 1.0,
        var frase: FraseAutomix? = null,
        var fraseAplicada: Boolean = false,
        var inicioAlPulso: Long? = null,
        var analisis: Job? = null,
        var informe: InformeAutomix? = null,
        var observadorAudio: AnalyticsListener? = null,
    ) {
        fun vigente(player: ExoPlayer) =
            player === saliente && player.currentTimeline === cola && player.currentMediaItemIndex == actual &&
                player.nextMediaItemIndex == siguiente && player.shuffleModeEnabled == aleatorio &&
                player.repeatMode == repetir && player.playbackParameters.speed == 1f
    }

    private val latencia = LatenciaAutomix()
    private var cruce: Cruce? = null
    private var intento: Timeline? = null
    private var indiceIntentado = C.INDEX_UNSET

    val mezclando: Boolean get() = cruce?.inicio != null
    val siguienteLista: Boolean get() = cruce?.let { listaParaElCruce(it) } == true

    private fun anticipo(c: Cruce) =
        if (EstadoAutomix.compensar.value) latencia.anticipo(c.perfil) else 0L

    private val usarArmonia get() = conDj && EstadoAutomix.mezclaDj.value &&
        EstadoAutomix.alinear.value && EstadoAutomix.armonia.value

    private val usarFrases get() = conDj && EstadoAutomix.alinear.value && EstadoAutomix.frases.value

    private fun anticipada(c: Cruce, posicion: Long): EntradaAnticipadaDj? {
        if (c.fundido.dj == null) return null
        fun vigente(plan: EntradaAnticipadaDj) = plan.vigente(posicion, EstadoAutomix.mezclaDj.value,
            EstadoAutomix.alinear.value, usarFrases && c.frase != null)
        if (EstadoAutomix.intenso.value) c.alternativaIntensa?.takeIf(::vigente)?.let { return it }
        return c.anticipada?.takeIf(::vigente)
    }

    /** Acorta la última espera del servicio si la entrada cae entre dos revisiones de 40 ms. */
    fun esperaHastaRevision(player: ExoPlayer): Long {
        val c = cruce
        if (c == null) {
            val duracion = player.duration
            if (duracion <= 0 || player.playbackParameters.speed != 1f) return 500L
            return esperaLejana(duracion - player.currentPosition - ANTICIPO_ANALISIS_MS, 40L)
        }
        if (c.inicio != null || c.saliente !== player) return 40L
        if (c.entrante == null) return esperaLejana(c.fin - player.currentPosition - 30_000L, 40L)
        val objetivo = anticipada(c, player.currentPosition)?.inicioMs
            ?: c.frase?.inicioMs?.takeIf { usarFrases }
            ?: c.inicioAlPulso?.takeIf { EstadoAutomix.alinear.value } ?: (c.fin - c.fundido.duracionMs)
        return esperaParaEntradaAutomix(objetivo - anticipo(c) - player.currentPosition)
    }

    fun avanzar(player: ExoPlayer, disponible: Boolean): Boolean {
        if (!disponible) {
            cancelar("Automix se desactivó o cedió el control de reproducción")
            return false
        }
        cruce?.let { c ->
            if (!c.vigente(player)) cancelar("Cambió la cola o la reproducción")
            else if (c.entrante?.playerError != null) cancelar("Falló el reproductor de entrada")
            else if (conDj && c.inicio == null && c.analisis?.isCompleted == true &&
                (c.djActivo != EstadoAutomix.mezclaDj.value || c.analizarArmonia != usarArmonia) &&
                c.fin - player.currentPosition > 30_000L) {
                // Hay margen para volver a planificar sin interrumpir un cruce en curso.
                c.informe = null
                reiniciar()
            }
        }
        val c = cruce ?: analizar(player) ?: return false
        val posicion = player.currentPosition
        val preparar = when {
            c.remota -> 25_000L
            c.djActivo && EstadoAutomix.alinear.value -> 30_000L
            else -> PREPARAR_LOCAL_MS
        }
        if (c.fin - posicion > preparar) return false
        val entrante = c.entrante ?: prepararEntrante(c)
        if (c.inicio == null) {
            val normal = c.fin - c.fundido.duracionMs
            val requiereTempo = (c.fundido.dj?.velocidadEntrada ?: 1.0) != 1.0
            val alPulso = c.inicioAlPulso?.takeIf {
                EstadoAutomix.alinear.value && posicion <= it + 100L && (!requiereTempo || EstadoAutomix.mezclaDj.value)
            }
            if (requiereTempo && alPulso == null) {
                // Sin el ajuste de velocidad, el cruce largo dejaría que los bombos se separasen.
                c.fundido = FundidoAutomix.base.copy(motivo = "Sin margen para sincronizar el tempo")
                c.inicioAlPulso = null
                c.frase = null
                c.informe = c.informe?.copy(motivoRitmo = "Se conserva la velocidad original", compatibilidad = null)
                return false
            }
            if (c.frase?.let { posicion > it.inicioMs + 100L } == true) {
                c.frase = null
                c.informe = c.informe?.copy(motivoFrase = "Pasó la ventana de la frase")
            }
            val frase = c.frase?.takeIf { usarFrases && alPulso != null }
            val larga = anticipada(c, posicion)
            val plan = larga?.inicioMs ?: frase?.inicioMs ?: alPulso ?: normal
            if (!player.isPlaying || plan - posicion > 500L) return false
            // Tomar la ruta cerca del cruce y comprobarla otra vez al emitir la orden.
            if (diagnosticoLab && (c.perfil == null || posicion >= plan - anticipo(c))) {
                c.perfil = salidaActual(player)?.let { PerfilAutomix(c.remota, it) }
            }
            val adelanto = anticipo(c)
            if (posicion < plan - adelanto) return false
            val duracion = c.fin - plan
            val lista = listaParaElCruce(c, duracion)
            if (larga != null && !lista && posicion >= plan) {
                if (larga === c.alternativaIntensa) c.alternativaIntensa = null else c.anticipada = null
                c.informe = c.informe?.copy(anticipacion = "Sin reserva para anticipar · se mantiene el cruce habitual")
                return false
            }
            if (frase != null && !lista && posicion >= plan) {
                c.frase = null
                c.informe = c.informe?.copy(motivoFrase = "Sin reserva para la frase · se conserva el plan anterior")
                return false
            }
            if (!puedeOrdenarEntrada(plan, posicion, adelanto, lista)) return false
            // Si la reserva aún no admite un cruce largo, tiene otra oportunidad en el punto habitual.
            if (c.fundido.duracionMs > FundidoAutomix.base.duracionMs && !lista) {
                c.fundido = FundidoAutomix.base.copy(motivo = "La siguiente pista necesitaba un cruce más corto")
                c.inicioAlPulso = null
                c.informe = c.informe?.copy(motivoRitmo = "Se reajustó la entrada durante la preparación")
                return false
            }
            if (frase != null) {
                c.fraseAplicada = true
                c.fundido = c.fundido.copy(duracionMs = duracion, motivo = "Duración ajustada al cambio de frase")
            }
            if (larga != null) {
                c.fundido = larga.aplicar(c.fundido, c.fin)
                val previo = alPulso ?: normal
                c.informe = c.informe?.copy(presenciaAnteriorMs = larga.presenciaAnteriorMs, anticipacion =
                    "Entrada anticipada · ${previo - plan} ms antes · relevo a los ${larga.relevoMs - plan} ms")
            }
            val intenso = conDj && EstadoAutomix.mezclaDj.value && EstadoAutomix.intenso.value
            val dj = c.fundido.dj
            if (dj != null) {
                val golpe = larga?.relevoMs ?: c.relevo?.takeIf { alPulso == it.inicioMs }?.golpeMs
                val centro = if (golpe == null) dj.centro(plan, c.fin - MARGEN_MS, alPulso != null)
                    else (golpe - plan).toFloat() / (duracion - MARGEN_MS)
                val alRitmo = dj.tipo == TransicionDj.RITMO && (larga != null || (alPulso != null && c.motivoAcento == null))
                if (alRitmo && EstadoAutomix.mezclaDj.value) c.velocidadInicial = dj.velocidadEntrada
                val ajuste = c.musica?.elegir(plan, c.fin - MARGEN_MS, c.posicionEntradaMs, c.velocidadInicial,
                    centro, dj.pulsoSalida.takeIf { alRitmo }, golpe != null)
                val percutido = larga == null && golpe != null && c.relevo?.percutido == true
                val percusion = c.armonia?.afinidad == AfinidadAutomix.DISTANTE && (alRitmo || percutido)
                c.fundido = c.fundido.copy(duracionMs = duracion, centro = ajuste?.centro ?: centro,
                    dj = dj.copy(separarVoces = ajuste?.separarVoces == true, relevoPercusivo = percusion))
                if (intenso && !c.remota && EstadoAutomix.alinear.value) {
                    val anclado = alRitmo || (larga?.porAcentos ?: (golpe != null))
                    c.fundido = c.musica?.intercambiarGraves(c.fundido, plan, c.fin - MARGEN_MS,
                        c.posicionEntradaMs, c.velocidadInicial, anclado) ?: c.fundido
                }
                val decision = when {
                    percutido -> "Relevo entre dos ataques de percusión estimados"
                    percusion -> "Relevo sobre el pulso sin ampliar las capas"
                    c.armonia?.afinidad == AfinidadAutomix.DISTANTE -> "Se evita prolongar las melodías"
                    c.armonia?.afinidad?.afin == true && larga != null -> "Cruce largo con afinidad armónica"
                    else -> null
                }
                c.informe = c.informe?.copy(detalleRelevo = ajuste?.detalle, decisionArmonica = decision)
            }
            c.informe = c.informe?.copy(
                intercambioMs = c.fundido.dj?.intercambioMs ?: 0L,
                mezclaDj = c.fundido.dj?.let {
                    val bajos = if (it.recorte > 0 && it.intercambioMs == 0L) " · relevo de graves previsto" else ""
                    "${it.tipo.nombre} · ${it.estilos}$bajos"
                },
                frasesActivas = usarFrases,
                motivoFrase = when {
                    !usarFrases -> null
                    larga != null -> "Frases · prioridad al relevo anticipado sin frase confirmada"
                    frase != null -> "Frase estimada de ${frase.compases} compases · límite en ${frase.limiteMs} ms"
                    else -> c.informe?.motivoFrase ?: "Sin análisis de frase para este cruce"
                },
                alineacionActiva = EstadoAutomix.alinear.value,
                planMs = plan,
                perfil = c.perfil,
                compensar = EstadoAutomix.compensar.value,
                anticipoMs = adelanto,
                duracionPrevistaMs = c.fundido.duracionMs,
                motivoDuracion = if (c.fundido.extremosSuavesMs > 0) {
                    "${c.fundido.motivo} · ${c.fundido.extremosSuavesMs} ms suaves entre ambas pistas"
                } else c.fundido.motivo,
                motivoRitmo = when {
                    !EstadoAutomix.alinear.value -> "Alineación desactivada"
                    larga?.porAcentos == true -> "Relevo anticipado por acentos"
                    larga != null -> if (dj?.tipo == TransicionDj.RITMO) "Entrada al pulso" else "Entrada por intensidad"
                    frase != null -> "Entrada por frase · ajuste ${plan - normal} ms"
                    alPulso != null && c.motivoAcento != null -> c.motivoAcento
                    alPulso != null -> when {
                        alPulso < normal -> "Entrada adelantada ${normal - alPulso} ms para coincidir con el pulso"
                        alPulso > normal -> "Entrada retrasada ${alPulso - normal} ms para coincidir con el pulso"
                        else -> "La entrada prevista ya coincide con el pulso"
                    }
                    c.inicioAlPulso != null -> "Pasó la ventana de alineación"
                    else -> c.informe?.motivoRitmo
                },
            )
            if (!lista) {
                cancelar(when {
                    entrante.playbackState != Player.STATE_READY -> "La siguiente canción no estuvo lista a tiempo"
                    entrante.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO) -> "La siguiente pista contiene video"
                    c.remota && motorSinReserva(entrante, c.fundido.duracionMs) -> "La canción de internet aún no tenía suficiente audio preparado"
                    else -> "La siguiente canción es demasiado corta para el cruce"
                })
                return false
            }
            if (c.fin - posicion < c.fundido.duracionMs - 550) {
                cancelar("Quedó poco tiempo para completar el cruce")
                return false
            }
            // Solo anticipamos play(). La curva de volumen y la portada conservan el plan musical.
            c.inicio = maxOf(plan, posicion)
            c.analisis?.cancel()
            if (c.velocidadInicial != 1.0) {
                entrante.setPlaybackSpeed(c.velocidadInicial.toFloat())
                c.informe = c.informe?.copy(velocidadEntrada = c.velocidadInicial)
            }
            if (c.informe != null) observarInicioAudio(c, entrante, posicion)
            entrante.play()
            // Resolver la curva después de la orden para no retrasar la entrada. Fijarla hasta la entrega.
            if (dj != null) {
                c.presencia = c.musica?.presencia(c.fundido, maxOf(plan, posicion), c.fin - MARGEN_MS,
                    c.posicionEntradaMs, c.velocidadInicial, volumenBase(player), volumenBase(entrante), intenso)
                c.informe = c.informe?.copy(presencia = c.presencia)
            }
        }
        val inicio = c.inicio ?: return false
        sincronizarPausa()
        if (entrante.playbackState != Player.STATE_READY) {
            cancelar("La entrada perdió el búfer durante el cruce")
            return false
        }
        if (player.isPlaying && posicion >= c.fin - MARGEN_MS) {
            val escuchado = entrante.currentPosition - c.posicionEntradaMs
            if (entrante.isPlaying && escuchado > c.fundido.duracionMs / 2) {
                val resultado = when {
                    c.informe?.presenciaAnteriorMs != null -> "Mezcla con presencia ampliada completada"
                    c.anticipada?.inicioMs?.let { it == c.informe?.planMs } == true -> "Mezcla anticipada completada"
                    c.fraseAplicada -> "Fundido por frase completado"
                    c.informe?.alineacionActiva == true && c.inicioAlPulso != null &&
                        c.informe?.planMs == c.inicioAlPulso -> if (c.motivoAcento != null) "Fundido con entrada por acento" else "Fundido al ritmo completado"
                    c.fundido.adaptado -> "Fundido adaptativo completado"
                    else -> "Fundido simple completado"
                }
                restaurarMezcla(c)
                registrar(c, resultado, posicion)
                cruce = null
                val finalVisual = c.visual.copy(mezcla = 1f)
                EstadoAutomix.mostrar(finalVisual)
                entregar(player, entrante, escuchado)
                scope.launch {
                    kotlinx.coroutines.delay(700)
                    if (EstadoAutomix.vista.value === finalVisual) EstadoAutomix.mostrar(null)
                }
                return true
            }
            cancelar("La entrada avanzó demasiado poco para completar el cruce")
            return false
        }
        if (c.velocidadInicial != 1.0) {
            val velocidad = velocidadDeRelevo(c.velocidadInicial, c.fin - MARGEN_MS - posicion)
            if (velocidad != entrante.playbackParameters.speed) entrante.setPlaybackSpeed(velocidad)
        }
        val progreso = ((posicion - inicio).toFloat() / (c.fin - MARGEN_MS - inicio)).coerceIn(0f, 1f)
        val suave = c.fundido.gananciaEntrada(progreso)
        EstadoAutomix.mostrar(c.visual.copy(mezcla = suave))
        val dj = c.fundido.dj
        if (dj != null && dj.recorte > 0f) {
            val relevo = dj.relevo(progreso, c.fundido.centro, c.fin - MARGEN_MS - inicio)
            recortarGraves(player, dj.recorte * relevo)
            recortarGraves(entrante, dj.recorte * (1f - relevo))
        }
        // La portada conserva su fundido aunque el intercambio de graves sea más breve.
        val reparto = c.presencia?.repartir(suave) ?: suave
        val nivel = dj?.nivel(reparto) ?: 1f
        aplicarVolumen(player, ((1f - reparto) * nivel).coerceAtMost(1f))
        aplicarVolumen(entrante, (reparto * nivel).coerceAtMost(1f))
        return true
    }

    private fun restaurarMezcla(c: Cruce) {
        if (c.velocidadInicial != 1.0) c.entrante?.setPlaybackSpeed(1f)
        recortarGraves(c.saliente, 0f)
        c.entrante?.let { recortarGraves(it, 0f) }
    }

    fun sincronizarPausa() {
        val c = cruce ?: return
        val entrante = c.entrante ?: return
        if (c.inicio != null && entrante.playWhenReady != c.saliente.isPlaying) {
            // Una pausa rompe la correspondencia entre reloj de pared y posición musical.
            if (!c.saliente.isPlaying) {
                c.interrumpido = true
                dejarDeObservar(c)
            }
            entrante.playWhenReady = c.saliente.isPlaying
        }
    }

    fun cancelar(motivo: String = "Reproducción interrumpida") {
        val c = cruce ?: return
        EstadoAutomix.mostrar(null)
        restaurarMezcla(c)
        registrar(c, motivo)
        cruce = null
        c.analisis?.cancel()
        c.entrante?.let { entrante ->
            entrante.volume = 0f
            entrante.stop()
            entrante.clearMediaItems()
        }
        if (c.inicio != null) aplicarVolumen(c.saliente, 1f)
    }

    fun reiniciar() {
        cancelar("Cambió la posición, la cola o el modo de reproducción")
        intento = null
        indiceIntentado = C.INDEX_UNSET
    }

    private fun observarInicioAudio(c: Cruce, entrante: ExoPlayer, posicion: Long) {
        val horaOrden = System.currentTimeMillis()
        val relojOrden = android.os.SystemClock.elapsedRealtime()
        c.informe = c.informe?.copy(ordenMs = posicion)
        val observador = object : AnalyticsListener {
            override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
                if (cruce !== c || c.observadorAudio !== this) return
                val avance = android.os.SystemClock.elapsedRealtime() - relojOrden
                val audio = inicioDeAudioAutomix(posicion, horaOrden, playoutStartSystemTimeMs, avance)
                c.informe = c.informe?.copy(audioMs = audio)
                dejarDeObservar(c)
            }
        }
        c.observadorAudio = observador
        entrante.addAnalyticsListener(observador)
    }

    private fun dejarDeObservar(c: Cruce) {
        c.observadorAudio?.let { c.entrante?.removeAnalyticsListener(it) }
        c.observadorAudio = null
    }

    private fun registrar(c: Cruce, resultado: String, finMs: Long? = null) {
        dejarDeObservar(c)
        val informe = c.informe ?: return
        val audio = informe.audioMs
        val perfil = informe.perfil
        val calibracion = when {
            finMs == null -> null
            c.interrumpido -> "Medición descartada por pausa"
            informe.velocidadEntrada != 1.0 -> "Ajuste de tempo · se conserva la calibración anterior"
            perfil == null -> "Salida desconocida · sin calibrar"
            audio == null || informe.ordenMs == null -> "Sin medición válida"
            salidaActual(c.saliente) != perfil.salida || c.entrante?.let(salidaActual) != perfil.salida ->
                "Medición descartada por cambio de salida"
            else -> latencia.registrar(perfil, audio - informe.ordenMs)
        }
        EstadoAutomix.historial.registrar(informe.copy(
            calibracion = calibracion,
            resultado = resultado,
            posicionEntradaMs = c.posicionEntradaMs,
            solapamientoMs = if (finMs != null && audio != null) (finMs - audio).coerceAtLeast(0) else null,
        ))
    }

    private fun motorSinReserva(motor: ExoPlayer, duracion: Long) = motor.bufferedPosition - motor.currentPosition < duracion + 500L

    private fun listaParaElCruce(c: Cruce, duracion: Long = c.fundido.duracionMs): Boolean {
        val motor = c.entrante ?: return false
        return motor.playbackState == Player.STATE_READY && (!c.remota || (!motor.isCurrentMediaItemLive && !motor.isCurrentMediaItemDynamic && !motorSinReserva(motor, duracion))) && motor.duration >= c.posicionEntradaMs + duracion * 2 &&
            !motor.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
    }

    private fun analizar(player: ExoPlayer): Cruce? {
        if (!player.isPlaying || player.playbackParameters.speed != 1f || player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) return null
        val actual = player.currentMediaItemIndex
        val siguiente = player.nextMediaItemIndex
        val cola = player.currentTimeline
        val duracion = player.duration
        val baseMs = FundidoAutomix.base.duracionMs
        if (siguiente == C.INDEX_UNSET || actual == siguiente || duracion < baseMs * 2 ||
            player.repeatMode == Player.REPEAT_MODE_ONE || duracion - player.currentPosition !in baseMs..ANTICIPO_ANALISIS_MS ||
            (intento === cola && indiceIntentado == actual)
        ) return null
        val saliente = player.getMediaItemAt(actual)
        val entrante = player.getMediaItemAt(siguiente)
        val uri = saliente.localConfiguration?.uri
        val recurso = entrante.localConfiguration?.uri
        val salida = fuenteAutomix(saliente.mediaId, uri?.scheme, uri?.host)
        val entradaPrevista = fuenteAutomix(entrante.mediaId, recurso?.scheme, recurso?.host)
        val salidaRemota = salida == FuenteAutomix.YOUTUBE
        val remota = entradaPrevista == FuenteAutomix.YOUTUBE
        val bloqueo = bloqueoAutomix(salida, entradaPrevista, player.isCurrentMediaItemLive || player.isCurrentMediaItemDynamic)
        intento = cola
        indiceIntentado = actual
        val informe = if (diagnosticoLab) InformeAutomix(
            pareja = ParejaAutomix(saliente.mediaId, entrante.mediaId),
            titulos = "${saliente.mediaMetadata.title ?: saliente.mediaId} → ${entrante.mediaMetadata.title ?: entrante.mediaId}",
            alineacionActiva = EstadoAutomix.alinear.value,
            djActivo = EstadoAutomix.mezclaDj.value,
            frasesActivas = usarFrases,
            compensar = EstadoAutomix.compensar.value,
            fuentes = "${salida.nombre} → ${entradaPrevista.nombre}",
            bloqueoFuente = bloqueo,
            resultado = "Cambio natural",
        ) else null
        if (uri == null || recurso == null || bloqueo != null) {
            informe?.let { EstadoAutomix.historial.registrar(it) }
            return null
        }
        val visual = VistaCruce(saliente.mediaId, entrante.mediaId, recurso,
            entrante.mediaMetadata.title?.toString().orEmpty(), entrante.mediaMetadata.artist?.toString().orEmpty())
        val c = Cruce(player, cola, actual, siguiente, player.shuffleModeEnabled, player.repeatMode, duracion, visual, remota,
            conDj && EstadoAutomix.mezclaDj.value, usarArmonia)
        c.informe = informe?.copy(djActivo = c.djActivo, motivoRitmo = "El cruce llegó durante el análisis del final")
        cruce = c
        c.analisis = scope.launch {
            val extender = c.djActivo && !remota && EstadoAutomix.alinear.value && duracion - player.currentPosition >= 30_000L
            val resultado = withContext(Dispatchers.IO) { medirFinal(uri, duracion, extender, c.analizarArmonia) }
            if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
            val pulsoSalida = resultado.ritmo?.pulso
            val descarteSalida = resultado.fallo ?: resultado.ritmo?.motivoDescarte
            val margen = if (listaParaElCruce(c)) 200L else PREPARACION_MIN_MS
            c.informe = c.informe?.copy(
                lecturaFinal = resultado.lectura,
                detectorSalida = resultado.ritmo?.diagnostico,
                bpmSalida = pulsoSalida?.let { (60_000 / it.periodoMs).roundToInt() },
                motivoRitmo = listOfNotNull(descarteSalida?.let { "Final · $it" },
                    "El cruce llegó durante el análisis de la entrada").joinToString("\n"),
            )
            resultado.finAudibleMs?.let { fin ->
                if (fin in (player.currentPosition + baseMs + margen) until c.fin) {
                    c.fin = fin
                    c.informe = c.informe?.copy(silencioFinalMs = duracion - fin)
                }
            }
            // La reserva de internet puede terminar de escribirse mientras se prepara el segundo motor.
            var lectura = withContext(Dispatchers.IO) { medirInicio(recurso, extender, c.analizarArmonia) }
            while (lectura == null && c.fin - player.currentPosition > LIMITE_CACHE_MS) {
                kotlinx.coroutines.delay(1_000L)
                if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
                if (player.isPlaying) lectura = withContext(Dispatchers.IO) { medirInicio(recurso, extender, c.analizarArmonia) }
            }
            if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
            val entrada = lectura ?: InicioAutomix(0L, null, "Inicio de internet aún sin datos suficientes en caché",
                lectura = "Solo reproducción en búfer")
            if (entrada.posicionMs > 0 && c.fin - player.currentPosition > baseMs + MARGEN_REPOSICION_MS) {
                c.posicionEntradaMs = entrada.posicionMs
                c.entrante?.seekTo(c.posicionEntradaMs)
            }
            val clasica = FundidoAutomix.elegir(resultado.energia?.tramoSuaveMs(c.fin, entrada = false),
                entrada.energia?.tramoSuaveMs(c.posicionEntradaMs, entrada = true))
            val preparacion = if (listaParaElCruce(c)) 500L else PREPARACION_MIN_MS
            val disponibleMs = c.fin - player.currentPosition - preparacion
            c.djActivo = conDj && EstadoAutomix.mezclaDj.value
            c.armonia = if (c.analizarArmonia && usarArmonia) {
                // Si no se pudo aplicar el recorte, la tonalidad medida corresponde a otro fragmento.
                ArmoniaAutomix(resultado.tono.takeIf { c.fin == (resultado.finAudibleMs ?: duracion) },
                    entrada.tono.takeIf { c.posicionEntradaMs == entrada.posicionMs })
            } else null
            val afinidad = c.armonia?.afinidad ?: AfinidadAutomix.INCIERTA
            c.informe = c.informe?.copy(djActivo = c.djActivo, armonia = c.armonia)
            val propuesta = if (c.djActivo) {
                fun estilos(item: MediaItem) = listOfNotNull(item.mediaMetadata.genre?.toString()) +
                    etiquetas(item.mediaMetadata.artist?.toString().orEmpty())
                val a = resultado.energia?.tramoDj(c.fin, false, resultado.ritmo, estilos(saliente))
                val b = entrada.energia?.tramoDj(c.posicionEntradaMs, true, entrada.ritmo, estilos(entrante))
                if (a != null && b != null) {
                    c.musica = RelevoMusicalAutomix(resultado.energia, entrada.energia)
                    mezclaDj(a, b, c.fin, c.posicionEntradaMs, EstadoAutomix.alinear.value, permitirTempo = !c.remota)
                } else null
            } else null
            c.fundido = when {
                propuesta != null && disponibleMs >= propuesta.duracionMs -> propuesta
                disponibleMs >= clasica.duracionMs -> clasica
                else -> FundidoAutomix.base.copy(motivo = "El análisis llegó tarde para cambiar la duración")
            }
            val pulsoEntrada = entrada.ritmo?.pulso
            val descarteEntrada = entrada.fallo ?: entrada.ritmo?.motivoDescarte
            val maxCruce = when (c.fundido.dj?.tipo) {
                null -> 8_000L
                TransicionDj.CONTRASTE -> c.fundido.duracionMs + 500L
                else -> 12_000L
            }
            val esperaGolpe = if (c.fundido.dj != null) (c.fundido.duracionMs - 2_000L).coerceIn(2_000L, 6_000L) else 2_000L
            val velocidad = c.fundido.dj?.velocidadEntrada ?: 1.0
            val rejilla = if (pulsoSalida != null && pulsoEntrada != null) {
                entradaAlPulso(c.fin - c.fundido.duracionMs, pulsoSalida, pulsoEntrada, c.posicionEntradaMs, esperaGolpe, velocidad)
            } else null
            val normal = c.fin - c.fundido.duracionMs
            val acentosFinal = resultado.ritmo?.acentos.orEmpty()
            val acentosInicio = entrada.ritmo?.acentos.orEmpty()
            c.relevo = if (c.fundido.dj != null && rejilla?.inicioMs == null)
                relevoPorAcentos(normal, c.fin, c.posicionEntradaMs, c.fundido.centro, acentosFinal, acentosInicio,
                    preferirPercusion = afinidad == AfinidadAutomix.DISTANTE)
                else null
            val acento = if (rejilla?.inicioMs != null) null else c.relevo?.let {
                AjusteAlPulso(it.inicioMs, "Acentos en el relevo · ajuste ${it.inicioMs - normal} ms")
            } ?: entradaPorAcentos(normal, c.posicionEntradaMs, acentosFinal, acentosInicio)
            val intensidad = if (c.fundido.dj != null && rejilla?.inicioMs == null && acento == null)
                c.musica?.porIntensidad(normal, c.fin, c.posicionEntradaMs, c.fundido.centro) else null
            if (intensidad != null) c.relevo = intensidad
            val ajuste = acento ?: intensidad?.let {
                AjusteAlPulso(it.inicioMs, "Acento por intensidad · ajuste ${it.inicioMs - normal} ms")
            } ?: rejilla
            c.motivoAcento = acento?.motivo ?: ajuste?.motivo?.takeIf { intensidad != null }
            c.inicioAlPulso = ajuste?.inicioMs?.takeIf {
                it > player.currentPosition + 100L && (c.fundido.dj == null || c.fin - it <= maxCruce)
            }
            c.informe = c.informe?.copy(
                lecturaEntrada = entrada.lectura,
                detectorEntrada = entrada.ritmo?.diagnostico,
                compatibilidad = rejilla?.motivo,
                bpmEntrada = pulsoEntrada?.let { (60_000 / it.periodoMs).roundToInt() },
                motivoRitmo = when {
                    ajuste == null -> listOfNotNull(
                        descarteSalida?.let { "Final · $it" }, descarteEntrada?.let { "Entrada · $it" },
                    ).joinToString("\n")
                    ajuste.inicioMs != null && c.inicioAlPulso == null -> "Entrada calculada fuera de tiempo"
                    else -> ajuste.motivo
                },
            )
            // El plan habitual sigue activo mientras se comprueban las alternativas más largas.
            if (extender && c.fundido.dj != null && resultado.energia != null && entrada.energia != null) {
                val fin = c.fin
                val posicion = c.posicionEntradaMs
                val base = c.fundido
                val acentoPrevio = c.relevo != null && c.inicioAlPulso != null
                val instrumentos = listOf(saliente, entrante).all {
                    it.mediaMetadata.genre?.toString()?.equals("instrumental", ignoreCase = true) == true
                }
                val inicioNormal = c.inicioAlPulso ?: normal
                val golpeNormal = c.relevo?.takeIf { acentoPrevio }?.golpeMs
                val volumenA = volumenBase(player)
                val volumenB = atenuacionPista(entrante.mediaId)
                val musica = c.musica
                val (opcion, intensa) = withContext(Dispatchers.Default) {
                    val previa = entradaAnticipadaDj(base, fin, posicion, disponibleMs, resultado.energia, entrada.energia,
                        pulsoEntrada, instrumentos, acentoPrevio, afinidad)
                    val alternativa = musica?.entradaConPresencia(base, fin, MARGEN_MS, posicion, disponibleMs,
                        previa, inicioNormal, golpeNormal, acentosFinal, acentosInicio, pulsoEntrada, afinidad, volumenA, volumenB)
                    previa to alternativa
                }
                if (cruce !== c || !c.vigente(player) || c.inicio != null || c.fundido !== base) return@launch
                c.anticipada = opcion?.takeIf { it.inicioMs > player.currentPosition + 500L }
                c.alternativaIntensa = intensa?.takeIf { it.inicioMs > player.currentPosition + 500L }
            }
            if (!usarFrases) return@launch
            val inicioPulso = rejilla?.inicioMs
            if (inicioPulso == null || pulsoSalida == null || pulsoEntrada == null || c.inicioAlPulso == null) {
                c.informe = c.informe?.copy(motivoFrase = when {
                    pulsoSalida == null && pulsoEntrada == null -> "Frases · falta pulso estable en ambas canciones"
                    pulsoSalida == null -> "Frases · falta pulso estable al final"
                    pulsoEntrada == null -> "Frases · falta pulso estable en la entrada"
                    inicioPulso == null -> "Frases · sin alineación fiable"
                    else -> "Frases · análisis fuera de tiempo"
                })
                return@launch
            }
            val desfase = inicioDeCompas(entrada.ritmo, c.posicionEntradaMs, esperaGolpe, velocidad)
            if (desfase == null) {
                c.informe = c.informe?.copy(motivoFrase = "Primer tiempo de la entrada poco claro")
                return@launch
            }
            val fin = c.fin
            val ampliar = fin - player.currentPosition > 18_000L
            val acentos = resultado.ritmo.acentos
            c.informe = c.informe?.copy(motivoFrase = "Análisis de frase pendiente al iniciar el cruce")
            val frase = withContext(Dispatchers.IO) {
                val corta = entradaPorFrase(fin, inicioPulso, pulsoSalida, desfase, acentos, maxCruce)
                if (corta != null || !ampliar || salidaRemota) return@withContext corta
                val desde = (fin - maxCruce - 500L - (64 * pulsoSalida.periodoMs).toLong()).coerceAtLeast(0)
                val anteriores = acentosPrevios(uri, duracion, desde)
                if (anteriores.isEmpty()) null
                else entradaPorFrase(fin, inicioPulso, pulsoSalida, desfase, anteriores + acentos, maxCruce)
            }
            if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
            c.frase = frase?.takeIf { it.inicioMs > player.currentPosition + 500L }
            c.informe = c.informe?.copy(motivoFrase = when {
                frase == null -> "Sin cambio de frase fiable en el tramo analizado"
                c.frase == null -> "Análisis de frase fuera de tiempo"
                else -> null
            })
        }
        return c
    }

    private fun prepararEntrante(c: Cruce): ExoPlayer {
        val player = c.saliente
        val cola = c.cola
        val reserva = auxiliar()
        reserva.volume = 0f
        reserva.playbackParameters = player.playbackParameters
        reserva.trackSelectionParameters = player.trackSelectionParameters
        reserva.playlistMetadata = player.playlistMetadata
        reserva.repeatMode = player.repeatMode
        reserva.setMediaItems(List(player.mediaItemCount) { player.getMediaItemAt(it) }, c.siguiente, c.posicionEntradaMs)
        val orden = IntArray(cola.windowCount)
        var indice = cola.getFirstWindowIndex(true)
        for (i in orden.indices) {
            orden[i] = indice
            indice = cola.getNextWindowIndex(indice, Player.REPEAT_MODE_OFF, true)
        }
        reserva.setShuffleOrder(DefaultShuffleOrder(orden, System.currentTimeMillis()))
        reserva.shuffleModeEnabled = player.shuffleModeEnabled
        reserva.prepare()
        c.entrante = reserva
        return reserva
    }

}

internal enum class FuenteAutomix(val nombre: String) {
    LOCAL("Archivo local"), YOUTUBE("YouTube"), RADIO("Radio"), SOUNDCLOUD("SoundCloud"),
    SIN_URI("Sin ubicación"), OTRA("Fuente no reconocida")
}

internal fun fuenteAutomix(mediaId: String, esquema: String?, id: String?): FuenteAutomix = when {
    esquema == null -> FuenteAutomix.SIN_URI
    mediaId.startsWith(dev.moros.onix.data.Radios.PREFIJO) -> FuenteAutomix.RADIO
    esquema == "file" || esquema == "content" -> FuenteAutomix.LOCAL
    esEntradaDeYoutubeAutomix(mediaId, esquema, id) -> FuenteAutomix.YOUTUBE
    esquema == dev.moros.onix.data.Remotas.ESQUEMA && dev.moros.onix.data.Remotas.esSoundCloud(id) -> FuenteAutomix.SOUNDCLOUD
    else -> FuenteAutomix.OTRA
}

internal fun bloqueoAutomix(salida: FuenteAutomix, entrada: FuenteAutomix, enVivo: Boolean): String? {
    fun compatible(f: FuenteAutomix) = f == FuenteAutomix.LOCAL || f == FuenteAutomix.YOUTUBE
    return when {
        !compatible(salida) -> "Automix no puede mezclar desde esta fuente"
        !compatible(entrada) -> "Automix no puede mezclar hacia esta fuente"
        enVivo -> "El final de la pista no es fijo"
        else -> null
    }
}

internal fun esEntradaDeYoutubeAutomix(mediaId: String, esquema: String?, id: String?): Boolean =
    esquema == dev.moros.onix.data.Remotas.ESQUEMA && !id.isNullOrBlank() &&
        mediaId == dev.moros.onix.data.Remotas.PREFIJO + id && !dev.moros.onix.data.Remotas.esSoundCloud(id)
