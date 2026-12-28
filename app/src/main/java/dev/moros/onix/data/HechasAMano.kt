package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.scale
import dev.moros.onix.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Las portadas animadas a mano: cada una con su propia [RecetaDePortada]. Vienen en la app y, una vez al día, se pregunta si hay nuevas; así llegan sin actualizar Foster. Se
 * ponen solas en la canción que traiga esa portada, mientras la persona no le haya puesto otra cosa.
 */
object HechasAMano {
    private const val PREFS = "hechas_a_mano"
    private const val EN_LA_APP = "portadas/hechas.json"
    private const val UN_DIA = 24L * 60 * 60 * 1000
    private const val TOPE = 2_000_000
    /** Con lo que empieza el [Dibujo.cual] de una. */
    private const val PREFIJO = "a-mano:"
    /** Con cuántos puntos se mide la firma: más chica que esto, lo que llega de internet y lo del archivo ya no dan lo mismo. */
    private const val PARA_MEDIR = 64

    @Serializable
    internal class Paquete(val version: Int = 0, val portadas: List<RecetaDePortada> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    var recetas by mutableStateOf(emptyList<RecetaDePortada>())
        private set
    var activo by mutableStateOf(true)
        private set
    @Volatile private var firmas: List<Pair<IntArray, RecetaDePortada>> = emptyList()

    fun iniciar(context: Context) { activo = prefs(context).getBoolean("activo", true) }

    fun activar(context: Context, si: Boolean) {
        activo = si
        prefs(context).edit().putBoolean("activo", si).apply()
    }

    /** Lee las que hay: las de la app o las que llegaron después, lo más nuevo. */
    suspend fun cargar(context: Context) = withContext(Dispatchers.IO) {
        val deLaApp = runCatching { context.assets.open(EN_LA_APP).bufferedReader().use { leer(it.readText()) } }.onFailure { Log.w("Foster", "No se pudieron leer las portadas", it) }.getOrNull()
        val bajadas = runCatching { archivo(context).takeIf { it.exists() }?.readText()?.let(::leer) }.getOrNull()
        poner(listOfNotNull(deLaApp, bajadas).maxByOrNull { it.version } ?: return@withContext)
    }

    internal fun leer(texto: String): Paquete = json.decodeFromString(Paquete.serializer(), texto)

    internal fun poner(p: Paquete) {
        val buenas = p.portadas.filter { it.seEntiende }.distinctBy { it.clave }
        firmas = buenas.mapNotNull { r -> FirmaDePortada.leer(r.firma)?.let { it to r } }
        recetas = buenas
    }

    /** Pregunta si hay nuevas, una vez al día. No sale nada de la persona: es el mismo archivo para todos. */
    suspend fun buscarNuevas(context: Context) = withContext(Dispatchers.IO) {
        if (!activo || !Servicio.ACTUALIZACIONES.activo) return@withContext
        val ahora = System.currentTimeMillis()
        if (ahora - prefs(context).getLong("ultima", 0L) < UN_DIA) return@withContext
        val texto = runCatching { bajar() }.getOrNull() ?: return@withContext
        prefs(context).edit().putLong("ultima", ahora).apply()
        val nuevas = runCatching { leer(texto) }.getOrNull()?.takeIf { it.portadas.isNotEmpty() } ?: return@withContext
        // A un lado y luego se cambia: si se corta a la mitad no quedan las viejas a medias.
        val aLado = File(context.filesDir, "portadas-hechas.nuevo")
        runCatching { aLado.writeText(texto); aLado.renameTo(archivo(context)) }
        Log.i("Foster", "Portadas hechas a mano: versión ${nuevas.version}")
        cargar(context)
    }

    private fun bajar(): String {
        val rama = if (BuildConfig.LAB) "lab" else "main"
        val c = URL("https://raw.githubusercontent.com/${Actualizaciones.REPO}/$rama/app/src/main/assets/$EN_LA_APP").openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", agenteOnix)
        try {
            check(c.responseCode == HttpURLConnection.HTTP_OK && c.contentLength < TOPE)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    // ── De quién es ──

    /** La de esta portada, si hay una. Se reconoce por cómo se ve: así sirve en todas las canciones del disco, del celular o de internet. */
    fun de(portada: Bitmap): RecetaDePortada? {
        val todas = firmas
        if (todas.isEmpty()) return null
        val suya = firma(portada) ?: return null
        return todas.map { FirmaDePortada.distancia(it.first, suya) to it.second }.minByOrNull { it.first }?.takeIf { it.first <= FirmaDePortada.PARECIDAS }?.second
    }

    internal fun firma(portada: Bitmap): IntArray? = runCatching {
        val b = Recortes.cuadrada(portada, 512)
        val chico = if (b.width == PARA_MEDIR) b else b.scale(PARA_MEDIR, PARA_MEDIR)
        FirmaDePortada.promedio(PedazosDePortada.puntos(chico), PARA_MEDIR)
    }.getOrNull()

    /** Lo que se anota de una: su nombre nada más. */
    fun dibujo(r: RecetaDePortada) = Dibujo(PREFIJO + r.clave)
    fun esDeAqui(d: Dibujo?): Boolean = d?.cual?.startsWith(PREFIJO) == true
    fun receta(d: Dibujo?): RecetaDePortada? = if (!esDeAqui(d)) null else recetas.firstOrNull { PREFIJO + it.clave == d?.cual }

    // ── La que se escribe sola lo hace una vez al día ──

    /** Verla escribirse cada vez que suena la canción cansa: la primera del día se escribe y las demás ya aparece escrita. */
    fun tocaEscribir(context: Context, r: RecetaDePortada): Boolean = r.seEscribe && prefs(context).getString("escrita:${r.clave}", null) != DelDia.hoy()
    fun yaSeEscribio(context: Context, r: RecetaDePortada) = prefs(context).edit().putString("escrita:${r.clave}", DelDia.hoy()).apply()

    // ── Su portada, para enseñarla ──

    private val turno = Mutex()
    /** Así dice la receta de un disco que no es de una sola persona: en la búsqueda estorba. */
    private const val VARIOS = "Varios artistas"

    /** La portada del disco de [r]: la app no la trae, la busca en YouTube Music (una sola vez) y comprueba que sea ella. */
    suspend fun portadaDe(context: Context, r: RecetaDePortada): Bitmap? {
        val anotada = prefs(context).getString("portada:${r.clave}", null)
        anotada?.let { url -> ImagenRemota.cargarLista(url, true)?.let { return it.asAndroidBitmap() } }
        val texto = if (r.artista == VARIOS) r.titulo else "${r.titulo} ${r.artista}"
        // Un sencillo no siempre sale entre los discos: si ahí no está, se busca como canción.
        val donde = listOf<() -> List<String>>(
            { InnerTube.buscarVarios(texto)?.albumes.orEmpty().sortedByDescending { InnerTube.mismoNombre(it.titulo, r.titulo) }.mapNotNull { it.portada } },
            { InnerTube.buscar(texto, InnerTube.SOLO_CANCIONES, 5).orEmpty().mapNotNull { it.portada } },
        )
        for (buscar in donde) for (url in turno.withLock { withContext(Dispatchers.IO) { buscar() } }.distinct().take(4)) {
            val b = ImagenRemota.cargarLista(url, true)?.asAndroidBitmap() ?: continue
            if (withContext(Dispatchers.Default) { de(b) }?.clave != r.clave) continue
            prefs(context).edit().putString("portada:${r.clave}", url).apply()
            return b
        }
        return null
    }

    private fun archivo(c: Context) = File(c.filesDir, "portadas-hechas.json")
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Una portada con su receta ya aplicada, lista para pintarse. */
class HechaAMano(
    val receta: RecetaDePortada,
    /** La portada, cuadrada. */
    val foto: Bitmap,
    /** Las zonas, tres por cuadro (rojo, verde y azul) y los cuadros uno junto a otro. */
    val zonas: Bitmap,
    /** La portada sin lo que se despega; null si nada se despega. */
    val fondo: Bitmap?,
    /** Si se escribe sola: por dónde va la pluma, y a qué hora le toca a cada punto (rojo y verde = la hora, azul = qué tanto tarda). */
    val escritura: Escritura? = null,
    val horas: Bitmap? = null,
)

/** Saca los pedazos de una portada según su receta. Son unas décimas de segundo; se quedan los últimos. */
object PedazosDePortada {
    private const val LADO = 800
    private const val EN_MEMORIA = 3
    private val turno = Mutex()
    private val ultimas = LinkedHashMap<Pair<RecetaDePortada, Bitmap>, HechaAMano>()

    suspend fun de(receta: RecetaDePortada, portada: Bitmap): HechaAMano? = turno.withLock {
        val cual = receta to portada
        ultimas[cual] ?: withContext(Dispatchers.Default) { runCatching { armar(receta, Recortes.cuadrada(portada, LADO)) }.onFailure { Log.w("Foster", "Sin pedazos: ${receta.clave}", it) }.getOrNull() }?.also {
            ultimas[cual] = it
            while (ultimas.size > EN_MEMORIA) ultimas.remove(ultimas.keys.first())
        }
    }

    internal fun armar(receta: RecetaDePortada, cuadro: Bitmap): HechaAMano {
        val n = ZonasDePortada.N
        val hechas = ZonasDePortada.de(receta, puntos(cuadro.scale(n, n)))
        val cuadros = ((hechas.size + 2) / 3).coerceAtLeast(1)
        val px = IntArray(n * cuadros * n) { 0xFF shl 24 }
        hechas.forEachIndexed { i, m ->
            val corre = 16 - 8 * (i % 3)
            for (k in m.indices) {
                val j = k / n * n * cuadros + (i / 3) * n + k % n
                px[j] = px[j] or ((m[k] * 255f + 0.5f).toInt().coerceIn(0, 255) shl corre)
            }
        }
        val sueltas = receta.sueltas
        val fondo = if (sueltas.isEmpty()) null else {
            val con = receta.nombresDeZonas.mapIndexedNotNull { i, nombre -> if (nombre in sueltas) receta.zonas.getValue(nombre) to hechas[i] else null }
            Bitmap.createBitmap(ZonasDePortada.sinLoSuelto(puntos(cuadro), cuadro.width, con), cuadro.width, cuadro.width, Bitmap.Config.ARGB_8888)
        }
        val escritura = if (receta.seEscribe) Escritura(receta.trazos, receta.segundosDeEscribir) else null
        val horas = escritura?.mapa(n)?.let { m -> Bitmap.createBitmap(IntArray(m.size) { (0xFF shl 24) or m[it] }, n, n, Bitmap.Config.ARGB_8888) }
        return HechaAMano(receta, cuadro, Bitmap.createBitmap(px, n * cuadros, n, Bitmap.Config.ARGB_8888), fondo, escritura, horas)
    }

    internal fun puntos(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
}
