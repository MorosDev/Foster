package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.FilaDescubrir
import dev.moros.onix.data.ListaYt
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.TintasDisco
import dev.moros.onix.theme.inicio

// ---------------------------------------------------------------------------------------------------------------------
// "Recién llegados": la pared de la tienda.
// ---------------------------------------------------------------------------------------------------------------------

/** Una funda de 171 con un disco de 151 que asoma 40 por arriba, en una pantalla de 390. */
private const val DISCO_EN_PARED = 151f / 171f
private const val ASOMA_EN_PARED = 40f / 171f
private const val ORILLA_EN_PARED = 10f / 171f

/** Lo que cabe en la pared: dos filas de dos o, en una pantalla ancha, una de cuatro. */
private const val EN_LA_PARED = 4

/**
 * Los lanzamientos en fundas, con su disco asomado arriba. Mientras llegan se ven las fundas en blanco: lo de abajo no
 * brinca. [sonando] = la clave de lo que suena: su disco se queda más salido.
 */
@Composable
internal fun ParedDeFundas(listas: List<ListaYt>, sonando: String?, onVerTodo: () -> Unit, onAbrir: (ListaYt) -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText("Recién llegados", size = o.text(26), color = e.texto, title = true, weight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp,
            align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.weight(1f))
        if (listas.size > EN_LA_PARED) VerMas("Ver todo", onVerTodo)
    }
    val pantalla = LocalConfiguration.current.screenWidthDp
    val columnas = if (pantalla >= 600) EN_LA_PARED else EN_LA_PARED / 2
    val lado = ((pantalla - 32 - 16 * (columnas - 1)) / columnas.toFloat()).dp
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        for (fila in 0 until EN_LA_PARED / columnas) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (columna in 0 until columnas) {
                val l = listas.getOrNull(fila * columnas + columna)
                if (l != null || listas.isEmpty()) FundaEnPared(l, lado, puesta = sonando != null && l?.canciones?.any { it.clave == sonando } == true, onAbrir)
            }
        }
    }
}

@Composable
private fun FundaEnPared(l: ListaYt?, lado: Dp, puesta: Boolean, onAbrir: (ListaYt) -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val fuente = remember { MutableInteractionSource() }
    val apretada by fuente.collectIsPressedAsState()
    // Al tocarla, el disco se asoma: se siente que lo vas a sacar.
    val sale by animateFloatAsState(if (apretada || puesta) 1f else 0f, tween(260), label = "disco de la pared")
    val portada = rememberImagenRemota(l?.let { it.portada ?: it.canciones.firstOrNull()?.portada }, grande = true)
    Column(
        Modifier.width(lado).then(
            if (l == null) Modifier else Modifier.clickable(fuente, indication = null) { onAbrir(l) }
                .clearAndSetSemantics { contentDescription = "${l.titulo}, ${l.autor}"; onClick("Abrir") { onAbrir(l); true } },
        ),
    ) {
        Box(Modifier.size(lado, lado * (1f + ASOMA_EN_PARED))) {
            Acetato(
                lado * DISCO_EN_PARED,
                Modifier.padding(start = lado * ORILLA_EN_PARED).graphicsLayer { translationY = -12.dp.toPx() * sale }.shadow(8.dp, CircleShape),
            )
            Box(
                Modifier.align(Alignment.BottomCenter).size(lado).shadow(12.dp, FORMA_FUNDA).background(e.tarjeta)
                    .drawWithContent { drawContent(); drawRect(TintasDisco.orilla, style = Stroke(2.dp.toPx())) },
            ) { ImagenSuave(portada, Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.height(12.dp))
        OnixText(l?.titulo.orEmpty(), size = o.text(15), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        OnixText(l?.autor.orEmpty().ifBlank { if (l == null) "" else l.anio ?: "Lanzamiento" }, size = o.text(13), color = e.tenue, align = TextAlign.Start,
            numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// "Géneros" en 45.
// ---------------------------------------------------------------------------------------------------------------------

/** Cada género en su 45. Debajo, a quién vas a oír ahí ([quienes]), si ya se sabe por lo que trajo Explorar. */
@Composable
internal fun GenerosEn45(nombres: List<String>, quienes: Map<String, String>, onElegir: (String) -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val papeles = remember(nombres) { papelesDe(nombres, TintasDisco.papeles45.size) }
    EncabezadoExplorar("Géneros")
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(nombres, key = { _, g -> g }) { i, g ->
            val quien = quienes[g]?.takeIf { it.isNotBlank() }?.let { "$it y más" }.orEmpty()
            Column(
                Modifier.width(136.dp).tocableHundido({ onElegir(g) }, 0.96f)
                    .clearAndSetSemantics { contentDescription = listOf(g, quien).filter { it.isNotEmpty() }.joinToString(", "); onClick("Abrir") { onElegir(g); true } },
            ) {
                Disco45(g, TintasDisco.papeles45[papeles[i]], sonando = false)
                // Sin ninguno que nombrar, el renglón sería un hueco.
                if (quienes.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    OnixText(quien, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// "Para el momento".
// ---------------------------------------------------------------------------------------------------------------------

/**
 * El mix del momento como un LP: arriba escoges el momento y, al cambiar, el disco nuevo sale de su funda. Tocarlo lo pone
 * o lo pausa; dejarlo presionado enseña todas sus canciones.
 */
@Composable
internal fun MomentoEnFunda(
    momentos: List<MomentoExplorar>,
    momento: MomentoExplorar,
    canciones: List<Recomendacion>,
    cargando: Boolean,
    puesto: Boolean,
    sonando: Boolean,
    descubrir: Boolean,
    filas: List<FilaDescubrir>,
    onDescubrir: (Boolean) -> Unit,
    onElegir: (String) -> Unit,
    onTocar: () -> Unit,
    onLista: () -> Unit,
) {
    val o = Onix.current
    val e = Onix.inicio
    val prefs = rememberPreferenciasMix()
    var fijos by remember { mutableStateOf(momentosFijos(prefs)) }
    var panel by rememberSaveable { mutableStateOf("") }
    val primera = canciones.firstOrNull()
    PanelMomentos(panel, { panel = it }, momentos, momento, primera?.portada, filas, descubrir, onDescubrir, onElegir, fijos) { fijos = it; guardarFijos(prefs, it) }

    EncabezadoExplorar("Para el momento", accion = "Ver todos") { panel = "Momentos" }
    val enFila = remember(momentos, fijos) { ordenDeMomentos(momentos.map { it.clave }, fijos).mapNotNull { k -> momentos.find { it.clave == k } } }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(enFila, key = { it.clave }) { m ->
            val este = m.clave == momento.clave
            Row(
                Modifier.heightIn(min = 40.dp).clip(CircleShape).background(if (este) e.principal else e.tarjeta).clickableSinOnda { onElegir(m.clave) }
                    .semantics { selected = este }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tinta = if (este) e.sobrePrincipal else e.texto
                Icon(iconoMomento(m), null, tint = tinta, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                OnixText(m.boton, size = o.text(14), color = tinta, weight = FontWeight.Bold, numerosFijos = false)
            }
        }
    }
    val pantalla = LocalConfiguration.current.screenWidthDp
    val medidas = remember(pantalla) { MedidasFunda(pantalla) }
    val portada = primera?.let { rememberPortadaMix(it) }
    // Con otro momento el disco empieza adentro y sale cuando ya hay portada.
    val sale = remember(momento.clave) { Animatable(0f) }
    LaunchedEffect(momento.clave, portada != null) { if (portada != null) sale.animateTo(1f, tween(600)) }
    val giro = rememberGiro(sonando, VUELTA_MS)
    val linea = when {
        primera != null -> "${canciones.size} canciones · ${momento.descripcion}"
        cargando -> "Preparando tu mix…"
        else -> "Prueba otro momento"
    }
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp).fillMaxWidth()
            .then(if (primera == null) Modifier else Modifier.toqueHundido(onTocar, onLista, 0.98f).clearAndSetSemantics {
                contentDescription = "${momento.titulo}. $linea"
                onClick(if (sonando) "Pausar" else if (puesto) "Seguir" else "Escuchar") { onTocar(); true }
                onLongClick("Ver sus canciones") { onLista(); true }
            }),
    ) {
        FundaConDisco(medidas.funda, medidas.asoma, medidas.fuera, { sale.value }, { giro.floatValue }, { ImagenSuave(portada, Modifier.fillMaxSize()) }) {
            if (portada == null) Icon(iconoMomento(momento), null, tint = e.tenue, modifier = Modifier.align(Alignment.Center).size(48.dp))
            ImagenSuave(portada, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(16.dp))
        TituloDeFunda(momento.titulo, pantalla.dp - 32.dp)
        OnixText(linea, size = o.text(14), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/** Primero el de ahorita, luego los que fijaste y después los demás, como vienen. */
internal fun ordenDeMomentos(claves: List<String>, fijos: List<String>): List<String> =
    (claves.take(1) + fijos.filter { it in claves } + claves).distinct()
