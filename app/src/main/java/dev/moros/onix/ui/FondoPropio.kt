package dev.moros.onix.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.FondoPropio
import dev.moros.onix.data.FondosPropios
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Lado largo con que se pinta una escena de fondo: es toda la pantalla, así que va a menos de la mitad y se estira. */
internal const val PUNTOS_FONDO = 640

/** El fondo que le toca a [song] (el suyo o el de todas); null = el de siempre, también si este celular no lo puede pintar. */
@Composable
internal fun rememberFondoPropio(song: Song?): FondoPropio? {
    val context = LocalContext.current
    val version by FondosPropios.version.collectAsState()
    return remember(song?.id, version) {
        FondosPropios.todos(context).de(song?.id)?.takeIf { if (it.dibujo != null) puedeDibujarse else FondosPropios.archivo(context, it.foto).exists() }
    }
}

/**
 * Lo de atrás del reproductor: el [propio] con su velo o [deSiempre]. Al cambiar de canción uno se funde en el otro; si las dos llevan
 * el mismo, ni se entera. [anda] = que avance; [quietoPorVideo] = hay un videoclip puesto y el celular ya tiene bastante con ese.
 */
@Composable
internal fun FondoDelReproductor(song: Song?, propio: FondoPropio?, anda: Boolean, quietoPorVideo: Boolean, deSiempre: @Composable () -> Unit) {
    val base = Onix.reproductor.base
    Crossfade(propio, animationSpec = tween(700), label = "fondoPropio") { f ->
        if (f == null) deSiempre()
        else Box(Modifier.fillMaxSize().background(base)) {
            val portada = rememberViva(song)
            // Los brillos de todas no cuentan: los dos se prendieron aparte y ninguno tiene por qué apagar al otro.
            val portadaSeMueve = portada != null && !portada.quieta && (portada.dibujo == null || puedeDibujarse)
            val puede = !quietoPorVideo && (f.conPortada || !portadaSeMueve) && !EditandoPortada.abierto
            val conGolpe = f.dibujo?.ritmo == true && puede && !ModoLigero.activo
            PinturaDeFondo(
                f, if (f.dibujo != null && f.deLaCancion) rememberColoresDe(song) else SUS_COLORES, puede, anda,
                golpe = if (conGolpe) rememberGolpe(song) else SIN_GOLPE,
            )
            Box(Modifier.fillMaxSize().veloDeFondo { f.oscuro })
        }
    }
}

/** Lo que oscurece un fondo propio: menos en medio, donde está la portada, y más arriba y abajo, donde hay letras y controles. */
internal fun Modifier.veloDeFondo(oscuro: () -> Float): Modifier = drawBehind {
    val o = oscuro()
    fun velo(k: Float) = Color.Black.copy(alpha = (o * k).coerceAtMost(0.95f))
    drawRect(Brush.verticalGradient(0f to velo(1.15f), 0.4f to velo(0.75f), 0.7f to velo(1.15f), 1f to velo(1.3f)))
}

/** Colores para una escena: todavía no se saben ([listos] = false), los de una portada o, con [paleta] null, los suyos. */
internal class ColoresDeFondo(val paleta: List<Int>?, val listos: Boolean = true) {
    override fun equals(other: Any?) = other is ColoresDeFondo && other.paleta == paleta && other.listos == listos
    override fun hashCode() = paleta.hashCode()
}

internal val SUS_COLORES = ColoresDeFondo(null)

/** Los de la portada de [song]. Mientras llegan los de otra canción se quedan los que estaban, para que no parpadee. */
@Composable
private fun rememberColoresDe(song: Song?): ColoresDeFondo {
    val arte = rememberArtwork(song?.uri, 48.dp)
    var colores by remember { mutableStateOf(ColoresDeFondo(null, listos = false)) }
    LaunchedEffect(arte) {
        if (arte != null) withContext(Dispatchers.Default) { paletaDe(arte) }?.let { colores = ColoresDeFondo(it) }
        else {
            // Una canción sin portada se queda con los de la escena.
            delay(800)
            if (!colores.listos) colores = SUS_COLORES
        }
    }
    return colores
}

/**
 * El fondo tal cual, sin velo, llenando su lugar. [puede] = false deja solo la foto (o la escena parada) y ni siquiera abre el video;
 * [anda] = false lo para donde va.
 */
@Composable
internal fun PinturaDeFondo(f: FondoPropio, colores: ColoresDeFondo, puede: Boolean, anda: Boolean, golpe: () -> Float = SIN_GOLPE) {
    val dibujo = f.dibujo
    if (dibujo != null) {
        Crossfade(colores, animationSpec = tween(700), label = "coloresDeFondo") { c ->
            if (c.listos) DibujoVivo(dibujo.copy(colores = c.paleta), null, puede && anda, PUNTOS_FONDO, golpe = golpe)
        }
        return
    }
    val context = LocalContext.current
    val foto by produceState<ImageBitmap?>(null, f.foto) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(FondosPropios.archivo(context, f.foto).path)?.asImageBitmap() }.getOrNull() }
    }
    val alfa by animateFloatAsState(if (foto != null) 1f else 0f, tween(260), label = "fotoDeFondo")
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = alfa }.cubriendo(FondoPropio.FORMA)) {
        foto?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (f.archivo.isNotEmpty() && puede && !ModoLigero.activo) LoQueSeMueve(f.archivo) { alEstar ->
            val archivo = remember { FondosPropios.archivo(context, f.archivo) }
            val avanza = anda && !quieto()
            if (f.esVideo) VideoEnVuelta(archivo, avanza, alEstar)
            else Animacion(archivo, f.encuadre, FondoPropio.ANCHO, FondoPropio.FORMA, avanza, alEstar)
        }
    }
}

/**
 * Mide lo que haga falta para tapar todo su lugar sin deformar algo de esa [forma] (ancho entre alto); lo que sobra no se ve.
 * [centro] = qué parte de lo ancho queda en medio (0..1), y [holgura] = cuánto debe sobrar siempre de cada lado, para poder moverlo.
 */
internal fun Modifier.cubriendo(forma: Float, holgura: Dp = 0.dp, centro: () -> Float = { 0.5f }): Modifier = clipToBounds().layout { m, c ->
    val libre = holgura.roundToPx()
    val w = max(c.maxWidth + 2 * libre, (c.maxHeight * forma).roundToInt())
    val h = max(c.maxHeight, (w / forma).roundToInt())
    val p = m.measure(Constraints.fixed(w, h))
    layout(c.maxWidth, c.maxHeight) {
        val x = (w * centro() - c.maxWidth / 2f).roundToInt().coerceIn(libre, w - c.maxWidth - libre)
        p.place(-x, (c.maxHeight - h) / 2)
    }
}
