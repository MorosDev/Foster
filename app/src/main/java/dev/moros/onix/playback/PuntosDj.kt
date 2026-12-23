package dev.moros.onix.playback

import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * De dónde a dónde conviene mezclar. Al final de una canción casi siempre queda el puro ritmo, y al principio de la otra
 * también: juntarlos cuadra, pero no emociona. Un DJ sale cuando la voz termina de cantar y entra justo antes de que la
 * otra empiece.
 *
 * No hay forma barata de saber si ahí cantan. Lo que sí se nota es cuando se van los medios del centro (voz, solista):
 * el ritmo puede seguir igual de fuerte y ellos caen varios decibeles.
 */
internal object PuntosDj {
    /** Lo más que se le quita al final de una y al principio de la otra: es música que el usuario ya no va a oír. */
    const val CORTE_FINAL_MS = 40_000L
    const val CORTE_INICIO_MS = 30_000L
    /** Cuánto hay que analizar para alcanzar a ver la sección anterior al corte. */
    const val VENTANA_FINAL_MS = 76_000L
    const val VENTANA_INICIO_MS = 56_000L

    private const val PASO_MS = 250L
    /** Una parte dura al menos cuatro segundos: una palabra suelta o un adorno no lo son. */
    private const val PARTE = 16
    /** Hasta dónde se compara a cada lado. */
    private const val VISTA = 64
    /** Menos que esto es una frase más suave, no que se haya ido la voz. */
    private const val CAIDA_DB = 2.5

    /** Desde dónde y hasta dónde cantan, según la letra con tiempos. */
    data class Voz(val desdeMs: Long, val hastaMs: Long)

    /** null si la letra no parece de esta grabación (termina después que ella) o casi no trae versos. */
    fun vozDe(lineas: List<dev.moros.onix.data.Letras.Linea>, duracionMs: Long): Voz? {
        val cantadas = lineas.withIndex().filter { (_, l) -> l.texto.any { it.isLetter() } }
        if (cantadas.size < 4) return null
        val (i, ultima) = cantadas.last()
        if (duracionMs > 0 && ultima.ms > duracionMs - 1_000) return null
        // El último verso no dice cuándo acaba: lo marca el renglón vacío que sigue o, si no hay, lo largo del texto.
        val porTexto = (1_500L + 55L * ultima.texto.length).coerceIn(2_000L, 5_500L)
        val siguiente = lineas.getOrNull(i + 1)?.ms?.minus(ultima.ms)?.takeIf { it in 1_000L..8_000L }
        return Voz(cantadas.first().value.ms, ultima.ms + (siguiente ?: porTexto))
    }

    /** Con canciones cortas se corta menos: de una de dos minutos, 40 segundos son un tercio. */
    fun corteFinal(duracionMs: Long) = minOf(CORTE_FINAL_MS, duracionMs / 5)

    /** Los medios en dB cada cuarto de segundo, con un segundo de promedio: entre sílaba y sílaba también hay huecos. */
    private fun medios(e: EnergiaAutomix, desdeMs: Long, hastaMs: Long): DoubleArray? {
        val n = ((hastaMs - desdeMs) / PASO_MS).toInt()
        if (n < PARTE * 2) return null
        val crudos = DoubleArray(n) { e.ventanaDj(desdeMs + it * PASO_MS + PASO_MS / 2)?.potenciaMedia ?: return null }
        return DoubleArray(n) { i ->
            var s = 0.0
            var c = 0
            for (k in maxOf(0, i - 1)..minOf(n - 1, i + 2)) { s += crudos[k]; c++ }
            10 * log10(s / c + 1e-6)
        }
    }

    /**
     * El último lugar donde la canción baja y ya no vuelve a subir. Se comparan varios segundos antes y después: con un
     * umbral fijo, una canción con sintetizadores fuertes nunca "terminaba" y una con versos suaves terminaba antes.
     */
    private fun ultimaBajada(x: DoubleArray): Int? {
        val n = x.size
        val suma = DoubleArray(n + 1)
        for (i in 0 until n) suma[i + 1] = suma[i] + x[i]
        fun media(a: Int, b: Int) = (suma[b] - suma[a]) / (b - a)
        // Lo más alto que llega cualquier parte de aquí al final.
        val techo = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        for (i in n - PARTE downTo 0) techo[i] = maxOf(techo[i + 1], media(i, i + PARTE))
        var mejor: Int? = null
        var nota = 0.0
        for (i in PARTE..n - PARTE) {
            val a = maxOf(0, i - VISTA)
            val b = minOf(n, i + VISTA)
            val antes = media(a, i)
            val despues = media(i, b)
            val baja = antes - despues
            if (baja < CAIDA_DB || techo[i] > antes - baja * 0.4) continue
            var ruido = 0.0
            for (k in a until b) { val d = x[k] - if (k < i) antes else despues; ruido += d * d }
            val peso = (i - a).toDouble() * (b - i) / (b - a)
            val v = baja * sqrt(peso / (ruido / (b - a) + 1.0))
            if (v > nota) { nota = v; mejor = i }
        }
        return mejor
    }

    /** Dónde termina la última parte llena de la que sale. null = llega llena hasta el final, o no se distingue. */
    fun salida(e: EnergiaAutomix, finMs: Long, duracionMs: Long): Long? {
        val desde = maxOf(0L, finMs - VENTANA_FINAL_MS + 4_000)
        val todo = medios(e, desde, finMs) ?: return null
        // El desvanecido o el eco del puro final baja mucho más que cualquier cambio de parte y siempre "ganaba".
        val alto = todo.sorted()[todo.size * 3 / 4]
        val hasta = todo.indexOfLast { it > alto - 9 } + 1
        if (hasta < PARTE * 2) return null
        val i = ultimaBajada(todo.copyOf(hasta)) ?: return null
        return maxOf(desde + i * PASO_MS, finMs - corteFinal(duracionMs))
    }

    /** Los medios cada dos segundos, en dB bajo lo más alto. Es lo que "vio" para decidir; se enseña en el diagnóstico. */
    fun perfil(e: EnergiaAutomix, desdeMs: Long, hastaMs: Long): String {
        val x = (desdeMs until hastaMs - 1_999 step 2_000).map { t ->
            val v = (0 until 8).mapNotNull { e.ventanaDj(t + it * PASO_MS + PASO_MS / 2)?.potenciaMedia }
            if (v.size < 6) null else 10 * log10(v.average() + 1e-6)
        }
        val alto = x.filterNotNull().maxOrNull() ?: return "sin lectura"
        return x.joinToString(" ") { if (it == null) "?" else (alto - it).roundToInt().toString() }
    }

    /**
     * Desde dónde se oye la nueva. Se mide sin graves, que es como entra a la mezcla: diez decibeles debajo de su nivel
     * normal, y encima la otra sonando, es silencio.
     */
    fun audible(e: EnergiaAutomix, posicionMs: Long): Long {
        val x = ArrayList<Double>()
        while (x.size * PASO_MS < VENTANA_INICIO_MS) {
            val v = e.ventanaDj(posicionMs + x.size * PASO_MS + PASO_MS / 2) ?: break
            x += (v.potencia - v.potenciaGrave).coerceAtLeast(0.0)
        }
        if (x.size < PARTE) return posicionMs
        val umbral = x.sorted()[x.size * 3 / 4] * 0.1
        // Un golpe suelto no cuenta: tiene que sostenerse la mayor parte de los dos segundos que siguen.
        val i = x.indices.firstOrNull { k -> x[k] >= umbral && (k until minOf(k + 8, x.size)).count { x[it] >= umbral } * 4 >= minOf(8, x.size - k) * 3 }
        return posicionMs + (i ?: 0) * PASO_MS
    }

    /** Dónde empieza la primera parte llena de la que entra. null = empieza llena, o no se distingue. */
    fun entrada(e: EnergiaAutomix, posicionMs: Long, hastaMs: Long): Long? {
        val x = medios(e, posicionMs, minOf(hastaMs, posicionMs + VENTANA_INICIO_MS - 2_000)) ?: return null
        // Es lo mismo visto al revés: hacia atrás, la primera subida es la última bajada.
        val i = ultimaBajada(x.reversedArray()) ?: return null
        return posicionMs + (x.size - i) * PASO_MS
    }
}
