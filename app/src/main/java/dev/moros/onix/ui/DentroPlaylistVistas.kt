package dev.moros.onix.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.moros.onix.data.ArribaPlaylist
import dev.moros.onix.data.DentroPlaylist
import dev.moros.onix.data.FondoPlaylist
import dev.moros.onix.data.ListaPlaylist
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.PortadaElegida
import dev.moros.onix.data.QueSeVe
import dev.moros.onix.data.Song
import dev.moros.onix.data.arribaE
import dev.moros.onix.data.listaE
import dev.moros.onix.data.portadaElegida
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberPortadaDePlaylist
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlin.math.abs

/** Lo que se pinta en una imagen de lo de arriba de la playlist. */
internal sealed interface ImagenArriba {
    data object Portada : ImagenArriba
    data class DeCancion(val song: Song) : ImagenArriba
    data class Foto(val nombre: String) : ImagenArriba
}

@Composable
internal fun PintarImagenArriba(img: ImagenArriba, playlist: Playlist, orden: List<Song>, lado: Dp, modifier: Modifier) {
    val e = Onix.inicio
    when (img) {
        ImagenArriba.Portada -> PortadaDePlaylistAdentro(playlist, orden, lado, modifier)
        is ImagenArriba.DeCancion -> Box(modifier.background(e.linea)) {
            ImagenSuave(rememberArtwork(img.song.uri, lado), Modifier.fillMaxSize())
        }
        is ImagenArriba.Foto -> Box(modifier.background(e.linea)) {
            ImagenSuave(rememberPortadaDePlaylist(img.nombre), Modifier.fillMaxSize())
        }
    }
}

/**
 * La imagen como mapa de bits (para la luz del fondo y la etiqueta del disco). Las portadas que Foster dibuja no son
 * imagen: ahí va la portada de su primera canción.
 */
@Composable
internal fun rememberBitmapArriba(img: ImagenArriba?, playlist: Playlist, orden: List<Song>, lado: Dp): ImageBitmap? = when (img) {
    null -> null
    ImagenArriba.Portada -> {
        val elegida = playlist.portadaElegida
        val propia = rememberPortadaDePlaylist((elegida as? PortadaElegida.Imagen)?.nombre)
        val cancion = (elegida as? PortadaElegida.DeCancion)?.let { c -> orden.firstOrNull { it.id == c.id } } ?: orden.firstOrNull()
        val art = rememberArtwork(cancion?.uri?.takeIf { propia == null }, lado)
        propia ?: art
    }
    is ImagenArriba.DeCancion -> rememberArtwork(img.song.uri, lado)
    is ImagenArriba.Foto -> rememberPortadaDePlaylist(img.nombre)
}

/**
 * "A sangre": la imagen de orilla a orilla, detrás de la barra de arriba, que se funde con el carbón abajo. Al cambiar
 * de imagen se funde poco a poco con la nueva; si [mueve], además se acerca y se corre lento (para que no se vea
 * pegada). [contenido] va encima (el nombre y los datos, abajo a la izquierda).
 */
@Composable
internal fun ArribaSangre(
    imagen: ImagenArriba,
    mueve: Boolean,
    playlist: Playlist,
    orden: List<Song>,
    /** Con tus fotos pasando: cuál va y cuántas son (los puntitos). */
    puntos: Pair<Int, Int>?,
    contenido: @Composable BoxScope.() -> Unit,
) {
    val e = Onix.inicio
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val ancho = maxWidth
        val alto = (ancho * 1.08f).coerceAtMost(440.dp)
        Box(Modifier.fillMaxWidth().height(alto).clipToBounds()) {
            val vaivenEstado = if (mueve) rememberInfiniteTransition(label = "sangre").animateFloat(
                0f, 1f, infiniteRepeatable(tween(18_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "vaiven",
            ) else null
            Crossfade(imagen, animationSpec = tween(1600), label = "sangreImagen") { img ->
                PintarImagenArriba(
                    img, playlist, orden, ancho,
                    Modifier.fillMaxSize().graphicsLayer {
                        val t = vaivenEstado?.value ?: 0f
                        scaleX = 1.02f + .1f * t
                        scaleY = scaleX
                        translationX = -.02f * size.width * t
                        translationY = -.02f * size.height * t
                    },
                )
            }
            // Sombra arriba (que la barra se lea) y fundido abajo hacia el carbón.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = .35f), .22f to Color.Transparent, .5f to Color.Transparent,
                        .82f to e.fondo.copy(alpha = .7f), 1f to e.fondo,
                    ),
                ),
            )
            if (puntos != null && puntos.second > 1) {
                Row(
                    Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 64.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(puntos.second) { k ->
                        val esta = k == puntos.first
                        val ancho by animateDpAsState(if (esta) 16.dp else 6.dp, tween(400), label = "punto")
                        Box(Modifier.height(6.dp).width(ancho).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = if (esta) 1f else .4f)))
                    }
                }
            }
            contenido()
        }
    }
}

/** Una sola imagen al centro (la portada o lo que suena). */
@Composable
internal fun ArribaPortadaSola(imagen: ImagenArriba, playlist: Playlist, orden: List<Song>, onTocar: () -> Unit) {
    val forma = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
        Crossfade(imagen, animationSpec = tween(700), label = "portadaSola") { img ->
            PintarImagenArriba(img, playlist, orden, 232.dp,
                Modifier.size(232.dp).shadow(24.dp, forma).clip(forma).clickableSinOnda(onTocar))
        }
    }
}

/** Hasta cinco imágenes abiertas como cartas en la mano; la de en medio, enfrente. */
@Composable
internal fun ArribaAbanico(imagenes: List<ImagenArriba>, playlist: Playlist, orden: List<Song>, onTocarCentro: () -> Unit) {
    val forma = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().height(248.dp)) {
        val mitad = imagenes.size / 2
        imagenes.forEachIndexed { j, img ->
            val k = j - mitad
            key(k) {
                Box(
                    Modifier.align(Alignment.TopCenter).padding(top = 16.dp).size(176.dp).zIndex(3f - abs(k))
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(.5f, 1.2f)
                            rotationZ = k * 12f
                            translationY = abs(k) * 6.dp.toPx()
                            shadowElevation = 12.dp.toPx()
                            shape = forma
                            clip = true
                        }
                        .clickableSinOnda { if (k == 0) onTocarCentro() },
                ) {
                    Crossfade(img, animationSpec = tween(500), label = "carta") { c ->
                        PintarImagenArriba(c, playlist, orden, 176.dp, Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

/** Un vinilo con la imagen en la etiqueta; gira mientras suena esta playlist (como el del Inicio). */
@Composable
internal fun ArribaDisco(imagen: ImagenArriba, girando: Boolean, playlist: Playlist, orden: List<Song>, onTocar: () -> Unit) {
    val etiqueta = rememberBitmapArriba(imagen, playlist, orden, 128.dp)
    val angulo = remember { Animatable(0f) }
    LaunchedEffect(girando) {
        if (girando) while (true) angulo.animateTo(angulo.value + 360f, tween(8000, easing = LinearEasing))
    }
    Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.clickableSinOnda(onTocar)) { Disco(etiqueta, lacre = false, lado = 232.dp) { angulo.value } }
    }
}

/** Lo que dice cada opción de "Qué se ve", según el estilo de arriba. */
internal fun explicacionQueSeVe(arriba: ArribaPlaylist, que: QueSeVe?): String = when (que) {
    QueSeVe.SUENA -> when (arriba) {
        ArribaPlaylist.PASILLO -> "Las cartas son la cola: al cambiar de canción, el pasillo se recorre solo."
        ArribaPlaylist.ABANICO -> "La de enfrente es la que suena; detrás, las que siguen."
        ArribaPlaylist.DISCO -> "La etiqueta del disco es la canción que suena."
        else -> "La portada de la canción que suena; cambia con cada una."
    }
    QueSeVe.FOTOS -> when (arriba) {
        ArribaPlaylist.SANGRE -> "Tus fotos se van fundiendo una con otra solas, aunque no cambie la canción."
        ArribaPlaylist.ABANICO -> "Tus fotos abiertas en abanico, quietas."
        else -> "Tus fotos se quedan quietas aunque cambie la canción; tú las pasas con el dedo."
    }
    QueSeVe.PORTADA -> if (arriba == ArribaPlaylist.DISCO) "La etiqueta es la portada de la playlist." else "La portada de la playlist, siempre."
    QueSeVe.QUIETA -> "Siempre la portada de la playlist, sin moverse."
    QueSeVe.CON_CADA -> "Al cambiar de canción, la foto se funde poco a poco con la nueva y se mueve lento."
    null -> "Sin imágenes: el nombre grande y la lista empieza luego luego."
}

/**
 * "Por dentro" en el editor de la playlist: el estilo de arriba, qué se ve en él (con tus fotos), cómo van las
 * canciones y el fondo. [fondo] es el que se ve hoy (sin elegir, depende de si tiene tono).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeccionPorDentro(
    dentro: DentroPlaylist,
    fondo: FondoPlaylist,
    onCambiar: (DentroPlaylist) -> Unit,
    onAgregarFoto: () -> Unit,
    onQuitarFoto: (String) -> Unit,
) {
    val o = Onix.hoja
    val e = Onix.inicio
    val arriba = dentro.arribaE
    // Aquí sí se ve "Tus fotos" elegido aunque aún no haya fotos (en la playlist, sin fotos se ve lo de siempre).
    val que = QueSeVe.entries.firstOrNull { it.clave == dentro.que }?.takeIf { it in arriba.opciones } ?: arriba.porDefecto

    EtiquetaEditor("Por dentro")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ArribaPlaylist.entries.forEach { a ->
            val si = a == arriba
            Column(
                Modifier.width(80.dp).clickableSinOnda { onCambiar(dentro.copy(arriba = a.clave, que = null)) }
                    .semantics { contentDescription = "Arriba: ${a.nombre}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val forma = RoundedCornerShape(10.dp)
                Box(
                    Modifier.fillMaxWidth().height(56.dp).clip(forma).background(e.tarjeta)
                        .border(if (si) 2.dp else 1.dp, if (si) e.texto else e.linea, forma),
                ) { MiniArriba(a, Modifier.fillMaxSize()) }
                Spacer(Modifier.height(6.dp))
                OnixText(a.nombre, size = o.text(11), color = if (si) e.texto else e.tenue,
                    weight = if (si) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, numerosFijos = false)
            }
        }
    }
    if (arriba.opciones.isNotEmpty()) {
        SubtituloEditor("Qué se ve arriba")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            arriba.opciones.forEach { q -> PildoraEditor(q.nombre, q == que) { onCambiar(dentro.copy(que = q.clave)) } }
        }
    }
    Spacer(Modifier.height(8.dp))
    OnixText(explicacionQueSeVe(arriba, que), size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3,
        modifier = Modifier.fillMaxWidth())
    if (que == QueSeVe.FOTOS) {
        SubtituloEditor("Tus fotos · ${dentro.fotos.size} de ${DentroPlaylist.MAX_FOTOS}")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dentro.fotos.forEach { nombre ->
                key(nombre) {
                    Box(Modifier.size(56.dp)) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(e.linea)) {
                            ImagenSuave(rememberPortadaDePlaylist(nombre), Modifier.fillMaxSize())
                        }
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(24.dp).clip(CircleShape)
                                .background(Color.Black).clickableSinOnda { onQuitarFoto(nombre) }
                                .semantics { contentDescription = "Quitar foto" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
            }
            if (dentro.fotos.size < DentroPlaylist.MAX_FOTOS) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, e.tenue, RoundedCornerShape(8.dp))
                        .clickableSinOnda(onAgregarFoto).semantics { contentDescription = "Agregar foto" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Add, null, tint = e.tenue, modifier = Modifier.size(24.dp)) }
            }
        }
        if (dentro.fotos.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            OnixText("Elige hasta ${DentroPlaylist.MAX_FOTOS} de tu galería. Mientras no haya ninguna, se ve lo de siempre.",
                size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
        }
        if (arriba == ArribaPlaylist.SANGRE) {
            SubtituloEditor("Cambian cada")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DentroPlaylist.CADA.forEach { s -> PildoraEditor("$s s", dentro.cada == s) { onCambiar(dentro.copy(cada = s)) } }
            }
        }
    }
    SubtituloEditor("Las canciones")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ListaPlaylist.entries.forEach { l -> PildoraEditor(l.nombre, l == dentro.listaE) { onCambiar(dentro.copy(lista = l.clave)) } }
    }
    SubtituloEditor("Fondo")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FondoPlaylist.entries.forEach { f -> PildoraEditor(f.nombre, f == fondo) { onCambiar(dentro.copy(fondo = f.clave)) } }
    }
    Spacer(Modifier.height(8.dp))
    OnixText(
        when (fondo) {
            FondoPlaylist.LUZ -> "Lo de arriba, muy desenfocado, detrás de la playlist."
            FondoPlaylist.TONO -> "Una luz del tono de la playlist (el que elegiste o, en automático, el de su portada)."
            FondoPlaylist.LISO -> "Solo el carbón, sin luz."
        },
        size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SubtituloEditor(texto: String) {
    Spacer(Modifier.height(16.dp))
    OnixText(texto, size = Onix.hoja.text(12), color = Onix.inicio.tenue, weight = FontWeight.SemiBold,
        align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun PildoraEditor(texto: String, si: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(if (si) e.texto else e.tarjeta)
            .clickableSinOnda(onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { OnixText(texto, size = Onix.hoja.text(13), color = if (si) e.fondo else e.tenue, weight = FontWeight.SemiBold, maxLines = 1, numerosFijos = false) }
}

/** Dibujito de cada estilo de arriba para el editor (formas, no imágenes: se entienden sin cargar nada). */
@Composable
private fun MiniArriba(a: ArribaPlaylist, modifier: Modifier) {
    val e = Onix.inicio
    val claro = e.tenue.copy(alpha = .6f)
    val medio = e.tenue.copy(alpha = .3f)
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = CornerRadius(3.dp.toPx())
        fun cuadro(centro: Offset, w: Float, h: Float, color: Color) =
            drawRoundRect(color, Offset(centro.x - w / 2, centro.y - h / 2), Size(w, h), r)
        when (a) {
            ArribaPlaylist.PASILLO -> {
                cuadro(Offset(c.x - 20.dp.toPx(), c.y), 14.dp.toPx(), 20.dp.toPx(), medio)
                cuadro(Offset(c.x + 20.dp.toPx(), c.y), 14.dp.toPx(), 20.dp.toPx(), medio)
                cuadro(c, 26.dp.toPx(), 26.dp.toPx(), claro)
            }
            ArribaPlaylist.SANGRE -> {
                drawRect(Brush.verticalGradient(listOf(claro, medio, e.tarjeta)))
                drawRoundRect(e.texto, Offset(8.dp.toPx(), size.height - 12.dp.toPx()), Size(28.dp.toPx(), 4.dp.toPx()), r)
            }
            ArribaPlaylist.PORTADA -> cuadro(c, 30.dp.toPx(), 30.dp.toPx(), claro)
            ArribaPlaylist.ABANICO -> for (k in -2..2) {
                rotate(k * 14f, Offset(c.x, c.y + 28.dp.toPx())) {
                    cuadro(Offset(c.x, c.y - 2.dp.toPx()), 18.dp.toPx(), 18.dp.toPx(), if (k == 0) claro else medio)
                }
            }
            ArribaPlaylist.DISCO -> {
                drawCircle(medio, 22.dp.toPx(), c)
                listOf(18, 14).forEach { drawCircle(e.tarjeta, it.dp.toPx(), c, style = Stroke(1.dp.toPx())) }
                drawCircle(claro, 8.dp.toPx(), c)
            }
            ArribaPlaylist.MINIMA -> {
                drawRoundRect(claro, Offset(8.dp.toPx(), 12.dp.toPx()), Size(16.dp.toPx(), 3.dp.toPx()), r)
                drawRoundRect(e.texto, Offset(8.dp.toPx(), 21.dp.toPx()), Size(44.dp.toPx(), 6.dp.toPx()), r)
                drawRoundRect(e.texto, Offset(8.dp.toPx(), 31.dp.toPx()), Size(30.dp.toPx(), 6.dp.toPx()), r)
            }
        }
    }
}
