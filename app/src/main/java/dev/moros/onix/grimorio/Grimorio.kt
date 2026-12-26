package dev.moros.onix.grimorio

import android.content.Context
import dev.moros.onix.data.CancionGuardada
import dev.moros.onix.data.Estadisticas
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.esRemota
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

/*
 * EL GRIMORIO — una sección aparte de Foster (su propio código, pantallas, reproductor y estilo fijo).
 *
 * - Cada día tiene una PÁGINA: una playlist que se arma sola a las 5:00 (ver Generador y GrimorioWorker), aunque no
 *   abras Foster. Se guarda para siempre, solo como datos (título, artista, id): ~5 KB por día.
 * - El número de la página es el DÍA DEL AÑO (1-365/366); se reinicia cada año.
 * - Para alguien nuevo NO existe hasta llevar [MINUTOS_PARA_ABRIR] minutos escuchados; ese día es su primera página.
 * - Las páginas no se editan. Lo único que cambia es qué canciones ya escuchaste de cada una.
 * - Los SELLOS se ganan escuchando (ver [Sello]).
 */

/** Una canción de una página: tuya (id de MediaStore) o de internet. */
@Serializable
data class EntradaGrimorio(
    val local: Long? = null,
    val yt: CancionGuardada? = null,
    /** De dónde salió: "gusto" (lo que te gusta), "descarga" (tus descargas), "nueva" (por descubrir). */
    val tipo: String,
    val titulo: String,
    @Serializable(with = dev.moros.onix.data.NombreDeArtista::class) val artista: String,
    /** Segundos. */
    val duracion: Int = 0,
) {
    val clave: String get() = local?.toString() ?: ("yt:" + (yt?.ytId ?: titulo))
}

@Serializable
data class PaginaGrimorio(
    /** "2026-11-27". */
    val fecha: String,
    val entradas: List<EntradaGrimorio>,
    val creada: Long = System.currentTimeMillis(),
    /** Se armó sin internet (sin "por descubrir"): se vuelve a armar en cuanto haya red, si aún no la escuchas. */
    val sinConexion: Boolean = false,
    /** Claves de las canciones de esta página que ya sonaron (30 s o más, desde el Grimorio). */
    val escuchadas: Set<String> = emptySet(),
    /** El artista de la carta (su foto), elegido al armarla para que no se repita en 7 días. Páginas viejas: null. */
    val artista: String? = null,
) {
    val dia: LocalDate get() = LocalDate.parse(fecha)
    /** El número de la página: el día del año. */
    val numero: Int get() = dia.dayOfYear
    /** Cuántas de sus canciones ya sonaron. */
    val hechas: Int get() = entradas.count { it.clave in escuchadas }
    /** "Escuchada" solo con TODAS (16 de 18 no es escuchada). */
    val estado: EstadoPagina
        get() = when {
            entradas.isNotEmpty() && hechas >= entradas.size -> EstadoPagina.ESCUCHADA
            hechas > 0 -> EstadoPagina.A_MEDIAS
            else -> EstadoPagina.SIN_ESCUCHAR
        }
    /** Para la racha de los sellos basta el 80 % (no se anuncia en pantalla). */
    val casiCompleta: Boolean get() = entradas.isNotEmpty() && hechas * 10 >= entradas.size * 8
    val duracionS: Int get() = entradas.sumOf { it.duracion }
}

enum class EstadoPagina(val nombre: String) { ESCUCHADA("Escuchada"), A_MEDIAS("A medias"), SIN_ESCUCHAR("Sin escuchar") }

/** Los sellos: se ganan escuchando. Su arte va en drawable/grimorio_sello_<id>. */
enum class Sello(val id: String, val nombre: String, val condicion: String) {
    PRIMERA_PAGINA("primera", "Primera página", "Abriste tu Grimorio"),
    MADRUGADA("madrugada", "Madrugada", "Escuchaste a las 3 de la mañana"),
    SEMANA("semana", "Semana entera", "7 páginas escuchadas seguidas"),
    DESCUBRIDOR("descubridor", "Descubridor", "50 canciones nuevas escuchadas"),
    DIA_100("dia100", "Día 100", "100 páginas en tu Grimorio"),
    UN_ANIO("anio", "Un año", "Un año de Grimorio"),
}

@Serializable
data class MetaGrimorio(
    /** Fecha de la primera página; null = aún cerrado. */
    val inicio: String? = null,
    /** Sello → cuándo se ganó. */
    val sellos: Map<String, Long> = emptyMap(),
)

/** [actual] = páginas en días seguidos (con 80 % o más) hasta la última; [mejor] = la más larga que has tenido. */
internal data class RachaDePaginas(val actual: Int, val mejor: Int)

/** De la más vieja a la más nueva, como las guarda el Grimorio. */
internal fun rachaDePaginas(paginas: List<PaginaGrimorio>): RachaDePaginas {
    var racha = 0
    var mejor = 0
    var previo: LocalDate? = null
    for (p in paginas) {
        racha = if (!p.casiCompleta) 0 else if (racha > 0 && previo?.plusDays(1) == p.dia) racha + 1 else 1
        mejor = maxOf(mejor, racha)
        previo = p.dia
    }
    return RachaDePaginas(racha, mejor)
}

object Grimorio {
    /** Minutos de música que hay que llevar para que el Grimorio se abra. */
    const val MINUTOS_PARA_ABRIR = 120

    /** La página nueva se arma a esta hora; antes, "hoy" sigue siendo la página de ayer. */
    val HORA_DE_PAGINA: LocalTime = LocalTime.of(5, 0)

    /**
     * Primera página del Grimorio: el 27 de noviembre de 2026 (día 331). Quien lo abra del 27 al 30 de noviembre de 2026
     * empieza ahí; después, cada quien empieza el día en que se abre su Grimorio.
     */
    private val INICIO_FUNDADOR: LocalDate = LocalDate.of(2026, 11, 27)

    /** Cuántos días hacia atrás se rellenan si el celular no dejó armar alguna página. */
    private const val RELLENO_MAX = 7

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val candado = Mutex()

    private val _meta = MutableStateFlow(MetaGrimorio())
    val meta: StateFlow<MetaGrimorio> = _meta.asStateFlow()

    /** Todas las páginas, de la más vieja a la más nueva. */
    private val _paginas = MutableStateFlow<List<PaginaGrimorio>>(emptyList())
    val paginas: StateFlow<List<PaginaGrimorio>> = _paginas.asStateFlow()

    /** Minutos escuchados (para el Grimorio cerrado). */
    private val _minutos = MutableStateFlow(0)
    val minutos: StateFlow<Int> = _minutos.asStateFlow()

    @Volatile private var leido = false

    private fun carpeta(context: Context) = File(context.applicationContext.filesDir, "grimorio").apply { mkdirs() }
    private fun archivoMeta(context: Context) = File(carpeta(context), "meta.json")
    private fun carpetaPaginas(context: Context) = File(carpeta(context), "paginas").apply { mkdirs() }

    /** El día de la página actual (antes de las 5:00 sigue siendo la de ayer). */
    fun hoy(ahora: java.time.LocalDateTime = java.time.LocalDateTime.now()): LocalDate =
        if (ahora.toLocalTime().isBefore(HORA_DE_PAGINA)) ahora.toLocalDate().minusDays(1) else ahora.toLocalDate()

    val abierto: Boolean get() = _meta.value.inicio != null

    /** La página de hoy, si ya existe. */
    fun paginaDeHoy(): PaginaGrimorio? = _paginas.value.lastOrNull()?.takeIf { it.dia == hoy() }

    /** Lee lo guardado (una vez por proceso). */
    suspend fun cargar(context: Context) = withContext(Dispatchers.IO) {
        if (leido) return@withContext
        candado.withLock {
            if (leido) return@withLock
            runCatching { json.decodeFromString(MetaGrimorio.serializer(), archivoMeta(context).readText()) }.getOrNull()?.let { _meta.value = it }
            _paginas.value = carpetaPaginas(context).listFiles { f -> f.name.endsWith(".json") }.orEmpty()
                .mapNotNull { f -> runCatching { json.decodeFromString(PaginaGrimorio.serializer(), f.readText()) }.getOrNull() }
                .sortedBy { it.fecha }
            leido = true
        }
    }

    private fun escribir(archivo: File, texto: String) {
        val tmp = File(archivo.path + ".tmp")
        tmp.writeText(texto)
        if (!tmp.renameTo(archivo)) { archivo.delete(); tmp.renameTo(archivo) }
    }

    private fun guardarMeta(context: Context, m: MetaGrimorio) {
        _meta.value = m
        runCatching { escribir(archivoMeta(context), json.encodeToString(MetaGrimorio.serializer(), m)) }
    }

    private fun guardarPagina(context: Context, p: PaginaGrimorio) {
        runCatching { escribir(File(carpetaPaginas(context), "${p.fecha}.json"), json.encodeToString(PaginaGrimorio.serializer(), p)) }
        _paginas.value = (_paginas.value.filterNot { it.fecha == p.fecha } + p).sortedBy { it.fecha }
    }

    /**
     * Lo que hace el Grimorio cada vez que se le pregunta (al abrir Foster, al volver a ella y a las 5:00 desde
     * GrimorioWorker): ver si ya se abre, armar las páginas que falten y revisar los sellos.
     */
    suspend fun asegurar(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        cargar(app)
        candado.withLock {
            val registro = PlayLog(app).all()
            _minutos.value = (registro.sumOf { it.escuchadoMs } / 60_000).toInt()
            var m = _meta.value
            val hoy = hoy()
            if (m.inicio == null) {
                if (_minutos.value < MINUTOS_PARA_ABRIR) return@withLock
                val inicio = if (!hoy.isBefore(INICIO_FUNDADOR) && !hoy.isAfter(INICIO_FUNDADOR.plusDays(3))) INICIO_FUNDADOR else hoy
                m = m.copy(inicio = inicio.toString())
                guardarMeta(app, m)
            }
            val inicio = LocalDate.parse(m.inicio)
            // Las páginas que falten (hasta [RELLENO_MAX] días atrás; la primera siempre).
            val desde = maxOf(inicio, hoy.minusDays(RELLENO_MAX.toLong() - 1))
            var dia = if (_paginas.value.none { it.dia == inicio }) inicio else desde
            while (!dia.isAfter(hoy)) {
                if (_paginas.value.none { it.dia == dia }) {
                    val pagina = runCatching { Generador.armar(app, dia, _paginas.value) }.getOrNull()
                    if (pagina != null && pagina.entradas.isNotEmpty()) guardarPagina(app, pagina)
                }
                dia = dia.plusDays(1)
            }
            // La de hoy se armó sin internet y aún no suena nada de ella: se rearma con sus "por descubrir".
            val deHoy = _paginas.value.firstOrNull { it.dia == hoy }
            if (deHoy != null && deHoy.sinConexion && deHoy.escuchadas.isEmpty() && dev.moros.onix.data.hayInternet(app) &&
                dev.moros.onix.playback.ModoGrimorio.fecha.value != deHoy.fecha
            ) {
                val nueva = runCatching { Generador.armar(app, hoy, _paginas.value.filterNot { it.fecha == deHoy.fecha }) }.getOrNull()
                if (nueva != null && nueva.entradas.isNotEmpty() && !nueva.sinConexion) guardarPagina(app, nueva.copy(creada = deHoy.creada))
            }
            revisarSellos(app, registro)
        }
    }

    /** Una canción de la página [fecha] sonó (30 s o más desde el Grimorio). */
    suspend fun marcarEscuchada(context: Context, fecha: String, clave: String) = withContext(Dispatchers.IO) {
        candado.withLock {
            val p = _paginas.value.firstOrNull { it.fecha == fecha } ?: return@withLock
            if (clave in p.escuchadas || p.entradas.none { it.clave == clave }) return@withLock
            guardarPagina(context.applicationContext, p.copy(escuchadas = p.escuchadas + clave))
            revisarSellos(context.applicationContext, PlayLog(context.applicationContext).all())
        }
    }

    /**
     * Lo llama el SERVICIO cuando una canción lleva 30 s sonando mientras la página [fecha] está puesta: la busca en la
     * página (por su archivo, su id de YouTube o su título + artista) y la marca. Cada canción cuenta una sola vez.
     */
    suspend fun marcarSonando(context: Context, fecha: String, mediaId: String, titulo: String, artista: String) {
        cargar(context.applicationContext)
        val p = _paginas.value.firstOrNull { it.fecha == fecha } ?: return
        val clave = claveDeSonando(p, mediaId, titulo, artista) ?: return
        marcarEscuchada(context, fecha, clave)
    }

    /** La entrada de la página que corresponde a lo que suena (o null si no es de ella). */
    fun claveDeSonando(p: PaginaGrimorio, mediaId: String, titulo: String, artista: String): String? {
        val local = mediaId.toLongOrNull()?.takeIf { it >= 0 }
        val ytId = mediaId.takeIf { it.startsWith(Remotas.PREFIJO) }?.removePrefix(Remotas.PREFIJO)
        p.entradas.firstOrNull { e -> (local != null && e.local == local) || (ytId != null && e.yt?.ytId == ytId) }?.let { return it.clave }
        val n = nombre(titulo, artista)
        return p.entradas.firstOrNull { nombre(it.titulo, it.artista) == n || (it.yt != null && nombre(it.yt.titulo, it.yt.artista) == n) }?.clave
    }

    /** Lo mismo con una canción de la app. */
    fun claveDeCancion(p: PaginaGrimorio, song: Song): String? = claveDeSonando(p, Remotas.mediaIdDe(song), song.title, song.artist)

    private fun revisarSellos(context: Context, registro: List<dev.moros.onix.data.Escucha>) {
        val m = _meta.value
        val inicio = m.inicio?.let { LocalDate.parse(it) } ?: return
        val ganados = m.sellos.toMutableMap()
        val ahora = System.currentTimeMillis()
        fun ganar(s: Sello, si: Boolean) { if (si && s.id !in ganados) ganados[s.id] = ahora }
        val paginas = _paginas.value
        ganar(Sello.PRIMERA_PAGINA, paginas.isNotEmpty())
        val desdeInicio = inicio.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val cal = java.util.Calendar.getInstance()
        ganar(Sello.MADRUGADA, registro.any { e ->
            if (e.inicio < desdeInicio || !Estadisticas.cuenta(e)) false else {
                cal.timeInMillis = e.inicio
                cal.get(java.util.Calendar.HOUR_OF_DAY) == 3
            }
        })
        // Siete páginas escuchadas en días seguidos.
        ganar(Sello.SEMANA, rachaDePaginas(paginas).mejor >= 7)
        val nuevasEscuchadas = paginas.sumOf { p -> p.entradas.count { it.tipo == "nueva" && it.clave in p.escuchadas } }
        ganar(Sello.DESCUBRIDOR, nuevasEscuchadas >= 50)
        ganar(Sello.DIA_100, paginas.size >= 100)
        ganar(Sello.UN_ANIO, paginas.size >= 365)
        if (ganados != m.sellos) guardarMeta(context, m.copy(sellos = ganados))
    }

    /** Avance de un sello que aún no se gana: (llevas, meta). */
    fun avance(s: Sello): Pair<Int, Int>? {
        val paginas = _paginas.value
        return when (s) {
            // La de hoy cuenta cuando la acabes; mientras, la racha es la que traías ayer y no cero.
            Sello.SEMANA -> rachaDePaginas(if (paginas.lastOrNull()?.let { it.dia == hoy() && !it.casiCompleta } == true) paginas.dropLast(1) else paginas).actual to 7
            Sello.DESCUBRIDOR -> paginas.sumOf { p -> p.entradas.count { it.tipo == "nueva" && it.clave in p.escuchadas } } to 50
            Sello.DIA_100 -> paginas.size to 100
            Sello.UN_ANIO -> paginas.size to 365
            else -> null
        }
    }

    /**
     * Cada entrada de la página con la canción que suena: las tuyas por su archivo; las de internet, si ya la tienes
     * (la descargaste, p. ej. con "Guardar día"), suena TU archivo; si no, de internet. Las tuyas borradas se brincan.
     */
    fun resolver(p: PaginaGrimorio, porId: Map<Long, Song>): List<Pair<EntradaGrimorio, Song>> {
        val porNombre by lazy {
            porId.values.filter { !it.esRemota }.associateBy { nombre(it.title, it.artist) }
        }
        return p.entradas.mapNotNull { e ->
            val s = when {
                e.local != null -> porId[e.local]
                e.yt != null -> porNombre[nombre(e.yt.titulo, e.yt.artista)] ?: Remotas.registrar(e.yt.copy(artista = sinRepetidos(e.yt.artista)))
                else -> null
            }
            s?.let { e to it }
        }
    }

    /** "Charles Ans, BCN, Charles Ans" → "Charles Ans, BCN". */
    fun sinRepetidos(artista: String): String =
        artista.split(", ").map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { dev.moros.onix.data.normalTexto(it) }.joinToString(", ")

    private fun nombre(titulo: String, artista: String) =
        dev.moros.onix.data.normalTexto(titulo) + "|" + dev.moros.onix.data.normalTexto(dev.moros.onix.data.artistaPrincipal(artista))

    /** Las canciones de una página como Song, en su orden. */
    fun cancionesDe(p: PaginaGrimorio, porId: Map<Long, Song>): List<Song> = resolver(p, porId).map { it.second }

    /** En qué canción de la página vas: la primera que falta por sonar. Con todas escuchadas, desde el principio. */
    fun porDondeVas(p: PaginaGrimorio, claves: List<String> = p.entradas.map { it.clave }, puede: (Int) -> Boolean = { true }): Int =
        claves.indices.firstOrNull { claves[it] !in p.escuchadas && puede(it) } ?: claves.indices.firstOrNull(puede) ?: 0

    /** La clave (de su entrada) de una canción en esa página, o null si no es de ella. */
    fun claveEnPagina(p: PaginaGrimorio, song: Song, porId: Map<Long, Song>): String? =
        resolver(p, porId).firstOrNull { it.second.id == song.id }?.first?.clave

    /** La clave de una canción para marcarla en su página. */
    fun claveDe(song: Song): String = Remotas.recomendacion(song)?.ytId?.let { "yt:$it" } ?: song.id.toString()
}
