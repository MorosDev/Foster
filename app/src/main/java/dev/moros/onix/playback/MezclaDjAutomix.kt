package dev.moros.onix.playback

import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** Las etiquetas son una pista secundaria. El audio del tramo determina si cabe un cruce largo. */
internal enum class EstiloDj(val nombre: String, private vararg val etiquetas: String) {
    ELECTRONICA("Electrónica", "techno", "house", "trance", "edm", "phonk", "electronic", "jumpstyle", "dance", "electronica", "drum and bass", "dubstep", "synthwave"),
    URBANO("Urbano", "rap", "trap", "hip hop", "reggaeton", "dembow", "r&b", "urbano"),
    TROPICAL("Tropical", "cumbia", "salsa", "bachata", "merengue"),
    REGIONAL("Regional", "regional mexicano", "corrido", "corridos", "norteno", "banda", "ranchera"),
    ROCK("Rock", "rock", "metal", "punk", "grunge"),
    SUAVE("Acústico o ambiental", "acoustic", "acustico", "ambient", "classical", "instrumental", "folk", "lo fi", "piano", "soundtrack"),
    POP("Pop", "pop");

    companion object {
        fun de(tags: List<String>): EstiloDj? = tags.firstNotNullOfOrNull { tag ->
            val texto = " " + java.text.Normalizer.normalize(tag.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "").replace('-', ' ') + " "
            entries.firstOrNull { estilo -> estilo.etiquetas.any { " $it " in texto } }
        }
    }
}

internal data class TramoDj(
    val suaveMs: Long, val graves: Double, val pico: Float, val estilo: EstiloDj?,
    val pulso: PulsoAutomix?, val ataques: List<AcentoAutomix>,
) {
    val descripcion get() = estilo?.nombre ?: when {
        graves >= 0.30 -> "Graves marcados"
        pulso != null -> "Rítmico"
        suaveMs >= 1_500 -> "Suave"
        else -> "Sin etiqueta"
    }
}

internal enum class TransicionDj(val nombre: String) {
    RITMO("Mezcla al pulso"), CAPAS("Mezcla en capas"), SUBIDA("Entrada progresiva"), CONTRASTE("Cambio por contraste")
}

internal data class MezclaDjAutomix(
    val tipo: TransicionDj, val estilos: String, val recorte: Float,
    val picoSalida: Float, val picoEntrada: Float, val pulsoSalida: PulsoAutomix?,
    val suaveSalida: Long, val suaveEntrada: Long,
    val velocidadEntrada: Double = 1.0,
    val separarVoces: Boolean = false,
    val relevoPercusivo: Boolean = false,
    val intercambioMs: Long = 0,
) {
    // El relevo se sitúa entre la llegada de la intro y la caída del final. Si hay
    // rejilla fiable, aproximarlo al pulso saliente más próximo sin inventar golpes.
    fun centro(inicio: Long, fin: Long, alinear: Boolean): Float {
        val duracion = (fin - inicio).coerceAtLeast(1L)
        val objetivo = ((duracion - suaveSalida + suaveEntrada) / (2f * duracion)).coerceIn(0.27f, 0.73f)
        val p = pulsoSalida ?: return objetivo
        if (!alinear || tipo != TransicionDj.RITMO) return objetivo
        val paso = round((inicio + objetivo * duracion - p.referenciaMs) / p.periodoMs)
        val golpe = (p.referenciaMs + paso * p.periodoMs).roundToLong()
        return if (golpe in p.primerGolpeMs..p.ultimoGolpeMs) ((golpe - inicio).toFloat() / duracion).coerceIn(0.2f, 0.8f)
            else objetivo
    }

    /** x = 0,5 en el relevo. En capas la zona compartida es ancha. En contraste es breve. */
    fun proporcion(x: Float): Float {
        val s = x * x * (3f - 2f * x)
        // Si se solapan dos posibles voces, acortar la zona de ganancias similares.
        if (separarVoces) return s * s * (3f - 2f * s)
        val lado = 2f * x - 1f
        return when (tipo) {
            TransicionDj.CAPAS -> 0.5f + lado * (0.28f + 0.22f * lado * lado)
            TransicionDj.RITMO -> 0.5f + lado * (0.20f + 0.30f * lado * lado)
            TransicionDj.SUBIDA -> 0.65f * x + 0.35f * s
            TransicionDj.CONTRASTE -> 0.35f * x + 0.65f * s * s * (3f - 2f * s)
        }.coerceIn(0f, 1f)
    }

    /** Acercar las ganancias a potencia constante solo donde los picos analizados dejan margen. */
    fun nivel(x: Float): Float {
        val pico = (1f - x) * picoSalida + x * picoEntrada
        val potencia = 1f / sqrt(x * x + (1f - x) * (1f - x))
        return minOf(potencia, 1.32f, 0.96f / pico.coerceAtLeast(0.01f)).coerceAtLeast(1f)
    }

    fun relevo(progreso: Float, centro: Float, duracionMs: Long = 0L): Float {
        val normal = if (tipo == TransicionDj.RITMO) 0.08f else 0.16f
        val ancho = if (intercambioMs > 0 && duracionMs > 0)
            minOf(normal, intercambioMs / (2f * duracionMs)) else normal
        val x = ((progreso - centro) / (2 * ancho) + 0.5f).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
}

/** Relación de velocidades necesaria para igualar los pulsos, también a medio/doble tiempo. */
private fun relacionDePulsos(a: PulsoAutomix, b: PulsoAutomix): Double {
    val razon = b.periodoMs / a.periodoMs
    return when {
        razon > 1.5 -> razon / 2
        razon < 0.75 -> razon * 2
        else -> razon
    }
}

// Cuatro pasos en el último tramo. El reloj de la saliente se detiene también al pausar.
internal fun velocidadDeRelevo(inicial: Double, restanteMs: Long): Float {
    val pasos = (restanteMs.coerceIn(0L, 2_000L) / 500L)
    return (1.0 + (inicial - 1.0) * pasos / 4).toFloat()
}

internal fun mezclaDj(
    a: TramoDj, b: TramoDj, fin: Long, posicionEntrada: Long, alinear: Boolean,
    permitirTempo: Boolean = true,
): FundidoAutomix {
    val suaves = a.suaveMs + b.suaveMs
    val pa = a.pulso
    val pb = b.pulso
    val distintos = a.estilo != null && b.estilo != null && a.estilo != b.estilo
    val ambiental = a.estilo == EstiloDj.SUAVE || b.estilo == EstiloDj.SUAVE
    val pista = a.estilo == EstiloDj.ELECTRONICA && b.estilo == EstiloDj.ELECTRONICA
    val baile = a.estilo == EstiloDj.TROPICAL && b.estilo == EstiloDj.TROPICAL
    val bajos = minOf(a.graves, b.graves)
    val compasesMs = ((pa?.periodoMs ?: 500.0) * (if (pista || baile) 20 else 16)).roundToLong()
    val base = maxOf(compasesMs, suaves + 4_000L).coerceIn(6_000L, 11_600L)
    var largo = base
    var velocidad = 1.0
    val sincronizable = if (alinear && pa != null && pb != null && !ambiental) {
        val razon = relacionDePulsos(pa, pb)
        val firmes = minOf(pa.confianza, pb.confianza) >= 0.70 &&
            pa.ultimoGolpeMs - pa.primerGolpeMs >= 7 * pa.periodoMs &&
            pb.ultimoGolpeMs - pb.primerGolpeMs >= 7 * pb.periodoMs
        fun encajan(ms: Long): Boolean {
            val factor = if (permitirTempo && firmes && razon in 0.975..1.025 &&
                abs(razon - 1) * ms > 45) razon else 1.0
            if (abs(razon / factor - 1) * ms > 85 ||
                pa.ultimoGolpeMs < fin - ms / 2 || pb.ultimoGolpeMs < posicionEntrada + ms * factor / 2) return false
            val inicio = entradaAlPulso(fin - ms, pa, pb, posicionEntrada, velocidadEntrada = factor).inicioMs
                ?: return false
            if (fin - inicio > 12_000L) return false
            largo = ms
            velocidad = factor
            return true
        }
        // Intentar un compás adicional solo si la rejilla medida cubre la nueva entrada.
        val extendido = (base + (4 * pa.periodoMs).roundToLong()).coerceAtMost(11_600L)
        (firmes && extendido > base && encajan(extendido)) || encajan(base)
    } else false
    val densas = a.ataques.size >= 12 && b.ataques.size >= 12
    val tipo = when {
        sincronizable && (!distintos || bajos >= 0.22) -> TransicionDj.RITMO
        b.suaveMs >= 1_750L && b.suaveMs > a.suaveMs -> TransicionDj.SUBIDA
        suaves >= 2_000L || ambiental -> TransicionDj.CAPAS
        distintos || (pa != null && pb != null) || densas -> TransicionDj.CONTRASTE
        else -> TransicionDj.CAPAS
    }
    val duracion = when (tipo) {
        TransicionDj.RITMO -> largo
        TransicionDj.CONTRASTE -> (if (distintos) 4_250L else 5_000L) + suaves
        TransicionDj.SUBIDA -> maxOf(8_000L, suaves + 5_000L)
        TransicionDj.CAPAS -> maxOf(if (ambiental) 9_000L else 7_000L, suaves + 5_500L)
    }.coerceAtMost(12_000L)
    val recorte = when {
        ambiental || bajos < 0.08 -> 0f
        bajos >= 0.24 -> 0.82f
        else -> 0.55f
    }
    val mezcla = MezclaDjAutomix(tipo, "${a.descripcion} → ${b.descripcion}", recorte,
        a.pico, b.pico, pa, a.suaveMs, b.suaveMs, if (tipo == TransicionDj.RITMO) velocidad else 1.0)
    val motivo = when (tipo) {
        TransicionDj.RITMO -> if (largo > base) "Cruce ampliado por pulsos estables" else "Pulsos estables con poca deriva"
        TransicionDj.CONTRASTE -> "Relevo breve para separar los ataques"
        TransicionDj.SUBIDA -> "La entrada gana fuerza después de la introducción"
        TransicionDj.CAPAS -> "Más tiempo con ambas pistas presentes"
    }
    return FundidoAutomix(duracion, mezcla.centro(fin - duracion, fin, alinear), motivo, true, suaves, mezcla)
}

internal data class RelevoDj(val inicioMs: Long, val golpeMs: Long, val percutido: Boolean = false)

/** Si no hay dos rejillas compatibles, emparejar ataques cerca del relevo audible.
 * Un acento en la primera décima del fundido apenas se escucharía. */
internal fun relevoPorAcentos(
    inicio: Long, fin: Long, posicionEntrada: Long, centro: Float,
    salida: List<AcentoAutomix>, entrada: List<AcentoAutomix>,
    preferirPercusion: Boolean = false, maximoMs: Long = 12_000L,
): RelevoDj? {
    val objetivo = inicio + ((fin - inicio) * centro).roundToLong()
    var mejor: RelevoDj? = null
    var puntuacion = 0.0
    for (b in entrada) {
        val previsto = inicio + b.ms - posicionEntrada
        if (b.fuerza < 0.9f || abs(previsto - objetivo) > 750L) continue
        for (a in salida) {
            val ajuste = a.ms - previsto
            if (a.fuerza < 0.9f || abs(ajuste) > 240L || abs(a.ms - objetivo) > 750L) continue
            val duracion = fin - (inicio + ajuste)
            if (duracion !in 4_000L..maximoMs || (fin - a.ms) !in duracion / 4..3 * duracion / 4) continue
            // A tonalidades distantes, preferir dos ataques brillantes dentro del mismo margen temporal.
            val percutido = preferirPercusion && a.percusion && b.percusion
            val calidad = (if (percutido) 2.0 else 1.0) * minOf(a.fuerza, b.fuerza) /
                (1.0 + abs(ajuste) / 240.0 + abs(a.ms - objetivo) / 750.0)
            if (calidad > puntuacion) {
                mejor = RelevoDj(inicio + ajuste, a.ms, percutido)
                puntuacion = calidad
            }
        }
    }
    return mejor
}
