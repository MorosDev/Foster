package dev.moros.onix.ui

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Descubrimiento
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Mix
import dev.moros.onix.data.OrigenCola
import dev.moros.onix.data.UltimasEscuchas
import dev.moros.onix.data.claveDePlaylist
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.grimorio.ColoresGrimorio
import dev.moros.onix.grimorio.SellitoLacre
import dev.moros.onix.grimorio.rememberGrimorioDeHoy
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasDisco
import dev.moros.onix.theme.inicio
import kotlin.math.abs

/** Una vuelta de los discos que suenan: la misma que en el reproductor y en la barra. */
internal const val VUELTA_MS = 7_200

// ---------------------------------------------------------------------------------------------------------------------
// "Para ti, hoy" en fundas.
// ---------------------------------------------------------------------------------------------------------------------

/** Las medidas de la maqueta (una funda de 232 y su disco que sale 102, en una pantalla de 390), a lo ancho de esta. */
internal class MedidasFunda(anchoPantalla: Int) {
    private val k = ((anchoPantalla - 56) / 334f).coerceIn(0.8f, 1.3f)
    val funda = (232 * k).dp
    val asoma = (20 * k).dp
    val fuera = (102 * k).dp
    val pagina = funda + fuera
}

/**
 * Lo de arriba del Inicio en Disco: el logo, la lupa y tu foto, y las de hoy como LPs. Al llegar al frente, el disco sale de
 * su funda siguiendo el dedo; gira el que suena. El Grimorio va primero, con su funda lacrada.
 */
@Composable
internal fun FundasParaTi(
    hoy: List<Descubrimiento>,
    player: PlayerState,
    perfil: Perfil,
    /** Tocar una: suena o, si ya es la que suena, pausa o sigue. */
    onTocar: (List<Song>, Int) -> Unit,
    onMenu: (Recomendacion) -> Unit,
    onBuscar: () -> Unit,
    onAbrirGrimorio: (() -> Unit)?,
) {
    val extra = if (onAbrirGrimorio != null) 1 else 0
    val estado = rememberPagerState(pageCount = { hoy.size + extra })
    val canciones = remember(hoy) { hoy.map { Remotas.registrar(it.rec) } }
    val grimorio = if (extra == 1) rememberGrimorioDeHoy() else null
    val foto = rememberImagenRemota(grimorio?.foto, grande = true)
    val pantalla = LocalConfiguration.current.screenWidthDp
    val m = remember(pantalla) { MedidasFunda(pantalla) }
    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
        FirmaInicio(perfil, onBuscar)
        AvisoConexion()
        if (hoy.size + extra > 0) HorizontalPager(
            estado,
            Modifier.fillMaxWidth().padding(top = 8.dp),
            // Con este aire al final, la última también llega hasta la izquierda y su disco sale completo.
            contentPadding = PaddingValues(start = 16.dp, end = (pantalla.dp - 16.dp - m.pagina).coerceAtLeast(16.dp)),
            pageSize = PageSize.Fixed(m.pagina),
            pageSpacing = 16.dp,
            verticalAlignment = Alignment.Top,
            key = { if (it < extra) "grimorio" else hoy[it - extra].rec.clave },
        ) { p ->
            if (p < extra && grimorio != null) {
                PaginaFunda(
                    m, estado, p, sonando = false, afuera = false,
                    arriba = "Grimorio · ${grimorio.pagina}", titulo = grimorio.artista ?: "Artista del día", abajo = grimorio.estado,
                    accion = "Abrir el Grimorio", onTocar = { onAbrirGrimorio?.invoke() }, onMantener = {},
                    etiqueta = { lado -> Box(Modifier.fillMaxSize().background(ColoresGrimorio.veloVino), contentAlignment = Alignment.Center) { SellitoLacre(Modifier.size(lado * 0.8f)) } },
                ) { FundaLacrada(foto) }
            } else {
                val i = p - extra
                val rec = hoy[i].rec
                val portada = rememberImagenRemota(rec.portada, grande = true)
                val esta = player.song?.id == canciones[i].id
                PaginaFunda(
                    m, estado, p, sonando = esta && player.isPlaying, afuera = esta,
                    arriba = "Para ti, hoy · ${i + 1} de ${hoy.size}", titulo = rec.titulo, abajo = rec.artista,
                    accion = if (esta && player.isPlaying) "Pausar" else "Escuchar",
                    onTocar = { onTocar(canciones, i) }, onMantener = { onMenu(rec) },
                    etiqueta = { ImagenSuave(portada, Modifier.fillMaxSize()) },
                ) { ImagenSuave(portada, Modifier.fillMaxSize()) }
            }
        }
    }
}

@Composable
private fun PaginaFunda(
    m: MedidasFunda,
    estado: PagerState,
    pagina: Int,
    sonando: Boolean,
    /** La que está puesta se queda afuera aunque no esté enfrente. */
    afuera: Boolean,
    arriba: String,
    titulo: String,
    abajo: String,
    accion: String,
    onTocar: () -> Unit,
    onMantener: () -> Unit,
    etiqueta: @Composable (Dp) -> Unit,
    portada: @Composable BoxScope.() -> Unit,
) {
    val o = Onix.current
    val e = Onix.inicio
    val giro = rememberGiro(sonando, VUELTA_MS)
    // Al pasar sola a la siguiente, el disco sale de su funda; no aparece ya afuera.
    val puesta = animateFloatAsState(if (afuera) 1f else 0f, tween(600), label = "disco afuera")
    fun salida() = maxOf(puesta.value, 1f - abs((estado.currentPage - pagina) + estado.currentPageOffsetFraction)).coerceIn(0f, 1f)
    Column(
        Modifier.width(m.pagina).toqueHundido(onTocar, onMantener, 0.98f)
            .clearAndSetSemantics { contentDescription = "$titulo, $abajo. $arriba"; onClick(accion) { onTocar(); true } },
    ) {
        FundaConDisco(m.funda, m.asoma, m.fuera, ::salida, { giro.floatValue }, etiqueta, portada = portada)
        Spacer(Modifier.height(16.dp))
        OnixText(arriba, size = o.text(14), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        TituloDeFunda(titulo, m.pagina)
        OnixText(abajo, size = o.text(16), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * El nombre en un renglón: del tamaño más grande con el que cabe. El alto es siempre el mismo, para que lo de abajo no
 * brinque al pasar de un nombre corto a uno largo.
 */
@Composable
internal fun TituloDeFunda(texto: String, ancho: Dp) {
    val o = Onix.current
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    val tam = remember(texto, ancho, densidad, o.titleFont) {
        val caben = with(densidad) { ancho.toPx() }
        TAMANOS.firstOrNull { t ->
            medidor.measure(texto, TextStyle(fontFamily = o.titleFont, fontWeight = FontWeight.ExtraBold, fontSize = t.sp, letterSpacing = JUNTAS), softWrap = false, maxLines = 1).size.width <= caben
        } ?: TAMANOS.last()
    }
    Box(Modifier.fillMaxWidth().heightIn(min = with(densidad) { (TAMANOS.first() * 1.3f).sp.toDp() }), contentAlignment = Alignment.CenterStart) {
        OnixText(texto, size = tam.sp, color = Onix.inicio.texto, weight = FontWeight.ExtraBold, letterSpacing = JUNTAS, title = true,
            align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

private val TAMANOS = listOf(31, 28, 25, 22, 20)
private val JUNTAS = (-0.7).sp

/** La funda del Grimorio: la foto del artista del día bajo su velo vino y el lacre que la cierra. */
@Composable
private fun BoxScope.FundaLacrada(foto: ImageBitmap?) {
    if (foto == null) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ColoresGrimorio.vino, ColoresGrimorio.veloVino))), contentAlignment = Alignment.Center) {
            SellitoLacre(Modifier.size(112.dp))
        }
        return
    }
    ImagenSuave(foto, Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ColoresGrimorio.vino.copy(alpha = 0.25f), 0.5f to ColoresGrimorio.vino.copy(alpha = 0.35f), 1f to ColoresGrimorio.vino.copy(alpha = 0.85f))))
    SellitoLacre(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(72.dp))
}

// ---------------------------------------------------------------------------------------------------------------------
// "Tus mixes en 45".
// ---------------------------------------------------------------------------------------------------------------------

@Composable
internal fun MixesEn45(mixes: List<Mix>, player: PlayerState, onAbrir: (Mix) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val papeles = remember(mixes) { papelesDe(mixes.map { it.id }, TintasDisco.papeles45.size) }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(mixes, key = { _, m -> m.id }) { i, m ->
            Column(
                Modifier.width(136.dp).tocableHundido({ onAbrir(m) }, 0.96f)
                    .clearAndSetSemantics { contentDescription = "${m.nombre}, ${cuantas(m.canciones.size)}"; onClick("Abrir") { onAbrir(m); true } },
            ) {
                Disco45(m.nombre, TintasDisco.papeles45[papeles[i]], sonando = player.isPlaying && OrigenCola.suena("mix:${m.id}", player.song?.id))
                Spacer(Modifier.height(8.dp))
                OnixText(cuantas(m.canciones.size), size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** Cada mix lleva siempre el mismo papel, salvo que le toque el del disco de al lado: ahí toma el siguiente. */
internal fun papelesDe(ids: List<String>, cuantos: Int): List<Int> {
    val salida = ArrayList<Int>(ids.size)
    ids.forEach { id ->
        var p = Math.floorMod(id.hashCode(), cuantos)
        // Contra los dos de antes: son los que se ven juntos en la pantalla.
        while (cuantos > 2 && p in salida.takeLast(2)) p = (p + 1) % cuantos
        salida += p
    }
    return salida
}

/** Un disco de 45: el hoyo grande y el nombre impreso alrededor. El papel gira entero; la luz del acetato, no. */
@Composable
internal fun Disco45(nombre: String, papel: Pair<Color, Color>, sonando: Boolean) {
    val e = Onix.inicio
    val o = Onix.current
    val giro = rememberGiro(sonando, VUELTA_MS)
    val letra = LocalFontFamilyResolver.current.resolve(o.bodyFont, FontWeight.ExtraBold).value as? Typeface
    Box(
        Modifier.size(136.dp).shadow(8.dp, CircleShape).drawWithCache {
            val u = size.minDimension / LADO_45
            val destellos = Path().apply {
                moveTo(68 * u, 68 * u); lineTo(96 * u, 8 * u); lineTo(116 * u, 24 * u); close()
                moveTo(68 * u, 68 * u); lineTo(40 * u, 128 * u); lineTo(20 * u, 112 * u); close()
            }
            onDrawBehind {
                drawCircle(TintasDisco.surco)
                for (r in listOf(64f, 60f, 56f)) drawCircle(TintasDisco.raya45, r * u, style = Stroke(1.dp.toPx()))
                drawPath(destellos, TintasDisco.brillo, alpha = 0.12f)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier.fillMaxSize().graphicsLayer { rotationZ = giro.floatValue }.drawWithCache {
                val u = size.minDimension / LADO_45
                val impreso = impresoDe45(nombre, u, papel.second, letra)
                onDrawBehind {
                    drawCircle(papel.first, 51 * u)
                    drawCircle(papel.second.copy(alpha = 0.6f), 22 * u, style = Stroke(1.5f * u))
                    impreso()
                }
            },
        )
        Box(Modifier.size(30.dp).clip(CircleShape).background(e.fondo).drawBehind { drawCircle(TintasDisco.sombra.copy(alpha = 0.47f), style = Stroke(1.dp.toPx())) })
    }
}

/** Las medidas del 45 están en un cuadro de 136. */
private const val LADO_45 = 136f

/** Por dónde corre el texto: arriba apoyado en un círculo de 34 y abajo en uno de 45, para que los dos ocupen la misma franja. */
private const val ARCO_ARRIBA = 34f
private const val ARCO_ABAJO = 45f
private val DOS_RENGLONES = 170f to 150f
private const val MIX_DE = "Mix de "

/**
 * El nombre en curva. Corto, va arriba y abajo dice "45 rpm"; si no cabe, sigue por abajo como en los discos de verdad
 * ("Mix de" arriba, "Vicente Fernández" abajo).
 */
private fun impresoDe45(nombre: String, u: Float, tinta: Color, letra: Typeface?): DrawScope.() -> Unit {
    val pintura = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { color = tinta.toArgb(); typeface = letra }
    fun mide(t: String, tam: Float): Float { pintura.textSize = tam * u; return pintura.measureText(t) / u }
    fun largo(radio: Float, grados: Float) = Math.toRadians(grados.toDouble()).toFloat() * radio
    fun renglon(texto: String, tamDeseado: Float, abajo: Boolean, grados: Float): DrawScope.() -> Unit {
        val radio = if (abajo) ARCO_ABAJO else ARCO_ARRIBA
        val cabe = largo(radio, grados)
        val tam = generateSequence(tamDeseado) { it - 0.5f }.takeWhile { it >= 9.5f }.firstOrNull { mide(texto, it) <= cabe } ?: 9.5f
        var t = texto
        while (t.length > 1 && mide(if (t == texto) t else "$t…", tam) > cabe) t = t.dropLast(1).trimEnd()
        val puesto = if (t == texto) t else "$t…"
        val ancho = mide(puesto, tam)
        // El camino mide un poco más que el texto: lo que se sale del camino, Android no lo dibuja.
        val arco = Math.toDegrees((ancho + 4f).toDouble() / radio).toFloat()
        val caja = RectF((68 - radio) * u, (68 - radio) * u, (68 + radio) * u, (68 + radio) * u)
        val camino = Path().asAndroidPath().apply { if (abajo) addArc(caja, 90f + arco / 2, -arco) else addArc(caja, 270f - arco / 2, arco) }
        return { drawIntoCanvas { pintura.textSize = tam * u; it.nativeCanvas.drawTextOnPath(puesto, camino, 2f * u, 0f, pintura) } }
    }
    val enUno = generateSequence(14.5f) { it - 0.5f }.takeWhile { it >= 13f }.any { mide(nombre, it) <= largo(ARCO_ARRIBA, 195f) }
    val (arriba, abajo) = if (enUno) nombre to null else partirNombre(nombre) { mide(it, 14f) }
    if (abajo == null) {
        val curva = renglon(arriba, 14.5f, abajo = false, 195f)
        return {
            curva()
            drawIntoCanvas {
                pintura.textSize = 11f * u
                it.nativeCanvas.drawText("45 rpm", 68 * u - pintura.measureText("45 rpm") / 2, 107 * u, pintura)
            }
        }
    }
    val uno = renglon(arriba, 14f, abajo = false, DOS_RENGLONES.first)
    val dos = renglon(abajo, 14f, abajo = true, DOS_RENGLONES.second)
    return { uno(); dos() }
}

/**
 * Parte un nombre entre palabras donde los dos pedazos queden lo más parejos; de una sola palabra, no se parte. En "Mix de
 * Fulano" el artista va junto aunque quede disparejo: partido a la mitad no se entiende.
 */
internal fun partirNombre(nombre: String, mide: (String) -> Float): Pair<String, String?> {
    if (nombre.startsWith(MIX_DE) && nombre.length > MIX_DE.length) return MIX_DE.trim() to nombre.removePrefix(MIX_DE)
    val palabras = nombre.trim().split(Regex("\\s+"))
    if (palabras.size < 2) return nombre to null
    return (1 until palabras.size).map { i -> palabras.take(i).joinToString(" ") to palabras.drop(i).joinToString(" ") }
        .minBy { (a, b) -> maxOf(mide(a), mide(b)) }
}

// ---------------------------------------------------------------------------------------------------------------------
// "A medias".
// ---------------------------------------------------------------------------------------------------------------------

/**
 * Las listas que dejaste a la mitad, la más reciente primero. Una canción puede estar en varias listas y oírla suelta no
 * es ir a la mitad de todas: cuenta la lista de la que oíste al menos dos en el mismo rato, y cada rato vale para una sola.
 */
internal fun aMediasDe(candidatas: List<Continuar>, ultimas: UltimasEscuchas, maximo: Int = 3): List<Continuar> =
    dejadasAMedias(candidatas, ultimas, maximo, { c -> c.canciones.map { it.id } }, { it.desde }, { c -> c.playlist?.let { claveDePlaylist(it.id) } })

internal fun <T> dejadasAMedias(
    candidatas: List<T>, ultimas: UltimasEscuchas, maximo: Int, ids: (T) -> List<Long>, desde: (T) -> Int,
    /** Cómo se llama en el registro ([Escucha.lista]); null = no se anota (un álbum) y cuenta sonara desde donde sonara. */
    clave: (T) -> String? = { null },
): List<T> {
    class Dejada(val lista: T, val en: Long, val delRato: Int)
    return candidatas.mapNotNull { c ->
        val suyas = ids(c)
        if (!vaAMedias(desde(c), suyas.size)) return@mapNotNull null
        val en = suyas[desde(c)]
        val suya = clave(c)
        fun cuando(id: Long) = if (suya != null) ultimas.en(suya, id) else ultimas.de(id)
        val t = cuando(en).takeIf { it > 0L } ?: return@mapNotNull null
        Dejada(c, en, suyas.count { id -> abs(t - cuando(id)) < RATO_MS })
    }
        .filter { it.delRato >= 2 }
        .groupBy { it.en }.values.map { g -> g.maxBy { it.delRato }.lista }
        .take(maximo)
}

/** Una lista a medias: su disco con el anillo de cuánto llevas y en cuál vas. Tocarla sigue desde ahí. */
@Composable
internal fun FilaAMedias(c: Continuar, player: PlayerState, onSeguir: (Int) -> Unit, onMantener: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    // Mientras suena, el número va con la canción: el registro se escribe hasta que termina.
    val aqui = c.playlist != null && OrigenCola.suena("pl:${c.playlist.id}", player.song?.id)
    val va = if (aqui) c.canciones.indexOfFirst { it.id == player.song?.id }.takeIf { it >= 0 } ?: c.desde else c.desde
    val giro = rememberGiro(aqui && player.isPlaying, VUELTA_MS)
    val parte by animateFloatAsState((va + 1f) / c.canciones.size, tween(500), label = "a-medias")
    Row(
        Modifier.fillMaxWidth().height(64.dp).toqueSinOnda({ onSeguir(va) }, onMantener).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).drawBehind {
                val g = 3.dp.toPx()
                drawCircle(e.texto.copy(alpha = 0.15f), (size.minDimension - g) / 2, style = Stroke(g))
                drawArc(e.principal, -90f, 360f * parte, false, Offset(g / 2, g / 2), Size(size.width - g, size.height - g), style = Stroke(g))
            },
            contentAlignment = Alignment.Center,
        ) {
            ViniloChico(46.dp, giro = { giro.floatValue }) {
                if (c.playlist != null) PlaylistCover(c.playlist, c.canciones, size = it, plana = true)
                else ImagenSuave(rememberArtwork(c.canciones[va].uri, it), Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(c.nombre, size = o.text(15), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            OnixText("Vas en la ${va + 1} de ${c.canciones.size}", size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Las canciones y estrenos de las demás secciones: fundas chicas.
// ---------------------------------------------------------------------------------------------------------------------

/** Una funda chica con su disco asomado, el nombre y una línea. [calcomania] = lo que trae pegado ("14" "veces"). */
@Composable
internal fun FundaChica(
    portada: ImageBitmap?,
    titulo: String,
    linea: String,
    calcomania: Pair<String, String?>?,
    sonando: Boolean,
    puesta: Boolean,
    onClick: () -> Unit,
    onMantener: () -> Unit,
) {
    val o = Onix.current
    val e = Onix.inicio
    val giro = rememberGiro(sonando, VUELTA_MS)
    val salida by animateFloatAsState(if (puesta) 1f else 0f, tween(600), label = "salida")
    Column(Modifier.width(168.dp).toqueHundido(onClick, onMantener, 0.97f)) {
        FundaConDisco(136.dp, 16.dp, 32.dp, { salida }, { giro.floatValue }, { ImagenSuave(portada, Modifier.fillMaxSize()) }) {
            ImagenSuave(portada, Modifier.fillMaxSize())
            if (calcomania != null) Calcomania(calcomania.first, calcomania.second, Modifier.align(Alignment.TopStart).padding(8.dp))
        }
        Spacer(Modifier.height(12.dp))
        OnixText(titulo, size = o.text(15), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.width(152.dp))
        OnixText(linea, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.width(152.dp))
    }
}

/** El redondel que las tiendas le pegan a la funda, un poco chueco. */
@Composable
private fun Calcomania(grande: String, chico: String?, modifier: Modifier) {
    // En dp y no en sp: el papel mide siempre lo mismo y con la letra grande del celular el texto se salía.
    val d = LocalDensity.current
    fun fijo(t: Dp) = with(d) { t.toSp() }
    Column(
        modifier.size(44.dp).graphicsLayer { rotationZ = -10f }.shadow(2.dp, CircleShape).background(TintasDisco.calcomania),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        OnixText(grande, size = fijo(if (chico == null) 11.dp else 16.dp), color = TintasDisco.tintaCalcomania, weight = FontWeight.ExtraBold, numerosFijos = false)
        if (chico != null) OnixText(chico, size = fijo(10.dp), color = TintasDisco.tintaCalcomania, weight = FontWeight.Bold, numerosFijos = false, modifier = Modifier.offset(y = (-2).dp))
    }
}
