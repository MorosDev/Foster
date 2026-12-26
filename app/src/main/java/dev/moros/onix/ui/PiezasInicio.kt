package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import dev.moros.onix.data.ArtistaRecomendado
import dev.moros.onix.data.FotosDeArtista
import dev.moros.onix.data.rememberImagenRemota
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Onix

// Piezas que usan el Inicio y Explorar (salieron del Inicio viejo, ya retirado).

/** La foto de su canal de YouTube; null mientras llega o si no tiene. */
@Composable
internal fun rememberFotoDeArtista(a: ArtistaRecomendado): androidx.compose.ui.graphics.ImageBitmap? {
    val context = LocalContext.current
    val inicial = remember(a.canal) { a.canal?.let { FotosDeArtista.enMemoria(it)?.ifEmpty { null } } }
    val url by produceState(inicial, a.canal) {
        value = inicial
        if (inicial == null) a.canal?.let { value = FotosDeArtista.foto(context, it) }
    }
    return rememberImagenRemota(url)
}

/** Un artista recomendado: su foto (la del canal de YouTube) o su inicial, y su nombre. */
@Composable
internal fun CirculoArtista(a: ArtistaRecomendado, conQue: Boolean = true, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val foto = rememberFotoDeArtista(a)
    Column(Modifier.width(104.dp).tocableHundido(onClick, hundir = 0.95f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(104.dp).clip(CircleShape).background(p.surface), contentAlignment = Alignment.Center) {
            // Mientras llega la foto: la inicial (si nunca llega, se queda la inicial).
            if (foto == null) OnixText(dev.moros.onix.data.inicial(a.nombre), size = o.text(32), color = p.textSecondary, weight = FontWeight.Medium)
            ImagenSuave(foto, Modifier.fillMaxSize(), a.nombre)
        }
        Spacer(Modifier.height(8.dp))
        OnixText(a.nombre, size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, modifier = Modifier.fillMaxWidth())
        if (!conQue) return@Column
        Spacer(Modifier.height(2.dp))
        OnixText("Artista", size = o.text(12), color = p.textSecondary, modifier = Modifier.fillMaxWidth())
    }
}

/** Tarjeta para cuando todavía no hay nada: dice qué hacer y lleva ahí. */
@Composable
internal fun TarjetaGuia(titulo: String, texto: String, boton: String, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.cardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .border(1.dp, p.border, forma)
            .background(p.surface, forma)
            .padding(16.dp),
    ) {
        OnixText(titulo, size = o.text(17), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        OnixText(texto, size = o.text(14), color = p.textSecondary, align = TextAlign.Start, maxLines = 4, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        androidx.compose.foundation.layout.Box(
            Modifier
                .border(1.dp, p.borderStrong, RoundedCornerShape(o.cardRadius))
                .clickableSinOnda(onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            OnixText(boton, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium)
        }
    }
}
