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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

/** Qué disco proponer y cuánto falta de él. Sin Android, para poder probarlo. */
internal object CuentasDeDisco {
    /** De 6 a 30 canciones: menos es un sencillo con relleno y más, una caja de colección que nadie oye de corrido. */
    private val LARGO = 6..30
    // Con las orillas a mano y (?u): para «É» no sirven ni \b ni ignorar mayúsculas a secas.
    private val SUELTO = Regex("(?iu)(?<!\\p{L})(en vivo|live|[eé]xitos|hits|lo mejor|best of|colecci[oó]n|collection|antolog[ií]a|karaoke|instrumental(es)?|remix(es)?|pistas|acoustic|ac[uú]stico)(?!\\p{L})")

    fun semana(dia: String): String = LocalDate.parse(dia).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()

    /** El nombre sin «(Remasterizado)» ni «- En vivo»: el mismo disco y tu archivo casi nunca lo escriben igual. */
    private fun pelado(titulo: String) = normalTexto(titulo.substringBefore(" (").substringBefore(" [").substringBefore(" - ").ifBlank { titulo })

    /** Cuáles de [lista] ya oíste, en su orden. */
    fun oidas(lista: ListaYt, escuchas: List<Escucha>): List<Boolean> {
        val suyos = (artistasDe(lista.autor) + lista.canciones.flatMap { artistasDe(it.artista) }).map(::normalTexto).toSet()
        val cuentan = escuchas.filter(Estadisticas::cuenta)
        val ids = cuentan.mapNotNull { it.ytId }.toSet()
        val titulos = cuentan.filter { e -> artistasDe(e.artista).any { normalTexto(it) in suyos } }.map { pelado(it.titulo) }.toSet()
        return lista.canciones.map { it.ytId in ids || pelado(it.titulo) in titulos }
    }

    /** Sirve si es un disco de verdad y le faltan al menos dos: con una sola no hay nada que descubrir. */
    fun sirve(lista: ListaYt, escuchas: List<Escucha>): Boolean =
        lista.canciones.size in LARGO && lista.canciones.all { it.ytId != null } && oidas(lista, escuchas).count { !it } >= 2

    /** Primero los que ya empezaste ([deLaBiblioteca]: nombres de álbumes tuyos); los de éxitos y en vivo, al final. */
    fun enOrden(albumes: List<ListaYt>, vistos: Set<String>, deLaBiblioteca: Set<String>, azar: Random): List<ListaYt> =
        albumes.filter { it.album != null && it.album !in vistos }.shuffled(azar)
            .sortedBy { (if (SUELTO.containsMatchIn(it.titulo)) 2 else 0) + if (pelado(it.titulo) in deLaBiblioteca) 0 else 1 }

    fun nombres(albumes: List<String>): Set<String> = albumes.filter { it.isNotBlank() }.map(::pelado).toSet()

    /** «Te faltan 9 de 12». */
    fun cuanto(oidas: List<Boolean>): String {
        val faltan = oidas.count { !it }
        return when (faltan) {
            0 -> "Ya lo oíste completo"
            oidas.size -> "${oidas.size} canciones que no has oído"
            1 -> "Te falta 1 de ${oidas.size}"
            else -> "Te faltan $faltan de ${oidas.size}"
        }
    }
}

/**
 * «Un disco completo»: cada lunes, uno de alguien que oyes mucho y que no has oído entero. Son dos o tres consultas a YouTube por semana, de fondo; lo demás
 * (qué te falta) sale de tus escuchas.
 */
internal object DiscoDeLaSemana {
    @Serializable
    data class Disco(val semana: String, val artista: String, val lista: ListaYt)

    /** [intento] = el último día que se buscó sin encontrar: no se insiste hasta el siguiente. */
    @Serializable
    private data class Guardado(val disco: Disco? = null, val vistos: List<String> = emptyList(), val intento: String = "")

    private val json = Json { ignoreUnknownKeys = true }
    private val candado = Mutex()
    private const val ARTISTAS = 3
    private const val DISCOS = 2
    private fun archivo(c: Context) = File(c.filesDir, "disco-de-la-semana.json")

    /** Estado de Compose. null = no hay, o todavía no se busca. */
    var enMemoria by mutableStateOf<Disco?>(null)
        private set

    /** [artistas] = los que más oyes; [albumes] = los nombres de los álbumes que tienes. Ya escogido el de la semana no hace nada. */
    suspend fun pedir(context: Context, artistas: List<String>, escuchas: List<Escucha>, albumes: List<String>) = candado.withLock {
        withContext(Dispatchers.IO) {
            try {
                buscar(context, artistas, escuchas, albumes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Foster", "El disco de la semana: falló", e)
            }
        }
    }

    private suspend fun buscar(context: Context, artistas: List<String>, escuchas: List<Escucha>, albumes: List<String>) {
        val dia = DelDia.hoy()
        val semana = CuentasDeDisco.semana(dia)
        if (enMemoria?.semana == semana) return
        val g = runCatching { json.decodeFromString<Guardado>(archivo(context).readText()) }.getOrDefault(Guardado())
        // El de la semana pasada se queda mientras llega el nuevo: así un lunes sin internet no se ve vacío.
        enMemoria = g.disco
        if (g.disco?.semana == semana || g.intento == dia || artistas.isEmpty() || !hayInternet(context)) return
        val azar = Random(semana.hashCode())
        val tuyos = CuentasDeDisco.nombres(albumes)
        val disco = artistas.filterNot(::esCifra).shuffled(azar).take(ARTISTAS).firstNotNullOfOrNull { nombre -> deArtista(context, nombre, g.vistos.toSet(), tuyos, escuchas, azar)?.let { Disco(semana, nombre, it) } }
        val nuevo = if (disco == null) g.copy(intento = dia) else Guardado(disco, (listOfNotNull(disco.lista.album) + g.vistos).take(60))
        runCatching {
            val tmp = File(context.filesDir, "disco-de-la-semana.tmp")
            tmp.writeText(json.encodeToString(nuevo))
            tmp.renameTo(archivo(context))
        }
        if (disco != null) enMemoria = disco
    }

    private suspend fun deArtista(context: Context, nombre: String, vistos: Set<String>, tuyos: Set<String>, escuchas: List<Escucha>, azar: Random): ListaYt? {
        val seguido = ArtistasSeguidos.lista.firstOrNull { normalTexto(it.nombre) == normalTexto(nombre) }?.canal?.ifEmpty { null }
        val canal = seguido ?: Estrenos.canalDe(context, nombre) ?: YtDlp.deFondo { InnerTube.buscarArtista(nombre)?.canal }?.ifEmpty { null } ?: return null
        val pagina = YtDlp.deFondo { InnerTube.artista(canal) } ?: return null
        return CuentasDeDisco.enOrden(pagina.albumes, vistos, tuyos, azar).take(DISCOS).firstNotNullOfOrNull { a ->
            YtDlp.deFondo { InnerTube.album(a.album!!) }?.takeIf { CuentasDeDisco.sirve(it, escuchas) }
        }
    }
}
