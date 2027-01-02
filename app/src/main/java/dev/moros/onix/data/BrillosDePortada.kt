package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Lo que brilla en una portada, como lo lee el programa que la dibuja. */
class Brillos(
    /** Rojo = qué es letra; verde = en qué momento le toca; azul = lo que refleja: de la mitad para abajo, lo que ya brilla solo; de la mitad para arriba, unos lentes. */
    val mapa: Bitmap,
    /**
     * Tres cuadros, uno junto al otro: el resplandor de las letras, con su color; qué tanto se mueve cada punto con ellas (rojo) y en qué momento les toca (verde), con los
     * lentes en azul; y el resplandor de lo que refleja.
     */
    val halo: Bitmap,
    val luces: List<Luz>,
    /** El color de cada una de las [luces]. */
    val colores: List<Int>,
    /** Los de los lentes, para saber por dónde cruza el destello de cada uno. */
    val cristales: List<Lente>,
    val hayLetras: Boolean,
    val hayReflejos: Boolean,
) {
    fun hay(cual: Brillo) = when (cual) {
        Brillo.LETRAS -> hayLetras
        Brillo.LENTES -> cristales.isNotEmpty()
        Brillo.LUCES -> luces.isNotEmpty()
        Brillo.REFLEJOS -> hayReflejos
    }
    val hayAlgo: Boolean get() = Brillo.entries.any(::hay)
}

/** Busca los [Brillos] de una portada con dos modelos chicos, uno de letras y otro de caras, y el de personas del recorte. Una vez por portada, solo en el celular, y se guarda. */
object BrillosDePortada {
    private const val LETRAS = 448
    internal const val HALO = 120
    private const val LENTES = 128
    private const val EN_MEMORIA = 2
    private const val GUARDADOS = 120
    /** De cerca, el modelo no reconoce los títulos enormes: por eso ve también estas dos copias más chicas, juntas en un mismo cuadro (lado y lugar). */
    private val COPIAS = listOf(Triple(256, 0, 0), Triple(160, 272, 272))
    /** Más seguro en las chicas: ahí confunde cualquier silueta con una letra. */
    private const val SEGURO = 0.9f
    private const val SEGURO_CHICA = 0.93f
    private val ultimos = LinkedHashMap<Bitmap, Brillos>()

    /** Los de la portada. Si no se pudo (sin memoria, un celular donde el motor no arranca), unos sin nada: la luz pasa por toda ella. */
    suspend fun de(context: Context, portada: Bitmap): Brillos {
        synchronized(ultimos) { ultimos[portada] }?.let { return it }
        return withContext(Dispatchers.Default) {
            runCatching {
                val cuadro = Recortes.cuadrada(portada, 800)
                val clave = Recortes.huella(cuadro)
                val b = leer(context, clave, cuadro) ?: Recortes.turno.withLock { leer(context, clave, cuadro) ?: hacer(context, cuadro).also { guardar(context, clave, it) } }
                synchronized(ultimos) { ultimos[portada] = b; while (ultimos.size > EN_MEMORIA) ultimos.remove(ultimos.keys.first()) }
                b
            }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; armar(IntArray(CuentasDeBrillos.LADO * CuentasDeBrillos.LADO), puntos(portada), emptyList(), emptyList()) }
        }
    }

    private fun hacer(context: Context, cuadro: Bitmap): Brillos {
        val (completa, chicas) = verLetras(context, cuadro)
        val clases = Recortes.clasesDePersona(context, cuadro)
        return deLoVisto(cuadro, completa, chicas, clases, runCatching { caras(context, cuadro, clases) }.getOrElse { emptyList() })
    }

    /** Lo que ve el modelo de letras en la portada completa y en sus copias más chicas. Va dentro de [Recortes.turno]. */
    private fun verLetras(context: Context, cuadro: Bitmap): Pair<FloatArray, FloatArray> {
        val juntas = Bitmap.createBitmap(LETRAS, LETRAS, Bitmap.Config.ARGB_8888).also { o ->
            val c = Canvas(o)
            c.drawColor(0xFF7C7468.toInt())
            for ((lado, x, y) in COPIAS) c.drawBitmap(cuadro.scale(lado, lado), x.toFloat(), y.toFloat(), null)
        }
        return correrLetras(context, cuadro.scale(LETRAS, LETRAS)) to correrLetras(context, juntas)
    }

    private fun vistas(completa: FloatArray, chicas: FloatArray) = listOf(CuentasDeBrillos.Vista(LETRAS, completa, SEGURO)) + COPIAS.map { (lado, x, y) ->
        CuentasDeBrillos.Vista(lado, FloatArray(lado * lado) { chicas[(y + it / lado) * LETRAS + x + it % lado] }, SEGURO_CHICA)
    }

    internal fun vistas(context: Context, cuadro: Bitmap) = verLetras(context, cuadro).let { (completa, chicas) -> vistas(completa, chicas) }

    // ── Caras ──

    private const val CARA = 192
    private const val MARCAS = 468
    /** Desde cuánto se le cree al modelo que ahí hay una cara. */
    private const val ES_CARA = 0.5f

    /** Las caras de la portada, cada una vista de cerca: en la portada completa unos lentes delgados no se alcanzan a distinguir. */
    private fun caras(context: Context, cuadro: Bitmap, clases: FloatArray): List<Cara> {
        val m = Recortes.PERSONA
        val donde = CuentasDeCaras.donde(FloatArray(m * m) { clases[it * Recortes.CLASES + 3] }, m)
        if (donde.isEmpty()) return emptyList()
        val marcas = Recortes.conModelo(context, "recorte/caras.tflite") { modelo ->
            donde.mapNotNull { d ->
                val una = marcar(modelo, cuadro, d)
                if (una.second < ES_CARA * 0.6f) return@mapNotNull null
                val otra = marcar(modelo, cuadro, una.first.derecha())
                val (puntos, seguro) = if (otra.second >= una.second * 0.8f) otra else una
                puntos.takeIf { seguro > ES_CARA && it.seVe }
            }
        }
        return marcas.map { x ->
            val cerca = x.paraLentes()
            val c = Recortes.clasesDePersona(context, deCerca(cuadro, cerca, m))
            Cara(x, cerca, FloatArray(m * m) { c[it * Recortes.CLASES + 5] }, m)
        }
    }

    private fun marcar(modelo: org.tensorflow.lite.Interpreter, cuadro: Bitmap, donde: Cerca): Pair<Marcas, Float> {
        val px = IntArray(CARA * CARA).also { deCerca(cuadro, donde, CARA).getPixels(it, 0, CARA, 0, 0, CARA, CARA) }
        fun lugar(n: Int) = java.nio.ByteBuffer.allocateDirect(n * 4).order(java.nio.ByteOrder.nativeOrder())
        val puntos = lugar(MARCAS * 3)
        val seguro = lugar(1)
        modelo.runForMultipleInputsOutputs(arrayOf(Recortes.entrada(px) { p, c -> ((p shr (16 - 8 * c)) and 0xFF) / 255f }), mapOf(0 to puntos, 1 to seguro))
        puntos.rewind(); seguro.rewind()
        val p = FloatArray(MARCAS * 3).also { puntos.asFloatBuffer().get(it) }
        return Marcas(FloatArray(MARCAS * 2) { i ->
            val u = p[i / 2 * 3] / CARA; val v = p[i / 2 * 3 + 1] / CARA
            if (i % 2 == 0) donde.enPortadaX(u, v) else donde.enPortadaY(u, v)
        }) to seguro.float
    }

    /** Un pedazo de la portada, derecho y a [lado] puntos. Lo que se sale de ella queda negro. */
    private fun deCerca(cuadro: Bitmap, d: Cerca, lado: Int): Bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888).also { o ->
        val k = lado / (d.lado * cuadro.width)
        val lugar = Matrix().apply { setTranslate(-d.x * cuadro.width, -d.y * cuadro.height); postRotate(-Math.toDegrees(d.giro.toDouble()).toFloat()); postScale(k, k); postTranslate(lado / 2f, lado / 2f) }
        Canvas(o).apply { drawColor(0xFF000000.toInt()); drawBitmap(cuadro, lugar, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
    }

    // ── De lo visto a lo que se dibuja ──

    /** [completa] y [chicas] = lo que vio el modelo de letras en la portada y en sus copias; [clases] = lo del de personas, seis por punto. */
    internal fun deLoVisto(cuadro: Bitmap, completa: FloatArray, chicas: FloatArray, clases: FloatArray, caras: List<Cara> = emptyList()): Brillos {
        val n = CuentasDeBrillos.LADO
        val px = puntos(cuadro)
        fun canal(corre: Int) = FloatArray(n * n) { ((px[it] shr corre) and 0xFF) / 255f }
        val m = Recortes.PERSONA
        val de = Recortes.CLASES
        // 1 pelo, 2 piel, 3 cara, 4 ropa, 5 accesorios. Lo de los accesorios sí puede destellar: un arete, una guitarra.
        val q = CuentasDeBrillos.buscar(
            canal(16), canal(8), canal(0), vistas(completa, chicas), FloatArray(m * m) { clases[it * de + 5] }, FloatArray(m * m) { clases[it * de + 3] },
            FloatArray(m * m) { clases[it * de + 1] + clases[it * de + 2] + clases[it * de + 3] + clases[it * de + 4] }, m, caras,
        )
        fun b(x: Float) = (x * 255f + 0.5f).toInt().coerceIn(0, 255)
        fun refleja(i: Int) = if (q.lentes[i] > 0f) LENTES + (q.lentes[i] * (255 - LENTES)).toInt() else (q.reflejos[i] * (LENTES - 1)).toInt()
        return armar(IntArray(n * n) { (b(q.letras[it]) shl 16) or (b(q.orden[it]) shl 8) or refleja(it) }, px, q.luces, q.cristales)
    }

    private fun puntos(cuadro: Bitmap): IntArray {
        val n = CuentasDeBrillos.LADO
        return IntArray(n * n).also { cuadro.scale(n, n).copy(Bitmap.Config.ARGB_8888, false).getPixels(it, 0, n, 0, 0, n, n) }
    }

    /** [px] = los tres mapas en un color, sin opacidad; [foto] = la portada del mismo tamaño. */
    private fun armar(px: IntArray, foto: IntArray, luces: List<Luz>, cristales: List<Lente>): Brillos {
        val n = CuentasDeBrillos.LADO
        val k = n / HALO
        val chico = FloatArray(HALO * HALO)
        val color = Array(3) { FloatArray(HALO * HALO) }
        val destello = Array(3) { FloatArray(HALO * HALO) }
        val turno = FloatArray(HALO * HALO)
        val lentes = FloatArray(HALO * HALO)
        var reflejan = 0
        var hayLetras = false
        for (i in px.indices) {
            val letra = ((px[i] shr 16) and 0xFF) / 255f
            if (letra > 0f) {
                hayLetras = true
                val j = i / n / k * HALO + i % n / k
                chico[j] += letra / (k * k)
                turno[j] += letra / (k * k) * (((px[i] shr 8) and 0xFF) / 255f)
                // Alumbra con su color vivo; una letra negra no alumbra.
                val r = ((foto[i] shr 16) and 0xFF) / 255f; val g = ((foto[i] shr 8) and 0xFF) / 255f; val b = (foto[i] and 0xFF) / 255f
                val tope = maxOf(r, g, b, 0.01f)
                val fuerza = letra / (k * k) * ((tope - 0.25f) / 0.35f).coerceIn(0f, 1f) / tope
                color[0][j] += r * fuerza; color[1][j] += g * fuerza; color[2][j] += b * fuerza
            }
            val refleja = px[i] and 0xFF
            if (refleja in LENTES / 4 until LENTES) {
                reflejan++
                val j = i / n / k * HALO + i % n / k
                val cuanto = refleja / (LENTES * 255f * k * k)
                for (c in 0..2) destello[c][j] += ((foto[i] shr (16 - 8 * c)) and 0xFF) * cuanto
            }
            if (refleja >= LENTES) lentes[i / n / k * HALO + i % n / k] = 1f
            px[i] = px[i] or (0xFF shl 24)
        }
        fun suave(m: FloatArray, r: Int) = MascaraDeRecorte.promedio(MascaraDeRecorte.promedio(m, HALO, r), HALO, r)
        val resplandor = color.map { m -> val cerca = suave(m, 1); val lejos = suave(m, 4); FloatArray(m.size) { cerca[it] * 0.5f + lejos[it] * 1.1f } }
        // Un destello es un punto: si no se le sube, alrededor casi no se nota.
        val chispas = destello.map { m -> val cerca = suave(m, 1); val lejos = suave(m, 3); FloatArray(m.size) { cerca[it] * 1.1f + lejos[it] * 1.4f } }
        val junto = suave(MascaraDeRecorte.crecer(FloatArray(chico.size) { min(1f, chico[it] * 2.5f) }, HALO, 1), 1)
        // Entre dos renglones el momento cambia poco a poco: si brincara, el resplandor se cortaría en una raya.
        val pesos = suave(chico, 5); val turnos = suave(turno, 5)
        val conAire = MascaraDeRecorte.crecer(lentes, HALO, 2)
        fun b(x: Float) = (x * 255f + 0.5f).toInt().coerceIn(0, 255)
        fun tres(m: List<FloatArray>, j: Int) = (b(m[0][j]) shl 16) or (b(m[1][j]) shl 8) or b(m[2][j])
        val halo = IntArray(HALO * HALO * 3) { i ->
            val x = i % (HALO * 3); val y = i / (HALO * 3)
            val j = y * HALO + x % HALO
            (0xFF shl 24) or when (x / HALO) {
                0 -> tres(resplandor, j)
                1 -> (b(junto[j]) shl 16) or (b(turnos[j] / (pesos[j] + 1e-4f)) shl 8) or b(conAire[j])
                else -> tres(chispas, j)
            }
        }
        return Brillos(
            Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888), Bitmap.createBitmap(halo, HALO * 3, HALO, Bitmap.Config.ARGB_8888), luces, luces.map { colorDe(it, foto) }, cristales, hayLetras,
            // Unos cuantos puntitos no se notan: es como si no hubiera nada.
            hayReflejos = reflejan > n * n / 500,
        )
    }

    /** El de su resplandor: en medio, una luz siempre sale blanca en la foto. */
    private fun colorDe(luz: Luz, foto: IntArray): Int {
        val n = CuentasDeBrillos.LADO
        val lejos = max(luz.lado * 1.5f, 0.012f)
        val suma = FloatArray(3)
        for (k in 0 until 12) {
            val a = k * Math.PI.toFloat() / 6
            val x = ((luz.x + cos(a) * lejos) * n).toInt().coerceIn(0, n - 1); val y = ((luz.y + sin(a) * lejos) * n).toInt().coerceIn(0, n - 1)
            for (c in 0..2) suma[c] += ((foto[y * n + x] shr (16 - 8 * c)) and 0xFF).toFloat()
        }
        val tope = max(1f, suma.max())
        return suma.fold(0) { van, v -> (van shl 8) or ((0.7f * v / tope + 0.3f) * 255f).toInt().coerceIn(0, 255) }
    }

    private fun correrLetras(context: Context, cuadro: Bitmap): FloatArray {
        val px = IntArray(LETRAS * LETRAS).also { cuadro.getPixels(it, 0, LETRAS, 0, 0, LETRAS, LETRAS) }
        return Recortes.correr(context, "recorte/letras.tflite", Recortes.entrada(px) { p, c -> (((p shr (8 * c)) and 0xFF) / 255f - Recortes.MEDIAS[c]) / Recortes.DESVIOS[c] }, LETRAS * LETRAS)
    }

    // ── Guardados ──

    /** Al cambiar qué se busca, se cambia el número. */
    private fun carpeta(c: Context) = File(c.applicationContext.cacheDir, "brillos-2")

    /** Los mapas van en una imagen y los lugares, junto a ella en un texto: un renglón por luz o por cristal. */
    private fun leer(context: Context, clave: String, cuadro: Bitmap): Brillos? {
        val f = File(carpeta(context), "$clave.png").takeIf { it.exists() } ?: return null
        val mapa = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inScaled = false }) ?: return null
        val n = CuentasDeBrillos.LADO
        if (mapa.width != n || mapa.height != n) return null
        f.setLastModified(System.currentTimeMillis())
        val lugares = File(carpeta(context), "$clave.txt").readLines().map { l -> l.split(' ').mapNotNull { it.toFloatOrNull() } }
        return armar(
            IntArray(n * n).also { mapa.getPixels(it, 0, n, 0, 0, n, n) }.also { px -> for (i in px.indices) px[i] = px[i] and 0xFFFFFF }, puntos(cuadro),
            lugares.filter { it.size == 3 }.map { Luz(it[0], it[1], it[2]) }, lugares.filter { it.size == 4 }.map { Lente(it[0], it[1], it[2], it[3]) },
        )
    }

    private fun guardar(context: Context, clave: String, b: Brillos) {
        runCatching {
            val d = carpeta(context).apply { mkdirs() }
            // El texto primero: sin su imagen no se lee, y al revés saldría una portada sin sus luces.
            File(d, "$clave.txt").writeText((b.luces.map { listOf(it.x, it.y, it.lado) } + b.cristales.map { listOf(it.x, it.y, it.radio, it.giro) }).joinToString("\n") { it.joinToString(" ") })
            val a = File(d, "$clave.tmp")
            a.outputStream().use { b.mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
            a.renameTo(File(d, "$clave.png"))
            d.listFiles { x -> x.name.endsWith(".png") }?.sortedByDescending { it.lastModified() }?.drop(GUARDADOS)?.forEach { it.delete(); File(d, it.nameWithoutExtension + ".txt").delete() }
            // Lo que buscaba antes ya no sirve.
            File(context.applicationContext.cacheDir, "brillos-1").deleteRecursively()
        }
    }
}
