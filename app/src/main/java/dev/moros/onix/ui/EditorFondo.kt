package dev.moros.onix.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.FondoPropio
import dev.moros.onix.data.FondosPropios
import dev.moros.onix.data.Lectura
import dev.moros.onix.data.Material
import dev.moros.onix.data.PrepararPortada
import dev.moros.onix.data.Song
import dev.moros.onix.theme.EstiloReproductor
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.reproductor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class CualFondo { SIEMPRE, MIO, ESCENA }

/** El fondo como se va escogiendo en «Cambiar portada», sin guardar. [propio] = el que ya tenía esa canción; [general] = el de todas. */
internal class EdicionDeFondo(private val propio: FondoPropio?, private val general: FondoPropio?) {
    val antes: FondoPropio? = (propio ?: general)?.takeUnless { it.elDeSiempre }
    /** Se está viendo el de todas, no uno suyo. */
    val vieneDeTodas = propio == null && general != null
    val hayGeneral = general != null

    var cual by mutableStateOf(
        when {
            antes == null -> CualFondo.SIEMPRE
            antes.dibujo != null -> CualFondo.ESCENA
            else -> CualFondo.MIO
        },
    )
    /** Lo recién escogido de la galería; null = el que ya tenía. */
    var acomodo by mutableStateOf<Acomodo?>(null)
    val pintado = Pintado(antes?.dibujo).apply {
        suyos = antes?.dibujo != null && !antes.deLaCancion
        // Detrás de todo, un golpe fuerte distrae.
        if (antes?.dibujo == null) fuerza = 0.5f
    }
    var oscuro by mutableFloatStateOf(antes?.oscuro ?: FondoPropio.OSCURO_NORMAL)
    var conPortada by mutableStateOf(antes?.conPortada ?: false)
    var paraTodas by mutableStateOf(false)

    val nuevo: Acomodo? get() = acomodo.takeIf { cual == CualFondo.MIO }

    /** Cómo quedaría, sin contar lo recién escogido de la galería. */
    private fun queda(): FondoPropio? = when (cual) {
        CualFondo.SIEMPRE -> null
        CualFondo.MIO -> antes?.takeIf { it.dibujo == null }?.copy(oscuro = oscuro, conPortada = conPortada)
        CualFondo.ESCENA -> pintado.escena(null)?.let { FondoPropio(dibujo = it, deLaCancion = !pintado.suyos, oscuro = oscuro, conPortada = conPortada) }
    }

    val cambio: Boolean get() = nuevo != null || (if (paraTodas) queda() != general || propio != null else queda() != antes)

    suspend fun guardar(context: Context, id: Long, avance: (Float) -> Unit) {
        val f = nuevo?.let { PrepararPortada.hacerFondo(context, it.material, it.encuadre, it.desde, avance).copy(oscuro = oscuro, conPortada = conPortada) } ?: queda()
        withContext(Dispatchers.IO) { if (paraTodas) FondosPropios.ponerEnTodas(context, id, f) else FondosPropios.ponerEnUna(context, id, f) }
    }
}

@Composable
internal fun rememberEdicionDeFondo(song: Song): EdicionDeFondo {
    val context = LocalContext.current
    return remember(song.id) { FondosPropios.todos(context).let { EdicionDeFondo(it.canciones[song.id.toString()], it.todas) } }
}

/** El reproductor en chiquito con el fondo puesto, para ver si se leen los controles. Uno de la galería se acomoda ahí mismo. */
@Composable
internal fun VistaDeFondo(f: EdicionDeFondo, ancho: Dp, portada: ImageBitmap?, colores: List<Int>?, activa: Boolean, golpe: () -> Float) {
    val e = Onix.reproductor
    val propio = f.cual != CualFondo.SIEMPRE
    Box(Modifier.fillMaxSize().background(e.base)) {
        val nuevo = f.nuevo
        when {
            !propio -> FondoDeSiempreChico(portada, e)
            nuevo != null -> VistaDeMaterial(nuevo, ancho, activa, "Fondo: arrastra para acomodarlo")
            else -> {
                val guardado = f.antes?.takeIf { f.cual == CualFondo.MIO }
                    ?: f.pintado.escena(null)?.let { FondoPropio(dibujo = it) }
                if (guardado != null) PinturaDeFondo(guardado, if (guardado.dibujo == null || f.pintado.suyos) SUS_COLORES else ColoresDeFondo(colores), puede = true, anda = true, golpe = golpe)
            }
        }
        if (propio) Box(Modifier.fillMaxSize().veloDeFondo { f.oscuro })
        // Con un fondo propio las letras van claras en cualquier tema, igual que en el reproductor.
        ReproductorDeMuestra(portada, if (propio) Color.White else e.tinta)
    }
}

@Composable
private fun FondoDeSiempreChico(portada: ImageBitmap?, e: EstiloReproductor) {
    if (portada != null) Image(portada, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f; alpha = if (e.claro) 0.46f else 1f }.blur(16.dp))
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(0f to e.veloArriba, 0.5f to e.veloMedio, 1f to e.veloAbajo)) })
}

@Composable
private fun ReproductorDeMuestra(portada: ImageBitmap?, tinta: Color) {
    Column(Modifier.fillMaxSize().clearAndSetSemantics { }.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.7f))
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(tinta.copy(alpha = 0.12f))) {
            if (portada != null) Image(portada, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth(0.7f).height(6.dp).background(tinta, CircleShape))
            Box(Modifier.fillMaxWidth(0.45f).height(4.dp).background(tinta.copy(alpha = 0.7f), CircleShape))
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).background(tinta.copy(alpha = 0.3f), CircleShape)) {
            Box(Modifier.fillMaxWidth(0.4f).height(3.dp).background(tinta, CircleShape))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Icon(IconosRepro.anterior, null, tint = tinta, modifier = Modifier.size(16.dp))
            Icon(IconosRepro.pausa, null, tint = tinta, modifier = Modifier.size(24.dp))
            Icon(IconosRepro.siguiente, null, tint = tinta, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.weight(1f))
    }
}

/** La pestaña «Fondo»: cuál, qué tan oscuro y en qué canciones. */
@Composable
internal fun OpcionesDeFondo(
    f: EdicionDeFondo, song: Song, portada: ImageBitmap?, colores: List<Int>?, ocupado: Boolean, recado: String?, onRecado: (String?) -> Unit,
) {
    val context = LocalContext.current
    val e = Onix.inicio
    val alcance = rememberCoroutineScope()
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        onRecado("Abriendo…")
        alcance.launch {
            when (val l = PrepararPortada.leer(context, uri)) {
                is Lectura.No -> onRecado(l.porQue)
                is Lectura.Lista -> {
                    f.oscuro = FondoPropio.oscuroPara(withContext(Dispatchers.Default) { luminanciaMedia(l.material.foto.asImageBitmap()) })
                    f.acomodo = Acomodo(l.material, FondoPropio.FORMA)
                    f.cual = CualFondo.MIO
                    onRecado(null)
                }
            }
        }
    }
    val fotoDeAntes by produceState<ImageBitmap?>(null, f) {
        val nombre = f.antes?.foto?.ifEmpty { null } ?: return@produceState
        value = withContext(Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(FondosPropios.archivo(context, nombre).path)?.asImageBitmap() }
    }
    val mia = f.acomodo?.material?.foto?.let { b -> remember(b) { b.asImageBitmap() } } ?: fotoDeAntes

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val r = Onix.reproductor
        OpcionPortada("El de siempre", null, null, f.cual == CualFondo.SIEMPRE, Modifier.weight(1f), muestra = { FondoDeSiempreChico(portada, r) }) {
            if (!ocupado) { f.cual = CualFondo.SIEMPRE; onRecado(null) }
        }
        OpcionPortada("Tu foto, GIF o video", mia, Icons.Outlined.Image, f.cual == CualFondo.MIO, Modifier.weight(1f)) {
            if (ocupado) return@OpcionPortada
            if (mia == null || f.cual == CualFondo.MIO) pedir.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            else { f.cual = CualFondo.MIO; onRecado(null) }
        }
        Spacer(Modifier.weight(1f))
    }
    if (recado != null) Nota(recado, fuerte = true)
    else Nota(
        when {
            f.cual == CualFondo.MIO -> "Tócala otra vez para escoger otra."
            f.cual == CualFondo.SIEMPRE -> "Es la portada desenfocada. Un fondo tuyo nunca se pone solo."
            else -> "Va detrás de todo en el reproductor."
        },
    )
    f.nuevo?.let { AjustesDeMaterial(it, !ocupado, "Arrastra el fondo para acomodarlo") }
    if (puedeDibujarse) {
        TituloDeAjuste("Escenas de Foster", "Las dibuja tu celular")
        Escenas(if (f.cual == CualFondo.ESCENA) f.pintado.escena else null, if (f.pintado.suyos) null else colores) {
            if (!ocupado) { f.pintado.escena = it; f.cual = CualFondo.ESCENA; onRecado(null) }
        }
    }
    if (f.cual == CualFondo.SIEMPRE && f.antes == null && !f.hayGeneral) return

    if (f.cual != CualFondo.SIEMPRE) {
        TituloDeAjuste("Oscurecer", "Para que se lean los controles")
        Deslizador(f.oscuro, FondoPropio.OSCURO, !ocupado, "Oscurecer el fondo") { f.oscuro = it }
    }
    if (f.cual == CualFondo.ESCENA) {
        TituloDeAjuste("Color", null)
        Seg(listOf(false to "El de la canción", true to "El suyo"), f.pintado.suyos, caja = e.tarjeta) { f.pintado.suyos = it }
        ComoSeSiente(f.pintado, song, conRitmo = true)
    }
    val seMueve = when (f.cual) {
        CualFondo.SIEMPRE -> false
        CualFondo.MIO -> f.nuevo?.let { it.material.tipo != Material.Tipo.FOTO } ?: (f.antes?.seMueve == true)
        CualFondo.ESCENA -> true
    }
    if (seMueve) {
        Spacer(Modifier.height(24.dp))
        Interruptor(
            "Moverlo junto con la portada",
            "Si la portada también se mueve, son dos cosas a la vez: gasta más batería. Apagado, ahí el fondo se queda quieto.",
            f.conPortada,
        ) { f.conPortada = it }
    }
    TituloDeAjuste("Ponerlo en", null)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pastilla("Solo esta", !f.paraTodas) { if (!ocupado) f.paraTodas = false }
        Pastilla("Todas", f.paraTodas) { if (!ocupado) f.paraTodas = true }
    }
    Nota(
        when {
            f.paraTodas && f.cual == CualFondo.SIEMPRE -> "Se quita el fondo de todas. Las canciones con uno propio lo conservan."
            f.paraTodas -> "Las canciones que ya tienen el suyo lo conservan."
            f.vieneDeTodas -> "Ahora usa el que pusiste para todas. Si lo cambias aquí, solo cambia en esta."
            f.hayGeneral && f.cual == CualFondo.SIEMPRE -> "Esta se queda con el de siempre aunque las demás lleven el tuyo."
            else -> "Las demás se quedan como están."
        },
    )
    Spacer(Modifier.height(16.dp))
    if (seMueve) Nota(notaDeMovimiento("Se mueve mientras suena la canción y se para al pausarla."))
    Nota("El Grimorio y Rolo siguen con su propio fondo.")
    val estilo = dev.moros.onix.theme.ReproductorElegido.estilo
    if (estilo.sobreFoto) Nota("Traes el reproductor «${estilo.nombre}»: ahí la portada va en lugar del fondo. En los demás sí se ve.")
}
