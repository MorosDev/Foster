package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.EtiquetasMb
import dev.moros.onix.data.FilaDescubrir
import dev.moros.onix.data.FotosDeArtista
import dev.moros.onix.data.ListaYt
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Song
import dev.moros.onix.data.TopMexico
import dev.moros.onix.data.normalTexto
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.grimorio.FotosDelGrimorio
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CormorantGaramond
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tintasDeInicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun listaReproducible(lista: ListaYt, limite: Int = 50): ListaYt? {
    val temas = lista.canciones.filter { !it.ytId.isNullOrBlank() }.distinctBy { it.ytId }.take(limite)
    return if (temas.isEmpty()) null else lista.copy(canciones = temas)
}

internal fun portadasDeGenero(
    nombres: List<String>, canciones: List<Recomendacion>, puestos: Map<String, TopMexico.Puesto>,
): Map<String, String> = muestrasDeGenero(nombres, canciones, puestos).mapValues { it.value.portada.orEmpty() }

/** Una canción por género, para su miniatura y para decir quién suena ahí. Solo del catálogo que ya llegó a Explorar. */
internal fun muestrasDeGenero(
    nombres: List<String>, canciones: List<Recomendacion>, puestos: Map<String, TopMexico.Puesto>,
): Map<String, Recomendacion> {
    val etiquetas = nombres.associateBy { normalTexto(EtiquetasMb.normalEtiqueta(it)) }
    val resultado = mutableMapOf<String, Recomendacion>()
    val usadas = mutableSetOf<String>()
    for (c in canciones) {
        val url = c.portada?.takeIf { it.isNotBlank() && it !in usadas } ?: continue
        val estilos = listOfNotNull(puestos[c.clave]?.genero) + EtiquetasMb.de(c.artista)
        val genero = estilos.firstNotNullOfOrNull {
            etiquetas[normalTexto(EtiquetasMb.normalEtiqueta(it))]?.takeUnless(resultado::containsKey)
        } ?: continue
        usadas += url
        resultado[genero] = c
        if (resultado.size == nombres.size) break
    }
    return resultado
}

@Composable
internal fun VerMas(texto: String, onClick: () -> Unit) {
    val e = Onix.inicio
    Row(Modifier.heightIn(min = 40.dp).clickableSinOnda(onClick).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText(texto, Onix.current.text(13), e.texto.copy(alpha = .84f), weight = FontWeight.Medium)
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = e.tenue)
    }
}

@Composable
internal fun EncabezadoExplorar(titulo: String, detalle: String? = null, accion: String = "Ver todo", onAbrir: (() -> Unit)? = null) {
    val e = Onix.inicio
    val o = Onix.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            OnixText(titulo, o.text(22), e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-.7).sp,
                align = TextAlign.Start, maxLines = 2, numerosFijos = false)
            if (!detalle.isNullOrBlank()) OnixText(detalle, o.text(13), e.tenue, Modifier.padding(top = 3.dp),
                align = TextAlign.Start, maxLines = 2, numerosFijos = false)
        }
        if (onAbrir != null) VerMas(accion, onAbrir)
    }
}

@Composable
internal fun PuestoExplorar(c: Recomendacion, numero: Int, cambio: Int?, onTocar: () -> Unit, onMenu: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).toqueSinOnda(onTocar, onMenu).padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.width(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                OnixText(numero.toString(), o.text(16), e.texto, weight = FontWeight.Bold)
                if (cambio != null) {
                    val signo = if (cambio > 0) "▲" else if (cambio < 0) "▼" else "—"
                    OnixText(if (cambio == 0) signo else signo + kotlin.math.abs(cambio), o.text(10),
                        when {
                            cambio == 0 -> e.tenue
                            cambio > 0 -> Color.hsl(156f, .56f, if (e.oscuro) .68f else .28f)
                            else -> Color.hsl(8f, .85f, if (e.oscuro) .76f else .36f)
                        })
                }
            }
            Box(Modifier.size(46.dp).clip(formaPortada(9.dp)).background(e.linea)) {
                if (c.portada == null) Icon(Icons.Outlined.MusicNote, null, Modifier.align(Alignment.Center), tint = e.tenue)
                else ImagenSuave(rememberPortadaMix(c), Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f)) {
                OnixText(c.titulo, o.text(15), e.texto, weight = FontWeight.Medium, align = TextAlign.Start, numerosFijos = false)
                OnixText(c.artista, o.text(13), e.tenue, Modifier.padding(top = 2.dp), align = TextAlign.Start, numerosFijos = false)
            }
        }
        ControlSlot(size = 40, onClick = onMenu) { Icon(Icons.Outlined.MoreHoriz, "Opciones de " + c.titulo, tint = e.tenue) }
    }
}

@Composable
internal fun TopMexicoExplorar(
    top: ListaYt, puestos: Map<String, TopMexico.Puesto>, onAbrir: () -> Unit,
    onTocar: (Int) -> Unit, onMenu: (Recomendacion) -> Unit,
) {
    val o = Onix.current
    val e = Onix.inicio
    val acento = lerp(o.palette.accent, e.texto, .48f)
    val hoja = LocalHojaDeInicio.current
    val cantidad = if (puestos.isNotEmpty()) top.total ?: top.canciones.size else top.canciones.size
    val forma = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 28.dp).clip(forma)
        .then(if (hoja != null) Modifier.drawBehind { hoja.tintas().let { drawRect(Brush.linearGradient(listOf(it.boton, it.tarjeta, it.tarjeta))) } }
            else Modifier.background(Brush.linearGradient(listOf(lerp(e.tarjeta, o.palette.accent, .14f), e.tarjeta, e.tarjeta))).border(1.dp, e.texto.copy(alpha = .06f), forma)).padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 86.dp).clip(RoundedCornerShape(12.dp))) {
            OnixText(cantidad.toString(), 108.sp, acento.copy(alpha = .10f),
                Modifier.matchParentSize().wrapContentHeight(unbounded = true).graphicsLayer { rotationZ = -10f }.padding(end = 16.dp),
                weight = FontWeight.ExtraBold, align = TextAlign.End, letterSpacing = (-8).sp)
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickableSinOnda(onAbrir)) {
                    OnixText("MÉXICO", o.text(11), acento, letterSpacing = 2.sp, weight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OnixText("Top ", o.text(32), e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
                        OnixText(cantidad.toString(), o.text(32), acento, weight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
                    }
                    OnixText(top.autor, o.text(12), e.tenue)
                }
            }
        }
        top.canciones.take(5).forEachIndexed { i, c ->
            val puesto = puestos[c.clave]
            PuestoExplorar(c, i + 1, puesto?.cambio, { onTocar(i) }, { onMenu(c) })
        }
        // Abajo, no junto al número grande: arriba quedaban uno encima del otro.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { VerMas("Ver las $cantidad", onAbrir) }
    }
}

@Composable
internal fun RankingExplorar(
    titulo: String, lista: ListaYt, abrir: () -> Unit, tocar: (Int) -> Unit, menu: (Recomendacion) -> Unit,
) {
    EncabezadoExplorar(titulo, lista.titulo.takeUnless { it.equals(titulo, true) }?.let { listOf(it, lista.autor).filter(String::isNotBlank).joinToString(" · ") }, onAbrir = abrir)
    val enTarjeta = LocalHojaDeInicio.current != null
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(if (enTarjeta) 12.dp else 32.dp)) {
        items((lista.canciones.size + 3) / 4) { bloque ->
            Column(if (enTarjeta) Modifier.width(anchoDeTarjeta()).tarjetaDeInicio(RoundedCornerShape(16.dp)).padding(start = 4.dp, top = 8.dp, end = 8.dp, bottom = 8.dp) else Modifier.fillParentMaxWidth()) {
                val primero = bloque * 4
                for (i in primero until minOf(primero + 4, lista.canciones.size)) {
                    val c = lista.canciones[i]
                    PuestoExplorar(c, i + 1, null, { tocar(i) }, { menu(c) })
                }
            }
        }
    }
}

/** Un grupo de canciones en su tarjeta, sobre la hoja: deja asomar la siguiente. */
@Composable
internal fun anchoDeTarjeta(): Dp = (LocalConfiguration.current.screenWidthDp.dp - 56.dp).coerceAtMost(400.dp)

@Composable
private fun PortadaSimple(titulo: String, artista: String, imagen: ImageBitmap?, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val lado = (LocalConfiguration.current.screenWidthDp * .293f).dp.coerceAtMost(166.dp)
    Column(Modifier.width(lado).tocableHundido(onClick, .96f)) {
        Box(Modifier.size(lado).clip(RoundedCornerShape(12.dp)).background(e.tarjeta)) { ImagenSuave(imagen, Modifier.fillMaxSize()) }
        OnixText(titulo, o.text(14), e.texto, Modifier.padding(top = 8.dp), weight = FontWeight.Medium, align = TextAlign.Start, numerosFijos = false)
        OnixText(artista, o.text(13), e.tenue, Modifier.padding(top = 2.dp), align = TextAlign.Start, numerosFijos = false)
    }
}

@Composable
internal fun NovedadesExplorar(listas: List<ListaYt>, abrir: (ListaYt) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(listas.size) { i ->
            val l = listas[i]
            PortadaSimple(l.titulo, l.autor.ifBlank { l.anio ?: "Lanzamiento" },
                rememberImagenRemota(l.portada ?: l.canciones.firstOrNull()?.portada)) { abrir(l) }
        }
    }
}

@Composable
internal fun ReencuentrosExplorar(canciones: List<Song>, player: PlayerState, tocar: (Int) -> Unit) {
    if (DisenoElegido.diseno == Diseno.DISCO) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(canciones.size) { i ->
                val c = canciones[i]
                val puesta = c.id == player.song?.id
                FundaChica(rememberArtwork(c.uri, 136.dp), c.title, c.artist, null, sonando = puesta && player.isPlaying, puesta = puesta, onClick = { tocar(i) }, onMantener = {})
            }
        }
        return
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(canciones.size) { i ->
            val c = canciones[i]
            PortadaSimple(c.title, c.artist, rememberArtwork(c.uri, 128.dp)) { tocar(i) }
        }
    }
}

/** Usa fotos ya conocidas. No se solicita la ficha de cada artista al recorrer Explorar. */
@Composable
private fun fotoConocida(c: Recomendacion): String? {
    val context = LocalContext.current
    return remember(c) {
        c.canal?.let { FotosDeArtista.enMemoria(it) }?.takeIf { it.isNotBlank() }
            ?: FotosDelGrimorio.enMemoria(context, artistaPrincipal(c.artista))?.takeIf { it.isNotBlank() }
            ?: c.portada
    }
}

@Composable
internal fun RadarExplorar(
    cs: List<Recomendacion>, filas: List<FilaDescubrir>, onTocar: (Int) -> Unit, onMenu: (Recomendacion) -> Unit,
) {
    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(cs.size) { i ->
            CartaRadar(cs[i], filas, Modifier.fillParentMaxWidth(.92f), { onTocar(i) }, onMenu)
        }
    }
}

@Composable
internal fun CartaRadar(c: Recomendacion, filas: List<FilaDescubrir>, modifier: Modifier, onTocar: () -> Unit, onMenu: (Recomendacion) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val origen = remember(c, filas) { filas.firstOrNull { f -> !f.delMismo && f.canciones.any { it.clave == c.clave } }?.artistaSemilla }
    val artista = artistaPrincipal(c.artista)
    val foto = rememberImagenRemota(fotoConocida(c))
    val base = if (LocalHojaDeInicio.current != null) fondoDeFoto(foto) else lerp(e.tarjeta, Color.Black, if (e.oscuro) .18f else .82f)
    Box(modifier.height(186.dp).clip(formaPortada(18.dp))
        .background(base).toqueSinOnda({ onTocar() }, { onMenu(c) })) {
        ImagenSuave(foto, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.69f))
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(.31f to base, .87f to Color.Transparent))
            .background(Brush.verticalGradient(.36f to Color.Transparent, 1f to Color.Black.copy(alpha = .56f))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp).fillMaxWidth(.84f)) {
            OnixText(origen?.let { "Si te gusta $it" } ?: "Por lo que escuchas", o.text(13), e.sobreFotoTenue, numerosFijos = false)
            val enDisco = DisenoElegido.diseno == Diseno.DISCO
            OnixText(artista, o.text(if (enDisco) 25 else 33), e.sobreFoto, fontOverride = if (enDisco) null else CormorantGaramond,
                weight = if (enDisco) FontWeight.ExtraBold else FontWeight.SemiBold, align = TextAlign.Start, maxLines = 2, numerosFijos = false)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.background(Color.Black.copy(alpha = .28f), CircleShape).border(1.dp, e.sobreFotoTenue, CircleShape)
                .padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(16.dp), tint = e.sobreFoto)
                OnixText("Escuchar", o.text(13), e.sobreFoto, Modifier.padding(start = 6.dp), weight = FontWeight.Bold)
            }
        }
    }
}

/** En qué se deshace una foto que lleva texto al lado: su propio color. El texto claro lo pide [oscuro] en cualquier tema. */
@Composable
internal fun fondoDeFoto(foto: ImageBitmap?, oscuro: Boolean = true): Color {
    val de by produceState<Color?>(null, foto) { if (foto != null) value = withContext(Dispatchers.Default) { colorDominante(foto) } }
    return animateColorAsState(remember(de, oscuro) { tintasDeInicio(de, oscuro).cabeza }, tween(300), label = "fondo de la foto").value
}

@Composable
internal fun ArtistasExplorar(cs: List<Recomendacion>, abrir: (Recomendacion) -> Unit) {
    val e = Onix.inicio
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(cs.size) { i ->
            val c = cs[i]
            Column(Modifier.width(96.dp).tocableHundido({ abrir(c) }, .96f)) {
                Box(Modifier.size(96.dp).clip(CircleShape).background(e.tarjeta), contentAlignment = Alignment.Center) {
                    OnixText(artistaPrincipal(c.artista).take(1).uppercase(), Onix.current.text(32), e.tenue)
                    ImagenSuave(rememberImagenRemota(fotoConocida(c)), Modifier.fillMaxSize())
                }
                OnixText(artistaPrincipal(c.artista), Onix.current.text(14), e.texto, Modifier.fillMaxWidth().padding(top = 8.dp), numerosFijos = false)
            }
        }
    }
}

@Composable
internal fun GenerosExplorar(nombres: List<String>, portadas: Map<String, String>, onElegir: (String) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        nombres.chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                par.forEach { n ->
                    val tonos = remember(n) { mezclaDe(n) }
                    val url = portadas[n]
                    Box(Modifier.weight(1f).heightIn(min = 86.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(tonos)).tocableHundido({ onElegir(n) }, .96f)) {
                        Box(Modifier.matchParentSize()) {
                            val arte = url?.let { rememberImagenRemota(it) }
                            Box(Modifier.align(Alignment.CenterEnd).size(76.dp).graphicsLayer {
                                translationX = 6.dp.toPx(); rotationZ = 14f
                                shadowElevation = 10.dp.toPx(); shape = RoundedCornerShape(7.dp); clip = true
                            }.background(Brush.linearGradient(tonos.reversed()))) {
                                if (arte != null) ImagenSuave(arte, Modifier.fillMaxSize()) else {
                                    Box(Modifier.align(Alignment.Center).size(66.dp).background(Color.Black.copy(alpha = .72f), CircleShape)
                                        .border(1.dp, e.sobreFoto.copy(alpha = .25f), CircleShape))
                                    Box(Modifier.align(Alignment.Center).size(24.dp).background(tonos.first(), CircleShape)
                                        .border(2.dp, e.sobreFotoTenue, CircleShape))
                                }
                            }
                        }
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .62f)))))
                        OnixText(n, o.text(16), e.sobreFoto, Modifier.align(Alignment.BottomStart).padding(12.dp),
                            weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 2, numerosFijos = false)
                    }
                }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun FilaListaExplorar(lista: ListaYt, abrir: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Row(Modifier.fillMaxWidth().clickableSinOnda(abrir).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp).clip(formaPortada(9.dp)).background(e.tarjeta)) {
            ImagenSuave(rememberImagenRemota(lista.portada ?: lista.canciones.firstOrNull()?.portada), Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            OnixText(lista.titulo, o.text(15), e.texto, weight = FontWeight.Bold, numerosFijos = false)
            OnixText(lista.autor.ifBlank { lista.anio ?: "${lista.total ?: lista.canciones.size} canciones" },
                o.text(13), e.tenue, numerosFijos = false)
        }
        Icon(Icons.Outlined.ChevronRight, "Abrir", tint = e.tenue)
    }
}
