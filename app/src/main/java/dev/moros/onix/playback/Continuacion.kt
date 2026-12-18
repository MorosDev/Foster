package dev.moros.onix.playback

import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import dev.moros.onix.data.Aciertos
import dev.moros.onix.data.AlTerminar
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.MusicLibrary
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.hayInternet
import dev.moros.onix.data.normalTexto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * "Al terminar la cola": seguir con parecidas, repetir o detener.
 *
 * Con "seguir", cuando a la cola le queda 1 canción o menos, se agregan ~10 más (sin tocar ninguna playlist):
 * - Con internet: la radio de YouTube Music de la última canción (se escuchan sin descargar; si ya tienes la
 *   canción, suena tu archivo).
 * - Sin internet, o si YouTube falla: de tu propia música, priorizando lo parecido (mismo artista, lo que sueles
 *   escuchar junto, misma carpeta) y lo que menos has escuchado.
 * En los dos casos se evita lo que ya está en la cola, lo que ya agregó antes y lo que escuchaste en las últimas
 * 48 horas, para que no sea lo mismo en bucle. Lo agregado lleva una marca ([MARCA]) para que la cola lo
 * muestre aparte ("Sigue · parecidas a …").
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class Continuacion(
    private val context: Context,
    private val motor: () -> ExoPlayer,
    private val scope: CoroutineScope,
) {
    private val player get() = motor()

    companion object {
        /** En los extras del MediaMetadata: título de la canción de la que salieron las parecidas. */
        const val MARCA = "onix_parecidas_a"
        private const val CUANTAS = 10
        private const val HORAS_SIN_REPETIR = 48
    }

    var modo: AlTerminar = AlTerminar.SEGUIR
        set(valor) {
            field = valor
            player.repeatMode = when (valor) {
                AlTerminar.REPETIR -> Player.REPEAT_MODE_ALL
                AlTerminar.REPETIR_UNA -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            // Si la cola ya se acabó (p. ej. terminó una página del Grimorio) no se reanuda sola al cambiar el modo.
            if (player.playbackState != Player.STATE_ENDED) revisar()
        }

    private var buscando = false
    private var inicioDeSesion: Any? = null
    /** Artistas de lo que Foster agregó y brincaste en esta racha (al corregir, no se vuelve a ellos). */
    private val artistasBrincados = mutableSetOf<String>()
    /** Modo seguro (2.ª corrección): solo tu música hasta esta hora; luego se vuelve a intentar con internet. */
    private var seguraHasta = 0L
    /** Lo que ya se agregó en esta sesión (mediaIds), para no repetirlo aunque lo hayas quitado de la cola. */
    private val yaAgregadas = mutableSetOf<String>()
    private var biblioteca: List<Song> = emptyList()
    private var bibliotecaLeida = 0L

    /** Cuántas canciones quedan después de la actual, en el orden real (respeta el aleatorio). */
    private fun restantes(): Int {
        val t = player.currentTimeline
        if (t.isEmpty) return 0
        var n = 0
        var i = player.currentMediaItemIndex
        while (n < 5) {
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET) break
            n++
        }
        return n
    }

    /** La última canción en el orden en que van a sonar (de ella salen las parecidas). */
    private fun ultima(): MediaItem? {
        val t = player.currentTimeline
        if (t.isEmpty) return null
        val i = t.getLastWindowIndex(player.shuffleModeEnabled)
        return if (i == C.INDEX_UNSET) null else player.getMediaItemAt(i)
    }

    /** Un reemplazo de cola crea ventanas nuevas incluso si vuelve a incluir la misma canción. */
    private fun primeraVentana(): Any? {
        val t = player.currentTimeline
        return if (t.isEmpty) null else t.getWindow(0, Timeline.Window()).uid
    }

    private fun buscarEnColaActual(buscar: suspend (vigente: () -> Boolean) -> Unit) {
        val primera = primeraVentana() ?: return
        buscando = true
        scope.launch {
            val vigente = { primera == primeraVentana() && modo == AlTerminar.SEGUIR && !Dj.activo }
            try {
                if (vigente()) buscar(vigente)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Foster", "No se pudo continuar la cola", e)
            } finally {
                buscando = false
                if (primera != primeraVentana() && kotlinx.coroutines.currentCoroutineContext().isActive) revisar()
            }
        }
    }

    /** Se llama en cada cambio de canción, de cola o cuando se acaba todo. */
    fun revisar() {
        if (modo != AlTerminar.SEGUIR || buscando || player.mediaItemCount == 0) return
        // Con Rolo prendido, él arma lo que sigue.
        if (Dj.activo) return
        // Solo si de verdad estás escuchando (no al abrir la app con la cola guardada en pausa).
        val termino = player.playbackState == Player.STATE_ENDED
        if (!player.playWhenReady && !termino) return
        if (restantes() > 1) return
        val inicio = primeraVentana()
        if (inicio != inicioDeSesion) {
            inicioDeSesion = inicio
            yaAgregadas.clear()
            artistasBrincados.clear()
            seguraHasta = 0L
            Aciertos.Radio.racha = 0
        }
        val segura = System.currentTimeMillis() < seguraHasta
        if (!segura && Aciertos.Radio.segura) Aciertos.Radio.segura = false
        // En modo seguro se sigue desde lo último que sí escuchaste (no desde lo que Foster puso y brincaste).
        val semilla = (if (segura) ancla() else null) ?: ultima() ?: return
        // Una radio en vivo no se acaba: no se le agregan canciones detrás.
        if (dev.moros.onix.data.Radios.esRadio(semilla.mediaId)) return
        val ultimaInicial = ultima()?.mediaId
        buscarEnColaActual { vigente ->
            val nuevas = parecidas(semilla, artistasBrincados.toSet(), soloTuya = segura)
            if (vigente() && nuevas.isNotEmpty() && ultima()?.mediaId == ultimaInicial && restantes() <= 1) {
                agregar(nuevas, semilla.mediaMetadata.title?.toString().orEmpty(), reanudar = player.playbackState == Player.STATE_ENDED)
            }
        }
    }

    /**
     * Sin internet y sin nada más que pueda sonar en la cola: agrega de tu música (parecidas a la actual) y sigue.
     * Solo con "al terminar: seguir". true = se está buscando.
     */
    fun rescatarSinRed(): Boolean {
        if (modo != AlTerminar.SEGUIR || buscando || Dj.activo) return false
        val semilla = player.currentMediaItem ?: return false
        buscarEnColaActual { vigente ->
            val nuevas = parecidas(semilla)
            if (vigente() && player.currentMediaItem?.mediaId == semilla.mediaId && nuevas.isNotEmpty()) {
                agregar(nuevas, semilla.mediaMetadata.title?.toString().orEmpty(), reanudar = true)
            }
        }
        return true
    }

    /**
     * Lo llama el servicio al terminar cada canción (también si sonó menos de 5 s, que no llega al registro). Aprender del
     * error (OIMA §14): si brincas 3 seguidas de las que puso Foster, quita las que faltan y pone otras desde lo último
     * que sí escuchaste, sin los artistas que brincaste; si brincas otras 3, pasa un rato a solo tu música.
     */
    fun alTerminar(item: MediaItem, escuchadoMs: Long, completa: Boolean, fin: String) {
        val deOnix = item.mediaMetadata.extras?.getString(MARCA) != null
        if (completa || escuchadoMs >= dev.moros.onix.data.Gusto.BRINCADA_MS) {
            Aciertos.Radio.racha = 0
            artistasBrincados.clear()
            return
        }
        if (!deOnix || fin != "salto" || escuchadoMs < 1_000 || modo != AlTerminar.SEGUIR) return
        Aciertos.Radio.racha++
        artistasBrincados += normalTexto(artistaPrincipal(item.mediaMetadata.artist?.toString().orEmpty()))
        when (Aciertos.Radio.racha) {
            3 -> corregir(segura = false)
            6 -> corregir(segura = true)
        }
    }

    /** Lo último de la cola, antes de la actual (o la actual), que NO puso Foster: lo que tú elegiste. */
    private fun ancla(): MediaItem? {
        val t = player.currentTimeline
        if (t.isEmpty) return null
        var i = player.currentMediaItemIndex
        var vueltas = 0
        while (i != C.INDEX_UNSET && vueltas < 500) {
            val item = player.getMediaItemAt(i)
            if (item.mediaMetadata.extras?.getString(MARCA) == null && !dev.moros.onix.data.Radios.esRadio(item.mediaId)) return item
            i = t.getPreviousWindowIndex(i, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            vueltas++
        }
        return null
    }

    /** Las que puso Foster y aún no suenan (después de la actual, en el orden real). */
    private fun deOnixPendientes(): List<Int> {
        val t = player.currentTimeline
        if (t.isEmpty) return emptyList()
        val salida = mutableListOf<Int>()
        var i = player.currentMediaItemIndex
        while (salida.size < 500) {
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET) break
            if (player.getMediaItemAt(i).mediaMetadata.extras?.getString(MARCA) != null) salida += i
        }
        return salida
    }

    private fun corregir(segura: Boolean) {
        if (buscando) return
        val ancla = ancla() ?: player.currentMediaItem ?: return
        if (segura) {
            seguraHasta = System.currentTimeMillis() + 45 * 60_000L
            Aciertos.Radio.segura = true
        }
        Aciertos.Radio.correcciones++
        buscarEnColaActual { vigente ->
            val nuevas = parecidas(ancla, artistasBrincados.toSet(), soloTuya = segura)
            if (nuevas.isEmpty() || !vigente()) return@buscarEnColaActual
            // Se cuentan de nuevo aquí: mientras se buscaba, la cola pudo avanzar.
            deOnixPendientes().sortedDescending().forEach { i ->
                if (i < player.mediaItemCount && i != player.currentMediaItemIndex) player.removeMediaItem(i)
            }
            val titulo = ancla.mediaMetadata.title?.toString().orEmpty()
            agregar(nuevas, titulo, reanudar = player.playbackState == Player.STATE_ENDED)
            Aciertos.Radio.ultimaCorreccion = if (segura) "a tu música" else "desde «$titulo»"
        }
    }

    private fun agregar(canciones: List<Song>, parecidasA: String, reanudar: Boolean) {
        Aciertos.anotar(context, Aciertos.RADIO, canciones.map { it.title to it.artist }, deRadio = true)
        val antes = player.mediaItemCount
        val items = canciones.map { s ->
            val base = s.toMediaItem()
            base.buildUpon()
                .setMediaMetadata(base.mediaMetadata.buildUpon().setExtras(Bundle().apply { putString(MARCA, parecidasA) }).build())
                .build()
        }
        yaAgregadas += items.map { it.mediaId }
        // En aleatorio, lo nuevo va al final del orden (si no, se revolvería con lo ya escuchado).
        val ordenPrevio = if (player.shuffleModeEnabled) ordenActual() else null
        player.addMediaItems(items)
        if (ordenPrevio != null && ordenPrevio.size == antes) {
            val orden = (ordenPrevio + (antes until player.mediaItemCount)).toIntArray()
            player.setShuffleOrder(DefaultShuffleOrder(orden, System.currentTimeMillis()))
        }
        if (reanudar) {
            player.seekToDefaultPosition(antes)
            player.prepare()
            player.play()
        }
    }

    private fun ordenActual(): List<Int> {
        val t = player.currentTimeline
        val orden = mutableListOf<Int>()
        var i = t.getFirstWindowIndex(true)
        while (i != C.INDEX_UNSET && orden.size <= player.mediaItemCount) {
            orden += i
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
        }
        return orden
    }

    /** [evitar]: artistas (normalizados) que no se ponen. [soloTuya]: sin internet aunque haya (modo seguro). */
    private suspend fun parecidas(semilla: MediaItem, evitar: Set<String> = emptySet(), soloTuya: Boolean = false): List<Song> {
        val sinEvitar = { l: List<Song> -> if (evitar.isEmpty()) l else l.filter { normalTexto(artistaPrincipal(it.artist)) !in evitar } }
        if (System.currentTimeMillis() - bibliotecaLeida > 10 * 60_000L || biblioteca.isEmpty()) {
            biblioteca = MusicLibrary.load(context)
            bibliotecaLeida = System.currentTimeMillis()
        }
        val enCola = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        val idsEnCola = enCola.map { it.mediaId }.toSet() + yaAgregadas
        val titulosEnCola = enCola.map { normalTexto(it.mediaMetadata.title?.toString().orEmpty()) }.toSet()
        val registro = PlayLog(context).all()
        val desde = System.currentTimeMillis() - HORAS_SIN_REPETIR * 60 * 60 * 1000L
        val recientes = registro.filter { it.inicio >= desde }.map { it.id }.toSet()

        if (!soloTuya && hayInternet(context)) {
            val deInternet = runCatching { deYouTube(semilla, idsEnCola, titulosEnCola, recientes) }.getOrDefault(emptyList())
                .let(sinEvitar).let(::conGusto)
            if (deInternet.isNotEmpty()) return deInternet
        }
        return conGusto(sinEvitar(deTuMusica(semilla, registro, idsEnCola, recientes)))
    }

    /**
     * El algoritmo en la radio: fuera lo que no te interesa o siempre brincas, y lo que ya oíste de más hoy
     * (saturación) va al final. El orden de la radio se respeta (es lo que la hace coherente).
     */
    private fun conGusto(canciones: List<Song>): List<Song> {
        val perfil = dev.moros.onix.data.Gusto.enMemoria ?: return canciones
        val buenas = canciones.filterNot { perfil.noTeGusta(it.title, it.artist) }
        // Al final: lo que ya oíste de más hoy y los artistas nuevos que brincaste hace poco (en pausa).
        val (cansadas, frescas) = buenas.partition {
            (perfil.de(it.title, it.artist)?.saturacion ?: 0.0) >= 2.0 || Aciertos.enPausa(it.artist)
        }
        return frescas + cansadas
    }

    private suspend fun deYouTube(semilla: MediaItem, idsEnCola: Set<String>, titulosEnCola: Set<String>, recientes: Set<Long>): List<Song> {
        val titulo = semilla.mediaMetadata.title?.toString().orEmpty()
        val artista = semilla.mediaMetadata.artist?.toString().orEmpty()
        val ytId = if (semilla.mediaId.startsWith(Remotas.PREFIJO) && !Remotas.esSoundCloud(semilla.mediaId.removePrefix(Remotas.PREFIJO))) {
            semilla.mediaId.removePrefix(Remotas.PREFIJO)
        } else {
            YouTubeMusica.buscarId(context, "$titulo ${artistaPrincipal(artista)}")
        } ?: return emptyList()
        // Si ya tienes la canción, suena tu archivo (sin gastar datos).
        val tuyas = biblioteca.associateBy { normalTexto(it.title) + "|" + normalTexto(artistaPrincipal(it.artist)) }
        // La radio + algo de "Relacionado" de YouTube Music (más variedad: no todo sale en la radio), intercalado.
        val radio = YouTubeMusica.radio(context, ytId)
        val relacionadas = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.moros.onix.data.InnerTube.relacionadas(ytId) }.orEmpty()
        val mezcla = buildList {
            val r = radio.iterator()
            val x = relacionadas.iterator()
            while (r.hasNext() || x.hasNext()) {
                repeat(2) { if (r.hasNext()) add(r.next()) }
                if (x.hasNext()) add(x.next())
            }
        }
        return mezcla
            // Tampoco lo que escuchaste por internet en las últimas 48 h.
            .filter { it.ytId != ytId && normalTexto(it.titulo) !in titulosEnCola && it.ytId?.let { y -> Remotas.idDe(y) } !in recientes }
            .distinctBy { normalTexto(it.titulo) }
            .mapNotNull { rec ->
                val propia = tuyas[normalTexto(rec.titulo) + "|" + normalTexto(artistaPrincipal(rec.artista))]
                val song = propia ?: Remotas.registrar(rec)
                song.takeIf { Remotas.mediaIdDe(it) !in idsEnCola }
            }
            .take(CUANTAS)
    }

    private fun deTuMusica(semilla: MediaItem, registro: List<Escucha>, idsEnCola: Set<String>, recientes: Set<Long>): List<Song> {
        val idSemilla = semilla.mediaId.toLongOrNull()
        val artista = normalTexto(artistaPrincipal(semilla.mediaMetadata.artist?.toString().orEmpty()))
        val carpeta = biblioteca.firstOrNull { it.id == idSemilla }?.carpeta
        val veces = registro.groupingBy { it.id }.eachCount()
        // Lo que sueles escuchar cerca de la semilla (hasta 30 min después de ponerla).
        val juntas = if (idSemilla == null) emptySet() else {
            val momentos = registro.filter { it.id == idSemilla }.map { it.inicio }
            registro.filter { e -> momentos.any { e.inicio in it..(it + 30 * 60_000L) } }.map { it.id }.toSet()
        }
        val candidatas = biblioteca.filter { it.id.toString() !in idsEnCola && it.id !in recientes && it.id != idSemilla }
            .ifEmpty { biblioteca.filter { it.id.toString() !in idsEnCola && it.id != idSemilla } }
        // Una semilla de internet carece de carpeta local. Si falla su radio, solo ofrece
        // archivos del mismo artista: el número de escuchas por sí solo no indica parecido.
        val relacionadas = if (semilla.mediaId.startsWith(Remotas.PREFIJO)) {
            candidatas.filter { artista.isNotBlank() && normalTexto(artistaPrincipal(it.artist)) == artista }
        } else candidatas
        val azar = java.util.Random()
        return relacionadas.map { s ->
            var puntos = azar.nextDouble() * 1.5
            if (artista.isNotEmpty() && normalTexto(artistaPrincipal(s.artist)) == artista) puntos += 3
            if (s.id in juntas) puntos += 2
            if (carpeta != null && s.carpeta == carpeta) puntos += 1
            puntos += 2.0 / (1 + (veces[s.id] ?: 0))
            s to puntos
        }.sortedByDescending { it.second }.take(CUANTAS).map { it.first }
    }
}
