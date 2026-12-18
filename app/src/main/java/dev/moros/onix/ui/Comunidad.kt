package dev.moros.onix.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.ListaYt
import dev.moros.onix.data.ListasYt
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix

/**
 * "De la comunidad" (como YouTube Music): tarjetas grandes que se deslizan a los lados, cada una con el collage de
 * la playlist, su nombre, autor · vistas · canciones, play y sus primeras 3 canciones. El fondo es un tono apagado
 * sacado de la portada (nunca rojo).
 */
@Composable
fun CarruselComunidad(
    listas: List<ListaYt>,
    onAbrir: (ListaYt) -> Unit,
    /** Reproducir la playlist desde la canción [desde] (sin descargar). */
    onTocar: (ListaYt, Int) -> Unit,
    onMenu: (Recomendacion) -> Unit,
) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(listas, key = { "c-" + it.id }) { l -> TarjetaComunidad(l, onAbrir, onTocar, onMenu) }
    }
}

@Composable
private fun TarjetaComunidad(
    l: ListaYt,
    onAbrir: (ListaYt) -> Unit,
    onTocar: (ListaYt, Int) -> Unit,
    onMenu: (Recomendacion) -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(16.dp)
    val portadas = l.canciones.mapNotNull { it.portada }.distinct().take(4)
    val imagenes = (0 until 4).map { i -> rememberImagenRemota(portadas.getOrNull(i) ?: if (i == 0) l.portada else null) }
    val base = imagenes[0]
    // El color promedio se saca fuera de la pantalla y se recuerda (antes trababa al deslizar el carrusel).
    val oscuro = o.source.dark
    val inicialTono = remember(base, oscuro) { base?.let { tonosCalculados[System.identityHashCode(it) to oscuro] } }
    val tonoCalculado by androidx.compose.runtime.produceState(inicialTono, base, oscuro) {
        value = inicialTono
        if (inicialTono == null && base != null) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { tonoApagado(base, oscuro) }
                .also { if (tonosCalculados.size > 256) tonosCalculados.clear(); tonosCalculados[System.identityHashCode(base) to oscuro] = it }
        }
    }
    val tono = tonoCalculado ?: p.surface
    val fondo by animateColorAsState(tono, tween(400), label = "tono")

    Column(
        Modifier
            .width(312.dp)
            .clip(forma)
            .background(fondo)
            .border(1.dp, p.border, forma)
            .tocableHundido({ onAbrir(l) }, hundir = 0.97f)
            .padding(16.dp),
    ) {
        // Collage de 4 (o la portada de la lista si no hay canciones leídas todavía).
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val fc = RoundedCornerShape(o.coverRadius)
            Box(Modifier.size(176.dp).clip(fc).background(p.background.copy(alpha = 0.4f))) {
                if (portadas.size >= 4) {
                    Column {
                        for (fila in 0..1) Row {
                            for (col in 0..1) ImagenSuave(imagenes[fila * 2 + col], Modifier.size(88.dp))
                        }
                    }
                } else {
                    ImagenSuave(base, Modifier.fillMaxSize())
                }
                if (ListasYt.abriendo == l.id) {
                    Box(Modifier.align(Alignment.Center).size(48.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFDEDEDE), strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                OnixText(l.titulo, size = o.text(20), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                // Las que de verdad suenan aquí (se leen hasta 50), no el total que tiene en YouTube.
                val cuantas = l.canciones.size.takeIf { it > 0 } ?: l.total
                val linea = listOfNotNull(
                    l.autor.takeIf { it.isNotBlank() },
                    l.vistas?.let { "${cifra(it)} de vistas" },
                    cuantas?.let { "$it canciones" },
                ).joinToString(" · ")
                OnixText(linea, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(12.dp))
            // Play sobrio (el rojo es solo del play/pausa del reproductor).
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(p.textPrimary.copy(alpha = 0.12f))
                    .tocableHundido({ onTocar(l, 0) }, hundir = 0.9f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, "Reproducir", tint = p.textPrimary, modifier = Modifier.size(28.dp))
            }
        }
        // Sus primeras 3 canciones (alto fijo: las tarjetas no brincan mientras se leen).
        Spacer(Modifier.height(8.dp))
        Column(Modifier.height(168.dp)) {
            l.canciones.take(3).forEachIndexed { i, c ->
                FilaComunidad(c, onTocar = { onTocar(l, i) }, onMenu = { onMenu(c) })
            }
            if (l.canciones.isEmpty()) repeat(3) {
                Row(Modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Silueta(Modifier.size(40.dp), RoundedCornerShape(4.dp))
                    Spacer(Modifier.width(12.dp))
                    Silueta(Modifier.size(160.dp, 12.dp))
                }
            }
        }
    }
}

@Composable
private fun FilaComunidad(c: Recomendacion, onTocar: () -> Unit, onMenu: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(Modifier.fillMaxWidth().height(56.dp).toqueSinOnda(onTocar, onMenu), verticalAlignment = Alignment.CenterVertically) {
        val img = rememberImagenRemota(c.portada)
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(4.dp)).background(p.surface)) { ImagenSuave(img, Modifier.fillMaxSize()) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(c.titulo, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
            if (c.artista.isNotBlank()) {
                OnixText(c.artista, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
            }
        }
        Box(Modifier.size(40.dp).clickableSinOnda(onMenu), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MoreVert, "Opciones", tint = p.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

/** 1.1 M, 25 mil, 830. */
private fun cifra(n: Long): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1f", n / 1_000_000.0).removeSuffix(".0") + " M"
    n >= 1_000 -> "${n / 1_000} mil"
    else -> n.toString()
}

/**
 * Un tono oscuro y apagado sacado de la portada (como YouTube Music), para el fondo de la tarjeta. Los rojos se
 * vuelven gris: el rojo de Foster es solo para play/pausa, corazón y progreso. En temas claros, un tono muy claro.
 */
/** Tonos ya sacados por portada (la portada en memoria es la misma instancia mientras no se tire de la caché). */
// Por identidad de la imagen (sin guardar la imagen: así no se queda en memoria cuando la caché la suelta).
private val tonosCalculados = java.util.concurrent.ConcurrentHashMap<Pair<Int, Boolean>, Color>()

private fun tonoApagado(img: ImageBitmap, oscuro: Boolean): Color {
    val promedio = runCatching {
        val bm = img.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
        Bitmap.createScaledBitmap(bm, 1, 1, true).getPixel(0, 0)
    }.getOrNull() ?: return if (oscuro) Color(0xFF1A1A1A) else Color(0xFFEDEDED)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(promedio, hsv)
    val rojo = hsv[0] < 25f || hsv[0] > 330f
    hsv[1] = if (rojo) 0.06f else (hsv[1] * 0.5f).coerceAtMost(0.3f)
    hsv[2] = if (oscuro) 0.15f else 0.93f
    return Color(android.graphics.Color.HSVToColor(hsv))
}
