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
import kotlin.math.sqrt

/** Se calcula en el servicio, fuera del hilo de audio. Las ganancias son lineales. */
internal class CurvaFoster(
    nivelesDb: List<Float>,
    previoDb: Float,
    graves: Float,
    amplitud: Float,
    avanzada: CurvaPro? = null,
    compensar: Boolean = true,
    /** 0–1: cuánto realzar graves y agudos porque el volumen del celular está bajo. */
    bajito: Float = 0f,
    /** 0–1: mezcla de graves entre lados, solo con audífonos. */
    cruce: Float = 0f,
    val nocturno: Nocturno = Nocturno.APAGADO,
    compresor: Compresor? = null,
) {
    val compresor = compresor?.takeIf { it.activo }

    private fun seguro(v: Float, normal: Float, min: Float, max: Float) =
        if (v.isFinite()) v.coerceIn(min, max) else normal

    private fun ganancia(db: Float) = 10.0.pow(db / 20.0).toFloat()

    val pro = avanzada?.let { c -> c.copy(puntos = c.puntos.take(31).map { it.acotada() }) }
        ?.takeIf { it.puntos.any { b -> b.activa && b.db != 0f } }
    val realce = seguro(bajito, 0f, 0f, 1f) * nocturno.bajito
    val cruce = seguro(cruce, 0f, 0f, 1f)
    private val margen = if (compensar) {
        val eq = RespuestaEq(avanzada ?: CurvaPro(5, frecuencias.mapIndexed { i, hz ->
            BandaPro(hz, nivelesDb.getOrElse(i) { 0f }, 0.85f)
        }))
        eq.margen(realce)
    } else 0f
    val previo = ganancia(seguro(previoDb, 0f, -12f, 0f) - margen)
    val bajo = seguro(graves, 0f, 0f, 1f)
    val ancho = seguro(amplitud, 1f, 0f, 2f)
    val bandas = FloatArray(frecuencias.size) { i ->
        if (avanzada != null) 0f else ganancia(seguro(nivelesDb.getOrElse(i) { 0f }, 0f, -12f, 12f)) - 1f
    }
    val clasicas = bandas.any { it != 0f }
    val plana = pro == null && previo == 1f && bajo == 0f && ancho == 1f && !clasicas && realce == 0f && this.cruce == 0f &&
        nocturno == Nocturno.APAGADO && this.compresor == null

    companion object {
        val frecuencias = listOf(60, 230, 910, 3600, 14000)
        val neutra = CurvaFoster(emptyList(), 0f, 0f, 1f)
    }
}

/**
 * Con el volumen bajo el oído pierde graves mucho antes que medios (curvas de igual sonoridad, ISO 226),
 * y algo de agudos. A plena intensidad: estantería de +5 dB en 100 Hz y +2 dB en 10 kHz.
 */
internal object Bajito {
    const val GRAVES_HZ = 100.0
    const val GRAVES_DB = 5.0
    const val AGUDOS_HZ = 10_000.0
    const val AGUDOS_DB = 2.0

    /** Respuesta aproximada (estantería de primer orden) para calcular la reserva sin armar filtros. */
    fun db(hz: Double): Float {
        val g = GRAVES_DB / (1 + (hz / GRAVES_HZ).pow(2))
        val a = AGUDOS_DB / (1 + (AGUDOS_HZ / hz).pow(2))
        return (g + a).toFloat()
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

    /** Biquad en forma directa II transpuesta, con estado independiente por canal. */
    private class Filtro(
        b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double,
    ) {
        private val c0 = b0 / a0
        private val c1 = b1 / a0
        private val c2 = b2 / a0
        private val d1 = a1 / a0
        private val d2 = a2 / a0
        private var s1 = 0.0
        private var s2 = 0.0

        fun aplicar(x: Float): Float {
            val y = c0 * x + s1
            s1 = c1 * x - d1 * y + s2
            s2 = c2 * x - d2 * y
            return y.toFloat()
        }

        fun limpiar() {
            s1 = 0.0
            s2 = 0.0
        }

        companion object {
            // Estantería de graves RBJ, +6 dB a plena intensidad, pendiente S = 1.
            fun graves(fs: Int, hz: Double = 95.0, db: Double = 6.0): Filtro {
                val w = 2 * PI * hz / fs
                val a = 10.0.pow(db / 40)
                val p = a + 1
                val m = a - 1
                val c = cos(w)
                val b = sqrt(2 * a) * sin(w)
                return Filtro(a * (p - m * c + b), 2 * a * (m - p * c), a * (p - m * c - b),
                    p + m * c + b, -2 * (m + p * c), p + m * c - b)
            }

            // Estantería de agudos RBJ, pendiente S = 1.
            fun agudos(fs: Int, hz: Double, db: Double): Filtro {
                val w = 2 * PI * min(hz, fs * 0.45) / fs
                val a = 10.0.pow(db / 40)
                val p = a + 1
                val m = a - 1
                val c = cos(w)
                val b = sqrt(2 * a) * sin(w)
                return Filtro(a * (p + m * c + b), -2 * a * (m + p * c), a * (p + m * c - b),
                    p - m * c + b, 2 * (m - p * c), p - m * c - b)
            }

            // En la máxima apertura, 2 × paso alto vale aproximadamente 1 a 150 Hz.
            fun lateral(fs: Int): Filtro {
                val w = 2 * PI * 200 / fs
                val b = (1 + cos(w)) / 2
                val alfa = sin(w) / sqrt(2.0)
                return Filtro(b, -2 * b, b, 1 + alfa, -2 * cos(w), 1 - alfa)
            }
        }
    }

    private val bandas = Array(CurvaFoster.frecuencias.size) { Banda(CurvaFoster.frecuencias[it], frecuencia) }
    private val filtros = FiltrosFoster(frecuencia)
    private val dinamica = Dinamica(frecuencia)
    val movimientoDb: Float get() = if (activo) dinamica.movimientoDb else 0f
    private val rampa = (frecuencia * 0.020).roundToInt().coerceAtLeast(1)
    private val estanteI = Filtro.graves(frecuencia)
    private val estanteD = Filtro.graves(frecuencia)
    private val lateral = Filtro.lateral(frecuencia)
    private val bajitoGI = Filtro.graves(frecuencia, Bajito.GRAVES_HZ, Bajito.GRAVES_DB)
    private val bajitoGD = Filtro.graves(frecuencia, Bajito.GRAVES_HZ, Bajito.GRAVES_DB)
    private val bajitoAI = Filtro.agudos(frecuencia, Bajito.AGUDOS_HZ, Bajito.AGUDOS_DB)
    private val bajitoAD = Filtro.agudos(frecuencia, Bajito.AGUDOS_HZ, Bajito.AGUDOS_DB)
    // Cruce para audífonos: un paso bajo de un polo a 700 Hz; arriba de eso cada oído ya se oye por separado.
    private val poloCruce = (1.0 - exp(-2.0 * PI * 700.0 / frecuencia)).toFloat()
    private var cruceI = 0f
    private var cruceD = 0f
    private val retencion = (frecuencia * 0.035).roundToInt()
    private val suavizado = (1.0 - exp(-1.0 / (0.008 * frecuencia))).toFloat()
    private val pasoBajo = (1.0 - exp(-2.0 * PI * 110.0 / frecuencia)).toFloat()
    private val soltar = (1.0 - exp(-1.0 / (0.100 * frecuencia))).toFloat()
    private var destino = CurvaFoster.neutra
    private var inicio = true
    private var clasicas = false
    private var faltan = 0
    private var previo = 1f
    private var bajo = 0f
    private var ancho = 1f
    private var realce = 0f
    private var cruce = 0f
    private var pasoRealce = 0f
    private var pasoDeCruce = 0f
    private var pasoPrevio = 0f
    private var pasoGraves = 0f
    private var pasoAncho = 0f
    private var graveI = 0f
    private var graveD = 0f
    private var envolvente = 0f
    private var sostener = 0
    private var intensidad = 1f
    private var ganancia = 1f

    var izquierda = 0f
        private set
    var derecha = 0f
        private set

    val activo: Boolean get() = faltan > 0 || !destino.plana

    /**
     * Una vez por bloque. Con la curva plana y sin transición se omite todo el cálculo. [referencia] = la sonoridad de
     * la canción (LUFS) si ya se conoce: el modo nocturno la usa desde el primer segundo en vez de aprenderla.
     */
    fun ajustar(curva: CurvaFoster, referencia: Float = Float.NaN) {
        dinamica.configurar(curva.nocturno, curva.compresor, referencia)
        // El primer bloque tras un flush ya pertenece a la nueva pista o posición.
        // La rampa solo corresponde a un cambio mientras está sonando.
        if (inicio) {
            inicio = false
            destino = curva
            filtros.iniciar(curva.pro)
            fijar()
            return
        }
        filtros.ajustar(curva.pro)
        if (destino === curva) return
        val estabaActivo = activo
        destino = curva
        if (!estabaActivo && curva.plana) return
        clasicas = clasicas || curva.clasicas
        faltan = rampa
        pasoPrevio = (curva.previo - previo) / rampa
        pasoGraves = (curva.bajo - bajo) / rampa
        pasoAncho = (curva.ancho - ancho) / rampa
        pasoRealce = (curva.realce - realce) / rampa
        pasoDeCruce = (curva.cruce - cruce) / rampa
        for (i in bandas.indices) bandas[i].paso = (curva.bandas[i] - bandas[i].nivel) / rampa
    }

    private fun fijar() {
        previo = destino.previo
        bajo = destino.bajo
        ancho = destino.ancho
        realce = destino.realce
        cruce = destino.cruce
        clasicas = destino.clasicas
        for (i in bandas.indices) {
            bandas[i].nivel = destino.bandas[i]
            if (!clasicas) bandas[i].limpiar()
        }
        if (bajo == 0f) {
            graveI = 0f
            graveD = 0f
            envolvente = 0f
            intensidad = 1f
            sostener = 0
            estanteI.limpiar()
            estanteD.limpiar()
        }
        if (ancho <= 1f) lateral.limpiar()
        if (realce == 0f) {
            bajitoGI.limpiar(); bajitoGD.limpiar(); bajitoAI.limpiar(); bajitoAD.limpiar()
        }
        if (cruce == 0f) {
            cruceI = 0f
            cruceD = 0f
        }
        if (destino.plana) {
            filtros.limpiar()
            dinamica.limpiar()
            ganancia = 1f
        }
    }

    private fun avanzar() {
        faltan--
        if (faltan == 0) {
            fijar()
        } else {
            previo += pasoPrevio
            bajo += pasoGraves
            ancho += pasoAncho
            realce += pasoRealce
            cruce += pasoDeCruce
            if (clasicas) for (banda in bandas) banda.nivel += banda.paso
        }
    }

    fun procesar(l: Float, r: Float, picoReal: Boolean = false) {
        if (faltan > 0) avanzar()
        if (!activo) {
            izquierda = l
            derecha = r
            return
        }
        var i = l * previo
        var d = r * previo
        if (clasicas) for (banda in bandas) {
            i = banda.izquierda(i)
            d = banda.derecha(d)
        }

        if (filtros.activo) {
            filtros.procesar(i, d)
            i = filtros.izq
            d = filtros.der
        }
        if (bajo > 0f) {
            // El detector controla el nivel, pero no se mezcla con la señal. La retención
            // cubre más de medio ciclo a 20 Hz para no modular cada cresta del bajo.
            graveI += pasoBajo * (i - graveI)
            graveD += pasoBajo * (d - graveD)
            val fuerza = max(abs(graveI), abs(graveD))
            if (fuerza >= envolvente) {
                envolvente = fuerza
                sostener = retencion
            } else if (sostener > 0) sostener-- else envolvente *= 1f - soltar
            val objetivo = (1f - envolvente / 24576f).coerceIn(0f, 1f)
            intensidad += suavizado * (objetivo - intensidad)
            val refuerzo = bajo * intensidad
            i += refuerzo * (estanteI.aplicar(i) - i)
            d += refuerzo * (estanteD.aplicar(d) - d)
        }

        if (realce > 0f) {
            i += realce * (bajitoAI.aplicar(bajitoGI.aplicar(i)) - i)
            d += realce * (bajitoAD.aplicar(bajitoGD.aplicar(d)) - d)
        }

        // Solo se filtra el lateral al abrir. El centro no cambia, y 100 % sigue
        // siendo el estéreo original. Por debajo de 100 % se puede llegar a mono.
        if (ancho != 1f) {
            val lado = (i - d) * 0.5f
            val diferencia = if (ancho > 1f) (ancho - 1f) * (2f * lateral.aplicar(lado) - lado)
                else (ancho - 1f) * lado
            i += diferencia
            d -= diferencia
        }

        // Cruce: a cada lado le llega 30 % de la diferencia de graves del otro. Lo que ya está al centro
        // (igual en los dos) no cambia, solo se acercan los graves tocados de un solo lado.
        if (cruce > 0f) {
            cruceI += poloCruce * (i - cruceI)
            cruceD += poloCruce * (d - cruceD)
            val diferencia = 0.3f * cruce * (cruceD - cruceI)
            i += diferencia
            d -= diferencia
        }

        // Después de la curva (para actuar sobre lo que se oye) y antes del limitador, que ataja lo que se devuelva de más.
        if (dinamica.activa) {
            dinamica.procesar(l, r, i, d)
            i = dinamica.izquierda
            d = dinamica.derecha
        }

        // Con anticipación se conserva la señal flotante hasta el limitador final de Balance.
        if (picoReal) {
            ganancia = 1f
            izquierda = i
            derecha = d
            return
        }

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
