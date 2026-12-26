package dev.moros.onix.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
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
import dev.moros.onix.data.Brillos
import dev.moros.onix.data.BrillosElegidos
import dev.moros.onix.data.Capas
import dev.moros.onix.data.Dibujo
import dev.moros.onix.data.Encuadre
import dev.moros.onix.data.FondoPropio
import dev.moros.onix.data.Lectura
import dev.moros.onix.data.Material
import dev.moros.onix.data.Metadatos
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.PaletaDePortada
import dev.moros.onix.data.PortadasDePlaylist
import dev.moros.onix.data.HechaAMano
import dev.moros.onix.data.HechasAMano
import dev.moros.onix.data.RecetaDePortada
import dev.moros.onix.data.PortadasVivas
import dev.moros.onix.data.PrepararPortada
import dev.moros.onix.data.Song
import dev.moros.onix.data.Viva
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.FichasDj
import dev.moros.onix.playback.RitmoDeCancion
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

private enum class CualPortada { ORIGINAL, FOTO, SE_MUEVE, ESCENA }

private enum class ParteDePortada(val nombre: String) { PORTADA("Portada"), MOVIMIENTO("Movimiento"), FONDO("Fondo") }

/** Lo escogido de la galería con su acomodo: se conserva al ir y venir entre las opciones. */
internal class Acomodo(val material: Material, /** Ancho entre alto de donde va. */ val forma: Float = 1f) {
    var encuadre by mutableStateOf(Encuadre())
    var desde by mutableStateOf(0L)
}

/**
 * Lo que va a pintar el celular, como se va escogiendo: una escena o la forma en que se mueve la foto. Si lo de antes no era de la foto (un GIF, un video o una
 * escena), la foto empieza como cualquier otra: con [conBrillos] si están prendidos los de todas. Empezar sin nada la dejaba quieta sin que nadie lo pidiera.
 */
internal class Pintado(antes: Dibujo?, conBrillos: Boolean = false) {
    /** La que Foster le hizo a mano a esta portada, si es la que se escogió. */
    var aMano by mutableStateOf(HechasAMano.receta(antes))
        private set
    var escena by mutableStateOf(Escena.de(antes?.cual))
    var movimiento by mutableStateOf(Movimiento.de(if (conBrillos && (antes == null || escena != null)) BrillosElegidos.CLAVE else antes?.cual))
    /** Una escena con sus propios colores, no con los de la portada. */
    var suyos by mutableStateOf(escena != null && antes?.colores == null)
    var fuerza by mutableFloatStateOf(antes?.fuerza ?: 1f)
    var ritmo by mutableStateOf(antes?.ritmo ?: true)
    /** Solo se mueve lo que está detrás de quien sale. */
    var atras by mutableStateOf(antes?.atras ?: false)
    /** En «Brillos», las letras también se mueven. */
    var mece by mutableStateOf(if (antes == null || escena != null) conBrillos && BrillosElegidos.mece else antes.mece)

    /** Una de las de siempre; null = quieta. */
    fun elegir(m: Movimiento?) { movimiento = m; aMano = null }
    fun elegir(r: RecetaDePortada) { movimiento = null; aMano = r }

    fun escena(colores: List<Int>?) = escena?.let { Dibujo(it.clave, colores.takeUnless { suyos }, fuerza, ritmo) }
    fun movimiento(colores: List<Int>?) = aMano?.let { HechasAMano.dibujo(it).copy(fuerza = fuerza, ritmo = ritmo) } ?: movimiento?.let { Dibujo(it.clave, colores, fuerza, ritmo, atras && it.tipo == TipoMovimiento.TAMBIEN_ATRAS, mece && it.tipo == TipoMovimiento.CON_BRILLO) }
}

/** Los tres colores de una portada, para las escenas y las luces ([PaletaDePortada]). */
@Composable
private fun rememberPaleta(imagen: ImageBitmap?): List<Int>? {
    val paleta by produceState<List<Int>?>(null, imagen) { value = imagen?.let { withContext(Dispatchers.Default) { paletaDe(it) } } }
    return paleta
}

/** La receta de esta portada, si Foster le hizo una. */
@Composable
internal fun rememberReceta(portada: ImageBitmap?): RecetaDePortada? {
    val recetas = HechasAMano.recetas
    val receta by produceState<RecetaDePortada?>(null, portada, recetas) { value = portada?.let { withContext(Dispatchers.Default) { HechasAMano.de(it.asAndroidBitmap()) } } }
    return receta
}

internal fun paletaDe(imagen: ImageBitmap): List<Int>? = runCatching {
    val b = imagen.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
    IntArray(32 * 32).also { Bitmap.createScaledBitmap(b, 32, 32, true).getPixels(it, 0, 32, 0, 0, 32, 32) }.let(PaletaDePortada::de)
}.getOrNull()

/**
 * Cambiar la portada de una canción (del celular o de internet): la suya, una foto, un GIF o video corto, o una escena de Foster; y
 * cómo se mueve la que es quieta, y lo que va detrás en el reproductor. [album] = las canciones de su álbum, para ponérsela a todas de una vez; [sonando] = es la que suena.
 */
@Composable
internal fun EditorPortada(song: Song, album: List<Song>, sonando: Boolean, onAviso: (String) -> Unit, onCerrar: () -> Unit) {
    ConTema(temaDeHoja()) {
        val e = Onix.inicio
        DialogoCompleto(onCerrar, e.fondo, claro = !e.oscuro) { barras -> PaginaPortada(song, album, barras, onAviso, onCerrar, sonando) }
    }
}

@Composable
internal fun PaginaPortada(
    song: Song, album: List<Song>, barras: WindowInsets, onAviso: (String) -> Unit, onCerrar: () -> Unit, sonando: Boolean = false,
    /** Ya escogido (para las pruebas; en la app sale de la galería). */
    alEmpezar: Material? = null,
) {
    val context = LocalContext.current
    val e = Onix.inicio
    val o = Onix.current
    val alcance = rememberCoroutineScope()
    val tenia = remember(song.id) { Metadatos.de(context, song.id).portada }
    val vivaDeAntes = remember(song.id) { Metadatos.vivaDe(context, song.id) }
    val antes = when {
        !tenia -> CualPortada.ORIGINAL
        Escena.de(vivaDeAntes?.dibujo?.cual) != null -> CualPortada.ESCENA
        vivaDeAntes != null && vivaDeAntes.dibujo == null -> CualPortada.SE_MUEVE
        else -> CualPortada.FOTO
    }
    fun lugarDe(m: Material) = if (m.tipo == Material.Tipo.FOTO) CualPortada.FOTO else CualPortada.SE_MUEVE

    var cual by remember { mutableStateOf(alEmpezar?.let(::lugarDe) ?: antes) }
    var elegidas by remember { mutableStateOf<Map<CualPortada, Acomodo>>(alEmpezar?.let { mapOf(lugarDe(it) to Acomodo(it)) }.orEmpty()) }
    val pintado = remember { Pintado(vivaDeAntes?.dibujo, conBrillos = BrillosElegidos.activo && puedeDibujarse) }
    var parte by remember { mutableStateOf(ParteDePortada.PORTADA) }
    var todoElAlbum by remember { mutableStateOf(false) }
    var recado by remember { mutableStateOf<String?>(null) }
    var trabajo by remember { mutableStateOf<Job?>(null) }
    var avance by remember { mutableFloatStateOf(0f) }
    val acomodo = elegidas[cual]
    val fondo = rememberEdicionDeFondo(song)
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

    var sinPortada by remember { mutableStateOf(false) }
    val original by produceState<ImageBitmap?>(null, song.id) { value = Artwork.original(context, song.uri, 640).also { sinPortada = it == null } }
    val actual = rememberArtwork(song.uri, 232.dp)
    val recortada by produceState<ImageBitmap?>(null, acomodo, acomodo?.encuadre, parte) {
        // En la otra pestaña se está acomodando con el dedo: ahí no hace falta.
        val a = acomodo?.takeIf { parte == ParteDePortada.MOVIMIENTO && it.material.tipo == Material.Tipo.FOTO }
        value = a?.let { PrepararPortada.recorte(it.material, it.encuadre, PUNTOS_FOTO).asImageBitmap() }
    }
    val quieta = when {
        cual == CualPortada.ORIGINAL -> original
        cual == CualPortada.FOTO && acomodo != null -> recortada
        else -> actual
    }
    // Mientras se sacan los colores valen los que ya tenía: si no, guardar enseguida la dejaría sin ellos.
    // La portada de un disco se reconoce venga del archivo o la haya puesto la persona. Mientras no hay recorte (al estar en la otra pestaña) vale lo que ya se supo de esta foto.
    var receta by remember(cual, acomodo) { mutableStateOf<RecetaDePortada?>(null) }
    val reconocible = quieta.takeIf { puedeDibujarse && (cual == CualPortada.ORIGINAL || cual == CualPortada.FOTO) }
    LaunchedEffect(reconocible, cual, acomodo, HechasAMano.recetas) {
        val foto = reconocible ?: return@LaunchedEffect
        val hallada = withContext(Dispatchers.Default) { HechasAMano.de(foto.asAndroidBitmap()) }
        if (hallada == null && pintado.aMano != null) pintado.elegir(if (BrillosElegidos.activo) Movimiento.BRILLOS else null)
        // Si no le han puesto nada, la suya es la que ya se está viendo en el reproductor.
        if (hallada != null && hallada != receta && HechasAMano.activo && (vivaDeAntes == null || cual != antes || acomodo != null)) pintado.elegir(hallada)
        receta = hallada
    }
    val propia = receta?.takeIf { HechasAMano.activo }
    val coloresDeAntes = vivaDeAntes?.dibujo?.colores.takeIf { cual == antes && acomodo == null }
    val coloresDeLaCancion = rememberPaleta(original) ?: coloresDeAntes
    val coloresDeLaFoto = rememberPaleta(quieta) ?: coloresDeAntes
    val dibujo = when (cual) {
        CualPortada.ESCENA -> pintado.escena(coloresDeLaCancion)
        CualPortada.ORIGINAL, CualPortada.FOTO -> pintado.movimiento(coloresDeLaFoto)
        CualPortada.SE_MUEVE -> null
    }
    val capas = rememberCapas(quieta, hace = puedeDibujarse && (dibujo?.pideCapas == true || parte == ParteDePortada.MOVIMIENTO && cual != CualPortada.SE_MUEVE && cual != CualPortada.ESCENA),
        // Aunque ya tenga una puesta por ti, la original sí es la suya.
        origen = song.uri.takeIf { cual == CualPortada.ORIGINAL })
    val brillos = rememberBrillos(quieta, hace = puedeDibujarse && (dibujo?.pideBrillos == true || parte == ParteDePortada.MOVIMIENTO && cual != CualPortada.SE_MUEVE && cual != CualPortada.ESCENA))
    val marco = remember { MarcoSuelto() }
    // El botón se queda con la función de la primera vez: lo que no es estado, `guardar` lo lee de aquí.
    val dibujoAhora by rememberUpdatedState(if (puedeDibujarse && (cual == CualPortada.ORIGINAL || cual == CualPortada.FOTO)) 
        BrillosElegidos.paraGuardar(dibujo, BrillosElegidos.activo || propia != null, propia?.let { HechasAMano.dibujo(it) } ?: BrillosElegidos.deTodas) else dibujo)

    fun guardar() {
        if (ocupado) return
        val dibujo = dibujoAhora
        val ids = if (todoElAlbum) album.map { it.id } else listOf(song.id)
        val a = acomodo
        val portadaIgual = a == null && cual == antes && dibujo == vivaDeAntes?.dibujo && !todoElAlbum
        val fondoIgual = !fondo.cambio
        if (portadaIgual && fondoIgual) { onCerrar(); return }
        recado = null
        avance = 0f
        trabajo = alcance.launch {
            var preparando = a?.material
            try {
                val viva = dibujo?.let { Viva(dibujo = it) }
                when {
                    portadaIgual -> Unit
                    cual == CualPortada.ORIGINAL -> withContext(Dispatchers.IO) { Metadatos.dejarOriginal(context, ids, viva) }
                    cual == CualPortada.ESCENA && dibujo != null && puedeDibujarse -> {
                        val foto = PrepararPortada.guardada(context, withContext(Dispatchers.Default) { fotoDeEscena(dibujo, 800) })
                        withContext(Dispatchers.IO) { Metadatos.ponerPortada(context, ids, foto, viva); foto.delete() }
                    }
                    a != null -> {
                        val hecha = PrepararPortada.hacer(context, a.material, a.encuadre, a.desde) { avance = it }
                        withContext(Dispatchers.IO) { Metadatos.ponerPortada(context, ids, hecha.foto, hecha.viva ?: viva); hecha.foto.delete() }
                    }
                    // La que ya tenía: para las demás de su álbum, o con otro movimiento.
                    else -> withContext(Dispatchers.IO) {
                        Metadatos.ponerPortada(context, ids, Metadatos.archivoPortada(context, song.id), if (cual == CualPortada.SE_MUEVE) vivaDeAntes else viva)
                    }
                }
                if (!fondoIgual) {
                    preparando = fondo.nuevo?.material
                    avance = 0f
                    fondo.guardar(context, song.id) { avance = it }
                }
                onAviso(
                    when {
                        portadaIgual && fondo.paraTodas -> "Fondo cambiado en todas"
                        portadaIgual -> "Fondo cambiado"
                        !fondoIgual -> "Portada y fondo cambiados"
                        todoElAlbum -> "Portada puesta en ${cuantas(ids.size)}"
                        cual == CualPortada.ORIGINAL && antes != CualPortada.ORIGINAL -> "Regresó la portada original"
                        else -> "Portada cambiada"
                    },
                )
                onCerrar()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                recado = porQueNo(preparando)
            } finally {
                trabajo = null
            }
        }
    }
    fun salir() { trabajo?.cancel(); onCerrar() }

    val luzDeEscena by produceState<ImageBitmap?>(null, cual, dibujo?.cual, dibujo?.colores) {
        val d = dibujo?.takeIf { cual == CualPortada.ESCENA } ?: return@produceState
        value = withContext(Dispatchers.Default) { runCatching { if (puedeDibujarse) fotoDeEscena(d, 96).asImageBitmap() else null }.getOrNull() }
    }
    val enFondo = parte == ParteDePortada.FONDO
    val conGolpe = if (enFondo) fondo.cual == CualFondo.ESCENA && fondo.pintado.ritmo else dibujo?.ritmo == true
    val golpe = if (conGolpe) rememberGolpeDePrueba(song, sonando) else SIN_GOLPE
    // La portada como va a quedar, quieta, para verla encima del fondo.
    val puesta = when {
        cual == CualPortada.ESCENA -> luzDeEscena
        acomodo != null -> remember(acomodo) { acomodo.material.foto.asImageBitmap() }
        else -> quieta ?: actual
    }
    val coloresDelFondo = if (cual == CualPortada.ESCENA) coloresDeLaCancion else coloresDeLaFoto
    // Cortar un video tarda; guardar lo demás no llega a un segundo.
    val cortaVideo = listOfNotNull(acomodo, fondo.nuevo).any { it.material.tipo == Material.Tipo.VIDEO }
    MarcoPortada(
        titulo = "Portada y fondo", barras = barras, luz = if (cual == CualPortada.ESCENA) luzDeEscena else acomodo?.material?.foto?.asImageBitmap() ?: quieta,
        avance = if (ocupado) (if (cortaVideo) avance else -1f) else null, forma = if (enFondo) FondoPropio.FORMA else 1f, marco = marco,
        onListo = { guardar() }, onCerrar = { salir() },
        vista = { lado ->
            when {
                enFondo -> VistaDeFondo(fondo, lado, puesta, coloresDelFondo, !ocupado, golpe)
                cual == CualPortada.ESCENA && dibujo != null -> DibujoVivo(dibujo, null, anda = true, puntos = PUNTOS_ESCENA, golpe = golpe)
                acomodo != null && (parte == ParteDePortada.PORTADA || cual == CualPortada.SE_MUEVE) -> VistaDeMaterial(acomodo, lado, !ocupado)
                else -> {
                    if (quieta != null) Image(quieta, "Portada", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().bajoElMarco(marco))
                    else if (acomodo == null) Icon(IconosRepro.cancion, "Sin portada", tint = e.tenue, modifier = Modifier.align(Alignment.Center).size(48.dp))
                    if (cual == CualPortada.SE_MUEVE) MovimientoDePortada(vivaDeAntes, null, anda = true, enElEditor = true)
                    else if (dibujo != null) MovimientoDePrueba(dibujo, quieta, capas, brillos, marco, golpe)
                }
            }
        },
        partes = {
            // En un Android que no puede pintarlos no hay movimientos que enseñar.
            Partes(ParteDePortada.entries.filter { it != ParteDePortada.MOVIMIENTO || puedeDibujarse }, parte) { parte = it }
        },
    ) {
        if (enFondo) {
            OpcionesDeFondo(fondo, song, puesta, coloresDelFondo, ocupado, recado) { recado = it }
            return@MarcoPortada
        }
        if (parte == ParteDePortada.MOVIMIENTO) {
            // Sin foto no hay qué mover (o es de internet y no hay red): lo que ya tenía no se pierde.
            val sinFoto = cual == CualPortada.ORIGINAL && sinPortada
            when (cual) {
                CualPortada.SE_MUEVE -> Nota("Tu GIF o video ya se mueve solo. Los movimientos son para la original o para una foto.")
                CualPortada.ESCENA -> Nota("Las escenas ya se mueven solas.")
                else -> if (sinFoto) Nota("No hay una portada que mover. Ponle una foto tuya o una escena de Foster.") else Movimientos(pintado, quieta, coloresDeLaFoto, capas, brillos, receta)
            }
            if (dibujo != null && !sinFoto) ComoSeSiente(pintado, song, conRitmo = true, separa = capas.capas != null, letras = brillos?.hayLetras == true)
            return@MarcoPortada
        }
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
        if (recado == null && cual != CualPortada.ESCENA) Nota(
            when {
                cual != CualPortada.ORIGINAL -> "Tócala otra vez para escoger otra."
                antes == CualPortada.ORIGINAL -> "Ponle una foto, un GIF o un pedazo de un video tuyo."
                else -> "Va a quedar como venía."
            },
        )
        acomodo?.let { AjustesDeMaterial(it, !ocupado) }
        if (puedeDibujarse) {
            TituloDeAjuste("Escenas de Foster", "Las dibuja tu celular")
            Escenas(if (cual == CualPortada.ESCENA) pintado.escena else null, if (pintado.suyos) null else coloresDeLaCancion) {
                if (!ocupado) { pintado.escena = it; cual = CualPortada.ESCENA; recado = null }
            }
            if (cual == CualPortada.ESCENA && coloresDeLaCancion != null) {
                TituloDeAjuste("Color", null)
                Seg(listOf(false to "El de la canción", true to "El suyo"), pintado.suyos, caja = e.tarjeta) { pintado.suyos = it }
            }
        } else Nota("Las escenas y los movimientos de Foster necesitan Android 13 o más nuevo.")
        if (album.size > 1) {
            TituloDeAjuste("Ponerla en", null)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pastilla("Solo esta", !todoElAlbum) { if (!ocupado) todoElAlbum = false }
                Pastilla("Todo el álbum · ${album.size}", todoElAlbum) { if (!ocupado) todoElAlbum = true }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (cual == CualPortada.SE_MUEVE || dibujo != null) Nota(notaDeMovimiento("Se mueve en el reproductor mientras suena la canción. En las listas, la mini y la notificación se queda quieta."))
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
    val esFoto = material.tipo == Material.Tipo.FOTO
    val pintado = remember(material) { Pintado(null) }
    var parte by remember(material) { mutableStateOf(ParteDePortada.PORTADA) }
    val recortada by produceState<ImageBitmap?>(null, acomodo.encuadre, parte) {
        value = if (esFoto && parte == ParteDePortada.MOVIMIENTO) PrepararPortada.recorte(material, acomodo.encuadre, PUNTOS_FOTO).asImageBitmap() else null
    }
    val colores = rememberPaleta(remember(material) { material.foto.asImageBitmap() })
    // Una playlist no tiene golpe: es de muchas canciones.
    val dibujo = if (esFoto) pintado.movimiento(colores)?.copy(ritmo = false) else null
    val capas = rememberCapas(recortada, hace = esFoto && puedeDibujarse && parte == ParteDePortada.MOVIMIENTO)
    val brillos = rememberBrillos(recortada, hace = esFoto && puedeDibujarse && parte == ParteDePortada.MOVIMIENTO)
    val marco = remember { MarcoSuelto() }
    MarcoPortada(
        titulo = "Portada", barras = barras, luz = remember(material) { material.foto.asImageBitmap() },
        avance = if (ocupado) (if (material.tipo == Material.Tipo.VIDEO) avance else -1f) else null, marco = marco,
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
                            (hecha.viva ?: dibujo?.let { Viva(dibujo = it) })?.let { PortadasVivas.poner(context, nombre, it) }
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
        vista = { lado ->
            val r = recortada
            if (parte == ParteDePortada.PORTADA || r == null) VistaDeMaterial(acomodo, lado, !ocupado)
            else {
                Image(r, "Portada", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().bajoElMarco(marco))
                if (dibujo != null) MovimientoDePrueba(dibujo, r, capas, brillos, marco)
            }
        },
        partes = if (esFoto && puedeDibujarse) { { Partes(listOf(ParteDePortada.PORTADA, ParteDePortada.MOVIMIENTO), parte) { parte = it } } } else null,
    ) {
        recado?.let { Nota(it, fuerte = true) }
        if (parte == ParteDePortada.MOVIMIENTO) {
            Movimientos(pintado, recortada, colores, capas, brillos)
            if (dibujo != null) ComoSeSiente(pintado, null, conRitmo = false, separa = capas.capas != null, letras = brillos?.hayLetras == true)
        } else AjustesDeMaterial(acomodo, !ocupado)
        Spacer(Modifier.height(16.dp))
        if (!esFoto || dibujo != null) Nota(notaDeMovimiento("Se mueve al abrir la playlist. En la Biblioteca y el Inicio se queda quieta."))
    }
}

private fun porQueNo(m: Material?): String =
    if (m?.tipo == Material.Tipo.VIDEO) "Tu celular no pudo preparar ese video. Prueba con otro." else "No se pudo guardar. Revisa que tengas espacio libre."

@Composable
internal fun notaDeMovimiento(normal: String): String =
    if (ModoLigero.activo) "El Modo ligero está prendido: se va a ver quieta. Se cambia en Ajustes, en Apariencia." else normal

// ───────── Lo que dibuja el celular ─────────

@Composable
private fun Partes(cuales: List<ParteDePortada>, actual: ParteDePortada, onElegir: (ParteDePortada) -> Unit) =
    Seg(cuales.map { it to it.nombre }, actual, caja = Onix.inicio.tarjeta, onElegir = onElegir)

/** [n] cuadros en renglones de [columnas], todos del mismo ancho aunque el último renglón no se llene. */
@Composable
private fun Rejilla(n: Int, columnas: Int, cuadro: @Composable (Int, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        for (fila in 0 until (n + columnas - 1) / columnas) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (k in 0 until columnas) {
                val i = fila * columnas + k
                if (i < n) cuadro(i, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun Escenas(elegida: Escena?, colores: List<Int>?, onElegir: (Escena) -> Unit) = Rejilla(Escena.entries.size, 4) { i, m ->
    val escena = Escena.entries[i]
    OpcionPortada(escena.nombre, null, null, elegida == escena, m, muestra = { Muestra(i, Dibujo(escena.clave, colores), null) }) { onElegir(escena) }
}

/** El movimiento escogido, en grande y encima de la foto quieta. */
@Composable
private fun MovimientoDePrueba(dibujo: Dibujo, foto: ImageBitmap?, capas: BusquedaDeCapas, brillos: Brillos?, marco: MarcoSuelto, golpe: () -> Float = SIN_GOLPE) {
    if (HechasAMano.esDeAqui(dibujo)) {
        rememberHecha(dibujo, foto)?.let { DibujoVivo(dibujo, foto, anda = true, puntos = PUNTOS_A_MANO, hecha = it, golpe = golpe) }
        return
    }
    if (dibujo.pideCapas && !capas.lista || dibujo.pideBrillos && brillos == null) return
    // Cada uno entra de cero: el que se sale de su marco, desde la foto completa.
    key(dibujo.cual) {
        DibujoVivo(
            dibujo, foto, anda = true, puntos = Movimiento.de(dibujo.cual)?.puntos ?: PUNTOS_FOTO, capas = capas.capas, brillos = brillos, marco = marco, golpe = golpe,
        )
    }
}

/** Los que separan a la persona solo salen si en esa portada se distingue bien. */
@Composable
private fun Movimientos(p: Pintado, foto: ImageBitmap?, colores: List<Int>?, capas: BusquedaDeCapas, brillos: Brillos?, receta: RecetaDePortada? = null) {
    val hay = Movimiento.entries.filter { it.tipo != TipoMovimiento.CON_FIGURA || !capas.lista || capas.capas != null && (it != Movimiento.SE_SALE || capas.capas.puedeSalir) }
    // La hecha para esta portada, si hay una, va primero.
    val primero = if (receta != null) 1 else 0
    Rejilla(hay.size + 1 + primero, 3) { i, m ->
        if (receta != null && i == 0) {
            val hecha = rememberHecha(HechasAMano.dibujo(receta), foto)
            OpcionPortada("Hecha a mano", foto, null, p.aMano == receta, m, muestra = hecha?.let { h -> { Muestra(0, HechasAMano.dibujo(receta), foto, hecha = h) } }) { p.elegir(receta) }
            return@Rejilla
        }
        val mov = hay.getOrNull(i - 1 - primero)
        // Por movimiento y no por lugar: al saberse que no hay a quién separar, los demás se recorren sin volver a empezar.
        key(mov) {
            val marco = remember { MarcoSuelto() }
            val falta = mov?.tipo == TipoMovimiento.CON_FIGURA && !capas.lista || mov?.tipo == TipoMovimiento.CON_BRILLO && brillos == null
            OpcionPortada(
                mov?.nombre ?: "Quieta", foto, null, p.aMano == null && p.movimiento == mov, m, marco = marco,
                muestra = if (mov != null && foto != null && !falta) { { Muestra(i, Dibujo(mov.clave, colores), foto, capas.capas, brillos, marco) } } else null,
            ) { p.elegir(mov) }
        }
    }
    Nota(p.aMano?.que ?: p.movimiento?.takeIf { it in hay }?.detalle ?: if (BrillosElegidos.activo || receta != null && HechasAMano.activo) "Se queda quieta, aunque las demás se muevan." else "Se queda como está.")
    if (p.movimiento?.tipo == TipoMovimiento.CON_BRILLO && brillos != null) {
        Nota(loQueBrilla(brillos))
    }
    if (!capas.lista) Nota("Buscando a quién separar del fondo…")
    else if (capas.capas == null) Nota("En esta portada no se distingue bien a nadie. Cuando sí, salen otros seis que separan a la persona del fondo.")
}

/** Una muestra chica que se mueve. Van apareciendo de una en una: el celular arma cada programa la primera vez, y todos juntos se sentirían. */
@Composable
private fun Muestra(turno: Int, dibujo: Dibujo, foto: ImageBitmap?, capas: Capas? = null, brillos: Brillos? = null, marco: MarcoSuelto? = null, hecha: HechaAMano? = null) {
    var toca by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(120L + turno * 90L); toca = true }
    if (toca) DibujoVivo(dibujo, foto, anda = true, puntos = PUNTOS_MUESTRA, cuadros = 15, capas = capas, brillos = brillos, marco = marco, hecha = hecha)
}

@Composable
internal fun ComoSeSiente(
    p: Pintado, song: Song?, conRitmo: Boolean, /** Se distingue a la persona: se puede mover solo lo de atrás. */ separa: Boolean = false,
    /** La portada trae letras: en «Brillos» también se pueden mover. */ letras: Boolean = false,
) {
    val e = Onix.inicio
    Spacer(Modifier.height(24.dp))
    if (separa && p.movimiento?.tipo == TipoMovimiento.TAMBIEN_ATRAS) {
        Interruptor("Solo lo de atrás", "Quien sale en la portada se queda quieto.", p.atras) { p.atras = it }
        Spacer(Modifier.height(16.dp))
    }
    if (letras && p.movimiento?.tipo == TipoMovimiento.CON_BRILLO) {
        Interruptor("También mover las letras", "Se mecen, y se levantan tantito cuando les pasa la luz.", p.mece) { p.mece = it }
        Spacer(Modifier.height(16.dp))
    }
    if (conRitmo) {
        val version by FichasDj.version.collectAsState()
        val sabe = remember(version, song?.id) { song != null && RitmoDeCancion.de(FichasDj.de(song.uri.toString())) != null }
        Interruptor(
            "Al ritmo de la canción",
            if (sabe) "Foster ya conoce su golpe: lo sigue mientras suena." else "Foster aprende su golpe la primera vez que la veas sonar. Si no tiene uno claro, se mueve a su paso.",
            p.ritmo,
        ) { p.ritmo = it }
        // En una escena la fuerza es la del golpe: sin él no cambia nada.
        if (p.movimiento == null && p.aMano == null && !p.ritmo) return
    }
    TituloDeAjuste("Fuerza", null)
    Seg(listOf(0.5f to "Suave", 1f to "Normal", 1.6f to "Fuerte"), p.fuerza, caja = e.tarjeta) { p.fuerza = it }
}

/** Si no es la que suena, un golpe parejo de muestra. */
@Composable
private fun rememberGolpeDePrueba(song: Song, sonando: Boolean): () -> Float =
    if (sonando) rememberGolpe(song) else remember { { RitmoDeCancion.empuje(SystemClock.uptimeMillis() / 600.0) } }

// ───────── Piezas ─────────

/** La página: lo que se está haciendo arriba (no se va al bajar) y las opciones abajo. [avance]: null = nada, −1 = guardando, 0..1. */
@Composable
private fun MarcoPortada(
    titulo: String, barras: WindowInsets, luz: ImageBitmap?, avance: Float?, onListo: () -> Unit, onCerrar: () -> Unit,
    vista: @Composable BoxScope.(Dp) -> Unit, partes: (@Composable () -> Unit)? = null,
    /** Ancho entre alto de lo que se ve arriba. */
    forma: Float = 1f, marco: MarcoSuelto = remember { MarcoSuelto() }, opciones: @Composable ColumnScope.() -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    BackHandler(onBack = onCerrar)
    DisposableEffect(Unit) { EditandoPortada.abierto = true; onDispose { EditandoPortada.abierto = false } }
    BoxWithConstraints(Modifier.fillMaxSize().background(e.fondo)) {
        // En una pantalla baja la portada cede: abajo tienen que caber las opciones.
        val lado = (((maxHeight * 0.3f).value / 8).roundToInt() * 8).coerceIn(144, 232).dp
        // Un fondo es alto y angosto: necesita más pantalla para que se le vea algo.
        val altoVista by animateDpAsState(if (forma == 1f) lado else (((maxHeight * 0.4f).value / 8).roundToInt() * 8).coerceIn(208, 320).dp, label = "altoVista")
        val anchoVista by animateDpAsState(if (forma == 1f) lado else altoVista * forma, label = "anchoVista")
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
            val esquina = RoundedCornerShape(16.dp)
            // Sin su fondo ni su sombra mientras la persona está fuera del cuadro: se vería el de antes por detrás.
            Box(
                Modifier.size(anchoVista, altoVista).graphicsLayer { shadowElevation = 16.dp.toPx() * (1f - marco.fuera); shape = esquina; clip = true }
                    .drawBehind { drawRect(e.linea, alpha = 1f - marco.fuera) },
            ) { vista(anchoVista) }
            Spacer(Modifier.height(24.dp))
            if (partes != null) {
                Box(Modifier.padding(horizontal = 16.dp)) { partes() }
                Spacer(Modifier.height(16.dp))
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                opciones()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * Lo escogido, tal como va a quedar a [lado] de ancho: se arrastra para acomodarlo y con dos dedos se acerca. El acomodo solo
 * se lee al pintar: mover el dedo no recompone nada.
 */
@Composable
internal fun VistaDeMaterial(a: Acomodo, lado: Dp, activa: Boolean, nombre: String = "Portada: arrastra para acomodarla") {
    val m = a.material
    // Lo que se ve de ancho sin acercar.
    val corto = minOf(m.ancho.toFloat(), m.alto * a.forma)
    val puede by rememberUpdatedState(activa)
    Box(
        Modifier.fillMaxSize().semantics { contentDescription = nombre }.pointerInput(a) {
            detectTransformGestures { _, arrastre, pellizco, _ ->
                if (!puede) return@detectTransformGestures
                val acercada = if (pellizco == 1f) a.encuadre else a.encuadre.conZoom(a.encuadre.zoom * pellizco, m.ancho, m.alto, a.forma)
                a.encuadre = acercada.movido(arrastre.x, arrastre.y, size.width.toFloat(), m.ancho, m.alto, a.forma)
            }
        },
        contentAlignment = Alignment.TopStart,
    ) {
        Box(
            // Mide lo suyo (más que el cuadro) y arranca en la esquina de arriba: el acomodo se cuenta desde ahí.
            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(lado * (m.ancho / corto), lado * (m.alto / corto)).graphicsLayer {
                val e = a.encuadre
                val c = e.cuadro(m.ancho, m.alto, a.forma)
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
internal fun AjustesDeMaterial(a: Acomodo, activo: Boolean, detalle: String = "Arrastra la portada para acomodarla") {
    val m = a.material
    TituloDeAjuste("Acercar", detalle)
    Deslizador(a.encuadre.zoom, 1f..Encuadre.ZOOM_MAXIMO, activo, "Acercar") { a.encuadre = a.encuadre.conZoom(it, m.ancho, m.alto, a.forma) }
    val sobra = m.duracionMs - PrepararPortada.VUELTA_MS
    if (m.tipo == Material.Tipo.VIDEO && sobra > 0) {
        TituloDeAjuste("Qué pedazo", "${tiempo(a.desde)} a ${tiempo(a.desde + PrepararPortada.VUELTA_MS)}")
        Deslizador(a.desde.toFloat(), 0f..sobra.toFloat(), activo, "Qué pedazo del video") { a.desde = it.toLong() }
    }
}

@Composable
internal fun Deslizador(valor: Float, rango: ClosedFloatingPointRange<Float>, activo: Boolean, nombre: String, onCambiar: (Float) -> Unit) {
    val e = Onix.inicio
    Slider(
        value = valor, onValueChange = onCambiar, valueRange = rango, enabled = activo,
        colors = SliderDefaults.colors(thumbColor = e.principal, activeTrackColor = e.principal, inactiveTrackColor = e.linea),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = nombre },
    )
}

@Composable
internal fun TituloDeAjuste(nombre: String, detalle: String?) {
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
internal fun Nota(texto: String, fuerte: Boolean = false) {
    val e = Onix.inicio
    OnixText(
        texto, size = Onix.current.text(12), color = if (fuerte) e.texto else e.tenue, weight = if (fuerte) FontWeight.SemiBold else FontWeight.Medium,
        align = TextAlign.Start, maxLines = 5, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

@Composable
internal fun Pastilla(texto: String, elegida: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        Modifier.height(40.dp).clip(CircleShape).background(if (elegida) e.principal else e.tarjeta).tocableHundido(onClick, 0.95f)
            .semantics { selected = elegida }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { OnixText(texto, size = Onix.current.text(14), color = if (elegida) e.sobrePrincipal else e.texto, weight = FontWeight.SemiBold) }
}

/** Un cuadro para escoger, con su imagen o (si todavía no hay) el ícono de lo que va ahí. */
@Composable
internal fun OpcionPortada(
    nombre: String, imagen: ImageBitmap?, icono: ImageVector?, elegida: Boolean, modifier: Modifier, muestra: (@Composable () -> Unit)? = null, marco: MarcoSuelto? = null, onClick: () -> Unit,
) {
    val e = Onix.inicio
    Column(modifier.tocableHundido(onClick, 0.96f).semantics { selected = elegida }, horizontalAlignment = Alignment.CenterHorizontally) {
        val forma = RoundedCornerShape(16.dp)
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(forma).border(if (elegida) 2.dp else 1.dp, if (elegida) e.texto else e.linea, forma)
                .padding(if (elegida) 4.dp else 0.dp).clip(RoundedCornerShape(if (elegida) 12.dp else 16.dp)).background(e.tarjeta),
            contentAlignment = Alignment.Center,
        ) {
            if (imagen != null) Image(imagen, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().bajoElMarco(marco))
            else if (muestra == null) Icon(icono ?: IconosRepro.cancion, null, tint = e.tenue, modifier = Modifier.size(24.dp))
            muestra?.invoke()
        }
        Spacer(Modifier.height(8.dp))
        OnixText(nombre, size = Onix.current.text(12), color = if (elegida) e.texto else e.tenue, weight = if (elegida) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2)
    }
}
