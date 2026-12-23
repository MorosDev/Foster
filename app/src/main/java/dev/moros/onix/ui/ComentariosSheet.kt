package dev.moros.onix.ui

import dev.moros.onix.theme.inicio
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Comentario
import dev.moros.onix.data.Comentarios
import dev.moros.onix.data.HiloComentarios
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

/** 1234 → "1.2 mil", 1 200 000 → "1.2 M" (como lo dice YouTube en español). */
fun cuentaCorta(n: Int): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1f M", n / 1_000_000f).replace(".0 ", " ")
    n >= 10_000 -> "${n / 1000} mil"
    n >= 1000 -> String.format(java.util.Locale.US, "%.1f mil", n / 1000f).replace(".0 ", " ")
    else -> n.toString()
}

/**
 * Comentarios de YouTube de la canción (solo para leer). Salen del videoclip si la canción es la versión "de audio".
 * Al bajar se traen más; cada comentario con respuestas las abre debajo.
 */
@Composable
fun ComentariosSheet(song: Song, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var resultado by remember(song.id) { mutableStateOf(Comentarios.enMemoria(song)) }
    var intento by remember(song.id) { mutableIntStateOf(0) }
    var trayendoMas by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id, intento) {
        if (resultado == null || resultado == Comentarios.Resultado.Fallo) {
            resultado = null
            resultado = Comentarios.abrir(context, song)
        }
    }
    val hilo = (resultado as? Comentarios.Resultado.Listo)?.hilo
    val alto = (LocalConfiguration.current.screenHeightDp * 0.72f).dp

    OnixSheet(onDismiss) {
        // Cabecera: COMENTARIOS · cuántos, y de qué canción. ↗ abre el video en YouTube.
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(48.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val total = hilo?.total?.takeIf { it > 0 }
                TituloSeccion(if (total != null) "COMENTARIOS · ${cuentaCorta(total).uppercase()}" else "COMENTARIOS")
                OnixText(song.title, size = o.text(12), color = p.textSecondary, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
            }
            if (hilo != null) {
                ControlSlot(onClick = {
                    val ver = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=${hilo.videoId}"))
                    runCatching { context.startActivity(ver) }
                }) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Abrir en YouTube", tint = p.textSecondary, modifier = Modifier.size(20.dp))
                }
            } else {
                Spacer(Modifier.width(48.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(alto)) {
            when (val r = resultado) {
                null -> Column { repeat(5) { SiluetaComentario() } }
                is Comentarios.Resultado.Listo -> ListaComentarios(
                    hilo = r.hilo,
                    trayendoMas = trayendoMas,
                    onMas = {
                        if (!trayendoMas && r.hilo.siguiente != null) {
                            trayendoMas = true
                            alcance.launch {
                                Comentarios.mas(r.hilo)?.let { nuevo ->
                                    Comentarios.recordar(song, nuevo)
                                    resultado = Comentarios.Resultado.Listo(nuevo)
                                }
                                trayendoMas = false
                            }
                        }
                    },
                )
                Comentarios.Resultado.SinComentarios -> Aviso("Esta canción no tiene comentarios en YouTube.")
                Comentarios.Resultado.SinVideo -> Aviso("No encontré esta canción en YouTube.")
                Comentarios.Resultado.Fallo -> Aviso("YouTube no respondió.", "Reintentar") { intento++ }
            }
        }
    }
}

@Composable
private fun Aviso(texto: String, boton: String? = null, onBoton: () -> Unit = {}) {
    val o = Onix.current
    Column(Modifier.fillMaxSize().padding(bottom = 96.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText(texto, size = o.text(14), color = o.palette.textSecondary, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        if (boton != null) {
            Spacer(Modifier.height(16.dp))
            OnixText(
                boton, size = o.text(14), color = o.palette.textPrimary, weight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).border(1.dp, o.palette.borderStrong, RoundedCornerShape(20.dp))
                    .clickableSinOnda(onBoton).padding(horizontal = 24.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun ListaComentarios(hilo: HiloComentarios, trayendoMas: Boolean, onMas: () -> Unit) {
    val lista = rememberLazyListState()
    // Cerca del final se trae la siguiente tanda (sin botón).
    val cercaDelFinal by remember(hilo) {
        derivedStateOf { (lista.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= hilo.comentarios.size - 4 }
    }
    LaunchedEffect(cercaDelFinal, hilo.comentarios.size) { if (cercaDelFinal && hilo.siguiente != null) onMas() }
    LazyColumn(Modifier.fillMaxSize(), state = lista) {
        items(hilo.comentarios, key = { it.id }) { c -> FilaComentario(c, hilo.videoId) }
        if (hilo.siguiente != null || trayendoMas) item(key = "mas") { SiluetaComentario() }
        item(key = "pie") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun FilaComentario(c: Comentario, videoId: String, respuesta: Boolean = false) {
    val o = Onix.current
    val p = o.palette
    val alcance = rememberCoroutineScope()
    var expandido by remember(c.id) { mutableStateOf(false) }
    var cortado by remember(c.id) { mutableStateOf(false) }
    var abiertas by remember(c.id) { mutableStateOf(false) }
    var respuestas by remember(c.id) { mutableStateOf<List<Comentario>>(emptyList()) }
    var masRespuestas by remember(c.id) { mutableStateOf<Page?>(c.paginaRespuestas) }
    var cargando by remember(c.id) { mutableStateOf(false) }
    var fallo by remember(c.id) { mutableStateOf(false) }
    fun traerRespuestas() {
        val pagina = masRespuestas ?: return
        if (cargando) return
        cargando = true
        fallo = false
        alcance.launch {
            val r = Comentarios.respuestas(videoId, pagina)
            if (r == null) fallo = true else {
                val ya = respuestas.map { it.id }.toSet()
                respuestas = respuestas + r.first.filter { it.id !in ya }
                masRespuestas = r.second
            }
            cargando = false
        }
    }
    val foto = if (respuesta) 24.dp else 32.dp
    Row(Modifier.fillMaxWidth().padding(vertical = if (respuesta) 8.dp else 12.dp)) {
        FotoAutor(c, foto)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).animateContentSize(tween(220))) {
            if (c.fijado) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.PushPin, null, tint = p.textSecondary, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    OnixText("Fijado", size = o.text(11), color = p.textSecondary, align = TextAlign.Start)
                }
                Spacer(Modifier.height(2.dp))
            }
            // Autor (el dueño del canal va en una cápsula, como en YouTube) · cuándo
            Row(verticalAlignment = Alignment.CenterVertically) {
                val nombre: @Composable () -> Unit = {
                    OnixText(
                        c.autor, size = o.text(12), color = if (c.delCanal) p.textPrimary else p.textSecondary,
                        weight = FontWeight.Medium, align = TextAlign.Start,
                    )
                }
                Row(
                    Modifier.weight(1f, fill = false).then(
                        if (c.delCanal) Modifier.background(p.border, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp) else Modifier,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    nombre()
                    if (c.verificado) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.CheckCircle, "Verificado", tint = p.textSecondary, modifier = Modifier.size(12.dp))
                    }
                }
                if (c.cuando.isNotBlank()) OnixText("  ·  ${c.cuando}", size = o.text(12), color = p.textSecondary.copy(alpha = 0.7f), align = TextAlign.Start)
            }
            Spacer(Modifier.height(4.dp))
            // El texto: 5 líneas; si hay más, tocarlo lo abre completo.
            Text(
                c.texto,
                maxLines = if (expandido) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expandido) cortado = it.hasVisualOverflow },
                style = TextStyle(fontFamily = o.bodyFont, fontSize = o.text(14), color = p.textPrimary, lineHeight = o.text(20)),
                modifier = Modifier.fillMaxWidth().then(if (cortado || expandido) Modifier.clickableSinOnda { expandido = !expandido } else Modifier),
            )
            if (cortado && !expandido) {
                OnixText(
                    "Leer más", size = o.text(12), color = p.textSecondary, weight = FontWeight.Medium, align = TextAlign.Start,
                    modifier = Modifier.clickableSinOnda { expandido = true }.padding(vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.ThumbUp, null, tint = p.textSecondary, modifier = Modifier.size(14.dp))
                val likes = c.likesTexto.ifBlank { if (c.likes > 0) cuentaCorta(c.likes) else "" }
                if (likes.isNotBlank() && likes != "0") {
                    Spacer(Modifier.width(6.dp))
                    OnixText(likes, size = o.text(12), color = p.textSecondary, align = TextAlign.Start)
                }
                if (c.corazon) {
                    Spacer(Modifier.width(16.dp))
                    // El corazón del canal: único rojo de la hoja (es un corazón).
                    Icon(Icons.Filled.Favorite, "Le dio corazón el canal", tint = Onix.inicio.corazon, modifier = Modifier.size(14.dp))
                }
            }
            // Respuestas: se abren debajo, con su propia sangría.
            if (!respuesta && c.respuestas > 0 && c.paginaRespuestas != null) {
                Spacer(Modifier.height(4.dp))
                OnixText(
                    if (abiertas) "Ocultar respuestas" else if (c.respuestas == 1) "1 respuesta" else "${cuentaCorta(c.respuestas)} respuestas",
                    size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start,
                    modifier = Modifier.clickableSinOnda {
                        abiertas = !abiertas
                        if (abiertas && respuestas.isEmpty()) traerRespuestas()
                    }.padding(vertical = 6.dp),
                )
                AnimatedVisibility(abiertas, enter = fadeIn(tween(220)) + expandVertically(tween(220))) {
                    Column {
                        respuestas.forEach { r -> FilaComentario(r, videoId, respuesta = true) }
                        when {
                            cargando -> SiluetaComentario(respuesta = true)
                            fallo -> OnixText(
                                "No pude traerlas · Reintentar", size = o.text(12), color = p.textSecondary, align = TextAlign.Start,
                                modifier = Modifier.clickableSinOnda { traerRespuestas() }.padding(vertical = 6.dp),
                            )
                            masRespuestas != null && respuestas.isNotEmpty() -> OnixText(
                                "Más respuestas", size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start,
                                modifier = Modifier.clickableSinOnda { traerRespuestas() }.padding(vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FotoAutor(c: Comentario, lado: Dp) {
    val o = Onix.current
    val p = o.palette
    Box(Modifier.size(lado).clip(CircleShape).background(p.border), contentAlignment = Alignment.Center) {
        OnixText(dev.moros.onix.data.inicial(c.autor.removePrefix("@")), size = o.text(if (lado < 32.dp) 11 else 13), color = p.textSecondary)
        ImagenSuave(rememberImagenRemota(c.foto), Modifier.fillMaxSize(), c.autor)
    }
}

/** Lo que ocupa un comentario mientras llega. */
@Composable
private fun SiluetaComentario(respuesta: Boolean = false) {
    val lado = if (respuesta) 24.dp else 32.dp
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Silueta(Modifier.size(lado), CircleShape)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Silueta(Modifier.width(120.dp).height(12.dp))
            Spacer(Modifier.height(8.dp))
            Silueta(Modifier.fillMaxWidth().height(14.dp))
            Spacer(Modifier.height(6.dp))
            Silueta(Modifier.fillMaxWidth(0.6f).height(14.dp))
        }
    }
}
