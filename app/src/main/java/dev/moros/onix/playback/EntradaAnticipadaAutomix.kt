package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.math.roundToLong

/** Opción adicional de lab. La entrada habitual sigue disponible hasta que el segundo motor esté listo. */
internal data class EntradaAnticipadaDj(
    val inicioMs: Long,
    val relevoMs: Long,
    val motivo: String,
    val picoSalida: Float,
    val picoEntrada: Float,
    val presenciaAnteriorMs: Long? = null,
    val porAcentos: Boolean = false,
) {
    fun aplicar(base: FundidoAutomix, fin: Long): FundidoAutomix {
        val dj = base.dj ?: return base
        val tipo = if (presenciaAnteriorMs != null && dj.tipo == TransicionDj.CONTRASTE)
            TransicionDj.CAPAS else dj.tipo
        return base.copy(duracionMs = fin - inicioMs, motivo = motivo,
            dj = dj.copy(tipo = tipo, picoEntrada = picoEntrada, picoSalida = picoSalida))
    }

    fun vigente(posicion: Long, dj: Boolean, alinear: Boolean, frase: Boolean) =
        dj && alinear && !frase && posicion <= inicioMs + 100L
}

private data class CambioDj(val ms: Long, val fuerza: Double)

// Comparar un segundo a cada lado. Un ataque aislado no debe desplazar toda la mezcla.
private fun EnergiaAutomix.cambios(borde: Long, entrada: Boolean, limite: Long): List<CambioDj> {
    val opciones = mutableListOf<CambioDj>()
    val signo = if (entrada) 1 else -1
    for (distancia in 2_500L..limite step 250L) {
        val ms = borde + signo * distancia
        var fuerte = 0.0
        var suave = 0.0
        var presentes = 0
        var cobertura = 0
        for (offset in 125L..875L step 250L) {
            val a = ventanaDj(ms + signo * offset)?.potencia ?: break
            val b = ventanaDj(ms - signo * offset)?.potencia ?: break
            fuerte += a
            suave += b
            if (a > 0.0001 && a > b) presentes++
            cobertura++
        }
        if (cobertura == 4 && presentes >= 3 && fuerte > suave * 2.5)
            opciones += CambioDj(ms, (fuerte - suave) / (fuerte + suave))
    }
    val elegidos = mutableListOf<CambioDj>()
    for (c in opciones.sortedByDescending { it.fuerza }) {
        if (elegidos.none { abs(it.ms - c.ms) < 1_000L }) elegidos += c
        if (elegidos.size == 6) break
    }
    return elegidos
}

/** Examina todo el solapamiento propuesto, incluido el tiempo anterior a la ventana de la 1314.
 * Los medios son una señal conservadora de posible voz, no una separación de instrumentos. */
private fun presenciaCompartida(
    a: EnergiaAutomix, b: EnergiaAutomix, inicio: Long, fin: Long, posicion: Long, velocidad: Double,
    relevo: Long, especial: Boolean,
): Double? {
    var compartidas = 0
    var juntas = 0
    var consecutivas = 0
    var hueco = 0
    var ventanas = 0
    for (t in inicio + 125L until fin step 250L) {
        val x = a.ventanaDj(t) ?: return null
        val y = b.ventanaDj(posicion + ((t - inicio) * velocidad).roundToLong()) ?: return null
        ventanas++
        if (minOf(x.potencia, y.potencia) >= 0.00001) compartidas++
        hueco = if (maxOf(x.potencia, y.potencia) < 0.00001) hueco + 1 else 0
        if (hueco >= 3) return null
        if (x.mediosDestacados && y.mediosDestacados) {
            juntas++
            consecutivas++
            if (especial || consecutivas >= 4 || (consecutivas >= 2 && abs(t - relevo) <= 750)) return null
        } else consecutivas = 0
    }
    if (compartidas < 12 || juntas * 10 > ventanas) return null
    return (compartidas - 2.0 * juntas) / ventanas
}

/** Calcula hacia atrás desde el relevo. Todas las posiciones de la salida son absolutas.
 * El recorte inicial de B se conserva. Solo su tiempo reproducido se escala con el tempo. */
internal fun entradaAnticipadaDj(
    base: FundidoAutomix, fin: Long, posicion: Long, disponible: Long,
    a: EnergiaAutomix, b: EnergiaAutomix, pulsoEntrada: PulsoAutomix?,
    instrumentales: Boolean, acentoPrevio: Boolean,
    afinidad: AfinidadAutomix = AfinidadAutomix.INCIERTA,
): EntradaAnticipadaDj? {
    val dj = base.dj ?: return null
    if (dj.tipo == TransicionDj.CONTRASTE || afinidad == AfinidadAutomix.DISTANTE) return null
    val pa = dj.pulsoSalida
    val pb = pulsoEntrada
    val ritmo = dj.tipo == TransicionDj.RITMO
    val velocidad = dj.velocidadEntrada
    if (ritmo && (pa == null || pb == null || minOf(pa.confianza, pb.confianza) < 0.70)) return null
    // No sustituir el relevo largo por acentos que ya encontró la mezcla en capas.
    if (!ritmo && acentoPrevio && base.duracionMs >= 10_000L) return null
    val techo = when {
        ritmo -> 20_000L
        instrumentales -> 24_000L
        else -> 16_000L
    }
    val maximo = minOf(techo, disponible, fin / 2)
    val minimo = maxOf(if (ritmo) 12_000L else 10_000L, base.duracionMs + 1_000L)
    if (maximo < minimo) return null
    var mejor: EntradaAnticipadaDj? = null
    var mejorNota = Double.NEGATIVE_INFINITY
    fun probar(propuesto: Long, punto: Long, fuerza: Double, motivo: String) {
        var inicio = propuesto
        var relevo = punto
        if (ritmo && pa != null && pb != null) {
            inicio = entradaAlPulso(propuesto, pa, pb, posicion, 2_000L, velocidad).inicioMs ?: return
            val paso = ((punto - pa.referenciaMs) / pa.periodoMs).roundToLong()
            relevo = (pa.referenciaMs + paso * pa.periodoMs).roundToLong()
            val periodo = pb.periodoMs / velocidad / pa.periodoMs
            val deriva = minOf(abs(periodo - 1), abs(periodo / 2 - 1), abs(periodo * 2 - 1)) * (fin - inicio)
            if (deriva > 85 || pa.ultimoGolpeMs < relevo + 1_000 ||
                pb.ultimoGolpeMs < posicion + (relevo - inicio + 1_000) * velocidad) return
        }
        val ms = fin - inicio
        if (ms !in minimo..maximo || relevo - inicio !in ms / 4..3 * ms / 4) return
        val presencia = presenciaCompartida(a, b, inicio, fin, posicion, velocidad, relevo, ms > 20_000L) ?: return
        if (fuerza == 0.0 && presencia < 0.70) return
        // La afinidad solo desempata entre opciones que ya superaron los controles musicales.
        val objetivo = (if (ritmo) 16_000 else 12_000) + (if (afinidad.afin) 4_000 else 0)
        val nota = fuerza + presencia - abs(ms - objetivo) / 30_000.0
        if (nota > mejorNota) {
            // Incluir el regreso progresivo a 1× y un margen para la anticipación de Media3.
            val hasta = posicion + (ms * maxOf(velocidad, 1.0)).roundToLong() + 250L
            mejor = EntradaAnticipadaDj(inicio, relevo, motivo, a.picoEntre(inicio, fin), b.picoEntre(posicion, hasta))
            mejorNota = nota
        }
    }

    val caidas = a.cambios(fin, false, maximo * 3 / 4)
    val subidas = b.cambios(posicion, true, (maximo * velocidad * 0.75).roundToLong())
    for (caida in caidas) for (subida in subidas) {
        val inicio = caida.ms - ((subida.ms - posicion) / velocidad).roundToLong()
        probar(inicio, caida.ms, caida.fuerza + subida.fuerza, "Caída del final y subida de la entrada")
    }
    if (ritmo && pa != null) {
        // Sin cambio de intensidad también se puede compartir un número entero de compases.
        for (compases in 4..16) {
            val ms = (compases * 4 * pa.periodoMs).roundToLong()
            if (ms in minimo..maximo) probar(fin - ms, fin - ms / 2, 0.0, "Pulsos compatibles · $compases compases previstos")
        }
    } else if (pa == null || pb == null) {
        // Dar más espacio a una intro o cola suave incluso cuando solo un extremo cambia.
        for (c in caidas) probar(c.ms - 6_000, c.ms, c.fuerza * 0.5, "Entrada en la caída de intensidad")
        for (c in subidas) probar(fin - 6_000 - (c.ms - posicion), fin - 6_000, c.fuerza * 0.5, "Introducción progresiva")
        if (!acentoPrevio && dj.tipo == TransicionDj.CAPAS) {
            val duraciones = if (afinidad.afin) listOf(16_000L, 14_000L, 12_000L, 10_000L)
                else listOf(12_000L, 10_000L)
            for (ms in duraciones) {
                val centro = dj.centro(fin - ms, fin, false)
                probar(fin - ms, fin - ms + (ms * centro).roundToLong(), 0.0, "Capas con presencia sostenida")
            }
        }
    }
    return mejor
}

/** Si el plan habitual deja poco tiempo con ambas pistas audibles, comparar otras
 * entradas locales. Nunca desplazar las dos rejillas, la frase confirmada ni el recorte. */
internal fun RelevoMusicalAutomix.entradaConPresencia(
    base: FundidoAutomix, fin: Long, margen: Long, posicion: Long, disponible: Long,
    anterior: EntradaAnticipadaDj?, inicioNormal: Long, golpeNormal: Long?,
    acentosA: List<AcentoAutomix>, acentosB: List<AcentoAutomix>, pulsoEntrada: PulsoAutomix?,
    afinidad: AfinidadAutomix, volumenA: Float, volumenB: Float,
): EntradaAnticipadaDj? {
    val dj = base.dj ?: return null
    if (dj.tipo == TransicionDj.RITMO || dj.velocidadEntrada != 1.0 ||
        (dj.pulsoSalida != null && pulsoEntrada != null) || afinidad == AfinidadAutomix.DISTANTE) return null
    val finMezcla = fin - margen
    val previo = anterior?.inicioMs ?: inicioNormal
    val contraste = dj.tipo == TransicionDj.CONTRASTE
    val maximo = minOf(disponible, fin / 2, if (contraste) 12_000L else 16_000L)
    val minimo = maxOf(8_000L, fin - previo + 750L)
    if (maximo < minimo) return null

    fun estimar(plan: EntradaAnticipadaDj?): Long? {
        val inicio = plan?.inicioMs ?: inicioNormal
        val golpe = if (plan == null) golpeNormal else plan.relevoMs
        val f = plan?.aplicar(base, fin) ?: base
        val centro = if (golpe == null) dj.centro(inicio, finMezcla, false)
            else (golpe - inicio).toFloat() / (finMezcla - inicio)
        val ajuste = elegir(inicio, finMezcla, posicion, 1.0, centro, null, golpe != null)
        val ajustado = f.copy(centro = ajuste.centro, dj = f.dj?.copy(separarVoces = ajuste.separarVoces))
        val anclado = plan?.porAcentos ?: (golpeNormal != null)
        val conGraves = intercambiarGraves(ajustado, inicio, finMezcla, posicion, 1.0, anclado)
        return presencia(conGraves, inicio, finMezcla, posicion, 1.0, volumenA, volumenB, true).estimadaMs
    }

    val compartida = estimar(anterior) ?: return null
    if (compartida >= 5_000L) return null
    var mejor: EntradaAnticipadaDj? = null
    var mejorNota = Double.NEGATIVE_INFINITY
    // Si ya había un golpe acordado, exigir otro par de ataques para sustituirlo.
    // En contraste, sin dos ataques claros se mantiene el relevo breve.
    for (ms in 8_000L..maximo step 500L) {
        if (ms + 240 < minimo) continue
        val centro = dj.centro(fin - ms, finMezcla, false)
        val par = relevoPorAcentos(fin - ms, fin, posicion, centro, acentosA, acentosB, maximoMs = maximo)
        if (par == null && (contraste || golpeNormal != null || anterior != null)) continue
        val inicio = par?.inicioMs ?: (fin - ms)
        val duracion = fin - inicio
        if (duracion !in minimo..maximo) continue
        val punto = par?.golpeMs ?: (inicio + ((finMezcla - inicio) * centro).roundToLong())
        val cobertura = presenciaCompartida(salida, entrada, inicio, fin, posicion, 1.0, punto, false) ?: continue
        if (cobertura < 0.70) continue
        val motivo = when {
            contraste -> "Capas por acentos en lugar del cambio breve"
            par != null -> "Acentos con más presencia compartida"
            else -> "Entrada progresiva con más presencia compartida"
        }
        val propuesta = EntradaAnticipadaDj(inicio, punto, motivo, salida.picoEntre(inicio, fin),
            entrada.picoEntre(posicion, posicion + duracion + 250L), compartida, par != null)
        val conjunta = estimar(propuesta) ?: continue
        if (conjunta < maxOf(4_000L, compartida + 1_000L)) continue
        // Entre 5 y 8 s, priorizar un par de acentos y la opción menos invasiva.
        val objetivo = if (conjunta in 5_000L..8_000L) 2_000 else 0
        val nota = objetivo + minOf(conjunta, 6_500L) - maxOf(0L, conjunta - 8_000L) * 0.5 -
            duracion * 0.08 + (if (par != null) 300 else 0)
        if (nota > mejorNota) {
            mejorNota = nota
            mejor = propuesta
        }
    }
    return mejor
}
