package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.BuildConfig
import dev.moros.onix.data.ContadorYt
import dev.moros.onix.data.EstadoFuentes
import dev.moros.onix.data.EstadoFuentes.Fuente
import dev.moros.onix.data.EstadoFuentes.Tarea
import dev.moros.onix.data.Fallos
import dev.moros.onix.data.Reportes
import dev.moros.onix.playback.Pausas
import dev.moros.onix.theme.AVISOS
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ───────────────────────── Ayuda ─────────────────────────

/**
 * Ajustes → Ayuda. Lo de quien hace Foster (copiar todo para Claude, volver a ver la bienvenida) solo existe en Foster
 * Lab: va detrás de [BuildConfig.LAB], que en el Foster normal es `false` fijo y el compilador lo quita.
 */
@Composable
internal fun Ayuda(onProblemas: () -> Unit, onDiagnostico: () -> Unit, onVerBienvenida: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val pausas = remember { Pausas.lista(context).take(8) }
    var fallo by remember { mutableStateOf(Fallos.ultimo(context)) }
    var verPausas by remember { mutableStateOf(false) }
    var verCierre by remember { mutableStateOf(false) }
    var reportar by remember { mutableStateOf(false) }

    Sec("Si algo falla")
    Grupo {
        Renglon(IconosAjustes.cierre, "Problemas comunes", "Guías y lo último que pasó", onClick = onProblemas)
        Separador()
        Renglon(IconosAjustes.reporte, "Reportar un problema", "Le llega a quien hace Foster", onClick = { reportar = true })
    }

    Sec("Lo que ha pasado")
    Grupo {
        RenglonPlegable(IconosAjustes.pausa, "Últimas pausas", "La música se detuvo sola",
            valor = if (pausas.isEmpty()) "Ninguna" else "${pausas.size}", abierto = verPausas,
            onClick = if (pausas.isEmpty()) null else ({ verPausas = !verPausas })) {
            var abiertas by remember { mutableStateOf(setOf<Long>()) }
            pausas.forEach { pa ->
                val abierta = pa.cuando in abiertas
                Row(Modifier.fillMaxWidth().clickableSinOnda { abiertas = if (abierta) abiertas - pa.cuando else abiertas + pa.cuando }.padding(vertical = 4.dp)) {
                    OnixText(cuandoPausa(pa.cuando), size = o.text(12), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.width(88.dp))
                    OnixText(pa.motivo, size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = if (abierta) Int.MAX_VALUE else 2, modifier = Modifier.weight(1f))
                }
            }
            AccionPlegada("Copiar las pausas") {
                copiarAjuste(context, pausas.joinToString("\n") { "${cuandoPausa(it.cuando)} · ${it.motivo}" })
            }
        }
        Separador()
        val f = fallo
        RenglonPlegable(IconosAjustes.cierre, "Último cierre inesperado", null, valor = if (f == null) "Ninguno" else "Hay uno",
            abierto = verCierre && f != null, onClick = if (f == null) null else ({ verCierre = !verCierre })) {
            if (f != null) {
                OnixText(f.lines().take(8).joinToString("\n"), size = o.text(11), color = e.tenue, align = TextAlign.Start, maxLines = 8, modifier = Modifier.fillMaxWidth())
                AccionPlegada("Copiar") { copiarAjuste(context, f) }
                AccionPlegada("Borrar") { Fallos.borrar(context); fallo = null; verCierre = false }
            }
        }
    }

    Sec("Si Foster se cierra solo")
    Caja {
        var cierresSolos by remember { mutableStateOf(Reportes.cierresSolos(context)) }
        Seg(listOf(false to "Yo decido", true to "Mandar reporte solo"), cierresSolos) { v ->
            cierresSolos = v
            Reportes.setCierresSolos(context, v)
        }
        NotaA("Si lo activas, Foster manda la fecha, versión, Android, modelo del celular y un diagnóstico filtrado del cierre al volver a abrir.")
    }

    Sec("Para revisar a fondo")
    Grupo {
        Renglon(IconosAjustes.stats, "Diagnóstico", "Caminos a YouTube, pedidas y el algoritmo", onClick = onDiagnostico)
        Separador()
        Renglon(IconosAjustes.copiar, "Copiar diagnóstico", "Para pegarlo en un reporte o mandarlo", onClick = {
            copiarAjuste(context, textoDiagnostico(context))
        })
    }

    if (BuildConfig.LAB) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(AVISOS.ambar.copy(alpha = .18f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                OnixText("LAB", size = o.text(10), color = AVISOS.ambar, weight = FontWeight.Bold, letterSpacing = 0.8.sp)
            }
            Spacer(Modifier.width(8.dp))
            OnixText("SOLO EN FOSTER LAB", size = o.text(11), color = e.tenue, weight = FontWeight.SemiBold, letterSpacing = 0.9.sp, align = TextAlign.Start)
        }
        Grupo {
            Renglon(IconosAjustes.claude, "Copiar todo para Claude", "Diagnóstico, pausas y último cierre", onClick = {
                copiarAjuste(context, buildString {
                    append(textoDiagnostico(context))
                    if (pausas.isNotEmpty()) append("\n\nPausas:\n").append(pausas.joinToString("\n") { "${cuandoPausa(it.cuando)} · ${it.motivo}" })
                    fallo?.let { append("\n\nÚltimo cierre:\n").append(it) }
                })
            })
            Separador()
            Renglon(IconosAjustes.estrella, "Ver la bienvenida otra vez", onClick = onVerBienvenida)
        }
    }
    if (reportar) ReportarProblema(onCerrar = { reportar = false })
}

/** Un renglón que se abre ahí mismo: la flecha gira y lo de adentro aparece debajo. */
@Composable
internal fun RenglonPlegable(
    icono: androidx.compose.ui.graphics.vector.ImageVector?,
    nombre: String,
    sub: String?,
    valor: String = "",
    abierto: Boolean,
    onClick: (() -> Unit)?,
    final: (@Composable () -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val giro by animateFloatAsState(if (abierto) 90f else 0f, tween(200), label = "chevron")
    Renglon(icono, nombre, sub, valor, onClick) {
        final?.invoke()
        if (final != null) Spacer(Modifier.width(8.dp))
        if (onClick != null) Box(Modifier.graphicsLayer { rotationZ = giro }) { Chevron() }
    }
    AnimatedVisibility(abierto, enter = expandVertically(tween(200)) + fadeIn(tween(200)), exit = shrinkVertically(tween(160)) + fadeOut(tween(120))) {
        Column(Modifier.fillMaxWidth().padding(start = if (icono != null) 64.dp else 16.dp, end = 16.dp, bottom = 12.dp), content = contenido)
    }
}

@Composable
private fun AccionPlegada(texto: String, onClick: () -> Unit) {
    OnixText(texto, size = Onix.current.text(13), color = Onix.inicio.texto, weight = FontWeight.SemiBold, align = TextAlign.Start,
        modifier = Modifier.padding(top = 8.dp).heightIn(min = 32.dp).clickableSinOnda(onClick).padding(vertical = 6.dp))
}

// ───────────────────────── Diagnóstico ─────────────────────────

private enum class EstadoCamino(val nombre: String) { BIEN("Bien"), FALLO("Falló"), DESCANSA("Descansa"), SIN_USAR("Sin usar") }

private class Camino(val fuente: Fuente, val estado: EstadoCamino, val resumen: String, val tareas: List<Pair<String, String>>)

private class Diag(
    val caminos: List<Camino>,
    val escucharPor: String?,
    val descansan: List<String>,
    val bloqueo: String?,
    val pedidas: ContadorYt.Cuenta?,
    val adn: String,
    val atina: String,
    val reserva: String,
    val video: String,
    val ytdlp: String?,
)

/** Todo lo que lee el Diagnóstico. Va en segundo plano: leerlo en la pantalla trababa la animación al entrar. */
private fun leerDiagnostico(context: android.content.Context): Diag {
    val ahora = System.currentTimeMillis()
    val caminos = Fuente.entries.map { f ->
        val usadas = Tarea.entries.mapNotNull { t -> EstadoFuentes.estado.value[EstadoFuentes.clave(f, t)]?.let { t to it } }
        val tareas = usadas.map { (t, m) ->
            t.nombre to when {
                m.seguidas > 0 && EstadoFuentes.descansando(f, t) -> "Descansando (${m.seguidas} fallas seguidas) · ${m.porque}"
                m.seguidas > 0 -> "Falló ${hace(m.ultimoMal)} · ${m.porque}"
                // Perdonada tras un bloqueo pero nunca le ha salido una: no es "bien".
                m.ultimoBien == 0L -> "Lista para volver a probar (0 de ${m.mal}; falló ${hace(m.ultimoMal)})"
                else -> "Bien ${hace(m.ultimoBien)} (${m.bien} de ${m.bien + m.mal})"
            }
        }
        val descansa = usadas.firstOrNull { (t, m) -> m.seguidas > 0 && EstadoFuentes.descansando(f, t) }
        val fallo = usadas.firstOrNull { (_, m) -> m.seguidas > 0 }
        // Lo más reciente decide el renglón corto.
        val ultima = usadas.maxByOrNull { (_, m) -> maxOf(m.ultimoBien, m.ultimoMal) }
        val estado = when {
            usadas.isEmpty() -> EstadoCamino.SIN_USAR
            descansa != null -> EstadoCamino.DESCANSA
            fallo != null && fallo == ultima -> EstadoCamino.FALLO
            else -> EstadoCamino.BIEN
        }
        val resumen = when {
            usadas.isEmpty() -> "Sin usar todavía"
            descansa != null -> {
                val falta = (3 * 3_600_000L - (ahora - descansa.second.ultimoMal)).coerceAtLeast(60_000L)
                "${descansa.first.nombre} · vuelve en ${duracion(falta)}"
            }
            ultima != null -> "${ultima.first.nombre} · " + if (ultima.second.seguidas > 0) "falló ${hace(ultima.second.ultimoMal)}" else "bien ${hace(ultima.second.ultimoBien)}"
            else -> ""
        }
        Camino(f, estado, resumen, tareas)
    }
    val escucharPor = EstadoFuentes.orden(Tarea.ESCUCHAR, listOf(Fuente.PROPIO_VISION, Fuente.PROPIO_PRODUCER, Fuente.NEWPIPE, Fuente.YTDLP))
        .firstOrNull { EstadoFuentes.de(it, Tarea.ESCUCHAR).ultimoBien > 0 && !EstadoFuentes.descansando(it, Tarea.ESCUCHAR) }?.nombre
    val c = dev.moros.onix.playback.EstadoColchon.estado
    return Diag(
        caminos = caminos,
        escucharPor = escucharPor,
        descansan = caminos.filter { it.estado == EstadoCamino.DESCANSA }.map { "${it.fuente.nombre} descansa (${it.resumen.substringAfter("vuelve en ", "")})" },
        bloqueo = dev.moros.onix.data.BloqueoYt.aviso(context),
        pedidas = ContadorYt.cuenta(),
        adn = dev.moros.onix.data.Nucleos.diagnostico(),
        atina = dev.moros.onix.data.Aciertos.diagnostico(),
        reserva = buildString {
            append(if (c.pedidas == 0) "Sin canciones de internet en la cola" else "${c.listas} de ${c.pedidas} listas sin internet" + (c.cuando?.let { " · ${hace(it)}" } ?: ""))
            if (c.fallo != null && c.falloCuando != null) append("\nFalló ${hace(c.falloCuando)} · ${c.fallo}")
        },
        video = dev.moros.onix.data.Videos.diagnostico,
        ytdlp = dev.moros.onix.data.YtDlp.ultimoRegreso(context)?.let { (porque, cuando) -> "Regresó a la versión anterior ${hace(cuando)} · $porque" },
    )
}

private fun duracion(ms: Long): String {
    val min = ms / 60_000L
    return if (min < 60) "$min min" else if (min % 60 == 0L) "${min / 60} h" else "${min / 60} h ${min % 60} min"
}

/** El diagnóstico en texto, para copiarlo (el mismo que antes se veía en Ajustes). */
internal fun textoDiagnostico(context: android.content.Context): String {
    val d = leerDiagnostico(context)
    return buildString {
        append(VERSION_ONIX)
        d.caminos.forEach { c ->
            append("\n").append(c.fuente.nombre).append(": ")
            append(if (c.tareas.isEmpty()) "Sin usar todavía" else c.tareas.joinToString("; ") { (t, v) -> "$t: $v" })
        }
        d.ytdlp?.let { append("\nyt-dlp: ").append(it) }
        append("\nVideo: ").append(d.video)
        append("\nPedidas: ").append(ContadorYt.resumen() ?: "Ninguna en la última hora")
        append("\nTu ADN: ").append(d.adn)
        append("\n¿Le atina?: ").append(d.atina)
        d.bloqueo?.let { append("\nBloqueo: ").append(it) }
        append("\nReserva: ").append(d.reserva)
        if (BuildConfig.LAB) {
            dev.moros.onix.playback.FichasDj.iniciar(context)
            append("\nCanciones que ya conoce para el Modo DJ: ").append(dev.moros.onix.playback.FichasDj.completas)
            dev.moros.onix.playback.resumenDeMezclas(dev.moros.onix.playback.EstadoAutomix.historial.informes.value)
                .takeIf { it.isNotBlank() }?.let { append("\nÚltimas mezclas:\n").append(it) }
            append("\nModo ligero: ").append(dev.moros.onix.data.ModoLigero.motivo?.texto ?: "apagado")
            dev.moros.onix.playback.ActividadAudio.actual?.let { append("\nAudio:\n").append(it.texto()) }
            dev.moros.onix.data.Recortes.resumen()?.let { append("\nPortadas recortadas: ").append(it) }
            dev.moros.onix.data.Cuadros.texto()?.let { append("\nCuadros trabados:\n").append(it) }
        }
    }
}

/** Ajustes → Ayuda → Diagnóstico: resumen arriba y cada cosa en un renglón que se abre. */
@Composable
internal fun ColumnScope.Diagnostico() {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val marcadores by EstadoFuentes.estado.collectAsState()
    val diag by produceState<Diag?>(null, marcadores) {
        value = withContext(Dispatchers.Default) { leerDiagnostico(context) }
    }
    var abiertos by remember { mutableStateOf(setOf<String>()) }
    fun alternar(k: String) { abiertos = if (k in abiertos) abiertos - k else abiertos + k }

    val d = diag
    if (d == null) {
        // Esqueleto mientras se lee (sin trabar la entrada).
        Esqueleto(72.dp)
        Sec("Caminos a YouTube")
        repeat(5) { Esqueleto(56.dp) }
        return
    }

    // Resumen
    val bien = d.bloqueo == null && d.escucharPor != null
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).tarjeta(RoundedCornerShape(16.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (bien) Onix.inicio.bien else AVISOS.ambar
        Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
            Icon(if (bien) IconosAjustes.ok else IconosAjustes.cierre, null, tint = color, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(
                when {
                    d.bloqueo != null -> "YouTube bloqueó esta red"
                    d.escucharPor != null -> "Todo suena"
                    else -> "Aún no suena nada de internet"
                },
                size = o.text(16), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
            )
            OnixText(
                d.bloqueo ?: listOfNotNull(d.escucharPor?.let { "Escuchar va por $it." }, d.descansan.takeIf { it.isNotEmpty() }?.joinToString(", ", postfix = "."))
                    .joinToString(" ").ifBlank { "Cuando pongas una canción de internet, aquí sale por dónde salió." },
                size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 4, modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    Sec("Caminos a YouTube")
    Grupo {
        d.caminos.forEachIndexed { i, c ->
            if (i > 0) Separador(conIcono = false)
            val k = "f${c.fuente.name}"
            RenglonPlegable(null, c.fuente.nombre, c.resumen, abierto = k in abiertos,
                onClick = if (c.tareas.isEmpty()) null else ({ alternar(k) }), final = { EstadoChip(c.estado) }) {
                c.tareas.forEach { (t, v) -> Dato(t, v) }
            }
        }
    }
    OnixText("Foster prueba primero el camino que funcionó la última vez. Uno que falla 3 veces seguidas descansa 3 horas.",
        size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 8.dp))

    Sec("Pedidas a YouTube · última hora")
    val p = d.pedidas
    if (p == null) {
        Caja { NotaA("Ninguna en la última hora.", arriba = false) }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            Cifra("${p.total}", "en la hora", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Cifra("${p.fondo}", "de fondo", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            // Más de 30 en un minuto es lo que se vigila (ahí empieza a frenar lo de fondo).
            Cifra("${p.pico}", "pico por min", Modifier.weight(1f), alto = p.pico > 30)
        }
        Grupo {
            RenglonPlegable(null, "Por tipo", p.porQue.firstOrNull()?.let { "Lo que más: ${it.first}" }, abierto = "pedidas" in abiertos, onClick = { alternar("pedidas") }) {
                Barras(p.porQue.take(6))
                if (p.esperas + p.rendidas > 0) Dato("Freno", "esperó ${p.esperas}, pospuso ${p.rendidas}")
            }
            if (p.busquedas.isNotEmpty()) {
                Separador(conIcono = false)
                RenglonPlegable(null, "Quién busca", "${p.busquedas.sumOf { it.second }} búsquedas", abierto = "busquedas" in abiertos, onClick = { alternar("busquedas") }) {
                    Barras(p.busquedas.take(6))
                }
            }
        }
    }

    if (BuildConfig.LAB) {
        // Se vuelve a leer al tocar: los cuadros se cuentan en otro hilo y esta página no se entera sola.
        var vuelta by remember { mutableStateOf(0) }
        val cuadros = remember(vuelta) { dev.moros.onix.data.Cuadros.texto() }
        val ligero = dev.moros.onix.data.ModoLigero.motivo
        val audio = remember(vuelta) { dev.moros.onix.playback.ActividadAudio.actual?.texto() }
        Sec("Actividad de audio · esta sesión")
        Grupo {
            Plegable("actividadAudio", "CPU y precargas", audio ?: "Reproduce una canción y vuelve", abiertos, ::alternar)
            Separador(conIcono = false)
            Renglon(null, "Actualizar lectura", onClick = { vuelta++ })
            Separador(conIcono = false)
            Renglon(null, "Reiniciar medición de audio", onClick = {
                dev.moros.onix.playback.ActividadAudio.actual = dev.moros.onix.playback.ActividadAudio()
                vuelta++
            })
        }
        Sec("Cuadros trabados · esta sesión")
        Grupo {
            Plegable("cuadros", "Por pantalla", cuadros?.let { "Toca para ver cada pantalla\n$it" } ?: "Aún nada: usa la app y vuelve",
                abiertos, ::alternar)
            Separador(conIcono = false)
            Renglon(null, "Modo ligero", ligero?.texto ?: "Apagado", onClick = null)
            Separador(conIcono = false)
            Renglon(null, "Preparada por Android", rememberPreparada(), onClick = null)
            Separador(conIcono = false)
            Renglon(null, "Leer otra vez", onClick = { vuelta++ })
            Separador(conIcono = false)
            Renglon(null, "Empezar de cero", "Para comparar con el modo ligero prendido y apagado", onClick = {
                dev.moros.onix.data.Cuadros.reiniciar(); vuelta++
            })
        }
    }

    Sec("Tu música")
    Grupo {
        Plegable("adn", "Tu ADN (beta)", d.adn, abiertos, ::alternar)
        Separador(conIcono = false)
        Plegable("atina", "¿Le atina? (beta)", d.atina, abiertos, ::alternar)
    }

    Sec("Reserva y video")
    Grupo {
        Plegable("reserva", "Reserva sin internet", d.reserva, abiertos, ::alternar)
        Separador(conIcono = false)
        Plegable("video", "Video", d.video, abiertos, ::alternar)
        d.ytdlp?.let {
            Separador(conIcono = false)
            Plegable("ytdlp", "yt-dlp", it, abiertos, ::alternar)
        }
    }
    Spacer(Modifier.height(8.dp))
    Grupo { Renglon(IconosAjustes.copiar, "Copiar diagnóstico", onClick = { copiarAjuste(context, textoDiagnostico(context)) }) }
}

/** Un texto largo: el primer renglón de subtítulo y el resto al abrirlo. */
@Composable
private fun Plegable(k: String, nombre: String, texto: String, abiertos: Set<String>, alternar: (String) -> Unit) {
    val lineas = texto.lines().filter { it.isNotBlank() }
    val resto = lineas.drop(1)
    RenglonPlegable(null, nombre, lineas.firstOrNull(), abierto = k in abiertos, onClick = if (resto.isEmpty()) null else ({ alternar(k) })) {
        OnixText(resto.joinToString("\n"), size = Onix.current.text(12), color = Onix.inicio.tenue, align = TextAlign.Start,
            maxLines = Int.MAX_VALUE, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun EstadoChip(estado: EstadoCamino) {
    val e = Onix.inicio
    val color = when (estado) {
        EstadoCamino.BIEN -> Onix.inicio.bien
        EstadoCamino.FALLO -> AVISOS.ambar
        EstadoCamino.DESCANSA -> AVISOS.rojo
        EstadoCamino.SIN_USAR -> Onix.inicio.apagado
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        OnixText(estado.nombre, size = Onix.current.text(12), color = if (estado == EstadoCamino.SIN_USAR) e.tenue else e.texto, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun Dato(nombre: String, valor: String) {
    val o = Onix.current
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        OnixText(nombre, size = o.text(12), color = Onix.inicio.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        OnixText(valor, size = o.text(12), color = Onix.inicio.tenue, align = TextAlign.Start, maxLines = 6, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Cifra(numero: String, etiqueta: String, modifier: Modifier, alto: Boolean = false) {
    val e = Onix.inicio
    Column(modifier.tarjeta(RoundedCornerShape(16.dp)).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OnixText(numero, size = Onix.current.text(22), color = if (alto) AVISOS.ambar else e.texto, weight = FontWeight.ExtraBold)
        OnixText(etiqueta, size = Onix.current.text(11), color = e.tenue)
    }
}

/** Barritas horizontales: cuántas de cada cosa. */
@Composable
private fun Barras(datos: List<Pair<String, Int>>) {
    val e = Onix.inicio
    val o = Onix.current
    val max = (datos.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    datos.forEach { (n, v) ->
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OnixText(n, size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 1, modifier = Modifier.width(104.dp))
            Box(Modifier.weight(1f).height(8.dp)) {
                Box(Modifier.fillMaxWidth(v.toFloat() / max).height(8.dp).clip(RoundedCornerShape(4.dp)).background(e.texto.copy(alpha = .7f)))
            }
            Spacer(Modifier.width(8.dp))
            OnixText("$v", size = o.text(12), color = e.texto, weight = FontWeight.SemiBold, modifier = Modifier.width(32.dp), align = TextAlign.End)
        }
    }
}

/**
 * Si Android ya convirtió el código de esta versión en código del celular. Lo hace solo, con el celular cargando y sin
 * usarse; mientras tanto todo va más lento, y sin este dato una medida recién actualizada parece un problema de la app.
 */
@Composable
private fun rememberPreparada(): String {
    val texto by androidx.compose.runtime.produceState("Revisando…") {
        value = withContext(kotlinx.coroutines.Dispatchers.IO) {
            val estado = runCatching { androidx.profileinstaller.ProfileVerifier.getCompilationStatusAsync().get(20, java.util.concurrent.TimeUnit.SECONDS) }.getOrNull()
            when {
                estado == null -> "No se pudo saber"
                estado.isCompiledWithProfile -> "Sí"
                estado.hasProfileEnqueuedForCompilation() -> "Todavía no: lo hace solo mientras el celular carga sin usarse"
                else -> "Todavía no (código ${estado.profileInstallResultCode})"
            }
        }
    }
    return texto
}

/** Un bloque gris que late suave mientras se lee lo de verdad. */
@Composable
private fun Esqueleto(alto: androidx.compose.ui.unit.Dp) {
    val alfa by cicloInfinito(0.5f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(700), androidx.compose.animation.core.RepeatMode.Reverse), "alfa", quieto = 0.75f)
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).height(alto).graphicsLayer { alpha = alfa }.clip(RoundedCornerShape(16.dp)).background(Onix.inicio.tarjeta))
}
