package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.random.Random

/** Qué pedazo de una letra vale la pena ver solo y en grande. Sin Android, para poder probarlo. */
internal object CuentasDeVerso {
    data class Escogido(val ms: Long, val lineas: List<String>)

    private val PALABRA = Regex("[\\p{L}'’]+")
    /** Lo que se canta para llenar: un verso de puro «na na na» no dice nada leído. */
    private val RELLENO = setOf("la", "na", "oh", "ooh", "uh", "ah", "eh", "ey", "hey", "ay", "yeah", "yeh", "mmm", "hmm", "oye", "wo", "woah", "whoa", "ra", "pa", "ja", "jaja", "du", "da", "doo")
    private val CREDITO = Regex("^(letra|lyrics?|m[uú]sica|music|written|composi|compuest|produ[cz]|autor|artista|t[ií]tulo|arreglo|arranged)\\b.*", RegexOption.IGNORE_CASE)
    /** Con una de estas al principio, lo de antes quedó fuera y el verso se lee cortado. */
    private val A_MEDIAS = setOf("y", "que", "pero", "porque", "ni", "and", "but", "that", "'cause", "cause", "or")

    private fun palabras(t: String) = PALABRA.findAll(t.lowercase()).map { it.value }.toList()
    private fun normal(t: String) = palabras(t).joinToString(" ")

    internal fun seLee(t: String): Boolean {
        val p = palabras(t)
        if (t.length !in 12..64 || t.startsWith("(") || t.startsWith("[") || CREDITO.matches(t)) return false
        val dicen = p.filterNot { it in RELLENO }
        return dicen.distinct().size >= 3 && dicen.size * 2 > p.size && p.distinct().size * 5 >= p.size * 3
    }

    /**
     * Un verso, o dos seguidos si juntos siguen siendo cortos. Lo que se repite en la canción casi siempre es el coro, que es lo que se reconoce sin ver el título.
     * null = la letra no parece de esta grabación, o no trae nada que se lea bien solo.
     */
    fun escoge(lineas: List<Letras.Linea>, duracionMs: Long, azar: Random): Escogido? {
        val cantadas = lineas.filter { l -> l.texto.any { it.isLetter() } }
        if (cantadas.size < 6 || (duracionMs > 0 && cantadas.last().ms > duracionMs)) return null
        val veces = cantadas.groupingBy { normal(it.texto) }.eachCount()
        val opciones = cantadas.indices.filter { seLee(cantadas[it].texto) }.map { i ->
            val uno = cantadas[i]
            val otro = cantadas.getOrNull(i + 1)?.takeIf { it.ms - uno.ms in 500..8_000 && seLee(it.texto) && normal(it.texto) != normal(uno.texto) && uno.texto.length + it.texto.length <= 88 }
            var nota = if ((veces[normal(uno.texto)] ?: 1) > 1) 2.0 else 0.0
            if (otro != null) nota += 1.0
            val empieza = uno.texto.first()
            if (empieza.isLetter() && empieza.isLowerCase()) nota -= 1.5
            if (palabras(uno.texto).firstOrNull() in A_MEDIAS) nota -= 1.0
            if (uno.texto.trimEnd().endsWith(",") && otro == null) nota -= 1.0
            nota to Escogido(uno.ms, listOfNotNull(uno, otro).map { it.texto.trim().trimEnd(',', ';') })
        }
        // La primera vez que se canta: repetida más adelante sería la misma opción otra vez. Se sortea solo entre las que quedaron cerca de la mejor.
        val distintas = opciones.distinctBy { (_, e) -> normal(e.lineas.first()) }.sortedByDescending { it.first }.ifEmpty { return null }
        return distintas.takeWhile { it.first >= distintas.first().first - 1.0 }.take(5).random(azar).second
    }
}

/**
 * «El verso de hoy»: unas líneas de una canción tuya, distintas cada día. Sale de las letras con tiempos que ya están en el celular; solo si de ninguna se puede
 * se piden unas pocas a LRCLIB, una vez al día.
 */
internal object VersoDeHoy {
    @Serializable
    data class Verso(val dia: String, val id: Long, val ms: Long, val lineas: List<String>)

    /** [vistas] = de qué canciones han salido los últimos: con pocas letras guardadas, la misma volvería cada tercer día. */
    @Serializable
    private data class Guardado(val hoy: Verso? = null, val vistas: List<Long> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    private val candado = Mutex()
    private const val NO_REPETIR = 30
    private const val DE_LAS_QUE_MAS = 60
    private const val PEDIDAS = 4
    private var pedidasEl: String? = null
    private fun archivo(c: Context) = File(c.filesDir, "verso-de-hoy.json")

    /** Estado de Compose. null = hoy no hay, o todavía no se busca. */
    var enMemoria by mutableStateOf<Verso?>(null)
        private set

    /** [tuyas] = las que oyes, la que más primero. Ya escogido el de hoy no hace nada. */
    suspend fun pedir(context: Context, tuyas: List<Song>) = candado.withLock {
        withContext(Dispatchers.IO) {
            try {
                buscar(context, tuyas)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Foster", "El verso de hoy: falló", e)
            }
        }
    }

    private suspend fun buscar(context: Context, tuyas: List<Song>) {
        val dia = DelDia.hoy()
        if (enMemoria?.dia == dia) return
        val g = runCatching { json.decodeFromString<Guardado>(archivo(context).readText()) }.getOrDefault(Guardado())
        g.hoy?.takeIf { it.dia == dia && tuyas.any { s -> s.id == it.id } }?.let { enMemoria = it; return }
        enMemoria = null
        val azar = Random(dia.hashCode())
        val sirven = tuyas.asSequence().filter { it.durationMs > 0 && !Radios.esRadio(it) && !Gusto.fuera(it.title, it.artist) }.take(DE_LAS_QUE_MAS).toList().shuffled(azar)
        val frescas = sirven.filterNot { it.id in g.vistas }
        fun de(s: Song, lineas: List<Letras.Linea>?) = lineas?.let { CuentasDeVerso.escoge(it, s.durationMs, azar) }?.let { Verso(dia, s.id, it.ms, it.lineas) }
        val verso = frescas.firstNotNullOfOrNull { s -> de(s, Letras.guardada(context, s)) }
            ?: pedidas(context, dia, frescas).firstNotNullOfOrNull { s -> de(s, Letras.conTiempos(context, s)) }
            ?: sirven.firstNotNullOfOrNull { s -> de(s, Letras.guardada(context, s)) } ?: return
        runCatching {
            val tmp = File(context.filesDir, "verso-de-hoy.tmp")
            tmp.writeText(json.encodeToString(Guardado(verso, (listOf(verso.id) + g.vistas).take(NO_REPETIR))))
            tmp.renameTo(archivo(context))
        }
        enMemoria = verso
    }

    private fun pedidas(context: Context, dia: String, frescas: List<Song>): List<Song> {
        if (pedidasEl == dia || !hayInternet(context)) return emptyList()
        pedidasEl = dia
        return frescas.take(PEDIDAS)
    }
}
