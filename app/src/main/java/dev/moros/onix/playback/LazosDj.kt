package dev.moros.onix.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** Un compás que se puede repetir sin que se oiga a nadie cantar a medias. [desdeMs] cae en un golpe. */
internal data class LazoDj(val desdeMs: Double, val duraMs: Double)

/**
 * Lo que hace un DJ cuando una canción no le da espacio: agarra un compás con puro ritmo y lo repite. Aquí se escoge cuál.
 * Si no hay ninguno limpio no se repite nada: una sílaba dando vueltas suena a disco rayado.
 */
internal object LazosDj {
    const val TIEMPOS = 4
    /** Más atrás que esto, lo que se repite ya no se parece a lo que está sonando. */
    private const val ALCANCE_MS = 45_000L

    private class Parte(val medios: Double, val resto: Double, val pareja: Boolean)

    private fun parte(e: EnergiaAutomix, desde: Double, periodo: Double): Parte? {
        var medios = 0.0
        var resto = 0.0
        val tiempos = DoubleArray(TIEMPOS)
        var n = 0
        var t = desde + 60
        while (t < desde + periodo * TIEMPOS) {
            val v = e.ventanaDj(t.toLong()) ?: return null
            medios += v.potenciaMedia
            resto += (v.potencia - v.potenciaMedia).coerceAtLeast(0.0)
            tiempos[((t - desde) / periodo).toInt().coerceAtMost(TIEMPOS - 1)] += v.potencia
            n++
            t += 125
        }
        // Un corte o un remate dentro del compás se notaría en cada vuelta.
        return Parte(medios / n, resto / n, tiempos.min() > tiempos.max() * 0.2)
    }

    /**
     * El compás de la que sale que mejor aguanta repetirse: de preferencia el que sigue a su última frase; si se acaba ahí
     * mismo, el hueco sin voz más cercano. [vozMs] = donde deja de cantar; [hastaMs] = hasta donde todavía suena con fuerza.
     */
    fun deSalida(e: EnergiaAutomix?, pulso: PulsoAutomix, vozMs: Long, hastaMs: Long): LazoDj? {
        if (e == null) return null
        val p = pulso.periodoMs
        val ultimo = floor((hastaMs - p * TIEMPOS - pulso.referenciaMs) / p).toInt()
        val primero = floor((vozMs - ALCANCE_MS - pulso.referenciaMs) / p).toInt() + 1
        val partes = (primero..ultimo).mapNotNull { k ->
            val desde = pulso.referenciaMs + k * p
            if (desde < 0) null else parte(e, desde, p)?.let { desde to it }
        }
        if (partes.size < 8) return null
        // Con qué se compara: cómo suena esta canción cuando están cantando y con el ritmo completo.
        val voz = partes.map { it.second.medios }.sorted()[partes.size * 4 / 5]
        val ritmo = partes.map { it.second.resto }.sorted()[partes.size / 2]
        return partes.filter { (_, x) -> x.pareja && x.resto >= ritmo * 0.45 }
            .mapNotNull { (desde, x) ->
                val despues = desde >= vozMs - p * 0.25
                // Antes de que acabe de cantar hace falta que la voz de verdad no esté, no que cante bajito.
                if (!despues && x.medios > voz * 0.4) null
                else Triple(desde, x.medios / voz, abs(desde - vozMs) / ALCANCE_MS + if (despues) 0.0 else 0.3)
            }
            .minByOrNull { (_, medios, lejos) -> medios * 0.5 + lejos }?.let { LazoDj(it.first, p * TIEMPOS) }
    }

    /** El principio de la nueva es parejo y se puede repetir: hay ritmo desde el primer tiempo. */
    fun sirveDeEntrada(e: EnergiaAutomix?, pulso: PulsoAutomix, desdeMs: Double, periodo: Double): Boolean {
        val x = parte(e ?: return false, desdeMs, periodo) ?: return false
        // Contra lo que suena después: repetir un colchón casi mudo no presenta a nadie.
        val luego = (1..4).mapNotNull { parte(e, desdeMs + it * TIEMPOS * periodo, periodo) }.map { it.resto }.sorted()
        return x.pareja && luego.isNotEmpty() && x.resto >= luego[luego.size / 2] * 0.15
    }
}

/** Audio estéreo de 16 bits, tal como sale del archivo. */
internal class PcmDj(val muestras: ShortArray, val fs: Int) {
    val cuadros get() = muestras.size / 2
}

/**
 * Un compás dando vueltas encima de la OTRA canción, dentro de su mismo audio: así cae exacto en el golpe sin depender de
 * que dos reproductores arranquen a la vez. Los tiempos son del archivo donde va puesto.
 */
internal class CapaDj(
    val pcm: PcmDj,
    /** Un instante en el que el compás está en su primer golpe. */
    val anclaMs: Double,
    val desdeMs: Double, val hastaMs: Double,
    /** Ya trae todo de corrido: suena una vez, desde el ancla, y se acaba. */
    val unaVez: Boolean = false,
    /** Cuánto se oye en cada instante, sin contar sus orillas. */
    private val curva: (Double) -> Double,
) {
    /** Entra y sale en un parpadeo: cortado en seco, truena. */
    private fun orilla(ms: Double): Double = when {
        ms < desdeMs - ENTRA_MS || ms > hastaMs + SALE_MS -> 0.0
        ms < desdeMs -> (ms - desdeMs + ENTRA_MS) / ENTRA_MS
        ms > hastaMs -> (hastaMs + SALE_MS - ms) / SALE_MS
        else -> 1.0
    }

    fun volumen(ms: Double): Double = orilla(ms).let { if (it <= 0) 0.0 else it * curva(ms) }

    /** Qué muestra toca en ese instante, o -1 si ya no hay. */
    fun cuadro(ms: Double): Int {
        val k = Math.round((ms - anclaMs) * pcm.fs / 1000)
        if (unaVez) return if (k in 0 until pcm.cuadros) k.toInt() else -1
        return Math.floorMod(k, pcm.cuadros.toLong()).toInt()
    }

    companion object {
        const val ENTRA_MS = 12.0
        const val SALE_MS = 45.0
    }
}

/** Los pedazos que hacen falta para una mezcla, ya tejidos. */
internal class SonidosDj(
    /** El compás de la nueva: solo, o de corrido abriéndose poco a poco. */
    val nueva: PcmDj? = null, val abierta: Boolean = false,
    /** El de la que sale, sin graves: para seguirla cuando se acaba o cuando ya la relevaron. */
    val sigue: PcmDj? = null,
    /** El de la que sale, cada vez más corto. */
    val subida: PcmDj? = null,
)

/** Convierte un pedazo de canción en un compás que da vueltas sin costura, al tempo y sin los graves. */
@androidx.annotation.OptIn(UnstableApi::class)
internal object TejedorDj {
    /** Cuánto se lee de más a cada lado: para la costura y para que los filtros ya vengan andando. */
    const val MARGEN_MS = 120.0
    private const val COSTURA_MS = 14.0
    private const val PASO_S = 0.002
    /** Cuántos tiempos dura la subida. */
    const val SUBIDA = 8

    /**
     * [crudo] empieza [MARGEN_MS] antes del compás [lazo] y termina otro tanto después. Sale con [duraMs] exactos a [fs].
     */
    fun tejer(crudo: PcmDj, lazo: LazoDj, duraMs: Double, fs: Int, graves: Boolean = false): PcmDj? {
        if (crudo.cuadros < (lazo.duraMs + MARGEN_MS * 1.5) * crudo.fs / 1000) return null
        val velocidad = lazo.duraMs / duraMs
        if (abs(velocidad - 1) > 0.12) return null
        val x = estirar(crudo, velocidad, fs)
        val n = (duraMs * fs / 1000).roundToInt()
        val inicio = (MARGEN_MS / velocidad * fs / 1000).roundToInt()
        val costura = (COSTURA_MS * fs / 1000).roundToInt()
        if (x.size / 2 < inicio + n || inicio < costura) return null
        val limpio = (if (graves) DoubleArray(x.size) { x[it].toDouble() } else sinGraves(x, fs)).let { if (x === crudo.muestras) it else enSuLugar(it, crudo, x, velocidad, fs, inicio, n) }
        val salida = ShortArray(n * 2)
        for (i in 0 until n) for (ch in 0..1) {
            var v = limpio[(inicio + i) * 2 + ch]
            // El final se va volviendo lo que había justo antes del principio: al dar la vuelta, todo sigue de corrido.
            val f = i - (n - costura)
            if (f >= 0) {
                val w = 0.5 - 0.5 * cos(PI * (f + 0.5) / costura)
                v = v * (1 - w) + limpio[(inicio + i - n) * 2 + ch] * w
            }
            salida[i * 2 + ch] = v.roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return PcmDj(salida, fs)
    }

    /**
     * El compás de la nueva dando vueltas [tiempos], pero abriéndose: primero solo los platillos y de ahí para abajo hasta
     * quedar completo (menos el bajo). Entrar todo de una, tanto tiempo antes, sonaría a dos canciones peleándose.
     */
    fun abrir(compas: PcmDj, tiempos: Int): PcmDj {
        val n = (compas.cuadros.toDouble() * tiempos / LazosDj.TIEMPOS).roundToInt()
        val salida = ShortArray(n * 2)
        val filtro = PasaAgudos(compas.fs)
        for (i in 0 until n) {
            if (i % 32 == 0) filtro.poner(2_500 * (190.0 / 2_500).pow((i / (n * 0.62)).coerceAtMost(1.0)))
            // Contado desde el final: ahí arranca ella de verdad y tiene que ir en el tiempo que le toca.
            val k = Math.floorMod(i - n, compas.cuadros)
            for (ch in 0..1) salida[i * 2 + ch] = filtro.pasar(compas.muestras[k * 2 + ch].toDouble(), ch).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return PcmDj(salida, compas.fs)
    }

    /**
     * Ocho tiempos de tensión: el compás de la que sale en vueltas de dos tiempos, de uno, de medio y de un cuarto,
     * adelgazándose, y un respiro cortito antes del golpe. [compas] trae sus graves.
     */
    fun subir(compas: PcmDj): PcmDj {
        val fs = compas.fs
        val tiempo = compas.cuadros.toDouble() / LazosDj.TIEMPOS
        val n = (tiempo * SUBIDA).roundToInt()
        val salida = ShortArray(n * 2)
        val filtro = PasaAgudos(fs)
        val filo = fs * 0.003
        for (i in 0 until n) {
            val q = i / tiempo
            if (i % 32 == 0) filtro.poner(30 * (420.0 / 30).pow((q / 7.6).coerceAtMost(1.0)))
            val (desde, largo) = when {
                q < 4 -> 0.0 to 2.0
                q < 6 -> 4.0 to 1.0
                q < 7 -> 6.0 to 0.5
                else -> 7.0 to 0.25
            }
            val van = (q - desde) % largo * tiempo
            val orilla = minOf(1.0, van / filo, (largo * tiempo - van) / filo)
            val nivel = if (q < 7.70) 1.0 else ((7.78 - q) / 0.08).coerceIn(0.0, 1.0)
            for (ch in 0..1) {
                val v = filtro.pasar(compas.muestras[van.toInt().coerceAtMost(compas.cuadros - 1) * 2 + ch] * orilla, ch)
                salida[i * 2 + ch] = (v * nivel * 0.95).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return PcmDj(salida, fs)
    }

    /** Deja pasar de una frecuencia para arriba, y esa frecuencia se puede mover sin que truene. 24 dB por octava. */
    private class PasaAgudos(private val fs: Int) {
        private val s = Array(2) { DoubleArray(4) }
        private var g = 0.0
        fun poner(hz: Double) { g = tan(PI * minOf(hz, fs * 0.4) / fs) }
        fun pasar(x: Double, ch: Int): Double {
            var y = x
            val m = s[ch]
            for (e in 0..1) {
                val k = if (e == 0) 1.848 else 0.765
                val a1 = 1 / (1 + g * (g + k))
                val v3 = y - m[e * 2 + 1]
                val v1 = a1 * m[e * 2] + g * a1 * v3
                val v2 = m[e * 2 + 1] + g * a1 * m[e * 2] + g * g * a1 * v3
                m[e * 2] = 2 * v1 - m[e * 2]
                m[e * 2 + 1] = 2 * v2 - m[e * 2 + 1]
                y = y - k * v1 - v2
            }
            return y
        }
    }

    /** Cuánto ataca el sonido cada [PASO_S], sin que importe si está fuerte o bajito. */
    private fun ataques(x: ShortArray, fs: Int): DoubleArray {
        val paso = fs * PASO_S
        val n = (x.size / 2 / paso).toInt()
        val nivel = DoubleArray(n) { k ->
            var s = 0.0
            val desde = (k * paso).toInt()
            for (i in desde + 1 until ((k + 1) * paso).toInt()) { val d = (x[i * 2] - x[i * 2 - 2]).toDouble(); s += d * d }
            kotlin.math.sqrt(s / paso)
        }
        return DoubleArray(n) { if (it < 2) 0.0 else (nivel[it] - nivel[it - 2]).coerceAtLeast(0.0) }
    }

    /**
     * Al cambiar el tempo, los golpes no quedan donde dice la cuenta sino hasta una docena de milisegundos a un lado: con la
     * otra canción encima se oirían dobles. Cada tiempo se regresa a su lugar y se cose justo antes del golpe que sigue.
     */
    private fun enSuLugar(limpio: DoubleArray, crudo: PcmDj, estirado: ShortArray, velocidad: Double, fs: Int, inicio: Int, n: Int): DoubleArray {
        val a = ataques(crudo.muestras, crudo.fs)
        val b = ataques(estirado, fs)
        val largo = n.toDouble() / LazosDj.TIEMPOS
        val antes = (0.025 * fs).toInt()
        val une = (0.010 * fs).toInt()
        val corridos = IntArray(LazosDj.TIEMPOS) { k ->
            corrido(a, b, velocidad, ((inicio + k * largo - antes) / fs / PASO_S).toInt()..((inicio + (k + 0.6) * largo) / fs / PASO_S).toInt(), fs)
        }
        val salida = limpio.copyOf()
        for (i in -antes until n) {
            val k = floor((i + antes) / largo).toInt().coerceIn(0, LazosDj.TIEMPOS - 1)
            val dentro = i + antes - (k * largo).toInt()
            for (ch in 0..1) {
                fun de(j: Int) = limpio.getOrElse((inicio + i + corridos[j]) * 2 + ch) { 0.0 }
                val w = if (k == 0) 1.0 else ((dentro + 0.5) / une).coerceAtMost(1.0)
                salida[(inicio + i) * 2 + ch] = if (w >= 1) de(k) else de(k) * w + de(k - 1) * (1 - w)
            }
        }
        return salida
    }

    /** Cuánto se corrieron los ataques en esa parte, en cuadros de [fs]. */
    private fun corrido(a: DoubleArray, b: DoubleArray, velocidad: Double, donde: IntRange, fs: Int): Int {
        fun parecido(lag: Int): Double {
            var s = 0.0
            for (k in donde) {
                if (k !in b.indices) continue
                val x = (k - lag) * velocidad
                val i = floor(x).toInt()
                if (i in 0 until a.size - 1) s += b[k] * (a[i] + (a[i + 1] - a[i]) * (x - i))
            }
            return s
        }
        val tope = (0.025 / PASO_S).toInt()
        val notas = (-tope..tope).associateWith(::parecido)
        val mejor = notas.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: return 0
        val izq = notas[mejor - 1]
        val der = notas[mejor + 1]
        val centro = notas.getValue(mejor)
        val fino = if (izq == null || der == null || izq - 2 * centro + der >= 0) 0.0 else 0.5 * (izq - der) / (izq - 2 * centro + der)
        return ((mejor + fino) * PASO_S * fs).roundToInt()
    }

    /** Cambia el tempo sin cambiar el tono, como lo hace el reproductor con la canción completa. */
    private fun estirar(p: PcmDj, velocidad: Double, fs: Int): ShortArray {
        if (abs(velocidad - 1) < 0.0005 && p.fs == fs) return p.muestras
        val s = SonicAudioProcessor()
        s.setSpeed(velocidad.toFloat())
        s.setPitch(1f)
        s.setOutputSampleRateHz(fs)
        s.configure(AudioProcessor.AudioFormat(p.fs, 2, C.ENCODING_PCM_16BIT))
        s.flush()
        if (!s.isActive) return p.muestras
        var salida = ShortArray((p.muestras.size / velocidad * fs / p.fs).toInt() + 4_096)
        var n = 0
        fun sacar() {
            while (true) {
                val o = s.output
                if (!o.hasRemaining()) return
                val c = o.order(ByteOrder.nativeOrder()).asShortBuffer()
                if (n + c.remaining() > salida.size) salida = salida.copyOf((n + c.remaining()) * 3 / 2)
                val k = c.remaining()
                c.get(salida, n, k)
                n += k
                o.position(o.limit())
            }
        }
        val bloque = ByteBuffer.allocateDirect(16_384).order(ByteOrder.nativeOrder())
        var i = 0
        while (i < p.muestras.size) {
            bloque.clear()
            val k = minOf(8_192, p.muestras.size - i)
            bloque.asShortBuffer().put(p.muestras, i, k)
            bloque.limit(k * 2)
            s.queueInput(bloque)
            sacar()
            i += k
        }
        s.queueEndOfStream()
        sacar()
        return salida.copyOf(n)
    }

    /** El bajo es de la otra canción mientras esto suena: dos bajos a la vez son lodo. */
    private fun sinGraves(x: ShortArray, fs: Int): DoubleArray {
        val salida = DoubleArray(x.size) { x[it].toDouble() }
        val w = 2 * PI * 180 / fs
        val cw = cos(w)
        // Dos filtros en fila: juntos hacen uno de 24 dB por octava, parejo hasta el corte.
        for (q in doubleArrayOf(0.5412, 1.3066)) {
            val alfa = sin(w) / (2 * q)
            val a0 = 1 + alfa
            val b0 = (1 + cw) / 2 / a0
            val b1 = -(1 + cw) / a0
            val a1 = -2 * cw / a0
            val a2 = (1 - alfa) / a0
            for (ch in 0..1) {
                var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
                var i = ch
                while (i < salida.size) {
                    val v = salida[i]
                    val y = b0 * v + b1 * x1 + b0 * x2 - a1 * y1 - a2 * y2
                    x2 = x1; x1 = v; y2 = y1; y1 = y
                    salida[i] = y
                    i += 2
                }
            }
        }
        return salida
    }
}
