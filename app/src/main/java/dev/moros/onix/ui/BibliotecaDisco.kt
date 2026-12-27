package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasDisco
import dev.moros.onix.theme.biblioteca
import dev.moros.onix.theme.colorDelDisco
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Los separadores de la caja. Cada uno es uno de los filtros de siempre; en "Discos" van la caja y todas tus canciones. */
internal enum class Separador(val nombre: String, val filtro: FiltroTodo) {
    DISCOS("Discos", FiltroTodo.CANCIONES), LISTAS("Listas", FiltroTodo.PLAYLISTS), ARTISTAS("Artistas", FiltroTodo.ARTISTAS), BAJADAS("Bajadas", FiltroTodo.DESCARGAS)
}

/** Un disco de la caja: un álbum tuyo o, si tienes pocos, una canción suelta como sencillo. */
internal data class DiscoDeCaja(val clave: String, val nombre: String, val linea: String, val canciones: List<Song>)

private const val DISCOS_MINIMO = 12
private const val DISCOS_MAXIMO = 60

/** Los álbumes ([albumes] ya viene por última escucha) y, hasta juntar una caja que valga la pena hojear, sencillos. */
internal fun armarCaja(albumes: List<Grupo>, canciones: List<Song>, ultima: (Long) -> Long): List<DiscoDeCaja> {
    val discos = albumes.take(DISCOS_MAXIMO).map { g -> DiscoDeCaja("al-" + g.nombre + "\u0000" + g.sub, g.nombre, g.sub, g.canciones) }
    val faltan = DISCOS_MINIMO - discos.size
    if (faltan <= 0) return discos
    val enAlbum = albumes.flatMap { it.canciones }.mapTo(HashSet()) { it.id }
    return discos + canciones.filter { it.id !in enAlbum }
        .sortedWith(compareByDescending<Song> { ultima(it.id) }.thenByDescending { it.dateAdded })
        .take(faltan).map { DiscoDeCaja("c-" + it.id, it.title, it.artist, listOf(it)) }
}

private const val POR_LADO = 5

/** En qué lado del disco va la canción [i]: A1…A5, B1…B5, C1… y, después de la Z, AA1. */
internal fun ladoDe(i: Int): String {
    var n = i / POR_LADO
    var letras = ""
    do { letras = ('A' + n % 26) + letras; n = n / 26 - 1 } while (n >= 0)
    return letras + (i % POR_LADO + 1)
}

/** El lado del disco, a la izquierda de su canción. Con más de una letra se encoge para no empujar la portada. */
@Composable
internal fun LadoDelDisco(lado: String, suena: Boolean) {
    val p = Onix.current.palette
    val d = LocalDensity.current
    val t = if (lado.length <= 2) 15 else 12
    OnixText(lado, size = with(d) { (t * d.fontScale.coerceAtMost(1.1f)).dp.toSp() }, color = if (suena) p.textPrimary else p.textSecondary, title = true,
        weight = FontWeight.ExtraBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.width(36.dp))
}

/** "Tu caja", el historial y la lupa. */
@Composable
internal fun CabezaCaja(onHistorial: () -> Unit, onBuscar: () -> Unit) {
    val p = Onix.current.palette
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText("Tu caja", size = 26.sp, color = p.textPrimary, title = true, weight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp,
            align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
        ControlSlot(onClick = onHistorial) { Icon(IconosBib.historial, "Historial", tint = p.textPrimary) }
        ControlSlot(onClick = onBuscar) { Icon(IconosAjustes.lupa, "Buscar en tu música", tint = p.textPrimary) }
    }
}

/** Los separadores de cartón: el elegido es el que se ve. Se quedan arriba al bajar. */
@Composable
internal fun SeparadoresCaja(elegido: FiltroTodo?, onElegir: (Separador) -> Unit) {
    val p = Onix.current.palette
    val d = LocalDensity.current
    Row(
        Modifier.aSangre(8.dp).fondoBib(p.background).padding(start = 16.dp, end = 16.dp, top = 4.dp).height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Separador.entries.forEach { s ->
            val si = s.filtro == elegido
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .then(if (si) Modifier.background(TintasDisco.etiqueta, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)) else Modifier)
                    .clickableSinOnda { onElegir(s) }.clearAndSetSemantics { contentDescription = s.nombre; selected = si; onClick("Ver") { onElegir(s); true } },
                contentAlignment = Alignment.Center,
            ) {
                // Los cuatro caben justos a lo ancho: con la letra grande del celular crecen, pero sin cortarse.
                OnixText(s.nombre, size = with(d) { (14 * d.fontScale.coerceAtMost(1.1f)).dp.toSp() }, color = if (si) TintasDisco.tintaEtiqueta else p.textSecondary,
                    weight = FontWeight.Bold, numerosFijos = false)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// La caja.
// ---------------------------------------------------------------------------------------------------------------------

/**
 * Por qué disco va la caja. Es un número con decimales que no se acaba (la caja da la vuelta): 3.4 = el cuarto disco va
 * cayendo. Todo se dibuja a partir de él, así que con el dedo o solo se mueve igual.
 */
@Stable
internal class EstadoCaja {
    val pos = Animatable(0f)
    /** A cuál va, aunque todavía no llegue: así, tocar tres veces seguidas pasa tres. */
    var destino by mutableIntStateOf(0)
    /** ¿Ya la hojeaste? Si no, enfrente va siempre el primero, aunque las escuchas carguen después y la acomoden. */
    var hojeada = false

    suspend fun ir(a: Int) {
        hojeada = true
        destino = a
        pos.animateTo(a.toFloat(), tween(380, easing = CubicBezierEasing(0.3f, 0.7f, 0.2f, 1f)))
    }

    suspend fun ponerEn(a: Int) {
        destino = a
        pos.snapTo(a.toFloat())
    }
}

/** Las medidas de la maqueta (pantalla de 390), a lo ancho de esta. */
private class MedidasCaja(anchoPantalla: Int) {
    private val k = (anchoPantalla / 390f).coerceIn(0.85f, 1.2f)
    val alto = (430 * k).dp
    val funda = (288 * k).dp
    val arriba = (120 * k).dp
    val paso = (24 * k).dp
    val cae = (190 * k).dp
    val reja = (104 * k).dp
}

private const val A_LA_VISTA = 6

/** Cuánto se encoge cada funda respecto a la de adelante. */
private const val ENCOGE = 0.055f

/**
 * La caja de discos. Tocar el de enfrente lo deja caer y pasa al siguiente; tocar uno de atrás llega hasta él; deslizar de
 * lado va y viene. La etiqueta dice cuál es y lo pone a sonar.
 */
@Composable
internal fun CajaDeDiscos(discos: List<DiscoDeCaja>, estado: EstadoCaja, player: PlayerState, onPlay: (List<Song>, Int) -> Unit, onAlternar: () -> Unit) {
    if (discos.isEmpty()) return
    val pantalla = LocalConfiguration.current.screenWidthDp
    val m = remember(pantalla) { MedidasCaja(pantalla) }
    val densidad = LocalDensity.current
    val alcance = rememberCoroutineScope()
    val n = discos.size
    val aLaVista = minOf(A_LA_VISTA, n)
    val base by remember { derivedStateOf { floor(estado.pos.value).toInt() } }
    val frente by remember { derivedStateOf { estado.pos.value.roundToInt() } }
    val disco = discos[Math.floorMod(frente, n)]
    // Si la caja cambió (llegó música, se borró un disco), sigue enfrente el que habías dejado.
    val anterior = remember { arrayOf(disco.clave) }
    LaunchedEffect(discos) {
        val donde = if (estado.hojeada) discos.indexOfFirst { it.clave == anterior[0] } else 0
        if (donde >= 0 && donde != Math.floorMod(estado.destino, n)) estado.ponerEn(donde)
    }
    LaunchedEffect(disco.clave) { anterior[0] = disco.clave }
    val pasar by rememberUpdatedState<(Int) -> Unit> { cuantos -> if (n > 1) alcance.launch { estado.ir(estado.destino + cuantos) } }
    Box(Modifier.fillMaxWidth().height(m.alto)) {
        Box(
            Modifier.fillMaxSize().clipToBounds()
                .drawBehind { drawRect(Brush.verticalGradient(0f to TintasDisco.sombra.copy(alpha = 0.2f), 0.4f to Color.Transparent)) }
                .pointerInput(n, m) {
                    detectTapGestures { t ->
                        val atras = with(densidad) { (m.arriba.toPx() - t.y) / m.paso.toPx() }
                        pasar(if (atras <= 0f) 1 else (atras.toInt() + 1).coerceAtMost(aLaVista - 1).coerceAtLeast(1))
                    }
                }
                .pointerInput(n, m) {
                    if (n < 2) return@pointerInput
                    var desde = 0f
                    var corrido = 0f
                    val ritmo = VelocityTracker()
                    val soltar = {
                        val a = dondeCae(estado.pos.value, ritmo.calculateVelocity().x / RAPIDO.toPx())
                        alcance.launch { estado.ir(a) }
                        Unit
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { desde = estado.pos.value; corrido = 0f; ritmo.resetTracking() },
                        onDragEnd = soltar, onDragCancel = soltar,
                    ) { cambio, dx ->
                        cambio.consume()
                        ritmo.addPosition(cambio.uptimeMillis, cambio.position)
                        corrido += dx
                        val a = desde - corrido / (m.funda.toPx() * 0.7f)
                        alcance.launch { estado.pos.snapTo(a) }
                    }
                }
                .clearAndSetSemantics {
                    contentDescription = "${disco.nombre}, ${disco.linea}. Disco ${Math.floorMod(frente, n) + 1} de $n"
                    onClick("Siguiente disco") { pasar(1); true }
                    customActions = listOf(CustomAccessibilityAction("Disco anterior") { pasar(-1); true })
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            // De atrás para adelante; el que va cayendo es el último que se dibuja.
            for (i in (if (n == 1) base else base + aLaVista) downTo base) key(i) {
                Funda(discos[Math.floorMod(i, n)], i, estado, aLaVista, m, cerca = i <= base + 1)
            }
        }
        Reja(m, disco, player, onPlay, onAlternar)
    }
}

private val RAPIDO = 400.dp

/** En qué disco se queda al soltarla en [aqui]: con un jalón rápido ([jalon] pasa de 1) en el que sigue de ese lado; si no, en el más cercano. */
internal fun dondeCae(aqui: Float, jalon: Float): Int = when {
    jalon < -1f -> floor(aqui).toInt() + 1
    jalon > 1f -> ceil(aqui).toInt() - 1
    else -> aqui.roundToInt()
}

@Composable
private fun Funda(disco: DiscoDeCaja, i: Int, estado: EstadoCaja, aLaVista: Int, m: MedidasCaja, cerca: Boolean) {
    // Las de atrás solo asoman una orilla: con su portada chica basta.
    val portada = rememberArtwork(disco.canciones.firstOrNull()?.uri, if (cerca) 320.dp else 160.dp)
    val o = Onix.current
    Box(
        Modifier.offset(y = m.arriba).size(m.funda).graphicsLayer {
            val atras = i - estado.pos.value
            transformOrigin = TransformOrigin(0.5f, 0f)
            cameraDistance = 5.6f
            if (atras >= 0f) {
                translationY = -atras * m.paso.toPx()
                val s = 1f - atras * ENCOGE
                scaleX = s; scaleY = s
                alpha = (aLaVista - atras).coerceIn(0f, 1f)
            } else {
                val t = (-atras).coerceAtMost(1f)
                translationY = m.cae.toPx() * t
                rotationX = -62f * t
                alpha = 1f - ((t - 0.24f) / 0.76f).coerceIn(0f, 1f)
            }
        }.drawBehind {
            // La sombra de una funda cae sobre la de atrás, o sea hacia arriba: la de Android cae hacia abajo y no se vería.
            // Mide lo que la de atrás: más ancha se vería flotando a los lados.
            val s = 20.dp.toPx()
            val orilla = size.width * ENCOGE / 2
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, TintasDisco.sombra.copy(alpha = 0.5f)), startY = -s, endY = 0f), Offset(orilla, -s), Size(size.width - orilla * 2, s))
        },
    ) {
        Box(
            Modifier.fillMaxSize().clip(FORMA_FUNDA).background(o.palette.surface).drawWithContent {
                drawContent()
                drawRect(TintasDisco.orilla, style = Stroke(2.dp.toPx()))
                drawRect(TintasDisco.surco, alpha = ((i - estado.pos.value) * 0.13f).coerceIn(0f, 1f))
            },
            contentAlignment = Alignment.Center,
        ) {
            if (portada == null) OnixText(disco.nombre.take(1).uppercase(), size = 72.sp, color = o.palette.textSecondary, title = true, weight = FontWeight.ExtraBold)
            ImagenSuave(portada, Modifier.fillMaxSize())
        }
    }
}

/** El frente de la caja: plástico del color de la canción, con sus hoyos y la etiqueta del disco que va adelante. */
@Composable
private fun BoxScope.Reja(m: MedidasCaja, disco: DiscoDeCaja, player: PlayerState, onPlay: (List<Song>, Int) -> Unit, onAlternar: () -> Unit) {
    val e = Onix.inicio
    val plastico = remember(e.tarjeta) { colorDelDisco(e.tarjeta) }
    val hoyo = lerp(e.fondo, Color.Black, 0.14f)
    val forma = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
    val puesto = disco.canciones.any { it.id == player.song?.id }
    val suena = puesto && player.isPlaying
    val tocar = { if (puesto) onAlternar() else onPlay(disco.canciones, 0) }
    Box(
        Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp).fillMaxWidth().height(m.reja)
            .shadow(12.dp, forma).drawWithCache {
                val cuerpo = Brush.verticalGradient(listOf(lerp(plastico, Color.White, 0.22f), lerp(plastico, Color.Black, 0.16f)))
                val borde = 12.dp.toPx()
                val hueco = 8.dp.toPx()
                val ancho = (size.width - borde * 2 - hueco * (HOYOS - 1)) / HOYOS
                val alto = (size.height - borde * 2 - hueco) / 2
                val radio = CornerRadius(5.dp.toPx())
                val adentro = Brush.verticalGradient(0f to TintasDisco.sombra.copy(alpha = 0.5f), 0.3f to Color.Transparent, 1f to Color.Transparent, startY = 0f, endY = alto)
                onDrawBehind {
                    drawRect(cuerpo)
                    drawRect(Color.White.copy(alpha = 0.25f), size = Size(size.width, 2.dp.toPx()))
                    for (fila in 0..1) for (c in 0 until HOYOS) {
                        val donde = Offset(borde + c * (ancho + hueco), borde + fila * (alto + hueco))
                        drawRoundRect(hoyo, donde, Size(ancho, alto), radio)
                        drawContext.transform.translate(donde.x, donde.y)
                        drawRoundRect(adentro, Offset.Zero, Size(ancho, alto), radio)
                        drawContext.transform.translate(-donde.x, -donde.y)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = 44.dp).fillMaxWidth().height(64.dp).shadow(3.dp, FORMA_FUNDA).background(TintasDisco.etiqueta)
                .tocableHundido(tocar, 0.98f).padding(start = 14.dp, end = 8.dp)
                .clearAndSetSemantics { contentDescription = "${disco.nombre}, ${disco.linea}"; onClick(if (suena) "Pausar" else "Escuchar") { tocar(); true } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // La etiqueta es de papel y mide siempre lo mismo: sus letras crecen con las del celular solo hasta donde caben.
            val d = LocalDensity.current
            fun fijo(t: Dp) = with(d) { (t * d.fontScale.coerceAtMost(1.1f)).toSp() }
            Column(Modifier.weight(1f)) {
                OnixText(disco.nombre, size = fijo(18.dp), color = TintasDisco.tintaEtiqueta, title = true, weight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp,
                    align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                OnixText(disco.linea, size = fijo(13.dp), color = TintasDisco.tintaEtiqueta.copy(alpha = 0.8f), align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).background(TintasDisco.tintaEtiqueta), contentAlignment = Alignment.Center) {
                Icon(if (suena) IconosBib.pausa else IconosBib.play, null, tint = TintasDisco.etiqueta, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private const val HOYOS = 9

/** Debajo de la caja: en cuál vas y, para no hojear una por una, todos tus álbumes juntos. */
@Composable
internal fun PieDeCaja(discos: List<DiscoDeCaja>, estado: EstadoCaja, onVerAlbumes: (() -> Unit)?) {
    if (discos.size < 2) return
    val o = Onix.current
    val p = o.palette
    val van by remember(discos.size) { derivedStateOf { Math.floorMod(estado.pos.value.roundToInt(), discos.size) + 1 } }
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText("$van de ${discos.size}", size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
        if (onVerAlbumes != null) OnixText("Ver tus álbumes", size = o.text(14), color = p.textSecondary, numerosFijos = false, modifier = Modifier.clickableSinOnda(onVerAlbumes).padding(vertical = 8.dp))
    }
}

/** Una lista en su renglón: su funda, con el disco que sale y gira cuando es la que suena. */
@Composable
internal fun FundaDeLista(suena: Boolean, girando: Boolean, etiqueta: Song?, portada: @Composable BoxScope.() -> Unit) {
    val salida by animateFloatAsState(if (suena) 1f else 0f, tween(600), label = "disco")
    val giro = rememberGiro(girando, VUELTA_MS)
    FundaConDisco(48.dp, 6.dp, 16.dp, { salida }, { giro.floatValue }, { m -> if (etiqueta != null) PortadaPlana(etiqueta, m, Modifier.fillMaxSize()) }, portada = portada)
}

/** "Todas tus canciones" con su orden, aleatorio y play. */
@Composable
internal fun CabezaCanciones(titulo: String, orden: String?, cuantas: Int, onOrden: () -> Unit, onAleatorio: () -> Unit, onPlay: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val e = o.biblioteca
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = o.text(20), color = p.textPrimary, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, align = TextAlign.Start, maxLines = 2,
                numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Row(Modifier.then(if (orden != null) Modifier.clickableSinOnda(onOrden) else Modifier).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (orden != null) {
                    Icon(IconosBib.orden, null, tint = p.textSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                OnixText(listOfNotNull(orden, cuantas.toString()).joinToString(" · "), size = o.text(14), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false)
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(40.dp).clip(CircleShape).background(e.lineaSuave).clickableSinOnda(onAleatorio), contentAlignment = Alignment.Center) {
            Icon(IconosBib.aleatorio, "Aleatorio", tint = p.textPrimary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(40.dp).clip(CircleShape).background(e.principal).tocableHundido(onPlay, 0.9f), contentAlignment = Alignment.Center) {
            Icon(IconosBib.play, "Reproducir todo", tint = e.sobrePrincipal, modifier = Modifier.size(20.dp))
        }
    }
}
