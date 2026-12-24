package dev.moros.onix.ui

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.Song
import dev.moros.onix.theme.Onix
import kotlin.math.abs
import androidx.compose.runtime.LaunchedEffect
import kotlin.math.roundToInt

/**
 * El Pasillo: las portadas en fila, la de enfrente plana y las demás giradas hacia ella y hundidas, como hojeando discos
 * en una tienda. Sigue al dedo (no de a una) y al soltar se acomoda en la más cercana, con el impulso del jalón.
 * [fase] es la posición (índice con decimales; da vueltas); la ruleta la mueve de corrido desde la pantalla.
 * [portadaEn]: la carta de esa canción enseña la portada de la playlist (la que elegiste), no la de la canción.
 */
@Composable
internal fun PasilloPlaylist(
    canciones: List<Song>,
    fase: Animatable<Float, *>,
    girando: Boolean,
    /** Posiciones de [canciones] que llevan la portada de la playlist en vez de la de la canción. */
    esPortada: (Int) -> Boolean = { false },
    portada: @Composable () -> Unit = {},
    /** Tamaño de la playlist (en un giro, [canciones] es una tira más larga y no debe cambiar cuántas se ven). */
    lados: Int = canciones.size,
    /** En un giro: cargar antes las portadas cerca de esta posición (donde va a frenar), para que no se trabe. */
    precargarCerca: Int? = null,
    /** Tocar la portada de enfrente (las de los lados se acercan). */
    onTocar: (Song) -> Unit = {},
    onDeslizar: (Int) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    PasilloDeCartas(
        canciones, fase, girando, lados, precargarCerca,
        precargar = { cerca, px ->
            canciones.indices.sortedBy { abs(it - cerca) }.forEach { i ->
                dev.moros.onix.data.Artwork.cargarLista(context, canciones[i].uri, px)
            }
        },
        descripcion = { "Portada: ${it.title}, ${it.artist}" },
        onTocar = onTocar,
        carta = { real, song, lado -> if (esPortada(real)) portada() else PortadaDeAbanico(song, lado) },
        onDeslizar = onDeslizar,
    )
}

/**
 * El Pasillo con cualquier cosa en las cartas (las portadas de la playlist o tus fotos): la de enfrente plana y las
 * demás giradas hacia ella y hundidas.
 */
@Composable
internal fun <T> PasilloDeCartas(
    canciones: List<T>,
    fase: Animatable<Float, *>,
    girando: Boolean,
    lados: Int = canciones.size,
    precargarCerca: Int? = null,
    precargar: (suspend (cerca: Int, px: Int) -> Unit)? = null,
    descripcion: (T) -> String,
    onTocar: (T) -> Unit = {},
    carta: @Composable (real: Int, item: T, lado: androidx.compose.ui.unit.Dp) -> Unit,
    onDeslizar: (Int) -> Unit,
) {
    if (canciones.isEmpty()) return
    val n = canciones.size
    val forma = RoundedCornerShape(16.dp)
    val desplazar by rememberUpdatedState(onDeslizar)
    val tocar by rememberUpdatedState(onTocar)
    val centro by remember(fase) { derivedStateOf { fase.value.roundToInt() } }
    val alcance = rememberCoroutineScope()
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(272.dp)
            .semantics {
                if (n > 1 && !girando) customActions = listOf(
                    CustomAccessibilityAction("Portada anterior") { desplazar(-1); true },
                    CustomAccessibilityAction("Portada siguiente") { desplazar(1); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // Medidas de la maqueta (carta de 208 en un celular de 360), a escala del ancho real.
        val lado = (maxWidth * .58f).coerceAtMost(216.dp)
        val escala = lado / 208.dp
        val densidad = LocalDensity.current
        val pasoPx = with(densidad) { (120.dp * escala).toPx() }
        if (precargarCerca != null && precargar != null) {
            val px = with(densidad) { lado.roundToPx() }
            LaunchedEffect(canciones, precargarCerca, px) { precargar(precargarCerca, px) }
        }
        Box(
            Modifier.fillMaxSize().pointerInput(n, girando) {
                if (girando || n < 2) return@pointerInput
                val velocidad = VelocityTracker()
                // De una en una: cada arrastre pasa como mucho a la de al lado (con el impulso libre se pasaba de
                // varias y costaba dejar la que querías). Para avanzar rápido se dan varios jalones seguidos: cada uno
                // cuenta desde la que ya iba llegando, no desde donde iba la animación.
                var base = 0
                // Dónde estaba la carta al poner el dedo. Si la anterior aún iba llegando, el jalón se mide desde aquí
                // y no desde [base]: medido desde [base], el segundo jalón se gastaba en terminar el primero y
                // varios jalones seguidos se trababan.
                var origen = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        velocidad.resetTracking()
                        base = (if (fase.isRunning) fase.targetValue else fase.value).roundToInt()
                        origen = fase.value
                        alcance.launch { fase.stop() }
                    },
                    onDragEnd = {
                        val v = velocidad.calculateVelocity().x / pasoPx
                        val paso = pasoPasillo(fase.value - origen, v)
                        alcance.launch {
                            fase.animateTo((base + paso).toFloat(), spring(dampingRatio = .9f, stiffness = 320f),
                                initialVelocity = (-v).coerceIn(-6f, 6f))
                        }
                    },
                    onDragCancel = { alcance.launch { fase.animateTo(base.toFloat(), tween(240)) } },
                ) { change, delta ->
                    change.consume()
                    velocidad.addPosition(change.uptimeMillis, change.position)
                    // Más allá de la de al lado, el dedo encuentra resistencia en vez de seguir pasando cartas.
                    alcance.launch {
                        val libre = fase.value - delta / pasoPx
                        val sobra = libre - base
                        val limitado = if (kotlin.math.abs(sobra) <= 1f) libre
                            else base + kotlin.math.sign(sobra) * (1f + (kotlin.math.abs(sobra) - 1f) * .25f).coerceAtMost(1.15f)
                        fase.snapTo(limitado)
                    }
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            // Solo las cercanas (hasta 4 por lado): no lee todas las portadas de una playlist larga. En modo ligero,
            // 2 por lado y sin sombra: cada carta es una capa 3D con su propia sombra que se repinta al moverse.
            val ligero = ModoLigero.activo
            val maximo = if (ligero) 2 else 4
            val (izqTodas, derTodas) = ladosPasillo(lados)
            val izq = minOf(izqTodas, maximo)
            val der = minOf(derTodas, maximo)
            for (i in (centro - izq)..(centro + der)) {
                val real = Math.floorMod(i, n)
                val song = canciones[real]
                key(i) {
                    Box(
                        Modifier.size(lado)
                            .zIndex(10f - abs(i - fase.value))
                            .graphicsLayer {
                                val d = i - fase.value
                                val ad = abs(d)
                                val sg = if (d < 0) -1f else 1f
                                val cerca = ad.coerceAtMost(1f)
                                val lejos = (ad - 1f).coerceAtLeast(0f)
                                // translateZ de la maqueta (perspectiva de 900) vuelto escala: hundirse = achicarse y juntarse al centro.
                                val k = 900f / (900f + 120f * cerca + 30f * lejos)
                                translationX = sg * (104f * cerca + 44f * lejos) * escala * k * density
                                rotationY = -sg * 62f * cerca
                                // La cámara de un RenderNode va en pulgadas (72 px c/u, sin densidad): 12.5·densidad = 900 dp,
                                // la misma perspectiva que la maqueta.
                                cameraDistance = 12.5f * density
                                scaleX = (1f - .12f * cerca) * k
                                scaleY = scaleX
                                alpha = ((maximo + .5f - ad) / .5f).coerceIn(0f, 1f)
                                // Solo la de enfrente: en una carta girada, la sombra de Android sale como un pico hacia abajo.
                                shadowElevation = if (ligero) 0f else 16.dp.toPx() * (1f - cerca)
                                shape = forma
                                clip = true
                            }
                            .clickableSinOnda { if (!girando) { if (i == centro) tocar(song) else desplazar(i - centro) } }
                            .semantics { contentDescription = descripcion(song) },
                    ) {
                        CompositionLocalProvider(LocalAlFrente provides (i == centro && !girando)) { carta(real, song, lado) }
                        // Las de los lados, un poco más oscuras (como en la maqueta).
                        Box(Modifier.matchParentSize().drawBehind {
                            val ad = abs(i - fase.value)
                            val sombra = .25f * ad.coerceAtMost(1f) + .1f * (ad - 1f).coerceIn(0f, 3.5f)
                            drawRect(Color.Black.copy(alpha = sombra.coerceAtMost(.6f)))
                        })
                    }
                }
            }
        }
    }
}

/**
 * A cuál pasar al soltar el Pasillo: [movido] = cuántas cartas recorrió el dedo (positivo = hacia la siguiente),
 * [velocidad] = cartas por segundo en x (negativa = hacia la siguiente). Un jalón rápido pasa aunque sea corto.
 */
internal fun pasoPasillo(movido: Float, velocidad: Float): Int = when {
    velocidad < -1.2f -> 1
    velocidad > 1.2f -> -1
    movido > .35f -> 1
    movido < -.35f -> -1
    else -> 0
}

@Composable
internal fun BotonRuletaPlaylist(
    fase: Animatable<Float, *>,
    activa: Boolean,
    habilitada: Boolean,
    onClick: () -> Unit,
    lado: androidx.compose.ui.unit.Dp = 56.dp,
    /** El tono de la playlist: prendida, la ruleta se pinta de él. */
    tono: Color? = null,
) {
    val p = Onix.current.palette
    val fondo by androidx.compose.animation.animateColorAsState(
        if (activa) tono ?: p.textPrimary.copy(alpha = .24f) else p.textPrimary.copy(alpha = .1f), tween(600), label = "ruleta",
    )
    Box(
        Modifier.size(lado).clip(CircleShape)
            .background(fondo)
            .then(if (activa) Modifier.border(1.dp, p.textPrimary.copy(alpha = .6f), CircleShape) else Modifier)
            .toggleable(value = activa, enabled = habilitada, role = Role.Switch, onValueChange = { onClick() })
            .semantics { contentDescription = "Orden aleatorio de la playlist" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(lado * 4 / 7).graphicsLayer { rotationZ = fase.value }) {
            val radio = size.minDimension / 2
            drawCircle(p.textPrimary.copy(alpha = .35f), radio)
            repeat(3) { i ->
                drawArc(p.textPrimary, startAngle = i * 120f, sweepAngle = 59f, useCenter = true)
            }
            drawCircle(p.background, radio * .25f)
        }
        Canvas(Modifier.align(Alignment.TopCenter).size(lado * 3 / 14)) {
            val punta = Path().apply {
                moveTo(size.width * .12f, size.height * .33f)
                lineTo(size.width * .88f, size.height * .33f)
                lineTo(size.width * .50f, size.height)
                close()
            }
            drawPath(punta, p.textPrimary)
        }
    }
}

/**
 * La mezcla de la ruleta por playlist (en memoria, mientras Foster siga abierto): la pantalla la lee al volver a entrar,
 * así lo que ves coincide con lo que suena.
 */
internal object MezclasPlaylist {
    private val mezclas = androidx.compose.runtime.mutableStateMapOf<String, LongArray>()
    /** Las que no revolvió la ruleta sino el Modo DJ. */
    private val deDj = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    fun de(id: String): LongArray? = mezclas[id]
    fun esDj(id: String): Boolean = deDj[id] == true && id in mezclas
    fun poner(id: String, ids: LongArray?, dj: Boolean = false) {
        if (ids == null) mezclas.remove(id) else mezclas[id] = ids
        if (dj) deDj[id] = true else deDj.remove(id)
    }

    /** La lista de la que viene la cola, si está puesta como DJ. */
    fun djDeLaCola(): String? = dev.moros.onix.data.OrigenCola.actual?.clave
        // Una playlist va como "pl:<id>"; en los mixes la clave completa ya es su id.
        ?.let { listOf(it, it.removePrefix("pl:")).firstOrNull(::esDj) }
}
