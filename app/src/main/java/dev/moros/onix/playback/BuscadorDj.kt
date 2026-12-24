package dev.moros.onix.playback

/** Una canción que podría seguir en la cola. */
internal class CandidataDj<T>(
    val cancion: T,
    /** Título y artista: con esto se sabe si ya sonó o si la quitaste. */
    val clave: String,
    val artista: String,
    val estilos: Set<String>,
    /** 0..1: qué tanto va contigo. */
    val gusto: Double,
    /** 0..1: qué tan cerca está de lo que suena según de dónde salió (su lugar en la radio, lo que oyes junto…). */
    val cercania: Double,
    /** Está en el celular: no cuesta nada oírla ni ponerla. */
    val tuya: Boolean,
) {
    /** Lo que promete sin haberla oído. */
    val promesa get() = gusto * 0.5 + cercania * 0.5
}

/** Lo que cuesta conocer una canción. */
internal enum class CostoOir {
    /** Ya se sabe cómo empieza. */
    SABIDA,
    /** Está en el celular: solo toma unos segundos. */
    GRATIS,
    /** Hay que pedirle su link a YouTube. */
    PIDE,
    /** Ahorita no: datos móviles, sin señal, YouTube bloqueando, o ya falló. */
    NO,
}

/**
 * Cuántas canciones se le pueden pedir a YouTube en balde: oírla y que no se quede. La que se queda no gasta, porque suena con el mismo link con
 * el que se oyó y se iba a pedir de todos modos.
 */
internal class PresupuestoDj(private val porHora: Int, private val ahora: () -> Long) {
    private val pedidas = LinkedHashMap<String, Long>()

    @Synchronized
    fun quedan(): Int {
        val corte = ahora() - HORA
        pedidas.values.removeAll { it < corte }
        return (porHora - pedidas.size).coerceAtLeast(0)
    }

    @Synchronized
    fun gastar(clave: String) { pedidas[clave] = ahora() }

    @Synchronized
    fun aprovechar(clave: String) { pedidas.remove(clave) }

    private companion object { const val HORA = 3_600_000L }
}

/**
 * Busca la canción que mejor entra después de otra. Primero va lo que te gusta y lo que es del mismo mundo; entre esas gana la
 * que mejor se mezcla. Dos canciones pueden empatar perfecto en tempo y no tener nada que ver.
 *
 * Pide lo menos posible: primero mira lo que Foster ya conoce, y si ahí hay una buena no pide nada. Si no la hay, oye de una en
 * una las que más prometen y se detiene en cuanto una queda. Las que oyó y no quedaron ahora se guardan: suelen servir después.
 */
internal object BuscadorDj {
    /** Lo más que se oye para decidir una sola canción. De ahí en adelante se gana muy poco. */
    const val POR_CANCION = 4
    /** Con tempo claro, un cambio con este costo ya suena a mezcla de verdad. */
    private const val BUENA = 0.90
    /** Una balada no trae golpe que empatar: ahí lo que cuenta es el tono y el estilo. */
    private const val BUENA_SIN_RITMO = 1.35
    /** Menos que esto y ya no vale que se mezcle bonito. */
    private const val PROMESA_MINIMA = 0.25
    private const val PESO_PROMESA = 0.7
    private const val MISMO_ARTISTA = 1.2
    private const val ARTISTA_CERCA = 0.5
    /** Después de dos tuyas seguidas (o dos nuevas), un empujón a la otra clase: ni puro conocido ni puro desconocido. */
    private const val VARIAR = 0.25

    /**
     * De una canción que solo se oyó al principio, el final se supone igual: casi todas llevan el mismo tempo y tono de punta a
     * punta. Automix mide el de verdad antes de mezclar.
     */
    fun conInicio(c: CancionDj): CancionDj {
        val f = c.ficha ?: return c
        return if (f.sale != null || f.entra == null) c else CancionDj(c.artista, f.copy(sale = f.entra), c.estilos)
    }

    /** La que va sonando y lo que hubo antes, para no repetir. */
    class Momento(
        val desde: CancionDj,
        /** Artistas de lo último de la cola, el más nuevo al final. */
        val artistas: List<String> = emptyList(),
        /** Cuántas seguidas van de las tuyas (positivo) o nuevas (negativo). */
        val racha: Int = 0,
    )

    /** [nota] más baja = mejor. [entra] = qué tan feo queda el puro cambio. */
    class Opcion<T>(val candidata: CandidataDj<T>, val nota: Double, val entra: Double, val buena: Boolean)

    fun <T> calificar(m: Momento, c: CandidataDj<T>, ficha: FichaDj?): Opcion<T>? {
        if (EleccionDj.chocan(m.desde.estilos, c.estilos) && c.artista != m.desde.artista) return null
        val entra = OrdenDj.costo(m.desde, CancionDj(c.artista, ficha, c.estilos))
        val repite = when {
            c.artista.isBlank() -> 0.0
            c.artista == m.artistas.lastOrNull() -> MISMO_ARTISTA
            c.artista in m.artistas.takeLast(3) -> ARTISTA_CERCA
            else -> 0.0
        }
        val varia = if ((m.racha >= 2 && c.tuya) || (m.racha <= -2 && !c.tuya)) VARIAR else 0.0
        val techo = if (m.desde.ficha?.sale?.tempo != null) BUENA else BUENA_SIN_RITMO
        val buena = ficha?.entra != null && entra <= techo && repite < MISMO_ARTISTA && c.promesa >= PROMESA_MINIMA
        return Opcion(c, entra + (1 - c.promesa) * PESO_PROMESA + repite + varia, entra, buena)
    }

    /** Busca con [escogerLa] y descuenta lo que sí se va a usar. */
    suspend fun <T> escoger(
        m: Momento,
        candidatas: List<CandidataDj<T>>,
        ficha: (T) -> FichaDj?,
        costo: (T) -> CostoOir,
        presupuesto: PresupuestoDj,
        sigue: () -> Boolean = { true },
        oir: suspend (T) -> Unit,
    ): Opcion<T>? = escogerLa(m, candidatas, ficha, costo, presupuesto, sigue, oir)?.also { presupuesto.aprovechar(it.candidata.clave) }

    /**
     * La siguiente. [costo] se consulta solo de las que se van a oír; [oir] la aprende (o no) y [sigue] dice si queda tiempo.
     * null = no hay ninguna que venga al caso.
     */
    private suspend fun <T> escogerLa(
        m: Momento,
        candidatas: List<CandidataDj<T>>,
        ficha: (T) -> FichaDj?,
        costo: (T) -> CostoOir,
        presupuesto: PresupuestoDj,
        sigue: () -> Boolean,
        oir: suspend (T) -> Unit,
    ): Opcion<T>? {
        fun mejor(): Opcion<T>? = candidatas.mapNotNull { calificar(m, it, ficha(it.cancion)) }.let { todas ->
            // Una buena le gana a otra con mejor nota que todavía no se sabe si entra.
            todas.filter { it.buena }.minByOrNull { it.nota } ?: todas.minByOrNull { it.nota }
        }
        var va = mejor() ?: return null
        if (va.buena || m.desde.ficha?.sale == null) return va
        // Las que de verdad valdría la pena oír, de la que más promete a la que menos. Lo del celular va un poco antes: es gratis.
        val porOir = candidatas.filter { ficha(it.cancion)?.entra == null && it.promesa >= PROMESA_MINIMA }
            .mapNotNull { c -> calificar(m, c, null)?.let { c to it.nota - if (c.tuya) 0.08 else 0.0 } }
            .sortedBy { it.second }
        var oidas = 0
        for ((c, _) in porOir) {
            if (oidas >= POR_CANCION || !sigue()) break
            when (costo(c.cancion)) {
                CostoOir.SABIDA, CostoOir.NO -> continue
                CostoOir.GRATIS -> Unit
                CostoOir.PIDE -> if (presupuesto.quedan() <= 0) continue else presupuesto.gastar(c.clave)
            }
            oidas++
            oir(c.cancion)
            val o = calificar(m, c, ficha(c.cancion))
            if (o?.buena == true) return o
        }
        if (oidas > 0) va = mejor() ?: va
        return va
    }

    /**
     * De [candidatas] (de la mejor a la peor para el tema), las [cuantas] que hacen la mejor fila, empezando por la primera. No oye
     * nada: usa lo que ya se sabe. Es lo que usa Rolo.
     */
    fun <T> fila(candidatas: List<CandidataDj<T>>, cuantas: Int, ficha: (T) -> FichaDj?, plazoMs: Long = 600): List<T> {
        if (candidatas.isEmpty() || cuantas <= 0) return emptyList()
        fun dj(c: CandidataDj<T>) = conInicio(CancionDj(c.artista, ficha(c.cancion), c.estilos))
        val quedan = candidatas.drop(1).toMutableList()
        val fila = mutableListOf(candidatas.first())
        while (fila.size < cuantas && quedan.isNotEmpty()) {
            val m = Momento(dj(fila.last()), fila.takeLast(3).map { it.artista })
            // Rolo ya escogió el tema: aquí ningún estilo queda fuera, solo sale más caro.
            val sigue = quedan.minBy { c -> calificar(m, c, ficha(c.cancion))?.nota ?: (3.0 + (1 - c.promesa)) }
            quedan -= sigue
            fila += sigue
        }
        // Escogidas las canciones, se acomodan mejor viéndolas todas juntas que una por una.
        return OrdenDj.ordenar(fila.map(::dj), primera = 0, plazoMs = plazoMs).map { fila[it].cancion }
    }
}
