package dev.moros.onix.ui

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Letras
import dev.moros.onix.data.Letras.Letra
import dev.moros.onix.data.Song
import dev.moros.onix.data.TraduccionLetra
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** [letra] es la que se ve, con la traducción intercalada si está puesta; [original], la de la canción. */
internal class Traduccion(val letra: Letra?, val boton: String?, val original: Letra? = letra, val alternar: () -> Unit)

@Composable
internal fun recordarTraduccion(song: Song?, original: Letra?): Traduccion {
    if (song == null || original == null) return Traduccion(original, null) {}
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bloques = remember(original) { TraduccionLetra.bloques(original) }
    var menu by remember(song.id) { mutableStateOf(false) }
    var completa by remember(song.id, original) { mutableStateOf(false) }
    var editar by remember(song.id, original) { mutableStateOf(false) }
    var activa by remember(song.id, original) { mutableStateOf(false) }
    var cambios by remember(song.id, original) { mutableStateOf(emptyMap<Int, String>()) }
    var actualizando by remember(song.id) { mutableStateOf(false) }
    val vista = remember(original, activa, cambios) {
        if (activa) TraduccionLetra.intercalar(original, cambios) else original
    }
    if (menu) AlertDialog(
        onDismissRequest = { menu = false },
        title = { Text("Opciones de letra") },
        text = {
            Column {
                if (bloques.isNotEmpty()) {
                    if (cambios.isNotEmpty()) TextButton(onClick = { activa = !activa; menu = false }) {
                        Text(if (activa) "Solo original" else "Ver ambas versiones")
                    }
                    TextButton(onClick = { completa = false; menu = false; editar = true }) {
                        Text(if (cambios.isEmpty()) "Traducir por estrofas" else "Editar traducción")
                    }
                    if (bloques.size > 1 && cambios.isEmpty()) TextButton(onClick = {
                        completa = true; menu = false; editar = true
                    }) { Text("Traducir la letra completa") }
                }
                TextButton(enabled = !actualizando, onClick = {
                    menu = false
                    actualizando = true
                    scope.launch {
                        try {
                            val nueva = Letras.de(context, song, actualizar = true)
                            val aviso = when (nueva) {
                                Letra.NoHay, Letra.NoSePudo -> "No se pudo actualizar. Se conserva la copia anterior si existe."
                                else -> if (nueva == original) "La letra sigue igual" else "Letra actualizada"
                            }
                            Toast.makeText(context, aviso, Toast.LENGTH_SHORT).show()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            Toast.makeText(context, "No se pudo actualizar la letra", Toast.LENGTH_SHORT).show()
                        } finally { actualizando = false }
                    }
                }) { Text("Actualizar letra") }
            }
        },
        confirmButton = { TextButton(onClick = { menu = false }) { Text("Cerrar") } },
    )
    if (editar && bloques.isNotEmpty()) key(song.id, original) {
        EditorTraduccion(if (completa) listOf(bloques.flatten()) else bloques, cambios, { mapa -> cambios = mapa; activa = mapa.isNotEmpty() }, { editar = false })
    }
    return Traduccion(vista, if (actualizando) "Buscando…" else "Letra ⋯", original) { menu = true }
}

@Composable
private fun EditorTraduccion(
    bloques: List<List<TraduccionLetra.Verso>>,
    cambios: Map<Int, String>,
    aplicar: (Map<Int, String>) -> Unit,
    cerrar: () -> Unit,
) {
    val context = LocalContext.current
    var pagina by remember { mutableIntStateOf(0) }
    val grupo = bloques[pagina]
    val fuente = grupo.joinToString("\n") { it.texto }
    val inicial = grupo.mapNotNull { cambios[it.indice] }.joinToString("\n")
    var texto by remember(pagina) { mutableStateOf(inicial) }
    val alineado = remember(texto, pagina) { TraduccionLetra.alinear(grupo, texto) }
    val lanzar = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val respuesta = result.data?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        if (result.resultCode == Activity.RESULT_OK && !respuesta.isNullOrBlank()) texto = respuesta.take(16000)
        else Toast.makeText(context, "Puedes pegar aquí la traducción de tu app", Toast.LENGTH_SHORT).show()
    }
    val modificado = texto != inicial
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(if (bloques.size == 1) "Traducir letra" else "Estrofa " + (pagina + 1) + " de " + bloques.size) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(fuente, modifier = Modifier.heightIn(max = 152.dp).verticalScroll(rememberScrollState()))
                }
                Text("Solo la app que elijas recibirá este fragmento. Puede usar internet. Los cambios se conservan mientras ves esta canción.", fontSize = 13.sp)
                if (fuente.length <= 8000) Row {
                    TextButton(onClick = {
                        val pedido = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                            .putExtra(Intent.EXTRA_PROCESS_TEXT, fuente)
                            .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
                        runCatching { lanzar.launch(Intent.createChooser(pedido, "Elegir traductor")) }.onFailure {
                            Toast.makeText(context, "Usa el campo para escribir o pegar tu versión", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Elegir traductor") }
                    TextButton(onClick = {
                        val enviar = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, fuente)
                        runCatching { context.startActivity(Intent.createChooser(enviar, "Compartir con el traductor")) }
                            .onFailure { Toast.makeText(context, "No se pudo compartir", Toast.LENGTH_SHORT).show() }
                    }) { Text("Compartir") }
                } else Text("Para enviar menos texto, usa la opción por estrofas.")
                OutlinedTextField(value = texto, onValueChange = { texto = it.take(16000) },
                    label = { Text("Pega o ajusta tu versión") }, modifier = Modifier.fillMaxWidth(),
                    minLines = 3, maxLines = 10, isError = texto.isNotBlank() && alineado == null)
                Text("Mantén " + grupo.size + " líneas para conservar la sincronía.", fontSize = 13.sp)
                if (bloques.size > 1) Row {
                    TextButton(enabled = pagina > 0 && !modificado, onClick = { pagina-- }) { Text("Anterior") }
                    TextButton(enabled = pagina < bloques.lastIndex && !modificado, onClick = { pagina++ }) { Text("Siguiente") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = alineado != null || (texto.isBlank() && inicial.isNotBlank()), onClick = {
                aplicar((cambios - grupo.map { it.indice }.toSet()) + alineado.orEmpty())
                if (pagina < bloques.lastIndex) pagina++ else cerrar()
            }) { Text(if (texto.isBlank() && inicial.isNotBlank()) "Quitar" else "Aplicar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cerrar") } },
    )
}

@Composable
internal fun LetraConTraduccion(song: Song?, letra: Letra?, color: Color, contenido: @Composable (Letra?) -> Unit) {
    val traduccion = recordarTraduccion(song, letra)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        traduccion.boton?.let {
            OnixText(it, size = 14.sp, color = color,
                modifier = Modifier.clickableSinOnda(traduccion.alternar).padding(horizontal = 16.dp, vertical = 12.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { contenido(traduccion.letra) }
    }
}
