package dev.moros.onix.ui

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Song
import dev.moros.onix.data.Tonos
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * "Usar como tono": eliges el pedazo (dos marcas sobre la canción, máx. 40 s), lo escuchas, eliges si es de
 * llamada, notificación o alarma, y se guarda en los tonos del celular. Después se puede poner de una vez (con el
 * permiso de Android) o elegirlo en los ajustes de sonido.
 */
@Composable
fun TonoSheet(song: Song, onPausarMusica: () -> Unit, onDismiss: () -> Unit, recorteLibre: Boolean = false) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val duracion = song.durationMs.coerceAtLeast(1L)
    var desde by remember { mutableLongStateOf(0L) }
    var hasta by remember { mutableLongStateOf(minOf(30_000L, duracion)) }
    var tipo by remember { mutableStateOf(Tonos.Tipo.LLAMADA) }
    var sonando by remember { mutableStateOf(false) }
    var guardando by remember { mutableStateOf(false) }
    var guardado by remember { mutableStateOf<Uri?>(null) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val reproductor = remember { arrayOfNulls<MediaPlayer>(1) }

    fun parar() {
        runCatching { reproductor[0]?.release() }
        reproductor[0] = null
        sonando = false
    }
    DisposableEffect(Unit) { onDispose { parar() } }
    // Mientras escuchas el pedazo: al llegar al final de la marca, se calla.
    LaunchedEffect(sonando) {
        while (sonando) {
            delay(100)
            val mp = reproductor[0] ?: break
            if (runCatching { mp.currentPosition }.getOrDefault(0) >= hasta) parar()
        }
    }

    OnixSheet(onDismiss = { parar(); onDismiss() }) {
        TituloSeccion(if (recorteLibre) "RECORTAR AUDIO" else "USAR COMO TONO")
        Column(Modifier.padding(horizontal = 8.dp)) {
            OnixText(song.title, size = o.text(16), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))

            val g = guardado
            if (g == null) {
                OnixText(
                    "${tiempoTono(desde)} – ${tiempoTono(hasta)} · ${(hasta - desde) / 1000} s",
                    size = o.text(14), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Recorte(duracion, desde, hasta, if (recorteLibre) duracion else Tonos.MAXIMO_MS, if (recorteLibre) 1L else 3_000L) { d, h -> desde = d; hasta = h; if (sonando) parar() }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    OnixText("0:00", size = o.text(11), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
                    OnixText(tiempoTono(duracion), size = o.text(11), color = p.textSecondary, align = TextAlign.End)
                }
                if (recorteLibre) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotonDialogo("Primeros 12 s", principal = false, modifier = Modifier.weight(1f)) {
                            parar()
                            desde = 0L
                            hasta = minOf(12_000L, duracion)
                        }
                        BotonDialogo("Últimos 20 s", principal = false, modifier = Modifier.weight(1f)) {
                            parar()
                            hasta = duracion
                            desde = (duracion - 20_000L).coerceAtLeast(0L)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                BotonDialogo(if (sonando) "Detener" else "Escuchar el pedazo", principal = false, modifier = Modifier.fillMaxWidth()) {
                    if (sonando) parar() else {
                        onPausarMusica()
                        runCatching {
                            val mp = MediaPlayer()
                            mp.setDataSource(context, song.uri)
                            mp.setOnPreparedListener { it.seekTo(desde, MediaPlayer.SEEK_CLOSEST); it.start() }
                            mp.setOnCompletionListener { parar() }
                            mp.prepareAsync()
                            reproductor[0] = mp
                            sonando = true
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                if (recorteLibre) {
                    GuardarFragmento(song, desde, hasta, alExportar = ::parar)
                } else {
                    Seccion("TIPO DE TONO")
                    Opciones(Tonos.Tipo.entries.map { it to it.nombre }, tipo) { tipo = it }
                    mensaje?.let {
                        Spacer(Modifier.height(16.dp))
                        OnixText(it, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(16.dp))
                    BotonDialogo(if (guardando) "Guardando…" else "Guardar tono", principal = true, modifier = Modifier.fillMaxWidth()) {
                        if (guardando) return@BotonDialogo
                        parar()
                        guardando = true
                        mensaje = null
                        scope.launch {
                            val r = Tonos.crear(context, song, desde, hasta, tipo)
                            guardando = false
                            if (r.uri != null) guardado = r.uri else mensaje = r.error
                        }
                    }
                }
            } else {
                OnixText(
                    "Listo: «${song.title} (tono)» ya está en los tonos de tu celular (${tipo.carpeta.trimEnd('/')}).",
                    size = o.text(14), color = p.textPrimary, align = TextAlign.Start, maxLines = 4, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                val queEs = when (tipo) {
                    Tonos.Tipo.LLAMADA -> "tono de llamada"
                    Tonos.Tipo.NOTIFICACION -> "sonido de notificaciones"
                    Tonos.Tipo.ALARMA -> "sonido de alarma"
                }
                BotonDialogo("Ponerlo como $queEs", principal = true, modifier = Modifier.fillMaxWidth()) {
                    if (Tonos.ponerDeUna(context, g, tipo)) {
                        mensaje = "Hecho: ya es tu $queEs."
                    } else {
                        mensaje = "Android pide un permiso: activa «Permitir modificar ajustes del sistema» para Foster, regresa y vuelve a tocar."
                        Tonos.pedirPermiso(context)
                    }
                }
                Spacer(Modifier.height(8.dp))
                BotonDialogo("Elegirlo en ajustes de sonido", principal = false, modifier = Modifier.fillMaxWidth()) {
                    Tonos.abrirAjustesDeSonido(context)
                }
                mensaje?.let {
                    Spacer(Modifier.height(16.dp))
                    OnixText(it, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 4, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                OnixText(
                    "En WhatsApp y otras apps aparece en su lista de tonos del sistema.",
                    size = o.text(12), color = p.textSecondary, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun tiempoTono(ms: Long): String {
    val s = ms / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/**
 * La canción como una barra; el pedazo elegido resaltado con sus dos marcas. Arrastrar cerca de una marca la mueve;
 * arrastrar en medio mueve el pedazo entero. Mínimo 3 s, máximo [Tonos.MAXIMO_MS].
 */
@Composable
private fun Recorte(duracion: Long, desde: Long, hasta: Long, maximo: Long, minimoMs: Long, alCambiar: (Long, Long) -> Unit) {
    val p = Onix.current.palette
    val cambio by rememberUpdatedState(alCambiar)
    val actual by rememberUpdatedState(desde to hasta)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .pointerInput(duracion) {
                val margen = 12.dp.toPx()
                fun aMs(x: Float) = (((x - margen) / (size.width - margen * 2)).coerceIn(0f, 1f) * duracion).toLong()
                var agarre = 0 // -1 = inicio, 1 = fin, 0 = el pedazo entero
                var ancla = 0L
                detectHorizontalDragGestures(
                    onDragStart = { pos ->
                        val (d, h) = actual
                        val ms = aMs(pos.x)
                        val cerca = duracion * 0.06f
                        agarre = when {
                            abs(ms - d) <= cerca && abs(ms - d) <= abs(ms - h) -> -1
                            abs(ms - h) <= cerca -> 1
                            else -> 0
                        }
                        ancla = ms - d
                    },
                    onHorizontalDrag = { c, _ ->
                        val (d, h) = actual
                        val ms = aMs(c.position.x)
                        val minimo = minOf(minimoMs, duracion)
                        when (agarre) {
                            -1 -> {
                                val nd = ms.coerceIn(maxOf(0L, h - maximo), h - minimo)
                                cambio(nd, h)
                            }
                            1 -> {
                                val nh = ms.coerceIn(d + minimo, minOf(duracion, d + maximo))
                                cambio(d, nh)
                            }
                            else -> {
                                val largo = h - d
                                val nd = (ms - ancla).coerceIn(0L, duracion - largo)
                                cambio(nd, nd + largo)
                            }
                        }
                        c.consume()
                    },
                )
            },
    ) {
        val margen = 12.dp.toPx()
        val ancho = size.width - margen * 2
        val y = size.height / 2
        fun x(ms: Long) = margen + ancho * ms / duracion
        drawLine(p.border, Offset(margen, y), Offset(size.width - margen, y), 2.dp.toPx(), StrokeCap.Round)
        // El pedazo: un bloque tenue con sus dos marcas.
        drawRoundRect(
            p.textSecondary.copy(alpha = 0.25f),
            topLeft = Offset(x(desde), y - 16.dp.toPx()),
            size = Size(x(hasta) - x(desde), 32.dp.toPx()),
            cornerRadius = CornerRadius(6.dp.toPx()),
        )
        listOf(desde, hasta).forEach { ms ->
            drawLine(p.textPrimary, Offset(x(ms), y - 20.dp.toPx()), Offset(x(ms), y + 20.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        }
    }
}
