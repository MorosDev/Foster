package dev.moros.onix.data

/** El pedido se interpreta en el teléfono con la biblioteca y las etiquetas ya guardadas. */
data class PedidoRolo(
    /** Lo que escribiste, tal cual. */
    val texto: String,
    /** Para elegir la respuesta (energia, fiesta, tranquilo…, "otro" = no se entendió). */
    val tipo: String,
    /** Nombre del bloque en la cola ("Para el gym"). */
    val nombre: String,
    val tema: TemaRolo,
    val etiquetas: Set<String> = emptySet(),
    val contra: Set<String> = emptySet(),
    /** Si pediste un artista: su nombre como lo tienes tú. */
    val artista: String? = null,
    /** Lo que se dice en la respuesta ("corridos", "Peso Pluma"). */
    val dicho: String = "",
)

object PedidosRolo {
    fun pideFavoritas(texto: String): Boolean = tiene(limpio(texto), "favorit")

    /** El azar desempata sin desplazar una pista inédita detrás de una habitual. */
    fun redescubrir(escuchas: Int, ruido: Double): Double =
        4.0 / (1.0 + escuchas.coerceAtLeast(0)) + ruido.coerceIn(0.0, 1.2)

    private val ENERGIA = setOf("reggaetón", "trap", "trap latino", "hip-hop", "electronic", "edm", "dance", "house", "rock", "metal",
        "hard rock", "punk", "corridos tumbados", "cumbia", "drum and bass", "dubstep")
    private val SUAVE = setOf("ballad", "bolero", "acoustic", "ambient", "folk", "lo-fi", "lofi", "singer-songwriter", "soft rock",
        "jazz", "classical", "new age", "bossa nova")

    private class Regla(val tipo: String, val nombre: String, val palabras: List<String>, val tema: TemaRolo,
                        val etiquetas: Set<String> = emptySet(), val contra: Set<String> = emptySet())

    // El orden importa: la primera que coincida gana.
    private val REGLAS = listOf(
        Regla("sorpresa", "Sorpresa de Rolo", listOf("sorprend", "algo nuevo", "cosas nuevas", "nuevas", "descubr", "no conozco", "diferente", "otra cosa"),
            TemaRolo.NUEVAS),
        Regla("nostalgia", "De las de antes", listOf("nostalg", "hace un año", "viejit", "de antes", "recuerdo", "olvidad", "clasic", "clásic"),
            TemaRolo.OLVIDADAS),
        Regla("favoritas", "Lo tuyo de siempre", listOf("favorit", "lo mio", "lo mío", "lo de siempre", "lo que mas", "lo que más", "mis canciones"),
            TemaRolo.LO_TUYO),
        Regla("energia", "Para darle duro", listOf("gym", "gim", "ejercicio", "entren", "correr", "corriendo", "pesas", "cardio", "energ", "motiv", "bici", "crossfit"),
            TemaRolo.PEDIDO, etiquetas = ENERGIA, contra = SUAVE),
        Regla("fiesta", "Para la fiesta", listOf("fiesta", "peda", "pistear", "antro", "perrear", "bailar", "carne asada", "reunion", "reunión", "fin de semana"),
            TemaRolo.PEDIDO, etiquetas = setOf("reggaetón", "cumbia", "dance", "pop", "latin pop", "electronic", "banda", "trap latino", "dembow", "merengue", "salsa"),
            contra = setOf("ballad", "ambient", "folk", "classical")),
        Regla("concentrar", "Para concentrarte", listOf("estudi", "concentr", "trabaj", "tarea", "leer", "enfoc", "programar", "oficina"),
            TemaRolo.PEDIDO, etiquetas = setOf("lo-fi", "ambient", "indie", "acoustic", "jazz", "classical", "instrumental", "chillout", "post-rock"),
            contra = setOf("reggaetón", "trap", "metal", "corridos tumbados", "banda")),
        Regla("tranquilo", "Algo tranquilo", listOf("tranquil", "calma", "relaj", "chill", "dormir", "descansar", "suave", "bajar"),
            TemaRolo.PEDIDO, etiquetas = SUAVE + setOf("indie", "rnb", "soul", "indie pop", "dream pop"), contra = ENERGIA),
        Regla("manejar", "Para el camino", listOf("manej", "carretera", "viaje", "camino", "coche", "carro", "trafico", "tráfico"),
            TemaRolo.PEDIDO, etiquetas = setOf("rock", "pop", "indie", "rnb", "regional mexicano", "alternative rock", "latin pop", "rock en español"),
            contra = setOf("ambient", "classical")),
        Regla("triste", "Para sentirlo", listOf("trist", "llorar", "ardid", "despecho", "desamor", "mi ex", "extraño", "dolid", "corazon roto", "corazón roto", "bajon", "bajón"),
            TemaRolo.PEDIDO, etiquetas = setOf("ballad", "bolero", "ranchera", "regional mexicano", "bachata", "sad", "emo", "singer-songwriter", "sierreño"),
            contra = setOf("dance", "edm", "house", "reggaetón")),
        Regla("romantico", "Para dedicar", listOf("romant", "románt", "amor", "enamor", "novia", "novio", "cita", "dedicar"),
            TemaRolo.PEDIDO, etiquetas = setOf("romantic", "ballad", "bachata", "rnb", "latin pop", "bolero", "pop", "soul"),
            contra = setOf("metal", "punk", "trap")),
    )

    /** Géneros que se pueden pedir por nombre ("puro corrido", "algo de rock"): palabra → etiquetas. */
    private val GENEROS = listOf(
        listOf("corrido", "tumbado", "belico", "bélico") to setOf("corridos tumbados", "corrido", "regional mexicano", "sierreño", "norteño"),
        listOf("banda", "sinaloense") to setOf("banda", "regional mexicano"),
        listOf("norteñ", "norten") to setOf("norteño", "regional mexicano"),
        listOf("ranchera", "mariachi") to setOf("ranchera", "mariachi", "regional mexicano"),
        listOf("regional") to setOf("regional mexicano", "norteño", "banda", "corrido", "sierreño"),
        listOf("reggaet", "regueton", "perreo", "dembow") to setOf("reggaetón", "dembow", "trap latino"),
        listOf("trap") to setOf("trap", "trap latino"),
        listOf("rap", "hip hop", "hip-hop", "hiphop") to setOf("hip-hop", "trap"),
        listOf("rock") to setOf("rock", "alternative rock", "rock en español", "hard rock"),
        listOf("metal") to setOf("metal", "heavy metal"),
        listOf("k-pop", "kpop") to setOf("k-pop"),
        listOf("pop") to setOf("pop", "latin pop", "indie pop"),
        listOf("indie") to setOf("indie", "indie pop", "indie rock"),
        listOf("cumbia") to setOf("cumbia"),
        listOf("bachata") to setOf("bachata"),
        listOf("salsa") to setOf("salsa"),
        listOf("electr", "edm", "house", "techno") to setOf("electronic", "edm", "house", "techno", "dance"),
        listOf("jazz") to setOf("jazz"),
        listOf("r&b", "rnb", "soul") to setOf("rnb", "soul"),
        listOf("balada") to setOf("ballad", "latin pop"),
    )

    private val ACENTOS = Regex("\\p{Mn}+")
    private val NO_LETRAS = Regex("[^\\p{L}\\p{N}&]+")

    /** Minúsculas, sin acentos y con las palabras separadas por un espacio ([normalTexto] quita los espacios). */
    private fun limpio(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFKD).replace(ACENTOS, "")
        .lowercase().replace(NO_LETRAS, " ").trim()

    /** ¿[t] tiene una palabra que EMPIEZA con [w]? ("rock" sí cae en "rockero"; "rap" no cae en "trapo"). */
    private fun tiene(t: String, w: String): Boolean {
        val l = limpio(w)
        if (l.isBlank()) return false
        return Regex("(^|\\s)" + Regex.escape(l)).containsMatchIn(t)
    }

    private val PIDE_CANCION = Regex(
        "^(?:rolo[,\\s]+)?(?:porfa[,\\s]+|por favor[,\\s]+)?" +
            "(?:p[oó]nme|p[oó]n|poner|p[oó]nla|reproduce|reproducir|t[oó]came|toca|quiero (?:o[ií]r|escuchar)|[eé]chame|av[ií]ntate)\\s+" +
            "(?:la (?:canci[oó]n|rola) (?:de |que se llama )?)?(.+)$",
        RegexOption.IGNORE_CASE,
    )
    /** Quita el saludo y el verbo, sin perder artículos que pueden formar parte del título. */
    fun consulta(texto: String): String {
        val frase = texto.trim().trimEnd('.', '!', '?')
        return limpio((PIDE_CANCION.find(frase)?.groupValues?.get(1) ?: frase)
            .replace(Regex("""[,\s]+(porfa|por favor|please)$""", RegexOption.IGNORE_CASE), ""))
    }

    /** Evita confundir versiones homónimas. Un artista explícito debe coincidir. */
    fun coincidencia(q: String, titulo: String, artista: String): Int {
        if (q.isBlank()) return 0
        val t = limpio(titulo)
        if (t.isEmpty()) return 0
        if (q == t) return 4
        val a = limpio(artista)
        if (a.isNotEmpty() && (q == "$t de $a" || q == "$t $a" || q == "$a $t")) return 5
        val base = limpio(titulo.substringBefore(" (").substringBefore(" [").substringBefore(" - "))
        if (base.isEmpty()) return 0
        if (q == base) return 2
        if (a.isNotEmpty() && (q == "$base de $a" || q == "$base $a" || q == "$a $base")) return 3
        return 0
    }

    private val PEDIDOS_DE_ARTISTA = setOf(
        "algo", "mas", "otra", "una", "musica", "canciones", "las canciones", "las mejores", "lo mejor",
        "un poco", "una cancion", "una rola", "unas rolas", "un rato", "exitos", "los exitos", "una mezcla",
    )

    fun buscaTitulo(texto: String): Boolean = PIDE_CANCION.containsMatchIn(texto.trim())

    /**
     * Entiende el pedido. [artistas]: tus artistas (nombre como los tienes), para "ponme algo de Peso Pluma".
     */
    fun entender(texto: String, artistas: Collection<String>): PedidoRolo {
        val t = limpio(texto)
        // Un artista tuyo nombrado tal cual (de 3 letras o más) gana: es lo más claro que puedes pedir.
        val artista = artistas.filter { it.length >= 3 }
            .sortedByDescending { it.length }
            .firstOrNull { a -> limpio(a).isNotBlank() && (" " + t + " ").contains(" " + limpio(a) + " ") }
        if (artista != null) {
            // Aquí ya falló la búsqueda de pista. No sustituir un título ausente por cualquier tema del artista.
            val q = consulta(texto)
            val sufijo = " de " + limpio(artista)
            if (q.endsWith(sufijo) && q != limpio(artista) && q.removeSuffix(sufijo) !in PEDIDOS_DE_ARTISTA) {
                return PedidoRolo(texto, "otro", "Lo que pediste", TemaRolo.PEDIDO)
            }
            return PedidoRolo(texto, "artista", "Un rato de $artista", TemaRolo.ARTISTA, artista = artista, dicho = artista)
        }
        val genero = GENEROS.firstOrNull { (palabras, _) -> palabras.any { tiene(t, it) } }
        val regla = REGLAS.firstOrNull { r -> r.palabras.any { tiene(t, it) } }
        if (regla != null) {
            // "Algo tranquilo de rock": la regla manda el ánimo y el género se suma a sus etiquetas.
            val extra = genero?.second.orEmpty()
            return PedidoRolo(
                texto, regla.tipo, regla.nombre, regla.tema,
                etiquetas = if (extra.isNotEmpty()) extra else regla.etiquetas,
                contra = regla.contra - extra,
                dicho = genero?.first?.first().orEmpty(),
            )
        }
        if (genero != null) {
            val dicho = when (genero.first.first()) {
                "corrido" -> "corridos"
                "reggaet" -> "reggaetón"
                "norteñ" -> "norteñas"
                "electr" -> "electrónica"
                "balada" -> "baladas"
                else -> genero.first.first()
            }
            return PedidoRolo(texto, "genero", "Puro $dicho", TemaRolo.PEDIDO,
                etiquetas = genero.second, dicho = dicho)
        }
        return PedidoRolo(texto, "otro", "Lo que te late", TemaRolo.PEDIDO)
    }

    /** −1..1: qué tanto encaja un artista (por sus etiquetas) con el pedido. 0 = no se sabe o no dice nada. */
    fun encaje(pedido: PedidoRolo, etiquetasArtista: List<String>): Double {
        if (etiquetasArtista.isEmpty() || (pedido.etiquetas.isEmpty() && pedido.contra.isEmpty())) return 0.0
        fun cae(set: Set<String>) = etiquetasArtista.count { e ->
            e.isNotBlank() && set.any { s -> " $e ".contains(" $s ") || " $s ".contains(" $e ") }
        }
        val si = cae(pedido.etiquetas)
        val no = cae(pedido.contra)
        return ((si - 1.5 * no) / 2.0).coerceIn(-1.0, 1.0)
    }
}
