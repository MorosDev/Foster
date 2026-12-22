package dev.moros.onix.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.R
import dev.moros.onix.data.EstiloPortada
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.CormorantGaramond
import dev.moros.onix.theme.Inter
import dev.moros.onix.theme.TintasPortada
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Una portada que dibuja Foster con lo que sabe de la playlist. Va dentro de [PortadaDePlaylistAdentro], así que se ve
 * igual en la Biblioteca, el Inicio, el Pasillo y el editor. Los textos solo salen cuando la portada es grande: en
 * una fila de 48 dp el nombre ya está al lado y encima no se leería.
 */
@Composable
internal fun PortadaConEstilo(estilo: EstiloPortada, playlist: Playlist, canciones: List<Song>, lado: Dp, modifier: Modifier = Modifier) {
    val tono = rememberTonoDePlaylist(playlist, canciones)
    when (estilo) {
        EstiloPortada.RECORTE -> PortadaRecorte(playlist.nombre, rememberArtwork(canciones.firstOrNull()?.uri, lado), tono, modifier)
        EstiloPortada.VINILO -> PortadaVinilo(
            rememberArtwork(canciones.firstOrNull()?.uri, lado),
            rememberArtwork((canciones.getOrNull(1) ?: canciones.firstOrNull())?.uri, lado / 2),
            tono, modifier,
        )
        EstiloPortada.HUELLA -> PortadaHuella(playlist.nombre, canciones, tono, modifier)
        EstiloPortada.SELLO -> PortadaSello(playlist.nombre, rememberArtwork(canciones.firstOrNull()?.uri, lado), tono, modifier)
    }
}

/** A partir de este lado la portada lleva textos. */
private val LADO_CON_TEXTO = 120.dp

private fun claro(tono: Color) = lerp(tono, Color.White, 0.45f)
private fun oscuro(tono: Color) = lerp(tono, Color.Black, 0.5f)

// Inter con el grosor más pesado: en Recorte las letras son la ventana a la portada y deben ser anchas.
@OptIn(ExperimentalTextApi::class)
private val InterNegra = FontFamily(
    Font(R.font.inter, weight = FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
)

// ───────────────────────── Recorte ─────────────────────────

/** El nombre enorme en mayúsculas; la portada de la primera canción solo se ve a través de las letras. */
@Composable
private fun PortadaRecorte(nombre: String, imagen: ImageBitmap?, tono: Color, modifier: Modifier) {
    BoxWithConstraints(modifier.background(TintasPortada.carbon)) {
        val texto = nombre.trim().uppercase().ifEmpty { "·" }
        val margen = maxWidth * 0.08f
        val medidor = rememberTextMeasurer()
        val densidad = LocalDensity.current
        val anchoPx = constraints.maxWidth - with(densidad) { (margen * 2).roundToPx() }
        val altoPx = constraints.maxHeight - with(densidad) { (margen * 2).roundToPx() }
        // El tamaño más grande con el que la palabra más larga cabe a lo ancho y todo el nombre cabe a lo alto.
        val estilo = remember(texto, anchoPx, altoPx) {
            val palabra = texto.split(' ').maxByOrNull { it.length } ?: texto
            var px = constraints.maxWidth * 0.24f
            var s = estiloRecorte(px, densidad.fontScale, densidad.density)
            repeat(24) {
                s = estiloRecorte(px, densidad.fontScale, densidad.density)
                val cabePalabra = medidor.measure(palabra, s, softWrap = false).size.width <= anchoPx
                val cabeTodo = medidor.measure(texto, s, constraints = Constraints(maxWidth = max(anchoPx, 1))).size.height <= altoPx
                if (cabePalabra && cabeTodo) return@remember s
                px *= 0.9f
            }
            s
        }
        val claroTono = claro(tono)
        Box(
            Modifier.fillMaxSize()
                // Capa aparte: la portada se pinta solo donde ya hay letra (SrcIn), sin tocar el fondo.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (imagen != null) dibujarRecortada(imagen, BlendMode.SrcIn)
                    else drawRect(Brush.linearGradient(listOf(claroTono, Color.White)), blendMode = BlendMode.SrcIn)
                },
        ) {
            // BasicText y no OnixText: el estilo es el mismo que se midió arriba (tamaño, interlineado), sin ajustes del tema.
            BasicText(texto, Modifier.align(Alignment.BottomStart).padding(margen).fillMaxWidth(), style = estilo)
        }
    }
}

private fun estiloRecorte(px: Float, fontScale: Float, density: Float) = TextStyle(
    fontFamily = InterNegra,
    fontWeight = FontWeight.Black,
    // De px a sp sin depender del tamaño de letra del sistema: la portada es un dibujo, no texto para leer.
    fontSize = (px / density / fontScale).sp,
    lineHeight = 0.92.em,
    letterSpacing = (-0.02).em,
    color = Color.White,
)

/** La imagen cubriendo todo el lienzo (recortada al centro, como ContentScale.Crop). */
private fun DrawScope.dibujarRecortada(imagen: ImageBitmap, modo: BlendMode) {
    val escala = max(size.width / imagen.width, size.height / imagen.height)
    val srcW = (size.width / escala).toInt().coerceIn(1, imagen.width)
    val srcH = (size.height / escala).toInt().coerceIn(1, imagen.height)
    drawImage(
        imagen,
        srcOffset = IntOffset((imagen.width - srcW) / 2, (imagen.height - srcH) / 2),
        srcSize = IntSize(srcW, srcH),
        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        blendMode = modo,
    )
}

// ───────────────────────── Vinilo ─────────────────────────

/** Funda con la portada de la primera canción y el disco asomándose, con la de la segunda de etiqueta. */
@Composable
private fun PortadaVinilo(funda: ImageBitmap?, etiqueta: ImageBitmap?, tono: Color, modifier: Modifier) {
    BoxWithConstraints(modifier.background(Brush.linearGradient(listOf(claro(tono), oscuro(tono))))) {
        val w = maxWidth
        val lado = w * 0.62f
        Box(
            Modifier.offset(w * 0.30f, w * 0.10f).size(lado).shadow(w * 0.04f, CircleShape).clip(CircleShape)
                .drawBehind { dibujarSurcos() },
        ) {
            Box(Modifier.align(Alignment.Center).size(lado * 0.32f).clip(CircleShape).background(tono)) {
                ImagenSuave(etiqueta, Modifier.fillMaxSize())
            }
            Box(Modifier.align(Alignment.Center).size(lado * 0.05f).clip(CircleShape).background(TintasPortada.disco))
        }
        val forma = RoundedCornerShape(w * 0.015f)
        Box(Modifier.offset(w * 0.08f, w * 0.28f).size(lado).shadow(w * 0.05f, forma).clip(forma).background(tono)) {
            ImagenSuave(funda, Modifier.fillMaxSize())
        }
    }
}

internal fun DrawScope.dibujarSurcos() {
    val r = size.minDimension / 2
    drawCircle(TintasPortada.disco)
    val grosor = max(1f, r / 90f)
    var radio = r * 0.36f
    while (radio < r * 0.97f) {
        drawCircle(TintasPortada.surco, radius = radio, style = Stroke(grosor))
        radio += r / 16f
    }
    // Un brillo que da vuelta, como la luz sobre el acetato.
    drawCircle(
        Brush.sweepGradient(
            0f to Color.Transparent, 0.12f to Color.White.copy(alpha = 0.10f), 0.25f to Color.Transparent,
            0.62f to Color.Transparent, 0.75f to Color.White.copy(alpha = 0.07f), 0.88f to Color.Transparent,
            center = center,
        ),
    )
}

// ───────────────────────── Huella ─────────────────────────

/**
 * Una barra por canción, alta según cuántas veces la pusiste (30 s o más). Con más de [MAX_BARRAS] canciones, cada
 * barra junta varias; con pocas, una canción ocupa varias barras. Sin escuchas, la forma sale de las canciones mismas:
 * ninguna playlist se ve igual.
 */
@Composable
private fun PortadaHuella(nombre: String, canciones: List<Song>, tono: Color, modifier: Modifier) {
    // Barato (el conteo de escuchas se comparte y solo se rehace cuando el registro cambia): sin hilo aparte.
    val alturas = remember(canciones, nombre, PlayLog.enMemoria?.size) {
        alturasHuella(canciones.map { it.id }, nombre, PlayLog.vecesPorCancion())
    }
    BoxWithConstraints(modifier.background(TintasPortada.carbon)) {
        val w = maxWidth
        val conTexto = w >= LADO_CON_TEXTO
        val arriba = if (conTexto) 0.16f else 0.18f
        val alto = if (conTexto) 0.44f else 0.64f
        Canvas(Modifier.fillMaxSize()) {
            val x0 = size.width * 0.08f
            val ancho = size.width * 0.84f
            val hueco = max(1f, size.width / 100f)
            val n = alturas.size
            val barra = (ancho - hueco * (n - 1)) / n
            val centro = size.height * (arriba + alto / 2)
            val maxAlto = size.height * alto
            alturas.forEachIndexed { i, v ->
                val h = maxAlto * v
                drawRoundRect(
                    lerp(tono, Color.White, 0.25f + v * 0.6f),
                    topLeft = Offset(x0 + i * (barra + hueco), centro - h / 2),
                    size = Size(barra, h),
                    cornerRadius = CornerRadius(barra / 3),
                )
            }
        }
        if (conTexto) {
            val margen = w * 0.08f
            Box(Modifier.fillMaxSize().padding(start = margen, end = margen, bottom = w * 0.16f), contentAlignment = Alignment.BottomStart) {
                OnixText(nombre, size = (w.value * 0.065f).sp, color = TintasPortada.texto, weight = FontWeight.ExtraBold,
                    maxLines = 2, align = TextAlign.Start, numerosFijos = false, fontOverride = Inter, modifier = Modifier.fillMaxWidth())
            }
            Box(Modifier.fillMaxSize().padding(start = margen, bottom = w * 0.08f), contentAlignment = Alignment.BottomStart) {
                OnixText("HUELLA DE ${canciones.size} ${if (canciones.size == 1) "CANCIÓN" else "CANCIONES"}",
                    size = (w.value * 0.04f).sp, color = TintasPortada.tenue, weight = FontWeight.SemiBold,
                    letterSpacing = 0.08.em, align = TextAlign.Start, numerosFijos = false, fontOverride = Inter)
            }
        }
    }
}

private const val MAX_BARRAS = 28
private const val MIN_BARRAS = 12

/** Alturas de 0.18 a 1. */
internal fun alturasHuella(ids: List<Long>, nombre: String, veces: Map<Long, Int>): List<Float> {
    fun azar(semilla: Long): Float {
        var x = semilla * 6364136223846793005L + 1442695040888963407L
        x = x xor (x ushr 29)
        return ((x ushr 40) and 0xFFFF).toFloat() / 0xFFFF
    }
    if (ids.isEmpty()) return List(20) { i -> 0.18f + 0.82f * azar(nombre.hashCode().toLong() * 31 + i) }
    val n = ids.size.coerceIn(MIN_BARRAS, MAX_BARRAS)
    // Cada barra: las canciones de su tramo (si hay más canciones que barras, se suman).
    val crudas = List(n) { b ->
        val desde = b * ids.size / n
        val hasta = max(desde + 1, (b + 1) * ids.size / n)
        (desde until hasta).sumOf { veces[ids[it]] ?: 0 }.toFloat()
    }
    val tope = crudas.maxOrNull() ?: 0f
    return List(n) { b ->
        // Raíz: una canción puesta 100 veces no aplasta a las demás. Un poco de forma propia para que se note la textura.
        val propia = azar(ids[b * ids.size / n] * 131 + b)
        val f = if (tope > 0f) 0.85f * sqrt(crudas[b] / tope) + 0.15f * propia else propia
        0.18f + 0.82f * f.coerceIn(0f, 1f)
    }
}

// ───────────────────────── Sello ─────────────────────────

/** La portada de la primera canción como estampilla con orilla perforada, y el nombre debajo. */
@Composable
private fun PortadaSello(nombre: String, imagen: ImageBitmap?, tono: Color, modifier: Modifier) {
    val fondo = oscuro(tono)
    BoxWithConstraints(modifier.background(fondo)) {
        val w = maxWidth
        val conTexto = w >= LADO_CON_TEXTO
        val lado = if (conTexto) w * 0.56f else w * 0.72f
        val arriba = if (conTexto) w * 0.10f else (w - lado) / 2
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = arriba).size(lado).rotate(-3f)
                .drawBehind { drawRect(TintasPortada.papel) }
                .drawWithContent {
                    drawContent()
                    // Perforaciones: círculos del color del fondo sobre la orilla del papel.
                    val r = size.minDimension * 0.028f
                    val porLado = 11
                    val paso = size.width / porLado
                    for (i in 0..porLado) {
                        val t = i * paso
                        listOf(Offset(t, 0f), Offset(t, size.height), Offset(0f, t), Offset(size.width, t))
                            .forEach { drawCircle(fondo, r, it) }
                    }
                }
                .padding(lado * 0.09f),
        ) {
            Box(Modifier.fillMaxSize().background(tono)) { ImagenSuave(imagen, Modifier.fillMaxSize()) }
        }
        if (conTexto) {
            Box(Modifier.fillMaxSize().padding(start = w * 0.08f, end = w * 0.08f, bottom = w * 0.07f), contentAlignment = Alignment.BottomCenter) {
                OnixText(nombre, size = (w.value * 0.086f).sp, color = TintasPortada.papel, weight = FontWeight.SemiBold,
                    maxLines = 2, numerosFijos = false, fontOverride = CormorantGaramond, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
