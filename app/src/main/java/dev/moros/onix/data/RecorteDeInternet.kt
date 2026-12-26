package dev.moros.onix.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * El servidor que recorta portadas mucho mejor que el celular. Es una mejora, nunca un requisito: si no hay internet, si está apagado o si tarda, se usa lo
 * que hizo el celular. Solo salen portadas originales (la dirección de la de internet, o la imagen que trae el archivo); una foto que puso la persona, nunca.
 */
internal object RecorteDeInternet {
    private const val SERVIDOR = "https://foster-recorte.morosskotadi666.workers.dev/recorte"
    private const val LADO = 800
    /** El servidor busca él mismo las portadas de estos lugares, y así una que ya recortó para alguien sale al instante. */
    private val DE_DONDE = Regex("^https://(lh\\d\\.googleusercontent|yt\\d\\.(googleusercontent|ggpht)|i\\d?\\.ytimg|is\\d-ssl\\.mzstatic)\\.com/.*")
    private const val EN_MEMORIA = 6
    private const val DESCANSO_MS = 10 * 60_000L

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Lo pedido sigue aunque quien lo pidió se canse de esperar: la siguiente vez ya está. Se guarda como llegó, que pesa 30 KB y no 2 MB. */
    private val pedidos = object : LinkedHashMap<String, Deferred<ByteArray?>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Deferred<ByteArray?>>) = size > EN_MEMORIA && eldest.value.isCompleted
    }
    /** Las que no se pudieron y desde cuándo se puede volver a pedir. */
    private val esperan = HashMap<String, Long>()
    @Volatile private var descansaHasta = 0L

    // Para el diagnóstico.
    @Volatile private var van = 0
    @Volatile private var falla: String? = null
    fun resumen(): String? = listOfNotNull(if (van > 0) "$van de internet" else null, falla?.let { "internet: $it" }).joinToString(" · ").ifEmpty { null }

    fun puede(context: Context, clave: String): Boolean {
        val ahora = SystemClock.elapsedRealtime()
        return Servicio.RECORTES.activo && ahora >= descansaHasta && synchronized(pedidos) { ahora >= (esperan[clave] ?: 0L) } && hayInternet(context)
    }

    /** Pide el recorte de la portada original de [uri] sin esperarlo. [clave] = cómo se reconoce esa portada ([Recortes]). */
    fun pedir(context: Context, uri: Uri, clave: String): Deferred<ByteArray?> = synchronized(pedidos) {
        pedidos[clave]?.takeIf { !it.isCompleted || it.sirvio } ?: alcance.async { traer(context.applicationContext, uri, clave) }.also { pedidos[clave] = it }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val Deferred<ByteArray?>.sirvio: Boolean get() = isCompleted && getCompletionExceptionOrNull() == null && getCompleted() != null

    /** Espera a lo pedido, cuando mucho [ms]. null = no llegó, no se pudo o es de otra foto. */
    suspend fun esperar(pedido: Deferred<ByteArray?>, cuadro: Bitmap, ms: Long): Bitmap? {
        val bytes = withTimeoutOrNull(ms) { pedido.await() } ?: return null
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (b.width != b.height || !SiluetaDeInternet.esLaMisma(chica(b), chica(cuadro))) { falla = "llegó otra foto"; return null }
        van++
        return b
    }

    private fun chica(b: Bitmap) = IntArray(32 * 32).also { Bitmap.createScaledBitmap(b, 32, 32, true).getPixels(it, 0, 32, 0, 0, 32, 32) }

    private suspend fun traer(context: Context, uri: Uri, clave: String): ByteArray? {
        try {
            Servicio.RECORTES.exigir()
            val direccion = Remotas.portadaDe(uri)
            if (direccion != null && DE_DONDE.matches(direccion)) return leer("$SERVIDOR?u=${URLEncoder.encode(direccion, "UTF-8")}", null, clave)
            // La imagen se lee aquí del archivo y no se recibe de quien la enseña: así no hay forma de que salga una foto que puso la persona.
            val foto = Artwork.original(context, uri, LADO)?.asAndroidBitmap() ?: return null
            val bytes = ByteArrayOutputStream().also { Recortes.cuadrada(foto, LADO).compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
            return leer(SERVIDOR, bytes, clave)
        } catch (x: IOException) {
            anotar(clave, x.javaClass.simpleName)
        } catch (x: RuntimeException) {
            anotar(clave, "${x.javaClass.simpleName}: ${x.message?.take(80)}")
        }
        return null
    }

    private fun leer(url: String, manda: ByteArray?, clave: String): ByteArray? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", agenteOnix)
            if (manda != null) { requestMethod = "POST"; doOutput = true; setFixedLengthStreamingMode(manda.size); setRequestProperty("Content-Type", "image/jpeg") }
        }
        try {
            manda?.let { b -> c.outputStream.use { it.write(b) } }
            val codigo = c.responseCode
            if (codigo == 200) { falla = null; return c.inputStream.use { it.readBytes() } }
            // Se acabaron los del mes o van demasiados seguidos: insistir no sirve de nada con ninguna portada.
            if (codigo == 429) descansaHasta = SystemClock.elapsedRealtime() + DESCANSO_MS
            anotar(clave, "contestó $codigo", if (codigo in 400..499) 24 * 60 * 60_000L else DESCANSO_MS)
            return null
        } finally {
            c.disconnect()
        }
    }

    private fun anotar(clave: String, que: String, espera: Long = DESCANSO_MS) {
        falla = que
        synchronized(pedidos) { esperan[clave] = SystemClock.elapsedRealtime() + espera }
    }
}
