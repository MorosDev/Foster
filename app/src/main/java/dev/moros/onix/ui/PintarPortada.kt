package dev.moros.onix.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.HardwareRenderer
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.ImageReader
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import dev.moros.onix.data.Dibujo
import dev.moros.onix.data.PortadasDePlaylist
import dev.moros.onix.data.PortadasVivas
import dev.moros.onix.data.PrepararPortada
import dev.moros.onix.data.Song
import dev.moros.onix.data.Viva
import dev.moros.onix.playback.AprendizDj
import dev.moros.onix.playback.FichasDj
import dev.moros.onix.playback.LocalPosicion
import dev.moros.onix.playback.RitmoDeCancion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Las escenas y los movimientos los pinta la tarjeta gráfica con un programa nuestro; Android lo permite desde el 13. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
internal val puedeDibujarse: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Lado con que se pinta cada cosa: se estira a su tamaño. En una escena no se nota; una foto necesita más para no verse blanda. */
internal const val PUNTOS_ESCENA = 480
internal const val PUNTOS_FOTO = 720
internal const val PUNTOS_MUESTRA = 160

/** El programa de un [Dibujo] ya armado, con sus colores y su foto puestos. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class Pincel private constructor(private val efecto: RuntimeShader, colores: List<Int>, private val foto: Bitmap?) {
    private val pintura = Paint()
    private var ancho = 0f
    private var alto = 0f

    init {
        listOf("C0", "C1", "C2").forEachIndexed { i, n ->
            val c = colores[i]
            poner(n, ((c shr 16) and 0xFF) / 255f, ((c shr 8) and 0xFF) / 255f, (c and 0xFF) / 255f)
        }
        pintura.shader = efecto
    }

    private fun poner(nombre: String, vararg v: Float) = efecto.setFloatUniform(nombre, v)

    private fun medir(w: Float, h: Float) {
        if (w == ancho && h == alto) return
        ancho = w
        alto = h
        poner("R", w, h)
        val f = foto ?: return
        // La foto llena el lugar, recortada al centro, como la portada quieta que tiene debajo.
        val k = max(w / f.width, h / f.height)
        val lector = BitmapShader(f, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        lector.filterMode = BitmapShader.FILTER_MODE_LINEAR
        lector.setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate((w - f.width * k) / 2, (h - f.height * k) / 2) })
        efecto.setInputShader("I", lector)
    }

    fun pintar(c: Canvas, w: Float, h: Float, segundos: Float, golpe: Float, fuerza: Float, miraX: Float = 0f, miraY: Float = 0f) {
        medir(w, h)
        poner("T", segundos)
        poner("B", golpe)
        poner("K", fuerza)
        poner("M", miraX, miraY)
        c.drawRect(0f, 0f, w, h, pintura)
    }

    companion object {
        /** El dibujante de las pruebas es más viejo que el de Android 13 y lee la foto de otra forma; en la app no cambia nada. */
        internal var traducir: (String) -> String = { it }

        /** null si es algo que esta versión no conoce, si le falta la foto o si el celular no acepta el programa. */
        fun de(d: Dibujo, foto: Bitmap?): Pincel? {
            val escena = Escena.de(d.cual)
            val movimiento = Movimiento.de(d.cual)
            if (escena == null && (movimiento == null || foto == null)) return null
            val codigo = escena?.codigo ?: movimiento?.codigo ?: return null
            val colores = d.colores?.takeIf { it.size == 3 } ?: escena?.colores ?: SIN_COLOR
            return runCatching {
                Pincel(RuntimeShader(traducir(CABEZA_DE_DIBUJO + codigo + PIE_DE_DIBUJO)), colores, foto.takeIf { escena == null })
            }.onFailure { Log.w("Foster", "No se pudo armar el dibujo ${d.cual}", it) }.getOrNull()
        }

        private val SIN_COLOR = listOf(0x141416, 0x6A6E78, 0xF1EBDD)
    }
}

/**
 * [dibujo] en movimiento, llenando su lugar. [foto] = la portada quieta que mueve (una escena no la usa). Se pinta de [puntos] de
 * lado y se estira: a tamaño completo eran cuatro veces más puntos por cuadro para verse igual.
 */
@Composable
internal fun DibujoVivo(
    dibujo: Dibujo, foto: ImageBitmap?, anda: Boolean, puntos: Int, modifier: Modifier = Modifier, cuadros: Int = 30,
    alEstar: () -> Unit = {}, golpe: () -> Float = SIN_GOLPE,
) {
    if (!puedeDibujarse) return
    val pincel = remember(dibujo.cual, dibujo.colores, foto) { Pincel.de(dibujo, foto?.asAndroidBitmap()) } ?: return
    // No empieza de cero: al volver a abrir el reproductor el mar no arranca siempre en la misma ola.
    val segundos = remember { mutableFloatStateOf(3f + SystemClock.uptimeMillis() % 600_000 / 1000f) }
    val mueve = anda && !quieto()
    val mira = if (dibujo.cual == Movimiento.RELIEVE.clave) rememberInclinacion(mueve) else null
    val golpeAhora by rememberUpdatedState(golpe)
    val ultimo = remember { FloatArray(1) }
    LaunchedEffect(mueve, cuadros) {
        if (mueve) aPasos(cuadros) { ns ->
            ultimo[0] = golpeAhora()
            mira?.paso(ns / 1e9f)
            segundos.floatValue = (segundos.floatValue + ns / 1e9f).let { if (it > UNA_VUELTA) 0f else it }
        }
    }
    LaunchedEffect(pincel) { alEstar() }
    Box(
        modifier.layout { m, c ->
            val w = c.maxWidth
            val h = c.maxHeight
            val k = (max(w, h).toFloat() / puntos).coerceAtLeast(1f)
            val chico = Constraints.fixed((w / k).roundToInt().coerceAtLeast(1), (h / k).roundToInt().coerceAtLeast(1))
            val p = m.measure(chico)
            layout(w, h) {
                p.placeWithLayer(0, 0) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = w.toFloat() / chico.maxWidth
                    scaleY = h.toFloat() / chico.maxHeight
                    // En su propia hoja: si no, se vuelve a pintar completo cada vez que algo más cambia en la pantalla.
                    compositingStrategy = CompositingStrategy.Offscreen
                    clip = true
                }
            }
        }.drawBehind {
            val t = segundos.floatValue
            drawIntoCanvas { pincel.pintar(it.nativeCanvas, size.width, size.height, t, ultimo[0], dibujo.fuerza, mira?.x ?: 0f, mira?.y ?: 0f) }
        },
    )
}

/** Después de dos horas vuelve a empezar: con números más grandes los pasos entre cuadros se empiezan a notar. */
private const val UNA_VUELTA = 7_200f

internal val SIN_GOLPE: () -> Float = { 0f }

/**
 * Una escena quieta, para la foto que se ve en listas, mini y notificación. Pasa por la tarjeta gráfica: Android no deja pintar
 * estos programas en una imagen normal. Lanza si el celular no pudo.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun fotoDeEscena(d: Dibujo, lado: Int): Bitmap {
    val pincel = requireNotNull(Pincel.de(d, null))
    val hoja = RenderNode("escena").apply { setPosition(0, 0, lado, lado) }
    pincel.pintar(hoja.beginRecording(), lado.toFloat(), lado.toFloat(), MOMENTO_DE_FOTO, 0f, d.fuerza)
    hoja.endRecording()
    val lector = ImageReader.newInstance(lado, lado, PixelFormat.RGBA_8888, 1)
    val pintor = HardwareRenderer()
    try {
        pintor.setSurface(lector.surface)
        pintor.setContentRoot(hoja)
        pintor.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        lector.acquireNextImage().use { imagen ->
            val plano = imagen.planes[0]
            // Renglón por renglón: cada uno puede traer puntos de relleno al final, y el último a veces no los trae.
            val puntos = ByteBuffer.allocate(lado * lado * 4)
            val renglon = ByteArray(lado * 4)
            for (y in 0 until lado) {
                plano.buffer.position(y * plano.rowStride)
                plano.buffer.get(renglon)
                puntos.put(renglon)
            }
            puntos.rewind()
            return Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(puntos) }
        }
    } finally {
        pintor.destroy()
        lector.close()
    }
}

/** Una escena, con sus colores, como portada de una playlist: guarda su foto con su movimiento y devuelve su nombre. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal suspend fun portadaDeEscena(context: Context, escena: Escena, playlistId: String): String = withContext(Dispatchers.IO) {
    val d = Dibujo(escena.clave, ritmo = false)
    val nombre = PortadasDePlaylist.nombreNuevo(playlistId)
    val foto = PrepararPortada.guardada(context, fotoDeEscena(d, 800))
    foto.copyTo(PortadasDePlaylist.archivo(context, nombre), overwrite = true)
    foto.delete()
    PortadasVivas.poner(context, nombre, Viva(dibujo = d))
    nombre
}

/** El segundo que mejor les queda quietas a las ocho. */
private const val MOMENTO_DE_FOTO = 9f

/** Hacia dónde se inclina el celular (−1 a 1 por lado), contra como lo vienes agarrando. Sin ese sensor, se mece solo. */
internal class Inclinacion(private val conSensor: Boolean) : SensorEventListener {
    var x = 0f
        private set
    var y = 0f
        private set
    private var metaX = 0f
    private var metaY = 0f
    private var reposo: FloatArray? = null
    private var van = 0f

    override fun onSensorChanged(e: SensorEvent) = leer(e.values[0], e.values[1])

    fun leer(ax: Float, ay: Float) {
        val r = reposo ?: floatArrayOf(ax, ay).also { reposo = it }
        // El reposo te va siguiendo: si te acuestas con el celular, en unos segundos la portada vuelve a quedar derecha.
        r[0] += (ax - r[0]) * 0.02f
        r[1] += (ay - r[1]) * 0.02f
        metaX = ((ax - r[0]) / 4f).coerceIn(-1f, 1f)
        metaY = ((ay - r[1]) / 4f).coerceIn(-1f, 1f)
    }

    /** Un cuadro después. El sensor llega a brincos y a su paso: aquí se vuelve un movimiento. */
    fun paso(segundos: Float) {
        van += segundos
        if (!conSensor) {
            metaX = sin(van * 0.9f) * 0.8f
            metaY = cos(van * 0.7f) * 0.6f
        }
        val k = (segundos * 7f).coerceIn(0f, 1f)
        x += (metaX - x) * k
        y += (metaY - y) * k
    }

    override fun onAccuracyChanged(s: Sensor?, precision: Int) = Unit
}

@Composable
private fun rememberInclinacion(activa: Boolean): Inclinacion {
    val context = LocalContext.current
    val sensores = remember { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val sensor = remember { sensores?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val mira = remember { Inclinacion(conSensor = sensor != null) }
    DisposableEffect(activa) {
        if (activa && sensor != null) sensores?.registerListener(mira, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sensores?.unregisterListener(mira) }
    }
    return mira
}

/**
 * El golpe de [song] mientras suena, para leerlo en cada cuadro. Si Foster todavía no conoce su ritmo lo aprende de una oída (la
 * misma que usa el Modo DJ); mientras, o si no tiene uno claro, es cero y lo que se mueve va a su paso.
 */
@Composable
internal fun rememberGolpe(song: Song?): () -> Float {
    val context = LocalContext.current
    val version by FichasDj.version.collectAsState()
    val uri = song?.uri?.toString()
    val ritmo = remember(uri, version) { uri?.let { RitmoDeCancion.de(FichasDj.de(it)) } }
    LaunchedEffect(uri, ritmo == null) {
        if (song == null || ritmo != null) return@LaunchedEffect
        // Una de internet solo se puede oír cuando ya terminó de bajar.
        repeat(6) { if (AprendizDj.oirRitmo(context, song)) return@LaunchedEffect else delay(20_000) }
    }
    val posicion = LocalPosicion.current
    val reloj = remember(uri) { RelojDeCancion() }
    LaunchedEffect(posicion, reloj) { posicion.collect { reloj.leer(it, SystemClock.elapsedRealtime()) } }
    val ritmoAhora by rememberUpdatedState(ritmo)
    return remember(reloj) { { ritmoAhora?.golpe(reloj.ahora(SystemClock.elapsedRealtime())) ?: 0f } }
}

/** Por dónde va la canción entre una lectura de la posición y la siguiente (llega cada medio segundo). */
internal class RelojDeCancion {
    private var ms = 0L
    private var cuando = 0L
    private var velocidad = 1.0

    fun leer(posicion: Long, reloj: Long) {
        // La velocidad sale de las propias lecturas: así cuentan igual la que escogiste y la que mueve Automix para empatar.
        val v = (posicion - ms).toDouble() / (reloj - cuando).coerceAtLeast(1)
        velocidad = if (reloj - cuando in 300..1_200 && v in 0.4..2.6) velocidad + (v - velocidad) * 0.4 else 1.0
        ms = posicion
        cuando = reloj
    }

    /** Con lo que tarda el cuadro en llegar a la pantalla; si las lecturas se paran, no sigue de largo. */
    fun ahora(reloj: Long): Double = ms + (reloj - cuando + 30).coerceIn(0, 1_500) * velocidad
}
