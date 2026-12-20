package dev.moros.onix.grimorio

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.moros.onix.data.FotosDeArtista
import dev.moros.onix.data.InnerTube
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.normalTexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * El artista principal de una página (la carta de cada día lleva SU foto): el que más se repite entre sus
 * canciones (por artista principal, "A, B" cuenta como A); si empatan, el que sale primero.
 */
fun artistaDelDia(p: PaginaGrimorio): String? = p.artista ?: artistasDeLaPagina(p).firstOrNull()

/** Los artistas principales de la página, del que más se repite al que menos (empates: el que sale primero). */
fun artistasDeLaPagina(p: PaginaGrimorio): List<String> =
    p.entradas.map { artistaPrincipal(it.artista).trim() }.filter { it.isNotBlank() }
        .groupBy { normalTexto(it) }
        .values.sortedByDescending { it.size }
        .map { it.first() }

/**
 * Fotos de artista por NOMBRE (Grimorio, estadísticas, artistas sin canal). La foto se busca una vez (InnerTube: el
 * artista por su nombre; si no da foto, la de su canal) y el link se guarda en SharedPreferences "grimorio_fotos" para
 * siempre: la imagen misma ya la guarda `ImagenRemota` en el celular, así que se ven también sin internet.
 *
 * Cuidar las búsquedas: cada una es un "search" a YouTube y una lista de artistas puede pedir muchas al deslizar.
 * Por eso: el mismo nombre se pide UNA vez aunque varias pantallas lo quieran a la vez, van de dos en dos, "no tiene
 * foto" se anota ("!<ms>") y no se vuelve a preguntar en [REINTENTAR_SIN_FOTO], y si la red falló se espera
 * [ESPERA_FALLO] antes de intentar otra vez ese nombre.
 */
object FotosDelGrimorio {
    private val memoria = ConcurrentHashMap<String, String>()
    private val enCamino = ConcurrentHashMap<String, kotlinx.coroutines.Deferred<String?>>()
    private val fallo = ConcurrentHashMap<String, Long>()
    private val turnos = kotlinx.coroutines.sync.Semaphore(2)
    private val alcance = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private const val SIN_FOTO = "!"
    private const val REINTENTAR_SIN_FOTO = 3 * 24 * 60 * 60_000L
    private const val ESPERA_FALLO = 10 * 60_000L

    private fun prefs(context: Context) = context.getSharedPreferences("grimorio_fotos", Context.MODE_PRIVATE)

    /** Lo guardado tal cual (link o "!<ms>"). */
    private fun guardado(context: Context, clave: String): String? =
        memoria[clave] ?: prefs(context).getString(clave, null)?.also { memoria[clave] = it }

    fun enMemoria(context: Context, nombre: String): String? =
        guardado(context, normalTexto(nombre))?.takeUnless { it.startsWith(SIN_FOTO) }

    /** ¿Ya se sabe que no tiene foto (y aún no toca volver a preguntar), o falló hace poco? */
    private fun noPreguntar(context: Context, clave: String): Boolean {
        val ahora = System.currentTimeMillis()
        fallo[clave]?.let { if (ahora - it < ESPERA_FALLO) return true }
        val g = guardado(context, clave) ?: return false
        if (!g.startsWith(SIN_FOTO)) return false
        val cuando = g.removePrefix(SIN_FOTO).toLongOrNull() ?: 0L
        return ahora - cuando < REINTENTAR_SIN_FOTO
    }

    suspend fun foto(context: Context, nombre: String): String? {
        val clave = normalTexto(nombre)
        if (clave.isBlank()) return null
        enMemoria(context, nombre)?.let { return it }
        if (noPreguntar(context, clave)) return null
        val app = context.applicationContext
        val tarea = enCamino.computeIfAbsent(clave) {
            alcance.async {
                try {
                    turnos.withPermit { buscar(app, nombre, clave) }
                } finally {
                    enCamino.remove(clave)
                }
            }
        }
        return tarea.await()
    }

    private suspend fun buscar(context: Context, nombre: String, clave: String): String? {
        enMemoria(context, nombre)?.let { return it }
        val (respondio, a) = InnerTube.buscarArtistaRespondio(nombre)
        if (!respondio) { fallo[clave] = System.currentTimeMillis(); return null }
        val url = a?.let { it.foto ?: FotosDeArtista.foto(context, it.canal) }?.takeIf { it.isNotBlank() }
        val valor = url ?: (SIN_FOTO + System.currentTimeMillis())
        if (url != null && a != null) FotosDeArtista.anotar(a.canal, url)
        memoria[clave] = valor
        prefs(context).edit().putString(clave, valor).apply()
        return url
    }
}

/** El link de la foto de [nombre] (null mientras se busca o si no hay). */
@Composable
fun rememberFotoDelArtista(nombre: String?): String? {
    val context = LocalContext.current
    val inicial = remember(nombre) { nombre?.let { FotosDelGrimorio.enMemoria(context, it) } }
    return produceState(inicial, nombre) {
        value = inicial
        if (nombre != null && inicial == null) value = FotosDelGrimorio.foto(context, nombre)
    }.value
}

/**
 * La decoración de la carta: si existe `grimorio_marco_<estación>` (o `grimorio_marco`), su marco encima en modo
 * "screen" (el negro del dibujo desaparece); si no, un marco fino dibujado: doble línea vino con rombos en las esquinas.
 */
@SuppressLint("DiscouragedApi")
@Composable
fun DecoracionDeCarta(dia: java.time.LocalDate, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val id = remember(dia) { ArteGrimorio.drawable(context, ArteGrimorio.marco(dia)) }
    if (id != 0) {
        val marco: ImageBitmap = ImageBitmap.imageResource(id)
        Canvas(modifier) {
            drawImage(
                marco,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(marco.width, marco.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                blendMode = BlendMode.Screen,
            )
        }
        return
    }
    val vino = ColoresGrimorio.vino
    val tenue = ColoresGrimorio.vinoBorde
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val u = 1.dp.toPx()
            val m1 = 6 * u
            val m2 = 10 * u
            drawRoundRect(vino, Offset(m1, m1), Size(size.width - 2 * m1, size.height - 2 * m1), CornerRadius(4 * u), style = Stroke(u))
            drawRoundRect(tenue, Offset(m2, m2), Size(size.width - 2 * m2, size.height - 2 * m2), CornerRadius(2 * u), style = Stroke(0.8f * u))
            // Rombos en las esquinas y a la mitad de arriba y abajo.
            val r = 4 * u
            fun rombo(c: Offset) {
                val p = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r, c.y); close() }
                drawPath(p, ColoresGrimorio.fondo)
                drawPath(p, vino, style = Stroke(u))
            }
            listOf(
                Offset(m1, m1), Offset(size.width - m1, m1), Offset(m1, size.height - m1), Offset(size.width - m1, size.height - m1),
                Offset(size.width / 2, m1), Offset(size.width / 2, size.height - m1),
            ).forEach(::rombo)
        }
    }
}

/**
 * Funde lo dibujado hacia abajo: lo de arriba se ve completo y hacia el final se vuelve transparente, así deja ver el
 * fondo de la pantalla (no un color sólido). [desde] = hasta dónde (0..1 del alto) se ve completo.
 */
fun Modifier.desvanecerHaciaAbajo(desde: Float = 0.55f): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                desde to Color.Black, 1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/**
 * Funde la imagen CON el fondo de la pantalla (no la pone encima): se mezcla en modo "pantalla" (lo negro de la imagen
 * desaparece y deja ver el fondo, lo claro se queda) y además se desvanece hacia abajo. Así las dos son una sola ilustración.
 */
fun Modifier.fundirConElFondo(desde: Float = 0.45f): Modifier = this.drawWithContent {
    val capa = androidx.compose.ui.graphics.Paint().apply { blendMode = BlendMode.Screen }
    drawIntoCanvas { canvas ->
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), capa)
        drawContent()
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(desde to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
        canvas.restore()
    }
}
