package dev.moros.onix.playback

import android.content.Context
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Aprenderse una playlist AHORA, porque lo pediste, sin esperar a que cargue el celular. Es una oída rápida: dos pedazos por
 * canción, lo justo para saber con cuál se lleva. Lo fino (dónde cantan, dónde entrar) lo mide Automix cuando le toca sonar.
 *
 * Vive fuera de la pantalla: puedes cerrar la lista y sigue. Nunca baja nada; de internet solo oye lo que ya está completo
 * en el celular porque ya sonó.
 */
internal object AprendizDj {
    data class Avance(val lista: String, val hechas: Int, val total: Int)

    /** Lo que falta por conocer de una lista: lo que se puede aprender ya y cuántas tendrán que esperar a sonar. */
    class Falta(val ya: List<Song>, val alSonar: Int)

    /** Dos a la vez: en un celular modesto termina casi en la mitad y todavía deja aire para la música y la pantalla. */
    private const val A_LA_VEZ = 2
    private const val PEDAZO_MS = 18_000L
    private const val MIN_MS = 40_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trabajo: Job? = null
    private val _avance = MutableStateFlow<Avance?>(null)
    val avance: StateFlow<Avance?> = _avance

    /** Los dos pedazos: pasada la intro y antes del final, que es donde de verdad se cruzan las canciones. */
    fun pedazos(duracionMs: Long): Pair<LongRange, LongRange> {
        val entra = minOf(8_000L, (duracionMs / 2 - PEDAZO_MS).coerceAtLeast(0L))
        val sale = (duracionMs - 22_000L - PEDAZO_MS).coerceAtLeast(duracionMs / 2).coerceAtMost(duracionMs - PEDAZO_MS)
        return (entra..entra + PEDAZO_MS) to (sale..sale + PEDAZO_MS)
    }

    private fun conocida(s: Song) = FichasDj.de(s.uri.toString())?.completa == true

    /** Consulta la caché de internet: llamarla fuera del hilo de la pantalla. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun falta(c: Context, canciones: List<Song>): Falta {
        val faltan = canciones.filterNot(::conocida)
        val ya = faltan.filter { s ->
            s.durationMs >= MIN_MS && (FichasDj.de(s.uri.toString())?.fallas ?: 0) < 2 && when {
                s.id > 0 -> true
                s.uri.scheme == Remotas.ESQUEMA -> runCatching { Fuentes.cacheParaAutomix(c, s.uri, completo = true)?.close() }.getOrNull() != null
                else -> false
            }
        }
        return Falta(ya, faltan.count { it.id <= 0 } - ya.count { it.id <= 0 })
    }

    @Synchronized
    fun empezar(context: Context, lista: String, canciones: List<Song>) {
        parar()
        if (canciones.isEmpty()) return
        val c = context.applicationContext
        val mio = Avance(lista, 0, canciones.size)
        _avance.value = mio
        trabajo = scope.launch {
            val turnos = Semaphore(A_LA_VEZ)
            canciones.map { s ->
                launch {
                    turnos.withPermit { aprender(c, s) }
                    _avance.update { a -> if (a?.lista == lista) a.copy(hechas = a.hechas + 1) else a }
                }
            }.forEach { it.join() }
            FichasDj.guardar()
            _avance.update { a -> if (a?.lista == lista) null else a }
        }
    }

    @Synchronized
    fun parar() {
        trabajo?.cancel()
        trabajo = null
        _avance.value = null
    }

    private suspend fun aprender(c: Context, s: Song) {
        val uri = s.uri.toString()
        val sabida = FichasDj.de(uri)
        val (entra, sale) = pedazos(s.durationMs)
        try {
            val a = if (sabida?.entra == null) AnalisisColaAutomix.oir(c, s.uri, entra.first, entra.last) else null
            val b = if (sabida?.sale == null) AnalisisColaAutomix.oir(c, s.uri, sale.first, sale.last) else null
            FichasDj.anotar(c, uri, entra = a, sale = b, fallo = (sabida?.entra == null && a == null) || (sabida?.sale == null && b == null))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            FichasDj.anotar(c, uri, fallo = true)
        }
    }
}
