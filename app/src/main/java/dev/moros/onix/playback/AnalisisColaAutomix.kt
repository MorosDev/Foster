package dev.moros.onix.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.sqrt

internal data class FinalAutomix(val finAudibleMs: Long?, val ritmo: LecturaPulso?, val fallo: String? = null, val energia: EnergiaAutomix? = null, val lectura: String? = null, val tono: TonalidadAutomix? = null, val rejilla: RejillaAutomix.Resultado? = null,
    /** Ver [PuntosDj]. */
    val puntoMs: Long? = null,
    /** Cómo suena antes de salir. */
    val timbre: FloatArray? = null)
internal data class InicioAutomix(val posicionMs: Long, val ritmo: LecturaPulso?, val fallo: String? = null, val energia: EnergiaAutomix? = null, val lectura: String? = null, val tono: TonalidadAutomix? = null, val rejilla: RejillaAutomix.Resultado? = null,
    /** Ver [PuntosDj]. */
    val puntoMs: Long? = null,
    /** Se leyó toda la ventana, no solo lo que ya había bajado. */
    val completo: Boolean = true,
    /** Cómo suena ya empezada: con eso te quedas. */
    val timbre: FloatArray? = null)

/** Cobertura del PCM en orden de reproducción, limitada a la ventana musical solicitada. */
internal class CoberturaPcm(private val desdeUs: Long, private val hastaUs: Long) {
    private var ultimoUs = desdeUs
    var leidosUs = 0L
        private set

    fun registrar(inicioUs: Long, finUs: Long) {
        val inicio = maxOf(inicioUs, ultimoUs)
        val fin = minOf(finUs, hastaUs)
        if (fin > inicio) {
            leidosUs += fin - inicio
            ultimoUs = fin
        }
    }
}

/** Decodifica muestras locales sin tocar la cola ni ocupar los motores de reproducción. */
internal object AnalisisColaAutomix {
    /** Lo que dice [medirFinal] cuando la canción de internet todavía se está bajando: vale la pena volver a intentar. */
    const val SIN_GUARDAR = "Final aún sin guardar"

    /** La mejor rejilla entre el borde y un poco más adentro: hay finales y principios sin batería. */
    private fun rejilla(detector: DetectorPulsoAutomix, vararg tramos: LongRange): RejillaAutomix.Resultado? {
        val cerca = detector.rejilla(tramos[0])
        if (cerca != null && cerca.pulso.confianza >= 0.80) return cerca
        // Lejos del borde hay que adivinar más: solo gana si es claramente mejor.
        val lejos = tramos.drop(1).mapNotNull { detector.rejilla(it) }.maxByOrNull { it.pulso.confianza } ?: return cerca
        return if (cerca == null || lejos.pulso.confianza > cerca.pulso.confianza + 0.10) lejos else cerca
    }

    private const val FINAL_MS = 24_000L
    private const val INICIO_LOCAL_MS = 16_000L
    private const val INICIO_CACHE_MS = 10_000L
    private const val PLAZO_MS = 8_000L
    private const val ESPERA_US = 5_000L
    /** Apenas debajo de la pantalla (0) y muy por encima de segundo plano (10). */
    private const val PRIORIDAD = 4
    private const val TIMBRE_MS = 24_000L
    private const val YA_OIDA = "Ya la había analizado\n"

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun medirFinal(context: Context, uri: Uri, duracionMs: Long, ampliar: Boolean, armonia: Boolean, vozMs: Long? = null, fondo: Boolean = false): FinalAutomix {
        val clave = AnalisisGuardado.clave(true, uri.toString(), armonia, vozMs)
        if (ampliar) AnalisisGuardado.final(context, clave, duracionMs)?.let {
            if (armonia) FichasDj.anotar(context, uri.toString(), sale = it.comoLado(duracionMs))
            return it.copy(lectura = YA_OIDA + it.lectura.orEmpty())
        }
        val r = leerFinal(context, uri, duracionMs, ampliar, armonia, vozMs, fondo)
        if (ampliar && r.fallo == null && r.energia != null) {
            AnalisisGuardado.guardar(context, clave, AnalisisGuardado.escribir(r, duracionMs))
            if (armonia) FichasDj.anotar(context, uri.toString(), sale = r.comoLado(duracionMs))
        }
        return r
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun leerFinal(context: Context, uri: Uri, duracionMs: Long, ampliar: Boolean, armonia: Boolean, vozMs: Long?, fondo: Boolean): FinalAutomix {
        val ventana = if (ampliar) PuntosDj.VENTANA_FINAL_MS else FINAL_MS
        // Si la letra dice hasta cuándo cantan, eso manda, y basta con leer alrededor: es la mitad del trabajo.
        val punto = vozMs?.takeIf { ampliar }?.coerceIn(duracionMs - PuntosDj.corteFinal(duracionMs), duracionMs)
        val desdeMs = ((punto?.minus(26_000L)) ?: (duracionMs - ventana)).coerceAtLeast(0L)
        val hastaMs = punto?.plus(28_000L)?.takeIf { it < duracionMs - 2_000L } ?: duracionMs
        val hastaUs = if (hastaMs < duracionMs) hastaMs * 1_000L else null
        val silencio = DetectorColaSilenciosa(duracionMs * 1_000L)
        // Mantener la primera pasada y consultar el resto solo si no hay pulso fiable.
        val pulso = DetectorPulsoAutomix((duracionMs - FINAL_MS).coerceAtLeast(0L), duracionMs)
        val muestra = Muestra(desdeMs * 1_000L, hastaMs * 1_000L, pulso, EnergiaAutomix(desdeMs, hastaMs), silencioFinal = silencio,
            apoyo = if (ampliar) DetectorPulsoAutomix(desdeMs, hastaMs) else null,
            tonal = if (armonia) DetectorTonalAutomix(desdeMs, hastaMs) else null, fondo = fondo, timbre = if (ampliar) TimbreAutomix() else null)
        val fallo = if (uri.scheme != dev.moros.onix.data.Remotas.ESQUEMA) {
            decodificar(context, uri, muestra, hastaUs)
        } else try {
            val fuente = Fuentes.cacheParaAutomix(context, uri, completo = true)
                ?: return FinalAutomix(null, null, SIN_GUARDAR, lectura = "Internet · caché incompleta")
            fuente.use { decodificar(context, uri, muestra, hastaUs, fuente = it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "No se pudo leer el final en caché"
        }
        if (fallo != null) return FinalAutomix(null, null, fallo, lectura = muestra.resumen)
        // Sin leer hasta el final no se sabe si acaba en silencio; con el punto tan lejos, tampoco hace falta.
        val finAudible = if (hastaUs == null) silencio.finAudibleMs() else null
        val fin = finAudible ?: duracionMs
        val ritmo = pulso.detectar((fin - 8_000L)..fin, final = true)
        val salida = if (!ampliar) null
            else punto?.coerceAtMost(fin) ?: PuntosDj.salida(muestra.energia, fin, duracionMs)
        val fuerte = salida ?: (fin - (muestra.energia.tramoSuaveMs(fin, entrada = false) ?: 0L))
        val tono = muestra.tonal?.estimar(salida ?: fin, entrada = false)
        return FinalAutomix(finAudible, muestra.apoyo?.recuperar(ritmo, fin, final = true) ?: ritmo,
            energia = muestra.energia, lectura = muestra.resumenMusical().orEmpty() + if (!ampliar) "" else
                "\nPunto de salida · " + (salida?.let { "${(fin - it) / 1000} s antes del final" + if (vozMs != null) " (por la letra)" else "" } ?: "llega llena al final") +
                "\nVoz al final · " + PuntosDj.perfil(muestra.energia, desdeMs, minOf(fin, hastaMs)),
            tono = tono, puntoMs = salida, timbre = muestra.timbre?.resumen((salida ?: fin) - TIMBRE_MS, salida ?: fin),
            rejilla = muestra.apoyo?.let {
                // Un poco después del punto también cuenta: ahí la que sale sigue sonando debajo de la nueva.
                val hasta = minOf(fin, fuerte + 8_000)
                rejilla(it, (hasta - 18_000)..hasta, (fuerte - 24_000)..(fuerte - 8_000))
            })
    }

    /** Una oída rápida de un pedazo: tempo, tono y qué tan llena suena. [fuente] = de dónde leerla, si no es de su archivo. null si no se pudo leer casi todo. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun oir(context: Context, uri: Uri, desdeMs: Long, hastaMs: Long, fuente: MediaDataSource? = null): LadoDj? {
        val pulso = DetectorPulsoAutomix(desdeMs, hastaMs)
        val energia = EnergiaAutomix(desdeMs, hastaMs)
        val tonal = DetectorTonalAutomix(desdeMs, hastaMs)
        val muestra = Muestra(desdeMs * 1_000L, hastaMs * 1_000L, pulso, energia, tonal = tonal, plazoMs = 30_000L, timbre = TimbreAutomix())
        val fallo = if (fuente != null) fuente.use { decodificar(context, uri, muestra, hastaMs * 1_000L, fuente = it) }
            else if (uri.scheme != dev.moros.onix.data.Remotas.ESQUEMA) decodificar(context, uri, muestra, hastaMs * 1_000L)
            else (Fuentes.cacheParaAutomix(context, uri, completo = true) ?: return null)
                .use { decodificar(context, uri, muestra, hastaMs * 1_000L, fuente = it) }
        if (fallo != null || muestra.cobertura.leidosUs < (hastaMs - desdeMs) * 800) return null
        return ladoRapido(pulso.rejilla(desdeMs..hastaMs), tonal.estimar(desdeMs, entrada = true), energia, muestra.timbre?.resumen(desdeMs, hastaMs), desdeMs, hastaMs)
    }

    /** El audio de un pedacito, tal cual. null si no se pudo leer completo. Lo que cae antes del principio queda en silencio. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun leerPcm(context: Context, uri: Uri, desdeMs: Double, hastaMs: Double): PcmDj? {
        if (uri.scheme != dev.moros.onix.data.Remotas.ESQUEMA) return copiar(context, uri, desdeMs, hastaMs, null)
        return Fuentes.cacheParaAutomix(context, uri, completo = false)?.use { copiar(context, uri, desdeMs, hastaMs, it) }
    }

    private suspend fun copiar(context: Context, uri: Uri, desdeMs: Double, hastaMs: Double, fuente: MediaDataSource?): PcmDj? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val vence = SystemClock.elapsedRealtime() + PLAZO_MS
        try {
            if (fuente == null) extractor.setDataSource(context, uri, null) else extractor.setDataSource(fuente)
            val pista = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val formato = extractor.getTrackFormat(pista)
            extractor.selectTrack(pista)
            // Un poco antes: algunos decodificadores entregan mudo o sucio lo primero después de un salto.
            if (desdeMs > 200) extractor.seekTo(((desdeMs - 200) * 1000).toLong(), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val ajusteUs = -minOf(0L, extractor.sampleTime)
            val codec = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME) ?: return null).also { decoder = it }
            codec.configure(formato, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var formatoPcm: MediaFormat? = null
            var salida: ShortArray? = null
            var fs = 0
            var sigue = Long.MIN_VALUE
            var primero = Long.MAX_VALUE
            var acabo = false
            while (SystemClock.elapsedRealtime() < vence) {
                coroutineContext.ensureActive()
                if (!acabo) {
                    val i = codec.dequeueInputBuffer(ESPERA_US)
                    if (i >= 0) {
                        val n = extractor.readSampleData(codec.getInputBuffer(i) ?: return null, 0)
                        acabo = n < 0
                        if (acabo) codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        else {
                            codec.queueInputBuffer(i, 0, n, extractor.sampleTime + ajusteUs, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, ESPERA_US)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) formatoPcm = codec.outputFormat
                if (o < 0) continue
                if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    val f = formatoPcm ?: codec.outputFormat
                    val canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (codificacionPcm(f) != AudioFormat.ENCODING_PCM_16BIT || canales !in 1..2) return null
                    if (fs == 0) fs = f.getInteger(MediaFormat.KEY_SAMPLE_RATE) else if (fs != f.getInteger(MediaFormat.KEY_SAMPLE_RATE)) return null
                    val total = ((hastaMs - desdeMs) * fs / 1000).toInt()
                    val s = salida ?: ShortArray(total * 2).also { salida = it }
                    val pcm = codec.getOutputBuffer(o) ?: return null
                    pcm.position(info.offset)
                    pcm.limit(info.offset + info.size)
                    val cortas = pcm.order(ByteOrder.nativeOrder()).asShortBuffer()
                    val marcos = cortas.remaining() / canales
                    // La hora de cada bloque viene redondeada: se cuenta de corrido y solo se le hace caso si hubo un hueco.
                    val dicho = Math.round(((info.presentationTimeUs - ajusteUs) / 1000.0 - desdeMs) * fs / 1000)
                    val van = if (sigue != Long.MIN_VALUE && abs(dicho - sigue) < fs / 200) sigue else dicho
                    primero = minOf(primero, van)
                    for (k in 0 until marcos) {
                        val d = van + k
                        if (d < 0 || d >= total) continue
                        s[(d * 2).toInt()] = cortas.get(k * canales)
                        s[(d * 2 + 1).toInt()] = cortas.get(k * canales + canales - 1)
                    }
                    sigue = van + marcos
                    if (sigue >= total) {
                        codec.releaseOutputBuffer(o, false)
                        return if (primero <= maxOf(0L, Math.round(-desdeMs * fs / 1000)) + fs / 50) PcmDj(s, fs) else null
                    }
                }
                codec.releaseOutputBuffer(o, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return null
            }
            return null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * El compás [lazo] de [uri], listo para dar vueltas encima de [destino]: que dure [duraMs] y venga con la frecuencia
     * con la que se decodifica la otra. null = no se pudo; entonces no se repite nada.
     */
    suspend fun tejerCompas(context: Context, uri: Uri, lazo: LazoDj, duraMs: Double, destino: Uri, instanteMs: Long, graves: Boolean): PcmDj? {
        val crudo = leerPcm(context, uri, lazo.desdeMs - TejedorDj.MARGEN_MS, lazo.desdeMs + lazo.duraMs + TejedorDj.MARGEN_MS) ?: return null
        val fs = leerPcm(context, destino, instanteMs.toDouble(), instanteMs + 60.0)?.fs ?: return null
        coroutineContext.ensureActive()
        return try {
            TejedorDj.tejer(crudo, lazo, duraMs, fs, graves)
        } catch (e: IndexOutOfBoundsException) {
            // El que estira el audio falló: sin compás que repetir, la mezcla se hace con lo que las canciones dan.
            android.util.Log.w("Automix", "No se pudo tejer el compás", e)
            null
        }
    }

    /** Amplía solo la saliente local, para buscar acentos anteriores a la ventana de pulso. */
    suspend fun acentosPrevios(context: Context, uri: Uri, duracionMs: Long, desdeMs: Long): List<AcentoAutomix> {
        val hasta = duracionMs - FINAL_MS
        if (desdeMs >= hasta) return emptyList()
        val pulso = DetectorPulsoAutomix(desdeMs, hasta)
        val muestra = Muestra(desdeMs * 1000, hasta * 1000, pulso, EnergiaAutomix(desdeMs, hasta))
        if (decodificar(context, uri, muestra, hasta * 1000) != null ||
            muestra.cobertura.leidosUs < (hasta - desdeMs) * 950) return emptyList()
        return pulso.detectarAcentos()
    }

    /** null indica que aún se está preparando el audio de YouTube. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun medirInicio(context: Context, uri: Uri, ampliar: Boolean, armonia: Boolean, vozMs: Long? = null, fondo: Boolean = false): InicioAutomix? {
        val clave = AnalisisGuardado.clave(false, uri.toString(), armonia, vozMs)
        if (ampliar) AnalisisGuardado.inicio(context, clave)?.let {
            if (armonia) FichasDj.anotar(context, uri.toString(), entra = it.comoLado())
            return it.copy(lectura = YA_OIDA + it.lectura.orEmpty())
        }
        val r = leerInicio(context, uri, ampliar, armonia, vozMs, fondo)
        // A medio bajar solo se oyó un pedazo: sirve para esta vez, pero no para siempre.
        if (ampliar && r != null && r.fallo == null && r.energia != null && r.completo) {
            AnalisisGuardado.guardar(context, clave, AnalisisGuardado.escribir(r))
            if (armonia) FichasDj.anotar(context, uri.toString(), entra = r.comoLado())
        }
        return r
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun leerInicio(context: Context, uri: Uri, ampliar: Boolean, armonia: Boolean, vozMs: Long?, fondo: Boolean): InicioAutomix? {
        if (uri.scheme != dev.moros.onix.data.Remotas.ESQUEMA) return analizarInicio(context, uri, null, ampliar, armonia, vozMs, fondo)
        return try {
            val fuente = Fuentes.cacheParaAutomix(context, uri, completo = false) ?: return null
            fuente.use {
                val resultado = analizarInicio(context, uri, it, ampliar, armonia, vozMs, fondo)
                resultado.copy(lectura = "Internet · caché · " + resultado.lectura.orEmpty())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            InicioAutomix(0L, null, "Caché de internet no disponible", lectura = "Error al leer la caché")
        }
    }

    private suspend fun analizarInicio(
        context: Context, uri: Uri, fuente: MediaDataSource?, ampliar: Boolean, armonia: Boolean, vozMs: Long?, fondo: Boolean,
    ): InicioAutomix {
        val ventanaPulso = if (fuente == null) INICIO_LOCAL_MS else INICIO_CACHE_MS
        // De internet se lee lo que ya esté guardado; con 10 s basta para seguir.
        val ventana = if (!ampliar) ventanaPulso
            else vozMs?.let { (it + 26_000L).coerceIn(28_000L, PuntosDj.VENTANA_INICIO_MS) } ?: PuntosDj.VENTANA_INICIO_MS
        val pulso = DetectorPulsoAutomix(0L, ventanaPulso)
        val silencio = DetectorInicioSilencioso()
        val muestra = Muestra(0L, ventana * 1_000L, pulso, EnergiaAutomix(0, ventana), silencioInicial = silencio,
            apoyo = if (ampliar) DetectorPulsoAutomix(0, ventana) else null,
            tonal = if (armonia) DetectorTonalAutomix(0, ventana) else null, fondo = fondo, timbre = if (ampliar) TimbreAutomix() else null)
        val fallo = decodificar(context, uri, muestra, hastaUs = ventana * 1_000L, fuente = fuente)
        if (fuente != null && fallo == null && muestra.cobertura.leidosUs < 9_500_000L) {
            return InicioAutomix(0L, null, "Inicio incompleto en caché", lectura = muestra.resumen)
        }
        if (fallo != null) return InicioAutomix(0L, null, fallo, lectura = muestra.resumen)
        val entrada = silencio.posicionEntradaMs()
        val ritmo = pulso.detectar(entrada..(entrada + 6_000L), buscarTrasIntro = fuente == null)
        val hasta = minOf(ventana, muestra.cobertura.leidosUs / 1000)
        val punto = if (!ampliar) null else vozMs?.takeIf { it in entrada..hasta } ?: PuntosDj.entrada(muestra.energia, entrada, hasta)
        val tono = muestra.tonal?.estimar(punto ?: entrada, entrada = true)
        // El compás se mide donde van a sonar juntas: un poco antes del punto y un poco después.
        val desde = maxOf(entrada, (punto ?: 0L) - 10_000)
        return InicioAutomix(entrada, muestra.apoyo?.recuperar(ritmo, entrada, final = false) ?: ritmo,
            energia = muestra.energia, lectura = muestra.resumenMusical().orEmpty() + if (!ampliar) "" else
                "\nPunto de entrada · " + (punto?.let { "segundo ${it / 1000}" + if (it == vozMs) " (por la letra)" else "" } ?: "empieza llena") +
                "\nSe oye desde el segundo ${PuntosDj.audible(muestra.energia, entrada) / 1000}" +
                "\nVoz al inicio · " + PuntosDj.perfil(muestra.energia, entrada, hasta),
            tono = tono, puntoMs = punto, timbre = muestra.timbre?.resumen(punto ?: entrada, (punto ?: entrada) + TIMBRE_MS), completo = muestra.cobertura.leidosUs >= (ventana - 500) * 1_000L,
            rejilla = muestra.apoyo?.let {
                rejilla(it, desde..minOf(desde + 18_000, hasta), minOf(desde + 8_000, hasta)..minOf(desde + 26_000, hasta))
            })
    }

    private class Muestra(
        val desdeUs: Long,
        val hastaUs: Long,
        val pulso: DetectorPulsoAutomix,
        val energia: EnergiaAutomix,
        val silencioFinal: DetectorColaSilenciosa? = null,
        val silencioInicial: DetectorInicioSilencioso? = null,
        val tonal: DetectorTonalAutomix? = null,
        val apoyo: DetectorPulsoAutomix? = null,
        /** Nadie lo está esperando: que ceda el paso a todo lo demás y se tome su tiempo. */
        val fondo: Boolean = false,
        val plazoMs: Long? = null,
        val timbre: TimbreAutomix? = null,
    ) {
        val cobertura = CoberturaPcm(desdeUs, hastaUs)
        var resumen: String? = null
        fun resumenMusical() = if (tonal?.conApoyo == true)
            resumen.orEmpty() + "\nTonalidad estimada con apoyo del tramo contiguo" else resumen
        var monoPrevio = 0.0
        var grave = 0.0
        var presencia = 0.0
        var cortas = ShortArray(0)
    }

    private suspend fun decodificar(context: Context, uri: Uri, muestra: Muestra, hastaUs: Long?, fuente: MediaDataSource? = null): String? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val inicioMs = SystemClock.elapsedRealtime()
        val vence = inicioMs + if (muestra.plazoMs != null) muestra.plazoMs else if (muestra.fondo) 150_000L else if (muestra.hastaUs - muestra.desdeUs > 32_000_000L) 40_000L else if (muestra.hastaUs - muestra.desdeUs > 24_000_000L) 12_000L else PLAZO_MS
        var inicioCodecMs: Long? = null
        var inicioPcmMs: Long? = null
        var etapa = "abrir el archivo"
        return try {
            if (fuente == null) extractor.setDataSource(context, uri, null)
            else extractor.setDataSource(fuente)
            etapa = "seleccionar la pista"
            val pista = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return "archivo sin pista de audio"
            val formato = extractor.getTrackFormat(pista)
            val mime = formato.getString(MediaFormat.KEY_MIME) ?: return "formato de audio desconocido"
            extractor.selectTrack(pista)
            if (muestra.desdeUs > 0) extractor.seekTo(muestra.desdeUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            if (extractor.sampleTrackIndex < 0) return "pista sin muestras en esa posición"
            if (!inicioLecturaValido(muestra.desdeUs, extractor.sampleTime)) return "búsqueda fuera de la ventana final"
            val ajustePtsUs = -minOf(0L, extractor.sampleTime)
            coroutineContext.ensureActive()
            etapa = "abrir el decodificador ($mime)"
            inicioCodecMs = SystemClock.elapsedRealtime()
            val codec = MediaCodec.createDecoderByType(mime).also { decoder = it }
            codec.configure(formato, null, null, 0)
            codec.start()
            etapa = "leer el audio ($mime)"
            inicioPcmMs = SystemClock.elapsedRealtime()
            // Son varios segundos de trabajo y la pantalla no debe trabarse por eso. Tampoco se baja de más: compitiendo con
            // todo lo de fondo, en un celular modesto tardaba más de medio minuto.
            val hilo = android.os.Process.myTid()
            val antes = runCatching { android.os.Process.getThreadPriority(hilo) }.getOrDefault(0)
            try {
                runCatching { android.os.Process.setThreadPriority(if (muestra.fondo) android.os.Process.THREAD_PRIORITY_BACKGROUND else PRIORIDAD) }
                leerMuestra(extractor, codec, muestra, hastaUs, vence, ajustePtsUs)
            } finally {
                runCatching { android.os.Process.setThreadPriority(hilo, antes) }
            }
        } catch (cancelado: CancellationException) {
            throw cancelado
        } catch (e: Exception) {
            "$etapa · ${e.javaClass.simpleName}"
        } finally {
            val fin = SystemClock.elapsedRealtime()
            val codecMs = inicioCodecMs ?: fin
            val pcmMs = inicioPcmMs ?: fin
            val objetivoMs = (muestra.hastaUs - muestra.desdeUs) / 1000
            muestra.resumen = "Audio leído ${muestra.cobertura.leidosUs / 1000} de $objetivoMs ms" +
                "\nArchivo ${codecMs - inicioMs} ms · abrir códec ${pcmMs - codecMs} ms · leer y analizar ${fin - pcmMs} ms"
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    // Algunos contenedores incluyen muestras de prerroll con PTS negativo incluso al abrir desde cero.
    internal fun inicioLecturaValido(desdeUs: Long, primeraMuestraUs: Long): Boolean =
        desdeUs == 0L || primeraMuestraUs >= desdeUs - FINAL_MS * 1_000L

    private suspend fun leerMuestra(
        extractor: MediaExtractor, codec: MediaCodec, muestra: Muestra, hastaUs: Long?, vence: Long, ajustePtsUs: Long,
    ): String? {
        val info = MediaCodec.BufferInfo()
        var formatoPcm: MediaFormat? = null
        var entradaCompleta = false
        var hayPcm = false
        while (SystemClock.elapsedRealtime() < vence) {
            coroutineContext.ensureActive()
            var enviados = 0
            while (!entradaCompleta && enviados < 8) {
                val indice = codec.dequeueInputBuffer(0L)
                if (indice < 0) break
                val buffer = codec.getInputBuffer(indice) ?: return "búfer de entrada inaccesible"
                val bytes = extractor.readSampleData(buffer, 0)
                entradaCompleta = bytes < 0
                if (entradaCompleta) {
                    codec.queueInputBuffer(indice, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                } else {
                    codec.queueInputBuffer(indice, 0, bytes, extractor.sampleTime + ajustePtsUs, 0)
                    extractor.advance()
                }
                enviados++
            }
            val salida = codec.dequeueOutputBuffer(info, if (enviados > 0) 0L else ESPERA_US)
            if (salida == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) formatoPcm = codec.outputFormat
            if (salida < 0) continue
            var completo = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
            if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                val pcm = codec.getOutputBuffer(salida) ?: return "búfer PCM inaccesible"
                pcm.position(info.offset)
                pcm.limit(info.offset + info.size)
                val formato = formatoPcm ?: codec.outputFormat
                val finBuffer = medir(pcm, formato, info.presentationTimeUs - ajustePtsUs, muestra)
                    ?: return "formato PCM incompatible (codificación ${codificacionPcm(formato)})"
                muestra.cobertura.registrar(info.presentationTimeUs - ajustePtsUs, finBuffer)
                hayPcm = true
                if (hastaUs != null && finBuffer >= hastaUs) completo = true
            }
            codec.releaseOutputBuffer(salida, false)
            if (completo) return if (hayPcm) null else "el decodificador terminó sin entregar audio"
        }
        return "se agotó el tiempo de lectura"
    }

    private fun codificacionPcm(formato: MediaFormat): Int =
        if (formato.containsKey(MediaFormat.KEY_PCM_ENCODING)) formato.getInteger(MediaFormat.KEY_PCM_ENCODING)
        else AudioFormat.ENCODING_PCM_16BIT

    private fun medir(
        pcm: ByteBuffer, formato: MediaFormat, inicioUs: Long, medida: Muestra,
    ): Long? {
        val frecuencia = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val canales = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codificacion = codificacionPcm(formato)
        val bytes = when (codificacion) {
            AudioFormat.ENCODING_PCM_8BIT -> 1
            AudioFormat.ENCODING_PCM_16BIT -> 2
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
            else -> return null
        }
        if (frecuencia <= 0 || canales <= 0) return null
        pcm.order(ByteOrder.nativeOrder())
        val tonal = medida.tonal
        tonal?.iniciarBloque(inicioUs, frecuencia)
        val timbre = medida.timbre
        timbre?.iniciarBloque(inicioUs, frecuencia)
        val marcos = pcm.remaining() / (canales * bytes)
        val ventana = (frecuencia / 100).coerceAtLeast(1)
        val filtro = 1.0 - kotlin.math.exp(-2.0 * Math.PI * 180.0 / frecuencia)
        val filtroPresencia = 1.0 - kotlin.math.exp(-2.0 * Math.PI * 3_400.0 / frecuencia)
        // Casi todo llega en 16 bits: copiar de un jalón es mucho más barato que pedirle al búfer muestra por muestra.
        val cortas = if (codificacion == AudioFormat.ENCODING_PCM_16BIT) {
            val n = marcos * canales
            (if (medida.cortas.size >= n) medida.cortas else ShortArray(n).also { medida.cortas = it })
                .also { pcm.asShortBuffer().get(it, 0, n) }
        } else null
        var indice = 0
        var leidos = 0
        while (leidos < marcos) {
            val cuantos = minOf(ventana, marcos - leidos)
            var pico = 0f
            var cuadrados = 0.0
            var cuadradosAgudos = 0.0
            var cuadradosGraves = 0.0
            var cuadradosMedios = 0.0
            var previo = medida.monoPrevio
            var grave = medida.grave
            var presencia = medida.presencia
            for (k in 0 until cuantos) {
                var mono = 0.0
                for (canal in 0 until canales) {
                    val muestra = if (cortas != null) cortas[indice++] / 32768f else amplitudPcm(pcm, codificacion)
                    pico = maxOf(pico, abs(muestra))
                    cuadrados += muestra.toDouble() * muestra
                    mono += muestra
                }
                mono /= canales
                tonal?.agregar(mono)
                timbre?.agregar(mono)
                val diferencia = mono - previo
                cuadradosAgudos += diferencia * diferencia
                previo = mono
                grave += filtro * (mono - grave)
                cuadradosGraves += grave * grave
                // Banda media común a los canales. Solo se mide en el análisis previo.
                presencia += filtroPresencia * (mono - presencia)
                val medio = presencia - grave
                cuadradosMedios += medio * medio
            }
            medida.monoPrevio = previo
            medida.grave = grave
            medida.presencia = presencia
            val desdeUs = inicioUs + leidos * 1_000_000L / frecuencia
            leidos += cuantos
            val hastaUs = inicioUs + leidos * 1_000_000L / frecuencia
            val mediaCuadratica = cuadrados / (cuantos * canales)
            medida.energia.medir(desdeUs, hastaUs, mediaCuadratica, cuadradosGraves / cuantos, pico, cuadradosMedios / cuantos)
            if (hastaUs >= medida.desdeUs) medida.silencioFinal?.medir(hastaUs, pico, mediaCuadratica)
            medida.silencioInicial?.medir(desdeUs, hastaUs, pico, mediaCuadratica)
            val centroUs = (desdeUs + hastaUs) / 2
            val bajo = sqrt(cuadradosGraves / cuantos)
            val amplitud = sqrt(mediaCuadratica)
            val ataque = sqrt(cuadradosAgudos / cuantos)
            medida.pulso.medir(centroUs, bajo, amplitud, ataque)
            medida.apoyo?.medir(centroUs, bajo, amplitud, ataque)
        }
        return inicioUs + marcos * 1_000_000L / frecuencia
    }

    internal fun amplitudPcm(pcm: ByteBuffer, codificacion: Int): Float = when (codificacion) {
        AudioFormat.ENCODING_PCM_16BIT -> pcm.short / 32768f
        AudioFormat.ENCODING_PCM_FLOAT -> pcm.float
        AudioFormat.ENCODING_PCM_32BIT -> pcm.int / 2147483648f
        AudioFormat.ENCODING_PCM_8BIT -> ((pcm.get().toInt() and 255) - 128) / 128f
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
            val bajo = pcm.get().toInt() and 255
            val medio = pcm.get().toInt() and 255
            val alto = pcm.get().toInt()
            ((alto shl 16) or (medio shl 8) or bajo) / 8388608f
        }
        else -> error("Codificación PCM no admitida")
    }
}
