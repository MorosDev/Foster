package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lo que elegiste en la bienvenida (géneros y artistas). Es SOLO el punto de partida: no se ve ni se edita en ningún
 * lado. Pesa mucho al principio y va perdiendo peso conforme escuchas (ver [cuantasSemillas]); el que
 * manda es lo que de verdad oyes. El algoritmo completo (brincadas, repetidas, olvido) queda pendiente: cuando llegue,
 * lee de aquí.
 */
object GustosArranque {
    private fun prefs(c: Context) = c.getSharedPreferences("gustos_arranque", Context.MODE_PRIVATE)

    fun generos(c: Context): List<String> = prefs(c).getString("generos", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    /** Nombres de los artistas elegidos (en el orden en que los elegiste). */
    fun artistas(c: Context): List<String> = prefs(c).getString("artistas", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    fun guardar(c: Context, generos: List<String>, artistas: List<String>) {
        prefs(c).edit()
            .putString("generos", generos.joinToString("\n"))
            .putString("artistas", artistas.joinToString("\n"))
            .putLong("cuando", System.currentTimeMillis())
            .apply()
    }

    /**
     * Cuántas de las 4 semillas de las recomendaciones salen de aquí según cuánto has escuchado de verdad
     * (completas o 30 s+): sin historial, todas; luego 2, luego 1, y desde 150 escuchas ninguna.
     */
    fun cuantasSemillas(registro: List<Escucha>): Int {
        val reales = registro.count { it.completa || it.escuchadoMs >= 30_000 }
        return when {
            reales < 20 -> 4
            reales < 60 -> 2
            reales < 150 -> 1
            else -> 0
        }
    }

    /** Los artistas de donde salen las semillas: los que elegiste o, si solo elegiste géneros, los de la reserva. */
    fun artistasSemilla(c: Context): List<String> {
        val propios = artistas(c)
        if (propios.isNotEmpty()) return propios
        return ReservaArtistas.para(generos(c), 12).map { it.nombre }
    }

    /** Ya pasó por la bienvenida y eligió algo. */
    fun hay(c: Context): Boolean = artistas(c).isNotEmpty() || generos(c).isNotEmpty()

    /** Memoria de la canción más conocida de cada artista (para no buscarla cada vez). */
    private val cancionDe = java.util.concurrent.ConcurrentHashMap<String, Recomendacion>()

    /**
     * Las semillas de arranque para la radio: de [cuantas] artistas (los mismos todo el día, otros al refrescar), su
     * canción más conocida en YouTube Music.
     */
    suspend fun semillas(c: Context, cuantas: Int, vuelta: Int): List<Song> = withContext(Dispatchers.IO) {
        if (cuantas <= 0) return@withContext emptyList()
        val lista = artistasSemilla(c)
        if (lista.isEmpty()) return@withContext emptyList()
        val azar = java.util.Random(if (vuelta == 0) System.currentTimeMillis() / 86_400_000L else System.currentTimeMillis())
        lista.shuffled(azar).take(cuantas).mapNotNull { nombre ->
            val clave = normalTexto(nombre)
            val r = cancionDe[clave] ?: InnerTube.buscar(nombre, InnerTube.SOLO_CANCIONES, 5)
                ?.firstOrNull { normalTexto(it.artista).contains(clave) || clave.contains(normalTexto(artistaPrincipal(it.artista))) }
                ?.also { cancionDe[clave] = it }
            r?.takeIf { it.ytId != null }?.let { Remotas.registrar(it) }
        }
    }
}

/** Los géneros que se ofrecen en la bienvenida (42). */
val GENEROS_BIENVENIDA = listOf(
    "Rock", "Metal", "Rap", "Hip-hop", "Trap", "Corridos", "Regional mexicano", "Banda", "Norteño", "Cumbia",
    "Reggaetón", "Pop", "Pop latino", "K-pop", "Indie", "Alternativo", "Punk", "Post-punk", "Emo", "Grunge",
    "Shoegaze", "Gótico", "Darkwave", "Electrónica", "House", "Techno", "Synthwave", "Phonk", "Lo-fi", "R&B",
    "Soul", "Funk", "Jazz", "Blues", "Clásica", "Soundtrack", "Ambient", "Folk", "Reggae", "Ska", "Salsa", "Bachata",
)

/** Un artista de la reserva: su nombre y de 1 a 3 géneros. La foto se busca por nombre en YouTube Music. */
data class ArtistaReserva(val nombre: String, val generos: List<String>)

/**
 * La reserva de artistas de la bienvenida (~80). Según los géneros que elijas se muestran los que más coinciden. Solo
 * se baja su foto (por nombre, la misma caché de fotos de artistas del Grimorio).
 */
object ReservaArtistas {
    private fun a(nombre: String, vararg g: String) = ArtistaReserva(nombre, g.toList())

    val todos: List<ArtistaReserva> = listOf(
        // Regional mexicano
        a("Peso Pluma", "Corridos", "Regional mexicano"),
        a("Natanael Cano", "Corridos", "Regional mexicano", "Trap"),
        a("Junior H", "Corridos", "Regional mexicano"),
        a("Fuerza Regida", "Corridos", "Regional mexicano"),
        a("Grupo Frontera", "Norteño", "Regional mexicano", "Cumbia"),
        a("Carin León", "Regional mexicano", "Norteño"),
        a("Banda MS", "Banda", "Regional mexicano"),
        a("Calibre 50", "Banda", "Norteño", "Regional mexicano"),
        a("Los Tigres del Norte", "Norteño", "Regional mexicano"),
        a("Christian Nodal", "Regional mexicano", "Banda"),
        a("Neton Vega", "Corridos", "Regional mexicano"),
        a("Gerardo Ortiz", "Corridos", "Banda"),
        // Cumbia y tropical
        a("Los Ángeles Azules", "Cumbia"),
        a("Celso Piña", "Cumbia"),
        a("Aventura", "Bachata"),
        a("Romeo Santos", "Bachata", "Pop latino"),
        a("Prince Royce", "Bachata", "Pop latino"),
        a("Marc Anthony", "Salsa"),
        a("Héctor Lavoe", "Salsa"),
        a("Grupo Niche", "Salsa"),
        a("Zacarías Ferreira", "Bachata"),
        // Urbano
        a("Bad Bunny", "Reggaetón", "Trap", "Pop latino"),
        a("Feid", "Reggaetón"),
        a("Karol G", "Reggaetón", "Pop latino"),
        a("Rauw Alejandro", "Reggaetón", "Pop latino"),
        a("Daddy Yankee", "Reggaetón"),
        a("Don Omar", "Reggaetón"),
        a("Wisin & Yandel", "Reggaetón"),
        a("Anuel AA", "Trap", "Reggaetón"),
        a("Myke Towers", "Reggaetón", "Trap"),
        a("Duki", "Trap", "Rap"),
        a("Travis Scott", "Trap", "Hip-hop"),
        a("Playboi Carti", "Trap"),
        // Rap y hip-hop
        a("Gera MX", "Rap", "Hip-hop"),
        a("Santa Fe Klan", "Rap", "Hip-hop"),
        a("Canserbero", "Rap", "Hip-hop"),
        a("Kendrick Lamar", "Rap", "Hip-hop"),
        a("Eminem", "Rap", "Hip-hop"),
        a("Cartel de Santa", "Rap", "Hip-hop"),
        a("Kanye West", "Hip-hop", "Rap"),
        // Pop
        a("The Weeknd", "Pop", "R&B", "Synthwave"),
        a("Billie Eilish", "Pop", "Alternativo"),
        a("Dua Lipa", "Pop", "House"),
        a("Lana Del Rey", "Pop", "Indie"),
        a("Shakira", "Pop latino", "Pop"),
        a("Luis Miguel", "Pop latino"),
        a("BTS", "K-pop"),
        a("BLACKPINK", "K-pop"),
        a("Stray Kids", "K-pop"),
        // Rock y alternativo
        a("Caifanes", "Rock", "Alternativo"),
        a("Zoé", "Rock", "Indie", "Alternativo"),
        a("Héroes del Silencio", "Rock", "Gótico"),
        a("Soda Stereo", "Rock", "Post-punk"),
        a("Arctic Monkeys", "Rock", "Indie"),
        a("Radiohead", "Alternativo", "Rock"),
        a("Deftones", "Alternativo", "Metal", "Shoegaze"),
        a("Nirvana", "Grunge", "Rock"),
        a("Pearl Jam", "Grunge", "Rock"),
        a("The Cure", "Post-punk", "Gótico", "Alternativo"),
        a("Joy Division", "Post-punk", "Darkwave"),
        a("My Chemical Romance", "Emo", "Punk", "Rock"),
        a("Green Day", "Punk", "Rock"),
        a("Blink-182", "Punk", "Emo"),
        a("Molchat Doma", "Darkwave", "Post-punk"),
        a("Slowdive", "Shoegaze"),
        a("My Bloody Valentine", "Shoegaze"),
        // Metal
        a("Metallica", "Metal"),
        a("Slipknot", "Metal"),
        a("System of a Down", "Metal", "Alternativo"),
        a("Bring Me The Horizon", "Metal", "Emo"),
        // Indie, R&B, soul
        a("Cuco", "Indie", "Lo-fi"),
        a("Mac DeMarco", "Indie"),
        a("Frank Ocean", "R&B", "Soul"),
        a("SZA", "R&B"),
        a("Daniel Caesar", "R&B", "Soul"),
        a("Amy Winehouse", "Soul", "Jazz"),
        a("Bruno Mars", "Funk", "Pop", "R&B"),
        // Electrónica
        a("Daft Punk", "Electrónica", "House", "Funk"),
        a("Avicii", "Electrónica", "House"),
        a("Fred again..", "House", "Electrónica"),
        a("Charlotte de Witte", "Techno"),
        a("Kavinsky", "Synthwave", "Electrónica"),
        a("Kordhell", "Phonk"),
        a("Nujabes", "Lo-fi", "Hip-hop", "Jazz"),
        a("Brian Eno", "Ambient"),
        // Clásicos, jazz, folk, reggae
        a("Hans Zimmer", "Soundtrack", "Clásica"),
        a("Ludovico Einaudi", "Clásica", "Ambient"),
        a("Chopin", "Clásica"),
        a("Miles Davis", "Jazz"),
        a("B.B. King", "Blues"),
        a("Bob Marley", "Reggae"),
        a("Los Fabulosos Cadillacs", "Ska", "Rock"),
        a("Panteón Rococó", "Ska", "Punk"),
        a("Natalia Lafourcade", "Folk", "Pop latino", "Indie"),
        a("Bon Iver", "Folk", "Indie"),
    )

    /**
     * Unos [cuantos] artistas para los géneros elegidos: primero los que coinciden en más géneros. Sin géneros, una
     * mezcla variada (uno de cada estilo, en orden).
     */
    fun para(generos: Collection<String>, cuantos: Int = 24): List<ArtistaReserva> {
        if (generos.isEmpty()) return todos.distinctBy { it.generos.first() }.take(cuantos)
        val g = generos.toSet()
        return todos.map { it to it.generos.count { x -> x in g } }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<ArtistaReserva, Int>> { it.second }.thenBy { generos.indexOfFirst { x -> x in it.first.generos } })
            .map { it.first }
            .let { coinciden -> if (coinciden.size >= cuantos) coinciden else coinciden + todos.filter { it !in coinciden }.take(cuantos - coinciden.size) }
            .take(cuantos)
    }
}
