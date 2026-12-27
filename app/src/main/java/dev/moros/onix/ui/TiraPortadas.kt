package dev.moros.onix.ui

import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Una portada de la tira. [lugar]: 0 = la que suena, 1 = la que sigue, −1 = la de antes. */
internal class Carta(val uri: Uri?, val song: Song?, val id: String, val lugar: Int, val clave: String)

/**
 * Las portadas de la que suena y sus vecinas, y cuánto va corrida la fila. Un solo número ([corrida]) junta todo lo que la mueve: el
 * dedo, los botones de anterior y siguiente (la fila camina un lugar) y una mezcla de Automix (camina con ella). Cada diseño decide
 * qué hace una portada según su lugar: correrse, fundirse o girar.
 */
@Stable
internal class TiraPortadas(
    val cartas: List<Carta>,
    /** La que estaba, si se brincó a una que no era su vecina: se queda debajo mientras la nueva aparece. */
    val seVa: Carta?,
    private val gestos: GestosPortada,
    private val llegada: Animatable<Float, AnimationVector1D>,
    private val aparece: Animatable<Float, AnimationVector1D>,
    val momento: MomentoCruce?,
    private val mezcla: () -> Float,
) {
    /** En lugares: −1 = la que sigue ya está en medio. Cambia en cada cuadro: leerla solo al dibujar. */
    val corrida: Float get() = gestos.corrida / gestos.paso + llegada.value - mezcla()

    /** Cuántos lugares lleva caminados, redondeado: cambia solo cuando otra portada queda enfrente. */
    val enMedio by derivedStateOf { corrida.roundToInt() }

    /** Ya que la nueva se ve entera, la de antes se quita: por debajo de algo transparente (el reflejo del Pasillo) se seguiría viendo. */
    val saliendo by derivedStateOf { seVa != null && aparece.value < 1f }

    fun lugarDe(c: Carta): Float = if (c === seVa) 0f else c.lugar + corrida

    fun alfaDe(c: Carta): Float = if (c === seVa) 1f else aparece.value

    /** Qué tan pasada va la mezcla (0..1). */
    val mezclado: Float get() = mezcla()
}

/** La fila de antes de cambiar de canción: de ahí sale hacia dónde camina. */
private class TiraDeAntes { var tira: TiraPortadas? = null }

@Composable
internal fun rememberTira(state: PlayerState, gestos: GestosPortada, lejos: Int = 1): TiraPortadas {
    val song = state.song
    val id = song?.let(Remotas::mediaIdDe)
    val momento = LocalMomentoCruce.current?.takeIf { it.cruce.saliente == id }
    // Sin plan (el fundido de siempre) o ya entregada: el avance lo dice la vista.
    val vista = vistaCrucePara(song)?.takeIf { it.saliente == id && momento == null && (it.plan == null || it.mezcla == 1f) }
    val entra = momento?.cruce ?: vista
    // Llega a brincos: entre uno y otro se llena.
    val avanceVista by animateFloatAsState(vista?.mezcla ?: 0f, if (vista == null) tween(0) else tween(160, easing = LinearEasing), label = "avanceVista")
    val vistaAhora by rememberUpdatedState(vista)

    val cartas = remember(id, state.upNext, state.anterior, state.recorridoCola, entra?.entrante, lejos) {
        val vistas = HashMap<String, Int>()
        fun carta(uri: Uri?, s: Song?, quien: String, lugar: Int): Carta {
            // La misma canción puede ir dos veces seguidas: cada una es su propia carta.
            val veces = vistas.getOrDefault(quien, 0).also { vistas[quien] = it + 1 }
            return Carta(uri, s, quien, lugar, "$quien#$veces")
        }
        fun de(s: Song?, lugar: Int) = s?.let { carta(it.uri, it, Remotas.mediaIdDe(it), lugar) }
        buildList {
            de(song, 0)?.let(::add)
            val sigue = state.upNext.firstOrNull()?.song
            if (entra != null && sigue?.let(Remotas::mediaIdDe) != entra.entrante) add(carta(entra.uri, null, entra.entrante, 1)) else de(sigue, 1)?.let(::add)
            de(state.anterior, -1)?.let(::add)
            if (lejos > 1) {
                val yo = lugarEnElRecorrido(state)
                for (n in 2..lejos) {
                    de(state.upNext.getOrNull(n - 1)?.song, n)?.let(::add)
                    if (yo != null) de(state.recorridoCola.getOrNull(yo - n)?.song, -n)?.let(::add)
                }
            }
        }
    }

    val antes = remember { TiraDeAntes() }
    // Se decide al momento de cambiar (no en un efecto): un cuadro después ya se habría visto la nueva en medio.
    val (llegada, seVa) = remember(id) {
        val vieja = antes.tira
        val eraSuLugar = vieja?.cartas?.firstOrNull { it.id == id }?.lugar
        val yaLlego = song != null && gestos.destino == song.id || Snapshot.withoutReadObservation { vieja != null && vieja.mezclado > 0.5f }
        val camina = when {
            vieja == null || yaLlego || eraSuLugar == null || cruceQuieto -> 0
            else -> eraSuLugar
        }
        val estaba = vieja?.cartas?.firstOrNull { it.lugar == 0 }?.takeIf { camina == 0 && !yaLlego && it.id != id }
        Animatable(camina.toFloat()) to estaba
    }
    val aparece = remember(id) { Animatable(if (seVa != null) 0f else 1f) }
    LaunchedEffect(llegada) { llegada.animateTo(0f, tween(380, easing = ASENTAR)) }
    LaunchedEffect(aparece) { aparece.animateTo(1f, tween(260)) }

    val tira = remember(cartas, seVa, llegada, aparece, momento, vista != null) {
        TiraPortadas(cartas, seVa?.takeIf { s -> cartas.none { it.clave == s.clave } }, gestos, llegada, aparece, momento) {
            val x = when {
                momento != null -> momento.escena(carrusel = false).avance
                vistaAhora != null -> avanceVista
                else -> 0f
            }
            if (cruceQuieto) (if (x > 0.5f) 1f else 0f) else x
        }
    }
    SideEffect { antes.tira = tira }
    return tira
}

/** En qué lugar del recorrido va la que suena. */
private fun lugarEnElRecorrido(state: PlayerState): Int? {
    val r = state.recorridoCola
    if (r.isEmpty()) return null
    val sigue = state.upNext.firstOrNull() ?: return r.lastIndex
    return (r.indexOfFirst { it.index == sigue.index } - 1).takeIf { it >= 0 }
}

/** Una se deshace sobre la otra: la que va saliendo hacia la izquierda se apaga y debajo ya está la que sigue. */
internal fun fundido(lugar: Float): Float = when {
    lugar <= -1f || lugar >= 1f -> 0f
    lugar < 0f -> 1f + lugar
    else -> 1f
}

/**
 * Dibuja la fila. [capa] acomoda cada portada según su lugar (con decimales mientras se mueve; ya trae puesta su transparencia, que se
 * multiplica) y [adentro] mueve la imagen dentro de su marco.
 */
@Composable
internal fun Tira(
    tira: TiraPortadas,
    ladoArte: Dp,
    anda: Boolean,
    modifier: Modifier = Modifier,
    orden: (Carta) -> Float = { -it.lugar.toFloat() },
    capa: GraphicsLayerScope.(lugar: Float) -> Unit,
    foto: @Composable (Carta, ImageBitmap?) -> Unit = { c, arte -> FotoDeCarta(c, arte, tira, anda) },
) {
    val todas = if (tira.seVa != null && tira.saliendo) tira.cartas + tira.seVa else tira.cartas
    todas.forEach { c ->
        key(c.clave) {
            Box(
                modifier.zIndex(if (c === tira.seVa) -0.5f else orden(c)).graphicsLayer {
                    alpha = tira.alfaDe(c)
                    capa(tira.lugarDe(c))
                },
            ) { foto(c, rememberArtwork(c.uri, ladoArte)) }
        }
    }
}

/** La imagen de una carta, con lo que se mueve en la de en medio y el brillo de una mezcla. [marco] = su cuadro, si tiene orillas. */
@Composable
internal fun FotoDeCarta(c: Carta, arte: ImageBitmap?, tira: TiraPortadas, anda: Boolean, modifier: Modifier = Modifier, marco: MarcoSuelto? = null) {
    val momento = tira.momento
    val conBrillo = if (momento == null || c.lugar !in 0..1) Modifier
    else Modifier.brillo { momento.escena(carrusel = false).let { if (c.lugar == 0) it.brilloSale else it.brilloEntra } }
    // Al saltar, la foto se acerca dentro de su marco: sirve igual en un cuadro, de orilla a orilla o de lado.
    val conZoom = if (momento == null || !momento.plan.alSaltar || c.lugar !in 0..1) Modifier
    else Modifier.graphicsLayer {
        val z = if (cruceQuieto) 1f else momento.escena(carrusel = false).let { if (c.lugar == 0) it.zoomSale else it.zoomEntra }
        scaleX = z
        scaleY = z
    }
    Box(Modifier.fillMaxSize().then(conBrillo)) {
        Box(modifier.fillMaxSize().then(conZoom)) {
            if (arte != null) Image(arte, if (c.lugar == 0) "Portada" else null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().bajoElMarco(marco)) else PortadaVacia()
            if (c.lugar == 0 && c.song != null) MovimientoDeLaCancion(c.song, arte, anda = anda && momento == null, marco = marco)
        }
    }
}

@Composable
internal fun PortadaVacia() {
    val e = Onix.reproductor
    Box(Modifier.fillMaxSize().background(e.hueco), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.DarkMode, null, tint = e.tenue, modifier = Modifier.size(32.dp))
    }
}

private const val PUNTOS_DIFUSA = 64

/**
 * La portada vuelta manchas de su color: tan chica que estirada a toda la pantalla no cuesta nada aunque pasen dos a la vez, y se ve
 * igual en los celulares que no saben desenfocar. [radio] = qué tanto, de 64 puntos.
 */
@Composable
internal fun rememberDifusa(uri: Uri?, radio: Int): ImageBitmap? {
    val chica = rememberArtwork(uri, 48.dp)
    return remember(chica, radio) { chica?.let { runCatching { difumina(it.asAndroidBitmap(), radio).asImageBitmap() }.getOrNull() } }
}

/** [alFinal] puede cambiar los puntos ya difuminados antes de hacerlos imagen. */
internal fun difumina(original: Bitmap, radio: Int, alFinal: (IntArray) -> Unit = {}): Bitmap {
    val suave = if (original.config == Bitmap.Config.HARDWARE) original.copy(Bitmap.Config.ARGB_8888, false) else original
    val forma = original.width.toFloat() / original.height
    val w = (PUNTOS_DIFUSA * maxOf(forma, 1f)).roundToInt()
    val h = (PUNTOS_DIFUSA / minOf(forma, 1f)).roundToInt()
    val chico = Bitmap.createScaledBitmap(suave, w, h, true)
    val px = IntArray(w * h)
    chico.getPixels(px, 0, w, 0, 0, w, h)
    difumina(px, w, h, radio)
    alFinal(px)
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
}

/** Tres pasadas de promedio con los de al lado (a lo ancho y a lo alto): de lejos es un desenfoque de verdad. Queda opaca. */
internal fun difumina(px: IntArray, w: Int, h: Int, radio: Int) {
    val otro = IntArray(px.size)
    fun pasada(de: IntArray, a: IntArray, largo: Int, lineas: Int, paso: Int, salto: Int) {
        val n = 2 * radio + 1
        for (l in 0 until lineas) {
            val inicio = l * salto
            var r = 0; var g = 0; var b = 0
            fun suma(i: Int, signo: Int) {
                val c = de[inicio + i.coerceIn(0, largo - 1) * paso]
                r += signo * (c shr 16 and 0xFF); g += signo * (c shr 8 and 0xFF); b += signo * (c and 0xFF)
            }
            for (i in -radio..radio) suma(i, 1)
            for (i in 0 until largo) {
                a[inicio + i * paso] = (0xFF shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
                suma(i - radio, -1)
                suma(i + radio + 1, 1)
            }
        }
    }
    repeat(3) {
        pasada(px, otro, w, h, 1, w)
        pasada(otro, px, h, w, w, 1)
    }
}

/** Dónde está la cara de cada portada (0..1 a lo ancho), ya buscada. */
private val CARAS = HashMap<Uri, Float>()

/**
 * Qué parte de una portada queda en medio cuando no cabe a lo ancho: la cara, si hay una; si no, el centro. Es el buscador de caras de
 * Android, dentro del celular.
 */
@Composable
internal fun rememberCentro(uri: Uri?): () -> Float {
    val chica = rememberArtwork(uri, 160.dp)
    val hallado by produceState(CARAS[uri] ?: 0.5f, uri, chica) {
        value = CARAS[uri] ?: 0.5f
        val img = chica
        if (uri != null && img != null && uri !in CARAS) {
            val x = withContext(Dispatchers.Default) { caraEn(img.asAndroidBitmap()) }
            CARAS[uri] = x ?: 0.5f
            value = x ?: 0.5f
        }
    }
    val suave = animateFloatAsState(hallado, tween(420, easing = ASENTAR), label = "cara")
    return remember(suave) { { suave.value } }
}

internal fun caraEn(img: Bitmap): Float? = centroDeCaras(carasEn(img).map { it.x to it.ojos })

/** Una cara: el punto entre los ojos y lo que hay de uno a otro, en partes del ancho de la imagen ([y], del alto). */
internal class Cara(val x: Float, val y: Float, val ojos: Float)

internal fun carasEn(img: Bitmap): List<Cara> = try {
    // El buscador pide ancho par y este formato.
    val w = img.width.coerceAtMost(320) / 2 * 2
    val h = (img.height * w / img.width).coerceAtLeast(1)
    val suave = if (img.config == Bitmap.Config.HARDWARE) img.copy(Bitmap.Config.ARGB_8888, false) else img
    val listo = Bitmap.createScaledBitmap(suave, w, h, true).copy(Bitmap.Config.RGB_565, false)
    val caras = arrayOfNulls<FaceDetector.Face>(4)
    val cuantas = FaceDetector(w, h, caras.size).findFaces(listo, caras)
    caras.take(cuantas).filterNotNull().filter { it.confidence() >= FaceDetector.Face.CONFIDENCE_THRESHOLD }
        .map { f -> PointF().also(f::getMidPoint).let { Cara(it.x / w, it.y / h, f.eyesDistance() / w) } }
} catch (_: Throwable) {
    // Hay celulares sin ese buscador: entonces, el centro.
    emptyList()
}

/** Hacia dónde y qué tanto acercar la portada para que la cara se reconozca aun dibujada con letras. */
internal fun encuadreDe(img: Bitmap): MiraDeFoto {
    val caras = carasEn(img)
    val grande = caras.maxByOrNull { it.ojos } ?: return MiraDeFoto()
    // Si salen varios parecidos, todos: acercarse a uno corta a los demás.
    if (caras.count { it.ojos > grande.ojos * 0.6f } > 1) return MiraDeFoto(centroDeCaras(caras.map { it.x to it.ojos }) ?: 0.5f, grande.y, 1f)
    return MiraDeFoto(grande.x, grande.y + grande.ojos * 0.4f, (0.14f / grande.ojos).coerceIn(1f, 1.5f))
}

/** [caras] = (dónde, qué tan grande). Si caben todas, en medio de ellas; si están muy separadas, la más grande. */
internal fun centroDeCaras(caras: List<Pair<Float, Float>>): Float? {
    if (caras.isEmpty()) return null
    val de = caras.minOf { it.first }
    val a = caras.maxOf { it.first }
    return if (abs(a - de) < 0.3f) (de + a) / 2f else caras.maxBy { it.second }.first
}
