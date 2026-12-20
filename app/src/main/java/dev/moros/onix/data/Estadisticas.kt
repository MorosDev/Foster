package dev.moros.onix.data

import java.util.Calendar

/**
 * Estadísticas sacadas del registro de escuchas ([PlayLog]). Todo es cálculo local, sin internet.
 * Una escucha "cuenta" (para tops y conteos) si sonó 30 s o más, o completa; el tiempo escuchado suma todo.
 */
enum class Periodo(val nombre: String, val corto: String) {
    SEMANA("Esta semana", "Semana"), MES("Este mes", "Mes"), ANIO("Este año", "Año"), SIEMPRE("Siempre", "Siempre")
}

data class TopCancion(val id: Long, val titulo: String, val artista: String, val veces: Int, val escucha: Escucha)
data class TopArtista(val nombre: String, val veces: Int, val ms: Long)

data class Resumen(
    val ms: Long,
    val escuchas: Int,
    val canciones: Int,
    val artistas: Int,
    /** Días seguidos escuchando hasta hoy (o hasta ayer, si hoy aún no). */
    val racha: Int,
    val mejorRacha: Int,
    val topCanciones: List<TopCancion>,
    val topArtistas: List<TopArtista>,
    /** Minutos escuchados por hora del día (0-23). */
    val porHora: LongArray,
    /** Canciones que sonaron por primera vez en este periodo. */
    val nuevas: Int,
    /** De esas, cuántas eran de internet (sin descargar). */
    val nuevasDeInternet: Int,
)

data class DeCancion(val veces: Int, val completas: Int, val ms: Long, val primera: Long?, val ultima: Long?)

object Estadisticas {
    fun cuenta(e: Escucha) = e.escuchadoMs >= 30_000 || e.completa

    fun desde(periodo: Periodo, ahora: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = ahora
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        when (periodo) {
            Periodo.SEMANA -> {
                // La semana empieza en lunes.
                val dia = c.get(Calendar.DAY_OF_WEEK)
                c.add(Calendar.DAY_OF_YEAR, -((dia + 5) % 7))
            }
            Periodo.MES -> c.set(Calendar.DAY_OF_MONTH, 1)
            Periodo.ANIO -> c.set(Calendar.DAY_OF_YEAR, 1)
            Periodo.SIEMPRE -> return 0L
        }
        return c.timeInMillis
    }

    private fun dia(ms: Long): Long {
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR)
    }

    /** Días seguidos (actual y la mejor) con al menos una escucha que cuenta. */
    private fun rachas(registro: List<Escucha>, ahora: Long): Pair<Int, Int> {
        val dias = registro.filter(::cuenta).map { dia(it.inicio) }.toSortedSet()
        if (dias.isEmpty()) return 0 to 0
        // Días consecutivos de calendario: se recorre con Calendar para cruzar bien los cambios de año.
        val cal = Calendar.getInstance()
        fun anterior(d: Long): Long {
            cal.clear()
            cal.set(Calendar.YEAR, (d / 1000).toInt())
            cal.set(Calendar.DAY_OF_YEAR, (d % 1000).toInt())
            cal.add(Calendar.DAY_OF_YEAR, -1)
            return cal.get(Calendar.YEAR) * 1000L + cal.get(Calendar.DAY_OF_YEAR)
        }
        var mejor = 0
        var actual = 0
        var previo: Long? = null
        for (d in dias) {
            actual = if (previo != null && anterior(d) == previo) actual + 1 else 1
            mejor = maxOf(mejor, actual)
            previo = d
        }
        // La racha de hoy: hacia atrás desde hoy (o desde ayer si hoy todavía no suena nada).
        val hoy = dia(ahora)
        var d = if (hoy in dias) hoy else anterior(hoy)
        var racha = 0
        while (d in dias) {
            racha++
            d = anterior(d)
        }
        return racha to mejor
    }

    fun resumen(registro: List<Escucha>, periodo: Periodo, ahora: Long = System.currentTimeMillis()): Resumen {
        val inicio = desde(periodo, ahora)
        val del = registro.filter { it.inicio >= inicio }
        val cuentan = del.filter(::cuenta)
        // Por canción y no por id: la que oíste de internet y luego bajaste tiene dos ids, pero es la misma.
        val porCancion = cuentan.groupBy { claveDeEscucha(it) }
        val topCanciones = porCancion.values
            .sortedWith(compareByDescending<List<Escucha>> { it.size }.thenByDescending { l -> l.maxOf { it.inicio } })
            .take(5)
            .map { l ->
                val ult = l.maxBy { it.inicio }
                // El id del archivo (positivo) si ya la tienes: así sale con su portada y suena sin internet.
                val id = l.filter { it.id >= 0 }.maxByOrNull { it.inicio }?.id ?: ult.id
                TopCancion(id, ult.titulo, ult.artista, l.size, ult)
            }
        val porArtista = cuentan.filter { it.artista.isNotBlank() }.groupBy { normalTexto(artistaPrincipal(it.artista)) }
        val topArtistas = porArtista.values
            .sortedByDescending { it.size }
            .take(5)
            .map { l -> TopArtista(artistaPrincipal(l.last().artista), l.size, l.sumOf { it.escuchadoMs }) }
        val porHora = LongArray(24)
        val cal = Calendar.getInstance()
        del.forEach { e ->
            cal.timeInMillis = e.inicio
            porHora[cal.get(Calendar.HOUR_OF_DAY)] += e.escuchadoMs / 60_000
        }
        // Nuevas: su primera escucha (de todo el registro) cae en el periodo.
        val primeras = HashMap<String, Escucha>()
        registro.filter(::cuenta).forEach { e -> val k = claveDeEscucha(e); val p = primeras[k]; if (p == null || e.inicio < p.inicio) primeras[k] = e }
        val nuevas = primeras.values.filter { it.inicio >= inicio }
        val (racha, mejor) = rachas(registro, ahora)
        return Resumen(
            ms = del.sumOf { it.escuchadoMs },
            escuchas = cuentan.size,
            canciones = porCancion.size,
            artistas = porArtista.size,
            racha = racha,
            mejorRacha = mejor,
            topCanciones = topCanciones,
            topArtistas = topArtistas,
            porHora = porHora,
            nuevas = nuevas.size,
            nuevasDeInternet = nuevas.count { it.ytId != null },
        )
    }

    fun deCancion(registro: List<Escucha>, id: Long): DeCancion {
        val de = registro.filter { it.id == id }
        val cuentan = de.filter(::cuenta)
        return DeCancion(
            veces = cuentan.size,
            completas = de.count { it.completa },
            ms = de.sumOf { it.escuchadoMs },
            primera = cuentan.minOfOrNull { it.inicio },
            ultima = cuentan.maxOfOrNull { it.inicio },
        )
    }

    /** "12 h 30 min", "45 min", "menos de un minuto". */
    fun duracion(ms: Long): String {
        val min = ms / 60_000
        val h = min / 60
        return when {
            h > 0 && min % 60 > 0 -> "$h h ${min % 60} min"
            h > 0 -> "$h h"
            min > 0 -> "$min min"
            else -> "menos de un minuto"
        }
    }
}

/** La misma canción aunque haya sonado con ids distintos (de internet y ya bajada). */
internal fun claveDeEscucha(e: Escucha): String = normalTexto(e.titulo) + "|" + normalTexto(artistaPrincipal(e.artista))
