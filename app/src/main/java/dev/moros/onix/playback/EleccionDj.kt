package dev.moros.onix.playback

import kotlin.math.sqrt

/** Qué tanto se luce el cambio de una canción a otra. */
internal enum class TrucoDj(val nombre: String) {
    /** Corta y discreta: lo de siempre. Es la que nunca queda mal. */
    CORTA("Discreta"),
    /** La nueva se va asomando poco a poco mucho antes, y la que sale se queda debajo un rato. */
    LARGA("Larga"),
    /** El compás de la que sale se repite cada vez más corto hasta el golpe. */
    SUBIDA("Con subida"),
}

/**
 * Decide cómo mezclar cada pareja, como lo haría alguien que las conoce. Que lleven el mismo tempo solo dice que CABEN
 * juntas. Entre dos estilos distintos, mientras más se presume la mezcla, más raro se siente quedarse con la segunda: ahí
 * lo que hace un DJ es cambiar rápido y sin llamar la atención.
 */
internal object EleccionDj {
    /** Estilos tan amplios que compartirlos no dice nada: caben Metallica y una balada. */
    private val AMPLIOS = setOf("pop", "rock", "latin pop", "pop rock", "alternative", "dance", "electronic", "electronica", "latin", "indie", "urbano", "folk")
    const val PARA_LARGA = 0.75
    const val PARA_SUBIDA = 0.60

    /** El mismo dibujo de golpes, aunque una empiece el compás en otro tiempo. */
    private fun mismoRitmo(a: CompasAutomix, b: CompasAutomix): Double {
        fun cos(x: FloatArray, y: FloatArray, giro: Int): Double {
            val mx = x.average()
            val my = y.average()
            var p = 0.0; var q = 0.0; var r = 0.0
            for (i in 0 until 16) {
                val u = x[(i + giro) % 16] - mx
                val v = y[i] - my
                p += u * v; q += u * u; r += v * v
            }
            return if (q > 0 && r > 0) p / sqrt(q * r) else 0.0
        }
        return (0 until 16 step 4).maxOf { (cos(a.graves, b.graves, it) + cos(a.agudos, b.agudos, it)) / 2 }
    }

    /**
     * Dos mundos distintos de verdad (una cumbia y un phonk). Pop y rock no chocan con nadie: se le dice así a casi todo. Si de una no
     * se sabe el estilo, no se acusa.
     */
    fun chocan(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty() || ((a intersect b) - AMPLIOS).isNotEmpty()) return false
        val x = EstiloDj.de(a.toList()) ?: return false
        val y = EstiloDj.de(b.toList()) ?: return false
        return x != y && x != EstiloDj.POP && y != EstiloDj.POP && x != EstiloDj.ROCK && y != EstiloDj.ROCK
    }

    /** De 0 (nada que ver) a 1 (parecen del mismo disco). Lo que no se sabe no suma ni resta. */
    fun parecido(a: LadoDj?, b: LadoDj?, estilosA: Set<String>, estilosB: Set<String>, ritmoA: CompasAutomix? = null, ritmoB: CompasAutomix? = null): Double {
        val comunes = estilosA intersect estilosB
        val familiaA = EstiloDj.de(estilosA.toList())
        val estilo = when {
            estilosA.isEmpty() || estilosB.isEmpty() -> 0.40
            (comunes - AMPLIOS).isNotEmpty() -> 0.65
            familiaA != null && familiaA != EstiloDj.POP && familiaA != EstiloDj.ROCK && familiaA == EstiloDj.de(estilosB.toList()) -> 0.60
            comunes.isNotEmpty() -> 0.42
            else -> 0.15
        }
        val x = a?.timbreReal
        val y = b?.timbreReal
        val timbre = if (x == null || y == null) 0.0 else (1.1 - TimbreAutomix.distancia(x, y)).coerceIn(-0.5, 0.4) * 0.8
        val ritmo = if (ritmoA == null || ritmoB == null) 0.0 else (mismoRitmo(ritmoA, ritmoB) - 0.55) * 0.35
        return (estilo + timbre + ritmo).coerceIn(0.0, 1.0)
    }

    /** [porque] se enseña en el diagnóstico. [trucos] van en orden: si el primero no cabe, se intenta el que sigue. */
    class Decision(val trucos: List<TrucoDj>, val parecido: Double, val porque: String)

    /**
     * [tempo] = cuánto hay que mover a la nueva; [confianza] = la del ritmo menos claro; [recientes] = lo último que se
     * hizo, lo más nuevo al final.
     */
    fun elegir(parecido: Double, afinidad: AfinidadAutomix, tempo: Double, confianza: Double, sube: Double?, recientes: List<TrucoDj>): Decision {
        val p = "se parecen ${(parecido * 100).toInt()} de 100"
        val no = when {
            confianza < 0.75 -> "el ritmo no está tan claro"
            tempo > 0.055 -> "habría que mover mucho el tempo"
            afinidad == AfinidadAutomix.DISTANTE -> "sus tonos chocan"
            parecido < PARA_SUBIDA -> "suenan muy distinto"
            else -> null
        }
        if (no != null) return Decision(listOf(TrucoDj.CORTA), parecido, "$p · discreta porque $no")
        // Bajar de golpe después de tanta tensión es un chiste sin remate.
        val aguanta = sube != null && sube >= -2.0
        // Lo que se repite deja de emocionar.
        val descansada = recientes.takeLast(3).none { it == TrucoDj.SUBIDA }
        val cansaLarga = recientes.size >= 2 && recientes.takeLast(2).all { it == TrucoDj.LARGA }
        val trucos = buildList {
            if (aguanta && descansada && (sube!! >= 1.0 || cansaLarga || parecido < PARA_LARGA)) add(TrucoDj.SUBIDA)
            if (parecido >= PARA_LARGA && !cansaLarga) add(TrucoDj.LARGA)
            if (aguanta && descansada && TrucoDj.SUBIDA !in this) add(TrucoDj.SUBIDA)
            add(TrucoDj.CORTA)
        }
        return Decision(trucos, parecido, "$p · " + if (trucos.size == 1) "discreta para variar" else trucos.first().nombre.lowercase())
    }
}
