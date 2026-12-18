package dev.moros.onix.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Temporizador para apagar la música. La pantalla lo pone y el servicio lo cumple (viven en el mismo proceso),
 * así funciona aunque cierres la app. Al llegar la hora el volumen baja poco a poco (8 s) y se pausa.
 */
object Temporizador {
    /** Hora (ms) en que se apaga, o null. */
    private val _fin = MutableStateFlow<Long?>(null)
    val fin: StateFlow<Long?> = _fin

    /** Apagar al terminar la canción que suena. */
    private val _alTerminarCancion = MutableStateFlow(false)
    val alTerminarCancion: StateFlow<Boolean> = _alTerminarCancion

    fun enMinutos(min: Int) {
        _alTerminarCancion.value = false
        _fin.value = System.currentTimeMillis() + min * 60_000L
    }

    fun alTerminarEsta() {
        _fin.value = null
        _alTerminarCancion.value = true
    }

    fun quitar() {
        _fin.value = null
        _alTerminarCancion.value = false
    }

    val activo: Boolean get() = _fin.value != null || _alTerminarCancion.value
}
