package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.moros.onix.data.Song
import dev.moros.onix.playback.Dj
import dev.moros.onix.playback.EstadoAutomix
import dev.moros.onix.playback.EstiloAutomix
import dev.moros.onix.playback.InformeAutomix
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.playback.QueueEntry
import dev.moros.onix.theme.Onix

internal val LocalCambiarAutomix = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

@Composable
internal fun AutomixCola(state: PlayerState) {
    val cambiar = LocalCambiarAutomix.current ?: return
    val activo by EstadoAutomix.activo.collectAsState()
    if (Dj.activo || (state.song == null && !activo)) return
    Column {
        OpcionAutomix("Automix", "Entre canciones locales y de YouTube, si hay audio preparado", activo, cambiar)
        if (activo) {
            val pasar by EstadoAutomix.pasar.collectAsState()
            OpcionAutomix("Pasar inteligente", "Al pasar a la siguiente, la mezcla en vez de cortar la que suena", pasar, EstadoAutomix::cambiarPasar)
        }
        if (activo && EstadoAutomix.ajustable) {
            val dj by EstadoAutomix.mezclaDj.collectAsState()
            ElegirEstiloAutomix(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            AjustesFinosAutomix(dj)
        }
    }
}

/** Suave o DJ, y qué hace el elegido (solo Lab). */
@Composable
private fun ElegirEstiloAutomix(modifier: Modifier = Modifier) {
    val o = Onix.current
    val dj by EstadoAutomix.mezclaDj.collectAsState()
    val estilo = EstiloAutomix.de(dj)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Opciones(EstiloAutomix.entries.map { it to it.titulo }, estilo) { EstadoAutomix.cambiarMezclaDj(it == EstiloAutomix.DJ) }
        OnixText(estilo.explica, size = o.text(12), color = o.palette.textSecondary, align = TextAlign.Start, maxLines = 3,
            modifier = Modifier.fillMaxWidth())
    }
}

/** Para afinar la mezcla en Lab. Cerrado: son demasiados interruptores para tenerlos siempre en la cola. */
@Composable
private fun AjustesFinosAutomix(dj: Boolean) {
    val o = Onix.current
    var abierto by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    OnixText(if (abierto) "Ocultar ajustes finos" else "Ajustes finos · Lab", size = o.text(14), color = o.palette.textPrimary,
        align = TextAlign.Start,
        modifier = Modifier.fillMaxWidth().clickableSinOnda { abierto = !abierto }.padding(horizontal = 16.dp, vertical = 12.dp))
    if (!abierto) return
    val alinear by EstadoAutomix.alinear.collectAsState()
    OpcionAutomix("Alinear al ritmo", null, alinear, EstadoAutomix::cambiarAlineacion)
    if (dj) {
        val intenso by EstadoAutomix.intenso.collectAsState()
        OpcionAutomix("DJ intenso", "Busca más tiempo con ambas canciones y marca el relevo de graves",
            intenso, EstadoAutomix::cambiarIntensidad)
        if (alinear) {
            val armonia by EstadoAutomix.armonia.collectAsState()
            OpcionAutomix("Compatibilidad armónica", "Ajusta la mezcla según las tonalidades de cada par",
                armonia, EstadoAutomix::cambiarArmonia)
        }
    }
    if (alinear) {
        val frases by EstadoAutomix.frases.collectAsState()
        OpcionAutomix("Mezclar por frases", "Busca cambios cada 4, 8 o 16 compases",
            frases, EstadoAutomix::cambiarFrases)
    }
    if (dj && alinear) {
        val alargar by EstadoAutomix.alargar.collectAsState()
        OpcionAutomix("Alargar con compases", "Repite un compás sin voz cuando una canción no deja espacio para mezclar",
            alargar, EstadoAutomix::cambiarAlargar)
        if (alargar) {
            val trucos by EstadoAutomix.trucos.collectAsState()
            OpcionAutomix("Mezclas largas y con subida", "Solo donde las dos se parecen; si no, una discreta",
                trucos, EstadoAutomix::cambiarTrucos)
        }
    }
    val compensar by EstadoAutomix.compensar.collectAsState()
    OpcionAutomix("Compensar retraso", "Tras 3 cruces estables por fuente y salida",
        compensar, EstadoAutomix::cambiarCompensacion)
    AccesoDiagnosticoAutomix()
}

@Composable
private fun AccesoDiagnosticoAutomix() {
    val o = Onix.hoja
    var abierto by remember { mutableStateOf(false) }
    OnixText("Ver diagnóstico", size = o.text(14), color = o.palette.textPrimary, align = TextAlign.Start,
        modifier = Modifier.fillMaxWidth().clickableSinOnda { abierto = true }.padding(horizontal = 16.dp, vertical = 12.dp))
    if (!abierto) return
    val informes by EstadoAutomix.historial.informes.collectAsState()
    OnixSheet(onDismiss = { abierto = false }) {
        Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OnixText("Diagnóstico de Automix", size = o.text(20), color = o.palette.textPrimary, weight = FontWeight.Bold)
            val ultimo = informes.firstOrNull()
            if (ultimo == null) {
                OnixText("Deja que termine un cruce de Automix. Aquí aparecerán los tiempos de entrada.",
                    size = o.text(14), color = o.palette.textSecondary, align = TextAlign.Start, maxLines = 5)
            } else {
                OnixText(ultimo.titulos, size = o.text(15), color = o.palette.textPrimary, maxLines = 3)
                val escuchas = informes.filter { it.pareja == ultimo.pareja && it.perfil == ultimo.perfil }
                escuchas.forEach { informe ->
                    DetalleEscuchaAutomix(informe)
                }
                if (ultimo.bloqueoFuente != null) return@Column
                val intenso = ultimo.presencia?.intenso
                val conArmonia = ultimo.armonia != null
                val mismoModo = escuchas.filter {
                    it.djActivo == ultimo.djActivo && it.presencia?.intenso == intenso && (it.armonia != null) == conArmonia
                }
                val cambioIntenso = ultimo.presenciaAnteriorMs != null || ultimo.intercambioMs > 0 ||
                    ultimo.presencia?.sesgo != null
                val comparar = when {
                    intenso != null && (!intenso || cambioIntenso) && ultimo.perfil != null && escuchas.none {
                        it.djActivo && it.presencia?.intenso == !intenso && (it.armonia != null) == conArmonia &&
                            it.alineacionActiva == ultimo.alineacionActiva && it.frasesActivas == ultimo.frasesActivas &&
                            it.compensar == ultimo.compensar
                    } -> "DJ intenso" to intenso
                    ultimo.perfil != null && ultimo.djActivo && ultimo.alineacionActiva &&
                        (!conArmonia || ultimo.decisionArmonica != null) && escuchas.none {
                            it.djActivo && it.alineacionActiva && (it.armonia != null) != conArmonia &&
                                it.presencia?.intenso == intenso && it.frasesActivas == ultimo.frasesActivas &&
                                it.compensar == ultimo.compensar
                        } -> "Compatibilidad armónica" to conArmonia
                    ultimo.perfil != null && escuchas.none {
                        it.djActivo != ultimo.djActivo && it.alineacionActiva == ultimo.alineacionActiva &&
                            it.frasesActivas == ultimo.frasesActivas && it.compensar == ultimo.compensar
                    } -> "Mezcla DJ" to ultimo.djActivo
                    ultimo.alineacionActiva && mismoModo.none {
                        it.alineacionActiva && it.compensar == ultimo.compensar && it.frasesActivas != ultimo.frasesActivas
                    } -> "Mezclar por frases" to ultimo.frasesActivas
                    ultimo.perfil != null && mismoModo.none {
                        it.compensar != ultimo.compensar && it.alineacionActiva == ultimo.alineacionActiva &&
                            it.frasesActivas == ultimo.frasesActivas
                    } -> "Compensar retraso" to ultimo.compensar
                    mismoModo.none { it.alineacionActiva != ultimo.alineacionActiva && it.compensar == ultimo.compensar } ->
                        "Alinear al ritmo" to ultimo.alineacionActiva
                    else -> null
                }
                comparar?.let { (opcion, activa) ->
                    val accion = if (activa) "desactiva" else "activa"
                    val paso = if (opcion == "Mezcla DJ") "elige «${if (activa) "Suave" else "DJ"}»" else "$accion «$opcion»"
                    OnixText("Para comparar, $paso y repite el par en orden con la misma salida.",
                        size = o.text(13), color = o.palette.textSecondary, align = TextAlign.Start, maxLines = 4)
                }
            }
        }
    }
}

@Composable
private fun DetalleEscuchaAutomix(i: InformeAutomix) {
    val o = Onix.current
    i.fuentes?.let { OnixText(it, size = o.text(14), color = o.palette.textSecondary, align = TextAlign.Start) }
    i.bloqueoFuente?.let {
        OnixText("${i.resultado} · $it", size = o.text(15), color = o.palette.textPrimary, align = TextAlign.Start, maxLines = 4)
        return
    }
    OnixText(if (i.alineacionActiva) "Alinear al ritmo · activado" else "Alinear al ritmo · desactivado", size = o.text(15),
        weight = FontWeight.Bold, color = o.palette.textPrimary, align = TextAlign.Start)
    val detalle = buildList {
        if (i.alineacionActiva) add(if (i.frasesActivas) "Frases · activadas" else "Frases · desactivadas")
        add(i.resultado)
        if (i.djActivo) {
            add(i.mezclaDj ?: "Mezcla DJ · sin margen o análisis suficiente")
            val armonia = i.armonia
            if (armonia != null) {
                val a = armonia.salida?.nombre ?: "—"
                val b = armonia.entrada?.nombre ?: "—"
                add("Tonalidad estimada · $a → $b")
                add("Camelot · ${armonia.afinidad.descripcion}")
                i.decisionArmonica?.let { add(it) }
            } else if (i.alineacionActiva && i.mezclaDj != null) {
                add("Compatibilidad armónica · desactivada")
            }
            i.presencia?.let { p ->
                val modo = when {
                    !p.intenso -> "desactivado"
                    i.presenciaAnteriorMs != null -> "entrada con más tiempo compartido"
                    i.intercambioMs > 0 && p.sesgo == null -> "relevo de graves marcado"
                    p.sesgo == null -> "activado · se mantiene la mezcla habitual"
                    p.sesgo > 0f -> "más presencia de la entrante"
                    p.sesgo < 0f -> "más presencia de la saliente"
                    else -> "más tiempo a niveles cercanos"
                }
                add("DJ intenso · $modo")
                if (i.intercambioMs > 0) add("Intercambio de graves en ${i.intercambioMs} ms")
                if (i.presenciaAnteriorMs == null) p.motivo?.let { add(it) }
                if (p.estimadaMs != null && p.habitualMs != null) {
                    val tiempo = "%.2f s".format(p.estimadaMs / 1000.0)
                    val habitual = when {
                        i.presenciaAnteriorMs != null -> " · %.2f s con el plan anterior".format(i.presenciaAnteriorMs / 1000.0)
                        p.sesgo != null -> " · %.2f s sin ajustar volúmenes".format(p.habitualMs / 1000.0)
                        else -> ""
                    }
                    add("Presencia compartida estimada · $tiempo$habitual")
                }
            }
            i.anticipacion?.let { add(it) }
            i.detalleRelevo?.let { add(it) }
            if (i.velocidadEntrada != 1.0) {
                val porcentaje = "%+.2f".format((i.velocidadEntrada - 1.0) * 100)
                add("Tempo de entrada $porcentaje % · sin cambiar el tono · regreso a 1×")
            }
        } else add("Mezcla DJ · desactivada")
        i.motivoFrase?.let { add(it) }
        if (i.bpmSalida != null || i.bpmEntrada != null) add("Pulso estimado · ${i.bpmSalida ?: "—"} → ${i.bpmEntrada ?: "—"} BPM")
        i.detectorSalida?.let { add("Ritmo final · $it") }
        i.detectorEntrada?.let { add("Ritmo inicial · $it") }
        i.compatibilidad?.takeIf { it != i.motivoRitmo }?.let { add(it) }
        i.perfil?.let { add(it.descripcion) }
        if (i.ordenMs != null) {
            add(if (i.compensar) "Compensación activa · adelanto previsto de ${i.anticipoMs} ms"
                else "Compensación desactivada")
        }
        i.calibracion?.let { add(it) }
        i.desfaseMs?.let { add("Desfase al entrar · $it ms · quedó en ${i.desfaseFinalMs} ms") }
        if (i.huecoMs > 0) add("Pausa más larga al revisar la mezcla · ${i.huecoMs} ms")
        i.lecturaFinal?.let { add("Final · $it") }
        i.lecturaEntrada?.let { add("Entrada · $it") }
        val plan = i.planMs
        if (plan != null) {
            i.motivoRitmo?.let { add(it) }
            i.duracionPrevistaMs?.let { add("Duración prevista · ${marcaAutomix(it)}") }
            i.motivoDuracion?.let { add(it) }
            add("Entrada prevista en la saliente · ${marcaAutomix(plan)}")
        }
        if (plan != null && i.ordenMs != null) {
            add("Orden de entrada · ${diferenciaAutomix(i.ordenMs - plan)} respecto al plan")
            add(i.audioMs?.let { "Inicio según Media3 · ${diferenciaAutomix(it - plan)} respecto al plan" }
                ?: "Inicio según Media3 · sin medición")
            i.audioMs?.let { add("De la orden al inicio de audio · ${it - i.ordenMs} ms") }
        }
        i.solapamientoMs?.let { add("Tiempo de cruce · ${marcaAutomix(it)}") }
        if (i.posicionEntradaMs > 0 || i.silencioFinalMs > 0) {
            add("Silencio previsto para omitir · ${i.silencioFinalMs} ms al final / ${i.posicionEntradaMs} ms al inicio")
        }
    }.joinToString("\n")
    OnixText(detalle, size = o.text(13), color = o.palette.textSecondary, align = TextAlign.Start, maxLines = Int.MAX_VALUE)
}

private fun marcaAutomix(ms: Long): String {
    return "%d:%02d.%03d".format(ms / 60_000, ms / 1000 % 60, ms % 1000)
}

private fun diferenciaAutomix(ms: Long): String {
    return if (ms > 0) "+$ms ms" else "$ms ms"
}

@Composable
private fun OpcionAutomix(nombre: String, detalle: String?, activa: Boolean, cambiar: (Boolean) -> Unit) {
    val o = Onix.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            OnixText(nombre, size = o.text(14), color = o.palette.textPrimary, align = TextAlign.Start)
            if (detalle != null) {
                OnixText(detalle, size = o.text(12), color = o.palette.textSecondary, align = TextAlign.Start, maxLines = 2)
            }
        }
        Switch(checked = activa, onCheckedChange = cambiar,
            modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = nombre })
    }
}

/**
 * "A continuación": la que suena y lo que sigue, en el orden en que va a sonar. Tocar salta;
 * la X la quita; mantener presionada y arrastrar la mueve (también con aleatorio).
 */
@Composable
fun QueueSheet(
    state: PlayerState,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    /** Con aleatorio: el nuevo orden de lo que sigue (posiciones reales). */
    onReorderShuffled: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
    alTerminar: dev.moros.onix.data.AlTerminar = dev.moros.onix.data.AlTerminar.SEGUIR,
    onAlTerminar: (dev.moros.onix.data.AlTerminar) -> Unit = {},
) {
    OnixSheet(onDismiss) {
        ColaContenido(state, onJump, onRemove, onMove, onReorderShuffled, alTerminar, onAlTerminar, llenar = false)
    }
}

/**
 * Lo de adentro de la cola (la que suena, "al terminar" y lo que sigue). Va en la hoja de la cola y en la cola que se
 * jala del reproductor nuevo. [llenar]: la lista ocupa el alto que quede (si no, hasta 480 dp).
 */
@Composable
fun androidx.compose.foundation.layout.ColumnScope.ColaContenido(
    state: PlayerState,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onReorderShuffled: (List<Int>) -> Unit,
    alTerminar: dev.moros.onix.data.AlTerminar,
    onAlTerminar: (dev.moros.onix.data.AlTerminar) -> Unit,
    llenar: Boolean,
    conSonando: Boolean = true,
) {
    val o = Onix.current
    val p = o.palette
    val haptico = LocalHapticFeedback.current

    // Copia local para que la fila se mueva al instante mientras arrastras.
    var orden by remember { mutableStateOf(state.upNext) }
    val listState = rememberLazyListState()
    val reorden = rememberReorderState(
        lista = listState,
        sePuedeMover = { it is String },
        onMove = { desde, hacia ->
            val i = orden.indexOfFirst { clave(it) == desde }
            val j = orden.indexOfFirst { clave(it) == hacia }
            if (i >= 0 && j >= 0) orden = orden.toMutableList().apply { add(j, removeAt(i)) }
        },
        onEnd = { key ->
            if (orden.map { it.index } == state.upNext.map { it.index }) return@rememberReorderState
            if (state.shuffle) {
                // En aleatorio el orden de lo que sigue no es el de la lista: se manda completo.
                onReorderShuffled(orden.map { it.index })
            } else {
                val movida = state.upNext.firstOrNull { clave(it) == key }
                val destino = orden.indexOfFirst { clave(it) == key }
                val base = state.upNext.firstOrNull()?.index
                if (movida != null && destino >= 0 && base != null) onMove(movida.index, base + destino)
            }
        },
    )
    LaunchedEffect(state.upNext) {
        if (reorden.arrastrando == null) orden = state.upNext
    }

    run {
        if (conSonando) state.song?.let { actual ->
            TituloSeccion("SONANDO")
            Fila(actual, actual = true, onClick = {}, onRemove = null)
            Spacer(Modifier.height(o.space(2)))
        }
        AutomixCola(state)
        TituloSeccion("AL TERMINAR LA COLA")
        Segmentos(alTerminar, onAlTerminar)
        Spacer(Modifier.height(o.space(2)))
        TituloSeccion(
            when {
                orden.isNotEmpty() -> "A CONTINUACIÓN · ${orden.size}"
                alTerminar == dev.moros.onix.data.AlTerminar.SEGUIR -> "BUSCANDO PARECIDAS…"
                else -> "NO HAY NADA DESPUÉS"
            },
        )
        // Dónde empieza lo que agregó "seguir con parecidas" (se muestra con su propio título).
        val primeraAuto = orden.indexOfFirst { it.parecidasA != null }
        LazyColumn(Modifier.fillMaxWidth().then(if (llenar) Modifier.weight(1f) else Modifier.heightIn(max = 480.dp)), state = listState) {
            itemsIndexed(orden, key = { _, e -> clave(e) }) { pos, e ->
                androidx.compose.foundation.layout.Column {
                if (pos == primeraAuto && pos >= 0) {
                    Spacer(Modifier.height(o.space(1)))
                    TituloSeccion("SIGUE · PARECIDAS A ${e.parecidasA.orEmpty().uppercase()}")
                }
                val key = clave(e)
                val arrastrada = reorden.arrastrando == key
                Fila(
                    e.song,
                    actual = false,
                    onClick = { onJump(e.index) },
                    onRemove = { onRemove(e.index) },
                    modifier = Modifier.arrastrarAlMantener(reorden, key) {
                        haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                    }.then(
                        if (arrastrada) {
                        Modifier
                            .zIndex(1f)
                            .graphicsLayer { translationY = reorden.desplazamiento }
                            .background(p.surface, RoundedCornerShape(10.dp))
                            .border(1.dp, p.borderStrong, RoundedCornerShape(10.dp))
                        } else {
                            Modifier.animateItem()
                        },
                    ),
                )
                }
            }
        }
    }
}

private fun clave(e: QueueEntry): String = "${e.index}-${e.song.id}"

@Composable
private fun Fila(
    song: Song,
    actual: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val o = Onix.current
    val p = o.palette
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .fillMaxWidth()
            .then(if (actual) Modifier.border(1.dp, p.borderStrong, shape) else Modifier)
            .clickableSinOnda(onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtThumb(song, 40.dp)
        Spacer(Modifier.width(o.space(2)))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            OnixText(song.title, size = o.text(14), color = p.textPrimary, weight = if (actual) FontWeight.SemiBold else FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            if (song.artist.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                OnixText(song.artist, size = o.text(12), color = p.textSecondary, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
        }
        if (onRemove != null) {
            ControlSlot(size = 40, onClick = onRemove) {
                Icon(Icons.Filled.Close, "Quitar de la cola", tint = p.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Elegir qué pasa al acabarse la cola: cuatro partes iguales, la elegida resaltada (sin rojo). */
@Composable
private fun Segmentos(actual: dev.moros.onix.data.AlTerminar, onPick: (dev.moros.onix.data.AlTerminar) -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(40.dp).border(1.dp, p.border, forma),
    ) {
        dev.moros.onix.data.AlTerminar.entries.forEach { m ->
            val elegido = m == actual
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(4.dp)
                    .background(if (elegido) p.surface else p.background, RoundedCornerShape(8.dp))
                    .then(if (elegido) Modifier.border(1.dp, p.borderStrong, RoundedCornerShape(8.dp)) else Modifier)
                    .clickableSinOnda { onPick(m) },
                contentAlignment = Alignment.Center,
            ) {
                OnixText(
                    m.corto,
                    size = o.text(13),
                    color = if (elegido) p.textPrimary else p.textSecondary,
                    weight = if (elegido) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    OnixText(
        when (actual) {
            dev.moros.onix.data.AlTerminar.SEGUIR -> "Agrega canciones parecidas (de internet o tuyas) sin tocar tus playlists"
            dev.moros.onix.data.AlTerminar.REPETIR -> "Vuelve a empezar la cola"
            dev.moros.onix.data.AlTerminar.REPETIR_UNA -> "Repite la canción que suena"
            dev.moros.onix.data.AlTerminar.DETENER -> "Se detiene al acabar"
        },
        size = o.text(12),
        color = p.textSecondary,
        align = TextAlign.Start,
        maxLines = 2,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    )
}
