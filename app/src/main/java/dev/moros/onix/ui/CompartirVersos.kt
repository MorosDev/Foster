package dev.moros.onix.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.util.UnstableApi
import dev.moros.onix.data.Artwork
import dev.moros.onix.data.HacerVersos
import dev.moros.onix.data.Letras
import dev.moros.onix.data.PedazoDeCancion
import dev.moros.onix.data.Recortes
import dev.moros.onix.data.SinSonido
import dev.moros.onix.data.Song
import dev.moros.onix.playback.Fuentes
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dejar presionado un verso, en cualquier letra del reproductor: se abre «Compartir versos» con ese. null = de lo que suena no se puede. */
internal val LocalAlDejarVerso = staticCompositionLocalOf<((Long) -> Unit)?> { null }

/** Lo que se pide al abrir la pantalla: de qué canción, y en qué momento de la letra empezar. */
internal class PedidoVersos(val song: Song, val enMs: Long?)

/** Cómo se quedó la última vez: casi siempre se repite. */
internal object GustoDeVersos {
    private fun prefs(c: Context) = c.getSharedPreferences("versos", Context.MODE_PRIVATE)
    fun estilo(c: Context) = EstiloVersos.de(prefs(c).getString("estilo", null))
    fun ponEstilo(c: Context, e: EstiloVersos) = prefs(c).edit().putString("estilo", e.clave).apply()
    fun color(c: Context, e: EstiloVersos) = prefs(c).getInt("color_${e.clave}", 0)
    fun ponColor(c: Context, e: EstiloVersos, n: Int) = prefs(c).edit().putInt("color_${e.clave}", n).apply()
    fun video(c: Context) = prefs(c).getBoolean("video", true)
    fun ponVideo(c: Context, si: Boolean) = prefs(c).edit().putBoolean("video", si).apply()
    fun sonido(c: Context) = prefs(c).getBoolean("sonido", true)
    fun ponSonido(c: Context, si: Boolean) = prefs(c).edit().putBoolean("sonido", si).apply()
}

/** De lo que suena en la app: se calla mientras suena el pedazo de la canción y luego sigue. */
internal class MusicaDeLaApp(val pausar: () -> Boolean, val seguir: () -> Unit)

/**
 * Unos versos de [pedido] para mandarlos: primero se escogen y luego cómo se ven. Salen como imagen o como video, y el video con su pedazo de
 * canción o callado.
 */
@Composable
internal fun CompartirVersos(pedido: PedidoVersos, musica: MusicaDeLaApp, onCompartido: () -> Unit, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val song = pedido.song
    val intento by Letras.intento.collectAsState()
    val red by dev.moros.onix.data.EstadoRed.hay.collectAsState()
    val letra by produceState(Letras.enMemoria(song), song.id, intento, red) { if (value == null || value == Letras.Letra.NoSePudo) { value = null; value = Letras.de(context, song) } }
    val portada by produceState<PortadaDeVersos?>(null, song.id) {
        val foto = Artwork.cargarLista(context, song.uri, LADO_PORTADA)?.asAndroidBitmap()
        value = withContext(Dispatchers.Default) { foto?.let { Recortes.cuadrada(it, LADO_PORTADA) }.let { PortadaDeVersos(it, ColoresDeVersos(coloresDe(it, null))) } }
    }
    val dura = song.durationMs
    val versos = remember(letra) { letraParaVersos(letra, dura, LetraReproductor.ajustes[song.id] ?: 0L) }
    ConTema(temaDeHoja()) {
        val e = Onix.inicio
        DialogoCompleto(onCerrar, e.fondo, claro = !e.oscuro) { barras -> PaginaVersos(song, letra, versos, portada, pedido.enMs, barras, musica, onCompartido, onCerrar) }
    }
}

internal class PortadaDeVersos(val foto: android.graphics.Bitmap?, val colores: ColoresDeVersos)
private const val LADO_PORTADA = 1080

@Composable
internal fun PaginaVersos(
    song: Song, letra: Letras.Letra?, versos: LetraParaVersos?, portada: PortadaDeVersos?, enMs: Long?, barras: WindowInsets, musica: MusicaDeLaApp,
    onCompartido: () -> Unit, onCerrar: () -> Unit,
    /** En la de los estilos desde el principio (para las pruebas). */
    alEstilo: Boolean = false,
) {
    val e = Onix.inicio
    var cuales by remember(versos) { mutableStateOf(versos?.masCerca(enMs ?: 0)?.let { it..it }) }
    var enEstilo by remember { mutableStateOf(alEstilo) }
    val lista = rememberLazyListState()
    val luz = remember(portada) { portada?.foto?.asImageBitmap() }
    Box(Modifier.fillMaxSize().background(e.fondo)) {
        FondoDeAbanico(luz, e.fondo, null) { 0f }
        AnimatedContent(
            enEstilo && versos != null && cuales != null,
            transitionSpec = {
                val hacia = if (targetState) 1 else -1
                (fadeIn(tween(260)) + slideInHorizontally(tween(320, easing = ASENTAR)) { hacia * it / 6 }) togetherWith (fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { -hacia * it / 8 })
            }, label = "paso",
        ) { deEstilo ->
            Column(Modifier.fillMaxSize().windowInsetsPadding(barras)) {
                if (deEstilo && versos != null) EscogerEstilo(song, versos, cuales ?: 0..0, portada, musica, onCompartido, onAtras = { enEstilo = false })
                else EscogerVersos(letra, versos, cuales, lista, onCuales = { cuales = it }, onSeguir = { enEstilo = true }, onCerrar)
            }
        }
    }
}

@Composable
private fun Cabeza(nombreAtras: String, onAtras: () -> Unit, enMedio: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clickableSinOnda(onAtras), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, nombreAtras, tint = Onix.inicio.texto, modifier = Modifier.size(24.dp))
        }
        enMedio()
    }
}

// ───────── Los versos ─────────

@Composable
private fun ColumnScope.EscogerVersos(
    letra: Letras.Letra?, versos: LetraParaVersos?, cuales: IntRange?, lista: androidx.compose.foundation.lazy.LazyListState,
    onCuales: (IntRange) -> Unit, onSeguir: () -> Unit, onCerrar: () -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    BackHandler(onBack = onCerrar)
    Cabeza("Salir", onCerrar) {
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            OnixText("Escoge tus versos", size = o.text(20), color = e.texto, weight = FontWeight.ExtraBold, align = TextAlign.Start)
            OnixText("Hasta cuatro seguidos", size = o.text(13), color = e.tenue, align = TextAlign.Start)
        }
    }
    if (versos == null || cuales == null) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
            when (letra) {
                null -> Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    repeat(7) { i -> Silueta(Modifier.fillMaxWidth(listOf(0.8f, 0.6f, 0.9f)[i % 3]).height(24.dp)) }
                }
                Letras.Letra.NoSePudo -> Aviso("No se pudo buscar la letra", "Sin ella no hay versos que compartir. Revisa tu conexión.", "Buscar otra vez") { Letras.reintentar() }
                Letras.Letra.Instrumental -> Aviso("Es instrumental", "Esta canción no tiene letra que compartir.")
                else -> Aviso("No hay letra", "No encontré la letra de esta canción, así que no hay versos que compartir.")
            }
        }
        return
    }
    var porQueNo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(porQueNo) { if (porQueNo != null) { delay(4_000); porQueNo = null } }
    LaunchedEffect(versos) { lista.scrollToItem((cuales.first - 2).coerceAtLeast(0)) }
    val cualesAhora by rememberUpdatedState(cuales)
    LazyColumn(Modifier.weight(1f).fillMaxWidth().orillasFundidas(), state = lista, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 32.dp)) {
        itemsIndexed(versos.versos, key = { i, _ -> i }) { i, v ->
            val si = i in cuales
            val franja by animateColorAsState(if (si) e.tarjeta else e.tarjeta.copy(alpha = 0f), tween(180), label = "franja")
            val tinta by animateColorAsState(if (si) e.texto else e.tenue, tween(180), label = "verso")
            val arriba = if (i == cuales.first) 16.dp else 0.dp
            val abajo = if (i == cuales.last) 16.dp else 0.dp
            if (v.abre && i > 0) Spacer(Modifier.fillMaxWidth().height(24.dp).background(if (si && i > cuales.first) franja else Color.Transparent))
            OnixText(
                v.texto, size = o.text(23), color = tinta, weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 6, fontOverride = dev.moros.onix.theme.letraDeCanciones,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(arriba, arriba, abajo, abajo)).background(franja).semantics { selected = si }
                    .clickableSinOnda { versos.alTocar(cualesAhora, i).let { porQueNo = it.porQueNo; onCuales(it.cuales) } }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        val n = cuales.count()
        val cuantos = if (n == 1) "1 verso" else "$n versos"
        val seg = (versos.toma(cuales).dura / 1000f).roundToInt()
        AnimatedContent(porQueNo ?: if (versos.conTiempos) "$cuantos · $seg segundos de canción" else cuantos, Modifier.weight(1f), transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "cuantos") {
            OnixText(it, size = o.text(14), color = if (it == porQueNo) e.texto else e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(16.dp))
        Boton("Seguir", null, principal = true, onClick = onSeguir)
    }
}

@Composable
private fun Aviso(titulo: String, texto: String, boton: String? = null, onClick: () -> Unit = {}) {
    val e = Onix.inicio
    val o = Onix.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText(titulo, size = o.text(18), color = e.texto, weight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        OnixText(texto, size = o.text(14), color = e.tenue, maxLines = 4)
        if (boton != null) { Spacer(Modifier.height(24.dp)); Boton(boton, null, principal = true, onClick = onClick) }
    }
}

@Composable
private fun Boton(texto: String, icono: ImageVector?, principal: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val e = Onix.inicio
    val tinta = if (principal) e.sobrePrincipal else e.texto
    // Con la letra del celular en grande, el dibujo le cede su lugar al nombre.
    val conDibujo = icono != null && LocalDensity.current.fontScale < 1.2f
    Row(
        modifier.height(48.dp).clip(CircleShape).background(if (principal) e.principal else e.tarjeta).tocableHundido(onClick, 0.96f).padding(horizontal = if (icono == null || conDibujo) 24.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icono != null && conDibujo) { Icon(icono, null, tint = tinta, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        OnixText(texto, size = Onix.current.text(15), color = tinta, weight = FontWeight.Bold)
    }
}

// ───────── Cómo se ven ─────────

/** Lo que se está haciendo o lo que pasó con eso. */
private sealed interface Hechura {
    class Va(val video: Boolean, val avance: Float) : Hechura
    class Fallo(val texto: String, val delSonido: Boolean, val para: Para) : Hechura
}
private enum class Para { GUARDAR, COMPARTIR }

@OptIn(UnstableApi::class)
@Composable
private fun ColumnScope.EscogerEstilo(
    song: Song, versos: LetraParaVersos, cuales: IntRange, portada: PortadaDeVersos?, musica: MusicaDeLaApp, onCompartido: () -> Unit, onAtras: () -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val vista = LocalView.current
    val tipos = remember { TiposDeVersos(context.applicationContext) }
    val toma = remember(versos, cuales) { versos.toma(cuales) }
    val datos = remember(versos, cuales, portada) { portada?.let { DatosDeVersos(versos.versos, cuales, toma, song.title, song.artist, it.foto, it.colores, tipos) } }

    var video by remember { mutableStateOf(versos.conTiempos && GustoDeVersos.video(context)) }
    var conSonido by remember { mutableStateOf(GustoDeVersos.sonido(context)) }
    val colores = remember { mutableStateMapOf<EstiloVersos, Int>().apply { EstiloVersos.entries.forEach { put(it, GustoDeVersos.color(context, it)) } } }
    val hojas = rememberPagerState(remember { GustoDeVersos.estilo(context).ordinal }) { EstiloVersos.entries.size }
    val estilo = EstiloVersos.entries[hojas.currentPage]
    LaunchedEffect(hojas.settledPage) { GustoDeVersos.ponEstilo(context, EstiloVersos.entries[hojas.settledPage]) }
    var recado by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(recado) { if (recado != null) { delay(3_500); recado = null } }

    // ── El sonido y por dónde va ──
    var pausado by remember { mutableStateOf(false) }
    val enfrente = enfrente()
    var trabajo by remember { mutableStateOf<Job?>(null) }
    var hechura by remember { mutableStateOf<Hechura?>(null) }
    val ocupado = hechura is Hechura.Va
    val sonido = remember { SonidoDeVersos(context.applicationContext) }
    val reloj = remember(toma) { mutableLongStateOf(toma.desde) }
    val pedazo = remember(song.id, versos, toma) { PedazoDeCancion(song.uri, toma.desde + versos.desfase, toma.hasta + versos.desfase) }
    val hayVideo = video && enfrente && !ocupado
    val suena = hayVideo && conSonido
    val calle = remember { booleanArrayOf(false) }
    LaunchedEffect(suena) {
        if (suena) { if (musica.pausar()) calle[0] = true }
        else if (enfrente && !ocupado && calle[0]) { calle[0] = false; musica.seguir() }
    }
    DisposableEffect(suena, pedazo) {
        if (suena) sonido.pon(pedazo.uri, pedazo.desde, pedazo.hasta)
        onDispose { sonido.quita() }
    }
    DisposableEffect(Unit) { onDispose { if (calle[0]) musica.seguir() } }
    LaunchedEffect(suena, pedazo, pausado) { sonido.anda(!pausado) }
    LaunchedEffect(sonido.fallo) { if (sonido.fallo) recado = "No se pudo leer la canción: la vista va sin sonido." }
    LaunchedEffect(hayVideo, pausado, toma) {
        if (!hayVideo || pausado) return@LaunchedEffect
        // Sin sonido (o mientras carga) lleva su propia cuenta; con sonido manda la canción.
        var van = (reloj.longValue - toma.desde).toFloat()
        aPasos { ns ->
            val va = sonido.posicion()
            van = va?.toFloat() ?: (van + ns / 1e6f).let { if (it > toma.dura + UN_RESPIRO) 0f else it }
            reloj.longValue = toma.desde + van.toLong().coerceIn(0, toma.dura)
        }
    }

    // ── Hacerlos ──
    val hechos = remember { HashMap<String, File>() }
    fun manda(archivo: File, esVideo: Boolean) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".archivos", archivo)
        val envio = Intent(Intent.ACTION_SEND).apply {
            type = HacerVersos.tipo(esVideo)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(song.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(envio, "Compartir versos")) }.onSuccess { onCompartido() }.onFailure { recado = "No hay con qué compartirlo." }
    }
    var porGuardar by remember { mutableStateOf<File?>(null) }
    fun alEscoger(uri: Uri?) {
        val archivo = porGuardar ?: return
        porGuardar = null
        if (uri == null) return
        alcance.launch {
            val bien = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { s -> archivo.inputStream().use { it.copyTo(s) } } }.isSuccess }
            recado = if (bien) "Guardado" else "No se pudo guardar. Revisa que haya espacio."
        }
    }
    // En los Android viejos la galería pide un permiso para toda la memoria: mejor que la persona diga dónde.
    val dondeVideo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(HacerVersos.tipo(true)), ::alEscoger)
    val dondeImagen = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(HacerVersos.tipo(false)), ::alEscoger)

    fun hacer(para: Para, sinSonido: Boolean = false) {
        val d = datos ?: return
        if (ocupado) return
        val esVideo = video
        val suSonido = pedazo.takeIf { esVideo && conSonido && !sinSonido }
        val cual = EstiloVersos.entries[hojas.currentPage]
        val color = colores[cual] ?: 0
        val clave = "${cual.clave}-$color-$esVideo-${suSonido != null}-$cuales"
        val nombre = song.title.filter { it.isLetterOrDigit() || it == ' ' }.trim().take(60).ifBlank { "Foster" }
        recado = null
        hechura = Hechura.Va(esVideo, 0f)
        trabajo = alcance.launch {
            try {
                val archivo = hechos[clave]?.takeIf { it.exists() } ?: HacerVersos.lugar(context, "$nombre ${cual.nombre} ${clave.hashCode().toUInt() % 1000u}${if (esVideo) ".mp4" else ".png"}").also { f ->
                    if (esVideo) {
                        val hoja = withContext(Dispatchers.Default) { cual.hoja(d, color, HacerVersos.ANCHO / ANCHO_HOJA) }
                        HacerVersos.video(context, f, toma.dura, suSonido, Fuentes.fabrica(context), { hechura = Hechura.Va(true, it) }) { c, ms ->
                            c.scale(HacerVersos.ANCHO / ANCHO_HOJA, HacerVersos.ALTO / ALTO_HOJA)
                            hoja.pinta(c, toma.desde + ms)
                        }
                    } else HacerVersos.imagen(f, withContext(Dispatchers.Default) { cual.hoja(d, color, ESCALA_IMAGEN).imagen(ESCALA_IMAGEN, toma.hasta) })
                    hechos[clave] = f
                }
                hechura = null
                when {
                    para == Para.COMPARTIR -> manda(archivo, esVideo)
                    HacerVersos.aLaGaleria(context, archivo, "$nombre - ${cual.nombre}", esVideo) -> recado = if (esVideo) "Video guardado en tu galería" else "Imagen guardada en tu galería"
                    else -> { porGuardar = archivo; (if (esVideo) dondeVideo else dondeImagen).launch(archivo.name) }
                }
            } catch (c: CancellationException) {
                hechura = null
                throw c
            } catch (s: SinSonido) {
                hechura = Hechura.Fallo("No se pudo leer el pedazo de la canción.", true, para)
            } catch (t: Throwable) {
                hechura = Hechura.Fallo("No se pudo hacer ${if (esVideo) "el video" else "la imagen"}. Revisa que haya espacio en el celular.", false, para)
            }
        }
    }
    // Un video tarda más de lo que muchos celulares esperan para apagar la pantalla.
    DisposableEffect(ocupado) { vista.keepScreenOn = ocupado; onDispose { vista.keepScreenOn = false } }

    BackHandler { if (ocupado) trabajo?.cancel() else onAtras() }
    Cabeza("Regresar a los versos", { if (!ocupado) onAtras() }) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 208.dp)) {
                Seg(listOf(true to "Video", false to "Imagen"), video, caja = e.tarjeta) { si ->
                    if (ocupado) return@Seg
                    if (si && !versos.conTiempos) recado = "La letra de esta canción no dice cuándo se canta cada verso: solo se puede hacer la imagen."
                    else { video = si; pausado = false; if (versos.conTiempos) GustoDeVersos.ponVideo(context, si) }
                }
            }
        }
        // Del mismo ancho que la flecha, para que lo de en medio quede en medio.
        Spacer(Modifier.width(36.dp))
    }

    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
        val ancho = minOf(maxWidth - 64.dp, maxHeight * (ANCHO_HOJA / ALTO_HOJA))
        val alto = ancho * (ALTO_HOJA / ANCHO_HOJA)
        HorizontalPager(
            hojas, Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = (maxWidth - ancho) / 2), pageSpacing = 16.dp, userScrollEnabled = !ocupado,
            verticalAlignment = Alignment.CenterVertically,
        ) { i ->
            val cual = EstiloVersos.entries[i]
            val deFrente = i == hojas.settledPage
            Box(Modifier.fillMaxWidth().height(alto)) {
                HojaEnPantalla(
                    cual, datos, colores[cual] ?: 0, ancho, { if (video && deFrente && !ocupado) reloj.longValue else toma.hasta },
                    Modifier.clickableSinOnda { if (ocupado) Unit else if (!deFrente) alcance.launch { hojas.animateScrollToPage(i) } else if (video) pausado = !pausado },
                )
                if (deFrente) AlgoEnPausa(pausado && video && !ocupado, Modifier.align(Alignment.Center))
            }
        }
        androidx.compose.animation.AnimatedVisibility(recado != null, Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 16.dp), enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            val dice = remember { mutableStateOf("") }.also { if (recado != null) it.value = recado!! }.value
            OnixText(dice, size = o.text(13), color = e.fondo, weight = FontWeight.SemiBold, maxLines = 4, modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(e.texto).padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }

    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(video, enter = fadeIn(tween(180)), exit = fadeOut(tween(120))) {
            BotonDeSonido(conSonido) { if (!ocupado) { conSonido = !conSonido; GustoDeVersos.ponSonido(context, conSonido); pausado = false } }
        }
        Spacer(Modifier.weight(1f))
        val pares = remember(estilo, portada) { portada?.let { estilo.pares(it.colores) }.orEmpty() }
        val puesto = (colores[estilo] ?: 0).let { if (pares.isEmpty()) 0 else it.mod(pares.size) }
        pares.forEachIndexed { n, par ->
            Muestrita(par, n == puesto, "Color ${n + 1} de ${pares.size}") { if (!ocupado) { colores[estilo] = n; GustoDeVersos.ponColor(context, estilo, n) } }
        }
    }
    Spacer(Modifier.height(8.dp))
    TiraDeEstilos(datos, colores, hojas.targetPage) { if (!ocupado) alcance.launch { hojas.animateScrollToPage(it) } }

    AnimatedContent(hechura, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), contentKey = { it?.javaClass }, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "abajo") { h ->
        when (h) {
            null -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Boton("Guardar", IconosRepro.descargar, principal = false, Modifier.weight(1f)) { hacer(Para.GUARDAR) }
                Boton("Compartir", IconosRepro.compartir, principal = true, Modifier.weight(1f)) { hacer(Para.COMPARTIR) }
            }
            is Hechura.Va -> Haciendo(h) { trabajo?.cancel() }
            is Hechura.Fallo -> Column {
                OnixText(h.texto, size = o.text(14), color = e.texto, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (h.delSonido) Boton("Hacerlo sin sonido", null, principal = false, Modifier.weight(1.4f)) { hechura = null; hacer(h.para, sinSonido = true) }
                    else Boton("Cerrar", null, principal = false, Modifier.weight(1f)) { hechura = null }
                    Boton("Reintentar", null, principal = true, Modifier.weight(1f)) { hechura = null; hacer(h.para) }
                }
            }
        }
    }
}

private const val ESCALA_IMAGEN = 3f
/** Lo que se queda quieta ya completa antes de volver a empezar. */
private const val UN_RESPIRO = 700

/** Los versos se desvanecen al llegar arriba y abajo, en vez de cortarse a media letra. */
private fun Modifier.orillasFundidas() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val f = 24.dp.toPx() / size.height
    drawRect(Brush.verticalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** false mientras la app no se ve: al mandar el video se abre otra, y ahí ya no debe sonar. */
@Composable
private fun enfrente(): Boolean {
    val ciclo = LocalLifecycleOwner.current.lifecycle
    var si by remember { mutableStateOf(true) }
    DisposableEffect(ciclo) {
        val oye = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) si = false else if (ev == Lifecycle.Event.ON_START) si = true }
        ciclo.addObserver(oye)
        onDispose { ciclo.removeObserver(oye) }
    }
    return si
}

/** Una hoja a tamaño de verse. [ms] se lee al dibujar: no recompone nada. */
@Composable
private fun HojaEnPantalla(estilo: EstiloVersos, datos: DatosDeVersos?, color: Int, ancho: Dp, ms: () -> Long, modifier: Modifier) {
    val e = Onix.inicio
    val escala = with(LocalDensity.current) { ancho.toPx() } / ANCHO_HOJA
    // Al cambiar de color se queda la de antes hasta que la nueva esté lista.
    val hoja by produceState<HojaDeVersos?>(null, estilo, datos, color, escala) { value = datos?.let { d -> withContext(Dispatchers.Default) { estilo.hoja(d, color, escala) } } }
    val llega by animateFloatAsState(if (hoja != null) 1f else 0f, tween(220), label = "llega")
    val esquina = RoundedCornerShape(20.dp)
    Canvas(
        modifier.fillMaxSize().graphicsLayer { shadowElevation = 12.dp.toPx(); shape = esquina; clip = true }.background(e.tarjeta)
            .graphicsLayer { alpha = llega }.semantics { contentDescription = "${estilo.nombre}: ${estilo.que}" },
    ) {
        val h = hoja ?: return@Canvas
        val va = ms()
        withTransform({ scale(size.width / ANCHO_HOJA, size.height / ALTO_HOJA, androidx.compose.ui.geometry.Offset.Zero) }) { drawIntoCanvas { h.pinta(it.nativeCanvas, va) } }
    }
}

@Composable
private fun AlgoEnPausa(si: Boolean, modifier: Modifier) {
    val e = Onix.inicio
    AnimatedVisibility(si, modifier, enter = fadeIn(tween(140)), exit = fadeOut(tween(140))) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(e.botonFoto), contentAlignment = Alignment.Center) { Icon(IconosRepro.play, "En pausa", tint = e.sobreBotonFoto, modifier = Modifier.size(32.dp)) }
    }
}

/** Dice cómo va a salir el video, y la vista suena o se calla igual que él. */
@Composable
private fun BotonDeSonido(si: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    val fondo by animateColorAsState(if (si) e.texto else e.tarjeta, tween(180), label = "sonido")
    val tinta by animateColorAsState(if (si) e.fondo else e.texto, tween(180), label = "tintaSonido")
    Row(Modifier.height(40.dp).clip(CircleShape).background(fondo).tocableHundido(onClick, 0.96f).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (si) IconosRepro.hablar else IconosRepro.callado, null, tint = tinta, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        OnixText(if (si) "Con sonido" else "Sin sonido", size = Onix.current.text(14), color = tinta, weight = FontWeight.SemiBold)
    }
}

/** Un par de colores: el del fondo y, en medio, el de la letra. */
@Composable
private fun Muestrita(par: Par, puesto: Boolean, nombre: String, onClick: () -> Unit) {
    val e = Onix.inicio
    val orilla by animateColorAsState(if (puesto) e.texto else e.texto.copy(alpha = 0f), tween(180), label = "orilla")
    Box(Modifier.size(40.dp).semantics { contentDescription = nombre; selected = puesto }.clickableSinOnda(onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(32.dp).border(2.dp, orilla, CircleShape).padding(4.dp).clip(CircleShape).background(Color(par.fondo)).border(1.dp, e.linea, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(par.letra)))
        }
    }
}

@Composable
private fun TiraDeEstilos(datos: DatosDeVersos?, colores: Map<EstiloVersos, Int>, puesto: Int, onElegir: (Int) -> Unit) {
    val e = Onix.inicio
    val densidad = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val ancho = minOf((maxWidth - 8.dp * (EstiloVersos.entries.size - 1)) / EstiloVersos.entries.size, 64.dp)
        val escala = with(densidad) { ancho.toPx() } / ANCHO_HOJA
        val fotos = remember { mutableStateMapOf<EstiloVersos, ImageBitmap>() }
        val hechas = remember { HashMap<EstiloVersos, Int>() }
        val pedidos = EstiloVersos.entries.map { colores[it] ?: 0 }
        // De una en una y después de la grande: en un celular lento, seis a la vez la harían esperar.
        LaunchedEffect(datos, pedidos, escala) {
            val d = datos ?: return@LaunchedEffect
            val orden = EstiloVersos.entries.sortedBy { kotlin.math.abs(it.ordinal - puesto) }
            for (s in orden) {
                val huella = java.util.Objects.hash(System.identityHashCode(d), pedidos[s.ordinal], escala)
                if (hechas[s] == huella) continue
                // Al doble y luego a su tamaño: hecha tan chica, la letra sale con dientes.
                fotos[s] = withContext(Dispatchers.Default) { s.hoja(d, pedidos[s.ordinal], escala * 2).imagen(escala * 2, d.toma.hasta).asImageBitmap() }
                hechas[s] = huella
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            EstiloVersos.entries.forEachIndexed { i, s ->
                val si = i == puesto
                val orilla by animateColorAsState(if (si) e.texto else e.texto.copy(alpha = 0f), tween(180), label = "orilla")
                Column(Modifier.width(ancho).semantics { selected = si }.tocableHundido({ onElegir(i) }, 0.95f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(ANCHO_HOJA / ALTO_HOJA).border(2.dp, orilla, RoundedCornerShape(10.dp)).padding(4.dp).clip(RoundedCornerShape(6.dp)).background(e.tarjeta)) {
                        fotos[s]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) }
                    }
                    Spacer(Modifier.height(4.dp))
                    // No crece con la letra del celular: seis nombres juntos no cabrían.
                    OnixText(s.nombre, size = with(densidad) { 11.dp.toSp() }, color = if (si) e.texto else e.tenue, weight = if (si) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun Haciendo(h: Hechura.Va, onCancelar: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val lleva by animateFloatAsState(h.avance, tween(200), label = "lleva")
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(e.tarjeta).drawBehind { drawRect(e.lineaFuerte, size = size.copy(width = size.width * lleva)) }.padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnixText(
            if (h.video) "Haciendo el video… ${(h.avance * 100).roundToInt()} %" else "Haciendo la imagen…", size = o.text(14), color = e.texto, weight = FontWeight.SemiBold,
            align = TextAlign.Start, modifier = Modifier.weight(1f),
        )
        Box(Modifier.height(48.dp).clickableSinOnda(onCancelar).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { OnixText("Cancelar", size = o.text(14), color = e.texto, weight = FontWeight.Bold) }
    }
}
