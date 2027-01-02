package dev.moros.onix.playback

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moros.onix.data.DelDia
import dev.moros.onix.data.EtiquetasMb
import dev.moros.onix.data.Gusto
import dev.moros.onix.data.Radios
import dev.moros.onix.data.Song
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

/** Quién se lleva con quién. Sin Android, para poder probarlo. */
internal object CuentasDePareja {
    class Dos(val a: Int, val b: Int, val costo: Double)

    /** De aquí para arriba la mezcla sale, pero no luce. */
    private const val SE_LLEVAN = 0.75

    /** Las que de verdad pegan, la mejor primero: de distinto artista, al compás y sin tonos que choquen. */
    fun parejas(canciones: List<CancionDj>): List<Dos> = buildList {
        for (i in canciones.indices) for (j in canciones.indices) {
            val a = canciones[i]
            val b = canciones[j]
            if (i == j || a.artista == b.artista || !OrdenDj.alCompas(a, b) || tonos(a, b) == AfinidadAutomix.DISTANTE) continue
            val c = OrdenDj.costo(a, b)
            if (c <= SE_LLEVAN) add(Dos(i, j, c))
        }
    }.sortedBy { it.costo }

    private fun tonos(a: CancionDj, b: CancionDj) = ArmoniaAutomix(a.ficha?.sale?.tono, b.ficha?.entra?.tono).afinidad

    fun porque(a: CancionDj, b: CancionDj): String {
        val ritmo = if ((OrdenDj.separacion(a, b) ?: 1.0) < 0.015) "Van al mismo ritmo" else "Van casi al mismo ritmo"
        return when (tonos(a, b)) {
            AfinidadAutomix.MISMA -> "$ritmo y en el mismo tono"
            AfinidadAutomix.RELATIVA, AfinidadAutomix.VECINA -> "$ritmo y sus tonos combinan"
            else -> ritmo
        }
    }

    /** Por dónde empieza la primera: cerca del final, pero con tiempo de reconocerla y de que la mezcla se prepare antes de que toque. */
    fun desde(duracionMs: Long): Long = (duracionMs - 80_000L).coerceAtLeast(0L)
}

/** «Dos que se llevan»: dos canciones tuyas que se mezclan bonito, distintas cada día. Solo entran las que Foster ya midió. */
internal object ParejaDeHoy {
    @Serializable
    data class Pareja(val dia: String, val a: Long, val b: Long, val porque: String)

    @Serializable
    private data class Guardado(val hoy: Pareja? = null, val vistas: List<Long> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    private val candado = Mutex()
    private const val NO_REPETIR = 24
    /** Comparar todas contra todas crece al cuadrado: con las que más oyes basta. */
    private const val DE_LAS_QUE_MAS = 120
    private const val MEJORES = 10
    private fun archivo(c: Context) = File(c.filesDir, "pareja-de-hoy.json")

    /** Estado de Compose. null = todavía no hay dos que se lleven de verdad. */
    var enMemoria by mutableStateOf<Pareja?>(null)
        private set

    /** [tuyas] = las que oyes, la que más primero. Ya escogida la de hoy no hace nada. */
    suspend fun pedir(context: Context, tuyas: List<Song>) = candado.withLock {
        withContext(Dispatchers.IO) {
            try {
                buscar(context, tuyas)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Foster", "Dos que se llevan: falló", e)
            }
        }
    }

    private suspend fun buscar(context: Context, tuyas: List<Song>) {
        val dia = DelDia.hoy()
        if (enMemoria?.dia == dia) return
        val g = runCatching { json.decodeFromString<Guardado>(archivo(context).readText()) }.getOrDefault(Guardado())
        val ids = tuyas.mapTo(HashSet()) { it.id }
        g.hoy?.takeIf { it.dia == dia && it.a in ids && it.b in ids }?.let { enMemoria = it; return }
        enMemoria = null
        FichasDj.iniciar(context)
        EtiquetasMb.cargar(context)
        val medidas = tuyas.asSequence().filter { !Radios.esRadio(it) && it.durationMs > 90_000 && !Gusto.fuera(it.title, it.artist) }
            .map { it to UnirDj.cancion(it) }.filter { it.second.ficha?.completa == true }.take(DE_LAS_QUE_MAS).toList()
        val todas = CuentasDePareja.parejas(medidas.map { it.second })
        val nuevas = todas.filterNot { medidas[it.a].first.id in g.vistas || medidas[it.b].first.id in g.vistas }
        val dos = nuevas.ifEmpty { todas }.take(MEJORES).randomOrNull(Random(dia.hashCode())) ?: return
        val (a, b) = medidas[dos.a] to medidas[dos.b]
        val pareja = Pareja(dia, a.first.id, b.first.id, CuentasDePareja.porque(a.second, b.second))
        runCatching {
            val tmp = File(context.filesDir, "pareja-de-hoy.tmp")
            tmp.writeText(json.encodeToString(Guardado(pareja, (listOf(pareja.a, pareja.b) + g.vistas).take(NO_REPETIR))))
            tmp.renameTo(archivo(context))
        }
        enMemoria = pareja
    }
}
