package dev.moros.onix.playback

import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.moros.onix.data.ContextoEscucha
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.EtiquetasMb
import dev.moros.onix.data.FrasesRolo
import dev.moros.onix.data.Gusto
import dev.moros.onix.data.LibraryPrefs
import dev.moros.onix.data.MusicLibrary
import dev.moros.onix.data.PedidoRolo
import dev.moros.onix.data.PedidosRolo
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.TemaRolo
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.franjaDe
import dev.moros.onix.data.normalTexto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ln

/** DJ local. Arma bloques con tu biblioteca, gustos, favoritos e historial de reproducción. */
object Dj {
    const val NOMBRE = "Rolo"
    /** En los extras del MediaMetadata: el id del bloque y su nombre (la cola los agrupa). */
    const val MARCA = "onix_dj_bloque"
    const val NOMBRE_BLOQUE = "onix_dj_nombre"

    /** Lo que se queda la frase completa antes de dejarle la pantalla a la portada (ms). */
    private const val ESPERA_AL_ACABAR = 2_400L

    enum class Fuente { INICIO, EXPLORAR, BIBLIOTECA }

    data class Bloque(
        val id: String,
        val nombre: String,
        val tema: TemaRolo,
        val canciones: List<Song>,
        /** Lo que dice Rolo cuando empieza este bloque. */
        val frase: String,
        /** Lo armó por algo que le pediste. */
        val pedido: Boolean = false,
    )

    /**
     * Lo que dice Rolo. Sin voz, se "dice" palabra por palabra a ritmo de habla ([inicios]: cuándo se enciende cada
     * palabra, en ms desde [cuando]); al acabar se queda [ESPERA_AL_ACABAR] y se va sola. Todas las vistas (grande,
     * mini, aviso de arriba) leen el mismo reloj, así van parejas.
     */
    data class Habla(
        val texto: String,
        val bloque: String?,
        val tema: TemaRolo? = null,
        val cuando: Long = System.currentTimeMillis(),
        /** La voz. Con ella, las palabras se reparten en lo que dura el audio ([vozMs]). */
        val voz: java.io.File? = null,
        val vozMs: Long = 0L,
    ) {
        val palabras: List<String> = texto.split(' ').filter { it.isNotBlank() }
        val inicios: LongArray
        /** Desde [cuando] hasta que se va (ms). */
        val dura: Long

        init {
            var t = 150L
            inicios = LongArray(palabras.size) { i ->
                val p = palabras[i]
                val inicio = t
                t += 200L + 22L * p.length + when (p.last()) {
                    '.', '?', '!', '…' -> 320L
                    ',', ';', ':' -> 160L
                    else -> 0L
                }
                inicio
            }
            // Con voz: el mismo ritmo, estirado o encogido a lo que dura el audio. [cuando] = el instante en que la voz
            // EMPIEZA a sonar (contar desde la pausa adelanta el texto). Las voces traen un
            // poco de silencio al final: las palabras se reparten en el 90 % del audio.
            if (vozMs > 0 && t > 0) {
                val k = vozMs * 0.9 / t
                for (i in inicios.indices) inicios[i] = (inicios[i] * k).toLong()
                t = vozMs
            }
            dura = t + ESPERA_AL_ACABAR
        }

        /** Cuántas palabras lleva dichas a los [ms] de empezar. */
        fun dichasEn(ms: Long): Int = inicios.count { it <= ms }
        /** Cuándo termina de decir la última palabra (ms desde [cuando]). */
        val alAcabar: Long get() = dura - ESPERA_AL_ACABAR
        fun vigente(ahora: Long = System.currentTimeMillis()) = ahora - cuando < dura
    }

    data class Mensaje(val deRolo: Boolean, val texto: String)

    /** ¿Está prendido? */
    var activo by mutableStateOf(false)
        internal set
    var fuente by mutableStateOf(Fuente.INICIO)
        internal set
    /** Armando el primer bloque (la carta muestra "Preparando…"). */
    var preparando by mutableStateOf(false)
        internal set
    /** Lo que está diciendo ahorita. null = no está hablando. */
    var habla by mutableStateOf<Habla?>(null)
        private set
    /** "Callar": ya no habla hasta que lo vuelvas a prender o le quites lo callado. */
    var callado by mutableStateOf(false)
        internal set
    /** El bloque de la que suena y en qué lugar va (1-based, de cuántas). */
    var bloqueActual by mutableStateOf<Bloque?>(null)
        internal set
    var posicion by mutableStateOf<Pair<Int, Int>?>(null)
        internal set
    /** El nombre del bloque que suena. */
    val bloqueSonando: String? get() = bloqueActual?.nombre

    // ── "Pídele algo" ──
    var pedirAbierto by mutableStateOf(false)
    val charla = mutableStateListOf<Mensaje>()
    var pensando by mutableStateOf(false)
        internal set
    /** Lo que está haciendo con tu pedido ("Buscando entre tus canciones…"). */
    var paso by mutableStateOf<String?>(null)
        internal set
    /** Hay algo a qué regresar (lo que sonaba antes de tu pedido). */
    var puedeRegresar by mutableStateOf(false)
        internal set

    internal val bloques = ConcurrentHashMap<String, Bloque>()
    /** mediaIds que puso Rolo en esta sesión ("Sonando desde: DJ Rolo"). */
    internal val mediaIds: MutableSet<String> = Collections.synchronizedSet(HashSet())
    @Volatile internal var cabina: CabinaDj? = null
    /** Lo último que dijo (tocar el escenario lo vuelve a decir). */
    private var ultimaHabla: Habla? = null
    private val principal by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    /** ¿La canción que suena es de Rolo? */
    fun suena(mediaId: String?): Boolean = activo && mediaId != null && mediaId in mediaIds

    /** Prende el DJ desde una carta. false = el reproductor aún no está listo. */
    fun prender(fuente: Fuente): Boolean {
        val c = cabina ?: return false
        c.prender(fuente)
        return true
    }

    fun pedir(texto: String) {
        if (texto.isBlank() || pensando) return
        cabina?.pedir(texto.trim())
    }

    /** Vuelve a lo que sonaba antes de tu pedido (cola, canción y segundo). */
    fun regresar() { cabina?.regresar() }

    fun apagar() { cabina?.apagar() }

    fun callar() {
        callado = true
        habla = null
        VozRolo.parar()
    }

    /** Callar ↔ dejarlo hablar otra vez (el botón del reproductor). */
    fun alternarCallar() {
        if (callado) callado = false else callar()
    }

    /** Quita lo que está diciendo, sin callarlo para los siguientes bloques. */
    fun brincar() {
        habla = null
        VozRolo.parar()
    }

    /** Vuelve a decir lo último (tocar el escenario del reproductor). */
    fun otraVez(): Boolean {
        val u = ultimaHabla ?: return false
        val f = u.voz
        if (f == null) { decir(u.copy(cuando = System.currentTimeMillis())); return true }
        cabina?.pausarParaHablar(alInicio = false)
        VozRolo.tocar(f, alEmpezar = { decir(u.copy(cuando = System.currentTimeMillis())) }) { cabina?.seguirTrasHablar() }
        return true
    }

    private val esperas = kotlinx.coroutines.MainScope()
    private var turno = 0

    /**
     * Rolo dice [texto]. Si su voz se pidió ([VozRolo.preparar]) la espera hasta [esperaVoz] ms y la dice con voz; si
     * no llega, solo escrita. Si en lo que espera llega otra frase, esta ya no se dice.
     */
    internal fun hablar(texto: String, bloque: String?, tema: TemaRolo?, esperaVoz: Long = 4_000L) {
        if (texto.isBlank()) return
        val mio = ++turno
        if (!VozRolo.pedida(texto)) {
            cabina?.seguirTrasHablar()
            val h = Habla(texto, bloque, tema)
            ultimaHabla = h
            if (!callado) decir(h)
            return
        }
        esperas.launch {
            val f = VozRolo.esperar(texto, esperaVoz)
            if (mio != turno) { cabina?.seguirTrasHablar(); return@launch }
            val ms = f?.let { VozRolo.duracion(it) } ?: 0L
            if (f != null && ms > 0) {
                val h = Habla(texto, bloque, tema, voz = f, vozMs = ms)
                ultimaHabla = h
                if (callado) { cabina?.seguirTrasHablar(); return@launch }
                // Como un DJ: la música se QUITA mientras habla (no solo baja) y sigue al acabar.
                cabina?.pausarParaHablar(alInicio = true)
                // El texto se empieza a llenar cuando la voz de verdad suena (no antes).
                VozRolo.tocar(f, alEmpezar = { if (ultimaHabla === h) decir(h.copy(cuando = System.currentTimeMillis())) }) {
                    cabina?.seguirTrasHablar()
                }
                return@launch
            }
            // Sin voz a tiempo: solo escrito y la música sigue. Si la voz llega luego, "otra vez" ya la dice con voz.
            cabina?.seguirTrasHablar()
            val h = Habla(texto, bloque, tema)
            ultimaHabla = h
            if (!callado) decir(h)
            val tarde = VozRolo.esperar(texto, 12_000L) ?: return@launch
            val msTarde = VozRolo.duracion(tarde)
            if (msTarde > 0 && ultimaHabla?.texto == texto) ultimaHabla = ultimaHabla?.copy(voz = tarde, vozMs = msTarde)
        }
    }

    private fun decir(h: Habla) {
        habla = h
        principal.postDelayed({ if (habla === h) habla = null }, h.dura)
    }

    internal fun olvidarLoDicho() {
        turno++
        habla = null
        ultimaHabla = null
        VozRolo.parar()
    }
}

/**
 * La parte del DJ que vive en el servicio: arma bloques, los mete a la cola y avisa al cambiar de bloque.
 * El servicio llama [revisar] en cada cambio de la cola, [alCambiar] en cada cambio de canción y [alTerminar]
 * al cerrar cada escucha.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CabinaDj(
    private val context: Context,
    private val motor: () -> ExoPlayer,
    private val scope: CoroutineScope,
) {
    private val player get() = motor()

    private companion object {
        const val MIN_BLOQUE = 12
        const val MAX_BLOQUE = 30
        /** Cuántas canciones de Rolo deben faltar para armar el siguiente bloque (anticipa el siguiente bloque). */
        const val ANTICIPO = 4
        const val HORA = 3_600_000L
        const val DIA = 86_400_000L
    }

    private var armando = false
    private var ronda = 0
    private var ultimoBloque: String? = null
    private var brincadasSeguidas = 0
    /** Lo que sonaba antes de tu pedido ("Regresar") y el bloque del pedido (al salir de él ya no se regresa). */
    private var antes: Foto? = null
    private var pedidoId: String? = null
    /** Claves (título|artista) que ya puso en esta sesión: no se repiten. */
    private val puestas: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private var biblioteca: List<Song> = emptyList()
    private var bibliotecaLeida = 0L

    private val oido = OidoDj(context)

    init { Dj.cabina = this }

    fun liberar() { if (Dj.cabina === this) Dj.cabina = null }

    private class Insumos(
        val biblioteca: List<Song>,
        val registro: List<Escucha>,
        val perfil: Gusto.Perfil?,
        val favoritos: Set<Long>,
        val ahora: Long,
    )

    private suspend fun insumos(): Insumos = withContext(Dispatchers.Default) {
        val ahora = System.currentTimeMillis()
        if (biblioteca.isEmpty() || ahora - bibliotecaLeida > 10 * 60_000L) {
            biblioteca = runCatching { MusicLibrary.load(context) }.getOrDefault(emptyList())
            bibliotecaLeida = ahora
        }
        val registro = runCatching { PlayLog(context).all() }.getOrDefault(emptyList())
        val favoritos = runCatching { LibraryPrefs(context).favorites.first() }.getOrDefault(emptySet())
        if (EtiquetasMb.enMemoria.isEmpty()) runCatching { EtiquetasMb.cargar(context) }
        withContext(Dispatchers.IO) { FichasDj.iniciar(context) }
        Insumos(biblioteca, registro, Gusto.enMemoria, favoritos, ahora)
    }

    // ── Prender, apagar ──

    fun prender(fuente: Dj.Fuente) {
        if (armando) return
        armando = true
        Dj.preparando = true
        Dj.fuente = fuente
        Dj.callado = false
        Dj.olvidarLoDicho()
        olvidarAntes()
        ronda = 0
        brincadasSeguidas = 0
        puestas.clear()
        Dj.bloques.clear()
        Dj.mediaIds.clear()
        scope.launch {
            try {
                val ins = insumos()
                val tema = temaSiguiente(fuente)
                val b = armar(ins, tema, null, saludo = true)
                if (b == null) {
                    android.widget.Toast.makeText(context, "Rolo necesita canciones guardadas en tu celular", android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (VozRolo.pedida(b.frase)) VozRolo.esperar(b.frase, 1_500L)
                ponerDesdeCero(b)
            } catch (e: Exception) {
                android.util.Log.e("Foster", "Rolo no pudo prenderse", e)
            } finally {
                armando = false
                Dj.preparando = false
            }
        }
    }

    /** Rolo toma la cola con [b] (al prenderlo, o un pedido con Rolo apagado). */
    private fun ponerDesdeCero(b: Dj.Bloque) {
        Dj.activo = true
        // Antes de cambiar la cola: así alCambiar no lo dice dos veces.
        ultimoBloque = b.id
        player.shuffleModeEnabled = false
        player.setMediaItems(items(b), 0, 0L)
        player.prepare()
        // Con su voz lista, Rolo habla primero y la música entra cuando acaba (seguirTrasHablar).
        if (!Dj.callado && VozRolo.lista(b.frase)) {
            player.pause()
            pausadoPorRolo = true
        } else player.play()
        Dj.bloqueActual = b
        Dj.posicion = 1 to b.canciones.size
        // Al prenderlo la música ya arrancó: la voz se espera un poco más (la del primer bloque se pide al momento).
        Dj.hablar(b.frase, b.nombre, b.tema, esperaVoz = 6_000L)
        ponerContexto()
    }

    /** Rolo pausó para hablar: al acabar su voz, la música sigue. */
    private var pausadoPorRolo = false

    /** Quita la música para que hable Rolo (como un DJ entre canciones). [alInicio]: la canción vuelve a 0. */
    internal fun pausarParaHablar(alInicio: Boolean) {
        if (player.mediaItemCount == 0) return
        if (player.playWhenReady) {
            Pausas.siguiente = "Rolo está hablando"
            player.pause()
            pausadoPorRolo = true
        }
        if (alInicio && player.currentPosition in 1..15_000) player.seekTo(player.currentMediaItemIndex, 0L)
    }

    internal fun seguirTrasHablar() {
        if (!pausadoPorRolo) return
        pausadoPorRolo = false
        if (player.mediaItemCount > 0) player.play()
    }

    fun apagar() {
        Dj.activo = false
        Dj.bloqueActual = null
        Dj.posicion = null
        Dj.olvidarLoDicho()
        Dj.pensando = false
        Dj.paso = null
        olvidarAntes()
        ultimoBloque = null
    }

    // ── La cola ──

    private fun bloqueDe(item: MediaItem?): String? = item?.mediaMetadata?.extras?.getString(Dj.MARCA)

    /** Las de Rolo que aún no suenan (después de la actual, en el orden real). */
    private fun pendientes(): List<Int> {
        val t = player.currentTimeline
        if (t.isEmpty) return emptyList()
        val salida = mutableListOf<Int>()
        var i = player.currentMediaItemIndex
        while (salida.size < 500) {
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET) break
            if (bloqueDe(player.getMediaItemAt(i)) != null) salida += i
        }
        return salida
    }

    private fun items(b: Dj.Bloque): List<MediaItem> {
        Dj.bloques[b.id] = b
        return b.canciones.map { s ->
            val base = s.toMediaItem()
            base.buildUpon()
                .setMediaMetadata(
                    base.mediaMetadata.buildUpon()
                        .setExtras(Bundle().apply { putString(Dj.MARCA, b.id); putString(Dj.NOMBRE_BLOQUE, b.nombre) })
                        .build(),
                )
                .build()
        }.also { lista -> Dj.mediaIds.addAll(lista.map { it.mediaId }) }
    }

    /** Para el algoritmo: lo que puso Rolo cuenta como sugerido ("dj"), no como elegido por ti. */
    private fun ponerContexto() {
        val ids = Dj.bloques.values.flatMap { b -> b.canciones.map { it.id } }
        ContextoEscucha.poner("dj", ids, null)
    }

    /** En cada cambio de la cola: si quedan 2 o menos de Rolo, arma el siguiente bloque. */
    fun revisar() {
        if (!Dj.activo || Dj.pensando || armando || player.mediaItemCount == 0) return
        val pend = pendientes()
        // Suena algo que no puso Rolo y ya no queda nada suyo adelante (pusiste otra cosa): se apaga solo.
        if (bloqueDe(player.currentMediaItem) == null && pend.isEmpty()) {
            apagar()
            return
        }
        val termino = player.playbackState == Player.STATE_ENDED
        if (!player.playWhenReady && !termino) return
        if (pend.size > ANTICIPO) return
        armando = true
        scope.launch {
            try {
                val ins = insumos()
                val b = armar(ins, temaSiguiente(Dj.fuente), null, conCalma = true) ?: return@launch
                if (!Dj.activo || Dj.pensando) return@launch
                val antes = player.mediaItemCount
                player.addMediaItems(items(b))
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekToDefaultPosition(antes)
                    player.prepare()
                    player.play()
                }
                ponerContexto()
            } catch (e: Exception) {
                android.util.Log.e("Foster", "Rolo no pudo armar el siguiente bloque", e)
            } finally {
                armando = false
            }
        }
    }

    /** En cada cambio de canción: el bloque y el lugar de la que suena; si empieza otro bloque, Rolo habla. */
    fun alCambiar(item: MediaItem?) {
        if (!Dj.activo) return
        val id = bloqueDe(item)
        val b = id?.let { Dj.bloques[it] }
        Dj.bloqueActual = b
        Dj.posicion = b?.let { bl ->
            bl.canciones.indexOfFirst { Remotas.mediaIdDe(it) == item?.mediaId }.takeIf { it >= 0 }?.let { (it + 1) to bl.canciones.size }
        }
        // Ya salió del pedido: "Regresar" ya no tiene sentido.
        if (pedidoId != null && id != pedidoId) olvidarAntes()
        if (id == null || b == null || id == ultimoBloque) return
        ultimoBloque = id
        Dj.hablar(b.frase, b.nombre, b.tema)
    }

    /**
     * Al cerrar cada escucha: si brincas 3 seguidas de Rolo, cambia lo que falta del bloque por lo tuyo de siempre
     * (y lo dice). Escuchar una completa (o 30 s) reinicia la cuenta.
     */
    fun alTerminar(item: MediaItem, escuchadoMs: Long, completa: Boolean, fin: String) {
        if (!Dj.activo || bloqueDe(item) == null) return
        if (completa || escuchadoMs >= Gusto.BRINCADA_MS) {
            brincadasSeguidas = 0
            return
        }
        if (fin != "salto" || escuchadoMs < 1_000) return
        brincadasSeguidas++
        if (brincadasSeguidas < 3 || armando) return
        brincadasSeguidas = 0
        armando = true
        scope.launch {
            try {
                val ins = insumos()
                val b = armar(ins, TemaRolo.LO_TUYO, null, frase = FrasesRolo.correccion(context)) ?: return@launch
                if (!Dj.activo || Dj.pensando) return@launch
                reemplazarPendientes(b, ya = false)
            } catch (e: Exception) {
                android.util.Log.e("Foster", "Rolo no pudo corregir", e)
            } finally {
                armando = false
            }
        }
    }

    /** Quita lo que falta de Rolo y pone [b] justo después de la actual ([ya] = brinca a él). */
    private fun reemplazarPendientes(b: Dj.Bloque, ya: Boolean) {
        val actual = player.currentMediaItemIndex
        pendientes().sortedDescending().forEach { i -> if (i != actual && i < player.mediaItemCount) player.removeMediaItem(i) }
        val pos = (player.currentMediaItemIndex + 1).coerceAtMost(player.mediaItemCount)
        player.addMediaItems(pos, items(b))
        if (ya) {
            player.seekToDefaultPosition(pos)
            player.prepare()
            player.play()
        }
        ponerContexto()
    }

    // ── Pedidos ──

    /** Lo que se ve mientras arma tu pedido: cada paso se queda al menos [MINIMO] ms (que se alcance a leer). */
    private class Pasos {
        private companion object { const val MINIMO = 220L }
        private var desde = 0L

        suspend fun ir(texto: String) {
            esperar()
            Dj.paso = texto
            desde = System.currentTimeMillis()
        }

        suspend fun esperar() {
            val falta = MINIMO - (System.currentTimeMillis() - desde)
            if (desde > 0 && falta > 0) kotlinx.coroutines.delay(falta)
        }
    }

    /**
     * Arma lo que pediste mientras sigue sonando lo de antes (enseñando los pasos) y en cuanto termina lo pone y lo dice.
     * Lo que sonaba se guarda para "Regresar".
     */
    fun pedir(texto: String) {
        Dj.charla += Dj.Mensaje(false, texto)
        Dj.pensando = true
        scope.launch {
            val pasos = Pasos()
            try {
                pasos.ir("Revisando tu biblioteca…")
                bibliotecaLeida = 0L
                val ins = insumos()
                val (pedido, primera) = withContext(Dispatchers.Default) {
                    val q = PedidosRolo.consulta(texto)
                    val pista = ins.biblioteca.asSequence().map { song ->
                        song to PedidosRolo.coincidencia(q, song.title, artistaPrincipal(song.artist))
                    }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
                    val solicitud = if (pista != null) {
                        PedidoRolo(texto, "cancion", "Lo que pediste", TemaRolo.PEDIDO, dicho = pista.title)
                    } else {
                        PedidosRolo.entender(texto, ins.biblioteca.map { artistaPrincipal(it.artist) }.distinct())
                    }
                    solicitud to pista
                }
                if (pedido.tipo == "otro") {
                    val respuesta = if (ins.biblioteca.isEmpty()) "Necesito canciones guardadas en tu celular. Revisa también el permiso de música."
                        else if (PedidosRolo.buscaTitulo(texto)) "No encontré esa canción en el celular. Prueba con el título y el artista."
                        else "Prueba con el nombre de una canción, un artista o algo como «para el gym»."
                    Dj.charla += Dj.Mensaje(true, respuesta)
                    return@launch
                }
                val b = armar(ins, pedido.tema, pedido, pasos = pasos, primera = primera)
                if (b != null && VozRolo.pedida(b.frase)) VozRolo.esperar(b.frase, 1_500L)
                pasos.esperar()
                if (b == null) {
                    val respuesta = when {
                        ins.biblioteca.isEmpty() -> "Necesito canciones guardadas en tu celular. Revisa también el permiso de música."
                        pedido.tipo == "genero" -> "No encontré ese género en las etiquetas guardadas. Prueba con un artista."
                        PedidosRolo.pideFavoritas(texto) -> "No encuentro favoritas guardadas en tu celular."
                        else -> FrasesRolo.sinNada(context)
                    }
                    Dj.charla += Dj.Mensaje(true, respuesta)
                    return@launch
                }
                ponerPedido(b)
                Dj.charla += Dj.Mensaje(true, b.frase)
                // Listo: se cierra la hoja y Rolo lo dice en el reproductor (o arriba).
                Dj.pedirAbierto = false
            } catch (e: Exception) {
                android.util.Log.e("Foster", "Rolo no pudo armar el pedido", e)
                Dj.charla += Dj.Mensaje(true, FrasesRolo.sinNada(context))
            } finally {
                Dj.pensando = false
                Dj.paso = null
            }
        }
    }

    private fun ponerPedido(b: Dj.Bloque) {
        // Solo la primera vez: pedir otra cosa encima de un pedido no pisa lo que sonaba al principio.
        if (antes == null && player.mediaItemCount > 0) antes = foto()
        pedidoId = b.id
        Dj.puedeRegresar = antes != null
        if (!Dj.activo || player.mediaItemCount == 0) {
            // Rolo estaba apagado: el pedido lo prende.
            Dj.callado = false
            ponerDesdeCero(b)
            return
        }
        reemplazarPendientes(b, ya = true)
        Dj.bloqueActual = b
        Dj.posicion = 1 to b.canciones.size
        // alCambiar ya lo dijo si la cola brincó; si no, aquí.
        if (ultimoBloque != b.id) {
            ultimoBloque = b.id
            Dj.hablar(b.frase, b.nombre, b.tema)
        }
    }

    /** Todo lo de la cola para volver a ponerlo tal cual. */
    private class Foto(
        val items: List<MediaItem>,
        val indice: Int,
        val posicionMs: Long,
        val aleatorio: Boolean,
        val orden: IntArray?,
        val sonaba: Boolean,
        val rolo: Boolean,
        val ultimoBloque: String?,
        val contexto: ContextoEscucha.Foto,
    )

    private fun foto(): Foto {
        val t = player.currentTimeline
        val orden = if (player.shuffleModeEnabled && !t.isEmpty) {
            val salida = ArrayList<Int>(t.windowCount)
            var i = t.getFirstWindowIndex(true)
            while (i != C.INDEX_UNSET && salida.size < t.windowCount) {
                salida += i
                i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
            }
            salida.toIntArray().takeIf { it.size == t.windowCount }
        } else null
        return Foto(
            items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) },
            indice = player.currentMediaItemIndex,
            posicionMs = player.currentPosition.coerceAtLeast(0L),
            aleatorio = player.shuffleModeEnabled,
            orden = orden,
            sonaba = player.playWhenReady,
            rolo = Dj.activo,
            ultimoBloque = ultimoBloque,
            contexto = ContextoEscucha.foto(),
        )
    }

    private fun olvidarAntes() {
        antes = null
        pedidoId = null
        Dj.puedeRegresar = false
    }

    fun regresar() {
        val f = antes ?: return
        olvidarAntes()
        Dj.olvidarLoDicho()
        // Antes de tocar la cola: si Rolo no estaba, que no se "apague solo" a medias ni hable.
        Dj.activo = f.rolo
        ultimoBloque = f.ultimoBloque
        player.setMediaItems(f.items, f.indice.coerceIn(0, (f.items.size - 1).coerceAtLeast(0)), f.posicionMs)
        if (f.orden != null && f.orden.size == player.mediaItemCount) {
            player.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(f.orden, System.currentTimeMillis()))
        }
        player.shuffleModeEnabled = f.aleatorio
        player.prepare()
        if (f.sonaba) player.play()
        ContextoEscucha.volver(f.contexto)
        if (!f.rolo) {
            Dj.bloqueActual = null
            Dj.posicion = null
        } else {
            alCambiar(player.currentMediaItem)
        }
    }

    // ── Armar un bloque ──

    private fun temaSiguiente(fuente: Dj.Fuente): TemaRolo {
        val rueda = when (fuente) {
            Dj.Fuente.INICIO -> listOf(TemaRolo.RECIENTE, TemaRolo.NUEVAS, TemaRolo.LO_TUYO, TemaRolo.OLVIDADAS, TemaRolo.ARTISTA, TemaRolo.NUEVAS, TemaRolo.TU_HORA)
            Dj.Fuente.EXPLORAR -> listOf(TemaRolo.NUEVAS, TemaRolo.RECIENTE, TemaRolo.NUEVAS, TemaRolo.ARTISTA, TemaRolo.NUEVAS, TemaRolo.OLVIDADAS)
            Dj.Fuente.BIBLIOTECA -> listOf(TemaRolo.LO_TUYO, TemaRolo.OLVIDADAS, TemaRolo.CASI_SIN_OIR, TemaRolo.ARTISTA, TemaRolo.TU_HORA, TemaRolo.RECIENTE)
        }
        return rueda[ronda++ % rueda.size]
    }

    private fun clave(s: Song) = Gusto.clave(s.title, s.artist)

    private fun artistaDe(s: Song) = normalTexto(artistaPrincipal(s.artist))

    /**
     * Solo archivos leídos de MediaStore. El historial y las etiquetas guardadas sirven para puntuarlos. [conCalma] = todavía suena el bloque de antes:
     * hay tiempo de oír las que no se conocen para acomodarlas mejor.
     */
    private suspend fun armar(
        ins: Insumos,
        temaPedido: TemaRolo,
        pedido: PedidoRolo?,
        saludo: Boolean = false,
        frase: String? = null,
        pasos: Pasos? = null,
        primera: Song? = null,
        conCalma: Boolean = false,
    ): Dj.Bloque? = withContext(Dispatchers.Default) {
        val azar = java.util.Random()
        val perfil = ins.perfil
        val franja = franjaDe(ins.ahora)
        val recientes = ins.registro.filter { it.inicio >= ins.ahora - 3 * HORA }.map { it.id }.toSet()
        val conteo = ins.registro.filter { Gusto.escuchada(it) }.groupingBy { it.id }.eachCount()
        val ultimas = ins.registro.groupBy { it.id }.mapValues { (_, eventos) -> eventos.maxOf { it.inicio } }
        val clavePrimera = primera?.let(::clave)
        pasos?.ir("Buscando entre tus canciones…")
        val base = ins.biblioteca.filter { s ->
            clave(s) != clavePrimera && (pedido != null || clave(s) !in puestas) && !Gusto.fuera(s.title, s.artist)
        }.distinctBy(::clave)
        val artistaBloque = pedido?.artista ?: if (temaPedido == TemaRolo.ARTISTA) {
            val disponibles = base.groupingBy { artistaPrincipal(it.artist) }.eachCount()
            val top = perfil?.topArtistas(8, reciente = azar.nextBoolean()).orEmpty()
                .filter { (disponibles[it] ?: 0) >= 2 }
                .ifEmpty { disponibles.filterValues { it >= 2 }.keys.toList() }
            val usados = Dj.bloques.values.filter { it.tema == TemaRolo.ARTISTA }.map { it.nombre.removePrefix("Un rato de ") }
            top.filterNot { it in usados }.shuffled(azar).firstOrNull() ?: top.firstOrNull()
        } else null
        var tema = if (temaPedido == TemaRolo.ARTISTA && artistaBloque == null) TemaRolo.LO_TUYO else temaPedido
        val artistaNorm = artistaBloque?.let { normalTexto(artistaPrincipal(it)) }
        val favoritas = pedido?.tipo == "favoritas" && PedidosRolo.pideFavoritas(pedido.texto)
        fun puntosTuya(s: Song): Double? {
            val c = perfil?.de(s.title, s.artist)
            val veces = conteo[s.id] ?: 0
            val gusto = c?.puntos ?: ((if (s.id in ins.favoritos) 3.0 else 0.0) + ln(1.0 + veces))
            val ruido = azar.nextDouble() * 1.2
            return when (tema) {
                TemaRolo.LO_TUYO -> if (favoritas && s.id !in ins.favoritos) null else (c?.permanente ?: gusto) + (if (s.id in ins.favoritos) 2.0 else 0.0) + ruido
                TemaRolo.RECIENTE -> ((c?.reciente ?: 0.0) + (c?.curiosidad ?: 0.0)).takeIf { it > 0.2 || c == null && veces > 0 }?.plus(ruido)
                TemaRolo.TU_HORA -> c?.let { (it.enFranja(franja) * 3 + it.puntos * 0.3).takeIf { _ -> it.enFranja(franja) > 0.25 } }?.plus(ruido)
                TemaRolo.OLVIDADAS -> {
                    val ultima = c?.ultima ?: ultimas[s.id] ?: 0L
                    val dias = (ins.ahora - ultima) / DIA
                    if (ultima > 0 && dias >= 45 && gusto >= 1.0) gusto * ln(dias.toDouble()) * 0.3 + ruido else null
                }
                TemaRolo.CASI_SIN_OIR -> if ((c?.reales ?: veces) <= 2) 1.0 + ruido * 2 else null
                TemaRolo.ARTISTA -> if (artistaDe(s) == artistaNorm) gusto * 0.3 + ruido + 2 else null
                TemaRolo.NUEVAS -> PedidosRolo.redescubrir(c?.reales ?: veces, ruido)
                TemaRolo.PEDIDO -> {
                    val enc = pedido?.let { PedidosRolo.encaje(it, EtiquetasMb.de(s.artist)) } ?: 0.0
                    // Con etiquetas que no encajan (p. ej. una balada para el gym) mejor no.
                    if (enc < -0.2 || (pedido?.tipo == "genero" && enc <= 0.0)) null else (if (perfil != null) Gusto.puntuar(perfil, s.title, s.artist, Gusto.Seccion.INICIO) * 2 else gusto * 0.3) + enc * 3 + ruido
                }
            }?.let { p -> if (s.id in recientes) p - 3 else p }
        }

        fun puntuar() = base.mapNotNull { s -> puntosTuya(s)?.let { s to it } }
            .sortedByDescending { it.second }.map { it.first }
        var candidatas = puntuar()
        // Una biblioteca recién creada no tiene historial para los bloques por hora o nostalgia.
        if (candidatas.isEmpty() && pedido == null && tema != TemaRolo.LO_TUYO) {
            tema = TemaRolo.LO_TUYO
            candidatas = puntuar()
        }
        pasos?.ir("Armando el orden…")
        val total = if (pedido != null) 20 + azar.nextInt(7) else MIN_BLOQUE + azar.nextInt(MAX_BLOQUE - MIN_BLOQUE + 1)
        val seleccion = mutableListOf<Song>()
        val porArtista = HashMap<String, Int>()
        primera?.let {
            seleccion += it
            porArtista[artistaDe(it)] = 1
        }
        // De reserva van unas más: así se puede dejar fuera la que no se lleva con ninguna.
        val deSobra = total + total / 2
        for (s in candidatas) {
            if (seleccion.size == deSobra) break
            val artista = artistaDe(s)
            if (tema != TemaRolo.ARTISTA && (porArtista[artista] ?: 0) >= 3) continue
            porArtista[artista] = (porArtista[artista] ?: 0) + 1
            seleccion += s
        }
        if (seleccion.isEmpty()) return@withContext null
        if (conCalma) conocer(seleccion)
        val ordenada = acomodar(seleccion, total)
        ordenada.forEach { puestas += clave(it) }
        val nombre = when {
            pedido != null -> pedido.nombre
            tema == TemaRolo.ARTISTA -> "Un rato de $artistaBloque"
            else -> tema.nombre
        }
        val datos = datos(ins, ordenada, artistaBloque, pedido)
        val dicho = frase ?: when {
            pedido != null -> FrasesRolo.dePedido(context, datos, pedido.tipo)
            saludo -> FrasesRolo.alPrender(context, datos, tema)
            else -> FrasesRolo.deBloque(context, datos, tema)
        }
        VozRolo.preparar(context, dicho)
        Dj.Bloque(
            id = "dj${System.currentTimeMillis()}-${azar.nextInt(10_000)}",
            nombre = nombre,
            tema = tema,
            canciones = ordenada,
            frase = dicho,
            pedido = pedido != null,
        )
    }

    /** Oye el principio de las que no se conocen, de la que mejor va con el tema a la que menos. Son del celular: no se le pide nada a internet. */
    private suspend fun conocer(lista: List<Song>) {
        val vence = android.os.SystemClock.elapsedRealtime() + 60_000L
        for (s in lista.filter { FichasDj.de(it.uri.toString())?.entra == null }.take(12)) {
            val queda = vence - android.os.SystemClock.elapsedRealtime()
            if (queda <= 0 || dev.moros.onix.data.ModoLigero.motivo == dev.moros.onix.data.ModoLigero.Motivo.AHORRO) return
            if (withContext(Dispatchers.IO) { oido.costo(s) } == CostoOir.GRATIS) oido.oir(s, queda)
        }
    }

    /**
     * De las que van con el tema ([lista], de la mejor a la peor), las [total] que mejor pasan de una a otra. Con pocas conocidas acomodar sería
     * adivinar: ahí van en el orden del tema.
     */
    private fun acomodar(lista: List<Song>, total: Int): List<Song> {
        val conocidas = lista.count { FichasDj.de(it.uri.toString())?.let { f -> f.entra != null || f.sale != null } == true }
        if (lista.size < 3 || conocidas * 2 < lista.size) return sinRepetirSeguido(lista.take(total))
        val candidatas = lista.mapIndexed { i, s ->
            val dj = UnirDj.cancion(s)
            CandidataDj(s, clave(s), dj.artista, dj.estilos, gusto = 1.0 - i.toDouble() / lista.size, cercania = 1.0, tuya = true)
        }
        return BuscadorDj.fila(candidatas, total, ficha = { FichasDj.de(it.uri.toString()) }, plazoMs = 400)
    }

    /** Si dos seguidas son del mismo artista, cambia la segunda por la siguiente de otro. */
    private fun sinRepetirSeguido(lista: List<Song>): List<Song> {
        val l = lista.toMutableList()
        for (i in 1 until l.size) {
            if (artistaDe(l[i]) != artistaDe(l[i - 1])) continue
            val j = (i + 1 until l.size).firstOrNull { artistaDe(l[it]) != artistaDe(l[i - 1]) } ?: continue
            val x = l[i]; l[i] = l[j]; l[j] = x
        }
        return l
    }

    /**
     * Los datos reales con que se llenan los huecos de las frases (ver FrasesRolo): de lo que VIENE en el bloque (la
     * primera, la más olvidada…) y tuyos (racha, la que más pones este mes).
     */
    private fun datos(
        ins: Insumos,
        bloque: List<Song>,
        artistaBloque: String?,
        pedido: PedidoRolo?,
    ): Map<String, String> {
        val d = HashMap<String, String>()
        d["n"] = bloque.size.toString()
        val juntas = bloque.map(UnirDj::cancion).map(BuscadorDj::conInicio).zipWithNext().count { (a, b) -> OrdenDj.alCompas(a, b) }
        if (bloque.size >= 6 && juntas * 3 >= (bloque.size - 1) * 2) d["alRitmo"] = "sí"
        artistaBloque?.let { d["artistaBloque"] = it }
        pedido?.dicho?.takeIf { it.isNotBlank() }?.let { d["pedido"] = it }
        d["sonLas"] = FrasesRolo.sonLas(ins.ahora)
        d["diaParte"] = FrasesRolo.diaParte(ins.ahora)

        val reales = ins.registro.filter { Gusto.escuchada(it) }
        val ultimas = ins.registro.groupBy { it.id }.mapValues { (_, l) -> l.maxOf { it.inicio } }
        val veces = reales.groupingBy { it.id }.eachCount()

        // La primera del bloque.
        bloque.firstOrNull()?.let { p ->
            d["primera"] = p.title
            artistaPrincipal(p.artist).takeIf { it.isNotBlank() }?.let { d["artistaPrimera"] = it }
            val semana = reales.count { it.id == p.id && it.inicio >= ins.ahora - 7 * DIA }
            if (semana >= 4) d["primeraPegada"] = p.title
            val ultima = ultimas[p.id]
            if (ultima != null && ins.ahora - ultima >= 45 * DIA && (veces[p.id] ?: 0) >= 5) d["mesPrimera"] = FrasesRolo.mes(ultima)
        }
        // La más olvidada del bloque: desde qué mes no suena.
        bloque.mapNotNull { s -> ultimas[s.id]?.let { s to it } }.minByOrNull { it.second }
            ?.takeIf { ins.ahora - it.second >= 45 * DIA }
            ?.let { (s, cuando) ->
                d["olvidada"] = s.title
                artistaPrincipal(s.artist).takeIf { it.isNotBlank() }?.let { d["artistaOlvidada"] = it }
                d["mesOlvidada"] = FrasesRolo.mes(cuando)
            }
        // La del bloque (no la primera) que más has puesto este mes.
        val inicioMes = java.util.Calendar.getInstance().apply {
            timeInMillis = ins.ahora
            set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0)
        }.timeInMillis
        val ids = bloque.drop(1).map { it.id }.toSet()
        reales.filter { it.inicio >= inicioMes && it.id in ids }.groupingBy { it.id }.eachCount().maxByOrNull { it.value }
            ?.takeIf { it.value >= 8 }
            ?.let { (id, n) -> bloque.firstOrNull { it.id == id }?.let { d["cancion"] = it.title; d["vecesCancion"] = n.toString() } }
        // Días seguidos escuchando (contando hoy si ya escuchaste).
        val zona = java.util.TimeZone.getDefault()
        fun diaDe(ms: Long) = (ms + zona.getOffset(ms)) / DIA
        val dias = reales.map { diaDe(it.inicio) }.toHashSet()
        var dia = diaDe(ins.ahora).let { if (it in dias) it else it - 1 }
        var racha = 0
        while (dia in dias) { racha++; dia-- }
        if (racha >= 3) d["racha"] = racha.toString()
        return d
    }
}
