package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.AlTerminar
import dev.moros.onix.data.SeguirCon
import dev.moros.onix.data.SeguirElegido
import dev.moros.onix.data.Song
import dev.moros.onix.playback.Continuacion
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.playback.QueueEntry
import dev.moros.onix.playback.UnirDj
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * La cola abierta del reproductor nuevo. La que suena ya va en el asa de arriba, así que aquí va directo lo que sigue:
 * "Siguen · N" con las filas de la Biblioteca (≡ para reordenar; deslizar a la derecha la quita, a la izquierda la
 * agrega a una playlist), luego lo que agregó Foster ("Parecidas a …" o "Que combinan", más tenue) y al final "Al terminar".
 */
@Composable
internal fun ColumnScope.ColaRepro(
    state: PlayerState,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onReorderShuffled: (List<Int>) -> Unit,
    alTerminar: AlTerminar,
    onAlTerminar: (AlTerminar) -> Unit,
    onAgregarAPlaylist: (Song) -> Unit,
    fondo: Color,
    /** Con la cola puesta como DJ, apagar el aleatorio la regresa al orden de la playlist. */
    onAleatorio: () -> Unit = {},
    /** Siempre a la vista en el reproductor: sin los ajustes de Automix (están en Ajustes) y con las orillas fundidas. */
    aLaVista: Boolean = false,
) {
    val e = Onix.reproductor
    val o = Onix.current
    val haptico = LocalHapticFeedback.current

    // Copia local para que la fila se mueva al instante mientras arrastras.
    var orden by remember { mutableStateOf(state.upNext) }
    val listState = rememberLazyListState()
    val reorden = rememberReorderState(
        lista = listState,
        sePuedeMover = { it is String },
        onMove = { desde, hacia ->
            val i = orden.indexOfFirst { claveCola(it) == desde }
            val j = orden.indexOfFirst { claveCola(it) == hacia }
            if (i >= 0 && j >= 0) orden = orden.toMutableList().apply { add(j, removeAt(i)) }
        },
        onEnd = { key ->
            if (orden.map { it.index } == state.upNext.map { it.index }) return@rememberReorderState
            if (state.shuffle) {
                onReorderShuffled(orden.map { it.index })
            } else {
                val movida = state.upNext.firstOrNull { claveCola(it) == key }
                val destino = orden.indexOfFirst { claveCola(it) == key }
                val base = state.upNext.firstOrNull()?.index
                if (movida != null && destino >= 0 && base != null) onMove(movida.index, base + destino)
            }
        },
    )
    LaunchedEffect(state.upNext) {
        if (reorden.arrastrando == null) orden = state.upNext
    }
    val primeraAuto = orden.indexOfFirst { it.parecidasA != null }
    val tuyas = if (primeraAuto >= 0) primeraAuto else orden.size
    val listaDj = MezclasPlaylist.djDeLaCola()?.takeIf { state.shuffle && !dev.moros.onix.playback.Dj.activo }
    val unida = if (listaDj != null) rememberColaUnida(state.song, orden.take(tuyas)) else null
    val escogiendo by Continuacion.escogiendo.collectAsState()

    LazyColumn(
        Modifier.fillMaxWidth().weight(1f).then(if (aLaVista) Modifier.orillasFundidas() else Modifier),
        state = listState,
        contentPadding = if (aLaVista) PaddingValues(top = 8.dp, bottom = 24.dp) else PaddingValues(bottom = 24.dp),
    ) {
        if (!aLaVista) item(key = "automix") { AutomixCola(state) }
        if (listaDj != null && tuyas > 0) item(key = "modo-dj") {
            ModoDjEnCola(state.song, orden.take(tuyas), unida, onOrden = { nuevo -> onReorderShuffled(nuevo + orden.drop(tuyas).map { it.index }) }) {
                MezclasPlaylist.poner(listaDj, null)
                onAleatorio()
            }
        }
        item(key = "titulo") {
            TituloCola(
                when {
                    tuyas > 0 -> "Siguen · $tuyas"
                    orden.isNotEmpty() -> "No sigue nada tuyo"
                    escogiendo -> "Buscando las que combinen…"
                    alTerminar == AlTerminar.SEGUIR -> "Buscando parecidas…"
                    else -> "No hay nada después"
                },
            )
        }
        itemsIndexed(orden, key = { _, en -> claveCola(en) }) { pos, en ->
            Column {
                if (pos == primeraAuto) {
                    Spacer(Modifier.height(8.dp))
                    if (en.combina) TituloCola("Que combinan", if (escogiendo) "Buscando más…" else null, accion = "Otras", onAccion = { Continuacion.otras() })
                    else TituloCola("Parecidas a ${en.parecidasA.orEmpty()}", "Las agrega Foster")
                }
                // Rolo (el DJ): donde empieza otro de sus bloques (ahí habla).
                val bloqueAntes = if (pos == 0) dev.moros.onix.playback.Dj.bloqueSonando else orden[pos - 1].bloque
                if (en.bloque != null && en.bloque != bloqueAntes) {
                    Spacer(Modifier.height(8.dp))
                    TituloCola(en.bloque, "Lo arma ${dev.moros.onix.playback.Dj.NOMBRE}")
                }
                val antes = if (pos == 0) state.song else orden[pos - 1].song
                if (unida != null && antes != null && pos < tuyas) UnionDj(antes, en.song, e.margen.dp)
                else if (en.combina && antes != null) UnionDj(antes, en.song, e.margen.dp, estimar = true)
                val key = claveCola(en)
                val arrastrada = reorden.arrastrando == key
                FilaCola(
                    song = en.song,
                    auto = en.parecidasA != null,
                    fondo = fondo,
                    onClick = { onJump(en.index) },
                    onQuitar = { onRemove(en.index) },
                    onPlaylist = { onAgregarAPlaylist(en.song) },
                    asa = Modifier.asaDeArrastre(reorden, key),
                    modifier = if (arrastrada) {
                        Modifier
                            .zIndex(1f)
                            .graphicsLayer { translationY = reorden.desplazamiento; scaleX = 1.02f; scaleY = 1.02f }
                    } else {
                        Modifier.animateItem()
                    },
                    arrastrada = arrastrada,
                )
            }
        }
        item(key = "al-terminar") {
            AlTerminarCola(alTerminar, onAlTerminar)
        }
    }
}

/** Lo que sigue, visto como DJ. Se actualiza solo conforme Foster va conociendo las canciones. */
@Composable
private fun rememberColaUnida(sonando: Song?, siguen: List<QueueEntry>): dev.moros.onix.playback.ListaUnida<Song>? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version by dev.moros.onix.playback.FichasDj.version.collectAsState()
    val lista = remember(sonando?.id, siguen) { listOfNotNull(sonando) + siguen.map { it.song } }
    val unida by androidx.compose.runtime.produceState<dev.moros.onix.playback.ListaUnida<Song>?>(null, lista, version) {
        value = withContext(Dispatchers.Default) {
            dev.moros.onix.playback.FichasDj.iniciar(context)
            UnirDj.leer(lista, UnirDj::cancion)
        }
    }
    return unida
}

/** Arriba de la cola cuando va como DJ: qué tan bien quedó, pedir otro orden o regresar al de la playlist. */
@Composable
private fun ModoDjEnCola(
    sonando: Song?, siguen: List<QueueEntry>, unida: dev.moros.onix.playback.ListaUnida<Song>?, onOrden: (List<Int>) -> Unit, onOriginal: () -> Unit,
) {
    val e = Onix.reproductor
    val o = Onix.current
    val alcance = rememberCoroutineScope()
    val automix = LocalAutomixDelDj.current
    var pensando by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = e.margen.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp))
            .background(e.tinta.copy(alpha = 0.06f)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DosCirculos(true, e.tinta, 26.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                OnixText("Modo DJ", size = o.text(16), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false)
                OnixText(unida?.let { fraseDeUnion(it) }.orEmpty(), size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 2,
                    numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PildoraDj(if (pensando) "Buscando…" else "Otro orden", Modifier.weight(1f), icono = IconosRepro.otroOrden, activa = !pensando && siguen.size > 1) {
                pensando = true
                alcance.launch {
                    val lista = listOfNotNull(sonando) + siguen.map { it.song }
                    val nueva = withContext(Dispatchers.Default) {
                        UnirDj.unir(lista, if (sonando != null) 0 else null, anterior = lista, semilla = System.nanoTime().toInt(), dj = UnirDj::cancion)
                    }
                    val lugar = siguen.associate { it.song.id to it.index }
                    onOrden(nueva.canciones.drop(if (sonando != null) 1 else 0).mapNotNull { lugar[it.id] })
                    pensando = false
                }
            }
            PildoraDj("Orden original", Modifier.weight(1f), icono = IconosRepro.ordenOriginal, activa = !pensando) {
                onOriginal()
                automix(false)
            }
        }
    }
}

private fun claveCola(e: QueueEntry): String = "${e.index}-${e.song.id}"

@Composable
private fun TituloCola(texto: String, detalle: String? = null, accion: String? = null, onAccion: () -> Unit = {}) {
    val e = Onix.reproductor
    val o = Onix.current
    Row(
        Modifier.fillMaxWidth().height(40.dp).padding(horizontal = e.margen.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnixText(
            texto, size = o.text(14), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start,
            numerosFijos = false, modifier = Modifier.weight(1f),
        )
        if (detalle != null) {
            Spacer(Modifier.width(8.dp))
            OnixText(detalle, size = o.text(12), color = e.tenue, numerosFijos = false)
        }
        if (accion != null) {
            Spacer(Modifier.width(8.dp))
            // El toque ocupa todo el alto del renglón aunque la píldora se vea más chica.
            Box(Modifier.fillMaxHeight().clickableSinOnda(onAccion), contentAlignment = Alignment.Center) {
                Box(Modifier.height(32.dp).clip(CircleShape).background(e.tinta.copy(alpha = 0.08f)).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    OnixText(accion, size = o.text(13), color = e.tinta, weight = FontWeight.SemiBold, numerosFijos = false)
                }
            }
        }
    }
}

/**
 * Una canción de la cola (como las filas de la Biblioteca, 64 dp). Deslizarla: a la derecha la quita (se va de la
 * pantalla), a la izquierda la agrega a una playlist (y regresa). Debajo se asoma lo que va a pasar.
 */
@Composable
private fun FilaCola(
    song: Song,
    auto: Boolean,
    fondo: Color,
    onClick: () -> Unit,
    onQuitar: () -> Unit,
    onPlaylist: () -> Unit,
    asa: Modifier,
    modifier: Modifier,
    arrastrada: Boolean,
) {
    val e = Onix.reproductor
    val o = Onix.current
    val haptico = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()
    val dx = remember(song.id) { Animatable(0f) }
    val onQuitarAhora by rememberUpdatedState(onQuitar)
    val onPlaylistAhora by rememberUpdatedState(onPlaylist)
    BoxWithConstraints(modifier.fillMaxWidth().height(64.dp)) {
        val ancho = constraints.maxWidth.toFloat()
        val umbral = ancho * 0.3f
        val x = dx.value
        // Lo que se asoma: a la derecha, quitar; a la izquierda, a playlist. Se enciende al pasar el umbral.
        if (x != 0f) {
            val pasa = kotlin.math.abs(x) >= umbral
            Row(
                Modifier
                    .fillMaxSize()
                    .background(if (x > 0f) e.rojo.copy(alpha = if (pasa) 0.85f else 0.45f) else e.tinta.copy(alpha = if (pasa) 0.24f else 0.12f))
                    .padding(horizontal = 24.dp),
                horizontalArrangement = if (x > 0f) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (x > 0f) IconosRepro.quitar else IconosRepro.aPlaylist,
                    null, tint = e.tinta,
                    modifier = Modifier.size(24.dp).graphicsLayer {
                        val s = if (pasa) 1.15f else 0.9f
                        scaleX = s; scaleY = s
                    },
                )
                Spacer(Modifier.width(12.dp))
                OnixText(if (x > 0f) "Quitar" else "A una playlist", size = o.text(14), color = e.tinta, weight = FontWeight.SemiBold, numerosFijos = false)
            }
        }
        Row(
            Modifier
                .fillMaxSize()
                .offset { IntOffset(dx.value.roundToInt(), 0) }
                // Solo tapa cuando hay algo debajo: con la cola a la vista, detrás está la portada.
                .then(if (x != 0f || arrastrada) Modifier.background(fondo) else Modifier)
                .then(if (arrastrada) Modifier.border(1.dp, e.colaBorde, RoundedCornerShape(8.dp)) else Modifier)
                .pointerInput(song.id) {
                    var cruzo = false
                    detectHorizontalDragGestures(
                        onDragStart = { cruzo = false },
                        onDragEnd = {
                            val v = dx.value
                            alcance.launch {
                                when {
                                    v >= umbral -> {
                                        dx.animateTo(ancho, tween(180))
                                        onQuitarAhora()
                                    }
                                    v <= -umbral -> {
                                        onPlaylistAhora()
                                        dx.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                                    }
                                    else -> dx.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                                }
                            }
                        },
                        onDragCancel = { alcance.launch { dx.animateTo(0f) } },
                    ) { cambio, cantidad ->
                        cambio.consume()
                        alcance.launch { dx.snapTo((dx.value + cantidad).coerceIn(-ancho * 0.6f, ancho * 0.6f)) }
                        val ahora = kotlin.math.abs(dx.value + cantidad) >= umbral
                        if (ahora != cruzo) {
                            cruzo = ahora
                            haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
                .clickableSinOnda(onClick)
                .padding(start = e.margen.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).graphicsLayer { alpha = if (auto) 0.8f else 1f }) {
                ArtThumb(song, 48.dp)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                OnixText(
                    song.title, size = o.text(16), color = e.tinta.copy(alpha = if (auto) 0.82f else 1f), weight = FontWeight.SemiBold,
                    align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(2.dp))
                val detalle = listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.durationMs.takeIf { it > 0 }?.let { tiempo(it) })
                OnixText(
                    detalle.joinToString(" · "), size = o.text(13), color = e.tenue, align = TextAlign.Start,
                    numerosFijos = false, modifier = Modifier.fillMaxWidth(),
                )
            }
            // ≡: arrastrar desde aquí la mueve (sin tener que mantener).
            Box(
                Modifier.size(48.dp).then(asa),
                contentAlignment = Alignment.Center,
            ) {
                Icon(IconosRepro.asa, "Mover", tint = e.tenue, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** Qué canciones agregaría Foster ahora: lo que elegiste o, sin elegir, según Automix. */
@Composable
internal fun rememberSeguirCon(): SeguirCon {
    val context = androidx.compose.ui.platform.LocalContext.current
    remember { SeguirElegido.cargar(context) }
    val elegido by SeguirElegido.elegido.collectAsState()
    val automix by dev.moros.onix.playback.EstadoAutomix.activo.collectAsState()
    return SeguirElegido.de(elegido, automix)
}

private class OpcionFinal(val nombre: String, val elegida: Boolean, val elegir: () -> Unit)

/** Al final de la cola: qué pasa al acabarse. Dos y dos: en una sola fila los nombres no caben (repetir UNA canción vive en el botón de repetir). */
@Composable
private fun AlTerminarCola(actual: AlTerminar, onPick: (AlTerminar) -> Unit) {
    val e = Onix.reproductor
    val o = Onix.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val con = rememberSeguirCon()
    fun seguir(valor: SeguirCon) { SeguirElegido.poner(context, valor); onPick(AlTerminar.SEGUIR) }
    val opciones = listOf(
        OpcionFinal("Parecidas", actual == AlTerminar.SEGUIR && con == SeguirCon.PARECIDAS) { seguir(SeguirCon.PARECIDAS) },
        OpcionFinal("Que combinen", actual == AlTerminar.SEGUIR && con == SeguirCon.COMBINAN) { seguir(SeguirCon.COMBINAN) },
        OpcionFinal("Repetir cola", actual == AlTerminar.REPETIR) { onPick(AlTerminar.REPETIR) },
        OpcionFinal("Detener", actual == AlTerminar.DETENER) { onPick(AlTerminar.DETENER) },
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = e.margen.dp).padding(top = 24.dp)) {
        OnixText("Al terminar", size = o.text(14), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false)
        opciones.chunked(2).forEach { fila ->
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEach { op ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(if (op.elegida) e.tinta else e.tinta.copy(alpha = 0.08f))
                            .border(1.dp, e.tinta.copy(alpha = if (op.elegida) 0f else 0.14f), CircleShape)
                            .clickableSinOnda { op.elegir() },
                        contentAlignment = Alignment.Center,
                    ) {
                        OnixText(
                            op.nombre, size = o.text(13), color = if (op.elegida) e.base else e.tinta,
                            weight = FontWeight.SemiBold, numerosFijos = false,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(
            when (actual) {
                AlTerminar.SEGUIR -> if (con == SeguirCon.COMBINAN) "Foster busca las que mejor entran después de la que suena, sin tocar tus playlists"
                    else "Foster sigue con canciones parecidas, sin tocar tus playlists"
                AlTerminar.REPETIR -> "La cola vuelve a empezar"
                AlTerminar.REPETIR_UNA -> "Ahora se repite la canción que suena (botón de repetir)"
                AlTerminar.DETENER -> "Se detiene al acabar"
            },
            size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 2, numerosFijos = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** La lista se desvanece arriba y abajo en vez de cortarse. */
private fun Modifier.orillasFundidas(): Modifier = graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val borde = 16.dp.toPx() / size.height.coerceAtLeast(1f)
    drawRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, borde to Color.Black, 1f - 2f * borde to Color.Black, 1f to Color.Transparent),
        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
    )
}
