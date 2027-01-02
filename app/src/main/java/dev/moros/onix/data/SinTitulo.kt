package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.math.min

/**
 * La figura que va a ir sola, sin el pedazo de título que traía encima: fuera de su portada quedaba a la mitad («Daddy Y»). Lo que se puede quitar sin que se note lo
 * decide [CuentasDeTitulo]; si no se puede, esa portada va completa. Encima de su propia portada no hace falta ([Recortes.figura]): ahí el título sigue entero.
 */
internal object SinTitulo {
    private const val GUARDADAS = 300
    /** Los colores del hueco: potencia de dos, por cómo los hace [CuentasDeCapas.rellenar]. */
    private const val RELLENO = 512

    /** Al cambiar qué título se quita se cambia el número. */
    private fun carpeta(c: Context) = File(c.applicationContext.cacheDir, "sin-titulo-1")

    /** [f] como se puede poner sola, o null si va la portada completa. Si los modelos no corrieron se queda como venía, y otro día se vuelve a ver. */
    suspend fun de(context: Context, portada: Bitmap, f: Figura): Figura? {
        guardada(context, portada, f)?.let { return it.figura }
        return try {
            Recortes.turno.withLock {
                // Mientras esperaba su turno pudo hacerla otro.
                guardada(context, portada, f)?.let { return@withLock it.figura }
                if (Recortes.sinMemoria(context)) return@withLock f
                val cuadro = Recortes.cuadrada(portada, Recortes.LADO_MAX)
                val sale = quitar(cuadro, f, BrillosDePortada.vistas(context, cuadro), Recortes.clasesDePersona(context, cuadro))
                guardar(context, nombre(cuadro, f), f, sale)
                sale
            }
        } catch (x: CancellationException) {
            throw x
        } catch (_: Throwable) {
            f
        }
    }

    /** Lo que ya se había visto de ella; null = todavía no se revisa. */
    fun guardada(context: Context, portada: Bitmap, f: Figura): Recortes.Visto? {
        val nombre = nombre(Recortes.cuadrada(portada, Recortes.LADO_MAX), f)
        val a = carpeta(context).listFiles { x -> x.name.startsWith("$nombre-") }?.firstOrNull() ?: return null
        a.setLastModified(System.currentTimeMillis())
        return when (a.name) {
            "$nombre-igual" -> Recortes.Visto(f)
            "$nombre-completa" -> Recortes.Visto(null)
            else -> Recortes.figuraDe(a, Recortes.partes(a))?.let { Recortes.Visto(it) }
        }
    }

    /** La del celular y la del servidor tienen otra orilla: cada una se revisa por su lado. */
    private fun nombre(cuadro: Bitmap, f: Figura) = Recortes.huella(cuadro) + if (f.delServidor) "s" else "c"

    private fun guardar(context: Context, nombre: String, antes: Figura, f: Figura?) {
        runCatching {
            val d = carpeta(context).apply { mkdirs() }
            when (f) {
                null -> File(d, "$nombre-completa").createNewFile()
                antes -> File(d, "$nombre-igual").createNewFile()
                else -> Recortes.escribir(f.entera, File(d, "$nombre-${Recortes.enNumeros(f)}.webp"))
            }
            d.listFiles()?.sortedByDescending { it.lastModified() }?.drop(GUARDADAS)?.forEach { it.delete() }
        }
    }

    /** [f] = la misma si no trae título; null = lo trae y no se le puede quitar bien. */
    internal fun quitar(cuadro: Bitmap, f: Figura, vistas: List<CuentasDeBrillos.Vista>, clases: FloatArray): Figura? {
        val n = CuentasDeTitulo.LADO
        val silueta = alfa(f.entera, n)
        val v = CuentasDeTitulo.ver(colores(cuadro, n), vistas, clases, Recortes.PERSONA, silueta)
        if (v.que == CuentasDeTitulo.Que.NADA) return f
        if (v.que == CuentasDeTitulo.Que.SUCIO) return null
        val m = MascaraDeRecorte.LADO
        val chica = SiluetaDeInternet.achicar(FloatArray(n * n) { silueta[it] * v.queda[it] }, n, m)
        // Ya sin las letras puede ser otra figura: si con eso se queda sin cuerpo, tampoco sirve.
        val lugar = MascaraDeRecorte.lugar(chica, nitida = f.delServidor)?.takeIf { it.delante } ?: return null
        val relleno = CuentasDeTitulo.rellenar(colores(cuadro, RELLENO), v, silueta, RELLENO)
        val lado = f.entera.width
        val foto = if (cuadro.width == lado) cuadro else cuadro.scale(lado, lado)
        val sale = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val fila = IntArray(lado)
        val suya = IntArray(lado)
        for (y in 0 until lado) {
            foto.getPixels(fila, 0, lado, 0, y, lado, 1)
            f.entera.getPixels(suya, 0, lado, 0, y, lado, 1)
            for (x in 0 until lado) {
                val a = suya[x] ushr 24
                if (a == 0) { fila[x] = 0; continue }
                val cuanto = min(1f, entre(v.hueco, n, x, y, lado) * 1.6f)
                var color = fila[x] and 0xFFFFFF
                if (cuanto > 0f) color = (0..2).fold(0) { van, c ->
                    val de = (fila[x] shr (16 - 8 * c)) and 0xFF
                    (van shl 8) or (de + (entre(relleno[c], RELLENO, x, y, lado) * 255f - de) * cuanto + 0.5f).toInt().coerceIn(0, 255)
                }
                fila[x] = ((a * entre(v.queda, n, x, y, lado) + 0.5f).toInt().coerceIn(0, 255) shl 24) or color
            }
            sale.setPixels(fila, 0, lado, 0, y, lado, 1)
        }
        return Figura(sale, lugar, f.delServidor)
    }

    /** Lo que vale [m] (de [n] × [n]) donde cae el punto [x], [y] de una imagen de [lado]. */
    private fun entre(m: FloatArray, n: Int, x: Int, y: Int, lado: Int): Float {
        val fx = ((x + 0.5f) * n / lado - 0.5f).coerceIn(0f, n - 1f)
        val fy = ((y + 0.5f) * n / lado - 0.5f).coerceIn(0f, n - 1f)
        val x0 = fx.toInt(); val x1 = min(x0 + 1, n - 1); val kx = fx - x0
        val y0 = fy.toInt(); val y1 = min(y0 + 1, n - 1); val ky = fy - y0
        return (m[y0 * n + x0] * (1 - kx) + m[y0 * n + x1] * kx) * (1 - ky) + (m[y1 * n + x0] * (1 - kx) + m[y1 * n + x1] * kx) * ky
    }

    private fun puntos(b: Bitmap, n: Int) = IntArray(n * n).also { (if (b.width == n) b else b.scale(n, n)).getPixels(it, 0, n, 0, 0, n, n) }

    private fun colores(b: Bitmap, n: Int): Array<FloatArray> { val px = puntos(b, n); return Array(3) { c -> FloatArray(n * n) { ((px[it] shr (16 - 8 * c)) and 0xFF) / 255f } } }

    private fun alfa(b: Bitmap, n: Int): FloatArray { val px = puntos(b, n); return FloatArray(n * n) { (px[it] ushr 24) / 255f } }
}
