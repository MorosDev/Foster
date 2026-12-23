package dev.moros.onix.grimorio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.FaceDetector
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import dev.moros.onix.data.ImagenRemota
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.time.LocalDate
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/*
 * EL GRABADO: las fotos de los artistas (y las pinturas del Grimorio) convertidas en grabado de tinta. Las fotos vienen
 * de mil lugares, con mil colores; así todas parecen impresas en el mismo libro. Lo que sale es solo transparencia, para
 * pintarlo del color que pida cada pantalla.
 */

/** Una cara en la foto: el punto entre los ojos y cuánto los separa (pixeles). */
internal data class Cara(val x: Float, val y: Float, val ojos: Float)

/** El cuadro de la foto que se graba. */
internal data class Cuadro(val x: Int, val y: Int, val lado: Int)

/**
 * Qué parte de una foto de [ancho]×[alto] se graba. Con caras, se acerca a ellas y deja los ojos un poco arriba del
 * centro: en un círculo chico, una foto de cuerpo entero no se reconoce. Sin caras, el cuadro más grande que quepa
 * (de una foto vertical, la parte de arriba, que es donde suele estar la cabeza).
 */
internal fun encuadre(ancho: Int, alto: Int, caras: List<Cara>): Cuadro {
    val tope = min(ancho, alto)
    if (caras.isEmpty()) return Cuadro((ancho - tope) / 2, ((alto - tope) * 0.15f).toInt(), tope)
    val mayor = caras.maxOf { it.ojos }
    // Las caras muy chicas suelen ser público o manchas que parecen cara.
    val deVerdad = caras.filter { it.ojos >= mayor * 0.5f }
    val x0 = deVerdad.minOf { it.x }
    val x1 = deVerdad.maxOf { it.x }
    val y = (deVerdad.minOf { it.y } + deVerdad.maxOf { it.y }) / 2
    // Siete veces la distancia entre los ojos: la cabeza y los hombros. Menos de la mitad de la foto saldría borroso.
    val lado = max(x1 - x0 + mayor * 5, mayor * 7).coerceIn(tope * 0.5f, tope.toFloat()).toInt()
    return Cuadro(
        ((x0 + x1) / 2 - lado / 2f).roundToInt().coerceIn(0, ancho - lado),
        (y - lado * 0.4f).roundToInt().coerceIn(0, alto - lado),
        lado,
    )
}

/** Rayas finas que engordan con la luz y se doblan con las formas. Pura cuenta, sin nada de Android. */
internal object Buril {
    /** Cada cuántos pixeles va una raya, en un grabado de [LADO]. Más juntas, al achicarlo se vuelven un velo gris. */
    private const val PASO = 6.7f
    const val LADO = 800

    /** [grises] (lado×lado, 0 negro..255 blanco) → cuánta tinta lleva cada punto (0..255, en 16 tonos). */
    fun grabar(grises: ByteArray, lado: Int): ByteArray {
        val escala = lado / LADO.toFloat()
        val luz = parejo(grises)
        // Realce local: sin él la cara queda pareja y el grabado se lee como una mancha.
        val fondo = suave(luz, lado, max(1, (28 * escala).roundToInt()))
        for (i in luz.indices) luz[i] = (luz[i] + 0.9f * (luz[i] - fondo[i])).coerceIn(0f, 1f)
        val formas = suave(luz, lado, max(1, (10 * escala).roundToInt()))
        val paso = max(3f, PASO * escala)
        val sale = ByteArray(luz.size)
        var i = 0
        for (y in 0 until lado) for (x in 0 until lado) {
            // La luz empuja la raya: por eso se curva sobre una mejilla en vez de cruzarla derecha.
            val fase = (y + 0.18f * x + 29f * escala * formas[i]) / paso
            val raya = COSENO[((fase - kotlin.math.floor(fase)) * COSENO.size).toInt().coerceIn(0, COSENO.lastIndex)]
            val t = TONO[(luz[i] * (TONO.size - 1)).toInt()]
            val a = 1f / (1f + exp(-(t - (0.06f + 0.9f * raya)) * 9f))
            val tinta = ((a - 0.06f) / 0.88f).coerceIn(0f, 1f) * min(1f, t * 6f)
            sale[i] = ((tinta * 15f).roundToInt() * 17).toByte()
            i++
        }
        return sale
    }

    private val COSENO = FloatArray(1024) { 0.5f + 0.5f * cos(2 * PI * it / 1024).toFloat() }
    private val TONO = FloatArray(1024) { ((it / 1023f - 0.10f) / 0.82f).coerceIn(0f, 1f).pow(1.25f) }

    /** Estira los tonos de la foto para que siempre haya negros y blancos: una foto lavada no da grabado. */
    private fun parejo(grises: ByteArray): FloatArray {
        val cuantos = IntArray(256)
        for (g in grises) cuantos[g.toInt() and 255]++
        val corte = grises.size / 100
        var bajo = 0
        var van = 0
        while (bajo < 255 && van + cuantos[bajo] <= corte) van += cuantos[bajo++]
        var alto = 255
        van = 0
        while (alto > 0 && van + cuantos[alto] <= corte) van += cuantos[alto--]
        val tabla = FloatArray(256)
        var debajo = 0
        for (g in 0..255) {
            val estirado = if (alto > bajo) ((g - bajo) / (alto - bajo).toFloat()).coerceIn(0f, 1f) else 0.5f
            val repartido = (debajo + cuantos[g] / 2f) / grises.size
            debajo += cuantos[g]
            tabla[g] = 0.65f * estirado + 0.35f * repartido
        }
        return FloatArray(grises.size) { tabla[grises[it].toInt() and 255] }
    }

    /** Desenfoque: tres pasadas de promedio, que juntas ya casi son un gaussiano y cuestan lo mismo con cualquier [radio]. */
    internal fun suave(de: FloatArray, lado: Int, radio: Int): FloatArray {
        var a = de.copyOf()
        var b = FloatArray(de.size)
        val ancho = 2 * radio + 1
        val columna = FloatArray(lado)
        repeat(3) {
            for (y in 0 until lado) {
                val r = y * lado
                var suma = a[r] * radio
                for (x in 0..radio) suma += a[r + min(x, lado - 1)]
                for (x in 0 until lado) {
                    b[r + x] = suma / ancho
                    suma += a[r + min(x + radio + 1, lado - 1)] - a[r + max(x - radio, 0)]
                }
            }
            for (x in 0 until lado) { columna[x] = b[x] * radio; for (y in 0..radio) columna[x] += b[min(y, lado - 1) * lado + x] }
            for (y in 0 until lado) {
                val r = y * lado
                val entra = min(y + radio + 1, lado - 1) * lado
                val salio = max(y - radio, 0) * lado
                for (x in 0 until lado) {
                    a[r + x] = columna[x] / ancho
                    columna[x] += b[entra + x] - b[salio + x]
                }
            }
        }
        return a
    }
}

/**
 * Los grabados ya hechos. Hacer uno le toma al celular una fracción de segundo, así que se hace una vez por foto y se
 * guarda; se puede borrar sin perder nada (va en la carpeta de caché).
 */
internal object Grabados {
    /** Subirla cuando cambie cómo se graba: los guardados se rehacen. */
    private const val VERSION = 1
    private const val GUARDADOS = 80
    private val memoria = LruCache<String, ImageBitmap>(8)
    /** De uno en uno: son varios megas de cuentas y el dedo puede estar girando la rueda. */
    private val turno = Semaphore(1)

    /** Lo que se puede enseñar al instante. */
    fun listo(context: Context, artista: String?): ImageBitmap? =
        artista?.let { FotosDelGrimorio.enMemoria(context, it) }?.let { memoria.get(it) }

    /** El del [artista]; si no hay foto suya, el de la pintura de ese mes. */
    suspend fun traer(context: Context, artista: String?, dia: LocalDate): ImageBitmap? {
        val url = artista?.let { FotosDelGrimorio.foto(context, it) }
        return url?.let { u -> hacer(context, u) { ImagenRemota.cargarLista(u, grande = true)?.asAndroidBitmap() } }
            ?: pintura(context, ArteGrimorio.mes(dia) + ArteGrimorio.paginas(context, dia))
    }

    suspend fun pintura(context: Context, nombres: List<String>): ImageBitmap? {
        val id = ArteGrimorio.drawable(context, nombres)
        if (id == 0) return null
        return hacer(context, "pintura:" + context.resources.getResourceEntryName(id)) {
            withContext(Dispatchers.IO) { BitmapFactory.decodeResource(context.resources, id) }
        }
    }

    private suspend fun hacer(context: Context, clave: String, foto: suspend () -> Bitmap?): ImageBitmap? {
        memoria.get(clave)?.let { return it }
        return turno.withPermit {
            memoria.get(clave) ?: try {
                val archivo = File(carpeta(context), "$VERSION-${Integer.toHexString(clave.hashCode())}-${clave.length}")
                val tinta = withContext(Dispatchers.IO) { leer(archivo) }
                if (tinta != null) aImagen(tinta).also { memoria.put(clave, it) }
                else foto()?.let { f ->
                    // Ya con la foto en la mano se termina y se guarda aunque cambies de día: si no, al volver se haría otra vez.
                    withContext(NonCancellable) {
                        val nueva = withContext(Dispatchers.Default) { Buril.grabar(grises(f), Buril.LADO) }
                        withContext(Dispatchers.IO) { guardar(archivo, nueva) }
                        aImagen(nueva).also { memoria.put(clave, it) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("Foster", "No se pudo grabar $clave", e)
                null
            }
        }
    }

    private fun carpeta(context: Context) = File(context.cacheDir, "grimorio-grabados").apply { mkdirs() }

    private fun leer(archivo: File): ByteArray? = runCatching {
        if (!archivo.exists()) return null
        archivo.setLastModified(System.currentTimeMillis())
        InflaterInputStream(archivo.inputStream().buffered()).use { it.readBytes() }.takeIf { it.size == Buril.LADO * Buril.LADO }
    }.getOrNull()

    private fun guardar(archivo: File, tinta: ByteArray) {
        runCatching {
            val junto = ByteArrayOutputStream()
            DeflaterOutputStream(junto, Deflater(Deflater.BEST_SPEED)).use { it.write(tinta) }
            val tmp = File(archivo.path + ".tmp")
            tmp.writeBytes(junto.toByteArray())
            tmp.renameTo(archivo)
            archivo.parentFile?.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(GUARDADOS).forEach { it.delete() }
        }
    }

    private fun aImagen(tinta: ByteArray): ImageBitmap =
        Bitmap.createBitmap(Buril.LADO, Buril.LADO, Bitmap.Config.ALPHA_8).apply { copyPixelsFromBuffer(ByteBuffer.wrap(tinta)); prepareToDraw() }.asImageBitmap()

    /** La foto recortada a su cuadro, en blanco y negro y del tamaño del grabado. */
    private fun grises(foto: Bitmap): ByteArray {
        val f = if (foto.config == Bitmap.Config.ARGB_8888) foto else foto.copy(Bitmap.Config.ARGB_8888, false)
        val c = encuadre(f.width, f.height, caras(f))
        val corte = Bitmap.createBitmap(f, c.x, c.y, c.lado, c.lado)
        val chico = Bitmap.createScaledBitmap(corte, Buril.LADO, Buril.LADO, true)
        val puntos = IntArray(Buril.LADO * Buril.LADO)
        chico.getPixels(puntos, 0, Buril.LADO, 0, 0, Buril.LADO, Buril.LADO)
        return ByteArray(puntos.size) { i ->
            val p = puntos[i]
            ((299 * (p shr 16 and 255) + 587 * (p shr 8 and 255) + 114 * (p and 255)) / 1000).toByte()
        }
    }

    /** Las caras de la foto, con el detector que ya trae Android. Si no hay o falla, se graba la foto entera. */
    private fun caras(f: Bitmap): List<Cara> = runCatching {
        val escala = 480f / max(f.width, f.height)
        // El detector pide 565 y ancho par.
        val ancho = (f.width * escala).toInt() and 1.inv()
        val alto = (f.height * escala).toInt()
        val chica = Bitmap.createScaledBitmap(f, ancho, alto, true).copy(Bitmap.Config.RGB_565, false)
        val halladas = arrayOfNulls<FaceDetector.Face>(5)
        val n = FaceDetector(ancho, alto, halladas.size).findFaces(chica, halladas)
        val medio = android.graphics.PointF()
        halladas.take(n).filterNotNull().filter { it.confidence() >= FaceDetector.Face.CONFIDENCE_THRESHOLD }.map {
            it.getMidPoint(medio)
            Cara(medio.x / escala, medio.y / escala, it.eyesDistance() / escala)
        }
    }.getOrDefault(emptyList())
}

/**
 * El grabado de [artista] (o de la pintura del mes si no tiene foto); null mientras se hace. Al girar la rueda pasan
 * muchos artistas en un segundo: solo se busca el del día en que te quedas.
 */
@Composable
internal fun rememberGrabado(artista: String?, dia: LocalDate): ImageBitmap? {
    val context = LocalContext.current
    val clave = artista to (if (artista == null) dia else null)
    val ya = remember(clave) { Grabados.listo(context, artista) }
    val hecho by produceState(clave to ya, clave) {
        value = clave to ya
        if (ya != null) return@produceState
        delay(180)
        value = clave to Grabados.traer(context.applicationContext, artista, dia)
    }
    // El valor de antes sigue un cuadro más: sin esto, el artista nuevo aparece con la cara del anterior.
    return if (hecho.first == clave) hecho.second else ya
}

/** Un grabado pintado de [color], recortado para llenar su lugar. [alto]: qué parte se queda si no cabe (−1 arriba, 1 abajo). */
@Composable
internal fun Grabado(imagen: ImageBitmap?, color: Color, descripcion: String?, modifier: Modifier = Modifier, alto: Float = 0f) {
    val aparece by animateFloatAsState(if (imagen != null) 1f else 0f, tween(if (imagen != null) 320 else 0), label = "grabado")
    if (imagen != null) {
        Image(
            imagen, descripcion, contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, alto),
            colorFilter = ColorFilter.tint(color), modifier = modifier.graphicsLayer { alpha = aparece },
        )
    }
}
