package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Lo que brilla en una portada, como lo lee el programa que la dibuja. */
class Brillos(
    /** Rojo = qué es letra; verde = en qué momento le toca; azul = lo que refleja: de la mitad para abajo, lo que ya brilla solo; de la mitad para arriba, unos lentes. */
    val mapa: Bitmap,
    /** Dos cuadros, uno junto al otro: el resplandor de las letras, con su color; y qué tanto se mueve cada punto con ellas (rojo) y en qué momento les toca (verde), con los lentes en azul. */
    val halo: Bitmap,
    val luces: List<Luz>,
    /** El color de cada una de las [luces]. */
    val colores: List<Int>,
    val hayLetras: Boolean,
    /** false = no se encontró nada: la luz pasa por toda la portada. */
    val hay: Boolean,
)

/** Busca los [Brillos] de una portada con un modelo de letras chico. Se hace una vez por portada, solo en el celular, y se guarda. */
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
            }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; armar(IntArray(CuentasDeBrillos.LADO * CuentasDeBrillos.LADO), puntos(portada), emptyList()) }
        }
    }

    private fun hacer(context: Context, cuadro: Bitmap): Brillos {
        val completa = verLetras(context, cuadro.scale(LETRAS, LETRAS))
        val juntas = Bitmap.createBitmap(LETRAS, LETRAS, Bitmap.Config.ARGB_8888).also { o ->
            val c = Canvas(o)
            c.drawColor(0xFF7C7468.toInt())
            for ((lado, x, y) in COPIAS) c.drawBitmap(cuadro.scale(lado, lado), x.toFloat(), y.toFloat(), null)
        }
        val chicas = verLetras(context, juntas)
        return deLoVisto(cuadro, completa, chicas, Recortes.clasesDePersona(context, cuadro))
    }

    /** [completa] y [chicas] = lo que vio el modelo de letras en la portada y en sus copias; [clases] = lo del de personas, seis por punto. */
    internal fun deLoVisto(cuadro: Bitmap, completa: FloatArray, chicas: FloatArray, clases: FloatArray): Brillos {
        val n = CuentasDeBrillos.LADO
        val px = puntos(cuadro)
        fun canal(corre: Int) = FloatArray(n * n) { ((px[it] shr corre) and 0xFF) / 255f }
        val vistas = listOf(CuentasDeBrillos.Vista(LETRAS, completa, SEGURO)) + COPIAS.map { (lado, x, y) ->
            CuentasDeBrillos.Vista(lado, FloatArray(lado * lado) { chicas[(y + it / lado) * LETRAS + x + it % lado] }, SEGURO_CHICA)
        }
        val m = Recortes.PERSONA
        val de = Recortes.CLASES
        // 1 pelo, 2 piel, 3 cara, 4 ropa, 5 accesorios. Lo de los accesorios sí puede destellar: un arete, una guitarra.
        val q = CuentasDeBrillos.buscar(
            canal(16), canal(8), canal(0), vistas, FloatArray(m * m) { clases[it * de + 5] }, FloatArray(m * m) { clases[it * de + 3] },
            FloatArray(m * m) { clases[it * de + 1] + clases[it * de + 2] + clases[it * de + 3] + clases[it * de + 4] }, m,
        )
        fun b(x: Float) = (x * 255f + 0.5f).toInt().coerceIn(0, 255)
        fun refleja(i: Int) = if (q.lentes[i] > 0f) LENTES + (q.lentes[i] * (255 - LENTES)).toInt() else (q.reflejos[i] * (LENTES - 1)).toInt()
        return armar(IntArray(n * n) { (b(q.letras[it]) shl 16) or (b(q.orden[it]) shl 8) or refleja(it) }, px, q.luces)
    }

    private fun puntos(cuadro: Bitmap): IntArray {
        val n = CuentasDeBrillos.LADO
        return IntArray(n * n).also { cuadro.scale(n, n).copy(Bitmap.Config.ARGB_8888, false).getPixels(it, 0, n, 0, 0, n, n) }
    }

    /** [px] = los tres mapas en un color, sin opacidad; [foto] = la portada del mismo tamaño. */
    private fun armar(px: IntArray, foto: IntArray, luces: List<Luz>): Brillos {
        val n = CuentasDeBrillos.LADO
        val k = n / HALO
        val chico = FloatArray(HALO * HALO)
        val color = Array(3) { FloatArray(HALO * HALO) }
        val turno = FloatArray(HALO * HALO)
        val lentes = FloatArray(HALO * HALO)
        var reflejan = 0
        var hayLetras = false
        var hay = luces.isNotEmpty()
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
            if (refleja > LENTES / 4) reflejan++
            if (refleja >= LENTES) lentes[i / n / k * HALO + i % n / k] = 1f
            px[i] = px[i] or (0xFF shl 24)
        }
        // Unos cuantos puntitos no se notan: es como si no hubiera nada.
        if (reflejan > n * n / 500) hay = true
        fun suave(m: FloatArray, r: Int) = MascaraDeRecorte.promedio(MascaraDeRecorte.promedio(m, HALO, r), HALO, r)
        val resplandor = color.map { m -> val cerca = suave(m, 1); val lejos = suave(m, 4); FloatArray(m.size) { cerca[it] * 0.5f + lejos[it] * 1.1f } }
        val junto = suave(MascaraDeRecorte.crecer(FloatArray(chico.size) { min(1f, chico[it] * 2.5f) }, HALO, 1), 1)
        // Entre dos renglones el momento cambia poco a poco: si brincara, el resplandor se cortaría en una raya.
        val pesos = suave(chico, 5); val turnos = suave(turno, 5)
        val conAire = MascaraDeRecorte.crecer(lentes, HALO, 2)
        fun b(x: Float) = (x * 255f + 0.5f).toInt().coerceIn(0, 255)
        val halo = IntArray(HALO * HALO * 2) { i ->
            val x = i % (HALO * 2); val y = i / (HALO * 2)
            val j = y * HALO + x % HALO
            (0xFF shl 24) or if (x < HALO) (b(resplandor[0][j]) shl 16) or (b(resplandor[1][j]) shl 8) or b(resplandor[2][j]) else (b(junto[j]) shl 16) or (b(turnos[j] / (pesos[j] + 1e-4f)) shl 8) or b(conAire[j])
        }
        val colores = luces.map { foto[(it.y * n).toInt().coerceIn(0, n - 1) * n + (it.x * n).toInt().coerceIn(0, n - 1)] and 0xFFFFFF }
        return Brillos(
            Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888), Bitmap.createBitmap(halo, HALO * 2, HALO, Bitmap.Config.ARGB_8888), luces, colores, hayLetras, hay || hayLetras,
        )
    }

    private fun verLetras(context: Context, cuadro: Bitmap): FloatArray {
        val px = IntArray(LETRAS * LETRAS).also { cuadro.getPixels(it, 0, LETRAS, 0, 0, LETRAS, LETRAS) }
        return Recortes.correr(context, "recorte/letras.tflite", Recortes.entrada(px) { p, c -> (((p shr (8 * c)) and 0xFF) / 255f - Recortes.MEDIAS[c]) / Recortes.DESVIOS[c] }, LETRAS * LETRAS)
    }

    // ── Guardados ──

    /** Al cambiar qué se busca, se cambia el número. */
    private fun carpeta(c: Context) = File(c.applicationContext.cacheDir, "brillos-1")

    private fun leer(context: Context, clave: String, cuadro: Bitmap): Brillos? {
        val f = carpeta(context).listFiles { x -> x.name.startsWith("$clave-") }?.firstOrNull() ?: return null
        val mapa = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inScaled = false }) ?: return null
        val n = CuentasDeBrillos.LADO
        if (mapa.width != n || mapa.height != n) return null
        f.setLastModified(System.currentTimeMillis())
        val luces = f.nameWithoutExtension.split('-').drop(1).mapNotNull { it.toIntOrNull()?.div(1000f) }.chunked(3).filter { it.size == 3 }.map { Luz(it[0], it[1], it[2]) }
        return armar(IntArray(n * n).also { mapa.getPixels(it, 0, n, 0, 0, n, n) }.also { px -> for (i in px.indices) px[i] = px[i] and 0xFFFFFF }, puntos(cuadro), luces)
    }

    private fun guardar(context: Context, clave: String, b: Brillos) {
        runCatching {
            val d = carpeta(context).apply { mkdirs() }
            val nombre = b.luces.joinToString("-") { l -> listOf(l.x, l.y, l.lado).joinToString("-") { max(0, (it * 1000).toInt()).toString() } }
            val a = File(d, "$clave.tmp")
            a.outputStream().use { b.mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
            a.renameTo(File(d, "$clave-$nombre.png"))
            d.listFiles()?.sortedByDescending { it.lastModified() }?.drop(GUARDADOS)?.forEach { it.delete() }
        }
    }
}
