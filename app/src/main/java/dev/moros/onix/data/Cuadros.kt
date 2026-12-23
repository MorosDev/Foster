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
        /** El peor de los primeros momentos en la pantalla. Aparte: armarla de cero siempre pesa y no es lo que se siente al usarla. */
        var peorAlEntrarMs = 0L

        fun anotar(ns: Long, limite: Long, alEntrar: Boolean) {
            val ms = ns / 1_000_000
            if (alEntrar) { peorAlEntrarMs = maxOf(peorAlEntrarMs, ms); return }
            total++
            if (ns > limite) trabados++
            peorMs = maxOf(peorMs, ms)
        }

        fun copia() = Cuenta().also { it.total = total; it.trabados = trabados; it.peorMs = peorMs; it.peorAlEntrarMs = peorAlEntrarMs }
    }

    /** Lo que se considera "entrando" a una pantalla (ns). */
    private const val ENTRANDO = 1_500_000_000L

    private val cuentas = LinkedHashMap<String, Cuenta>()
    /** Pantallas abiertas, la de hasta arriba es la que se ve. Solo desde el hilo principal. */
    private val pila = ArrayList<Pair<Any, String>>()

    @Volatile
    private var pantalla = "Inicio"
    /** Cuándo se llegó a la pantalla que se ve ([System.nanoTime], el mismo reloj de los cuadros). */
    @Volatile
    private var llego = System.nanoTime()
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
                    val limite = if (android.os.Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.DEADLINE).takeIf { it > 0 } else null
                    c.anotar(ns, limite ?: (intervalo * 2), alEntrar = m.getMetric(FrameMetrics.VSYNC_TIMESTAMP) - llego < ENTRANDO)
                }
            },
            Handler(h.looper),
        )
    }

    /** Una pantalla se abrió encima; devuelve con qué quitarla. */
    fun entrar(nombre: String): Any {
        val ficha = Any()
        pila += ficha to nombre
        llegar(nombre)
        return ficha
    }

    fun salir(ficha: Any) {
        pila.removeAll { it.first === ficha }
        pila.lastOrNull()?.let { llegar(it.second) }
    }

    private fun llegar(nombre: String) {
        if (nombre != pantalla) llego = System.nanoTime()
        pantalla = nombre
    }

    /** De la que más se traba a la que menos. */
    fun resumen(): List<Pair<String, Cuenta>> = synchronized(cuentas) {
        cuentas.map { (k, v) -> k to v.copia() }
    }.sortedByDescending { (_, c) -> if (c.total == 0L) 0.0 else c.trabados.toDouble() / c.total }

    fun reiniciar() = synchronized(cuentas) { cuentas.clear() }

    /** Un renglón por pantalla para el diagnóstico; null si todavía no se ha contado nada. */
    fun texto(): String? = resumen().filter { it.second.total > 0 || it.second.peorAlEntrarMs > 0 }.takeIf { it.isNotEmpty() }?.joinToString("\n") { (n, c) ->
        val pct = if (c.total == 0L) 0.0 else c.trabados * 100.0 / c.total
        "$n: ${c.trabados} de ${c.total} (${String.format(java.util.Locale.US, "%.1f", pct)} %) · peor ${c.peorMs} ms · al entrar ${c.peorAlEntrarMs} ms"
    }
}
