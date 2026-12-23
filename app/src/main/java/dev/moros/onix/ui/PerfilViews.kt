package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import dev.moros.onix.data.tomar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.inicio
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
 * Perfil en pantalla completa: tu foto, tu nombre (se guarda solo), tus números, lo tuyo (estadísticas, Grimorio, tu año)
 * y el respaldo: elegir qué va en un archivo .foster para guardarlo o compartirlo, e importar uno. Mismo estilo que
 * Ajustes. Se llega desde el menú de tu foto o desde Ajustes.
 */
@Composable
fun PerfilPantalla(
    perfil: Perfil,
    cuantasPlaylists: Int,
    cuantasCanciones: Int,
    /** Lo escuchado en total; null mientras se calcula. */
    escuchadoMs: Long?,
    onNombre: (String) -> Unit,
    onFoto: (String?) -> Unit,
    onDescripcion: (String) -> Unit,
    onCompartir: (PartesExportar) -> Unit,
    onGuardar: (PartesExportar) -> Unit,
    onImportar: () -> Unit,
    onBack: () -> Unit,
    onEstadisticas: () -> Unit,
    onGrimorio: () -> Unit,
    /** Solo durante el mes del aniversario: volver a ver "Tu año en Foster". */
    onTuAnio: (() -> Unit)? = null,
) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nombre by remember { mutableStateOf(perfil.nombre) }
    var descripcion by remember { mutableStateOf(perfil.descripcion) }
    // Lo escrito se guarda solo, un momento después de dejar de escribir.
    LaunchedEffect(nombre) {
        delay(500)
        if (nombre.trim() != perfil.nombre) onNombre(nombre.trim())
    }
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

    // Entra con el mismo fundido corto de las páginas de Ajustes.
    val entrada = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { entrada.animateTo(1f, androidx.compose.animation.core.tween(250, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
    BackHandler(onBack = onBack)
    ConLetraElegida {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = entrada.value
                translationX = (1f - entrada.value) * 32.dp.toPx()
            }.background(e.fondo).clickableSinOnda {},
        ) {
            PaginaAjuste("Perfil", onAtras = onBack, tituloGrande = false, umbralDp = 160) {
                // Foto, nombre y para qué sirve
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(104.dp).clickableSinOnda {
                            elegirFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    ) {
                        Box(Modifier.fillMaxSize().border(2.dp, e.texto, CircleShape).padding(4.dp)) {
                            Avatar(perfil.copy(nombre = nombre), 96.dp)
                        }
                        Box(
                            Modifier.align(Alignment.BottomEnd).size(32.dp).clip(CircleShape).background(e.fondo).padding(3.dp)
                                .clip(CircleShape).background(e.texto),
                            contentAlignment = Alignment.Center,
                        ) { Icon(IconosAjustes.lapiz, "Cambiar foto", tint = e.fondo, modifier = Modifier.size(16.dp)) }
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (nombre.isEmpty()) {
                            OnixText("Tu nombre", size = o.text(26), color = e.tenue, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
                        }
                        BasicTextField(
                            nombre, { nombre = it.tomar(30) }, singleLine = true, cursorBrush = SolidColor(e.texto),
                            textStyle = TextStyle(color = e.texto, fontSize = o.text(26), fontWeight = FontWeight.ExtraBold,
                                fontFamily = o.bodyFont, textAlign = TextAlign.Center, letterSpacing = (-0.4).sp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    OnixText("Sale en tus playlists y firma lo que exportes", size = o.text(13), color = e.tenue, maxLines = 2)
                    if (perfil.foto != null) {
                        OnixText("Quitar foto", size = o.text(13), color = e.texto, weight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp).clickableSinOnda {
                                PortadasDePlaylist.borrar(context, perfil.foto)
                                onFoto(null)
                            }.padding(vertical = 6.dp, horizontal = 8.dp))
                    }
                }
                Caja {
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        if (descripcion.isEmpty()) OnixText("Sobre ti (opcional)", size = o.text(15), color = e.tenue, align = TextAlign.Start)
                        BasicTextField(
                            descripcion, { descripcion = it.tomar(200) }, cursorBrush = SolidColor(e.texto),
                            textStyle = TextStyle(color = e.texto, fontSize = o.text(15), fontFamily = o.bodyFont),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    NotaA("No se ve en la app: viaja con lo que compartes.")
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CifraPerfil(miles(cuantasCanciones), if (cuantasCanciones == 1) "canción" else "canciones", Modifier.weight(1f))
                    CifraPerfil(escuchadoMs?.let { horas(it) } ?: "…", "escuchadas", Modifier.weight(1f))
                    CifraPerfil("$cuantasPlaylists", if (cuantasPlaylists == 1) "playlist" else "playlists", Modifier.weight(1f))
                }

                Sec("Tu música")
                Grupo {
                    Renglon(IconosAjustes.stats, "Tus estadísticas", "Lo que más escuchas, por mes y por año", onClick = onEstadisticas)
                    Separador()
                    Renglon(IconosAjustes.grimorio, "Tu Grimorio", "Páginas, sellos y recuerdos", onClick = onGrimorio)
                    onTuAnio?.let {
                        Separador()
                        Renglon(IconosAjustes.anio, "Tu año en Foster", "Solo en diciembre", onClick = it)
                    }
                }

                Sec("Respaldo")
                Caja {
                    NotaA("Se guarda solo en Documentos/Foster. Para llevártelo a otro celular o pasárselo a alguien, elige qué va y guarda un archivo.", arriba = false)
                    Spacer(Modifier.height(16.dp))
                    Interruptor("Tema y ajustes", "Tema, orden y cómo pasa entre canciones", ajustes) { ajustes = it }
                    Spacer(Modifier.height(16.dp))
                    Interruptor("Playlists", if (cuantasPlaylists == 1) "1 playlist, con sus portadas" else "$cuantasPlaylists playlists, con sus portadas", playlists) { playlists = it }
                    Spacer(Modifier.height(16.dp))
                    Interruptor("Favoritas", "Las canciones con corazón", favoritas) { favoritas = it }
                    Spacer(Modifier.height(16.dp))
                    Interruptor("Perfil", "Tu nombre, tu foto y lo de sobre ti", conPerfil) { conPerfil = it }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotonPerfil("Guardar archivo", blanco = true, activo = algo, modifier = Modifier.weight(1f)) { onGuardar(partes) }
                        BotonPerfil("Compartir", blanco = false, activo = algo, modifier = Modifier.weight(1f)) { onCompartir(partes) }
                    }
                }

                Sec("Importar")
                Grupo {
                    Renglon(IconosAjustes.abrir, "Abrir un archivo .foster", "Tuyo, de alguien más o el respaldo automático", onClick = onImportar)
                }
            }
        }
    }
}

@Composable
private fun CifraPerfil(numero: String, etiqueta: String, modifier: Modifier) {
    val e = Onix.inicio
    Column(modifier.tarjeta(RoundedCornerShape(16.dp)).padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText(numero, size = Onix.current.text(20), color = e.texto, weight = FontWeight.ExtraBold, maxLines = 1)
        OnixText(etiqueta, size = Onix.current.text(12), color = e.tenue, maxLines = 1)
    }
}

@Composable
private fun BotonPerfil(texto: String, blanco: Boolean, activo: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        modifier.height(48.dp).graphicsLayer { alpha = if (activo) 1f else 0.4f }.clip(RoundedCornerShape(24.dp))
            .background(if (blanco) e.texto else e.linea).clickableSinOnda { if (activo) onClick() },
        contentAlignment = Alignment.Center,
    ) {
        OnixText(texto, size = Onix.current.text(14), color = if (blanco) e.fondo else e.texto, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** 1284 → "1 284" (como se escribe en México con espacio fino). */
private fun miles(n: Int): String = "%,d".format(java.util.Locale.US, n).replace(',', ' ')

private fun horas(ms: Long): String {
    val h = ms / 3_600_000L
    return if (h >= 1) "${miles(h.toInt())} h" else "${ms / 60_000L} min"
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
    val o = Onix.hoja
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

