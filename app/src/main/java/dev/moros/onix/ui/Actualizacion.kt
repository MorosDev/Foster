package dev.moros.onix.ui

import android.widget.Toast
import android.app.AlertDialog
import android.widget.EditText
import android.text.InputType
import dev.moros.onix.data.LabCredencial
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.moros.onix.data.Actualizaciones
import dev.moros.onix.theme.BIENVENIDA
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch
import java.io.File

private enum class Fase { AVISO, BAJANDO, LISTA, ERROR }

/**
 * Revisa al abrir (máx. 1 vez al día) si hay una versión nueva en los Releases de Foster y, si la hay,
 * muestra la hoja con sus notas. [revisarAhora] sube cada vez que en Ajustes tocan
 * "Buscar actualización" (revisión forzada, con aviso si no hay nada).
 */
@Composable
fun AvisoActualizacion(revisarAhora: Int) {
    val context = LocalContext.current
    var nueva by remember { mutableStateOf<Actualizaciones.Nueva?>(null) }

    LaunchedEffect(Unit) {
        val n = Actualizaciones.buscar(context)
        if (n == null) Actualizaciones.limpiar(context)
        nueva = n
    }
    val scopeRevision = rememberCoroutineScope()
    val lab = context.packageName.endsWith(".lab")
    val lifecycle = LocalLifecycleOwner.current
    var ultimaRevision by remember { mutableStateOf(System.currentTimeMillis()) }
    DisposableEffect(lifecycle, lab) {
        val obs = LifecycleEventObserver { _, e ->
            if (lab && e == Lifecycle.Event.ON_RESUME && System.currentTimeMillis() - ultimaRevision > 60_000) {
                ultimaRevision = System.currentTimeMillis()
                scopeRevision.launch {
                    Actualizaciones.buscar(context)?.let { nueva = it }
                }
            }
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(revisarAhora) {
        if (revisarAhora == 0) return@LaunchedEffect
        // Pedir el token solo si no hay o si GitHub lo rechazó; cualquier otra falla (sin red, GitHub caído) es "No pude revisar".
        if (lab && (LabCredencial.leer(context) == null || Actualizaciones.tokenRechazado)) {
            val campo = EditText(context).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; hint = "github_pat_…"; setSingleLine(true) }
            AlertDialog.Builder(context).setTitle("Acceso privado de Foster Lab")
                .setMessage("Usa un token fine-grained de GitHub limitado a On-x, con Contents: Read-only para leer Releases. Se guarda cifrado en este dispositivo.")
                .setView(campo).setNegativeButton("Cancelar", null)
                .setNeutralButton("Quitar acceso") { _, _ -> LabCredencial.borrar(context) }
                .setPositiveButton("Conectar") { _, _ ->
                    val token = campo.text.toString().trim()
                    campo.text.clear()
                    if (!token.startsWith("github_pat_") || !LabCredencial.guardar(context, token)) {
                        Toast.makeText(context, "No se pudo guardar el token", Toast.LENGTH_SHORT).show()
                    } else scopeRevision.launch {
                        nueva = Actualizaciones.buscar(context, forzar = true)
                        if (nueva == null) Toast.makeText(context, if (Actualizaciones.ultimaFallo) "Revisa el token o la conexión" else "Ya tienes la versión más nueva", Toast.LENGTH_SHORT).show()
                    }
                }.show()
            return@LaunchedEffect
        }
        val n = Actualizaciones.buscar(context, forzar = true)
        if (n == null) {
            val texto = if (Actualizaciones.ultimaFallo) "No pude revisar: ¿hay internet?" else "Ya tienes la versión más nueva"
            Toast.makeText(context, texto, Toast.LENGTH_SHORT).show()
        }
        nueva = n
    }

    val n = nueva ?: return
    HojaActualizacion(n, onCerrar = { nueva = null })
}

@Composable
private fun HojaActualizacion(nueva: Actualizaciones.Nueva, onCerrar: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fase by remember { mutableStateOf(Fase.AVISO) }
    var avance by remember { mutableFloatStateOf(0f) }
    var apk by remember { mutableStateOf<File?>(null) }
    var esperandoPermiso by remember { mutableStateOf(false) }

    fun instalar() {
        val archivo = apk ?: return
        if (!Actualizaciones.puedeInstalar(context)) {
            esperandoPermiso = true
            Toast.makeText(context, "Permite que Foster instale apps y regresa", Toast.LENGTH_LONG).show()
            Actualizaciones.pedirPermisoInstalar(context)
            return
        }
        if (!Actualizaciones.instalar(context, archivo)) fase = Fase.ERROR
    }

    // Al volver de la pantalla de "instalar apps desconocidas": si ya lo permitió, sigue solo.
    val dueno = LocalLifecycleOwner.current
    DisposableEffect(dueno) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME && esperandoPermiso) {
                esperandoPermiso = false
                if (Actualizaciones.puedeInstalar(context)) instalar()
            }
        }
        dueno.lifecycle.addObserver(obs)
        onDispose { dueno.lifecycle.removeObserver(obs) }
    }

    fun bajar() {
        fase = Fase.BAJANDO
        avance = 0f
        scope.launch {
            val f = Actualizaciones.descargar(context, nueva) { avance = it }
            if (f == null) { fase = Fase.ERROR; return@launch }
            apk = f
            fase = Fase.LISTA
            instalar()
        }
    }

    OnixSheet(onDismiss = { if (fase != Fase.BAJANDO) onCerrar() }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            OnixText(
                "Hay una versión nueva",
                size = o.text(20), color = p.textPrimary, weight = FontWeight.ExtraBold, align = TextAlign.Start,
            )
            Spacer(Modifier.height(4.dp))
            val mb = if (nueva.tamano > 0) " · %.0f MB".format(nueva.tamano / 1_048_576f) else ""
            OnixText(
                "Foster ${nueva.version}$mb",
                size = o.text(14), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false,
            )
            if (nueva.notas.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                    OnixText(
                        nueva.notas,
                        size = o.text(14), color = p.textPrimary, align = TextAlign.Start, maxLines = 200, numerosFijos = false,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            when (fase) {
                Fase.AVISO -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonPermiso("Actualizar", principal = true, modifier = Modifier.weight(1f), onClick = ::bajar)
                    BotonPermiso("Ahora no", principal = false, modifier = Modifier.weight(1f), onClick = onCerrar)
                }
                Fase.BAJANDO -> BarraBajando(avance)
                Fase.LISTA -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonPermiso("Instalar", principal = true, modifier = Modifier.weight(1f), onClick = ::instalar)
                    BotonPermiso("Después", principal = false, modifier = Modifier.weight(1f), onClick = onCerrar)
                }
                Fase.ERROR -> {
                    OnixText(
                        "No se pudo bajar. Revisa tu internet e inténtalo otra vez.",
                        size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 2,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotonPermiso("Reintentar", principal = true, modifier = Modifier.weight(1f), onClick = ::bajar)
                        BotonPermiso("Ahora no", principal = false, modifier = Modifier.weight(1f), onClick = onCerrar)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BarraBajando(avance: Float) {
    val o = Onix.current
    val p = o.palette
    val visto by animateFloatAsState(avance, label = "bajando")
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(p.borderStrong)) {
            Box(Modifier.fillMaxWidth(visto).fillMaxHeight().clip(CircleShape).background(Onix.inicio.acento))
        }
        Spacer(Modifier.height(8.dp))
        OnixText(
            "Bajando… ${(avance * 100).toInt()} %",
            size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false,
        )
        Spacer(Modifier.height(16.dp))
    }
}
