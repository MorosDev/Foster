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
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import dev.moros.onix.data.Brillo
import dev.moros.onix.data.Brillos
import dev.moros.onix.data.BrillosElegidos
import dev.moros.onix.data.Capas
import dev.moros.onix.data.CuentasDeBrillos
import dev.moros.onix.data.Dibujo
import dev.moros.onix.data.Escritura
import dev.moros.onix.data.HechaAMano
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
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Las escenas y los movimientos los pinta la tarjeta gráfica con un programa nuestro; Android lo permite desde el 13. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
internal val puedeDibujarse: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Lado con que se pinta cada cosa: se estira a su tamaño. En una escena no se nota; una foto necesita más para no verse blanda. */
internal const val PUNTOS_ESCENA = 480
internal const val PUNTOS_FOTO = 720
/** Las hechas a mano traen muchas piezas: lo que mide la portada en un celular común, y ni uno más. */
internal const val PUNTOS_A_MANO = 640
internal const val PUNTOS_MUESTRA = 160

/** El movimiento que le toca a un dibujo según lo que haya: no todos se pueden en cualquier portada ni en cualquier lugar. */
internal class Papel(val movimiento: Movimiento, /** Va en capas: necesita el recorte. */ val conCapas: Boolean) {
    val conBrillos: Boolean get() = movimiento.tipo == TipoMovimiento.CON_BRILLO
    /** Solo se mueve lo de atrás. */
    val atras: Boolean get() = conCapas && movimiento.tipo == TipoMovimiento.TAMBIEN_ATRAS

    companion object {
        /** [conMarco] = la portada es un cuadro con orillas, del que se puede salir; si llena la pantalla no hay de dónde. */
        fun de(d: Dibujo, capas: Capas?, conMarco: Boolean): Papel? = de(d, hayCapas = capas != null, puedeSalir = conMarco && capas?.puedeSalir == true)

        fun de(d: Dibujo, hayCapas: Boolean, puedeSalir: Boolean): Papel? {
            val m = Movimiento.de(d.cual) ?: return null
            return when {
                // Sin a quién separar, algo que siga moviendo la portada: peor sería que se quedara quieta sin decir por qué.
                m.tipo == TipoMovimiento.CON_FIGURA && !hayCapas -> Papel(Movimiento.RESPIRA, false)
                m == Movimiento.SE_SALE && !puedeSalir -> Papel(Movimiento.PROFUNDIDAD, true)
                m.tipo == TipoMovimiento.CON_FIGURA -> Papel(m, true)
                else -> Papel(m, d.atras && hayCapas && m.tipo == TipoMovimiento.TAMBIEN_ATRAS)
            }
        }
    }
}

/** true si a este dibujo hay que buscarle primero el recorte de la portada. */
internal val Dibujo.pideCapas: Boolean
    get() = Movimiento.de(cual)?.let { it.tipo == TipoMovimiento.CON_FIGURA || atras && it.tipo == TipoMovimiento.TAMBIEN_ATRAS } ?: false

/** true si hay que buscar primero qué brilla en la portada. */
internal val Dibujo.pideBrillos: Boolean get() = Movimiento.de(cual)?.tipo == TipoMovimiento.CON_BRILLO

/** El programa de un [Dibujo] ya armado, con sus colores y su foto puestos. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class Pincel private constructor(
    private val efecto: RuntimeShader, colores: List<Int>, private val foto: Bitmap?, private val capas: Capas?, brillos: Brillos?, cuales: Set<Brillo>, mece: Boolean,
    private val hecha: HechaAMano? = null,
) {
    private val pintura = Paint()
    private var ancho = 0f
    private var alto = 0f

    init {
        listOf("C0", "C1", "C2").forEachIndexed { i, n -> poner(n, *colores[i].enPartes()) }
        capas?.let {
            poner("L", it.cabezaX, it.cabezaY)
            poner("F", if (it.libreIzq) 1f else 0f, if (it.libreDer) 1f else 0f)
            poner("Z", it.crece)
            // Trae números, no colores: ni se corrigen ni se mezclan con los de junto.
            efecto.setInputBuffer("D", BitmapShader(it.lejos, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_NEAREST })
        }
        brillos?.let { b ->
            poner("O", if (mece) 1f else 0f)
            // Sin letras se notaría muy poco: también le pasa la luz por toda ella, más tenue.
            poner("A", if (Brillo.LETRAS in cuales && b.hayLetras) 1f else if (cuales.any(b::hay)) 0.35f else 0f)
            poner("V", *FloatArray(4) { if (Brillo.entries[it] in cuales) 1f else 0f })
            // Los lugares van hacia arriba, como todo en los programas. Las que falten quedan en cero y no se dibujan.
            poner("S", *FloatArray(CuentasDeBrillos.LUCES * 3).also { o ->
                b.luces.forEachIndexed { i, l -> o[i * 3] = l.x; o[i * 3 + 1] = 1f - l.y; o[i * 3 + 2] = l.lado.coerceIn(0.008f, 0.08f) }
            })
            poner("H", *FloatArray(CuentasDeBrillos.LUCES * 3).also { o -> b.colores.forEachIndexed { i, c -> c.enPartes().copyInto(o, i * 3) } })
            poner("N", *FloatArray(CuentasDeBrillos.CRISTALES * 4).also { o ->
                b.cristales.forEachIndexed { i, c -> o[i * 4] = c.x; o[i * 4 + 1] = 1f - c.y; o[i * 4 + 2] = c.radio; o[i * 4 + 3] = c.giro }
            })
            for ((n, m) in listOf("Q" to b.mapa, "G" to b.halo)) {
                efecto.setInputBuffer(n, BitmapShader(m, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
            }
        }
        hecha?.let { h ->
            efecto.setInputBuffer("Q", BitmapShader(h.zonas, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
            // Horas, no colores: ni se corrigen ni se mezclan con las de junto.
            h.horas?.let { efecto.setInputBuffer("W", BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_NEAREST }) }
        }
        pintura.shader = efecto
    }

    private fun Int.enPartes() = floatArrayOf(((this shr 16) and 0xFF) / 255f, ((this shr 8) and 0xFF) / 255f, (this and 0xFF) / 255f)

    private fun poner(nombre: String, vararg v: Float) = efecto.setFloatUniform(nombre, v)

    private fun medir(w: Float, h: Float) {
        if (w == ancho && h == alto) return
        ancho = w
        alto = h
        poner("R", w, h)
        lectura("I", capas?.fondo ?: foto ?: return)
        capas?.let { lectura("P", it.persona) }
        hecha?.fondo?.let { lectura("F", it) }
    }

    /** La foto llena el lugar, recortada al centro, como la portada quieta que tiene debajo. */
    private fun lectura(nombre: String, f: Bitmap) {
        val k = max(ancho / f.width, alto / f.height)
        val lector = BitmapShader(f, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        lector.filterMode = BitmapShader.FILTER_MODE_LINEAR
        lector.setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate((ancho - f.width * k) / 2, (alto - f.height * k) / 2) })
        efecto.setInputShader(nombre, lector)
    }

    private val pluma = FloatArray(3)
    private val chispas = FloatArray(Escritura.CHISPAS * 3)

    /** [golpes] = los que van y [entro] = qué tanto terminó de entrar: solo los usan los que van en capas. [escrito] = los segundos que lleva escribiéndose, si es de esas. */
    fun pintar(
        c: Canvas, w: Float, h: Float, segundos: Float, golpe: Float, fuerza: Float, miraX: Float = 0f, miraY: Float = 0f, golpes: Float = 0f, entro: Float = 1f,
        escrito: Float = YA_ESCRITA,
    ) {
        medir(w, h)
        if (capas != null) {
            poner("X", golpes)
            poner("E", entro)
        }
        if (hecha != null) poner("X", golpes)
        hecha?.escritura?.let {
            it.pluma(escrito, pluma)
            it.chispas(escrito, chispas)
            poner("E", escrito)
            poner("N", *pluma)
            poner("G", *chispas)
        }
        // De pocos dibujos por segundo: todo lo de uno va a la misma hora aunque la pantalla pinte más seguido.
        val dibujos = hecha?.receta?.cuadros ?: 0
        poner("T", if (dibujos > 0) floor(segundos * dibujos + 0.25f) / dibujos else segundos)
        poner("B", golpe)
        poner("K", fuerza)
        poner("M", miraX, miraY)
        c.drawRect(0f, 0f, w, h, pintura)
    }

    companion object {
        /** La hora de una que ya terminó de escribirse. */
        const val YA_ESCRITA = 1_000f

        /** El dibujante de las pruebas es más viejo que el de Android 13 y lee la foto de otra forma; en la app no cambia nada. */
        internal var traducir: (String) -> String = { it }

        /** null si es algo que esta versión no conoce, si le falta la foto o si el celular no acepta el programa. */
        fun de(d: Dibujo, foto: Bitmap?, capas: Capas? = null, conMarco: Boolean = false, brillos: Brillos? = null, cuales: Set<Brillo> = Brillo.entries.toSet()): Pincel? {
            val escena = Escena.de(d.cual)
            val papel = if (escena == null && foto != null) Papel.de(d, capas, conMarco) else null
            if (escena == null && papel == null || papel?.conBrillos == true && brillos == null) return null
            val colores = d.colores?.takeIf { it.size == 3 } ?: escena?.colores ?: SIN_COLOR
            return runCatching {
                Pincel(
                    RuntimeShader(traducir(programa(escena, papel))), colores, foto.takeIf { escena == null }, capas.takeIf { papel?.conCapas == true },
                    brillos.takeIf { papel?.conBrillos == true }, cuales, d.mece,
                )
            }.onFailure { Log.w("Foster", "No se pudo armar el dibujo ${d.cual}", it) }.getOrNull()
        }

        /** El de una portada hecha a mano. */
        fun de(hecha: HechaAMano): Pincel? = runCatching {
            Pincel(RuntimeShader(traducir(programaDePiezas(hecha.receta))), SIN_COLOR, hecha.foto, null, null, emptySet(), false, hecha)
        }.onFailure { Log.w("Foster", "No se pudo armar la portada ${hecha.receta.clave}", it) }.getOrNull()

        internal fun programa(escena: Escena?, papel: Papel?): String = when {
            escena != null -> CABEZA_DE_DIBUJO + escena.codigo + PIE_DE_DIBUJO
            papel == null -> error("sin dibujo")
            papel.conBrillos -> CABEZA_DE_DIBUJO + CABEZA_DE_BRILLO + papel.movimiento.codigo + PIE_DE_FIGURA
            !papel.conCapas -> CABEZA_DE_DIBUJO + papel.movimiento.codigo + PIE_DE_DIBUJO
            papel.atras -> CABEZA_DE_DIBUJO + CABEZA_DE_FIGURA + papel.movimiento.codigo + PIE_DE_ATRAS
            else -> CABEZA_DE_DIBUJO + CABEZA_DE_FIGURA + papel.movimiento.codigo + PIE_DE_FIGURA
        }

        private val SIN_COLOR = listOf(0x141414, 0x6A6E78, 0xF1EBDD)
    }
}

/**
 * [dibujo] en movimiento, llenando su lugar. [foto] = la portada quieta que mueve (una escena no la usa). Se pinta de [puntos] de
 * lado y se estira: a tamaño completo eran cuatro veces más puntos por cuadro para verse igual.
 */
@Composable
internal fun DibujoVivo(
    dibujo: Dibujo, foto: ImageBitmap?, anda: Boolean, puntos: Int, modifier: Modifier = Modifier, cuadros: Int = 30,
    /** Para los que separan a la persona. Quien las tenga las pasa; si no, se ven en su versión de foto completa. */
    capas: Capas? = null,
    /** Lo que brilla en [foto], para los que lo necesitan ([Dibujo.pideBrillos]): sin ellos no se dibuja nada. */
    brillos: Brillos? = null,
    /** El cuadro del que se puede salir la persona; null si la portada no tiene orillas. */
    marco: MarcoSuelto? = null,
    /** Los pedazos de [foto], si es una portada hecha a mano. */
    hecha: HechaAMano? = null,
    /** Si es de las que se escriben solas, que empiece por ahí; si no, aparece ya escrita. [alEscribir] = ya va más de la mitad. */
    escribe: Boolean = false, alEscribir: () -> Unit = {},
    alEstar: () -> Unit = {}, golpe: () -> Float = SIN_GOLPE,
) {
    if (!puedeDibujarse) return
    val cuales = if (brillos != null) BrillosElegidos.cuales else emptySet()
    val pincel = remember(dibujo.cual, dibujo.atras, dibujo.mece, dibujo.colores, foto, capas, brillos, cuales, marco != null, hecha) {
        if (hecha != null) Pincel.de(hecha) else Pincel.de(dibujo, foto?.asAndroidBitmap(), capas, marco != null, brillos, cuales)
    } ?: return
    val papel = remember(dibujo.cual, dibujo.atras, capas, marco != null) { Papel.de(dibujo, capas, marco != null) }
    val seSale = papel?.movimiento == Movimiento.SE_SALE
    // No empieza de cero: al volver a abrir el reproductor el mar no arranca siempre en la misma ola.
    val segundos = remember { mutableFloatStateOf(3f + SystemClock.uptimeMillis() % 600_000 / 1000f) }
    val mueve = anda && !quieto()
    val mira = if (papel?.movimiento in INCLINAN) rememberInclinacion(mueve) else null
    val golpeAhora by rememberUpdatedState(golpe)
    val ultimo = remember { FloatArray(1) }
    val cuenta = remember { CuentaDeGolpes() }
    // Se sale una sola vez, ya que lo de abajo quedó tapado.
    val sinAnimar = quieto()
    val entro = remember(seSale) { mutableFloatStateOf(if (seSale) 0f else 1f) }
    if (seSale && marco != null) {
        LaunchedEffect(entro) {
            delay(ESPERA_ENTRAR)
            animate(0f, 1f, animationSpec = if (sinAnimar) snap() else tween(900, easing = SALIR_DEL_MARCO)) { v, _ -> entro.floatValue = v; marco.fuera = v }
        }
        DisposableEffect(marco) { onDispose { marco.fuera = 0f } }
    }
    // De una caricatura, cada paso es un dibujo completo: contando el tiempo de verdad, unos durarían el doble que otros.
    val dibujos = hecha?.receta?.cuadros ?: 0
    val pasos = if (dibujos > 0) 30 / ((29 + dibujos) / dibujos) else cuadros
    val fin = hecha?.escritura?.fin ?: 0f
    val escrito = remember(hecha) { mutableFloatStateOf(if (escribe && fin > 0f && !sinAnimar) 0f else Pincel.YA_ESCRITA) }
    val yaVaAlaMitad by rememberUpdatedState(alEscribir)
    LaunchedEffect(escrito, sinAnimar) {
        if (sinAnimar) escrito.floatValue = Pincel.YA_ESCRITA
        // Aparte de lo demás: si pones pausa a media palabra, termina de escribirse. Quieta y a medias se vería descompuesta.
        val listo = fin + Escritura.ACABA
        if (escrito.floatValue < listo) aPasos(cuadros, sigue = { escrito.floatValue < listo }) { ns ->
            val antes = escrito.floatValue
            // Si la app estuvo guardada, sigue donde iba: no brinca lo que faltaba.
            escrito.floatValue = antes + (ns / 1e9f).coerceAtMost(0.1f)
            if (antes < fin / 2 && escrito.floatValue >= fin / 2) yaVaAlaMitad()
        }
        escrito.floatValue = Pincel.YA_ESCRITA
    }
    LaunchedEffect(mueve, pasos, dibujos) {
        if (mueve) aPasos(pasos) { ns ->
            ultimo[0] = golpeAhora()
            cuenta.paso(ultimo[0], ns / 1e9f)
            mira?.paso(ns / 1e9f)
            segundos.floatValue = (segundos.floatValue + if (dibujos > 0) 1f / dibujos else ns / 1e9f).let { if (it > UNA_VUELTA) 0f else it }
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
            val e = entro.floatValue
            drawIntoCanvas { pincel.pintar(it.nativeCanvas, size.width, size.height, t, ultimo[0], dibujo.fuerza, mira?.x ?: 0f, mira?.y ?: 0f, cuenta.van, e, escrito.floatValue) }
        },
    )
}

/** Los que se mueven al inclinar el celular. */
private val INCLINAN = setOf(Movimiento.RELIEVE, Movimiento.PROFUNDIDAD, Movimiento.SE_SALE)

/** Lo que tarda en aparecer encima de la foto quieta, más un respiro: si empezara antes se verían las dos. */
private const val ESPERA_ENTRAR = 420L
private val SALIR_DEL_MARCO = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * El cuadro de una portada mientras la persona se sale de él. [fuera] va de 0 (el cuadro de siempre) a 1: con más de cero, quien dibuja la portada
 * quita la foto quieta y su orilla, porque el cuadro ya es más chico y se verían por detrás.
 */
@Stable
internal class MarcoSuelto { var fuera by mutableFloatStateOf(0f) }

/** La foto quieta debajo de lo que se mueve: se quita mientras la persona está fuera del marco. */
internal fun Modifier.bajoElMarco(marco: MarcoSuelto?): Modifier = if (marco == null) this else graphicsLayer { alpha = if (marco.fuera > 0f) 0f else 1f }

/** Cuántos golpes van, a partir de qué tanto se siente el de ahorita. Si no se sabe el ritmo, van a un paso tranquilo. */
internal class CuentaDeGolpes {
    private var enteros = 0
    private var fase = 0f
    val van: Float get() = enteros + fase

    fun paso(golpe: Float, segundos: Float) {
        if (golpe <= 0.005f) {
            fase += segundos * A_SU_PASO
            if (fase >= 1f) { fase %= 1f; otro() }
            return
        }
        // El golpe se apaga siempre igual: de su fuerza sale por dónde va entre uno y otro.
        val ahora = (-ln(golpe) / 5f).coerceIn(0f, 0.999f)
        // Un pasito para atrás es la hora de la canción que se corrige, no casi un golpe completo.
        if ((ahora - fase + 1f) % 1f > 0.7f) return
        if (ahora < fase) otro()
        fase = ahora
    }

    /** Todo lo que se dibuja con la cuenta se repite cada cuatro: así nunca crece tanto que se le pierdan los decimales. */
    private fun otro() { enteros = if (enteros >= 4_000) enteros % 4 + 1 else enteros + 1 }

    private companion object { const val A_SU_PASO = 1.1f }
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
 * misma que usa el Modo DJ); mientras, o si no tiene uno claro, es cero y lo que se mueve va a su paso. [aprende] false = solo si ya lo sabe.
 */
@Composable
internal fun rememberGolpe(song: Song?, aprende: Boolean = true): () -> Float {
    val context = LocalContext.current
    val version by FichasDj.version.collectAsState()
    val uri = song?.uri?.toString()
    val ritmo = remember(uri, version) { uri?.let { RitmoDeCancion.de(FichasDj.de(it)) } }
    LaunchedEffect(uri, ritmo == null) {
        if (!aprende || song == null || ritmo != null) return@LaunchedEffect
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
