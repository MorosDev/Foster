package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.grimorio.ColoresGrimorio
import dev.moros.onix.theme.BarraElegida
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.BotonesDelSistemaClaros
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.EstiloBarra
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TonoMini
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.reproductor
import dev.moros.onix.theme.paraLaCancion
import dev.moros.onix.theme.temaDelGrimorio
import kotlin.math.roundToInt

/**
 * Lo que ocupan las pestañas (sin contar la barra del sistema). Es igual en todos los estilos abiertos: de aquí salen el aire
 * del final de las listas, dónde se acomoda la cápsula y a dónde regresa el reproductor grande.
 */
val ALTO_BARRA_PESTANAS = 64.dp

internal fun Pestana.icono(elegida: Boolean): ImageVector = when (this) {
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
    /**
     * Solo la cápsula: ya bajaste en la lista y se aprieta. [onAbrir] = tocó el círculo para volver a verla completa. Es una
     * función para que al encogerse se rehaga la barra y no toda la app, que es quien la dibuja.
     */
    encogida: () -> Boolean = { false },
    onAbrir: () -> Unit = {},
    /** Suena una página del Grimorio: los estilos en bloque se visten de vino completos, no solo la mini. */
    grimorio: Boolean = false,
    /** De qué color es la página donde llega la barra; null = el fondo del tema. Se lee al dibujar, porque cambia al bajar y con cada pestaña. */
    piso: () -> Color? = { null },
    mini: (@Composable () -> Unit)? = null,
) {
    val deLaApp = Onix.current
    val delTema = Onix.inicio.fondo
    val fondo = { piso() ?: delTema }
    val enBloque = estilo == EstiloBarra.CAPSULA || estilo == EstiloBarra.UNA_PIEZA
    val vino = grimorio && enBloque
    // Un bloque va oscuro también en una app clara: es de la canción, como el reproductor que se abre desde ahí. En las otras las pestañas son
    // parte de la página y solo la mini va oscura.
    // El mismo ConTema con otro valor, no un «if»: al cambiar de rama la mini perdería lo que lleva (que la estén jalando).
    ConTema(remember(deLaApp, vino, enBloque) { if (vino) temaDelGrimorio(deLaApp) else if (enBloque) deLaApp.paraLaCancion() else deLaApp }) {
        // El de una sola pieza llega hasta detrás de los botones del celular.
        if (estilo == EstiloBarra.UNA_PIEZA && !LocalSinMargenAbajo.current) BotonesDelSistemaClaros()
        if (estilo == EstiloBarra.CAPSULA) CapsulaDeAbajo(actual, onSelect, fondo, tonoDelBloque(song, vino), encogida, onAbrir, modifier, mini)
        else BarraPegada(estilo, actual, onSelect, fondo, tonoDelBloque(song, vino), modifier, mini)
    }
}

/** El color de los estilos en bloque: el de la canción, el vino del Grimorio o, sin nada, el de una tarjeta alzada. */
@Composable
private fun tonoDelBloque(song: Song?, vino: Boolean): TonoMini {
    val alzada = Onix.inicio.alzada
    val tono = if (song != null) tonoMini(song) else TonoMini(alzada, alzada)
    val v by animateFloatAsState(if (vino) 1f else 0f, tween(900), label = "vinoDelBloque")
    return TonoMini(lerp(tono.fondo, ColoresGrimorio.veloVino, v), lerp(tono.luz, ColoresGrimorio.lacreOscuro, v))
}

/** Los estilos pegados a la orilla de abajo, que siempre miden lo mismo. */
@Composable
private fun BarraPegada(
    estilo: EstiloBarra,
    actual: Pestana,
    onSelect: (Pestana) -> Unit,
    fondo: () -> Color,
    tono: TonoMini,
    modifier: Modifier,
    mini: (@Composable () -> Unit)?,
) {
    val e = Onix.inicio
    Box(modifier.fillMaxWidth()) {
        when (estilo) {
            EstiloBarra.UNA_PIEZA -> {
                val r = Onix.reproductor
                val forma = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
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
                        val piso = fondo()
                        drawRect(
                            Brush.verticalGradient(
                                0f to piso.copy(alpha = 0f), 0.55f to piso.copy(alpha = 0.72f), 1f to piso, startY = arriba, endY = lleno,
                            ),
                            topLeft = Offset(0f, arriba), size = Size(size.width, size.height - arriba),
                        )
                    },
                )
            }
        }
        Column(Modifier.fillMaxWidth()) {
            mini?.invoke()
            ConLetraElegida { PestanasDeAbajo(estilo, actual, onSelect, fondo) }
        }
    }
}

/** Las tres pestañas con el dibujo de [estilo]. Toda la franja se queda con los toques: ninguno pasa a la lista de atrás. */
@Composable
private fun PestanasDeAbajo(estilo: EstiloBarra, actual: Pestana, onSelect: (Pestana) -> Unit, fondo: () -> Color) {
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
                                drawRoundRect(fondo(), Offset(izquierda + margen, -radio), Size(ancho - 2 * margen, alto), CornerRadius(radio))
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

/**
 * Si la cápsula va encogida: se aprieta al bajar en cualquier lista y se abre al subir o al llegar al final (ahí la lista ya
 * deja el hueco completo). Solo mira cuánto se movió la lista, nunca le quita nada.
 */
@Stable
internal class EncogeBarra(private val umbral: Float) : NestedScrollConnection {
    var encogida by mutableStateOf(false)
        private set
    private var recorrido = 0f

    fun abrir() {
        encogida = false
        recorrido = 0f
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y < 0f) {
            abrir()
        } else if (consumed.y != 0f) {
            // Al cambiar de sentido se cuenta desde cero: un temblor del dedo no la abre y la cierra.
            if (recorrido * consumed.y < 0f) recorrido = 0f
            recorrido += consumed.y
            if (recorrido < -umbral) encogida = true else if (recorrido > umbral) encogida = false
        }
        return Offset.Zero
    }
}

private val ALTO_RENGLON = 64.dp
private val AIRE_CAPSULA = 8.dp
private val CIRCULO = 48.dp
private val MAS_LARGA = Pestana.entries.maxBy { it.nombre.length }.nombre

/**
 * «Cápsula»: un bloque del color de la canción, con ella arriba y las pestañas abajo. Encogida es un solo renglón: tu
 * pestaña se vuelve un círculo a la izquierda y la canción baja a su lado. Nada aparece ni desaparece de golpe; las
 * pestañas nunca cambian de altura, la que se mueve es la canción. Abierta, la mini queda en el mismo lugar que con las
 * demás barras (de ahí la jala el dedo y ahí regresa el reproductor grande).
 */
@Composable
private fun CapsulaDeAbajo(
    actual: Pestana,
    onSelect: (Pestana) -> Unit,
    /** El de la pantalla de atrás, en el que se apaga la lista. */
    fondo: () -> Color,
    tono: TonoMini,
    encogida: () -> Boolean,
    onAbrir: () -> Unit,
    modifier: Modifier,
    mini: (@Composable () -> Unit)?,
) {
    val e = Onix.inicio
    val r = Onix.reproductor
    val conMini = mini != null
    val chica = encogida() && conMini
    val paso = tween<Float>(380, easing = CubicBezierEasing(0.3f, 0f, 0f, 1f))
    // Dos valores y no uno: sin canción el bloque también es de un renglón, pero con las tres pestañas.
    val abierta = animateFloatAsState(if (conMini && !chica) 1f else 0f, paso, label = "capsulaAbierta")
    val apretada = animateFloatAsState(if (chica) 1f else 0f, paso, label = "capsulaApretada")
    val abajo: Dp = if (LocalSinMargenAbajo.current) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier.fillMaxWidth().height(MedidasMini.espacio + ALTO_BARRA_PESTANAS + abajo).drawBehind {
            // La lista se apaga detrás del bloque, a la altura que tenga: por las orillas no se debe ver pasar.
            val orilla = size.height - (abajo + AIRE_CAPSULA + ALTO_RENGLON * (1f + abierta.value)).toPx()
            val arriba = orilla - 24.dp.toPx()
            val piso = fondo()
            drawRect(
                Brush.verticalGradient(
                    0f to piso.copy(alpha = 0f), 0.55f to piso.copy(alpha = 0.72f), 1f to piso, startY = arriba, endY = orilla + 56.dp.toPx(),
                ),
                topLeft = Offset(0f, arriba), size = Size(size.width, size.height - arriba),
            )
        },
    ) {
        // El bloque y el aire a su alrededor se quedan con los toques; lo de arriba, si va encogida, es de la lista.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .layout { medible, restr ->
                    val alto = (abajo + AIRE_CAPSULA).roundToPx() + (ALTO_RENGLON.toPx() * (1f + abierta.value)).roundToInt()
                    val p = medible.measure(restr.copy(minHeight = alto, maxHeight = alto))
                    layout(p.width, alto) { p.place(0, 0) }
                }
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .padding(start = AIRE_CAPSULA, end = AIRE_CAPSULA, bottom = AIRE_CAPSULA + abajo),
        ) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        shadowElevation = 8.dp.toPx()
                        shape = RoundedCornerShape(entre(32f, 28f, abierta.value).dp)
                        clip = true
                        // Casi opaco y no del todo: a algo opaco Android no le dibuja la sombra por dentro y, tan alto y tan
                        // abajo en la pantalla, se asomaba una raya sin sombra bajo la orilla (en los temas claros).
                        alpha = 0.99f
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .fondoConLuz(tono)
                    .drawBehind {
                        val g = 1.dp.toPx()
                        drawRoundRect(
                            r.tinta.copy(alpha = 0.10f), topLeft = Offset(g / 2, g / 2), size = Size(size.width - g, size.height - g),
                            cornerRadius = CornerRadius(entre(32f, 28f, abierta.value).dp.toPx() - g / 2), style = Stroke(g),
                        )
                    },
            )
        }
        if (mini != null) {
            Box(
                Modifier
                    .layout { medible, restr ->
                        val x = ((CIRCULO + AIRE_CAPSULA).toPx() * apretada.value).roundToInt()
                        val p = medible.measure(Constraints.fixedWidth(restr.maxWidth - x))
                        layout(restr.maxWidth, p.height) { p.place(x, (ALTO_RENGLON.toPx() * (1f - abierta.value)).roundToInt()) }
                    }
                    // Si la canción apenas llegó, aparece mientras el bloque crece.
                    .graphicsLayer { alpha = (abierta.value + apretada.value).coerceIn(0f, 1f) },
            ) { mini() }
        }
        // Van encima de la mini, pero encogidas no toman toques: los de su renglón son de la canción.
        ConLetraElegida {
            val lugar by animateFloatAsState(
                actual.ordinal.toFloat(), spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow), label = "lugarCapsula",
            )
            Row(
                Modifier.align(Alignment.BottomCenter)
                    .padding(start = AIRE_CAPSULA * 2, end = AIRE_CAPSULA * 2, bottom = AIRE_CAPSULA * 2 + abajo)
                    .fillMaxWidth().height(CIRCULO)
                    .drawBehind {
                        val k = apretada.value
                        val tercio = size.width / Pestana.entries.size
                        drawRoundRect(
                            lerp(r.tinta.copy(alpha = 0.11f), e.principal, k), topLeft = Offset(lugar * tercio * (1f - k), 0f),
                            size = Size(entre(tercio, size.height, k), size.height), cornerRadius = CornerRadius(size.height / 2),
                        )
                    },
            ) {
                Pestana.entries.forEach { t -> PestanaCapsula(t, t == actual, chica, { apretada.value }, Modifier.weight(1f)) { onSelect(t) } }
            }
        }
        if (chica) {
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = AIRE_CAPSULA, bottom = AIRE_CAPSULA + abajo).size(ALTO_RENGLON)
                    .clickableSinOnda(onAbrir)
                    .semantics { contentDescription = "Ver las pestañas"; role = Role.Button },
            )
        }
    }
}

/** Ícono y nombre en un renglón. La elegida lleva su ícono al centro del círculo conforme se aprieta; las otras se apagan. */
@Composable
private fun PestanaCapsula(t: Pestana, elegida: Boolean, chica: Boolean, apretada: () -> Float, modifier: Modifier, onClick: () -> Unit) {
    val r = Onix.reproductor
    val sobrePrincipal = Onix.inicio.sobrePrincipal
    val tinta by animateColorAsState(
        if (!elegida) r.tinta.copy(alpha = 0.66f) else if (chica) sobrePrincipal else r.tinta, tween(300), label = "tintaCapsula",
    )
    Layout(
        content = {
            Icon(t.icono(elegida), null, tint = tinta, modifier = Modifier.size(24.dp))
            OnixText(t.nombre, size = 13.sp, color = tinta, weight = FontWeight.Bold, numerosFijos = false)
            // Solo para medir: el nombre más largo decide el tamaño de los tres.
            OnixText(MAS_LARGA, size = 13.sp, color = tinta, weight = FontWeight.Bold, numerosFijos = false, modifier = Modifier.clearAndSetSemantics {})
        },
        modifier = modifier.fillMaxHeight()
            .graphicsLayer { alpha = if (elegida) 1f else (1f - apretada() * 2.5f).coerceIn(0f, 1f) }
            .then(
                if (chica) Modifier.clearAndSetSemantics {}
                else Modifier.clickableSinOnda(onClick).semantics(mergeDescendants = true) { contentDescription = t.nombre; selected = elegida; role = Role.Tab },
            ),
    ) { (icono, letra, larga), restr ->
        val i = icono.measure(Constraints())
        val l = letra.measure(Constraints())
        val hueco = 8.dp.roundToPx()
        // Con la letra del celular en grande el nombre no cabe junto al ícono: se achican los tres lo justo en vez de cortarse.
        val escala = ((restr.maxWidth - 16.dp.roundToPx() - i.width - hueco).toFloat() / larga.measure(Constraints()).width.coerceAtLeast(1)).coerceIn(0.1f, 1f)
        val ancho = i.width + hueco + l.width * escala
        layout(restr.maxWidth, restr.maxHeight) {
            val k = if (elegida) apretada() else 0f
            val x = entre((restr.maxWidth - ancho) / 2f, (restr.maxHeight - i.width) / 2f - t.ordinal * restr.maxWidth, k).roundToInt()
            i.place(x, (restr.maxHeight - i.height) / 2)
            l.placeWithLayer(x + i.width + hueco, (restr.maxHeight - l.height) / 2) {
                scaleX = escala
                scaleY = escala
                transformOrigin = TransformOrigin(0f, 0.5f)
                alpha = (1f - k * 3f).coerceIn(0f, 1f)
            }
        }
    }
}

/** El aviso de deshacer, siempre a la misma distancia de la barra: baja con la cápsula cuando va en un solo renglón. */
@Composable
internal fun DeshacerSobreLaBarra(aviso: AvisoDeshacer?, onCerrar: () -> Unit, conMini: Boolean, encoge: EncogeBarra, modifier: Modifier = Modifier) {
    // En Disco la barra siempre es de un renglón: el disco va a un lado, no encima.
    val deUnRenglon = DisenoElegido.diseno == Diseno.DISCO || (BarraElegida.estilo == EstiloBarra.CAPSULA && (encoge.encogida || !conMini))
    val alto = animateDpAsState(
        if (deUnRenglon) ALTO_RENGLON + AIRE_CAPSULA * 2 else (if (conMini) MedidasMini.espacio else 0.dp) + ALTO_BARRA_PESTANAS, label = "sobreLaBarra",
    )
    BarraDeshacer(aviso, onCerrar, modifier.windowInsetsPadding(WindowInsets.navigationBars).offset { IntOffset(0, -alto.value.roundToPx()) })
}

/** La barra de verdad, chiquita y quieta, para escogerla en Ajustes. */
@Composable
internal fun MiniaturaBarra(estilo: EstiloBarra, song: Song?, modifier: Modifier = Modifier, encogida: Boolean = false) {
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
                BarraDeAbajo(estilo, Pestana.INICIO, {}, song, encogida = { encogida }) {
                    val tono = tonoMini(song)
                    val forma = RoundedCornerShape(16.dp)
                    Row(
                        Modifier.fillMaxWidth().height(MedidasMini.espacio).padding(MedidasMini.margen).clip(forma)
                            .then(if (estilo == EstiloBarra.UNA_PIEZA || estilo == EstiloBarra.CAPSULA) Modifier else Modifier.fondoConLuz(tono)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(if (estilo == EstiloBarra.CAPSULA) 20.dp else 8.dp)).background(r.hueco)) { if (song != null) ArtThumb(song, 48.dp) }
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
