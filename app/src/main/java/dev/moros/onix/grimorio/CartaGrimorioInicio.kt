package dev.moros.onix.grimorio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.ImFellEnglish
import dev.moros.onix.ui.ImagenSuave
import dev.moros.onix.ui.OnixText
import java.time.format.DateTimeFormatter
import java.util.Locale

private val C = ColoresGrimorio

private fun estadoDe(p: PaginaGrimorio?): String = when {
    p == null -> "Preparándose…"
    p.estado == EstadoPagina.ESCUCHADA -> "Página escuchada"
    p.hechas == 0 -> "${p.entradas.size} versos · se revelan al sonar"
    else -> "Verso ${Grimorio.porDondeVas(p) + 1} de ${p.entradas.size}"
}

/** Una bolita por canción de la página: lacre las que ya sonaron, solo el contorno las que faltan. */
@Composable
fun Sellitos(total: Int, hechas: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(total.coerceAtMost(24)) { k ->
            Canvas(Modifier.size(8.dp)) {
                val r = size.minDimension / 2f
                if (k < hechas) {
                    drawCircle(Brush.radialGradient(listOf(C.lacreClaro, C.lacre, C.lacreOscuro), center = Offset(r * 0.8f, r * 0.7f), radius = r * 1.3f), r)
                } else {
                    drawCircle(C.tintaTenue.copy(alpha = 0.55f), r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
                }
            }
        }
    }
}

/** Lo del Grimorio de hoy que el Inicio enseña fuera de su carta (el disco del tocadiscos). */
class GrimorioDeHoy(
    val artista: String?,
    /** Foto del artista del día (url), si ya se sabe. */
    val foto: String?,
    /** "Página CCCLIV" o "Aún cerrado". */
    val pagina: String,
    val estado: String,
    val total: Int,
    val hechas: Int,
)

@Composable
fun rememberGrimorioDeHoy(): GrimorioDeHoy {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Grimorio.asegurar(context) }
    val meta by Grimorio.meta.collectAsState()
    val paginas by Grimorio.paginas.collectAsState()
    val minutos by Grimorio.minutos.collectAsState()
    val hoy = Grimorio.hoy()
    val pagina = paginas.lastOrNull()?.takeIf { it.dia == hoy }
    val artista = remember(pagina?.fecha, pagina?.artista) { pagina?.let { artistaDelDia(it) } }
    val foto = rememberFotoDelArtista(artista)
    return if (meta.inicio == null) {
        GrimorioDeHoy(artista, foto, "Aún cerrado",
            "${minutos.coerceAtMost(Grimorio.MINUTOS_PARA_ABRIR)} de ${Grimorio.MINUTOS_PARA_ABRIR} min escuchados", 0, 0)
    } else {
        GrimorioDeHoy(artista, foto, "Página ${romano(hoy.dayOfYear)}", estadoDe(pagina), pagina?.entradas?.size ?: 0, pagina?.hechas ?: 0)
    }
}

/** Su lugar en la tira de las de hoy: el sellito de lacre. */
@Composable
fun MiniaturaGrimorio(modifier: Modifier = Modifier) {
    Box(modifier.background(C.baseSello), contentAlignment = Alignment.Center) {
        SellitoLacre(Modifier.fillMaxSize().padding(2.dp))
    }
}
