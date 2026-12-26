package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.util.concurrent.ConcurrentHashMap

private val CIFRA = Regex(
    "^\\d[\\d.,\\s]*(?:(?:mil|k|m|b|bn|mm|mill[oó]n(?:es)?|millions?|billions?)\\s*)*(?:de\\s+)?" +
        "(?:reproducci[oó]n(?:es)?|visualizaci[oó]n(?:es)?|vistas?|views?|plays?|oyentes(?: mensuales)?|suscriptores|me gusta)$",
    RegexOption.IGNORE_CASE,
)

/** «98 M reproducciones» y parecidos: cuánto se ha oído, que YouTube Music pone en el mismo renglón que el artista. */
internal fun esCifra(t: String): Boolean = CIFRA.matches(t.replace('\u00A0', ' ').replace('\u202F', ' ').trim())

/** Un artista guardado. Si lo que se guardó era una cifra, se lee como que no se sabe de quién es. */
internal object NombreDeArtista : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("NombreDeArtista", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
    override fun deserialize(decoder: Decoder): String = decoder.decodeString().let { if (esCifra(it)) "" else it }
}

/**
 * Canciones de internet que se guardaron sin su artista (o con una cifra en su lugar). Se les busca de fondo, unas cuantas cada vez que se abre la app, y se apunta aquí por
 * su ID de YouTube: el historial no se reescribe, se completa al leerlo.
 */
object ArtistasPerdidos {
    private const val POR_VEZ = 25
    private val hallados = ConcurrentHashMap<String, String>()
    /** Por las que ya se preguntó y nadie supo: van al final, para que no le ganen el lugar a las demás cada vez que se abre la app. */
    private val sinRespuesta = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var cargado = false

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("artistas_hallados", Context.MODE_PRIVATE)

    fun cargar(c: Context) {
        if (cargado) return
        prefs(c).all.forEach { (yt, a) -> if (a is String) { if (a.isNotBlank()) hallados[yt] = a else sinRespuesta += yt } }
        cargado = true
    }

    /** El artista que ya se encontró para esta canción, si el suyo no se sabe. */
    fun completar(ytId: String?, artista: String): String = if (artista.isNotBlank() || ytId == null) artista else hallados[ytId].orEmpty()

    /** Pregunta por una (bloquea: red). null = no se pudo saber. */
    fun preguntar(c: Context, ytId: String): String? {
        hallados[ytId]?.let { return it }
        val a = InnerTube.artistaDe(ytId)?.takeIf { it.isNotBlank() } ?: return null
        hallados[ytId] = a
        prefs(c).edit().putString(ytId, a).apply()
        return a
    }

    /** Las que faltan, primero lo que está en tus listas y luego lo último que oíste. Las de [alFinal], hasta atrás. */
    internal fun faltan(deListas: List<CancionGuardada>, registro: List<Escucha>, yaHallados: Set<String>, alFinal: Set<String> = emptySet()): List<String> =
        (deListas.filter { it.artista.isBlank() }.map { it.ytId } + registro.asReversed().filter { it.artista.isBlank() }.mapNotNull { it.ytId })
            .distinct().filter { it !in yaHallados }.sortedBy { it in alFinal }

    suspend fun buscar(c: Context) = withContext(Dispatchers.IO) {
        cargar(c)
        val listas = PlaylistStore.get(c)
        FavoritasRemotas.cargar(c)
        val deListas = FavoritasRemotas.lista.value + listas.listas().flatMap { it.remotas }
        for (yt in faltan(deListas, PlayLog(c).all(), hallados.keys, sinRespuesta).take(POR_VEZ)) {
            if (!EstadoRed.hay.value) return@withContext
            // Si lo de fondo ya va frenado, las que falten se buscan la próxima vez.
            if (ContadorYt.comoFondo(true) { preguntar(c, yt) } == null) {
                if (ContadorYt.fueElFreno()) break
                if (sinRespuesta.add(yt)) prefs(c).edit().putString(yt, "").apply()
            }
            delay(2_000)
        }
        if (hallados.isEmpty()) return@withContext
        if (deListas.any { it.artista.isBlank() && hallados.containsKey(it.ytId) }) {
            listas.completarArtistas()
            withContext(Dispatchers.Main) { FavoritasRemotas.completarArtistas(c) }
        }
        PlayLog(c).completarArtistas()
    }
}
