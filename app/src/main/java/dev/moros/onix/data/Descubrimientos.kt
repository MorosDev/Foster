package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.util.Calendar

/*
 * Lo que Inicio y Explorar sacan de las mismas filas de recomendaciones (las de [Recomendaciones]):
 * descubrimientos diarios, "Mix para descubrir", recomendadas para Inicio y artistas recomendados.
 * Nada de esto pide cosas nuevas a internet, salvo la foto de los artistas (una vez por artista).
 */

/** Una recomendación con la razón de por qué sale ("Vimos que te gustó X", "Suena como X"). */
data class Descubrimiento(val rec: Recomendacion, val razon: String)

/** Un artista que no tienes y que sale mucho en las radios de lo que escuchas. */
data class ArtistaRecomendado(val nombre: String, val canal: String?, val canciones: List<Recomendacion>)

private fun semillaDelDia(): Long {
    val c = Calendar.getInstance()
    return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR)
}

/** Todas las recomendaciones de las filas, intercaladas (una de cada fila por turno) y sin repetir. */
fun mezclaDeFilas(filas: List<FilaDescubrir>, soloYouTube: Boolean = false): List<Recomendacion> {
    val usadas = filas.filter { !soloYouTube || it.semilla != null }.map { f -> f.canciones.filter { !soloYouTube || it.ytId != null } }
    val salida = LinkedHashMap<String, Recomendacion>()
    val largo = usadas.maxOfOrNull { it.size } ?: 0
    for (i in 0 until largo) usadas.forEach { f -> f.getOrNull(i)?.takeUnless { Gusto.fuera(it.titulo, it.artista) }?.let { salida.putIfAbsent(normalTexto(it.titulo), it) } }
    return salida.values.toList()
}

/**
 * "Para ti, hoy": las mismas todo el día, en el Inicio y en Explorar. Mientras no llegan las de hoy se ven las de ayer, y
 * las de ayer no se repiten hoy si hay de dónde. Lee disco: llamarla fuera del hilo de la pantalla.
 */
fun paraTiHoy(context: android.content.Context, filas: List<FilaDescubrir>, cuantos: Int = 10): List<Descubrimiento> {
    fun DelDia.Guardado.lista() = canciones.mapIndexed { i, r -> Descubrimiento(r, razones.getOrElse(i) { "Para ti" }) }
        .filterNot { Gusto.fuera(it.rec.titulo, it.rec.artista) }
    DelDia.leer(context, "para-ti")?.let { return it.lista() }
    val ayer = DelDia.anterior(context, "para-ti")
    if (filas.isEmpty() || !Recomendaciones.vigentes()) return ayer?.lista() ?: descubrimientosDiarios(filas, cuantos)
    val vistas = ayer?.canciones.orEmpty().map { it.clave }.toSet()
    val todas = descubrimientosDiarios(filas, cuantos * 3).filter { it.rec.ytId != null }
    val hoy = (todas.filterNot { it.rec.clave in vistas } + todas.filter { it.rec.clave in vistas }).take(cuantos)
    if (hoy.size >= minOf(cuantos, 6)) DelDia.guardar(context, "para-ti", hoy.map { it.rec }, hoy.map { it.razon })
    return hoy
}

/** Unas cuantas recomendaciones con su razón, de lo que traen las filas en este momento. */
fun descubrimientosDiarios(filas: List<FilaDescubrir>, cuantos: Int = 8): List<Descubrimiento> {
    val azar = java.util.Random(semillaDelDia())
    val vistas = HashSet<String>()
    // De cada fila de YouTube, sus primeras 4 (las más parecidas a tu canción), revueltas.
    val candidatas = filas.filter { it.semilla != null }.flatMap { f ->
        f.canciones.take(4).mapIndexed { i, c ->
            val razon = when {
                f.delMismo -> "Porque escuchas a ${f.artistaSemilla}"
                i % 2 == 0 -> "Vimos que te gustó «${f.semilla}»"
                else -> "Suena como ${f.artistaSemilla}"
            }
            Descubrimiento(c, razon)
        }
    }.filterNot { Gusto.fuera(it.rec.titulo, it.rec.artista) || Aciertos.enPausa(it.rec.artista) }
        // Orden: el algoritmo (sección Inicio) con un poco de azar del día; sin cálculo todavía, solo azar.
        .let { l -> val pf = Gusto.enMemoria; if (pf == null) l.shuffled(azar) else l.map { it to Gusto.puntuar(pf, it.rec.titulo, it.rec.artista, Gusto.Seccion.INICIO) + azar.nextDouble() * 0.4 }.sortedByDescending { it.second }.map { it.first } }
        .filter { vistas.add(normalTexto(it.rec.titulo)) }
        // Las cartas son grandes: primero las que traen portada de álbum. La miniatura de un video a veces solo
        // existe en chico (se ve borrosa) o trae letras encima que chocan con el título.
        .sortedBy { esMiniaturaDeVideo(it.rec.portada) }
    if (candidatas.isNotEmpty()) return candidatas.take(cuantos)
    // Sin radios (YouTube falló o no hay semillas): lo de Deezer, con el título de su fila como razón.
    return filas.flatMap { f -> f.canciones.take(3).map { Descubrimiento(it, f.titulo) } }
        .filter { vistas.add(normalTexto(it.rec.titulo)) }.take(cuantos)
}

private fun esMiniaturaDeVideo(url: String?) = url == null || url.contains("ytimg.com/")

/** "Mix para descubrir": las recomendaciones de internet juntas, como un mix (se escucha sin descargar). */
fun mixDescubrir(filas: List<FilaDescubrir>?): Mix? {
    val recs = mezclaDeFilas(filas.orEmpty(), soloYouTube = true).take(30)
    if (recs.size < MIN_MIX) return null
    return Mix(MIX_DESCUBRIR, "Mix para descubrir", "Música nueva para ti, de las radios de lo que escuchas", recs.map { Remotas.registrar(it) })
}

const val MIX_DESCUBRIR = "descubrir"

/** Mix con las canciones de un artista recomendado (se abre al tocar su círculo en Inicio). */
fun mixDeArtista(a: ArtistaRecomendado): Mix =
    Mix("rec:${a.nombre}", a.nombre, "Te lo recomendamos por lo que escuchas", a.canciones.filter { it.ytId != null }.map { Remotas.registrar(it) })

/**
 * Artistas que salen en las radios de tus canciones y que no tienes en el celular.
 * Primero los que más se repiten.
 */
fun artistasRecomendados(filas: List<FilaDescubrir>, biblioteca: List<Song>, cuantos: Int = 10): List<ArtistaRecomendado> {
    val tuyos = biblioteca.map { normalTexto(artistaPrincipal(it.artist)) }.toSet()
    return filas.filter { it.semilla != null && !it.delMismo }.flatMap { it.canciones }
        .filter { it.ytId != null && it.artista.isNotBlank() }
        .groupBy { normalTexto(artistaPrincipal(it.artista)) }
        .filterKeys { it.isNotEmpty() && it !in tuyos }
        .values
        .sortedByDescending { it.size }
        .take(cuantos)
        .map { cs -> ArtistaRecomendado(artistaPrincipal(cs.first().artista), cs.firstNotNullOfOrNull { it.canal }, cs.distinctBy { normalTexto(it.titulo) }) }
}

/**
 * Fotos de artistas (la del canal de YouTube). Se pide con yt-dlp una sola vez por canal y se guarda para
 * siempre en `filesDir/artistas.json` (también se recuerda si no tenía foto, para no volver a preguntar).
 */
object FotosDeArtista {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val memoria = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var leido = false
    /** De una en una: yt-dlp en el celular es pesado. */
    private val candado = Mutex()

    // "-2": la v2.3.2 y anteriores pudieron guardar como foto de un artista la imagen de un video (repisa de videos
    // tomada por "Los fans también escuchan"). Se empieza de cero y se borra la vieja.
    private fun archivo(context: Context) = File(context.filesDir, "artistas-2.json")

    private fun leer(context: Context) {
        if (leido) return
        leido = true
        runCatching { File(context.filesDir, "artistas.json").delete() }
        runCatching {
            json.parseToJsonElement(archivo(context).readText()) as JsonObject
        }.getOrNull()?.forEach { (k, v) ->
            val valor = (v as? JsonPrimitive)?.contentOrNull ?: return@forEach
            // Un "" viejo (sin fecha) pudo ser un fallo pasajero guardado para siempre: se vuelve a pedir.
            if (valor.isEmpty()) return@forEach
            // No pisa una foto que ya llegó mientras tanto ([anotar]).
            if (memoria[k].isNullOrEmpty() || memoria[k]!!.startsWith(SIN_FOTO)) memoria[k] = valor
        }
    }

    /** "Este canal no tiene foto" se anota con fecha ("!<ms>") y se vuelve a preguntar a los [REINTENTAR] días. */
    private const val SIN_FOTO = "!"
    private const val REINTENTAR = 3 * 24 * 3_600_000L

    /** null = no se sabe (hay que pedirla); "" = no tiene foto (por ahora); si no, la foto. */
    private fun valor(canal: String): String? {
        val v = memoria[canal] ?: return null
        if (!v.startsWith(SIN_FOTO)) return v
        val cuando = v.removePrefix(SIN_FOTO).toLongOrNull() ?: 0L
        return if (System.currentTimeMillis() - cuando < REINTENTAR) "" else null
    }

    private fun guardar(context: Context) {
        runCatching {
            archivo(context).writeText(JsonObject(memoria.mapValues { JsonPrimitive(it.value) }).toString())
        }
    }

    /** Lo que ya se sabe, al instante (null = no se ha pedido; "" = no tiene foto). */
    fun enMemoria(canal: String): String? = valor(canal)

    /** Foto que ya trajo YouTube Music (página de artista o búsqueda): se anota para no pedirla otra vez. */
    fun anotar(canal: String, url: String?) {
        if (!url.isNullOrBlank() && valor(canal).isNullOrEmpty()) memoria[canal] = url
    }

    suspend fun foto(context: Context, canal: String): String? = withContext(Dispatchers.IO) {
        valor(canal)?.let { return@withContext it.ifEmpty { null } }
        candado.withLock {
            leer(context)
            valor(canal)?.let { return@withLock it.ifEmpty { null } }
            if (!hayInternet(context)) return@withLock null
            // ¿Alguien dijo de verdad "no tiene foto"? (null = falló, "" = respondió sin foto)
            var seguroSinFoto = false
            // Es adorno: va de fondo (en su turno), nunca antes de lo que tú pides.
            val url = YtDlp.deFondo {
                // Primero su página de YouTube Music (InnerTube), luego NewPipe, luego yt-dlp.
                val deYtMusic = InnerTube.fotoDeArtista(canal)
                val deNewPipe = if (deYtMusic.isNullOrEmpty()) NewPipeYt.fotoDeCanal(canal) else null
                seguroSinFoto = deYtMusic == "" || deNewPipe == ""
                deYtMusic?.ifEmpty { null } ?: deNewPipe?.ifEmpty { null } ?: runCatching {
                    val info = YtDlp.leerJson(context, "https://www.youtube.com/channel/$canal", "--flat-playlist" to null, "-I" to "1")
                    val fotos = (info["thumbnails"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                    fotos.firstOrNull { (it["id"] as? JsonPrimitive)?.contentOrNull?.contains("avatar") == true }
                        ?.let { (it["url"] as? JsonPrimitive)?.contentOrNull }
                }.onFailure { android.util.Log.e("Foster", "Sin foto del canal $canal", it) }.getOrNull()
            }
            // Antes, cualquier fallo (YouTube lento, yt-dlp roto) quedaba como "sin foto" PARA SIEMPRE. Ahora: si llegó,
            // se guarda; si alguien respondió que no tiene, se anota con fecha y se reintenta en 3 días; si todo falló,
            // no se anota nada y se vuelve a pedir la próxima vez.
            when {
                url != null -> memoria[canal] = url
                seguroSinFoto -> memoria[canal] = SIN_FOTO + System.currentTimeMillis()
            }
            if (url != null || seguroSinFoto) guardar(context)
            url
        }
    }
}
