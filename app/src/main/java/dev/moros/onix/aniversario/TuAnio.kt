package dev.moros.onix.aniversario

import android.content.Context
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Estadisticas
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.normalTexto
import dev.moros.onix.grimorio.Grimorio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Una canción del año: lo que se sabe de ella y (si se encuentra) la canción para escucharla. */
data class CancionDelAnio(val titulo: String, val artista: String, val veces: Int, val song: Song?)

data class ArtistaDelAnio(val nombre: String, val ms: Long, val cancion: CancionDelAnio?)

/** "12 h", "1 h 20 min", "45 min", "menos de un minuto". */
fun tiempoCorto(ms: Long): String {
    val min = ms / 60_000
    return when {
        min >= 600 -> "${min / 60} h"
        min >= 60 -> "${min / 60} h" + (if (min % 60 > 0) " ${min % 60} min" else "")
        min >= 1 -> "$min min"
        else -> "menos de un minuto"
    }
}

/** Todo lo que se cuenta en "Tu año en Foster". */
data class DatosDelAnio(
    val anio: Int,
    val nombre: String,
    val desde: LocalDate,
    val hasta: LocalDate,
    val horas: Int,
    /** Todo lo escuchado (ms), para cuando aún no llega a una hora. */
    val msTotal: Long,
    val primera: CancionDelAnio?,
    val top: List<CancionDelAnio>,
    /** Las 50 más escuchadas (para la playlist). */
    val paraPlaylist: List<Song>,
    val artistas: List<ArtistaDelAnio>,
    val hora: Int,
    val cancionDeLaHora: CancionDelAnio?,
    val diaSemana: String,
    val nuevas: Int,
    val nuevaTop: CancionDelAnio?,
    val paginas: Int,
    val rachaGrimorio: Int,
    val sellos: Int,
    val primeraPagina: Int?,
    val cancionGrimorio: CancionDelAnio?,
    /** Tiempo (ms) por mes del periodo, en orden (12 o 13 meses). */
    val meses: List<Pair<String, Long>>,
    val mejorMes: String,
    val msMejorMes: Long,
)

/**
 * "Tu año en Foster": cada año desde el PRIMER DÍA que abriste la app sale, al abrirla, un wrapped animado
 * con música. Si ese día no entras, sale el día que entres; se puede volver a ver hasta 30 días después.
 * SharedPreferences "aniversario": "inicio" (ms del primer día) y "vistos" (años ya mostrados).
 */
object Aniversario {
    const val DIAS_DISPONIBLE = 30
    private val zona: ZoneId get() = ZoneId.systemDefault()

    private fun prefs(context: Context) = context.getSharedPreferences("aniversario", Context.MODE_PRIVATE)

    /**
     * Anota el primer día (una sola vez). Si Foster ya estaba instalada antes de esto, cuenta lo más viejo entre cuándo
     * Android la instaló y la primera escucha registrada.
     */
    suspend fun asegurarInicio(context: Context): LocalDate = withContext(Dispatchers.IO) {
        val p = prefs(context)
        if (!p.contains("inicio")) {
            val instalada = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrNull()
            val primeraEscucha = PlayLog(context).all().minOfOrNull { it.inicio }
            val inicio = listOfNotNull(System.currentTimeMillis(), instalada, primeraEscucha).min()
            p.edit().putLong("inicio", inicio).apply()
        }
        dia(p.getLong("inicio", System.currentTimeMillis()))
    }

    private fun dia(ms: Long) = Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()

    /** El número de año cumplido que está disponible hoy (hasta 30 días después), o null. */
    fun disponible(inicio: LocalDate, hoy: LocalDate = LocalDate.now()): Int? {
        var k = 1
        while (!inicio.plusYears(k.toLong()).isAfter(hoy)) {
            val fecha = inicio.plusYears(k.toLong())
            if (!hoy.isBefore(fecha) && hoy.isBefore(fecha.plusDays(DIAS_DISPONIBLE.toLong()))) return k
            k++
        }
        return null
    }

    fun visto(context: Context, k: Int) = prefs(context).getStringSet("vistos", emptySet())!!.contains(k.toString())

    fun marcarVisto(context: Context, k: Int) {
        val p = prefs(context)
        p.edit().putStringSet("vistos", p.getStringSet("vistos", emptySet())!! + k.toString()).apply()
    }

    /**
     * Los datos del año [k] (el que va de inicio+(k-1) años a inicio+k años). [k] = 0 (vista previa escondida): los
     * últimos 12 meses hasta hoy.
     */
    suspend fun datos(context: Context, k: Int, nombre: String, porId: Map<Long, Song>): DatosDelAnio = withContext(Dispatchers.IO) {
        val inicio = asegurarInicio(context)
        val hasta = if (k <= 0) LocalDate.now().plusDays(1) else inicio.plusYears(k.toLong())
        val desde = if (k <= 0) hasta.minusYears(1) else inicio.plusYears((k - 1).toLong())
        val ms0 = desde.atStartOfDay(zona).toInstant().toEpochMilli()
        val ms1 = hasta.atStartOfDay(zona).toInstant().toEpochMilli()
        val todo = PlayLog(context).all()
        val del = todo.filter { it.inicio in ms0 until ms1 }
        val cuentan = del.filter(Estadisticas::cuenta)

        fun cancion(e: Escucha, veces: Int): CancionDelAnio {
            val s = when {
                e.id > 0 -> porId[e.id]
                else -> e.comoGuardada()?.let { Remotas.registrar(it) }
            }
            return CancionDelAnio(e.titulo, artistaPrincipal(e.artista), veces, s)
        }
        fun topDe(lista: List<Escucha>, n: Int): List<CancionDelAnio> =
            lista.groupBy { it.id }.entries.sortedByDescending { it.value.size }.take(n).map { (_, l) -> cancion(l.maxBy { it.inicio }, l.size) }

        val top50 = topDe(cuentan, 50)
        val porArtista = cuentan.filter { it.artista.isNotBlank() }.groupBy { normalTexto(artistaPrincipal(it.artista)) }
        val artistas = porArtista.values.sortedByDescending { it.size }.take(5).map { l ->
            ArtistaDelAnio(artistaPrincipal(l.last().artista), l.sumOf { it.escuchadoMs }, topDe(l, 1).firstOrNull())
        }
        val porHora = IntArray(24)
        val porDia = IntArray(7)
        del.forEach { e ->
            val t = Instant.ofEpochMilli(e.inicio).atZone(zona)
            porHora[t.hour] += (e.escuchadoMs / 60_000).toInt()
            porDia[t.dayOfWeek.value - 1] += (e.escuchadoMs / 60_000).toInt()
        }
        val hora = porHora.indices.maxByOrNull { porHora[it] } ?: 22
        val diaSemana = DayOfWeek.of((porDia.indices.maxByOrNull { porDia[it] } ?: 4) + 1).getDisplayName(TextStyle.FULL, Locale("es", "MX"))
        val primeras = HashMap<Long, Escucha>()
        todo.filter(Estadisticas::cuenta).forEach { e -> val p = primeras[e.id]; if (p == null || e.inicio < p.inicio) primeras[e.id] = e }
        val nuevasIds = primeras.values.filter { it.inicio in ms0 until ms1 }.map { it.id }.toSet()
        val nuevaTop = topDe(cuentan.filter { it.id in nuevasIds }, 1).firstOrNull()

        // Mes por mes: cada mes del calendario que toca el periodo (el último es el del aniversario: antes se quedaba fuera).
        val primerMes = desde.withDayOfMonth(1)
        val ultimoMes = hasta.minusDays(1).withDayOfMonth(1)
        val meses = generateSequence(primerMes) { it.plusMonths(1) }.takeWhile { !it.isAfter(ultimoMes) }.toList().takeLast(13).map { m ->
            val a = maxOf(m.atStartOfDay(zona).toInstant().toEpochMilli(), ms0)
            val b = minOf(m.plusMonths(1).atStartOfDay(zona).toInstant().toEpochMilli(), ms1)
            m.month.getDisplayName(TextStyle.FULL, Locale("es", "MX")) to del.filter { it.inicio in a until b }.sumOf { it.escuchadoMs }
        }
        val mejor = meses.maxByOrNull { it.second } ?: ("" to 0L)

        // El Grimorio de ese año.
        val paginas = Grimorio.paginas.value.filter { p -> !p.dia.isBefore(desde) && p.dia.isBefore(hasta) }
        val escuchadas = paginas.filter { it.escuchadas.isNotEmpty() }
        var racha = 0
        var mejorRacha = 0
        var anterior: LocalDate? = null
        escuchadas.sortedBy { it.dia }.forEach { p ->
            racha = if (anterior != null && p.dia == anterior!!.plusDays(1)) racha + 1 else 1
            mejorRacha = maxOf(mejorRacha, racha)
            anterior = p.dia
        }
        val clavesGrimorio = paginas.flatMap { p -> p.entradas.map { it.titulo.lowercase() + "|" + it.artista.lowercase() } }.toSet()
        val cancionGrimorio = topDe(cuentan.filter { (it.titulo.lowercase() + "|" + it.artista.lowercase()) in clavesGrimorio }, 1).firstOrNull()

        DatosDelAnio(
            anio = k,
            nombre = nombre,
            desde = desde,
            hasta = hasta,
            horas = (del.sumOf { it.escuchadoMs } / 3_600_000).toInt(),
            msTotal = del.sumOf { it.escuchadoMs },
            primera = todo.filter(Estadisticas::cuenta).minByOrNull { it.inicio }?.let { cancion(it, 1) },
            top = top50.take(5),
            paraPlaylist = top50.mapNotNull { it.song },
            artistas = artistas,
            hora = hora,
            cancionDeLaHora = topDe(cuentan.filter { Instant.ofEpochMilli(it.inicio).atZone(zona).hour == hora }, 1).firstOrNull(),
            diaSemana = diaSemana,
            nuevas = nuevasIds.size,
            nuevaTop = nuevaTop,
            paginas = escuchadas.size,
            rachaGrimorio = mejorRacha,
            sellos = Grimorio.meta.value.sellos.size,
            primeraPagina = Grimorio.meta.value.inicio?.let { LocalDate.parse(it).dayOfYear },
            cancionGrimorio = cancionGrimorio,
            meses = meses,
            mejorMes = mejor.first,
            msMejorMes = mejor.second,
        )
    }
}
