package dev.moros.onix.ui

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.R
import dev.moros.onix.theme.BuiltInThemes
import dev.moros.onix.theme.ConTema
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.EstiloBarra
import dev.moros.onix.theme.EstiloInicio
import dev.moros.onix.theme.IconosDelSistema
import dev.moros.onix.theme.LetraFoster
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.OnixTheme
import dev.moros.onix.theme.ResolvedTheme
import dev.moros.onix.theme.TintasDisco
import dev.moros.onix.theme.colorDelDisco
import dev.moros.onix.theme.conLetras
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.resolve
import dev.moros.onix.theme.temaDisco
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.ref.SoftReference
import java.util.concurrent.ConcurrentHashMap

/** Cómo se presenta un tema: una frase para su tarjeta, y por dentro qué es y qué cambia, parte por parte. */
internal class Presentacion(val frase: String, val que: String, val cambia: List<Pair<String, String>>, val deDondeSaleElColor: String)

internal val Diseno.presentacion: Presentacion
    get() = when (this) {
        Diseno.FOSTER -> Presentacion(
            "El de siempre, en cuatro colores.",
            "El Foster que ya conoces. Es el único donde escoges color, barra y letra a tu gusto.",
            listOf(
                "Color" to BuiltInThemes.all.map { it.name }.let { it.dropLast(1).joinToString() + " o " + it.last() },
                "Barra" to "${EstiloBarra.entries.size} para escoger",
                "Letra" to "La que tú quieras",
            ),
            "",
        )
        Diseno.DISCO -> Presentacion(
            "Tu música en vinilos que giras con el dedo.",
            "Toda la app gira alrededor del vinilo y toma el color del disco que suena.",
            listOf(
                "Reproductor" to "El vinilo a lo grande. Lo giras para adelantar y puedes ponerlo a 33, 45 o 78.",
                "Barra" to "Una píldora y tu disco aparte, que mueves a donde quieras.",
                "Inicio" to "El disco se sale de su funda y tus mixes son discos de 45.",
                "Biblioteca" to "Una caja de discos que se hojea.",
                "Explorar" to "Una pared de fundas con lo recién llegado.",
                "Color" to "El de la portada que suena.",
            ),
            "Con Disco, el color lo pone la portada que suena.",
        )
    }

private const val LO_QUE_NO_CAMBIA = "Tu música, Automix, Rolo y el Grimorio quedan igual."

// ───────────────────────── Capturas ─────────────────────────

/** El ancho de una captura contra su alto. */
private const val FORMA_CAPTURA = 480f / 1040f

/** Las pantallas de un tema, la del reproductor primero (es la de en medio en su tarjeta). Foster se enseña en el color que traes. */
private fun capturasDe(d: Diseno, propio: OnixTheme): List<Pair<String, Int>> = when (d) {
    Diseno.DISCO -> listOf(
        "Reproductor" to R.drawable.tema_disco_reproductor, "Inicio" to R.drawable.tema_disco_inicio,
        "Biblioteca" to R.drawable.tema_disco_biblioteca, "Explorar" to R.drawable.tema_disco_explorar,
    )
    Diseno.FOSTER -> listOf("Reproductor", "Inicio", "Biblioteca", "Playlist").zip(
        when (propio.id) {
            BuiltInThemes.Negro.id -> listOf(R.drawable.tema_foster_reproductor_onix, R.drawable.tema_foster_inicio_onix, R.drawable.tema_foster_biblioteca_onix, R.drawable.tema_foster_playlist_onix)
            BuiltInThemes.Ceniza.id -> listOf(R.drawable.tema_foster_reproductor_ceniza, R.drawable.tema_foster_inicio_ceniza, R.drawable.tema_foster_biblioteca_ceniza, R.drawable.tema_foster_playlist_ceniza)
            BuiltInThemes.Hueso.id -> listOf(R.drawable.tema_foster_reproductor_niebla, R.drawable.tema_foster_inicio_niebla, R.drawable.tema_foster_biblioteca_niebla, R.drawable.tema_foster_playlist_niebla)
            else -> listOf(R.drawable.tema_foster_reproductor_carbon, R.drawable.tema_foster_inicio_carbon, R.drawable.tema_foster_biblioteca_carbon, R.drawable.tema_foster_playlist_carbon)
        },
    )
}

private val abiertas = ConcurrentHashMap<Int, SoftReference<ImageBitmap>>()

/** Se abre fuera del hilo de la pantalla: son varias a la vez y la página se trababa al entrar. Al cambiar de color se queda la de antes hasta que llega la otra. */
@Composable
private fun rememberCaptura(@DrawableRes id: Int): ImageBitmap? {
    val recursos = LocalContext.current.resources
    val img by produceState(abiertas[id]?.get(), id) {
        value = abiertas[id]?.get() ?: withContext(Dispatchers.IO) {
            BitmapFactory.decodeResource(recursos, id, BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()
        }?.also { abiertas[id] = SoftReference(it) } ?: value
    }
    return img
}

@Composable
private fun Captura(@DrawableRes id: Int, radio: Dp, modifier: Modifier, soloArriba: Boolean = false) {
    val e = Onix.inicio
    val img = rememberCaptura(id)
    val llega by animateFloatAsState(if (img == null) 0f else 1f, tween(200), label = "captura")
    val forma = if (soloArriba) RoundedCornerShape(topStart = radio, topEnd = radio) else RoundedCornerShape(radio)
    Box(modifier.shadow(12.dp, forma).clip(forma).background(e.tarjeta)) {
        if (img != null) {
            Image(img, null, Modifier.fillMaxSize().graphicsLayer { alpha = llega }, alignment = Alignment.TopCenter, contentScale = ContentScale.FillWidth)
        }
        Box(Modifier.matchParentSize().border(1.dp, e.texto.copy(alpha = 0.18f), forma))
    }
}

// ───────────────────────── La tarjeta de un tema ─────────────────────────

/** Con los colores y la letra de [d]. El que se ve ahorita ya es el de la app (con lo que suena, si sus colores salen de ahí). */
@Composable
private fun temaDe(d: Diseno, propio: OnixTheme): ResolvedTheme {
    val actual = Onix.current
    if (DisenoElegido.diseno == d) return actual
    val letras = d.letras ?: LetraFoster.propias
    return remember(d, propio, letras) {
        conLetras((if (d == Diseno.DISCO) temaDisco(TintasDisco.muestra) else propio).resolve(), letras)
    }
}

/** Más viva que las tarjetas de siempre: tiene que distinguirse sobre su mismo fondo. */
private fun EstiloInicio.fondoDeVitrina(): Brush = when {
    caracter.deLaPortada -> Brush.verticalGradient(listOf(lerp(fondo, colorDelDisco(tarjeta), 0.6f), fondo))
    oscuro -> Brush.verticalGradient(listOf(linea, tarjeta))
    else -> Brush.verticalGradient(listOf(alzada, linea))
}

/** [corta] = la de Apariencia: el tema que traes, y tocarla lleva a todos. */
@Composable
internal fun VitrinaDeTema(d: Diseno, propio: OnixTheme, corta: Boolean = false, onClick: () -> Unit) {
    val capturas = capturasDe(d, propio)
    ConTema(temaDe(d, propio)) {
        val e = Onix.inicio
        val o = Onix.current
        val forma = RoundedCornerShape(24.dp)
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).tocableHundido(onClick, 0.98f)
                .clip(forma).background(remember(e) { e.fondoDeVitrina() }).border(1.dp, e.texto.copy(alpha = 0.14f), forma),
        ) {
            // Las tres capturas se acomodan para 358 de ancho; en otro celular crecen o se achican parejo.
            val k = maxWidth / 358.dp
            Column {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OnixText(d.nombre, size = o.text(24), color = e.texto, weight = FontWeight.ExtraBold, align = TextAlign.Start,
                            maxLines = 2, letterSpacing = (-0.4).sp, modifier = Modifier.weight(1f))
                        if (!corta && DisenoElegido.diseno == d) {
                            Spacer(Modifier.width(8.dp))
                            Row(Modifier.clip(RoundedCornerShape(16.dp)).background(e.texto).padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(IconosAjustes.ok, null, tint = e.fondo, modifier = Modifier.size(16.dp))
                                OnixText(if (DisenoElegido.prueba == null) "Puesto" else "Probando", size = o.text(13), color = e.fondo, weight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OnixText(if (corta) "Cambia toda la app, no solo el color." else d.presentacion.frase, size = o.text(14), color = e.texto.copy(alpha = 0.8f),
                        align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height((if (corta) 136 else 208).dp * k).clipToBounds()) {
                    val deLado = Modifier.width(128.dp * k).fillMaxHeight()
                    Captura(capturas[1].second, 16.dp, Modifier.align(Alignment.TopStart).offset(16.dp * k, 40.dp * k).then(deLado), soloArriba = true)
                    Captura(capturas[2].second, 16.dp, Modifier.align(Alignment.TopEnd).offset(-16.dp * k, 40.dp * k).then(deLado), soloArriba = true)
                    Captura(capturas[0].second, 16.dp, Modifier.align(Alignment.TopCenter).width(152.dp * k).fillMaxHeight(), soloArriba = true)
                }
            }
        }
    }
}

// ───────────────────────── Páginas ─────────────────────────

/** Ajustes → Apariencia → Temas. */
@Composable
internal fun PaginaTemas(propio: OnixTheme, onTema: (Diseno) -> Unit) {
    OnixText("Cambian el Inicio, Explorar, la Biblioteca, el reproductor y la barra. $LO_QUE_NO_CAMBIA", size = Onix.current.text(14), color = Onix.inicio.tenue,
        align = TextAlign.Start, maxLines = 6, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp))
    Diseno.disponibles.forEach { d -> VitrinaDeTema(d, propio) { onTema(d) } }
}

/** Un tema por dentro, vestido de él: sus pantallas, qué cambia, y probarlo o usarlo siempre a la mano. */
@Composable
internal fun PaginaTema(d: Diseno, propio: OnixTheme, onAtras: () -> Unit, onProbar: () -> Unit, onUsar: () -> Unit) {
    val capturas = capturasDe(d, propio)
    ConTema(temaDe(d, propio)) {
        val e = Onix.inicio
        val o = Onix.current
        IconosDelSistema(clara = !e.oscuro)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // En un celular bajito las capturas se achican para que el nombre del tema alcance a verse sin bajar.
            val alto = minOf(448.dp, maxHeight * 0.52f)
            val ancho = alto * FORMA_CAPTURA
            val orilla = (maxWidth - ancho) / 2
            val letraGrande = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
            PaginaAjuste(d.nombre, onAtras, tituloGrande = false, umbralDp = alto.value.toInt() + 72) {
                HorizontalPager(
                    rememberPagerState { capturas.size }, contentPadding = PaddingValues(horizontal = orilla), pageSize = PageSize.Fixed(ancho),
                    pageSpacing = 16.dp, beyondViewportPageCount = 1, modifier = Modifier.fillMaxWidth(),
                ) { i ->
                    val (nombre, id) = capturas[i]
                    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "$nombre con ${d.nombre}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Captura(id, 20.dp, Modifier.padding(vertical = 8.dp).size(ancho, alto))
                        Spacer(Modifier.height(4.dp))
                        OnixText(nombre, size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold)
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(16.dp))
                    OnixText(d.nombre, size = o.text(40), color = e.texto, weight = FontWeight.ExtraBold, align = TextAlign.Start, maxLines = 2,
                        letterSpacing = (-1).sp, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OnixText(AnnotatedString(d.presentacion.que), size = o.text(16), color = e.texto)
                    Spacer(Modifier.height(8.dp))
                    d.presentacion.cambia.forEach { (que, como) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            OnixText(que, size = o.text(15), color = e.tenue, weight = FontWeight.Medium, align = TextAlign.Start,
                                modifier = Modifier.width(96.dp * letraGrande))
                            Spacer(Modifier.width(16.dp))
                            OnixText(AnnotatedString(como), size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(e.linea))
                    }
                    OnixText(LO_QUE_NO_CAMBIA, size = o.text(14), color = e.tenue, align = TextAlign.Start, maxLines = 4,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                    Spacer(Modifier.height(80.dp))
                }
            }
            BotonesDelTema(d, onProbar, onUsar)
        }
    }
}

@Composable
private fun BoxScope.BotonesDelTema(d: Diseno, onProbar: () -> Unit, onUsar: () -> Unit) {
    val e = Onix.inicio
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(0f to e.fondo.copy(alpha = 0f), 0.36f to e.fondo, 1f to e.fondo))
            .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            DisenoElegido.diseno == d -> Row(
                Modifier.weight(1f).height(56.dp).border(1.dp, e.texto.copy(alpha = 0.3f), RoundedCornerShape(28.dp)),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(IconosAjustes.ok, null, tint = e.texto, modifier = Modifier.size(20.dp))
                OnixText(if (DisenoElegido.prueba == null) "Lo traes puesto" else "Lo estás probando", size = Onix.current.text(16), color = e.texto, weight = FontWeight.Bold)
            }
            d == Diseno.FOSTER -> BotonDelTema("Regresar a este", lleno = true, Modifier.weight(1f), onUsar)
            else -> {
                BotonDelTema("Probar", lleno = false, Modifier.weight(1f), onProbar)
                BotonDelTema("Usar", lleno = true, Modifier.weight(1f), onUsar)
            }
        }
    }
}

@Composable
private fun BotonDelTema(texto: String, lleno: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        modifier.height(56.dp).tocableHundido(onClick, 0.97f).clip(RoundedCornerShape(28.dp))
            .background(if (lleno) e.principal else lerp(e.fondo, e.texto, 0.14f)),
        contentAlignment = Alignment.Center,
    ) { OnixText(texto, size = Onix.current.text(16), color = if (lleno) e.sobrePrincipal else e.texto, weight = FontWeight.Bold) }
}
