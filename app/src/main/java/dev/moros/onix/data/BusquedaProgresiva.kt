package dev.moros.onix.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

internal val ResultadosBusqueda.tieneResultados: Boolean
    get() = canciones.isNotEmpty() || videos.isNotEmpty() || otros.isNotEmpty() || artistas.isNotEmpty() ||
        albumes.isNotEmpty() || listas.isNotEmpty()

/** Cada consulta aporta una sección. Un solo colector reúne las respuestas en el orden en que llegan. */
internal fun reunirSecciones(vararg consultas: suspend () -> ResultadosBusqueda): Flow<ResultadosBusqueda> = flow {
    var crudo = ResultadosBusqueda()
    channelFlow {
        for (consulta in consultas) launch(Dispatchers.IO) {
            val parte = try {
                consulta()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ResultadosBusqueda(fallo = true)
            }
            send(parte)
        }
    }.collect { parte ->
        crudo = crudo.unir(parte)
        emit(crudo)
    }
}

internal fun ResultadosBusqueda.unir(parte: ResultadosBusqueda): ResultadosBusqueda {
    val pistas = (canciones + parte.canciones).distinctBy { it.clave }
    val ids = pistas.mapTo(mutableSetOf()) { it.clave }
    val clips = (videos + parte.videos).filter { ids.add(it.clave) }
    // El mismo título con otro intérprete o versión sigue siendo un resultado diferente.
    val versiones = mutableSetOf<Pair<String, String>>()
    fun nueva(pista: Recomendacion): Boolean {
        if (pista.artista.isBlank()) return true
        return versiones.add(pista.titulo.trim().lowercase() to pista.artista.trim().lowercase())
    }
    (pistas + clips).forEach { nueva(it) }
    return ResultadosBusqueda(
        canciones = pistas, videos = clips,
        otros = (otros + parte.otros).filter { ids.add(it.clave) && nueva(it) },
        artistas = (artistas + parte.artistas).distinctBy { it.canal },
        albumes = (albumes + parte.albumes).distinctBy { it.album ?: it.id },
        listas = (listas + parte.listas).distinctBy { it.id },
        fallo = fallo || parte.fallo,
        paginas = paginas + parte.paginas,
    )
}

enum class GrupoBusqueda(val titulo: String, val porPagina: Int) {
    CANCIONES("Canciones", 10), ARTISTAS("Artistas", 6), ALBUMES("Álbumes", 8),
    VIDEOS("Videos", 6), LISTAS("Playlists", 8), OTROS("Más resultados", 15)
}

internal fun ResultadosBusqueda.cantidad(grupo: GrupoBusqueda): Int = when (grupo) {
    GrupoBusqueda.CANCIONES -> canciones.size
    GrupoBusqueda.ARTISTAS -> artistas.size
    GrupoBusqueda.ALBUMES -> albumes.size
    GrupoBusqueda.VIDEOS -> videos.size
    GrupoBusqueda.LISTAS -> listas.size
    GrupoBusqueda.OTROS -> otros.size
}

internal data class DestacadoBusqueda(val grupo: GrupoBusqueda, val indice: Int)

// Exige una coincidencia clara. Ante empates se conserva el orden de las secciones elegidas.
internal fun ResultadosBusqueda.destacado(texto: String, grupos: List<GrupoBusqueda>): DestacadoBusqueda? {
    val q = texto.trim()
    if (q.isEmpty()) return null
    var mejor: DestacadoBusqueda? = null
    var maximo = 0
    for (grupo in grupos) {
        fun evaluar(i: Int, titulo: String, autor: String = "") {
            val valor = puntuacionBusqueda(q, titulo, autor)
            if (valor > maximo) {
                maximo = valor
                mejor = DestacadoBusqueda(grupo, i)
            }
        }
        when (grupo) {
            GrupoBusqueda.ARTISTAS -> artistas.forEachIndexed { i, a -> evaluar(i, a.nombre) }
            GrupoBusqueda.ALBUMES -> albumes.forEachIndexed { i, a -> evaluar(i, a.titulo, a.autor) }
            GrupoBusqueda.LISTAS -> listas.forEachIndexed { i, l -> evaluar(i, l.titulo, l.autor) }
            GrupoBusqueda.CANCIONES -> canciones.forEachIndexed { i, c -> evaluar(i, c.titulo, c.artista) }
            GrupoBusqueda.VIDEOS -> videos.forEachIndexed { i, c -> evaluar(i, c.titulo, c.artista) }
            GrupoBusqueda.OTROS -> otros.forEachIndexed { i, c -> evaluar(i, c.titulo, c.artista) }
        }
    }
    return mejor
}

private val acentosBusqueda = Regex("""\p{M}+""")
private val separadoresBusqueda = Regex("""[^\p{L}\p{N}]+""")
private fun palabras(t: String): String = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD)
    .replace(acentosBusqueda, "").lowercase().replace(separadoresBusqueda, " ").trim()

// Solo influye en el orden. Los perfiles se siguen identificando por canal.
internal fun puntuacionBusqueda(texto: String, titulo: String, autor: String): Int {
    if (texto.equals(titulo.trim(), true)) return 100
    val q = palabras(texto)
    val t = palabras(titulo)
    if (q.isBlank() || t.isBlank()) return 0
    val a = palabras(autor)
    if (q == t) return 96
    if (q == "$t $a" || q == "$a $t") return 105
    val consulta = q.split(' ').distinct()
    val principal = t.split(' ')
    val todas = principal + a.split(' ')
    if (consulta.any { it in principal } && consulta.all { it in todas }) return when {
        t.startsWith("$q ") -> 86
        todas.distinct().size == consulta.size -> 91
        else -> 78
    }
    // Una letra omitida o añadida, solo en palabras largas y con el resto del título presente.
    if (consulta.size == principal.size && consulta.indices.all { i ->
        val x = consulta[i]
        val y = principal[i]
        x == y || (minOf(x.length, y.length) >= 5 && kotlin.math.abs(x.length - y.length) == 1 &&
            (if (x.length > y.length) x else y).let { larga ->
                val corta = if (x.length > y.length) y else x
                val pos = corta.indices.firstOrNull { corta[it] != larga[it] } ?: corta.length
                larga.removeRange(pos, pos + 1) == corta
            })
    }) return 63
    return 0
}

internal fun ResultadosBusqueda.ordenar(texto: String): ResultadosBusqueda = copy(
    canciones = canciones.sortedByDescending { puntuacionBusqueda(texto, it.titulo, it.artista) },
    videos = videos.sortedByDescending { puntuacionBusqueda(texto, it.titulo, it.artista) },
    otros = otros.sortedByDescending { puntuacionBusqueda(texto, it.titulo, it.artista) },
    artistas = artistas.sortedByDescending { puntuacionBusqueda(texto, it.nombre, "") },
    albumes = albumes.sortedByDescending { puntuacionBusqueda(texto, it.titulo, it.autor) },
    listas = listas.sortedByDescending { puntuacionBusqueda(texto, it.titulo, it.autor) },
)

private val versionesBusqueda = listOf(
    Regex("""\b(remix|remezcla|rework)\b""") to "Remix",
    Regex("""\b(en vivo|live at|live from|live in|en directo|live session)\b|(?:\(live\)|\[live\])|[-–] live$""") to "En vivo",
    Regex("""\bcover\b""") to "Cover",
    Regex("""\b(acustic[oa]|acoustic|unplugged)\b""") to "Acústico",
    Regex("""\b(instrumental|karaoke)\b""") to "Instrumental",
    Regex("""\bremaster(ed|izad[oa])?\b""") to "Remaster",
    Regex("""\bslowed\b""") to "Slowed",
    Regex("""\bsped[ -]?up\b""") to "Sped up",
)
internal fun versionBusqueda(titulo: String): String? {
    val limpio = java.text.Normalizer.normalize(titulo, java.text.Normalizer.Form.NFD)
        .replace(acentosBusqueda, "").lowercase().trim()
    return versionesBusqueda.filter { it.first.containsMatchIn(limpio) }
        .joinToString(" · ") { it.second }.ifEmpty { null }
}

internal fun sugerenciasLocales(texto: String, opciones: Sequence<String>): List<String> {
    val q = texto.trim()
    if (q.length < 2) return emptyList()
    return opciones.map { it.trim() }.filter { it.contains(q, true) && !it.equals(q, true) }
        .distinctBy { it.lowercase() }.take(6).toList()
}

// Caché de la pantalla, sin persistir términos de búsqueda en disco.
internal class MemoriaBusqueda(private val reloj: () -> Long) {
    private val entradas = linkedMapOf<String, Pair<Long, ResultadosBusqueda>>()

    fun leer(texto: String): ResultadosBusqueda? {
        val (inicio, resultados) = entradas[texto.trim().lowercase()] ?: return null
        return resultados.takeIf { reloj() - inicio < 120_000L }
    }

    fun guardar(texto: String, resultados: ResultadosBusqueda) {
        if (resultados.fallo || !resultados.tieneResultados) return
        val clave = texto.trim().lowercase()
        entradas.remove(clave)
        if (entradas.size >= 6) entradas.remove(entradas.keys.first())
        entradas[clave] = reloj() to resultados
    }
}

// Un token nulo pide la primera página específica de una sección de la búsqueda mixta.
data class PasoBusqueda(val token: String? = null, val enUrl: Boolean = false)

internal fun ResultadosBusqueda.visibles(limites: Map<GrupoBusqueda, Int>): ResultadosBusqueda {
    fun limite(g: GrupoBusqueda) = limites[g] ?: g.porPagina
    return copy(
        canciones = canciones.take(limite(GrupoBusqueda.CANCIONES)),
        artistas = artistas.take(limite(GrupoBusqueda.ARTISTAS)),
        albumes = albumes.take(limite(GrupoBusqueda.ALBUMES)),
        videos = videos.take(limite(GrupoBusqueda.VIDEOS)),
        listas = listas.take(limite(GrupoBusqueda.LISTAS)),
        otros = otros.take(limite(GrupoBusqueda.OTROS)),
    )
}

internal data class PaginasBusqueda(
    val datos: ResultadosBusqueda = ResultadosBusqueda(),
    val limites: Map<GrupoBusqueda, Int> = emptyMap(),
    private val usados: Set<Pair<GrupoBusqueda, PasoBusqueda>> = emptySet(),
) {
    private fun limite(g: GrupoBusqueda) = limites[g] ?: g.porPagina
    fun hayMas(g: GrupoBusqueda) = datos.cantidad(g) > limite(g) || g in datos.paginas

    // Primero revela lo ya descargado. Nunca encadena pedidos aunque una página solo traiga repetidos.
    suspend fun ampliar(g: GrupoBusqueda, pedir: suspend (PasoBusqueda) -> ResultadosBusqueda?): PaginasBusqueda? {
        val cantidad = datos.cantidad(g)
        if (cantidad > limite(g)) return copy(limites = limites + (g to minOf(cantidad, limite(g) + g.porPagina)))
        val paso = datos.paginas[g] ?: return this
        val pagina = pedir(paso) ?: return null
        val vistos = usados + (g to paso)
        val siguiente = pagina.paginas[g]?.takeUnless { (g to it) in vistos }
        val unido = datos.copy(paginas = datos.paginas - g).unir(pagina.copy(
            paginas = if (siguiente == null) emptyMap() else mapOf(g to siguiente),
        ))
        return PaginasBusqueda(unido, limites + (g to minOf(unido.cantidad(g), cantidad + g.porPagina)), vistos)
    }
}

// Como máximo una consulta en curso y cuatro por minuto, incluso si se teclea muy despacio.
internal class SugerenciasRed(private val reloj: () -> Long) {
    private val cache = linkedMapOf<String, Pair<Long, List<String>>>()
    private val pedidos = mutableListOf<Long>()
    private val turno = kotlinx.coroutines.sync.Mutex()
    private var reanudar = 0L

    suspend fun obtener(texto: String, pedir: suspend (String) -> List<String>?): List<String> {
        val q = texto.trim().lowercase()
        if (q.length < 3 || !turno.tryLock()) return emptyList()
        try {
            val ahora = reloj()
            cache[q]?.let { if (ahora - it.first < 300_000) return it.second }
            pedidos.removeAll { ahora - it >= 60_000 }
            if (ahora < reanudar || pedidos.size >= 4) return emptyList()
            pedidos += ahora
            reanudar = ahora + 4_000
            val lista = pedir(q)
            if (lista == null) {
                reanudar = reloj() + 60_000
                return emptyList()
            }
            cache.remove(q)
            if (cache.size >= 24) cache.remove(cache.keys.first())
            cache[q] = ahora to lista
            return lista
        } finally {
            turno.unlock()
        }
    }
}

/** Lo que va en la tarjeta grande de arriba de "Todo". */
internal sealed interface MejorResultado {
    data class Artista(val artista: InnerTube.ArtistaYt) : MejorResultado
    data class Cancion(val cancion: Recomendacion) : MejorResultado
}

/**
 * El artista solo si lo escribiste casi completo (al menos 3 letras y la mitad de su nombre, o la búsqueda
 * entera es él): escribir "pe" no debe tapar las canciones con Peso Pluma. Si no, la canción que más se parece.
 */
internal fun ResultadosBusqueda.mejorResultado(texto: String): MejorResultado? {
    val q = palabras(texto)
    if (q.isEmpty()) return null
    artistas.firstOrNull { a ->
        val n = palabras(a.nombre)
        n == q || (n.startsWith(q) && q.length >= 3 && q.length * 2 >= n.length)
    }?.let { return MejorResultado.Artista(it) }
    val pistas = canciones.ifEmpty { videos }.ifEmpty { otros }
    val mejor = pistas.take(6).maxByOrNull { puntuacionBusqueda(texto, it.titulo, it.artista) } ?: return null
    return MejorResultado.Cancion(mejor)
}

/** Una canción con sus otras versiones (remix, en vivo, de otro que la canta…), en el orden de la búsqueda. */
internal data class ConVersiones(val principal: Recomendacion, val versiones: List<Recomendacion>)

private val entreParentesis = Regex("""\([^)]*\)|\[[^]]*]""")

private val guionDeTitulo = Regex("""\s[-–—|]\s""")
/** Lo que acompaña a "remix" o "en vivo" sin ser parte del nombre de la canción. */
private val rellenoDeVersion = setOf("version", "live", "oficial", "official", "video", "audio", "lyrics", "letra", "visualizer")

/**
 * El título sin lo que dice qué versión es: "Ella Baila Sola (En Vivo)" y "Ella Baila Sola - Remix" quedan igual.
 * En YouTube muchos títulos son "Artista - Canción": el pedazo que es el [artista] se quita y los demás se conservan.
 * Quedarse solo con lo de antes del guion juntaba todas las canciones de un artista como si fueran versiones de una.
 */
internal fun tituloBase(titulo: String, artista: String): String {
    val quien = palabras(artistaPrincipal(artista))
    val partes = titulo.replace(entreParentesis, " ").split(guionDeTitulo).mapNotNull { parte ->
        if (quien.isNotEmpty() && palabras(artistaPrincipal(parte)) == quien) return@mapNotNull null
        val limpia = versionesBusqueda.fold(palabras(parte)) { t, (patron, _) -> t.replace(patron, " ") }
            .split(' ').filter { it.isNotEmpty() }
        limpia.takeUnless { l -> l.all { it in rellenoDeVersion || it.all(Char::isDigit) } }?.joinToString(" ")
    }
    return partes.joinToString(" ").ifEmpty { palabras(titulo) }
}

/**
 * Junta las versiones de una misma canción. Dos títulos iguales de artistas distintos solo se juntan si una
 * de las dos dice qué versión es: "Rosa" de dos artistas que no tienen nada que ver siguen siendo dos.
 */
internal fun agruparVersiones(lista: List<Recomendacion>): List<ConVersiones> {
    val grupos = mutableListOf<Pair<Recomendacion, MutableList<Recomendacion>>>()
    for (c in lista) {
        val base = tituloBase(c.titulo, c.artista)
        val artista = palabras(artistaPrincipal(c.artista))
        val etiqueta = versionBusqueda(c.titulo) != null
        val grupo = grupos.firstOrNull { (p, _) ->
            tituloBase(p.titulo, p.artista) == base &&
                (palabras(artistaPrincipal(p.artista)) == artista || etiqueta || versionBusqueda(p.titulo) != null)
        }
        if (grupo == null) grupos += c to mutableListOf() else grupo.second += c
    }
    return grupos.map { (p, v) -> ConVersiones(p, v) }
}

/**
 * El "texto fantasma" de la barra: lo que falta de tu búsqueda reciente más nueva que empieza igual que lo
 * escrito. Solo sale de TU historial (nada viaja a internet) y nunca se usa al darle Buscar: solo si lo tocas.
 */
internal fun restoFantasma(escrito: String, recientes: List<String>): String? {
    if (escrito.isBlank()) return null
    val r = recientes.firstOrNull { it.length > escrito.length && it.startsWith(escrito, ignoreCase = true) } ?: return null
    return r.substring(escrito.length)
}

/** ¿El texto lleva todas las palabras de la búsqueda (sin acentos ni mayúsculas)? */
internal fun coincideBusqueda(texto: String, busqueda: String): Boolean {
    val t = palabras(texto)
    return palabras(busqueda).split(' ').filter { it.isNotEmpty() }.let { ps -> ps.isNotEmpty() && ps.all { it in t } }
}

/** Distancia de edición (para "¿Quisiste decir…?"), con tope para no gastar en textos largos. */
private fun distancia(a: String, b: String): Int {
    if (kotlin.math.abs(a.length - b.length) > 2) return 3
    var previa = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val fila = IntArray(b.length + 1)
        fila[0] = i
        for (j in 1..b.length) {
            fila[j] = minOf(previa[j] + 1, fila[j - 1] + 1, previa[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        previa = fila
    }
    return previa[b.length]
}

/** Un nombre de los tuyos que se escribe casi igual (hasta 2 letras de diferencia), para "¿Quisiste decir…?". */
internal fun quisisteDecir(busqueda: String, nombres: Sequence<String>): String? {
    val q = palabras(busqueda)
    if (q.length < 4) return null
    return nombres.map { it.trim() }.filter { it.isNotEmpty() }
        .map { it to distancia(q, palabras(it)) }
        .filter { it.second in 1..2 }
        .minByOrNull { it.second }?.first
}
