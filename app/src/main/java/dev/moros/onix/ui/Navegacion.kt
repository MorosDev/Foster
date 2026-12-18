package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.exp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Perfil
import dev.moros.onix.theme.Onix

/** Las tres pestañas de abajo. */
enum class Pestana(val nombre: String, val lleno: ImageVector, val vacio: ImageVector) {
    INICIO("Inicio", Icons.Filled.Home, Icons.Outlined.Home),
    EXPLORAR("Explorar", Icons.Filled.Explore, Icons.Outlined.Explore),
    BIBLIOTECA("Biblioteca", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
}

/**
 * true dentro de las pestañas: ahí el mini reproductor y la barra de navegación del sistema
 * los pone el contenedor (abajo de todo), así que cada pantalla solo respeta la barra de estado.
 */
val LocalEnPestanas = staticCompositionLocalOf { false }

/** Margen de las barras del sistema según si la pantalla va dentro de las pestañas o sola. */
@Composable
fun Modifier.margenSistema(): Modifier =
    windowInsetsPadding(if (LocalEnPestanas.current) WindowInsets.statusBars else WindowInsets.systemBars)

/** Lo que ocupa la barra de pestañas fija: 8 de aire para las crestas + 8 + 72 (sin contar la barra del sistema). */
val ALTO_BARRA_PESTANAS = 88.dp

/** Medidas de la ola (dp). */
private const val OLA_ARRIBA = 8f
private const val OLA_HONDO = 16f
private const val OLA_ANCHO = 36f
private const val OLA_CRESTA = 0.35f
private const val OLA_CRESTA_LEJOS = 84f
private const val OLA_CRESTA_ANCHO = 22f
private val COLOR_BARRA = Color(0xFF1C1820)

private fun Pestana.icono(elegida: Boolean): ImageVector = when (this) {
    Pestana.INICIO -> if (elegida) IconosRepro.inicioGrueso else IconosRepro.inicio
    Pestana.EXPLORAR -> if (elegida) IconosRepro.explorarGrueso else IconosRepro.explorar
    Pestana.BIBLIOTECA -> if (elegida) IconosRepro.bibliotecaGrueso else IconosRepro.biblioteca
}

/** Estado de la ola: dónde está el hundido (dp desde la izquierda), qué tan hondo y sus velocidades. */
private class Ola {
    var x by mutableFloatStateOf(-1f)
    var hondo by mutableFloatStateOf(OLA_HONDO)
    var v = 0f
    var hv = 0f
}

/**
 * Barra de pestañas FIJA (una flotante deja pasar toques a la lista de atrás). Un tono más clara que la
 * pantalla, con línea tenue en la orilla y una OLA que se hunde sobre la pestaña elegida y viaja con un resorte
 * (se aplana mientras viaja). Adentro, la píldora clara con el nombre de la pestaña.
 */
@Composable
fun BarraPestanas(actual: Pestana, onSelect: (Pestana) -> Unit) {
    val e = dev.moros.onix.theme.REPRODUCTOR
    val o = Onix.current
    val densidad = LocalDensity.current
    // Centro (dp) de cada pestaña dentro de la barra; la elegida crece al mostrar su nombre y la ola la sigue.
    val centros = remember { mutableStateMapOf<Int, Float>() }
    val ola = remember { Ola() }
    val elegidaAhora by rememberUpdatedState(actual)
    LaunchedEffect(Unit) {
        snapshotFlow { centros[elegidaAhora.ordinal] }.collectLatest { objetivo ->
            if (objetivo == null) return@collectLatest
            if (ola.x < 0f) { ola.x = objetivo; return@collectLatest }
            var antes = 0L
            while (true) {
                val listo = withFrameNanos { t ->
                    val dt = if (antes == 0L) 0.016f else ((t - antes) / 1e9f).coerceAtMost(0.032f)
                    antes = t
                    val meta = centros[elegidaAhora.ordinal] ?: objetivo
                    ola.v += (150f * (meta - ola.x) - 15f * ola.v) * dt
                    ola.x += ola.v * dt
                    val hondoMeta = OLA_HONDO * (1f - (abs(ola.v) / 900f).coerceAtMost(0.6f))
                    ola.hv += (220f * (hondoMeta - ola.hondo) - 18f * ola.hv) * dt
                    ola.hondo += ola.hv * dt
                    abs(meta - ola.x) < 0.1f && abs(ola.v) < 0.5f && abs(ola.hondo - OLA_HONDO) < 0.05f && abs(ola.hv) < 0.5f
                }
                if (listo) break
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val d = density
                val arriba = OLA_ARRIBA * d
                fun g(x: Float, s: Float) = exp(-(x * x) / (2 * s * s))
                val orilla = Path()
                var px = 0f
                val paso = 3f * d
                while (px <= size.width + paso) {
                    val dd = (px / d) - ola.x
                    val y = arriba + (ola.hondo * g(dd, OLA_ANCHO) -
                        ola.hondo * OLA_CRESTA * (g(dd - OLA_CRESTA_LEJOS, OLA_CRESTA_ANCHO) + g(dd + OLA_CRESTA_LEJOS, OLA_CRESTA_ANCHO))) * d
                    if (px == 0f) orilla.moveTo(0f, y) else orilla.lineTo(px.coerceAtMost(size.width), y)
                    px += paso
                }
                val relleno = Path().apply {
                    addPath(orilla)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(relleno, COLOR_BARRA)
                drawPath(orilla, Color.White.copy(alpha = 0.18f), style = Stroke(1.dp.toPx()))
            },
    ) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(OLA_ARRIBA.dp))
            // Toda la barra recibe los toques (aunque caigan entre pestañas): ya no pasan a la lista de atrás.
            Box(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(72.dp)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pestana.entries.forEach { t ->
                        val elegida = t == actual
                        val fondo by animateColorAsState(if (elegida) e.tinta else Color.Transparent, tween(300), label = "fondoPestana")
                        val tinta by animateColorAsState(if (elegida) e.base else e.apagado, tween(300), label = "tintaPestana")
                        Row(
                            Modifier
                                .onGloballyPositioned { c ->
                                    // positionInParent es dentro del Row (que empieza a 16 dp de la orilla).
                                    centros[t.ordinal] = with(densidad) { (c.positionInParent().x + c.size.width / 2f).toDp().value } + 16f
                                }
                                .height(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(fondo)
                                .clickableSinOnda { onSelect(t) }
                                .padding(horizontal = 16.dp)
                                .semantics { contentDescription = t.nombre },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(t.icono(elegida), null, tint = tinta, modifier = Modifier.size(24.dp))
                            AnimatedVisibility(
                                visible = elegida,
                                enter = expandHorizontally(tween(350)) + fadeIn(tween(250, delayMillis = 100)),
                                exit = shrinkHorizontally(tween(300)) + fadeOut(tween(150)),
                            ) {
                                Row {
                                    Spacer(Modifier.width(8.dp))
                                    OnixText(t.nombre, size = o.text(14), color = tinta, weight = FontWeight.Bold, numerosFijos = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Barra de arriba de Inicio y Explorar: [izquierda] · FOSTER centrado · perfil y ⋮.
 * "FOSTER" va superpuesto para que los botones de los lados no lo descentren.
 */
@Composable
fun BarraSuperior(
    perfil: Perfil,
    onOpenPerfil: () -> Unit,
    onOpenMenu: () -> Unit,
    izquierda: @Composable RowScope.() -> Unit = {},
) {
    val o = Onix.current
    val p = o.palette
    Box(
        Modifier.fillMaxWidth().padding(horizontal = o.space(1), vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Logo (el ojo) + nombre, a 16 dp del borde.
            Spacer(Modifier.width(8.dp))
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(dev.moros.onix.R.drawable.ic_logo),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(8.dp))
            OnixText("FOSTER", size = o.text(14), color = p.textPrimary, letterSpacing = 4.sp, weight = FontWeight.Medium)
            izquierda()
            Spacer(Modifier.weight(1f))
            ControlSlot(onClick = onOpenPerfil) { Avatar(perfil, 32.dp) }
            ControlSlot(onClick = onOpenMenu) {
                Icon(Icons.Filled.MoreVert, "Menú", tint = p.textSecondary)
            }
        }
    }
}

/**
 * Deslizar hacia abajo para refrescar, con el indicador en los colores de Foster (sin el morado de Material).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DeslizarParaRefrescar(
    refrescando: Boolean,
    onRefrescar: () -> Unit,
    modifier: Modifier = Modifier,
    /** Si se da: aquí se va dejando cuánto se jala (0..1+), p. ej. para estirar la portada. */
    jalado: androidx.compose.runtime.MutableFloatState? = null,
    /** Sin el circulito de Material (la pantalla anima otra cosa). */
    sinIndicador: Boolean = false,
    contenido: @Composable () -> Unit,
) {
    val p = Onix.current.palette
    val estado = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    if (jalado != null) {
        androidx.compose.runtime.LaunchedEffect(estado) {
            androidx.compose.runtime.snapshotFlow { estado.distanceFraction }.collect { jalado.floatValue = it }
        }
    }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refrescando,
        onRefresh = onRefrescar,
        modifier = modifier,
        state = estado,
        indicator = {
            if (!sinIndicador) androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(
                state = estado,
                isRefreshing = refrescando,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = p.surface,
                color = p.textPrimary,
            )
        },
    ) { contenido() }
}

/**
 * Cuántas veces se ha vuelto a tocar la pestaña en la que ya estás (cada pestaña tiene su cuenta).
 * Las pantallas lo escuchan con [SubirAlTocarPestana] para regresar al principio.
 */
val LocalAlTope = androidx.compose.runtime.compositionLocalOf { 0 }

/** Vuelve al principio de la lista cuando tocas otra vez la pestaña (no al solo regresar a ella). */
@Composable
fun SubirAlTocarPestana(alSubir: suspend () -> Unit) {
    val cuenta = LocalAlTope.current
    var vista by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(cuenta) }
    androidx.compose.runtime.LaunchedEffect(cuenta) {
        if (cuenta != vista) {
            vista = cuenta
            alSubir()
        }
    }
}

/**
 * Como `item`, pero la sección aparece con un desvanecido suave cuando llega (por ejemplo, lo de internet
 * después de lo local) y se acomoda despacio si algo de arriba cambia de tamaño, en vez de brincar.
 */
fun androidx.compose.foundation.lazy.LazyListScope.itemSuave(key: Any, contenido: @Composable () -> Unit) =
    item(key = key) {
        // Column (no Box): una sección trae título + fila; en una Box se dibujaban uno encima del otro.
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.animateItem(
                fadeInSpec = androidx.compose.animation.core.tween(450),
                placementSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
                fadeOutSpec = androidx.compose.animation.core.tween(150),
            ),
        ) { contenido() }
    }

/** Aire que dejan las listas al final para que la mini barra (que flota encima) no tape lo último. 0 si no hay mini. */
val LocalEspacioMini = androidx.compose.runtime.compositionLocalOf { 0.dp }
