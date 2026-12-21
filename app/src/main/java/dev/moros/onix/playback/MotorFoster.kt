package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Se calcula en el servicio, fuera del hilo de audio. Las ganancias son lineales. */
internal class CurvaFoster(
    nivelesDb: List<Float>,
    previoDb: Float,
    graves: Float,
    amplitud: Float,
    avanzada: CurvaPro? = null,
    compensar: Boolean = false,
) {
    private fun seguro(v: Float, normal: Float, min: Float, max: Float) =
        if (v.isFinite()) v.coerceIn(min, max) else normal

    private fun ganancia(db: Float) = 10.0.pow(db / 20.0).toFloat()

    val pro = avanzada?.let { c -> c.copy(puntos = c.puntos.take(31).map { it.acotada() }) }
        ?.takeIf { it.puntos.any { b -> b.activa && b.db != 0f } }
    private val margen = if (compensar) RespuestaEq(avanzada ?: CurvaPro(5, frecuencias.mapIndexed { i, hz ->
        BandaPro(hz, nivelesDb.getOrElse(i) { 0f }, 0.85f)
    })).margen() else 0f
    val previo = ganancia(seguro(previoDb, 0f, -12f, 0f) - margen)
    val bajo = seguro(graves, 0f, 0f, 1f)
    val ancho = seguro(amplitud, 1f, 0f, 2f)
    val bandas = FloatArray(frecuencias.size) { i ->
        if (avanzada != null) 0f else ganancia(seguro(nivelesDb.getOrElse(i) { 0f }, 0f, -12f, 12f)) - 1f
    }
    val plana = pro == null && previo == 1f && bajo == 0f && ancho == 1f && bandas.all { it == 0f }

    companion object {
        val frecuencias = listOf(60, 230, 910, 3600, 14000)
        val neutra = CurvaFoster(emptyList(), 0f, 0f, 1f)
    }
}

/**
 * Una instancia por salida de Media3. Trabaja en unidades PCM y conserva decimales
 * hasta la salida. No comparte memoria de filtros entre las dos pistas de Automix.
 */
internal class MotorFoster(frecuencia: Int) {
    // Pasabanda de pico unitario. Sumamos una fracción de su salida a la señal seca.
    // La frecuencia y los polos son fijos, solo se interpola la ganancia al mover la barra.
    private class Banda(hz: Int, frecuencia: Int) {
        private val util = hz * 2 < frecuencia
        private val w = if (util) 2.0 * PI * hz / frecuencia else 0.0
        private val alfa = sin(w) / (2.0 * 0.85)
        private val b = alfa / (1.0 + alfa)
        private val a1 = 2.0 * cos(w) / (1.0 + alfa)
        private val a2 = (alfa - 1.0) / (1.0 + alfa)
        private var i1 = 0.0
        private var i2 = 0.0
        private var d1 = 0.0
        private var d2 = 0.0
        var nivel = 0f
        var paso = 0f

        fun izquierda(x: Float): Float {
            val y = b * x + i1
            i1 = a1 * y + i2
            i2 = a2 * y - b * x
            return x + nivel * y.toFloat()
        }

        fun derecha(x: Float): Float {
            val y = b * x + d1
            d1 = a1 * y + d2
            d2 = a2 * y - b * x
            return x + nivel * y.toFloat()
        }

        fun limpiar() {
            i1 = 0.0
            i2 = 0.0
            d1 = 0.0
            d2 = 0.0
        }
    }

    private val bandas = Array(CurvaFoster.frecuencias.size) { Banda(CurvaFoster.frecuencias[it], frecuencia) }
    private val filtros = FiltrosFoster(frecuencia)
    private val rampa = (frecuencia * 0.020).roundToInt().coerceAtLeast(1)
    private val pasoBajo = (1.0 - exp(-2.0 * PI * 110.0 / frecuencia)).toFloat()
    private val soltar = (1.0 - exp(-1.0 / (0.100 * frecuencia))).toFloat()
    private var destino = CurvaFoster.neutra
    private var faltan = 0
    private var previo = 1f
    private var bajo = 0f
    private var ancho = 1f
    private var pasoPrevio = 0f
    private var pasoGraves = 0f
    private var pasoAncho = 0f
    private var graveI = 0f
    private var graveD = 0f
    private var envolvente = 0f
    private var ganancia = 1f

    var izquierda = 0f
        private set
    var derecha = 0f
        private set

    val activo: Boolean get() = faltan > 0 || !destino.plana

    /** Una vez por bloque. Con la curva plana y sin transición se omite todo el cálculo. */
    fun ajustar(curva: CurvaFoster) {
        filtros.ajustar(curva.pro)
        if (destino === curva) return
        val estabaActivo = activo
        destino = curva
        if (!estabaActivo && curva.plana) return
        faltan = rampa
        pasoPrevio = (curva.previo - previo) / rampa
        pasoGraves = (curva.bajo - bajo) / rampa
        pasoAncho = (curva.ancho - ancho) / rampa
        for (i in bandas.indices) bandas[i].paso = (curva.bandas[i] - bandas[i].nivel) / rampa
    }

    private fun avanzar() {
        faltan--
        if (faltan == 0) {
            previo = destino.previo
            bajo = destino.bajo
            ancho = destino.ancho
            for (i in bandas.indices) bandas[i].nivel = destino.bandas[i]
            if (destino.plana) {
                filtros.limpiar()
                for (banda in bandas) banda.limpiar()
                graveI = 0f
                graveD = 0f
                envolvente = 0f
                ganancia = 1f
            }
        } else {
            previo += pasoPrevio
            bajo += pasoGraves
            ancho += pasoAncho
            for (banda in bandas) banda.nivel += banda.paso
        }
    }

    fun procesar(l: Float, r: Float) {
        if (faltan > 0) avanzar()
        if (!activo) {
            izquierda = l
            derecha = r
            return
        }
        var i = l * previo
        var d = r * previo
        for (banda in bandas) {
            i = banda.izquierda(i)
            d = banda.derecha(d)
        }

        if (filtros.activo) {
            filtros.procesar(i, d)
            i = filtros.izq
            d = filtros.der
        }
        // El refuerzo disminuye cuando la pista ya trae graves intensos.
        graveI += pasoBajo * (i - graveI)
        graveD += pasoBajo * (d - graveD)
        val fuerza = max(abs(graveI), abs(graveD))
        envolvente = max(fuerza, envolvente * (1f - soltar))
        val refuerzo = bajo * (1f - envolvente / 24576f).coerceIn(0f, 1f)
        i += refuerzo * graveI
        d += refuerzo * graveD

        // Mid/Side. El centro, incluyendo una voz centrada, queda intacto.
        val diferencia = (i - d) * (ancho - 1f) * 0.5f
        i += diferencia
        d -= diferencia

        // Limitador de picos de muestra, enlazado para no mover el centro estéreo.
        // Ataque inmediato y recuperación gradual. No añade retardo ni sube el volumen.
        val pico = max(abs(i), abs(d))
        val techo = if (pico > 32767f) 32767f / pico else 1f
        ganancia = min(techo, ganancia + (1f - ganancia) * soltar)
        // Al desactivar en un pico, devuelve gradualmente el nivel original aunque
        // el limitador todavía esté recuperándose.
        val mezcla = if (destino.plana) faltan.toFloat() / rampa else 1f
        izquierda = i * ganancia * mezcla + l * (1f - mezcla)
        derecha = d * ganancia * mezcla + r * (1f - mezcla)
    }
}
