package dev.moros.onix.juego

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moros.onix.data.Categoria
import dev.moros.onix.data.DelDia
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.EtiquetasMb
import dev.moros.onix.data.InnerTube
import dev.moros.onix.data.Letras
import dev.moros.onix.data.ListasYt
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Radios
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.TopMexico
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.conInternet
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.normalTexto
import dev.moros.onix.ui.Conexion
import dev.moros.onix.ui.pesoDeUso
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/** Las épocas que se pueden escoger y cómo se buscan. */
internal enum class Epoca(val clave: String, val nombre: String, val busca: String) {
    SESENTA("60", "Los 60", "éxitos de los 60 en español e inglés"),
    SETENTA("70", "Los 70", "éxitos de los 70 en español e inglés"),
    OCHENTA("80", "Los 80", "éxitos de los 80 en español e inglés"),
    NOVENTA("90", "Los 90", "éxitos de los 90 en español e inglés"),
    DOS_MIL("2000", "Los 2000", "éxitos de los 2000 en español e inglés"),
    DIEZ("2010", "Los 2010", "éxitos de los 2010 en español e inglés"),
}

/**
 * «Adivina la canción»: lo que se guarda y de dónde salen las canciones. La de hoy son cinco tuyas, las mismas todo el día, y lleva la racha; las demás son las que
 * quieras y solo guardan tu mejor partida. Nada de esto cuenta como escucha: no pasa por el reproductor de la app.
 */
internal object Juego {
    /** Como se llama en la app y desde dónde suena lo que se oiga después de jugar. */
    const val NOMBRE = "Adivina la canción"

    const val HOY = "hoy"
    const val TUYA = "tuya"
    const val ARTISTA = "artista"
    const val EPOCA = "epoca"
    const val MEXICO = "mexico"

    /** [vistas] = las últimas que salieron en lo tuyo. [mejores] va por manera de jugar. */
    @Serializable
    data class Guardado(
        val dia: String = "", val hoy: Partida? = null, val racha: Int = 0, val ultimo: String? = null, val mejores: Map<String, Int> = emptyMap(),
        val marcas: Map<String, Marca> = emptyMap(), val vistas: List<String> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val candado = Mutex()
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val NO_REPETIR = 60
    private const val MARCAS = 400
    /** De las que más oyes: más abajo ya son canciones que ni tú te sabes. */
    private const val DE_LO_TUYO = 150
    private fun archivo(c: Context) = File(c.filesDir, "juego.json")

    /** Estado de Compose. null = todavía no se lee. */
    var guardado by mutableStateOf<Guardado?>(null)
        private set

    /** La que se está jugando: girar el celular o salirse un momento no la pierde. */
    var abierta: Partida? = null

    /** La de hoy, si ya se armó. */
    val deHoy: Partida? get() = guardado?.takeIf { it.dia == DelDia.hoy() }?.hoy
    val racha: Int get() = guardado?.let { CuentasDelJuego.rachaViva(it.racha, it.ultimo, DelDia.hoy()) } ?: 0
    fun mejor(modo: String): Int? = guardado?.mejores?.get(manera(modo))
    private fun manera(modo: String) = modo.substringBefore(':')

    private fun leer(c: Context): Guardado =
        guardado ?: (runCatching { json.decodeFromString<Guardado>(archivo(c).readText()) }.getOrNull() ?: Guardado()).also { guardado = it }

    suspend fun cargar(context: Context) = withContext(Dispatchers.IO) { leer(context); Unit }

    private fun guardar(c: Context, g: Guardado) {
        guardado = g
        val app = c.applicationContext
        alcance.launch {
            candado.withLock {
                // Lo último que haya, no lo de cuando se pidió: dos seguidas pueden llegar volteadas.
                runCatching {
                    val tmp = File(app.filesDir, "juego.tmp")
                    tmp.writeText(json.encodeToString(guardado ?: return@withLock))
                    tmp.renameTo(archivo(app))
                }
            }
        }
    }

    // ── De dónde salen ──

    private fun comoPregunta(s: Song): Recomendacion =
        Remotas.recomendacion(s)?.let { r -> if (r.duracion > 0) r else r.copy(duracion = (s.durationMs / 1000).toInt()) }
            ?: Recomendacion("local:${s.id}", s.title, s.artist, (s.durationMs / 1000).toInt())

    /** La canción para oírla. null = ya no está en el celular. */
    fun cancion(c: Recomendacion, porId: Map<Long, Song>): Song? =
        if (c.ytId != null) Remotas.registrar(c) else c.clave.removePrefix("local:").toLongOrNull()?.let(porId::get)

    /** Lo tuyo, la que más oyes primero. Sin internet, solo lo que está en el celular. */
    fun tuyas(registro: List<Escucha>, porId: Map<Long, Song>): List<Song> {
        val peso = pesoDeUso(registro)
        return conInternet(registro, porId).values.filter { !Radios.esRadio(it) && (!Conexion.soloLocal || !it.esRemota) && CuentasDelJuego.sirve(comoPregunta(it)) }
            .sortedByDescending { peso[it.id] ?: 0.0 }
    }

    private suspend fun tuyas(context: Context, porId: Map<Long, Song>) = tuyas(PlayLog(context).all(), porId).map(::comoPregunta)

    /** Con cuántas canciones en común se parecen dos artistas, por sus etiquetas. */
    private fun parecido(a: String, b: String): Double {
        val x = EtiquetasMb.de(a).toSet()
        val y = EtiquetasMb.de(b).toSet()
        return if (x.isEmpty() || y.isEmpty()) 0.0 else x.intersect(y).size.toDouble() / x.union(y).size
    }

    private fun deLoTuyo(modo: String, nombre: String, tuyas: List<Recomendacion>, vistas: Set<String>, azar: Random): Partida? {
        if (tuyas.size < PARA_JUGAR) return null
        val bolsa = tuyas.take(DE_LO_TUYO)
        return CuentasDelJuego.partida(modo, nombre, conReserva(bolsa, vistas, azar), bolsa, azar, ::parecido)
    }

    /** Cinco y unas de más por si alguna no se puede oír; primero las que ya están en el celular. */
    private fun conReserva(bolsa: List<Recomendacion>, vistas: Set<String>, azar: Random): List<Recomendacion> {
        val cinco = CuentasDelJuego.escoge(bolsa, POR_PARTIDA, vistas, azar)
        val ya = cinco.map(CuentasDelJuego::clave).toSet()
        return cinco + CuentasDelJuego.escoge(bolsa.filterNot { CuentasDelJuego.clave(it) in ya }, DE_MAS, vistas, azar).sortedBy { it.ytId != null }
    }
    private const val DE_MAS = 5

    /** Arma la de hoy. Ya armada no hace nada; con muy pocas canciones se queda en null. */
    suspend fun pedirHoy(context: Context, porId: Map<Long, Song>) = withContext(Dispatchers.IO) {
        val dia = DelDia.hoy()
        val g = leer(context)
        // Una canción que se borró no se puede preguntar: la de hoy se vuelve a armar, pero solo si no se ha empezado.
        if (g.dia == dia && g.hoy != null && (g.hoy.empezo || g.hoy.preguntas.all { cancion(it.cancion, porId) != null })) return@withContext
        val p = deLoTuyo(HOY, "La de hoy", tuyas(context, porId), g.vistas.toSet(), Random(dia.hashCode()))?.copy(dia = dia) ?: return@withContext
        val ahora = leer(context)
        guardar(context, ahora.copy(dia = dia, hoy = p, vistas = conVistas(ahora, p)))
    }

    private fun conVistas(g: Guardado, p: Partida) = (p.preguntas.map { CuentasDelJuego.clave(it.cancion) } + g.vistas).distinct().take(NO_REPETIR)

    /** Otras cinco de donde diga [modo] (como «artista:Nombre»). null = no se pudo: no hay internet o no alcanzan. */
    suspend fun arma(context: Context, modo: String, porId: Map<Long, Song>): Partida? = withContext(Dispatchers.IO) {
        val azar = Random(System.nanoTime())
        val vistas = leer(context).vistas.toSet()
        val cual = modo.substringAfter(':', "")
        val p = when (manera(modo)) {
            ARTISTA -> {
                val suyas = tuyas(context, porId).filter { normalTexto(artistaPrincipal(it.artista)) == normalTexto(cual) }
                val bolsa = (suyas + if (Conexion.soloLocal) emptyList() else deArtista(cual)).distinctBy(CuentasDelJuego::clave)
                if (bolsa.size < DE_UN_ARTISTA) null else CuentasDelJuego.partida(modo, cual, conReserva(bolsa, vistas, azar), bolsa, azar)
            }
            EPOCA -> Epoca.entries.firstOrNull { it.clave == cual }?.let { e ->
                val bolsa = deEpoca(context, e)
                CuentasDelJuego.partida(modo, e.nombre, conReserva(bolsa, vistas, azar), bolsa, azar)
            }
            MEXICO -> {
                val bolsa = deMexico(context)
                CuentasDelJuego.partida(modo, "Lo más oído en México", conReserva(bolsa, vistas, azar), bolsa, azar)?.let { conLink(context, it) }
            }
            else -> deLoTuyo(TUYA, "Tu música", tuyas(context, porId), vistas, azar)
        }
        if (p != null) leer(context).let { guardar(context, it.copy(vistas = conVistas(it, p))) }
        p
    }
    /** Menos de estas de un solo artista y las opciones ya se sabrían de memoria. */
    const val DE_UN_ARTISTA = 8

    /** Sus canciones más oídas. */
    private fun deArtista(nombre: String): List<Recomendacion> {
        val canal = InnerTube.buscarArtista(nombre)?.canal ?: return emptyList()
        val pagina = InnerTube.artista(canal) ?: return emptyList()
        val todas = pagina.listaCanciones?.takeIf { pagina.canciones.size < DE_LAS_SUYAS }?.let { InnerTube.cancionesTodas(it, DE_LAS_SUYAS) }
        return todas.orEmpty().ifEmpty { pagina.canciones }.filter { it.ytId != null && normalTexto(artistaPrincipal(it.artista)) == normalTexto(nombre) }.take(DE_LAS_SUYAS)
    }
    private const val DE_LAS_SUYAS = 40

    /** De varias playlists de esa época, la que sale en más primero: esa es la que todos conocen. */
    private suspend fun deEpoca(context: Context, e: Epoca): List<Recomendacion> {
        val cat = Categoria("juego:${e.clave}", e.nombre, "Playlists", listOf(e.busca))
        ListasYt.pedir(context, cat)
        withTimeoutOrNull(ESPERA) { do delay(300) while (ListasYt.cargando(cat.clave)) }
        val listas = ListasYt.estado[cat.clave].orEmpty().filter { it.canciones.isNotEmpty() }
        val veces = listas.flatMap { l -> l.canciones.map(CuentasDelJuego::clave).distinct() }.groupingBy { it }.eachCount()
        return listas.flatMap { l -> l.canciones.withIndex() }.filter { it.value.ytId != null }.distinctBy { CuentasDelJuego.clave(it.value) }
            .sortedWith(compareByDescending<IndexedValue<Recomendacion>> { veces[CuentasDelJuego.clave(it.value)] ?: 0 }.thenBy { it.index }).map { it.value }.take(100)
    }
    private const val ESPERA = 45_000L

    private suspend fun deMexico(context: Context): List<Recomendacion> {
        if (TopMexico.clasificacion == null) TopMexico.pedir(context)
        withTimeoutOrNull(ESPERA) { while (TopMexico.clasificacion == null) delay(300) }
        return TopMexico.clasificacion?.lista?.canciones.orEmpty()
    }

    /** El top trae nombres, no canciones: aquí se buscan nada más las de la partida, y la que no salga se queda fuera. */
    private suspend fun conLink(context: Context, p: Partida): Partida? {
        val con = mutableListOf<Pregunta>()
        for (q in p.preguntas + p.reserva) {
            TopMexico.resolver(context, q.cancion)?.let { con += q.copy(cancion = it) }
            if (con.size == POR_PARTIDA + 1) break
        }
        return if (con.size < POR_PARTIDA) null else p.copy(preguntas = con.take(POR_PARTIDA), reserva = con.drop(POR_PARTIDA))
    }

    // ── Dejarla lista ──

    private val listas = ConcurrentHashMap<String, Deferred<Long?>>()

    /**
     * Deja lista una canción y dice desde dónde suena (null = no se puede oír). Se pide desde la anterior, para no esperar entre una y otra: lo que tarda de una de
     * internet es sacar su enlace.
     */
    suspend fun prepara(context: Context, c: Recomendacion, porId: Map<Long, Song>): Long? {
        val app = context.applicationContext
        val lista = listas.getOrPut(c.clave) {
            alcance.async {
                val song = cancion(c, porId) ?: return@async null
                val letra = async { runCatching { Letras.conTiempos(app, song) }.getOrNull() }
                if (c.ytId != null && runCatching { Remotas.enlace(app, c.ytId) }.isFailure) return@async null
                // Saber si la letra dice el título es un cuidado de más: por eso no se espera mucho.
                CuentasDelJuego.desde(withTimeoutOrNull(2_500) { letra.await() }, c.titulo, song.durationMs)
            }
        }
        return lista.await().also { if (it == null) listas.remove(c.clave) }
    }

    // ── Cómo va ──

    /** Se anota cada paso de la de hoy: salirse y volver a entrar no da otra oportunidad. [antes] = como estaba. */
    fun anotar(context: Context, antes: Partida, p: Partida) {
        var g = leer(context)
        if (p.modo == HOY && p.dia == g.dia) g = g.copy(hoy = p)
        if (!antes.ronda.fin && p.ronda.fin) {
            val clave = CuentasDelJuego.clave(p.actual.cancion)
            val m = g.marcas[clave] ?: Marca(p.actual.cancion)
            val suya = m.copy(cancion = p.actual.cancion, fallas = if (p.ronda.puntos > 0) 0 else m.fallas + 1, cuando = System.currentTimeMillis())
            // Solo se recuerdan las que se resisten: las que sí salen no dicen nada.
            val marcas = if (suya.fallas == 0) g.marcas - clave else g.marcas + (clave to suya)
            g = g.copy(marcas = if (marcas.size <= MARCAS) marcas else marcas.entries.sortedByDescending { it.value.cuando }.take(MARCAS).associate { it.key to it.value })
        }
        if (!antes.acabo && p.acabo) {
            if (p.modo == HOY) {
                // El día en que se armó: si se acaba pasadas las 5, sigue siendo la de ayer.
                if ((g.ultimo ?: "") < p.dia) g = g.copy(racha = CuentasDelJuego.rachaAlAcabar(g.racha, g.ultimo, p.dia), ultimo = p.dia)
            } else {
                val como = manera(p.modo)
                g = g.copy(mejores = g.mejores + (como to maxOf(p.puntos, g.mejores[como] ?: 0)))
            }
        }
        guardar(context, g)
    }
}
