package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Un pedazo de una imagen, en sus propios puntos: [lado] de ancho y, si no es cuadrado, [alto]. */
data class Cuadro(val izq: Float, val arriba: Float, val lado: Float, val alto: Float = lado)

/**
 * Qué pedazo de una imagen se usa: su centro (0..1 de cada lado) y qué tan cerca (1 = lo más que cabe). La `forma` es su ancho entre su
 * alto: 1 en una portada; un fondo es más alto que ancho.
 */
@Serializable
data class Encuadre(val x: Float = 0.5f, val y: Float = 0.5f, val zoom: Float = 1f) {
    /** El pedazo que se ve de una imagen de [ancho] × [alto]. Nunca se sale de ella. */
    fun cuadro(ancho: Int, alto: Int, forma: Float = 1f): Cuadro {
        val w = minOf(ancho.toFloat(), alto * forma) / zoom.coerceIn(1f, ZOOM_MAXIMO)
        val h = minOf(w / forma, alto.toFloat())
        return Cuadro((x * ancho - w / 2).coerceIn(0f, ancho - w), (y * alto - h / 2).coerceIn(0f, alto - h), w, h)
    }

    /**
     * El dedo arrastró la imagen [dx], [dy] en una vista de [vista] de ancho. El centro se guarda ya dentro de la imagen: si no, al
     * llegar a una orilla había que regresar todo lo jalado de más antes de que se volviera a mover.
     */
    fun movido(dx: Float, dy: Float, vista: Float, ancho: Int, alto: Int, forma: Float = 1f): Encuadre {
        val c = cuadro(ancho, alto, forma)
        val k = c.lado / vista
        return centrado(c.copy(izq = (c.izq - dx * k).coerceIn(0f, ancho - c.lado), arriba = (c.arriba - dy * k).coerceIn(0f, alto - c.alto)), ancho, alto)
    }

    fun conZoom(nuevo: Float, ancho: Int, alto: Int, forma: Float = 1f): Encuadre =
        copy(zoom = nuevo.coerceIn(1f, ZOOM_MAXIMO)).let { it.centrado(it.cuadro(ancho, alto, forma), ancho, alto) }

    private fun centrado(c: Cuadro, ancho: Int, alto: Int) = copy(x = (c.izq + c.lado / 2) / ancho, y = (c.arriba + c.alto / 2) / alto)

    companion object { const val ZOOM_MAXIMO = 4f }
}

/**
 * Lo que pinta el celular en una portada: una escena de Foster o la forma en que se mueve la foto ([cual] es su clave).
 * [colores] = oscuro, color y luz; null en una escena que se quedó con los suyos. [atras] = solo se mueve lo que está detrás de quien sale; [mece] = en «Brillos»,
 * las letras también se mueven y no nada más les pasa la luz. [adrede] = se escogió aunque la portada trae la suya hecha a mano.
 */
@Serializable
data class Dibujo(val cual: String, val colores: List<Int>? = null, val fuerza: Float = 1f, val ritmo: Boolean = true, val atras: Boolean = false, val mece: Boolean = false, val adrede: Boolean = false)

/** Lo que se mueve encima de una portada: un GIF o WebP como llegó (con su [encuadre]), un video ya cortado a cuadro o un [dibujo]. */
@Serializable
data class Viva(val archivo: String = "", val encuadre: Encuadre = Encuadre(), val dibujo: Dibujo? = null) {
    val esVideo: Boolean get() = archivo.endsWith(".mp4")
    /** No se mueve, a propósito: aunque las demás brillen. */
    val quieta: Boolean get() = dibujo?.cual == BrillosElegidos.QUIETA
    /**
     * Le deja su lugar a la hecha a mano, si la hay. Los Brillos se pueden haber guardado en una canción cuando su portada todavía no traía la suya: eso no es haber escogido una
     * sobre la otra, y dejándolos ganar la hecha a mano no salía nunca en esa copia de la canción (la de internet y la descargada guardan cada quien lo suyo).
     */
    val cede: Boolean get() = dibujo != null && dibujo.cual == BrillosElegidos.CLAVE && !dibujo.adrede && dibujo.fuerza == 1f
}

/**
 * Portadas que se mueven. Toda portada propia es siempre una foto fija (`portadas/<nombre>.jpg`), que es la que se ve en listas,
 * mini y notificación; aquí se anota cuáles tienen además algo que se mueve, por el nombre de esa foto. Así una playlist o una
 * canción no cambian de formato, y sin su movimiento se siguen viendo bien. Una canción con su portada original y solo un movimiento
 * no tiene foto propia, pero se anota igual, con el nombre que tendría.
 */
object PortadasVivas {
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var mapa: Map<String, Viva>? = null

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun carpeta(context: Context) = File(context.filesDir, "portadas").apply { mkdirs() }
    private fun indice(context: Context) = File(context.filesDir, "portadas-vivas.json")

    @Synchronized
    private fun todas(context: Context): Map<String, Viva> =
        mapa ?: runCatching { json.decodeFromString<Map<String, Viva>>(indice(context).readText()) }.getOrDefault(emptyMap()).also { mapa = it }

    fun de(context: Context, foto: String?): Viva? = foto?.let { todas(context)[it] }
    fun archivo(context: Context, viva: Viva) = File(carpeta(context), viva.archivo)

    /** null = esa foto ya no se mueve. */
    fun poner(context: Context, foto: String, viva: Viva?) = poner(context, listOf(foto), viva)

    /** La misma animación para varias fotos (todo un álbum) se guarda una sola vez. */
    @Synchronized
    fun poner(context: Context, fotos: Collection<String>, viva: Viva?) {
        val antes = todas(context)
        val ahora = cambiadas(antes, fotos, viva)
        if (ahora == antes) return
        val tmp = File(context.filesDir, "portadas-vivas.json.tmp")
        tmp.writeText(json.encodeToString(ahora))
        tmp.renameTo(indice(context))
        mapa = ahora
        sobrantes(antes, ahora).forEach { File(carpeta(context), it).delete() }
        _version.value++
    }

    internal fun cambiadas(antes: Map<String, Viva>, fotos: Collection<String>, viva: Viva?): Map<String, Viva> =
        if (viva == null) antes - fotos.toSet() else antes + fotos.associateWith { viva }

    /** Los archivos que ya nadie usa: una animación compartida solo se borra con la última foto que la llevaba. */
    internal fun sobrantes(antes: Map<String, Viva>, ahora: Map<String, Viva>): Set<String> =
        antes.values.map { it.archivo }.toSet() - ahora.values.map { it.archivo }.toSet() - ""
}
