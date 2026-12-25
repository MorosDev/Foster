package dev.moros.onix.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class PaseDj(val nombre: String) {
    /** Las dos al mismo tempo, compás con compás, y los graves pasan de una a otra en un tiempo. */
    MEZCLA("Mezcla al compás"),
    /** Los tempos no se llevan: la que sale se adelgaza y baja mientras la nueva entra por debajo. Nadie corta a nadie. */
    RELEVO("Relevo suave"),
}

/**
 * Cómo pasar de una canción a la otra. Todos los tiempos son del archivo de la que SALE, salvo [posicionB] y [cambioB],
 * que son del de la que entra.
 */
internal data class PlanDj(
    val pase: PaseDj,
    /** Cuándo empieza a sonar la nueva. */
    val inicioMs: Long,
    /** El golpe donde manda la nueva: ahí cambian los graves. */
    val cambioMs: Long,
    /** Cuándo se suelta la que sale. */
    val finMs: Long,
    val posicionB: Long,
    val cambioB: Long,
    /** Un tiempo, en la que sale. Mide el cambio de graves. */
    val periodoMs: Double,
    val velocidadB: Double = 1.0,
    val motivo: String = "",
    /**
     * La nueva canta casi desde que empieza: antes de ella suena su primer compás repetido, y ella arranca hasta aquí.
     * Entonces [posicionB] es donde iría de haber empezado a tiempo, y puede ser negativo.
     */
    val retrasoMs: Long = 0,
    /** El compás de la que sale que la sigue cuando se acaba (ver [LazosDj]), y desde cuándo la releva. */
    val lazoA: LazoDj? = null,
    val relevaMs: Long = finMs,
    /** Hasta dónde se necesita a la que sale. Con [lazoA], su reproductor se suelta antes de que termine la mezcla. */
    val entregaMs: Long = finMs,
    /** Qué tanto se luce (ver [EleccionDj]). */
    val truco: TrucoDj = TrucoDj.CORTA,
    /** Por dónde iba la que sale cuando pediste la siguiente. null = se acabó sola. La pantalla empieza a moverse ahí (ver [SaltoDj]). */
    val toqueMs: Long? = null,
) {
    val duracionMs get() = finMs - inicioMs
    val alSaltar get() = toqueMs != null

    /** Lo mismo sin hora de empezar: ya lo pediste y la nueva todavía se está cargando. */
    fun enEspera(): PlanDj {
        val lejos = 600_000L
        return copy(inicioMs = inicioMs + lejos, cambioMs = cambioMs + lejos, finMs = finMs + lejos, relevaMs = relevaMs + lejos, entregaMs = entregaMs + lejos)
    }

    /** De 0 a 1 hasta el golpe, y de 0 a 1 del golpe a soltar a la que sale. */
    internal fun antesDelGolpe(ms: Double) = ((ms - inicioMs) / (cambioMs - inicioMs).coerceAtLeast(1)).coerceIn(0.0, 1.0)
    internal fun despuesDelGolpe(ms: Double) = ((ms - cambioMs) / (finMs - cambioMs).coerceAtLeast(1)).coerceIn(0.0, 1.0)
    /** Cuándo se le da play de verdad a la nueva, y en qué instante de su archivo. */
    val arranqueMs get() = inicioMs + retrasoMs
    val arranqueB get() = posicionB + (retrasoMs * velocidadB).roundToLong()
    /** El primer compás de la nueva, el que se repite mientras llega. */
    val lazoB get() = if (retrasoMs > 0) LazoDj(arranqueB.toDouble(), periodoMs * velocidadB * LazosDj.TIEMPOS) else null

    /** De un instante de la que sale a su lugar en el archivo de la nueva. */
    fun enB(ms: Double) = posicionB + (ms - inicioMs) * velocidadB

    /** Se acaba antes que la mezcla: su compás la sigue, ya dentro del audio de la nueva. En la subida lo pone ella misma. */
    val sigueEnB get() = lazoA != null && truco != TrucoDj.SUBIDA
    /** Desde aquí la que sale se vuelve vueltas cada vez más cortas. */
    val subeMs get() = cambioMs - TejedorDj.SUBIDA * periodoMs

    /** Lo que suena encima de cada canción además de ella. [nivel] = cuánto más fuerte va la otra por su ajuste de volumen. */
    fun capas(entra: Boolean, s: SonidosDj, nivel: Float): List<CapaDj> = buildList {
        val lazo = lazoA
        if (entra) {
            // El compás de la que se acabó, siguiendo en el tiempo en que iba.
            if (s.sigue != null && sigueEnB && lazo != null) {
                val van = Math.floorMod(((relevaMs - lazo.desdeMs) / periodoMs).roundToLong(), LazosDj.TIEMPOS.toLong())
                add(CapaDj(s.sigue, enB(relevaMs - van * periodoMs), enB(relevaMs.toDouble()), enB(finMs.toDouble())) {
                    volumenSale(inicioMs + (it - posicionB) / velocidadB) * nivel
                })
            }
            return@buildList
        }
        // El de la nueva, hasta que ella arranque.
        if (s.nueva != null && retrasoMs > 0) add(
            CapaDj(s.nueva, (if (s.abierta) inicioMs else arranqueMs).toDouble(), inicioMs.toDouble(), arranqueMs.toDouble(), unaVez = s.abierta) {
                volumenEntra(it) * nivel
            },
        )
        if (truco == TrucoDj.SUBIDA) {
            if (s.subida != null) add(CapaDj(s.subida, subeMs, subeMs, cambioMs.toDouble(), unaVez = true) { 1.0 })
            if (s.sigue != null) add(CapaDj(s.sigue, cambioMs.toDouble(), cambioMs.toDouble(), finMs.toDouble()) { volumenSale(it) })
        }
    }

    /**
     * La app se trabó y la nueva no alcanzó a arrancar cuando debía, pero en la subida nada se puede recorrer: ya se está oyendo.
     * Entra directo en el golpe, que es lo que importa.
     */
    fun alGolpe() = copy(retrasoMs = cambioMs - inicioMs)

    /** ¿Todavía cabe antes de que se acabe la que sale? */
    fun cabe(fin: Long) = if (!sigueEnB) finMs <= fin else cambioMs + periodoMs <= relevaMs

    private fun suave(x: Double): Double = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    /** Qué tanto se ha retirado la que sale, ya después del golpe. */
    private fun seVa(ms: Double): Double {
        val despues = (finMs - cambioMs).toDouble().coerceAtLeast(1.0)
        return suave((ms - cambioMs - despues * 0.15) / (despues * 0.8))
    }

    private fun presentada(ms: Double) = suave((ms - inicioMs) / ((cambioMs - inicioMs).toDouble().coerceAtLeast(1.0) * 0.55))

    // En el relevo la potencia es pareja: con ritmos distintos solo conviven de verdad un par de segundos, sin hueco.
    // Al compás, la nueva llega sin graves en el primer tercio y se queda; la que sale solo se retira cuando ya los
    // entregó. En medio suenan las dos casi completas: solo hay un bajo, así que caben sin saturar.

    /** Volumen de la que sale en un instante suyo. */
    fun volumenSale(ms: Double): Double =
        if (alSaltar) SaltoDj.volumenSale(antesDelGolpe(ms), despuesDelGolpe(ms))
        else if (truco == TrucoDj.SUBIDA) (if (ms < cambioMs) 1.0 else 0.42 * (1 - suave((ms - cambioMs) / (finMs - cambioMs).coerceAtLeast(1))))
        else if (pase == PaseDj.RELEVO) cos(suave((ms - inicioMs) / (duracionMs * 0.94)) * PI / 2)
        else (1 - 0.26 * presentada(ms)) * (1 - seVa(ms))

    /** Volumen de la que entra. También va en el tiempo de la que sale. */
    fun volumenEntra(ms: Double): Double =
        if (alSaltar) SaltoDj.volumenEntra(antesDelGolpe(ms), (ms - cambioMs) / periodoMs)
        else if (truco == TrucoDj.SUBIDA) subiendo((ms - cambioMs) / periodoMs, ms)
        else if (pase == PaseDj.RELEVO) sin(suave((ms - inicioMs) / (duracionMs * 0.94)) * PI / 2)
        else 0.70 * presentada(ms) + 0.12 * suave((ms - cambioMs + periodoMs / 2) / periodoMs) + 0.18 * seVa(ms)

    /** En la subida la nueva se asoma, se calla en el respiro junto con todo, y en el golpe entra completa. [q] = tiempos al golpe. */
    private fun subiendo(q: Double, ms: Double): Double = when {
        q >= 0 -> 1.0
        q >= -0.02 -> 1 + q / 0.02
        else -> 0.62 * suave((ms - inicioMs) / (8 * periodoMs)) * ((-0.20 - q) / 0.10).coerceIn(0.0, 1.0)
    }

    fun volumenes(ms: Long): Pair<Float, Float> = volumenSale(ms.toDouble()).toFloat() to volumenEntra(ms.toDouble()).toFloat()

    /** La misma mezcla, tantos tiempos más tarde. */
    fun corrida(tiempos: Int): PlanDj {
        val d = (tiempos * periodoMs).roundToLong()
        // Su compás ya está sonando: sigue dando vueltas mientras llega, en vez de callarse y volver a empezar.
        if (retrasoMs > 0) return copy(cambioMs = cambioMs + d, finMs = finMs + d, retrasoMs = retrasoMs + d,
            posicionB = posicionB - (d * velocidadB).roundToLong(), relevaMs = if (sigueEnB) relevaMs else finMs + d,
            entregaMs = if (sigueEnB) entregaMs else finMs + d)
        if (sigueEnB) return copy(inicioMs = inicioMs + d, cambioMs = cambioMs + d, finMs = finMs + d)
        return copy(relevaMs = finMs + d, entregaMs = finMs + d, inicioMs = inicioMs + d, cambioMs = cambioMs + d, finMs = finMs + d)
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
private const val MARGEN_MEDIO_TIEMPO = 0.15

/**
 * Con tiempos más cortos que esto (140 por minuto), lo más seguro es que se esté contando al doble, muy común en regional: 16
 * de esos son la mitad de una mezcla normal. Se cuentan de dos en dos para que dure lo mismo en segundos.
 */
private const val TIEMPO_CORTO_MS = 430.0

/**
 * [fin] = donde se acaba la música de la que sale; [desdeMs] = lo más pronto que ya se puede hacer algo con ella.
 * [salidaMs] y [entradaMs] son los puntos de [PuntosDj]. Si ya no da tiempo de usarlos (se adelantó la canción), se mezcla
 * en los extremos. null = mejor un fundido de los de siempre.
 */
internal fun planearDj(
    a: RejillaAutomix.Resultado?, b: RejillaAutomix.Resultado?,
    energiaA: EnergiaAutomix?, energiaB: EnergiaAutomix?,
    fin: Long, posicionB: Long, desdeMs: Long, afinidad: AfinidadAutomix = AfinidadAutomix.INCIERTA,
    salidaMs: Long? = null, entradaMs: Long? = null,
    /** Se vale repetir un compás para hacer espacio. */
    alargar: Boolean = false,
    /** null si así no cabe: quien llama intenta con otro. */
    truco: TrucoDj = TrucoDj.CORTA,
): PlanDj? {
    val pa = a?.pulso?.takeIf { it.confianza >= CONFIANZA_DJ }
    val pb = b?.pulso?.takeIf { it.confianza >= CONFIANZA_DJ }
    // El final y el principio flojos no cuentan: el relevo cae donde la que sale todavía trae fuerza y la nueva ya la tiene.
    val callada = fin - (energiaA?.tramoSuaveMs(fin, entrada = false) ?: 0L)
    val suaveB = energiaB?.tramoSuaveMs(posicionB, entrada = true) ?: 0L
    // Una intro que casi no se oye no presenta a nadie: la nueva "entraba" en silencio y aparecía completa en el golpe,
    // como si hubiera cortado a la otra. Empieza donde ya suena.
    val suena = energiaB?.let { PuntosDj.audible(it, posicionB) }?.coerceAtMost(posicionB + PuntosDj.CORTE_INICIO_MS) ?: posicionB
    val puntoB = maxOf(suena, entradaMs ?: (posicionB + minOf(suaveB, 12_000L)))
    for (puntoA in listOfNotNull(salidaMs?.coerceAtMost(callada), callada).distinct()) {
        if (pa != null && pb != null) {
            (if (truco != TrucoDj.CORTA) mezclaConTruco(truco, a, b, energiaA, energiaB, fin, callada, puntoA, posicionB, suena, puntoB, desdeMs)
            else mezclaAlCompas(a, b, energiaA, energiaB, fin, callada, puntoA, posicionB, suena, puntoB, desdeMs, afinidad,
                conVoces = salidaMs != null && entradaMs != null, alargar = alargar))?.let { return it }
        }
        if (truco != TrucoDj.CORTA) return null
        // Dos sin ritmo se funden sin más.
        if (pa == null && pb == null) return null
        relevo(pa, pb, fin, puntoA, posicionB, suena, puntoB, desdeMs)?.let { return it }
    }
    return null
}

/** Tempos que no se llevan: la que sale se va en cuanto termina su parte y la nueva llega a la suya. */
private fun relevo(
    pa: PulsoAutomix?, pb: PulsoAutomix?, fin: Long, puntoA: Long, posicionB: Long, suena: Long, puntoB: Long, desdeMs: Long,
): PlanDj? {
    val periodo = (pa ?: pb)?.periodoMs ?: 500.0
    val largo = (periodo * 12).coerceIn(5_500.0, 7_500.0)
    fun enGolpe(ms: Double) = if (pa == null) ms else pa.referenciaMs + floor((ms - pa.referenciaMs) / pa.periodoMs) * pa.periodoMs
    val desdeB = (puntoB - (largo * 0.52).roundToLong()).coerceIn(suena, maxOf(suena, posicionB + PuntosDj.CORTE_INICIO_MS))
    // A media mezcla las dos suenan igual de fuerte: ahí termina la frase de la que sale. Empezar después, ya en el puro
    // ritmo, dejaba caer la energía.
    val hasta = minOf(fin.toDouble(), puntoA + largo * 0.5)
    val inicio = enGolpe(hasta - largo).roundToLong()
    val cambio = enGolpe(inicio + (hasta - inicio) * 0.52).roundToLong()
    val plan = PlanDj(PaseDj.RELEVO, inicio, cambio, hasta.roundToLong(), desdeB, desdeB + cambio - inicio, periodo,
        motivo = if (pa == null || pb == null) "Una de las dos no tiene un ritmo claro" else "Los tempos no se llevan")
    return plan.takeIf { it.inicioMs >= desdeMs }
}

/**
 * Cuánto después arranca de verdad la nueva. Su primer golpe puede caer unas milésimas antes de que empiece el archivo: entonces
 * se le da play desde donde sí hay canción, un poquito después, y no corrida.
 */
private fun retraso(faltan: Int, periodoMs: Double, desdeB: Long, posicionB: Long, velocidad: Double): Long =
    maxOf((faltan * periodoMs).roundToLong(), kotlin.math.ceil((posicionB - desdeB) / velocidad).toLong().coerceAtLeast(0))

/** Cuántos tiempos se asoma la nueva y cuántos se queda la que sale. En segundos se siente parecido con cualquier tempo. */
private fun medida(truco: TrucoDj, periodoMs: Double): Pair<Int, Int> = when (truco) {
    TrucoDj.SUBIDA -> (if (24 * periodoMs <= 17_000) 24 else 16) to 8
    else -> (listOf(32, 24, 16).firstOrNull { it * periodoMs <= 16_500 } ?: 16) to (if (16 * periodoMs <= 10_500) 16 else 8)
}

/** Las mezclas que se lucen. Necesitan más de las dos canciones; si algo falta, null y se hace una más sencilla. */
private fun mezclaConTruco(
    truco: TrucoDj, a: RejillaAutomix.Resultado, b: RejillaAutomix.Resultado, ea: EnergiaAutomix?, eb: EnergiaAutomix?,
    fin: Long, callada: Long, puntoA: Long, posicionB: Long, suena: Long, puntoB: Long, desdeMs: Long,
): PlanDj? {
    val pa = a.pulso
    val pb = b.pulso
    val p = pa.periodoMs
    val exacta = pb.periodoMs / p
    if (abs(exacta - 1) > AJUSTE_TEMPO || minOf(pa.confianza, pb.confianza) < 0.75) return null
    val velocidad = if (abs(exacta - 1) < 0.001) 1.0 else exacta
    val (antes, despues) = medida(truco, p)
    // El golpe es donde la nueva empieza a cantar, y antes de eso trae al menos un compás limpio.
    val kb = kotlin.math.ceil((puntoB - pb.periodoMs * 0.4 - pb.referenciaMs) / pb.periodoMs)
    val cambioB = pb.referenciaMs + kb * pb.periodoMs
    val limpios = minOf(antes, floor((cambioB - maxOf(suena, posicionB)) / pb.periodoMs + 0.2).toInt())
    if (limpios < LazosDj.TIEMPOS) return null
    if (limpios < antes && !LazosDj.sirveDeEntrada(eb, pb, cambioB - limpios * pb.periodoMs, pb.periodoMs)) return null
    val lazo = LazosDj.deSalida(ea, pa, puntoA, callada)
    val ultimoTiempo = (pa.ultimoGolpeMs + p).coerceIn(minOf(callada, puntoA + 24_000).toDouble(), fin.toDouble())
    val sigue: Boolean
    val ks: IntProgression
    if (truco == TrucoDj.SUBIDA) {
        // Primero termina su última frase; la tensión va después, con su compás. Cortarle la voz en pedacitos es otra cosa.
        if (lazo == null) return null
        sigue = false
        val desde = kotlin.math.ceil((puntoA + (TejedorDj.SUBIDA - 0.25) * p - pa.referenciaMs) / p).toInt()
        val hasta = floor((fin - 300 - 2 * p - pa.referenciaMs) / p).toInt()
        ks = desde..minOf(desde + 3, hasta)
    } else {
        sigue = ultimoTiempo - despues * p < puntoA - p * 0.5
        if (sigue && lazo == null) return null
        val ultimo = floor((minOf(ultimoTiempo - (if (sigue) 2 else despues) * p, puntoA + p * 0.5) - pa.referenciaMs) / p + 0.02).toInt()
        ks = ultimo - 3..ultimo
    }
    if (ks.isEmpty()) return null
    // El tiempo en el que sus dibujos de golpes coinciden mejor.
    val k = ks.maxBy { k ->
        val giro = Math.floorMod(((k - kb) * 4).roundToLong(), 16L).toInt()
        parecido(a.compas.graves, b.compas.graves, giro) + 0.8 * parecido(a.compas.agudos, b.compas.agudos, giro)
    }
    val cambio = pa.referenciaMs + k * p
    val inicio = (cambio - antes * p).roundToLong()
    if (inicio < desdeMs) return null
    val sale = if (truco == TrucoDj.SUBIDA) minOf(despues, floor((fin - 300 - cambio) / p).toInt()) else despues
    val completo = (cambio + sale * p).roundToLong()
    val quedan = floor((minOf(ultimoTiempo, fin - 300.0) - cambio) / p + 0.05)
    val finMezcla = if (sigue) completo else minOf(completo, fin)
    val faltan = antes - limpios
    val desdeB = (cambioB - antes * pb.periodoMs).roundToLong()
    return PlanDj(PaseDj.MEZCLA, inicio, cambio.roundToLong(), finMezcla, desdeB, cambioB.roundToLong(), p, velocidad,
        "${truco.nombre} · $antes tiempos antes y $sale después" + (if (abs(velocidad - 1) > 0.002) " · tempo ${"%+.1f".format((velocidad - 1) * 100)} %" else "") +
            (if (faltan > 0) " · repite $faltan de la nueva" else "") + if (sigue) " · alarga la que sale" else "",
        retrasoMs = retraso(faltan, p, desdeB, posicionB, velocidad),
        lazoA = lazo.takeIf { sigue || truco == TrucoDj.SUBIDA },
        relevaMs = if (sigue) (cambio + quedan * p).roundToLong() else finMezcla,
        entregaMs = if (sigue) minOf(completo, fin) else finMezcla,
        truco = truco)
}

private fun mezclaAlCompas(
    a: RejillaAutomix.Resultado, b: RejillaAutomix.Resultado, ea: EnergiaAutomix?, eb: EnergiaAutomix?,
    fin: Long, callada: Long, puntoA: Long, posicionB: Long, suena: Long, puntoB: Long, desdeMs: Long, afinidad: AfinidadAutomix,
    /** Los dos puntos son donde acaba y donde empieza la voz: con ellos se sabe cuánto se encimarían. */
    conVoces: Boolean,
    alargar: Boolean,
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
    // Lo que sigue al último golpe es la canción apagándose: un DJ ya no lo deja sonar. Pero el ritmo solo se midió
    // alrededor del punto; si después todavía hay música con fuerza, se cuenta con ella.
    val ultimoTiempo = (pa.ultimoGolpeMs + pa.periodoMs).coerceIn(minOf(callada, puntoA + 24_000).toDouble(), fin.toDouble())
    val giros = if (octava == 1.0) 0..3 else 0..0
    val doble = if (pa.periodoMs < TIEMPO_CORTO_MS) 2 else 1
    // La nueva va a la mitad: de cada dos tiempos de la que sale, solo uno es suyo, y ahí tiene que caer el golpe.
    val pasoB = if (octava == 0.5) 2 else 1
    var mejor: PlanDj? = null
    // Repetir un compás solo suena bien si el ritmo está clarísimo en las dos.
    val repetir = alargar && octava == 1.0 && minOf(pa.confianza, pb.confianza) >= 0.75 && afinidad != AfinidadAutomix.DISTANTE
    val lazoA = if (repetir) LazosDj.deSalida(ea, pa, puntoA, callada) else null
    // Con tonalidades lejanas, mucho rato juntas suena desafinado aunque el ritmo cuadre.
    for (tiempos in if (afinidad == AfinidadAutomix.DISTANTE) listOf(16, 8) else listOf(32, 16, 8)) {
        val mitad = tiempos / 2 * doble
        // Su golpe es donde agarra fuerza, pero antes tiene que presentarse [mitad] tiempos que sí se oigan.
        val minimo = maxOf(suena + (mitad - 0.75) * periodoB,
            minOf(puntoB - periodoB * 0.4, posicionB + PuntosDj.CORTE_INICIO_MS + mitad * periodoB))
        val primero = kotlin.math.ceil((minimo - pb.referenciaMs) / periodoB / pasoB) * pasoB
        val normal = if (pb.referenciaMs + primero * periodoB - mitad * periodoB < posicionB - 20) primero + pasoB else primero
        // ¿Canta antes de que alcance a presentarse? Si trae al menos un compás limpio, se repite para completar.
        val pegada = kotlin.math.ceil((puntoB - periodoB * 0.4 - pb.referenciaMs) / periodoB)
        val limpios = floor((pb.referenciaMs + pegada * periodoB - maxOf(suena, posicionB)) / periodoB + 0.2).toInt()
        val faltan = if (repetir && tiempos == 16 && pegada < normal && limpios in LazosDj.TIEMPOS until mitad &&
            LazosDj.sirveDeEntrada(eb, pb, pb.referenciaMs + (pegada - limpios) * periodoB, periodoB)) mitad - limpios else 0
        val kb = if (faltan > 0) pegada else normal
        val cambioB = pb.referenciaMs + kb * periodoB
        val desdeB = (if (faltan > 0) cambioB - mitad * periodoB else maxOf(posicionB.toDouble(), cambioB - mitad * periodoB)).roundToLong()
        val espera = (cambioB - desdeB) / velocidad
        // Cuánto antes del golpe empieza a cantar la nueva.
        val canta = ((cambioB - maxOf(puntoB, desdeB)) / velocidad).coerceAtLeast(0.0)
        // El golpe cae al terminar la última frase: la mezcla arranca con la que sale todavía cantando con todo. Esperar a
        // que acabara para no encimar voces dejaba varios segundos de puro ritmo, y ahí ya no hay nada que mezclar.
        // Si después ya casi no queda canción, un compás suyo la sigue: así su última frase se oye completa.
        val sigue = lazoA != null && tiempos == 16 && ultimoTiempo - mitad * pa.periodoMs < puntoA - pa.periodoMs * 0.5
        val tope = minOf(ultimoTiempo - (if (sigue) 2 * doble else mitad) * pa.periodoMs, puntoA + pa.periodoMs * 0.5)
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
        val completo = (cambio + mitad * pa.periodoMs).roundToLong()
        val finMezcla = if (sigue) completo else minOf(completo, fin)
        val quedan = floor((minOf(ultimoTiempo, fin - 300.0) - cambio) / pa.periodoMs + 0.05)
        val plan = PlanDj(PaseDj.MEZCLA, inicio, cambio.roundToLong(), finMezcla,
            desdeB, cambioB.roundToLong(), pa.periodoMs, velocidad,
            "$tiempos tiempos juntas" + (if (doble == 2) " (contados de dos en dos)" else "") + (if (abs(velocidad - 1) > 0.002) " · tempo ${"%+.1f".format((velocidad - 1) * 100)} %" else "") +
                (if (faltan > 0) " · repite $faltan tiempos de la nueva" else "") + if (sigue) " · alarga la que sale" else "",
            retrasoMs = retraso(faltan, pa.periodoMs, desdeB, posicionB, velocidad),
            lazoA = lazoA.takeIf { sigue },
            relevaMs = if (sigue) (cambio + quedan * pa.periodoMs).roundToLong() else finMezcla,
            entregaMs = if (sigue) minOf(completo, fin) else finMezcla)
        if (inicio < desdeMs || plan.duracionMs !in 3_000L..24_000L) continue
        mejor = plan
        if (tiempos == 8) break
        if (tiempos == 32 && (minOf(pa.confianza, pb.confianza) < 0.75 || pa.periodoMs * doble > 620)) continue
        // Dos voces peleando se oyen peor que una mezcla corta.
        val voces = if (conVoces) (puntoA - (cambio - canta)).coerceAtLeast(0.0) / plan.duracionMs
            else if (ea != null && eb != null) encimadas(ea, eb, plan) else null
        // La nueva va sin graves y más bajita hasta el golpe, así que en una mezcla normal las voces se turnan bien. En una
        // larga ya cansa, y con tonalidades lejanas desafina.
        val tolera = when {
            tiempos == 32 -> 0.25
            afinidad == AfinidadAutomix.DISTANTE -> 0.30
            conVoces -> 1.0
            else -> 0.55
        }
        if (voces == null || voces <= tolera) break
    }
    return mejor
}

/**
 * Amarra el ritmo de las dos mientras suenan, como la mano sobre el plato: al darle play a la nueva puede entrar unas
 * decenas de milisegundos corrida, y dos bombos separados 40 ms ya suenan a tropiezo. Lo corrige con un empujoncito de
 * velocidad: más fuerte antes del golpe, cuando la nueva todavía va bajita y sin graves, y suave después. Cada cambio de
 * velocidad cuesta, así que solo actúa si hace falta.
 */
internal class CorrectorDj(private val plan: PlanDj) {
    private companion object {
        const val LECTURAS = 12
        /** Lo que ya está procesado suena antes de que el cambio de velocidad se oiga. */
        const val EN_CAMINO_MS = 500.0
        const val FUERTE = 0.10
        const val SUAVE = 0.04
    }

    private val errores = ArrayList<Double>()
    private var espera = Long.MIN_VALUE
    private var regresa = 0L
    private var empujando = false
    private var intentos = 0
    private var ahora = 0L

    /** Lo último que se midió (ms que la nueva va adelantada). */
    var errorMs: Double? = null
        private set

    /** Lo primero que se midió: qué tan corrida entró, antes de corregir nada. */
    var primeroMs: Double? = null
        private set

    /** Está juntando lecturas: conviene preguntarle más seguido, para acabar antes del golpe. */
    val midiendo get() = !empujando && intentos < 4 && ahora >= espera

    /** Velocidad que hay que poner ahora, o null si se queda como está. */
    fun revisar(relojMs: Long, posicionA: Long, posicionB: Long): Double? {
        ahora = relojMs
        if (espera == Long.MIN_VALUE) espera = relojMs + 600
        if (empujando) {
            if (relojMs < regresa) return null
            empujando = false
            espera = relojMs + 1_000
            return plan.velocidadB
        }
        if (relojMs < espera || intentos >= 4) return null
        errores += (posicionB - plan.posicionB) / plan.velocidadB - (posicionA - plan.inicioMs)
        if (errores.size < LECTURAS) return null
        val orden = errores.sorted()
        errores.clear()
        val e = orden[orden.size / 2]
        // Lecturas que brincan no sirven para corregir nada.
        if (orden[orden.size - 3] - orden[2] > 40) return null
        errorMs = e
        if (primeroMs == null) primeroMs = e
        if (abs(e) < 10 || abs(e) > 260) {
            espera = relojMs + 2_500
            return null
        }
        intentos++
        // Lo justo para llegar derecha al golpe.
        val quedan = plan.cambioMs - posicionA - EN_CAMINO_MS
        val empuje = if (quedan > abs(e) / FUERTE * 0.6) (abs(e) / quedan).coerceIn((abs(e) / 1_500).coerceIn(0.01, SUAVE), FUERTE)
            else (abs(e) / 1_500).coerceIn(0.01, SUAVE)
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
