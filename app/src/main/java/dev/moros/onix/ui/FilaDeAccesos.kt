package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch
import kotlin.math.min

/** Abrir Ajustes en una de sus páginas desde el reproductor. La atiende OnixApp, y al salir de ahí se regresa al reproductor. */
internal object PedidoAjustes {
    var pagina by mutableStateOf<String?>(null)
}

/** Lo que corre el dedo al jalar de más, en px: cuesta más mientras más se jala, para que se sienta como liga. */
internal fun ligaDeMas(jalado: Float, tope: Float): Float = tope * jalado / (jalado + tope)

private val TOPE = 112.dp
/** Con la fila corrida esto, al soltar se abre. */
private val BASTA = 56.dp

/**
 * Los diseños que están a la mano y, al final, «Ver más». Al seguir jalando sale un círculo que se va llenando: soltarlo lleno abre [pagina]
 * de Ajustes, donde están todos.
 */
@Composable
internal fun FilaDeAccesos(pagina: String, fila: ScrollState, contenido: @Composable RowScope.() -> Unit) {
    val e = Onix.inicio
    val alcance = rememberCoroutineScope()
    val vibrar = LocalHapticFeedback.current
    val d = LocalDensity.current
    val tope = with(d) { TOPE.toPx() }
    val basta = with(d) { BASTA.toPx() }
    /** Lo que lleva jalado el dedo después de la última; lo que se ve corrido es [ligaDeMas] de esto. */
    var jalado by remember { mutableFloatStateOf(0f) }
    val regreso = remember { Animatable(0f) }
    val abre = remember { Animatable(0f) }
    var conDedo by remember { mutableStateOf(false) }
    // Recorrer la fila de un jalón se detiene en «Ver más»: solo cuenta como jalar de más si el dedo empezó con la fila ya en su final.
    val alFinal = remember { booleanArrayOf(false) }
    val corrido = { if (conDedo) ligaDeMas(jalado, tope) else regreso.value }
    fun abrir() {
        if (abre.isRunning || abre.value > 0f) return
        alcance.launch {
            abre.animateTo(1f, tween(220, easing = ASENTAR))
            PedidoAjustes.pagina = pagina
        }
    }
    val abrirAhora by rememberUpdatedState(::abrir)
    val jalon = remember(tope, basta) {
        object : NestedScrollConnection {
            fun mueve(dx: Float): Float {
                val antes = jalado
                val lleno = ligaDeMas(antes, tope) >= basta
                conDedo = true
                jalado = (antes - dx).coerceAtLeast(0f)
                if (!lleno && ligaDeMas(jalado, tope) >= basta) vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                return antes - jalado
            }

            // De regreso, primero se guarda el círculo y luego se mueve la fila.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && jalado > 0f && available.x > 0f) Offset(mueve(available.x), 0f) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (alFinal[0] && source == NestedScrollSource.UserInput && available.x < 0f) Offset(mueve(available.x), 0f) else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (jalado <= 0f) return Velocity.Zero
                val desde = ligaDeMas(jalado, tope)
                regreso.snapTo(desde)
                jalado = 0f
                conDedo = false
                if (desde >= basta) abrirAhora() else alcance.launch { regreso.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 420f)) }
                return available
            }
        }
    }
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        Row(
            Modifier.fillMaxWidth().pointerInput(fila) { awaitEachGesture { awaitFirstDown(false, PointerEventPass.Initial); alFinal[0] = !fila.canScrollForward } }
                .nestedScroll(jalon).graphicsLayer { translationX = -corrido(); alpha = 1f - abre.value * 0.7f }
                .horizontalScroll(fila).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            contenido()
            VerMas(::abrir)
        }
        // Sale de la orilla detrás de la fila y se queda en medio del hueco que ella deja.
        Box(
            Modifier.align(Alignment.TopEnd).height(152.dp).width(56.dp).graphicsLayer {
                val v = corrido()
                translationX = size.width - (v + size.width) / 2f
                val lleno = (v / basta).coerceIn(0f, 1f)
                alpha = (lleno * 1.6f).coerceAtMost(1f) * (1f - abre.value)
                val z = 0.6f + 0.4f * lleno + abre.value * 1.4f
                scaleX = z
                scaleY = z
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val lleno = (corrido() / basta).coerceIn(0f, 1f)
                    val raya = 2.dp.toPx()
                    val lado = min(size.width, size.height) - raya
                    drawCircle(if (lleno >= 1f) e.texto else e.texto.copy(alpha = 0.12f))
                    drawArc(e.texto, -90f, 360f * lleno, false, Offset(raya / 2, raya / 2), Size(lado, lado), style = Stroke(raya, cap = StrokeCap.Round))
                }
                val listo by animateFloatAsState(if (conDedo && ligaDeMas(jalado, tope) >= basta || abre.value > 0f) 1f else 0f, tween(120), label = "listo")
                Icon(IconosBib.adelante, null, tint = lerp(e.texto, e.fondo, listo), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun VerMas(onAbrir: () -> Unit) {
    val e = Onix.inicio
    Column(Modifier.width(88.dp).semantics { role = Role.Button }.tocableHundido(onAbrir, 0.95f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp, 152.dp).border(1.dp, e.linea, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).background(e.texto.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(IconosBib.adelante, null, tint = e.texto, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText("Ver más", size = Onix.current.text(12), color = e.texto, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Un diseño de la fila: su dibujo con el marco de siempre y su nombre. */
@Composable
internal fun Acceso(nombre: String, puesto: Boolean, onElegir: () -> Unit, dibujo: @Composable (Modifier) -> Unit) {
    val e = Onix.inicio
    Column(
        Modifier.width(88.dp).semantics { selected = puesto; role = Role.RadioButton }.tocableHundido(onElegir, 0.95f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(88.dp, 152.dp).border(if (puesto) 2.dp else 1.dp, if (puesto) e.texto else e.linea, RoundedCornerShape(12.dp)).padding(if (puesto) 4.dp else 1.dp)) {
            dibujo(Modifier.fillMaxSize().clip(RoundedCornerShape(if (puesto) 8.dp else 11.dp)))
        }
        Spacer(Modifier.height(8.dp))
        OnixText(nombre, size = Onix.current.text(12), color = if (puesto) e.texto else e.tenue, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Arriba de las muestras, para que se entienda qué hace el alfiler. */
@Composable
internal fun NotaDeAccesos() {
    val e = Onix.inicio
    OnixText(
        "Los que tienen el alfiler salen en los tres puntos del reproductor.", size = Onix.current.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 2,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
    )
}

/** En Ajustes, sobre cada muestra: si sale o no en el ⋮ del reproductor. */
@Composable
internal fun Alfiler(nombre: String, puesto: Boolean, onCambiar: () -> Unit, modifier: Modifier = Modifier) {
    val lleno by animateFloatAsState(if (puesto) 1f else 0f, tween(180), label = "alfiler")
    Box(
        modifier.size(48.dp).semantics { role = Role.Checkbox; toggleableState = ToggleableState(puesto); contentDescription = "$nombre en el menú del reproductor" }
            .tocableHundido(onCambiar, 0.9f),
        contentAlignment = Alignment.Center,
    ) {
        // Va encima de una foto cualquiera: sus propios blanco y negro, no los del tema.
        Box(Modifier.size(32.dp).background(lerp(Color.Black.copy(alpha = 0.5f), Color.White, lleno), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.PushPin, null, tint = lerp(Color.White, Color.Black, lleno), modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = 45f * (1f - lleno) })
        }
    }
}
