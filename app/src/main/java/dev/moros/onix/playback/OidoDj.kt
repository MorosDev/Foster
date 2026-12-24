package dev.moros.onix.playback

import android.content.Context
import android.media.MediaDataSource
import android.net.ConnectivityManager
import dev.moros.onix.data.BloqueoYt
import dev.moros.onix.data.ContadorYt
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.hayInternet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Oye cómo empieza una canción para saber si entraría bien. De internet solo baja el principio (medio minuto de audio, menos de 1 MB):
 * eso basta para compararla, y si al final suena, el link que se pidió es el mismo con el que se reproduce.
 */
internal class OidoDj(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** De una en una: dos a la vez se notan en un celular modesto que además está reproduciendo. */
    private val turno = Mutex()
    /** Las que ya fallaron: no se vuelven a pedir mientras Foster siga abierto. */
    private val fallidas = ConcurrentHashMap.newKeySet<String>()

    private fun conDatos() = app.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true

    /** Consulta la caché de internet: fuera del hilo de la pantalla. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun costo(s: Song): CostoOir {
        val uri = s.uri.toString()
        val ficha = FichasDj.de(uri)
        return when {
            ficha?.entra != null -> CostoOir.SABIDA
            uri in fallidas || (ficha?.fallas ?: 0) >= 2 || s.durationMs in 1 until MIN_MS -> CostoOir.NO
            s.id > 0 -> CostoOir.GRATIS
            s.uri.scheme != Remotas.ESQUEMA -> CostoOir.NO
            yaBajada(s) -> CostoOir.GRATIS
            // Sin prisa y sin gastar: solo con Wi-Fi, y nunca si YouTube ya se está quejando.
            conDatos() || !hayInternet(app) || BloqueoYt.activo(app) || !ContadorYt.admiteSugerencias() -> CostoOir.NO
            else -> CostoOir.PIDE
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun yaBajada(s: Song) = runCatching { Fuentes.cacheParaAutomix(app, s.uri, completo = false)?.close() }.getOrNull() != null

    /**
     * La aprende, si alcanza en [plazoMs]. Si se acaba el tiempo la oída sigue por su cuenta: ya se pidió, y lo que se aprenda sirve para
     * la siguiente vuelta.
     */
    suspend fun oir(s: Song, plazoMs: Long) {
        val trabajo = scope.launch { turno.withLock { aprender(s) } }
        withTimeoutOrNull(plazoMs) { trabajo.join() }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun aprender(s: Song) {
        val uri = s.uri.toString()
        FichasDj.iniciar(app)
        if (FichasDj.de(uri)?.entra != null) return
        try {
            val tramo = AprendizDj.pedazos(s.durationMs.takeIf { it >= MIN_MS } ?: 180_000L).first
            val lado = when {
                s.id > 0 -> AnalisisColaAutomix.oir(app, s.uri, tramo.first, tramo.last)
                else -> (Fuentes.cacheParaAutomix(app, s.uri, completo = false) ?: Fuentes.principio(app, requireNotNull(s.uri.host), PRINCIPIO)?.let(::EnMemoria))
                    ?.let { AnalisisColaAutomix.oir(app, s.uri, tramo.first, tramo.last, it) }
            }
            // La ficha solo cuenta una falla si el archivo es tuyo: en internet pudo ser la señal.
            if (lado != null) FichasDj.anotar(app, uri, entra = lado) else falla(s)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("Foster", "No se pudo oír el principio de ${s.title}", e)
            falla(s)
        }
    }

    private fun falla(s: Song) {
        fallidas += s.uri.toString()
        if (s.id > 0) FichasDj.anotar(app, s.uri.toString(), fallo = true)
    }

    private class EnMemoria(private val datos: ByteArray) : MediaDataSource() {
        override fun getSize() = datos.size.toLong()
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (size == 0) return 0
            if (position !in 0 until datos.size) return -1
            val n = minOf(size, datos.size - position.toInt())
            datos.copyInto(buffer, offset, position.toInt(), position.toInt() + n)
            return n
        }
        override fun close() = Unit
    }

    private companion object {
        const val MIN_MS = 40_000L
        /** Medio minuto hasta en la calidad más alta que da YouTube (unos 160 kbps). */
        const val PRINCIPIO = 640 * 1024
    }
}
