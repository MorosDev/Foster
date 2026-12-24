package dev.moros.onix.playback

import android.content.Context
import android.os.SystemClock
import dev.moros.onix.data.Aciertos
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.EtiquetasMb
import dev.moros.onix.data.Gusto
import dev.moros.onix.data.GustosArranque
import dev.moros.onix.data.InnerTube
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.hayInternet
import dev.moros.onix.data.normalTexto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Cuánto se ha gastado buscando, para el diagnóstico. Desde que se abrió Foster. */
internal object GastoCombinar {
    @Volatile var radios = 0
    @Volatile var pedidas = 0
    @Volatile var gratis = 0
    @Volatile var puestas = 0
    @Volatile var alCompas = 0

    fun resumen(): String? = if (puestas == 0) null else
        "$puestas puestas, $alCompas al mismo ritmo · $radios radios, $pedidas oídas de internet y $gratis del celular"
}

/**
 * Junta de dónde escoger la que sigue y se la pasa a [BuscadorDj].
 *
 * La bolsa de candidatas se llena UNA vez y alcanza para muchas canciones: tu música no cuesta nada y una sola radio de YouTube Music trae
 * unas cincuenta. Se vuelve a pedir otra solo cuando ya casi no quedan. Lo que Foster aprende de cada canción se guarda para siempre, así que
 * cada día pide menos.
 */
internal class CombinadorDj(context: Context, private val scope: CoroutineScope) {
    private companion object {
        /** Canciones por hora que se le piden a YouTube y al final no suenan. Con más mejora muy poco (ver BuscadorDjTest). */
        const val POR_HORA = 6
        /** Con menos nuevas que estas en la bolsa, toca otra radio. */
        const val POCAS = 8
        /** La radio de una canción muy rara trae poco: ahí sí vale la pena pedir también las relacionadas. */
        const val RADIO_CORTA = 15
        const val TUYAS_MAX = 60
        const val MIN_MS = 60_000L
        /** Las mezclas de media hora que se cuelan en las radios no son para combinar. */
        const val MAX_MS = 12 * 60_000L
        const val RADIOS_POR_HORA = 4
    }

    /** Lo que hay en la cola y lo que se sabe de ti, leído en el hilo del reproductor. */
    class Situacion(
        /** La cola en el orden en que suena, hasta la última: después de esa va la que se busca. */
        val cola: List<Song>,
        val biblioteca: List<Song>,
        val registro: List<Escucha>,
        /** Lo que ya no se puede repetir (título y artista). */
        val fuera: Set<String>,
        /** Lo que oíste en las últimas horas. */
        val recientes: Set<Long>,
        /** Artistas que acabas de brincar. */
        val evitar: Set<String>,
        /** Sin internet aunque haya: brincaste varias seguidas y toca ir a lo seguro. */
        val soloTuya: Boolean,
    )

    private val app = context.applicationContext
    private val oido = OidoDj(app)
    private val presupuesto = PresupuestoDj(POR_HORA) { SystemClock.elapsedRealtime() }
    private val presupuestoRadios = PresupuestoDj(RADIOS_POR_HORA) { SystemClock.elapsedRealtime() }
    private var nuevas: List<Pair<Recomendacion, Double>> = emptyList()
    private val semillasUsadas = mutableSetOf<String>()
    private val descartadas = mutableSetOf<String>()
    private var volver: String? = null
    private var estilosEnCamino: Job? = null

    /** Empezó otra cola: lo que se juntó era para la anterior. Lo aprendido de cada canción se queda. */
    fun olvidar() {
        nuevas = emptyList()
        semillasUsadas.clear()
        descartadas.clear()
        volver = null
    }

    /** Brincaste varias: se vuelve a empezar desde [clave], lo último que sí elegiste, y no desde lo que Foster fue poniendo. */
    fun volverA(clave: String) {
        nuevas = emptyList()
        semillasUsadas -= clave
        volver = clave
    }

    /** "Otras": estas ya no se vuelven a proponer en esta cola. */
    fun descartar(claves: Collection<String>) { descartadas += claves }

    private fun clave(titulo: String, artista: String) = Gusto.clave(titulo, artista)
    private fun clave(s: Song) = clave(s.title, s.artist)

    /** La que sigue, o null si no hay ninguna que venga al caso. [plazoMs] = lo más que se tarda oyendo. */
    suspend fun siguiente(s: Situacion, plazoMs: Long): Song? {
        val desde = s.cola.lastOrNull() ?: return null
        val vence = SystemClock.elapsedRealtime() + plazoMs
        withContext(Dispatchers.IO) {
            FichasDj.iniciar(app)
            if (EtiquetasMb.enMemoria.isEmpty()) runCatching { EtiquetasMb.cargar(app) }
        }
        // Sin conocer la que va no hay con qué comparar. Ya está en la cola, así que su link se iba a pedir de todos modos: no gasta del presupuesto.
        if (FichasDj.de(desde.uri.toString())?.let { it.sale ?: it.entra } == null && withContext(Dispatchers.IO) { oido.costo(desde) } != CostoOir.NO)
            oido.oir(desde, minOf(plazoMs, 10_000L))
        val hayRed = !s.soloTuya && hayInternet(app)
        suspend fun libres() = withContext(Dispatchers.Default) { candidatas(s, desde, hayRed) }
        var lista = libres()
        if (hayRed && lista.count { !it.tuya } < POCAS && pedirRadio(s)) lista = libres()
        if (lista.isEmpty()) return null
        val momento = BuscadorDj.Momento(
            BuscadorDj.conInicio(UnirDj.cancion(desde)),
            s.cola.takeLast(4).map { artistaPrincipal(it.artist).lowercase() },
            racha(s.cola),
        )
        val elegida = withContext(Dispatchers.Default) {
            BuscadorDj.escoger(
                momento, lista,
                ficha = { FichasDj.de(it.uri.toString()) },
                costo = oido::costo,
                presupuesto = presupuesto,
                sigue = { SystemClock.elapsedRealtime() < vence },
            ) { c ->
                val deInternet = oido.costo(c) == CostoOir.PIDE
                oido.oir(c, (vence - SystemClock.elapsedRealtime()).coerceAtLeast(1_000L))
                if (deInternet) GastoCombinar.pedidas++ else GastoCombinar.gratis++
            }
        } ?: return null
        GastoCombinar.puestas++
        if (OrdenDj.alCompas(momento.desde, UnirDj.cancion(elegida.candidata.cancion))) GastoCombinar.alCompas++
        aprenderEstilos(lista)
        return elegida.candidata.cancion
    }

    /** Cuántas tuyas (+) o nuevas (−) van seguidas al final de la cola. */
    private fun racha(cola: List<Song>): Int {
        val tuya = (cola.lastOrNull() ?: return 0).id > 0
        val n = cola.takeLastWhile { (it.id > 0) == tuya }.size
        return if (tuya) n else -n
    }

    // ── De dónde escoger ──

    private fun candidatas(s: Situacion, desde: Song, hayRed: Boolean): List<CandidataDj<Song>> {
        val enCola = s.cola.takeLast(200).map { normalTexto(it.title) }.toSet()
        fun cabe(titulo: String, artista: String, ms: Long): Boolean {
            val k = clave(titulo, artista)
            return k !in s.fuera && k !in descartadas && normalTexto(titulo) !in enCola && (ms <= 0 || ms in MIN_MS..MAX_MS) &&
                normalTexto(artistaPrincipal(artista)) !in s.evitar && !Gusto.fuera(titulo, artista)
        }
        val propias = tuyas(s, desde).filter { (c, _) -> cabe(c.title, c.artist, c.durationMs) && c.id !in s.recientes }
        val porClave = s.biblioteca.associateBy(::clave)
        val deRadio = if (!hayRed) emptyList() else nuevas.filter { (r, _) ->
            cabe(r.titulo, r.artista, r.duracion * 1_000L) && r.ytId?.let { Remotas.idDe(it) } !in s.recientes && !Aciertos.enPausa(r.artista)
        }.map { (r, cerca) -> (porClave[clave(r.titulo, r.artista)] ?: Remotas.registrar(r)) to cerca }
        // La misma puede salir de los dos lados: se queda la que YouTube también puso cerca.
        val todas = (deRadio + propias).distinctBy { (c, _) -> normalTexto(c.title) }
        val (mias, ajenas) = todas.partition { (c, _) -> c.id > 0 }
        return conGusto(mias, tuya = true).sortedByDescending { it.promesa }.take(TUYAS_MAX) + conGusto(ajenas, tuya = false)
    }

    /**
     * El gusto se mide por lugares dentro de cada grupo: los puntos de una canción que llevas años oyendo y los de una nueva no se pueden
     * comparar, y siempre ganarían las mismas.
     */
    private fun conGusto(lista: List<Pair<Song, Double>>, tuya: Boolean): List<CandidataDj<Song>> {
        val perfil = Gusto.enMemoria
        val orden = lista.map { (c, cerca) ->
            val puntos = perfil?.let { p ->
                Gusto.puntuar(p, c.title, c.artist, if (tuya) Gusto.Seccion.INICIO else Gusto.Seccion.RADIO) - if ((p.de(c.title, c.artist)?.saturacion ?: 0.0) >= 2.0) 1.0 else 0.0
            }
            Triple(c, cerca, puntos)
        }
        val lugares = orden.mapNotNull { it.third }.sorted()
        return orden.map { (c, cerca, puntos) ->
            val gusto = if (puntos == null || lugares.size < 2) 0.6 else 0.2 + 0.8 * lugares.binarySearch(puntos).let { if (it < 0) -it - 1 else it } / (lugares.size - 1)
            val dj = UnirDj.cancion(c)
            CandidataDj(c, clave(c), dj.artista, dj.estilos, gusto.coerceIn(0.0, 1.0), cerca, tuya)
        }
    }

    /** De tu música, solo lo que tiene algo que ver con la que va: mismo artista, mismo estilo o lo que sueles oír junto. */
    private fun tuyas(s: Situacion, desde: Song): List<Pair<Song, Double>> {
        val artista = normalTexto(artistaPrincipal(desde.artist))
        val estilos = UnirDj.cancion(desde).estilos
        val momentos = s.registro.filter { it.id == desde.id }.map { it.inicio }
        val juntas = if (momentos.isEmpty()) emptySet() else
            s.registro.filter { e -> momentos.any { e.inicio in it..(it + 30 * 60_000L) } }.map { it.id }.toSet()
        // Una carpeta por playlist dice mucho; una donde cae todo no dice nada.
        val carpeta = s.biblioteca.firstOrNull { it.id == desde.id }?.carpeta?.takeIf { c ->
            c.isNotBlank() && s.biblioteca.count { it.carpeta == c } <= maxOf(40, s.biblioteca.size / 3)
        }
        val porArtista = HashMap<String, Double>()
        return s.biblioteca.mapNotNull { c ->
            if (c.id == desde.id) return@mapNotNull null
            val suyo = normalTexto(artistaPrincipal(c.artist))
            val parecido = porArtista.getOrPut(suyo) { if (estilos.isEmpty()) 0.0 else UnirDj.cancion(c).estilos.let { if (it.isEmpty()) 0.0 else EleccionDj.parecido(null, null, estilos, it) } }
            val cerca = maxOf(
                if (artista.isNotEmpty() && suyo == artista) 0.8 else 0.0,
                if (c.id in juntas) 0.8 else 0.0,
                if (parecido >= 0.60) 0.7 else 0.0,
                if (carpeta != null && c.carpeta == carpeta) 0.6 else 0.0,
            )
            if (cerca > 0) c to cerca else null
        }
    }

    /**
     * Otra radio para la bolsa: sale de la canción más nueva de la cola que todavía no se haya usado, y de preferencia de una que ya tenga su ID
     * de YouTube (buscarlo es otra petición). Lo que quedaba de la anterior se conserva.
     */
    private suspend fun pedirRadio(s: Situacion): Boolean {
        if (presupuestoRadios.quedan() <= 0) return false
        val ancla = volver?.let { k -> s.cola.lastOrNull { clave(it) == k } }
        val opciones = ancla?.let(::listOf) ?: s.cola.takeLast(6).asReversed().filter { clave(it) !in semillasUsadas }
        val ids = app.getSharedPreferences("ytids", Context.MODE_PRIVATE)
        fun sabido(c: Song) = Remotas.recomendacion(c)?.ytId?.takeUnless(Remotas::esSoundCloud) ?: ids.getString(c.id.toString(), null)
        val semilla = opciones.firstOrNull { sabido(it) != null } ?: opciones.firstOrNull() ?: return false
        semillasUsadas += clave(semilla)
        volver = null
        presupuestoRadios.gastar(clave(semilla))
        val id = sabido(semilla) ?: YouTubeMusica.buscarId(app, "${semilla.title} ${artistaPrincipal(semilla.artist)}")
            ?.also { ids.edit().putString(semilla.id.toString(), it).apply() } ?: return false
        GastoCombinar.radios++
        val radio = runCatching { YouTubeMusica.radio(app, id, 50) }.getOrDefault(emptyList())
        val mas = if (radio.size >= RADIO_CORTA) emptyList() else withContext(Dispatchers.IO) { InnerTube.relacionadas(id) }.orEmpty()
        val llegaron = (radio + mas).filter { it.ytId != null && it.ytId != id }.distinctBy { normalTexto(it.titulo) }
        if (llegaron.isEmpty()) return false
        val conLugar = llegaron.mapIndexed { i, r -> r to 1.0 - 0.6 * i / llegaron.size }
        nuevas = (conLugar + nuevas.map { (r, cerca) -> r to cerca * 0.7 }).distinctBy { (r, _) -> normalTexto(r.titulo) }.take(120)
        return true
    }

    /**
     * El estilo de los artistas que más prometen y aún no se conocen (MusicBrainz, no YouTube). Llega tarde para esta canción pero a tiempo para las que
     * siguen, y se guarda para siempre.
     */
    private fun aprenderEstilos(lista: List<CandidataDj<Song>>) {
        if (estilosEnCamino?.isActive == true || !hayInternet(app)) return
        val artistas = lista.filter { it.estilos.isEmpty() }.sortedByDescending { it.promesa }.map { it.cancion.artist }.distinct().take(6)
        if (artistas.isEmpty()) return
        estilosEnCamino = scope.launch(Dispatchers.IO) {
            runCatching { EtiquetasMb.llenar(app, artistas, GustosArranque.generos(app), maximo = 6) }
        }
    }
}
