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

/**
 * El Grimorio como la PRIMERA carta de "Para ti, hoy" en el Inicio, con la foto del ARTISTA
 * DEL DÍA de fondo.
 * Mide lo que le dé la carta del pager: foto nítida del artista, velo vino de abajo, grano y luz de vela; abajo el
 * sellito, "Página CCCXL", cómo vas y una fila de sellitos (uno por canción: lleno = ya sonó).
 * Sin abrir el Grimorio todavía (alguien nuevo): la misma carta con cuántos minutos le faltan.
 */
@Composable
fun CartaGrimorioInicio(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Grimorio.asegurar(context) }
    val meta by Grimorio.meta.collectAsState()
    val paginas by Grimorio.paginas.collectAsState()
    val minutos by Grimorio.minutos.collectAsState()
    val hoy = Grimorio.hoy()
    val pagina = paginas.lastOrNull()?.takeIf { it.dia == hoy }
    val artista = remember(pagina?.fecha, pagina?.artista) { pagina?.let { artistaDelDia(it) } }
    val foto = rememberImagenRemota(rememberFotoDelArtista(artista), grande = true)
    val grano = remember { granoDePapel() }
    val pincel = remember(grano) { ShaderBrush(ImageShader(grano, TileMode.Repeated, TileMode.Repeated)) }
    val fecha = remember(hoy) { hoy.format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale("es", "MX"))).uppercase(Locale("es", "MX")) }
    val sombra = Shadow(C.negro.copy(alpha = 0.7f), Offset(0f, 1f), 10f)

    Box(modifier.fillMaxSize().background(C.baseSello)) {
        // Sin foto (aún o nunca): la pintura del mes, como las cartas del Grimorio.
        PinturaGrimorio(ArteGrimorio.mes(hoy), Modifier.fillMaxSize())
        ImagenSuave(foto, Modifier.fillMaxSize(), artista)
        Box(
            Modifier.fillMaxSize().drawBehind {
                // Arriba un poco oscuro (se lee "Grimorio"); abajo el vino del Sello hasta casi negro (se lee todo).
                drawRect(Brush.verticalGradient(0f to C.negro.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.42f to Color.Transparent,
                    0.72f to C.veloVino.copy(alpha = 0.78f), 1f to C.baseSello.copy(alpha = 0.96f)))
                drawRect(Brush.radialGradient(listOf(C.vela.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.1f), radius = size.width * 0.7f))
                drawRect(pincel, alpha = 0.09f)
            },
        )
        OnixText(
            "GRIMORIO · $fecha", size = 12.sp, color = C.tintaTenue, letterSpacing = 2.sp, fontOverride = ImFellEnglish,
            sombra = sombra, modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 16.dp, start = 16.dp, end = 16.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
            if (artista != null) {
                OnixText("Artista del día · $artista", size = 12.sp, color = C.tintaTenue, align = TextAlign.Start, numerosFijos = false,
                    sombra = sombra, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SellitoLacre(Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    if (meta.inicio == null) {
                        OnixText("Aún cerrado", size = 30.sp, color = C.tinta, fontOverride = ImFellEnglish, align = TextAlign.Start, sombra = sombra)
                        OnixText("${minutos.coerceAtMost(Grimorio.MINUTOS_PARA_ABRIR)} de ${Grimorio.MINUTOS_PARA_ABRIR} min escuchados",
                            size = 13.sp, color = C.tintaTenue, align = TextAlign.Start, sombra = sombra)
                    } else {
                        OnixText("Página ${romano(hoy.dayOfYear)}", size = 30.sp, color = C.tinta, fontOverride = ImFellEnglish,
                            align = TextAlign.Start, numerosFijos = false, sombra = sombra)
                        OnixText(estadoDe(pagina), size = 13.sp, color = C.tintaTenue, align = TextAlign.Start, numerosFijos = false, sombra = sombra)
                    }
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(C.tinta.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Abrir el Grimorio", tint = C.tinta, modifier = Modifier.size(24.dp)) }
            }
            if (pagina != null && pagina.entradas.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Sellitos(pagina.entradas.size, pagina.hechas)
            }
        }
    }
}

private fun estadoDe(p: PaginaGrimorio?): String = when {
    p == null -> "Preparándose…"
    p.estado == EstadoPagina.ESCUCHADA -> "Página escuchada"
    p.hechas == 0 -> "${p.entradas.size} versos · se revelan al sonar"
    else -> "${p.hechas} de ${p.entradas.size} versos"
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
