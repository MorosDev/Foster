package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln1p
import kotlin.math.round
import kotlin.math.roundToLong
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class PulsoAutomix(
    val periodoMs: Double,
    val referenciaMs: Double,
    val primerGolpeMs: Long,
    val ultimoGolpeMs: Long,
    val confianza: Double = 0.0,
)

internal data class AcentoAutomix(val ms: Long, val fuerza: Float, val percusion: Boolean = false)
internal data class LecturaPulso(val pulso: PulsoAutomix?, val motivoDescarte: String? = null,
    val acentos: List<AcentoAutomix> = emptyList(), val diagnostico: String? = null)

/** Estima el pulso a partir de cambios de energía, con más peso en las frecuencias graves. */
internal class DetectorPulsoAutomix(private val desdeMs: Long, hastaMs: Long) {
    private companion object {
        const val PASO_MS = 10L
        const val MIN_GOLPES = 6
        const val TOLERANCIA = 3.5
    }

    private class Golpe(val cuadro: Int, val peso: Float)
    private class Rejilla(val periodo: Double, val referencia: Double, val calidad: Double)

    private val energia = FloatArray(((hastaMs - desdeMs) / PASO_MS + 1).toInt())
    private val graves = FloatArray(energia.size)

    private val brillo = FloatArray(energia.size)

    fun medir(centroUs: Long, amplitudGrave: Double, amplitudTotal: Double, ataqueAgudo: Double = 0.0) {
        val ms = centroUs / 1_000L
        if (ms < desdeMs) return
        val cuadro = ((ms - desdeMs) / PASO_MS).toInt()
        if (cuadro !in energia.indices || !amplitudGrave.isFinite() || !amplitudTotal.isFinite() || !ataqueAgudo.isFinite() || ataqueAgudo < 0 ||
            amplitudGrave < 0.0 || amplitudTotal < 0.0) return
        energia[cuadro] = maxOf(energia[cuadro], ln1p((amplitudGrave + 0.25 * amplitudTotal) * 80).toFloat())
        brillo[cuadro] = maxOf(brillo[cuadro], ln1p(300 * ataqueAgudo).toFloat())
        graves[cuadro] = maxOf(graves[cuadro], ln1p(amplitudGrave * 80).toFloat())
    }

    fun detectar(zonaCruceMs: LongRange? = null, final: Boolean = false, buscarTrasIntro: Boolean = false): LecturaPulso {
        val acentos = detectarAcentos()
        val mixtos = buscarGolpes(energia, umbralLocal = false)
        val bajos = buscarGolpes(graves, umbralLocal = true)
        val percusion = buscarGolpes(brillo, umbralLocal = true)
        val bandas = listOf("graves" to bajos, "percusión" to percusion)
        fun enTramo(g: Golpe, tramo: LongRange) = desdeMs + g.cuadro * PASO_MS + PASO_MS / 2 in tramo
        fun lectura(p: PulsoAutomix, metodo: String) = LecturaPulso(p, acentos = acentos,
            diagnostico = "$metodo · confianza ${(p.confianza * 100).roundToInt()}/100")

        // Conservar las coincidencias de la 1310 antes de recurrir a patrones con contratiempos.
        estimar(mixtos)?.let { return lectura(it, "energía") }
        estimar(bajos)?.let { return lectura(it, "graves") }
        if (zonaCruceMs != null) {
            estimar(bajos.filter { enTramo(it, zonaCruceMs) })?.let { return lectura(it, "graves del cruce") }
            estimar(mixtos.filter { enTramo(it, zonaCruceMs) })?.let { return lectura(it, "energía del cruce") }
        }
        val candidatos = mutableListOf<String>()
        fun porBanda(tramo: LongRange?, nombre: String): LecturaPulso? {
            val mejor = bandas.mapNotNull { (banda, lista) ->
                val golpes = if (tramo == null) lista else lista.filter { enTramo(it, tramo) }
                val correlacion = autocorrelacion(golpes) ?: return@mapNotNull null
                val pico = (30..90).maxBy { correlacion[it] }
                if (correlacion[pico] >= 0.25 && tramo == null)
                    candidatos += "$banda ${(6000.0 / pico).roundToInt()} BPM (correlación ${(100 * correlacion[pico]).roundToInt()}/100)"
                val pulso = estimar(golpes, correlacion) ?: return@mapNotNull null
                pulso to banda
            }.maxByOrNull { it.first.confianza } ?: return null
            return lectura(mejor.first, "autocorrelación · ${mejor.second}$nombre")
        }
        porBanda(null, "")?.let { return it }
        if (zonaCruceMs != null) {
            porBanda(zonaCruceMs, " del cruce")?.let { return it }
            // Busca el último tramo con ritmo antes de una cola débil, manteniendo el último
            // golpe realmente medido. entradaAlPulso solo permite proyectar un pulso más.
            if (buscarTrasIntro && !final) {
                val desde = zonaCruceMs.first
                porBanda((desde + 3_000)..(desde + 12_000), " tras la intro")?.let { return it }
            } else if (final) {
                for (offset in listOf(4_000L, 6_000L, 8_000L)) {
                    val fin = zonaCruceMs.last - offset
                    val tramo = (fin - 9_000L)..fin
                    porBanda(tramo, " antes del final")?.let { return it }
                }
            }
        }
        val cantidad = maxOf(mixtos.size, bajos.size, percusion.size)
        val motivo = when (cantidad) {
            0 -> "Sin golpes claros en el tramo analizado"
            in 1 until MIN_GOLPES -> "Golpes claros insuficientes ($cantidad de $MIN_GOLPES)"
            else -> "Se detectaron golpes, pero sin un pulso regular"
        }
        val detalle = if (candidatos.isEmpty()) motivo else "Candidatos descartados · " + candidatos.joinToString(" / ")
        return LecturaPulso(null, motivo, acentos, detalle)
    }

    /** Tempo, fase y compás de un tramo, con la envolvente completa. Ver [RejillaAutomix]. */
    fun rejilla(tramoMs: LongRange): RejillaAutomix.Resultado? {
        val desde = ((tramoMs.first - desdeMs) / PASO_MS).toInt().coerceIn(0, energia.size)
        val hasta = ((tramoMs.last - desdeMs) / PASO_MS).toInt().coerceIn(0, energia.size)
        return RejillaAutomix.buscar(energia, graves, brillo, desdeMs, desde, hasta)
    }

    /** Segunda pasada sobre los datos ya leídos. Un ataque aislado de voz o un bajo
     * sincopado tienen menos peso que una serie de golpes presentes en ambas bandas. */
    fun recuperar(lectura: LecturaPulso, bordeMs: Long, final: Boolean): LecturaPulso {
        if (lectura.pulso != null) return lectura
        val bajos = buscarGolpes(graves, umbralLocal = true)
        val agudos = buscarGolpes(brillo, umbralLocal = true)
        val comunes = bajos.mapNotNull { bajo ->
            val ataque = agudos.firstOrNull { abs(it.cuadro - bajo.cuadro) <= 2 } ?: return@mapNotNull null
            Golpe((bajo.cuadro + ataque.cuadro) / 2, minOf(bajo.peso, ataque.peso))
        }
        fun enVentana(golpes: List<Golpe>, desde: Long) = golpes.filter {
            desdeMs + it.cuadro * PASO_MS in desde until desde + 12_000L
        }
        fun resultado(p: PulsoAutomix, origen: String): LecturaPulso? {
            if (p.ultimoGolpeMs - p.primerGolpeMs < maxOf(4_000.0, p.periodoMs * 7)) return null
            val distancia = if (final) bordeMs - p.ultimoGolpeMs else p.primerGolpeMs - bordeMs
            if (distancia !in 0L..6_000L) return null
            return LecturaPulso(p, acentos = detectarAcentos(), diagnostico =
                "Ventana ampliada · $origen · confianza ${(p.confianza * 100).roundToInt()}/100")
        }
        for (desplazamiento in listOf(0L, 2_000L, 4_000L)) {
            val desde = if (final) bordeMs - 12_000L - desplazamiento else bordeMs + desplazamiento
            val juntos = enVentana(comunes, desde)
            if (juntos.size >= 8) {
                val pulso = estimar(juntos)
                if (pulso != null && pulso.confianza >= 0.72)
                    resultado(pulso, "graves y percusión coincidentes")?.let { return it }
            }
            // Una única banda necesita una autocorrelación y una fase especialmente claras.
            for ((banda, nombre) in listOf(bajos to "graves", agudos to "percusión")) {
                val golpes = enVentana(banda, desde)
                val r = autocorrelacion(golpes) ?: continue
                val pulso = estimar(golpes, r) ?: continue
                if (pulso.confianza >= 0.78) resultado(pulso, nombre)?.let { return it }
            }
        }
        return lectura
    }

    /** Autocorrelación normalizada de ataques cada 10 ms. Suavizar tolera pequeñas variaciones.
     * Restar la media evita favorecer una banda simplemente por tener muchos ataques. */
    private fun autocorrelacion(golpes: List<Golpe>): DoubleArray? {
        if (golpes.size < 8) return null
        val origen = golpes.first().cuadro
        val ataques = DoubleArray(golpes.last().cuadro - origen + 5)
        for (g in golpes) {
            for (d in -2..2) ataques[g.cuadro - origen + 2 + d] += g.peso.toDouble() * (3 - abs(d))
        }
        val media = ataques.average()
        for (i in ataques.indices) ataques[i] -= media
        val r = DoubleArray(91)
        for (paso in 30..90) {
            if (paso * 6 > ataques.size) break
            var xy = 0.0
            var xx = 0.0
            var yy = 0.0
            for (i in paso until ataques.size) {
                val x = ataques[i]
                val y = ataques[i - paso]
                xy += x * y
                xx += x * x
                yy += y * y
            }
            if (xx * yy > 0.0) r[paso] = xy / sqrt(xx * yy)
        }
        return r
    }

    internal fun detectarAcentos(): List<AcentoAutomix> {
        // Un máximo en 30 ms evita interpretar como ataques los huecos entre búferes.
        fun subida(banda: FloatArray): FloatArray {
            val nivel = banda.copyOf()
            for (i in 1 until banda.lastIndex) nivel[i] = maxOf(banda[i - 1], banda[i], banda[i + 1])
            return FloatArray(banda.size) { i ->
                if (i < 4) 0f else (nivel[i] - (nivel[i - 2] + nivel[i - 3] + nivel[i - 4]) / 3f).coerceAtLeast(0f)
            }
        }
        val fuerza = subida(energia)
        val agudos = subida(brillo)
        for (i in fuerza.indices) fuerza[i] += agudos[i]
        val acentos = mutableListOf<AcentoAutomix>()
        for (i in 4 until fuerza.lastIndex) {
            val peso = fuerza[i]
            if (peso < 0.25f || peso < fuerza[i - 1] || peso <= fuerza[i + 1]) continue
            val acento = AcentoAutomix(desdeMs + i * PASO_MS + PASO_MS / 2, peso,
                percusion = agudos[i] >= 0.6f && agudos[i] >= peso * 0.4f)
            val previo = acentos.lastOrNull()
            if (previo == null || acento.ms - previo.ms >= 50L) acentos += acento
            else if (peso > previo.fuerza) acentos[acentos.lastIndex] = acento
        }
        return acentos
    }

    private fun estimar(golpes: List<Golpe>, correlacion: DoubleArray? = null): PulsoAutomix? {
        if (golpes.size < MIN_GOLPES) return null
        val referencias = golpes.sortedByDescending { it.peso }.take(12)
        val pesoTotal = golpes.sumOf { it.peso.toDouble() }
        var mejor: Rejilla? = null
        // Entre 67 y 200 BPM, en pasos de 5 ms.
        for (medioCuadro in 60..180) {
            val periodo = medioCuadro / 2.0
            val r = correlacion?.get(periodo.roundToInt())
            if (r != null && r < 0.38) continue
            for (golpe in referencias) {
                val fase = golpe.cuadro.toDouble()
                var cantidad = 0
                var peso = 0.0
                var error = 0.0
                var primero = 0.0
                var ultimo = 0.0
                for (g in golpes) {
                    val vuelta = round((g.cuadro - fase) / periodo)
                    val distancia = abs(g.cuadro - (fase + vuelta * periodo))
                    if (distancia > TOLERANCIA) continue
                    if (cantidad == 0) primero = vuelta
                    ultimo = vuelta
                    cantidad++
                    peso += g.peso
                    error += distancia
                }
                if (cantidad < MIN_GOLPES) continue
                val densidad = cantidad / (ultimo - primero + 1)
                val fraccion = peso / pesoTotal
                val soporte = if (r == null) {
                    if (fraccion < 0.72 || densidad < 0.7) continue
                    fraccion * densidad
                } else {
                    // Un pico de correlación sin fase estable no basta para disparar una entrada.
                    if (cantidad < 8 || densidad < 0.78 || fraccion < 0.36 ||
                        (ultimo - primero) * periodo < (golpes.last().cuadro - golpes.first().cuadro) * 0.65) continue
                    0.45 * r + 0.35 * densidad + 0.20 * fraccion
                }
                val calidad = soporte - 0.1 * error / (cantidad * TOLERANCIA)
                if (calidad <= (mejor?.calidad ?: 0.0)) continue
                val candidata = Rejilla(periodo, fase, calidad)
                if (r != null) {
                    // Un final irregular puede coincidir de casualidad con algunos pulsos del tramo
                    // anterior. Verificar el soporte en ambos extremos, además de la media global.
                    if (calidad < 0.62) continue
                    val alineados = golpes.filter { abs(residuo(it.cuadro, candidata)) <= TOLERANCIA }
                    val tercio = (ultimo - primero + 1) / 3
                    val iniciales = alineados.count { (it.cuadro - fase) / periodo < primero + tercio - 0.5 }
                    val finales = alineados.count { (it.cuadro - fase) / periodo > ultimo - tercio + 0.5 }
                    if (minOf(iniciales, finales) < tercio * 0.65) continue
                }
                mejor = candidata
            }
        }
        val rejilla = mejor ?: return null
        val alineados = golpes.filter { abs(residuo(it.cuadro, rejilla)) <= TOLERANCIA }
        val correccion = alineados.map { residuo(it.cuadro, rejilla) }.average()
        return PulsoAutomix(
            periodoMs = rejilla.periodo * PASO_MS,
            confianza = rejilla.calidad.coerceIn(0.0, 1.0),
            referenciaMs = desdeMs + (rejilla.referencia + correccion + 0.5) * PASO_MS,
            primerGolpeMs = desdeMs + alineados.first().cuadro * PASO_MS + PASO_MS / 2,
            ultimoGolpeMs = desdeMs + alineados.last().cuadro * PASO_MS + PASO_MS / 2,
        )
    }

    private fun residuo(cuadro: Int, rejilla: Rejilla): Double {
        val delta = cuadro - rejilla.referencia
        return delta - round(delta / rejilla.periodo) * rejilla.periodo
    }

    private fun buscarGolpes(banda: FloatArray, umbralLocal: Boolean): List<Golpe> {
        val subida = FloatArray(banda.size)
        for (i in 4 until banda.size) {
            val previa = (banda[i - 2] + banda[i - 3] + banda[i - 4]) / 3f
            subida[i] = (banda[i] - previa).coerceAtLeast(0f)
        }
        val umbral = maxOf(0.14f, (subida.maxOrNull() ?: 0f) * 0.23f)
        val golpes = mutableListOf<Golpe>()
        for (i in 4 until subida.lastIndex) {
            val peso = subida[i]
            if (peso < 0.14f || peso < subida[i - 1] || peso <= subida[i + 1]) continue
            if (umbralLocal) {
                // En un fundido, compara el golpe con su propio segundo de música.
                var maximo = peso
                for (j in maxOf(0, i - 50)..minOf(subida.lastIndex, i + 50)) maximo = maxOf(maximo, subida[j])
                if (peso < maximo * 0.23f) continue
            } else if (peso < umbral) continue
            val previo = golpes.lastOrNull()
            if (previo != null && i - previo.cuadro < 8) {
                if (peso > previo.peso) golpes[golpes.lastIndex] = Golpe(i, peso)
            } else {
                golpes += Golpe(i, peso)
            }
        }
        return golpes
    }
}

internal data class AjusteAlPulso(val inicioMs: Long?, val motivo: String)

internal fun PulsoAutomix.primerPulsoDesde(posicionMs: Long): Double {
    val desde = maxOf(posicionMs.toDouble(), primerGolpeMs - 35.0)
    val paso = ceil((desde - 0.5 - referenciaMs) / periodoMs)
    return referenciaMs + paso * periodoMs
}

/** Mueve el inicio del cruce lo necesario para que coincidan los golpes, sin cambiar la velocidad. */
internal fun entradaAlPulso(
    inicioNormalMs: Long,
    saliente: PulsoAutomix,
    entrante: PulsoAutomix,
    posicionEntradaMs: Long = 0L,
    esperaMaxMs: Long = 2_000L,
    velocidadEntrada: Double = 1.0,
): AjusteAlPulso {
    val golpeEntrante = entrante.primerPulsoDesde(posicionEntradaMs).roundToLong()
    // El recorte es una posición del archivo. Solo se escala el tiempo que se va a reproducir.
    val esperaDelGolpe = ((golpeEntrante - posicionEntradaMs) / velocidadEntrada).roundToLong()
    if (golpeEntrante > entrante.ultimoGolpeMs + 35L || esperaDelGolpe !in 0L..esperaMaxMs)
        return AjusteAlPulso(null, "No hay pulso detectado dentro de la ventana de entrada")
    val periodo = saliente.periodoMs
    val periodoEntrada = entrante.periodoMs / velocidadEntrada
    val lento = maxOf(periodo, periodoEntrada)
    val rapido = minOf(periodo, periodoEntrada)
    val doble = abs(lento - rapido * 2) <= minOf(15.0, lento * 0.025)
    if (!doble && lento - rapido > minOf(15.0, rapido * 0.025))
        return AjusteAlPulso(null, "Los tempos son demasiado distintos para este cruce")
    val golpeDeseado = inicioNormalMs + esperaDelGolpe
    val golpe = saliente.referenciaMs + round((golpeDeseado - saliente.referenciaMs) / periodo) * periodo
    if (golpe < saliente.primerGolpeMs || golpe > saliente.ultimoGolpeMs + periodo)
        return AjusteAlPulso(null, "El pulso de la saliente queda fuera del punto de cruce")
    val inicio = golpe.roundToLong() - esperaDelGolpe
    if (abs(inicio - inicioNormalMs) > 400L) return AjusteAlPulso(null, "Alinear exigiría mover la entrada más de 400 ms")
    return AjusteAlPulso(inicio, if (doble) "Pulsos compatibles a doble tiempo" else "Pulsos compatibles")
}

// Si la rejilla no sirve, aproxima un solo ataque audible sin extrapolar el tempo.
internal fun entradaPorAcentos(normalMs: Long, posicionMs: Long, final: List<AcentoAutomix>,
    entrada: List<AcentoAutomix>): AjusteAlPulso? {
    val ataque = entrada.filter { it.ms - posicionMs in 80L..1_200L && it.fuerza >= 0.8f }
        .maxByOrNull { it.fuerza } ?: return null
    val objetivo = normalMs + (ataque.ms - posicionMs)
    if (final.none { abs(it.ms - objetivo) <= 600L && it.fuerza >= 0.8f }) return null
    val cercano = final.minByOrNull { abs(it.ms - objetivo) } ?: return null
    val ajuste = cercano.ms - objetivo
    if (abs(ajuste) > 100L) return null
    return AjusteAlPulso(normalMs + ajuste, "Entrada por acento · ajuste ${ajuste} ms a velocidad original")
}
