package dev.moros.onix.grimorio

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.OnixText
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

private val T = TintasGrimorio

/** Lo que se ve de un día en el aro. */
internal enum class Marca { COMPLETA, A_MEDIAS, SIN_ESCUCHAR, SIN_PAGINA }

internal fun marcaDe(p: PaginaGrimorio?): Marca = when (p?.estado) {
    null -> Marca.SIN_PAGINA
    EstadoPagina.ESCUCHADA -> Marca.COMPLETA
    EstadoPagina.A_MEDIAS -> Marca.A_MEDIAS
    EstadoPagina.SIN_ESCUCHAR -> Marca.SIN_ESCUCHAR
}

/** Hasta dónde gira la rueda: de tu primera página al fin del mes que va corriendo. */
internal fun diasDeLaRueda(inicio: LocalDate, hoy: LocalDate): IntRange =
    inicio.toEpochDay().toInt()..maxOf(hoy, inicio).let { YearMonth.from(it).atEndOfMonth() }.toEpochDay().toInt()

/** Cuánto está girado el aro de [mes] con la rueda en [pos] (días): el día de arriba queda derecho. */
internal fun giroDelMes(mes: YearMonth, pos: Float): Float = -(pos - mes.atDay(1).toEpochDay()) * 360f / mes.lengthOfMonth()

/** Los días que caben en una vuelta donde va la rueda (los del mes de arriba). */
internal fun diasDeLaVuelta(pos: Float): Int = LocalDate.ofEpochDay(pos.roundToInt().toLong()).lengthOfMonth()

/** Una pantalla de la rueda: el encabezado, el aro (del tamaño que deje el alto) y debajo lo que se lee. */
@Composable
internal fun PantallaDeAro(
    onBack: () -> Unit,
    titulo: String = "Grimorio",
    derecha: @Composable () -> Unit = { Spacer(Modifier.size(48.dp)) },
    aro: @Composable (lado: Dp) -> Unit,
    debajo: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        // Lo de abajo (nombre, dos renglones y un botón) necesita unos 200; en un celular chico el aro cede.
        val lado = min(min(maxWidth - 16.dp, maxHeight - 56.dp - 16.dp - 200.dp), 440.dp).coerceAtLeast(216.dp)
        // Si sobra alto, una parte va arriba del aro (igual en todas las secciones: el aro no brinca al cambiar de una a otra).
        val aire = ((maxHeight - 56.dp - lado - 16.dp - 200.dp) * 0.4f).coerceIn(0.dp, 48.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Encabezado(titulo, onBack, derecha = derecha)
            Spacer(Modifier.height(aire))
            Box(Modifier.size(lado), contentAlignment = Alignment.Center) { aro(lado) }
            Spacer(Modifier.height(16.dp))
            debajo()
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** La entrada: el mes es un aro grabado que se gira con el dedo, y en medio está el artista del día. */
@Composable
internal fun HoyEnLaRueda(
    rueda: Rueda,
    paginas: List<PaginaGrimorio>,
    inicio: LocalDate,
    onAbrir: (PaginaGrimorio) -> Unit,
    onBack: () -> Unit,
    derecha: @Composable () -> Unit,
) {
    val hoy = Grimorio.hoy()
    val porDia = remember(paginas) { paginas.associateBy { it.fecha } }
    val dia = LocalDate.ofEpochDay(rueda.lugar.toLong())
    val pagina = porDia[dia.toString()]
    GolpecitosDeLaRueda(rueda)
    PantallaDeAro(
        onBack, derecha = derecha,
        aro = { lado ->
            val abrir = { if (pagina != null) onAbrir(pagina) }
            Box(
                Modifier.fillMaxSize()
                    .semantics(mergeDescendants = true) {
                        val r = diasDeLaRueda(inicio, hoy)
                        contentDescription = "Días del Grimorio"
                        stateDescription = dia.format(DIA_Y_FECHA)
                        progressBarRangeInfo = ProgressBarRangeInfo(rueda.lugar.toFloat(), r.first.toFloat()..r.last.toFloat(), (r.last - r.first - 1).coerceAtLeast(0))
                        setProgress { rueda.irA(it.roundToInt()); true }
                        onClick("Abrir la página") { abrir(); pagina != null }
                    }
                    .giraLaRueda(rueda, { diasDeLaVuelta(rueda.pos) }, onDisco = abrir) { rueda.irA(lugarEn(it, rueda.pos, diasDeLaVuelta(rueda.pos))) },
                contentAlignment = Alignment.Center,
            ) {
                val mes by remember(rueda) { derivedStateOf { YearMonth.from(LocalDate.ofEpochDay(rueda.lugar.toLong())) } }
                // Al pasar del 1 hacia atrás se entra al mes anterior: arriba el paso es parejo y lo demás del aro se funde.
                Crossfade(mes, animationSpec = tween(260), label = "mes") { m ->
                    val marcas = remember(m, porDia) { List(m.lengthOfMonth()) { marcaDe(porDia[m.atDay(it + 1).toString()]) } }
                    AroDelMes(m, marcas, hoy, Modifier.fillMaxSize().graphicsLayer { rotationZ = giroDelMes(m, rueda.pos) })
                }
                DiscoDelAro(lado) {
                    val artista = remember(pagina?.fecha, pagina?.artista) { pagina?.let { artistaDelDia(it) } }
                    val grabado = if (pagina != null) rememberGrabado(artista, dia) else null
                    // Mientras gira (o si no hay foto) se ve el lacre: el disco nunca se queda vacío.
                    val lacre by animateFloatAsState(if (grabado == null) 1f else 0f, tween(260), label = "lacre")
                    Lacre(Modifier.size(lado / ANCHO_ARO * 96).graphicsLayer { alpha = lacre })
                    Grabado(grabado, T.hueso, artista, Modifier.fillMaxSize())
                }
                Lacre(Modifier.align(Alignment.TopCenter).offset(y = -lado / ANCHO_ARO * 12).size(lado / ANCHO_ARO * 28), forma = 3)
            }
        },
    ) {
        val artista = pagina?.let { artistaDelDia(it) }
        TituloAntiguo(
            when {
                pagina != null -> artista ?: "Página ${pagina.numero}"
                dia == hoy -> "Preparándose"
                dia.isAfter(hoy) -> "Sin escribir"
                else -> "Sin página"
            },
            Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(4.dp))
        OnixText("Página ${dia.dayOfYear} · ${dia.format(DIA_Y_FECHA)}", size = 15.sp, color = T.sepia, numerosFijos = false)
        Spacer(Modifier.height(4.dp))
        OnixText(
            when {
                pagina == null && dia == hoy -> "Tu página de hoy se está armando."
                pagina == null && dia.isAfter(hoy) -> "Se escribe ese día a las 5 de la mañana."
                pagina == null -> "Ese día no se escribió."
                pagina.estado == EstadoPagina.ESCUCHADA -> "Página completa"
                pagina.estado == EstadoPagina.A_MEDIAS -> "${pagina.hechas} de ${pagina.entradas.size} escuchadas"
                else -> "Sin escuchar · ${pagina.entradas.size} canciones"
            } + if (pagina != null && dia == inicio) " · tu primera página" else "",
            size = 15.sp, color = T.sepia, numerosFijos = false,
        )
        if (pagina != null) {
            Spacer(Modifier.height(16.dp))
            BotonGrimorio("Abrir la página") { onAbrir(pagina) }
        }
    }
}

/**
 * El aro de un mes: un número por día y debajo su marca (llena = completa, media = a medias, hueca = sin escuchar, raya =
 * sin página). Se dibuja una vez y para girarlo solo se gira la capa.
 */
@Composable
private fun AroDelMes(mes: YearMonth, marcas: List<Marca>, hoy: LocalDate, modifier: Modifier) {
    val medidor = rememberTextMeasurer(0)
    Box(
        modifier.drawWithCache {
            val u = size.minDimension / ANCHO_ARO
            val estilo = TextStyle(fontFamily = ImFellEnglish, fontSize = (16 * u).toSp())
            val numeros = marcas.indices.map { medidor.measure("${it + 1}", estilo) }
            val porDia = 360f / marcas.size
            onDrawBehind {
                vuelta(168f, 0.55f, 1.4f)
                vuelta(164f, 0.25f)
                vuelta(136f, 0.45f)
                vuelta(117f, 0.3f)
                marcas.forEachIndexed { i, m ->
                    rotate(i * porDia) {
                        val n = numeros[i]
                        drawText(n, if (mes.atDay(i + 1).isAfter(hoy)) T.hueso.copy(alpha = 0.4f) else T.hueso, Offset(center.x - n.size.width / 2f, center.y - 145 * u - n.firstBaseline))
                        val aqui = Offset(center.x, center.y - 127 * u)
                        when (m) {
                            Marca.COMPLETA -> drawCircle(T.vivo, 4.5f * u, aqui)
                            Marca.A_MEDIAS -> {
                                drawCircle(T.vivo, 4 * u, aqui, style = Stroke(1.6f * u))
                                drawArc(T.vivo, 90f, 180f, true, aqui - Offset(4 * u, 4 * u), androidx.compose.ui.geometry.Size(8 * u, 8 * u))
                            }
                            Marca.SIN_ESCUCHAR -> drawCircle(T.apagada, 4 * u, aqui, style = Stroke(1.4f * u))
                            Marca.SIN_PAGINA -> drawLine(T.apagada, aqui - Offset(0f, 4 * u), aqui + Offset(0f, 4 * u), 1.2f * u)
                        }
                    }
                    raya((i + 0.5f) * porDia, 112f, 117f, T.hueso.copy(alpha = 0.4f), 1f)
                }
            }
        },
    )
}
