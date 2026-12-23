package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.random.Random

/** Lo que el orden necesita saber de una canción. */
internal class CancionDj(val artista: String, val ficha: FichaDj?, val estilos: Set<String> = emptySet())

/**
 * Acomoda una lista como la tocaría un DJ: que cada final se lleve con el principio que sigue. Es un viajero que visita
 * todas las canciones por el camino más corto, donde la "distancia" es qué tan feo quedaría el cambio.
 *
 * Lo que Foster todavía no ha oído no estorba: vale lo mismo contra todas, y termina junto al final, que es lo último en
 * sonar y lo que más tiempo da de aprenderse.
 */
internal object OrdenDj {
    /** Más que esto y probar todas las combinaciones tarda demasiado en un celular: se arma de una sola pasada. */
    private const val GRANDE = 400
    /** Sin conocerla cuesta lo mismo que lo peor: si costara menos, serviría de puente entre dos que no se llevan. */
    private const val SIN_FICHA = 1.3
    /** Se conoce, pero no trae un ritmo claro (baladas, piano): se funde, y no pasa nada. */
    private const val SIN_RITMO = 0.8

    /** Cuánto se separa el tempo de las dos, contando el doble y la mitad como el mismo. null = no se sabe. */
    fun separacion(a: CancionDj, b: CancionDj): Double? {
        val x = a.ficha?.sale?.tempo ?: return null
        val y = b.ficha?.entra?.tempo ?: return null
        return listOf(1.0, 0.5, 2.0).minOf { abs(y * it / x - 1) }
    }

    /** ¿Van a poder sonar juntas, golpe con golpe? */
    fun alCompas(a: CancionDj, b: CancionDj) = (separacion(a, b) ?: 1.0) <= AJUSTE_TEMPO

    /** Qué tan feo quedaría el cambio de [a] a [b]: 0 = perfecto; de 1 para arriba, solo queda un fundido. */
    fun costo(a: CancionDj, b: CancionDj): Double {
        val d = separacion(a, b)
        val tempo = when {
            a.ficha?.sale == null || b.ficha?.entra == null -> SIN_FICHA
            d == null -> SIN_RITMO
            d <= AJUSTE_TEMPO -> maxOf(0.0, d - 0.01) * 5
            // Fuera de alcance ya no hay mezcla; de ahí en adelante solo importa que el brinco no sea brusco.
            else -> 1.0 + minOf(0.3, d - AJUSTE_TEMPO)
        }
        val tono = when (ArmoniaAutomix(a.ficha?.sale?.tono, b.ficha?.entra?.tono).afinidad) {
            AfinidadAutomix.MISMA -> 0.0
            AfinidadAutomix.RELATIVA -> 0.05
            AfinidadAutomix.VECINA -> 0.08
            AfinidadAutomix.NEUTRA, AfinidadAutomix.INCIERTA -> 0.3
            AfinidadAutomix.DISTANTE -> 0.55
        }
        val x = a.ficha?.sale?.fuerzaDb
        val y = b.ficha?.entra?.fuerzaDb
        // Subir de golpe despierta; bajar de golpe vacía la pista.
        val energia = if (x == null || y == null) 0.15 else (y - x).let { minOf(0.5, 0.06 * maxOf(0.0, abs(it) - 2) * if (it < 0) 1.4 else 1.0) }
        // Lo mismo que decide después cómo se mezclan: dos primas juntas dejan hacer un cambio con más gracia.
        val estilo = (1 - EleccionDj.parecido(a.ficha?.sale, b.ficha?.entra, a.estilos, b.estilos)) * 0.6
        return tempo + tono + energia + estilo
    }

    private const val MISMO_ARTISTA = 1.2
    private const val CASI_JUNTO = 0.5

    /**
     * El orden en que sonarían, como posiciones de [canciones]. [primera] = la que ya está sonando, que no se mueve.
     * [anterior] = el orden que no le gustó: sus parejas se evitan, para que "otro orden" de verdad sea otro.
     */
    fun ordenar(canciones: List<CancionDj>, primera: Int? = null, semilla: Int = 0, anterior: List<Int>? = null, plazoMs: Long = 1_500): List<Int> {
        val n = canciones.size
        if (n < 3) return canciones.indices.sortedBy { if (it == primera) -1 else it }
        val vence = System.nanoTime() + plazoMs * 1_000_000
        val azar = Random(semilla)
        val evita = anterior?.zipWithNext()?.toHashSet() ?: emptySet()
        val mismos = canciones.map { it.artista }.let { a -> { i: Int, j: Int -> a[i].isNotBlank() && a[i] == a[j] } }
        fun calcula(i: Int, j: Int) = (costo(canciones[i], canciones[j]) + (if (mismos(i, j)) MISMO_ARTISTA else 0.0) +
            if (i to j in evita) 0.4 else 0.0).toFloat()
        val tabla = if (n <= GRANDE) Array(n) { i -> FloatArray(n) { j -> if (i == j) 0f else calcula(i, j) } } else null
        fun c(i: Int, j: Int) = tabla?.get(i)?.get(j) ?: calcula(i, j)
        // Una noche no empieza hasta arriba.
        val fuerzas = canciones.map { it.ficha?.entra?.fuerzaDb }
        val alta = fuerzas.filterNotNull().sorted().let { if (it.size < 4) null else it[it.size * 2 / 3] }
        fun abrir(i: Int) = if (i == primera) -100f else if (fuerzas[i] == null) 0.5f else if (alta != null && fuerzas[i]!! > alta) 0.4f else 0f
        fun lejos(a: Int, b: Int) = if (mismos(a, b)) CASI_JUNTO.toFloat() else 0f

        fun total(o: IntArray): Float {
            var s = abrir(o[0])
            for (k in 1 until n) { s += c(o[k - 1], o[k]); if (k > 1) s += lejos(o[k - 2], o[k]) }
            return s
        }

        /** Va poniendo la que mejor pega. Escoger a veces la segunda o la tercera evita quedarse siempre en el mismo callejón. */
        fun camino(inicio: Int, suelto: Boolean): IntArray {
            val o = IntArray(n)
            val puesta = BooleanArray(n)
            o[0] = inicio
            puesta[inicio] = true
            for (k in 1 until n) {
                val mejores = IntArray(3) { -1 }
                val notas = FloatArray(3) { Float.MAX_VALUE }
                for (j in 0 until n) if (!puesta[j]) {
                    val v = c(o[k - 1], j) + if (k > 1) lejos(o[k - 2], j) else 0f
                    val lugar = if (v < notas[0]) 0 else if (v < notas[1]) 1 else if (v < notas[2]) 2 else continue
                    for (x in 2 downTo lugar + 1) { mejores[x] = mejores[x - 1]; notas[x] = notas[x - 1] }
                    mejores[lugar] = j
                    notas[lugar] = v
                }
                val cual = if (!suelto) 0 else azar.nextInt(4).let { if (it < 2) 0 else it - 1 }
                o[k] = mejores.take(cual + 1).last { it >= 0 }
                puesta[o[k]] = true
            }
            return o
        }

        /** Cambia de lugar tramos de una a tres canciones mientras mejore: rescata a las que quedaron arrumbadas al final. */
        fun pulir(inicial: IntArray): IntArray {
            var o = inicial
            var nota = total(o)
            var mejora = true
            val fijas = if (primera != null) 1 else 0
            while (mejora) {
                mejora = false
                for (largo in 1..3) for (de in fijas..n - largo) {
                    if (System.nanoTime() > vence) return o
                    val resto = IntArray(n - largo) { if (it < de) o[it] else o[it + largo] }
                    val a = o[de]
                    val z = o[de + largo - 1]
                    // Con la tabla se descarta rápido; el cálculo completo solo se hace con los lugares prometedores.
                    val quita = (if (de > 0) c(o[de - 1], a) else 0f) + (if (de + largo < n) c(z, o[de + largo]) else 0f) -
                        (if (de > 0 && de + largo < n) c(o[de - 1], o[de + largo]) else 0f)
                    var mejor = -1
                    var gana = 0.01f
                    for (en in fijas..resto.size) {
                        if (en == de) continue
                        val pone = (if (en > 0) c(resto[en - 1], a) else 0f) + (if (en < resto.size) c(z, resto[en]) else 0f) -
                            (if (en > 0 && en < resto.size) c(resto[en - 1], resto[en]) else 0f)
                        if (quita - pone > gana) { gana = quita - pone; mejor = en }
                    }
                    if (mejor < 0) continue
                    val prueba = IntArray(n) { if (it < mejor) resto[it] else if (it < mejor + largo) o[de + it - mejor] else resto[it - largo] }
                    val v = total(prueba)
                    if (v < nota - 0.001f) { o = prueba; nota = v; mejora = true }
                }
            }
            return o
        }

        val inicios = if (primera != null) listOf(primera) else canciones.indices.sortedBy { abrir(it) + azar.nextFloat() * 0.2f }.take(4)
        var mejor = camino(inicios[0], suelto = false)
        if (tabla == null) return mejor.toList()
        mejor = pulir(mejor)
        var nota = total(mejor)
        for (vuelta in 1 until 12) {
            if (System.nanoTime() > vence) break
            val o = pulir(camino(inicios[vuelta % inicios.size], suelto = vuelta >= inicios.size))
            val v = total(o)
            if (v < nota) { mejor = o; nota = v }
        }
        return mejor.toList()
    }
}
