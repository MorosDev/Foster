package dev.moros.onix.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.moros.onix.R
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.grimorio.ColoresGrimorio
import dev.moros.onix.grimorio.MiniaturaGrimorio
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasPortada
import dev.moros.onix.theme.inicio
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Dónde va el disco y lo escrito, desde debajo del logo. El disco se sale por la derecha y lo escrito se le encima. */
private class MedidasDelPlato(p: PantallaInicio, /** Lo que miden el nombre y lo de arriba de él. */ val alto: Dp) {
    val lado = min(p.ancho * 0.69f, 320.dp)
    val izquierda = p.ancho - lado * 0.79f
    /** Con la letra del celular en grande lo escrito ocupa más y empuja al disco para abajo. */
    val centro = max(lado / 2 + 8.dp, alto + 16.dp)
    val abajo = centro + lado / 2
    /** Lo que camina un disco para que entre el que sigue: justo lo que tarda en salirse entero. */
    val paso = izquierda + lado
    val ancho = p.ancho * 0.6f
}

/**
 * Arriba del Inicio: un disco enorme que se sale por la orilla y gira con la portada en la etiqueta. Se desliza para cambiarlo o se toca uno de los de abajo. El
 * Grimorio es el primero.
 */
@Composable
internal fun CabezaTocadiscos(h: DeHoy, perfil: Perfil) {
    val e = Onix.inicio
    val p = h.pantalla
    val escrito = renglones(14) * 1.5f + renglones(TITULO.grande) * 2.5f + 4.dp
    val m = remember(p, escrito) { MedidasDelPlato(p, escrito) }
    val hoja = LocalHojaDeInicio.current
    val foto = rememberImagenRemota(h.grimorio?.foto, grande = true)
    Column(Modifier.fillMaxWidth().onSizeChanged { hoja?.alto = it.height.toFloat() }) {
        Arriba(perfil, p)
        Box(Modifier.fillMaxWidth().height(m.abajo)) {
            val vuelta by cicloInfinito(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart), "vuelta")
            Cerca(h, 1) { i ->
                Box(Modifier.offset(m.izquierda, m.centro - m.lado / 2).graphicsLayer {
                    val d = h.lugar(i)
                    alpha = if (abs(d) >= 1f) 0f else 1f
                    translationX = d * m.paso.toPx()
                }) {
                    val portada = if (h.esGrimorio(i)) foto else rememberArtwork(h.cancion(i)?.uri, 160.dp)
                    // Rueda hacia donde se va, además de su vuelta.
                    Disco(portada, lacre = h.esGrimorio(i) && foto == null, m.lado) { vuelta - h.lugar(i) * 160f }
                }
            }
            Gestos(h, p.ancho, Modifier.fillMaxSize())
            LoEscrito(h, m, e.texto)
            // En claro, la tinta oscura se perdería donde se le encima al disco: ahí, y solo ahí, va clara.
            if (!e.oscuro) LoEscrito(h, m, e.sobreFoto, Modifier.clearAndSetSemantics {}.drawWithContent {
                val en = h.estado.currentPage
                val discos = Path().apply {
                    for (i in en - 1..en + 1) if (i in 0 until h.total && abs(h.lugar(i)) < 1f) {
                        val x = (m.izquierda + m.lado / 2 + m.paso * h.lugar(i)).toPx()
                        addOval(Rect(Offset(x, m.centro.toPx()), m.lado.toPx() / 2))
                    }
                }
                clipPath(discos) { this@drawWithContent.drawContent() }
            })
            BotonPlay(h, h.enfrente(), Modifier.offset(16.dp, m.centro + 8.dp), 48.dp)
        }
        // Sin internet queda solo el Grimorio: no hay nada que escoger.
        if (h.total > 1 || h.esperando) FilaDeDiscos(h, foto) else Spacer(Modifier.height(8.dp))
        Spacer(Modifier.height(16.dp))
    }
}

/** Qué es, cómo se llama y, junto al botón, de quién es. Al deslizar se va uno y entra el otro. */
@Composable
private fun LoEscrito(h: DeHoy, m: MedidasDelPlato, tinta: Color, modifier: Modifier = Modifier) {
    val o = Onix.current
    val anchoPx = with(LocalDensity.current) { m.ancho.roundToPx() }
    Box(modifier.fillMaxSize()) {
        Cerca(h, 1) { i ->
            Box(Modifier.fillMaxSize().graphicsLayer {
                val d = h.lugar(i)
                alpha = (1f - 2f * abs(d)).coerceIn(0f, 1f)
                translationX = d * 56.dp.toPx()
            }) {
                Column(Modifier.offset(16.dp, m.centro - 8.dp - m.alto).size(m.ancho, m.alto), verticalArrangement = Arrangement.Bottom) {
                    OnixText(if (h.esGrimorio(i)) "Grimorio de hoy" else "Para ti, hoy", size = o.text(14), color = tinta, weight = FontWeight.Medium, align = TextAlign.Start, numerosFijos = false)
                    Spacer(Modifier.height(4.dp))
                    val titulo = h.titulo(i)
                    OnixText(titulo, size = o.text(rememberTamanoDeTitulo(titulo, TITULO, anchoPx, FontWeight.Bold)), color = tinta, weight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                        maxLines = 2, align = TextAlign.Start, numerosFijos = false, alto = 1.08.em, modifier = Modifier.fillMaxWidth())
                }
                Box(Modifier.offset(76.dp, m.centro + 8.dp).size(m.ancho - 60.dp, 48.dp), contentAlignment = Alignment.CenterStart) {
                    OnixText(h.linea(i), size = o.text(14), color = tinta, weight = FontWeight.SemiBold, maxLines = 2, align = TextAlign.Start, numerosFijos = false, alto = 1.2.em)
                }
            }
        }
    }
}

private val TITULO = MedidasTitulo(38, 24, 2)

/** Los discos de hoy en chiquito: el de enfrente va enmarcado. */
@Composable
private fun FilaDeDiscos(h: DeHoy, foto: ImageBitmap?) {
    val e = Onix.inicio
    val alcance = rememberCoroutineScope()
    val lista = rememberLazyListState()
    val en = h.enfrente()
    LaunchedEffect(en) {
        val v = lista.layoutInfo
        val suyo = v.visibleItemsInfo.firstOrNull { it.index == en }
        val seVe = suyo != null && suyo.offset >= 0 && suyo.offset + suyo.size <= v.viewportEndOffset
        if (v.totalItemsCount > 0 && !seVe) lista.animateScrollToItem((en - 3).coerceAtLeast(0))
    }
    LazyRow(Modifier.fillMaxWidth().height(48.dp), lista, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        items(h.total, key = { h.clave(it) }) { i ->
            val si by animateFloatAsState(if (i == en) 1f else 0f, tween(250), label = "enFila")
            val forma = RoundedCornerShape(8.dp)
            Box(
                Modifier.size(40.dp).graphicsLayer { alpha = 0.6f + 0.4f * si }.clip(forma).border(2.dp, e.texto.copy(alpha = si), forma)
                    .semantics { contentDescription = h.titulo(i) }.clickableSinOnda { alcance.launch { h.estado.animateScrollToPage(i) } },
            ) {
                val portada = if (h.esGrimorio(i)) foto else rememberArtwork(h.cancion(i)?.uri, 64.dp)
                if (h.esGrimorio(i) && foto == null) MiniaturaGrimorio(Modifier.fillMaxSize()) else ImagenSuave(portada, Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * Cambia cada hora mientras se ve (y al volver a la app): con la app abierta de un día para otro, el Inicio seguía
 * diciendo "Buenas noches" y la fecha de ayer.
 */
@Composable
private fun rememberHoraDelDia(): Long {
    fun ahora() = Calendar.getInstance().run { get(Calendar.YEAR) * 100_000L + get(Calendar.DAY_OF_YEAR) * 100L + get(Calendar.HOUR_OF_DAY) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    val hora by produceState(ahora(), ciclo) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = ahora()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    return hora
}

/** "Buenas noches", tu nombre (vacío si no lo has puesto) y "Jueves 24 de diciembre". */
internal class Saludo(val saludo: String, val nombre: String, val fecha: String) {
    /** En un solo renglón. */
    val completo = if (nombre.isEmpty()) saludo else "$saludo, $nombre"
}

@Composable
internal fun rememberSaludo(perfil: Perfil): Saludo {
    val hora = rememberHoraDelDia()
    return remember(hora, perfil.nombre) {
        Saludo(
            when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
                in 5..11 -> "Buenos días"
                in 12..18 -> "Buenas tardes"
                else -> "Buenas noches"
            },
            perfil.nombre.trim().substringBefore(' '),
            SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "MX")).format(Date()).replaceFirstChar { it.uppercase() },
        )
    }
}

/** El renglón de arriba: el logo, tu foto y, si el diseño la lleva, la lupa. */
@Composable
internal fun FirmaInicio(perfil: Perfil, onBuscar: (() -> Unit)?, margen: Dp = 16.dp) {
    val e = Onix.inicio
    // La foto se toca en 48 pero mide 40: sin descontar esos 4 quedaba metida respecto a lo de abajo.
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = margen, end = (margen - 4.dp).coerceAtLeast(0.dp)), verticalAlignment = Alignment.CenterVertically) {
        Image(
            painterResource(R.drawable.firma_foster),
            contentDescription = "Foster",
            colorFilter = if (e.oscuro) null else ColorFilter.tint(e.texto),
            // El arranque sube su logo justo aquí: se le dice dónde quedó (y que ya no está al salir).
            modifier = Modifier.height(32.dp).onGloballyPositioned {
                Arranque.destino = it.boundsInWindow()
                Arranque.colorDestino = if (e.oscuro) null else e.texto
            }.graphicsLayer { alpha = if (Arranque.enCurso) 0f else 1f },
        )
        DisposableEffect(Unit) { onDispose { Arranque.destino = null } }
        Spacer(Modifier.weight(1f))
        if (onBuscar != null) {
            ControlSlot(onClick = onBuscar) { Icon(IconosAjustes.lupa, "Buscar", tint = e.texto) }
            Spacer(Modifier.width(8.dp))
        }
        FotoConMenu(perfil, 40.dp)
    }
}

/**
 * La portada chica y ya desenfocada. Achicarla sin desenfocar dejaba cuadros al estirarla a toda la pantalla (cada
 * pixel se volvía un bloque); con el desenfoque hecho aquí, estirarla queda liso en cualquier Android (el `blur` de
 * Compose solo existe desde Android 12) y se calcula una vez por portada.
 */
internal fun luzDesenfocada(original: android.graphics.Bitmap, lado: Int = 64, radio: Int = 6, pasadas: Int = 3): android.graphics.Bitmap {
    val chica = android.graphics.Bitmap.createScaledBitmap(original, lado, lado, true)
    val px = IntArray(lado * lado)
    chica.getPixels(px, 0, lado, 0, 0, lado, lado)
    val tmp = IntArray(px.size)
    // Caja de un lado y luego del otro, varias veces: se parece a un desenfoque gaussiano y cuesta poco.
    repeat(pasadas) {
        cajaBorrosa(px, tmp, lado, radio, horizontal = true)
        cajaBorrosa(tmp, px, lado, radio, horizontal = false)
    }
    return android.graphics.Bitmap.createBitmap(px, lado, lado, android.graphics.Bitmap.Config.ARGB_8888)
}

private fun cajaBorrosa(de: IntArray, a: IntArray, lado: Int, radio: Int, horizontal: Boolean) {
    val n = radio * 2 + 1
    for (fila in 0 until lado) {
        var r = 0; var g = 0; var b = 0
        fun en(i: Int): Int {
            val k = i.coerceIn(0, lado - 1)
            return if (horizontal) de[fila * lado + k] else de[k * lado + fila]
        }
        for (i in -radio..radio) { val c = en(i); r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF }
        for (i in 0 until lado) {
            val destino = if (horizontal) fila * lado + i else i * lado + fila
            a[destino] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            val sale = en(i - radio); val entra = en(i + radio + 1)
            r += ((entra shr 16) and 0xFF) - ((sale shr 16) and 0xFF)
            g += ((entra shr 8) and 0xFF) - ((sale shr 8) and 0xFF)
            b += (entra and 0xFF) - (sale and 0xFF)
        }
    }
}

/**
 * Un vinilo: surcos y brillo quietos (son círculos y la luz no se mueve con el disco); solo la etiqueta gira, que
 * es donde se nota la vuelta.
 */
@Composable
internal fun Disco(etiqueta: ImageBitmap?, lacre: Boolean, lado: Dp, giro: () -> Float) {
    Box(
        Modifier.size(lado).graphicsLayer { shadowElevation = 16.dp.toPx(); shape = CircleShape; clip = true }
            .drawBehind { dibujarSurcos() },
        contentAlignment = Alignment.Center,
    ) {
        val etiquetaLado = lado * 0.38f
        Box(
            Modifier.size(etiquetaLado).graphicsLayer { rotationZ = giro() }.clip(CircleShape)
                .background(if (lacre) ColoresGrimorio.baseSello else TintasPortada.surco)
                .then(if (lacre) Modifier.border(3.dp, ColoresGrimorio.lacre, CircleShape) else Modifier),
        ) {
            if (etiqueta != null) ImagenSuave(etiqueta, Modifier.fillMaxSize())
            else if (lacre) MiniaturaGrimorio(Modifier.fillMaxSize())
        }
        Box(Modifier.size(lado * 0.04f).clip(CircleShape).background(TintasPortada.disco))
    }
}
