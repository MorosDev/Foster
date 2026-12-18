package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Radios
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix

/** Una estación: su logo (o su inicial), nombre y géneros. La que suena va con el borde claro. */
@Composable
internal fun TarjetaRadio(e: Radios.Estacion, sonando: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.coverRadius + 2.dp)
    val logo = rememberImagenRemota(e.logo)
    Column(modifier.tocableHundido(onClick, hundir = 0.96f)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(forma).background(p.surface).border(1.dp, if (sonando) p.textPrimary else p.border, forma),
            contentAlignment = Alignment.Center,
        ) {
            if (logo == null) OnixText(dev.moros.onix.data.inicial(e.nombre), size = o.text(32), color = p.textSecondary, weight = FontWeight.Medium)
            // El logo con aire alrededor (muchos traen su propio fondo).
            ImagenSuave(logo, Modifier.fillMaxSize().padding(16.dp))
        }
        Spacer(Modifier.height(8.dp))
        OnixText(e.nombre, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(2.dp))
        OnixText(
            (if (sonando) "Sonando · " else "") + e.etiquetas.take(2).joinToString(" · ").ifBlank { e.pais },
            size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Fila "Radios en vivo" de Explorar: las más escuchadas de México; "Ver todas" abre la sección con géneros. */
@Composable
internal fun FilaRadios(estaciones: List<Radios.Estacion>, sonandoId: Long?, onTocar: (Radios.Estacion) -> Unit, onVerTodas: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Column {
        TituloExplorar("Radios en vivo", detalle = "Estaciones de México y del mundo")
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(estaciones.take(12), key = { it.uuid }) { e ->
                TarjetaRadio(e, sonandoId == Radios.idDe(e.uuid), Modifier.width(136.dp)) { onTocar(e) }
            }
        }
        OnixText(
            "Ver todas las radios", size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).clickableSinOnda(onVerTodas),
        )
    }
}
