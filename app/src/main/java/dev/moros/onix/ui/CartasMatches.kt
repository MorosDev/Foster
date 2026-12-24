package dev.moros.onix.ui

import android.os.Build
import android.view.WindowManager.LayoutParams
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.theme.CormorantGaramond
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

internal val rosaMatch = Color(0xffffb7be)
private val noche = Color(0xff121215)
private val vinoMatch = Color(0xff511932)
private val cristal = Color.White.copy(alpha = .075f)
private val borde = Color.White.copy(alpha = .14f)

@Composable
internal fun DestinoMatch(nombre: String, icono: ImageVector, compacto: Boolean, pulsar: () -> Unit) {
    Row(Modifier.widthIn(max = if (compacto) 168.dp else 184.dp).clip(CircleShape)
        .background(if (compacto) Color(0x30240d25) else cristal).border(1.dp, borde, CircleShape)
        .clickableSinOnda(pulsar).padding(horizontal = 10.dp, vertical = if (compacto) 7.dp else 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, Modifier.size(16.dp), tint = Color(0xffffdde2))
        OnixText(nombre, Onix.current.text(if (compacto) 12 else 13), Color.White, Modifier.weight(1f, false), numerosFijos = false)
        Icon(Icons.Outlined.KeyboardArrowDown, "Cambiar destino", Modifier.size(16.dp), tint = Color.White)
    }
}

@Composable
internal fun InvitacionMatches(
    temas: List<Recomendacion>, nombre: String, icono: ImageVector, empezar: () -> Unit, destino: () -> Unit,
) {
    val o = Onix.current
    val forma = RoundedCornerShape(20.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 30.dp)
        .clip(forma).background(Color(0xff351934))
        .border(1.dp, Color.White.copy(alpha = .1f), forma).clickableSinOnda(empezar)) {
        val ancho = maxWidth
        val lado = (ancho * .35f).coerceAtMost(146.dp)
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.linearGradient(listOf(Color(0xff351934), Color(0xff983c61), Color(0xffdc8184)),
                Offset(0f, size.height), Offset(size.width, 0f)))
            drawRect(Brush.radialGradient(listOf(Color(0xffffb18b), Color(0xffe57786), Color.Transparent),
                Offset(size.width * .91f, 0f), size.width * .87f))
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = ancho * .04f).size(lado, lado * 1.21f)) {
            temas.take(3).reversed().forEachIndexed { i, c ->
                val giro = listOf(-14f, 2f, 13f)[i + 3 - minOf(temas.size, 3)]
                val redondo = RoundedCornerShape(13.dp)
                Box(Modifier.fillMaxSize().graphicsLayer {
                    rotationZ = giro
                    translationX = size.width * giro / 115f
                    translationY = size.height * (if (giro == 2f) -.06f else .015f)
                    shadowElevation = 11.dp.toPx()
                    shape = redondo
                    clip = true
                }.background(vinoMatch)) {
                    ImagenSuave(rememberPortadaMix(c), Modifier.fillMaxSize())
                    Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = .27f), redondo))
                }
            }
            Box(Modifier.align(Alignment.BottomStart).offset(10.dp, 5.dp).size(43.dp)
                .graphicsLayer { rotationZ = -9f }.background(rosaMatch, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Favorite, null, Modifier.size(24.dp), tint = vinoMatch)
            }
        }
        Column(Modifier.fillMaxWidth(.59f).heightIn(min = 220.dp).padding(start = 17.dp, top = 20.dp, bottom = 18.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Style, null, Modifier.size(15.dp), tint = Color.White)
                OnixText("DESCUBRE MÚSICA", o.text(10), Color.White, weight = FontWeight.Bold, letterSpacing = 1.35.sp)
            }
            OnixText("Matches", o.text(if (ancho < 320.dp) 36 else 42), Color.White, fontOverride = CormorantGaramond,
                weight = FontWeight.SemiBold, letterSpacing = (-1.4).sp)
            OnixText("Desliza y descubre música.", o.text(13), Color.White, align = TextAlign.Start, maxLines = 2, numerosFijos = false)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.background(Color.White, CircleShape).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp), tint = Color.Black)
                OnixText("Empezar", o.text(13), Color.Black, Modifier.padding(start = 5.dp), weight = FontWeight.Bold)
            }
            Spacer(Modifier.height(9.dp))
            DestinoMatch(nombre, icono, true, destino)
        }
    }
}

@Composable
private fun BotonMatch(icono: ImageVector, texto: String, lado: Int, fondo: Color, tinta: Color, accion: () -> Unit) {
    Box(Modifier.size(lado.dp).clip(CircleShape).background(fondo)
        .then(if (fondo == cristal) Modifier.border(1.dp, borde, CircleShape) else Modifier)
        .clickableSinOnda(accion), contentAlignment = Alignment.Center) {
        Icon(icono, texto, Modifier.size((lado * .52f).dp), tint = tinta)
    }
}

@Composable
private fun OndaMatch(muestra: MuestraMatch, semilla: Int) {
    val t = Onix.current.text(11)
    val p = muestra.posicion
    val d = muestra.duracion
    val alturas = remember(semilla) {
        val random = kotlin.random.Random(semilla)
        List(52) { i -> (.12f + random.nextFloat() * .88f) * minOf(1f, i / 8f + .12f, (52 - i) / 8f) }
    }
    fun tiempo(ms: Long) = "0:" + (ms / 1000L).toString().padStart(2, '0')
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OnixText(tiempo(p), t, Color.LightGray)
        Canvas(Modifier.weight(1f).height(34.dp)) {
            val paso = size.width / alturas.size
            alturas.forEachIndexed { i, h ->
                val x = (i + .5f) * paso
                drawLine(if (x < size.width * p / d) rosaMatch else Color.White.copy(alpha = .29f),
                    Offset(x, size.height * (1 - h) / 2), Offset(x, size.height * (1 + h) / 2),
                    strokeWidth = paso * .5f, cap = StrokeCap.Round)
            }
        }
        OnixText(tiempo(d), t, Color.LightGray)
    }
}

@Composable
private fun CartaMatch(
    c: Recomendacion, foto: ImageBitmap?, numero: Int, total: Int, modifier: Modifier, opciones: (() -> Unit)?,
    salida: Int, elegir: (Int) -> Unit, confirmar: (Boolean) -> Unit,
) {
    var arrastre by remember { mutableFloatStateOf(0f) }
    val elegirActual by rememberUpdatedState(elegir)
    val confirmarActual by rememberUpdatedState(confirmar)
    val o = Onix.current
    val x by animateFloatAsState(if (salida == 0) arrastre else salida * 1.48f,
        tween(if (salida != 0) 205 else if (arrastre != 0f) 32 else 155), label = "Carta de Matches",
        finishedListener = { if (abs(it) > 1.4f) confirmarActual(it > 0f) })
    val forma = RoundedCornerShape(24.dp)
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        for (i in 2 downTo 1) Box(Modifier.padding(top = ((2 - i) * 8).dp).fillMaxWidth(1f - .065f * i)
            .height(68.dp).background(Color.White.copy(alpha = .11f), forma))
        Box(Modifier.padding(top = 18.dp).fillMaxSize().graphicsLayer {
            translationX = x * size.width
            rotationZ = x * 12f
            shadowElevation = 12.dp.toPx()
            shape = forma
            clip = true
        }.background(Color(0xff25232e)).pointerInput(c.clave) {
            detectHorizontalDragGestures(onDragCancel = { arrastre = 0f }, onDragEnd = {
                if (abs(arrastre) >= .23f) elegirActual(if (arrastre > 0) 1 else -1)
                arrastre = 0f
            }) { change, dx -> change.consume(); arrastre = (arrastre + dx / size.width).coerceIn(-1f, 1f) }
        }) {
            ImagenSuave(foto, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x52000000), .31f to Color.Transparent,
                .53f to Color.Transparent, 1f to Color(0xf30d0c11))).border(1.dp, borde, forma))
            OnixText(numero.toString().padStart(2, '0') + " / " + total, o.text(12), Color.White,
                Modifier.padding(14.dp).background(Color(0x7914111b), CircleShape).padding(12.dp, 6.dp), weight = FontWeight.Bold)
            Box(Modifier.align(Alignment.TopEnd).padding(9.dp)) {
                if (opciones != null) BotonMatch(Icons.Outlined.MoreHoriz, "Opciones de la canción", 40, Color(0x7014111b), Color.White, opciones)
            }
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                OnixText(c.titulo, o.text(if (c.titulo.length > 17) 29 else 39), Color.White, fontOverride = CormorantGaramond,
                    weight = FontWeight.SemiBold, letterSpacing = (-1).sp, maxLines = 2, align = TextAlign.Start, numerosFijos = false)
                OnixText(c.artista, o.text(15), Color(0xfff0eaf2), align = TextAlign.Start, numerosFijos = false)
            }
            if (abs(x) > .07f) OnixText(if (x > 0) "Match" else "Pasar", o.text(22), vinoMatch,
                Modifier.align(Alignment.Center).background(if (x > 0) rosaMatch else Color.White, CircleShape).padding(22.dp, 10.dp),
                weight = FontWeight.Bold)
        }
    }
}

/** Una pantalla completa encima de todo, hasta de las hojas. [fondo] se ve también detrás de la hora y la barra de abajo. */
@Composable
internal fun DialogoCompleto(cerrar: () -> Unit, fondo: Color = noche, claro: Boolean = false, contenido: @Composable (WindowInsets) -> Unit) {
    // Algunos teléfonos reportan barras de tamaño cero dentro del diálogo.
    val barras = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Dialog(onDismissRequest = cerrar, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        val vista = LocalView.current
        val ventana = (vista.parent as? DialogWindowProvider)?.window
        LaunchedEffect(ventana, fondo, claro) {
            if (ventana == null) return@LaunchedEffect
            // El fondo cubre también la cámara y las barras. Solo el contenido reserva esos márgenes.
            ventana.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(fondo.toArgb()))
            ventana.attributes = ventana.attributes.apply {
                width = LayoutParams.MATCH_PARENT
                height = LayoutParams.MATCH_PARENT
                if (Build.VERSION.SDK_INT >= 30) {
                    setFitInsetsTypes(0)
                    layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= 28) {
                    layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            WindowCompat.getInsetsController(ventana, vista).apply {
                isAppearanceLightStatusBars = claro
                isAppearanceLightNavigationBars = claro
            }
        }
        contenido(barras)
    }
}

@Composable
internal fun PantallaMatches(
    c: Recomendacion?, numero: Int, total: Int, guardadas: Int, filtro: String, genero: Boolean, motivo: String,
    nombre: String, icono: ImageVector, muestra: MuestraMatch, salir: () -> Unit, abrir: (String) -> Unit,
    paraTi: () -> Unit, otraRonda: () -> Unit, atras: (() -> Unit)?, escuchar: () -> Unit, cola: () -> Unit,
    confirmar: (Boolean) -> Unit, barras: WindowInsets = WindowInsets(0),
    /**
     * Matches para un solo destino (desde una playlist): sin filtros, historial ni opciones, que ahí no aplican.
     * [titulo] va arriba en lugar de "Matches" y [volver] es el texto del botón de atrás.
     */
    simple: Boolean = false, titulo: String = "Matches", volver: String = "Volver a Explorar",
) {
    val o = Onix.current
    val foto = c?.let { rememberPortadaMix(it) }
    val tono by produceState(Color(0xff35304b), foto) {
        foto?.let { value = withContext(Dispatchers.Default) { colorDominante(it) } ?: Color(0xff35304b) }
    }
    var salida by remember(c, numero) { mutableIntStateOf(0) }
    fun elegir(direccion: Int) { if (salida == 0) salida = direccion }
    BoxWithConstraints(Modifier.fillMaxSize().background(noche).background(
        Brush.verticalGradient(0f to tono.copy(alpha = .12f), .31f to tono.copy(alpha = .45f), .92f to Color.Transparent)
    ).windowInsetsPadding(WindowInsets.safeDrawing.union(barras)), contentAlignment = Alignment.TopCenter) {
        val corto = maxHeight < 735.dp
        val alto = maxHeight.coerceAtLeast(606.dp)
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .height(alto).padding(horizontal = 19.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.align(Alignment.CenterStart)) {
                    BotonMatch(Icons.Outlined.ArrowBack, volver, 42, Color.Transparent, Color.White, salir)
                }
                OnixText(titulo, o.text(22), Color.White, letterSpacing = (-.7).sp, weight = FontWeight.Bold)
                if (!simple) Row(Modifier.align(Alignment.CenterEnd).clip(CircleShape).background(cristal)
                    .clickableSinOnda { abrir("historial") }.padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Favorite, "Historial de matches", Modifier.size(17.dp), tint = rosaMatch)
                    OnixText(guardadas.toString(), o.text(14), Color.White, Modifier.padding(start = 6.dp), weight = FontWeight.Bold)
                }
            }
            if (simple) Spacer(Modifier.height(if (corto) 8.dp else 16.dp))
            else Row(Modifier.fillMaxWidth().padding(vertical = if (corto) 9.dp else 19.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                listOf("Para ti", "Género", "Momento").forEachIndexed { i, texto ->
                    val activo = i == (if (filtro.isBlank()) 0 else if (genero) 1 else 2)
                    val color = if (activo) Color.Black else Color.White
                    Row(Modifier.weight(if (i == 0) .8f else 1f, fill = false).clip(CircleShape)
                        .background(if (activo) Color.White else cristal).border(1.dp, borde, CircleShape)
                        .clickableSinOnda { if (i == 0) paraTi() else abrir(texto) }.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OnixText(if (i != 0 && activo) filtro else texto, o.text(13), color, Modifier.weight(1f, false),
                            weight = if (activo) FontWeight.Bold else FontWeight.Medium, numerosFijos = false)
                        if (i > 0) Icon(Icons.Outlined.KeyboardArrowDown, texto, Modifier.size(16.dp), tint = color)
                    }
                }
            }
            if (c == null) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.Favorite, null, Modifier.size(48.dp), tint = rosaMatch)
                    OnixText(if (total == 0) "Sin canciones nuevas aquí" else "Terminaste la ronda", o.text(32), Color.White,
                        Modifier.padding(vertical = 16.dp), fontOverride = CormorantGaramond, maxLines = 2)
                    if (!simple) AccionExplorar("Ver mis matches", Icons.Filled.Favorite, true) { abrir("historial") }
                    if (total > 0) OnixText("Otra ronda", o.text(15), Color.White, Modifier.clickableSinOnda(otraRonda).padding(18.dp))
                    if (atras != null) OnixText("Recuperar último pase", o.text(14), rosaMatch, Modifier.clickableSinOnda(atras).padding(12.dp))
                }
            } else {
                key(c.clave, numero) {
                    CartaMatch(c, foto, numero, total, Modifier.fillMaxWidth().weight(1f), if (simple) null else ({ abrir("opciones") }), salida, ::elegir, confirmar)
                }
                Row(Modifier.height(if (corto) 42.dp else 64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(16.dp), tint = rosaMatch)
                    OnixText(motivo, o.text(13), Color(0xffe6e2e8), Modifier.padding(start = 7.dp), numerosFijos = false)
                }
                OndaMatch(muestra, c.clave.hashCode())
                Row(Modifier.fillMaxWidth().padding(vertical = if (corto) 12.dp else 25.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    BotonMatch(Icons.Outlined.Undo, "Recuperar último pase", 40, Color.Transparent,
                        if (atras == null) Color.White.copy(alpha = .28f) else Color.White) { if (salida == 0) atras?.invoke() }
                    BotonMatch(Icons.Outlined.Close, "Pasar", if (corto) 49 else 58, cristal, Color.White) { elegir(-1) }
                    BotonMatch(if (muestra.activa) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Reproducir o pausar muestra",
                        if (corto) 60 else 70, Color.White, Color.Black, escuchar)
                    BotonMatch(Icons.Filled.Favorite, "Hacer match", if (corto) 49 else 58, rosaMatch, vinoMatch) { elegir(1) }
                    BotonMatch(Icons.Outlined.PlaylistAdd, "Añadir a la cola", 40, Color.Transparent, Color.White, cola)
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                OnixText("← Pasar", o.text(13), Color.LightGray)
                Box(Modifier.weight(1f, false)) { DestinoMatch(nombre, icono, false) { if (!simple) abrir("destino") } }
                OnixText("Match →", o.text(13), rosaMatch)
            }
        }
        if (salida != 0) Box(Modifier.matchParentSize().clickableSinOnda {})
    }
}
