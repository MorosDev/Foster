package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.ArribaPlaylist
import dev.moros.onix.data.DentroPlaylist
import dev.moros.onix.data.FondoPlaylist
import dev.moros.onix.data.ListaPlaylist
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.PortadaElegida
import dev.moros.onix.data.QueSeVe
import dev.moros.onix.data.Song
import dev.moros.onix.data.arribaE
import dev.moros.onix.data.listaE
import dev.moros.onix.data.portadaElegida
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberPortadaDePlaylist
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlin.math.abs
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.FundeSangre
import dev.moros.onix.data.fundeE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Lo que se pinta en una imagen de lo de arriba de la playlist. */
internal sealed interface ImagenArriba {
    data object Portada : ImagenArriba
    data class DeCancion(val song: Song) : ImagenArriba
    data class Foto(val nombre: String) : ImagenArriba
}

@Composable
internal fun PintarImagenArriba(img: ImagenArriba, playlist: Playlist, orden: List<Song>, lado: Dp, modifier: Modifier) {
    val e = Onix.inicio
    when (img) {
        ImagenArriba.Portada -> PortadaDePlaylistAdentro(playlist, orden, lado, modifier)
        is ImagenArriba.DeCancion -> Box(modifier.background(e.linea)) {
            ImagenSuave(rememberArtwork(img.song.uri, lado), Modifier.fillMaxSize())
        }
        is ImagenArriba.Foto -> Box(modifier.background(e.linea)) {
            ImagenSuave(rememberPortadaDePlaylist(img.nombre), Modifier.fillMaxSize())
        }
    }
}

/**
 * La imagen como mapa de bits (para la luz del fondo y la etiqueta del disco). Las portadas que Foster dibuja no son
 * imagen: ahí va la portada de su primera canción.
 */
@Composable
internal fun rememberBitmapArriba(img: ImagenArriba?, playlist: Playlist, orden: List<Song>, lado: Dp): ImageBitmap? = when (img) {
    null -> null
    ImagenArriba.Portada -> {
        val elegida = playlist.portadaElegida
        val propia = rememberPortadaDePlaylist((elegida as? PortadaElegida.Imagen)?.nombre)
        val cancion = (elegida as? PortadaElegida.DeCancion)?.let { c -> orden.firstOrNull { it.id == c.id } } ?: orden.firstOrNull()
        val art = rememberArtwork(cancion?.uri?.takeIf { propia == null }, lado)
        propia ?: art
    }
    is ImagenArriba.DeCancion -> rememberArtwork(img.song.uri, lado)
    is ImagenArriba.Foto -> rememberPortadaDePlaylist(img.nombre)
}

/**
 * Un cambio con dos capas: la que se va y la que llega, las dos vivas mientras dura. [avance] va de 0 a 1 en línea
 * recta; cada estilo le pone su curva (así la que sale y la que entra pueden ir a destiempo). Si llega otra a media
 * animación, la que iba entrando pasa a ser la que se va. [direccion] (+1 adelante, −1 atrás) se calcula al cambiar.
 */
@Composable
private fun <T : Any> Relevo(
    valor: T,
    ms: Int,
    direccion: (viejo: T, nuevo: T) -> Int = { _, _ -> 1 },
    capa: @Composable (item: T, avance: () -> Float, nuevo: Boolean, dir: Int) -> Unit,
) {
    var actual by remember { mutableStateOf(valor) }
    var anterior by remember { mutableStateOf<T?>(null) }
    var dir by remember { mutableIntStateOf(1) }
    val avance = remember { Animatable(1f) }
    LaunchedEffect(valor) {
        if (valor == actual) return@LaunchedEffect
        dir = direccion(actual, valor)
        anterior = actual
        actual = valor
        avance.snapTo(0f)
        avance.animateTo(1f, tween(ms, easing = LinearEasing))
        anterior = null
    }
    anterior?.let { a -> key(a) { capa(a, { avance.value }, false, dir) } }
    key(actual) { capa(actual, { avance.value }, true, dir) }
}

/** Hacia dónde se movió la cola: atrás solo si la nueva va justo antes (o poco antes) de la vieja. */
internal fun direccionEnCola(viejo: ImagenArriba, nuevo: ImagenArriba, cola: List<Song>): Int {
    val a = (viejo as? ImagenArriba.DeCancion)?.song?.id?.let { id -> cola.indexOfFirst { it.id == id } } ?: return 1
    val b = (nuevo as? ImagenArriba.DeCancion)?.song?.id?.let { id -> cola.indexOfFirst { it.id == id } } ?: return 1
    if (a < 0 || b < 0) return 1
    val d = b - a
    return if (d < 0 && d > -cola.size / 2) -1 else 1
}

/** Un valor que va y viene de 0 a 1 mientras [activo]; al pararse se queda donde iba (no brinca al volver). */
@Composable
private fun rememberVaiven(activo: Boolean, mitadMs: Int): Animatable<Float, AnimationVector1D> {
    val v = remember { Animatable(0f) }
    val subiendo = remember { booleanArrayOf(true) }
    val mueve = activo && !quieto()
    LaunchedEffect(mueve) {
        if (!mueve) return@LaunchedEffect
        while (true) {
            val meta = if (subiendo[0]) 1f else 0f
            val falta = abs(meta - v.value)
            if (falta > 0.001f) v.animateTo(meta, tween((mitadMs * falta).toInt().coerceAtLeast(16), easing = FastOutSlowInEasing))
            subiendo[0] = !subiendo[0]
        }
    }
    return v
}

/** La imagen chica ya desenfocada (para fundir orillas y resplandores sin depender del `blur` de Android 12). */
@Composable
private fun rememberDesenfocada(img: ImagenArriba, playlist: Playlist, orden: List<Song>): ImageBitmap? {
    val bmp = rememberBitmapArriba(img, playlist, orden, 48.dp)
    val borrosa by produceState<ImageBitmap?>(null, bmp) {
        value = null
        val b = bmp ?: return@produceState
        value = withContext(Dispatchers.Default) { runCatching { luzDesenfocada(b.asAndroidBitmap()).asImageBitmap() }.getOrNull() }
    }
    return borrosa
}

/** Más saturado y un poco más oscuro: la orilla toma los colores de la foto sin gritar. */
private val FILTRO_COLORES = ColorFilter.colorMatrix(
    ColorMatrix().apply {
        setToSaturation(1.5f)
        timesAssign(ColorMatrix().apply { setToScale(.75f, .75f, .75f, 1f) })
    },
)

/** Máscara del resplandor de "Portada sola": firme al centro y sin orilla, para que se lea como luz y no como forma. */
private val BORDE_RESPLANDOR = Brush.radialGradient(
    0f to Color.Black,
    .55f to Color.Black.copy(alpha = .75f),
    .8f to Color.Black.copy(alpha = .25f),
    1f to Color.Transparent,
)
private val FILTRO_NIEBLA = ColorFilter.colorMatrix(
    ColorMatrix().apply {
        setToSaturation(.7f)
        timesAssign(ColorMatrix().apply { setToScale(.85f, .85f, .85f, 1f) })
    },
)

/** Lo que baja de la foto, detrás de los botones, en "Con sus colores" y en "Niebla". */
private fun derrameDe(funde: FundeSangre): Dp = when (funde) {
    FundeSangre.APAGA -> 0.dp
    FundeSangre.COLORES -> 168.dp
    FundeSangre.NIEBLA -> 48.dp
}

/**
 * El tono del fondo de la página con "A sangre · Con sus colores": el color de la foto, apagado y oscuro (claro en
 * tema claro). Toda la página lo usa para que la orilla de la foto no tenga dónde cortarse.
 */
internal fun tonoDeSangre(c: Color, oscuro: Boolean): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.RGBToHSL((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(), hsl)
    return if (oscuro) Color.hsl(hsl[0], (hsl[1] * .9f).coerceAtMost(.38f), .105f)
    else Color.hsl(hsl[0], (hsl[1] * .6f).coerceAtMost(.3f), .92f)
}

/**
 * "A sangre": la imagen de orilla a orilla, detrás de la barra de arriba. Abajo se funde según [funde] hacia [base], que
 * es el color de toda la página (así no se ve una foto encima de otro fondo). Al cambiar de imagen, la nueva aparece
 * acercándose despacio y la otra se apaga debajo; si [mueve], además se acerca y se corre lento.
 * [contenido] va encima (el nombre y los datos, abajo a la izquierda).
 */
@Composable
internal fun ArribaSangre(
    imagen: ImagenArriba,
    mueve: Boolean,
    funde: FundeSangre,
    base: Color,
    playlist: Playlist,
    orden: List<Song>,
    /** Con tus fotos pasando: cuál va y cuántas son (los puntitos). */
    puntos: Pair<Int, Int>?,
    contenido: @Composable BoxScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val ancho = maxWidth
        val alto = (ancho * 1.08f).coerceAtMost(440.dp)
        val derrame = derrameDe(funde)
        val vaiven = rememberVaiven(mueve, 18_000)
        val entrada = CubicBezierEasing(.2f, 0f, 0f, 1f)
        // Sin recorte: lo que se derrama abajo pasa detrás de los botones (que se pintan después, encima).
        Box(Modifier.fillMaxWidth().height(alto)) {
            Relevo(imagen, 1600) { img, avance, nueva, _ ->
                CapaSangre(img, funde, alto, derrame, playlist, orden, ancho) {
                    val t = entrada.transform(avance())
                    val v = vaiven.value
                    val acerca = if (nueva) 1.08f - .08f * t else 1f
                    val escala = (1.02f + .1f * v) * acerca
                    CapaSangreTransformacion(
                        escala = escala,
                        corrimiento = -.02f * v,
                        alfa = if (nueva) t else 1f,
                        apagado = if (nueva) 0f else .4f * t,
                    )
                }
            }
            // Sombra arriba (que la barra se lea) y, abajo, lo que asienta el nombre sobre la foto. Mide lo mismo que
            // lo que se derrama y acaba en [base]: si se cortara en la orilla de la foto, ahí se vería la raya.
            val a = alto / (alto + derrame)
            Box(
                Modifier.fillMaxWidth().layout { m, c ->
                    val h = (alto + derrame).roundToPx()
                    val p = m.measure(c.copy(minHeight = h, maxHeight = h))
                    layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
                }.background(
                    when (funde) {
                        FundeSangre.APAGA -> Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = .35f), .22f to Color.Transparent, .5f to Color.Transparent,
                            .78f to base.copy(alpha = .62f), .92f to base.copy(alpha = .92f), 1f to base,
                        )
                        FundeSangre.COLORES -> Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = .35f), .22f * a to Color.Transparent, .55f * a to Color.Transparent,
                            a to base.copy(alpha = .4f), 1f to base,
                        )
                        FundeSangre.NIEBLA -> Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = .35f), .22f * a to Color.Transparent, .6f * a to Color.Transparent,
                            a to base.copy(alpha = .78f), 1f to base,
                        )
                    },
                ),
            )
            if (puntos != null && puntos.second > 1) {
                Row(
                    Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 64.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(puntos.second) { k ->
                        val esta = k == puntos.first
                        val anchoPunto by animateDpAsState(if (esta) 16.dp else 6.dp, tween(400), label = "punto")
                        Box(Modifier.height(6.dp).width(anchoPunto).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = if (esta) 1f else .4f)))
                    }
                }
            }
            contenido()
        }
    }
}

private class CapaSangreTransformacion(val escala: Float, val corrimiento: Float, val alfa: Float, val apagado: Float)

/** Una imagen de "A sangre" con su orilla: la foto nítida que se desvanece y, debajo, ella misma desenfocada. */
@Composable
private fun CapaSangre(
    img: ImagenArriba,
    funde: FundeSangre,
    alto: Dp,
    derrame: Dp,
    playlist: Playlist,
    orden: List<Song>,
    ancho: Dp,
    transformacion: () -> CapaSangreTransformacion,
) {
    val borrosa = if (funde != FundeSangre.APAGA) rememberDesenfocada(img, playlist, orden) else null
    val total = alto + derrame
    // Dónde empieza a irse la foto nítida y dónde se acaba lo desenfocado (en partes del alto de cada una).
    val (fotoDesde, fotoHasta) = when (funde) {
        FundeSangre.APAGA -> 1f to 1f
        FundeSangre.COLORES -> .58f to 1f
        FundeSangre.NIEBLA -> .45f to .92f
    }
    val orillaDesde = when (funde) {
        FundeSangre.COLORES -> .72f
        else -> (alto * .78f) / total
    }
    if (borrosa != null) {
        // La foto desenfocada mide el alto más lo que se derrama; se escala desde el centro de la foto para que
        // coincida con la nítida.
        Image(
            borrosa, null,
            contentScale = ContentScale.FillBounds,
            colorFilter = if (funde == FundeSangre.COLORES) FILTRO_COLORES else FILTRO_NIEBLA,
            modifier = Modifier
                .layout { m, c ->
                    val h = total.roundToPx()
                    // A todo lo ancho: sin el mínimo, la imagen se medía a su tamaño (64 px) y quedaba una tira en la orilla.
                    val p = m.measure(c.copy(minWidth = c.maxWidth, minHeight = h, maxHeight = h))
                    layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
                }
                .graphicsLayer {
                    val t = transformacion()
                    alpha = t.alfa
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    val t = transformacion()
                    if (t.apagado > 0f) drawRect(Color.Black.copy(alpha = t.apagado))
                    drawRect(
                        Brush.verticalGradient(0f to Color.Black, orillaDesde to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .graphicsLayer {
                    val t = transformacion()
                    transformOrigin = TransformOrigin(.5f, (alto / 2) / total)
                    scaleX = t.escala
                    scaleY = t.escala
                },
        )
    }
    Box(
        Modifier.fillMaxSize().clipToBounds()
            .graphicsLayer {
                alpha = transformacion().alfa
                if (fotoDesde < 1f) compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                val t = transformacion()
                if (t.apagado > 0f) drawRect(Color.Black.copy(alpha = t.apagado))
                if (fotoDesde < 1f) drawRect(
                    Brush.verticalGradient(0f to Color.Black, fotoDesde to Color.Black, fotoHasta to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        PintarImagenArriba(
            img, playlist, orden, ancho,
            Modifier.fillMaxSize().graphicsLayer {
                val t = transformacion()
                scaleX = t.escala
                scaleY = t.escala
                translationX = t.corrimiento * size.width
                translationY = t.corrimiento * size.height
            },
        )
    }
}

/**
 * Una sola imagen al centro (la portada o lo que suena), con un resplandor de sus colores detrás que respira mientras
 * suena. Al cambiar, la de enfrente se inclina hacia atrás y se hunde, y la nueva sube con un rebotito.
 */
@Composable
internal fun ArribaPortadaSola(imagen: ImagenArriba, sonando: Boolean, playlist: Playlist, orden: List<Song>, onTocar: () -> Unit) {
    val forma = RoundedCornerShape(12.dp)
    val respira = rememberVaiven(sonando, 3200)
    val sale = FastOutSlowInEasing
    val sube = CubicBezierEasing(.34f, 1.56f, .64f, 1f)
    Box(Modifier.fillMaxWidth().padding(top = 16.dp).height(232.dp), contentAlignment = Alignment.Center) {
        Crossfade(imagen, animationSpec = tween(900), label = "resplandor") { img ->
            val luz = rememberDesenfocada(img, playlist, orden)
            if (luz != null) Image(
                luz, null,
                contentScale = ContentScale.FillBounds,
                colorFilter = FILTRO_COLORES,
                modifier = Modifier.size(232.dp).graphicsLayer {
                    val r = respira.value
                    // Más grande que la portada solo lo que ocupa el desvanecido: lo que asoma es luz, no una forma.
                    scaleX = 1.5f + .06f * r
                    scaleY = scaleX
                    alpha = .5f + .12f * r
                    compositingStrategy = CompositingStrategy.Offscreen
                }.drawWithContent {
                    // Recortado con orilla firme, una portada gris se veía como un disco sólido detrás.
                    drawContent()
                    drawRect(BORDE_RESPLANDOR, blendMode = BlendMode.DstIn)
                },
            )
        }
        Relevo(imagen, 820) { img, avance, nueva, _ ->
            Box(
                Modifier.size(232.dp).graphicsLayer {
                    val t = avance()
                    if (nueva) {
                        val r = sube.transform(((t - .22f) / .78f).coerceIn(0f, 1f))
                        alpha = (((t - .22f) / .78f) * 3f).coerceIn(0f, 1f)
                        translationY = (1f - r) * 56.dp.toPx()
                        scaleX = .9f + .1f * r
                        scaleY = scaleX
                    } else {
                        val s = sale.transform((t / .6f).coerceAtMost(1f))
                        cameraDistance = 12f * density
                        transformOrigin = TransformOrigin(.5f, 1f)
                        rotationX = 24f * s
                        scaleX = 1f - .16f * s
                        scaleY = scaleX
                        translationY = 16.dp.toPx() * s
                        alpha = 1f - s
                    }
                    shadowElevation = 24.dp.toPx()
                    shape = forma
                    clip = true
                }.clickableSinOnda(onTocar),
            ) { PintarImagenArriba(img, playlist, orden, 232.dp, Modifier.fillMaxSize()) }
        }
    }
}

/**
 * Las imágenes abiertas como cartas en la mano, sobre una rueda que gira sobre su eje: al cambiar de canción la rueda
 * se recorre (la que suena llega al frente, la que ya sonó se va por un lado y entra otra por el otro; al regresar,
 * al revés). [foco] es la posición de la rueda, continua; la carta [i] está en `i − foco`.
 */
@Composable
internal fun ArribaAbanico(
    imagenes: List<ImagenArriba>,
    foco: () -> Float,
    playlist: Playlist,
    orden: List<Song>,
    onTocar: (indice: Int, alFrente: Boolean) -> Unit,
) {
    val forma = RoundedCornerShape(12.dp)
    val n = imagenes.size
    if (n == 0) return
    // Qué cartas existen: solo las cercanas al frente (una playlist puede tener cientos).
    val centro by remember(n) { derivedStateOf { foco().roundToInt() } }
    val indices = if (n <= 7) (0 until n).toList() else (-3..3).map { Math.floorMod(centro + it, n) }
    fun lugar(i: Int): Float {
        val p = i - foco()
        return p - n * kotlin.math.round(p / n)
    }
    Box(Modifier.fillMaxWidth().height(248.dp)) {
        indices.forEach { i ->
            key(i) {
                val capa by remember(i, n) { derivedStateOf { -(abs(lugar(i)) * 2).roundToInt() } }
                Box(
                    Modifier.align(Alignment.TopCenter).padding(top = 16.dp).size(176.dp).zIndex(capa.toFloat())
                        .graphicsLayer {
                            val p = lugar(i)
                            val a = abs(p)
                            transformOrigin = TransformOrigin(.5f, 1.3f)
                            rotationZ = p * 13f
                            translationY = a.coerceAtMost(3f) * 6.dp.toPx() - (1f - a.coerceAtMost(1f)) * 8.dp.toPx()
                            // Se apagan al llegar a la orilla de la rueda y en el punto donde una lista corta da la vuelta.
                            alpha = minOf(((2.6f - a) / .6f).coerceIn(0f, 1f), ((n / 2f - a) * 2f).coerceIn(0f, 1f))
                            shadowElevation = 12.dp.toPx()
                            shape = forma
                            clip = true
                        }
                        .clickableSinOnda { onTocar(i, abs(lugar(i)) < .5f) },
                ) { PintarImagenArriba(imagenes[i], playlist, orden, 176.dp, Modifier.fillMaxSize()) }
            }
        }
    }
}

/**
 * Un vinilo con la imagen en la etiqueta; gira mientras suena esta playlist (como el del Inicio). Al cambiar de canción
 * es un cambio de disco: el que suena sale rodando por un lado y entra el nuevo por el otro, frenando.
 */
@Composable
internal fun ArribaDisco(
    imagen: ImagenArriba,
    girando: Boolean,
    cola: List<Song>,
    playlist: Playlist,
    orden: List<Song>,
    onTocar: () -> Unit,
) {
    val angulo = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val gira = girando && !quieto()
    LaunchedEffect(gira) {
        if (!gira) return@LaunchedEffect
        // A 30 por segundo: un disco girando despacio se ve igual y cuesta la tercera parte.
        var antes = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            androidx.compose.runtime.withFrameNanos { ahora ->
                angulo.floatValue = (angulo.floatValue + (ahora - antes) / 1e6f * 360f / 8_000f) % 360f
                antes = ahora
            }
            kotlinx.coroutines.delay(33)
        }
    }
    val sale = CubicBezierEasing(.5f, 0f, .9f, .6f)
    val entra = CubicBezierEasing(.15f, .8f, .2f, 1f)
    Box(Modifier.fillMaxWidth().padding(top = 16.dp).height(232.dp), contentAlignment = Alignment.Center) {
        Relevo(imagen, 1060, direccion = { a, b -> direccionEnCola(a, b, cola) }) { img, avance, nuevo, dir ->
            val etiqueta = rememberBitmapArriba(img, playlist, orden, 128.dp)
            Box(
                Modifier.graphicsLayer {
                    val t = avance()
                    if (nuevo) {
                        val e = entra.transform(((t - .15f) / .85f).coerceIn(0f, 1f))
                        translationX = dir * 1.5f * size.width * (1f - e)
                        rotationZ = dir * 300f * (1f - e)
                    } else {
                        val s = sale.transform((t / .6f).coerceAtMost(1f))
                        translationX = -dir * 1.5f * size.width * s
                        rotationZ = -dir * 160f * s
                        alpha = 1f - .6f * s
                    }
                }.clickableSinOnda(onTocar),
            ) { Disco(etiqueta, lacre = false, lado = 232.dp) { angulo.floatValue } }
        }
    }
}

/**
 * "Mínima", sin imágenes: una raya que toma el color de lo que suena (y se estira un momento al cambiar), los textos
 * de la playlist ([textos]) y un renglón "SONANDO" que sube como marcador de estadio con cada canción.
 */
@Composable
internal fun ArribaMinima(sonando: Song?, cola: List<Song>, playlist: Playlist, orden: List<Song>, textos: @Composable () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val img = sonando?.let { ImagenArriba.DeCancion(it) } ?: ImagenArriba.Portada
    val bmp = rememberBitmapArriba(img, playlist, orden, 48.dp)
    val tonoPl = rememberTonoDePlaylist(playlist, orden)
    val tonoCancion by produceState<Color?>(null, bmp) {
        val b = bmp ?: return@produceState
        value = withContext(Dispatchers.Default) { colorDominante(b) }?.let(::tonoApagado)
    }
    val color by animateColorAsState(if (sonando != null) tonoCancion ?: tonoPl else tonoPl, tween(700), label = "raya")
    val estira = remember { Animatable(0f) }
    val primera = remember { booleanArrayOf(true) }
    LaunchedEffect(sonando?.id) {
        if (primera[0]) { primera[0] = false; return@LaunchedEffect }
        estira.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        estira.animateTo(0f, tween(400, easing = FastOutSlowInEasing))
    }
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.padding(horizontal = 16.dp).size(96.dp, 4.dp).drawBehind {
                val w = (48.dp + 48.dp * estira.value).toPx()
                drawRoundRect(color, size = Size(w, size.height), cornerRadius = CornerRadius(2.dp.toPx()))
            },
        )
        Spacer(Modifier.height(16.dp))
        textos()
        if (sonando != null) {
            Spacer(Modifier.height(16.dp))
            AnimatedContent(
                targetState = sonando,
                transitionSpec = {
                    val d = direccionEnCola(ImagenArriba.DeCancion(initialState), ImagenArriba.DeCancion(targetState), cola)
                    (slideInVertically(tween(480, 120, CubicBezierEasing(.2f, .8f, .2f, 1f))) { d * it } +
                        fadeIn(tween(480, 120))) togetherWith
                        (slideOutVertically(tween(380)) { -d * it } + fadeOut(tween(380)))
                },
                contentKey = { it.id },
                modifier = Modifier.fillMaxWidth().height(20.dp).clipToBounds(),
                label = "sonandoMinima",
            ) { s ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OnixText("SONANDO", size = o.text(11), color = e.tenue, weight = FontWeight.Bold, letterSpacing = .9.sp,
                        maxLines = 1, numerosFijos = false)
                    Spacer(Modifier.width(8.dp))
                    OnixText("${s.title} · ${s.artist}", size = o.text(13), color = e.texto, weight = FontWeight.Medium,
                        maxLines = 1, numerosFijos = false, align = TextAlign.Start, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Lo que dice cada opción de "Qué se ve", según el estilo de arriba. */
internal fun explicacionQueSeVe(arriba: ArribaPlaylist, que: QueSeVe?): String = when (que) {
    QueSeVe.SUENA -> when (arriba) {
        ArribaPlaylist.PASILLO -> "Las cartas son la cola: al cambiar de canción, el pasillo se recorre solo."
        ArribaPlaylist.ABANICO -> "La de enfrente es la que suena; al cambiar de canción, la rueda gira y entra la siguiente."
        ArribaPlaylist.DISCO -> "La etiqueta es la canción que suena; al cambiar, se cambia el disco."
        else -> "La portada de la canción que suena; cambia con cada una."
    }
    QueSeVe.FOTOS -> when (arriba) {
        ArribaPlaylist.SANGRE -> "Tus fotos se van fundiendo una con otra solas, aunque no cambie la canción."
        ArribaPlaylist.ABANICO -> "Tus fotos abiertas en abanico, quietas aunque cambie la canción."
        else -> "Tus fotos se quedan quietas aunque cambie la canción; tú las pasas con el dedo."
    }
    QueSeVe.PORTADA -> if (arriba == ArribaPlaylist.DISCO) "La etiqueta es la portada de la playlist." else "La portada de la playlist, siempre."
    QueSeVe.QUIETA -> "Siempre la portada de la playlist, sin moverse."
    QueSeVe.CON_CADA -> "Al cambiar de canción, la foto nueva aparece acercándose y la otra se apaga debajo; mientras suena, se mueve lento."
    null -> "Sin imágenes: el nombre grande y la lista empieza luego luego."
}

/**
 * "Por dentro" en el editor de la playlist: el estilo de arriba, qué se ve en él (con tus fotos), cómo van las
 * canciones y el fondo. [fondo] es el que se ve hoy (sin elegir, depende de si tiene tono).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeccionPorDentro(
    dentro: DentroPlaylist,
    fondo: FondoPlaylist,
    onCambiar: (DentroPlaylist) -> Unit,
    onAgregarFoto: () -> Unit,
    onQuitarFoto: (String) -> Unit,
) {
    val o = Onix.hoja
    val e = Onix.inicio
    val arriba = dentro.arribaE
    // Aquí sí se ve "Tus fotos" elegido aunque aún no haya fotos (en la playlist, sin fotos se ve lo de siempre).
    val que = QueSeVe.entries.firstOrNull { it.clave == dentro.que }?.takeIf { it in arriba.opciones } ?: arriba.porDefecto

    EtiquetaEditor("Por dentro")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ArribaPlaylist.entries.forEach { a ->
            val si = a == arriba
            Column(
                Modifier.width(80.dp).clickableSinOnda { onCambiar(dentro.copy(arriba = a.clave, que = null)) }
                    .semantics { contentDescription = "Arriba: ${a.nombre}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val forma = RoundedCornerShape(10.dp)
                Box(
                    Modifier.fillMaxWidth().height(56.dp).tarjeta(forma)
                        .border(if (si) 2.dp else 1.dp, if (si) e.texto else e.linea, forma),
                ) { MiniArriba(a, Modifier.fillMaxSize()) }
                Spacer(Modifier.height(6.dp))
                OnixText(a.nombre, size = o.text(11), color = if (si) e.texto else e.tenue,
                    weight = if (si) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, numerosFijos = false)
            }
        }
    }
    if (arriba.opciones.isNotEmpty()) {
        SubtituloEditor("Qué se ve arriba")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            arriba.opciones.forEach { q -> PildoraEditor(q.nombre, q == que) { onCambiar(dentro.copy(que = q.clave)) } }
        }
    }
    Spacer(Modifier.height(8.dp))
    OnixText(explicacionQueSeVe(arriba, que), size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3,
        modifier = Modifier.fillMaxWidth())
    if (que == QueSeVe.FOTOS) {
        SubtituloEditor("Tus fotos · ${dentro.fotos.size} de ${DentroPlaylist.MAX_FOTOS}")
        // En cuadrícula: con hasta 15, en una fila que se desliza no se veían cuántas iban.
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dentro.fotos.forEach { nombre ->
                key(nombre) {
                    Box(Modifier.size(56.dp)) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(e.linea)) {
                            ImagenSuave(rememberPortadaDePlaylist(nombre), Modifier.fillMaxSize())
                        }
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(24.dp).clip(CircleShape)
                                .background(Color.Black).clickableSinOnda { onQuitarFoto(nombre) }
                                .semantics { contentDescription = "Quitar foto" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
            }
            if (dentro.fotos.size < DentroPlaylist.MAX_FOTOS) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, e.tenue, RoundedCornerShape(8.dp))
                        .clickableSinOnda(onAgregarFoto).semantics { contentDescription = "Agregar foto" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Add, null, tint = e.tenue, modifier = Modifier.size(24.dp)) }
            }
        }
        if (dentro.fotos.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            OnixText("Elige las que quieras de tu galería (hasta ${DentroPlaylist.MAX_FOTOS}). Mientras no haya ninguna, se ve lo de siempre.",
                size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
        }
        if (arriba == ArribaPlaylist.SANGRE) {
            SubtituloEditor("Cambian cada")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DentroPlaylist.CADA.forEach { s -> PildoraEditor("$s s", dentro.cada == s) { onCambiar(dentro.copy(cada = s)) } }
            }
        }
    }
    SubtituloEditor("Las canciones")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ListaPlaylist.entries.forEach { l -> PildoraEditor(l.nombre, l == dentro.listaE) { onCambiar(dentro.copy(lista = l.clave)) } }
    }
    if (arriba == ArribaPlaylist.SANGRE) {
        // En "A sangre" la foto misma es el fondo: en vez de elegir fondo, se elige cómo se funde con lo de abajo.
        val funde = dentro.fundeE
        SubtituloEditor("Cómo se funde abajo")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FundeSangre.entries.forEach { f -> PildoraEditor(f.nombre, f == funde) { onCambiar(dentro.copy(funde = f.clave)) } }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(
            when (funde) {
                FundeSangre.APAGA -> "La foto se va apagando en el carbón; abajo, todo carbón."
                FundeSangre.COLORES -> "La orilla de la foto se deshace en sus propios colores, que bajan un poco detrás de los botones. Toda la playlist toma su tono."
                FundeSangre.NIEBLA -> "La orilla de la foto se va desenfocando poco a poco hasta volverse fondo, casi sin color."
            },
            size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth(),
        )
    } else {
        SubtituloEditor("Fondo")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FondoPlaylist.entries.forEach { f -> PildoraEditor(f.nombre, f == fondo) { onCambiar(dentro.copy(fondo = f.clave)) } }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(
            when (fondo) {
                FondoPlaylist.LUZ -> "Lo de arriba, muy desenfocado, detrás de la playlist."
                FondoPlaylist.TONO -> "Una luz del tono de la playlist (el que elegiste o, en automático, el de su portada)."
                FondoPlaylist.LISO -> "Solo el carbón, sin luz."
            },
            size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SubtituloEditor(texto: String) {
    Spacer(Modifier.height(16.dp))
    OnixText(texto, size = Onix.hoja.text(12), color = Onix.inicio.tenue, weight = FontWeight.SemiBold,
        align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun PildoraEditor(texto: String, si: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(if (si) e.texto else e.tarjeta)
            .clickableSinOnda(onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { OnixText(texto, size = Onix.hoja.text(13), color = if (si) e.fondo else e.tenue, weight = FontWeight.SemiBold, maxLines = 1, numerosFijos = false) }
}

/** Dibujito de cada estilo de arriba para el editor (formas, no imágenes: se entienden sin cargar nada). */
@Composable
private fun MiniArriba(a: ArribaPlaylist, modifier: Modifier) {
    val e = Onix.inicio
    val claro = e.tenue.copy(alpha = .6f)
    val medio = e.tenue.copy(alpha = .3f)
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = CornerRadius(3.dp.toPx())
        fun cuadro(centro: Offset, w: Float, h: Float, color: Color) =
            drawRoundRect(color, Offset(centro.x - w / 2, centro.y - h / 2), Size(w, h), r)
        when (a) {
            ArribaPlaylist.PASILLO -> {
                cuadro(Offset(c.x - 20.dp.toPx(), c.y), 14.dp.toPx(), 20.dp.toPx(), medio)
                cuadro(Offset(c.x + 20.dp.toPx(), c.y), 14.dp.toPx(), 20.dp.toPx(), medio)
                cuadro(c, 26.dp.toPx(), 26.dp.toPx(), claro)
            }
            ArribaPlaylist.SANGRE -> {
                drawRect(Brush.verticalGradient(listOf(claro, medio, e.tarjeta)))
                drawRoundRect(e.texto, Offset(8.dp.toPx(), size.height - 12.dp.toPx()), Size(28.dp.toPx(), 4.dp.toPx()), r)
            }
            ArribaPlaylist.PORTADA -> cuadro(c, 30.dp.toPx(), 30.dp.toPx(), claro)
            ArribaPlaylist.ABANICO -> for (k in -2..2) {
                rotate(k * 14f, Offset(c.x, c.y + 28.dp.toPx())) {
                    cuadro(Offset(c.x, c.y - 2.dp.toPx()), 18.dp.toPx(), 18.dp.toPx(), if (k == 0) claro else medio)
                }
            }
            ArribaPlaylist.DISCO -> {
                drawCircle(medio, 22.dp.toPx(), c)
                listOf(18, 14).forEach { drawCircle(e.tarjeta, it.dp.toPx(), c, style = Stroke(1.dp.toPx())) }
                drawCircle(claro, 8.dp.toPx(), c)
            }
            ArribaPlaylist.MINIMA -> {
                drawRoundRect(claro, Offset(8.dp.toPx(), 12.dp.toPx()), Size(16.dp.toPx(), 3.dp.toPx()), r)
                drawRoundRect(e.texto, Offset(8.dp.toPx(), 21.dp.toPx()), Size(44.dp.toPx(), 6.dp.toPx()), r)
                drawRoundRect(e.texto, Offset(8.dp.toPx(), 31.dp.toPx()), Size(30.dp.toPx(), 6.dp.toPx()), r)
            }
        }
    }
}
