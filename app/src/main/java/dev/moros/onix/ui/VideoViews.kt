package dev.moros.onix.ui

import android.view.TextureView
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import dev.moros.onix.theme.Onix
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.moros.onix.playback.OnixPlayer

/**
 * El selector "Canción | Video", fijo debajo de SONANDO. Con los colores del tema (sin rojo): borde fino, la marca del lado
 * elegido se desliza. Sin videoclip, "Video" queda tenue y no responde.
 */
@Composable
fun PildoraVideo(enVideo: Boolean, disponible: Boolean, onElegir: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val o = Onix.current
    val p = o.palette
    val ancho = 88.dp
    val marca by animateDpAsState(if (enVideo) ancho else 0.dp, tween(260), label = "marca")
    val cancion by animateFloatAsState(if (enVideo) 0f else 1f, tween(260), label = "cancion")
    val video by animateFloatAsState(if (disponible) 1f else 0.35f, tween(300), label = "video")
    val forma = RoundedCornerShape(16.dp)
    Box(
        modifier
            .width(ancho * 2)
            .height(32.dp)
            .clip(forma)
            .border(1.dp, p.border, forma),
    ) {
        Box(
            Modifier
                .offset(x = marca)
                .width(ancho)
                .fillMaxHeight()
                .padding(3.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(p.textPrimary.copy(alpha = 0.10f)),
        )
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            OnixText(
                "Canción", size = o.text(12), weight = FontWeight.Medium,
                color = androidx.compose.ui.graphics.lerp(p.textSecondary, p.textPrimary, cancion),
                modifier = Modifier.width(ancho).fillMaxHeight().clickableSinOnda { onElegir(false) }.wrapContentHeight(),
            )
            OnixText(
                "Video", size = o.text(12), weight = FontWeight.Medium,
                color = androidx.compose.ui.graphics.lerp(p.textSecondary, p.textPrimary, 1f - cancion).copy(alpha = video),
                modifier = Modifier.width(ancho).fillMaxHeight()
                    .then(if (disponible) Modifier.clickableSinOnda { onElegir(true) } else Modifier)
                    .wrapContentHeight(),
            )
        }
    }
}

/**
 * Donde se ve el video: un TextureView del tamaño del video (centrado, fondo negro). Mientras no se ve (lo quitas,
 * abres la letra, sales de la app) el reproductor deja de bajar la imagen y solo suena.
 */
@Composable
fun VistaVideo(player: OnixPlayer, modifier: Modifier = Modifier) {
    val (ancho, alto) = player.tamanoVideo.collectAsState().value
    val proporcion = if (ancho > 0 && alto > 0) ancho.toFloat() / alto else 16f / 9f
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val vigia = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) player.videoVisible(false)
            if (e == Lifecycle.Event.ON_START) player.videoVisible(true)
        }
        ciclo.addObserver(vigia)
        onDispose { ciclo.removeObserver(vigia) }
    }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also {
                    player.superficie(it)
                    player.videoVisible(true)
                }
            },
            onRelease = { vista ->
                player.superficie(null, vista)
                player.videoVisible(false)
            },
            modifier = Modifier.fillMaxWidth().aspectRatio(proporcion, matchHeightConstraintsFirst = proporcion < 1f),
        )
        // Mientras llega la primera imagen.
        if (ancho == 0) {
            androidx.compose.material3.CircularProgressIndicator(
                color = Color(0xFF8A8A8A),
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
