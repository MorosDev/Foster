package dev.moros.onix.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessingPipeline
import com.google.common.collect.ImmutableList
import dev.moros.onix.data.AjustesEq
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

class PicoRealTest {
    private fun balance(fs: Int = 48000, canales: Int = 2, positivo: Float = 1f) = Balance().apply {
        realcePcm = positivo
        configurar(this, fs, canales)
    }

    private fun configurar(b: Balance, fs: Int, canales: Int) {
        b.configure(AudioProcessor.AudioFormat(fs, canales, C.ENCODING_PCM_16BIT))
        b.flush()
    }

    private fun Balance.procesar(datos: ShortArray, fin: Boolean = true): ShortArray {
        val pcm = ByteBuffer.allocateDirect(datos.size * 2).order(ByteOrder.nativeOrder())
        pcm.asShortBuffer().put(datos)
        queueInput(pcm)
        val salida = mutableListOf<Short>()
        fun leer() {
            val b = output
            while (b.hasRemaining()) salida.add(b.short)
        }
        leer()
        if (fin) {
            queueEndOfStream()
            leer()
            assertTrue(isEnded)
        }
        return salida.toShortArray()
    }

    @Test fun detectaElPicoEntreMuestrasEnContrafaseYLoLimita() {
        for (fs in listOf(44100, 48000, 96000)) {
            val entrada = ShortArray(4096) { j ->
                val i = j / 2
                val v = if (i % 4 < 2) 29000 else -29000
                (if (j % 2 == 0) v else -v).toShort()
            }
            val salida = balance(fs).procesar(entrada)
            assertEquals(entrada.size, salida.size)
            val antes = DetectorPicoReal()
            val despues = DetectorPicoReal()
            var maxA = 0f
            var maxB = 0f
            for (j in entrada.indices step 2) {
                val a = entrada[j].toFloat()
                val b = salida[j].toFloat()
                maxA = max(maxA, antes.agregar(a, -a))
                maxB = max(maxB, despues.agregar(b, -b))
                assertEquals(-salida[j].toInt(), salida[j + 1].toInt())
            }
            assertTrue(maxA > 40000f)
            assertTrue(maxB in 25000f..29205f)
            assertTrue(LimitadorPicoReal(fs).retardo * 1000.0 / fs < 2.3)
        }
    }

    @Test fun conservaElInicioYElFinalInclusoConMenosDeUnaVentana() {
        for (n in listOf(1, 37, 103, 104, 105, 300)) {
            val muestras = ShortArray(n) { (it * 8 + 50).toShort() }
            val salida = balance(canales = 1).procesar(muestras)
            assertArrayEquals(ShortArray(n * 2) { muestras[it / 2] }, salida)
        }
    }

    @Test fun alDesactivarSeEntregaLaColaSinPerderNiDuplicarMuestras() {
        val b = balance()
        val entrada = ShortArray(600) { it.toShort() }
        val a = b.procesar(entrada, false)
        b.realcePcm = 0f
        val fin = shortArrayOf(50, 80)
        assertArrayEquals(entrada + fin, a + b.procesar(fin))
    }

    @Test fun saltarDescartaElHistorialSinAfectarAlOtroMotor() {
        val a = balance()
        val b = balance()
        val anterior = ShortArray(50) { 20000 }
        assertTrue(a.procesar(anterior, false).isEmpty())
        assertTrue(b.procesar(anterior, false).isEmpty())
        a.flush()
        val silencio = ShortArray(500)
        assertArrayEquals(silencio, a.procesar(silencio))
        assertArrayEquals(anterior + silencio, b.procesar(silencio))
    }

    @Test fun elRealcePositivoPasaPorElLimitadorYConservaElBalance() {
        val b = balance(positivo = 2f)
        val entrada = ShortArray(4000) { if (it % 2 == 0) 23000 else 11500 }
        val salida = b.procesar(entrada)
        assertTrue(salida.max() in 20000..29205)
        for (j in salida.indices step 2) assertTrue(abs(salida[j] - 2 * salida[j + 1]) <= 1)
    }

    @Test fun elMedidorDistingueLaVentanaDeTresSegundosDelNivelIntegrado() {
        val m = MedidorSonoridad(48000)
        repeat(48000 * 4) {
            val x = (0.1 * sin(it * PI / 24)).toFloat()
            m.agregar(x, x)
        }
        assertEquals(-20.0, m.corto, 0.1)
        repeat(48000 * 3) { m.agregar(0f, 0f) }
        assertTrue(!m.corto.isFinite() || m.corto < -70)
        assertEquals(-20.0, m.lufs()!!, 0.3)
    }

    @Test fun objetivoPredeterminadoYTopesSeConservan() {
        assertFalse(AjustesEq().picoReal)
        assertEquals(-14, AjustesEq().objetivoLufs)
        assertEquals(-5f, VolumenParejo.correccion(-9f, -14))
        assertEquals(-9f, VolumenParejo.correccion(-9f, -18))
        assertEquals(3f, VolumenParejo.correccion(-40f, -12))
        assertEquals(-12f, VolumenParejo.correccion(-3f, -20))
    }

    @Test fun media3EntregaLaUltimaMuestraInclusoEnBloquesPequenos() {
        val b = balance()
        val cadena = AudioProcessingPipeline(ImmutableList.of<AudioProcessor>(b))
        cadena.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        cadena.flush()
        val salida = mutableListOf<Short>()
        fun leer() {
            val datos = cadena.output
            while (datos.hasRemaining()) salida.add(datos.short)
        }
        repeat(17) { bloque ->
            val entrada = ByteBuffer.allocateDirect(40).order(ByteOrder.nativeOrder())
            repeat(20) { entrada.putShort((bloque * 20 + it).toShort()) }
            entrada.flip()
            cadena.queueInput(entrada)
            assertFalse(entrada.hasRemaining())
            leer()
        }
        cadena.queueEndOfStream()
        repeat(3) { leer() }
        assertTrue(cadena.isEnded)
        assertArrayEquals(ShortArray(340) { it.toShort() }, salida.toShortArray())
    }

    @Test fun ocultarEstudioConservaAcumuladosSinMedirElIntervaloOculto() {
        val b = balance()
        LecturaEstudio.principal = b
        LecturaEstudio.sesion = Any()
        try {
            val tono = ShortArray(9600) { (sin(PI * (it / 2) / 24) * 12000).roundToInt().toShort() }
            // La primera cresta ya exige limitación. El máximo debe sobrevivir a la pausa.
            b.procesar(ShortArray(9600) { if (it % 8 < 4) 32000 else -32000 }, fin = false)
            repeat(32) { b.procesar(tono, fin = false) }
            val m = b.lectura!!
            val antes = m.sonoridad.muestras
            val integrada = m.sonoridad.lufs()!!
            val pico = m.pico
            val minima = m.minima
            assertTrue(m.sonoridad.corto.isFinite())
            LecturaEstudio.sesion = null
            b.procesar(ShortArray(9600) { 32767 }, fin = false)
            b.procesar(ShortArray(9600), fin = false)
            assertEquals(antes, m.sonoridad.muestras)
            assertTrue(minima < 1f)
            assertEquals(minima, m.minima, 0f)
            assertEquals(pico, m.pico, 0f)
            LecturaEstudio.sesion = Any()
            b.procesar(ShortArray(9600), fin = false)
            assertSame(m, b.lectura)
            assertEquals(antes + 4800, m.sonoridad.muestras)
            assertEquals(integrada, m.sonoridad.lufs()!!, 0.0)
            assertEquals(pico, m.pico, 0f)
            assertEquals(minima, m.minima, 0f)
            assertTrue(m.sonoridad.corto.isNaN())
            LecturaEstudio.sesion = null
            b.procesar(tono)
            assertEquals(antes + 4800, m.sonoridad.muestras)
            b.flush()
            assertNull(b.lectura)
        } finally {
            LecturaEstudio.sesion = null
            LecturaEstudio.principal = null
        }
    }

    @Test fun medidorObservaSoloLaSalidaProtegidaDelPrincipal() {
        val a = balance(positivo = 2f)
        val b = balance()
        val datos = ShortArray(4000) { if (it % 8 < 4) 18000 else -18000 }
        LecturaEstudio.principal = a
        LecturaEstudio.sesion = Any()
        try {
            b.procesar(datos)
            assertNull(b.lectura)
            a.procesar(datos)
            val m = a.lectura!!
            assertEquals(2000L, m.sonoridad.muestras)
            assertTrue(m.pico in 0.75f..0.892f)
            assertTrue(m.minima < 0.7f)
            a.reiniciarLectura()
            assertNull(a.lectura)
        } finally {
            LecturaEstudio.sesion = null
            LecturaEstudio.principal = null
        }
    }
}
