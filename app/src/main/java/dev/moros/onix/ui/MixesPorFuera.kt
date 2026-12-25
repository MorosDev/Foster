package dev.moros.onix.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.EstiloMixFuera
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.normalTexto
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/*
 * Los mixes antes de abrirlos, cuando la persona escogió uno de estos en vez de los de su Inicio (ver EstiloMixFuera). Toman la orilla, las
 * esquinas y los colores del Inicio en el que caigan.
 */

/** Los mixes de hoy para dibujarlos en el Inicio y lo que pasa al tocarlos. */
internal class MixesAfuera(
    val mixes: List<Mix>,
    val player: PlayerState = PlayerState(),
    /** Si lo que hay en el reproductor salió de este mix. */
    val puesto: (Mix) -> Boolean = { false },
    val abrir: (Mix) -> Unit = {},
    /** Lo pone sin abrirlo, desde esa canción o desde el principio; si ya es lo que suena, pausa o sigue. */
    val tocar: (Mix, Song?) -> Unit = { _, _ -> },
    val menu: (Song) -> Unit = {},
) {
    fun suena(m: Mix) = player.isPlaying && puesto(m)
}

@Composable
internal fun MixesPorFuera(estilo: EstiloMixFuera, d: MixesAfuera) {
    if (d.mixes.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val ancho = maxWidth
        Column(Modifier.fillMaxWidth()) {
            when (estilo) {
                EstiloMixFuera.INICIO -> Unit
                EstiloMixFuera.ORILLA -> DeOrillaAOrilla(d, ancho)
                EstiloMixFuera.BARAJA -> Baraja(d, ancho)
                EstiloMixFuera.FRANJAS -> Franjas(d)
                EstiloMixFuera.PORTADA -> EnPortada(d, ancho)
                EstiloMixFuera.REPISAS -> AlgunosMixes(d.mixes, ALGUNOS) { m -> Repisa(d, m) }
                EstiloMixFuera.ARTISTAS -> AlgunosMixes(d.mixes, ALGUNOS) { m -> QuienSale(d, m) }
            }
        }
    }
}

/** Los que ocupan un renglón cada uno enseñan estos y ofrecen los demás. */
private const val ALGUNOS = 4

// ── Lo que comparten ──

/**
 * Una portada en un lugar que no es cuadrado: se amplía [mas] y se cuelga de arriba, para que el sello y las letras que muchas traen abajo
 * queden fuera (ahí va el nombre), y a lo ancho se encuadra en la cara. [corre] la mueve dentro de su lugar (−1..1), sin enseñar la orilla.
 */
@Composable
internal fun FotoEnCara(s: Song?, lado: Dp, modifier: Modifier, mas: Float = 1.14f, corre: (() -> Float)? = null) {
    val arte = rememberArtwork(s?.uri, lado)
    val centro = rememberCentro(s?.uri)
    val forma = arte?.let { it.width.toFloat() / it.height } ?: 1f
    ImagenSuave(arte, modifier.background(Onix.inicio.linea).clipToBounds().layout { m, c ->
        val alto = maxOf((c.maxHeight * mas).roundToInt(), (c.maxWidth / forma).roundToInt())
        val foto = m.measure(Constraints.fixed(maxOf((alto * forma).roundToInt(), c.maxWidth), alto))
        val libre = (foto.width - c.maxWidth).toFloat()
        val x = (foto.width * centro() - c.maxWidth / 2f).coerceIn(0f, libre)
        layout(c.maxWidth, c.maxHeight) { foto.placeWithLayer(0, 0) { translationX = -(x + (corre?.invoke() ?: 0f) * 0.14f * libre).coerceIn(0f, libre) } }
    })
}

/** La foto con la que sale un mix. */
@Composable
internal fun fotoDe(m: Mix): Song? = portadasDe(m, 1).firstOrNull()

@Composable
private fun PlayDeMix(d: MixesAfuera, m: Mix, lado: Dp, fondo: Color, icono: Color, modifier: Modifier = Modifier) {
    val suena = d.suena(m)
    Box(modifier.size(lado).clip(CircleShape).background(fondo).tocableHundido({ d.tocar(m, null) }, 0.9f), contentAlignment = Alignment.Center) {
        Icon(if (suena) IconosRepro.pausa else IconosRepro.play, if (suena) "Pausar ${m.nombre}" else "Reproducir ${m.nombre}", tint = icono, modifier = Modifier.size(lado * 0.46f))
    }
}

/** El nombre tan grande como quepa en [ancho] y de qué va. */
@Composable
private fun NombreGrande(m: Mix, medidas: MedidasTitulo, ancho: Dp, color: Color, tenue: Color, modifier: Modifier = Modifier) {
    val o = Onix.current
    val px = with(LocalDensity.current) { ancho.roundToPx() }
    Column(modifier.width(ancho)) {
        OnixText(m.nombre, size = o.text(rememberTamanoDeTitulo(m.nombre, medidas, px, FontWeight.Bold)), color = color, weight = FontWeight.Bold, letterSpacing = (-0.5).sp,
            maxLines = medidas.renglones, align = TextAlign.Start, numerosFijos = false, alto = 1.06.em, modifier = Modifier.fillMaxWidth())
        if (m.descripcion.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            OnixText(m.descripcion, size = o.text(medidas.artista), color = tenue, maxLines = 2, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Una foto con su nombre abajo y el play: la carta de la Baraja y la grande de En portada. */
@Composable
private fun BoxScope.EscritoEnFoto(d: MixesAfuera, m: Mix, medidas: MedidasTitulo, ancho: Dp) {
    val e = Onix.inicio
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.4f to Color.Black.copy(alpha = 0f), 0.73f to Color.Black.copy(alpha = 0.66f), 1f to Color.Black.copy(alpha = 0.82f))))
    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Bottom) {
        NombreGrande(m, medidas, ancho - 104.dp, e.sobreFoto, e.sobreFoto.copy(alpha = 0.86f))
        Spacer(Modifier.weight(1f))
        PlayDeMix(d, m, 56.dp, e.botonFoto, e.sobreBotonFoto)
    }
}

private fun PagerState.lugar(i: Int): Float = i - currentPage - currentPageOffsetFraction

// ── De orilla a orilla ──

private val ALTO_ORILLA = 440.dp

@Composable
private fun DeOrillaAOrilla(d: MixesAfuera, ancho: Dp) {
    val e = Onix.inicio
    val estado = rememberPagerState { d.mixes.size }
    val alcance = rememberCoroutineScope()
    val en by remember(estado) { derivedStateOf { estado.currentPage } }
    val v = velo()
    Box(Modifier.fillMaxWidth()) {
        // Su color sale por arriba y por abajo de la foto y se pierde en el fondo del Inicio.
        Box(Modifier.matchParentSize().deshecha(Brush.verticalGradient(0f to Color.Transparent, 0.3f to Color.Black, 0.7f to Color.Black, 1f to Color.Transparent))) {
            for (i in (en - 1).coerceAtLeast(0)..(en + 1).coerceAtMost(d.mixes.lastIndex)) key(d.mixes[i].id) {
                ImagenSuave(rememberManchas(fotoDe(d.mixes[i])), Modifier.fillMaxSize().zIndex(-i.toFloat()).graphicsLayer { alpha = fundido(estado.lugar(i)) })
            }
        }
        Column {
            HorizontalPager(estado, Modifier.fillMaxWidth().height(ALTO_ORILLA), key = { d.mixes[it].id }) { i ->
                val m = d.mixes[i]
                Box(Modifier.fillMaxSize().clipToBounds().clickableSinOnda { d.abrir(m) }) {
                    Box(Modifier.fillMaxSize().deshecha(Brush.verticalGradient(0.04f to Color.Transparent, 0.3f to Color.Black, 0.56f to Color.Black, 0.97f to Color.Transparent))) {
                        // La imagen camina más despacio que su página.
                        FotoEnCara(fotoDe(m), 400.dp, Modifier.fillMaxSize().graphicsLayer { translationX = -estado.lugar(i).coerceIn(-1f, 1f) * 0.3f * size.width })
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to v.copy(alpha = 0f), 0.72f to v.copy(alpha = 0.46f), 1f to v.copy(alpha = 0f))))
                    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = orillaInicio(), vertical = 16.dp), verticalAlignment = Alignment.Bottom) {
                        NombreGrande(m, MedidasTitulo(44, 28, 2, artista = 15), ancho - orillaInicio() * 2 - 72.dp, e.texto, e.texto)
                        Spacer(Modifier.weight(1f))
                        PlayDeMix(d, m, 56.dp, e.principal, e.sobrePrincipal)
                    }
                }
            }
            if (d.mixes.size > 1) RayitasDe(d.mixes.size, en, Modifier.padding(horizontal = orillaInicio())) { i -> alcance.launch { estado.animateScrollToPage(i) } }
        }
    }
}

/** Cuántas hay y en cuál vas. Con [onIr], tocar una lleva a ella. */
@Composable
internal fun RayitasDe(cuantas: Int, en: Int, modifier: Modifier, onIr: ((Int) -> Unit)? = null) {
    val e = Onix.inicio
    Row(modifier.fillMaxWidth().height(40.dp).then(if (onIr == null) Modifier else Modifier.clearAndSetSemantics { }), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until cuantas) {
            val si by androidx.compose.animation.core.animateFloatAsState(if (i == en) 1f else 0.34f, tween(250), label = "raya")
            Box(Modifier.weight(1f).height(40.dp).then(if (onIr == null) Modifier else Modifier.clickableSinOnda { onIr(i) }), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth().height(3.dp).graphicsLayer { alpha = si }.background(e.texto, RoundedCornerShape(2.dp)))
            }
        }
    }
}

// ── Baraja ──

private val ANCHO_CARTA = 296.dp
private val ALTO_CARTA = 368.dp
/** Lo que se asoma cada una de atrás. */
private val ASOMA = 14.dp
/** Desde aquí, al soltar se va. */
private val PARA_AVENTAR = 72.dp

@Composable
private fun Baraja(d: MixesAfuera, ancho: Dp) {
    val n = d.mixes.size
    var arriba by rememberSaveable { mutableIntStateOf(0) }
    val frente = arriba % n
    // Lo que lleva jalado la de enfrente.
    val jalon = remember { mutableFloatStateOf(0f) }
    var volando by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val densidad = LocalDensity.current
    val lejos = with(densidad) { (ancho + 64.dp).toPx() }
    val minimo = with(densidad) { PARA_AVENTAR.toPx() }
    val rapido = with(densidad) { 800.dp.toPx() }
    val hasta = (n - 1).coerceAtMost(3)
    fun avienta(lado: Float) {
        if (volando || n < 2) return
        volando = true
        alcance.launch {
            try {
                animate(jalon.floatValue, lado * lejos, animationSpec = tween(260)) { v, _ -> jalon.floatValue = v }
                arriba = (arriba + 1) % n
            } finally {
                jalon.floatValue = 0f
                volando = false
            }
        }
    }
    val aventar by rememberUpdatedState { lado: Float -> avienta(lado) }
    val ida = { (abs(jalon.floatValue) / lejos).coerceIn(0f, 1f) }
    Box(Modifier.fillMaxWidth().height(ALTO_CARTA + ASOMA * 2), contentAlignment = Alignment.BottomCenter) {
        for (p in hasta downTo 0) {
            val m = d.mixes[(frente + p) % n]
            key(m.id) {
                val forma = esquinaInicio(24.dp)
                Box(
                    Modifier.size(ANCHO_CARTA, ALTO_CARTA).zIndex(-p.toFloat()).graphicsLayer {
                        // Al irse la de enfrente, las demás dan un paso al frente al mismo tiempo.
                        val lugar = if (p == 0) 0f else p - ida()
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleX = 1f - 0.06f * lugar; scaleY = scaleX
                        translationY = -ASOMA.toPx() * lugar
                        // La del fondo sale de la nada: es la misma que se acaba de ir.
                        alpha = (hasta - lugar).coerceIn(0f, 1f).let { if (n == 1) 1f else it }
                        if (p == 0) {
                            translationX = jalon.floatValue
                            translationY = abs(jalon.floatValue) * 0.06f
                            rotationZ = jalon.floatValue / density * 0.045f
                        }
                        shadowElevation = if (lugar < 1f) 8.dp.toPx() else 0f
                        shape = forma; clip = true
                    }.then(if (p == 0) Modifier.draggable(
                        rememberDraggableState { x -> if (!volando) jalon.floatValue += x }, Orientation.Horizontal, enabled = n > 1,
                        onDragStopped = { v ->
                            val x = jalon.floatValue
                            if (abs(x) > minimo || (abs(v) > rapido && sign(v) == sign(x))) aventar(sign(x))
                            else animate(x, 0f, animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f)) { y, _ -> if (!volando) jalon.floatValue = y }
                        },
                    ).semantics {
                        contentDescription = "Mix ${frente + 1} de $n"
                        if (n > 1) customActions = listOf(CustomAccessibilityAction("Siguiente mix") { aventar(-1f); true })
                    }.tocableHundido({ d.abrir(m) }, 1f) else Modifier.clearAndSetSemantics { }),
                ) {
                    FotoEnCara(fotoDe(m), 400.dp, Modifier.fillMaxSize())
                    EscritoEnFoto(d, m, MedidasTitulo(32, 24, 2, artista = 14), ANCHO_CARTA)
                    if (p > 0) Box(Modifier.fillMaxSize().drawWithContent { drawRect(Color.Black.copy(alpha = (0.28f * (p - ida())).coerceIn(0f, 0.84f))) })
                }
            }
        }
    }
}

// ── Franjas ──

private val ANCHO_FRANJAS = 296.dp
/** Cada una más delgada que la de antes. */
private val FRANJAS = listOf(120, 54, 46, 38, 30)

@Composable
private fun Franjas(d: MixesAfuera) {
    val e = Onix.inicio
    val lista = rememberLazyListState()
    val paso = with(LocalDensity.current) { (ANCHO_FRANJAS + 12.dp).toPx() }
    LazyRow(state = lista, contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(d.mixes, key = { _, m -> m.id }) { i, m ->
            Column(Modifier.width(ANCHO_FRANJAS).tocableHundido({ d.abrir(m) }, 0.97f)) {
                val corre = { (lista.firstVisibleItemIndex + lista.firstVisibleItemScrollOffset / paso - i).coerceIn(-1f, 1f) }
                Row(Modifier.fillMaxWidth().height(208.dp).clip(esquinaInicio(18.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    val cinco = portadasDe(m, FRANJAS.size)
                    FRANJAS.forEachIndexed { k, w -> FotoEnCara(cinco.getOrNull(k), 240.dp, Modifier.width(w.dp).height(208.dp), corre = corre) }
                }
                Spacer(Modifier.height(12.dp))
                EscritoDeMix(m, 20, e.texto, e.tenue, Modifier.fillMaxWidth())
            }
        }
    }
}

// ── En portada ──

@Composable
private fun EnPortada(d: MixesAfuera, ancho: Dp) {
    val o = Onix.current
    val e = Onix.inicio
    val grande = remember(d.mixes) { d.mixes.firstOrNull { it.id == "hora" } ?: d.mixes.first() }
    val margen = orillaInicio()
    Box(Modifier.padding(horizontal = margen).fillMaxWidth().height(328.dp).tocableHundido({ d.abrir(grande) }, 0.98f).clip(esquinaInicio(24.dp))) {
        FotoEnCara(fotoDe(grande), 400.dp, Modifier.fillMaxSize())
        EscritoEnFoto(d, grande, MedidasTitulo(36, 26, 2, artista = 14), ancho - margen * 2)
    }
    val otros = remember(d.mixes) { d.mixes.filter { it.id != grande.id } }
    if (otros.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = margen), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(otros, key = { it.id }) { m ->
            Column(Modifier.width(112.dp).tocableHundido({ d.abrir(m) }, 0.96f)) {
                FotoEnCara(fotoDe(m), 160.dp, Modifier.size(112.dp).clip(esquinaInicio(14.dp)))
                Spacer(Modifier.height(8.dp))
                OnixText(m.nombre, size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, maxLines = 2, align = TextAlign.Start, numerosFijos = false, alto = 1.25.em, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

// ── Repisas ──

private const val EN_REPISA = 12

/** Una por disco: en el mix de un solo artista varias traen la misma portada y la repisa parecería repetida. */
internal fun unaPorDisco(canciones: List<Song>, cuantas: Int): List<Song> = canciones.distinctBy { it.album.ifBlank { it.title } }.take(cuantas)

@Composable
private fun Repisa(d: MixesAfuera, m: Mix) {
    val e = Onix.inicio
    val puesto = d.puesto(m)
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().clickableSinOnda { d.abrir(m) }.padding(horizontal = orillaInicio()).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            EscritoDeMix(m, 20, e.texto, e.tenue, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            PlayDeMix(d, m, 40.dp, e.principal, e.sobrePrincipal)
        }
        val las = remember(m.canciones) { unaPorDisco(m.canciones, EN_REPISA) }
        LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(las, key = { it.id }) { s ->
                val esta = puesto && d.player.song?.id == s.id
                val forma = esquinaInicio(8.dp)
                Box(
                    Modifier.size(96.dp).clip(forma).semantics { contentDescription = "${s.title}, ${s.artist}" }.toqueHundido({ d.tocar(m, s) }, { d.menu(s) }, 0.95f)
                        .then(if (esta) Modifier.border(3.dp, e.texto, forma) else Modifier),
                ) { PortadaPlana(s, 104.dp, Modifier.fillMaxSize()) }
            }
        }
    }
}

// ── Quién sale ──

private const val CARAS = 5

/** Los artistas de un mix, en el orden en que salen, cada uno con una canción suya. */
internal fun artistasDe(m: Mix): List<Pair<String, Song>> =
    m.canciones.mapNotNull { s -> artistaPrincipal(s.artist).takeIf { it.isNotBlank() }?.let { it to s } }.distinctBy { normalTexto(it.first) }

/** «A, B, C y 7 más». En el mix de un artista, su nombre ya está arriba: se dice con quién sale. */
internal fun quienesSon(m: Mix, artistas: List<String>): String {
    val suyo = m.id.startsWith("artista:")
    val los = if (suyo) artistas.filter { normalTexto(it) != normalTexto(m.id.removePrefix("artista:")) } else artistas
    val lista = when {
        los.isEmpty() -> return m.descripcion
        los.size == 1 -> los[0]
        los.size <= 3 -> los.dropLast(1).joinToString(", ") + " y " + los.last()
        else -> los.take(3).joinToString(", ") + " y ${los.size - 3} más"
    }
    return if (suyo) "Con $lista" else lista
}

@Composable
private fun QuienSale(d: MixesAfuera, m: Mix) {
    val o = Onix.current
    val e = Onix.inicio
    val artistas = remember(m.canciones) { artistasDe(m) }
    // Si no alcanzan las caras, se completa con otras portadas suyas: en el mix de uno solo, sus discos.
    val discos = remember(m.canciones) { unaPorDisco(m.canciones.filter { s -> artistas.take(CARAS).none { it.second.id == s.id } }, CARAS) }
    Column(Modifier.fillMaxWidth().tocableHundido({ d.abrir(m) }, 0.98f).padding(horizontal = orillaInicio()).padding(bottom = 24.dp)) {
        OnixText(m.nombre, size = o.text(22), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        OnixText(quienesSon(m, artistas.map { it.first }), size = o.text(14), color = e.tenue, maxLines = 2, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val lado = Modifier.size(56.dp)
            for (i in 0 until CARAS) {
                val a = artistas.getOrNull(i)
                val s = discos.getOrNull(i - artistas.size)
                if (a != null) CaraArtista(a.first, a.second, lado) else if (s != null) PortadaPlana(s, 64.dp, lado.clip(CircleShape)) else Spacer(lado)
            }
        }
    }
}
