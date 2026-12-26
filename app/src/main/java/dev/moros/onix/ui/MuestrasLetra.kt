package dev.moros.onix.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.Artwork
import dev.moros.onix.data.Letras
import dev.moros.onix.data.RecorteEnLetra
import dev.moros.onix.data.Recortes
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberArtwork
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.AccesosRapidos
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.reproductor
import dev.moros.onix.theme.tarjeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Versos inventados para las muestras: no hace falta esperar la letra de lo que suena, y la de verdad no es nuestra. */
private val VERSOS = """Dejé la luz prendida en el pasillo
por si volvías tarde y sin hablar
la lluvia se quedó con tu abrigo
y yo con tus canciones sin cantar
Las calles se aprendieron tu nombre
el bar de la esquina ya cerró
y sigo preguntándole a la noche
en qué semáforo se nos perdió
Quédate
aunque sea lo que dura esta canción
que el silencio hace más ruido
que los dos
Guardé tu risa en un cajón vacío
tus cartas en el libro que no abrí
aprendí a dormir del lado frío
de una cama que pregunta por ti""".lines().mapIndexed { i, l -> Letras.Linea(3_000L + i * 4_000L, l) }

private const val DURAN = 68_000L

/** En qué momento luce cada una: el Retrato, casi completo. */
private val EstiloLetraRepro.luce: Long get() = if (this == EstiloLetraRepro.RETRATO) 55_300L else 25_600L

/** Ajustes → la letra de las canciones: las que llenan la pantalla, con la portada que suena. */
@Composable
internal fun PaginaLetraDeCanciones(estado: PlayerState) {
    val context = LocalContext.current
    val e = Onix.inicio
    val o = Onix.current
    val elegida = LetraReproductor.estilo.value
    val dentro = !elegida.enEscena
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { selected = dentro; role = Role.RadioButton }
            .tarjeta(RoundedCornerShape(16.dp), e.tarjeta).border(if (dentro) 2.dp else 0.dp, if (dentro) e.texto else Color.Transparent, RoundedCornerShape(16.dp))
            .clickableSinOnda { LetraReproductor.ponerEstilo(context, LetraReproductor.deSiempre.value) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            OnixText("Dentro del reproductor", size = o.text(16), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            OnixText("La de siempre: los versos en lista", size = o.text(13), color = e.tenue, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        }
        if (dentro) Icon(IconosAjustes.ok, null, tint = e.texto, modifier = Modifier.size(20.dp))
    }
    Spacer(Modifier.height(24.dp))
    NotaDeAccesos()
    MuestrasDeDos(
        EstiloLetraRepro.deEscena, elegida, { it.nombre }, { it.corto }, onElegir = { LetraReproductor.ponerEstilo(context, it) },
        aLaMano = { AccesosRapidos.letras.tiene(it.name) }, onALaMano = { AccesosRapidos.letras.cambiar(context, it.name) },
    ) { l, m -> MuestraDeLetra(l, estado.song, m, recortando = true, recortada = RecorteEnLetra.enTodas) }
    AnimatedVisibility(elegida == EstiloLetraRepro.DETRAS) {
        Column {
            Sec("La portada en «Detrás»")
            Caja {
                Seg(RECORTES, RecorteEnLetra.enTodas) { RecorteEnLetra.ponerEnTodas(context, it) }
                NotaA(comoSale(RecorteEnLetra.enTodas) + " En el ⋮ de la letra se puede cambiar nada más en una canción.")
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    OnixText(
        "Necesitan que la letra traiga sus tiempos; en las canciones que no, sale la de siempre.", size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 3,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
}

private val RECORTES = listOf(true to "Recortada", false to "Completa")
private fun comoSale(recortada: Boolean) = if (recortada) "La persona se recorta y queda encima de los versos." else "La portada sale completa y los versos se asoman detrás de ella."

/** Con «Detrás» puesta: cómo sale la portada de [song]. Lo que se escoja aquí es nada más para ella. */
@Composable
internal fun RecortadaOCompleta(song: Song) {
    val context = LocalContext.current
    AnimatedVisibility(LetraReproductor.estilo.value == EstiloLetraRepro.DETRAS) {
        val si = RecorteEnLetra.de(song.id)
        // Si no hay a quién recortar, escoger «Recortada» no cambia nada: hay que decirlo.
        val hayAQuien by produceState<Boolean?>(null, song.id, song.uri, si) {
            value = null
            if (si) Artwork.load(context, song.uri, 800)?.let { value = Recortes.de(context, it, Recortes.origen(song)) != null }
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            Seg(RECORTES, si, caja = Onix.inicio.grupoHoja) { RecorteEnLetra.ponerEnUna(context, song.id, it) }
            NotaA(if (si && hayAQuien == false) "En esta portada no se pudo recortar a nadie, así que sale completa." else comoSale(si) + " Solo en esta canción.")
        }
    }
}

/** Un momento de la escena de verdad, dibujado al tamaño de la muestra. [recortando] false = solo usa el recorte si ya estaba hecho. */
@Composable
private fun MuestraDeLetra(estilo: EstiloLetraRepro, song: Song?, modifier: Modifier, recortando: Boolean, recortada: Boolean = RecorteEnLetra.de(song?.id)) {
    val context = LocalContext.current
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        var foto by remember(estilo, song?.id, w, h) { mutableStateOf<ImageBitmap?>(null) }
        val conFigura = estilo == EstiloLetraRepro.DETRAS && recortada
        LaunchedEffect(estilo, song?.id, song?.uri, w, h, conFigura) {
            val tipos = withContext(Dispatchers.Default) { TiposDeEscena(context) }
            var ultima: PortadaDeEscena? = null
            portadaDeEscena(context, song, conFigura, recortando) { ultima = it }
            val p = ultima ?: return@LaunchedEffect
            foto = withContext(Dispatchers.Default) { runCatching { retratoDe(estilo, p, tipos, song?.title.orEmpty(), w, h) }.getOrNull() }
        }
        foto?.let { Image(it, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }
    }
}

private fun retratoDe(estilo: EstiloLetraRepro, p: PortadaDeEscena, tipos: TiposDeEscena, titulo: String, w: Int, h: Int): ImageBitmap? {
    val e = estilo.escena(DatosDeEscena(w, h, w / 360f, 0f, 0f, versosVivos(VERSOS, DURAN), titulo, p.foto, p.figura, p.encuadre, p.colores, tipos)) ?: return null
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    e.prepara(estilo.luce)
    // Varias pasadas: las que se mueven tienen que llegar a su lugar.
    e.pinta(c, estilo.luce, 0f)
    e.pinta(c, estilo.luce, 2f)
    return b.asImageBitmap()
}

/**
 * En el ⋮ y en la letra: las de dentro del reproductor ([deDentro]; en los diseños que solo tienen una es «La de siempre») y las que llenan la
 * pantalla, en fila.
 */
@Composable
internal fun ElegirLetra(song: Song?, deDentro: Boolean) {
    val context = LocalContext.current
    val elegida = LetraReproductor.estilo.value
    val siempre = LetraReproductor.deSiempre.value
    val arte = rememberArtwork(song?.uri, 96.dp)
    val color by produceState<Color?>(null, arte) { arte?.let { img -> value = withContext(Dispatchers.Default) { colorDominante(img) } } }
    // La puesta, como estaba al abrir la hoja: si no está marcada, no se quita de la fila en cuanto se prueba otra.
    val puesta = remember { elegida }
    val todas = (if (deDentro) EstiloLetraRepro.deSiempre else listOf(siempre)) + EstiloLetraRepro.deEscena.filter { it == puesta || AccesosRapidos.letras.tiene(it.name) }
    // Arranca donde se vea la que está puesta, con la de antes asomada.
    val fila = rememberScrollState(with(LocalDensity.current) { ((todas.indexOf(elegida) - 1).coerceAtLeast(0) * 104).dp.roundToPx() })
    FilaDeAccesos(PAGINA_LETRA_CANCIONES, fila) {
        todas.forEach { l ->
            Acceso(if (l.enEscena || deDentro) l.nombre else "La de siempre", l == elegida, { LetraReproductor.ponerEstilo(context, l) }) { m ->
                if (l.enEscena) MuestraDeLetra(l, song, m, recortando = false) else Croquis(l.takeIf { deDentro }, arte, color, m)
            }
        }
    }
}

/** Las de dentro del reproductor, en unas rayas: dónde quedan los versos. null = la que traiga el diseño. */
@Composable
private fun Croquis(l: EstiloLetraRepro?, arte: ImageBitmap?, color: Color?, modifier: Modifier) {
    val fondo = lerp(color ?: Onix.reproductor.hueco, Color.Black, 0.55f)
    BoxWithConstraints(modifier.background(fondo)) {
        val u = maxWidth / 36
        val (y, renglones) = when (l) {
            EstiloLetraRepro.PORTADA -> 9 to 4
            EstiloLetraRepro.ENFOQUE -> 6 to 7
            else -> 6 to 5
        }
        if (l == EstiloLetraRepro.PORTADA && arte != null) {
            Image(arte, null, contentScale = ContentScale.Crop, alpha = 0.35f, modifier = Modifier.offset(u * 3, u * 6).size(u * 30).clip(RoundedCornerShape(u * 2)))
        }
        repeat(renglones) { i ->
            val va = i == 1
            Box(Modifier.offset(u * if (l == EstiloLetraRepro.PORTADA) 6 else 3, u * (y + i * 6)).size(u * (24 - (i * 5) % 9), u * if (va) 3 else 2)
                .background(Color.White.copy(alpha = if (va) 1f else 0.35f), RoundedCornerShape(u)))
        }
        if (l != EstiloLetraRepro.ENFOQUE) Box(Modifier.offset(u * 3, u * 42).size(u * 16, u * 2).background(Color.White.copy(alpha = 0.7f), RoundedCornerShape(u)))
        Box(Modifier.offset(u * 3, u * 50).size(u * 30, u).background(Color.White.copy(alpha = 0.4f), RoundedCornerShape(u)))
        listOf(9, 17, 25).forEach { c -> Box(Modifier.offset(u * c, u * 55).size(u * 2, u * 3).background(Color.White, RoundedCornerShape(u))) }
    }
}
