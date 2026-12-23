package dev.moros.onix.grimorio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.IconosRepro
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.tocableHundido
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val T = TintasGrimorio

/** El truco escondido: mantener presionado 3 s = vista previa de "Tu año en Foster". */
@Composable
internal fun Modifier.secreto(onSecreto: () -> Unit): Modifier {
    val haptico = LocalHapticFeedback.current
    return this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            // Solo cuenta si el dedo SIGUE puesto 3 s: si lo sueltas o empiezas a deslizar la página (se cancela), no.
            var sigueApretado = true
            withTimeoutOrNull(3000L) { waitForUpOrCancellation(); sigueApretado = false }
            if (sigueApretado) {
                haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                onSecreto()
            }
        }
    }
}

/** El encabezado de las pantallas que se deslizan por debajo de él: al bajar, se oscurece para que no se encime. */
@Composable
internal fun EncabezadoFlotante(titulo: String, lista: LazyListState, onBack: () -> Unit, derecha: @Composable () -> Unit = { Spacer(Modifier.size(48.dp)) }) {
    val bajo by remember(lista) { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 200 } }
    val sombra by animateFloatAsState(if (bajo) 1f else 0f, tween(220), label = "encabezado")
    Encabezado(
        titulo, onBack,
        Modifier.drawBehind {
            drawRect(Brush.verticalGradient(0f to T.noche.copy(alpha = sombra), 0.7f to T.noche.copy(alpha = sombra), 1f to Color.Transparent, endY = size.height + 16.dp.toPx()), size = Size(size.width, size.height + 16.dp.toPx()))
        }.windowInsetsPadding(WindowInsets.statusBars),
        derecha,
    )
}

/** La página de un día: el aro se acercó y ahora cada tramo es una canción. */
@Composable
internal fun PaginaDelDia(
    p: PaginaGrimorio,
    porId: Map<Long, Song>,
    onBack: () -> Unit,
    /** El ⋮: guardar, descargar y de dónde salieron sus canciones. */
    onOpciones: () -> Unit,
    /** La canción que está puesta, si [estaSonando] es de esta página, y [reproduciendo] si suena ahorita (no en pausa). */
    sonando: Song?,
    estaSonando: Boolean,
    reproduciendo: Boolean,
    onPlay: () -> Unit,
    onSecreto: () -> Unit,
) {
    val artista = remember(p.fecha) { artistaDelDia(p) }
    val pares = remember(p, porId) { Grimorio.resolver(p, porId) }
    val minutos = p.duracionS / 60
    val lista = rememberLazyListState()
    val oidas = remember(pares, p.escuchadas) { pares.map { it.first.clave in p.escuchadas } }
    // Al frente del aro va la que suena; si no suena esta página, la última que oíste.
    val alFrente = pares.indexOfFirst { estaSonando && it.second.id == sonando?.id }.takeIf { it >= 0 } ?: oidas.lastIndexOf(true).coerceAtLeast(0)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = lista) {
            item(key = "aro") {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    AroDeCanciones(oidas, alFrente, Modifier.fillMaxWidth().height(maxWidth * (348f / 360f))) { m ->
                        Grabado(rememberGrabado(artista, p.dia), T.hueso, artista, m, alto = -0.76f)
                    }
                }
            }
            item(key = "titulo") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).secreto(onSecreto)) {
                        TituloAntiguo(artista ?: "Página ${p.numero}", Modifier.fillMaxWidth(), TextAlign.Start)
                        Spacer(Modifier.height(4.dp))
                        OnixText(
                            "Página ${p.numero} · ${pares.size} canciones · ${if (minutos >= 60) "${minutos / 60} h ${minutos % 60} min" else "$minutos min"}",
                            size = 14.sp, color = T.sepia, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    val pausa = estaSonando && reproduciendo
                    Box(Modifier.size(56.dp).tocableHundido(onPlay, 0.85f), contentAlignment = Alignment.Center) {
                        Icon(if (pausa) IconosRepro.pausa else IconosRepro.play, if (pausa) "Pausa" else "Escuchar la página", tint = T.hueso, modifier = Modifier.size(40.dp))
                    }
                }
            }
            pares.forEachIndexed { i, (e, s) -> item(key = "c$i") { Verso(i, e, s, oidas[i]) } }
            item(key = "fin") { Spacer(Modifier.height(16.dp)) }
        }
        EncabezadoFlotante("", lista, onBack) { BotonDeOpciones(onOpciones) }
    }
}

@Composable
internal fun BotonDeOpciones(onClick: () -> Unit) {
    Box(Modifier.size(48.dp).tocableHundido(onClick, 0.85f), contentAlignment = Alignment.Center) {
        Icon(IconosRepro.menu, "Más de la página", tint = T.hueso, modifier = Modifier.size(24.dp))
    }
}

/**
 * El aro de cerca: solo se ve su parte de abajo, con el grabado del artista dentro. Un tramo por canción (rojo = ya sonó) y
 * su número; gira para que [alFrente] quede abajo, en medio.
 */
@Composable
private fun AroDeCanciones(oidas: List<Boolean>, alFrente: Int, modifier: Modifier, grabado: @Composable (Modifier) -> Unit) {
    val giro by animateFloatAsState(alFrente.toFloat(), spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessVeryLow), label = "aro")
    val medidor = rememberTextMeasurer(0)
    Box(modifier.clipToBounds()) {
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val u = size.width / 360f
                val disco = Path().apply { addOval(Rect(Offset(180 * u, 70 * u), 230 * u)) }
                onDrawWithContent { clipPath(disco) { drawRect(T.noche); this@onDrawWithContent.drawContent() } }
            },
        ) { grabado(Modifier.fillMaxWidth().aspectRatio(1.2f)) }
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val u = size.width / 360f
                val c = Offset(180 * u, 70 * u)
                val estilo = TextStyle(fontFamily = ImFellEnglish, fontSize = (16.4f * u).toSp())
                val romanos = oidas.indices.map { medidor.measure(romano(it + 1), estilo) }
                val techo = Brush.verticalGradient(listOf(T.noche.copy(alpha = 0.85f), Color.Transparent), endY = 104 * u)
                onDrawBehind {
                    drawRect(techo, size = Size(size.width, 104 * u))
                    fun aro(r: Float, color: Color, grosor: Float) = drawCircle(color, r * u, c, style = Stroke(grosor * u))
                    aro(230.5f, T.hueso.copy(alpha = 0.4f), 1f)
                    aro(234.5f, T.noche, 7f)
                    aro(238.5f, T.cera, 1f)
                    aro(262f, T.hueso.copy(alpha = 0.5f), 1f)
                    val paso = 360f / oidas.size.coerceAtLeast(1)
                    oidas.forEachIndexed { i, ya ->
                        // Grados desde abajo; las que siguen van hacia la derecha, como se lee.
                        val a = porLoCorto((i - giro) * paso)
                        // Lo que queda fuera de la pantalla ni se dibuja: el aro mide casi el doble que ella.
                        if (a !in -75f..75f) return@forEachIndexed
                        val rad = a * PI.toFloat() / 180f
                        val hueco = minOf(1.6f, paso * 0.15f)
                        if (ya) drawArc(
                            T.vivo, 90f - a - paso / 2 + hueco / 2, paso - hueco, false, Offset(c.x - 262 * u, c.y - 262 * u), Size(524 * u, 524 * u),
                            style = Stroke(3.6f * u),
                        )
                        val r = romanos[i]
                        val en = Offset(c.x + 250 * u * sin(rad), c.y + 250 * u * cos(rad))
                        drawText(r, if (ya) T.hueso else T.apagada, Offset(en.x - r.size.width / 2f, en.y - r.size.height / 2f))
                    }
                }
            },
        )
    }
}

/** Un renglón de la página. La que aún no suena va tachada con tinta y con su lacre: se revela al escucharla. */
@Composable
private fun Verso(i: Int, e: EntradaGrimorio, s: Song, revelada: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText(romano(i + 1), size = 18.sp, color = T.vivo, fontOverride = ImFellEnglish, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.width(48.dp))
        if (revelada) {
            Column(Modifier.weight(1f)) {
                OnixText(s.title, size = 21.sp, color = T.hueso, fontOverride = ImFellEnglish, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                OnixText(Grimorio.sinRepetidos(s.artist), size = 13.sp, color = T.sepia, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
            val segundos = if (e.duracion > 0) e.duracion.toLong() else s.durationMs / 1000
            if (segundos > 0) {
                Spacer(Modifier.width(16.dp))
                OnixText("${segundos / 60}:${(segundos % 60).toString().padStart(2, '0')}", size = 13.sp, color = T.sepia)
            }
        } else {
            Column(Modifier.weight(1f)) {
                Tachon((120 + i * 29 % 60).dp, 10.dp, 0.26f, i)
                Spacer(Modifier.height(8.dp))
                Tachon(72.dp, 6.dp, 0.2f, i + 4)
            }
            Lacre(Modifier.size(28.dp), forma = i)
        }
    }
}

/** El ⋮ de la página: guardar en la biblioteca, descargar el día y de dónde salieron sus canciones. */
@Composable
internal fun MenuDeLaPagina(p: PaginaGrimorio, g: GuardadoDePaginas, onCerrar: () -> Unit) {
    val enBiblioteca = g.enBiblioteca(p.fecha)
    val avance = g.avanceDia(p.fecha)
    val guardado = g.diaGuardado(p)
    BackHandler(onBack = onCerrar)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickableSinOnda(onCerrar)) {
        Column(
            Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 56.dp, end = 8.dp)
                .width(264.dp).clip(RoundedCornerShape(16.dp)).background(T.penumbra).background(T.hueso.copy(alpha = 0.06f))
                .padding(vertical = 8.dp).clickableSinOnda {},
        ) {
            OpcionMenu(if (enBiblioteca) "En tu biblioteca (tocar la quita)" else "Agregar a tu biblioteca") { g.alternarBiblioteca(p) }
            OpcionMenu(
                when {
                    avance != null -> "Descargando · ${(avance * 100).toInt()} % (tocar detiene)"
                    guardado && enBiblioteca -> "Día descargado"
                    else -> "Descargar el día"
                },
            ) { if (avance != null) g.detenerDia(p.fecha) else g.guardarDia(p) }
            val gusto = p.entradas.count { it.tipo == "gusto" }
            val tuyas = p.entradas.count { it.tipo == "descarga" }
            val nuevas = p.entradas.count { it.tipo == "nueva" }
            val desglose = listOfNotNull(
                "$gusto de lo que te gusta".takeIf { gusto > 0 }, "$tuyas tuyas".takeIf { tuyas > 0 }, "$nuevas por descubrir".takeIf { nuevas > 0 },
            )
            if (desglose.isNotEmpty()) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(T.hueso.copy(alpha = 0.12f)))
                OnixText(
                    desglose.joinToString("\n"), size = 13.sp, color = T.sepia, align = TextAlign.Start, maxLines = 3,
                    numerosFijos = false, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun OpcionMenu(texto: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp).tocableHundido(onClick, 0.97f).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        OnixText(texto, size = 15.sp, color = T.hueso, align = TextAlign.Start, numerosFijos = false)
    }
}

/**
 * Guardar una página: "Agregar a tu biblioteca" = playlist que NO se edita (solo se agrega o se quita);
 * "Descargar el día" = lo mismo y además baja sus canciones de internet, para escucharla sin conexión aquí o en tu biblioteca.
 */
class GuardadoDePaginas(
    val enBiblioteca: (fecha: String) -> Boolean,
    /** Ya no le falta ninguna canción por bajar. */
    val diaGuardado: (PaginaGrimorio) -> Boolean,
    /** Avance de la bajada del día (null = no se está bajando). */
    val avanceDia: (fecha: String) -> Float?,
    val alternarBiblioteca: (PaginaGrimorio) -> Unit,
    val guardarDia: (PaginaGrimorio) -> Unit,
    val detenerDia: (fecha: String) -> Unit,
)
