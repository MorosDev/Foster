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
    val titulo: String, val artista: String, val mezcla: Float = 0f,
    /** Con plan, la pantalla se guía por [EstadoAutomix.reloj] y [mezcla] solo dice si ya terminó. */
    val plan: PlanDj? = null, val duracionMs: Long = 0L)

/** Dónde iba la que sale en un instante del reloj del celular. */
internal data class RelojCruce(val posicionMs: Long = 0L, val marcaMs: Long = 0L, val sonando: Boolean = false) {
    fun ahora(relojMs: Long): Double = posicionMs + if (sonando) (relojMs - marcaMs).coerceIn(0L, 1_000L).toDouble() else 0.0
}

internal object EstadoAutomix {
    private val _vista = MutableStateFlow<VistaCruce?>(null)
    val vista = _vista.asStateFlow()
    fun mostrar(vista: VistaCruce?) { _vista.value = vista }

    /** Se actualiza muchas veces por segundo: no es un flujo para no redibujar la app cada vez. */
    @Volatile
    var reloj = RelojCruce()

    /**
     * Después del golpe la pantalla ya es de la nueva, aunque la que sale todavía se oiga: aquí está por dónde va y
     * cuánto dura, para que adelantar o mover la barra se calcule sobre ella. null = todavía manda la que sale.
     */
    fun enLaNueva(saliente: String?): Pair<Long, Long>? {
        val v = _vista.value ?: return null
        val p = v.plan ?: return null
        val ms = reloj.ahora(android.os.SystemClock.elapsedRealtime())
        if (v.saliente != saliente || v.duracionMs <= 0 || ms < p.cambioMs) return null
        return (p.posicionB + ((ms - p.inicioMs) * p.velocidadB).toLong()) to v.duracionMs
    }

    val historial = HistorialAutomix()
    private val _activo = MutableStateFlow(false)
    val activo = _activo.asStateFlow()

    /**
     * Los ajustes de la mezcla son para probarla en Foster Lab. En el Foster normal solo hay un interruptor: al
     * prenderlo, Automix usa todo lo que sabe hacer. Pasar inteligente va aparte en los dos: no cambia cómo mezcla, sino un botón.
     */
    val ajustable: Boolean = dev.moros.onix.BuildConfig.LAB

    private var prefs: android.content.SharedPreferences? = null

    /** Un ajuste que se recuerda. Antes de [iniciar] (o en las pruebas) vive solo en memoria. */
    private class Ajuste(val clave: String, val deFabrica: Boolean = true) {
        val valor = MutableStateFlow(deFabrica)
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
    private val ajusteAlargar = Ajuste("alargar")
    private val ajusteTrucos = Ajuste("trucos")
    // Apagado: cambia lo que hace un botón de toda la vida, y no todos quieren esperar un golpe para pasar de canción.
    private val ajustePasar = Ajuste("pasar", deFabrica = false)

    /** Lee lo guardado. Lo llaman la app y el servicio: cualquiera puede arrancar primero. */
    @Synchronized
    fun iniciar(context: android.content.Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("automix", android.content.Context.MODE_PRIVATE)
        val deLaMezcla = listOf(ajusteAlinear, ajusteDj, ajusteIntenso, ajusteArmonia, ajusteFrases, ajusteCompensar, ajusteAlargar, ajusteTrucos)
        for (a in if (ajustable) deLaMezcla + ajustePasar else listOf(ajustePasar)) {
            a.valor.value = p.getBoolean(a.clave, a.deFabrica)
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

    val alargar = ajusteAlargar.valor.asStateFlow()
    fun cambiarAlargar(activa: Boolean) = ajusteAlargar.cambiar(activa)

    val trucos = ajusteTrucos.valor.asStateFlow()
    fun cambiarTrucos(activa: Boolean) = ajusteTrucos.cambiar(activa)

    /** Pasar inteligente: la siguiente entra mezclada en vez de cortar a la que suena (ver [SaltoDj]). */
    val pasar = ajustePasar.valor.asStateFlow()
    fun cambiarPasar(activa: Boolean) = ajustePasar.cambiar(activa)

    /** ¿La siguiente entraría mezclada? Es lo que se sabe desde la pantalla; el servicio tiene la última palabra. */
    fun mezclaAlPasar(sonando: Boolean) = sonando && _activo.value && ajustePasar.valor.value && !Dj.activo

    fun cambiar(activo: Boolean) {
        _activo.value = activo
    }
}

/** Cómo mezcla Automix. Solo se elige en Lab; el Foster normal va siempre en [DJ]. */
internal enum class EstiloAutomix(val titulo: String, val explica: String) {
    SUAVE("Suave", "Cruza una canción con otra donde mejor queda y, si se puede, entra al ritmo."),
    DJ("DJ", "Empalma los ritmos, cambia los graves de una a otra y alarga la mezcla cuando las dos combinan.");

    companion object {
        fun de(dj: Boolean) = if (dj) DJ else SUAVE
    }
}

/** Prepara la siguiente canción y coordina el cruce en el hilo de la sesión. */
@UnstableApi
internal class Automix(
    private val scope: CoroutineScope,
    private val medirFinal: suspend (Uri, Long, Boolean, Boolean, Long?) -> FinalAutomix,
    /** Cuándo cantan, según la letra. La duración es 0 si aún no se conoce. */
    private val voz: suspend (MediaItem, Long) -> PuntosDj.Voz?,
    private val acentosPrevios: suspend (Uri, Long, Long) -> List<AcentoAutomix>,
    private val medirInicio: suspend (Uri, Boolean, Boolean, Long?) -> InicioAutomix?,
    /** Un compás de una canción listo para sonar encima de otra (ver [AnalisisColaAutomix.tejerCompas]). */
    private val tejer: suspend (Uri, LazoDj, Double, Uri, Long, Boolean) -> PcmDj?,
    private val auxiliar: () -> ExoPlayer,
    private val etiquetas: (String) -> List<String>,
    private val recortarGraves: (ExoPlayer, Float) -> Unit,
    private val seguirGuion: (ExoPlayer, GuionDj?) -> Unit,
    private val volumenBase: (ExoPlayer) -> Float,
    private val atenuacionPista: (String) -> Float,
    private val aplicarVolumen: (ExoPlayer, Float) -> Unit,
    /** El último dato: la pasaste tú, no se acabó. */
    private val entregar: (ExoPlayer, ExoPlayer, Long, Boolean) -> Unit,
    /** Que se mida dónde caen los golpes de la que suena. false = todavía no se puede. */
    private val oirRitmo: suspend (MediaItem, Long) -> Boolean,
    private val salidaActual: (ExoPlayer) -> SalidaAutomix?,
) {
    private companion object {
        const val PREPARAR_LOCAL_MS = 17_000L
        const val LIMITE_CACHE_MS = 12_000L
        /** Alcanza para analizar, salir hasta [PuntosDj.CORTE_FINAL_MS] antes y preparar la siguiente. */
        const val ANTICIPO_ANALISIS_MS = 120_000L
        const val PREPARACION_MIN_MS = 2_000L
        const val MARGEN_REPOSICION_MS = 1_200L
        const val MARGEN_MS = 160L
        /** Lo más tarde que puede entrar la nueva respecto a su plan. */
        const val MAX_TARDE_MS = 1_200L
        /** Cuánto antes del guion se prepara la siguiente. */
        const val PREPARAR_DJ_MS = 12_000L
        const val PREPARAR_DJ_REMOTA_MS = 20_000L
        /** El audio se procesa hasta un segundo antes de oírse. */
        const val ADELANTO_AUDIO_MS = 1_500L
        /** Lo mínimo entre que la nueva ya está lista y que arranca. */
        const val ARRANQUE_SALTO_MS = 160L
        /** Lo más que se espera a que la nueva cargue. Pasado eso se cambia como siempre: pediste otra canción. */
        const val ESPERA_SALTO_MS = 1_800L
        const val ESPERA_SALTO_REMOTA_MS = 3_500L
        /** Dos toques así de seguidos son para buscar una canción, no para mezclar cada una que pasa. */
        const val TOQUES_SEGUIDOS_MS = 1_500L
        /** Con lo que ya lleva sonando, lo más seguro es que te quedes un rato: se va midiendo por si la pasas. */
        const val ADELANTAR_DESDE_MS = 4_000L
    }

    /** Pediste la siguiente. [planear] acomoda la mezcla a lo más pronto que ya se pueda; de dónde entra la nueva no cambia. */
    private class Salto(val pedidoMs: Long, val planear: (desdeMs: Long) -> PlanDj?)

    private class Cruce(
        val saliente: ExoPlayer,
        var cola: Timeline,
        var actual: Int,
        var siguiente: Int,
        var aleatorio: Boolean,
        var repetir: Int,
        var fin: Long,
        val visual: VistaCruce,
        val remota: Boolean,
        var djActivo: Boolean,
        val analizarArmonia: Boolean,
        var armonia: ArmoniaAutomix? = null,
        var fundido: FundidoAutomix = FundidoAutomix.base,
        /** La mezcla de DJ ya decidida. Mientras exista, manda sobre [fundido] y todo lo que lo afina. */
        var plan: PlanDj? = null,
        var finSinPlan: Long = 0L,
        var guionPuesto: Boolean = false,
        /** Los compases que se repiten: el de la nueva antes de llegar y el de la que sale cuando se acaba. */
        var sonidos: SonidosDj = SonidosDj(),
        /** Ya se oye el compás de la nueva, aunque ella no haya arrancado. */
        var presentando: Boolean = false,
        var corrector: CorrectorDj? = null,
        /** La nueva ya se oye de verdad. Su posición no basta: la app la calcula con el reloj aunque no haya arrancado. */
        var sono: Boolean = false,
        var arranqueMs: Long = 0L,
        var revisadaMs: Long = 0L,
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
        /** No es el final de la canción: la pasaste tú. */
        val salto: Salto? = null,
    ) {
        /** Ya pediste la siguiente y todavía no empieza a sonar. */
        val esperando get() = salto != null && inicio == null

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

    private val usarArmonia get() = EstadoAutomix.mezclaDj.value &&
        EstadoAutomix.alinear.value && EstadoAutomix.armonia.value

    private val usarFrases get() = EstadoAutomix.alinear.value && EstadoAutomix.frases.value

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
            // Ya se intentó con esta y no hay nada que mezclar: no hay por qué revisar a cada rato hasta que acabe.
            if (intento === player.currentTimeline && indiceIntentado == player.currentMediaItemIndex) return 500L
            if (player.nextMediaItemIndex == C.INDEX_UNSET || player.repeatMode == Player.REPEAT_MODE_ONE) return 500L
            return esperaLejana(duracion - player.currentPosition - ANTICIPO_ANALISIS_MS, 40L)
        }
        // Con plan, el sonido va por su cuenta dentro del audio: aquí solo se vigila el ritmo y el final.
        if (c.inicio != null || c.saliente !== player) return if (c.plan != null && c.corrector?.midiendo != true) 80L else 40L
        if (c.entrante == null) return esperaLejana((c.plan?.let { preparaDesde(c, it) } ?: (c.fin - 30_000L)) - player.currentPosition, 40L)
        if (c.esperando && c.plan == null) return 40L
        c.plan?.let { p ->
            return esperaFina((if (c.presentando) p.arranqueMs else p.inicioMs) - anticipo(c) - player.currentPosition)
        }
        val objetivo = anticipada(c, player.currentPosition)?.inicioMs
            ?: c.frase?.inicioMs?.takeIf { usarFrases }
            ?: c.inicioAlPulso?.takeIf { EstadoAutomix.alinear.value } ?: (c.fin - c.fundido.duracionMs)
        return esperaFina(objetivo - anticipo(c) - player.currentPosition)
    }

    /** Lejos de la entrada basta con dos vueltas por segundo; el reloj fino es para los últimos segundos. */
    private fun esperaFina(restanteMs: Long) =
        if (restanteMs > 3_000L) minOf(500L, restanteMs - 2_500L) else esperaParaEntradaAutomix(restanteMs)

    fun avanzar(player: ExoPlayer, disponible: Boolean): Boolean {
        if (!disponible) {
            dejar("Automix se desactivó o cedió el control de reproducción")
            return false
        }
        cruce?.let { c ->
            if (!c.vigente(player)) dejar("Cambió la cola o la reproducción")
            else if (c.entrante?.playerError != null) dejar("Falló el reproductor de entrada")
            else if (c.inicio == null && c.analisis?.isCompleted == true &&
                (c.djActivo != EstadoAutomix.mezclaDj.value || c.analizarArmonia != usarArmonia) &&
                c.fin - player.currentPosition > 30_000L) {
                // Hay margen para volver a planificar sin interrumpir un cruce en curso.
                c.informe = null
                reiniciar()
            }
        }
        if (cruce == null) adelantarSalto(player)
        val c = cruce ?: analizar(player) ?: return false
        c.plan?.let { return mezclar(c, it, player) }
        c.salto?.let { return esperarEntrada(c, it, player) }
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
            if (c.perfil == null || posicion >= plan - anticipo(c)) {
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
            val intenso = EstadoAutomix.mezclaDj.value && EstadoAutomix.intenso.value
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
                terminar(c, resultado, posicion, escuchado)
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

    private fun terminar(c: Cruce, resultado: String, posicion: Long, escuchado: Long) {
        val entrante = c.entrante ?: return
        registrar(c, resultado, posicion)
        cruce = null
        val finalVisual = (EstadoAutomix.vista.value?.takeIf { it.entrante == c.visual.entrante } ?: c.visual).copy(mezcla = 1f)
        EstadoAutomix.mostrar(finalVisual)
        entregar(c.saliente, entrante, escuchado, c.salto != null)
        scope.launch {
            kotlinx.coroutines.delay(700)
            if (EstadoAutomix.vista.value === finalVisual) EstadoAutomix.mostrar(null)
        }
    }

    private fun preparaDesde(c: Cruce, p: PlanDj) =
        p.inicioMs - if (c.remota) PREPARAR_DJ_REMOTA_MS else PREPARAR_DJ_MS

    /** La nueva queda en su punto, con su velocidad y sin graves desde la primera muestra. */
    private fun acomodarEntrante(c: Cruce, p: PlanDj) {
        val entrante = c.entrante ?: return
        seguirGuion(entrante, guionDe(c, p, entra = true))
        entrante.setPlaybackSpeed(p.velocidadB.toFloat())
        // Lo que ya se hubiera procesado salió con el sonido de antes: se vuelve a cargar.
        entrante.seekTo(p.arranqueB)
    }

    /** Los trucos de las últimas mezclas: uno que se repite deja de emocionar. */
    private val usados = ArrayDeque<TrucoDj>()

    private fun decidir(a: FinalAutomix, b: InicioAutomix, duracion: Long, afinidad: AfinidadAutomix, estilosA: Set<String>, estilosB: Set<String>): EleccionDj.Decision? {
        val ra = a.rejilla ?: return null
        val rb = b.rejilla ?: return null
        val sale = a.comoLado(duracion)
        val entra = b.comoLado()
        while (usados.size > 4) usados.removeFirst()
        return EleccionDj.elegir(
            EleccionDj.parecido(sale, entra, estilosA, estilosB, ra.compas, rb.compas), afinidad,
            tempo = kotlin.math.abs(rb.pulso.periodoMs / ra.pulso.periodoMs - 1), confianza = minOf(ra.pulso.confianza, rb.pulso.confianza),
            sube = if (sale.fuerzaDb == null || entra.fuerzaDb == null) null else entra.fuerzaDb - sale.fuerzaDb, recientes = usados,
        )
    }

    /** Todos los pedazos que pide [p], o null si alguno no se pudo: a medias no se hace. Lee y calcula: en otro hilo. */
    private suspend fun tejerTodo(p: PlanDj, saliente: Uri, entrante: Uri): SonidosDj? {
        val compas = p.periodoMs * LazosDj.TIEMPOS
        val nueva = p.lazoB?.let { tejer(entrante, it, compas, saliente, p.inicioMs, false) ?: return null }
        val abierta = p.truco != TrucoDj.CORTA
        val lazo = p.lazoA
        return SonidosDj(
            nueva = if (abierta && nueva != null) TejedorDj.abrir(nueva, (p.retrasoMs / p.periodoMs).roundToInt()) else nueva, abierta = abierta,
            sigue = lazo?.let { if (p.sigueEnB) tejer(saliente, it, compas * p.velocidadB, entrante, p.cambioB, false) else tejer(saliente, it, compas, saliente, p.inicioMs, false) } ?: if (lazo != null) return null else null,
            subida = if (p.truco == TrucoDj.SUBIDA && lazo != null) TejedorDj.subir(tejer(saliente, lazo, compas, saliente, p.inicioMs, true) ?: return null) else null,
        )
    }

    private fun guionDe(c: Cruce, p: PlanDj, entra: Boolean): GuionDj {
        val entrante = c.entrante
        // Cada canción trae su ajuste de volumen por fuera del audio; el compás prestado tiene que llegar ya con el suyo.
        fun nivel(suyo: ExoPlayer, donde: ExoPlayer) = (volumenBase(suyo) / volumenBase(donde).coerceAtLeast(0.05f)).coerceIn(0.25f, 4f)
        val ajuste = if (entrante == null) 1f else if (entra) nivel(c.saliente, entrante) else nivel(entrante, c.saliente)
        return GuionDj(p, entra, p.capas(entra, c.sonidos, ajuste))
    }

    /** La nueva ya quedó sola, pero encima todavía suena el compás de la anterior: su guion se queda hasta que termine. */
    private var cola: Pair<ExoPlayer, Job>? = null

    private fun dejarCola(entrante: ExoPlayer, p: PlanDj) {
        val cancion = entrante.currentMediaItem?.mediaId
        val termina = p.enB(p.finMs.toDouble()) + 400
        cola = entrante to scope.launch {
            while (entrante.currentMediaItem?.mediaId == cancion && entrante.currentPosition < termina) kotlinx.coroutines.delay(400)
            cola = null
            seguirGuion(entrante, null)
        }
    }

    /** Adelantaste o saltaste: el compás era para ese lugar de la canción. */
    fun soltarCola() {
        val (motor, espera) = cola ?: return
        cola = null
        espera.cancel()
        seguirGuion(motor, null)
    }

    /** No se pudo como se pensó. Queda el cruce sencillo, desde la velocidad y el sonido originales. */
    private fun soltarPlan(c: Cruce, motivo: String) {
        if (c.salto != null) {
            pasarYa(c, motivo)
            return
        }
        c.plan = null
        c.guionPuesto = false
        if (c.presentando) EstadoAutomix.mostrar(null)
        c.presentando = false
        c.fin = c.finSinPlan
        c.fundido = FundidoAutomix.base.copy(motivo = motivo)
        c.informe = c.informe?.copy(mezclaDj = null, motivoRitmo = motivo)
        seguirGuion(c.saliente, null)
        c.entrante?.let {
            seguirGuion(it, null)
            it.setPlaybackSpeed(1f)
            it.seekTo(c.posicionEntradaMs)
        }
    }

    /** La mezcla de DJ: aquí se decide cuándo arranca y se cuida el ritmo; el sonido va dentro del audio ([GuionDj]). */
    private fun mezclar(c: Cruce, p: PlanDj, player: ExoPlayer): Boolean {
        val posicion = player.currentPosition
        if (c.entrante == null && posicion < preparaDesde(c, p)) return false
        val entrante = c.entrante ?: prepararEntrante(c).also { acomodarEntrante(c, p) }
        if (c.inicio == null) {
            if (c.presentando) EstadoAutomix.reloj = RelojCruce(posicion, android.os.SystemClock.elapsedRealtime(), player.isPlaying)
            if (!player.isPlaying) return false
            val lista = listaParaElCruce(c, p.duracionMs)
            val primero = p.inicioMs
            // La que sale solo se toca cuando la nueva ya está lista: adelgazarla sin nadie detrás sería un hueco.
            if (!c.guionPuesto && lista && posicion >= primero - ADELANTO_AUDIO_MS) {
                c.guionPuesto = true
                seguirGuion(player, guionDe(c, p, entra = false))
            }
            if (!c.guionPuesto && posicion > primero - ADELANTO_AUDIO_MS / 3) {
                soltarPlan(c, "La siguiente no estuvo lista para mezclar")
                return false
            }
            if (p.retrasoMs > 0 && !c.presentando && posicion >= p.inicioMs) {
                // Para el oído la mezcla ya empezó: la pantalla también.
                c.presentando = true
                EstadoAutomix.reloj = RelojCruce(posicion, android.os.SystemClock.elapsedRealtime(), true)
                EstadoAutomix.mostrar(c.visual.copy(plan = p, duracionMs = entrante.duration.coerceAtLeast(0L)))
            }
            if (c.perfil == null || posicion >= p.arranqueMs - anticipo(c)) {
                c.perfil = salidaActual(player)?.let { PerfilAutomix(c.remota, it) }
            }
            val adelanto = anticipo(c)
            if (posicion < p.arranqueMs - adelanto) return false
            val tarde = posicion - p.arranqueMs
            if (!lista || tarde > MAX_TARDE_MS) {
                soltarPlan(c, "La siguiente no estuvo lista para mezclar")
                return false
            }
            if (p.pase == PaseDj.MEZCLA && tarde > 120) {
                // La app se trabó justo aquí. Entrar corrida sería tropezar: se recorre todo a un tiempo que sí se alcance.
                val nuevo = if (p.truco == TrucoDj.SUBIDA) p.alGolpe() else p.corrida(kotlin.math.ceil((tarde + 80) / p.periodoMs).toInt())
                if (nuevo == p || !nuevo.cabe(c.finSinPlan)) {
                    soltarPlan(c, "La siguiente no estuvo lista para mezclar")
                    return false
                }
                c.plan = nuevo
                c.fin = nuevo.entregaMs
                seguirGuion(player, guionDe(c, nuevo, entra = false))
                if (p.truco == TrucoDj.SUBIDA) acomodarEntrante(c, nuevo) else seguirGuion(entrante, guionDe(c, nuevo, entra = true))
                return false
            }
            c.inicio = p.inicioMs
            c.analisis?.cancel()
            c.informe = c.informe?.copy(planMs = p.arranqueMs, perfil = c.perfil, anticipoMs = adelanto,
                compensar = EstadoAutomix.compensar.value, velocidadEntrada = p.velocidadB)
            aplicarVolumen(entrante, 1f)
            if (c.informe != null) observarInicioAudio(c, entrante, posicion)
            c.arranqueMs = android.os.SystemClock.elapsedRealtime()
            entrante.play()
        }
        val ahora = android.os.SystemClock.elapsedRealtime()
        if (c.revisadaMs > 0 && player.isPlaying) {
            c.informe = c.informe?.let { it.copy(huecoMs = maxOf(it.huecoMs, ahora - c.revisadaMs)) }
        }
        c.revisadaMs = if (player.isPlaying) ahora else 0L
        sincronizarPausa()
        if (!c.sono && !c.interrumpido && c.informe != null && player.isPlaying && posicion < p.cambioMs && ahora - c.arranqueMs > 2_500) {
            // Mejor que la que suena siga completa a que se vaya apagando sin nadie detrás.
            dejar("La siguiente no empezó a sonar a tiempo")
            return false
        }
        if (entrante.playbackState != Player.STATE_READY) {
            dejar("La entrada perdió el búfer durante el cruce")
            return false
        }
        if (player.isPlaying && posicion >= c.fin - MARGEN_MS) {
            seguirGuion(player, null)
            if (!p.sigueEnB) seguirGuion(entrante, null)
            if (!p.alSaltar) usados += p.truco
            terminar(c, "${p.pase.nombre} · completada", posicion, entrante.currentPosition - p.arranqueB)
            if (p.sigueEnB) dejarCola(entrante, p)
            regresarTempo(entrante)
            return true
        }
        if (p.pase == PaseDj.MEZCLA) {
            if (!player.isPlaying || !entrante.isPlaying) c.corrector = null
            else {
                val corrector = c.corrector ?: CorrectorDj(p).also { c.corrector = it }
                corrector.revisar(android.os.SystemClock.elapsedRealtime(), posicion, entrante.currentPosition)
                    ?.let { entrante.setPlaybackSpeed(it.toFloat()) }
                if (corrector.errorMs != null) c.informe = c.informe?.copy(
                    desfaseMs = corrector.primeroMs?.roundToInt(), desfaseFinalMs = corrector.errorMs?.roundToInt())
            }
        }
        // Quién suena más lo decide el guion, dentro del audio. Aquí solo se cuida el volumen de cada canción.
        aplicarVolumen(player, 1f)
        aplicarVolumen(entrante, 1f)
        EstadoAutomix.reloj = RelojCruce(posicion, android.os.SystemClock.elapsedRealtime(), player.isPlaying)
        if (EstadoAutomix.vista.value?.plan !== p) {
            EstadoAutomix.mostrar(c.visual.copy(plan = p, duracionMs = entrante.duration.coerceAtLeast(0L)))
        }
        return true
    }

    /**
     * Después del golpe ya ves la nueva. Si ahí adelantas, saltas o mueves la cola, es sobre ella: se entrega de una vez
     * para que la orden no le llegue a la que se está yendo.
     */
    fun entregarSiYaManda() {
        val c = cruce ?: return
        val p = c.plan ?: return
        val entrante = c.entrante ?: return
        if (c.inicio == null || c.saliente.currentPosition < p.cambioMs || entrante.playbackState != Player.STATE_READY) return
        entregarYa(c, p, entrante)
    }

    private fun entregarYa(c: Cruce, p: PlanDj, entrante: ExoPlayer) {
        val posicion = c.saliente.currentPosition
        seguirGuion(c.saliente, null)
        seguirGuion(entrante, null)
        aplicarVolumen(entrante, 1f)
        terminar(c, "${p.pase.nombre} · entregada antes por ti", posicion, entrante.currentPosition - p.arranqueB)
        regresarTempo(entrante)
    }

    /** Ya sola, la nueva vuelve poco a poco a su velocidad. */
    private fun regresarTempo(motor: ExoPlayer) {
        val desde = motor.playbackParameters.speed
        if (desde == 1f) return
        val cancion = motor.currentMediaItem?.mediaId
        val pendientes = ArrayDeque(regresoDeTempo(desde.toDouble()))
        val puestas = mutableSetOf(desde)
        scope.launch {
            while (pendientes.isNotEmpty()) {
                kotlinx.coroutines.delay(1_200)
                val ahora = motor.playbackParameters.speed
                // Alguien movió la velocidad (p. ej. dejar presionado para 2×). Se espera a que la suelte; si eligió otra
                // para quedarse, se respeta.
                if (ahora !in puestas) {
                    if (motor.currentMediaItem?.mediaId != cancion) return@launch
                    continue
                }
                val otra = motor.currentMediaItem?.mediaId != cancion
                val v = if (otra) 1f else pendientes.removeFirst()
                puestas += v
                motor.setPlaybackSpeed(v)
                if (otra) return@launch
            }
        }
    }

    private fun restaurarMezcla(c: Cruce) {
        if (c.plan != null || c.salto != null) {
            c.entrante?.setPlaybackSpeed(1f)
            seguirGuion(c.saliente, null)
            c.entrante?.let { seguirGuion(it, null) }
        }
        if (c.velocidadInicial != 1.0) c.entrante?.setPlaybackSpeed(1f)
        recortarGraves(c.saliente, 0f)
        c.entrante?.let { recortarGraves(it, 0f) }
    }

    fun sincronizarPausa() {
        val c = cruce ?: return
        if (c.esperando && !c.saliente.playWhenReady) {
            // Pasaste y pausaste: lo que esperas ver ahí es la siguiente, no la de antes a medio despedir.
            scope.launch { if (cruce === c && c.esperando) pasarYa(c, "Pausaste antes de la mezcla") }
            return
        }
        val entrante = c.entrante ?: return
        if (c.inicio != null && c.plan != null) {
            EstadoAutomix.reloj = RelojCruce(c.saliente.currentPosition, android.os.SystemClock.elapsedRealtime(), c.saliente.isPlaying)
        }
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

    /**
     * Cambió la cola. Casi siempre no toca a estas dos: se agregaron parecidas al final, o el reproductor terminó de
     * leer la siguiente. Cancelar por eso cortaba la mezcla a la mitad, o repetía un análisis de varios segundos.
     */
    fun colaCambio() {
        val c = cruce
        val p = c?.saliente
        val siguiente = p?.nextMediaItemIndex ?: C.INDEX_UNSET
        if (c == null || p == null || siguiente == C.INDEX_UNSET || p.currentMediaItem?.mediaId != c.visual.saliente ||
            p.getMediaItemAt(siguiente).mediaId != c.visual.entrante || (p.repeatMode == Player.REPEAT_MODE_ONE && c.salto == null) ||
            p.currentMediaItemIndex == siguiente) {
            if (c?.salto != null && p?.currentMediaItem?.mediaId == c.visual.saliente) dejar("Cambió la cola")
            reiniciar()
            return
        }
        c.cola = p.currentTimeline
        c.actual = p.currentMediaItemIndex
        c.siguiente = siguiente
        c.aleatorio = p.shuffleModeEnabled
        c.repetir = p.repeatMode
        intento = c.cola
        indiceIntentado = c.actual
        c.entrante?.let { igualarCola(c, it) }
    }

    /** La cola de la nueva queda como la de la que suena, sin tocar la canción que ya tiene cargada. */
    private fun igualarCola(c: Cruce, entrante: ExoPlayer) {
        val p = c.saliente
        val items = List(p.mediaItemCount) { p.getMediaItemAt(it) }
        val iguales = entrante.mediaItemCount == items.size && items.indices.all { entrante.getMediaItemAt(it).mediaId == items[it].mediaId }
        if (!iguales) {
            val i = entrante.currentMediaItemIndex
            if (i + 1 < entrante.mediaItemCount) entrante.removeMediaItems(i + 1, entrante.mediaItemCount)
            if (i > 0) entrante.removeMediaItems(0, i)
            entrante.addMediaItems(items.drop(c.siguiente + 1))
            entrante.addMediaItems(0, items.take(c.siguiente))
        }
        entrante.setShuffleOrder(ordenDe(c.cola))
        entrante.shuffleModeEnabled = p.shuffleModeEnabled
        entrante.repeatMode = p.repeatMode
    }

    private fun ordenDe(cola: Timeline): DefaultShuffleOrder {
        val orden = IntArray(cola.windowCount)
        var indice = cola.getFirstWindowIndex(true)
        for (i in orden.indices) {
            orden[i] = indice
            indice = cola.getNextWindowIndex(indice, Player.REPEAT_MODE_OFF, true)
        }
        return DefaultShuffleOrder(orden, System.currentTimeMillis())
    }

    private fun observarInicioAudio(c: Cruce, entrante: ExoPlayer, posicion: Long) {
        val horaOrden = System.currentTimeMillis()
        val relojOrden = android.os.SystemClock.elapsedRealtime()
        c.informe = c.informe?.copy(ordenMs = posicion)
        val observador = object : AnalyticsListener {
            override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
                if (cruce !== c || c.observadorAudio !== this) return
                c.sono = true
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
        // Mejor lo que de verdad quedaron corridas, que es lo que se quiere quitar; si no se midió, el reloj de Media3.
        val corridas = c.corrector?.primeroMs?.let { -it.roundToInt().toLong() + (informe.planMs ?: 0L) - (informe.ordenMs ?: 0L) }
        val demora = if (informe.ordenMs == null) null else corridas ?: audio?.let { it - informe.ordenMs }
        val calibracion = when {
            finMs == null -> null
            c.interrumpido -> "Medición descartada por pausa"
            perfil == null -> "Salida desconocida · sin calibrar"
            demora == null -> "Sin medición válida"
            salidaActual(c.saliente) != perfil.salida || c.entrante?.let(salidaActual) != perfil.salida ->
                "Medición descartada por cambio de salida"
            else -> latencia.registrar(perfil, demora)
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
        // También en el Foster normal, aunque ahí no se vea: de aquí sale la compensación del retraso de cada salida.
        val informe = InformeAutomix(
            pareja = ParejaAutomix(saliente.mediaId, entrante.mediaId),
            titulos = "${saliente.mediaMetadata.title ?: saliente.mediaId} → ${entrante.mediaMetadata.title ?: entrante.mediaId}",
            alineacionActiva = EstadoAutomix.alinear.value,
            djActivo = EstadoAutomix.mezclaDj.value,
            frasesActivas = usarFrases,
            compensar = EstadoAutomix.compensar.value,
            fuentes = "${salida.nombre} → ${entradaPrevista.nombre}",
            bloqueoFuente = bloqueo,
            resultado = "Cambio natural",
        )
        if (uri == null || recurso == null || bloqueo != null) {
            EstadoAutomix.historial.registrar(informe)
            return null
        }
        val visual = VistaCruce(saliente.mediaId, entrante.mediaId, recurso,
            entrante.mediaMetadata.title?.toString().orEmpty(), entrante.mediaMetadata.artist?.toString().orEmpty())
        val c = Cruce(player, cola, actual, siguiente, player.shuffleModeEnabled, player.repeatMode, duracion, visual, remota,
            EstadoAutomix.mezclaDj.value, usarArmonia)
        c.informe = informe.copy(djActivo = c.djActivo, motivoRitmo = "El cruce llegó durante el análisis del final")
        cruce = c
        // Es un extra: si algo sale mal aquí, queda el cruce de siempre. Sin esto, la falla cerraba la app con la música sonando.
        val siFalla = kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
            android.util.Log.w("Automix", "Falló el análisis", e)
            c.informe = c.informe?.copy(motivoRitmo = "Falló el análisis · ${e.javaClass.simpleName}: ${e.message?.lineSequence()?.firstOrNull().orEmpty()}")
        }
        c.analisis = scope.launch(siFalla) {
            val conPlan = c.djActivo && EstadoAutomix.alinear.value
            val extender = c.djActivo && !remota && EstadoAutomix.alinear.value && duracion - player.currentPosition >= 30_000L
            // La letra se pide primero: el compás se mide alrededor de donde cantan. Si tarda, se escucha el audio y ya.
            val vozFinal = if (conPlan) kotlinx.coroutines.withTimeoutOrNull(8_000L) { voz(saliente, duracion) }?.hastaMs else null
            val vozInicio = if (conPlan) kotlinx.coroutines.withTimeoutOrNull(8_000L) { voz(entrante, 0L) }?.desdeMs else null
            if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
            suspend fun oirFinal(): FinalAutomix {
                // Por dónde va se pregunta antes de cambiar de hilo: el reproductor solo contesta en el principal.
                val vozUtil = vozFinal?.takeIf { it > player.currentPosition + 20_000L }
                return withContext(Dispatchers.IO) { medirFinal(uri, duracion, conPlan, c.analizarArmonia, vozUtil) }
            }
            var resultado = oirFinal()
            // Una canción de internet termina de bajarse cuando ya casi le toca acabar.
            while (resultado.fallo == AnalisisColaAutomix.SIN_GUARDAR && duracion - player.currentPosition > 30_000L) {
                kotlinx.coroutines.delay(2_000L)
                if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
                if (player.isPlaying) resultado = oirFinal()
            }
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
            var lectura = withContext(Dispatchers.IO) { medirInicio(recurso, conPlan, c.analizarArmonia, vozInicio) }
            while (lectura == null && c.fin - player.currentPosition > LIMITE_CACHE_MS) {
                kotlinx.coroutines.delay(1_000L)
                if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
                if (player.isPlaying) lectura = withContext(Dispatchers.IO) { medirInicio(recurso, conPlan, c.analizarArmonia, vozInicio) }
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
            c.djActivo = EstadoAutomix.mezclaDj.value
            c.armonia = if (c.analizarArmonia && usarArmonia) {
                // Si no se pudo aplicar el recorte, la tonalidad medida corresponde a otro fragmento.
                ArmoniaAutomix(resultado.tono.takeIf { c.fin == (resultado.finAudibleMs ?: duracion) },
                    entrada.tono.takeIf { c.posicionEntradaMs == entrada.posicionMs })
            } else null
            val afinidad = c.armonia?.afinidad ?: AfinidadAutomix.INCIERTA
            c.informe = c.informe?.copy(djActivo = c.djActivo, armonia = c.armonia)
            // Sin haber oído el final no se sabe ni dónde acaba: queda el cruce de siempre.
            if (c.djActivo && EstadoAutomix.alinear.value && resultado.energia != null) {
                val final = resultado
                val finAudible = c.fin
                val posicionB = c.posicionEntradaMs
                val desde = player.currentPosition + if (remota) 5_000L else 3_000L
                fun planear(alargar: Boolean, truco: TrucoDj = TrucoDj.CORTA) =
                    planearDj(final.rejilla, entrada.rejilla, final.energia, entrada.energia, finAudible, posicionB, desde,
                        afinidad, final.puntoMs, entrada.puntoMs, alargar, truco)
                fun estilos(item: MediaItem) = etiquetas(item.mediaMetadata.artist?.toString().orEmpty()).toSet()
                val alargar = EstadoAutomix.alargar.value
                val decision = if (!alargar || !EstadoAutomix.trucos.value) null
                    else decidir(final, entrada, duracion, afinidad, estilos(saliente), estilos(entrante))
                var plan = withContext(Dispatchers.Default) {
                    // El primero que quepa: el más vistoso no siempre encuentra lugar.
                    decision?.trucos.orEmpty().filter { it != TrucoDj.CORTA }.firstNotNullOfOrNull { planear(true, it) } ?: planear(alargar)
                }
                if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
                if (plan != null && (plan.retrasoMs > 0 || plan.lazoA != null)) {
                    val p = plan
                    val listos = withContext(Dispatchers.IO) { tejerTodo(p, uri, recurso) }
                    if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
                    // Sin el compás a la mano, o si ya casi toca, se mezcla con lo que las canciones dan.
                    if (listos != null) c.sonidos = listos
                    if (listos == null || p.inicioMs - player.currentPosition < ADELANTO_AUDIO_MS * 2) {
                        plan = withContext(Dispatchers.Default) { planear(false) }
                        if (cruce !== c || !c.vigente(player) || c.inicio != null) return@launch
                    }
                }
                if (plan != null) {
                    fun bpm(r: RejillaAutomix.Resultado?) = r?.pulso?.let { (60_000 / it.periodoMs).roundToInt() }
                    fun detalle(r: RejillaAutomix.Resultado?) = r?.pulso?.let {
                        "${"%.2f".format(60_000 / it.periodoMs)} BPM · confianza ${(it.confianza * 100).roundToInt()}/100"
                    } ?: "Sin ritmo claro"
                    c.plan = plan
                    c.finSinPlan = finAudible
                    c.fin = plan.entregaMs
                    c.informe = c.informe?.copy(
                        lecturaEntrada = entrada.lectura,
                        mezclaDj = "${plan.pase.nombre} · ${plan.motivo}" + decision?.let { "\nElección · ${it.porque}" }.orEmpty(),
                        bpmSalida = bpm(final.rejilla), bpmEntrada = bpm(entrada.rejilla),
                        detectorSalida = detalle(final.rejilla), detectorEntrada = detalle(entrada.rejilla),
                        duracionPrevistaMs = plan.duracionMs, motivoDuracion = plan.motivo,
                        motivoRitmo = "Relevo a los ${plan.cambioMs - plan.inicioMs} ms de entrar · sale ${(finAudible - plan.entregaMs) / 1000} s " +
                            "antes del final · entra en el segundo ${plan.arranqueB / 1000}",
                        motivoFrase = null,
                    )
                    if (c.entrante != null) acomodarEntrante(c, plan)
                    return@launch
                }
            }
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

    private fun prepararEntrante(c: Cruce, antes: (ExoPlayer) -> Unit = {}): ExoPlayer {
        val player = c.saliente
        val cola = c.cola
        val reserva = auxiliar()
        reserva.volume = 0f
        reserva.playbackParameters = player.playbackParameters
        reserva.trackSelectionParameters = player.trackSelectionParameters
        reserva.playlistMetadata = player.playlistMetadata
        reserva.repeatMode = player.repeatMode
        reserva.setMediaItems(List(player.mediaItemCount) { player.getMediaItemAt(it) }, c.siguiente, c.posicionEntradaMs)
        reserva.setShuffleOrder(ordenDe(cola))
        reserva.shuffleModeEnabled = player.shuffleModeEnabled
        antes(reserva)
        reserva.prepare()
        c.entrante = reserva
        return reserva
    }

    // ── Pasar inteligente ──

    /** Lo que se va sabiendo de la que suena y la que sigue, por si la pasas. Medirlo al tocar el botón llegaría tarde. */
    private class Adelanto(val saliente: String, val entrante: String) {
        var entrada: InicioAutomix? = null
        var trabajo: Job? = null
    }

    private var adelanto: Adelanto? = null
    private var ultimoToqueMs = Long.MIN_VALUE / 2

    private fun adelantarSalto(player: ExoPlayer) {
        if (!EstadoAutomix.pasar.value) return
        val siguiente = player.nextMediaItemIndex
        if (siguiente == C.INDEX_UNSET || !player.isPlaying || player.currentPosition < ADELANTAR_DESDE_MS) return
        val sale = player.currentMediaItem ?: return
        val entra = player.getMediaItemAt(siguiente)
        if (adelanto?.let { it.saliente == sale.mediaId && it.entrante == entra.mediaId } == true) return
        adelanto?.trabajo?.cancel()
        val a = Adelanto(sale.mediaId, entra.mediaId)
        adelanto = a
        if (sale.localConfiguration == null || bloqueoEntre(player, sale, entra) != null) return
        val uri = entra.localConfiguration?.uri ?: return
        val duracion = player.duration
        // Es un extra: si algo sale mal, al pasarla se mezcla sin compás.
        val siFalla = kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.w("Automix", "No se pudo adelantar", e) }
        a.trabajo = scope.launch(siFalla) {
            var faltaRitmo = true
            var oidas = 0
            // A medio bajar solo se alcanza a oír un pedazo: con más canción puede salir mejor, pero oírla cuesta batería.
            val tope = if (fuenteAutomix(entra.mediaId, uri.scheme, uri.host) == FuenteAutomix.YOUTUBE) 3 else 1
            fun falta() = oidas < tope && a.entrada?.let { it.completo && it.fallo == null } != true
            // Las de internet se pueden oír hasta que ya bajaron: se vuelve a intentar un par de minutos y ya.
            repeat(24) {
                if (player.isPlaying && cruce == null) {
                    if (faltaRitmo) faltaRitmo = !oirRitmo(sale, duracion)
                    if (falta()) {
                        val voz = kotlinx.coroutines.withTimeoutOrNull(8_000L) { voz(entra, 0L) }?.desdeMs
                        val armonia = usarArmonia
                        withContext(Dispatchers.IO) { medirInicio(uri, true, armonia, voz) }?.let { a.entrada = it; oidas++ }
                    }
                    if (!faltaRitmo && !falta()) return@launch
                }
                kotlinx.coroutines.delay(5_000L)
            }
        }
    }

    private fun bloqueoEntre(player: ExoPlayer, sale: MediaItem, entra: MediaItem): String? {
        fun fuente(i: MediaItem) = i.localConfiguration?.uri.let { fuenteAutomix(i.mediaId, it?.scheme, it?.host) }
        return bloqueoAutomix(fuente(sale), fuente(entra), player.isCurrentMediaItemLive || player.isCurrentMediaItemDynamic)
    }

    /**
     * Pediste la siguiente: en vez de cortar la que suena, entra mezclada. false = que se cambie como siempre (está apagado, no se
     * puede con estas dos, o la quieres ya).
     */
    fun pasar(player: ExoPlayer, disponible: Boolean): Boolean {
        val ahora = android.os.SystemClock.elapsedRealtime()
        val seguido = ahora - ultimoToqueMs < TOQUES_SEGUIDOS_MS
        ultimoToqueMs = ahora
        val previo = cruce
        if (previo?.salto != null) {
            // La que venía entrando tampoco: un toque es una canción, así que se cae directo en la que sigue de esa.
            cancelar("Volviste a pasar antes del golpe")
            player.seekToNextMediaItem()
            return false
        }
        if (!disponible || seguido) return false
        // También con el ajuste apagado: la nueva ya se está oyendo, y volver a empezarla suena a que se regresó.
        if (previo != null && previo.inicio != null) {
            // La mezcla del final ya va: la siguiente ya se oye, solo falta que se quede sola.
            val p = previo.plan ?: return false
            val entrante = previo.entrante ?: return false
            if (!previo.sono || entrante.playbackState != Player.STATE_READY) return false
            entregarYa(previo, p, entrante)
            return true
        }
        if (!EstadoAutomix.pasar.value) return false
        if (previo != null && !previo.vigente(player)) cancelar("Cambió la cola o la reproducción")
        val c = empezarSalto(player, ahora, cruce) ?: return false
        // Si algo se atora (se fue la señal, el celular no alcanza), la canción cambia de todos modos.
        scope.launch {
            kotlinx.coroutines.delay(limiteDeEspera(c) + 1_500L)
            if (cruce === c && c.esperando) pasarYa(c, "La siguiente no estuvo lista a tiempo")
        }
        return true
    }

    private fun limiteDeEspera(c: Cruce) = if (c.remota) ESPERA_SALTO_REMOTA_MS else ESPERA_SALTO_MS

    private fun empezarSalto(player: ExoPlayer, ahora: Long, previo: Cruce?): Cruce? {
        val siguiente = player.nextMediaItemIndex
        val duracion = player.duration
        if (!player.isPlaying || player.playbackParameters.speed != 1f || player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO) ||
            siguiente == C.INDEX_UNSET || siguiente == player.currentMediaItemIndex || duracion <= 0) return null
        val sale = player.currentMediaItem ?: return null
        val entra = player.getMediaItemAt(siguiente)
        val uriA = sale.localConfiguration?.uri ?: return null
        val uriB = entra.localConfiguration?.uri ?: return null
        if (bloqueoEntre(player, sale, entra) != null) return null

        val posicion = player.currentPosition
        val entrada = adelanto?.takeIf { it.saliente == sale.mediaId && it.entrante == entra.mediaId }?.entrada
        val desdeB = entrada?.posicionMs ?: 0L
        val suena = entrada?.energia?.let { PuntosDj.audible(it, desdeB) }?.coerceAtMost(desdeB + PuntosDj.CORTE_INICIO_MS) ?: desdeB
        val punto = entrada?.puntoMs ?: entrada?.energia?.tramoSuaveMs(desdeB, entrada = true)?.let { desdeB + it }
        val conRitmo = EstadoAutomix.alinear.value
        val ritmoA = if (conRitmo) RitmoDeCancion.de(FichasDj.de(uriA.toString()))?.pulso(posicion.toDouble(), posicion + 10_000.0) else null
        val ritmoB = if (!conRitmo) null else entrada?.rejilla?.pulso?.takeIf { it.confianza >= CONFIANZA_DJ }?.let { SaltoDj.Pulso(it.referenciaMs, it.periodoMs) }
            ?: RitmoDeCancion.de(FichasDj.de(uriB.toString()))?.pulso(suena.toDouble(), suena + 10_000.0)
        val salto = Salto(ahora) { desde -> SaltoDj.planear(posicion, desde, duracion, ritmoA, ritmoB, suena, punto) }
        val provisional = salto.planear(posicion + ARRANQUE_SALTO_MS) ?: return null

        val visual = VistaCruce(sale.mediaId, entra.mediaId, uriB, entra.mediaMetadata.title?.toString().orEmpty(), entra.mediaMetadata.artist?.toString().orEmpty())
        val c = Cruce(player, player.currentTimeline, player.currentMediaItemIndex, siguiente, player.shuffleModeEnabled, player.repeatMode, duracion, visual,
            remota = fuenteAutomix(entra.mediaId, uriB.scheme, uriB.host) == FuenteAutomix.YOUTUBE, djActivo = true, analizarArmonia = false, salto = salto)
        c.posicionEntradaMs = provisional.arranqueB
        c.finSinPlan = duracion
        fun bpm(p: SaltoDj.Pulso?) = p?.let { (60_000 / it.periodoMs).roundToInt() }
        c.informe = InformeAutomix(
            pareja = ParejaAutomix(sale.mediaId, entra.mediaId),
            titulos = "${sale.mediaMetadata.title ?: sale.mediaId} → ${entra.mediaMetadata.title ?: entra.mediaId}",
            alineacionActiva = conRitmo, djActivo = true, compensar = EstadoAutomix.compensar.value, resultado = "Pasar inteligente",
            mezclaDj = provisional.motivo, bpmSalida = bpm(ritmoA), bpmEntrada = bpm(ritmoB),
        )
        // Lo que se hubiera pensado para el final de la canción ya no va; la siguiente, si ya estaba cargada, sí.
        val cargada = previo?.entrante?.takeIf { previo.visual.entrante == entra.mediaId && it.playerError == null }
        if (previo != null) {
            dejarDeObservar(previo)
            previo.analisis?.cancel()
            seguirGuion(player, null)
        }
        cruce = c
        intento = c.cola
        indiceIntentado = c.actual
        if (cargada != null) {
            c.entrante = cargada
            acomodarEntrante(c, provisional)
        } else prepararEntrante(c) { motor ->
            // Antes de cargar: así lo primero que se procesa ya sale con su velocidad y sin graves.
            c.entrante = motor
            seguirGuion(motor, guionDe(c, provisional, entra = true))
            motor.setPlaybackSpeed(provisional.velocidadB.toFloat())
        }
        // La pantalla responde al dedo, no a la carga.
        EstadoAutomix.reloj = RelojCruce(posicion, ahora, true)
        EstadoAutomix.mostrar(visual.copy(plan = provisional.enEspera()))
        return c
    }

    /** La nueva se está cargando y la que suena sigue como si nada. En cuanto esté, se fija el golpe. */
    private fun esperarEntrada(c: Cruce, salto: Salto, player: ExoPlayer): Boolean {
        val posicion = player.currentPosition
        val ahora = android.os.SystemClock.elapsedRealtime()
        EstadoAutomix.reloj = RelojCruce(posicion, ahora, player.isPlaying)
        if (c.perfil == null) c.perfil = salidaActual(player)?.let { PerfilAutomix(c.remota, it) }
        val plan = salto.planear(posicion + ARRANQUE_SALTO_MS + anticipo(c))
        if (plan == null || ahora - salto.pedidoMs > limiteDeEspera(c)) {
            pasarYa(c, if (plan == null) "Ya no quedaba canción para mezclar" else "La siguiente no estuvo lista a tiempo")
            return false
        }
        if (!listaParaElCruce(c, plan.duracionMs)) return true
        c.plan = plan
        c.fin = plan.entregaMs
        c.guionPuesto = true
        seguirGuion(player, guionDe(c, plan, entra = false))
        c.entrante?.let { seguirGuion(it, guionDe(c, plan, entra = true)) }
        c.informe = c.informe?.copy(mezclaDj = plan.motivo, duracionPrevistaMs = plan.duracionMs, motivoDuracion = plan.motivo,
            motivoRitmo = "Pasaste en ${plan.toqueMs} ms · arranca ${plan.inicioMs - (plan.toqueMs ?: 0L)} ms después · golpe a los ${plan.cambioMs - (plan.toqueMs ?: 0L)} ms")
        EstadoAutomix.mostrar(c.visual.copy(plan = plan, duracionMs = c.entrante?.duration?.coerceAtLeast(0L) ?: 0L))
        return mezclar(c, plan, player)
    }

    /** No se pudo mezclar, pero la siguiente ya la pediste. */
    private fun pasarYa(c: Cruce, motivo: String) {
        cancelar(motivo)
        val p = c.saliente
        if (p.currentMediaItem?.mediaId != c.visual.saliente) return
        p.seekToNextMediaItem()
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
    }

    /** La que suena tronó. Se cambia un instante después: quien atiende la falla tiene que verla todavía en la canción que falló. */
    fun fallo() {
        val c = cruce ?: return
        cancelar("Falló la que sonaba")
        if (c.salto != null) scope.launch { pasarYa(c, "Falló la que sonaba") }
    }

    /** Se acabó este cruce. Si lo pediste tú, la canción cambia aunque no haya mezcla. */
    private fun dejar(motivo: String) {
        val c = cruce ?: return
        if (c.salto != null) pasarYa(c, motivo) else cancelar(motivo)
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
