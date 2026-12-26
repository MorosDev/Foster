package dev.moros.onix.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.AlTerminar
import dev.moros.onix.data.Avance
import dev.moros.onix.data.AvisoFallo
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.DOBLE_NO
import dev.moros.onix.playback.EstadoSalida
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.EstiloRepro
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Lo que cualquier diseño del reproductor necesita: la canción, lo que se puede hacer con ella y lo que está abierto. */
internal class DatosRepro(
    val state: PlayerState,
    val liked: Boolean,
    val actions: PlayerActions,
    val onClose: () -> Unit,
    val onOpenMenu: () -> Unit,
    val onMenuCancion: (() -> Unit)?,
    val sonandoDesde: String?,
    val dobleVelocidad: Int,
    val remota: Boolean,
    val descargada: Boolean,
    val avanceDescarga: Avance?,
    val onDescargar: () -> Unit,
    val onDetenerDescarga: () -> Unit,
    val onArtista: (() -> Unit)?,
    val enVivo: Boolean,
    val videoclip: String?,
    val onVideo: (Boolean) -> Unit,
    val alTerminar: AlTerminar,
    val onAlTerminar: (AlTerminar) -> Unit,
    val onSalida: () -> Unit,
    val aviso: AvisoFallo?,
    val avisoCorto: String?,
    val onAvisoGuia: () -> Unit,
    val onAvisoCerrar: () -> Unit,
    val onAvisoReintentar: (() -> Unit)?,
    val esFavorita: (Song) -> Boolean,
    val onAlternarFavorita: (Song) -> Unit,
    /** Todo lo que se puede hacer con la canción, como en las píldoras del Clásico. */
    val herramientas: List<Herramienta>,
    val traduccion: Traduccion,
    val conLetra: Boolean,
    val onLetra: (Boolean) -> Unit,
    val onCola: () -> Unit,
    val gestos: GestosPortada,
    val tira: TiraPortadas,
    /** Foto completa: todo lo demás escondido. */
    val sola: Boolean,
    /** 0 = la portada, 1 = la letra encima. */
    val abreLetra: State<Float>,
)

/** Cuánto camina la fila con el dedo para llegar a la de al lado, en cada diseño. */
internal fun pasoDe(estilo: EstiloRepro, ancho: Float, densidad: Float): Float = when (estilo) {
    EstiloRepro.PASILLO -> 168f * densidad
    EstiloRepro.GALERIA -> ancho - 40f * densidad
    EstiloRepro.COLA -> ancho + 24f * densidad
    else -> ancho
}

/** La escena de cada diseño, menos el Clásico. Lo que va hasta atrás (con la barra de estado incluida) es [FondoDeEscena]. */
@Composable
internal fun EscenaFoster(estilo: EstiloRepro, d: DatosRepro, arriba: Dp, cola: @Composable () -> Unit) = ConLetraElegida(reproductor = true) {
    when (estilo) {
        EstiloRepro.SANGRE -> EscenaSangre(d, arriba)
        EstiloRepro.FOTO -> EscenaFoto(d)
        EstiloRepro.PASILLO -> EscenaPasillo(d)
        EstiloRepro.GALERIA -> EscenaGaleria(d)
        EstiloRepro.COLA -> EscenaCola(d, cola)
        EstiloRepro.CLASICO -> Unit
    }
}

// ── Lo que comparten ──

/**
 * Acomoda un diseño de abajo hacia arriba: las piezas toman el alto que necesitan y la primera (la de la foto), lo que quede, entre
 * [minimo] y [tope]. En una pantalla larga lo que sobra se reparte entre las [separaciones] (una antes de cada pieza y la de hasta
 * abajo); en una corta, se encogen ellas antes que la foto.
 */
@Composable
private fun Acomodo(separaciones: List<Dp>, minimo: Dp, tope: Dp, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxSize()) { medibles, limites ->
        val ancho = limites.maxWidth
        val alto = limites.maxHeight
        val piezas = medibles.drop(1).map { it.measure(Constraints.fixedWidth(ancho)) }
        val huecos = separaciones.map { it.roundToPx() }
        val libre = alto - piezas.sumOf { it.height }
        val zona = (libre - huecos.sum()).coerceIn(minimo.roundToPx(), maxOf(tope, minimo).roundToPx()).coerceAtMost(libre.coerceAtLeast(0))
        val paraHuecos = libre - zona
        val encoge = if (paraHuecos < huecos.sum()) paraHuecos.toFloat() / huecos.sum() else 1f
        val extra = ((paraHuecos - huecos.sum()) / huecos.size.toFloat()).coerceAtLeast(0f)
        val foto = medibles.first().measure(Constraints.fixed(ancho, zona))
        layout(ancho, alto) {
            foto.place(0, 0)
            var y = zona.toFloat()
            piezas.forEachIndexed { i, p ->
                y += huecos[i] * encoge + extra
                p.place(0, y.roundToInt())
                y += p.height
            }
        }
    }
}

/** Cerrar y ⋮. En medio, a dónde suena si no es el celular; si no, de dónde viene ([conDesde]) o nada. */
@Composable
private fun CabezaDeEscena(d: DatosRepro, conDesde: Boolean) {
    val salida by EstadoSalida.actual.collectAsState()
    when {
        salida?.externa == true -> Cabeza(null, d.onClose, d.onOpenMenu, enMedio = { CapsulaSalida(LocalTonoRepro.current, conLetra = d.conLetra, abrir = d.onSalida) })
        conDesde -> Cabeza(d.sonandoDesde, d.onClose, d.onOpenMenu)
        else -> Cabeza(null, d.onClose, d.onOpenMenu, enMedio = {})
    }
}

/** Encima de la foto: la cabeza, los segundos que se saltan, el 2×, el video, el aviso de un fallo y la letra. */
@Composable
private fun BoxScope.EncimaDeLaFoto(d: DatosRepro, conDesde: Boolean = false, margen: Dp = 16.dp) {
    val e = Onix.reproductor
    AnimatedVisibility(d.conLetra, enter = fadeIn(tween(280, delayMillis = 80)), exit = fadeOut(tween(160))) {
        Box(Modifier.fillMaxSize().padding(top = e.cabeza.dp)) { LetraDeEscena(d, margen) }
    }
    Box(Modifier.fillMaxWidth()) { CabezaDeEscena(d, conDesde) }
    Avisos(d, Modifier.fillMaxSize().padding(top = e.cabeza.dp))
}

@Composable
private fun LetraDeEscena(d: DatosRepro, margen: Dp = 16.dp) {
    LetraCaja(
        state = d.state, traduccion = d.traduccion, tamano = 22f * LetraReproductor.escala(), radio = 0.dp,
        actions = d.actions, onPortada = { d.onLetra(false) }, sinFondo = true, limpia = true, margen = margen,
    )
}

/** El salto, el 2×, "Ver video" y el aviso de un fallo, sobre lo que mida [modifier]. */
@Composable
private fun Avisos(d: DatosRepro, modifier: Modifier, conVideo: Boolean = true) {
    val margen = if (Onix.reproductor.claro) 24.dp else 16.dp
    Box(modifier) {
        AvisoPortada(
            visible = d.gestos.salto != 0, texto = textoDeSalto(d.gestos.salto),
            modifier = Modifier.align(if (d.gestos.salto < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = margen),
        )
        AvisoPortada(visible = d.dobleVelocidad != DOBLE_NO, texto = textoDeDoble(d.dobleVelocidad), modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
        if (conVideo && !d.enVivo && !d.conLetra && d.videoclip != null && d.aviso == null && d.tira.momento == null) {
            PildoraVerVideo(enVideo = false, clave = d.state.song?.id, onClick = d::verVideo, modifier = Modifier.align(Alignment.TopEnd).padding(horizontal = 16.dp))
        }
        if (d.aviso != null) {
            TarjetaAvisoPortada(d.aviso, 16.dp, d.onAvisoReintentar, d.onAvisoGuia, d.onAvisoCerrar, Modifier.padding(horizontal = 8.dp), conVelo = false)
        }
    }
}

private fun DatosRepro.verVideo() {
    onVideo(true)
    if (!state.isPlaying) actions.onTogglePlay()
}

@Composable
private fun Titulo(d: DatosRepro, m: MedidasTitulo, alto: Dp, alineado: Alignment) {
    // Siempre el mismo alto: así nada se mueve al pasar de un título de un renglón a uno de dos.
    Box(Modifier.fillMaxWidth().heightIn(min = alto), contentAlignment = alineado) {
        TituloYCorazon(
            d.state, d.liked, d.actions, d.remota, d.descargada, d.avanceDescarga, d.onDescargar, d.onDetenerDescarga, d.onArtista,
            d.enVivo, d.avisoCorto, d.onMenuCancion, d.esFavorita, d.onAlternarFavorita, m = m,
        )
    }
}

@Composable
private fun Barra(d: DatosRepro, margen: Dp, grosor: Int, alArrastrar: Int, tiempos: Boolean = true) {
    Box(Modifier.fillMaxWidth().padding(horizontal = margen)) {
        if (d.enVivo) EnVivo() else BarraRepro(d.state.durationMs, d.actions.onSeek, normal = grosor, arrastrando = alArrastrar, tiempos = tiempos)
    }
}

private class AccionDeFila(val nombre: String, val icono: ImageVector, val puesta: Boolean = false, val vivo: (@Composable (Dp) -> Unit)? = null, val alTocar: () -> Unit)

private val ORDEN_DE_FILA = with(IconosRepro) { listOf(aPlaylist, compartir, descargar, comentarios, temporizador, ecualizador, velocidad) }

/** Letra, lo que sigue y todas las herramientas. Se desliza: la última se asoma a medias para que se note. */
@Composable
private fun Fila(d: DatosRepro, conCola: Boolean, margen: Dp = 4.dp, conVideo: Boolean = false) {
    val e = Onix.reproductor
    val acciones = buildList {
        if (!d.enVivo) add(AccionDeFila(if (d.conLetra) "Quitar la letra" else "Ver la letra", IconosRepro.letra, d.conLetra) { d.onLetra(!d.conLetra) })
        // Lo que más se usa va a la vista; lo demás, deslizando.
        addAll(d.herramientas.sortedBy { ORDEN_DE_FILA.indexOf(it.icono) }.map { h -> AccionDeFila(h.nombre, h.icono, h.puesta, h.vivo, h.accion) })
        if (conCola) add(minOf(size, 2), AccionDeFila("Lo que sigue", IconosRepro.cola, alTocar = d.onCola))
        if (conVideo && !d.enVivo && d.videoclip != null && d.tira.momento == null) add(AccionDeFila("Ver video", IconosRepro.video) { d.verVideo() })
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp)) {
        val libre = maxWidth - margen * 2
        val caben = libre / 48.dp
        // Con más botones que lugar, cada uno mide lo justo para que el último se vea cortado a la mitad.
        val paso = if (acciones.size <= caben) 48.dp else (maxWidth - margen) / (kotlin.math.floor((maxWidth - margen) / 56.dp - 0.5f) + 0.5f)
        val fila = rememberScrollState()
        Row(
            (if (acciones.size <= caben) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().seEscondeEnLasOrillas(fila, margen).horizontalScroll(fila)).height(48.dp).padding(horizontal = margen),
            // En una radio quedan pocas: repartidas, no una en cada orilla.
            horizontalArrangement = if (acciones.size <= caben) Arrangement.SpaceEvenly else Arrangement.Start,
        ) {
            acciones.forEach { a ->
                Box(Modifier.width(paso), contentAlignment = Alignment.Center) {
                    ControlSlot(onClick = a.alTocar) {
                        val fondo by animateFloatAsState(if (a.puesta) 0.16f else 0f, tween(200), label = "puesta")
                        Box(Modifier.size(40.dp).drawBehind { drawCircle(e.tinta.copy(alpha = fondo)) }, contentAlignment = Alignment.Center) {
                            a.vivo?.invoke(24.dp) ?: Icon(a.icono, a.nombre, tint = e.tinta.copy(alpha = if (a.puesta) 1f else 0.85f), modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Los botones se desvanecen al llegar a la orilla por la que todavía hay más. */
private fun Modifier.seEscondeEnLasOrillas(fila: androidx.compose.foundation.ScrollState, margen: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val w = (margen + 32.dp).toPx()
        val antes = (fila.value / w).coerceIn(0f, 1f)
        val despues = ((fila.maxValue - fila.value) / w).coerceIn(0f, 1f)
        if (antes > 0f) drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 1f - antes), 1f to Color.Black, endX = w), size = androidx.compose.ui.geometry.Size(w, size.height), blendMode = BlendMode.DstIn)
        if (despues > 0f) drawRect(
            Brush.horizontalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - despues), startX = size.width - w, endX = size.width),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height), blendMode = BlendMode.DstIn,
        )
    }

/** Al abrir el reproductor, la portada crece a su lugar. */
@Composable
private fun Modifier.creceAlAbrir(): Modifier {
    val entrada = remember { Animatable(0.9f) }
    LaunchedEffect(Unit) { entrada.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
    return graphicsLayer { scaleX = entrada.value; scaleY = entrada.value }
}

// ── Lo de hasta atrás ──

/** Con una portada muy clara, las letras blancas necesitan un velo más oscuro (0..0.3 de más). */
@Composable
private fun rememberVeloDeMas(d: DatosRepro): State<Float> {
    val chica = rememberArtwork(d.state.song?.uri, 48.dp)
    val claridad by produceState(0f, chica) {
        val img = chica
        if (img != null) value = withContext(Dispatchers.Default) { luminanciaMedia(img) }
    }
    return animateFloatAsState(((claridad - 0.35f) / 0.4f).coerceIn(0f, 1f) * 0.3f, tween(700), label = "veloDeMas")
}

/** Lo que [VeloSangre] oscurece a cada altura de la pantalla. */
private val VELO_SANGRE = VeloPropio("sangre") { y -> 0.27f * ((y - 0.4f) / 0.18f).coerceIn(0f, 1f) + 0.26f * ((y - 0.58f) / 0.42f).coerceIn(0f, 1f) }

/** A sangre: el color de la portada, de orilla a orilla. Pasa junto con la foto. */
@Composable
internal fun FondoSangre(d: DatosRepro) {
    val nueva = rememberArtwork(d.tira.momento?.cruce?.uri, 48.dp)
    val luz by produceState<Color?>(null, nueva) {
        val img = nueva
        value = if (img == null) null else withContext(Dispatchers.Default) { colorDominante(img) }
    }
    Box(Modifier.fillMaxSize().background(Onix.reproductor.base).luzDeCruce(d.tira.momento) { luz }) {
        Tira(
            d.tira, 48.dp, anda = false, modifier = Modifier.fillMaxSize(), capa = { alpha *= fundido(it) },
            foto = { c, _ -> rememberFondoDePortada(c.uri, VELO_SANGRE)?.let { Image(it.imagen, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } },
        )
    }
}

/** Cuánto sobra de cada lado de la foto completa: es lo que se recorre al pasarla. */
internal val HOLGURA_FOTO = 64.dp

/** Foto completa: la portada llena la pantalla, y abajo se difumina para que lo escrito se lea. */
@Composable
internal fun FondoFoto(d: DatosRepro, abajo: Dp) {
    val e = Onix.reproductor
    val mas = rememberVeloDeMas(d)
    val sola = animateFloatAsState(if (d.sola) 1f else 0f, tween(350), label = "sola")
    val abre = d.abreLetra
    Box(Modifier.fillMaxSize().marcoDePortada(0.dp, funde = true).background(e.base).clipToBounds()) {
        Tira(
            d.tira, 480.dp, anda = d.state.isPlaying, modifier = Modifier.fillMaxSize(), capa = { alpha *= fundido(it) },
            foto = { c, arte ->
                val centro = rememberCentro(c.uri)
                val forma = arte?.let { it.width.toFloat() / it.height } ?: 1f
                FotoDeCarta(c, arte, d.tira, d.state.isPlaying, Modifier.cubriendo(forma, HOLGURA_FOTO, centro).corridaDeFoto(d.tira, c))
            },
        )
        // El difuminado va en su propia capa para poder deshacerle la orilla de arriba.
        Box(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = 1f - sola.value * (1f - abre.value) }.drawWithContent {
                drawContent()
                val y = (size.height - (abajo + 360.dp).toPx()) * (1f - abre.value) - 88.dp.toPx() * abre.value
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = y, endY = y + 88.dp.toPx()), blendMode = BlendMode.DstIn)
            },
        ) {
            Tira(
                d.tira, 48.dp, anda = false, modifier = Modifier.fillMaxSize(), capa = { alpha *= fundido(it) },
                foto = { c, _ ->
                    val centro = rememberCentro(c.uri)
                    val difusa = rememberDifusa(c.uri, 2)
                    if (difusa != null) Image(
                        difusa, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().cubriendo(difusa.width.toFloat() / difusa.height, HOLGURA_FOTO, centro).corridaDeFoto(d.tira, c),
                    )
                },
            )
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - 0.75f * sola.value }.drawBehind {
            val m = mas.value
            val a = abre.value
            fun velo(k: Float) = Color.Black.copy(alpha = (k + if (k > 0f) m else 0f).coerceAtMost(0.9f))
            val alto = size.height
            val y = 1f - (abajo + 200.dp).toPx() / alto
            val cero = (y - 240.dp.toPx() / alto).coerceAtLeast(0.2f)
            drawRect(
                Brush.verticalGradient(
                    0f to velo(0.4f), (56.dp.toPx() / alto) to velo(0.28f + 0.16f * a), (144.dp.toPx() / alto) to velo(0.44f * a), cero to velo(0.44f * a),
                    y.coerceAtLeast(cero) to velo(0.65f), 1f to velo(0.85f),
                ),
            )
        })
    }
}

/** La foto se recorre un poco dentro de la pantalla mientras se funde con la otra. */
private fun Modifier.corridaDeFoto(tira: TiraPortadas, c: Carta): Modifier =
    graphicsLayer { translationX = tira.lugarDe(c).coerceIn(-1f, 1f) * HOLGURA_FOTO.toPx() }

// ── A sangre ──

@Composable
private fun EscenaSangre(d: DatosRepro, arriba: Dp) {
    val e = Onix.reproductor
    val mas = rememberVeloDeMas(d)
    Box(Modifier.fillMaxSize()) {
        // El velo va sobre toda la pantalla, también detrás de la hora: oscurece donde hay algo escrito y deja limpia la cara.
        Acomodo(listOf(0.dp, 24.dp, 16.dp, 16.dp, 16.dp), minimo = 160.dp, tope = 400.dp) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize().layout { medible, limites ->
                        // Llega hasta la orilla de arriba, por detrás de la hora.
                        val h = limites.maxHeight + arriba.roundToPx() - 8.dp.roundToPx()
                        val p = medible.measure(Constraints.fixed(limites.maxWidth, h))
                        layout(limites.maxWidth, limites.maxHeight) { p.place(0, -arriba.roundToPx()) }
                    }.marcoDePortada(0.dp, funde = true).then(d.gestos.modifier),
                ) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            alpha = 1f - d.abreLetra.value
                        }.drawWithContent {
                            drawContent()
                            drawRect(Brush.verticalGradient(0.6f to Color.Black, 0.97f to Color.Transparent), blendMode = BlendMode.DstIn)
                        },
                    ) {
                        Tira(
                            d.tira, 400.dp, anda = d.state.isPlaying, modifier = Modifier.fillMaxSize(),
                            capa = { lugar ->
                                if (abs(lugar) >= 1f) alpha = 0f
                                translationX = lugar * size.width
                                clip = true
                            },
                            // La imagen camina más despacio que su marco.
                            foto = { c, arte ->
                                FotoDeCarta(c, arte, d.tira, d.state.isPlaying, Modifier.graphicsLayer { translationX = -d.tira.lugarDe(c).coerceIn(-1f, 1f) * 0.3f * size.width })
                            },
                        )
                    }
                }
                Box(Modifier.fillMaxSize().drawBehind {
                    val m = mas.value
                    val sube = arriba.toPx()
                    val alto = sube + 112.dp.toPx()
                    // Se sostiene hasta la mitad de los botones: antes de ellos, sobre una portada blanca no se verían.
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.36f + m), (sube + 24.dp.toPx()) / alto to Color.Black.copy(alpha = 0.26f + m), 1f to Color.Transparent,
                            startY = -sube, endY = alto - sube,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, -sube), size = androidx.compose.ui.geometry.Size(size.width, alto),
                    )
                })
                EncimaDeLaFoto(d)
            }
            Titulo(d, MedidasTitulo(30, 19, 1, artista = 18), 72.dp, Alignment.CenterStart)
            Barra(d, 16.dp, 6, 10)
            Controles(d.state, d.actions, d.alTerminar, d.onAlTerminar, MedidasControles(play = 54, lados = 42))
            Fila(d, conCola = true)
        }
    }
}

/** El velo de A sangre, detrás de lo escrito: nada sobre la foto y más oscuro hacia abajo. */
@Composable
internal fun VeloSangre(d: DatosRepro) {
    val mas = rememberVeloDeMas(d)
    Box(Modifier.fillMaxSize().drawBehind {
        val m = mas.value
        fun velo(k: Float) = Color.Black.copy(alpha = (k + m).coerceAtMost(0.9f))
        val a = d.abreLetra.value
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = (0.27f + m) * a), 0.4f to Color.Black.copy(alpha = (0.27f + m) * a), 0.58f to velo(0.27f), 1f to velo(0.53f)))
    })
}

// ── Foto completa ──

@Composable
private fun EscenaFoto(d: DatosRepro) {
    val sola = animateFloatAsState(if (d.sola) 1f else 0f, tween(350), label = "sola")
    // Los gestos van en toda la pantalla, por detrás de los botones: también sirven cuando la foto está sola.
    Box(Modifier.fillMaxSize().then(d.gestos.modifier))
    if (d.sola && sola.value == 1f) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - sola.value; translationY = 24.dp.toPx() * sola.value }) {
        Acomodo(listOf(0.dp, 8.dp, 0.dp, 16.dp, 16.dp), minimo = 120.dp, tope = 4000.dp) {
            Box(Modifier.fillMaxSize()) { EncimaDeLaFoto(d) }
            Titulo(d, MedidasTitulo(34, 22, 2, artista = 17, corazonAbajo = true), 72.dp, Alignment.BottomStart)
            Barra(d, 16.dp, 3, 8, tiempos = false)
            Controles(d.state, d.actions, d.alTerminar, d.onAlTerminar, MedidasControles(play = 46, lados = 34))
            Fila(d, conCola = true)
        }
    }
}

// ── Pasillo ──

internal const val LADO_PASILLO = 232f
/** Desde dónde se mira el pasillo, en las mismas unidades que el lado. */
private const val MIRADA = 700f

@Composable
private fun EscenaPasillo(d: DatosRepro) {
    val e = Onix.reproductor
    Acomodo(listOf(0.dp, 16.dp, 8.dp, 16.dp, 16.dp + e.colaAlto.dp), minimo = 200.dp, tope = 400.dp) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(top = e.cabeza.dp).creceAlAbrir().graphicsLayer { alpha = 1f - d.abreLetra.value }.then(d.gestos.modifier)) {
                Pasillo(d)
            }
            EncimaDeLaFoto(d, conDesde = true)
        }
        Titulo(d, MedidasTitulo(25, 19, 1, artista = 17, centrado = true), 72.dp, Alignment.Center)
        Barra(d, 16.dp, 6, 10)
        Controles(d.state, d.actions, d.alTerminar, d.onAlTerminar, MedidasControles(play = 46, lados = 34))
        Fila(d, conCola = false)
    }
}

@Composable
private fun BoxScope.Pasillo(d: DatosRepro) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // Abajo de la carta va su reflejo: una cuarta parte.
        val lado = minOf(maxWidth * 0.645f, (maxHeight - 24.dp) / 1.25f).coerceAtLeast(96.dp)
        val alto = lado * 1.25f + 8.dp
        val k = lado.value / LADO_PASILLO
        val halo = rememberHalo()
        val orilla = rememberOrilla()
        Box(Modifier.align(Alignment.Center).size(lado, alto).zIndex(-9f)) { Box(Modifier.size(lado).haloDePortada { halo.value }) }
        Tira(
            d.tira, 240.dp, anda = d.state.isPlaying,
            modifier = Modifier.align(Alignment.Center).size(lado, alto),
            orden = { c -> -abs(c.lugar + d.tira.enMedio).toFloat() },
            capa = { lugar ->
                enPasillo(lugar, k, (lado / alto) / 2f)
                alpha *= (3f - abs(lugar)).coerceIn(0f, 1f)
            },
            foto = { c, arte ->
                val marco = remember { MarcoSuelto() }
                Column {
                    Box(Modifier.size(lado).then(if (c.lugar == 0) Modifier.marcoDePortada(10.dp) else Modifier).clip(RoundedCornerShape(10.dp)).orillaDePortada(10.dp) { if (c.lugar == 0) orilla.value * (1f - marco.fuera) else 0f }) {
                        FotoDeCarta(c, arte, d.tira, d.state.isPlaying, marco = marco)
                    }
                    Spacer(Modifier.height(8.dp))
                    // El reflejo es el de su cuadro: si se hizo más angosto, él también.
                    Box(Modifier.graphicsLayer { scaleX = 1f - 0.16f * marco.fuera }) { Reflejo(lado) { if (arte != null) Image(arte, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
                }
            },
        )
    }
}

/**
 * Acomoda una portada que está a [lugar] lugares de la de en medio: de frente si le toca, de lado si no. [k] = cuánto mide su lado entre
 * [LADO_PASILLO] y [medio] = a qué altura de su caja queda su centro (0..1).
 */
internal fun GraphicsLayerScope.enPasillo(lugar: Float, k: Float, medio: Float) {
    val c = lugar.coerceIn(-1f, 1f)
    val x = c * 156f + (lugar - c) * 56f
    val angulo = Math.toRadians(58.0 * c)
    val encoge = 1f - 0.06f * abs(c)
    // Todas se miran desde el mismo punto, enfrente de la de en medio. Android mira cada capa desde su propio centro: girarla un
    // poco menos y ensancharla da justo el mismo dibujo.
    val seno = sin(angulo)
    val coseno = encoge * cos(angulo) + x * seno / MIRADA
    transformOrigin = TransformOrigin(0.5f, medio)
    cameraDistance = MIRADA * k / 72f * density
    rotationY = -Math.toDegrees(atan2(seno, coseno)).toFloat()
    scaleX = hypot(seno, coseno).toFloat()
    scaleY = encoge
    translationX = x * k * density
}

/** El reflejo de una portada de [lado]: su cuarta parte de abajo, de cabeza y deshaciéndose. */
@Composable
internal fun Reflejo(lado: Dp, foto: @Composable () -> Unit) {
    Box(
        Modifier.width(lado).height(lado * 0.25f).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.24f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }.clipToBounds(),
    ) {
        Box(Modifier.width(lado).requiredHeight(lado).align(Alignment.TopCenter).graphicsLayer { translationY = lado.toPx() * 0.375f; scaleY = -1f }.clip(RoundedCornerShape(10.dp))) { foto() }
    }
}

// ── Galería ──

private val MARGEN_GALERIA = 48.dp

@Composable
private fun EscenaGaleria(d: DatosRepro) {
    val e = Onix.reproductor
    Acomodo(listOf(8.dp, 16.dp, 8.dp, 24.dp, 16.dp), minimo = 200.dp, tope = 416.dp) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(top = e.cabeza.dp).creceAlAbrir().graphicsLayer { alpha = 1f - d.abreLetra.value }.then(d.gestos.modifier)) {
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    val lado = minOf(maxWidth - MARGEN_GALERIA * 2, maxHeight - 48.dp).coerceAtLeast(96.dp)
                    val paso = maxWidth - 40.dp
                    Tira(
                        d.tira, 280.dp, anda = d.state.isPlaying, modifier = Modifier.align(Alignment.Center).size(lado),
                        capa = { lugar ->
                            if (abs(lugar) >= 1.5f) alpha = 0f
                            translationX = lugar * paso.toPx()
                        },
                        foto = { c, arte ->
                            val forma = RoundedCornerShape(4.dp)
                            val marco = remember { MarcoSuelto() }
                            Box(
                                Modifier.fillMaxSize().then(if (c.lugar == 0) Modifier.marcoDePortada(4.dp) else Modifier).graphicsLayer {
                                    // La sombra es del cuadro completo: si alguien se salió de él, la dibuja quien lo mueve.
                                    shadowElevation = 24.dp.toPx() * (1f - marco.fuera)
                                    ambientShadowColor = Color.Black.copy(alpha = 0.5f)
                                    spotShadowColor = Color.Black.copy(alpha = 0.7f)
                                    shape = forma
                                    clip = true
                                },
                            ) { FotoDeCarta(c, arte, d.tira, d.state.isPlaying, marco = marco) }
                        },
                    )
                }
            }
            EncimaDeLaFoto(d, margen = MARGEN_GALERIA)
        }
        Titulo(d, MedidasTitulo(22, 18, 2, artista = 16, margen = 48), 80.dp, Alignment.TopStart)
        Barra(d, MARGEN_GALERIA, 2, 6)
        Controles(d.state, d.actions, d.alTerminar, d.onAlTerminar, MedidasControles(play = 38, lados = 28, margen = 36))
        Fila(d, conCola = true, margen = 36.dp)
    }
}

// ── Con la cola ──

@Composable
private fun EscenaCola(d: DatosRepro, cola: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        CabezaDeEscena(d, conDesde = true)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            val halo = rememberHalo()
            val orilla = rememberOrilla()
            val marco = remember { MarcoSuelto() }
            Box(Modifier.size(96.dp).haloDePortada { halo.value }.creceAlAbrir().marcoDePortada(8.dp).clip(RoundedCornerShape(8.dp)).orillaDePortada(8.dp) { orilla.value * (1f - marco.fuera) }.then(d.gestos.modifier)) {
                Tira(
                    d.tira, 96.dp, anda = d.state.isPlaying, modifier = Modifier.fillMaxSize(),
                    capa = { alpha *= fundido(it) },
                    foto = { c, arte -> FotoDeCarta(c, arte, d.tira, d.state.isPlaying, marco = marco.takeIf { c.lugar == 0 }) },
                )
            }
            Box(Modifier.weight(1f)) { Titulo(d, MedidasTitulo(21, 17, 2, artista = 15), 96.dp, Alignment.CenterStart) }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            androidx.compose.animation.AnimatedVisibility(!d.conLetra, enter = fadeIn(tween(240)), exit = fadeOut(tween(160))) { cola() }
            androidx.compose.animation.AnimatedVisibility(d.conLetra, enter = fadeIn(tween(240)), exit = fadeOut(tween(160))) { LetraDeEscena(d) }
            // El video va en su fila de botones: aquí taparía la lista.
            Avisos(d, Modifier.fillMaxSize(), conVideo = false)
        }
        Spacer(Modifier.height(8.dp))
        Barra(d, 16.dp, 6, 10)
        Spacer(Modifier.height(8.dp))
        Controles(d.state, d.actions, d.alTerminar, d.onAlTerminar, MedidasControles(play = 46, lados = 34))
        Fila(d, conCola = false, conVideo = true)
        Spacer(Modifier.height(16.dp))
    }
}
