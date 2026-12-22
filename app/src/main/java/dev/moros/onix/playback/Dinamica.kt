package dev.moros.onix.playback

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** El compresor del estudio. El umbral se compara con los picos de la señal ya ecualizada. */
@Serializable
data class Compresor(
    val activo: Boolean = false,
    val umbralDb: Float = -18f,
    val proporcion: Float = 3f,
    val ataqueMs: Float = 10f,
    val recuperacionMs: Float = 150f,
) {
    /** Un perfil importado o dañado nunca debe llevar valores que desborden el motor. */
    fun acotado() = copy(
        umbralDb = umbralDb.dentro(UMBRAL, -18f), proporcion = proporcion.dentro(PROPORCION, 3f),
        ataqueMs = ataqueMs.dentro(ATAQUE, 10f), recuperacionMs = recuperacionMs.dentro(RECUPERACION, 150f),
    )

    private fun Float.dentro(r: ClosedFloatingPointRange<Float>, normal: Float) = if (isFinite()) coerceIn(r) else normal

    companion object {
        val UMBRAL = -48f..0f
        val PROPORCION = 1f..10f
        val ATAQUE = 1f..100f
        val RECUPERACION = 40f..1000f
    }
}

/**
 * Modo nocturno: acerca las partes bajitas y las fuertes DENTRO de una canción (el volumen parejo iguala entre
 * canciones). [pendiente] = qué parte de la diferencia se corrige; [sube] y [baja] = lo más que se mueve, en dB;
 * [sobre] = cuántos dB arriba del nivel de la canción empieza a contener los golpes; [bajito] = cuánto queda del
 * Volumen bajito, que ya realza los graves cuando escuchas quedito: juntos y completos retumbarían.
 */
internal enum class Nocturno(
    val titulo: String, val pendiente: Float, val sube: Float, val baja: Float,
    val sobre: Float, val proporcion: Float, val bajito: Float,
) {
    APAGADO("Apagado", 0f, 0f, 0f, 0f, 1f, 1f),
    SUAVE("Suave", 0.4f, 5f, 3f, 10f, 2f, 0.8f),
    MEDIO("Medio", 0.6f, 8f, 5f, 8f, 2.5f, 0.6f),
    FUERTE("Fuerte", 0.75f, 11f, 7f, 6f, 3.5f, 0.4f);

    companion object {
        fun de(nivel: Int) = entries.getOrElse(nivel) { APAGADO }
    }
}

/** Cuántos dB baja un compresor de [proporcion] un nivel que está [sobre] dB arriba del umbral, con rodilla suave. */
internal fun reduccionDb(sobre: Float, proporcion: Float, rodilla: Float = 6f): Float {
    val k = 1f - 1f / proporcion
    val medio = rodilla / 2f
    return when {
        sobre <= -medio -> 0f
        sobre >= medio -> k * sobre
        else -> k * (sobre + medio) * (sobre + medio) / (2f * rodilla)
    }
}

/**
 * El compresor y el modo nocturno. Los dos deciden una sola ganancia, igual en ambos canales para no mover el centro.
 *
 * La ganancia se calcula cada [BLOQUE] muestras (0.36 ms) y se interpola: los logaritmos por muestra eran el gasto
 * principal de un compresor y a esa distancia no se distinguen.
 */
internal class Dinamica(private val fs: Int) {
    private val dt = BLOQUE.toFloat() / fs
    private fun coef(segundos: Float) = 1f - exp(-dt / segundos)

    private val kI = PonderacionK(fs)
    private val kD = PonderacionK(fs)
    private val cortoSube = coef(0.4f)
    private val cortoBaja = coef(1.5f)
    private val pronto = coef(0.15f)
    private val nivelBaja = coef(0.3f)
    private val nivelSube = coef(1.5f)
    private val ataqueNoche = coef(0.008f)
    private val sueltaNoche = coef(0.250f)
    private val lento = coef(0.1f)
    private val cambioRef = coef(1f)

    private var noche = Nocturno.APAGADO
    private var pedido: Compresor? = null
    private var comp: Compresor? = null
    private var ataque = 0f
    private var suelta = 0f
    private var referencia = Float.NaN

    private var n = 0
    private var energia = 0.0
    private var pico = 0f
    private var ganancia = 1f
    private var paso = 0f

    // Nocturno: sonoridad de los últimos segundos y la de la canción (medida antes o aprendida al sonar).
    private var corto = ENERGIA_NORMAL
    private var reciente = ENERGIA_NORMAL
    private var media = ENERGIA_NORMAL
    private var pesoMedia = 3f
    private var ref = Float.NaN
    private var nivel = 0f
    private var rebajaNoche = 0f

    // Compresor: lo que baja y lo que se devuelve para que no parezca otro volumen.
    private var rebaja = 0f
    private var promedio = 0f
    private var pesoPromedio = 2f
    private var devuelve = 0f

    var izquierda = 0f
        private set
    var derecha = 0f
        private set

    /** dB que está moviendo ahora mismo (negativo = baja). Para el medidor del estudio. */
    var movimientoDb = 0f
        private set

    private val pedida get() = noche != Nocturno.APAGADO || comp != null
    /** Sigue activa al apagarla hasta que la ganancia regresa a cero: quitarla de golpe se oiría. */
    val activa: Boolean get() = pedida || abs(movimientoDb) > 0.02f

    fun configurar(nivelNoche: Nocturno, compresor: Compresor?, referenciaLufs: Float) {
        referencia = referenciaLufs
        noche = nivelNoche
        if (compresor === pedido) return
        pedido = compresor
        val nuevo = compresor?.takeIf { it.activo }?.acotado()
        val antes = comp
        comp = nuevo
        if (nuevo == null) return
        ataque = coef(nuevo.ataqueMs / 1000f)
        suelta = coef(nuevo.recuperacionMs / 1000f)
        // Arranca de lo que bajaría un pasaje fuerte, y mientras suena lo corrige con lo que de verdad baja.
        promedio = min(reduccionDb(PICO_NORMAL - nuevo.umbralDb, nuevo.proporcion), MAX_DEVUELVE)
        pesoPromedio = 2f
        if (antes == null) {
            // Recién prendido o tras un salto: empieza ya compensado, sin un bajón de volumen.
            rebaja = promedio
            devuelve = promedio
        }
    }

    fun limpiar() {
        kI.limpiar(); kD.limpiar()
        n = 0; energia = 0.0; pico = 0f; ganancia = 1f; paso = 0f
        corto = ENERGIA_NORMAL; reciente = ENERGIA_NORMAL; media = ENERGIA_NORMAL; pesoMedia = 3f; ref = Float.NaN
        nivel = 0f; rebajaNoche = 0f; rebaja = 0f; devuelve = 0f; movimientoDb = 0f
        noche = Nocturno.APAGADO; pedido = null; comp = null
    }

    /** [l], [r] = la grabación tal cual (de ahí sale qué tan fuerte va); [i], [d] = lo ya ecualizado, que se ajusta. */
    fun procesar(l: Float, r: Float, i: Float, d: Float) {
        if (noche != Nocturno.APAGADO) {
            val a = kI.aplicar(l)
            val b = kD.aplicar(r)
            energia += a * a + b * b
        }
        val p = max(abs(i), abs(d))
        if (p > pico) pico = p
        ganancia += paso
        izquierda = i * ganancia
        derecha = d * ganancia
        if (++n == BLOQUE) calcular()
    }

    private fun sonoridad(e: Double) = (-0.691 + 10 * log10(max(e, 1e-3) / ESCALA)).toFloat()

    private fun nivelar() {
        if (noche == Nocturno.APAGADO) {
            nivel -= lento * nivel
            return
        }
        val e = energia / BLOQUE
        corto += (e - corto) * (if (e > corto) cortoSube else cortoBaja)
        reciente += (e - reciente) * pronto
        val ahora = sonoridad(corto)
        if (!referencia.isFinite() && ahora > -60f && ahora > sonoridad(media) - 20f) {
            pesoMedia = min(pesoMedia + dt, 60f)
            media += (e - media) * dt / pesoMedia
        }
        val meta = if (referencia.isFinite()) referencia else sonoridad(media)
        ref = if (ref.isFinite()) ref + (meta - ref) * cambioRef else meta
        val falta = ref - ahora
        // 2 dB sin tocar: el vaivén normal de una canción no debe mover el volumen.
        val libre = (abs(falta) - 2f).coerceAtLeast(0f) * noche.pendiente
        val objetivo = if (falta > 0f) {
            // Un final que se apaga o un silencio no se levantan: solo subiría el ruido. Se decide con lo último que sonó,
            // porque [corto] tarda varios segundos en enterarse de que ya no hay música.
            min(noche.sube, libre) * ((44f - (ref - sonoridad(reciente))) / 20f).coerceIn(0f, 1f)
        } else -min(noche.baja, libre)
        nivel += (objetivo - nivel) * (if (objetivo < nivel) nivelBaja else nivelSube)
    }

    private fun calcular() {
        nivelar()
        val db = 20f * log10(max(pico, 1f) / 32768f) + nivel
        val deNoche = if (noche != Nocturno.APAGADO && ref.isFinite()) reduccionDb(db - ref - noche.sobre, noche.proporcion) else 0f
        rebajaNoche += (deNoche - rebajaNoche) * (if (deNoche > rebajaNoche) ataqueNoche else sueltaNoche)
        val c = comp
        if (c != null) {
            val nivelEntrada = db - rebajaNoche
            val meta = reduccionDb(nivelEntrada - c.umbralDb, c.proporcion)
            rebaja += (meta - rebaja) * (if (meta > rebaja) ataque else suelta)
            // Lo fuerte pesa más, igual que en el oído: un silencio no debe cambiar lo que se devuelve.
            val peso = 10f.pow((nivelEntrada.coerceAtMost(0f)) / 10f)
            if (peso > 0.001f) {
                pesoPromedio = min(pesoPromedio + dt * peso, 30f)
                promedio += (rebaja - promedio) * dt * peso / pesoPromedio
            }
            devuelve += (min(promedio, MAX_DEVUELVE) - devuelve) * lento
        } else {
            rebaja -= lento * rebaja
            devuelve -= lento * devuelve
        }
        movimientoDb = nivel - rebajaNoche - rebaja + devuelve
        paso = (10f.pow(movimientoDb / 20f) - ganancia) / BLOQUE
        n = 0
        energia = 0.0
        pico = 0f
    }

    private companion object {
        const val BLOQUE = 16
        /** Energía de un tono a plena escala, para medir en LUFS lo que viene en unidades PCM. */
        const val ESCALA = 32768.0 * 32768.0
        /** −14 LUFS: de donde se parte mientras no se sabe cómo suena la canción. */
        val ENERGIA_NORMAL = ESCALA * 10.0.pow((-14.0 + 0.691) / 10)
        /** Pico típico de una canción de hoy con el margen del ecualizador. */
        const val PICO_NORMAL = -6f
        const val MAX_DEVUELVE = 24f
    }
}
