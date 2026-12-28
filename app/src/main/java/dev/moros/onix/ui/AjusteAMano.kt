package dev.moros.onix.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Brillos
import dev.moros.onix.data.BrillosElegidos
import dev.moros.onix.data.HechasAMano
import dev.moros.onix.data.Metadatos
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.RecetaDePortada
import dev.moros.onix.data.Song
import dev.moros.onix.data.Viva
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.RitmoDeCancion
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Un golpe parejo para enseñar algo que sigue la música cuando no es su canción la que suena. */
internal val GOLPE_DE_MUESTRA: () -> Float = { RitmoDeCancion.empuje(SystemClock.uptimeMillis() / 600.0) }

/** «Portadas hechas a mano» en un interruptor. Si la de [song] es una de ellas ([receta]) dice qué se mueve, y deja regresar a ella si se le había puesto otra cosa. */
@Composable
internal fun AjusteAMano(song: Song?, receta: RecetaDePortada?, /** Ya se dice en otro lado qué se mueve. */ yaSeDice: Boolean = false) {
    val context = LocalContext.current
    val activo = HechasAMano.activo
    Interruptor("Portadas hechas a mano", "Algunas portadas traen su propia animación. Se pone sola; toca una para verla.", activo) { HechasAMano.activar(context, it) }
    if (!activo || song == null || receta == null) return
    val suya = rememberViva(song)
    if (ModoLigero.activo) { NotaA("El Modo ligero está prendido: la portada se queda quieta."); return }
    if (suya == null || suya.cede || HechasAMano.esDeAqui(suya.dibujo)) { if (!yaSeDice) NotaA("${receta.titulo}: ${receta.que.replaceFirstChar { it.lowercase() }}"); return }
    val alcance = rememberCoroutineScope()
    NotaA(if (suya.quieta) "Esta canción está sin movimiento." else "A esta canción le pusiste otro movimiento.") {
        val forma = RoundedCornerShape(20.dp)
        Spacer(Modifier.width(16.dp))
        Box(
            Modifier.height(40.dp).clip(forma).border(1.dp, Onix.inicio.lineaFuerte, forma)
                .tocableHundido({ alcance.launch(Dispatchers.IO) { Metadatos.comoLasDemas(context, song.id) } }, 0.96f).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { OnixText("Ponerle la suya", size = Onix.current.text(14), color = Onix.inicio.texto, weight = FontWeight.SemiBold, numerosFijos = false) }
    }
}

/** Todo lo que se mueve solo en las portadas, con una arriba para ver qué hace: la que suena o, al tocar una de las hechas a mano, esa. */
@Composable
internal fun PaginaPortadas(song: Song?, /** Sus portadas ya a la mano (para las pruebas; en la app se buscan). */ portadas: Map<String, ImageBitmap>? = null) {
    val e = Onix.inicio
    val o = Onix.current
    val arte = rememberArtwork(song?.uri, 232.dp)
    val receta = rememberReceta(arte)
    val brillos = rememberBrillos(arte, hace = BrillosElegidos.activo && !ModoLigero.activo, deCual = song?.uri)
    var enfrente by remember { mutableStateOf<Pair<RecetaDePortada, ImageBitmap>?>(null) }
    val vista = enfrente.takeIf { HechasAMano.activo }
    if (arte != null || vista != null) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Crossfade(vista, animationSpec = tween(320), label = "enfrente") { v ->
                Box(Modifier.size(232.dp).clip(RoundedCornerShape(16.dp)).background(e.tarjeta)) {
                    val foto = v?.second ?: arte
                    if (foto != null) {
                        Image(foto, v?.first?.titulo ?: "Portada", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (v != null) MovimientoDePortada(remember(v) { Viva(dibujo = HechasAMano.dibujo(v.first)) }, foto, anda = true, escribe = true, golpe = GOLPE_DE_MUESTRA)
                        else MovimientoDePortada(rememberVivaDelReproductor(song), foto, anda = true, deCual = song?.uri)
                    }
                }
            }
            // Siempre el mismo alto: si no, lo de abajo brinca al cambiar de portada.
            Column(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 16.dp).height(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val r = vista?.first ?: receta.takeIf { HechasAMano.activo }
                OnixText(r?.titulo ?: song?.title.orEmpty(), size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                OnixText(r?.que ?: song?.artist.orEmpty(), size = o.text(13), color = e.tenue, align = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Caja {
        AjusteAMano(song, receta, yaSeDice = true)
        AnimatedVisibility(
            HechasAMano.activo && HechasAMano.recetas.isNotEmpty(), enter = expandVertically(tween(280, easing = ASENTAR)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(240, easing = ASENTAR)) + fadeOut(tween(140)),
        ) {
            Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HechasAMano.recetas.forEach { r -> Hecha(r, vista?.first == r, portadas) { foto -> enfrente = if (enfrente?.first == r) null else r to foto } }
            }
        }
    }
    Caja { AjusteDeBrillos(song, brillos, aMano = receta != null) }
    Caja {
        NotaA("Se ven en el reproductor mientras suena la canción. En las listas y en la barra de abajo la portada se queda quieta.", arriba = false)
        NotaA("Si le pones algo tuyo a una portada (un GIF, un video o un movimiento), se queda lo tuyo.")
        NotaA("De vez en cuando llegan portadas hechas a mano nuevas, sin actualizar Foster.")
    }
}

/** Una de las hechas a mano. Tocarla la enseña arriba en cuanto su portada llegó. */
@Composable
private fun Hecha(r: RecetaDePortada, elegida: Boolean, portadas: Map<String, ImageBitmap>?, onVer: (ImageBitmap) -> Unit) {
    val context = LocalContext.current
    val e = Onix.inicio
    val o = Onix.current
    val foto by produceState(portadas?.get(r.clave), r) { if (value == null && portadas == null) value = HechasAMano.portadaDe(context, r)?.asImageBitmap() }
    val alfa by animateFloatAsState(if (foto == null) 0f else 1f, tween(260), label = "llega")
    val forma = RoundedCornerShape(12.dp)
    Column(Modifier.width(96.dp).clickableSinOnda { foto?.let(onVer) }) {
        Box(Modifier.size(96.dp).clip(forma).background(e.tarjeta).border(if (elegida) 2.dp else 1.dp, if (elegida) e.acento else e.linea, forma), contentAlignment = Alignment.Center) {
            Icon(IconosRepro.cancion, null, tint = e.tenue, modifier = Modifier.size(24.dp))
            foto?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(if (elegida) 2.dp else 0.dp).clip(forma).graphicsLayer { alpha = alfa }) }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(r.titulo, size = o.text(13), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        OnixText(r.artista, size = o.text(12), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}
