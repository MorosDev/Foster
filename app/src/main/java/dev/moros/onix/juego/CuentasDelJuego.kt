package dev.moros.onix.juego

import dev.moros.onix.data.Letras
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.normalTexto
import dev.moros.onix.ui.tituloDeCartel
import kotlinx.serialization.Serializable
import java.text.Normalizer
import java.time.LocalDate
import kotlin.random.Random

/*
 * Las reglas de «Adivina la canción», sin Android: suena un pedacito, se escoge entre cuatro, y cada vez que se pide más (o se falla) suena más y vale menos.
 */

/** Cuánto suena cada vez. Adivinarla con el primero vale tantos puntos como pedazos hay. */
internal val TRAMOS = longArrayOf(1_000, 3_000, 6_000, 12_000)
internal const val POR_PARTIDA = 5
private const val OPCIONES = 4
/** Menos canciones que estas y las opciones se repiten: se adivina por descarte. */
internal const val PARA_JUGAR = 12

@Serializable
internal data class Opcion(val titulo: String, val artista: String)

@Serializable
internal data class Pregunta(val cancion: Recomendacion, val opciones: List<Opcion>, val buena: Int)

/** Cómo va una canción. [nivel] = cuál de los [TRAMOS] se está oyendo. */
@Serializable
internal data class Ronda(val nivel: Int = 0, val tachadas: Set<Int> = emptySet(), val fin: Boolean = false, val puntos: Int = 0) {
    /** Lo que se llevaría si la adivina ahorita. */
    val vale: Int get() = TRAMOS.size - nivel

    /** Más pedazo. Ya no hay más = se rinde. */
    fun pideMas(): Ronda = when {
        fin -> this
        nivel < TRAMOS.lastIndex -> copy(nivel = nivel + 1)
        else -> copy(fin = true)
    }

    fun contesta(cual: Int, buena: Int): Ronda = when {
        fin || cual in tachadas -> this
        cual == buena -> copy(fin = true, puntos = vale)
        // Con tres tachadas solo queda la buena: escogerla ya no sería adivinar.
        nivel == TRAMOS.lastIndex || tachadas.size + 2 >= OPCIONES -> copy(tachadas = tachadas + cual, fin = true)
        else -> copy(tachadas = tachadas + cual, nivel = nivel + 1)
    }
}

/** Unas canciones por adivinar. [modo] = de dónde salieron; [reserva] = las que entran si una no se puede oír; [dia] = de qué día es, si es la de hoy. */
@Serializable
internal data class Partida(
    val modo: String, val nombre: String, val preguntas: List<Pregunta>, val reserva: List<Pregunta> = emptyList(), val rondas: List<Ronda> = listOf(Ronda()), val dia: String = "",
) {
    val va: Int get() = rondas.lastIndex
    val actual: Pregunta get() = preguntas[va]
    val ronda: Ronda get() = rondas.last()
    val puntos: Int get() = rondas.sumOf { it.puntos }
    val total: Int get() = preguntas.size * TRAMOS.size
    val acabo: Boolean get() = rondas.size == preguntas.size && ronda.fin
    val empezo: Boolean get() = rondas.size > 1 || ronda != Ronda()

    fun con(r: Ronda): Partida = copy(rondas = rondas.dropLast(1) + r)

    fun siguiente(): Partida = if (!ronda.fin || rondas.size == preguntas.size) this else copy(rondas = rondas + Ronda())

    /** La que toca no se pudo oír: entra en su lugar la primera de la reserva que [sirva]. null = ya no hay con cuál. */
    fun cambiada(sirva: (Pregunta) -> Boolean = { true }): Partida? = reserva.firstOrNull(sirva)?.let { otra ->
        copy(preguntas = preguntas.toMutableList().also { it[va] = otra }, reserva = reserva - otra, rondas = rondas.dropLast(1) + Ronda())
    }
}

/** Cómo te ha ido con una canción. [fallas] = las veces seguidas que no salió: adivinarla las borra. */
@Serializable
internal data class Marca(val cancion: Recomendacion, val fallas: Int = 0, val cuando: Long = 0)

internal object CuentasDelJuego {
    private fun claveDe(titulo: String) = normalTexto(tituloDeCartel(titulo))
    private fun claveDeArtista(artista: String) = normalTexto(artistaPrincipal(artista))

    /** La misma canción puede venir dos veces (la bajada y la de internet, en vivo y de estudio): para adivinar es una sola. */
    fun clave(c: Recomendacion) = claveDe(c.titulo) + "|" + claveDeArtista(c.artista)

    /** ¿Se puede preguntar? Sin artista no hay con qué hacer las opciones, y lo muy corto o muy largo no es una canción. */
    fun sirve(c: Recomendacion): Boolean {
        val artista = normalTexto(c.artista)
        return claveDe(c.titulo).isNotBlank() && artista.isNotBlank() && "unknown" !in artista && "desconocido" !in artista && (c.duracion == 0 || c.duracion in 45..720)
    }

    /**
     * Las [cuantas] de una partida, de la más fácil a la más difícil. [bolsa] viene con la que más se conoce primero, y las de hasta arriba salen más seguido. No repite
     * las [vistas] mientras haya otras, ni artista mientras se pueda.
     */
    fun escoge(bolsa: List<Recomendacion>, cuantas: Int, vistas: Set<String>, azar: Random): List<Recomendacion> {
        val todas = bolsa.filter(::sirve).distinctBy(::clave)
        val lugar = todas.withIndex().associate { (i, c) -> clave(c) to i }
        val salen = mutableListOf<Recomendacion>()
        fun saca(de: List<Recomendacion>, porArtista: Int) {
            val quedan = de.filter { it !in salen }.toMutableList()
            while (salen.size < cuantas && quedan.isNotEmpty()) {
                val pesos = quedan.map { 1.0 / (1.0 + lugar.getValue(clave(it)) / 12.0) }
                var tiro = azar.nextDouble() * pesos.sum()
                val i = pesos.indexOfFirst { p -> tiro -= p; tiro <= 0 }.takeIf { it >= 0 } ?: quedan.lastIndex
                val c = quedan.removeAt(i)
                if (salen.count { claveDeArtista(it.artista) == claveDeArtista(c.artista) } < porArtista) salen += c
            }
        }
        val frescas = todas.filterNot { clave(it) in vistas }
        saca(frescas, 1)
        saca(frescas, 2)
        saca(todas, 2)
        saca(todas, Int.MAX_VALUE)
        return salen.sortedBy { lugar.getValue(clave(it)) }
    }

    /**
     * La canción con sus cuatro opciones. Las otras tres son todas del mismo artista o cada una de uno distinto: con dos del mismo, la buena se adivinaba por
     * descarte. [parecido] = qué tanto se parece un artista al suyo, de 0 a 1. null = no alcanzan.
     */
    fun pregunta(buena: Recomendacion, otras: List<Recomendacion>, azar: Random, parecido: (String) -> Double = { 0.0 }): Pregunta? {
        val suya = claveDe(buena.titulo)
        val suArtista = claveDeArtista(buena.artista)
        val posibles = otras.filter { sirve(it) && claveDe(it.titulo) != suya }.distinctBy { claveDe(it.titulo) }
        val (deEl, deOtros) = posibles.partition { claveDeArtista(it.artista) == suArtista }
        val faltan = OPCIONES - 1
        val unoDeCada = deOtros.shuffled(azar).distinctBy { claveDeArtista(it.artista) }
        val tres = when {
            deEl.size >= faltan && (unoDeCada.size < faltan || azar.nextBoolean()) -> deEl.shuffled(azar).take(faltan)
            unoDeCada.size >= faltan -> unoDeCada.map { it to parecido(it.artista) + azar.nextDouble() * 0.4 }.sortedByDescending { it.second }.take(faltan).map { it.first }
            posibles.size >= faltan -> posibles.shuffled(azar).take(faltan)
            else -> return null
        }
        val cuatro = (tres + buena).shuffled(azar)
        return Pregunta(buena, cuatro.map { Opcion(tituloDeCartel(it.titulo), artistaPrincipal(it.artista)) }, cuatro.indexOf(buena))
    }

    /** [entre] = de dónde salen las opciones. null = no alcanza para una partida. */
    fun partida(modo: String, nombre: String, escogidas: List<Recomendacion>, entre: List<Recomendacion>, azar: Random, parecido: (String, String) -> Double = { _, _ -> 0.0 }): Partida? {
        val hechas = escogidas.mapNotNull { c -> pregunta(c, entre, azar) { otro -> parecido(c.artista, otro) } }
        return if (hechas.size < POR_PARTIDA) null else Partida(modo, nombre, hechas.take(POR_PARTIDA), hechas.drop(POR_PARTIDA))
    }

    private val PALABRA = Regex("[\\p{L}\\p{N}]+")
    private val ACENTOS = Regex("\\p{M}+")
    /** Palabra por palabra, y no con [normalTexto]: junta todo, y «Yo» saldría en «suyo». */
    private fun palabras(t: String) =
        PALABRA.findAll(Normalizer.normalize(t, Normalizer.Form.NFD).replace(ACENTOS, "").lowercase()).joinToString(" ", " ", " ") { it.value }

    /**
     * Desde dónde suena. Casi siempre desde el principio; si en lo que se alcanza a oír la letra dice el título, desde el primer verso con el que ya no. 0 también si lo
     * dice a cada rato: mejor fácil que empezar casi al final.
     */
    fun desde(lineas: List<Letras.Linea>?, titulo: String, duraMs: Long): Long {
        val dice = palabras(tituloDeCartel(titulo)).takeIf { it.isNotBlank() } ?: return 0
        val cantadas = lineas.orEmpty().filter { it.texto.isNotBlank() }
        val oye = TRAMOS.last() + DE_SOBRA
        val malas = cantadas.filter { dice in palabras(it.texto) }.map { it.ms }
        fun limpio(d: Long) = malas.none { it in d until d + oye }
        if (limpio(0)) return 0
        val tope = if (duraMs > 0) duraMs / 2 else 90_000
        return cantadas.map { it.ms }.firstOrNull { it in 1..tope && limpio(it) } ?: 0
    }
    private const val DE_SOBRA = 2_000L

    private fun ayer(dia: String): String? = runCatching { LocalDate.parse(dia).minusDays(1).toString() }.getOrNull()

    /** Los días seguidos al acabar la de [hoy]. [ultimo] = el día de la última que se acabó. */
    fun rachaAlAcabar(racha: Int, ultimo: String?, hoy: String): Int = when (ultimo) { null -> 1; hoy -> racha; ayer(hoy) -> racha + 1; else -> 1 }

    /** La que se enseña: se pierde al día siguiente de no jugar, no al volver. */
    fun rachaViva(racha: Int, ultimo: String?, hoy: String): Int = if (ultimo != null && (ultimo == hoy || ultimo == ayer(hoy))) racha else 0

    /** La que más veces seguidas no ha salido; una sola puede ser mala suerte. */
    fun laQueSeResiste(marcas: Collection<Marca>): Marca? = marcas.filter { it.fallas >= 2 }.maxWithOrNull(compareBy<Marca> { it.fallas }.thenBy { it.cuando })

    /** Lo que se manda: cómo te fue, sin decir cuáles eran. */
    fun paraCompartir(p: Partida, racha: Int): String = buildString {
        append(if (p.modo == Juego.HOY) "Adivina la canción de hoy" else "Adivina la canción: ${p.nombre}").append('\n')
        append("${p.puntos} de ${p.total}")
        if (p.modo == Juego.HOY && racha > 1) append(", $racha días seguidos")
        p.rondas.forEach { r -> append('\n').append("🟥".repeat(r.puntos)).append("⬛".repeat(TRAMOS.size - r.puntos)) }
        append("\nEn Foster")
    }

    fun comoTeFue(puntos: Int, total: Int): String = when {
        puntos == total -> "Todas, y al primer segundo"
        puntos * 10 >= total * 8 -> "Qué oído"
        puntos * 2 >= total -> "Nada mal"
        puntos > 0 -> "Hoy andaban difíciles"
        else -> "Ni una. A la otra"
    }
}
