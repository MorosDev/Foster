package dev.moros.onix.grimorio

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.theme.Gotica
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.tocableHundido
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val T = TintasGrimorio
private val MX = Locale("es", "MX")
internal val FECHA_LARGA: DateTimeFormatter = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", MX)
internal val FECHA_CORTA: DateTimeFormatter = DateTimeFormatter.ofPattern("d 'de' MMMM", MX)
internal val DIA_Y_FECHA: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", MX)

/** Dibujos de línea en una caja de 24×24. */
internal object DibujosGrimorio {
    const val ATRAS = "M20 12H5M11 5.5L4.5 12l6.5 6.5"
    const val SOBRE = "M3.5 6h17v12h-17zM3.5 6l8.5 7 8.5-7"
    const val ABIERTO = "M3.5 10.5h17V20h-17zM3.5 10.5L12 4l8.5 6.5M3.5 10.5l8.5 6 8.5-6"

    fun de(s: Sello): String = when (s) {
        Sello.PRIMERA_PAGINA -> "M3 6c3-1.5 6-1.5 9 .8 3-2.3 6-2.3 9-.8v12c-3-1.5-6-1.5-9 .8-3-2.3-6-2.3-9-.8zM12 6.8v12"
        Sello.MADRUGADA -> "M19 14.5A8 8 0 0 1 9.5 5a8 8 0 1 0 9.5 9.5z"
        // Una estrella de siete picos, una por página.
        Sello.SEMANA -> buildString {
            for (i in 0..7) {
                val a = i * 3 * 2 * PI / 7
                append(if (i == 0) "M" else "L").append("%.2f %.2f".format(Locale.US, 12 + 9 * sin(a), 12 - 9 * cos(a)))
            }
        }
        Sello.DESCUBRIDOR -> "M2.5 12s3.5-6 9.5-6 9.5 6 9.5 6-3.5 6-9.5 6-9.5-6-9.5-6zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z"
        // Una C: cien en romanos.
        Sello.DIA_100 -> "M17.5 7.5a7 7 0 1 0 0 9"
        // Un sol: una vuelta completa.
        Sello.UN_ANIO -> buildString {
            append("M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z")
            for (i in 0..7) {
                val a = i * PI / 4
                append("M%.1f %.1f".format(Locale.US, 12 + 6.2 * sin(a), 12 - 6.2 * cos(a)))
                append("L%.1f %.1f".format(Locale.US, 12 + 9.5 * sin(a), 12 - 9.5 * cos(a)))
            }
        }
    }

    val atras: ImageVector by lazy { linea(ATRAS) }

    private fun linea(d: String): ImageVector = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).addPath(
        addPathNodes(d), stroke = SolidColor(Color.White), strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}

/** [dibujo] (de [DibujosGrimorio]) como línea suelta, de [tam] de ancho y centrado en [en]. */
internal fun DrawScope.linea(dibujo: Path, en: Offset, tam: Float, color: Color, grosor: Float = 1.6f) {
    val k = tam / 24f
    translate(en.x - tam / 2, en.y - tam / 2) {
        scale(k, Offset.Zero) { drawPath(dibujo, color, style = Stroke(grosor, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

@Composable
internal fun rememberDibujo(d: String): Path = remember(d) { PathParser().parsePathString(d).toPath() }

@Composable
internal fun Dibujo(d: String, color: Color, modifier: Modifier = Modifier) {
    val trazo = rememberDibujo(d)
    Canvas(modifier) { linea(trazo, center, size.minDimension, color, 1.7f) }
}

/**
 * Un lacre: cera que se escurrió un poco (cada [forma] cae distinto, pero siempre igual) con algo grabado: un dibujo o,
 * sin él, la F de Foster.
 */
@Composable
internal fun Lacre(modifier: Modifier, dibujo: String? = null, forma: Int = 1) {
    val medidor = rememberTextMeasurer(1)
    val trazo = dibujo?.let { rememberDibujo(it) }
    Box(
        modifier.drawWithCache {
            val u = size.minDimension / 100f
            val borde = bordeDeCera(forma, u)
            val cera = Brush.radialGradient(0f to T.ceraClara, 0.5f to T.cera, 1f to T.ceraOscura, center = Offset(34 * u, 28 * u), radius = 85 * u)
            val letra = if (trazo != null) null else medidor.measure("F", TextStyle(fontFamily = Gotica, fontSize = (50 * u).toSp(), color = T.ceraOscura))
            onDrawBehind {
                translate(0f, 3 * u) { drawPath(borde, Color.Black.copy(alpha = 0.35f)) }
                drawPath(borde, cera)
                val c = Offset(50 * u, 50 * u)
                drawCircle(T.ceraOscura.copy(alpha = 0.32f), 33 * u, c)
                // Lo grabado lleva su brillo un pelito abajo: así se ve hundido y no pintado.
                val abajo = Offset(0.9f * u, 0.9f * u)
                drawCircle(T.ceraClara.copy(alpha = 0.75f), 33 * u, c + abajo, style = Stroke(1.6f * u))
                drawCircle(T.ceraOscura, 33 * u, c, style = Stroke(1.6f * u))
                if (trazo != null) {
                    linea(trazo, c + abajo * 1.3f, 48 * u, T.ceraClara.copy(alpha = 0.8f), 1.5f)
                    linea(trazo, c, 48 * u, T.ceraOscura, 1.5f)
                } else if (letra != null) {
                    val donde = Offset(c.x - letra.size.width / 2f, c.y - letra.size.height / 2f)
                    drawText(letra, T.ceraClara.copy(alpha = 0.8f), donde + abajo * 1.3f)
                    drawText(letra, T.ceraOscura, donde)
                }
            }
        },
    )
}

private fun bordeDeCera(forma: Int, u: Float): Path {
    val n = 16
    val p = List(n) { i ->
        val a = i * 2 * PI / n
        val r = 45 + 3.6 * sin(i * 2.3 + forma) + 2.6 * sin(i * 4.1 + forma * 3)
        Offset((50 + r * sin(a)).toFloat() * u, (50 - r * cos(a)).toFloat() * u)
    }
    return Path().apply {
        for (i in 0..n) {
            val a = p[i % n]
            val b = p[(i + 1) % n]
            val medio = (a + b) / 2f
            if (i == 0) moveTo(medio.x, medio.y) else quadraticTo(a.x, a.y, medio.x, medio.y)
        }
        close()
    }
}

/** Un tachón de pincel: va donde iría el título de una canción que aún no suena. */
@Composable
internal fun Tachon(ancho: Dp, alto: Dp, fuerza: Float, forma: Int) {
    Canvas(Modifier.size(ancho, alto)) {
        val p = Path()
        fun x(i: Int) = i * size.width / 8
        for (i in 0..8) {
            val y = (1.6f + 1.3f * sin(i * 1.9f + forma)) * size.height / 10
            if (i == 0) p.moveTo(x(i), y) else p.lineTo(x(i), y)
        }
        for (i in 8 downTo 0) p.lineTo(x(i), (8.2f + 1.3f * sin(i * 2.7f + forma * 2)) * size.height / 10)
        p.close()
        drawPath(p, T.hueso.copy(alpha = fuerza))
    }
}

/**
 * El fondo de la rueda: un resplandor vino detrás del aro. En las fechas especiales (Navidad, Día de Muertos, tu
 * aniversario…) va la pintura de ese día, oscurecida para que se lea todo.
 */
@Composable
internal fun FondoDelGrimorio(hoy: LocalDate) {
    val context = LocalContext.current
    val pintura = remember(hoy) { pinturaEspecial(context, hoy) }
    if (pintura != null) {
        PinturaGrimorio(pintura, Modifier.fillMaxSize())
        // Hay pinturas casi blancas: el velo es fuerte para que los números del aro y las palabras se lean sobre cualquiera.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to T.penumbra.copy(alpha = 0.8f), 0.5f to T.penumbra.copy(alpha = 0.84f), 1f to T.noche.copy(alpha = 0.95f))))
    } else {
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0f to T.vino, 0.62f to T.penumbra, 1f to T.noche,
                        center = Offset(size.width / 2, size.width * 0.66f), radius = size.width * 1.05f,
                    ),
                )
            },
        )
    }
}

private fun pinturaEspecial(context: Context, hoy: LocalDate): List<String>? =
    ArteGrimorio.especial(hoy)?.let { listOf("grimorio_fondo_$it") }?.takeIf { ArteGrimorio.drawable(context, it) != 0 }

/** Arriba de cada pantalla: volver, el nombre y, si hace falta, algo a la derecha. */
@Composable
internal fun Encabezado(titulo: String, onBack: () -> Unit, modifier: Modifier = Modifier, derecha: @Composable () -> Unit = { Spacer(Modifier.size(48.dp)) }) {
    Row(modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).tocableHundido(onBack, 0.85f), contentAlignment = Alignment.Center) {
            Icon(DibujosGrimorio.atras, "Volver", tint = T.hueso, modifier = Modifier.size(24.dp))
        }
        OnixText(titulo, size = 22.sp, color = T.hueso, fontOverride = ImFellEnglish, numerosFijos = false, modifier = Modifier.weight(1f))
        derecha()
    }
}

/** Las cinco partes del Grimorio, como palabras: ya no hay nada escondido en un menú. */
enum class Seccion(val nombre: String) { HOY("Hoy"), SELLOS("Sellos"), CAPSULAS("Cápsulas"), RECUERDOS("Recuerdos"), NUMEROS("Números") }

@Composable
internal fun Palabras(elegida: Seccion, onElegir: (Seccion) -> Unit, modifier: Modifier = Modifier) {
    // En dp y no en sp: las cinco van en un solo renglón y con la letra del celular muy grande no cabrían.
    val tam = with(LocalDensity.current) { 17.dp.toSp() }
    Row(modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Seccion.entries.forEach { s ->
            val es = s == elegida
            val punto by animateFloatAsState(if (es) 1f else 0f, tween(220), label = "palabra")
            Box(
                Modifier.height(48.dp).semantics { selected = es; role = Role.Tab }.tocableHundido({ onElegir(s) }, 0.92f)
                    .drawBehind { drawCircle(T.vivo, 3.dp.toPx() * punto, Offset(size.width / 2, size.height - 8.dp.toPx())) }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { OnixText(s.nombre, size = tam, color = if (es) T.hueso else T.apagada, fontOverride = ImFellEnglish, numerosFijos = false) }
        }
    }
}

/** Un botón de papel apenas claro. */
@Composable
internal fun BotonGrimorio(texto: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(T.hueso.copy(alpha = 0.1f))
            .tocableHundido(onClick, 0.95f).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) { OnixText(texto, size = 14.sp, color = T.hueso, weight = FontWeight.SemiBold, numerosFijos = false) }
}

/** Un título en letra antigua. Los nombres largos van más chicos en vez de cortarse. */
@Composable
internal fun TituloAntiguo(texto: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center, tam: TextUnit = tamanoDe(texto)) {
    OnixText(texto, size = tam, color = T.hueso, fontOverride = ImFellEnglish, align = align, maxLines = 2, numerosFijos = false, modifier = modifier)
}

internal fun tamanoDe(nombre: String): TextUnit = when {
    nombre.length <= 16 -> 38.sp
    nombre.length <= 24 -> 30.sp
    else -> 26.sp
}

/** Un renglón de libro de cuentas: qué es, puntitos y cuánto. */
@Composable
internal fun Cuenta(que: String, cuanto: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText(que, size = 15.sp, color = T.hueso, align = TextAlign.Start)
        Canvas(Modifier.weight(1f).height(16.dp).padding(horizontal = 8.dp)) {
            val paso = 5.dp.toPx()
            var x = paso / 2
            while (x < size.width) { drawCircle(T.sepia.copy(alpha = 0.45f), 1.dp.toPx(), Offset(x, size.height - 4.dp.toPx())); x += paso }
        }
        OnixText(cuanto, size = 22.sp, color = T.hueso, fontOverride = ImFellEnglish, align = TextAlign.End, numerosFijos = false)
    }
}

// ───────────────────────── Dibujar en el aro ─────────────────────────

/** Los aros se dibujan en una caja de 344 unidades, con el centro en medio: el mismo dibujo en cualquier pantalla. */
internal const val ANCHO_ARO = 344f

/** Una vuelta fina de [r] unidades. */
internal fun DrawScope.vuelta(r: Float, fuerza: Float, grosor: Float = 1f, color: Color = T.hueso) {
    val u = size.minDimension / ANCHO_ARO
    drawCircle(color.copy(alpha = fuerza), r * u, style = Stroke(grosor * u))
}

/** El punto a [grados] desde arriba (como un reloj) y a [r] unidades del centro. */
internal fun DrawScope.enElAro(grados: Float, r: Float): Offset {
    val u = size.minDimension / ANCHO_ARO
    val a = grados * PI.toFloat() / 180f
    return Offset(center.x + r * u * sin(a), center.y - r * u * cos(a))
}

/** Una raya que sale del centro, de [de] a [a] unidades. */
internal fun DrawScope.raya(grados: Float, de: Float, a: Float, color: Color, grosor: Float, punta: StrokeCap = StrokeCap.Butt) {
    drawLine(color, enElAro(grados, de), enElAro(grados, a), grosor * size.minDimension / ANCHO_ARO, punta)
}

/** Un tramo de vuelta desde [desde] grados (0 = arriba) a lo largo de [cuanto]. */
internal fun DrawScope.tramo(r: Float, desde: Float, cuanto: Float, color: Color, grosor: Float, punta: StrokeCap = StrokeCap.Round) {
    val u = size.minDimension / ANCHO_ARO
    drawArc(
        color, desde - 90f, cuanto, useCenter = false, topLeft = Offset(center.x - r * u, center.y - r * u), size = Size(2 * r * u, 2 * r * u),
        style = Stroke(grosor * u, cap = punta),
    )
}

/** El disco de en medio de los aros, con su orilla de lacre. [lado] = cuánto mide el aro completo. */
@Composable
internal fun DiscoDelAro(lado: Dp, contenido: @Composable () -> Unit) {
    val u = lado / ANCHO_ARO
    Box(
        Modifier.size(u * 224).drawBehind {
            val k = size.minDimension / 224f
            drawCircle(T.noche, 110 * k)
            drawCircle(T.cera, 110.5f * k, style = Stroke(k))
            drawCircle(T.hueso.copy(alpha = 0.4f), 104.5f * k, style = Stroke(k))
        },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(u * 208).clip(androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) { contenido() } }
}
