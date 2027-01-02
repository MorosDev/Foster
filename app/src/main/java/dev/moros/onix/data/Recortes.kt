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
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.graphics.scale
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlin.math.exp
import kotlin.math.max

/** Quien sale en la portada, sin su fondo. [mapa] llega solo hasta [LugarDeFigura.pie]; su ancho es el lado de la portada. */
class Recorte(val mapa: Bitmap, val lugar: LugarDeFigura)

/** Lo mismo, completo y del tamaño de su portada: para moverlo encima de ella. [delServidor] = la orilla es la buena, no la del celular. */
class Figura(val entera: Bitmap, val lugar: LugarDeFigura, val delServidor: Boolean = false)

/**
 * Recorta a quien sale en una portada. El celular lo hace siempre y, si hay internet, el servidor ([RecorteDeInternet]) pone una orilla mucho mejor. Se hace
 * una vez por portada y se guarda, porque tarda un par de segundos y ocupa bastante memoria mientras trabaja. La portada se reconoce por cómo se ve, no por la canción: un disco entero comparte el
 * mismo recorte y, si alguien cambia la portada, se hace otro.
 */
object Recortes {
    internal const val LADO_MAX = 800
    private const val FIGURA = 224
    internal const val PERSONA = 256
    internal const val CLASES = 6
    /** Hasta dónde baja el desvanecido de una cabeza cortada, en partes de la portada. */
    private const val DESVANECE = 0.1f
    /** Los que se guardan (cada uno pesa unos 60 KB). */
    private const val GUARDADOS = 300
    /** Lo que se espera al servidor desde que se le pidió. Si llega después, quien lo está enseñando lo cambia ([mejora]). */
    private const val ESPERA_MS = 5_000L
    /** Cuando ya hay uno hecho en el celular y nada más se quiere mejorar. */
    private const val ESPERA_CORTA_MS = 1_200L
    /** Cuando se piden por adelantado y nadie está esperando. */
    private const val SIN_PRISA_MS = 15_000L
    /** Los modelos trabajan de uno en uno (también el de [BrillosDePortada]): dos cargados a la vez no caben en un celular con poca memoria. */
    internal val turno = Mutex()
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
        return listOfNotNull("$con con figura", "$sin sin figura", if (con + sin > 0) "el último en ${tardo / 1000f} s" else null, RecorteDeInternet.resumen(), falla?.let { "falló: $it" }).joinToString(" · ")
    }

    /** Al cambiar qué recorte sirve se cambia el número, para volver a ver también las que se habían dado por perdidas. */
    private fun carpeta(c: Context) = File(c.applicationContext.cacheDir, "recortes-6")
    @Volatile private var limpio = false

    private fun quitarLosDeAntes(c: Context) {
        if (limpio) return
        limpio = true
        listOf("recortes", "recortes-3", "recortes-4", "recortes-5").forEach { File(c.applicationContext.cacheDir, it).deleteRecursively() }
    }

    /** De qué canción es la portada que se está viendo, para pedirle su recorte al servidor; null si le pusiste una tuya, que nunca sale del celular. */
    fun origen(song: Song?): Uri? = song?.uri?.takeUnless(Metadatos::conPortada)

    /** El recorte de [portada] para ponerlo delante de algo, o null si no hay a quién recortar o no quedaría bien. [origen] = [Recortes.origen]. */
    suspend fun de(context: Context, portada: Bitmap, origen: Uri?): Recorte? = withContext(Dispatchers.Default) {
        buscar(context, portada, origen)?.takeIf { it.lugar.delante }?.let { SinTitulo.de(context, portada, it) }?.let(::soloHastaElPie)
    }

    /** Quien sale en [portada], aunque la foto no lo traiga completo: para mover por separado lo de atrás. */
    suspend fun figura(context: Context, portada: Bitmap, origen: Uri?): Figura? = withContext(Dispatchers.Default) { buscar(context, portada, origen) }

    /**
     * Quien sale en [portada] con la orilla del servidor, para pararlo solo donde sea: los del celular a veces salen mordidos y, sin su portada detrás, se nota
     * mucho. null = no lo hay (o no hay internet). Puede tardar: espera a que conteste.
     */
    suspend fun delServidor(context: Context, portada: Bitmap, origen: Uri): Figura? =
        withContext(Dispatchers.Default) {
            buscar(context, portada, origen, delServidor = true)?.takeIf { it.delServidor && it.lugar.delante }?.let { SinTitulo.de(context, portada, it) }
        }

    /** El recorte de [portada] lo hizo solo el celular y falta que conteste el servidor. */
    suspend fun esProvisional(context: Context, portada: Bitmap): Boolean = withContext(Dispatchers.Default) { archivo(context, huella(cuadrada(portada, LADO_MAX)))?.esPendiente == true }

    /**
     * [de] y [figura] no esperan mucho al servidor: si se tarda, dan el del celular ([esProvisional]). Aquí se le sigue esperando sin prisa; true = ya está el
     * definitivo y hay que volver a pedir el recorte. false = esta vez no se pudo.
     */
    suspend fun mejora(context: Context, portada: Bitmap, origen: Uri): Boolean {
        withContext(Dispatchers.Default) { buscar(context, portada, origen, delServidor = true) }
        return withContext(Dispatchers.Default) { archivo(context, huella(cuadrada(portada, LADO_MAX)))?.esPendiente == false }
    }

    /** Lo que ya se sabe de [delServidor] sin pedir ni calcular nada; null = todavía no se sabe. */
    suspend fun yaDelServidor(context: Context, portada: Bitmap): Visto? = withContext(Dispatchers.Default) {
        runCatching {
            val hecho = leer(context, huella(cuadrada(portada, LADO_MAX)))?.takeUnless { it.pendiente || it.sinDato } ?: return@runCatching null
            val figura = hecho.figura?.takeIf { it.delServidor && it.lugar.delante } ?: return@runCatching Visto(null)
            SinTitulo.guardada(context, portada, figura)
        }.getOrNull()
    }

    class Visto(val figura: Figura?)

    private suspend fun buscar(context: Context, portada: Bitmap, origen: Uri?, delServidor: Boolean = false): Figura? =
        runCatching {
            val cuadro = cuadrada(portada, LADO_MAX)
            val clave = huella(cuadro)
            quitarLosDeAntes(context)
            fun puedeMejorar() = origen != null && RecorteDeInternet.puede(context, clave)
            fun Hallado.yaEsta() = !(pendiente || delServidor && sinDato) || !puedeMejorar()
            leer(context, clave)?.takeIf { it.yaEsta() }?.let { return@runCatching it.figura }
            // Se pide antes de esperar turno: así va adelantando mientras aquí trabajan los modelos.
            val desde = SystemClock.elapsedRealtime()
            val pedido = if (origen != null && puedeMejorar()) RecorteDeInternet.pedir(context, origen, clave) else null
            if (delServidor) {
                // Sin él no sirve de nada poner a trabajar a los modelos. Se espera fuera del turno, para no parar a la letra, que tiene prisa.
                if (pedido == null) return@runCatching null
                withTimeoutOrNull(SIN_PRISA_MS) { runCatching { pedido.await() } }
            }
            turno.withLock {
                // Mientras esperaba su turno pudo hacerlo otro (la que suena y la que sigue son del mismo disco).
                val antes = leer(context, clave)
                if (antes?.yaEsta() == true) return@withLock antes.figura
                if (antes == null && fallaron[clave]?.let { SystemClock.elapsedRealtime() - it < OTRA_VEZ_MS } == true) return@withLock null
                val listo = hacer(context, cuadro, pedido, desde, antes, origen != null)
                if (listo == null) { fallaron[clave] = SystemClock.elapsedRealtime(); null } else { if (listo !== antes) guardar(context, clave, listo); listo.figura }
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; falla = "${it.javaClass.simpleName}: ${it.message?.take(160)}" }.getOrNull()

    /** El recorte de [portada] si ya se había hecho; no pone a trabajar a los modelos. */
    suspend fun guardado(context: Context, portada: Bitmap): Recorte? = withContext(Dispatchers.Default) {
        runCatching {
            leer(context, huella(cuadrada(portada, LADO_MAX)))?.figura?.takeIf { it.lugar.delante }?.let { SinTitulo.guardada(context, portada, it) }?.figura?.let(::soloHastaElPie)
        }.getOrNull()
    }

    /**
     * [figura] null = ya se vio que no hay. [pendiente] = lo hizo solo el celular y falta ver si el servidor lo mejora. [sinDato] = se guardó antes de que se anotara
     * de quién es la orilla.
     */
    private class Hallado(val figura: Figura?, val pendiente: Boolean, val sinDato: Boolean = false)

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

    /** [antes] = el que hizo solo el celular: los modelos ya no trabajan otra vez hasta que el servidor conteste. */
    private suspend fun hacer(context: Context, cuadro: Bitmap, pedido: Deferred<ByteArray?>?, pidio: Long, antes: Hallado?, conOrigen: Boolean): Hallado? {
        val desde = SystemClock.elapsedRealtime()
        var mejor = if (antes == null) null else pedido?.let { RecorteDeInternet.esperar(it, cuadro, ESPERA_CORTA_MS) } ?: return antes
        val vio = mirar(context, cuadro)
        val delCelular = vio?.let { (figura, persona) -> armar(cuadro, figura, persona) }
        if (mejor == null && pedido != null) mejor = RecorteDeInternet.esperar(pedido, cuadro, (pidio + ESPERA_MS - SystemClock.elapsedRealtime()).coerceAtLeast(ESPERA_CORTA_MS))
        if (vio == null && mejor == null) return null
        val figura = if (mejor == null) delCelular else conLaDeInternet(cuadro, mejor, vio?.second, delCelular)
        tardo = SystemClock.elapsedRealtime() - desde
        van.incrementAndGet(if (figura != null) 0 else 1)
        return Hallado(figura, pendiente = conOrigen && (mejor == null || vio == null))
    }

    /** La silueta del servidor ([nube]) con lo que el celular sabe de la foto. Sin [persona] (no hubo memoria para los modelos) se toma como viene. */
    internal fun conLaDeInternet(cuadro: Bitmap, nube: Bitmap, persona: FloatArray?, delCelular: Figura?): Figura? {
        val n = MascaraDeRecorte.LADO
        val grande = nube.width
        val px = IntArray(grande * grande).also { nube.getPixels(it, 0, grande, 0, 0, grande, grande) }
        val silueta = SiluetaDeInternet.achicar(FloatArray(px.size) { (px[it] ushr 24) / 255f }, grande, n)
        val gente = persona?.let { MascaraDeRecorte.estirar(it, kotlin.math.sqrt(it.size.toFloat()).toInt(), n) } ?: silueta
        val junta = SiluetaDeInternet.juntar(silueta, gente, delCelular?.lugar) ?: return delCelular
        // Los colores son siempre los de la portada que ya se tiene; del servidor solo se usa la silueta.
        val lado = cuadro.width
        val suya = if (grande == lado) nube else nube.scale(lado, lado)
        val sale = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val fila = IntArray(lado)
        val alfa = IntArray(lado)
        val paso = n.toFloat() / lado
        val queda = junta.queda
        for (y in 0 until lado) {
            cuadro.getPixels(fila, 0, lado, 0, y, lado, 1)
            suya.getPixels(alfa, 0, lado, 0, y, lado, 1)
            val fy = ((y + 0.5f) * paso - 0.5f).coerceIn(0f, n - 1f)
            val y0 = fy.toInt()
            val y1 = minOf(y0 + 1, n - 1)
            val ky = fy - y0
            for (x in 0 until lado) {
                val a = alfa[x] ushr 24
                if (a == 0) { fila[x] = 0; continue }
                val fx = ((x + 0.5f) * paso - 0.5f).coerceIn(0f, n - 1f)
                val x0 = fx.toInt()
                val x1 = minOf(x0 + 1, n - 1)
                val kx = fx - x0
                val k = (queda[y0 * n + x0] * (1 - kx) + queda[y0 * n + x1] * kx) * (1 - ky) + (queda[y1 * n + x0] * (1 - kx) + queda[y1 * n + x1] * kx) * ky
                fila[x] = ((a * k + 0.5f).toInt() shl 24) or (fila[x] and 0xFFFFFF)
            }
            sale.setPixels(fila, 0, lado, 0, y, lado, 1)
        }
        return Figura(sale, junta.lugar, delServidor = true)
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

    internal fun sinMemoria(context: Context) =
        ActivityManager.MemoryInfo().also { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }.lowMemory

    /** Uno a la vez y cerrándolos: cargados se quedan con más de 100 MB. */
    private fun mirar(context: Context, cuadro: Bitmap): Pair<FloatArray, FloatArray>? {
        if (sinMemoria(context)) { falla = "sin memoria"; return null }
        return try {
            val figura = correr(context, "recorte/figura.tflite", entradaFigura(cuadro), FIGURA * FIGURA)
            val menos = figura.min()
            val mas = figura.max()
            for (i in figura.indices) figura[i] = (figura[i] - menos) / (mas - menos + 1e-6f)
            val clases = clasesDePersona(context, cuadro)
            figura to FloatArray(PERSONA * PERSONA) { i -> 1f - clases[i * CLASES] }
        } catch (x: Throwable) {
            // Sin memoria, o un celular donde el motor no arranca: la portada sale completa.
            falla = "${x.javaClass.simpleName}: ${x.message?.lineSequence()?.first()?.take(160)}"
            null
        }
    }

    /** Qué tan seguro está el modelo de personas de cada una de sus clases, punto por punto: fondo, pelo, piel, cara, ropa y accesorios. */
    internal fun clasesDePersona(context: Context, cuadro: Bitmap): FloatArray {
        val z = correr(context, "recorte/persona.tflite", entradaPersona(cuadro), PERSONA * PERSONA * CLASES)
        for (desde in z.indices step CLASES) {
            var tope = z[desde]
            for (k in 1 until CLASES) tope = max(tope, z[desde + k])
            var suma = 0f
            for (k in 0 until CLASES) { z[desde + k] = exp(z[desde + k] - tope); suma += z[desde + k] }
            for (k in 0 until CLASES) z[desde + k] /= suma
        }
        return z
    }

    private fun entradaFigura(cuadro: Bitmap): ByteBuffer {
        val px = puntos(cuadro, FIGURA)
        var tope = 1
        for (p in px) tope = max(tope, max((p shr 16) and 0xFF, max((p shr 8) and 0xFF, p and 0xFF)))
        return entrada(px) { p, c -> (((p shr (16 - 8 * c)) and 0xFF).toFloat() / tope - MEDIAS[c]) / DESVIOS[c] }
    }

    private fun entradaPersona(cuadro: Bitmap) = entrada(puntos(cuadro, PERSONA)) { p, c -> ((p shr (16 - 8 * c)) and 0xFF) / 255f }

    private fun puntos(cuadro: Bitmap, lado: Int) = IntArray(lado * lado).also { cuadro.scale(lado, lado).getPixels(it, 0, lado, 0, 0, lado, lado) }

    /** Tres números por punto; [pone] saca cada uno del color. */
    internal inline fun entrada(px: IntArray, pone: (Int, Int) -> Float): ByteBuffer {
        val b = ByteBuffer.allocateDirect(px.size * 12).order(ByteOrder.nativeOrder())
        for (p in px) for (c in 0..2) b.putFloat(pone(p, c))
        b.rewind()
        return b
    }

    internal fun correr(context: Context, archivo: String, entra: ByteBuffer, cuantos: Int): FloatArray {
        val sale = ByteBuffer.allocateDirect(cuantos * 4).order(ByteOrder.nativeOrder())
        conModelo(context, archivo) { it.run(entra, sale) }
        sale.rewind()
        return FloatArray(cuantos).also { sale.asFloatBuffer().get(it) }
    }

    /** Abre un modelo, lo presta y lo cierra. */
    internal inline fun <T> conModelo(context: Context, archivo: String, hace: (Interpreter) -> T): T {
        val bytes = context.assets.open(archivo).use { it.readBytes() }
        val modelo = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        // Dos núcleos: con todos se siente en la pantalla y en la música.
        return Interpreter(modelo, Interpreter.Options().setNumThreads(2)).use(hace)
    }

    internal val MEDIAS = floatArrayOf(0.485f, 0.456f, 0.406f)
    internal val DESVIOS = floatArrayOf(0.229f, 0.224f, 0.225f)

    // ── Guardados ──

    /** La parte de en medio, cuadrada, que se pueda leer punto por punto (una de las de la tarjeta gráfica no se deja). */
    fun cuadrada(b: Bitmap, tope: Int): Bitmap {
        val suave = if (b.config != Bitmap.Config.ARGB_8888) b.copy(Bitmap.Config.ARGB_8888, false) else b
        val lado = minOf(suave.width, suave.height)
        val corte = if (suave.width == suave.height) suave else Bitmap.createBitmap(suave, (suave.width - lado) / 2, (suave.height - lado) / 2, lado, lado)
        return if (lado > tope) corte.scale(tope, tope) else corte
    }

    /** Un número que sale de cómo se ve la portada: la misma da el mismo aunque venga de otra canción. */
    internal fun huella(cuadro: Bitmap): String {
        val px = puntos(cuadro, 16)
        var h = -3750763034362895579L
        for (p in px) for (c in 0..2) h = (h xor (((p shr (16 - 8 * c)) and 0xF0).toLong())) * 1099511628211L
        return java.lang.Long.toHexString(h)
    }

    private fun archivo(context: Context, clave: String): File? = carpeta(context).listFiles { x -> x.name.startsWith("$clave-") }?.minByOrNull { it.esPendiente }
    private val File.esPendiente: Boolean get() = nameWithoutExtension.endsWith(PENDIENTE)

    private fun leer(context: Context, clave: String): Hallado? {
        val f = archivo(context, clave) ?: return null
        f.setLastModified(System.currentTimeMillis())
        val pendiente = f.esPendiente
        val partes = partes(f)
        if (partes.size < 3) return Hallado(null, pendiente)
        return Hallado(figuraDe(f, partes) ?: return null, pendiente, sinDato = partes.size < 7)
    }

    /** Dónde está la figura va en el nombre de su archivo: así no hace falta otro. */
    internal fun enNumeros(f: Figura) =
        listOf(f.lugar.alto, f.lugar.centro, f.lugar.pie, f.lugar.ancho, if (f.lugar.cortada) 1f else 0f, if (f.lugar.delante) 1f else 0f, if (f.delServidor) 1f else 0f).joinToString("-") { (it * 1000).toInt().toString() }

    internal fun partes(f: File) = f.nameWithoutExtension.split('-').drop(1).mapNotNull { it.toIntOrNull()?.div(1000f) }

    internal fun figuraDe(f: File, p: List<Float>): Figura? {
        val mapa = BitmapFactory.decodeFile(f.path) ?: return null
        return Figura(mapa, LugarDeFigura(p[0], p[1], p[2], p.getOrElse(3) { 0f }, p.getOrElse(4) { 0f } > 0f, p.getOrElse(5) { 0f } > 0f), p.getOrElse(6) { 0f } > 0f)
    }

    /** Completo o nada: si la app se cierra a la mitad, no queda una imagen a medias con el nombre bueno. */
    internal fun escribir(b: Bitmap, donde: File) {
        val a = File(donde.parentFile, donde.name.substringBefore('-') + ".tmp")
        @Suppress("DEPRECATION")
        val formato = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        a.outputStream().use { b.compress(formato, 90, it) }
        a.renameTo(donde)
    }

    private const val PENDIENTE = "-p"

    private fun guardar(context: Context, clave: String, h: Hallado) {
        runCatching {
            val d = carpeta(context).apply { mkdirs() }
            val r = h.figura
            val fin = if (h.pendiente) PENDIENTE else ""
            val viejos = d.listFiles { x -> x.name.startsWith("$clave-") }.orEmpty()
            val nuevo = if (r == null) File(d, "$clave-no$fin").apply { createNewFile() } else {
                File(d, "$clave-${enNumeros(r)}$fin.webp").also { escribir(r.entera, it) }
            }
            viejos.forEach { if (it != nuevo) it.delete() }
            d.listFiles()?.sortedByDescending { it.lastModified() }?.drop(GUARDADOS)?.forEach { it.delete() }
        }
    }
}
