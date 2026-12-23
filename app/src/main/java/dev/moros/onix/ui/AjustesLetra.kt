package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import android.content.ContentUris
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.CombinacionLetra
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.Letra
import dev.moros.onix.theme.LetraFoster
import dev.moros.onix.theme.LetrasElegidas
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.reproductor
import dev.moros.onix.theme.letraDeCanciones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/** Las cuatro partes que se eligen por separado; cada una enseña en la vista previa lo que cambia. */
private enum class ParteLetra(val nombre: String, val vista: VistaLetra) {
    TITULOS("Títulos", VistaLetra.INICIO),
    TEXTO("Texto", VistaLetra.PLAYLIST),
    REPRODUCTOR("Reproductor", VistaLetra.REPRODUCTOR),
    CANCIONES("Letra de canciones", VistaLetra.LETRA),
}

private enum class VistaLetra(val nombre: String) { INICIO("Inicio"), PLAYLIST("Playlist"), REPRODUCTOR("Reproductor"), LETRA("Letra") }

private class AvisoLetra(val texto: String, val anterior: LetrasElegidas, val id: Int)

/** Cómo se llama lo elegido en el renglón de Apariencia. */
internal fun nombreDeLetras(l: LetrasElegidas = LetraFoster.elegidas): String {
    val combinacion = CombinacionLetra.entries.firstOrNull { l.es(it) }
    val par = if (l.titulos == l.texto) l.titulos.nombre else "${l.titulos.nombre} + ${l.texto.nombre}"
    return if (combinacion != null && combinacion != CombinacionLetra.PREDETERMINADA) "${combinacion.nombre} · $par"
    else if (combinacion == CombinacionLetra.PREDETERMINADA) "$par · Predeterminada" else "$par · A tu gusto"
}

/**
 * Ajustes → Apariencia → Letra. La vista previa se queda pegada arriba mientras bajas: así ves el cambio sin
 * regresar. Todo lo de la página también cambia al momento, porque lee las mismas letras.
 */
@Composable
internal fun PaginaLetra(nombre: String, idsMusica: List<Long>, onAtras: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val elegidas = LetraFoster.elegidas
    val scroll = rememberScrollState()
    val densidad = LocalDensity.current
    var vista by rememberSaveable { mutableStateOf(VistaLetra.INICIO) }
    var abierta by rememberSaveable { mutableStateOf<ParteLetra?>(null) }
    var aviso by remember { mutableStateOf<AvisoLetra?>(null) }
    var cuenta by remember { mutableIntStateOf(0) }
    var arribaVista by remember { mutableFloatStateOf(0f) }
    val destello = remember { Animatable(1f) }

    fun elegir(nuevas: LetrasElegidas, texto: String) {
        if (nuevas == LetraFoster.elegidas) return
        val antes = LetraFoster.elegidas
        LetraFoster.elegir(context, nuevas)
        aviso = AvisoLetra(texto, antes, ++cuenta)
        // Un parpadeo corto en la vista previa: sin él, el cambio de una letra parecida a otra ni se nota.
        scope.launch { destello.snapTo(0.25f); destello.animateTo(1f, tween(400)) }
    }

    BackHandler(enabled = abierta != null) { abierta = null }

    Box(Modifier.fillMaxSize().background(e.fondo)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            val solida = scroll.value > with(densidad) { 40.dp.toPx() }
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickableSinOnda(onAtras), contentAlignment = Alignment.Center) {
                        Icon(IconosAjustes.atras, "Volver", tint = e.texto, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    val alfa by animateFloatAsState(if (solida) 1f else 0f, tween(200), label = "titulo")
                    OnixText("Letra", size = o.text(16), color = e.texto, weight = FontWeight.Bold, modifier = Modifier.graphicsLayer { alpha = alfa })
                }
            }
            Column(Modifier.fillMaxSize().verticalScroll(scroll).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 96.dp)) {
                OnixText("Letra", size = o.text(28), color = e.texto, weight = FontWeight.ExtraBold, align = TextAlign.Start,
                    letterSpacing = (-0.5).sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                OnixText("Elige cómo se lee Foster. Cambia al momento.", size = o.text(14), color = e.tenue, align = TextAlign.Start,
                    maxLines = 3, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp))

                // Pegada arriba: se recorre con la lista hasta llegar al borde y ahí se queda, encima de lo demás.
                Column(
                    Modifier.zIndex(1f)
                        .onPlaced { arribaVista = it.positionInParent().y }
                        .graphicsLayer { translationY = (scroll.value - arribaVista).coerceAtLeast(0f) }
                        .background(e.fondo)
                        .padding(horizontal = 16.dp).padding(bottom = 8.dp),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(224.dp).tarjeta(RoundedCornerShape(16.dp))
                            .graphicsLayer { alpha = destello.value },
                    ) {
                        Crossfade(vista, animationSpec = tween(250), label = "vista") { v ->
                            when (v) {
                                VistaLetra.INICIO -> PreviaInicio(nombre, idsMusica)
                                VistaLetra.PLAYLIST -> PreviaPlaylist(idsMusica)
                                VistaLetra.REPRODUCTOR -> PreviaReproductor(idsMusica)
                                VistaLetra.LETRA -> PreviaLetra()
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Seg(VistaLetra.entries.map { it to it.nombre }, vista) { vista = it }
                }

                Sec("Combinaciones")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CombinacionLetra.entries, key = { it.name }) { c ->
                        TarjetaCombinacion(c, elegidas.es(c)) {
                            elegir(elegidas.copy(titulos = c.titulos, texto = c.texto, reproductor = null), "Letra: ${c.nombre}")
                        }
                    }
                }

                Sec("Por partes")
                Grupo {
                    ParteLetra.entries.forEachIndexed { i, parte ->
                        if (i > 0) Separador(conIcono = false)
                        val valor = when (parte) {
                            ParteLetra.TITULOS -> elegidas.titulos.nombre
                            ParteLetra.TEXTO -> elegidas.texto.nombre
                            ParteLetra.REPRODUCTOR -> elegidas.reproductor?.nombre ?: "Igual que títulos"
                            ParteLetra.CANCIONES -> elegidas.canciones.nombre
                        }
                        val giro by animateFloatAsState(if (abierta == parte) 90f else 0f, tween(200), label = "giro")
                        Renglon(
                            icono = null, nombre = parte.nombre, valor = valor,
                            onClick = {
                                abierta = if (abierta == parte) null else parte
                                if (abierta != null) vista = parte.vista
                            },
                            final = { Icon(IconosAjustes.chevron, null, tint = Onix.inicio.apagado, modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = giro }) },
                        )
                        AnimatedVisibility(abierta == parte, enter = expandVertically(tween(250)) + fadeIn(), exit = shrinkVertically(tween(200)) + fadeOut()) {
                            OpcionesDeParte(parte, elegidas) { nuevas, texto -> elegir(nuevas, texto) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(e.tenue))
                    Spacer(Modifier.width(8.dp))
                    OnixText("La predeterminada de cada parte", size = o.text(12), color = e.tenue, align = TextAlign.Start)
                }

                val yaEs = elegidas == LetrasElegidas.PREDETERMINADAS
                Grupo {
                    Renglon(
                        icono = null, nombre = "Volver a la predeterminada", sub = "Bricolage en títulos, Figtree en lo demás y Sora en las canciones",
                        onClick = if (yaEs) null else ({ elegir(LetrasElegidas.PREDETERMINADAS, "Letra predeterminada") }),
                    )
                }
                OnixText("El Grimorio y Rolo conservan su propia letra.", size = o.text(13), color = e.tenue, align = TextAlign.Start,
                    maxLines = 3, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
        }

        val actual = aviso
        // El último aviso se sigue dibujando mientras se va (si no, desaparece de golpe).
        var ultimo by remember { mutableStateOf<AvisoLetra?>(null) }
        if (actual != null) ultimo = actual
        LaunchedEffect(actual?.id) {
            if (actual != null) {
                delay(2600)
                if (aviso?.id == actual.id) aviso = null
            }
        }
        AnimatedVisibility(
            visible = actual != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        ) {
            val mostrado = ultimo ?: return@AnimatedVisibility
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(e.texto).padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnixText(mostrado.texto, size = o.text(14), color = e.fondo, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.weight(1f))
                Box(Modifier.height(40.dp).clip(RoundedCornerShape(8.dp)).clickableSinOnda {
                    LetraFoster.elegir(context, mostrado.anterior)
                    aviso = null
                }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    OnixText("Deshacer", size = o.text(14), color = e.fondo, weight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TarjetaCombinacion(c: CombinacionLetra, elegida: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val borde by animateColorAsState(if (elegida) e.texto else Color.Transparent, tween(200), label = "borde")
    Column(
        Modifier.width(136.dp).height(104.dp).tarjeta(RoundedCornerShape(12.dp))
            .border(2.dp, borde, RoundedCornerShape(12.dp)).clickableSinOnda(onClick).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            OnixText("Aa", size = (28 * c.titulos.escala).sp, color = e.texto, weight = FontWeight.Bold,
                fontOverride = LetraFoster.paraTitulos(c.titulos), numerosFijos = false)
            Spacer(Modifier.width(4.dp))
            OnixText("aa", size = 18.sp, color = e.tenue, fontOverride = LetraFoster.paraTexto(c.texto), numerosFijos = false)
        }
        Spacer(Modifier.weight(1f))
        OnixText(c.nombre, size = o.text(13), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start,
            fontOverride = LetraFoster.paraTexto(c.texto), modifier = Modifier.fillMaxWidth())
        OnixText(if (c.titulos == c.texto) c.titulos.nombre else "${c.titulos.nombre} + ${c.texto.nombre}", size = o.text(11),
            color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}

/** La fila de letras de una parte; un puntito marca la predeterminada. */
@Composable
private fun OpcionesDeParte(parte: ParteLetra, l: LetrasElegidas, onElegir: (LetrasElegidas, String) -> Unit) {
    val base = LetrasElegidas.PREDETERMINADAS
    // null = "Igual que títulos" (solo en el reproductor).
    val opciones: List<Letra?> = when (parte) {
        ParteLetra.TEXTO -> Letra.entries.filterNot { it.soloGrande }
        ParteLetra.REPRODUCTOR -> listOf<Letra?>(null) + Letra.entries
        else -> Letra.entries
    }
    val elegida: Letra? = when (parte) {
        ParteLetra.TITULOS -> l.titulos
        ParteLetra.TEXTO -> l.texto
        ParteLetra.REPRODUCTOR -> l.reproductor
        ParteLetra.CANCIONES -> l.canciones
    }
    val predeterminada: Letra? = when (parte) {
        ParteLetra.TITULOS -> base.titulos
        ParteLetra.TEXTO -> base.texto
        ParteLetra.REPRODUCTOR -> null
        ParteLetra.CANCIONES -> base.canciones
    }
    LazyRow(
        Modifier.fillMaxWidth().padding(bottom = 16.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(opciones, key = { it?.clave ?: "igual" }) { letra ->
            val muestra = letra ?: l.titulos
            val deTitulo = parte == ParteLetra.TITULOS || parte == ParteLetra.REPRODUCTOR
            CuadroLetra(
                familia = if (deTitulo) LetraFoster.paraTitulos(muestra) else LetraFoster.paraTexto(muestra),
                escala = if (deTitulo) muestra.escala else 1f,
                nombre = letra?.nombre ?: "Igual que títulos",
                elegida = letra == elegida,
                predeterminada = letra == predeterminada,
            ) {
                val nuevas = when (parte) {
                    ParteLetra.TITULOS -> l.copy(titulos = letra ?: return@CuadroLetra)
                    ParteLetra.TEXTO -> l.copy(texto = letra ?: return@CuadroLetra)
                    ParteLetra.REPRODUCTOR -> l.copy(reproductor = letra)
                    ParteLetra.CANCIONES -> l.copy(canciones = letra ?: return@CuadroLetra)
                }
                onElegir(nuevas, "${parte.nombre}: ${letra?.nombre ?: "igual que títulos"}")
            }
        }
    }
}

@Composable
private fun CuadroLetra(
    familia: androidx.compose.ui.text.font.FontFamily,
    escala: Float,
    nombre: String,
    elegida: Boolean,
    predeterminada: Boolean,
    onClick: () -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    val borde by animateColorAsState(if (elegida) e.texto else e.linea, tween(200), label = "borde")
    Box(
        Modifier.size(width = 88.dp, height = 96.dp).clip(RoundedCornerShape(12.dp)).background(e.fondo)
            .border(if (elegida) 2.dp else 1.dp, borde, RoundedCornerShape(12.dp)).clickableSinOnda(onClick),
    ) {
        OnixText("Aa", size = (32 * escala).sp, color = e.texto, weight = FontWeight.SemiBold, fontOverride = familia,
            numerosFijos = false, modifier = Modifier.align(Alignment.Center).padding(bottom = 16.dp))
        OnixText(nombre, size = o.text(11), color = if (elegida) e.texto else e.tenue, weight = if (elegida) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp))
        if (predeterminada) {
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(6.dp).clip(CircleShape).background(e.tenue))
        }
    }
}

// ───────────────────────── Vista previa ─────────────────────────

/** Unas portadas de tu música para que la vista previa se parezca a tu app; sin música, cuadros grises. */
@Composable
private fun rememberPortadasMuestra(ids: List<Long>): List<android.net.Uri> = remember(ids) {
    ids.shuffled(Random(7)).take(4).map { ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it) }
}

@Composable
private fun PortadaMuestra(uris: List<android.net.Uri>, i: Int, lado: Dp, esquina: Dp = 8.dp) {
    val bmp = rememberArtwork(uris.getOrNull(i), lado)
    Box(Modifier.size(lado).clip(RoundedCornerShape(esquina)).background(Onix.inicio.linea)) {
        bmp?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
    }
}

@Composable
private fun FilaMuestra(uris: List<android.net.Uri>, i: Int, titulo: String, sub: String) {
    val e = Onix.inicio
    val o = Onix.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        PortadaMuestra(uris, i, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            OnixText(sub, size = o.text(13), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PreviaInicio(nombre: String, ids: List<Long>) {
    val e = Onix.inicio
    val o = Onix.current
    val uris = rememberPortadasMuestra(ids)
    val saludo = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Buenos días"
            in 12..18 -> "Buenas tardes"
            else -> "Buenas noches"
        }
    }
    val fecha = remember { SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "MX")).format(Date()).replaceFirstChar { it.uppercase() } }
    val primero = nombre.trim().substringBefore(' ')
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        OnixText(if (primero.isBlank()) saludo else "$saludo, $primero", size = o.text(24), color = e.texto, weight = FontWeight.Bold,
            align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        OnixText(fecha, size = o.text(13), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        OnixText("Tus mixes", size = o.text(20), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        FilaMuestra(uris, 0, "Para esta tarde", "Mix · 30 canciones")
        Spacer(Modifier.height(8.dp))
        FilaMuestra(uris, 1, "Lo que vuelves a poner", "Mix · 24 canciones")
    }
}

@Composable
private fun PreviaPlaylist(ids: List<Long>) {
    val e = Onix.inicio
    val o = Onix.current
    val uris = rememberPortadasMuestra(ids)
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PortadaMuestra(uris, 2, 72.dp, 12.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                OnixText("Para manejar de noche", size = o.text(22), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start,
                    maxLines = 2, modifier = Modifier.fillMaxWidth())
                OnixText("Tú · 24 canciones · 1 h 18 min", size = o.text(13), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(16.dp))
        OnixText("CANCIONES", size = o.text(11), color = e.tenue, weight = FontWeight.SemiBold, letterSpacing = 0.9.sp,
            align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        FilaMuestra(uris, 0, "Luz de pasillo", "Bruma Norte · 3:42")
    }
}

@Composable
private fun PreviaReproductor(ids: List<Long>) = ConLetraElegida(reproductor = true) {
    val o = Onix.current
    val uris = rememberPortadasMuestra(ids)
    val portada = rememberArtwork(uris.getOrNull(0), 96.dp)
    val luz by produceState<ImageBitmap?>(null, portada) {
        value = portada?.let { b -> withContext(Dispatchers.Default) { runCatching { luzDesenfocada(b.asAndroidBitmap()).asImageBitmap() }.getOrNull() } }
    }
    val e = Onix.reproductor
    val tinta = e.tinta
    Box(Modifier.fillMaxSize().background(e.base)) {
        luz?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().graphicsLayer { alpha = 0.55f }) }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(e.base.copy(alpha = 0.15f), e.base.copy(alpha = 0.55f)))))
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Bottom) {
            PortadaMuestra(uris, 0, 72.dp, 8.dp)
            Spacer(Modifier.height(16.dp))
            OnixText("Luz de pasillo", size = o.text(26), color = tinta, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            OnixText("Bruma Norte", size = o.text(16), color = tinta.copy(alpha = 0.7f), weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(tinta.copy(alpha = 0.25f)).drawBehind {
                drawRect(tinta, size = size.copy(width = size.width * 0.38f))
            })
            Spacer(Modifier.height(4.dp))
            Row {
                OnixText("1:24", size = o.text(11), color = tinta.copy(alpha = 0.6f))
                Spacer(Modifier.weight(1f))
                OnixText("3:42", size = o.text(11), color = tinta.copy(alpha = 0.6f))
            }
        }
    }
}

private val VERSOS = listOf(
    "Te dejé la luz prendida en el pasillo",
    "por si vuelves sin avisar",
    "y la radio con la nuestra en el estribillo",
    "aunque ya no quieras bailar",
)

@Composable
private fun PreviaLetra() {
    val e = Onix.inicio
    val o = Onix.current
    val familia = letraDeCanciones
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
        VERSOS.forEachIndexed { i, v ->
            val actual = i == 1
            OnixText(
                v,
                size = o.text(if (actual) 22 else 17),
                color = when {
                    actual -> e.texto
                    i < 1 -> e.tenue.copy(alpha = 0.45f)
                    else -> e.tenue.copy(alpha = 0.8f - (i - 2) * 0.3f)
                },
                weight = FontWeight.Bold,
                fontOverride = familia,
                align = TextAlign.Start,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
    }
}
