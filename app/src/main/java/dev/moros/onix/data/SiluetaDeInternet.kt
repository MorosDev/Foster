package dev.moros.onix.data

import dev.moros.onix.data.MascaraDeRecorte.LADO
import dev.moros.onix.data.MascaraDeRecorte.acuerdo
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Las cuentas para usar la silueta que regresa el servidor de recortes ([RecorteDeInternet]), sin Android. Su orilla es mucho mejor que la del celular, pero
 * recorta lo que más resalta sin saber qué es: el modelo de personas del celular dice qué es gente y qué es un título que apenas la roza.
 */
internal object SiluetaDeInternet {
    /** [queda] = cuánto se queda de cada punto de la silueta (cuadro de [LADO]); se estira y se multiplica por la silueta grande, para no perder su orilla. */
    class Junta(val queda: FloatArray, val lugar: LugarDeFigura)

    /**
     * [silueta] y [persona] en cuadros de [n]; [celular] = dónde quedó el recorte hecho solo en el celular, si lo hubo. Regresa null si es mejor quedarse
     * con ese: el servidor se fue con otra cosa y no con la gente, o lo que recortó no sirve.
     */
    fun juntar(silueta: FloatArray, persona: FloatArray, celular: LugarDeFigura?, n: Int = LADO): Junta? {
        val hayGente = persona.average() > 0.05
        if (hayGente && cubre(silueta, persona) <= 0.5f) return null
        if (!hayGente) {
            // Un disco, un letrero o un paisaje también resaltan: solo va delante de la letra si el celular ya había dicho que sí.
            val s = revisar(silueta, silueta, persona, n, gente = false, todas = false) ?: return null
            return if (s.lugar.delante && celular?.delante != true) Junta(s.queda, s.lugar.copy(delante = false)) else s
        }
        val junto = LimpiezaDeRecorte.soloPegado(silueta, FloatArray(n * n) { if (silueta[it] > 0.2f) persona[it] else 0f }, n)
        val completa = revisar(silueta, junto, persona, n, gente = true, todas = false)
        if (completa?.lugar?.delante == true) return completa
        val solo = MascaraDeRecorte.soloPersonas(junto, persona, n)
        val gente = if (acuerdo(solo, persona) < 0.8f) null else revisar(silueta, solo, persona, n, gente = true, todas = true)
        return gente ?: completa
    }

    private fun revisar(silueta: FloatArray, m: FloatArray, persona: FloatArray, n: Int, gente: Boolean, todas: Boolean): Junta? {
        val si = MascaraDeRecorte.pedazos(m, n)
        val c = FloatArray(n * n) { if (si[it]) m[it] else 0f }
        // Como la orilla ya viene limpia, que el de personas no vea lo mismo (un sombrero, una guitarra) no la hace dudosa.
        val lugar = MascaraDeRecorte.lugar(c, n, if (gente) max(acuerdo(c, persona), 0.7f) else 0f, gente, todas, nitida = true) ?: return null
        return Junta(FloatArray(n * n) { min(1f, c[it] / max(silueta[it], 1e-3f)) }, lugar)
    }

    /** Qué parte de la gente quedó dentro de la silueta. */
    private fun cubre(silueta: FloatArray, persona: FloatArray): Float {
        var vio = 0
        var dentro = 0
        for (i in persona.indices) if (persona[i] > 0.5f) { vio++; if (silueta[i] > 0.5f) dentro++ }
        return if (vio == 0) 0f else dentro.toFloat() / vio
    }

    /** Un cuadro de [de] puntos en uno de [a], promediando: al brincarse puntos, el pelo y los dedos se perderían. */
    fun achicar(m: FloatArray, de: Int, a: Int): FloatArray {
        if (de == a) return m
        val paso = de.toFloat() / a
        fun alLado(x: FloatArray, renglones: Int): FloatArray {
            val sale = FloatArray(a * renglones)
            for (y in 0 until renglones) for (i in 0 until a) {
                val desde = i * paso
                val hasta = min(desde + paso, de.toFloat())
                var s = 0f
                var k = desde.toInt()
                while (k < hasta && k < de) { s += x[y * de + k] * (min(hasta, k + 1f) - max(desde, k.toFloat())); k++ }
                // Volteado: a la segunda pasada los renglones ya son las columnas y queda al derecho.
                sale[i * renglones + y] = s / (hasta - desde)
            }
            return sale
        }
        return alLado(alLado(m, de), a)
    }

    /**
     * ¿Es la misma foto? El servidor busca la portada por su dirección, y detrás de esa dirección ya puede haber otra. [suya] y [mia] son dos versiones chicas
     * (color por punto) y solo cuenta lo que quedó dentro de la silueta de [suya]: por fuera no trae nada.
     */
    fun esLaMisma(suya: IntArray, mia: IntArray): Boolean {
        var suma = 0L
        var van = 0
        for (i in suya.indices) {
            if (suya[i] ushr 24 < 200) continue
            van++
            for (corre in intArrayOf(16, 8, 0)) suma += abs(((suya[i] ushr corre) and 0xFF) - ((mia[i] ushr corre) and 0xFF))
        }
        return van == 0 || suma / (van * 3f) < DISTINTA
    }

    /** De 255. La misma portada guardada con menos calidad se queda en 5 o menos; dos distintas casi siempre pasan de 40. */
    private const val DISTINTA = 24f
}
