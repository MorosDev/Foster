package dev.moros.onix.ui

import androidx.compose.foundation.layout.defaultMinSize
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.Dj
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.ConEstiloDeReproductor
import dev.moros.onix.theme.DJ
import dev.moros.onix.theme.SoraLetra
import dev.moros.onix.theme.colorDe
import dev.moros.onix.theme.fondoDePortada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * El reproductor de Rolo, el DJ ("Palabras"). Sale en vez
 * del predeterminado mientras suena algo que puso Rolo. Sin figura: cuando habla, su frase en Sora grande se llena
 * palabra por palabra con sus barras chicas y la luz del color del bloque detrás; cuando empieza la canción, la portada
 * crece, se roba la atención y el fondo toma sus colores. Pocos botones: Callar, ⏮, ⏯, ⏭ y Pídele (más ⌄ y ⋮).
 * Colores y medidas en theme/EstiloDj.kt.
 */

/** Lo que mide todo lo que no es el escenario (cabeza, aire, datos, barra, controles), para que el escenario quepa. */
private val ALTO_FIJO = 392.dp
private val CURVA_ROLO = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun ReproductorRolo(
    state: PlayerState,
    actions: PlayerActions,
    onClose: () -> Unit,
    /** El ⋮ de siempre de la canción (playlist, compartir, ir al artista…). */
    onOpcionesCancion: () -> Unit,
) = ConEstiloDeReproductor(siempreOscuro = true) {
    dev.moros.onix.theme.IconosDelSistemaClaros()
    HojasOscuras(true)
    MedirCuadros("Rolo")
    val song = state.song
    val habla = Dj.habla
    var ultima by remember { mutableStateOf(habla) }
    if (habla != null) ultima = habla
    val hablando = habla != null
    val bloque = Dj.bloqueActual
    val bloqueColor = DJ.colorDe(habla?.tema ?: bloque?.tema)
    val luz by animateColorAsState(bloqueColor.color, tween(700), label = "luzRolo")
    val tinta by animateColorAsState(bloqueColor.tinta, tween(700), label = "tintaRolo")
    val chica = rememberArtwork(song?.uri, 48.dp)
    val dominante by produceState<Color?>(null, chica) {
        val img = chica
        value = if (img == null) null else withContext(Dispatchers.Default) { colorDominante(img) }
    }
    val centro by animateColorAsState(DJ.fondoDePortada(dominante), tween(900), label = "centroRolo")
    // 1 = Rolo hablando, 0 = la canción (la portada al frente).
    val k by animateFloatAsState(if (hablando) 1f else 0f, tween(800, easing = CURVA_ROLO), label = "habla")
    val sonando = state.isPlaying || state.reintentoPendiente
    var menu by remember { mutableStateOf(false) }
    // Atrás cierra el reproductor (antes sacaba de la app); con el ⋮ abierto, primero cierra el menú.
    BackHandler(enabled = !menu) { onClose() }

    Box(Modifier.fillMaxSize().background(DJ.fondoRolo)) {
        // Con la canción: el color de la portada desde arriba.
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(centro, DJ.fondoRolo),
                        center = Offset(size.width / 2f, size.height * 0.24f),
                        radius = size.height * 0.54f,
                    ),
                    alpha = 1f - k,
                )
            },
        )
        // Mientras habla: la luz del bloque que respira.
        if (k > 0.01f) LuzQueRespira(luz, k)

        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
            val lado = minOf(maxWidth - 48.dp, maxHeight - ALTO_FIJO).coerceAtLeast(160.dp)
            Column(Modifier.fillMaxSize()) {
                CabezaReproductorRolo(bloque?.nombre ?: ultima?.bloque, onClose, onMenu = { menu = true })
                Spacer(Modifier.height(24.dp))
                Escenario(
                    Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(lado),
                    lado, k, ultima, song, tinta,
                    onTocar = { if (Dj.habla != null) Dj.brincar() else Dj.otraVez() },
                )
                Spacer(Modifier.height(24.dp))
                DatosRolo(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(112.dp), k, tinta, ultima, song)
                Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
                Box(Modifier.padding(horizontal = 24.dp)) { BarraRepro(state.durationMs, actions.onSeek, normal = 4, arrastrando = 8) }
                Spacer(Modifier.height(16.dp))
                ControlesRolo(sonando, actions)
                Spacer(Modifier.height(32.dp))
            }
        }
        if (menu) {
            BackHandler { menu = false }
            MenuRolo(onCerrar = { menu = false }, onOpcionesCancion = onOpcionesCancion)
        }
    }
}

/** La luz del color del bloque arriba, que "respira" (crece y se aviva un poco cada 2.4 s). */
@Composable
private fun LuzQueRespira(color: Color, k: Float) {
    val r by cicloInfinito(0f, 1f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), "r", quieto = 0.5f)
    Box(
        Modifier.fillMaxSize().drawBehind {
            val radio = (size.width / 2f + 80.dp.toPx()) * (1f + 0.08f * r)
            drawRect(
                Brush.radialGradient(
                    listOf(color.copy(alpha = DJ.luzHabla), color.copy(alpha = 0f)),
                    center = Offset(size.width / 2f, 240.dp.toPx()),
                    radius = radio,
                ),
                alpha = (0.75f + 0.25f * r) * k,
            )
        },
    )
}

@Composable
private fun CabezaReproductorRolo(bloque: String?, onClose: () -> Unit, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ControlSlot(onClick = onClose) { Icon(IconosRepro.minimizar, "Cerrar", tint = DJ.tinta) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            OnixText("${Dj.NOMBRE.uppercase()} · TU DJ", size = 11.sp, color = DJ.suave, weight = FontWeight.ExtraBold, letterSpacing = 0.9.sp,
                numerosFijos = false)
            if (bloque != null) {
                Spacer(Modifier.height(2.dp))
                OnixText(bloque, size = 13.sp, color = DJ.tinta, weight = FontWeight.Bold, numerosFijos = false,
                    modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
        ControlSlot(onClick = onMenu) { Icon(IconosRepro.menu, "Más opciones", tint = DJ.tinta) }
    }
}

/**
 * El escenario: Rolo hablando (barras + frase que se llena) o la portada. Al cambiar, uno se desvanece y el otro entra
 * creciendo (la portada de 0.84 a 1; la frase se encoge a 0.55 al irse). Tocar: si habla, deja la canción; si no,
 * vuelve a decir lo último.
 */
@Composable
private fun Escenario(modifier: Modifier, lado: Dp, k: Float, habla: Dj.Habla?, song: Song?, tinta: Color, onTocar: () -> Unit) {
    Box(modifier.clickableSinOnda(onTocar)) {
        if (k > 0.01f && habla != null) {
            BoxWithConstraints(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = k
                    val s = 0.55f + 0.45f * k
                    scaleX = s; scaleY = s
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                val tam = tamanoFrase(habla.texto, maxWidth, maxHeight - 64.dp)
                Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    BarrasVoz(listOf(18.dp, 32.dp, 40.dp, 28.dp, 18.dp), 6.dp, 6.dp, tinta, activo = k > 0.5f)
                    FraseQueSeLlena(habla, tam.sp, DJ.tinta, weight = FontWeight.SemiBold, alto = 1.25.em, letterSpacing = (-0.01).em)
                }
            }
        }
        if (k < 0.99f) {
            val forma = RoundedCornerShape(16.dp)
            Box(
                Modifier.align(Alignment.TopCenter).size(lado).graphicsLayer {
                    alpha = 1f - k
                    val s = 1f - 0.16f * k
                    scaleX = s; scaleY = s
                    shadowElevation = 24.dp.toPx()
                    shape = forma
                    clip = true
                }.background(DJ.circulo),
            ) {
                val art = rememberArtwork(song?.uri, 480.dp)
                Crossfade(art, animationSpec = tween(600), label = "portadaRolo") { img ->
                    if (img != null) {
                        Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else if (song != null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            OnixText(dev.moros.onix.data.inicial(song.title), size = 64.sp, color = DJ.tenue, weight = FontWeight.Bold)
                        }
                    }
                }
                if (Dj.puedeRegresar && k < 0.5f) {
                    BotonRegresar(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), vidrio = true)
                }
            }
        }
    }
}

/** El tamaño de letra más grande (32 → 20 sp) con el que la frase cabe en el escenario. */
@Composable
private fun tamanoFrase(texto: String, ancho: Dp, alto: Dp): Int {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(texto, ancho, alto) {
        val w = with(densidad) { ancho.roundToPx() }.coerceAtLeast(1)
        val h = with(densidad) { alto.toPx() }
        listOf(32, 28, 24, 20).firstOrNull { t ->
            val r = medidor.measure(
                texto,
                TextStyle(fontFamily = SoraLetra, fontWeight = FontWeight.SemiBold, fontSize = t.sp, lineHeight = 1.25.em, letterSpacing = (-0.01).em),
                constraints = Constraints(maxWidth = w),
            )
            r.size.height <= h
        } ?: 20
    }
}

/** Debajo del escenario: "Rolo está hablando · Lo que sigue" o la canción ("BLOQUE · 3 DE 18", título y artista). */
@Composable
private fun DatosRolo(modifier: Modifier, k: Float, tinta: Color, habla: Dj.Habla?, song: Song?) {
    Box(modifier) {
        if (k > 0.01f) {
            Column(Modifier.fillMaxSize().graphicsLayer { alpha = k }.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OnixText("${Dj.NOMBRE.uppercase()} ESTÁ HABLANDO", size = 12.sp, color = tinta, weight = FontWeight.ExtraBold, letterSpacing = 0.7.sp,
                    align = TextAlign.Start, numerosFijos = false)
                habla?.bloque?.let {
                    OnixText("Lo que sigue: $it", size = 15.sp, color = DJ.suave, weight = FontWeight.SemiBold, align = TextAlign.Start,
                        numerosFijos = false)
                }
                if (Dj.puedeRegresar && k > 0.5f) BotonRegresar()
            }
        }
        if (k < 0.99f && song != null) {
            Column(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - k }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val b = Dj.bloqueActual
                val pos = Dj.posicion
                val etiqueta = listOfNotNull(b?.nombre, pos?.let { (n, de) -> "$n de $de" }).joinToString(" · ")
                if (etiqueta.isNotEmpty()) {
                    OnixText(etiqueta.uppercase(), size = 12.sp, color = tinta, weight = FontWeight.ExtraBold, letterSpacing = 0.7.sp,
                        align = TextAlign.Start, numerosFijos = false)
                }
                // Títulos largos más chicos: dos renglones de 26 se comían al artista (cabe todo en los 112 dp).
                OnixText(song.title, size = if (song.title.length > 18) 22.sp else 26.sp, color = DJ.tinta, weight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp,
                    align = TextAlign.Start, maxLines = 2, numerosFijos = false)
                if (song.artist.isNotBlank()) {
                    OnixText(song.artist, size = 16.sp, color = DJ.artista, weight = FontWeight.Medium, align = TextAlign.Start, maxLines = 1,
                        numerosFijos = false)
                }
            }
        }
    }
}

@Composable
private fun ControlesRolo(sonando: Boolean, actions: PlayerActions) {
    Row(
        Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val callado = Dj.callado
        BotonConNombre(if (callado) IconosRepro.callado else IconosRepro.hablar, if (callado) "Callado" else "Callar") { Dj.alternarCallar() }
        ControlSlot(size = 56, onClick = actions.onPrevious) {
            Icon(IconosRepro.anterior, "Anterior", tint = DJ.tinta, modifier = Modifier.size(32.dp))
        }
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(DJ.play).tocableHundido(actions.onTogglePlay, 0.9f),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = sonando,
                transitionSpec = {
                    (fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.6f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.6f))
                },
                label = "playRolo",
            ) { s ->
                Icon(if (s) IconosRepro.pausa else IconosRepro.play, if (s) "Pausar" else "Reproducir", tint = DJ.sobrePlay,
                    modifier = Modifier.size(32.dp))
            }
        }
        ControlSlot(size = 56, onClick = actions.onNext) {
            Icon(IconosRepro.siguiente, "Siguiente", tint = DJ.tinta, modifier = Modifier.size(32.dp))
        }
        BotonConNombre(IconosRepro.microfono, "Pídele") { abrirPedirARolo(Dj.fuente) }
    }
}

@Composable
private fun BotonConNombre(icono: androidx.compose.ui.graphics.vector.ImageVector, nombre: String, onClick: () -> Unit) {
    Column(
        // Crece con la letra del celular: en un tamaño fijo se cortaba el nombre.
        Modifier.defaultMinSize(56.dp, 56.dp).tocableHundido(onClick, 0.9f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icono, null, tint = DJ.tinta, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(2.dp))
        OnixText(nombre, size = 11.sp, color = DJ.suave, weight = FontWeight.Bold, numerosFijos = false)
    }
}

/** El ⋮: lo de la canción, regresar, callar y apagar a Rolo. */
@Composable
private fun MenuRolo(onCerrar: () -> Unit, onOpcionesCancion: () -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickableSinOnda(onCerrar)) {
        Column(
            Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 56.dp, end = 8.dp)
                .width(256.dp).clip(forma).background(DJ.hoja).border(1.dp, DJ.bordeVidrio, forma)
                .clickableSinOnda {}.padding(vertical = 8.dp),
        ) {
            OpcionRolo("Opciones de la canción") { onCerrar(); onOpcionesCancion() }
            if (Dj.puedeRegresar) OpcionRolo("Regresar a lo de antes") { onCerrar(); Dj.regresar() }
            OpcionRolo(if (Dj.callado) "Que ${Dj.NOMBRE} vuelva a hablar" else "Callar a ${Dj.NOMBRE}") { onCerrar(); Dj.alternarCallar() }
            val context = androidx.compose.ui.platform.LocalContext.current
            val conVoz = remember { dev.moros.onix.playback.VozRolo.activa(context) }
            OpcionRolo(if (conVoz) "Que solo escriba" else "Que hable con voz") {
                onCerrar(); dev.moros.onix.playback.VozRolo.activar(context, !conVoz)
            }
            OpcionRolo("Apagar a ${Dj.NOMBRE}") { onCerrar(); Dj.apagar() }
        }
    }
}

@Composable
private fun OpcionRolo(texto: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp).tocableHundido(onClick, 0.97f).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        OnixText(texto, size = 15.sp, color = DJ.texto, align = TextAlign.Start, numerosFijos = false)
    }
}
