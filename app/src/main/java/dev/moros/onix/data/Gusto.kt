package dev.moros.onix.data

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * El algoritmo de Foster. Todo sale de lo que haces
 * en el celular ([PlayLog] + [Acciones]); no pide nada a internet.
 *
 * Por canción y por artista guarda varios perfiles, cada uno con su propia memoria (vida media):
 * - Permanente (180 días): lo que te gusta de siempre.
 * - Reciente (14 días): lo que traes ahorita.
 * - Curiosidad (7 días): lo nuevo para ti (lo empezaste a oír hace menos de 3 semanas) que va bien.
 * - Saturación (24 h): lo que ya oíste mucho hoy; baja un rato sin tocar lo demás.
 * - Negativo: "No me interesa" (filtro) y lo que brincas más de lo que escuchas.
 * Además: confianza (cuánta evidencia hay: días y canciones distintas) y sesión (lo de los últimos minutos).
 *
 * Señales (pesos de la tabla del documento, ajustables abajo):
 * - Empezarla tú +0.5 (sola 0); escuchar 25/50/75/90 % +0.3/0.7/1.0/1.5 (la mayor, no se suman); desde una
 *   búsqueda +2.0. Lo que puso Foster y entró solo pesa 60 % (no se infla con sus propias sugerencias).
 * - Repetirla el mismo día rinde menos cada vez (1, 1/2, 1/3…).
 * - Brincar (< 30 s o < 10 %) −0.3, pesado contra las veces que la escuchas; brincarla seguido −1.5. Un error o que
 *   se cerró Foster no cuenta.
 * - Corazón +5 (mientras siga), quitarlo −2, playlist +3.5, descarga +2.5, compartir +2, tenerla en el celular +2.5.
 * - Con poco historial pesan los artistas de la bienvenida (y se van apagando).
 */
object Gusto {
    const val BRINCADA_MS = 30_000L
    private const val DIA = 86_400_000L
    private const val HORA = 3_600_000L

    // Vidas medias (días) y pesos: los del documento, para ajustar al probar.
    private const val VIDA_PERMANENTE = 180.0
    private const val VIDA_RECIENTE = 14.0
    private const val VIDA_CURIOSIDAD = 7.0
    private const val VIDA_SATURACION_H = 24.0
    private const val VIDA_SESION_MIN = 45.0
    private const val NUEVA_DIAS = 21

    private const val P_MANUAL = 0.5
    private const val P_BUSQUEDA = 2.0
    private const val P_BRINCADA = -0.3
    private const val P_BRINCA_SIEMPRE = -1.5
    private const val P_FAVORITA = 5.0
    private const val P_QUITAR_FAVORITA = -2.0
    private const val P_PLAYLIST = 3.5
    private const val P_DESCARGA = 2.5
    private const val P_COMPARTIR = 2.0
    private const val P_EN_CELULAR = 2.5
    private const val SUGERIDA = 0.6

    private val SUGERIDOS = setOf("inicio", "explorar", "mix", "radio", "grimorio", "cola", "dj")

    /** Para qué se está recomendando: cada sección mezcla los perfiles distinto (tabla del documento). */
    enum class Seccion(val permanente: Double, val reciente: Double, val sesion: Double, val descubrir: Double, val diversidad: Double) {
        INICIO(0.40, 0.25, 0.10, 0.15, 0.10),
        EXPLORAR(0.20, 0.15, 0.05, 0.40, 0.20),
        RADIO(0.15, 0.15, 0.55, 0.10, 0.05),
        GRIMORIO(0.35, 0.30, 0.05, 0.20, 0.10),
    }

    data class DeCancion(
        val clave: String,
        /** ID de la canción (positivo = archivo del celular, negativo = de internet). */
        val id: Long,
        val titulo: String,
        val artista: String,
        val ytId: String?,
        val portada: String?,
        val duracionMs: Long,
        /** Puntos de cada perfil (sin normalizar; pueden ser negativos). */
        val permanente: Double,
        val reciente: Double,
        val curiosidad: Double,
        val saturacion: Double,
        /** 0..1: cuánta evidencia hay (días distintos). */
        val confianza: Double,
        /** Escuchas de 30 s o más. */
        val reales: Int,
        /** Brincadas antes de 30 s. */
        val brincadas: Int,
        /** En cuántos días distintos la has escuchado. */
        val dias: Int,
        val primera: Long,
        val ultima: Long,
        /** Cuánto la escuchas en cada parte del día ([Franja.ordinal]), con lo viejo pesando menos. */
        val franjas: DoubleArray,
        val favorita: Boolean,
        val bloqueada: Boolean,
    ) {
        /** Para lo que solo necesita "qué tanto te gusta" (permanente + reciente). */
        val puntos: Double get() = if (bloqueada) -8.0 else permanente + reciente * 0.5
        /** La brincas más de lo que la escuchas (y no es una vez suelta), o le diste "No me interesa". */
        val noTeGusta: Boolean get() = bloqueada || (!favorita && brincadas >= 2 && brincadas > reales * 2)
        /** Qué parte de sus escuchas cae en esa franja (0..1). */
        fun enFranja(f: Franja): Double = franjas.sum().let { if (it <= 0) 0.0 else franjas[f.ordinal] / it }

        fun comoRecomendacion(): Recomendacion =
            if (ytId != null) Recomendacion("yt:$ytId", titulo, artista, (duracionMs / 1000).toInt(), portada, ytId = ytId)
            else Recomendacion("local:$id", titulo, artista, (duracionMs / 1000).toInt(), null)
    }

    data class DeArtista(
        val nombre: String,
        val permanente: Double,
        val reciente: Double,
        val curiosidad: Double,
        val saturacion: Double,
        val confianza: Double,
    ) {
        val puntos: Double get() = permanente + reciente * 0.5
    }

    data class Perfil(
        val canciones: Map<String, DeCancion>,
        /** Artista normalizado → sus perfiles. */
        val porArtista: Map<String, DeArtista>,
        /** Total de escuchas reales (para saber qué tanto se le puede creer al historial). */
        val reales: Int,
        /** Las que marcaste "No me interesa" (claves de [clave]). */
        val bloqueadas: Set<String> = emptySet(),
        /** Artistas de la sesión (últimos minutos) → peso 0..1, y cuántas brincaste seguidas al final. */
        val sesion: Map<String, Double> = emptyMap(),
        val brincadasSeguidas: Int = 0,
    ) {
        /** Artista normalizado → puntos (permanente + reciente). Negativo = lo brincas siempre. */
        val artistas: Map<String, Double> by lazy { porArtista.mapValues { it.value.puntos } }
        val nombres: Map<String, String> by lazy { porArtista.mapValues { it.value.nombre } }

        fun de(titulo: String, artista: String): DeCancion? = canciones[clave(titulo, artista)]
        fun artista(nombre: String): Double = porArtista[normalTexto(artistaPrincipal(nombre))]?.puntos ?: 0.0
        fun deArtista(nombre: String): DeArtista? = porArtista[normalTexto(artistaPrincipal(nombre))]
        fun noTeGusta(titulo: String, artista: String): Boolean =
            clave(titulo, artista) in bloqueadas || de(titulo, artista)?.noTeGusta == true || artista(artista) < -2.0

        /** Tus artistas de más a menos, solo los que suman. */
        fun topArtistas(n: Int, reciente: Boolean = false): List<String> =
            porArtista.values.filter { (if (reciente) it.reciente else it.puntos) > 0 }
                .sortedByDescending { if (reciente) it.reciente else it.puntos }.take(n).map { it.nombre }

        companion object { val VACIO = Perfil(emptyMap(), emptyMap(), 0) }
    }

    fun clave(titulo: String, artista: String) = normalTexto(titulo) + "|" + normalTexto(artistaPrincipal(artista))

    @Volatile var enMemoria: Perfil? = null
        private set

    /** ¿Foster debe dejar fuera esta canción al recomendar? (con lo último calculado; sin cálculo, nada se filtra). */
    fun fuera(titulo: String, artista: String): Boolean = enMemoria?.noTeGusta(titulo, artista) == true

    /** ¿Cuenta como escuchada? (30 s, o 3/4 de una canción de menos de 40 s, o completa). Lo demás es brincarla. */
    fun escuchada(e: Escucha): Boolean {
        val dura = e.duracionMs
        val limite = if (dura in 1 until 40_000) dura * 3 / 4 else BRINCADA_MS
        return e.completa || e.escuchadoMs >= limite
    }

    private fun media(edadMs: Long, vidaDias: Double) = 0.5.pow(max(0L, edadMs) / (vidaDias * DIA))

    fun calcular(
        registro: List<Escucha>,
        biblioteca: List<Song>,
        favoritos: Set<Long> = emptySet(),
        enPlaylists: Set<Long> = emptySet(),
        arranque: List<String> = emptyList(),
        bloqueadas: Set<String> = emptySet(),
        acciones: List<Accion> = emptyList(),
        ahora: Long = System.currentTimeMillis(),
    ): Perfil {
        class Acum(val e: Escucha) {
            var perm = 0.0; var rec = 0.0; var cur = 0.0; var sat = 0.0
            var reales = 0; var brincadas = 0; var ultima = 0L; var primera = Long.MAX_VALUE
            val dias = HashSet<Long>(); val porDia = HashMap<Long, Int>(); val franjas = DoubleArray(Franja.entries.size)
            val ids = HashSet<Long>(); var ytId: String? = null; var portada: String? = null
            fun sumar(p: Double, cuando: Long) {
                val edad = ahora - cuando
                perm += p * media(edad, VIDA_PERMANENTE)
                rec += p * media(edad, VIDA_RECIENTE)
            }
        }
        val porClave = HashMap<String, Acum>()
        val idAClave = HashMap<Long, String>()
        for (e in registro.sortedBy { it.inicio }) {
            if (e.titulo.isBlank()) continue
            val k = clave(e.titulo, e.artista)
            val a = porClave.getOrPut(k) { Acum(e) }
            a.ids += e.id
            idAClave[e.id] = k
            if (e.ytId != null) { a.ytId = e.ytId; if (e.portada != null) a.portada = e.portada }
            a.primera = min(a.primera, e.inicio)
            a.ultima = max(a.ultima, e.inicio)
            val dura = e.duracionMs
            val parte = if (dura > 0) e.escuchadoMs.toDouble() / dura else -1.0
            if (!escuchada(e)) {
                // Un error o que se cerró Foster no es brincarla; menos de 1 s tampoco dice nada.
                if (e.fin == "error" || e.fin == "salida" || e.escuchadoMs < 1_000) continue
                a.brincadas++
                a.sumar(P_BRINCADA, e.inicio)
                continue
            }
            a.reales++
            val dia = e.inicio / DIA
            a.dias += dia
            val vez = (a.porDia[dia] ?: 0) + 1
            a.porDia[dia] = vez
            var p = when {
                e.completa || parte >= 0.9 -> 1.5
                parte >= 0.75 -> 1.0
                parte >= 0.5 || parte < 0 -> 0.7
                else -> 0.3
            }
            if (e.manual == true) p += P_MANUAL
            if (e.origen == "busqueda") p += P_BUSQUEDA
            if (e.manual != true && e.origen in SUGERIDOS) p *= SUGERIDA
            p /= vez // repetirla el mismo día rinde menos
            a.sumar(p, e.inicio)
            a.franjas[franjaDe(e.inicio).ordinal] += p * media(ahora - e.inicio, VIDA_PERMANENTE)
            a.sat += media(ahora - e.inicio, VIDA_SATURACION_H / 24.0)
        }
        val enBiblioteca = biblioteca.associateBy { clave(it.title, it.artist) }
        for (s in biblioteca) idAClave.putIfAbsent(s.id, clave(s.title, s.artist))
        // Lo que tienes y nunca has escuchado también cuenta (lo bajaste por algo).
        for ((k, s) in enBiblioteca) if (k !in porClave) {
            porClave[k] = Acum(Escucha(s.id, s.title, s.artist, 0L, 0L, s.durationMs, false)).also { it.ids += s.id }
        }
        // Acciones con fecha (desde v3.31). Favorita: cuenta su estado actual más abajo, sin desvanecerse.
        for (ac in acciones) {
            val a = porClave[idAClave[ac.id] ?: (if (ac.titulo.isNotBlank()) clave(ac.titulo, ac.artista) else null) ?: continue] ?: continue
            when (ac.tipo) {
                Acciones.QUITAR_FAVORITA -> a.sumar(P_QUITAR_FAVORITA, ac.cuando)
                Acciones.PLAYLIST -> a.sumar(P_PLAYLIST, ac.cuando)
                Acciones.DESCARGA -> a.sumar(P_DESCARGA, ac.cuando)
                Acciones.COMPARTIR -> a.sumar(P_COMPARTIR, ac.cuando)
            }
        }
        val canciones = HashMap<String, DeCancion>(porClave.size)
        for ((k, a) in porClave) {
            val local = enBiblioteca[k]
            val favorita = a.ids.any { it in favoritos } || (local != null && local.id in favoritos)
            val enPl = a.ids.any { it in enPlaylists } || (local != null && local.id in enPlaylists)
            // Lo explícito que no tiene fecha (de antes de v3.31) o que vale mientras siga.
            val fijo = (if (favorita) P_FAVORITA else 0.0) + (if (local != null) P_EN_CELULAR else 0.0) +
                (if (enPl && acciones.none { it.tipo == Acciones.PLAYLIST && it.id in a.ids }) P_PLAYLIST * 0.5 else 0.0)
            // Brincarla siempre: pesa contra las veces que la escuchas (una distracción entre 20 escuchas casi no resta).
            val siempre = if (a.brincadas >= 3 && a.brincadas > a.reales) P_BRINCA_SIEMPRE * a.brincadas / (a.brincadas + a.reales) else 0.0
            // Curiosidad: solo lo que empezaste a oír hace poco.
            val nueva = a.reales > 0 && ahora - a.primera < NUEVA_DIAS * DIA
            val curiosidad = if (nueva && a.rec > 0) a.rec * media(ahora - a.ultima, VIDA_CURIOSIDAD) else 0.0
            val confianza = 1 - exp(-(a.dias.size + (if (favorita) 2 else 0) + (if (local != null) 1 else 0)) / 3.0)
            canciones[k] = DeCancion(
                clave = k, id = local?.id ?: a.e.id, titulo = local?.title ?: a.e.titulo, artista = local?.artist ?: a.e.artista,
                ytId = if (local != null) null else a.ytId, portada = a.portada, duracionMs = local?.durationMs ?: a.e.duracionMs,
                permanente = a.perm + fijo + siempre, reciente = a.rec + siempre, curiosidad = curiosidad, saturacion = a.sat,
                confianza = confianza, reales = a.reales, brincadas = a.brincadas, dias = a.dias.size,
                primera = if (a.primera == Long.MAX_VALUE) 0L else a.primera, ultima = a.ultima,
                franjas = a.franjas, favorita = favorita, bloqueada = k in bloqueadas,
            )
        }
        // Artistas: suma de sus canciones (lo que no te gusta resta a la mitad: una canción mala no tumba a un
        // artista); la confianza crece con canciones Y días distintos (20 veces una sola no es lo mismo).
        class AcArt(val nombre: String) {
            var p = 0.0; var r = 0.0; var c = 0.0; var s = 0.0; var canciones = 0; var dias = 0
        }
        val arts = HashMap<String, AcArt>()
        for (c in canciones.values) {
            if (c.bloqueada) continue
            val n = artistaPrincipal(c.artista)
            val k = normalTexto(n)
            if (k.isBlank()) continue
            val a = arts.getOrPut(k) { AcArt(n) }
            a.p += if (c.permanente >= 0) c.permanente else c.permanente * 0.5
            a.r += if (c.reciente >= 0) c.reciente else c.reciente * 0.5
            a.c += c.curiosidad
            a.s += c.saturacion
            if (c.reales > 0) a.canciones++
            a.dias += c.dias
        }
        val reales = canciones.values.sumOf { it.reales }
        val pesoArranque = 8.0 * max(0.0, 1.0 - reales / 150.0)
        if (pesoArranque > 0) for (n in arranque) {
            val k = normalTexto(artistaPrincipal(n))
            if (k.isBlank()) continue
            arts.getOrPut(k) { AcArt(n) }.p += pesoArranque
        }
        val porArtista = arts.mapValues { (_, a) ->
            DeArtista(a.nombre, a.p, a.r, a.c, a.s, 1 - exp(-(a.canciones + a.dias / 2.0) / 4.0))
        }
        // Sesión: artistas de los últimos minutos (vida media 45 min) y si vienes brincando una tras otra.
        val sesion = HashMap<String, Double>()
        var seguidas = 0
        for (e in registro.asReversed()) {
            if (ahora - e.inicio > 3 * HORA) break
            val peso = 0.5.pow((ahora - e.inicio) / (VIDA_SESION_MIN * 60_000.0))
            val brincada = !e.completa && e.escuchadoMs < BRINCADA_MS && e.fin != "error" && e.fin != "salida"
            if (brincada && sesion.isEmpty()) seguidas++
            if (!brincada) {
                val k = normalTexto(artistaPrincipal(e.artista))
                if (k.isNotBlank()) sesion[k] = (sesion[k] ?: 0.0) + peso
            }
        }
        val maxSesion = sesion.values.maxOrNull() ?: 1.0
        return Perfil(canciones, porArtista, reales, bloqueadas, sesion.mapValues { it.value / maxSesion }, seguidas).also { enMemoria = it }
    }

    /** De −1 a 1, suave: x / (|x| + k). */
    private fun norm(x: Double, k: Double) = x / (abs(x) + k)

    /**
     * La puntuación de una candidata para una sección (fórmula del documento):
     * P·Wp + R·Wr + S·Ws + E·We + D·Wd − T − N. Con poca confianza la afinidad se acerca a neutral (0).
     * [diversidad] la pone quien arma la lista (1 = artista que aún no sale, 0 = ya salió mucho).
     * Si vienes brincando varias seguidas, la sesión pesa menos y lo consolidado más (aprender del error).
     */
    fun puntuar(perfil: Perfil, titulo: String, artista: String, seccion: Seccion, diversidad: Double = 1.0): Double {
        if (perfil.noTeGusta(titulo, artista)) return -10.0
        val c = perfil.de(titulo, artista)
        val a = perfil.deArtista(artista)
        val confC = c?.confianza ?: 0.0
        val confA = a?.confianza ?: 0.0
        val p = 0.6 * norm(c?.permanente ?: 0.0, 6.0) * confC + 0.4 * norm(a?.permanente ?: 0.0, 15.0) * confA
        val r = 0.6 * norm(c?.reciente ?: 0.0, 3.0) * confC + 0.4 * norm((a?.reciente ?: 0.0) + (a?.curiosidad ?: 0.0), 6.0) * confA
        val s = perfil.sesion[normalTexto(artistaPrincipal(artista))] ?: 0.0
        // Descubrir: canción que no conoces de un artista que sí (cercano) > artista nuevo (lo decide quien llama).
        // Cada nivel se multiplica por qué tanto le ha atinado Foster en ese nivel ([Aciertos.factor]).
        val e = when {
            c == null || c.reales == 0 -> if (a != null && a.puntos > 0) Aciertos.factor(Aciertos.Nivel.CERCANO) else {
                // Artista nuevo: si se conocen sus etiquetas, cuenta qué tanto cae en tus núcleos (0.3 nada que ver →
                // 1.0 de lleno); si no se conocen, neutral. En pausa (lo brincaste 2 veces): casi nada, un rato.
                val crudo = Nucleos.encajeDe(artista, conAciertos = false)
                val nivel = Aciertos.nivelPorEncaje(crudo, deRadio = seccion != Seccion.EXPLORAR)
                val base = Nucleos.encajeDe(artista)?.let { 0.3 + 0.7 * it } ?: 0.6
                base * Aciertos.factor(nivel) * (if (Aciertos.enPausa(artista)) 0.2 else 1.0)
            }
            c.reales <= 2 -> 0.4 * Aciertos.factor(Aciertos.Nivel.CERCANO)
            else -> 0.0
        }
        val t = min(1.0, (c?.saturacion ?: 0.0) * 0.35) + min(0.5, (a?.saturacion ?: 0.0) * 0.05)
        val error = min(1.0, perfil.brincadasSeguidas / 4.0)
        val ws = seccion.sesion * (1 - error)
        val wp = seccion.permanente + seccion.sesion * error
        return p * wp + r * seccion.reciente + s * ws + e * seccion.descubrir + diversidad * seccion.diversidad - t
    }

    /** Duraciones parecidas (para comparar la misma canción entre fuentes). */
    fun mismaDuracion(a: Long, b: Long, margenMs: Long = 15_000) = a <= 0 || b <= 0 || abs(a - b) <= margenMs
}

/**
 * Las canciones del celular que aparecen en un mix de Foster (clave "local:<id>"): así una lista que mezcla tuyas e
 * internet suena con el archivo, no con YouTube.
 */
object CancionesLocalesMix {
    private val porClave = java.util.concurrent.ConcurrentHashMap<String, Song>()
    fun anotar(s: Song) { porClave["local:${s.id}"] = s }
    fun de(r: Recomendacion): Song? = if (r.ytId == null) porClave[r.clave] else null
}
