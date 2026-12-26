package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.FilaDescubrir
import dev.moros.onix.data.ListasYt
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.theme.CormorantGaramond
import dev.moros.onix.theme.LuzClara
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sign

@Composable
internal fun CabeceraBaraja(
    perfil: Perfil, momentos: List<MomentoExplorar>, momento: MomentoExplorar,
    cartas: List<Recomendacion>, posicion: Int, cargando: Boolean, descubrir: Boolean,
    onPerfil: () -> Unit, onBuscar: () -> Unit, onDictar: () -> Unit, onReconocer: () -> Unit,
    onElegir: (String) -> Unit, onDescubrir: (Boolean) -> Unit, onMover: (Int) -> Unit,
    onPlay: () -> Unit, onLista: () -> Unit, filas: List<FilaDescubrir>,
) {
    val e = Onix.inicio
    val o = Onix.current
    val actual = cartas.getOrNull(posicion)
    val fotos = cartas.map { c -> key(c.clave) { rememberPortadaMix(c) } }
    val foto = fotos.getOrNull(posicion)
    val dominante by produceState<Color?>(null, foto) {
        value = foto?.let { withContext(Dispatchers.Default) { colorDominante(it) } }
    }
    val tono by animateColorAsState(dominante ?: e.tarjeta, tween(360), label = "Color del momento")
    var panel by rememberSaveable { mutableStateOf("") }
    val prefs = rememberPreferenciasMix()
    var fijos by remember { mutableStateOf(momentosFijos(prefs)) }
    val accesos = (listOf(momentos.first()) + fijos.mapNotNull { k -> momentos.find { it.clave == k } })
        .distinctBy { it.clave }.toMutableList()
    if (momento !in accesos) {
        if (accesos.size >= 3) accesos.removeAt(2)
        accesos.add(momento)
    }
    Box(Modifier.fillMaxWidth()) {
    if (!e.oscuro) LuzDeArriba(foto, LuzClara.PANTALLA, e.fondo, .38f, Modifier.matchParentSize(), mas = 88.dp)
    Column(Modifier.fillMaxWidth().then(if (!e.oscuro) Modifier else Modifier.background(Brush.verticalGradient(
        0f to tono.copy(alpha = .17f), .41f to tono.copy(alpha = .66f),
        .69f to tono.copy(alpha = .23f), 1f to Color.Transparent,
    ))).windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OnixText("Explorar", o.text(28), e.texto, Modifier.weight(1f), letterSpacing = (-.8).sp,
                weight = FontWeight.ExtraBold, align = TextAlign.Start, numerosFijos = false)
            FotoConMenu(perfil, 36.dp)
        }
        BuscadorExplorar(onBuscar, onDictar, onReconocer)
        val corta = LocalConfiguration.current.screenHeightDp < 770
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val ancho = maxWidth.coerceAtMost(460.dp)
            val lado = ancho * (if (corta) .38f else .394f)
            val alto = ancho * (if (corta) .48f else .5f)
            var arrastre by remember(cartas) { mutableFloatStateOf(0f) }
            val mover by rememberUpdatedState(onMover)
            val pos by rememberUpdatedState(posicion)
            Box(Modifier.width(ancho).height(alto).pointerInput(cartas) {
                if (cartas.size < 2) return@pointerInput
                detectHorizontalDragGestures(
                    onDragCancel = { arrastre = 0f },
                    onDragEnd = {
                        if (abs(arrastre) >= .21f) mover(Math.floorMod(pos - arrastre.sign.toInt(), cartas.size))
                        arrastre = 0f
                    },
                ) { change, dx ->
                    change.consume()
                    arrastre = (arrastre + dx / (size.width * .27f)).coerceIn(-1f, 1f)
                }
            }, contentAlignment = Alignment.Center) {
                if (actual == null) {
                    Box(Modifier.width(lado).height(lado * 1.10f).background(e.tarjeta, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center) { Icon(iconoMomento(momento), null, Modifier.size(44.dp), tint = e.tenue) }
                }
                cartas.forEachIndexed { i, c ->
                    key(c.clave) {
                        var d = i - posicion
                        if (d > cartas.size / 2) d -= cartas.size
                        if (d < -cartas.size / 2) d += cartas.size
                        val destino = d.toFloat() + arrastre
                        // La carta que cruza de un extremo al otro pasa detrás de las demás.
                        val x by animateFloatAsState(destino, tween(if (arrastre == 0f) 260 else 48), label = "Portada")
                        val distancia = abs(x)
                        val escala = 1f - .105f * distancia
                        val forma = RoundedCornerShape(lado * .14f)
                        Box(Modifier.zIndex(5f - abs(d)).width(lado).height(lado * 1.10f)
                            .graphicsLayer {
                                translationX = ancho.toPx() * x.sign * (.104f * distancia.coerceAtMost(1f) + .075f * (distancia - 1f).coerceAtLeast(0f))
                                translationY = (distancia * 5f + 2f).dp.toPx()
                                rotationZ = 10f * x
                                rotationY = -13f * x
                                cameraDistance = 18f * density
                                scaleX = escala
                                scaleY = escala
                                shape = forma
                                shadowElevation = 8.dp.toPx()
                                clip = true
                            }.background(e.tarjeta).clickableSinOnda { if (i == posicion) onPlay() else onMover(i) },
                            contentAlignment = Alignment.Center) {
                            if (fotos[i] == null) Icon(Icons.Outlined.MusicNote, c.titulo, tint = e.tenue)
                            ImagenSuave(fotos[i], Modifier.fillMaxSize(), c.titulo + " · " + c.artista)
                            Box(Modifier.fillMaxSize().border(1.dp, e.sobreFoto.copy(alpha = .24f), forma))
                        }
                    }
                }
                if (cartas.size > 1) {
                    Row(Modifier.fillMaxWidth().zIndex(7f).padding(horizontal = ancho * .018f), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (delta in listOf(-1, 1)) {
                            ControlSlot(size = 42, onClick = { onMover(Math.floorMod(posicion + delta, cartas.size)) }) {
                                Box(Modifier.size((ancho * .09f).coerceAtMost(36.dp)).background(e.texto.copy(alpha = .06f), CircleShape)
                                    .border(1.dp, e.texto.copy(alpha = .24f), CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(if (delta < 0) Icons.Outlined.ChevronLeft else Icons.Outlined.ChevronRight,
                                        if (delta < 0) "Anterior" else "Siguiente", tint = e.texto, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(16.dp), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            if (cartas.size > 1) cartas.indices.forEach { i ->
                Box(Modifier.size(if (posicion == i) 16.dp else 4.dp, 4.dp)
                    .background(e.texto.copy(alpha = if (posicion == i) 1f else .32f), CircleShape))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            ControlSlot(onClick = { panel = "Afina tus momentos" }) {
                Box(Modifier.size(42.dp).background(e.texto.copy(alpha = .08f), CircleShape)
                    .border(1.dp, e.texto.copy(alpha = .22f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Tune, "Afinar momentos", tint = e.texto, modifier = Modifier.size(21.dp))
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 5.dp).clickableSinOnda { if (actual == null) panel = "Momentos" else onLista() },
                horizontalAlignment = Alignment.CenterHorizontally) {
                val tam = if (momento.titulo.length > 16 || LocalConfiguration.current.screenWidthDp < 360) 30 else 35
                OnixText(momento.titulo, o.text(tam), e.texto, fontOverride = CormorantGaramond, weight = FontWeight.SemiBold,
                    maxLines = 2, numerosFijos = false, letterSpacing = (-.9).sp)
                OnixText(actual?.let { it.titulo + "  ·  " + it.artista } ?: if (cargando) "Preparando tu mix…" else "Prueba otro momento",
                    o.text(13), e.texto.copy(alpha = .88f), numerosFijos = false)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).background(e.principal.copy(alpha = if (actual == null) .34f else 1f))
                .then(if (actual == null) Modifier else Modifier.tocableHundido(onPlay, .92f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, "Reproducir mix", tint = e.sobrePrincipal, modifier = Modifier.size(27.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            accesos.forEach { m ->
                val activo = m == momento
                Row(Modifier.weight(1f).heightIn(min = 38.dp).clip(CircleShape)
                    .background(if (activo) tono.copy(alpha = .32f) else e.texto.copy(alpha = .05f))
                    .border(1.dp, e.texto.copy(alpha = if (activo) .25f else .09f), CircleShape)
                    .clickableSinOnda { onElegir(m.clave) }.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                    Icon(iconoMomento(m), null, tint = e.texto, modifier = Modifier.size(15.dp))
                    OnixText(m.boton, o.text(12), e.texto, weight = if (activo) FontWeight.Bold else FontWeight.Medium, numerosFijos = false)
                }
            }
            Box(Modifier.size(38.dp).background(e.texto.copy(alpha = .06f), CircleShape)
                .border(1.dp, e.linea, CircleShape).clickableSinOnda { panel = "Momentos" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.GridView, "Todos los momentos", tint = e.texto, modifier = Modifier.size(18.dp))
            }
        }
    }
    }
    PanelMomentos(panel, { panel = it }, momentos, momento, actual?.portada, filas, descubrir, onDescubrir, onElegir, fijos) { fijos = it; guardarFijos(prefs, it) }
}

internal fun momentosFijos(prefs: android.content.SharedPreferences): List<String> = prefs.getString("fijos", "energia,manejar").orEmpty().split(',')

internal fun guardarFijos(prefs: android.content.SharedPreferences, fijos: List<String>) = prefs.edit().putString("fijos", fijos.joinToString(",")).apply()

/** Las hojas de los momentos: todos, afinarlos y los accesos rápidos. [panel] = cuál está abierta ("" = ninguna). */
@Composable
internal fun PanelMomentos(
    panel: String, onPanel: (String) -> Unit, momentos: List<MomentoExplorar>, momento: MomentoExplorar, portada: String?,
    filas: List<FilaDescubrir>, descubrir: Boolean, onDescubrir: (Boolean) -> Unit, onElegir: (String) -> Unit,
    fijos: List<String>, onFijos: (List<String>) -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    if (panel.isNotEmpty()) HojaExplorar(panel, { onPanel("") }) {
        val context = LocalContext.current
        val propias = momentos.filter { it.semillas.isNotEmpty() }
        val animo = setOf("romance", "llorar", "energia")
        val grupos = listOf(
            "Hechos para ti" to (listOf(momentos.first()) + propias),
            "Estados de ánimo" to momentos.filter { it.clave in animo },
            "Actividades" to momentos.drop(1).filter { it.semillas.isEmpty() && it.clave !in animo },
        )
        fun escoger(m: MomentoExplorar) { onElegir(m.clave); onPanel("") }
        val fotosGuardadas = remember(momentos, filas, portada) {
            momentos.associate { m ->
                val portada = when {
                    m.clave == momento.clave -> portada
                    m.semillas.isNotEmpty() -> candidatasPropias(m.semillas, filas).firstNotNullOfOrNull { it.portada }
                    else -> ListasYt.guardadas(context, m.categoria)?.firstNotNullOfOrNull { it.portada }
                }
                m.clave to portada
            }
        }
        key(panel) {
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (panel == "Momentos") {
                    item {
                        OnixText("Elige otro mix sin cambiar lo que suena.", o.text(14), e.tenue, maxLines = 2, align = TextAlign.Start)
                        Spacer(Modifier.height(12.dp))
                        AccionExplorar("Afina tus momentos", Icons.Outlined.Tune) { onPanel("Afina tus momentos") }
                    }
                    grupos.forEach { (titulo, grupo) ->
                        if (grupo.isNotEmpty()) item {
                            OnixText(titulo, o.text(17), e.texto, Modifier.padding(top = 10.dp), weight = FontWeight.Bold)
                        }
                        items(grupo.chunked(2)) { par ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                par.forEach { m ->
                                    val forma = RoundedCornerShape(14.dp)
                                    Box(Modifier.weight(1f).height(90.dp).clip(forma).background(Brush.linearGradient(mezclaDe(m.clave)))
                                        .clickableSinOnda { escoger(m) }) {
                                        val fotoGuardada = rememberImagenRemota(fotosGuardadas[m.clave])
                                        if (fotoGuardada != null) ImagenSuave(fotoGuardada, Modifier.fillMaxSize())
                                        else Icon(iconoMomento(m), null, Modifier.align(Alignment.TopEnd).padding(6.dp).size(48.dp),
                                            tint = Color.White.copy(alpha = .25f))
                                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xb0040404)))))
                                        OnixText(m.boton, o.text(15), Color.White, Modifier.align(Alignment.BottomStart).padding(12.dp),
                                            weight = FontWeight.Bold, maxLines = 2, align = TextAlign.Start)
                                        if (m.clave == momento.clave) Box(Modifier.matchParentSize().border(2.dp, e.texto, forma))
                                    }
                                }
                                if (par.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    item { AccionExplorar("Editar accesos rápidos", Icons.Outlined.Tune) { onPanel("Accesos rápidos") } }
                } else if (panel == "Accesos rápidos") {
                    item { OnixText("Ahorita siempre estará visible. Elige otros dos momentos para tenerlos a mano.",
                        o.text(14), e.tenue, align = TextAlign.Start, maxLines = 3) }
                    items(momentos.drop(1), key = { it.clave }) { m ->
                        Row(Modifier.fillMaxWidth().clickableSinOnda {
                            onFijos(if (m.clave in fijos) fijos.reversed() else (fijos + m.clave).takeLast(2))
                        }.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                            OnixText(m.boton, o.text(15), e.texto, Modifier.weight(1f), align = TextAlign.Start)
                            Icon(if (m.clave in fijos) Icons.Outlined.Check else Icons.Outlined.Add,
                                if (m.clave in fijos) "Fijado" else "Fijar", tint = e.texto)
                        }
                    }
                    item { AccionExplorar("Listo", Icons.Outlined.Check, true) { onPanel("") } }
                } else {
                    item {
                        OnixText("Elige el sonido que más va contigo o ajusta cuánto quieres descubrir en tus mixes.",
                            o.text(14), e.tenue, align = TextAlign.Start, maxLines = 3)
                        if (propias.isNotEmpty()) OnixText("Tu sonido", o.text(17), e.texto, Modifier.padding(top = 18.dp), weight = FontWeight.Bold)
                    }
                    items(propias, key = { it.clave }) { m ->
                        Row(Modifier.fillMaxWidth().clickableSinOnda { escoger(m) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)).background(Brush.linearGradient(mezclaDe(m.clave)))) {
                                ImagenSuave(rememberImagenRemota(fotosGuardadas[m.clave]), Modifier.fillMaxSize())
                            }
                            Column(Modifier.weight(1f)) {
                                OnixText(m.titulo, o.text(16), e.texto, weight = FontWeight.Bold)
                                OnixText(m.descripcion, o.text(13), e.tenue)
                            }
                            Icon(Icons.Outlined.ChevronRight, "Elegir", tint = e.tenue)
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                OnixText("Descubrir más", o.text(16), e.texto, weight = FontWeight.Bold)
                                OnixText("Más artistas nuevos afines a ti", o.text(13), e.tenue, align = TextAlign.Start, maxLines = 2)
                            }
                            androidx.compose.material3.Switch(checked = descubrir, onCheckedChange = onDescubrir)
                        }
                        AccionExplorar("Todos los momentos", Icons.Outlined.GridView) { onPanel("Momentos") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberPreferenciasMix(): android.content.SharedPreferences {
    val context = LocalContext.current
    return remember(context) { context.getSharedPreferences("explorar_momentos", android.content.Context.MODE_PRIVATE) }
}

internal fun iconoMomento(m: MomentoExplorar): ImageVector = when (m.clave) {
    "ahorita" -> if (m.titulo.contains("noche") || m.titulo.contains("madrugada")) Icons.Outlined.NightsStay else Icons.Outlined.WbSunny
    "manejar" -> Icons.Outlined.DirectionsCar
    "energia" -> Icons.Outlined.Bolt
    "entrenar" -> Icons.Outlined.FitnessCenter
    "romance" -> Icons.Outlined.FavoriteBorder
    "concentrarse" -> Icons.Outlined.Headphones
    "fiesta" -> Icons.Outlined.Celebration
    "dormir" -> Icons.Outlined.Bedtime
    "llorar" -> Icons.Outlined.WaterDrop
    else -> Icons.Outlined.GraphicEq
}

@Composable
internal fun EnElMix(
    canciones: List<Recomendacion>, onTodo: () -> Unit, onTocar: (Int) -> Unit, onMenu: (Recomendacion) -> Unit,
) {
    val prefs = rememberPreferenciasMix()
    var tarjetas by remember { mutableStateOf(prefs.getBoolean("tarjetas", false)) }
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OnixText("En el mix", o.text(21), e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-.6).sp)
        OnixText(canciones.size.toString(), o.text(12), e.tenue, Modifier.background(e.tarjeta, RoundedCornerShape(6.dp)).padding(5.dp, 2.dp))
        Spacer(Modifier.weight(1f))
        Row(Modifier.clip(CircleShape).background(e.tarjeta).padding(2.dp)) {
            for (tipo in listOf(false, true)) {
                Box(Modifier.size(34.dp, 30.dp).clip(CircleShape)
                    .background(if (tipo == tarjetas) e.texto.copy(alpha = .15f) else Color.Transparent)
                    .clickableSinOnda { tarjetas = tipo; prefs.edit().putBoolean("tarjetas", tipo).apply() }, contentAlignment = Alignment.Center) {
                    Icon(if (tipo) Icons.Outlined.GridView else Icons.Outlined.ViewList, if (tipo) "Portadas" else "Lista",
                        tint = if (tipo == tarjetas) e.texto else e.tenue, modifier = Modifier.size(18.dp))
                }
            }
        }
        Row(Modifier.heightIn(min = 40.dp).clickableSinOnda(onTodo), verticalAlignment = Alignment.CenterVertically) {
            OnixText("Ver todo", o.text(13), e.texto)
            Icon(Icons.Outlined.ChevronRight, null, tint = e.tenue, modifier = Modifier.size(16.dp))
        }
    }
    val primero = if (canciones.size > 1) 1 else 0
    key(canciones.first().clave, tarjetas) {
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (tarjetas) 10.dp else 32.dp)) {
            if (tarjetas) {
                items(canciones.size - primero) { j ->
                    val c = canciones[j + primero]
                    val img = rememberPortadaMix(c)
                    Box(Modifier.width(136.dp).height(150.dp).clip(RoundedCornerShape(16.dp)).background(e.tarjeta)
                        .clickableSinOnda { onTocar(j + primero) }, contentAlignment = Alignment.BottomCenter) {
                        ImagenSuave(img, Modifier.fillMaxSize(), c.titulo)
                        Column(Modifier.fillMaxWidth().padding(5.dp).clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = .66f)).border(1.dp, e.sobreFoto.copy(alpha = .2f), RoundedCornerShape(12.dp))
                            .padding(8.dp)) {
                            OnixText(c.titulo, o.text(13), e.sobreFoto, weight = FontWeight.Bold, numerosFijos = false)
                            OnixText(c.artista, o.text(12), e.sobreFotoTenue, numerosFijos = false)
                        }
                    }
                }
            } else {
                items((canciones.size - primero + 2) / 3) { bloque ->
                    val inicio = primero + bloque * 3
                    Column(Modifier.fillParentMaxWidth()) {
                        for (i in inicio until minOf(inicio + 3, canciones.size)) {
                            val c = canciones[i]
                            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(1f).clickableSinOnda { onTocar(i) }.padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(46.dp).clip(formaPortada(10.dp)).background(e.tarjeta)) {
                                        ImagenSuave(rememberPortadaMix(c), Modifier.fillMaxSize())
                                    }
                                    Column(Modifier.weight(1f)) {
                                        OnixText(c.titulo, o.text(15), e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
                                        OnixText(c.artista, o.text(13), e.tenue, align = TextAlign.Start, numerosFijos = false)
                                    }
                                }
                                ControlSlot(size = 42, onClick = { onMenu(c) }) {
                                    Icon(Icons.Outlined.MoreHoriz, "Opciones de " + c.titulo, tint = e.tenue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
