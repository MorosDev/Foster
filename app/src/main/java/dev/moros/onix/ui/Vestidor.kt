package dev.moros.onix.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.moros.onix.R
import dev.moros.onix.data.AparienciaMix
import dev.moros.onix.data.BrillosElegidos
import dev.moros.onix.data.HechasAMano
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.theme.BarraElegida
import dev.moros.onix.theme.ReproductorElegido
import dev.moros.onix.theme.BuiltInThemes
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.IconosDelSistema
import dev.moros.onix.theme.LetraFoster
import dev.moros.onix.theme.InicioElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.OnixTheme
import dev.moros.onix.theme.ResolvedTheme
import dev.moros.onix.theme.TintasDisco
import dev.moros.onix.theme.base
import dev.moros.onix.theme.conLetras
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.resolve
import dev.moros.onix.theme.temaDisco
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.SoftReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

// ───────────────────────── Cómo se presenta cada tema ─────────────────────────

/** Una pantalla de un tema, retratada. */
internal class Pantalla(val nombre: String, @DrawableRes val foto: Int)

/** La frase bajo su nombre y, si no deja escoger color, de dónde sale el suyo. */
internal class Presentacion(val frase: String, val color: String? = null)

internal val Diseno.presentacion: Presentacion
    get() = when (this) {
        Diseno.FOSTER -> Presentacion("El de siempre. Tú escoges color, barra y letra.")
        Diseno.DISCO -> Presentacion("Tu música en vinilos que giras con el dedo.", color = "Toma el color de lo que suena")
    }

/** Las pantallas de un tema; el [color] solo cambia las de Foster. Todos empiezan por el reproductor y siguen con el Inicio. */
internal fun pantallasDe(d: Diseno, color: OnixTheme): List<Pantalla> = when (d) {
    Diseno.DISCO -> listOf(
        Pantalla("Reproductor", R.drawable.tema_disco_reproductor), Pantalla("Inicio", R.drawable.tema_disco_inicio),
        Pantalla("Biblioteca", R.drawable.tema_disco_biblioteca), Pantalla("Explorar", R.drawable.tema_disco_explorar),
    )
    Diseno.FOSTER -> listOf("Reproductor", "Inicio", "Biblioteca", "Playlist").zip(
        when (color.id) {
            BuiltInThemes.Negro.id -> listOf(R.drawable.tema_foster_reproductor_onix, R.drawable.tema_foster_inicio_onix, R.drawable.tema_foster_biblioteca_onix, R.drawable.tema_foster_playlist_onix)
            BuiltInThemes.Ceniza.id -> listOf(R.drawable.tema_foster_reproductor_ceniza, R.drawable.tema_foster_inicio_ceniza, R.drawable.tema_foster_biblioteca_ceniza, R.drawable.tema_foster_playlist_ceniza)
            BuiltInThemes.Hueso.id -> listOf(R.drawable.tema_foster_reproductor_niebla, R.drawable.tema_foster_inicio_niebla, R.drawable.tema_foster_biblioteca_niebla, R.drawable.tema_foster_playlist_niebla)
            else -> listOf(R.drawable.tema_foster_reproductor_carbon, R.drawable.tema_foster_inicio_carbon, R.drawable.tema_foster_biblioteca_carbon, R.drawable.tema_foster_playlist_carbon)
        },
        ::Pantalla,
    )
}

/** Un tema con todo y su color: lo que se pone y a lo que se regresa. */
internal data class Atuendo(val diseno: Diseno, val color: OnixTheme) {
    val nombre: String get() = if (diseno == Diseno.FOSTER) color.name else diseno.nombre

    /** El color solo cuenta donde se escoge: Disco se ve igual con cualquiera guardado. */
    fun seVeComo(otro: Atuendo) = diseno == otro.diseno && (diseno != Diseno.FOSTER || color.id == otro.color.id)
}

/** Con los colores y la letra de [a]. Disco va con los del disco de sus fotos, no con los de lo que suena: si no, no combinarían. */
@Composable
internal fun rememberTemaDe(a: Atuendo): ResolvedTheme {
    val letras = a.diseno.letras ?: LetraFoster.propias
    return remember(a, letras) { conLetras((if (a.diseno == Diseno.DISCO) temaDisco(TintasDisco.muestra) else a.color).resolve(), letras) }
}

// ───────────────────────── Fotos ─────────────────────────

/** Lo ancho de una foto contra su alto. */
private const val FORMA_FOTO = 480f / 1040f

private class Foto(val imagen: ImageBitmap, val tono: Color?)

private val abiertas = ConcurrentHashMap<Int, SoftReference<Foto>>()

/** Se abre fuera del hilo de la pantalla: son varias a la vez y al entrar se trababa. Al cambiar de foto se queda la de antes hasta que llega la otra. */
@Composable
private fun rememberFoto(@DrawableRes id: Int): Foto? {
    val recursos = LocalContext.current.resources
    val foto by produceState(abiertas[id]?.get(), id) {
        value = abiertas[id]?.get() ?: withContext(Dispatchers.IO) {
            BitmapFactory.decodeResource(recursos, id, BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()?.let { Foto(it, colorDominante(it)) }
        }?.also { abiertas[id] = SoftReference(it) } ?: value
    }
    return foto
}

// ───────────────────────── El vestidor ─────────────────────────

/** Lo que miden los teléfonos de los lados contra el de enfrente. */
private const val LEJOS = 0.84f

/**
 * Ajustes → Apariencia. Los temas en grande y uno al lado del otro: la pantalla se viste del que está enfrente y ahí mismo se le
 * escoge el color. Cada tema trae sus propias opciones, así que nunca hay una apagada.
 */
@Composable
internal fun Vestidor(
    /** El color guardado de Foster, aunque traigas otro tema. */
    propio: OnixTheme,
    /** Con cuál enfrente se abre; null = el que traes. */
    abrirEn: Diseno?,
    onAtras: () -> Unit,
    onPoner: (Atuendo) -> Unit,
    onInicio: () -> Unit,
    onMixesFuera: () -> Unit,
    onReproductor: () -> Unit,
    onBarra: () -> Unit,
    onLetra: () -> Unit,
    onLetraDeCanciones: () -> Unit,
    onMixes: () -> Unit,
    onLigero: () -> Unit, onBrillos: () -> Unit,
) {
    val temas = Diseno.disponibles
    val traes = Atuendo(DisenoElegido.diseno, propio)
    var colorVisto by rememberSaveable(propio.id) { mutableStateOf(propio.id) }
    // El color guardado puede llevar ajustes encima del de fábrica: si es el que traes, va el tuyo.
    val color = if (colorVisto == propio.id) propio else BuiltInThemes.byId(colorVisto)
    var vista by rememberSaveable { mutableIntStateOf(0) }
    val pager = rememberPagerState(temas.indexOf(abrirEn ?: traes.diseno).coerceAtLeast(0)) { temas.size }
    var hoja by rememberSaveable { mutableStateOf(false) }
    val enfrente = Atuendo(temas[pager.currentPage], color)
    val scope = rememberCoroutineScope()

    // El teléfono de enfrente crece hasta ser la pantalla, y ahí se cambia la app: 0 = en su lugar, 1 = ya la tapa.
    var creciendo by remember { mutableStateOf<Atuendo?>(null) }
    val crece = remember { Animatable(0f) }
    var todo by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val lugares = remember { mutableMapOf<Int, LayoutCoordinates>() }
    fun poner(a: Atuendo) {
        if (creciendo != null) return
        if (ModoLigero.activo) { onPoner(a); return }
        creciendo = a
        scope.launch {
            crece.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
            onPoner(a)
        }
    }
    BackHandler(enabled = creciendo != null) {}

    val fondos = temas.map { d -> rememberFondoDe(Atuendo(d, color)) }
    ConTema(rememberTemaDe(enfrente)) {
        val e = Onix.inicio
        IconosDelSistema(clara = !e.oscuro)
        Box(Modifier.fillMaxSize().onGloballyPositioned { todo = it }.fondoDelVestidor(pager, fondos)) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickableSinOnda(onAtras), contentAlignment = Alignment.Center) {
                        Icon(IconosAjustes.atras, "Volver", tint = e.texto, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    OnixText("Apariencia", size = Onix.current.text(20), color = e.texto, weight = FontWeight.Bold)
                }
                Telefonos(temas, pager, color, vista, lugares, Modifier.fillMaxWidth().weight(1f)) { vista = (vista + 1) % pantallasDe(enfrente.diseno, color).size }
                // Lo de abajo cambia de golpe a la mitad del camino entre dos temas: ahí va transparente, y no se ve el brinco.
                Column(
                    Modifier.fillMaxWidth().graphicsLayer { alpha = (1f - abs(pager.currentPageOffsetFraction) * 2.4f).coerceIn(0f, 1f) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Pestanitas(pantallasDe(enfrente.diseno, color), vista) { vista = it }
                    Datos(enfrente, traes, onColor = { colorVisto = it.id })
                }
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonPoner(enfrente, enfrente.seVeComo(traes), Modifier.weight(1f)) { poner(enfrente) }
                    Box(
                        Modifier.size(56.dp).tocableHundido({ hoja = true }, 0.94f).clip(CircleShape).background(e.texto.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(IconosAjustes.controles, "Opciones de ${enfrente.diseno.nombre}", tint = e.texto, modifier = Modifier.size(24.dp)) }
                }
            }
            creciendo?.let { a ->
                val de = todo?.let { t -> lugares[temas.indexOf(a.diseno)]?.takeIf { it.isAttached }?.let { t.localBoundingBoxOf(it) } }
                if (de != null) Creciendo(pantallasDe(a.diseno, a.color), vista, de, crece.asState())
            }
        }
        if (hoja) {
            OpcionesDelTema(enfrente.diseno, onCerrar = { hoja = false }, onInicio = { hoja = false; onInicio() }, onMixesFuera = { hoja = false; onMixesFuera() }, onReproductor = { hoja = false; onReproductor() }, onBarra = { hoja = false; onBarra() }, onLetra = { hoja = false; onLetra() }, onLetraDeCanciones = { hoja = false; onLetraDeCanciones() },
                onMixes = { hoja = false; onMixes() }, onLigero = { hoja = false; onLigero() }, onBrillos = { hoja = false; onBrillos() })
        }
    }
}

/** El color de atrás de un tema y la luz que echa su reproductor. */
private class FondoDeTema(val fondo: State<Color>, val luz: State<Color>)

@Composable
private fun rememberFondoDe(a: Atuendo): FondoDeTema {
    val e = rememberTemaDe(a).base.let { b -> remember(b) { b.inicio() } }
    val tono = rememberFoto(pantallasDe(a.diseno, a.color)[0].foto)?.tono
    return FondoDeTema(
        animateColorAsState(e.fondo, tween(400), label = "fondo"),
        animateColorAsState(if (tono == null) e.fondo else lerp(e.fondo, tono, if (e.oscuro) 0.5f else 0.4f), tween(400), label = "luz"),
    )
}

/** Entre dos temas, el fondo va a medio camino, al paso del dedo. Se dibuja aparte: deslizar no rehace la pantalla. */
private fun Modifier.fondoDelVestidor(pager: PagerState, fondos: List<FondoDeTema>) = drawBehind {
    val donde = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, fondos.lastIndex.toFloat())
    val a = fondos[donde.toInt()]
    val b = fondos[(donde.toInt() + 1).coerceAtMost(fondos.lastIndex)]
    val t = donde - donde.toInt()
    val fondo = lerp(a.fondo.value, b.fondo.value, t)
    val luz = lerp(a.luz.value, b.luz.value, t)
    drawRect(fondo)
    drawRect(Brush.radialGradient(listOf(luz, luz.copy(alpha = 0f)), center = Offset(size.width / 2, size.height * 0.3f), radius = size.height * 0.42f))
}

/** Los teléfonos. Tocar el de enfrente ([onOtraPantalla]) enseña otra de sus pantallas; tocar uno de los lados lo trae. */
@Composable
private fun Telefonos(
    temas: List<Diseno>, pager: PagerState, color: OnixTheme, vista: Int, lugares: MutableMap<Int, LayoutCoordinates>, modifier: Modifier, onOtraPantalla: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier) {
        val alto = minOf(maxHeight - 16.dp, maxWidth * 0.62f / FORMA_FOTO)
        val ancho = alto * FORMA_FOTO
        HorizontalPager(
            pager, Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = (maxWidth - ancho) / 2), pageSize = PageSize.Fixed(ancho),
            beyondViewportPageCount = 1, key = { temas[it].clave },
        ) { i ->
            val pantallas = pantallasDe(temas[i], color)
            val quien = "${temas[i].nombre}, ${pantallas[vista.coerceAtMost(pantallas.lastIndex)].nombre}"
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(ancho, alto).graphicsLayer {
                        val lejos = abs(pager.currentPage - i + pager.currentPageOffsetFraction).coerceAtMost(1f)
                        val s = lerp(1f, LEJOS, lejos)
                        scaleX = s; scaleY = s
                    }.onGloballyPositioned { lugares[i] = it }
                        .semantics(mergeDescendants = true) { contentDescription = quien }
                        .clickableSinOnda { if (pager.currentPage == i) onOtraPantalla() else scope.launch { pager.animateScrollToPage(i) } },
                ) { Telefono(pantallas[vista.coerceAtMost(pantallas.lastIndex)].foto, RoundedCornerShape(24.dp), Modifier.fillMaxSize()) }
            }
        }
    }
}

@Composable
private fun Telefono(@DrawableRes foto: Int, forma: RoundedCornerShape, modifier: Modifier) {
    val e = Onix.inicio
    Box(modifier.shadow(12.dp, forma).clip(forma).background(e.tarjeta)) {
        Crossfade(foto, animationSpec = tween(250), label = "pantalla") { id ->
            val f = rememberFoto(id)
            val llega by animateFloatAsState(if (f == null) 0f else 1f, tween(200), label = "llega")
            if (f != null) {
                Image(f.imagen, null, Modifier.fillMaxSize().graphicsLayer { alpha = llega }, alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
            }
        }
        Box(Modifier.matchParentSize().border(1.dp, e.texto.copy(alpha = 0.22f), forma))
    }
}

/** De su lugar ([de]) a toda la pantalla. En el camino pasa a su Inicio, que es a donde se llega. */
@Composable
private fun Creciendo(pantallas: List<Pantalla>, vista: Int, de: Rect, cuanto: State<Float>) {
    val desde = rememberFoto(pantallas[vista.coerceAtMost(pantallas.lastIndex)].foto)
    val inicio = rememberFoto(pantallas[1].foto)
    Box(
        Modifier.fillMaxSize().clickableSinOnda {}.layout { m, c ->
            val t = cuanto.value
            val w = lerp(de.width, c.maxWidth.toFloat(), t).roundToInt()
            val h = lerp(de.height, c.maxHeight.toFloat(), t).roundToInt()
            val p = m.measure(Constraints.fixed(w, h))
            layout(c.maxWidth, c.maxHeight) { p.place(lerp(de.left, 0f, t).roundToInt(), lerp(de.top, 0f, t).roundToInt()) }
        }.graphicsLayer { clip = true; shape = RoundedCornerShape(24.dp * (1f - cuanto.value)) },
    ) {
        desde?.let { Image(it.imagen, null, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop) }
        inicio?.let {
            Image(it.imagen, null, Modifier.fillMaxSize().graphicsLayer { alpha = (cuanto.value * 1.6f - 0.4f).coerceIn(0f, 1f) }, alignment = Alignment.TopCenter,
                contentScale = ContentScale.Crop)
        }
    }
}

/** Los nombres de sus pantallas. */
@Composable
private fun Pestanitas(pantallas: List<Pantalla>, vista: Int, onVer: (Int) -> Unit) {
    val e = Onix.inicio
    // Con letra grande no caben las cuatro: se deslizan en vez de cortarse.
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        pantallas.forEachIndexed { i, p ->
            val si = i == vista
            // Lo que se ve mide 32; lo que se toca, 48.
            Box(Modifier.height(48.dp).semantics { selected = si }.clickableSinOnda { onVer(i) }, contentAlignment = Alignment.Center) {
                Box(
                    Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp)).background(e.texto.copy(alpha = if (si) 0.14f else 0f)).padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { OnixText(p.nombre, size = Onix.current.text(13), color = if (si) e.texto else e.tenue, weight = FontWeight.SemiBold, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun ColumnScope.Datos(a: Atuendo, traes: Atuendo, onColor: (OnixTheme) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    OnixText(a.diseno.nombre, size = o.text(34), color = e.texto, weight = FontWeight.ExtraBold, maxLines = 1, letterSpacing = (-0.8).sp)
    OnixText(a.diseno.presentacion.frase, size = o.text(14), color = e.tenue, align = TextAlign.Center, maxLines = 2,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
    // El mismo alto con o sin colores: al pasar de un tema a otro, lo de abajo no brinca.
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp), contentAlignment = Alignment.Center) {
        when (val suyo = a.diseno.presentacion.color) {
            null -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BuiltInThemes.all.forEach { t -> BotonColor(t, elegido = t.id == a.color.id, puesto = Atuendo(a.diseno, t).seVeComo(traes)) { onColor(t) } }
            }
            else -> OnixText(suyo, size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

/** Un color de Foster: la mitad es su fondo y la otra su acento. */
@Composable
private fun BotonColor(t: OnixTheme, elegido: Boolean, puesto: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    val suyo = remember(t) { t.base().inicio() }
    val aro by animateFloatAsState(if (elegido) 1f else 0f, tween(200), label = "aro")
    Box(
        Modifier.size(56.dp).semantics { selected = elegido; contentDescription = if (puesto) "${t.name}, lo traes puesto" else t.name }.tocableHundido(onClick, 0.92f),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(48.dp).graphicsLayer { alpha = aro }.border(2.dp, e.texto, CircleShape))
        Box(Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(0.5f to suyo.fondo, 0.5f to suyo.acento)).border(1.dp, e.texto.copy(alpha = 0.34f), CircleShape))
    }
}

@Composable
private fun BotonPoner(a: Atuendo, puesto: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val forma = RoundedCornerShape(28.dp)
    val fondo by animateColorAsState(if (puesto) e.principal.copy(alpha = 0f) else e.principal, tween(200), label = "poner")
    Row(
        modifier.height(56.dp).then(if (puesto) Modifier.border(1.dp, e.texto.copy(alpha = 0.34f), forma) else Modifier.tocableHundido(onClick, 0.97f))
            .clip(forma).background(fondo).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (puesto) Icon(IconosAjustes.ok, null, tint = e.texto, modifier = Modifier.size(20.dp))
        val dice = if (puesto) "Lo traes puesto" else if (a.diseno == Diseno.FOSTER) "Poner ${a.diseno.nombre} en ${a.color.name}" else "Poner ${a.diseno.nombre}"
        OnixText(dice, size = o.text(16), color = if (puesto) e.texto else e.sobrePrincipal, weight = FontWeight.Bold, maxLines = 1)
    }
}

// ───────────────────────── Opciones ─────────────────────────

/** Primero las del tema y luego las que valen con cualquiera. */
@Composable
private fun OpcionesDelTema(
    d: Diseno, onCerrar: () -> Unit, onInicio: () -> Unit, onMixesFuera: () -> Unit, onReproductor: () -> Unit, onBarra: () -> Unit, onLetra: () -> Unit, onLetraDeCanciones: () -> Unit, onMixes: () -> Unit, onLigero: () -> Unit, onBrillos: () -> Unit,
) {
    val delTema = Onix.current
    val context = LocalContext.current
    OnixSheet(onCerrar) {
        // La hoja toma la letra del tema que traes; esta es de otro mientras lo ves.
        ConTema(Onix.current.copy(headingFont = delTema.headingFont, titleFont = delTema.titleFont, bodyFont = delTema.bodyFont)) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                OnixText("Opciones de ${d.nombre}", size = Onix.current.text(22), color = Onix.inicio.texto, weight = FontWeight.ExtraBold, align = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                Column {
                    when (d) {
                        Diseno.FOSTER -> {
                            Renglon(IconosRepro.inicio, "Inicio", valor = InicioElegido.cara.nombre, onClick = onInicio)
                            Separador()
                            Renglon(IconosAjustes.mixes, "Mixes por fuera", valor = AparienciaMix.fuera.nombre, onClick = onMixesFuera)
                            Separador()
                            Renglon(IconosAjustes.reproduccion, "Reproductor", valor = ReproductorElegido.estilo.nombre, onClick = onReproductor)
                            Separador()
                            Renglon(IconosAjustes.barra, "Barra de abajo", valor = BarraElegida.estilo.nombre, onClick = onBarra)
                            Separador()
                            Renglon(IconosAjustes.tipos, "Letra", valor = nombreDeLetras(), onClick = onLetra)
                        }
                        Diseno.DISCO -> {
                            val suelto = DisenoElegido.discoSuelto != null
                            Renglon(IconosAjustes.disco, if (suelto) "Regresar el disco a su lugar" else "Disco flotante",
                                if (suelto) null else "Junto a la barra. Arrástralo a donde quieras.", onClick = if (suelto) ({ DisenoElegido.soltarDisco(context, null) }) else null)
                        }
                    }
                }
                Sec("Con cualquier tema")
                Column {
                    Renglon(IconosRepro.letra, "Letra de las canciones", valor = LetraReproductor.nombre, onClick = onLetraDeCanciones)
                    Separador()
                    Renglon(IconosAjustes.mixes, "Mixes por dentro", valor = AparienciaMix.estilo.nombre, onClick = onMixes)
                    Separador()
                    if (puedeDibujarse) {
                        val prendidas = listOfNotNull("hechas a mano".takeIf { HechasAMano.activo }, "Brillos".takeIf { BrillosElegidos.activo })
                        Renglon(IconosAjustes.brillos, "Portadas que se mueven", valor = prendidas.joinToString(" y ").replaceFirstChar { it.uppercase() }.ifEmpty { "Apagado" }, onClick = onBrillos)
                        Separador()
                    }
                    Renglon(IconosAjustes.pluma, "Modo ligero", "Menos animaciones", valor = ModoLigero.preferencia.nombre, onClick = onLigero)
                }
            }
        }
    }
}
