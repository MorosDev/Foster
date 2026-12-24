package dev.moros.onix.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor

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
    /** De dónde salen los colores del circulito: donde las tarjetas son un velo, el de aquí no taparía lo de abajo. */
    tema: dev.moros.onix.theme.ResolvedTheme = Onix.current,
    contenido: @Composable () -> Unit,
) {
    val p = tema.palette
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
