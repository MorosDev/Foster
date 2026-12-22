package dev.moros.onix.playback

import java.nio.ByteBuffer
import kotlin.math.max

/** Solo se mide el PCM del reproductor principal mientras se ve el estudio. */
internal object LecturaEstudio {
    @Volatile var principal: Balance? = null
    @Volatile var sesion: Any? = null
}

internal class MedidorSalida(fs: Int, sesion: Any, val protegida: Boolean) {
    @Volatile var sesion = sesion
        private set
    private var detector = DetectorPicoReal()
    val sonoridad = MedidorSonoridad(fs)
    @Volatile var pico = 0f
        private set
    @Volatile var minima = 1f
        private set

    fun reanudar(nueva: Any) {
        if (sesion === nueva) return
        detector = DetectorPicoReal()
        sonoridad.nuevoTramo()
        sesion = nueva
    }

    fun registrarGanancia(g: Float) {
        if (g < minima) minima = g
    }

    // Reconstruye el borde final del filtro sin sumar silencio al cálculo de LUFS.
    fun terminar() {
        var maximo = pico
        repeat(DetectorPicoReal.N) { maximo = max(maximo, detector.agregar(0f, 0f)) }
        pico = maximo
    }

    fun recibir(pcm: ByteBuffer) {
        var pos = pcm.position()
        var maximo = pico
        while (pos + 4 <= pcm.limit()) {
            val i = pcm.getShort(pos) / 32768f
            val d = pcm.getShort(pos + 2) / 32768f
            maximo = max(maximo, detector.agregar(i, d))
            sonoridad.agregar(i, d)
            pos += 4
        }
        pico = maximo
    }
}
