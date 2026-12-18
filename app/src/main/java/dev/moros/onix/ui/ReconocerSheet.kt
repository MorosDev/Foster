package dev.moros.onix.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.moros.onix.data.Reconocer
import dev.moros.onix.data.hayInternet
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix

private const val VUELTAS_DE_MAS = 2

private val CONSEJOS_RECONOCER = listOf(
    "Acerca el celular a la bocina",
    "Espera al coro: se reconoce mejor que el inicio",
    "Con mucho ruido o gente hablando cuesta más",
    "Las versiones en vivo o remezclas a veces no están",
)

private sealed interface Paso {
    data object SinPermiso : Paso
    data object Escuchando : Paso
    data object Buscando : Paso
    data class Encontrada(val r: Reconocer.Resultado) : Paso
    /** [consejos]: no la reconoció (no es una falla): se dan ideas para que la siguiente sí salga. */
    data class Nada(val mensaje: String, val consejos: Boolean = false) : Paso
}

/**
 * "¿Qué canción suena?": escucha 10 s con el micrófono y dice cuál es. Si no la reconoce sigue escuchando solo dos
 * veces más (cada vuelta es audio nuevo, como hace Shazam) antes de rendirse con consejos.
 */
@Composable
fun ReconocerSheet(onBuscar: (String) -> Unit, onDismiss: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val tienePermiso = { ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    val apagado = !dev.moros.onix.data.Servicio.RECONOCER.activo
    var paso by remember {
        mutableStateOf<Paso>(
            when {
                apagado -> Paso.Nada("¿Qué suena? está apagado en Ajustes → Servicios de internet")
                tienePermiso() -> Paso.Escuchando
                else -> Paso.SinPermiso
            },
        )
    }
    var avance by remember { mutableFloatStateOf(0f) }
    var intento by remember { mutableIntStateOf(0) }
    // Vueltas de más que lleva escuchando sola en este intento (0 = la primera).
    var vuelta by remember { mutableIntStateOf(0) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { paso = Paso.Escuchando; intento++ } else paso = Paso.Nada("Sin permiso del micrófono no puedo escuchar")
    }
    LaunchedEffect(Unit) { if (!apagado && !tienePermiso()) pedir.launch(Manifest.permission.RECORD_AUDIO) }

    // Solo depende del intento: si dependiera del paso, al pasar a "Buscando" se cancelaría a sí mismo.
    LaunchedEffect(intento) {
        if (paso != Paso.Escuchando) return@LaunchedEffect
        if (!hayInternet(context)) { paso = Paso.Nada("Reconocer una canción necesita internet"); return@LaunchedEffect }
        avance = 0f
        val audio = runCatching { Reconocer.grabar { avance = it } }.getOrElse {
            paso = Paso.Nada(it.message ?: "No se pudo usar el micrófono"); return@LaunchedEffect
        }
        paso = Paso.Buscando
        paso = runCatching { Reconocer.identificar(audio) }.fold(
            onSuccess = { r ->
                when {
                    r != null -> Paso.Encontrada(r)
                    vuelta < VUELTAS_DE_MAS -> { vuelta++; intento++; Paso.Escuchando }
                    else -> Paso.Nada("No la reconocí", consejos = true)
                }
            },
            onFailure = { Paso.Nada("No pude preguntarle a Shazam. Inténtalo otra vez") },
        )
    }

    OnixSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TituloSeccion("¿QUÉ CANCIÓN SUENA?")
            Spacer(Modifier.height(16.dp))
            AnimatedContent(targetState = paso, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "reconocer") { actual ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (actual) {
                        Paso.SinPermiso -> OnixText("Foster necesita el micrófono para escuchar", size = o.text(14), color = p.textSecondary)
                        Paso.Escuchando, Paso.Buscando -> {
                            Ondas(Modifier.size(160.dp))
                            Spacer(Modifier.height(16.dp))
                            OnixText(
                                when {
                                    actual != Paso.Escuchando -> "Buscando…"
                                    vuelta > 0 -> "Sigo escuchando…"
                                    else -> "Escuchando…"
                                },
                                size = o.text(16), color = p.textPrimary, weight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(4.dp))
                            OnixText(
                                when {
                                    actual != Paso.Escuchando -> "Preguntando a Shazam"
                                    vuelta > 0 -> "Aún no la reconozco · ${((1 - avance) * Reconocer.SEGUNDOS).toInt() + 1} s"
                                    else -> "Acerca el celular a la música · ${((1 - avance) * Reconocer.SEGUNDOS).toInt() + 1} s"
                                },
                                size = o.text(13), color = p.textSecondary,
                            )
                        }
                        is Paso.Encontrada -> {
                            val portada = rememberImagenRemota(actual.r.portada)
                            Box(Modifier.size(160.dp).clip(RoundedCornerShape(o.coverRadius + 2.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(o.coverRadius + 2.dp))) {
                                ImagenSuave(portada, Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.height(16.dp))
                            OnixText(actual.r.titulo, size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold, maxLines = 2)
                            Spacer(Modifier.height(4.dp))
                            OnixText(actual.r.artista, size = o.text(14), color = p.textSecondary)
                            Spacer(Modifier.height(16.dp))
                            Row(Modifier.fillMaxWidth()) {
                                BotonOpcion("Otra vez", Modifier.weight(1f)) { vuelta = 0; paso = Paso.Escuchando; intento++ }
                                Spacer(Modifier.size(8.dp))
                                BotonOpcion("Buscarla", Modifier.weight(1f), elegido = true) { onBuscar("${actual.r.artista} ${actual.r.titulo}".trim()) }
                            }
                        }
                        is Paso.Nada -> {
                            if (actual.consejos) {
                                OnixText(actual.mensaje, size = o.text(16), color = p.textPrimary, weight = FontWeight.Medium)
                                Spacer(Modifier.height(4.dp))
                                OnixText("Escuché ${Reconocer.SEGUNDOS * (VUELTAS_DE_MAS + 1)} segundos y Shazam no la encontró", size = o.text(13), color = p.textSecondary, maxLines = 2)
                                Spacer(Modifier.height(16.dp))
                                CONSEJOS_RECONOCER.forEach { c ->
                                    OnixText("· $c", size = o.text(13), color = p.textSecondary, maxLines = 2)
                                    Spacer(Modifier.height(4.dp))
                                }
                            } else {
                                OnixText(actual.mensaje, size = o.text(14), color = p.textSecondary, maxLines = 3)
                            }
                            Spacer(Modifier.height(16.dp))
                            BotonOpcion("Intentar otra vez", Modifier.fillMaxWidth()) {
                                vuelta = 0
                                if (tienePermiso()) { paso = Paso.Escuchando; intento++ } else pedir.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Círculos que se expanden y se desvanecen alrededor del ícono, mientras escucha. */
@Composable
private fun Ondas(modifier: Modifier) {
    val p = Onix.current.palette
    val t = rememberInfiniteTransition(label = "ondas")
    val fase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "fase")
    Box(modifier, contentAlignment = Alignment.Center) {
        repeat(3) { i ->
            val f = (fase + i / 3f) % 1f
            Box(
                Modifier.fillMaxSize().graphicsLayer { scaleX = 0.35f + f * 0.65f; scaleY = 0.35f + f * 0.65f; alpha = 1f - f }
                    .border(1.dp, p.textSecondary, CircleShape),
            )
        }
        Box(Modifier.size(64.dp).background(p.surface, CircleShape).border(1.dp, p.borderStrong, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.GraphicEq, null, tint = p.textPrimary, modifier = Modifier.size(28.dp))
        }
    }
}
