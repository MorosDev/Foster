package dev.moros.onix.playback

import android.content.Context
import android.media.AudioDeviceInfo
import dev.moros.onix.data.AjustesEq
import dev.moros.onix.data.Ecualizador
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Por dónde suena la música. La clave no usa el id de Android (cambia en cada conexión) sino el tipo
 * y, en Bluetooth y USB, el nombre del aparato: así tus audífonos se reconocen cada vez que los conectas.
 */
internal data class SalidaAudio(val clave: String, val nombre: String, val audifonos: Boolean) {
    companion object {
        fun de(d: AudioDeviceInfo): SalidaAudio {
            val producto = d.productName?.toString()?.trim().orEmpty()
            return when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_HEARING_AID ->
                    SalidaAudio("bt:" + producto.ifBlank { "bluetooth" }, producto.ifBlank { "Bluetooth" }, true)
                AudioDeviceInfo.TYPE_BLE_SPEAKER ->
                    SalidaAudio("bt:" + producto.ifBlank { "bocina" }, producto.ifBlank { "Bocina Bluetooth" }, false)
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE ->
                    SalidaAudio("altavoz", "Bocina del celular", false)
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> SalidaAudio("auricular", "Auricular del celular", false)
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET ->
                    SalidaAudio("cable", "Audífonos de cable", true)
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY ->
                    SalidaAudio("usb:" + producto.ifBlank { "usb" }, producto.ifBlank { "USB" }, true)
                else -> SalidaAudio("otro:${d.type}", producto.ifBlank { "Otra salida" }, false)
            }
        }
    }
}

/** Lo publica el servicio y lo leen los efectos y el estudio (mismo proceso). */
internal object EstadoSalida {
    private val _actual = MutableStateFlow<SalidaAudio?>(null)
    val actual: StateFlow<SalidaAudio?> = _actual.asStateFlow()
    private val _bajito = MutableStateFlow(0f)
    /** 0 = volumen normal o alto; 1 = el celular casi al mínimo. */
    val bajito: StateFlow<Float> = _bajito.asStateFlow()

    /**
     * Android no dice cuántos dB baja cada paso, pero en todos los celulares la mitad de abajo de la barra es
     * donde el oído pierde graves y agudos. Se redondea a pasos de 5 % para no recalcular la curva por nada.
     */
    fun publicarVolumen(fraccion: Float) {
        val k = ((0.5f - fraccion) / 0.4f).coerceIn(0f, 1f)
        _bajito.value = (k * 20).toInt() / 20f
    }

    fun publicarSalida(context: Context, salida: SalidaAudio) {
        val anterior = _actual.value
        if (anterior == salida) return
        _actual.value = salida
        PerfilPorSalida.alCambiar(context, anterior, salida)
    }
}

/** Cada salida puede tener su perfil de Foster Audio. Lo de antes se guarda y regresa solo. */
internal object PerfilPorSalida {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("ecualizador", Context.MODE_PRIVATE)

    private fun perfilDe(a: AjustesEq, clave: String?) =
        clave?.let { a.porSalida[it] }?.let { n -> a.perfiles.firstOrNull { it.nombre == n } }

    fun alCambiar(context: Context, anterior: SalidaAudio?, nueva: SalidaAudio) {
        // Si Foster se cerró con los audífonos puestos y abre con la bocina, la última salida sigue
        // guardada: así se sabe que hay que regresar a lo de antes.
        val antes = anterior?.clave ?: prefs(context).getString("ultima_salida", null)
        prefs(context).edit().putString("ultima_salida", nueva.clave).apply()
        if (antes == nueva.clave) return
        Ecualizador.cargar(context)
        val a = Ecualizador.ajustes.value
        val habiaPerfil = perfilDe(a, antes) != null
        val perfil = perfilDe(a, nueva.clave)
        when {
            perfil != null -> Ecualizador.cambiar(context) {
                val respaldo = if (habiaPerfil) it.respaldoSalida ?: it.respaldo() else it.respaldo()
                it.aplicar(perfil).copy(respaldoSalida = respaldo)
            }
            habiaPerfil && a.respaldoSalida != null -> Ecualizador.cambiar(context) {
                val r = it.respaldoSalida ?: return@cambiar it
                it.restaurar(r).copy(respaldoSalida = null)
            }
        }
    }

    /** Desde el estudio: esta salida usa [nombre] (o ninguno). Se aplica en ese momento. */
    fun asignar(context: Context, salida: SalidaAudio, nombre: String?) = Ecualizador.cambiar(context) { a ->
        val tenia = perfilDe(a, salida.clave) != null
        val mapa = if (nombre == null) a.porSalida - salida.clave else a.porSalida + (salida.clave to nombre)
        val perfil = nombre?.let { n -> a.perfiles.firstOrNull { it.nombre == n } }
        when {
            perfil != null -> a.aplicar(perfil).copy(porSalida = mapa,
                respaldoSalida = if (tenia) a.respaldoSalida ?: a.respaldo() else a.respaldo())
            tenia && a.respaldoSalida != null -> a.restaurar(a.respaldoSalida).copy(porSalida = mapa, respaldoSalida = null)
            else -> a.copy(porSalida = mapa)
        }
    }
}
