package dev.moros.onix.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Ecualizador
import dev.moros.onix.playback.Compresor
import dev.moros.onix.playback.Nocturno
import dev.moros.onix.theme.Onix
import kotlin.math.roundToInt

/**
 * El ecualizador (desde el ⋮ del reproductor o Ajustes). Dos niveles, como todo en Foster:
 * - Simple: encendido/apagado y presets (Normal, Graves, Voces, Agudos, Sonoro, Noche, los tuyos).
 * - Avanzado: las bandas del celular, refuerzo de graves, balance, guardar como preset.
 * Mover cualquier cosa lo enciende. Sin rojo: barras en gris neutro.
 */
@Composable
fun EcualizadorSheet(onDismiss: () -> Unit) {
    val o = Onix.hoja
    val p = o.palette
    val context = LocalContext.current
    remember { Ecualizador.cargar(context) }
    val a by Ecualizador.ajustes.collectAsState()
    val celular by Ecualizador.bandas.collectAsState()
    val bandas = if (a.foster) Ecualizador.FOSTER else celular
    var estudio by rememberSaveable { mutableStateOf(false) }
    if (estudio && a.foster) {
        EstudioAudio(a) { estudio = false }
        return
    }
    var avanzado by rememberSaveable { mutableStateOf(false) }
    var nombrando by remember { mutableStateOf<String?>(null) }
    val niveles = Ecualizador.nivelesActuales(a, bandas)

    fun cambiar(guardar: Boolean = true, c: (dev.moros.onix.data.AjustesEq) -> dev.moros.onix.data.AjustesEq) =
        Ecualizador.cambiar(context, guardar) { c(it).copy(activo = true) }

    OnixSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            TituloSeccion("ECUALIZADOR")
            Box(Modifier.padding(horizontal = 8.dp)) {
                Opciones(listOf(true to "Encendido", false to "Apagado"), a.activo) { v -> Ecualizador.cambiar(context) { it.copy(activo = v) } }
            }
            TituloSeccion("MOTOR DE AUDIO")
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Opciones(listOf(false to "Android", true to "Foster Audio"), a.foster) { v ->
                    Ecualizador.cambiar(context) { Ecualizador.elegirMotor(it, v, celular) }
                }
                OnixText(
                    if (a.foster) "Foster Audio · Ecualizador y limitador de picos para mono y estéreo. El audio de más de dos canales se conserva original."
                    else "Android · Las bandas y los graves dependen de tu dispositivo.",
                    size = o.text(13), color = p.textSecondary, maxLines = 5, align = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // No depende del motor ni del ecualizador: por eso está aquí afuera.
            TituloSeccion("VOLUMEN PAREJO")
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Opciones(listOf(true to "Activado", false to "Desactivado"), a.volumenParejo) { v ->
                    Ecualizador.cambiar(context) { it.copy(volumenParejo = v) }
                }
                OnixText("Todas las canciones suenan al mismo volumen, vengan de tus archivos o de internet.",
                    size = o.text(13), color = p.textSecondary, maxLines = 3, align = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth())
            }
            TituloSeccion("MODO NOCTURNO")
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Opciones(Nocturno.entries.map { it.ordinal to it.titulo }, a.modoNocturno.ordinal) { v ->
                    Ecualizador.cambiar(context) { it.copy(nocturno = v) }
                }
                OnixText("Para escuchar quedito: sube lo que casi no se oye y contiene los golpes. Funciona con cualquier motor.",
                    size = o.text(13), color = p.textSecondary, maxLines = 3, align = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth())
            }
            if (a.foster) {
                Accion("Abrir estudio de Foster Audio") { estudio = true }
                if (a.avanzada != null) {
                    val modo = a.avanzada?.modo ?: 0
                    OnixText(if (modo == 0) "Paramétrico" else "Gráfico · $modo bandas",
                        size = o.text(14), color = p.textPrimary, modifier = Modifier.fillMaxWidth().padding(8.dp))
                    return@Column
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.padding(horizontal = 8.dp).alpha(if (a.activo) 1f else 0.5f)) {
                // Presets, de 3 en 3.
                val nombres = (Ecualizador.PRESETS + a.propios).map { it.nombre } +
                    if (a.preset == Ecualizador.TUYO || (if (a.foster) a.tuyoFoster else a.tuyo).isNotEmpty()) listOf(Ecualizador.TUYO) else emptyList()
                nombres.chunked(3).forEach { fila ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fila.forEach { n ->
                            Opcion(elegido = a.activo && a.preset == n, onClick = { cambiar { it.copy(preset = n) } }, modifier = Modifier.weight(1f), alto = 48) {
                                OnixText(n, size = o.text(13), color = if (a.activo && a.preset == n) p.textPrimary else p.textSecondary, weight = FontWeight.Medium)
                            }
                        }
                        repeat(3 - fila.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                if (a.foster) {
                    Spacer(Modifier.height(8.dp))
                    val porcentaje = (a.amplitud * 100).roundToInt()
                    val etiqueta = when (porcentaje) {
                        0 -> "Mono"
                        100 -> "Estéreo original"
                        else -> "$porcentaje %"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OnixText("Amplitud estéreo", size = o.text(14), color = p.textPrimary, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        OnixText(etiqueta, size = o.text(13), color = p.textSecondary, modifier = Modifier.clickableSinOnda { cambiar { it.copy(amplitud = 1f) } })
                    }
                    BarraHorizontal(a.amplitud, 0f, 2f, desdeCentro = true) { v, soltar ->
                        cambiar(soltar) { it.copy(amplitud = if (kotlin.math.abs(v - 1f) < 0.04f) 1f else v) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        OnixText("Mono", size = o.text(12), color = p.textSecondary)
                        OnixText("100 %", size = o.text(12), color = p.textSecondary)
                        OnixText("Amplio", size = o.text(12), color = p.textSecondary)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clickableSinOnda { avanzado = !avanzado }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OnixText("Avanzado", size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.weight(1f))
                    Icon(if (avanzado) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = p.textSecondary)
                }

                if (avanzado) {
                    Spacer(Modifier.height(8.dp))
                    if (a.foster) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OnixText("Preamplificación", size = o.text(14), color = p.textPrimary, align = TextAlign.Start, modifier = Modifier.weight(1f))
                            OnixText("${signo(a.previoDb)} dB", size = o.text(13), color = p.textSecondary, modifier = Modifier.clickableSinOnda { cambiar { it.copy(previoDb = 0f) } })
                        }
                        BarraHorizontal(a.previoDb, -12f, 0f, desdeCentro = false) { v, soltar ->
                            cambiar(soltar) { it.copy(previoDb = (v * 2).roundToInt() / 2f) }
                        }
                        OnixText("Bájala para dejar margen al realzar las bandas.", size = o.text(12), color = p.textSecondary, maxLines = 2)
                        Spacer(Modifier.height(16.dp))
                    }
                    // Las bandas del motor: barras verticales, del grave (izquierda) al agudo (derecha).
                    Row(Modifier.fillMaxWidth()) {
                        bandas.frecuenciasHz.forEachIndexed { i, hz ->
                            val db = niveles.getOrElse(i) { 0f }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                OnixText(signo(db), size = o.text(11), color = p.textSecondary)
                                Spacer(Modifier.height(8.dp))
                                BarraVertical(
                                    valor = db, min = bandas.minDb, max = bandas.maxDb,
                                    alCambiar = { nuevo, soltar ->
                                        val curva = niveles.toMutableList().also { it[i] = (nuevo * 2).roundToInt() / 2f }
                                        cambiar(guardar = soltar) {
                                            if (it.foster) it.copy(preset = Ecualizador.TUYO, tuyoFoster = curva)
                                            else it.copy(preset = Ecualizador.TUYO, tuyo = curva)
                                        }
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                                OnixText(Ecualizador.etiqueta(hz), size = o.text(11), color = p.textSecondary)
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OnixText(if (a.foster) "Graves adaptativos" else "Refuerzo de graves", size = o.text(14), color = p.textPrimary, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        OnixText("${(a.graves * 100).roundToInt()} %", size = o.text(13), color = p.textSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    BarraHorizontal(a.graves, 0f, 1f, desdeCentro = false) { v, soltar -> cambiar(soltar) { it.copy(graves = v) } }

                    if (a.foster) OnixText("El refuerzo disminuye cuando los graves ya son intensos.", size = o.text(12), color = p.textSecondary, maxLines = 2)
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OnixText("Balance", size = o.text(14), color = p.textPrimary, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        OnixText(
                            when {
                                kotlin.math.abs(a.balance) < 0.02f -> "Centro"
                                a.balance < 0 -> "Izquierda ${(-a.balance * 100).roundToInt()} %"
                                else -> "Derecha ${(a.balance * 100).roundToInt()} %"
                            },
                            size = o.text(13), color = p.textSecondary,
                            modifier = Modifier.clickableSinOnda { cambiar { it.copy(balance = 0f) } },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    BarraHorizontal(a.balance, -1f, 1f, desdeCentro = true) { v, soltar ->
                        // Cerca del centro, se queda en el centro.
                        cambiar(soltar) { it.copy(balance = if (kotlin.math.abs(v) < 0.05f) 0f else v) }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        OnixText("I", size = o.text(11), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.weight(1f))
                        OnixText("D", size = o.text(11), color = p.textSecondary, align = TextAlign.End)
                    }

                    Spacer(Modifier.height(16.dp))
                    val nombre = nombrando
                    if (nombre == null) {
                        Accion(if (a.foster) "Guardar curva como preset" else "Guardar como preset") { nombrando = "" }
                    } else {
                        OnixField(nombre, { nombrando = it.take(16) }, "Nombre del preset")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BotonDialogo("Cancelar", principal = false, modifier = Modifier.weight(1f)) { nombrando = null }
                            BotonDialogo("Guardar", principal = true, modifier = Modifier.weight(1f)) {
                                val n = nombre.trim()
                                val ocupado = n.isEmpty() || n == Ecualizador.TUYO || Ecualizador.PRESETS.any { it.nombre.equals(n, true) }
                                if (!ocupado) {
                                    val nuevo = Ecualizador.comoPreset(n, niveles, bandas)
                                    cambiar { it.copy(propios = it.propios.filterNot { pr -> pr.nombre.equals(n, true) } + nuevo, preset = n) }
                                    nombrando = null
                                }
                            }
                        }
                    }
                    a.propios.firstOrNull { it.nombre == a.preset }?.let { propio ->
                        Accion("Borrar «${propio.nombre}»") {
                            Ecualizador.cambiar(context) { it.copy(propios = it.propios - propio, preset = "Normal") }
                        }
                    }
                    Accion("Restablecer todo") {
                        Ecualizador.cambiar(context) { it.copy(preset = "Normal", tuyo = emptyList(), tuyoFoster = emptyList(), graves = 0f, balance = 0f, previoDb = 0f, amplitud = 1f, compensar = true, compresor = Compresor()) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun signo(db: Float): String {
    val r = (db * 2).roundToInt() / 2f
    val t = if (r % 1f == 0f) r.toInt().toString() else r.toString()
    return if (r > 0) "+$t" else t
}

/** Una barra vertical de banda: línea fina, el tramo desde 0 dB en gris claro y la perilla. */
@Composable
internal fun BarraVertical(valor: Float, min: Float, max: Float, alCambiar: (Float, Boolean) -> Unit) {
    val p = Onix.current.palette
    val cambio by rememberUpdatedState(alCambiar)
    val rango by rememberUpdatedState(min to max)
    fun aValor(y: Float, alto: Float): Float {
        val (mn, mx) = rango
        return (mx - (y / alto).coerceIn(0f, 1f) * (mx - mn))
    }
    Canvas(
        Modifier
            .width(40.dp)
            .height(160.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { cambio(aValor(it.y, size.height.toFloat()), false) },
                    onDragEnd = { },
                    onVerticalDrag = { cambio_, _ -> cambio(aValor(cambio_.position.y, size.height.toFloat()), false); cambio_.consume() },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { cambio(aValor(it.y, size.height.toFloat()), true) })
            }
            .pointerInput(Unit) {
                // Al soltar se guarda (el arrastre solo hace sonar).
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.all { !it.pressed } && ev.changes.any { it.previousPressed }) {
                            ev.changes.firstOrNull()?.let { cambio(aValor(it.position.y, size.height.toFloat()), true) }
                        }
                    }
                }
            },
    ) {
        val x = size.width / 2
        val (mn, mx) = min to max
        fun y(v: Float) = size.height * (mx - v) / (mx - mn)
        val grosor = 2.dp.toPx()
        drawLine(p.border, Offset(x, 0f), Offset(x, size.height), grosor, StrokeCap.Round)
        drawLine(p.textSecondary, Offset(x, y(0f)), Offset(x, y(valor)), grosor * 2, StrokeCap.Round)
        drawLine(p.borderStrong, Offset(x - 6.dp.toPx(), y(0f)), Offset(x + 6.dp.toPx(), y(0f)), grosor / 2)
        drawCircle(p.textPrimary, 8.dp.toPx(), Offset(x, y(valor)))
    }
}

/** Barra horizontal (graves o balance). [desdeCentro] = el tramo marcado sale del centro (balance). */
@Composable
private fun BarraHorizontal(valor: Float, min: Float, max: Float, desdeCentro: Boolean, alCambiar: (Float, Boolean) -> Unit) {
    val p = Onix.current.palette
    val cambio by rememberUpdatedState(alCambiar)
    // La perilla no llega a la orilla: se dibuja con 8 dp de margen y el dedo se lee igual.
    fun aValor(xx: Float, ancho: Float, margen: Float) = min + ((xx - margen) / (ancho - margen * 2)).coerceIn(0f, 1f) * (max - min)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { cambio(aValor(it.x, size.width.toFloat(), 8.dp.toPx()), false) },
                    onHorizontalDrag = { c, _ -> cambio(aValor(c.position.x, size.width.toFloat(), 8.dp.toPx()), false); c.consume() },
                )
            }
            .pointerInput(Unit) { detectTapGestures(onTap = { cambio(aValor(it.x, size.width.toFloat(), 8.dp.toPx()), true) }) }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.all { !it.pressed } && ev.changes.any { it.previousPressed }) {
                            ev.changes.firstOrNull()?.let { cambio(aValor(it.position.x, size.width.toFloat(), 8.dp.toPx()), true) }
                        }
                    }
                }
            },
    ) {
        val y = size.height / 2
        val margen = 8.dp.toPx()
        val ancho = size.width - margen * 2
        fun x(v: Float) = margen + ancho * (v - min) / (max - min)
        val grosor = 2.dp.toPx()
        drawLine(p.border, Offset(margen, y), Offset(size.width - margen, y), grosor, StrokeCap.Round)
        val desde = if (desdeCentro) x((min + max) / 2) else x(min)
        drawLine(p.textSecondary, Offset(desde, y), Offset(x(valor), y), grosor * 2, StrokeCap.Round)
        if (desdeCentro) drawLine(p.borderStrong, Offset(desde, y - 6.dp.toPx()), Offset(desde, y + 6.dp.toPx()), grosor / 2)
        drawCircle(p.textPrimary, 8.dp.toPx(), Offset(x(valor), y))
    }
}

/** Para el ⋮ del reproductor: "Ecualizador · Graves" o "· Apagado". */
fun textoEcualizador(): String {
    val a = Ecualizador.ajustes.value
    return when {
        !a.activo -> "Ecualizador · Apagado"
        a.foster && a.avanzada != null -> if (a.avanzada.modo == 0) "Foster Audio · Paramétrico" else "Foster Audio · ${a.avanzada.modo} bandas"
        a.foster -> "Foster Audio · ${a.preset}"
        else -> "Ecualizador · ${a.preset}"
    }
}
