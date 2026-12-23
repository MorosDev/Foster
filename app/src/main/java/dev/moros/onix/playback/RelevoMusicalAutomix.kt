package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.math.roundToLong

internal data class VentanaDj(val potencia: Double, val mediosDestacados: Boolean, val potenciaGrave: Double, val potenciaMedia: Double = 0.0)

internal data class CentroDj(val centro: Float, val separarVoces: Boolean, val detalle: String?)

/** Compara el medio segundo anterior y posterior al relevo. La banda media sostenida
 * puede ser voz o un instrumento solista. Un golpe aislado no basta para estrechar la curva. */
internal class RelevoMusicalAutomix(val salida: EnergiaAutomix, val entrada: EnergiaAutomix) {
    private data class Opcion(val cambio: Double, val choque: Boolean)

    private fun evaluar(ms: Long, inicio: Long, posicion: Long, velocidad: Double): Opcion? {
        var aAntes = 0.0
        var aLuego = 0.0
        var bAntes = 0.0
        var bLuego = 0.0
        var juntas = 0
        for (offset in -375L..375L step 250L) {
            val a = salida.ventanaDj(ms + offset) ?: return null
            val b = entrada.ventanaDj(posicion + ((ms + offset - inicio) * velocidad).roundToLong()) ?: return null
            if (a.mediosDestacados && b.mediosDestacados) juntas++
            if (offset < 0) {
                aAntes += a.potencia
                bAntes += b.potencia
            } else {
                aLuego += a.potencia
                bLuego += b.potencia
            }
        }
        // Premiar la caída de A y el crecimiento de B, sin elegir un hueco de las dos pistas.
        val cambio = if (aAntes > 0.0002 && bLuego > 0.0002)
            (aAntes - aLuego) / (aAntes + aLuego) + (bLuego - bAntes) / (bLuego + bAntes)
        else -1.0
        return Opcion(cambio, juntas >= 3)
    }

    /** Sin una pareja de golpes, probar si al mover la entrada se encuentran dos cambios
     * claros de energía. No cambiar un plan que ya tiene un buen punto de relevo. */
    fun porIntensidad(inicio: Long, fin: Long, posicion: Long, centro: Float): RelevoDj? {
        val base = inicio + ((fin - inicio) * centro).roundToLong()
        var mejor: RelevoDj? = null
        var nota = 1.0
        for (ajuste in listOf(0L, -250L, 250L, -500L, 500L)) {
            val plan = inicio + ajuste
            val duracion = fin - plan
            if (duracion !in 4_000L..12_000L) continue
            for (ms in base - 1_000L..base + 1_000L step 250L) {
                if (ms - plan !in duracion / 4..3 * duracion / 4) continue
                val opcion = evaluar(ms, plan, posicion, 1.0) ?: continue
                val calidad = opcion.cambio - abs(ajuste) / 2500.0 - abs(ms - base) / 5000.0
                if (!opcion.choque && calidad > nota) {
                    mejor = RelevoDj(plan, ms)
                    nota = calidad
                }
            }
        }
        return mejor
    }

    fun elegir(
        inicio: Long, fin: Long, posicion: Long, velocidad: Double, centro: Float,
        pulso: PulsoAutomix?, acentoFijo: Boolean,
    ): CentroDj {
        val duracion = fin - inicio
        val base = inicio + (duracion * centro).roundToLong()
        val original = evaluar(base, inicio, posicion, velocidad) ?: return CentroDj(centro, false, null)
        var elegido = base
        var mejor = original
        // Conservar los acentos emparejados. En una rejilla, moverse solo por pulsos enteros.
        val paso = pulso?.periodoMs ?: 250.0
        var nota = original.cambio + 0.45
        if (!acentoFijo) for (i in -5..5) {
            val ms = base + (i * paso).roundToLong()
            if (i == 0 || abs(ms - base) > 1_250 || ms - inicio !in duracion / 4..3 * duracion / 4) continue
            if (pulso != null && ms !in pulso.primerGolpeMs..pulso.ultimoGolpeMs) continue
            val opcion = evaluar(ms, inicio, posicion, velocidad) ?: continue
            if (opcion.choque || opcion.cambio < 0.0) continue
            val valor = opcion.cambio - abs(ms - base) / 2500.0 + (if (original.choque) 1.2 else 0.0)
            if (valor > nota) {
                elegido = ms
                mejor = opcion
                nota = valor
            }
        }
        val detalle = when {
            mejor.choque -> "Posibles voces simultáneas · relevo breve"
            elegido == base -> null
            original.choque -> "Menos coincidencia de posibles voces · relevo ${elegido - base} ms"
            else -> "Cambio de intensidad · relevo ${elegido - base} ms"
        }
        return CentroDj((elegido - inicio).toFloat() / duracion, mejor.choque, detalle)
    }
}

/** Transferir el grave en torno al golpe o a la subida de B, sin acelerar el resto
 * del fundido. Se usa la misma envolvente para estimar la presencia y reproducirla. */
internal fun RelevoMusicalAutomix.intercambiarGraves(
    fundido: FundidoAutomix, inicio: Long, fin: Long, posicion: Long, velocidad: Double, golpe: Boolean,
): FundidoAutomix {
    val dj = fundido.dj ?: return fundido
    if (dj.recorte == 0f || dj.separarVoces || fin - inicio < 4_000L) return fundido
    val centro = ((fin - inicio) * fundido.centro).roundToLong()
    var antesA = 0.0
    var despuesA = 0.0
    var antesB = 0.0
    var despuesB = 0.0
    var totalA = 0.0
    var totalB = 0.0
    for (offset in -375L..375L step 250L) {
        val a = salida.ventanaDj(inicio + centro + offset) ?: return fundido
        val b = entrada.ventanaDj(posicion + ((centro + offset) * velocidad).roundToLong()) ?: return fundido
        if (a.mediosDestacados && b.mediosDestacados) return fundido
        if (offset < 0) {
            antesA += a.potenciaGrave
            totalA += a.potencia
            antesB += b.potenciaGrave
        } else {
            despuesA += a.potenciaGrave
            despuesB += b.potenciaGrave
            totalB += b.potencia
        }
    }
    if (antesA < maxOf(0.0002, totalA * 0.15) || despuesB < maxOf(0.0002, totalB * 0.15)) return fundido
    val cambio = when {
        golpe && dj.tipo == TransicionDj.RITMO -> dj.pulsoSalida?.periodoMs?.roundToLong()?.coerceIn(360L, 750L) ?: 500L
        golpe -> 600L
        antesA > 1.6 * despuesA || despuesB > 1.6 * antesB -> 950L
        else -> return fundido
    }
    return fundido.copy(dj = dj.copy(intercambioMs = cambio, recorte = maxOf(dj.recorte, 0.75f)))
}
