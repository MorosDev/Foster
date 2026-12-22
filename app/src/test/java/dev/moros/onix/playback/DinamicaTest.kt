package dev.moros.onix.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ToInt16PcmAudioProcessor
import com.google.common.collect.ImmutableList
import dev.moros.onix.data.AjustesEq
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class DinamicaTest {
    private val fs = 48_000
    private fun amp(db: Float) = 32768f * 10f.pow(db / 20f)
    private fun tono(k: Int, db: Float, hz: Double = 1000.0) = (amp(db) * sin(2 * PI * hz * k / fs)).toFloat()
    private fun noche(n: Nocturno) = CurvaFoster(emptyList(), 0f, 0f, 1f, compensar = false, nocturno = n)
    private fun con(c: Compresor) = CurvaFoster(emptyList(), 0f, 0f, 1f, compensar = false, compresor = c)

    /** Ganancia en dB (salida contra entrada) del último segundo de cada tramo (segundos, nivel). */
    private fun ganancias(m: MotorFoster, curva: CurvaFoster, ref: Float, tramos: List<Pair<Int, Float>>): List<Double> {
        var k = 0
        return tramos.map { (s, db) ->
            var e = 0.0
            var x = 0.0
            repeat(s * fs) { j ->
                if (j % 1024 == 0) m.ajustar(curva, ref)
                val v = tono(k++, db)
                m.procesar(v, v)
                if (j >= (s - 1) * fs) { e += v * v; x += m.izquierda * m.izquierda }
            }
            10 * log10(x / e)
        }
    }

    @Test fun laRodillaEsContinuaYRespetaLaProporcion() {
        assertEquals(0f, reduccionDb(-10f, 4f), 0f)
        assertEquals(9f, reduccionDb(12f, 4f), 1e-4f)
        var antes = 0f
        for (i in -100..200) {
            val r = reduccionDb(i / 10f, 4f)
            assertTrue(r >= antes && r - antes < 0.09f)
            antes = r
        }
    }

    @Test fun elCompresorAcercaLoFuerteALoSuave() {
        val c = Compresor(true, -20f, 4f, 5f, 100f)
        val (fuerte, suave) = ganancias(MotorFoster(fs), con(c), Float.NaN, listOf(4 to -6f, 3 to -30f))
        // 14 dB arriba del umbral con 4:1 son 10.5 dB menos de distancia.
        assertEquals(10.5, suave - fuerte, 0.6)
    }

    @Test fun elCompresorNoCambiaElVolumenDeUnPasajeFuerte() {
        for (c in listOf(Compresor(true), Compresor(true, -30f, 8f, 1f, 60f), Compresor(true, -6f, 2f))) {
            val m = MotorFoster(fs)
            for (g in ganancias(m, con(c), Float.NaN, listOf(1 to -6f, 6 to -6f))) assertEquals(0.0, g, 0.5)
        }
    }

    @Test fun elNocturnoSubeLoBajitoYBajaLoFuerte() {
        // Un tono de 1 kHz en los dos canales mide casi lo mismo en LUFS que en dBFS de pico.
        for (n in Nocturno.entries.drop(1)) {
            val (normal, bajito, fuerte) = ganancias(MotorFoster(fs), noche(n), -14f, listOf(6 to -14f, 12 to -28f, 6 to -4f))
            assertEquals(n.name, 0.0, normal, 0.3)
            assertTrue("$n $bajito", bajito > 0.6 * n.sube && bajito <= n.sube + 0.1)
            assertTrue("$n $fuerte", fuerte < -0.8 && fuerte > -n.baja - 6)
        }
    }

    @Test fun elNocturnoAprendeUnaCancionSinMedir() {
        // Una canción que suena toda igual de bajita no se toca aunque nadie la haya medido.
        val g = ganancias(MotorFoster(fs), noche(Nocturno.FUERTE), Float.NaN, listOf(60 to -24f))
        assertEquals(0.0, g.last(), 1.5)
    }

    @Test fun elSilencioNoLevantaElRuido() {
        val (_, ruido) = ganancias(MotorFoster(fs), noche(Nocturno.FUERTE), -14f, listOf(2 to -14f, 3 to -70f))
        assertEquals(0.0, ruido, 0.5)
    }

    @Test fun conservaElCentroYLaDiferenciaEntreLados() {
        val m = MotorFoster(fs)
        val curva = CurvaFoster(emptyList(), 0f, 0f, 1f, compensar = false, nocturno = Nocturno.FUERTE, compresor = Compresor(true, -24f, 6f))
        repeat(fs) { k ->
            if (k % 1024 == 0) m.ajustar(curva)
            val v = tono(k, -10f)
            m.procesar(v, v / 2)
            assertEquals(m.izquierda / 2, m.derecha, abs(m.izquierda) * 1e-4f + 1e-3f)
        }
    }

    @Test fun prenderYApagarNoTruenaYVuelveAlOriginal() {
        val m = MotorFoster(fs)
        val fuerte = CurvaFoster(emptyList(), 0f, 0f, 1f, compensar = false, nocturno = Nocturno.FUERTE, compresor = Compresor(true, -30f, 8f, 1f, 40f))
        // Una rampa de baja frecuencia: cualquier escalón de ganancia se ve como un salto entre muestras.
        val maximo = amp(-8f) * 2 * PI.toFloat() * 60 / fs * 1.6f
        var previa = 0f
        repeat(8 * fs) { k ->
            if (k % 512 == 0) m.ajustar(if ((k / fs) % 2 == 0) CurvaFoster.neutra else fuerte, -12f)
            val v = tono(k, -8f, 60.0)
            m.procesar(v, v)
            if (k > 0) assertTrue("salto en $k", abs(m.izquierda - previa) < maximo)
            previa = m.izquierda
        }
        repeat(fs) { m.ajustar(CurvaFoster.neutra); m.procesar(100f, 100f) }
        assertFalse(m.activo)
        assertEquals(100f, m.izquierda, 0f)
    }

    @Test fun nuncaPasaDelTopeNiDaValoresInvalidos() {
        val m = MotorFoster(fs)
        val curva = CurvaFoster(List(5) { 12f }, 0f, 1f, 2f, compensar = false, nocturno = Nocturno.FUERTE,
            compresor = Compresor(true, Float.NaN, 0f, -5f, Float.POSITIVE_INFINITY))
        repeat(3 * fs) { k ->
            if (k % 1024 == 0) m.ajustar(curva, if (k > fs) -9f else Float.NaN)
            val v = if ((k / 4800) % 3 == 0) 0f else if (k % 2 == 0) 32767f else -32768f
            m.procesar(v, -v)
            assertTrue(m.izquierda.isFinite() && abs(m.izquierda) <= 32768f)
        }
    }

    @Test fun losArchivosDe24BitsPasanPorFosterAudio() {
        // El reproductor los convierte a 16 bits antes de nuestros efectos (así arma Media3 su cadena).
        val balance = Balance()
        balance.curva = CurvaFoster(emptyList(), -6f, 0f, 1f, compensar = false)
        val cadena = AudioProcessingPipeline(ImmutableList.of<AudioProcessor>(ToInt16PcmAudioProcessor(), balance))
        val sale = cadena.configure(AudioProcessor.AudioFormat(96_000, 2, C.ENCODING_PCM_24BIT))
        cadena.flush()
        assertEquals(C.ENCODING_PCM_16BIT, sale.encoding)
        assertTrue(cadena.isOperational)
        val entrada = ByteBuffer.allocateDirect(6 * 256).order(ByteOrder.LITTLE_ENDIAN)
        repeat(512) { entrada.put(0).put(0).put(0x20) } // 0x2000 en 16 bits
        entrada.flip()
        cadena.queueInput(entrada)
        assertEquals(8192 * 10.0.pow(-6 / 20.0), cadena.output.short.toDouble(), 2.0)
    }

    @Test fun losPerfilesGuardanElCompresorPeroNoElNocturno() {
        val a = AjustesEq(nocturno = 2, compresor = Compresor(true, -30f, 5f))
        val perfil = a.perfil("Noche")
        val otro = AjustesEq(nocturno = 1).aplicar(perfil)
        assertEquals(Compresor(true, -30f, 5f), otro.compresor)
        assertEquals(1, otro.nocturno)
        // Ajustes guardados antes de que existieran.
        val json = Json { ignoreUnknownKeys = true }
        val viejo = json.decodeFromString(AjustesEq.serializer(), """{"activo":true,"nocturno":9}""")
        assertFalse(viejo.compresor.activo)
        assertEquals(Nocturno.APAGADO, viejo.modoNocturno)
        assertFalse(a.aplicar(perfil.copy(compresor = null)).compresor.activo)
    }

    @Test fun costoDeProceso() {
        fun ms(c: CurvaFoster): Double {
            val m = MotorFoster(fs)
            var t = Double.MAX_VALUE
            repeat(6) {
                val t0 = System.nanoTime()
                repeat(5 * fs) { k -> if (k % 1024 == 0) m.ajustar(c, -14f); m.procesar((k * 37 % 9000).toFloat(), (k * 91 % 7000).toFloat()) }
                t = minOf(t, (System.nanoTime() - t0) / 5e6)
            }
            return t
        }
        println("COSTO ms por segundo de audio: eq5=${ms(CurvaFoster(List(5) { 3f }, 0f, 0f, 1f))} nocturno=${ms(noche(Nocturno.MEDIO))} compresor=${ms(con(Compresor(true)))}")
    }
}
