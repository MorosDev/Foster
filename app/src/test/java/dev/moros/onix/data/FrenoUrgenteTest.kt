package dev.moros.onix.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Al pasar canciones rápido, la que ya quieres oír puede ir a medio pedir de fondo: el freno tiene que soltarla. */
class FrenoUrgenteTest {
    private val url = "https://music.youtube.com/youtubei/v1/player"

    @Test fun `lo de fondo deja de esperar en cuanto lo pides tu`() {
        repeat(40) { ContadorYt.antesDePedir(url) }
        val urge = AtomicBoolean(false)
        val salio = CountDownLatch(1)
        thread(isDaemon = true) {
            ContadorYt.comoFondo(true) { ContadorYt.mientrasNoUrja({ urge.get() }) { ContadorYt.antesDePedir(url) } }
            salio.countDown()
        }
        assertTrue("con tantos pedidos, lo de fondo espera", !salio.await(600, TimeUnit.MILLISECONDS))
        urge.set(true)
        assertTrue("pero ya no si urge", salio.await(1_500, TimeUnit.MILLISECONDS))
    }
}
