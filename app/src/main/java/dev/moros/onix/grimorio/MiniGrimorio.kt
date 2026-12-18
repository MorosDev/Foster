package dev.moros.onix.grimorio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.LocalPosicion
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.IconosRepro
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.tocableHundido
import java.time.LocalDate
import kotlin.math.PI

private val C = ColoresGrimorio

/** Lo que la cápsula necesita saber de la página: número, verso que suena (1..; 0 = ninguno), cuántos y si va velada. */
data class InfoMiniGrimorio(val numero: Int, val verso: Int, val total: Int, val velada: Boolean) {
    /** El texto grabado del anillo: solo página y verso. */
    val anillo: String
        get() = "· PÁGINA ${romano(numero)} · " +
            if (verso > 0) "VERSO ${romano(verso)} DE ${romano(total)} " else "${romano(total)} VERSOS "
}

/** Arma [InfoMiniGrimorio] de la página [p] con la canción que suena. */
fun infoMiniGrimorio(p: PaginaGrimorio, porId: Map<Long, Song>, song: Song?): InfoMiniGrimorio {
    val pares = Grimorio.resolver(p, porId)
    val i = song?.let { s -> pares.indexOfFirst { it.second.id == s.id } } ?: -1
    val clave = pares.getOrNull(i)?.first?.clave ?: song?.let { Grimorio.claveDeCancion(p, it) }
    return InfoMiniGrimorio(p.numero, i + 1, pares.size.coerceAtLeast(p.entradas.size), clave != null && clave !in p.escuchadas)
}

/**
 * La cápsula del Grimorio vestida de Sello ("Anillo grabado"):
 * fondo = la portada desenfocada con un velo vino LIGERO y grano (que se note el color de la canción), a la izquierda
 * el disco con la portada y su anillo de letras grabadas que gira (se para en pausa), título en letra antigua y abajo
 * "I · XXI" en rojo + artista, play blanco sin círculo, ⏭ y el avance como una línea roja en la orilla de abajo.
 * Si la canción aún no se revela: lacre sobre el disco y líneas de tinta en lugar del título.
 *
 * La usan el mini de la app cuando suena una página (64 dp), la pantalla del Grimorio y su cola vieja.
 * [compacta] = la píldora flotante (232 × 56): disco de 48, solo el título y sin ⏭.
 */
@Composable
fun CapsulaGrimorio(
    dia: LocalDate,
    song: Song?,
    titulo: String,
    subtitulo: String,
    sonando: Boolean,
    durationMs: Long,
    conProgreso: Boolean,
    onPlay: () -> Unit,
    /** Tocar la cápsula; null = no toma el toque (la píldora flotante lo maneja ella). */
    onCentro: (() -> Unit)?,
    modifier: Modifier = Modifier,
    alto: Dp = 64.dp,
    extra: (@Composable () -> Unit)? = null,
    info: InfoMiniGrimorio? = null,
    onSiguiente: (() -> Unit)? = null,
    compacta: Boolean = false,
    /** El pellizco de la píldora ya pasó el umbral: se marca la orilla. */
    listo: Boolean = false,
) {
    val forma = RoundedCornerShape(alto / 2)
    val velada = info?.velada == true
    Box(
        modifier.then(if (compacta) Modifier else Modifier.fillMaxWidth()).height(alto)
            .graphicsLayer { shadowElevation = 8.dp.toPx(); shape = forma; clip = true }
            .then(if (onCentro != null) Modifier.clickableSinOnda(onCentro) else Modifier),
    ) {
        FondoCapsula(song)
        Row(
            Modifier.fillMaxSize().padding(start = 4.dp, end = if (compacta) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compacta) 8.dp else 12.dp),
        ) {
            DiscoGrabado(song, info?.anillo ?: "· PÁGINA · ", sonando, velada, if (compacta) 48.dp else 56.dp)
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    Triple(titulo, subtitulo, velada),
                    transitionSpec = {
                        (fadeIn(tween(320, delayMillis = 80)) + slideInVertically(tween(320)) { it / 3 }) togetherWith
                            (fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 3 })
                    },
                    label = "titulo",
                ) { (t, s, v) ->
                    if (v) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LineaDeTinta(if (compacta) 76.dp else 140.dp, 0.5f)
                            LineaDeTinta(if (compacta) 44.dp else 70.dp, 0.22f)
                        }
                    } else Column {
                        OnixText(
                            t, size = 17.sp, color = C.tinta, weight = FontWeight.Normal, align = TextAlign.Start,
                            fontOverride = ImFellEnglish, maxLines = 1, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                        )
                        if (!compacta) Row(verticalAlignment = Alignment.CenterVertically) {
                            if (info != null && info.verso > 0) {
                                OnixText(
                                    "${romano(info.verso)} · ${romano(info.total)}", size = 13.sp, color = C.rojoVivo,
                                    letterSpacing = 1.5.sp, fontOverride = ImFellEnglish, maxLines = 1,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            OnixText(s, size = 12.sp, color = C.tintaTenue, align = TextAlign.Start, maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            extra?.invoke()
            Box(Modifier.size(40.dp).tocableHundido(onPlay, 0.85f), contentAlignment = Alignment.Center) {
                Icon(if (sonando) IconosRepro.pausa else IconosRepro.play, if (sonando) "Pausa" else "Reproducir", tint = C.tinta, modifier = Modifier.size(30.dp))
            }
            if (onSiguiente != null && !compacta) {
                Box(Modifier.size(40.dp).tocableHundido(onSiguiente, 0.85f), contentAlignment = Alignment.Center) {
                    Icon(IconosRepro.siguiente, "Siguiente", tint = C.tinta, modifier = Modifier.size(24.dp))
                }
            }
        }
        if (conProgreso) LineaDeAvance(durationMs, if (compacta) 20.dp else 24.dp, Modifier.align(Alignment.BottomCenter))
        Box(Modifier.matchParentSize().border(if (listo) 2.dp else 1.dp, if (listo) C.rojoVivo else C.lacre.copy(alpha = 0.4f), forma))
    }
}

/** Fondo: portada desenfocada con velo vino ligero (para que se note su color) y grano de papel. */
@Composable
private fun FondoCapsula(song: Song?) {
    val chica = rememberArtwork(song?.uri, 48.dp)
    val grano = remember { granoDePapel() }
    val pincel = remember(grano) { ShaderBrush(ImageShader(grano, TileMode.Repeated, TileMode.Repeated)) }
    Box(Modifier.fillMaxSize().background(C.baseSello)) {
        Crossfade(targetState = chica, animationSpec = tween(800), label = "fondoCapsula") { img ->
            if (img != null) {
                Image(
                    img, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.4f; scaleY = 1.4f }.blur(22.dp, BlurredEdgeTreatment.Rectangle),
                )
            }
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(C.negro.copy(alpha = 0.3f))
                drawRect(Brush.horizontalGradient(0f to C.veloVino.copy(alpha = 0.62f), 0.6f to C.baseSello.copy(alpha = 0.42f), 1f to C.baseSello.copy(alpha = 0.7f)))
                drawRect(pincel, alpha = 0.12f)
            },
        )
    }
}

/** El disco: portada redonda (gira mientras suena) dentro de su anillo de letras grabadas, que gira más lento. */
@Composable
private fun DiscoGrabado(song: Song?, anillo: String, sonando: Boolean, velada: Boolean, tam: Dp) {
    val giro = remember { Animatable(0f) }
    LaunchedEffect(sonando) {
        while (sonando) {
            giro.animateTo(giro.value + 360f, tween(24_000, easing = LinearEasing))
            giro.snapTo(giro.value % 360f)
        }
    }
    val portada = remember { Animatable(0f) }
    LaunchedEffect(sonando) {
        while (sonando) {
            portada.animateTo(portada.value + 360f, tween(12_000, easing = LinearEasing))
            portada.snapTo(portada.value % 360f)
        }
    }
    val dentro = tam * (10f / 56f)
    Box(Modifier.size(tam), contentAlignment = Alignment.Center) {
        AnilloDeLetras(anillo, giro.value, if (tam >= 56.dp) 7.5.sp else 6.5.sp, Modifier.fillMaxSize())
        Box(
            Modifier.size(tam - dentro * 2).graphicsLayer { rotationZ = portada.value }.clip(CircleShape).background(C.vinoOscuro),
            contentAlignment = Alignment.Center,
        ) {
            val arte = rememberArtwork(song?.uri, tam)
            Crossfade(targetState = arte, animationSpec = tween(250), label = "disco") { a ->
                if (a != null) Image(a, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Canvas(Modifier.size(tam - dentro * 2)) {
            val r = size.minDimension / 2f
            drawCircle(C.baseSello, r + 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            drawCircle(C.lacre.copy(alpha = 0.6f), r + 2.5.dp.toPx(), style = Stroke(1.dp.toPx()))
        }
        if (velada || song == null) SellitoLacre(Modifier.size(tam - dentro * 2))
    }
}

/** Letras grabadas alrededor de un círculo, dibujadas una por una (como el anillo del Sello grande). */
@Composable
private fun AnilloDeLetras(texto: String, angulo: Float, tamLetra: TextUnit, modifier: Modifier) {
    val medidor = rememberTextMeasurer()
    val letras = remember(texto, medidor, tamLetra) {
        val estilo = TextStyle(
            fontFamily = ImFellEnglish, fontSize = tamLetra, color = C.tinta.copy(alpha = 0.85f),
            shadow = Shadow(C.negro.copy(alpha = 0.6f), Offset(0f, 1f), 4f),
        )
        texto.map { medidor.measure(it.toString(), estilo) }
    }
    Canvas(modifier) {
        val c = center
        val alto = letras.maxOfOrNull { it.size.height }?.toFloat() ?: 0f
        val r = size.minDimension / 2f - alto * 0.55f
        val circ = (2 * PI * r).toFloat()
        val anchos = letras.map { it.size.width.toFloat() }
        val total = anchos.sum()
        val escala = if (total > circ) circ / total else 1f
        val hueco = if (total >= circ) 0f else (circ - total) / letras.size.coerceAtLeast(1)
        var recorrido = 0f
        rotate(angulo, c) {
            letras.forEachIndexed { k, l ->
                val w = anchos[k] * escala
                rotate((recorrido + w / 2f) / circ * 360f, c) {
                    scale(escala, Offset(c.x, c.y - r)) {
                        drawText(l, topLeft = Offset(c.x - anchos[k] / 2f, c.y - r - l.size.height / 2f))
                    }
                }
                recorrido += w + hueco
            }
        }
    }
}

/** El avance: línea roja de 2 dp en la orilla de abajo, sobre un riel tenue. */
@Composable
private fun LineaDeAvance(duracionMs: Long, margen: Dp, modifier: Modifier) {
    val pos by LocalPosicion.current.collectAsState()
    val objetivo = if (duracionMs > 0) (pos.toFloat() / duracionMs).coerceIn(0f, 1f) else 0f
    val avance by animateFloatAsState(objetivo, tween(500, easing = LinearEasing), label = "avance")
    Box(modifier.padding(horizontal = margen).fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.1f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(avance).background(C.rojoVivo))
    }
}
