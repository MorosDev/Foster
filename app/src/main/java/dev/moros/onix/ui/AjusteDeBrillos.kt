package dev.moros.onix.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Brillo
import dev.moros.onix.data.Brillos
import dev.moros.onix.data.BrillosElegidos
import dev.moros.onix.data.Metadatos
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Lo que se encontró en una portada, dicho en un renglón. */
internal fun loQueBrilla(b: Brillos): String {
    val hay = Brillo.entries.filter { b.hay(it) }.map { it.nombre.lowercase() }
    return when (hay.size) {
        0 -> "En esta portada no se encontró nada que brille: la luz pasa por toda ella."
        1 -> "En esta portada: ${hay[0]}."
        else -> "En esta portada: ${hay.dropLast(1).joinToString(", ")} y ${hay.last()}."
    }
}

/**
 * «Brillos» en un solo interruptor. Qué cosas brillan se escoge aparte, detrás de una flechita: así prenderlo es una sola decisión. Sirve igual en Ajustes y en el ⋮
 * del reproductor. [brillos] = lo que se encontró en la portada de [song], si ya se sabe.
 */
@Composable
internal fun AjusteDeBrillos(song: Song?, brillos: Brillos?) {
    val context = LocalContext.current
    val activo = BrillosElegidos.activo
    var abierto by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(activo) { if (!activo) abierto = false }
    val suya = rememberViva(song)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Interruptor("Brillos en la portada", "Una luz pasa por el título, los lentes y los focos.", activo) { BrillosElegidos.activar(context, it) }
        }
        AnimatedVisibility(activo) {
            val giro by animateFloatAsState(if (abierto) 180f else 0f, tween(240, easing = ASENTAR), label = "flechita")
            Box(Modifier.padding(start = 8.dp).size(40.dp).clip(RoundedCornerShape(12.dp)).clickableSinOnda { abierto = !abierto }, contentAlignment = Alignment.Center) {
                Icon(IconosMenu.bajar, if (abierto) "Cerrar qué brilla" else "Escoger qué brilla", tint = Onix.inicio.texto, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = giro })
            }
        }
    }
    AnimatedVisibility(abierto && activo, enter = expandVertically(tween(280, easing = ASENTAR)) + fadeIn(tween(200)), exit = shrinkVertically(tween(240, easing = ASENTAR)) + fadeOut(tween(140))) {
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Onix.inicio.linea))
            Brillo.entries.forEach { b -> Interruptor(b.nombre, b.explica, b in BrillosElegidos.cuales) { BrillosElegidos.poner(context, b, it) } }
            Interruptor("Que las letras también se muevan", "Se mecen, y se levantan tantito cuando les pasa la luz.", BrillosElegidos.mece) { BrillosElegidos.mecer(context, it) }
        }
    }
    val nota = when {
        !activo || song == null -> null
        ModoLigero.activo -> "El Modo ligero está prendido: la portada se queda quieta."
        suya?.quieta == true -> "Esta canción está sin movimiento."
        suya != null && suya.dibujo?.cual != BrillosElegidos.CLAVE -> "Esta portada ya se mueve a su modo, y ese es el que se ve."
        brillos == null -> null
        else -> loQueBrilla(brillos)
    }
    val alcance = rememberCoroutineScope()
    val sin = song.takeIf { activo && !ModoLigero.activo && suya?.quieta == true }
    nota?.let { texto ->
        NotaA(texto) {
            if (sin != null) {
                val forma = RoundedCornerShape(20.dp)
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier.height(40.dp).clip(forma).border(1.dp, Onix.inicio.lineaFuerte, forma)
                        .tocableHundido({ alcance.launch(Dispatchers.IO) { Metadatos.comoLasDemas(context, sin.id) } }, 0.96f).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { OnixText("Ponerle Brillos", size = Onix.current.text(14), color = Onix.inicio.texto, weight = FontWeight.SemiBold, numerosFijos = false) }
            }
        }
    }
}

/** El mismo ajuste con la portada de lo que suena arriba, para ver qué hace. */
@Composable
internal fun PaginaBrillos(song: Song?) {
    val arte = rememberArtwork(song?.uri, 232.dp)
    val activo = BrillosElegidos.activo
    val brillos = rememberBrillos(arte, hace = activo && !ModoLigero.activo, deCual = song?.uri)
    if (arte != null) {
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(232.dp).clip(RoundedCornerShape(16.dp))) {
                Image(arte, "Portada", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                val viva = rememberVivaDelReproductor(song)
                if (activo && viva?.dibujo?.cual == BrillosElegidos.CLAVE) MovimientoDePortada(viva, arte, anda = true, deCual = song?.uri)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
    Caja { AjusteDeBrillos(song, brillos) }
    Caja {
        NotaA("Se ve en el reproductor mientras suena la canción. En las listas y en la barra de abajo la portada se queda quieta.", arriba = false)
        NotaA("La primera vez que sale una portada, Foster tarda unos segundos en buscarle qué brilla. Todo pasa en tu celular.")
    }
}
