package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.EstiloBarra
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TonoMini
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.reproductor

/**
 * Lo que ocupan las pestañas (sin contar la barra del sistema). Es igual en todos los estilos: de aquí salen el aire
 * del final de las listas, dónde se acomoda la cápsula y a dónde regresa el reproductor grande.
 */
val ALTO_BARRA_PESTANAS = 64.dp

private fun Pestana.icono(elegida: Boolean): ImageVector = when (this) {
    Pestana.INICIO -> if (elegida) IconosRepro.inicioGrueso else IconosRepro.inicio
    Pestana.EXPLORAR -> if (elegida) IconosRepro.explorarGrueso else IconosRepro.explorar
    Pestana.BIBLIOTECA -> if (elegida) IconosRepro.bibliotecaGrueso else IconosRepro.biblioteca
}

/**
 * Todo lo de abajo: el fondo del estilo elegido, [mini] (si suena algo y no está flotando) y las pestañas.
 * [song] = de quién es el color en «Una sola pieza»; null si la mini no está aquí o si su portada no se debe adelantar.
 */
@Composable
internal fun BarraDeAbajo(
    estilo: EstiloBarra,
    actual: Pestana,
    onSelect: (Pestana) -> Unit,
    song: Song?,
    modifier: Modifier = Modifier,
    mini: (@Composable () -> Unit)? = null,
) {
    val e = Onix.inicio
    Box(modifier.fillMaxWidth()) {
        when (estilo) {
            EstiloBarra.UNA_PIEZA -> {
                val r = Onix.reproductor
                val forma = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                val tono = if (song != null) tonoMini(song) else TonoMini(e.alzada, e.alzada)
                Box(
                    Modifier.matchParentSize()
                        // El aire alrededor de la mini es parte del bloque: tocarlo no debe abrir la canción de atrás.
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                        .graphicsLayer { shadowElevation = 8.dp.toPx(); shape = forma; clip = true }
                        .fondoConLuz(tono)
                        .drawBehind {
                            // La orilla de arriba, siguiendo las esquinas (abajo y a los lados se sale de la pantalla).
                            val g = 1.dp.toPx()
                            drawRoundRect(
                                r.tinta.copy(alpha = 0.12f), topLeft = Offset(-g, g / 2), size = Size(size.width + 2 * g, size.height + 40.dp.toPx()),
                                cornerRadius = CornerRadius(20.dp.toPx()), style = Stroke(g),
                            )
                        },
                )
            }
            else -> {
                // La lista se va apagando debajo de la mini en vez de cortarse, y tras las pestañas ya no se ve.
                val conMini = mini != null
                Box(
                    Modifier.matchParentSize().drawBehind {
                        val arriba = -24.dp.toPx()
                        val lleno = if (conMini) 56.dp.toPx() else 0f
                        drawRect(
                            Brush.verticalGradient(
                                0f to e.fondo.copy(alpha = 0f), 0.55f to e.fondo.copy(alpha = 0.72f), 1f to e.fondo, startY = arriba, endY = lleno,
                            ),
                            topLeft = Offset(0f, arriba), size = Size(size.width, size.height - arriba),
                        )
                    },
                )
            }
        }
        Column(Modifier.fillMaxWidth()) {
            mini?.invoke()
            ConLetraElegida { PestanasDeAbajo(estilo, actual, onSelect) }
        }
    }
}

/** Las tres pestañas con el dibujo de [estilo]. Toda la franja se queda con los toques: ninguno pasa a la lista de atrás. */
@Composable
private fun PestanasDeAbajo(estilo: EstiloBarra, actual: Pestana, onSelect: (Pestana) -> Unit) {
    val e = Onix.inicio
    val r = Onix.reproductor
    // Dónde quedó cada pestaña (px, dentro de la fila): la raya y la ceja viajan hasta la elegida.
    val lugares = remember { mutableStateMapOf<Pestana, Pair<Float, Float>>() }
    val resorte = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val lugar = lugares[actual]
    val izquierda by animateFloatAsState(lugar?.first ?: 0f, if (lugares.size < Pestana.entries.size) tween(0) else resorte, label = "izquierda")
    val ancho by animateFloatAsState(lugar?.second ?: 0f, if (lugares.size < Pestana.entries.size) tween(0) else resorte, label = "ancho")
    Box(
        Modifier
            .fillMaxWidth()
            .then(if (estilo == EstiloBarra.CARPETA) Modifier.background(e.alzada) else Modifier)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .then(if (LocalSinMargenAbajo.current) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(ALTO_BARRA_PESTANAS)
                .drawBehind {
                    if (ancho <= 0f) return@drawBehind
                    when (estilo) {
                        EstiloBarra.PALABRAS -> {
                            val margen = 8.dp.toPx()
                            val alto = 3.dp.toPx()
                            // El lugar se mide sin el aire de la orilla (8), que aquí sí cuenta.
                            drawRoundRect(
                                e.acento, topLeft = Offset(8.dp.toPx() + izquierda + margen, size.height / 2 + 16.dp.toPx()),
                                size = Size((ancho - 2 * margen).coerceAtLeast(0f), alto), cornerRadius = CornerRadius(alto / 2),
                            )
                        }
                        EstiloBarra.CARPETA -> {
                            val margen = 8.dp.toPx()
                            val radio = 16.dp.toPx()
                            val alto = size.height - 4.dp.toPx() + radio
                            // Empieza arriba de la franja para que solo se redondeen las esquinas de abajo, y se corta en la
                            // orilla: sin el corte le taparía una esquina a la mini.
                            clipRect {
                                drawRoundRect(e.linea, Offset(izquierda + margen, -radio), Size(ancho - 2 * margen, alto + 1.dp.toPx()), CornerRadius(radio))
                                drawRoundRect(e.fondo, Offset(izquierda + margen, -radio), Size(ancho - 2 * margen, alto), CornerRadius(radio))
                            }
                        }
                        else -> Unit
                    }
                }
                .padding(horizontal = if (estilo == EstiloBarra.PALABRAS) 8.dp else 0.dp),
            horizontalArrangement = if (estilo == EstiloBarra.PALABRAS) Arrangement.SpaceBetween else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pestana.entries.forEach { t ->
                val elegida = t == actual
                val sobreCancion = estilo == EstiloBarra.UNA_PIEZA
                val tinta by animateColorAsState(
                    when {
                        elegida -> if (sobreCancion) r.tinta else e.texto
                        else -> if (sobreCancion) r.tinta.copy(alpha = 0.66f) else e.tenue
                    },
                    tween(250), label = "tintaPestana",
                )
                Column(
                    (if (estilo == EstiloBarra.PALABRAS) Modifier else Modifier.weight(1f))
                        .fillMaxHeight()
                        .onGloballyPositioned { c -> lugares[t] = c.positionInParent().x to c.size.width.toFloat() }
                        .clickableSinOnda { onSelect(t) }
                        .semantics(mergeDescendants = true) { contentDescription = t.nombre; selected = elegida; role = Role.Tab }
                        .padding(horizontal = if (estilo == EstiloBarra.PALABRAS) 8.dp else 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (estilo == EstiloBarra.PALABRAS) {
                        OnixText(
                            t.nombre, size = 18.sp, color = tinta, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp,
                            fontOverride = Onix.current.titleFont, numerosFijos = false,
                        )
                    } else {
                        Icon(t.icono(elegida), null, tint = tinta, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(4.dp))
                        OnixText(t.nombre, size = 12.sp, color = tinta, weight = if (elegida) FontWeight.Bold else FontWeight.SemiBold, numerosFijos = false)
                    }
                }
            }
        }
    }
}

/** La barra de verdad, chiquita y quieta, para escogerla en Ajustes. */
@Composable
internal fun MiniaturaBarra(estilo: EstiloBarra, song: Song?, modifier: Modifier = Modifier) {
    val e = Onix.inicio
    val r = Onix.reproductor
    BoxWithConstraints(modifier.background(e.fondo)) {
        val escala = maxWidth / ANCHO_MUESTRA
        Box(
            Modifier.fillMaxSize().wrapContentSize(Alignment.BottomStart, unbounded = true)
                .requiredWidth(ANCHO_MUESTRA)
                .graphicsLayer { scaleX = escala; scaleY = escala; transformOrigin = TransformOrigin(0f, 1f) },
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalSinMargenAbajo provides true) {
                BarraDeAbajo(estilo, Pestana.INICIO, {}, song) {
                    val tono = tonoMini(song)
                    val forma = RoundedCornerShape(16.dp)
                    Row(
                        Modifier.fillMaxWidth().height(MedidasMini.espacio).padding(MedidasMini.margen).clip(forma)
                            .then(if (estilo == EstiloBarra.UNA_PIEZA) Modifier else Modifier.fondoConLuz(tono)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(r.hueco)) { if (song != null) ArtThumb(song, 48.dp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.width(128.dp).height(8.dp).background(r.tinta, RoundedCornerShape(4.dp)))
                            Box(Modifier.width(80.dp).height(6.dp).background(r.tinta.copy(alpha = 0.5f), RoundedCornerShape(3.dp)))
                        }
                        Icon(IconosRepro.pausa, null, tint = r.tinta, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }
}

private val ANCHO_MUESTRA = 360.dp

/** true en la muestra de Ajustes: ahí no hay barra del sistema que esquivar. */
private val LocalSinMargenAbajo = androidx.compose.runtime.staticCompositionLocalOf { false }
