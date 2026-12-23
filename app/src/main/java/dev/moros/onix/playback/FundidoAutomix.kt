package dev.moros.onix.playback

/** Energía media de ventanas de 250 ms. Los huecos de lectura se mantienen como datos desconocidos. */
internal class EnergiaAutomix(private val desdeMs: Long, private val hastaMs: Long) {
    private val origenUs = desdeMs * 1000
    private val pasoUs = 250_000L
    private val suma = DoubleArray(((hastaMs - desdeMs + 249) / 250).toInt())
    private val coberturaUs = LongArray(suma.size)

    private val graves = DoubleArray(suma.size)
    private val medios = DoubleArray(suma.size)
    private val picos = FloatArray(suma.size)

    fun escribir(o: java.io.DataOutputStream) {
        o.writeLong(desdeMs)
        o.writeLong(hastaMs)
        // En coma flotante corta alcanza de sobra: son promedios de un cuarto de segundo.
        for (i in suma.indices) {
            o.writeInt(coberturaUs[i].toInt())
            o.writeFloat(suma[i].toFloat())
            o.writeFloat(graves[i].toFloat())
            o.writeFloat(medios[i].toFloat())
            o.writeFloat(picos[i])
        }
    }

    companion object {
        fun leer(d: java.io.DataInputStream): EnergiaAutomix {
            val desde = d.readLong()
            val hasta = d.readLong()
            require(hasta - desde in 0L..600_000L)
            return EnergiaAutomix(desde, hasta).apply {
                for (i in suma.indices) {
                    coberturaUs[i] = d.readInt().toLong()
                    suma[i] = d.readFloat().toDouble()
                    graves[i] = d.readFloat().toDouble()
                    medios[i] = d.readFloat().toDouble()
                    picos[i] = d.readFloat()
                }
            }
        }
    }

    fun medir(
        desdeUs: Long, hastaUs: Long, potencia: Double, potenciaGrave: Double = 0.0,
        pico: Float = 1f, potenciaMedia: Double = 0.0,
    ) {
        if (!potencia.isFinite() || potencia < 0) return
        var desde = (desdeUs - origenUs).coerceAtLeast(0L)
        val hasta = minOf(hastaUs - origenUs, suma.size * pasoUs)
        while (desde < hasta) {
            val indice = (desde / pasoUs).toInt()
            val fin = minOf(hasta, (indice + 1) * pasoUs)
            suma[indice] += potencia * (fin - desde)
            coberturaUs[indice] += fin - desde
            graves[indice] += potenciaGrave * (fin - desde)
            medios[indice] += potenciaMedia * (fin - desde)
            picos[indice] = maxOf(picos[indice], pico)
            desde = fin
        }
    }

    /** Sin cobertura en cualquier parte del cruce, inhibir la ganancia adicional. */
    fun picoEntre(inicioMs: Long, finMs: Long): Float {
        val desde = inicioMs * 1000 - origenUs
        val hasta = finMs * 1000 - origenUs
        if (desde < 0 || hasta <= desde || hasta > suma.size * pasoUs) return 1f
        var pico = 0f
        for (i in (desde / pasoUs).toInt()..((hasta - 1) / pasoUs).toInt()) {
            if (coberturaUs[i] < pasoUs * 3 / 4) return 1f
            pico = maxOf(pico, picos[i])
        }
        return pico
    }

    fun ventanaDj(ms: Long): VentanaDj? {
        val instante = ms * 1000 - origenUs
        if (instante !in 0L until suma.size * pasoUs) return null
        val i = (instante / pasoUs).toInt()
        if (coberturaUs[i] < pasoUs * 3 / 4) return null
        val potencia = suma[i] / coberturaUs[i]
        return VentanaDj(potencia, potencia >= 0.0001 && medios[i] > 0.46 * suma[i], graves[i] / coberturaUs[i], medios[i] / coberturaUs[i])
    }

    fun tramoDj(bordeMs: Long, entrada: Boolean, lectura: LecturaPulso?, tags: List<String>): TramoDj? {
        val suave = tramoSuaveMs(bordeMs, entrada) ?: return null
        val ventana = if (entrada) bordeMs..(bordeMs + 12_000) else (bordeMs - 12_000)..bordeMs
        var total = 0.0
        var bajo = 0.0
        var pico = 0f
        var cubierto = 0L
        for (i in suma.indices) {
            if ((origenUs + i * pasoUs + pasoUs / 2) / 1000 !in ventana) continue
            total += suma[i]
            bajo += graves[i]
            pico = maxOf(pico, picos[i])
            cubierto += coberturaUs[i]
        }
        if (total <= 0 || cubierto < 7_500_000L) return null
        // No suponer margen para subir el nivel si falta parte del audio.
        if (cubierto < 11_900_000L) pico = 1f
        return TramoDj(suave, (bajo / total).coerceIn(0.0, 1.0), pico, EstiloDj.de(tags), lectura?.pulso,
            lectura?.acentos.orEmpty().filter { it.ms in ventana && it.fuerza >= 0.8f })
    }

    /** Mide desde el punto que se reproducirá, hacia el interior de la canción. */
    fun tramoSuaveMs(bordeMs: Long, entrada: Boolean): Long? {
        val borde = bordeMs * 1000 - origenUs
        if (borde !in 0L..suma.size * pasoUs) return null
        val indice = if (entrada) ((borde + pasoUs - 1) / pasoUs).toInt() else (borde / pasoUs).toInt() - 1
        val niveles = ArrayList<Double>(48)
        for (i in 0 until 48) {
            val j = if (entrada) indice + i else indice - i
            if (j !in suma.indices) break
            if (coberturaUs[j] < pasoUs * 3 / 4) return null
            niveles += suma[j] / coberturaUs[j]
        }
        if (niveles.size < 12) return null
        val referencia = niveles.sorted()[niveles.size * 4 / 5]
        if (referencia < 0.000001) return null
        // 6 dB por debajo del nivel habitual de este tramo. Promediar dos ventanas tolera los huecos entre golpes.
        val umbral = maxOf(referencia * 0.25, 0.0001)
        val fuerte = (0 until niveles.lastIndex).firstOrNull { (niveles[it] + niveles[it + 1]) / 2 >= umbral }
        val suave = (fuerte ?: niveles.size) * 250L
        return if (suave >= 750) suave else 0L
    }
}

internal data class FundidoAutomix(
    val duracionMs: Long, val centro: Float, val motivo: String, val adaptado: Boolean,
    val extremosSuavesMs: Long = 0,
    val dj: MezclaDjAutomix? = null,
) {
    companion object {
        val base = FundidoAutomix(4_000L, 0.5f, "Sin medida suficiente de ambos extremos", false)

        fun elegir(finalSuaveMs: Long?, inicioSuaveMs: Long?): FundidoAutomix {
            if (finalSuaveMs == null || inicioSuaveMs == null) return base
            // Reservar más tiempo con ambas pistas presentes antes de que la saliente se debilite.
            val presencia = if (finalSuaveMs > 0) 3_750L else 2_500L
            val duracion = (presencia + finalSuaveMs + inicioSuaveMs).coerceAtMost(8_000L)
            val centro = ((duracion - finalSuaveMs + inicioSuaveMs) / (2f * duracion)).coerceIn(0.25f, 0.75f)
            val motivo = when {
                finalSuaveMs > 0 && inicioSuaveMs > 0 -> "Final e inicio suaves"
                finalSuaveMs > 0 -> "El final pierde fuerza"
                inicioSuaveMs > 0 -> "La entrada empieza suave"
                else -> "Ambas canciones tienen presencia en el cruce"
            }
            return FundidoAutomix(duracion, centro, motivo, true, finalSuaveMs + inicioSuaveMs)
        }
    }

    /** El punto medio llega antes si cae la saliente, y después si la entrante tarda en crecer. */
    fun gananciaEntrada(progreso: Float): Float {
        val t = progreso.coerceIn(0f, 1f)
        val antes = t * (1f - centro)
        val x = antes / (antes + (1f - t) * centro)
        if (dj != null) return dj.proporcion(x)
        val suave = x * x * (3f - 2f * x)
        // En extremos suaves ampliar la zona donde se oyen ambas sin sumar ganancia máxima.
        return if (extremosSuavesMs > 0) (suave + x) * 0.5f else suave
    }
}
