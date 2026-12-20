package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import dev.moros.onix.data.AlTerminar
import dev.moros.onix.data.EntreCanciones
import dev.moros.onix.data.Letras
import dev.moros.onix.data.Perfil
import dev.moros.onix.playback.Fuentes
import dev.moros.onix.theme.BuiltInThemes
import dev.moros.onix.theme.ConLetraInter
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.OnixTheme
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch
import java.util.Locale

/** Lo que se cambia fuera de Ajustes: el buscador lo encuentra y "Ir" lleva ahí. */
enum class DestinoAjuste(val donde: String) {
    ECUALIZADOR("el reproductor"),
    VELOCIDAD("el reproductor"),
    TEMPORIZADOR("el reproductor"),
    LETRA("la letra"),
    ROLO("el menú de Rolo"),
}

private enum class Categoria(val nombre: String) {
    REPRODUCCION("Reproducción"),
    APARIENCIA("Apariencia"),
    LETRAS("Letras"),
    ESPACIO("Espacio y respaldo"),
    PRIVACIDAD("Privacidad"),
    AYUDA("Ayuda"),
}

/** Un renglón del buscador: abre su sección, hace algo, o dice dónde vive. */
private class Buscable(val texto: String, val categoria: Categoria? = null, val destino: DestinoAjuste? = null, val accion: (() -> Unit)? = null)

/**
 * Ajustes: solo lo que cambia la app de verdad (lo que se cambia al escuchar vive donde se usa; el buscador lo
 * encuentra y lleva ahí). Arriba buscador y perfil; abajo un índice en 3 grupos que abre cada sección.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun AjustesScreen(
    current: OnixTheme,
    acciones: MenuActions,
    perfil: Perfil,
    alTerminar: AlTerminar,
    onAlTerminar: (AlTerminar) -> Unit,
    entre: EntreCanciones,
    onEntre: (EntreCanciones) -> Unit,
    /** Segundos del fundido (cuando "Entre canciones" es Fundido). */
    fundido: Int,
    onFundido: (Int) -> Unit,
    incluirWhatsApp: Boolean,
    detenerAlCerrar: Boolean,
    respaldoAuto: Boolean,
    /** Tus canciones del celular (para lo que ocupan). */
    idsMusica: List<Long>,
    onPerfilYRespaldo: () -> Unit,
    onVerBienvenida: () -> Unit,
    onBack: () -> Unit,
    onIr: (DestinoAjuste) -> Unit,
    onBuscarActualizacion: () -> Unit = {},
    /** Volver a leer la música del celular (botón de la guía "Una canción tuya no abre"). */
    onReleerMusica: () -> Unit = {},
) {
    val e = Onix.inicio
    val context = LocalContext.current
    var abierta by rememberSaveable { mutableStateOf<String?>(null) }
    var verProblemas by rememberSaveable { mutableStateOf(false) }
    var verLicencias by rememberSaveable { mutableStateOf(false) }
    var consulta by rememberSaveable { mutableStateOf("") }
    BackHandler {
        when {
            abierta != null -> abierta = null
            consulta.isNotEmpty() -> consulta = ""
            else -> onBack()
        }
    }

    val buscables = remember {
        listOf(
            Buscable("Tema", Categoria.APARIENCIA),
            Buscable("Fundido entre canciones", Categoria.REPRODUCCION),
            Buscable("Automix", Categoria.REPRODUCCION),
            Buscable("Al terminar la cola", Categoria.REPRODUCCION),
            Buscable("Repetir", Categoria.REPRODUCCION),
            Buscable("Al quitar de recientes", Categoria.REPRODUCCION),
            Buscable("Audios de WhatsApp", Categoria.REPRODUCCION),
            Buscable("Guardar letras sin conexión", Categoria.LETRAS),
            Buscable("Borrar letras guardadas", Categoria.LETRAS),
            Buscable("Borrar caché", Categoria.ESPACIO),
            Buscable("Espacio en el celular", Categoria.ESPACIO),
            Buscable("Respaldo", Categoria.ESPACIO),
            Buscable("Exportar e importar perfil", Categoria.ESPACIO),
            Buscable("Servicios de internet", Categoria.PRIVACIDAD),
            Buscable("MusicBrainz y radios", Categoria.PRIVACIDAD),
            Buscable("Problemas comunes", Categoria.AYUDA),
            Buscable("Últimas pausas", Categoria.AYUDA),
            Buscable("Último cierre inesperado", Categoria.AYUDA),
            Buscable("Reporte de cierres", Categoria.AYUDA),
            Buscable("Diagnóstico", Categoria.AYUDA),
            Buscable("Ver la bienvenida", Categoria.AYUDA),
            Buscable("Buscar actualización", accion = onBuscarActualizacion),
            Buscable("Licencias", accion = { verLicencias = true }),
            Buscable("Ecualizador", destino = DestinoAjuste.ECUALIZADOR),
            Buscable("Velocidad", destino = DestinoAjuste.VELOCIDAD),
            Buscable("Temporizador para dormir", destino = DestinoAjuste.TEMPORIZADOR),
            Buscable("Estilo de la letra", destino = DestinoAjuste.LETRA),
            Buscable("Tamaño de la letra", destino = DestinoAjuste.LETRA),
            Buscable("Voz de Rolo", destino = DestinoAjuste.ROLO),
            Buscable("Callar a Rolo", destino = DestinoAjuste.ROLO),
        )
    }

    ConLetraInter {
        Box(Modifier.fillMaxSize().background(e.fondo).clickableSinOnda {}) {
            AnimatedContent(
                targetState = abierta?.let { n -> Categoria.entries.firstOrNull { it.name == n } },
                transitionSpec = {
                    val entra = targetState != null
                    (slideInHorizontally(tween(380)) { if (entra) it else -it / 4 }) togetherWith
                        (slideOutHorizontally(tween(380)) { if (entra) -it / 4 else it })
                },
                label = "ajustes",
            ) { cat ->
                if (cat == null) {
                    Indice(
                        perfil = perfil,
                        consulta = consulta,
                        onConsulta = { consulta = it },
                        buscables = buscables,
                        resumen = { c ->
                            when (c) {
                                Categoria.REPRODUCCION -> if (entre == EntreCanciones.FUNDIDO) "Fundido $fundido s" else nombreEntre(entre)
                                Categoria.APARIENCIA -> current.name
                                Categoria.LETRAS -> if (Letras.guardarLocal(context)) "Se guardan" else "Solo en línea"
                                else -> ""
                            }
                        },
                        onAbrir = { abierta = it.name },
                        onIr = onIr,
                        onPerfil = onPerfilYRespaldo,
                        onBuscarActualizacion = onBuscarActualizacion,
                        onLicencias = { verLicencias = true },
                        onBack = onBack,
                    )
                } else {
                    PaginaAjuste(cat.nombre, onAtras = { abierta = null }) {
                        when (cat) {
                            Categoria.REPRODUCCION -> Reproduccion(entre, onEntre, fundido, onFundido, alTerminar, onAlTerminar,
                                detenerAlCerrar, acciones.onDetenerAlCerrar, incluirWhatsApp, acciones.onIncluirWhatsApp)
                            Categoria.APARIENCIA -> Apariencia(current) { acciones.onSelectTheme(it) }
                            Categoria.LETRAS -> LetrasAjuste { onIr(DestinoAjuste.LETRA) }
                            Categoria.ESPACIO -> Espacio(idsMusica, respaldoAuto, onPerfilYRespaldo)
                            Categoria.PRIVACIDAD -> Privacidad()
                            Categoria.AYUDA -> Ayuda({ verProblemas = true }, onVerBienvenida)
                        }
                    }
                }
            }
            if (verLicencias) Licencias(onBack = { verLicencias = false })
            if (verProblemas) ProblemasComunes(onBack = { verProblemas = false }, alReleer = onReleerMusica, alActualizar = onBuscarActualizacion)
        }
    }
}

const val VERSION_ONIX = "v4.5.0 · Foster"

private fun nombreEntre(m: EntreCanciones) = when (m) {
    EntreCanciones.CORTE -> "Corte"
    EntreCanciones.FUNDIDO -> "Fundido"
    EntreCanciones.AUTOMIX -> "Automix"
}

// ───────────────────────── Índice ─────────────────────────

@Composable
private fun Indice(
    perfil: Perfil,
    consulta: String,
    onConsulta: (String) -> Unit,
    buscables: List<Buscable>,
    resumen: (Categoria) -> String,
    onAbrir: (Categoria) -> Unit,
    onIr: (DestinoAjuste) -> Unit,
    onPerfil: () -> Unit,
    onBuscarActualizacion: () -> Unit,
    onLicencias: () -> Unit,
    onBack: () -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Box(Modifier.padding(start = 8.dp).size(48.dp).clip(CircleShape).clickableSinOnda(onBack), contentAlignment = Alignment.Center) {
            Icon(IconosAjustes.atras, "Volver", tint = e.texto, modifier = Modifier.size(24.dp))
        }
        OnixText("Ajustes", size = o.text(32), color = e.texto, weight = FontWeight.ExtraBold, align = TextAlign.Start,
            letterSpacing = (-0.6).sp, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp))
        // Buscador
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp).clip(RoundedCornerShape(24.dp))
                .background(e.tarjeta).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(IconosAjustes.lupa, null, tint = e.tenue, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (consulta.isEmpty()) OnixText("Buscar en ajustes", size = o.text(15), color = e.tenue, align = TextAlign.Start)
                BasicTextField(
                    consulta, onConsulta, singleLine = true, cursorBrush = SolidColor(e.texto),
                    textStyle = TextStyle(color = e.texto, fontSize = o.text(15), fontFamily = o.bodyFont),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (consulta.isNotEmpty()) {
                Box(Modifier.size(32.dp).clickableSinOnda { onConsulta("") }, contentAlignment = Alignment.Center) {
                    Icon(IconosRepro.quitar, "Borrar", tint = e.tenue, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val q = normalizarAjuste(consulta.trim())
        if (q.isNotEmpty()) {
            val hallados = buscables.filter { normalizarAjuste(it.texto).contains(q) }
            if (hallados.isEmpty()) {
                OnixText("Nada con ese nombre.", size = o.text(13), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(16.dp))
            } else Grupo {
                hallados.forEachIndexed { i, b ->
                    if (i > 0) Separador()
                    val destino = b.destino
                    if (destino != null) {
                        Renglon(IconosAjustes.lejos, b.texto, "Está en ${destino.donde}", onClick = { onIr(destino) }) {
                            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(e.texto).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                OnixText("Ir", size = o.text(13), color = e.fondo, weight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        val cat = b.categoria
                        Renglon(cat?.let { iconoDe(it) } ?: IconosAjustes.acerca, b.texto, cat?.nombre ?: "Ajustes",
                            onClick = { if (cat != null) onAbrir(cat) else b.accion?.invoke() })
                    }
                }
            }
        } else {
            // Perfil
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).clip(RoundedCornerShape(16.dp))
                    .background(e.tarjeta).clickableSinOnda(onPerfil).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(perfil, 48.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    OnixText(perfil.nombre.ifBlank { "Tu perfil" }, size = o.text(17), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    OnixText("Perfil, exportar e importar", size = o.text(13), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                }
                Chevron()
            }
            Grupo {
                listOf(Categoria.REPRODUCCION, Categoria.APARIENCIA, Categoria.LETRAS).forEachIndexed { i, c ->
                    if (i > 0) Separador()
                    Renglon(iconoDe(c), c.nombre, valor = resumen(c), onClick = { onAbrir(c) })
                }
            }
            Grupo {
                Renglon(iconoDe(Categoria.ESPACIO), Categoria.ESPACIO.nombre, onClick = { onAbrir(Categoria.ESPACIO) })
                Separador()
                Renglon(iconoDe(Categoria.PRIVACIDAD), Categoria.PRIVACIDAD.nombre, onClick = { onAbrir(Categoria.PRIVACIDAD) })
            }
            Grupo {
                Renglon(iconoDe(Categoria.AYUDA), Categoria.AYUDA.nombre, onClick = { onAbrir(Categoria.AYUDA) })
                Separador()
                Renglon(IconosAjustes.acerca, "Buscar actualización", "Foster también revisa sola una vez al día", onClick = onBuscarActualizacion)
                Separador()
                Renglon(IconosAjustes.privacidad, "Licencias", onClick = onLicencias)
            }
            OnixText("Foster ${VERSION_ONIX.substringBefore(" ·")} · software libre (GPLv3)", size = o.text(12), color = TENUE_2,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 40.dp))
        }
    }
}

private fun normalizarAjuste(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

private fun iconoDe(c: Categoria) = when (c) {
    Categoria.REPRODUCCION -> IconosAjustes.reproduccion
    Categoria.APARIENCIA -> IconosAjustes.apariencia
    Categoria.LETRAS -> IconosAjustes.letras
    Categoria.ESPACIO -> IconosAjustes.espacio
    Categoria.PRIVACIDAD -> IconosAjustes.privacidad
    Categoria.AYUDA -> IconosAjustes.ayuda
}

private val TENUE_2 = Color(0xFF5C5A62)
private val VERDE = Color(0xFF4FB477)

@Composable
private fun Grupo(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).clip(RoundedCornerShape(16.dp)).background(Onix.inicio.tarjeta), content = content)
}

@Composable
private fun Separador() = Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(1.dp).background(Onix.inicio.linea))

@Composable
private fun Chevron() = Icon(IconosAjustes.chevron, null, tint = TENUE_2, modifier = Modifier.size(16.dp))

@Composable
private fun Renglon(
    icono: ImageVector,
    nombre: String,
    sub: String? = null,
    valor: String = "",
    onClick: () -> Unit,
    final: (@Composable () -> Unit)? = null,
) {
    val e = Onix.inicio
    val o = Onix.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickableSinOnda(onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(e.linea), contentAlignment = Alignment.Center) {
            Icon(icono, null, tint = e.texto, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(nombre, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            sub?.let { OnixText(it, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth()) }
        }
        if (valor.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            OnixText(valor, size = o.text(13), color = e.tenue, align = TextAlign.End, modifier = Modifier.widthIn(max = 120.dp), maxLines = 1)
            Spacer(Modifier.width(8.dp))
        }
        if (final != null) final() else Chevron()
    }
}

// ───────────────────────── Páginas ─────────────────────────

/** Una sección: barra de 56 con atrás (el título chico aparece al bajar) y el título grande que se va con la lista. */
@Composable
private fun PaginaAjuste(titulo: String, onAtras: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val scroll: ScrollState = rememberScrollState()
    val umbral = with(LocalDensity.current) { 40.dp.toPx() }
    val solida = scroll.value > umbral
    Column(Modifier.fillMaxSize().background(e.fondo).windowInsetsPadding(WindowInsets.statusBars)) {
        Box(Modifier.fillMaxWidth().height(56.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickableSinOnda(onAtras), contentAlignment = Alignment.Center) {
                    Icon(IconosAjustes.atras, "Volver", tint = e.texto, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(8.dp))
                val alfa by androidx.compose.animation.core.animateFloatAsState(if (solida) 1f else 0f, tween(200), label = "titulo")
                OnixText(titulo, size = o.text(16), color = e.texto, weight = FontWeight.Bold, modifier = Modifier.graphicsLayer { alpha = alfa })
            }
            val linea by animateColorAsState(if (solida) e.linea else e.linea.copy(alpha = 0f), label = "linea")
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(linea))
        }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 32.dp)) {
            OnixText(titulo, size = o.text(28), color = e.texto, weight = FontWeight.ExtraBold, align = TextAlign.Start,
                letterSpacing = (-0.5).sp, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
            content()
        }
    }
}

@Composable
private fun Sec(texto: String) {
    OnixText(texto.uppercase(), size = Onix.current.text(11), color = Onix.inicio.tenue, weight = FontWeight.SemiBold, letterSpacing = 0.9.sp,
        align = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp))
}

@Composable
private fun Caja(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(Onix.inicio.tarjeta).padding(16.dp), content = content)
}

@Composable
private fun NotaA(texto: String, arriba: Boolean = true, extra: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = if (arriba) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText(texto, size = Onix.current.text(13), color = Onix.inicio.tenue, align = TextAlign.Start, maxLines = 6, modifier = Modifier.weight(1f, fill = false))
        extra?.invoke()
    }
}

/** Botones pegados (uno elegido en blanco). [vertical] = uno abajo del otro, alineados a la izquierda. */
@Composable
private fun <T> Seg(opciones: List<Pair<T, String>>, elegido: T?, vertical: Boolean = false, onElegir: (T) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val cuerpo: @Composable (Modifier, T, String) -> Unit = { m, v, nombre ->
        val si = v == elegido
        val fondo by animateColorAsState(if (si) e.texto else e.texto.copy(alpha = 0f), tween(200), label = "seg")
        Box(m.clip(RoundedCornerShape(8.dp)).background(fondo).clickableSinOnda { onElegir(v) }
            .padding(horizontal = if (vertical) 12.dp else 4.dp, vertical = if (vertical) 10.dp else 8.dp),
            contentAlignment = if (vertical) Alignment.CenterStart else Alignment.Center) {
            OnixText(nombre, size = o.text(13), color = if (si) e.fondo else e.tenue, weight = FontWeight.SemiBold, maxLines = 1, numerosFijos = false)
        }
    }
    val forma = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(e.fondo).padding(4.dp)
    if (vertical) {
        Column(forma, verticalArrangement = Arrangement.spacedBy(4.dp)) { opciones.forEach { (v, n) -> cuerpo(Modifier.fillMaxWidth(), v, n) } }
    } else {
        Row(forma, horizontalArrangement = Arrangement.spacedBy(4.dp)) { opciones.forEach { (v, n) -> cuerpo(Modifier.weight(1f), v, n) } }
    }
}

@Composable
private fun Interruptor(nombre: String, sub: String?, prendido: Boolean, onCambiar: (Boolean) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Row(Modifier.fillMaxWidth().clickableSinOnda { onCambiar(!prendido) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            OnixText(nombre, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            sub?.let { OnixText(it, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth()) }
        }
        Spacer(Modifier.width(16.dp))
        val fondo by animateColorAsState(if (prendido) VERDE else Color(0xFF3A3940), label = "sw")
        val x by animateDpAsState(if (prendido) 20.dp else 0.dp, label = "swx")
        Box(Modifier.size(width = 48.dp, height = 28.dp).clip(RoundedCornerShape(14.dp)).background(fondo).padding(3.dp)) {
            Box(Modifier.offset(x = x).size(22.dp).clip(CircleShape).background(e.texto))
        }
    }
}

/** Una acción dentro de una caja (con línea arriba si no es la primera). */
@Composable
private fun AccionA(texto: String, valor: String = "", linea: Boolean = false, onClick: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    if (linea) {
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(e.linea))
        Spacer(Modifier.height(16.dp))
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 24.dp).clickableSinOnda(onClick), verticalAlignment = Alignment.CenterVertically) {
        OnixText(texto, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.weight(1f))
        if (valor.isNotBlank()) {
            OnixText(valor, size = o.text(13), color = e.tenue)
            Spacer(Modifier.width(8.dp))
        }
        Chevron()
    }
}

@Composable
private fun Reproduccion(
    entre: EntreCanciones, onEntre: (EntreCanciones) -> Unit,
    fundido: Int, onFundido: (Int) -> Unit,
    alTerminar: AlTerminar, onAlTerminar: (AlTerminar) -> Unit,
    detenerAlCerrar: Boolean, onDetenerAlCerrar: (Boolean) -> Unit,
    whatsapp: Boolean, onWhatsapp: (Boolean) -> Unit,
) {
    val e = Onix.inicio
    Caja { NotaA("Cómo empieza siempre. En la cola lo cambias al momento y aquí no se mueve.", arriba = false) }
    Sec("Entre canciones")
    Caja {
        Seg(EntreCanciones.entries.map { it to nombreEntre(it) }, entre) { onEntre(it) }
        NotaA(
            when (entre) {
                EntreCanciones.CORTE -> "Una termina y la siguiente empieza tal cual."
                EntreCanciones.FUNDIDO -> "La que termina baja suave mientras entra la siguiente. Si cambias tú de canción, suena de inmediato."
                EntreCanciones.AUTOMIX -> "Foster mezcla las dos como DJ: busca dónde cortar y empata el volumen. "
            },
            extra = if (entre == EntreCanciones.AUTOMIX) ({
                Box(Modifier.padding(start = 4.dp).clip(RoundedCornerShape(4.dp)).border(1.dp, e.tenue, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp)) {
                    OnixText("BETA", size = Onix.current.text(10), color = e.tenue, weight = FontWeight.Bold, letterSpacing = 0.8.sp)
                }
            }) else null,
        )
        if (entre == EntreCanciones.FUNDIDO) {
            Spacer(Modifier.height(16.dp))
            Seg(listOf(3 to "3 s", 6 to "6 s", 10 to "10 s"), fundido) { onFundido(it) }
        }
    }
    Sec("Al terminar la cola")
    Caja {
        val opciones = listOf(AlTerminar.SEGUIR, AlTerminar.REPETIR, AlTerminar.DETENER)
        Seg(opciones.map { it to it.nombre.let { n -> if (it == AlTerminar.DETENER) "Detenerse" else n } }, alTerminar, vertical = true) { onAlTerminar(it) }
        NotaA(
            when (alTerminar) {
                AlTerminar.SEGUIR -> "Sigue sola con canciones parecidas, sin tocar tus playlists."
                AlTerminar.REPETIR -> "Vuelve a empezar desde la primera."
                AlTerminar.REPETIR_UNA -> "Ahora repite la canción que suena (lo pusiste en el reproductor)."
                AlTerminar.DETENER -> "Se para al acabar la última."
            } + " Repetir una sola canción vive en el botón de repetir del reproductor.",
        )
    }
    Sec("Al quitar Foster de recientes")
    Caja { Seg(listOf(false to "Seguir sonando", true to "Detener música"), detenerAlCerrar) { onDetenerAlCerrar(it) } }
    Sec("Audios de WhatsApp")
    Caja {
        Seg(listOf(false to "Ocultar", true to "Mostrar"), whatsapp) { onWhatsapp(it) }
        NotaA("Si los muestras, salen en tu Biblioteca como canciones.")
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Apariencia(current: OnixTheme, onTema: (String) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Sec("Tema")
    Caja {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BuiltInThemes.all.forEach { t ->
                val si = t.id == current.id
                Column(Modifier.weight(1f).clickableSinOnda { onTema(t.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val fondo = colorHex(t.colors.background)
                    val texto = colorHex(t.colors.textPrimary)
                    Box(
                        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp)).background(fondo)
                            .border(2.dp, if (si) e.texto else Color.Transparent, RoundedCornerShape(12.dp)),
                    ) {
                        Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 8.dp).fillMaxWidth().height(8.dp)
                            .clip(RoundedCornerShape(4.dp)).background(texto.copy(alpha = 0.5f)))
                    }
                    Spacer(Modifier.height(6.dp))
                    OnixText(t.name, size = o.text(12), color = if (si) e.texto else e.tenue, weight = if (si) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        // Lo que llega con los temas (punteado = todavía no).
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Temas completos", "Letra de la app", "Reproductor", "Listas").forEach { n ->
                Box(
                    Modifier.drawBehindPunteado(e.tenue).padding(horizontal = 12.dp, vertical = 6.dp),
                ) { OnixText(n, size = o.text(12), color = e.tenue, weight = FontWeight.Medium) }
            }
        }
        NotaA("Lo punteado llega con los temas.")
    }
}

private fun colorHex(h: String): Color = runCatching { Color(android.graphics.Color.parseColor(h)) }.getOrDefault(Color.Gray)

private fun Modifier.drawBehindPunteado(color: Color): Modifier = this.then(
    Modifier.drawBehind {
        val r = 16.dp.toPx()
        drawRoundRect(
            color = color.copy(alpha = 0.6f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 1.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
            ),
        )
    },
)

@Composable
private fun LetrasAjuste(onIrALetra: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var guardar by remember { mutableStateOf(Letras.guardarLocal(context)) }
    val cambio by Letras.intento.collectAsState()
    var espacio by remember { mutableLongStateOf(-1L) }
    var confirmar by remember { mutableStateOf(false) }
    var limpiando by remember { mutableStateOf(false) }
    LaunchedEffect(cambio, limpiando) { espacio = Letras.espacio(context) }
    Caja {
        Interruptor("Guardar letras", "Para verlas sin internet. Apagarlo no borra las que ya tienes.", guardar) {
            guardar = it
            Letras.permitirGuardado(context, it)
        }
        AccionA(if (limpiando) "Borrando…" else "Borrar letras guardadas",
            valor = if (espacio < 0) "…" else if (espacio == 0L) "Nada" else android.text.format.Formatter.formatShortFileSize(context, espacio),
            linea = true) { if (!limpiando && espacio != 0L) confirmar = true }
    }
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp))
            .drawBehindPunteado(e.tenue).clickableSinOnda(onIrALetra).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            OnixText("Estilo y tamaño", size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            OnixText("Se eligen en el ⋮ de la letra, viéndola", size = o.text(13), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(e.texto).padding(horizontal = 12.dp, vertical = 6.dp)) {
            OnixText("Ir", size = o.text(13), color = e.fondo, weight = FontWeight.SemiBold)
        }
    }
    if (confirmar) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { androidx.compose.material3.Text("¿Borrar todas las letras?") },
            text = { androidx.compose.material3.Text("Se eliminarán las copias de este dispositivo. Tu música y tus listas se conservarán.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmar = false
                    limpiando = true
                    scope.launch {
                        val ok = Letras.borrar(context)
                        limpiando = false
                        android.widget.Toast.makeText(context, if (ok) "Letras borradas" else "Quedaron letras sin borrar", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }) { androidx.compose.material3.Text("Borrar") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmar = false }) { androidx.compose.material3.Text("Cancelar") } },
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Espacio(idsMusica: List<Long>, respaldoAuto: Boolean, onPerfil: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var borrada by remember { mutableStateOf(false) }
    var cache by remember { mutableLongStateOf(-1L) }
    var letras by remember { mutableLongStateOf(-1L) }
    var musica by remember { mutableLongStateOf(-1L) }
    val libre = remember { runCatching { android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path).availableBytes }.getOrDefault(0L) }
    LaunchedEffect(borrada) {
        cache = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Fuentes.ocupado(context) + dev.moros.onix.data.ImagenRemota.ocupadoDisco() }
        letras = Letras.espacio(context)
    }
    LaunchedEffect(idsMusica.size) {
        musica = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { bytesDe(context, idsMusica) }
    }
    Sec("En tu celular")
    Caja {
        val partes = listOf(
            Triple("Tu música", musica.coerceAtLeast(0), e.texto),
            Triple("Caché", cache.coerceAtLeast(0), e.tenue),
            Triple("Letras", letras.coerceAtLeast(0), TENUE_2),
        )
        val usado = partes.sumOf { it.second }
        val total = (usado + libre).coerceAtLeast(1)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OnixText("Ocupa ${tam(context, usado)}", size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.weight(1f))
            OnixText("${tam(context, libre)} libres", size = o.text(13), color = e.tenue)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF3A3940))) {
            partes.forEach { (_, b, c) ->
                val f = (b.toFloat() / total).let { if (b > 0) it.coerceAtLeast(0.008f) else 0f }
                if (f > 0f) Box(Modifier.weight(f).fillMaxSize().background(c))
            }
            val resto = 1f - partes.sumOf { (_, b, _) -> (b.toDouble() / total) }.toFloat()
            if (resto > 0f) Spacer(Modifier.weight(resto))
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            partes.forEach { (n, b, c) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                    Spacer(Modifier.width(6.dp))
                    OnixText("$n · ${if (b == 0L && (n == "Tu música" && musica < 0)) "…" else tam(context, b)}", size = o.text(12), color = e.tenue)
                }
            }
        }
    }
    Sec("Canciones de internet")
    Caja {
        NotaA("Lo que escuchas sin descargar y las fotos se guardan un rato para no gastar datos si las repites " +
            "(hasta ${(Fuentes.LIMITE + dev.moros.onix.data.ImagenRemota.LIMITE_DISCO) / (1024 * 1024)} MB). Lo más viejo se borra solo.", arriba = false)
        Spacer(Modifier.height(16.dp))
        AccionA("Borrar caché", valor = if (cache < 0) "…" else if (cache == 0L) "Vacía" else tam(context, cache)) {
            if (cache > 0L) {
                Fuentes.borrar(context)
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    dev.moros.onix.data.ImagenRemota.borrarDisco()
                    borrada = !borrada
                }
            }
        }
    }
    Sec("Respaldo")
    Caja {
        NotaA(
            if (respaldoAuto) "Tus playlists y favoritas se guardan solas en Documentos/Foster. Si reinstalas, ábrelo desde Perfil → Importar."
            else "Aún no hay respaldo automático (se hace en cuanto tengas playlists o favoritas).",
            arriba = false,
        )
        Spacer(Modifier.height(16.dp))
        AccionA("Perfil, exportar e importar", onClick = onPerfil)
    }
}

private fun tam(context: android.content.Context, b: Long): String = android.text.format.Formatter.formatShortFileSize(context, b)

@Composable
private fun Privacidad() {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    Caja { NotaA("A dónde se conecta Foster y qué recibe cada servicio. Sin anuncios ni estadísticas de uso: tus escuchas, gustos y playlists se quedan en tu celular.", arriba = false) }
    Caja {
        dev.moros.onix.data.INFO_SERVICIOS.forEachIndexed { i, (nombre, texto) ->
            if (i > 0) Spacer(Modifier.height(12.dp))
            OnixText(nombre, size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            OnixText(texto, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 8, modifier = Modifier.fillMaxWidth())
        }
    }
    Sec("Géneros y radios")
    Caja {
        NotaA("Géneros y etiquetas de MusicBrainz, filtrados y normalizados por Foster · CC BY-NC-SA 3.0. Directorio de Radio Browser. Cada emisora ofrece su propia transmisión.", arriba = false)
        Spacer(Modifier.height(16.dp))
        AccionA("Ver licencia de los datos de MusicBrainz") {
            runCatching {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://creativecommons.org/licenses/by-nc-sa/3.0/")))
            }
        }
    }
}

@Composable
private fun Ayuda(onProblemas: () -> Unit, onVerBienvenida: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val pausas = remember { dev.moros.onix.playback.Pausas.lista(context).take(8) }
    var fallo by remember { mutableStateOf(dev.moros.onix.data.Fallos.ultimo(context)) }
    var verPausas by remember { mutableStateOf(false) }
    var verCierre by remember { mutableStateOf(false) }
    Caja {
        AccionA("Problemas comunes", onClick = onProblemas)
        AccionA("Últimas pausas", valor = if (pausas.isEmpty()) "Ninguna" else "${pausas.size}", linea = true) { if (pausas.isNotEmpty()) verPausas = !verPausas }
        if (verPausas) {
            Spacer(Modifier.height(8.dp))
            var abiertas by remember { mutableStateOf(setOf<Long>()) }
            pausas.forEach { pa ->
                val abierta = pa.cuando in abiertas
                Row(Modifier.fillMaxWidth().clickableSinOnda { abiertas = if (abierta) abiertas - pa.cuando else abiertas + pa.cuando }.padding(vertical = 4.dp)) {
                    OnixText(cuandoPausa(pa.cuando), size = o.text(12), color = e.texto, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(88.dp))
                    OnixText(pa.motivo, size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = if (abierta) Int.MAX_VALUE else 2, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            AccionA("Copiar las pausas") {
                copiar(context, pausas.joinToString("\n") { "${cuandoPausa(it.cuando)} · ${it.motivo}" })
            }
        }
        val f = fallo
        AccionA("Último cierre inesperado", valor = if (f == null) "Ninguno" else "Hay uno", linea = true) { if (f != null) verCierre = !verCierre }
        if (verCierre && f != null) {
            Spacer(Modifier.height(8.dp))
            OnixText(f.lines().take(8).joinToString("\n"), size = o.text(11), color = e.tenue, align = TextAlign.Start, maxLines = 8, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            AccionA("Copiar para mandárselo a Claude") { copiar(context, f) }
            AccionA("Borrar", linea = true) { dev.moros.onix.data.Fallos.borrar(context); fallo = null; verCierre = false }
        }
    }
    Sec("Si Foster se cierra solo")
    Caja {
        var cierresSolos by remember { mutableStateOf(dev.moros.onix.data.Reportes.cierresSolos(context)) }
        Seg(listOf(false to "Yo decido", true to "Mandar reporte solo"), cierresSolos) { v ->
            cierresSolos = v
            dev.moros.onix.data.Reportes.setCierresSolos(context, v)
        }
        NotaA("Si lo activas, Foster envía a GitHub la fecha, versión, Android, modelo del celular y un diagnóstico filtrado del cierre al volver a abrir la app.")
    }
    Sec("Diagnóstico")
    Caja {
        val marcadores by dev.moros.onix.data.EstadoFuentes.estado.collectAsState()
        val lineas = remember(marcadores) { diagnostico(context) }
        lineas.forEach { (n, t) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                OnixText(n, size = o.text(12), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                OnixText(t, size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 40, modifier = Modifier.weight(1f))
            }
        }
        NotaA("Para escuchar, Foster prueba su cliente propio, luego NewPipe y al final yt-dlp, empezando por la que funcionó la última vez. Una fuente que falla 3 veces seguidas descansa 3 horas.")
        AccionA("Copiar todo para Claude", linea = true) {
            copiar(context, VERSION_ONIX + "\n" + lineas.joinToString("\n") { (n, t) -> "$n: $t" })
        }
        AccionA("Ver la bienvenida otra vez", linea = true, onClick = onVerBienvenida)
    }
}

private fun copiar(context: android.content.Context, texto: String) {
    context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("Foster", texto))
    android.widget.Toast.makeText(context, "Copiado", android.widget.Toast.LENGTH_SHORT).show()
}

/** Lo técnico para cuando algo falla: estado de cada fuente, pedidos a YouTube, el algoritmo… */
private fun diagnostico(context: android.content.Context): List<Pair<String, String>> {
    val r = mutableListOf<Pair<String, String>>()
    val marcadores = dev.moros.onix.data.EstadoFuentes.estado.value
    dev.moros.onix.data.EstadoFuentes.Fuente.entries.forEach { f ->
        val lineas = dev.moros.onix.data.EstadoFuentes.Tarea.entries.mapNotNull { t ->
            val m = marcadores[dev.moros.onix.data.EstadoFuentes.clave(f, t)] ?: return@mapNotNull null
            when {
                m.seguidas > 0 && dev.moros.onix.data.EstadoFuentes.descansando(f, t) -> "${t.nombre}: descansando (${m.seguidas} fallas seguidas) · ${m.porque}"
                m.seguidas > 0 -> "${t.nombre}: falló ${hace(m.ultimoMal)} · ${m.porque}"
                // Perdonada tras un bloqueo pero nunca le ha salido una: no es "bien".
                m.ultimoBien == 0L -> "${t.nombre}: lista para volver a probar (0 de ${m.mal}; falló ${hace(m.ultimoMal)})"
                else -> "${t.nombre}: bien ${hace(m.ultimoBien)} (${m.bien} de ${m.bien + m.mal})"
            }
        }
        r += f.nombre to lineas.joinToString("\n").ifBlank { "Sin usar todavía" }
    }
    dev.moros.onix.data.YtDlp.ultimoRegreso(context)?.let { (porque, cuando) -> r += "yt-dlp" to "Regresó a la versión anterior ${hace(cuando)} · $porque" }
    r += "Video" to dev.moros.onix.data.Videos.diagnostico
    r += "Pedidas" to (dev.moros.onix.data.ContadorYt.resumen() ?: "Ninguna en la última hora")
    r += "Tu ADN" to dev.moros.onix.data.Nucleos.diagnostico()
    r += "¿Le atina?" to dev.moros.onix.data.Aciertos.diagnostico()
    dev.moros.onix.data.BloqueoYt.aviso(context)?.let { r += "Bloqueo" to it }
    val c = dev.moros.onix.playback.EstadoColchon.estado
    r += "Reserva" to buildString {
        append(if (c.pedidas == 0) "Sin canciones de internet en la cola" else "${c.listas} de ${c.pedidas} listas sin internet" + (c.cuando?.let { " · ${hace(it)}" } ?: ""))
        if (c.fallo != null && c.falloCuando != null) append("\nFalló ${hace(c.falloCuando)} · ${c.fallo}")
    }
    return r
}

/** Íconos de línea de Ajustes (caja de 24). */
private object IconosAjustes {
    private fun linea(d: String, grosor: Float = 1.8f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(d), fill = null, stroke = SolidColor(Color.White), strokeLineWidth = grosor,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()

    private fun mixto(linea: String, relleno: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(linea), fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(pathData = addPathNodes(relleno), fill = SolidColor(Color.White)).build()

    private const val CIRCULO = "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0"
    val apariencia = mixto(CIRCULO, "M12 3.5a8.5 8.5 0 0 0 0 17z")
    val reproduccion = mixto(CIRCULO, "M10 8.6l5.6 3.4-5.6 3.4z")
    val letras = linea("M4 7h16M4 12h11M4 17h14")
    val espacio = linea("M4.5 6a7.5 2.8 0 1 0 15 0a7.5 2.8 0 1 0-15 0M4.5 6v12c0 1.5 3.4 2.8 7.5 2.8s7.5-1.3 7.5-2.8V6M4.5 12c0 1.5 3.4 2.8 7.5 2.8s7.5-1.3 7.5-2.8")
    val privacidad = linea("M12 3.2l7.5 2.8v5.6c0 4.7-3.2 7.9-7.5 9.2-4.3-1.3-7.5-4.5-7.5-9.2V6z")
    val ayuda = linea("$CIRCULO M9.6 9.3a2.5 2.5 0 1 1 3.4 2.3c-.6.3-1 .8-1 1.5v.6M12 16.8v.1")
    val acerca = linea("$CIRCULO M12 11v5.5M12 7.8v.1")
    val lejos = linea("M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5")
    val lupa = linea("M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0M16 16l4 4")
    val chevron = linea("M9 5l7 7-7 7", 2.2f)
    val atras = linea("M19 12H5M11 6l-6 6 6 6", 2f)
}

/** "hace 3 min", "hace 2 h"… */
private fun hace(cuando: Long): String {
    val s = (System.currentTimeMillis() - cuando) / 1000
    return when {
        s < 60 -> "hace un momento"
        s < 3600 -> "hace ${s / 60} min"
        else -> "hace ${s / 3600} h"
    }
}

/** "hoy 21:40", "ayer 08:12", "26 nov 23:05". */
private fun cuandoPausa(t: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = t }
    val hoy = java.util.Calendar.getInstance()
    val hora = "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
    val dias = ((hoy.timeInMillis - t) / 86_400_000L)
    return when {
        c.get(java.util.Calendar.DAY_OF_YEAR) == hoy.get(java.util.Calendar.DAY_OF_YEAR) && dias < 1 -> "hoy $hora"
        dias < 2 -> "ayer $hora"
        else -> java.text.SimpleDateFormat("d MMM HH:mm", Locale("es", "MX")).format(java.util.Date(t))
    }
}
