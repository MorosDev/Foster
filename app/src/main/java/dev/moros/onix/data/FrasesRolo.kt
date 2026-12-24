package dev.moros.onix.data

import android.content.Context
import java.util.Calendar

/**
 * De qué va un bloque del DJ (Rolo). El nombre es el que sale en la cola ("Para redescubrir"); el de [ARTISTA] y
 * [PEDIDO] lo pone quien arma el bloque.
 */
enum class TemaRolo(val nombre: String) {
    LO_TUYO("Lo tuyo de siempre"),
    RECIENTE("Lo que traes ahorita"),
    TU_HORA("Para esta hora"),
    OLVIDADAS("Las que dejaste de oír"),
    NUEVAS("Para redescubrir"),
    ARTISTA("Un rato de un artista"),
    CASI_SIN_OIR("Las que casi no pones"),
    PEDIDO("Lo que pediste"),
}

/**
 * Cómo habla Rolo ("que no suene a IA"). Reglas:
 * - Habla de lo que VIENE de verdad (la canción, el artista, desde cuándo no suena), nunca del algoritmo.
 * - Máximo 2 oraciones. Sin presentarse ni frases de anuncio.
 *
 * Cada frase es una pieza (a veces con un arranque corto antes) y los huecos `{…}` se llenan con datos reales;
 * una pieza cuyo hueco no tiene dato no se usa. `{?x}` es una condición: la pieza solo sale si existe el dato `x` (y no
 * escribe nada). Lo dicho en los últimos [DIAS_SIN_REPETIR] días no se repite mientras haya otra.
 *
 * Huecos (los llena CabinaDj.datos): {n} {primera} {artistaPrimera} {primeraPegada} {mesPrimera}
 * {olvidada} {artistaOlvidada} {mesOlvidada} {cancion} {vecesCancion} {racha} {artistaBloque}
 * {pedido} {sonLas} {diaParte}. {?alRitmo} = la mayoría de los cambios del bloque van al mismo ritmo.
 */
object FrasesRolo {
    private const val DIAS_SIN_REPETIR = 3
    private const val DIA = 86_400_000L

    // ── Arranques (una oración corta; solo van antes de una pieza de una oración) ──
    private val ARRANQUES_PRENDER = listOf(
        "Va.",
        "Sale.",
        "Órale.",
        "{diaParte}.",
        "{sonLas}.",
    )
    private val ARRANQUES_BLOQUE = listOf(
        "Cambiamos.",
        "Otra cosa.",
        "Va otra tanda.",
        "Bueno, ya estuvo.",
        "Le damos vuelta.",
    )

    // ── Lo que viene, por tema ──
    private val PIEZAS = mapOf(
        TemaRolo.RECIENTE to listOf(
            "Empezamos con «{primeraPegada}», que la traes pegadísima esta semana.",
            "Arranco con «{primera}», de lo que más has puesto estos días.",
            "Va «{primera}» de {artistaPrimera}, y luego más de lo que traes estos días.",
            "Puro de lo que has puesto esta semana. Primero, {artistaPrimera}.",
        ),
        TemaRolo.LO_TUYO to listOf(
            "Primero «{primera}». De ahí, puras de las que te sabes.",
            "Arranco con {artistaPrimera} y sigo con tus de siempre.",
            "Van {n} de las tuyas, empezando con «{primera}».",
            "Puras que ya conoces. Ahí va «{primera}».",
        ),
        TemaRolo.TU_HORA to listOf(
            "Va «{primera}», de las que pones a esta hora.",
            "{sonLas}. Ahí va «{primera}», como casi siempre a esta hora.",
            "Lo que sueles poner a esta hora, empezando con {artistaPrimera}.",
        ),
        TemaRolo.OLVIDADAS to listOf(
            "Ahorita viene una de {artistaOlvidada} que no pones desde {mesOlvidada}.",
            "«{olvidada}» no suena desde {mesOlvidada}. A ver si todavía te la sabes.",
            "Esta te la sabías de memoria en {mesPrimera}. A ver si todavía.",
            "Unas que tenías abandonadas, empezando con {artistaPrimera}.",
        ),
        TemaRolo.NUEVAS to listOf(
            "Hoy toca explorar tu biblioteca. Empezamos con «{primera}».",
            "Encontré «{primera}» entre tus canciones. Dale una vuelta.",
        ),
        TemaRolo.ARTISTA to listOf(
            "Un rato de {artistaBloque}. Tú sabes por qué.",
            "Puro {artistaBloque}, empezando con «{primera}».",
            "Arrancamos con «{primera}» y seguimos con {artistaBloque}.",
            "{artistaBloque} por un rato. Ahí va «{primera}».",
        ),
        TemaRolo.CASI_SIN_OIR to listOf(
            "Estas las tienes en el celular y casi no las pones. Primero «{primera}».",
            "Van {n} que bajaste y apenas has oído. Dales chance.",
            "«{primera}» la tienes y casi nunca suena. Hoy sí.",
        ),
        TemaRolo.PEDIDO to listOf(
            "Ahí van {n}, empezando con «{primera}».",
        ),
    )

    /** Datos sueltos que pueden ir solos (en vez de la pieza del tema) cuando hay con qué. */
    private val SUELTAS = listOf(
        "Llevas {racha} días seguidos escuchando. No la rompas hoy.",
        "Más adelante viene «{cancion}», que ya pusiste {vecesCancion} veces este mes. Una más no le hace.",
        "{?alRitmo}Van {n} que se llevan bien entre ellas. Primero «{primera}».",
        "{?alRitmo}Casi todas traen el mismo ritmo, para que no se corte. Va «{primera}».",
    )

    // ── Lo que dice al empezar lo que le pediste, por tipo de pedido ──
    private val PEDIDOS = mapOf(
        "energia" to listOf("¿Gym? Va, nada de baladas.", "Puras con fuerza, empezando con «{primera}».", "Nada de baladas. Ahí van {n}."),
        "fiesta" to listOf("Para prender. Arranco con {artistaPrimera}.", "Van {n} para que nadie se siente."),
        "tranquilo" to listOf("Bajamos tantito el ritmo. Primero «{primera}».", "Nada muy prendido. Ahí van {n}."),
        "concentrar" to listOf("Van {n} que no distraen. Primero «{primera}».", "Para que te enfoques, empezando con {artistaPrimera}."),
        "manejar" to listOf("Para el camino. Empezamos con «{primera}».", "Van {n} para manejar. Primero, {artistaPrimera}."),
        "triste" to listOf("De las que duelen. Primero «{primera}».", "Van {n} para sentirlo todo."),
        "romantico" to listOf("Puro de amor, empezando con «{primera}».", "Van {n} para dedicar."),
        "genero" to listOf("Va, {pedido}. Primero «{primera}».", "Va, {pedido}. Empezamos con «{primera}»."),
        "artista" to listOf("Un rato de {pedido}, empezando con «{primera}».", "Va, {pedido}. Primero «{primera}»."),
        "cancion" to listOf("Ahí va «{primera}».", "Va, «{primera}» de {artistaPrimera}."),
        "sorpresa" to listOf("Encontré esta en tu biblioteca. A ver qué te parece «{primera}»."),
        "nostalgia" to listOf("De las de antes. Primero «{primera}».", "Van {n} que ya tenías olvidadas."),
        "favoritas" to listOf("Puras de las tuyas, empezando con «{primera}».", "Van {n} de las que te sabes."),
        "otro" to listOf(
            "No te entendí bien, pero te armé algo con lo tuyo. Si no es, dime otra vez.",
            "No sé si entendí, así que te puse de lo tuyo. Si no es, pídemelo de otra forma.",
        ),
    )

    private val CORRECCIONES = listOf(
        "Ok, esas no. Regreso a lo tuyo.",
        "Va, mejor de lo tuyo.",
        "Ya vi que no. Puras tuyas ahora.",
    )

    private val SIN_NADA = listOf(
        "No encontré suficientes para eso. ¿Me lo pides de otra forma?",
        "Con lo que tienes no me alcanza para eso. Prueba con otra cosa.",
    )

    private val CALLAR = listOf(
        "Va, me callo. Nomás te pongo música.",
    )

    // ── Lo dicho hace poco (para no repetir) ──
    private var dichas: MutableMap<String, Long>? = null

    private fun dichas(c: Context): MutableMap<String, Long> = dichas ?: run {
        val p = c.getSharedPreferences("rolo_frases", Context.MODE_PRIVATE)
        val limite = System.currentTimeMillis() - 7 * DIA
        p.all.mapNotNull { (k, v) -> (v as? Long)?.takeIf { it >= limite }?.let { k to it } }.toMap(HashMap())
            .also { dichas = it }
    }

    private fun anotar(c: Context, pieza: String) {
        val ahora = System.currentTimeMillis()
        dichas(c)[pieza.hashCode().toString()] = ahora
        val p = c.getSharedPreferences("rolo_frases", Context.MODE_PRIVATE)
        val limite = ahora - 7 * DIA
        p.edit().apply {
            p.all.forEach { (k, v) -> if ((v as? Long ?: 0L) < limite) remove(k) }
            putLong(pieza.hashCode().toString(), ahora)
        }.apply()
    }

    private val HUECO = Regex("\\{(\\??)(\\w+)\\}")

    private fun sePuede(pieza: String, datos: Map<String, String>) = HUECO.findAll(pieza).all {
        val dato = datos[it.groupValues[2]]
        if (it.groupValues[1] == "?") dato != null else !dato.isNullOrBlank()
    }

    private fun llenar(pieza: String, datos: Map<String, String>) =
        HUECO.replace(pieza) { if (it.groupValues[1] == "?") "" else datos[it.groupValues[2]].orEmpty() }

    /** Una pieza de [lista] que se pueda llenar con [datos], la menos dicha últimamente. Ya llenada. */
    private fun elegir(c: Context, lista: List<String>, datos: Map<String, String>, azar: java.util.Random): String? {
        val posibles = lista.filter { sePuede(it, datos) }
        if (posibles.isEmpty()) return null
        val d = dichas(c)
        val limite = System.currentTimeMillis() - DIAS_SIN_REPETIR * DIA
        val frescas = posibles.filter { (d[it.hashCode().toString()] ?: 0L) < limite }
        val pieza = if (frescas.isNotEmpty()) frescas[azar.nextInt(frescas.size)]
        else posibles.minByOrNull { d[it.hashCode().toString()] ?: 0L }!!
        anotar(c, pieza)
        return llenar(pieza, datos)
    }

    private val FIN_DE_ORACION = Regex("[.?!…](\\s|$)")
    private fun oraciones(s: String) = FIN_DE_ORACION.findAll(s.trim()).count().coerceAtLeast(1)

    /** Pieza del tema (o, a veces, un dato suelto) con un arranque corto si cabe en 2 oraciones. */
    private fun armar(c: Context, arranques: List<String>, piezas: List<String>, datos: Map<String, String>, conArranque: Int): String {
        val azar = java.util.Random()
        val principal = (if (azar.nextInt(5) == 0) elegir(c, SUELTAS, datos, azar) else null)
            ?: elegir(c, piezas, datos, azar)
            ?: elegir(c, PIEZAS.getValue(TemaRolo.PEDIDO), datos, azar)
            ?: "Ahí van ${datos["n"] ?: "unas"}."
        if (oraciones(principal) >= 2 || azar.nextInt(100) >= conArranque) return principal
        val arranque = elegir(c, arranques, datos, azar) ?: return principal
        return "$arranque $principal"
    }

    /** Lo que dice al prenderse. */
    fun alPrender(c: Context, datos: Map<String, String>, tema: TemaRolo): String =
        armar(c, ARRANQUES_PRENDER, PIEZAS[tema].orEmpty(), datos, conArranque = 60)

    /** Lo que dice al cambiar de bloque. */
    fun deBloque(c: Context, datos: Map<String, String>, tema: TemaRolo): String =
        armar(c, ARRANQUES_BLOQUE, PIEZAS[tema].orEmpty(), datos, conArranque = 35)

    /** Lo que dice al empezar lo que le pediste ([tipo] de [PedidoRolo]). */
    fun dePedido(c: Context, datos: Map<String, String>, tipo: String): String {
        val azar = java.util.Random()
        return elegir(c, PEDIDOS[tipo] ?: PEDIDOS.getValue("otro"), datos, azar)
            ?: elegir(c, PIEZAS.getValue(TemaRolo.PEDIDO), datos, azar)
            ?: "Ahí te va."
    }

    fun correccion(c: Context): String = elegir(c, CORRECCIONES, emptyMap(), java.util.Random()) ?: CORRECCIONES.first()
    fun sinNada(c: Context): String = elegir(c, SIN_NADA, emptyMap(), java.util.Random()) ?: SIN_NADA.first()
    fun alCallar(c: Context): String = elegir(c, CALLAR, emptyMap(), java.util.Random()) ?: CALLAR.first()

    private val DIAS = listOf("Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto",
        "septiembre", "octubre", "noviembre", "diciembre")

    /** "Son las 11", "Es la una". */
    fun sonLas(ahora: Long): String {
        val h = Calendar.getInstance().apply { timeInMillis = ahora }.get(Calendar.HOUR_OF_DAY)
        val h12 = if (h % 12 == 0) 12 else h % 12
        return if (h12 == 1) "Es la una" else "Son las $h12"
    }

    /** "Domingo en la tarde", "Lunes de madrugada". */
    fun diaParte(ahora: Long): String {
        val h = Calendar.getInstance().apply { timeInMillis = ahora }.get(Calendar.HOUR_OF_DAY)
        val parte = when (h) {
            in 0..5 -> "de madrugada"
            in 6..11 -> "en la mañana"
            in 12..18 -> "en la tarde"
            else -> "en la noche"
        }
        return "${dia(ahora)} $parte"
    }

    fun dia(ahora: Long): String = DIAS[Calendar.getInstance().apply { timeInMillis = ahora }.get(Calendar.DAY_OF_WEEK) - 1]
    fun mes(cuando: Long): String = MESES[Calendar.getInstance().apply { timeInMillis = cuando }.get(Calendar.MONTH)]
}
