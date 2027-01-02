package dev.moros.onix.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.CuentasDeDisco
import dev.moros.onix.data.DiscoDeLaSemana
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.SOBRE_VINO
import dev.moros.onix.theme.VINO_DE_FOSTER
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tintasDeInicio
import kotlin.random.Random

/** El botón redondo de estas secciones. [adentro] = el color del ícono, que se recorta del círculo. */
@Composable
private fun Redondo(sonando: Boolean, que: String, fondo: Color, adentro: Color, onClick: () -> Unit, lado: Dp = 56.dp) {
    Box(Modifier.size(lado).tocableHundido(onClick, 0.9f).background(fondo, CircleShape), contentAlignment = Alignment.Center) {
        Icon(if (sonando) IconosRepro.pausa else IconosRepro.play, if (sonando) "Pausar" else que, tint = adentro, modifier = Modifier.size(24.dp))
    }
}

// ── El verso de hoy ──

/** Mientras más corto, más grande: así la tarjeta siempre se ve llena de letra y no de hueco. */
internal fun tamanoDeVerso(lineas: List<String>): Int = when (lineas.sumOf { it.length }) {
    in 0..32 -> 34
    in 33..56 -> 30
    in 57..76 -> 27
    else -> 24
}

/** Unas líneas de una canción tuya sobre su portada desenfocada, siempre oscura: es lo de una canción. Tocar = suena desde ahí; dejar presionado = compartirlo. */
@Composable
internal fun VersoDelDia(lineas: List<String>, song: Song, sonando: Boolean, onOir: () -> Unit, onCompartir: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val m = LocalMoldeInicio.current
    val noche = remember { tintasDeInicio(null, true).cabeza }
    val fondo = rememberFondoDeCartas(rememberArtwork(song.uri, 160.dp), true, noche)
    val llega by animateFloatAsState(if (fondo != null) 1f else 0f, tween(400), label = "verso")
    Column(
        Modifier.padding(start = m.margen, end = m.margen, top = m.aireArriba).fillMaxWidth().heightIn(min = 288.dp).clip(esquinaInicio(24.dp))
            .drawBehind { drawRect(noche); if (fondo != null) cubre(fondo, 0f, llega) }.toqueHundido(onOir, onCompartir, 0.98f).padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.fillMaxWidth()) {
            OnixText("El verso de hoy", size = o.text(13), color = e.sobreFotoTenue, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
            Spacer(Modifier.height(16.dp))
            val tamano = tamanoDeVerso(lineas)
            lineas.forEach {
                OnixText(it, size = o.text(tamano), color = e.sobreFoto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 4, alto = 1.16.em,
                    align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            PortadaPlana(song, 48.dp, Modifier.size(48.dp).clip(esquinaInicio(8.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                OnixText(song.title, size = o.text(15), color = e.sobreFoto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                OnixText(song.artist, size = o.text(13), color = e.sobreFotoTenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(12.dp))
            Redondo(sonando, "Oír desde este verso", e.sobreFoto, noche, onOir)
        }
    }
}

// ── Dos que se llevan ──

/** Las dos portadas, una deshaciéndose en la otra como va a sonar la mezcla. */
@Composable
internal fun DosQueSeLlevan(a: Song, b: Song, porque: String, sonando: Boolean, onMezclar: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    TituloInicio(dev.moros.onix.data.ContextoEscucha.PAREJA)
    Column(Modifier.padding(horizontal = orillaInicio()).fillMaxWidth().tarjetaDeInicio(esquinaInicio(24.dp)).tocableHundido(onMezclar, 0.98f)) {
        Box(Modifier.fillMaxWidth().height(184.dp)) {
            PortadaPlana(a, 200.dp, Modifier.fillMaxHeight().fillMaxWidth(0.64f).align(Alignment.CenterStart))
            PortadaPlana(b, 200.dp, Modifier.fillMaxHeight().fillMaxWidth(0.64f).align(Alignment.CenterEnd)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.44f to Color.Black), blendMode = BlendMode.DstIn) })
        }
        // Abajo y no sobre la foto: se encimaban con las letras de las portadas.
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            NombreDeUna(a, TextAlign.Start, Modifier.weight(1f))
            NombreDeUna(b, TextAlign.End, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            OnixText(porque, size = o.text(13), color = e.tenue, maxLines = 2, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(16.dp))
            Box(Modifier.height(48.dp).clip(CircleShape).background(e.texto).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                OnixText(if (sonando) "Pausar" else "Mézclalas", size = o.text(15), color = e.fondo, weight = FontWeight.Bold, numerosFijos = false)
            }
        }
    }
}

@Composable
private fun NombreDeUna(s: Song, lado: TextAlign, modifier: Modifier) {
    val o = Onix.current
    val e = Onix.inicio
    Column(modifier) {
        OnixText(s.title, size = o.text(15), color = e.texto, weight = FontWeight.Bold, align = lado, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        OnixText(artistaPrincipal(s.artist), size = o.text(13), color = e.tenue, align = lado, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

// ── Un disco completo ──

/** El disco de la semana y una rayita por canción: las llenas ya las oíste. [onOir] = desde la primera que te falta. */
@Composable
internal fun UnDiscoCompleto(d: DiscoDeLaSemana.Disco, oidas: List<Boolean>, sonando: Boolean, onAbrir: () -> Unit, onOir: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val portada = rememberImagenRemota(d.lista.portada, grande = true)
    val cuanto = CuentasDeDisco.cuanto(oidas)
    TituloInicio("Un disco completo")
    Column(Modifier.fillMaxWidth().tocableHundido(onAbrir, 0.98f).padding(horizontal = orillaInicio())) {
        Row(Modifier.fillMaxWidth().height(152.dp)) {
            Box(Modifier.size(152.dp).clip(esquinaInicio(12.dp)).background(e.linea)) { ImagenSuave(portada, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                OnixText(d.lista.titulo, size = o.text(20), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.4).sp, maxLines = 2, alto = 1.16.em,
                    align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                OnixText(listOfNotNull(d.artista, d.lista.anio).joinToString(" · "), size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.weight(1f))
                Redondo(sonando, "Oír el disco", e.texto, e.fondo, onOir)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().semantics { contentDescription = cuanto }, horizontalArrangement = Arrangement.spacedBy(if (oidas.size > 16) 2.dp else 4.dp)) {
            oidas.forEach { ya -> Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(if (ya) e.texto else e.texto.copy(alpha = 0.2f))) }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(cuanto, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false)
    }
}

// ── Un final que sigue ──

/** Hasta abajo no se acaba: algo tuyo que no esperabas, o irse a buscar. */
@Composable
internal fun FinalDelInicio(onSorpresa: (() -> Unit)?, onExplorar: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Column(Modifier.fillMaxWidth().padding(start = orillaInicio(), end = orillaInicio(), top = 72.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText("¿Le seguimos?", size = o.text(28), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.5).sp, numerosFijos = false)
        Spacer(Modifier.height(8.dp))
        OnixText("Hasta aquí llega lo de hoy.", size = o.text(14), color = e.tenue, numerosFijos = false)
        Spacer(Modifier.height(24.dp))
        if (onSorpresa != null) {
            // En Foster el vino es el botón de Rolo y este; en los demás temas ese color sería ajeno a la pantalla.
            val (fondo, letra) = if (LocalHojaDeInicio.current != null) VINO_DE_FOSTER to SOBRE_VINO else e.texto to e.fondo
            Box(Modifier.widthIn(max = 480.dp).fillMaxWidth().height(56.dp).tocableHundido(onSorpresa, 0.97f).background(fondo, CircleShape), contentAlignment = Alignment.Center) {
                OnixText("Sorpréndeme", size = o.text(16), color = letra, weight = FontWeight.Bold, numerosFijos = false)
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(Modifier.widthIn(max = 480.dp).fillMaxWidth().height(56.dp).tocableHundido(onExplorar, 0.97f).tarjetaDeInicio(RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
            OnixText("Ir a Explorar", size = o.text(16), color = e.texto, weight = FontWeight.SemiBold, numerosFijos = false)
        }
    }
}

private const val DIA_DE_SORPRESA = 24 * 60 * 60 * 1000L
private const val SORPRESAS = 15

/**
 * Lo que pone «Sorpréndeme»: canciones tuyas que no suenan hace tres semanas, primero una de las que te gustaban ([gusto] > 0), y sin dos seguidas del mismo.
 * Con pocas así, cualquiera que no sea de lo último. Cada toque da otras.
 */
internal fun <T> sorpresaDe(canciones: Collection<T>, ultima: (T) -> Long, artista: (T) -> String, gusto: (T) -> Double, azar: Random = Random.Default, ahora: Long = System.currentTimeMillis()): List<T> {
    val porReciente = canciones.sortedByDescending(ultima)
    val dormidas = porReciente.filter { ahora - ultima(it) > 21 * DIA_DE_SORPRESA }
    val bolsa = (if (dormidas.size >= 5) dormidas else porReciente.drop((porReciente.size / 2).coerceAtMost(SORPRESAS))).shuffled(azar).toMutableList()
    val salen = mutableListOf<T>()
    while (salen.size < SORPRESAS && bolsa.isNotEmpty()) {
        val sigue = if (salen.isEmpty()) bolsa.indexOfFirst { gusto(it) > 0 } else artista(salen.last()).let { de -> bolsa.indexOfFirst { artista(it) != de } }
        salen += bolsa.removeAt(sigue.coerceAtLeast(0))
    }
    return salen
}
