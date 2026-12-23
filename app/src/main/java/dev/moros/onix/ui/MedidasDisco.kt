package dev.moros.onix.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Dónde va cada cosa del tocadiscos en el lugar que haya, en dp. Está dibujado para 390 de ancho: en otro celular todo crece o
 * se achica parejo. [cabeza] = lo que ocupa "Sonando desde" arriba; [tope] = donde empieza el título.
 *
 * El brazo cuelga de arriba a la derecha y mide siempre lo mismo, así que para poner la aguja a cierta distancia del centro solo
 * hay un ángulo: el del triángulo que hacen el pivote, el centro del disco y la aguja.
 */
internal class MedidasDisco(ancho: Float, tope: Float, cabeza: Float) {
    /** En un celular bajito el disco se achica para que la etiqueta quepa entera arriba del título. */
    val escala = min(ancho / 390f, tope / 480f)
    val centro = Offset(150f * escala + (ancho - 390f * escala) / 2f, cabeza + (tope - cabeza) * 0.45f)
    val radio = 302f * escala
    val etiqueta = radio * 0.352f
    val pivote = Offset(centro.x + 202f * escala, cabeza / 2f + 12f)

    /** Donde empieza y donde acaba la canción, medido desde el centro. */
    val afuera = 222f * escala
    val adentro = 124f * escala
    /** El brazo en descanso, fuera del disco. */
    val descanso = 300f * escala

    private val hastaCentro = (centro - pivote).getDistance()
    val brazo = hastaCentro * 0.905f

    fun radioDe(avance: Float) = afuera - avance.coerceIn(0f, 1f) * (afuera - adentro)
    fun avanceDe(radio: Float) = ((afuera - radio) / (afuera - adentro)).coerceIn(0f, 1f)

    /** Hacia dónde apunta el brazo (radianes) para que la aguja quede a [radio] del centro. */
    fun angulo(radio: Float): Float {
        val d = hastaCentro
        val cos = ((brazo * brazo + d * d - radio * radio) / (2f * brazo * d)).coerceIn(-1f, 1f)
        return atan2(centro.y - pivote.y, centro.x - pivote.x) - acos(cos)
    }

    fun aguja(radio: Float): Offset = angulo(radio).let { a -> pivote + Offset(cos(a), sin(a)) * brazo }

    /** ¿Ese toque agarra el brazo? Vale el último tramo, que es de donde uno lo tomaría. */
    fun tomaElBrazo(toque: Offset, radio: Float): Boolean {
        val punta = aguja(radio)
        val desde = pivote + (punta - pivote) * 0.6f
        val tramo = punta - desde
        val t = (((toque - desde).x * tramo.x + (toque - desde).y * tramo.y) / tramo.getDistanceSquared()).coerceIn(0f, 1f)
        return (toque - (desde + tramo * t)).getDistance() <= 32f
    }

    fun enElDisco(toque: Offset) = (toque - centro).getDistance() <= radio
}

/** Una vuelta completa del disco adelanta esto. */
internal const val MS_POR_VUELTA = 8_000f

/** Cuánto giró el dedo alrededor del centro (grados, con signo) entre dos lugares; 0 si va casi encima del centro. */
internal fun giroEntre(centro: Offset, antes: Offset, ahora: Offset): Float {
    val a = antes - centro
    val b = ahora - centro
    // Pegado al centro, un milímetro de dedo daría media vuelta.
    if (hypot(a.x, a.y) < 24f || hypot(b.x, b.y) < 24f) return 0f
    var d = (atan2(b.y, b.x) - atan2(a.y, a.x)) * 180f / PI.toFloat()
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return d
}
