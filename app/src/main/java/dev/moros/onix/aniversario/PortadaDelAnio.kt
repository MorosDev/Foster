package dev.moros.onix.aniversario

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import dev.moros.onix.R
import dev.moros.onix.data.Artwork
import dev.moros.onix.data.PortadasDePlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Portada de la playlist "Tu año en Foster": el collage de tus 4 más escuchadas, un velo vino que
 * sube desde abajo, marco fino doble con rombos en las esquinas y "TU AÑO EN · Foster · años" en gótica.
 * Se guarda como las portadas propias de playlist; devuelve su nombre (null si algo falla: queda el collage normal).
 */
suspend fun guardarPortadaDelAnio(context: Context, d: DatosDelAnio, playlistId: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val lado = 800
        val mitad = lado / 2
        val bmp = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF120A0B.toInt())
        // El collage.
        val cuatro = (d.top.mapNotNull { it.song } + d.paraPlaylist).distinctBy { it.id }.take(4)
        cuatro.forEachIndexed { i, s ->
            val img = Artwork.load(context, s.uri, mitad) ?: return@forEachIndexed
            val corto = minOf(img.width, img.height)
            val src = Rect((img.width - corto) / 2, (img.height - corto) / 2, (img.width + corto) / 2, (img.height + corto) / 2)
            val x = (i % 2) * mitad
            val y = (i / 2) * mitad
            c.drawBitmap(img, src, Rect(x, y, x + mitad, y + mitad), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        // Velo: un poco oscuro arriba y vino que se vuelve negro abajo (ahí va el texto).
        c.drawRect(0f, 0f, lado.toFloat(), lado.toFloat(), Paint().apply { color = 0x400A0607 })
        c.drawRect(0f, lado * 0.35f, lado.toFloat(), lado.toFloat(), Paint().apply {
            shader = LinearGradient(0f, lado * 0.35f, 0f, lado.toFloat(), intArrayOf(0x000A0607, 0xB33A0E12.toInt(), 0xF20A0607.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        })
        // Marco doble con rombos.
        val vino = 0xFF7A1E24.toInt()
        val m1 = 20f
        val m2 = 30f
        c.drawRoundRect(RectF(m1, m1, lado - m1, lado - m1), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f; color = vino })
        c.drawRoundRect(RectF(m2, m2, lado - m2, lado - m2), 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = 0xFF4A1A20.toInt() })
        val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A0607.toInt() }
        val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f; color = vino }
        listOf(m1 to m1, lado - m1 to m1, m1 to lado - m1, lado - m1 to lado - m1, lado / 2f to m1, lado / 2f to lado - m1).forEach { (x, y) ->
            val r = 11f
            val p = Path().apply { moveTo(x, y - r); lineTo(x + r, y); lineTo(x, y + r); lineTo(x - r, y); close() }
            c.drawPath(p, relleno)
            c.drawPath(p, borde)
        }
        // El texto.
        val gotica = runCatching { ResourcesCompat.getFont(context, R.font.unifraktur) }.getOrNull() ?: Typeface.SERIF
        val chico = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFBDB0B0.toInt(); textSize = 30f; letterSpacing = 0.35f }
        c.drawText("TU AÑO EN", 64f, lado - 222f, chico)
        c.drawText("Foster", 56f, lado - 96f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFDEDEDE.toInt(); textSize = 150f; typeface = gotica })
        chico.letterSpacing = 0.05f
        chico.textSize = 34f
        c.drawText("${d.desde.year} – ${d.hasta.year}", 64f, lado - 54f, chico)
        val nombre = "$playlistId-anio-${System.currentTimeMillis()}.jpg"
        PortadasDePlaylist.archivo(context, nombre).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()
        nombre
    }.getOrNull()
}
