package dev.moros.onix.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.Dj
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.SOBRE_FUERTE
import dev.moros.onix.theme.TintasDeInicio
import dev.moros.onix.theme.TintasDeMix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tintasDeInicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Lo que va en la hoja del Tocadiscos: los accesos en cuadros, los mixes con su dibujo y Rolo sin tarjeta.
 */

// ── Accesos ──

private const val FILAS_DE_ACCESOS = 2

/** Los accesos de tres en tres y dos filas por página: las fotos dicen qué es cada uno, así que van sin título de sección. Un artista es un círculo. */
@Composable
internal fun AccesosEnCuadros(accesos: List<Acceso>, onAbrir: (Acceso) -> Unit) {
    val orilla = orillaInicio()
    // Dos renglones.
    val nombre = renglones(13) * 2.8f
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        val columnas = if (maxWidth >= 600.dp) 6 else 3
        val lado = (maxWidth - orilla * 2 - HUECO_DE_ACCESOS * (columnas - 1)) / columnas
        val paginas = remember(accesos, columnas) { accesos.chunked(columnas * FILAS_DE_ACCESOS).take(3) }
        val estado = rememberPagerState { paginas.size }
        // Alto fijo: la última página, aunque traiga menos, no brinca.
        val filas = (paginas.first().size + columnas - 1) / columnas
        Column {
            HorizontalPager(estado, Modifier.fillMaxWidth().height((lado + 8.dp + nombre) * filas + 16.dp * (filas - 1)), verticalAlignment = Alignment.Top) { p ->
                Column(Modifier.padding(horizontal = orilla), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    paginas[p].chunked(columnas).forEach { fila ->
                        Row(horizontalArrangement = Arrangement.spacedBy(HUECO_DE_ACCESOS)) { fila.forEach { a -> AccesoEnCuadro(a, lado, nombre) { onAbrir(a) } } }
                    }
                }
            }
            if (paginas.size > 1) Puntos(paginas.size, estado.currentPage, Modifier.padding(top = 16.dp))
        }
    }
}

private val HUECO_DE_ACCESOS = 12.dp

@Composable
private fun AccesoEnCuadro(a: Acceso, lado: Dp, nombre: Dp, onClick: () -> Unit) {
    val redondo = a is Acceso.DeArtista
    Column(Modifier.width(lado).tocableHundido(onClick, 0.96f)) {
        FotoAcceso(a, lado, Modifier.size(lado).clip(if (redondo) CircleShape else RoundedCornerShape(8.dp)))
        Spacer(Modifier.height(8.dp))
        OnixText(a.nombre, size = Onix.current.text(13), color = Onix.inicio.texto, weight = FontWeight.SemiBold, maxLines = 2, align = if (redondo) TextAlign.Center else TextAlign.Start,
            numerosFijos = false, alto = 1.25.em, modifier = Modifier.fillMaxWidth().height(nombre))
    }
}

/** En qué página vas. */
@Composable
internal fun Puntos(cuantos: Int, en: Int, modifier: Modifier = Modifier) {
    val e = Onix.inicio
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(cuantos) { i ->
            val ancho by animateDpAsState(if (i == en) 16.dp else 6.dp, label = "punto")
            Box(Modifier.padding(horizontal = 3.dp).size(ancho, 6.dp).clip(CircleShape).background(if (i == en) e.texto else e.linea))
        }
    }
}

// ── Mixes ──

private val LADO_DE_MIX = 152.dp

/** Los mixes en dos filas de cuadros. Cada uno se hace con sus propias portadas y el color que sale de ellas, acomodadas según de qué va: se distinguen sin leerlos. */
@Composable
internal fun MixesEnCuadros(d: MixesAfuera) {
    val filas = if (d.mixes.size > 2) 2 else 1
    LazyHorizontalGrid(
        GridCells.Fixed(filas), Modifier.fillMaxWidth().height(LADO_DE_MIX * filas + 8.dp * (filas - 1)), contentPadding = PaddingValues(horizontal = orillaInicio()),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { items(d.mixes, key = { it.id }) { m -> MixEnCuadro(m) { d.abrir(m) } } }
}

@Composable
internal fun MixEnCuadro(m: Mix, abrir: () -> Unit) {
    val tintas = tintasDeMix(m)
    Box(Modifier.size(LADO_DE_MIX).clip(RoundedCornerShape(12.dp)).background(tintas.boton).tocableHundido(abrir, 0.96f)) {
        when (m.id.substringBefore(':')) {
            "lotuyo" -> DeCuatro(m, tintas)
            "hora" -> DeLaHora(m)
            "semana" -> DeTiras(m)
            "internet" -> DeDisco(m)
            "nuevas" -> DeEscalera(m)
            "poco" -> DeAPenas(m)
            "rescate" -> DeRescate(m)
            "artista" -> DeArtista(m)
            else -> DeFoto(m)
        }
    }
}

/** El color de su primera portada. Van oscuras en cualquier tema, como la portada de un disco. */
@Composable
private fun tintasDeMix(m: Mix): TintasDeInicio {
    val chica = rememberArtwork(portadasDe(m, 1).firstOrNull()?.uri, 48.dp)
    val color by produceState<Color?>(null, chica) { value = chica?.let { withContext(Dispatchers.Default) { colorDominante(it) } } }
    return remember(color) { tintasDeInicio(color, true) }
}

/** El nombre abajo: uno corto va grande. */
@Composable
private fun BoxScope.NombreDeMix(m: Mix, grande: Int = 17) = OnixText(
    m.nombre, size = Onix.current.text(if (m.nombre.length > 18) minOf(grande, 15) else grande), color = TintasDeMix.claro, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, maxLines = 3,
    align = TextAlign.Start, numerosFijos = false, alto = 1.12.em, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp),
)

/** Para que el nombre se lea encima de cualquier portada. */
@Composable
private fun SombraDeNombre(desde: Float = 0.4f) =
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(desde to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.8f))))

/** Lo tuyo: sus cuatro portadas y una banda con el nombre. */
@Composable
private fun BoxScope.DeCuatro(m: Mix, tintas: TintasDeInicio) {
    val cuatro = portadasDe(m, 4)
    Column(Modifier.fillMaxSize()) {
        for (f in 0..1) Row(Modifier.fillMaxWidth().weight(1f)) {
            for (c in 0..1) cuatro.getOrNull(f * 2 + c)?.let { PortadaPlana(it, 104.dp, Modifier.weight(1f).fillMaxHeight()) }
        }
        Box(Modifier.fillMaxWidth().background(tintas.barra)) { NombreDeMix(m) }
    }
}

/** Encontradas en internet: un disco que se asoma. */
@Composable
private fun BoxScope.DeDisco(m: Mix) {
    Box(Modifier.offset(40.dp, (-40).dp)) { Disco(rememberArtwork(portadasDe(m, 1).firstOrNull()?.uri, 104.dp), lacre = false, 144.dp) { 0f } }
    SombraDeNombre(0.5f)
    NombreDeMix(m)
}

/** El de esta hora: su portada con la luz que hay afuera, y el sol o la luna. */
@Composable
private fun BoxScope.DeLaHora(m: Mix) {
    val franja = Franja.entries.firstOrNull { it.name.startsWith(m.nombre.substringAfterLast(' ').take(3).uppercase().replace('Ñ', 'N')) } ?: Franja.ahora()
    val luz = when (franja) {
        Franja.MADRUGADA -> TintasDeMix.madrugada
        Franja.MANANA -> TintasDeMix.manana
        Franja.TARDE -> TintasDeMix.tarde
        Franja.NOCHE -> TintasDeMix.noche
    }
    portadasDe(m, 1).firstOrNull()?.let { PortadaPlana(it, 160.dp, Modifier.fillMaxSize().deDosTintas(lerp(luz, Color.Black, 0.45f), lerp(luz, Color.White, 0.6f))) }
    Box(Modifier.fillMaxSize().drawBehind {
        drawRect(Brush.verticalGradient(0f to luz.copy(alpha = 0.1f), 0.45f to luz.copy(alpha = 0.35f), 1f to luz.copy(alpha = 0.9f)))
        cielo(franja)
    })
    NombreDeMix(m, if (franja == Franja.MADRUGADA) 20 else 26)
}

private fun DrawScope.cielo(f: Franja) {
    val u = size.width / 152f
    val r = 20f * u
    val c = Offset(size.width - 34f * u, 34f * u)
    when (f) {
        Franja.NOCHE, Franja.MADRUGADA -> {
            val luna = Path().apply { addOval(Rect(c, r)) }
            // Lo que le falta a la luna: de madrugada ya casi no queda.
            val falta = Path().apply { addOval(Rect(c + Offset(if (f == Franja.NOCHE) -9f else -5f, -6f) * u, r * 0.92f)) }
            drawPath(Path().apply { op(luna, falta, PathOperation.Difference) }, TintasDeMix.luna)
        }
        Franja.MANANA, Franja.TARDE -> {
            val sol = if (f == Franja.MANANA) TintasDeMix.solDeManana else TintasDeMix.solDeTarde
            drawCircle(Brush.radialGradient(listOf(sol.copy(alpha = 0.6f), sol.copy(alpha = 0f)), c, r * 2.4f), r * 2.4f, c)
            drawCircle(sol, r * 0.9f, c)
        }
    }
}

/** Tu semana: siete tiras, una por cada portada de las que más sonaron. */
@Composable
private fun BoxScope.DeTiras(m: Mix) {
    val siete = remember(m.canciones) { m.canciones.distinctBy { it.album.ifBlank { it.title } }.take(7) }
    Row(Modifier.fillMaxSize()) {
        siete.forEach { PortadaPlana(it, 160.dp, Modifier.weight(1f).fillMaxHeight()) }
    }
    SombraDeNombre()
    NombreDeMix(m)
}

@Composable
private fun BoxScope.DeArtista(m: Mix) {
    CaraArtista(m.id.substringAfter(':'), m.canciones.firstOrNull(), Modifier.fillMaxSize(), RectangleShape)
    SombraDeNombre()
    NombreDeMix(m)
}

@Composable
private fun BoxScope.DeFoto(m: Mix) {
    portadasDe(m, 1).firstOrNull()?.let { PortadaPlana(it, 160.dp, Modifier.fillMaxSize()) }
    SombraDeNombre()
    NombreDeMix(m)
}

/** Recién llegadas: van entrando, una detrás de otra. */
@Composable
private fun BoxScope.DeEscalera(m: Mix) {
    val tres = portadasDe(m, 3)
    for (i in 2 downTo 0) tres.getOrNull(i)?.let { PortadaPlana(it, 104.dp, Modifier.offset((12 + 32 * i).dp, (28 - 12 * i).dp).size(72.dp).clip(RoundedCornerShape(6.dp))) }
    NombreDeMix(m)
}

/** Casi sin escuchar: la portada apenas empezó a tomar color, como una canción que casi no ha sonado. */
@Composable
private fun BoxScope.DeAPenas(m: Mix) {
    val s = portadasDe(m, 1).firstOrNull() ?: return
    PortadaPlana(s, 160.dp, Modifier.fillMaxSize().enGrises(0f).graphicsLayer { alpha = 0.6f })
    PortadaPlana(s, 160.dp, Modifier.fillMaxSize().drawWithContent { clipRect(right = size.width * 0.18f) { this@drawWithContent.drawContent() } })
    SombraDeNombre()
    NombreDeMix(m)
}

/** Rescate: dos que se quedaron chuecas en el cajón. */
@Composable
private fun BoxScope.DeRescate(m: Mix) {
    val dos = portadasDe(m, 2)
    listOf(Triple(64.dp, 8.dp, 9f), Triple(16.dp, 20.dp, -8f)).forEachIndexed { i, (x, y, gira) ->
        dos.getOrNull(1 - i)?.let { PortadaPlana(it, 104.dp, Modifier.offset(x, y).size(80.dp).graphicsLayer { rotationZ = gira }.clip(RoundedCornerShape(4.dp))) }
    }
    SombraDeNombre(0.5f)
    NombreDeMix(m)
}

// ── Rolo ──

/** Rolo sin tarjeta: sus barras junto al nombre, lo que va a poner y un botón con el color fuerte de la hoja. */
@Composable
internal fun RoloSuelto(artistas: List<Pair<String, Song?>>) {
    val o = Onix.current
    val e = Onix.inicio
    val m = LocalMoldeInicio.current
    val fuerte = tintaDe(e.acento) { it.fuerte }
    val prendido = Dj.activo
    val tocar = rememberTocarARolo()
    Row(Modifier.fillMaxWidth().padding(start = m.margen, end = m.margen, top = m.aireArriba, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // Las barras solo aceptan un color fijo; el de la hoja va cambiando con el dedo, así que se les pone encima.
        BarrasVoz(listOf(6.dp, 14.dp, 20.dp, 14.dp, 6.dp), 2.dp, 3.dp, Color.White, activo = prendido || Dj.preparando, Modifier.pintadoDe(fuerte))
        Spacer(Modifier.width(8.dp))
        OnixText("Rolo, tu DJ", size = o.text(20), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().tocableHundido(tocar, 0.98f).padding(horizontal = m.margen), verticalAlignment = Alignment.CenterVertically) {
        OnixText(fraseDeRolo(artistas.map { it.first }), size = o.text(16), color = e.texto, maxLines = 5, align = TextAlign.Start, numerosFijos = false, alto = 1.4.em, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(24.dp))
        Box(Modifier.size(56.dp).tocableHundido(tocar, 0.9f).pintada(CircleShape, fuerte), contentAlignment = Alignment.Center) {
            Icon(if (prendido) IconosRepro.microfono else IconosRepro.play, if (prendido) "Pídele algo" else "Prender a Rolo",
                tint = SOBRE_FUERTE, modifier = Modifier.size(24.dp))
        }
    }
}
