package dev.moros.onix.data

import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * TODO lo que Foster le pide a YouTube, contado en un solo lugar: para prevenir
 * bloqueos sin limitar la app de más, primero ver con números dónde se va el gasto.
 *
 * Cuenta en la conexión de NewPipe ([NewPipeYt]), por la que pasan InnerTube, el cliente propio ([ClienteYt]) y NewPipe;
 * yt-dlp va aparte (cada llamada cuenta como una aunque por dentro haga varias). No cuenta el audio/video en sí
 * (googlevideo) ni las imágenes: eso es como ver un video normal.
 *
 * "De fondo" = lo que corre sin que lo pidas (dentro de [YtDlp.deFondo] o con [comoFondo]). Solo a eso se le aplica el
 * FRENO: si en el último minuto ya van [FONDO_POR_MINUTO] pedidos, lo de fondo espera; lo que tocas tú nunca espera.
 * El límite es holgado a propósito: es una red de seguridad contra ráfagas, no un recorte. Solo en memoria.
 */
/** El freno dejó para después un pedido de fondo: NO es culpa de la fuente (no se le marca como mala). */
open class FrenoYt(mensaje: String = "Foster va despacio para no saturar a YouTube") : IOException(mensaje)

object ContadorYt {
    enum class Tipo(val nombre: String) {
        DATOS("datos"), ENLACE("enlaces"), PAGINA("páginas"), YTDLP("yt-dlp"), DESCARGA("descargas"),
    }

    private const val HORA = 60 * 60_000L
    private const val MINUTO = 60_000L
    /** Lo de fondo espera si ya van tantos pedidos (de todo tipo) en el último minuto. */
    private const val FONDO_POR_MINUTO = 30
    /** Lo más que espera un pedido de fondo antes de rendirse. */
    private const val ESPERA_MAX = 45_000L

    private class Marca(val t: Long, val tipo: Tipo, val fondo: Boolean, val que: String, val origen: String?)

    private val marcas = ConcurrentLinkedQueue<Marca>()

    /** La usa [YtDlp.deFondo] (como elemento del contexto de la corrutina) y [comoFondo]. */
    val marcaFondo = ThreadLocal<Boolean>()

    /** Lo pone quien hace en este hilo algo de fondo que en cualquier momento puedes pedir tú: true = ya lo estás esperando, y el freno lo suelta. */
    private val urgencia = ThreadLocal<(() -> Boolean)?>()

    /** Corre [bloque] diciéndole al freno cuándo deja de ser de fondo. */
    fun <T> mientrasNoUrja(urge: () -> Boolean, bloque: () -> T): T {
        val antes = urgencia.get()
        urgencia.set(urge)
        try {
            return bloque()
        } finally {
            urgencia.set(antes)
        }
    }

    /** Se prende en el hilo donde el freno pospuso algo (las fuentes a veces envuelven la excepción). */
    val frenadoAqui = ThreadLocal<Boolean>()

    /** ¿Este error (o lo que pasó en este hilo) fue el freno? Apaga la marca al leerla. */
    fun fueElFreno(e: Throwable? = null): Boolean {
        var c: Throwable? = e
        var es = false
        while (c != null) { if (c is FrenoYt) es = true; c = c.cause }
        if (frenadoAqui.get() == true) es = true
        frenadoAqui.set(false)
        return es
    }

    fun esDeFondo(): Boolean = marcaFondo.get() == true

    /** Corre [bloque] (que BLOQUEA, en este mismo hilo) marcado como de fondo si [si]. */
    fun <T> comoFondo(si: Boolean, bloque: () -> T): T {
        if (!si) return bloque()
        val antes = marcaFondo.get()
        marcaFondo.set(true)
        try {
            return bloque()
        } finally {
            marcaFondo.set(antes)
        }
    }

    /** Veces que el freno hizo esperar a algo de fondo / lo dejó para después (desde que abriste Foster). */
    @Volatile private var esperas = 0
    @Volatile private var rendidas = 0

    fun anotar(tipo: Tipo, que: String) {
        marcas += Marca(System.currentTimeMillis(), tipo, esDeFondo(), que, if (que == "search") origen() else null)
        limpiar()
    }

    /**
     * Quién pidió una búsqueda: la primera parte de Foster en la pila que no sea la conexión misma. Solo para "search",
     * que es lo que más se pide (el buscador mientras escribes, las portadas del Top, Rolo…) y donde hace falta saber
     * de dónde salen los picos.
     */
    private fun origen(): String = Throwable().stackTrace.asSequence()
        .map { it.className }
        .filter { it.startsWith("dev.moros.onix.") }
        .map { it.substringAfterLast('.').substringBefore('$') }
        .firstOrNull { it !in CONEXION }
        ?: "otro"

    private val CONEXION = setOf("ContadorYt", "NewPipeYt", "InnerTube", "ClienteYt", "Enlaces", "Red")

    /** Qué es un pedido según su dirección. null = no cuenta (audio, imágenes, otros servicios). */
    fun deUrl(url: String): Pair<Tipo, String>? {
        val u = runCatching { java.net.URL(url) }.getOrNull() ?: return null
        val host = u.host.lowercase()
        val camino = u.path.orEmpty()
        if (!(host.endsWith("youtube.com") || host == "youtubei.googleapis.com" || host.endsWith("youtube-nocookie.com"))) return null
        return when {
            camino.contains("/youtubei/v1/player") -> Tipo.ENLACE to "player"
            camino.contains("/youtubei/v1/") -> Tipo.DATOS to camino.substringAfter("/youtubei/v1/").substringBefore('?').ifBlank { "otro" }
            else -> Tipo.PAGINA to (camino.trim('/').substringBefore('/').ifBlank { "inicio" })
        }
    }

    /**
     * Antes de cada pedido de la conexión de NewPipe: lo anota y, si es de fondo y ya van muchos en el último minuto,
     * espera (hasta [ESPERA_MAX]); si aún así siguen muchos, lanza [IOException] y quien llamó lo deja para después.
     */
    fun antesDePedir(url: String) {
        val (tipo, que) = deUrl(url) ?: return
        if (esDeFondo()) {
            val inicio = System.currentTimeMillis()
            var espero = false
            while (enElUltimoMinuto() >= FONDO_POR_MINUTO && urgencia.get()?.invoke() != true) {
                if (System.currentTimeMillis() - inicio > ESPERA_MAX) {
                    rendidas++
                    frenadoAqui.set(true)
                    throw FrenoYt()
                }
                espero = true
                Thread.sleep(250)
            }
            if (espero) esperas++
        }
        anotar(tipo, que)
    }

    @Volatile private var pausaHasta = 0L

    internal fun pausarBusqueda(segundos: Long?) {
        val espera = (segundos ?: 300L).coerceIn(300L, 86_400L)
        pausaHasta = maxOf(pausaHasta, android.os.SystemClock.elapsedRealtime() + espera * 1000L)
    }

    internal fun pausaBusqueda() = android.os.SystemClock.elapsedRealtime() < pausaHasta
    internal fun admiteSugerencias() = !pausaBusqueda() && enElUltimoMinuto() < FONDO_POR_MINUTO

    private fun enElUltimoMinuto(): Int {
        val corte = System.currentTimeMillis() - MINUTO
        return marcas.count { it.t >= corte && it.tipo != Tipo.DESCARGA }
    }

    private fun limpiar() {
        val corte = System.currentTimeMillis() - HORA
        while (marcas.peek()?.let { it.t < corte } == true) marcas.poll()
    }

    /** El minuto con más pedidos de la última hora. */
    private fun pico(lista: List<Marca>): Int {
        var max = 0
        var i = 0
        for (j in lista.indices) {
            while (lista[j].t - lista[i].t > MINUTO) i++
            max = maxOf(max, j - i + 1)
        }
        return max
    }

    /** Lo mismo que [resumen], en partes (para el Diagnóstico). */
    class Cuenta(
        val total: Int,
        val fondo: Int,
        val pico: Int,
        val porQue: List<Pair<String, Int>>,
        val busquedas: List<Pair<String, Int>>,
        val esperas: Int,
        val rendidas: Int,
    )

    fun cuenta(): Cuenta? {
        limpiar()
        val lista = marcas.toList()
        if (lista.isEmpty()) return null
        return Cuenta(
            total = lista.size,
            fondo = lista.count { it.fondo },
            pico = pico(lista),
            porQue = lista.groupingBy { it.que }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value },
            busquedas = lista.mapNotNull { it.origen }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
                .map { it.key to it.value },
            esperas = esperas,
            rendidas = rendidas,
        )
    }

    /**
     * Para Ajustes avanzados, en renglones cortos:
     * "64 en la última hora · 20 de fondo" / "40 datos, 18 enlaces, 6 yt-dlp" / "Pico: 22 en un minuto" /
     * "Más: browse 21, next 12, player 18" / "Freno: esperó 2, pospuso 0".
     */
    fun resumen(): String? {
        limpiar()
        val lista = marcas.toList()
        if (lista.isEmpty()) return null
        val fondo = lista.count { it.fondo }
        val porTipo = Tipo.entries.mapNotNull { t -> lista.count { it.tipo == t }.takeIf { it > 0 }?.let { "$it ${t.nombre}" } }
        val mas = lista.groupingBy { it.que }.eachCount().entries.sortedByDescending { it.value }.take(4)
            .joinToString(", ") { "${it.key} ${it.value}" }
        return buildList {
            add("${lista.size} en la última hora · $fondo de fondo")
            add(porTipo.joinToString(", "))
            add("Pico: ${pico(lista)} en un minuto")
            add("Más: $mas")
            val buscan = lista.mapNotNull { it.origen }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            if (buscan.isNotEmpty()) add("Búsquedas de: " + buscan.take(5).joinToString(", ") { "${it.key} ${it.value}" })
            if (esperas + rendidas > 0) add("Freno: esperó $esperas, pospuso $rendidas")
        }.joinToString("\n")
    }
}
