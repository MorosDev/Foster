package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import android.content.Context
import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NorthWest
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.ArtistasSeguidos
import dev.moros.onix.data.Avance
import dev.moros.onix.data.ConVersiones
import dev.moros.onix.data.GrupoBusqueda
import dev.moros.onix.data.InnerTube
import dev.moros.onix.data.ListaYt
import dev.moros.onix.data.ListasYt
import dev.moros.onix.data.MejorResultado
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.ResultadosBusqueda
import dev.moros.onix.data.Song
import dev.moros.onix.data.agruparVersiones
import dev.moros.onix.data.cantidad
import dev.moros.onix.data.coincideBusqueda
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.data.rememberImagenRemotaOFallo
import dev.moros.onix.data.versionBusqueda
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

// ───────────────────────── La barra ─────────────────────────

/**
 * La barra de búsqueda. El texto gris ([fantasma]) completa con tu búsqueda reciente que empieza igual, pero
 * NUNCA se usa sin que lo pidas: Buscar en el teclado busca solo lo que escribiste. Se acepta tocándolo o
 * deslizando el dedo a la derecha sobre la barra.
 */
@Composable
internal fun BarraBusqueda(
    texto: String,
    onTexto: (String) -> Unit,
    fantasma: String?,
    onBuscar: () -> Unit,
    onLimpiar: () -> Unit,
    onAtras: () -> Unit,
    onDictar: () -> Unit,
    onPersonalizar: () -> Unit,
    enfocar: Boolean,
) {
    val o = Onix.current
    val e = Onix.inicio
    val teclado = LocalSoftwareKeyboardController.current
    val foco = remember { FocusRequester() }
    if (enfocar) LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    // El cursor se guarda aquí; el texto manda desde afuera (lo pueden cambiar las sugerencias o la voz).
    var valor by remember { mutableStateOf(TextFieldValue(texto, TextRange(texto.length))) }
    if (valor.text != texto) valor = TextFieldValue(texto, TextRange(texto.length))
    val alFinal = valor.selection.collapsed && valor.selection.end == valor.text.length
    val resto = fantasma?.takeIf { alFinal && it.isNotEmpty() }
    val aceptar by rememberUpdatedState {
        if (resto != null) {
            val nuevo = valor.text + resto
            valor = TextFieldValue(nuevo, TextRange(nuevo.length))
            onTexto(nuevo)
        }
    }
    val estilo = TextStyle(fontFamily = o.bodyFont, fontSize = o.text(15), color = e.texto)
    val medidor = rememberTextMeasurer()
    val umbral = with(LocalDensity.current) { 40.dp.toPx() }
    Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickableSinOnda(onAtras), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = e.texto, modifier = Modifier.size(24.dp))
        }
        Row(
            Modifier.weight(1f).height(48.dp).tarjeta(RoundedCornerShape(24.dp))
                .pointerInput(resto != null) {
                    if (resto == null) return@pointerInput
                    // Mira el dedo antes que el campo (para no quitarle el cursor ni la selección a nadie)
                    // y solo se queda con el gesto si es un deslizamiento claro a la derecha.
                    awaitEachGesture {
                        val abajo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var dx = 0f
                        var dy = 0f
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                            if (!c.pressed) break
                            dx += c.position.x - c.previousPosition.x
                            dy += c.position.y - c.previousPosition.y
                            if (dx > umbral && abs(dx) > abs(dy) * 1.5f) {
                                c.consume()
                                aceptar()
                                break
                            }
                        }
                    }
                }
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, tint = e.tenue, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            BasicTextField(
                value = valor,
                onValueChange = { valor = it; if (it.text != texto) onTexto(it.text) },
                singleLine = true,
                textStyle = estilo,
                cursorBrush = SolidColor(e.texto),
                // Sin autocorrector: el teclado no debe cambiar lo que escribiste por otra cosa.
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false,
                    capitalization = KeyboardCapitalization.None),
                keyboardActions = KeyboardActions(onSearch = { teclado?.hide(); onBuscar() }),
                modifier = Modifier.weight(1f).focusRequester(foco),
                decorationBox = { campo ->
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (valor.text.isEmpty()) {
                            OnixText("¿Qué quieres oír?", size = o.text(15), color = e.tenue, align = TextAlign.Start, numerosFijos = false)
                        }
                        campo()
                        if (resto != null) {
                            val ancho = remember(valor.text, estilo) { medidor.measure(valor.text, estilo).size.width }
                            val libre = constraints.maxWidth - ancho
                            val minimo = with(LocalDensity.current) { 56.dp.toPx() }
                            // Si lo escrito ya llena la barra, no hay dónde enseñarlo bien: mejor nada.
                            if (libre > minimo) {
                                Row(
                                    Modifier.offset { IntOffset(ancho, 0) }.widthIn(max = with(LocalDensity.current) { libre.toDp() })
                                        .clickableSinOnda { aceptar() },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OnixText(resto, size = o.text(15), color = e.tenue.copy(alpha = 0.7f), align = TextAlign.Start,
                                        numerosFijos = false, modifier = Modifier.weight(1f, fill = false))
                                    Spacer(Modifier.width(8.dp))
                                    Box(Modifier.size(width = 24.dp, height = 20.dp).border(1.dp, e.linea, RoundedCornerShape(6.dp)),
                                        contentAlignment = Alignment.Center) {
                                        OnixText("→", size = o.text(11), color = e.tenue)
                                    }
                                }
                            }
                        }
                    }
                },
            )
            if (texto.isNotEmpty()) {
                Box(Modifier.size(48.dp).clickableSinOnda(onLimpiar), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Borrar", tint = e.tenue, modifier = Modifier.size(20.dp))
                }
            } else {
                Box(Modifier.size(48.dp).clickableSinOnda(onDictar), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Mic, "Buscar con la voz", tint = e.tenue, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(48.dp).clip(CircleShape).clickableSinOnda(onPersonalizar), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Tune, "Personalizar búsqueda", tint = e.texto, modifier = Modifier.size(22.dp))
        }
    }
}

/** Las categorías en píldoras, con cuántas hay. La elegida se acomoda a la vista. */
@Composable
internal fun ChipsBusqueda(
    categorias: List<GrupoBusqueda>, elegida: GrupoBusqueda?, total: (GrupoBusqueda) -> String,
    animar: Boolean, onElegir: (GrupoBusqueda?) -> Unit,
) {
    val o = Onix.current
    val e = Onix.inicio
    val scroll = rememberScrollState()
    val posiciones = remember { mutableStateMapOf<GrupoBusqueda?, Int>() }
    LaunchedEffect(elegida) {
        val x = posiciones[elegida] ?: return@LaunchedEffect
        val destino = (x - 64).coerceAtLeast(0)
        if (animar) scroll.animateScrollTo(destino) else scroll.scrollTo(destino)
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf<GrupoBusqueda?>(null) + categorias).forEach { g ->
            val si = g == elegida
            val fondo by androidx.compose.animation.animateColorAsState(if (si) e.texto else e.tarjeta, tween(if (animar) 180 else 0), label = "chip")
            val tinta = if (si) e.fondo else e.texto
            Row(
                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(fondo)
                    .onGloballyPositioned { posiciones[g] = it.positionInParent().x.toInt() }
                    .clickableSinOnda { onElegir(g) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnixText(g?.titulo ?: "Todo", size = o.text(14), color = tinta, weight = FontWeight.SemiBold, numerosFijos = false)
                if (g != null) {
                    Spacer(Modifier.width(6.dp))
                    OnixText(total(g), size = o.text(12), color = tinta.copy(alpha = 0.6f), weight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ───────────────────────── Sin escribir ─────────────────────────

/** Algo que abriste desde la búsqueda (para "Abriste hace poco"). */
@Serializable
internal data class AbiertoBusqueda(
    val tipo: String,
    val titulo: String,
    val sub: String = "",
    val foto: String? = null,
    val canal: String? = null,
    val cancion: Recomendacion? = null,
    val lista: ListaYt? = null,
) {
    val clave get() = "$tipo:${cancion?.clave ?: lista?.id ?: canal ?: titulo}"
}

/** Lo último que abriste desde la búsqueda (6, lo más nuevo arriba). Se guarda solo en el celular. */
internal object AbiertosBusqueda {
    private const val MAX = 6
    private val json = Json { ignoreUnknownKeys = true }
    private fun prefs(c: Context) = c.getSharedPreferences("busquedas", Context.MODE_PRIVATE)
    var lista by mutableStateOf<List<AbiertoBusqueda>?>(null)
        private set

    fun leer(c: Context): List<AbiertoBusqueda> = lista ?: runCatching {
        json.decodeFromString<List<AbiertoBusqueda>>(prefs(c).getString("abiertos", null) ?: "[]")
    }.getOrDefault(emptyList()).also { lista = it }

    fun anotar(c: Context, a: AbiertoBusqueda) {
        // Las listas pueden traer cientos de canciones: se guarda solo lo necesario para volver a abrirla.
        val ligero = a.copy(lista = a.lista?.copy(canciones = emptyList()))
        val nueva = (listOf(ligero) + leer(c).filterNot { it.clave == ligero.clave }).take(MAX)
        lista = nueva
        prefs(c).edit().putString("abiertos", json.encodeToString(nueva)).apply()
    }

    fun borrar(c: Context) {
        lista = emptyList()
        prefs(c).edit().remove("abiertos").apply()
    }
}

/** El buscador abierto sin nada escrito: búsquedas recientes y lo que abriste hace poco. */
@Composable
internal fun InicioBusqueda(
    recientes: List<String>,
    abiertos: List<AbiertoBusqueda>,
    vista: VistaBusqueda,
    onBuscar: (String) -> Unit,
    onQuitar: (String) -> Unit,
    onBorrarTodo: () -> Unit,
    onAbrir: (AbiertoBusqueda) -> Unit,
    onPegarLink: (() -> Unit)?,
    onReconocer: () -> Unit,
) {
    val o = Onix.current
    val e = Onix.inicio
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onPegarLink != null) PildoraBusqueda(Icons.Outlined.ContentPaste, "Pegar link", onClick = onPegarLink)
            PildoraBusqueda(Icons.Outlined.GraphicEq, "¿Qué suena?", onClick = onReconocer)
        }
        if (recientes.isEmpty() && abiertos.isEmpty()) {
            VacioBusqueda(Icons.Outlined.Search, "Busca lo que quieras", "Canciones, artistas, álbumes, playlists o videos. También puedes pegar un link.")
            return
        }
        if (recientes.isNotEmpty()) {
            Subtitulo("Búsquedas recientes", "Borrar todo", onBorrarTodo)
            recientes.forEach { r ->
                Row(Modifier.fillMaxWidth().height(48.dp).clickableSinOnda { onBuscar(r) }.padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.History, null, tint = e.tenue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(16.dp))
                    OnixText(r, size = o.text(15), color = e.texto, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
                    Box(Modifier.size(48.dp).clickableSinOnda { onQuitar(r) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, "Quitar $r", tint = e.tenue, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (abiertos.isNotEmpty()) {
            Subtitulo("Abriste hace poco")
            abiertos.forEach { a ->
                FilaGeneral(
                    foto = a.foto ?: a.cancion?.portada ?: a.lista?.portada, redonda = a.tipo == "artista", vista = vista,
                    titulo = a.titulo, sub = a.sub, onClick = { onAbrir(a) },
                    final = { if (a.tipo != "cancion") FlechaFila() },
                )
            }
        }
    }
}

@Composable
private fun Subtitulo(texto: String, accion: String? = null, onAccion: () -> Unit = {}) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText(texto.uppercase(), size = o.text(11), color = e.tenue, weight = FontWeight.SemiBold, letterSpacing = 0.9.sp,
            align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
        if (accion != null) OnixText(accion, size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold,
            modifier = Modifier.clickableSinOnda(onAccion).padding(8.dp))
    }
}

@Composable
private fun PildoraBusqueda(icono: androidx.compose.ui.graphics.vector.ImageVector?, texto: String, elegida: Boolean = false, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (elegida) e.texto else e.tarjeta)
        .tocableHundido(onClick, 0.95f).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icono != null) {
            Icon(icono, null, tint = if (elegida) e.fondo else e.texto, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        OnixText(texto, size = o.text(14), color = if (elegida) e.fondo else e.texto, weight = FontWeight.SemiBold, numerosFijos = false)
    }
}

// ───────────────────────── Escribiendo ─────────────────────────

/** Una sugerencia: lo escrito normal y lo que falta en negritas; ↖ la pone en la barra sin buscar. */
@Composable
internal fun FilaSugerencia(texto: String, escrito: String, deHistorial: Boolean, onBuscar: () -> Unit, onLlenar: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val marcado = remember(texto, escrito) { negritaResto(texto, escrito) }
    Row(Modifier.fillMaxWidth().height(48.dp).clickableSinOnda(onBuscar).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (deHistorial) Icons.Outlined.History else Icons.Outlined.Search, null, tint = e.tenue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        OnixText(marcado, size = o.text(15), color = e.texto, align = TextAlign.Start, modifier = Modifier.weight(1f))
        Box(Modifier.size(48.dp).clickableSinOnda(onLlenar), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.NorthWest, "Poner en la barra", tint = e.tenue, modifier = Modifier.size(18.dp))
        }
    }
}

private fun negritaResto(texto: String, escrito: String): AnnotatedString = buildAnnotatedString {
    val q = escrito.trim()
    if (q.isNotEmpty() && texto.startsWith(q, ignoreCase = true)) {
        append(texto.substring(0, q.length))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(texto.substring(q.length)) }
    } else {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(texto) }
    }
}

/** El primer renglón mientras escribes: algo tuyo que ya es "una cosa" (un artista o una canción), con foto. */
@Composable
internal fun FilaCosaTuya(cancion: Song?, artista: String?, vista: VistaBusqueda, onCancion: (Song) -> Unit, onArtista: (String) -> Unit) {
    if (artista != null) {
        val foto = dev.moros.onix.grimorio.rememberFotoDelArtista(artista)
        FilaGeneral(foto, true, vista, artista, "Artista · en tus canciones", onClick = { onArtista(artista) })
    } else if (cancion != null) {
        val o = Onix.current
        val e = Onix.inicio
        Row(Modifier.fillMaxWidth().height(vista.alto.dp).clickableSinOnda { onCancion(cancion) }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ArtThumb(cancion, vista.tam.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                OnixText(cancion.title, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FlechaDescargada()
                    OnixText("Canción · ${cancion.artist}", size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false)
                }
            }
        }
    }
}

// ───────────────────────── Resultados ─────────────────────────

/** Todo lo que la lista de resultados necesita de afuera. */
internal class AccionesBusqueda(
    val escuchar: (Recomendacion) -> Unit,
    val menu: (Recomendacion) -> Unit,
    val descargar: (Recomendacion) -> Unit,
    val detener: (Recomendacion) -> Unit,
    val avance: (Recomendacion) -> Avance?,
    val cola: (Recomendacion) -> Unit,
    val abrirArtista: (InnerTube.ArtistaYt) -> Unit,
    val abrirLista: (ListaYt) -> Unit,
    val tocarLista: (ListaYt, Int) -> Unit,
    val sonando: String?,
    val tocando: Boolean,
    val preparando: String?,
    val elegir: (GrupoBusqueda?) -> Unit,
    val anotar: (AbiertoBusqueda) -> Unit,
)

/** Los resultados, todo hacia abajo. En "Todo" un poco de cada categoría; en una categoría, todas. */
internal fun LazyListScope.resultadosBusqueda(
    busqueda: BusquedaExplorar,
    texto: String,
    filtro: GrupoBusqueda?,
    grupos: List<GrupoBusqueda>,
    mejor: MejorResultado?,
    tuyas: List<Recomendacion>,
    opciones: OpcionesBusqueda,
    abiertas: SnapshotStateList<String>,
    a: AccionesBusqueda,
) {
    val r = busqueda.resultados
    val vista = opciones.vista
    fun fila(g: GrupoBusqueda, cv: ConVersiones) = item(key = "$g-${cv.principal.clave}") {
        FilaCancionBusqueda(cv, cv.principal.clave in abiertas, vista, a, video = g == GrupoBusqueda.VIDEOS) {
            if (cv.principal.clave in abiertas) abiertas.remove(cv.principal.clave) else abiertas.add(cv.principal.clave)
        }
    }
    fun pistas(g: GrupoBusqueda) = when (g) {
        GrupoBusqueda.CANCIONES -> r.canciones
        GrupoBusqueda.VIDEOS -> r.videos
        else -> r.otros
    }
    if (filtro == null) {
        if (mejor != null) item(key = "mejor") { TarjetaMejor(mejor, r, a) }
        val tuyasArriba = opciones.tuyasPrimero && tuyas.isNotEmpty()
        if (tuyasArriba) {
            item(key = "tit-tuyas") { TituloResultados("En tu biblioteca") }
            items(tuyas.take(3), key = { "tuya-${it.clave}" }) { c -> FilaCancionBusqueda(ConVersiones(c, emptyList()), false, vista, a) {} }
        }
        val fuera = if (tuyasArriba) tuyas.take(3).map { it.clave }.toSet() else emptySet()
        for (g in grupos) {
            if (r.cantidad(g) == 0) continue
            val verTodas = { a.elegir(g) }
            when (g) {
                GrupoBusqueda.ARTISTAS -> {
                    item(key = "tit-$g") { TituloResultados(g.titulo, if (r.artistas.size > 3 || g in busqueda.conMas) verTodas else null) }
                    items(r.artistas.take(3), key = { "art-${it.canal}" }) { ar -> FilaArtistaBusqueda(ar, vista, a) }
                }
                GrupoBusqueda.ALBUMES, GrupoBusqueda.LISTAS -> {
                    val listas = if (g == GrupoBusqueda.ALBUMES) r.albumes else r.listas
                    val cuantas = if (vista.columnas == 3) 3 else 4
                    item(key = "tit-$g") { TituloResultados(g.titulo, if (listas.size > cuantas || g in busqueda.conMas) verTodas else null) }
                    rejilla(g, listas.take(cuantas), vista.columnas, a)
                }
                else -> {
                    val grupos2 = agruparVersiones(pistas(g).filterNot { it.clave in fuera })
                    if (grupos2.isEmpty()) continue
                    val cuantas = if (g == GrupoBusqueda.CANCIONES) 4 else 3
                    item(key = "tit-$g") { TituloResultados(g.titulo, if (grupos2.size > cuantas || g in busqueda.conMas) verTodas else null) }
                    grupos2.take(cuantas).forEach { fila(g, it) }
                }
            }
        }
        if (GrupoBusqueda.CANCIONES in grupos) item(key = "fin-todo") {
            val o = Onix.current
            val e = Onix.inicio
            Row(Modifier.fillMaxWidth().padding(16.dp, 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                OnixText("¿No está lo que buscas? Prueba en", size = o.text(13), color = e.tenue, numerosFijos = false)
                Spacer(Modifier.width(8.dp))
                PildoraBusqueda(null, "Canciones") { a.elegir(GrupoBusqueda.CANCIONES) }
            }
        }
    } else {
        val g = filtro
        item(key = "aire-$g") { Spacer(Modifier.height(8.dp)) }
        when (g) {
            GrupoBusqueda.ARTISTAS -> items(r.artistas, key = { "art-${it.canal}" }) { ar -> FilaArtistaBusqueda(ar, vista, a) }
            GrupoBusqueda.ALBUMES, GrupoBusqueda.LISTAS ->
                rejilla(g, if (g == GrupoBusqueda.ALBUMES) r.albumes else r.listas, vista.columnas, a)
            else -> agruparVersiones(pistas(g)).forEach { fila(g, it) }
        }
        item(key = "fin-$g-${r.cantidad(g)}") { FinDeCategoria(busqueda, g) }
    }
    if (busqueda.terminada && r.fallo) item(key = "fallo-parcial") {
        val o = Onix.current
        val e = Onix.inicio
        OnixText("Una parte de la búsqueda falló, puede faltar algo", size = o.text(13), color = e.tenue, maxLines = 2, numerosFijos = false,
            modifier = Modifier.fillMaxWidth().padding(16.dp))
    }
}

private fun LazyListScope.rejilla(g: GrupoBusqueda, listas: List<ListaYt>, columnas: Int, a: AccionesBusqueda) {
    val filas = listas.chunked(columnas)
    items(filas.size, key = { "rej-$g-${filas[it].first().id}" }) { i ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            filas[i].forEach { l -> CeldaListaBusqueda(l, g == GrupoBusqueda.ALBUMES, a, Modifier.weight(1f)) }
            repeat(columnas - filas[i].size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Al final de una categoría: carga sola la siguiente página al llegar aquí, o dice cuántas son. */
@Composable
private fun FinDeCategoria(busqueda: BusquedaExplorar, g: GrupoBusqueda) {
    val o = Onix.current
    val e = Onix.inicio
    val aviso = busqueda.aviso?.takeIf { it.first == g }?.second
    val hayMas = g in busqueda.conMas
    when {
        aviso != null -> Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            OnixText(aviso, size = o.text(13), color = e.tenue, maxLines = 3, numerosFijos = false)
            if (hayMas) {
                Spacer(Modifier.height(8.dp))
                PildoraBusqueda(null, "Intentar otra vez") { busqueda.ampliar(g) }
            }
        }
        hayMas -> {
            // Aparecer aquí es haber llegado al final de lo que se ve.
            // Si otra categoría aún está cargando, esta espera su turno y lo intenta al desocuparse.
            LaunchedEffect(busqueda.resultados.cantidad(g), busqueda.cargando == null) { busqueda.ampliar(g) }
            PuntosCargando()
        }
        busqueda.terminada -> {
            val n = busqueda.resultados.cantidad(g)
            val texto = when (g) {
                GrupoBusqueda.CANCIONES, GrupoBusqueda.LISTAS -> "Son todas: $n"
                else -> "Son todos: $n"
            }
            OnixText(texto, size = o.text(13), color = e.tenue, modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp))
        }
    }
}

@Composable
private fun PuntosCargando() {
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.Center) {
        repeat(3) { i ->
            val alfa by cicloInfinito(0.25f, 1f, androidx.compose.animation.core.infiniteRepeatable(
                tween(600, delayMillis = i * 150), androidx.compose.animation.core.RepeatMode.Reverse), "punto$i", quieto = 0.4f + 0.3f * i)
            Box(Modifier.padding(horizontal = 4.dp).size(8.dp).graphicsLayer { alpha = alfa }.background(e.tenue, CircleShape))
        }
    }
}

@Composable
private fun TituloResultados(texto: String, verTodas: (() -> Unit)? = null) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText(texto, size = o.text(18), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false,
            modifier = Modifier.weight(1f))
        if (verTodas != null) Row(Modifier.clickableSinOnda(verTodas).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OnixText("Ver todas", size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold, numerosFijos = false)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = e.tenue, modifier = Modifier.size(16.dp))
        }
    }
}

/** La tarjeta del mejor resultado: un artista (con su foto redonda) o una canción, con sus botones. */
@Composable
internal fun TarjetaMejor(m: MejorResultado, r: ResultadosBusqueda, a: AccionesBusqueda) {
    val o = Onix.current
    val e = Onix.inicio
    val context = LocalContext.current
    val artista = (m as? MejorResultado.Artista)?.artista
    val cancion = (m as? MejorResultado.Cancion)?.cancion
    val foto = rememberImagenRemota(artista?.foto ?: cancion?.portada)
    val forma = RoundedCornerShape(16.dp)
    // En Explorar las tarjetas son un velo claro: detrás de la foto hace falta un color de verdad, o con una portada clara no se lee nada.
    val base = if (e.tarjeta.alpha < 1f) fondoDeFoto(foto, e.oscuro) else e.tarjeta
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp).tarjeta(forma, base)
        .tocableHundido({
            if (artista != null) { a.anotar(abiertoDe(artista)); a.abrirArtista(artista) } else if (cancion != null) a.escuchar(cancion)
        }, 0.98f)) {
        // La luz de la foto, muy desenfocada, para que la tarjeta tenga su color sin gritar.
        if (foto != null) {
            val m2 = if (Build.VERSION.SDK_INT >= 31) Modifier.blur(48.dp) else Modifier
            androidx.compose.foundation.Image(foto, null, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().then(m2).graphicsLayer { alpha = if (Build.VERSION.SDK_INT >= 31) 0.45f else 0.18f })
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(base.copy(alpha = 0.35f), base.copy(alpha = 0.8f)))))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(96.dp).clip(if (artista != null) CircleShape else RoundedCornerShape(8.dp)).background(e.linea), contentAlignment = Alignment.Center) {
                    if (foto == null) Icon(Icons.Outlined.MusicNote, null, tint = e.tenue, modifier = Modifier.size(32.dp))
                    ImagenSuave(foto, Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    val version = cancion?.let { versionBusqueda(it.titulo) }
                    OnixText((if (artista != null) "Artista" else listOfNotNull("Canción", version).joinToString(" · ")).uppercase(),
                        size = o.text(11), color = e.tenue, weight = FontWeight.SemiBold, letterSpacing = 0.9.sp, align = TextAlign.Start, numerosFijos = false)
                    Spacer(Modifier.height(4.dp))
                    OnixText(artista?.nombre ?: cancion?.titulo.orEmpty(), size = o.text(24), color = e.texto, weight = FontWeight.Bold,
                        align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                    if (cancion != null) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (LocalYaLaTengo.current(cancion)) FlechaDescargada()
                            OnixText(listOf(cancion.artista, duracionTexto(cancion.duracion)).filter { it.isNotBlank() }.joinToString(" · "),
                                size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (artista != null) {
                    val suyas = remember(r, artista) {
                        (r.canciones + r.videos).filter { coincideBusqueda(it.artista, artista.nombre) && it.ytId != null }.distinctBy { it.clave }
                    }
                    val lista = { mezclar: Boolean ->
                        ListaYt(id = "busqueda-${artista.canal}", titulo = artista.nombre, canciones = if (mezclar) suyas.shuffled() else suyas)
                    }
                    BotonPlay(false, false) { if (suyas.isEmpty()) a.abrirArtista(artista) else a.tocarLista(lista(false), 0) }
                    if (suyas.size > 1) PildoraBusqueda(Icons.Outlined.Shuffle, "Aleatorio") { a.tocarLista(lista(true), 0) }
                    var sigue by remember(artista.nombre) { mutableStateOf(ArtistasSeguidos.sigue(artista.nombre)) }
                    PildoraBusqueda(if (sigue) Icons.Filled.Check else Icons.Outlined.PersonAddAlt, if (sigue) "Siguiendo" else "Seguir", elegida = sigue) {
                        ArtistasSeguidos.alternar(context, artista.nombre, artista.canal)
                        sigue = ArtistasSeguidos.sigue(artista.nombre)
                    }
                } else if (cancion != null) {
                    BotonPlay(a.sonando == cancion.clave && a.tocando, a.preparando == cancion.clave) { a.escuchar(cancion) }
                    PildoraBusqueda(null, "A la cola") {
                        a.cola(cancion)
                        android.widget.Toast.makeText(context, "Agregada a la cola", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    val tengo = LocalYaLaTengo.current(cancion)
                    val avance = a.avance(cancion)
                    PildoraBusqueda(null, when {
                        tengo -> "Descargada"
                        avance != null -> "Bajando ${(avance.progreso * 100).toInt()} %"
                        else -> "Descargar"
                    }) { if (!tengo && avance == null) a.descargar(cancion) else if (avance != null) a.detener(cancion) }
                }
            }
        }
    }
}

@Composable
private fun BotonPlay(sonando: Boolean, cargando: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(Modifier.size(48.dp).clip(CircleShape).background(e.texto).tocableHundido(onClick, 0.92f), contentAlignment = Alignment.Center) {
        if (cargando) CircularProgressIndicator(color = e.fondo, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else Icon(if (sonando) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (sonando) "Pausa" else "Reproducir", tint = e.fondo, modifier = Modifier.size(28.dp))
    }
}

/** Una canción (o video) con sus versiones agrupadas en "+N", que se abren debajo. */
@Composable
private fun FilaCancionBusqueda(
    cv: ConVersiones, abierta: Boolean, vista: VistaBusqueda, a: AccionesBusqueda,
    video: Boolean = false, onVersiones: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().animateContentSize(tween(220))) {
        FilaPista(cv.principal, vista, a, video, cv.versiones.size, abierta, onVersiones)
        if (abierta) cv.versiones.forEach { v ->
            Box(Modifier.padding(start = 24.dp)) { FilaPista(v, vista, a, video, 0, false) {} }
        }
    }
}

@Composable
private fun FilaPista(c: Recomendacion, vista: VistaBusqueda, a: AccionesBusqueda, video: Boolean, versiones: Int, abierta: Boolean, onVersiones: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val portada = rememberImagenRemota(c.portada)
    val esta = a.sonando == c.clave
    val cargando = a.preparando == c.clave
    val version = remember(c.titulo) { versionBusqueda(c.titulo) }
    val tengo = LocalYaLaTengo.current(c)
    val avance = a.avance(c)
    Row(
        Modifier.fillMaxWidth().height(vista.alto.dp).background(if (esta) e.texto.copy(alpha = 0.06f) else Color.Transparent)
            .toqueSinOnda({ a.escuchar(c) }, { a.menu(c) }).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ancho = if (video) vista.tam * 16 / 9 else vista.tam
        Box(Modifier.size(ancho.dp, vista.tam.dp).clip(RoundedCornerShape(6.dp)).background(e.tarjeta), contentAlignment = Alignment.Center) {
            ImagenSuave(portada, Modifier.fillMaxSize())
            if (cargando || esta) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                if (cargando) CircularProgressIndicator(color = Color(0xFFDEDEDE), strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                else Icon(if (a.tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color(0xFFDEDEDE), modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OnixText(c.titulo, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start,
                    numerosFijos = false, modifier = Modifier.weight(1f, fill = false))
                version?.split(" · ")?.firstOrNull()?.let { Spacer(Modifier.width(8.dp)); EtiquetaVersion(it) }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (tengo) FlechaDescargada()
                val linea = listOf(if (video) "Video" else "", c.artista, duracionTexto(c.duracion)).filter { it.isNotBlank() }.joinToString(" · ")
                OnixText(linea.ifBlank { "Sin datos del artista" }, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false)
            }
        }
        if (versiones > 0) {
            val giro by animateFloatAsState(if (abierta) 180f else 0f, label = "versiones")
            Row(Modifier.padding(start = 8.dp).height(32.dp).tarjeta(RoundedCornerShape(16.dp))
                .clickableSinOnda(onVersiones).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OnixText("+$versiones", size = o.text(12), color = e.texto, weight = FontWeight.SemiBold)
                Icon(Icons.Filled.KeyboardArrowDown, if (abierta) "Ocultar versiones" else "Ver versiones", tint = e.tenue,
                    modifier = Modifier.size(18.dp).rotate(giro))
            }
        }
        if (avance != null) BotonDescargaO(c, avance, { a.descargar(c) }, { a.detener(c) }, tam = 40, conFondo = false)
        else Box(Modifier.size(40.dp).clickableSinOnda { a.menu(c) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MoreVert, "Opciones", tint = e.tenue, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun EtiquetaVersion(texto: String) {
    val o = Onix.current
    val e = Onix.inicio
    Box(Modifier.border(1.dp, e.linea, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        OnixText(texto.uppercase(), size = o.text(9), color = e.tenue, weight = FontWeight.Bold, letterSpacing = 0.6.sp, numerosFijos = false)
    }
}

/** La flechita verde de "ya la tienes descargada". */
@Composable
private fun FlechaDescargada() {
    Icon(Icons.Outlined.Download, "Descargada", tint = Onix.inicio.bien, modifier = Modifier.padding(end = 4.dp).size(14.dp))
}

@Composable
private fun FlechaFila() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Onix.inicio.tenue, modifier = Modifier.padding(end = 12.dp).size(20.dp))
}

@Composable
private fun FilaArtistaBusqueda(ar: InnerTube.ArtistaYt, vista: VistaBusqueda, a: AccionesBusqueda) {
    FilaGeneral(ar.foto, true, vista, ar.nombre, "Artista", onClick = { a.anotar(abiertoDe(ar)); a.abrirArtista(ar) }, final = { FlechaFila() })
}

private fun abiertoDe(ar: InnerTube.ArtistaYt) = AbiertoBusqueda("artista", ar.nombre, "Artista", ar.foto, ar.canal)

/** Un renglón sencillo con foto (artista, álbum o lo que abriste). */
@Composable
private fun FilaGeneral(
    foto: String?, redonda: Boolean, vista: VistaBusqueda, titulo: String, sub: String,
    onClick: () -> Unit, final: @Composable () -> Unit = {},
) {
    val o = Onix.current
    val e = Onix.inicio
    val img = rememberImagenRemota(foto)
    Row(Modifier.fillMaxWidth().height(vista.alto.dp).clickableSinOnda(onClick).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(vista.tam.dp).clip(if (redonda) CircleShape else RoundedCornerShape(6.dp)).background(e.tarjeta), contentAlignment = Alignment.Center) {
            if (img == null) OnixText(dev.moros.onix.data.inicial(titulo), size = o.text(16), color = e.tenue)
            ImagenSuave(img, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                OnixText(sub, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
        final()
    }
}

/** Un álbum o playlist en la cuadrícula. Sin portada: mosaico de sus canciones, o su inicial sobre un tono suyo. */
@Composable
private fun CeldaListaBusqueda(l: ListaYt, album: Boolean, a: AccionesBusqueda, modifier: Modifier) {
    val o = Onix.current
    val e = Onix.inicio
    val (portada, sinPortada) = rememberImagenRemotaOFallo(l.portada)
    val forma = RoundedCornerShape(8.dp)
    val sub = remember(l) {
        val tipo = if (album) "Álbum" else "Playlist"
        listOf(tipo, l.autor, l.anio.orEmpty()).filter { it.isNotBlank() }.distinct().joinToString(" · ")
    }
    Column(modifier.tocableHundido({
        a.anotar(AbiertoBusqueda(if (album) "album" else "lista", l.titulo, sub, l.portada, lista = l))
        a.abrirLista(l)
    }, 0.96f)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(forma).background(e.tarjeta), contentAlignment = Alignment.Center) {
            if (sinPortada || l.portada == null) PortadaDeReserva(l) else ImagenSuave(portada, Modifier.fillMaxSize())
            if (ListasYt.abriendo == l.id) {
                Box(Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFFDEDEDE), strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OnixText(l.titulo, size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start,
                numerosFijos = false, modifier = Modifier.weight(1f, fill = false))
            versionBusqueda(l.titulo)?.split(" · ")?.firstOrNull()?.let { Spacer(Modifier.width(6.dp)); EtiquetaVersion(it) }
        }
        Spacer(Modifier.height(2.dp))
        OnixText(sub, size = o.text(12), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun PortadaDeReserva(l: ListaYt) {
    val urls = remember(l) { l.canciones.mapNotNull { it.portada }.distinct().take(4) }
    if (urls.size >= 4) {
        Column(Modifier.fillMaxSize()) {
            urls.chunked(2).forEach { fila ->
                Row(Modifier.weight(1f).fillMaxWidth()) { fila.forEach { u -> ImagenSuave(rememberImagenRemota(u), Modifier.weight(1f).fillMaxSize()) } }
            }
        }
    } else if (urls.isNotEmpty()) {
        ImagenSuave(rememberImagenRemota(urls.first()), Modifier.fillMaxSize())
    } else {
        // Ni portada ni canciones todavía: un tono propio de la lista con su inicial, nunca un cuadro negro.
        val tonos = remember(l.titulo) { mezclaDe(l.titulo) }
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(tonos)), contentAlignment = Alignment.Center) {
            OnixText(dev.moros.onix.data.inicial(l.titulo), size = Onix.current.text(40), color = Color.White.copy(alpha = 0.85f), weight = FontWeight.Bold)
        }
    }
}

// ───────────────────────── Estados ─────────────────────────

/** Mientras llega la búsqueda: la silueta de la tarjeta y de unos renglones. */
@Composable
internal fun SiluetaBusqueda(vista: VistaBusqueda) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Silueta(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(176.dp), RoundedCornerShape(16.dp))
        Spacer(Modifier.height(24.dp))
        repeat(6) { i ->
            Row(Modifier.fillMaxWidth().height(vista.alto.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Silueta(Modifier.size(vista.tam.dp), RoundedCornerShape(6.dp))
                Spacer(Modifier.width(16.dp))
                Column {
                    Silueta(Modifier.fillMaxWidth(0.6f + (i * 17 % 30) / 100f).height(12.dp))
                    Spacer(Modifier.height(8.dp))
                    Silueta(Modifier.fillMaxWidth(0.35f + (i * 23 % 25) / 100f).height(10.dp))
                }
            }
        }
    }
}

/** Un mensaje centrado con su ícono en círculo (vacío, sin internet, sin resultados…). */
@Composable
internal fun VacioBusqueda(
    icono: androidx.compose.ui.graphics.vector.ImageVector, titulo: String, texto: String,
    botones: @Composable RowScope.() -> Unit = {},
) {
    val o = Onix.current
    val e = Onix.inicio
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(e.tarjeta), contentAlignment = Alignment.Center) {
            Icon(icono, null, tint = e.tenue, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        OnixText(titulo, size = o.text(17), color = e.texto, weight = FontWeight.Bold, maxLines = 2, numerosFijos = false)
        Spacer(Modifier.height(8.dp))
        OnixText(texto, size = o.text(14), color = e.tenue, maxLines = 3, numerosFijos = false)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), content = botones)
    }
}

/** No salió nada: por qué, y qué probar. */
@Composable
internal fun SinResultados(
    texto: String, motivo: Pair<String, String>?, quisiste: String?,
    onBuscar: (String) -> Unit, onReintentar: (() -> Unit)?, onSoloTuyas: () -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    if (motivo != null) {
        VacioBusqueda(Icons.Outlined.SearchOff, motivo.first, motivo.second) {
            if (onReintentar != null) PildoraBusqueda(null, "Reintentar", onClick = onReintentar)
            PildoraBusqueda(null, "Buscar en tus canciones", onClick = onSoloTuyas)
        }
        return
    }
    VacioBusqueda(Icons.Outlined.SearchOff, "No encontramos «$texto»", "Revisa cómo se escribe o prueba con menos palabras.") {}
    Column(Modifier.fillMaxWidth().offset(y = (-32).dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (quisiste != null) Row(Modifier.height(40.dp).tarjeta(RoundedCornerShape(20.dp))
            .clickableSinOnda { onBuscar(quisiste) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OnixText(buildAnnotatedString {
                append("¿Quisiste decir ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(quisiste) }
                append("?")
            }, size = o.text(14), color = e.texto)
        }
        PildoraBusqueda(null, "Buscar solo en tus canciones", onClick = onSoloTuyas)
    }
}

/** Tus canciones que coinciden (para "Buscar solo en tus canciones"). */
@Composable
internal fun TusCancionesBusqueda(canciones: List<Song>, vista: VistaBusqueda, onPlay: (Int) -> Unit, onMenu: ((Song) -> Unit)?) {
    val o = Onix.current
    val e = Onix.inicio
    TituloResultados(if (canciones.isEmpty()) "Tampoco está en tus canciones" else "En tus canciones · ${canciones.size}")
    canciones.forEachIndexed { i, s ->
        Row(Modifier.fillMaxWidth().height(vista.alto.dp).toqueSinOnda({ onPlay(i) }, { onMenu?.invoke(s) }).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ArtThumb(s, vista.tam.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                OnixText(s.title, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                OnixText(s.artist, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private fun duracionTexto(segundos: Int): String = if (segundos > 0) "%d:%02d".format(segundos / 60, segundos % 60) else ""
