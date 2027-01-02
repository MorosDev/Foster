package dev.moros.onix.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.moros.onix.data.AjustesEq
import dev.moros.onix.data.Ecualizador
import dev.moros.onix.playback.*
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.*

private fun hzEn(x: Float) = (20.0 * 1000.0.pow(x.coerceIn(0f, 1f).toDouble())).roundToInt()
private fun posicion(hz: Int) = (log10(hz / 20.0) / 3.0).toFloat().coerceIn(0f, 1f)
private fun dbTexto(db: Float) = (if (db > 0f) "+" else "") + ((db * 10).roundToInt() / 10f) + " dB"

@Composable
internal fun EstudioAudio(a: AjustesEq, cerrar: () -> Unit) {
    val context = LocalContext.current
    val base = Onix.current
    val inicio = Onix.inicio
    val letras = dev.moros.onix.theme.LetraFoster.elegidas
    val tema = remember(base, inicio, letras) {
        dev.moros.onix.theme.conLetras(base, letras).copy(
            palette = base.palette.copy(background = inicio.fondo, surface = inicio.tarjeta,
                border = inicio.linea, borderStrong = inicio.tenue, textPrimary = inicio.texto,
                textSecondary = inicio.tenue))
    }
    var original by rememberSaveable { mutableStateOf(false) }
    var igualar by rememberSaveable { mutableStateOf(true) }
    val escucha = when {
        !a.activo -> EscuchaEstudio.NORMAL
        original && igualar -> EscuchaEstudio.A_NIVELADA
        original -> EscuchaEstudio.ORIGINAL
        igualar -> EscuchaEstudio.B_NIVELADA
        else -> EscuchaEstudio.NORMAL
    }
    SideEffect { EscuchaEstudio.actual = escucha }
    DisposableEffect(Unit) {
        onDispose { EscuchaEstudio.actual = EscuchaEstudio.NORMAL }
    }
    val curva = remember(a) { a.curvaFoster() }
    val param = curva.modo == CurvaPro.PARAMETRICO
    var seleccion by rememberSaveable(curva.modo) { mutableIntStateOf(0) }
    val indice = seleccion.coerceIn(curva.puntos.indices)
    val actual = curva.puntos[indice]
    var deslizadores by rememberSaveable { mutableStateOf(false) }
    var espectro by rememberSaveable { mutableStateOf(true) }
    val respuesta = remember(curva) { RespuestaEq(curva) }
    val nivel by EstadoSalida.bajito.collectAsState()
    val realce = if (a.bajito) nivel * a.modoNocturno.bajito else 0f
    val margen = remember(respuesta, realce) { respuesta.margen(realce) }
    fun ajustar(guardar: Boolean = true, f: (AjustesEq) -> AjustesEq) =
        Ecualizador.cambiar(context, guardar, f)
    fun guardar() = ajustar { it }
    fun editar(i: Int, punto: BandaPro, fin: Boolean = false) {
        ajustar(fin) { datos ->
            val c = datos.curvaFoster()
            if (i !in c.puntos.indices) datos else
                datos.conCurva(c.copy(puntos = c.puntos.toMutableList().apply { set(i, punto.acotada()) }))
        }
    }

    Dialog(onDismissRequest = cerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        dev.moros.onix.theme.ConTema(tema) {
            val o = Onix.current
            val p = o.palette
            Column(Modifier.fillMaxSize().fondoDeFoster(p.background).systemBarsPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    OnixText("Foster Audio", size = o.text(24), color = p.textPrimary, weight = FontWeight.SemiBold,
                        align = TextAlign.Start, modifier = Modifier.weight(1f))
                    BotonEstudio("Listo", false, cerrar)
                }
                Opciones(listOf(false to "A · Original", true to "B · Foster"), a.activo && !original) { foster ->
                    original = !foster
                    if (foster && !a.activo) ajustar { it.copy(activo = true) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OnixText("Igualar volumen A/B", size = o.text(14), color = p.textPrimary,
                            align = TextAlign.Start, modifier = Modifier.weight(1f))
                        BotonEstudio(if (igualar) "Activado" else "Desactivado", igualar, { igualar = !igualar })
                    }
                    NotaEstudio(when {
                        !a.activo -> "Foster Audio está apagado. Pulsa B para activarlo."
                        original -> "Escuchas A temporalmente. Al salir volverás a Foster Audio."
                        igualar -> "Mide unos segundos de música y deja fijo el volumen de A y B, para que solo cambie el sonido."
                        else -> "Escuchas cada opción con su volumen real."
                    })
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OnixText(if (param) "Paramétrico" else "Gráfico · ${curva.modo} bandas",
                            size = o.text(16), color = p.textPrimary, weight = FontWeight.SemiBold,
                            align = TextAlign.Start, modifier = Modifier.weight(1f))
                        BotonEstudio("Espectro", espectro, { espectro = !espectro })
                    }
                    GraficaEstudio(curva, respuesta, indice, espectro, { seleccion = it }, ::editar, ::guardar)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (t in listOf("20 Hz", "80", "315", "1.25k", "5k", "20k")) {
                            OnixText(t, size = o.text(11), color = p.textSecondary)
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CurvaPro.modos.forEach { modo ->
                            BotonEstudio(if (modo == 0) "Paramétrico" else "$modo", modo == curva.modo, {
                                if (modo != curva.modo) ajustar {
                                    it.conCurva(CurvaPro.crear(modo, curva))
                                }
                            })
                        }
                    }
                    NotaEstudio(if (param) "Arrastra un punto para mover su frecuencia y ganancia. Una Q alta afecta un intervalo más estrecho."
                        else "Toca una banda o arrastra su punto arriba y abajo. La línea muestra la respuesta del ecualizador.")
                    if (!param) {
                        BotonEstudio(if (deslizadores) "Ocultar barras" else "Mostrar barras", deslizadores, { deslizadores = !deslizadores })
                        if (deslizadores) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(curva.puntos) { i, b ->
                                Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    OnixText(dbTexto(b.db), size = o.text(11), color = p.textSecondary)
                                    BarraVertical(b.db, -12f, 12f) { v, soltar ->
                                        seleccion = i
                                        editar(i, b.copy(db = (v * 2).roundToInt() / 2f), soltar)
                                    }
                                    OnixText(Ecualizador.etiqueta(b.hz), size = o.text(12), color = p.textPrimary)
                                }
                            }
                        }
                    }
                    val fila = rememberLazyListState()
                    LaunchedEffect(indice, curva.modo) {
                        if (fila.layoutInfo.visibleItemsInfo.none { it.index == indice }) fila.scrollToItem(indice)
                    }
                    LazyRow(state = fila, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(curva.puntos) { i, b ->
                            val texto = if (param) "${i + 1} · ${b.hz} Hz" else "${b.hz} Hz"
                            BotonEstudio(if (b.activa) texto else "$texto · apagado", i == indice, { seleccion = i })
                        }
                    }
                    Column(Modifier.fillMaxWidth().background(p.surface, RoundedCornerShape(o.cardRadius)).padding(16.dp)) {
                        if (param) {
                            ControlEstudio("Frecuencia", "${actual.hz} Hz", posicion(actual.hz), 0f..1f,
                                { editar(indice, actual.copy(hz = hzEn(it))) }, ::guardar,
                                { paso -> editar(indice, actual.copy(hz = actual.hz + paso), true) })
                        }
                        ControlEstudio("Ganancia", dbTexto(actual.db), actual.db, -12f..12f,
                            { editar(indice, actual.copy(db = (it * 10).roundToInt() / 10f)) }, ::guardar,
                            { paso -> editar(indice, actual.copy(db = ((actual.db + paso * 0.1f) * 10).roundToInt() / 10f), true) })
                        if (param) {
                            ControlEstudio("Factor Q", actual.q.toString(), actual.q, 0.25f..12f,
                                { editar(indice, actual.copy(q = (it * 20).roundToInt() / 20f)) }, ::guardar,
                                { paso -> editar(indice, actual.copy(q = (actual.q * 20 + paso).roundToInt() / 20f), true) })
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BotonEstudio(if (actual.activa) "Activo" else "Inactivo", actual.activa,
                                    { editar(indice, actual.copy(activa = !actual.activa), true) })
                                if (curva.puntos.size < 10) BotonEstudio("Añadir", false, {
                                    val puntos = curva.puntos + BandaPro(1000)
                                    ajustar { it.conCurva(curva.copy(puntos = puntos)) }
                                    seleccion = puntos.lastIndex
                                })
                                if (curva.puntos.size > 1) BotonEstudio("Quitar", false, {
                                    ajustar { it.conCurva(curva.copy(puntos = curva.puntos.filterIndexed { i, _ -> i != indice })) }
                                    seleccion = (indice - 1).coerceAtLeast(0)
                                })
                            }
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotonEstudio("Banda a cero", false, { editar(indice, actual.copy(db = 0f), true) })
                        BotonEstudio("Curva plana", false, {
                            ajustar { it.conCurva(curva.copy(puntos = curva.puntos.map { punto -> punto.copy(db = 0f) })) }
                        })
                    }
                    TituloSeccion("SALIDA")
                    Opciones(listOf(false to "Manual", true to "Compensación"), a.compensar) { v -> ajustar { it.copy(compensar = v) } }
                    NotaEstudio(if (a.compensar) "Margen automático de ${dbTexto(-margen)} por EQ y Volumen bajito. Previo manual de ${dbTexto(a.previoDb)}."
                        else "El limitador de picos sigue activo. La compensación reduce la entrada según la curva.")
                    ControlEstudio("Preamplificación", dbTexto(a.previoDb), a.previoDb, -12f..0f,
                        { v -> ajustar(false) { it.copy(previoDb = (v * 10).roundToInt() / 10f) } }, ::guardar)
                    ControlEstudio("Graves adaptativos", "${(a.graves * 100).roundToInt()} %", a.graves, 0f..1f,
                        { v -> ajustar(false) { it.copy(graves = v) } }, ::guardar)
                    ControlEstudio("Amplitud estéreo", "${(a.amplitud * 100).roundToInt()} %", a.amplitud, 0f..2f,
                        { v -> ajustar(false) { it.copy(amplitud = if (abs(v - 1f) < 0.03f) 1f else v) } }, ::guardar)
                    NotaEstudio("Al ampliar el estéreo, los graves por debajo de 150 Hz se acercan al centro.")
                    ControlEstudio("Balance", when {
                        a.balance == 0f -> "Centro"
                        a.balance < 0f -> "Izq. ${(-a.balance * 100).roundToInt()} %"
                        else -> "Der. ${(a.balance * 100).roundToInt()} %"
                    }, a.balance, -1f..1f, { v -> ajustar(false) { it.copy(balance = if (abs(v) < 0.03f) 0f else v) } }, ::guardar)
                    CompresorEstudio(a, ::ajustar)
                    MedidoresEstudio(a) { cambio -> ajustar(true, cambio) }
                    EscuchaExtra(a) { cambio -> ajustar(true, cambio) }
                    PerfilesEstudio(a, { cambio -> ajustar(true, cambio) }, { original = false })
                    PerfilPorSalidaEstudio(a)
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}

@Composable
private fun CompresorEstudio(a: AjustesEq, ajustar: (Boolean, (AjustesEq) -> AjustesEq) -> Unit) {
    val c = a.compresor.acotado()
    fun mover(guardar: Boolean = false, f: (Compresor) -> Compresor) = ajustar(guardar) { it.copy(compresor = f(it.compresor).acotado()) }
    val fin = { ajustar(true) { it } }
    TituloSeccion("COMPRESOR")
    InterruptorEstudio("Compresor", c.activo) { v -> mover(true) { it.copy(activo = v) } }
    NotaEstudio("Acerca lo fuerte a lo suave. El volumen se compensa solo, para que compares el sonido y no cuál suena más fuerte.")
    if (!c.activo) return
    if (a.activo) {
        val ciclo = LocalLifecycleOwner.current.lifecycle
        var baja by remember { mutableStateOf(0f) }
        LaunchedEffect(ciclo) {
            ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    baja = LecturaEstudio.principal?.movimientoDb ?: 0f
                    delay(120)
                }
            }
        }
        NotaEstudio("Ahora mueve ${dbTexto(baja)}" + if (a.modoNocturno != Nocturno.APAGADO) ", junto con el modo nocturno." else ".")
    }
    ControlEstudio("Umbral", dbTexto(c.umbralDb), c.umbralDb, Compresor.UMBRAL,
        { v -> mover { it.copy(umbralDb = v.roundToInt().toFloat()) } }, fin)
    ControlEstudio("Proporción", "${c.proporcion}:1", c.proporcion, Compresor.PROPORCION,
        { v -> mover { it.copy(proporcion = (v * 2).roundToInt() / 2f) } }, fin)
    ControlEstudio("Ataque", "${c.ataqueMs.roundToInt()} ms", c.ataqueMs, Compresor.ATAQUE,
        { v -> mover { it.copy(ataqueMs = v.roundToInt().toFloat()) } }, fin)
    ControlEstudio("Recuperación", "${c.recuperacionMs.roundToInt()} ms", c.recuperacionMs, Compresor.RECUPERACION,
        { v -> mover { it.copy(recuperacionMs = (v / 10).roundToInt() * 10f) } }, fin)
    NotaEstudio("Umbral más bajo y proporción más alta comprimen más. Un ataque lento deja pasar los golpes; uno rápido los aplana.")
}

@Composable
private fun MedidoresEstudio(a: AjustesEq, actualizar: ((AjustesEq) -> AjustesEq) -> Unit) {
    val ciclo = LocalLifecycleOwner.current.lifecycle
    var niveles by remember { mutableStateOf("") }
    var picos by remember { mutableStateOf("") }
    LaunchedEffect(ciclo) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val sesion = Any()
            LecturaEstudio.sesion = sesion
            try {
                fun cifra(v: Double?) = if (v == null || !v.isFinite()) "—" else ((v * 10).roundToInt() / 10.0).toString()
                while (true) {
                    val m = LecturaEstudio.principal?.lectura
                    niveles = "Integrada ${cifra(m?.sonoridad?.lufs())} LUFS · 3 s ${cifra(m?.takeIf { it.sesion === sesion }?.sonoridad?.corto)} LUFS"
                    val pico = m?.let { 20 * log10(it.pico.toDouble()) }
                    val reduccion = m?.takeIf { it.protegida }?.let { -20 * log10(it.minima.toDouble()) }
                    picos = "Pico máx. ${cifra(pico)} dBTP · Reducción máx. ${cifra(reduccion)} dB"
                    delay(200)
                }
            } finally {
                if (LecturaEstudio.sesion === sesion) LecturaEstudio.sesion = null
            }
        }
    }
    TituloSeccion("PICOS Y SONORIDAD")
    InterruptorEstudio("True Peak · 4×", a.picoReal) { v -> actualizar { it.copy(picoReal = v) } }
    NotaEstudio(when {
        !a.picoReal -> "Protege de picos entre muestras. Al activarlo añade unos 2 ms de retardo."
        !a.activo || !a.foster -> "En espera. Enciende Foster Audio para activar la protección."
        else -> "Objetivo de −1 dBTP con margen de seguridad. Protege A y B por igual."
    })
    NotaEstudio(niveles)
    NotaEstudio(picos)
    NotaEstudio("Solo se mide la pista principal mientras ves el Estudio, antes del volumen de salida. Se conservan la sonoridad integrada y los máximos al volver a la misma pista.")
    BotonEstudio("Reiniciar medición", false, { LecturaEstudio.principal?.reiniciarLectura() })
}

@Composable
private fun EscuchaExtra(a: AjustesEq, actualizar: ((AjustesEq) -> AjustesEq) -> Unit) {
    val bajito by EstadoSalida.bajito.collectAsState()
    val salida by EstadoSalida.actual.collectAsState()
    TituloSeccion("AL ESCUCHAR")
    InterruptorEstudio("Volumen parejo", a.volumenParejo) { v -> actualizar { it.copy(volumenParejo = v) } }
    NotaEstudio("Reduce las diferencias entre canciones cuando hay una medición disponible. " +
        "Funciona aunque Foster Audio esté apagado.")
    if (a.volumenParejo) {
        val objetivo = a.objetivoLufs.coerceIn(-20, -12)
        Opciones(listOf(-20 to "−20", -18 to "−18", -16 to "−16", -14 to "−14", -12 to "−12"), objetivo) { v ->
            actualizar { it.copy(objetivoLufs = v) }
        }
        NotaEstudio("Objetivo de $objetivo LUFS (predeterminado −14). Cada pista puede bajar hasta 12 dB o subir hasta 3 dB.")
    }
    TituloSeccion("MODO NOCTURNO")
    Opciones(Nocturno.entries.map { it.ordinal to it.titulo }, a.modoNocturno.ordinal) { v -> actualizar { it.copy(nocturno = v) } }
    NotaEstudio(if (a.modoNocturno == Nocturno.APAGADO)
        "Para escuchar quedito: dentro de cada canción sube lo que casi no se oye y contiene los golpes."
        else "Sube hasta ${a.modoNocturno.sube.roundToInt()} dB lo bajito y contiene lo fuerte. Con él, Volumen bajito realza menos.")
    InterruptorEstudio("Volumen bajito", a.bajito) { v -> actualizar { it.copy(bajito = v) } }
    NotaEstudio(when {
        !a.bajito -> "Con el volumen del celular bajo, realza los graves y agudos que el oído deja de percibir."
        !a.activo -> "Se activa con Foster Audio encendido (B)."
        bajito > 0f -> "Ahora realza ${(bajito * 100).roundToInt()} %. Entre más bajes el volumen, más realza."
        else -> "Con tu volumen de ahora no hace falta. Empieza a realzar debajo de la mitad."
    })
    InterruptorEstudio("Mezcla para audífonos", a.cruce) { v -> actualizar { it.copy(cruce = v) } }
    NotaEstudio(when {
        !a.cruce -> "Con audífonos, acerca al centro los graves que suenan de un solo lado, como al oír bocinas. Cansa menos en canciones con el estéreo muy abierto."
        !a.activo -> "Se activa con Foster Audio encendido (B)."
        salida?.tipo(a) == TipoSalida.AUDIFONOS -> "Activa en ${salida?.nombre}."
        else -> "Inactiva. La salida debe identificarse como audífonos."
    })
}

@Composable
private fun PerfilPorSalidaEstudio(a: AjustesEq) {
    val context = LocalContext.current
    val o = Onix.current
    val salida by EstadoSalida.actual.collectAsState()
    TituloSeccion("PERFIL POR SALIDA")
    val s = salida
    if (s == null) {
        NotaEstudio("Pon una canción para saber por dónde suena.")
        return
    }
    OnixText("Ahora suena por: ${s.nombre}", size = o.text(14), color = o.palette.textPrimary, weight = FontWeight.SemiBold,
        align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    if (a.perfiles.isEmpty()) {
        NotaEstudio("Guarda un perfil arriba para elegirlo en esta salida.")
        return
    }
    val elegido = a.perfiles.firstOrNull { it.nombre.equals(a.porSalida[s.clave], true) }?.nombre
    NotaEstudio(when {
        a.salidaTemporal == s.clave -> "El perfil se usará solo esta vez. Puedes activar Recordar en el menú de salida del reproductor."
        elegido == null -> "Elige un perfil y se pondrá solo cada vez que suene por aquí."
        else -> "Al cambiar a otra salida sin perfil, regresa lo que tenías antes."
    })
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotonEstudio("Ninguno", elegido == null, { if (elegido != null) PerfilPorSalida.asignar(context, s, null) })
        for (p in a.perfiles) {
            BotonEstudio(p.nombre, p.nombre == elegido, { if (p.nombre != elegido) PerfilPorSalida.asignar(context, s, p.nombre) })
        }
    }
    val otras = a.porSalida.filterKeys { it != s.clave }.filterValues { n -> a.perfiles.any { it.nombre.equals(n, true) } }
    if (otras.isNotEmpty()) NotaEstudio("Otras salidas: " + otras.entries.joinToString(" · ") { (clave, n) ->
        "${nombreDeClave(clave)} → $n"
    })
}

private fun nombreDeClave(clave: String) = when {
    clave == "altavoz" -> "Bocina del celular"
    clave == "cable" -> "Audífonos de cable"
    clave == "auricular" -> "Auricular"
    ':' in clave -> clave.substringAfter(':')
    else -> clave
}

@Composable
private fun InterruptorEstudio(nombre: String, valor: Boolean, cambiar: (Boolean) -> Unit) {
    val o = Onix.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OnixText(nombre, size = o.text(14), color = o.palette.textPrimary, align = TextAlign.Start, modifier = Modifier.weight(1f))
        BotonEstudio(if (valor) "Activado" else "Desactivado", valor, { cambiar(!valor) })
    }
}

@Composable
private fun NotaEstudio(t: String) {
    val o = Onix.current
    OnixText(t, size = o.text(13), color = o.palette.textSecondary, maxLines = 5, align = TextAlign.Start,
        modifier = Modifier.fillMaxWidth())
}

@Composable
private fun BotonEstudio(t: String, marcado: Boolean, accion: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.cardRadius)
    Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(forma)
        .background(if (marcado) p.textPrimary else p.surface)
        .border(1.dp, if (marcado) p.textPrimary else p.border, forma)
        .semantics { selected = marcado }.clickableSinOnda { accion() }
        .padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        OnixText(t, size = o.text(13), color = if (marcado) p.background else p.textPrimary, weight = FontWeight.Medium)
    }
}

@Composable
private fun ControlEstudio(
    nombre: String, valor: String, v: Float, rango: ClosedFloatingPointRange<Float>,
    mover: (Float) -> Unit, fin: () -> Unit, paso: ((Int) -> Unit)? = null,
) {
    val o = Onix.current
    val p = o.palette
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OnixText(nombre, size = o.text(14), color = p.textPrimary, align = TextAlign.Start, modifier = Modifier.weight(1f))
            OnixText(valor, size = o.text(14), color = p.textPrimary, weight = FontWeight.SemiBold)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (paso != null) BotonEstudio("−", false, { paso(-1) })
            Slider(value = v, onValueChange = mover, valueRange = rango, onValueChangeFinished = fin,
                colors = SliderDefaults.colors(thumbColor = p.textPrimary, activeTrackColor = p.textPrimary, inactiveTrackColor = p.borderStrong),
                modifier = Modifier.weight(1f).semantics { contentDescription = "$nombre, $valor" })
            if (paso != null) BotonEstudio("+", false, { paso(1) })
        }
    }
}

@Composable
private fun PerfilesEstudio(a: AjustesEq, actualizar: ((AjustesEq) -> AjustesEq) -> Unit, escuchar: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val contexto = LocalContext.current
    var nombre by rememberSaveable { mutableStateOf("") }
    var borrar by rememberSaveable { mutableStateOf<String?>(null) }
    TituloSeccion("MIS PERFILES")
    NotaEstudio("Guarda las bandas, la compensación y todos los ajustes de salida.")
    OnixField(nombre, { nombre = it.take(28) }, "Nombre del perfil")
    val n = nombre.trim()
    if (n.isNotBlank()) {
        val existe = a.perfiles.any { it.nombre.equals(n, true) }
        BotonEstudio(if (existe) "Reemplazar perfil" else "Guardar perfil", true, {
            actualizar { datos ->
                PerfilPorSalida.guardar(datos, n)
            }
            nombre = ""
        })
    }
    for (perfil in a.perfiles) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickableSinOnda { actualizar { it.aplicar(perfil) }; escuchar(); borrar = null }.padding(vertical = 8.dp)) {
                OnixText(perfil.nombre, size = o.text(15), color = p.textPrimary, weight = FontWeight.SemiBold, maxLines = 2)
                val tipo = if (perfil.curva.modo == 0) "Paramétrico" else "${perfil.curva.modo} bandas"
                NotaEstudio(if (a.activo && perfil.copy(bajito = perfil.bajito ?: a.bajito, cruce = perfil.cruce ?: a.cruce,
                    compresor = perfil.compresor ?: a.compresor.copy(activo = false)) == a.perfil(perfil.nombre)) "$tipo · En uso" else "$tipo · Aplicar")
            }
            if (borrar == perfil.nombre) {
                BotonEstudio("Cancelar", false, { borrar = null })
                BotonEstudio("Eliminar", false, {
                    actualizar { PerfilPorSalida.eliminar(it, perfil.nombre, PerfilPorSalida.ultimaClave(contexto)) }
                    borrar = null
                })
            } else BotonEstudio("Borrar", false, { borrar = perfil.nombre })
        }
    }
}

@Composable
private fun GraficaEstudio(
    curva: CurvaPro, respuesta: RespuestaEq, indice: Int, espectro: Boolean,
    seleccionar: (Int) -> Unit, editar: (Int, BandaPro, Boolean) -> Unit, fin: () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    val puntos by rememberUpdatedState(curva.puntos)
    val cambiar by rememberUpdatedState(editar)
    val elegir by rememberUpdatedState(seleccionar)
    val guardar by rememberUpdatedState(fin)
    val trazo = remember(respuesta) { FloatArray(161) { respuesta.db(hzEn(it / 160f).toDouble()) } }
    var barras by remember { mutableStateOf(FloatArray(0)) }
    var fs by remember { mutableIntStateOf(0) }
    if (espectro) {
        val ciclo = LocalLifecycleOwner.current.lifecycle
        val intervalo by rememberUpdatedState(if (quieto()) 160L else 65L)
        LaunchedEffect(ciclo) {
            ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val captura = CapturaAudio()
                val analizador = AnalizadorFoster()
                EspectroFoster.captura = captura
                try {
                    while (true) {
                        barras = withContext(Dispatchers.Default) { analizador.leer(captura) }
                        fs = analizador.frecuencia
                        delay(intervalo)
                    }
                } finally {
                    if (EspectroFoster.captura === captura) EspectroFoster.captura = null
                }
            }
        }
    }
    fun cerca(x: Float, y: Float): Int = puntos.indices.minByOrNull { i ->
        val punto = puntos[i]
        val dx = posicion(punto.hz) - x
        val dy = (0.5f - punto.db / 32f - y)
        dx * dx + (if (curva.modo == 0) dy * dy * 0.25f else 0f)
    } ?: 0
    Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(o.cardRadius)).background(p.surface).padding(8.dp)) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp)
            .semantics { contentDescription = "Curva del ecualizador. Ajusta cada banda con los controles inferiores." }
            .pointerInput(curva.modo, curva.puntos.size) {
                detectTapGestures { elegido -> elegir(cerca(elegido.x / size.width, elegido.y / size.height)) }
            }
            .pointerInput(curva.modo, curva.puntos.size) {
                var banda = 0
                detectDragGestures(
                    onDragStart = {
                        banda = cerca(it.x / size.width, it.y / size.height)
                        elegir(banda)
                    },
                    onDragEnd = { guardar() }, onDragCancel = { guardar() },
                ) { cambio, _ ->
                    cambio.consume()
                    val anterior = puntos[banda]
                    val hz = if (curva.modo == 0) hzEn(cambio.position.x / size.width) else anterior.hz
                    val db = ((0.5f - cambio.position.y / size.height) * 320).roundToInt() / 10f
                    cambiar(banda, anterior.copy(hz = hz, db = db), false)
                }
            }) {
            fun y(db: Float) = size.height * (0.5f - db.coerceIn(-16f, 16f) / 32f)
            if (espectro && barras.isNotEmpty()) {
                val ancho = size.width / barras.size
                for (i in barras.indices) {
                    val h = size.height * barras[i]
                    drawRect(p.textSecondary.copy(alpha = 0.26f), Offset(i * ancho, size.height - h), Size(ancho * 0.76f, h))
                }
            }
            for (i in 0..5) drawLine(p.border, Offset(size.width * i / 5, 0f), Offset(size.width * i / 5, size.height))
            for (db in listOf(-12f, -6f, 0f, 6f, 12f)) {
                drawLine(if (db == 0f) p.borderStrong else p.border, Offset(0f, y(db)), Offset(size.width, y(db)), if (db == 0f) 2.dp.toPx() else 1.dp.toPx())
            }
            val linea = Path()
            linea.moveTo(0f, y(trazo[0]))
            for (i in 1..trazo.lastIndex) linea.lineTo(size.width * i / trazo.lastIndex, y(trazo[i]))
            drawPath(linea, p.textPrimary, style = Stroke(2.dp.toPx()))
            for (i in puntos.indices) {
                val punto = puntos[i]
                val pos = Offset(posicion(punto.hz) * size.width, y(punto.db))
                drawCircle(p.surface, 4.dp.toPx(), pos)
                drawCircle(if (punto.activa) p.textPrimary else p.textSecondary, 3.dp.toPx(), pos,
                    style = if (punto.activa) androidx.compose.ui.graphics.drawscope.Fill else Stroke(1.dp.toPx()))
                if (i == indice) drawCircle(p.textPrimary, 7.dp.toPx(), pos, style = Stroke(2.dp.toPx()))
            }
        }
        OnixText("+12 dB", size = o.text(10), color = p.textSecondary, modifier = Modifier.align(Alignment.TopStart))
        OnixText("−12 dB", size = o.text(10), color = p.textSecondary, modifier = Modifier.align(Alignment.BottomStart))
        if (espectro) OnixText(if (fs == 0) "Sin señal" else "$fs Hz", size = o.text(10), color = p.textSecondary,
            modifier = Modifier.align(Alignment.TopEnd))
    }
}
