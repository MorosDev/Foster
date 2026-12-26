package dev.moros.onix.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.ArtistaRecomendado
import dev.moros.onix.data.AparienciaMix
import dev.moros.onix.data.EstiloMixFuera
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.CaraInicio
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tarjeta

/*
 * Las secciones que cambian de forma con cada cara del Inicio: los accesos, los mixes, «Hace un año» y tus artistas. Las demás son las de
 * siempre y solo siguen el molde (su orilla y sus esquinas).
 */

/** La orilla de las secciones, qué tan redondas van sus esquinas (1 = como siempre), el aire de sus títulos y si llevan su línea de abajo. */
internal class MoldeInicio(val margen: Dp = 16.dp, val esquina: Float = 1f, val aireArriba: Dp = 40.dp, val aireAbajo: Dp = 16.dp, val conSub: Boolean = true)

internal val LocalMoldeInicio = staticCompositionLocalOf { MoldeInicio() }

internal fun moldeDe(cara: CaraInicio): MoldeInicio = when (cara) {
    CaraInicio.GALERIA -> MoldeInicio(margen = MARGEN_DE_PARED, esquina = 0.25f, aireArriba = 48.dp, aireAbajo = 24.dp)
    CaraInicio.MURO -> MoldeInicio(esquina = 0f)
    CaraInicio.TOCADISCOS -> MoldeInicio(conSub = false)
    else -> MoldeInicio()
}

@Composable
internal fun orillaInicio(): Dp = LocalMoldeInicio.current.margen

@Composable
internal fun esquinaInicio(radio: Dp) = RoundedCornerShape(radio * LocalMoldeInicio.current.esquina)

// ── Accesos rápidos ──

@Composable
internal fun AccesosDe(cara: CaraInicio, accesos: List<Acceso>, onAbrir: (Acceso) -> Unit) {
    if (cara != CaraInicio.FOTO && cara != CaraInicio.TOCADISCOS) TituloInicio("Accesos rápidos")
    when (cara) {
        CaraInicio.TOCADISCOS -> AccesosEnCuadros(accesos, onAbrir)
        CaraInicio.DISCO, CaraInicio.PASILLO -> AccesosRapidos(accesos, onAbrir)
        CaraInicio.SANGRE -> AccesosRapidos(accesos, onAbrir) { a, m, abrir -> AccesoFundido(a, m, abrir) }
        CaraInicio.GALERIA -> AccesosRapidos(accesos, onAbrir) { a, m, abrir -> AccesoSuelto(a, m, abrir) }
        CaraInicio.LISTA -> AccesosRapidos(accesos, onAbrir) { a, m, abrir -> AccesoCuadrado(a, m, abrir) }
        // Pegadas a la foto y sin título: son parte de lo de arriba.
        CaraInicio.FOTO -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(accesos, key = { it.nombre }) { a -> AccesoEnFila(a) { onAbrir(a) } }
        }
        CaraInicio.MURO -> LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            items(accesos, key = { it.nombre }) { a -> AccesoPegado(a) { onAbrir(a) } }
        }
    }
}

/** La foto de un acceso, sin recorte: la forma la pone quien la usa. */
@Composable
internal fun FotoAcceso(a: Acceso, lado: Dp, modifier: Modifier) {
    Box(modifier.clipToBounds().background(Onix.inicio.linea), contentAlignment = Alignment.Center) {
        val s = when (a) {
            is Acceso.Favoritas -> a.portada
            is Acceso.Descargas -> a.portada
            is Acceso.DeAlbum -> a.canciones.firstOrNull()
            is Acceso.DeCancion -> a.cancion
            is Acceso.DePlaylist, is Acceso.DeMix, is Acceso.DeArtista -> null
        }
        // Cuadrada aunque su lugar no lo sea: lo que sobra no se ve.
        val m = Modifier.requiredSize(lado)
        when {
            a is Acceso.DePlaylist -> PlaylistCover(a.playlist, a.canciones, size = null, modifier = m, plana = true)
            a is Acceso.DeMix -> PlaylistCover(a.mix.comoPlaylist(), a.mix.canciones, size = null, modifier = m, plana = true, mosaico = true)
            a is Acceso.DeArtista -> CaraArtista(a.nombre, a.canciones.firstOrNull(), m, RoundedCornerShape(0.dp))
            s != null -> PortadaPlana(s, if (lado > 72.dp) 160.dp else 64.dp, m)
        }
    }
}

@Composable
private fun NombreDeAcceso(a: Acceso, modifier: Modifier, tamano: Int = 14) =
    OnixText(a.nombre, size = Onix.current.text(tamano), color = Onix.inicio.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = modifier)

/** A sangre: la foto llega a la orilla de su tarjeta y se deshace en ella. */
@Composable
private fun AccesoFundido(a: Acceso, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(56.dp).tarjeta(RoundedCornerShape(14.dp)).tocableHundido(onClick, 0.96f), verticalAlignment = Alignment.CenterVertically) {
        FotoAcceso(a, 64.dp, Modifier.size(64.dp, 56.dp).deshecha(Brush.horizontalGradient(0.55f to Color.Black, 1f to Color.Transparent)))
        Spacer(Modifier.width(4.dp))
        NombreDeAcceso(a, Modifier.weight(1f).padding(end = 12.dp))
    }
}

/** Galería: sin tarjeta, como en la pared. */
@Composable
private fun AccesoSuelto(a: Acceso, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(56.dp).tocableHundido(onClick, 0.96f), verticalAlignment = Alignment.CenterVertically) {
        FotoAcceso(a, 40.dp, Modifier.size(40.dp))
        Spacer(Modifier.width(12.dp))
        NombreDeAcceso(a, Modifier.weight(1f))
    }
}

@Composable
private fun AccesoCuadrado(a: Acceso, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(56.dp).tarjeta(RoundedCornerShape(12.dp)).tocableHundido(onClick, 0.96f).padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        FotoAcceso(a, 40.dp, Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(12.dp))
        NombreDeAcceso(a, Modifier.weight(1f))
    }
}

@Composable
private fun AccesoEnFila(a: Acceso, onClick: () -> Unit) {
    val forma = RoundedCornerShape(24.dp)
    // Van sobre la foto: un poco más marcadas que las demás tarjetas.
    Row(Modifier.height(48.dp).clip(forma).background(Onix.inicio.texto.copy(alpha = 0.15f)).tocableHundido(onClick, 0.96f).padding(start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        FotoAcceso(a, 32.dp, Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)))
        Spacer(Modifier.width(8.dp))
        NombreDeAcceso(a, Modifier)
    }
}

@Composable
private fun AccesoPegado(a: Acceso, onClick: () -> Unit) {
    Column(Modifier.width(104.dp).tocableHundido(onClick, 0.97f)) {
        FotoAcceso(a, 104.dp, Modifier.size(104.dp))
        NombreDeAcceso(a, Modifier.fillMaxWidth().padding(8.dp), 13)
    }
}

/** Deshace lo dibujado según la transparencia de [brocha]. */
internal fun Modifier.deshecha(brocha: Brush): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(brocha, blendMode = BlendMode.DstIn)
}

// ── Tus mixes ──

@Composable
internal fun MixesDe(cara: CaraInicio, d: MixesAfuera, fuera: EstiloMixFuera = AparienciaMix.fuera) {
    TituloInicio("Tus mixes", "Los arma Foster con lo que escuchas")
    if (fuera != EstiloMixFuera.INICIO) return MixesPorFuera(fuera, d)
    if (cara == CaraInicio.TOCADISCOS) return MixesEnCuadros(d)
    if (cara == CaraInicio.LISTA) return AlgunosMixes(d.mixes, MIXES_EN_LISTA) { m -> MixEnRenglon(m) { d.abrir(m) } }
    LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(aireEntreMixes(cara))) {
        items(d.mixes, key = { it.id }) { m -> TarjetaDeMix(cara, m) { d.abrir(m) } }
    }
}

internal fun aireEntreMixes(cara: CaraInicio): Dp = when (cara) { CaraInicio.GALERIA -> 32.dp; CaraInicio.PASILLO -> 8.dp; else -> 12.dp }

/** La tarjeta de un mix en cada cara. */
@Composable
internal fun TarjetaDeMix(cara: CaraInicio, m: Mix, abrir: () -> Unit) = when (cara) {
    CaraInicio.SANGRE -> MixAncho(m, abrir)
    CaraInicio.FOTO -> MixCartel(m, abrir)
    CaraInicio.PASILLO -> MixEnPasillo(m, abrir)
    CaraInicio.GALERIA -> MixColgado(m, abrir)
    CaraInicio.MURO -> MixPegado(m, abrir)
    CaraInicio.TOCADISCOS -> MixEnCuadro(m, abrir)
    CaraInicio.DISCO, CaraInicio.LISTA -> TarjetaMixCarta(m, abrir)
}

/** Los primeros, uno debajo de otro; los demás salen al pedirlos. */
@Composable
internal fun AlgunosMixes(mixes: List<Mix>, cuantos: Int, uno: @Composable (Mix) -> Unit) {
    var todos by rememberSaveable { mutableStateOf(false) }
    // Uno solo no se esconde: el renglón que lo ofrece ocupa casi lo mismo.
    val vistos = if (todos || mixes.size <= cuantos + 1) mixes else mixes.take(cuantos)
    vistos.forEach { m -> key(m.id) { uno(m) } }
    if (vistos.size < mixes.size) Box(Modifier.height(48.dp).clickableSinOnda { todos = true }.padding(horizontal = orillaInicio()), contentAlignment = Alignment.CenterStart) {
        OnixText("Ver los otros ${mixes.size - vistos.size}", size = Onix.current.text(14), color = Onix.inicio.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
    }
}

private const val MIXES_EN_LISTA = 5

/** Las portadas que dicen de qué va: una por álbum. Si son menos de [cuantas], se repiten. */
@Composable
internal fun portadasDe(m: Mix, cuantas: Int): List<Song> = remember(m.canciones, cuantas) {
    val unas = m.canciones.distinctBy { it.album.ifBlank { it.title } }.take(cuantas).ifEmpty { m.canciones.take(1) }
    if (unas.isEmpty()) unas else List(cuantas) { unas[it % unas.size] }
}

@Composable
internal fun EscritoDeMix(m: Mix, titulo: Int, color: Color, tenue: Color, modifier: Modifier, linea: TextAlign = TextAlign.Start) {
    val o = Onix.current
    Column(modifier) {
        OnixText(m.nombre, size = o.text(titulo), color = color, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, maxLines = 2, align = linea, numerosFijos = false, alto = 1.15.em, modifier = Modifier.fillMaxWidth())
        if (m.descripcion.isNotBlank()) OnixText(m.descripcion, size = o.text(13), color = tenue, maxLines = 2, align = linea, numerosFijos = false, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

/** La portada difuminada y, encima, la misma entrando por la derecha. */
@Composable
private fun MixAncho(m: Mix, onClick: () -> Unit) {
    val e = Onix.inicio
    val s = portadasDe(m, 1).firstOrNull()
    Box(Modifier.size(296.dp, 168.dp).clip(RoundedCornerShape(20.dp)).background(Color.Black).tocableHundido(onClick, 0.97f)) {
        rememberDifusa(s?.uri, 6)?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.36f)))
        if (s != null) PortadaPlana(s, 240.dp, Modifier.align(Alignment.CenterEnd).size(200.dp, 168.dp).deshecha(Brush.horizontalGradient(0f to Color.Transparent, 0.54f to Color.Black)))
        // Un título largo alcanza a la portada: también ahí tiene que leerse.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.44f))))
        EscritoDeMix(m, 22, e.sobreFoto, e.sobreFoto.copy(alpha = 0.86f), Modifier.align(Alignment.BottomStart).padding(16.dp).width(160.dp))
    }
}

@Composable
private fun MixCartel(m: Mix, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(Modifier.size(200.dp, 272.dp).clip(RoundedCornerShape(18.dp)).tocableHundido(onClick, 0.97f)) {
        portadasDe(m, 1).firstOrNull()?.let { s ->
            val arte = rememberArtwork(s.uri, 280.dp)
            ImagenSuave(arte, Modifier.background(e.linea).cubriendo(arte?.let { it.width.toFloat() / it.height } ?: 1f, centro = rememberCentro(s.uri)))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.8f))))
        EscritoDeMix(m, 22, e.sobreFoto, e.sobreFoto.copy(alpha = 0.86f), Modifier.align(Alignment.BottomStart).padding(16.dp))
    }
}

/** Un pasillo chico: una de frente y dos de lado. */
@Composable
private fun MixEnPasillo(m: Mix, onClick: () -> Unit) {
    val e = Onix.inicio
    val tres = portadasDe(m, 3)
    Column(Modifier.width(208.dp).tocableHundido(onClick, 0.97f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(136.dp), contentAlignment = Alignment.Center) {
            for (l in listOf(-1, 1, 0)) tres.getOrNull(if (l == 0) 0 else if (l < 0) 1 else 2)?.let { s ->
                PortadaPlana(s, 160.dp, Modifier.zIndex(if (l == 0) 1f else 0f).size(128.dp).graphicsLayer {
                    if (l != 0) {
                        translationX = l * 46.dp.toPx()
                        scaleX = 0.9f; scaleY = 0.9f
                        rotationY = -48f * l
                        cameraDistance = 5f * density
                    }
                }.clip(RoundedCornerShape(8.dp)).then(if (l == 0) Modifier else Modifier.sombreada()))
            }
        }
        Spacer(Modifier.height(16.dp))
        EscritoDeMix(m, 17, e.texto, e.tenue, Modifier.width(176.dp), TextAlign.Center)
    }
}

/** Más apagada: va atrás. */
private fun Modifier.sombreada(): Modifier = drawWithContent { drawContent(); drawRect(Color.Black.copy(alpha = 0.36f)) }

/** Tres cuadros colgados: uno grande y dos chicos. */
@Composable
private fun MixColgado(m: Mix, onClick: () -> Unit) {
    val e = Onix.inicio
    val tres = portadasDe(m, 3)
    Column(Modifier.width(216.dp).tocableHundido(onClick, 0.97f)) {
        Box(Modifier.fillMaxWidth().height(148.dp)) {
            listOf(Triple(0.dp, 12.dp, 136.dp), Triple(152.dp, 0.dp, 64.dp), Triple(152.dp, 80.dp, 48.dp)).forEachIndexed { i, (x, y, lado) ->
                val forma = RoundedCornerShape(2.dp)
                tres.getOrNull(i)?.let { PortadaPlana(it, if (lado > 72.dp) 160.dp else 64.dp, Modifier.offset(x, y).size(lado).shadow(6.dp, forma, spotColor = Color.Black.copy(alpha = 0.6f)).clip(forma)) }
            }
        }
        Spacer(Modifier.height(16.dp))
        EscritoDeMix(m, 17, e.texto, e.tenue, Modifier.fillMaxWidth())
    }
}

/** Con la lista: sus portadas en montón, como un fajo. */
@Composable
private fun MixEnRenglon(m: Mix, onClick: () -> Unit) {
    val e = Onix.inicio
    val tres = portadasDe(m, 3)
    Row(Modifier.fillMaxWidth().height(80.dp).tocableHundido(onClick, 0.98f).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(88.dp, 64.dp), contentAlignment = Alignment.CenterStart) {
            for (i in 2 downTo 0) tres.getOrNull(i)?.let { s ->
                PortadaPlana(s, 64.dp, Modifier.offset(x = (if (i == 0) 0 else if (i == 1) 17 else 32).dp).size((64 - 8 * i).dp).clip(RoundedCornerShape(6.dp)).then(if (i == 0) Modifier else Modifier.sombreada()))
            }
        }
        Spacer(Modifier.width(16.dp))
        EscritoDeMix(m, 17, e.texto, e.tenue, Modifier.weight(1f))
    }
}

@Composable
private fun MixPegado(m: Mix, onClick: () -> Unit) {
    val e = Onix.inicio
    val tres = portadasDe(m, 3)
    Column(Modifier.width(240.dp).tocableHundido(onClick, 0.97f)) {
        Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            tres.getOrNull(0)?.let { PortadaPlana(it, 160.dp, Modifier.size(160.dp)) }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 1..2) tres.getOrNull(i)?.let { PortadaPlana(it, 104.dp, Modifier.fillMaxWidth().weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        EscritoDeMix(m, 17, e.texto, e.tenue, Modifier.fillMaxWidth())
    }
}

// ── Hace un año ──

@Composable
internal fun HaceUnAnioDe(cara: CaraInicio, canciones: List<Song>, onClick: () -> Unit) {
    TituloInicio("Hace un año")
    when (cara) {
        CaraInicio.TOCADISCOS, CaraInicio.DISCO, CaraInicio.PASILLO, CaraInicio.LISTA -> HaceUnAnioFoto(canciones, onClick)
        CaraInicio.SANGRE, CaraInicio.FOTO -> AnioEnGrande(
            canciones, Modifier.fillMaxWidth().height(if (cara == CaraInicio.FOTO) 248.dp else 280.dp),
            foto = Modifier.deshecha(Brush.verticalGradient(0f to Color.Transparent, 0.25f to Color.Black, 0.72f to Color.Black, 1f to Color.Transparent)), abajo = 48.dp, onClick = onClick,
        )
        CaraInicio.GALERIA -> {
            val forma = RoundedCornerShape(3.dp)
            AnioEnGrande(
                canciones, Modifier.padding(horizontal = MARGEN_DE_PARED).fillMaxWidth().height(216.dp).shadow(12.dp, forma, spotColor = Color.Black.copy(alpha = 0.6f)).clip(forma),
                onClick = onClick,
            )
        }
        CaraInicio.MURO -> AnioEnGrande(canciones, Modifier.fillMaxWidth().height(304.dp), onClick = onClick)
    }
}

/** La portada de lo que más sonaba, ancha, con lo escrito encima. */
@Composable
private fun AnioEnGrande(canciones: List<Song>, modifier: Modifier, foto: Modifier = Modifier, abajo: Dp = 16.dp, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val s = canciones.first()
    val t = rememberTextoDeHaceUnAnio(canciones)
    Box(modifier.tocableHundido(onClick, 0.98f)) {
        Box(Modifier.fillMaxSize().then(foto)) {
            val arte = rememberArtwork(s.uri, 400.dp)
            ImagenSuave(arte, Modifier.fillMaxSize().background(e.linea).cubriendo(arte?.let { it.width.toFloat() / it.height } ?: 1f))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.15f to Color.Black.copy(alpha = 0f), 0.6f to Color.Black.copy(alpha = 0.64f), 1f to Color.Black.copy(alpha = 0.72f))))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = abajo)) {
            OnixText(t.fecha, size = o.text(13), color = e.sobreFoto.copy(alpha = 0.86f), weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
            OnixText(t.titulo, size = o.text(22), color = e.sobreFoto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 2, align = TextAlign.Start, numerosFijos = false, alto = 1.15.em, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            OnixText(t.artistas, size = o.text(14), color = e.sobreFoto.copy(alpha = 0.86f), align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ── Artistas que sigues ──

@Composable
internal fun SeguidosDe(cara: CaraInicio, artistas: List<ArtistaRecomendado>, onAbrir: (ArtistaRecomendado) -> Unit) {
    TituloInicio("Artistas que sigues")
    if (cara == CaraInicio.MURO) {
        val filas = if (artistas.size > 3) 2 else 1
        LazyHorizontalGrid(
            GridCells.Fixed(filas), Modifier.fillMaxWidth().height(120.dp * filas + 2.dp * (filas - 1)),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp),
        ) { items(artistas, key = { "s-" + it.nombre }) { a -> RetratoArtista(a, Modifier.size(120.dp), 0.dp) { onAbrir(a) } } }
        return
    }
    val retrato = when (cara) {
        CaraInicio.SANGRE, CaraInicio.FOTO -> Modifier.size(112.dp, 144.dp) to 14.dp
        CaraInicio.GALERIA -> Modifier.size(96.dp, 120.dp) to 3.dp
        else -> null
    }
    LazyRow(contentPadding = PaddingValues(horizontal = orillaInicio()), horizontalArrangement = Arrangement.spacedBy(if (retrato == null) 16.dp else 12.dp)) {
        items(artistas, key = { "s-" + it.nombre }) { a ->
            if (retrato == null) CirculoArtista(a, conQue = LocalMoldeInicio.current.conSub) { onAbrir(a) } else RetratoArtista(a, retrato.first, retrato.second) { onAbrir(a) }
        }
    }
}

/** Su foto con el nombre encima. */
@Composable
private fun RetratoArtista(a: ArtistaRecomendado, medida: Modifier, esquina: Dp, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val foto = rememberFotoDeArtista(a)
    Box(medida.clip(RoundedCornerShape(esquina)).background(e.tarjeta).tocableHundido(onClick, 0.96f), contentAlignment = Alignment.Center) {
        if (foto == null) OnixText(dev.moros.onix.data.inicial(a.nombre), size = o.text(32), color = e.tenue, weight = FontWeight.Medium)
        ImagenSuave(foto, Modifier.fillMaxSize())
        if (foto != null) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.72f))))
        OnixText(a.nombre, size = o.text(13), color = if (foto != null) e.sobreFoto else e.texto, weight = FontWeight.SemiBold, maxLines = 2, align = TextAlign.Start, numerosFijos = false, alto = 1.15.em,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp))
    }
}
