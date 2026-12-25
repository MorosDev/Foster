package dev.moros.onix.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.R
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.inicial
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.data.rememberPortadaDePlaylist
import dev.moros.onix.grimorio.rememberFotoDelArtista
import dev.moros.onix.theme.BIENVENIDA
import dev.moros.onix.theme.Unbounded
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Lo más que se dibuja de los artistas elegidos: más planetas ya no caben entre los brazos. */
private const val MAX_PLANETAS = 8

/** Colores de reserva de los planetas (mientras llega la foto) y de su brillo al tocarlos. */
private val COLORES = listOf(
    Color(0xFFC9523B), Color(0xFF3B7BC9), Color(0xFF8A4FC9), Color(0xFF3BA88A),
    Color(0xFFC99A3B), Color(0xFFC93B7B), Color(0xFF4FA3C9), Color(0xFFC96F3B),
)
private val FONDO = Color(0xFF070707)
private val HUESO = Color(0xFFF2F2F2)

/** Un puntito de la galaxia: distancia al centro (dp), ángulo y cuánto brilla (0..1, fijo). */
private class Punto(val d: Float, val a: Float, val s: Float)

/** Lo que cambia con el dedo y el tiempo; se lee al dibujar (el reloj ya obliga a redibujar cada cuadro). */
private class Giro {
    var rot = 0f
    var vel = 0f
    var inc = 0.6f
    var arrastrando = false
    val ondas = ArrayList<Float>()
    val pulsos = FloatArray(MAX_PLANETAS) { -9f }
    val posiciones = Array(MAX_PLANETAS) { Offset.Unspecified }
}

/** Generador fijo (siempre la misma galaxia). */
private fun semilla(n: Long): () -> Float {
    var s = n
    return { s = (s * 16807) % 2147483647; s / 2147483647f }
}

private fun rebote(x: Float): Float {
    if (x <= 0f) return 0f
    val y = x - 1f
    return 1f + 2.70158f * y * y * y + 1.70158f * y * y
}

private fun sale(x: Float) = 1f - (1f - x).pow(3)

/**
 * "Todo listo" de la bienvenida: una galaxia espiral con los artistas que elegiste como planetas (con su foto, sin
 * nombres) y tú en el centro (tu foto, tu inicial o, sin nada, la F de Foster). Se puede mover: de lado gira con
 * inercia, de arriba abajo se inclina, tocar un planeta lo hace brillar y tocar el centro suelta una onda.
 */
@Composable
internal fun GalaxiaListo(perfil: Perfil, artistas: List<String>, onEntrar: () -> Unit) {
    val reloj = rememberReloj()
    val giro = remember { Giro() }
    // En modo ligero, menos de la mitad de puntos: la forma de los brazos se sigue viendo.
    val cuantosPuntos = if (ModoLigero.activo) 360 else 900
    val puntos = remember(cuantosPuntos) {
        val r = semilla(9)
        List(cuantosPuntos) { i ->
            val d = r().pow(0.7f) * 150f
            Punto(d, d * 0.036f + (i % 2) * PI.toFloat() + (r() - 0.5f) * 0.6f, r())
        }
    }
    val estrellas = remember { val r = semilla(3); List(90) { floatArrayOf(r(), r(), 0.2f + r() * 0.8f, r() * 6.3f) } }
    val elegidos = remember(artistas) { artistas.take(MAX_PLANETAS) }
    val fotos: List<ImageBitmap?> = elegidos.map { n -> key(n) { rememberImagenRemota(rememberFotoDelArtista(n)) } }
    val fotoPerfil = rememberPortadaDePlaylist(perfil.foto)
    val f = rememberVectorPainter(ImageVector.vectorResource(R.drawable.foster_f))
    val densidad = LocalDensity.current
    val pintura = remember { android.graphics.Paint().apply { strokeCap = android.graphics.Paint.Cap.SQUARE } }
    val tandas = remember(puntos) { Array(10) { FloatArray(puntos.size * 2) } }
    val cuantos = remember { IntArray(10) }

    // Inercia: al soltar, la velocidad se apaga y vuelve al paso lento de siempre.
    LaunchedEffect(Unit) {
        var antes = withFrameNanos { it }
        while (true) withFrameNanos { ahora ->
            val dt = min(0.05f, (ahora - antes) / 1e9f)
            antes = ahora
            if (!giro.arrastrando) {
                giro.vel *= 0.12f.pow(dt)
                giro.rot += (0.18f + giro.vel) * dt
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(FONDO)) {
        val alto = maxHeight
        val cy = alto * 0.38f
        // La galaxia se diseñó para 304 dp de ancho; en pantallas más anchas crece un poco.
        val u = (maxWidth.value / 304f).coerceIn(1f, 1.25f)

        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                val unDp = density
                awaitEachGesture {
                    val abajo = awaitFirstDown()
                    var movio = false
                    var ultimo = abajo.position
                    var tUltimo = abajo.uptimeMillis
                    giro.arrastrando = true
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                        if (!c.pressed) break
                        val dx = (c.position.x - ultimo.x) / unDp
                        val dy = (c.position.y - ultimo.y) / unDp
                        if ((c.position - abajo.position).getDistance() / unDp > 6f) movio = true
                        if (movio) {
                            val dtMs = (c.uptimeMillis - tUltimo).coerceAtLeast(1L)
                            giro.rot += dx * 0.012f
                            giro.vel = dx * 0.012f / dtMs * 1000f
                            giro.inc = (giro.inc + dy * 0.004f).coerceIn(0.25f, 1f)
                            c.consume()
                        }
                        if (c.positionChange() != Offset.Zero) { ultimo = c.position; tUltimo = c.uptimeMillis }
                    }
                    giro.arrastrando = false
                    if (!movio) {
                        val t = reloj.value
                        val p = abajo.position
                        val centro = Offset(size.width / 2f, cy.toPx())
                        if ((p - centro).getDistance() < 34.dp.toPx()) giro.ondas += t
                        else {
                            var mejor = -1
                            var dm = 30.dp.toPx()
                            giro.posiciones.forEachIndexed { i, q ->
                                if (q.isSpecified) {
                                    val d = (p - q).getDistance()
                                    if (d < dm) { dm = d; mejor = i }
                                }
                            }
                            if (mejor >= 0) giro.pulsos[mejor] = t
                        }
                    }
                }
            },
        ) {
            val t = reloj.value
            val dp = density
            val cx = size.width / 2f
            val cyPx = cy.toPx()
            val inc = giro.inc
            val aparece = sale((t / 1.4f).coerceIn(0f, 1f))

            drawRect(FONDO)
            // Estrellas del fondo que titilan.
            estrellas.forEach { (x, y, z, fase) ->
                val a = (0.3f + 0.7f * abs(sin(t * 1.2f + fase))) * z * 0.8f
                drawCircle(HUESO.copy(alpha = a), z * dp, Offset(x * size.width, y * size.height))
            }
            // Núcleo: una luz lila suave, inclinada como la galaxia.
            scale(1f, inc, Offset(cx, cyPx)) {
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFD6C8FF).copy(alpha = 0.28f * aparece), Color.Transparent), Offset(cx, cyPx), 90f * u * dp),
                    90f * u * dp, Offset(cx, cyPx),
                )
            }
            // Los 900 puntos, en 10 tandas por brillo (una llamada al lienzo por tanda).
            cuantos.fill(0)
            val lilas = cuantos.size / 2
            puntos.forEach { p ->
                val a = p.a + giro.rot
                val d = p.d * (0.6f + 0.4f * aparece) * u * dp
                val brillo = (1f - p.d / 165f) * (0.4f + 0.6f * p.s)
                val tanda = (brillo * (lilas - 1)).toInt().coerceIn(0, lilas - 1) + if (p.s > 0.9f) lilas else 0
                val arr = tandas[tanda]
                arr[cuantos[tanda]++] = cx + cos(a) * d
                arr[cuantos[tanda]++] = cyPx + sin(a) * d * inc
            }
            pintura.strokeWidth = 1.5f * dp
            drawIntoCanvas { lienzo ->
                for (k in cuantos.indices) {
                    if (cuantos[k] == 0) continue
                    val lila = k >= lilas
                    val nivel = (k % lilas + 0.5f) / lilas
                    pintura.color = (if (lila) Color(0xFFB08CFF) else Color(0xFFF2E7FF)).copy(alpha = (nivel * aparece).coerceIn(0f, 1f)).toArgb()
                    lienzo.nativeCanvas.drawPoints(tandas[k], 0, cuantos[k], pintura)
                }
            }
            // Ondas que salen del centro al tocarlo.
            giro.ondas.removeAll { t - it > 1.5f }
            giro.ondas.forEach { o ->
                val k = (t - o) / 1.4f
                if (k in 0f..1f) {
                    val r = (30f + 150f * k) * u * dp
                    scale(1f, inc, Offset(cx, cyPx)) {
                        drawCircle(HUESO.copy(alpha = (1f - k) * 0.5f), r, Offset(cx, cyPx), style = Stroke(1.5f * dp / inc))
                    }
                }
            }
            // Planetas: los de atrás primero.
            val n = elegidos.size
            val paso = if (n > 1) min(19f, 95f / (n - 1)) else 0f
            val orden = (0 until n).map { i ->
                val d = 52f + i * paso
                val a = d * 0.036f + (i % 2) * PI.toFloat() + 0.25f + i * 0.15f + giro.rot
                val pos = Offset(cx + cos(a) * d * u * dp, cyPx + sin(a) * d * u * dp * inc)
                giro.posiciones[i] = pos
                Triple(i, pos, sin(a))
            }.sortedBy { it.third }
            orden.forEach { (i, pos, z) ->
                val k = rebote(tramo(t, 0.9f + i * 0.16f, 0.5f))
                val pu = t - giro.pulsos[i]
                val ex = if (pu >= 0f && pu < 0.9f) sin(pu / 0.9f * PI.toFloat()) else 0f
                val r = (13f + z * (1f - inc) * 5f) * k * (1f + 0.45f * ex) * dp
                if (r <= 0f) return@forEach
                val color = COLORES[i % COLORES.size]
                if (ex > 0f) drawCircle(
                    Brush.radialGradient(listOf(color.copy(alpha = 0.53f), color.copy(alpha = 0f)), pos, r * 3f), r * 3f, pos,
                )
                planeta(pos, r, color, fotos.getOrNull(i))
            }
        }

        // Tú, en el centro.
        Box(
            Modifier.offset { IntOffset(0, (cy - 28.dp).roundToPx()) }.align(Alignment.TopCenter).size(56.dp)
                .graphicsLayer { val k = rebote(tramo(reloj.value, 0.1f, 0.5f)); scaleX = k; scaleY = k }
                .clip(CircleShape)
                .background(if (fotoPerfil == null && perfil.nombre.isBlank()) HUESO else Color(0xFF3A3A3A))
                .border(2.dp, HUESO, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when {
                fotoPerfil != null -> Image(fotoPerfil, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                perfil.nombre.isNotBlank() -> OnixTextoGalaxia(inicial(perfil.nombre), 24, FontWeight.Bold, HUESO)
                else -> Image(f, "Foster", colorFilter = ColorFilter.tint(Color(0xFF0A0A0A)), modifier = Modifier.height(33.dp))
            }
        }

        // Pista para que se sepa que se puede mover; se va sola.
        Box(
            Modifier.offset { IntOffset(0, (cy + 170.dp).roundToPx()) }.fillMaxWidth()
                .graphicsLayer {
                    val t = reloj.value
                    alpha = tramo(t, 2.6f, 0.6f) * (1f - tramo(t, 7f, 0.6f))
                },
            contentAlignment = Alignment.Center,
        ) {
            OnixTextoGalaxia("Desliza para girar · toca un planeta", 11, FontWeight.Normal, HUESO.copy(alpha = 0.45f), espaciado = 0.66f)
        }

        // Pie: "Todo listo" y el botón para entrar.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
                .graphicsLayer {
                    val k = sale(tramo(reloj.value, 2f, 0.7f))
                    alpha = k
                    translationY = (1f - k) * 12.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OnixText(
                "Todo listo", 24.sp, HUESO, weight = FontWeight.SemiBold, fontOverride = Unbounded, letterSpacing = (-0.3).sp,
            )
            Spacer(Modifier.height(8.dp))
            OnixText(
                "Este es tu universo. Lo vamos agrandando contigo.", 13.sp, Color(0xFFA3A3A3),
                modifier = Modifier.padding(horizontal = 8.dp), maxLines = 2, fontOverride = dev.moros.onix.theme.LetraFoster.paraTexto(dev.moros.onix.theme.LetraFoster.elegidas.texto),
            )
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(HUESO)
                    .tocableHundido({ if (reloj.value > 2f) onEntrar() }, 0.97f),
                contentAlignment = Alignment.Center,
            ) {
                OnixText("Entrar a Foster", 15.sp, Color(0xFF0A0A0A), weight = FontWeight.Bold, fontOverride = dev.moros.onix.theme.LetraFoster.paraTexto(dev.moros.onix.theme.LetraFoster.elegidas.texto))
            }
        }
    }
}

/** Un planeta: la foto del artista recortada en círculo con luz arriba a la izquierda y sombra en la orilla. */
private fun DrawScope.planeta(c: Offset, r: Float, color: Color, foto: ImageBitmap?) {
    if (foto != null) {
        val circulo = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
        clipPath(circulo) {
            val lado = min(foto.width, foto.height)
            drawImage(
                foto,
                srcOffset = androidx.compose.ui.unit.IntOffset((foto.width - lado) / 2, (foto.height - lado) / 2),
                srcSize = androidx.compose.ui.unit.IntSize(lado, lado),
                dstOffset = androidx.compose.ui.unit.IntOffset((c.x - r).toInt(), (c.y - r).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize((2 * r).toInt(), (2 * r).toInt()),
            )
            drawCircle(
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.28f), 0.35f to Color.Transparent, 0.75f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f),
                    center = c + Offset(-r * 0.4f, -r * 0.5f), radius = r * 1.6f,
                ),
                r, c,
            )
        }
    } else {
        drawCircle(
            Brush.radialGradient(
                0f to Color.White, 0.2f to color, 1f to Color(0xFF0A0A0A),
                center = c + Offset(-r * 0.4f, -r * 0.5f), radius = r * 1.45f,
            ),
            r, c,
        )
    }
}

@Composable
private fun OnixTextoGalaxia(texto: String, tam: Int, peso: FontWeight, color: Color, espaciado: Float = 0f) {
    OnixText(texto, tam.sp, color, weight = peso, letterSpacing = espaciado.sp, fontOverride = dev.moros.onix.theme.LetraFoster.paraTexto(dev.moros.onix.theme.LetraFoster.elegidas.texto))
}
