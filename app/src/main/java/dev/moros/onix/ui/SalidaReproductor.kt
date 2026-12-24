package dev.moros.onix.ui

import android.content.Context
import android.content.Intent
import android.media.MediaRouter2
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Ecualizador
import dev.moros.onix.playback.EstadoSalida
import dev.moros.onix.playback.PerfilPorSalida
import dev.moros.onix.playback.SalidaAudio
import dev.moros.onix.playback.TipoSalida
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.reproductor
import dev.moros.onix.theme.TonoReproductor
import kotlinx.coroutines.delay

internal enum class VistaSalida(val titulo: String) {
    AUTO("Automático"), NOMBRE("Nombre"), ICONO("Icono");

    fun mostrarNombre(conLetra: Boolean, aviso: Boolean) =
        aviso || this == NOMBRE || (this == AUTO && !conLetra)

    companion object {
        val actual = mutableStateOf(AUTO)
        private fun prefs(c: Context) = c.getSharedPreferences("reproductor", Context.MODE_PRIVATE)

        fun cargar(c: Context) {
            val guardada = prefs(c).getString("vista_salida", null)
            actual.value = entries.find { it.name == guardada } ?: AUTO
        }

        fun poner(c: Context, vista: VistaSalida) {
            actual.value = vista
            prefs(c).edit().putString("vista_salida", vista.name).apply()
        }
    }
}

private fun icono(tipo: TipoSalida?, salida: SalidaAudio? = null): ImageVector = when {
    salida?.externa == false -> Icons.Outlined.Smartphone
    tipo == TipoSalida.AUDIFONOS -> Icons.Outlined.Headphones
    tipo == TipoSalida.BOCINA -> Icons.Outlined.Speaker
    tipo == TipoSalida.AUTOMOVIL -> Icons.Outlined.DirectionsCar
    salida?.clave?.startsWith("bt:") == true -> Icons.Outlined.Bluetooth
    else -> Icons.Outlined.Devices
}

@Composable
internal fun iconoDeSalida(s: SalidaAudio?): ImageVector {
    val a by Ecualizador.ajustes.collectAsState()
    return icono(s?.tipo(a), s)
}

@Composable
internal fun CapsulaSalida(tono: TonoReproductor, conLetra: Boolean = false, soloIcono: Boolean = false, abrir: () -> Unit) {
    val o = Onix.current
    val salida by EstadoSalida.actual.collectAsState()
    val a by Ecualizador.ajustes.collectAsState()
    val s = salida
    val vista by VistaSalida.actual
    // El aviso pertenece a la conexión. Al cambiar de canción o reabrir la pantalla se conserva el plazo.
    val cambio = EstadoSalida.cambioMs
    var aviso by remember(cambio) { mutableStateOf(s != null && SystemClock.elapsedRealtime() - cambio < 3_000L) }
    LaunchedEffect(cambio) {
        if (aviso) {
            delay(cambio + 3_000L - SystemClock.elapsedRealtime())
            aviso = false
        }
    }
    val texto = !soloIcono && s != null && vista.mostrarNombre(conLetra, aviso)
    val dosLineas = aviso && with(LocalDensity.current) { (o.text(11).toDp() + o.text(14).toDp()) * 1.3f <= 44.dp }
    val descripcion = if (s == null) "Salida de audio" else "Salida de audio, ${s.nombre}"
    val ligero = quieto()
    Row(
        Modifier.height(48.dp).clip(CircleShape).background(tono.pildora)
            .border(1.dp, tono.pildoraBorde, CircleShape)
            .clickableSinOnda(abrir)
            .clearAndSetSemantics {
                contentDescription = descripcion
                role = Role.Button
            }
            .then(if (ligero) Modifier else Modifier.animateContentSize(tween(260), Alignment.CenterStart))
            .then(if (texto && aviso) Modifier.widthIn(max = 248.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(icono(s?.tipo(a), s), null, tint = Onix.reproductor.tinta, modifier = Modifier.size(24.dp))
        }
        if (texto) {
            Column(Modifier.weight(1f, fill = aviso)) {
                if (dosLineas) OnixText("Escuchando en", o.text(11), Onix.reproductor.tenue)
                OnixText(s.nombre, o.text(14), Onix.reproductor.tinta, weight = FontWeight.SemiBold, numerosFijos = false)
            }
            Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.padding(start = 8.dp, end = 16.dp).size(16.dp), tint = Onix.reproductor.tenue)
        }
    }
}

private enum class PaginaSalida(val titulo: String) {
    INICIO("Salida de audio"), TIPO("Tipo de dispositivo"), PERFIL("Perfil de sonido")
}

@Composable
internal fun HojaSalida(sonando: Boolean, cerrar: () -> Unit) {
    val context = LocalContext.current
    val salida by EstadoSalida.actual.collectAsState()
    val s = salida
    val a by Ecualizador.ajustes.collectAsState()
    var pagina by rememberSaveable(s?.clave) { mutableStateOf(PaginaSalida.INICIO) }
    OnixSheet(cerrar) {
        val o = Onix.current
        val p = o.palette
        val tipo = s?.tipo(a)
        val perfil = s?.let { a.porSalida[it.clave] }
        val volver = { pagina = PaginaSalida.INICIO }
        androidx.activity.compose.BackHandler(enabled = pagina != PaginaSalida.INICIO, onBack = volver)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (pagina != PaginaSalida.INICIO) {
                IconButton(onClick = volver) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver", tint = p.textPrimary) }
            }
            OnixText(pagina.titulo, o.text(20), p.textPrimary, Modifier.weight(1f), weight = FontWeight.Bold,
                align = TextAlign.Start, maxLines = 2)
            TextButton(onClick = cerrar) { OnixText("Listo", o.text(15), p.textPrimary, weight = FontWeight.SemiBold) }
        }
        key(pagina, s?.clave) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) opciones@{
                Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).background(p.background, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(icono(tipo, s), null, Modifier.size(28.dp), tint = p.textPrimary)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        OnixText(s?.nombre ?: "Sin salida detectada", o.text(18), p.textPrimary,
                            weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 2)
                        NotaSalida(if (s == null) "Reproduce una canción para identificarla."
                            else s.conexion() + if (sonando) " · En uso" else " · Última salida")
                    }
                }
                if (pagina == PaginaSalida.INICIO) {
                    GrupoSalida {
                        OpcionSalida(Icons.Outlined.Devices, "Cambiar salida",
                            if (Build.VERSION.SDK_INT >= 34) "Selector de Android" else "Ajustes de Android") {
                            cambiarSalidaAndroid(context)
                        }
                    }
                }
                if (s == null) return@opciones
                when (pagina) {
                    PaginaSalida.INICIO -> {
                        Spacer(Modifier.height(16.dp))
                        TituloSeccion("Foster Audio")
                        GrupoSalida {
                            if (s.externa) {
                                val modo = if (s.manual(a) == null) "Automático" else "Manual"
                                OpcionSalida(icono(tipo, s), "Tipo de dispositivo", "${tipo?.titulo ?: "Sin identificar"} · $modo") {
                                    pagina = PaginaSalida.TIPO
                                }
                            }
                            OpcionSalida(Icons.Outlined.Equalizer, "Perfil de sonido", perfil ?: "Sin perfil") {
                                pagina = PaginaSalida.PERFIL
                            }
                        }
                        val recordar = a.salidaTemporal != s.clave
                        Row(Modifier.fillMaxWidth().toggleable(recordar, role = Role.Switch) { guardar ->
                            Ecualizador.cambiar(context) { it.copy(salidaTemporal = if (guardar) null else s.clave) }
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OnixText("Recordar en este dispositivo", o.text(15), p.textPrimary, Modifier.weight(1f),
                                weight = FontWeight.Medium, align = TextAlign.Start, maxLines = 2)
                            Switch(checked = recordar, onCheckedChange = null)
                        }
                        if (!recordar) NotaSalida("Al cambiar de salida se olvidarán el tipo y el perfil de este dispositivo.")
                        if (s.externa) NotaSalida(if (tipo == null)
                            "Foster no reconoce el tipo. La mezcla para audífonos queda desactivada."
                            else "El tipo ajusta los efectos de Foster. El audio sigue en la misma salida.")
                    }
                    PaginaSalida.TIPO -> {
                        GrupoSalida {
                            val manual = s.manual(a)
                            OpcionSalida(Icons.Outlined.AutoAwesome, "Automático", s.detectado?.titulo ?: "Sin identificar", manual == null) {
                                Ecualizador.cambiar(context) { s.elegir(it, null) }
                                volver()
                            }
                            TipoSalida.entries.forEach { t ->
                                OpcionSalida(icono(t), t.titulo, marcada = manual == t) {
                                    Ecualizador.cambiar(context) { s.elegir(it, t) }
                                    volver()
                                }
                            }
                        }
                        NotaSalida("Si Android identifica mal la salida, elige cómo debe tratarla Foster.")
                    }
                    PaginaSalida.PERFIL -> {
                        GrupoSalida {
                            OpcionSalida(Icons.Outlined.Equalizer, "Sin perfil", marcada = perfil == null) {
                                if (perfil != null) PerfilPorSalida.asignar(context, s, null)
                                volver()
                            }
                            a.perfiles.forEach { guardado ->
                                OpcionSalida(Icons.Outlined.Equalizer, guardado.nombre, marcada = guardado.nombre == perfil) {
                                    if (perfil != guardado.nombre) PerfilPorSalida.asignar(context, s, guardado.nombre)
                                    volver()
                                }
                            }
                        }
                        if (a.perfiles.isEmpty()) NotaSalida("Guarda un perfil en el estudio de Foster Audio para elegirlo aquí.")
                    }
                }
            }
        }
    }
}

@Composable
private fun GrupoSalida(contenido: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Onix.current.palette.background), content = contenido)
}

@Composable
private fun NotaSalida(texto: String) {
    val o = Onix.current
    OnixText(texto, o.text(13), o.palette.textSecondary, Modifier.padding(vertical = 4.dp), align = TextAlign.Start, maxLines = 4)
}

@Composable
private fun OpcionSalida(icono: ImageVector, nombre: String, detalle: String? = null, marcada: Boolean? = null, tocar: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val accion = if (marcada == null) Modifier.clickableSinOnda(tocar)
        else Modifier.selectable(marcada, role = Role.RadioButton, onClick = tocar)
    Row(Modifier.fillMaxWidth().then(accion).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icono, null, tint = p.textPrimary)
        Column(Modifier.weight(1f)) {
            OnixText(nombre, o.text(15), p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 2)
            if (detalle != null) NotaSalida(detalle)
        }
        if (marcada != false) Icon(if (marcada == true) Icons.Outlined.Check else Icons.Outlined.ChevronRight, null, tint = p.textPrimary)
    }
}

private fun SalidaAudio.conexion() = when {
    clave.startsWith("bt:") -> "Bluetooth"
    clave.startsWith("usb:") -> "USB"
    clave == "cable" -> "Cable"
    !externa -> "Celular"
    else -> "Audio externo"
}

private fun cambiarSalidaAndroid(context: Context) {
    if (Build.VERSION.SDK_INT >= 34 && runCatching {
            MediaRouter2.getInstance(context).showSystemOutputSwitcher()
        }.getOrDefault(false)) return
    for (accion in listOf(Settings.ACTION_BLUETOOTH_SETTINGS, Settings.ACTION_SOUND_SETTINGS)) {
        if (runCatching { context.startActivity(Intent(accion)) }.isSuccess) return
    }
    Toast.makeText(context, "Abre los ajustes de sonido de Android para cambiar la salida.", Toast.LENGTH_LONG).show()
}
