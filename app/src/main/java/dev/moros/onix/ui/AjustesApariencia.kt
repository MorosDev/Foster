package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.AparienciaMix
import dev.moros.onix.data.EstiloMix
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.data.Song
import dev.moros.onix.theme.BarraElegida
import dev.moros.onix.theme.EstiloBarra
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tarjeta

/** Una muestra por renglón, del ancho de la pantalla: así cada barra se ve casi del tamaño que va a tener. */
@Composable
internal fun PaginaBarra(sonando: Song?) {
    val e = Onix.inicio
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        EstiloBarra.entries.forEach { b ->
            val si = b == BarraElegida.estilo
            val forma = RoundedCornerShape(16.dp)
            Column(Modifier.semantics { selected = si }.clickableSinOnda { BarraElegida.elegir(context, b) }) {
                Box(Modifier.fillMaxWidth().clip(forma).border(if (si) 2.dp else 1.dp, if (si) e.texto else e.linea, forma)) {
                    Column {
                        MiniaturaBarra(b, sonando, Modifier.fillMaxWidth().height(168.dp))
                        // Es la única que cambia de forma: se enseña también como queda al bajar.
                        if (b == EstiloBarra.CAPSULA) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(e.linea))
                            MiniaturaBarra(b, sonando, Modifier.fillMaxWidth().height(88.dp), encogida = true)
                        }
                    }
                    // Encima de la muestra: sus pestañas no son para tocarse, toda la tarjeta la elige.
                    Box(Modifier.matchParentSize().clickableSinOnda { BarraElegida.elegir(context, b) })
                }
                NombreDeMuestra(b.nombre, b.corto, si)
            }
        }
    }
}

/** Cómo se ve un mix al abrirlo. Dos por renglón; el que queda solo no se estira. */
@Composable
internal fun PaginaMixes() {
    val e = Onix.inicio
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        EstiloMix.entries.chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                par.forEach { m ->
                    val si = m == AparienciaMix.estilo
                    val forma = RoundedCornerShape(16.dp)
                    Column(Modifier.weight(1f).semantics { selected = si }.clickableSinOnda { AparienciaMix.elegir(context, m) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(forma).border(if (si) 2.dp else 1.dp, if (si) e.texto else e.linea, forma)) {
                            MiniEstiloMix(m, Modifier.matchParentSize())
                        }
                        NombreDeMuestra(m.nombre, if (m == EstiloMix.CARTA) "Predeterminada" else m.corto, si)
                    }
                }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun NombreDeMuestra(nombre: String, que: String, elegida: Boolean) {
    val e = Onix.inicio
    val o = Onix.current
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OnixText(nombre, size = o.text(16), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 1, modifier = Modifier.weight(1f))
        if (elegida) {
            Spacer(Modifier.width(8.dp))
            Icon(IconosAjustes.ok, null, tint = e.texto, modifier = Modifier.size(20.dp))
        }
    }
    OnixText(que, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth())
}

@Composable
internal fun PaginaModoLigero() {
    val context = LocalContext.current
    Caja {
        Seg(ModoLigero.Preferencia.entries.map { it to it.nombre }, ModoLigero.preferencia) { ModoLigero.elegir(context, it) }
        NotaA("Deja quietas las animaciones que nunca paran (discos que giran, barritas, luces que respiran) y aligera " +
            "las más pesadas. Lo que cambia al tocar algo sigue animado.")
        NotaA("Automático se prende con el ahorro de batería, si quitaste las animaciones de Android o si el celular tiene poca memoria.")
        NotaA(ModoLigero.motivo?.texto ?: "Ahora está apagado.")
    }
}
