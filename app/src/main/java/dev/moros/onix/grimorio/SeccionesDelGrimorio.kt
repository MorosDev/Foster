package dev.moros.onix.grimorio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Capsula
import dev.moros.onix.data.CapsulaStore
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Estadisticas
import dev.moros.onix.data.Periodo
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Resumen
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.haceUnAnio
import dev.moros.onix.data.olvidadas
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.ArtThumb
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.clickableSinOnda
import dev.moros.onix.ui.toqueSinOnda
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle as EstiloDeMes
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val T = TintasGrimorio

private fun diaDe(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

/** Lo que va escrito en medio de un aro. Se mide con el aro ([lado]) y no con la letra del celular: si no, se saldría de él. */
@Composable
private fun EnMedio(lado: Dp, grande: String, abajo: String, tam: Float = 44f) {
    val u = lado / ANCHO_ARO
    with(LocalDensity.current) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            OnixText(grande, size = (u * tam).toSp(), color = T.hueso, fontOverride = ImFellEnglish, numerosFijos = false)
            if (abajo.isNotEmpty()) {
                OnixText(abajo, size = max(u * 13, 11.dp).toSp(), color = T.sepia, maxLines = 2, numerosFijos = false, modifier = Modifier.widthIn(max = u * 144))
            }
        }
    }
}

// ───────────────────────── Sellos ─────────────────────────

/** Los sellos en su propia rueda: el de arriba es el elegido y el aro de adentro dice cuánto llevas de él. */
@Composable
internal fun Sellos(meta: MetaGrimorio, onBack: () -> Unit) {
    val todos = Sello.entries
    val rueda = rememberRueda(remember { todos.indexOfFirst { it.id !in meta.sellos }.coerceAtLeast(0) }) { null }
    val i = Math.floorMod(rueda.lugar, todos.size)
    val s = todos[i]
    val ganado = meta.sellos[s.id]
    val avance = if (ganado != null) null else remember(s) { Grimorio.avance(s) }
    val lleno by animateFloatAsState(avance?.let { (it.first / it.second.toFloat()).coerceIn(0f, 1f) } ?: 0f, tween(500), label = "avance")
    GolpecitosDeLaRueda(rueda)
    PantallaDeAro(
        onBack,
        aro = { lado ->
            val u = lado / ANCHO_ARO
            Box(
                Modifier.fillMaxSize()
                    .drawBehind {
                        vuelta(168f, 0.55f, 1.4f)
                        vuelta(164f, 0.25f)
                        vuelta(80f, 0.3f)
                        repeat(60) { k -> raya(k * 6f, 164f, if (k % 5 == 0) 155f else 160f, T.hueso.copy(alpha = 0.45f), 1f) }
                        if (lleno > 0f) tramo(80f, 0f, 360f * lleno, T.vivo, 4f)
                    }
                    .giraLaRueda(rueda, { todos.size }, onDisco = {}) { rueda.irA(lugarEn(it, rueda.pos, todos.size)) },
                contentAlignment = Alignment.Center,
            ) {
                todos.forEachIndexed { k, uno ->
                    // Se mueven en su capa: girar no vuelve a armar ni a dibujar los lacres, y ninguno queda de cabeza.
                    Box(
                        Modifier.size(u * 72)
                            .graphicsLayer {
                                val lejos = porLoCorto((k - rueda.pos) * 360f / todos.size)
                                val a = lejos * PI.toFloat() / 180f
                                translationX = (u * 119).toPx() * sin(a)
                                translationY = -(u * 119).toPx() * cos(a)
                                val cerca = (1f - abs(lejos) / 60f).coerceIn(0f, 1f)
                                scaleX = 1f + 0.16f * cerca
                                scaleY = scaleX
                                alpha = 0.85f + 0.15f * cerca
                            }
                            .semantics(mergeDescendants = true) { contentDescription = uno.nombre; onClick { rueda.irA(rueda.lugar + Math.floorMod(k - rueda.lugar, todos.size)); true } },
                        contentAlignment = Alignment.Center,
                    ) { if (uno.id in meta.sellos) Lacre(Modifier.size(u * 64), DibujosGrimorio.de(uno), k + 1) else SelloQueFalta(uno, Modifier.size(u * 60)) }
                }
                when {
                    ganado != null -> EnMedio(lado, "Ganado", diaDe(ganado).format(FECHA_CORTA), 24f)
                    avance != null -> EnMedio(lado, "${avance.first}", "de ${avance.second}", 40f)
                    else -> EnMedio(lado, "Aún no", "", 24f)
                }
            }
        },
    ) {
        TituloAntiguo(s.nombre, Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(4.dp))
        OnixText(s.condicion, size = 15.sp, color = T.sepia, maxLines = 2, numerosFijos = false, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(4.dp))
        OnixText("${todos.count { it.id in meta.sellos }} de ${todos.size} sellos ganados", size = 15.sp, color = T.sepia, numerosFijos = false)
    }
}

/** El hueco de un sello que todavía no se gana. */
@Composable
private fun SelloQueFalta(s: Sello, modifier: Modifier) {
    val trazo = rememberDibujo(DibujosGrimorio.de(s))
    Canvas(modifier) {
        val u = size.minDimension / 60f
        drawCircle(T.penumbra.copy(alpha = 0.7f), 29 * u)
        drawCircle(T.apagada, 29 * u, style = Stroke(1.5f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 3 * u))))
        linea(trazo, center, 24 * u, T.apagada)
    }
}

// ───────────────────────── Cápsulas ─────────────────────────

/** Cuánto lleva cerrándose el aro de una cápsula: de 0 (recién sellada) a 1 (el día en que se abre). */
internal fun avanceDeCapsula(c: Capsula, ahora: Long): Float = if (c.abre <= c.creada) 1f else ((ahora - c.creada) / (c.abre - c.creada).toFloat()).coerceIn(0f, 1f)

/** Días que faltan según el calendario: sellada anoche para dentro de una semana, hoy dice 6, igual que su fecha. */
internal fun diasQueFaltan(c: Capsula, ahora: Long): Int = ChronoUnit.DAYS.between(diaDe(ahora), diaDe(c.abre)).toInt().coerceAtLeast(0)

private fun dias(n: Int) = when (n) { 0 -> "Hoy"; 1 -> "1 día"; else -> "$n días" }

/** Las cápsulas: un aro por cada una de las próximas, que se va cerrando; cuando se cierra, la cápsula se abre. */
@Composable
internal fun Capsulas(porId: Map<Long, Song>, onPlay: (List<Song>, Int) -> Unit, onSellar: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val capsulas by remember { CapsulaStore.get(context) }.capsulas.collectAsState()
    val ahora = System.currentTimeMillis()
    val abiertas = capsulas.filter { it.abre <= ahora }.sortedByDescending { it.abre }
    val selladas = capsulas.filter { it.abre > ahora }.sortedBy { it.abre }
    PantallaDeAro(
        onBack,
        aro = { lado ->
            val sobre = rememberDibujo(DibujosGrimorio.SOBRE)
            Canvas(Modifier.fillMaxSize()) {
                val u = size.minDimension / ANCHO_ARO
                vuelta(168f, 0.4f)
                repeat(12) { raya(it * 30f, 168f, 160f, T.hueso.copy(alpha = 0.5f), 1f) }
                val cerca = selladas.take(3)
                val radios = when (cerca.size) { 0 -> listOf(142f); 1 -> listOf(142f); 2 -> listOf(142f, 108f); else -> listOf(146f, 121f, 96f) }
                radios.forEach { vuelta(it, 0.16f, 2f) }
                cerca.forEachIndexed { i, c ->
                    val va = avanceDeCapsula(c, ahora)
                    val color = if (i == 0) T.vivo else T.sepia
                    if (va > 0.004f) tramo(radios[i], 0f, 360f * va, color, 5f)
                    val en = enElAro(360f * va, radios[i])
                    drawCircle(T.penumbra, 17 * u, en)
                    linea(sobre, en, 22 * u, T.hueso)
                }
            }
            if (selladas.isEmpty()) EnMedio(lado, "Ninguna", "sellada por ahora", 28f)
            else {
                val faltan = diasQueFaltan(selladas.first(), ahora)
                EnMedio(lado, dias(faltan), if (faltan == 0) "se abre la próxima" else "para la próxima", if (selladas.size > 2) 32f else 44f)
            }
        },
    ) {
        if (capsulas.isEmpty()) {
            OnixText(
                "Guarda una canción con una nota y elige cuándo volver a encontrártela. Hasta ese día no dice cuál es.",
                size = 15.sp, color = T.sepia, maxLines = 4, numerosFijos = false, modifier = Modifier.padding(horizontal = 32.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
        selladas.forEachIndexed { i, c ->
            RenglonDeCapsula(DibujosGrimorio.SOBRE, if (i == 0) T.vivo else T.sepia, diaDe(c.abre).format(FECHA_LARGA), "La cerraste el ${diaDe(c.creada).format(FECHA_CORTA)}", dias(diasQueFaltan(c, ahora)))
        }
        if (abiertas.isNotEmpty()) Subtitulo("Ya se abrieron")
        abiertas.forEach { c ->
            val cancion = porId[c.cancionId]
            RenglonDeCapsula(
                DibujosGrimorio.ABIERTO, T.hueso, c.titulo, listOf(c.artista, if (c.nota.isBlank()) "" else "«${c.nota}»").filter { it.isNotBlank() }.joinToString("\n"), "",
                onClick = if (cancion != null) ({ onPlay(listOf(cancion), 0) }) else null,
            )
        }
        Spacer(Modifier.height(16.dp))
        BotonGrimorio("Sellar una canción", onClick = onSellar)
    }
}

@Composable
private fun RenglonDeCapsula(dibujo: String, color: Color, titulo: String, abajo: String, derecha: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (onClick != null) Modifier.clickableSinOnda(onClick) else Modifier).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dibujo(dibujo, color, Modifier.size(24.dp))
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = 21.sp, color = T.hueso, fontOverride = ImFellEnglish, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(abajo, size = 13.sp, color = T.sepia, align = TextAlign.Start, maxLines = 6, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        if (derecha.isNotEmpty()) {
            Spacer(Modifier.width(16.dp))
            OnixText(derecha, size = 13.sp, color = T.sepia, numerosFijos = false)
        }
    }
}

@Composable
private fun Subtitulo(texto: String, abajo: String = "") {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)) {
        OnixText(texto, size = 26.sp, color = T.hueso, fontOverride = ImFellEnglish, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        if (abajo.isNotEmpty()) OnixText(abajo, size = 14.sp, color = T.sepia, align = TextAlign.Start, maxLines = 3, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

// ───────────────────────── Recuerdos ─────────────────────────

/** [hace] = lo que sonaba hace un año; [olvidadas] = tuyas que no suenan desde hace mucho. */
private class LoRecordado(val hace: List<Song>, val olvidadas: List<Song>)

/**
 * Recuerdos: la única hoja impresa al revés, rojo sobre negro. Arriba, el artista de lo que sonaba hace un año; mientras no
 * haya un año de escuchas, el de las olvidadas, que entonces pasan al frente.
 */
@Composable
internal fun Recuerdos(porId: Map<Long, Song>, biblioteca: List<Song>, onPlay: (List<Song>, Int) -> Unit, onSongMenu: (Song) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val hoy = Grimorio.hoy()
    val datos by produceState<LoRecordado?>(null, biblioteca) {
        val registro = PlayLog(context).all()
        value = withContext(Dispatchers.Default) { LoRecordado(haceUnAnio(registro, porId), olvidadas(registro, biblioteca)) }
    }
    val lista = rememberLazyListState()
    val d = datos
    Box(Modifier.fillMaxSize().drawBehind { drawRect(T.noche) }) {
        if (d != null) {
            val portada = d.hace.firstOrNull() ?: d.olvidadas.firstOrNull()
            val artista = portada?.let { artistaPrincipal(it.artist) }?.takeIf { it.isNotBlank() }
            LazyColumn(Modifier.fillMaxSize(), state = lista) {
                item(key = "lamina") {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        Grabado(rememberGrabado(artista, hoy), T.vivo, artista, Modifier.fillMaxWidth().height(maxWidth * 0.9f))
                        // La lámina termina como en el papel, pero arriba se apaga para que se vea la flecha.
                        Box(Modifier.fillMaxWidth().height(maxWidth * 0.9f).drawBehind { drawRect(Brush.verticalGradient(listOf(T.noche.copy(alpha = 0.7f), Color.Transparent), endY = 112.dp.toPx())) })
                    }
                }
                if (d.hace.isNotEmpty()) {
                    item(key = "hace") { TituloDeLamina("Hace un año", "Esto sonaba por el ${hoy.minusYears(1).format(FECHA_LARGA)}") }
                    items(d.hace, key = { "h${it.id}" }) { s -> FilaRecuerdo(s, { onPlay(d.hace, d.hace.indexOf(s)) }, { onSongMenu(s) }) }
                    if (d.olvidadas.isNotEmpty()) item(key = "olvidadas") { Subtitulo("Olvidadas", "Las tienes, pero no suenan desde hace mucho") }
                } else if (d.olvidadas.isNotEmpty()) {
                    item(key = "olvidadas") { TituloDeLamina("Olvidadas", "Las tienes, pero no suenan desde hace mucho") }
                }
                items(d.olvidadas, key = { "o${it.id}" }) { s -> FilaRecuerdo(s, { onPlay(d.olvidadas, d.olvidadas.indexOf(s)) }, { onSongMenu(s) }) }
                if (d.hace.isEmpty()) {
                    item(key = "falta") {
                        if (d.olvidadas.isEmpty()) TituloDeLamina("Aún no hay recuerdos", AUN_SIN_UN_ANIO) else Subtitulo("Hace un año", AUN_SIN_UN_ANIO)
                    }
                }
                item(key = "fin") { Spacer(Modifier.height(24.dp)) }
            }
        }
        EncabezadoFlotante("", lista, onBack)
    }
}

private const val AUN_SIN_UN_ANIO = "Cuando lleves un año escuchando con Foster, aquí saldrá lo que sonaba por estas fechas."

@Composable
private fun TituloDeLamina(titulo: String, abajo: String) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
        TituloAntiguo(titulo, Modifier.fillMaxWidth(), TextAlign.Start, 36.sp)
        Spacer(Modifier.height(4.dp))
        OnixText(abajo, size = 14.sp, color = T.sepia, align = TextAlign.Start, maxLines = 3, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun FilaRecuerdo(s: Song, onClick: () -> Unit, onLong: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).toqueSinOnda(onClick, onLong).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtThumb(s, 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(s.title, size = 15.sp, color = T.hueso, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(s.artist, size = 13.sp, color = T.sepia, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ───────────────────────── Números ─────────────────────────

/** "10 p. m." */
internal fun horaDicha(h: Int): String = "${(h + 11) % 12 + 1} ${if (h < 12) "a. m." else "p. m."}"

/** Cuánto tiempo, en corto: en medio del reloj no cabe "53 h 12 min". */
internal fun tiempoCorto(ms: Long): String = (ms / 60_000).let { if (it >= 60) "${it / 60} h" else "$it min" }

/** Los números del mes: un reloj de 24 horas con lo que escuchas en cada una, y debajo las cuentas. */
@Composable
internal fun Numeros(paginas: List<PaginaGrimorio>, onEstadisticas: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val resumen by produceState<Resumen?>(null) {
        val registro: List<Escucha> = PlayLog(context).all()
        value = withContext(Dispatchers.Default) { Estadisticas.resumen(registro, Periodo.MES) }
    }
    val mes = LocalDate.now().month.getDisplayName(EstiloDeMes.FULL, Locale("es", "MX"))
    val r = resumen
    val crece by animateFloatAsState(if (r != null) 1f else 0f, tween(700), label = "reloj")
    val pico = r?.porHora?.let { h -> h.indices.maxByOrNull { h[it] }?.takeIf { h[it] > 0 } }
    PantallaDeAro(
        onBack,
        aro = { lado ->
            RelojDeHoras(r?.porHora ?: LongArray(24), pico, { crece }, Modifier.fillMaxSize())
            if (r != null) EnMedio(lado, tiempoCorto(r.ms), "en $mes", 40f)
        },
    ) {
        if (r != null) {
            if (pico != null) Cuenta("A qué hora escuchas más", horaDicha(pico))
            Cuenta("Páginas completas", "${paginas.count { it.estado == EstadoPagina.ESCUCHADA }} de ${paginas.size}")
            val racha = remember(paginas) { rachaDePaginas(paginas).mejor }
            if (racha > 0) Cuenta("Mejor racha", if (racha == 1) "1 página" else "$racha seguidas")
            r.topArtistas.firstOrNull()?.let { Cuenta("Quien más sonó", it.nombre) }
            Spacer(Modifier.height(16.dp))
            BotonGrimorio("Todas tus estadísticas", onClick = onEstadisticas)
        }
    }
}

@Composable
private fun RelojDeHoras(porHora: LongArray, pico: Int?, crece: () -> Float, modifier: Modifier) {
    val medidor = rememberTextMeasurer(0)
    Box(
        modifier.drawWithCache {
            val u = size.minDimension / ANCHO_ARO
            val estilo = TextStyle(fontFamily = ImFellEnglish, fontSize = (15 * u).toSp(), color = T.sepia)
            val medianoche = medidor.measure("12 a. m.", estilo)
            val mediodia = medidor.measure("12 p. m.", estilo)
            val mayor = (porHora.maxOrNull() ?: 0L).coerceAtLeast(1L)
            onDrawBehind {
                vuelta(86f, 0.4f)
                porHora.forEachIndexed { h, min ->
                    val largo = (4f + 52f * min / mayor) * crece()
                    if (largo > 0f) raya(h * 15f, 92f, 92f + largo, if (h == pico) T.vivo else T.hueso.copy(alpha = 0.7f), 9f, StrokeCap.Round)
                }
                drawText(medianoche, topLeft = Offset(center.x - medianoche.size.width / 2f, center.y - 170 * u))
                drawText(mediodia, topLeft = Offset(center.x - mediodia.size.width / 2f, center.y + 170 * u - mediodia.size.height))
            }
        },
    )
}

// ───────────────────────── Cerrado ─────────────────────────

/** Antes de abrirse: una raya por minuto de los que faltan, que se van pintando con la música. */
@Composable
internal fun Cerrado(onBack: () -> Unit) {
    val minutos by Grimorio.minutos.collectAsState()
    val total = Grimorio.MINUTOS_PARA_ABRIR
    val van = minutos.coerceAtMost(total)
    PantallaDeAro(
        onBack,
        aro = { lado ->
            Canvas(Modifier.fillMaxSize()) {
                vuelta(168f, 0.4f)
                repeat(total) { i ->
                    raya(i * 360f / total, 162f, if (i % 10 == 0) 140f else 148f, if (i < van) T.vivo else T.hueso.copy(alpha = 0.3f), 2.4f, StrokeCap.Round)
                }
            }
            DiscoDelAro(lado) {
                val context = LocalContext.current
                val hay = remember { ArteGrimorio.drawable(context, ArteGrimorio.cerrado) != 0 }
                if (hay) PinturaDelCerrado() else Lacre(Modifier.size(lado / ANCHO_ARO * 96))
            }
        },
    ) {
        TituloAntiguo("Aún está cerrado", Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(4.dp))
        OnixText("Llevas $van de $total minutos de música.", size = 15.sp, color = T.sepia, numerosFijos = false)
        Spacer(Modifier.height(4.dp))
        OnixText(if (total - van == 1) "Con uno más se abre tu primera página." else "Con ${total - van} más se abre tu primera página.", size = 15.sp, color = T.sepia, numerosFijos = false)
    }
}

@Composable
private fun PinturaDelCerrado() {
    val context = LocalContext.current
    val id = remember { ArteGrimorio.drawable(context, ArteGrimorio.cerrado) }
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(id), null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        alignment = androidx.compose.ui.BiasAlignment(-0.06f, -1f), modifier = Modifier.fillMaxSize(),
    )
}
