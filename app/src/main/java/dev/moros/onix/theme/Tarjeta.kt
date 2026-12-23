package dev.moros.onix.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Una tarjeta: su color y la manera en que el tema activo la despega del fondo (ver [Separacion]). Va en lugar de
 * `clip(forma).background(tarjeta)`; para huecos de portadas no, porque la foto los tapa.
 */
@Composable
fun Modifier.tarjeta(forma: Shape, color: Color = Onix.inicio.tarjeta): Modifier {
    val e = Onix.inicio
    return when (e.caracter.separacion) {
        Separacion.RELLENO -> clip(forma).background(color)
        Separacion.LINEA -> clip(forma).background(color).border(1.dp, e.linea, forma)
        Separacion.SOMBRA ->
            shadow(4.dp, forma, clip = false, ambientColor = SOMBRA_FRIA, spotColor = SOMBRA_FRIA).clip(forma).background(color)
        Separacion.HUNDIDO -> clip(forma).background(color).drawBehind {
            val hondo = 4.dp.toPx()
            drawRect(Brush.verticalGradient(listOf(Color(0x2E000000), Color.Transparent), endY = hondo), size = Size(size.width, hondo))
            drawRect(Color(0x40FFFFFF), topLeft = Offset(0f, size.height - 1.dp.toPx()), size = Size(size.width, 1.dp.toPx()))
        }
    }
}

/** Sombra azulada y suave: una negra se ve sucia sobre un fondo casi blanco. */
private val SOMBRA_FRIA = Color(0x7014202E)
