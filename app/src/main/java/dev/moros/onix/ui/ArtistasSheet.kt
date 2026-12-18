package dev.moros.onix.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.FotosDeArtista
import dev.moros.onix.data.InnerTube
import dev.moros.onix.data.hayInternet
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "¿A qué artista?": cuando una canción es de varios (Bad Bunny, Rauw Alejandro), cada uno en su fila con su foto.
 * Si no se sabe su canal, se busca por nombre en YouTube Music (para la foto y para abrir el correcto).
 */
@Composable
fun ElegirArtistaSheet(
    artistas: List<Pair<String, String?>>,
    onDismiss: () -> Unit,
    onElegir: (InnerTube.ArtistaYt) -> Unit,
) {
    OnixSheet(onDismiss = onDismiss) {
        TituloSeccion("ARTISTAS")
        artistas.forEach { (nombre, canal) -> FilaArtista(nombre, canal, onElegir) }
    }
}

private data class Encontrado(val canal: String?, val foto: String?)

@Composable
private fun FilaArtista(nombre: String, canal: String?, onElegir: (InnerTube.ArtistaYt) -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val inicial = Encontrado(canal, canal?.let { FotosDeArtista.enMemoria(it)?.ifEmpty { null } })
    val encontrado by produceState(inicial, nombre, canal) {
        value = inicial
        if (inicial.foto != null) return@produceState
        value = withContext(Dispatchers.IO) {
            if (canal != null) {
                Encontrado(canal, FotosDeArtista.foto(context, canal))
            } else if (hayInternet(context)) {
                InnerTube.buscarArtista(nombre)?.let { a ->
                    a.foto?.let { FotosDeArtista.anotar(a.canal, it) }
                    Encontrado(a.canal, a.foto ?: FotosDeArtista.foto(context, a.canal))
                } ?: inicial
            } else inicial
        }
    }
    val foto = rememberImagenRemota(encontrado.foto)
    Row(
        Modifier
            .fillMaxWidth()
            .clickableSinOnda { onElegir(InnerTube.ArtistaYt(nombre, encontrado.canal.orEmpty(), encontrado.foto)) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(p.background), contentAlignment = Alignment.Center) {
            if (foto == null) OnixText(dev.moros.onix.data.inicial(nombre), size = o.text(18), color = p.textSecondary, weight = FontWeight.Medium)
            ImagenSuave(foto, Modifier.fillMaxSize(), nombre)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(nombre, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            OnixText("Artista", size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
    }
}
