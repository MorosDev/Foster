package dev.moros.onix.data

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlin.math.exp
import kotlin.math.max

/** Quien sale en la portada, sin su fondo. [mapa] llega solo hasta [LugarDeFigura.pie]; su ancho es el lado de la portada. */
class Recorte(val mapa: Bitmap, val lugar: LugarDeFigura)

/** Lo mismo, completo y del tamaño de su portada: para moverlo encima de ella. */
class Figura(val entera: Bitmap, val lugar: LugarDeFigura)

/**
 * Recorta a quien sale en una portada, en el celular: nada se manda a ningún lado. Se hace una vez por portada y se guarda, porque tarda un par de
 * segundos y ocupa bastante memoria mientras trabaja. La portada se reconoce por cómo se ve, no por la canción: un disco entero comparte el
 * mismo recorte y, si alguien cambia la portada, se hace otro.
 */
object Recortes {
    private const val LADO_MAX = 800
    private const val FIGURA = 224
    private const val PERSONA = 256
    private const val CLASES = 6
    /** Hasta dónde baja el desvanecido de una cabeza cortada, en partes de la portada. */
    private const val DESVANECE = 0.1f
    /** Los que se guardan (cada uno pesa unos 60 KB). */
    private const val GUARDADOS = 120
    private val turno = Mutex()
    /** Las que no se pudieron y cuándo: no se vuelve a intentar en cada verso, pero sí al rato (casi siempre es que en ese momento no había memoria). */
    private val fallaron = HashMap<String, Long>()
    private const val OTRA_VEZ_MS = 60_000L

    // Para el diagnóstico: el motor solo corre en un celular y, si falla, la portada sale completa sin que nadie se entere.
    private val van = AtomicIntegerArray(2)
    @Volatile private var tardo = 0L
    @Volatile private var falla: String? = null

    /** Qué ha pasado con los recortes desde que se abrió la app, o null si no se ha pedido ninguno. */
    fun resumen(): String? {
        val (con, sin) = van.get(0) to van.get(1)
        if (con + sin == 0 && falla == null) return null
        return listOfNotNull("$con con figura", "$sin sin figura", if (con + sin > 0) "el último en ${tardo / 1000f} s" else null, falla?.let { "falló: $it" }).joinToString(" · ")
    }

    /** Al cambiar qué recorte sirve se cambia el número, para volver a ver también las que se habían dado por perdidas. */
    private fun carpeta(c: Context) = File(c.applicationContext.cacheDir, "recortes-5")
    @Volatile private var limpio = false

    private fun quitarLosDeAntes(c: Context) {
        if (limpio) return
        limpio = true
        listOf("recortes", "recortes-3", "recortes-4").forEach { File(c.applicationContext.cacheDir, it).deleteRecursively() }
    }

    /** El recorte de [portada] para ponerlo delante de algo, o null si no hay a quién recortar o no quedaría bien. */
    suspend fun de(context: Context, portada: Bitmap): Recorte? = withContext(Dispatchers.Default) { buscar(context, portada)?.takeIf { it.lugar.delante }?.let(::soloHastaElPie) }

    /** Quien sale en [portada], aunque la foto no lo traiga completo: para mover por separado lo de atrás. */
    suspend fun figura(context: Context, portada: Bitmap): Figura? = withContext(Dispatchers.Default) { buscar(context, portada) }

    private suspend fun buscar(context: Context, portada: Bitmap): Figura? =
        runCatching {
            val cuadro = cuadrada(portada, LADO_MAX)
            val clave = huella(cuadro)
            quitarLosDeAntes(context)
            leer(context, clave)?.let { return@runCatching it.figura }
            turno.withLock {
                // Mientras esperaba su turno pudo hacerlo otro (la que suena y la que sigue son del mismo disco).
                leer(context, clave)?.let { return@withLock it.figura }
                if (fallaron[clave]?.let { SystemClock.elapsedRealtime() - it < OTRA_VEZ_MS } == true) return@withLock null
                val listo = hacer(context, cuadro)
                if (listo == null) { fallaron[clave] = SystemClock.elapsedRealtime(); null } else { guardar(context, clave, listo.figura); listo.figura }
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; falla = "${it.javaClass.simpleName}: ${it.message?.take(160)}" }.getOrNull()

    /** El recorte de [portada] si ya se había hecho; no pone a trabajar a los modelos. */
    suspend fun guardado(context: Context, portada: Bitmap): Recorte? = withContext(Dispatchers.Default) {
        runCatching { leer(context, huella(cuadrada(portada, LADO_MAX)))?.figura?.takeIf { it.lugar.delante }?.let(::soloHastaElPie) }.getOrNull()
    }

    /** [figura] null = ya se vio que no hay. */
    private class Hallado(val figura: Figura?)

    /** Lo que sirve delante de unas letras: hasta donde llega el cuerpo y, si la foto le corta la cabeza, desvaneciéndose arriba. */
    internal fun soloHastaElPie(f: Figura): Recorte {
        val lado = f.entera.width
        val mapa = Bitmap.createBitmap(f.entera, 0, 0, lado, (lado * f.lugar.pie).toInt().coerceIn(1, lado))
        if (!f.lugar.cortada) return Recorte(mapa, f.lugar)
        val suave = if (mapa.isMutable && mapa !== f.entera) mapa else mapa.copy(Bitmap.Config.ARGB_8888, true)
        val pasos = 8
        val velo = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, lado * DESVANECE, IntArray(pasos + 1) { (MascaraDeRecorte.decide(it.toFloat() / pasos, 0f, 1f) * 255f).toInt() shl 24 }, null, Shader.TileMode.CLAMP,
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        Canvas(suave).drawPaint(velo)
        return Recorte(suave, f.lugar)
    }

    private fun hacer(context: Context, cuadro: Bitmap): Hallado? {
        val desde = SystemClock.elapsedRealtime()
        val (figura, persona) = mirar(context, cuadro) ?: return null
        val listo = Hallado(armar(cuadro, figura, persona))
        tardo = SystemClock.elapsedRealtime() - desde
        van.incrementAndGet(if (listo.figura != null) 0 else 1)
        return listo
    }

    /** De lo que vieron los modelos ([figura] y [persona], cuadros de cualquier lado) al recorte. */
    internal fun armar(cuadro: Bitmap, figura: FloatArray, persona: FloatArray): Figura? {
        val n = MascaraDeRecorte.LADO
        fun aN(m: FloatArray) = MascaraDeRecorte.estirar(m, kotlin.math.sqrt(m.size.toFloat()).toInt(), n)
        val px = IntArray(n * n)
        cuadro.scale(n, n).getPixels(px, 0, n, 0, 0, n, n)
        fun canal(corre: Int) = FloatArray(n * n) { ((px[it] shr corre) and 0xFF) / 255f }
        val (r, g, b) = Triple(canal(16), canal(8), canal(0))
        val (f, p) = LimpiezaDeRecorte.limpiar(r, g, b, aN(figura), aN(persona))
        fun con(figura: FloatArray, todas: Boolean): Figura? {
            val a = MascaraDeRecorte.seguirBordes(r, g, b, MascaraDeRecorte.juntar(figura, p))
            val chica = FloatArray(n * n) { MascaraDeRecorte.limpia(a, it, r[it], g[it], b[it]) }
            val si = MascaraDeRecorte.pedazos(chica)
            for (i in chica.indices) if (!si[i]) chica[i] = 0f
            val acuerdo = MascaraDeRecorte.acuerdo(figura, p)
            val lugar = MascaraDeRecorte.lugar(chica, acuerdo = acuerdo, gente = p.average() > 0.05 && acuerdo > 0.1f, todas = todas) ?: return null
            return Figura(pintar(cuadro, a, si, n), lugar)
        }
        val completa = con(f, todas = false)
        if (completa?.lugar?.delante == true) return completa
        // Así no sirve. Muchas veces es porque el título está pegado a la cabeza: se quita lo que no es gente y se revisa a cada quien.
        val solo = MascaraDeRecorte.soloPersonas(f, p)
        val gente = if (MascaraDeRecorte.acuerdo(solo, p) < 0.8f) null else con(solo, todas = true)
        return gente ?: completa
    }

    /** La foto a su tamaño con la máscara puesta. Las cuentas del borde se estiran, no la máscara: así el pelo sale con los puntos de la foto. */
    private fun pintar(cuadro: Bitmap, a: Array<FloatArray>, si: BooleanArray, n: Int): Bitmap {
        val lado = cuadro.width
        val fila = IntArray(lado)
        val sale = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val paso = n.toFloat() / lado
        val cuenta = FloatArray(4)
        for (y in 0 until lado) {
            cuadro.getPixels(fila, 0, lado, 0, y, lado, 1)
            val fy = ((y + 0.5f) * paso - 0.5f).coerceIn(0f, n - 1f)
            val y0 = fy.toInt()
            val y1 = minOf(y0 + 1, n - 1)
            val ky = fy - y0
            for (x in 0 until lado) {
                val fx = ((x + 0.5f) * paso - 0.5f).coerceIn(0f, n - 1f)
                val x0 = fx.toInt()
                if (!si[(fy + 0.5f).toInt().coerceAtMost(n - 1) * n + (fx + 0.5f).toInt().coerceAtMost(n - 1)]) { fila[x] = 0; continue }
                val x1 = minOf(x0 + 1, n - 1)
                val kx = fx - x0
                for (k in 0..3) {
                    val c = a[k]
                    cuenta[k] = (c[y0 * n + x0] * (1 - kx) + c[y0 * n + x1] * kx) * (1 - ky) + (c[y1 * n + x0] * (1 - kx) + c[y1 * n + x1] * kx) * ky
                }
                val p = fila[x]
                val v = cuenta[0] * ((p shr 16) and 0xFF) / 255f + cuenta[1] * ((p shr 8) and 0xFF) / 255f + cuenta[2] * (p and 0xFF) / 255f + cuenta[3]
                fila[x] = ((MascaraDeRecorte.decide(v, 0.08f, 0.92f) * 255f + 0.5f).toInt() shl 24) or (p and 0xFFFFFF)
            }
            sale.setPixels(fila, 0, lado, 0, y, lado, 1)
        }
        return sale
    }

    // ── Los modelos ──

    /** Uno a la vez y cerrándolos: cargados se quedan con más de 100 MB. */
    private fun mirar(context: Context, cuadro: Bitmap): Pair<FloatArray, FloatArray>? {
        val memoria = ActivityManager.MemoryInfo().also { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
        if (memoria.lowMemory) { falla = "sin memoria"; return null }
        return try {
            val figura = correr(context, "recorte/figura.tflite", entradaFigura(cuadro), FIGURA * FIGURA)
            val menos = figura.min()
            val mas = figura.max()
            for (i in figura.indices) figura[i] = (figura[i] - menos) / (mas - menos + 1e-6f)
            val clases = correr(context, "recorte/persona.tflite", entradaPersona(cuadro), PERSONA * PERSONA * CLASES)
            figura to FloatArray(PERSONA * PERSONA) { i -> 1f - fondoDe(clases, i * CLASES) }
        } catch (x: Throwable) {
            // Sin memoria, o un celular donde el motor no arranca: la portada sale completa.
            falla = "${x.javaClass.simpleName}: ${x.message?.lineSequence()?.first()?.take(160)}"
            null
        }
    }

    /** Qué tan seguro está de que ese punto es fondo (la primera de sus clases). */
    private fun fondoDe(z: FloatArray, desde: Int): Float {
        var tope = z[desde]
        for (k in 1 until CLASES) tope = max(tope, z[desde + k])
        var suma = 0f
        for (k in 0 until CLASES) suma += exp(z[desde + k] - tope)
        return exp(z[desde] - tope) / suma
    }

    private fun entradaFigura(cuadro: Bitmap): ByteBuffer {
        val px = puntos(cuadro, FIGURA)
        var tope = 1
        for (p in px) tope = max(tope, max((p shr 16) and 0xFF, max((p shr 8) and 0xFF, p and 0xFF)))
        return entrada(px) { v, c -> (v / tope - MEDIAS[c]) / DESVIOS[c] }
    }

    private fun entradaPersona(cuadro: Bitmap) = entrada(puntos(cuadro, PERSONA)) { v, _ -> v / 255f }

    private fun puntos(cuadro: Bitmap, lado: Int) = IntArray(lado * lado).also { cuadro.scale(lado, lado).getPixels(it, 0, lado, 0, 0, lado, lado) }

    private inline fun entrada(px: IntArray, pone: (Float, Int) -> Float): ByteBuffer {
        val b = ByteBuffer.allocateDirect(px.size * 12).order(ByteOrder.nativeOrder())
        for (p in px) for (c in 0..2) b.putFloat(pone(((p shr (16 - 8 * c)) and 0xFF).toFloat(), c))
        b.rewind()
        return b
    }

    private fun correr(context: Context, archivo: String, entra: ByteBuffer, cuantos: Int): FloatArray {
        val bytes = context.assets.open(archivo).use { it.readBytes() }
        val modelo = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        val sale = ByteBuffer.allocateDirect(cuantos * 4).order(ByteOrder.nativeOrder())
        // Dos núcleos: con todos se siente en la pantalla y en la música.
        Interpreter(modelo, Interpreter.Options().setNumThreads(2)).use { it.run(entra, sale) }
        sale.rewind()
        return FloatArray(cuantos).also { sale.asFloatBuffer().get(it) }
    }

    private val MEDIAS = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val DESVIOS = floatArrayOf(0.229f, 0.224f, 0.225f)

    // ── Guardados ──

    /** La parte de en medio, cuadrada, que se pueda leer punto por punto (una de las de la tarjeta gráfica no se deja). */
    fun cuadrada(b: Bitmap, tope: Int): Bitmap {
        val suave = if (b.config != Bitmap.Config.ARGB_8888) b.copy(Bitmap.Config.ARGB_8888, false) else b
        val lado = minOf(suave.width, suave.height)
        val corte = if (suave.width == suave.height) suave else Bitmap.createBitmap(suave, (suave.width - lado) / 2, (suave.height - lado) / 2, lado, lado)
        return if (lado > tope) corte.scale(tope, tope) else corte
    }

    /** Un número que sale de cómo se ve la portada: la misma da el mismo aunque venga de otra canción. */
    private fun huella(cuadro: Bitmap): String {
        val px = puntos(cuadro, 16)
        var h = -3750763034362895579L
        for (p in px) for (c in 0..2) h = (h xor (((p shr (16 - 8 * c)) and 0xF0).toLong())) * 1099511628211L
        return java.lang.Long.toHexString(h)
    }

    private fun leer(context: Context, clave: String): Hallado? {
        val f = carpeta(context).listFiles { x -> x.name.startsWith("$clave-") }?.firstOrNull() ?: return null
        f.setLastModified(System.currentTimeMillis())
        val partes = f.nameWithoutExtension.split('-').drop(1).mapNotNull { it.toIntOrNull()?.div(1000f) }
        if (partes.size < 3) return Hallado(null)
        val mapa = BitmapFactory.decodeFile(f.path) ?: return null
        return Hallado(Figura(mapa, LugarDeFigura(partes[0], partes[1], partes[2], partes.getOrElse(3) { 0f }, partes.getOrElse(4) { 0f } > 0f, partes.getOrElse(5) { 0f } > 0f)))
    }

    private fun guardar(context: Context, clave: String, r: Figura?) {
        runCatching {
            val d = carpeta(context).apply { mkdirs() }
            if (r == null) File(d, "$clave-no").createNewFile() else {
                val nombre = listOf(r.lugar.alto, r.lugar.centro, r.lugar.pie, r.lugar.ancho, if (r.lugar.cortada) 1f else 0f, if (r.lugar.delante) 1f else 0f).joinToString("-") { (it * 1000).toInt().toString() }
                val a = File(d, "$clave.tmp")
                @Suppress("DEPRECATION")
                val formato = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                a.outputStream().use { r.entera.compress(formato, 90, it) }
                a.renameTo(File(d, "$clave-$nombre.webp"))
            }
            d.listFiles()?.sortedByDescending { it.lastModified() }?.drop(GUARDADOS)?.forEach { it.delete() }
        }
    }
}
