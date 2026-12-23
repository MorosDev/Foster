package dev.moros.onix.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.DeCancion
import dev.moros.onix.data.Estadisticas
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Song
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Las estadísticas de una canción (desde su menú). */
@Composable
fun EstadisticasCancionSheet(song: Song, onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    val context = LocalContext.current
    val datos by produceState<DeCancion?>(null, song.id) {
        val r = PlayLog(context).all()
        value = withContext(Dispatchers.Default) { Estadisticas.deCancion(r, song.id) }
    }
    val fecha = remember { SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es", "MX")) }
    OnixSheet(onDismiss = onDismiss) {
        TituloSeccion("ESTADÍSTICAS")
        OnixText(song.title, size = o.text(16), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        Spacer(Modifier.height(16.dp))
        val d = datos
        if (d == null) {
            Silueta(Modifier.fillMaxWidth().height(120.dp))
        } else if (d.veces == 0 && d.ms == 0L) {
            OnixText("Todavía no la has escuchado.", size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp))
        } else {
            Dato("Veces que sonó", veces(d.veces))
            Dato("Completas", "${d.completas}")
            Dato("Tiempo escuchado", Estadisticas.duracion(d.ms))
            d.primera?.let { Dato("Primera vez", fecha.format(Date(it))) }
            d.ultima?.let { Dato("Última vez", fecha.format(Date(it))) }
        }
    }
}

@Composable
private fun Dato(nombre: String, valor: String) {
    val o = Onix.current
    val p = o.palette
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        OnixText(nombre, size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
        OnixText(valor, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.End)
    }
}

private fun veces(n: Int) = if (n == 1) "1 vez" else "$n veces"
