package dev.moros.onix.grimorio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.tocableHundido
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * La entrada al Grimorio (Inicio, Biblioteca): aplanada, con la tira de la estación (o de la fecha especial) de fondo,
 * "GRIMORIO", el número del día y la fecha. Cerrado: cuánto falta para abrirlo.
 */
@Composable
fun TarjetaGrimorio(onAbrir: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Grimorio.asegurar(context) }
    val meta by Grimorio.meta.collectAsState()
    val paginas by Grimorio.paginas.collectAsState()
    val minutos by Grimorio.minutos.collectAsState()
    val hoy = Grimorio.hoy()
    val inicio = meta.inicio?.let { LocalDate.parse(it) }
    val forma = RoundedCornerShape(24.dp)
    Box(
        modifier.fillMaxWidth().height(88.dp).clip(forma).border(1.dp, ColoresGrimorio.vinoOscuro, forma)
            .background(ColoresGrimorio.fondo).tocableHundido(onAbrir, 0.97f),
    ) {
        PinturaGrimorio(ArteGrimorio.tira(hoy, inicio), Modifier.fillMaxSize())
        // Velo de izquierda a derecha: el texto se lee y el arte luce del lado derecho.
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(ColoresGrimorio.noche.copy(alpha = 0.88f), ColoresGrimorio.noche.copy(alpha = 0.7f), ColoresGrimorio.noche.copy(alpha = 0.15f)))))
        Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                OnixText("GRIMORIO", size = 11.sp, color = ColoresGrimorio.icono, letterSpacing = 4.sp, align = TextAlign.Start)
                if (inicio == null) {
                    Spacer(Modifier.height(4.dp))
                    OnixText("Aún cerrado", size = 17.sp, color = ColoresGrimorio.texto, align = TextAlign.Start)
                    OnixText("${minutos.coerceAtMost(Grimorio.MINUTOS_PARA_ABRIR)} de ${Grimorio.MINUTOS_PARA_ABRIR} min escuchados", size = 12.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start)
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        OnixText("${hoy.dayOfYear}", size = 32.sp, color = ColoresGrimorio.texto, fontOverride = ImFellEnglish, align = TextAlign.Start)
                        Spacer(Modifier.width(8.dp))
                        OnixText(hoy.format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale("es", "MX"))), size = 13.sp, color = ColoresGrimorio.icono, align = TextAlign.Start, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    val deHoy = paginas.lastOrNull()?.takeIf { it.dia == hoy }
                    OnixText(
                        when (deHoy?.estado) {
                            null -> "Abrir el Grimorio"
                            EstadoPagina.ESCUCHADA -> "Página de hoy escuchada"
                            else -> "Abrir el Grimorio"
                        },
                        size = 12.sp, color = ColoresGrimorio.tenue, align = TextAlign.Start,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Abrir el Grimorio", tint = ColoresGrimorio.icono, modifier = Modifier.size(20.dp))
        }
    }
}
