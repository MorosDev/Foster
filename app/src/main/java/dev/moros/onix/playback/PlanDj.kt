package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sqrt

internal enum class PaseDj(val nombre: String) {
    /** Las dos al mismo tempo, compás con compás, y los graves pasan de una a otra en un tiempo. */
    MEZCLA("Mezcla al compás"),
    /** Los tempos no se llevan: la que sale se queda en eco y la nueva entra completa en el golpe. */
    ECO("Salida en eco"),
    /** Igual, pero la que sale se va adelgazando antes del golpe. */
    BARRIDO("Barrido y golpe"),
}

/**
 * Cómo pasar de una canción a la otra. Todos los tiempos son del archivo de la que SALE, salvo [posicionB] y [cambioB],
 * que son del de la que entra.
 */
internal data class PlanDj(
    val pase: PaseDj,
    /** Cuándo empieza a sonar la nueva. */
    val inicioMs: Long,
    /** El golpe donde manda la nueva: ahí cambian los graves (o cae la nueva, en eco y barrido). */
    val cambioMs: Long,
    /** Cuándo se suelta la que sale. */
    val finMs: Long,
    val posicionB: Long,
    val cambioB: Long,
    /** Un tiempo, en la que sale. Mide el cambio de graves y el eco. */
    val periodoMs: Double,
    val velocidadB: Double = 1.0,
    val motivo: String = "",
) {
    val duracionMs get() = finMs - inicioMs
    /** Cuánto antes del golpe se empieza a mover el sonido de la que sale. */
    val preparacionMs get() = when (pase) {
        PaseDj.MEZCLA -> 0L
        PaseDj.ECO -> (2 * periodoMs).roundToLong()
        PaseDj.BARRIDO -> (8 * periodoMs).roundToLong().coerceAtMost(5_000L)
    }

    private fun suave(x: Double): Double = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    /** Volumen de la que sale y de la que entra. Los graves y el eco van aparte, dentro del audio. */
    fun volumenes(ms: Long): Pair<Float, Float> {
        if (pase != PaseDj.MEZCLA) {
            // La cola del eco se apaga sola; el último medio segundo solo evita un corte.
            // Si la nueva trae una entrada suave, empieza por debajo y su parte fuerte cae en el golpe.
            return (1 - suave((ms - (finMs - 700.0)) / 600)).toFloat() to (if (ms < cambioMs - 20) 0.8f else 1f)
        }
        // La nueva llega sin graves en el primer tercio y se queda; la que sale solo se retira cuando ya los entregó.
        // En medio suenan las dos casi completas: solo hay un bajo, así que caben sin saturar.
        val antes = (cambioMs - inicioMs).toDouble().coerceAtLeast(1.0)
        val despues = (finMs - cambioMs).toDouble().coerceAtLeast(1.0)
        val seVa = suave((ms - cambioMs - despues * 0.15) / (despues * 0.8))
        val entra = 0.70 * suave((ms - inicioMs) / (antes * 0.55)) + 0.12 * suave((ms - cambioMs + periodoMs / 2) / periodoMs) + 0.18 * seVa
        val sale = (1 - 0.26 * suave((ms - inicioMs) / (antes * 0.55))) * (1 - seVa)
        return sale.toFloat() to entra.toFloat()
    }
}

private fun parecido(a: FloatArray, b: FloatArray, giro: Int): Double {
    var xy = 0.0
    var xx = 0.0
    var yy = 0.0
    val ma = a.average()
    val mb = b.average()
    for (i in 0 until 16) {
        val x = a[Math.floorMod(i + giro, 16)] - ma
        val y = b[i] - mb
        xy += x * y
        xx += x * x
        yy += y * y
    }
    return if (xx > 0 && yy > 0) xy / sqrt(xx * yy) else 0.0
}

/** Qué tanto se encima una voz (o un solista) con otra en el tramo que comparten, de 0 a 1. null = falta audio por leer. */
private fun encimadas(a: EnergiaAutomix, b: EnergiaAutomix, p: PlanDj): Double? {
    var juntas = 0
    var total = 0
    for (t in p.inicioMs + 125 until p.finMs step 250L) {
        val x = a.ventanaDj(t) ?: return null
        val y = b.ventanaDj(p.posicionB + ((t - p.inicioMs) * p.velocidadB).roundToLong()) ?: return null
        total++
        if (x.mediosDestacados && y.mediosDestacados) juntas++
    }
    return if (total == 0) null else juntas.toDouble() / total
}

/** Hasta aquí se estira o se encoge la nueva: lo que un DJ mueve en el plato sin que la canción suene rara. */
internal const val AJUSTE_TEMPO = 0.08
internal const val CONFIANZA_DJ = 0.60
private const val MARGEN_MEDIO_TIEMPO = 0.0

/**
 * [fin] = donde se acaba la música de la que sale; [desdeMs] = lo más pronto que ya se puede hacer algo con ella.
 * null = mejor un fundido de los de siempre. [variante] cambia entre eco y barrido para que no todas las salidas sean iguales.
 */
internal fun planearDj(
    a: RejillaAutomix.Resultado?, b: RejillaAutomix.Resultado?,
    energiaA: EnergiaAutomix?, energiaB: EnergiaAutomix?,
    fin: Long, posicionB: Long, desdeMs: Long, variante: Int, afinidad: AfinidadAutomix = AfinidadAutomix.INCIERTA,
): PlanDj? {
    val pa = a?.pulso?.takeIf { it.confianza >= CONFIANZA_DJ }
    val pb = b?.pulso?.takeIf { it.confianza >= CONFIANZA_DJ }
    // El final y el principio flojos no cuentan: el relevo cae donde la que sale todavía trae fuerza y la nueva ya la tiene.
    val fuerteA = fin - (energiaA?.tramoSuaveMs(fin, entrada = false) ?: 0L)
    val suaveB = energiaB?.tramoSuaveMs(posicionB, entrada = true) ?: 0L
    if (pa != null && pb != null) {
        mezclaAlCompas(a, b, energiaA, energiaB, fin, fuerteA, posicionB, suaveB, desdeMs, afinidad)?.let { return it }
    }
    // Una canción que ya se está apagando, o dos sin ritmo, se funden: un eco o un golpe ahí sobra.
    if (fin - fuerteA >= 2_500 || (pa == null && pb == null)) return null
    // Sin tempos compatibles. El eco necesita unos segundos de la que sale para apagarse.
    val periodo = (pa ?: pb)?.periodoMs ?: 500.0
    val cola = (periodo * 6).coerceIn(2_600.0, 4_000.0)
    var golpe = minOf(fin - cola, fuerteA.toDouble())
    if (pa != null) {
        // En un tiempo de ella, y de preferencia donde un compás suyo termina: el tope fuerte de su dibujo.
        val k = floor((golpe - pa.referenciaMs) / pa.periodoMs)
        val g = a.compas.graves
        val inicioDeCompas = (0..3).maxBy { g[it * 4] + 0.5f * a.compas.agudos[it * 4] }
        val atras = Math.floorMod(k.toLong() - inicioDeCompas, 4L)
        golpe = pa.referenciaMs + (k - atras) * pa.periodoMs
    }
    val cambio = golpe.roundToLong()
    val pase = if (variante % 5 < 3) PaseDj.ECO else PaseDj.BARRIDO
    val previo = if (suaveB >= 1_000) minOf(suaveB, 4_000L) else 0L
    val plan = PlanDj(pase, cambio - previo, cambio, minOf(fin, cambio + cola.roundToLong()), posicionB, posicionB + previo, periodo,
        motivo = if (pa == null || pb == null) "Una de las dos no tiene un ritmo claro" else "Los tempos no se llevan")
    return plan.takeIf { it.finMs - it.cambioMs >= 1_500 && minOf(it.inicioMs, it.cambioMs - it.preparacionMs) >= desdeMs }
}

private fun mezclaAlCompas(
    a: RejillaAutomix.Resultado, b: RejillaAutomix.Resultado, ea: EnergiaAutomix?, eb: EnergiaAutomix?,
    fin: Long, fuerteA: Long, posicionB: Long, suaveB: Long, desdeMs: Long, afinidad: AfinidadAutomix,
): PlanDj? {
    val pa = a.pulso
    val pb = b.pulso
    // El mismo tempo se puede contar a la mitad o al doble.
    val octava = listOf(1.0, 0.5, 2.0).minBy { abs(pb.periodoMs * it / pa.periodoMs - 1) }
    val periodoB = pb.periodoMs * octava
    val exacta = periodoB / pa.periodoMs
    if (abs(exacta - 1) > AJUSTE_TEMPO) return null
    // Una milésima no se separa ni 20 ms en toda la mezcla: no vale la pena estirar el audio por eso.
    val velocidad = if (abs(exacta - 1) < 0.001) 1.0 else exacta
    // Lo que sigue al último golpe es la canción apagándose: un DJ ya no lo deja sonar. Hasta 10 s.
    val ultimoTiempo = (pa.ultimoGolpeMs + pa.periodoMs).coerceIn((fin - 10_000).toDouble(), fin.toDouble())
    val giros = if (octava == 1.0) 0..3 else 0..0
    var mejor: PlanDj? = null
    // Con tonalidades lejanas, mucho rato juntas suena desafinado aunque el ritmo cuadre.
    for (tiempos in if (afinidad == AfinidadAutomix.DISTANTE) listOf(16, 8) else listOf(32, 16, 8)) {
        val mitad = tiempos / 2
        // La nueva entrega sus graves en el primer golpe suyo que ya tiene [mitad] tiempos de presentación.
        val minimo = maxOf(posicionB + mitad * periodoB * 0.98, pb.primerGolpeMs - 40.0,
            posicionB + minOf(suaveB, 12_000L) - periodoB * 0.5)
        val kb = kotlin.math.ceil((minimo - pb.referenciaMs) / periodoB)
        val cambioB = pb.referenciaMs + kb * periodoB
        val espera = (cambioB - posicionB) / velocidad
        val tope = minOf(ultimoTiempo - mitad * pa.periodoMs, fuerteA - pa.periodoMs)
        val ultimo = floor((tope - pa.referenciaMs) / pa.periodoMs + 0.02)
        fun nota(k: Double): Double {
            if (octava != 1.0) return 0.0
            val giro = Math.floorMod(((k - kb) * 4).roundToLong(), 16L).toInt()
            return parecido(a.compas.graves, b.compas.graves, giro) + 0.8 * parecido(a.compas.agudos, b.compas.agudos, giro)
        }
        val enteros = giros.map { (ultimo - it) to nota(ultimo - it) }
        // Si corridas medio tiempo se parecen MUCHO más, a una de las dos se le tomó el contratiempo por el tiempo.
        val candidatos = enteros + if (octava != 1.0) emptyList() else
            giros.map { (ultimo - it - 0.5) to nota(ultimo - it - 0.5) - MARGEN_MEDIO_TIEMPO }
        val (k, _) = candidatos.maxBy { it.second }
        val cambio = pa.referenciaMs + k * pa.periodoMs
        val inicio = (cambio - espera).roundToLong()
        val plan = PlanDj(PaseDj.MEZCLA, inicio, cambio.roundToLong(), minOf((cambio + mitad * pa.periodoMs).roundToLong(), fin),
            posicionB, cambioB.roundToLong(), pa.periodoMs, velocidad,
            "$tiempos tiempos juntas" + if (abs(velocidad - 1) > 0.002) " · tempo ${"%+.1f".format((velocidad - 1) * 100)} %" else "")
        if (inicio < desdeMs || plan.duracionMs !in 3_000L..24_000L) continue
        mejor = plan
        if (tiempos == 8) break
        if (tiempos == 32 && (minOf(pa.confianza, pb.confianza) < 0.75 || pa.periodoMs > 620)) continue
        // Dos voces peleando se oyen peor que una mezcla corta.
        val voces = if (ea != null && eb != null) encimadas(ea, eb, plan) else null
        if (voces == null || voces <= (if (tiempos == 32) 0.25 else if (afinidad == AfinidadAutomix.DISTANTE) 0.30 else 0.55)) break
    }
    return mejor
}

/**
 * Amarra el ritmo de las dos mientras suenan, como la mano sobre el plato: al darle play a la nueva puede entrar unas
 * decenas de milisegundos corrida, y dos bombos separados 40 ms ya suenan a tropiezo. Lo corrige con un empujoncito de
 * velocidad mientras la nueva todavía va bajita. Cada cambio de velocidad cuesta, así que solo actúa si hace falta.
 */
internal class CorrectorDj(private val plan: PlanDj) {
    private val errores = ArrayList<Double>()
    private var espera = Long.MIN_VALUE
    private var regresa = 0L
    private var empujando = false
    private var intentos = 0

    /** Lo último que se midió (ms que la nueva va adelantada). */
    var errorMs: Double? = null
        private set

    /** Velocidad que hay que poner ahora, o null si se queda como está. */
    fun revisar(relojMs: Long, posicionA: Long, posicionB: Long): Double? {
        if (espera == Long.MIN_VALUE) espera = relojMs + 600
        if (empujando) {
            if (relojMs < regresa) return null
            empujando = false
            espera = relojMs + 1_000
            return plan.velocidadB
        }
        if (relojMs < espera || intentos >= 4) return null
        errores += (posicionB - plan.posicionB) / plan.velocidadB - (posicionA - plan.inicioMs)
        if (errores.size < 16) return null
        val orden = errores.sorted()
        errores.clear()
        val e = orden[orden.size / 2]
        // Lecturas que brincan no sirven para corregir nada.
        if (orden[orden.size - 3] - orden[2] > 40) return null
        errorMs = e
        if (abs(e) < 10 || abs(e) > 260) {
            espera = relojMs + 2_500
            return null
        }
        intentos++
        val empuje = (abs(e) / 1_500).coerceIn(0.01, 0.04)
        empujando = true
        regresa = relojMs + (abs(e) / empuje).roundToLong()
        return plan.velocidadB * (if (e > 0) 1 - empuje else 1 + empuje)
    }
}

/** Cómo volver a la velocidad original cuando ya quedó sola: escalones que no se alcanzan a oír. */
internal fun regresoDeTempo(velocidad: Double): List<Float> {
    val pasos = kotlin.math.ceil(abs(velocidad - 1) / 0.006).toInt()
    return List(pasos) { if (it == pasos - 1) 1f else (velocidad + (1 - velocidad) * (it + 1) / pasos).toFloat() }
}
