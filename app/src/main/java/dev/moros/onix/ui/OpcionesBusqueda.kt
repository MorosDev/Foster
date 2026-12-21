package dev.moros.onix.ui

import android.content.SharedPreferences
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.moros.onix.data.GrupoBusqueda
import dev.moros.onix.data.ResultadosBusqueda
import dev.moros.onix.data.cantidad
import dev.moros.onix.theme.Onix

internal data class OpcionesBusqueda(
    val orden: List<GrupoBusqueda> = GrupoBusqueda.entries.toList(),
    val ocultas: Set<GrupoBusqueda> = emptySet(),
    val tam: Int = 48,
    val destacar: Boolean = true,
    val animar: Boolean = true,
    val sugerir: Boolean = true,
    val historial: Boolean = true,
    val internet: Boolean = false,
) {
    fun guardar(p: SharedPreferences) {
        p.edit().putString("orden", orden.joinToString(",") { it.name })
            .putStringSet("ocultas", ocultas.map { it.name }.toSet()).putInt("tam", tam)
            .putBoolean("destacar", destacar).putBoolean("animar", animar)
            .putBoolean("sugerir", sugerir).putBoolean("historial", historial).putBoolean("internet", internet).apply()
    }

    companion object {
        fun leer(p: SharedPreferences): OpcionesBusqueda {
            val todas = GrupoBusqueda.entries
            val orden = p.getString("orden", "").orEmpty().split(",").mapNotNull { id -> todas.find { it.name == id } }
            val ocultas = p.getStringSet("ocultas", emptySet()).orEmpty()
            return OpcionesBusqueda(
                (orden + todas).distinct(), todas.filter { it.name in ocultas }.toSet().takeIf { it.size < todas.size }.orEmpty(),
                p.getInt("tam", 48), p.getBoolean("destacar", true), p.getBoolean("animar", true),
                p.getBoolean("sugerir", true), p.getBoolean("historial", true), p.getBoolean("internet", false),
            )
        }
    }
}

@Composable
private fun OpcionFiltro(texto: String, activa: Boolean, animar: Boolean, elegir: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val fondo by animateColorAsState(if (activa) p.textPrimary else p.surface, tween(if (animar) 160 else 0), label = "filtro")
    val tinta by animateColorAsState(if (activa) p.background else p.textPrimary, tween(if (animar) 160 else 0), label = "textoFiltro")
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(fondo)
        .semantics { selected = activa }.clickable(onClick = elegir).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center) {
        OnixText(texto, size = o.text(13), color = tinta, weight = FontWeight.Medium)
    }
}

@Composable
internal fun FiltrosBusqueda(
    r: ResultadosBusqueda, opciones: OpcionesBusqueda, filtro: GrupoBusqueda?,
    elegir: (GrupoBusqueda?) -> Unit, ajustar: () -> Unit,
) {
    val o = Onix.current
    Column {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { OpcionFiltro("Todo", filtro == null, opciones.animar) { elegir(null) } }
            items(opciones.orden, key = { it.name }) { g ->
                val n = r.cantidad(g)
                OpcionFiltro(if (n > 0) "${g.titulo} · $n" else g.titulo, filtro == g, opciones.animar) { elegir(g) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OnixText("En esta búsqueda", size = o.text(12), color = o.palette.textSecondary)
            Spacer(Modifier.weight(1f))
            OnixText("Personalizar", size = o.text(13), color = o.palette.textPrimary, weight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = ajustar).padding(vertical = 12.dp))
        }
    }
}

@Composable
internal fun AjustarBusqueda(op: OpcionesBusqueda, cambiar: (OpcionesBusqueda) -> Unit, cerrar: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Dialog(onDismissRequest = cerrar) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).background(p.background, RoundedCornerShape(24.dp)).padding(16.dp)) {
            OnixText("Personalizar búsqueda", size = o.text(19), color = p.textPrimary, weight = FontWeight.SemiBold)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                OnixText("Secciones de Todo", size = o.text(14), color = p.textSecondary, modifier = Modifier.padding(top = 16.dp))
                op.orden.forEachIndexed { i, g ->
                    val visible = g !in op.ocultas
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(visible, { mostrar ->
                            cambiar(op.copy(ocultas = if (mostrar) op.ocultas - g else op.ocultas + g))
                        }, enabled = !visible || op.ocultas.size < op.orden.size - 1,
                            modifier = Modifier.semantics { contentDescription = g.titulo })
                        OnixText(g.titulo, size = o.text(14), color = p.textPrimary, modifier = Modifier.weight(1f))
                        for (paso in listOf(-1, 1)) {
                            val destino = i + paso
                            val descripcion = (if (paso < 0) "Subir " else "Bajar ") + g.titulo
                            Box(Modifier.size(48.dp).semantics { contentDescription = descripcion }
                                .clickable(enabled = destino in op.orden.indices) {
                                    val lista = op.orden.toMutableList()
                                    lista.add(destino, lista.removeAt(i))
                                    cambiar(op.copy(orden = lista))
                                }, contentAlignment = Alignment.Center) {
                                if (destino in op.orden.indices) OnixText(if (paso < 0) "↑" else "↓", size = o.text(20), color = p.textPrimary)
                            }
                        }
                    }
                }
                OnixText("Vista y portadas", size = o.text(14), color = p.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(listOf(40 to "Compacta", 48 to "Normal", 64 to "Amplia")) { (tam, nombre) ->
                        OpcionFiltro(nombre, op.tam == tam, op.animar) { cambiar(op.copy(tam = tam)) }
                    }
                }
                Marca("Mejor coincidencia", op.destacar) { cambiar(op.copy(destacar = it)) }
                Marca("Animar filtros", op.animar) { cambiar(op.copy(animar = it)) }
                Marca("Sugerencias locales", op.sugerir) { cambiar(op.copy(sugerir = it)) }
                Marca("Sugerencias de internet", op.internet) { cambiar(op.copy(internet = it)) }
                OnixText("Envía lo escrito a YouTube tras una pausa, a partir de 3 caracteres.", size = o.text(12), color = p.textSecondary, maxLines = 4)
                Marca("Guardar búsquedas", op.historial) { cambiar(op.copy(historial = it)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                OnixText("Restablecer", size = o.text(14), color = p.textSecondary, modifier = Modifier.clickable { cambiar(OpcionesBusqueda()) }.padding(8.dp))
                OnixText("Listo", size = o.text(15), color = p.textPrimary, modifier = Modifier.clickable(onClick = cerrar).padding(8.dp))
            }
        }
    }
}

@Composable
private fun Marca(texto: String, activa: Boolean, cambiar: (Boolean) -> Unit) {
    val o = Onix.current
    Row(Modifier.fillMaxWidth().clickable { cambiar(!activa) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(activa, null)
        Spacer(Modifier.width(16.dp))
        OnixText(texto, size = o.text(14), color = o.palette.textPrimary)
    }
}
