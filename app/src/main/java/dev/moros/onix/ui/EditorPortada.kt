package dev.moros.onix.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.SeekParameters
import dev.moros.onix.data.Artwork
import dev.moros.onix.data.Encuadre
import dev.moros.onix.data.Lectura
import dev.moros.onix.data.Material
import dev.moros.onix.data.Metadatos
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.PortadasDePlaylist
import dev.moros.onix.data.PortadasVivas
import dev.moros.onix.data.PrepararPortada
import dev.moros.onix.data.Song
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private enum class CualPortada { ORIGINAL, FOTO, SE_MUEVE }

/** Lo escogido de la galería con su acomodo: se conserva al ir y venir entre las opciones. */
private class Acomodo(val material: Material) {
    var encuadre by mutableStateOf(Encuadre())
    var desde by mutableStateOf(0L)
}

/**
 * Cambiar la portada de una canción (del celular o de internet): la suya, una foto, o un GIF o video corto que se mueve en el
 * reproductor. [album] = las canciones de su álbum, para ponérsela a todas de una vez.
 */
@Composable
internal fun EditorPortada(song: Song, album: List<Song>, onAviso: (String) -> Unit, onCerrar: () -> Unit) {
    ConTema(temaDeHoja()) {
        val e = Onix.inicio
        DialogoCompleto(onCerrar, e.fondo, claro = !e.oscuro) { barras -> PaginaPortada(song, album, barras, onAviso, onCerrar) }
    }
}

@Composable
internal fun PaginaPortada(
    song: Song, album: List<Song>, barras: WindowInsets, onAviso: (String) -> Unit, onCerrar: () -> Unit,
    /** Ya escogido (para las pruebas; en la app sale de la galería). */
    alEmpezar: Material? = null,
) {
    val context = LocalContext.current
    val e = Onix.inicio
    val o = Onix.current
    val alcance = rememberCoroutineScope()
    val tenia = remember(song.id) { Metadatos.de(context, song.id).portada }
    val vivaDeAntes = remember(song.id) { Metadatos.vivaDe(context, song.id) }
    val antes = when { !tenia -> CualPortada.ORIGINAL; vivaDeAntes != null -> CualPortada.SE_MUEVE; else -> CualPortada.FOTO }
    fun lugarDe(m: Material) = if (m.tipo == Material.Tipo.FOTO) CualPortada.FOTO else CualPortada.SE_MUEVE

    var cual by remember { mutableStateOf(alEmpezar?.let(::lugarDe) ?: antes) }
    var elegidas by remember { mutableStateOf<Map<CualPortada, Acomodo>>(alEmpezar?.let { mapOf(lugarDe(it) to Acomodo(it)) }.orEmpty()) }
    var todoElAlbum by remember { mutableStateOf(false) }
    var recado by remember { mutableStateOf<String?>(null) }
    var trabajo by remember { mutableStateOf<Job?>(null) }
    var avance by remember { mutableFloatStateOf(0f) }
    val acomodo = elegidas[cual]
    val ocupado = trabajo != null

    fun abrir(uri: Uri?, pedido: CualPortada) {
        if (uri == null) return
        recado = "Abriendo…"
        alcance.launch {
            when (val l = PrepararPortada.leer(context, uri)) {
                is Lectura.No -> recado = l.porQue
                is Lectura.Lista -> {
                    val lugar = lugarDe(l.material)
                    elegidas = elegidas + (lugar to Acomodo(l.material))
                    cual = lugar
                    recado = when {
                        pedido == CualPortada.SE_MUEVE && lugar == CualPortada.FOTO -> "Esa imagen no se mueve: quedó como foto."
                        else -> null
                    }
                }
            }
        }
    }
    val pedirFoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { abrir(it, CualPortada.FOTO) }
    val pedirMovil = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { abrir(it, CualPortada.SE_MUEVE) }

    fun guardar() {
        if (ocupado) return
        val ids = if (todoElAlbum) album.map { it.id } else listOf(song.id)
        val a = acomodo
        // Nada que cambiar.
        if (a == null && cual == antes && !todoElAlbum) { onCerrar(); return }
        recado = null
        avance = 0f
        trabajo = alcance.launch {
            try {
                when {
                    cual == CualPortada.ORIGINAL -> withContext(Dispatchers.IO) { Metadatos.quitarPortada(context, ids) }
                    a != null -> {
                        val hecha = PrepararPortada.hacer(context, a.material, a.encuadre, a.desde) { avance = it }
                        withContext(Dispatchers.IO) { Metadatos.ponerPortada(context, ids, hecha.foto, hecha.viva); hecha.foto.delete() }
                    }
                    // La que ya tenía, ahora también para las demás de su álbum.
                    else -> withContext(Dispatchers.IO) {
                        Metadatos.ponerPortada(context, ids - song.id, Metadatos.archivoPortada(context, song.id), vivaDeAntes)
                    }
                }
                onAviso(if (cual == CualPortada.ORIGINAL) "Regresó la portada original" else if (todoElAlbum) "Portada puesta en ${cuantas(ids.size)}" else "Portada cambiada")
                onCerrar()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                recado = porQueNo(a?.material)
            } finally {
                trabajo = null
            }
        }
    }
    fun salir() { trabajo?.cancel(); onCerrar() }

    val original by produceState<ImageBitmap?>(null, song.id) { value = Artwork.original(context, song.uri, 400) }
    val actual = rememberArtwork(song.uri, 232.dp)
    val quieta = if (cual == CualPortada.ORIGINAL) original else actual
    MarcoPortada(
        titulo = "Portada", barras = barras, luz = acomodo?.material?.foto?.asImageBitmap() ?: quieta,
        avance = if (ocupado) (if (acomodo?.material?.tipo == Material.Tipo.VIDEO) avance else -1f) else null,
        onListo = ::guardar, onCerrar = ::salir,
        vista = { lado ->
            if (acomodo != null) VistaDeMaterial(acomodo, lado, !ocupado)
            else {
                if (quieta != null) Image(quieta, "Portada", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(IconosRepro.cancion, "Sin portada", tint = e.tenue, modifier = Modifier.align(Alignment.Center).size(48.dp))
                if (cual == CualPortada.SE_MUEVE) MovimientoDePortada(vivaDeAntes, anda = true, enElEditor = true)
            }
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OpcionPortada("La original", original, null, cual == CualPortada.ORIGINAL, Modifier.weight(1f)) { if (!ocupado) { cual = CualPortada.ORIGINAL; recado = null } }
            listOf(
                Triple(CualPortada.FOTO, "Tu foto", Icons.Outlined.Image),
                Triple(CualPortada.SE_MUEVE, "GIF o video", Icons.Outlined.SmartDisplay),
            ).forEach { (lugar, nombre, icono) ->
                val muestra = elegidas[lugar]?.material?.foto?.let { b -> remember(b) { b.asImageBitmap() } } ?: actual.takeIf { antes == lugar }
                OpcionPortada(nombre, muestra, icono, cual == lugar, Modifier.weight(1f)) {
                    if (ocupado) return@OpcionPortada
                    // La primera vez, o al tocarla ya puesta, se abre la galería; si no, solo se regresa a la que habías escogido.
                    if (muestra == null || cual == lugar) {
                        if (lugar == CualPortada.FOTO) pedirFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        else pedirMovil.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    } else { cual = lugar; recado = null }
                }
            }
        }
        recado?.let { Nota(it, fuerte = true) }
        if (recado == null) Nota(if (cual == CualPortada.ORIGINAL && elegidas.isEmpty()) "Ponle una foto, un GIF o un pedazo de un video tuyo." else if (cual == CualPortada.ORIGINAL) "Va a quedar como venía." else "Tócala otra vez para escoger otra.")
        acomodo?.let { AjustesDeMaterial(it, !ocupado) }
        if (album.size > 1) {
            TituloDeAjuste("Ponerla en", null)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pastilla("Solo esta", !todoElAlbum) { if (!ocupado) todoElAlbum = false }
                Pastilla("Todo el álbum · ${album.size}", todoElAlbum) { if (!ocupado) todoElAlbum = true }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (cual == CualPortada.SE_MUEVE) Nota(notaDeMovimiento("Se mueve en el reproductor mientras suena la canción. En las listas, la mini y la notificación se queda quieta."))
        Nota(
            if (song.esRemota) "Se guarda en Foster y sale cada vez que pongas esta canción, también si luego la descargas."
            else "Se guarda en Foster. Tu archivo no se toca y las demás apps siguen viendo la original.",
        )
    }
}

/**
 * Acomodar lo que se acaba de escoger para una playlist. [onLista] recibe el nombre de la foto ya guardada (con su movimiento, si
 * trae), como los de [PortadasDePlaylist].
 */
@Composable
internal fun AcomodarPortada(material: Material, playlistId: String, onLista: (String) -> Unit, onCerrar: () -> Unit) {
    ConTema(temaDeHoja()) {
        val e = Onix.inicio
        DialogoCompleto(onCerrar, e.fondo, claro = !e.oscuro) { barras -> PaginaAcomodar(material, playlistId, barras, onLista, onCerrar) }
    }
}

@Composable
internal fun PaginaAcomodar(material: Material, playlistId: String, barras: WindowInsets, onLista: (String) -> Unit, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val acomodo = remember(material) { Acomodo(material) }
    var trabajo by remember { mutableStateOf<Job?>(null) }
    var avance by remember { mutableFloatStateOf(0f) }
    var recado by remember { mutableStateOf<String?>(null) }
    val ocupado = trabajo != null
    MarcoPortada(
        titulo = "Portada", barras = barras, luz = remember(material) { material.foto.asImageBitmap() },
        avance = if (ocupado) (if (material.tipo == Material.Tipo.VIDEO) avance else -1f) else null,
        onListo = {
            if (!ocupado) {
                recado = null
                avance = 0f
                trabajo = alcance.launch {
                    try {
                        val hecha = PrepararPortada.hacer(context, material, acomodo.encuadre, acomodo.desde) { avance = it }
                        val nombre = PortadasDePlaylist.nombreNuevo(playlistId)
                        withContext(Dispatchers.IO) {
                            hecha.foto.copyTo(PortadasDePlaylist.archivo(context, nombre), overwrite = true)
                            hecha.foto.delete()
                            if (hecha.viva != null) PortadasVivas.poner(context, nombre, hecha.viva)
                        }
                        onLista(nombre)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (t: Throwable) {
                        recado = porQueNo(material)
                    } finally {
                        trabajo = null
                    }
                }
            }
        },
        onCerrar = { trabajo?.cancel(); onCerrar() },
        vista = { lado -> VistaDeMaterial(acomodo, lado, !ocupado) },
    ) {
        recado?.let { Nota(it, fuerte = true) }
        AjustesDeMaterial(acomodo, !ocupado)
        Spacer(Modifier.height(16.dp))
        if (material.tipo != Material.Tipo.FOTO) Nota(notaDeMovimiento("Se mueve al abrir la playlist. En la Biblioteca y el Inicio se queda quieta."))
    }
}

private fun porQueNo(m: Material?): String =
    if (m?.tipo == Material.Tipo.VIDEO) "Tu celular no pudo preparar ese video. Prueba con otro." else "No se pudo guardar. Revisa que tengas espacio libre."

@Composable
private fun notaDeMovimiento(normal: String): String =
    if (ModoLigero.activo) "El Modo ligero está prendido: se va a ver quieta. Se cambia en Ajustes, en Apariencia." else normal

// ───────── Piezas ─────────

/** La página: lo que se está haciendo arriba (no se va al bajar) y las opciones abajo. [avance]: null = nada, −1 = guardando, 0..1. */
@Composable
private fun MarcoPortada(
    titulo: String, barras: WindowInsets, luz: ImageBitmap?, avance: Float?, onListo: () -> Unit, onCerrar: () -> Unit,
    vista: @Composable BoxScope.(Dp) -> Unit, opciones: @Composable ColumnScope.() -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    BackHandler(onBack = onCerrar)
    DisposableEffect(Unit) { EditandoPortada.abierto = true; onDispose { EditandoPortada.abierto = false } }
    BoxWithConstraints(Modifier.fillMaxSize().background(e.fondo)) {
        // En una pantalla baja la portada cede: abajo tienen que caber las opciones.
        val lado = (((maxHeight * 0.3f).value / 8).roundToInt() * 8).coerceIn(144, 232).dp
        FondoDeAbanico(luz, e.fondo, null) { 0f }
        Column(Modifier.fillMaxSize().windowInsetsPadding(barras), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clickableSinOnda(onCerrar), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Salir sin guardar", tint = e.texto, modifier = Modifier.size(24.dp))
                }
                OnixText(titulo, size = o.text(20), color = e.texto, weight = FontWeight.ExtraBold, align = TextAlign.Start, modifier = Modifier.weight(1f).padding(start = 4.dp))
                Box(
                    Modifier.height(40.dp).clip(CircleShape).background(if (avance == null) e.principal else e.tarjeta)
                        .tocableHundido({ if (avance == null) onListo() }, 0.95f).padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OnixText(
                        when { avance == null -> "Listo"; avance < 0f -> "Guardando…"; else -> "Preparando ${(avance * 100).roundToInt()} %" },
                        size = o.text(14), color = if (avance == null) e.sobrePrincipal else e.texto, weight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val forma = RoundedCornerShape(16.dp)
            Box(Modifier.size(lado).shadow(16.dp, forma).clip(forma).background(e.linea)) { vista(lado) }
            Spacer(Modifier.height(24.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                opciones()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * Lo escogido, tal como va a quedar en un cuadro de [lado]: se arrastra para acomodarlo y con dos dedos se acerca. El acomodo solo
 * se lee al pintar: mover el dedo no recompone nada.
 */
@Composable
private fun VistaDeMaterial(a: Acomodo, lado: Dp, activa: Boolean) {
    val m = a.material
    val corto = minOf(m.ancho, m.alto).toFloat()
    val puede by rememberUpdatedState(activa)
    Box(
        Modifier.fillMaxSize().semantics { contentDescription = "Portada: arrastra para acomodarla" }.pointerInput(a) {
            detectTransformGestures { _, arrastre, pellizco, _ ->
                if (!puede) return@detectTransformGestures
                val acercada = if (pellizco == 1f) a.encuadre else a.encuadre.conZoom(a.encuadre.zoom * pellizco, m.ancho, m.alto)
                a.encuadre = acercada.movido(arrastre.x, arrastre.y, size.width.toFloat(), m.ancho, m.alto)
            }
        },
        contentAlignment = Alignment.TopStart,
    ) {
        Box(
            // Mide lo suyo (más que el cuadro) y arranca en la esquina de arriba: el acomodo se cuenta desde ahí.
            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(lado * (m.ancho / corto), lado * (m.alto / corto)).graphicsLayer {
                val e = a.encuadre
                val c = e.cuadro(m.ancho, m.alto)
                val k = lado.toPx() / c.lado
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = e.zoom
                scaleY = e.zoom
                translationX = -c.izq * k
                translationY = -c.arriba * k
            },
        ) {
            Image(remember(m) { m.foto.asImageBitmap() }, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            when (m.tipo) {
                Material.Tipo.FOTO -> Unit
                Material.Tipo.ANIMADA -> AnimadaDePrueba(m)
                // Mientras se corta se suelta: el celular necesita ese lector de video para cortarlo.
                Material.Tipo.VIDEO -> if (activa) VideoDePrueba(a)
            }
        }
    }
}

@Composable
private fun AnimadaDePrueba(m: Material) {
    val dibujo by produceState<android.graphics.drawable.Drawable?>(null, m) {
        value = withContext(Dispatchers.IO) { PrepararPortada.animacionCompleta(File(requireNotNull(m.uri.path)), 480) }
    }
    dibujo?.let { DibujoAnimado(it, anda = !ModoLigero.activo) }
}

/** El video de la galería dando vueltas en el pedazo escogido, sin sonido. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun VideoDePrueba(a: Acomodo) {
    val context = LocalContext.current
    val motor = remember(a) {
        motorSinSonido(context).apply {
            setSeekParameters(SeekParameters.CLOSEST_SYNC)
            setMediaItem(MediaItem.fromUri(a.material.uri))
            prepare()
            playWhenReady = true
        }
    }
    LaunchedEffect(motor, a.desde) {
        motor.seekTo(a.desde)
        while (true) {
            delay(100)
            // Solo se mira si ya se pasó: el salto cae en el cuadro completo más cercano, que puede quedar varios segundos antes.
            if (motor.playbackState == Player.STATE_ENDED || motor.currentPosition > a.desde + PrepararPortada.VUELTA_MS) motor.seekTo(a.desde)
        }
    }
    VistaDeVideo(motor)
}

@Composable
private fun AjustesDeMaterial(a: Acomodo, activo: Boolean) {
    val m = a.material
    TituloDeAjuste("Acercar", "Arrastra la portada para acomodarla")
    Deslizador(a.encuadre.zoom, 1f..Encuadre.ZOOM_MAXIMO, activo, "Acercar") { a.encuadre = a.encuadre.conZoom(it, m.ancho, m.alto) }
    val sobra = m.duracionMs - PrepararPortada.VUELTA_MS
    if (m.tipo == Material.Tipo.VIDEO && sobra > 0) {
        TituloDeAjuste("Qué pedazo", "${tiempo(a.desde)} a ${tiempo(a.desde + PrepararPortada.VUELTA_MS)}")
        Deslizador(a.desde.toFloat(), 0f..sobra.toFloat(), activo, "Qué pedazo del video") { a.desde = it.toLong() }
    }
}

@Composable
private fun Deslizador(valor: Float, rango: ClosedFloatingPointRange<Float>, activo: Boolean, nombre: String, onCambiar: (Float) -> Unit) {
    val e = Onix.inicio
    Slider(
        value = valor, onValueChange = onCambiar, valueRange = rango, enabled = activo,
        colors = SliderDefaults.colors(thumbColor = e.principal, activeTrackColor = e.principal, inactiveTrackColor = e.linea),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = nombre },
    )
}

@Composable
private fun TituloDeAjuste(nombre: String, detalle: String?) {
    val e = Onix.inicio
    val o = Onix.current
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText(nombre, size = o.text(15), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start)
        if (detalle != null) {
            Spacer(Modifier.width(16.dp))
            OnixText(detalle, size = o.text(12), color = e.tenue, align = TextAlign.End, maxLines = 2, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun Nota(texto: String, fuerte: Boolean = false) {
    val e = Onix.inicio
    OnixText(
        texto, size = Onix.current.text(12), color = if (fuerte) e.texto else e.tenue, weight = if (fuerte) FontWeight.SemiBold else FontWeight.Medium,
        align = TextAlign.Start, maxLines = 5, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

@Composable
private fun Pastilla(texto: String, elegida: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        Modifier.height(40.dp).clip(CircleShape).background(if (elegida) e.principal else e.tarjeta).tocableHundido(onClick, 0.95f)
            .semantics { selected = elegida }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { OnixText(texto, size = Onix.current.text(14), color = if (elegida) e.sobrePrincipal else e.texto, weight = FontWeight.SemiBold) }
}

/** Un cuadro para escoger, con su imagen o (si todavía no hay) el ícono de lo que va ahí. */
@Composable
private fun OpcionPortada(nombre: String, imagen: ImageBitmap?, icono: ImageVector?, elegida: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val e = Onix.inicio
    Column(modifier.tocableHundido(onClick, 0.96f).semantics { selected = elegida }, horizontalAlignment = Alignment.CenterHorizontally) {
        val forma = RoundedCornerShape(16.dp)
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(forma).border(if (elegida) 2.dp else 1.dp, if (elegida) e.texto else e.linea, forma)
                .padding(if (elegida) 4.dp else 0.dp).clip(RoundedCornerShape(if (elegida) 12.dp else 16.dp)).background(e.tarjeta),
            contentAlignment = Alignment.Center,
        ) {
            if (imagen != null) Image(imagen, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(icono ?: IconosRepro.cancion, null, tint = e.tenue, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(8.dp))
        OnixText(nombre, size = Onix.current.text(12), color = if (elegida) e.texto else e.tenue, weight = if (elegida) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2)
    }
}
