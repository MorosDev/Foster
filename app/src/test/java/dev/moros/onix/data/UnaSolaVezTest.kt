package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class UnaSolaVezTest {
    @Test fun dosALaVezTraenUnaSola() {
        val pedidos = AtomicInteger()
        val caja = UnaSolaVez<String>()
        val salida = CountDownLatch(1)
        val r = arrayOfNulls<String>(6)
        val hilos = r.indices.map { i ->
            thread { salida.await(); r[i] = caja.traer("abc") { pedidos.incrementAndGet(); Thread.sleep(50); "video" } }
        }
        salida.countDown()
        hilos.forEach { it.join() }
        assertEquals(List(6) { "video" }, r.toList())
        assertEquals(1, pedidos.get())
    }

    @Test fun cadaClaveTraeLoSuyo() {
        val caja = UnaSolaVez<String>()
        assertEquals("1", caja.traer("a") { "1" })
        assertEquals("2", caja.traer("b") { "2" })
        assertEquals("1", caja.traer("a") { "otro" })
    }

    @Test fun unFalloSeVuelveAIntentar() {
        val caja = UnaSolaVez<String>()
        assertNull(caja.traer("a") { null })
        assertEquals("ya", caja.traer("a") { "ya" })
    }
}
