package dev.moros.onix.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheWriter
import dev.moros.onix.data.ImagenRemota
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.hayInternet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * El colchón: mientras hay internet y estás escuchando, baja completas a la caché del reproductor las siguientes
 * canciones de internet de tu cola ([CON_WIFI] con Wi-Fi, [CON_DATOS] con datos) y sus portadas. Si se va la
 * señal, siguen sonando. Al volver el internet (aunque sea al reabrir la app) se borra lo que se bajó de reserva;
 * lo que ya estaba en la caché porque lo escuchaste no se toca, y tus descargas nunca.
 *
 * Lo que es del colchón se anota en SharedPreferences ("colchon"), así sobrevive a cerrar la app.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class Colchon(context: Context, private val motor: () -> Player, private val scope: CoroutineScope) {
    private val player get() = motor()

    companion object {
        // Pocas: cada canción es una petición a YouTube, y las que cambian en la cola son de más.
        const val CON_WIFI = 2
        const val CON_DATOS = 3
        /** Lo que debe llevar sonando la canción actual antes de rellenar la reserva. */
        const val ESPERA_ANTES = 20_000L
        private const val IDS = "ids"
        private const val SIN_RED = "sin_red"
    }

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("colchon", Context.MODE_PRIVATE)
    private var trabajo: Job? = null
    private var pedidas: List<String> = emptyList()
    @Volatile private var escritor: CacheWriter? = null

    init {
        ImagenRemota.iniciar(app)
    }

    private fun anotadas(): Set<String> = prefs.getStringSet(IDS, emptySet()).orEmpty()

    private fun anotar(ytId: String) = synchronized(this) {
        prefs.edit().putStringSet(IDS, anotadas() + ytId).apply()
    }

    private fun conDatos(): Boolean =
        app.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true

    /** El ytId de la canción que suena (si es de internet). */
    private fun actual(): String? = player.currentMediaItem?.mediaId?.takeIf { it.startsWith(Remotas.PREFIJO) }?.removePrefix(Remotas.PREFIJO)

    /** Las siguientes canciones de internet en el orden en que van a sonar (respeta aleatorio y repetir cola). */
    private fun siguientes(cuantas: Int): List<String> {
        val t = player.currentTimeline
        if (t.isEmpty) return emptyList()
        val repetir = if (player.repeatMode == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        val salida = linkedSetOf<String>()
        var i = player.currentMediaItemIndex
        var vistas = 0
        while (salida.size < cuantas && vistas < player.mediaItemCount) {
            i = t.getNextWindowIndex(i, repetir, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET || i == player.currentMediaItemIndex) break
            vistas++
            val id = player.getMediaItemAt(i).mediaId
            if (id.startsWith(Remotas.PREFIJO)) salida += id.removePrefix(Remotas.PREFIJO)
        }
        return salida.toList()
    }

    /** Las que no quedaron completas en esta vuelta (caché ocupada o falló): se reintentan más tarde. */
    private val intentadas = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var reintento: Job? = null

    /**
     * En cada cambio de cola, de canción o de play/pausa. UN solo trabajador que, antes de cada canción, vuelve a ver
     * cuáles siguen. Antes cada cambio de cola cancelaba la bajada a medias y empezaba otra: la vieja seguía un momento
     * con la canción apartada en la caché y la nueva la encontraba "ocupada" (bajaba sin guardar nada).
     */
    fun revisar() {
        if (!player.puedeAnticipar()) {
            if (conservarReservaEnPausa(player.playbackState, escritor != null)) {
                reintento?.cancel()
                return
            }
            detener()
            return
        }
        if (!hayInternet(app)) return
        if (trabajo?.isActive == true) return
        trabajo = scope.launch {
            var listas = 0
            while (isActive) {
                // El reproductor solo se lee en el hilo principal (aquí); lo pesado va en IO.
                if (!player.puedeAnticipar() || !hayInternet(app)) break
                // Espera a que la que suena lleve 20 s: si brincas o cambias de cola rápido, no se piden links que
                // se iban a tirar ("Pedidas" subía con cada cambio de cola).
                val faltaTiempo = ESPERA_ANTES - player.currentPosition
                if (faltaTiempo > 0) {
                    delay(faltaTiempo.coerceIn(500L, 5_000L))
                    continue
                }
                // SoundCloud no entra al colchón: suena en pedazos (HLS) con links que caducan.
                val quiero = siguientes(if (conDatos()) CON_DATOS else CON_WIFI).filterNot { Remotas.esSoundCloud(it) }
                pedidas = quiero
                val pendientes = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    quiero.filterNot { Fuentes.completa(app, it) }
                }
                val falta = pendientes.firstOrNull { it !in intentadas }
                listas = quiero.size - pendientes.size
                EstadoColchon.listas(listas, quiero.size)
                if (falta == null || !player.puedeAnticipar()) break
                val ok = kotlinx.coroutines.withContext(Dispatchers.IO) { llenar(falta) }
                if (!player.puedeAnticipar()) {
                    if (ok) EstadoColchon.listas(listas + 1, quiero.size)
                    return@launch
                }
                if (!ok) intentadas += falta
            }
            // Si alguna no quedó (la estaba leyendo el reproductor o falló), otra vuelta en un minuto.
            if (player.puedeAnticipar() && intentadas.isNotEmpty() && reintento?.isActive != true) {
                reintento = scope.launch {
                    delay(60_000)
                    intentadas.clear()
                    revisar()
                }
            }
        }
    }

    /** Baja una canción completa a la caché. true = quedó completa (suena sin internet). */
    private suspend fun llenar(ytId: String): Boolean {
        // La portada también, para que sin internet no se quede el cuadro vacío.
        Remotas.portadaDe(Remotas.uriDe(ytId))?.let { runCatching { ImagenRemota.guardarParaColchon(it) } }
        kotlin.coroutines.coroutineContext.ensureActive()
        if (Fuentes.completa(app, ytId)) return true
        ActividadAudio.actual?.reservas?.incrementAndGet()
        val spec = DataSpec.Builder().setUri(Remotas.uriDe(ytId)).build()
        val w = CacheWriter(Fuentes.paraColchon(app), spec, null, null)
        escritor = w
        // Se anota antes de bajar: si se corta a medias, igual se borra al volver el internet.
        anotar(ytId)
        try {
            runInterruptible { w.cache() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin link o se cortó: el reproductor lo intentará cuando le toque.
            android.util.Log.w("Foster", "colchón: no se pudo bajar $ytId", e)
            EstadoColchon.fallo(e.javaClass.simpleName + (e.message?.let { ": $it" } ?: ""))
        } finally {
            escritor = null
        }
        val completa = Fuentes.completa(app, ytId)
        // Bajó sin error pero no quedó guardada: el reproductor tenía ocupada esa canción en la caché.
        if (!completa) EstadoColchon.fallo("La caché estaba ocupada; se reintenta")
        // Un respiro entre canciones para no acaparar la red.
        delay(300)
        return completa
    }

    fun detener() {
        reintento?.cancel()
        intentadas.clear()
        trabajo?.cancel()
        escritor?.cancel()
        trabajo = null
        pedidas = emptyList()
    }

    /** Se fue la señal: se recuerda (aunque se cierre la app) para borrar el colchón cuando vuelva. */
    fun sinRed() {
        detener()
        prefs.edit().putBoolean(SIN_RED, true).apply()
    }

    /**
     * Hay internet. Si antes no había (en esta sesión o cuando se cerró la app), se borra lo de reserva, menos la
     * que está sonando ahora (para no cortarla; se queda como caché normal). Luego se vuelve a llenar si hace falta.
     */
    fun conRed() {
        if (prefs.getBoolean(SIN_RED, false)) {
            val sonando = actual()
            val reserva = anotadas()
            scope.launch(Dispatchers.IO) {
                reserva.filter { it != sonando }.forEach { Fuentes.quitar(app, it) }
                ImagenRemota.borrarColchon()
            }
            prefs.edit().putStringSet(IDS, emptySet()).putBoolean(SIN_RED, false).apply()
        }
        revisar()
    }
}

/** ¿Hay internet comprobado ahora mismo? (red validada, no solo conectada). */
internal fun redValidada(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

/** Cómo va la reserva, para verlo en Ajustes avanzados (solo en memoria). */
object EstadoColchon {
    data class Estado(val listas: Int = 0, val pedidas: Int = 0, val cuando: Long? = null, val fallo: String? = null, val falloCuando: Long? = null)

    var estado by androidx.compose.runtime.mutableStateOf(Estado())
        private set

    private val principal = android.os.Handler(android.os.Looper.getMainLooper())

    fun pedidas(n: Int) = principal.post { estado = estado.copy(listas = 0, pedidas = n) }
    fun listas(n: Int, de: Int) = principal.post { estado = estado.copy(listas = n, pedidas = de, cuando = System.currentTimeMillis()) }
    fun fallo(motivo: String) = principal.post { estado = estado.copy(fallo = motivo.take(80), falloCuando = System.currentTimeMillis()) }
}
