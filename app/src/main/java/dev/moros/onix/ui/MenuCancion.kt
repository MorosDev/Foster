package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Íconos de línea del menú de una canción (caja de 24). */
internal object IconosMenu {
    private fun linea(d: String, grosor: Float = 1.8f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = grosor,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()

    val siguiente = linea("M4 6h11M4 12h11M4 18h7M17 15l4 3-4 3z")
    val cola = linea("M4 6h16M4 12h16M4 18h10M19 15v6M16 18h6")
    val playlist = linea("M4 6h12M4 12h12M4 18h8M18 14v7M14.5 17.5h7")
    val compartir = linea("M12 3v12M7 8l5-5 5 5M5 13v6a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-6")
    val radio = linea("M9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M7.8 7.8a6 6 0 0 0 0 8.4M16.2 7.8a6 6 0 0 1 0 8.4M5 5a10 10 0 0 0 0 14M19 5a10 10 0 0 1 0 14")
    val artista = linea("M8 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0M4.5 20.5a7.5 7.5 0 0 1 15 0")
    val descargar = linea("M12 3v12M7 10l5 5 5-5M5 20h14")
    val numeros = linea("M5 20V10M12 20V4M19 20v-7")
    val portada = linea("M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM4 16l4.5-4.5L16 19M14 14.5l2-2 4 4M14.5 8.5h.01")
    val editar = linea("M14.5 5.5l4 4M4 20l1-5L15.5 4.5a2.1 2.1 0 0 1 3 3L8 18z")
    val volumen = linea("M4 9v6h4l5 4V5L8 9zM16.5 8.5a5 5 0 0 1 0 7")
    val recortar = linea("M3 6a3 3 0 1 0 6 0a3 3 0 1 0-6 0M3 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0M8.5 7.5L20 18M8.5 16.5L20 6")
    val tono = linea("M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 20a2 2 0 0 0 4 0")
    val capsula = linea("M12 3a7 7 0 0 1 7 7v4a7 7 0 0 1-14 0v-4a7 7 0 0 1 7-7zM5 12h14")
    val info = linea("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M12 11v5.5M12 7.8v.1")
    val seleccionar = linea("M8 4h8a4 4 0 0 1 4 4v8a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4zM8.5 12l2.5 2.5 4.5-5")
    val noMeInteresa = linea("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M6 6l12 12")
    val eliminar = linea("M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13")
    val quitar = linea("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M8 12h8")
    val bajar = linea("M6 9l6 6 6-6", 2f)
}

/**
 * Dónde está el dedo en toda la app. La raíz lo mira ANTES que nadie (sin quitarle el toque a nadie) para que la
 * rueda sepa si el menú se abrió con el dedo todavía abajo (mantener presionado) o con un toque (el ⋮), y para
 * seguirlo mientras se arrastra a un círculo.
 */
internal object DedoApp {
    var abajo = false
        internal set
    var pos = Offset.Zero
        internal set

    /** Mientras hay rueda: recibe cada movimiento y la soltada; los toques ya no le llegan a la pantalla de abajo. */
    var oyente: ((Offset, Boolean) -> Unit)? = null

}

/** Va en la raíz de la app: ver [DedoApp]. */
internal fun Modifier.observarDedo(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val c = e.changes.firstOrNull() ?: continue
            DedoApp.abajo = e.changes.any { it.pressed }
            DedoApp.pos = c.position
            val o = DedoApp.oyente ?: continue
            o(c.position, !DedoApp.abajo)
            e.changes.forEach { it.consume() }
        }
    }
}

/** Lo que trae la rueda, en su orden alrededor del dedo. */
internal enum class AccionRueda(val nombre: String) {
    FAVORITA("Favorita"),
    SIGUIENTE("A continuación"),
    COLA("A la cola"),
    PLAYLIST("A una playlist"),
    COMPARTIR("Compartir"),
}

/**
 * La rueda: al mantener presionada una canción salen sus 5 círculos alrededor del dedo; sin soltar, arrastras a uno
 * y sueltas. Soltar sin llegar a ninguno = [onSoltar] con null (abre la hoja con todo).
 */
@Composable
internal fun RuedaCancion(
    centro: Offset,
    favorita: Boolean,
    acciones: List<AccionRueda>,
    onSoltar: (AccionRueda?) -> Unit,
) {
    val e = Onix.inicio
    val densidad = LocalDensity.current
    val vibrar = LocalHapticFeedback.current
    var foco by remember { mutableIntStateOf(-1) }
    val aparecer = remember { Animatable(0f) }
    LaunchedEffect(Unit) { aparecer.animateTo(1f, tween(220)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancho = constraints.maxWidth.toFloat()
        val puntos = remember(centro, ancho, acciones.size) {
            with(densidad) {
                // Arriba del dedo, en abanico; cerca de una orilla se recorre, y muy arriba se voltea hacia abajo.
                val paso = 160f / (acciones.size - 1).coerceAtLeast(1)
                var angulos = List(acciones.size) { -170f + paso * it }
                if (centro.x > ancho - 88.dp.toPx()) angulos = angulos.map { it - 40f }
                if (centro.x < 88.dp.toPx()) angulos = angulos.map { it + 40f }
                if (centro.y < 200.dp.toPx()) angulos = angulos.map { -it }
                val radio = 96.dp.toPx()
                angulos.map { a ->
                    val r = Math.toRadians(a.toDouble())
                    Offset(centro.x + radio * cos(r).toFloat(), centro.y + radio * sin(r).toFloat())
                }
            }
        }
        val alcance = with(densidad) { 44.dp.toPx() }

        DisposableEffect(puntos) {
            fun mover(p: Offset) {
                var mejor = -1
                var menor = alcance
                puntos.forEachIndexed { i, q ->
                    val d = hypot(q.x - p.x, q.y - p.y)
                    if (d < menor) { menor = d; mejor = i }
                }
                if (mejor != foco) {
                    foco = mejor
                    if (mejor >= 0) vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            DedoApp.oyente = { p, solto ->
                mover(p)
                if (solto) {
                    DedoApp.oyente = null
                    onSoltar(acciones.getOrNull(foco))
                }
            }
            // Si el dedo ya se levantó antes de que la rueda alcanzara a salir: como soltar sin elegir.
            if (!DedoApp.abajo) {
                DedoApp.oyente = null
                onSoltar(null)
            }
            onDispose { if (DedoApp.oyente != null) DedoApp.oyente = null }
        }

        Box(Modifier.fillMaxSize().graphicsLayer { alpha = aparecer.value }.background(Color(0x99080808)))
        // El círculo donde está el dedo.
        Box(
            Modifier
                .offset { IntOffset((centro.x - 20.dp.toPx()).roundToInt(), (centro.y - 20.dp.toPx()).roundToInt()) }
                .size(40.dp)
                .graphicsLayer { alpha = aparecer.value }
                .border(2.dp, Color.White.copy(alpha = 0.4f), CircleShape),
        )
        puntos.forEachIndexed { i, q ->
            val accion = acciones[i]
            val enfocado = foco == i
            val escala = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(i * 25L)
                escala.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 700f))
            }
            val grande by animateFloatAsState(if (enfocado) 1.18f else 1f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "foco")
            val corazonLleno = accion == AccionRueda.FAVORITA && (favorita != enfocado)
            Box(
                Modifier
                    .offset { IntOffset((q.x - 28.dp.toPx()).roundToInt(), (q.y - 28.dp.toPx()).roundToInt()) }
                    .size(56.dp)
                    .graphicsLayer {
                        val s = escala.value * grande
                        scaleX = s; scaleY = s
                        shadowElevation = 8.dp.toPx(); shape = CircleShape; clip = true
                    }
                    .background(if (enfocado) e.texto else e.alzada),
                contentAlignment = Alignment.Center,
            ) {
                val icono = when (accion) {
                    AccionRueda.FAVORITA -> if (corazonLleno) IconosRepro.corazon else IconosRepro.corazonLinea
                    AccionRueda.SIGUIENTE -> IconosMenu.siguiente
                    AccionRueda.COLA -> IconosMenu.cola
                    AccionRueda.PLAYLIST -> IconosMenu.playlist
                    AccionRueda.COMPARTIR -> IconosMenu.compartir
                }
                val tinta = when {
                    corazonLleno -> e.corazon
                    enfocado -> e.fondo
                    else -> e.texto
                }
                Icon(icono, accion.nombre, tint = tinta, modifier = Modifier.size(24.dp))
            }
        }
        // El nombre del círculo elegido, arriba de él.
        puntos.getOrNull(foco)?.let { q ->
            val nombre = acciones[foco].nombre
            Box(
                Modifier
                    .layout { medible, _ ->
                        val p = medible.measure(Constraints())
                        layout(0, 0) {
                            p.place((q.x - p.width / 2f).roundToInt(), (q.y - 36.dp.toPx() - p.height / 2f).roundToInt())
                        }
                    }
                    .background(e.texto, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                OnixText(nombre, size = Onix.current.text(13), color = e.fondo, weight = FontWeight.Bold, numerosFijos = false)
            }
        }
    }
}

