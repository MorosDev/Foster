package dev.moros.onix.data

import android.app.Activity
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window

/**
 * Cuántos cuadros se trabaron en cada pantalla durante esta sesión (solo Foster Lab). Sirve para ver en el celular
 * de verdad qué pantalla pesa, en vez de adivinar qué aligerar.
 *
 * Trabado = un cuadro que no llegó a tiempo a la pantalla, según el plazo que Android le puso. Antes de Android 12 no
 * existe ese dato: ahí es el que tardó más del doble de un cuadro. Esa regla no sirve en pantallas de 90 Hz o más,
 * donde Android prepara varios cuadros por adelantado y todos parecen tardar de más. El primer cuadro de cada ventana no cuenta (siempre es lento).
 */
object Cuadros {
    class Cuenta {
        var total = 0L
        var trabados = 0L
        var peorMs = 0L
    }

    private val cuentas = LinkedHashMap<String, Cuenta>()
    /** Pantallas abiertas, la de hasta arriba es la que se ve. Solo desde el hilo principal. */
    private val pila = ArrayList<Pair<Any, String>>()

    @Volatile
    private var pantalla = "Inicio"
    private var hilo: HandlerThread? = null

    fun escuchar(activity: Activity) {
        val h = hilo ?: HandlerThread("Foster-cuadros").also { it.start(); hilo = it }
        @Suppress("DEPRECATION")
        val hz = if (android.os.Build.VERSION.SDK_INT >= 30) activity.display?.refreshRate else activity.windowManager.defaultDisplay.refreshRate
        val intervalo = (1e9 / (hz ?: 60f).coerceAtLeast(30f)).toLong()
        activity.window.addOnFrameMetricsAvailableListener(
            Window.OnFrameMetricsAvailableListener { _, m, _ ->
                if (m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return@OnFrameMetricsAvailableListener
                val ns = m.getMetric(FrameMetrics.TOTAL_DURATION)
                synchronized(cuentas) {
                    val c = cuentas.getOrPut(pantalla) { Cuenta() }
                    c.total++
                    val limite = if (android.os.Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.DEADLINE).takeIf { it > 0 } else null
                    if (ns > (limite ?: (intervalo * 2))) c.trabados++
                    c.peorMs = maxOf(c.peorMs, ns / 1_000_000)
                }
            },
            Handler(h.looper),
        )
    }

    /** Una pantalla se abrió encima; devuelve con qué quitarla. */
    fun entrar(nombre: String): Any {
        val ficha = Any()
        pila += ficha to nombre
        pantalla = nombre
        return ficha
    }

    fun salir(ficha: Any) {
        pila.removeAll { it.first === ficha }
        pila.lastOrNull()?.let { pantalla = it.second }
    }

    /** De la que más se traba a la que menos. */
    fun resumen(): List<Pair<String, Cuenta>> = synchronized(cuentas) {
        cuentas.map { (k, v) -> k to Cuenta().also { it.total = v.total; it.trabados = v.trabados; it.peorMs = v.peorMs } }
    }.sortedByDescending { (_, c) -> if (c.total == 0L) 0.0 else c.trabados.toDouble() / c.total }

    fun reiniciar() = synchronized(cuentas) { cuentas.clear() }

    /** Un renglón por pantalla para el diagnóstico; null si todavía no se ha contado nada. */
    fun texto(): String? = resumen().filter { it.second.total > 0 }.takeIf { it.isNotEmpty() }?.joinToString("\n") { (n, c) ->
        val pct = c.trabados * 100.0 / c.total
        "$n: ${c.trabados} de ${c.total} (${String.format(java.util.Locale.US, "%.1f", pct)} %) · peor ${c.peorMs} ms"
    }
}
