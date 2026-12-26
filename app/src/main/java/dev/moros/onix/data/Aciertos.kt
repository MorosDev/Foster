package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.pow

/**
 * Una canción que Foster te recomendó (o un brinco rápido de una de ellas). Una línea de `aciertos.jsonl`.
 * Solo se guardan las que Foster te propone como NUEVAS para ti (las que ya te gustan no dicen si le atina).
 */
@Serializable
data class Mostrada(
    val cuando: Long,
    /** [Aciertos.INICIO], [Aciertos.MOMENTO]… ("" en un brinco). */
    val seccion: String,
    /** [Gusto.clave] (título + artista). */
    val clave: String,
    val titulo: String = "",
    @Serializable(with = NombreDeArtista::class) val artista: String = "",
    /** [Aciertos.Nivel] ("" en un brinco). */
    val nivel: String = "",
    /** "m" = recomendada; "b" = la brincaste en menos de 5 s (esas no llegan al registro de escuchas). */
    val tipo: String = "m",
)

/**
 * ¿Le atina Foster? (OIMA §13, §14 y §21). Anota lo que te recomienda y en qué sección, y luego mira en tus escuchas y
 * acciones qué pasó con cada una:
 * - Le atinó: la escuchaste (30 s o más) en los días siguientes; mejor aún si le diste corazón, la pusiste en una
 *   playlist, la bajaste o la compartiste.
 * - No le atinó: la brincaste (sin oírla nunca) o le diste "No me interesa".
 * - Sin tocar: no se cuenta (que no toques una tarjeta no dice que no te guste).
 *
 * Con eso, por su cuenta y sin bloquear nada:
 * - Ajusta qué tan lejos se va al descubrir ([factor] por nivel: cercano, parecido, experimental, lejano).
 * - Baja un tiempo las etiquetas que te recomendó y brincaste ([ajusteEtiquetas]; las usa [Nucleos.encaje]).
 * - Pone en pausa 3 semanas a un artista NUEVO para ti cuando brincaste 2 de sus canciones sin aceptar ninguna ([enPausa]).
 * Lo viejo pesa menos (vida media de 30 días) y lo de hace más de 60 días se borra. Todo es local.
 */
object Aciertos {
    const val INICIO = "inicio"
    const val MOMENTO = "momento"
    const val RADAR = "radar"
    const val RADIO = "radio"
    const val GRIMORIO = "grimorio"

    private val NOMBRES = linkedMapOf(
        INICIO to "Para ti, hoy", MOMENTO to "Momentos", RADAR to "Fuera de tu radar", RADIO to "Radio", GRIMORIO to "Grimorio",
    )

    /** Qué tan lejos de lo tuyo está una recomendación (OIMA §13). */
    enum class Nivel(val nombre: String) {
        /** Canción que no conoces de un artista que sí. */
        CERCANO("cercano"),
        /** Artista nuevo, parecido a lo tuyo (cae de lleno en tus núcleos o sale en las radios de tus canciones). */
        RELACIONADO("parecido"),
        /** Artista nuevo que comparte algo con tus núcleos. */
        EXPERIMENTAL("experimental"),
        /** Artista nuevo que no tiene que ver con tus núcleos. */
        LEJANO("lejano"),
    }

    private const val DIA = 86_400_000L
    private const val RETENER_DIAS = 60L
    private const val VIDA_DIAS = 30.0
    private const val PAUSA_DIAS = 21L
    /** Cuántas "a favor" imaginarias tiene cada nivel antes de saber nada (para que 1 brinco no lo tumbe). */
    private const val PREVIO = 3.0
    private const val TASA_BASE = 0.6

    /** Cuánto tiempo después de recomendarla todavía cuenta lo que hagas con ella. */
    private fun ventana(seccion: String): Long = when (seccion) {
        RADIO -> 6 * 3_600_000L
        GRIMORIO -> 2 * DIA
        else -> 3 * DIA
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val candado = Mutex()
    private fun archivo(c: Context) = File(c.applicationContext.filesDir, "aciertos.jsonl")

    /** Lo guardado (sin lo de hace más de 60 días). null = aún no se lee. */
    private var lista: MutableList<Mostrada>? = null
    /** "sección|clave" → última vez que se anotó (no se anota dos veces la misma dentro de su ventana). */
    private val ultimas = HashMap<String, Long>()

    private fun cargarSinCandado(c: Context): MutableList<Mostrada> {
        lista?.let { return it }
        val f = archivo(c)
        val desde = System.currentTimeMillis() - RETENER_DIAS * DIA
        val todas = if (!f.exists()) emptyList() else f.readLines().mapNotNull { runCatching { json.decodeFromString<Mostrada>(it) }.getOrNull() }
        val vivas = todas.filter { it.cuando >= desde }.toMutableList()
        // Lo viejo se tira del archivo (así no crece para siempre).
        if (vivas.size < todas.size) runCatching { f.writeText(vivas.joinToString("") { json.encodeToString(it) + "\n" }) }
        for (m in vivas) if (m.tipo == "m") ultimas["${m.seccion}|${m.clave}"] = maxOf(ultimas["${m.seccion}|${m.clave}"] ?: 0L, m.cuando)
        lista = vivas
        return vivas
    }

    /** El nivel de una canción para ti, o null si ya es tuya (la escuchas seguido o es favorita: no es descubrir). */
    fun nivelDe(perfil: Gusto.Perfil, titulo: String, artista: String, deRadio: Boolean): Nivel? {
        val c = perfil.de(titulo, artista)
        // "Ya es tuya": como en los mixes (corazón, o 2 días distintos y suma) o la has escuchado 3 veces.
        if (c != null && (c.favorita || c.reales >= 3 || (c.dias >= 2 && c.puntos >= 1.5))) return null
        val a = perfil.deArtista(artista)
        if (a != null && a.puntos > 0) return Nivel.CERCANO
        return nivelPorEncaje(Nucleos.encajeDe(artista, conAciertos = false), deRadio)
    }

    /** Artista nuevo: por qué tanto cae en tus núcleos; si no se conocen sus etiquetas, por de dónde salió. */
    fun nivelPorEncaje(encaje: Double?, deRadio: Boolean): Nivel = when {
        encaje == null -> if (deRadio) Nivel.RELACIONADO else Nivel.EXPERIMENTAL
        encaje >= 0.4 -> Nivel.RELACIONADO
        encaje >= 0.15 -> Nivel.EXPERIMENTAL
        else -> Nivel.LEJANO
    }

    /**
     * Anota lo que Foster te acaba de proponer en una sección (título, artista). [deRadio] = salió de las radios de tus
     * canciones (sirve para clasificar a un artista del que no se saben etiquetas). De fondo; sin [Gusto] calculado no
     * anota nada (no sabría qué es nuevo para ti).
     */
    fun anotar(context: Context, seccion: String, canciones: List<Pair<String, String>>, deRadio: Boolean) {
        if (canciones.isEmpty()) return
        val perfil = Gusto.enMemoria ?: return
        val ctx = context.applicationContext
        alcance.launch {
            candado.withLock {
                val l = cargarSinCandado(ctx)
                val ahora = System.currentTimeMillis()
                val nuevas = canciones.mapNotNull { (titulo, artista) ->
                    if (titulo.isBlank()) return@mapNotNull null
                    val k = Gusto.clave(titulo, artista)
                    val llave = "$seccion|$k"
                    if ((ultimas[llave] ?: 0L) > ahora - ventana(seccion)) return@mapNotNull null
                    val nivel = nivelDe(perfil, titulo, artista, deRadio) ?: return@mapNotNull null
                    ultimas[llave] = ahora
                    Mostrada(ahora, seccion, k, titulo, artista, nivel.name)
                }.distinctBy { it.clave }
                if (nuevas.isEmpty()) return@withLock
                runCatching { archivo(ctx).appendText(nuevas.joinToString("") { json.encodeToString(it) + "\n" }) }
                l += nuevas
            }
        }
    }

    /**
     * Una canción que brincaste en menos de 5 s (el registro de escuchas no guarda esas). Solo se anota si Foster te la
     * recomendó en los últimos días: es la señal más clara de que no le atinó.
     */
    fun brincoRapido(context: Context, titulo: String, artista: String, cuando: Long) {
        if (titulo.isBlank()) return
        val ctx = context.applicationContext
        alcance.launch {
            candado.withLock {
                val l = cargarSinCandado(ctx)
                val k = Gusto.clave(titulo, artista)
                if (l.none { it.tipo == "m" && it.clave == k && cuando in it.cuando..(it.cuando + ventana(it.seccion)) }) return@withLock
                val b = Mostrada(cuando, "", k, tipo = "b")
                runCatching { archivo(ctx).appendText(json.encodeToString(b) + "\n") }
                l += b
            }
        }
    }

    // ───────────── Lo calculado ─────────────

    class Conteo { var mostradas = 0; var tocadas = 0; var aceptadas = 0; var rechazadas = 0 }

    data class Resultado(
        /** Últimos 30 días, por sección (sin pesar: para leerlo). */
        val porSeccion: Map<String, Conteo>,
        /** Por nivel: a favor y en contra (pesados por antigüedad). */
        val porNivel: Map<Nivel, Pair<Double, Double>>,
        val factores: Map<Nivel, Double>,
        /** Etiqueta → ajuste (solo las que tienen evidencia suficiente). */
        val etiquetas: Map<String, Double>,
        /** Artista normalizado → hasta cuándo está en pausa (y su nombre). */
        val pausa: Map<String, Pair<String, Long>>,
        /** Recomendaciones que aún esperan respuesta (dentro de su ventana y sin tocar). */
        val pendientes: Int,
    )

    @Volatile var enMemoria: Resultado? = null
        private set

    /** Cambia solo cuando lo calculado cambia de verdad (para que Explorar vuelva a armar lo que depende de esto). */
    var version by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** Qué tanto se anima Foster a recomendar de ese nivel: 0.5 (casi no le atina) … 1.4 (le atina mucho). 1 sin datos. */
    fun factor(nivel: Nivel): Double = enMemoria?.factores?.get(nivel) ?: 1.0

    /** Ajuste para un grupo de etiquetas (el promedio de las que tienen evidencia; 1 si ninguna). */
    fun ajusteEtiquetas(etiquetas: Collection<String>): Double {
        val m = enMemoria?.etiquetas ?: return 1.0
        val conDatos = etiquetas.mapNotNull { m[it] }
        return if (conDatos.isEmpty()) 1.0 else conDatos.average()
    }

    /** ¿Foster dejó de recomendar a este artista un rato? (artista nuevo para ti que brincaste 2 veces sin aceptar). */
    fun enPausa(artista: String, ahora: Long = System.currentTimeMillis()): Boolean =
        (enMemoria?.pausa?.get(normalTexto(artistaPrincipal(artista)))?.second ?: 0L) > ahora

    suspend fun calcular(context: Context, registro: List<Escucha>, biblioteca: List<Song>, acciones: List<Accion>) {
        val ctx = context.applicationContext
        val mostradas = candado.withLock { withContext(Dispatchers.IO) { cargarSinCandado(ctx).toList() } }
        val r = withContext(Dispatchers.Default) { evaluar(mostradas, registro, biblioteca, acciones, System.currentTimeMillis()) }
        val antes = enMemoria
        enMemoria = r
        if (antes == null || resumen(antes) != resumen(r)) version++
    }

    /** Lo que cambia lo que se recomienda, redondeado (si solo cambian decimales, Explorar no se vuelve a armar). */
    private fun resumen(r: Resultado): String =
        r.factores.entries.joinToString { "${it.key}:${(it.value * 20).toInt()}" } + "|" +
            r.etiquetas.entries.sortedBy { it.key }.joinToString { "${it.key}:${(it.value * 20).toInt()}" } + "|" +
            r.pausa.keys.sorted().joinToString()

    private fun evaluar(
        mostradas: List<Mostrada>,
        registro: List<Escucha>,
        biblioteca: List<Song>,
        acciones: List<Accion>,
        ahora: Long,
    ): Resultado {
        val recomendadas = mostradas.filter { it.tipo == "m" }
        val desde = recomendadas.minOfOrNull { it.cuando } ?: ahora
        // Escuchas, brincos y acciones por canción (solo desde la recomendación más vieja).
        val escuchas = HashMap<String, MutableList<Escucha>>()
        val idAClave = HashMap<Long, String>()
        for (s in biblioteca) idAClave[s.id] = Gusto.clave(s.title, s.artist)
        for (e in registro) {
            if (e.titulo.isBlank()) continue
            val k = Gusto.clave(e.titulo, e.artista)
            idAClave.putIfAbsent(e.id, k)
            if (e.inicio >= desde) escuchas.getOrPut(k) { mutableListOf() } += e
        }
        val brincos = mostradas.filter { it.tipo == "b" }.groupBy({ it.clave }, { it.cuando })
        val porAccion = HashMap<String, MutableList<Accion>>()
        for (a in acciones) {
            if (a.cuando < desde) continue
            val k = if (a.titulo.isNotBlank()) Gusto.clave(a.titulo, a.artista) else idAClave[a.id] ?: continue
            porAccion.getOrPut(k) { mutableListOf() } += a
        }
        val positivas = setOf(Acciones.FAVORITA, Acciones.PLAYLIST, Acciones.DESCARGA, Acciones.COMPARTIR)

        val porSeccion = LinkedHashMap<String, Conteo>()
        val aFavor = HashMap<Nivel, Double>()
        val enContra = HashMap<Nivel, Double>()
        val etiquetaFavor = HashMap<String, Double>()
        val etiquetaContra = HashMap<String, Double>()
        class DeArtista(val nombre: String) { var si = 0; var no = 0; var ultimoNo = 0L }
        val artistas = HashMap<String, DeArtista>()
        var pendientes = 0
        val hace30 = ahora - 30 * DIA

        for (m in recomendadas) {
            val fin = m.cuando + ventana(m.seccion)
            val dentro = { t: Long -> t in m.cuando..fin }
            val es = escuchas[m.clave].orEmpty().filter { dentro(it.inicio) }
            val acc = porAccion[m.clave].orEmpty().filter { dentro(it.cuando) }
            val puntos = when {
                acc.any { it.tipo == Acciones.NO_ME_INTERESA } -> -2
                acc.any { it.tipo in positivas } -> 2
                es.any { Gusto.escuchada(it) } -> 1
                es.any { it.fin != "error" && it.fin != "salida" } || brincos[m.clave].orEmpty().any(dentro) -> -1
                else -> 0
            }
            if (puntos == 0 && ahora < fin) { pendientes++; continue }
            if (m.cuando >= hace30) {
                val c = porSeccion.getOrPut(m.seccion) { Conteo() }
                c.mostradas++
                if (puntos != 0) c.tocadas++
                if (puntos > 0) c.aceptadas++
                if (puntos < 0) c.rechazadas++
            }
            if (puntos == 0) continue
            val peso = 0.5.pow((ahora - m.cuando) / (VIDA_DIAS * DIA))
            val nivel = runCatching { Nivel.valueOf(m.nivel) }.getOrNull() ?: continue
            val favor = if (puntos > 0) peso * puntos else 0.0
            val contra = if (puntos < 0) -peso * puntos else 0.0
            aFavor[nivel] = (aFavor[nivel] ?: 0.0) + favor
            enContra[nivel] = (enContra[nivel] ?: 0.0) + contra
            for (t in EtiquetasMb.de(m.artista)) {
                if (EtiquetasMb.basura(t)) continue
                etiquetaFavor[t] = (etiquetaFavor[t] ?: 0.0) + favor
                etiquetaContra[t] = (etiquetaContra[t] ?: 0.0) + contra
            }
            if (nivel != Nivel.CERCANO) {
                val a = artistas.getOrPut(normalTexto(artistaPrincipal(m.artista))) { DeArtista(artistaPrincipal(m.artista)) }
                if (puntos > 0) a.si++ else { a.no += -puntos; a.ultimoNo = maxOf(a.ultimoNo, m.cuando) }
            }
        }

        fun tasa(favor: Double, contra: Double) = (favor + PREVIO * TASA_BASE) / (favor + contra + PREVIO)
        val factores = Nivel.entries.associateWith { n ->
            (1 + (tasa(aFavor[n] ?: 0.0, enContra[n] ?: 0.0) - TASA_BASE) * 1.5).coerceIn(0.5, 1.4)
        }
        val etiquetas = etiquetaFavor.keys.union(etiquetaContra.keys).mapNotNull { t ->
            val f = etiquetaFavor[t] ?: 0.0
            val c = etiquetaContra[t] ?: 0.0
            if (f + c < 2.0) null else t to (1 + (tasa(f, c) - TASA_BASE) * 1.5).coerceIn(0.4, 1.3)
        }.toMap()
        val pausa = artistas.filter { (_, a) -> a.si == 0 && a.no >= 2 && a.ultimoNo + PAUSA_DIAS * DIA > ahora }
            .mapValues { (_, a) -> a.nombre to a.ultimoNo + PAUSA_DIAS * DIA }
        return Resultado(porSeccion, Nivel.entries.associateWith { (aFavor[it] ?: 0.0) to (enContra[it] ?: 0.0) }, factores, etiquetas, pausa, pendientes)
    }

    /** Texto para Ajustes avanzados. */
    fun diagnostico(): String {
        val r = enMemoria ?: return "Aún sin calcular."
        val l = lista
        val lineas = mutableListOf<String>()
        val total = r.porSeccion.values.sumOf { it.mostradas }
        if (total == 0 && r.pendientes == 0) return "Aún no hay recomendaciones anotadas (empieza a contar desde esta versión)."
        lineas += "Últimos 30 días, de lo nuevo que te propuso Foster (✓ la escuchaste o la guardaste · ✗ la brincaste):"
        for ((s, nombre) in NOMBRES) {
            val c = r.porSeccion[s] ?: continue
            val pct = if (c.tocadas > 0) " · le atinó ${c.aceptadas * 100 / c.tocadas} %" else ""
            lineas += "• $nombre: ${c.mostradas} propuestas · tocaste ${c.tocadas} · ${c.aceptadas} ✓ ${c.rechazadas} ✗$pct"
        }
        if (r.pendientes > 0) lineas += "Esperando a ver qué haces: ${r.pendientes}"
        lineas += "Qué tan lejos se va al descubrir (×1 = normal):"
        lineas += Nivel.entries.joinToString(" · ") { n ->
            val (f, c) = r.porNivel[n] ?: (0.0 to 0.0)
            "${n.nombre} ×${"%.2f".format(r.factores[n] ?: 1.0)}" + if (f + c > 0) " (${"%.1f".format(f)}/${"%.1f".format(c)})" else ""
        }
        val bajas = r.etiquetas.filter { it.value < 0.95 }.entries.sortedBy { it.value }.take(5)
        val altas = r.etiquetas.filter { it.value > 1.05 }.entries.sortedByDescending { it.value }.take(5)
        if (altas.isNotEmpty()) lineas += "Le atina con: " + altas.joinToString { "${it.key} ×${"%.2f".format(it.value)}" }
        if (bajas.isNotEmpty()) lineas += "Le baja a: " + bajas.joinToString { "${it.key} ×${"%.2f".format(it.value)}" }
        if (r.pausa.isNotEmpty()) {
            val f = java.text.SimpleDateFormat("d MMM", java.util.Locale("es", "MX"))
            lineas += "En pausa: " + r.pausa.values.sortedBy { it.second }.joinToString { "${it.first} (hasta el ${f.format(java.util.Date(it.second))})" }
        }
        val radio = Radio.estado()
        if (radio.isNotBlank()) lineas += radio
        if (l != null) lineas += "Anotadas: ${l.count { it.tipo == "m" }} recomendaciones y ${l.count { it.tipo == "b" }} brincos rápidos (60 días)"
        return lineas.joinToString("\n")
    }

    /**
     * Lo que la radio (seguir con parecidas) aprende en la sesión (OIMA §14). Lo llena [dev.moros.onix.playback.Continuacion]
     * y solo vive mientras el servicio vive.
     */
    object Radio {
        @Volatile var racha = 0
        @Volatile var correcciones = 0
        @Volatile var segura = false
        @Volatile var ultimaCorreccion: String? = null
        fun estado(): String = buildList {
            if (racha > 0) add("racha de $racha brincadas")
            if (correcciones > 0) add("$correcciones ${if (correcciones == 1) "corrección" else "correcciones"}" + (ultimaCorreccion?.let { " (la última: $it)" } ?: ""))
            if (segura) add("en modo seguro (solo tu música)")
        }.takeIf { it.isNotEmpty() }?.joinToString(" · ", prefix = "Radio en esta sesión: ").orEmpty()
    }
}
