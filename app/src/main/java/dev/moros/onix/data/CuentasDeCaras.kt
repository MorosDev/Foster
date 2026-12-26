package dev.moros.onix.data

import dev.moros.onix.data.MascaraDeRecorte.trozos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Un cuadro de la portada visto de cerca, quizá chueco: su centro y su [lado] en partes de la portada, y su [giro] en radianes. Sus lugares van de 0 a 1. */
internal class Cerca(val x: Float, val y: Float, val lado: Float, val giro: Float = 0f) {
    private val c = cos(giro)
    private val s = sin(giro)

    fun enPortadaX(u: Float, v: Float) = x + ((u - 0.5f) * c - (v - 0.5f) * s) * lado
    fun enPortadaY(u: Float, v: Float) = y + ((u - 0.5f) * s + (v - 0.5f) * c) * lado
    fun deX(px: Float, py: Float) = ((px - x) * c + (py - y) * s) / lado + 0.5f
    fun deY(px: Float, py: Float) = ((py - y) * c - (px - x) * s) / lado + 0.5f
}

/** Los puntos que el modelo de caras le pone a una, en partes de la portada: primero su lugar de izquierda a derecha y luego de arriba hacia abajo. */
internal class Marcas(val puntos: FloatArray) {
    private fun medio(a: Int, b: Int, eje: Int) = (puntos[a * 2 + eje] + puntos[b * 2 + eje]) / 2
    /** El centro de cada ojo: entre sus dos orillas. */
    val izqX = medio(33, 133, 0)
    val izqY = medio(33, 133, 1)
    val derX = medio(362, 263, 0)
    val derY = medio(362, 263, 1)
    val entreOjos = hypot(derX - izqX, derY - izqY)
    val giro = atan2(derY - izqY, derX - izqX)
    private val x0: Float
    private val x1: Float
    private val y0: Float
    private val y1: Float

    init {
        var a = 9f; var b = -9f; var c = 9f; var d = -9f
        for (i in puntos.indices step 2) { a = min(a, puntos[i]); b = max(b, puntos[i]); c = min(c, puntos[i + 1]); d = max(d, puntos[i + 1]) }
        x0 = a; x1 = b; y0 = c; y1 = d
    }

    /** La cara derecha y en medio: así la segunda vez el modelo atina mejor. */
    fun derecha() = Cerca((x0 + x1) / 2, (y0 + y1) / 2, max(x1 - x0, y1 - y0) * 1.5f, giro)

    /** Con aire alrededor: pegada a la cara, el modelo de personas ya no entiende qué está viendo. */
    fun paraLentes() = Cerca((x0 + x1) / 2, (y0 + y1) / 2, entreOjos * 4f, giro)

    /** De lejos no se alcanza a ver si trae lentes. */
    val seVe: Boolean get() = entreOjos > 0.028f
}

/** Una cara con lo que se vio de [cerca] de ella: [accesorios] = qué tan seguro está el modelo de personas de que ahí hay algo puesto, en cuadros de [lado]. */
internal class Cara(val marcas: Marcas, val cerca: Cerca, val accesorios: FloatArray, val lado: Int) {
    fun accesorio(px: Float, py: Float): Float {
        val u = (cerca.deX(px, py) * lado - 0.5f).coerceIn(0f, lado - 1.001f)
        val v = (cerca.deY(px, py) * lado - 0.5f).coerceIn(0f, lado - 1.001f)
        val x = u.toInt(); val y = v.toInt()
        val kx = u - x; val ky = v - y
        val i = y * lado + x
        return (accesorios[i] * (1 - kx) + accesorios[i + 1] * kx) * (1 - ky) + (accesorios[i + lado] * (1 - kx) + accesorios[i + lado + 1] * kx) * ky
    }
}

/** Dónde buscar caras, sin Android: donde el modelo de personas vio piel de cara, de la más grande a la más chica. */
internal object CuentasDeCaras {
    const val CARAS = 4

    fun donde(cara: FloatArray, lado: Int): List<Cerca> {
        val (de, tam) = trozos(cara, lado, 0.45f)
        val k = tam.size
        val x0 = IntArray(k) { lado }; val x1 = IntArray(k); val y0 = IntArray(k) { lado }; val y1 = IntArray(k)
        for (i in de.indices) {
            val q = de[i]
            if (q == 0) continue
            val x = i % lado; val y = i / lado
            x0[q] = min(x0[q], x); x1[q] = max(x1[q], x); y0[q] = min(y0[q], y); y1[q] = max(y1[q], y)
        }
        return (1 until k).filter { tam[it] >= lado * lado * 0.0018f && x1[it] - x0[it] >= lado * 0.045f }.sortedByDescending { tam[it] }.take(CARAS).map { q ->
            val n = lado.toFloat()
            Cerca((x0[q] + x1[q] + 1) / 2 / n, (y0[q] + y1[q] + 1) / 2 / n, (max(x1[q] - x0[q], y1[q] - y0[q]) + 1) * 1.5f / n)
        }
    }
}
