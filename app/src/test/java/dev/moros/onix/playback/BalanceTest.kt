package dev.moros.onix.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import com.google.common.collect.ImmutableList
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class BalanceTest {
    @Test fun media3PuedePedirSalidaAntesDeLaPrimeraMuestraYTrasReiniciar() {
        val balance = Balance()
        val cadena = AudioProcessingPipeline(ImmutableList.of<AudioProcessor>(balance))
        val formato = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        repeat(3) {
            cadena.configure(formato)
            cadena.flush()
            assertTrue(cadena.isOperational)
            // DefaultAudioSink consulta getOutput() antes de enviar el primer bloque de PCM.
            assertFalse(cadena.output.hasRemaining())
            cadena.queueInput(AudioProcessor.EMPTY_BUFFER)
            assertFalse(cadena.output.hasRemaining())
            val muestras = byteArrayOf(0, 1, 2, 3, -1, 0, 4, 5)
            val entrada = ByteBuffer.allocateDirect(muestras.size).order(ByteOrder.nativeOrder())
            entrada.put(muestras)
            entrada.flip()
            cadena.queueInput(entrada)
            assertFalse(entrada.hasRemaining())
            val salida = ByteArray(muestras.size)
            cadena.output.get(salida)
            assertArrayEquals(muestras, salida)
            assertFalse(cadena.output.hasRemaining())
            cadena.queueEndOfStream()
            assertTrue(cadena.isEnded)
            cadena.reset()
        }
    }

    @Test fun ignoraVaciosConYsinFiltroYConservaElBalance() {
        val balance = Balance()
        balance.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        balance.flush()
        for (recorte in listOf(0f, 0.82f, 0f)) {
            balance.recorte = recorte
            balance.queueInput(AudioProcessor.EMPTY_BUFFER)
            assertFalse(balance.output.hasRemaining())
        }
        balance.valor = -0.5f
        val entrada = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        entrada.putShort(1000).putShort(-2000)
        entrada.flip()
        balance.queueInput(entrada)
        val salida = balance.output
        assertEquals(1000, salida.short.toInt())
        assertEquals(-1000, salida.short.toInt())
    }

    @Test fun fosterProcesaAmbosCanalesYRespetaBalanceAutomixYReinicio() {
        val balance = Balance()
        balance.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        balance.flush()
        balance.curva = CurvaFoster(emptyList(), 0f, 0f, 0f)
        balance.valor = -0.5f
        fun bloque(l: Short, r: Short): Pair<Int, Int> {
            val entrada = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder())
            repeat(1024) { entrada.putShort(l).putShort(r) }
            entrada.flip()
            balance.queueInput(entrada)
            val salida = balance.output
            assertEquals(4096, salida.remaining())
            salida.position(4092)
            return salida.short.toInt() to salida.short.toInt()
        }
        assertEquals(2000 to 1000, bloque(6000, -2000))
        balance.recorte = 0.8f
        val conRecorte = bloque(6000, -2000)
        assertTrue(conRecorte.first in 1..1999)
        assertEquals(conRecorte.first / 2.0, conRecorte.second.toDouble(), 1.0)
        balance.curva = CurvaFoster(List(5) { 6f }, 0f, 1f, 1.2f)
        bloque(30000, 10000)
        balance.flush()
        assertEquals(0 to 0, bloque(0, 0))
        balance.reset()
    }

    @Test fun monoSaleDuplicadoYConLaCurvaDesdeElPrimerFotogramaTrasCadaSalto() {
        val b = Balance()
        val cadena = AudioProcessingPipeline(ImmutableList.of<AudioProcessor>(b))
        val salida = cadena.configure(AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_16BIT))
        assertEquals(2, salida.channelCount)
        for (db in listOf(0f, -12f, -12f)) {
            cadena.flush()
            b.curva = CurvaFoster(emptyList(), db, 0f, 1f)
            val entrada = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
            entrada.putShort(10000).putShort(-10000)
            entrada.flip()
            cadena.queueInput(entrada)
            assertFalse(entrada.hasRemaining())
            val datos = cadena.output
            assertEquals(8, datos.remaining())
            val valor = if (db == 0f) 10000 else 2512
            for (esperado in listOf(valor, valor, -valor, -valor)) assertEquals(esperado, datos.short.toInt())
        }
    }

    @Test fun rechazaMulticanalYFlotanteSinForzarConversion() {
        val b = Balance()
        for ((n, tipo) in listOf(1 to C.ENCODING_PCM_FLOAT, 6 to C.ENCODING_PCM_16BIT, 2 to C.ENCODING_PCM_FLOAT)) {
            assertEquals(AudioProcessor.AudioFormat.NOT_SET, b.configure(AudioProcessor.AudioFormat(48000, n, tipo)))
        }
    }

    @Test fun preferenciasAntiguasSiguenEnAndroidYLasCurvasManualesNoSePisan() {
        val json = kotlinx.serialization.json.Json
        val eq = dev.moros.onix.data.Ecualizador
        val anterior = json.decodeFromString(dev.moros.onix.data.AjustesEq.serializer(),
            """{"activo":true,"preset":"Tuyo","tuyo":[1.0,2.0,3.0],"graves":0.3}""")
        assertFalse(anterior.foster)
        assertTrue(anterior.compensar)
        val formato = dev.moros.onix.data.AjustesEq.serializer()
        val manual = json.encodeToString(formato, anterior.copy(compensar = false))
        assertFalse(json.decodeFromString(formato, manual).compensar)
        val b = dev.moros.onix.data.BandasEq(listOf(100, 900, 14000), -15f, 15f)
        val propio = eq.elegirMotor(anterior, true, b)
        assertEquals(5, eq.nivelesActuales(propio).size)
        val modificado = propio.copy(tuyoFoster = List(5) { -3f }, previoDb = -2f, amplitud = 1.25f)
        val android = eq.elegirMotor(modificado, false, b)
        assertEquals(anterior.tuyo, eq.nivelesActuales(android, b))
        assertEquals(modificado, eq.elegirMotor(android, true, b))
        val guardado = json.encodeToString(dev.moros.onix.data.AjustesEq.serializer(), modificado)
        assertEquals(modificado, json.decodeFromString(dev.moros.onix.data.AjustesEq.serializer(), guardado))
    }

    @Test fun recuperaPerfilCompletoSinModificarLaCurvaDeAndroid() {
        val base = dev.moros.onix.data.AjustesEq(foster = true, activo = true, tuyo = listOf(1f, 2f))
        val c = CurvaPro(0, listOf(BandaPro(512, -2.5f, 4.25f), BandaPro(8000, 5f, activa = false)))
        val a = base.conCurva(c).copy(compensar = true, amplitud = 1.33f, balance = -0.1f, previoDb = -1f, graves = 0.35f)
        val perfil = a.perfil("Audífonos")
        val json = kotlinx.serialization.json.Json
        val formato = dev.moros.onix.data.AjustesEq.serializer()
        val guardado = json.encodeToString(formato, base.copy(perfiles = listOf(perfil)))
        val cargado = json.decodeFromString(formato, guardado)
        val restaurado = cargado.aplicar(cargado.perfiles.single())
        assertEquals(perfil, restaurado.perfil("Audífonos"))
        assertEquals(base.tuyo, restaurado.tuyo)
        assertEquals(5, restaurado.conCurva(CurvaPro.crear(5)).curvaFoster().puntos.size)
    }

    @Test fun alCambiarFrecuenciaSeIniciaOtraMedicion() {
        val balance = Balance()
        balance.tomarMedida(true)
        for (fs in listOf(44100, 48000, 96000)) {
            balance.configure(AudioProcessor.AudioFormat(fs, 2, C.ENCODING_PCM_16BIT))
            balance.flush()
            balance.queueInput(ByteBuffer.allocateDirect(40).order(ByteOrder.nativeOrder()))
            balance.output
        }
        val medida = balance.tomarMedida(false)!!
        assertEquals(96000, medida.fs)
        assertEquals(10L, medida.muestras)
    }
}
