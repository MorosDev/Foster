package dev.moros.onix.playback

import android.content.Context
import android.media.AudioDeviceInfo
import dev.moros.onix.data.AjustesEq
import dev.moros.onix.data.Ecualizador
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TipoSalida(val titulo: String) {
    AUDIFONOS("Audífonos"), BOCINA("Bocina"), AUTOMOVIL("Automóvil"),
}

/**
 * Por dónde suena la música. La clave no usa el id de Android (cambia en cada conexión) sino el tipo
 * y, en Bluetooth y USB, el nombre del aparato: así tus audífonos se reconocen cada vez que los conectas.
 */
internal data class SalidaAudio(val clave: String, val nombre: String, val detectado: TipoSalida? = null) {
    val externa get() = clave != "altavoz" && clave != "auricular"

    fun manual(a: AjustesEq): TipoSalida? =
        if (externa) TipoSalida.entries.find { it.name == a.tipoPorSalida[clave] } else null

    fun tipo(a: AjustesEq) = manual(a) ?: detectado

    fun elegir(a: AjustesEq, tipo: TipoSalida?): AjustesEq {
        val mapa = if (tipo == null || !externa) a.tipoPorSalida - clave else a.tipoPorSalida + (clave to tipo.name)
        return a.copy(tipoPorSalida = mapa)
    }

    companion object {
        fun de(d: AudioDeviceInfo): SalidaAudio {
            val producto = d.productName?.toString()?.trim().orEmpty()
            return when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_BROADCAST ->
                    SalidaAudio("bt:" + producto.ifBlank { "bluetooth" }, producto.ifBlank { "Bluetooth" })
                AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID ->
                    SalidaAudio("bt:" + producto.ifBlank { "bluetooth" }, producto.ifBlank { "Bluetooth" }, TipoSalida.AUDIFONOS)
                AudioDeviceInfo.TYPE_BLE_SPEAKER ->
                    SalidaAudio("bt:" + producto.ifBlank { "bocina" }, producto.ifBlank { "Bocina Bluetooth" }, TipoSalida.BOCINA)
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE ->
                    SalidaAudio("altavoz", "Bocina del celular", TipoSalida.BOCINA)
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> SalidaAudio("auricular", "Auricular del celular")
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET ->
                    SalidaAudio("cable", "Audífonos de cable", TipoSalida.AUDIFONOS)
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY ->
                    SalidaAudio("usb:" + producto.ifBlank { "usb" }, producto.ifBlank { "USB" }, TipoSalida.AUDIFONOS)
                else -> SalidaAudio("otro:${d.type}", producto.ifBlank { "Otra salida" })
            }
        }
    }
}

/** Lo publica el servicio y lo leen los efectos y el estudio (mismo proceso). */
internal object EstadoSalida {
    private val _actual = MutableStateFlow<SalidaAudio?>(null)
    val actual: StateFlow<SalidaAudio?> = _actual.asStateFlow()
    var cambioMs = 0L
        private set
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

    fun limpiar(context: Context) {
        _actual.value = null
        if (Ecualizador.ajustes.value.salidaTemporal != null) Ecualizador.cambiar(context) { it.sinSalidaTemporal() }
    }

    fun publicarSalida(context: Context, salida: SalidaAudio) {
        val anterior = _actual.value
        if (anterior == salida) return
        if (anterior?.clave != salida.clave) cambioMs = android.os.SystemClock.elapsedRealtime()
        _actual.value = salida
        PerfilPorSalida.alCambiar(context, anterior, salida)
    }
}

/** Cada salida puede tener su perfil de Foster Audio. Lo de antes se guarda y regresa solo. */
internal object PerfilPorSalida {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("ecualizador", Context.MODE_PRIVATE)

    fun cambiarSalida(actual: AjustesEq, clave: String, misma: Boolean = false): AjustesEq {
        val a = if (actual.salidaTemporal == clave) actual else actual.sinSalidaTemporal()
        val nombre = a.porSalida[clave]
        val perfil = a.perfiles.firstOrNull { it.nombre.equals(nombre, true) }
        val respaldo = a.respaldoSalida
        if (perfil == null) {
            val limpio = if (nombre == null) a else a.copy(porSalida = a.porSalida - clave)
            return respaldo?.let { limpio.restaurar(it) } ?: limpio
        }
        if (misma && respaldo != null) return a
        // Un perfil antiguo hereda los valores originales, nunca los de la salida intermedia.
        val base = respaldo?.let { a.restaurar(it) } ?: a
        return base.aplicar(perfil).copy(respaldoSalida = respaldo ?: a.respaldo())
    }

    fun alCambiar(context: Context, anterior: SalidaAudio?, nueva: SalidaAudio) {
        val antes = anterior?.clave ?: prefs(context).getString("ultima_salida", null)
        Ecualizador.cargar(context)
        Ecualizador.cambiar(context) { cambiarSalida(it, nueva.clave, antes == nueva.clave) }
        prefs(context).edit().putString("ultima_salida", nueva.clave).apply()
    }

    fun asignar(a: AjustesEq, clave: String, nombre: String?): AjustesEq {
        val perfil = a.perfiles.firstOrNull { it.nombre.equals(nombre, true) }
        val mapa = if (perfil == null) a.porSalida - clave else a.porSalida + (clave to perfil.nombre)
        return cambiarSalida(a.copy(porSalida = mapa), clave)
    }

    fun asignar(context: Context, salida: SalidaAudio, nombre: String?) = Ecualizador.cambiar(context) {
        asignar(it, salida.clave, nombre)
    }

    fun guardar(a: AjustesEq, nombre: String) = a.copy(
        perfiles = listOf(a.perfil(nombre)) + a.perfiles.filterNot { it.nombre.equals(nombre, true) },
        porSalida = a.porSalida.mapValues { (_, n) -> if (n.equals(nombre, true)) nombre else n },
    )

    fun ultimaClave(context: Context) =
        EstadoSalida.actual.value?.clave ?: prefs(context).getString("ultima_salida", null)

    fun eliminar(a: AjustesEq, nombre: String, clave: String?): AjustesEq {
        val limpio = a.copy(
            perfiles = a.perfiles.filterNot { it.nombre.equals(nombre, true) },
            porSalida = a.porSalida.filterValues { !it.equals(nombre, true) },
        )
        return if (clave != null && a.porSalida[clave].equals(nombre, true)) cambiarSalida(limpio, clave) else limpio
    }
}
