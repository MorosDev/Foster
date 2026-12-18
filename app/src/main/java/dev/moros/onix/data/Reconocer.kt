package dev.moros.onix.data

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * Reconocer la canción que suena cerca (tipo Shazam), con la misma idea que yt-dlp: sin cuenta ni clave.
 * Es el algoritmo de SongRec (programa libre): se graban unos segundos a 16 kHz, se saca la "huella" del audio
 * (picos de frecuencia) y se manda al mismo servicio que usa la app de Shazam. No es oficial: si Shazam cambia algo,
 * se arregla este archivo.
 */
object Reconocer {
    data class Resultado(val titulo: String, val artista: String, val portada: String?)

    const val SEGUNDOS = 10
    private const val TASA = 16_000

    /** Graba [SEGUNDOS] del micrófono (mono, 16 kHz). [avance] va de 0 a 1. Necesita el permiso RECORD_AUDIO. */
    @SuppressLint("MissingPermission")
    suspend fun grabar(avance: (Float) -> Unit): ShortArray = withContext(Dispatchers.IO) {
        val minimo = AudioRecord.getMinBufferSize(TASA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, TASA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minimo, 8192))
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            error("No se pudo usar el micrófono")
        }
        val total = TASA * SEGUNDOS
        val salida = ShortArray(total)
        var leidas = 0
        try {
            rec.startRecording()
            while (leidas < total && isActive) {
                val n = rec.read(salida, leidas, minOf(2048, total - leidas))
                if (n <= 0) break
                leidas += n
                avance(leidas / total.toFloat())
            }
        } finally {
            runCatching { rec.stop() }
            rec.release()
        }
        salida.copyOf(leidas)
    }

    /** Manda la huella a Shazam. null = no la reconoció. */
    suspend fun identificar(muestras: ShortArray): Resultado? = withContext(Dispatchers.IO) {
        Servicio.RECONOCER.exigir()
        val (uri, ms) = Firma.generar(muestras)
        val ahora = System.currentTimeMillis()
        val cuerpo = """{"geolocation":{"altitude":300,"latitude":19.43,"longitude":-99.13},""" +
            """"signature":{"samplems":$ms,"timestamp":$ahora,"uri":"$uri"},"timestamp":$ahora,"timezone":"America/Mexico_City"}"""
        val url = URL(
            "https://amp.shazam.com/discovery/v5/es/MX/android/-/tag/${UUID.randomUUID().toString().uppercase()}/${UUID.randomUUID().toString().uppercase()}" +
                "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3",
        )
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Content-Language", "es_MX")
            c.setRequestProperty("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 11; SM-A515F Build/RP1A.200720.012)")
            c.outputStream.use { it.write(cuerpo.toByteArray()) }
            val texto = c.inputStream.bufferedReader().use { it.readText() }
            val track = (Json.parseToJsonElement(texto).jsonObject["track"] as? JsonObject) ?: return@withContext null
            fun JsonObject.t(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
            val imagenes = track["images"] as? JsonObject
            Resultado(
                titulo = track.t("title") ?: return@withContext null,
                artista = track.t("subtitle").orEmpty(),
                portada = imagenes?.t("coverarthq") ?: imagenes?.t("coverart"),
            )
        } finally {
            c.disconnect()
        }
    }
}

/**
 * La huella del audio (algoritmo de SongRec): FFT de 2048 muestras cada 128, se esparcen los picos en
 * frecuencia y tiempo, se eligen los picos que sobresalen y se guardan por bandas (250-520, 520-1450,
 * 1450-3500, 3500-5500 Hz) en el formato binario de Shazam.
 */
private object Firma {
    private class Pico(val fft: Int, val magnitud: Int, val bin: Int)

    private val hanning = DoubleArray(2048) { i -> 0.5 - 0.5 * cos(2 * PI * (i + 1) / 2049) }

    fun generar(muestras: ShortArray): Pair<String, Int> {
        val anillo = ShortArray(2048)
        var posAnillo = 0
        val ffts = Array(256) { DoubleArray(1025) }
        var posFft = 0
        val esparcidas = Array(256) { DoubleArray(1025) }
        var posEsp = 0
        var escritasEsp = 0
        val bandas = sortedMapOf<Int, MutableList<Pico>>()
        val re = DoubleArray(2048)
        val im = DoubleArray(2048)

        var inicio = 0
        while (inicio + 128 <= muestras.size) {
            // FFT de las últimas 2048 muestras, con ventana de Hanning.
            System.arraycopy(muestras, inicio, anillo, posAnillo, 128)
            posAnillo = (posAnillo + 128) and 2047
            for (i in 0 until 2048) {
                re[i] = anillo[(i + posAnillo) and 2047] * hanning[i]
                im[i] = 0.0
            }
            fft(re, im)
            val salida = ffts[posFft]
            for (i in 0..1024) salida[i] = max((re[i] * re[i] + im[i] * im[i]) / (1 shl 17), 1e-10)
            posFft = (posFft + 1) and 255

            // Esparcir picos: en frecuencia (3 bins) y hacia atrás en el tiempo (1, 3 y 6 FFT antes).
            val esp = ffts[(posFft - 1) and 255].copyOf()
            for (i in 0..1022) esp[i] = max(esp[i], max(esp[i + 1], esp[i + 2]))
            for (i in 0..1024) {
                var maximo = esp[i]
                for (antes in intArrayOf(1, 3, 6)) {
                    val anterior = esparcidas[(posEsp - antes) and 255]
                    anterior[i] = max(anterior[i], maximo)
                    maximo = anterior[i]
                }
            }
            esparcidas[posEsp] = esp
            posEsp = (posEsp + 1) and 255
            escritasEsp++

            if (escritasEsp >= 46) {
                val f46 = ffts[(posFft - 46) and 255]
                val f49 = esparcidas[(posEsp - 49) and 255]
                for (bin in 10..1014) {
                    if (f46[bin] < 1.0 / 64 || f46[bin] < f49[bin - 1]) continue
                    var vecino = 0.0
                    for (d in intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)) vecino = max(vecino, f49[bin + d])
                    if (f46[bin] <= vecino) continue
                    var otros = vecino
                    for (d in intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)) {
                        otros = max(otros, esparcidas[(posEsp + d) and 255][bin - 1])
                    }
                    if (f46[bin] <= otros) continue
                    val numFft = escritasEsp - 46
                    fun mag(x: Double) = ln(max(1.0 / 64, x)) * 1477.3 + 6144
                    val m = mag(f46[bin])
                    val antes = mag(f46[bin - 1])
                    val despues = mag(f46[bin + 1])
                    val v1 = m * 2 - antes - despues
                    if (v1 <= 0) continue
                    val v2 = (despues - antes) * 32 / v1
                    val binCorregido = (bin * 64 + v2).toInt()
                    val hz = binCorregido * (16000.0 / 2 / 1024 / 64)
                    val banda = when {
                        hz < 250 -> continue
                        hz < 520 -> 0
                        hz < 1450 -> 1
                        hz < 3500 -> 2
                        hz <= 5500 -> 3
                        else -> continue
                    }
                    bandas.getOrPut(banda) { mutableListOf() } += Pico(numFft, m.toInt(), binCorregido)
                }
            }
            inicio += 128
        }
        val numMuestras = inicio
        return "data:audio/vnd.shazam.sig;base64," + android.util.Base64.encodeToString(binario(bandas, numMuestras), android.util.Base64.NO_WRAP) to
            (numMuestras * 1000L / 16000).toInt()
    }

    private fun le32(o: ByteArrayOutputStream, v: Long) {
        o.write((v and 0xff).toInt()); o.write(((v shr 8) and 0xff).toInt()); o.write(((v shr 16) and 0xff).toInt()); o.write(((v shr 24) and 0xff).toInt())
    }

    private fun le16(o: ByteArrayOutputStream, v: Int) {
        o.write(v and 0xff); o.write((v shr 8) and 0xff)
    }

    private fun binario(bandas: Map<Int, List<Pico>>, numMuestras: Int): ByteArray {
        val contenido = ByteArrayOutputStream()
        for ((banda, picos) in bandas) {
            val p = ByteArrayOutputStream()
            var anterior = 0
            for (pico in picos) {
                if (pico.fft - anterior >= 255) {
                    p.write(0xff)
                    le32(p, pico.fft.toLong())
                    anterior = pico.fft
                }
                p.write(pico.fft - anterior)
                le16(p, pico.magnitud)
                le16(p, pico.bin)
                anterior = pico.fft
            }
            val bytes = p.toByteArray()
            le32(contenido, 0x60030040L + banda)
            le32(contenido, bytes.size.toLong())
            contenido.write(bytes)
            repeat((4 - bytes.size % 4) % 4) { contenido.write(0) }
        }
        val cuerpo = contenido.toByteArray()
        val buf = ByteBuffer.allocate(48 + 8 + cuerpo.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(0xcafe2580.toInt())           // magic1
        buf.putInt(0)                            // crc32 (se llena abajo)
        buf.putInt(cuerpo.size + 8)              // tamaño sin encabezado
        buf.putInt(0x94119c00.toInt())           // magic2
        buf.putInt(0); buf.putInt(0); buf.putInt(0)
        buf.putInt(3 shl 27)                     // 16 kHz
        buf.putInt(0); buf.putInt(0)
        buf.putInt((numMuestras + 16000 * 0.24).toInt())
        buf.putInt((15 shl 19) + 0x40000)
        buf.putInt(0x40000000)
        buf.putInt(cuerpo.size + 8)
        buf.put(cuerpo)
        val todo = buf.array()
        val crc = CRC32().apply { update(todo, 8, todo.size - 8) }.value
        ByteBuffer.wrap(todo, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc.toInt())
        return todo
    }

    /** FFT compleja en el lugar (radix 2), n = 2048. */
    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var largo = 2
        while (largo <= n) {
            val ang = -2 * PI / largo
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                for (k in 0 until largo / 2) {
                    val ar = re[i + k + largo / 2] * cr - im[i + k + largo / 2] * ci
                    val ai = re[i + k + largo / 2] * ci + im[i + k + largo / 2] * cr
                    re[i + k + largo / 2] = re[i + k] - ar
                    im[i + k + largo / 2] = im[i + k] - ai
                    re[i + k] += ar
                    im[i + k] += ai
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nr
                }
                i += largo
            }
            largo = largo shl 1
        }
    }
}
