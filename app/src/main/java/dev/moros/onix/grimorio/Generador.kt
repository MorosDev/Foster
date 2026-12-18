package dev.moros.onix.grimorio

import android.content.Context
import dev.moros.onix.data.Acciones
import dev.moros.onix.data.CancionGuardada
import dev.moros.onix.data.Estadisticas
import dev.moros.onix.data.Gusto
import dev.moros.onix.data.GustosArranque
import dev.moros.onix.data.LibraryPrefs
import dev.moros.onix.data.MusicLibrary
import dev.moros.onix.data.NoMeInteresa
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.PlaylistStore
import dev.moros.onix.data.Song
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.hayInternet
import dev.moros.onix.data.normalTexto
import dev.moros.onix.data.olvidadas
import dev.moros.onix.data.topArtistas
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.random.Random

/**
 * Arma la página de un día: [TOTAL] canciones que mezclan
 * - lo que te gusta ([GUSTO]): favoritas y las que más escuchas, mejor si hace días que no suenan;
 * - tus descargas ([DESCARGAS]): sobre todo las recientes y las que casi no has escuchado;
 * - por descubrir ([NUEVAS]): de internet, parecidas a tus artistas, que NO tengas.
 * Sin internet, lo de descubrir se llena con tu música olvidada. Ninguna se repite en el Grimorio en
 * [DIAS_SIN_REPETIR] días. El azar depende de la fecha: la misma fecha da la misma página.
 */
internal object Generador {
    const val TOTAL = 30
    private const val GUSTO = 12
    private const val DESCARGAS = 8
    private const val NUEVAS = 10
    private const val DIAS_SIN_REPETIR = 14L

    suspend fun armar(context: Context, dia: LocalDate, previas: List<PaginaGrimorio>): PaginaGrimorio {
        val biblioteca = runCatching { MusicLibrary.load(context) }.getOrDefault(emptyList())
        val registro = PlayLog(context).all()
        val favoritas = runCatching { LibraryPrefs(context).favorites.first() }.getOrDefault(emptySet())
        val azar = Random(dia.toEpochDay() * 7919 + 331)
        // El algoritmo (Gusto): si la app está abierta ya está calculado; si corre solo el Worker, se calcula aquí.
        val perfil = Gusto.enMemoria ?: runCatching {
            val enPlaylists = PlaylistStore.get(context).listas().flatMap { it.canciones }.toSet()
            Gusto.calcular(registro, biblioteca, favoritas, enPlaylists, GustosArranque.artistas(context),
                NoMeInteresa.claves(context), Acciones.todas(context))
        }.getOrNull()
        fun noVa(titulo: String, artista: String) = perfil?.noTeGusta(titulo, artista) == true

        val recientes = previas.filter { !it.dia.isBefore(dia.minusDays(DIAS_SIN_REPETIR)) && it.dia.isBefore(dia) }
            .flatMap { p -> p.entradas.map { it.clave } }.toSet()
        val usadas = mutableSetOf<String>()
        fun clave(s: Song) = s.id.toString()
        // Mismo título + artista = misma canción aunque sean dos archivos distintos: no se repite en la página.
        fun texto(titulo: String, artista: String) = normalTexto(titulo) + "|" + normalTexto(artistaPrincipal(artista))
        // Tampoco se repite por nombre algo que ya salió en los últimos días (p. ej. una "por descubrir" que luego bajaste).
        val vistas = previas.filter { !it.dia.isBefore(dia.minusDays(DIAS_SIN_REPETIR)) && it.dia.isBefore(dia) }
            .flatMap { p -> p.entradas.map { texto(it.titulo, it.artista) } }.toMutableSet()
        fun libre(s: Song) = clave(s) !in recientes && clave(s) !in usadas && texto(s.title, s.artist) !in vistas && !noVa(s.title, s.artist)
        fun usar(s: Song) { usadas += clave(s); vistas += texto(s.title, s.artist) }

        val veces = registro.filter(Estadisticas::cuenta).groupingBy { it.id }.eachCount()
        val ultima = registro.groupBy { it.id }.mapValues { (_, l) -> l.maxOf { it.inicio } }
        val ahora = System.currentTimeMillis()
        val dias3 = 3L * 24 * 60 * 60 * 1000

        // Lo que te gusta: con el algoritmo (pesos del Grimorio: lo de siempre + lo de estas semanas, poca sesión); sin
        // él, favoritas y más escuchadas. Si sonó en los últimos 3 días, pesa menos (la página no repite tu semana).
        val gusto = biblioteca.filter { s ->
            s.id in favoritas || (veces[s.id] ?: 0) >= 3 || (perfil?.de(s.title, s.artist)?.puntos ?: 0.0) >= 2.0
        }.filter(::libre)
            .map { s ->
                val reciente = (ultima[s.id] ?: 0L) > ahora - dias3
                val puntos = if (perfil != null) {
                    (Gusto.puntuar(perfil, s.title, s.artist, Gusto.Seccion.GRIMORIO) + 0.5) * (if (reciente) 0.5 else 1.0) + azar.nextDouble() * 0.35
                } else {
                    ((veces[s.id] ?: 0).toDouble() + if (s.id in favoritas) 6.0 else 0.0) * (if (reciente) 0.35 else 1.0) + azar.nextDouble() * 6
                }
                s to puntos
            }
            .sortedByDescending { it.second }.map { it.first }
            // Máximo 3 del mismo artista: que tu más escuchado no llene la página.
            .let { lista ->
                val cuenta = HashMap<String, Int>()
                lista.filter { s -> val a = normalTexto(artistaPrincipal(s.artist)); (cuenta[a] ?: 0) < 3 && run { cuenta[a] = (cuenta[a] ?: 0) + 1; true } }
            }
            .take(GUSTO)
        gusto.forEach(::usar)

        // Tus descargas: lo que bajaste CON FOSTER (si hay suficiente); si no, lo reciente (90 días) o casi sin escuchar.
        val hace90 = ahora / 1000 - 90L * 24 * 60 * 60
        dev.moros.onix.data.DescargasOnix.cargar(context)
        val deOnix = dev.moros.onix.data.DescargasOnix.ids.toSet()
        val bajadas = biblioteca.filter { it.id in deOnix }.filter(::libre)
        val descargas = (if (bajadas.size >= DESCARGAS) bajadas else biblioteca.filter(::libre))
            .filter { it.id in deOnix || it.dateAdded >= hace90 || (veces[it.id] ?: 0) <= 1 }
            .shuffled(azar).sortedByDescending { it.dateAdded }.take(30).shuffled(azar)
            .distinctBy { texto(it.title, it.artist) }.take(DESCARGAS)
        descargas.forEach(::usar)

        // Por descubrir: radios de tus artistas, solo lo que no tienes.
        val tuyas = biblioteca.map { normalTexto(it.title) + "|" + normalTexto(artistaPrincipal(it.artist)) }.toSet()
        val nuevas = if (hayInternet(context)) {
            withTimeoutOrNull(90_000) { descubrir(context, registro, biblioteca, tuyas + vistas, recientes, azar) }.orEmpty()
                .filter { !noVa(it.titulo, it.artista) && !dev.moros.onix.data.Aciertos.enPausa(it.artista) }
        } else emptyList()
        // "¿Le atina?": las por descubrir de la página de hoy (o de mañana) cuentan como recomendadas.
        if (!dia.isBefore(LocalDate.now())) dev.moros.onix.data.Aciertos.anotar(context, dev.moros.onix.data.Aciertos.GRIMORIO, nuevas.map { it.titulo to it.artista }, deRadio = true)

        // Sin internet (o si no salió nada): tu música olvidada, luego cualquiera.
        val faltan = NUEVAS - nuevas.size
        val relleno = if (faltan > 0) {
            (olvidadas(registro, biblioteca).filter(::libre).shuffled(azar) + biblioteca.filter(::libre).shuffled(azar))
                .distinctBy { texto(it.title, it.artist) }.take(faltan)
        } else emptyList()
        relleno.forEach(::usar)

        fun local(s: Song, tipo: String) = EntradaGrimorio(
            local = s.id, tipo = tipo, titulo = s.title, artista = s.artist, duracion = (s.durationMs / 1000).toInt(),
        )
        val g = gusto.map { local(it, "gusto") }.toMutableList()
        val d = (descargas.map { local(it, "descarga") } + relleno.map { local(it, "descarga") }).toMutableList()
        val n = nuevas.map { c ->
            EntradaGrimorio(yt = c, tipo = "nueva", titulo = c.titulo, artista = c.artista, duracion = c.duracion)
        }.toMutableList()

        // Intercaladas para que fluya: conocida, nueva, conocida, descarga…
        val orden = mutableListOf<EntradaGrimorio>()
        val patron = listOf(g, n, g, d, n)
        var i = 0
        while (orden.size < TOTAL && (g.isNotEmpty() || d.isNotEmpty() || n.isNotEmpty())) {
            val fuente = patron[i % patron.size]
            val otra = listOf(g, n, d).firstOrNull { it.isNotEmpty() }
            val tomar = if (fuente.isNotEmpty()) fuente else otra
            tomar?.removeAt(0)?.let { orden += it }
            i++
        }
        // Seguro final: ninguna canción dos veces en la página (por título + artista).
        val unicas = orden.distinctBy { normalTexto(it.titulo) + "|" + normalTexto(artistaPrincipal(it.artista)) }
        // Sin "por descubrir" (sin internet o falló): se marca para rearmarla cuando vuelva la red, si aún no suena.
        // El artista de la carta: el que más se repite, pero sin repetir el de los últimos 7 días (si se puede).
        val pagina = PaginaGrimorio(fecha = dia.toString(), entradas = unicas, sinConexion = nuevas.isEmpty())
        val ultimos = previas.filter { !it.dia.isBefore(dia.minusDays(7)) && it.dia.isBefore(dia) }
            .mapNotNull { artistaDelDia(it)?.let(::normalTexto) }.toSet()
        val candidatos = artistasDeLaPagina(pagina)
        val artista = candidatos.firstOrNull { normalTexto(it) !in ultimos } ?: candidatos.firstOrNull()
        return pagina.copy(artista = artista)
    }

    /** Canciones nuevas de internet a partir de 3 de tus artistas (al azar entre los 6 que más escuchas). */
    private suspend fun descubrir(
        context: Context,
        registro: List<dev.moros.onix.data.Escucha>,
        biblioteca: List<Song>,
        tuyas: Set<String>,
        recientes: Set<String>,
        azar: Random,
    ): List<CancionGuardada> {
        val artistas = topArtistas(registro, biblioteca, 6).shuffled(azar).take(3)
        val veces = registro.groupingBy { it.id }.eachCount()
        val salida = mutableListOf<CancionGuardada>()
        val porArtista = mutableMapOf<String, Int>()
        for (a in artistas) {
            // Su canción que más escuchas como semilla de la radio.
            val semilla = biblioteca.filter { normalTexto(artistaPrincipal(it.artist)) == normalTexto(a) }
                .maxByOrNull { veces[it.id] ?: 0 } ?: continue
            val id = runCatching { YouTubeMusica.buscarId(context, "${semilla.title} $a") }.getOrNull() ?: continue
            val radio = runCatching { YouTubeMusica.radio(context, id, 30) }.getOrDefault(emptyList())
            for (r in radio) {
                val yt = r.ytId ?: continue
                if (normalTexto(r.titulo) + "|" + normalTexto(artistaPrincipal(r.artista)) in tuyas) continue
                if ("yt:$yt" in recientes || salida.any { it.ytId == yt }) continue
                // Máximo 3 del mismo artista: que haya variedad.
                val art = normalTexto(artistaPrincipal(r.artista))
                if ((porArtista[art] ?: 0) >= 3) continue
                porArtista[art] = (porArtista[art] ?: 0) + 1
                salida += CancionGuardada(yt, r.titulo, r.artista, r.duracion, r.portada)
            }
        }
        return salida.shuffled(azar).take(NUEVAS)
    }
}
