package dev.moros.onix.juego

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.SOBRE_VINO
import dev.moros.onix.theme.VINO_DE_FOSTER
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.tocableHundido
import kotlin.math.abs

/** Lo que mide cada barra de una funda (0 a 1). Se cambia y se lee sin volver a armar nada: solo se dibuja otra vez. */
@Stable
internal class Barras {
    private val altos = FloatArray(CUANTAS)
    private var vez by mutableIntStateOf(0)

    /** La de en medio lleva lo que suena a los [ms] y de ahí sale hacia las orillas, como una onda. */
    fun suena(ms: Long, fuerza: (Long) -> Float) {
        altos.indices.forEach { i ->
            val lejos = abs(i - CUANTAS / 2)
            val va = fuerza(ms - lejos * 66L) * (1f - lejos * 0.11f)
            altos[i] += (va - altos[i]) * if (va > altos[i]) 0.7f else 0.3f
        }
        vez++
    }

    /** Se van bajando solas. false = ya están quietas. */
    fun baja(): Boolean {
        altos.indices.forEach { altos[it] *= 0.72f }
        vez++
        return altos.any { it > 0.01f }
    }

    fun DrawScope.dibuja(color: Color) { vez; barras(altos, color) }

    companion object {
        const val CUANTAS = 7
        /** Para una funda quieta en la que se entienda que ahí hay música. */
        val QUIETAS = floatArrayOf(0.14f, 0.36f, 0.62f, 1f, 0.5f, 0.74f, 0.22f)
    }
}

/** Ocupan la mitad de en medio. Sin sonido quedan en puntos. */
internal fun DrawScope.barras(altos: FloatArray, color: Color) {
    val paso = size.width * 0.56f / altos.size
    val ancho = paso * 0.56f
    val x0 = (size.width - paso * altos.size + paso - ancho) / 2
    altos.forEachIndexed { i, a ->
        val alto = ancho + (size.height * 0.5f - ancho) * a.coerceIn(0f, 1f)
        drawRoundRect(color, Offset(x0 + i * paso, (size.height - alto) / 2), Size(ancho, alto), CornerRadius(ancho / 2))
    }
}

/** La funda que tapa una portada: no da ninguna pista. En Disco va del color de la pantalla, que es el de la canción que suena. */
@Composable
internal fun FundaTapada(forma: Shape, modifier: Modifier = Modifier, barras: Barras? = null) {
    val e = Onix.inicio
    val (fondo, tinta) = if (DisenoElegido.diseno == Diseno.DISCO) e.linea to e.texto else VINO_DE_FOSTER to SOBRE_VINO
    Box(modifier.clip(forma).drawBehind {
        drawRect(fondo)
        if (barras != null) with(barras) { dibuja(tinta) } else barras(Barras.QUIETAS, tinta)
    })
}

/** Cuatro rayitas: las llenas son los puntos que dio una canción. */
@Composable
internal fun Rayitas(puntos: Int, color: Color, modifier: Modifier = Modifier, alto: Dp = 24.dp, ancho: Dp = 8.dp) {
    Row(modifier.semantics { contentDescription = "$puntos de ${TRAMOS.size}" }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(TRAMOS.size) { i -> Box(Modifier.size(ancho, alto).clip(CircleShape).background(if (i < puntos) color else color.copy(alpha = 0.2f))) }
    }
}

/** El botón grande del juego. */
@Composable
internal fun BotonDelJuego(texto: String, fondo: Color, letra: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().heightIn(min = 56.dp).tocableHundido(onClick, 0.97f).background(fondo, CircleShape).padding(horizontal = 24.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        OnixText(texto, size = Onix.current.text(16), color = letra, weight = FontWeight.Bold, numerosFijos = false)
    }
}
