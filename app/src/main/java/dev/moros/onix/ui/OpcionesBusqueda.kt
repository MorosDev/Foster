package dev.moros.onix.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.GrupoBusqueda
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio

/** Qué tan apretados van los resultados: alto de cada renglón, lado de la portada y columnas de la cuadrícula. */
internal enum class VistaBusqueda(val nombre: String, val tam: Int, val alto: Int, val columnas: Int) {
    COMPACTA("Compacta", 40, 48, 3), NORMAL("Normal", 48, 64, 2), AMPLIA("Amplia", 64, 80, 2);

    companion object {
        fun de(tam: Int) = entries.firstOrNull { it.tam == tam } ?: NORMAL
    }
}

internal data class OpcionesBusqueda(
    val orden: List<GrupoBusqueda> = GrupoBusqueda.entries.toList(),
    val ocultas: Set<GrupoBusqueda> = emptySet(),
    val tam: Int = 48,
    val destacar: Boolean = true,
    val animar: Boolean = true,
    val sugerir: Boolean = true,
    val historial: Boolean = true,
    val internet: Boolean = false,
    /** Las que ya tienes descargadas salen arriba, en "En tu biblioteca". */
    val tuyasPrimero: Boolean = true,
) {
    val vista: VistaBusqueda get() = VistaBusqueda.de(tam)

    fun guardar(p: SharedPreferences) {
        p.edit().putString("orden", orden.joinToString(",") { it.name })
            .putStringSet("ocultas", ocultas.map { it.name }.toSet()).putInt("tam", tam)
            .putBoolean("destacar", destacar).putBoolean("animar", animar)
            .putBoolean("sugerir", sugerir).putBoolean("historial", historial).putBoolean("internet", internet)
            .putBoolean("tuyas_primero", tuyasPrimero).apply()
    }

    companion object {
        fun leer(p: SharedPreferences): OpcionesBusqueda {
            val todas = GrupoBusqueda.entries
            val orden = p.getString("orden", "").orEmpty().split(",").mapNotNull { id -> todas.find { it.name == id } }
            val ocultas = p.getStringSet("ocultas", emptySet()).orEmpty()
            return OpcionesBusqueda(
                (orden + todas).distinct(), todas.filter { it.name in ocultas }.toSet().takeIf { it.size < todas.size }.orEmpty(),
                VistaBusqueda.de(p.getInt("tam", 48)).tam, p.getBoolean("destacar", true), p.getBoolean("animar", true),
                p.getBoolean("sugerir", true), p.getBoolean("historial", true), p.getBoolean("internet", false),
                p.getBoolean("tuyas_primero", true),
            )
        }
    }
}

/** Personalizar la búsqueda: cómo se ve, qué categorías y en qué orden, y qué hace mientras escribes. */
@Composable
internal fun HojaPersonalizarBusqueda(op: OpcionesBusqueda, cambiar: (OpcionesBusqueda) -> Unit, cerrar: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    OnixSheet(onDismiss = cerrar) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OnixText("Personalizar búsqueda", size = o.text(20), color = e.texto, weight = FontWeight.Bold,
                    align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
                OnixText("Restablecer", size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold,
                    modifier = Modifier.clickableSinOnda { cambiar(OpcionesBusqueda()) }.padding(8.dp))
            }
            TituloSeccion("Vista")
            Box(Modifier.padding(horizontal = 8.dp)) {
                Seg(VistaBusqueda.entries.map { it to it.nombre }, op.vista) { cambiar(op.copy(tam = it.tam)) }
            }
            TituloSeccion("Categorías de Todo")
            op.orden.forEachIndexed { i, g ->
                val visible = g !in op.ocultas
                // Al menos una tiene que quedar a la vista.
                val puedeOcultar = !visible || op.ocultas.size < op.orden.size - 1
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OnixText(g.titulo, size = o.text(15), color = if (visible) e.texto else e.tenue, weight = FontWeight.SemiBold,
                        align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
                    for ((paso, icono) in listOf(-1 to Icons.Filled.KeyboardArrowUp, 1 to Icons.Filled.KeyboardArrowDown)) {
                        val destino = i + paso
                        val puede = destino in op.orden.indices
                        Box(Modifier.size(40.dp).clip(CircleShape).alpha(if (puede) 1f else 0.25f)
                            .clickableSinOnda {
                                if (puede) {
                                    val lista = op.orden.toMutableList()
                                    lista.add(destino, lista.removeAt(i))
                                    cambiar(op.copy(orden = lista))
                                }
                            }, contentAlignment = Alignment.Center) {
                            Icon(icono, if (paso < 0) "Subir ${g.titulo}" else "Bajar ${g.titulo}", tint = e.texto, modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.alpha(if (puedeOcultar) 1f else 0.4f)) {
                        Palanca(visible) { mostrar ->
                            if (puedeOcultar) cambiar(op.copy(ocultas = if (mostrar) op.ocultas - g else op.ocultas + g))
                        }
                    }
                }
            }
            TituloSeccion("Mientras buscas")
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Interruptor("Tus canciones primero", "Las que ya descargaste salen arriba", op.tuyasPrimero) { cambiar(op.copy(tuyasPrimero = it)) }
                Interruptor("Sugerencias mientras escribes", "De tu historial y tus canciones", op.sugerir) { cambiar(op.copy(sugerir = it)) }
                Interruptor("Guardar lo que buscas", "Tus búsquedas, lo que abriste y el texto gris que completa", op.historial) { cambiar(op.copy(historial = it)) }
                Interruptor("Sugerencias de internet", "Manda lo que escribes a YouTube (a partir de 3 letras, tras una pausa)", op.internet) { cambiar(op.copy(internet = it)) }
                Interruptor("Animaciones", null, op.animar) { cambiar(op.copy(animar = it)) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** El interruptor de [Interruptor] sin texto (para los renglones de categorías). */
@Composable
private fun Palanca(prendido: Boolean, onCambiar: (Boolean) -> Unit) {
    val e = Onix.inicio
    val fondo = if (prendido) e.acento else e.lineaFuerte
    val x = androidx.compose.animation.core.animateDpAsState(if (prendido) 20.dp else 0.dp, label = "palanca").value
    Box(Modifier.size(width = 48.dp, height = 28.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
        .background(fondo).clickableSinOnda { onCambiar(!prendido) }.padding(3.dp)) {
        Box(Modifier.offset(x = x).size(22.dp).clip(CircleShape).background(if (prendido) e.sobreAcento else e.tenue))
    }
}
