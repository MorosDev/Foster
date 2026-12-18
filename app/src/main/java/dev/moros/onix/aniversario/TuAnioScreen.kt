package dev.moros.onix.aniversario

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.grimorio.rememberFotoDelArtista
import dev.moros.onix.theme.Gotica
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.tocableHundido
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private val TEXTO = Color(0xFFDEDEDE)
private val TENUE = Color(0xFF8A8A8A)
private val VINO = Color(0xFF7A1E24)
private val ROJO = Color(0xFFB3202A)
private const val PANTALLAS = 11

/**
 * "Tu año en Foster" a pantalla completa. Empieza con el SOBRE sellado (la música no suena
 * hasta abrirlo), luego se avanza tocando. Cada pantalla tiene su dibujo de fondo, su animación y su canción.
 * [onGuardarPlaylist] guarda "Tu año en una playlist"; [onCerrar] al terminar o con la ✕.
 */
@Composable
fun TuAnioScreen(datos: DatosDelAnio, onGuardarPlaylist: () -> Unit, onCerrar: () -> Unit) {
    val context = LocalContext.current
    var paso by remember { mutableIntStateOf(0) }
    var guardada by remember { mutableStateOf(false) }
    val respaldo = remember(datos) { datos.top.firstNotNullOfOrNull { it.song?.takeIf { s -> s.id > 0 } } ?: datos.paraPlaylist.firstOrNull { it.id > 0 } }
    val musica = remember { MusicaDelAnio(context, respaldo) }
    DisposableEffect(Unit) { onDispose { musica.terminar() } }
    val cancionDe: (Int) -> CancionDelAnio? = { i ->
        when (i) {
            0 -> null
            1 -> datos.primera
            2, 3, 4, 10 -> datos.top.firstOrNull()
            5 -> datos.artistas.firstOrNull()?.cancion
            6 -> datos.cancionDeLaHora
            7 -> datos.nuevaTop
            8 -> datos.cancionGrimorio
            else -> datos.top.getOrNull(1) ?: datos.top.firstOrNull()
        }
    }
    LaunchedEffect(paso) { if (paso > 0) musica.tocar(cancionDe(paso)?.song) }
    BackHandler(onBack = onCerrar)

    Box(
        Modifier.fillMaxSize().background(Color(0xFF050404))
            .clickableSinOnda { if (paso < PANTALLAS - 1) paso++ },
    ) {
        FondoOnix()
        AnimatedContent(paso, transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(400)) }, label = "dibujo") { i ->
            Dibujo(i, Modifier.fillMaxSize().graphicsLayer { alpha = 0.16f })
        }
        AnimatedContent(paso, transitionSpec = { fadeIn(tween(1)) togetherWith fadeOut(tween(350)) }, label = "pantalla") { i ->
            Tinta(Modifier.fillMaxSize()) {
                when (i) {
                    0 -> Sobre(datos)
                    1 -> Mensaje(datos)
                    2 -> Horas(datos)
                    3 -> CancionDelAnioPantalla(datos)
                    4 -> TopCinco(datos)
                    5 -> Burbujas(datos)
                    6 -> TuHora(datos)
                    7 -> Descubriste(datos)
                    8 -> TuGrimorio(datos)
                    9 -> MesPorMes(datos)
                    else -> Playlist(datos, guardada) { guardada = true; onGuardarPlaylist() }
                }
            }
        }
        // Arriba: avance tipo historias y la ✕.
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(PANTALLAS) { i ->
                    Box(Modifier.weight(1f).height(2.dp).clip(RoundedCornerShape(1.dp)).background(TEXTO.copy(alpha = 0.18f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(if (i < paso) 1f else if (i == paso) 0.5f else 0f).background(TEXTO))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                OnixText("TU AÑO EN FOSTER", size = 11.sp, color = TENUE, letterSpacing = 5.sp, align = TextAlign.Start, modifier = Modifier.weight(1f))
                Box(Modifier.size(44.dp).tocableHundido(onCerrar, 0.85f), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Cerrar", tint = Color(0xFFBDBDBD), modifier = Modifier.size(20.dp))
                }
            }
        }
        if (paso > 0) Sonando(cancionDe(paso) ?: datos.top.firstOrNull(), Modifier.align(Alignment.BottomCenter))
    }
}

// ───────────────────────── Piezas comunes ─────────────────────────

/** El fondo propio de Foster: dos resplandores (vino y violeta) que se mueven despacio y surcos de disco que giran. */
@Composable
private fun FondoOnix() {
    val t = rememberInfiniteTransition(label = "fondo")
    val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val giro by t.animateFloat(0f, 360f, infiniteRepeatable(tween(60000, easing = LinearEasing)), label = "giro")
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width / 390f
        drawCircle(Brush.radialGradient(listOf(VINO.copy(alpha = 0.55f), Color.Transparent), Offset((130 + 30 * a) * u, (290 - 40 * a) * u), 210 * u), 210 * u, Offset((130 + 30 * a) * u, (290 - 40 * a) * u))
        val v = Offset((310 - 40 * a) * u, size.height - (290 - 30 * a) * u)
        drawCircle(Brush.radialGradient(listOf(Color(0x5946285A), Color.Transparent), v, 230 * u), 230 * u, v)
        rotate(giro, Offset(size.width / 2, size.height * 0.73f)) {
            var r = 30f * u
            while (r < 450 * u) {
                drawCircle(Color.White.copy(alpha = 0.025f), r, Offset(size.width / 2, size.height * 0.73f), style = Stroke(u))
                r += 10 * u
            }
        }
    }
}

/** Cambio de pantalla como tinta que se extiende desde el centro. */
@Composable
private fun Tinta(modifier: Modifier, contenido: @Composable BoxScope.() -> Unit) {
    val r = remember { Animatable(0f) }
    LaunchedEffect(Unit) { r.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Box(
        modifier.drawWithContent {
            val c = Offset(size.width / 2, size.height * 0.55f)
            val max = size.width + size.height
            val p = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, max * r.value)) }
            clipPath(p) { this@drawWithContent.drawContent() }
        },
        content = contenido,
    )
}

/** Entra desde abajo y aparece, [retraso] ms después. */
@Composable
private fun Modifier.entra(retraso: Int = 0): Modifier {
    val v = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(retraso.toLong()); v.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    return this.graphicsLayer { alpha = v.value; translationY = (1f - v.value) * 24.dp.toPx() }
}

/** Crece con un rebote, [retraso] ms después. */
@Composable
private fun Modifier.crece(retraso: Int = 0): Modifier {
    val v = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(retraso.toLong()); v.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
    return this.graphicsLayer { scaleX = v.value; scaleY = v.value; alpha = v.value.coerceIn(0f, 1f) }
}

@Composable
private fun Centrado(contenido: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 96.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { contenido() }
}

@Composable
private fun Etiqueta(texto: String, retraso: Int = 0) =
    OnixText(texto, size = 12.sp, color = TENUE, letterSpacing = 5.sp, modifier = Modifier.entra(retraso))

@Composable
private fun Portada(song: Song?, tam: Dp, modifier: Modifier = Modifier, radio: Dp = 12.dp) {
    val arte = rememberArtwork(song?.uri, tam)
    Box(modifier.size(tam).clip(RoundedCornerShape(radio)).background(Brush.linearGradient(listOf(Color(0xFF5A2A30), Color(0xFF1A0C0E))))) {
        if (arte != null) Image(arte, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** Abajo: lo que suena, con un ecualizador rojo. */
@Composable
private fun Sonando(c: CancionDelAnio?, modifier: Modifier) {
    if (c == null) return
    val t = rememberInfiniteTransition(label = "eq")
    val barras = (0 until 3).map { i ->
        t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(450 + i * 120), RepeatMode.Reverse), label = "b$i")
    }
    Row(
        modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp).fillMaxWidth().height(40.dp)
            .clip(RoundedCornerShape(20.dp)).background(Color(0xB30A0607)).border(1.dp, Color(0xFF2A1517), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            barras.forEach { b -> Box(Modifier.width(3.dp).fillMaxHeight(b.value).background(ROJO)) }
        }
        Spacer(Modifier.width(12.dp))
        OnixText("Suena: ${c.titulo}" + (if (c.artista.isNotBlank()) " · ${c.artista}" else ""), size = 12.sp, color = Color(0xFFBDBDBD), align = TextAlign.Start, modifier = Modifier.weight(1f))
    }
}

// ───────────────────────── Las pantallas ─────────────────────────

private fun fecha(d: java.time.LocalDate) = d.format(java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM", java.util.Locale("es", "MX"))).uppercase()

@Composable
private fun Sobre(d: DatosDelAnio) = Centrado {
    val t = rememberInfiniteTransition(label = "sello")
    val late by t.animateFloat(1f, 1.07f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "late")
    Etiqueta(fecha(d.hasta))
    Spacer(Modifier.height(12.dp))
    OnixText(if (d.anio > 1) "Hoy cumples ${d.anio} años\ncon Foster" else "Hoy cumples un año\ncon Foster", size = 26.sp, color = TEXTO, weight = FontWeight.SemiBold, maxLines = 3, modifier = Modifier.fillMaxWidth().entra(150))
    Spacer(Modifier.height(48.dp))
    Box(Modifier.size(240.dp, 160.dp).crece(400), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFF1A1012), Color(0xFF0C0809))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
            drawRoundRect(Color(0xFF3A1418), style = Stroke(1.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
            val p = Path().apply { moveTo(0f, 0f); lineTo(size.width / 2, size.height * 0.58f); lineTo(size.width, 0f) }
            drawPath(p, Color(0xFF3A1418), style = Stroke(1.2.dp.toPx()))
        }
        Box(
            Modifier.offset(y = 12.dp).size(56.dp).graphicsLayer { scaleX = late; scaleY = late }.clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFFC2333C), VINO, Color(0xFF4A1015)))),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(30.dp, 20.dp)) {
                val ojo = Path().apply {
                    moveTo(2f, size.height / 2); quadraticBezierTo(size.width / 2, -size.height * 0.2f, size.width - 2f, size.height / 2)
                    quadraticBezierTo(size.width / 2, size.height * 1.2f, 2f, size.height / 2); close()
                }
                drawPath(ojo, Color(0xFF2A0A0D), style = Stroke(1.6.dp.toPx()))
                drawCircle(Color(0xFF2A0A0D), 3.5.dp.toPx())
            }
        }
    }
    Spacer(Modifier.height(40.dp))
    OnixText("Toca para abrirlo", size = 14.sp, color = TENUE, modifier = Modifier.entra(1000))
}

@Composable
private fun Mensaje(d: DatosDelAnio) {
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 112.dp), verticalArrangement = Arrangement.Center) {
        OnixText((d.nombre.ifBlank { "Hola" }) + ",", size = 40.sp, color = TEXTO, fontOverride = Gotica, align = TextAlign.Start, modifier = Modifier.entra())
        Spacer(Modifier.height(16.dp))
        val parrafos = listOf(
            "Hace ${if (d.anio > 1) "${d.anio} años" else "un año"} abriste Foster por primera vez. Desde entonces, cada canción que pusiste quedó escrita aquí: las que repetiste hasta el cansancio, las que encontraste por casualidad y las que te acompañaron de madrugada.",
            "Gracias por quedarte. Por cada noche, cada camino y cada canción que no pudiste dejar de poner.",
            "Esto es lo que sonó en tu año.",
        )
        parrafos.forEachIndexed { i, t ->
            OnixText(t, size = 16.sp, color = Color(0xFFCFCFCF), align = TextAlign.Start, maxLines = 8, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).entra(500 + i * 900))
        }
        OnixText("— Foster", size = 13.sp, color = TENUE, align = TextAlign.Start, modifier = Modifier.entra(500 + parrafos.size * 900))
    }
}

@Composable
private fun Horas(d: DatosDelAnio) = Centrado {
    var meta by remember { mutableIntStateOf(0) }
    val enMinutos = d.horas < 1
    LaunchedEffect(Unit) { delay(300); meta = if (enMinutos) (d.msTotal / 60_000).toInt() else d.horas }
    val cuenta by animateIntAsState(meta, tween(1500, easing = FastOutSlowInEasing), label = "horas")
    OnixText("Este año escuchaste", size = 14.sp, color = TENUE, modifier = Modifier.entra())
    OnixText("$cuenta", size = 120.sp, color = TEXTO, fontOverride = Gotica, modifier = Modifier.crece(200))
    OnixText(if (enMinutos) "minutos de música" else "horas de música", size = 22.sp, color = TEXTO, weight = FontWeight.SemiBold, modifier = Modifier.entra(400))
    Spacer(Modifier.height(24.dp))
    val dias = d.horas / 24
    OnixText(
        if (dias >= 1) "Son más de $dias ${if (dias == 1) "día" else "días"} seguidos\nsin quitarte los audífonos." else "Y apenas es el comienzo.",
        size = 14.sp, color = TENUE, maxLines = 3, modifier = Modifier.fillMaxWidth().entra(1700),
    )
}

@Composable
private fun CancionDelAnioPantalla(d: DatosDelAnio) = Centrado {
    val c = d.top.firstOrNull()
    val giro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(700); giro.animateTo(180f, tween(900, easing = FastOutSlowInEasing)) }
    Etiqueta("TU CANCIÓN DEL AÑO")
    Spacer(Modifier.height(32.dp))
    Box(Modifier.size(240.dp).graphicsLayer { rotationY = giro.value; cameraDistance = 14 * density }) {
        if (giro.value < 90f) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF1A1012), Color(0xFF0A0607)))).border(1.dp, Color(0xFF4A1A20), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(90.dp, 60.dp)) { ojoDe(this, Offset(size.width / 2, size.height / 2), size.width / 2.2f, VINO) }
            }
        } else {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) {
                Portada(c?.song, 240.dp, Modifier.border(1.dp, VINO, RoundedCornerShape(16.dp)), 16.dp)
            }
        }
    }
    Spacer(Modifier.height(32.dp))
    OnixText(c?.titulo ?: "", size = 24.sp, color = TEXTO, weight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.entra(1400))
    OnixText(c?.artista ?: "", size = 15.sp, color = Color(0xFFA89A9A), modifier = Modifier.entra(1500))
    Spacer(Modifier.height(16.dp))
    if (c != null) OnixText("La pusiste ${c.veces} ${if (c.veces == 1) "vez" else "veces"}", size = 14.sp, color = TENUE, modifier = Modifier.entra(1800))
}

@Composable
private fun TopCinco(d: DatosDelAnio) {
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 112.dp), verticalArrangement = Arrangement.Center) {
        Etiqueta("TUS CINCO")
        Spacer(Modifier.height(24.dp))
        d.top.forEachIndexed { i, c ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp).entra(200 + i * 180).clip(RoundedCornerShape(14.dp))
                    .background(if (i == 0) VINO.copy(alpha = 0.28f) else Color(0x8C0A0607)).border(1.dp, Color(0xFF2A1517), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnixText("${i + 1}", size = 32.sp, color = if (i == 0) ROJO else Color(0xFF6A4A4E), fontOverride = Gotica, modifier = Modifier.width(32.dp))
                Spacer(Modifier.width(12.dp))
                Portada(c.song, 48.dp, radio = 8.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    OnixText(c.titulo, size = 15.sp, color = TEXTO, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    OnixText("${c.artista} · ${c.veces} veces", size = 12.sp, color = TENUE, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Burbujas(d: DatosDelAnio) {
    val colores = listOf(VINO, Color(0xFF3A3A6A), Color(0xFF6A5A2A), Color(0xFF2A5A5A), Color(0xFF5A2A5A))
    // Lugar y tamaño de cada burbuja (en una pantalla de 390 de ancho).
    val lugares = listOf(Triple(120f, 230f, 150f), Triple(28f, 390f, 128f), Triple(232f, 430f, 116f), Triple(70f, 570f, 104f), Triple(220f, 610f, 96f))
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 32.dp, top = 120.dp).entra()) {
            OnixText("Tus artistas", size = 22.sp, color = TEXTO, weight = FontWeight.SemiBold, align = TextAlign.Start)
            OnixText("Revientan uno por uno", size = 14.sp, color = TENUE, align = TextAlign.Start)
        }
        d.artistas.forEachIndexed { i, a ->
            val (x, y, tam) = lugares[i]
            Burbuja(a, i + 1, colores[i % colores.size], 500 + i * 550, Modifier.offset(x.dp, y.dp).size(tam.dp))
        }
    }
}

/** Una burbuja: crece, flota y revienta con un anillo; queda la foto y el nombre. */
@Composable
private fun Burbuja(a: ArtistaDelAnio, n: Int, color: Color, retraso: Int, modifier: Modifier) {
    val crece = remember { Animatable(0f) }
    val revienta = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(retraso.toLong())
        crece.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 220f))
        delay(900)
        revienta.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }
    val foto = rememberImagenRemota(rememberFotoDelArtista(a.nombre))
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            val c = Offset(size.width / 2, size.height / 2)
            if (revienta.value < 1f) {
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f), color, Color(0x990A0607)), Offset(c.x - r * 0.3f, c.y - r * 0.35f), r * 1.3f),
                    r * crece.value * (1f + 0.15f * revienta.value), c, alpha = 1f - revienta.value,
                )
            }
            if (revienta.value > 0f && revienta.value < 1f) {
                drawCircle(color, r * (1f + 1.2f * revienta.value), c, alpha = 1f - revienta.value, style = Stroke(2.dp.toPx()))
            }
        }
        Column(Modifier.graphicsLayer { alpha = revienta.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(color.copy(alpha = 0.6f)).border(1.dp, color, CircleShape)) {
                if (foto != null) Image(foto, a.nombre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else OnixText("$n", size = 22.sp, color = TEXTO, fontOverride = Gotica, modifier = Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.height(4.dp))
            OnixText(a.nombre, size = 13.sp, color = TEXTO, weight = FontWeight.SemiBold, maxLines = 1)
            OnixText(tiempoCorto(a.ms), size = 11.sp, color = Color(0xFFA89A9A))
        }
    }
}

@Composable
private fun TuHora(d: DatosDelAnio) = Centrado {
    val giro = remember { Animatable(0f) }
    val angulo = (d.hora % 12) * 30f
    LaunchedEffect(Unit) { delay(400); giro.animateTo(if (angulo == 0f) 360f else angulo, tween(1600, easing = FastOutSlowInEasing)) }
    Etiqueta("TU HORA")
    Spacer(Modifier.height(32.dp))
    Canvas(Modifier.size(240.dp).crece()) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2 - 8.dp.toPx()
        drawCircle(Color(0x990A0607), r, c)
        drawCircle(Color(0xFF4A1A20), r, c, style = Stroke(1.2.dp.toPx()))
        for (h in 0 until 12) {
            val a = Math.toRadians((h * 30 - 90).toDouble())
            val l = if (h % 3 == 0) 14.dp.toPx() else 6.dp.toPx()
            drawLine(TENUE, Offset(c.x + (r - l) * cos(a).toFloat(), c.y + (r - l) * sin(a).toFloat()), Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()), 1.5.dp.toPx())
        }
        rotate(giro.value, c) { drawLine(ROJO, c, Offset(c.x, c.y - r * 0.72f), 3.dp.toPx(), StrokeCap.Round) }
        drawCircle(TEXTO, 6.dp.toPx(), c)
    }
    Spacer(Modifier.height(24.dp))
    val h12 = if (d.hora % 12 == 0) 12 else d.hora % 12
    OnixText("$h12 ${if (d.hora < 12) "a. m." else "p. m."}", size = 56.sp, color = TEXTO, fontOverride = Gotica, modifier = Modifier.entra(1800))
    OnixText(
        (if (d.hora >= 20 || d.hora < 5) "Eres de los que escuchan de noche." else if (d.hora < 12) "Tu música empieza temprano." else "Tus tardes tienen soundtrack.") + "\nY los ${d.diaSemana}, más que nunca.",
        size = 14.sp, color = TENUE, maxLines = 3, modifier = Modifier.fillMaxWidth().entra(2000),
    )
}

@Composable
private fun Descubriste(d: DatosDelAnio) {
    Box(Modifier.fillMaxSize()) {
        Chispas(Modifier.fillMaxSize())
        Centrado {
            OnixText("Descubriste", size = 14.sp, color = TENUE, modifier = Modifier.entra())
            OnixText("${d.nuevas}", size = 120.sp, color = TEXTO, fontOverride = Gotica, modifier = Modifier.crece(200))
            OnixText(if (d.nuevas == 1) "canción nueva" else "canciones nuevas", size = 22.sp, color = TEXTO, weight = FontWeight.SemiBold, modifier = Modifier.entra(500))
            d.nuevaTop?.let { c ->
                Spacer(Modifier.height(32.dp))
                Row(
                    Modifier.entra(1200).clip(RoundedCornerShape(14.dp)).background(Color(0x990A0607)).border(1.dp, Color(0xFF3A1418), RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Portada(c.song, 44.dp, radio = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        OnixText("LA QUE MÁS TE ATRAPÓ", size = 11.sp, color = TENUE, letterSpacing = 2.sp, align = TextAlign.Start)
                        OnixText("${c.titulo} · ${c.artista}", size = 15.sp, color = TEXTO, weight = FontWeight.SemiBold, align = TextAlign.Start)
                    }
                }
            }
        }
    }
}

/** Chispas de colores que suben sin parar. */
@Composable
private fun Chispas(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "chispas")
    val f by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "f")
    val colores = listOf(ROJO, TEXTO, Color(0xFF8A6AA0), Color(0xFFE8913A))
    Canvas(modifier) {
        for (i in 0 until 16) {
            val fase = (f + i / 16f) % 1f
            val x = size.width * ((i * 53 % 330 + 30) / 390f)
            val y = size.height * 0.85f - fase * size.height * 0.35f
            drawCircle(colores[i % 4], 2.dp.toPx(), Offset(x, y), alpha = (if (fase < 0.2f) fase / 0.2f else 1f - fase) * 0.9f)
        }
    }
}

@Composable
private fun TuGrimorio(d: DatosDelAnio) = Centrado {
    val abre = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(300); abre.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    Etiqueta("TU GRIMORIO")
    Spacer(Modifier.height(32.dp))
    Box(Modifier.size(200.dp, 200.dp), contentAlignment = Alignment.Center) {
        listOf(-1, 1).forEach { lado ->
            Box(
                Modifier.size(120.dp, 180.dp).graphicsLayer {
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    rotationZ = 14f * lado * abre.value
                    translationX = 24.dp.toPx() * lado * abre.value
                }.clip(RoundedCornerShape(10.dp)).background(Color(0xFF120A0B)).border(1.dp, Color(0xFF3A1418), RoundedCornerShape(10.dp)),
            )
        }
        Box(
            Modifier.size(120.dp, 180.dp).crece().clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2A0E12), Color(0xFF0C0708)))).border(2.dp, VINO, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) { OnixText("${d.paginas}", size = 48.sp, color = TEXTO, fontOverride = Gotica) }
    }
    Spacer(Modifier.height(16.dp))
    OnixText(if (d.paginas == 1) "página escuchada" else "páginas escuchadas", size = 22.sp, color = TEXTO, weight = FontWeight.SemiBold, modifier = Modifier.entra(900))
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.entra(1200)) {
        Dato("${d.rachaGrimorio}", "días de racha")
        Dato("${d.sellos}", "sellos")
        d.primeraPagina?.let { Dato("$it", "tu primera") }
    }
}

@Composable
private fun Dato(numero: String, texto: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText(numero, size = 32.sp, color = TEXTO, fontOverride = Gotica)
        OnixText(texto, size = 12.sp, color = TENUE)
    }
}

@Composable
private fun MesPorMes(d: DatosDelAnio) {
    val maximo = d.meses.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 112.dp), verticalArrangement = Arrangement.Center) {
        Etiqueta("MES POR MES")
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth().height(240.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            d.meses.forEachIndexed { i, (mes, h) ->
                val crece = remember { Animatable(0f) }
                LaunchedEffect(Unit) { delay(100L + i * 60); crece.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 200f)) }
                val mejor = mes == d.mejorMes
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight((h.toFloat() / maximo * 0.9f * crece.value).coerceIn(0.02f, 0.9f))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (mejor) ROJO else TEXTO.copy(alpha = 0.25f)),
                    )
                    Spacer(Modifier.height(6.dp))
                    OnixText(mes.take(1).uppercase(), size = 10.sp, color = if (mejor) TEXTO else TENUE)
                }
            }
        }
        Spacer(Modifier.height(32.dp))
        OnixText("${d.mejorMes.replaceFirstChar { it.uppercase() }} fue tu mes", size = 22.sp, color = TEXTO, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.entra(1400))
        OnixText("${tiempoCorto(d.msMejorMes).replaceFirstChar { it.uppercase() }} de música.", size = 14.sp, color = TENUE, align = TextAlign.Start, modifier = Modifier.entra(1600))
    }
}

@Composable
private fun Playlist(d: DatosDelAnio, guardada: Boolean, onGuardar: () -> Unit) = Box(Modifier.fillMaxSize()) {
    Centrado {
        CollageDelAnio(d, Modifier.size(220.dp).crece())
        Spacer(Modifier.height(24.dp))
        OnixText("Tu año en una playlist", size = 22.sp, color = TEXTO, weight = FontWeight.SemiBold, modifier = Modifier.entra(400))
        OnixText("${d.paraPlaylist.size} canciones", size = 14.sp, color = TENUE, modifier = Modifier.entra(500))
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.entra(800).clip(RoundedCornerShape(28.dp)).background(if (guardada) VINO.copy(alpha = 0.5f) else Color(0x990A0607))
                .border(1.dp, VINO, RoundedCornerShape(28.dp)).then(if (guardada) Modifier else Modifier.tocableHundido(onGuardar, 0.95f))
                .padding(horizontal = 32.dp, vertical = 14.dp),
        ) { OnixText(if (guardada) "Guardada en tu biblioteca" else "Guardar en tu biblioteca", size = 15.sp, color = TEXTO, weight = FontWeight.SemiBold) }
    }
    Vela(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
}

/** La portada de la playlist del año: el collage de tus 4 más escuchadas (como las demás playlists). */
@Composable
private fun CollageDelAnio(d: DatosDelAnio, modifier: Modifier) {
    val cuatro = (d.top.mapNotNull { it.song } + d.paraPlaylist).distinctBy { it.id }.take(4)
    Box(modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, VINO, RoundedCornerShape(16.dp))) {
        Column(Modifier.fillMaxSize()) {
            for (fila in 0 until 2) Row(Modifier.weight(1f)) {
                for (col in 0 until 2) {
                    val s = cuatro.getOrNull(fila * 2 + col)
                    Box(Modifier.weight(1f).fillMaxHeight()) { Portada(s, 110.dp, Modifier.fillMaxSize(), 0.dp) }
                }
            }
        }
        // El sello de Foster encima (igual que la portada que se guarda).
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x400A0607), 0.35f to Color(0x400A0607), 0.6f to Color(0xB33A0E12), 1f to Color(0xF20A0607))))
        Canvas(Modifier.fillMaxSize()) {
            val m1 = 6.dp.toPx()
            val m2 = 9.dp.toPx()
            drawRoundRect(VINO, Offset(m1, m1), Size(size.width - 2 * m1, size.height - 2 * m1), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = Stroke(1.dp.toPx()))
            drawRoundRect(Color(0xFF4A1A20), Offset(m2, m2), Size(size.width - 2 * m2, size.height - 2 * m2), androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()), style = Stroke(0.6f.dp.toPx()))
            val r = 3.5f.dp.toPx()
            listOf(Offset(m1, m1), Offset(size.width - m1, m1), Offset(m1, size.height - m1), Offset(size.width - m1, size.height - m1), Offset(size.width / 2, m1), Offset(size.width / 2, size.height - m1)).forEach { p ->
                val rombo = Path().apply { moveTo(p.x, p.y - r); lineTo(p.x + r, p.y); lineTo(p.x, p.y + r); lineTo(p.x - r, p.y); close() }
                drawPath(rombo, Color(0xFF0A0607))
                drawPath(rombo, VINO, style = Stroke(1.dp.toPx()))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 14.dp)) {
            OnixText("TU AÑO EN", size = 9.sp, color = Color(0xFFBDB0B0), letterSpacing = 3.sp, align = TextAlign.Start)
            OnixText("Foster", size = 40.sp, color = TEXTO, fontOverride = Gotica, align = TextAlign.Start)
            OnixText("${d.desde.year} – ${d.hasta.year}", size = 10.sp, color = Color(0xFFBDB0B0), align = TextAlign.Start)
        }
    }
}

/** Una vela que parpadea, se apaga y suelta humo; luego "Nos vemos el próximo año". */
@Composable
private fun Vela(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "flama")
    val parpadeo by t.animateFloat(1f, 1.12f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "p")
    val apagada = remember { Animatable(0f) }
    val humo = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(3500)
        apagada.animateTo(1f, tween(900))
        humo.animateTo(1f, tween(2400))
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(40.dp, 90.dp)) {
            val cx = size.width / 2
            val base = size.height * 0.55f
            // Humo.
            if (humo.value > 0f) {
                val a = (if (humo.value < 0.3f) humo.value / 0.3f else 1f - humo.value) * 0.45f
                drawCircle(Color(0xFFB4B4B4), (6 + 10 * humo.value).dp.toPx(), Offset(cx, base - 24.dp.toPx() - 40.dp.toPx() * humo.value), alpha = a)
            }
            // Flama.
            val fa = 1f - apagada.value
            if (fa > 0f) {
                val alto = 18.dp.toPx() * parpadeo
                val llama = Path().apply {
                    moveTo(cx, base - alto)
                    quadraticBezierTo(cx + 6.dp.toPx(), base - alto * 0.35f, cx, base)
                    quadraticBezierTo(cx - 6.dp.toPx(), base - alto * 0.35f, cx, base - alto)
                    close()
                }
                drawPath(llama, Brush.verticalGradient(listOf(Color(0xFFFFE6A8), Color(0xFFE8913A)), base - alto, base), alpha = fa)
                drawCircle(Color(0x33E8913A), 22.dp.toPx(), Offset(cx, base - alto / 2), alpha = fa)
            }
            // Vela.
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFCFC6B8), Color(0xFFEDE6DA))), Offset(cx - 7.dp.toPx(), base + 2.dp.toPx()), Size(14.dp.toPx(), size.height - base - 2.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        }
        Spacer(Modifier.height(16.dp))
        OnixText("Nos vemos el próximo año.", size = 13.sp, color = TENUE, modifier = Modifier.graphicsLayer { alpha = humo.value })
    }
}

// ───────────────────────── Dibujos de fondo (uno por pantalla) ─────────────────────────

private fun ojoDe(s: DrawScope, c: Offset, ancho: Float, color: Color) = with(s) {
    val ojo = Path().apply {
        moveTo(c.x - ancho, c.y); quadraticBezierTo(c.x, c.y - ancho * 0.8f, c.x + ancho, c.y)
        quadraticBezierTo(c.x, c.y + ancho * 0.8f, c.x - ancho, c.y); close()
    }
    drawPath(ojo, color, style = Stroke(1.5.dp.toPx()))
    drawCircle(color, ancho * 0.22f, c)
}

/**
 * El dibujo de línea fina de cada pantalla (tenue, detrás de todo): luna y estrellas · pluma y tinta · reloj de arena ·
 * disco · pentagrama · ondas de sonido · fases de la luna · rosa de los vientos · libro abierto · rueda de los meses ·
 * corona de laurel.
 */
@Composable
private fun Dibujo(i: Int, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "dibujo")
    val f by t.animateFloat(0f, 1f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Reverse), label = "f")
    Canvas(modifier) {
        val u = size.width / 390f
        val linea = Stroke(1.2f * u, cap = StrokeCap.Round)
        val claro = Color(0xFFDEDEDE)
        val w = size.width
        val h = size.height
        when (i) {
            0 -> { // Luna creciente y estrellas.
                val c = Offset(w * 0.75f, h * 0.18f)
                drawCircle(claro, 46 * u, c, style = linea)
                drawCircle(Color(0xFF050404), 40 * u, Offset(c.x + 18 * u, c.y - 8 * u))
                for (k in 0 until 14) {
                    val p = Offset(w * ((k * 37 % 97) / 97f), h * ((k * 53 % 89) / 89f))
                    val r = (3 + k % 3) * u * (0.7f + 0.3f * f)
                    drawLine(claro, Offset(p.x - r, p.y), Offset(p.x + r, p.y), 1f * u)
                    drawLine(claro, Offset(p.x, p.y - r), Offset(p.x, p.y + r), 1f * u)
                }
            }
            1 -> { // Pluma y gotas de tinta.
                val p = Path().apply {
                    moveTo(w * 0.2f, h * 0.88f)
                    cubicTo(w * 0.35f, h * 0.65f, w * 0.7f, h * 0.45f, w * 0.88f, h * 0.18f)
                    cubicTo(w * 0.7f, h * 0.3f, w * 0.45f, h * 0.55f, w * 0.2f, h * 0.88f)
                }
                drawPath(p, claro, style = linea)
                for (k in 1..9) {
                    val x = w * (0.2f + 0.068f * k)
                    val y = h * (0.88f - 0.075f * k)
                    drawLine(claro, Offset(x, y), Offset(x - 24 * u, y - 4 * u), 0.8f * u)
                }
                drawCircle(claro, 6 * u, Offset(w * 0.18f, h * 0.92f + 6 * u * f), style = linea)
                drawCircle(claro, 3 * u, Offset(w * 0.24f, h * 0.95f), style = linea)
            }
            2 -> { // Reloj de arena.
                val c = Offset(w / 2, h * 0.5f)
                val a = 90 * u
                val b = 150 * u
                val p = Path().apply {
                    moveTo(c.x - a, c.y - b); lineTo(c.x + a, c.y - b); lineTo(c.x + 8 * u, c.y); lineTo(c.x + a, c.y + b); lineTo(c.x - a, c.y + b); lineTo(c.x - 8 * u, c.y); close()
                }
                drawPath(p, claro, style = linea)
                drawLine(claro, Offset(c.x - a - 16 * u, c.y - b), Offset(c.x + a + 16 * u, c.y - b), 2 * u)
                drawLine(claro, Offset(c.x - a - 16 * u, c.y + b), Offset(c.x + a + 16 * u, c.y + b), 2 * u)
                drawLine(claro, c, Offset(c.x, c.y + b * (0.3f + 0.6f * f)), 1f * u)
            }
            3 -> { // Disco.
                val c = Offset(w * 0.85f, h * 0.82f)
                var r = 40 * u
                while (r < 260 * u) { drawCircle(claro, r, c, style = Stroke(0.8f * u)); r += 9 * u }
                drawCircle(claro, 30 * u, c, style = linea)
            }
            4 -> { // Pentagrama con notas.
                for (k in 0 until 5) drawLine(claro, Offset(0f, h * 0.84f + k * 12 * u), Offset(w, h * 0.84f + k * 12 * u), 0.8f * u)
                for (k in 0 until 6) {
                    val x = w * (0.12f + k * 0.15f)
                    val y = h * 0.84f + ((k * 3) % 5) * 12 * u - 6 * u * f
                    drawOval(claro, Offset(x - 7 * u, y - 5 * u), Size(14 * u, 10 * u))
                    drawLine(claro, Offset(x + 6 * u, y), Offset(x + 6 * u, y - 40 * u), 1.2f * u)
                }
            }
            5 -> { // Ondas de sonido desde abajo.
                val c = Offset(w / 2, h * 1.05f)
                for (k in 1..8) drawCircle(claro, (60 + k * 50 + 25 * f) * u, c, style = Stroke(0.9f * u))
            }
            6 -> { // Fases de la luna en arco.
                for (k in 0 until 8) {
                    val a = Math.toRadians((200 + k * 20).toDouble())
                    val c = Offset(w / 2 + 230 * u * cos(a).toFloat(), h * 0.32f + 230 * u * sin(a).toFloat())
                    drawCircle(claro, 14 * u, c, style = linea)
                    drawCircle(claro, 14 * u, c, alpha = k / 8f)
                }
            }
            7 -> { // Rosa de los vientos.
                val c = Offset(w / 2, h * 0.5f)
                rotate(20f * f, c) {
                    for (k in 0 until 8) {
                        val largo = if (k % 2 == 0) 170 * u else 90 * u
                        val a = Math.toRadians((k * 45).toDouble())
                        val b = Math.toRadians((k * 45 + 90).toDouble())
                        val p = Path().apply {
                            moveTo(c.x + largo * cos(a).toFloat(), c.y + largo * sin(a).toFloat())
                            lineTo(c.x + 14 * u * cos(b).toFloat(), c.y + 14 * u * sin(b).toFloat())
                            lineTo(c.x, c.y); close()
                        }
                        drawPath(p, claro, style = Stroke(0.9f * u))
                    }
                    drawCircle(claro, 120 * u, c, style = Stroke(0.8f * u))
                }
            }
            8 -> { // Libro abierto.
                val c = Offset(w / 2, h * 0.84f)
                val p = Path().apply {
                    moveTo(c.x, c.y - 70 * u); quadraticBezierTo(c.x - 90 * u, c.y - 100 * u, c.x - 170 * u, c.y - 80 * u)
                    lineTo(c.x - 170 * u, c.y + 30 * u); quadraticBezierTo(c.x - 90 * u, c.y + 10 * u, c.x, c.y + 40 * u)
                    quadraticBezierTo(c.x + 90 * u, c.y + 10 * u, c.x + 170 * u, c.y + 30 * u); lineTo(c.x + 170 * u, c.y - 80 * u)
                    quadraticBezierTo(c.x + 90 * u, c.y - 100 * u, c.x, c.y - 70 * u); lineTo(c.x, c.y + 40 * u)
                }
                drawPath(p, claro, style = linea)
                for (k in 1..4) {
                    drawLine(claro, Offset(c.x - 150 * u, c.y - 70 * u + k * 18 * u), Offset(c.x - 20 * u, c.y - 60 * u + k * 18 * u), 0.7f * u)
                    drawLine(claro, Offset(c.x + 20 * u, c.y - 60 * u + k * 18 * u), Offset(c.x + 150 * u, c.y - 70 * u + k * 18 * u), 0.7f * u)
                }
            }
            9 -> { // Rueda de los meses.
                val c = Offset(w * 0.5f, h * 0.2f)
                rotate(30f * f, c) {
                    drawCircle(claro, 150 * u, c, style = Stroke(0.9f * u))
                    drawCircle(claro, 120 * u, c, style = Stroke(0.7f * u))
                    for (k in 0 until 12) {
                        val a = Math.toRadians((k * 30).toDouble())
                        drawLine(claro, Offset(c.x + 120 * u * cos(a).toFloat(), c.y + 120 * u * sin(a).toFloat()), Offset(c.x + 150 * u * cos(a).toFloat(), c.y + 150 * u * sin(a).toFloat()), 0.9f * u)
                        drawCircle(claro, 3 * u, Offset(c.x + 135 * u * cos(a + 0.26).toFloat(), c.y + 135 * u * sin(a + 0.26).toFloat()))
                    }
                }
            }
            else -> { // Corona de laurel.
                val c = Offset(w / 2, h * 0.36f)
                for (lado in listOf(-1f, 1f)) {
                    for (k in 0 until 9) {
                        val a = Math.toRadians((100 + k * 18).toDouble())
                        val p = Offset(c.x + lado * 150 * u * cos(a).toFloat() * -1f, c.y + 150 * u * sin(a).toFloat())
                        rotate(lado * (k * 18f - 40f), p) { drawOval(claro, Offset(p.x - 6 * u, p.y - 14 * u), Size(12 * u, 28 * u), style = Stroke(0.9f * u)) }
                    }
                }
            }
        }
    }
}
