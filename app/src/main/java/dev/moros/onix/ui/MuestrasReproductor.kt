package dev.moros.onix.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.AlTerminar
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.EstadoSalida
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.playback.QueueEntry
import dev.moros.onix.theme.EstiloRepro
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.ReproductorElegido
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.papelDe
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** true dentro de una muestra: ahí las portadas que se mueven van quietas, para no abrir seis veces el mismo video. */
internal val LocalEnMuestra = staticCompositionLocalOf { false }

private val ANCHO_DE_MUESTRA = 360.dp
/** Como un celular sin alargar: con menos alto, la portada del Clásico ya no llenaría el ancho. */
private const val FORMA_DE_MUESTRA = 360f / 760f

/** Con qué se pintan las muestras: lo que suena o, si no hay nada, lo último que agregaste. */
internal fun estadoDeMuestra(state: PlayerState, canciones: List<Song>): PlayerState {
    if (state.song != null) return state.copy(isPlaying = false)
    val nuevas = canciones.sortedByDescending { it.dateAdded }.take(8)
    if (nuevas.isEmpty()) return PlayerState()
    val yo = if (nuevas.size > 1) 1 else 0
    return PlayerState(
        song = nuevas[yo], durationMs = nuevas[yo].durationMs, anterior = nuevas.getOrNull(yo - 1),
        upNext = nuevas.drop(yo + 1).mapIndexed { i, s -> QueueEntry(yo + 1 + i, s) }, recorridoCola = nuevas.mapIndexed { i, s -> QueueEntry(i, s) },
    )
}

/** El reproductor de verdad, en chico: el que ves es el que queda. */
@Composable
internal fun PaginaReproductor(estado: PlayerState) {
    val context = LocalContext.current
    val conFondoPropio = rememberFondoPropio(estado.song) != null
    MuestrasDeDos(
        EstiloRepro.entries, ReproductorElegido.estilo, { it.nombre }, { if (it.sobreFoto && conFondoPropio) "Aquí la portada va en lugar de tu fondo" else it.corto },
        onElegir = { ReproductorElegido.elegir(context, it) },
    ) { r, m -> MuestraReproductor(r, estado, m) }
}

@Composable
internal fun MuestraReproductor(estilo: EstiloRepro, estado: PlayerState, modifier: Modifier) = EnChico(modifier) { ReproductorDeMuestra(estilo, estado) }

/** Pantallas para escoger, dos por renglón: tocar una la pone. [muestra] las dibuja de verdad, en chico. */
@Composable
internal fun <T> MuestrasDeDos(
    todas: List<T>, elegida: T, nombre: (T) -> String, corto: (T) -> String, onElegir: (T) -> Unit, forma: Float = FORMA_DE_MUESTRA, muestra: @Composable (T, Modifier) -> Unit,
) {
    val e = Onix.inicio
    // Una por cuadro: todas de golpe trababan la entrada a la página.
    var listas by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (listas < todas.size) { withFrameNanos { }; withFrameNanos { }; listas++ } }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        todas.withIndex().chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                par.forEach { (i, una) ->
                    val si = una == elegida
                    val esquinas = RoundedCornerShape(16.dp)
                    Column(Modifier.weight(1f).semantics { selected = si; role = Role.RadioButton }.clickableSinOnda { onElegir(una) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(forma).clip(esquinas).background(e.tarjeta).border(if (si) 2.dp else 1.dp, if (si) e.texto else e.linea, esquinas)) {
                            val sale by animateFloatAsState(if (i < listas) 1f else 0f, tween(240), label = "muestra")
                            if (i < listas) muestra(una, Modifier.matchParentSize().padding(if (si) 2.dp else 1.dp).clip(RoundedCornerShape(if (si) 14.dp else 15.dp)).graphicsLayer { alpha = sale })
                            // Encima: sus botones no son para tocarse, toda la muestra la elige.
                            Box(Modifier.matchParentSize().clickableSinOnda { onElegir(una) })
                        }
                        NombreDeMuestra(nombre(una), corto(una), si)
                    }
                }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Dibuja [contenido] como si fuera un celular y lo encoge hasta caber. Le dice qué alto le tocó. */
@Composable
internal fun EnChico(modifier: Modifier, contenido: @Composable (alto: Dp) -> Unit) {
    BoxWithConstraints(modifier.clipToBounds().clearAndSetSemantics { }) {
        val escala = maxWidth / ANCHO_DE_MUESTRA
        val alto = maxHeight / escala
        Box(
            Modifier.fillMaxSize().wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(ANCHO_DE_MUESTRA, alto)
                .graphicsLayer { scaleX = escala; scaleY = escala; transformOrigin = TransformOrigin(0f, 0f) },
        ) { CompositionLocalProvider(LocalEnMuestra provides true) { contenido(alto) } }
    }
}

// ── En el ⋮ del reproductor ──

/** Lo que el diseño puesto no trae a la vista (el Clásico lo trae todo). */
@Composable
internal fun accionesDeMas(
    state: PlayerState, alTerminar: AlTerminar, onAlTerminar: (AlTerminar) -> Unit, onAleatorio: () -> Unit, onSalida: () -> Unit,
    onComentarios: (() -> Unit)?, onDescargar: (() -> Unit)?,
): List<AccionMenu> {
    val estilo = estiloDelReproductor(enVideo = false) ?: return emptyList()
    val salida by EstadoSalida.actual.collectAsState()
    return buildList {
        if (estilo == EstiloRepro.SANGRE) {
            add(AccionMenu(IconosRepro.aleatorio, "Aleatorio", if (state.shuffle) "Encendido" else "Apagado", onAleatorio))
            val repite = alTerminar == AlTerminar.REPETIR || alTerminar == AlTerminar.REPETIR_UNA
            add(AccionMenu(
                if (alTerminar == AlTerminar.REPETIR_UNA) IconosRepro.repetirUna else IconosRepro.repetir, "Repetir",
                if (!repite) "Apagado" else if (alTerminar == AlTerminar.REPETIR) "La cola" else "La canción",
            ) { onAlTerminar(siguienteRepeticion(alTerminar)) })
        }
        add(AccionMenu(iconoDeSalida(salida), "Salida", salida?.nombre ?: "Este celular", onSalida))
        onComentarios?.let { add(AccionMenu(IconosRepro.comentarios, "Comentarios", "De YouTube", it)) }
        onDescargar?.let { add(AccionMenu(IconosRepro.descargar, "Descargar", "Al celular", it)) }
    }
}

/** Los seis en fila, dibujados con la portada que suena: tocar uno cambia el de atrás en ese momento. */
@Composable
internal fun ElegirReproductor(song: Song?) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val arte = rememberArtwork(song?.uri, 96.dp)
    val color by produceState<Color?>(null, arte) { arte?.let { img -> value = withContext(Dispatchers.Default) { colorDominante(img) } } }
    val fila = rememberScrollState()
    Row(Modifier.fillMaxWidth().horizontalScroll(fila).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        EstiloRepro.entries.forEach { r ->
            val si = r == ReproductorElegido.estilo
            Column(
                Modifier.width(88.dp).semantics { selected = si; role = Role.RadioButton }.tocableHundido({ ReproductorElegido.elegir(context, r) }, 0.95f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val forma = RoundedCornerShape(12.dp)
                Box(Modifier.size(88.dp, 152.dp).border(if (si) 2.dp else 1.dp, if (si) e.texto else e.linea, forma).padding(if (si) 4.dp else 1.dp)) {
                    Croquis(r, arte, color, Modifier.fillMaxSize().clip(RoundedCornerShape(if (si) 8.dp else 11.dp)))
                }
                Spacer(Modifier.height(8.dp))
                OnixText(r.nombre, size = o.text(12), color = if (si) e.texto else e.tenue, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** Un reproductor en unos cuantos bloques: la portada donde va y rayas por lo escrito. */
@Composable
private fun Croquis(r: EstiloRepro, arte: ImageBitmap?, color: Color?, modifier: Modifier) {
    val fondo = lerp(color ?: Onix.reproductor.hueco, Color.Black, 0.55f)
    val papel = r == EstiloRepro.GALERIA
    val tinta = if (papel) Color.Black.copy(alpha = 0.7f) else Color.White
    val foto: @Composable (Modifier) -> Unit = { m ->
        if (arte != null) Image(arte, null, contentScale = ContentScale.Crop, modifier = m) else Box(m.background(tinta.copy(alpha = 0.2f)))
    }
    BoxWithConstraints(modifier.background(if (papel) papelDe(color) else fondo)) {
        val u = maxWidth / 36
        when (r) {
            EstiloRepro.CLASICO -> foto(Modifier.offset(u * 3, u * 6).size(u * 30).clip(RoundedCornerShape(u * 2)))
            EstiloRepro.SANGRE -> Box(Modifier.fillMaxWidth().height(u * 36)) {
                foto(Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to fondo.copy(alpha = 0f), 1f to fondo)))
            }
            EstiloRepro.FOTO -> {
                foto(Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Black.copy(alpha = 0f), 0.75f to Color.Black.copy(alpha = 0.65f))))
            }
            EstiloRepro.PASILLO -> {
                listOf(-1, 1).forEach { l ->
                    foto(Modifier.offset(u * (8 + l * 16), u * 9).size(u * 20).graphicsLayer { rotationY = -l * 50f; cameraDistance = 4f * density; alpha = 0.7f }.clip(RoundedCornerShape(u)))
                }
                foto(Modifier.offset(u * 7, u * 8).size(u * 22).clip(RoundedCornerShape(u)))
            }
            EstiloRepro.GALERIA -> foto(Modifier.offset(u * 7, u * 9).size(u * 22))
            EstiloRepro.COLA -> {
                foto(Modifier.offset(u * 3, u * 6).size(u * 11).clip(RoundedCornerShape(u)))
                Raya(tinta, u * 16, u * 9, u * 15, u * 2)
                Raya(tinta.copy(alpha = 0.5f), u * 16, u * 13, u * 9, u * 1.5f)
                repeat(4) { i ->
                    Raya(tinta.copy(alpha = 0.4f), u * 3, u * (21 + i * 6), u * 4, u * 4)
                    Raya(tinta.copy(alpha = 0.7f), u * 9, u * (22 + i * 6), u * (20 - i % 2 * 5), u * 2)
                }
            }
        }
        val x = if (papel) u * 7 else u * 3
        if (r == EstiloRepro.PASILLO) {
            Raya(tinta, u * 9, u * 36, u * 18, u * 2)
            Raya(tinta.copy(alpha = 0.5f), u * 13, u * 40, u * 10, u * 1.5f)
        } else if (r != EstiloRepro.COLA) {
            Raya(tinta, x, u * 40, u * 18, u * 2)
            Raya(tinta.copy(alpha = 0.5f), x, u * 44, u * 11, u * 1.5f)
        }
        Raya(tinta.copy(alpha = 0.4f), x, u * 50, u * 36 - x * 2, u)
        listOf(9, 17, 25).forEach { c -> Raya(tinta, u * c, u * 55, u * 2, u * 3) }
    }
}

@Composable
private fun BoxScope.Raya(color: Color, x: Dp, y: Dp, ancho: Dp, alto: Dp) = Box(Modifier.offset(x, y).size(ancho, alto).background(color, RoundedCornerShape(alto / 2)))
