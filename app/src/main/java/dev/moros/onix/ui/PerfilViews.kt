package dev.moros.onix.ui

import dev.moros.onix.data.tomar

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.ArchivoOnix
import dev.moros.onix.data.PartesExportar
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.PortadasDePlaylist
import dev.moros.onix.data.nombreDeCarpeta
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Perfil (nombre y foto, solo decoración y firma) y respaldo: exportar lo que elijas
 * como archivo .onix (compartir o guardar) e importar uno.
 */
@Composable
fun PerfilSheet(
    perfil: Perfil,
    cuantasPlaylists: Int,
    onNombre: (String) -> Unit,
    onFoto: (String?) -> Unit,
    onDescripcion: (String) -> Unit = {},
    onCompartir: (PartesExportar) -> Unit,
    onGuardar: (PartesExportar) -> Unit,
    onImportar: () -> Unit,
    onDismiss: () -> Unit,
    onAjustes: (() -> Unit)? = null,
    onEstadisticas: (() -> Unit)? = null,
    onGrimorio: (() -> Unit)? = null,
    /** Solo durante el mes del aniversario: volver a ver "Tu año en Foster". */
    onTuAnio: (() -> Unit)? = null,
) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nombre by remember { mutableStateOf(perfil.nombre) }
    var descripcion by remember { mutableStateOf(perfil.descripcion) }
    LaunchedEffect(descripcion) {
        delay(500)
        if (descripcion.trim() != perfil.descripcion) onDescripcion(descripcion.trim())
    }
    var ajustes by remember { mutableStateOf(true) }
    var playlists by remember { mutableStateOf(true) }
    var conPerfil by remember { mutableStateOf(true) }
    var favoritas by remember { mutableStateOf(true) }
    val partes = PartesExportar(ajustes, playlists, conPerfil, favoritas)
    val algo = ajustes || playlists || conPerfil || favoritas

    // El nombre se guarda solo, un momento después de dejar de escribir.
    LaunchedEffect(nombre) {
        delay(500)
        if (nombre.trim() != perfil.nombre) onNombre(nombre.trim())
    }

    val elegirFoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                PortadasDePlaylist.guardar(context, uri, "perfil")?.let { nuevo ->
                    PortadasDePlaylist.borrar(context, perfil.foto)
                    onFoto(nuevo)
                }
            }
        }
    }

    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            TituloSeccion("PERFIL")
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clickableSinOnda {
                        elegirFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                ) { Avatar(perfil.copy(nombre = nombre), 72.dp) }
                Spacer(Modifier.width(o.space(2)))
                Column(Modifier.weight(1f)) {
                    OnixField(nombre, { nombre = it.tomar(30) }, "Tu nombre")
                    Spacer(Modifier.height(8.dp))
                    OnixText(
                        if (perfil.foto == null) "Toca el círculo para poner una foto" else "Quitar foto",
                        size = o.text(12),
                        color = p.textSecondary,
                        align = TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickableSinOnda {
                                if (perfil.foto != null) {
                                    PortadasDePlaylist.borrar(context, perfil.foto)
                                    onFoto(null)
                                }
                            },
                    )
                }
            }
            Box(Modifier.padding(horizontal = 8.dp).padding(top = 16.dp)) {
                OnixField(descripcion, { descripcion = it.tomar(200) }, "Sobre ti (opcional)", unaLinea = false)
            }
            OnixText(
                "Solo es decoración: tu nombre sale en tus playlists y firma lo que exportes. Lo de \"sobre ti\" no se ve en la app: viaja con lo que compartes.",
                size = o.text(12),
                color = p.textSecondary,
                align = TextAlign.Start,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
            )

            Spacer(Modifier.height(o.space(1)))
            TituloSeccion("EXPORTAR")
            Casilla("Tema y ajustes", "Tema, encabezado, portada, mini reproductor, orden…", ajustes) { ajustes = it }
            Casilla("Playlists", if (cuantasPlaylists == 1) "1 playlist, con sus portadas" else "$cuantasPlaylists playlists, con sus portadas", playlists) { playlists = it }
            Casilla("Favoritas", "Las canciones con corazón", favoritas) { favoritas = it }
            Casilla("Perfil", "Tu nombre, tu foto y lo de sobre ti", conPerfil) { conPerfil = it }
            Spacer(Modifier.height(o.space(1)))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
                BotonDialogo("Compartir", principal = algo, modifier = Modifier.weight(1f)) { if (algo) onCompartir(partes) }
                BotonDialogo("Guardar archivo", principal = false, modifier = Modifier.weight(1f)) { if (algo) onGuardar(partes) }
            }

            Spacer(Modifier.height(o.space(3)))
            TituloSeccion("IMPORTAR")
            OnixText(
                "Abre un archivo .onix (tuyo o de alguien más) o el respaldo automático de Documentos/Foster.",
                size = o.text(12),
                color = p.textSecondary,
                align = TextAlign.Start,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp),
            )
            Box(Modifier.padding(horizontal = 8.dp)) {
                BotonDialogo("Abrir archivo", principal = false, modifier = Modifier.fillMaxWidth(), onClick = onImportar)
            }
            onEstadisticas?.let {
                Spacer(Modifier.height(o.space(3)))
                TituloSeccion("TU MÚSICA")
                Box(Modifier.padding(horizontal = 8.dp)) {
                    BotonDialogo("Tus estadísticas", principal = false, modifier = Modifier.fillMaxWidth(), onClick = it)
                }
                onGrimorio?.let { g ->
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.padding(horizontal = 8.dp)) {
                        BotonDialogo("Tu Grimorio", principal = false, modifier = Modifier.fillMaxWidth(), onClick = g)
                    }
                }
                onTuAnio?.let { a ->
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.padding(horizontal = 8.dp)) {
                        BotonDialogo("Tu año en Foster", principal = false, modifier = Modifier.fillMaxWidth(), onClick = a)
                    }
                }
            }
            onAjustes?.let {
                Spacer(Modifier.height(o.space(3)))
                TituloSeccion("AJUSTES")
                Box(Modifier.padding(horizontal = 8.dp)) {
                    BotonDialogo("Abrir ajustes", principal = false, modifier = Modifier.fillMaxWidth(), onClick = it)
                }
            }
        }
    }
}

@Composable
private fun Casilla(titulo: String, detalle: String, marcada: Boolean, onChange: (Boolean) -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(
        Modifier.fillMaxWidth().clickableSinOnda { onChange(!marcada) }.padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(3.dp))
            OnixText(detalle, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(o.space(2)))
        Marca(marcada)
    }
}

/** Qué aplicar de un archivo abierto. */
@Composable
fun ImportarDialog(
    archivo: ArchivoOnix,
    onAplicar: (ajustes: Boolean, playlists: Boolean, perfil: Boolean, favoritas: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val tieneAjustes = !archivo.ajustes.isNullOrEmpty()
    val numPlaylists = archivo.playlists?.size ?: 0
    val tienePerfil = archivo.perfil != null
    var ajustes by remember { mutableStateOf(tieneAjustes) }
    var playlists by remember { mutableStateOf(numPlaylists > 0) }
    // El perfil de otra persona no reemplaza el tuyo a menos que lo marques.
    var perfil by remember { mutableStateOf(false) }
    val numFavoritas = archivo.favoritas?.size ?: 0
    var favoritas by remember { mutableStateOf(numFavoritas > 0) }

    OnixDialog(onDismiss) {
        OnixText("Importar", size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        if (archivo.creador.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            OnixText("Hecho por ${archivo.creador}", size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        // Lo que esa persona escribió "sobre ti" en su perfil.
        archivo.perfil?.descripcion?.takeIf { it.isNotBlank() }?.let { d ->
            Spacer(Modifier.height(8.dp))
            OnixText("“$d”", size = o.text(14), color = p.textPrimary, align = TextAlign.Start, maxLines = 6, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(o.space(1)))
        if (tieneAjustes) Casilla("Tema y ajustes", "Reemplaza los tuyos", ajustes) { ajustes = it }
        if (numPlaylists > 0) {
            Casilla("Playlists", "$numPlaylists · se suman a las tuyas; se saltan las que ya tienes", playlists) { playlists = it }
        }
        if (numFavoritas > 0) Casilla("Favoritas", "$numFavoritas · se suman a las tuyas", favoritas) { favoritas = it }
        if (tienePerfil) Casilla("Perfil", "Reemplaza tu nombre y foto", perfil) { perfil = it }
        if (!tieneAjustes && numPlaylists == 0 && !tienePerfil && numFavoritas == 0) {
            OnixText("Este archivo no trae nada que importar.", size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(o.space(3)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
            BotonDialogo("Cancelar", principal = false, modifier = Modifier.weight(1f), onClick = onDismiss)
            BotonDialogo("Importar", principal = true, modifier = Modifier.weight(1f)) {
                if (ajustes || playlists || perfil || favoritas) onAplicar(ajustes, playlists, perfil, favoritas)
            }
        }
    }
}

/** Sugerencia en la sección de playlists: "REAL ☁️ · carpeta · 40 canciones" [Crear] [×]. */
@Composable
fun CarpetaSugerida(carpeta: String, cantidad: Int, onCrear: () -> Unit, onIgnorar: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.coverRadius + 2.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).border(1.dp, p.borderStrong, forma), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Folder, null, tint = p.textSecondary)
        }
        Spacer(Modifier.width(o.space(2)))
        Column(Modifier.weight(1f)) {
            OnixText(nombreDeCarpeta(carpeta), size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(3.dp))
            OnixText("Carpeta · ${cuantas(cantidad)}", size = o.text(13), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        Box(
            Modifier
                .height(32.dp)
                .border(1.dp, p.textPrimary, RoundedCornerShape(16.dp))
                .clickableSinOnda(onCrear)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Check, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                OnixText("Crear", size = o.text(13), color = p.textPrimary, weight = FontWeight.SemiBold)
            }
        }
        ControlSlot(size = 40, onClick = onIgnorar) {
            Icon(Icons.Filled.Close, "No crear", tint = p.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

