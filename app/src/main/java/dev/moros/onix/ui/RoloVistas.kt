package dev.moros.onix.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.DisposableEffect
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.data.TemaRolo
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.Dj
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.DJ
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.SoraLetra
import dev.moros.onix.theme.colorDe
import dev.moros.onix.theme.family
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableFloatStateOf

/*
 * Lo que se ve de Rolo, el DJ (beta): las 3 cartas que lo prenden (Inicio, Explorar, Biblioteca), lo que dice (arriba,
 * como notificación, con el texto que se llena palabra por palabra) y la hoja "Pídele algo". Su reproductor grande está
 * en ReproductorRolo.kt y el chico en MiniNuevo.kt. Colores en theme/EstiloDj.kt.
 */

/** El ícono de Rolo: 5 barritas de ecualizador (quieto; el que se mueve al hablar es [BarrasVoz]). */
@Composable
internal fun IconoRolo(lado: Dp, color: Color, grosor: Dp = 2.dp) {
    Canvas(Modifier.size(lado)) {
        val g = grosor.toPx()
        val altos = floatArrayOf(0.15f, 0.43f, 0.64f, 0.36f, 0.15f)
        val paso = size.width / 6f
        altos.forEachIndexed { i, a ->
            val x = paso * (i + 1)
            val medio = size.height / 2f
            val h = size.height * a
            drawLine(color, Offset(x, medio - h), Offset(x, medio + h), g, StrokeCap.Round)
        }
    }
}

/** Ritmos de las 5 barras (ms) y su desfase. */
private val RITMOS_VOZ = intArrayOf(900, 1150, 800, 1300, 1000)
private val DESFASES_VOZ = intArrayOf(200, 500, 100, 700, 350)

/**
 * Las barras de Rolo cuando habla: cada una sube y baja a su ritmo. [activo] = false las deja quietas en su forma (como
 * el ícono). [alturas] de cada barra; todas centradas.
 */
@Composable
internal fun BarrasVoz(alturas: List<Dp>, ancho: Dp, hueco: Dp, color: Color, activo: Boolean, modifier: Modifier = Modifier) {
    // En modo ligero cada barra se queda en su forma (escala 1), como el ícono.
    val escalas = alturas.indices.map { i ->
        val d = RITMOS_VOZ[i % RITMOS_VOZ.size]
        cicloInfinito(
            0.22f, 0.22f,
            infiniteRepeatable(
                keyframes<Float> {
                    durationMillis = d
                    0.22f at 0
                    0.85f at d * 18 / 100
                    0.4f at d * 36 / 100
                    1f at d * 55 / 100
                    0.3f at d * 75 / 100
                    0.22f at d
                },
                RepeatMode.Restart,
                StartOffset(DESFASES_VOZ[i % DESFASES_VOZ.size], StartOffsetType.FastForward),
            ),
            label = "barra$i",
            quieto = 1f,
        )
    }
    val fuerza by animateFloatAsState(if (activo) 1f else 0f, tween(400), label = "fuerzaVoz")
    val alto = alturas.maxOrNull() ?: 0.dp
    Canvas(modifier.size(width = ancho * alturas.size + hueco * (alturas.size - 1).coerceAtLeast(0), height = alto)) {
        val a = ancho.toPx()
        val h = hueco.toPx()
        alturas.forEachIndexed { i, dp ->
            val s = 1f + (escalas[i].value - 1f) * fuerza
            val largo = dp.toPx() * s
            drawRoundRect(
                color,
                topLeft = Offset(i * (a + h), (size.height - largo) / 2f),
                size = Size(a, largo),
                cornerRadius = CornerRadius(a / 2f),
            )
        }
    }
}

/** Lo que tarda en encenderse cada palabra (ms). */
private const val FUNDIDO_PALABRA = 350L

/**
 * El reloj de lo que dice [h]: ms desde que empezó. Avanza mientras se llena y se para al acabar (o si algo lo tapa). El
 * primer valor sale de la hora REAL (con la cuenta de la frase anterior o en 0, la frase nueva destellaba).
 */
@Composable
private fun relojHabla(h: Dj.Habla): Long {
    var t by remember(h) { mutableLongStateOf(System.currentTimeMillis() - h.cuando) }
    val tapado = LocalTapado.current
    LaunchedEffect(h, tapado) {
        val fin = h.alAcabar + FUNDIDO_PALABRA
        if (!tapado) aPasos(sigue = { t < fin }) { t = System.currentTimeMillis() - h.cuando }
    }
    return t
}

/** Qué tanto lleva dicho [h] (0..1), suave: para las rayitas de avance. */
@Composable
internal fun avanceHabla(h: Dj.Habla?): () -> Float {
    fun parte() = if (h == null) 0f else ((System.currentTimeMillis() - h.cuando).toFloat() / h.alAcabar.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val a = remember(h) { mutableFloatStateOf(parte()) }
    LaunchedEffect(h) { if (h != null) aPasos(sigue = { a.floatValue < 1f }) { a.floatValue = parte() } }
    return { a.floatValue }
}

/**
 * La frase de Rolo llenándose como letra: lo que ya dijo en [color] completo y lo que falta apagado
 * ([Dj] palabraApagada). Cada palabra se enciende suave cuando le toca (sin parpadeo).
 */
@Composable
internal fun FraseQueSeLlena(
    h: Dj.Habla,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
    alto: TextUnit = 1.45.em,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    // Cada palabra se enciende sola con el reloj (su propio fundido de 350 ms desde que le toca): sin cuentas ni
    // animaciones compartidas que se reinician, así nada parpadea aunque las palabras sean cortas.
    val t = relojHabla(h)
    val apagada = DJ.palabraApagada
    val texto = buildAnnotatedString {
        h.palabras.forEachIndexed { i, p ->
            val x = ((t - h.inicios[i]).toFloat() / FUNDIDO_PALABRA).coerceIn(0f, 1f)
            val a = apagada + (1f - apagada) * (1f - (1f - x) * (1f - x))
            withStyle(SpanStyle(color = color.copy(alpha = color.alpha * a))) { append(p) }
            if (i < h.palabras.lastIndex) append(' ')
        }
    }
    OnixText(
        texto, size = size, color = color, modifier = modifier, weight = weight, maxLines = maxLines,
        fontOverride = SoraLetra, alto = alto, letterSpacing = letterSpacing,
    )
}

/** El cuadro de Rolo en la mini barra (en vez de la portada mientras habla): el color del bloque con sus barras. */
@Composable
internal fun CuadroRolo(tema: TemaRolo?, lado: Dp, radio: Dp, activo: Boolean, modifier: Modifier = Modifier) {
    val c by animateColorAsState(DJ.colorDe(tema).color, tween(500), label = "cuadroRolo")
    Box(modifier.size(lado).clip(RoundedCornerShape(radio)).background(c), contentAlignment = Alignment.Center) {
        BarrasVoz(listOf(10.dp, 18.dp, 24.dp, 16.dp, 10.dp), 4.dp, 3.dp, DJ.tinta, activo)
    }
}

@Composable
private fun EtiquetaBeta() {
    OnixText(
        "BETA", size = 11.sp, color = DJ.sobreTinta, weight = FontWeight.ExtraBold, letterSpacing = 0.6.sp,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(DJ.tinta).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun BotonClaro(texto: String, modifier: Modifier = Modifier, alto: Dp = 48.dp, conPlay: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier.height(alto).clip(RoundedCornerShape(alto / 2)).background(DJ.tinta).clickableSinOnda(onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conPlay) {
            Icon(Icons.Filled.PlayArrow, null, tint = DJ.sobreTinta, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        OnixText(texto, size = if (alto >= 48.dp) 15.sp else 13.sp, color = DJ.sobreTinta, weight = FontWeight.ExtraBold, numerosFijos = false)
    }
}

@Composable
private fun BotonContorno(texto: String, modifier: Modifier = Modifier, alto: Dp = 48.dp, conMic: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier.height(alto).clip(RoundedCornerShape(alto / 2)).border(1.dp, DJ.bordeBoton, RoundedCornerShape(alto / 2))
            .clickableSinOnda(onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conMic) {
            Icon(IconosRepro.microfono, null, tint = DJ.tinta, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        OnixText(texto, size = if (alto >= 48.dp) 15.sp else 13.sp, color = DJ.tinta, weight = FontWeight.Bold, numerosFijos = false)
    }
}

/** Dos botones lado a lado o, si con la letra del celular en grande no cabe su nombre, uno abajo del otro. */
@Composable
private fun DosBotones(uno: @Composable (Modifier) -> Unit, otro: @Composable (Modifier) -> Unit) = BoxWithConstraints {
    if (maxWidth / LocalDensity.current.fontScale < 272.dp) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { uno(Modifier.fillMaxWidth()); otro(Modifier.fillMaxWidth()) }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { uno(Modifier.weight(1f)); otro(Modifier.weight(1f)) }
}

/** "Regresar a lo de antes": vuelve a lo que sonaba antes de tu pedido. [vidrio] = sobre la portada. */
@Composable
internal fun BotonRegresar(modifier: Modifier = Modifier, vidrio: Boolean = false, corto: Boolean = false) {
    val forma = RoundedCornerShape(20.dp)
    Row(
        modifier.height(40.dp).clip(forma)
            .then(if (vidrio) Modifier.background(DJ.vidrioChip) else Modifier)
            .border(1.dp, DJ.bordeBoton, forma)
            .clickableSinOnda { Dj.regresar() }
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(IconosRepro.regresar, null, tint = DJ.tinta, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        OnixText(if (corto) "Regresar" else "Regresar a lo de antes", size = 13.sp, color = DJ.tinta, weight = FontWeight.Bold, numerosFijos = false)
    }
}

/** Prende a Rolo y avisa si el reproductor aún no está listo. */
@Composable
private fun rememberPrender(fuente: Dj.Fuente): () -> Unit {
    val context = LocalContext.current
    return remember(fuente) {
        {
            if (!Dj.prender(fuente)) Toast.makeText(context, "Un momento, el reproductor aún no está listo", Toast.LENGTH_SHORT).show()
        }
    }
}

/** Abre "Pídele algo" (si Rolo está apagado, tu pedido lo prende desde aquí). */
internal fun abrirPedirARolo(fuente: Dj.Fuente) {
    if (!Dj.activo) Dj.fuente = fuente
    Dj.pedirAbierto = true
}

/** Lo que dice Rolo en la carta de Explorar (de muestra, se llena y vuelve a empezar). */
private val MUESTRA_EXPLORAR = Dj.Habla(
    "Vamos con esas que tienes guardadas y casi nunca pones.", null, TemaRolo.NUEVAS, cuando = 0L,
)

/** Las tarjetas usan las fuentes del DJ aunque Inicio y Explorar sustituyan las del tema por Inter. */
@Composable
private fun ConLetraDeRolo(content: @Composable () -> Unit) {
    val actual = Onix.current
    val tema = remember(actual) {
        val tipo = actual.source.type
        actual.copy(titleFont = tipo.titleFont.family(), bodyFont = tipo.bodyFont.family())
    }
    ConTema(tema, content)
}

/**
 * Carta de Explorar, con la cara de Rolo (no la foto del momento): su luz roja de "Fuera de tu radar", sus barras y una
 * frase que se llena como cuando habla.
 */
@Composable
internal fun CartaRoloExplorar(modifier: Modifier = Modifier) = ConLetraDeRolo {
    val prender = rememberPrender(Dj.Fuente.EXPLORAR)
    val c = DJ.colorDe(TemaRolo.NUEVAS)
    val respira by cicloInfinito(0.75f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), "respira", quieto = 1f)
    // La muestra se vuelve a decir cada 9 s.
    val muestra by produceState(MUESTRA_EXPLORAR.copy(cuando = System.currentTimeMillis())) {
        while (true) {
            delay(9_000)
            value = MUESTRA_EXPLORAR.copy(cuando = System.currentTimeMillis())
        }
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(DJ.fondoRolo)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(c.color.copy(alpha = DJ.luzHabla * respira), c.color.copy(alpha = 0f)),
                        center = Offset(size.width * 0.85f, 0f),
                        radius = size.width * 0.9f,
                    ),
                )
            }
            .border(1.dp, DJ.borde, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BarrasVoz(listOf(12.dp, 24.dp, 32.dp, 20.dp, 12.dp), 4.dp, 4.dp, c.tinta, activo = true)
            Spacer(Modifier.width(10.dp))
            OnixText("${Dj.NOMBRE.uppercase()} · TU DJ", size = 12.sp, color = c.tinta, weight = FontWeight.ExtraBold, letterSpacing = 0.7.sp)
            Spacer(Modifier.weight(1f))
            EtiquetaBeta()
        }
        OnixText("Redescubre tu música", size = 23.sp, color = DJ.tinta, weight = FontWeight.ExtraBold,
            align = TextAlign.Start, maxLines = 2, numerosFijos = false)
        if (Dj.activo) {
            OnixText("Sonando: ${Dj.bloqueSonando ?: "…"}", size = 15.sp, color = DJ.texto, weight = FontWeight.SemiBold, align = TextAlign.Start,
                numerosFijos = false)
            DosBotones(
                { BotonClaro("Pídele algo", it) { abrirPedirARolo(Dj.Fuente.EXPLORAR) } },
                { BotonContorno("Apagar DJ", it) { Dj.apagar() } },
            )
        } else {
            FraseQueSeLlena(muestra, 15.sp, DJ.tinta, weight = FontWeight.SemiBold, alto = 1.35.em, maxLines = 3)
            DosBotones(
                { BotonClaro(if (Dj.preparando) "Preparando…" else "Prender DJ", it, conPlay = !Dj.preparando, onClick = prender) },
                { BotonContorno("Pídele algo", it, conMic = true) { abrirPedirARolo(Dj.Fuente.EXPLORAR) } },
            )
        }
    }
}

/**
 * Rolo como botón en el encabezado de la Biblioteca: píldora de 40 con sus barras y su nombre. Apagado = gris con las
 * barras quietas; prendido = blanca con las barras moviéndose. Tocar lo prende o, si ya suena, abre "Pídele algo".
 */
@Composable
internal fun BotonRoloBib(modifier: Modifier = Modifier) {
    val o = Onix.current
    val p = o.palette
    val prender = rememberPrender(Dj.Fuente.BIBLIOTECA)
    val prendido = Dj.activo && Dj.fuente == Dj.Fuente.BIBLIOTECA
    val accion = if (prendido) ({ abrirPedirARolo(Dj.Fuente.BIBLIOTECA) }) else prender
    val fondo by androidx.compose.animation.animateColorAsState(if (prendido) Color.White else p.surface, tween(300), label = "rolo")
    val tinta by androidx.compose.animation.animateColorAsState(if (prendido) Color(0xFF0A0A0A) else p.textPrimary, tween(300), label = "tinta")
    Row(
        modifier.height(40.dp).tocableHundido(accion, hundir = 0.94f).clip(RoundedCornerShape(20.dp)).background(fondo)
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarrasVoz(listOf(6.dp, 12.dp, 16.dp, 10.dp), 2.dp, 2.dp, tinta, activo = prendido || Dj.preparando)
        Spacer(Modifier.width(8.dp))
        OnixText(Dj.NOMBRE, size = 15.sp, color = tinta, weight = FontWeight.Bold, numerosFijos = false)
    }
}

@Composable
private fun Numero(n: String, que: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(DJ.hueco).padding(12.dp)) {
        OnixText(n, size = 22.sp, color = DJ.tinta, weight = FontWeight.ExtraBold, align = TextAlign.Start, numerosFijos = false)
        OnixText(que, size = 12.sp, color = DJ.tenue, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
    }
}

/**
 * Con el reproductor cerrado, lo que dice Rolo sale arriba como notificación: el círculo del color
 * del bloque con sus barras, "Rolo · bloque", callar, y la frase llenándose palabra por palabra. Tocarla abre su
 * reproductor; se va sola cuando termina de hablar.
 */
@Composable
internal fun AvisoRolo(visible: Boolean, onAbrir: () -> Unit, modifier: Modifier = Modifier) {
    val habla = Dj.habla
    var ultimo by remember { mutableStateOf(habla) }
    if (habla != null) ultimo = habla
    AnimatedVisibility(
        visible && habla != null, modifier,
        enter = fadeIn(tween(400)) + slideInVertically(tween(500)) { -it / 3 },
        exit = fadeOut(tween(400)) + slideOutVertically(tween(500)) { -it / 3 },
    ) {
        val h = ultimo ?: return@AnimatedVisibility
        val c = DJ.colorDe(h.tema)
        val forma = RoundedCornerShape(16.dp)
        Column(
            Modifier.padding(horizontal = 8.dp).fillMaxWidth().shadow(16.dp, forma).clip(forma).background(DJ.hoja)
                .border(1.dp, DJ.bordeVidrio, forma).clickableSinOnda(onAbrir)
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(c.color), contentAlignment = Alignment.Center) {
                    BarrasVoz(listOf(8.dp, 14.dp, 18.dp, 12.dp, 8.dp), 3.dp, 2.dp, DJ.tinta, activo = habla != null)
                }
                Spacer(Modifier.width(8.dp))
                OnixText(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(Dj.NOMBRE) }
                        h.bloque?.let { withStyle(SpanStyle(color = DJ.tenue, fontWeight = FontWeight.SemiBold)) { append(" · $it") } }
                    },
                    size = 13.sp, color = DJ.tinta, maxLines = 1, modifier = Modifier.weight(1f),
                )
                if (Dj.puedeRegresar) BotonRegresar(corto = true)
                Box(Modifier.size(40.dp).clickableSinOnda { Dj.callar() }, contentAlignment = Alignment.Center) {
                    Icon(IconosRepro.callado, "Callar a ${Dj.NOMBRE}", tint = DJ.tinta, modifier = Modifier.size(24.dp))
                }
            }
            FraseQueSeLlena(h, 15.sp, DJ.tinta, Modifier.padding(start = 40.dp, end = 8.dp), maxLines = 5)
        }
    }
}

private val IDEAS_ROLO = listOf("Estoy en el gym", "Para manejar de noche", "Algo triste", "Puro corrido", "Sorpréndeme", "Mis favoritas", "De las de antes")

/**
 * La hoja "Pídele algo a Rolo": charla, ideas y barra para escribir o hablar. Mientras arma lo que pediste enseña en
 * qué va (sigue sonando lo de antes); en cuanto termina lo pone, se cierra y Rolo lo dice. "Regresar a lo de antes"
 * vuelve a lo que sonaba.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PedirleARolo(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var texto by remember { mutableStateOf("") }
    val disponible = remember(context) {
        Build.VERSION.SDK_INT >= 31 && runCatching {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        }.getOrDefault(false)
    }
    var micro by remember { mutableStateOf<SpeechRecognizer?>(null) }
    fun detener() {
        val anterior = micro ?: return
        micro = null
        runCatching { anterior.cancel() }
        runCatching { anterior.destroy() }
    }
    DisposableEffect(context) { onDispose { detener() } }
    fun mandar(t: String) {
        if (t.isBlank() || Dj.pensando) return
        detener()
        Dj.pedir(t)
        texto = ""
    }
    fun fallo() {
        detener()
        Toast.makeText(context, "No pude dictar sin conexión. Escribe tu pedido o instala el idioma español.", Toast.LENGTH_LONG).show()
    }
    fun escuchar() {
        if (!disponible || Build.VERSION.SDK_INT < 31 || Dj.pensando || micro != null) return
        runCatching {
            val voz = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            micro = voz
            voz.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onError(error: Int) { if (micro === voz) fallo() }
                override fun onResults(results: Bundle?) {
                    if (micro !== voz) return
                    val frase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (frase.isNullOrBlank()) fallo() else mandar(frase)
                }
            })
            voz.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true))
        }.onFailure { fallo() }
    }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) escuchar()
        else Toast.makeText(context, "Puedes escribir el pedido sin dar permiso al micrófono.", Toast.LENGTH_SHORT).show()
    }
    fun hablarle() {
        if (micro != null) detener()
        else if (disponible && !Dj.pensando) permiso.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(micro) {
        if (micro != null) {
            delay(15_000)
            detener()
        }
    }
    val lista = rememberLazyListState()
    LaunchedEffect(Dj.charla.size, Dj.pensando) {
        val n = Dj.charla.size + (if (Dj.pensando) 1 else 0)
        if (n > 0) lista.animateScrollToItem(n - 1)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DJ.hoja,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(DJ.bordeIdea)) },
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                OnixText("Pídele algo a ${Dj.NOMBRE}", size = 20.sp, color = DJ.tinta, weight = FontWeight.ExtraBold, align = TextAlign.Start,
                    numerosFijos = false, modifier = Modifier.weight(1f))
                EtiquetaBeta()
            }
            if (Dj.puedeRegresar) {
                BotonRegresar(Modifier.padding(bottom = 16.dp))
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = lista, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (Dj.charla.isEmpty()) {
                    item("vacio") {
                        BurbujaRolo("Pídeme una canción por título y artista o dime qué estás haciendo. Prueba con “Pon mis favoritas”.")
                    }
                }
                itemsIndexed(Dj.charla, key = { i, _ -> "m$i" }) { _, m ->
                    if (m.deRolo) BurbujaRolo(m.texto) else BurbujaTuya(m.texto)
                }
                if (Dj.pensando) item("pensando") { Pensando(Dj.paso ?: "Déjame ver…") }
            }
            Spacer(Modifier.height(12.dp))
            OnixText("IDEAS", size = 12.sp, color = DJ.tenue, weight = FontWeight.Bold, letterSpacing = 0.5.sp, align = TextAlign.Start)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IDEAS_ROLO.forEach { idea ->
                    OnixText(idea, size = 13.sp, color = DJ.texto, weight = FontWeight.SemiBold, numerosFijos = false,
                        modifier = Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(DJ.idea)
                            .border(1.dp, DJ.bordeIdea, RoundedCornerShape(18.dp)).clickableSinOnda { mandar(idea) }
                            .padding(horizontal = 16.dp, vertical = 9.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(DJ.circulo).padding(start = 20.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (texto.isEmpty()) OnixText(if (micro != null) "Te escucho…" else if (disponible) "Escríbele o háblale…" else "Escríbele…", size = 15.sp, color = DJ.tenue, weight = FontWeight.SemiBold, numerosFijos = false)
                    BasicTextField(
                        texto, { detener(); texto = it }, singleLine = true,
                        textStyle = TextStyle(color = DJ.tinta, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = Onix.current.bodyFont),
                        cursorBrush = SolidColor(DJ.tinta),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { mandar(texto) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (disponible || texto.isNotBlank()) Box(
                    Modifier.size(44.dp).clip(CircleShape).background(DJ.tinta).clickableSinOnda { if (texto.isBlank()) hablarle() else mandar(texto) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (texto.isBlank()) Icon(IconosRepro.microfono, if (micro != null) "Cancelar dictado" else "Hablarle", tint = DJ.sobreTinta, modifier = Modifier.size(22.dp))
                    else Icon(Icons.AutoMirrored.Filled.Send, "Mandar", tint = DJ.sobreTinta, modifier = Modifier.size(20.dp))
                }
            }
            OnixText(if (micro != null) "Escuchando… Toca el micrófono para cancelar." else "Solo busca entre canciones de este teléfono.",
                size = 12.sp, color = DJ.tenue, align = TextAlign.Center,
                numerosFijos = false, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Mientras arma tu pedido: sus barras moviéndose y el paso en que va (cambia con un desvanecido). */
@Composable
private fun Pensando(paso: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(DJ.circulo), contentAlignment = Alignment.Center) {
            BarrasVoz(listOf(8.dp, 14.dp, 18.dp, 12.dp, 8.dp), 3.dp, 2.dp, DJ.tinta, activo = true)
        }
        Spacer(Modifier.width(12.dp))
        AnimatedContent(paso, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) }, label = "paso") { t ->
            OnixText(t, size = 15.sp, color = DJ.suave, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false,
                fontOverride = SoraLetra)
        }
    }
}

@Composable
private fun BurbujaTuya(texto: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        OnixText(texto, size = 15.sp, color = DJ.sobreTinta, weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 6, numerosFijos = false,
            modifier = Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)).background(DJ.tinta)
                .padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

@Composable
private fun BurbujaRolo(texto: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(DJ.circulo), contentAlignment = Alignment.Center) { IconoRolo(18.dp, DJ.tinta) }
        Spacer(Modifier.width(8.dp))
        OnixText(texto, size = 15.sp, color = DJ.texto, align = TextAlign.Start, maxLines = 8,
            fontOverride = SoraLetra, numerosFijos = false,
            modifier = Modifier.widthIn(max = 288.dp).clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)).background(DJ.circulo)
                .padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

/** Lo que hace tocar a Rolo en el Inicio: prenderlo o, si ya suena, pedirle algo. */
@Composable
internal fun rememberTocarARolo(): () -> Unit {
    val prender = rememberPrender(Dj.Fuente.INICIO)
    return remember(prender) { { if (Dj.activo) abrirPedirARolo(Dj.Fuente.INICIO) else prender() } }
}

/** Lo que dice en el Inicio: lo que va a poner con tus artistas o, prendido, lo que suena. */
internal fun fraseDeRolo(nombres: List<String>): String = when {
    Dj.activo -> Dj.bloqueSonando?.let { "Ahorita suena «$it». Pídeme lo que quieras." } ?: "Estoy armando lo que sigue. Pídeme lo que quieras."
    Dj.preparando -> "Preparando tu primer bloque…"
    nombres.size >= 3 -> "Hoy te sueno a ${nombres[0]} y ${nombres[1]}, con algo de ${nombres[2]} en medio."
    nombres.size == 2 -> "Hoy te sueno a ${nombres[0]} y ${nombres[1]}, y lo que va con ellos."
    nombres.size == 1 -> "Hoy te sueno a ${nombres[0]} y a lo que se le parece."
    else -> "Pongo tu música y hablo entre canciones."
}

/**
 * Rolo en el Inicio: carta en blanco y negro con lo que va a poner dicho como frase ("Hoy te sueno a…"), las caras de
 * tus artistas encimadas y un play blanco. Prendido, la frase dice lo que suena y el botón es para pedirle algo.
 */
@Composable
internal fun CartaRoloNueva(artistas: List<Pair<String, Song?>>, modifier: Modifier = Modifier, forma: RoundedCornerShape = RoundedCornerShape(20.dp)) = ConLetraDeRolo {
    val tocar = rememberTocarARolo()
    val prendido = Dj.activo
    val tinta = Color(0xFFF2F2F2)
    val tenue = Color(0xFF9B9B9B)
    val frase = fraseDeRolo(artistas.map { it.first })
    Column(
        modifier.fillMaxWidth().clip(forma).background(Color(0xFF0F0F0F)).border(1.dp, Color(0xFF2A2A2A), forma)
            .tocableHundido(tocar, 0.98f).padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BarrasVoz(listOf(8.dp, 16.dp, 20.dp, 12.dp), 3.dp, 3.dp, tinta, activo = prendido || Dj.preparando)
            Spacer(Modifier.width(12.dp))
            OnixText(Dj.NOMBRE, size = 15.sp, color = tinta, weight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.border(1.dp, tinta.copy(alpha = 0.28f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                OnixText("BETA", size = 10.sp, color = tenue, weight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        OnixText("“$frase”", size = 19.sp, color = tinta, weight = FontWeight.SemiBold, letterSpacing = (-0.3).sp,
            align = TextAlign.Start, maxLines = 4, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (artistas.isNotEmpty()) {
                Box(Modifier.width((32 + 24 * (artistas.size.coerceAtMost(3) - 1)).dp).height(32.dp)) {
                    artistas.take(3).forEachIndexed { i, (nombre, cancion) ->
                        CaraArtista(nombre, cancion, Modifier.offset(x = (24 * i).dp).size(32.dp).border(2.dp, Color(0xFF0F0F0F), CircleShape))
                    }
                }
                Spacer(Modifier.width(12.dp))
            }
            OnixText(if (prendido) "Rolo está sonando" else "Mezcla tu música · habla entre canciones", size = 13.sp, color = tenue,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(Color.White)
                    .tocableHundido(tocar, 0.9f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (prendido) IconosRepro.microfono else IconosRepro.play, if (prendido) "Pídele algo" else "Prender a Rolo",
                    tint = Color(0xFF0A0A0A), modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** La cara de un artista en círculo: su foto de internet o, sin ella, la portada de una canción suya. */
@Composable
internal fun CaraArtista(nombre: String, cancion: Song?, modifier: Modifier, forma: androidx.compose.ui.graphics.Shape = CircleShape) {
    val foto = dev.moros.onix.data.rememberImagenRemota(dev.moros.onix.grimorio.rememberFotoDelArtista(nombre))
    Box(modifier.clip(forma).background(Color(0xFF2A2A2A))) {
        when {
            foto != null -> ImagenSuave(foto, Modifier.fillMaxSize())
            cancion != null -> ArtFill(cancion, round = forma == CircleShape, lado = 64.dp)
        }
    }
}
