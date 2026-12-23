package dev.moros.onix.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.EstadoAutomix
import dev.moros.onix.playback.VistaCruce
import dev.moros.onix.theme.Onix

@Composable
internal fun vistaCrucePara(song: Song?): VistaCruce? {
    val vista by EstadoAutomix.vista.collectAsState()
    val cruce = vista ?: return null
    val id = song?.let(Remotas::mediaIdDe) ?: return null
    return cruce.takeIf { it.saliente == id || (it.mezcla == 1f && it.entrante == id) }
}

@Composable
internal fun ArteEntranteAutomix(cruce: VistaCruce?, lado: Dp, modifier: Modifier = Modifier.fillMaxSize(), alfa: () -> Float = { cruce?.mezcla ?: 0f }) {
    if (cruce == null) return
    val arte = rememberArtwork(cruce.uri, lado)
    val capa = modifier.graphicsLayer { alpha = alfa() }
    if (arte != null) {
        Image(arte, null, contentScale = ContentScale.Crop, modifier = capa)
    } else {
        Box(capa.background(Onix.current.palette.surface), contentAlignment = Alignment.Center) {
            OnixText(dev.moros.onix.data.inicial(cruce.titulo), size = Onix.current.text(16), color = Onix.current.palette.textSecondary)
        }
    }
}
