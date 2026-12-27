package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Quien canta, solo y recortado a lo que ocupa ([caja], dentro de su portada). [cabeza] = el centro de su cabeza, a lo ancho de la portada.
 * [orilla] = dónde empieza en cada altura, de arriba a abajo (0..1 de su ancho; 1 = ahí no hay nada).
 */
class FiguraDeHoy(val imagen: ImageBitmap, val caja: CajaDeFigura, val cabeza: Float, val orilla: FloatArray)

/** [figura] null = esa portada va completa. */
class LoDeFigura(val figura: FiguraDeHoy?)

/**
 * Las figuras de los Inicios que las sacan de su portada. Aquí van solas y a la vista de todos, así que solo salen las que trae el servidor y además pasan
 * [FiguraLimpia]; con cualquier duda la portada va completa. Se preparan de una en una y por adelantado: al deslizar ya están.
 */
object FigurasDeHoy {
    private const val LADO = 800
    /** Las que se desvanecen de la orilla cortada van en grupo o en una tarjeta: no necesitan todos sus puntos. */
    private const val ALTO_SUELTA = 620
    /** Hasta dónde se desvanece la orilla que cortó la foto, en partes de lo ancho de la figura. */
    private const val DESVANECE = 0.14f

    private val listas = object : LruCache<String, FiguraDeHoy>(20 * 1024) {
        override fun sizeOf(key: String, value: FiguraDeHoy) = value.imagen.width * value.imagen.height * 4 / 1024
    }
    private val completas = HashSet<String>()
    private val turno = Mutex()

    /** Cambia cuando termina una: quien esperaba la vuelve a buscar. */
    var version by mutableIntStateOf(0)
        private set

    private fun clave(uri: Uri, suelta: Boolean) = "$uri|${Metadatos.version.value}|$suelta"

    /** Lo que ya se sabe sin leer nada; null = hay que buscarlo ([buscar]). */
    fun enMemoria(uri: Uri, suelta: Boolean): LoDeFigura? {
        val k = clave(uri, suelta)
        return listas.get(k)?.let(::LoDeFigura) ?: synchronized(completas) { if (k in completas) LoDeFigura(null) else null }
    }

    /** Lo que ya se había hecho para esa portada; null = todavía no se le ha pedido. [suelta] = la orilla que cortó la foto va desvanecida. */
    suspend fun buscar(context: Context, song: Song, suelta: Boolean): LoDeFigura? {
        enMemoria(song.uri, suelta)?.let { return it }
        // Tu portada nunca sale del celular: esa va completa.
        if (Recortes.origen(song) == null) return anotar(song.uri, suelta, null)
        val portada = Artwork.load(context, song.uri, LADO) ?: return null
        return Recortes.yaDelServidor(context, portada)?.let { anotar(song.uri, suelta, it.figura) }
    }

    /** Pide las que falten, en ese orden. */
    suspend fun preparar(context: Context, songs: List<Song>, suelta: Boolean) = turno.withLock {
        for (s in songs) {
            if (buscar(context, s, suelta) != null) continue
            val origen = Recortes.origen(s) ?: continue
            val portada = Artwork.load(context, s.uri, LADO) ?: continue
            val figura = Recortes.delServidor(context, portada, origen)
            // null también es «no hay internet»: entonces no se anota y se vuelve a pedir otro día.
            if (figura != null) anotar(s.uri, suelta, figura) else if (buscar(context, s, suelta) == null) continue
            version++
            // Los modelos ocupan dos núcleos un par de segundos: entre una y otra, un respiro.
            delay(600)
        }
    }

    private suspend fun anotar(uri: Uri, suelta: Boolean, figura: Figura?): LoDeFigura {
        val lista = figura?.let { withContext(Dispatchers.Default) { runCatching { armar(it, suelta) }.getOrNull() } }
        val k = clave(uri, suelta)
        if (lista != null) listas.put(k, lista) else synchronized(completas) { completas.add(k) }
        return LoDeFigura(lista)
    }

    internal fun armar(f: Figura, suelta: Boolean): FiguraDeHoy? {
        val tapado = tapado(f.entera)
        if (!FiguraLimpia.sirve(tapado)) return null
        val caja = FiguraLimpia.caja(tapado) ?: return null
        val completa = if (f.lugar.cortada) Recortes.soloHastaElPie(f).mapa else f.entera
        val lado = f.entera.width
        // Un punto de más por lado: el pelo que sale de la caja también cuenta.
        val margen = lado / FiguraLimpia.LADO
        val x = ((caja.izquierda * lado).toInt() - margen).coerceAtLeast(0)
        val y = ((caja.arriba * lado).toInt() - margen).coerceAtLeast(0)
        val x2 = ((caja.derecha * lado).roundToInt() + margen).coerceAtMost(completa.width)
        val y2 = ((caja.abajo * lado).roundToInt() + margen).coerceAtMost(completa.height)
        if (x2 - x < 8 || y2 - y < 8) return null
        val real = CajaDeFigura(x / lado.toFloat(), y / lado.toFloat(), x2 / lado.toFloat(), y2 / lado.toFloat())
        var sola = Bitmap.createBitmap(completa, x, y, x2 - x, y2 - y)
        if (suelta) {
            if (sola.height > ALTO_SUELTA) sola = sola.scale((sola.width * ALTO_SUELTA / sola.height.toFloat()).roundToInt().coerceAtLeast(1), ALTO_SUELTA)
            if (caja.cortaIzquierda || caja.cortaDerecha) sola = sinOrillas(sola, caja.cortaIzquierda, caja.cortaDerecha)
        }
        return FiguraDeHoy(sola.asImageBitmap().also { it.prepareToDraw() }, real, f.lugar.centro, FiguraLimpia.orilla(tapado, real))
    }

    private fun sinOrillas(b: Bitmap, izquierda: Boolean, derecha: Boolean): Bitmap {
        val suave = if (b.isMutable) b else b.copy(Bitmap.Config.ARGB_8888, true)
        val negro = 0xFF shl 24
        val pincel = Paint().apply {
            shader = LinearGradient(
                0f, 0f, suave.width.toFloat(), 0f, intArrayOf(if (izquierda) 0 else negro, negro, negro, if (derecha) 0 else negro),
                floatArrayOf(0f, DESVANECE, 1f - DESVANECE, 1f), Shader.TileMode.CLAMP,
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        Canvas(suave).drawPaint(pincel)
        return suave
    }

    /** Qué tan tapado está cada pedazo de la figura, promediando sus puntos: achicarla de golpe se salta la mitad y las orillas salen dudosas. */
    private fun tapado(b: Bitmap): FloatArray {
        val n = FiguraLimpia.LADO
        val lado = b.width
        val suma = FloatArray(n * n)
        val cuantos = IntArray(n * n)
        val fila = IntArray(lado)
        for (y in 0 until minOf(lado, b.height)) {
            b.getPixels(fila, 0, lado, 0, y, lado, 1)
            val cy = y * n / lado * n
            for (x in 0 until lado) { val c = cy + x * n / lado; suma[c] += (fila[x] ushr 24) / 255f; cuantos[c]++ }
        }
        return FloatArray(n * n) { if (cuantos[it] > 0) suma[it] / cuantos[it] else 0f }
    }
}
