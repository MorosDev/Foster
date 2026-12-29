package dev.moros.onix.ui

import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.moros.onix.data.Artwork
import dev.moros.onix.data.Brillos
import dev.moros.onix.data.BrillosDePortada
import dev.moros.onix.data.BrillosElegidos
import dev.moros.onix.data.Capas
import dev.moros.onix.data.CapasDePortada
import dev.moros.onix.data.Recortes
import dev.moros.onix.data.Dibujo
import dev.moros.onix.data.Encuadre
import dev.moros.onix.data.HechaAMano
import dev.moros.onix.data.HechasAMano
import dev.moros.onix.data.Metadatos
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.PedazosDePortada
import dev.moros.onix.data.PortadasVivas
import dev.moros.onix.data.PrepararPortada
import dev.moros.onix.data.Song
import dev.moros.onix.data.Viva
import dev.moros.onix.data.rememberArtwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * true solo en la carta de enfrente de una playlist: ahí la portada sí se puede mover. En todo lo demás (listas, mini, cartas de
 * los lados) es una foto: veinte portadas moviéndose cansan y se comen la batería.
 */
internal val LocalAlFrente = compositionLocalOf { false }

/**
 * Mientras se cambia una portada, las de atrás se quitan: el celular solo puede abrir unos cuantos videos a la vez, y ahí ya hacen
 * falta el que se está viendo y los que lo cortan.
 */
internal object EditandoPortada { var abierto by mutableStateOf(false) }

/** Lo que se mueve en la portada de [song], si le pusiste algo. */
@Composable
internal fun rememberViva(song: Song?): Viva? {
    val context = LocalContext.current
    val version by PortadasVivas.version.collectAsState()
    return remember(song?.id, version) { song?.let { Metadatos.vivaDe(context, it.id) } }
}

/** Lo mismo para una imagen propia de una playlist (por el nombre de su foto). */
@Composable
internal fun rememberVivaDeFoto(foto: String?): Viva? {
    val context = LocalContext.current
    val version by PortadasVivas.version.collectAsState()
    return remember(foto, version) { PortadasVivas.de(context, foto) }
}

/** El lado con que se busca lo que brilla: siempre el mismo, para que la que se buscó por adelantado sea la que se usa. */
private const val LADO_BRILLOS = 800

/** Lo que le toca a la portada de [song] en el reproductor: lo que le puso la persona, si no la que Foster le hizo a mano y, si tampoco, los brillos de todas. null también si se dejó quieta. */
@Composable
internal fun rememberVivaDelReproductor(song: Song?): Viva? {
    val suya = rememberViva(song)
    if (suya != null && !(suya.cede && HechasAMano.activo)) return suya.takeUnless { it.quieta }
    val conBrillos = BrillosElegidos.activo
    val aMano = HechasAMano.activo
    if (!conBrillos && !aMano || !puedeDibujarse || song == null) return null
    val mece = BrillosElegidos.mece
    val recetas = HechasAMano.recetas
    // Con los colores de la portada desde el principio: si llegaran después, volvería a empezar.
    val arte = rememberArtwork(song.uri, 48.dp)
    val viva by produceState<Viva?>(null, arte, mece, conBrillos, aMano, recetas, suya) {
        value = null
        if (arte != null) value = withContext(Dispatchers.Default) {
            val hecha = if (aMano) HechasAMano.de(arte.asAndroidBitmap()) else null
            when {
                hecha != null -> Viva(dibujo = HechasAMano.dibujo(hecha))
                suya != null -> suya
                conBrillos -> Viva(dibujo = BrillosElegidos.deTodas.copy(colores = paletaDe(arte)))
                else -> null
            }
        }
    }
    return viva
}

/** Prepara desde antes la portada de la que sigue (sus pedazos si es de las hechas a mano, o lo que le brilla): son unos segundos de trabajo y así ya sale moviéndose. */
@Composable
internal fun AdelantarPortada(sigue: Song?) {
    if (sigue == null || !BrillosElegidos.activo && !HechasAMano.activo || ModoLigero.activo || !puedeDibujarse) return
    val context = LocalContext.current
    LaunchedEffect(sigue.id) {
        // Primero termina de entrar la que suena.
        delay(6_000)
        if (Metadatos.vivaDe(context, sigue.id)?.cede == false) return@LaunchedEffect
        val portada = Artwork.load(context, sigue.uri, LADO_BRILLOS) ?: return@LaunchedEffect
        val hecha = if (HechasAMano.activo) withContext(Dispatchers.Default) { HechasAMano.de(portada) } else null
        if (hecha != null) PedazosDePortada.de(hecha, portada) else if (BrillosElegidos.activo) BrillosDePortada.de(context, portada)
    }
}

/** Lo que se mueve en la portada de la canción en el reproductor: ahí sí puede seguir su golpe. */
@Composable
internal fun MovimientoDeLaCancion(song: Song?, foto: ImageBitmap?, anda: Boolean, marco: MarcoSuelto? = null) {
    if (LocalEnMuestra.current) return
    val viva = rememberVivaDelReproductor(song) ?: return
    // Los brillos de todas no ponen a trabajar al celular con cada canción que suena: siguen el golpe si ya se sabe.
    val golpe = if (viva.dibujo?.ritmo == true && puedeDibujarse && !ModoLigero.activo) rememberGolpe(song, aprende = rememberViva(song) != null || HechasAMano.esDeAqui(viva.dibujo)) else SIN_GOLPE
    MovimientoDePortada(viva, foto, anda, marco = marco, origen = Recortes.origen(song), deCual = song?.uri, golpe = golpe)
}

/**
 * Lo que se mueve, encima de la foto fija [foto] (que ya debe estar dibujada debajo): aparece con un fundido cuando su primera
 * imagen está lista. [anda] = que avance; si no, se queda en donde iba. Con el modo ligero no se carga nada y queda la foto. [marco] = el
 * cuadro de esa portada, si tiene orillas de las que alguien se pueda salir. [origen] = [Recortes.origen]. [deCual] = la canción, si [foto] es su portada: lo que brilla se
 * busca en una más grande.
 */
@Composable
internal fun MovimientoDePortada(
    viva: Viva?, foto: ImageBitmap?, anda: Boolean, modifier: Modifier = Modifier, enElEditor: Boolean = false, marco: MarcoSuelto? = null, origen: Uri? = null,
    deCual: Uri? = null, /** Una que se escribe sola se vuelve a escribir, aunque hoy ya lo haya hecho: la abriste para verla. */ escribe: Boolean = false, golpe: () -> Float = SIN_GOLPE,
) {
    if (viva == null || viva.quieta || ModoLigero.activo || (EditandoPortada.abierto && !enElEditor)) return
    if (viva.dibujo != null && !puedeDibujarse) return
    val context = LocalContext.current
    val avanza = anda && !quieto()
    LoQueSeMueve(viva, modifier) { alEstar ->
        val archivo = remember { PortadasVivas.archivo(context, viva) }
        when {
            HechasAMano.esDeAqui(viva.dibujo) -> rememberHecha(viva.dibujo, foto, deCual)?.let { h ->
                val toca = remember(h) { escribe || HechasAMano.tocaEscribir(context, h.receta) }
                DibujoVivo(
                    viva.dibujo!!, foto, avanza, PUNTOS_A_MANO, hecha = h, escribe = toca, alEscribir = { if (!escribe) HechasAMano.yaSeEscribio(context, h.receta) }, alEstar = alEstar, golpe = golpe,
                )
            }
            viva.dibujo != null -> {
                val capas = rememberCapas(foto, viva.dibujo.pideCapas, origen)
                val brillos = rememberBrillos(foto, viva.dibujo.pideBrillos, deCual)
                // Mientras se busca a la persona o lo que brilla se queda la foto quieta: dos segundos, y solo la primera vez que se ve esa portada.
                if (capas.lista && (brillos != null || !viva.dibujo.pideBrillos)) DibujoVivo(
                    viva.dibujo, foto, avanza, if (Escena.de(viva.dibujo.cual) != null) PUNTOS_ESCENA else Movimiento.de(viva.dibujo.cual)?.puntos ?: PUNTOS_FOTO,
                    capas = capas.capas, brillos = brillos, marco = marco, alEstar = alEstar, golpe = golpe,
                )
            }
            viva.esVideo -> VideoEnVuelta(archivo, avanza, alEstar)
            else -> Animacion(archivo, viva.encuadre, LADO_ANIMACION, 1f, avanza, alEstar)
        }
    }
}

/** Las capas de una portada. [lista] = ya se sabe; [capas] null = no se distingue bien a nadie. */
internal class BusquedaDeCapas(val lista: Boolean, val capas: Capas? = null)

/** Separa a quien sale en [foto] de lo que tiene atrás, si [hace] falta. [origen] = [Recortes.origen]; sin él se hace solo en el celular. */
@Composable
internal fun rememberCapas(foto: ImageBitmap?, hace: Boolean, origen: Uri? = null): BusquedaDeCapas {
    val context = LocalContext.current
    val hallado by produceState(BusquedaDeCapas(!hace), foto, hace) {
        value = BusquedaDeCapas(!hace)
        if (hace && foto != null) {
            val portada = foto.asAndroidBitmap()
            value = BusquedaDeCapas(true, CapasDePortada.de(context, portada, origen))
            if (CapasDePortada.mejora(context, portada, origen)) value = BusquedaDeCapas(true, CapasDePortada.de(context, portada, origen))
        }
    }
    return hallado
}

/** Los pedazos de [foto] si [dibujo] es de las hechas a mano: null mientras se sacan. [deCual] = la canción, si es la portada de una. */
@Composable
internal fun rememberHecha(dibujo: Dibujo?, foto: ImageBitmap?, deCual: Uri? = null): HechaAMano? {
    val context = LocalContext.current
    val receta = HechasAMano.receta(dibujo)
    val hecha by produceState<HechaAMano?>(null, foto, receta) {
        value = null
        if (receta != null && foto != null) value = PedazosDePortada.de(receta, deCual?.let { Artwork.load(context, it, LADO_BRILLOS) } ?: foto.asAndroidBitmap())
    }
    return hecha
}

/** Lo que brilla en [foto], si [hace] falta: null mientras se busca. [deCual] = la canción, si es la portada de una. */
@Composable
internal fun rememberBrillos(foto: ImageBitmap?, hace: Boolean, deCual: Uri? = null): Brillos? {
    val context = LocalContext.current
    val hallados by produceState<Brillos?>(null, foto, hace) {
        value = null
        if (hace && foto != null) value = BrillosDePortada.de(context, deCual?.let { Artwork.load(context, it, LADO_BRILLOS) } ?: foto.asAndroidBitmap())
    }
    return hallados
}

/** Carga lo que se mueve un momento después, encima de su foto, y lo aparece cuando avisa que su primera imagen ya está. */
@Composable
internal fun LoQueSeMueve(clave: Any, modifier: Modifier = Modifier, contenido: @Composable (alEstar: () -> Unit) -> Unit) = key(clave) {
    // Al pasar canciones rápido no se abre un video por cada una.
    var toca by remember { mutableStateOf(false) }
    var lista by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(350); toca = true }
    val alfa by animateFloatAsState(if (lista) 1f else 0f, tween(260), label = "viva")
    if (toca) Box(modifier.fillMaxSize().graphicsLayer { alpha = alfa }) { contenido { lista = true } }
}

/** El lado con que se abre un GIF: lo que mide la portada del reproductor en un celular común; más grande no se nota. */
private const val LADO_ANIMACION = 720

/** Un GIF o WebP como se encuadró, a [ancho] puntos y con su [forma] (ancho entre alto). */
@Composable
internal fun Animacion(archivo: File, encuadre: Encuadre, ancho: Int, forma: Float, anda: Boolean, alEstar: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    var dibujo by remember { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(archivo, encuadre) {
        dibujo = withContext(Dispatchers.IO) { PrepararPortada.animacion(archivo, encuadre, ancho, forma) }
        if (dibujo != null) alEstar()
    }
    dibujo?.let { DibujoAnimado(it, anda) }
}

/**
 * Un [Drawable] animado dentro de Compose. Una vez dibujado lo mueve el hilo que pinta la pantalla, a la velocidad del propio
 * GIF: ni recompone ni pide cuadros de más.
 */
@Composable
internal fun DibujoAnimado(dibujo: Drawable, anda: Boolean, modifier: Modifier = Modifier) {
    var cambios by remember(dibujo) { mutableIntStateOf(0) }
    DisposableEffect(dibujo) {
        val hilo = Handler(Looper.getMainLooper())
        dibujo.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) { cambios++ }
            override fun scheduleDrawable(who: Drawable, what: Runnable, cuando: Long) { hilo.postAtTime(what, who, cuando) }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) = hilo.removeCallbacks(what, who)
        }
        onDispose {
            dibujo.callback = null
            hilo.removeCallbacksAndMessages(dibujo)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) (dibujo as? AnimatedImageDrawable)?.stop()
        }
    }
    LaunchedEffect(dibujo, anda) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || dibujo !is AnimatedImageDrawable) return@LaunchedEffect
        // Algunos GIF vienen hechos para dar una sola vuelta.
        dibujo.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        if (anda) dibujo.start() else dibujo.stop()
    }
    Box(modifier.fillMaxSize().drawBehind {
        cambios
        drawIntoCanvas {
            dibujo.setBounds(0, 0, size.width.toInt(), size.height.toInt())
            dibujo.draw(it.nativeCanvas)
        }
    })
}

/**
 * Un video corto dando vueltas, sin sonido, en su propio reproductor (el de la música ni se entera). Al salir de la app o apagar
 * la pantalla suelta el decodificador del celular; al volver sigue.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoEnVuelta(archivo: File, anda: Boolean, alEstar: () -> Unit) {
    val context = LocalContext.current
    val avisar by rememberUpdatedState(alEstar)
    val motor = remember(archivo) {
        motorSinSonido(context).apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(archivo)))
            repeatMode = Player.REPEAT_MODE_ONE
            addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() = avisar()
            })
            prepare()
        }
    }
    LaunchedEffect(motor, anda) { motor.playWhenReady = anda }
    VistaDeVideo(motor)
}

/** Un reproductor aparte que ni abre el sonido ni le pide a Android que calle a los demás. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun motorSinSonido(context: android.content.Context): ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
    trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
    volume = 0f
}

/** Donde se ve [motor], que se suelta al quitar esta vista. */
@Composable
internal fun VistaDeVideo(motor: ExoPlayer, modifier: Modifier = Modifier) {
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(motor, ciclo) {
        val vigia = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) motor.stop()
            if (e == Lifecycle.Event.ON_START && motor.playbackState == Player.STATE_IDLE) motor.prepare()
        }
        ciclo.addObserver(vigia)
        onDispose { ciclo.removeObserver(vigia); motor.release() }
    }
    AndroidView(
        // Transparente hasta su primera imagen: opaca, tapaba la foto con un cuadro negro.
        factory = { TextureView(it).apply { isOpaque = false; motor.setVideoTextureView(this) } },
        modifier = modifier.fillMaxSize(),
    )
}
