package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Una portada en las capas que se mueven por separado. Las tres son cuadradas. */
class Capas(
    /** Quien sale, con la orilla sin el color de lo que tenía atrás. */
    val persona: Bitmap,
    /** Lo de atrás, con el hueco de la persona rellenado con lo que lo rodea. */
    val fondo: Bitmap,
    /** Qué tan lejos queda cada punto de la silueta ([CuentasDeCapas.empacar]). */
    val lejos: Bitmap,
    /** La cabeza: de izquierda a derecha y de abajo hacia arriba (0..1). */
    val cabezaX: Float,
    val cabezaY: Float,
    /** Los lados donde la foto no la corta: solo por ahí se puede salir de su marco. */
    val libreIzq: Boolean,
    val libreDer: Boolean,
    /** Cuánto puede crecer sin que se le salga la cabeza. */
    val crece: Float,
    /** Llega hasta abajo y se le ve la cabeza completa, arriba del cuadro: sin eso, al salirse se vería cortada o no se notaría. */
    val puedeSalir: Boolean,
)

/** Arma las [Capas] de una portada a partir de su recorte. Son unas décimas de segundo, así que solo se quedan las últimas en la memoria. */
object CapasDePortada {
    private const val LADO = 720
    private const val EN_MEMORIA = 2
    /** Hasta dónde tiene que llegar la cabeza para que se note que se salió: su cuadro queda en 0.84. */
    private const val ASOMA = 0.9f
    private val turno = Mutex()
    private val ultimas = LinkedHashMap<Bitmap, Capas?>()
    /** Las que salieron con el recorte del celular: se arman otra vez cuando conteste el servidor. */
    private val provisionales = LinkedHashSet<Bitmap>()

    /** null si no se distingue a nadie o si la foto casi no trae fondo que mover. [origen] = [Recortes.origen]. */
    suspend fun de(context: Context, portada: Bitmap, origen: Uri?): Capas? = turno.withLock {
        if (portada in ultimas) return@withLock ultimas[portada]
        val listas = withContext(Dispatchers.Default) {
            val figura = Recortes.figura(context, portada, origen)
            // Se anota antes de armarlas: mientras tanto la letra pudo pedir el mismo recorte y dejarlo ya como definitivo.
            if (Recortes.esProvisional(context, portada)) provisionales += portada
            while (provisionales.size > EN_MEMORIA) provisionales.remove(provisionales.first())
            figura?.let { f -> runCatching { armar(Recortes.cuadrada(portada, LADO), f) }.getOrNull() }
        }
        // Un fallo no se guarda: pudo ser que en ese momento no había memoria.
        if (listas != null) {
            ultimas[portada] = listas
            while (ultimas.size > EN_MEMORIA) ultimas.remove(ultimas.keys.first())
        }
        listas
    }

    /** Si [de] salió con el recorte del celular, espera al bueno; true = ya está y hay que pedirlas otra vez. */
    suspend fun mejora(context: Context, portada: Bitmap, origen: Uri?): Boolean {
        if (origen == null || turno.withLock { portada !in provisionales } || !Recortes.mejora(context, portada, origen)) return false
        turno.withLock { if (provisionales.remove(portada)) ultimas.remove(portada) }
        return true
    }

    internal fun armar(cuadro: Bitmap, f: Figura): Capas {
        val n = cuadro.width
        val foto = puntos(cuadro)
        val alfa = puntos(if (f.entera.width == n) f.entera else f.entera.scale(n, n))
        val c = CuentasDeCapas
        val chico = MascaraDeRecorte.LADO
        fun canal(px: IntArray, corre: Int) = FloatArray(px.size) { ((px[it] ushr corre) and 0xFF) / 255f }
        val fotoChica = puntos(cuadro.scale(chico, chico))
        val alfaChica = canal(puntos(f.entera.scale(chico, chico)), 24)
        val orillas = c.orillas(Array(3) { canal(fotoChica, 16 - 8 * it) }, alfaChica, chico)
        val m = CuentasDeCapas.LADO
        val fotoM = puntos(cuadro.scale(m, m))
        val alfaM = canal(puntos(f.entera.scale(m, m)), 24)
        val relleno = c.rellenar(Array(3) { canal(fotoM, 16 - 8 * it) }, alfaM, m)
        val persona = IntArray(n * n)
        val fondo = IntArray(n * n)
        c.separar(foto, alfa, n, orillas, chico, relleno, m, persona, fondo)
        fun mapa(px: IntArray, lado: Int) = Bitmap.createBitmap(px, lado, lado, Bitmap.Config.ARGB_8888)
        val lugar = f.lugar
        val crece = (0.985f / (1f - lugar.alto)).coerceIn(1f, 1.16f)
        val izq = (0 until m).count { alfaM[it * m] > 0.5f }
        val der = (0 until m).count { alfaM[it * m + m - 1] > 0.5f }
        return Capas(
            mapa(persona, n), mapa(fondo, n), mapa(c.empacar(c.distancia(alfaM, m)), m),
            lugar.centro, (1f - lugar.alto - 0.12f).coerceIn(0.2f, 0.9f), izq < m * 0.03f, der < m * 0.03f,
            crece, !lugar.cortada && lugar.pie > 0.9f && (1f - lugar.alto) * crece > ASOMA,
        )
    }

    private fun puntos(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
}

/** Las cuentas de [CapasDePortada], sin Android. Los cuadros van por renglones, de arriba hacia abajo. */
internal object CuentasDeCapas {
    /** De la distancia y del relleno. Potencia de dos: el relleno se achica a la mitad una y otra vez. */
    const val LADO = 256

    /**
     * A cuántos puntos queda la silueta: más por fuera, menos por dentro. Es la distancia de verdad (no por pasos): de ella salen las ondas y la
     * sombra, y por pasos se verían con esquinas.
     */
    fun distancia(alfa: FloatArray, n: Int): FloatArray {
        val fuera = cuadrados(n) { alfa[it] > 0.5f }
        val dentro = cuadrados(n) { alfa[it] <= 0.5f }
        val d = FloatArray(n * n) { sqrt(fuera[it]) - sqrt(dentro[it]) }
        // Un poco suave: la silueta va en cuadritos de este tamaño y si no se le notan los escalones.
        return MascaraDeRecorte.promedio(MascaraDeRecorte.promedio(d, n, 1), n, 1)
    }

    /** Lejísimos, pero sin que al sumarlo se pierda lo demás. */
    private const val NADA = 1e7f

    /** La distancia (al cuadrado) de cada punto al más cercano que cumple [es]: primero por columnas y luego por renglones. */
    private inline fun cuadrados(n: Int, es: (Int) -> Boolean): FloatArray {
        val d = FloatArray(n * n) { if (es(it)) 0f else NADA }
        val linea = FloatArray(n)
        val sale = FloatArray(n)
        val v = IntArray(n)
        val z = FloatArray(n + 1)
        for (x in 0 until n) {
            for (y in 0 until n) linea[y] = d[y * n + x]
            enLinea(linea, sale, v, z, n)
            for (y in 0 until n) d[y * n + x] = sale[y]
        }
        for (y in 0 until n) {
            System.arraycopy(d, y * n, linea, 0, n)
            enLinea(linea, sale, v, z, n)
            System.arraycopy(sale, 0, d, y * n, n)
        }
        return d
    }

    /** Cada punto pone una parábola y vale la de más abajo: en una sola pasada (Felzenszwalb y Huttenlocher). */
    private fun enLinea(f: FloatArray, sale: FloatArray, v: IntArray, z: FloatArray, n: Int) {
        var k = 0
        v[0] = 0
        z[0] = -Float.MAX_VALUE
        z[1] = Float.MAX_VALUE
        for (q in 1 until n) {
            var s: Float
            while (true) {
                val p = v[k]
                s = ((f[q] + q * q) - (f[p] + p * p)) / (2 * q - 2 * p)
                if (s > z[k]) break
                k--
            }
            k++
            v[k] = q
            z[k] = s
            z[k + 1] = Float.MAX_VALUE
        }
        k = 0
        for (q in 0 until n) {
            while (z[k + 1] < q) k++
            sale[q] = (q - v[k]).toFloat() * (q - v[k]) + f[v[k]]
        }
    }

    /**
     * [d] en una imagen: lo grueso en el rojo y lo fino en el verde. Con un solo color cabrían 256 distancias y las ondas saldrían escalonadas. La
     * mitad es la silueta.
     */
    fun empacar(d: FloatArray): IntArray = IntArray(d.size) {
        val e = ((0.5f + d[it] / LADO).coerceIn(0f, 1f) * 65535f).toInt()
        (0xFF shl 24) or ((e shr 8) shl 16) or ((e and 0xFF) shl 8)
    }

    /**
     * Lo de atrás donde estaba la persona: se achica a la mitad una y otra vez contando solo los puntos de fondo, y de regreso cada hueco toma el
     * color de la versión más chica. Regresa los tres colores y, al último, cuánto se usa del relleno (0..1).
     */
    fun rellenar(foto: Array<FloatArray>, alfa: FloatArray, n: Int): Array<FloatArray> {
        // Con orilla de más: el pelo y la sombra de la persona ensucian lo que la rodea.
        val gorda = crecida(alfa, n, 2)
        var lado = n
        var peso = FloatArray(n * n) { if (gorda[it] < 0.03f) 1f else 0f }
        var color = Array(3) { c -> FloatArray(n * n) { foto[c][it] * peso[it] } }
        val piramide = ArrayList<Pair<Array<FloatArray>, FloatArray>>()
        while (true) {
            piramide += color to peso
            // Hasta que quede un solo punto: si la persona tapa un lado completo, ahí no hay de dónde tomar color y saldría negro.
            if (lado <= 1) break
            val h = lado / 2
            val l = lado
            fun mitad(m: FloatArray) = FloatArray(h * h) { val y = it / h * 2; val x = it % h * 2; (m[y * l + x] + m[y * l + x + 1] + m[(y + 1) * l + x] + m[(y + 1) * l + x + 1]) / 4 }
            // Con que uno de los cuatro sea fondo, ya cuenta completo: así junto a la orilla manda el color de al lado y no el promedio de toda la foto.
            val junto = mitad(peso)
            val sube = FloatArray(h * h) { if (junto[it] > 0f) min(1f, junto[it] * 4) / junto[it] else 0f }
            color = Array(3) { c -> mitad(color[c]).also { x -> for (i in x.indices) x[i] *= sube[i] } }
            peso = FloatArray(h * h) { junto[it] * sube[it] }
            lado = h
        }
        val (c0, w0) = piramide.last()
        var hecho = Array(3) { c -> FloatArray(w0.size) { c0[c][it] / max(w0[it], 1e-6f) } }
        for (k in piramide.size - 2 downTo 0) {
            val (c1, w1) = piramide[k]
            val de = lado
            lado *= 2
            hecho = Array(3) { c ->
                var x = MascaraDeRecorte.estirar(hecho[c], de, lado)
                for (i in x.indices) if (w1[i] > 0f) x[i] = c1[c][i] + x[i] * (1 - w1[i])
                repeat(ALISADAS) { x = alisa(x, w1, lado) }
                x
            }
        }
        val cuanto = crecida(alfa, n, 3)
        for (i in cuanto.indices) cuanto[i] = MascaraDeRecorte.decide(cuanto[i], 0.02f, 0.5f)
        return arrayOf(hecho[0], hecho[1], hecho[2], MascaraDeRecorte.promedio(cuanto, n, 1))
    }

    /** Cuántas veces se alisa el hueco en cada tamaño: así el relleno llega a la orilla sin que se le note dónde empieza. */
    private const val ALISADAS = 4

    /** Lo que es hueco ([w] en 0) toma el promedio de sus cuatro vecinos. */
    private fun alisa(m: FloatArray, w: FloatArray, n: Int) = FloatArray(n * n) { i ->
        if (w[i] > 0f) return@FloatArray m[i]
        val x = i % n
        (m[if (x > 0) i - 1 else i] + m[if (x < n - 1) i + 1 else i] + m[if (i >= n) i - n else i] + m[if (i < n * n - n) i + n else i]) / 4
    }

    /** Lo más alto que haya a [r] puntos de cada uno. */
    private fun crecida(m: FloatArray, n: Int, r: Int): FloatArray {
        val medio = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) { var v = 0f; for (k in max(0, x - r)..min(n - 1, x + r)) v = max(v, m[y * n + k]); medio[y * n + x] = v }
        return FloatArray(n * n) { i -> var v = 0f; for (k in max(0, i / n - r)..min(n - 1, i / n + r)) v = max(v, medio[k * n + i % n]); v }
    }

    /**
     * De qué color son, cerca de cada punto, la persona (los tres primeros cuadros) y lo de atrás (los otros tres). Con eso se le quita a la orilla el
     * color del fondo que traía pegado: si no, al moverla sobre otra cosa lleva una rayita del color de antes.
     */
    fun orillas(foto: Array<FloatArray>, alfa: FloatArray, n: Int): Array<FloatArray> {
        var persona = foto
        var atras = foto
        for (radio in intArrayOf(16, 2)) {
            val peso = MascaraDeRecorte.promedio(alfa, n, radio)
            val f = Array(3) { c -> val s = MascaraDeRecorte.promedio(FloatArray(n * n) { persona[c][it] * alfa[it] }, n, radio); FloatArray(n * n) { s[it] / (peso[it] + 1e-4f) } }
            val g = Array(3) { c -> val s = MascaraDeRecorte.promedio(FloatArray(n * n) { foto[c][it] * (1 - alfa[it]) }, n, radio); FloatArray(n * n) { s[it] / (1 - peso[it] + 1e-4f) } }
            persona = Array(3) { c -> FloatArray(n * n) { (f[c][it] + alfa[it] * (foto[c][it] - alfa[it] * f[c][it] - (1 - alfa[it]) * g[c][it])).coerceIn(0f, 1f) } }
            if (radio == 2) { persona = f; atras = g }
        }
        return persona + atras
    }

    /** Lo anterior, al tamaño de la portada: escribe [persona] y [fondo]. */
    fun separar(
        foto: IntArray, alfa: IntArray, n: Int, orillas: Array<FloatArray>, nOrillas: Int, relleno: Array<FloatArray>, nRelleno: Int, persona: IntArray, fondo: IntArray,
    ) {
        val o = Lector(n, nOrillas)
        val r = Lector(n, nRelleno)
        for (y in 0 until n) {
            o.renglon(y)
            r.renglon(y)
            for (x in 0 until n) {
                val i = y * n + x
                val p = foto[i]
                val a = alfa[i] ushr 24
                persona[i] = when (a) {
                    0 -> 0
                    255 -> p or (0xFF shl 24)
                    else -> {
                        val k = a / 255f
                        o.columna(x)
                        var sale = a shl 24
                        for (c in 0..2) {
                            val corre = 16 - 8 * c
                            val f = o.lee(orillas[c])
                            val g = o.lee(orillas[c + 3])
                            val v = f + k * (((p ushr corre) and 0xFF) / 255f - k * f - (1 - k) * g)
                            sale = sale or ((v.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl corre)
                        }
                        sale
                    }
                }
                r.columna(x)
                val h = r.lee(relleno[3])
                if (h <= 0.002f) { fondo[i] = p or (0xFF shl 24); continue }
                var sale = 0xFF shl 24
                for (c in 0..2) {
                    val corre = 16 - 8 * c
                    val v = r.lee(relleno[c]) * h + ((p ushr corre) and 0xFF) / 255f * (1 - h)
                    sale = sale or ((v.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl corre)
                }
                fondo[i] = sale
            }
        }
    }

    /** Lee un cuadro de [de] × [de] como si midiera [n], punto por punto y sin crear nada. */
    private class Lector(private val n: Int, private val de: Int) {
        private val paso = de.toFloat() / n
        private var y0 = 0
        private var y1 = 0
        private var ky = 0f
        private var x0 = 0
        private var x1 = 0
        private var kx = 0f

        fun renglon(y: Int) {
            val f = ((y + 0.5f) * paso - 0.5f).coerceIn(0f, de - 1f)
            y0 = f.toInt() * de
            y1 = min(f.toInt() + 1, de - 1) * de
            ky = f - f.toInt()
        }

        fun columna(x: Int) {
            val f = ((x + 0.5f) * paso - 0.5f).coerceIn(0f, de - 1f)
            x0 = f.toInt()
            x1 = min(x0 + 1, de - 1)
            kx = f - x0
        }

        fun lee(m: FloatArray): Float = (m[y0 + x0] * (1 - kx) + m[y0 + x1] * kx) * (1 - ky) + (m[y1 + x0] * (1 - kx) + m[y1 + x1] * kx) * ky
    }
}
