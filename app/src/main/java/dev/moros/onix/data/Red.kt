package dev.moros.onix.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Una sola vigía de la red para toda la app (pantallas y servicio viven en el mismo proceso).
 *
 * Antes cada quien preguntaba "¿hay red activa?" cuando Android avisaba que se perdió una. Pero justo en ese aviso
 * Android a veces todavía dice que la red vieja está activa, y como ya no llega otro aviso, la app se quedaba creyendo
 * que había internet (por eso no salía "Sin conexión" al quitarlo con la app abierta). Ahora se usa lo que dice el
 * propio aviso: se perdió la red que teníamos = no hay; cambió algo = hay solo si la red tiene internet comprobado.
 */
object EstadoRed {
    private val _hay = MutableStateFlow(true)
    val hay: StateFlow<Boolean> = _hay.asStateFlow()

    @Volatile private var iniciado = false
    @Volatile private var red: Network? = null

    fun iniciar(context: Context) {
        if (iniciado) return
        synchronized(this) {
            if (iniciado) return
            val app = context.applicationContext
            val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
            _hay.value = redActiva(cm)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    red = network
                    // La capacidad llega enseguida en onCapabilitiesChanged; aquí solo si ya se sabe.
                    cm.getNetworkCapabilities(network)?.let { _hay.value = conInternet(it) }
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    red = network
                    _hay.value = conInternet(caps)
                }

                override fun onLost(network: Network) {
                    // Si ya entró otra red (de Wi-Fi a datos), su onAvailable la pone; si no, no hay.
                    if (red == null || red == network) {
                        red = null
                        _hay.value = false
                    }
                }
            }
            if (runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess) iniciado = true
        }
    }

    private fun conInternet(caps: NetworkCapabilities) =
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    internal fun redActiva(cm: ConnectivityManager): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun vigilando() = iniciado
}

/** ¿Hay internet ahora mismo? (red con acceso a internet, Wi-Fi o datos). */
fun hayInternet(context: Context): Boolean {
    EstadoRed.iniciar(context)
    if (EstadoRed.vigilando()) return EstadoRed.hay.value
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return EstadoRed.redActiva(cm)
}

/** Lo mismo, pero se actualiza solo cuando entra o se va la conexión. */
@Composable
fun rememberHayInternet(): Boolean {
    EstadoRed.iniciar(LocalContext.current)
    return EstadoRed.hay.collectAsState().value
}
