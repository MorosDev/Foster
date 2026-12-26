package dev.moros.onix.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix

/** Elegir cómo compartir: normal (se ve qué canción es), oculta (se revela al escucharla) o unos versos de su letra. [onVersos] null = no tiene. */
@Composable
fun CompartirSheet(song: Song, admiteOculta: Boolean, onElegir: (oculta: Boolean) -> Unit, onDismiss: () -> Unit, onVersos: (() -> Unit)? = null) {
    val o = Onix.hoja
    val p = o.palette
    OnixSheet(onDismiss) {
        TituloSeccion("COMPARTIR «${song.title.uppercase()}»")
        OpcionMenu(Icons.Outlined.Share, "Compartir", { onElegir(false) })
        OnixText(
            "Un link de Foster con el título y el artista a la vista.",
            size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 2,
            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
        )
        if (admiteOculta) {
            OpcionMenu(Icons.Outlined.VisibilityOff, "Compartir oculta", { onElegir(true) })
            OnixText(
                "No dice qué canción es: ni el mensaje, ni el link, ni la tarjeta. Se revela cuando la escuchan.",
                size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 3,
                modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
            )
        }
        if (onVersos != null) {
            OpcionMenu(IconosRepro.letra, "Compartir versos", onVersos)
            OnixText(
                "Los que escojas de su letra, como imagen o como video con su pedazo de canción.",
                size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 3,
                modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
            )
        }
    }
}

/**
 * La canción que alguien te mandó con un link de Foster: portada, título y artista, y qué hacer con ella
 * (escuchar, guardar en una playlist, descargar). Si ya la tienes, "Escuchar" toca tu archivo y no hay ⬇.
 * [oculta]: portada velada, sin título, y solo el botón del ojo; al tocarlo suena y se destapa aquí mismo.
 */
@Composable
fun CancionCompartidaSheet(
    rec: Recomendacion,
    oculta: Boolean,
    cargando: Boolean,
    laTienes: Boolean,
    descargando: Boolean,
    onEscuchar: () -> Unit,
    onGuardar: () -> Unit,
    onDescargar: () -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.hoja
    val p = o.palette
    val forma = RoundedCornerShape(o.coverRadius + 2.dp)
    val portada = rememberImagenRemota(rec.portada, grande = true)
    // El velo se levanta despacio (la portada aparece y crece un poquito, como si se acercara).
    val velo by animateFloatAsState(if (oculta) 1f else 0f, tween(1100), label = "velo")
    OnixSheet(onDismiss = onDismiss) {
        TituloSeccion(if (oculta) "TE DEJARON UNA CANCIÓN" else "COMPARTIDA CONTIGO")
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth(0.72f).aspectRatio(1f).clip(forma).background(p.background).border(1.dp, p.border, forma),
                contentAlignment = Alignment.Center,
            ) {
                ImagenSuave(
                    portada,
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = 1f - velo
                        val e = 1f + 0.06f * velo
                        scaleX = e; scaleY = e
                    },
                    rec.titulo,
                )
                if (velo > 0f) Velo(Modifier.fillMaxSize().graphicsLayer { alpha = velo })
                if (oculta) {
                    OjoPlay(
                        Modifier.fillMaxWidth(0.46f).aspectRatio(1.5f)
                            .then(if (cargando) Modifier else Modifier.tocableHundido(onEscuchar, 0.9f)),
                        trazo = p.textSecondary,
                        play = p.accent,
                        esperando = cargando,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            AnimatedContent(
                oculta,
                transitionSpec = { fadeIn(tween(600, delayMillis = 300)) togetherWith fadeOut(tween(200)) },
                label = "revelar",
            ) { escondida ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (escondida) {
                        OnixText("Una canción oculta", size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        OnixText(
                            if (cargando) "Despertándola…" else "Solo se revela al escucharla",
                            size = o.text(14), color = p.textSecondary, modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        OnixText(rec.titulo, size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.fillMaxWidth())
                        if (rec.artista.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            OnixText(rec.artista, size = o.text(14), color = p.textSecondary, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            AnimatedVisibility(!oculta, enter = fadeIn(tween(500, delayMillis = 500)) + expandVertically(tween(400, delayMillis = 300))) {
                Column {
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        AccionCompartida(Icons.Filled.PlayArrow, "Escuchar", Modifier.weight(1f), onEscuchar)
                        AccionCompartida(Icons.AutoMirrored.Outlined.PlaylistAdd, "Guardar", Modifier.weight(1f), onGuardar)
                        when {
                            laTienes -> AccionCompartida(Icons.Outlined.DownloadDone, "Ya la tienes", Modifier.weight(1f), null)
                            descargando -> AccionCompartida(Icons.Outlined.Download, "Descargando…", Modifier.weight(1f), null)
                            else -> AccionCompartida(Icons.Outlined.Download, "Descargar", Modifier.weight(1f), onDescargar)
                        }
                    }
                }
            }
            Spacer(Modifier.height(if (oculta) 24.dp else 8.dp))
        }
    }
}

/** Lo que tapa la portada de una oculta: negro con un vino muy tenue al centro y surcos de disco apenas visibles. */
@Composable
private fun Velo(modifier: Modifier) {
    val mueve by cicloInfinito(0f, 1f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), "mueve")
    Canvas(modifier) {
        drawRect(Color(0xFF050505))
        val centro = Offset(size.width * (0.45f + 0.1f * mueve), size.height * (0.5f - 0.06f * mueve))
        drawRect(Brush.radialGradient(listOf(Color(0xFF1A0D10), Color.Transparent), centro, size.minDimension * 0.7f))
        val c = Offset(size.width / 2, size.height / 2)
        var r = size.minDimension * 0.08f
        while (r < size.minDimension * 0.62f) {
            drawCircle(Color.White.copy(alpha = 0.022f), r, c, style = Stroke(1f))
            r += 7.dp.toPx()
        }
    }
}

/** El botón de las ocultas: un ojo (gris) con el play (rojo) en medio. Late despacio; si aún carga, más tenue. */
@Composable
fun OjoPlay(modifier: Modifier, trazo: Color, play: Color, esperando: Boolean = false) {
    val pulso by cicloInfinito(0.72f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Reverse), "pulso", quieto = 1f)
    Canvas(modifier.graphicsLayer { alpha = if (esperando) 0.35f + 0.25f * pulso else pulso }) {
        // Mismas proporciones que el ojo de la página (viewBox 120×80).
        val sx = size.width / 120f
        val sy = size.height / 80f
        val ojo = Path().apply {
            moveTo(4 * sx, 40 * sy)
            cubicTo(30 * sx, 6 * sy, 90 * sx, 6 * sy, 116 * sx, 40 * sy)
            cubicTo(90 * sx, 74 * sy, 30 * sx, 74 * sy, 4 * sx, 40 * sy)
            close()
        }
        drawPath(ojo, trazo, style = Stroke(width = 2.5f * sx, join = StrokeJoin.Round))
        val triangulo = Path().apply {
            moveTo(50 * sx, 26 * sy)
            lineTo(76 * sx, 40 * sy)
            lineTo(50 * sx, 54 * sy)
            close()
        }
        drawPath(triangulo, play, style = Fill)
        drawPath(triangulo, play, style = Stroke(width = 3f * sx, join = StrokeJoin.Round))
    }
}

/** Un botón cuadrado con ícono y texto debajo (sobrio, sin rojo). Sin acción = apagado. */
@Composable
private fun AccionCompartida(icono: ImageVector, texto: String, modifier: Modifier, onClick: (() -> Unit)?) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.cardRadius)
    val color = if (onClick != null) p.textPrimary else p.textSecondary
    Column(
        modifier
            .border(1.dp, p.border, forma)
            .then(if (onClick != null) Modifier.tocableHundido(onClick, 0.95f) else Modifier)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icono, null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(8.dp))
        OnixText(texto, size = o.text(13), color = color, weight = FontWeight.Medium, modifier = Modifier.width(96.dp))
    }
}

/**
 * Cuando no salió el link para compartir (no es urgente: sin rojo ni tarjeta). Dice por qué en palabras de todos,
 * [onReintentar] solo si puede servir y [onSoloNombre] (manda el texto sin link) para que nunca te quedes sin mandarla;
 * en las ocultas no se ofrece, porque destaparía lo que se quería esconder.
 */
@Composable
fun NoSalioElLink(titulo: String, porque: String, onReintentar: (() -> Unit)?, onSoloNombre: (() -> Unit)?, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    OnixSheet(onDismiss) {
        TituloSeccion("NO SALIÓ EL LINK")
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            OnixText(titulo, size = o.text(16), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            OnixText(porque, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 4, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        onReintentar?.let { OpcionMenu(Icons.Outlined.Refresh, "Reintentar", it) }
        onSoloNombre?.let {
            OpcionMenu(Icons.Outlined.Share, "Compartir solo el nombre", it)
            OnixText(
                "Sin link: quien lo reciba la busca por su cuenta.",
                size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 2,
                modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
            )
        }
    }
}

/** Elegir cómo compartir una playlist: normal o oculta (sus canciones se revelan al escucharla). */
@Composable
fun CompartirPlaylistSheet(nombre: String, cuantas: Int, onElegir: (oculta: Boolean) -> Unit, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    OnixSheet(onDismiss) {
        TituloSeccion("COMPARTIR «${nombre.uppercase()}»")
        OpcionMenu(Icons.Outlined.Share, "Compartir playlist", { onElegir(false) })
        OnixText(
            "Un link de Foster con sus $cuantas canciones a la vista. Las tuyas se buscan en internet para que suenen en otro celular.",
            size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 3,
            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
        )
        OpcionMenu(Icons.Outlined.VisibilityOff, "Compartir oculta", { onElegir(true) })
        OnixText(
            "No dice qué trae: ni el mensaje, ni el link, ni la tarjeta. Se revela cuando la escuchan.",
            size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 3,
            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 8.dp, bottom = 8.dp),
        )
    }
}

/**
 * La playlist que alguien te mandó: collage de sus 4 primeras, nombre, cuántas y sus canciones; Escuchar · Guardar en tu
 * biblioteca · Descargar todo. [oculta]: collage velado y canciones ocultas; el botón del ojo la reproduce y la destapa.
 * [tuyas] = las que ya tienes (suenan de tu archivo).
 */
@Composable
fun PlaylistCompartidaSheet(
    lista: dev.moros.onix.data.Compartir.PlaylistCompartida,
    oculta: Boolean,
    tuyas: Int,
    guardada: Boolean,
    descargando: Boolean,
    onEscuchar: () -> Unit,
    onGuardar: () -> Unit,
    onDescargar: () -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.hoja
    val p = o.palette
    val forma = RoundedCornerShape(o.coverRadius + 2.dp)
    val velo by animateFloatAsState(if (oculta) 1f else 0f, tween(1100), label = "velo")
    OnixSheet(onDismiss = onDismiss) {
        TituloSeccion(if (oculta) "TE DEJARON UNA PLAYLIST" else "PLAYLIST COMPARTIDA CONTIGO")
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(0.6f).aspectRatio(1f).clip(forma).background(p.background).border(1.dp, p.border, forma), contentAlignment = Alignment.Center) {
                Column(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - velo }) {
                    for (fila in 0 until 2) Row(Modifier.weight(1f)) {
                        for (col in 0 until 2) {
                            val c = lista.canciones.getOrNull(fila * 2 + col)
                            Box(Modifier.weight(1f).fillMaxSize().background(p.surface)) {
                                ImagenSuave(rememberImagenRemota(c?.portada), Modifier.fillMaxSize(), c?.titulo)
                            }
                        }
                    }
                }
                if (velo > 0f) Velo(Modifier.fillMaxSize().graphicsLayer { alpha = velo })
                if (oculta) OjoPlay(Modifier.fillMaxWidth(0.46f).aspectRatio(1.5f).tocableHundido(onEscuchar, 0.9f), trazo = p.textSecondary, play = p.accent)
            }
            Spacer(Modifier.height(16.dp))
            OnixText(if (oculta) "Una playlist oculta" else lista.nombre, size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            OnixText(
                "${lista.canciones.size} canciones" + if (!oculta && tuyas > 0) " · $tuyas ya las tienes" else if (oculta) " · se revelan al escucharla" else "",
                size = o.text(14), color = p.textSecondary, modifier = Modifier.fillMaxWidth(),
            )
            AnimatedVisibility(!oculta, enter = fadeIn(tween(500, delayMillis = 400)) + expandVertically(tween(400, delayMillis = 300))) {
                Column {
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        AccionCompartida(Icons.Filled.PlayArrow, "Escuchar", Modifier.weight(1f), onEscuchar)
                        AccionCompartida(Icons.AutoMirrored.Outlined.PlaylistAdd, if (guardada) "Guardada" else "Guardar", Modifier.weight(1f), if (guardada) null else onGuardar)
                        when {
                            tuyas >= lista.canciones.size -> AccionCompartida(Icons.Outlined.DownloadDone, "Ya las tienes", Modifier.weight(1f), null)
                            descargando -> AccionCompartida(Icons.Outlined.Download, "Descargando…", Modifier.weight(1f), null)
                            else -> AccionCompartida(Icons.Outlined.Download, "Descargar", Modifier.weight(1f), onDescargar)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    lista.canciones.take(6).forEach { c ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(p.surface)) {
                                ImagenSuave(rememberImagenRemota(c.portada), Modifier.fillMaxSize(), c.titulo)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                OnixText(c.titulo, size = o.text(14), color = p.textPrimary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                                OnixText(c.artista, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                    if (lista.canciones.size > 6) {
                        OnixText("y ${lista.canciones.size - 6} más", size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(if (oculta) 24.dp else 8.dp))
        }
    }
}
