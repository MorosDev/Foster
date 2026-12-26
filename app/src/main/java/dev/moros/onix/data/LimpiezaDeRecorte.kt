package dev.moros.onix.data

import dev.moros.onix.data.MascaraDeRecorte.LADO
import dev.moros.onix.data.MascaraDeRecorte.acuerdo
import dev.moros.onix.data.MascaraDeRecorte.crecer
import dev.moros.onix.data.MascaraDeRecorte.decide
import dev.moros.onix.data.MascaraDeRecorte.estirar
import dev.moros.onix.data.MascaraDeRecorte.promedio
import dev.moros.onix.data.MascaraDeRecorte.trozos
import kotlin.math.sqrt

/**
 * Antes de juntar lo que vieron los dos modelos, se le quita a cada uno lo que se equivoca solo: el de personas se imagina ropa y orillas donde nada
 * más hay fondo, y el otro toma por figura un título que apenas roza a quien canta. Sin Android, en cuadros de [LADO] × [LADO] por renglones.
 */
internal object LimpiezaDeRecorte {
    /** Con cuántas veces menos puntos se busca el color del fondo: cambia despacio y a todo su tamaño saldría caro. */
    private const val MENOS = 4

    /** [figura] y [persona] ya sin lo que no era de nadie. */
    fun limpiar(rojo: FloatArray, verde: FloatArray, azul: FloatArray, figura: FloatArray, persona: FloatArray, n: Int = LADO): Pair<FloatArray, FloatArray> {
        val gente = sinInventos(rojo, verde, azul, figura, persona, n)
        if (gente.average() <= 0.05 || acuerdo(figura, gente) <= 0.1f) return figura to gente
        return soloPegado(figura, gente, n) to gente
    }

    /**
     * [persona] sin lo que es puro fondo: del mismo color que lo de atrás y donde el otro modelo no ve nada. En lo oscuro no se toca: una chamarra
     * negra en un cuarto negro sí es del color de lo de atrás.
     */
    fun sinInventos(rojo: FloatArray, verde: FloatArray, azul: FloatArray, figura: FloatArray, persona: FloatArray, n: Int = LADO): FloatArray {
        // Si el otro modelo se fue con el logo y no con la gente, que no vea nada ahí no dice nada.
        if (acuerdo(figura, persona) <= 0.3f) return persona
        val seguro = FloatArray(n * n) { if (figura[it] < 0.1f && persona[it] < 0.12f) 1f else 0f }
        if (seguro.average() < 0.03) return persona
        val foto = arrayOf(rojo, verde, azul)
        val (fondo, hay) = colorDeAtras(foto, seguro, n)
        val lejos = promedio(FloatArray(n * n) { i -> var s = 0f; for (k in 0..2) { val d = foto[k][i] - fondo[k][i]; s += d * d }; sqrt(s) }, n, 1)
        val luz = promedio(FloatArray(n * n) { 0.299f * fondo[0][it] + 0.587f * fondo[1][it] + 0.114f * fondo[2][it] }, n, 2)
        val queda = FloatArray(n * n) { i ->
            val inventado = if (hay[i] <= 0.5f) 0f else (1f - decide(lejos[i], 0.04f, 0.1f)) * (1f - decide(figura[i], 0.15f, 0.5f)) * decide(luz[i], 0.12f, 0.3f)
            persona[i] * (1f - inventado)
        }
        // Si al quitarlo la persona queda en pedazos (la cabeza por un lado y los brazos por otro), no era fondo: era su playera blanca.
        if (grandes(queda, figura, n) > grandes(persona, figura, n)) return persona
        return sinSueltos(figura, persona, queda, n)
    }

    /** Cuántos pedazos de buen tamaño, que también vea el otro modelo, hay en [m]. */
    private fun grandes(m: FloatArray, figura: FloatArray, n: Int): Int {
        val (de, tam) = trozos(m, n, 0.5f)
        val visto = FloatArray(tam.size)
        for (i in de.indices) visto[de[i]] += figura[i]
        return (1 until tam.size).count { tam[it] >= n * n * 0.006f && visto[it] / tam[it] > 0.3f }
    }

    /** Lo que se queda solo al quitar lo inventado (la sombra de una cabeza que flota) tampoco era de nadie, si el otro modelo no lo ve. */
    private fun sinSueltos(figura: FloatArray, antes: FloatArray, queda: FloatArray, n: Int): FloatArray {
        val (de, tam) = trozos(queda, n, 0.2f)
        if (tam.size < 2) return queda
        val quitado = crecer(FloatArray(n * n) { if (antes[it] - queda[it] > 0.3f) 1f else 0f }, n, 1)
        val visto = FloatArray(tam.size)
        val toca = BooleanArray(tam.size)
        for (i in de.indices) { visto[de[i]] += figura[i]; if (quitado[i] > 0f) toca[de[i]] = true }
        val mal = crecer(FloatArray(n * n) { val t = de[it]; if (t != 0 && toca[t] && visto[t] / tam[t] < 0.12f) 1f else 0f }, n, 1)
        return FloatArray(n * n) { queda[it] * (1f - mal[it]) }
    }

    /**
     * [figura] sin las cosas que apenas rozan a la gente. Una gorra, una guitarra o una silla la tocan por un buen tramo; un título o el paisaje, por
     * una puntita o por nada.
     */
    fun soloPegado(figura: FloatArray, persona: FloatArray, n: Int = LADO): FloatArray {
        val gente = crecer(FloatArray(n * n) { if (persona[it] > 0.3f) 1f else 0f }, n, 4)
        val orilla = crecer(gente, n, 1)
        val (de, tam) = trozos(FloatArray(n * n) { if (figura[it] > 0.3f && gente[it] == 0f) 1f else 0f }, n, 0.5f)
        val toca = IntArray(tam.size)
        for (i in de.indices) if (orilla[i] > 0f) toca[de[i]]++
        val fuera = BooleanArray(tam.size) { it != 0 && tam[it] >= n * n * 0.0015f && toca[it] / sqrt(tam[it].toFloat()) < 1f }
        if (fuera.none { it }) return figura
        val quita = promedio(crecer(FloatArray(n * n) { if (fuera[de[it]]) 1f else 0f }, n, 2), n, 1)
        return FloatArray(n * n) { figura[it] * (1f - quita[it]) }
    }

    /** De qué color es lo de atrás alrededor de cada punto ([seguro] = 1 donde sí es fondo), y si se pudo saber (0..1). Busca cada vez más lejos. */
    private fun colorDeAtras(foto: Array<FloatArray>, seguro: FloatArray, n: Int): Pair<Array<FloatArray>, FloatArray> {
        val c = n / MENOS
        fun chico(f: (Int) -> Float) = FloatArray(c * c) { i ->
            var s = 0f
            for (y in 0 until MENOS) for (x in 0 until MENOS) s += f((i / c * MENOS + y) * n + i % c * MENOS + x)
            s / (MENOS * MENOS)
        }
        val peso = chico { seguro[it] }
        val color = Array(3) { k -> chico { foto[k][it] * seguro[it] } }
        val suma = Array(3) { FloatArray(c * c) }
        val hay = FloatArray(c * c)
        for (radio in intArrayOf(c / 16, c * 3 / 16, c / 2)) {
            fun suave(m: FloatArray) = promedio(promedio(m, c, radio), c, radio)
            val p = suave(peso)
            val v = Array(3) { suave(color[it]) }
            for (i in 0 until c * c) {
                val t = (p[i] / 0.08f).coerceIn(0f, 1f) * (1f - hay[i])
                for (k in 0..2) suma[k][i] += v[k][i] / (p[i] + 1e-6f) * t
                hay[i] += t
            }
        }
        for (k in 0..2) for (i in 0 until c * c) suma[k][i] /= hay[i] + 1e-6f
        return Array(3) { estirar(suma[it], c, n) } to estirar(hay, c, n)
    }
}
