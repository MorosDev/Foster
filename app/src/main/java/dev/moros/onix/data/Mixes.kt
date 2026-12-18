package dev.moros.onix.data

import java.util.Calendar

/**
 * Una colección que arma Foster sola con tu música (no se guarda como playlist):
 * Favoritas, Lo tuyo, Mix de un artista, Rescate, la de tu hora.
 */
data class Mix(
    val id: String,
    val nombre: String,
    val descripcion: String,
    val canciones: List<Song>,
) {
    /** Una playlist de mentiras para reusar la portada (mosaico) y la pantalla de playlist. */
    fun comoPlaylist() = Playlist(id = "mix:$id", nombre = nombre, descripcion = descripcion, canciones = canciones.map { it.id })
}

private fun cuenta(e: Escucha) = e.completa || e.escuchadoMs >= 30_000

/**
 * Tu biblioteca más las canciones de internet que has escuchado (sacadas del registro), por ID.
 * Así lo que escuchas sin descargar también entra a más escuchadas, continuar escuchando y mixes.
 */
fun conInternet(registro: List<Escucha>, porId: Map<Long, Song>): Map<Long, Song> {
    // Las que ya descargaste salen como tu archivo, no como la de internet.
    val tuyas = porId.values.map { normalTexto(it.title) + "|" + normalTexto(artistaPrincipal(it.artist)) }.toSet()
    val deInternet = registro.asReversed().mapNotNull { it.comoGuardada() }.distinctBy { it.ytId }
        .filterNot { normalTexto(it.titulo) + "|" + normalTexto(artistaPrincipal(it.artista)) in tuyas }
    if (deInternet.isEmpty()) return porId
    return porId + deInternet.associate { g -> g.id to Remotas.registrar(g) }
}

/** Semilla que cambia una vez al día: los mixes se revuelven a diario, no cada vez que abres la app. */
private fun semillaDelDia(ahora: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = ahora }
    return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR)
}

/** Las canciones que más escuchas (las que sonaron 30 s o completas). Usa [conInternet] para incluir las de internet. */
fun masEscuchadas(registro: List<Escucha>, porId: Map<Long, Song>, cuantas: Int = 20): List<Song> =
    registro.filter(::cuenta).groupingBy { it.id }.eachCount()
        .entries.sortedByDescending { it.value }
        .mapNotNull { porId[it.key] }
        .take(cuantas)

/** Lo último que escuchaste, sin repetir, lo más reciente primero. */
fun recientes(registro: List<Escucha>, porId: Map<Long, Song>, cuantas: Int = 20): List<Song> =
    registro.sortedByDescending { it.inicio }
        .mapNotNull { porId[it.id] }
        .distinctBy { it.id }
        .take(cuantas)

/**
 * Los mixes. Cambian de verdad cada día (no solo el orden): cada uno toma una parte de sus candidatas que rota,
 * y los mixes de artista rotan entre tus 8 artistas más escuchados. [vuelta] > 0 = el usuario deslizó para
 * refrescar: se arma otra combinación sin esperar al día siguiente.
 * Incluyen lo que escuchaste por internet (suena con internet; sin internet se brinca).
 */
fun armarMixes(
    registro: List<Escucha>,
    biblioteca: List<Song>,
    porId: Map<Long, Song>,
    favoritos: Set<Long>,
    ahora: Long = System.currentTimeMillis(),
    vuelta: Int = 0,
    /** Artistas cuyo mix sale siempre (los que sigues como playlist), aunque hoy no les toque. */
    artistasFijos: Set<String> = emptySet(),
    /** Parecidas de internet para completar los que no lleguen a 20 (vacío sin internet). */
    extras: List<Song> = emptyList(),
): List<Mix> {
    val azar = java.util.Random(semillaDelDia(ahora) * 31 + vuelta)
    val todas = conInternet(registro, porId)
    val mixes = mutableListOf<Mix>()
    val conteo = registro.filter(::cuenta).groupingBy { it.id }.eachCount()
    val dia = 24 * 60 * 60 * 1000L
    fun List<Song>.parte(n: Int) = shuffled(azar).take(n)

    // Lo tuyo: favoritas y lo que más escuchas; cada día una parte distinta.
    val lotuyo = (favoritos.mapNotNull { todas[it] } + masEscuchadas(registro, todas, 80)).distinctBy { it.id }
    if (lotuyo.size >= 5) mixes += Mix("lotuyo", "Lo tuyo", "Tus favoritas y lo que más escuchas", lotuyo.parte(30))

    // La de tu hora.
    val franja = franjaDe(ahora)
    val hora = deTuHora(registro, todas, franja)
    if (hora.size >= 5) {
        val nombre = when (franja) {
            Franja.MADRUGADA -> "Madrugada"
            Franja.MANANA -> "Tu mañana"
            Franja.TARDE -> "Tu tarde"
            Franja.NOCHE -> "Tu noche"
        }
        mixes += Mix("hora", nombre, "Lo que sueles escuchar ${franja.nombre}", hora.parte(25))
    }

    // Tu semana: lo que más ha sonado en los últimos 7 días.
    val semana = registro.filter { cuenta(it) && it.inicio >= ahora - 7 * dia }
        .groupingBy { it.id }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { todas[it.key] }
    if (semana.size >= 5) mixes += Mix("semana", "Tu semana", "Lo que más ha sonado estos 7 días", semana.take(40).parte(25))

    // Mix de 3 artistas al azar entre tus 8 más escuchados (con al menos 4 canciones).
    val delRegistro = todas.values.filter { it.esRemota }
    fun deArtista(artista: String) = (biblioteca + delRegistro).filter { artistaPrincipal(it.artist).equals(artista, ignoreCase = true) }
        .distinctBy { normalTexto(it.title) }
    val delDia = topArtistas(registro, biblioteca, 8).shuffled(azar).mapNotNull { artista ->
        val suyas = deArtista(artista)
        if (suyas.size >= 4) artista to suyas else null
    }.take(3)
    val fijos = artistasFijos.filterNot { f -> delDia.any { it.first.equals(f, true) } }.map { it to deArtista(it) }.filter { it.second.isNotEmpty() }
    (delDia + fijos).forEach { (artista, suyas) ->
        mixes += Mix("artista:$artista", "Mix de $artista", "Lo que tienes y escuchas de $artista", suyas.parte(25))
    }

    // Lo que encontraste en internet (escuchado sin descargar).
    if (delRegistro.size >= 3) {
        mixes += Mix("internet", "Encontradas en internet", "Lo que has escuchado sin descargar", delRegistro.parte(30))
    }

    // Recién llegadas: lo que entró a tu celular este mes.
    val nuevas = biblioteca.filter { it.dateAdded * 1000 >= ahora - 30 * dia }.sortedByDescending { it.dateAdded }
    if (nuevas.size >= 5) mixes += Mix("nuevas", "Recién llegadas", "Lo que entró a tu celular este mes", nuevas.take(40).parte(25))

    // Casi sin escuchar: canciones tuyas con 0-2 escuchas.
    val poco = biblioteca.filter { (conteo[it.id] ?: 0) <= 2 }
    if (poco.size >= 8) mixes += Mix("poco", "Casi sin escuchar", "Las tienes, pero apenas les has dado play", poco.parte(25))

    // Rescate: las que tienes olvidadas.
    val rescate = olvidadas(registro, biblioteca, ahora)
    if (rescate.size >= 5) mixes += Mix("rescate", "Rescate", "Las tienes, pero no suenan desde hace mucho", rescate.parte(25))

    // Todo mix va de 20 a 50 canciones: si le faltan, se completa primero con tu música (mismo artista, misma
    // carpeta, luego cualquiera) y después con parecidas de internet. Si ni así llega a 20, ese día no sale.
    val porArtista = biblioteca.groupBy { normalTexto(artistaPrincipal(it.artist)) }
    val porCarpeta = biblioteca.groupBy { it.carpeta }
    val revueltaTuya = biblioteca.shuffled(azar)
    val revueltaInternet = extras.shuffled(azar)
    return mixes.mapNotNull { m ->
        val lista = LinkedHashMap<String, Song>()
        // "No me interesa" y lo que siempre brincas no entran a los mixes.
        fun agregar(s: Song) { if (lista.size < MAX_MIX && !Gusto.fuera(s.title, s.artist)) lista.putIfAbsent(normalTexto(s.title) + "|" + normalTexto(artistaPrincipal(s.artist)), s) }
        m.canciones.forEach(::agregar)
        if (lista.size < MIN_MIX) {
            val propias = lista.values.toList()
            propias.flatMap { porArtista[normalTexto(artistaPrincipal(it.artist))].orEmpty() }.shuffled(azar).forEach { if (lista.size < MIN_MIX) agregar(it) }
            propias.flatMap { porCarpeta[it.carpeta].orEmpty() }.shuffled(azar).forEach { if (lista.size < MIN_MIX) agregar(it) }
            revueltaTuya.forEach { if (lista.size < MIN_MIX) agregar(it) }
            revueltaInternet.forEach { if (lista.size < MIN_MIX) agregar(it) }
        }
        if (lista.size < MIN_MIX) null
        else m.copy(canciones = if (lista.size > m.canciones.size) lista.values.toList().shuffled(azar) else lista.values.toList())
    }
}

/** Lo que se presenta como playlist o mix va de [MIN_MIX] a [MAX_MIX] canciones (menos no es una playlist). */
const val MIN_MIX = 20
const val MAX_MIX = 50

/** Favoritas como colección (para los accesos rápidos de Inicio). */
fun mixFavoritas(favoritos: Set<Long>, biblioteca: List<Song>): Mix? =
    biblioteca.filter { it.id in favoritos }.takeIf { it.isNotEmpty() }
        ?.let { Mix("favoritas", "Favoritas", "Tus canciones con corazón", it) }
